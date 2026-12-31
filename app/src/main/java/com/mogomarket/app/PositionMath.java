package com.mogomarket.app;

/**
 * The gain of a position since it was bought:
 * money = (price now - buy price) x quantity, percent = (price now / buy price - 1) x 100.
 *
 * <p>The two prices must be in the same units first. After a 10 for 1 split one share that cost
 * 1,000 is ten shares of 100, and some exchanges quote in agorot or pence while the user typed
 * shekels or pounds. A <i>price factor</i> turns today's quote into the units of the buy price.
 * Anything that cannot be worked out is NaN, never zero.
 */
final class PositionMath {
    private PositionMath() {}

    static boolean valid(double price) {
        return price > 0 && !Double.isInfinite(price);
    }

    /** Shares bought: from the invested amount when there is one, else the saved count. */
    static double quantity(double buyPrice, double amount, double shares) {
        if (amount > 0 && valid(buyPrice)) return amount / buyPrice;
        return shares > 0 ? shares : Double.NaN;
    }

    static double gain(double buyPrice, double priceNow, double quantity) {
        if (!valid(buyPrice) || !valid(priceNow) || !(quantity > 0)) return Double.NaN;
        return (priceNow - buyPrice) * quantity;
    }

    static double gainPercent(double buyPrice, double priceNow) {
        if (!valid(buyPrice) || !valid(priceNow)) return Double.NaN;
        return (priceNow / buyPrice - 1.0) * 100.0;
    }

    /**
     * How many of today's shares one bought share became.
     *
     * <p>{@code closeAtPurchase} is the close of the purchase day as published today, so already
     * divided by every later split. When the user's buy price is near that figure they entered
     * (or already corrected) a post-split price and nothing may be adjusted; when it is near that
     * figure times the split, the price is from before the split.
     */
    static double splitFactor(double splitsSincePurchase, double buyPrice, double closeAtPurchase) {
        if (!valid(splitsSincePurchase) || splitsSincePurchase == 1.0) return 1.0;
        if (!valid(buyPrice) || !valid(closeAtPurchase)) return 1.0;
        double asIs = Math.abs(Math.log(buyPrice / closeAtPurchase));
        double beforeSplit = Math.abs(Math.log(buyPrice / (closeAtPurchase * splitsSincePurchase)));
        return beforeSplit < asIs ? splitsSincePurchase : 1.0;
    }

    /** The user sold at a price near today's quote, unless they typed it in the pre-split units. */
    static boolean typedBeforeSplit(double typed, double quoteNow, double split) {
        if (!valid(typed) || !valid(quoteNow) || !valid(split) || split == 1.0) return false;
        return Math.abs(Math.log(typed / (quoteNow * split))) < Math.abs(Math.log(typed / quoteNow));
    }

    /** True for a currency code of hundredths: Israeli agorot, British pence, South African cents. */
    static boolean quotedInHundredths(String currency) {
        return "ILA".equals(currency) || "GBp".equals(currency) || "GBX".equals(currency)
                || "ZAc".equals(currency);
    }

    /** 0.01 when the quote is in hundredths but the buy price was typed in whole units, else 1. */
    static double unitFactor(String currency, double buyPrice, double quote) {
        if (!quotedInHundredths(currency) || !valid(buyPrice) || !valid(quote)) return 1.0;
        return Math.abs(Math.log(quote / 100.0 / buyPrice)) < Math.abs(Math.log(quote / buyPrice))
                ? 0.01 : 1.0;
    }
}
