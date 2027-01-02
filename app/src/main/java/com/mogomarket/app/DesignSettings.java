package com.mogomarket.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.color.MaterialColors;

import java.util.List;

/**
 * The "Display & design" rows of the Settings screen: every option that changes how the chart
 * and the portfolio look, in one place. Each row reads and writes the same preference the chart
 * or the portfolio already uses, so the two places always agree. Every row is also added to the
 * settings search.
 */
final class DesignSettings {
    interface IntGet { int get(); }
    interface IntSet { void set(int value); }

    static final String WHERE_CHART = "Chart";
    static final String WHERE_PORTFOLIO = "Portfolio";
    static final String WHERE_GENERAL = "General";
    static final String WHERE_CHART_MENU = "Chart options \u22EE";

    private DesignSettings() {}

    static void buildChart(final Activity activity, LinearLayout host, List<SettingsEntry> out) {
        final Context c = host.getContext();
        final SharedPreferences card = c.getSharedPreferences(StockMetrics.PREFS_NAME,
                Context.MODE_PRIVATE);
        final SharedPreferences app = c.getSharedPreferences(MainActivity.PREFS_NAME,
                Context.MODE_PRIVATE);

        addChoice(host, out, "atr", "ATR on the chart",
                "The average daily move of the stock, at the top right of the chart",
                "atr average true range volatility daily move dollars percent \u05ea\u05e0\u05d5\u05d3\u05ea\u05d9\u05d5\u05ea \u05d8\u05d5\u05d5\u05d7 \u05e2\u05d3\u05d9 \u05d0\u05d9 \u05d0\u05d9\u05d9",
                WHERE_CHART, new String[]{"Hidden", "Dollars", "Percent", "Both"}, false,
                () -> StockMetrics.atrMode(c),
                v -> card.edit().putInt(StockMetrics.KEY_ATR, v).apply());
        addChoice(host, out, "atr_colors", "ATR colors",
                null,
                "atr color colour green orange red \u05e6\u05d1\u05e2\u05d9\u05dd \u05e6\u05d1\u05e2 \u05d9\u05e8\u05d5\u05e7 \u05db\u05ea\u05d5\u05dd \u05d0\u05d3\u05d5\u05dd",
                WHERE_CHART, new String[]{"By size", "Plain"}, false,
                () -> StockMetrics.atrColored(c) ? 0 : 1,
                v -> card.edit().putBoolean(StockMetrics.KEY_ATR_COLORS, v == 0).apply());
        addChoice(host, out, "card_text_size", "Chart text size",
                "The size of the ATR and market cap text on the chart",
                "size text font atr market cap bigger smaller \u05d2\u05d5\u05d3\u05dc \u05d8\u05e7\u05e1\u05d8 \u05d2\u05d3\u05d5\u05dc \u05e7\u05d8\u05df \u05e9\u05d5\u05d5\u05d9 \u05e9\u05d5\u05e7",
                WHERE_CHART, new String[]{"Small", "Normal", "Large", "Huge"}, false,
                () -> StockMetrics.sizeIndex(c),
                v -> card.edit().putInt(StockMetrics.KEY_SIZE, v).apply());
        addChoice(host, out, "market_cap", "Market cap on the chart",
                null,
                "market cap capitalization company size \u05e9\u05d5\u05d5\u05d9 \u05e9\u05d5\u05e7 \u05d7\u05d1\u05e8\u05d4",
                WHERE_CHART, new String[]{"Hidden", "Show"}, false,
                () -> StockMetrics.capMode(c),
                v -> card.edit().putInt(StockMetrics.KEY_CAP, v).apply());
        addChoice(host, out, "volume", "Volume",
                "Where the trading volume bars appear",
                "volume bars trading \u05e0\u05e4\u05d7 \u05de\u05e1\u05d7\u05e8 \u05e2\u05de\u05d5\u05d3\u05d5\u05ea",
                WHERE_CHART, new String[]{"No volume", "Own pane", "On chart"}, false,
                () -> !app.getBoolean("chart_show_volume", true) ? 0
                        : (app.getBoolean("chart_volume_separate", true) ? 1 : 2),
                v -> {
                    SharedPreferences.Editor e = app.edit().putBoolean("chart_show_volume", v != 0);
                    if (v != 0) e.putBoolean("chart_volume_separate", v == 1);
                    e.apply();
                });
        addChoice(host, out, "volume_average", "Volume average line",
                "The average volume of the last 30 candles, over the volume bars",
                "volume average 30 line \u05de\u05de\u05d5\u05e6\u05e2 \u05e0\u05e4\u05d7 \u05de\u05e1\u05d7\u05e8",
                WHERE_CHART, new String[]{"Shown", "Hidden"}, false,
                () -> app.getBoolean(ChartFragment.KEY_VOLUME_AVERAGE, true) ? 0 : 1,
                v -> app.edit().putBoolean(ChartFragment.KEY_VOLUME_AVERAGE, v == 0).apply());
        addChoice(host, out, "no_trading_message", "Message on days without trading",
                "Pops up once on a day the US market is closed, with when trading resumes",
                "holiday weekend closed popup message \u05d7\u05d2 \u05de\u05e1\u05d7\u05e8 \u05d4\u05d5\u05d3\u05e2\u05d4 \u05e1\u05d2\u05d5\u05e8",
                WHERE_CHART, new String[]{"Shown", "Hidden"}, false,
                () -> app.getBoolean(ChartFragment.KEY_NO_TRADING_MESSAGE, true) ? 0 : 1,
                v -> app.edit().putBoolean(ChartFragment.KEY_NO_TRADING_MESSAGE, v == 0).apply());
        addChoice(host, out, "volume_colors", "Volume bar colors",
                null,
                "volume color colour bars green red \u05e6\u05d1\u05e2\u05d9\u05dd \u05e0\u05e4\u05d7 \u05e2\u05de\u05d5\u05d3\u05d5\u05ea",
                WHERE_CHART, new String[]{"By candle", "By daily change"}, false,
                () -> app.getBoolean("chart_volume_color_open", false) ? 0 : 1,
                v -> app.edit().putBoolean("chart_volume_color_open", v == 0).apply());
        final SharedPreferences chartPrefs = host.getContext()
                .getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE);
        addChoice(host, out, "picture_import", "Drawings from a picture",
                "An option in the drawing tools that copies the lines from a picture of a chart",
                "picture image import drawings lines ai \u05ea\u05de\u05d5\u05e0\u05d4 \u05e9\u05e8\u05d8\u05d5\u05d8\u05d9\u05dd \u05e7\u05d5\u05d5\u05d9\u05dd \u05d9\u05d9\u05d1\u05d5\u05d0",
                WHERE_CHART, new String[]{"Shown", "Hidden"}, false,
                () -> chartPrefs.getBoolean(ChartFragment.KEY_PICTURE_IMPORT, true) ? 0 : 1,
                v -> chartPrefs.edit().putBoolean(ChartFragment.KEY_PICTURE_IMPORT, v == 0).apply());
        addChoice(host, out, "rectangle_tool", "Rectangle drawing tool",
                "Rectangle in the drawing tools; ones you already drew stay on the chart",
                "rectangle box drawing shape zone \u05de\u05dc\u05d1\u05df \u05e9\u05e8\u05d8\u05d5\u05d8 \u05d0\u05d6\u05d5\u05e8",
                WHERE_CHART, new String[]{"Shown", "Hidden"}, false,
                () -> chartPrefs.getBoolean(ChartFragment.KEY_RECTANGLE_TOOL, true) ? 0 : 1,
                v -> chartPrefs.edit().putBoolean(ChartFragment.KEY_RECTANGLE_TOOL, v == 0).apply());
        addChoice(host, out, "magnet", "Crosshair magnet",
                "How strongly the + snaps to the open, high, low and close of a candle",
                "magnet crosshair snap cross \u05de\u05d2\u05e0\u05d8 \u05e6\u05dc\u05d1 \u05d4\u05e6\u05de\u05d3\u05d5\u05ea",
                WHERE_CHART, new String[]{"Strong", "Weak", "None"}, false,
                () -> {
                    int level = app.getInt("chart_magnet_level",
                            app.getBoolean("chart_magnet", false) ? 2 : 0);
                    return level == 2 ? 0 : level == 1 ? 1 : 2;
                },
                v -> {
                    int level = v == 0 ? 2 : v == 1 ? 1 : 0;
                    app.edit().putInt("chart_magnet_level", level)
                            .putBoolean("chart_magnet", level > 0).apply();
                });

        // The rest of the chart's options live in its own menu.
        LinearLayout row = newRow(c);
        TextView title = text(c, "More chart options", 14, true, false);
        TextView note = text(c, "Candles or line, indicators, drawing tools, price alert and saving "
                + "the chart as an image are in the chart's menu", 12, false, true);
        LinearLayout.LayoutParams noteParams = wrap();
        noteParams.topMargin = dp(c, 2);
        row.addView(title);
        row.addView(note, noteParams);
        LinearLayout buttons = new LinearLayout(c);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton menu = outlined(c, "Open chart menu");
        MaterialButton draw = outlined(c, "Drawing tools");
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        half.rightMargin = dp(c, 4);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        half2.leftMargin = dp(c, 4);
        buttons.addView(menu, half);
        buttons.addView(draw, half2);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        buttonsParams.topMargin = dp(c, 8);
        row.addView(buttons, buttonsParams);
        host.addView(row, rowParams(c));
        menu.setOnClickListener(v -> SettingsLinks.openChartAction(activity, "menu"));
        draw.setOnClickListener(v -> SettingsLinks.openChartAction(activity, "draw"));
        out.add(new SettingsEntry("chart_more", "More chart options", WHERE_CHART,
                "", row, null));

        // Things that are only in the chart's menu: found by the search, opened for you.
        out.add(new SettingsEntry("chart_indicators", "Indicators", WHERE_CHART_MENU,
                "rsi macd bollinger moving average ma ema \u05d0\u05d9\u05e0\u05d3\u05d9\u05e7\u05d8\u05d5\u05e8\u05d9\u05dd \u05de\u05de\u05d5\u05e6\u05e2 \u05e0\u05e2 \u05d1\u05d5\u05dc\u05d9\u05e0\u05d2\u05e8",
                null, () -> SettingsLinks.openChartAction(activity, "menu")));
        out.add(new SettingsEntry("chart_candles", "Candlesticks or line chart", WHERE_CHART_MENU,
                "candles line candlestick type \u05e0\u05e8\u05d5\u05ea \u05e7\u05d5 \u05e1\u05d5\u05d2 \u05d2\u05e8\u05e3",
                null, () -> SettingsLinks.openChartAction(activity, "menu")));
        out.add(new SettingsEntry("chart_save", "Save chart as image", WHERE_CHART_MENU,
                "save image gallery screenshot \u05e9\u05de\u05d9\u05e8\u05d4 \u05ea\u05de\u05d5\u05e0\u05d4 \u05d2\u05dc\u05e8\u05d9\u05d4 \u05e6\u05d9\u05dc\u05d5\u05dd",
                null, () -> SettingsLinks.openChartAction(activity, "menu")));
        out.add(new SettingsEntry("chart_alert", "Price alert from the chart", WHERE_CHART_MENU,
                "alert notification price bell \u05d4\u05ea\u05e8\u05d0\u05d4 \u05de\u05d7\u05d9\u05e8 \u05e4\u05e2\u05de\u05d5\u05df",
                null, () -> SettingsLinks.openChartAction(activity, "menu")));
        out.add(new SettingsEntry("chart_draw", "Drawing tools", WHERE_CHART_MENU,
                "draw line fibonacci support resistance measure \u05e6\u05d9\u05d5\u05e8 \u05e7\u05d5 \u05e4\u05d9\u05d1\u05d5\u05e0\u05d0\u05e6\u05d9 \u05ea\u05de\u05d9\u05db\u05d4 \u05d4\u05ea\u05e0\u05d2\u05d3\u05d5\u05ea \u05de\u05d3\u05d9\u05d3\u05d4",
                null, () -> SettingsLinks.openChartAction(activity, "draw")));
    }

    /** How long the "Did you know?" tip stays; sits under the tips switch in General. */
    static View buildTips(LinearLayout host, List<SettingsEntry> out) {
        final Context c = host.getContext();
        return addChoice(host, out, "tips_duration", "Tip stays on screen",
                "How long a Did you know? tip stays before it goes away",
                "tips did you know hint popup duration time seconds stay tap \u05d4\u05d9\u05d3\u05e2\u05ea \u05d8\u05d9\u05e4\u05d9\u05dd \u05d6\u05de\u05df \u05e9\u05e0\u05d9\u05d5\u05ea \u05dc\u05d7\u05d9\u05e6\u05d4",
                WHERE_GENERAL, new String[]{"5 seconds", "10 seconds", "15 seconds", "30 seconds",
                        "Until I tap the screen"}, true,
                () -> DidYouKnow.durationIndex(c),
                v -> DidYouKnow.setDurationIndex(c, v));
    }

    static void buildPortfolio(LinearLayout host, List<SettingsEntry> out) {
        final Context c = host.getContext();
        final SharedPreferences app = c.getSharedPreferences(MainActivity.PREFS_NAME,
                Context.MODE_PRIVATE);

        addChoice(host, out, "number_size", "Portfolio number size",
                "The size of the numbers on each portfolio item",
                "size numbers text font bigger smaller large \u05d2\u05d5\u05d3\u05dc \u05de\u05e1\u05e4\u05e8\u05d9\u05dd \u05d8\u05e7\u05e1\u05d8 \u05d2\u05d3\u05d5\u05dc \u05e7\u05d8\u05df \u05e4\u05e8\u05d9\u05d8\u05d9\u05dd",
                WHERE_PORTFOLIO, new String[]{"Smaller", "Normal", "Large", "Largest"}, false,
                () -> PortfolioNumberSize.index(c),
                v -> PortfolioNumberSize.setIndex(c, v));
        final AssetsOverview.HeroMode[] modes = AssetsOverview.HeroMode.values();
        // Same order as HeroMode.
        addChoice(host, out, "hero_mode", "Total at the top of the portfolio",
                "What the big number at the top adds up",
                "total top hero value assets cash stocks long term \u05e1\u05da \u05d4\u05db\u05dc \u05e9\u05d5\u05d5\u05d9 \u05e4\u05d5\u05e8\u05d8\u05e4\u05d5\u05dc\u05d9\u05d5 \u05de\u05d6\u05d5\u05de\u05df \u05e0\u05db\u05e1\u05d9\u05dd",
                WHERE_PORTFOLIO, new String[]{"Stocks only (including cash)",
                        "Stocks + long-term assets", "Long-term assets only"}, true,
                () -> AssetsOverview.parseMode(
                        app.getString(AssetsOverview.PREF_HERO_MODE, "")).ordinal(),
                v -> app.edit().putString(AssetsOverview.PREF_HERO_MODE, modes[v].name()).apply());
        addChoice(host, out, "return_closed", "Total Return: closed trades",
                "Whether Total Return also counts the profit of trades you already closed",
                "total return closed trades open positions realized \u05ea\u05e9\u05d5\u05d0\u05d4 \u05e8\u05d5\u05d5\u05d7 \u05e1\u05d2\u05d5\u05e8\u05d5\u05ea \u05e4\u05ea\u05d5\u05d7\u05d5\u05ea",
                WHERE_PORTFOLIO, new String[]{"Open positions only", "With closed trades"}, true,
                () -> app.getBoolean(PortfolioFragment.PREF_RETURN_WITH_CLOSED, false) ? 1 : 0,
                v -> app.edit().putBoolean(PortfolioFragment.PREF_RETURN_WITH_CLOSED, v == 1).apply());
        addChoice(host, out, "return_emphasis", "Total Return: the big figure",
                "Which of the two numbers in Total Return is the large one",
                "total return profit amount percent emphasis big \u05ea\u05e9\u05d5\u05d0\u05d4 \u05e8\u05d5\u05d5\u05d7 \u05e1\u05db\u05d5\u05dd \u05d0\u05d7\u05d5\u05d6",
                WHERE_PORTFOLIO, new String[]{"Amount", "Percent"}, false,
                () -> app.getBoolean("hero_return_amount_big", true) ? 0 : 1,
                v -> app.edit().putBoolean("hero_return_amount_big", v == 0).apply());
    }

    // ---- building blocks -------------------------------------------------------------

    /** A title, a one-line description (null for none) and a row of buttons, one of which is chosen. */
    static View addChoice(LinearLayout host, List<SettingsEntry> out, String key, String title,
                          String description, String keywords, String where, String[] labels,
                          boolean vertical, IntGet get, IntSet set) {
        Context c = host.getContext();
        LinearLayout row = newRow(c);
        row.addView(text(c, title, 14, true, false));
        if (description != null) {
            LinearLayout.LayoutParams descParams = wrap();
            descParams.topMargin = dp(c, 2);
            row.addView(text(c, description, 12, false, true), descParams);
        }

        MaterialButtonToggleGroup group = new MaterialButtonToggleGroup(c);
        group.setSingleSelection(true);
        group.setSelectionRequired(true);
        if (vertical) group.setOrientation(LinearLayout.VERTICAL);
        final int[] ids = new int[labels.length];
        for (int i = 0; i < labels.length; i++) {
            MaterialButton button = outlined(c, labels[i]);
            button.setInsetLeft(0);
            button.setInsetRight(0);
            button.setPadding(dp(c, 2), button.getPaddingTop(), dp(c, 2), button.getPaddingBottom());
            ids[i] = View.generateViewId();
            button.setId(ids[i]);
            group.addView(button, vertical
                    ? new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT)
                    : new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        int current = Math.max(0, Math.min(labels.length - 1, get.get()));
        group.check(ids[current]);
        group.addOnButtonCheckedListener((g, checkedId, isChecked) -> {
            if (!isChecked) return;
            for (int i = 0; i < ids.length; i++) {
                if (ids[i] == checkedId) set.set(i);
            }
        });
        LinearLayout.LayoutParams groupParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        groupParams.topMargin = dp(c, 8);
        row.addView(group, groupParams);
        host.addView(row, rowParams(c));
        out.add(new SettingsEntry(key, title, where, keywords, row, null));
        return row;
    }

    private static LinearLayout newRow(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(c, 8), 0, dp(c, 8));
        return row;
    }

    private static LinearLayout.LayoutParams rowParams(Context c) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(c, 8);
        return p;
    }

    private static LinearLayout.LayoutParams wrap() {
        // Full width, so Hebrew text lines up on the right and English on the left.
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private static TextView text(Context c, String value, float sp, boolean bold, boolean muted) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(MaterialColors.getColor(c, muted
                ? com.google.android.material.R.attr.colorOnSurfaceVariant
                : com.google.android.material.R.attr.colorOnSurface,
                muted ? Color.GRAY : Color.WHITE));
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private static MaterialButton outlined(Context c, String label) {
        MaterialButton button = new MaterialButton(c, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        return button;
    }

    private static int dp(Context c, float value) {
        return Ui.dp(c, value);
    }
}
