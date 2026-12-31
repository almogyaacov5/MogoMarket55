package com.mogomarket.app;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Keeps the user's settings in their account (users/&lt;uid&gt;/settings), so they come back after
 * the app is uninstalled and installed again, or on another phone. The settings live in a few
 * preference files on the phone; without this they vanish with the app.
 *
 * <ul>
 *   <li>The first time a signed-in user opens the app on a phone: if the account already has
 *       saved settings they are copied to the phone, otherwise the phone's settings are saved.</li>
 *   <li>After that, every change is saved to the account a few seconds later.</li>
 * </ul>
 *
 * Guests (anonymous) are not synced. Saved places, caches, passwords and "last shown" markers
 * are left out.
 */
final class SettingsSync {

    /** The lines drawn on the charts, by symbol. */
    private static final String DRAWINGS = "chart_drawings";
    /** The preference files that hold settings. */
    private static final String[] FILES = {"app_prefs", StockMetrics.PREFS_NAME, "position_size_prefs",
            DRAWINGS};
    /** Remembers (on this phone only, outside the cloud backup) which account was synced. */
    private static final String STATE_PREFS = "settings_sync_state";
    private static final String KEY_UID = "uid";
    private static final long UPLOAD_DELAY_MS = 3000;
    private static final String SET_SEPARATOR = "";
    private static final Pattern SAFE_KEY = Pattern.compile("[A-Za-z0-9_\\-]+");

    private static Handler handler;
    private static Application app;
    /** Held so the preference listeners are not garbage collected. */
    private static final List<SharedPreferences.OnSharedPreferenceChangeListener> LISTENERS =
            new ArrayList<>();
    private static volatile String readyUid;
    private static volatile boolean applying;
    private static WeakReference<Activity> top = new WeakReference<>(null);

    private SettingsSync() {}

    static void install(Application application) {
        app = application;
        handler = new Handler(Looper.getMainLooper());
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(@NonNull Activity activity) {
                top = new WeakReference<>(activity);
            }

            @Override public void onActivityCreated(@NonNull Activity a, Bundle b) {}
            @Override public void onActivityStarted(@NonNull Activity a) {}
            @Override public void onActivityPaused(@NonNull Activity a) {}
            @Override public void onActivityStopped(@NonNull Activity a) {}
            @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle b) {}
            @Override public void onActivityDestroyed(@NonNull Activity a) {}
        });
        for (String file : FILES) {
            SharedPreferences.OnSharedPreferenceChangeListener listener = (prefs, key) -> {
                if (key != null && (DRAWINGS.equals(file) || included(key)) && !applying) scheduleUpload();
            };
            application.getSharedPreferences(file, Context.MODE_PRIVATE)
                    .registerOnSharedPreferenceChangeListener(listener);
            LISTENERS.add(listener);
        }
        FirebaseAuth.getInstance().addAuthStateListener(auth -> onUser(auth.getCurrentUser()));
    }

    /** Things that are not settings: caches, "last sent" markers, anything secret. */
    static boolean included(String key) {
        if (!SAFE_KEY.matcher(key).matches()) return false;
        String k = key.toLowerCase(java.util.Locale.US);
        return !(k.startsWith("v_")
                || k.equals("portfolio_value_usd") || k.equals("usd_ils_rate")
                || k.equals("funds_total_ils")
                || k.startsWith("fund_update_seen_")
                || k.startsWith("onboarding_") // about this phone, not the account
                || k.startsWith("daily_email_last_")
                || k.startsWith("daily_summary_last_")
                || k.contains("token") || k.contains("password") || k.contains("secret"));
    }

    private static void onUser(FirebaseUser user) {
        if (user == null || user.isAnonymous()) {
            readyUid = null;
            return;
        }
        final String uid = user.getUid();
        if (uid.equals(readyUid)) return;
        final DatabaseReference ref = settingsRef(uid);
        ref.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                SharedPreferences state = app.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE);
                boolean syncedBefore = uid.equals(state.getString(KEY_UID, null));
                boolean restored = false;
                if (snapshot.exists() && !syncedBefore) {
                    restored = restore(snapshot);
                } else if (!snapshot.exists()) {
                    upload(uid);
                }
                state.edit().putString(KEY_UID, uid).apply();
                readyUid = uid;
                if (restored) applyRestored();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                // Offline or not allowed: nothing is uploaded until a later start succeeds, so
                // the phone's defaults can never overwrite the saved settings.
            }
        });
    }

    private static DatabaseReference settingsRef(String uid) {
        return FirebaseDatabase.getInstance().getReference("users").child(uid).child("settings");
    }

    // ---------------------------------------------------------------------------------------

    private static void scheduleUpload() {
        handler.removeCallbacks(UPLOAD);
        handler.postDelayed(UPLOAD, UPLOAD_DELAY_MS);
    }

    private static final Runnable UPLOAD = () -> {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null && !user.isAnonymous() && user.getUid().equals(readyUid)) {
            upload(user.getUid());
        }
    };

    private static void upload(String uid) {
        Map<String, Object> all = new HashMap<>();
        for (String file : FILES) {
            Map<String, Object> values = new HashMap<>();
            for (Map.Entry<String, ?> e : app.getSharedPreferences(file, Context.MODE_PRIVATE)
                    .getAll().entrySet()) {
                String encoded = encode(e.getValue());
                if (encoded == null) continue;
                // A symbol such as BINANCE:BTCUSDT or BRK.B is not a legal database key.
                if (DRAWINGS.equals(file)) values.put(symbolKey(e.getKey()), encoded);
                else if (included(e.getKey())) values.put(e.getKey(), encoded);
            }
            if (!values.isEmpty()) all.put(file, values);
        }
        if (all.isEmpty()) return;
        settingsRef(uid).setValue(all);
    }

    static String symbolKey(String symbol) {
        return java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(symbol.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    static String symbolFrom(String key) {
        try {
            return new String(java.util.Base64.getUrlDecoder().decode(key),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return key;
        }
    }

    /** Copies the saved settings onto the phone; true when anything was written. */
    private static boolean restore(DataSnapshot snapshot) {
        boolean wrote = false;
        applying = true;
        try {
            for (String file : FILES) {
                DataSnapshot saved = snapshot.child(file);
                if (!saved.exists()) continue;
                SharedPreferences.Editor editor =
                        app.getSharedPreferences(file, Context.MODE_PRIVATE).edit();
                for (DataSnapshot item : saved.getChildren()) {
                    String key = item.getKey();
                    String value = item.getValue(String.class);
                    if (key == null || value == null) continue;
                    if (DRAWINGS.equals(file)) key = symbolFrom(key);
                    else if (!included(key)) continue;
                    if (decode(editor, key, value)) wrote = true;
                }
                editor.commit();
            }
        } finally {
            applying = false;
        }
        return wrote;
    }

    /** Makes the restored settings take effect: language, theme, alerts, and the open screen. */
    private static void applyRestored() {
        SharedPreferences prefs = app.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE);
        AppLanguage.init(app);
        if (prefs.getBoolean(PriceAlertScheduler.KEY_ENABLED, false)) PriceAlertScheduler.schedule(app);
        boolean dark = prefs.getBoolean(MainActivity.KEY_THEME, true);
        int mode = dark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO;
        boolean themeChanged = AppCompatDelegate.getDefaultNightMode() != mode;
        AppCompatDelegate.setDefaultNightMode(mode); // restarts the open screens by itself
        Activity activity = top.get();
        if (!themeChanged && activity instanceof MainActivity && !activity.isFinishing()) {
            activity.recreate();
        }
    }

    // ---------------------------------------------------------------------------------------

    /** "b:true", "i:5", "l:9", "f:1.5", "s:text", "ss:a<US>b": the type travels with the value. */
    static String encode(Object value) {
        if (value instanceof Boolean) return "b:" + value;
        if (value instanceof Integer) return "i:" + value;
        if (value instanceof Long) return "l:" + value;
        if (value instanceof Float) return "f:" + value;
        if (value instanceof String) return "s:" + value;
        if (value instanceof Set) {
            StringBuilder joined = new StringBuilder("ss:");
            boolean first = true;
            for (Object o : new TreeSet<>((Set<?>) value)) {
                if (!first) joined.append(SET_SEPARATOR);
                joined.append(o);
                first = false;
            }
            return joined.toString();
        }
        return null;
    }

    static boolean decode(SharedPreferences.Editor editor, String key, String raw) {
        try {
            if (raw.startsWith("b:")) editor.putBoolean(key, Boolean.parseBoolean(raw.substring(2)));
            else if (raw.startsWith("i:")) editor.putInt(key, Integer.parseInt(raw.substring(2)));
            else if (raw.startsWith("l:")) editor.putLong(key, Long.parseLong(raw.substring(2)));
            else if (raw.startsWith("f:")) editor.putFloat(key, Float.parseFloat(raw.substring(2)));
            else if (raw.startsWith("s:")) editor.putString(key, raw.substring(2));
            else if (raw.startsWith("ss:")) {
                String body = raw.substring(3);
                Set<String> set = new TreeSet<>();
                if (!body.isEmpty()) set.addAll(java.util.Arrays.asList(body.split(SET_SEPARATOR, -1)));
                editor.putStringSet(key, set);
            } else return false;
            return true;
        } catch (Exception e) {
            return false; // a damaged value is skipped, the rest still restores
        }
    }
}
