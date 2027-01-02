package com.mogomarket.app;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChartImageImportTest {

    private static final long DAY = 86_400_000L;
    private static final long START = ChartImageImport.time("2026-01-01", "");
    private final List<Long> times = Arrays.asList(START, START + DAY, START + 2 * DAY,
            START + 3 * DAY, START + 4 * DAY);

    private static Map<String, Object> line(Object... pairs) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) m.put((String) pairs[i], pairs[i + 1]);
        return m;
    }

    @Test
    public void horizontalLineKeepsItsPriceAndColor() {
        ChartImageImport.Plan plan = ChartImageImport.plan(Arrays.asList(
                line("type", "horizontal", "p1", 105, "color", "red")), times, 90, 120, "");
        assertEquals(1, plan.lines.size());
        assertEquals(105f, plan.lines.get(0).p2, 0.001f);
        assertEquals(0xFFEF5350, plan.lines.get(0).color);
    }

    @Test
    public void trendLineFromBeforeTheChartStartsAtItsEdge() {
        ChartImageImport.Plan plan = ChartImageImport.plan(Arrays.asList(
                line("type", "trend", "p1", 100, "p2", 108,
                        "d1", "2025-12-30", "d2", "2026-01-03")), times, 90, 120, "");
        ChartImageImport.Line l = plan.lines.get(0);
        assertEquals(START, l.t1);
        assertEquals(104f, l.p1, 0.01f);
        assertEquals(108f, l.p2, 0.01f);
    }

    @Test
    public void linesOfAnotherPriceRangeOrTimeAreSkipped() {
        ChartImageImport.Plan plan = ChartImageImport.plan(Arrays.asList(
                line("type", "horizontal", "p1", 900),
                line("type", "trend", "p1", 100, "p2", 108,
                        "d1", "2024-01-01", "d2", "2024-02-01"),
                line("type", "circle", "p1", 100)), times, 90, 120, "");
        assertEquals(0, plan.lines.size());
        assertEquals(3, plan.skipped);
    }
}
