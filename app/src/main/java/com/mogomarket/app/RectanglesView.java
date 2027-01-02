package com.mogomarket.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The rectangles drawn on the chart: a see-through fill with a frame, inside the price area. */
public class RectanglesView extends View {
    static final class Box {
        final RectF area;
        final int color;
        /** Line width in dp and 0 solid, 1 dashed, 2 dotted, as for the other drawings. */
        final float width;
        final int style;

        Box(RectF area, int color, float width, int style) {
            this.area = area;
            this.color = color;
            this.width = width;
            this.style = style;
        }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Box> boxes = new ArrayList<>();
    private final RectF clip = new RectF();
    private String shown = "";

    public RectanglesView(Context context) {
        this(context, null);
    }

    public RectanglesView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    /** Redraws only when something changed: this is asked on every frame of the window. */
    void show(List<Box> next, RectF priceArea) {
        StringBuilder key = new StringBuilder(priceArea.toShortString());
        for (Box b : next) {
            key.append(b.area.toShortString()).append(b.color).append(',').append(b.width)
                    .append(',').append(b.style).append(';');
        }
        if (key.toString().equals(shown)) return;
        shown = key.toString();
        boxes.clear();
        boxes.addAll(next);
        clip.set(priceArea);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (boxes.isEmpty()) return;
        float density = getResources().getDisplayMetrics().density;
        canvas.save();
        canvas.clipRect(clip);
        for (Box b : boxes) {
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((b.color & 0x00FFFFFF) | 0x2E000000);
            canvas.drawRect(b.area, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(b.color);
            paint.setStrokeWidth(b.width * density);
            if (b.style == 1) {
                paint.setPathEffect(new DashPathEffect(new float[]{7 * density, 4 * density}, 0));
            } else if (b.style == 2) {
                paint.setPathEffect(new DashPathEffect(new float[]{2 * density, 3 * density}, 0));
            }
            canvas.drawRect(b.area, paint);
        }
        canvas.restore();
    }
}
