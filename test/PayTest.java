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
        // Payslip check: amounts you type, and where a cycle's pay comes from
        eq(123456L, Pay.parseCents("1234.56"));
        eq(123456L, Pay.parseCents(" $1,234.56 "));
        eq(123450L, Pay.parseCents("1234.5"));
        eq(200000L, Pay.parseCents("2000"));
        eq(-1L, Pay.parseCents("12.345"));
        eq(-1L, Pay.parseCents("-5"));
        eq(-1L, Pay.parseCents("abc"));
        eq(-1L, Pay.parseCents(""));
        {
            Map<LocalDate, String> t = new HashMap<>();
            t.put(LocalDate.of(2026, 12, 16), "DAY");          // 70.00
            t.put(LocalDate.of(2026, 12, 17), "NIGHT");        // 110.00
            t.put(LocalDate.of(2026, 12, 25), "DAY");          // Christmas PH: 321.76
            t.put(LocalDate.of(2026, 12, 26), "REST OT NIGHT");// 366.76
            t.put(LocalDate.of(2027, 1, 1), "OFF OT DAY");     // New Year PH: 515.58
            t.put(LocalDate.of(2027, 1, 3), "AL");
            t.put(LocalDate.of(2027, 1, 15), "NIGHT");         // starts on the 15th: this cycle, 110.00
            t.put(LocalDate.of(2027, 1, 16), "DAY");           // next cycle
            Roster ro = new Roster(t, new HashSet<>());
            Roster.Parts pm = ro.parts(pay, LocalDate.of(2026, 12, 20), LocalDateTime.of(2027, 1, 20, 0, 0));
            eq(6, pm.shifts);
            eq(0, pm.upcoming);
            eq("$150.00", Pay.money(pm.cents[Roster.Parts.TRANSPORT]));
            eq(6, pm.count[Roster.Parts.TRANSPORT]);
            eq("$30.00", Pay.money(pm.cents[Roster.Parts.MEAL]));
            eq("$120.00", Pay.money(pm.cents[Roster.Parts.DAY]));
            eq("$240.00", Pay.money(pm.cents[Roster.Parts.NIGHT]));
            eq("$10.00", Pay.money(pm.cents[Roster.Parts.OT_EXTRA]));
            eq("$692.34", Pay.money(pm.cents[Roster.Parts.OT_PAY]));   // 251.76 + 440.58 (12 h x 10.49 x 3.5)
            eq(2, pm.count[Roster.Parts.OT_PAY]);
            eq("$251.76", Pay.money(pm.cents[Roster.Parts.PH_PAY]));
            eq(1, pm.count[Roster.Parts.PH_PAY]);
            eq("$570.00", Pay.money(pm.allowances()));   // 550 shift allowances + 20 telephone
            eq("$550.00", Pay.money(pm.shiftAllowances()));
            eq("$944.10", Pay.money(pm.otAndPh()));
            // The parts add up to the same shift pay as the rest of the app
            eq(Pay.money(ro.scheduledCents(pay, LocalDate.of(2026, 12, 20))), Pay.money(pm.shiftTotal()));
            eq("$1494.10", Pay.money(pm.shiftTotal()));  // 70+110+321.76+366.76+515.58+110
            eq("$3514.10", Pay.money(pm.gross()));      // 2000 + 20 phone + 1494.10
            Roster.Parts mid = ro.parts(pay, LocalDate.of(2026, 12, 20), LocalDateTime.of(2026, 12, 26, 12, 0));
            eq(3, mid.upcoming);
        }
        // Hints for a payslip difference
        eq(null, pay.hint(0));
        eq(true, pay.hint(25176).contains("public holiday add-on"));
        eq(true, pay.hint(-25176).contains("wrongly"));
        eq(true, pay.hint(7000).contains("one DAY shift"));
        eq(true, pay.hint(-36676).contains("REST OT NIGHT shift (") && pay.hint(-36676).contains("extra in"));
        eq(true, pay.hint(55558).contains("OFF OT NIGHT shift on a public holiday"));
        eq(true, pay.hint(-1000).contains("2 × meal allowance") || pay.hint(-1000).contains("2 × OT extra"));
        eq(true, pay.hint(5000).contains("2 × transport allowance"));
        eq(null, pay.hint(1));
        // One-off shift: OFF OT DAY training, 9am to 6pm, 9 OT hours, no transport
        eq("$151.62", Pay.money(pay.shiftCents("OFF OT DAY", false, 9, false)));  // under 12 h: no day allowance. 5 + 5 + 9 x 10.49 x 1.5 (141.615 -> 141.62)
        eq("$176.62", Pay.money(pay.shiftCents("OFF OT DAY", false, 9, true)));   // with transport
        eq("$340.44", Pay.money(pay.shiftCents("OFF OT DAY", true, 9, false)));   // on a PH: 10 + 9 x 10.49 x 3.5 = 330.435 -> 330.44
        eq("$263.82", Pay.money(pay.shiftCents("OFF OT DAY", false, 0, true)));   // 0 hours means normal
        eq("$45.00", Pay.money(pay.shiftCents("DAY", false, 0, false)));          // DAY without transport
        eq("$0.00", Pay.money(pay.shiftCents("AL", false, 9, false)));
        {
            Map<LocalDate, String> t = new HashMap<>(), adj = new HashMap<>();
            LocalDate tr = LocalDate.of(2027, 1, 5);
            t.put(tr, "OFF OT DAY");
            t.put(LocalDate.of(2027, 1, 6), "OFF OT DAY");
            adj.put(tr, "9|0");
            adj.put(LocalDate.of(2027, 1, 6), "junk");                          // damaged: treated as normal
            Roster ro = new Roster(t, new HashSet<>(), adj);
            Roster.Shift s = ro.at(tr);
            eq("2027-01-05T18:00", s.end());                                    // ends 6pm
            eq("$151.62", Pay.money(s.cents(pay)));
            eq("9 h · no transport", s.specialLabel());
            eq("$263.82", Pay.money(ro.at(LocalDate.of(2027, 1, 6)).cents(pay)));
            eq("", ro.at(LocalDate.of(2027, 1, 6)).specialLabel());
            eq(null, ro.current(LocalDateTime.of(2027, 1, 5, 18, 30)));          // done by 6:30pm
            eq("$151.62", Pay.money(ro.earnedCents(pay, tr, LocalDateTime.of(2027, 1, 5, 18, 0))));
            Roster.Parts pp = ro.parts(pay, tr, LocalDateTime.of(2027, 1, 20, 0, 0));
            eq(1, pp.count[Roster.Parts.TRANSPORT]);                            // only the normal shift
            eq("$25.00", Pay.money(pp.cents[Roster.Parts.TRANSPORT]));
            eq("$330.44", Pay.money(pp.cents[Roster.Parts.OT_PAY]));             // 141.62 + 188.82
            eq(Pay.money(ro.scheduledCents(pay, tr)), Pay.money(pp.shiftTotal()));
            eq("$415.44", Pay.money(pp.shiftTotal()));                           // 151.62 + 263.82
            java.util.List<String[]> rows = pay.rows("OFF OT DAY", 9, false);
            eq("not paid", rows.get(0)[1]);
            eq("$141.62", rows.get(4)[1]);
            eq("$151.62", rows.get(5)[1]);
            eq(true, pay.note("OFF OT DAY", 9).startsWith("OT pay = 9 h"));
            eq("not paid", rows.get(1)[1]);                                     // day allowance, short shift
            eq(1, pp.count[Roster.Parts.DAY]);                                  // only the full shift
            eq("$40.00", Pay.money(pp.cents[Roster.Parts.DAY]));
            eq("$20.00", Pay.money(pp.telephone));
            eq("$2435.44", Pay.money(pp.gross()));                              // 2000 + 20 + 415.44
            eq(Pay.money(pp.shiftAllowances() + pp.telephone), Pay.money(pp.allowances()));
        }
        // Short shift rule: under 12 h drops day/night allowance; 12 h or more keeps it
        eq("$215.95", Pay.money(pay.shiftCents("OFF OT NIGHT", false, 11.5, true)));  // 25 + 5 + 5 + 11.5 x 10.49 x 1.5 (180.9525 -> 180.95)
        eq("$263.82", Pay.money(pay.shiftCents("OFF OT DAY", false, 12, true)));       // exactly 12 h: full pay
        eq("$30.00", Pay.money(pay.shiftCents("DAY", false, 8, true)));                // normal DAY, 8 h: 25 + 5, no day allowance
        eq("$2020.00", Pay.money(pay.fixedCents()));
        eq(true, pay.hint(2000).contains("telephone allowance"));
        eq(true, pay.hint(-2000).contains("less"));
        {
        }
        System.out.println(n + " checks passed");
    }
}
