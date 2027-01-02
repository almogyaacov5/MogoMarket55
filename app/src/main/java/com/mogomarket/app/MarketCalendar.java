package com.mogomarket.app;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

/**
 * When the US stock market trades. Holidays follow fixed rules, so they are worked out for any
 * year; a one day closure that is announced specially cannot be known here.
 */
final class MarketCalendar {
    static final TimeZone NEW_YORK = TimeZone.getTimeZone("America/New_York");

    enum Phase { OPEN, PRE, AFTER, CLOSED }

    static final class State {
        final Phase phase;
        /** The next regular opening; 0 while open. */
        final long nextOpen;
        /** Why a weekday is closed, or null. */
        final String holiday;
        /** Today's closing time when it is earlier than usual, otherwise 0. */
        final long earlyClose;

        State(Phase phase, long nextOpen, String holiday, long earlyClose) {
            this.phase = phase;
            this.nextOpen = nextOpen;
            this.holiday = holiday;
            this.earlyClose = earlyClose;
        }
    }

    private MarketCalendar() { }

    static State at(long now) {
        Calendar day = new GregorianCalendar(NEW_YORK);
        day.setTimeInMillis(now);
        String holiday = holiday(day);
        if (isTradingDay(day)) {
            boolean early = closesEarly(day);
            long open = time(day, 9, 30);
            long close = time(day, early ? 13 : 16, 0);
            long earlyClose = early ? close : 0;
            if (now >= open && now < close) return new State(Phase.OPEN, 0, null, earlyClose);
            if (now >= time(day, 4, 0) && now < open) {
                return new State(Phase.PRE, open, null, earlyClose);
            }
            if (now >= close && now < time(day, early ? 17 : 20, 0)) {
                return new State(Phase.AFTER, nextOpen(now), null, earlyClose);
            }
        }
        // A long weekend is named after its holiday also on the Saturday and Sunday around it.
        Calendar probe = (Calendar) day.clone();
        for (int i = 0; holiday == null && i < 4; i++) {
            if (isTradingDay(probe) && now < time(probe, 9, 30)) break;
            probe.add(Calendar.DAY_OF_MONTH, 1);
            holiday = holiday(probe);
        }
        return new State(Phase.CLOSED, nextOpen(now), holiday, 0);
    }

    static long nextOpen(long now) {
        Calendar day = new GregorianCalendar(NEW_YORK);
        day.setTimeInMillis(now);
        for (int i = 0; i < 15; i++) {
            if (isTradingDay(day) && time(day, 9, 30) > now) return time(day, 9, 30);
            day.add(Calendar.DAY_OF_MONTH, 1);
        }
        return 0;
    }

    private static long time(Calendar day, int hour, int minute) {
        Calendar c = (Calendar) day.clone();
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** True when the market trades on the calendar date shown by {@code local}. */
    static boolean isSessionDate(Calendar local) {
        Calendar session = new GregorianCalendar(NEW_YORK);
        session.clear();
        session.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH),
                local.get(Calendar.DAY_OF_MONTH), 12, 0);
        return isTradingDay(session);
    }

    static boolean isTradingDay(Calendar day) {
        int week = day.get(Calendar.DAY_OF_WEEK);
        return week != Calendar.SATURDAY && week != Calendar.SUNDAY && holiday(day) == null;
    }

    /** The day before Independence Day, the day after Thanksgiving and Christmas Eve. */
    static boolean closesEarly(Calendar day) {
        if (!isTradingDay(day)) return false;
        int month = day.get(Calendar.MONTH), date = day.get(Calendar.DAY_OF_MONTH);
        int week = day.get(Calendar.DAY_OF_WEEK);
        if (month == Calendar.JULY && date == 3) return true;
        if (month == Calendar.DECEMBER && date == 24) return true;
        return month == Calendar.NOVEMBER && week == Calendar.FRIDAY && date >= 23 && date <= 29;
    }

    /** The holiday that closes the market on this weekday, or null. */
    static String holiday(Calendar day) {
        int year = day.get(Calendar.YEAR), month = day.get(Calendar.MONTH);
        int date = day.get(Calendar.DAY_OF_MONTH), week = day.get(Calendar.DAY_OF_WEEK);
        if (week == Calendar.SATURDAY || week == Calendar.SUNDAY) return null;
        boolean monday = week == Calendar.MONDAY;
        // A New Year's Day on Saturday is not moved into the year before.
        if (month == Calendar.JANUARY && (date == 1 || date == 2 && monday)) return "New Year's Day";
        if (month == Calendar.JANUARY && monday && date >= 15 && date <= 21) {
            return "Martin Luther King Day";
        }
        if (month == Calendar.FEBRUARY && monday && date >= 15 && date <= 21) {
            return "Presidents' Day";
        }
        if (month == Calendar.MAY && monday && date >= 25) return "Memorial Day";
        if (year >= 2022 && observed(day, Calendar.JUNE, 19)) return "Juneteenth";
        if (observed(day, Calendar.JULY, 4)) return "Independence Day";
        if (month == Calendar.SEPTEMBER && monday && date <= 7) return "Labor Day";
        if (month == Calendar.NOVEMBER && week == Calendar.THURSDAY && date >= 22 && date <= 28) {
            return "Thanksgiving";
        }
        if (observed(day, Calendar.DECEMBER, 25)) return "Christmas";
        Calendar sunday = easter(year);
        sunday.add(Calendar.DAY_OF_MONTH, -2);
        if (month == sunday.get(Calendar.MONTH) && date == sunday.get(Calendar.DAY_OF_MONTH)) {
            return "Good Friday";
        }
        return null;
    }

    /** The date itself, the Friday before it or the Monday after it. */
    private static boolean observed(Calendar day, int month, int date) {
        if (day.get(Calendar.MONTH) != month) return false;
        int d = day.get(Calendar.DAY_OF_MONTH), week = day.get(Calendar.DAY_OF_WEEK);
        return d == date || week == Calendar.FRIDAY && d == date - 1
                || week == Calendar.MONDAY && d == date + 1;
    }

    static Calendar easter(int year) {
        int a = year % 19, b = year / 100, c = year % 100, d = b / 4, e = b % 4;
        int f = (b + 8) / 25, g = (b - f + 1) / 3, h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31, date = (h + l - 7 * m + 114) % 31 + 1;
        Calendar result = new GregorianCalendar(NEW_YORK);
        result.clear();
        result.set(year, month - 1, date, 12, 0);
        return result;
    }
}
