package com.mogomarket.app;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

/**
 * Receives the push message the server sends when a price alert is reached
 * (functions/alerts.js) and shows the notification, also while the app is closed.
 */
public class AlertMessagingService extends FirebaseMessagingService {
    private static final String TAG = "AlertMessaging";

    @Override
    public void onNewToken(@NonNull String token) {
        // The server must learn the new token, or alerts stop arriving.
        ServerAlerts.refresh(getApplicationContext());
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage message) {
        Map<String, String> data = message.getData();
        if ("daily_summary".equals(data.get("type"))) {
            SummaryWake.onPush(getApplicationContext());
            return;
        }
        if (!"price_alert".equals(data.get("type"))) return;
        boolean enabled = getSharedPreferences(PriceAlertScheduler.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(PriceAlertScheduler.KEY_ENABLED, false);
        if (!enabled) return;
        String symbol = data.get("symbol");
        if (symbol == null || symbol.isEmpty()) return;
        try {
            float target = Float.parseFloat(data.get("target"));
            float price = Float.parseFloat(data.get("price"));
            PriceAlertReceiver.createNotificationChannel(this);
            PriceAlertReceiver.sendNotification(this, symbol, target, price, data.get("direction"));
        } catch (RuntimeException e) {
            Log.w(TAG, "Bad price alert message", e);
        }
    }
}
