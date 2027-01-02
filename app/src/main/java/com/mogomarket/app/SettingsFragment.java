package com.mogomarket.app;

import android.widget.EditText;
import android.app.ProgressDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.FirebaseDatabase;

import java.util.Calendar;
import java.util.Locale;

public class SettingsFragment extends Fragment {

    private String pendingExportCsv;
    private final androidx.activity.result.ActivityResultLauncher<String> exportLauncher =
            registerForActivityResult(
                    new androidx.activity.result.contract.ActivityResultContracts.CreateDocument(
                            "text/csv"),
                    uri -> {
                        if (uri == null || pendingExportCsv == null || getContext() == null) return;
                        String csv = pendingExportCsv;
                        pendingExportCsv = null;
                        String error = DataExport.write(requireContext(), uri, csv);
                        AppLanguage.toast(getContext(), error == null ? "File saved" : error,
                                Toast.LENGTH_LONG).show();
                    });

    private static final String PREFS_NAME       = PriceAlertScheduler.PREFS_NAME;
    private static final String KEY_THEME        = "dark_mode";
    private static final String KEY_PRICE_ALERTS = PriceAlertScheduler.KEY_ENABLED;
    private static final String KEY_DAILY_EMAIL  = DailySummaryEmailService.KEY_ENABLED;
    private SharedPreferences prefs;

    private SettingsRows rows;

    /** Any change, here or in another screen, updates every value and summary on this one. */
    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener =
            (sharedPreferences, key) -> {
                if (rows != null) rows.refresh();
            };

    // ─── The page ─────────────────────────────────────────────────────────────

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_settings, container, false);
        Ui.capContent(v, 0);
        prefs = requireActivity().getSharedPreferences(PREFS_NAME, 0);
        scrollView = v.findViewById(R.id.settingsScroll);
        rows = new SettingsRows(requireContext());

        LinearLayout page = v.findViewById(R.id.settingsPage);
        final java.util.Set<String> expanded = new java.util.HashSet<>(
                prefs.getStringSet(KEY_SETTINGS_EXPANDED, new java.util.HashSet<String>()));
        cards = new CardFactory(page, expanded);
        buildGeneral();
        buildChart();
        buildPortfolio();
        buildWatchlist();
        buildAlerts();
        buildAccount();
        rows.refresh();
        setupSearch(v);

        // The background work follows the saved switches even if it was lost meanwhile.
        if (prefs.getBoolean(KEY_PRICE_ALERTS, false)) PriceAlertScheduler.schedule(requireContext());
        if (prefs.getBoolean(KEY_DAILY_EMAIL, false)) {
            DailySummaryEmailService.scheduleDailySummary(requireContext());
        }
        if (prefs.getBoolean(DailySummaryEmailService.KEY_WEEKLY_ENABLED, false)) {
            DailySummaryEmailService.scheduleWeeklySummary(requireContext());
        }

        SettingsLinks.settingsListener = () -> {
            String key = SettingsLinks.takeFocus();
            if (key != null) focusKey(key);
        };
        if (SettingsLinks.pendingFocus != null) {
            final Runnable listener = SettingsLinks.settingsListener;
            v.postDelayed(listener, 450);
        }
        return v;
    }

    @Override
    public void onDestroyView() {
        SettingsLinks.settingsListener = null;
        scrollView = null;
        rows = null;
        cards = null;
        accordionOpeners.clear();
        index.clear();
        super.onDestroyView();
    }

    /** Creates a card and remembers how to open it for the search and the links. */
    private final class CardFactory {
        private final LinearLayout page;
        private final java.util.Set<String> expanded;

        CardFactory(LinearLayout page, java.util.Set<String> expanded) {
            this.page = page;
            this.expanded = expanded;
        }

        LinearLayout add(String key, String title, String hubKey, String hubKeywords,
                         java.util.function.Supplier<String> summary) {
            SettingsRows.Card card = rows.card(page, key, title, expanded,
                    () -> prefs.edit().putStringSet(KEY_SETTINGS_EXPANDED,
                            new java.util.HashSet<>(expanded)).apply(), summary);
            accordionOpeners.put((View) card.header.getParent().getParent(), card.open);
            if (hubKey != null) entry(hubKey, title, "Settings", hubKeywords, card.header);
            return card.body;
        }
    }

    private CardFactory cards;

    private void buildGeneral() {
        LinearLayout body = cards.add("general", DesignSettings.WHERE_GENERAL, "hub_general",
                "general theme animations tips \u05db\u05dc\u05dc\u05d9", () -> join(
                        AppLanguage.isHebrew() ? "עברית" : "English",
                        prefs.getBoolean(KEY_THEME, true) ? "Dark" : "Light",
                        "Opens on " + startPageName()));
        String where = DesignSettings.WHERE_GENERAL;
        entry("language", "App language", where, "language hebrew english \u05e9\u05e4\u05d4 \u05e2\u05d1\u05e8\u05d9\u05ea \u05d0\u05e0\u05d2\u05dc\u05d9\u05ea",
                rows.value(body, "App language",
                        () -> AppLanguage.isHebrew() ? "עברית" : "English", this::chooseLanguage));
        DesignSettings.addChoice(body, index, "theme", "Theme", null, "theme dark light mode night day color \u05e2\u05d9\u05e6\u05d5\u05d1 \u05e2\u05e8\u05db\u05ea \u05e0\u05d5\u05e9\u05d0 \u05db\u05d4\u05d4 \u05d1\u05d4\u05d9\u05e8 \u05de\u05e6\u05d1 \u05dc\u05d9\u05dc\u05d4",
                where, new String[]{"Dark", "Light"}, false,
                () -> prefs.getBoolean(KEY_THEME, true) ? 0 : 1,
                choice -> {
                    prefs.edit().putBoolean(KEY_THEME, choice == 0).apply();
                    AppCompatDelegate.setDefaultNightMode(choice == 0
                            ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
                });
        entry("start_page", "Start page", where, "start page open launch home first screen \u05e2\u05de\u05d5\u05d3 \u05e4\u05ea\u05d9\u05d7\u05d4 \u05de\u05e1\u05da \u05e8\u05d0\u05e9\u05d5\u05df",
                rows.value(body, "Start page", this::startPageName, this::chooseStartPage));
        entry("transitions", "Screen transitions", where, "animation animations motion transitions screen fade slide \u05d0\u05e0\u05d9\u05de\u05e6\u05d9\u05d4 \u05d0\u05e0\u05d9\u05de\u05e6\u05d9\u05d5\u05ea \u05de\u05e2\u05d1\u05e8\u05d9\u05dd \u05de\u05e1\u05db\u05d9\u05dd",
                rows.toggle(body, "Screen transitions", "Soft fades between screens",
                        ScreenTransitions::enabled,
                        on -> ScreenTransitions.setEnabled(requireContext(), on)));
        entry("tips", "Tips on launch", where, "tips did you know hint popup \u05d4\u05d9\u05d3\u05e2\u05ea \u05d8\u05d9\u05e4\u05d9\u05dd",
                rows.toggle(body, "Tips on launch", null,
                        () -> DidYouKnow.enabled(requireContext()),
                        on -> DidYouKnow.setEnabled(requireContext(), on)));
        View duration = DesignSettings.buildTips(body, index);
        rows.dependsOn(() -> DidYouKnow.enabled(requireContext()), duration);
        entry("replay_tour", "Replay the tour", where,
                "tour guide onboarding welcome replay סיור הדרכה מדריך פתיחה",
                rows.value(body, "Replay the tour", () -> "",
                        () -> Onboarding.showWelcome((MainActivity) requireActivity())));
    }

    private void buildChart() {
        android.content.Context c = requireContext();
        LinearLayout body = cards.add("chart", DesignSettings.WHERE_CHART, "hub_chart",
                "chart display design \u05d2\u05e8\u05e3 \u05ea\u05e6\u05d5\u05d2\u05d4 \u05e2\u05d9\u05e6\u05d5\u05d1", () -> join(
                        prefs.getString(ChartFragment.KEY_DEFAULT_TIMEFRAME, "1Y"),
                        "ATR " + new String[]{"hidden", "$", "%", "$ + %"}[
                                Math.max(0, Math.min(3, StockMetrics.atrMode(c)))],
                        !prefs.getBoolean("chart_show_volume", true) ? "No volume"
                                : prefs.getBoolean("chart_volume_separate", true)
                                ? "Volume: own pane" : "Volume: on chart"));
        String where = DesignSettings.WHERE_CHART;
        entry("design_hub", "Display & design", where, "display design appearance look customize \u05ea\u05e6\u05d5\u05d2\u05d4 \u05e2\u05d9\u05e6\u05d5\u05d1 \u05de\u05e8\u05d0\u05d4 \u05d4\u05ea\u05d0\u05de\u05d4",
                index.get(index.size() - 1).target);
        entry("default_range", "Default visible range", where, "timeframe range period 1y 6m \u05d8\u05d5\u05d5\u05d7 \u05ea\u05e7\u05d5\u05e4\u05d4 \u05d1\u05e8\u05d9\u05e8\u05ea \u05de\u05d7\u05d3\u05dc",
                rows.value(body, "Default visible range",
                        () -> prefs.getString(ChartFragment.KEY_DEFAULT_TIMEFRAME, "1Y"),
                        this::chooseDefaultRange));
        entry("change_percent", "Chart change percentage", where, "change percent percentage basis daily \u05d0\u05d7\u05d5\u05d6 \u05e9\u05d9\u05e0\u05d5\u05d9",
                rows.value(body, "Chart change percentage",
                        () -> ChartFragment.CHANGE_BASIS_LABELS[ChartFragment.changeBasis(prefs)],
                        this::chooseChangeBasis));
        entry("default_symbol", "Startup symbol", where, "default symbol startup last viewed fixed \u05e1\u05d9\u05de\u05d5\u05dc \u05d1\u05e8\u05d9\u05e8\u05ea \u05de\u05d7\u05d3\u05dc \u05e4\u05ea\u05d9\u05d7\u05d4",
                rows.value(body, "Startup symbol", () -> fixedSymbol()
                                ? "Fixed: " + prefs.getString(MainActivity.KEY_DEFAULT_SYMBOL, "SPY")
                                : "Last viewed", this::chooseStartupSymbol));
        entry("price_line", "Price line", where, "price line dashed latest price green red \u05e7\u05d5 \u05de\u05d7\u05d9\u05e8 \u05de\u05e7\u05d5\u05d5\u05e7\u05d5 \u05de\u05d7\u05d9\u05e8 \u05d0\u05d7\u05e8\u05d5\u05df",
                rows.toggle(body, "Price line", "A dashed line at the latest price",
                        () -> prefs.getBoolean(ChartFragment.KEY_PRICE_LINE, true),
                        on -> prefs.edit().putBoolean(ChartFragment.KEY_PRICE_LINE, on).apply()));
        entry("alert_lines", "Alert lines", where, "alert line dashed price \u05e7\u05d5 \u05d4\u05ea\u05e8\u05d0\u05d4 \u05de\u05e7\u05d5\u05d5\u05e7\u05d5",
                rows.toggle(body, "Alert lines", "A dashed line at each price alert of the stock",
                        () -> prefs.getBoolean(ChartFragment.KEY_ALERT_LINES, true),
                        on -> prefs.edit().putBoolean(ChartFragment.KEY_ALERT_LINES, on).apply()));
        entry("extended_line", "Pre-market and after-hours line", where, "premarket pre-market after hours extended line history \u05de\u05e1\u05d7\u05e8 \u05de\u05d5\u05e7\u05d3\u05dd \u05de\u05d0\u05d5\u05d7\u05e8 \u05e7\u05d5 \u05d4\u05d9\u05e1\u05d8\u05d5\u05e8\u05d9\u05d4 \u05e4\u05e8\u05d9\u05de\u05e8\u05e7\u05d8",
                rows.value(body, "Pre-market and after-hours line",
                        () -> ChartFragment.EXTENDED_LABELS[ChartFragment.extendedChoice(prefs)],
                        () -> pick("Pre-market and after-hours line", ChartFragment.EXTENDED_LABELS,
                                ChartFragment.extendedChoice(prefs),
                                which -> ChartFragment.saveExtendedChoice(prefs, which))));
        entry("market_status", "Market status", where, "market open closed trading holiday dot \u05de\u05e1\u05d7\u05e8 \u05e4\u05ea\u05d5\u05d7 \u05e1\u05d2\u05d5\u05e8 \u05d7\u05d2 \u05e0\u05e7\u05d5\u05d3\u05d4",
                rows.toggle(body, "Market status",
                        "A blue dot while trading, a purple one with the next opening",
                        () -> prefs.getBoolean(ChartFragment.KEY_MARKET_STATUS, true),
                        on -> prefs.edit().putBoolean(ChartFragment.KEY_MARKET_STATUS, on).apply()));
        entry("axis_labels", "Prices on the axis", where, "axis price volume label \u05e6\u05d9\u05e8 \u05de\u05d7\u05d9\u05e8 \u05d5\u05d5\u05dc\u05d9\u05d5\u05dd",
                rows.toggle(body, "Prices on the axis",
                        "The price, the volume and its average written on the axis",
                        () -> prefs.getBoolean(ChartFragment.KEY_AXIS_LABELS, true),
                        on -> prefs.edit().putBoolean(ChartFragment.KEY_AXIS_LABELS, on).apply()));
        entry("volume_average", "Volume average line", where, "volume average 30 \u05d5\u05d5\u05dc\u05d9\u05d5\u05dd \u05de\u05de\u05d5\u05e6\u05e2 \u05e7\u05d5",
                rows.toggle(body, "Volume average line",
                        "The average volume of the last 30 candles",
                        () -> prefs.getBoolean(ChartFragment.KEY_VOLUME_AVERAGE, true),
                        on -> prefs.edit().putBoolean(ChartFragment.KEY_VOLUME_AVERAGE, on).apply()));
        DesignSettings.buildChart(requireActivity(), body, index);
        rows.dependsOn(() -> StockMetrics.atrMode(c) != 0, target("atr_colors"));
        rows.dependsOn(() -> prefs.getBoolean("chart_show_volume", true), target("volume_colors"));
    }

    private void buildPortfolio() {
        LinearLayout body = cards.add("portfolio", DesignSettings.WHERE_PORTFOLIO, "hub_portfolio",
                "portfolio display design \u05e4\u05d5\u05e8\u05d8\u05e4\u05d5\u05dc\u05d9\u05d5 \u05ea\u05e6\u05d5\u05d2\u05d4 \u05e2\u05d9\u05e6\u05d5\u05d1", () -> join(
                        new String[]{"Stocks only", "Stocks + long-term", "Long-term only"}[
                                AssetsOverview.parseMode(prefs.getString(
                                        AssetsOverview.PREF_HERO_MODE, "")).ordinal()],
                        prefs.getBoolean("hero_return_amount_big", true)
                                ? "Return: amount" : "Return: percent"));
        DesignSettings.buildPortfolio(body, index);
        String where = DesignSettings.WHERE_PORTFOLIO;
        entry("card_price", "Price on the trade card", where, "price card position \u05de\u05d7\u05d9\u05e8 \u05e7\u05d5\u05d1\u05d9\u05d4 \u05db\u05e8\u05d8\u05d9\u05e1 \u05d8\u05e8\u05d9\u05d9\u05d3",
                rows.toggle(body, "Price on the trade card",
                        "The current price of each stock in the portfolio",
                        () -> prefs.getBoolean(StocksAdapter.KEY_CARD_PRICE, true),
                        on -> prefs.edit().putBoolean(StocksAdapter.KEY_CARD_PRICE, on).apply()));
        entry("count_animation", "Counting total", where, "count animation total amount number אנימציה ספירה סכום מספר",
                rows.toggle(body, "Counting total",
                        "The portfolio total counts to its new amount, green up and red down",
                        () -> CountingText.enabled(requireContext()),
                        on -> prefs.edit().putBoolean(CountingText.KEY_ENABLED, on).apply()));
        View average = rows.toggle(body, "150-day average on the picture", null,
                () -> TradeChartImage.withAverage(prefs),
                on -> prefs.edit().putBoolean(TradeChartImage.KEY_AVERAGE, on).apply());
        entry("trade_picture", "Chart picture with a new trade", where, "screenshot chart picture trade \u05e6\u05d9\u05dc\u05d5\u05dd \u05d2\u05e8\u05e3 \u05e2\u05e1\u05e7\u05d4",
                rows.toggle(body, "Chart picture with a new trade",
                        "Saved in the app with a line at the buy price",
                        () -> TradeChartImage.enabled(prefs),
                        on -> prefs.edit().putBoolean(TradeChartImage.KEY_ENABLED, on).apply()));
        entry("trade_picture_average", "150-day average on the picture", where, "150 average picture \u05de\u05de\u05d5\u05e6\u05e2 \u05e6\u05d9\u05dc\u05d5\u05dd", average);
        rows.dependsOn(() -> TradeChartImage.enabled(prefs), average);
    }

    private void buildWatchlist() {
        String where = "Watchlist & navigation";
        LinearLayout body = cards.add("watchlist", where, null, null, () ->
                prefs.getBoolean(WatchlistFragment.KEY_WATCHLIST_NAV, true)
                        ? "Tap opens Chart" : "Tap stays on the watchlist");
        entry("watchlist_nav", "Tap stock opens Chart tab", where, "watchlist tap open chart navigation \u05e8\u05e9\u05d9\u05de\u05ea \u05de\u05e2\u05e7\u05d1 \u05dc\u05d7\u05d9\u05e6\u05d4 \u05de\u05e0\u05d9\u05d4 \u05d2\u05e8\u05e3",
                rows.toggle(body, "Tap stock opens Chart tab", null,
                        () -> prefs.getBoolean(WatchlistFragment.KEY_WATCHLIST_NAV, true),
                        on -> prefs.edit().putBoolean(
                                WatchlistFragment.KEY_WATCHLIST_NAV, on).apply()));
        entry("sp500_breadth", "S&P 500 rising and falling stocks", where, "breadth s&p 500 up down stocks sectors רוחב שוק עולות יורדות מניות סקטורים",
                rows.toggle(body, "S&P 500 rising and falling stocks",
                        "Shown at the top of the Sectors window",
                        () -> MarketBreadth.enabled(requireContext()),
                        on -> prefs.edit().putBoolean(MarketBreadth.KEY_ENABLED, on).apply()));
        entry("hide_keyboard", "Hide keyboard after adding stock", where, "keyboard hide add stock watchlist \u05de\u05e7\u05dc\u05d3\u05ea \u05d4\u05e1\u05ea\u05e8\u05d4",
                rows.toggle(body, "Hide keyboard after adding stock", null,
                        () -> prefs.getBoolean(WatchlistFragment.KEY_WATCHLIST_HIDE_KB, true),
                        on -> prefs.edit().putBoolean(
                                WatchlistFragment.KEY_WATCHLIST_HIDE_KB, on).apply()));
    }

    private void buildAlerts() {
        String where = "Alerts & summaries";
        LinearLayout body = cards.add("alerts", where, null, null, this::alertsSummary);
        entry("price_alerts", "Price target alerts", where, "alerts notification target price \u05d4\u05ea\u05e8\u05d0\u05d5\u05ea \u05d9\u05e2\u05d3 \u05de\u05d7\u05d9\u05e8",
                rows.toggle(body, "Price target alerts",
                        "Alert when a stock reaches its target price, checked every minute, "
                                + "also when the app is closed",
                        () -> prefs.getBoolean(KEY_PRICE_ALERTS, false), this::setPriceAlerts));

        entry("alert_list", "Active alerts", where, "alerts list active \u05e8\u05e9\u05d9\u05de\u05ea \u05d4\u05ea\u05e8\u05d0\u05d5\u05ea \u05e4\u05e2\u05d9\u05dc\u05d5\u05ea",
                rows.value(body, "Active alerts", () -> "",
                        () -> PriceAlerts.showList(requireActivity())));

        entry("daily_email", "Daily summary", where, "daily summary email report \u05e1\u05d9\u05db\u05d5\u05dd \u05d9\u05d5\u05de\u05d9 \u05de\u05d9\u05d9\u05dc \u05d3\u05d5\u05d7",
                rows.toggle(body, "Daily summary",
                        "Tuesday through Saturday, after each US trading day",
                        this::dailyOn, this::setDailySummary));
        View time = rows.value(body, "Daily summary time", this::dailyTimeText,
                this::chooseDailyTime);
        entry("summary_time", "Daily summary time", where,
                "daily summary time hour שעה שעת סיכום יומי", time);
        View onTime = rows.value(body, "Sending on time", this::onTimeText, this::showOnTimeDialog);
        entry("summary_on_time", "Sending on time", where,
                "exact alarm battery background on time בזמן סוללה רקע התראה מדויקת", onTime);
        rows.dependsOn(this::dailyOn, time, onTime);

        entry("weekly_email", "Weekly summary", where, "weekly summary email report \u05e1\u05d9\u05db\u05d5\u05dd \u05e9\u05d1\u05d5\u05e2\u05d9 \u05de\u05d9\u05d9\u05dc \u05d3\u05d5\u05d7",
                rows.toggle(body, "Weekly summary",
                        "Uses the same content, language and recipient as the daily summary",
                        this::weeklyOn, this::setWeeklySummary));
        View day = rows.value(body, "Weekly summary day", this::weeklyDayName, this::chooseWeeklyDay);
        View weeklyTime = rows.value(body, "Weekly summary time", this::weeklyTimeText,
                this::chooseWeeklyTime);
        entry("weekly_day", "Weekly summary day", where, "weekly day יום סיכום שבועי", day);
        entry("weekly_time", "Weekly summary time", where,
                "weekly time hour שעה שעת סיכום שבועי", weeklyTime);
        rows.dependsOn(this::weeklyOn, day, weeklyTime);

        View delivery = rows.value(body, "Deliver the summary", this::deliveryText,
                this::chooseDelivery);
        View content = rows.value(body, "Summary content", this::contentText,
                this::showSummaryContentDialog);
        View language = rows.value(body, "Email language",
                () -> "he".equals(DailySummaryEmailService.language(prefs)) ? "עברית" : "English",
                this::chooseSummaryLanguage);
        View recipient = rows.value(body, "Send to", () -> {
            String saved = prefs.getString(DailySummaryEmailService.KEY_RECIPIENT, "");
            return saved == null || saved.trim().isEmpty() ? "My account email" : saved.trim();
        }, this::showSummaryRecipientDialog);
        entry("summary_delivery", "Deliver the summary", where,
                "delivery email app both summary סיכום מסירה מייל אפליקציה", delivery);
        entry("summary_content", "Summary content", where,
                "content include summary תוכן סיכום מה לכלול", content);
        entry("summary_language", "Email language", where,
                "email summary language שפה שפת המייל סיכום", language);
        entry("summary_recipient", "Send to", where,
                "recipient email summary address נמען כתובת מייל סיכום", recipient);
        rows.dependsOn(() -> dailyOn() || weeklyOn(), delivery, content, language, recipient);

        entry("send_now", "Send a summary now", where,
                "send now daily weekly period summary שליחה עכשיו סיכום תקופה",
                rows.value(body, "Send a summary now", () -> "", this::chooseSendNow));
    }

    private void buildAccount() {
        String where = "Account & about";
        LinearLayout body = cards.add("account", where, null, null, this::accountName);
        entry("account", "Logged in as", where, "account login email fingerprint חשבון התחברות טביעת אצבע",
                rows.info(body, "Logged in as", this::accountName));
        entry("export", "Export my data", where, "export download data csv excel \u05d9\u05d9\u05e6\u05d5\u05d0 \u05e0\u05ea\u05d5\u05e0\u05d9\u05dd \u05d4\u05d5\u05e8\u05d3\u05d4",
                rows.value(body, "Export my data", () -> "", this::showExportDialog));
        entry("version", "App version", where, "version about info update \u05d2\u05e8\u05e1\u05d4 \u05de\u05d9\u05d3\u05e2 \u05e2\u05dc",
                rows.info(body, "App version", () -> "v" + BuildConfig.VERSION_NAME));
        TextView about = rows.note(body, "MogoMarket is a smart stock market trading app that lets you track real-time prices, manage your portfolio, simulate trades, and analyze your performance using AI. It supports a watchlist with price alerts, closed trades history, and a built-in trading simulator.");
        TextView more = rows.note(body, "Developer: MogoMarket Team  ·  Built with Firebase and Gemini AI");
        about.setVisibility(View.GONE);
        more.setVisibility(View.GONE);
        View aboutRow = rows.value(body, "About MogoMarket", () -> "", () -> {
            int next = about.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE;
            about.setVisibility(next);
            more.setVisibility(next);
        });
        // The text opens under its own row.
        body.removeView(aboutRow);
        body.addView(aboutRow, body.indexOfChild(about));
        entry("about", "About MogoMarket", where, "about developer אודות מפתח", aboutRow);
        entry("logout", "Log out", where, "log out logout sign out account \u05d4\u05ea\u05e0\u05ea\u05e7\u05d5\u05ea \u05d9\u05e6\u05d9\u05d0\u05d4 \u05d7\u05e9\u05d1\u05d5\u05df",
                rows.action(body, "Log out", R.color.pf_ffffff, this::logOut));
        entry("delete_account", "Delete Account", where,
                "delete account remove erase מחיקה מחיקת חשבון",
                rows.action(body, "Delete Account", R.color.pf_ff7279,
                        this::showDeleteAccountDialog));
    }

    /** The parts of a card's summary, each in the app's language. */
    private static String join(String... parts) {
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (out.length() > 0) out.append(" · ");
            out.append(AppLanguage.tr(part));
        }
        return out.toString();
    }

    private View target(String key) {
        for (SettingsEntry e : index) if (key.equals(e.key)) return e.target;
        throw new IllegalStateException("No setting " + key);
    }

    // ─── General ──────────────────────────────────────────────────────────────

    private static final int[] START_IDS = {R.id.nav_chart, R.id.nav_stocks, R.id.nav_portfolio,
            R.id.nav_closed_trades, R.id.nav_settings};
    private static final String[] START_LABELS = {"Chart", "Watchlist", "Portfolio", "Trades",
            "Settings"};

    private int startPageIndex() {
        int saved = StartPage.read(prefs);
        for (int i = 0; i < START_IDS.length; i++) if (START_IDS[i] == saved) return i;
        return 0;
    }

    private String startPageName() {
        return START_LABELS[startPageIndex()];
    }

    private void chooseStartPage() {
        pick("Start page", START_LABELS, startPageIndex(),
                which -> StartPage.save(prefs, START_IDS[which]));
    }

    /** Switches the whole app between English and Hebrew. */
    private void chooseLanguage() {
        pick("App language", new String[]{"English", "עברית"}, AppLanguage.isHebrew() ? 1 : 0,
                which -> {
                    if ((which == 1) == AppLanguage.isHebrew()) return;
                    AppLanguage.set(requireContext().getApplicationContext(), which == 1);
                    requireActivity().recreate();
                });
    }

    private void pick(String title, String[] labels, int selected,
                      java.util.function.IntConsumer onPick) {
        new LAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    dialog.dismiss();
                    onPick.accept(which);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ─── Chart ────────────────────────────────────────────────────────────────

    private void chooseDefaultRange() {
        String[] ranges = ChartFragment.getTimeframeLabels();
        int selected = java.util.Arrays.asList(ranges).indexOf(
                prefs.getString(ChartFragment.KEY_DEFAULT_TIMEFRAME, "1Y"));
        pick("Default visible range", ranges, Math.max(0, selected), which -> {
            prefs.edit().putString(ChartFragment.KEY_DEFAULT_TIMEFRAME, ranges[which]).apply();
            ChartFragment.forgetPickedRange();
        });
    }

    private void chooseChangeBasis() {
        pick("Chart change percentage", ChartFragment.CHANGE_BASIS_LABELS,
                ChartFragment.changeBasis(prefs),
                which -> prefs.edit().putInt(ChartFragment.KEY_CHANGE_BASIS, which).apply());
    }

    private boolean fixedSymbol() {
        return "fixed".equals(prefs.getString(ChartFragment.KEY_SYMBOL_MODE, "last"));
    }

    /** One window for both parts of the choice: which mode, and which symbol when it is fixed. */
    private void chooseStartupSymbol() {
        android.widget.RadioGroup modes = new android.widget.RadioGroup(requireContext());
        android.widget.RadioButton last = new android.widget.RadioButton(requireContext());
        android.widget.RadioButton fixed = new android.widget.RadioButton(requireContext());
        last.setText("Last viewed");
        fixed.setText("Always the same symbol");
        for (android.widget.RadioButton option : new android.widget.RadioButton[]{last, fixed}) {
            option.setId(View.generateViewId());
            option.setMinHeight(Onboarding.dp(requireContext(), 48));
            modes.addView(option);
        }
        EditText symbol = new EditText(requireContext());
        symbol.setHint("Symbol, for example SPY");
        symbol.setSingleLine(true);
        symbol.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        symbol.setText(prefs.getString(MainActivity.KEY_DEFAULT_SYMBOL, "SPY"));
        modes.setOnCheckedChangeListener((group, id) -> symbol.setEnabled(id == fixed.getId()));
        modes.check(fixedSymbol() ? fixed.getId() : last.getId());
        symbol.setEnabled(fixedSymbol());

        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Onboarding.dp(requireContext(), 20);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(modes);
        box.addView(symbol);
        new LAlertDialogBuilder(requireContext())
                .setTitle("Startup symbol")
                .setView(box)
                .setPositiveButton("Save", (dialog, which) -> {
                    SharedPreferences.Editor editor = prefs.edit();
                    boolean isFixed = fixed.isChecked();
                    editor.putString(ChartFragment.KEY_SYMBOL_MODE, isFixed ? "fixed" : "last");
                    if (isFixed) {
                        String value = symbol.getText().toString().trim().toUpperCase(Locale.ROOT);
                        if (value.isEmpty()) value = "SPY";
                        editor.putString(MainActivity.KEY_DEFAULT_SYMBOL, value);
                        editor.putString(MainActivity.KEY_LAST_SYMBOL, value);
                    }
                    editor.apply();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ─── Alerts and summaries ─────────────────────────────────────────────────

    private boolean dailyOn() {
        return prefs.getBoolean(KEY_DAILY_EMAIL, false);
    }

    private boolean weeklyOn() {
        return prefs.getBoolean(DailySummaryEmailService.KEY_WEEKLY_ENABLED, false);
    }

    private String alertsSummary() {
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (prefs.getBoolean(KEY_PRICE_ALERTS, false)) parts.add("Price alerts on");
        if (dailyOn()) parts.add("Daily " + dailyTimeText());
        if (weeklyOn()) parts.add("Weekly " + weeklyDayName() + " " + weeklyTimeText());
        return parts.isEmpty() ? AppLanguage.tr("All off") : join(parts.toArray(new String[0]));
    }

    private void setPriceAlerts(boolean on) {
        prefs.edit().putBoolean(KEY_PRICE_ALERTS, on).apply();
        ServerAlerts.refresh(requireContext());
        if (on) PriceAlertScheduler.schedule(requireContext());
        else PriceAlertScheduler.cancel(requireContext());
        AppLanguage.toast(requireContext(), on ? "Price target alerts enabled"
                : "Price target alerts disabled", Toast.LENGTH_SHORT).show();
    }

    private void setDailySummary(boolean on) {
        prefs.edit().putBoolean(KEY_DAILY_EMAIL, on).apply();
        if (!on) {
            DailySummaryEmailService.cancelDailySummary(requireContext());
            AppLanguage.toast(requireContext(), "Daily summary email disabled",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        DailySummaryEmailService.scheduleDailySummary(requireContext());
        AppLanguage.toast(requireContext(), "Daily summary enabled Tuesday through Saturday",
                Toast.LENGTH_LONG).show();
        askForExactAlarms();
    }

    private void askForExactAlarms() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        android.app.AlarmManager alarmManager =
                requireContext().getSystemService(android.app.AlarmManager.class);
        if (alarmManager == null || alarmManager.canScheduleExactAlarms()) return;
        new LAlertDialogBuilder(requireContext())
                .setTitle("Allow exact alarms")
                .setMessage("Allow MogoMarket to schedule exact alarms so the email can be sent at "
                        + dailyTimeText() + ".")
                .setPositiveButton("Open settings", (dialog, which) -> startActivity(new Intent(
                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + requireContext().getPackageName()))))
                .setNegativeButton("Not now", null)
                .show();
    }

    private boolean exactAlarmsAllowed() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true;
        android.app.AlarmManager alarms =
                requireContext().getSystemService(android.app.AlarmManager.class);
        return alarms != null && alarms.canScheduleExactAlarms();
    }

    private boolean batteryUnrestricted() {
        android.os.PowerManager power =
                requireContext().getSystemService(android.os.PowerManager.class);
        return power != null
                && power.isIgnoringBatteryOptimizations(requireContext().getPackageName());
    }

    private String onTimeText() {
        return exactAlarmsAllowed() && batteryUnrestricted() ? "All set" : "Can be improved";
    }

    /** What decides whether the summary leaves at the chosen minute, and the switches for it. */
    private void showOnTimeDialog() {
        boolean exact = exactAlarmsAllowed();
        boolean battery = batteryUnrestricted();
        String message = AppLanguage.tr("The summary is sent at the time you chose, also when the app is closed. Two phone settings help it leave on time:")
                + "\n\n" + (exact ? "✓ " : "✗ ") + AppLanguage.tr("Exact alarms")
                + "\n" + (battery ? "✓ " : "✗ ") + AppLanguage.tr("No battery restriction for MogoMarket")
                + "\n\n" + AppLanguage.tr("It needs an internet connection, and it cannot be sent while the phone is off or after a force stop. It is then sent within 12 hours, once that is possible.");
        LAlertDialogBuilder dialog = new LAlertDialogBuilder(requireContext());
        dialog.setTitle("Sending on time").setMessage(message).setNegativeButton("Close", null);
        if (!exact) {
            dialog.setPositiveButton("Allow exact alarms", (d, which) -> openPhoneSettings(new Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + requireContext().getPackageName()))));
        }
        if (!battery) {
            dialog.setNeutralButton("Battery settings", (d, which) -> openPhoneSettings(
                    new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        }
        dialog.show();
    }

    private void openPhoneSettings(Intent intent) {
        try {
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException e) {
            AppLanguage.toast(requireContext(), "This phone has no such settings page",
                    Toast.LENGTH_LONG).show();
        }
    }

    private String dailyTimeText() {
        return String.format(Locale.US, "%02d:%02d",
                prefs.getInt(DailySummaryEmailService.KEY_HOUR, 8),
                prefs.getInt(DailySummaryEmailService.KEY_MINUTE, 0));
    }

    private void chooseDailyTime() {
        new TimePickerDialog(requireContext(), (picker, hour, minute) -> {
            prefs.edit().putInt(DailySummaryEmailService.KEY_HOUR, hour)
                    .putInt(DailySummaryEmailService.KEY_MINUTE, minute).apply();
            if (dailyOn()) DailySummaryEmailService.scheduleDailySummary(requireContext());
        }, prefs.getInt(DailySummaryEmailService.KEY_HOUR, 8),
                prefs.getInt(DailySummaryEmailService.KEY_MINUTE, 0), true).show();
    }

    private static final String[] DELIVERY = {"email", "app", "both"};
    private static final String[] DELIVERY_LABELS = {"By email", "In the app", "Both"};

    private int deliveryIndex() {
        return Math.max(0, java.util.Arrays.asList(DELIVERY).indexOf(
                DailySummaryEmailService.delivery(prefs)));
    }

    private String deliveryText() {
        return DELIVERY_LABELS[deliveryIndex()];
    }

    private void chooseDelivery() {
        pick("Deliver the summary", DELIVERY_LABELS, deliveryIndex(), which ->
                prefs.edit().putString(DailySummaryEmailService.KEY_DELIVERY,
                        DELIVERY[which]).apply());
    }

    private String contentText() {
        int on = 0;
        for (String id : DailySummaryReport.ITEM_IDS) {
            if (DailySummaryEmailService.isItemEnabled(prefs, id)) on++;
        }
        return on + " of " + DailySummaryReport.ITEM_IDS.length;
    }

    private void chooseSummaryLanguage() {
        pick("Email language", new String[]{"English", "עברית"},
                "he".equals(DailySummaryEmailService.language(prefs)) ? 1 : 0, which ->
                        prefs.edit().putString(DailySummaryEmailService.KEY_LANGUAGE,
                                which == 1 ? "he" : "en").apply());
    }

    private void setWeeklySummary(boolean on) {
        prefs.edit().putBoolean(DailySummaryEmailService.KEY_WEEKLY_ENABLED, on).apply();
        if (on) {
            DailySummaryEmailService.scheduleWeeklySummary(requireContext());
            AppLanguage.toast(requireContext(), "Weekly summary enabled: every " + weeklyDayName()
                    + " at " + weeklyTimeText(), Toast.LENGTH_LONG).show();
        } else {
            DailySummaryEmailService.cancelWeeklySummary(requireContext());
            AppLanguage.toast(requireContext(), "Weekly summary email disabled",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void chooseWeeklyDay() {
        int current = prefs.getInt(DailySummaryEmailService.KEY_WEEKLY_DAY,
                DailySummaryEmailService.DEFAULT_WEEKLY_DAY);
        int selected = 0;
        for (int i = 0; i < WEEK_DAYS.length; i++) if (WEEK_DAYS[i] == current) selected = i;
        pick("Send the weekly summary on", WEEK_DAY_NAMES, selected, which -> {
            prefs.edit().putInt(DailySummaryEmailService.KEY_WEEKLY_DAY, WEEK_DAYS[which]).apply();
            if (weeklyOn()) DailySummaryEmailService.scheduleWeeklySummary(requireContext());
        });
    }

    private void chooseWeeklyTime() {
        new TimePickerDialog(requireContext(), (picker, hour, minute) -> {
            prefs.edit().putInt(DailySummaryEmailService.KEY_WEEKLY_HOUR, hour)
                    .putInt(DailySummaryEmailService.KEY_WEEKLY_MINUTE, minute).apply();
            if (weeklyOn()) DailySummaryEmailService.scheduleWeeklySummary(requireContext());
        }, prefs.getInt(DailySummaryEmailService.KEY_WEEKLY_HOUR,
                DailySummaryEmailService.DEFAULT_WEEKLY_HOUR),
                prefs.getInt(DailySummaryEmailService.KEY_WEEKLY_MINUTE, 0), true).show();
    }

    private void chooseSendNow() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.isAnonymous() || user.getEmail() == null
                || user.getEmail().trim().isEmpty()) {
            AppLanguage.toast(requireContext(), "No valid user email found",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        new LAlertDialogBuilder(requireContext())
                .setTitle("Send a summary now")
                .setItems(new String[]{"Daily summary", "Weekly summary", "Summary for a period"},
                        (dialog, which) -> {
                            if (which == 0) {
                                AppLanguage.toast(requireContext(), "Sending daily summary email...",
                                        Toast.LENGTH_SHORT).show();
                                DailySummaryEmailService.sendNow(requireContext(), true);
                            } else if (which == 1) {
                                AppLanguage.toast(requireContext(),
                                        "Sending weekly summary email...", Toast.LENGTH_SHORT).show();
                                DailySummaryEmailService.sendWeeklyNow(requireContext(), true);
                            } else {
                                choosePeriod();
                            }
                        })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ─── Account ──────────────────────────────────────────────────────────────

    private String accountName() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null || user.isAnonymous() || user.getEmail() == null
                ? "Guest" : user.getEmail();
    }

    private void logOut() {
        android.app.Activity activity = requireActivity();
        // This phone stops getting the user's price alerts, then the user signs out.
        ServerAlerts.unregister(activity, () -> {
            FirebaseAuth.getInstance().signOut();
            Intent intent = new Intent(activity, AuthLogin.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            activity.startActivity(intent);
        });
    }

    // ─── Finding a setting: the search, and the links that open one ─────────────

    private final java.util.List<SettingsEntry> index = new java.util.ArrayList<>();
    private final java.util.Map<View, Runnable> accordionOpeners = new java.util.HashMap<>();
    private android.widget.ScrollView scrollView;

    private void entry(String key, String title, String where, String keywords, View target) {
        if (target == null) return;
        index.add(new SettingsEntry(key, title, where, keywords, target, null));
    }

    private void focusKey(String key) {
        for (SettingsEntry e : index) {
            if (key.equals(e.key)) {
                focusEntry(e);
                return;
            }
        }
    }

    /** Opens the card the row is in, scrolls to the row and makes it glow for a moment. */
    private void focusEntry(SettingsEntry e) {
        hideKeyboard();
        if (e.action != null) {
            e.action.run();
            return;
        }
        final View target = e.target;
        if (target == null || scrollView == null) return;
        View card = target;
        while (card != null && !(card instanceof com.google.android.material.card.MaterialCardView)) {
            card = card.getParent() instanceof View ? (View) card.getParent() : null;
        }
        Runnable open = card == null ? null : accordionOpeners.get(card);
        if (open != null) open.run();
        scrollView.postDelayed(() -> {
            if (scrollView == null) return;
            int y = 0;
            View cur = target;
            View content = scrollView.getChildAt(0);
            while (cur != null && cur != content) {
                y += cur.getTop();
                cur = cur.getParent() instanceof View ? (View) cur.getParent() : null;
            }
            float d = getResources().getDisplayMetrics().density;
            scrollView.smoothScrollTo(0, Math.max(0, y - Math.round(24 * d)));
            glow(target);
            SettingsLinks.setShownSetting(target);
        }, 320);
    }

    private void glow(final View target) {
        final float d = getResources().getDisplayMetrics().density;
        final android.graphics.drawable.Drawable old = target.getBackground();
        final android.graphics.drawable.GradientDrawable glow =
                new android.graphics.drawable.GradientDrawable();
        glow.setCornerRadius(12 * d);
        target.setBackground(glow);
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(2400);
        a.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            int alpha = (int) (120 * (1f - t) * (0.5 + 0.5 * Math.cos(t * Math.PI * 4)));
            glow.setColor(android.graphics.Color.argb(alpha, 34, 211, 238));
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                target.setBackground(old);
            }
        });
        a.start();
    }

    private void hideKeyboard() {
        View focus = getView();
        if (focus == null) return;
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
    }

    /** The search box at the top: type a word, in English or Hebrew, and tap what you meant. */
    private void setupSearch(View root) {
        final LinearLayout header = root.findViewById(R.id.settingsHeader);
        final android.widget.ScrollView resultsScroll = root.findViewById(R.id.settingsResultsScroll);
        final android.content.Context c = requireContext();
        final float d = getResources().getDisplayMetrics().density;
        final int primary = com.google.android.material.color.MaterialColors.getColor(c,
                com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.WHITE);
        final int muted = com.google.android.material.color.MaterialColors.getColor(c,
                com.google.android.material.R.attr.colorOnSurfaceVariant, android.graphics.Color.GRAY);

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(android.view.Gravity.CENTER_VERTICAL);
        box.setPadding(Math.round(14 * d), Math.round(2 * d), Math.round(10 * d), Math.round(2 * d));
        android.graphics.drawable.GradientDrawable boxBg = new android.graphics.drawable.GradientDrawable();
        boxBg.setColor(getResources().getColor(R.color.pf_0b0f16, null));
        boxBg.setCornerRadius(16 * d);
        boxBg.setStroke(Math.max(1, Math.round(d)), getResources().getColor(R.color.pf_3322d3ee, null));
        box.setBackground(boxBg);

        TextView icon = new TextView(c);
        icon.setText("\uD83D\uDD0D");
        icon.setTextSize(16f);
        box.addView(icon);

        final EditText input = new EditText(c);
        input.setHint("Search settings");
        input.setHintTextColor(muted);
        input.setTextColor(primary);
        input.setTextSize(15f);
        input.setSingleLine(true);
        input.setBackground(null);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        input.setPadding(Math.round(10 * d), Math.round(12 * d), Math.round(6 * d), Math.round(12 * d));
        box.addView(input, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final TextView clear = new TextView(c);
        clear.setText("\u2715");
        clear.setTextSize(16f);
        clear.setTextColor(muted);
        clear.setPadding(Math.round(8 * d), Math.round(8 * d), Math.round(8 * d), Math.round(8 * d));
        clear.setVisibility(View.GONE);
        box.addView(clear);

        final LinearLayout results = root.findViewById(R.id.settingsResults);
        results.setPadding(Math.round(6 * d), Math.round(4 * d), Math.round(6 * d), Math.round(4 * d));
        android.graphics.drawable.GradientDrawable resultsBg = new android.graphics.drawable.GradientDrawable();
        resultsBg.setColor(getResources().getColor(R.color.pf_0b0f16, null));
        resultsBg.setCornerRadius(16 * d);
        resultsBg.setStroke(Math.max(1, Math.round(d)), getResources().getColor(R.color.pf_3322d3ee, null));
        results.setBackground(resultsBg);

        LinearLayout.LayoutParams boxParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        boxParams.topMargin = Math.round(8 * d);
        header.addView(box, boxParams);

        clear.setOnClickListener(x -> input.setText(""));
        input.setOnEditorActionListener((tv, action, event) -> {
            hideKeyboard();
            return true;
        });
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c2) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c2) {}

            @Override
            public void afterTextChanged(android.text.Editable s) {
                String query = s.toString().trim();
                clear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                results.removeAllViews();
                if (query.length() < 2) {
                    resultsScroll.setVisibility(View.GONE);
                    return;
                }
                java.util.List<SettingsEntry> found = searchSettings(query);
                resultsScroll.setVisibility(View.VISIBLE);
                if (found.isEmpty()) {
                    TextView none = new TextView(c);
                    none.setText(AppLanguage.tr("No setting found"));
                    none.setTextColor(muted);
                    none.setTextSize(13f);
                    none.setPadding(Math.round(10 * d), Math.round(12 * d), Math.round(10 * d), Math.round(12 * d));
                    results.addView(none);
                    return;
                }
                for (final SettingsEntry e : found) {
                    LinearLayout item = new LinearLayout(c);
                    item.setOrientation(LinearLayout.VERTICAL);
                    item.setPadding(Math.round(10 * d), Math.round(10 * d), Math.round(10 * d), Math.round(10 * d));
                    android.util.TypedValue tv = new android.util.TypedValue();
                    c.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
                    item.setBackgroundResource(tv.resourceId);
                    TextView title = new TextView(c);
                    title.setText(AppLanguage.tr(e.title));
                    title.setTextColor(primary);
                    title.setTextSize(14f);
                    title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
                    TextView where = new TextView(c);
                    where.setText(AppLanguage.tr(e.where));
                    where.setTextColor(muted);
                    where.setTextSize(11f);
                    item.addView(title);
                    item.addView(where);
                    item.setOnClickListener(x -> {
                        input.setText("");
                        focusEntry(e);
                    });
                    results.addView(item);
                }
            }
        });
    }

    /** Every word typed has to be in the name, the place or the keywords, in either language. */
    private java.util.List<SettingsEntry> searchSettings(String query) {
        String[] words = query.toLowerCase(Locale.ROOT).split("\\s+");
        java.util.List<SettingsEntry> first = new java.util.ArrayList<>();
        java.util.List<SettingsEntry> rest = new java.util.ArrayList<>();
        for (SettingsEntry e : index) {
            if (e.key.startsWith("hub_") || e.key.equals("chart_more")) continue;
            String title = (e.title + " " + AppLanguage.tr(e.title)).toLowerCase(Locale.ROOT);
            String all = title + " " + (e.where + " " + AppLanguage.tr(e.where) + " "
                    + e.keywords).toLowerCase(Locale.ROOT);
            boolean match = true;
            boolean inTitle = true;
            for (String w : words) {
                if (w.isEmpty()) continue;
                if (!all.contains(w)) { match = false; break; }
                if (!title.contains(w)) inTitle = false;
            }
            if (!match) continue;
            (inTitle ? first : rest).add(e);
        }
        first.addAll(rest);
        return first.size() > 7 ? new java.util.ArrayList<>(first.subList(0, 7)) : first;
    }

    private static final String KEY_SETTINGS_EXPANDED = "settings_expanded_cards";

    private void showSummaryContentDialog() {
        final String[] ids = DailySummaryReport.ITEM_IDS;
        final String[] labels = DailySummaryReport.ITEM_LABELS;
        final boolean[] checked = new boolean[ids.length];
        for (int i = 0; i < ids.length; i++) {
            checked[i] = DailySummaryEmailService.isItemEnabled(prefs, ids[i]);
        }
        new LAlertDialogBuilder(requireContext())
                .setTitle("Include in the daily and weekly summary")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) ->
                        checked[which] = isChecked)
                .setPositiveButton("Save", (dialog, which) -> {
                    SharedPreferences.Editor editor = prefs.edit();
                    for (int i = 0; i < ids.length; i++) {
                        editor.putBoolean(DailySummaryEmailService.KEY_ITEM_PREFIX + ids[i],
                                checked[i]);
                    }
                    editor.apply();
                    AppLanguage.toast(requireContext(), "Summary content saved",
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showSummaryRecipientDialog() {
        final android.widget.EditText input = new android.widget.EditText(requireContext());
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        input.setHint("name@example.com (separate several with commas)");
        input.setText(prefs.getString(DailySummaryEmailService.KEY_RECIPIENT, ""));
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout holder = new android.widget.FrameLayout(requireContext());
        holder.setPadding(pad, pad / 2, pad, 0);
        holder.addView(input);
        new LAlertDialogBuilder(requireContext())
                .setTitle("Who receives the summary?")
                .setMessage("Leave empty to use your account email.")
                .setView(holder)
                .setPositiveButton("Save", (dialog, which) -> {
                    String value = input.getText().toString().trim();
                    if (!value.isEmpty()) {
                        for (String part : value.split(",")) {
                            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(part.trim()).matches()) {
                                AppLanguage.toast(requireContext(),
                                        "Invalid email: " + part.trim(), Toast.LENGTH_LONG).show();
                                return;
                            }
                        }
                    }
                    prefs.edit().putString(DailySummaryEmailService.KEY_RECIPIENT, value).apply();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ─── Weekly summary ───────────────────────────────────────────────────────

    private static final int[] WEEK_DAYS = {Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY,
            Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY};
    private static final String[] WEEK_DAY_NAMES = {"Sunday", "Monday", "Tuesday", "Wednesday",
            "Thursday", "Friday", "Saturday"};

    /** Sends a summary for a period the user picks: two weeks, a month, or any number of days. */
    private void choosePeriod() {
            String[] labels = {"Last 7 days", "Last 14 days", "Last 30 days", "Last 90 days",
                    "Last 365 days", "Custom number of days..."};
            int[] days = {7, 14, 30, 90, 365, 0};
            new LAlertDialogBuilder(requireContext())
                    .setTitle("Summary for a period")
                    .setItems(labels, (dialog, which) -> {
                        if (days[which] > 0) {
                            sendPeriodSummary(days[which]);
                        } else {
                            askCustomDays();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
    }

    private void askCustomDays() {
        EditText input = new EditText(requireContext());
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setHint("Number of days (1 to 730)");
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding / 2, padding, padding / 2);
        new LAlertDialogBuilder(requireContext())
                .setTitle("Custom period")
                .setView(input)
                .setPositiveButton("Send", (dialog, which) -> {
                    int value;
                    try {
                        value = Integer.parseInt(input.getText().toString().trim());
                    } catch (NumberFormatException e) {
                        value = 0;
                    }
                    if (value < 1 || value > 730) {
                        AppLanguage.toast(requireContext(), "Enter 1 to 730 days",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    sendPeriodSummary(value);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void sendPeriodSummary(int days) {
        AppLanguage.toast(requireContext(), "Sending a summary of the last " + days + " days...",
                Toast.LENGTH_SHORT).show();
        DailySummaryEmailWorker.enqueuePeriod(requireContext(), days);
    }

    private String weeklyDayName() {
        int day = prefs.getInt(DailySummaryEmailService.KEY_WEEKLY_DAY,
                DailySummaryEmailService.DEFAULT_WEEKLY_DAY);
        for (int i = 0; i < WEEK_DAYS.length; i++) if (WEEK_DAYS[i] == day) return WEEK_DAY_NAMES[i];
        return WEEK_DAY_NAMES[6];
    }

    private String weeklyTimeText() {
        return String.format(Locale.getDefault(), "%02d:%02d",
                prefs.getInt(DailySummaryEmailService.KEY_WEEKLY_HOUR,
                        DailySummaryEmailService.DEFAULT_WEEKLY_HOUR),
                prefs.getInt(DailySummaryEmailService.KEY_WEEKLY_MINUTE, 0));
    }

    // ─── Delete Account ───────────────────────────────────────────────────────

    private void showExportDialog() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            AppLanguage.toast(requireContext(), "Please log in first", Toast.LENGTH_SHORT).show();
            return;
        }
        new LAlertDialogBuilder(requireContext())
                .setTitle("Export my data (opens in Excel)")
                .setItems(DataExport.LABELS, (dialog, which) ->
                        DataExport.build(which, user.getUid(), (csv, error) -> {
                            if (!isAdded()) return;
                            if (csv == null) {
                                AppLanguage.toast(requireContext(), error, Toast.LENGTH_LONG).show();
                                return;
                            }
                            pendingExportCsv = csv;
                            exportLauncher.launch(DataExport.FILE_NAMES[which]);
                        }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showDeleteAccountDialog() {
        new LAlertDialogBuilder(requireContext())
                .setTitle("Delete Account")
                .setMessage("This will permanently delete your account and ALL your data (portfolio, watchlist, trades).\n\nThis cannot be undone. Are you sure?")
                .setPositiveButton("Delete", (dialog, which) -> deleteAccount())
                .setNegativeButton("Cancel", null)
                .show();
    }


    private void deleteAccount() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        String uid = user.getUid();
        SecureCredentials.clear(requireContext());

        ProgressDialog pd = new ProgressDialog(requireContext());
        pd.setTitle("Deleting Account");
        pd.setMessage("Please wait...");
        pd.setCancelable(false);
        pd.show();

        // מחיקת נתונים ב-Realtime Database ואז מחיקת חשבון
        FirebaseDatabase.getInstance()
                .getReference("users")
                .child(uid)
                .removeValue()
                .addOnCompleteListener(task -> {
                    user.delete().addOnCompleteListener(authTask -> {
                        pd.dismiss();
                        if (authTask.isSuccessful()) {
                            AppLanguage.toast(requireContext(),
                                    "Account deleted successfully",
                                    Toast.LENGTH_SHORT).show();
                            Intent intent = new Intent(requireActivity(), AuthLogin.class);
                            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                        } else {
                            String msg = authTask.getException() != null
                                    ? authTask.getException().getMessage()
                                    : "Unknown error";
                            AppLanguage.toast(requireContext(),
                                    "Failed to delete account: " + msg,
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                });
    }

    // ─── Lifecycle ────────────────────────────────────────────────────────────

    @Override
    public void onStart() {
        super.onStart();
        prefs.registerOnSharedPreferenceChangeListener(prefListener);
        cardPrefs().registerOnSharedPreferenceChangeListener(prefListener);
        if (rows != null) rows.refresh();
    }

    @Override
    public void onStop() {
        super.onStop();
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener);
        cardPrefs().unregisterOnSharedPreferenceChangeListener(prefListener);
    }

    private SharedPreferences cardPrefs() {
        return requireContext().getSharedPreferences(StockMetrics.PREFS_NAME, 0);
    }
}
