package com.jiayi.shifttracker;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Home-screen widget: sections in a scrolling list so it still works when small. */
public class ShiftWidget extends AppWidgetProvider {
    static final String REFRESH = "com.jiayi.shifttracker.REFRESH";

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refresh(c); }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { refresh(c); }

    @Override public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        if (REFRESH.equals(i.getAction())) refresh(c);
    }

    static long millis(LocalDateTime t) { return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); }

    private static PendingIntent refreshIntent(Context c) {
        return PendingIntent.getBroadcast(c, 0, new Intent(c, ShiftWidget.class).setAction(REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, ShiftWidget.class));
        if (ids.length == 0) return;

        Pay pay = Store.pay(c);
        Roster roster = Store.roster(c);
        int theme = Store.theme(c), accent = Store.accent(c);
        float k = new float[]{0.85f, 1f, 1.2f}[Store.size(c)];
        int ink = theme == 0 ? 0xFF0F172A : 0xFFFFFFFF, grey = theme == 0 ? 0xFF64748B : 0xFFCBD5E1;
        int[] bg = {R.drawable.w_bg_light, R.drawable.w_bg_dark, R.drawable.w_bg_clear};
        int[] card = {R.drawable.w_card_light, R.drawable.w_card_dark, R.drawable.w_card_clear};
        String pkg = c.getPackageName();
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        long nowMs = System.currentTimeMillis();
        // Redraw at the next shift boundary or midnight, and at least every 30 minutes.
        long next = Math.min(nowMs + 30 * 60_000L, millis(today.plusDays(1).atStartOfDay()) + 1000);

        RemoteViews v = new RemoteViews(pkg, R.layout.widget);
        v.setInt(R.id.root, "setBackgroundResource", bg[theme]);
        v.setTextColor(R.id.title, grey);
        v.setTextColor(R.id.refresh, accent);
        v.setTextColor(R.id.updated, grey);
        v.setTextViewTextSize(R.id.title, TypedValue.COMPLEX_UNIT_SP, 11 * k);
        v.setTextViewTextSize(R.id.refresh, TypedValue.COMPLEX_UNIT_SP, 18 * k);
        v.setTextViewTextSize(R.id.updated, TypedValue.COMPLEX_UNIT_SP, 10 * k);
        v.setViewVisibility(R.id.refresh, Store.section(c, 5) ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.updated, Store.section(c, 6) ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.updated, "Updated " + now.format(DateTimeFormatter.ofPattern("d MMM, h:mm:ss a", Locale.ENGLISH)));
        v.setOnClickPendingIntent(R.id.refresh, refreshIntent(c));
        PendingIntent open = PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.title, open);
        v.setPendingIntentTemplate(R.id.list, PendingIntent.getActivity(c, 2, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));

        RemoteViews.RemoteCollectionItems.Builder items = new RemoteViews.RemoteCollectionItems.Builder()
                .setHasStableIds(true).setViewTypeCount(1);

        if (Store.section(c, 0)) {
            RemoteViews s = item(c, card[theme], ink, grey, accent, k);
            Roster.Shift cur = roster.current(now), coming = roster.next(now);
            Roster.Shift target = cur != null ? cur : coming;
            s.setTextViewText(R.id.label, cur != null ? "ON SHIFT" : "NOW");
            s.setTextViewText(R.id.big, cur != null ? cur.type : "REST");
            s.setTextViewTextSize(R.id.big, TypedValue.COMPLEX_UNIT_SP, 27 * k);
            int side12 = px(c, 12), tb8 = px(c, 7);
            s.setViewPadding(R.id.box, side12, tb8, side12, tb8);
            if (cur != null) {
                // What this shift pays, PH rate already included; no "PH" tag.
                s.setViewVisibility(R.id.side, View.VISIBLE);
                s.setTextViewText(R.id.side, Pay.money(cur.cents(pay)));
                // How far through the shift, as a thin bar and a percent.
                long from = millis(cur.start()), to = millis(cur.end());
                int permille = (int) Math.max(0, Math.min(1000, (nowMs - from) * 1000 / Math.max(1, to - from)));
                s.setViewVisibility(R.id.progress, View.VISIBLE);
                s.setProgressBar(R.id.progress, 1000, permille, false);
                s.setColorStateList(R.id.progress, "setProgressTintList", ColorStateList.valueOf(accent));
                s.setColorStateList(R.id.progress, "setProgressBackgroundTintList", ColorStateList.valueOf(grey));
                // Keep the bar moving: redraw every 5 minutes while on shift.
                next = Math.min(next, nowMs + 5 * 60_000L);
            }
            if (target == null) {
                s.setTextViewText(R.id.small, "No shift in the next 60 days");
            } else {
                long at = millis(cur != null ? cur.end() : coming.start());
                String done = "";
                if (cur != null) {
                    long from = millis(cur.start()), to = millis(cur.end());
                    done = Math.max(0, Math.min(100, (nowMs - from) * 100 / Math.max(1, to - from))) + "% done · ";
                }
                s.setTextViewText(R.id.small, cur != null ? done + "ends in" : "Next: " + coming.type + " in");
                boolean underHour = at - nowMs < 3_600_000L;
                next = Math.min(next, underHour ? at + 1000 : at - 3_600_000L + 1000);
                s.setViewVisibility(R.id.timer, View.VISIBLE);
                s.setChronometerCountDown(R.id.timer, true);
                // Android shows mm:ss under an hour, so add "0:" to read like 0:15:49.
                s.setChronometer(R.id.timer, SystemClock.elapsedRealtime() + (at - nowMs), underHour ? "0:%s" : null, true);
            }
            items.addItem(0, s);
        }
        if (Store.section(c, 1)) {
            RemoteViews s = item(c, card[theme], ink, grey, accent, k);
            long earned = roster.earnedCents(pay, today, now);
            s.setTextViewText(R.id.label, "CYCLE GROSS · " + Pay.cycleLabel(today));
            s.setTextViewText(R.id.big, Pay.money(pay.fixedCents() + earned));
            s.setTextColor(R.id.big, accent);
            s.setTextViewTextSize(R.id.big, TypedValue.COMPLEX_UNIT_SP, 30 * k);
            s.setTextViewText(R.id.small, "Basic " + Pay.money(pay.basicCents()) + " + phone " + Pay.money(Pay.TELEPHONE_CENTS) + " + shifts " + Pay.money(earned));
            items.addItem(1, s);
        }
        if (Store.section(c, 2)) {
            RemoteViews s = item(c, card[theme], ink, grey, accent, k);
            Roster.Shift last = roster.lastEnded(now);
            s.setTextViewText(R.id.label, "LAST SHIFT EARNED");
            s.setTextViewText(R.id.big, last == null ? "—" : Pay.money(last.cents(pay)));
            s.setTextViewText(R.id.small, last == null ? "No finished shift yet"
                    : last.type + (last.ph ? " (PH)" : "") + " · " + last.date.format(MainActivity.DAY));
            items.addItem(2, s);
        }
        if (Store.section(c, 3)) {
            RemoteViews s = item(c, card[theme], ink, grey, accent, k);
            long d = Pay.daysToPayday(today);
            s.setTextViewText(R.id.label, "PAYDAY");
            s.setTextViewText(R.id.big, d == 0 ? "TODAY" : d + (d == 1 ? " DAY" : " DAYS"));
            s.setTextColor(R.id.big, accent);
            s.setTextViewText(R.id.small, Pay.nextPayday(today).format(MainActivity.LONG));
            items.addItem(3, s);
        }
        if (Store.section(c, 4)) {
            RemoteViews s = item(c, card[theme], ink, grey, accent, k);
            StringBuilder week = new StringBuilder();
            DateTimeFormatter f = DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH);
            for (int i = 0; i < 7; i++) {
                LocalDate d = today.plusDays(i);
                Roster.Shift x = roster.at(d);
                week.append(i == 0 ? "" : "\n").append(d.format(f)).append("   ")
                        .append(x == null ? "OFF" : x.type + (x.ph ? " ★" : ""))
                        .append(x != null && x.work() ? "   " + Pay.money(x.cents(pay)) : "");
            }
            s.setTextViewText(R.id.label, "NEXT 7 DAYS");
            s.setViewVisibility(R.id.big, View.GONE);
            s.setTextViewText(R.id.small, week.toString());
            s.setTextColor(R.id.small, ink);
            s.setTextViewTextSize(R.id.small, TypedValue.COMPLEX_UNIT_SP, 13 * k);
            items.addItem(4, s);
        }
        v.setRemoteAdapter(R.id.list, items.build());

        for (int id : ids) {
            Bundle o = m.getAppWidgetOptions(id);
            int h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 300);
            v.setViewVisibility(R.id.header, h > 0 && h < 140 && !Store.section(c, 5) ? View.GONE : View.VISIBLE);
            m.updateAppWidget(id, v);
        }

        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC, next, refreshIntent(c));
        else am.setAndAllowWhileIdle(AlarmManager.RTC, next, refreshIntent(c));
    }

    private static RemoteViews item(Context c, int card, int ink, int grey, int accent, float k) {
        RemoteViews s = new RemoteViews(c.getPackageName(), R.layout.widget_item);
        s.setInt(R.id.box, "setBackgroundResource", card);
        s.setTextColor(R.id.label, grey);
        s.setTextColor(R.id.big, ink);
        s.setTextColor(R.id.small, grey);
        s.setTextColor(R.id.timer, ink);
        s.setTextViewTextSize(R.id.label, TypedValue.COMPLEX_UNIT_SP, 10 * k);
        s.setTextViewTextSize(R.id.big, TypedValue.COMPLEX_UNIT_SP, 24 * k);
        s.setTextViewTextSize(R.id.small, TypedValue.COMPLEX_UNIT_SP, 12 * k);
        s.setTextViewTextSize(R.id.timer, TypedValue.COMPLEX_UNIT_SP, 20 * k);
        s.setViewVisibility(R.id.timer, View.GONE);
        // Rows get recycled: reset what other rows hide, or the cycle total can vanish.
        s.setViewVisibility(R.id.big, View.VISIBLE);
        s.setViewVisibility(R.id.side, View.GONE);
        s.setViewVisibility(R.id.progress, View.GONE);
        s.setTextColor(R.id.side, accent);
        s.setTextViewTextSize(R.id.side, TypedValue.COMPLEX_UNIT_SP, 20 * k);
        int p12 = px(c, 12);
        s.setViewPadding(R.id.box, p12, p12, p12, p12);
        s.setOnClickFillInIntent(R.id.box, new Intent());
        return s;
    }

    private static int px(Context c, int dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }
}
