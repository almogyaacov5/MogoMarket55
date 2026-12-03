package com.mogomarket.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The user's own entry rules ("I only buy above the 200 day average", "risk at most 1%").
 * They are kept on the device and shown as a checklist before a trade is added.
 */
public final class TradingRules {

    private static final String PREFS_NAME = "app_prefs";
    private static final String KEY_RULES = "entry_rules";
    private static final int MAX_RULES = 30;

    /** Called with a short summary such as "Entry rules: 3 of 4 met", or "" when none are set. */
    public interface OnConfirmed {
        void onConfirmed(@NonNull String summary);
    }

    private TradingRules() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static List<String> load(Context context) {
        List<String> rules = new ArrayList<>();
        String json = prefs(context).getString(KEY_RULES, "");
        if (json == null || json.isEmpty()) return rules;
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                String rule = array.optString(i, "").trim();
                if (!rule.isEmpty()) rules.add(rule);
            }
        } catch (JSONException ignored) {
            // A damaged value counts as "no rules".
        }
        return rules;
    }

    private static void save(Context context, List<String> rules) {
        JSONArray array = new JSONArray();
        for (String rule : rules) array.put(rule);
        prefs(context).edit().putString(KEY_RULES, array.toString()).apply();
    }

    /** Lets the user add, rename and delete rules. */
    public static void showManager(Context context) {
        List<String> rules = load(context);
        String[] items = new String[rules.size() + 1];
        for (int i = 0; i < rules.size(); i++) items[i] = rules.get(i);
        items[rules.size()] = "+ Add a rule";
        new LAlertDialogBuilder(context)
                .setTitle("My entry rules")
                .setItems(items, (dialog, which) -> {
                    if (which == rules.size()) {
                        editRule(context, rules, -1);
                    } else {
                        editRule(context, rules, which);
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private static void editRule(Context context, List<String> rules, int index) {
        EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setHint("For example: price is above the 200 day average");
        if (index >= 0) input.setText(rules.get(index));
        int padding = Math.round(20 * context.getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding / 2, padding, padding / 2);

        AlertDialog.Builder builder = new LAlertDialogBuilder(context)
                .setTitle(index >= 0 ? "Edit rule" : "New rule")
                .setView(input)
                .setPositiveButton("Save", (dialog, which) -> {
                    String text = input.getText().toString().trim();
                    if (text.isEmpty()) {
                        showManager(context);
                        return;
                    }
                    if (index >= 0) {
                        rules.set(index, text);
                    } else if (rules.size() >= MAX_RULES) {
                        AppLanguage.toast(context, "Up to " + MAX_RULES + " rules",
                                Toast.LENGTH_SHORT).show();
                    } else {
                        rules.add(text);
                    }
                    save(context, rules);
                    showManager(context);
                })
                .setNegativeButton("Cancel", (dialog, which) -> showManager(context));
        if (index >= 0) {
            builder.setNeutralButton("Delete", (dialog, which) -> {
                rules.remove(index);
                save(context, rules);
                showManager(context);
            });
        }
        builder.show();
    }

    /**
     * Shows the rules as a checklist. With no rules it continues at once. If some rules are not
     * ticked, the user is asked once more before continuing.
     */
    public static void confirmEntry(Context context, OnConfirmed onConfirmed) {
        List<String> rules = load(context);
        if (rules.isEmpty()) {
            onConfirmed.onConfirmed("");
            return;
        }
        boolean[] checked = new boolean[rules.size()];
        new LAlertDialogBuilder(context)
                .setTitle("Do you meet your entry rules?")
                .setMultiChoiceItems(rules.toArray(new String[0]), checked,
                        (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Add trade", (dialog, which) -> {
                    int met = 0;
                    for (boolean value : checked) if (value) met++;
                    String summary = String.format(Locale.US, "Entry rules: %d of %d met",
                            met, rules.size());
                    if (met == rules.size()) {
                        onConfirmed.onConfirmed(summary);
                        return;
                    }
                    new LAlertDialogBuilder(context)
                            .setTitle("Not all rules are met")
                            .setMessage(String.format(Locale.US,
                                    "%d of %d rules are met. Add the trade anyway?",
                                    met, rules.size()))
                            .setPositiveButton("Add anyway",
                                    (d, w) -> onConfirmed.onConfirmed(summary))
                            .setNegativeButton("Go back", null)
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
