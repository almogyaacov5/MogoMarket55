package com.mogomarket.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

public class FundDepositTest {

    /** The same month-by-month model as estimateValue in functions/funds.js. */
    private static double grow(double balance, double fee, double deposit, double... yields) {
        double v = balance;
        for (double y : yields) {
            v *= 1 + y / 100;
            v -= v * fee / 100 / 12;
            v += deposit;
        }
        return v;
    }

    @Test
    public void depositIsRecoveredFromTheServerModel() {
        TreeMap<Integer, Double> h = new TreeMap<>();
        h.put(202611, 1.5);
        h.put(202612, -0.8);
        h.put(202701, 2.1);
        double newBalance = grow(100000, 0.6, 1850, 1.5, -0.8, 2.1);
        assertEquals(1850, SavingsFund.impliedMonthlyDeposit(100000, 202610, newBalance, 202701, 0.6, h), 0);
    }

    @Test
    public void missingMonthOrSamePeriodGivesNothing() {
        TreeMap<Integer, Double> h = new TreeMap<>();
        h.put(202611, 1.0);
        assertTrue(Double.isNaN(SavingsFund.impliedMonthlyDeposit(100000, 202610, 103000, 202612, 0.5, h)));
        assertTrue(Double.isNaN(SavingsFund.impliedMonthlyDeposit(100000, 202611, 103000, 202611, 0.5, h)));
    }

    @Test
    public void largeWithdrawalIsNotBelieved() {
        TreeMap<Integer, Double> h = new TreeMap<>();
        h.put(202611, 1.0);
        assertTrue(Double.isNaN(SavingsFund.impliedMonthlyDeposit(100000, 202610, 60000, 202611, 0.5, h)));
    }

    @Test
    public void yearTurnsOver() {
        assertEquals(202701, SavingsFund.nextPeriod(202612));
        assertEquals(202606, SavingsFund.nextPeriod(202605));
    }

    @Test
    public void seenValuesRoundTrip() {
        Map<String, double[]> m = new HashMap<>();
        m.put("-Nab_c1", new double[]{202610, 123456.78});
        Map<String, double[]> back = FundUpdateWorker.decode(FundUpdateWorker.encode(m));
        assertEquals(202610, back.get("-Nab_c1")[0], 0);
        assertEquals(123456.78, back.get("-Nab_c1")[1], 0.001);
    }
}
