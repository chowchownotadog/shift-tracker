import com.jiayi.shifttracker.Holidays;
import com.jiayi.shifttracker.Pay;
import com.jiayi.shifttracker.Roster;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Run: javac -d out app/src/main/java/com/jiayi/shifttracker/{Pay,Holidays,Roster}.java test/PayTest.java && java -cp out PayTest */
public class PayTest {
    static int n;
    static void eq(Object want, Object got) {
        n++;
        if (!String.valueOf(want).equals(String.valueOf(got))) throw new AssertionError("check " + n + ": want " + want + " got " + got);
    }
    public static void main(String[] a) {
        Pay pay = new Pay(Pay.DEFAULTS);
        String[][] table = {
            {"DAY", "$70.00", "$321.76"}, {"NIGHT", "$110.00", "$361.76"},
            {"REST OT DAY", "$326.76", "$578.52"}, {"REST OT NIGHT", "$366.76", "$618.52"},
            {"OFF OT DAY", "$263.82", "$515.58"}, {"OFF OT NIGHT", "$303.82", "$555.58"}};
        for (String[] r : table) {
            eq(r[1], Pay.money(pay.shiftCents(r[0], false)));
            eq(r[2], Pay.money(pay.shiftCents(r[0], true)));
        }
        eq("$0.00", Pay.money(pay.shiftCents("AL", true)));
        eq("$0.00", Pay.money(pay.shiftCents("MC", false)));
        eq("3.5", Pay.num(pay.multiplier("OFF OT DAY", true).doubleValue()));
        eq("4", Pay.num(pay.multiplier("REST OT NIGHT", true).doubleValue()));
        eq("$2000.00", Pay.money(pay.basicCents()));
        eq("$1234.56", Pay.money(123456));

        // Holidays from MOM. Sunday holiday is PH; the Monday after pays normal
        eq(true, Holidays.is(LocalDate.of(2027, 2, 7)));    // CNY, Sunday
        eq(false, Holidays.is(LocalDate.of(2027, 2, 8)));   // Monday after: normal
        eq(true, Holidays.is(LocalDate.of(2026, 5, 31)));   // Vesak, Sunday
        eq(false, Holidays.is(LocalDate.of(2026, 6, 1)));
        eq(false, Holidays.is(LocalDate.of(2026, 11, 9)));
        eq(true, Holidays.is(LocalDate.of(2027, 10, 28)));
        eq(false, Holidays.is(LocalDate.of(2027, 5, 3)));   // Labour Day is a Saturday: no Monday
        eq(true, Holidays.is(LocalDate.of(2026, 8, 9)));
        eq(false, Holidays.is(LocalDate.of(2026, 8, 10)));
        eq(false, Holidays.is(LocalDate.of(2026, 12, 24)));

        // Cycle and payday
        eq("2026-12-16", Pay.cycleStart(LocalDate.of(2026, 12, 16)));
        eq("2026-11-16", Pay.cycleStart(LocalDate.of(2026, 12, 15)));
        eq("2027-01-15", Pay.cycleEnd(LocalDate.of(2026, 12, 26)));
        eq("DEC 16 – JAN 15", Pay.cycleLabel(LocalDate.of(2026, 12, 26)));
        eq("2027-01-27", Pay.cyclePayday(LocalDate.of(2026, 12, 26)));
        eq(1, Pay.daysToPayday(LocalDate.of(2026, 12, 26)));
        eq(0, Pay.daysToPayday(LocalDate.of(2026, 12, 27)));
        eq(30, Pay.daysToPayday(LocalDate.of(2026, 12, 28)));

        // Night shift starting the 15th belongs to the earlier cycle, counted once it ends at 9am on the 16th
        Map<LocalDate, String> m = new HashMap<>();
        Set<LocalDate> ph = new HashSet<>();
        m.put(LocalDate.of(2027, 1, 15), "NIGHT");
        m.put(LocalDate.of(2027, 1, 16), "DAY");
        m.put(LocalDate.of(2027, 1, 1), "OFF OT DAY");   // New Year: 3.5x
        m.put(LocalDate.of(2027, 1, 2), "AL");
        m.put(LocalDate.of(2027, 1, 3), "DAY");
        ph.add(LocalDate.of(2027, 1, 3));                 // marked by hand
        Roster r = new Roster(m, ph);
        LocalDate dec = LocalDate.of(2026, 12, 20);
        eq("$0.00", Pay.money(r.earnedCents(pay, dec, LocalDateTime.of(2027, 1, 1, 20, 59))));
        eq("$515.58", Pay.money(r.earnedCents(pay, dec, LocalDateTime.of(2027, 1, 1, 21, 0))));
        eq("$837.34", Pay.money(r.earnedCents(pay, dec, LocalDateTime.of(2027, 1, 16, 8, 59))));
        eq("$947.34", Pay.money(r.earnedCents(pay, dec, LocalDateTime.of(2027, 1, 16, 9, 0))));
        eq("$0.00", Pay.money(r.earnedCents(pay, LocalDate.of(2027, 1, 16), LocalDateTime.of(2027, 1, 16, 9, 0))));
        eq("$947.34", Pay.money(r.scheduledCents(pay, dec)));
        eq("NIGHT", r.current(LocalDateTime.of(2027, 1, 16, 3, 0)).type);
        eq("DAY", r.next(LocalDateTime.of(2027, 1, 16, 3, 0)).type);
        eq(null, r.current(LocalDateTime.of(2027, 1, 2, 12, 0)));
        eq("2027-01-01", r.lastEnded(LocalDateTime.of(2027, 1, 3, 8, 0)).date);
                // Past cycle summary: Dec 16 2026 - Jan 15 2027
        {
            Map<LocalDate, String> tt = new HashMap<>();
            tt.put(LocalDate.of(2026, 12, 15), "DAY");          // previous cycle
            tt.put(LocalDate.of(2026, 12, 16), "DAY");          // 70.00
            tt.put(LocalDate.of(2026, 12, 25), "OFF OT DAY");   // Christmas PH: 515.58
            tt.put(LocalDate.of(2026, 12, 26), "AL");
            tt.put(LocalDate.of(2027, 1, 1), "REST OT NIGHT");  // New Year PH: 618.52
            tt.put(LocalDate.of(2027, 1, 15), "NIGHT");         // starts 15th, ends 16th 9am: 110.00
            Roster rr = new Roster(tt, new HashSet<>());
            eq("2026-12-15", rr.first());
            Roster.Summary sm = rr.summary(pay, LocalDate.of(2027, 1, 3), LocalDateTime.of(2027, 1, 20, 0, 0));
            eq("2026-12-16", sm.start);
            eq("$1314.10", Pay.money(sm.shiftCents));
            eq(4, sm.done); eq(2, sm.ot); eq(2, sm.ph); eq(1, sm.leave); eq(0, sm.upcoming);
            eq("$3314.10", Pay.money(pay.basicCents() + sm.shiftCents));
            // Mid-cycle: night of the 15th not ended yet at 8am on the 16th
            Roster.Summary m2 = rr.summary(pay, LocalDate.of(2027, 1, 3), LocalDateTime.of(2027, 1, 16, 8, 0));
            eq(3, m2.done); eq(1, m2.upcoming); eq("$1204.10", Pay.money(m2.shiftCents));
            eq(null, new Roster(new HashMap<>(), new HashSet<>()).first());
        }
        System.out.println(n + " checks passed");
    }
}
