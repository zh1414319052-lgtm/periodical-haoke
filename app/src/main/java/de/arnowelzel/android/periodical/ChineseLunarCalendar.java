/*
 * Lightweight offline Chinese lunar calendar & 24 solar terms calculator (1900-2100)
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

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

/**
 * Pure table-driven Chinese lunar date & 24 solar terms calculator covering 1900-2100.
 * Zero Android dependencies, fast enough to run per-month on UI thread with no perceptible latency.
 */
public final class ChineseLunarCalendar {
    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2100;

    // Bit encoding per lunar year (1900..2100):
    // bits 0..3: leap month (1..12, 0 if none)
    // bits 4..15: month 1..12 length (1 = 30 days, 0 = 29 days), bit 15 = month 1
    // bit 16: leap month length (1 = 30 days, 0 = 29 days)
    private static final int[] LUNAR_INFO = {
            0x04bd8, 0x04ae0, 0x0a570, 0x054d5, 0x0d260, 0x0d950, 0x16554, 0x056a0, 0x09ad0, 0x055d2,
            0x04ae0, 0x0a5b6, 0x0a4d0, 0x0d250, 0x1d255, 0x0b540, 0x0d6a0, 0x0ada2, 0x095b0, 0x14977,
            0x04970, 0x0a4b0, 0x0b4b5, 0x06a50, 0x06d40, 0x1ab54, 0x02b60, 0x09570, 0x052f2, 0x04970,
            0x06566, 0x0d4a0, 0x0ea50, 0x06e95, 0x05ad0, 0x02b60, 0x186e3, 0x092e0, 0x1c8d7, 0x0c950,
            0x0d4a0, 0x1d8a6, 0x0b550, 0x056a0, 0x1a5b4, 0x025d0, 0x092d0, 0x0d2b2, 0x0a950, 0x0b557,
            0x06ca0, 0x0b550, 0x15355, 0x04da0, 0x0a5b0, 0x14573, 0x052b0, 0x0a9a8, 0x0e950, 0x06aa0,
            0x0aea6, 0x0ab50, 0x04b60, 0x0aae4, 0x0a570, 0x05260, 0x0f263, 0x0d950, 0x05b57, 0x056a0,
            0x096d0, 0x04dd5, 0x04ad0, 0x0a4d0, 0x0d4d4, 0x0d250, 0x0d558, 0x0b540, 0x0b6a0, 0x195a6,
            0x095b0, 0x049b0, 0x0a974, 0x0a4b0, 0x0b27a, 0x06a50, 0x06d40, 0x0af46, 0x0ab60, 0x09570,
            0x04af5, 0x04970, 0x064b0, 0x074a3, 0x0ea50, 0x06b58, 0x055c0, 0x0ab60, 0x096d5, 0x092e0,
            0x0c960, 0x0d954, 0x0d4a0, 0x0da50, 0x07552, 0x056a0, 0x0abb7, 0x025d0, 0x092d0, 0x0cab5,
            0x0a950, 0x0b4a0, 0x0baa4, 0x0ad50, 0x055d9, 0x04ba0, 0x0a5b0, 0x15176, 0x052b0, 0x0a930,
            0x07954, 0x06aa0, 0x0ad50, 0x05b52, 0x04b60, 0x0a6e6, 0x0a4e0, 0x0d260, 0x0ea65, 0x0d530,
            0x05aa0, 0x076a3, 0x096d0, 0x04afb, 0x04ad0, 0x0a4d0, 0x1d0b6, 0x0d250, 0x0d520, 0x0dd45,
            0x0b5a0, 0x056d0, 0x055b2, 0x049b0, 0x0a577, 0x0a4b0, 0x0aa50, 0x1b255, 0x06d20, 0x0ada0,
            0x14b63, 0x09370, 0x049f8, 0x04970, 0x064b0, 0x168a6, 0x0ea50, 0x06b20, 0x1a6c4, 0x0aae0,
            0x0a2e0, 0x0d2e3, 0x0c960, 0x0d557, 0x0d4a0, 0x0da50, 0x05d55, 0x056a0, 0x0a6d0, 0x055d4,
            0x052d0, 0x0a9b8, 0x0a950, 0x0b4a0, 0x0b6a6, 0x0ad50, 0x055a0, 0x0aba4, 0x0a5b0, 0x052b0,
            0x0b273, 0x06930, 0x07337, 0x06aa0, 0x0ad50, 0x14b55, 0x04b60, 0x0a570, 0x054e4, 0x0d160,
            0x0e968, 0x0d520, 0x0daa0, 0x16aa6, 0x056d0, 0x04ae0, 0x0a9d4, 0x0a2d0, 0x0d150, 0x0f252,
            0x0d520
    };

    private static final String[] LUNAR_MONTH_NAMES = {
            "正月", "二月", "三月", "四月", "五月", "六月",
            "七月", "八月", "九月", "十月", "冬月", "腊月"
    };

    private static final String[] LUNAR_DAY_NAMES = {
            "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
            "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
            "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    };

    // 24 solar terms minute offsets from 1900-01-06 02:05 UTC (standard astronomical table)
    private static final int[] SOLAR_TERM_INFO = {
            0, 21208, 42467, 63836, 85337, 107014,
            128867, 150921, 173149, 195551, 218072, 240693,
            263343, 285989, 308563, 331033, 353350, 375494,
            397447, 419210, 440795, 462224, 483532, 504758
    };

    private static final String[] SOLAR_TERM_NAMES = {
            "小寒", "大寒", "立春", "雨水", "惊蛰", "春分",
            "清明", "谷雨", "立夏", "小满", "芒种", "夏至",
            "小暑", "大暑", "立秋", "处暑", "白露", "秋分",
            "寒露", "霜降", "立冬", "小雪", "大雪", "冬至"
    };

    private static final long BASE_UTC_MILLIS;
    private static final long SOLAR_TERM_BASE_MILLIS;

    static {
        GregorianCalendar base = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        base.clear();
        base.set(1900, Calendar.JANUARY, 31, 0, 0, 0);
        BASE_UTC_MILLIS = base.getTimeInMillis();

        GregorianCalendar termBase = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        termBase.clear();
        termBase.set(1900, Calendar.JANUARY, 6, 2, 5, 0);
        SOLAR_TERM_BASE_MILLIS = termBase.getTimeInMillis();
    }

    private ChineseLunarCalendar() {
    }

    /**
     * Get compact display label for a calendar cell:
     * Solar term takes priority (e.g. "冬至"), then 1st day of lunar month (e.g. "冬月" / "闰六"),
     * otherwise lunar day (e.g. "十四"). Returns "" if year outside [1900, 2100].
     */
    @NonNull
    public static String getCompactLabel(int year, int month1Based, int dayOfMonth) {
        if (year < MIN_YEAR || year > MAX_YEAR) {
            return "";
        }

        String term = getSolarTerm(year, month1Based, dayOfMonth);
        if (!term.isEmpty()) {
            return term;
        }

        GregorianCalendar target = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        target.clear();
        target.set(year, month1Based - 1, dayOfMonth, 0, 0, 0);
        int offset = (int) ((target.getTimeInMillis() - BASE_UTC_MILLIS) / 86400000L);
        if (offset < 0) {
            return "";
        }

        int lunarYear = MIN_YEAR;
        int daysInYear;
        while (lunarYear <= MAX_YEAR) {
            daysInYear = getLunarYearDays(lunarYear);
            if (offset < daysInYear) {
                break;
            }
            offset -= daysInYear;
            lunarYear++;
        }
        if (lunarYear > MAX_YEAR) {
            return "";
        }

        int leapMonth = getLeapMonth(lunarYear);
        boolean isLeap = false;
        int lunarMonth = 1;
        while (lunarMonth <= 12) {
            int daysInMonth;
            if (leapMonth > 0 && lunarMonth == leapMonth + 1 && !isLeap) {
                lunarMonth--;
                isLeap = true;
                daysInMonth = getLeapMonthDays(lunarYear);
            } else {
                daysInMonth = getMonthDays(lunarYear, lunarMonth);
            }

            if (offset < daysInMonth) {
                break;
            }
            offset -= daysInMonth;
            if (isLeap && lunarMonth == leapMonth) {
                isLeap = false;
            }
            lunarMonth++;
        }

        int lunarDay = offset + 1;
        if (lunarDay == 1 && lunarMonth >= 1 && lunarMonth <= 12) {
            return isLeap ? ("闰" + LUNAR_MONTH_NAMES[lunarMonth - 1]) : LUNAR_MONTH_NAMES[lunarMonth - 1];
        }
        if (lunarDay >= 1 && lunarDay <= 30) {
            return LUNAR_DAY_NAMES[lunarDay - 1];
        }
        return "";
    }

    @NonNull
    public static String getSolarTerm(int year, int month1Based, int dayOfMonth) {
        if (year < MIN_YEAR || year > MAX_YEAR) {
            return "";
        }
        int baseTermIdx = (month1Based - 1) * 2;
        for (int i = 0; i < 2; i++) {
            int idx = baseTermIdx + i;
            if (getSolarTermDayOfMonth(year, idx) == dayOfMonth) {
                return SOLAR_TERM_NAMES[idx];
            }
        }
        return "";
    }

    private static int getSolarTermDayOfMonth(int year, int termIndex) {
        long millis = (long) (31556925974.7 * (year - 1900))
                + (long) SOLAR_TERM_INFO[termIndex] * 60000L
                + SOLAR_TERM_BASE_MILLIS;
        GregorianCalendar cal = new GregorianCalendar(TimeZone.getTimeZone("GMT+8"));
        cal.setTimeInMillis(millis);
        return cal.get(Calendar.DAY_OF_MONTH);
    }

    private static int getLunarYearDays(int year) {
        int sum = 348;
        int info = LUNAR_INFO[year - MIN_YEAR];
        for (int mask = 0x8000; mask > 0x8; mask >>= 1) {
            if ((info & mask) != 0) {
                sum += 1;
            }
        }
        return sum + getLeapMonthDays(year);
    }

    private static int getLeapMonth(int year) {
        return LUNAR_INFO[year - MIN_YEAR] & 0xf;
    }

    private static int getLeapMonthDays(int year) {
        if (getLeapMonth(year) != 0) {
            return (LUNAR_INFO[year - MIN_YEAR] & 0x10000) != 0 ? 30 : 29;
        }
        return 0;
    }

    private static int getMonthDays(int year, int month) {
        return (LUNAR_INFO[year - MIN_YEAR] & (0x10000 >> month)) != 0 ? 30 : 29;
    }
}
