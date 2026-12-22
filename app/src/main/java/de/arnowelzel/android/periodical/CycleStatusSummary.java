/*
 * Pure cycle status & countdown calculator for status banner, reminders, and widget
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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.GregorianCalendar;

/**
 * Pure computation of today's cycle state (paused, no data, in period, countdown, due today,
 * delayed, or need more cycles). Shared by the main banner, widget, and local reminders.
 */
public final class CycleStatusSummary {
    public static final int STATE_PAUSED = 0;
    public static final int STATE_NO_DATA = 1;
    public static final int STATE_IN_PERIOD = 2;
    public static final int STATE_COUNTDOWN = 3;
    public static final int STATE_DUE_TODAY = 4;
    public static final int STATE_DELAYED = 5;
    public static final int STATE_NEED_MORE = 6;

    public final int state;
    public final int cycleDay;
    public final int periodDay;
    public final int daysUntilNextPeriod;
    public final int daysDelayed;
    @Nullable
    public final GregorianCalendar estimatedNextPeriodStart;

    public CycleStatusSummary(
            int state,
            int cycleDay,
            int periodDay,
            int daysUntilNextPeriod,
            int daysDelayed,
            @Nullable GregorianCalendar estimatedNextPeriodStart
    ) {
        this.state = state;
        this.cycleDay = cycleDay;
        this.periodDay = periodDay;
        this.daysUntilNextPeriod = daysUntilNextPeriod;
        this.daysDelayed = daysDelayed;
        this.estimatedNextPeriodStart = estimatedNextPeriodStart;
    }

    /**
     * Compute today's status purely from latest period start, today's confirmed-period status,
     * cycle average, and pause flag.
     */
    @NonNull
    public static CycleStatusSummary compute(
            boolean predictionPaused,
            @Nullable GregorianCalendarExt today,
            @Nullable GregorianCalendarExt latestPeriodStart,
            boolean todayIsConfirmedPeriod,
            int todayPeriodDay,
            boolean hasCycleStats,
            int cycleAverage
    ) {
        if (predictionPaused) {
            return new CycleStatusSummary(STATE_PAUSED, 0, 0, 0, 0, null);
        }
        if (latestPeriodStart == null || today == null) {
            return new CycleStatusSummary(STATE_NO_DATA, 0, 0, 0, 0, null);
        }

        int diffFromStart = latestPeriodStart.diffDayPeriods(today);
        if (diffFromStart < 0) {
            // Latest logged period is in the future relative to today
            return new CycleStatusSummary(STATE_NO_DATA, 0, 0, 0, 0, null);
        }
        int cycleDay = diffFromStart + 1;

        if (todayIsConfirmedPeriod) {
            int pDay = todayPeriodDay > 0 ? todayPeriodDay : cycleDay;
            return new CycleStatusSummary(STATE_IN_PERIOD, cycleDay, pDay, 0, 0, null);
        }

        if (!hasCycleStats || cycleAverage <= 0) {
            return new CycleStatusSummary(STATE_NEED_MORE, cycleDay, 0, 0, 0, null);
        }

        GregorianCalendar nextStart = new GregorianCalendar();
        nextStart.setTime(latestPeriodStart.getTime());
        nextStart.add(GregorianCalendar.DATE, cycleAverage);

        int daysRemaining = cycleAverage - diffFromStart;
        if (daysRemaining > 0) {
            return new CycleStatusSummary(STATE_COUNTDOWN, cycleDay, 0, daysRemaining, 0, nextStart);
        } else if (daysRemaining == 0) {
            return new CycleStatusSummary(STATE_DUE_TODAY, cycleDay, 0, 0, 0, nextStart);
        } else {
            return new CycleStatusSummary(STATE_DELAYED, cycleDay, 0, 0, -daysRemaining, nextStart);
        }
    }
}
