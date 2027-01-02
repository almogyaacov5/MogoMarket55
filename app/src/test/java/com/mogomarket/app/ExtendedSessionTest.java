package com.mogomarket.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class ExtendedSessionTest {

    private static final long OPEN = 1_000_000, CLOSE = OPEN + 6 * 3600 + 1800;
    private static final long PRE = OPEN - 19_800, POST = CLOSE + 14_400;
    private final long[] times = {OPEN - 100, CLOSE + 100};
    private final double[] closes = {10, 11};

    @Test
    public void afterHoursShowsOnlyWhileItRuns() {
        assertEquals(11f, ChartFeed.extended(times, closes, PRE, OPEN, CLOSE, POST,
                CLOSE + 200).last(), 0.001f);
        assertNull(ChartFeed.extended(times, closes, PRE, OPEN, CLOSE, POST, POST + 3600));
    }

    @Test
    public void aWeekendBeforeTheNextSessionHasNoPreMarket() {
        long nextOpen = OPEN + 3 * 86_400;
        assertNull(ChartFeed.extended(times, closes, nextOpen - 19_800, nextOpen,
                nextOpen + 23_400, nextOpen + 37_800, CLOSE + 86_400));
    }
}
