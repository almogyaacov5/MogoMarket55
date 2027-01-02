package com.mogomarket.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.functions.FirebaseFunctions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;

public class PortfolioFragment extends Fragment implements StocksAdapter.OnStockClickListener {

    private RecyclerView recyclerView;
    private StocksAdapter adapter;
    private final List<StockData> stocks = new ArrayList<>();
    private DatabaseReference userRef;
    private DatabaseReference portfolioStocksRef;
    private ValueEventListener stocksListener;
    private ValueEventListener cashListener;
    private ValueEventListener closedTradesListener;
    private static final String PREF_RETURN_AMOUNT_BIG = "hero_return_amount_big";
    /** Off by default: Total Return covers the open positions only. */
    static final String PREF_RETURN_WITH_CLOSED = "hero_return_with_closed";

    /** Profit from closed trades; the all-time percent waits until it has loaded. */
    private double realizedPnl = 0;
    private boolean realizedLoaded = false;
    private double lastInvested, lastMarketValue, lastOpenPnl, lastDailyPnl, lastCash;
    private int lastPositionCount;
    private boolean hasLastSummary = false;
    private TextView tvOpenCount, tvTotalPnl, tvTotalPct, tvDailyPnl, tvDailyPct;
    private TextView tvTotalInvested, tvCash, tvPortfolioValue, tvHeroDaily, tvFearGreed;
    private TextView tvConcentrationAlert;
    private View concentrationRiskCard;
    private TextView tvPortfolioBeta;
    private AssetAllocationChart assetAllocationChart;
    private View assetAllocationToggle;
    private View portfolioDetailsContainer;
    private ImageView assetAllocationArrow;
    private boolean assetAllocationExpanded;
    private double cashBalance;
    private String betaRequestKey;
    // The long-term assets, and the stock numbers the top card is drawn from.
    private TextView tvHeroTitle, tvHeroProfitLabel;
    private View heroProfitPill;
    private AssetsCardAdapter assetsCard;
    private EmptyState.Row emptyState;
    private ScrollHeader scrollHeader;
    private static final String PREF_HERO_TIP_SEEN = "hero_tap_tip_seen";
    private ValueEventListener fundsListener;
    private AssetsOverview assets; // null until loaded
    private CountingText heroAmount;
    private double heroStocksUsd, heroDailyPnl, heroDailyPct, heroUsdIls;
    private String pendingScreenshotPath;
    private final ActivityResultLauncher<String> screenshotPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(),
                    this::uploadScreenshot);
    private static final double CONCENTRATION_ALERT_PERCENT = 25.0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_portfolio, container, false);

        tvOpenCount = view.findViewById(R.id.tvOpenCount);
        tvTotalPnl = view.findViewById(R.id.tvTotalPnl);
        tvTotalPct = view.findViewById(R.id.tvTotalPct);
        tvDailyPnl = view.findViewById(R.id.tvDailyPnl);
        tvDailyPct = view.findViewById(R.id.tvDailyPct);
        tvHeroDaily = view.findViewById(R.id.tvHeroDaily);
        tvFearGreed = view.findViewById(R.id.tvFearGreed);
        loadFearGreed();
        tvTotalInvested = view.findViewById(R.id.tvTotalInvested);
        tvCash = view.findViewById(R.id.tvCash);
        tvPortfolioValue = view.findViewById(R.id.tvPortfolioValue);
        heroAmount = new CountingText(tvPortfolioValue);
        tvConcentrationAlert = view.findViewById(R.id.tvConcentrationAlert);
        concentrationRiskCard = view.findViewById(R.id.concentrationRiskCard);
        tvPortfolioBeta = view.findViewById(R.id.tvPortfolioBeta);
        assetAllocationChart = view.findViewById(R.id.assetAllocationChart);
        assetAllocationToggle = view.findViewById(R.id.assetAllocationToggle);
        portfolioDetailsContainer = view.findViewById(R.id.portfolioDetailsContainer);
        assetAllocationArrow = view.findViewById(R.id.assetAllocationArrow);
        assetAllocationExpanded = false;
        View customize = view.findViewById(R.id.btnPortfolioCustomize);
        if (customize != null) {
            customize.setOnClickListener(x ->
                    SettingsLinks.openSettings(requireActivity(), "hub_portfolio"));
        }
        assetAllocationToggle.setOnClickListener(v -> setAssetAllocationExpanded(
                !assetAllocationExpanded));

        recyclerView = view.findViewById(R.id.tradesRecyclerView);
        recyclerView.setLayoutManager(new GridLayoutManager(requireContext(),
                PortfolioNumberSize.columns(requireContext())));
        adapter = new StocksAdapter(stocks, this);
        adapter.setCashBalance(cashBalance);
        adapter.setPortfolioSummaryListener(this::showPortfolioSummary);
        assets = null;
        assetsCard = new AssetsCardAdapter(() -> openAssets(view));
        emptyState = new EmptyState.Row(R.drawable.ic_nav_portfolio,
                "Your portfolio is empty. Add your first holding, or import from Har HaKesef.",
                new EmptyState.Action("Add a holding", () -> view.findViewById(
                        R.id.btnAddStockToPortfolio).performClick()),
                new EmptyState.Action("Import from Har HaKesef", () -> openAssets(view)));
        scrollHeader = new ScrollHeader((android.widget.LinearLayout) recyclerView.getParent(),
                java.util.Arrays.asList(view.findViewById(R.id.portfolioHeroCard),
                        view.findViewById(R.id.positionsHeader), portfolioDetailsContainer),
                Ui.SHORT_SCREEN_DP);
        recyclerView.setAdapter(new ConcatAdapter(scrollHeader, adapter, emptyState, assetsCard));
        // The cards are sized from the list, so a new list height measures them again.
        recyclerView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t == ob - ot) return;
            v.post(() -> {
                RecyclerView list = (RecyclerView) v;
                for (int i = 0; i < list.getChildCount(); i++) list.getChildAt(i).forceLayout();
                list.requestLayout();
            });
        });
        GridLayoutManager grid = (GridLayoutManager) recyclerView.getLayoutManager();
        grid.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                int stocksStart = scrollHeader.getItemCount();
                if (position < stocksStart) return grid.getSpanCount();
                // The empty state comes right after the stocks and takes the whole row.
                return emptyState.isVisible() && position == stocksStart + adapter.getItemCount()
                        ? grid.getSpanCount() : 1;
            }
        });
        Ui.stackIfTight(view.findViewById(R.id.positionsHeader));

        tvHeroTitle = view.findViewById(R.id.tvHeroTitle);
        tvHeroProfitLabel = view.findViewById(R.id.tvHeroProfitLabel);
        heroProfitPill = view.findViewById(R.id.heroProfitPill);
        // The label opens the list of periods; the numbers themselves swap which one is big.
        ((View) tvHeroProfitLabel.getParent()).setOnClickListener(v -> chooseReturnPeriod());
        heroProfitPill.setOnClickListener(v -> {
            prefs().edit().putBoolean(PREF_RETURN_AMOUNT_BIG,
                    !prefs().getBoolean(PREF_RETURN_AMOUNT_BIG, true)).apply();
            applyReturnEmphasis();
        });
        tvHeroTitle.setOnClickListener(v -> showHeroChooser());
        ScreenInfo.setup(view.findViewById(R.id.btnPortfolioInfo), "Portfolio", ScreenInfo.PORTFOLIO);
        setupHeroSizes(view);
        tvPortfolioValue.setOnClickListener(v -> {
            AssetsOverview.HeroMode[] modes = AssetsOverview.HeroMode.values();
            int now = AssetsOverview.parseMode(
                    prefs().getString(AssetsOverview.PREF_HERO_MODE, "")).ordinal();
            prefs().edit().putString(AssetsOverview.PREF_HERO_MODE,
                    modes[(now + 1) % modes.length].name()).apply();
            renderHero();
        });
        heroUsdIls = prefs().getFloat(FundsFragment.PREF_USD_ILS, 0f);
        loadUsdIls();

        view.findViewById(R.id.btnAddStockToPortfolio).setOnClickListener(
                v -> Navigation.findNavController(v).navigate(R.id.portfolioAddStockFragment, null,
                        ScreenTransitions.forward()));
        PullRefreshLayout pullRefresh = view.findViewById(R.id.pullRefresh);
        pullRefresh.setScrollTarget(recyclerView);
        pullRefresh.setRefreshAction(() -> {
            betaRequestKey = null;
            requestPortfolioBeta(cashBalance);
            adapter.refreshPrices();
            loadHiddenQuotes();
        });
        view.findViewById(R.id.btnPortfolioRules).setOnClickListener(
                v -> TradingRules.showManager(requireContext()));
        view.findViewById(R.id.btnSharePortfolio).setOnClickListener(
                v -> showPortfolioShareOptions());
        view.findViewById(R.id.btnIncomingShares).setOnClickListener(
                v -> showIncomingTradeShares());
        com.google.android.material.button.MaterialButton btnFunds = view.findViewById(R.id.btnFunds);
        float fundsTotal = requireContext().getSharedPreferences(MainActivity.PREFS_NAME,
                android.content.Context.MODE_PRIVATE).getFloat(FundsFragment.PREF_FUNDS_TOTAL_ILS, 0f);
        if (fundsTotal > 0) btnFunds.setText("Assets " +FundsFragment.ilsShort(fundsTotal));
        btnFunds.setOnClickListener(v -> openAssets(v));
        tvCash.setOnLongClickListener(v -> {
            showCashDialog();
            return true;
        });

        if (!prefs().getBoolean(PREF_HERO_TIP_SEEN, false) && !Onboarding.isShowing()) {
            prefs().edit().putBoolean(PREF_HERO_TIP_SEEN, true).apply();
            AppLanguage.toast(getContext(), "Tap the total to change what it adds up.",
                    Toast.LENGTH_LONG).show();
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            userRef = FirebaseDatabase.getInstance().getReference("users").child(currentUser.getUid());
            portfolioStocksRef = userRef.child("portfolio-stocks");
            listenToPortfolio();
            listenToAssets(btnFunds);
        } else {
            AppLanguage.toast(getContext(), "Sign in to view your portfolio", Toast.LENGTH_SHORT).show();
        }

        scrollHeader.update();
        return view;
    }

    private Runnable placeHeroTexts;

    /** The top card never cuts a number and never draws the texts under the return box. */
    private void setupHeroSizes(View view) {
        View card = view.findViewById(R.id.portfolioHeroCard);
        View texts = view.findViewById(R.id.heroTexts);
        Ui.fitText(tvPortfolioValue, 36f, 20f,
                () -> texts.getWidth() - texts.getPaddingLeft() - texts.getPaddingRight());
        Runnable place = () -> {
            if (getContext() == null || card.getWidth() == 0) return;
            float lines = 0;
            for (TextView line : new TextView[]{tvHeroDaily, tvFearGreed}) {
                lines = Math.max(lines, line.getPaint().measureText(line.getText().toString()));
            }
            boolean shown = heroProfitPill.getVisibility() == View.VISIBLE;
            int gap = Ui.dp(requireContext(), 42);
            boolean tight = shown && lines + heroProfitPill.getWidth() + gap > card.getWidth();
            int pill = tight ? heroProfitPill.getHeight() : 0;
            int bottom = Ui.dp(requireContext(), 20) + pill;
            int height = Ui.dp(requireContext(), 190) + pill;
            if (texts.getPaddingBottom() != bottom) {
                texts.setPadding(texts.getPaddingLeft(), texts.getPaddingTop(),
                        texts.getPaddingRight(), bottom);
            }
            if (card.getLayoutParams().height != height) {
                card.getLayoutParams().height = height;
                card.requestLayout();
            }
        };
        placeHeroTexts = place;
        View.OnLayoutChangeListener watch = (v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) v.post(place);
        };
        card.addOnLayoutChangeListener(watch);
        heroProfitPill.addOnLayoutChangeListener(watch);
        tvHeroDaily.addOnLayoutChangeListener(watch);
        tvFearGreed.addOnLayoutChangeListener(watch);
    }

    @Override
    public void onConfigurationChanged(@NonNull android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (scrollHeader != null) scrollHeader.update();
        if (recyclerView != null && recyclerView.getLayoutManager() != null) {
            ((GridLayoutManager) recyclerView.getLayoutManager()).setSpanCount(
                    PortfolioNumberSize.columns(requireContext()));
        }
    }

    // ---- long-term assets and the top total -------------------------------------------------

    private android.content.SharedPreferences prefs() {
        return requireContext().getSharedPreferences(MainActivity.PREFS_NAME,
                android.content.Context.MODE_PRIVATE);
    }

    private void openAssets(View from) {
        Navigation.findNavController(from).navigate(R.id.fundsFragment, null, ScreenTransitions.forward());
    }

    private void listenToAssets(TextView assetsButton) {
        fundsListener = new ValueEventListener() {
            @Override
            @SuppressWarnings("unchecked")
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (getView() == null || assetsCard == null) return;
                List<SavingsFund> funds = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Object value = child.getValue();
                    if (value instanceof Map) {
                        funds.add(SavingsFund.fromMap(child.getKey(), (Map<String, Object>) value));
                    }
                }
                assets = AssetsOverview.of(funds);
                prefs().edit().putFloat(FundsFragment.PREF_FUNDS_TOTAL_ILS,
                        (float) assets.totalIls).apply();
                assetsButton.setText(assets.totalIls > 0
                        ? "Assets " + FundsFragment.ilsShort(assets.totalIls) : "Assets");
                showAssetsCard();
                renderHero();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (getContext() != null) {
                    AppLanguage.toast(getContext(), "Failed to load assets: " + error.getMessage(),
                            Toast.LENGTH_LONG).show();
                }
            }
        };
        userRef.child("funds").addValueEventListener(fundsListener);
    }

    private void showAssetsCard() {
        if (assetsCard == null) return;
        assetsCard.show(prefs().getBoolean(AssetsOverview.PREF_SHOW_CARD, false) ? assets : null);
    }

    private void loadUsdIls() {
        AppExecutors.IO.execute(() -> {
            try {
                String json = YahooQuoteFallback.finnhubQuoteJson("OANDA:USD_ILS");
                if (json == null) return;
                double rate = new org.json.JSONObject(json).optDouble("c", Double.NaN);
                android.app.Activity activity = getActivity();
                if (!(rate > 1 && rate < 10) || activity == null) return;
                activity.runOnUiThread(() -> {
                    if (!isAdded() || getView() == null) return;
                    heroUsdIls = rate;
                    prefs().edit().putFloat(FundsFragment.PREF_USD_ILS, (float) rate).apply();
                    renderHero();
                });
            } catch (org.json.JSONException ignored) {
                // The saved rate is used, or the total says it is waiting for one.
            }
        });
    }

    private void showHeroChooser() {
        AssetsOverview.HeroMode[] modes = AssetsOverview.HeroMode.values();
        // Same order as HeroMode.
        String[] labels = {"Stocks only (including cash)", "Stocks + long-term assets",
                "Long-term assets only"};
        int checked = AssetsOverview.parseMode(
                prefs().getString(AssetsOverview.PREF_HERO_MODE, "")).ordinal();
        new LAlertDialogBuilder(requireContext())
                .setTitle("What to show in the total above?")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    prefs().edit().putString(AssetsOverview.PREF_HERO_MODE, modes[which].name()).apply();
                    renderHero();
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Draws the top card for the chosen mode. */
    private void renderHero() {
        if (getView() == null || tvHeroTitle == null) return;
        AssetsOverview.HeroMode mode = AssetsOverview.parseMode(
                prefs().getString(AssetsOverview.PREF_HERO_MODE, ""));
        String title = "Portfolio Value";
        // What the number is, in dollars or shekels; NaN when it is not known yet.
        double amount = heroStocksUsd;
        java.util.function.DoubleFunction<String> dollars = v -> String.format(Locale.US, "$%,.2f", v);
        java.util.function.DoubleFunction<String> format = dollars;
        String daily = String.format(Locale.US, AppLanguage.isHebrew()
                        ? "Today: \u200E%s$%,.2f (%s%.2f%%)\u200E" : "Today: %s$%,.2f (%s%.2f%%)",
                heroDailyPnl >= 0 ? "+" : "-", Math.abs(heroDailyPnl),
                heroDailyPct >= 0 ? "+" : "-", Math.abs(heroDailyPct));
        int dailyColor = heroDailyPnl >= 0 ? R.color.gain : R.color.loss;
        String profitLabel = "Total Return";
        boolean showProfit = true;

        if (mode == AssetsOverview.HeroMode.TOTAL) {
            double total = assets == null ? Double.NaN
                    : AssetsOverview.totalUsd(heroStocksUsd, assets.totalIls, heroUsdIls);
            // Profit and today's change cover the stocks only, and say so.
            profitLabel = "Stocks Return";
            daily = "Stocks " + daily.toLowerCase(Locale.US);
            if (Double.isNaN(total)) {
                // Never call the stocks alone "the total".
                title = "Stocks Value";
                daily = assets == null ? "Total: loading assets…"
                        : "Total: waiting for the USD/ILS rate";
                dailyColor = R.color.pf_8fdff0;
            } else {
                title = "Total Value";
                amount = total;
            }
        } else if (mode == AssetsOverview.HeroMode.ASSETS) {
            title = "Assets Value";
            showProfit = false;
            amount = assets == null ? Double.NaN : assets.totalIls;
            format = FundsFragment::ils;
            double yearly = assets == null ? Double.NaN : assets.yearlyReturn;
            daily = Double.isNaN(yearly) ? "" : String.format(Locale.US, "12M (estimate): %s%.2f%%",
                    yearly >= 0 ? "+" : "-", Math.abs(yearly));
            dailyColor = yearly < 0 ? R.color.loss : R.color.gain;
        }

        tvHeroTitle.setText(title + "  ▾");
        if (Double.isNaN(amount)) heroAmount.setText("…");
        else heroAmount.show(title, amount, format);
        if (tvHeroDaily != null) {
            tvHeroDaily.setText(daily);
            tvHeroDaily.setTextColor(getResources().getColor(dailyColor, requireContext().getTheme()));
        }
        tvHeroProfitLabel.setText(profitLabel);
        heroProfitPill.setVisibility(showProfit ? View.VISIBLE : View.GONE);
        if (placeHeroTexts != null) {
            // After the new texts got their size.
            heroProfitPill.postDelayed(placeHeroTexts, 60);
        }
    }

    /** Posted, so the cards on screen are laid out first and load their own quotes. */
    private void loadHiddenQuotes() {
        if (recyclerView == null) return;
        recyclerView.post(() -> {
            if (adapter != null && getContext() != null) adapter.loadHiddenQuotes(getContext());
        });
    }

    private void listenToPortfolio() {
        stocksListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                java.util.List<StockData> before = StockListDiff.snapshot(stocks);
                stocks.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    StockData stock = child.getValue(StockData.class);
                    if (stock != null) {
                        stock.firebaseKey = child.getKey();
                        stocks.add(stock);
                    }
                }
                if (getContext() != null) {
                    PositionFactors.load(getContext(), stocks, () -> {
                        if (adapter == null || getView() == null) return;
                        adapter.notifyDataSetChanged();
                        updateSummary();
                    });
                }
                if (adapter != null) StockListDiff.dispatch(before, stocks, adapter);
                if (emptyState != null) emptyState.setVisible(stocks.isEmpty());
                loadHiddenQuotes();
                updateSummary();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (getContext() != null) {
                    AppLanguage.toast(getContext(), "Failed to load portfolio: " + error.getMessage(),
                            Toast.LENGTH_LONG).show();
                }
            }
        };
        portfolioStocksRef.addValueEventListener(stocksListener);

        cashListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Double value = snapshot.getValue(Double.class);
                cashBalance = value != null ? value : 0.0;
                if (adapter != null) adapter.setCashBalance(cashBalance);
                updateSummary();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (getContext() != null) {
                    AppLanguage.toast(getContext(), "Failed to load cash balance: " + error.getMessage(),
                            Toast.LENGTH_LONG).show();
                }
            }
        };
        userRef.child("portfolio-cash").addValueEventListener(cashListener);

        closedTradesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                double sum = 0;
                for (DataSnapshot child : snapshot.getChildren()) {
                    StockData trade = child.getValue(StockData.class);
                    if (trade != null) sum += StockData.calculateProfitLoss(trade);
                }
                realizedPnl = sum;
                realizedLoaded = true;
                if (hasLastSummary) {
                    showPortfolioSummary(lastInvested, lastMarketValue, lastOpenPnl,
                            lastDailyPnl, lastCash, lastPositionCount);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) { }
        };
        userRef.child("closed-trades").addValueEventListener(closedTradesListener);
    }

    /** Asks for a period (week, month, 3 months, ... or any number of days). */
    private void chooseReturnPeriod() {
        if (stocks.isEmpty() && !realizedLoaded) {
            AppLanguage.toast(getContext(), "No trades yet", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean amountBig = prefs().getBoolean(PREF_RETURN_AMOUNT_BIG, true);
        String[] labels = {"Last week", "Last 2 weeks", "Last month", "Last 3 months",
                "Last 6 months", "Last year", "Custom number of days...",
                amountBig ? "Make the percent bigger" : "Make the amount bigger"};
        int[] days = {7, 14, 30, 90, 180, 365, 0, -1};
        new LAlertDialogBuilder(requireContext())
                .setTitle("Return over a period")
                .setItems(labels, (dialog, which) -> {
                    if (days[which] < 0) {
                        prefs().edit().putBoolean(PREF_RETURN_AMOUNT_BIG, !amountBig).apply();
                        applyReturnEmphasis();
                    } else if (days[which] > 0) {
                        showReturnForPeriod(days[which], labels[which].toLowerCase(Locale.US));
                    } else {
                        askReturnDays();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** The figure the user picked (amount by default) is the large one, on top. */
    private void applyReturnEmphasis() {
        if (tvTotalPnl == null || tvTotalPct == null) return;
        // Without a percent yet, the amount is the only figure.
        boolean amountBig = tvTotalPct.getVisibility() != View.VISIBLE
                || prefs().getBoolean(PREF_RETURN_AMOUNT_BIG, true);
        TextView big = amountBig ? tvTotalPnl : tvTotalPct;
        TextView small = amountBig ? tvTotalPct : tvTotalPnl;
        big.setTextSize(22);
        small.setTextSize(13);
        ViewGroup parent = (ViewGroup) big.getParent();
        if (parent.indexOfChild(big) > parent.indexOfChild(small)) {
            parent.removeView(big);
            parent.addView(big, parent.indexOfChild(small));
        }
    }

    private void askReturnDays() {
        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Number of days (1 to 1825)");
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding / 2, padding, padding / 2);
        new LAlertDialogBuilder(requireContext())
                .setTitle("Custom period")
                .setView(input)
                .setPositiveButton("Show", (dialog, which) -> {
                    int value;
                    try {
                        value = Integer.parseInt(input.getText().toString().trim());
                    } catch (NumberFormatException e) {
                        value = 0;
                    }
                    if (value < 1 || value > 1825) {
                        AppLanguage.toast(getContext(), "Enter 1 to 1825 days",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    showReturnForPeriod(value, "last " + value + " days");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showReturnForPeriod(int days, String label) {
        if (userRef == null) return;
        AppLanguage.toast(getContext(), "Calculating...", Toast.LENGTH_SHORT).show();
        List<StockData> open = new ArrayList<>(stocks);
        userRef.child("closed-trades").get().addOnSuccessListener(snapshot -> {
            List<StockData> closed = new ArrayList<>();
            for (DataSnapshot child : snapshot.getChildren()) {
                StockData trade = child.getValue(StockData.class);
                if (trade != null) closed.add(trade);
            }
            AppExecutors.IO.execute(() -> {
                PeriodReturn result = PeriodReturn.calculate(open, closed, days);
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> showReturnResult(label, days, result));
            });
        }).addOnFailureListener(error -> {
            if (getContext() != null) {
                AppLanguage.toast(getContext(), "Couldn't load trades", Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showReturnResult(String label, int days, PeriodReturn r) {
        if (!isAdded() || getContext() == null) return;
        StringBuilder message = new StringBuilder();
        if (r.base <= 0) {
            message.append("There are no trades to measure in this period.");
        } else {
            message.append(String.format(Locale.US, "%s%.2f%%\n%s$%,.2f on $%,.2f\n\n",
                    r.percent >= 0 ? "+" : "-", Math.abs(r.percent),
                    r.pnl >= 0 ? "+" : "-", Math.abs(r.pnl), r.base));
            message.append(String.format(Locale.US,
                    "%d open positions and %d trades closed in the period.\n",
                    r.openCount, r.closedCount));
        }
        message.append("\nAn estimate from your trades. Cash and deposits are not included, ")
                .append("and a trade opened before the period is counted from its entry ")
                .append("when it closed inside it.");
        new LAlertDialogBuilder(requireContext())
                .setTitle("Return, " + label)
                .setMessage(message.toString())
                .setPositiveButton("OK", null)
                .setNeutralButton("Another period", (d, w) -> chooseReturnPeriod())
                .show();
    }

    private void updateSummary() {
        if (adapter != null) adapter.updatePortfolioSummary();
    }

    private void showPortfolioSummary(double invested, double marketValue, double totalPnl,
                                      double dailyPnl, double cash, int positionCount) {
        if (getActivity() == null || getView() == null) return;
        requestPortfolioBeta(cash);
        lastInvested = invested; lastMarketValue = marketValue; lastOpenPnl = totalPnl;
        lastDailyPnl = dailyPnl; lastCash = cash; lastPositionCount = positionCount;
        hasLastSummary = true;
        // Open positions only, against what was put into them. With closed trades (a setting):
        // all profit against portfolio value (stocks and cash) minus that profit.
        boolean withClosed = prefs().getBoolean(PREF_RETURN_WITH_CLOSED, false);
        double returnPnl = withClosed && realizedLoaded ? totalPnl + realizedPnl : totalPnl;
        double returnBase = withClosed ? marketValue + cash - returnPnl : invested;
        boolean showReturnPct = (!withClosed || realizedLoaded) && returnBase > 0;
        double totalPct = showReturnPct ? returnPnl / returnBase * 100.0 : 0.0;
        double previousValue = marketValue - dailyPnl;
        double dailyPct = previousValue > 0 ? dailyPnl / previousValue * 100.0 : 0.0;
        double portfolioValue = marketValue + cash;
        double largestPositionValue = 0;
        String largestSymbol = "";
        Map<String, Double> allocation = new LinkedHashMap<>();
        for (StockData stock : stocks) {
            if (stock == null || stock.buyPrice <= 0 || stock.tradeAmount <= 0) continue;
            double value = stock.valueNow();
            String positionName = stock.symbol == null || stock.symbol.trim().isEmpty()
                    ? "Position" : stock.symbol.trim();
            if (CryptoHelper.isCryptoSymbol(positionName)) {
                positionName = CryptoHelper.getShortName(positionName);
            }
            allocation.merge(positionName, value, Double::sum);
            if (value > largestPositionValue) {
                largestPositionValue = value;
                largestSymbol = stock.symbol;
            }
        }
        if (cash > 0) allocation.put("Cash", cash);
        double largestPercent = portfolioValue > 0
                ? largestPositionValue / portfolioValue * 100.0 : 0;
        String concentratedSymbol = largestSymbol;
        double concentratedPercent = largestPercent;

        getActivity().runOnUiThread(() -> {
            if (getView() == null) return;
            tvOpenCount.setText(String.format(Locale.US, "%d Open", positionCount));
            tvTotalInvested.setText(String.format(Locale.US, "$%,.2f", invested));
            tvCash.setText(String.format(Locale.US, "$%,.2f", cash));
            heroStocksUsd = portfolioValue;
            heroDailyPnl = dailyPnl;
            heroDailyPct = dailyPct;
            // Lets the funds screen add the stocks to the total savings.
            requireContext().getSharedPreferences(MainActivity.PREFS_NAME, android.content.Context.MODE_PRIVATE)
                    .edit().putFloat(FundsFragment.PREF_PORTFOLIO_VALUE_USD, (float) portfolioValue).apply();
            updateAssetAllocationChart(allocation);
            if (largestPercent >= CONCENTRATION_ALERT_PERCENT) {
                tvConcentrationAlert.setText(String.format(Locale.US,
                        "%s is %.1f%% of your portfolio",
                        concentratedSymbol, concentratedPercent));
                concentrationRiskCard.setVisibility(View.VISIBLE);
            } else {
                concentrationRiskCard.setVisibility(View.GONE);
            }
            setSignedAmount(tvTotalPnl, returnPnl);
            if (showReturnPct) {
                setSignedPercent(tvTotalPct, totalPct);
                tvTotalPct.setVisibility(View.VISIBLE);
            } else {
                tvTotalPct.setVisibility(View.GONE);
            }
            applyReturnEmphasis();
            setSignedAmount(tvDailyPnl, dailyPnl);
            setSignedPercent(tvDailyPct, dailyPct);
            renderHero();
        });
    }

    private void loadFearGreed() {
        FearGreedFetcher.fetch((score, rating, error) -> {
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (tvFearGreed == null) return;
                if (error != null || score < 0) {
                    tvFearGreed.setText("Fear & Greed (CNN): unavailable");
                    return;
                }
                String label = rating.isEmpty() ? "" : " – " + AppLanguage.tr(
                        Character.toUpperCase(rating.charAt(0)) + rating.substring(1).toLowerCase(Locale.US));
                tvFearGreed.setText("Fear & Greed (CNN): " + score + label);
            });
        });
    }

    private void updateAssetAllocationChart(Map<String, Double> allocation) {
        if (assetAllocationChart == null) return;
        assetAllocationChart.setAllocation(allocation);
        float density = getResources().getDisplayMetrics().density;
        int chartHeight = Math.round(Math.max(120f, allocation.size() * 20f + 16f) * density);
        ViewGroup.LayoutParams layoutParams = assetAllocationChart.getLayoutParams();
        if (layoutParams.height != chartHeight) {
            layoutParams.height = chartHeight;
            assetAllocationChart.setLayoutParams(layoutParams);
        }
    }

    private void setAssetAllocationExpanded(boolean expanded) {
        assetAllocationExpanded = expanded;
        if (portfolioDetailsContainer != null) {
            portfolioDetailsContainer.setVisibility(expanded ? View.VISIBLE : View.GONE);
        }
        assetAllocationArrow.animate().rotation(expanded ? 180f : 0f)
                .setDuration(180L).start();
        assetAllocationToggle.setContentDescription(expanded
                ? "Hide portfolio details"
                : "Show portfolio details");
    }

    private void requestPortfolioBeta(double cash) {
        if (tvPortfolioBeta == null || getContext() == null) return;
        List<StockData> positions = new ArrayList<>(stocks);
        positions.sort(Comparator.comparing(stock -> stock.symbol == null
                ? "" : stock.symbol.toUpperCase(Locale.US)));
        StringBuilder keyBuilder = new StringBuilder(String.format(Locale.US, "%.2f", cash));
        for (StockData stock : positions) {
            if (stock != null) {
                keyBuilder.append('|').append(stock.symbol).append(':')
                        .append(stock.tradeAmount).append(':').append(stock.buyPrice)
                        .append(':').append(stock.currentPrice);
            }
        }
        String requestKey = keyBuilder.toString();
        if (requestKey.equals(betaRequestKey)) return;
        betaRequestKey = requestKey;
        tvPortfolioBeta.setText("Portfolio beta vs. S&P 500: calculating");
        PortfolioBetaFetcher.fetch(positions, cash, (beta, error) -> {
            // The result arrives on a background thread, after the screen may have closed.
            android.app.Activity activity = getActivity();
            if (activity == null) return;
            activity.runOnUiThread(() -> {
                if (!isAdded() || tvPortfolioBeta == null || !requestKey.equals(betaRequestKey)) return;
                tvPortfolioBeta.setText(beta == null
                        ? "Portfolio beta vs. S&P 500: unavailable"
                        : String.format(Locale.US, "Portfolio beta vs. S&P 500: %.2f", beta));
            });
        });
    }

    private void setSignedAmount(TextView textView, double value) {
        textView.setText(String.format(Locale.US, "%s$%,.2f", value >= 0 ? "+" : "-", Math.abs(value)));
        textView.setTextColor(getResources().getColor(value >= 0 ? R.color.gain : R.color.loss,
                requireContext().getTheme()));
    }

    private void setSignedPercent(TextView textView, double value) {
        textView.setText(String.format(Locale.US, "%s%.2f%%", value >= 0 ? "+" : "-", Math.abs(value)));
        textView.setTextColor(getResources().getColor(value >= 0 ? R.color.gain : R.color.loss,
                requireContext().getTheme()));
    }

    private void showCashDialog() {
        if (userRef == null) return;
        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        input.setHint("Cash balance ($)");
        input.setText(String.format(Locale.US, "%.2f", cashBalance));
        input.setSelectAllOnFocus(true);

        AlertDialog dialog = new LAlertDialogBuilder(requireContext())
                .setTitle("Set portfolio cash")
                .setView(input)
                .setPositiveButton("Save", (ignoredDialog, which) -> {
                    String value = input.getText().toString().trim();
                    double newCash;
                    try {
                        newCash = Double.parseDouble(value);
                    } catch (NumberFormatException e) {
                        AppLanguage.toast(getContext(), "Enter a valid cash amount", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!Double.isFinite(newCash) || newCash < 0) {
                        AppLanguage.toast(getContext(), "Enter a valid non-negative cash amount",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    userRef.child("portfolio-cash").setValue(newCash)
                            .addOnFailureListener(error -> {
                                if (getContext() != null) {
                                    AppLanguage.toast(getContext(), "Failed to save cash: " + error.getMessage(),
                                            Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                            | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.show();
        input.requestFocus();
        input.selectAll();
        input.postDelayed(() -> {
            android.view.inputmethod.InputMethodManager keyboard =
                    (android.view.inputmethod.InputMethodManager) requireContext()
                            .getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) {
                keyboard.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }
        }, 150);
    }

    private void showPortfolioShareOptions() {
        new LAlertDialogBuilder(requireContext())
                .setTitle("Share trades")
                .setItems(new String[]{"Share full portfolio (live)", "Share one trade",
                        "Who sees my portfolio"}, (dialog, which) -> {
                    if (which == 0) {
                        chooseShareDestination("My Mogo Market portfolio",
                                new ArrayList<>(stocks), true);
                    } else if (which == 2) {
                        showLiveViewers();
                    } else if (stocks.isEmpty()) {
                        AppLanguage.toast(getContext(), "There are no open trades to share",
                                Toast.LENGTH_SHORT).show();
                    } else {
                        String[] tradeNames = new String[stocks.size()];
                        for (int i = 0; i < stocks.size(); i++) {
                            StockData stock = stocks.get(i);
                            tradeNames[i] = stock.symbol
                                    + (stock.name == null || stock.name.trim().isEmpty()
                                    ? "" : " — " + stock.name.trim());
                        }
                        new LAlertDialogBuilder(requireContext())
                                .setTitle("Choose a trade")
                                .setItems(tradeNames, (chooseDialog, index) ->
                                        chooseShareDestination(
                                                "Mogo Market trade: " + stocks.get(index).symbol,
                                                java.util.Collections.singletonList(stocks.get(index)),
                                                false))
                                .setNegativeButton("Cancel", null)
                                .show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void chooseShareDestination(String title, List<StockData> trades, boolean live) {
        String inside = live ? "Inside Mogo Market (updates live)" : "Inside Mogo Market";
        new LAlertDialogBuilder(requireContext())
                .setTitle("Share")
                .setItems(new String[]{inside, "Outside the app", "Both"}, (dialog, choice) -> {
                    if (choice == 0) {
                        promptRecipientEmail(title, trades, live, null);
                    } else if (choice == 1) {
                        shareAsPicture(title, trades, live);
                    } else if (choice == 2) {
                        promptRecipientEmail(title, trades, live,
                                () -> shareAsPicture(title, trades, live));
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void promptRecipientEmail(String title, List<StockData> trades, boolean live,
                                      @Nullable Runnable afterSend) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || currentUser.isAnonymous()) {
            AppLanguage.toast(getContext(), "Sign in to share inside Mogo Market",
                    Toast.LENGTH_LONG).show();
            if (afterSend != null) afterSend.run();
            return;
        }
        if (!live && trades.isEmpty()) {
            AppLanguage.toast(getContext(), "There are no open trades to share",
                    Toast.LENGTH_SHORT).show();
            if (afterSend != null) afterSend.run();
            return;
        }

        EditText emailInput = new EditText(requireContext());
        emailInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        emailInput.setSingleLine(true);
        emailInput.setHint("Recipient's Mogo Market email");
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        emailInput.setPadding(padding, padding / 2, padding, padding / 2);

        AlertDialog dialog = new LAlertDialogBuilder(requireContext())
                .setTitle("Send inside Mogo Market")
                .setMessage(live
                        ? "Enter the email address used by the recipient's Mogo Market account. "
                        + "They will see your portfolio and closed trades update live, "
                        + "until you stop sharing."
                        : "Enter the email address used by the recipient's Mogo Market account.")
                .setView(emailInput)
                .setPositiveButton("Send", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String email = emailInput.getText().toString().trim();
                    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                        emailInput.setError("Enter a valid email address");
                        return;
                    }
                    dialog.dismiss();
                    if (live) {
                        startLivePortfolioShare(email, afterSend);
                    } else {
                        sendInAppTradeShare(email, title, trades, afterSend);
                    }
                }));
        dialog.show();
    }

    private void sendInAppTradeShare(String recipientEmail, String title, List<StockData> trades,
                                     @Nullable Runnable afterSend) {
        List<Map<String, Object>> sharedTrades = new ArrayList<>();
        for (StockData stock : trades) {
            if (stock == null || stock.symbol == null || stock.buyPrice <= 0) continue;
            double current = stock.currentPrice > 0 ? stock.currentPrice : stock.buyPrice;
            // In today's units, so entry, price and shares agree after a split.
            double entry = stock.currentPrice > 0 ? stock.adjustedBuyPrice() : stock.buyPrice;
            double shares = PositionMath.quantity(entry, stock.tradeAmount, stock.shares);
            // Firebase rejects NaN and Infinity, which would fail the whole share.
            if (Double.isNaN(current) || Double.isInfinite(current)
                    || Double.isNaN(shares) || Double.isInfinite(shares)) continue;
            double pnl = stock.tradeAmount > 0
                    ? (current - entry) * shares : 0;
            Map<String, Object> trade = new LinkedHashMap<>();
            trade.put("symbol", stock.symbol);
            trade.put("name", stock.name == null ? "" : stock.name);
            trade.put("shares", shares);
            trade.put("entryPrice", entry);
            trade.put("currentPrice", current);
            trade.put("pnlAmount", pnl);
            trade.put("pnlPercent", PositionMath.gainPercent(entry, current));
            sharedTrades.add(trade);
        }
        if (sharedTrades.isEmpty()) {
            AppLanguage.toast(getContext(), "No valid trades to share", Toast.LENGTH_SHORT).show();
            if (afterSend != null) afterSend.run();
            return;
        }

        FirebaseUser sender = FirebaseAuth.getInstance().getCurrentUser();
        if (sender == null) {
            if (afterSend != null) afterSend.run();
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("senderUid", sender.getUid());
        payload.put("senderEmail", sender.getEmail() == null ? "" : sender.getEmail());
        payload.put("title", title);
        payload.put("trades", sharedTrades);
        payload.put("createdAt", System.currentTimeMillis());
        AppLanguage.toast(getContext(), "Sending trade...", Toast.LENGTH_SHORT).show();

        // 1. Find the recipient's uid through the email index (written by each user on login).
        FirebaseDatabase.getInstance().getReference("user-emails")
                .child(emailKey(recipientEmail)).get()
                .addOnSuccessListener(snapshot -> {
                    String recipientUid = snapshot.getValue(String.class);
                    if (recipientUid == null || recipientUid.isEmpty()) {
                        if (isAdded() && getContext() != null) {
                            AppLanguage.toast(getContext(), "No Mogo Market user found with "
                                    + "that email (they must open the updated app once)",
                                    Toast.LENGTH_LONG).show();
                        }
                        return;
                    }
                    // 2. Drop the share into the recipient's inbox.
                    DatabaseReference inbox = FirebaseDatabase.getInstance()
                            .getReference("trade-shares").child(recipientUid).push();
                    inbox.setValue(payload)
                            .addOnSuccessListener(unused -> {
                                if (!isAdded() || getContext() == null) return;
                                AppLanguage.toast(getContext(), "Trade shared inside Mogo Market",
                                        Toast.LENGTH_LONG).show();
                            })
                            .addOnFailureListener(error -> showShareError(error));
                })
                .addOnFailureListener(error -> showShareError(error));
        if (afterSend != null) afterSend.run();
    }

    /** Gives the recipient live, read-only access to this portfolio (see LivePortfolioShare). */
    private void startLivePortfolioShare(String recipientEmail, @Nullable Runnable afterSend) {
        FirebaseUser owner = FirebaseAuth.getInstance().getCurrentUser();
        if (owner == null) {
            if (afterSend != null) afterSend.run();
            return;
        }
        AppLanguage.toast(getContext(), "Sharing portfolio...", Toast.LENGTH_SHORT).show();
        FirebaseDatabase.getInstance().getReference("user-emails")
                .child(emailKey(recipientEmail)).get()
                .addOnSuccessListener(snapshot -> {
                    String recipientUid = snapshot.getValue(String.class);
                    if (recipientUid == null || recipientUid.isEmpty()) {
                        if (isAdded() && getContext() != null) {
                            AppLanguage.toast(getContext(), "No Mogo Market user found with "
                                            + "that email (they must open the updated app once)",
                                    Toast.LENGTH_LONG).show();
                        }
                        return;
                    }
                    if (recipientUid.equals(owner.getUid())) {
                        if (isAdded() && getContext() != null) {
                            AppLanguage.toast(getContext(), "That's your own account",
                                    Toast.LENGTH_SHORT).show();
                        }
                        return;
                    }
                    LivePortfolioShare.start(owner.getUid(), owner.getEmail(),
                                    recipientUid, recipientEmail)
                            .addOnSuccessListener(unused -> {
                                if (!isAdded() || getContext() == null) return;
                                AppLanguage.toast(getContext(), recipientEmail
                                                + " now sees your portfolio live",
                                        Toast.LENGTH_LONG).show();
                            })
                            .addOnFailureListener(this::showShareError);
                })
                .addOnFailureListener(this::showShareError);
        if (afterSend != null) afterSend.run();
    }

    /** Lists who can see this portfolio live; tap someone to stop sharing with them. */
    private void showLiveViewers() {
        FirebaseUser owner = FirebaseAuth.getInstance().getCurrentUser();
        if (owner == null || owner.isAnonymous()) {
            AppLanguage.toast(getContext(), "Sign in to share inside Mogo Market",
                    Toast.LENGTH_LONG).show();
            return;
        }
        LivePortfolioShare.viewersOf(owner.getUid()).get()
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded() || getContext() == null) return;
                    List<String> viewerUids = new ArrayList<>();
                    List<String> labels = new ArrayList<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        String email = child.child("email").getValue(String.class);
                        viewerUids.add(child.getKey());
                        labels.add(email == null || email.isEmpty() ? "Mogo Market user" : email);
                    }
                    if (viewerUids.isEmpty()) {
                        new LAlertDialogBuilder(requireContext())
                                .setTitle("Who sees my portfolio")
                                .setMessage("Your portfolio isn't shared live with anyone.")
                                .setPositiveButton("OK", null)
                                .show();
                        return;
                    }
                    new LAlertDialogBuilder(requireContext())
                            .setTitle("Who sees my portfolio")
                            .setItems(labels.toArray(new String[0]), (dialog, index) ->
                                    new LAlertDialogBuilder(requireContext())
                                            .setTitle("Stop sharing?")
                                            .setMessage(labels.get(index)
                                                    + " will no longer see your portfolio.")
                                            .setPositiveButton("Stop sharing", (d, w) ->
                                                    LivePortfolioShare.stop(owner.getUid(),
                                                                    viewerUids.get(index))
                                                            .addOnSuccessListener(unused -> {
                                                                if (!isAdded() || getContext() == null) return;
                                                                AppLanguage.toast(getContext(),
                                                                        "Stopped sharing with "
                                                                                + labels.get(index),
                                                                        Toast.LENGTH_SHORT).show();
                                                            })
                                                            .addOnFailureListener(this::showShareError))
                                            .setNegativeButton("Cancel", null)
                                            .show())
                            .setPositiveButton("Close", null)
                            .show();
                })
                .addOnFailureListener(this::showShareError);
    }

    private void showShareError(Exception error) {
        if (!isAdded() || getContext() == null) return;
        String message = error.getLocalizedMessage();
        if (message != null && message.toLowerCase(Locale.US).contains("permission")) {
            // The sharing rules (FIREBASE_RULES_TRADE_SHARING.md and
            // FIREBASE_RULES_LIVE_PORTFOLIO_SHARING.md) are missing in the Firebase console.
            message = "permission denied. The sharing rules are not published in Firebase "
                    + "(Realtime Database > Rules).";
        }
        AppLanguage.toast(getContext(), "Couldn't share trade: "
                        + (message == null ? "unknown error" : message),
                Toast.LENGTH_LONG).show();
    }

    /** Realtime Database keys can't contain '.', so emails are stored with ',' instead. */
    static String emailKey(String email) {
        return email.trim().toLowerCase(Locale.US).replace('.', ',');
    }

    /** Publishes email -> uid so other users can address a share to this account. */
    static void registerEmailIndex() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.isAnonymous() || user.getEmail() == null) return;
        FirebaseDatabase.getInstance().getReference("user-emails")
                .child(emailKey(user.getEmail())).setValue(user.getUid())
                .addOnSuccessListener(unused -> android.util.Log.i("TradeShare",
                        "Email index registered for " + user.getEmail()))
                .addOnFailureListener(error -> android.util.Log.e("TradeShare",
                        "Email index registration FAILED", error));
    }

    private void showIncomingTradeShares() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || currentUser.isAnonymous()) {
            AppLanguage.toast(getContext(), "Sign in to view shared trades", Toast.LENGTH_SHORT).show();
            return;
        }
        // Live portfolios first; if that node isn't readable yet, fall back to the old inbox only.
        LivePortfolioShare.sharedWith(currentUser.getUid()).get()
                .addOnSuccessListener(live -> showIncomingTradeShares(currentUser.getUid(), live))
                .addOnFailureListener(error -> showIncomingTradeShares(currentUser.getUid(), null));
    }

    private void showIncomingTradeShares(String myUid, @Nullable DataSnapshot live) {
        List<String> liveOwnerUids = new ArrayList<>();
        List<String> liveOwnerEmails = new ArrayList<>();
        if (live != null) {
            for (DataSnapshot child : live.getChildren()) {
                String email = child.child("ownerEmail").getValue(String.class);
                liveOwnerUids.add(child.getKey());
                liveOwnerEmails.add(email == null ? "" : email);
            }
        }
        FirebaseDatabase.getInstance().getReference("trade-shares")
                .child(myUid).get()
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded() || getContext() == null) return;
                    List<Map<?, ?>> shares = new ArrayList<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        Object value = child.getValue();
                        if (value instanceof Map) shares.add((Map<?, ?>) value);
                    }
                    // Newest first.
                    shares.sort((a, b) -> Double.compare(valueAsDouble(b.get("createdAt")),
                            valueAsDouble(a.get("createdAt"))));
                    if (shares.isEmpty() && liveOwnerUids.isEmpty()) {
                        new LAlertDialogBuilder(requireContext())
                                .setTitle("Shared with me")
                                .setMessage("No trades have been shared with you yet.")
                                .setPositiveButton("OK", null)
                                .show();
                        return;
                    }
                    int liveCount = liveOwnerUids.size();
                    String[] labels = new String[liveCount + shares.size()];
                    for (int i = 0; i < liveCount; i++) {
                        String owner = liveOwnerEmails.get(i);
                        labels[i] = "\u25CF LIVE  " + (owner.isEmpty() ? "Mogo Market user" : owner)
                                + " — full portfolio";
                    }
                    for (int i = 0; i < shares.size(); i++) {
                        Map<?, ?> share = shares.get(i);
                        String sender = valueAsString(share.get("senderEmail"));
                        String shareTitle = valueAsString(share.get("title"));
                        labels[liveCount + i] = (sender.isEmpty() ? "Mogo Market user" : sender) + " — "
                                + (shareTitle.isEmpty() ? "Shared trade" : shareTitle);
                    }
                    AlertDialog listDialog = new LAlertDialogBuilder(requireContext())
                            .setTitle("Shared with me")
                            .setItems(labels, (dialog, index) -> {
                                if (index < liveCount) {
                                    SharedPortfolioFragment.open(this, liveOwnerUids.get(index),
                                            liveOwnerEmails.get(index));
                                } else {
                                    showIncomingTradeDetails(shares.get(index - liveCount));
                                }
                            })
                            .setPositiveButton("Close", null)
                            .create();
                    listDialog.show();
                    if (liveCount > 0 && listDialog.getListView() != null) {
                        // Long-press a live portfolio to remove it from this list.
                        listDialog.getListView().setOnItemLongClickListener((parent, row, index, id) -> {
                            if (index >= liveCount) return false;
                            String owner = liveOwnerEmails.get(index);
                            new LAlertDialogBuilder(requireContext())
                                    .setTitle("Stop following?")
                                    .setMessage("You will no longer see "
                                            + (owner.isEmpty() ? "this" : owner + "'s")
                                            + " portfolio.")
                                    .setPositiveButton("Stop following", (d, w) -> {
                                        listDialog.dismiss();
                                        LivePortfolioShare.stop(liveOwnerUids.get(index), myUid)
                                                .addOnFailureListener(this::showShareError);
                                    })
                                    .setNegativeButton("Cancel", null)
                                    .show();
                            return true;
                        });
                    }
                })
                .addOnFailureListener(error -> {
                    if (isAdded() && getContext() != null) {
                        String message = error.getLocalizedMessage();
                        AppLanguage.toast(getContext(), "Couldn't load shared trades: "
                                        + (message == null ? "unknown error" : message),
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void showIncomingTradeDetails(Map<?, ?> share) {
        String sender = valueAsString(share.get("senderEmail"));
        String title = valueAsString(share.get("title"));
        List<TradeShareCard.Row> rows = new ArrayList<>();
        Object rawTrades = share.get("trades");
        if (rawTrades instanceof List) {
            for (Object item : (List<?>) rawTrades) {
                if (!(item instanceof Map)) continue;
                Map<?, ?> trade = (Map<?, ?>) item;
                TradeShareCard.Row row = new TradeShareCard.Row();
                row.symbol = valueAsString(trade.get("symbol"));
                row.name = valueAsString(trade.get("name"));
                row.shares = valueAsDouble(trade.get("shares"));
                row.entry = valueAsDouble(trade.get("entryPrice"));
                row.current = valueAsDouble(trade.get("currentPrice"));
                row.pnlAmount = valueAsDouble(trade.get("pnlAmount"));
                row.pnlPercent = valueAsDouble(trade.get("pnlPercent"));
                rows.add(row);
            }
        }
        android.widget.ImageView picture = new android.widget.ImageView(requireContext());
        picture.setImageBitmap(TradeShareCard.draw(title.isEmpty() ? "Shared trade" : title,
                sender.isEmpty() ? "Mogo Market user" : sender, rows, null, false));
        picture.setAdjustViewBounds(true);
        android.widget.ScrollView scroll = new android.widget.ScrollView(requireContext());
        scroll.addView(picture);
        new LAlertDialogBuilder(requireContext())
                .setView(scroll)
                .setPositiveButton("OK", null)
                .show();
    }

    private String valueAsString(Object value) {
        return value instanceof String ? ((String) value).trim() : "";
    }

    private double valueAsDouble(Object value) {
        return value instanceof Number ? ((Number) value).doubleValue() : 0.0;
    }

    private void shareAsPicture(String title, List<StockData> trades, boolean portfolio) {
        if (!isAdded() || getContext() == null) return;
        List<TradeShareCard.Row> rows = new ArrayList<>();
        for (StockData stock : trades) {
            if (stock != null) rows.add(TradeShareCard.row(stock));
        }
        try {
            TradeShareCard.share(requireContext(), TradeShareCard.draw(title, null, rows,
                    portfolio ? (double) cashBalance : null, portfolio), title);
        } catch (java.io.IOException | RuntimeException error) {
            AppLanguage.toast(getContext(), "No app is available to share this trade",
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onStockClick(String symbol) {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).showChartWithSymbol(symbol);
        }
    }

    @Override
    public boolean supportsTradeDetails() {
        return true;
    }

    @Override
    public void onStockDelete(String symbol, double soldAt, String exitReason,
                              double exitFees, double taxes) {
        if (userRef == null || symbol == null) return;
        String key = symbol.replace(":", "_");
        DatabaseReference dailyEventsRef = userRef.child("daily-trade-events");
        String eventKey = dailyEventsRef.push().getKey();
        if (eventKey == null) {
            AppLanguage.toast(getContext(), "Failed to record the closed trade", Toast.LENGTH_LONG).show();
            return;
        }
        DatabaseReference closedTradesRef = userRef.child("closed-trades");
        String closedTradeId = closedTradesRef.push().getKey();
        if (closedTradeId == null) {
            AppLanguage.toast(getContext(), "Failed to record the closed trade", Toast.LENGTH_LONG).show();
            return;
        }
        String closingSymbol = symbol;
        double split = 1;
        String currency = null;
        double quote = 0;
        for (StockData stock : stocks) {
            if (stock != null && symbol.equals(stock.symbol)) {
                split = stock.splitFactor;
                currency = stock.quoteCurrency;
                quote = stock.currentPrice;
            }
        }
        double splitAtSale = split;
        String currencyAtSale = currency;
        double quoteAtSale = quote;
        long closedAt = System.currentTimeMillis();
        userRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                // First run can see an empty local cache; succeed so Firebase retries with server data.
                if (currentData.getValue() == null) return Transaction.success(currentData);
                MutableData openTradeData = currentData.child("portfolio-stocks").child(key);
                StockData openTrade = openTradeData.getValue(StockData.class);
                if (openTrade == null || openTrade.buyPrice <= 0 || soldAt <= 0
                        || !Double.isFinite(soldAt)) return Transaction.abort();
                if (openTrade.symbol == null || openTrade.symbol.trim().isEmpty()) {
                    openTrade.symbol = closingSymbol;
                }

                if (!PositionMath.typedBeforeSplit(soldAt, quoteAtSale, splitAtSale)) {
                    openTrade.toTodaysUnits(splitAtSale);
                }
                double sellPrice = soldAt * PositionMath.unitFactor(currencyAtSale,
                        openTrade.buyPrice, soldAt);
                double saleProceeds = openTrade.tradeAmount > 0
                        ? openTrade.tradeAmount * sellPrice / openTrade.buyPrice
                        : 0;
                saleProceeds -= exitFees + taxes;
                if (!Double.isFinite(saleProceeds)) return Transaction.abort();

                openTrade.sellPrice = sellPrice;
                openTrade.exitReason = exitReason;
                openTrade.closedAt = closedAt;
                openTrade.exitFees = exitFees;
                openTrade.taxes = taxes;
                openTrade.closedTradeId = closedTradeId;
                DailyTradeEvent event = new DailyTradeEvent();
                event.closedTradeId = closedTradeId;
                event.symbol = openTrade.symbol;
                event.buyPrice = openTrade.buyPrice;
                event.sellPrice = openTrade.sellPrice;
                event.tradeAmount = openTrade.tradeAmount;
                event.profitLoss = StockData.calculateProfitLoss(openTrade);
                event.closedAt = closedAt;
                currentData.child("daily-trade-events").child(eventKey).setValue(event);

                MutableData closedTradesData = currentData.child("closed-trades");
                int symbolTradeCount = 0;
                for (MutableData existingTradeData : closedTradesData.getChildren()) {
                    StockData existingTrade = existingTradeData.getValue(StockData.class);
                    if (existingTrade != null && existingTrade.symbol != null
                            && existingTrade.symbol.equalsIgnoreCase(openTrade.symbol)) {
                        symbolTradeCount++;
                    }
                }
                openTrade.closedTradeId = closedTradeId;
                openTrade.tradeNumber = StockData.toRomanNumeral(symbolTradeCount + 1);
                closedTradesData.child(closedTradeId).setValue(openTrade);

                MutableData cashData = currentData.child("portfolio-cash");
                Double currentCash = cashData.getValue(Double.class);
                cashData.setValue((currentCash != null ? currentCash : 0.0) + saleProceeds);
                openTradeData.setValue(null);
                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(@Nullable DatabaseError error, boolean committed,
                                   @Nullable DataSnapshot currentData) {
                if (!isAdded() || getContext() == null) return;
                if (error != null) {
                    AppLanguage.toast(getContext(), "Failed to close trade: " + error.getMessage(),
                            Toast.LENGTH_LONG).show();
                } else if (!committed) {
                    AppLanguage.toast(getContext(), "Open trade was not found", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    @Override
    public void onStockEdit(StockData updatedStock, String oldSymbol) {
        if (userRef == null || updatedStock.symbol == null || updatedStock.symbol.trim().isEmpty()) return;
        if (oldSymbol == null) return;
        String oldKey = updatedStock.firebaseKey != null
                && !updatedStock.firebaseKey.trim().isEmpty()
                ? updatedStock.firebaseKey : oldSymbol.replace(":", "_");
        String newKey = updatedStock.symbol.replace(":", "_");
        userRef.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override
            public Transaction.Result doTransaction(@NonNull MutableData currentData) {
                // First run can see an empty local cache; succeed so Firebase retries with server data.
                if (currentData.getValue() == null) return Transaction.success(currentData);
                MutableData portfolio = currentData.child("portfolio-stocks");
                MutableData oldData = portfolio.child(oldKey);
                StockData previousStock = oldData.getValue(StockData.class);
                if (previousStock == null) return Transaction.abort();
                if (!oldKey.equals(newKey) && portfolio.child(newKey).getValue() != null) {
                    return Transaction.abort();
                }
                MutableData cashData = currentData.child("portfolio-cash");
                Double storedCash = cashData.getValue(Double.class);
                double cash = storedCash != null ? storedCash : 0.0;
                // The edit dialog rounds to cents; ignore sub-cent differences so editing only
                // the date does not look like an investment change that needs cash.
                boolean investmentChanged =
                        Math.abs(previousStock.tradeAmount - updatedStock.tradeAmount) >= 0.005
                        || Math.abs(previousStock.entryFees - updatedStock.entryFees) >= 0.005;
                if (!investmentChanged) {
                    updatedStock.tradeAmount = previousStock.tradeAmount;
                    updatedStock.entryFees = previousStock.entryFees;
                }
                double availableCash = cash;
                if (investmentChanged) {
                    availableCash += previousStock.tradeAmount + previousStock.entryFees
                            - updatedStock.tradeAmount - updatedStock.entryFees;
                    if (!Double.isFinite(availableCash) || availableCash < -0.005) {
                        return Transaction.abort();
                    }
                }
                if (!oldKey.equals(newKey)) oldData.setValue(null);
                portfolio.child(newKey).setValue(updatedStock);
                if (investmentChanged) cashData.setValue(Math.max(0, availableCash));
                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(@Nullable DatabaseError error, boolean committed,
                                   @Nullable DataSnapshot currentData) {
                if (!isAdded() || getContext() == null) return;
                if (error != null) {
                    AppLanguage.toast(getContext(), "Failed to update trade: " + error.getMessage(),
                            Toast.LENGTH_LONG).show();
                } else if (!committed) {
                    AppLanguage.toast(getContext(),
                            "Trade update failed. Check the cash balance and ticker.",
                            Toast.LENGTH_LONG).show();
                } else {
                    updatedStock.firebaseKey = newKey;
                    AppLanguage.toast(getContext(), "Trade updated successfully",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    @Override
    public void onManageScreenshots(StockData stock) {
        if (stock == null || stock.symbol == null) return;
        String key = stock.firebaseKey != null && !stock.firebaseKey.trim().isEmpty()
                ? stock.firebaseKey : stock.symbol.replace(":", "_");
        showScreenshotMenu(stock, "portfolio-stocks/" + key);
    }

    private void showScreenshotMenu(StockData trade, String tradePath) {
        List<String> urls = trade.screenshotUrls == null
                ? new ArrayList<>() : new ArrayList<>(trade.screenshotUrls);
        List<String> choices = new ArrayList<>();
        choices.add("Add screenshot");
        for (int i = 0; i < urls.size(); i++) choices.add("View screenshot " + (i + 1));
        new LAlertDialogBuilder(requireContext())
                .setTitle("Trade screenshots")
                .setItems(choices.toArray(new String[0]), (dialog, index) -> {
                    if (index == 0) {
                        pendingScreenshotPath = tradePath;
                        screenshotPicker.launch("image/*");
                    } else {
                        openScreenshot(urls.get(index - 1));
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void uploadScreenshot(Uri uri) {
        Context context = getContext();
        if (uri == null || pendingScreenshotPath == null || userRef == null
                || context == null || !isAdded()) return;
        String tradePath = pendingScreenshotPath;
        pendingScreenshotPath = null;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        Context appContext = context.getApplicationContext();
        TradeScreenshotStorage.saveAndAttach(appContext, uri,
                userRef, tradePath, (success, message) -> {
                    AppLanguage.toast(appContext, message,
                            success ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                });
    }

    private void openScreenshot(String url) {
        TradeScreenshotStorage.open(getContext(), url);
    }

    @Override
    public void onDestroyView() {
        if (portfolioStocksRef != null && stocksListener != null) {
            portfolioStocksRef.removeEventListener(stocksListener);
        }
        if (userRef != null && cashListener != null) {
            userRef.child("portfolio-cash").removeEventListener(cashListener);
        }
        if (userRef != null && closedTradesListener != null) {
            userRef.child("closed-trades").removeEventListener(closedTradesListener);
        }
        closedTradesListener = null;
        if (userRef != null && fundsListener != null) {
            userRef.child("funds").removeEventListener(fundsListener);
        }
        fundsListener = null;
        assetsCard = null;
        tvHeroTitle = null;
        recyclerView = null;
        adapter = null;
        super.onDestroyView();
    }
}
