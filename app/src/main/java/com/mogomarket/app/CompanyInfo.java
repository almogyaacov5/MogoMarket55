package com.mogomarket.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * "What does this company do?" The name, sector and industry come from Yahoo Finance and the
 * description from Wikipedia, in the language of the app when there is such an article.
 */
final class CompanyInfo {
    static final class Info {
        String name = "";
        String line = "";
        String text = "";
        String url = "";
        boolean otherLanguage;
    }

    private static final Map<String, Info> CACHE = new ConcurrentHashMap<>();
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .callTimeout(12, TimeUnit.SECONDS).build();

    private CompanyInfo() { }

    static void show(Activity activity, String symbol) {
        if (activity == null || symbol == null || symbol.trim().isEmpty()) return;
        TextView body = new TextView(activity);
        body.setTextSize(15);
        body.setLineSpacing(0, 1.2f);
        body.setTextColor(activity.getColor(R.color.text_primary));
        body.setText(AppLanguage.tr("Loading..."));
        TextView more = new TextView(activity);
        more.setTextSize(14);
        more.setTypeface(null, android.graphics.Typeface.BOLD);
        more.setTextColor(activity.getColor(R.color.pf_22d3ee));
        more.setMinHeight(Ui.dp(activity, 48));
        more.setGravity(android.view.Gravity.CENTER_VERTICAL);
        more.setVisibility(android.view.View.GONE);
        TextView source = new TextView(activity);
        source.setTextSize(13);
        source.setMinHeight(Ui.dp(activity, 48));
        source.setGravity(android.view.Gravity.CENTER_VERTICAL);
        source.setTextColor(activity.getColor(R.color.text_secondary));
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(activity, 20);
        box.setPadding(pad, Ui.dp(activity, 8), pad, 0);
        box.addView(body);
        box.addView(more);
        box.addView(source);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(box);
        android.app.AlertDialog dialog = new LAlertDialogBuilder(activity)
                .setTitle(PriceAlerts.display(symbol)).setView(scroll)
                .setPositiveButton("Close", null).show();
        boolean hebrew = AppLanguage.isHebrew();
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Info info = null;
            boolean offline = false;
            try {
                info = load(symbol, hebrew);
            } catch (IOException e) {
                offline = true;
            } catch (Exception e) {
                android.util.Log.w("CompanyInfo", "Could not read the answer for " + symbol, e);
            }
            Info found = info;
            boolean noNetwork = offline;
            main.post(() -> {
                if (!dialog.isShowing()) return;
                if (found == null) {
                    body.setText(AppLanguage.tr(noNetwork
                            ? "Could not load the information. Check the connection and try again."
                            : "There is no information about this symbol yet."));
                    source.setText("");
                    return;
                }
                StringBuilder s = new StringBuilder();
                if (!found.name.isEmpty()) s.append(found.name).append('\n');
                if (!found.line.isEmpty()) s.append(found.line).append('\n');
                if (s.length() > 0) s.append('\n');
                s.append(found.text.isEmpty()
                        ? AppLanguage.tr("There is no description of this company yet.") : found.text);
                // Three lines of description at first; the rest is one tap away.
                String full = s.toString();
                int headLines = (found.name.isEmpty() ? 0 : 1) + (found.line.isEmpty() ? 0 : 1);
                if (headLines > 0) headLines++;
                int shortLines = headLines + 3;
                body.setText(full);
                body.setMaxLines(shortLines);
                body.setEllipsize(android.text.TextUtils.TruncateAt.END);
                body.post(() -> {
                    android.text.Layout layout = body.getLayout();
                    if (layout == null) return;
                    int last = layout.getLineCount() - 1;
                    if (last < 0 || layout.getLineCount() < shortLines
                            || layout.getEllipsisCount(last) == 0
                            && layout.getLineEnd(last) >= body.getText().length()) return;
                    more.setText(AppLanguage.tr("Read more"));
                    more.setVisibility(android.view.View.VISIBLE);
                    more.setOnClickListener(v -> {
                        boolean open = body.getMaxLines() != Integer.MAX_VALUE;
                        body.setMaxLines(open ? Integer.MAX_VALUE : shortLines);
                        more.setText(AppLanguage.tr(open ? "Show less" : "Read more"));
                    });
                });
                String from = AppLanguage.tr(found.text.isEmpty() ? "Source: Yahoo Finance"
                        : "Source: Wikipedia, Yahoo Finance");
                if (found.otherLanguage) {
                    from = AppLanguage.tr("There is no Hebrew article, so the description is in English.")
                            + "\n" + from;
                }
                source.setText(from + (found.url.isEmpty() ? "" : "  \u2197"));
                if (!found.url.isEmpty()) {
                    source.setOnClickListener(v -> {
                        try {
                            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(found.url)));
                        } catch (android.content.ActivityNotFoundException ignored) { }
                    });
                }
            });
        }).start();
    }

    private static JSONObject get(String url) throws Exception {
        try (Response r = CLIENT.newCall(new Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0").build()).execute()) {
            if (!r.isSuccessful() || r.body() == null) throw new IOException("HTTP " + r.code());
            return new JSONObject(r.body().string());
        }
    }

    private static Info load(String symbol, boolean hebrew) throws Exception {
        String cacheKey = symbol + (hebrew ? "|he" : "|en");
        Info cached = CACHE.get(cacheKey);
        if (cached != null) return cached;
        Info info = new Info();
        String search;
        if (CryptoHelper.isCryptoSymbol(symbol)) {
            String coin = PriceAlerts.display(symbol).replaceAll("(USDT|USDC|USD)$", "");
            JSONObject quote = quote(get(ApiConfig.YAHOO_SEARCH + ApiConfig.encode(coin + "-USD")),
                    coin + "-USD");
            String name = quote == null ? coin : quote.optString("shortname",
                    quote.optString("longname", coin));
            info.name = name.replaceAll(" USD$", "");
            info.line = AppLanguage.tr("Cryptocurrency");
            search = info.name + " cryptocurrency";
        } else {
            JSONObject quote = quote(get(ApiConfig.YAHOO_SEARCH + ApiConfig.encode(symbol)), symbol);
            if (quote == null) return null;
            info.name = quote.optString("longname", quote.optString("shortname", ""));
            String sector = quote.optString("sector", "");
            String industry = quote.optString("industry", "");
            info.line = sector.isEmpty() ? AppLanguage.tr(quote.optString("typeDisp", ""))
                    : AppLanguage.tr(sector) + (industry.isEmpty() ? "" : " · " + industry);
            search = plainName(info.name) + ("ETF".equalsIgnoreCase(quote.optString("quoteType"))
                    ? "" : " company");
        }
        if (info.name.isEmpty()) return null;

        JSONObject page = wiki("en", "&generator=search&gsrlimit=1&gsrsearch="
                + ApiConfig.encode(search) + "&prop=extracts%7Clanglinks%7Cinfo&lllang=he");
        // Search always answers something: only an article that carries the name is about them.
        if (page != null && sameName(page.optString("title"), info.name)) {
            info.text = page.optString("extract").trim();
            info.url = page.optString("fullurl");
            JSONArray links = page.optJSONArray("langlinks");
            if (hebrew) {
                info.otherLanguage = !info.text.isEmpty();
                if (links != null && links.length() > 0) {
                    JSONObject he = wiki("he", "&prop=extracts%7Cinfo&titles="
                            + ApiConfig.encode(links.getJSONObject(0).optString("*")));
                    if (he != null && !he.optString("extract").trim().isEmpty()) {
                        info.text = he.optString("extract").trim();
                        info.url = he.optString("fullurl");
                        info.otherLanguage = false;
                    }
                }
            }
        }
        CACHE.put(cacheKey, info);
        return info;
    }

    private static JSONObject wiki(String language, String what) throws Exception {
        JSONObject query = get("https://" + language + ".wikipedia.org/w/api.php?action=query"
                + "&format=json&redirects=1&inprop=url&exintro=1&explaintext=1&exsentences=4" + what)
                .optJSONObject("query");
        JSONObject pages = query == null ? null : query.optJSONObject("pages");
        Iterator<String> keys = pages == null ? null : pages.keys();
        return keys == null || !keys.hasNext() ? null : pages.optJSONObject(keys.next());
    }

    private static JSONObject quote(JSONObject answer, String symbol) {
        JSONArray quotes = answer.optJSONArray("quotes");
        for (int i = 0; quotes != null && i < quotes.length(); i++) {
            JSONObject q = quotes.optJSONObject(i);
            if (q != null && symbol.equalsIgnoreCase(q.optString("symbol"))) return q;
        }
        return null;
    }

    /** "Apple Inc." and "NVIDIA Corporation" without the legal form. */
    static String plainName(String name) {
        String s = name.replaceAll("(?i)\\(the\\)", " ").replaceAll("[,.]", " ");
        String before;
        do {
            before = s.trim();
            s = before.replaceAll("(?i)\\s(inc|incorporated|corp|corporation|company|co|ltd|limited|plc"
                    + "|sa|nv|ag|se|class [a-c]|common stock|ordinary shares|adr|holdings?|group|&)$", "");
        } while (!s.equals(before));
        return s;
    }

    static boolean sameName(String title, String name) {
        String[] words = plainName(name).toLowerCase(Locale.US).replaceFirst("^the ", "")
                .split("[^a-z0-9&]+");
        String in = " " + title.toLowerCase(Locale.US).replaceAll("[^a-z0-9&]+", " ") + " ";
        int found = 0;
        for (String word : words) if (!word.isEmpty() && in.contains(" " + word + " ")) found++;
        // The first word is the name; a fund may carry its manager's name in front of it.
        return !words[0].isEmpty() && in.contains(" " + words[0] + " ")
                || words.length > 2 && found * 10 >= words.length * 6;
    }
}
