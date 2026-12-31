package com.mogomarket.app;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

/** Builds and e-mails the daily summary in the background (with retries on failure). */
public class DailySummaryEmailWorker extends Worker {

    private static final String KEY_MANUAL = "manual";
    private static final String KEY_NOTIFY = "notify";
    private static final String KEY_WEEKLY = "weekly";
    private static final String KEY_PERIOD_DAYS = "period_days";
    private static final int MAX_ATTEMPTS = 3;

    public DailySummaryEmailWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    public static void enqueue(Context context, boolean force) {
        schedule(context, false, false, false, "daily_summary_scheduled");
    }

    /** From the catch-up check: KEEP, so it never doubles a send that is already queued. */
    public static void enqueueCatchUp(Context context) {
        schedule(context, false, false, false, "daily_summary_scheduled",
                ExistingWorkPolicy.KEEP);
    }

    public static void enqueueManual(Context context, boolean showSuccessNotification) {
        schedule(context, true, showSuccessNotification, false, "daily_summary_manual");
    }

    public static void enqueueWeekly(Context context) {
        schedule(context, false, false, true, "weekly_summary_scheduled");
    }

    public static void enqueueWeeklyManual(Context context, boolean showSuccessNotification) {
        schedule(context, true, showSuccessNotification, true, "weekly_summary_manual");
    }

    private static void schedule(Context context, boolean manual, boolean notify, boolean weekly,
                                 String name) {
        schedule(context, manual, notify, weekly, name, ExistingWorkPolicy.REPLACE);
    }

    /** A summary of the last {@code days} days, chosen by the user. */
    public static void enqueuePeriod(Context context, int days) {
        schedule(context, true, true, true, "period_summary_manual",
                ExistingWorkPolicy.REPLACE, days);
    }

    private static void schedule(Context context, boolean manual, boolean notify, boolean weekly,
                                 String name, ExistingWorkPolicy policy) {
        schedule(context, manual, notify, weekly, name, policy, 0);
    }

    private static void schedule(Context context, boolean manual, boolean notify, boolean weekly,
                                 String name, ExistingWorkPolicy policy, int periodDays) {
        Data input = new Data.Builder()
                .putInt(KEY_PERIOD_DAYS, periodDays)
                .putBoolean(KEY_MANUAL, manual)
                .putBoolean(KEY_NOTIFY, notify)
                .putBoolean(KEY_WEEKLY, weekly)
                .build();
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(DailySummaryEmailWorker.class)
                .setInputData(input)
                .setConstraints(new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED).build())
                // Runs at once even when the phone is idle, as far as Android's quota allows.
                .setExpedited(androidx.work.OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 2, TimeUnit.MINUTES)
                .build();
        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniqueWork(name, policy, request);
    }

    /** Needed for expedited work on Android 11 and older. */
    @NonNull
    @Override
    public androidx.work.ForegroundInfo getForegroundInfo() {
        return new androidx.work.ForegroundInfo(1004,
                DailySummaryEmailService.sendingNotification(getApplicationContext()));
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        boolean manual = getInputData().getBoolean(KEY_MANUAL, false);
        boolean notify = getInputData().getBoolean(KEY_NOTIFY, false);
        boolean weekly = getInputData().getBoolean(KEY_WEEKLY, false);

        // Scheduled daily summary set to "in the app" only: nothing to e-mail.
        if (!manual && !weekly && !DailySummaryEmailService.wantsEmail(
                context.getSharedPreferences(DailySummaryEmailService.PREFS_NAME,
                        Context.MODE_PRIVATE))) {
            return Result.success();
        }

        int periodDays = getInputData().getInt(KEY_PERIOD_DAYS, 0);
        long[] window = periodDays > 0 ? DailySummaryEmailService.periodWindow(periodDays)
                : weekly ? DailySummaryEmailService.weeklyReportWindow()
                : DailySummaryEmailService.defaultReportWindow();
        boolean sent = DailySummaryEmailService.sendSummaryNow(
                context, window[0], window[1], notify, weekly, periodDays > 0);
        if (sent) {
            if (!manual && !weekly) {
                // Lets the catch-up check know today's scheduled summary is already out.
                context.getSharedPreferences(DailySummaryEmailService.PREFS_NAME,
                                Context.MODE_PRIVATE).edit()
                        .putString(DailySummaryEmailService.KEY_LAST_SENT_DAY,
                                DailySummaryEmailService.dayKey(java.util.Calendar.getInstance()))
                        .apply();
            }
            return Result.success();
        }

        if (manual || getRunAttemptCount() + 1 >= MAX_ATTEMPTS) {
            DailySummaryEmailService.showFailureNotification(context, weekly);
            return Result.failure();
        }
        return Result.retry();
    }
}
