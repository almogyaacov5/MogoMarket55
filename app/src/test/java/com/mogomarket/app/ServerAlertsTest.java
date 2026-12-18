package com.mogomarket.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ServerAlertsTest {
    private static final Map<String, String> CRYPTO = new HashMap<>();
    private static final Map<String, String> FOREX = new HashMap<>();

    static {
        CRYPTO.put("BTC", "BINANCE:BTCUSDT");
        FOREX.put("USDILS", "USDILS=X");
    }

    private static ServerAlerts.Source src(String symbol) {
        return ServerAlerts.resolve(symbol, CRYPTO, FOREX);
    }

    private static StockWatchData stock(String symbol, float target, boolean enabled, boolean triggered) {
        StockWatchData s = new StockWatchData();
        s.symbol = symbol;
        s.alertTargetPrice = target;
        s.alertEnabled = enabled;
        s.alertTriggered = triggered;
        return s;
    }

    @Test
    public void stocksGoToFinnhubWithTheirOwnSymbol() {
        assertEquals("finnhub", src("AAPL").provider);
        assertEquals("AAPL", src("AAPL").id);
        assertEquals("TEVA.TA", src("TEVA.TA").id);
    }

    @Test
    public void cryptoGoesToBinanceByPair() {
        assertEquals("binance", src("BTC").provider);
        assertEquals("BTCUSDT", src("BTC").id);
        assertEquals("ETHUSDT", src("BINANCE:ETHUSDT").id);
    }

    @Test
    public void indexAndForexGoToYahoo() {
        assertEquals("^GSPC", src("SPX").id);
        assertEquals("yahoo", src("^SPX").provider);
        assertEquals("USDILS=X", src("USDILS").id);
        assertEquals("GC=F", src("GC=F").id);
        assertEquals("yahoo", src("EURNOK=X").provider);
    }

    @Test
    public void onlyAlertsThatAreWaitingAreActive() {
        assertTrue(ServerAlerts.isActive(stock("AAPL", 200f, true, false)));
        assertFalse(ServerAlerts.isActive(stock("AAPL", 200f, false, false)));
        assertFalse(ServerAlerts.isActive(stock("AAPL", 200f, true, true)));
        assertFalse(ServerAlerts.isActive(stock("AAPL", 0f, true, false)));
        assertFalse(ServerAlerts.isActive(stock(" ", 200f, true, false)));
        assertFalse(ServerAlerts.isActive(null));
    }

    @Test
    public void payloadCarriesSourceTargetAndDirection() {
        StockWatchData s = stock("AAPL", 200.5f, true, false);
        s.alertDirection = "BELOW";
        Map<String, Object> p = ServerAlerts.alertPayload("-Nk1", s, src("AAPL"));
        assertEquals("-Nk1", p.get("key"));
        assertEquals("finnhub", p.get("provider"));
        assertEquals("BELOW", p.get("dir"));
        assertEquals(200.5, (Double) p.get("target"), 0.0001);
        s.alertDirection = null; // old alerts have no direction
        assertEquals("ABOVE", ServerAlerts.alertPayload("k", s, src("AAPL")).get("dir"));
    }

    @Test
    public void signatureIgnoresOrderButSeesChanges() {
        StockWatchData a = stock("AAPL", 200f, true, false);
        StockWatchData b = stock("MSFT", 400f, true, false);
        List<Map<String, Object>> one = new ArrayList<>();
        one.add(ServerAlerts.alertPayload("k1", a, src("AAPL")));
        one.add(ServerAlerts.alertPayload("k2", b, src("MSFT")));
        List<Map<String, Object>> two = new ArrayList<>();
        two.add(ServerAlerts.alertPayload("k2", b, src("MSFT")));
        two.add(ServerAlerts.alertPayload("k1", a, src("AAPL")));
        assertEquals(ServerAlerts.signature(one), ServerAlerts.signature(two));
        b.alertTargetPrice = 410f;
        two.set(0, ServerAlerts.alertPayload("k2", b, src("MSFT")));
        assertNotEquals(ServerAlerts.signature(one), ServerAlerts.signature(two));
        assertEquals("", ServerAlerts.signature(new ArrayList<>()));
    }
}
