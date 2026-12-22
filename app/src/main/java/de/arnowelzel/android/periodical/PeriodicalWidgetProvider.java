/*
 * Minimal privacy-friendly home screen countdown AppWidget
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

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;

/**
 * Lightweight home screen widget showing cycle countdown or discreet neutral wording.
 */
public class PeriodicalWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (context == null || appWidgetIds == null || appWidgetIds.length == 0) {
            return;
        }
        Context localized = AppLocaleManager.wrapContext(context);
        PreferenceUtils prefs = new PreferenceUtils(context);
        boolean discreet = prefs.getBoolean("widget_discreet", true);

        CycleStatusSummary summary;
        PeriodicalDatabase db = new PeriodicalDatabase(context.getApplicationContext());
        try {
            db.loadCalculatedData();
            summary = db.getTodayStatusSummary();
        } finally {
            db.close();
        }

        String title = discreet
                ? localized.getString(R.string.widget_discreet_label)
                : localized.getString(R.string.app_name);
        String body = formatWidgetBody(localized, summary, discreet);

        Intent launchIntent = new Intent(context, MainActivity.class);
        launchIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getActivity(context, 3001, launchIntent, flags);

        for (int widgetId : appWidgetIds) {
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_periodical);
            views.setTextViewText(R.id.widget_title, title);
            views.setTextViewText(R.id.widget_body, body);
            views.setOnClickPendingIntent(R.id.widget_root, pi);
            appWidgetManager.updateAppWidget(widgetId, views);
        }
    }

    @NonNull
    private static String formatWidgetBody(
            @NonNull Context ctx,
            @NonNull CycleStatusSummary summary,
            boolean discreet
    ) {
        switch (summary.state) {
            case CycleStatusSummary.STATE_PAUSED:
                return discreet
                        ? ctx.getString(R.string.widget_discreet_paused)
                        : ctx.getString(R.string.status_banner_paused);
            case CycleStatusSummary.STATE_IN_PERIOD:
                return discreet
                        ? ctx.getString(R.string.widget_discreet_day, summary.periodDay)
                        : ctx.getString(R.string.status_banner_period_day, summary.periodDay, summary.cycleDay);
            case CycleStatusSummary.STATE_COUNTDOWN:
                return discreet
                        ? ctx.getString(R.string.widget_discreet_countdown, summary.daysUntilNextPeriod)
                        : ctx.getString(R.string.status_banner_countdown, summary.cycleDay, summary.daysUntilNextPeriod);
            case CycleStatusSummary.STATE_DUE_TODAY:
                return discreet
                        ? ctx.getString(R.string.widget_discreet_today)
                        : ctx.getString(R.string.status_banner_due_today, summary.cycleDay);
            case CycleStatusSummary.STATE_DELAYED:
                return discreet
                        ? ctx.getString(R.string.widget_discreet_delayed, summary.daysDelayed)
                        : ctx.getString(R.string.status_banner_delayed, summary.cycleDay, summary.daysDelayed);
            case CycleStatusSummary.STATE_NEED_MORE:
                return discreet
                        ? ctx.getString(R.string.widget_discreet_day, summary.cycleDay)
                        : ctx.getString(R.string.status_banner_need_more, summary.cycleDay);
            case CycleStatusSummary.STATE_NO_DATA:
            default:
                return ctx.getString(R.string.widget_no_data);
        }
    }

    public static void requestUpdate(@NonNull Context context) {
        try {
            Context appCtx = context.getApplicationContext();
            AppWidgetManager mgr = AppWidgetManager.getInstance(appCtx);
            ComponentName cn = new ComponentName(appCtx, PeriodicalWidgetProvider.class);
            int[] ids = mgr.getAppWidgetIds(cn);
            if (ids != null && ids.length > 0) {
                Intent intent = new Intent(appCtx, PeriodicalWidgetProvider.class);
                intent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
                intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
                appCtx.sendBroadcast(intent);
            }
        } catch (RuntimeException ignored) {
        }
    }
}
