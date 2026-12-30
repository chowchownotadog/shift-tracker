package com.jiayi.shifttracker;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Four tabs along the bottom: Roster, Pay, Rates, Settings. */
public class MainActivity extends Activity {
    static final int BG = 0xFFF1F5F9, CARD = 0xFFFFFFFF, INK = 0xFF0F172A, MUTED = 0xFF64748B, BRAND = 0xFF0F766E,
            LINE = 0xFFE2E8F0, RED = 0xFFDC2626, GREEN = 0xFF15803D;
    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH),
            LONG = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH),
            TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH),
            MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
    static final String[] TABS = {"Roster", "Pay", "Rates", "Settings"};

    private int tab;
    private YearMonth month = YearMonth.now();
    private LocalDate cycleDay = LocalDate.now();
    private LinearLayout body, nav;
    private ScrollView scroll;
    private Pay pay;
    private Roster roster;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BRAND);
        getWindow().setNavigationBarColor(CARD);
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        scroll = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(14), dp(14), dp(24));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        nav = new LinearLayout(this);
        nav.setBackgroundColor(CARD);
        nav.setElevation(dp(8));
        for (int i = 0; i < TABS.length; i++) {
            int n = i;
            TextView t = text(TABS[i], 14, MUTED);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(14), 0, dp(14));
            t.setOnClickListener(v -> { tab = n; render(true); });
            nav.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(nav);
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        render(false);
        Notifier.schedule(this);
    }

    /** Saves are done; redraw, refresh the widget and alarms. */
    private void changed() {
        render(false);
        ShiftWidget.refresh(this);
        Notifier.schedule(this);
    }

    private void render(boolean top) {
        pay = Store.pay(this);
        roster = Store.roster(this);
        int keep = scroll.getScrollY();
        body.removeAllViews();
        if (tab == 0) roster();
        else if (tab == 1) payTab();
        else if (tab == 2) rates();
        else settings();
        for (int i = 0; i < nav.getChildCount(); i++) {
            TextView t = (TextView) nav.getChildAt(i);
            t.setTextColor(i == tab ? BRAND : MUTED);
            t.setTypeface(null, i == tab ? Typeface.BOLD : Typeface.NORMAL);
        }
        scroll.post(() -> scroll.scrollTo(0, top ? 0 : keep));
    }

    // ==== Roster ============================================================
    private void roster() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();

        // Summary card
        LinearLayout hero = card(BRAND);
        Roster.Shift cur = roster.current(now), next = roster.next(now);
        String status;
        if (cur != null) status = "On " + cur.type + " · ends " + cur.end().format(TIME) + " " + when(cur.end().toLocalDate(), today);
        else if (next != null) status = "Resting · next " + next.type + " " + when(next.date, today) + " " + next.start().format(TIME);
        else status = "Resting · no shifts in the next 60 days";
        hero.addView(text(status, 14, 0xFFCCFBF1));
        long earned = roster.earnedCents(pay, today, now);
        TextView gross = text(Pay.money(pay.fixedCents() + earned), 34, 0xFFFFFFFF);
        gross.setTypeface(null, Typeface.BOLD);
        gross.setPadding(0, dp(6), 0, 0);
        hero.addView(gross);
        hero.addView(text("Cycle gross so far · " + Pay.cycleLabel(today), 13, 0xFFCCFBF1));
        long d = Pay.daysToPayday(today);
        hero.addView(text(d == 0 ? "Payday is today" : "Payday in " + d + (d == 1 ? " day" : " days")
                + " · " + Pay.nextPayday(today).format(DAY), 13, 0xFFCCFBF1));
        body.addView(hero);

        // Month header
        LinearLayout head = row();
        head.setPadding(0, dp(16), 0, dp(8));
        TextView prev = chip("‹", v -> { month = month.minusMonths(1); render(false); });
        TextView title = text(month.format(MONTH), 18, INK);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        TextView nextM = chip("›", v -> { month = month.plusMonths(1); render(false); });
        head.addView(prev);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(chip("Today", v -> { month = YearMonth.now(); render(false); }));
        head.addView(space(6));
        head.addView(nextM);
        body.addView(head);

        if (!Holidays.known(month.getYear())) {
            TextView warn = text("No MOM holiday list for " + month.getYear()
                    + " built in. Add them in Rates › Public holidays, or tap a day to mark one.", 13, RED);
            warn.setPadding(0, 0, 0, dp(8));
            body.addView(warn);
        }

        // Grid
        LinearLayout grid = card(CARD);
        grid.setPadding(dp(6), dp(8), dp(6), dp(8));
        LinearLayout names = row();
        for (String n : new String[]{"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"}) {
            TextView t = text(n, 11, MUTED);
            t.setGravity(Gravity.CENTER);
            names.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        grid.addView(names);
        LocalDate first = month.atDay(1);
        LocalDate cell = first.minusDays(first.getDayOfWeek().getValue() - 1);
        long monthTotal = 0;
        while (!cell.isAfter(month.atEndOfMonth())) {
            LinearLayout week = row();
            for (int i = 0; i < 7; i++) {
                week.addView(dayCell(cell, today), new LinearLayout.LayoutParams(0, dp(66), 1));
                if (YearMonth.from(cell).equals(month)) {
                    Roster.Shift s = roster.at(cell);
                    if (s != null) monthTotal += s.cents(pay);
                }
                cell = cell.plusDays(1);
            }
            grid.addView(week);
        }
        body.addView(grid);

        TextView total = text("Shifts starting in " + month.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH))
                + " pay " + Pay.money(monthTotal) + " (not counting basic and phone)", 13, MUTED);
        total.setPadding(dp(4), dp(8), 0, dp(4));
        body.addView(total);

        // Holidays this month
        StringBuilder hol = new StringBuilder();
        for (LocalDate x = month.atDay(1); !x.isAfter(month.atEndOfMonth()); x = x.plusDays(1)) {
            String n = holidayName(x);
            if (n != null) hol.append(hol.length() == 0 ? "" : "\n").append(x.format(DAY)).append(" · ").append(n);
        }
        if (hol.length() > 0) {
            LinearLayout h = card(CARD);
            h.addView(label("PUBLIC HOLIDAYS"));
            h.addView(text(hol.toString(), 14, INK));
            body.addView(h);
        }

        TextView repeat = button("Repeat a pattern", v -> pattern());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        body.addView(repeat, lp);
    }

    /** Holiday name from MOM or your own list, "Marked by you", or null. */
    String holidayName(LocalDate d) {
        String n = Holidays.name(d);
        if (n == null) n = Store.markedName(this, d);
        if (n == null && Store.marked(this, d)) n = "Marked by you";
        return n;
    }

    private static String when(LocalDate d, LocalDate today) {
        if (d.equals(today)) return "today";
        if (d.equals(today.plusDays(1))) return "tomorrow";
        return d.format(DAY);
    }

    static String shortName(String t) {
        switch (t) {
            case "REST OT DAY": return "R-OT D";
            case "REST OT NIGHT": return "R-OT N";
            case "OFF OT DAY": return "O-OT D";
            case "OFF OT NIGHT": return "O-OT N";
            default: return t;
        }
    }

    private View dayCell(LocalDate date, LocalDate today) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(2), dp(4), dp(2), dp(2));
        boolean inMonth = YearMonth.from(date).equals(month);
        Roster.Shift s = roster.at(date);
        int fill = s == null ? 0xFFF8FAFC : Store.colour(this, s.type);
        int ink = s == null ? INK : Store.textOn(fill);
        GradientDrawable bg = round(fill, 10);
        if (date.equals(today)) bg.setStroke(dp(2), BRAND);
        c.setBackground(bg);
        if (!inMonth) c.setAlpha(0.35f);
            boolean ph = roster.isHoliday(date);
        TextView num = text(date.getDayOfMonth() + (ph ? " ★" : ""), 12, ph && s == null ? RED : ink);
        num.setTypeface(null, Typeface.BOLD);
        c.addView(num);
        if (s != null) {
            TextView t = text(shortName(s.type), 10, ink);
            t.setTypeface(null, Typeface.BOLD);
            t.setSingleLine();
            c.addView(t);
            if (s.work()) {
                TextView amt = text(Pay.money(s.cents(pay)) + (s.special() ? "*" : ""), 9, ink);
                amt.setSingleLine();
                c.addView(amt);
            }
        } else {
            c.addView(text("OFF", 10, MUTED));
        }
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(2), dp(2), dp(2), dp(2));
        wrap.addView(c, new FrameLayout.LayoutParams(-1, -1));
        wrap.setOnClickListener(v -> editDay(date));
        return wrap;
    }

    private void editDay(LocalDate date) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(20), dp(8), dp(20), 0);
        String mom = Holidays.name(date);
        CheckBox ph = new CheckBox(this);
        ph.setTextSize(14);
        if (mom != null) {
            ph.setText("Public holiday · " + mom + " (MOM)");
            ph.setChecked(true);
            ph.setEnabled(false);
        } else {
            String own = Store.markedName(this, date);
            ph.setText(own != null ? "Public holiday · " + own + " (added by you)" : "Mark as public holiday (adds 2× to the multiplier)");
            ph.setChecked(Store.marked(this, date));
        }
        RadioGroup group = new RadioGroup(this);
        List<String> options = new ArrayList<>();
        options.add("OFF");
        for (String t : Pay.TYPES) options.add(t);
        Roster.Shift old = roster.at(date);
        String oldType = old == null ? "OFF" : old.type;
        List<RadioButton> buttons = new ArrayList<>();
        for (int i = 0; i < options.size(); i++) {
            RadioButton r = new RadioButton(this);
            r.setId(View.generateViewId());
            r.setTextSize(15);
            r.setPadding(dp(4), dp(8), 0, dp(8));
            group.addView(r);
            buttons.add(r);
            if (options.get(i).equals(oldType)) r.setChecked(true);
        }
        Runnable labels = () -> {
            for (int i = 0; i < options.size(); i++) {
                String t = options.get(i);
                String extra = Pay.isWork(t) ? "   " + Pay.money(pay.shiftCents(t, ph.isChecked())) : Pay.isLeave(t) ? "   no pay" : "";
                buttons.get(i).setText(t + extra);
            }
        };
        // Rare one-off: fewer hours (e.g. training 9am to 6pm) or no transport.
        CheckBox special = new CheckBox(this);
        special.setTextSize(14);
        special.setText("One-off: different hours or no transport");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(32), 0, 0, dp(8));
        LinearLayout hrow = row();
        hrow.setGravity(Gravity.CENTER_VERTICAL);
        hrow.addView(text("Hours worked", 14, INK), new LinearLayout.LayoutParams(0, -2, 1));
        EditText hours = new EditText(this);
        hours.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        hours.setHint(Pay.num(pay.hours()));
        hours.setEms(4);
        hrow.addView(hours);
        box.addView(hrow);
        CheckBox transport = new CheckBox(this);
        transport.setTextSize(14);
        transport.setText("Transport paid");
        box.addView(transport);
        TextView endsAt = text("", 12, MUTED);
        box.addView(endsAt);
        boolean wasSpecial = old != null && old.special();
        special.setChecked(wasSpecial);
        transport.setChecked(!wasSpecial || old.transport);
        if (wasSpecial && old.hours > 0) hours.setText(Pay.num(old.hours));
        box.setVisibility(wasSpecial ? View.VISIBLE : View.GONE);
        double[] adj = {0, 1};
        Runnable relabel = () -> {
            double h = 0;
            try { h = Double.parseDouble(hours.getText().toString().trim()); } catch (RuntimeException ignored) { }
            if (!(h > 0 && h <= 24)) h = 0;
            boolean on = special.isChecked();
            adj[0] = on ? h : 0;
            adj[1] = !on || transport.isChecked() ? 1 : 0;
            for (int i = 0; i < options.size(); i++) {
                String t = options.get(i);
                String extra = Pay.isWork(t) ? "   " + Pay.money(pay.shiftCents(t, ph.isChecked(), adj[0], adj[1] == 1))
                        : Pay.isLeave(t) ? "   no pay" : "";
                buttons.get(i).setText(t + extra);
            }
            double len = adj[0] > 0 ? adj[0] : 12;
            endsAt.setText("Day shifts 9:00 am to " + LocalTime.of(9, 0).plusMinutes(Math.round(len * 60)).format(TIME)
                    + ", night shifts from 9:00 pm. Amounts above include this."
                    + (Pay.shortShift(adj[0]) ? " Under 12 h: no day/night allowance." : ""));
        };
        relabel.run();
        ph.setOnCheckedChangeListener((b, on) -> relabel.run());
        special.setOnCheckedChangeListener((b, on) -> { box.setVisibility(on ? View.VISIBLE : View.GONE); relabel.run(); });
        transport.setOnCheckedChangeListener((b, on) -> relabel.run());
        hours.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) { relabel.run(); }
        });
        v.addView(ph);
        v.addView(group);
        v.addView(special);
        v.addView(box);
        ScrollView sv = new ScrollView(this);
        sv.addView(v);
        new AlertDialog.Builder(this)
                .setTitle(date.format(LONG))
                .setView(sv)
                .setPositiveButton("Save", (d, w) -> {
                    int idx = 0;
                    for (int i = 0; i < buttons.size(); i++) if (buttons.get(i).isChecked()) idx = i;
                    Store.setShift(this, date, options.get(idx));
                    if (Pay.isWork(options.get(idx))) Store.adjust(this, date, adj[0], adj[1] == 1);
                    if (mom == null) Store.mark(this, date, ph.isChecked());
                    changed();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private LocalDate patternStart = LocalDate.now();
    private final List<String> patternDays = new ArrayList<>();
    private int patternWeeks = 4;

    private void pattern() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(20), dp(8), dp(20), 0);
        TextView start = button("", null);
        Runnable showStart = () -> start.setText("Starts " + patternStart.format(LONG));
        showStart.run();
        start.setOnClickListener(x -> new DatePickerDialog(this, (p, y, m, d) -> {
            patternStart = LocalDate.of(y, m + 1, d);
            showStart.run();
        }, patternStart.getYear(), patternStart.getMonthValue() - 1, patternStart.getDayOfMonth()).show());
        v.addView(start);

        v.addView(label("PATTERN, ONE DAY AT A TIME"));
        TextView seq = text("", 15, INK);
        seq.setPadding(0, dp(4), 0, dp(8));
        Runnable showSeq = () -> seq.setText(patternDays.isEmpty() ? "Tap the shifts below in order, e.g. DAY, DAY, NIGHT, NIGHT, OFF, OFF"
                : String.join(", ", patternDays) + "  (" + patternDays.size() + " days)");
        showSeq.run();
        v.addView(seq);
        List<String> options = new ArrayList<>();
        for (String t : Pay.TYPES) options.add(t);
        options.add("OFF");
        LinearLayout line = null;
        for (int i = 0; i < options.size(); i++) {
            if (i % 3 == 0) { line = row(); v.addView(line); }
            String t = options.get(i);
            TextView b = chip(shortName(t), x -> { patternDays.add(t); showSeq.run(); });
            if (!t.equals("OFF")) {
                int f = Store.colour(this, t);
                b.setBackground(round(f, 18));
                b.setTextColor(Store.textOn(f));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            line.addView(b, lp);
        }
        LinearLayout edit = row();
        edit.setPadding(0, dp(6), 0, 0);
        edit.addView(chip("Undo", x -> { if (!patternDays.isEmpty()) patternDays.remove(patternDays.size() - 1); showSeq.run(); }));
        edit.addView(space(8));
        edit.addView(chip("Clear", x -> { patternDays.clear(); showSeq.run(); }));
        v.addView(edit);

        v.addView(label("REPEAT FOR (WEEKS)"));
        NumberPicker weeks = new NumberPicker(this);
        weeks.setMinValue(4);
        weeks.setMaxValue(26);
        weeks.setValue(patternWeeks);
        weeks.setOnValueChangedListener((p, o, n) -> patternWeeks = n);
        v.addView(weeks);

        ScrollView sv = new ScrollView(this);
        sv.addView(v);
        new AlertDialog.Builder(this)
                .setTitle("Repeat a pattern")
                .setView(sv)
                .setPositiveButton("Apply", (d, w) -> {
                    if (patternDays.isEmpty()) {
                        Toast.makeText(this, "Add at least one day to the pattern", Toast.LENGTH_LONG).show();
                        return;
                    }
                    int days = patternWeeks * 7;
                    LocalDate end = patternStart.plusDays(days - 1);
                    new AlertDialog.Builder(this)
                            .setTitle("Replace " + days + " days?")
                            .setMessage("Every day from " + patternStart.format(DAY) + " to " + end.format(DAY) + " "
                                    + end.getYear() + " will be set from the pattern, replacing what is there now. "
                                    + "Public holiday marks stay.")
                            .setPositiveButton("Replace", (d2, w2) -> {
                                Map<LocalDate, String> map = new LinkedHashMap<>();
                                for (int i = 0; i < days; i++) map.put(patternStart.plusDays(i), patternDays.get(i % patternDays.size()));
                                Store.setShifts(this, map);
                                month = YearMonth.from(patternStart);
                                changed();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==== Pay ===============================================================
    private void payTab() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate cs = Pay.cycleStart(cycleDay), ce = Pay.cycleEnd(cycleDay);
        LinearLayout head = row();
        head.setPadding(0, 0, 0, dp(10));
        TextView t = text(Pay.cycleLabel(cycleDay), 17, INK);
        t.setTypeface(null, Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        head.addView(chip("‹", v -> { cycleDay = cs.minusDays(1); render(false); }));
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(chip("Now", v -> { cycleDay = LocalDate.now(); render(false); }));
        head.addView(space(6));
        head.addView(chip("›", v -> { cycleDay = ce.plusDays(1); render(false); }));
        body.addView(head);

        if (!Holidays.known(cs.getYear()) || !Holidays.known(ce.getYear())) {
            int y = Holidays.known(cs.getYear()) ? ce.getYear() : cs.getYear();
            TextView warn = text("Public holidays for " + y + " aren't built in, so PH pay only counts on days you add. "
                    + "Add them in Rates › Public holidays.", 13, RED);
            warn.setPadding(dp(4), 0, 0, dp(10));
            body.addView(warn);
        }

        List<Roster.Shift> list = roster.between(cs, ce);
        int done = 0, work = 0;
        for (Roster.Shift s : list) if (s.work()) { work++; if (!s.end().isAfter(now)) done++; }
        long earned = roster.earnedCents(pay, cs, now), all = roster.scheduledCents(pay, cs);

        LinearLayout hero = card(CARD);
        hero.addView(label("CYCLE GROSS SO FAR"));
        TextView g = text(Pay.money(pay.fixedCents() + earned), 34, BRAND);
        g.setTypeface(null, Typeface.BOLD);
        hero.addView(g);
        if (all != earned) hero.addView(text("If every scheduled shift is worked: " + Pay.money(pay.fixedCents() + all), 13, MUTED));
        LocalDate payday = ce.withDayOfMonth(27);
        long days = ChronoUnit.DAYS.between(now.toLocalDate(), payday);
        hero.addView(text("Payday " + payday.format(DAY) + (days > 0 ? " · in " + days + (days == 1 ? " day" : " days")
                : days == 0 ? " · today" : " · paid"), 13, MUTED));
        body.addView(hero);

        LinearLayout pair = row();
        LinearLayout split = card(CARD);
        split.addView(label("BASIC + SHIFTS"));
        TextView sb = text(Pay.money(pay.fixedCents()), 18, INK);
        sb.setTypeface(null, Typeface.BOLD);
        split.addView(sb);
        split.addView(text("+ " + Pay.money(earned) + " shifts", 14, BRAND));
        split.addView(text("basic " + Pay.money(pay.basicCents()) + " + phone " + Pay.money(Pay.TELEPHONE_CENTS), 12, MUTED));
        LinearLayout doneCard = card(CARD);
        doneCard.addView(label("SHIFTS DONE"));
        TextView dn = text(done + " of " + work, 18, INK);
        dn.setTypeface(null, Typeface.BOLD);
        doneCard.addView(dn);
        int left = work - done;
        doneCard.addView(text(left == 0 ? "all done" : left + " to go", 14, MUTED));
        LinearLayout.LayoutParams lpL = new LinearLayout.LayoutParams(0, -1, 1);
        lpL.rightMargin = dp(6);
        LinearLayout.LayoutParams lpR = new LinearLayout.LayoutParams(0, -1, 1);
        lpR.leftMargin = dp(6);
        pair.addView(split, lpL);
        pair.addView(doneCard, lpR);
        body.addView(pair, gap());

        body.addView(slipCard(cs, now), gap());

        TextView past = chip("Past cycles", v -> pastCycles());
        body.addView(past, gap());

        TextView h = label("SHIFTS · TAP ONE FOR THE BREAKDOWN");
        h.setPadding(dp(4), dp(16), 0, dp(6));
        body.addView(h);
        if (list.isEmpty()) body.addView(text("No shifts in this cycle yet. Add them in Roster.", 14, MUTED));
        for (Roster.Shift s : list) {
            LinearLayout r = card(CARD);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(12), dp(10), dp(12), dp(10));
            View bar = new View(this);
            bar.setBackground(round(Store.colour(this, s.type), 3));
            r.addView(bar, new LinearLayout.LayoutParams(dp(6), dp(38)));
            r.addView(space(10));
            LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.VERTICAL);
            TextView name = text(s.type + (s.ph ? "  ★ PH" : ""), 15, INK);
            name.setTypeface(null, Typeface.BOLD);
            mid.addView(name);
            String state = !s.work() ? "Leave" : !s.end().isAfter(now) ? "Done" : s.start().isAfter(now) ? "Upcoming" : "In progress";
            mid.addView(text(s.date.format(DAY) + " · " + state + (s.special() ? " · " + s.specialLabel() : ""), 13, MUTED));
            r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
            TextView amt = text(s.work() ? Pay.money(s.cents(pay)) : "no pay", 15, s.work() ? INK : MUTED);
            amt.setTypeface(null, Typeface.BOLD);
            r.addView(amt);
            if (s.work()) r.setOnClickListener(v -> breakdown(s));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(6);
            body.addView(r, lp);
        }
    }

    private void pastCycles() {
        LocalDateTime now = LocalDateTime.now();
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(16), dp(8), dp(16), dp(8));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Past cycles").setView(wrapScroll(v))
                .setPositiveButton("Close", null).create();
        LocalDate first = roster.first();
        LocalDate stop = first == null ? null : Pay.cycleStart(first);
        LocalDate at = Pay.cycleStart(LocalDate.now());
        int shown = 0;
        DateTimeFormatter yf = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
        while (stop != null && !at.isBefore(stop)) {
            Roster.Summary m = roster.summary(pay, at, now);
            if (m.done + m.leave + m.upcoming > 0) {
                LinearLayout r = card(BG);
                r.setPadding(dp(12), dp(10), dp(12), dp(10));
                LinearLayout top = row();
                TextView name = text(Pay.cycleLabel(at) + "  ·  paid " + Pay.cyclePayday(at).format(yf), 13, MUTED);
                top.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                r.addView(top);
                TextView g = text(Pay.money(pay.fixedCents() + m.shiftCents), 20, BRAND);
                g.setTypeface(null, Typeface.BOLD);
                r.addView(g);
                StringBuilder sb = new StringBuilder();
                sb.append(m.done).append(m.done == 1 ? " shift" : " shifts");
                sb.append(" · ").append(m.ot).append(" OT");
                if (m.ph > 0) sb.append(" · ").append(m.ph).append(" PH");
                if (m.leave > 0) sb.append(" · ").append(m.leave).append(" leave");
                if (m.upcoming > 0) sb.append(" · ").append(m.upcoming).append(" to go");
                sb.append("\nShifts ").append(Pay.money(m.shiftCents));
                long slipGross = Store.slip(this, at, 0);
                if (slipGross >= 0) {
                    long diff = slipGross - roster.parts(pay, at, now).gross();
                    sb.append(diff == 0 ? "\nPayslip ✓ matches" : "\nPayslip differs by " + signed(diff));
                }
                r.addView(text(sb.toString(), 13, INK));
                LocalDate pick = at;
                r.setOnClickListener(x -> { cycleDay = pick; dialog.dismiss(); render(true); });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.bottomMargin = dp(8);
                v.addView(r, lp);
                shown++;
            }
            at = at.minusMonths(1);
        }
        if (shown == 0) v.addView(text("No shifts yet. Add them in Roster.", 14, MUTED));
        else v.addView(text("Tap a cycle to open it. Worked out with your current rates.", 12, MUTED));
        dialog.show();
    }

    private ScrollView wrapScroll(View v) {
        ScrollView sv = new ScrollView(this);
        sv.addView(v);
        return sv;
    }

    private void breakdown(Roster.Shift s) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(20), dp(8), dp(20), dp(8));
        v.addView(text(s.date.format(LONG) + " · " + s.start().format(TIME) + " to " + s.end().format(TIME)
                + (s.ph ? "\nPublic holiday" + ": " + holidayName(s.date) : ""), 13, MUTED));
        LinearLayout head = row();
        head.setPadding(0, dp(12), 0, dp(4));
        head.addView(text("", 13, MUTED), new LinearLayout.LayoutParams(0, -2, 1.4f));
        head.addView(cellText("Normal", !s.ph, true), new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(cellText("Public hol.", s.ph, true), new LinearLayout.LayoutParams(0, -2, 1));
        v.addView(head);
        List<String[]> rows = pay.rows(s.type, s.hours, s.transport);
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            boolean last = i == rows.size() - 1;
            LinearLayout line = row();
            line.setPadding(0, dp(6), 0, dp(6));
            if (last) {
                View rule = new View(this);
                rule.setBackgroundColor(LINE);
                v.addView(rule, new LinearLayout.LayoutParams(-1, dp(1)));
            }
            TextView l = text(r[0], 14, INK);
            if (last) l.setTypeface(null, Typeface.BOLD);
            line.addView(l, new LinearLayout.LayoutParams(0, -2, 1.4f));
            line.addView(cellText(r[1], !s.ph, last), new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(cellText(r[2], s.ph, last), new LinearLayout.LayoutParams(0, -2, 1));
            v.addView(line);
        }
        TextView note = text(pay.note(s.type, s.hours) + (s.special() ? "\nOne-off shift: " + s.specialLabel()
                + ". Change it by tapping the day in Roster." : ""), 12, MUTED);
        note.setPadding(0, dp(10), 0, 0);
        v.addView(note);
        new AlertDialog.Builder(this).setTitle(s.type + " · " + Pay.money(s.cents(pay))).setView(v)
                .setPositiveButton("Close", null).show();
    }

    private TextView cellText(String s, boolean applies, boolean bold) {
        TextView t = text(s, 14, applies ? BRAND : MUTED);
        t.setGravity(Gravity.END);
        if (bold || applies) t.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    // ==== Payslip check =====================================================
    static String signed(long cents) { return cents == 0 ? "$0.00" : (cents > 0 ? "+" : "") + Pay.money(cents); }

    private LinearLayout slipCard(LocalDate cs, LocalDateTime now) {
        Roster.Parts m = roster.parts(pay, cs, now);
        LinearLayout c = card(CARD);
        c.addView(label("PAYSLIP CHECK"));
        long gross = Store.slip(this, cs, 0);
        if (gross < 0) {
            c.addView(text("Got your payslip for this cycle? Type in what it says and I'll compare it with the app's "
                    + Pay.money(m.gross()) + ".", 14, MUTED));
            LinearLayout b = row();
            b.setPadding(0, dp(10), 0, 0);
            b.addView(button("Enter payslip", v -> editSlip(cs)));
            b.addView(space(8));
            b.addView(chip("App breakdown", v -> appBreakdown(cs, m)));
            c.addView(b);
            return c;
        }
        long diff = gross - m.gross();
        TextView status = text(diff == 0 ? "✓ Matches your payslip"
                : "Payslip is " + Pay.money(Math.abs(diff)) + (diff > 0 ? " more" : " less") + " than the app", 17,
                diff == 0 ? GREEN : RED);
        status.setTypeface(null, Typeface.BOLD);
        c.addView(status);

        LinearLayout head = row();
        head.setPadding(0, dp(10), 0, dp(4));
        head.addView(text("", 12, MUTED), new LinearLayout.LayoutParams(0, -2, 1.5f));
        for (String h : new String[]{"App", "Payslip", "Diff"}) {
            TextView t = text(h, 12, MUTED);
            t.setGravity(Gravity.END);
            t.setTypeface(null, Typeface.BOLD);
            head.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        c.addView(head);
        long[] app = {m.gross(), m.basic, m.allowances(), m.otAndPh()};
        for (int i : new int[]{1, 2, 3, 0}) {
            long slip = Store.slip(this, cs, i);
            if (slip < 0) continue;
            long d = slip - app[i];
            if (i == 0) {
                View rule = new View(this);
                rule.setBackgroundColor(LINE);
                c.addView(rule, new LinearLayout.LayoutParams(-1, dp(1)));
            }
            LinearLayout line = row();
            line.setPadding(0, dp(5), 0, dp(5));
            TextView l = text(Store.SLIP_NAMES[i], 13, INK);
            if (i == 0) l.setTypeface(null, Typeface.BOLD);
            line.addView(l, new LinearLayout.LayoutParams(0, -2, 1.5f));
            String[] cells = {Pay.money(app[i]), Pay.money(slip), d == 0 ? "✓" : signed(d)};
            for (int k = 0; k < 3; k++) {
                TextView t = text(cells[k], 13, k == 2 ? (d == 0 ? GREEN : RED) : INK);
                t.setGravity(Gravity.END);
                if (i == 0 || k == 2) t.setTypeface(null, Typeface.BOLD);
                line.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            }
            c.addView(line);
        }
        String hint = pay.hint(diff);
        if (hint != null) {
            TextView h = text(hint, 13, INK);
            h.setPadding(0, dp(8), 0, 0);
            c.addView(h);
        }
        if (m.upcoming > 0) {
            TextView u = text(m.upcoming + (m.upcoming == 1 ? " shift" : " shifts")
                    + " in this cycle haven't finished yet. The app counts them as worked.", 12, MUTED);
            u.setPadding(0, dp(8), 0, 0);
            c.addView(u);
        }
        TextView note = text("Worked out with your current rates. A diff on one line shows where to look.", 12, MUTED);
        note.setPadding(0, dp(6), 0, 0);
        c.addView(note);
        LinearLayout b = row();
        b.setPadding(0, dp(10), 0, 0);
        b.addView(chip("Edit payslip", v -> editSlip(cs)));
        b.addView(space(8));
        b.addView(chip("App breakdown", v -> appBreakdown(cs, m)));
        c.addView(b);
        return c;
    }

    private void editSlip(LocalDate cs) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(20), dp(8), dp(20), dp(8));
        v.addView(text(Pay.cycleLabel(cs) + " · paid " + Pay.cyclePayday(cs).format(LONG)
                + "\nOnly gross pay is needed. Fill in the others to see which part differs.", 13, MUTED));
        EditText[] f = new EditText[Store.SLIP.length];
        for (int i = 0; i < f.length; i++) {
            v.addView(label(Store.SLIP_NAMES[i].toUpperCase(Locale.ROOT) + (i == 0 ? "" : " (OPTIONAL)")));
            f[i] = new EditText(this);
            f[i].setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            f[i].setHint(i == 0 ? "e.g. 3494.10" : "leave blank to skip");
            long have = Store.slip(this, cs, i);
            if (have >= 0) f[i].setText(java.math.BigDecimal.valueOf(have, 2).toPlainString());
            v.addView(f[i]);
        }
        boolean had = Store.slip(this, cs, 0) >= 0;
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Payslip").setView(wrapScroll(v))
                .setPositiveButton("Compare", null).setNegativeButton("Cancel", null);
        if (had) b.setNeutralButton("Remove", (d, w) -> { Store.slip(this, cs, null); render(false); });
        AlertDialog d = b.create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(y -> {
            long[] cents = new long[f.length];
            for (int i = 0; i < f.length; i++) {
                String t = f[i].getText().toString().trim();
                cents[i] = t.isEmpty() ? -1 : Pay.parseCents(t);
                if (cents[i] < 0 && (i == 0 || !t.isEmpty())) {
                    f[i].setError(i == 0 && t.isEmpty() ? "Enter your gross pay" : "Enter an amount like 1234.56");
                    f[i].requestFocus();
                    return;
                }
            }
            Store.slip(this, cs, cents);
            d.dismiss();
            render(false);
        }));
        d.show();
    }

    private void appBreakdown(LocalDate cs, Roster.Parts m) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(20), dp(8), dp(20), dp(8));
        v.addView(text(Pay.cycleLabel(cs) + " · " + m.shifts + (m.shifts == 1 ? " shift" : " shifts")
                + ", every shift in the cycle counted", 13, MUTED));
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Basic salary", "", Pay.money(m.basic)});
        for (int i = 0; i < Roster.Parts.NAMES.length; i++) {
            if (i == Roster.Parts.OT_PAY) {
                rows.add(new String[]{"Telephone allowance", "", Pay.money(m.telephone)});
                rows.add(new String[]{"Allowances", "", Pay.money(m.allowances()), "b"});
            }
            if (m.count[i] == 0) continue;
            rows.add(new String[]{Roster.Parts.NAMES[i], m.count[i] + "×", Pay.money(m.cents[i])});
        }
        rows.add(new String[]{"OT & holiday pay", "", Pay.money(m.otAndPh()), "b"});
        rows.add(new String[]{"Gross", "", Pay.money(m.gross()), "t"});
        for (String[] r : rows) {
            boolean sub = r.length > 3;
            if (sub) {
                View rule = new View(this);
                rule.setBackgroundColor(LINE);
                v.addView(rule, new LinearLayout.LayoutParams(-1, dp(1)));
            }
            LinearLayout line = row();
            line.setPadding(0, dp(5), 0, dp(5));
            TextView l = text(r[0], 14, INK);
            if (sub) l.setTypeface(null, Typeface.BOLD);
            line.addView(l, new LinearLayout.LayoutParams(0, -2, 2));
            TextView n = text(r[1], 13, MUTED);
            n.setGravity(Gravity.END);
            line.addView(n, new LinearLayout.LayoutParams(0, -2, 0.6f));
            TextView a = text(r[2], 14, sub && r[3].equals("t") ? BRAND : INK);
            a.setGravity(Gravity.END);
            if (sub) a.setTypeface(null, Typeface.BOLD);
            line.addView(a, new LinearLayout.LayoutParams(0, -2, 1.2f));
            v.addView(line);
        }
        TextView note = text("Allowances = transport + meal + day + night + extra meal on OT + $20 telephone. Shifts under 12 h get no day/night allowance. OT pay includes the PH add-on on OT shifts.", 12, MUTED);
        note.setPadding(0, dp(10), 0, 0);
        v.addView(note);
        new AlertDialog.Builder(this).setTitle("App breakdown").setView(wrapScroll(v))
                .setPositiveButton("Close", null).show();
    }

    // ==== Rates =============================================================
    private void rates() {
        LinearLayout c = card(CARD);
        c.addView(label("RATES"));
        double[] r = Store.rates(this);
        EditText[] fields = new EditText[r.length];
        for (int i = 0; i < r.length; i++) {
            LinearLayout line = row();
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(text(Pay.RATE_NAMES[i], 14, INK), new LinearLayout.LayoutParams(0, -2, 1));
            EditText f = new EditText(this);
            f.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            f.setText(Pay.num(r[i]));
            f.setGravity(Gravity.END);
            f.setSelectAllOnFocus(true);
            f.setTextSize(15);
            fields[i] = f;
            line.addView(f, new LinearLayout.LayoutParams(dp(100), -2));
            c.addView(line);
        }
        c.addView(text("Money is in dollars. Multipliers are plain numbers (2 means 2×). A public holiday always adds 2 to the multiplier.", 12, MUTED));
        LinearLayout buttons = row();
        buttons.setPadding(0, dp(12), 0, 0);
        buttons.addView(button("Save rates", v -> {
            double[] out = new double[fields.length];
            for (int i = 0; i < fields.length; i++) {
                try {
                    out[i] = Double.parseDouble(fields[i].getText().toString().trim());
                    if (out[i] < 0 || Double.isInfinite(out[i])) throw new NumberFormatException();
                } catch (NumberFormatException e) {
                    fields[i].setError("Enter a number, 0 or more");
                    fields[i].requestFocus();
                    return;
                }
            }
            Store.rates(this, out);
            Toast.makeText(this, "Rates saved", Toast.LENGTH_SHORT).show();
            changed();
        }), new LinearLayout.LayoutParams(0, -2, 1));
        buttons.addView(space(8));
        buttons.addView(chip("Reset to defaults", v -> new AlertDialog.Builder(this)
                .setMessage("Put every rate back to the original values?")
                .setPositiveButton("Reset", (d, w) -> { Store.rates(this, Pay.DEFAULTS); changed(); })
                .setNegativeButton("Cancel", null).show()));
        c.addView(buttons);
        body.addView(c);

        LinearLayout check = card(CARD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        check.addView(label("WHAT EACH SHIFT PAYS WITH THESE RATES"));
        LinearLayout head = row();
        head.addView(text("", 13, MUTED), new LinearLayout.LayoutParams(0, -2, 1.4f));
        head.addView(cellText("Normal", false, true), new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(cellText("Public hol.", false, true), new LinearLayout.LayoutParams(0, -2, 1));
        check.addView(head);
        for (String t : Pay.WORK_TYPES) {
            LinearLayout line = row();
            line.setPadding(0, dp(5), 0, dp(5));
            line.addView(text(t, 14, INK), new LinearLayout.LayoutParams(0, -2, 1.4f));
            line.addView(cellText(Pay.money(pay.shiftCents(t, false)), true, false), new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(cellText(Pay.money(pay.shiftCents(t, true)), true, false), new LinearLayout.LayoutParams(0, -2, 1));
            check.addView(line);
        }
        body.addView(check, lp);
        holidaysCard();
    }

    private int holYear = LocalDate.now().getYear();

    private void holidaysCard() {
        LinearLayout h = card(CARD);
        LinearLayout head = row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(label("PUBLIC HOLIDAYS " + holYear), new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(chip("‹", v -> { holYear--; render(false); }));
        head.addView(space(6));
        head.addView(chip("›", v -> { holYear++; render(false); }));
        h.addView(head);
        DateTimeFormatter f = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
        if (Holidays.known(holYear)) {
            h.addView(text("From MOM, built in", 12, MUTED));
            StringBuilder sb = new StringBuilder();
            for (LocalDate d = LocalDate.of(holYear, 1, 1); d.getYear() == holYear; d = d.plusDays(1)) {
                String n = Holidays.name(d);
                if (n != null) sb.append(sb.length() == 0 ? "" : "\n").append(d.format(f)).append(" · ").append(n);
            }
            TextView list = text(sb.toString(), 14, INK);
            list.setPadding(0, dp(4), 0, dp(8));
            h.addView(list);
        } else {
            TextView warn = text("MOM's list for " + holYear + " isn't built in. Add each holiday below when MOM "
                    + "publishes them, so PH pay is counted.", 13, RED);
            warn.setPadding(0, 0, 0, dp(8));
            h.addView(warn);
        }
        List<LocalDate> mine = new ArrayList<>();
        for (LocalDate d : Store.marks(this, holYear)) if (!Holidays.is(d)) mine.add(d);
        h.addView(text(mine.isEmpty() ? "None added by you" : "Added by you", 12, MUTED));
        for (LocalDate d : mine) {
            LinearLayout line = row();
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(0, dp(4), 0, dp(4));
            line.addView(text(d.format(f) + " · " + holidayName(d), 14, INK), new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(chip("Remove", v -> new AlertDialog.Builder(this)
                    .setMessage("Remove " + d.format(f) + " " + holYear + " as a public holiday?")
                    .setPositiveButton("Remove", (dd, w) -> { Store.mark(this, d, false); changed(); })
                    .setNegativeButton("Cancel", null).show()));
            h.addView(line);
        }
        TextView add = button("Add a holiday", v -> {
            LocalDate start = LocalDate.of(holYear, 1, 1);
            new DatePickerDialog(this, (p, y, m, d) -> {
                LocalDate day = LocalDate.of(y, m + 1, d);
                EditText name = new EditText(this);
                name.setHint("Name, e.g. Chinese New Year");
                name.setSingleLine();
                FrameLayout box = new FrameLayout(this);
                box.setPadding(dp(20), dp(8), dp(20), 0);
                box.addView(name);
                new AlertDialog.Builder(this).setTitle(day.format(LONG)).setView(box)
                        .setPositiveButton("Add", (dd, w) -> {
                            Store.addHoliday(this, day, name.getText().toString());
                            holYear = day.getYear();
                            changed();
                        })
                        .setNegativeButton("Cancel", null).show();
            }, start.getYear(), 0, 1).show();
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(10);
        h.addView(add, alp);
        h.addView(text("A holiday on a Sunday pays PH on the Sunday only. Add an extra day yourself if your company gives one.", 12, MUTED));
        body.addView(h, gap());
    }

    // ==== Settings ==========================================================
    private void settings() {
        LinearLayout colours = card(CARD);
        colours.addView(label("SHIFT COLOURS"));
        for (int k = 0; k < Store.KINDS.length; k++) {
            int kind = k;
            colours.addView(swatchRow(Store.KINDS[k], Store.kindColour(this, k),
                    c -> { Store.kindColour(this, kind, c); changed(); }));
        }
        body.addView(colours);

        LinearLayout w = card(CARD);
        w.addView(label("WIDGET"));
        w.addView(text("Theme", 14, INK));
        w.addView(radios(Store.THEMES, Store.theme(this), n -> { Store.p(this).edit().putInt("theme", n).apply(); changed(); }));
        w.addView(swatchRow("Accent colour", Store.accent(this), c -> { Store.p(this).edit().putInt("accent", c).apply(); changed(); }));
        w.addView(text("Text size", 14, INK));
        w.addView(radios(Store.SIZES, Store.size(this), n -> { Store.p(this).edit().putInt("size", n).apply(); changed(); }));
        w.addView(text("Show on the widget", 14, INK));
        for (int i = 0; i < Store.SECTIONS.length; i++) {
            int n = i;
            w.addView(check(Store.SECTIONS[i], Store.section(this, i), on -> {
                Store.p(this).edit().putBoolean("section" + n, on).apply();
                ShiftWidget.refresh(this);
            }));
        }
        w.addView(text("Long-press your home screen, choose Widgets, then Shift Tracker. You can resize it; it scrolls when small.", 12, MUTED));
        body.addView(w, gap());

        LinearLayout n = card(CARD);
        n.addView(label("NOTIFICATIONS"));
        for (int i = 0; i < Store.NOTES.length; i++) {
            int k = i;
            n.addView(check(Store.NOTES[i], Store.note(this, i), on -> {
                Store.p(this).edit().putBoolean("note" + k, on).apply();
                Notifier.schedule(this);
            }));
        }
        int at = Store.alarmCheck(this);
        n.addView(chip("Alarm check time: " + LocalTime.of(at / 60, at % 60).format(TIME), v ->
                new TimePickerDialog(this, (p, h, m) -> {
                    Store.p(this).edit().putInt("alarmCheck", h * 60 + m).apply();
                    changed();
                }, at / 60, at % 60, false).show()));
        n.addView(text("Before a day shift, at this time, warns you if no phone alarm is set before the shift starts.", 12, MUTED));
        if (!getSystemService(android.app.NotificationManager.class).areNotificationsEnabled()) {
            n.addView(text("Notifications are turned off for this app.", 13, RED));
            n.addView(chip("Allow notifications", v -> startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()))));
        }
        AlarmManager am = getSystemService(AlarmManager.class);
        if (!am.canScheduleExactAlarms()) {
            n.addView(text("Exact alarms are off, so notifications may arrive late.", 13, RED));
            n.addView(chip("Allow exact alarms", v -> startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + getPackageName())))));
        }
        body.addView(n, gap());

        LinearLayout bk = card(CARD);
        bk.addView(label("BACKUP"));
        String last = Store.p(this).getString("lastBackup", null);
        bk.addView(text(last == null ? "No backup saved yet. Save one before you uninstall or change phones."
                : "Last backup saved " + last + ".", 13, last == null ? RED : MUTED));
        LinearLayout bb = row();
        bb.setPadding(0, dp(10), 0, 0);
        bb.addView(button("Save backup", v -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "shift-tracker-backup-" + LocalDate.now() + ".json"), SAVE)),
                new LinearLayout.LayoutParams(0, -2, 1));
        bb.addView(space(8));
        bb.addView(chip("Restore", v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), OPEN)));
        bk.addView(bb);
        bk.addView(text("Saves your shifts, holidays, rates, colours and settings to a file you choose, "
                + "e.g. Google Drive or Downloads.", 12, MUTED));
        body.addView(bk, gap());

        LinearLayout about = card(CARD);
        about.addView(label("ABOUT"));
        String ver = "";
        try { ver = " " + getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        about.addView(text("Shift Tracker" + ver + " · Singapore public holidays from MOM built in for 2026 and 2027. "
                + "A holiday on a Sunday pays PH rates on the Sunday; the Monday after is a normal day. "
                + "Your shifts are saved on this phone only, so keep a backup.", 13, MUTED));
        body.addView(about, gap());
    }

    static final int SAVE = 10, OPEN = 11;

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == SAVE) {
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                String when = LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH));
                Store.p(this).edit().putString("lastBackup", when).commit();
                String text = Store.backup(this);
                out.write(text.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, "Backup saved · " + Store.backupShifts(text) + " shifts", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Store.p(this).edit().remove("lastBackup").apply();
                Toast.makeText(this, "Couldn't save the backup: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
            render(false);
        } else if (req == OPEN) {
            String read;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) {
                    buf.write(b, 0, n);
                    if (buf.size() > 5_000_000) throw new java.io.IOException("file is too big");
                }
                read = buf.toString("UTF-8");
            } catch (Exception e) {
                Toast.makeText(this, "Couldn't read that file: " + e.getMessage(), Toast.LENGTH_LONG).show();
                return;
            }
            final String text = read;
            int shifts = Store.backupShifts(text);
            if (shifts < 0) {
                new AlertDialog.Builder(this).setMessage("That file isn't a Shift Tracker backup.")
                        .setPositiveButton("OK", null).show();
                return;
            }
            new AlertDialog.Builder(this).setTitle("Restore backup?")
                    .setMessage("The backup has " + shifts + " shifts. Everything in the app now, shifts, holidays, "
                            + "rates and settings, will be replaced by the backup.")
                    .setPositiveButton("Restore", (d, w) -> {
                        try {
                            Store.restore(this, text);
                            Toast.makeText(this, "Backup restored", Toast.LENGTH_LONG).show();
                        } catch (Exception e) {
                            Toast.makeText(this, "Couldn't restore: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                        changed();
                    })
                    .setNegativeButton("Cancel", null).show();
        }
    }

    interface IntPick { void pick(int v); }
    interface BoolPick { void pick(boolean v); }

    private View radios(String[] names, int selected, IntPick l) {
        RadioGroup g = new RadioGroup(this);
        g.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < names.length; i++) {
            RadioButton r = new RadioButton(this);
            r.setId(View.generateViewId());
            r.setText(names[i]);
            r.setTextSize(14);
            g.addView(r);
            if (i == selected) r.setChecked(true);
            int n = i;
            r.setOnClickListener(v -> l.pick(n));
        }
        return g;
    }

    private View check(String name, boolean on, BoolPick l) {
        CheckBox c = new CheckBox(this);
        c.setText(name);
        c.setTextSize(14);
        c.setChecked(on);
        c.setOnCheckedChangeListener((b, v) -> l.pick(v));
        return c;
    }

    private View swatchRow(String name, int colour, ColorWheel.Listener l) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(8), 0, dp(8));
        r.addView(text(name, 14, INK), new LinearLayout.LayoutParams(0, -2, 1));
        View sw = new View(this);
        GradientDrawable d = round(colour, 16);
        d.setStroke(dp(1), LINE);
        sw.setBackground(d);
        r.addView(sw, new LinearLayout.LayoutParams(dp(44), dp(30)));
        r.setOnClickListener(v -> colourDialog(name, colour, l));
        return r;
    }

    private void colourDialog(String name, int colour, ColorWheel.Listener done) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(20), dp(8), dp(20), 0);
        View preview = new View(this);
        int[] chosen = {colour};
        preview.setBackground(round(colour, 12));
        ColorWheel wheel = new ColorWheel(this, colour, c -> {
            chosen[0] = c;
            preview.setBackground(round(c, 12));
        });
        v.addView(wheel);
        v.addView(label("BRIGHTNESS"));
        SeekBar bright = new SeekBar(this);
        bright.setMax(100);
        bright.setProgress(Math.round(wheel.brightness() * 100));
        bright.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { if (user) wheel.brightness(p / 100f); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        v.addView(bright);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(40));
        lp.topMargin = dp(10);
        v.addView(preview, lp);
        new AlertDialog.Builder(this).setTitle(name).setView(v)
                .setPositiveButton("Use colour", (d, w) -> done.changed(chosen[0]))
                .setNegativeButton("Cancel", null).show();
    }

    // ==== Small view helpers ================================================
    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    GradientDrawable round(int colour, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(colour);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    TextView text(String s, float sp, int colour) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(colour);
        return t;
    }

    TextView label(String s) {
        TextView t = text(s, 11, MUTED);
        t.setTypeface(null, Typeface.BOLD);
        t.setLetterSpacing(0.08f);
        t.setPadding(0, dp(8), 0, dp(6));
        return t;
    }

    LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    LinearLayout card(int colour) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(16));
        c.setBackground(round(colour, 18));
        c.setElevation(dp(1));
        return c;
    }

    LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        return lp;
    }

    View space(int dpw) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(dpw), 1));
        return v;
    }

    TextView button(String s, View.OnClickListener l) {
        TextView b = text(s, 15, 0xFFFFFFFF);
        b.setTypeface(null, Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), dp(13), dp(16), dp(13));
        b.setBackground(round(BRAND, 14));
        if (l != null) b.setOnClickListener(l);
        return b;
    }

    TextView chip(String s, View.OnClickListener l) {
        TextView b = text(s, 14, INK);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(9), dp(14), dp(9));
        GradientDrawable d = round(CARD, 18);
        d.setStroke(dp(1), LINE);
        b.setBackground(d);
        b.setOnClickListener(l);
        return b;
    }
}
