/*
 * Periodical theme mode manager (Follow System / Light / Dark)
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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;

/**
 * Manages Light / Dark / Follow-System theme selection.
 */
public final class AppThemeManager {
    public static final String PREF_KEY_THEME = "theme_mode";
    public static final String THEME_SYSTEM = "system";
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";

    private AppThemeManager() {
    }

    @NonNull
    public static String normalizeThemeMode(@Nullable String raw) {
        if (THEME_LIGHT.equals(raw)) {
            return THEME_LIGHT;
        }
        if (THEME_DARK.equals(raw)) {
            return THEME_DARK;
        }
        return THEME_SYSTEM;
    }

    @NonNull
    public static String getSavedThemeMode(@NonNull Context context) {
        try {
            PreferenceUtils prefs = new PreferenceUtils(context);
            return normalizeThemeMode(prefs.getString(PREF_KEY_THEME, THEME_SYSTEM));
        } catch (Throwable ignored) {
            return THEME_SYSTEM;
        }
    }

    public static int toNightMode(@Nullable String themeMode) {
        String mode = normalizeThemeMode(themeMode);
        if (THEME_LIGHT.equals(mode)) {
            return AppCompatDelegate.MODE_NIGHT_NO;
        }
        if (THEME_DARK.equals(mode)) {
            return AppCompatDelegate.MODE_NIGHT_YES;
        }
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }

    public static void applySavedTheme(@NonNull Context context) {
        applyThemeMode(getSavedThemeMode(context));
    }

    public static void applyThemeMode(@Nullable String themeMode) {
        int desired = toNightMode(themeMode);
        if (AppCompatDelegate.getDefaultNightMode() != desired) {
            AppCompatDelegate.setDefaultNightMode(desired);
        }
    }

    public static boolean isNightModeActive(@NonNull Context context) {
        int nightMask = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return nightMask == Configuration.UI_MODE_NIGHT_YES;
    }
}
