package com.mogomarket.app;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.Calendar;
import java.util.concurrent.TimeUnit;

/**
 * Safety net for the daily e-mail. The exact alarm can be delayed or dropped (Doze, battery
 * savers, a missing exact-alarm permission, a force stop). This check runs about every half hour:
 * if today's summary time has passed and today's summary was not sent, it sends it.
 */
public class DailySummaryCatchUpWorker extends Worker {

    private static final String WORK_NAME = "daily_summary_catch_up";
    /** Do not send a very late summary: the morning report is stale after this many hours. */
    private static final int MAX_LATE_HOURS = 12;

    public DailySummaryCatchUpWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    public static void ensureScheduled(Context context) {
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                DailySummaryCatchUpWorker.class, 30, TimeUnit.MINUTES).build();
        WorkManager.getInstance(context.getApplicationContext()).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    public static void cancel(Context context) {
        WorkManager.getInstance(context.getApplicationContext()).cancelUniqueWork(WORK_NAME);
    }

    /** True when the summary is due now and has not been sent today. */
    static boolean isDue(SharedPreferences prefs, Calendar now) {
        if (!prefs.getBoolean(DailySummaryEmailService.KEY_ENABLED, false)) return false;
        if (!DailySummaryEmailService.isSummaryDay(now.get(Calendar.DAY_OF_WEEK))) return false;
        if (DailySummaryEmailService.dayKey(now).equals(
                prefs.getString(DailySummaryEmailService.KEY_LAST_SENT_DAY, ""))) return false;
        Calendar scheduled = (Calendar) now.clone();
        scheduled.set(Calendar.HOUR_OF_DAY, prefs.getInt(DailySummaryEmailService.KEY_HOUR, 8));
        scheduled.set(Calendar.MINUTE, prefs.getInt(DailySummaryEmailService.KEY_MINUTE, 0));
        scheduled.set(Calendar.SECOND, 0);
        scheduled.set(Calendar.MILLISECOND, 0);
        long late = now.getTimeInMillis() - scheduled.getTimeInMillis();
        return late >= 0 && late <= TimeUnit.HOURS.toMillis(MAX_LATE_HOURS);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        SharedPreferences prefs = context.getSharedPreferences(
                DailySummaryEmailService.PREFS_NAME, Context.MODE_PRIVATE);
        if (isDue(prefs, Calendar.getInstance())) {
            DailySummaryEmailWorker.enqueueCatchUp(context);
        }
        return Result.success();
    }
}
