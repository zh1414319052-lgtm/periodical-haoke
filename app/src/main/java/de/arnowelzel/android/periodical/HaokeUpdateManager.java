/*
 * Haoke Signed Client Update Lifecycle Manager & Frosted Update Dialog
 * Copyright (C) 2026 Haoke Community Optimization
 *
 * This code is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package de.arnowelzel.android.periodical;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Owns single-flight HTTPS checking, bounded foreground retries (1m then 5m), local state storage,
 * and frosted Style D presentation of verified Haoke signed updates.
 * Zero health/cycle data leaves the device; no redirects, no cookies, no background polling.
 */
public final class HaokeUpdateManager {
    private static final String PREFS_UPDATES = "haoke_client_updates_v2";
    private static final String KEY_LAST_CHECK = "last_check_at";
    private static final String KEY_REV = "cp_revision";
    private static final String KEY_DIGEST = "cp_digest";
    private static final String KEY_MAX_VER = "cp_max_ver";
    private static final String KEY_PROMPTED_VER = "prompted_ver";
    private static final String KEY_IGNORED_VER = "ignored_ver";
    private static final String KEY_SNOOZED_VER = "snoozed_ver";
    private static final String KEY_SNOOZED_UNTIL = "snoozed_until";

    private static final long RETRY_DELAY_1_MS = 60_000L;
    private static final long RETRY_DELAY_2_MS = 300_000L;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean IN_FLIGHT = new AtomicBoolean(false);
    private static final AtomicInteger GENERATION = new AtomicInteger(0);

    private static int foregroundRetryCount = 0;
    @Nullable
    private static Runnable pendingRetryRunnable;

    private HaokeUpdateManager() {
    }

    public static void cancelForegroundWork() {
        GENERATION.incrementAndGet();
        if (pendingRetryRunnable != null) {
            MAIN_HANDLER.removeCallbacks(pendingRetryRunnable);
            pendingRetryRunnable = null;
        }
    }

    public static void onHomeForegroundSettled(@NonNull Activity activity) {
        foregroundRetryCount = 0;
        checkUpdates(activity, false);
    }

    public static void checkManually(@NonNull Activity activity) {
        Toast.makeText(activity, R.string.update_checking, Toast.LENGTH_SHORT).show();
        checkUpdates(activity, true);
    }

    private static void checkUpdates(@NonNull Activity activity, boolean manual) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (!IN_FLIGHT.compareAndSet(false, true)) {
            return;
        }

        final Context appContext = activity.getApplicationContext();
        final WeakReference<Activity> activityRef = new WeakReference<>(activity);
        final int gen = GENERATION.get();

        EXECUTOR.execute(() -> {
            try {
                SharedPreferences sp = getScopedPrefs(appContext);
                long now = System.currentTimeMillis();
                long lastCheck = sp.getLong(KEY_LAST_CHECK, 0L);
                if (!manual && lastCheck > 0L && now >= lastCheck
                        && (now - lastCheck) < HaokeUpdateClient.AUTOMATIC_INTERVAL_MS) {
                    return;
                }
                sp.edit().putLong(KEY_LAST_CHECK, now).apply();

                HaokeUpdateClient.Config config = buildRuntimeConfig(appContext);
                HaokeUpdateClient.DeviceInfo device = buildDeviceInfo(appContext);
                if (config == null || device == null) {
                    if (manual) postToast(activityRef, R.string.update_check_failed);
                    return;
                }

                String envelopeJson = fetchHttpsStrict(config.buildFeedUrl());
                HaokeUpdateClient.Checkpoint prevCp = readCheckpoint(sp);
                HaokeUpdateClient.VerificationReceipt receipt =
                        HaokeUpdateClient.verifyEnvelope(envelopeJson, config, device, prevCp, System.currentTimeMillis());
                saveCheckpoint(sp, receipt.nextCheckpoint);

                if (gen != GENERATION.get()) {
                    return;
                }

                if (receipt.availability == HaokeUpdateClient.Availability.AVAILABLE && receipt.offer != null) {
                    HaokeUpdateClient.PromptMemory mem = readPromptMemory(sp);
                    if (!manual && mem.isSuppressed(receipt.offer.versionCode, System.currentTimeMillis())) {
                        return;
                    }
                    final HaokeUpdateClient.ReleaseOffer offer = receipt.offer;
                    MAIN_HANDLER.post(() -> {
                        Activity host = activityRef.get();
                        if (host == null || host.isFinishing() || host.isDestroyed() || gen != GENERATION.get()) {
                            return;
                        }
                        presentUpdateDialog(host, sp, offer, manual);
                    });
                } else if (manual) {
                    int msgRes = (receipt.availability == HaokeUpdateClient.Availability.CURRENT)
                            ? R.string.update_up_to_date
                            : R.string.update_not_available;
                    postToast(activityRef, msgRes);
                }
            } catch (Exception e) {
                if (gen != GENERATION.get()) {
                    return;
                }
                if (manual) {
                    postToast(activityRef, R.string.update_check_failed);
                } else {
                    scheduleBoundedRetry(activityRef, gen);
                }
            } finally {
                IN_FLIGHT.set(false);
            }
        });
    }

    private static void scheduleBoundedRetry(@NonNull WeakReference<Activity> activityRef, int gen) {
        MAIN_HANDLER.post(() -> {
            if (gen != GENERATION.get() || foregroundRetryCount >= 2) {
                return;
            }
            Activity host = activityRef.get();
            if (host == null || host.isFinishing() || host.isDestroyed()) {
                return;
            }
            long delay = foregroundRetryCount == 0 ? RETRY_DELAY_1_MS : RETRY_DELAY_2_MS;
            foregroundRetryCount++;
            if (pendingRetryRunnable != null) {
                MAIN_HANDLER.removeCallbacks(pendingRetryRunnable);
            }
            pendingRetryRunnable = () -> {
                Activity a = activityRef.get();
                if (a != null && !a.isFinishing() && !a.isDestroyed() && gen == GENERATION.get()) {
                    checkUpdates(a, false);
                }
            };
            MAIN_HANDLER.postDelayed(pendingRetryRunnable, delay);
        });
    }

    private static void presentUpdateDialog(
            @NonNull Activity activity,
            @NonNull SharedPreferences sp,
            @NonNull HaokeUpdateClient.ReleaseOffer offer,
            boolean manual
    ) {
        if (System.currentTimeMillis() >= offer.expiresAtMs) {
            return;
        }
        // Persist promptedVersionCode strictly at the synchronous UI presentation boundary
        if (!manual) {
            sp.edit()
                    .putInt(KEY_PROMPTED_VER, offer.versionCode)
                    .remove(KEY_SNOOZED_VER)
                    .putLong(KEY_SNOOZED_UNTIL, 0L)
                    .apply();
        }

        boolean zh = AppLocaleManager.isChinese(activity);
        String notes = zh ? offer.notesZh : offer.notesEn;
        if (notes.isEmpty()) {
            notes = zh ? offer.notesEn : offer.notesZh;
        }
        String header = activity.getString(R.string.update_dialog_current_version,
                BuildConfig.VERSION_NAME, offer.versionName);
        String body = notes.isEmpty() ? header : (header + "\n\n" + notes);

        new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.update_dialog_title, offer.versionName))
                .setMessage(body)
                .setPositiveButton(R.string.update_action_open, (d, which) -> {
                    openVerifiedExternalPage(activity, offer.pageUrl);
                })
                .setNeutralButton(R.string.update_action_later, (d, which) -> {
                    sp.edit()
                            .putInt(KEY_SNOOZED_VER, offer.versionCode)
                            .putLong(KEY_SNOOZED_UNTIL, System.currentTimeMillis() + HaokeUpdateClient.DAY_MS)
                            .apply();
                })
                .setNegativeButton(R.string.update_action_ignore, (d, which) -> {
                    sp.edit()
                            .putInt(KEY_IGNORED_VER, offer.versionCode)
                            .apply();
                })
                .show();
    }

    private static void openVerifiedExternalPage(@NonNull Activity activity, @NonNull String pageUrl) {
        if (!pageUrl.startsWith("https://haoke.org/")) {
            return;
        }
        try {
            PrivacyLockManager.suppressNextLockOnce();
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(pageUrl));
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.browser_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    @NonNull
    private static String fetchHttpsStrict(@NonNull String urlString) throws IOException, HaokeUpdateClient.UpdateException {
        URL url = new URL(urlString);
        if (!"https".equalsIgnoreCase(url.getProtocol()) || !"haoke.org".equalsIgnoreCase(url.getHost())) {
            throw new HaokeUpdateClient.UpdateException("UNTRUSTED_URL");
        }
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setUseCaches(false);
            conn.setConnectTimeout(HaokeUpdateClient.TIMEOUT_MS);
            conn.setReadTimeout(HaokeUpdateClient.TIMEOUT_MS);
            conn.setRequestProperty("Accept", "application/json");

            int status = conn.getResponseCode();
            if (status != 200) {
                throw new HaokeUpdateClient.UpdateException("HTTP_REJECTED");
            }
            int contentLength = conn.getContentLength();
            if (contentLength > HaokeUpdateClient.MAX_ENVELOPE_BYTES) {
                throw new HaokeUpdateClient.UpdateException("ENVELOPE_TOO_LARGE");
            }
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                int total = 0;
                while ((n = is.read(buf)) != -1) {
                    total += n;
                    if (total > HaokeUpdateClient.MAX_ENVELOPE_BYTES) {
                        throw new HaokeUpdateClient.UpdateException("ENVELOPE_TOO_LARGE");
                    }
                    out.write(buf, 0, n);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            conn.disconnect();
        }
    }

    @Nullable
    private static HaokeUpdateClient.Config buildRuntimeConfig(@NonNull Context context) {
        String certSha = readInstalledCertSha256(context);
        if (certSha == null) {
            return null;
        }
        String pkg = context.getPackageName();
        String channel = pkg.endsWith(".qa") ? HaokeUpdateClient.CHANNEL_QA : HaokeUpdateClient.CHANNEL_STABLE;
        Map<String, String> keys = Collections.singletonMap(
                HaokeUpdateClient.PINNED_KEY_ID,
                HaokeUpdateClient.PINNED_PUBLIC_KEY_B64
        );
        return new HaokeUpdateClient.Config(HaokeUpdateClient.SOFTWARE_ID, pkg, channel, certSha, keys);
    }

    @Nullable
    @SuppressWarnings("deprecation")
    private static HaokeUpdateClient.DeviceInfo buildDeviceInfo(@NonNull Context context) {
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            int verCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? (int) pi.getLongVersionCode()
                    : pi.versionCode;
            List<String> abis = Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0
                    ? Arrays.asList(Build.SUPPORTED_ABIS)
                    : Collections.singletonList("arm64-v8a");
            return new HaokeUpdateClient.DeviceInfo(verCode, Build.VERSION.SDK_INT, abis);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    @Nullable
    @SuppressWarnings("deprecation")
    private static String readInstalledCertSha256(@NonNull Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            Signature[] sigs = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageInfo pi = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
                if (pi.signingInfo != null) {
                    sigs = pi.signingInfo.getApkContentsSigners();
                }
            } else {
                PackageInfo pi = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNATURES);
                sigs = pi.signatures;
            }
            if (sigs == null || sigs.length == 0) {
                return null;
            }
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HaokeUpdateClient.toHex(md.digest(sigs[0].toByteArray()));
        } catch (Exception e) {
            return null;
        }
    }

    @NonNull
    private static SharedPreferences getScopedPrefs(@NonNull Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_UPDATES, Context.MODE_PRIVATE);
    }

    @Nullable
    private static HaokeUpdateClient.Checkpoint readCheckpoint(@NonNull SharedPreferences sp) {
        int rev = sp.getInt(KEY_REV, -1);
        String digest = sp.getString(KEY_DIGEST, "");
        int maxVer = sp.getInt(KEY_MAX_VER, 0);
        if (rev < 0 || digest == null || digest.length() != 64) {
            return null;
        }
        return new HaokeUpdateClient.Checkpoint(rev, digest, maxVer);
    }

    private static void saveCheckpoint(@NonNull SharedPreferences sp, @NonNull HaokeUpdateClient.Checkpoint cp) {
        sp.edit()
                .putInt(KEY_REV, cp.revision)
                .putString(KEY_DIGEST, cp.digest)
                .putInt(KEY_MAX_VER, cp.maxVersionCode)
                .apply();
    }

    @NonNull
    private static HaokeUpdateClient.PromptMemory readPromptMemory(@NonNull SharedPreferences sp) {
        HaokeUpdateClient.PromptMemory mem = new HaokeUpdateClient.PromptMemory();
        mem.promptedVersionCode = sp.getInt(KEY_PROMPTED_VER, 0);
        mem.ignoredVersionCode = sp.getInt(KEY_IGNORED_VER, 0);
        mem.snoozedVersionCode = sp.getInt(KEY_SNOOZED_VER, 0);
        mem.snoozedUntilMs = sp.getLong(KEY_SNOOZED_UNTIL, 0L);
        return mem;
    }

    private static void postToast(@NonNull WeakReference<Activity> activityRef, int resId) {
        MAIN_HANDLER.post(() -> {
            Activity host = activityRef.get();
            if (host != null && !host.isFinishing() && !host.isDestroyed()) {
                Toast.makeText(host, resId, Toast.LENGTH_LONG).show();
            }
        });
    }
}
