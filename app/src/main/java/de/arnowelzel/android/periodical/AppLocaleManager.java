/*
 * Periodical primary-language locale manager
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

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;

/**
 * Deterministic Chinese/English locale resolver strictly driven by the
 * first entry in the system preferred language list unless explicitly
 * overridden in Preferences ("zh" or "en").
 */
public final class AppLocaleManager {
    public static final String PREF_KEY_LOCALE = "locale";
    public static final String MODE_SYSTEM = "system";
    public static final String TAG_ZH_CN = "zh-CN";
    public static final String TAG_EN = "en";

    private AppLocaleManager() {
    }

    /**
     * Pure deterministic language selector for unit tests and runtime.
     *
     * Rules:
     * - Explicit user override "zh" -> Simplified Chinese ("zh-CN").
     * - Explicit user override "en" -> English ("en").
     * - Otherwise ("system", empty, or legacy/unsupported value): inspect ONLY
     *   the FIRST language tag in {@code systemLanguageTags}. Never scan secondary
     *   candidates.
     *   - Primary language subtag == "zh" (any region/script: zh, zh-CN, zh-SG,
     *     zh-TW, zh-HK, zh-Hans, zh-Hant, etc.) -> Simplified Chinese ("zh-CN").
     *   - "en" or any non-zh language or missing -> English ("en").
     */
    @NonNull
    public static String resolveLanguageTag(
            @Nullable List<String> systemLanguageTags,
            @Nullable String userPreference
    ) {
        String pref = normalizeTag(userPreference);
        if (pref.equals("zh") || pref.startsWith("zh-")) {
            return TAG_ZH_CN;
        }
        if (pref.equals("en") || pref.startsWith("en-")) {
            return TAG_EN;
        }

        if (systemLanguageTags == null || systemLanguageTags.isEmpty()) {
            return TAG_EN;
        }

        String primary = normalizeTag(systemLanguageTags.get(0));
        if (primary.isEmpty()) {
            return TAG_EN;
        }

        String primarySubtag = extractPrimaryLanguageSubtag(primary);
        if ("zh".equals(primarySubtag)) {
            return TAG_ZH_CN;
        }
        return TAG_EN;
    }

    @NonNull
    static String normalizeTag(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().replace('_', '-').toLowerCase(Locale.ROOT);
    }

    @NonNull
    static String extractPrimaryLanguageSubtag(@NonNull String normalizedTag) {
        int dash = normalizedTag.indexOf('-');
        if (dash >= 0) {
            return normalizedTag.substring(0, dash);
        }
        return normalizedTag;
    }

    /**
     * Read the real system preferred language list from Resources.getSystem(),
     * unaffected by any app-level locale override.
     */
    @NonNull
    public static List<String> getSystemPreferredLanguageTags() {
        List<String> tags = new ArrayList<>();
        try {
            Configuration sysConfig = Resources.getSystem().getConfiguration();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                LocaleList list = sysConfig.getLocales();
                for (int i = 0; i < list.size(); i++) {
                    Locale loc = list.get(i);
                    if (loc != null) {
                        tags.add(loc.toLanguageTag());
                    }
                }
            } else {
                @SuppressWarnings("deprecation")
                Locale loc = sysConfig.locale;
                if (loc != null) {
                    tags.add(loc.toLanguageTag());
                }
            }
        } catch (Throwable ignored) {
            // Fallback to English in resolveLanguageTag when system list is unavailable
        }
        return tags;
    }

    /**
     * Normalize stored preference value to one of "system", "zh", "en".
     */
    @NonNull
    public static String getStoredLocalePreference(@NonNull Context context) {
        try {
            PreferenceUtils prefs = new PreferenceUtils(context);
            String raw = prefs.getString(PREF_KEY_LOCALE, MODE_SYSTEM);
            if (raw == null || raw.trim().isEmpty()) {
                return MODE_SYSTEM;
            }
            String norm = normalizeTag(raw);
            if (norm.equals("zh") || norm.startsWith("zh-")) {
                return "zh";
            }
            if (norm.equals("en") || norm.startsWith("en-")) {
                return "en";
            }
            return MODE_SYSTEM;
        } catch (Throwable ignored) {
            return MODE_SYSTEM;
        }
    }

    @NonNull
    public static String getResolvedLanguageTag(@NonNull Context context) {
        return resolveLanguageTag(
                getSystemPreferredLanguageTags(),
                getStoredLocalePreference(context)
        );
    }

    @NonNull
    public static Locale getResolvedLocale(@NonNull Context context) {
        String tag = getResolvedLanguageTag(context);
        return TAG_ZH_CN.equals(tag) ? Locale.SIMPLIFIED_CHINESE : Locale.ENGLISH;
    }

    public static boolean isChinese(@NonNull Context context) {
        return TAG_ZH_CN.equals(getResolvedLanguageTag(context));
    }

    /**
     * Wrap a base Context with the resolved Locale configuration.
     */
    @NonNull
    public static Context wrapContext(@NonNull Context base) {
        Locale target = getResolvedLocale(base);
        Locale.setDefault(target);

        // Create a fresh empty Configuration so uiMode (DayNight) & fontScale stay dynamically inherited!
        Configuration config = new Configuration();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            LocaleList localeList = new LocaleList(target);
            LocaleList.setDefault(localeList);
            config.setLocales(localeList);
            config.setLocale(target);
        } else {
            config.setLocale(target);
        }
        config.setLayoutDirection(target);
        return base.createConfigurationContext(config);
    }

    /**
     * Re-apply resolved locale directly onto an existing Context's Resources.
     * Used after WebView inflation to counter Chromium issue 37113860 without
     * constructing throwaway WebViews.
     */
    @SuppressWarnings("deprecation")
    public static void applyLocaleToResources(@NonNull Context context) {
        Locale target = getResolvedLocale(context);
        Locale.setDefault(target);
        Resources res = context.getResources();
        Configuration config = new Configuration(res.getConfiguration());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            LocaleList localeList = new LocaleList(target);
            LocaleList.setDefault(localeList);
            config.setLocales(localeList);
            config.setLocale(target);
        } else {
            config.setLocale(target);
        }
        config.setLayoutDirection(target);
        res.updateConfiguration(config, res.getDisplayMetrics());
    }

    /**
     * Format year + month naturally for Simplified Chinese or English.
     */
    @NonNull
    public static String formatMonthYear(@NonNull Context context, @NonNull GregorianCalendar cal) {
        Locale locale = getResolvedLocale(context);
        if (TAG_ZH_CN.equals(getResolvedLanguageTag(context))) {
            int year = cal.get(GregorianCalendar.YEAR);
            int month = cal.get(GregorianCalendar.MONTH) + 1;
            return String.format(Locale.SIMPLIFIED_CHINESE, "%d年%d月", year, month);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("LLLL yyyy", locale);
            return fmt.format(cal.toZonedDateTime());
        }
        SimpleDateFormat fmt = new SimpleDateFormat("MMMM yyyy", locale);
        return fmt.format(cal.getTime());
    }

    @NonNull
    public static String formatDateMedium(@NonNull Context context, @NonNull Date date) {
        Locale locale = getResolvedLocale(context);
        if (TAG_ZH_CN.equals(getResolvedLanguageTag(context))) {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.SIMPLIFIED_CHINESE);
            return fmt.format(date);
        }
        return DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(date);
    }

    @NonNull
    public static String formatDateLong(@NonNull Context context, @NonNull Date date) {
        Locale locale = getResolvedLocale(context);
        if (TAG_ZH_CN.equals(getResolvedLanguageTag(context))) {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy年M月d日", Locale.SIMPLIFIED_CHINESE);
            return fmt.format(date);
        }
        return DateFormat.getDateInstance(DateFormat.LONG, locale).format(date);
    }
}
