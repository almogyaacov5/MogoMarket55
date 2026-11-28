package com.mogomarket.app;

public class DailyQuoteMath {
    /** Today's change in money: the value now minus the value at the previous close. */
    public static double dailyChange(double currentValue, double dailyPercent) {
        double factor = 1.0 + dailyPercent / 100.0;
        return factor > 0 ? currentValue - currentValue / factor : 0;
    }

    public static double percentChange(double current, double base) {
        if (Double.isNaN(current) || Double.isNaN(base) || base == 0) {
            return Double.NaN;
        }
        return ((current - base) / base) * 100.0;
    }
}
