package com.mogomarket.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * The measuring arrow on top of the price chart. The chart screen picks the two points with the +
 * and hands the finished measurement here; this view only draws it. While the arrow is being set
 * up it lets every touch through to the chart (the + is dragged there). Once it is shown, a tap
 * puts it away.
 */
public class MeasureOverlay extends View {

    /** What the two chosen points mean on the chart. */
    static final class Measurement {
        float x1, y1, x2, y2;
        boolean up;
        String change = "";
        String span = "";
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;

    private Runnable onClose;
    private Measurement measurement;
    private boolean finished;

    public MeasureOverlay(Context context) {
        this(context, null);
    }

    public MeasureOverlay(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1.5f * density);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(0xFFFFFFFF);
        text.setTextSize(13f * context.getResources().getDisplayMetrics().scaledDensity);
        text.setFakeBoldText(true);
    }

    void start(Runnable onClose) {
        this.onClose = onClose;
        measurement = null;
        finished = false;
        setVisibility(VISIBLE);
        invalidate();
    }

    /** Draws the arrow from the start to where the + is now. */
    void show(Measurement m) {
        measurement = m;
        invalidate();
    }

    /** The end point is chosen: from now on a tap closes the arrow. */
    void finish() {
        finished = true;
        invalidate();
    }

    void stop() {
        measurement = null;
        finished = false;
        setVisibility(GONE);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!finished) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP && onClose != null) {
            onClose.run();
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Measurement m = measurement;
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
