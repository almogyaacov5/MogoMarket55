package com.mogomarket.app;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class TradePlanTest {
    private static TradePlan.Numbers n(double entry, double buy, double stop, double target) {
        return new TradePlan.Numbers(entry, buy, stop, target);
    }

    private static StockData full() {
        StockData t = new StockData("AAPL", 101f, 118f);
        t.closedTradeId = "id1";
        t.sellPrice = 118;
        t.tradeAmount = 1010;
        t.sector = "Technology";
        t.moodTag = "Disciplined";
        t.notes = "my \"note\"";
        t.setupReason = "Breakout, high volume\nsecond line";
        t.plannedEntryPrice = 100.0;
        t.stopLossPrice = 95f;
        t.targetPrice = 115f;
        t.targetReason = "Previous high";
        t.timeHorizon = TradePlan.SWING;
        t.entryStrategy = "Wait for the retest";
        return t;
    }

    @Test
    public void ratioOfTheSpecExample() {
        TradePlan.Numbers p = n(100, 0, 95, 115);
        assertEquals("1 : 3", TradePlan.ratioText(p.ratio()));
        assertEquals("-5%", TradePlan.percentText(p.riskPercent()));
        assertEquals("+15%", TradePlan.percentText(p.rewardPercent()));
        assertEquals("1 : 2.35", TradePlan.ratioText(2.349999));
    }

    @Test
    public void missingOrInconsistentPricesNeverGiveARatio() {
        for (TradePlan.Numbers p : new TradePlan.Numbers[]{n(0, 0, 95, 115), n(100, 0, 0, 115),
                n(100, 0, 95, 0), n(100, 0, 105, 115), n(100, 0, 95, 90), n(100, 0, 100, 115)}) {
            assertTrue(Double.isNaN(p.ratio()));
            assertEquals("—", TradePlan.ratioText(p.ratio()));
        }
        assertEquals(List.of("Stop loss is above the entry price", "Target is below the entry price"),
                n(100, 0, 105, 90).warnings());
        assertEquals(1, n(100, 0, 100, 115).warnings().size());
        assertTrue(n(100, 0, 95, 115).warnings().isEmpty());
    }

    @Test
    public void buyPriceStandsInForAMissingPlannedEntry() {
        assertTrue(n(0, 100, 95, 115).fromBuyPrice);
        assertEquals(3, n(0, 100, 95, 115).ratio(), 1e-9);
        assertFalse(n(100, 101, 95, 115).fromBuyPrice);
    }

    @Test
    public void countsFilledFields() {
        assertEquals(6, TradePlan.filled(full()));
        assertEquals(0, TradePlan.filled(new StockData("AAPL", 101f, 118f)));
        assertFalse(TradePlan.hasAny(new StockData("AAPL", 101f, 118f)));
    }

    @Test
    public void parsesPrices() {
        assertEquals(0, TradePlan.price(" "), 0);
        assertEquals(1.5, TradePlan.price("1,5"), 0);
        assertEquals(1234.5, TradePlan.price("1,234.5"), 0);
        assertTrue(Double.isNaN(TradePlan.price("abc")));
        assertTrue(Double.isNaN(TradePlan.price("0")));
        assertNull(TradePlan.clean("  "));
    }

    @Test
    public void nothingIsRequired() {
        assertTrue(TradePlan.REQUIRED.isEmpty());
    }

    @Test
    public void planSurvivesExportAndImport() {
        StockData back = TradeCsv.importTrades(TradeCsv.exportTrades(List.of(full()))).get(0);
        StockData t = full();
        assertEquals(t.setupReason, back.setupReason);
        assertEquals(t.plannedEntryPrice, back.plannedEntryPrice);
        assertEquals(t.stopLossPrice, back.stopLossPrice, 0);
        assertEquals(t.targetPrice, back.targetPrice, 0);
        assertEquals(t.targetReason, back.targetReason);
        assertEquals(t.timeHorizon, back.timeHorizon);
        assertEquals(t.entryStrategy, back.entryStrategy);
        assertEquals(t.moodTag, back.moodTag);
        assertEquals(t.notes, back.notes);
    }

    @Test
    public void oldFilesStillImport() {
        String old = "\"id\",\"symbol\",\"buy_price\",\"sell_price\",\"amount\",\"entry_fees\","
                + "\"exit_fees\",\"taxes\",\"exit_reason\",\"strategy\",\"notes\",\"opened_at\","
                + "\"closed_at\",\"missed_pnl\",\"sector\",\"mood\"\n"
                + "\"a\",\"MSFT\",\"10\",\"12\",\"100\",\"0\",\"0\",\"0\",\"HIT_TP\",\"Breakout\","
                + "\"n\",\"1\",\"2\",\"null\",\"Energy\",\"Fear\"\n";
        StockData t = TradeCsv.importTrades(old).get(0);
        assertEquals("Fear", t.moodTag);
        assertNull(t.setupReason);
        assertNull(t.plannedEntryPrice);
        assertNull(t.timeHorizon);
        assertFalse(TradePlan.hasAny(t));
    }

    @Test
    public void aBadPlanValueInAFileIsIgnored() {
        String csv = TradeCsv.exportTrades(List.of(full())).replace("\"SWING\"", "\"WEEKLY\"")
                .replace("\"100.0\"", "\"oops\"");
        StockData t = TradeCsv.importTrades(csv).get(0);
        assertNull(t.timeHorizon);
        assertNull(t.plannedEntryPrice);
        assertEquals("Previous high", t.targetReason);
    }

    @Test
    public void mergingTwoBuysKeepsThePlan() {
        StockData second = new StockData("AAPL", 103f, 118f);
        second.setupReason = "Added on strength";
        StockData both = StockData.combine(full(), second, false);
        assertEquals("Added on strength", both.setupReason);
        assertEquals(Double.valueOf(100), both.plannedEntryPrice);
        assertEquals(TradePlan.SWING, both.timeHorizon);
        assertEquals("Wait for the retest", both.entryStrategy);
        assertEquals("Disciplined", both.moodTag);
    }

    @Test
    public void statisticsOnlyCountTradesThatHaveTheData() {
        StockData loser = full();
        loser.sellPrice = 90;
        List<StockData> all = Arrays.asList(full(), loser, new StockData("X", 5f, 6f), null);
        List<TradePlan.HorizonStats> stats = TradePlan.byHorizon(all);
        assertEquals(1, stats.size());
        assertEquals(2, stats.get(0).trades);
        assertEquals(50, stats.get(0).winRate(), 1e-9);
        assertArrayEquals(new double[]{3, 2}, TradePlan.averageRatio(all), 1e-9);
    }

    @Test
    public void windowSizes() {
        assertEquals(294, Ui.dialogWidthDp(320));
        assertEquals(560, Ui.dialogWidthDp(800));
        assertEquals(12, Ui.sideMarginDp(360, 840, 12));
        assertEquals(220, Ui.sideMarginDp(1280, 840, 12));
        assertEquals(2, Ui.columns(360, 1f, 170, 4));
        assertEquals(1, Ui.columns(320, 1f, 170, 4));
        assertEquals(1, Ui.columns(360, 1.3f, 170, 4));
        assertEquals(4, Ui.columns(1280, 1f, 170, 4));
    }
}
