package com.jiayi.shifttracker;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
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
        Map<LocalDate, String> adjust = new HashMap<>();
        for (Map.Entry<String, ?> e : p(c).getAll().entrySet()) {
            try {
                String v = String.valueOf(e.getValue());
                if (e.getKey().startsWith("s:") && (Pay.isWork(v) || Pay.isLeave(v))) {
                    types.put(LocalDate.parse(e.getKey().substring(2)), v);
                } else if (e.getKey().startsWith("adj:")) {
                    adjust.put(LocalDate.parse(e.getKey().substring(4)), v);
                } else if (e.getKey().startsWith("ph:")) {
                    marked.add(LocalDate.parse(e.getKey().substring(3)));
                }
            } catch (RuntimeException ignored) {
                // Skip a damaged entry.
            }
        }
        return new Roster(types, marked, adjust);
    }

    /** type null or "OFF" clears the day. */
    static void setShifts(Context c, Map<LocalDate, String> days) {
        SharedPreferences.Editor e = p(c).edit();
        for (Map.Entry<LocalDate, String> d : days.entrySet()) {
            String t = d.getValue();
            e.remove("adj:" + d.getKey());   // a new shift type starts as a normal shift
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

    /** One-off change for a day: hours (0 = normal) and whether transport is paid. */
    static void adjust(Context c, LocalDate d, double hours, boolean transport) {
        if (hours <= 0 && transport) p(c).edit().remove("adj:" + d).apply();
        else p(c).edit().putString("adj:" + d, Pay.num(Math.max(0, hours)) + "|" + (transport ? 1 : 0)).apply();
    }

    static boolean marked(Context c, LocalDate d) { return p(c).getBoolean("ph:" + d, false); }

    static void mark(Context c, LocalDate d, boolean on) {
        if (on) p(c).edit().putBoolean("ph:" + d, true).apply();
        else p(c).edit().remove("ph:" + d).remove("phn:" + d).apply();
    }

    /** Name you gave a holiday you added, or null. */
    static String markedName(Context c, LocalDate d) { return p(c).getString("phn:" + d, null); }

    static void addHoliday(Context c, LocalDate d, String name) {
        SharedPreferences.Editor e = p(c).edit().putBoolean("ph:" + d, true);
        if (name == null || name.trim().isEmpty()) e.remove("phn:" + d);
        else e.putString("phn:" + d, name.trim());
        e.apply();
    }

    /** Dates you marked as public holidays in a year, in order. */
    static List<LocalDate> marks(Context c, int year) {
        List<LocalDate> out = new ArrayList<>();
        for (String k : p(c).getAll().keySet()) {
            if (!k.startsWith("ph:")) continue;
            try {
                LocalDate d = LocalDate.parse(k.substring(3));
                if (d.getYear() == year) out.add(d);
            } catch (RuntimeException ignored) {
                // Skip a damaged entry.
            }
        }
        Collections.sort(out);
        return out;
    }

    // ---- Payslips ----------------------------------------------------------
    /** Payslip lines you can type in. Gross is the one that must be filled. */
    static final String[] SLIP = {"gross", "basic", "allow", "ot"};
    static final String[] SLIP_NAMES = {"Gross pay", "Basic salary", "Allowances", "OT & holiday pay"};

    /** What your payslip says for the cycle starting cs, in cents, or -1 if not entered. */
    static long slip(Context c, LocalDate cs, int line) {
        try {
            return Long.parseLong(p(c).getString("slip:" + cs + ":" + SLIP[line], "-1"));
        } catch (RuntimeException e) {
            return -1;
        }
    }

    static void slip(Context c, LocalDate cs, long[] cents) {
        SharedPreferences.Editor e = p(c).edit();
        for (int i = 0; i < SLIP.length; i++) {
            if (cents == null || cents[i] < 0) e.remove("slip:" + cs + ":" + SLIP[i]);
            else e.putString("slip:" + cs + ":" + SLIP[i], String.valueOf(cents[i]));
        }
        e.apply();
    }

    // ---- Backup ------------------------------------------------------------
    /** Everything saved, as JSON text. */
    static String backup(Context c) throws JSONException {
        JSONObject all = new JSONObject();
        int shifts = 0;
        for (Map.Entry<String, ?> e : p(c).getAll().entrySet()) {
            Object v = e.getValue();
            JSONObject x = new JSONObject();
            if (v instanceof Boolean) x.put("t", "b");
            else if (v instanceof Integer) x.put("t", "i");
            else if (v instanceof Long) x.put("t", "l");
            else if (v instanceof Float) x.put("t", "f");
            else if (v instanceof String) x.put("t", "s");
            else continue;
            x.put("v", v);
            all.put(e.getKey(), x);
            if (e.getKey().startsWith("s:")) shifts++;
        }
        JSONObject root = new JSONObject();
        root.put("app", "shift-tracker");
        root.put("format", 1);
        root.put("saved", java.time.LocalDateTime.now().toString());
        root.put("shifts", shifts);
        root.put("data", all);
        return root.toString(1);
    }

    /** Number of shifts in a backup, or -1 if it isn't one. */
    static int backupShifts(String text) {
        try {
            JSONObject root = new JSONObject(text);
            if (!"shift-tracker".equals(root.optString("app")) || root.optJSONObject("data") == null) return -1;
            return root.optInt("shifts", 0);
        } catch (JSONException e) {
            return -1;
        }
    }

    /** Replaces everything saved with the backup. */
    static void restore(Context c, String text) throws JSONException {
        JSONObject data = new JSONObject(text).getJSONObject("data");
        SharedPreferences.Editor e = p(c).edit().clear();
        Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            JSONObject x = data.getJSONObject(k);
            switch (x.getString("t")) {
                case "b": e.putBoolean(k, x.getBoolean("v")); break;
                case "i": e.putInt(k, x.getInt("v")); break;
                case "l": e.putLong(k, x.getLong("v")); break;
                case "f": e.putFloat(k, (float) x.getDouble("v")); break;
                case "s": e.putString(k, x.getString("v")); break;
                default: break;
            }
        }
        e.commit();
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
