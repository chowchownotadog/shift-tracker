package com.jiayi.shifttracker;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Shifts by date, plus dates marked as public holidays by hand. Pure Java. */
public final class Roster {
    public static final class Shift {
        public final LocalDate date;
        public final String type;
        public final boolean ph;
        /** One-off changes: hours worked (0 = normal 12 h) and whether transport is paid. */
        public final double hours;
        public final boolean transport;
        Shift(LocalDate date, String type, boolean ph) { this(date, type, ph, 0, true); }
        Shift(LocalDate date, String type, boolean ph, double hours, boolean transport) {
            this.date = date; this.type = type; this.ph = ph; this.hours = hours; this.transport = transport;
        }
        public boolean work() { return Pay.isWork(type); }
        public boolean special() { return work() && (hours > 0 || !transport); }
        /** DAY 9am to 9pm, NIGHT 9pm to 9am the next morning. A shorter shift ends earlier. */
        public LocalDateTime start() { return date.atTime(Pay.isNight(type) ? LocalTime.of(21, 0) : LocalTime.of(9, 0)); }
        public LocalDateTime end() { return start().plusMinutes(hours > 0 ? Math.round(hours * 60) : 12 * 60); }
        public long cents(Pay pay) { return pay.shiftCents(type, ph, work() ? hours : 0, transport); }
        /** e.g. "9 h · no transport", or "" for a normal shift. */
        public String specialLabel() {
            if (!special()) return "";
            String h = hours > 0 ? Pay.num(hours) + " h" : "";
            return h + (transport ? "" : (h.isEmpty() ? "" : " · ") + "no transport");
        }
    }

    private final Map<LocalDate, String> types;
    private final Set<LocalDate> marked;
    private final Map<LocalDate, String> adjust;

    public Roster(Map<LocalDate, String> types, Set<LocalDate> marked) { this(types, marked, new java.util.HashMap<>()); }

    /** adjust holds one-off changes as "hours|transport", e.g. "9|0" for 9 hours, no transport. */
    public Roster(Map<LocalDate, String> types, Set<LocalDate> marked, Map<LocalDate, String> adjust) {
        this.types = types; this.marked = marked; this.adjust = adjust;
    }

    /** Reads "hours|transport"; bad or missing text means a normal shift. */
    static double[] adjustment(String a) {
        if (a == null) return new double[]{0, 1};
        try {
            String[] p = a.split("\\|");
            double h = Double.parseDouble(p[0]);
            if (!(h > 0 && h <= 24)) h = 0;
            return new double[]{h, p.length > 1 && p[1].equals("0") ? 0 : 1};
        } catch (RuntimeException e) {
            return new double[]{0, 1};
        }
    }

    public boolean isHoliday(LocalDate d) { return marked.contains(d) || Holidays.is(d); }

    public Shift at(LocalDate d) {
        String t = types.get(d);
        if (t == null) return null;
        double[] a = adjustment(adjust.get(d));
        return new Shift(d, t, Pay.isWork(t) && isHoliday(d), a[0], a[1] == 1);
    }

    /** Shifts and leave starting from first to last inclusive, in date order. */
    public List<Shift> between(LocalDate first, LocalDate last) {
        List<Shift> out = new ArrayList<>();
        for (LocalDate d = first; !d.isAfter(last); d = d.plusDays(1)) {
            Shift s = at(d);
            if (s != null) out.add(s);
        }
        return out;
    }

    public Shift current(LocalDateTime now) {
        for (LocalDate d = now.toLocalDate().minusDays(1); !d.isAfter(now.toLocalDate()); d = d.plusDays(1)) {
            Shift s = at(d);
            if (s != null && s.work() && !now.isBefore(s.start()) && now.isBefore(s.end())) return s;
        }
        return null;
    }

    public Shift next(LocalDateTime now) {
        for (LocalDate d = now.toLocalDate(); d.isBefore(now.toLocalDate().plusDays(62)); d = d.plusDays(1)) {
            Shift s = at(d);
            if (s != null && s.work() && s.start().isAfter(now)) return s;
        }
        return null;
    }

    public Shift lastEnded(LocalDateTime now) {
        for (LocalDate d = now.toLocalDate(); d.isAfter(now.toLocalDate().minusDays(120)); d = d.minusDays(1)) {
            Shift s = at(d);
            if (s != null && s.work() && !s.end().isAfter(now)) return s;
        }
        return null;
    }

    /** Pay for shifts in the cycle holding day that have ended by now. */
    public long earnedCents(Pay pay, LocalDate day, LocalDateTime now) {
        long sum = 0;
        for (Shift s : between(Pay.cycleStart(day), Pay.cycleEnd(day))) {
            if (s.work() && !s.end().isAfter(now)) sum += s.cents(pay);
        }
        return sum;
    }

    /** Earliest date with a shift or leave, or null when there are none. */
    public LocalDate first() {
        LocalDate f = null;
        for (LocalDate d : types.keySet()) if (f == null || d.isBefore(f)) f = d;
        return f;
    }

    /** Totals for one cycle, counting only shifts that have ended by now. */
    public static final class Summary {
        public LocalDate start;
        public long shiftCents;
        public int done, ot, ph, leave, upcoming;
    }

    public Summary summary(Pay pay, LocalDate day, LocalDateTime now) {
        Summary m = new Summary();
        m.start = Pay.cycleStart(day);
        for (Shift s : between(Pay.cycleStart(day), Pay.cycleEnd(day))) {
            if (!s.work()) { m.leave++; continue; }
            if (s.end().isAfter(now)) { m.upcoming++; continue; }
            m.done++;
            m.shiftCents += s.cents(pay);
            if (Pay.isOt(s.type)) m.ot++;
            if (s.ph) m.ph++;
        }
        return m;
    }

    /** Pay for every shift in the cycle holding day, done or not. */
    public long scheduledCents(Pay pay, LocalDate day) {
        long sum = 0;
        for (Shift s : between(Pay.cycleStart(day), Pay.cycleEnd(day))) if (s.work()) sum += s.cents(pay);
        return sum;
    }

    /** Where a cycle's shift pay comes from, for checking against a payslip. Every shift in the cycle counts. */
    public static final class Parts {
        public static final String[] NAMES = {"Transport allowance", "Meal allowance", "Day allowance",
                "Night allowance", "Extra meal (OT)", "OT pay", "Holiday pay (normal shifts on PH)"};
        public static final int TRANSPORT = 0, MEAL = 1, DAY = 2, NIGHT = 3, OT_EXTRA = 4, OT_PAY = 5, PH_PAY = 6;
        public final long[] cents = new long[7];
        public final int[] count = new int[7];
        public long basic, telephone;
        public int shifts, upcoming;

        /** Shift allowances only. */
        public long shiftAllowances() { return cents[TRANSPORT] + cents[MEAL] + cents[DAY] + cents[NIGHT] + cents[OT_EXTRA]; }
        /** All allowances, as on a payslip: shift allowances + telephone. */
        public long allowances() { return shiftAllowances() + telephone; }
        public long otAndPh() { return cents[OT_PAY] + cents[PH_PAY]; }
        public long shiftTotal() { return shiftAllowances() + otAndPh(); }
        public long gross() { return basic + telephone + shiftTotal(); }

        private void add(int i, long c) { if (c != 0) { cents[i] += c; count[i]++; } }
    }

    public Parts parts(Pay pay, LocalDate day, LocalDateTime now) {
        Parts m = new Parts();
        m.basic = pay.basicCents();
        m.telephone = Pay.TELEPHONE_CENTS;
        for (Shift s : between(Pay.cycleStart(day), Pay.cycleEnd(day))) {
            if (!s.work()) continue;
            m.shifts++;
            if (s.end().isAfter(now)) m.upcoming++;
            long[] z = pay.parts(s.type, s.ph, s.hours, s.transport);
            m.add(Parts.TRANSPORT, z[0]);
            m.add(Pay.isNight(s.type) ? Parts.NIGHT : Parts.DAY, z[1]);
            m.add(Parts.MEAL, z[2]);
            m.add(Parts.OT_EXTRA, z[3]);
            m.add(Pay.isOt(s.type) ? Parts.OT_PAY : Parts.PH_PAY, z[4]);
        }
        return m;
    }
}
