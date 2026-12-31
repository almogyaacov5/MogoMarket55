package com.mogomarket.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.functions.FirebaseFunctions;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;
import java.util.TimeZone;

/**
 * Tells the server when the daily summary is wanted, so it can wake the phone with a push
 * message at that hour (functions/summary.js). The phone's own alarm stays the first trigger;
 * this one helps on phones that hold back the alarms of apps that are not in use.
 */
final class SummaryWake {
    private static final String STATE = "summary_wake_state"; // per phone, not synced
    private static final long RESEND_AFTER_MS = 24L * 60 * 60 * 1000;

    private SummaryWake() {}

    static void sync(Context context) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.isAnonymous()) return;
        SharedPreferences prefs = context.getSharedPreferences(
                DailySummaryEmailService.PREFS_NAME, Context.MODE_PRIVATE);
        Map<String, Object> data = new HashMap<>();
        // A summary shown inside the app needs no wake-up.
        data.put("enabled", prefs.getBoolean(DailySummaryEmailService.KEY_ENABLED, false)
                && DailySummaryEmailService.wantsEmail(prefs));
        data.put("hour", prefs.getInt(DailySummaryEmailService.KEY_HOUR, 8));
        data.put("minute", prefs.getInt(DailySummaryEmailService.KEY_MINUTE, 0));
        data.put("timeZone", TimeZone.getDefault().getID());

        SharedPreferences state = context.getSharedPreferences(STATE, Context.MODE_PRIVATE);
        String signature = user.getUid() + data;
        if (signature.equals(state.getString("signature", null))
                && System.currentTimeMillis() - state.getLong("at", 0) < RESEND_AFTER_MS) return;
        FirebaseFunctions.getInstance().getHttpsCallable("syncSummarySchedule").call(data)
                .addOnSuccessListener(r -> state.edit().putString("signature", signature)
                        .putLong("at", System.currentTimeMillis()).apply())
                // Not deployed yet or offline: the alarm on the phone still works.
                .addOnFailureListener(e -> Log.i("SummaryWake", "Not saved on the server", e));
    }

    /** A push arrived: send today's summary unless it is already out. */
    static void onPush(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(
                DailySummaryEmailService.PREFS_NAME, Context.MODE_PRIVATE);
        if (DailySummaryCatchUpWorker.isDue(prefs, Calendar.getInstance())) {
            DailySummaryEmailWorker.enqueueCatchUp(context);
        }
    }
}
