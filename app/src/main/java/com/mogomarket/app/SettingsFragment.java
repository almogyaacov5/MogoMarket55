package com.mogomarket.app;

import android.app.AlertDialog;
import android.widget.EditText;
import android.app.ProgressDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.FirebaseDatabase;

import java.util.Calendar;
import java.util.Locale;

public class SettingsFragment extends Fragment {

    private String pendingExportCsv;
    private final androidx.activity.result.ActivityResultLauncher<String> exportLauncher =
            registerForActivityResult(
                    new androidx.activity.result.contract.ActivityResultContracts.CreateDocument(
                            "text/csv"),
                    uri -> {
                        if (uri == null || pendingExportCsv == null || getContext() == null) return;
                        String csv = pendingExportCsv;
                        pendingExportCsv = null;
                        String error = DataExport.write(requireContext(), uri, csv);
                        AppLanguage.toast(getContext(), error == null ? "File saved" : error,
                                Toast.LENGTH_LONG).show();
                    });

    private MaterialButton btnThemeToggle;
    private TextView tvThemeStatus;
    private static final String PREFS_NAME       = PriceAlertScheduler.PREFS_NAME;
    private static final String KEY_THEME        = "dark_mode";
    private static final String KEY_PRICE_ALERTS = PriceAlertScheduler.KEY_ENABLED;
    private static final String KEY_DAILY_EMAIL  = DailySummaryEmailService.KEY_ENABLED;
    private boolean isDark;
    private SharedPreferences prefs;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener =
            (sharedPreferences, key) -> {
                if (KEY_THEME.equals(key)) {
                    isDark = sharedPreferences.getBoolean(KEY_THEME, true);
                    updateThemeUI(isDark);
                }
            };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {

        View v = inflater.inflate(R.layout.fragment_settings, container, false);
        // ❌ הוסר: v.setBackgroundColor(...)

        prefs = requireActivity().getSharedPreferences(PREFS_NAME, 0);

        btnThemeToggle = v.findViewById(R.id.btnThemeToggle);
        tvThemeStatus  = v.findViewById(R.id.tvThemeStatus);

        isDark = prefs.getBoolean(KEY_THEME, true);
        updateThemeUI(isDark);

        if (btnThemeToggle != null) {
            btnThemeToggle.setOnClickListener(view -> {
                isDark = !isDark;
                prefs.edit().putBoolean(KEY_THEME, isDark).apply();
                AppCompatDelegate.setDefaultNightMode(
                        isDark ? AppCompatDelegate.MODE_NIGHT_YES
                                : AppCompatDelegate.MODE_NIGHT_NO);
                updateThemeUI(isDark);
                applyThemeToView(requireView(), isDark);  // ✅ צבעים בלי recreate
            });
        }

        // Screen transitions and entrance animations
        SwitchMaterial switchPriceLine = v.findViewById(R.id.switchPriceLine);
        if (switchPriceLine != null) {
            android.content.SharedPreferences appPrefs = requireContext()
                    .getSharedPreferences(MainActivity.PREFS_NAME, android.content.Context.MODE_PRIVATE);
            switchPriceLine.setChecked(appPrefs.getBoolean(ChartFragment.KEY_PRICE_LINE, true));
            switchPriceLine.setOnCheckedChangeListener((btn, isChecked) ->
                    appPrefs.edit().putBoolean(ChartFragment.KEY_PRICE_LINE, isChecked).apply());
        }
        SwitchMaterial switchTips = v.findViewById(R.id.switchTips);
        if (switchTips != null) {
            switchTips.setChecked(DidYouKnow.enabled(requireContext()));
            switchTips.setOnCheckedChangeListener((btn, isChecked) ->
                    DidYouKnow.setEnabled(requireContext(), isChecked));
        }
        SwitchMaterial switchScreenMotion = v.findViewById(R.id.switchScreenMotion);
        if (switchScreenMotion != null) {
            switchScreenMotion.setChecked(ScreenTransitions.enabled());
            switchScreenMotion.setOnCheckedChangeListener((btn, isChecked) ->
                    ScreenTransitions.setEnabled(requireContext(), isChecked));
        }

        // Watchlist navigation
        SwitchMaterial switchWatchlistNav = v.findViewById(R.id.switchWatchlistNav);
        if (switchWatchlistNav != null) {
            switchWatchlistNav.setChecked(prefs.getBoolean(WatchlistFragment.KEY_WATCHLIST_NAV, true));
            switchWatchlistNav.setOnCheckedChangeListener((btn, isChecked) ->
                    prefs.edit().putBoolean(WatchlistFragment.KEY_WATCHLIST_NAV, isChecked).apply());
        }

        // Hide keyboard on add
        SwitchMaterial switchHideKeyboard = v.findViewById(R.id.switchHideKeyboardOnAdd);
        if (switchHideKeyboard != null) {
            switchHideKeyboard.setChecked(prefs.getBoolean(WatchlistFragment.KEY_WATCHLIST_HIDE_KB, true));
            switchHideKeyboard.setOnCheckedChangeListener((btn, isChecked) ->
                    prefs.edit().putBoolean(WatchlistFragment.KEY_WATCHLIST_HIDE_KB, isChecked).apply());
        }

        // Price target alerts
        SwitchMaterial switchPriceAlerts = v.findViewById(R.id.switchPriceAlerts);
        if (switchPriceAlerts != null) {
            boolean alertsEnabled = prefs.getBoolean(KEY_PRICE_ALERTS, false);
            switchPriceAlerts.setChecked(alertsEnabled);
            if (alertsEnabled) PriceAlertScheduler.schedule(requireContext());

            switchPriceAlerts.setOnCheckedChangeListener((btn, isChecked) -> {
                prefs.edit().putBoolean(KEY_PRICE_ALERTS, isChecked).apply();
                ServerAlerts.refresh(requireContext());
                if (isChecked) {
                    PriceAlertScheduler.schedule(requireContext());
                    AppLanguage.toast(requireContext(), "Price target alerts enabled", Toast.LENGTH_SHORT).show();
                } else {
                    PriceAlertScheduler.cancel(requireContext());
                    AppLanguage.toast(requireContext(), "Price target alerts disabled", Toast.LENGTH_SHORT).show();
                }
            });
        }

        // Daily summary email
        SwitchMaterial switchDailyEmail = v.findViewById(R.id.switchDailyEmail);
        MaterialButton btnDailySummaryTime = v.findViewById(R.id.btnDailySummaryTime);
        if (btnDailySummaryTime != null) {
            updateDailySummaryTimeButton(btnDailySummaryTime);
            btnDailySummaryTime.setOnClickListener(view -> {
                int hour = prefs.getInt(DailySummaryEmailService.KEY_HOUR, 8);
                int minute = prefs.getInt(DailySummaryEmailService.KEY_MINUTE, 0);
                new TimePickerDialog(requireContext(), (picker, selectedHour, selectedMinute) -> {
                    prefs.edit()
                            .putInt(DailySummaryEmailService.KEY_HOUR, selectedHour)
                            .putInt(DailySummaryEmailService.KEY_MINUTE, selectedMinute)
                            .apply();
                    updateDailySummaryTimeButton(btnDailySummaryTime);
                    if (prefs.getBoolean(KEY_DAILY_EMAIL, false)) {
                        DailySummaryEmailService.scheduleDailySummary(requireContext());
                    }
                }, hour, minute, true).show();
            });
        }
        if (switchDailyEmail != null) {
            boolean dailyEnabled = prefs.getBoolean(KEY_DAILY_EMAIL, false);
            switchDailyEmail.setChecked(dailyEnabled);
            if (dailyEnabled) DailySummaryEmailService.scheduleDailySummary(requireContext());

            switchDailyEmail.setOnCheckedChangeListener((btn, isChecked) -> {
                prefs.edit().putBoolean(KEY_DAILY_EMAIL, isChecked).apply();
                if (isChecked) {
                    DailySummaryEmailService.scheduleDailySummary(requireContext());
                    AppLanguage.toast(requireContext(),
                            "Daily summary enabled Monday through Saturday", Toast.LENGTH_LONG).show();
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        android.app.AlarmManager alarmManager =
                                requireContext().getSystemService(android.app.AlarmManager.class);
                        if (alarmManager != null && !alarmManager.canScheduleExactAlarms()) {
                            int hour = prefs.getInt(DailySummaryEmailService.KEY_HOUR, 8);
                            int minute = prefs.getInt(DailySummaryEmailService.KEY_MINUTE, 0);
                            new LAlertDialogBuilder(requireContext())
                                    .setTitle("Allow exact alarms")
                                    .setMessage(String.format(Locale.getDefault(),
                                            "Allow MogoMarket to schedule exact alarms so the email can be sent at %02d:%02d.",
                                            hour, minute))
                                    .setPositiveButton("Open settings", (dialog, which) -> {
                                        Intent settingsIntent = new Intent(
                                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                                Uri.parse("package:" + requireContext().getPackageName()));
                                        startActivity(settingsIntent);
                                    })
                                    .setNegativeButton("Not now", null)
                                    .show();
                        }
                    }
                } else {
                    DailySummaryEmailService.cancelDailySummary(requireContext());
                    AppLanguage.toast(requireContext(), "Daily summary email disabled", Toast.LENGTH_SHORT).show();
                }
            });
        }

        // Daily summary: choose content + recipient
        MaterialButton btnSummaryContent = v.findViewById(R.id.btnDailySummaryContent);
        if (btnSummaryContent != null) {
            btnSummaryContent.setOnClickListener(view -> showSummaryContentDialog());
        }
        MaterialButton btnSummaryLanguage = v.findViewById(R.id.btnDailySummaryLanguage);
        if (btnSummaryLanguage != null) {
            updateSummaryLanguageButton(btnSummaryLanguage);
            btnSummaryLanguage.setOnClickListener(view -> {
                boolean hebrew = "he".equals(
                        DailySummaryEmailService.language(prefs));
                new LAlertDialogBuilder(requireContext())
                        .setTitle("Email language")
                        .setSingleChoiceItems(new String[]{"English", "עברית"}, hebrew ? 1 : 0,
                                (dialog, which) -> {
                                    prefs.edit().putString(DailySummaryEmailService.KEY_LANGUAGE,
                                            which == 1 ? "he" : "en").apply();
                                    updateSummaryLanguageButton(btnSummaryLanguage);
                                    dialog.dismiss();
                                })
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        }
        MaterialButton btnSummaryDelivery = v.findViewById(R.id.btnDailySummaryDelivery);
        if (btnSummaryDelivery != null) {
            updateSummaryDeliveryButton(btnSummaryDelivery);
            btnSummaryDelivery.setOnClickListener(view -> {
                final String[] values = {"email", "app", "both"};
                String current = DailySummaryEmailService.delivery(prefs);
                int checked = 0;
                for (int i = 0; i < values.length; i++) if (values[i].equals(current)) checked = i;
                new LAlertDialogBuilder(requireContext())
                        .setTitle("Deliver the summary")
                        .setSingleChoiceItems(new String[]{"By email",
                                        "In the app", "Both"}, checked,
                                (dialog, which) -> {
                                    prefs.edit().putString(
                                            DailySummaryEmailService.KEY_DELIVERY,
                                            values[which]).apply();
                                    updateSummaryDeliveryButton(btnSummaryDelivery);
                                    dialog.dismiss();
                                })
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        }
        MaterialButton btnSummaryRecipient = v.findViewById(R.id.btnDailySummaryRecipient);
        if (btnSummaryRecipient != null) {
            updateSummaryRecipientButton(btnSummaryRecipient);
            btnSummaryRecipient.setOnClickListener(view ->
                    showSummaryRecipientDialog(btnSummaryRecipient));
        }

        // Button: send daily summary now
        MaterialButton btnSendEmailNow = v.findViewById(R.id.btnSendDailyEmailNow);
        if (btnSendEmailNow != null) {
            btnSendEmailNow.setOnClickListener(view -> {
                FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                if (user == null || user.isAnonymous() || user.getEmail() == null || user.getEmail().trim().isEmpty()) {
                    AppLanguage.toast(requireContext(), "No valid user email found", Toast.LENGTH_SHORT).show();
                    return;
                }
                AppLanguage.toast(requireContext(), "Sending daily summary email...", Toast.LENGTH_SHORT).show();
                DailySummaryEmailService.sendNow(requireContext(), true);
            });
        }

        setupWeeklySummarySection(v);
        setupPeriodSummaryButton(v);
        setupAppLanguageButton(v);

        setupDefaultSymbolSection(v);
        setupDefaultChartTimeframe(v);
        setupChartChangePercentage(v);
        setupStartPageSelector(v);

        // Account email
        TextView tvEmail = v.findViewById(R.id.tvUserEmail);
        if (tvEmail != null) {
            // ❌ הוסר: tvEmail.setTextColor(...)
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user != null && user.isAnonymous()) {
                tvEmail.setText("Guest");
            } else {
                tvEmail.setText(user != null && user.getEmail() != null ? user.getEmail() : "Guest");
            }

        }

        // App version
        TextView tvVersion = v.findViewById(R.id.tvAppVersion);
        if (tvVersion != null) {
            // ❌ הוסר: tvVersion.setTextColor(...)
            try {
                String ver = requireContext().getPackageManager()
                        .getPackageInfo(requireContext().getPackageName(), 0).versionName;
                tvVersion.setText("v" + ver);
            } catch (Exception e) {
                tvVersion.setText("v1.0");
            }
        }

        // Logout
        MaterialButton btnLogout = v.findViewById(R.id.btnSettingsLogout);
        if (btnLogout != null) {
            // ❌ הוסרו: setBackgroundTintList + setTextColor
            btnLogout.setOnClickListener(view -> {
                android.app.Activity activity = requireActivity();
                // This phone stops getting the user's price alerts, then the user signs out.
                ServerAlerts.unregister(activity, () -> {
                    FirebaseAuth.getInstance().signOut();
                    Intent intent = new Intent(activity, AuthLogin.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    activity.startActivity(intent);
                });
            });
        }

        // Export my data (CSV / Excel)
        MaterialButton btnExportData = v.findViewById(R.id.btnExportData);
        if (btnExportData != null) {
            btnExportData.setOnClickListener(view -> showExportDialog());
        }

        // Delete Account
        MaterialButton btnDeleteAccount = v.findViewById(R.id.btnDeleteAccount);
        if (btnDeleteAccount != null) {
            btnDeleteAccount.setOnClickListener(view -> showDeleteAccountDialog());
        }

        LinearLayout chartHost = v.findViewById(R.id.chartDesignHost);
        if (chartHost != null) DesignSettings.buildChart(requireActivity(), chartHost, index);
        LinearLayout tipDurationHost = v.findViewById(R.id.tipDurationHost);
        if (tipDurationHost != null) DesignSettings.buildTips(tipDurationHost, index);
        LinearLayout portfolioHost = v.findViewById(R.id.portfolioDesignHost);
        if (portfolioHost != null) DesignSettings.buildPortfolio(portfolioHost, index);
        registerSettingsEntries(v);
        setupAccordion(v);
        setupSearch(v);

        scrollView = v instanceof android.widget.ScrollView ? (android.widget.ScrollView) v : null;
        SettingsLinks.settingsListener = () -> {
            String key = SettingsLinks.takeFocus();
            if (key != null) focusKey(key);
        };
        if (SettingsLinks.pendingFocus != null) {
            final Runnable listener = SettingsLinks.settingsListener;
            v.postDelayed(listener, 450);
        }
        return v;
    }

    @Override
    public void onDestroyView() {
        SettingsLinks.settingsListener = null;
        scrollView = null;
        accordionOpeners.clear();
        index.clear();
        super.onDestroyView();
    }

    // ─── Finding a setting: the search, and the links that open one ─────────────

    private final java.util.List<SettingsEntry> index = new java.util.ArrayList<>();
    private final java.util.Map<View, Runnable> accordionOpeners = new java.util.HashMap<>();
    private android.widget.ScrollView scrollView;

    private void entry(String key, String title, String where, String keywords, View target) {
        if (target == null) return;
        index.add(new SettingsEntry(key, title, where, keywords, target, null));
    }

    private static View rowOf(View control) {
        return control == null ? null
                : control.getParent() instanceof View ? (View) control.getParent() : control;
    }

    /** The rows that are written in the layout (the others add themselves as they are built). */
    private void registerSettingsEntries(View v) {
        String general = DesignSettings.WHERE_GENERAL;
        entry("price_line", "Price line", DesignSettings.WHERE_CHART,
                "price line dashed latest price green red \u05e7\u05d5 \u05de\u05d7\u05d9\u05e8 \u05de\u05e7\u05d5\u05d5\u05e7\u05d5 \u05de\u05d7\u05d9\u05e8 \u05d0\u05d7\u05e8\u05d5\u05df",
                rowOf(v.findViewById(R.id.switchPriceLine)));
        entry("transitions", "Screen transitions", general,
                "animation animations motion transitions screen fade slide \u05d0\u05e0\u05d9\u05de\u05e6\u05d9\u05d4 \u05d0\u05e0\u05d9\u05de\u05e6\u05d9\u05d5\u05ea \u05de\u05e2\u05d1\u05e8\u05d9\u05dd \u05de\u05e1\u05db\u05d9\u05dd",
                rowOf(v.findViewById(R.id.switchScreenMotion)));
        entry("tips", "Tips on launch", general,
                "tips did you know hint popup \u05d4\u05d9\u05d3\u05e2\u05ea \u05d8\u05d9\u05e4\u05d9\u05dd",
                rowOf(v.findViewById(R.id.switchTips)));
        entry("theme", "Theme: dark or light", general,
                "theme dark light mode night day color \u05e2\u05d9\u05e6\u05d5\u05d1 \u05e2\u05e8\u05db\u05ea \u05e0\u05d5\u05e9\u05d0 \u05db\u05d4\u05d4 \u05d1\u05d4\u05d9\u05e8 \u05de\u05e6\u05d1 \u05dc\u05d9\u05dc\u05d4",
                v.findViewById(R.id.btnThemeToggle));
        entry("language", "App language", "Language",
                "language hebrew english \u05e9\u05e4\u05d4 \u05e2\u05d1\u05e8\u05d9\u05ea \u05d0\u05e0\u05d2\u05dc\u05d9\u05ea",
                v.findViewById(R.id.btnAppLanguage));
        entry("watchlist_nav", "Tap stock opens Chart tab", "Navigation",
                "watchlist tap open chart navigation \u05e8\u05e9\u05d9\u05de\u05ea \u05de\u05e2\u05e7\u05d1 \u05dc\u05d7\u05d9\u05e6\u05d4 \u05de\u05e0\u05d9\u05d4 \u05d2\u05e8\u05e3",
                rowOf(v.findViewById(R.id.switchWatchlistNav)));
        entry("hide_keyboard", "Hide keyboard after adding stock", "Navigation",
                "keyboard hide add stock watchlist \u05de\u05e7\u05dc\u05d3\u05ea \u05d4\u05e1\u05ea\u05e8\u05d4",
                rowOf(v.findViewById(R.id.switchHideKeyboardOnAdd)));
        entry("price_alerts", "Price target alerts", "Notifications and summaries",
                "alerts notification target price \u05d4\u05ea\u05e8\u05d0\u05d5\u05ea \u05d9\u05e2\u05d3 \u05de\u05d7\u05d9\u05e8",
                rowOf(v.findViewById(R.id.switchPriceAlerts)));
        entry("daily_email", "Daily summary email", "Notifications and summaries",
                "daily summary email report \u05e1\u05d9\u05db\u05d5\u05dd \u05d9\u05d5\u05de\u05d9 \u05de\u05d9\u05d9\u05dc \u05d3\u05d5\u05d7",
                rowOf(v.findViewById(R.id.switchDailyEmail)));
        entry("weekly_email", "Weekly summary email", "Notifications and summaries",
                "weekly summary email report \u05e1\u05d9\u05db\u05d5\u05dd \u05e9\u05d1\u05d5\u05e2\u05d9 \u05de\u05d9\u05d9\u05dc \u05d3\u05d5\u05d7",
                rowOf(v.findViewById(R.id.switchWeeklyEmail)));
        entry("default_symbol", "Startup symbol", "Default Symbol",
                "default symbol startup last viewed fixed \u05e1\u05d9\u05de\u05d5\u05dc \u05d1\u05e8\u05d9\u05e8\u05ea \u05de\u05d7\u05d3\u05dc \u05e4\u05ea\u05d9\u05d7\u05d4",
                rowOf(v.findViewById(R.id.btnSymbolMode)));
        entry("default_range", "Default visible range", "Default Symbol",
                "timeframe range period 1y 6m \u05d8\u05d5\u05d5\u05d7 \u05ea\u05e7\u05d5\u05e4\u05d4 \u05d1\u05e8\u05d9\u05e8\u05ea \u05de\u05d7\u05d3\u05dc",
                rowOf(v.findViewById(R.id.btnDefaultChartTimeframe)));
        entry("change_percent", "Chart change percentage", "Default Symbol",
                "change percent percentage basis daily \u05d0\u05d7\u05d5\u05d6 \u05e9\u05d9\u05e0\u05d5\u05d9",
                rowOf(v.findViewById(R.id.btnChartChangePercentage)));
        entry("start_page", "Start page", "Start Page",
                "start page open launch home first screen \u05e2\u05de\u05d5\u05d3 \u05e4\u05ea\u05d9\u05d7\u05d4 \u05de\u05e1\u05da \u05e8\u05d0\u05e9\u05d5\u05df",
                rowOf(v.findViewById(R.id.btnStartChart)));
        entry("export", "Export my data", "Account",
                "export download data csv excel \u05d9\u05d9\u05e6\u05d5\u05d0 \u05e0\u05ea\u05d5\u05e0\u05d9\u05dd \u05d4\u05d5\u05e8\u05d3\u05d4",
                v.findViewById(R.id.btnExportData));
        entry("logout", "Log out", "Account",
                "log out logout sign out account \u05d4\u05ea\u05e0\u05ea\u05e7\u05d5\u05ea \u05d9\u05e6\u05d9\u05d0\u05d4 \u05d7\u05e9\u05d1\u05d5\u05df",
                v.findViewById(R.id.btnSettingsLogout));
        entry("version", "App version", "App Info",
                "version about info update \u05d2\u05e8\u05e1\u05d4 \u05de\u05d9\u05d3\u05e2 \u05e2\u05dc",
                rowOf(v.findViewById(R.id.tvAppVersion)));
        // Section links, used by the shortcuts and the tips
        entry("hub_chart", "Chart settings", "Display & design",
                "chart display design \u05d2\u05e8\u05e3 \u05ea\u05e6\u05d5\u05d2\u05d4 \u05e2\u05d9\u05e6\u05d5\u05d1",
                v.findViewById(R.id.sectionChart));
        entry("hub_portfolio", "Portfolio settings", "Display & design",
                "portfolio display design \u05e4\u05d5\u05e8\u05d8\u05e4\u05d5\u05dc\u05d9\u05d5 \u05ea\u05e6\u05d5\u05d2\u05d4 \u05e2\u05d9\u05e6\u05d5\u05d1",
                v.findViewById(R.id.sectionPortfolio));
        entry("hub_general", "General display settings", "Display & design",
                "general theme animations tips \u05db\u05dc\u05dc\u05d9",
                v.findViewById(R.id.sectionGeneral));
        entry("design_hub", "Display & design", "Settings",
                "display design appearance look customize \u05ea\u05e6\u05d5\u05d2\u05d4 \u05e2\u05d9\u05e6\u05d5\u05d1 \u05de\u05e8\u05d0\u05d4 \u05d4\u05ea\u05d0\u05de\u05d4",
                v.findViewById(R.id.sectionChart));
    }

    private void focusKey(String key) {
        for (SettingsEntry e : index) {
            if (key.equals(e.key)) {
                focusEntry(e);
                return;
            }
        }
    }

    /** Opens the card the row is in, scrolls to the row and makes it glow for a moment. */
    private void focusEntry(SettingsEntry e) {
        hideKeyboard();
        if (e.action != null) {
            e.action.run();
            return;
        }
        final View target = e.target;
        if (target == null || scrollView == null) return;
        View card = target;
        while (card != null && !(card instanceof com.google.android.material.card.MaterialCardView)) {
            card = card.getParent() instanceof View ? (View) card.getParent() : null;
        }
        Runnable open = card == null ? null : accordionOpeners.get(card);
        if (open != null) open.run();
        scrollView.postDelayed(() -> {
            if (scrollView == null) return;
            int y = 0;
            View cur = target;
            View content = scrollView.getChildAt(0);
            while (cur != null && cur != content) {
                y += cur.getTop();
                cur = cur.getParent() instanceof View ? (View) cur.getParent() : null;
            }
            float d = getResources().getDisplayMetrics().density;
            scrollView.smoothScrollTo(0, Math.max(0, y - Math.round(110 * d)));
            glow(target);
        }, 320);
    }

    private void glow(final View target) {
        final float d = getResources().getDisplayMetrics().density;
        final android.graphics.drawable.Drawable old = target.getBackground();
        final android.graphics.drawable.GradientDrawable glow =
                new android.graphics.drawable.GradientDrawable();
        glow.setCornerRadius(12 * d);
        target.setBackground(glow);
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(2400);
        a.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            int alpha = (int) (120 * (1f - t) * (0.5 + 0.5 * Math.cos(t * Math.PI * 4)));
            glow.setColor(android.graphics.Color.argb(alpha, 34, 211, 238));
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                target.setBackground(old);
            }
        });
        a.start();
    }

    private void hideKeyboard() {
        View focus = getView();
        if (focus == null) return;
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
    }

    /** The search box at the top: type a word, in English or Hebrew, and tap what you meant. */
    private void setupSearch(View root) {
        if (!(root instanceof ViewGroup) || ((ViewGroup) root).getChildCount() == 0) return;
        View first = ((ViewGroup) root).getChildAt(0);
        if (!(first instanceof LinearLayout)) return;
        final LinearLayout page = (LinearLayout) first;
        final android.content.Context c = requireContext();
        final float d = getResources().getDisplayMetrics().density;
        final int primary = com.google.android.material.color.MaterialColors.getColor(c,
                com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.WHITE);
        final int muted = com.google.android.material.color.MaterialColors.getColor(c,
                com.google.android.material.R.attr.colorOnSurfaceVariant, android.graphics.Color.GRAY);

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(android.view.Gravity.CENTER_VERTICAL);
        box.setPadding(Math.round(14 * d), Math.round(2 * d), Math.round(10 * d), Math.round(2 * d));
        android.graphics.drawable.GradientDrawable boxBg = new android.graphics.drawable.GradientDrawable();
        boxBg.setColor(getResources().getColor(R.color.pf_0b0f16, null));
        boxBg.setCornerRadius(16 * d);
        boxBg.setStroke(Math.max(1, Math.round(d)), getResources().getColor(R.color.pf_3322d3ee, null));
        box.setBackground(boxBg);

        TextView icon = new TextView(c);
        icon.setText("\uD83D\uDD0D");
        icon.setTextSize(16f);
        box.addView(icon);

        final EditText input = new EditText(c);
        input.setHint("Search settings");
        input.setHintTextColor(muted);
        input.setTextColor(primary);
        input.setTextSize(15f);
        input.setSingleLine(true);
        input.setBackground(null);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        input.setPadding(Math.round(10 * d), Math.round(12 * d), Math.round(6 * d), Math.round(12 * d));
        box.addView(input, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final TextView clear = new TextView(c);
        clear.setText("\u2715");
        clear.setTextSize(16f);
        clear.setTextColor(muted);
        clear.setPadding(Math.round(8 * d), Math.round(8 * d), Math.round(8 * d), Math.round(8 * d));
        clear.setVisibility(View.GONE);
        box.addView(clear);

        final LinearLayout results = new LinearLayout(c);
        results.setOrientation(LinearLayout.VERTICAL);
        results.setPadding(Math.round(6 * d), Math.round(4 * d), Math.round(6 * d), Math.round(4 * d));
        android.graphics.drawable.GradientDrawable resultsBg = new android.graphics.drawable.GradientDrawable();
        resultsBg.setColor(getResources().getColor(R.color.pf_0b0f16, null));
        resultsBg.setCornerRadius(16 * d);
        resultsBg.setStroke(Math.max(1, Math.round(d)), getResources().getColor(R.color.pf_3322d3ee, null));
        results.setBackground(resultsBg);
        results.setVisibility(View.GONE);

        LinearLayout.LayoutParams boxParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        boxParams.topMargin = Math.round(14 * d);
        LinearLayout.LayoutParams resultsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        resultsParams.topMargin = Math.round(6 * d);
        page.addView(box, 2, boxParams);
        page.addView(results, 3, resultsParams);

        clear.setOnClickListener(x -> input.setText(""));
        input.setOnEditorActionListener((tv, action, event) -> {
            hideKeyboard();
            return true;
        });
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c2) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c2) {}

            @Override
            public void afterTextChanged(android.text.Editable s) {
                String query = s.toString().trim();
                clear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                results.removeAllViews();
                if (query.length() < 2) {
                    results.setVisibility(View.GONE);
                    return;
                }
                java.util.List<SettingsEntry> found = searchSettings(query);
                results.setVisibility(View.VISIBLE);
                if (found.isEmpty()) {
                    TextView none = new TextView(c);
                    none.setText(AppLanguage.tr("No setting found"));
                    none.setTextColor(muted);
                    none.setTextSize(13f);
                    none.setPadding(Math.round(10 * d), Math.round(12 * d), Math.round(10 * d), Math.round(12 * d));
                    results.addView(none);
                    return;
                }
                for (final SettingsEntry e : found) {
                    LinearLayout item = new LinearLayout(c);
                    item.setOrientation(LinearLayout.VERTICAL);
                    item.setPadding(Math.round(10 * d), Math.round(10 * d), Math.round(10 * d), Math.round(10 * d));
                    android.util.TypedValue tv = new android.util.TypedValue();
                    c.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
                    item.setBackgroundResource(tv.resourceId);
                    TextView title = new TextView(c);
                    title.setText(AppLanguage.tr(e.title));
                    title.setTextColor(primary);
                    title.setTextSize(14f);
                    title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
                    TextView where = new TextView(c);
                    where.setText(AppLanguage.tr(e.where));
                    where.setTextColor(muted);
                    where.setTextSize(11f);
                    item.addView(title);
                    item.addView(where);
                    item.setOnClickListener(x -> {
                        input.setText("");
                        focusEntry(e);
                    });
                    results.addView(item);
                }
            }
        });
    }

    /** Every word typed has to be in the name, the place or the keywords, in either language. */
    private java.util.List<SettingsEntry> searchSettings(String query) {
        String[] words = query.toLowerCase(Locale.ROOT).split("\\s+");
        java.util.List<SettingsEntry> first = new java.util.ArrayList<>();
        java.util.List<SettingsEntry> rest = new java.util.ArrayList<>();
        for (SettingsEntry e : index) {
            if (e.key.startsWith("hub_") || e.key.equals("chart_more")) continue;
            String title = (e.title + " " + AppLanguage.tr(e.title)).toLowerCase(Locale.ROOT);
            String all = title + " " + (e.where + " " + AppLanguage.tr(e.where) + " "
                    + e.keywords).toLowerCase(Locale.ROOT);
            boolean match = true;
            boolean inTitle = true;
            for (String w : words) {
                if (w.isEmpty()) continue;
                if (!all.contains(w)) { match = false; break; }
                if (!title.contains(w)) inTitle = false;
            }
            if (!match) continue;
            (inTitle ? first : rest).add(e);
        }
        first.addAll(rest);
        return first.size() > 7 ? new java.util.ArrayList<>(first.subList(0, 7)) : first;
    }

    private static final String KEY_SETTINGS_EXPANDED = "settings_expanded_cards";

    /**
     * Turns every settings card into a collapsible section (tap the title to open or close it),
     * styled like the rest of the app. All the controls inside keep their ids and behaviour.
     */
    private void setupAccordion(View root) {
        if (!(root instanceof ViewGroup) || ((ViewGroup) root).getChildCount() == 0) return;
        View first = ((ViewGroup) root).getChildAt(0);
        if (!(first instanceof LinearLayout)) return;
        final LinearLayout page = (LinearLayout) first;
        final float dp = getResources().getDisplayMetrics().density;
        final java.util.Set<String> expanded = new java.util.HashSet<>(
                prefs.getStringSet(KEY_SETTINGS_EXPANDED, new java.util.HashSet<String>()));

        int cardIndex = 0;
        for (int i = 0; i < page.getChildCount(); i++) {
            View child = page.getChildAt(i);
            if (!(child instanceof com.google.android.material.card.MaterialCardView)) continue;
            com.google.android.material.card.MaterialCardView card =
                    (com.google.android.material.card.MaterialCardView) child;
            card.setRadius(20 * dp);
            card.setCardBackgroundColor(getResources().getColor(R.color.pf_0b0f16, null));
            card.setStrokeColor(getResources().getColor(R.color.pf_3322d3ee, null));
            card.setStrokeWidth(Math.max(1, Math.round(dp)));

            if (card.getChildCount() == 0 || !(card.getChildAt(0) instanceof LinearLayout)) continue;
            LinearLayout inner = (LinearLayout) card.getChildAt(0);
            if (inner.getChildCount() < 2) continue;
            // A card with a tag has its own stable key and starts open (the Display & design card).
            Object tag = card.getTag();
            String key = tag instanceof String ? (String) tag : "card" + cardIndex;
            buildAccordionCard(page, inner, key, expanded, dp, tag instanceof String, card);
            cardIndex++;
        }
    }

    private void buildAccordionCard(final LinearLayout page, final LinearLayout inner,
                                    final String key, final java.util.Set<String> expanded,
                                    float dp, final boolean defaultOpen, final View card) {
        final View header = inner.getChildAt(0);
        final java.util.List<View> body = new java.util.ArrayList<>();
        for (int i = 1; i < inner.getChildCount(); i++) body.add(inner.getChildAt(i));

        int originalBottomMargin = 0;
        if (header.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            originalBottomMargin = ((ViewGroup.MarginLayoutParams) header.getLayoutParams())
                    .bottomMargin;
        }
        final int bodyGap = originalBottomMargin;

        if (header instanceof TextView) {
            ((TextView) header).setTextColor(getResources().getColor(R.color.pf_22d3ee, null));
            ((TextView) header).setTextSize(17f);
        }

        inner.removeView(header);
        final LinearLayout bar = new LinearLayout(requireContext());
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bar.addView(header, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final TextView chevron = new TextView(requireContext());
        chevron.setTextSize(18f);
        chevron.setTextColor(getResources().getColor(R.color.pf_22d3ee, null));
        bar.addView(chevron, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        android.util.TypedValue outValue = new android.util.TypedValue();
        requireContext().getTheme().resolveAttribute(
                android.R.attr.selectableItemBackground, outValue, true);
        bar.setBackgroundResource(outValue.resourceId);
        bar.setClickable(true);
        bar.setFocusable(true);

        final LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        inner.addView(bar, 0, barParams);

        final Runnable apply = () -> {
            // The key is stored when the card was flipped from its starting state.
            boolean open = expanded.contains(key) != defaultOpen;
            chevron.setText(open ? "\u25B4" : "\u25BE");
            barParams.bottomMargin = open ? bodyGap : 0;
            bar.setLayoutParams(barParams);
            for (View v : body) v.setVisibility(open ? View.VISIBLE : View.GONE);
        };
        apply.run();

        final Runnable flip = () -> {
            android.transition.TransitionManager.beginDelayedTransition(
                    page, new android.transition.AutoTransition().setDuration(180));
            if (!expanded.remove(key)) expanded.add(key);
            apply.run();
            prefs.edit().putStringSet(KEY_SETTINGS_EXPANDED,
                    new java.util.HashSet<>(expanded)).apply();
        };
        bar.setOnClickListener(view -> flip.run());
        accordionOpeners.put(card, () -> {
            if (expanded.contains(key) == defaultOpen) flip.run();
        });
    }

    private void showSummaryContentDialog() {
        final String[] ids = DailySummaryReport.ITEM_IDS;
        final String[] labels = DailySummaryReport.ITEM_LABELS;
        final boolean[] checked = new boolean[ids.length];
        for (int i = 0; i < ids.length; i++) {
            checked[i] = DailySummaryEmailService.isItemEnabled(prefs, ids[i]);
        }
        new LAlertDialogBuilder(requireContext())
                .setTitle("Include in the daily and weekly summary")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) ->
                        checked[which] = isChecked)
                .setPositiveButton("Save", (dialog, which) -> {
                    SharedPreferences.Editor editor = prefs.edit();
                    for (int i = 0; i < ids.length; i++) {
                        editor.putBoolean(DailySummaryEmailService.KEY_ITEM_PREFIX + ids[i],
                                checked[i]);
                    }
                    editor.apply();
                    AppLanguage.toast(requireContext(), "Summary content saved",
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateSummaryLanguageButton(MaterialButton button) {
        boolean hebrew = "he".equals(DailySummaryEmailService.language(prefs));
        button.setText(hebrew ? "Email language: Hebrew" : "Email language: English");
    }

    private void updateSummaryRecipientButton(MaterialButton button) {
        String saved = prefs.getString(DailySummaryEmailService.KEY_RECIPIENT, "");
        button.setText(saved == null || saved.trim().isEmpty()
                ? "Send to: my account email" : "Send to: " + saved.trim());
    }

    private void showSummaryRecipientDialog(MaterialButton button) {
        final android.widget.EditText input = new android.widget.EditText(requireContext());
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        input.setHint("name@example.com (separate several with commas)");
        input.setText(prefs.getString(DailySummaryEmailService.KEY_RECIPIENT, ""));
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout holder = new android.widget.FrameLayout(requireContext());
        holder.setPadding(pad, pad / 2, pad, 0);
        holder.addView(input);
        new LAlertDialogBuilder(requireContext())
                .setTitle("Who receives the summary?")
                .setMessage("Leave empty to use your account email.")
                .setView(holder)
                .setPositiveButton("Save", (dialog, which) -> {
                    String value = input.getText().toString().trim();
                    if (!value.isEmpty()) {
                        for (String part : value.split(",")) {
                            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(part.trim()).matches()) {
                                AppLanguage.toast(requireContext(),
                                        "Invalid email: " + part.trim(), Toast.LENGTH_LONG).show();
                                return;
                            }
                        }
                    }
                    prefs.edit().putString(DailySummaryEmailService.KEY_RECIPIENT, value).apply();
                    updateSummaryRecipientButton(button);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ─── Weekly summary ───────────────────────────────────────────────────────

    private static final int[] WEEK_DAYS = {Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY,
            Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY};
    private static final String[] WEEK_DAY_NAMES = {"Sunday", "Monday", "Tuesday", "Wednesday",
            "Thursday", "Friday", "Saturday"};

    /** Switches the whole app between English and Hebrew. */
    private void setupAppLanguageButton(View v) {
        MaterialButton button = v.findViewById(R.id.btnAppLanguage);
        if (button == null) return;
        boolean hebrew = AppLanguage.isHebrew();
        button.setText(hebrew ? "שפת האפליקציה: עברית" : "App language: English");
        button.setOnClickListener(view -> new LAlertDialogBuilder(requireContext())
                .setTitle("App language")
                .setSingleChoiceItems(new String[]{"English", "עברית"}, hebrew ? 1 : 0,
                        (dialog, which) -> {
                            dialog.dismiss();
                            boolean chooseHebrew = which == 1;
                            if (chooseHebrew == AppLanguage.isHebrew()) return;
                            AppLanguage.set(requireContext().getApplicationContext(), chooseHebrew);
                            requireActivity().recreate();
                        })
                .setNegativeButton(hebrew ? "ביטול" : "Cancel", null)
                .show());
    }

    /** Sends a summary for a period the user picks: two weeks, a month, or any number of days. */
    private void setupPeriodSummaryButton(View v) {
        MaterialButton button = v.findViewById(R.id.btnSendPeriodEmail);
        if (button == null) return;
        button.setOnClickListener(view -> {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user == null || user.isAnonymous() || user.getEmail() == null
                    || user.getEmail().trim().isEmpty()) {
                AppLanguage.toast(requireContext(), "No valid user email found",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            String[] labels = {"Last 7 days", "Last 14 days", "Last 30 days", "Last 90 days",
                    "Last 365 days", "Custom number of days..."};
            int[] days = {7, 14, 30, 90, 365, 0};
            new LAlertDialogBuilder(requireContext())
                    .setTitle("Summary for a period")
                    .setItems(labels, (dialog, which) -> {
                        if (days[which] > 0) {
                            sendPeriodSummary(days[which]);
                        } else {
                            askCustomDays();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });
    }

    private void askCustomDays() {
        EditText input = new EditText(requireContext());
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setHint("Number of days (1 to 730)");
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding / 2, padding, padding / 2);
        new LAlertDialogBuilder(requireContext())
                .setTitle("Custom period")
                .setView(input)
                .setPositiveButton("Send", (dialog, which) -> {
                    int value;
                    try {
                        value = Integer.parseInt(input.getText().toString().trim());
                    } catch (NumberFormatException e) {
                        value = 0;
                    }
                    if (value < 1 || value > 730) {
                        AppLanguage.toast(requireContext(), "Enter 1 to 730 days",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    sendPeriodSummary(value);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void sendPeriodSummary(int days) {
        AppLanguage.toast(requireContext(), "Sending a summary of the last " + days + " days...",
                Toast.LENGTH_SHORT).show();
        DailySummaryEmailWorker.enqueuePeriod(requireContext(), days);
    }

    private void setupWeeklySummarySection(View v) {
        SwitchMaterial switchWeekly = v.findViewById(R.id.switchWeeklyEmail);
        MaterialButton btnDay = v.findViewById(R.id.btnWeeklySummaryDay);
        MaterialButton btnTime = v.findViewById(R.id.btnWeeklySummaryTime);
        MaterialButton btnSendNow = v.findViewById(R.id.btnSendWeeklyEmailNow);
        final String keyEnabled = DailySummaryEmailService.KEY_WEEKLY_ENABLED;

        if (btnDay != null) {
            updateWeeklyDayButton(btnDay);
            btnDay.setOnClickListener(view -> {
                int current = prefs.getInt(DailySummaryEmailService.KEY_WEEKLY_DAY,
                        DailySummaryEmailService.DEFAULT_WEEKLY_DAY);
                int checked = 0;
                for (int i = 0; i < WEEK_DAYS.length; i++) if (WEEK_DAYS[i] == current) checked = i;
                new LAlertDialogBuilder(requireContext())
                        .setTitle("Send the weekly summary on")
                        .setSingleChoiceItems(WEEK_DAY_NAMES, checked, (dialog, which) -> {
                            prefs.edit().putInt(DailySummaryEmailService.KEY_WEEKLY_DAY,
                                    WEEK_DAYS[which]).apply();
                            updateWeeklyDayButton(btnDay);
                            if (prefs.getBoolean(keyEnabled, false)) {
                                DailySummaryEmailService.scheduleWeeklySummary(requireContext());
                            }
                            dialog.dismiss();
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        }
        if (btnTime != null) {
            updateWeeklyTimeButton(btnTime);
            btnTime.setOnClickListener(view -> {
                int hour = prefs.getInt(DailySummaryEmailService.KEY_WEEKLY_HOUR,
                        DailySummaryEmailService.DEFAULT_WEEKLY_HOUR);
                int minute = prefs.getInt(DailySummaryEmailService.KEY_WEEKLY_MINUTE, 0);
                new TimePickerDialog(requireContext(), (picker, selectedHour, selectedMinute) -> {
                    prefs.edit()
                            .putInt(DailySummaryEmailService.KEY_WEEKLY_HOUR, selectedHour)
                            .putInt(DailySummaryEmailService.KEY_WEEKLY_MINUTE, selectedMinute)
                            .apply();
                    updateWeeklyTimeButton(btnTime);
                    if (prefs.getBoolean(keyEnabled, false)) {
                        DailySummaryEmailService.scheduleWeeklySummary(requireContext());
                    }
                }, hour, minute, true).show();
            });
        }
        if (switchWeekly != null) {
            boolean enabled = prefs.getBoolean(keyEnabled, false);
            switchWeekly.setChecked(enabled);
            if (enabled) DailySummaryEmailService.scheduleWeeklySummary(requireContext());
            switchWeekly.setOnCheckedChangeListener((btn, isChecked) -> {
                prefs.edit().putBoolean(keyEnabled, isChecked).apply();
                if (isChecked) {
                    DailySummaryEmailService.scheduleWeeklySummary(requireContext());
                    AppLanguage.toast(requireContext(), "Weekly summary enabled: every "
                            + weeklyDayName() + " at " + weeklyTimeText(), Toast.LENGTH_LONG).show();
                } else {
                    DailySummaryEmailService.cancelWeeklySummary(requireContext());
                    AppLanguage.toast(requireContext(), "Weekly summary email disabled",
                            Toast.LENGTH_SHORT).show();
                }
            });
        }
        if (btnSendNow != null) {
            btnSendNow.setOnClickListener(view -> {
                FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                if (user == null || user.isAnonymous() || user.getEmail() == null
                        || user.getEmail().trim().isEmpty()) {
                    AppLanguage.toast(requireContext(), "No valid user email found",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                AppLanguage.toast(requireContext(), "Sending weekly summary email...",
                        Toast.LENGTH_SHORT).show();
                DailySummaryEmailService.sendWeeklyNow(requireContext(), true);
            });
        }
    }

    private String weeklyDayName() {
        int day = prefs.getInt(DailySummaryEmailService.KEY_WEEKLY_DAY,
                DailySummaryEmailService.DEFAULT_WEEKLY_DAY);
        for (int i = 0; i < WEEK_DAYS.length; i++) if (WEEK_DAYS[i] == day) return WEEK_DAY_NAMES[i];
        return WEEK_DAY_NAMES[6];
    }

    private String weeklyTimeText() {
        return String.format(Locale.getDefault(), "%02d:%02d",
                prefs.getInt(DailySummaryEmailService.KEY_WEEKLY_HOUR,
                        DailySummaryEmailService.DEFAULT_WEEKLY_HOUR),
                prefs.getInt(DailySummaryEmailService.KEY_WEEKLY_MINUTE, 0));
    }

    private void updateWeeklyDayButton(MaterialButton button) {
        button.setText("Day: " + weeklyDayName());
    }

    private void updateWeeklyTimeButton(MaterialButton button) {
        button.setText("Time: " + weeklyTimeText());
    }

    private void updateSummaryDeliveryButton(MaterialButton button) {
        String d = DailySummaryEmailService.delivery(prefs);
        button.setText("Deliver summary: " + ("app".equals(d) ? "in the app"
                : "both".equals(d) ? "email and in the app" : "email"));
    }

    private void updateDailySummaryTimeButton(MaterialButton button) {
        int hour = prefs.getInt(DailySummaryEmailService.KEY_HOUR, 8);
        int minute = prefs.getInt(DailySummaryEmailService.KEY_MINUTE, 0);
        button.setText(String.format(Locale.getDefault(), "Summary time: %02d:%02d",
                hour, minute));
    }

    // ─── Delete Account ───────────────────────────────────────────────────────

    private void showExportDialog() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            AppLanguage.toast(requireContext(), "Please log in first", Toast.LENGTH_SHORT).show();
            return;
        }
        new LAlertDialogBuilder(requireContext())
                .setTitle("Export my data (opens in Excel)")
                .setItems(DataExport.LABELS, (dialog, which) ->
                        DataExport.build(which, user.getUid(), (csv, error) -> {
                            if (!isAdded()) return;
                            if (csv == null) {
                                AppLanguage.toast(requireContext(), error, Toast.LENGTH_LONG).show();
                                return;
                            }
                            pendingExportCsv = csv;
                            exportLauncher.launch(DataExport.FILE_NAMES[which]);
                        }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showDeleteAccountDialog() {
        new LAlertDialogBuilder(requireContext())
                .setTitle("Delete Account")
                .setMessage("This will permanently delete your account and ALL your data (portfolio, watchlist, trades).\n\nThis cannot be undone. Are you sure?")
                .setPositiveButton("Delete", (dialog, which) -> deleteAccount())
                .setNegativeButton("Cancel", null)
                .show();
    }


    private void deleteAccount() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        String uid = user.getUid();
        SecureCredentials.clear(requireContext());

        ProgressDialog pd = new ProgressDialog(requireContext());
        pd.setTitle("Deleting Account");
        pd.setMessage("Please wait...");
        pd.setCancelable(false);
        pd.show();

        // מחיקת נתונים ב-Realtime Database ואז מחיקת חשבון
        FirebaseDatabase.getInstance()
                .getReference("users")
                .child(uid)
                .removeValue()
                .addOnCompleteListener(task -> {
                    user.delete().addOnCompleteListener(authTask -> {
                        pd.dismiss();
                        if (authTask.isSuccessful()) {
                            AppLanguage.toast(requireContext(),
                                    "Account deleted successfully",
                                    Toast.LENGTH_SHORT).show();
                            Intent intent = new Intent(requireActivity(), AuthLogin.class);
                            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                        } else {
                            String msg = authTask.getException() != null
                                    ? authTask.getException().getMessage()
                                    : "Unknown error";
                            AppLanguage.toast(requireContext(),
                                    "Failed to delete account: " + msg,
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                });
    }

    // ─── Default Symbol ───────────────────────────────────────────────────────

    private void setupDefaultSymbolSection(View v) {
        android.widget.EditText etDefaultSymbol = v.findViewById(R.id.etDefaultSymbol);
        MaterialButton btnSaveSymbol = v.findViewById(R.id.btnSaveDefaultSymbol);
        MaterialButton btnSymbolMode = v.findViewById(R.id.btnSymbolMode);

        if (etDefaultSymbol != null) {
            String current = prefs.getString(MainActivity.KEY_DEFAULT_SYMBOL, "SPY");
            etDefaultSymbol.setText(current);
        }

        updateSymbolModeButton(btnSymbolMode);

        if (btnSaveSymbol != null) {
            btnSaveSymbol.setOnClickListener(view -> {
                if (etDefaultSymbol == null) return;
                String sym = etDefaultSymbol.getText().toString().trim().toUpperCase();
                if (sym.isEmpty()) sym = "SPY";
                prefs.edit().putString(MainActivity.KEY_DEFAULT_SYMBOL, sym).apply();
                if ("fixed".equals(prefs.getString(ChartFragment.KEY_SYMBOL_MODE, "last"))) {
                    prefs.edit().putString(MainActivity.KEY_LAST_SYMBOL, sym).apply();
                }
                AppLanguage.toast(requireContext(), "\u2705 Default symbol saved: " + sym, Toast.LENGTH_SHORT).show();
            });
        }

        if (btnSymbolMode != null) {
            btnSymbolMode.setOnClickListener(view -> {
                String current = prefs.getString(ChartFragment.KEY_SYMBOL_MODE, "last");
                String next = "last".equals(current) ? "fixed" : "last";
                prefs.edit().putString(ChartFragment.KEY_SYMBOL_MODE, next).apply();
                updateSymbolModeButton(btnSymbolMode);
                String msg = "fixed".equals(next)
                        ? "\uD83D\uDCCC Switched to fixed default symbol"
                        : "\uD83D\uDD04 Switched to last viewed symbol";
                AppLanguage.toast(requireContext(), msg, Toast.LENGTH_SHORT).show();
            });
        }
    }

    private void setupDefaultChartTimeframe(View v) {
        MaterialButton button = v.findViewById(R.id.btnDefaultChartTimeframe);
        if (button == null) return;
        String[] timeframes = ChartFragment.getTimeframeLabels();
        button.setText(prefs.getString(ChartFragment.KEY_DEFAULT_TIMEFRAME, "1Y"));
        button.setOnClickListener(view -> {
            String current = prefs.getString(ChartFragment.KEY_DEFAULT_TIMEFRAME, "1Y");
            int selected = java.util.Arrays.asList(timeframes).indexOf(current);
            new LAlertDialogBuilder(requireContext())
                    .setTitle("Default visible range")
                    .setSingleChoiceItems(timeframes, Math.max(0, selected),
                            (dialog, which) -> {
                                String timeframe = timeframes[which];
                                prefs.edit()
                                        .putString(ChartFragment.KEY_DEFAULT_TIMEFRAME, timeframe)
                                        .apply();
                                ChartFragment.forgetPickedRange();
                                button.setText(timeframe);
                                dialog.dismiss();
                                AppLanguage.toast(requireContext(),
                                        "Default visible range saved",
                                        Toast.LENGTH_SHORT).show();
                            })
                    .setNegativeButton("Cancel", null)
                    .show();
        });
    }

    private void setupChartChangePercentage(View v) {
        MaterialButton button = v.findViewById(R.id.btnChartChangePercentage);
        if (button == null) return;
        String[] options = ChartFragment.CHANGE_BASIS_LABELS;
        button.setText(options[ChartFragment.changeBasis(prefs)]);
        button.setOnClickListener(view -> new LAlertDialogBuilder(requireContext())
                .setTitle("Chart change percentage")
                .setSingleChoiceItems(options, ChartFragment.changeBasis(prefs),
                        (dialog, which) -> {
                            prefs.edit().putInt(ChartFragment.KEY_CHANGE_BASIS, which).apply();
                            button.setText(options[which]);
                            dialog.dismiss();
                        })
                .setNegativeButton("Cancel", null)
                .show());
    }

    private void updateSymbolModeButton(MaterialButton btn) {
        if (btn == null) return;
        String mode = prefs.getString(ChartFragment.KEY_SYMBOL_MODE, "last");
        if ("fixed".equals(mode)) {
            btn.setText("\uD83D\uDCCC Fixed");
            btn.setStrokeColorResource(R.color.primary);
            btn.setStrokeWidth(6);
        } else {
            btn.setText("\uD83D\uDD04 Last");
            btn.setStrokeColorResource(R.color.text_secondary);
            btn.setStrokeWidth(2);
        }
    }

    // ─── Start Page Selector ─────────────────────────────────────────────────

    private void setupStartPageSelector(View v) {
        int[] btnIds = {
                R.id.btnStartChart,
                R.id.btnStartWatchlist,
                R.id.btnStartPortfolio,
                R.id.btnStartTrades,
                R.id.btnStartSettings
        };
        int[] navIds = {
                R.id.nav_chart,
                R.id.nav_stocks,
                R.id.nav_portfolio,
                R.id.nav_closed_trades,
                R.id.nav_settings
        };

        int savedNavId = prefs.getInt(MainActivity.KEY_START_PAGE, R.id.nav_chart);

        for (int i = 0; i < btnIds.length; i++) {
            final int navId = navIds[i];
            MaterialButton btn = v.findViewById(btnIds[i]);
            if (btn == null) continue;

            btn.setStrokeColorResource(navId == savedNavId ? R.color.primary : R.color.text_secondary);
            btn.setStrokeWidth(navId == savedNavId ? 4 : 1);

            btn.setOnClickListener(click -> {
                prefs.edit().putInt(MainActivity.KEY_START_PAGE, navId).apply();
                AppLanguage.toast(requireContext(), "\u2705 Start page saved", Toast.LENGTH_SHORT).show();
                for (int j = 0; j < btnIds.length; j++) {
                    MaterialButton b = v.findViewById(btnIds[j]);
                    if (b == null) continue;
                    boolean selected = navIds[j] == navId;
                    b.setStrokeColorResource(selected ? R.color.primary : R.color.text_secondary);
                    b.setStrokeWidth(selected ? 4 : 1);
                }
            });
        }
    }

    // ─── Lifecycle ────────────────────────────────────────────────────────────

    @Override
    public void onStart() {
        super.onStart();
        if (prefs != null) prefs.registerOnSharedPreferenceChangeListener(prefListener);
    }

    @Override
    public void onStop() {
        super.onStop();
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(prefListener);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (prefs == null) return;
        isDark = prefs.getBoolean(KEY_THEME, true);
        updateThemeUI(isDark);
        applyThemeToView(requireView(), isDark);
    }

    private void updateThemeUI(boolean dark) {
        if (btnThemeToggle == null || tvThemeStatus == null) return;

        int primary = requireContext().getColor(R.color.primary);

        tvThemeStatus.setText(dark ? "Dark" : "Light");
        tvThemeStatus.setTextColor(primary);

        btnThemeToggle.setText(dark ? "🌙 Dark" : "☀ Light");
        btnThemeToggle.setStrokeColorResource(R.color.primary);
        btnThemeToggle.setStrokeWidth(2);
        btnThemeToggle.setTextColor(primary);
        btnThemeToggle.setIconTintResource(R.color.primary);

        btnThemeToggle.animate()
                .scaleX(1.02f).scaleY(1.02f).setDuration(120)
                .withEndAction(() -> btnThemeToggle.animate()
                        .scaleX(1f).scaleY(1f).setDuration(120).start())
                .start();
    }

    private void setChildTextColors(LinearLayout layout, int color) {
        for (int i = 0; i < layout.getChildCount(); i++) {
            View child = layout.getChildAt(i);
            if (child instanceof TextView) ((TextView) child).setTextColor(color);
        }
    }

    private void applyThemeToView(View root, boolean dark) {
        int bgPrimary     = dark ? 0xFF07090D : 0xFFF0F4F8;
        int bgSecondary   = dark ? 0xFF11151D : 0xFFFFFFFF;
        int bgCard        = dark ? 0xFF121720 : 0xFFFFFFFF;
        int textPrimary   = dark ? 0xFFF5F7FA : 0xFF0D1117;
        int textSecondary = dark ? 0xFF96A3B5 : 0xFF4A5568;
        int colorPrimary  = dark ? 0xFF22D3EE : 0xFF4DA3FF;
        int colorBorder   = dark ? 0xFF2A303A : 0xFFE2E8F0;

        // רקע הכרטיסייה הראשית
        root.setBackgroundColor(bgPrimary);

        // כל ה-CardView ברקע bg_card
        applyToAllCards(root, bgCard, colorBorder);

        // כל ה-TextViews
        applyToAllTextViews(root, textPrimary, textSecondary, colorPrimary);

        // Bottom nav
        if (getActivity() != null) {
            View dockBackground = getActivity().findViewById(R.id.navigation_dock_background);
            if (dockBackground != null) {
                dockBackground.setBackgroundResource(R.drawable.bg_liquid_glass);
            }
        }
    }

    private void applyToAllCards(View root, int bgCard, int borderColor) {
        if (root instanceof com.google.android.material.card.MaterialCardView) {
            com.google.android.material.card.MaterialCardView card =
                    (com.google.android.material.card.MaterialCardView) root;
            card.setCardBackgroundColor(bgCard);
            card.setStrokeColor(borderColor);
            card.setStrokeWidth(Math.round(1 * getResources().getDisplayMetrics().density));
        } else if (root instanceof androidx.cardview.widget.CardView) {
            ((androidx.cardview.widget.CardView) root).setCardBackgroundColor(bgCard);
        }
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyToAllCards(group.getChildAt(i), bgCard, borderColor);
            }
        }
    }

    private void applyToAllTextViews(View root, int textPrimary, int textSecondary, int colorPrimary) {
        if (root instanceof android.widget.TextView) {
            android.widget.TextView tv = (android.widget.TextView) root;
            String tag = tv.getTag() != null ? tv.getTag().toString() : "";
            if ("muted".equals(tag)) {
                tv.setTextColor(textSecondary);
            } else if ("accent".equals(tag)) {
                tv.setTextColor(colorPrimary);
            } else {
                tv.setTextColor(textPrimary);
            }
        }
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyToAllTextViews(group.getChildAt(i), textPrimary, textSecondary, colorPrimary);
            }
        }
    }
}