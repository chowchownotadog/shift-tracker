package com.jiayi.shifttracker;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.AlarmClock;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Shift completed, payday, pay period ended and the no-alarm warning. */
public class Notifier extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        schedule(c);
        ShiftWidget.refresh(c);
    }

    private static final class Note {
        final LocalDateTime at;
        final int kind;
        final Roster.Shift shift;
        Note(LocalDateTime at, int kind, Roster.Shift shift) { this.at = at; this.kind = kind; this.shift = shift; }
    }

    /** Posts what is due since the last check, then wakes up for the next one. */
    static void schedule(Context c) {
        SharedPreferences p = Store.p(c);
        Pay pay = Store.pay(c);
        Roster roster = Store.roster(c);
        LocalDateTime now = LocalDateTime.now();
        long nowMs = ShiftWidget.millis(now);
        // Never replay more than 12 hours of missed notes, and none on the very first run.
        long since = Math.max(p.getLong("checked", nowMs), nowMs - 12 * 3_600_000L);
        LocalDate today = now.toLocalDate();
        int check = Store.alarmCheck(c);

        List<Note> notes = new ArrayList<>();
        for (Roster.Shift s : roster.between(today.minusDays(2), today.plusDays(3))) {
            if (!s.work()) continue;
            notes.add(new Note(s.end(), 0, s));
            if (!Pay.isNight(s.type)) {
                LocalDateTime at = s.date.atTime(check / 60, check % 60);
                if (at.isBefore(s.start())) notes.add(new Note(at, 3, s));
            }
        }
        for (int m = -1; m <= 1; m++) {
            LocalDate month = today.plusMonths(m);
            notes.add(new Note(month.withDayOfMonth(27).atTime(9, 0), 1, null));
            notes.add(new Note(month.withDayOfMonth(16).atTime(9, 30), 2, null));
        }

        AlarmManager am = c.getSystemService(AlarmManager.class);
        long wake = nowMs + 6 * 3_600_000L;
        for (Note n : notes) {
            long at = ShiftWidget.millis(n.at);
            if (at > nowMs) { wake = Math.min(wake, at); continue; }
            if (at <= since || !Store.note(c, n.kind)) continue;
            String title, text;
            int id;
            if (n.kind == 0) {
                long earned = roster.earnedCents(pay, n.shift.date, now);
                title = n.shift.type + " completed · " + Pay.money(n.shift.cents(pay));
                text = "Cycle gross so far " + Pay.money(pay.fixedCents() + earned) + " (basic + phone + shifts "
                        + Pay.money(earned) + ")";
                id = 1000 + n.shift.date.getDayOfYear();
            } else if (n.kind == 1) {
                LocalDate cycle = n.at.toLocalDate().withDayOfMonth(15);
                title = "Payday today";
                text = "Expected " + Pay.money(pay.fixedCents() + roster.scheduledCents(pay, cycle))
                        + " for " + Pay.cycleLabel(cycle);
                id = 2;
            } else if (n.kind == 2) {
                LocalDate cycle = n.at.toLocalDate().minusDays(1);
                long shifts = roster.scheduledCents(pay, cycle);
                title = "Pay period ended · " + Pay.cycleLabel(cycle);
                text = "Gross " + Pay.money(pay.fixedCents() + shifts) + " (basic + phone + shifts " + Pay.money(shifts)
                        + "). Paid on " + Pay.cyclePayday(cycle).format(MainActivity.DAY) + ".";
                id = 3;
            } else {
                long begin = ShiftWidget.millis(n.shift.start());
                AlarmManager.AlarmClockInfo alarm = am.getNextAlarmClock();
                if (nowMs >= begin || (alarm != null && alarm.getTriggerTime() <= begin)) continue;
                title = "No alarm set";
                text = n.shift.type + " starts at " + n.shift.start().format(MainActivity.TIME) + ". Tap to set an alarm.";
                id = 4;
            }
            post(c, id, n.kind, title, text);
        }
        p.edit().putLong("checked", nowMs).apply();

        PendingIntent pi = PendingIntent.getBroadcast(c, 5, new Intent(c, Notifier.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, wake + 1000, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, wake + 1000, pi);
    }

    private static void post(Context c, int id, int kind, String title, String text) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("shifts", "Shifts and pay", NotificationManager.IMPORTANCE_HIGH));
        Intent open = kind == 3 ? new Intent(AlarmClock.ACTION_SHOW_ALARMS) : new Intent(c, MainActivity.class);
        nm.notify(id, new Notification.Builder(c, "shifts")
                .setSmallIcon(R.drawable.ic_note)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(PendingIntent.getActivity(c, 10 + kind, open, PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build());
    }
}
