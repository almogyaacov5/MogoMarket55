package com.mogomarket.app;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** The order of the list of active alerts. */
final class AlertOrder {
    static final int BY_NAME = 0, BY_DISTANCE = 1, BY_DATE = 2;

    private AlertOrder() { }

    /** How far the price still has to travel, in percent of it; infinite without a price. */
    static double distance(float target, Float price) {
        if (price == null || !(price > 0) || !(target > 0)) return Double.POSITIVE_INFINITY;
        return Math.abs(target - price) / price * 100.0;
    }

    static void sort(List<StockWatchData> alerts, int order, Map<String, Float> prices) {
        Comparator<StockWatchData> name = (a, b) -> PriceAlerts.display(a.symbol)
                .compareToIgnoreCase(PriceAlerts.display(b.symbol));
        Comparator<StockWatchData> by = name;
        if (order == BY_DISTANCE) {
            by = (a, b) -> Double.compare(distance(a.alertTargetPrice, prices.get(a.symbol)),
                    distance(b.alertTargetPrice, prices.get(b.symbol)));
        } else if (order == BY_DATE) {
            // The newest first; alerts from before dates were kept come last.
            by = (a, b) -> Long.compare(b.alertCreatedAt, a.alertCreatedAt);
        }
        Collections.sort(alerts, by.thenComparing(name));
    }
}
