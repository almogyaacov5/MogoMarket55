package com.mogomarket.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.firebase.database.DatabaseReference;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * The picture that is saved with a new trade: the last year of daily prices, a line at the buy
 * price, and the 150-day average when the user wants it. Kept in the app's own storage.
 */
final class TradeChartImage {
    static final String KEY_ENABLED = "trade_chart_picture";
    static final String KEY_AVERAGE = "trade_chart_picture_ma150";
    private static final int WIDTH = 1200;
    private static final int HEIGHT = 750;
    private static final int SHOWN_DAYS = 252;
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .callTimeout(20, TimeUnit.SECONDS).build();

    private TradeChartImage() { }

    static boolean enabled(SharedPreferences prefs) {
        return prefs.getBoolean(KEY_ENABLED, true);
    }

    /** Follows the chart until the user chooses otherwise. */
    static boolean withAverage(SharedPreferences prefs) {
        return prefs.getBoolean(KEY_AVERAGE, prefs.getBoolean("chart_show_ma150", false));
    }

    /** The trade is already saved; a missing connection only means there is no picture. */
    static void attach(Context context, DatabaseReference userRef, String tradePath,
                       String symbol, double buyPrice) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(MainActivity.PREFS_NAME,
                Context.MODE_PRIVATE);
        if (!enabled(prefs) || !(buyPrice > 0)) return;
        boolean average = withAverage(prefs);
        new Thread(() -> {
            File file = null;
            try {
                List<Long> times = new ArrayList<>();
                List<Float> closes = new ArrayList<>();
                load(symbol, times, closes);
                if (closes.size() < 2) return;
                Bitmap picture = draw(PriceAlerts.display(symbol), times, closes, buyPrice, average);
                file = File.createTempFile("trade-chart", ".jpg", app.getCacheDir());
                try (FileOutputStream out = new FileOutputStream(file)) {
                    picture.compress(Bitmap.CompressFormat.JPEG, 90, out);
                }
                picture.recycle();
            } catch (Exception e) {
                Log.w("TradeChartImage", "No chart picture for " + symbol, e);
                return;
            }
            File saved = file;
            new Handler(Looper.getMainLooper()).post(() -> TradeScreenshotStorage.saveAndAttach(
                    app, Uri.fromFile(saved), userRef, tradePath, (ok, message) -> saved.delete()));
        }).start();
    }

    private static void load(String symbol, List<Long> times, List<Float> closes) throws Exception {
        boolean crypto = symbol.contains(":");
        String url = crypto ? ApiConfig.BINANCE_KLINES + PriceAlerts.display(symbol)
                + "&interval=1d&limit=1000"
                : ApiConfig.YAHOO_CHART + ApiConfig.encode(symbol).replace("+", "%20")
                + "?interval=1d&range=2y&includePrePost=false";
        String body;
        try (Response r = CLIENT.newCall(new Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0").build()).execute()) {
            if (!r.isSuccessful() || r.body() == null) throw new java.io.IOException("HTTP " + r.code());
            body = r.body().string();
        }
        if (crypto) {
            JSONArray days = new JSONArray(body);
            for (int i = 0; i < days.length(); i++) {
                times.add(days.getJSONArray(i).getLong(0));
                closes.add(Float.parseFloat(days.getJSONArray(i).getString(4)));
            }
            return;
        }
        JSONObject item = new JSONObject(body).getJSONObject("chart").getJSONArray("result")
                .getJSONObject(0);
        JSONArray t = item.getJSONArray("timestamp");
        JSONArray c = item.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0)
                .getJSONArray("close");
        for (int i = 0; i < t.length(); i++) {
            if (c.isNull(i)) continue;
            times.add(t.getLong(i) * 1000L);
            closes.add((float) c.getDouble(i));
        }
        if (closes.isEmpty()) return;
        double[] day = ChartFeed.missingDay(times.get(times.size() - 1),
                closes.get(closes.size() - 1), item.optJSONObject("meta"));
        if (day != null) {
            times.add((long) day[0]);
            closes.add((float) day[4]);
        }
    }

    static Bitmap draw(String symbol, List<Long> times, List<Float> closes, double buyPrice,
                       boolean average) {
        int n = closes.size();
        int start = Math.max(0, n - SHOWN_DAYS);
        TreeMap<Long, Float> averages = average
                ? ChartFeed.average(times, closes, ChartFeed.MA_DAYS) : new TreeMap<>();
        double low = buyPrice, high = buyPrice;
        for (int i = start; i < n; i++) {
            low = Math.min(low, closes.get(i));
            high = Math.max(high, closes.get(i));
            Float a = averages.get(times.get(i));
            if (a == null) continue;
            low = Math.min(low, a);
            high = Math.max(high, a);
        }
        double pad = Math.max((high - low) * 0.08, high * 0.002);
        low -= pad;
        high += pad;
        float left = 40, right = WIDTH - 150, top = 130, bottom = HEIGHT - 60;

        Bitmap bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.RGB_565);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(0xFF0B0F16);
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setTextSize(24);
        Paint grid = new Paint();
        grid.setColor(0xFF1E2633);
        for (int i = 0; i <= 4; i++) {
            double price = low + (high - low) * i / 4;
            float y = (float) (bottom - (bottom - top) * i / 4);
            canvas.drawLine(left, y, right, y, grid);
            text.setColor(0xFF8D9AAE);
            canvas.drawText(PriceAlerts.price((float) price), right + 10, y + 8, text);
        }
        SimpleDateFormat date = new SimpleDateFormat("MM/dd/yy", Locale.US);
        canvas.drawText(date.format(new Date(times.get(start))), left, HEIGHT - 20, text);
        String last = date.format(new Date(times.get(n - 1)));
        canvas.drawText(last, right - text.measureText(last), HEIGHT - 20, text);

        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(4);
        Path price = new Path();
        Path mean = new Path();
        boolean meanStarted = false;
        for (int i = start; i < n; i++) {
            float x = left + (right - left) * (i - start) / Math.max(1, n - 1 - start);
            float y = (float) (bottom - (closes.get(i) - low) / (high - low) * (bottom - top));
            if (i == start) price.moveTo(x, y); else price.lineTo(x, y);
            Float a = averages.get(times.get(i));
            if (a == null) continue;
            float ay = (float) (bottom - (a - low) / (high - low) * (bottom - top));
            if (meanStarted) mean.lineTo(x, ay); else mean.moveTo(x, ay);
            meanStarted = true;
        }
        line.setColor(0xFF22D3EE);
        canvas.drawPath(price, line);
        line.setColor(0xFFFFB74D);
        line.setStrokeWidth(3);
        canvas.drawPath(mean, line);
        float buyY = (float) (bottom - (buyPrice - low) / (high - low) * (bottom - top));
        line.setColor(0xFF34D399);
        line.setPathEffect(new DashPathEffect(new float[]{16, 10}, 0));
        Path buy = new Path();
        buy.moveTo(left, buyY);
        buy.lineTo(right, buyY);
        canvas.drawPath(buy, line);

        text.setColor(0xFFFFFFFF);
        text.setTextSize(40);
        text.setFakeBoldText(true);
        canvas.drawText(symbol, left, 55, text);
        text.setFakeBoldText(false);
        text.setTextSize(26);
        text.setColor(0xFF34D399);
        String bought = AppLanguage.tr("Buy price") + " \u200E$" + PriceAlerts.price((float) buyPrice)
                + "\u200E";
        canvas.drawText(bought, left, 100, text);
        if (average) {
            Map.Entry<Long, Float> now = averages.lastEntry();
            text.setColor(0xFFFFB74D);
            canvas.drawText(now == null ? AppLanguage.tr("Fewer than 150 days of prices")
                    : AppLanguage.tr(buyPrice >= now.getValue() ? "Above the 150-day average"
                    : "Below the 150-day average") + " \u200E$" + PriceAlerts.price(now.getValue())
                    + "\u200E", left + text.measureText(bought) + 50, 100, text);
        }
        return bitmap;
    }
}
