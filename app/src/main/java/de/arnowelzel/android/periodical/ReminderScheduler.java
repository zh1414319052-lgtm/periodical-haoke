/*
 * Local-only offline reminder scheduler (zero exact-alarm permission needed)
 * Copyright (C) 2026 Haoke Community Optimization (based on Periodical by Arno Welzel)
 *
 * This code is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package de.arnowelzel.android.periodical;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.annotation.NonNull;

import java.util.Calendar;
import java.util.GregorianCalendar;

/**
 * Schedules local inexact alarms (setAndAllowWhileIdle) for upcoming period,
 * estimated ovulation, and daily pill/check-in reminders without requiring
 * SCHEDULE_EXACT_ALARM special permissions on Android 12-16.
 */
public final class ReminderScheduler {
    public static final String ACTION_REMINDER_TRIGGER =
            "de.arnowelzel.android.periodical.ACTION_LOCAL_REMINDER";
    public static final String EXTRA_REMINDER_TYPE = "reminder_type";
    public static final String EXTRA_DAYS_BEFORE = "days_before";

    public static final int TYPE_PERIOD = 2001;
    public static final int TYPE_OVULATION = 2002;
    public static final int TYPE_PILL = 2003;

    private ReminderScheduler() {
    }

    /**
     * Recompute and schedule (or cancel) all 3 local reminder types from current DB & preferences.
     */
    public static void rescheduleAll(@NonNull Context context) {
        Context appContext = context.getApplicationContext();
        AlarmManager alarmManager = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }

        PreferenceUtils prefs = new PreferenceUtils(appContext);
        boolean periodEnabled = prefs.getBoolean("reminder_period_enabled", false);
        boolean ovulationEnabled = prefs.getBoolean("reminder_ovulation_enabled", false);
        boolean pillEnabled = prefs.getBoolean("reminder_pill_enabled", false);
        int daysBefore = Math.max(1, Math.min(7, prefs.getInt("reminder_period_days_before", 2)));
        int hour = prefs.getInt("reminder_hour", 9);
        int minute = prefs.getInt("reminder_minute", 0);
        if (hour < 0 || hour > 23) hour = 9;
        if (minute < 0 || minute > 59) minute = 0;

        cancelAlarm(appContext, alarmManager, TYPE_PERIOD);
        cancelAlarm(appContext, alarmManager, TYPE_OVULATION);
        cancelAlarm(appContext, alarmManager, TYPE_PILL);

        if (!periodEnabled && !ovulationEnabled && !pillEnabled) {
            return;
        }

        long nowMillis = System.currentTimeMillis();

        // 1. Daily pill / check-in reminder
        if (pillEnabled) {
            GregorianCalendar nextPill = new GregorianCalendar();
            nextPill.set(Calendar.HOUR_OF_DAY, hour);
            nextPill.set(Calendar.MINUTE, minute);
            nextPill.set(Calendar.SECOND, 0);
            nextPill.set(Calendar.MILLISECOND, 0);
            if (nextPill.getTimeInMillis() <= nowMillis + 30_000L) {
                nextPill.add(Calendar.DATE, 1);
            }
            scheduleAlarm(appContext, alarmManager, TYPE_PILL, nextPill.getTimeInMillis(), 0);
        }

        // 2 & 3. Period & Ovulation reminders require cycle predictions
        if (periodEnabled || ovulationEnabled) {
            PeriodicalDatabase db = new PeriodicalDatabase(appContext);
            try {
                db.loadCalculatedData();
                if (!db.predictionPaused) {
                    if (periodEnabled) {
                        CycleStatusSummary summary = db.getTodayStatusSummary();
                        if (summary.estimatedNextPeriodStart != null) {
                            GregorianCalendar trigger = new GregorianCalendar();
                            trigger.setTime(summary.estimatedNextPeriodStart.getTime());
                            trigger.add(Calendar.DATE, -daysBefore);
                            trigger.set(Calendar.HOUR_OF_DAY, hour);
                            trigger.set(Calendar.MINUTE, minute);
                            trigger.set(Calendar.SECOND, 0);
                            trigger.set(Calendar.MILLISECOND, 0);
                            if (trigger.getTimeInMillis() > nowMillis) {
                                scheduleAlarm(appContext, alarmManager, TYPE_PERIOD,
                                        trigger.getTimeInMillis(), daysBefore);
                            }
                        }
                    }

                    if (ovulationEnabled) {
                        GregorianCalendar nextOvu = db.getNextEstimatedOvulationDate();
                        if (nextOvu != null) {
                            nextOvu.set(Calendar.HOUR_OF_DAY, hour);
                            nextOvu.set(Calendar.MINUTE, minute);
                            nextOvu.set(Calendar.SECOND, 0);
                            nextOvu.set(Calendar.MILLISECOND, 0);
                            if (nextOvu.getTimeInMillis() > nowMillis) {
                                scheduleAlarm(appContext, alarmManager, TYPE_OVULATION,
                                        nextOvu.getTimeInMillis(), 0);
                            }
                        }
                    }
                }
            } finally {
                db.close();
            }
        }
    }

    private static void scheduleAlarm(
            @NonNull Context context,
            @NonNull AlarmManager alarmManager,
            int reminderType,
            long triggerAtMillis,
            int daysBefore
    ) {
        PendingIntent pi = buildPendingIntent(context, reminderType, daysBefore, PendingIntent.FLAG_UPDATE_CURRENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
        }
    }

    private static void cancelAlarm(
            @NonNull Context context,
            @NonNull AlarmManager alarmManager,
            int reminderType
    ) {
        PendingIntent pi = buildPendingIntent(context, reminderType, 0, PendingIntent.FLAG_NO_CREATE);
        if (pi != null) {
            alarmManager.cancel(pi);
            pi.cancel();
        }
    }

    private static PendingIntent buildPendingIntent(
            @NonNull Context context,
            int reminderType,
            int daysBefore,
            int baseFlags
    ) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_REMINDER_TRIGGER);
        intent.putExtra(EXTRA_REMINDER_TYPE, reminderType);
        intent.putExtra(EXTRA_DAYS_BEFORE, daysBefore);

        int flags = baseFlags;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(context, reminderType, intent, flags);
    }
}
