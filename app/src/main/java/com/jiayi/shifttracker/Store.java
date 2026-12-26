package com.jiayi.shifttracker;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Everything the app saves, on the phone only. */
final class Store {
    static SharedPreferences p(Context c) { return c.getSharedPreferences("tracker", Context.MODE_PRIVATE); }

    // ---- Shifts ------------------------------------------------------------
    static Roster roster(Context c) {
        Map<LocalDate, String> types = new HashMap<>();
        Set<LocalDate> marked = new HashSet<>();
        for (Map.Entry<String, ?> e : p(c).getAll().entrySet()) {
            try {
                String v = String.valueOf(e.getValue());
                if (e.getKey().startsWith("s:") && (Pay.isWork(v) || Pay.isLeave(v))) {
                    types.put(LocalDate.parse(e.getKey().substring(2)), v);
                } else if (e.getKey().startsWith("ph:")) {
                    marked.add(LocalDate.parse(e.getKey().substring(3)));
                }
            } catch (RuntimeException ignored) {
                // Skip a damaged entry.
            }
        }
        return new Roster(types, marked);
    }

    /** type null or "OFF" clears the day. */
    static void setShifts(Context c, Map<LocalDate, String> days) {
        SharedPreferences.Editor e = p(c).edit();
        for (Map.Entry<LocalDate, String> d : days.entrySet()) {
            String t = d.getValue();
            if (t == null || t.equals("OFF")) e.remove("s:" + d.getKey());
            else e.putString("s:" + d.getKey(), t);
        }
        e.apply();
    }

    static void setShift(Context c, LocalDate d, String type) {
        Map<LocalDate, String> one = new HashMap<>();
        one.put(d, type);
        setShifts(c, one);
    }

    static boolean marked(Context c, LocalDate d) { return p(c).getBoolean("ph:" + d, false); }

    static void mark(Context c, LocalDate d, boolean on) {
        if (on) p(c).edit().putBoolean("ph:" + d, true).apply();
        else p(c).edit().remove("ph:" + d).apply();
    }

    // ---- Rates -------------------------------------------------------------
    static double[] rates(Context c) {
        double[] r = Pay.DEFAULTS.clone();
        for (int i = 0; i < r.length; i++) {
            try {
                double v = Double.parseDouble(p(c).getString("rate" + i, String.valueOf(Pay.DEFAULTS[i])));
                if (v >= 0 && !Double.isInfinite(v) && !Double.isNaN(v)) r[i] = v;
            } catch (RuntimeException ignored) {
                // Keep the default if the saved value is damaged.
            }
        }
        return r;
    }

    static void rates(Context c, double[] r) {
        SharedPreferences.Editor e = p(c).edit();
        for (int i = 0; i < r.length; i++) e.putString("rate" + i, Pay.num(r[i]));
        e.apply();
    }

    static Pay pay(Context c) { return new Pay(rates(c)); }

    // ---- Colours -----------------------------------------------------------
    static final String[] KINDS = {"DAY", "NIGHT", "REST OT", "OFF OT", "AL", "MC"};
    static final int[] KIND_COLOURS = {0xFFFDE68A, 0xFF93C5FD, 0xFFFDBA74, 0xFFC4B5FD, 0xFF86EFAC, 0xFFFCA5A5};

    static int kind(String type) {
        if (type.startsWith("REST OT")) return 2;
        if (type.startsWith("OFF OT")) return 3;
        if (type.equals("AL")) return 4;
        if (type.equals("MC")) return 5;
        return type.equals("NIGHT") ? 1 : 0;
    }

    static int colour(Context c, String type) {
        int k = kind(type);
        return p(c).getInt("colour" + k, KIND_COLOURS[k]);
    }

    static int kindColour(Context c, int k) { return p(c).getInt("colour" + k, KIND_COLOURS[k]); }

    static void kindColour(Context c, int k, int colour) { p(c).edit().putInt("colour" + k, colour).apply(); }

    /** Black or white text, whichever reads better on the colour. */
    static int textOn(int colour) {
        int light = (299 * ((colour >> 16) & 255) + 587 * ((colour >> 8) & 255) + 114 * (colour & 255)) / 1000;
        return light > 150 ? 0xFF111827 : 0xFFFFFFFF;
    }

    // ---- Widget ------------------------------------------------------------
    static final String[] SECTIONS = {"Current shift and countdown", "Cycle gross", "Last shift earned",
            "Days to payday", "Next 7 days", "Refresh button", "Last updated time"};
    static final String[] THEMES = {"Light", "Dark", "See-through"};
    static final String[] SIZES = {"Small", "Normal", "Large"};

    static boolean section(Context c, int i) { return p(c).getBoolean("section" + i, true); }
    static int theme(Context c) { return p(c).getInt("theme", 0); }
    static int accent(Context c) { return p(c).getInt("accent", 0xFF0F766E); }
    static int size(Context c) { return p(c).getInt("size", 1); }

    // ---- Notifications -----------------------------------------------------
    static final String[] NOTES = {"Shift completed", "Payday", "Pay period ended", "No alarm before a day shift"};

    static boolean note(Context c, int i) { return p(c).getBoolean("note" + i, true); }

    /** Minutes after midnight for the alarm check, default 12:30am. */
    static int alarmCheck(Context c) { return p(c).getInt("alarmCheck", 30); }
}
