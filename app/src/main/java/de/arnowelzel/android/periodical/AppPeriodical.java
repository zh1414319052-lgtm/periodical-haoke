/*
 * Periodical main application
 * Copyright (C) 2012-2025 Arno Welzel
 * Copyright (C) 2026 Haoke Community Optimization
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

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public class AppPeriodical extends Application {
    private int startedActivities = 0;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLocaleManager.wrapContext(base));
    }

    @Override
    public void onCreate() {
        super.onCreate();

        PreferenceUtils preferenceUtils = new PreferenceUtils(this);
        String storedLocale = AppLocaleManager.getStoredLocalePreference(this);
        String rawLocale = preferenceUtils.getString(AppLocaleManager.PREF_KEY_LOCALE, "");
        if (!storedLocale.equals(rawLocale)) {
            SharedPreferences.Editor editor = preferenceUtils.edit();
            editor.putString(AppLocaleManager.PREF_KEY_LOCALE, storedLocale);
            editor.apply();
        }

        AppLocaleManager.applyLocaleToResources(this);
        AppThemeManager.applySavedTheme(this);

        // Track foreground/background transitions for local privacy lock
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityStarted(@NonNull Activity activity) {
                startedActivities++;
            }

            @Override
            public void onActivityStopped(@NonNull Activity activity) {
                startedActivities = Math.max(0, startedActivities - 1);
                if (startedActivities == 0 && !activity.isChangingConfigurations()) {
                    PrivacyLockManager.onAppMovedToBackground();
                }
            }

            @Override
            public void onActivityCreated(@NonNull Activity a, @Nullable Bundle b) {
            }

            @Override
            public void onActivityResumed(@NonNull Activity a) {
            }

            @Override
            public void onActivityPaused(@NonNull Activity a) {
            }

            @Override
            public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle out) {
            }

            @Override
            public void onActivityDestroyed(@NonNull Activity a) {
            }
        });
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        AppLocaleManager.applyLocaleToResources(this);
    }
}
