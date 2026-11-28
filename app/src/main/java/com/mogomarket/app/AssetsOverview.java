package com.mogomarket.app;

import java.util.List;

/**
 * What the portfolio screen shows about the long-term assets (the savings funds): their totals,
 * and which money the big number at the top counts.
 */
final class AssetsOverview {

    /** SharedPreferences keys (in MainActivity.PREFS_NAME). */
    static final String PREF_SHOW_CARD = "portfolio_show_assets_card";
    static final String PREF_HERO_MODE = "portfolio_hero_mode";

    enum HeroMode { STOCKS, TOTAL, ASSETS }

    final int count;
    final double totalIls;
    /** Weighted 12-month return of the funds that publish one, or NaN. An estimate. */
    final double yearlyReturn;

    private AssetsOverview(int count, double totalIls, double yearlyReturn) {
        this.count = count;
        this.totalIls = totalIls;
        this.yearlyReturn = yearlyReturn;
    }

    static AssetsOverview of(List<SavingsFund> funds) {
        double total = 0;
        double weight = 0;
        double sum = 0;
        for (SavingsFund f : funds) {
            double value = f.currentValue();
            total += value;
            if (f.market != null && !Double.isNaN(f.market.return12m) && value > 0) {
                weight += value;
                sum += value * f.market.return12m;
            }
        }
        return new AssetsOverview(funds.size(), total, weight > 0 ? sum / weight : Double.NaN);
    }

    /**
     * Stocks (in dollars) plus the assets (in shekels) in dollars, or NaN without a usable
     * exchange rate: a partial sum must never be shown as the total.
     */
    static double totalUsd(double stocksUsd, double assetsIls, double usdIls) {
        return usdIls > 0 ? stocksUsd + assetsIls / usdIls : Double.NaN;
    }

    static HeroMode parseMode(String name) {
        for (HeroMode mode : HeroMode.values()) {
            if (mode.name().equals(name)) return mode;
        }
        return HeroMode.STOCKS;
    }
}
