package com.mogomarket.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;

import android.graphics.Paint;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import android.util.Log;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.github.mikephil.charting.charts.CombinedChart;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.CandleData;
import com.github.mikephil.charting.data.CandleDataSet;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.CandleEntry;
import com.github.mikephil.charting.data.CombinedData;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.formatter.ValueFormatter;
import com.github.mikephil.charting.listener.ChartTouchListener;
import com.github.mikephil.charting.listener.OnChartGestureListener;


import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;

import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class ChartFragment extends Fragment implements TimeFrameFragment.TimeFrameListener {

    private static final String PREFS_NAME = "app_prefs";

    private static final String KEY_THEME       = "dark_mode";
    private static final String KEY_LAST_SYMBOL = "last_chart_symbol";

    public static final String KEY_SYMBOL_MODE  = "chart_symbol_mode";
    public static final String KEY_DEFAULT_TIMEFRAME = "chart_default_timeframe";
    /** The old two way setting, read once when {@link #KEY_CHANGE_BASIS} was never saved. */
    private static final String KEY_CHANGE_PERCENT_DAILY = "chart_change_percent_daily";
    public static final String KEY_CHANGE_BASIS = "chart_change_basis";
    private static final int CHANGE_RANGE = 0;
    private static final int CHANGE_PREVIOUS_CLOSE = 1;
    private static final int CHANGE_TODAY_OPEN = 2;
    static final String[] CHANGE_BASIS_LABELS = {
            "Over the visible range", "From yesterday's close", "From today's open"};

    /** What the percentage under the price is measured from. */
    static int changeBasis(SharedPreferences prefs) {
        int basis = prefs.getInt(KEY_CHANGE_BASIS,
                prefs.getBoolean(KEY_CHANGE_PERCENT_DAILY, false)
                        ? CHANGE_PREVIOUS_CLOSE : CHANGE_RANGE);
        return basis >= 0 && basis < CHANGE_BASIS_LABELS.length ? basis : CHANGE_RANGE;
    }

    private static final int DARK_BG        = 0xFF07090D;
    private static final int DARK_CARD      = 0xFF121720;
    private static final int DARK_TEXT_PRI  = 0xFFF5F7FA;
    private static final int DARK_TEXT_SEC  = 0xFF96A3B5;
    private static final int LIGHT_BG       = 0xFFF0F4F8;
    private static final int LIGHT_CARD     = 0xFFFFFFFF;
    private static final int LIGHT_TEXT_PRI = 0xFF1A1D23;
    private static final int LIGHT_TEXT_SEC = 0xFF6B7280;
    private static final int COLOR_PRIMARY  = 0xFF22D3EE;
    private static final int COLOR_GAIN     = 0xFF10B981;
    private static final int COLOR_LOSS     = 0xFFFB5A75;
    private static final int COLOR_FILL     = 0xFF0891B2;

    private static final long DOUBLE_TAP_TIMEOUT_MS = 350;
    private long lastTapTime = 0;

    private static final String[][] TIMEFRAMES = {
        {"1D",  "1day", "1d", "1d",  "1d"},
        {"1W",  "1day", "1d", "5d",  "1d"},
        {"1M",  "1day", "1d", "1mo", "1d"},
        {"3M",  "1day", "1d", "3mo", "1d"},
        {"6M",  "1day", "1d", "6mo", "1d"},
        {"MTD", "1day", "1d", "mtd", "1d"},
        {"YTD", "1day", "1d", "ytd", "1d"},
        {"1Y",  "1day", "1d", "1y",  "1d"},
        {"2Y",  "1day", "1d", "2y",  "1d"},
        {"5Y",  "1day", "1d", "5y",  "1d"},
        {"MAX", "1day", "1d", "max", "1d"},
    };

    static final Map<String, String> CRYPTO_MAP = new HashMap<>();
    static {
        CRYPTO_MAP.put("BTC",      "BINANCE:BTCUSDT");
        CRYPTO_MAP.put("BTCUSD",   "BINANCE:BTCUSDT");
        CRYPTO_MAP.put("BTCUSDT",  "BINANCE:BTCUSDT");
        CRYPTO_MAP.put("ETH",      "BINANCE:ETHUSDT");
        CRYPTO_MAP.put("ETHUSD",   "BINANCE:ETHUSDT");
        CRYPTO_MAP.put("ETHUSDT",  "BINANCE:ETHUSDT");
        CRYPTO_MAP.put("XRP",      "BINANCE:XRPUSDT");
        CRYPTO_MAP.put("XRPUSD",   "BINANCE:XRPUSDT");
        CRYPTO_MAP.put("SOL",      "BINANCE:SOLUSDT");
        CRYPTO_MAP.put("SOLUSD",   "BINANCE:SOLUSDT");
        CRYPTO_MAP.put("BNB",      "BINANCE:BNBUSDT");
        CRYPTO_MAP.put("BNBUSD",   "BINANCE:BNBUSDT");
        CRYPTO_MAP.put("DOGE",     "BINANCE:DOGEUSDT");
        CRYPTO_MAP.put("DOGEUSD",  "BINANCE:DOGEUSDT");
        CRYPTO_MAP.put("DOGEUSDT", "BINANCE:DOGEUSDT");
        CRYPTO_MAP.put("ADA",      "BINANCE:ADAUSDT");
        CRYPTO_MAP.put("ADAUSD",   "BINANCE:ADAUSDT");
        CRYPTO_MAP.put("AVAX",     "BINANCE:AVAXUSDT");
        CRYPTO_MAP.put("AVAXUSD",  "BINANCE:AVAXUSDT");
        CRYPTO_MAP.put("DOT",      "BINANCE:DOTUSDT");
        CRYPTO_MAP.put("DOTUSD",   "BINANCE:DOTUSDT");
        CRYPTO_MAP.put("LINK",     "BINANCE:LINKUSDT");
        CRYPTO_MAP.put("LINKUSD",  "BINANCE:LINKUSDT");
        CRYPTO_MAP.put("LTC",      "BINANCE:LTCUSDT");
        CRYPTO_MAP.put("LTCUSD",   "BINANCE:LTCUSDT");
        CRYPTO_MAP.put("MATIC",    "BINANCE:MATICUSDT");
        CRYPTO_MAP.put("MATICUSD", "BINANCE:MATICUSDT");
        CRYPTO_MAP.put("UNI",      "BINANCE:UNIUSDT");
        CRYPTO_MAP.put("UNIUSD",   "BINANCE:UNIUSDT");
    }

    // ── מפת פורקס: סימבול → Yahoo Finance ticker ────────────────────────────
    static final Map<String, String> FOREX_MAP = new HashMap<>();
    static {
        FOREX_MAP.put("EURUSD",  "EURUSD=X");
        FOREX_MAP.put("USDILS",  "USDILS=X");
        FOREX_MAP.put("GBPUSD",  "GBPUSD=X");
        FOREX_MAP.put("USDJPY",  "USDJPY=X");
        FOREX_MAP.put("AUDUSD",  "AUDUSD=X");
        FOREX_MAP.put("USDCAD",  "USDCAD=X");
        FOREX_MAP.put("USDCHF",  "USDCHF=X");
        FOREX_MAP.put("NZDUSD",  "NZDUSD=X");
        FOREX_MAP.put("EURGBP",  "EURGBP=X");
        FOREX_MAP.put("EURJPY",  "EURJPY=X");
        FOREX_MAP.put("GBPJPY",  "GBPJPY=X");
        FOREX_MAP.put("USDINR",  "USDINR=X");
        FOREX_MAP.put("USDCNY",  "USDCNY=X");
        FOREX_MAP.put("USDBRL",  "USDBRL=X");
        FOREX_MAP.put("USDMXN",  "USDMXN=X");
        FOREX_MAP.put("EURILS",  "EURILS=X");
        FOREX_MAP.put("GBPILS",  "GBPILS=X");
        FOREX_MAP.put("XAUUSD",  "GC=F");
        FOREX_MAP.put("GOLD",    "GC=F");
        FOREX_MAP.put("XAGUSD",  "SI=F");
        FOREX_MAP.put("SILVER",  "SI=F");
        FOREX_MAP.put("XBRUSD",  "BZ=F");
        FOREX_MAP.put("OIL",     "CL=F");
        FOREX_MAP.put("CRUDE",   "CL=F");
        FOREX_MAP.put("WTI",     "CL=F");
        FOREX_MAP.put("USOIL",   "CL=F");
        FOREX_MAP.put("CRUDEOIL","CL=F");
        FOREX_MAP.put("BRENT",   "BZ=F");
        FOREX_MAP.put("UKOIL",   "BZ=F");
        FOREX_MAP.put("VIX",     "^VIX");
        FOREX_MAP.put("^VIX",    "^VIX");
        FOREX_MAP.put("VIXINDEX","^VIX");
    }

    private boolean isDarkTheme;
    private boolean isChartDark;
    private int displayedChangeBasis = -1;
    private boolean isFullscreen = false;
    private boolean isCrosshairActive = false;

    private int currentTFIndex = 5;

    private com.google.android.material.button.MaterialButton activeTFButton = null;

    private ViewGroup.LayoutParams chartOriginalParams;

    private CombinedChart candleStickChart;
    private LineChart lineChart;
    private AutoCompleteTextView tickerInput;

    private com.google.android.material.button.MaterialButton btnTickerSelect;
    private com.google.android.material.button.MaterialButton btnTimeframePicker;
    private PullRefreshLayout pullRefreshLayout;
    private com.google.android.material.button.MaterialButton btnChartMenu;
    private View btnChartAi;
    private com.google.android.material.button.MaterialButton btnMagnetMode;
    private Button btnLoad, btnTimeFrame;
    private com.google.android.material.button.MaterialButton btnExpandChart, btnExitFullscreen, btnSettings;
    private Button btnChartThemeToggle;

    private View headerSection;
    private View searchSection;
    private View bottomBar;
    private FrameLayout chartContainer;
    private View chartRootLayout;
    private TextView timeFrameText, tickerText, priceText, changeText, currentPriceDisplay;
    private TextView tickerLabelTop;
    private TextView chartTickerTitle;
    private LinearLayout chartHeader;
    private TextView marketStatus;
    private AxisTagsView axisTags;
    private RectanglesView rectangles;
    private final Handler statusClock = new Handler(Looper.getMainLooper());
    private final Runnable statusTick = new Runnable() {
        @Override public void run() {
            updateMarketStatus();
            statusClock.postDelayed(this, 60_000);
        }
    };
    /** Where the shown symbol trades and today's regular session there, as the source says. */
    private volatile String pendingExchangeZone = "";
    private volatile long pendingSessionStart, pendingSessionEnd;
    private String exchangeZone = "", exchangeSymbol = "";
    private long sessionStart, sessionEnd;

    private LinearLayout crosshairInfoBar;
    private TextView crosshairPrice;
    private TextView crosshairDate;
    private FreeCrosshairOverlay freeCrosshairOverlay;
    private float freeCrosshairX;
    private float freeCrosshairY;
    private float crosshairDragStartTouchX;
    private float crosshairDragStartTouchY;
    private float crosshairDragStartX;
    private float crosshairDragStartY;
    private boolean crosshairGestureMoved;
    private boolean crosshairDismissGesture;

    private final OkHttpClient client = new OkHttpClient();

    private String symbol = "SPY";
    private String interval = "1day";
    private String visibleChartRange = "1d";
    /** The range picked since the app was opened, kept while moving between screens. */
    private static String pickedRange;
    /** Candle size in minutes: 0 = daily (default), -1 = weekly, otherwise intraday minutes. */
    private int candleMinutes = 0;
    /** The candle size picked since the app was opened; every new launch starts on daily. */
    private static int sessionCandleMinutes = 0;
    private static final int[] CANDLE_VALUES = {1, 5, 15, 30, 60, 65, 90, 120, 240, 0, -1};
    private static final String[] CANDLE_LABELS = {"1m", "5m", "15m", "30m", "1h", "65m", "90m",
            "2h", "4h", "1D", "1W"};
    private boolean isCandleStick = true;
    private final DecimalFormat df = new DecimalFormat("#.##");
    private String latestQuery = "";

    private final List<CandleEntry> currentEntries = new ArrayList<>();
    private final List<Float> fullCloses = new ArrayList<>();
    private final List<String> dateLabels = new ArrayList<>();
    private final List<Long> currentTimestamps = new ArrayList<>();
    private final List<Entry> movingAverageEntries = new ArrayList<>();
    private boolean showMa150;
    private boolean indMa20, indMa50, indMa200, indBoll;
    private int indPane; // 0 none, 1 RSI, 2 MACD, 3 ATR
    private static final String[] LINE_COLOR_NAMES = {"Default", "Yellow", "Orange", "Red",
            "Green", "Blue", "Purple", "White", "Grey"};
    private static final float[] LINE_WIDTHS = {1f, 2.5f, 4f, 6f};
    /** 0 = the app's own colour. */
    private int lineChartColor;
    private float lineChartWidth = 2.5f;
    private MeasureOverlay measureOverlay;
    private CombinedChart indicatorChart;
    private boolean paneShown;
    private float lastSyncScale = Float.NaN, lastSyncTrans = Float.NaN;
    private android.view.ViewTreeObserver.OnDrawListener syncListener;
    private float crosshairPriceValue;
    private int drawMode; // 0 none, 1 horizontal, 2 trend line, 3 Fibonacci, 4 rectangle
    private boolean hasPendingPoint;
    private long pendingT;
    private float pendingP;
    /** Data position under the crosshair (after magnet snapping), used to place drawing points. */
    private int crosshairIndex = -1;
    private float crosshairValue;
    private boolean showVolume;
    private boolean volumeColorByOpen; // false: vs previous close (daily), true: open to close
    private final List<Float> currentVolumes = new ArrayList<>();
    /** Highest volume bar on screen; volume-axis labels above it are hidden. */
    private float volumeAxisTop = 0f;
    /** true = volume in its own pane under the price chart, false = bars inside the price chart. */
    private boolean volumeSeparate;
    private CombinedChart volumeChart;
    private boolean volumePaneShown;
    private TextView crosshairDetails;
    /** Identifies the data last animated in, so redraws of the same data don't replay the intro. */
    private String lastAnimatedKey = "";
    /** True once the user has pinched or scrolled the chart; until then the chosen range is kept. */
    private boolean userMovedView = false;
    /** The candles the untouched chart is held on, also when its size changes. */
    private int shownCount, shownBars;
    private com.github.mikephil.charting.charts.BarLineChartBase<?> rangeKeeper;
    /** The symbol, chart type, range and candle size last drawn in; a change plays the drawing-in animation. */
    private String lastDrawnKey = "";
    /** The range and candle size of the loaded data; the choices may already be newer. */
    private String loadedRange = "";
    private int loadedCandleMinutes;
    private List<Float> pendingVolumes = new ArrayList<>();
    private float lastPrice = 0f;
    private boolean isManualSelection = false;
    /** 0 = no magnet, 1 = weak (snaps only close to a candle level), 2 = strong (always snaps). */
    private int magnetLevel;
    /** The measuring arrow: 0 off, 1 waiting for the start, 2 waiting for the end, 3 shown. */
    private int measureStage;
    private int measureStartIndex;
    private float measureStartPrice;
    /** ATR in the lower pane: 0 dollars, 1 percent of the price. */
    private int atrUnit;
    private com.google.android.material.button.MaterialButton btnDrawTools;
    private com.google.android.material.button.MaterialButton btnTimeframe;
    private TextView chartCardInfo;
    private int chartRequestGeneration;
    private com.github.mikephil.charting.charts.BarLineChartBase<?> activeCrosshairChart;
    // מונע טעינה כפולה — onCreateView לא יטען, onViewCreated יטען
    private boolean initialLoadDone = false;
    private ArrayAdapter<StockSuggestion> suggestionAdapter;
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;
    private static final long SEARCH_DEBOUNCE_MS = 300;

    public static class StockSuggestion {
        public final String symbol;
        public final String name;
        public final String exchange;

        // שדות חדשים
        public final boolean isSectionHeader;
        public final String sectionTitle;
        public final float dailyChangePercent;

        public StockSuggestion(String symbol, String name, String exchange) {
            this(symbol, name, exchange, false, null, Float.NaN);
        }

        public StockSuggestion(String symbol,
                               String name,
                               String exchange,
                               boolean isSectionHeader,
                               String sectionTitle,
                               float dailyChangePercent) {
            this.symbol            = symbol;
            this.name              = name;
            this.exchange          = exchange;
            this.isSectionHeader   = isSectionHeader;
            this.sectionTitle      = sectionTitle;
            this.dailyChangePercent = dailyChangePercent;
        }

        // יצירת אובייקט section header
        public static StockSuggestion section(String title) {
            return new StockSuggestion(
                    null,
                    null,
                    null,
                    true,
                    title,
                    0f
            );
        }

        @NonNull
        @Override
        public String toString() {
            // משמש רק במקומות ישנים שמשתמשים ב-simple_list_item_1
            if (isSectionHeader) {
                return sectionTitle != null ? sectionTitle : "";
            }

            String s = symbol == null ? "" : symbol;
            String n = name   == null ? "" : name;

            if (n.isEmpty()) return s;
            if (n.length() > 30) n = n.substring(0, 28) + "...";

            return s + "  \u00b7  " + n;
        }
    }





    private String formatPrice(float price, String sym) {
        if (isForexSymbol(sym)) {
            return String.format(Locale.US, "%.4f", price);
        }
        return String.format(Locale.US, "%.2f", price);
    }



    private boolean isCryptoSymbol(String sym) {
        return sym != null && sym.contains(":");
    }

    private boolean isForexSymbol(String sym) {
        return sym != null && (sym.endsWith("=X") || sym.equals("GC=F")
                || sym.equals("SI=F") || sym.equals("BZ=F") || sym.equals("CL=F"));
    }

    private String cleanDisplaySymbol(String sym) {
        if (sym == null) return "";
        if (isCryptoSymbol(sym)) return sym.substring(sym.indexOf(':') + 1);
        if ("^VIX".equals(sym)) return "VIX";
        if ("CL=F".equals(sym)) return "OIL";
        if ("BZ=F".equals(sym)) return "BRENT";
        return sym.replace("=X", "").replace("=F", "");
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_chart, container, false);

        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        isDarkTheme = prefs.getBoolean(KEY_THEME, true);
        isChartDark = isDarkTheme;
        showMa150 = prefs.getBoolean("chart_show_ma150", false);
        showVolume = prefs.getBoolean("chart_show_volume", true);
        volumeColorByOpen = prefs.getBoolean("chart_volume_color_open", false);
        volumeSeparate = prefs.getBoolean("chart_volume_separate", true);
        magnetLevel = prefs.getInt("chart_magnet_level",
                prefs.getBoolean("chart_magnet", false) ? 2 : 0);
        atrUnit = prefs.getInt("chart_atr_unit", 0);
        currentTFIndex = getTimeframeIndex(
                prefs.getString(KEY_DEFAULT_TIMEFRAME, "1Y"));
        visibleChartRange = TIMEFRAMES[currentTFIndex][3];
        if (pickedRange != null) showAsPickedRange(pickedRange);
        candleMinutes = sessionCandleMinutes;
        indMa20 = prefs.getBoolean("chart_ind_ma20", false);
        indMa50 = prefs.getBoolean("chart_ind_ma50", false);
        indMa200 = prefs.getBoolean("chart_ind_ma200", false);
        indBoll = prefs.getBoolean("chart_ind_boll", false);
        indPane = prefs.getInt("chart_ind_pane", 0);
        lineChartColor = prefs.getInt("chart_line_color", 0);
        lineChartWidth = prefs.getFloat("chart_line_width", 2.5f);
        measureOverlay = v.findViewById(R.id.measureOverlay);
        alertWatcher = new PriceAlerts.Watcher(alerts -> {
            priceAlerts = alerts;
            if (isAdded()) refreshCurrentChart();
        });

        String mode = prefs.getString(KEY_SYMBOL_MODE, "last");
        if ("fixed".equals(mode)) {
            symbol = prefs.getString(MainActivity.KEY_DEFAULT_SYMBOL, "SPY");
            if (symbol.isEmpty()) symbol = "SPY";
        } else {
            symbol = prefs.getString(KEY_LAST_SYMBOL, "SPY");
            if (symbol.isEmpty()) symbol = "SPY";
        }

        if (getArguments() != null && getArguments().containsKey("symbol")) {
            symbol = getArguments().getString("symbol", symbol);
        }

        chartRootLayout    = v.findViewById(R.id.chartRootLayout);
        candleStickChart   = v.findViewById(R.id.stock_chart);
        lineChart          = v.findViewById(R.id.line_chart);
        tickerInput        = null;
        btnLoad            = null;
        btnTimeFrame       = null;
        btnSettings        = v.findViewById(R.id.btnSettings);
        btnChartThemeToggle= v.findViewById(R.id.btnChartThemeToggle);
        btnTickerSelect    = v.findViewById(R.id.btnTickerSelect);
        btnTimeframePicker = v.findViewById(R.id.btnTimeframePicker);
        pullRefreshLayout = v.findViewById(R.id.pullRefresh);
        btnChartMenu       = v.findViewById(R.id.btnChartMenu);
        btnChartAi         = v.findViewById(R.id.btnChartAi);
        tickerLabelTop     = v.findViewById(R.id.tickerLabelTop);
        chartTickerTitle   = v.findViewById(R.id.chartTickerTitle);
        setupCompanyInfo();
        chartHeader        = v.findViewById(R.id.chartHeader);
        // The header grows when the trading status arrives; the candles make room for it then.
        chartHeader.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (b - t != oldB - oldT) view.post(this::arrangeHeader);
        });

        crosshairInfoBar   = v.findViewById(R.id.crosshairInfoBar);
        crosshairPrice     = v.findViewById(R.id.crosshairPrice);
        crosshairDate      = v.findViewById(R.id.crosshairDate);
        freeCrosshairOverlay = v.findViewById(R.id.freeCrosshairOverlay);
        indicatorChart = v.findViewById(R.id.indicator_chart);
        volumeChart = v.findViewById(R.id.volume_chart);
        crosshairDetails = v.findViewById(R.id.crosshairDetails);
        if (crosshairInfoBar != null) {
            crosshairInfoBar.setOnClickListener(x -> showChartAlertDialog(crosshairPriceValue));
        }

        if (btnSettings != null) {
            btnSettings.setOnClickListener(vv -> {
                if (getActivity() instanceof MainActivity)
                    ((MainActivity) getActivity()).openSettings();
            });
        }

        btnExpandChart     = v.findViewById(R.id.btnExpandChart);
        btnExitFullscreen  = v.findViewById(R.id.btnExitFullscreen);
        btnAutoScaleView   = v.findViewById(R.id.btnAutoScale);
        btnDrawTools       = v.findViewById(R.id.btnDrawTools);
        btnTimeframe       = v.findViewById(R.id.btnTimeframe);
        chartCardInfo      = v.findViewById(R.id.chartCardInfo);
        marketStatus       = v.findViewById(R.id.chartMarketStatus);
        axisTags           = v.findViewById(R.id.axisTags);
        rectangles         = v.findViewById(R.id.rectangles);
        priceText          = v.findViewById(R.id.priceText);
        changeText         = v.findViewById(R.id.changeText);
        if (changeText != null) changeText.setOnClickListener(x -> showChangeBasisDialog());
        timeFrameText      = v.findViewById(R.id.timeFrameText);
        tickerText         = v.findViewById(R.id.tickerText);
        currentPriceDisplay= v.findViewById(R.id.currentPriceDisplay);
        headerSection      = v.findViewById(R.id.headerSection);
        searchSection      = v.findViewById(R.id.searchSection);
        bottomBar          = v.findViewById(R.id.bottomBar);
        chartContainer     = v.findViewById(R.id.chartContainer);
        chartContainer.addOnLayoutChangeListener((box, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) {
                box.post(() -> {
                    if (!isAdded() || getView() == null) return;
                    layoutPanes();
                    arrangeHeader();
                });
            }
        });

        if (currentPriceDisplay != null) currentPriceDisplay.setVisibility(View.GONE);

        updateTickerButtonLabel();
        updateTickerLabelTop();
        updateTimeframePickerLabel();
        if (getActivity() != null) getActivity().setTitle("Chart: " + cleanDisplaySymbol(symbol));

        applyTheme();
        setupCandleChartStyle();
        setupLineChartStyle();
        setupClickListeners();
        setupChartGestures();
        setupIndicatorChartStyle();
        setupVolumeChartStyle();
        v.post(() -> {
            if (candleStickChart == null) return;
            android.view.ViewTreeObserver vto = candleStickChart.getViewTreeObserver();
            if (vto.isAlive() && syncListener == null) {
                syncListener = () -> {
                    syncIndicatorViewport();
                    updateAxisTags();
                    updateRectangles();
                };
                vto.addOnDrawListener(syncListener);
            }
        });

        interval = TIMEFRAMES[currentTFIndex][1];

        updateChartThemeToggleLabel();
        return v;
    }

    private void loadChartForSymbol(String newSymbol) {
        if (newSymbol == null || newSymbol.trim().isEmpty()) return;

        String cleanSymbol = newSymbol.trim().toUpperCase(Locale.US);

        String cryptoMapped = CRYPTO_MAP.get(cleanSymbol);
        if (cryptoMapped != null) {
            cleanSymbol = cryptoMapped;
        } else {
            String forexMapped = FOREX_MAP.get(cleanSymbol);
            if (forexMapped != null) {
                cleanSymbol = forexMapped;
            } else if ("SPX".equals(cleanSymbol) || "^SPX".equals(cleanSymbol)
                    || "GSPC".equals(cleanSymbol)) {
                cleanSymbol = "^GSPC";
            }
        }

        symbol = cleanSymbol;

        if (getActivity() != null) {
            SharedPreferences prefs = getActivity()
                    .getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE);
            String mode = prefs.getString(KEY_SYMBOL_MODE, "last");
            // שמור "last" רק אם לא במצב fixed
            if (!"fixed".equals(mode)) {
                prefs.edit()
                        .putString(MainActivity.KEY_LAST_SYMBOL, cleanSymbol)
                        .apply();
            }
        }

        updateTickerButtonLabel();
        updateTickerLabelTop();
        hideCrosshairInfo();
        updateTimeframePickerLabel();

        if (getActivity() != null) {
            getActivity().setTitle("Chart: " + cleanDisplaySymbol(cleanSymbol));
        }

        fetchStockData(symbol, interval);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Settings and the tips can ask for the chart's menu or the drawing tools.
        SettingsLinks.chartListener = this::runPendingChartAction;
        view.postDelayed(this::runPendingChartAction, 600);

        SharedViewModel vm = new ViewModelProvider(requireActivity())
                .get(SharedViewModel.class);

        SharedPreferences prefs = requireActivity()
                .getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE);

        String mode = prefs.getString(KEY_SYMBOL_MODE, "last");

        // קבע מה לטעון בפעם הראשונה
        String symbolToLoad;

        if ("fixed".equals(mode)) {
            String sessionSym = vm.getSessionSymbol();
            String fixedSymbol = prefs.getString(MainActivity.KEY_DEFAULT_SYMBOL, "SPY");
            if (fixedSymbol == null || fixedSymbol.trim().isEmpty()) fixedSymbol = "SPY";

            // אם יש session symbol (הגיע מ-Watchlist) — תשתמש בו
            // אחרת — טען fixed
            symbolToLoad = (sessionSym != null && !sessionSym.trim().isEmpty())
                    ? sessionSym.trim()
                    : fixedSymbol.trim();
        } else {
            String lastSymbol = prefs.getString(MainActivity.KEY_LAST_SYMBOL, "SPY");
            if (lastSymbol == null || lastSymbol.trim().isEmpty()) lastSymbol = "SPY";
            symbolToLoad = lastSymbol.trim();
        }

        // עדכן UI וטען גרף ישירות — בלי VM בכלל בשלב הזה
        loadChartForSymbol(symbolToLoad);

        // observe לשינויים עתידיים בלבד (מ-Watchlist לאחר הטעינה הראשונית)
        vm.getSelectedSymbol().observe(getViewLifecycleOwner(), selected -> {
            if (selected != null && !selected.trim().isEmpty()
                    && !selected.trim().equals(symbol)) {
                loadChartForSymbol(selected.trim());
            }
        });
    }

    public void applyThemeExternal(boolean dark) {
        isDarkTheme = dark;
        isChartDark = dark;
        applyTheme();
        applyChartColors();
        updateChartThemeToggleLabel();
    }
    private void updateTickerLabelTop() {
        String displaySymbol = cleanDisplaySymbol(symbol);
        if (tickerLabelTop != null) tickerLabelTop.setText(displaySymbol);
        if (chartTickerTitle != null) chartTickerTitle.setText(displaySymbol);
    }

    private void showAsPickedRange(String range) {
        visibleChartRange = range;
        for (int i = 0; i < TIMEFRAMES.length; i++) {
            if (TIMEFRAMES[i][3].equals(range)) currentTFIndex = i;
        }
    }

    /** A new default in the settings replaces the range picked earlier. */
    static void forgetPickedRange() {
        pickedRange = null;
    }

    private void updateTimeframePickerLabel() {
        if (btnTimeframePicker == null) return;
        btnTimeframePicker.setText(TIMEFRAMES[currentTFIndex][0]);
    }

    public static String[] getTimeframeLabels() {
        String[] labels = new String[TIMEFRAMES.length];
        for (int i = 0; i < TIMEFRAMES.length; i++) labels[i] = TIMEFRAMES[i][0];
        return labels;
    }

    private static int getTimeframeIndex(String label) {
        for (int i = 0; i < TIMEFRAMES.length; i++) {
            if (TIMEFRAMES[i][0].equalsIgnoreCase(label)) return i;
        }
        // An unknown name falls back to a year.
        return getTimeframeIndex("1Y");
    }

    private void selectTimeframe(int timeframeIndex) {
        if (timeframeIndex < 0 || timeframeIndex >= TIMEFRAMES.length) return;
        currentTFIndex = timeframeIndex;
        interval = TIMEFRAMES[timeframeIndex][1];
        visibleChartRange = TIMEFRAMES[timeframeIndex][3];
        pickedRange = visibleChartRange;
        // A range the user picks becomes their default: it is kept after the app is closed and
        // follows the account through the settings sync.
        if (getContext() != null) {
            requireContext().getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putString(KEY_DEFAULT_TIMEFRAME, TIMEFRAMES[timeframeIndex][0]).apply();
        }
        lastAnimatedKey = ""; // picking a range zooms to it, even the same one again
        updateTimeframePickerLabel();
        hideCrosshairInfo();
        warnIfRangeIsLongerThanIntradayHistory();
        fetchStockData(symbol, interval);
    }

    /** Changes how much time one candle covers; the visible range stays as it was. */
    private void selectCandleSize(int minutes) {
        candleMinutes = minutes;
        sessionCandleMinutes = minutes;
        updateTimeframeButton();
        hideCrosshairInfo();
        warnIfRangeIsLongerThanIntradayHistory();
        fetchStockData(symbol, interval);
    }

    private void warnIfRangeIsLongerThanIntradayHistory() {
        if (candleMinutes <= 0 || intradayRangeAllowed() || getContext() == null) return;
        AppLanguage.toast(requireContext(), "Intraday data is limited to "
                + effectiveRange(visibleChartRange) + " of history", Toast.LENGTH_LONG).show();
    }

    private void showChangeBasisDialog() {
        if (getContext() == null) return;
        SharedPreferences prefs =
                requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        ChoiceSheet.create(requireContext(), isChartDark, "Chart change percentage",
                "What the percentage under the price is measured from")
                .options(null, CHANGE_BASIS_LABELS,
                        new String[]{"From the first candle on screen to the last",
                                "Since the last close, like most apps",
                                "Since the price the day opened at"},
                        new String[]{"\u2194", "\u21A9", "\u2600"},
                        changeBasis(prefs), true, which -> {
                            prefs.edit().putInt(KEY_CHANGE_BASIS, which).apply();
                            fetchStockData(symbol, interval);
                        })
                .show("Cancel", null);
    }

    /** A titled grid of buttons in the chart menu; picking one closes the menu. */
    private void addChartMenuChoices(LinearLayout content, String title, String[] labels,
                                     int columns, int selectedIndex, int titleColor,
                                     AlertDialog[] dialogHolder,
                                     java.util.function.IntConsumer onPick) {
        Context context = requireContext();
        TextView heading = new TextView(context);
        heading.setText(title);
        heading.setTextColor(titleColor);
        heading.setTextSize(11f);
        heading.setLetterSpacing(0.08f);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headingParams.bottomMargin = dpToPx(8);
        content.addView(heading, headingParams);

        LinearLayout row = null;
        for (int i = 0; i < labels.length; i++) {
            if (i % columns == 0) {
                row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowParams.bottomMargin = dpToPx(6);
                content.addView(row, rowParams);
            }
            final int index = i;
            boolean selected = i == selectedIndex;
            com.google.android.material.button.MaterialButton button =
                    new com.google.android.material.button.MaterialButton(context);
            button.setText(labels[i]);
            button.setTextSize(12f);
            button.setAllCaps(false);
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setMinHeight(0);
            button.setInsetTop(0);
            button.setInsetBottom(0);
            button.setPadding(0, 0, 0, 0);
            button.setCornerRadius(dpToPx(16));
            button.setStrokeWidth(dpToPx(1));
            button.setStrokeColor(android.content.res.ColorStateList.valueOf(
                    context.getColor(R.color.chart_gold)));
            button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    context.getColor(selected
                            ? R.color.chart_tf_selected : R.color.chart_tf_unselected)));
            button.setTextColor(context.getColor(selected
                    ? R.color.primary : R.color.chart_tf_text));
            button.setOnClickListener(view -> {
                onPick.accept(index);
                if (dialogHolder[0] != null) dialogHolder[0].dismiss();
            });
            LinearLayout.LayoutParams buttonParams =
                    new LinearLayout.LayoutParams(0, dpToPx(38), 1f);
            if (i % columns > 0) buttonParams.leftMargin = dpToPx(5);
            row.addView(button, buttonParams);
        }
        // Empty cells keep the last row's buttons the same width as the others.
        for (int i = labels.length; row != null && i % columns != 0; i++) {
            LinearLayout.LayoutParams fillerParams = new LinearLayout.LayoutParams(0, 1, 1f);
            fillerParams.leftMargin = dpToPx(5);
            row.addView(new View(context), fillerParams);
        }
        View gap = new View(context);
        content.addView(gap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(8)));
    }

    private void showTimeframeDialog() {
        if (getContext() == null) return;

        final AlertDialog[] dialogHolder = new AlertDialog[1];

        LinearLayout root = new LinearLayout(getContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_dialog_glass);
        int ph = dpToPx(20);
        root.setPadding(ph, dpToPx(20), ph, dpToPx(16));

        TextView title = new TextView(getContext());
        title.setText("Select Timeframe");
        title.setTextSize(16f);
        title.setTextColor(requireContext().getColor(R.color.text_primary));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(dpToPx(4), 0, 0, dpToPx(16));
        root.addView(title);

        int cols = 3;
        int tfCounter = 0;

        for (int row = 0; row < Math.ceil((double) TIMEFRAMES.length / cols); row++) {
            LinearLayout rowLayout = new LinearLayout(getContext());
            rowLayout.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.setMargins(0, 0, 0, dpToPx(8));
            rowLayout.setLayoutParams(rowLp);

            for (int col = 0; col < cols; col++) {
                final int idx = tfCounter;
                tfCounter++;

                if (idx >= TIMEFRAMES.length) {
                    android.widget.Space spacer = new android.widget.Space(getContext());
                    LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    sp.setMargins(col == 0 ? 0 : dpToPx(6), 0, 0, 0);
                    rowLayout.addView(spacer, sp);
                    continue;
                }

                boolean isSelected = (idx == currentTFIndex);
                String label = TIMEFRAMES[idx][0];

                android.widget.FrameLayout btnWrapper = new android.widget.FrameLayout(getContext());

                android.graphics.drawable.GradientDrawable btnBg =
                        new android.graphics.drawable.GradientDrawable();
                btnBg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
                btnBg.setCornerRadius(dpToPx(10));

                if (isSelected) {
                    btnBg.setColor(requireContext().getColor(R.color.primary));
                    btnBg.setStroke(0, android.graphics.Color.TRANSPARENT);
                } else {
                    btnBg.setColor(requireContext().getColor(R.color.bg_secondary));
                    btnBg.setStroke(dpToPx(1),
                            requireContext().getColor(R.color.colorBorder));
                }
                btnWrapper.setBackground(btnBg);

                TextView btnText = new TextView(getContext());
                btnText.setText(label);
                btnText.setTextSize(14f);
                btnText.setTextColor(isSelected
                        ? requireContext().getColor(R.color.white)
                        : requireContext().getColor(R.color.text_secondary));
                btnText.setTypeface(null, isSelected ?
                        android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                btnText.setGravity(android.view.Gravity.CENTER);
                android.widget.FrameLayout.LayoutParams textLp =
                        new android.widget.FrameLayout.LayoutParams(
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(44));
                btnText.setLayoutParams(textLp);
                btnWrapper.addView(btnText);

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(col == 0 ? 0 : dpToPx(6), 0, 0, 0);
                rowLayout.addView(btnWrapper, lp);

                btnWrapper.setOnClickListener(v -> {
                    selectTimeframe(idx);
                    if (dialogHolder[0] != null) dialogHolder[0].dismiss();
                });
            }
            root.addView(rowLayout);
        }

        View divider = new View(getContext());
        divider.setBackgroundColor(requireContext().getColor(R.color.colorBorder));
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(1));
        divLp.setMargins(0, dpToPx(8), 0, dpToPx(12));
        root.addView(divider, divLp);

        AlertDialog dialog = new LAlertDialogBuilder(getContext())
                .setView(root)
                .setNegativeButton("Cancel", null)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }

        dialogHolder[0] = dialog;
        dialog.show();
    }

    @Override
    public void onTimeFrameSelected(String tf) {
        interval = tf;
        hideCrosshairInfo();
        fetchStockData(symbol, interval);
    }

    private void setActiveTFButton(com.google.android.material.button.MaterialButton selected) {
        activeTFButton = selected;
    }

    @Override
    public void onPause() {
        statusClock.removeCallbacks(statusTick);
        super.onPause();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getActivity() == null) return;
        statusClock.removeCallbacks(statusTick);
        statusClock.post(statusTick);
        SharedPreferences prefs = requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean savedDark = prefs.getBoolean(KEY_THEME, true);
        if (savedDark != isChartDark) {
            isChartDark = savedDark;
            isDarkTheme = savedDark;
            applyTheme();
            applyChartColors();
            if (!currentEntries.isEmpty()) {
                if (isCandleStick) updateCandleChart(currentEntries);
                else               updateLineChart(currentEntries);
            }
            updateChartThemeToggleLabel();
        }
        // The app can stay open for days: coming back to the chart brings the latest candle.
        boolean old = chartLoadedAt > 0
                && System.currentTimeMillis() - chartLoadedAt > REFRESH_AFTER_MS;
        if (old || displayedChangeBasis >= 0 && changeBasis(prefs) != displayedChangeBasis) {
            fetchStockData(symbol, interval);
        }
    }

    private void showCrosshairInfo(float price, int index) {
        String date = index >= 0 && index < dateLabels.size() ? dateLabels.get(index) : "";
        showCrosshairInfo(price, date);
        if (crosshairDetails == null) return;
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        if (index >= 0 && index < currentEntries.size()) {
            CandleEntry c = currentEntries.get(index);
            sb.append("O ").append(formatPrice(c.getOpen(), symbol))
              .append("  H ").append(formatPrice(c.getHigh(), symbol))
              .append("\nL ").append(formatPrice(c.getLow(), symbol))
              .append("  C ").append(formatPrice(c.getClose(), symbol));
            // How much this candle rose or fell: close against the previous close
            // (against its own open for the first candle).
            float base = index > 0 ? currentEntries.get(index - 1).getClose() : c.getOpen();
            if (base > 0f) {
                float change = c.getClose() - base;
                float changePct = change / base * 100f;
                String line = String.format(java.util.Locale.US, "Chg %s%s (%s%.2f%%)",
                        change >= 0 ? "+" : "-", formatPrice(Math.abs(change), symbol),
                        change >= 0 ? "+" : "-", Math.abs(changePct));
                int start = sb.length() + 1;
                sb.append("\n").append(line);
                sb.setSpan(new android.text.style.ForegroundColorSpan(
                                change >= 0 ? 0xFF22C55E : 0xFFEF4444),
                        start, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        if (showVolume && index >= 0 && index < currentVolumes.size()
                && currentVolumes.size() == currentEntries.size()) {
            if (sb.length() > 0) sb.append("\n");
            sb.append("Vol ").append(formatVolume(Math.max(0f, currentVolumes.get(index))));
        }
        crosshairDetails.setText(sb);
        crosshairDetails.setVisibility(sb.length() > 0 ? View.VISIBLE : View.GONE);
    }

    private void showCrosshairInfo(float price, String date) {
        if (crosshairInfoBar == null) return;
        isCrosshairActive = true;

        crosshairPriceValue = price;
        if (crosshairPrice != null) {
            crosshairPrice.setText("$" + formatPrice(price, symbol) + "  \uD83D\uDD14");
        }

        if (crosshairDate != null) {
            crosshairDate.setText(date);
        }
        placeCrosshairBox(Math.round(priceAxisWidth()));

        crosshairInfoBar.setVisibility(View.VISIBLE);
        if (chartHeader != null) chartHeader.setVisibility(View.INVISIBLE);
    }

    private void hideCrosshairInfo() {
        if (crosshairInfoBar == null) return;
        isCrosshairActive = false;
        updateCrosshairButton();
        crosshairInfoBar.setVisibility(View.GONE);
        if (chartHeader != null) chartHeader.setVisibility(View.VISIBLE);
        if (crosshairDetails != null) crosshairDetails.setVisibility(View.GONE);
        if (freeCrosshairOverlay != null) freeCrosshairOverlay.hide();
        if (candleStickChart != null) candleStickChart.highlightValue(null);
        if (lineChart        != null) lineChart.highlightValue(null);
    }

    private void setupChartGestures() {
        OnChartGestureListener gestureListener = new OnChartGestureListener() {
            @Override public void onChartGestureStart(MotionEvent me, ChartTouchListener.ChartGesture lastPerformedGesture) {}
            @Override public void onChartGestureEnd(MotionEvent me, ChartTouchListener.ChartGesture lastPerformedGesture) {}
            // Not used: the library stops watching the finger once a drag starts, so its long
            // press fires in the middle of a swipe. See trackLongPress.
            @Override public void onChartLongPressed(MotionEvent me) {}
            @Override public void onChartDoubleTapped(MotionEvent me) {
                // A double tap on anything that has a setting opens it (the volume, an average,
                // the line, a candle, the price line, the ATR text, the time axis, the +);
                // elsewhere it switches full screen.
                com.github.mikephil.charting.charts.BarLineChartBase<?> chart = visiblePriceChart();
                if (chart != null && isCrosshairActive && Math.hypot(me.getX() - freeCrosshairX,
                        me.getY() - freeCrosshairY) <= dpToPx(40)) {
                    showMagnetSheet();
                    return;
                }
                Runnable edit = chart == null ? null : editableAt(chart, me.getX(), me.getY());
                if (edit != null) { edit.run(); return; }
                if (isFullscreen) exitFullscreen(); else enterFullscreen();
            }
            @Override public void onChartSingleTapped(MotionEvent me) {
                if (drawMode != 0) { handleDrawTap(me); return; }
                if (isCrosshairActive) { hideCrosshairInfo(); return; }
                com.github.mikephil.charting.charts.BarLineChartBase<?> chart = visiblePriceChart();
                if (chart != null) {
                    int hit = findDrawingAt(chart, me.getX(), me.getY());
                    if (hit >= 0) showDrawingEditor(hit, me.getX(), me.getY());
                    else hideDrawingBar();
                }
            }
            @Override public void onChartFling(MotionEvent me1, MotionEvent me2, float velocityX, float velocityY) {}
            // Keep the lower panes in step in the same frame as the price chart (incl. fling).
            @Override public void onChartScale(MotionEvent me, float scaleX, float scaleY) {
                userMovedView = true;
                syncIndicatorViewport();
            }
            @Override public void onChartTranslate(MotionEvent me, float dX, float dY) {
                userMovedView = true;
                syncIndicatorViewport();
            }
        };
        if (candleStickChart != null) {
            candleStickChart.setOnChartGestureListener(gestureListener);
            attachCrosshairTouchListener(candleStickChart);
        }
        if (lineChart != null) {
            lineChart.setOnChartGestureListener(gestureListener);
            attachCrosshairTouchListener(lineChart);
        }
        forwardPaneTouchesToCrosshair(volumeChart);
        forwardPaneTouchesToCrosshair(indicatorChart);
    }

    /**
     * The + line runs down through the volume and indicator panes. While the + is up, a finger on
     * one of those panes drags it just like a finger on the price chart (and a tap there acts like
     * a tap on the chart), so the + can be moved from anywhere under it.
     */
    private void forwardPaneTouchesToCrosshair(CombinedChart pane) {
        if (pane == null) return;
        // A double tap on a lower pane edits it: the volume bars or the indicator.
        android.view.GestureDetector doubleTap = new android.view.GestureDetector(
                requireContext(), new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (isCrosshairActive) return false;
                if (pane == volumeChart) showVolumeDialog(); else showIndicatorsDialog();
                return true;
            }
        });
        pane.setOnTouchListener((view, event) -> {
            com.github.mikephil.charting.charts.BarLineChartBase<?> chart = visiblePriceChart();
            if (chart == null) return false;
            if (!isCrosshairActive) doubleTap.onTouchEvent(event);
            boolean forwarding = activeCrosshairChart == chart;
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                if (!isCrosshairActive) return true;
                if (view.getParent() != null) view.getParent().requestDisallowInterceptTouchEvent(true);
                forwarding = true;
            }
            if (!forwarding) return true;
            MotionEvent copy = MotionEvent.obtain(event);
            copy.offsetLocation(view.getLeft() - chart.getLeft(), view.getTop() - chart.getTop());
            chart.dispatchTouchEvent(copy);
            copy.recycle();
            return true;
        });
    }

    /**
     * What a double tap at this point of the price chart edits: the volume bars drawn on the chart,
     * a moving average or the Bollinger bands, or the price line. Null when there is nothing there.
     */
    @Nullable
    private Runnable editableAt(com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
                                float x, float y) {
        if (chart.getData() == null) return null;
        android.graphics.RectF content = chart.getViewPortHandler().getContentRect();
        // The time axis under the chart.
        if (y > content.bottom && y < content.bottom + dpToPx(34)
                && x >= content.left && x <= content.right) {
            return this::showTimeframeSheet;
        }
        if (!content.contains(x, y)) return null;
        float reach = dpToPx(22);
        com.github.mikephil.charting.utils.MPPointD at = chart.getTransformer(
                YAxis.AxisDependency.LEFT).getValuesByTouchPoint(x, y);
        float dataX = (float) at.x;
        com.github.mikephil.charting.utils.MPPointD.recycleInstance(at);
        Object firstSet = chart.getData().getDataSetCount() > 0
                ? chart.getData().getDataSetByIndex(0) : null;
        boolean volumeHit = false;
        for (Object o : chart.getData().getDataSets()) {
            if (o instanceof LineDataSet) {
                LineDataSet ds = (LineDataSet) o;
                if (!ds.isVisible()) continue;
                String label = ds.getLabel() == null ? "" : ds.getLabel();
                boolean average = label.startsWith("MA ") || label.startsWith("Bollinger")
                        || label.equals("150-day MA")
                        || (label.isEmpty() && (ds.getColor() & 0xFFFFFF) == 0x90A4AE);
                boolean priceLine = !isCandleStick && o == firstSet;
                if (!average && !priceLine) continue;
                Entry e = ds.getEntryForXValue(dataX, Float.NaN,
                        com.github.mikephil.charting.data.DataSet.Rounding.CLOSEST);
                if (e == null) continue;
                com.github.mikephil.charting.utils.MPPointD p = chart.getTransformer(
                        ds.getAxisDependency()).getPixelForValues(e.getX(), e.getY());
                float py = (float) p.y;
                float px = (float) p.x;
                com.github.mikephil.charting.utils.MPPointD.recycleInstance(p);
                if (Math.abs(py - y) <= reach && Math.abs(px - x) <= reach * 2) {
                    return priceLine ? (Runnable) this::showLineStyleDialog
                            : (Runnable) this::showIndicatorsDialog;
                }
            } else if (o instanceof BarDataSet && ((BarDataSet) o).isVisible()
                    && "Volume".equals(((BarDataSet) o).getLabel())) {
                BarDataSet ds = (BarDataSet) o;
                BarEntry e = ds.getEntryForXValue(dataX, Float.NaN,
                        com.github.mikephil.charting.data.DataSet.Rounding.CLOSEST);
                if (e == null) continue;
                com.github.mikephil.charting.utils.MPPointD p = chart.getTransformer(
                        ds.getAxisDependency()).getPixelForValues(e.getX(), e.getY());
                float top = (float) p.y;
                com.github.mikephil.charting.utils.MPPointD.recycleInstance(p);
                if (y >= top - dpToPx(6) && Math.abs(e.getX() - dataX) <= 0.6f) volumeHit = true;
            }
        }
        if (volumeHit) return this::showVolumeDialog;
        // The dashed line at the latest price.
        if (priceLineEnabled() && !currentEntries.isEmpty()) {
            float close = currentEntries.get(currentEntries.size() - 1).getClose();
            com.github.mikephil.charting.utils.MPPointD p = chart.getTransformer(
                    YAxis.AxisDependency.LEFT).getPixelForValues(0f, close);
            float py = (float) p.y;
            com.github.mikephil.charting.utils.MPPointD.recycleInstance(p);
            if (Math.abs(py - y) <= dpToPx(14)) return this::showPriceLineSheet;
        }
        // A candle: its type is the setting.
        if (isCandleStick) {
            for (Object o : chart.getData().getDataSets()) {
                if (!(o instanceof com.github.mikephil.charting.data.CandleDataSet)) continue;
                com.github.mikephil.charting.data.CandleDataSet ds =
                        (com.github.mikephil.charting.data.CandleDataSet) o;
                CandleEntry e = ds.getEntryForXValue(dataX, Float.NaN,
                        com.github.mikephil.charting.data.DataSet.Rounding.CLOSEST);
                if (e == null || Math.abs(e.getX() - dataX) > 0.5f) continue;
                com.github.mikephil.charting.utils.MPPointD hi = chart.getTransformer(
                        ds.getAxisDependency()).getPixelForValues(e.getX(), e.getHigh());
                com.github.mikephil.charting.utils.MPPointD lo = chart.getTransformer(
                        ds.getAxisDependency()).getPixelForValues(e.getX(), e.getLow());
                float top = (float) hi.y, bottom = (float) lo.y;
                com.github.mikephil.charting.utils.MPPointD.recycleInstance(hi);
                com.github.mikephil.charting.utils.MPPointD.recycleInstance(lo);
                if (y >= top - dpToPx(6) && y <= bottom + dpToPx(6)) {
                    return this::showChartTypeSheet;
                }
            }
        }
        return null;
    }

    /** Starts the long-press timer on touch, and stops it as soon as the finger moves. */
    private void trackLongPress(com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
                                MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                cancelLongPress(chart);
                float x = event.getX(), y = event.getY();
                // The price scale on the left has its own drag.
                if (isCrosshairActive
                        || x <= chart.getViewPortHandler().contentLeft() + dpToPx(24)) return;
                longPressDownX = x;
                longPressDownY = y;
                pendingLongPress = () -> {
                    pendingLongPress = null;
                    if (isAdded()) startCrosshair(chart, x, y);
                };
                chart.postDelayed(pendingLongPress,
                        android.view.ViewConfiguration.getLongPressTimeout());
                break;
            }
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(event.getX() - longPressDownX,
                        event.getY() - longPressDownY) > dpToPx(6)) {
                    cancelLongPress(chart);
                }
                break;
            default:
                // A second finger, or the finger lifted.
                cancelLongPress(chart);
                break;
        }
    }

    private void cancelLongPress(View chart) {
        if (pendingLongPress == null) return;
        chart.removeCallbacks(pendingLongPress);
        pendingLongPress = null;
    }

    /** Long press: the + appears under the finger and follows it without lifting. */
    private void startCrosshair(com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
                                float x, float y) {
        // End the chart's own gesture first, so the chart does not move under the +.
        long now = android.os.SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, x, y, 0);
        chart.onTouchEvent(cancel);
        cancel.recycle();
        panTracking = false;
        activeCrosshairChart = chart;
        crosshairDragStartTouchX = x;
        crosshairDragStartTouchY = y;
        crosshairDragStartX = x;
        crosshairDragStartY = y;
        crosshairGestureMoved = false;
        crosshairDismissGesture = false;
        chart.setDragEnabled(false);
        chart.setHighlightPerDragEnabled(false);
        updateFreeCrosshair(chart, x, y);
        chart.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
    }

    /** The crosshair button: shows the + in the middle of the chart, or hides it. */
    private void toggleCrosshair() {
        stopMeasure();
        if (isCrosshairActive) {
            hideCrosshairInfo();
            return;
        }
        com.github.mikephil.charting.charts.BarLineChartBase<?> chart = visiblePriceChart();
        if (chart != null) {
            android.graphics.RectF c = chart.getViewPortHandler().getContentRect();
            updateFreeCrosshair(chart, c.centerX(), c.centerY());
        }
    }

    private void updateCrosshairButton() {
        updateDrawToolsButton();
    }

    /**
     * Two fingers placed one above the other: moving them apart stretches the candles, together
     * squeezes them. Fingers side by side are left to the chart's sideways zoom.
     */
    private boolean handlePinchStretch(com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
                                       MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            pinchStretching = false;
            return false;
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount() == 2
                && !pinchStretching && !isCrosshairActive) {
            float spanX = Math.abs(event.getX(0) - event.getX(1));
            float spanY = Math.abs(event.getY(0) - event.getY(1));
            if (spanY <= spanX) return false;
            // The chart already saw the first finger: end its gesture so it does not pan too.
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            chart.onTouchEvent(cancel);
            cancel.recycle();
            panTracking = false;
            axisDragging = false;
            enterManualPriceScale(chart);
            YAxis left = chart.getAxisLeft();
            axisDragStartMin = left.getAxisMinimum();
            axisDragStartMax = left.getAxisMaximum();
            pinchStartSpan = Math.max(dpToPx(24), spanY);
            pinchStretching = true;
            return true;
        }
        if (!pinchStretching) return false;
        if (action == MotionEvent.ACTION_MOVE && event.getPointerCount() >= 2) {
            float span = Math.max(dpToPx(24), Math.abs(event.getY(0) - event.getY(1)));
            scalePriceRange(chart, pinchStartSpan / span);
        } else if (action == MotionEvent.ACTION_POINTER_UP) {
            // The finger that stays down does nothing until it is lifted.
            pinchStartSpan = 0f;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            pinchStretching = false;
        }
        return true;
    }

    /** Sets the price range to the one at the start of the gesture, times {@code factor}. */
    private void scalePriceRange(com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
                                 float factor) {
        if (factor <= 0f) return;
        float middle = (axisDragStartMin + axisDragStartMax) / 2f;
        float half = (axisDragStartMax - axisDragStartMin) / 2f * factor;
        chart.getAxisLeft().setAxisMinimum(middle - half);
        chart.getAxisLeft().setAxisMaximum(middle + half);
        chart.notifyDataSetChanged();
        chart.invalidate();
    }

    /**
     * Dragging the price scale on the left up or down stretches or squeezes the candles.
     * Returns true when the gesture belongs to the price scale, so the chart does not pan.
     */
    private boolean handlePriceAxisDrag(com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
                                        MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            android.graphics.RectF content = chart.getViewPortHandler().getContentRect();
            axisDragging = !isCrosshairActive && event.getX() <= content.left + dpToPx(24);
            axisDragMoved = false;
            axisDragStartY = event.getY();
            return axisDragging;
        }
        if (!axisDragging) return false;
        if (action == MotionEvent.ACTION_MOVE) {
            YAxis left = chart.getAxisLeft();
            if (!axisDragMoved) {
                if (Math.abs(event.getY() - axisDragStartY) < dpToPx(6)) return true;
                axisDragMoved = true;
                enterManualPriceScale(chart);
                axisDragStartY = event.getY();
                axisDragStartMin = left.getAxisMinimum();
                axisDragStartMax = left.getAxisMaximum();
            }
            float h = chart.getViewPortHandler().contentHeight();
            if (h <= 0f) return true;
            // Down squeezes the candles, up stretches them.
            scalePriceRange(chart, (float) Math.exp((event.getY() - axisDragStartY) / h * 2.2f));
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            axisDragging = false;
        }
        return true;
    }

    private void attachCrosshairTouchListener(
            com.github.mikephil.charting.charts.BarLineChartBase<?> chart) {
        chart.setOnTouchListener((view, event) -> {
            int action = event.getActionMasked();
            trackLongPress(chart, event);
            if (handlePinchStretch(chart, event)) return true;
            if (handlePriceAxisDrag(chart, event)) return true;
            if (action == MotionEvent.ACTION_DOWN) {
                crosshairDismissGesture = isCrosshairActive;
            }
            if (action == MotionEvent.ACTION_DOWN && isCrosshairActive) {
                activeCrosshairChart = chart;
                crosshairDragStartTouchX = event.getX();
                crosshairDragStartTouchY = event.getY();
                crosshairDragStartX = freeCrosshairX;
                crosshairDragStartY = freeCrosshairY;
                crosshairGestureMoved = false;
                chart.setDragEnabled(false);
                chart.setHighlightPerDragEnabled(false);
                return true;
            }

            if (activeCrosshairChart != chart) {
                trackVerticalPan(chart, event);
                return false;
            }

            if (action == MotionEvent.ACTION_MOVE) {
                float dx = event.getX() - crosshairDragStartTouchX;
                float dy = event.getY() - crosshairDragStartTouchY;
                if (Math.hypot(dx, dy) > dpToPx(8)) crosshairGestureMoved = true;
                updateFreeCrosshair(
                        chart,
                        crosshairDragStartX + dx,
                        crosshairDragStartY + dy);
                if (crosshairGestureMoved) updateEdgeScroll(chart);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                edgeScrollDir = 0;
                boolean tapped = crosshairDismissGesture
                        && action == MotionEvent.ACTION_UP && !crosshairGestureMoved;
                chart.setDragEnabled(true);
                chart.setHighlightPerDragEnabled(false);
                activeCrosshairChart = null;
                crosshairDismissGesture = false;
                if (tapped) {
                    // While drawing, a tap drops a point where the + is; otherwise it hides the +.
                    if (measureStage == 1 || measureStage == 2) placeMeasurePoint();
                    else if (drawMode != 0) placeDrawPointAtCrosshair();
                    else hideCrosshairInfo();
                }
            }
            // Consume the active free-crosshair gesture so the chart cannot snap it to a data point.
            return true;
        });
    }

    // ---- TradingView-style navigation -------------------------------------------------------

    private int edgeScrollDir = 0;
    private boolean edgeScrollRunning = false;
    private float panDownX, panDownY, panLastY;
    private boolean panTracking = false, panVertical = false;
    private boolean manualPriceScale = false;
    private View btnAutoScaleView;
    private boolean panDecided = false;
    private boolean axisDragging = false, axisDragMoved = false;
    private float axisDragStartY, axisDragStartMin, axisDragStartMax;
    private boolean pinchStretching = false;
    private float pinchStartSpan;
    private Runnable pendingLongPress;
    private float longPressDownX, longPressDownY;
    /** First candle of the chosen range; older loaded candles are reached by swiping. */
    private int rangeStartIndex = 0;
    /** Empty candle slots kept after the latest one, so it can be pulled away from the edge. */
    private int rightPadBars = 3;

    private final Runnable edgeScrollRunnable = new Runnable() {
        @Override public void run() {
            com.github.mikephil.charting.charts.BarLineChartBase<?> chart = activeCrosshairChart;
            if (chart == null || edgeScrollDir == 0) { edgeScrollRunning = false; return; }
            float range = chart.getHighestVisibleX() - chart.getLowestVisibleX();
            float step = Math.max(0.4f, range * 0.02f) * edgeScrollDir;
            chart.moveViewToX(chart.getLowestVisibleX() + step);
            userMovedView = true;
            updateFreeCrosshair(chart, freeCrosshairX, freeCrosshairY);
            chart.postDelayed(this, 30);
        }
    };

    /** Dragging the + into the left or right edge scrolls the chart under it. */
    private void updateEdgeScroll(com.github.mikephil.charting.charts.BarLineChartBase<?> chart) {
        android.graphics.RectF content = chart.getViewPortHandler().getContentRect();
        float zone = dpToPx(20);
        int dir = freeCrosshairX < content.left + zone ? -1
                : (freeCrosshairX > content.right - zone ? 1 : 0);
        edgeScrollDir = dir;
        if (dir != 0 && !edgeScrollRunning) {
            edgeScrollRunning = true;
            chart.postDelayed(edgeScrollRunnable, 30);
        }
    }

    /**
     * Free vertical panning like TradingView: a mostly vertical one-finger drag moves the price
     * scale up or down. The price axis then stops auto-fitting until "Auto" is tapped.
     */
    private void trackVerticalPan(com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
                                  MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                panTracking = true;
                panVertical = false;
                panDecided = false;
                panDownX = event.getX();
                panDownY = event.getY();
                panLastY = event.getY();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                panTracking = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (!panTracking || event.getPointerCount() != 1) break;
                float totalDx = event.getX() - panDownX;
                float totalDy = event.getY() - panDownY;
                if (!panDecided) {
                    // The direction is chosen once per swipe, so a sideways swipe that drifts
                    // up or down never takes the price scale off automatic.
                    if (Math.hypot(totalDx, totalDy) < dpToPx(10)) break;
                    panDecided = true;
                    panVertical = manualPriceScale
                            || Math.abs(totalDy) > Math.abs(totalDx) * 1.7f;
                    if (panVertical) {
                        enterManualPriceScale(chart);
                        panLastY = event.getY();
                    }
                    break;
                }
                if (!panVertical) break;
                float dy = event.getY() - panLastY;
                panLastY = event.getY();
                YAxis left = chart.getAxisLeft();
                float h = chart.getViewPortHandler().contentHeight();
                if (h <= 0f) break;
                float delta = dy / h * (left.getAxisMaximum() - left.getAxisMinimum());
                left.setAxisMinimum(left.getAxisMinimum() + delta);
                left.setAxisMaximum(left.getAxisMaximum() + delta);
                chart.notifyDataSetChanged();
                chart.invalidate();
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                panTracking = false;
                panVertical = false;
                break;
            default:
                break;
        }
    }

    private void enterManualPriceScale(com.github.mikephil.charting.charts.BarLineChartBase<?> chart) {
        if (!manualPriceScale) {
            manualPriceScale = true;
            YAxis left = chart.getAxisLeft();
            float min = left.getAxisMinimum(), max = left.getAxisMaximum();
            chart.setAutoScaleMinMaxEnabled(false);
            left.setAxisMinimum(min);
            left.setAxisMaximum(max);
        }
        if (btnAutoScaleView != null) btnAutoScaleView.setVisibility(View.VISIBLE);
    }

    /** Back to the automatic price scale that fits the visible candles. */
    private void resetPriceScale() {
        manualPriceScale = false;
        if (btnAutoScaleView != null) btnAutoScaleView.setVisibility(View.GONE);
        com.github.mikephil.charting.charts.BarLineChartBase<?>[] charts = {candleStickChart, lineChart};
        for (com.github.mikephil.charting.charts.BarLineChartBase<?> c : charts) {
            if (c == null) continue;
            c.setAutoScaleMinMaxEnabled(true);
            c.getAxisLeft().resetAxisMinimum();
            c.getAxisLeft().resetAxisMaximum();
            c.notifyDataSetChanged();
            c.invalidate();
        }
    }

    private void updateFreeCrosshair(
            com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
            float touchX, float touchY) {
        if (chart.getData() == null || chart.getData().getDataSetCount() == 0 || dateLabels.isEmpty()) return;

        android.graphics.RectF content = chart.getViewPortHandler().getContentRect();
        float x = Math.max(content.left, Math.min(touchX, content.right));
        float y = Math.max(content.top, Math.min(touchY, content.bottom));
        freeCrosshairX = x;
        freeCrosshairY = y;
        com.github.mikephil.charting.utils.MPPointD values =
                chart.getTransformer(com.github.mikephil.charting.components.YAxis.AxisDependency.LEFT)
                        .getValuesByTouchPoint(x, y);

        float dataX = Math.max(0f, Math.min((float) values.x, dateLabels.size() - 1f));
        float price = (float) values.y;
        com.github.mikephil.charting.utils.MPPointD.recycleInstance(values);
        int snapIndex = Math.max(0, Math.min(Math.round(dataX), dateLabels.size() - 1));
        // The magnet only helps when a line or the measure arrow is being placed; a plain + moves freely.
        boolean placing = drawMode != 0 || measureStage == 1 || measureStage == 2;
        if (magnetLevel > 0 && placing && snapIndex < currentEntries.size()) {
            // Magnet: the candle's centre and its nearest open/high/low/close. A strong magnet
            // always jumps there; a weak one only when the + is already close to it.
            CandleEntry c = currentEntries.get(snapIndex);
            float[] levels = isCandleStick
                    ? new float[]{c.getOpen(), c.getHigh(), c.getLow(), c.getClose()}
                    : new float[]{c.getClose()};
            float best = levels[0];
            for (float lv : levels) if (Math.abs(lv - price) < Math.abs(best - price)) best = lv;
            com.github.mikephil.charting.utils.MPPointD px = chart.getTransformer(
                    com.github.mikephil.charting.components.YAxis.AxisDependency.LEFT)
                    .getPixelForValues(snapIndex, best);
            float snapX = Math.max(content.left, Math.min((float) px.x, content.right));
            float snapY = Math.max(content.top, Math.min((float) px.y, content.bottom));
            com.github.mikephil.charting.utils.MPPointD.recycleInstance(px);
            if (magnetLevel == 2 || Math.hypot(snapX - x, snapY - y) <= dpToPx(22)) {
                price = best;
                dataX = snapIndex;
                x = snapX;
                y = snapY;
                freeCrosshairX = x;
                freeCrosshairY = y;
            }
        }
        crosshairIndex = snapIndex;
        crosshairValue = price;

        chart.highlightValue(null, false);
        if (freeCrosshairOverlay != null) {
            // The overlay covers the whole chart card while the chart itself starts lower
            // (below the price header), so move the cross into the overlay's coordinates.
            float dx = chart.getLeft() - freeCrosshairOverlay.getLeft();
            float dy = chart.getTop() - freeCrosshairOverlay.getTop();
            android.graphics.RectF shifted = new android.graphics.RectF(content);
            shifted.offset(dx, dy);
            float lineBottom = shifted.bottom;
            for (CombinedChart pane : new CombinedChart[]{volumeChart, indicatorChart}) {
                if (pane == null || pane.getVisibility() != View.VISIBLE) continue;
                float paneBottom = pane.getTop() - freeCrosshairOverlay.getTop()
                        + pane.getViewPortHandler().contentBottom();
                lineBottom = Math.max(lineBottom, paneBottom);
            }
            freeCrosshairOverlay.showAt(x + dx, y + dy, shifted, lineBottom,
                    formatPrice(price, symbol));
        }
        if (!isCrosshairActive) {
            isCrosshairActive = true;
            updateCrosshairButton();
        }
        int dateIndex = Math.max(0, Math.min(Math.round(dataX), dateLabels.size() - 1));
        showCrosshairInfo(price, dateIndex);
        if (measureStage == 2) updateMeasureDisplay(chart);
    }

    private void updateTickerButtonLabel() {
        if (btnTickerSelect == null) return;
        btnTickerSelect.setText(cleanDisplaySymbol(symbol));
    }

    private void showTickerInputDialog() {
        TickerSearchSheet sheet = new TickerSearchSheet();
        sheet.setOnTickerSelectedListener(sym -> openChartFromInput(sym));
        sheet.show(getParentFragmentManager(), "ticker_search");
    }

    private void enterFullscreen() {
        if (isFullscreen || chartContainer == null) return;
        isFullscreen = true;
        chartOriginalParams = chartContainer.getLayoutParams();
        if (headerSection   != null) headerSection.setVisibility(View.GONE);
        if (searchSection   != null) searchSection.setVisibility(View.GONE);
        if (bottomBar       != null) bottomBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        lp.setMargins(0, 0, 0, 0);
        chartContainer.setLayoutParams(lp);
        if (btnExitFullscreen != null) btnExitFullscreen.setVisibility(View.VISIBLE);
        redrawAfterResize();
    }

    /** After the chart card changes size, rebuild panes + data so volume/indicators stay visible. */
    private void redrawAfterResize() {
        hideCrosshairInfo();
        if (chartContainer == null) return;
        chartContainer.post(() -> {
            if (!isAdded()) return;
            layoutPanes();
            refreshCandlesSafely();
        });
    }

    private void exitFullscreen() {
        if (!isFullscreen || chartContainer == null) return;
        isFullscreen = false;
        if (chartOriginalParams != null) {
            chartContainer.setLayoutParams(chartOriginalParams);
        } else {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0);
            lp.weight = 1;
            lp.setMargins(dpToPx(12), dpToPx(8), dpToPx(12), 0);
            chartContainer.setLayoutParams(lp);
        }
        if (headerSection   != null) headerSection.setVisibility(View.VISIBLE);
        if (btnExitFullscreen != null) btnExitFullscreen.setVisibility(View.GONE);
        redrawAfterResize();
    }

    private int dpToPx(int dp) {
        return getContext() != null ? Ui.dp(getContext(), dp)
                : Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private void applyTheme() {
        int bgColor   = isDarkTheme ? DARK_BG       : LIGHT_BG;
        int cardColor = isDarkTheme ? DARK_CARD     : LIGHT_CARD;
        int textPri   = isDarkTheme ? DARK_TEXT_PRI : LIGHT_TEXT_PRI;
        int textSec   = isDarkTheme ? DARK_TEXT_SEC : LIGHT_TEXT_SEC;

        if (chartRootLayout != null) chartRootLayout.setBackgroundColor(bgColor);
        if (headerSection instanceof com.google.android.material.card.MaterialCardView) {
            ((com.google.android.material.card.MaterialCardView) headerSection)
                    .setCardBackgroundColor(cardColor);
        }
        if (bottomBar       != null) bottomBar.setBackgroundColor(cardColor);

        if (tickerLabelTop  != null) tickerLabelTop.setTextColor(textPri);
        if (chartTickerTitle != null) chartTickerTitle.setTextColor(textPri);
        if (tickerText      != null) tickerText.setTextColor(textPri);
        if (timeFrameText   != null) timeFrameText.setTextColor(textSec);
        applyChartColors();
    }

    private void applyChartColors() {
        int chartCard = isChartDark ? DARK_CARD     : LIGHT_CARD;
        int chartSec  = isChartDark ? DARK_TEXT_SEC : LIGHT_TEXT_SEC;
        if (chartContainer instanceof com.google.android.material.card.MaterialCardView) {
            ((com.google.android.material.card.MaterialCardView) chartContainer)
                    .setCardBackgroundColor(chartCard);
        }
        if (candleStickChart != null) {
            candleStickChart.setBackgroundColor(chartCard);
            candleStickChart.getXAxis().setTextColor(chartSec);
            candleStickChart.getAxisLeft().setTextColor(chartSec);
            candleStickChart.getAxisRight().setTextColor(chartSec);
            candleStickChart.invalidate();
        }
        if (lineChart != null) {
            lineChart.setBackgroundColor(chartCard);
            lineChart.getXAxis().setTextColor(chartSec);
            lineChart.getAxisLeft().setTextColor(chartSec);
            lineChart.invalidate();
        }
    }

    private void updateChartThemeToggleLabel() {
        if (btnChartThemeToggle != null)
            btnChartThemeToggle.setText(isChartDark ? "\u2600\uFE0F" : "\uD83C\uDF19");
    }

    private void setupCandleChartStyle() {
        if (candleStickChart == null) return;
        int cardColor = isChartDark ? DARK_CARD : LIGHT_CARD;
        int textSec   = isChartDark ? DARK_TEXT_SEC : LIGHT_TEXT_SEC;
        candleStickChart.setBackgroundColor(cardColor);
        candleStickChart.setDrawGridBackground(false);
        candleStickChart.getDescription().setEnabled(false);
        candleStickChart.getLegend().setEnabled(false);
        candleStickChart.setNoDataText(AppLanguage.tr("Loading..."));
        candleStickChart.setTouchEnabled(true);
        candleStickChart.setDragEnabled(true);
        candleStickChart.setScaleEnabled(true);
        candleStickChart.setScaleXEnabled(true);
        // Zoom only sideways (like pro charting apps); the price axis auto-fits what is visible.
        // Y zoom picked by finger angle made pinches jump between X and Y zoom.
        candleStickChart.setScaleYEnabled(false);
        candleStickChart.setAutoScaleMinMaxEnabled(true);
        candleStickChart.setPinchZoom(false);
        candleStickChart.setDoubleTapToZoomEnabled(false);
        candleStickChart.setDragDecelerationEnabled(true);
        candleStickChart.setDragDecelerationFrictionCoef(0.92f);
        candleStickChart.setHighlightPerTapEnabled(false);
        candleStickChart.setHighlightPerDragEnabled(false);
        candleStickChart.setExtraTopOffset(4f);
        XAxis xAxis = candleStickChart.getXAxis();
        xAxis.setDrawGridLines(false);
        xAxis.setDrawAxisLine(false);
        xAxis.setTextColor(textSec);
        xAxis.setTextSize(10f);
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setSpaceMin(0.5f);
        xAxis.setSpaceMax(0.5f);
        xAxis.setLabelCount(4, false);
        xAxis.setGranularityEnabled(true);
        xAxis.setGranularity(1f);
        xAxis.setAvoidFirstLastClipping(true);
        xAxis.setValueFormatter(new ValueFormatter() {
            @Override public String getFormattedValue(float value) {
                int i = (int) value;
                return (i >= 0 && i < dateLabels.size()) ? dateLabels.get(i) : "";
            }
        });
        YAxis leftAxis = candleStickChart.getAxisLeft();
        leftAxis.setDrawGridLines(false);
        leftAxis.setDrawAxisLine(false);
        leftAxis.setTextColor(textSec);
        leftAxis.setTextSize(10f);
        leftAxis.setLabelCount(5, false);
        // Right axis = volume scale. Labels sit inside the chart so the plot width
        // (and alignment with the indicator pane) does not change.
        YAxis volumeAxis = candleStickChart.getAxisRight();
        volumeAxis.setEnabled(true);
        volumeAxis.setDrawGridLines(false);
        volumeAxis.setDrawAxisLine(false);
        volumeAxis.setPosition(YAxis.YAxisLabelPosition.INSIDE_CHART);
        volumeAxis.setTextColor(textSec);
        volumeAxis.setTextSize(9f);
        // The axis spans 4.5x the top bar, so 10 evenly spaced labels land on
        // 0, 50% and 100% of the highest bar; anything above that is left blank.
        volumeAxis.setLabelCount(10, true);
        volumeAxis.setValueFormatter(new ValueFormatter() {
            @Override public String getFormattedValue(float value) {
                if (value <= 0f || volumeAxisTop <= 0f || value > volumeAxisTop * 1.01f) return "";
                return formatVolume(value);
            }
        });
    }

    static String formatVolume(double v) {
        double a = Math.abs(v);
        if (a >= 1e9) return String.format(Locale.US, "%.1fB", v / 1e9);
        if (a >= 1e6) return String.format(Locale.US, "%.1fM", v / 1e6);
        if (a >= 1e3) return String.format(Locale.US, "%.1fK", v / 1e3);
        return String.format(Locale.US, "%.0f", v);
    }

    private void setupLineChartStyle() {
        if (lineChart == null) return;
        int cardColor = isChartDark ? DARK_CARD : LIGHT_CARD;
        int textSec   = isChartDark ? DARK_TEXT_SEC : LIGHT_TEXT_SEC;
        lineChart.setBackgroundColor(cardColor);
        lineChart.setDrawGridBackground(false);
        lineChart.getDescription().setEnabled(false);
        lineChart.getLegend().setEnabled(false);
        lineChart.setNoDataText(AppLanguage.tr("Loading..."));
        lineChart.setTouchEnabled(true);
        lineChart.setDragEnabled(true);
        lineChart.setScaleEnabled(true);
        lineChart.setScaleXEnabled(true);
        // Zoom only sideways (like pro charting apps); the price axis auto-fits what is visible.
        // Y zoom picked by finger angle made pinches jump between X and Y zoom.
        lineChart.setScaleYEnabled(false);
        lineChart.setAutoScaleMinMaxEnabled(true);
        lineChart.setPinchZoom(false);
        lineChart.setDoubleTapToZoomEnabled(false);
        lineChart.setDragDecelerationEnabled(true);
        lineChart.setDragDecelerationFrictionCoef(0.92f);
        lineChart.setHighlightPerTapEnabled(false);
        lineChart.setHighlightPerDragEnabled(false);
        lineChart.setExtraTopOffset(4f);
        XAxis xAxis = lineChart.getXAxis();
        xAxis.setDrawGridLines(false);
        xAxis.setDrawAxisLine(false);
        xAxis.setTextColor(textSec);
        xAxis.setTextSize(10f);
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setSpaceMin(0.5f);
        xAxis.setSpaceMax(0.5f);
        xAxis.setLabelCount(4, false);
        xAxis.setGranularityEnabled(true);
        xAxis.setGranularity(1f);
        xAxis.setAvoidFirstLastClipping(true);
        xAxis.setValueFormatter(new ValueFormatter() {
            @Override public String getFormattedValue(float value) {
                int i = (int) value;
                return (i >= 0 && i < dateLabels.size()) ? dateLabels.get(i) : "";
            }
        });
        YAxis leftAxis = lineChart.getAxisLeft();
        leftAxis.setDrawGridLines(false);
        leftAxis.setDrawAxisLine(false);
        leftAxis.setTextColor(textSec);
        leftAxis.setTextSize(10f);
        leftAxis.setLabelCount(5, false);
        lineChart.getAxisRight().setEnabled(false);
    }

    private void setupClickListeners() {
        if (btnTickerSelect != null) {
            btnTickerSelect.setOnClickListener(v -> showTickerInputDialog());
        }

        if (btnTimeframePicker != null) {
            btnTimeframePicker.setOnClickListener(v -> showTimeframeDialog());
        }

        PullRefreshLayout pullRefresh = pullRefreshLayout;
        if (pullRefresh != null) {
            // The charts handle their own drags (crosshair, pan), so a gesture that starts on a
            // chart never refreshes the page.
            pullRefresh.addBlockedView(candleStickChart);
            pullRefresh.addBlockedView(lineChart);
            pullRefresh.addBlockedView(volumeChart);
            pullRefresh.addBlockedView(indicatorChart);
            pullRefresh.addBlockedView(measureOverlay);
            pullRefresh.addBlockedView(btnTimeframe);
            pullRefresh.setRefreshAction(() -> fetchStockData(symbol, interval));
        }

        if (btnChartAi != null) {
            btnChartAi.setOnClickListener(x -> AiChatDialog.showForChart(
                    requireContext(), cleanDisplaySymbol(symbol), buildChartAiContext()));
        }
        if (btnChartMenu != null) {
            btnChartMenu.setOnClickListener(this::showChartMenu);
        }

        if (btnMagnetMode != null) {
            updateMagnetModeLabel();
            btnMagnetMode.setOnClickListener(v -> showMagnetSheet());
        }

        if (btnChartThemeToggle != null) {
            btnChartThemeToggle.setOnClickListener(v -> {
                isChartDark = !isChartDark;
                isDarkTheme = isChartDark;
                SharedPreferences prefs = requireActivity()
                        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                prefs.edit().putBoolean(KEY_THEME, isChartDark).apply();
                AppCompatDelegate.setDefaultNightMode(
                        isChartDark ? AppCompatDelegate.MODE_NIGHT_YES
                                    : AppCompatDelegate.MODE_NIGHT_NO);
                applyTheme();
                applyChartColors();
                if (!currentEntries.isEmpty()) {
                    if (isCandleStick) updateCandleChart(currentEntries);
                    else               updateLineChart(currentEntries);
                }
                updateChartThemeToggleLabel();
            });
        }

        if (btnExitFullscreen != null) btnExitFullscreen.setOnClickListener(v -> exitFullscreen());
        if (btnAutoScaleView != null) btnAutoScaleView.setOnClickListener(v -> resetPriceScale());
        if (btnDrawTools != null) btnDrawTools.setOnClickListener(v -> showDrawingDialog());
        if (chartCardInfo != null) {
            // A double tap on the ATR and market cap text opens their settings.
            android.view.GestureDetector cardTap = new android.view.GestureDetector(
                    requireContext(), new android.view.GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    showCardInfoSheet();
                    return true;
                }
            });
            chartCardInfo.setOnTouchListener((v, event) -> cardTap.onTouchEvent(event));
        }
        if (btnTimeframe != null) {
            updateTimeframeButton();
            // A tap opens the time settings; dragging up or down spins through the candle sizes.
            new TimeframeWheel(btnTimeframe, CANDLE_LABELS, isChartDark,
                    this::candleIndex, i -> selectCandleSize(CANDLE_VALUES[i]),
                    this::showTimeframeSheet);
        }
    }

    private int candleIndex() {
        for (int i = 0; i < CANDLE_VALUES.length; i++) {
            if (CANDLE_VALUES[i] == candleMinutes) return i;
        }
        return 0;
    }

    private void updateTimeframeButton() {
        if (btnTimeframe != null) btnTimeframe.setText(CANDLE_LABELS[candleIndex()]);
    }

    /** Only the time settings: how much time one candle covers and how far back to look. */
    private void showTimeframeSheet() {
        if (getContext() == null) return;
        Context context = requireContext();
        int secondaryText = isChartDark ? DARK_TEXT_SEC : LIGHT_TEXT_SEC;
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = dpToPx(18);
        content.setPadding(padding, padding, padding, padding);
        android.graphics.drawable.GradientDrawable background =
                new android.graphics.drawable.GradientDrawable();
        background.setColor(isChartDark ? DARK_CARD : LIGHT_CARD);
        background.setCornerRadius(dpToPx(20));
        background.setStroke(dpToPx(1), context.getColor(R.color.colorBorder));

        TextView title = new TextView(context);
        title.setText("Timeframe");
        title.setTextColor(isChartDark ? DARK_TEXT_PRI : LIGHT_TEXT_PRI);
        title.setTextSize(18f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        content.addView(title);
        TextView subtitle = new TextView(context);
        subtitle.setText("Tip: drag the timeframe button up or down to change it fast");
        subtitle.setTextColor(secondaryText);
        subtitle.setTextSize(13f);
        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subtitleParams.bottomMargin = dpToPx(14);
        content.addView(subtitle, subtitleParams);

        AlertDialog[] dialogHolder = new AlertDialog[1];
        addChartMenuChoices(content, "TIMEFRAME (EACH CANDLE)", CANDLE_LABELS, 4,
                candleIndex(), secondaryText, dialogHolder,
                i -> selectCandleSize(CANDLE_VALUES[i]));
        addChartMenuChoices(content, "VISIBLE RANGE (ON SCREEN)", getTimeframeLabels(), 5,
                currentTFIndex, secondaryText, dialogHolder, this::selectTimeframe);

        android.widget.ScrollView scroll = new android.widget.ScrollView(context);
        scroll.addView(content);
        dialogHolder[0] = new LAlertDialogBuilder(context)
                .setView(scroll)
                .setNegativeButton("Close", null)
                .create();
        dialogHolder[0].show();
        if (dialogHolder[0].getWindow() != null) {
            dialogHolder[0].getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.InsetDrawable(background, dpToPx(10)));
        }
    }

    /** Candles or line. */
    private void showChartTypeSheet() {
        if (getContext() == null) return;
        ChoiceSheet.create(requireContext(), isChartDark, "Chart type",
                "How the price is drawn")
                .options(null,
                        new String[]{"Candlesticks", "Line"},
                        new String[]{"Open, high, low and close of every candle",
                                "One line through the closing prices"},
                        new String[]{"\u25AE", "\u25A4"},
                        isCandleStick ? 0 : 1, true, which -> {
                            if ((which == 0) != isCandleStick) toggleChartType();
                        })
                .show("Close", null);
    }

    /** The dashed line at the latest price. */
    private void showPriceLineSheet() {
        if (getContext() == null) return;
        ChoiceSheet.create(requireContext(), isChartDark, "Price line",
                "A dashed line at the latest price, green or red like the last candle")
                .options(null,
                        new String[]{"Show", "Hide"}, null,
                        new String[]{"\u2504", "\u2715"},
                        priceLineEnabled() ? 0 : 1, true, which -> {
                            requireActivity().getSharedPreferences(MainActivity.PREFS_NAME,
                                    Context.MODE_PRIVATE).edit()
                                    .putBoolean(KEY_PRICE_LINE, which == 0).apply();
                            refreshCandlesSafely();
                        })
                .chips("PRE-MARKET AND AFTER-HOURS", EXTENDED_LABELS,
                        extendedChoice(requireContext().getSharedPreferences(
                                MainActivity.PREFS_NAME, Context.MODE_PRIVATE)), which -> {
                            saveExtendedChoice(requireContext().getSharedPreferences(
                                    MainActivity.PREFS_NAME, Context.MODE_PRIVATE), which);
                            if (which == 2) extendedHours = null;
                            else fetchExtendedHours(symbol, chartRequestGeneration);
                            refreshCandlesSafely();
                        })
                .show("Close", null);
    }

    /** Runs what Settings or a tip asked for: "menu" opens the chart options, "draw" the tools. */
    private void runPendingChartAction() {
        if (!isAdded() || getView() == null) return;
        String action = SettingsLinks.takeChartAction();
        if (action == null) return;
        if ("draw".equals(action)) {
            showDrawingDialog();
        } else if (btnChartMenu != null) {
            showChartMenu(btnChartMenu);
        }
    }

    private void showChartMenu(View anchor) {
        Context context = requireContext();
        int surface = isChartDark ? DARK_CARD : LIGHT_CARD;
        int primaryText = isChartDark ? DARK_TEXT_PRI : LIGHT_TEXT_PRI;
        int secondaryText = isChartDark ? DARK_TEXT_SEC : LIGHT_TEXT_SEC;

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = dpToPx(18);
        content.setPadding(padding, padding, padding, padding);
        android.graphics.drawable.GradientDrawable background =
                new android.graphics.drawable.GradientDrawable();
        background.setColor(surface);
        background.setCornerRadius(dpToPx(20));
        background.setStroke(dpToPx(1), context.getColor(R.color.colorBorder));

        TextView title = new TextView(context);
        title.setText("Chart options");
        title.setTextColor(primaryText);
        title.setTextSize(18f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        content.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText(ScreenInfo.CHART);
        subtitle.setTextColor(secondaryText);
        subtitle.setTextSize(13f);
        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subtitleParams.bottomMargin = dpToPx(14);
        content.addView(subtitle, subtitleParams);

        // The time settings are not here: they live on the timeframe button next to the pencil.
        AlertDialog[] dialogHolder = new AlertDialog[1];

        TextView displayTitle = new TextView(context);
        displayTitle.setText("DISPLAY");
        displayTitle.setTextColor(secondaryText);
        displayTitle.setTextSize(11f);
        displayTitle.setLetterSpacing(0.08f);
        displayTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams displayTitleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        displayTitleParams.bottomMargin = dpToPx(8);
        content.addView(displayTitle, displayTitleParams);

        List<Object[]> tiles = new ArrayList<>();
        tiles.add(new Object[]{isCandleStick ? "\u25AE" : "\u25A4", "Chart type",
                isCandleStick ? "Candlesticks" : "Line", false,
                (Runnable) this::showChartTypeSheet});
        if (!isCandleStick) {
            tiles.add(new Object[]{"\u2571", "Line style",
                    LINE_COLOR_NAMES[lineColorIndex()], false,
                    (Runnable) this::showLineStyleDialog});
        }
        tiles.add(new Object[]{"\uD83D\uDCF7", "Save image", "To the gallery", false,
                (Runnable) this::saveChartImage});
        tiles.add(new Object[]{"\u2139", "Card info", cardInfoSummary(),
                StockMetrics.anyShown(context), (Runnable) this::showCardInfoSheet});
        tiles.add(new Object[]{"\u2248", "Indicators", indicatorSummary(),
                !"None".equals(indicatorSummary()), (Runnable) this::showIndicatorsDialog});
        tiles.add(new Object[]{"\uD83D\uDD14", "Price alert",
                isCrosshairActive ? "At crosshair" : "Set alert", false,
                (Runnable) () -> showChartAlertDialog(
                        isCrosshairActive ? crosshairPriceValue : lastPrice)});
        tiles.add(new Object[]{"\u271B", "Crosshair magnet", magnetSummary(), magnetLevel != 0,
                (Runnable) this::showMagnetSheet});
        tiles.add(new Object[]{"\u2504", "Price line", priceLineEnabled() ? "Shown" : "Hidden",
                priceLineEnabled(), (Runnable) this::showPriceLineSheet});
        tiles.add(new Object[]{"\u2699", "All chart settings", "In Settings", false,
                (Runnable) () -> SettingsLinks.openSettings(requireActivity(), "hub_chart")});
        for (int i = 0; i < tiles.size(); i += 2) {
            LinearLayout tileRow = new LinearLayout(context);
            tileRow.setOrientation(LinearLayout.HORIZONTAL);
            addChartMenuTile(tileRow, tiles.get(i), primaryText, secondaryText, dialogHolder, false);
            if (i + 1 < tiles.size()) {
                addChartMenuTile(tileRow, tiles.get(i + 1), primaryText, secondaryText,
                        dialogHolder, true);
            } else {
                View filler = new View(context);
                LinearLayout.LayoutParams fillerParams = new LinearLayout.LayoutParams(0, 1, 1f);
                fillerParams.leftMargin = dpToPx(8);
                tileRow.addView(filler, fillerParams);
            }
            LinearLayout.LayoutParams tileRowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tileRowParams.bottomMargin = dpToPx(6);
            content.addView(tileRow, tileRowParams);
        }

        android.widget.ScrollView scroll = new android.widget.ScrollView(context);
        scroll.addView(content);
        dialogHolder[0] = new LAlertDialogBuilder(context)
                .setView(scroll)
                .setNegativeButton("Close", null)
                .create();
        // Not an OnShowListener: that would replace the one that translates the dialog.
        dialogHolder[0].show();
        if (dialogHolder[0].getWindow() != null) {
            // The card is the window's background, so the Close button sits inside it.
            dialogHolder[0].getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.InsetDrawable(background, dpToPx(10)));
        }
    }

    /** Volume: off, in its own pane, or drawn on the price chart (candles only). */
    private void showVolumeDialog() {
        int current = !showVolume ? 0 : (volumeSeparate ? 1 : 2);
        ChoiceSheet.create(requireContext(), isChartDark, "Volume", "Where to show the trading volume")
                .options(null,
                        new String[]{"No volume", "Own pane under the chart",
                                "On the price chart (candles)"},
                        new String[]{"Hide the volume bars", "A separate strip below the candles",
                                "Bars at the bottom of the candles"},
                        new String[]{"\u2715", "\u25A4", "\u25A5"},
                        current, true, which -> {
                            showVolume = which != 0;
                            if (which != 0) volumeSeparate = which == 1;
                            requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                    .edit()
                                    .putBoolean("chart_show_volume", showVolume)
                                    .putBoolean("chart_volume_separate", volumeSeparate).apply();
                            refreshCandlesSafely();
                        })
                .chips("BAR COLORS", new String[]{"By candle", "By daily change"},
                        volumeColorByOpen ? 0 : 1, which -> {
                            volumeColorByOpen = which == 0;
                            requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                    .edit().putBoolean("chart_volume_color_open", volumeColorByOpen)
                                    .apply();
                            refreshCandlesSafely();
                        })
                .chips("30 DAY AVERAGE", new String[]{"Show", "Hide"},
                        chartOption(KEY_VOLUME_AVERAGE) ? 0 : 1, which -> {
                            requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                    .edit().putBoolean(KEY_VOLUME_AVERAGE, which == 0).apply();
                            refreshCandlesSafely();
                        })
                .show("Close", null);
    }

    private String cardInfoSummary() {
        Context context = requireContext();
        int atr = StockMetrics.atrMode(context);
        boolean cap = StockMetrics.capMode(context) != 0;
        if (atr == StockMetrics.ATR_OFF && !cap) return "Off";
        String atrText = atr == StockMetrics.ATR_DOLLARS ? "ATR dollars"
                : atr == StockMetrics.ATR_PERCENT ? "ATR percent"
                : atr == StockMetrics.ATR_BOTH ? "ATR both" : "";
        return cap ? (atrText.isEmpty() ? "Market cap" : atrText + " + cap") : atrText;
    }

    /** The ATR and the market cap at the top right of the chart, as the user chose. */
    private void updateChartCardInfo() {
        if (chartCardInfo == null || getContext() == null) return;
        Context context = requireContext();
        if (!StockMetrics.anyShown(context) || symbol == null) {
            chartCardInfo.setVisibility(View.GONE);
            return;
        }
        String sym = symbol;
        StockMetrics.Info info = StockMetrics.cached(context, sym);
        showChartCardInfo(info);
        if (!StockMetrics.isFresh(info)) {
            StockMetrics.load(context, sym, fresh -> {
                if (isAdded() && sym.equals(symbol)) showChartCardInfo(fresh);
            });
        }
    }

    private void showChartCardInfo(StockMetrics.Info info) {
        if (chartCardInfo == null || getContext() == null) return;
        CharSequence text = StockMetrics.cardText(requireContext(), info, lastPrice);
        chartCardInfo.setText(text);
        chartCardInfo.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                StockMetrics.textSizeSp(requireContext()));
        chartCardInfo.setVisibility(text.length() == 0 ? View.GONE : View.VISIBLE);
        // Full screen has the exit button in this corner.
        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) chartCardInfo.getLayoutParams();
        p.setMarginEnd(dpToPx(isFullscreen ? 56 : 2));
        chartCardInfo.setLayoutParams(p);
        if (chartHeader != null) chartHeader.post(this::arrangeHeader);
    }

    /**
     * The symbol, price and change float over the chart. They stay in the middle unless the texts
     * in the corner need that place; on a very low window they take one line instead of three.
     */
    private void arrangeHeader() {
        if (chartHeader == null || getContext() == null || chartHeader.getWidth() == 0) return;
        boolean low = chartContainer != null && chartContainer.getHeight() > 0
                && chartContainer.getHeight() < dpToPx(260);
        chartHeader.setOrientation(low ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        int between = low ? dpToPx(10) : 0;
        for (TextView v : new TextView[]{chartTickerTitle, priceText, changeText, marketStatus}) {
            if (v == null) return;
            // The ticker and its dot share a row; the row is what stands next to the price.
            View spaced = v == chartTickerTitle || v == marketStatus ? (View) v.getParent() : v;
            ((LinearLayout.LayoutParams) spaced.getLayoutParams()).rightMargin = between;
            // A halo in the color of the card keeps the text readable over candles and lines.
            v.setShadowLayer(dpToPx(4), 0, 0, isChartDark ? DARK_CARD : LIGHT_CARD);
        }
        priceText.setTextSize(low ? 18 : 30);
        // Room above the highest candle for as tall as the header is, so it is not drawn over.
        for (com.github.mikephil.charting.charts.BarLineChartBase<?> c :
                new com.github.mikephil.charting.charts.BarLineChartBase<?>[]{candleStickChart, lineChart}) {
            if (c == null) continue;
            float space = headerSpace(chartHeader.getHeight(), c.getHeight());
            if (Math.abs(c.getAxisLeft().getSpaceTop() - space) < 1f) continue;
            c.getAxisLeft().setSpaceTop(space);
            if (c.getData() != null) {
                c.notifyDataSetChanged();
                c.invalidate();
            }
        }
        // Standing in three lines, only the ticker row is level with the corner, and its measured
        // width already holds the "i" and the status dot.
        float widest = ((View) chartTickerTitle.getParent()).getWidth();
        if (low) {
            widest = chartTickerTitle.getPaint().measureText(chartTickerTitle.getText().toString())
                    + dpToPx(24 * 2) // the "i", and the same on the other side of the centered row
                    + priceText.getWidth() + changeText.getWidth() + 2 * between;
            if (marketStatus.getVisibility() == View.VISIBLE) {
                widest += marketStatus.getWidth() + between;
            }
        }
        int corner = chartCardInfo != null && chartCardInfo.getVisibility() == View.VISIBLE
                ? chartCardInfo.getWidth() : 0;
        boolean room = chartHeader.getWidth() / 2f - widest / 2f > corner + dpToPx(6);
        chartHeader.setGravity((room ? android.view.Gravity.CENTER_HORIZONTAL
                : android.view.Gravity.LEFT) | android.view.Gravity.CENTER_VERTICAL);
        chartHeader.setPadding(room ? 0 : Math.max(dpToPx(18), Math.round(priceAxisWidth())),
                chartHeader.getPaddingTop(), 0, 0);
    }

    /** The share of the price range to leave empty on top, in percent, for a header this tall. */
    static float headerSpace(int headerHeight, int chartHeight) {
        if (chartHeight <= 0 || headerHeight <= 0) return 28f;
        float covered = Math.min(0.5f, headerHeight / (float) chartHeight);
        return Math.max(28f, Math.min(90f, 110f * covered / (1f - covered)));
    }

    /** What the ATR and the market cap look like at the top right of the chart. */
    private void showCardInfoSheet() {
        Context context = requireContext();
        android.content.SharedPreferences prefs = context.getSharedPreferences(
                StockMetrics.PREFS_NAME, Context.MODE_PRIVATE);
        ChoiceSheet.create(context, isChartDark, "Card info",
                "Extra numbers at the top right of the chart")
                .options("ATR (14 DAYS)",
                        new String[]{"Hidden", "Dollars", "Percent", "Both"},
                        new String[]{"No ATR on the chart", "How many dollars the price travels a day",
                                "The same, as a percent of the price", "Dollars and percent"},
                        new String[]{"\u2715", "$", "%", "$ %"},
                        StockMetrics.atrMode(context), false, which -> {
                            prefs.edit().putInt(StockMetrics.KEY_ATR, which).apply();
                            updateChartCardInfo();
                        })
                .chips("ATR COLORS", new String[]{"By size", "Plain"},
                        StockMetrics.atrColored(context) ? 0 : 1, which -> {
                            prefs.edit().putBoolean(StockMetrics.KEY_ATR_COLORS, which == 0).apply();
                            updateChartCardInfo();
                        })
                .chips("TEXT SIZE", new String[]{"Small", "Normal", "Large", "Huge"},
                        StockMetrics.sizeIndex(context), which -> {
                            prefs.edit().putInt(StockMetrics.KEY_SIZE, which).apply();
                            updateChartCardInfo();
                        })
                .chips("MARKET CAP", new String[]{"Hidden", "Show"},
                        StockMetrics.capMode(context), which -> {
                            prefs.edit().putInt(StockMetrics.KEY_CAP, which).apply();
                            updateChartCardInfo();
                        })
                .show("Close", null);
    }

    private String magnetSummary() {
        return magnetLevel == 2 ? "Strong" : magnetLevel == 1 ? "Weak" : "Off";
    }

    /** The magnet: how strongly the + snaps to a candle's open, high, low and close. */
    private void showMagnetSheet() {
        if (getContext() == null) return;
        int picked = magnetLevel == 2 ? 0 : magnetLevel == 1 ? 1 : 2;
        ChoiceSheet.create(requireContext(), isChartDark, "Crosshair magnet",
                "For lines and the measure arrow: how strongly the + snaps to a candle's open, high, low and close")
                .options(null,
                        new String[]{"Strong magnet", "Weak magnet", "No magnet"},
                        new String[]{"Always jumps to the nearest candle level",
                                "Snaps only when the + is already close to a level",
                                "The + moves freely"},
                        new String[]{"\u25C9", "\u25CE", "\u25CB"},
                        picked, true,
                        which -> setMagnetLevel(which == 0 ? 2 : which == 1 ? 1 : 0))
                .show("Close", null);
    }

    private void setMagnetLevel(int level) {
        magnetLevel = level;
        requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putInt("chart_magnet_level", level)
                .putBoolean("chart_magnet", level > 0).apply();
        updateMagnetModeLabel();
        if (isCrosshairActive) {
            com.github.mikephil.charting.charts.BarLineChartBase<?> chart = visiblePriceChart();
            if (chart != null) updateFreeCrosshair(chart, freeCrosshairX, freeCrosshairY);
        }
    }

    private com.github.mikephil.charting.charts.BarLineChartBase<?> visiblePriceChart() {
        return lineChart != null && lineChart.getVisibility() == View.VISIBLE
                ? lineChart : candleStickChart;
    }

    private void refreshCandlesSafely() {
        if (currentEntries.isEmpty()) return;
        try {
            if (isCandleStick) updateCandleChart(currentEntries);
            else updateLineChart(currentEntries);
        } catch (Exception e) {
            Log.e("ChartFragment", "Volume refresh failed", e);
            if (getContext() != null) {
                AppLanguage.toast(getContext(), "Volume error: " + e, Toast.LENGTH_LONG).show();
            }
        }
    }

    private void toggleMa150() {
        showMa150 = !showMa150;
        requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean("chart_show_ma150", showMa150).apply();
        movingAverageEntries.clear();
        if (!currentEntries.isEmpty()) {
            if (showMa150) {
                fetchMovingAverage(symbol, currentEntries, currentTimestamps,
                        chartRequestGeneration);
            } else if (isCandleStick) {
                updateCandleChart(currentEntries);
            } else {
                updateLineChart(currentEntries);
            }
        }
    }

    private String buildChartAiContext() {
        StringBuilder context = new StringBuilder()
                .append("Symbol: ").append(symbol)
                .append("\nChart range: ").append(visibleChartRange)
                .append("\nLast price: ").append(lastPrice);
        if (fullCloses.size() >= 2) {
            List<Float> inRange = fullCloses.subList(
                    Math.min(rangeStartIndex, fullCloses.size() - 1), fullCloses.size());
            float first = inRange.get(0);
            float high = first;
            float low = first;
            for (float c : inRange) {
                if (c > high) high = c;
                if (c < low) low = c;
            }
            float last = fullCloses.get(fullCloses.size() - 1);
            context.append("\nChange over the whole range: ")
                    .append(String.format(java.util.Locale.US, "%.2f%%",
                            first != 0f ? (last - first) / first * 100f : 0f))
                    .append("\nHigh in range: ").append(high)
                    .append("\nLow in range: ").append(low);
        }
        context.append("\nRecent closing prices (oldest to newest): ");
        int start = Math.max(0, fullCloses.size() - 10);
        for (int i = start; i < fullCloses.size(); i++) {
            if (i > start) context.append(", ");
            context.append(fullCloses.get(i));
        }
        return context.toString();
    }

    // ---------------------------------------------------------------------------------
    // Indicators, drawing tools and chart price alerts
    // ---------------------------------------------------------------------------------

    private static final class Drawing {
        int type;           // 1 = horizontal line, 2 = trend line, 3 = Fibonacci, 4 = rectangle
        long t1, t2;
        float p1, p2;
        int color;          // ARGB
        float width;        // dp-ish line width as MPAndroidChart takes it
        int style;          // 0 solid, 1 dashed, 2 dotted
    }

    private static int defaultDrawingColor(int type) {
        return type == 3 ? 0xFFFFA726 : 0xFFFFD54F;
    }

    private static float defaultDrawingWidth(int type) {
        return type == 1 || type == 4 ? 1.2f : type == 2 ? 1.8f : 0.9f;
    }

    private static final int[] DRAWING_COLORS = {0xFFFFD54F, 0xFFFFA726, 0xFFEF5350, 0xFF66BB6A,
            0xFF42A5F5, 0xFFAB47BC, 0xFFFFFFFF, 0xFF90A4AE};
    private static final String[] DRAWING_COLOR_NAMES = {"Yellow", "Orange", "Red", "Green",
            "Blue", "Purple", "White", "Grey"};
    private static final float[] DRAWING_WIDTHS = {0.8f, 1.5f, 2.5f, 4f};
    private static final String[] DRAWING_WIDTH_NAMES = {"Thin", "Normal", "Thick", "Extra thick"};
    private static final String[] DRAWING_STYLE_NAMES = {"Solid", "Dashed", "Dotted"};

    private static final String DRAWINGS_PREFS = "chart_drawings";

    private List<Drawing> loadDrawings() {
        List<Drawing> out = new ArrayList<>();
        if (getContext() == null) return out;
        String raw = requireContext().getSharedPreferences(DRAWINGS_PREFS, Context.MODE_PRIVATE)
                .getString(symbol, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Drawing d = new Drawing();
                d.type = o.getInt("type");
                d.t1 = o.getLong("t1");
                d.t2 = o.getLong("t2");
                d.p1 = (float) o.getDouble("p1");
                d.p2 = (float) o.getDouble("p2");
                d.color = o.optInt("color", defaultDrawingColor(d.type));
                d.width = (float) o.optDouble("width", defaultDrawingWidth(d.type));
                d.style = o.optInt("style", 0);
                out.add(d);
            }
        } catch (Exception e) {
            Log.w("ChartFragment", "Bad drawings data", e);
        }
        return out;
    }

    private void saveDrawings(List<Drawing> list) {
        if (getContext() == null) return;
        JSONArray arr = new JSONArray();
        try {
            for (Drawing d : list) {
                JSONObject o = new JSONObject();
                o.put("type", d.type);
                o.put("t1", d.t1);
                o.put("t2", d.t2);
                o.put("p1", d.p1);
                o.put("p2", d.p2);
                o.put("color", d.color);
                o.put("width", (double) d.width);
                o.put("style", d.style);
                arr.put(o);
            }
        } catch (Exception e) {
            return;
        }
        requireContext().getSharedPreferences(DRAWINGS_PREFS, Context.MODE_PRIVATE)
                .edit().putString(symbol, arr.toString()).apply();
    }

    private int timeToIndex(long t) {
        int n = currentTimestamps.size();
        if (n == 0) return -1;
        long first = currentTimestamps.get(0);
        long last = currentTimestamps.get(n - 1);
        long span = n > 1 ? Math.max(1, (last - first) / (n - 1)) : 86_400_000L;
        if (t < first - span || t > last + span) return -1;
        int lo = 0, hi = n - 1;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (currentTimestamps.get(mid) < t) lo = mid + 1; else hi = mid;
        }
        if (lo > 0 && Math.abs(currentTimestamps.get(lo - 1) - t) < Math.abs(currentTimestamps.get(lo) - t)) {
            lo--;
        }
        return lo;
    }

    private float[] closesOf(List<CandleEntry> entries) {
        float[] c = new float[entries.size()];
        for (int i = 0; i < c.length; i++) c[i] = entries.get(i).getClose();
        return c;
    }

    private LineDataSet lineSet(float[] v, String label, int color) {
        List<Entry> pts = new ArrayList<>();
        for (int i = 0; i < v.length; i++) {
            if (!Float.isNaN(v[i])) pts.add(new Entry(i, v[i]));
        }
        if (pts.isEmpty()) return null;
        LineDataSet ds = new LineDataSet(pts, label);
        ds.setColor(color);
        ds.setLineWidth(1.4f);
        ds.setDrawCircles(false);
        ds.setDrawValues(false);
        ds.setHighlightEnabled(false);
        return ds;
    }

    /** Indicator overlays (moving averages, Bollinger) and trend lines as extra line series. */
    private List<LineDataSet> buildOverlaySets(List<CandleEntry> entries) {
        List<LineDataSet> out = new ArrayList<>();
        if (entries == null || entries.isEmpty()) return out;
        float[] c = closesOf(entries);
        LineDataSet ds;
        if (indMa20 && (ds = lineSet(Indicators.sma(c, 20), "MA 20", 0xFF4FC3F7)) != null) out.add(ds);
        if (indMa50 && (ds = lineSet(Indicators.sma(c, 50), "MA 50", 0xFFBA68C8)) != null) out.add(ds);
        if (indMa200 && (ds = lineSet(Indicators.sma(c, 200), "MA 200", 0xFFF06292)) != null) out.add(ds);
        if (indBoll) {
            float[][] b = Indicators.bollinger(c, 20, 2.0);
            if ((ds = lineSet(b[1], "Bollinger 20,2", 0xFF90A4AE)) != null) out.add(ds);
            if ((ds = lineSet(b[2], "", 0xFF90A4AE)) != null) out.add(ds);
            if ((ds = lineSet(b[0], "", 0x9990A4AE)) != null) {
                ds.enableDashedLine(8f, 6f, 0f);
                out.add(ds);
            }
        }
        int n = entries.size();
        for (Drawing d : loadDrawings()) {
            if (d.type != 2) continue;
            int i1 = timeToIndex(d.t1), i2 = timeToIndex(d.t2);
            if (i1 < 0 || i2 < 0 || i1 == i2) continue;
            // To both edges of the chart; only the part between the two points moves the prices.
            LineDataSet t = new RayLineSet(RayLineSet.through(i1, d.p1, i2, d.p2, n, rightPadBars + 1),
                    "", Math.min(i1, i2), Math.max(i1, i2), n - 1);
            t.setColor(d.color);
            t.setLineWidth(d.width);
            if (d.style == 1) t.enableDashedLine(14f, 8f, 0f);
            else if (d.style == 2) t.enableDashedLine(3f, 6f, 0f);
            t.setDrawCircles(false);
            t.setDrawValues(false);
            t.setHighlightEnabled(false);
            out.add(t);
        }
        if (extendedHours != null && symbol.equals(extendedSymbol)) {
            List<Entry> pts = new ArrayList<>();
            if (extendedPriceOnly()) {
                // Only where the price is now: a level line across the chart.
                pts.add(new Entry(0, extendedHours.last()));
                pts.add(new Entry(n - 1 + rightPadBars - 0.5f, extendedHours.last()));
            } else {
                List<Float> prices = ChartFeed.thin(extendedHours.prices, 80);
                pts.add(new Entry(n - 1, c[n - 1]));
                for (int i = 0; i < prices.size(); i++) {
                    pts.add(new Entry(n - 1 + (rightPadBars - 0.5f) * (i + 1) / prices.size(),
                            prices.get(i)));
                }
            }
            LineDataSet t = new RayLineSet(pts, AppLanguage.tr(extendedHours.pre ? "Pre-market"
                    : "After-hours") + " \u200E" + formatPrice(extendedHours.last(), symbol),
                    n - 1, Float.MAX_VALUE, n - 1);
            t.setColor(extendedHours.pre ? 0xFF26C6DA : 0xFFCE93D8);
            t.setLineWidth(1.8f);
            t.enableDashedLine(7f, 5f, 0f);
            t.setDrawCircles(false);
            t.setDrawValues(false);
            t.setHighlightEnabled(false);
            out.add(t);
        }
        return out;
    }

    // ---- trading outside market hours, alert lines and how fresh the prices are ----

    /** Settings keys: false hides the line. */
    static final String KEY_EXTENDED_LINE = "chart_extended_line";
    static final String KEY_ALERT_LINES = "chart_alert_lines";
    private static final long REFRESH_AFTER_MS = 60_000;

    private ChartFeed.Extended extendedHours;
    private String extendedSymbol;
    private List<StockWatchData> priceAlerts = new ArrayList<>();
    private PriceAlerts.Watcher alertWatcher;
    /** Time of the newest price, as the source reports it. */
    private volatile long pendingPriceTime;
    private long chartLoadedAt;
    /** Why there is no 150-day average, or null. */
    private String averageNote;

    /** The ticker with a small "i" opens what the company does; the touch area is 48dp high. */
    private void setupCompanyInfo() {
        android.graphics.drawable.Drawable icon = requireContext()
                .getDrawable(R.drawable.ic_info_24).mutate();
        icon.setTint(requireContext().getColor(R.color.pf_22d3ee));
        icon.setBounds(0, 0, dpToPx(18), dpToPx(18));
        chartTickerTitle.setCompoundDrawables(null, null, icon, null);
        chartTickerTitle.setCompoundDrawablePadding(dpToPx(6));
        chartTickerTitle.setContentDescription(AppLanguage.tr("About the company"));
        chartTickerTitle.setOnClickListener(x -> CompanyInfo.show(getActivity(), symbol));
        chartTickerTitle.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> {
            android.graphics.Rect area = new android.graphics.Rect(l - dpToPx(16), t - dpToPx(14),
                    r + dpToPx(16), Math.max(b, t - dpToPx(14) + dpToPx(48)));
            ((View) view.getParent()).setTouchDelegate(new android.view.TouchDelegate(area, view));
        });
    }

    /** Settings key: 1 draws the price outside market hours as a level line, 0 as its path. */
    static final String KEY_EXTENDED_STYLE = "chart_extended_style";
    static final String KEY_MARKET_STATUS = "chart_market_status";
    static final String KEY_AXIS_LABELS = "chart_axis_labels";
    static final String KEY_VOLUME_AVERAGE = "chart_volume_average";
    private static final int AVERAGE_COLOR = 0xFFFFCA28;
    private static final int VOLUME_AVERAGE_BARS = 30;

    static final String[] EXTENDED_LABELS = {"Price history", "Price line only", "Hidden"};

    static int extendedChoice(SharedPreferences prefs) {
        if (!prefs.getBoolean(KEY_EXTENDED_LINE, true)) return 2;
        return prefs.getInt(KEY_EXTENDED_STYLE, 0) == 1 ? 1 : 0;
    }

    static void saveExtendedChoice(SharedPreferences prefs, int choice) {
        SharedPreferences.Editor editor = prefs.edit().putBoolean(KEY_EXTENDED_LINE, choice != 2);
        if (choice != 2) editor.putInt(KEY_EXTENDED_STYLE, choice);
        editor.apply();
    }

    private boolean extendedPriceOnly() {
        return getContext() != null && extendedChoice(getContext()
                .getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)) == 1;
    }

    // ---- is the market trading now ----

    private static final int TRADING_DOT = 0xFF42A5F5, CLOSED_DOT = 0xFFAB47BC;

    private void showStatus(boolean trading, String text) {
        statusMeaning = text;
        android.text.SpannableString s = new android.text.SpannableString("\u25CF");
        s.setSpan(new android.text.style.ForegroundColorSpan(trading ? TRADING_DOT : CLOSED_DOT),
                0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        boolean changed = marketStatus.getVisibility() != View.VISIBLE;
        marketStatus.setText(s);
        marketStatus.setContentDescription(text);
        marketStatus.setVisibility(View.VISIBLE);
        marketStatus.setOnClickListener(x -> AppLanguage.toast(x.getContext(), statusMeaning,
                Toast.LENGTH_SHORT).show());
        if (changed && chartHeader != null) chartHeader.post(this::arrangeHeader);
    }

    private static String clock(long time) {
        return "\u200E" + new SimpleDateFormat("HH:mm", Locale.US).format(new Date(time))
                + "\u200E";
    }

    /** True for a US symbol at a time with no pre-market and no after-hours (holidays too). */
    private boolean extendedSessionClosed() {
        if (!MarketCalendar.NEW_YORK.getID().equals(exchangeZone)) return false;
        MarketCalendar.Phase phase = MarketCalendar.at(System.currentTimeMillis()).phase;
        return phase != MarketCalendar.Phase.PRE && phase != MarketCalendar.Phase.AFTER;
    }

    /** Settings key: false turns off the message on a day without trading. */
    static final String KEY_NO_TRADING_MESSAGE = "chart_no_trading_message";
    private static final String KEY_NO_TRADING_SHOWN = "chart_no_trading_shown_day";

    /** Once a day, on a date the US market does not trade at all: says so and when it does. */
    private void announceNoTradingDay() {
        if (!isResumed() || !symbol.equals(exchangeSymbol) || isCryptoSymbol(symbol)
                || !MarketCalendar.NEW_YORK.getID().equals(exchangeZone)
                || !chartOption(KEY_NO_TRADING_MESSAGE)) return;
        java.util.Calendar today = java.util.Calendar.getInstance();
        if (MarketCalendar.isSessionDate(today)) return;
        SharedPreferences prefs = requireContext()
                .getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE);
        String day = DailySummaryEmailService.dayKey(today);
        if (day.equals(prefs.getString(KEY_NO_TRADING_SHOWN, ""))) return;
        prefs.edit().putString(KEY_NO_TRADING_SHOWN, day).apply();
        long next = MarketCalendar.nextOpen(System.currentTimeMillis());
        Locale language = AppLanguage.isHebrew() ? new Locale("he") : Locale.US;
        new LAlertDialogBuilder(requireContext())
                .setTitle("No trading today")
                .setMessage(AppLanguage.tr("Trading resumes") + " "
                        + new SimpleDateFormat("EEEE d.M", language).format(new Date(next))
                        + " " + clock(next))
                .setPositiveButton("OK", null)
                .show();
    }

    /** What the dot means, said when it is tapped. */
    private String statusMeaning = "";

    /** A blue dot while the symbol trades, a purple one while it does not. */
    private void updateMarketStatus() {
        if (marketStatus == null || getContext() == null) return;
        announceNoTradingDay();
        if (extendedHours != null && symbol.equals(extendedSymbol) && symbol.equals(exchangeSymbol)
                && extendedSessionClosed()) {
            extendedHours = null;
            refreshCurrentChart();
        }
        if (!chartOption(KEY_MARKET_STATUS) || !symbol.equals(exchangeSymbol)) {
            marketStatus.setVisibility(View.GONE);
            return;
        }
        long now = System.currentTimeMillis();
        if (isCryptoSymbol(symbol)) {
            showStatus(true, AppLanguage.tr("Trading now"));
            return;
        }
        if (symbol.endsWith("=X") || symbol.endsWith("=F")) {
            // Currencies and futures trade from Sunday evening to Friday evening, New York time.
            java.util.Calendar ny = new java.util.GregorianCalendar(MarketCalendar.NEW_YORK);
            ny.setTimeInMillis(now);
            int day = ny.get(java.util.Calendar.DAY_OF_WEEK);
            int hour = ny.get(java.util.Calendar.HOUR_OF_DAY);
            boolean closed = day == java.util.Calendar.SATURDAY
                    || day == java.util.Calendar.FRIDAY && hour >= 17
                    || day == java.util.Calendar.SUNDAY && hour < 18;
            showStatus(!closed, AppLanguage.tr(closed ? "Market closed" : "Trading now"));
            return;
        }
        if (!MarketCalendar.NEW_YORK.getID().equals(exchangeZone)) {
            // Other exchanges: only today's session is known, from the source.
            if (sessionStart <= 0) {
                marketStatus.setVisibility(View.GONE);
            } else if (now >= sessionStart && now < sessionEnd) {
                showStatus(true, AppLanguage.tr("Trading now"));
            } else {
                showStatus(false, AppLanguage.tr("Market closed"));
            }
            return;
        }
        MarketCalendar.State state = MarketCalendar.at(now);
        boolean index = symbol.startsWith("^");
        if (state.phase == MarketCalendar.Phase.OPEN) {
            // No price for half an hour of the session: a halt or a closure nobody scheduled.
            long quiet = 30 * 60_000L;
            java.util.Calendar ny = new java.util.GregorianCalendar(MarketCalendar.NEW_YORK);
            ny.setTimeInMillis(now);
            ny.set(java.util.Calendar.HOUR_OF_DAY, 9);
            ny.set(java.util.Calendar.MINUTE, 30);
            if (chartPriceTime > 0 && chartLoadedAt - ny.getTimeInMillis() > quiet
                    && chartLoadedAt - chartPriceTime > quiet) {
                showStatus(false, AppLanguage.tr("No trades right now"));
            } else {
                showStatus(true, AppLanguage.tr("Trading now"));
            }
        } else if (state.phase == MarketCalendar.Phase.PRE && !index) {
            showStatus(true, AppLanguage.tr("Pre-market trading"));
        } else if (state.phase == MarketCalendar.Phase.AFTER && !index) {
            showStatus(true, AppLanguage.tr("After-hours trading"));
        } else {
            String why = state.holiday == null ? AppLanguage.tr("Market closed")
                    : AppLanguage.tr("Closed for") + " " + AppLanguage.tr(state.holiday);
            showStatus(false, why);
        }
    }

    // ---- the price and the volume on the axes ----

    /** The average volume of the last 30 candles at each candle; NaN until there are 30. */
    private float[] volumeAverage() {
        if (averageOfVolumes == null || averageOfVolumes.length != currentVolumes.size()) {
            float[] v = new float[currentVolumes.size()];
            for (int i = 0; i < v.length; i++) v[i] = currentVolumes.get(i);
            averageOfVolumes = Indicators.sma(v, VOLUME_AVERAGE_BARS);
        }
        return averageOfVolumes;
    }

    private float[] averageOfVolumes;

    private LineDataSet volumeAverageSet() {
        if (!chartOption(KEY_VOLUME_AVERAGE)) return null;
        LineDataSet set = lineSet(volumeAverage(), "", AVERAGE_COLOR);
        if (set != null) set.setLineWidth(1.3f);
        return set;
    }

    private void addTag(List<AxisTagsView.Tag> tags,
                        com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
                        YAxis.AxisDependency axis, float value, String text, int color) {
        android.graphics.RectF content = chart.getViewPortHandler().getContentRect();
        com.github.mikephil.charting.utils.MPPointD p =
                chart.getTransformer(axis).getPixelForValues(0f, value);
        float y = (float) p.y;
        com.github.mikephil.charting.utils.MPPointD.recycleInstance(p);
        if (!(y >= content.top - 1 && y <= content.bottom + 1)) return;
        float x = axis == YAxis.AxisDependency.LEFT ? content.left : content.right;
        tags.add(new AxisTagsView.Tag(text, color, chart.getLeft() + x, chart.getTop() + y));
    }

    /** The two labels added from {@code from} on never cover each other. */
    private void keepApart(List<AxisTagsView.Tag> tags, int from) {
        if (tags.size() != from + 2) return;
        AxisTagsView.Tag first = tags.get(from), second = tags.get(from + 1);
        second.y = AxisTagsView.apart(first.y, second.y, dpToPx(16));
    }

    private void updateAxisTags() {
        if (axisTags == null || getContext() == null) return;
        List<AxisTagsView.Tag> tags = new ArrayList<>();
        com.github.mikephil.charting.charts.BarLineChartBase<?> chart = visiblePriceChart();
        int n = currentEntries.size();
        if (chart == null || chart.getData() == null || n == 0 || !chartOption(KEY_AXIS_LABELS)) {
            axisTags.show(tags);
            return;
        }
        CandleEntry last = currentEntries.get(n - 1);
        addTag(tags, chart, YAxis.AxisDependency.LEFT, last.getClose(),
                formatPrice(last.getClose(), symbol),
                last.getClose() >= last.getOpen() ? COLOR_GAIN : COLOR_LOSS);
        if (extendedHours != null && symbol.equals(extendedSymbol)) {
            addTag(tags, chart, YAxis.AxisDependency.LEFT, extendedHours.last(),
                    formatPrice(extendedHours.last(), symbol),
                    extendedHours.pre ? 0xFF26C6DA : 0xFFCE93D8);
            keepApart(tags, 0);
        }
        if (showVolume && currentVolumes.size() == n) {
            com.github.mikephil.charting.charts.BarLineChartBase<?> bars = null;
            YAxis.AxisDependency side = YAxis.AxisDependency.LEFT;
            if (volumeChart != null && volumeChart.getVisibility() == View.VISIBLE
                    && volumeChart.getData() != null) {
                bars = volumeChart;
            } else if (chart == candleStickChart && !volumeSeparate && volumeAxisTop > 0f) {
                bars = chart;
                side = YAxis.AxisDependency.RIGHT;
            }
            if (bars != null) {
                int before = tags.size();
                float volume = currentVolumes.get(n - 1);
                if (volume > 0f) {
                    addTag(tags, bars, side, volume, formatVolume(volume),
                            volumeBarColor(currentEntries, n - 1, 0xFF000000));
                }
                float[] average = volumeAverage();
                if (chartOption(KEY_VOLUME_AVERAGE) && !Float.isNaN(average[n - 1])) {
                    addTag(tags, bars, side, average[n - 1], formatVolume(average[n - 1]),
                            AVERAGE_COLOR);
                }
                keepApart(tags, before);
            }
        }
        axisTags.show(tags);
    }

    /** Settings key: false hides the rectangle from the drawing tools. Saved ones stay shown. */
    static final String KEY_RECTANGLE_TOOL = "chart_rectangle_tool";

    private void updateRectangles() {
        if (rectangles == null || getContext() == null) return;
        List<RectanglesView.Box> boxes = new ArrayList<>();
        android.graphics.RectF area = new android.graphics.RectF();
        com.github.mikephil.charting.charts.BarLineChartBase<?> chart = visiblePriceChart();
        if (chart != null && chart.getData() != null && !currentTimestamps.isEmpty()) {
            area.set(chart.getViewPortHandler().getContentRect());
            area.offset(chart.getLeft(), chart.getTop());
            com.github.mikephil.charting.utils.Transformer tr =
                    chart.getTransformer(YAxis.AxisDependency.LEFT);
            long first = currentTimestamps.get(0);
            long last = currentTimestamps.get(currentTimestamps.size() - 1);
            for (Drawing d : loadDrawings()) {
                if (d.type != 4) continue;
                long from = Math.max(first, Math.min(d.t1, d.t2));
                long to = Math.min(last, Math.max(d.t1, d.t2));
                // Entirely before or after the loaded candles.
                if (from > to) continue;
                com.github.mikephil.charting.utils.MPPointD a =
                        tr.getPixelForValues(timeToIndex(from), Math.max(d.p1, d.p2));
                com.github.mikephil.charting.utils.MPPointD b =
                        tr.getPixelForValues(timeToIndex(to), Math.min(d.p1, d.p2));
                android.graphics.RectF box = new android.graphics.RectF((float) a.x, (float) a.y,
                        (float) b.x, (float) b.y);
                com.github.mikephil.charting.utils.MPPointD.recycleInstance(a);
                com.github.mikephil.charting.utils.MPPointD.recycleInstance(b);
                box.offset(chart.getLeft(), chart.getTop());
                boxes.add(new RectanglesView.Box(box, d.color, d.width, d.style));
            }
        }
        rectangles.show(boxes, area);
    }

    private boolean chartOption(String key) {
        return getContext() != null && getContext()
                .getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(key, true);
    }

    private void fetchExtendedHours(String sym, int requestGeneration) {
        if (!chartOption(KEY_EXTENDED_LINE)) extendedHours = null;
        if (!chartOption(KEY_EXTENDED_LINE) || sym.contains(":") || sym.startsWith("^")
                || sym.contains("=")) return;
        client.newCall(new Request.Builder().url(ApiConfig.YAHOO_CHART
                + ApiConfig.encode(sym).replace("+", "%20")
                + "?interval=2m&range=1d&includePrePost=true")
                .header("User-Agent", "Mozilla/5.0").build()).enqueue(new Callback() {
            @Override public void onFailure(@NonNull Call call, @NonNull IOException e) { }

            @Override public void onResponse(@NonNull Call call, @NonNull Response response)
                    throws IOException {
                try (Response r = response) {
                    if (!r.isSuccessful() || r.body() == null) return;
                    ChartFeed.Extended found = ChartFeed.extended(new JSONObject(r.body().string())
                            .getJSONObject("chart").getJSONArray("result").getJSONObject(0),
                            System.currentTimeMillis());
                    if (getActivity() == null) return;
                    getActivity().runOnUiThread(() -> {
                        if (requestGeneration != chartRequestGeneration || !isAdded()) return;
                        ChartFeed.Extended shown = extendedSessionClosed() ? null : found;
                        if (shown == null && extendedHours == null) return;
                        extendedHours = shown;
                        extendedSymbol = sym;
                        refreshCurrentChart();
                    });
                } catch (org.json.JSONException e) {
                    Log.w("ChartFragment", "No extended hours for " + sym, e);
                }
            }
        });
    }

    /** The day of the newest price, in the corner of the chart; says so when the source is late. */
    private void showFreshness(com.github.mikephil.charting.charts.BarLineChartBase<?> chart) {
        com.github.mikephil.charting.components.Description d = chart.getDescription();
        d.setEnabled(chartPriceTime > 0);
        if (chartPriceTime <= 0) return;
        String text = AppLanguage.tr("Updated") + " \u200E"
                + new SimpleDateFormat("MM/dd/yy HH:mm", Locale.US).format(new Date(chartPriceTime))
                + "\u200E";
        // Longer than any weekend with a holiday.
        if (System.currentTimeMillis() - chartPriceTime > 5 * 86_400_000L) {
            text += " · " + AppLanguage.tr("the source has nothing newer");
        }
        d.setText(text);
        d.setTextSize(9f);
        d.setTextColor(isChartDark ? DARK_TEXT_SEC : LIGHT_TEXT_SEC);
    }

    private long chartPriceTime;

    /** Settings key: false hides the dashed line at the latest price. */
    static final String KEY_PRICE_LINE = "chart_price_line";

    private boolean priceLineEnabled() {
        return getContext() == null || getContext()
                .getSharedPreferences(MainActivity.PREFS_NAME, android.content.Context.MODE_PRIVATE)
                .getBoolean(KEY_PRICE_LINE, true);
    }

    private void addLimit(YAxis axis, float price, String label, int color, float width) {
        addLimit(axis, price, label, color, width, 0);
    }

    private void addLimit(YAxis axis, float price, String label, int color, float width, int style) {
        com.github.mikephil.charting.components.LimitLine ll =
                new com.github.mikephil.charting.components.LimitLine(price, label);
        ll.setLineColor(color);
        ll.setLineWidth(width);
        if (style == 1) ll.enableDashedLine(14f, 8f, 0f);
        else if (style == 2) ll.enableDashedLine(3f, 6f, 0f);
        ll.setTextColor(color);
        ll.setTextSize(9f);
        ll.setLabelPosition(com.github.mikephil.charting.components.LimitLine.LimitLabelPosition.RIGHT_TOP);
        axis.addLimitLine(ll);
    }

    /** Horizontal lines and Fibonacci levels, legend and the lower indicator pane. */
    private void applyOverlayExtras(com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
                                    List<CandleEntry> entries) {
        YAxis left = chart.getAxisLeft();
        left.removeAllLimitLines();
        left.setDrawLimitLinesBehindData(true);
        float[] fibLevels = {0f, 0.236f, 0.382f, 0.5f, 0.618f, 0.786f, 1f};
        for (Drawing d : loadDrawings()) {
            if (d.type == 1) {
                addLimit(left, d.p1, formatPrice(d.p1, symbol), d.color, d.width, d.style);
            } else if (d.type == 3) {
                float hi = Math.max(d.p1, d.p2), lo = Math.min(d.p1, d.p2);
                for (float r : fibLevels) {
                    float price = hi - (hi - lo) * r;
                    addLimit(left, price, String.format(Locale.US, "%.1f%%  %s", r * 100f,
                            formatPrice(price, symbol)), d.color, d.width, d.style);
                }
            }
        }
        if (symbol != null && chartOption(KEY_ALERT_LINES)) {
            for (StockWatchData alert : priceAlerts) {
                if (!symbol.equals(alert.symbol)) continue;
                addLimit(left, alert.alertTargetPrice, AppLanguage.tr("Alert") + " \u200E"
                        + formatPrice(alert.alertTargetPrice, symbol), 0xFFFF8A65, 1.4f, 1);
            }
        }
        // A dashed line at the latest price, green when the last candle is up and red when down.
        if (!entries.isEmpty() && priceLineEnabled()) {
            CandleEntry last = entries.get(entries.size() - 1);
            float close = last.getClose();
            addLimit(left, close, chartOption(KEY_AXIS_LABELS) ? "" : formatPrice(close, symbol),
                    close >= last.getOpen() ? COLOR_GAIN : COLOR_LOSS, 1.3f, 1);
        }
        // legend: every named line series
        List<com.github.mikephil.charting.components.LegendEntry> items = new ArrayList<>();
        if (chart.getData() != null) {
            com.github.mikephil.charting.data.ChartData<?> cd = chart.getData();
            for (Object o : cd.getDataSets()) {
                if (!(o instanceof LineDataSet)) continue;
                LineDataSet s = (LineDataSet) o;
                if (s.getLabel() != null && !s.getLabel().isEmpty()
                        && !"Price".equals(s.getLabel())) {
                    items.add(new com.github.mikephil.charting.components.LegendEntry(s.getLabel(),
                            com.github.mikephil.charting.components.Legend.LegendForm.LINE,
                            10f, 2f, null, s.getColor()));
                }
            }
        }
        if (showMa150 && averageNote != null) {
            items.add(new com.github.mikephil.charting.components.LegendEntry(averageNote,
                    com.github.mikephil.charting.components.Legend.LegendForm.NONE,
                    0f, 0f, null, 0));
        }
        com.github.mikephil.charting.components.Legend legend = chart.getLegend();
        if (items.isEmpty()) {
            legend.setEnabled(false);
        } else {
            legend.setEnabled(true);
            // At the bottom: the symbol and the price are written over the top of the chart.
            legend.setVerticalAlignment(com.github.mikephil.charting.components.Legend.LegendVerticalAlignment.BOTTOM);
            legend.setYOffset(18f);
            legend.setHorizontalAlignment(com.github.mikephil.charting.components.Legend.LegendHorizontalAlignment.LEFT);
            legend.setOrientation(com.github.mikephil.charting.components.Legend.LegendOrientation.HORIZONTAL);
            legend.setDrawInside(true);
            legend.setCustom(items);
            legend.setTextColor(isChartDark ? DARK_TEXT_SEC : LIGHT_TEXT_SEC);
            legend.setTextSize(10f);
            legend.setWordWrapEnabled(true);
        }
        updateIndicatorPane(entries);
        updateVolumePane(entries);
    }

    private void setupIndicatorChartStyle() {
        if (indicatorChart == null) return;
        indicatorChart.setTouchEnabled(false);
        indicatorChart.getDescription().setEnabled(false);
        indicatorChart.setDrawGridBackground(false);
        indicatorChart.getAxisRight().setEnabled(false);
        XAxis x = indicatorChart.getXAxis();
        x.setDrawLabels(false);
        x.setDrawGridLines(false);
        x.setDrawAxisLine(false);
        YAxis l = indicatorChart.getAxisLeft();
        l.setDrawGridLines(false);
        l.setDrawAxisLine(false);
        l.setTextSize(9f);
        l.setDrawLimitLinesBehindData(true);
        com.github.mikephil.charting.components.Legend lg = indicatorChart.getLegend();
        lg.setVerticalAlignment(com.github.mikephil.charting.components.Legend.LegendVerticalAlignment.TOP);
        lg.setHorizontalAlignment(com.github.mikephil.charting.components.Legend.LegendHorizontalAlignment.LEFT);
        lg.setOrientation(com.github.mikephil.charting.components.Legend.LegendOrientation.HORIZONTAL);
        lg.setDrawInside(true);
        lg.setTextSize(10f);
    }

    private void setIndicatorPaneVisible(boolean on) {
        if (indicatorChart == null || on == paneShown) return;
        paneShown = on;
        layoutPanes();
    }

    private void setVolumePaneVisible(boolean on) {
        if (volumeChart == null || on == volumePaneShown) return;
        volumePaneShown = on;
        layoutPanes();
    }

    /**
     * Stacks the lower panes under the price chart: indicator pane at the very bottom,
     * the volume pane above it. All charts share the same left/right offsets so the
     * candles, volume bars and indicator values line up.
     */
    private void layoutPanes() {
        int gap = dpToPx(4);
        // On a low window (a phone on its side) the price chart always keeps at least half.
        int all = chartContainer == null ? 0 : chartContainer.getHeight();
        // On a phone on its side there is only room for the price; the panes return in portrait.
        boolean low = all > 0 && all < dpToPx(220);
        boolean indicator = paneShown && !low, volume = volumePaneShown && !low;
        int panes = (indicator ? 110 : 0) + (volume ? 80 : 0);
        float fit = all <= 0 || panes == 0 ? 1f
                : Math.min(1f, (all / 2f - 2 * gap) / dpToPx(panes));
        int indH = Math.round(dpToPx(110) * fit);
        int volH = Math.round(dpToPx(80) * fit);
        setHeight(indicatorChart, indH);
        setHeight(volumeChart, volH);
        int volumeBottom = gap + (indicator ? indH + gap : 0);
        int priceBottom = volumeBottom + (volume ? volH + gap : 0);
        setBottomMargin(candleStickChart, priceBottom);
        setBottomMargin(lineChart, priceBottom);
        setBottomMargin(volumeChart, volumeBottom);
        if (indicatorChart != null) indicatorChart.setVisibility(indicator ? View.VISIBLE : View.GONE);
        if (volumeChart != null) volumeChart.setVisibility(volume ? View.VISIBLE : View.GONE);
        placeCrosshairBox(Math.round(priceAxisWidth()));
        // Fixed offsets always: auto offsets are recomputed whenever the price labels change
        // width (every frame while panning with an auto-fitting axis), which shook the chart.
        float l = priceAxisWidth(), r = dpToPx(8);
        if (candleStickChart != null) candleStickChart.setViewPortOffsets(l, dpToPx(8), r, dpToPx(22));
        if (lineChart != null) lineChart.setViewPortOffsets(l, dpToPx(8), r, dpToPx(22));
        if (indicatorChart != null) indicatorChart.setViewPortOffsets(l, dpToPx(14), r, dpToPx(4));
        if (volumeChart != null) volumeChart.setViewPortOffsets(l, dpToPx(4), r, dpToPx(4));
        lastSyncScale = Float.NaN;
    }

    private void placeCrosshairBox(int start) {
        if (crosshairInfoBar == null) return;
        ViewGroup.MarginLayoutParams p =
                (ViewGroup.MarginLayoutParams) crosshairInfoBar.getLayoutParams();
        // Top left, with nothing behind it: the symbol and the price step aside meanwhile.
        int top = dpToPx(8);
        if (p.leftMargin != start || p.topMargin != top) {
            p.leftMargin = start;
            p.topMargin = top;
            crosshairInfoBar.setLayoutParams(p);
        }
        int halo = isChartDark ? DARK_CARD : LIGHT_CARD;
        for (TextView v : new TextView[]{crosshairPrice, crosshairDate, crosshairDetails}) {
            if (v != null) v.setShadowLayer(dpToPx(4), 0, 0, halo);
        }
    }

    /** Left offset wide enough for the longest price label of the loaded data. */
    private float priceAxisWidth() {
        float max = 0f;
        for (CandleEntry c : currentEntries) max = Math.max(max, Math.abs(c.getHigh()));
        String sample = currentEntries.isEmpty() ? "0000.00"
                : String.format(Locale.US, max >= 1000f ? "%.1f" : "%.2f", max * 1.1f);
        Paint p = new Paint();
        p.setTextSize(10f * getResources().getDisplayMetrics().density);
        return Math.max(dpToPx(36), p.measureText(sample) + dpToPx(12));
    }

    private void setHeight(View view, int height) {
        if (view == null || view.getLayoutParams().height == height) return;
        view.getLayoutParams().height = height;
        view.requestLayout();
    }

    private void setBottomMargin(View view, int bottom) {
        if (view == null) return;
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams
                && ((ViewGroup.MarginLayoutParams) lp).bottomMargin != bottom) {
            ((ViewGroup.MarginLayoutParams) lp).bottomMargin = bottom;
            view.setLayoutParams(lp);
        }
    }

    private void setupVolumeChartStyle() {
        if (volumeChart == null) return;
        volumeChart.setTouchEnabled(false);
        volumeChart.getDescription().setEnabled(false);
        volumeChart.setDrawGridBackground(false);
        volumeChart.getLegend().setEnabled(false);
        volumeChart.getAxisRight().setEnabled(false);
        XAxis x = volumeChart.getXAxis();
        x.setDrawLabels(false);
        x.setDrawGridLines(false);
        x.setDrawAxisLine(false);
        YAxis l = volumeChart.getAxisLeft();
        l.setDrawGridLines(false);
        l.setDrawAxisLine(false);
        l.setTextSize(9f);
        l.setAxisMinimum(0f);
        l.setLabelCount(3, true);
        l.setValueFormatter(new ValueFormatter() {
            @Override public String getFormattedValue(float value) {
                return value <= 0f ? "" : formatVolume(value);
            }
        });
    }

    /** Fills the separate volume pane, or hides it when volume is off or drawn on the price chart. */
    private void updateVolumePane(List<CandleEntry> entries) {
        if (volumeChart == null) return;
        boolean hasVolume = entries != null && !entries.isEmpty()
                && currentVolumes.size() == entries.size();
        float maxVolume = 0f;
        if (hasVolume) for (Float v : currentVolumes) maxVolume = Math.max(maxVolume, v);
        // A line chart can't hold bars, so its volume always goes in the pane.
        boolean usePane = volumeSeparate || !isCandleStick;
        if (!showVolume || !usePane || !hasVolume || maxVolume <= 0f) {
            setVolumePaneVisible(false);
            return;
        }
        List<BarEntry> bars = new ArrayList<>();
        int[] colors = new int[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            bars.add(new BarEntry(entries.get(i).getX(), Math.max(0f, currentVolumes.get(i))));
            colors[i] = volumeBarColor(entries, i, 0xB3000000);
        }
        BarDataSet set = new BarDataSet(bars, "Volume");
        set.setColors(colors);
        set.setDrawValues(false);
        set.setHighlightEnabled(false);
        BarData barData = new BarData(set);
        barData.setBarWidth(0.8f);
        CombinedData data = new CombinedData();
        data.setData(barData);
        LineDataSet average = volumeAverageSet();
        if (average != null) data.setData(new LineData(average));
        volumeChart.setDrawOrder(average == null
                ? new CombinedChart.DrawOrder[]{CombinedChart.DrawOrder.BAR}
                : new CombinedChart.DrawOrder[]{CombinedChart.DrawOrder.BAR, CombinedChart.DrawOrder.LINE});
        setVolumePaneVisible(true);
        volumeChart.getAxisLeft().setTextColor(isChartDark ? DARK_TEXT_SEC : LIGHT_TEXT_SEC);
        volumeChart.getAxisLeft().setAxisMaximum(maxVolume * 1.05f);
        volumeChart.getXAxis().setAxisMinimum(-0.5f);
        volumeChart.getXAxis().setAxisMaximum(entries.size() - 1 + rightPadBars);
        volumeChart.setData(data);
        lastSyncScale = Float.NaN;
        volumeChart.invalidate();
    }

    private int volumeBarColor(List<CandleEntry> entries, int i, int alpha) {
        float reference = volumeColorByOpen || i == 0
                ? entries.get(i).getOpen() : entries.get(i - 1).getClose();
        boolean up = entries.get(i).getClose() >= reference;
        return ((up ? COLOR_GAIN : COLOR_LOSS) & 0x00FFFFFF) | alpha;
    }

    private void updateIndicatorPane(List<CandleEntry> entries) {
        if (indicatorChart == null) return;
        boolean on = indPane != 0 && entries != null && entries.size() >= 5;
        if (!on) {
            setIndicatorPaneVisible(false);
            return;
        }
        int n = entries.size();
        float[] c = closesOf(entries);
        int textSec = isChartDark ? DARK_TEXT_SEC : LIGHT_TEXT_SEC;
        CombinedData data = new CombinedData();
        YAxis left = indicatorChart.getAxisLeft();
        left.removeAllLimitLines();
        left.setTextColor(textSec);
        List<com.github.mikephil.charting.components.LegendEntry> legend = new ArrayList<>();
        com.github.mikephil.charting.components.Legend.LegendForm line =
                com.github.mikephil.charting.components.Legend.LegendForm.LINE;
        if (indPane != 3) left.setValueFormatter(null);
        if (indPane == 3) {
            float[] high = new float[n];
            float[] low = new float[n];
            for (int i = 0; i < n; i++) {
                high[i] = entries.get(i).getHigh();
                low[i] = entries.get(i).getLow();
            }
            float[] atrValues = Indicators.atr(high, low, c, 14);
            float lastAtr = Float.NaN;
            for (int i = 0; i < atrValues.length; i++) {
                if (Float.isNaN(atrValues[i])) continue;
                if (atrUnit == 1 && c[i] > 0f) atrValues[i] = atrValues[i] / c[i] * 100f;
                lastAtr = atrValues[i];
            }
            LineDataSet ds = lineSet(atrValues, "ATR 14", 0xFF26A69A);
            if (ds == null) { setIndicatorPaneVisible(false); return; }
            ds.setLineWidth(1.6f);
            data.setData(new LineData(ds));
            left.resetAxisMinimum();
            left.resetAxisMaximum();
            left.setLabelCount(3, false);
            String atrText = "ATR 14";
            if (!Float.isNaN(lastAtr)) {
                atrText += atrUnit == 1
                        ? String.format(Locale.US, "  %.2f%%", lastAtr)
                        : "  $" + formatPrice(lastAtr, symbol);
            }
            legend.add(new com.github.mikephil.charting.components.LegendEntry(atrText, line,
                    10f, 2f, null, 0xFF26A69A));
            left.setValueFormatter(atrUnit == 1 ? new ValueFormatter() {
                @Override public String getFormattedValue(float value) {
                    return String.format(Locale.US, "%.1f%%", value);
                }
            } : null);
        } else if (indPane == 1) {
            LineDataSet ds = lineSet(Indicators.rsi(c, 14), "RSI 14", 0xFFAB47BC);
            if (ds == null) { setIndicatorPaneVisible(false); return; }
            ds.setLineWidth(1.6f);
            data.setData(new LineData(ds));
            left.setAxisMinimum(0f);
            left.setAxisMaximum(100f);
            left.setLabelCount(3, true);
            addLimit(left, 30f, "", 0x66FFFFFF, 0.8f);
            addLimit(left, 70f, "", 0x66FFFFFF, 0.8f);
            legend.add(new com.github.mikephil.charting.components.LegendEntry("RSI 14", line,
                    10f, 2f, null, 0xFFAB47BC));
        } else {
            float[][] m = Indicators.macd(c, 12, 26, 9);
            LineData ld = new LineData();
            LineDataSet macdSet = lineSet(m[0], "MACD", 0xFF29B6F6);
            LineDataSet sigSet = lineSet(m[1], "Signal", 0xFFFFA726);
            if (macdSet != null) ld.addDataSet(macdSet);
            if (sigSet != null) ld.addDataSet(sigSet);
            List<BarEntry> bars = new ArrayList<>();
            List<Integer> colors = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if (Float.isNaN(m[2][i])) continue;
                bars.add(new BarEntry(i, m[2][i]));
                colors.add(((m[2][i] >= 0 ? COLOR_GAIN : COLOR_LOSS) & 0x00FFFFFF) | 0x99000000);
            }
            if (ld.getDataSetCount() == 0 && bars.isEmpty()) {
                setIndicatorPaneVisible(false);
                return;
            }
            if (ld.getDataSetCount() > 0) data.setData(ld);
            if (!bars.isEmpty()) {
                BarDataSet bs = new BarDataSet(bars, "");
                bs.setColors(colors);
                bs.setDrawValues(false);
                bs.setHighlightEnabled(false);
                BarData bd = new BarData(bs);
                bd.setBarWidth(0.8f);
                data.setData(bd);
            }
            left.resetAxisMinimum();
            left.resetAxisMaximum();
            left.setLabelCount(3, false);
            addLimit(left, 0f, "", 0x66FFFFFF, 0.8f);
            legend.add(new com.github.mikephil.charting.components.LegendEntry("MACD 12,26,9", line,
                    10f, 2f, null, 0xFF29B6F6));
            legend.add(new com.github.mikephil.charting.components.LegendEntry("Signal", line,
                    10f, 2f, null, 0xFFFFA726));
        }
        setIndicatorPaneVisible(true);
        indicatorChart.getXAxis().setAxisMinimum(-0.5f);
        indicatorChart.getXAxis().setAxisMaximum(n - 1 + rightPadBars);
        indicatorChart.setData(data);
        com.github.mikephil.charting.components.Legend lg = indicatorChart.getLegend();
        lg.setEnabled(true);
        lg.setCustom(legend);
        lg.setTextColor(textSec);
        lastSyncScale = Float.NaN;
        indicatorChart.invalidate();
    }

    /**
     * Scales the volume bars to the candles on screen. With decades loaded, one old spike would
     * otherwise flatten every recent bar.
     */
    private void fitVolumeToVisible() {
        com.github.mikephil.charting.charts.BarLineChartBase<?> chart = visiblePriceChart();
        if (chart == null || currentVolumes.isEmpty()) return;
        int from = Math.max(0, (int) Math.floor(chart.getLowestVisibleX()));
        int to = Math.min(currentVolumes.size() - 1, (int) Math.ceil(chart.getHighestVisibleX()));
        float max = 0f;
        float[] average = chartOption(KEY_VOLUME_AVERAGE) ? volumeAverage() : null;
        for (int i = from; i <= to; i++) {
            max = Math.max(max, currentVolumes.get(i));
            if (average != null && !Float.isNaN(average[i])) max = Math.max(max, average[i]);
        }
        if (max <= 0f) return;
        if (chart == candleStickChart && volumeAxisTop > 0f && volumeAxisTop != max) {
            volumeAxisTop = max;
            candleStickChart.getAxisRight().setAxisMaximum(max * 4.5f);
            if (manualPriceScale) candleStickChart.notifyDataSetChanged();
            candleStickChart.invalidate();
        }
        if (volumeChart != null && volumePaneShown && volumeChart.getData() != null
                && volumeChart.getAxisLeft().getAxisMaximum() != max * 1.05f) {
            volumeChart.getAxisLeft().setAxisMaximum(max * 1.05f);
            volumeChart.notifyDataSetChanged();
            volumeChart.invalidate();
        }
    }

    /** Keeps the lower pane zoomed/scrolled exactly like the price chart above it. */
    private void syncIndicatorViewport() {
        fitVolumeToVisible();
        boolean ind = indicatorChart != null && paneShown && indicatorChart.getData() != null;
        boolean vol = volumeChart != null && volumePaneShown && volumeChart.getData() != null;
        if (!ind && !vol) return;
        com.github.mikephil.charting.charts.BarLineChartBase<?> src =
                lineChart != null && lineChart.getVisibility() == View.VISIBLE
                        ? lineChart : candleStickChart;
        if (src == null) return;
        android.graphics.Matrix touch = src.getViewPortHandler().getMatrixTouch();
        float[] v = new float[9];
        touch.getValues(v);
        float sx = v[android.graphics.Matrix.MSCALE_X];
        float tx = v[android.graphics.Matrix.MTRANS_X];
        if (sx == lastSyncScale && tx == lastSyncTrans) return;
        lastSyncScale = sx;
        lastSyncTrans = tx;
        v[android.graphics.Matrix.MSCALE_Y] = 1f;
        v[android.graphics.Matrix.MTRANS_Y] = 0f;
        if (ind) {
            android.graphics.Matrix copy = new android.graphics.Matrix();
            copy.setValues(v);
            indicatorChart.getViewPortHandler().refresh(copy, indicatorChart, true);
        }
        if (vol) {
            android.graphics.Matrix copy = new android.graphics.Matrix();
            copy.setValues(v);
            volumeChart.getViewPortHandler().refresh(copy, volumeChart, true);
        }
    }

    private void refreshCurrentChart() {
        if (currentEntries.isEmpty()) return;
        if (isCandleStick) updateCandleChart(currentEntries);
        else updateLineChart(currentEntries);
    }

    private String indicatorSummary() {
        int n = (indMa20 ? 1 : 0) + (indMa50 ? 1 : 0) + (indMa200 ? 1 : 0) + (indBoll ? 1 : 0)
                + (indPane != 0 ? 1 : 0) + (showMa150 ? 1 : 0);
        return n == 0 ? "None" : n + " on";
    }

    private void showIndicatorsDialog() {
        boolean[] onPrice = {indMa20, indMa50, indMa200, showMa150, indBoll};
        boolean[] pane = {indPane == 1, indPane == 2, indPane == 3};
        int[] unit = {atrUnit};
        ChoiceSheet.create(requireContext(), isChartDark, "Indicators",
                "Averages and bands on the price, and one extra pane below")
                .checks("ON THE PRICE",
                        new String[]{"MA 20", "MA 50", "MA 200", "MA 150 (daily)",
                                "Bollinger Bands (20, 2)"},
                        null, onPrice, Integer.MAX_VALUE, () -> {})
                .checks("LOWER PANE (ONE AT A TIME)",
                        new String[]{"RSI (14)", "MACD (12, 26, 9)", "ATR (14)"},
                        new String[]{"Strength of the move, 0 to 100",
                                "Momentum and its signal line",
                                "How far a candle usually travels"},
                        pane, 0, () -> {})
                .chips("ATR SHOWN IN", new String[]{"Dollars ($)", "Percent (%)"}, atrUnit,
                        which -> unit[0] = which)
                .show("Apply", () -> {
                    indMa20 = onPrice[0];
                    indMa50 = onPrice[1];
                    indMa200 = onPrice[2];
                    boolean wantMa150 = onPrice[3];
                    indBoll = onPrice[4];
                    indPane = pane[0] ? 1 : pane[1] ? 2 : pane[2] ? 3 : 0;
                    atrUnit = unit[0];
                    requireActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                            .putBoolean("chart_ind_ma20", indMa20)
                            .putBoolean("chart_ind_ma50", indMa50)
                            .putBoolean("chart_ind_ma200", indMa200)
                            .putBoolean("chart_ind_boll", indBoll)
                            .putInt("chart_ind_pane", indPane)
                            .putInt("chart_atr_unit", atrUnit).apply();
                    if (wantMa150 != showMa150) toggleMa150(); // also redraws the chart
                    else refreshCurrentChart();
                    if ((indMa50 || indMa200) && currentEntries.size() < 60) {
                        AppLanguage.toast(requireContext(), "Long averages need more candles - "
                                + "pick a longer visible range or smaller candles",
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    // ---- line look, ruler and saving the picture ----

    private int lineColorIndex() {
        int index = indexOfColor(lineChartColor);
        return index < 0 ? 0 : index + 1;
    }

    private void showLineStyleDialog() {
        CharSequence[] colors = new CharSequence[LINE_COLOR_NAMES.length];
        for (int i = 0; i < colors.length; i++) {
            android.text.SpannableString item = new android.text.SpannableString(
                    "\u25CF  " + AppLanguage.tr(LINE_COLOR_NAMES[i]));
            int color = i == 0 ? COLOR_PRIMARY : DRAWING_COLORS[i - 1];
            item.setSpan(new android.text.style.ForegroundColorSpan(color), 0, 1,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            colors[i] = item;
        }
        new LAlertDialogBuilder(requireContext())
                .setTitle("Line color")
                .setSingleChoiceItems(colors, lineColorIndex(), (dialog, which) -> {
                    lineChartColor = which == 0 ? 0 : DRAWING_COLORS[which - 1];
                    saveLineStyle();
                    dialog.dismiss();
                })
                .setNeutralButton("Thickness", (dialog, which) -> showLineWidthDialog())
                .setNegativeButton("Close", null)
                .show();
    }

    private void showLineWidthDialog() {
        int selected = 1;
        for (int i = 0; i < LINE_WIDTHS.length; i++) {
            if (LINE_WIDTHS[i] == lineChartWidth) selected = i;
        }
        new LAlertDialogBuilder(requireContext())
                .setTitle("Thickness")
                .setSingleChoiceItems(DRAWING_WIDTH_NAMES, selected, (dialog, which) -> {
                    lineChartWidth = LINE_WIDTHS[which];
                    saveLineStyle();
                    dialog.dismiss();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void saveLineStyle() {
        requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putInt("chart_line_color", lineChartColor)
                .putFloat("chart_line_width", lineChartWidth)
                .apply();
        refreshCurrentChart();
    }

    /** The measuring arrow: the + picks the start, then the end, and the arrow shows the change. */
    private void startMeasure() {
        if (measureOverlay == null || currentEntries.isEmpty()) return;
        hideCrosshairInfo();
        drawMode = 0;
        hasPendingPoint = false;
        measureOverlay.start(this::stopMeasure);
        measureStage = 1;
        updateDrawToolsButton();
        com.github.mikephil.charting.charts.BarLineChartBase<?> chart = visiblePriceChart();
        if (chart != null) {
            android.graphics.RectF c = chart.getViewPortHandler().getContentRect();
            updateFreeCrosshair(chart, c.centerX(), c.centerY());
        }
        AppLanguage.toast(requireContext(), "Drag the + to the start point, then tap",
                Toast.LENGTH_LONG).show();
    }

    private void stopMeasure() {
        measureStage = 0;
        if (measureOverlay != null) measureOverlay.stop();
        updateDrawToolsButton();
    }

    /** A tap on the +: the first one sets the start of the arrow, the second one its end. */
    private void placeMeasurePoint() {
        com.github.mikephil.charting.charts.BarLineChartBase<?> chart = visiblePriceChart();
        if (chart == null || crosshairIndex < 0 || crosshairIndex >= currentEntries.size()) return;
        if (measureStage == 1) {
            measureStartIndex = crosshairIndex;
            measureStartPrice = crosshairValue;
            measureStage = 2;
            updateMeasureDisplay(chart);
            AppLanguage.toast(requireContext(), "Now drag the + to the end point and tap",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        updateMeasureDisplay(chart);
        measureStage = 3;
        measureOverlay.finish();
        hideCrosshairInfo();
        updateDrawToolsButton();
    }

    /** Draws the arrow from the chosen start to where the + is now. */
    private void updateMeasureDisplay(com.github.mikephil.charting.charts.BarLineChartBase<?> chart) {
        if (measureOverlay == null || crosshairIndex < 0) return;
        MeasureOverlay.Measurement m = measurement(chart, measureStartIndex, measureStartPrice,
                crosshairIndex, crosshairValue);
        if (m != null) measureOverlay.show(m);
    }

    @Nullable
    private MeasureOverlay.Measurement measurement(
            com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
            int index1, float price1, int index2, float price2) {
        int n = Math.min(currentEntries.size(), currentTimestamps.size());
        if (chart == null || n == 0 || index1 >= n || index2 >= n) return null;
        com.github.mikephil.charting.utils.Transformer transformer =
                chart.getTransformer(YAxis.AxisDependency.LEFT);
        MeasureOverlay.Measurement m = new MeasureOverlay.Measurement();
        // The arrow covers the whole card; the chart starts below the price header.
        com.github.mikephil.charting.utils.MPPointD a = transformer.getPixelForValues(index1, price1);
        com.github.mikephil.charting.utils.MPPointD b = transformer.getPixelForValues(index2, price2);
        m.x1 = (float) a.x + chart.getLeft();
        m.y1 = (float) a.y + chart.getTop();
        m.x2 = (float) b.x + chart.getLeft();
        m.y2 = (float) b.y + chart.getTop();
        com.github.mikephil.charting.utils.MPPointD.recycleInstance(a);
        com.github.mikephil.charting.utils.MPPointD.recycleInstance(b);
        float change = price2 - price1;
        float percent = price1 != 0f ? change / price1 * 100f : 0f;
        m.up = change >= 0;
        m.change = String.format(Locale.US, "\u200E%s%s (%+.2f%%)\u200E", change >= 0 ? "+" : "-",
                formatPrice(Math.abs(change), symbol), percent);
        long millis = Math.abs(currentTimestamps.get(index2) - currentTimestamps.get(index1));
        String time = millis < 2 * 86_400_000L && loadedCandleMinutes > 0
                ? AppLanguage.tr(String.format(Locale.US, "%d hours %d minutes",
                        millis / 3_600_000L, millis / 60_000L % 60))
                : AppLanguage.tr(String.format(Locale.US, "%d days", millis / 86_400_000L));
        m.span = AppLanguage.tr(String.format(Locale.US, "%d candles",
                index2 - index1)) + " \u00B7 " + time;
        return m;
    }

    private void updateDrawToolsButton() {
        if (btnDrawTools == null) return;
        boolean active = measureStage != 0 || drawMode != 0;
        Context context = btnDrawTools.getContext();
        btnDrawTools.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                active ? context.getColor(R.color.chart_gold) : 0x00000000));
        btnDrawTools.setTextColor(context.getColor(
                active ? R.color.chart_ticker_text : R.color.chart_text));
    }

    private static float nearestCandlePrice(CandleEntry candle, float price) {
        float best = candle.getClose();
        for (float p : new float[]{candle.getOpen(), candle.getHigh(), candle.getLow()}) {
            if (Math.abs(p - price) < Math.abs(best - price)) best = p;
        }
        return best;
    }

    /** Saves the chart card as it looks now: price header, candles, volume and indicators. */
    private void saveChartImage() {
        if (chartContainer == null || chartContainer.getWidth() == 0 || currentEntries.isEmpty()) {
            return;
        }
        View[] hidden = {btnAutoScaleView, btnExitFullscreen};
        int[] visibility = new int[hidden.length];
        for (int i = 0; i < hidden.length; i++) {
            if (hidden[i] == null) continue;
            visibility[i] = hidden[i].getVisibility();
            hidden[i].setVisibility(View.INVISIBLE);
        }
        int footer = dpToPx(28);
        android.graphics.Bitmap image = android.graphics.Bitmap.createBitmap(chartContainer.getWidth(),
                chartContainer.getHeight() + footer, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(image);
        canvas.drawColor(chartContainer instanceof com.google.android.material.card.MaterialCardView
                ? ((com.google.android.material.card.MaterialCardView) chartContainer)
                        .getCardBackgroundColor().getDefaultColor()
                : isChartDark ? DARK_BG : LIGHT_BG);
        chartContainer.draw(canvas);
        for (int i = 0; i < hidden.length; i++) {
            if (hidden[i] != null) hidden[i].setVisibility(visibility[i]);
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(isChartDark ? DARK_TEXT_SEC : LIGHT_TEXT_SEC);
        paint.setTextSize(dpToPx(11));
        paint.setTextAlign(Paint.Align.CENTER);
        String candle = "1D";
        for (int i = 0; i < CANDLE_VALUES.length; i++) {
            if (CANDLE_VALUES[i] == loadedCandleMinutes) candle = CANDLE_LABELS[i];
        }
        Date now = new Date();
        canvas.drawText("Mogo Market \u00B7 " + cleanDisplaySymbol(symbol) + " \u00B7 " + candle
                        + " \u00B7 " + new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(now),
                image.getWidth() / 2f, image.getHeight() - dpToPx(10), paint);
        String name = "mogo_" + cleanDisplaySymbol(symbol).replaceAll("[^A-Za-z0-9]", "") + "_"
                + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(now) + ".png";
        Context app = requireContext().getApplicationContext();
        new Thread(() -> {
            boolean saved = ChartImageSaver.save(app, image, name);
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                    AppLanguage.toast(app, saved ? "Chart saved to the gallery"
                            : "Could not save the chart", Toast.LENGTH_SHORT).show());
        }).start();
    }

    // ---- drawing tools ----

    private String drawingsSummary() {
        int n = loadDrawings().size();
        return drawMode != 0 ? "Tap chart..." : (n == 0 ? "None" : n + " saved");
    }

    /** The pencil: every drawing tool in one place, plus the magnet that helps place them. */
    private void showDrawingDialog() {
        if (getContext() == null) return;
        int saved = loadDrawings().size();
        boolean busy = drawMode != 0 || measureStage != 0;
        List<String> labels = new ArrayList<>();
        List<String> hints = new ArrayList<>();
        List<String> symbols = new ArrayList<>();
        labels.add("Measure arrow");
        hints.add("The change between two points");
        symbols.add("\u2197");
        labels.add("Horizontal line");
        hints.add("Support or resistance at one price");
        symbols.add("\u2500");
        labels.add("Trend line");
        hints.add("A line between two points");
        symbols.add("\u2571");
        labels.add("Fibonacci retracement");
        hints.add("Levels between two points");
        symbols.add("\u2630");
        int rectangleRow = chartOption(KEY_RECTANGLE_TOOL) ? labels.size() : -1;
        if (rectangleRow >= 0) {
            labels.add("Rectangle");
            hints.add("A box between two corners");
            symbols.add("\u25AD");
        }
        labels.add("My drawings");
        hints.add(saved == 0 ? "Nothing saved yet"
                : saved + " saved. Edit or delete (or tap a line on the chart)");
        symbols.add("\u270E");
        boolean canImport = chartOption(KEY_PICTURE_IMPORT);
        int importRow = canImport ? labels.size() : -1;
        if (canImport) {
            labels.add("Drawings from a picture");
            hints.add("The AI reads the lines; the picture is sent to it");
            symbols.add("\u2913");
        }
        if (busy) {
            labels.add("Cancel current drawing");
            hints.add("Put the tool away");
            symbols.add("\u2715");
        }
        ChoiceSheet.create(requireContext(), isChartDark, "Drawing tools",
                "Pick a tool, then place it with the +")
                .options(null, labels.toArray(new String[0]), hints.toArray(new String[0]),
                        symbols.toArray(new String[0]), -1, true, which -> {
                            if (which == importRow) {
                                pickDrawingPicture();
                                return;
                            }
                            if (which == rectangleRow) {
                                startDraw(4);
                                return;
                            }
                            // The rows below the rectangle keep their numbers without it.
                            switch (rectangleRow >= 0 && which > rectangleRow ? which - 1 : which) {
                                case 0: startMeasure(); break;
                                case 1: startDraw(1); break;
                                case 2: startDraw(2); break;
                                case 3: startDraw(3); break;
                                case 4: showManageDrawings(); break;
                                default:
                                    drawMode = 0;
                                    hasPendingPoint = false;
                                    stopMeasure();
                                    hideCrosshairInfo();
                                    break;
                            }
                        })
                .chips("MAGNET",
                        new String[]{"Strong", "Weak", "None"},
                        magnetLevel == 2 ? 0 : magnetLevel == 1 ? 1 : 2,
                        which -> setMagnetLevel(which == 0 ? 2 : which == 1 ? 1 : 0))
                .show("Close", null);
    }

    // ---- drawings read from a picture ----

    /** Settings key: false hides "Drawings from a picture" from the drawing tools. */
    static final String KEY_PICTURE_IMPORT = "chart_picture_import";

    private final ActivityResultLauncher<String> drawingPicturePicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) readDrawingsFromPicture(uri);
            });

    private void pickDrawingPicture() {
        if (com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() == null) {
            AppLanguage.toast(requireContext(), "Log in to use the AI assistant.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        drawingPicturePicker.launch("image/*");
    }

    private void readDrawingsFromPicture(android.net.Uri uri) {
        Context app = requireContext().getApplicationContext();
        String forSymbol = symbol;
        AppLanguage.toast(app, "Reading the picture...", Toast.LENGTH_LONG).show();
        AppExecutors.IO.execute(() -> {
            String image = encodePicture(app, uri);
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                if (!isAdded()) return;
                if (image == null) {
                    AppLanguage.toast(app, "Could not open the picture", Toast.LENGTH_LONG).show();
                    return;
                }
                Map<String, Object> data = new HashMap<>();
                data.put("image", image);
                data.put("context", "The user is viewing " + cleanDisplaySymbol(forSymbol)
                        + ". Today is " + java.time.LocalDate.now()
                        + ". Use it only to resolve years the time axis does not show.");
                com.google.firebase.functions.FirebaseFunctions.getInstance()
                        .getHttpsCallable("chartDrawings")
                        .call(data)
                        .addOnSuccessListener(result -> showPictureLines(forSymbol, result.getData()))
                        .addOnFailureListener(e -> {
                            boolean missing = e instanceof com.google.firebase.functions.FirebaseFunctionsException
                                    && ((com.google.firebase.functions.FirebaseFunctionsException) e).getCode()
                                    == com.google.firebase.functions.FirebaseFunctionsException.Code.NOT_FOUND;
                            AppLanguage.toast(app, missing
                                    ? "The picture reader is not deployed on the server yet"
                                    : "AI server error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        });
            });
        });
    }

    /** The picture as a JPEG of at most 1600 px on its long side, in base64; null if unreadable. */
    private static String encodePicture(Context context, android.net.Uri uri) {
        try {
            android.graphics.Bitmap bitmap = android.graphics.ImageDecoder.decodeBitmap(
                    android.graphics.ImageDecoder.createSource(context.getContentResolver(), uri),
                    (decoder, info, source) -> {
                        decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                        int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                        float scale = Math.min(1f, 1600f / Math.max(w, h));
                        decoder.setTargetSize(Math.max(1, Math.round(w * scale)),
                                Math.max(1, Math.round(h * scale)));
                    });
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out);
            bitmap.recycle();
            return android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP);
        } catch (java.io.IOException | RuntimeException e) {
            Log.w("ChartFragment", "Could not read the picture", e);
            return null;
        }
    }

    /** Shows what was found; only the ticked lines are added. */
    private void showPictureLines(String forSymbol, Object answer) {
        if (!isAdded() || getContext() == null) return;
        if (!forSymbol.equals(symbol) || currentEntries.isEmpty()) {
            AppLanguage.toast(requireContext(), "The chart changed. Choose the picture again",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Map<?, ?> map = answer instanceof Map ? (Map<?, ?>) answer : new HashMap<>();
        float low = Float.MAX_VALUE, high = 0;
        for (CandleEntry e : currentEntries) {
            low = Math.min(low, e.getLow());
            high = Math.max(high, e.getHigh());
        }
        ChartImageImport.Plan plan = ChartImageImport.plan(
                map.get("lines") instanceof List ? (List<?>) map.get("lines") : null,
                currentTimestamps, low, high, exchangeZone);
        if (plan.lines.isEmpty()) {
            AppLanguage.toast(requireContext(), plan.skipped > 0
                    ? "The lines in the picture do not fit this chart"
                    : "No drawn lines were found in the picture", Toast.LENGTH_LONG).show();
            return;
        }
        SharedPreferences prefs = requireContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        List<Drawing> found = new ArrayList<>();
        for (ChartImageImport.Line line : plan.lines) {
            Drawing d = new Drawing();
            d.type = line.type; d.t1 = line.t1; d.p1 = line.p1; d.t2 = line.t2; d.p2 = line.p2;
            d.color = line.color != 0 ? line.color
                    : prefs.getInt("chart_draw_color_" + d.type, defaultDrawingColor(d.type));
            d.width = prefs.getFloat("chart_draw_width_" + d.type, defaultDrawingWidth(d.type));
            d.style = line.style;
            found.add(d);
        }
        String[] names = new String[found.size()];
        boolean[] ticked = new boolean[found.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = AppLanguage.tr(drawingName(found.get(i)));
            ticked[i] = true;
        }
        String pictureSymbol = map.get("symbol") instanceof String
                ? ((String) map.get("symbol")).trim() : "";
        String title = "Add to " + cleanDisplaySymbol(symbol);
        if (!pictureSymbol.isEmpty()
                && !pictureSymbol.equalsIgnoreCase(cleanDisplaySymbol(symbol))) {
            title = "Picture of " + pictureSymbol + ", chart of " + cleanDisplaySymbol(symbol);
        }
        new LAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMultiChoiceItems(names, ticked, (dialog, which, checked) -> ticked[which] = checked)
                .setPositiveButton("Add", (dialog, which) -> {
                    if (!forSymbol.equals(symbol)) return;
                    List<Drawing> list = loadDrawings();
                    for (int i = 0; i < ticked.length; i++) if (ticked[i]) list.add(found.get(i));
                    saveDrawings(list);
                    refreshCurrentChart();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startDraw(int mode) {
        hideDrawingBar();
        if (currentEntries.isEmpty()) return;
        stopMeasure();
        drawMode = mode;
        hasPendingPoint = false;
        hideCrosshairInfo();
        // Show the + straight away in the middle of the chart: drag it to the spot, tap to place.
        com.github.mikephil.charting.charts.BarLineChartBase<?> chart = visiblePriceChart();
        if (chart != null) {
            android.graphics.RectF c = chart.getViewPortHandler().getContentRect();
            updateFreeCrosshair(chart, c.centerX(), c.centerY());
        }
        AppLanguage.toast(requireContext(), mode == 1
                ? "Drag the + to the price, then tap to place the line"
                : "Drag the + to the first point, then tap", Toast.LENGTH_LONG).show();
    }

    /** Drops a drawing point at the crosshair (magnet-snapped when the magnet is on). */
    private void placeDrawPointAtCrosshair() {
        if (drawMode == 0 || crosshairIndex < 0 || crosshairIndex >= currentTimestamps.size()) return;
        long t = currentTimestamps.get(crosshairIndex);
        float price = crosshairValue;
        if (drawMode == 1) {
            addDrawing(1, t, price, t, price);
            return;
        }
        if (!hasPendingPoint) {
            hasPendingPoint = true;
            pendingT = t;
            pendingP = price;
            AppLanguage.toast(requireContext(), "Now drag the + to the second point and tap",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        addDrawing(drawMode, pendingT, pendingP, t, price);
    }

    // ---- selecting and editing a drawing ----

    /** Index of the drawing near the touch point (in chart pixels), or -1. */
    private int findDrawingAt(com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
                              float tx, float ty) {
        List<Drawing> list = loadDrawings();
        if (list.isEmpty() || currentEntries.isEmpty()) return -1;
        com.github.mikephil.charting.utils.Transformer tr = chart.getTransformer(YAxis.AxisDependency.LEFT);
        float tol = dpToPx(16);
        int best = -1;
        float bestDist = Float.MAX_VALUE;
        int n = currentEntries.size();
        float[] fibLevels = {0f, 0.236f, 0.382f, 0.5f, 0.618f, 0.786f, 1f};
        for (int k = 0; k < list.size(); k++) {
            Drawing d = list.get(k);
            float dist = Float.MAX_VALUE;
            if (d.type == 1) {
                dist = Math.abs(ty - pixelY(tr, d.p1));
            } else if (d.type == 3) {
                float hi = Math.max(d.p1, d.p2), lo = Math.min(d.p1, d.p2);
                for (float r : fibLevels) dist = Math.min(dist, Math.abs(ty - pixelY(tr, hi - (hi - lo) * r)));
            } else if (d.type == 4) {
                int i1 = timeToIndex(d.t1), i2 = timeToIndex(d.t2);
                if (i1 < 0 || i2 < 0) continue;
                com.github.mikephil.charting.utils.MPPointD a = tr.getPixelForValues(i1, d.p1);
                com.github.mikephil.charting.utils.MPPointD b = tr.getPixelForValues(i2, d.p2);
                float x1 = (float) a.x, y1 = (float) a.y, x2 = (float) b.x, y2 = (float) b.y;
                com.github.mikephil.charting.utils.MPPointD.recycleInstance(a);
                com.github.mikephil.charting.utils.MPPointD.recycleInstance(b);
                dist = Math.min(Math.min(distToSegment(tx, ty, x1, y1, x2, y1),
                        distToSegment(tx, ty, x1, y2, x2, y2)),
                        Math.min(distToSegment(tx, ty, x1, y1, x1, y2),
                                distToSegment(tx, ty, x2, y1, x2, y2)));
            } else if (d.type == 2) {
                int i1 = timeToIndex(d.t1), i2 = timeToIndex(d.t2);
                if (i1 < 0 || i2 < 0 || i1 == i2) continue;
                float slope = (d.p2 - d.p1) / (i2 - i1);
                int end = n + rightPadBars;
                com.github.mikephil.charting.utils.MPPointD a =
                        tr.getPixelForValues(0, d.p1 - slope * i1);
                com.github.mikephil.charting.utils.MPPointD b =
                        tr.getPixelForValues(end, d.p1 + slope * (end - i1));
                dist = distToSegment(tx, ty, (float) a.x, (float) a.y, (float) b.x, (float) b.y);
                com.github.mikephil.charting.utils.MPPointD.recycleInstance(a);
                com.github.mikephil.charting.utils.MPPointD.recycleInstance(b);
            }
            if (dist <= tol && dist < bestDist) { bestDist = dist; best = k; }
        }
        return best;
    }

    private static float pixelY(com.github.mikephil.charting.utils.Transformer tr, float price) {
        com.github.mikephil.charting.utils.MPPointD p = tr.getPixelForValues(0f, price);
        float y = (float) p.y;
        com.github.mikephil.charting.utils.MPPointD.recycleInstance(p);
        return y;
    }

    static float distToSegment(float px, float py, float ax, float ay, float bx, float by) {
        float dx = bx - ax, dy = by - ay;
        float len2 = dx * dx + dy * dy;
        float t = len2 == 0f ? 0f : Math.max(0f, Math.min(1f, ((px - ax) * dx + (py - ay) * dy) / len2));
        float cx = ax + t * dx, cy = ay + t * dy;
        return (float) Math.hypot(px - cx, py - cy);
    }

    private String drawingName(Drawing d) {
        return d.type == 1 ? "Horizontal line @ " + formatPrice(d.p1, symbol)
                : d.type == 2 ? "Trend line " + formatPrice(d.p1, symbol) + " \u2192 "
                        + formatPrice(d.p2, symbol)
                : d.type == 4 ? "Rectangle " + formatPrice(d.p1, symbol) + " \u2192 "
                        + formatPrice(d.p2, symbol)
                : "Fibonacci " + formatPrice(d.p1, symbol) + " \u2192 " + formatPrice(d.p2, symbol);
    }

    /** The small edit bar of one drawing, near the middle when it was not tapped on the chart. */
    private void showDrawingEditor(int index) {
        showDrawingEditor(index, Float.NaN, Float.NaN);
    }

    private DrawingBar drawingBar;

    /** @param x where the chart was tapped, in the chart's own pixels */
    private void showDrawingEditor(int index, float x, float y) {
        hideDrawingBar();
        List<Drawing> list = loadDrawings();
        if (index < 0 || index >= list.size() || chartContainer == null) return;
        Drawing d = list.get(index);
        String edited = symbol;
        drawingBar = new DrawingBar(requireContext(), DRAWING_COLORS, DRAWING_COLOR_NAMES,
                DRAWING_WIDTHS, DRAWING_WIDTH_NAMES, DRAWING_STYLE_NAMES,
                d.color, d.width, d.style, new DrawingBar.Actions() {
            @Override public void color(int color) {
                editDrawing(edited, index, e -> e.color = color);
            }

            @Override public void width(float width) {
                editDrawing(edited, index, e -> e.width = width);
            }

            @Override public void style(int style) {
                editDrawing(edited, index, e -> e.style = style);
            }

            @Override public void delete() {
                List<Drawing> now = loadDrawings();
                if (edited.equals(symbol) && index < now.size()) {
                    now.remove(index);
                    saveDrawings(now);
                    refreshCurrentChart();
                    AppLanguage.toast(requireContext(), "Drawing deleted", Toast.LENGTH_SHORT).show();
                }
                hideDrawingBar();
            }

            @Override public void close() {
                hideDrawingBar();
            }
        });
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.TOP | android.view.Gravity.LEFT);
        View chart = visiblePriceChart();
        int width = dpToPx(232), height = dpToPx(48), roomForChoices = dpToPx(46);
        float left = Float.isNaN(x) || chart == null
                ? (chartContainer.getWidth() - width) / 2f : chart.getLeft() + x - width / 2f;
        float top = Float.isNaN(y) || chart == null
                ? chartContainer.getHeight() / 3f : chart.getTop() + y - height - roomForChoices;
        // Above the finger; below it when there is no room above.
        if (top < dpToPx(4) && chart != null) top = chart.getTop() + y + dpToPx(24);
        at.leftMargin = Math.round(Math.max(dpToPx(4),
                Math.min(left, chartContainer.getWidth() - width - dpToPx(4))));
        at.topMargin = Math.round(Math.max(dpToPx(4),
                Math.min(top, chartContainer.getHeight() - height - roomForChoices)));
        chartContainer.addView(drawingBar, at);
    }

    private void hideDrawingBar() {
        if (drawingBar != null && drawingBar.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) drawingBar.getParent()).removeView(drawingBar);
        }
        drawingBar = null;
    }

    private interface DrawingEdit { void apply(Drawing d); }

    private void editDrawing(String edited, int index, DrawingEdit edit) {
        List<Drawing> list = loadDrawings();
        if (!edited.equals(symbol) || index >= list.size()) return;
        Drawing d = list.get(index);
        edit.apply(d);
        saveDrawings(list);
        // The next line of this kind starts the same way.
        requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putInt("chart_draw_color_" + d.type, d.color)
                .putFloat("chart_draw_width_" + d.type, d.width)
                .putInt("chart_draw_style_" + d.type, d.style).apply();
        refreshCurrentChart();
    }

    private static int indexOfColor(int color) {
        for (int i = 0; i < DRAWING_COLORS.length; i++) if (DRAWING_COLORS[i] == color) return i;
        return -1;
    }

    private static int indexOfWidth(float width) {
        int best = 0;
        for (int i = 1; i < DRAWING_WIDTHS.length; i++) {
            if (Math.abs(DRAWING_WIDTHS[i] - width) < Math.abs(DRAWING_WIDTHS[best] - width)) best = i;
        }
        return best;
    }

    private void handleDrawTap(MotionEvent me) {
        com.github.mikephil.charting.charts.BarLineChartBase<?> chart =
                lineChart != null && lineChart.getVisibility() == View.VISIBLE ? lineChart
                        : candleStickChart;
        if (chart == null || currentTimestamps.isEmpty()) return;
        com.github.mikephil.charting.utils.MPPointD v = chart.getTransformer(
                YAxis.AxisDependency.LEFT).getValuesByTouchPoint(me.getX(), me.getY());
        int idx = Math.max(0, Math.min((int) Math.round(v.x), currentTimestamps.size() - 1));
        float price = (float) v.y;
        com.github.mikephil.charting.utils.MPPointD.recycleInstance(v);
        long t = currentTimestamps.get(idx);
        if (drawMode == 1) {
            addDrawing(1, t, price, t, price);
            return;
        }
        if (!hasPendingPoint) {
            hasPendingPoint = true;
            pendingT = t;
            pendingP = price;
            AppLanguage.toast(requireContext(), "Now tap the second point", Toast.LENGTH_SHORT).show();
            return;
        }
        addDrawing(drawMode, pendingT, pendingP, t, price);
    }

    private void addDrawing(int type, long t1, float p1, long t2, float p2) {
        List<Drawing> list = loadDrawings();
        Drawing d = new Drawing();
        d.type = type; d.t1 = t1; d.p1 = p1; d.t2 = t2; d.p2 = p2;
        SharedPreferences prefs = requireContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        d.color = prefs.getInt("chart_draw_color_" + type, defaultDrawingColor(type));
        d.width = prefs.getFloat("chart_draw_width_" + type, defaultDrawingWidth(type));
        d.style = prefs.getInt("chart_draw_style_" + type, 0);
        list.add(d);
        saveDrawings(list);
        drawMode = 0;
        hasPendingPoint = false;
        hideCrosshairInfo();
        refreshCurrentChart();
        AppLanguage.toast(requireContext(), "Drawing saved for " + cleanDisplaySymbol(symbol),
                Toast.LENGTH_SHORT).show();
    }

    private void showManageDrawings() {
        List<Drawing> list = loadDrawings();
        if (list.isEmpty()) {
            AppLanguage.toast(requireContext(), "No drawings on this symbol yet", Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> items = new ArrayList<>();
        items.add("Delete ALL drawings");
        for (Drawing d : list) items.add(drawingName(d));
        new LAlertDialogBuilder(requireContext())
                .setTitle("Drawings - " + cleanDisplaySymbol(symbol))
                .setItems(items.toArray(new String[0]), (dlg, which) -> {
                    if (which == 0) {
                        list.clear();
                        saveDrawings(list);
                        refreshCurrentChart();
                    } else {
                        showDrawingEditor(which - 1);
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    // ---- price alert from the chart ----

    private void showChartAlertDialog(float price) {
        if (!isAdded() || getContext() == null) return;
        StockWatchData saved = null;
        for (StockWatchData alert : priceAlerts) {
            if (symbol.equals(alert.symbol)) saved = alert;
        }
        PriceAlerts.edit(requireActivity(), symbol, price, lastPrice, saved);
    }

    @Override
    public void onDestroyView() {
        drawingBar = null;
        SettingsLinks.chartListener = null;
        if (alertWatcher != null) alertWatcher.stop();
        alertWatcher = null;
        if (candleStickChart != null && syncListener != null) {
            android.view.ViewTreeObserver vto = candleStickChart.getViewTreeObserver();
            if (vto.isAlive()) vto.removeOnDrawListener(syncListener);
        }
        syncListener = null;
        lastDrawnKey = ""; // the next view draws the chart in again
        // The next view starts zoomed all the way out, so it has to zoom to the range again.
        lastAnimatedKey = "";
        super.onDestroyView();
    }

    private boolean intradayRangeAllowed() {
        return effectiveRange(visibleChartRange).equals(visibleChartRange);
    }

    /** Intraday candles only exist for a limited history; clamp the range accordingly. */
    private String effectiveRange(String range) {
        if (candleMinutes <= 0) return range;
        String[] order = {"1d", "5d", "1mo", "3mo", "6mo", "1y", "2y", "5y", "max"};
        String cap;
        int base = baseMinutes();
        if (base == 1) cap = "5d";
        else if (base <= 30) cap = "1mo";
        else cap = "1y";
        // A month or a year to date is never longer than a whole month or year.
        String like = "mtd".equals(range) ? "1mo" : "ytd".equals(range) ? "1y" : range;
        int ri = -1, ci = 0;
        for (int i = 0; i < order.length; i++) {
            if (order[i].equals(like)) ri = i;
            if (order[i].equals(cap)) ci = i;
        }
        return ri < 0 || ri > ci ? cap : range;
    }

    /** Native Yahoo/Binance bar size used to build the requested candle size. */
    private int baseMinutes() {
        int m = candleMinutes;
        if (m <= 0) return 0;
        if (m % 60 == 0) return 60;
        if (m % 30 == 0) return 30;
        if (m % 15 == 0) return 15;
        if (m % 5 == 0) return 5;
        return 1;
    }

    private static final class Bar {
        long t; float o, h, l, c, v;
    }

    /** Merges base bars into buckets of {@code minutes}, aligned to each trading day's first bar. */
    private static List<Bar> aggregateBars(List<Bar> src, int minutes, long gmtOffsetSec) {
        List<Bar> out = new ArrayList<>();
        long span = minutes * 60_000L;
        long curDay = Long.MIN_VALUE, dayFirst = 0, curBucket = Long.MIN_VALUE;
        Bar cur = null;
        for (Bar b : src) {
            long day = Math.floorDiv(b.t / 1000L + gmtOffsetSec, 86400L);
            if (day != curDay) { curDay = day; dayFirst = b.t; curBucket = Long.MIN_VALUE; }
            long bucket = (b.t - dayFirst) / span;
            if (cur == null || bucket != curBucket || day != Math.floorDiv(cur.t / 1000L + gmtOffsetSec, 86400L)) {
                cur = new Bar();
                cur.t = b.t; cur.o = b.o; cur.h = b.h; cur.l = b.l; cur.c = b.c; cur.v = b.v;
                out.add(cur);
                curBucket = bucket;
            } else {
                cur.h = Math.max(cur.h, b.h);
                cur.l = Math.min(cur.l, b.l);
                cur.c = b.c;
                cur.v += b.v;
            }
        }
        return out;
    }

    /** One square option tile: icon on top, name, and its current state underneath. */
    private void addChartMenuTile(LinearLayout row, Object[] tile, int primaryText,
                                  int secondaryText, AlertDialog[] dialogHolder,
                                  boolean withLeftGap) {
        Context context = row.getContext();
        String icon = (String) tile[0];
        String label = (String) tile[1];
        String status = (String) tile[2];
        boolean active = (Boolean) tile[3];
        Runnable action = (Runnable) tile[4];

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        card.setPadding(dpToPx(6), dpToPx(8), dpToPx(6), dpToPx(8));
        card.setClickable(true);
        card.setFocusable(true);

        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(active ? (isChartDark ? 0xFF1E2A3A : 0xFFE1EEFC)
                : (isChartDark ? 0xFF0B0F14 : 0xFFF0F4F8));
        bg.setCornerRadius(dpToPx(14));
        bg.setStroke(dpToPx(1), active ? context.getColor(R.color.chart_gold)
                : context.getColor(R.color.colorBorder));
        card.setBackground(bg);

        TextView iconView = new TextView(context);
        iconView.setText(icon);
        iconView.setTextSize(17f);
        iconView.setTextColor(COLOR_PRIMARY);
        iconView.setGravity(android.view.Gravity.CENTER);
        card.addView(iconView);

        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextColor(primaryText);
        labelView.setTextSize(12f);
        labelView.setTypeface(null, android.graphics.Typeface.BOLD);
        labelView.setGravity(android.view.Gravity.CENTER);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dpToPx(2);
        card.addView(labelView, labelParams);

        TextView statusView = new TextView(context);
        statusView.setText(status);
        statusView.setTextColor(active ? context.getColor(R.color.chart_gold) : secondaryText);
        statusView.setTextSize(10f);
        statusView.setGravity(android.view.Gravity.CENTER);
        card.addView(statusView);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (withLeftGap) cardParams.leftMargin = dpToPx(8);
        row.addView(card, cardParams);

        card.setOnClickListener(view -> {
            if (dialogHolder[0] != null) dialogHolder[0].dismiss();
            action.run();
        });
    }

    private void addChartMenuOption(LinearLayout parent, String icon, String label, String description,
                                    int primaryText, int secondaryText, int surface,
                                    Runnable action, AlertDialog[] dialogHolder) {
        Context context = parent.getContext();
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10));
        row.setClickable(true);
        row.setFocusable(true);

        android.graphics.drawable.GradientDrawable rowBackground =
                new android.graphics.drawable.GradientDrawable();
        rowBackground.setColor(isChartDark ? 0xFF0B0F14 : 0xFFF0F4F8);
        rowBackground.setCornerRadius(dpToPx(14));
        row.setBackground(rowBackground);

        TextView iconView = new TextView(context);
        iconView.setText(icon);
        iconView.setTextSize(20f);
        iconView.setTextColor(COLOR_PRIMARY);
        iconView.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable iconBackground =
                new android.graphics.drawable.GradientDrawable();
        iconBackground.setColor(isChartDark ? 0xFF1E2A3A : 0xFFE1EEFC);
        iconBackground.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        iconView.setBackground(iconBackground);
        row.addView(iconView, new LinearLayout.LayoutParams(dpToPx(42), dpToPx(42)));

        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams labelsParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelsParams.setMargins(dpToPx(12), 0, 0, 0);
        labels.setLayoutParams(labelsParams);

        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextColor(primaryText);
        labelView.setTextSize(14f);
        labelView.setTypeface(null, android.graphics.Typeface.BOLD);
        labels.addView(labelView);

        TextView descriptionView = new TextView(context);
        descriptionView.setText(description);
        descriptionView.setTextColor(secondaryText);
        descriptionView.setTextSize(12f);
        labels.addView(descriptionView);
        row.addView(labels);

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = dpToPx(8);
        parent.addView(row, rowParams);
        row.setOnClickListener(view -> {
            if (dialogHolder[0] != null) dialogHolder[0].dismiss();
            action.run();
        });
    }

    private void toggleChartType() {
        isCandleStick = !isCandleStick;
        if (isCandleStick) {
            candleStickChart.setVisibility(View.VISIBLE);
            lineChart.setVisibility(View.GONE);
        } else {
            candleStickChart.setVisibility(View.GONE);
            lineChart.setVisibility(View.VISIBLE);
        }
        fetchStockData(symbol, interval);
    }

    private void updateMagnetModeLabel() {
        if (btnMagnetMode != null) {
            btnMagnetMode.setText("Magnet: " + magnetSummary());
        }
    }

    private void attachMarker(com.github.mikephil.charting.charts.BarLineChartBase<?> chart) {
        TradingMarkerView mv = new TradingMarkerView(requireContext());
        mv.setDateLabels(dateLabels);
        mv.setChartView(chart);
        mv.setOnHighlightListener((price, index) -> {
            if (getActivity() != null) {
                getActivity().runOnUiThread(() -> showCrosshairInfo(price, index));
            }
        });
        chart.setMarker(mv);
    }

    private void updateCandleChart(List<CandleEntry> entries) {
        CandleDataSet dataSet = new CandleDataSet(entries, "");
        dataSet.setIncreasingColor(COLOR_GAIN);
        dataSet.setDecreasingColor(COLOR_LOSS);
        dataSet.setIncreasingPaintStyle(Paint.Style.FILL);
        dataSet.setDecreasingPaintStyle(Paint.Style.FILL);
        dataSet.setShadowColor(isChartDark ? DARK_TEXT_SEC : LIGHT_TEXT_SEC);
        dataSet.setShadowWidth(1f);
        dataSet.setDrawValues(false);
        dataSet.setHighlightEnabled(true);
        dataSet.setHighLightColor(COLOR_PRIMARY);
        dataSet.enableDashedHighlightLine(10f, 5f, 0f);
        candleStickChart.highlightValues(null);
        CandleData candleData = new CandleData(dataSet);
        CombinedData combinedData = new CombinedData();
        combinedData.setData(candleData);
        List<LineDataSet> lineSets = new ArrayList<>();
        if (!movingAverageEntries.isEmpty()) lineSets.add(createMovingAverageDataSet());
        lineSets.addAll(buildOverlaySets(entries));
        if (showVolume && !volumeSeparate && currentVolumes.size() == entries.size()) {
            LineDataSet average = volumeAverageSet();
            if (average != null) {
                average.setAxisDependency(YAxis.AxisDependency.RIGHT);
                lineSets.add(average);
            }
        }
        boolean hasLines = !lineSets.isEmpty();
        if (hasLines) {
            LineData overlayData = new LineData();
            for (LineDataSet s : lineSets) overlayData.addDataSet(s);
            combinedData.setData(overlayData);
        }
        // The volume series is always part of the data and only hidden when switched off,
        // so toggling it never changes the chart's structure (renderers / draw order).
        boolean hasVolume = currentVolumes.size() == entries.size() && !entries.isEmpty();
        List<BarEntry> bars = new ArrayList<>();
        int[] barColors = new int[Math.max(1, entries.size())];
        float maxVolume = 0f;
        for (int i = 0; i < entries.size(); i++) {
            float v = hasVolume ? Math.max(0f, currentVolumes.get(i)) : 0f;
            maxVolume = Math.max(maxVolume, v);
            bars.add(new BarEntry(entries.get(i).getX(), v));
            barColors[i] = volumeBarColor(entries, i, 0x66000000);
        }
        if (bars.isEmpty()) bars.add(new BarEntry(0f, 0f));
        BarDataSet volumeSet = new BarDataSet(bars, "Volume");
        volumeSet.setColors(barColors);
        volumeSet.setDrawValues(false);
        volumeSet.setHighlightEnabled(false);
        boolean volumeOnPrice = showVolume && !volumeSeparate && maxVolume > 0f;
        volumeSet.setVisible(volumeOnPrice);
        volumeSet.setAxisDependency(com.github.mikephil.charting.components.YAxis.AxisDependency.RIGHT);
        BarData barData = new BarData(volumeSet);
        barData.setBarWidth(0.8f);
        combinedData.setData(barData);
        com.github.mikephil.charting.components.YAxis right = candleStickChart.getAxisRight();
        right.setAxisMinimum(0f);
        right.setAxisMaximum(maxVolume > 0f ? maxVolume * 4.5f : 1f); // bars use the bottom ~22%
        boolean volumeVisible = volumeOnPrice;
        volumeAxisTop = volumeVisible ? maxVolume : 0f;
        right.setDrawLabels(volumeVisible);
        candleStickChart.setDrawOrder(!hasLines
                ? new CombinedChart.DrawOrder[]{CombinedChart.DrawOrder.BAR, CombinedChart.DrawOrder.CANDLE}
                : new CombinedChart.DrawOrder[]{CombinedChart.DrawOrder.BAR, CombinedChart.DrawOrder.CANDLE, CombinedChart.DrawOrder.LINE});
        candleStickChart.setData(combinedData);
        applyOverlayExtras(candleStickChart, entries);
        attachMarker(candleStickChart);
        finishChartUpdate(candleStickChart, entries);
    }

    private void updateLineChart(List<CandleEntry> candleEntries) {
        List<Entry> lineEntries = new ArrayList<>();
        for (CandleEntry c : candleEntries) lineEntries.add(new Entry(c.getX(), c.getClose()));
        LineDataSet ds = new LineDataSet(lineEntries, showMa150 ? "Price" : "");
        int lineColor = lineChartColor == 0 ? COLOR_PRIMARY : lineChartColor;
        ds.setColor(lineColor);
        ds.setLineWidth(lineChartWidth);
        ds.setDrawCircles(false);
        ds.setDrawValues(false);
        ds.setMode(LineDataSet.Mode.LINEAR); // cubic curves are slow to redraw while panning
        ds.setHighLightColor(COLOR_PRIMARY);
        ds.setHighlightEnabled(true);
        ds.enableDashedHighlightLine(10f, 5f, 0f);
        ds.setDrawFilled(true);
        ds.setFillColor(lineChartColor == 0 ? COLOR_FILL : lineColor);
        ds.setFillAlpha(isChartDark ? 90 : 50);
        lineChart.highlightValues(null);
        LineData lineData = new LineData(ds);
        if (!movingAverageEntries.isEmpty()) {
            lineData.addDataSet(createMovingAverageDataSet());
        }
        for (LineDataSet o : buildOverlaySets(candleEntries)) lineData.addDataSet(o);
        lineChart.setData(lineData);
        applyOverlayExtras(lineChart, candleEntries);
        attachMarker(lineChart);
        finishChartUpdate(lineChart, candleEntries);
    }

    /**
     * Common tail of a chart redraw. The intro animation plays only for newly loaded data
     * (new symbol, range, candle size or chart type); toggles and edits redraw in place,
     * keeping the user's zoom and scroll.
     */
    private void finishChartUpdate(com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
                                   List<CandleEntry> entries) {
        stopMeasure(); // a redraw moves the candles from under the ruler
        layoutPanes();
        int count = entries.size();
        int shown = Math.max(count - rangeStartIndex, Math.min(5, count));
        chart.getXAxis().setSpaceMax(rightPadBars);
        showFreshness(chart);
        chart.notifyDataSetChanged();
        chart.setVisibleXRangeMinimum(Math.min(5f, Math.max(1f, count)));
        String key = ChartWindow.viewKey(symbol, isCandleStick, loadedRange, loadedCandleMinutes,
                currentTimestamps);
        boolean newView = !key.equals(lastAnimatedKey);
        if (newView) {
            lastAnimatedKey = key;
            userMovedView = false;
            if (manualPriceScale) resetPriceScale();
        }
        // Open on the chosen range, ending at the latest candle. A chart the user has not touched
        // is put back on its range at every redraw (and once more after the next layout), so a
        // refresh, a theme change or a late layout can never leave it showing the whole history.
        if (newView || !userMovedView) {
            applyRangeWindow(chart, count, shown);
            chart.post(() -> {
                if (isAdded() && !userMovedView && key.equals(lastAnimatedKey)) {
                    applyRangeWindow(chart, count, shown);
                    chart.invalidate();
                    syncIndicatorViewport();
                }
            });
        }
        String drawKey = symbol + "|" + isCandleStick + "|" + loadedRange + "|" + loadedCandleMinutes;
        if (!drawKey.equals(lastDrawnKey)) {
            lastDrawnKey = drawKey;
            if (ScreenTransitions.enabled() && count > 1) {
                // The chart draws itself in from left to right. (The volume and indicator panes
                // below stay as they are: animated on their own they showed empty meanwhile.)
                chart.animateX(750, com.github.mikephil.charting.animation.Easing.EaseInOutQuad);
            }
        }
        chart.invalidate();
        chart.post(this::syncIndicatorViewport);
    }

    private void applyRangeWindow(com.github.mikephil.charting.charts.BarLineChartBase<?> chart,
                                  int count, int shown) {
        chart.fitScreen();
        float total = count - 0.5f + rightPadBars;
        boolean lineAfterCandles = extendedHours != null && symbol.equals(extendedSymbol)
                && !extendedPriceOnly();
        float window = shown + (lineAfterCandles ? rightPadBars : Math.min(rightPadBars, 3));
        chart.zoom(Math.max(1f, total / window), 1f, 0f, 0f);
        float from = count - shown - 0.5f;
        if (chart.getViewPortHandler().hasChartDimens()) {
            // At once: the library's own move waits in a queue, where a change of layout in the
            // meantime left the chart at the beginning of its history.
            float[] left = {from, 0f};
            chart.getTransformer(com.github.mikephil.charting.components.YAxis.AxisDependency.LEFT)
                    .pointValuesToPixel(left);
            left[1] = chart.getViewPortHandler().contentTop();
            chart.getViewPortHandler().centerViewPort(left, chart);
        } else {
            chart.moveViewToX(from);
        }
        shownCount = count;
        shownBars = shown;
        if (rangeKeeper != chart) {
            rangeKeeper = chart;
            chart.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (v != rangeKeeper || userMovedView || shownCount == 0) return;
                if (r - l == or - ol && b - t == ob - ot) return;
                v.post(() -> {
                    if (!isAdded() || userMovedView || v != rangeKeeper) return;
                    applyRangeWindow(chart, shownCount, shownBars);
                    chart.invalidate();
                    syncIndicatorViewport();
                });
            });
        }
        lastSyncScale = Float.NaN;
    }

    private LineDataSet createMovingAverageDataSet() {
        LineDataSet averageSet = new LineDataSet(movingAverageEntries, "150-day MA");
        averageSet.setColor(0xFFFFB74D);
        averageSet.setLineWidth(2f);
        averageSet.setDrawCircles(false);
        averageSet.setDrawValues(false);
        averageSet.setHighlightEnabled(false);
        return averageSet;
    }

    private void fetchStockData(String symbol, String interval) {
        hideDrawingBar();
        int requestGeneration = ++chartRequestGeneration;
        if (isCryptoSymbol(symbol)) {
            fetchCryptoData(symbol, interval, requestGeneration);
        } else {
            fetchYahooData(symbol, interval, requestGeneration);
        }
    }

    private String[] getYahooParams() {
        if (candleMinutes == -1) return new String[]{"1wk", ChartWindow.historyRange(0)};
        if (candleMinutes > 0) {
            int base = baseMinutes();
            return new String[]{base == 60 ? "60m" : base + "m", ChartWindow.historyRange(base)};
        }
        return new String[]{"1d", ChartWindow.historyRange(0)};
    }

    private SimpleDateFormat dateFormatFor(String yahooInterval) {
        switch (yahooInterval) {
            case "1m": case "5m": case "15m": case "30m": case "60m": case "1h":
                return new SimpleDateFormat("MM/dd HH:mm", Locale.US);
            case "1mo":
                return new SimpleDateFormat("yyyy-MM", Locale.US);
            default:
                return new SimpleDateFormat("MM/dd/yy", Locale.US);
        }
    }

    private void fetchYahooData(String sym, String ignoredInterval, int requestGeneration) {
        String[] p = getYahooParams();
        String encodedSymbol = ApiConfig.encode(sym)
                .replace("+", "%20");
        // With range=max Yahoo may thin daily bars out to months; explicit dates keep every bar.
        String span = "max".equals(p[1])
                ? "&period1=0&period2=" + (System.currentTimeMillis() / 1000L)
                : "&range=" + p[1];
        String url = ApiConfig.YAHOO_CHART + encodedSymbol
                + "?interval=" + p[0] + span + "&includePrePost=false";

        Request req = new Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build();
        client.newCall(req).enqueue(new Callback() {
            @Override public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (getActivity() != null) getActivity().runOnUiThread(() ->
                        AppLanguage.toast(requireContext(), "Network error: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
            @Override public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (requestGeneration != chartRequestGeneration) return;
                if (!response.isSuccessful() || response.body() == null) return;
                try {
                    JSONObject root   = new JSONObject(response.body().string());
                    JSONArray  result = root.getJSONObject("chart").optJSONArray("result");
                    if (result == null || result.length() == 0) {
                        if (getActivity() != null) getActivity().runOnUiThread(() ->
                                AppLanguage.toast(requireContext(), "No data for: " + sym, Toast.LENGTH_SHORT).show());
                        return;
                    }
                    JSONObject item  = result.getJSONObject(0);
                    JSONArray  ts    = item.getJSONArray("timestamp");
                    JSONObject quote = item.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0);
                    JSONArray  opens = quote.getJSONArray("open");
                    JSONArray  highs = quote.getJSONArray("high");
                    JSONArray  lows  = quote.getJSONArray("low");
                    JSONArray  cls   = quote.getJSONArray("close");
                    int size = ts.length();
                    if (size == 0) return;
                    List<Float> closes = new ArrayList<>();
                    List<String> labels = new ArrayList<>();
                    List<Long> timestamps = new ArrayList<>();
                    List<CandleEntry> entries = new ArrayList<>();
                    JSONArray vols = quote.optJSONArray("volume");
                    List<Float> volumes = new ArrayList<>();
                    SimpleDateFormat sdf = dateFormatFor(p[0]);
                    float lc = 0f; int vc = 0;
                    List<Bar> raw = new ArrayList<>();
                    for (int i = 0; i < size; i++) {
                        if (cls.isNull(i)||opens.isNull(i)||highs.isNull(i)||lows.isNull(i)) continue;
                        Bar b = new Bar();
                        b.o = (float) opens.getDouble(i); b.h = (float) highs.getDouble(i);
                        b.l = (float) lows.getDouble(i);  b.c = (float) cls.getDouble(i);
                        b.t = ts.getLong(i) * 1000L;
                        b.v = vols != null && !vols.isNull(i) ? (float) vols.getDouble(i) : 0f;
                        raw.add(b);
                    }
                    JSONObject meta = item.optJSONObject("meta");
                    if (candleMinutes == 0 && !raw.isEmpty()) {
                        Bar last = raw.get(raw.size() - 1);
                        double[] day = ChartFeed.missingDay(last.t, last.c, meta);
                        if (day != null) {
                            Bar b = new Bar();
                            b.t = (long) day[0];
                            b.o = (float) day[1]; b.h = (float) day[2];
                            b.l = (float) day[3]; b.c = (float) day[4];
                            b.v = (float) day[5];
                            raw.add(b);
                        }
                    }
                    // A daily or weekly candle carries the date of the exchange, not of the phone.
                    if (candleMinutes <= 0) sdf.setTimeZone(ChartFeed.zone(meta));
                    pendingPriceTime = meta == null ? 0 : meta.optLong("regularMarketTime", 0) * 1000L;
                    JSONObject period = meta == null ? null
                            : meta.optJSONObject("currentTradingPeriod");
                    JSONObject regular = period == null ? null : period.optJSONObject("regular");
                    pendingExchangeZone = meta == null ? ""
                            : meta.optString("exchangeTimezoneName", "");
                    pendingSessionStart = regular == null ? 0 : regular.optLong("start") * 1000L;
                    pendingSessionEnd = regular == null ? 0 : regular.optLong("end") * 1000L;
                    if (candleMinutes > 0 && candleMinutes != baseMinutes()) {
                        long off = item.optJSONObject("meta") != null
                                ? item.getJSONObject("meta").optLong("gmtoffset", 0) : 0;
                        raw = aggregateBars(raw, candleMinutes, off);
                    }
                    if (!"max".equals(visibleChartRange) && raw.size() > ChartWindow.MAX_CANDLES) {
                        raw = raw.subList(raw.size() - ChartWindow.MAX_CANDLES, raw.size());
                    }
                    for (Bar b : raw) {
                        labels.add(sdf.format(new Date(b.t)));
                        timestamps.add(b.t);
                        closes.add(b.c);
                        volumes.add(b.v);
                        entries.add(new CandleEntry(vc, b.h, b.l, b.o, b.c));
                        lc = b.c; vc++;
                    }
                    if (vc == 0) return;
                    YahooQuoteMath.Quote marketQuote = YahooQuoteMath.fromChartItem(item);
                    float quotePrice = (float) marketQuote.currentPrice;
                    if (!Float.isFinite(quotePrice) || quotePrice <= 0f) quotePrice = lc;
                    int dayStart = ChartWindow.lastDayStart(timestamps);
                    float todayOpen = entries.get(dayStart).getOpen();
                    float dailyPreviousClose = (float) marketQuote.previousClose;
                    // Several days are loaded: yesterday's close is the last candle before today.
                    if (candleMinutes > 0 && dayStart > 0) {
                        dailyPreviousClose = closes.get(dayStart - 1);
                    }
                    if (candleMinutes == -1) {
                        // A weekly candle does not say where today started: ask for daily ones.
                        float[] today = fetchYahooToday(encodedSymbol);
                        if (today != null) {
                            dailyPreviousClose = today[0];
                            todayOpen = today[1];
                        }
                    }
                    if (!Float.isFinite(dailyPreviousClose) || dailyPreviousClose <= 0f) {
                        dailyPreviousClose = closes.size() > 1
                                ? closes.get(closes.size() - 2) : todayOpen;
                    }
                    float periodStartPrice = ChartWindow.rangeBase(timestamps, closes,
                            entries.get(0).getOpen(), effectiveRange(visibleChartRange), false,
                            dailyPreviousClose);
                    pendingVolumes = volumes;
                    postChartUpdate(sym, entries, labels, timestamps, closes, quotePrice,
                            periodStartPrice, dailyPreviousClose, todayOpen, requestGeneration);
                } catch (Exception e) { Log.e("ChartFragment", "Yahoo parse error", e); }
            }
        });
    }

    /** {yesterday's close, today's open} from daily candles, or null when they cannot be read. */
    private float[] fetchYahooToday(String encodedSymbol) {
        Request req = new Request.Builder()
                .url(ApiConfig.YAHOO_CHART + encodedSymbol
                        + "?interval=1d&range=5d&includePrePost=false")
                .header("User-Agent", "Mozilla/5.0").build();
        try (Response response = client.newCall(req).execute()) {
            if (!response.isSuccessful() || response.body() == null) return null;
            JSONObject item = new JSONObject(response.body().string())
                    .getJSONObject("chart").getJSONArray("result").getJSONObject(0);
            JSONArray opens = item.getJSONObject("indicators").getJSONArray("quote")
                    .getJSONObject(0).getJSONArray("open");
            for (int i = opens.length() - 1; i >= 0; i--) {
                if (opens.isNull(i)) continue;
                return new float[]{(float) YahooQuoteMath.fromChartItem(item).previousClose,
                        (float) opens.getDouble(i)};
            }
        } catch (Exception e) {
            Log.w("ChartFragment", "Could not load today's candle", e);
        }
        return null;
    }

    /** The crypto version of {@link #fetchYahooToday}. */
    private float[] fetchCryptoToday(String pair) {
        Request req = new Request.Builder()
                .url(ApiConfig.BINANCE_KLINES + pair + "&interval=1d&limit=2")
                .header("User-Agent", "Mozilla/5.0").build();
        try (Response response = client.newCall(req).execute()) {
            if (!response.isSuccessful() || response.body() == null) return null;
            JSONArray days = new JSONArray(response.body().string());
            if (days.length() < 2) return null;
            return new float[]{
                    (float) Double.parseDouble(days.getJSONArray(0).getString(4)),
                    (float) Double.parseDouble(days.getJSONArray(1).getString(1))};
        } catch (Exception e) {
            Log.w("ChartFragment", "Could not load today's crypto candle", e);
        }
        return null;
    }

    private String getBinanceInterval() {
        if (candleMinutes == -1) return "1w";
        if (candleMinutes <= 0) return "1d";
        int base = baseMinutes();
        return base == 60 ? "1h" : base + "m";
    }

    private void fetchCryptoData(String sym, String ignoredInterval, int requestGeneration) {
        String pair = sym.contains(":") ? sym.substring(sym.indexOf(':') + 1) : sym;
        String binanceInterval = getBinanceInterval();
        String url = ApiConfig.BINANCE_KLINES + pair
                + "&interval=" + binanceInterval + "&limit=1000";

        Request req = new Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0").build();

        client.newCall(req).enqueue(new Callback() {
            @Override public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (getActivity() != null) getActivity().runOnUiThread(() ->
                        AppLanguage.toast(requireContext(), "Crypto error: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
            @Override public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (requestGeneration != chartRequestGeneration) return;
                if (!response.isSuccessful() || response.body() == null) return;
                try {
                    JSONArray arr = new JSONArray(response.body().string());
                    if (arr.length() == 0) return;
                    arr = withOlderCandles(url, arr, requestGeneration);
                    List<Float> closes = new ArrayList<>();
                    List<String> labels = new ArrayList<>();
                    List<Long> timestamps = new ArrayList<>();
                    List<CandleEntry> entries = new ArrayList<>();
                    List<Float> volumes = new ArrayList<>();
                    String[] yahooP = getYahooParams();
                    SimpleDateFormat sdf = dateFormatFor(yahooP[0]);
                    float lc = 0f; int vc = 0;
                    List<Bar> raw = new ArrayList<>();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONArray bar = arr.getJSONArray(i);
                        Bar b = new Bar();
                        b.o = (float) Double.parseDouble(bar.getString(1));
                        b.h = (float) Double.parseDouble(bar.getString(2));
                        b.l = (float) Double.parseDouble(bar.getString(3));
                        b.c = (float) Double.parseDouble(bar.getString(4));
                        b.t = bar.getLong(0);
                        b.v = (float) Double.parseDouble(bar.getString(5));
                        raw.add(b);
                    }
                    if (candleMinutes <= 0) sdf.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                    pendingPriceTime = System.currentTimeMillis(); // the last candle is still open
                    if (candleMinutes > 0 && candleMinutes != baseMinutes()) {
                        raw = aggregateBars(raw, candleMinutes, 0);
                    }
                    for (Bar b : raw) {
                        labels.add(sdf.format(new Date(b.t)));
                        timestamps.add(b.t);
                        closes.add(b.c);
                        volumes.add(b.v);
                        entries.add(new CandleEntry(vc, b.h, b.l, b.o, b.c));
                        lc = b.c; vc++;
                    }
                    if (vc == 0) return;
                    pendingVolumes = volumes;
                    int dayStart = ChartWindow.lastDayStart(timestamps);
                    float todayOpen = entries.get(dayStart).getOpen();
                    float dailyPreviousClose = dayStart > 0 ? closes.get(dayStart - 1) : todayOpen;
                    if (candleMinutes == -1) {
                        float[] today = fetchCryptoToday(pair);
                        if (today != null) {
                            dailyPreviousClose = today[0];
                            todayOpen = today[1];
                        }
                    }
                    float periodStartPrice = ChartWindow.rangeBase(timestamps, closes,
                            entries.get(0).getOpen(), visibleChartRange, true,
                            dailyPreviousClose);
                    postChartUpdate(sym, entries, labels, timestamps, closes, lc, periodStartPrice,
                            dailyPreviousClose, todayOpen, requestGeneration);
                } catch (Exception e) { Log.e("ChartFragment", "Crypto parse error", e); }
            }
        });
    }

    /** Binance sends 1000 candles at a time: asks for older pages until there are 5000. */
    private JSONArray withOlderCandles(String url, JSONArray newest, int requestGeneration) {
        JSONArray all = newest;
        try {
            JSONArray page = newest;
            while (page.length() == 1000 && all.length() < 5000
                    && requestGeneration == chartRequestGeneration) {
                long before = page.getJSONArray(0).getLong(0) - 1;
                Request req = new Request.Builder().url(url + "&endTime=" + before)
                        .header("User-Agent", "Mozilla/5.0").build();
                try (Response response = client.newCall(req).execute()) {
                    if (!response.isSuccessful() || response.body() == null) break;
                    page = new JSONArray(response.body().string());
                }
                JSONArray joined = new JSONArray();
                for (int i = 0; i < page.length(); i++) joined.put(page.get(i));
                for (int i = 0; i < all.length(); i++) joined.put(all.get(i));
                all = joined;
            }
        } catch (Exception e) {
            Log.w("ChartFragment", "Could not load older crypto candles", e);
        }
        return all;
    }

    private void postChartUpdate(String sym, List<CandleEntry> entries, List<String> labels,
                                 List<Long> timestamps, List<Float> closes,
                                 float lastClose, float periodStartPrice, float dailyPreviousClose,
                                 float todayOpen, int requestGeneration) {
        if (!Float.isFinite(periodStartPrice) || periodStartPrice <= 0f) {
            periodStartPrice = lastClose;
        }
        if (!Float.isFinite(dailyPreviousClose) || dailyPreviousClose <= 0f) {
            dailyPreviousClose = periodStartPrice;
        }
        if (!Float.isFinite(todayOpen) || todayOpen <= 0f) todayOpen = periodStartPrice;
        int basis = getActivity() == null ? CHANGE_RANGE : changeBasis(
                getActivity().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE));
        float changeBasePrice = basis == CHANGE_PREVIOUS_CLOSE ? dailyPreviousClose
                : basis == CHANGE_TODAY_OPEN ? todayOpen : periodStartPrice;
        float changePct = (float) DailyQuoteMath.percentChange(lastClose, changeBasePrice);
        if (!Float.isFinite(changePct)) changePct = 0f;
        boolean gain = changePct >= 0;

        String priceFormatted = formatPrice(lastClose, sym);
        float change = lastClose - changeBasePrice;
        String changeFormatted = formatPrice(Math.abs(change), sym);
        String changeStr = String.format(Locale.US, "%+.2f%% (%s$%s)",
                changePct, gain ? "+" : "-", changeFormatted);

        if (getActivity() != null) {
            getActivity().runOnUiThread(() -> {
                if (requestGeneration != chartRequestGeneration) return;
                currentEntries.clear();
                currentEntries.addAll(entries);
                dateLabels.clear();
                dateLabels.addAll(labels);
                currentTimestamps.clear();
                currentTimestamps.addAll(timestamps);
                fullCloses.clear();
                fullCloses.addAll(closes);
                currentVolumes.clear();
                currentVolumes.addAll(pendingVolumes);
                averageOfVolumes = null;
                lastPrice = lastClose;
                chartLoadedAt = System.currentTimeMillis();
                chartPriceTime = pendingPriceTime;
                exchangeSymbol = sym;
                exchangeZone = pendingExchangeZone;
                sessionStart = pendingSessionStart;
                sessionEnd = pendingSessionEnd;
                updateMarketStatus();
                if (!sym.equals(extendedSymbol)) extendedHours = null;
                averageNote = null;
                updateChartCardInfo();
                boolean crypto = sym.contains(":");
                rangeStartIndex = ChartWindow.startIndex(timestamps,
                        crypto ? visibleChartRange : effectiveRange(visibleChartRange), crypto);
                rightPadBars = Math.max(3, Math.min(15, (timestamps.size() - rangeStartIndex) / 6));
                loadedRange = visibleChartRange;
                loadedCandleMinutes = candleMinutes;
                displayedChangeBasis = basis;
                if (showMa150) movingAverageEntries.clear();

                if (priceText != null) {
                    priceText.setText("$" + priceFormatted);
                    priceText.setTextColor(gain ? COLOR_GAIN : COLOR_LOSS);
                }

                if (changeText != null) {
                    // The second line says what the percentage is measured from.
                    String basisLine = (basis == CHANGE_RANGE ? TIMEFRAMES[currentTFIndex][0]
                            : AppLanguage.tr(CHANGE_BASIS_LABELS[basis])) + " \u25BE";
                    android.text.SpannableString pill = new android.text.SpannableString(
                            "\u200E" + changeStr + "\u200E\n" + basisLine);
                    pill.setSpan(new android.text.style.RelativeSizeSpan(0.72f),
                            pill.length() - basisLine.length(), pill.length(),
                            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    changeText.setText(pill);
                    changeText.setTextColor(gain ? COLOR_GAIN : COLOR_LOSS);
                    android.graphics.drawable.Drawable background =
                            changeText.getBackground().mutate();
                    if (background instanceof android.graphics.drawable.GradientDrawable) {
                        ((android.graphics.drawable.GradientDrawable) background).setStroke(
                                dpToPx(1), gain ? COLOR_GAIN : COLOR_LOSS);
                    }
                }

                if (tickerText != null) {
                    tickerText.setText(cleanDisplaySymbol(sym));
                }

                if (tickerLabelTop != null) {
                    tickerLabelTop.setText(cleanDisplaySymbol(sym));
                }
                if (chartTickerTitle != null) {
                    chartTickerTitle.setText(cleanDisplaySymbol(sym));
                }

                if (getActivity() != null) {
                    getActivity().setTitle("Chart: " + cleanDisplaySymbol(sym));
                }

                hideCrosshairInfo();

                if (isCandleStick) {
                    updateCandleChart(entries);
                } else {
                    updateLineChart(entries);
                }
                fetchExtendedHours(sym, requestGeneration);
                if (showMa150) {
                    fetchMovingAverage(sym, entries, timestamps, requestGeneration);
                } else {
                    movingAverageEntries.clear();
                }
            });
        }
    }

    private void fetchMovingAverage(String sym, List<CandleEntry> chartEntries,
                                    List<Long> timestamps, int requestGeneration) {
        if (sym == null || timestamps.isEmpty()) return;
        boolean crypto = isCryptoSymbol(sym);
        String url = crypto
                ? ApiConfig.BINANCE_KLINES + sym.substring(sym.indexOf(':') + 1)
                        + "&interval=1d&limit=1000"
                : ApiConfig.YAHOO_CHART + ApiConfig.encode(sym).replace("+", "%20")
                        + "?interval=1d&period1=0&period2=" + (System.currentTimeMillis() / 1000L)
                        + "&includePrePost=false";
        Request request = new Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0").build();
        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException error) {
                Log.w("ChartFragment", "Could not load 150-day moving average for " + sym, error);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response)
                    throws IOException {
                if (!response.isSuccessful() || response.body() == null) {
                    Log.w("ChartFragment", "Moving-average request failed: HTTP "
                            + response.code());
                    response.close();
                    return;
                }
                try {
                    List<Long> dailyTimes = new ArrayList<>();
                    List<Float> dailyCloses = new ArrayList<>();
                    String answer = response.body().string();
                    if (crypto) {
                        JSONArray days = withOlderCandles(url, new JSONArray(answer),
                                requestGeneration);
                        for (int i = 0; i < days.length(); i++) {
                            dailyTimes.add(days.getJSONArray(i).getLong(0));
                            dailyCloses.add(Float.parseFloat(days.getJSONArray(i).getString(4)));
                        }
                    } else {
                        JSONObject result = new JSONObject(answer)
                                .getJSONObject("chart").getJSONArray("result").getJSONObject(0);
                        JSONArray times = result.getJSONArray("timestamp");
                        JSONArray closes = result.getJSONObject("indicators")
                                .getJSONArray("quote").getJSONObject(0).getJSONArray("close");
                        for (int i = 0; i < times.length(); i++) {
                            if (closes.isNull(i)) continue;
                            dailyTimes.add(times.getLong(i) * 1000L);
                            dailyCloses.add((float) closes.getDouble(i));
                        }
                    }
                    TreeMap<Long, Float> averagesByTime = ChartFeed.average(dailyTimes,
                            dailyCloses, ChartFeed.MA_DAYS);
                    String note = averagesByTime.isEmpty() ? AppLanguage.tr(String.format(Locale.US,
                            "MA 150 needs 150 days of prices, there are %d", dailyCloses.size())) : null;
                    ArrayList<Entry> mappedEntries = new ArrayList<>();
                    for (int i = 0; i < timestamps.size(); i++) {
                        Map.Entry<Long, Float> average =
                                averagesByTime.floorEntry(timestamps.get(i));
                        if (average != null) {
                            mappedEntries.add(new Entry(i, average.getValue()));
                        }
                    }
                    if (getActivity() == null) return;
                    getActivity().runOnUiThread(() -> {
                        if (requestGeneration != chartRequestGeneration || !showMa150) return;
                        movingAverageEntries.clear();
                        movingAverageEntries.addAll(mappedEntries);
                        averageNote = note;
                        if (isCandleStick) updateCandleChart(chartEntries);
                        else updateLineChart(chartEntries);
                    });
                } catch (Exception error) {
                    Log.w("ChartFragment", "Could not parse 150-day moving average for " + sym,
                            error);
                } finally {
                    response.close();
                }
            }
        });
    }

    private void openChartFromInput(String raw) {
        String upper = raw.toUpperCase(Locale.US).trim();

        String cryptoSym = CRYPTO_MAP.get(upper);
        if (cryptoSym != null) {
            symbol = cryptoSym;
        } else {
            String forexSym = FOREX_MAP.get(upper);
            symbol = (forexSym != null) ? forexSym : upper;
        }

        SharedPreferences prefs = requireActivity()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String mode = prefs.getString(KEY_SYMBOL_MODE, "last");
        // שמור "last" רק אם לא במצב fixed
        if (!"fixed".equals(mode)) {
            prefs.edit()
                    .putString(KEY_LAST_SYMBOL, symbol)
                    .apply();
        }

        updateTickerButtonLabel();
        updateTickerLabelTop();
        hideCrosshairInfo();
        fetchStockData(symbol, interval);
    }

}