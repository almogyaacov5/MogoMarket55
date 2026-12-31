package com.mogomarket.app;

import android.content.SharedPreferences;

/**
 * The page the app opens on. The old setting holds a resource id, a number that can point at
 * another page after an update that adds screens, so the page's name is kept next to it.
 */
final class StartPage {

    static final String KEY_NAME = "start_page_name";
    static final String[] NAMES = {"chart", "portfolio", "watchlist", "trades", "simulator",
            "settings"};
    private static final int[] IDS = {R.id.nav_chart, R.id.nav_portfolio, R.id.nav_stocks,
            R.id.nav_closed_trades, R.id.nav_simulator, R.id.nav_settings};
    /** The same pages' numbers in 1.7.10, the last version that saved only the number. */
    private static final int[] OLD_IDS = {0x7f0901f7, 0x7f0901fe, 0x7f090204,
            0x7f0901f9, 0x7f090202, 0x7f090200};

    private StartPage() {}

    static int read(SharedPreferences prefs) {
        String name = prefs.getString(KEY_NAME, null);
        if (name == null) {
            if (!prefs.contains(MainActivity.KEY_START_PAGE)) return R.id.nav_chart;
            name = nameOfOld(prefs.getInt(MainActivity.KEY_START_PAGE, 0));
            save(prefs, idOf(name));
        }
        return idOf(name);
    }

    static void save(SharedPreferences prefs, int id) {
        prefs.edit().putInt(MainActivity.KEY_START_PAGE, id).putString(KEY_NAME, nameOf(id)).apply();
    }

    static String nameOfOld(int id) {
        for (int i = 0; i < OLD_IDS.length; i++) if (OLD_IDS[i] == id) return NAMES[i];
        return NAMES[0];
    }

    private static String nameOf(int id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i] == id) return NAMES[i];
        return NAMES[0];
    }

    private static int idOf(String name) {
        for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equals(name)) return IDS[i];
        return IDS[0];
    }
}
