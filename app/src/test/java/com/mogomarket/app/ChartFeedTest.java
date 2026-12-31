package com.mogomarket.app;

import static org.junit.Assert.*;

import com.github.mikephil.charting.data.Entry;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

public class ChartFeedTest {
    private static final long DAY = 86_400_000L;

    @Test
    public void trendLineReachesBothEdgesWithTheSameSlope() {
        for (List<Entry> line : new ArrayList<>(List.of(
                RayLineSet.through(10, 100, 20, 120, 50, 6),
                RayLineSet.through(20, 120, 10, 100, 50, 6)))) {
            assertEquals(56, line.size());
            assertEquals(80, line.get(0).getY(), 1e-3);
            assertEquals(100, line.get(10).getY(), 1e-3);
            assertEquals(190, line.get(55).getY(), 1e-3);
        }
    }

    @Test
    public void trendLineDoesNotStretchTheChart() {
        assertArrayEquals(new float[]{100, 120},
                RayLineSet.range(RayLineSet.through(10, 100, 20, 120, 50, 6), 10, 20), 1e-3f);
    }

    @Test
    public void averageNeedsEnoughDays() {
        List<Long> times = new ArrayList<>();
        List<Float> closes = new ArrayList<>();
        for (int i = 0; i < 149; i++) {
            times.add(i * DAY);
            closes.add((float) (i + 1));
        }
        assertTrue(ChartFeed.average(times, closes, 150).isEmpty());
        times.add(149 * DAY);
        closes.add(150f);
        assertEquals(75.5f, ChartFeed.average(times, closes, 150).get(149 * DAY), 1e-3);
        times.add(150 * DAY);
        closes.add(151f);
        assertEquals(76.5f, ChartFeed.average(times, closes, 150).get(150 * DAY), 1e-3);
    }

    private static double[] day(long last, long time) {
        return ChartFeed.missingDay(last, 100, TimeZone.getTimeZone("America/New_York"), time,
                105, 106, 101, 0);
    }

    @Test
    public void theNewestDayIsAddedOnlyWhenItIsMissing() throws Exception {
        long tuesday = 1_767_106_200_000L; // 2025-12-30 14:50 UTC
        assertNull(day(tuesday, tuesday + 6 * 3_600_000L));
        double[] day = day(tuesday, tuesday + DAY);
        assertArrayEquals(new double[]{tuesday + DAY, 101, 106, 101, 105, 0}, day, 1e-9);
        assertNull(ChartFeed.missingDay(tuesday, 100, null));
    }

    @Test
    public void aDayIsCountedAtTheExchange() {
        TimeZone newYork = TimeZone.getTimeZone("America/New_York");
        long evening = 1_767_139_200_000L; // 2025-12-31 00:00 UTC, still the 30th in New York
        assertEquals(ChartFeed.dayOf(evening - DAY / 2, newYork), ChartFeed.dayOf(evening, newYork));
    }

    @Test
    public void extendedHoursAreOnlyTheOnesOutsideTheSession() throws Exception {
        long[] t = {800, 900, 1500, 2100, 2200};
        double[] c = {10, 11, 12, Double.NaN, 14};
        ChartFeed.Extended pre = ChartFeed.extended(t, c, 1000, 2000, 950);
        assertTrue(pre.pre);
        assertEquals(List.of(10f, 11f), pre.prices);
        assertNull(ChartFeed.extended(t, c, 1000, 2000, 1500));
        ChartFeed.Extended post = ChartFeed.extended(t, c, 1000, 2000, 2300);
        assertFalse(post.pre);
        assertEquals(List.of(14f), post.prices);
    }

    @Test
    public void thinKeepsTheEnds() {
        List<Float> all = new ArrayList<>();
        for (int i = 0; i < 500; i++) all.add((float) i);
        List<Float> few = ChartFeed.thin(all, 80);
        assertEquals(80, few.size());
        assertEquals(0f, few.get(0), 0);
        assertEquals(499f, few.get(79), 0);
    }

    @Test
    public void companyNames() {
        assertEquals("Apple", CompanyInfo.plainName("Apple Inc."));
        assertEquals("NVIDIA", CompanyInfo.plainName("NVIDIA Corporation"));
        assertEquals("Procter & Gamble", CompanyInfo.plainName("The Procter & Gamble Company")
                .replaceFirst("^The ", ""));
        assertTrue(CompanyInfo.sameName("Nvidia", "NVIDIA Corporation"));
        assertTrue(CompanyInfo.sameName("Procter & Gamble", "The Procter & Gamble Company"));
        assertTrue(CompanyInfo.sameName("SPDR S&P 500 ETF Trust",
                "State Street SPDR S&P 500 ETF Trust"));
        assertFalse(CompanyInfo.sameName("List of banks", "Zions Bancorporation"));
    }

    @Test
    public void drawingsOfAnySymbolCanBeStored() {
        for (String symbol : new String[]{"BINANCE:BTCUSDT", "BRK.B", "^GSPC", "EURUSD=X"}) {
            String key = SettingsSync.symbolKey(symbol);
            assertTrue(key, key.matches("[A-Za-z0-9_-]+"));
            assertEquals(symbol, SettingsSync.symbolFrom(key));
        }
    }

    @Test
    public void removingAStockKeepsItsAlertUnlessAskedNotTo() {
        StockWatchData stock = new StockWatchData();
        stock.symbol = "BINANCE:BTCUSDT";
        stock.alertEnabled = true;
        stock.alertTargetPrice = 90f;
        stock.alertDirection = "BELOW";
        java.util.Map<String, Object> keep = PriceAlerts.removalFromWatchlist(stock, true);
        assertTrue(keep.containsKey("watchlist-stocks/BINANCE_BTCUSDT"));
        assertNull(keep.get("watchlist-stocks/BINANCE_BTCUSDT"));
        assertEquals(PriceAlerts.fields("BINANCE:BTCUSDT", 90f, true),
                keep.get("price-alerts/BINANCE_BTCUSDT"));
        assertEquals(1, PriceAlerts.removalFromWatchlist(stock, false).size());
        stock.alertEnabled = false;
        assertEquals(1, PriceAlerts.removalFromWatchlist(stock, true).size());
    }
}
