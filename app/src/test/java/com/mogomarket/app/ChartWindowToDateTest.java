package com.mogomarket.app;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

public class ChartWindowToDateTest {
    private static long day(int year, int month, int date) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(year, month - 1, date, 14, 30);
        return c.getTimeInMillis();
    }

    private final List<Long> days = Arrays.asList(day(2025, 12, 31), day(2026, 1, 2),
            day(2026, 2, 27), day(2026, 3, 2), day(2026, 3, 3));

    @Test
    public void monthToDateStartsAtTheFirstCandleOfTheMonth() {
        assertEquals(3, ChartWindow.startIndex(days, "mtd", false));
    }

    @Test
    public void yearToDateStartsAtTheFirstCandleOfTheYear() {
        assertEquals(1, ChartWindow.startIndex(days, "ytd", false));
    }
}
