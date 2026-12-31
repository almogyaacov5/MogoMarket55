package com.mogomarket.app;

import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineDataSet;

import java.util.ArrayList;
import java.util.List;

/**
 * A line that is drawn further than the chart should make room for: a trend line that runs to
 * both edges, or a series in the empty space after the last candle. Only the points between
 * {@code from} and {@code to} count when the chart picks its price range, and the line never
 * makes the chart wider than its candles.
 */
final class RayLineSet extends LineDataSet {
    private final float from;
    private final float to;
    private final float lastCandle;
    private final boolean ready;

    RayLineSet(List<Entry> points, String label, float from, float to, float lastCandle) {
        super(points, label);
        this.from = from;
        this.to = to;
        this.lastCandle = lastCandle;
        ready = true;
        calcMinMax();
    }

    /**
     * One point per candle (the price axis fits itself to what is on screen), from the first
     * candle to {@code pad} candles after the last one, all on the line through both points.
     */
    static List<Entry> through(int i1, float p1, int i2, float p2, int candles, int pad) {
        List<Entry> points = new ArrayList<>();
        double slope = ((double) p2 - p1) / (i2 - i1);
        for (int i = 0; i < candles + pad; i++) {
            points.add(new Entry(i, (float) (p1 + slope * (i - i1))));
        }
        return points;
    }

    /** {lowest, highest} between two positions; an empty range leaves the chart's own alone. */
    static float[] range(List<Entry> points, float from, float to) {
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        for (Entry e : points) {
            if (e.getX() < from || e.getX() > to) continue;
            low = Math.min(low, e.getY());
            high = Math.max(high, e.getY());
        }
        return new float[]{low, high};
    }

    @Override
    public void calcMinMax() {
        super.calcMinMax();
        if (ready) limit(-Float.MAX_VALUE, Float.MAX_VALUE);
    }

    @Override
    public void calcMinMaxY(float fromX, float toX) {
        limit(fromX, toX);
    }

    private void limit(float fromX, float toX) {
        float[] range = range(mValues, Math.max(from, fromX), Math.min(to, toX));
        mYMin = range[0];
        mYMax = range[1];
        mXMax = Math.min(mXMax, lastCandle);
    }
}
