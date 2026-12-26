package com.jiayi.shifttracker;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/** Singapore public holidays from MOM. A holiday on a Sunday makes the Monday a holiday too. Pure Java. */
public final class Holidays {
    private static final Map<LocalDate, String> LIST = new HashMap<>();

    private static void add(String date, String name) { LIST.put(LocalDate.parse(date), name); }

    static {
        add("2026-01-01", "New Year's Day");
        add("2026-02-17", "Chinese New Year");
        add("2026-02-18", "Chinese New Year");
        add("2026-03-21", "Hari Raya Puasa");
        add("2026-04-03", "Good Friday");
        add("2026-05-01", "Labour Day");
        add("2026-05-27", "Hari Raya Haji");
        add("2026-05-31", "Vesak Day");
        add("2026-08-09", "National Day");
        add("2026-11-08", "Deepavali");
        add("2026-12-25", "Christmas Day");
        add("2027-01-01", "New Year's Day");
        add("2027-02-06", "Chinese New Year");
        add("2027-02-07", "Chinese New Year");
        add("2027-03-10", "Hari Raya Puasa");
        add("2027-03-26", "Good Friday");
        add("2027-05-01", "Labour Day");
        add("2027-05-17", "Hari Raya Haji");
        add("2027-05-20", "Vesak Day");
        add("2027-08-09", "National Day");
        add("2027-10-28", "Deepavali");
        add("2027-12-25", "Christmas Day");
    }

    /** Holiday name, "<name> (in lieu)" for the Monday after a Sunday holiday, or null. */
    public static String name(LocalDate d) {
        String n = LIST.get(d);
        if (n != null) return n;
        if (d.getDayOfWeek() == DayOfWeek.MONDAY) {
            String sunday = LIST.get(d.minusDays(1));
            if (sunday != null) return sunday + " (in lieu)";
        }
        return null;
    }

    public static boolean is(LocalDate d) { return name(d) != null; }

    public static boolean known(int year) { return year == 2026 || year == 2027; }
}
