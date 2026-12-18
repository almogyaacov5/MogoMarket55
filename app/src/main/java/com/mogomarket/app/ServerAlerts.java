package com.mogomarket.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Price alerts that fire while the app is closed. The server (functions/alerts.js) checks the
 * prices every minute and sends a push message; for that it needs two things from the phone, and
 * this class keeps them up to date:
 * <ul>
 *   <li>the phone's push token, and</li>
 *   <li>the user's active price alerts, each with the quote source the server should ask
 *       ({@link #resolve}).</li>
 * </ul>
 * The phone's own periodic check ({@link PriceAlertReceiver}) keeps running as a backup; both mark
 * an alert as triggered in a transaction, so only one of them shows the notification.
 */
final class ServerAlerts {
    private static final String TAG = "ServerAlerts";
    /** Not the synced app_prefs: this is per phone. */
    private static final String STATE_PREFS = "server_alert_state";
    private static final String KEY_SIGNATURE = "signature";
    private static final String KEY_AT = "at";
    private static final long RESEND_AFTER_MS = 12L * 60 * 60 * 1000;
    private static final long DEBOUNCE_MS = 2000;

    // Created on first use: a plain JVM unit test of the helpers has no Android Looper.
    private static Handler handlerInstance;
    private static DatabaseReference watched;
    private static ValueEventListener listener;
    private static Runnable pending;
    /** The first state after the app opens is always sent: the server may have changed meanwhile. */
    private static boolean firstSnapshot;

    private ServerAlerts() {}

    private static Handler handler() {
        if (handlerInstance == null) handlerInstance = new Handler(Looper.getMainLooper());
        return handlerInstance;
    }

    /** Where the server gets a price from: "binance", "yahoo" or "finnhub", and the id there. */
    static final class Source {
        final String provider;
        final String id;

        Source(String provider, String id) {
            this.provider = provider;
            this.id = id;
        }
    }

    /** The same choice of source the phone's own check makes ({@code PriceAlertReceiver}). */
    static Source resolve(String symbol, Map<String, String> cryptoMap, Map<String, String> forexMap) {
        String upper = symbol.toUpperCase(Locale.US);
        if (symbol.contains(":")) return new Source("binance", symbol.substring(symbol.indexOf(':') + 1));
        boolean spx = "SPX".equals(upper) || "^SPX".equals(upper)
                || "GSPC".equals(upper) || "^GSPC".equals(upper);
        String forex = forexMap.get(upper);
        if (spx) return new Source("yahoo", "^GSPC");
        if (forex != null) return new Source("yahoo", forex);
        if (symbol.endsWith("=X") || symbol.endsWith("=F")) return new Source("yahoo", symbol);
        String crypto = cryptoMap.get(upper);
        if (crypto != null) return new Source("binance", crypto.substring(crypto.indexOf(':') + 1));
        return new Source("finnhub", symbol);
    }

    /** One alert as it is sent to the server. */
    static Map<String, Object> alertPayload(String key, StockWatchData stock, Source source) {
        Map<String, Object> m = new HashMap<>();
        m.put("key", key);
        m.put("symbol", stock.symbol);
        m.put("provider", source.provider);
        m.put("id", source.id);
        m.put("target", (double) stock.alertTargetPrice);
        m.put("dir", "BELOW".equals(stock.alertDirection) ? "BELOW" : "ABOVE");
        return m;
    }

    /** True when the stock has a price alert that is waiting to fire. */
    static boolean isActive(StockWatchData stock) {
        return stock != null && stock.alertEnabled && !stock.alertTriggered
                && stock.alertTargetPrice > 0f && stock.symbol != null
                && !stock.symbol.trim().isEmpty();
    }

    /** A stable text of the alert list, to tell whether anything changed since the last send. */
    static String signature(List<Map<String, Object>> alerts) {
        List<String> lines = new ArrayList<>();
        for (Map<String, Object> a : alerts) {
            lines.add(a.get("key") + "|" + a.get("provider") + "|" + a.get("id") + "|"
                    + a.get("target") + "|" + a.get("dir"));
        }
        Collections.sort(lines);
        return String.join(";", lines);
    }

    // ---------------------------------------------------------------------------------------

    private static boolean alertsOn(Context context) {
        return context.getSharedPreferences(PriceAlertScheduler.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(PriceAlertScheduler.KEY_ENABLED, false);
    }

    private static List<Map<String, Object>> activeAlerts(Context context, DataSnapshot snapshot) {
        List<Map<String, Object>> alerts = new ArrayList<>();
        if (!alertsOn(context)) return alerts;
        for (DataSnapshot child : snapshot.getChildren()) {
            String key = child.getKey();
            StockWatchData stock = child.getValue(StockWatchData.class);
            if (key == null || !isActive(stock)) continue;
            alerts.add(alertPayload(key, stock,
                    resolve(stock.symbol, ChartFragment.CRYPTO_MAP, ChartFragment.FOREX_MAP)));
        }
        return alerts;
    }

    /** Follows the watchlist of the signed-in user and keeps the server up to date. */
    static void onAuthChanged(Context context) {
        Context app = context.getApplicationContext();
        stopWatching();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        watched = FirebaseDatabase.getInstance().getReference("users")
                .child(user.getUid()).child("watchlist-stocks");
        firstSnapshot = true;
        listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                // Changes often come in bursts: wait a moment, send the last state once.
                if (pending != null) handler().removeCallbacks(pending);
                List<Map<String, Object>> alerts = activeAlerts(app, snapshot);
                boolean force = firstSnapshot;
                firstSnapshot = false;
                pending = () -> send(app, alerts, force);
                handler().postDelayed(pending, DEBOUNCE_MS);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.w(TAG, "Watchlist listener cancelled", error.toException());
            }
        };
        watched.addValueEventListener(listener);
    }

    private static void stopWatching() {
        if (watched != null && listener != null) watched.removeEventListener(listener);
        watched = null;
        listener = null;
        if (pending != null) handler().removeCallbacks(pending);
        pending = null;
    }

    /** Sends the current state now: after the switch changes, or when the push token is renewed. */
    static void refresh(Context context) {
        Context app = context.getApplicationContext();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        FirebaseDatabase.getInstance().getReference("users").child(user.getUid())
                .child("watchlist-stocks")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        send(app, activeAlerts(app, snapshot), true);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.w(TAG, "Watchlist read cancelled", error.toException());
                    }
                });
    }

    private static void send(Context app, List<Map<String, Object>> alerts, boolean force) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        SharedPreferences state = app.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE);
        String sig = signature(alerts);
        boolean same = sig.equals(state.getString(KEY_SIGNATURE, null))
                && System.currentTimeMillis() - state.getLong(KEY_AT, 0L) < RESEND_AFTER_MS;
        if (same && !force) return;
        FirebaseMessaging.getInstance().getToken().addOnCompleteListener(tokenTask -> {
            String token = tokenTask.isSuccessful() ? tokenTask.getResult() : null;
            if (token == null) {
                Log.w(TAG, "No push token yet", tokenTask.getException());
                return;
            }
            Map<String, Object> data = new HashMap<>();
            data.put("token", token);
            data.put("alerts", alerts);
            FirebaseFunctions.getInstance().getHttpsCallable("syncAlerts").call(data)
                    .addOnSuccessListener(result -> state.edit()
                            .putString(KEY_SIGNATURE, sig)
                            .putLong(KEY_AT, System.currentTimeMillis()).apply())
                    // The function may not be deployed yet; the phone's own check still works.
                    .addOnFailureListener(e -> Log.w(TAG, "syncAlerts failed", e));
        });
    }

    /**
     * Before signing out: this phone stops getting this user's alerts. Calls {@code done} once the
     * server answered, or after a few seconds if it does not.
     */
    static void unregister(Context context, @Nullable Runnable done) {
        Context app = context.getApplicationContext();
        stopWatching();
        AtomicBoolean finished = new AtomicBoolean(false);
        Runnable finish = () -> {
            if (done != null && finished.compareAndSet(false, true)) done.run();
        };
        handler().postDelayed(finish, 3000);
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            finish.run();
            return;
        }
        app.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE).edit().clear().apply();
        FirebaseMessaging.getInstance().getToken().addOnCompleteListener(tokenTask -> {
            if (!tokenTask.isSuccessful() || tokenTask.getResult() == null) {
                finish.run();
                return;
            }
            Map<String, Object> data = new HashMap<>();
            data.put("token", tokenTask.getResult());
            data.put("removeToken", true);
            data.put("alerts", new ArrayList<>());
            FirebaseFunctions.getInstance().getHttpsCallable("syncAlerts").call(data)
                    .addOnCompleteListener(r -> finish.run());
        });
    }
}
