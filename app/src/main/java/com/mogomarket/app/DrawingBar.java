package com.mogomarket.app;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The small bar that opens where a drawing was tapped: colour, thickness, line style, delete.
 * Tapping one of the first three shows its choices in a second row; no dialog covers the chart.
 */
final class DrawingBar extends LinearLayout {
    interface Actions {
        void color(int color);
        void width(float width);
        void style(int style);
        void delete();
        void close();
    }

    private static final String[] STYLE_SIGNS = {"\u2501\u2501", "\u2505\u2505", "\u2508\u2508"};

    private final LinearLayout choices;
    private final Actions actions;
    private final int[] colors;
    private final String[] colorNames, widthNames, styleNames;
    private final float[] widths;
    private final TextView colorDot;
    private int color, style;
    private float width;
    private int open = -1;

    DrawingBar(Context context, int[] colors, String[] colorNames, float[] widths,
               String[] widthNames, String[] styleNames, int color, float width, int style,
               Actions actions) {
        super(context);
        this.colors = colors;
        this.colorNames = colorNames;
        this.widths = widths;
        this.widthNames = widthNames;
        this.styleNames = styleNames;
        this.color = color;
        this.width = width;
        this.style = style;
        this.actions = actions;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setClickable(true); // a tap on the bar does not reach the chart under it
        GradientDrawable card = new GradientDrawable();
        card.setColor(context.getColor(R.color.bg_card));
        card.setCornerRadius(dp(22));
        card.setStroke(dp(1), context.getColor(R.color.colorBorder));
        setBackground(card);
        setElevation(dp(6));
        setPadding(dp(4), dp(2), dp(4), dp(2));

        LinearLayout row = row();
        colorDot = sign("\u25CF", 22, color, "Color", v -> toggle(0));
        row.addView(colorDot);
        row.addView(sign("\u2261", 24, text(), "Thickness", v -> toggle(1)));
        row.addView(sign("\u2505", 20, text(), "Line style", v -> toggle(2)));
        ImageView bin = new ImageView(context);
        bin.setImageResource(R.drawable.baseline_delete_24);
        bin.setColorFilter(context.getColor(R.color.loss));
        bin.setPadding(dp(10), dp(10), dp(10), dp(10));
        bin.setContentDescription(AppLanguage.tr("Delete"));
        bin.setOnClickListener(v -> actions.delete());
        row.addView(bin, new LayoutParams(dp(44), dp(44)));
        row.addView(sign("\u2715", 16, context.getColor(R.color.text_secondary), "Close",
                v -> actions.close()));
        addView(row);

        choices = row();
        choices.setVisibility(GONE);
        addView(choices);
    }

    private void toggle(int what) {
        open = open == what ? -1 : what;
        showChoices();
    }

    private void showChoices() {
        choices.removeAllViews();
        choices.setVisibility(open < 0 ? GONE : VISIBLE);
        if (open == 0) {
            for (int i = 0; i < colors.length; i++) {
                int value = colors[i];
                choices.addView(chosen(sign("\u25CF", 22, value, colorNames[i], v -> {
                    color = value;
                    colorDot.setTextColor(value);
                    actions.color(value);
                    showChoices();
                }), value == color));
            }
        } else if (open == 1) {
            for (int i = 0; i < widths.length; i++) {
                float value = widths[i];
                FrameLayout box = new FrameLayout(getContext());
                View line = new View(getContext());
                line.setBackgroundColor(text());
                box.addView(line, new FrameLayout.LayoutParams(dp(20),
                        Math.max(1, dp(value * 1.6f)), Gravity.CENTER));
                box.setContentDescription(AppLanguage.tr(widthNames[i]));
                box.setOnClickListener(v -> {
                    width = value;
                    actions.width(value);
                    showChoices();
                });
                box.setLayoutParams(new LayoutParams(dp(44), dp(40)));
                choices.addView(chosen(box, value == width));
            }
        } else if (open == 2) {
            for (int i = 0; i < styleNames.length && i < STYLE_SIGNS.length; i++) {
                int value = i;
                choices.addView(chosen(sign(STYLE_SIGNS[i], 16, text(), styleNames[i], v -> {
                    style = value;
                    actions.style(value);
                    showChoices();
                }), value == style));
            }
        }
    }

    private View chosen(View v, boolean selected) {
        if (selected) {
            GradientDrawable mark = new GradientDrawable();
            mark.setCornerRadius(dp(12));
            mark.setStroke(dp(1), getContext().getColor(R.color.primary));
            v.setBackground(mark);
        }
        return v;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        return row;
    }

    private TextView sign(String sign, int sp, int tint, String name, OnClickListener click) {
        TextView t = new TextView(getContext());
        t.setText(sign);
        t.setTextSize(sp);
        t.setTextColor(tint);
        t.setGravity(Gravity.CENTER);
        t.setContentDescription(AppLanguage.tr(name));
        t.setOnClickListener(click);
        t.setLayoutParams(new LayoutParams(dp(44), dp(44)));
        return t;
    }

    private int text() {
        return getContext().getColor(R.color.text_primary);
    }

    private int dp(float value) {
        return Ui.dp(getContext(), value);
    }
}
