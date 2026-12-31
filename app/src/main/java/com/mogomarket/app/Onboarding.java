package com.mogomarket.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

/**
 * The first minute in the app: a welcome screen, then a short tour that points at real controls on
 * the real screens. Shown once per device; Settings can replay it at any time.
 */
final class Onboarding {

    static final String KEY_WELCOME_SEEN = "onboarding_welcome_seen";
    static final String KEY_TOUR_STATE = "onboarding_tour_state";
    static final String KEY_VERSION = "onboarding_version";
    static final int VERSION = 1;

    static final String NOT_STARTED = "not_started";
    static final String COMPLETED = "completed";
    static final String SKIPPED = "skipped";

    /** Set by the guide this one replaced: someone who saw it is not a new user. */
    static final String KEY_OLD_GUIDE_SHOWN = "first_run_guide_shown";

    /** How long to wait for the account's data before treating the user as new. */
    private static final long DATA_CHECK_MS = 4000;
    private static final long ANCHOR_WAIT_MS = 3000;

    /** What was on screen when the activity was rebuilt (theme or language change). */
    private static final int NONE = -2;
    private static final int WELCOME = -1;
    private static int resumeAt = NONE;

    private static View current;

    private Onboarding() {}

    /** True when nothing on this phone says the user has met the app before. */
    static boolean isNewUser(boolean welcomeSeen, boolean oldGuideShown) {
        return !welcomeSeen && !oldGuideShown;
    }

    static boolean isNewUser(Context context) {
        SharedPreferences prefs = prefs(context);
        return isNewUser(prefs.getBoolean(KEY_WELCOME_SEEN, false),
                prefs.getBoolean(KEY_OLD_GUIDE_SHOWN, false));
    }

    static boolean isShowing() {
        return current != null;
    }

    /** An overlay that was up when the activity was rebuilt comes back at the same place. */
    static boolean resumeIfNeeded(MainActivity activity) {
        int at = resumeAt;
        if (at == NONE) return false;
        resumeAt = NONE;
        activity.getWindow().getDecorView().post(() -> {
            if (activity.isDestroyed()) return;
            if (at == WELCOME) showWelcome(activity);
            else new Tour(activity, at).show();
        });
        return true;
    }

    /** Keeps the place only for a rebuild; a real exit ends the tour. */
    static void onActivityDestroyed(boolean changingConfigurations) {
        if (!changingConfigurations) resumeAt = NONE;
        else if (current != null) resumeAt = (Integer) current.getTag();
        current = null;
    }

    /**
     * Shows the welcome screen to someone who has no watchlist and no portfolio yet. An account
     * that already holds data (a new phone, for example) is left alone.
     */
    static void startForNewUser(MainActivity activity, Runnable notShown) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.isAnonymous()) {
            showWelcome(activity);
            return;
        }
        final boolean[] decided = {false};
        final Runnable show = () -> {
            if (decided[0] || activity.isFinishing() || activity.isDestroyed()) return;
            decided[0] = true;
            showWelcome(activity);
        };
        DatabaseReference account = FirebaseDatabase.getInstance().getReference("users")
                .child(user.getUid());
        account.child("watchlist-stocks").get().continueWithTask(watchlist -> {
            if (hasData(watchlist.isSuccessful() ? watchlist.getResult() : null)) return watchlist;
            return account.child("portfolio-stocks").get();
        }).addOnCompleteListener(activity, task -> {
            if (decided[0]) return;
            if (hasData(task.isSuccessful() ? task.getResult() : null)) {
                decided[0] = true;
                save(activity, SKIPPED);
                notShown.run();
            } else {
                show.run();
            }
        });
        new Handler(Looper.getMainLooper()).postDelayed(show, DATA_CHECK_MS);
    }

    private static boolean hasData(DataSnapshot snapshot) {
        return snapshot != null && snapshot.hasChildren();
    }

    private static void save(Context context, String tourState) {
        prefs(context).edit()
                .putBoolean(KEY_WELCOME_SEEN, true)
                .putString(KEY_TOUR_STATE, tourState)
                .putInt(KEY_VERSION, VERSION)
                .apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE);
    }

    // ---- welcome -------------------------------------------------------------------------------

    static void showWelcome(MainActivity activity) {
        remove();
        FrameLayout overlay = new FrameLayout(activity);
        overlay.setBackgroundColor(activity.getColor(R.color.pf_07080b));
        overlay.setClickable(true);
        overlay.setTag(WELCOME);

        LinearLayout page = column(activity);
        int side = dp(activity, 20);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        LinearLayout content = column(activity);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(side, dp(activity, 12), side, dp(activity, 12));
        scroll.addView(content);
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        content.addView(languageRow(activity));

        ImageView logo = new ImageView(activity);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(
                dp(activity, 80), dp(activity, 80));
        logoParams.topMargin = dp(activity, 12);
        content.addView(logo, logoParams);

        TextView title = text(activity, "Welcome to MogoMarket", 26, R.color.pf_ffb84d, true);
        title.setGravity(Gravity.CENTER);
        content.addView(title, below(activity, 10));
        TextView subtitle = text(activity, "Stock and crypto tracking: portfolio, price alerts, "
                + "trade journal and simulator, all in one place.", 15, R.color.pf_ffffff, false);
        subtitle.setGravity(Gravity.CENTER);
        content.addView(subtitle, below(activity, 6));

        View[] cards = {
                feature(activity, R.drawable.ic_nav_watchlist, "Watchlist",
                        "Follow the stocks you care about and see live prices at a glance."),
                feature(activity, R.drawable.baseline_notifications_24, "Price alerts",
                        "Set a target and get notified when the stock reaches it. "
                                + "No need to check the screen every hour."),
                feature(activity, R.drawable.ic_nav_portfolio, "Portfolio and trade journal",
                        "Your whole portfolio in one place, and a journal that shows "
                                + "what really worked in your trades."),
                feature(activity, R.drawable.ic_nav_simulator, "Simulator",
                        "Practice trading with virtual money, with no risk.")
        };
        // Two in a row only where each card still has room for its text.
        android.content.res.Configuration config = activity.getResources().getConfiguration();
        int columns = config.screenWidthDp / Math.max(1f, config.fontScale) >= 380 ? 2 : 1;
        for (int i = 0; i < cards.length; i += columns) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < columns; c++) {
                // Right to left reading order in Hebrew.
                int index = i + (AppLanguage.isHebrew() ? columns - 1 - c : c);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (c > 0) p.leftMargin = dp(activity, 10);
                row.addView(cards[index], p);
            }
            LinearLayout.LayoutParams rowParams = below(activity, i == 0 ? 18 : 10);
            rowParams.width = Math.min(activity.getResources().getDisplayMetrics().widthPixels
                    - 2 * side, dp(activity, 640));
            content.addView(row, rowParams);
        }

        LinearLayout actions = column(activity);
        actions.setPadding(side, dp(activity, 8), side, dp(activity, 10));
        MaterialButton start = primaryButton(activity, "Let's start");
        start.setOnClickListener(v -> {
            // Saved as skipped first: closing the app in the middle never brings the tour back.
            save(activity, SKIPPED);
            new Tour(activity, 0).show();
        });
        actions.addView(start, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView skip = text(activity, "Skip, I'll explore on my own", 15, R.color.pf_8d9aae, false);
        skip.setGravity(Gravity.CENTER);
        skip.setMinHeight(dp(activity, 48));
        makeButton(skip);
        Runnable skipAll = () -> {
            save(activity, SKIPPED);
            finish(activity);
        };
        skip.setOnClickListener(v -> skipAll.run());
        actions.addView(skip);
        TextView small = text(activity, "The simulator uses virtual money. "
                + "Nothing in this app is investment advice.", 12, R.color.pf_8d9aae, false);
        small.setGravity(Gravity.CENTER);
        actions.addView(small);
        page.addView(actions);

        overlay.addView(page);
        attach(activity, overlay, skipAll);
    }

    /** The language is picked here, so the very first screen is already readable. */
    private static View languageRow(MainActivity activity) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER);
        for (boolean hebrew : new boolean[]{false, true}) {
            boolean selected = hebrew == AppLanguage.isHebrew();
            TextView option = text(activity, hebrew ? "עברית" : "English", 14,
                    selected ? R.color.pf_ffb84d : R.color.pf_8d9aae, selected);
            option.setGravity(Gravity.CENTER);
            option.setMinHeight(dp(activity, 48));
            option.setMinWidth(dp(activity, 84));
            option.setSelected(selected);
            makeButton(option);
            option.setOnClickListener(v -> {
                if (hebrew == AppLanguage.isHebrew()) return;
                AppLanguage.set(activity.getApplicationContext(), hebrew);
                activity.recreate();
            });
            row.addView(option);
        }
        return row;
    }

    private static View feature(Context context, int icon, String title, String line) {
        LinearLayout card = column(context);
        int pad = dp(context, 14);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(rounded(context, R.color.pf_0b0f16, R.color.pf_1e2a3a, 18));
        ImageView image = new ImageView(context);
        image.setImageResource(icon);
        image.setColorFilter(context.getColor(R.color.pf_ffb84d));
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(
                dp(context, 26), dp(context, 26));
        iconParams.gravity = AppLanguage.isHebrew() ? Gravity.RIGHT : Gravity.LEFT;
        card.addView(image, iconParams);
        card.addView(text(context, title, 16, R.color.pf_ffffff, true), below(context, 6));
        card.addView(text(context, line, 13, R.color.pf_8d9aae, false), below(context, 2));
        return card;
    }

    // ---- shared pieces -------------------------------------------------------------------------

    static void attach(MainActivity activity, View overlay, Runnable onBack) {
        remove();
        ViewGroup host = activity.findViewById(android.R.id.content);
        View main = activity.findViewById(R.id.main);
        if (main != null && !(overlay instanceof Spotlight)) {
            overlay.setPadding(main.getPaddingLeft(), main.getPaddingTop(),
                    main.getPaddingRight(), main.getPaddingBottom());
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(overlay, (v, insets) -> {
                androidx.core.graphics.Insets bars = insets.getInsets(
                        androidx.core.view.WindowInsetsCompat.Type.systemBars());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }
        overlay.setElevation(dp(activity, 32));
        host.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        current = overlay;
        // The page underneath must not be reachable by a screen reader or keyboard.
        if (main != null) main.setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        OnBackPressedCallback back = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                onBack.run();
            }
        };
        activity.getOnBackPressedDispatcher().addCallback(activity, back);
        overlay.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { }
            @Override public void onViewDetachedFromWindow(View v) { back.remove(); }
        });
        if (ScreenTransitions.enabled()) {
            overlay.setAlpha(0f);
            overlay.animate().alpha(1f).setDuration(200).start();
        }
    }

    static boolean isCurrent(View overlay) {
        return current == overlay;
    }

    static void remove() {
        View view = current;
        current = null;
        if (view == null || !(view.getParent() instanceof ViewGroup)) return;
        view.animate().cancel();
        View main = view.getRootView().findViewById(R.id.main);
        if (main != null) main.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        ((ViewGroup) view.getParent()).removeView(view);
    }

    private static void finish(MainActivity activity) {
        remove();
        activity.onOnboardingFinished();
    }

    static LinearLayout column(Context context) {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    static LinearLayout.LayoutParams below(Context context, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(context, top);
        return p;
    }

    static TextView text(Context context, String value, int sp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(AppLanguage.tr(value));
        view.setTextSize(sp);
        view.setTextColor(context.getColor(color));
        view.setLineSpacing(0f, 1.12f);
        if (AppLanguage.isHebrew()) {
            view.setTextDirection(View.TEXT_DIRECTION_RTL);
            view.setGravity(Gravity.RIGHT);
        }
        if (bold) view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        return view;
    }

    static MaterialButton primaryButton(Context context, String label) {
        MaterialButton button = new MaterialButton(context);
        button.setText(AppLanguage.tr(label));
        button.setAllCaps(false);
        button.setTextSize(16);
        button.setMinHeight(dp(context, 48));
        button.setCornerRadius(dp(context, 16));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                context.getColor(R.color.watchlist_gold)));
        button.setTextColor(context.getColor(R.color.watchlist_add_icon));
        return button;
    }

    static void makeButton(TextView view) {
        view.setClickable(true);
        view.setFocusable(true);
        android.util.TypedValue ripple = new android.util.TypedValue();
        view.getContext().getTheme().resolveAttribute(
                android.R.attr.selectableItemBackground, ripple, true);
        view.setBackgroundResource(ripple.resourceId);
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
    }

    static android.graphics.drawable.GradientDrawable rounded(Context context, int fill,
                                                              int stroke, int radius) {
        android.graphics.drawable.GradientDrawable shape =
                new android.graphics.drawable.GradientDrawable();
        shape.setColor(context.getColor(fill));
        shape.setCornerRadius(dp(context, radius));
        shape.setStroke(Math.max(1, dp(context, 1)), context.getColor(stroke));
        return shape;
    }

    static int dp(Context context, float value) {
        return Ui.dp(context, value);
    }

    // ---- tour ----------------------------------------------------------------------------------

    static final String[] STEP_TEXTS = {
            "This is where you add a stock to your watchlist. "
                    + "Search a name or a symbol, for example AAPL.",
            "Tapping a stock opens its live chart, with drawing tools and indicators.",
            "Price alerts are set here, in the chart menu. "
                    + "When the stock reaches your target, you get a notification.",
            "This is your portfolio: stocks, crypto and funds in one place, "
                    + "with the total return.",
            "The trade journal keeps your trades and shows statistics: what worked and "
                    + "what didn't. You can also import from CSV.",
            "In the simulator you practice with virtual money. "
                    + "A first mistake doesn't have to cost real money."
    };

    /** Walks through the screens, one real control at a time. */
    private static final class Tour {
        private final MainActivity activity;
        private final Spotlight overlay;
        private final TextView counter;
        private final TextView body;
        private final MaterialButton next;
        private final TextView skip;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private int step;
        private boolean watchlistHasStocks;

        Tour(MainActivity activity, int firstStep) {
            this.activity = activity;
            step = firstStep;
            LinearLayout card = column(activity);
            int pad = dp(activity, 18);
            card.setPadding(pad, dp(activity, 14), pad, dp(activity, 8));
            card.setBackground(rounded(activity, R.color.pf_0b0f16, R.color.pf_ffb84d, 20));
            card.setClickable(true);
            counter = text(activity, "", 12, R.color.pf_ffb84d, true);
            card.addView(counter, below(activity, 0));
            body = text(activity, "", 16, R.color.pf_ffffff, false);
            body.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            card.addView(body, below(activity, 4));

            LinearLayout actions = new LinearLayout(activity);
            actions.setGravity(Gravity.CENTER_VERTICAL);
            next = primaryButton(activity, "Next");
            skip = text(activity, "Skip", 15, R.color.pf_8d9aae, false);
            skip.setGravity(Gravity.CENTER);
            skip.setMinHeight(dp(activity, 48));
            skip.setMinWidth(dp(activity, 72));
            makeButton(skip);
            View gap = new View(activity);
            LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, 1, 1f);
            // "Next" sits where the reading direction ends.
            if (AppLanguage.isHebrew()) {
                actions.addView(next);
                actions.addView(gap, wide);
                actions.addView(skip);
            } else {
                actions.addView(skip);
                actions.addView(gap, wide);
                actions.addView(next);
            }
            card.addView(actions, below(activity, 6));

            overlay = new Spotlight(activity, card);
            next.setOnClickListener(v -> go(step + 1));
            skip.setOnClickListener(v -> end(false));
        }

        void show() {
            attach(activity, overlay, () -> end(false));
            go(step);
        }

        private boolean alive() {
            return current == overlay && !activity.isDestroyed();
        }

        private void go(int target) {
            if (!alive()) return;
            handler.removeCallbacksAndMessages(null);
            if (target >= STEP_TEXTS.length) {
                end(true);
                return;
            }
            step = target;
            overlay.setTag(step);
            overlay.waiting();
            next.setEnabled(false);
            openScreen();
            handler.post(() -> find(System.currentTimeMillis() + ANCHOR_WAIT_MS));
        }

        private void openScreen() {
            switch (step) {
                case 0: activity.openTab(R.id.nav_watchlist_button); break;
                // Without a stock of their own to point at, show the chart itself.
                case 1: activity.openTab(watchlistHasStocks
                        ? R.id.nav_watchlist_button : R.id.nav_chart_button); break;
                case 2: activity.openTab(R.id.nav_chart_button); break;
                case 3: activity.openTab(R.id.nav_portfolio_button); break;
                case 4: activity.openTab(R.id.nav_trades_button); break;
                default: activity.openTab(R.id.nav_simulator_button); break;
            }
        }

        private View anchor() {
            switch (step) {
                case 0: return activity.findViewById(R.id.btnToggleAddStock);
                case 1:
                    if (!watchlistHasStocks) return activity.findViewById(R.id.chartContainer);
                    RecyclerView list = activity.findViewById(R.id.watchlistRecyclerView);
                    return list == null ? null : list.getChildAt(0);
                case 2: return activity.findViewById(R.id.btnChartMenu);
                case 3: return activity.findViewById(R.id.portfolioHeroCard);
                case 4: return activity.findViewById(R.id.btnJournal);
                default: return activity.findViewById(R.id.simTicker);
            }
        }

        private void find(long until) {
            if (!alive()) return;
            View anchor = anchor();
            if (anchor != null && anchor.isShown() && anchor.getWidth() > 0
                    && anchor.getHeight() > 0) {
                anchor.requestRectangleOnScreen(
                        new Rect(0, 0, anchor.getWidth(), anchor.getHeight()), true);
                if (anchor.getGlobalVisibleRect(new Rect())) {
                    // The screen may still be fading in; let it settle first.
                    handler.postDelayed(this::point, 120);
                    return;
                }
            }
            if (System.currentTimeMillis() > until) {
                go(step + 1); // never point at nothing
                return;
            }
            handler.postDelayed(() -> find(until), 80);
        }

        private void point() {
            if (!alive()) return;
            if (step == 0) {
                RecyclerView list = activity.findViewById(R.id.watchlistRecyclerView);
                watchlistHasStocks = list != null && list.getAdapter() != null
                        && list.getAdapter().getItemCount() > 0;
            }
            boolean last = step == STEP_TEXTS.length - 1;
            counter.setText((step + 1) + "/" + STEP_TEXTS.length);
            counter.setContentDescription(AppLanguage.isHebrew()
                    ? "שלב " + (step + 1) + " מתוך " + STEP_TEXTS.length
                    : "Step " + (step + 1) + " of " + STEP_TEXTS.length);
            body.setText(AppLanguage.tr(STEP_TEXTS[step]));
            next.setText(AppLanguage.tr(last ? "Done" : "Next"));
            next.setEnabled(true);
            skip.setVisibility(last ? View.INVISIBLE : View.VISIBLE);
            overlay.pointAt(this::anchor);
        }

        private void end(boolean completed) {
            if (!alive()) return;
            handler.removeCallbacksAndMessages(null);
            save(activity, completed ? COMPLETED : SKIPPED);
            if (completed) {
                if (watchlistHasStocks) activity.openStartPage();
                else activity.openTab(R.id.nav_watchlist_button);
            }
            finish(activity);
        }
    }

    interface Anchor {
        View find();
    }

    /** Dims the screen, leaves a hole around one control and keeps the text card beside it. */
    static final class Spotlight extends FrameLayout {
        private final Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF hole = new RectF();
        private final View card;
        private Anchor anchor;

        /** The control can still move (a list loading, a rotation), so the hole follows it. */
        private final Runnable follow = new Runnable() {
            @Override
            public void run() {
                if (anchor == null || !isAttachedToWindow()) return;
                place();
                postDelayed(this, 200);
            }
        };

        Spotlight(Activity activity, View card) {
            super(activity);
            this.card = card;
            setClickable(true);
            setWillNotDraw(false);
            setLayerType(LAYER_TYPE_HARDWARE, null);
            clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(dp(activity, 3));
            ring.setColor(activity.getColor(R.color.pf_ffb84d));
            addView(card, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            card.setVisibility(INVISIBLE);
        }

        void waiting() {
            anchor = null;
            play(null);
            hole.setEmpty();
            removeCallbacks(follow);
            invalidate();
        }

        void pointAt(Anchor target) {
            anchor = target;
            card.setVisibility(VISIBLE);
            removeCallbacks(follow);
            post(follow);
        }

        void pointAt(Anchor target, FeatureDemo.Gesture gesture) {
            if (gesture == null) hole.setEmpty();
            play(gesture);
            pointAt(target);
        }

        private FeatureDemo.Gesture gesture;
        private float phase = 0.35f;
        private android.animation.ValueAnimator player;
        private final Paint finger = new Paint(Paint.ANTI_ALIAS_FLAG);

        /** Repeats the gesture on the control; a still finger when motion is turned off. */
        private void play(FeatureDemo.Gesture next) {
            if (player != null) player.cancel();
            player = null;
            gesture = next;
            phase = 0.35f;
            invalidate();
            if (next == null || next == FeatureDemo.Gesture.LOOK || !ScreenTransitions.enabled()) return;
            player = android.animation.ValueAnimator.ofFloat(0f, 1f);
            player.setDuration(1700);
            player.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            player.setInterpolator(null);
            player.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
            player.start();
        }

        private void drawFinger(Canvas canvas) {
            if (gesture == null || gesture == FeatureDemo.Gesture.LOOK) return;
            float x = hole.centerX();
            // On something tall the text card covers the lower part.
            float y = Math.min(hole.centerY(), hole.top + dp(getContext(), 130));
            float reach = 0;
            float press = 0; // 0 = lifted, 1 = touching
            float ripple = -1;
            switch (gesture) {
                case TAP:
                    press = phase > 0.3f && phase < 0.5f ? 1 : 0;
                    ripple = phase >= 0.35f ? (phase - 0.35f) / 0.5f : -1;
                    break;
                case DOUBLE_TAP:
                    press = phase > 0.25f && phase < 0.35f || phase > 0.45f && phase < 0.55f ? 1 : 0;
                    ripple = phase >= 0.5f ? (phase - 0.5f) / 0.4f
                            : phase >= 0.3f ? (phase - 0.3f) / 0.4f : -1;
                    break;
                case LONG_PRESS:
                    press = phase > 0.15f && phase < 0.85f ? 1 : 0;
                    ripple = press > 0 ? (phase - 0.15f) / 0.7f : -1;
                    break;
                default:
                    press = 1;
                    reach = Math.min(gesture == FeatureDemo.Gesture.DRAG_ACROSS
                            ? hole.width() * 0.3f : dp(getContext(), 60),
                            dp(getContext(), 110));
            }
            float way = (float) (0.5 - 0.5 * Math.cos(Math.PI * Math.min(1f, phase * 1.25f)));
            if (gesture == FeatureDemo.Gesture.DRAG_ACROSS) {
                x += reach * (2 * way - 1);
                y -= reach * 0.4f * (2 * way - 1);
            } else if (gesture == FeatureDemo.Gesture.PULL_DOWN) {
                y = hole.top + dp(getContext(), 20) + reach * way;
            } else if (gesture == FeatureDemo.Gesture.DRAG_UP_DOWN) {
                y = hole.centerY() + reach * 0.6f * (float) Math.sin(2 * Math.PI * phase);
            }
            if (ripple >= 0 && ripple <= 1) {
                finger.setStyle(Paint.Style.STROKE);
                finger.setStrokeWidth(dp(getContext(), 3));
                finger.setColor(0x22D3EE | (int) (230 * (1 - ripple)) << 24);
                canvas.drawCircle(x, y, dp(getContext(), 14 + 26 * ripple), finger);
            }
            finger.setStyle(Paint.Style.FILL);
            finger.setColor(press > 0 ? 0xE622D3EE : 0x9922D3EE);
            canvas.drawCircle(x, y, dp(getContext(), press > 0 ? 12 : 15), finger);
            finger.setStyle(Paint.Style.STROKE);
            finger.setStrokeWidth(dp(getContext(), 2));
            finger.setColor(0xFFFFFFFF);
            canvas.drawCircle(x, y, dp(getContext(), press > 0 ? 12 : 15), finger);
        }

        private void place() {
            View target = anchor.find();
            Rect visible = new Rect();
            if (target == null || !target.isShown() || !target.getGlobalVisibleRect(visible)) return;
            int[] mine = new int[2];
            getLocationInWindow(mine);
            visible.offset(-mine[0], -mine[1]);
            float grow = dp(getContext(), 6);
            RectF next = new RectF(visible.left - grow, visible.top - grow,
                    visible.right + grow, visible.bottom + grow);
            float edge = dp(getContext(), 3);
            next.intersect(edge, edge, getWidth() - edge, getHeight() - edge);

            int side = dp(getContext(), 16);
            int width = Math.min(getWidth() - 2 * side, dp(getContext(), 520));
            card.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int height = card.getMeasuredHeight();
            View main = getRootView().findViewById(R.id.main);
            int topLimit = (main == null ? 0 : main.getPaddingTop()) + side / 2;
            int bottomLimit = getHeight() - (main == null ? 0 : main.getPaddingBottom()) - side / 2;
            int gap = dp(getContext(), 14);
            int top;
            if (next.bottom + gap + height <= bottomLimit) top = Math.round(next.bottom) + gap;
            else if (next.top - gap - height >= topLimit) top = Math.round(next.top) - gap - height;
            else top = bottomLimit - height; // a control as tall as the screen: over its lower part

            LayoutParams p = (LayoutParams) card.getLayoutParams();
            int left = (getWidth() - width) / 2;
            if (p.width != width || p.topMargin != top || p.leftMargin != left) {
                p.width = width;
                p.gravity = Gravity.TOP | Gravity.LEFT;
                p.leftMargin = left;
                p.topMargin = Math.max(topLimit, top);
                card.setLayoutParams(p);
            }
            if (!next.equals(hole)) {
                hole.set(next);
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(0xB3000000);
            if (hole.isEmpty()) return;
            float radius = dp(getContext(), 16);
            canvas.drawRoundRect(hole, radius, radius, clear);
            canvas.drawRoundRect(hole, radius, radius, ring);
            drawFinger(canvas);
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(follow);
            if (player != null) player.cancel();
            super.onDetachedFromWindow();
        }
    }
}
