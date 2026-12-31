package com.mogomarket.app;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;

import org.json.JSONObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * "קופות גמל ופנסיה": the user's long-term savings next to the stock portfolio.
 * Funds come from a הר הכסף Excel export or are added by fund number; returns, fees and the
 * comparison with similar funds come from the server (functions/funds.js).
 */
public class FundsFragment extends Fragment {

    public static final String PREF_PORTFOLIO_VALUE_USD = "portfolio_value_usd";
    public static final String PREF_FUNDS_TOTAL_ILS = "funds_total_ils";
    static final String PREF_USD_ILS = "usd_ils_rate";
    private static final long STALE_MS = 3L * 24 * 60 * 60 * 1000;

    private static final int[] PALETTE = {
            0xFF22D3EE, 0xFF34D399, 0xFFFFB84D, 0xFFA78BFA, 0xFFF472B6,
            0xFF60A5FA, 0xFFFB923C, 0xFF4ADE80, 0xFFE879F9, 0xFF94A3B8
    };

    private final ExecutorService io = AppExecutors.create(1);
    private final List<SavingsFund> funds = new ArrayList<>();

    private DatabaseReference fundsRef;
    private ValueEventListener fundsListener;
    private boolean autoRefreshDone;
    private boolean refreshing;
    private double usdIls = Double.NaN;

    private TextView tvTotal, tvAsOf, tvStocksIls, tvCombined, tvExposure, tvFeeAlert, tvEmpty;
    private View cardFeeAlert, allocationSection;
    private FundAllocationBarView allocationBar;
    private LinearLayout allocationLegend, list;
    private TextView btnRefresh;
    private TextView tvReturn, tvListTitle;
    private View btnImport;
    private Dialog detailsDialog;
    private boolean moreExpanded;

    private final ActivityResultLauncher<String[]> pickFile =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::importFile);

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_funds, container, false);
        Ui.capContent(((ViewGroup) view).getChildAt(0), 12);
        AppLanguage.applyDirection(view);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        tvTotal = view.findViewById(R.id.tvFundsTotal);
        tvAsOf = view.findViewById(R.id.tvFundsAsOf);
        tvStocksIls = view.findViewById(R.id.tvStocksIls);
        tvCombined = view.findViewById(R.id.tvCombinedTotal);
        tvExposure = view.findViewById(R.id.tvWeightedExposure);
        tvFeeAlert = view.findViewById(R.id.tvFeeAlert);
        tvEmpty = view.findViewById(R.id.tvFundsEmpty);
        cardFeeAlert = view.findViewById(R.id.cardFeeAlert);
        allocationSection = view.findViewById(R.id.allocationSection);
        allocationBar = view.findViewById(R.id.fundAllocationBar);
        allocationLegend = view.findViewById(R.id.allocationLegend);
        list = view.findViewById(R.id.fundsList);
        btnRefresh = view.findViewById(R.id.btnFundsRefresh);
        tvReturn = view.findViewById(R.id.tvFundsReturn);
        tvListTitle = view.findViewById(R.id.tvFundsListTitle);
        btnImport = view.findViewById(R.id.btnImportHarHakesef);

        android.widget.CompoundButton showInPortfolio = view.findViewById(R.id.cbShowInPortfolio);
        showInPortfolio.setChecked(prefs().getBoolean(AssetsOverview.PREF_SHOW_CARD, false));
        showInPortfolio.setOnCheckedChangeListener((button, checked) ->
                prefs().edit().putBoolean(AssetsOverview.PREF_SHOW_CARD, checked).apply());

        moreExpanded = false;
        TextView moreToggle = view.findViewById(R.id.tvMoreToggle);
        View moreSection = view.findViewById(R.id.moreSection);
        moreToggle.setOnClickListener(v -> {
            moreExpanded = !moreExpanded;
            moreSection.setVisibility(moreExpanded ? View.VISIBLE : View.GONE);
            moreToggle.setText(moreExpanded ? "More info  ▲" : "More info  ▼");
        });

        btnRefresh.setOnClickListener(v -> refreshFromServer(false));
        view.findViewById(R.id.btnAddFund).setOnClickListener(v -> showEditDialog(null));
        view.findViewById(R.id.btnImportHarHakesef).setOnClickListener(v -> showImportHelp());

        SharedPreferences prefs = prefs();
        view.findViewById(R.id.btnFundsBack).setOnClickListener(
                v -> androidx.navigation.Navigation.findNavController(v).popBackStack());
        float cachedRate = prefs.getFloat(PREF_USD_ILS, 0f);
        if (cachedRate > 0) usdIls = cachedRate;
        loadUsdIls();

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            tvEmpty.setText("Sign in to an account to save funds.");
            return;
        }
        fundsRef = FirebaseDatabase.getInstance().getReference("users")
                .child(user.getUid()).child("funds");
        fundsListener = new ValueEventListener() {
            @Override
            @SuppressWarnings("unchecked")
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                funds.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Object value = child.getValue();
                    if (value instanceof Map) {
                        funds.add(SavingsFund.fromMap(child.getKey(), (Map<String, Object>) value));
                    }
                }
                funds.sort((a, b) -> Double.compare(b.currentValue(), a.currentValue()));
                render();
                maybeAutoRefresh();
                resolvePendingDeposits();
                if (getContext() != null && !funds.isEmpty()) {
                    FundUpdateWorker.schedule(getContext().getApplicationContext());
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                toast("Could not read the funds: " + error.getMessage());
            }
        };
        fundsRef.addValueEventListener(fundsListener);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (detailsDialog != null) detailsDialog.dismiss();
        detailsDialog = null;
        if (fundsRef != null && fundsListener != null) fundsRef.removeEventListener(fundsListener);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    private SharedPreferences prefs() {
        return requireContext().getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE);
    }

    // ---- screen -----------------------------------------------------------------------------

    private void render() {
        if (getView() == null) return;
        double total = 0;
        int latestPeriod = 0;
        double exposureWeight = 0, stockSum = 0, foreignSum = 0;
        Map<String, Double> byTrack = new LinkedHashMap<>();
        double returnWeight = 0, returnSum = 0;
        int returnCount = 0;
        List<String> feeAlerts = new ArrayList<>();
        for (SavingsFund f : funds) {
            double value = f.currentValue();
            total += value;
            byTrack.merge(f.trackLabel(), value, Double::sum);
            if (f.market != null && !Double.isNaN(f.market.return12m) && value > 0) {
                returnWeight += value;
                returnSum += value * f.market.return12m;
                returnCount++;
            }
            if (f.market != null) {
                latestPeriod = Math.max(latestPeriod, f.market.estimatedPeriod > 0
                        ? f.market.estimatedPeriod : f.market.period);
                if (!Double.isNaN(f.market.stockExposure) && value > 0) {
                    exposureWeight += value;
                    stockSum += value * f.market.stockExposure;
                    foreignSum += value * (Double.isNaN(f.market.foreignExposure) ? 0 : f.market.foreignExposure);
                }
            }
            if (f.feeAboveAverage()) {
                feeAlerts.add(String.format(Locale.US, "• %s: %.2f%% (track average %.2f%%)",
                        f.displayName(), f.effectiveFee(), f.market.peerAvgFee));
            }
        }
        prefs().edit().putFloat(PREF_FUNDS_TOTAL_ILS, (float) total).apply();

        tvTotal.setText(ils(total));
        // An estimate from the funds' published returns, weighted by value. Not the user's profit.
        tvReturn.setVisibility(returnWeight > 0 ? View.VISIBLE : View.GONE);
        if (returnWeight > 0) {
            double yearly = returnSum / returnWeight;
            tvReturn.setText("Funds 12-month return (estimate): "
                    + String.format(Locale.US, "‎%s%.2f%%", yearly > 0 ? "+" : "", yearly)
                    + (returnCount < funds.size()
                    ? " · based on " + returnCount + " of " + funds.size() + " funds" : ""));
            tvReturn.setTextColor(color(yearly < 0 ? R.color.pf_ff7279 : R.color.pf_34d399));
        }
        tvListTitle.setText(funds.isEmpty() ? "My funds" : "My funds (" + funds.size() + ")");
        btnImport.setVisibility(funds.isEmpty() ? View.VISIBLE : View.GONE);
        tvAsOf.setText(funds.isEmpty() ? "" : latestPeriod > 0
                ? funds.size() + " funds · estimate based on data from " + SavingsFund.periodLabel(latestPeriod)
                : funds.size() + " funds · based on the balances entered");

        double stocksUsd = prefs().getFloat(PREF_PORTFOLIO_VALUE_USD, 0f);
        if (stocksUsd > 0 && !Double.isNaN(usdIls)) {
            double stocksIls = stocksUsd * usdIls;
            tvStocksIls.setText(String.format(Locale.US, "Stock portfolio: $%,.0f ≈ %s (rate %.3f)",
                    stocksUsd, ils(stocksIls), usdIls));
            tvCombined.setText("Total including stocks: " + ils(total + stocksIls));
            if (total + stocksIls > 0) {
                tvCombined.append(String.format(Locale.US, "\nLong-term savings %.0f%% · stocks %.0f%%",
                        total / (total + stocksIls) * 100, stocksIls / (total + stocksIls) * 100));
            }
        } else if (stocksUsd > 0) {
            tvStocksIls.setText(String.format(Locale.US, "Stock portfolio: $%,.0f (waiting for the dollar rate)", stocksUsd));
            tvCombined.setText("");
        } else {
            tvStocksIls.setText("The stock portfolio will appear here after you open the Portfolio screen.");
            tvCombined.setText("");
        }
        tvExposure.setText(exposureWeight > 0 ? String.format(Locale.US,
                "Weighted exposure of the funds: stocks %.0f%% · abroad %.0f%%",
                stockSum / exposureWeight, foreignSum / exposureWeight) : "");

        cardFeeAlert.setVisibility(feeAlerts.isEmpty() ? View.GONE : View.VISIBLE);
        if (!feeAlerts.isEmpty()) {
            tvFeeAlert.setText("⚠ Management fees above the track average:\n" + String.join("\n", feeAlerts)
                    + "\nYou can ask the fund for a reduction, or consider moving to a cheaper fund on the same track.");
        }

        renderAllocation(byTrack, total);
        tvEmpty.setVisibility(funds.isEmpty() ? View.VISIBLE : View.GONE);

        list.removeAllViews();
        for (int i = 0; i < funds.size(); i++) list.addView(fundCard(funds.get(i), i));
    }

    private void renderAllocation(Map<String, Double> byTrack, double total) {
        allocationSection.setVisibility(total > 0 && funds.size() > 0 ? View.VISIBLE : View.GONE);
        if (total <= 0) return;
        List<Map.Entry<String, Double>> entries = new ArrayList<>(byTrack.entrySet());
        entries.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        double[] values = new double[entries.size()];
        int[] colors = new int[entries.size()];
        allocationLegend.removeAllViews();
        for (int i = 0; i < entries.size(); i++) {
            values[i] = entries.get(i).getValue();
            colors[i] = PALETTE[i % PALETTE.length];
            TextView row = text(String.format(Locale.US, "●  %s  %.1f%% · %s", entries.get(i).getKey(),
                    values[i] / total * 100, ils(values[i])), 12, R.color.pf_e6ddf4, false);
            row.setTextColor(colors[i]);
            allocationLegend.addView(row);
        }
        allocationBar.setParts(values, colors);
    }

    /** The short card in the list: name, value, 12-month return and fee. Tap for the rest. */
    private View fundCard(SavingsFund f, int index) {
        int accent = index % 2 == 0 ? color(R.color.pf_22d3ee) : color(R.color.pf_ffb84d);
        MaterialCardView card = card((accent & 0x00FFFFFF) | 0x55000000);
        card.setOnClickListener(v -> showDetails(f));
        LinearLayout box = box(card);

        TextView value = text(ils(f.currentValue()), 17, R.color.pf_ffffff, true);
        TextView name = text(f.displayName(), 16, R.color.pf_ffffff, true);
        name.setTextColor(accent);
        box.addView(row(value, name));
        box.addView(text(f.trackLabel() + (f.active ? "" : " · inactive"), 12, R.color.pf_8d9aae, false));

        SavingsFund.Market m = f.market;
        double yearly = m == null ? Double.NaN : m.return12m;
        double fee = f.effectiveFee();
        String feeText = Double.isNaN(fee) ? "" : String.format(Locale.US, "Management fee %.2f%%%s", fee,
                f.feeAboveAverage() ? " ▲" : "");
        TextView feeView = text(feeText, 13,
                f.feeAboveAverage() ? R.color.pf_ff7279 : R.color.pf_e6ddf4, false);
        TextView yieldView = text(Double.isNaN(yearly) ? "" : pct("12 months", yearly), 13,
                yearly < 0 ? R.color.pf_ff7279 : R.color.pf_34d399, false);
        LinearLayout stats = row(feeView, yieldView);
        stats.setPadding(0, dp(6), 0, 0);
        box.addView(stats);

        String problem = dataProblem(f);
        if (problem != null) box.addView(text(problem, 12, R.color.pf_ffb84d, false));
        return card;
    }

    /** Why a fund has no returns to show, or null when it has them. */
    @Nullable
    private String dataProblem(SavingsFund f) {
        SavingsFund.Market m = f.market;
        if (f.fundId <= 0) return "The fund number is missing, so there are no returns. Open the fund and link it.";
        if (m == null) return "Waiting for data from the server. Tap \"Refresh\".";
        if (m.notFound) return "Fund number " + f.fundId + " was not found. Check the number.";
        if (!m.error.isEmpty() && m.period == 0) return "Update failed: " + m.error;
        return null;
    }

    // ---- fund details -----------------------------------------------------------------------

    /** Full screen: the money first, then how the fund performs, then everything else. */
    private void showDetails(SavingsFund f) {
        Context ctx = requireContext();
        Dialog dialog = new Dialog(ctx, android.R.style.Theme_Black_NoTitleBar);
        detailsDialog = dialog;

        LinearLayout page = new LinearLayout(ctx);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(12), dp(10), dp(12), dp(40));

        TextView back = text("←", 26, R.color.pf_ffffff, false);
        back.setContentDescription("Back to the funds list");
        back.setPadding(dp(8), 0, dp(16), 0);
        back.setOnClickListener(v -> dialog.dismiss());
        LinearLayout header = row(back, text(f.displayName(), 19, R.color.pf_ffffff, true));
        header.setPadding(0, 0, 0, dp(10));
        page.addView(header);

        MaterialCardView hero = card(0x66FFB84D);
        LinearLayout heroBox = box(hero);
        heroBox.addView(text("Estimated value", 13, R.color.pf_8d9aae, false));
        heroBox.addView(text(ils(f.currentValue()), 32, R.color.pf_ffffff, true));
        page.addView(hero);

        SavingsFund.Market m = f.market;
        String problem = dataProblem(f);
        MaterialCardView performance = card(color(R.color.pf_1e2a3a));
        LinearLayout perf = box(performance);
        perf.addView(text("How the fund performs", 15, R.color.pf_63d7f2, true));
        if (problem != null) {
            perf.addView(text(problem, 13, R.color.pf_ffb84d, false));
        } else {
            addPercent(perf, "Month " + SavingsFund.periodLabel(m.period), m.monthlyYield);
            addPercent(perf, "Year to date", m.ytdYield);
            addPercent(perf, "12 months", m.return12m);
            addPercent(perf, "Annual average, 3 years", m.avgAnnual3y);
            addPercent(perf, "Track average, year to date", m.peerAvgYtd);
            addPercent(perf, "Track average, 3 years", m.peerAvgAnnual3y);
            if (m.peerCount > 0 && m.rank3y > 0 && m.ranked3y > 0) {
                addLine(perf, "Rank in track (3 years)", "Place " + m.rank3y + " of " + m.ranked3y,
                        R.color.pf_e6ddf4);
            }
        }
        page.addView(performance);

        double fee = f.effectiveFee();
        if (!Double.isNaN(fee)) {
            MaterialCardView fees = card(color(R.color.pf_1e2a3a));
            LinearLayout box = box(fees);
            box.addView(text("Management fees", 15, R.color.pf_63d7f2, true));
            addLine(box, Double.isNaN(f.feeBalance) ? "On balance (fund average)" : "On balance",
                    String.format(Locale.US, "%.2f%%", fee),
                    f.feeAboveAverage() ? R.color.pf_ff7279 : R.color.pf_e6ddf4);
            if (!Double.isNaN(f.feeDeposit)) {
                addLine(box, "On deposits", String.format(Locale.US, "%.2f%%", f.feeDeposit), R.color.pf_e6ddf4);
            }
            if (m != null && !Double.isNaN(m.peerAvgFee)) {
                addLine(box, "Track average", String.format(Locale.US, "%.2f%%", m.peerAvgFee),
                        R.color.pf_e6ddf4);
            }
            page.addView(fees);
        }

        MaterialCardView about = card(color(R.color.pf_1e2a3a));
        LinearLayout info = box(about);
        info.addView(text("More about the fund", 15, R.color.pf_63d7f2, true));
        String company = !f.company.isEmpty() ? f.company : m != null ? m.company : "";
        addLine(info, "Type", SavingsFund.kindLabel(f.kind), R.color.pf_e6ddf4);
        if (!company.isEmpty()) info.addView(text("Company: " + company, 13, R.color.pf_e6ddf4, false));
        info.addView(text("Track: " + f.trackLabel(), 13, R.color.pf_e6ddf4, false));
        if (f.fundId > 0) addLine(info, "Fund number", String.valueOf(f.fundId), R.color.pf_e6ddf4);
        if (m != null) {
            addPercent(info, "TA-125 index, 12 months", m.ta125R12m);
            addPercent(info, "S&P 500 in dollars, 12 months", m.sp500R12m);
            if (!m.peerTopText.isEmpty()) {
                info.addView(text("Top funds in the track (3-year average):\n" + m.peerTopText,
                        12, R.color.pf_8d9aae, false));
            }
        }
        if (f.balancePeriod > 0 && m != null && m.estimatedPeriod > f.balancePeriod) {
            info.addView(text(String.format(Locale.US, "Balance entered %s (%s), estimated to %s",
                    ils(f.balance), SavingsFund.periodLabel(f.balancePeriod),
                    SavingsFund.periodLabel(m.estimatedPeriod)), 12, R.color.pf_8d9aae, false));
        }
        page.addView(about);

        com.google.android.material.button.MaterialButton edit =
                new com.google.android.material.button.MaterialButton(ctx);
        edit.setText("Edit fund");
        edit.setOnClickListener(v -> {
            dialog.dismiss();
            showEditDialog(f);
        });
        page.addView(edit);

        ScrollView scroll = new ScrollView(ctx);
        scroll.setBackgroundColor(color(R.color.pf_07080b));
        scroll.setFitsSystemWindows(true);
        scroll.addView(page);
        dialog.setContentView(scroll);
        dialog.show();
        if (dialog.getWindow() != null) AppLanguage.attach(dialog.getWindow().getDecorView());
    }

    private MaterialCardView card(int strokeColor) {
        MaterialCardView card = new MaterialCardView(requireContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        card.setCardBackgroundColor(color(R.color.pf_0c1018));
        card.setRadius(dp(20));
        card.setCardElevation(0);
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(strokeColor);
        return card;
    }

    private LinearLayout box(MaterialCardView card) {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.addView(box);
        return box;
    }

    /** One line: {@code left} takes its own width, {@code right} fills the rest, aligned right. */
    private LinearLayout row(TextView left, TextView right) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        left.setPadding(left.getPaddingLeft(), dp(2), Math.max(left.getPaddingRight(), dp(8)), 0);
        row.addView(left, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return row;
    }

    private void addLine(LinearLayout parent, String label, String value, int valueColor) {
        LinearLayout line = row(text(value, 14, valueColor, false),
                text(label, 14, R.color.pf_e6ddf4, false));
        line.setPadding(0, dp(5), 0, dp(5));
        parent.addView(line);
    }

    private void addPercent(LinearLayout parent, String label, double v) {
        if (Double.isNaN(v)) return;
        // Left-to-right mark, so the sign stays before the number.
        addLine(parent, label, String.format(Locale.US, "‎%s%.2f%%", v > 0 ? "+" : "", v),
                v < 0 ? R.color.pf_ff7279 : R.color.pf_34d399);
    }

    // ---- server -----------------------------------------------------------------------------

    private void maybeAutoRefresh() {
        if (autoRefreshDone) return;
        long now = System.currentTimeMillis();
        for (SavingsFund f : funds) {
            if (f.fundId <= 0) continue;
            long at = f.market == null ? 0 : Math.max(f.market.updatedAt, f.market.checkedAt);
            if (now - at > STALE_MS) {
                autoRefreshDone = true;
                refreshFromServer(true);
                return;
            }
        }
        autoRefreshDone = true;
    }

    private void refreshFromServer(boolean silent) {
        if (refreshing || fundsRef == null) return;
        refreshing = true;
        btnRefresh.setText("Updating…");
        FirebaseFunctions.getInstance().getHttpsCallable("fundsRefresh")
                .withTimeout(300, TimeUnit.SECONDS)
                .call(new HashMap<String, Object>())
                .addOnCompleteListener(task -> {
                    refreshing = false;
                    if (getView() == null) return;
                    btnRefresh.setText("Refresh data");
                    if (task.isSuccessful()) {
                        Object data = task.getResult().getData();
                        if (!silent && data instanceof Map) {
                            Map<?, ?> r = (Map<?, ?>) data;
                            toast("Updated " + r.get("updated") + " funds"
                                    + (SavingsFund.num(r.get("notFound"), 0) > 0
                                    ? ", " + r.get("notFound") + " not found" : ""));
                        }
                    } else if (!silent) {
                        toast(serverError(task.getException()));
                    }
                });
    }

    private static String serverError(@Nullable Exception e) {
        if (e instanceof FirebaseFunctionsException) {
            FirebaseFunctionsException.Code code = ((FirebaseFunctionsException) e).getCode();
            if (code == FirebaseFunctionsException.Code.NOT_FOUND) {
                return "The funds functions are not installed on the server yet (firebase deploy --only functions).";
            }
            if (code == FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED) {
                return "You reached today's update limit. The data also updates automatically.";
            }
            if (code == FirebaseFunctionsException.Code.UNAUTHENTICATED) {
                return "Sign in to an account.";
            }
            return "Server error: " + e.getMessage();
        }
        return "No connection to the server" + (e != null && e.getMessage() != null ? ": " + e.getMessage() : "");
    }

    private interface LookupCallback {
        void onResults(List<Map<String, Object>> results);
    }

    @SuppressWarnings("unchecked")
    private void lookup(Map<String, Object> request, LookupCallback callback) {
        FirebaseFunctions.getInstance().getHttpsCallable("fundsLookup")
                .withTimeout(60, TimeUnit.SECONDS)
                .call(request)
                .addOnCompleteListener(task -> {
                    if (getView() == null) return;
                    if (!task.isSuccessful()) {
                        toast(serverError(task.getException()));
                        return;
                    }
                    List<Map<String, Object>> out = new ArrayList<>();
                    Object data = task.getResult().getData();
                    if (data instanceof Map && ((Map<?, ?>) data).get("results") instanceof List) {
                        for (Object o : (List<Object>) ((Map<?, ?>) data).get("results")) {
                            if (o instanceof Map) out.add((Map<String, Object>) o);
                        }
                    }
                    callback.onResults(out);
                });
    }

    private void loadUsdIls() {
        io.execute(() -> {
            try {
                String json = YahooQuoteFallback.finnhubQuoteJson("OANDA:USD_ILS");
                if (json == null) return;
                double rate = new JSONObject(json).optDouble("c", Double.NaN);
                if (!(rate > 1 && rate < 10)) return;
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    if (getView() == null) return;
                    usdIls = rate;
                    prefs().edit().putFloat(PREF_USD_ILS, (float) rate).apply();
                    render();
                });
            } catch (Exception ignored) {
                // The cached rate (or no combined total) is shown instead.
            }
        });
    }

    // ---- add / edit -------------------------------------------------------------------------

    private void showEditDialog(@Nullable SavingsFund existing) {
        if (fundsRef == null) {
            toast("Sign in to an account.");
            return;
        }
        Context ctx = requireContext();
        SavingsFund f = existing != null ? existing : new SavingsFund();

        LinearLayout form = new LinearLayout(ctx);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        // Finding the fund is only needed for a new one, or one that is not linked yet.
        boolean needsSearch = f.fundId <= 0;

        // Step 1: find the fund. The rest of its details are filled from the result.
        LinearLayout finder = new LinearLayout(ctx);
        finder.setOrientation(LinearLayout.VERTICAL);
        finder.setVisibility(needsSearch ? View.VISIBLE : View.GONE);
        form.addView(finder);
        EditText etSearch = field(finder, "Step 1: search for the fund by name or number", f.name,
                InputType.TYPE_CLASS_TEXT);
        TextView search = text("🔍 Search", 15, R.color.pf_22d3ee, true);
        search.setPadding(0, dp(8), 0, dp(8));
        finder.addView(search);
        TextView selected = text("", 14, R.color.pf_34d399, true);
        selected.setVisibility(View.GONE);
        form.addView(selected);

        // Step 2: how much money is in it.
        EditText etBalance = field(form, needsSearch && existing == null
                        ? "Step 2: how much money is in it? (₪)" : "Balance (₪)",
                f.balance > 0 ? plain(f.balance) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);

        TextView detailsToggle = text("+ More details (optional)", 14, R.color.pf_8d9aae, false);
        detailsToggle.setPadding(0, dp(12), 0, dp(8));
        form.addView(detailsToggle);
        LinearLayout details = new LinearLayout(ctx);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setVisibility(View.GONE);
        form.addView(details);
        detailsToggle.setOnClickListener(v -> details.setVisibility(
                details.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));

        EditText etId = field(details, "Fund number / track", f.fundId > 0 ? String.valueOf(f.fundId) : "",
                InputType.TYPE_CLASS_NUMBER);
        EditText etName = field(details, "Fund name", f.name, InputType.TYPE_CLASS_TEXT);
        EditText etCompany = field(details, "Managing company", f.company, InputType.TYPE_CLASS_TEXT);

        Spinner kind = new Spinner(ctx);
        String[] kindLabels = new String[SavingsFund.KINDS.length];
        int kindIndex = SavingsFund.KINDS.length - 1;
        for (int i = 0; i < SavingsFund.KINDS.length; i++) {
            kindLabels[i] = SavingsFund.kindLabel(SavingsFund.KINDS[i]);
            if (SavingsFund.KINDS[i].equals(f.kind)) kindIndex = i;
        }
        kind.setAdapter(new LArrayAdapter<>(ctx, android.R.layout.simple_spinner_dropdown_item, kindLabels));
        kind.setSelection(kindIndex);
        details.addView(kind);

        EditText etTrack = field(details, "Investment track", f.track, InputType.TYPE_CLASS_TEXT);
        int defaultPeriod = FundImportParser.previousMonth(Calendar.getInstance());
        EditText etPeriod = field(details, "Balance as of month (MM/YYYY)",
                SavingsFund.periodLabel(f.balancePeriod > 0 ? f.balancePeriod : defaultPeriod),
                InputType.TYPE_CLASS_DATETIME);
        EditText etFee = field(details, "Fee on balance (%)", Double.isNaN(f.feeBalance) ? "" : plain(f.feeBalance),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText etFeeDep = field(details, "Fee on deposits (%)", Double.isNaN(f.feeDeposit) ? "" : plain(f.feeDeposit),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText etDeposit = field(details, "Monthly deposit (₪, optional)", f.monthlyDeposit > 0 ? plain(f.monthlyDeposit) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);

        TextView importAll = null;
        if (existing == null) {
            importAll = text("Import all funds from \"Har HaKesef\"", 14, R.color.pf_22d3ee, true);
            importAll.setPadding(0, dp(14), 0, dp(8));
            form.addView(importAll);
        }

        Runnable showSelected = () -> {
            selected.setText("✓ " + etName.getText() + "\n" + etTrack.getText()
                    + " · #" + etId.getText());
            selected.setVisibility(View.VISIBLE);
        };
        search.setOnClickListener(v -> {
            String q = etSearch.getText().toString().trim();
            boolean isNumber = q.matches("\\d+");
            if (!isNumber && q.length() < 2) {
                toast("Enter a fund number or part of the name");
                return;
            }
            Map<String, Object> req = new HashMap<>();
            req.put(isNumber ? "fundId" : "query", q);
            search.setText("Searching…");
            lookup(req, results -> {
                search.setText("🔍 Search");
                if (results.isEmpty()) {
                    toast("No matching fund found. You can fill in the details manually.");
                    details.setVisibility(View.VISIBLE);
                    return;
                }
                if (results.size() == 1) {
                    fillFromLookup(results.get(0), etId, etName, etCompany, etTrack, kind);
                    showSelected.run();
                    return;
                }
                String[] labels = new String[results.size()];
                for (int i = 0; i < results.size(); i++) {
                    Map<String, Object> r = results.get(i);
                    labels[i] = SavingsFund.str(r.get("name")) + "\n" + SavingsFund.str(r.get("specialization"))
                            + " · #" + (long) SavingsFund.num(r.get("fundId"), 0);
                }
                new LCompatDialogBuilder(ctx)
                        .setTitle("Choose a fund")
                        .setItems(labels, (d, which) -> {
                            fillFromLookup(results.get(which), etId, etName, etCompany, etTrack, kind);
                            showSelected.run();
                        })
                        .show();
            });
        });

        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(form);
        TextView title = text(existing == null ? "Add fund" : "Edit fund", 20, R.color.pf_ffffff, true);
        // The dialog's own background follows the system theme, so the title does too.
        title.setTextColor(etBalance.getCurrentTextColor());
        title.setPadding(dp(20), dp(18), dp(20), dp(4));
        AlertDialog.Builder builder = new LCompatDialogBuilder(ctx)
                .setCustomTitle(title)
                .setView(scroll)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", null);
        if (existing != null) {
            builder.setNeutralButton("Delete", (d, w) -> new LCompatDialogBuilder(ctx)
                    .setMessage("Delete \"" + existing.displayName() + "\" from the app?")
                    .setPositiveButton("Delete", (d2, w2) -> fundsRef.child(existing.key).removeValue())
                    .setNegativeButton("Cancel", null)
                    .show());
        }
        AlertDialog dialog = builder.create();
        if (importAll != null) {
            importAll.setOnClickListener(v -> {
                dialog.dismiss();
                showImportHelp();
            });
        }
        // What the fund looked like before this edit, for the deposit calculation below.
        final double origBalance = f.balance;
        final int origPeriod = f.balancePeriod;
        final String origPeriodText = etPeriod.getText().toString();
        final String origDepositText = etDeposit.getText().toString();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            long oldId = f.fundId;
            f.fundId = (long) parse(etId.getText().toString(), 0);
            f.name = etName.getText().toString().trim();
            f.company = etCompany.getText().toString().trim();
            f.kind = SavingsFund.KINDS[kind.getSelectedItemPosition()];
            f.track = etTrack.getText().toString().trim();
            f.balance = parse(etBalance.getText().toString(), 0);
            int period = FundImportParser.parsePeriod(etPeriod.getText().toString());
            f.balancePeriod = period > 0 ? period : defaultPeriod;
            f.feeBalance = parse(etFee.getText().toString(), Double.NaN);
            f.feeDeposit = parse(etFeeDep.getText().toString(), Double.NaN);
            f.monthlyDeposit = parse(etDeposit.getText().toString(), 0);
            if (f.importSource.isEmpty()) f.importSource = "manual";
            if (f.fundId <= 0 && f.name.isEmpty()) {
                toast("Choose a fund from the search, or fill in a name or number in the extra details");
                details.setVisibility(View.VISIBLE);
                return;
            }
            String depositNote = null;
            boolean balanceChanged = Math.abs(f.balance - origBalance) >= 1;
            boolean depositTyped = !etDeposit.getText().toString().equals(origDepositText);
            Map<String, Object> pending = new HashMap<>();
            if (depositTyped) {
                pending.put("depositFromBalance", null);
                pending.put("depositFromPeriod", null);
            } else if (existing != null && balanceChanged) {
                // A new balance from a statement is usually for last month. The month field
                // sits under "More details", so when it was left as is, move it forward.
                if (etPeriod.getText().toString().equals(origPeriodText) && origPeriod > 0
                        && origPeriod < defaultPeriod) {
                    f.balancePeriod = defaultPeriod;
                }
                pending.putAll(depositUpdate(f, origBalance, origPeriod));
                if (pending.get("monthlyDeposit") instanceof Double) {
                    f.monthlyDeposit = (Double) pending.get("monthlyDeposit");
                    depositNote = depositNote(f.monthlyDeposit, origPeriod, f.balancePeriod);
                }
            }
            final String note = depositNote;
            Map<String, Object> values = f.toUserMap();
            values.putAll(pending);
            if (oldId != f.fundId) values.put("market", null); // data of the old number
            DatabaseReference ref = existing != null ? fundsRef.child(existing.key) : fundsRef.push();
            ref.updateChildren(values).addOnCompleteListener(t -> {
                if (!t.isSuccessful()) {
                    toast("Saving failed");
                    return;
                }
                if (note != null) toast(note);
                if (f.fundId > 0) refreshFromServer(true);
            });
            dialog.dismiss();
        }));
        dialog.show();
    }

    /** Monthly deposit implied by a new balance, or NaN. Uses the fund's own fee when known. */
    private static double impliedDeposit(SavingsFund f, double oldBalance, int oldPeriod) {
        if (f.market == null) return Double.NaN;
        double fee = !Double.isNaN(f.feeBalance) ? f.feeBalance : f.market.fee;
        return SavingsFund.impliedMonthlyDeposit(oldBalance, oldPeriod, f.balance,
                f.balancePeriod, fee, f.market.history);
    }

    /**
     * Database changes after a fund got a new balance (f already holds it): the worked-out
     * deposit when the returns of those months are out, otherwise the old balance is kept
     * aside until they are (see {@link #resolvePendingDeposits}).
     */
    private static Map<String, Object> depositUpdate(SavingsFund f, double oldBalance, int oldPeriod) {
        Map<String, Object> out = new HashMap<>();
        out.put("depositFromBalance", null);
        out.put("depositFromPeriod", null);
        if (oldBalance <= 0 || oldPeriod <= 0 || f.balancePeriod <= oldPeriod || f.fundId <= 0) {
            return out;
        }
        double deposit = impliedDeposit(f, oldBalance, oldPeriod);
        if (!Double.isNaN(deposit)) {
            out.put("monthlyDeposit", deposit);
        } else if (f.market == null || f.market.period < f.balancePeriod) {
            out.put("depositFromBalance", oldBalance);
            out.put("depositFromPeriod", oldPeriod);
        }
        return out;
    }

    /** Works out deposits that were waiting for a month's returns, once the server has them. */
    private void resolvePendingDeposits() {
        if (fundsRef == null) return;
        for (SavingsFund f : funds) {
            if (f.depositFromPeriod <= 0 || f.market == null || f.market.period < f.balancePeriod) {
                continue;
            }
            double deposit = impliedDeposit(f, f.depositFromBalance, f.depositFromPeriod);
            Map<String, Object> values = new HashMap<>();
            values.put("depositFromBalance", null);
            values.put("depositFromPeriod", null);
            if (!Double.isNaN(deposit)) values.put("monthlyDeposit", deposit);
            String note = Double.isNaN(deposit) ? null
                    : depositNote(deposit, f.depositFromPeriod, f.balancePeriod);
            f.depositFromPeriod = 0; // not again before the database answers
            fundsRef.child(f.key).updateChildren(values).addOnCompleteListener(t -> {
                if (!t.isSuccessful()) return;
                if (note != null) toast(f.displayName() + ": " + note);
                if (!Double.isNaN(deposit)) refreshFromServer(true);
            });
        }
    }

    private static String depositNote(double deposit, int fromPeriod, int toPeriod) {
        String from = SavingsFund.periodLabel(fromPeriod), to = SavingsFund.periodLabel(toPeriod);
        return AppLanguage.isHebrew()
                ? "ההפקדה החודשית חושבה מהשינוי ביתרה בין " + from + " ל-" + to + ": "
                        + ils(deposit) + ". אפשר לשנות אותה ב\"פרטים נוספים\"."
                : "Monthly deposit worked out from the balance change " + from + " to " + to
                        + ": " + ils(deposit) + ". You can change it under More details.";
    }

    private void fillFromLookup(Map<String, Object> r, EditText etId, EditText etName, EditText etCompany,
                                EditText etTrack, Spinner kind) {
        long id = (long) SavingsFund.num(r.get("fundId"), 0);
        if (id > 0) etId.setText(String.valueOf(id));
        etName.setText(SavingsFund.str(r.get("name")));
        etCompany.setText(SavingsFund.str(r.get("company")));
        String spec = SavingsFund.str(r.get("specialization"));
        String sub = SavingsFund.str(r.get("subSpecialization"));
        etTrack.setText(sub.isEmpty() ? spec : spec + " · " + sub);
        String source = SavingsFund.str(r.get("source"));
        String k = "pension".equals(source) ? SavingsFund.KIND_PENSION
                : "bituach".equals(source) ? SavingsFund.KIND_POLICY
                : SavingsFund.kindFromText(SavingsFund.str(r.get("classification")) + " " + etName.getText());
        if (SavingsFund.KIND_OTHER.equals(k)) k = SavingsFund.KIND_GEMEL;
        for (int i = 0; i < SavingsFund.KINDS.length; i++) {
            if (SavingsFund.KINDS[i].equals(k)) kind.setSelection(i);
        }
    }

    // ---- הר הכסף import ---------------------------------------------------------------------

    private void showImportHelp() {
        if (fundsRef == null) {
            toast("Sign in to an account.");
            return;
        }
        new LCompatDialogBuilder(requireContext())
                .setTitle("Import from Har HaKesef")
                .setMessage("1. Open the \"Har HaKesef\" site of the Ministry of Finance and sign in.\n"
                        + "2. In the savings list, choose export / download to Excel and save the file on your phone.\n"
                        + "3. Tap \"Choose file\" and select it.\n\n"
                        + "xlsx and csv files saved from the site are read. A fund that already exists is updated, not duplicated.")
                .setPositiveButton("Choose file", (d, w) -> pickFile.launch(new String[]{
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "application/vnd.ms-excel", "text/csv", "text/comma-separated-values",
                        "text/html", "text/plain", "application/octet-stream"}))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void importFile(@Nullable Uri uri) {
        if (uri == null) return;
        Context app = requireContext().getApplicationContext();
        io.execute(() -> {
            String error = null;
            FundImportParser.Result result = null;
            try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new java.io.IOException("empty");
                result = FundImportParser.parse(FundFileReader.read(in),
                        FundImportParser.previousMonth(Calendar.getInstance()));
            } catch (FundFileReader.UnsupportedFormatException e) {
                error = "The file is in the old Excel format (xls). Open it in Excel or Google Sheets, "
                        + "save it as xlsx or CSV and try again.";
            } catch (Exception e) {
                error = "Could not read the file: " + e.getMessage();
            }
            final String err = error;
            final FundImportParser.Result res = result;
            if (getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (getView() == null) return;
                if (err != null) {
                    new LCompatDialogBuilder(requireContext()).setMessage(err).setPositiveButton("OK", null).show();
                } else if (res.funds.isEmpty()) {
                    new LCompatDialogBuilder(requireContext())
                            .setTitle("No funds found")
                            .setMessage("No table with columns like fund name / managing company / balance was found in the file.\n"
                                    + "Make sure this is the file downloaded from Har HaKesef, or add the funds manually.")
                            .setPositiveButton("OK", null)
                            .show();
                } else {
                    confirmImport(res.funds);
                }
            });
        });
    }

    private void confirmImport(List<SavingsFund> found) {
        String[] labels = new String[found.size()];
        boolean[] checked = new boolean[found.size()];
        for (int i = 0; i < found.size(); i++) {
            SavingsFund f = found.get(i);
            labels[i] = f.displayName() + (f.company.isEmpty() ? "" : " · " + f.company)
                    + "\n" + ils(f.balance) + (f.fundId > 0 ? " · #" + f.fundId : "")
                    + (f.active ? "" : " · inactive");
            checked[i] = true;
        }
        new LCompatDialogBuilder(requireContext())
                .setTitle("Found " + found.size() + " funds")
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Import", (d, w) -> {
                    int added = 0, updated = 0;
                    for (int i = 0; i < found.size(); i++) {
                        if (!checked[i]) continue;
                        SavingsFund f = found.get(i);
                        SavingsFund match = findExisting(f);
                        if (match != null) {
                            Map<String, Object> values = new HashMap<>();
                            values.put("balance", f.balance);
                            values.put("balancePeriod", f.balancePeriod);
                            values.put("active", f.active);
                            if (!Double.isNaN(f.feeBalance)) values.put("feeBalance", f.feeBalance);
                            if (!Double.isNaN(f.feeDeposit)) values.put("feeDeposit", f.feeDeposit);
                            if (f.monthlyDeposit > 0) {
                                values.put("monthlyDeposit", f.monthlyDeposit);
                                values.put("depositFromBalance", null);
                                values.put("depositFromPeriod", null);
                            } else if (Math.abs(f.balance - match.balance) >= 1) {
                                SavingsFund probe = new SavingsFund();
                                probe.balance = f.balance;
                                probe.balancePeriod = f.balancePeriod;
                                probe.fundId = match.fundId > 0 ? match.fundId : f.fundId;
                                probe.feeBalance = !Double.isNaN(f.feeBalance) ? f.feeBalance : match.feeBalance;
                                probe.market = match.market;
                                values.putAll(depositUpdate(probe, match.balance, match.balancePeriod));
                            }
                            if (match.fundId <= 0 && f.fundId > 0) values.put("fundId", f.fundId);
                            fundsRef.child(match.key).updateChildren(values);
                            updated++;
                        } else {
                            fundsRef.push().updateChildren(f.toUserMap());
                            added++;
                        }
                    }
                    toast("Added " + added + ", updated " + updated);
                    refreshFromServer(true);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Nullable
    private SavingsFund findExisting(SavingsFund f) {
        for (SavingsFund e : funds) {
            if (!f.account.isEmpty() && f.account.equals(e.account)) return e;
            if (f.fundId > 0 && f.fundId == e.fundId && (f.account.isEmpty() || e.account.isEmpty())) return e;
            if (f.fundId <= 0 && !f.name.isEmpty() && f.name.equals(e.name) && f.company.equals(e.company)) return e;
        }
        return null;
    }

    // ---- small helpers ----------------------------------------------------------------------

    private EditText field(LinearLayout parent, String hint, String value, int inputType) {
        TextView label = text(hint, 12, R.color.pf_8d9aae, false);
        label.setPadding(0, dp(6), 0, 0);
        parent.addView(label);
        EditText e = new EditText(requireContext());
        e.setInputType(inputType);
        e.setText(value);
        e.setSingleLine(true);
        applyTextSide(e);
        parent.addView(e);
        return e;
    }

    /** Right to left in Hebrew, left to right in English. */
    private static void applyTextSide(TextView view) {
        boolean hebrew = AppLanguage.isHebrew();
        view.setTextDirection(hebrew ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
        view.setGravity(hebrew ? Gravity.RIGHT : Gravity.LEFT);
    }

    private TextView text(String s, float sp, int colorRes, boolean bold) {
        TextView t = new TextView(requireContext());
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color(colorRes));
        applyTextSide(t);
        t.setPadding(0, dp(2), 0, 0);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private int color(int res) {
        return ContextCompat.getColor(requireContext(), res);
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void toast(String s) {
        if (getContext() != null) AppLanguage.toast(getContext(), s, Toast.LENGTH_LONG).show();
    }

    static String ils(double v) {
        return String.format(Locale.US, "₪%,.0f", v);
    }

    /** "₪1.2M", "₪340K" for small buttons. */
    static String ilsShort(double v) {
        if (Math.abs(v) >= 1_000_000) return String.format(Locale.US, "₪%.2fM", v / 1_000_000);
        if (Math.abs(v) >= 10_000) return String.format(Locale.US, "₪%.0fK", v / 1_000);
        return ils(v);
    }

    private static String pct(String label, double v) {
        if (Double.isNaN(v)) return "";
        return String.format(Locale.US, "%s %s%.2f%%", label, v > 0 ? "+" : "", v);
    }

    private static String joinParts(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" · ");
            sb.append(p);
        }
        return sb.toString();
    }

    private static String plain(double v) {
        if (v == Math.rint(v)) return String.valueOf((long) v);
        return String.valueOf(Math.round(v * 10000.0) / 10000.0);
    }

    private static double parse(String s, double fallback) {
        Double v = FundImportParser.parseAmount(s);
        return v == null ? fallback : v;
    }
}
