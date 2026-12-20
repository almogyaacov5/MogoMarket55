package com.mogomarket.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.RemoteViews;

import java.util.concurrent.TimeUnit;

/**
 * Home-screen widget that shows a "quote of the day" in a decorative font.
 * The quote is picked by the date, so it stays the same all day (refreshed about every 30
 * minutes by Android). Tapping the quote shows the next one; tapping the header opens the app.
 */
public class QuoteWidgetProvider extends AppWidgetProvider {

    static final String ACTION_NEXT = "com.mogomarket.app.QUOTE_NEXT";
    private static final String PREFS = "quote_widget";
    private static final String KEY_DAY = "day";
    private static final String KEY_OFFSET = "offset";

    static final String[] QUOTES = {
            "אם זה לא פשוט, זה פשוט לא יהיה",
            "Impossible is nothing",
            "כולם שווים אבל יש כאלה ששווים יותר",
            "Don't have a good day, have a great day",
            "I live the life that I love, I love the life that I live",
            "אם אתה רוצה לקנות משהו בלי להסתכל על המחיר, אתה צריך לעבוד בלי להסתכל על השעון.",
            "תהיה כמו מים. לא יוקרתי אבל הכרחי לחיים.",
            "Time in the market beats timing in the market",
            "רק מפני שאתה מתאים לשם לא אומר שאתה שייך",
            "החיים ילמדוך כי הצלחה באה לפני עבודה רק במילון",
            "העיתונות כמוה כלהבה למדינאי: משרת מצוין אך אדון איום ונורא",
            "ספר טוב מעורר בך חשק לקרוא אותו מחדש. ספר מעולה מאלץ אותך לקרוא את נפשך מחדש",
            "היסטוריה אינה תיאור של אירוע, אלא תפיסתם של מחברי ספרי ההיסטוריה על האירוע",
            "אי אפשר לאיית \"התעמלות\" בלי \"עמל\"",
            "You'll never feel ready because ready isn't a feeling, it's a decision",
            "אתה אף פעם לא תרגיש מוכן כי מוכן זה לא רגש, זו החלטה",
            "התמדה גורמת לכל יום להיראות אותו דבר ולכל שנה להיראות שונה. חוסר התמדה גורם לכל יום להיראות שונה ולכל שנה להיראות אותו דבר.",
            "זה רק יום רע, לא חיים רעים.",
            "דחיינות הורגת יותר חלומות מכישלון.",
            "שום דבר לא משתנה אם שום דבר לא משתנה.",
            "היום ה\"רגיל\" שלך הוא חלום של מישהו אחר.",
            "די לבגוד בעתיד שלך עם העבר שלך. הוא נגמר.",
            "לא בזבזת זמן. למדת.",
            "אי אפשר ללמוד לשחות מקריאה על מים.",
            "דרכים קשות מובילות תמיד ליעדים יפים.",
            "החיים לא מתחילים כשכל התנאים מושלמים.",
            "מי שלא מתחייב לכלום מוסח מהכל.",
    };

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) manager.updateAppWidget(id, build(context));
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null && ACTION_NEXT.equals(intent.getAction())) {
            SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            long today = today();
            int offset = p.getLong(KEY_DAY, -1) == today ? p.getInt(KEY_OFFSET, 0) : 0;
            p.edit().putLong(KEY_DAY, today).putInt(KEY_OFFSET, offset + 1).apply();
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, QuoteWidgetProvider.class));
            onUpdate(context, manager, ids);
            return;
        }
        super.onReceive(context, intent);
    }

    private static long today() {
        return TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis()
                + java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()));
    }

    static int indexForToday(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long today = today();
        int offset = p.getLong(KEY_DAY, -1) == today ? p.getInt(KEY_OFFSET, 0) : 0;
        return (int) Math.floorMod(today + offset, (long) QUOTES.length);
    }

    private static boolean isHebrew(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u0590' && c <= '\u05FF') return true;
        }
        return false;
    }

    private static RemoteViews build(Context context) {
        RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.widget_quote);
        String quote = QUOTES[indexForToday(context)];
        boolean he = isHebrew(quote);

        v.setViewVisibility(R.id.quoteHe, he ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.quoteEn, he ? View.GONE : View.VISIBLE);
        v.setTextViewText(he ? R.id.quoteHe : R.id.quoteEn, quote);
        v.setTextViewText(R.id.quoteFooter, he ? "לחץ לציטוט הבא ↻" : "Tap for the next quote ↻");

        Intent next = new Intent(context, QuoteWidgetProvider.class).setAction(ACTION_NEXT);
        v.setOnClickPendingIntent(R.id.quoteRoot, PendingIntent.getBroadcast(context, 7101, next,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        Intent open = new Intent(context, SplashActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        v.setOnClickPendingIntent(R.id.quoteHeader, PendingIntent.getActivity(context, 7102, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
