package com.mogomarket.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.Calendar;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Shows the daily summary inside the app: the first time the app is opened on a summary day
 * after the chosen send time. Once shown, it does not come back until the next day.
 */
final class DailySummaryInAppPresenter {

    private static final AtomicBoolean BUILDING = new AtomicBoolean(false);

    private DailySummaryInAppPresenter() {}

    /** True when the in-app summary is due now and has not been shown today. */
    static boolean isDue(SharedPreferences prefs, Calendar now) {
        if (!prefs.getBoolean(DailySummaryEmailService.KEY_ENABLED, false)) return false;
        if (!DailySummaryEmailService.wantsApp(prefs)) return false;
        if (!DailySummaryEmailService.isSummaryDay(now.get(Calendar.DAY_OF_WEEK))) return false;
        if (DailySummaryEmailService.dayKey(now).equals(
                prefs.getString(DailySummaryEmailService.KEY_LAST_SHOWN_DAY, ""))) return false;
        Calendar scheduled = (Calendar) now.clone();
        scheduled.set(Calendar.HOUR_OF_DAY, prefs.getInt(DailySummaryEmailService.KEY_HOUR, 8));
        scheduled.set(Calendar.MINUTE, prefs.getInt(DailySummaryEmailService.KEY_MINUTE, 0));
        scheduled.set(Calendar.SECOND, 0);
        scheduled.set(Calendar.MILLISECOND, 0);
        return now.getTimeInMillis() >= scheduled.getTimeInMillis();
    }

    static void showIfDue(Activity activity) {
        Context app = activity.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(
                DailySummaryEmailService.PREFS_NAME, Context.MODE_PRIVATE);
        if (!isDue(prefs, Calendar.getInstance())) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        if (!BUILDING.compareAndSet(false, true)) return;

        final String today = DailySummaryEmailService.dayKey(Calendar.getInstance());
        new Thread(() -> {
            try {
                long[] window = DailySummaryEmailService.defaultReportWindow();
                DailySummaryEmailService.Built built = DailySummaryEmailService.buildSummary(
                        app, user, window[0], window[1], false, false);
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    // Mark as shown only now, so a failed build tries again on the next open.
                    prefs.edit().putString(DailySummaryEmailService.KEY_LAST_SHOWN_DAY, today)
                            .apply();
                    show(activity, built);
                });
            } catch (Exception ignored) {
                // Offline or no data: try again at the next app open.
            } finally {
                BUILDING.set(false);
            }
        }, "daily-summary-in-app").start();
    }

    /**
     * The summary is written in the e-mail's light colors; in the app's dark mode swap them for
     * the dark palette. The e-mail itself stays light.
     */
    static String themedHtml(String html, boolean dark) {
        if (!dark) return html;
        return html
                // Tables take their text color from the body, so set it there too.
                .replace("background:#f3f4f6;", "background:#07090D;color:#F5F7FA;")
                .replace("color:#111827", "color:#F5F7FA")
                .replace("background:#ffffff", "background:#121720")
                .replace("background:#e5e7eb", "background:#27303B")
                .replace("solid #e5e7eb", "solid #27303B")
                .replace("#6b7280", "#96A3B5")
                .replace("#0891b2", "#22D3EE")
                .replace("#16a34a", "#10B981")
                .replace("#dc2626", "#FB5A75");
    }

    private static void show(Activity activity, DailySummaryEmailService.Built built) {
        boolean dark = activity.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(MainActivity.KEY_THEME, true);
        int background = dark ? Color.parseColor("#07090D") : Color.WHITE;
        Dialog dialog = new Dialog(activity, dark
                ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(background);

        WebView web = new WebView(activity);
        web.setBackgroundColor(background);
        web.getSettings().setJavaScriptEnabled(false);
        web.loadDataWithBaseURL(null, themedHtml(built.rendered.html, dark),
                "text/html", "UTF-8", null);
        root.addView(web, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button close = new Button(activity);
        close.setText(AppLanguage.tr("Close"));
        close.setOnClickListener(v -> dialog.dismiss());
        root.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog.setContentView(root);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
    }
}
