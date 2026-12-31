package com.mogomarket.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.TextView;

/** The small ⓘ of a screen: what it is for, the main action and one tip. */
final class ScreenInfo {
    static final String WATCHLIST =
            "The stocks you follow, with live prices. Tap one to open its chart.";
    static final String PORTFOLIO =
            "All your holdings in one place. Tap the total to change what it includes.";
    static final String JOURNAL =
            "Your trades and their statistics. This is how you learn what really works.";
    static final String SIMULATOR =
            "Practice with virtual money. Not real money, not investment advice.";
    static final String CHART =
            "A live chart with drawing tools, indicators and price alerts from the menu.";

    private ScreenInfo() {}

    /** A 48dp button that opens {@code text}. */
    static TextView button(Context context, String title, String text) {
        TextView view = new TextView(context);
        setup(view, title, text);
        return view;
    }

    static void setup(TextView view, String title, String text) {
        Context context = view.getContext();
        view.setText("\u24D8");
        view.setTextSize(18);
        view.setTypeface(Typeface.DEFAULT);
        view.setGravity(Gravity.CENTER);
        view.setMinWidth(Ui.dp(context, 48));
        view.setMinHeight(Ui.dp(context, 48));
        view.setTextColor(ColorStateList.valueOf(context.getColor(R.color.pf_8fdff0)));
        view.setContentDescription(AppLanguage.tr("About this screen"));
        view.setOnClickListener(v -> new LAlertDialogBuilder(context)
                .setTitle(title).setMessage(text).setPositiveButton("OK", null).show());
    }
}
