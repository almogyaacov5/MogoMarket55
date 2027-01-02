package com.mogomarket.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MarketCalendarTest {
    private static long ny(int year, int month, int day, int hour, int minute) {
        Calendar c = new GregorianCalendar(MarketCalendar.NEW_YORK);
        c.clear();
        c.set(year, month - 1, day, hour, minute);
        return c.getTimeInMillis();
    }

    private static String holiday(int year, int month, int day) {
        Calendar c = new GregorianCalendar(MarketCalendar.NEW_YORK);
        c.setTimeInMillis(ny(year, month, day, 12, 0));
        return MarketCalendar.holiday(c);
    }

    @Test
    public void holidaysOf2026And2027() {
        assertEquals("Good Friday", holiday(2026, 4, 3));
        assertEquals("Independence Day", holiday(2026, 7, 3));
        assertEquals("Thanksgiving", holiday(2026, 11, 26));
        assertEquals("Christmas", holiday(2026, 12, 25));
        assertEquals("New Year's Day", holiday(2027, 1, 1));
        assertEquals("Good Friday", holiday(2027, 3, 26));
        assertEquals("Juneteenth", holiday(2027, 6, 18));
        assertEquals("Independence Day", holiday(2027, 7, 5));
        assertEquals("Christmas", holiday(2027, 12, 24));
        assertNull(holiday(2027, 12, 31));
        assertNull(holiday(2027, 1, 4));
    }

    @Test
    public void phasesOfATradingDay() {
        assertEquals(MarketCalendar.Phase.PRE, MarketCalendar.at(ny(2027, 1, 4, 8, 0)).phase);
        assertEquals(MarketCalendar.Phase.OPEN, MarketCalendar.at(ny(2027, 1, 4, 9, 30)).phase);
        assertEquals(MarketCalendar.Phase.AFTER, MarketCalendar.at(ny(2027, 1, 4, 16, 0)).phase);
        assertEquals(MarketCalendar.Phase.CLOSED, MarketCalendar.at(ny(2027, 1, 4, 22, 0)).phase);
        MarketCalendar.State half = MarketCalendar.at(ny(2026, 11, 27, 12, 0));
        assertEquals(ny(2026, 11, 27, 13, 0), half.earlyClose);
    }

    @Test
    public void weekendAfterNewYearWaitsForMonday() {
        MarketCalendar.State s = MarketCalendar.at(ny(2027, 1, 2, 12, 0));
        assertEquals(MarketCalendar.Phase.CLOSED, s.phase);
        assertEquals(ny(2027, 1, 4, 9, 30), s.nextOpen);
        assertNull(s.holiday);
        assertEquals("New Year's Day", MarketCalendar.at(ny(2027, 1, 1, 12, 0)).holiday);
        assertEquals("Christmas", MarketCalendar.at(ny(2027, 12, 23, 22, 0)).holiday);
    }

    private static StockWatchData alert(String symbol, float target, long created) {
        StockWatchData a = new StockWatchData();
        a.symbol = symbol;
        a.alertTargetPrice = target;
        a.alertCreatedAt = created;
        return a;
    }

    @Test
    public void alertOrders() {
        List<StockWatchData> list = new ArrayList<>(Arrays.asList(
                alert("MSFT", 110, 1), alert("AAPL", 150, 0), alert("TSLA", 101, 5)));
        Map<String, Float> prices = new HashMap<>();
        prices.put("MSFT", 100f);
        prices.put("TSLA", 100f);
        AlertOrder.sort(list, AlertOrder.BY_NAME, prices);
        assertEquals("AAPL", list.get(0).symbol);
        AlertOrder.sort(list, AlertOrder.BY_DISTANCE, prices);
        assertEquals("TSLA", list.get(0).symbol);
        assertEquals("AAPL", list.get(2).symbol);
        AlertOrder.sort(list, AlertOrder.BY_DATE, prices);
        assertEquals("TSLA", list.get(0).symbol);
        assertEquals("AAPL", list.get(2).symbol);
    }
}
