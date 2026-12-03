package com.mogomarket.app;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Spanned;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * App language switch (English or Hebrew).
 *
 * The screens are written in English. When Hebrew is chosen, every text that reaches the screen
 * (labels, hints, buttons, dialogs, toasts) is looked up in the dictionary {@code assets/he.tsv}
 * (English, tab, Hebrew), whole text first, then phrase by phrase. A text with no entry stays in
 * English, so a missing translation never breaks a screen. To translate more, add a line to the
 * dictionary.
 */
final class AppLanguage {

    static final String PREFS = "app_prefs";
    static final String KEY = "app_language";

    private static volatile boolean hebrew;
    private static final Map<String, String> EXACT = new HashMap<>();
    private static final List<String> PHRASES = new ArrayList<>();
    private static final Map<String, String> CACHE = new HashMap<>();
    private static final WeakHashMap<View, Boolean> ATTACHED = new WeakHashMap<>();

    private AppLanguage() {}

    static boolean isHebrew() {
        return hebrew;
    }

    /** Name of the language the AI assistant should answer in. */
    static String promptLanguage() {
        return hebrew ? "Hebrew" : "English";
    }

    static void init(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        apply(context, "he".equals(prefs.getString(KEY, "en")));
    }

    static void set(Context context, boolean useHebrew) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, useHebrew ? "he" : "en").apply();
        apply(context, useHebrew);
    }

    private static synchronized void apply(Context context, boolean useHebrew) {
        hebrew = useHebrew;
        CACHE.clear();
        if (useHebrew && EXACT.isEmpty()) load(context.getApplicationContext());
    }

    private static void load(Context context) {
        try (InputStream in = context.getAssets().open("he.tsv");
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab <= 0) continue;
                String en = line.substring(0, tab).replace("\\n", "\n").trim();
                String he = line.substring(tab + 1).replace("\\n", "\n").trim();
                if (en.isEmpty() || he.isEmpty()) continue;
                EXACT.put(en, he);
            }
        } catch (Exception ignored) {
            // No dictionary: the app simply stays in English.
        }
        PHRASES.addAll(EXACT.keySet());
        Collections.sort(PHRASES, (a, b) -> b.length() - a.length());
    }

    /** Hebrew text for an English one, or the same text when Hebrew is off or unknown. */
    static synchronized String tr(String text) {
        if (!hebrew || text == null || text.length() < 2) return text;
        String cached = CACHE.get(text);
        if (cached != null) return cached;
        String result = translate(text);
        if (CACHE.size() > 4000) CACHE.clear();
        CACHE.put(text, result);
        return result;
    }

    private static String translate(String text) {
        boolean hasLatin = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                hasLatin = true;
                break;
            }
        }
        if (!hasLatin) return text;
        String exact = EXACT.get(text.trim());
        if (exact != null) return exact;
        String out = text;
        for (String key : PHRASES) {
            if (key.length() > out.length()) continue;
            out = replacePhrase(out, key, EXACT.get(key));
        }
        return out;
    }

    private static String replacePhrase(String text, String key, String value) {
        int from = text.indexOf(key);
        if (from < 0) return text;
        StringBuilder sb = new StringBuilder();
        int last = 0;
        boolean startWord = isLetter(key.charAt(0));
        boolean endWord = isLetter(key.charAt(key.length() - 1));
        while (from >= 0) {
            int end = from + key.length();
            boolean okBefore = !startWord || from == 0 || !isLetter(text.charAt(from - 1));
            boolean okAfter = !endWord || end >= text.length() || !isLetter(text.charAt(end));
            if (okBefore && okAfter) {
                sb.append(text, last, from).append(value);
                last = end;
            }
            from = text.indexOf(key, end);
        }
        if (last == 0) return text;
        return sb.append(text, last, text.length()).toString();
    }

    private static boolean isLetter(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
    }

    /** Translates the texts of a view and everything under it. */
    static void translateTree(View view) {
        if (!hebrew || view == null) return;
        CharSequence description = view.getContentDescription();
        if (description != null) {
            String t = tr(description.toString());
            if (!t.contentEquals(description)) view.setContentDescription(t);
        }
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            CharSequence hint = tv.getHint();
            if (hint != null) {
                String t = tr(hint.toString());
                if (!t.contentEquals(hint)) tv.setHint(t);
            }
            CharSequence text = tv.getText();
            if (!(view instanceof EditText) && text != null && !(text instanceof Spanned)
                    && text.length() > 1) {
                String t = tr(text.toString());
                if (!t.contentEquals(text)) tv.setText(t);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) translateTree(group.getChildAt(i));
        }
    }

    /** Keeps a window translated: translates now and after every layout pass. */
    static void attach(View root) {
        if (!hebrew || root == null) return;
        translateTree(root);
        synchronized (ATTACHED) {
            if (ATTACHED.containsKey(root)) return;
            ATTACHED.put(root, Boolean.TRUE);
        }
        ViewTreeObserver observer = root.getViewTreeObserver();
        if (observer.isAlive()) {
            observer.addOnGlobalLayoutListener(() -> translateTree(root));
        }
    }

    static Toast toast(Context context, CharSequence text, int duration) {
        return Toast.makeText(context, text == null ? null : tr(text.toString()), duration);
    }

    static Toast toast(Context context, int resId, int duration) {
        return Toast.makeText(context, tr(context.getString(resId)), duration);
    }

    /** Installed once from the Application: attaches the translator to every activity window. */
    static void install(Application app) {
        init(app);
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(Activity a) {
                attach(a.getWindow().getDecorView());
            }
            @Override public void onActivityResumed(Activity a) {
                attach(a.getWindow().getDecorView());
            }
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }
}
