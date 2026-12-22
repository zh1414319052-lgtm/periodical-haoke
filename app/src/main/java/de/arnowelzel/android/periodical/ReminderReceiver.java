/*
 * BroadcastReceiver for local offline reminders and post-reboot rescheduling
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

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

/**
 * Handles local reminder triggers (with discreet privacy wording support) and
 * reschedules active alarms after device reboot or app update.
 */
public class ReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL_ID = "periodical_local_reminders";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            ReminderScheduler.rescheduleAll(context);
            PeriodicalWidgetProvider.requestUpdate(context);
            return;
        }

        if (ReminderScheduler.ACTION_REMINDER_TRIGGER.equals(action)) {
            int type = intent.getIntExtra(ReminderScheduler.EXTRA_REMINDER_TYPE, ReminderScheduler.TYPE_PILL);
            int daysBefore = intent.getIntExtra(ReminderScheduler.EXTRA_DAYS_BEFORE, 2);
            showLocalNotification(context, type, daysBefore);
            // Reschedule next occurrence (e.g. tomorrow's daily pill reminder)
            ReminderScheduler.rescheduleAll(context);
        }
    }

    private void showLocalNotification(Context rawContext, int reminderType, int daysBefore) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(rawContext, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                return;
            }
        }

        Context ctx = AppLocaleManager.wrapContext(rawContext);
        NotificationManager nm = (NotificationManager) rawContext.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    ctx.getString(R.string.reminder_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription(ctx.getString(R.string.reminder_channel_desc));
            nm.createNotificationChannel(channel);
        }

        PreferenceUtils prefs = new PreferenceUtils(rawContext);
        boolean discreet = prefs.getBoolean("reminder_discreet", true);

        String title;
        String body;
        if (discreet) {
            title = ctx.getString(R.string.notif_discreet_title);
            body = ctx.getString(R.string.notif_discreet_body);
        } else {
            switch (reminderType) {
                case ReminderScheduler.TYPE_PERIOD:
                    title = ctx.getString(R.string.notif_period_title);
                    body = ctx.getString(R.string.notif_period_body, daysBefore);
                    break;
                case ReminderScheduler.TYPE_OVULATION:
                    title = ctx.getString(R.string.notif_ovulation_title);
                    body = ctx.getString(R.string.notif_ovulation_body);
                    break;
                case ReminderScheduler.TYPE_PILL:
                default:
                    title = ctx.getString(R.string.notif_pill_title);
                    body = ctx.getString(R.string.notif_pill_body);
                    break;
            }
        }

        Intent launchIntent = new Intent(rawContext, MainActivity.class);
        launchIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            piFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent contentIntent = PendingIntent.getActivity(rawContext, reminderType, launchIntent, piFlags);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(rawContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_today_black_32dp)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setVisibility(discreet
                        ? NotificationCompat.VISIBILITY_PUBLIC
                        : NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(contentIntent);

        nm.notify(reminderType, builder.build());
    }
}
