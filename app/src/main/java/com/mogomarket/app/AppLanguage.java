package com.mogomarket.app;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Spanned;
import android.view.Gravity;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * App language switch (English or Hebrew).
 *
 * The screens are written in English. When Hebrew is chosen, every text that reaches the screen
 * (labels, hints, buttons, dialogs, toasts) is looked up in the dictionary {@code assets/he.tsv}
 * (English, tab, Hebrew): whole text first, then as a pattern, then line by line and phrase by
 * phrase. An entry whose English side holds format specifiers (%s, %d, %.2f) is a pattern: it
 * matches the finished text and carries the values into the Hebrew ({@code %2$s} reorders them).
 * A text with no entry stays in English, so a missing translation never breaks a screen. To
 * translate more, add a line to the dictionary.
 */
final class AppLanguage {

    static final String PREFS = "app_prefs";
    static final String KEY = "app_language";

    private static volatile boolean hebrew;
    private static final Map<String, String> EXACT = new HashMap<>();
    private static final List<String> PHRASES = new ArrayList<>();
    private static final List<Template> TEMPLATES = new ArrayList<>();
    private static final Map<String, String> CACHE = new HashMap<>();
    private static final Pattern SPECIFIER =
            Pattern.compile("%%|%(?:(\\d+)\\$)?[-+,#0]*\\d*(?:\\.\\d+)?([sdf])");
    private static final String NUMBER = "([+\\-]?(?:\\d[\\d,]*(?:\\.\\d+)?|\\.\\d+))";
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
        try (InputStream in = context.getAssets().open("he.tsv")) {
            read(in);
        } catch (Exception ignored) {
            // No dictionary: the app simply stays in English.
        }
    }

    private static void read(InputStream in) throws java.io.IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            String en = unescape(line.substring(0, tab));
            String he = unescape(line.substring(tab + 1));
            if (en.isEmpty() || he.isEmpty()) continue;
            Template template = Template.of(en, he);
            if (template != null) TEMPLATES.add(template);
            else EXACT.put(en, he);
        }
        PHRASES.addAll(EXACT.keySet());
        Collections.sort(PHRASES, (a, b) -> b.length() - a.length());
        Collections.sort(TEMPLATES, (a, b) -> b.literalLength - a.literalLength);
    }

    private static String unescape(String field) {
        return field.replace("\\n", "\n").replace("\\\"", "\"").trim();
    }

    /** Loads a dictionary and turns Hebrew on without a device. For unit tests. */
    static synchronized void loadForTest(InputStream in) throws java.io.IOException {
        EXACT.clear();
        PHRASES.clear();
        TEMPLATES.clear();
        CACHE.clear();
        read(in);
        hebrew = true;
    }

    /** A dictionary entry with values in it, matched against the finished text. */
    private static final class Template {
        private final Pattern pattern;
        private final String value;
        private final List<Boolean> isText = new ArrayList<>();
        private int literalLength;

        private Template(String key, String value) {
            this.value = value;
            StringBuilder regex = new StringBuilder();
            Matcher m = SPECIFIER.matcher(key);
            int last = 0;
            while (m.find()) {
                literal(regex, key.substring(last, m.start()));
                if (m.group(2) == null) {
                    literal(regex, "%");
                } else {
                    boolean text = "s".equals(m.group(2));
                    isText.add(text);
                    regex.append(text ? "(.*?)" : NUMBER);
                }
                last = m.end();
            }
            literal(regex, key.substring(last));
            pattern = Pattern.compile(regex.toString(), Pattern.DOTALL);
        }

        private void literal(StringBuilder regex, String text) {
            if (text.isEmpty()) return;
            regex.append(Pattern.quote(text));
            literalLength += text.length();
        }

        /** Null when the entry has no values, or too little fixed text to match safely. */
        static Template of(String key, String value) {
            Matcher m = SPECIFIER.matcher(key);
            boolean hasValue = false;
            while (m.find()) hasValue |= m.group(2) != null;
            if (!hasValue) return null;
            Template template = new Template(key, value);
            return template.literalLength >= 3 ? template : null;
        }

        String apply(String text) {
            Matcher m = pattern.matcher(text);
            if (!m.matches()) return null;
            StringBuilder out = new StringBuilder();
            Matcher v = SPECIFIER.matcher(value);
            int last = 0;
            int next = 0;
            while (v.find()) {
                out.append(value, last, v.start());
                if (v.group(2) == null) {
                    out.append('%');
                } else {
                    int index = v.group(1) == null ? next++ : Integer.parseInt(v.group(1)) - 1;
                    if (index >= 0 && index < m.groupCount()) {
                        String captured = m.group(index + 1);
                        out.append(isText.get(index) ? tr(captured) : captured);
                    }
                }
                last = v.end();
            }
            return out.append(value.substring(last)).toString();
        }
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
        String trimmed = text.trim();
        String exact = EXACT.get(trimmed);
        if (exact == null) {
            for (Template template : TEMPLATES) {
                exact = template.apply(trimmed);
                if (exact != null) break;
            }
        }
        if (exact != null) return keepEdges(text, exact);
        boolean lines = text.indexOf('\n') >= 0;
        String out = text;
        for (String key : PHRASES) {
            if (key.length() > out.length() || (lines && key.indexOf('\n') < 0)) continue;
            out = replacePhrase(out, key, EXACT.get(key));
        }
        if (!lines) return out;
        String[] parts = out.split("\n", -1);
        for (int i = 0; i < parts.length; i++) parts[i] = tr(parts[i]);
        return String.join("\n", parts);
    }

    /** Puts back the spaces and line breaks that surrounded the English text. */
    private static String keepEdges(String original, String translated) {
        int start = 0;
        while (start < original.length() && original.charAt(start) <= ' ') start++;
        int end = original.length();
        while (end > start && original.charAt(end - 1) <= ' ') end--;
        return original.substring(0, start) + translated + original.substring(end);
    }

    private static String replacePhrase(String text, String key, String value) {
        int from = text.indexOf(key);
        if (from < 0) return text;
        StringBuilder sb = new StringBuilder();
        int last = 0;
        boolean startWord = isLetter(key.charAt(0));
        boolean endWord = isLetter(key.charAt(key.length() - 1));
        boolean oneWord = isOneWord(key);
        while (from >= 0) {
            int end = from + key.length();
            boolean okBefore = !startWord || from == 0 || !isLetter(text.charAt(from - 1));
            boolean okAfter = !endWord || end >= text.length() || !isLetter(text.charAt(end));
            // A lone word inside an English sentence would leave it half translated.
            if (okBefore && okAfter && !(oneWord && insideSentence(text, from, end))) {
                sb.append(text, last, from).append(value);
                last = end;
            }
            from = text.indexOf(key, end);
        }
        if (last == 0) return text;
        return sb.append(text, last, text.length()).toString();
    }

    private static boolean isOneWord(String key) {
        for (int i = 0; i < key.length(); i++) {
            if (!isLatin(key.charAt(i))) return false;
        }
        return true;
    }

    private static boolean insideSentence(String text, int from, int end) {
        if (from >= 2 && text.charAt(from - 1) == ' ') {
            for (int i = from - 2; i >= 0 && isLatin(text.charAt(i)); i--) {
                if (Character.isLowerCase(text.charAt(i))) return true;
            }
        }
        if (end + 1 < text.length() && text.charAt(end) == ' ') {
            for (int i = end + 1; i < text.length() && isLatin(text.charAt(i)); i++) {
                if (Character.isLowerCase(text.charAt(i))) return true;
            }
        }
        return false;
    }

    private static boolean isLatin(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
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
            // A field inside a TextInputLayout reports the frame's hint; the frame is translated
            // below. Setting it here too would draw it twice and lay the page out again forever.
            if (hint != null && !(tv instanceof
                    com.google.android.material.textfield.TextInputEditText)) {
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
        if (view instanceof com.google.android.material.textfield.TextInputLayout) {
            com.google.android.material.textfield.TextInputLayout frame =
                    (com.google.android.material.textfield.TextInputLayout) view;
            CharSequence hint = frame.getHint();
            if (hint != null) {
                String t = tr(hint.toString());
                if (!t.contentEquals(hint)) frame.setHint(t);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) translateTree(group.getChildAt(i));
        }
    }

    /**
     * Some layouts are written right to left. In English they are turned back to left to right;
     * in Hebrew they stay as they are.
     */
    static void applyDirection(View view) {
        if (hebrew || view == null) return;
        view.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        if (view instanceof TextView
                && view.getTextDirection() == View.TEXT_DIRECTION_RTL) {
            TextView tv = (TextView) view;
            tv.setTextDirection(View.TEXT_DIRECTION_LTR);
            int horizontal = tv.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK;
            if (horizontal == Gravity.RIGHT) {
                tv.setGravity((tv.getGravity() & Gravity.VERTICAL_GRAVITY_MASK) | Gravity.LEFT);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) applyDirection(group.getChildAt(i));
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
            // Rows that scroll into a list are laid out by the list alone, without the event above.
            Runnable afterScroll = () -> translateTree(root);
            observer.addOnScrollChangedListener(() -> {
                root.removeCallbacks(afterScroll);
                root.postDelayed(afterScroll, 40);
            });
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
