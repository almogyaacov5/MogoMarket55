package com.mogomarket.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Filled value labels on the axes of the chart: the price, the volume and its average. */
public class AxisTagsView extends View {
    static final class Tag {
        final String text;
        final int color;
        /** The right edge of the label and its middle. */
        final float x;
        float y;

        Tag(String text, int color, float x, float y) {
            this.text = text;
            this.color = color;
            this.x = x;
            this.y = y;
        }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Tag> tags = new ArrayList<>();
    private String shown = "";

    public AxisTagsView(Context context) {
        this(context, null);
    }

    public AxisTagsView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        paint.setTextSize(10f * getResources().getDisplayMetrics().density);
        paint.setFakeBoldText(true);
    }

    /** Redraws only when something changed: this is asked on every frame of the window. */
    void show(List<Tag> next) {
        StringBuilder key = new StringBuilder();
        for (Tag t : next) {
            key.append(t.text).append(Math.round(t.x)).append(',').append(Math.round(t.y))
                    .append(t.color).append(';');
        }
        if (key.toString().equals(shown)) return;
        shown = key.toString();
        tags.clear();
        tags.addAll(next);
        invalidate();
    }

    /** Moves the second of two labels away when they would cover each other. */
    static float apart(float first, float second, float height) {
        if (Math.abs(second - first) >= height) return second;
        return second <= first ? first - height : first + height;
    }

    static void draw(Canvas canvas, Paint paint, Tag tag, float density) {
        float pad = 3 * density, half = 8 * density;
        float width = paint.measureText(tag.text) + 2 * pad;
        float left = Math.max(0, tag.x - width);
        paint.setColor(tag.color);
        canvas.drawRoundRect(left, tag.y - half, left + width, tag.y + half,
                3 * density, 3 * density, paint);
        // Dark text on the light colours, white on the others.
        int c = tag.color;
        double light = 0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255);
        paint.setColor(light > 150 ? 0xFF101522 : 0xFFFFFFFF);
        canvas.drawText(tag.text, left + pad,
                tag.y - (paint.ascent() + paint.descent()) / 2f, paint);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        for (Tag tag : tags) draw(canvas, paint, tag, density);
    }
}
