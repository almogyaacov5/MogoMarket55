package com.mogomarket.app;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The building blocks of the Settings screen: cards that open and close, rows with a value and an
 * arrow, and switches. Everything that shows a saved value registers a refresher, so one call to
 * {@link #refresh()} after any change keeps the rows, the summaries and the greyed rows true.
 */
final class SettingsRows {

    private final Context context;
    private final List<Runnable> refreshers = new ArrayList<>();

    SettingsRows(Context context) {
        this.context = context;
    }

    void refresh() {
        for (Runnable refresher : refreshers) refresher.run();
    }

    // ---- cards ---------------------------------------------------------------------------------

    static final class Card {
        final LinearLayout body;
        final View header;
        final Runnable open;

        Card(LinearLayout body, View header, Runnable open) {
            this.body = body;
            this.header = header;
            this.open = open;
        }
    }

    Card card(LinearLayout page, String key, String title, Set<String> expanded, Runnable save,
              Supplier<String> summary) {
        MaterialCardView card = new MaterialCardView(context);
        card.setRadius(dp(20));
        card.setCardElevation(0);
        card.setCardBackgroundColor(context.getColor(R.color.pf_0b0f16));
        card.setStrokeColor(context.getColor(R.color.pf_3322d3ee));
        card.setStrokeWidth(Math.max(1, dp(1)));
        LinearLayout inner = column();
        card.addView(inner);

        LinearLayout words = column();
        TextView name = text(title, 17, R.color.pf_22d3ee, true);
        TextView line = text("", 13, R.color.pf_8d9aae, false);
        words.addView(name, full(0));
        words.addView(line, full(2));
        TextView arrow = text("", 18, R.color.pf_22d3ee, false);
        LinearLayout header = row(words, arrow);
        header.setPadding(dp(16), dp(10), dp(16), dp(10));
        clickable(header);
        inner.addView(header, full(0));

        LinearLayout body = column();
        body.setPadding(dp(16), 0, dp(16), dp(12));
        inner.addView(body, full(0));

        Runnable apply = () -> {
            boolean open = expanded.contains(key);
            arrow.setText(open ? "▴" : "▾");
            line.setVisibility(open ? View.GONE : View.VISIBLE);
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            header.setContentDescription(AppLanguage.tr(title) + ". " + line.getText() + ". "
                    + AppLanguage.tr(open ? "Expanded" : "Collapsed"));
        };
        Runnable flip = () -> {
            if (ScreenTransitions.enabled()) {
                android.transition.TransitionManager.beginDelayedTransition(
                        page, new android.transition.AutoTransition().setDuration(180));
            }
            if (!expanded.remove(key)) expanded.add(key);
            apply.run();
            save.run();
        };
        header.setOnClickListener(v -> flip.run());
        refreshers.add(() -> {
            line.setText(summary.get());
            apply.run();
        });
        page.addView(card, full(12));
        return new Card(body, header, () -> {
            if (!expanded.contains(key)) flip.run();
        });
    }

    // ---- rows ----------------------------------------------------------------------------------

    /** Title, current value and an arrow; opens a choice. */
    View value(LinearLayout host, String title, Supplier<String> value, Runnable onClick) {
        TextView name = text(title, 15, R.color.pf_ffffff, false);
        TextView current = text("", 14, R.color.pf_22d3ee, false);
        current.setGravity((AppLanguage.isHebrew() ? Gravity.LEFT : Gravity.RIGHT)
                | Gravity.CENTER_VERTICAL);
        current.setMaxWidth(context.getResources().getDisplayMetrics().widthPixels / 2);
        TextView arrow = text(AppLanguage.isHebrew() ? "‹" : "›", 20, R.color.pf_8d9aae, false);
        arrow.setPadding(dp(8), 0, dp(8), 0);
        LinearLayout row = row(name, current, arrow);
        finish(host, row);
        clickable(row);
        row.setOnClickListener(v -> onClick.run());
        refreshers.add(() -> current.setText(AppLanguage.tr(value.get())));
        return row;
    }

    /** A row that does something: no value. */
    TextView action(LinearLayout host, String title, int color, Runnable onClick) {
        TextView row = text(title, 15, color, false);
        row.setGravity(row.getGravity() | Gravity.CENTER_VERTICAL);
        finish(host, row);
        clickable(row);
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    /** Plain information: not tappable. */
    View info(LinearLayout host, String title, Supplier<String> value) {
        TextView name = text(title, 15, R.color.pf_8d9aae, false);
        TextView current = text("", 15, R.color.pf_ffffff, false);
        current.setMaxWidth(context.getResources().getDisplayMetrics().widthPixels * 3 / 5);
        LinearLayout row = row(name, current);
        finish(host, row);
        refreshers.add(() -> current.setText(AppLanguage.tr(value.get())));
        return row;
    }

    View toggle(LinearLayout host, String title, String description, BooleanSupplier get,
                Consumer<Boolean> set) {
        LinearLayout words = column();
        words.addView(text(title, 15, R.color.pf_ffffff, false), full(0));
        if (description != null) {
            words.addView(text(description, 12, R.color.pf_8d9aae, false), full(2));
        }
        SwitchMaterial control = new SwitchMaterial(context);
        control.setChecked(get.getAsBoolean());
        control.setContentDescription(AppLanguage.tr(title));
        control.setMinHeight(dp(48));
        LinearLayout row = row(words, control);
        finish(host, row);
        row.setOnClickListener(v -> control.toggle());
        control.setOnCheckedChangeListener((button, checked) -> {
            if (checked != get.getAsBoolean()) set.accept(checked);
        });
        refreshers.add(() -> control.setChecked(get.getAsBoolean()));
        return row;
    }

    TextView note(LinearLayout host, String message) {
        TextView note = text(message, 12, R.color.pf_8d9aae, false);
        note.setPadding(0, dp(4), 0, dp(6));
        host.addView(note, full(0));
        return note;
    }

    /** Greys the rows out while the setting they depend on is off. They stay in their place. */
    void dependsOn(BooleanSupplier parent, View... rows) {
        refreshers.add(() -> {
            boolean on = parent.getAsBoolean();
            for (View row : rows) {
                row.setAlpha(on ? 1f : 0.4f);
                enable(row, on);
            }
        });
    }

    private static void enable(View view, boolean on) {
        view.setEnabled(on);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) enable(group.getChildAt(i), on);
        }
    }

    // ---- pieces --------------------------------------------------------------------------------

    /** The first view takes the free width. In Hebrew the row is laid out from the right. */
    private LinearLayout row(View wide, View... others) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams stretch = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (AppLanguage.isHebrew()) {
            for (int i = others.length - 1; i >= 0; i--) row.addView(others[i], wrap());
            row.addView(wide, stretch);
        } else {
            row.addView(wide, stretch);
            for (View other : others) row.addView(other, wrap());
        }
        return row;
    }

    private void finish(LinearLayout host, View row) {
        row.setMinimumHeight(dp(56));
        row.setPadding(0, dp(6), 0, dp(6));
        host.addView(row, full(0));
    }

    private void clickable(View view) {
        android.util.TypedValue ripple = new android.util.TypedValue();
        context.getTheme().resolveAttribute(
                android.R.attr.selectableItemBackground, ripple, true);
        view.setBackgroundResource(ripple.resourceId);
        view.setClickable(true);
        view.setFocusable(true);
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(AppLanguage.tr(value));
        view.setTextSize(sp);
        view.setTextColor(context.getColor(color));
        if (AppLanguage.isHebrew()) {
            view.setTextDirection(View.TEXT_DIRECTION_RTL);
            view.setGravity(Gravity.RIGHT);
        }
        if (bold) view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        return view;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private LinearLayout.LayoutParams full(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(top);
        return p;
    }

    private static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(float value) {
        return Onboarding.dp(context, value);
    }
}
