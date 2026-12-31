package com.mogomarket.app;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The picture of a shared trade or portfolio. The same card is sent outside the app and shown
 * to whoever receives a trade inside it.
 */
final class TradeShareCard {

    /** One trade on the card. */
    static final class Row {
        String symbol = "";
        String name = "";
        double shares, entry, current, pnlAmount, pnlPercent;
    }

    private static final int WIDTH = 1080;
    private static final int MARGIN = 56;
    private static final int MAX_ROWS = 30;
    private static final int ROW_HEIGHT = 168;

    private static final int GOLD = 0xFFFFB84D;
    private static final int WHITE = 0xFFF5F7FA;
    private static final int GREY = 0xFF96A3B5;
    private static final int PANEL = 0xFF1A2333;
    private static final int GAIN = 0xFF22C55E;
    private static final int LOSS = 0xFFEF4444;

    private TradeShareCard() {}

    static Row row(StockData stock) {
        Row row = new Row();
        row.symbol = stock.symbol == null ? "" : stock.symbol;
        row.name = stock.name == null ? "" : stock.name.trim();
        // In today's units, so entry, price and shares agree after a split.
        row.entry = stock.currentPrice > 0 && stock.buyPrice > 0
                ? stock.adjustedBuyPrice() : stock.buyPrice;
        row.current = stock.currentPrice > 0 ? stock.currentPrice : stock.buyPrice;
        double split = stock.splitFactor > 0 ? stock.splitFactor : 1;
        row.shares = stock.shares > 0 ? stock.shares * split
                : row.entry > 0 ? stock.tradeAmount / row.entry : 0;
        row.pnlAmount = (row.current - row.entry) * row.shares;
        row.pnlPercent = row.entry > 0 ? (row.current - row.entry) / row.entry * 100.0 : 0;
        return row;
    }

    /** The return of all the trades together, in percent of what they cost. */
    static double totalPercent(List<Row> rows) {
        double cost = 0, profit = 0;
        for (Row row : rows) {
            cost += row.entry * row.shares;
            profit += row.pnlAmount;
        }
        return cost > 0 ? profit / cost * 100.0 : 0;
    }

    static String percent(double value) {
        return String.format(Locale.US, "%+.2f%%", value);
    }

    private static String price(double value) {
        return String.format(Locale.US, "$%,.2f", value);
    }

    private static String signedPrice(double value) {
        return (value >= 0 ? "+" : "-") + price(Math.abs(value));
    }

    private static String count(double shares) {
        String text = String.format(Locale.US, "%,.4f", shares);
        return text.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /**
     * @param heading  what is shared, for example "My Mogo Market portfolio"
     * @param sender   who sent it, or null for the user's own share
     * @param cash     cash in the portfolio, or null to leave it out
     * @param asList   true lays the trades out as a list even when there is only one
     */
    static Bitmap draw(String heading, @Nullable String sender, List<Row> rows,
                       @Nullable Double cash, boolean asList) {
        boolean single = rows.size() == 1 && !asList;
        int shown = Math.min(rows.size(), MAX_ROWS);
        int top = sender == null ? 250 : 305;
        int body = single ? 700
                : 220 + shown * (ROW_HEIGHT + 16) + (rows.size() > shown ? 60 : 0);
        int height = top + body + 130;
        Bitmap bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        paint.setShader(new LinearGradient(0, 0, WIDTH, height, 0xFF0B0F17, 0xFF16213A,
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, WIDTH, height, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3);
        paint.setColor((GOLD & 0x00FFFFFF) | 0x88000000);
        canvas.drawRoundRect(new RectF(20, 20, WIDTH - 20, height - 20), 44, 44, paint);
        paint.setStyle(Paint.Style.FILL);

        text(canvas, paint, "MOGO MARKET", MARGIN, 116, 42, GOLD, true, Paint.Align.LEFT);
        text(canvas, paint, new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(new Date()),
                WIDTH - MARGIN, 116, 32, GREY, false, Paint.Align.RIGHT);
        text(canvas, paint, AppLanguage.tr(heading), WIDTH / 2f, 200, 48, WHITE, true,
                Paint.Align.CENTER);
        if (sender != null) {
            text(canvas, paint, sender, WIDTH / 2f, 258, 34, GREY, false, Paint.Align.CENTER);
        }

        if (single) {
            drawSingle(canvas, paint, rows.get(0), top);
        } else {
            drawList(canvas, paint, rows, shown, cash, top);
        }

        text(canvas, paint, AppLanguage.tr("Shared from Mogo Market"), WIDTH / 2f, height - 62,
                30, GREY, false, Paint.Align.CENTER);
        return bitmap;
    }

    private static void drawSingle(Canvas canvas, Paint paint, Row row, int top) {
        float middle = WIDTH / 2f;
        int color = row.pnlPercent >= 0 ? GAIN : LOSS;
        text(canvas, paint, row.symbol, middle, top + 110, 120, WHITE, true, Paint.Align.CENTER);
        if (!row.name.isEmpty() && !row.name.equalsIgnoreCase(row.symbol)) {
            text(canvas, paint, row.name, middle, top + 168, 34, GREY, false, Paint.Align.CENTER);
        }
        paint.setColor((color & 0x00FFFFFF) | 0x26000000);
        canvas.drawRoundRect(new RectF(MARGIN, top + 210, WIDTH - MARGIN, top + 450), 36, 36,
                paint);
        text(canvas, paint, percent(row.pnlPercent), middle, top + 345, 124, color, true,
                Paint.Align.CENTER);
        text(canvas, paint, signedPrice(row.pnlAmount), middle, top + 418, 48, color, false,
                Paint.Align.CENTER);

        String[] labels = {"Entry price", "Last price", "Number of shares"};
        String[] values = {price(row.entry), price(row.current), count(row.shares)};
        float gap = 20;
        float width = (WIDTH - 2 * MARGIN - 2 * gap) / 3f;
        for (int i = 0; i < 3; i++) {
            float left = MARGIN + i * (width + gap);
            paint.setColor(PANEL);
            canvas.drawRoundRect(new RectF(left, top + 490, left + width, top + 660), 28, 28, paint);
            text(canvas, paint, AppLanguage.tr(labels[i]), left + width / 2f, top + 550, 30, GREY,
                    false, Paint.Align.CENTER);
            text(canvas, paint, values[i], left + width / 2f, top + 622, 44, WHITE, true,
                    Paint.Align.CENTER);
        }
    }

    private static void drawList(Canvas canvas, Paint paint, List<Row> rows, int shown,
                                 @Nullable Double cash, int top) {
        float middle = WIDTH / 2f;
        double total = totalPercent(rows);
        text(canvas, paint, percent(total), middle, top + 90, 96, total >= 0 ? GAIN : LOSS, true,
                Paint.Align.CENTER);
        String summary = AppLanguage.tr("Open trades") + ": " + rows.size();
        if (cash != null) summary += "   |   " + AppLanguage.tr("Cash") + ": " + price(cash);
        text(canvas, paint, summary, middle, top + 156, 34, GREY, false, Paint.Align.CENTER);

        float y = top + 200;
        for (int i = 0; i < shown; i++) {
            Row row = rows.get(i);
            int color = row.pnlPercent >= 0 ? GAIN : LOSS;
            paint.setColor(PANEL);
            canvas.drawRoundRect(new RectF(MARGIN, y, WIDTH - MARGIN, y + ROW_HEIGHT), 30, 30,
                    paint);
            paint.setColor(color);
            canvas.drawRoundRect(new RectF(MARGIN, y + 28, MARGIN + 10, y + ROW_HEIGHT - 28), 5, 5,
                    paint);
            float left = MARGIN + 40;
            float right = WIDTH - MARGIN - 36;
            text(canvas, paint, row.symbol, left, y + 76, 56, WHITE, true, Paint.Align.LEFT);
            text(canvas, paint, price(row.entry) + "  →  " + price(row.current), left,
                    y + 130, 32, GREY, false, Paint.Align.LEFT);
            text(canvas, paint, percent(row.pnlPercent), right, y + 80, 52, color, true,
                    Paint.Align.RIGHT);
            text(canvas, paint, signedPrice(row.pnlAmount), right, y + 130, 32, color, false,
                    Paint.Align.RIGHT);
            y += ROW_HEIGHT + 16;
        }
        if (rows.size() > shown) {
            text(canvas, paint, "+" + (rows.size() - shown), middle, y + 34, 36, GREY, true,
                    Paint.Align.CENTER);
        }
    }

    private static void text(Canvas canvas, Paint paint, String value, float x, float y,
                             float size, int color, boolean bold, Paint.Align align) {
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setTextAlign(align);
        // Long names and e-mail addresses are squeezed instead of leaving the card.
        float width = paint.measureText(value);
        float room = WIDTH - 2 * MARGIN;
        if (width > room) paint.setTextSize(size * room / width);
        canvas.drawText(value, x, y, paint);
    }

    /** Opens the phone's share sheet with the card as a picture. */
    static void share(Context context, Bitmap card, String caption) throws IOException {
        File folder = new File(context.getCacheDir(), "shared");
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("Could not create " + folder);
        }
        File file = new File(folder, "mogo-trade.png");
        try (OutputStream out = new FileOutputStream(file)) {
            card.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        Uri uri = FileProvider.getUriForFile(context,
                context.getPackageName() + ".screenshots", file);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("image/png");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.putExtra(Intent.EXTRA_TEXT, caption);
        send.setClipData(ClipData.newRawUri(caption, uri));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        context.startActivity(Intent.createChooser(send, "Share trades"));
    }
}
