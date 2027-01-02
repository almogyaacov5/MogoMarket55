package com.mogomarket.app;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Turns the lines the server read on a picture into drawings that fit the loaded chart. */
final class ChartImageImport {
    private ChartImageImport() {}

    static final int HORIZONTAL = 1, TREND = 2, FIBONACCI = 3;

    static final class Line {
        int type;
        long t1, t2;
        float p1, p2;
        int color;   // 0 keeps the app's default for this kind of line
        int style;   // 0 solid, 1 dashed, 2 dotted
    }

    static final class Plan {
        final List<Line> lines = new ArrayList<>();
        /** Lines that cannot be placed on this chart. */
        int skipped;
    }

    /**
     * @param raw   the "lines" list of the server's answer
     * @param times the candle times of the loaded chart, oldest first
     * @param low   lowest and
     * @param high  highest price of the loaded chart; prices far outside belong to another chart
     */
    static Plan plan(List<?> raw, List<Long> times, float low, float high, String zone) {
        Plan plan = new Plan();
        if (raw == null || times.isEmpty()) return plan;
        long first = times.get(0), last = times.get(times.size() - 1);
        for (Object item : raw) {
            Line line = item instanceof Map ? read((Map<?, ?>) item, first, last, zone) : null;
            if (line == null || !fits(line.p1, low, high) || !fits(line.p2, low, high)
                    || (line.type == TREND && nearest(times, line.t1) == nearest(times, line.t2))) {
                plan.skipped++;
            } else {
                plan.lines.add(line);
            }
        }
        return plan;
    }

    private static Line read(Map<?, ?> m, long first, long last, String zone) {
        Line line = new Line();
        Object type = m.get("type");
        line.type = "horizontal".equals(type) ? HORIZONTAL : "trend".equals(type) ? TREND
                : "fib".equals(type) ? FIBONACCI : 0;
        if (line.type == 0 || !(m.get("p1") instanceof Number)) return null;
        line.p1 = ((Number) m.get("p1")).floatValue();
        line.p2 = m.get("p2") instanceof Number ? ((Number) m.get("p2")).floatValue() : line.p1;
        if (line.type == HORIZONTAL) line.p2 = line.p1;
        line.color = color(String.valueOf(m.get("color")));
        line.style = "dashed".equals(m.get("style")) ? 1 : "dotted".equals(m.get("style")) ? 2 : 0;
        if (line.type != TREND) {
            line.t1 = last;
            line.t2 = last;
            return line;
        }
        long a = time(String.valueOf(m.get("d1")), zone), b = time(String.valueOf(m.get("d2")), zone);
        if (a == 0 || b == 0 || a == b) return null;
        float pa = line.p1, pb = line.p2;
        if (a > b) {
            long t = a; a = b; b = t;
            float p = pa; pa = pb; pb = p;
        }
        // A point outside the loaded candles moves along its own line to the edge of them.
        long from = Math.max(a, first), to = Math.min(b, last);
        if (from >= to) return null;
        double slope = (pb - pa) / (double) (b - a);
        line.t1 = from;
        line.t2 = to;
        line.p1 = (float) (pa + slope * (from - a));
        line.p2 = (float) (pa + slope * (to - a));
        return line;
    }

    private static boolean fits(float price, float low, float high) {
        return price > 0 && price >= low * 0.5f && price <= high * 1.5f;
    }

    /** "2026-03-18" or "2026-03-18T15:30" (exchange time) in millis, 0 when unreadable. */
    static long time(String text, String zone) {
        try {
            if (text.length() >= 16) {
                ZoneId id = zone == null || zone.isEmpty() ? ZoneOffset.UTC : ZoneId.of(zone);
                return LocalDateTime.parse(text.substring(0, 16).replace(' ', 'T'))
                        .atZone(id).toInstant().toEpochMilli();
            }
            // 11:00 UTC is nearest to the same day's candle, both for stocks and for crypto.
            return LocalDate.parse(text).atTime(11, 0).toInstant(ZoneOffset.UTC).toEpochMilli();
        } catch (RuntimeException unreadable) {
            return 0;
        }
    }

    private static int nearest(List<Long> times, long t) {
        int best = 0;
        for (int i = 1; i < times.size(); i++) {
            if (Math.abs(times.get(i) - t) < Math.abs(times.get(best) - t)) best = i;
        }
        return best;
    }

    private static int color(String name) {
        switch (name) {
            case "yellow": return 0xFFFFD54F;
            case "orange": return 0xFFFFA726;
            case "red": return 0xFFEF5350;
            case "green": return 0xFF66BB6A;
            case "blue": return 0xFF42A5F5;
            case "purple": return 0xFFAB47BC;
            case "white": return 0xFFFFFFFF;
            case "grey": return 0xFF90A4AE;
            default: return 0;
        }
    }
}
