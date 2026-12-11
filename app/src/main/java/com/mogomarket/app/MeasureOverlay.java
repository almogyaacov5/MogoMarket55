package com.mogomarket.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.Nullable;

/**
 * The ruler on top of the price chart: drag from one candle to another (or tap each of the two)
 * to see the change between them. A tap after that puts the ruler away. While it is up it takes
 * every touch, so the chart underneath cannot move away from the measurement.
 */
public class MeasureOverlay extends View {

    /** What the two touched points mean on the chart. */
    static final class Measurement {
        float x1, y1, x2, y2;
        boolean up;
        String change = "";
        String span = "";
    }

    interface Measurer {
        /** The measurement between two points of this view, or null with no chart data. */
        @Nullable Measurement measure(float x1, float y1, float x2, float y2);
    }

    private static final int NONE = 0;
    private static final int PLACING = 1;
    private static final int DONE = 2;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final float slop;

    private Measurer measurer;
    private Runnable onClose;
    private int state = NONE;
    private float startX, startY, endX, endY, downX, downY;
    private boolean dragging;

    public MeasureOverlay(Context context) {
        this(context, null);
    }

    public MeasureOverlay(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1.5f * density);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(0xFFFFFFFF);
        text.setTextSize(13f * context.getResources().getDisplayMetrics().scaledDensity);
        text.setFakeBoldText(true);
    }

    void start(Measurer measurer, Runnable onClose) {
        this.measurer = measurer;
        this.onClose = onClose;
        state = NONE;
        setVisibility(VISIBLE);
        invalidate();
    }

    void stop() {
        state = NONE;
        setVisibility(GONE);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX(), y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                downX = x;
                downY = y;
                dragging = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.hypot(x - downX, y - downY) < slop) return true;
                dragging = true;
                if (state != PLACING) {
                    startX = downX;
                    startY = downY;
                    state = PLACING;
                }
                endX = x;
                endY = y;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    state = DONE;
                } else if (state == NONE) {
                    startX = endX = x;
                    startY = endY = y;
                    state = PLACING;
                } else if (state == PLACING) {
                    endX = x;
                    endY = y;
                    state = DONE;
                } else if (onClose != null) {
                    onClose.run();
                }
                invalidate();
                return true;
            default:
                return true;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (state == NONE || measurer == null) return;
        Measurement m = measurer.measure(startX, startY, endX, endY);
        if (m == null) return;
        int color = m.up ? 0xFF22C55E : 0xFFEF4444;
        fill.setColor((color & 0x00FFFFFF) | 0x33000000);
        canvas.drawRect(Math.min(m.x1, m.x2), Math.min(m.y1, m.y2),
                Math.max(m.x1, m.x2), Math.max(m.y1, m.y2), fill);
        line.setColor(color);
        float midX = (m.x1 + m.x2) / 2f, midY = (m.y1 + m.y2) / 2f;
        arrow(canvas, midX, m.y1, midX, m.y2);   // price
        arrow(canvas, m.x1, midY, m.x2, midY);   // time
        fill.setColor(color);
        canvas.drawCircle(m.x1, m.y1, 4f * density, fill);
        canvas.drawCircle(m.x2, m.y2, 4f * density, fill);

        float pad = 8f * density;
        float row = text.getTextSize() * 1.35f;
        float width = Math.max(text.measureText(m.change), text.measureText(m.span)) + 2 * pad;
        float height = 2 * row + pad;
        float left = Math.max(pad, Math.min(midX - width / 2f, getWidth() - width - pad));
        // Above the box for a rise and below it for a fall, kept on screen.
        float top = m.up ? Math.min(m.y1, m.y2) - height - pad : Math.max(m.y1, m.y2) + pad;
        top = Math.max(pad, Math.min(top, getHeight() - height - pad));
        RectF label = new RectF(left, top, left + width, top + height);
        canvas.drawRoundRect(label, 8f * density, 8f * density, fill);
        float baseline = top + pad / 2f + text.getTextSize();
        canvas.drawText(m.change, label.centerX(), baseline, text);
        canvas.drawText(m.span, label.centerX(), baseline + row, text);
    }

    private void arrow(Canvas canvas, float fromX, float fromY, float toX, float toY) {
        canvas.drawLine(fromX, fromY, toX, toY, line);
        float length = (float) Math.hypot(toX - fromX, toY - fromY);
        float head = 8f * density;
        if (length < head) return;
        double angle = Math.atan2(toY - fromY, toX - fromX);
        Path path = new Path();
        path.moveTo((float) (toX - head * Math.cos(angle - Math.PI / 6)),
                (float) (toY - head * Math.sin(angle - Math.PI / 6)));
        path.lineTo(toX, toY);
        path.lineTo((float) (toX - head * Math.cos(angle + Math.PI / 6)),
                (float) (toY - head * Math.sin(angle + Math.PI / 6)));
        canvas.drawPath(path, line);
    }
}
