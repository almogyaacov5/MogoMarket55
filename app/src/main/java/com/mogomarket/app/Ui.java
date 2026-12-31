package com.mogomarket.app;

import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

/** The one place that turns dp into pixels and decides how wide things may get. */
final class Ui {
    /** Dialogs, sheets and the bottom bar never get wider than this. */
    static final int MAX_DIALOG_DP = 560;
    /** Text and form screens stay readable on a tablet. */
    static final int MAX_CONTENT_DP = 840;
    /** Below this height a page scrolls as a whole, instead of keeping its top part fixed. */
    static final int SHORT_SCREEN_DP = 700;

    private Ui() {}

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /** Android scales large text less than small text, so never multiply by the font scale. */
    private static float sp(DisplayMetrics metrics, float size) {
        return android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP, size, metrics);
    }

    /** Dialog width in dp for a window: 92% of it, at most {@link #MAX_DIALOG_DP}. */
    static int dialogWidthDp(int windowWidthDp) {
        return Math.min(Math.round(windowWidthDp * 0.92f), MAX_DIALOG_DP);
    }

    /** Side margin in dp that keeps {@code maxDp} of content centered in the window. */
    static int sideMarginDp(int windowWidthDp, int maxDp, int normalDp) {
        return Math.max(normalDp, (windowWidthDp - maxDp) / 2);
    }

    static boolean isShort(Context context) {
        return context.getResources().getConfiguration().screenHeightDp < SHORT_SCREEN_DP;
    }

    /** Fits a shown dialog to the window: see {@link #dialogWidthDp}; height at most 92%. */
    static void fitDialog(Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) return;
        Context context = dialog.getContext();
        Configuration config = context.getResources().getConfiguration();
        int width = dp(context, dialogWidthDp(config.screenWidthDp));
        window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        View decor = window.getDecorView();
        decor.post(() -> {
            DisplayMetrics metrics = context.getResources().getDisplayMetrics();
            int max = Math.round(metrics.heightPixels * 0.92f);
            if (decor.getHeight() > max) window.setLayout(width, max);
        });
    }

    /**
     * Shrinks a number that is too long for its place instead of cutting it. {@code room} gives the
     * width in pixels the text may take.
     */
    static void fitText(android.widget.TextView view, float maxSp, float minSp,
                        java.util.function.IntSupplier room) {
        boolean known = view.getTag(R.id.fitMaxSp) != null;
        view.setTag(R.id.fitMaxSp, maxSp);
        Runnable fit = () -> {
            int available = room.getAsInt();
            if (available <= 0) return;
            DisplayMetrics metrics = view.getResources().getDisplayMetrics();
            android.text.TextPaint paint = new android.text.TextPaint(view.getPaint());
            float size = (float) view.getTag(R.id.fitMaxSp);
            while (size > minSp) {
                paint.setTextSize(sp(metrics, size));
                if (paint.measureText(view.getText().toString()) <= available) break;
                size -= 1f;
            }
            if (Math.abs(view.getTextSize() - sp(metrics, size)) > 0.5f) view.setTextSize(size);
        };
        if (known) {
            fit.run();
            return;
        }
        view.setEllipsize(null);
        view.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) { fit.run(); }
        });
        view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) view.post(fit);
        });
        view.post(fit);
    }

    /**
     * How many cards fit side by side: {@code cardDp} is the narrowest a card may be at the normal
     * font size. A larger system font needs wider cards.
     */
    static int columns(int widthDp, float fontScale, int cardDp, int most) {
        int fit = (int) (widthDp / (cardDp * Math.max(1f, fontScale)));
        return Math.max(1, Math.min(most, fit));
    }

    static int columns(Context context, int cardDp, int most) {
        Configuration c = context.getResources().getConfiguration();
        return columns(c.screenWidthDp, c.fontScale, cardDp, most);
    }

    /** Puts the children of a row under each other when they do not fit side by side. */
    static void stackIfTight(android.widget.LinearLayout row) {
        Runnable check = () -> {
            int room = row.getWidth() - row.getPaddingLeft() - row.getPaddingRight();
            if (room <= 0) return;
            int needed = 0;
            for (int i = 0; i < row.getChildCount(); i++) {
                View child = row.getChildAt(i);
                if (child.getVisibility() == View.GONE) continue;
                child.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
                needed += child.getMeasuredWidth();
            }
            int wanted = needed > room ? android.widget.LinearLayout.VERTICAL
                    : android.widget.LinearLayout.HORIZONTAL;
            if (row.getOrientation() != wanted) {
                row.setOrientation(wanted);
                for (int i = 0; i < row.getChildCount(); i++) {
                    android.widget.LinearLayout.LayoutParams p =
                            (android.widget.LinearLayout.LayoutParams)
                                    row.getChildAt(i).getLayoutParams();
                    if (wanted == android.widget.LinearLayout.VERTICAL) {
                        row.getChildAt(i).setTag(R.id.stackedParams, new float[]{p.width, p.weight});
                        p.width = ViewGroup.LayoutParams.MATCH_PARENT;
                        p.weight = 0;
                    } else {
                        float[] before = (float[]) row.getChildAt(i).getTag(R.id.stackedParams);
                        if (before != null) {
                            p.width = (int) before[0];
                            p.weight = before[1];
                        }
                    }
                }
            }
            row.requestLayout();
        };
        row.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) row.post(check);
        });
    }

    /** Lets a form page scroll, so nothing is out of reach on a low window or above the keyboard. */
    static void makeScrollable(android.app.Activity activity) {
        ViewGroup content = activity.findViewById(android.R.id.content);
        View page = content.getChildAt(0);
        content.removeView(page);
        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(page, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(scroll);
        capContent(page, MAX_DIALOG_DP, 0);
    }

    /** Keeps the content of a full-width page at most {@link #MAX_CONTENT_DP} wide, centered. */
    static void capContent(View page, int normalPaddingDp) {
        capContent(page, MAX_CONTENT_DP, normalPaddingDp);
    }

    private static void capContent(View page, int maxDp, int normalPaddingDp) {
        Runnable apply = () -> {
            Context context = page.getContext();
            int side = dp(context, sideMarginDp(
                    context.getResources().getConfiguration().screenWidthDp,
                    maxDp, normalPaddingDp));
            if (page.getPaddingLeft() != side || page.getPaddingRight() != side) {
                page.setPadding(side, page.getPaddingTop(), side, page.getPaddingBottom());
            }
        };
        apply.run();
        // The activity is not recreated on rotation, so the page follows its own size changes.
        page.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) page.post(apply);
        });
    }
}
