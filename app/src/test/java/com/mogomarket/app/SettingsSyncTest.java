package com.mogomarket.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public class SettingsSyncTest {

    /** Remembers what was put, so a value can be checked after it has been decoded. */
    private static final class MapEditor implements SharedPreferences.Editor {
        final Map<String, Object> values = new HashMap<>();

        @Override public SharedPreferences.Editor putString(String k, String v) { values.put(k, v); return this; }
        @Override public SharedPreferences.Editor putStringSet(String k, Set<String> v) { values.put(k, v); return this; }
        @Override public SharedPreferences.Editor putInt(String k, int v) { values.put(k, v); return this; }
        @Override public SharedPreferences.Editor putLong(String k, long v) { values.put(k, v); return this; }
        @Override public SharedPreferences.Editor putFloat(String k, float v) { values.put(k, v); return this; }
        @Override public SharedPreferences.Editor putBoolean(String k, boolean v) { values.put(k, v); return this; }
        @Override public SharedPreferences.Editor remove(String k) { values.remove(k); return this; }
        @Override public SharedPreferences.Editor clear() { values.clear(); return this; }
        @Override public boolean commit() { return true; }
        @Override public void apply() {}
    }

    private static Object roundTrip(Object value) {
        MapEditor editor = new MapEditor();
        assertTrue(SettingsSync.decode(editor, "k", SettingsSync.encode(value)));
        return editor.values.get("k");
    }

    @Test
    public void everyKindOfValueComesBackWithItsType() {
        assertEquals(true, roundTrip(true));
        assertEquals(7, roundTrip(7));
        assertEquals(9_000_000_000L, roundTrip(9_000_000_000L));
        // A float must not come back as an int: reading it would then crash the screen.
        assertEquals(2.5f, roundTrip(2.5f));
        assertEquals("a:b;c", roundTrip("a:b;c"));
        Set<String> set = new TreeSet<>();
        set.add("x");
        set.add("y");
        assertEquals(set, roundTrip(set));
    }

    @Test
    public void damagedValuesAreSkipped() {
        MapEditor editor = new MapEditor();
        assertFalse(SettingsSync.decode(editor, "k", "i:notanumber"));
        assertFalse(SettingsSync.decode(editor, "k", "unknown"));
        assertTrue(editor.values.isEmpty());
    }

    @Test
    public void onlySettingsAreSynced() {
        assertTrue(SettingsSync.included("dark_mode"));
        assertTrue(SettingsSync.included("chart_ind_ma20"));
        assertTrue(SettingsSync.included(StockMetrics.KEY_SIZE));
        assertFalse(SettingsSync.included("v_AAPL"));
        assertFalse(SettingsSync.included("portfolio_value_usd"));
        assertFalse(SettingsSync.included("fund_update_seen_abc"));
        assertFalse(SettingsSync.included("daily_email_last_sent_day"));
        assertFalse(SettingsSync.included("fcm_token"));
        assertFalse(SettingsSync.included("has.dot"));
    }
}
