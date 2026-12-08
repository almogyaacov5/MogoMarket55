package com.mogomarket.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Tells the user when their savings funds moved to a new month. The server refreshes the funds
 * each morning once new monthly data is out (fundsMonthlyUpdate); this checks twice a day,
 * compares each fund's estimate with the one seen last time, and notifies only when a fund's
 * data month moved forward. The first run only records what is there.
 */
public class FundUpdateWorker extends Worker {

    private static final String TAG = "FundUpdate";
    private static final String WORK_NAME = "fund_update_notify";
    private static final String CHANNEL_ID = "fund_updates";
    private static final String KEY_SEEN = "fund_update_seen_";

    public FundUpdateWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    /** Safe to call repeatedly. */
    static void schedule(Context context) {
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                FundUpdateWorker.class, 12, TimeUnit.HOURS)
                .setConstraints(new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    @NonNull
    @Override
    @SuppressWarnings("unchecked")
    public Result doWork() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return Result.success();

        final DataSnapshot[] holder = new DataSnapshot[1];
        final CountDownLatch loaded = new CountDownLatch(1);
        FirebaseDatabase.getInstance().getReference("users").child(user.getUid()).child("funds")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        holder[0] = snapshot;
                        loaded.countDown();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        loaded.countDown();
                    }
                });
        try {
            if (!loaded.await(40, TimeUnit.SECONDS) || holder[0] == null) return Result.retry();
        } catch (InterruptedException e) {
            return Result.retry();
        }

        Map<String, double[]> now = new HashMap<>(); // key -> {period, estimate}
        double total = 0;
        for (DataSnapshot child : holder[0].getChildren()) {
            Object value = child.getValue();
            if (!(value instanceof Map) || child.getKey() == null) continue;
            SavingsFund f = SavingsFund.fromMap(child.getKey(), (Map<String, Object>) value);
            total += f.currentValue();
            if (f.market != null && f.market.estimatedPeriod > 0
                    && !Double.isNaN(f.market.estimatedValue) && f.market.estimatedValue > 0) {
                now.put(f.key, new double[]{f.market.estimatedPeriod, f.market.estimatedValue});
            }
        }

        Context context = getApplicationContext();
        SharedPreferences prefs = context.getSharedPreferences(MainActivity.PREFS_NAME,
                Context.MODE_PRIVATE);
        String seenKey = KEY_SEEN + user.getUid();
        String saved = prefs.getString(seenKey, null);
        if (saved != null) {
            Map<String, double[]> before = decode(saved);
            double change = 0;
            int period = 0;
            int moved = 0;
            for (Map.Entry<String, double[]> e : now.entrySet()) {
                double[] old = before.get(e.getKey());
                if (old == null || e.getValue()[0] <= old[0]) continue;
                change += e.getValue()[1] - old[1];
                period = Math.max(period, (int) e.getValue()[0]);
                moved++;
            }
            if (moved > 0) notifyUpdate(context, period, change, total);
        }
        prefs.edit().putString(seenKey, encode(now)).apply();
        return Result.success();
    }

    static String encode(Map<String, double[]> values) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, double[]> e : values.entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append('=').append((int) e.getValue()[0]).append(':')
                    .append(e.getValue()[1]);
        }
        return sb.toString();
    }

    static Map<String, double[]> decode(String s) {
        Map<String, double[]> out = new HashMap<>();
        for (String part : s.split(";")) {
            int eq = part.lastIndexOf('='), colon = part.lastIndexOf(':');
            if (eq <= 0 || colon <= eq) continue;
            try {
                out.put(part.substring(0, eq), new double[]{
                        Integer.parseInt(part.substring(eq + 1, colon)),
                        Double.parseDouble(part.substring(colon + 1))});
            } catch (NumberFormatException ignored) {
                // skip a damaged entry
            }
        }
        return out;
    }

    private static void notifyUpdate(Context context, int period, double change, double total) {
        AppLanguage.init(context);
        boolean he = AppLanguage.isHebrew();
        String month = SavingsFund.periodLabel(period);
        String sign = change >= 0 ? "+" : "-";
        String amount = sign + FundsFragment.ils(Math.abs(change));
        String title = he ? "הקופות עודכנו לנתוני " + month : "Your funds were updated to " + month;
        String text = he
                ? "שינוי בהערכה: " + amount + ". סך הכול בקופות: " + FundsFragment.ils(total) + "."
                : "Change in the estimate: " + amount + ". Total in funds: " + FundsFragment.ils(total) + ".";

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    he ? "עדכוני קופות" : "Fund updates", NotificationManager.IMPORTANCE_DEFAULT);
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
        Intent open = new Intent(context, SplashActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent pi = PendingIntent.getActivity(context, 4343, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true);
        try {
            NotificationManagerCompat.from(context).notify(4343, b.build());
        } catch (SecurityException e) {
            Log.w(TAG, "Notification permission is unavailable", e);
        }
        Log.i(TAG, String.format(Locale.US, "Notified %d change %.0f", period, change));
    }
}
