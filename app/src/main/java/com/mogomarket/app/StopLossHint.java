package com.mogomarket.app;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import java.util.Locale;

/** While a trade is typed in, shows how far below the entry price the stop loss is. */
final class StopLossHint {

    private StopLossHint() {}

    static void attach(EditText entryPrice, EditText stopLoss, TextView hint) {
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                update(entryPrice, stopLoss, hint);
            }
        };
        entryPrice.addTextChangedListener(watcher);
        stopLoss.addTextChangedListener(watcher);
        update(entryPrice, stopLoss, hint);
    }

    private static void update(EditText entryPrice, EditText stopLoss, TextView hint) {
        double percent = StockData.stopLossPercent(number(entryPrice), number(stopLoss));
        // A stop at or above the entry price is refused on save, so there is no drop to show.
        if (!(percent < 0)) {
            hint.setVisibility(View.GONE);
            return;
        }
        hint.setText(AppLanguage.tr("Drop from entry price") + ": "
                + String.format(Locale.US, "%.2f%%", -percent));
        hint.setVisibility(View.VISIBLE);
    }

    private static double number(EditText input) {
        try {
            return Double.parseDouble(input.getText().toString().trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
