package com.mogomarket.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Makes a button work like the timeframe wheel in TradingView: a tap opens the full list, and a
 * finger dragged up or down over the button spins through the values. While the finger is down a
 * small wheel floats above the button showing the neighbours; the pick is applied on release.
 */
final class TimeframeWheel {

    private static final int STEP_DP = 30;

    private final View button;
    private final String[] labels;
    private final IntSupplier current;
    private final IntConsumer onPick;
    private final Runnable onTap;
    private final boolean dark;
    private final int slop;
    private final float density;

    private PopupWindow popup;
    private TextView[] rows;
    private float downY;
    private int startIndex;
    private int shownIndex;
    private boolean dragging;

    TimeframeWheel(View button, String[] labels, boolean dark, IntSupplier current,
                   IntConsumer onPick, Runnable onTap) {
        this.button = button;
        this.labels = labels;
        this.dark = dark;
        this.current = current;
        this.onPick = onPick;
        this.onTap = onTap;
        Context context = button.getContext();
        this.density = context.getResources().getDisplayMetrics().density;
        this.slop = ViewConfiguration.get(context).getScaledTouchSlop();
        attach();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void attach() {
        button.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downY = event.getRawY();
                    startIndex = current.getAsInt();
                    shownIndex = startIndex;
                    dragging = false;
                    v.setPressed(true);
                    if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dy = downY - event.getRawY(); // finger up = larger timeframe
                    if (!dragging && Math.abs(dy) > slop) {
                        dragging = true;
                        showWheel();
                    }
                    if (dragging) {
                        int steps = Math.round(dy / (STEP_DP * density));
                        int index = Math.max(0, Math.min(labels.length - 1, startIndex + steps));
                        if (index != shownIndex) {
                            shownIndex = index;
                            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                            paintWheel();
                        }
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    v.setPressed(false);
                    if (dragging) {
                        hideWheel();
                        if (shownIndex != startIndex) onPick.accept(shownIndex);
                    } else {
                        v.performClick();
                        onTap.run();
                    }
                    dragging = false;
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    hideWheel();
                    if (v instanceof TextView) ((TextView) v).setText(labels[startIndex]);
                    dragging = false;
                    return true;
                default:
                    return true;
            }
        });
    }

    private void showWheel() {
        Context context = button.getContext();
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable background = new GradientDrawable();
        background.setColor(dark ? 0xF2121720 : 0xF2FFFFFF);
        background.setCornerRadius(dp(18));
        background.setStroke(dp(1), 0xFFC9A24A);
        column.setBackground(background);
        column.setPadding(dp(6), dp(6), dp(6), dp(6));

        // Larger timeframes sit on top, the way the finger moves to reach them.
        rows = new TextView[5];
        for (int i = 0; i < rows.length; i++) {
            TextView row = new TextView(context);
            row.setGravity(Gravity.CENTER);
            row.setMinWidth(dp(54));
            column.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(STEP_DP)));
            rows[i] = row;
        }
        paintWheel();
        column.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);

        popup = new PopupWindow(column, ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        popup.setClippingEnabled(false);
        popup.setTouchable(false);
        popup.setElevation(dp(8));
        // The wheel is centred on the button so the current value stays under the finger.
        int x = button.getWidth() / 2 - column.getMeasuredWidth() / 2;
        int y = -button.getHeight() / 2 - column.getMeasuredHeight() / 2;
        popup.showAsDropDown(button, x, y);
    }

    private void paintWheel() {
        if (rows == null) return;
        int middle = rows.length / 2;
        for (int i = 0; i < rows.length; i++) {
            int index = shownIndex + (middle - i);
            TextView row = rows[i];
            if (index < 0 || index >= labels.length) {
                row.setText("");
                continue;
            }
            boolean center = i == middle;
            row.setText(labels[index]);
            row.setTextSize(center ? 16f : 13f);
            row.setTypeface(null, center ? android.graphics.Typeface.BOLD
                    : android.graphics.Typeface.NORMAL);
            int main = dark ? 0xFFF5F7FA : 0xFF1A1D23;
            int faint = dark ? 0xFF8A94A6 : 0xFF6B7280;
            row.setTextColor(center ? 0xFF22D3EE : (Math.abs(i - middle) == 1 ? main : faint));
            row.setAlpha(center ? 1f : (Math.abs(i - middle) == 1 ? 0.85f : 0.5f));
        }
        if (button instanceof TextView) ((TextView) button).setText(labels[shownIndex]);
    }

    private void hideWheel() {
        if (popup != null) {
            popup.dismiss();
            popup = null;
        }
        rows = null;
    }

    private int dp(int value) {
        return Math.round(value * density);
    }
}
