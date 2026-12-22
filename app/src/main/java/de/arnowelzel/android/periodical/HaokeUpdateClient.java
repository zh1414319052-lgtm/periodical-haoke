/*
 * Haoke Signed Client Update Protocol Validator (v2 Android Contract)
 * Copyright (C) 2026 Haoke Community Optimization
 *
 * This code is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package de.arnowelzel.android.periodical;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Pattern;

/**
 * Pure, framework-independent Haoke v2 signed update envelope verifier, anti-rollback checkpoint
 * evaluator, and prompt-suppression state evaluator (2026-10-12 foreground policy).
 *
 * Strictly verifies exact decoded base64 payload bytes via Ed25519 before parsing JSON.
 */
public final class HaokeUpdateClient {
    public static final String PINNED_KEY_ID = "haoke-updates-000ef7a45a5a58d5";
    public static final String PINNED_PUBLIC_KEY_B64 = "+8cSV1C+t+6GipgPi3a2zjZ4T3W/Z+tZDKzzO4tQXOY=";
    public static final String SOFTWARE_ID = "6b78767588e04f8d";
    public static final String PLATFORM_ANDROID = "Android";
    public static final String CHANNEL_STABLE = "stable";
    public static final String CHANNEL_QA = "qa";

    public static final long DAY_MS = 86_400_000L;
    public static final long AUTOMATIC_INTERVAL_MS = 60_000L;
    public static final long CLOCK_SKEW_MS = 300_000L;
    public static final long MAX_VALIDITY_MS = 2L * DAY_MS;
    public static final int MAX_ENVELOPE_BYTES = 65_536;
    public static final int MAX_PAYLOAD_BYTES = 32_768;
    public static final int TIMEOUT_MS = 12_000;

    private static final Pattern ID_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_-]{0,79}$");
    private static final Pattern APP_ID_PATTERN = Pattern.compile("^[a-z][a-z0-9_]*(?:\\.[a-z][a-z0-9_]*)+$");
    private static final Pattern HEX64_PATTERN = Pattern.compile("^[a-f0-9]{64}$");
    private static final Pattern ISO_UTC_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z$");
    private static final Pattern MIN_OS_PATTERN = Pattern.compile("^\\d{1,3}$");
    private static final Pattern STD_B64_PATTERN = Pattern.compile("^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$");
    private static final Set<String> VALID_ANDROID_ABIS = new HashSet<>(
            Arrays.asList("arm64-v8a", "armeabi-v7a", "x86", "x86_64"));

    public static final class UpdateException extends Exception {
        public final String code;

        public UpdateException(@NonNull String code) {
            super(code);
            this.code = code;
        }
    }

    public static final class Config {
        public final String softwareId;
        public final String applicationId;
        public final String channel;
        public final String certificateSha256;
        public final Map<String, String> publicKeys;

        public Config(
                @NonNull String softwareId,
                @NonNull String applicationId,
                @NonNull String channel,
                @NonNull String certificateSha256,
                @NonNull Map<String, String> publicKeys
        ) {
            this.softwareId = softwareId;
            this.applicationId = applicationId;
            this.channel = channel;
            this.certificateSha256 = certificateSha256.toLowerCase(Locale.ROOT);
            this.publicKeys = Collections.unmodifiableMap(new HashMap<>(publicKeys));
        }

        @NonNull
        public String buildFeedUrl() {
            return "https://haoke.org/api/client-updates/v2/Android/" + applicationId + "/" + channel;
        }
    }

    public static final class DeviceInfo {
        public final int versionCode;
        public final int sdkInt;
        public final List<String> supportedAbis;

        public DeviceInfo(int versionCode, int sdkInt, @NonNull List<String> supportedAbis) {
            this.versionCode = versionCode;
            this.sdkInt = sdkInt;
            this.supportedAbis = Collections.unmodifiableList(new ArrayList<>(supportedAbis));
        }
    }

    public static final class Checkpoint {
        public final int revision;
        public final String digest;
        public final int maxVersionCode;

        public Checkpoint(int revision, @NonNull String digest, int maxVersionCode) {
            this.revision = revision;
            this.digest = digest;
            this.maxVersionCode = maxVersionCode;
        }
    }

    public static final class ReleaseOffer {
        public final String releaseId;
        public final int versionCode;
        public final String versionName;
        public final String notesZh;
        public final String notesEn;
        public final String pageUrl;
        public final String actionUrl;
        public final String sha256;
        public final long sizeBytes;
        public final long expiresAtMs;

        public ReleaseOffer(
                @NonNull String releaseId,
                int versionCode,
                @NonNull String versionName,
                @NonNull String notesZh,
                @NonNull String notesEn,
                @NonNull String pageUrl,
                @NonNull String actionUrl,
                @NonNull String sha256,
                long sizeBytes,
                long expiresAtMs
        ) {
            this.releaseId = releaseId;
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.notesZh = notesZh;
            this.notesEn = notesEn;
            this.pageUrl = pageUrl;
            this.actionUrl = actionUrl;
            this.sha256 = sha256;
            this.sizeBytes = sizeBytes;
            this.expiresAtMs = expiresAtMs;
        }
    }

    public enum Availability {
        NONE,
        WITHDRAWN,
        CURRENT,
        INCOMPATIBLE,
        AVAILABLE
    }

    public static final class VerificationReceipt {
        public final Availability availability;
        @Nullable
        public final ReleaseOffer offer;
        public final Checkpoint nextCheckpoint;

        public VerificationReceipt(
                @NonNull Availability availability,
                @Nullable ReleaseOffer offer,
                @NonNull Checkpoint nextCheckpoint
        ) {
            this.availability = availability;
            this.offer = offer;
            this.nextCheckpoint = nextCheckpoint;
        }
    }

    public static final class PromptMemory {
        public int promptedVersionCode;
        public int ignoredVersionCode;
        public int snoozedVersionCode;
        public long snoozedUntilMs;

        public boolean isSuppressed(int versionCode, long nowMs) {
            if (ignoredVersionCode == versionCode) {
                return true;
            }
            if (snoozedVersionCode == versionCode && snoozedUntilMs > 0L) {
                return snoozedUntilMs > nowMs;
            }
            return promptedVersionCode == versionCode;
        }
    }

    private HaokeUpdateClient() {
    }

    public static void validateConfig(@NonNull Config config, @NonNull DeviceInfo device) throws UpdateException {
        require(ID_PATTERN.matcher(config.softwareId).matches(), "INVALID_CONFIGURATION");
        require(APP_ID_PATTERN.matcher(config.applicationId).matches() && config.applicationId.length() <= 128,
                "INVALID_CONFIGURATION");
        require(CHANNEL_STABLE.equals(config.channel) || CHANNEL_QA.equals(config.channel), "INVALID_CONFIGURATION");
        require(HEX64_PATTERN.matcher(config.certificateSha256).matches(), "INVALID_IDENTITY");
        require(!config.publicKeys.isEmpty(), "MISSING_PIN");
        for (String pk : config.publicKeys.values()) {
            decodeStrictBase64(pk, 32, 32);
        }
        require(device.versionCode >= 1 && device.sdkInt >= 1 && !device.supportedAbis.isEmpty(), "INVALID_DEVICE");
    }

    @NonNull
    public static VerificationReceipt verifyEnvelope(
            @NonNull String envelopeText,
            @NonNull Config config,
            @NonNull DeviceInfo device,
            @Nullable Checkpoint checkpoint,
            long nowMs
    ) throws UpdateException {
        validateConfig(config, device);
        byte[] envBytes = envelopeText.getBytes(StandardCharsets.UTF_8);
        require(envBytes.length <= MAX_ENVELOPE_BYTES, "INVALID_ENVELOPE");

        JSONObject env;
        try {
            env = new JSONObject(envelopeText);
        } catch (JSONException e) {
            throw new UpdateException("INVALID_ENVELOPE");
        }
        requireExactKeys(env, "algorithm", "keyId", "payload", "signature");

        String alg = env.optString("algorithm", "");
        String keyId = env.optString("keyId", "");
        require("Ed25519".equals(alg) && config.publicKeys.containsKey(keyId), "UNTRUSTED_KEY");

        byte[] payloadBytes = decodeStrictBase64(env.optString("payload", ""), -1, MAX_PAYLOAD_BYTES);
        byte[] sigBytes = decodeStrictBase64(env.optString("signature", ""), 64, 64);
        byte[] pubKeyBytes = decodeStrictBase64(config.publicKeys.get(keyId), 32, 32);

        // Cryptographically verify exact decoded bytes BEFORE parsing JSON
        require(Ed25519Verifier.verify(pubKeyBytes, payloadBytes, sigBytes), "INVALID_SIGNATURE");

        JSONObject payload;
        try {
            payload = new JSONObject(new String(payloadBytes, StandardCharsets.UTF_8));
        } catch (JSONException e) {
            throw new UpdateException("INVALID_PAYLOAD");
        }

        requireExactKeys(payload,
                "schemaVersion", "platform", "softwareId", "applicationId", "channel",
                "identity", "revision", "issuedAt", "expiresAt", "status", "release");

        require(payload.optInt("schemaVersion", -1) == 2, "UNKNOWN_SCHEMA");
        require(PLATFORM_ANDROID.equals(payload.optString("platform", ""))
                        && config.softwareId.equals(payload.optString("softwareId", ""))
                        && config.applicationId.equals(payload.optString("applicationId", ""))
                        && config.channel.equals(payload.optString("channel", "")),
                "IDENTITY_MISMATCH");

        JSONObject identity = payload.optJSONObject("identity");
        require(identity != null, "INVALID_IDENTITY");
        requireExactKeys(identity, "kind", "certificateSha256");
        require("android".equals(identity.optString("kind", ""))
                        && config.certificateSha256.equals(identity.optString("certificateSha256", "")),
                "IDENTITY_MISMATCH");

        int revision = requireNonNegativeInt(payload, "revision", "INVALID_STATE");
        String status = payload.optString("status", "");
        require("none".equals(status) || "published".equals(status) || "withdrawn".equals(status), "INVALID_STATE");

        long issuedAt = parseStrictUtcMillis(payload.optString("issuedAt", ""));
        long expiresAt = parseStrictUtcMillis(payload.optString("expiresAt", ""));
        require(issuedAt <= nowMs + CLOCK_SKEW_MS
                        && expiresAt > nowMs
                        && expiresAt > issuedAt
                        && (expiresAt - issuedAt) <= MAX_VALIDITY_MS,
                "EXPIRED_OR_FUTURE");

        Availability availability;
        ReleaseOffer offer = null;

        if (!"published".equals(status)) {
            require(payload.isNull("release"), "INVALID_STATE");
            require("none".equals(status) ? revision == 0 : revision > 0, "INVALID_STATE");
            availability = "none".equals(status) ? Availability.NONE : Availability.WITHDRAWN;
        } else {
            require(revision > 0 && !payload.isNull("release"), "INVALID_STATE");
            JSONObject rel = payload.optJSONObject("release");
            require(rel != null, "INVALID_RELEASE");
            requireExactKeys(rel,
                    "releaseId", "softwareId", "versionCode", "versionName",
                    "publishedAt", "notes", "pageUrl", "artifact");

            String releaseId = rel.optString("releaseId", "");
            require(ID_PATTERN.matcher(releaseId).matches()
                    && config.softwareId.equals(rel.optString("softwareId", "")), "INVALID_RELEASE");
            int relVerCode = requireNonNegativeInt(rel, "versionCode", "INVALID_RELEASE");
            require(relVerCode >= 1, "INVALID_RELEASE");
            String relVerName = rel.optString("versionName", "");
            require(isSafePlainText(relVerName, 80) && !relVerName.trim().isEmpty(), "INVALID_RELEASE");
            long publishedAt = parseStrictUtcMillis(rel.optString("publishedAt", ""));
            require(publishedAt <= issuedAt + CLOCK_SKEW_MS, "INVALID_TIME");

            JSONObject notes = rel.optJSONObject("notes");
            require(notes != null, "INVALID_NOTES");
            requireExactKeys(notes, "zh", "en");
            String notesZh = notes.optString("zh", "");
            String notesEn = notes.optString("en", "");
            require(isSafePlainText(notesZh, 4000) && isSafePlainText(notesEn, 4000), "INVALID_NOTES");

            JSONObject artifact = rel.optJSONObject("artifact");
            require(artifact != null, "INVALID_ARTIFACT");
            requireExactKeys(artifact, "distribution", "sha256", "sizeBytes", "minOS", "architectures", "actionUrl");

            String expectedPageUrl = "https://haoke.org/software/" + config.softwareId
                    + "/releases/v2/Android/" + config.channel + "/" + releaseId;
            String expectedActionUrl = "https://haoke.org/api/client-updates/v2/releases/"
                    + config.softwareId + "/Android/" + config.channel + "/" + releaseId + "/download";
            String pageUrl = rel.optString("pageUrl", "");
            String actionUrl = artifact.optString("actionUrl", "");
            require(expectedPageUrl.equals(pageUrl) && expectedActionUrl.equals(actionUrl), "UNTRUSTED_URL");

            require("direct".equals(artifact.optString("distribution", "")), "DISTRIBUTION_MISMATCH");
            String sha256 = artifact.optString("sha256", "");
            long sizeBytes = artifact.optLong("sizeBytes", -1L);
            require(HEX64_PATTERN.matcher(sha256).matches() && sizeBytes >= 1L, "INVALID_ARTIFACT");

            String minOs = artifact.optString("minOS", "");
            require(MIN_OS_PATTERN.matcher(minOs).matches(), "INVALID_OS_VERSION");
            int minSdk = Integer.parseInt(minOs);

            JSONArray arches = artifact.optJSONArray("architectures");
            require(arches != null && arches.length() > 0, "INVALID_ARCHITECTURE");
            Set<String> archSet = new HashSet<>();
            for (int i = 0; i < arches.length(); i++) {
                String arch = arches.optString(i, "");
                require(VALID_ANDROID_ABIS.contains(arch) && archSet.add(arch), "INVALID_ARCHITECTURE");
            }

            boolean abiCompatible = false;
            for (String devAbi : device.supportedAbis) {
                if (archSet.contains(devAbi)) {
                    abiCompatible = true;
                    break;
                }
            }

            offer = new ReleaseOffer(
                    releaseId, relVerCode, relVerName, notesZh, notesEn,
                    pageUrl, actionUrl, sha256, sizeBytes, expiresAt
            );
            if (relVerCode <= device.versionCode) {
                availability = Availability.CURRENT;
            } else if (!abiCompatible || device.sdkInt < minSdk) {
                availability = Availability.INCOMPATIBLE;
            } else {
                availability = Availability.AVAILABLE;
            }
        }

        // Business-field digest ignores issuedAt/expiresAt renewal timestamps
        String digest = computeBusinessDigest(payload);
        Checkpoint nextCheckpoint = acceptCheckpoint(revision, digest, offer != null ? offer.versionCode : 0, checkpoint);
        return new VerificationReceipt(availability, offer, nextCheckpoint);
    }

    @NonNull
    public static Checkpoint acceptCheckpoint(
            int revision,
            @NonNull String digest,
            int releaseVersionCode,
            @Nullable Checkpoint previous
    ) throws UpdateException {
        if (previous != null) {
            require(previous.revision >= 0 && HEX64_PATTERN.matcher(previous.digest).matches()
                    && previous.maxVersionCode >= 0, "INVALID_CHECKPOINT");
            require(revision >= previous.revision, "REVISION_ROLLBACK");
            require(revision != previous.revision || digest.equals(previous.digest), "REVISION_CONTENT_CHANGED");
            if (releaseVersionCode > 0) {
                require(releaseVersionCode >= previous.maxVersionCode, "VERSION_ROLLBACK");
            }
        }
        int nextMaxVer = Math.max(previous != null ? previous.maxVersionCode : 0, releaseVersionCode);
        return new Checkpoint(revision, digest, nextMaxVer);
    }

    private static String computeBusinessDigest(@NonNull JSONObject payload) throws UpdateException {
        try {
            JSONObject business = new JSONObject(payload.toString());
            business.remove("issuedAt");
            business.remove("expiresAt");
            String canonical = canonicalJson(business);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return toHex(hash);
        } catch (JSONException | NoSuchAlgorithmException e) {
            throw new UpdateException("DIGEST_FAILED");
        }
    }

    @NonNull
    static String canonicalJson(@Nullable Object value) throws JSONException {
        if (value == null || value == JSONObject.NULL) {
            return "null";
        }
        if (value instanceof JSONObject) {
            JSONObject obj = (JSONObject) value;
            List<String> keys = new ArrayList<>();
            Iterator<String> it = obj.keys();
            while (it.hasNext()) keys.add(it.next());
            Collections.sort(keys);
            StringBuilder sb = new StringBuilder("{");
            for (int i = 0; i < keys.size(); i++) {
                if (i > 0) sb.append(',');
                String k = keys.get(i);
                sb.append(JSONObject.quote(k)).append(':').append(canonicalJson(obj.get(k)));
            }
            sb.append('}');
            return sb.toString();
        }
        if (value instanceof JSONArray) {
            JSONArray arr = (JSONArray) value;
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < arr.length(); i++) {
                if (i > 0) sb.append(',');
                sb.append(canonicalJson(arr.get(i)));
            }
            sb.append(']');
            return sb.toString();
        }
        if (value instanceof String) {
            return JSONObject.quote((String) value);
        }
        return String.valueOf(value);
    }

    static byte[] decodeStrictBase64(@Nullable String input, int exactLength, int maxLength) throws UpdateException {
        require(input != null && !input.isEmpty() && STD_B64_PATTERN.matcher(input).matches(), "INVALID_BASE64");
        byte[] decoded = decodeBase64Bytes(input);
        require(decoded != null && decoded.length <= maxLength
                && (exactLength < 0 || decoded.length == exactLength), "INVALID_BASE64");
        // Verify canonical re-encoding matches exactly (prevents non-canonical padding/bits)
        require(encodeBase64Bytes(decoded).equals(input), "INVALID_BASE64");
        return decoded;
    }

    @Nullable
    private static byte[] decodeBase64Bytes(@NonNull String s) {
        int len = s.length();
        if (len % 4 != 0) return null;
        int pad = 0;
        if (len > 0 && s.charAt(len - 1) == '=') pad++;
        if (len > 1 && s.charAt(len - 2) == '=') pad++;
        int outLen = (len / 4) * 3 - pad;
        byte[] out = new byte[outLen];
        int outPos = 0;
        for (int i = 0; i < len; i += 4) {
            int c0 = b64Val(s.charAt(i));
            int c1 = b64Val(s.charAt(i + 1));
            int c2 = s.charAt(i + 2) == '=' ? 0 : b64Val(s.charAt(i + 2));
            int c3 = s.charAt(i + 3) == '=' ? 0 : b64Val(s.charAt(i + 3));
            if (c0 < 0 || c1 < 0 || c2 < 0 || c3 < 0) return null;
            int triple = (c0 << 18) | (c1 << 12) | (c2 << 6) | c3;
            if (outPos < outLen) out[outPos++] = (byte) ((triple >> 16) & 0xFF);
            if (outPos < outLen) out[outPos++] = (byte) ((triple >> 8) & 0xFF);
            if (outPos < outLen) out[outPos++] = (byte) (triple & 0xFF);
        }
        return out;
    }

    @NonNull
    private static String encodeBase64Bytes(@NonNull byte[] data) {
        char[] alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
        StringBuilder sb = new StringBuilder(((data.length + 2) / 3) * 4);
        int i = 0;
        while (i < data.length) {
            int b0 = data[i++] & 0xFF;
            int b1 = i < data.length ? (data[i++] & 0xFF) : -1;
            int b2 = i < data.length ? (data[i++] & 0xFF) : -1;
            sb.append(alphabet[b0 >>> 2]);
            sb.append(alphabet[((b0 & 0x03) << 4) | (b1 >= 0 ? (b1 >>> 4) : 0)]);
            sb.append(b1 >= 0 ? alphabet[((b1 & 0x0F) << 2) | (b2 >= 0 ? (b2 >>> 6) : 0)] : '=');
            sb.append(b2 >= 0 ? alphabet[b2 & 0x3F] : '=');
        }
        return sb.toString();
    }

    private static int b64Val(char c) {
        if (c >= 'A' && c <= 'Z') return c - 'A';
        if (c >= 'a' && c <= 'z') return c - 'a' + 26;
        if (c >= '0' && c <= '9') return c - '0' + 52;
        if (c == '+') return 62;
        if (c == '/') return 63;
        return -1;
    }

    private static long parseStrictUtcMillis(@Nullable String iso) throws UpdateException {
        require(iso != null && ISO_UTC_PATTERN.matcher(iso).matches(), "INVALID_TIME");
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        fmt.setLenient(false);
        try {
            Date d = fmt.parse(iso);
            require(d != null && iso.equals(fmt.format(d)), "INVALID_TIME");
            return d.getTime();
        } catch (ParseException e) {
            throw new UpdateException("INVALID_TIME");
        }
    }

    private static boolean isSafePlainText(@Nullable String s, int maxLen) {
        if (s == null || s.length() > maxLen) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '<' || c == '>' || c == 0x7F) return false;
            if (c < 0x20 && c != '\n' && c != '\r' && c != '\t') return false;
        }
        return true;
    }

    private static int requireNonNegativeInt(@NonNull JSONObject obj, @NonNull String key, @NonNull String code)
            throws UpdateException {
        Object val = obj.opt(key);
        require(val instanceof Number, code);
        long lv = ((Number) val).longValue();
        double dv = ((Number) val).doubleValue();
        require(lv >= 0 && lv <= Integer.MAX_VALUE && dv == (double) lv, code);
        return (int) lv;
    }

    private static void requireExactKeys(@NonNull JSONObject obj, @NonNull String... expectedKeys) throws UpdateException {
        Set<String> expected = new HashSet<>(Arrays.asList(expectedKeys));
        require(obj.length() == expected.size(), "INVALID_FIELDS");
        Iterator<String> it = obj.keys();
        while (it.hasNext()) {
            require(expected.contains(it.next()), "INVALID_FIELDS");
        }
    }

    private static void require(boolean condition, @NonNull String code) throws UpdateException {
        if (!condition) {
            throw new UpdateException(code);
        }
    }

    @NonNull
    public static String toHex(@NonNull byte[] bytes) {
        char[] hex = "0123456789abcdef".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = hex[v >>> 4];
            out[i * 2 + 1] = hex[v & 0x0F];
        }
        return new String(out);
    }
}
