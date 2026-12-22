/*
 * Local-only Privacy PIN / Biometric Lock & Screen Security Manager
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

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

/**
 * Manages device-local privacy PIN (salted SHA-256, never written to backup DB),
 * biometric unlock flag, FLAG_SECURE screenshot/recents protection, and foreground lock state.
 */
public final class PrivacyLockManager {
    private static final String PREFS_SECURITY = "periodical_local_security";
    private static final String KEY_PIN_SALT = "pin_salt";
    private static final String KEY_PIN_HASH = "pin_hash";

    public static final String PREF_LOCK_ENABLED = "privacy_lock_enabled";
    public static final String PREF_BIOMETRIC_ENABLED = "privacy_biometric_enabled";
    public static final String PREF_SCREEN_SECURE = "privacy_screen_secure";

    private static final long BACKGROUND_RELOCK_GRACE_MS = 10_000L;

    private static volatile boolean sessionUnlocked = false;
    private static volatile long backgroundedElapsedMs = 0L;
    private static volatile boolean suppressNextLock = false;

    private PrivacyLockManager() {
    }

    private static SharedPreferences getSecurityPrefs(@NonNull Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_SECURITY, Context.MODE_PRIVATE);
    }

    public static boolean isLockEnabled(@NonNull Context context) {
        return new PreferenceUtils(context).getBoolean(PREF_LOCK_ENABLED, false) && hasPin(context);
    }

    public static boolean hasPin(@NonNull Context context) {
        SharedPreferences sp = getSecurityPrefs(context);
        String hash = sp.getString(KEY_PIN_HASH, "");
        String salt = sp.getString(KEY_PIN_SALT, "");
        return hash != null && !hash.isEmpty() && salt != null && !salt.isEmpty();
    }

    public static boolean isValidPinFormat(@Nullable String pin) {
        if (pin == null || pin.length() < 4 || pin.length() > 8) {
            return false;
        }
        for (int i = 0; i < pin.length(); i++) {
            char c = pin.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    public static void savePin(@NonNull Context context, @NonNull String pin) {
        byte[] saltBytes = new byte[16];
        new SecureRandom().nextBytes(saltBytes);
        String saltHex = toHex(saltBytes);
        String hashHex = hashPinWithSalt(pin, saltHex);

        getSecurityPrefs(context).edit()
                .putString(KEY_PIN_SALT, saltHex)
                .putString(KEY_PIN_HASH, hashHex)
                .apply();
        new PreferenceUtils(context).edit()
                .putBoolean(PREF_LOCK_ENABLED, true)
                .apply();
        sessionUnlocked = true;
        backgroundedElapsedMs = 0L;
    }

    public static boolean verifyPin(@NonNull Context context, @Nullable String candidatePin) {
        if (candidatePin == null || candidatePin.isEmpty()) {
            return false;
        }
        SharedPreferences sp = getSecurityPrefs(context);
        String saltHex = sp.getString(KEY_PIN_SALT, "");
        String expectedHash = sp.getString(KEY_PIN_HASH, "");
        if (saltHex == null || saltHex.isEmpty() || expectedHash == null || expectedHash.isEmpty()) {
            return false;
        }
        String actualHash = hashPinWithSalt(candidatePin, saltHex);
        return constantTimeEquals(expectedHash, actualHash);
    }

    public static void disableLock(@NonNull Context context) {
        new PreferenceUtils(context).edit()
                .putBoolean(PREF_LOCK_ENABLED, false)
                .apply();
        sessionUnlocked = true;
        backgroundedElapsedMs = 0L;
    }

    public static boolean isBiometricEnabled(@NonNull Context context) {
        return new PreferenceUtils(context).getBoolean(PREF_BIOMETRIC_ENABLED, true);
    }

    public static boolean isScreenSecureEnabled(@NonNull Context context) {
        return new PreferenceUtils(context).getBoolean(PREF_SCREEN_SECURE, false);
    }

    public static void applyScreenSecurity(@NonNull Activity activity) {
        if (isScreenSecureEnabled(activity)) {
            activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    /**
     * Suppress the next background relock transition (e.g. right before opening SAF picker).
     */
    public static void suppressNextLockOnce() {
        suppressNextLock = true;
    }

    public static void onAppMovedToBackground() {
        if (suppressNextLock) {
            suppressNextLock = false;
            return;
        }
        backgroundedElapsedMs = SystemClock.elapsedRealtime();
    }

    public static void markUnlocked() {
        sessionUnlocked = true;
        backgroundedElapsedMs = 0L;
    }

    public static boolean shouldRequireUnlock(@NonNull Context context) {
        if (!isLockEnabled(context)) {
            return false;
        }
        if (!sessionUnlocked) {
            return true;
        }
        if (backgroundedElapsedMs > 0L) {
            long away = SystemClock.elapsedRealtime() - backgroundedElapsedMs;
            if (away >= BACKGROUND_RELOCK_GRACE_MS) {
                sessionUnlocked = false;
                return true;
            }
            backgroundedElapsedMs = 0L;
        }
        return false;
    }

    @NonNull
    static String hashPinWithSalt(@NonNull String pin, @NonNull String saltHex) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] input = (saltHex + ":" + pin).getBytes(StandardCharsets.UTF_8);
            byte[] digest = md.digest(input);
            // Key stretching (1000 rounds) for local PIN brute-force hardening
            for (int i = 0; i < 1000; i++) {
                md.reset();
                md.update(digest);
                md.update(saltHex.getBytes(StandardCharsets.UTF_8));
                digest = md.digest();
            }
            return toHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static boolean constantTimeEquals(@NonNull String a, @NonNull String b) {
        if (a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }

    @NonNull
    private static String toHex(@NonNull byte[] bytes) {
        char[] hexChars = "0123456789abcdef".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = hexChars[v >>> 4];
            out[i * 2 + 1] = hexChars[v & 0x0F];
        }
        return new String(out);
    }
}
