/*
 * Base Activity with primary-language lifecycle, Privacy Lock & Edge-to-Edge WindowInsets
 * Copyright (C) 2026 Haoke Community Optimization (based on Periodical by Arno Welzel)
 *
 * This code is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package de.arnowelzel.android.periodical;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/**
 * Shared Activity base that enforces:
 * 1. Deterministic primary-language Context wrapping without freezing uiMode (DayNight).
 * 2. Automatic recreation when system primary language or theme preference changes.
 * 3. Privacy screen security (FLAG_SECURE) and local PIN/biometric unlock gate.
 * 4. Seamless full-bleed Edge-to-Edge WindowInsets across Android 6-17 (transparent status & nav bars).
 */
public abstract class BaseLocaleActivity extends AppCompatActivity {
    private String appliedLocaleTag;
    private String appliedThemeMode;

    protected boolean requiresPrivacyLockCheck() {
        return true;
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        AppThemeManager.applySavedTheme(this);
        appliedLocaleTag = AppLocaleManager.getResolvedLanguageTag(this);
        appliedThemeMode = AppThemeManager.getSavedThemeMode(this);
        super.onCreate(savedInstanceState);
        PrivacyLockManager.applyScreenSecurity(this);
        configureSystemBarAppearance();
    }

    @Override
    protected void onResume() {
        super.onResume();
        PrivacyLockManager.applyScreenSecurity(this);

        String currentLocaleTag = AppLocaleManager.getResolvedLanguageTag(this);
        String currentThemeMode = AppThemeManager.getSavedThemeMode(this);
        if (!currentLocaleTag.equals(appliedLocaleTag) || !currentThemeMode.equals(appliedThemeMode)) {
            appliedLocaleTag = currentLocaleTag;
            appliedThemeMode = currentThemeMode;
            AppThemeManager.applyThemeMode(currentThemeMode);
            recreate();
            return;
        }

        if (requiresPrivacyLockCheck() && PrivacyLockManager.shouldRequireUnlock(this)) {
            Intent lockIntent = new Intent(this, LockScreenActivity.class);
            lockIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(lockIntent);
        }
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        AppLocaleManager.applyLocaleToResources(this);
        configureSystemBarAppearance();
    }

    @SuppressWarnings("deprecation")
    protected void configureSystemBarAppearance() {
        Window window = getWindow();
        WindowCompat.setDecorFitsSystemWindows(window, false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.setNavigationBarContrastEnforced(false);
            window.setStatusBarContrastEnforced(false);
        }
        boolean isNight = AppThemeManager.isNightModeActive(this);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(window, window.getDecorView());
        if (controller != null) {
            // Style D header floats transparently over pastel dawn mist (light) or twilight mist (dark)
            controller.setAppearanceLightStatusBars(!isNight);
            controller.setAppearanceLightNavigationBars(!isNight);
        }
    }

    protected void applySystemBarInsets(@NonNull View root, @Nullable View toolbar, @Nullable View content) {
        final int toolbarInitialTop = toolbar != null ? toolbar.getPaddingTop() : 0;
        final int contentInitialLeft = content != null ? content.getPaddingLeft() : 0;
        final int contentInitialRight = content != null ? content.getPaddingRight() : 0;
        final int contentInitialBottom = content != null ? content.getPaddingBottom() : 0;

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            if (toolbar != null) {
                toolbar.setPadding(
                        toolbar.getPaddingLeft(),
                        toolbarInitialTop + bars.top,
                        toolbar.getPaddingRight(),
                        toolbar.getPaddingBottom()
                );
            }
            if (content != null) {
                content.setPadding(
                        contentInitialLeft + bars.left,
                        content.getPaddingTop(),
                        contentInitialRight + bars.right,
                        contentInitialBottom + bars.bottom
                );
            }
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(root);
    }
}
