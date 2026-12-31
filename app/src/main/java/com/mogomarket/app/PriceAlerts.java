package com.mogomarket.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Price alerts do not need the watchlist. An alert has exactly one home:
 * <ul>
 *   <li>on the stock's entry in users/&lt;uid&gt;/watchlist-stocks when the stock is there
 *       (where every alert lived before), or</li>
 *   <li>in users/&lt;uid&gt;/price-alerts/&lt;key&gt;, with the same fields, when it is not.</li>
 * </ul>
 * It moves between the two when the stock is added to or removed from the watchlist, so it can
 * never fire twice.
 */
final class PriceAlerts {
    static final String WATCHLIST = "watchlist-stocks";
    static final String ALERTS = "price-alerts";
    static final String[] NODES = {WATCHLIST, ALERTS};

    private PriceAlerts() { }

    static String key(String symbol) {
        return symbol.replace(":", "_");
    }

    static DatabaseReference userRef() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null
                : FirebaseDatabase.getInstance().getReference("users").child(user.getUid());
    }

    static Map<String, Object> fields(String symbol, float target, boolean below) {
        Map<String, Object> m = new HashMap<>();
        m.put("symbol", symbol);
        m.put("alertTargetPrice", target);
        m.put("alertDirection", below ? "BELOW" : "ABOVE");
        m.put("alertEnabled", true);
        m.put("alertTriggered", false);
        return m;
    }

    private static Map<String, Object> cleared() {
        Map<String, Object> m = new HashMap<>();
        m.put("alertEnabled", false);
        m.put("alertTargetPrice", 0);
        m.put("alertTriggered", false);
        return m;
    }

    static void save(Context context, String symbol, float target, boolean below) {
        Context app = context.getApplicationContext();
        DatabaseReference user = userRef();
        if (user == null) return;
        Map<String, Object> alert = fields(symbol, target, below);
        user.child(WATCHLIST).child(key(symbol)).get().addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                failed(app, task.getException());
                return;
            }
            boolean followed = task.getResult().exists();
            user.child(followed ? WATCHLIST : ALERTS).child(key(symbol)).updateChildren(alert)
                    .addOnSuccessListener(unused -> {
                        // One home only: an older alert outside the watchlist gives way.
                        if (followed) user.child(ALERTS).child(key(symbol)).removeValue();
                        SharedPreferences prefs = app.getSharedPreferences(
                                PriceAlertScheduler.PREFS_NAME, Context.MODE_PRIVATE);
                        if (!prefs.getBoolean(PriceAlertScheduler.KEY_ENABLED, false)) {
                            prefs.edit().putBoolean(PriceAlertScheduler.KEY_ENABLED, true).apply();
                            PriceAlertScheduler.schedule(app);
                            ServerAlerts.refresh(app);
                        }
                        AppLanguage.toast(app, "Alert set", Toast.LENGTH_SHORT).show();
                    })
                    .addOnFailureListener(e -> failed(app, e));
        });
    }

    private static void failed(Context app, Exception e) {
        AppLanguage.toast(app, "Could not save price alert: "
                + (e == null ? "" : e.getMessage()), Toast.LENGTH_LONG).show();
    }

    static void delete(String symbol) {
        DatabaseReference user = userRef();
        if (user == null) return;
        user.child(ALERTS).child(key(symbol)).removeValue();
        DatabaseReference entry = user.child(WATCHLIST).child(key(symbol));
        entry.get().addOnSuccessListener(snapshot -> {
            if (snapshot.exists()) entry.updateChildren(cleared());
        });
    }

    /** One write for both nodes, so the alert is never lost or doubled on the way. */
    static Map<String, Object> removalFromWatchlist(StockWatchData stock, boolean keepAlert) {
        Map<String, Object> update = new HashMap<>();
        update.put(WATCHLIST + "/" + key(stock.symbol), null);
        if (keepAlert && ServerAlerts.isActive(stock)) {
            update.put(ALERTS + "/" + key(stock.symbol), fields(stock.symbol,
                    stock.alertTargetPrice, "BELOW".equals(stock.alertDirection)));
        }
        return update;
    }

    interface Listener { void onAlerts(List<StockWatchData> active); }

    /** Follows both homes; call {@link #stop} when the screen goes away. */
    static final class Watcher {
        private final DatabaseReference user;
        private final Map<String, List<StockWatchData>> byNode = new HashMap<>();
        private final Map<String, ValueEventListener> listeners = new HashMap<>();

        Watcher(Listener listener) {
            user = userRef();
            if (user == null) return;
            for (String node : NODES) {
                ValueEventListener l = new ValueEventListener() {
                    @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                        byNode.put(node, active(snapshot));
                        if (byNode.size() < NODES.length) return; // half the list is not the list
                        List<StockWatchData> all = new ArrayList<>();
                        for (List<StockWatchData> part : byNode.values()) all.addAll(part);
                        listener.onAlerts(all);
                    }

                    @Override public void onCancelled(@NonNull DatabaseError error) { }
                };
                listeners.put(node, l);
                user.child(node).addValueEventListener(l);
            }
        }

        void stop() {
            for (Map.Entry<String, ValueEventListener> e : listeners.entrySet()) {
                user.child(e.getKey()).removeEventListener(e.getValue());
            }
            listeners.clear();
        }
    }

    static List<StockWatchData> active(DataSnapshot node) {
        List<StockWatchData> list = new ArrayList<>();
        for (DataSnapshot child : node.getChildren()) {
            StockWatchData stock = child.getValue(StockWatchData.class);
            if (ServerAlerts.isActive(stock)) list.add(stock);
        }
        return list;
    }

    static String display(String symbol) {
        return symbol.contains(":") ? symbol.substring(symbol.indexOf(':') + 1) : symbol;
    }

    /** "1.0843", "123.45": enough digits for cheap coins and currencies. */
    static String price(float value) {
        return String.format(Locale.US, value < 10 ? "%.4f" : "%,.2f", value);
    }

    // ---- the form and the list ------------------------------------------------------------

    /** @param current the live price, or 0; {@code start} the price to begin with, or 0 */
    static void edit(Activity activity, String symbol, float start, float current,
                     StockWatchData saved) {
        if (userRef() == null) {
            AppLanguage.toast(activity, "Sign in to set price alerts", Toast.LENGTH_SHORT).show();
            return;
        }
        EditText input = new EditText(activity);
        input.setHint("Target price");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789.,"));
        boolean exists = ServerAlerts.isActive(saved);
        float first = start > 0 ? start : exists ? saved.alertTargetPrice : 0;
        input.setText(TradePlanForm.price(first));
        RadioButton above = new RadioButton(activity);
        above.setText("Alert when the price rises to or above");
        RadioButton below = new RadioButton(activity);
        below.setText("Alert when the price falls to or below");
        above.setId(View.generateViewId());
        below.setId(View.generateViewId());
        RadioGroup group = new RadioGroup(activity);
        group.addView(above);
        group.addView(below);
        boolean down = start > 0 && current > 0 ? start < current
                : exists && "BELOW".equals(saved.alertDirection);
        (down ? below : above).setChecked(true);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(activity, 20);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        box.addView(group);
        android.app.AlertDialog.Builder builder = new LAlertDialogBuilder(activity)
                .setTitle("Price alert - " + display(symbol))
                .setView(box)
                .setPositiveButton("Set alert", (dialog, which) -> {
                    double target = TradePlan.price(input.getText());
                    if (!(target > 0)) {
                        AppLanguage.toast(activity, "Enter a price greater than 0",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    save(activity, symbol, (float) target, below.isChecked());
                })
                .setNegativeButton("Cancel", null);
        if (exists) {
            builder.setNeutralButton("Delete alert", (dialog, which) -> delete(symbol));
        }
        builder.show();
    }

    /** Every waiting alert, also of stocks that are not on the watchlist. */
    static void showList(Activity activity) {
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(activity, 20);
        list.setPadding(pad, Ui.dp(activity, 8), pad, Ui.dp(activity, 8));
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(list);
        Watcher watcher = new Watcher(alerts -> fill(activity, list, alerts));
        new LAlertDialogBuilder(activity).setTitle("Active alerts").setView(scroll)
                .setPositiveButton("Close", null)
                .setOnDismissListener(d -> watcher.stop())
                .show();
    }

    private static void fill(Activity activity, LinearLayout list, List<StockWatchData> alerts) {
        list.removeAllViews();
        if (alerts.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText(AppLanguage.tr("No active alerts. Set a price target for a stock, "
                    + "and we will notify you when it gets there."));
            empty.setTextSize(15);
            empty.setTextColor(activity.getColor(R.color.text_secondary));
            empty.setPadding(0, Ui.dp(activity, 12), 0, Ui.dp(activity, 12));
            list.addView(empty);
            return;
        }
        alerts.sort((a, b) -> display(a.symbol).compareTo(display(b.symbol)));
        for (StockWatchData alert : alerts) {
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.dp(activity, 56));
            boolean down = "BELOW".equals(alert.alertDirection);
            TextView name = new TextView(activity);
            name.setText("\u200E" + display(alert.symbol) + "  " + (down ? "\u2193" : "\u2191")
                    + " $" + price(alert.alertTargetPrice));
            name.setContentDescription(display(alert.symbol) + " "
                    + AppLanguage.tr(down ? "Alert when the price falls to or below"
                    : "Alert when the price rises to or above") + " "
                    + price(alert.alertTargetPrice));
            name.setTextSize(16);
            name.setTextColor(activity.getColor(R.color.text_primary));
            row.addView(name, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            android.widget.ImageButton remove = new android.widget.ImageButton(activity);
            remove.setImageResource(R.drawable.baseline_delete_24);
            remove.setBackground(null);
            remove.setColorFilter(activity.getColor(R.color.text_secondary));
            remove.setContentDescription(AppLanguage.tr("Delete alert"));
            remove.setOnClickListener(v -> delete(alert.symbol));
            row.addView(remove, new LinearLayout.LayoutParams(Ui.dp(activity, 48),
                    Ui.dp(activity, 48)));
            row.setOnClickListener(v -> edit(activity, alert.symbol, 0, 0, alert));
            list.addView(row);
        }
    }
}
