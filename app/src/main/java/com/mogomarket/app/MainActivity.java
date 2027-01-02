package com.mogomarket.app;

import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    public static final String PREFS_NAME         = "app_prefs";
    public static final String KEY_THEME          = "dark_mode";
    public static final String KEY_LAST_SYMBOL    = "last_chart_symbol";
    public static final String KEY_DEFAULT_SYMBOL = "default_chart_symbol";
    public static final String KEY_START_PAGE     = "start_page_nav_id";

    private static final int RC_NOTIF = 1002;

    private NavController navController;
    private boolean newUser;
    private com.google.firebase.auth.FirebaseAuth.AuthStateListener emailIndexListener;

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        DidYouKnow.onScreenTouch(ev);
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // הגדרת מצב כהה/בהיר לפני יצירת ה-Activity
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean isDarkMode = prefs.getBoolean(KEY_THEME, true);
        AppCompatDelegate.setDefaultNightMode(
                isDarkMode ? AppCompatDelegate.MODE_NIGHT_YES
                        : AppCompatDelegate.MODE_NIGHT_NO);

        newUser = Onboarding.isNewUser(this);
        String phoneLanguage = java.util.Locale.getDefault().getLanguage();
        if (newUser && !prefs.contains(AppLanguage.KEY)
                && ("he".equals(phoneLanguage) || "iw".equals(phoneLanguage))) {
            // A phone in Hebrew meets the app in Hebrew; the welcome screen can switch it.
            AppLanguage.set(getApplicationContext(), true);
        }

        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(systemBars.left, systemBars.top,
                    systemBars.right, systemBars.bottom);
            return insets;
        });

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        // Runs now and again whenever someone signs in, so a user who logs in during this
        // session can be found by email right away (trade sharing needs it).
        emailIndexListener = auth -> {
            PortfolioFragment.registerEmailIndex();
            // Price alerts that fire while the app is closed need the server to know them.
            ServerAlerts.onAuthChanged(getApplicationContext());
        };
        com.google.firebase.auth.FirebaseAuth.getInstance().addAuthStateListener(emailIndexListener);

        // NavHost + NavController
        NavHostFragment navHostFragment =
                (NavHostFragment) getSupportFragmentManager()
                        .findFragmentById(R.id.nav_host);

        if (navHostFragment == null) {
            throw new IllegalStateException("NavHostFragment with id nav_host not found");
        }

        navController = navHostFragment.getNavController();

        setupNavigationDock();
        PageMotion.install(getSupportFragmentManager(), savedInstanceState != null);

        // The chosen start page becomes the graph's real start destination, so the dock's
        // popUpTo(startDestination) logic never sends the user back to the wrong screen.
        int startPageId = StartPage.read(prefs);
        androidx.navigation.NavGraph graph = navController.getNavInflater()
                .inflate(R.navigation.nav_graph);
        if (graph.findNode(startPageId) == null) {
            startPageId = R.id.nav_chart;
        }
        graph.setStartDestination(startPageId);
        navController.setGraph(graph, null);

        if (Onboarding.resumeIfNeeded(this)) {
            newUser = false;
        } else if (newUser) {
            Onboarding.startForNewUser(this, this::onOnboardingFinished);
        } else {
            requestNotificationPermission();
            if (savedInstanceState == null) DidYouKnow.showOnLaunch(this);
        }

        // שירותי רקע קיימים
        if (prefs.getBoolean(DailySummaryEmailService.KEY_ENABLED, false)) {
            DailySummaryEmailService.scheduleDailySummary(this);
        }
        if (prefs.getBoolean(DailySummaryEmailService.KEY_WEEKLY_ENABLED, false)) {
            DailySummaryEmailService.scheduleWeeklySummary(this);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        // Nothing may cover the welcome screen on the very first launch.
        if (newUser || Onboarding.isShowing()) return;
        DailySummaryInAppPresenter.showIfDue(this);
        AppUpdateNotice.check(this);
    }

    private void setupNavigationDock() {
        int[] buttonIds = {
                R.id.nav_chart_button,
                R.id.nav_portfolio_button,
                R.id.nav_watchlist_button,
                R.id.nav_trades_button,
                R.id.nav_simulator_button,
                R.id.nav_settings_button
        };
        int[] destinationIds = {
                R.id.nav_chart,
                R.id.nav_portfolio,
                R.id.nav_stocks,
                R.id.nav_closed_trades,
                R.id.nav_simulator,
                R.id.nav_settings
        };
        LinearLayout[] buttons = new LinearLayout[buttonIds.length];
        for (int i = 0; i < buttonIds.length; i++) {
            buttons[i] = findViewById(buttonIds[i]);
            final int destinationId = destinationIds[i];
            buttons[i].setOnClickListener(view -> {
                NavOptions.Builder options = new NavOptions.Builder()
                        .setLaunchSingleTop(true)
                        .setRestoreState(true)
                        .setPopUpTo(navController.getGraph().getStartDestinationId(), false, true);
                ScreenTransitions.tab(options);
                NavOptions built = options.build();
                navController.navigate(destinationId, null, built);
            });
        }

        setupDockReordering(buttons);

        navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
            for (int i = 0; i < buttons.length; i++) {
                boolean selected = destination.getId() == destinationIds[i];
                buttons[i].setSelected(selected);
                buttons[i].getChildAt(1).setVisibility(
                        dockLabelsFit ? View.VISIBLE : View.GONE);
                float scale = 1f; // no enlargement: the selection must stay inside the dock
                buttons[i].animate()
                        .scaleX(scale)
                        .scaleY(scale)
                        .setDuration(160)
                        .start();
            }
        });
    }

    private static final String KEY_DOCK_ORDER = "dock_order";

    /** Lets the user long-press a dock icon and drag it to a new place; the order is saved. */
    private void setupDockReordering(View[] buttons) {
        LinearLayout row = findViewById(R.id.navigation_dock_row);
        if (row == null) return;
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        // Restore the saved order.
        String saved = prefs.getString(KEY_DOCK_ORDER, "");
        if (!saved.isEmpty()) {
            String[] parts = saved.split(",");
            if (parts.length == buttons.length) {
                boolean[] used = new boolean[buttons.length];
                List<View> ordered = new ArrayList<>();
                for (String part : parts) {
                    try {
                        int index = Integer.parseInt(part.trim());
                        if (index >= 0 && index < buttons.length && !used[index]) {
                            used[index] = true;
                            ordered.add(buttons[index]);
                        }
                    } catch (NumberFormatException ignored) { }
                }
                if (ordered.size() == buttons.length) {
                    row.removeAllViews();
                    for (View v : ordered) {
                        row.addView(v);
                    }
                }
            }
        }
        updateDockEdgeBackgrounds(row);
        layoutDock();

        final float[] dragState = new float[3]; // startRawX, grabOffset (px from item left), active
        for (View button : buttons) {
            button.setOnLongClickListener(view -> {
                int[] rowLocation = new int[2];
                row.getLocationOnScreen(rowLocation);
                dragState[1] = dragState[0] - rowLocation[0] - view.getLeft();
                dragState[2] = 1f;
                view.setPressed(false);
                view.setElevation(24f);
                view.animate().scaleX(1.12f).scaleY(1.12f).setDuration(120).start();
                view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                row.requestDisallowInterceptTouchEvent(true);
                return true;
            });
            button.setOnTouchListener((view, event) -> {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    dragState[0] = event.getRawX();
                    dragState[2] = 0f;
                    return false;
                }
                if (dragState[2] != 1f) return false;
                if (action == MotionEvent.ACTION_MOVE) {
                    int count = row.getChildCount();
                    float itemWidth = (float) row.getWidth() / count;
                    int[] rowLocation = new int[2];
                    row.getLocationOnScreen(rowLocation);
                    float desiredLeft = event.getRawX() - rowLocation[0] - dragState[1];
                    desiredLeft = Math.max(0f, Math.min(desiredLeft, row.getWidth() - itemWidth));
                    int target = Math.max(0, Math.min(count - 1,
                            Math.round(desiredLeft / itemWidth)));
                    int current = row.indexOfChild(view);
                    if (target != current) {
                        row.removeView(view);
                        row.addView(view, target);
                        updateDockEdgeBackgrounds(row);
                        current = target;
                    }
                    view.setTranslationX(desiredLeft - current * itemWidth);
                    return true;
                }
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    dragState[2] = 0f;
                    view.animate().translationX(0f).scaleX(1f).scaleY(1f).setDuration(160)
                            .withEndAction(() -> view.setElevation(0f)).start();
                    StringBuilder order = new StringBuilder();
                    for (int i = 0; i < row.getChildCount(); i++) {
                        for (int b = 0; b < buttons.length; b++) {
                            if (buttons[b] == row.getChildAt(i)) {
                                if (order.length() > 0) order.append(',');
                                order.append(b);
                            }
                        }
                    }
                    prefs.edit().putString(KEY_DOCK_ORDER, order.toString()).apply();
                    return true;
                }
                return true;
            });
        }
    }

    /** False when a name has no room (narrow window, large font): icons only, never half a word. */
    private boolean dockLabelsFit = true;

    /**
     * Fits the bottom bar to the window: at most {@link Ui#MAX_DIALOG_DP} wide and centered on a
     * tablet, narrower margins on a small phone, and lower on a phone lying on its side.
     */
    private void layoutDock() {
        LinearLayout row = findViewById(R.id.navigation_dock_row);
        View background = findViewById(R.id.navigation_dock_background);
        if (row == null || background == null) return;
        android.content.res.Configuration config = getResources().getConfiguration();
        int side = Ui.sideMarginDp(config.screenWidthDp, Ui.MAX_DIALOG_DP,
                config.screenWidthDp < 360 ? 12 : 24);
        boolean low = config.screenHeightDp < 480;
        int bar = low ? 52 : 64;
        ((View) row.getParent()).getLayoutParams().height = Ui.dp(this, low ? 58 : 84);
        for (View view : new View[]{row, background}) {
            android.view.ViewGroup.MarginLayoutParams p =
                    (android.view.ViewGroup.MarginLayoutParams) view.getLayoutParams();
            p.leftMargin = p.rightMargin = Ui.dp(this, side);
            p.height = Ui.dp(this, bar);
            view.setLayoutParams(p);
        }
        int itemWidth = Ui.dp(this, config.screenWidthDp - 2 * side) / row.getChildCount();
        // 8dp stay free for the frame of the open page; a name may shrink a little before it goes.
        int room = itemWidth - Ui.dp(this, 8);
        float textPx = android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP, 10, getResources().getDisplayMetrics());
        float widest = 0, longest = 0;
        for (int i = 0; i < row.getChildCount(); i++) {
            LinearLayout item = (LinearLayout) row.getChildAt(i);
            item.getLayoutParams().height = Ui.dp(this, bar);
            android.widget.TextView label = (android.widget.TextView) item.getChildAt(1);
            label.setMaxLines(2);
            label.setGravity(android.view.Gravity.CENTER);
            android.text.TextPaint paint = new android.text.TextPaint(label.getPaint());
            paint.setTextSize(textPx);
            longest = Math.max(longest, paint.measureText(AppLanguage.tr(label.getText().toString())));
            for (String word : AppLanguage.tr(label.getText().toString()).split(" ")) {
                widest = Math.max(widest, paint.measureText(word));
            }
        }
        // A second line pushes the icon to the edge of the bar, so whole names come first.
        boolean oneLine = room / Math.max(1f, longest) >= 0.85f;
        float shrink = Math.min(1f, room / Math.max(1f, oneLine ? longest : widest));
        dockLabelsFit = shrink >= 0.85f && textPx * 2.6f < Ui.dp(this, bar - 34);
        for (int i = 0; i < row.getChildCount(); i++) {
            LinearLayout item = (LinearLayout) row.getChildAt(i);
            android.widget.TextView label = (android.widget.TextView) item.getChildAt(1);
            label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, textPx * shrink);
            label.setMaxLines(oneLine ? 1 : 2);
            label.setVisibility(dockLabelsFit ? View.VISIBLE : View.GONE);
        }
        row.requestLayout();
    }

    @Override
    public void onConfigurationChanged(@androidx.annotation.NonNull
                                       android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        layoutDock();
    }

    /** The outer items follow the rounded ends of the dock so the selection never leaves it. */
    private void updateDockEdgeBackgrounds(LinearLayout row) {
        int count = row.getChildCount();
        for (int i = 0; i < count; i++) {
            int background = i == 0 ? R.drawable.bg_nav_dock_item_left
                    : i == count - 1 ? R.drawable.bg_nav_dock_item_right
                    : R.drawable.bg_nav_dock_item;
            row.getChildAt(i).setBackgroundResource(background);
        }
    }

    /** Opens a page exactly as a tap on its button in the bottom bar does. */
    void openTab(int buttonId) {
        View button = findViewById(buttonId);
        if (button != null && !button.isSelected()) button.performClick();
    }

    void openStartPage() {
        navController.popBackStack(navController.getGraph().getStartDestinationId(), false);
    }

    /** The first launch is over: now the things that waited for it may appear. */
    void onOnboardingFinished() {
        newUser = false;
        requestNotificationPermission();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED) {

                ActivityCompat.requestPermissions(
                        this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        RC_NOTIF
                );
            }
        }
    }

    /**
     * מעבר לגרף עם סימבול מסוים.
     * מעדכן גם SharedViewModel וגם SharedPreferences.
     */
    public void showChartWithSymbol(String symbol) {
        if (symbol == null || symbol.trim().isEmpty()) return;

        String cleanSymbol = symbol.trim().toUpperCase();

        // שמירה ב-SharedPreferences (לשימוש עתידי)
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putString(KEY_LAST_SYMBOL, cleanSymbol)
                .apply();

        // SharedViewModel משותף
        SharedViewModel vm = new ViewModelProvider(this)
                .get(SharedViewModel.class);
        vm.setSelectedSymbol(cleanSymbol);

        // ניווט למסך הגרף
        if (navController != null) {
            navController.navigate(R.id.nav_chart, null, ScreenTransitions.tab(new NavOptions.Builder()).build());
        }
    }

    /**
     * פתיחת מחשבון PnL כ-screen בתוך ה-NavGraph.
     */
    public void openPnlCalculator() {
        if (navController != null) {
            navController.navigate(R.id.pnlCalculatorFragment, null, ScreenTransitions.forward());
        }
    }

    /**
     * פתיחת Settings דרך ה-NavController.
     */
    public void openSettings() {
        if (navController != null) {
            navController.navigate(R.id.nav_settings, null, ScreenTransitions.tab(new NavOptions.Builder()).build());
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Onboarding.onActivityDestroyed(isChangingConfigurations());
        if (emailIndexListener != null) {
            com.google.firebase.auth.FirebaseAuth.getInstance().removeAuthStateListener(emailIndexListener);
        }
        // אפס את ה-session symbol כדי שפתיחה הבאה תתחיל מ-fixed
        SharedViewModel vm = new ViewModelProvider(this).get(SharedViewModel.class);
        vm.clearSessionSymbol();
    }

    public void applyThemeToAllFragments(boolean isDark) {
        // עדכן את כל ה-Fragments הקיימים
        for (Fragment f : getSupportFragmentManager().getFragments()) {
            if (f instanceof ChartFragment) {
                ((ChartFragment) f).applyThemeExternal(isDark);
            }
            // ניתן להוסיף כאן WatchlistFragment, PortfolioFragment וכו' לפי הצורך
        }

        View dockBackground = findViewById(R.id.navigation_dock_background);
        if (dockBackground != null) {
            dockBackground.setBackgroundResource(R.drawable.bg_liquid_glass);
        }

        // עדכן את הרקע הכללי
        View root = findViewById(android.R.id.content);
        if (root != null) root.setBackgroundColor(isDark ? 0xFF07090D : 0xFFF0F4F8);
    }

}
