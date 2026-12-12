package com.mogomarket.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;

import java.util.function.IntConsumer;

/**
 * One look for every "pick one" window in the app: a rounded card with the title on top and, for
 * each choice, a tile with a symbol, a name, a short explanation and a gold frame on the one that
 * is picked. Sections can be stacked (for example the ATR unit under the list of indicators).
 * Everything is translated by the dialog builder when the app is in Hebrew.
 */
final class ChoiceSheet {

    private static final int DARK_CARD = 0xFF121720;
    private static final int DARK_TILE = 0xFF0B0F14;
    private static final int DARK_PICKED = 0xFF1E2A3A;
    private static final int DARK_TEXT = 0xFFF5F7FA;
    private static final int DARK_TEXT_SECOND = 0xFF96A3B5;
    private static final int LIGHT_CARD = 0xFFFFFFFF;
    private static final int LIGHT_TILE = 0xFFF0F4F8;
    private static final int LIGHT_PICKED = 0xFFE1EEFC;
    private static final int LIGHT_TEXT = 0xFF1A1D23;
    private static final int LIGHT_TEXT_SECOND = 0xFF6B7280;

    private final Context context;
    private final boolean dark;
    private final LinearLayout content;
    private AlertDialog dialog;

    private ChoiceSheet(Context context, boolean dark, String title, @Nullable String subtitle) {
        this.context = context;
        this.dark = dark;
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        content.setPadding(pad, pad, pad, pad);

        TextView titleView = text(title, 18f, textColor(), true);
        LinearLayout.LayoutParams titleParams = wrap();
        titleParams.bottomMargin = dp(subtitle == null ? 12 : 2);
        content.addView(titleView, titleParams);
        if (subtitle != null) {
            TextView sub = text(subtitle, 13f, secondColor(), false);
            LinearLayout.LayoutParams p = wrap();
            p.bottomMargin = dp(14);
            content.addView(sub, p);
        }
    }

    /** A sheet that follows the app's light or dark mode. */
    static ChoiceSheet create(Context context, String title, @Nullable String subtitle) {
        boolean night = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return new ChoiceSheet(context, night, title, subtitle);
    }

    /** A sheet in the chart's own light or dark look. */
    static ChoiceSheet create(Context context, boolean dark, String title,
                              @Nullable String subtitle) {
        return new ChoiceSheet(context, dark, title, subtitle);
    }

    /**
     * Vertical tiles, one per choice. selected is the picked tile (-1 for none, as in a list of
     * actions). The sheet closes after a pick when closeOnPick is set.
     */
    ChoiceSheet options(@Nullable String section, String[] labels, @Nullable String[] hints,
                        @Nullable String[] symbols, int selected, boolean closeOnPick,
                        IntConsumer onPick) {
        addSectionTitle(section);
        LinearLayout[] tiles = new LinearLayout[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            LinearLayout tile = new LinearLayout(context);
            tile.setOrientation(LinearLayout.HORIZONTAL);
            tile.setGravity(Gravity.CENTER_VERTICAL);
            tile.setPadding(dp(12), dp(10), dp(12), dp(10));
            tile.setClickable(true);
            tile.setFocusable(true);

            TextView symbol = text(symbols != null ? symbols[i] : "", 18f, accent(), true);
            symbol.setGravity(Gravity.CENTER);
            if (symbols != null) {
                tile.addView(symbol, new LinearLayout.LayoutParams(dp(34), dp(34)));
            }

            LinearLayout words = new LinearLayout(context);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(text(labels[i], 14f, textColor(), true));
            if (hints != null && hints[i] != null && !hints[i].isEmpty()) {
                words.addView(text(hints[i], 12f, secondColor(), false));
            }
            LinearLayout.LayoutParams wordsParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            wordsParams.leftMargin = symbols != null ? dp(10) : 0;
            tile.addView(words, wordsParams);

            TextView check = text(selected == i ? "✓" : "", 16f, gold(), true);
            check.setTag("check");
            LinearLayout.LayoutParams checkParams = wrapWidth();
            checkParams.leftMargin = dp(12);
            tile.addView(check, checkParams);

            paintTile(tile, selected == i);
            tiles[i] = tile;
            tile.setOnClickListener(v -> {
                if (selected >= 0) {
                    for (int k = 0; k < tiles.length; k++) {
                        paintTile(tiles[k], k == index);
                        ((TextView) tiles[k].findViewWithTag("check"))
                                .setText(k == index ? "✓" : "");
                    }
                }
                if (closeOnPick && dialog != null) dialog.dismiss();
                onPick.accept(index);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.bottomMargin = dp(7);
            content.addView(tile, p);
        }
        return this;
    }

    /** A row of pill buttons, for a short choice. The sheet stays open after a pick. */
    ChoiceSheet chips(@Nullable String section, String[] labels, int selected,
                      IntConsumer onPick) {
        addSectionTitle(section);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton[] buttons = new MaterialButton[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            MaterialButton button = new MaterialButton(context);
            button.setText(labels[i]);
            button.setTextSize(12f);
            button.setAllCaps(false);
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setMinHeight(0);
            button.setInsetTop(0);
            button.setInsetBottom(0);
            button.setPadding(dp(4), 0, dp(4), 0);
            button.setCornerRadius(dp(16));
            button.setStrokeWidth(dp(1));
            button.setStrokeColor(ColorStateList.valueOf(context.getColor(R.color.chart_gold)));
            buttons[i] = button;
            paintChip(button, i == selected);
            button.setOnClickListener(v -> {
                for (int k = 0; k < buttons.length; k++) paintChip(buttons[k], k == index);
                onPick.accept(index);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(38), 1f);
            if (i > 0) p.leftMargin = dp(6);
            row.addView(button, p);
        }
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = dp(10);
        content.addView(row, rowParams);
        return this;
    }

    /**
     * Tiles that can each be ticked. Choices from firstExclusive on are mutually exclusive
     * (one lower pane under the chart). onChange gets the new state after every tap.
     */
    ChoiceSheet checks(@Nullable String section, String[] labels, @Nullable String[] hints,
                       boolean[] checked, int firstExclusive, Runnable onChange) {
        addSectionTitle(section);
        LinearLayout[] tiles = new LinearLayout[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            LinearLayout tile = new LinearLayout(context);
            tile.setOrientation(LinearLayout.HORIZONTAL);
            tile.setGravity(Gravity.CENTER_VERTICAL);
            tile.setPadding(dp(12), dp(9), dp(12), dp(9));
            tile.setClickable(true);
            tile.setFocusable(true);

            LinearLayout words = new LinearLayout(context);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(text(labels[i], 14f, textColor(), true));
            if (hints != null && hints[i] != null && !hints[i].isEmpty()) {
                words.addView(text(hints[i], 12f, secondColor(), false));
            }
            tile.addView(words, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView box = text(checked[i] ? "✓" : "", 16f, gold(), true);
            box.setTag("check");
            LinearLayout.LayoutParams boxParams = wrapWidth();
            boxParams.leftMargin = dp(12);
            tile.addView(box, boxParams);

            paintTile(tile, checked[i]);
            tiles[i] = tile;
            tile.setOnClickListener(v -> {
                checked[index] = !checked[index];
                if (checked[index] && index >= firstExclusive) {
                    for (int k = firstExclusive; k < checked.length; k++) {
                        if (k != index) checked[k] = false;
                    }
                }
                for (int k = 0; k < tiles.length; k++) {
                    paintTile(tiles[k], checked[k]);
                    ((TextView) tiles[k].findViewWithTag("check"))
                            .setText(checked[k] ? "✓" : "");
                }
                onChange.run();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.bottomMargin = dp(6);
            content.addView(tile, p);
        }
        return this;
    }

    /** Shows the sheet with one button at the bottom (Close, or Apply with a listener). */
    AlertDialog show(String buttonLabel, @Nullable Runnable onButton) {
        ScrollView scroll = new ScrollView(context);
        scroll.addView(content);
        dialog = new LAlertDialogBuilder(context)
                .setView(scroll)
                .setNegativeButton(buttonLabel, (d, w) -> {
                    if (onButton != null) onButton.run();
                })
                .create();
        dialog.show();
        if (dialog.getWindow() != null) {
            GradientDrawable background = new GradientDrawable();
            background.setColor(dark ? DARK_CARD : LIGHT_CARD);
            background.setCornerRadius(dp(20));
            background.setStroke(dp(1), context.getColor(R.color.colorBorder));
            dialog.getWindow().setBackgroundDrawable(new InsetDrawable(background, dp(10)));
        }
        return dialog;
    }

    // ---- looks ----

    private void addSectionTitle(@Nullable String section) {
        if (section == null) return;
        TextView heading = text(section, 11f, secondColor(), true);
        heading.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams p = wrap();
        p.topMargin = dp(4);
        p.bottomMargin = dp(8);
        content.addView(heading, p);
    }

    private void paintTile(View tile, boolean picked) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(picked ? (dark ? DARK_PICKED : LIGHT_PICKED) : (dark ? DARK_TILE : LIGHT_TILE));
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(picked ? 2 : 1), picked ? gold() : context.getColor(R.color.colorBorder));
        tile.setBackground(bg);
    }

    private void paintChip(MaterialButton button, boolean picked) {
        button.setBackgroundTintList(ColorStateList.valueOf(context.getColor(
                picked ? R.color.chart_tf_selected : R.color.chart_tf_unselected)));
        button.setTextColor(context.getColor(picked ? R.color.primary : R.color.chart_tf_text));
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    private static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static LinearLayout.LayoutParams wrapWidth() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int textColor() {
        return dark ? DARK_TEXT : LIGHT_TEXT;
    }

    private int secondColor() {
        return dark ? DARK_TEXT_SECOND : LIGHT_TEXT_SECOND;
    }

    private int gold() {
        return context.getColor(R.color.chart_gold);
    }

    private int accent() {
        return 0xFF22D3EE;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
