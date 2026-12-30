package com.jiayi.shifttracker;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pay rules. Pure Java, money in cents. */
public final class Pay {
    public static final String[] RATE_NAMES = {"Basic salary per month", "Hourly basic rate", "OT hours per OT shift",
            "Transport allowance per shift", "Meal allowance per shift", "Day allowance per shift",
            "Night allowance per shift", "Extra meal on OT shifts", "Rest day OT multiplier", "Off day OT multiplier"};
    public static final double[] DEFAULTS = {2000, 10.49, 12, 25, 5, 40, 80, 5, 2.0, 1.5};
    static final int BASIC = 0, HOURLY = 1, OT_HOURS = 2, TRANSPORT = 3, MEAL = 4, DAY = 5, NIGHT = 6,
            OT_EXTRA = 7, REST_X = 8, OFF_X = 9;

    /** Telephone allowance, a fixed $20 once per pay cycle. */
    public static final long TELEPHONE_CENTS = 2000;

    /** A shift shorter than this many hours doesn't get the day/night allowance. */
    public static final double FULL_SHIFT_HOURS = 12;

    /** Public holiday adds this to the multiplier. */
    public static final BigDecimal PH_ADD = BigDecimal.valueOf(2);

    public static final String[] TYPES = {"DAY", "NIGHT", "REST OT DAY", "REST OT NIGHT", "OFF OT DAY",
            "OFF OT NIGHT", "AL", "MC"};
    public static final String[] WORK_TYPES = {"DAY", "NIGHT", "REST OT DAY", "REST OT NIGHT", "OFF OT DAY",
            "OFF OT NIGHT"};

    private final double[] r;

    public Pay(double[] rates) { r = rates.clone(); }

    public double rate(int i) { return r[i]; }

    public long basicCents() { return cents(BigDecimal.valueOf(r[BASIC])); }

    /** Paid every cycle whatever the shifts: basic salary + telephone allowance. */
    public long fixedCents() { return basicCents() + TELEPHONE_CENTS; }

    /** One-off shift shorter than a full 12 hours (0 = normal full shift). */
    public static boolean shortShift(double hours) { return hours > 0 && hours < FULL_SHIFT_HOURS; }

    public static boolean isLeave(String t) { return "AL".equals(t) || "MC".equals(t); }

    public static boolean isWork(String t) {
        for (String w : WORK_TYPES) if (w.equals(t)) return true;
        return false;
    }

    public static boolean isNight(String t) { return t != null && t.endsWith("NIGHT"); }

    public static boolean isOt(String t) { return t != null && (t.startsWith("REST OT") || t.startsWith("OFF OT")); }

    /** OT multiplier before any public holiday add-on, 0 for a normal shift. */
    public BigDecimal baseMultiplier(String t) {
        if (t.startsWith("REST OT")) return BigDecimal.valueOf(r[REST_X]);
        if (t.startsWith("OFF OT")) return BigDecimal.valueOf(r[OFF_X]);
        return BigDecimal.ZERO;
    }

    public BigDecimal multiplier(String t, boolean ph) {
        BigDecimal m = baseMultiplier(t);
        return ph ? m.add(PH_ADD) : m;
    }

    private static long cents(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
    }

    /** Hours paid on a normal shift: OT hours per OT shift, from the Rates page. */
    public double hours() { return r[OT_HOURS]; }

    /** Transport, day/night allowance, meal, OT extra, hours pay (OT or holiday). In cents. */
    public long[] parts(String t, boolean ph) { return parts(t, ph, 0, true); }

    /** Same, for a one-off shift: hours worked (0 = normal) and whether transport is paid. */
    public long[] parts(String t, boolean ph, double hours, boolean transport) {
        long[] z = new long[5];
        if (!isWork(t)) return z;
        double h = hours > 0 ? hours : r[OT_HOURS];
        if (transport) z[0] = cents(BigDecimal.valueOf(r[TRANSPORT]));
        if (!shortShift(hours)) z[1] = cents(BigDecimal.valueOf(isNight(t) ? r[NIGHT] : r[DAY]));
        z[2] = cents(BigDecimal.valueOf(r[MEAL]));
        if (isOt(t)) z[3] = cents(BigDecimal.valueOf(r[OT_EXTRA]));
        z[4] = cents(BigDecimal.valueOf(h).multiply(BigDecimal.valueOf(r[HOURLY])).multiply(multiplier(t, ph)));
        return z;
    }

    public long shiftCents(String t, boolean ph) { return shiftCents(t, ph, 0, true); }

    public long shiftCents(String t, boolean ph, double hours, boolean transport) {
        long sum = 0;
        for (long v : parts(t, ph, hours, transport)) sum += v;
        return sum;
    }

    /** Rows of label, normal, public holiday. Last row is the total. Empty for leave. */
    public List<String[]> rows(String t) { return rows(t, 0, true); }

    public List<String[]> rows(String t, double hours, boolean transport) {
        List<String[]> out = new ArrayList<>();
        if (!isWork(t)) return out;
        long[] n = parts(t, false, hours, transport), p = parts(t, true, hours, transport);
        String[] names = {"Transport allowance", isNight(t) ? "Night allowance" : "Day allowance", "Meal allowance",
                "Extra meal (OT)", isOt(t) ? "OT pay" : "Holiday pay"};
        for (int i = 0; i < 5; i++) {
            if (i == 3 && !isOt(t)) continue;
            if (i == 0 && !transport) { out.add(new String[]{names[0], "not paid", "not paid"}); continue; }
            if (i == 1 && shortShift(hours)) { out.add(new String[]{names[1], "not paid", "not paid"}); continue; }
            out.add(new String[]{names[i], n[i] == 0 ? "–" : money(n[i]), p[i] == 0 ? "–" : money(p[i])});
        }
        out.add(new String[]{"Total", money(shiftCents(t, false, hours, transport)), money(shiftCents(t, true, hours, transport))});
        return out;
    }

    /** One line showing the hours maths. */
    public String note(String t) { return note(t, 0); }

    public String note(String t, double hours) {
        String base = num(hours > 0 ? hours : r[OT_HOURS]) + " h × " + money(cents(BigDecimal.valueOf(r[HOURLY]))) + " × ";
        BigDecimal m = baseMultiplier(t);
        if (m.signum() > 0) {
            return "OT pay = " + base + num(m.doubleValue()) + ". On a public holiday " + base
                    + num(m.add(PH_ADD).doubleValue()) + " (" + num(m.doubleValue()) + " + 2). Allowances are never multiplied.";
        }
        return "Normal shift: allowances only. On a public holiday add " + base + "2.";
    }

    public static String num(double v) { return BigDecimal.valueOf(v).stripTrailingZeros().toPlainString(); }

    /** Amount typed by you ("1234.56", "$1,234.5") in cents, or -1 if it isn't a valid amount. */
    public static long parseCents(String text) {
        if (text == null) return -1;
        String t = text.trim().replace("$", "").replace(",", "").replace(" ", "");
        if (t.isEmpty()) return -1;
        try {
            BigDecimal v = new BigDecimal(t);
            if (v.signum() < 0 || v.stripTrailingZeros().scale() > 2) return -1;
            return v.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** A likely reason for a payslip difference (payslip minus app), or null when nothing fits. */
    public String hint(long diff) {
        if (diff == 0) return null;
        long d = Math.abs(diff);
        String more = diff > 0 ? "more" : "less";
        long phAdd = shiftCents("DAY", true) - shiftCents("DAY", false);
        if (d == phAdd) return "That's exactly the public holiday add-on (" + money(phAdd) + "). Check if a PH day is marked "
                + (diff > 0 ? "missing" : "wrongly") + " in the app.";
        for (String t : WORK_TYPES) {
            if (d == shiftCents(t, false)) return "That's exactly one " + t + " shift (" + money(d) + "). Check for a shift "
                    + (diff > 0 ? "missing from" : "extra in") + " the app.";
            if (d == shiftCents(t, true)) return "That's exactly one " + t + " shift on a public holiday (" + money(d)
                    + "). Check for a shift " + (diff > 0 ? "missing from" : "extra in") + " the app.";
        }
        if (d == TELEPHONE_CENTS) return "That's exactly the telephone allowance (" + money(d) + "). The payslip pays " + more + ".";
        long[] small = {cents(BigDecimal.valueOf(r[TRANSPORT])), cents(BigDecimal.valueOf(r[MEAL])),
                cents(BigDecimal.valueOf(r[OT_EXTRA]))};
        String[] names = {"transport allowance", "meal allowance", "extra OT meal allowance"};
        for (int i = 0; i < small.length; i++) {
            if (small[i] > 0 && d % small[i] == 0 && d / small[i] <= 31) {
                long n = d / small[i];
                return "That's " + n + " × " + names[i] + " (" + money(small[i]) + "). The payslip pays " + more + " of it.";
            }
        }
        return null;
    }

    public static String money(long cents) {
        return (cents < 0 ? "-$" : "$") + BigDecimal.valueOf(Math.abs(cents), 2).toPlainString();
    }

    /** Cycle runs 16th to 15th, by the date a shift starts. */
    public static LocalDate cycleStart(LocalDate d) {
        LocalDate s = d.withDayOfMonth(16);
        return d.getDayOfMonth() >= 16 ? s : s.minusMonths(1);
    }

    public static LocalDate cycleEnd(LocalDate d) { return cycleStart(d).plusMonths(1).withDayOfMonth(15); }

    /** Payday for the cycle holding d: the 27th of the month the cycle ends. */
    public static LocalDate cyclePayday(LocalDate d) { return cycleEnd(d).withDayOfMonth(27); }

    public static String cycleLabel(LocalDate d) {
        DateTimeFormatter f = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
        return (cycleStart(d).format(f) + " – " + cycleEnd(d).format(f)).toUpperCase(Locale.ROOT);
    }

    /** Next payday on or after d: the 27th, or next month's 27th once it has passed. */
    public static LocalDate nextPayday(LocalDate d) {
        LocalDate p = d.withDayOfMonth(27);
        return d.getDayOfMonth() > 27 ? p.plusMonths(1) : p;
    }

    public static long daysToPayday(LocalDate d) { return ChronoUnit.DAYS.between(d, nextPayday(d)); }
}
