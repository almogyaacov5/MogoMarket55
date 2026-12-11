package com.mogomarket.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;

import androidx.annotation.NonNull;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Tells users that a newer version is on Google Play. The notice is written in app-update.json at
 * the root of the repository, so editing that file on GitHub is enough and no release is needed.
 */
final class AppUpdateNotice {

    private static final String FILE_URL =
            "https://raw.githubusercontent.com/almogyaacov5/MogoMarket55/main/app-update.json";
    private static final String PREFS = "app_update_notice";
    private static final String KEY_SHOWN_CODE = "shown_code";
    private static final String KEY_SHOWN_DAY = "shown_day";
    private static final long CHECK_EVERY_MS = 60 * 60 * 1000L;

    private static final OkHttpClient CLIENT = new OkHttpClient();
    private static long checkedAt;

    private AppUpdateNotice() {}

    static void check(Activity activity) {
        if (checkedAt != 0 && SystemClock.elapsedRealtime() - checkedAt < CHECK_EVERY_MS) return;
        CLIENT.newCall(new Request.Builder().url(FILE_URL).build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                // Offline: try again at the next app open.
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response)
                    throws IOException {
                try (Response closing = response) {
                    if (!closing.isSuccessful() || closing.body() == null) return;
                    String json = closing.body().string();
                    activity.runOnUiThread(() -> {
                        checkedAt = SystemClock.elapsedRealtime();
                        showFrom(activity, json);
                    });
                }
            }
        });
    }

    /** At most once a day for each announced version. */
    static boolean shouldShow(long latest, long installed, long shownCode,
                              String shownDay, String today) {
        return latest > installed && !(latest == shownCode && today.equals(shownDay));
    }

    static void showFrom(Activity activity, String json) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        long latest;
        String message;
        try {
            JSONObject notice = new JSONObject(json);
            latest = notice.optLong("latestVersionCode", 0);
            message = notice.optString(AppLanguage.isHebrew() ? "messageHe" : "messageEn", "")
                    .trim();
        } catch (JSONException e) {
            return;
        }
        SharedPreferences prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String today = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        if (!shouldShow(latest, BuildConfig.VERSION_CODE, prefs.getLong(KEY_SHOWN_CODE, 0),
                prefs.getString(KEY_SHOWN_DAY, ""), today)) {
            return;
        }
        prefs.edit().putLong(KEY_SHOWN_CODE, latest).putString(KEY_SHOWN_DAY, today).apply();
        // A plain builder: the message is shown exactly as written, with no auto translation.
        new AlertDialog.Builder(activity)
                .setTitle(AppLanguage.tr("Update available"))
                .setMessage(message.isEmpty()
                        ? AppLanguage.tr("A new version of the app is available.") : message)
                .setPositiveButton(AppLanguage.tr("Update"), (dialog, which) -> openStore(activity))
                .setNegativeButton(AppLanguage.tr("Later"), null)
                .show();
    }

    private static void openStore(Activity activity) {
        String id = BuildConfig.APPLICATION_ID;
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=" + id)).setPackage("com.android.vending"));
        } catch (ActivityNotFoundException noStore) {
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=" + id)));
            } catch (ActivityNotFoundException noBrowser) {
                AppLanguage.toast(activity, "Could not open Google Play",
                        android.widget.Toast.LENGTH_LONG).show();
            }
        }
    }
}
