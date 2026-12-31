package com.mogomarket.app;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What "Show me" does on a daily tip: it opens the right screen, lights up the control the tip is
 * about, plays the gesture on it with a moving finger, explains it, and lets the user try it for
 * real. Every tip has its own demonstration ({@link #DEMOS}, or its setting).
 */
final class FeatureDemo {

    enum Gesture { LOOK, TAP, DOUBLE_TAP, LONG_PRESS, DRAG_UP_DOWN, DRAG_ACROSS, PULL_DOWN }

    /** One thing on the screen. {@code text} null = the text of the tip itself. */
    static final class Step {
        final Object anchor; // a view id, a text on the screen, or FIRST_ROW + list id
        final boolean firstRow;
        final Gesture gesture;
        final String text;
        /** The control really does what it does when the user continues. */
        boolean works;

        Step(Object anchor, boolean firstRow, Gesture gesture, String text) {
            this.anchor = anchor;
            this.firstRow = firstRow;
            this.gesture = gesture;
            this.text = text;
        }

        Step works() {
            works = true;
            return this;
        }
    }

    private static Step on(int id, Gesture gesture) {
        return new Step(id, false, gesture, null);
    }

    private static Step on(int id, Gesture gesture, String text) {
        return new Step(id, false, gesture, text);
    }

    private static Step on(String words, Gesture gesture) {
        return new Step(words, false, gesture, null);
    }

    private static Step row(int list, Gesture gesture) {
        return new Step(list, true, gesture, null);
    }

    /** Beginning of the English tip -> its demonstration. */
    static final Map<String, Step[]> DEMOS = new LinkedHashMap<>();

    private static void demo(String tip, Step... steps) {
        DEMOS.put(tip, steps);
    }

    static {
        demo("The chart shows the ATR", on(R.id.chartHeader, Gesture.LOOK));
        demo("Draw your own support", on(R.id.btnDrawTools, Gesture.TAP).works());
        demo("You can measure a move", on(R.id.chartContainer, Gesture.DRAG_ACROSS),
                on(R.id.btnDrawTools, Gesture.TAP, "Start it from the pencil button: choose Measure arrow, then mark the two points.").works());
        demo("The chart has RSI", on(R.id.btnChartMenu, Gesture.TAP).works());
        demo("You can switch the chart between", on(R.id.btnChartMenu, Gesture.TAP,
                        "Candles or a line: the chart type is in this menu."),
                on(R.id.btnTimeframe, Gesture.TAP, "And here you choose how long each candle is.").works());
        demo("Ask the AI about the chart", on(R.id.btnChartAi, Gesture.TAP).works());
        demo("You can save the chart", on(R.id.btnChartMenu, Gesture.TAP).works());
        demo("Double tap the chart", on(R.id.chartContainer, Gesture.DOUBLE_TAP));
        demo("Double tap the volume", on(R.id.chartContainer, Gesture.DOUBLE_TAP));
        demo("Next to the pencil", on(R.id.btnTimeframe, Gesture.DRAG_UP_DOWN).works());
        demo("Every chart option is in", on(R.id.btnChartMenu, Gesture.TAP).works());

        demo("Each stock in the watchlist", row(R.id.watchlistRecyclerView, Gesture.LONG_PRESS),
                on(R.id.btnAlertList, Gesture.TAP, "All your active alerts are listed here.").works());
        demo("Sort the watchlist", on(R.id.sortChipGroup, Gesture.LOOK),
                on(R.id.chipSortGain, Gesture.TAP, "One tap sorts, and another tap on the same button cancels.").works());
        demo("The Sectors button", on(R.id.btnSectors, Gesture.TAP).works());
        demo("Pull down on the watchlist", on(R.id.watchlistRecyclerView, Gesture.PULL_DOWN));

        demo("Tap Total Return", on(R.id.heroProfitPill, Gesture.TAP).works());
        demo("Tap the Portfolio Value title", on(R.id.tvHeroTitle, Gesture.TAP).works());
        demo("Open Details in the portfolio", on(R.id.assetAllocationToggle, Gesture.TAP).works(),
                on(R.id.tvCash, Gesture.LONG_PRESS, "This is the cash. Hold your finger on it to change the amount."));
        demo("If one stock is more than 25%", on(R.id.assetAllocationToggle, Gesture.TAP).works(),
                on(R.id.assetAllocationChart, Gesture.LOOK, "The chart shows how much of the portfolio each stock takes. A warning appears above it when one is over 25%."));
        demo("Portfolio beta shows", on(R.id.assetAllocationToggle, Gesture.TAP).works(),
                on(R.id.tvPortfolioBeta, Gesture.LOOK, "Beta 1 moves like the market, 1.5 moves half as much again, and 0.5 moves half as much."));
        demo("The portfolio card shows the CNN", on(R.id.tvFearGreed, Gesture.LOOK));
        demo("You can share your portfolio live", on(R.id.btnSharePortfolio, Gesture.TAP).works());
        demo("Attach a screenshot to a trade", on(R.id.btnAddStockToPortfolio, Gesture.TAP).works());
        demo("Write your own entry rules", on(R.id.btnPortfolioRules, Gesture.TAP).works());
        demo("Tap the days counter", on(R.id.stockHoldingDays, Gesture.TAP).works());
        demo("Long press a position", row(R.id.tradesRecyclerView, Gesture.LONG_PRESS).works());
        demo("Adding a stock you already hold", on(R.id.btnAddStockToPortfolio, Gesture.TAP).works());
        demo("When you add a stock, the app fills", on(R.id.btnAddStockToPortfolio, Gesture.TAP).works());
        demo("Under Assets you can follow", on(R.id.btnFunds, Gesture.TAP).works());
        demo("Add the portfolio widget", on(R.id.portfolioHeroCard, Gesture.LOOK).works());

        demo("Tag each trade", on(R.id.btnJournal, Gesture.TAP).works());
        demo("Ask the AI to analyze", on(R.id.btnAnalyzeTrades, Gesture.TAP).works());

        demo("The simulator lets you practice", on(R.id.simTicker, Gesture.TAP));
        demo("In the simulator you can place Limit", on("Limit", Gesture.TAP).works());
        demo("Complete challenges", on("Challenges", Gesture.TAP).works());
        demo("What if I had invested", on("What-if", Gesture.TAP).works());
        demo("The position size calculator", on("\uD83E\uDDEE Position size calculator", Gesture.TAP).works());
    }

    static final String SETTING_TEXT = "This is the setting. Tap it to change it: the choice is saved at once.";
    static final String NOTHING_YET = "It appears here once you have a stock on this screen.";

    /** The demonstration of a tip, or null when it only shows a setting. */
    static Step[] of(DidYouKnow.Tip tip) {
        for (Map.Entry<String, Step[]> e : DEMOS.entrySet()) {
            if (tip.en.startsWith(e.getKey())) return e.getValue();
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------

    private static final long WAIT_MS = 3500;

    private final MainActivity activity;
    private final DidYouKnow.Tip tip;
    private final Step[] steps;
    private final Onboarding.Spotlight overlay;
    private final TextView body;
    private final MaterialButton next;
    private final TextView close;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int at;

    private FeatureDemo(MainActivity activity, DidYouKnow.Tip tip) {
        this.activity = activity;
        this.tip = tip;
        Step[] found = of(tip);
        steps = found != null ? found
                : new Step[]{new Step(null, false, Gesture.TAP, null)}; // its setting

        LinearLayout card = Onboarding.column(activity);
        int pad = Onboarding.dp(activity, 18);
        card.setPadding(pad, Onboarding.dp(activity, 14), pad, Onboarding.dp(activity, 8));
        card.setBackground(Onboarding.rounded(activity, R.color.pf_0b0f16, R.color.pf_22d3ee, 20));
        card.setClickable(true);
        body = Onboarding.text(activity, "", 15, R.color.pf_ffffff, false);
        body.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        card.addView(body, Onboarding.below(activity, 0));
        LinearLayout actions = new LinearLayout(activity);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        next = Onboarding.primaryButton(activity, "Next");
        close = Onboarding.text(activity, "Close", 15, R.color.pf_8d9aae, false);
        close.setGravity(Gravity.CENTER);
        close.setMinHeight(Onboarding.dp(activity, 48));
        close.setMinWidth(Onboarding.dp(activity, 72));
        Onboarding.makeButton(close);
        View gap = new View(activity);
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, 1, 1f);
        boolean hebrew = AppLanguage.isHebrew();
        actions.addView(hebrew ? next : close);
        actions.addView(gap, wide);
        actions.addView(hebrew ? close : next);
        card.addView(actions, Onboarding.below(activity, 6));

        overlay = new Onboarding.Spotlight(activity, card);
        next.setOnClickListener(v -> advance());
        close.setOnClickListener(v -> end());
    }

    static void show(MainActivity activity, DidYouKnow.Tip tip) {
        if (Onboarding.isShowing()) return;
        FeatureDemo demo = new FeatureDemo(activity, tip);
        Onboarding.attach(activity, demo.overlay, demo::end);
        if (of(tip) == null && tip.setting != null) SettingsLinks.openSettings(activity, tip.setting);
        else activity.openTab(tip.screen);
        demo.go(0);
    }

    private boolean alive() {
        return Onboarding.isCurrent(overlay) && !activity.isDestroyed();
    }

    private void end() {
        if (!alive()) return;
        handler.removeCallbacksAndMessages(null);
        Onboarding.remove();
    }

    private void go(int target) {
        if (!alive()) return;
        at = target;
        overlay.waiting();
        next.setEnabled(false);
        // A setting's card first opens and scrolls to its row.
        handler.postDelayed(() -> find(System.currentTimeMillis() + WAIT_MS),
                steps[at].anchor == null ? 1100 : 60);
    }

    private void find(long until) {
        if (!alive()) return;
        View view = anchor(steps[at]);
        if (visible(view)) {
            if (steps[at].anchor != null) {
                view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(),
                        Math.min(view.getHeight(), Onboarding.dp(activity, 240))), true);
            }
            handler.postDelayed(() -> point(true), 160);
        } else if (System.currentTimeMillis() > until) {
            point(false);
        } else {
            handler.postDelayed(() -> find(until), 90);
        }
    }

    /** With nothing to point at (an empty list), the explanation is still given. */
    private void point(boolean found) {
        if (!alive()) return;
        Step step = steps[at];
        String text = step.text == null ? tip.text(AppLanguage.isHebrew()) : AppLanguage.tr(step.text);
        if (step.anchor == null) text += "\n\n" + AppLanguage.tr(SETTING_TEXT);
        if (!found) text += "\n\n" + AppLanguage.tr(NOTHING_YET);
        body.setText(text);
        boolean last = at == steps.length - 1;
        next.setText(AppLanguage.tr(!last ? "Next" : step.works && found ? "Try it" : "Got it"));
        next.setEnabled(true);
        close.setVisibility(last && !(step.works && found) ? View.INVISIBLE : View.VISIBLE);
        overlay.pointAt(() -> anchor(step), found ? step.gesture : null);
    }

    private void advance() {
        if (!alive()) return;
        Step step = steps[at];
        View view = anchor(step);
        boolean last = at == steps.length - 1;
        if (last) {
            end();
            if (step.works && visible(view)) act(step, view);
            return;
        }
        // Opens what the next step points at, unless it is open already.
        if (step.works && visible(view) && !visible(anchor(steps[at + 1]))) act(step, view);
        go(at + 1);
    }

    private void act(Step step, View view) {
        if (Integer.valueOf(R.id.portfolioHeroCard).equals(step.anchor)) {
            AppWidgetManager widgets = activity.getSystemService(AppWidgetManager.class);
            if (widgets != null && widgets.isRequestPinAppWidgetSupported()) {
                widgets.requestPinAppWidget(new ComponentName(activity, PortfolioWidgetProvider.class),
                        null, null);
            } else {
                AppLanguage.toast(activity, "Hold a finger on the home screen and choose Widgets",
                        android.widget.Toast.LENGTH_LONG).show();
            }
        } else if (step.gesture == Gesture.LONG_PRESS) {
            view.performLongClick();
        } else {
            view.performClick();
        }
    }

    private static boolean visible(View view) {
        return view != null && view.isShown() && view.getWidth() > 0 && view.getHeight() > 0;
    }

    private View anchor(Step step) {
        if (step.anchor == null) return SettingsLinks.shownSetting();
        if (step.anchor instanceof String) {
            View page = activity.findViewById(R.id.simContent);
            return page == null ? null : byText(page, AppLanguage.tr((String) step.anchor),
                    (String) step.anchor);
        }
        View view = activity.findViewById((Integer) step.anchor);
        if (!step.firstRow) return view;
        return view instanceof RecyclerView ? ((RecyclerView) view).getChildAt(0) : null;
    }

    private static View byText(View root, String translated, String english) {
        if (root instanceof TextView && root.isShown()) {
            String text = ((TextView) root).getText().toString().trim();
            if (text.equals(translated.trim()) || text.equals(english.trim())) return root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = byText(group.getChildAt(i), translated, english);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** For the tests: the tips "Show me" would have nothing to demonstrate for. */
    static List<String> withoutDemo() {
        List<String> missing = new ArrayList<>();
        for (DidYouKnow.Tip tip : DidYouKnow.TIPS) {
            if (of(tip) == null && tip.setting == null) missing.add(tip.en);
        }
        return missing;
    }
}
