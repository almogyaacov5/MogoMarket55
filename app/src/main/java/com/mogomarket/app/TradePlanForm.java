package com.mogomarket.app;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.List;

/**
 * The "Trade plan" part of every form that creates or edits a trade: six questions, a live
 * risk/reward line, and a free text for the entry strategy. Everything is optional.
 */
final class TradePlanForm {
    private static final int TEXT_LIMIT = 2000;

    final LinearLayout view;
    final EditText reason, plannedEntry, stop, target, targetReason, strategy;
    private final ChipGroup horizon;
    private final LinearLayout body;
    private final TextView title, count, ratio, percents, note;
    private final EditText buyPrice;
    private TextView entryQuestion;
    private final Context context;
    /** Runs when the user unfolds the plan. */
    Runnable onOpen;

    /** @param buyPrice the form's own price field, used while no planned entry was typed */
    TradePlanForm(Context context, StockData saved, EditText buyPrice, boolean open) {
        this.context = context;
        this.buyPrice = buyPrice;
        view = column();
        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(dp(48));
        title = text("", 16, R.color.text_primary, true);
        count = text("", 13, R.color.text_secondary, false);
        header.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        count.setPadding(dp(12), 0, 0, 0);
        header.addView(count);
        view.addView(header, full(6));

        body = column();
        view.addView(body, full(0));
        question("Why am I entering?");
        reason = field("The setup I identify", true);
        question("At what price am I entering?");
        entryQuestion = (TextView) body.getChildAt(body.getChildCount() - 1);
        plannedEntry = field("Planned entry point", false);
        question("Where do I understand I was wrong?");
        stop = field("Stop loss", false);
        question("What potential do I see?");
        target = field("Target price", false);
        targetReason = field("Why this target?", true);
        question("What is the risk/reward ratio?");
        ratio = text("—", 20, R.color.text_primary, true);
        ratio.setTextDirection(View.TEXT_DIRECTION_LTR);
        if (AppLanguage.isHebrew()) ratio.setGravity(Gravity.RIGHT);
        ratio.setContentDescription(AppLanguage.tr("Risk/Reward"));
        body.addView(ratio, full(4));
        percents = text("", 14, R.color.text_secondary, false);
        body.addView(percents, full(2));
        note = text("", 13, R.color.text_secondary, false);
        body.addView(note, full(2));
        question("What is my time horizon?");
        horizon = new ChipGroup(context);
        horizon.setSingleSelection(true);
        for (String value : TradePlan.HORIZONS) {
            Chip chip = new Chip(context);
            chip.setId(View.generateViewId());
            chip.setTag(value);
            chip.setCheckable(true);
            chip.setText(AppLanguage.tr(TradePlan.horizonLabel(value)));
            horizon.addView(chip);
        }
        body.addView(horizon, full(4));
        question("My entry strategy, in my own words");
        strategy = field("What has to happen before I enter, and how I enter", true);

        if (saved != null) {
            reason.setText(saved.setupReason);
            plannedEntry.setText(price(saved.plannedEntryPrice == null ? 0 : saved.plannedEntryPrice));
            stop.setText(price(saved.stopLossPrice));
            target.setText(price(saved.targetPrice));
            targetReason.setText(saved.targetReason);
            strategy.setText(saved.entryStrategy);
            for (int i = 0; i < horizon.getChildCount(); i++) {
                Chip chip = (Chip) horizon.getChildAt(i);
                if (chip.getTag().equals(saved.timeHorizon)) chip.setChecked(true);
            }
        }
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { update(); }
        };
        for (EditText f : new EditText[]{reason, plannedEntry, stop, target}) {
            f.addTextChangedListener(watcher);
        }
        if (buyPrice != null) buyPrice.addTextChangedListener(watcher);
        horizon.setOnCheckedStateChangeListener((group, ids) -> update());
        header.setOnClickListener(v -> {
            setOpen(!isOpen());
            if (isOpen() && onOpen != null) onOpen.run();
        });
        setOpen(open);
        update();
    }

    void setOpen(boolean open) {
        body.setVisibility(open ? View.VISIBLE : View.GONE);
        title.setText(AppLanguage.tr("Trade plan (optional)") + (open ? "  ▴" : "  ▾"));
    }

    /**
     * True while the form's own price field is on screen: the price is asked there, so the plan
     * does not ask for it again. A planned entry saved earlier is kept as it is.
     */
    private boolean asksPriceElsewhere() {
        return buyPrice != null && priceShown.getAsBoolean();
    }

    /** Lets a form say when its price field is hidden. */
    void setPriceShown(java.util.function.BooleanSupplier shown) {
        priceShown = shown;
        update();
    }

    private java.util.function.BooleanSupplier priceShown;

    void update() {
        if (priceShown == null) priceShown = () -> true;
        int entryRow = asksPriceElsewhere() ? View.GONE : View.VISIBLE;
        entryQuestion.setVisibility(entryRow);
        plannedEntry.setVisibility(entryRow);
        TradePlan.Numbers n = numbers();
        double ratioValue = n.ratio();
        ratio.setText(TradePlan.ratioText(ratioValue));
        StringBuilder parts = new StringBuilder();
        if (!Double.isNaN(n.riskPercent())) {
            parts.append(AppLanguage.tr("Risk")).append(" \u200E")
                    .append(TradePlan.percentText(n.riskPercent())).append('\u200E');
        }
        if (!Double.isNaN(n.rewardPercent())) {
            if (parts.length() > 0) parts.append(" · ");
            parts.append(AppLanguage.tr("Reward")).append(" \u200E")
                    .append(TradePlan.percentText(n.rewardPercent())).append('\u200E');
        }
        if (parts.length() > 0 && n.fromBuyPrice && !asksPriceElsewhere()) {
            parts.append(" · ").append(AppLanguage.tr("based on the buy price"));
        }
        percents.setText(parts);
        percents.setVisibility(parts.length() == 0 ? View.GONE : View.VISIBLE);

        List<String> warnings = n.warnings();
        StringBuilder message = new StringBuilder();
        for (String w : warnings) {
            if (message.length() > 0) message.append('\n');
            message.append(AppLanguage.tr(w));
        }
        if (warnings.isEmpty()) {
            if (Double.isNaN(ratioValue)) message.append(AppLanguage.tr(TradePlan.FILL_HINT));
            else if (ratioValue < 1) message.append(AppLanguage.tr(TradePlan.SMALL_REWARD));
        }
        note.setText(message);
        note.setTextColor(context.getColor(warnings.isEmpty()
                ? R.color.text_secondary : R.color.pf_ffb84d));
        note.setVisibility(message.length() == 0 ? View.GONE : View.VISIBLE);
        count.setText(AppLanguage.tr("Plan: " + TradePlan.filled(reason.getText().toString(),
                asksPriceElsewhere() ? n.entry : known(plannedEntry), n, horizonValue()) + "/6"));
    }

    private static double known(EditText field) {
        double value = TradePlan.price(field.getText());
        return Double.isNaN(value) ? 0 : value;
    }

    private TradePlan.Numbers numbers() {
        return new TradePlan.Numbers(known(plannedEntry), buyPrice == null ? 0 : known(buyPrice),
                known(stop), known(target));
    }

    private String horizonValue() {
        View chip = horizon.findViewById(horizon.getCheckedChipId());
        return chip == null ? null : (String) chip.getTag();
    }

    /** Shows what is wrong next to the field and returns false; an empty field is always fine. */
    boolean validate() {
        EditText bad = null;
        for (EditText f : new EditText[]{plannedEntry, stop, target}) {
            boolean wrong = Double.isNaN(TradePlan.price(f.getText()));
            f.setError(wrong ? AppLanguage.tr("Enter a price above 0, or leave it empty") : null);
            if (wrong && bad == null) bad = f;
        }
        String missing = null;
        if (bad == null) {
            for (TradePlan.Field field : TradePlan.REQUIRED) {
                if (missing == null && !isFilled(field)) missing = nameOf(field);
            }
        }
        if (bad == null && missing == null) return true;
        setOpen(true);
        if (bad != null) bad.requestFocus();
        else AppLanguage.toast(context, AppLanguage.tr("Please fill in:") + " "
                + AppLanguage.tr(missing), android.widget.Toast.LENGTH_LONG).show();
        return false;
    }

    /** The dialog stays open, with everything typed, while a plan price is not a number. */
    void saveButton(android.app.AlertDialog dialog,
                    android.content.DialogInterface.OnClickListener save) {
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!validate()) return;
            save.onClick(dialog, android.app.AlertDialog.BUTTON_POSITIVE);
            dialog.dismiss();
        });
    }

    /** Offers a price as the planned entry when the user opens an empty plan. */
    void suggestEntry(double price) {
        if (!asksPriceElsewhere() && price > 0 && plannedEntry.getText().length() == 0) {
            plannedEntry.setText(price(price));
        }
    }

    boolean isOpen() {
        return body.getVisibility() == View.VISIBLE;
    }

    private boolean isFilled(TradePlan.Field field) {
        switch (field) {
            case SETUP_REASON: return !TradePlan.blank(reason.getText().toString());
            case PLANNED_ENTRY: return numbers().entry > 0;
            case STOP_LOSS: return known(stop) > 0;
            case TARGET: return known(target) > 0;
            case RISK_REWARD: return !Double.isNaN(numbers().ratio());
            default: return horizonValue() != null;
        }
    }

    private static String nameOf(TradePlan.Field field) {
        switch (field) {
            case SETUP_REASON: return "The setup I identify";
            case PLANNED_ENTRY: return "Planned entry point";
            case STOP_LOSS: return "Stop loss";
            case TARGET: return "Target price";
            case RISK_REWARD: return "Risk/Reward";
            default: return "Time horizon";
        }
    }

    /** Copies the plan into {@code trade}. A cleared field becomes empty; nothing else changes. */
    void saveTo(StockData trade) {
        trade.setupReason = TradePlan.clean(reason.getText());
        double entry = known(plannedEntry);
        // A price the user did not touch keeps its exact stored value (the field shows 4 digits).
        trade.plannedEntryPrice = entry > 0
                ? (Double) keep(trade.plannedEntryPrice == null ? 0 : trade.plannedEntryPrice, entry)
                : null;
        trade.stopLossPrice = (float) keep(trade.stopLossPrice, known(stop));
        trade.targetPrice = (float) keep(trade.targetPrice, known(target));
        trade.targetReason = TradePlan.clean(targetReason.getText());
        trade.timeHorizon = horizonValue();
        trade.entryStrategy = TradePlan.clean(strategy.getText());
    }

    private static double keep(double before, double typed) {
        return Math.abs(before - typed) < 0.00005 ? before : typed;
    }

    static String price(double value) {
        if (!(value > 0)) return "";
        String s = String.format(java.util.Locale.US, "%.4f", value).replaceAll("0+$", "");
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }

    // ---- building blocks ----------------------------------------------------------------

    private int dp(float value) { return Ui.dp(context, value); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(context);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout.LayoutParams full(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topDp);
        return p;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(context);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(context.getColor(color));
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private void question(String s) {
        body.addView(text(AppLanguage.tr(s), 14, R.color.text_primary, true), full(14));
    }

    private EditText field(String hint, boolean words) {
        EditText f = new EditText(context);
        f.setHint(AppLanguage.tr(hint));
        f.setContentDescription(AppLanguage.tr(hint));
        f.setTextSize(16);
        f.setTextColor(context.getColor(R.color.text_primary));
        f.setHintTextColor(context.getColor(R.color.text_secondary));
        f.setMinimumHeight(dp(48));
        f.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable box = new GradientDrawable();
        box.setColor(context.getColor(R.color.bg_card));
        box.setCornerRadius(dp(10));
        box.setStroke(dp(1), context.getColor(R.color.colorBorder));
        f.setBackground(box);
        if (words) {
            f.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            f.setMaxLines(5);
            f.setGravity(Gravity.TOP | Gravity.START);
            f.setFilters(new InputFilter[]{new InputFilter.LengthFilter(TEXT_LIMIT)});
        } else {
            f.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            // Some keyboards only offer the comma of their language.
            f.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789.,"));
        }
        body.addView(f, full(6));
        return f;
    }

    // ---- the plan as text, for the details of a trade -----------------------------------

    /** All six answers ("—" when empty), or one line and an edit button when there is no plan. */
    static View details(Context context, StockData t, Runnable edit) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(context, 14), 0, 0);
        boolean any = TradePlan.hasAny(t);
        line(box, AppLanguage.tr("Trade plan") + (any ? "  ·  "
                + AppLanguage.tr("Plan: " + TradePlan.filled(t) + "/6") : ""), 16, true);
        if (!any) {
            line(box, AppLanguage.tr("No plan recorded for this trade yet"), 14, false);
        } else {
            TradePlan.Numbers n = TradePlan.numbers(t);
            answer(box, "Why am I entering?", t.setupReason);
            answer(box, "At what price am I entering?", money(n.entry));
            answer(box, "Where do I understand I was wrong?", money(t.stopLossPrice));
            answer(box, "What potential do I see?", t.targetPrice > 0 || t.targetReason == null
                    ? money(t.targetPrice) : null);
            if (t.targetReason != null) answer(box, "Why this target?", t.targetReason);
            StringBuilder rr = new StringBuilder();
            if (!Double.isNaN(n.ratio())) {
                rr.append('\u200E').append(TradePlan.ratioText(n.ratio())).append('\u200E')
                        .append("  ·  ").append(AppLanguage.tr("Risk")).append(" \u200E")
                        .append(TradePlan.percentText(n.riskPercent())).append("\u200E · ")
                        .append(AppLanguage.tr("Reward")).append(" \u200E")
                        .append(TradePlan.percentText(n.rewardPercent())).append('\u200E');
            }
            for (String w : n.warnings()) {
                if (rr.length() > 0) rr.append('\n');
                rr.append(AppLanguage.tr(w));
            }
            answer(box, "What is the risk/reward ratio?", rr.toString());
            String horizonLabel = TradePlan.horizonLabel(t.timeHorizon);
            answer(box, "What is my time horizon?",
                    horizonLabel == null ? null : AppLanguage.tr(horizonLabel));
            if (t.entryStrategy != null) {
                answer(box, "My entry strategy, in my own words", t.entryStrategy);
            }
        }
        if (edit != null) {
            TextView button = line(box, AppLanguage.tr(any ? "Edit plan" : "Add a plan"), 14, true);
            button.setTextColor(context.getColor(R.color.pf_22d3ee));
            button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            button.setMinHeight(Ui.dp(context, 48));
            button.setOnClickListener(v -> edit.run());
        }
        return box;
    }

    private static String money(double value) {
        return value > 0 ? "\u200E$" + String.format(java.util.Locale.US,
                value < 1 ? "%,.4f" : "%,.2f", value) + "\u200E" : null;
    }

    private static void answer(LinearLayout box, String question, String value) {
        line(box, AppLanguage.tr(question), 13, false);
        TextView v = line(box, TradePlan.blank(value) ? "—" : value, 15, true);
        ((LinearLayout.LayoutParams) v.getLayoutParams()).topMargin = Ui.dp(box.getContext(), 2);
        // Numbers read left to right, but stand under their question.
        if (AppLanguage.isHebrew()) v.setGravity(Gravity.RIGHT);
        v.setTextIsSelectable(true);
    }

    private static TextView line(LinearLayout box, String s, int sp, boolean strong) {
        Context context = box.getContext();
        TextView t = new TextView(context);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(context.getColor(strong ? R.color.text_primary : R.color.text_secondary));
        if (strong && sp > 15) t.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = Ui.dp(context, 8);
        box.addView(t, p);
        return t;
    }
}
