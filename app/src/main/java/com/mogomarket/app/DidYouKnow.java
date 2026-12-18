package com.mogomarket.app;

import android.animation.TimeInterpolator;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * A "Did you know?" card shown every time the app is opened: one feature the user may not have
 * found yet, in the app's language, with a button that takes them to the right screen. The tips
 * come in a shuffled order and none repeats until all of them have been shown.
 */
final class DidYouKnow {

    /** Settings key: false turns the tips off. */
    static final String KEY_ENABLED = "tips_enabled";
    private static final String KEY_CURSOR = "tips_cursor";
    private static final String KEY_SEED = "tips_seed";

    private static final long SHOW_DELAY_MS = 2600;
    /** Settings key: which of {@link #DURATIONS_MS} the tip stays for. */
    static final String KEY_DURATION = "tips_duration";
    /** How long a tip stays on screen; 0 = until the user taps the screen. */
    static final long[] DURATIONS_MS = {5_000, 10_000, 15_000, 30_000, 0};
    private static final int DEFAULT_DURATION = 2;

    // Where "Show me" goes: the id of the dock button of that screen, or 0 for none.
    private static final int CHART = R.id.nav_chart_button;
    private static final int PORTFOLIO = R.id.nav_portfolio_button;
    private static final int WATCHLIST = R.id.nav_watchlist_button;
    private static final int TRADES = R.id.nav_trades_button;
    private static final int SIMULATOR = R.id.nav_simulator_button;
    private static final int SETTINGS = R.id.nav_settings_button;

    static final class Tip {
        final String en;
        final String he;
        final int screen;
        /** Key of the setting "Show me" opens in Settings, or null. */
        final String setting;
        /** "menu" or "draw": what "Show me" opens on the chart, or null. */
        final String chartAction;

        Tip(String en, String he, int screen, String setting, String chartAction) {
            this.en = en;
            this.he = he;
            this.screen = screen;
            this.setting = setting;
            this.chartAction = chartAction;
        }

        boolean hasTarget() {
            return screen != 0 || setting != null || chartAction != null;
        }

        String text(boolean hebrew) {
            return hebrew ? he : en;
        }
    }

    static final List<Tip> TIPS = new ArrayList<>();

    private static void tip(int screen, String en, String he) {
        TIPS.add(new Tip(en, he, screen, null, null));
    }

    /** A tip about a setting: "Show me" opens Settings at that setting and makes it glow. */
    private static void tipAt(String setting, String en, String he) {
        TIPS.add(new Tip(en, he, SETTINGS, setting, null));
    }

    /** A tip about the chart's own menus: "Show me" opens the chart and that menu. */
    private static void tipChart(String action, String en, String he) {
        TIPS.add(new Tip(en, he, CHART, null, action));
    }

    static {
        // ---- Chart
        tip(CHART,
                "The chart shows the ATR of the stock: the size of its average daily move. It is green under 3%, orange from 3% to 6% and red above 6%, so you see at a glance how wild a stock is.",
                "הגרף מציג את ה-ATR של המניה: גודל התנועה היומית הממוצעת שלה. הוא ירוק מתחת ל-3%, כתום בין 3% ל-6% ואדום מעל 6%, כך שרואים במבט אחד כמה המניה תנודתית.");
        tipAt("atr_colors",
                "You can change the size of the ATR and market cap text on the chart, from Small to Huge, and switch the ATR colors off. Find it under Display & design in Settings.",
                "אפשר לשנות את גודל הטקסט של ה-ATR ושווי השוק בגרף, מקטן ועד ענק, ואפשר גם לכבות את צבעי ה-ATR. אפשר למצוא את זה תחת תצוגה ועיצוב בהגדרות.");
        tipAt("market_cap",
                "The chart also shows the market cap of the company, so you know if you are looking at a giant or a small player. You can hide it, or change its size, under Display & design in Settings.",
                "הגרף מציג גם את שווי השוק של החברה, כך שאפשר לדעת אם מדובר בענקית או בחברה קטנה. אפשר להסתיר אותו או לשנות את הגודל שלו תחת תצוגה ועיצוב בהגדרות.");
        tipAt("price_line",
                "The dashed line on the chart marks the latest price. It is green when the last candle is up and red when it is down. You can turn it off in Settings.",
                "הקו המקווקו בגרף מסמן את המחיר האחרון. הוא ירוק כשהנר האחרון עולה ואדום כשהוא יורד. אפשר לכבות אותו בהגדרות.");
        tip(CHART,
                "Draw your own support and resistance lines on the chart, or a Fibonacci retracement between two points. Each line can be solid, dashed or dotted.",
                "אפשר לצייר על הגרף קווי תמיכה והתנגדות משלך, או רמות פיבונאצ'י בין שתי נקודות. כל קו יכול להיות רציף, מקווקו או מנוקד.");
        tipAt("magnet",
                "Magnet mode makes the crosshair snap to the open, high, low or close of a candle, so you read exact prices. You can set how strong it is under Display & design in Settings.",
                "מצב מגנט גורם לצלב בגרף להיצמד לפתיחה, לגבוה, לנמוך או לסגירה של הנר, כך שקוראים מחירים מדויקים. אפשר לקבוע כמה הוא חזק תחת תצוגה ועיצוב בהגדרות.");
        tip(CHART,
                "You can measure a move on the chart: drag from one point to another and see the change in price and in percent.",
                "אפשר למדוד תנועה בגרף: גוררים מנקודה אחת לאחרת ורואים את השינוי במחיר ובאחוזים.");
        tip(CHART,
                "The chart has RSI, MACD, ATR, Bollinger Bands, moving averages and volume. Open the indicators menu to switch them on.",
                "בגרף יש RSI, MACD, ATR, רצועות בולינגר, ממוצעים נעים ונפח מסחר. פותחים את תפריט האינדיקטורים כדי להדליק אותם.");
        tip(CHART,
                "You can switch the chart between candles and a line in the chart type button, and choose how long each candle is with the timeframe button next to the pencil.",
                "אפשר להחליף את הגרף בין נרות לקו בכפתור סוג הגרף, ולבחור כמה זמן מייצג כל נר בכפתור טווח הזמן שליד העיפרון.");
        tip(CHART,
                "Ask the AI about the chart you are looking at: the trend, the risks, where the support and resistance are. You need to be signed in.",
                "אפשר לשאול את הבינה המלאכותית על הגרף שמולכם: מה המגמה, מה הסיכונים ואיפה התמיכה וההתנגדות. צריך להיות מחוברים לחשבון.");
        tip(CHART,
                "You can save the chart as an image to your gallery.",
                "אפשר לשמור את הגרף כתמונה בגלריה.");
        tip(CHART,
                "Double tap the chart to open it in full screen, and double tap again to come back.",
                "הקשה כפולה על הגרף פותחת אותו במסך מלא, והקשה כפולה נוספת מחזירה אחורה.");
        tip(CHART,
                "Double tap the volume bars, a moving average, an indicator, a candle, the dashed price line, the ATR text or the time axis on the chart to open its settings. Drawings open with a single tap.",
                "הקשה כפולה על עמודות הנפח, ממוצע נע, אינדיקטור, נר, קו המחיר המקווקו, טקסט ה-ATR או ציר הזמן בגרף פותחת את ההגדרות שלו. ציורים נפתחים בהקשה אחת.");
        tip(CHART,
                "Next to the pencil there is a timeframe button. Drag your finger up or down on it to spin through 1m, 5m, 1h, 1D and the rest like a wheel, or tap it to open the time settings.",
                "ליד העיפרון יש כפתור טווח זמן. גררו עליו את האצבע למעלה או למטה כדי לעבור בין 1m, 5m, 1h, 1D ושאר הערכים כמו גלגל, או לחצו עליו כדי לפתוח את הגדרות הזמן.");

        // ---- Watchlist
        tip(WATCHLIST,
                "Each stock in the watchlist has a bell: set a price alert and get a notification when the price rises to or falls below your level.",
                "לכל מניה ברשימת המעקב יש פעמון: מגדירים התראת מחיר ומקבלים הודעה כשהמחיר עולה ליעד או יורד אליו.");
        tip(WATCHLIST,
                "Sort the watchlist by Gainers, Losers or A-Z, and go back to your own order with Default.",
                "אפשר למיין את רשימת המעקב לפי עולות, יורדות או א-ב, ולחזור לסדר שלכם עם ברירת מחדל.");
        tip(WATCHLIST,
                "The Sectors button on the watchlist shows how each sector of the S&P 500 is doing today.",
                "כפתור הסקטורים ברשימת המעקב מראה איך כל סקטור ב-S&P 500 מתנהל היום.");
        tipAt("watchlist_nav",
                "You decide what a tap on a stock in the watchlist does: open the chart, or stay on the list. It is a switch in Settings.",
                "אתם מחליטים מה קורה כשלוחצים על מניה ברשימת המעקב: לפתוח את הגרף או להישאר ברשימה. זה מתג בהגדרות.");
        tip(WATCHLIST,
                "Pull down on the watchlist or the portfolio to refresh the prices.",
                "מושכים למטה ברשימת המעקב או בפורטפוליו כדי לרענן את המחירים.");

        // ---- Portfolio
        tip(PORTFOLIO,
                "Tap Total Return on the portfolio card to choose the period it measures.",
                "לוחצים על תשואה כוללת בכרטיס הפורטפוליו כדי לבחור לאיזו תקופה היא נמדדת.");
        tip(PORTFOLIO,
                "Tap the Portfolio Value title to choose what the total includes: stocks only, or stocks together with your long-term assets.",
                "לוחצים על הכותרת שווי התיק כדי לבחור מה נכלל בסכום: מניות בלבד, או מניות יחד עם הנכסים לטווח ארוך.");
        tip(PORTFOLIO,
                "Open Details in the portfolio to see your cash, concentration risk and beta. Long press the cash balance to edit it.",
                "בפתיחת פרטים בפורטפוליו רואים את המזומן, את סיכון הריכוזיות ואת הבטא. לחיצה ארוכה על יתרת המזומן מאפשרת לערוך אותה.");
        tip(PORTFOLIO,
                "If one stock is more than 25% of your portfolio, the app warns you about concentration risk.",
                "אם מניה אחת היא יותר מ-25% מהפורטפוליו, האפליקציה מתריעה על סיכון ריכוזיות.");
        tip(PORTFOLIO,
                "Portfolio beta shows how much your portfolio tends to move compared with the S&P 500.",
                "הבטא של הפורטפוליו מראה עד כמה התיק שלכם נוטה לזוז בהשוואה ל-S&P 500.");
        tip(PORTFOLIO,
                "The portfolio card shows the CNN Fear & Greed index, so you see the market mood next to your own numbers.",
                "כרטיס הפורטפוליו מציג את מדד הפחד והחמדנות של CNN, כך שמצב הרוח של השוק מופיע ליד המספרים שלכם.");
        tip(PORTFOLIO,
                "You can share your portfolio live with a friend inside Mogo Market, or share a single trade. Use the share button in the portfolio.",
                "אפשר לשתף את הפורטפוליו בלייב עם חבר בתוך מוגו מרקט, או לשתף עסקה אחת. משתמשים בכפתור השיתוף בפורטפוליו.");
        tip(PORTFOLIO,
                "Attach a screenshot to a trade, or let the app read the trade from a screenshot and fill in the details for you.",
                "אפשר לצרף צילום מסך לעסקה, או לתת לאפליקציה לקרוא את העסקה מצילום מסך ולמלא את הפרטים בשבילכם.");
        tip(PORTFOLIO,
                "Write your own entry rules under My entry rules. When you add a trade, the app checks whether it meets them.",
                "כותבים כללי כניסה משלכם תחת כללי הכניסה שלי. כשמוסיפים עסקה האפליקציה בודקת אם היא עומדת בהם.");
        tip(PORTFOLIO,
                "Tap the days counter on a position to set the date you opened it.",
                "לוחצים על מונה הימים בפוזיציה כדי לקבוע את תאריך הפתיחה שלה.");
        tip(PORTFOLIO,
                "Long press a position in the portfolio to see its actions. A simple tap opens its chart.",
                "לחיצה ארוכה על פוזיציה בפורטפוליו מציגה את הפעולות שלה. לחיצה רגילה פותחת את הגרף שלה.");
        tip(PORTFOLIO,
                "Adding a stock you already hold? The app offers to merge the trades and works out the new average price for you.",
                "מוסיפים מניה שכבר יש לכם? האפליקציה מציעה לאחד את העסקאות ומחשבת בשבילכם את המחיר הממוצע החדש.");
        tip(PORTFOLIO,
                "When you add a stock, the app fills in its sector for you.",
                "כשמוסיפים מניה, האפליקציה ממלאת בשבילכם את הסקטור שלה.");
        tip(PORTFOLIO,
                "Under Assets you can follow Israeli savings and pension funds, and import them all from the Har HaKesef file. They can also appear as a card in the portfolio.",
                "תחת נכסים אפשר לעקוב אחרי קרנות חיסכון ופנסיה ישראליות, ולייבא את כולן מקובץ הר הכסף. הן יכולות להופיע גם ככרטיס בפורטפוליו.");
        tip(PORTFOLIO,
                "Add the portfolio widget to your home screen to see your portfolio without opening the app.",
                "אפשר להוסיף את הווידג'ט של הפורטפוליו למסך הבית ולראות את התיק בלי לפתוח את האפליקציה.");

        // ---- Closed trades and journal
        tip(TRADES,
                "Tag each trade with your setup, your mood and the reason you exited. Then open Journal insights to see which ones make you money.",
                "תייגו כל עסקה לפי הסטאפ, מצב הרוח וסיבת היציאה. אחר כך פתחו את תובנות היומן כדי לראות מה מהם מרוויח לכם כסף.");
        tip(TRADES,
                "Ask the AI to analyze your trade history: it looks for patterns and for mistakes you repeat.",
                "אפשר לבקש מהבינה המלאכותית לנתח את היסטוריית העסקאות: היא מחפשת דפוסים וטעויות שחוזרות.");
        tip(SETTINGS,
                "Export your trades to CSV or Excel, and your equity history to CSV, from Settings under Export my data.",
                "אפשר לייצא את העסקאות ל-CSV או לאקסל, ואת היסטוריית ההון ל-CSV, מההגדרות תחת ייצוא הנתונים שלי.");

        // ---- Simulator
        tip(SIMULATOR,
                "The simulator lets you practice with virtual money and live prices. Nothing in it is real.",
                "הסימולטור מאפשר להתאמן עם כסף וירטואלי ומחירים חיים. שום דבר בו לא אמיתי.");
        tip(SIMULATOR,
                "In the simulator you can place Limit and Stop orders that execute by themselves when the price is reached.",
                "בסימולטור אפשר לתת פקודות לימיט וסטופ שמתבצעות לבד כשהמחיר מגיע אליהן.");
        tip(SIMULATOR,
                "Complete challenges in the simulator to earn badges, and join the monthly leaderboard with a nickname.",
                "משלימים אתגרים בסימולטור כדי לצבור תגים, ומצטרפים ללוח המובילים החודשי עם כינוי.");
        tip(SIMULATOR,
                "What if I had invested differently? The simulator replays your real closed trades with an amount you choose.",
                "מה אם הייתי משקיע אחרת? הסימולטור מריץ מחדש את העסקאות הסגורות האמיתיות שלכם עם סכום שאתם בוחרים.");
        tip(SIMULATOR,
                "The position size calculator tells you how many shares to buy from your risk per trade and your stop loss.",
                "מחשבון גודל הפוזיציה אומר לכם כמה מניות לקנות לפי הסיכון שלכם בעסקה והסטופ לוס.");

        // ---- Settings
        tipAt("start_page",
                "Choose which page opens when you launch the app, under Start Page in Settings.",
                "אפשר לבחור איזה עמוד ייפתח עם הכניסה לאפליקציה, תחת עמוד פתיחה בהגדרות.");
        tipAt("default_symbol",
                "Choose the symbol the chart opens with, or let it remember the last symbol you looked at.",
                "אפשר לבחור באיזה סימול ייפתח הגרף, או לתת לו לזכור את הסימול האחרון שהסתכלתם עליו.");
        tipAt("daily_email",
                "Get a summary of your portfolio and the market every day from Monday to Saturday at the time you choose, and a weekly one too.",
                "אפשר לקבל סיכום יומי על הפורטפוליו והשוק מיום שני עד שבת בשעה שאתם בוחרים, וגם סיכום שבועי.");
        tipAt("price_alerts",
                "Get a notification when a stock reaches its target price. It is checked about every minute, also when the app is closed.",
                "מקבלים התראה כשמניה מגיעה למחיר היעד שלה. זה נבדק בערך כל דקה, גם כשהאפליקציה סגורה.");
        tipAt("design_hub",
                "Display & design in Settings is the home of everything that changes how the app looks: the chart, the portfolio, the theme and the animations. You can also search for any setting at the top of Settings.",
                "תצוגה ועיצוב בהגדרות הוא הבית של כל מה ששולט במראה האפליקציה: הגרף, הפורטפוליו, העיצוב והאנימציות. אפשר גם לחפש כל הגדרה בראש מסך ההגדרות.");
        tipAt("language",
                "The app speaks English and Hebrew. Switch the language in Settings whenever you like.",
                "האפליקציה מדברת עברית ואנגלית. אפשר להחליף שפה בהגדרות בכל רגע.");
        tip(SETTINGS,
                "Sign in and your settings are saved to your account, so they come back after you reinstall the app.",
                "מתחברים והגדרות האפליקציה נשמרות בחשבון, כך שהן חוזרות גם אחרי התקנה מחדש.");
        tip(SETTINGS,
                "After your first login you can sign in with your fingerprint instead of typing a password.",
                "אחרי ההתחברות הראשונה אפשר להיכנס עם טביעת אצבע במקום להקליד סיסמה.");
        tipAt("number_size",
                "You can make the numbers on each portfolio item smaller or bigger, in four sizes. Look under Display & design in Settings.",
                "אפשר להקטין או להגדיל את המספרים בכל פריט בפורטפוליו, בארבעה גדלים. מחפשים תחת תצוגה ועיצוב בהגדרות.");
        tipAt("hero_mode",
                "The big total at the top of the portfolio can show your stocks with cash, your stocks and long-term assets together, or the long-term assets alone.",
                "הסכום הגדול בראש הפורטפוליו יכול להציג את המניות כולל מזומן, את המניות והנכסים לטווח ארוך יחד, או את הנכסים לטווח ארוך בלבד.");
        tipAt("return_emphasis",
                "In Total Return you can choose which figure is the big one: the amount or the percent.",
                "בתשואה הכוללת אפשר לבחור איזה מספר יהיה הגדול: הסכום או האחוז.");
        tipAt("volume",
                "You can show the volume bars in their own pane under the chart or on the price chart itself, and choose how they are colored.",
                "אפשר להציג את עמודות הנפח בחלון נפרד מתחת לגרף או על הגרף עצמו, ולבחור איך הן צבועות.");
        tipChart("menu",
                "Every chart option is in the button with the three dots under the chart: candles or line, indicators, price alert, saving an image and more. The drawing tools are behind the pencil button.",
                "כל אפשרויות הגרף נמצאות בכפתור שלוש הנקודות מתחת לגרף: נרות או קו, אינדיקטורים, התראת מחיר, שמירת תמונה ועוד. כלי הציור נמצאים מאחורי כפתור העיפרון.");
        tipAt("design_hub",
                "Can't find a setting? Type a word in the search box at the top of Settings, in English or Hebrew, and tap the result to jump straight to it.",
                "לא מוצאים הגדרה? מקלידים מילה בתיבת החיפוש בראש ההגדרות, בעברית או באנגלית, ולוחצים על התוצאה כדי לקפוץ ישר אליה.");
        tipAt("tips",
                "You can turn these tips off in Settings, or leave them on to discover a feature every time you open the app.",
                "אפשר לכבות את הטיפים האלה בהגדרות, או להשאיר אותם כדי לגלות פיצ'ר חדש בכל כניסה לאפליקציה.");
    }

    private static Handler handler;
    private static Runnable hideTask;
    private static View current;

    private DidYouKnow() {}

    // ---------------------------------------------------------------------------------------

    /** The order the tips come in: a shuffle that depends only on the seed. */
    static int[] order(long seed, int count) {
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < count; i++) list.add(i);
        Collections.shuffle(list, new Random(seed));
        int[] out = new int[count];
        for (int i = 0; i < count; i++) out[i] = list.get(i);
        return out;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, true);
    }

    static void setEnabled(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_ENABLED, on).apply();
    }

    static int durationIndex(Context context) {
        int i = prefs(context).getInt(KEY_DURATION, DEFAULT_DURATION);
        return Math.max(0, Math.min(DURATIONS_MS.length - 1, i));
    }

    static void setDurationIndex(Context context, int index) {
        prefs(context).edit().putInt(KEY_DURATION, index).apply();
    }

    /**
     * Every touch of the app passes here. When the tip is set to stay until the user taps the
     * screen, the first touch outside the card takes it away; the touch itself carries on.
     */
    static void onScreenTouch(MotionEvent event) {
        View card = current;
        if (card == null || event.getActionMasked() != MotionEvent.ACTION_DOWN) return;
        if (DURATIONS_MS[durationIndex(card.getContext())] != 0) return;
        int[] at = new int[2];
        card.getLocationOnScreen(at);
        float x = event.getRawX();
        float y = event.getRawY();
        if (x >= at[0] && x <= at[0] + card.getWidth() && y >= at[1] && y <= at[1] + card.getHeight()) {
            return;
        }
        dismiss();
    }

    /** The next tip in the user's order; moves on, and reshuffles once all have been shown. */
    private static Tip nextTip(Context context) {
        SharedPreferences p = prefs(context);
        long seed = p.getLong(KEY_SEED, 0L);
        int cursor = p.getInt(KEY_CURSOR, 0);
        if (seed == 0L || cursor >= TIPS.size()) {
            seed = System.nanoTime() | 1L;
            cursor = 0;
        }
        Tip tip = TIPS.get(order(seed, TIPS.size())[cursor]);
        p.edit().putLong(KEY_SEED, seed).putInt(KEY_CURSOR, cursor + 1).apply();
        return tip;
    }

    // ---------------------------------------------------------------------------------------

    /** Called when the app is opened from scratch. */
    static void showOnLaunch(Activity activity) {
        if (!enabled(activity)) return;
        if (handler == null) handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            show(activity);
        }, SHOW_DELAY_MS);
    }

    private static void show(Activity activity) {
        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null) return;
        dismissNow();
        boolean hebrew = AppLanguage.isHebrew();
        float d = activity.getResources().getDisplayMetrics().density;

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setLayoutDirection(hebrew ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        int pad = (int) (16 * d);
        card.setPadding(pad, (int) (12 * d), pad, (int) (8 * d));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFF111826);
        background.setCornerRadius(20 * d);
        background.setStroke((int) Math.max(1, d), 0x8022D3EE);
        card.setBackground(background);
        card.setElevation(24 * d);
        card.setClickable(true);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label(activity, hebrew ? "💡 הידעת?" : "💡 Did you know?", 13, 0xFF22D3EE, true);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = label(activity, "✕", 16, 0xFF9AA4B5, true);
        close.setPadding((int) (12 * d), (int) (4 * d), (int) (4 * d), (int) (4 * d));
        close.setContentDescription(hebrew ? "סגירה" : "Close");
        header.addView(close);
        card.addView(header);

        TextView body = label(activity, "", 14, 0xFFE8ECF4, false);
        body.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyParams.topMargin = (int) (6 * d);
        card.addView(body, bodyParams);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        TextView showMe = label(activity, hebrew ? "קחו אותי לשם" : "Show me", 13, 0xFF22D3EE, true);
        TextView next = label(activity, hebrew ? "טיפ נוסף" : "Another tip", 13, 0xFF9AA4B5, true);
        int hit = (int) (10 * d);
        showMe.setPadding(hit, hit, hit, hit);
        next.setPadding(hit, hit, hit, hit);
        actions.addView(next);
        actions.addView(showMe);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionParams.topMargin = (int) (4 * d);
        card.addView(actions, actionParams);

        final Tip[] shown = new Tip[1];
        Runnable fill = () -> {
            shown[0] = nextTip(activity);
            body.setText(shown[0].text(hebrew));
            showMe.setVisibility(shown[0].hasTarget() ? View.VISIBLE : View.GONE);
            scheduleHide(activity);
        };
        fill.run();

        close.setOnClickListener(v -> dismiss());
        next.setOnClickListener(v -> fill.run());
        showMe.setOnClickListener(v -> {
            Tip tip = shown[0];
            dismiss();
            if (tip.chartAction != null) {
                SettingsLinks.openChartAction(activity, tip.chartAction);
            } else if (tip.setting != null) {
                SettingsLinks.openSettings(activity, tip.setting);
            } else {
                View button = activity.findViewById(tip.screen);
                if (button != null) button.performClick();
            }
        });

        View root = activity.findViewById(R.id.main);
        int bottom = (int) (84 * d) + (root != null ? root.getPaddingBottom() : 0) + (int) (6 * d);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        params.setMargins((int) (14 * d), 0, (int) (14 * d), bottom);
        content.addView(card, params);
        current = card;

        if (ScreenTransitions.enabled()) {
            card.setAlpha(0f);
            card.setTranslationY(40 * d);
            TimeInterpolator decelerate = new DecelerateInterpolator(2f);
            card.animate().alpha(1f).translationY(0f).setDuration(420)
                    .setInterpolator(decelerate).start();
        }
    }

    private static void scheduleHide(Context context) {
        if (handler == null) handler = new Handler(Looper.getMainLooper());
        if (hideTask != null) handler.removeCallbacks(hideTask);
        long stay = DURATIONS_MS[durationIndex(context)];
        if (stay == 0) return; // stays until the user taps the screen
        hideTask = DidYouKnow::dismiss;
        handler.postDelayed(hideTask, stay);
    }

    private static void dismiss() {
        View card = current;
        if (card == null) return;
        if (hideTask != null && handler != null) handler.removeCallbacks(hideTask);
        current = null;
        if (ScreenTransitions.enabled() && card.isAttachedToWindow()) {
            card.animate().alpha(0f).translationY(card.getResources().getDisplayMetrics().density * 30)
                    .setDuration(240).withEndAction(() -> remove(card)).start();
        } else {
            remove(card);
        }
    }

    private static void dismissNow() {
        View card = current;
        current = null;
        if (card != null) remove(card);
    }

    private static void remove(View card) {
        card.animate().cancel();
        if (card.getParent() instanceof ViewGroup) ((ViewGroup) card.getParent()).removeView(card);
    }

    private static TextView label(Context context, String text, int sp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(view.getTypeface(), Typeface.BOLD);
        return view;
    }
}
