package de.arnowelzel.android.periodical;

import org.junit.Test;

import java.util.Collections;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Interoperability & security tests for pure-Java Ed25519 + HaokeUpdateClient v2
 * using official isolated server-v2.json signed Android fixtures.
 */
public class HaokeUpdateClientTest {
    private static final long TEST_NOW = 1791158400000L; // 2026-10-05T00:00:00Z
    private static final String TEST_KEY_ID = "haoke-v2-isolated-test";
    private static final String TEST_PUB_KEY = "8K/areUIrRnmHuxk/2IV6E2F714KSsrFl5r71luewbc=";
    private static final String TEST_SW_ID = "v2-muuqbrwg-product";
    private static final String TEST_APP_ID = "org.haoke.v2muuqbrwg";
    private static final String TEST_CERT = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";

    private static final String ANDROID_NONE_ENVELOPE = "{"
            + "\"algorithm\":\"Ed25519\","
            + "\"keyId\":\"haoke-v2-isolated-test\","
            + "\"payload\":\"eyJzY2hlbWFWZXJzaW9uIjoyLCJwbGF0Zm9ybSI6IkFuZHJvaWQiLCJzb2Z0d2FyZUlkIjoidjItbXV1cWJyd2ctcHJvZHVjdCIsImFwcGxpY2F0aW9uSWQiOiJvcmcuaGFva2UudjJtdXVxYnJ3ZyIsImNoYW5uZWwiOiJzdGFibGUiLCJpZGVudGl0eSI6eyJraW5kIjoiYW5kcm9pZCIsImNlcnRpZmljYXRlU2hhMjU2IjoiYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYSJ9LCJyZXZpc2lvbiI6MCwiaXNzdWVkQXQiOiIyMDI2LTEwLTA1VDAwOjAwOjAwLjAwMFoiLCJleHBpcmVzQXQiOiIyMDI2LTEwLTA2VDAwOjAwOjAwLjAwMFoiLCJzdGF0dXMiOiJub25lIiwicmVsZWFzZSI6bnVsbH0=\","
            + "\"signature\":\"xpwkdRUWpwBWHHIij1SeX0RcQruAEQOw/tB9z4b9AnhG8Bj2hD4O86J2fMV3I3L/mVZ/CNZzeTs5vAm+xF52AA==\""
            + "}";

    private static final String ANDROID_PUBLISHED_ENVELOPE = "{"
            + "\"algorithm\":\"Ed25519\","
            + "\"keyId\":\"haoke-v2-isolated-test\","
            + "\"payload\":\"eyJzY2hlbWFWZXJzaW9uIjoyLCJwbGF0Zm9ybSI6IkFuZHJvaWQiLCJzb2Z0d2FyZUlkIjoidjItbXV1cWJyd2ctcHJvZHVjdCIsImFwcGxpY2F0aW9uSWQiOiJvcmcuaGFva2UudjJtdXVxYnJ3ZyIsImNoYW5uZWwiOiJzdGFibGUiLCJpZGVudGl0eSI6eyJraW5kIjoiYW5kcm9pZCIsImNlcnRpZmljYXRlU2hhMjU2IjoiYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYSJ9LCJyZXZpc2lvbiI6MSwiaXNzdWVkQXQiOiIyMDI2LTEwLTA1VDAwOjAwOjAwLjAwMFoiLCJleHBpcmVzQXQiOiIyMDI2LTEwLTA2VDAwOjAwOjAwLjAwMFoiLCJzdGF0dXMiOiJwdWJsaXNoZWQiLCJyZWxlYXNlIjp7InJlbGVhc2VJZCI6InJlbGVhc2UtMSIsInNvZnR3YXJlSWQiOiJ2Mi1tdXVxYnJ3Zy1wcm9kdWN0IiwidmVyc2lvbkNvZGUiOjEwLCJ2ZXJzaW9uTmFtZSI6IjEuMCIsInB1Ymxpc2hlZEF0IjoiMjAyNi0xMC0wNVQwMDowMDowMC4wMDBaIiwibm90ZXMiOnsiemgiOiLpmpTnprvmtYvor5XniYjmnKwiLCJlbiI6Iklzb2xhdGVkIHRlc3QgcmVsZWFzZSJ9LCJwYWdlVXJsIjoiaHR0cHM6Ly9oYW9rZS5vcmcvc29mdHdhcmUvdjItbXV1cWJyd2ctcHJvZHVjdC9yZWxlYXNlcy92Mi9BbmRyb2lkL3N0YWJsZS9yZWxlYXNlLTEiLCJhcnRpZmFjdCI6eyJkaXN0cmlidXRpb24iOiJkaXJlY3QiLCJzaGEyNTYiOiJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiYmJiIiwic2l6ZUJ5dGVzIjoxMjM0NTYsIm1pbk9TIjoiMjMiLCJhcmNoaXRlY3R1cmVzIjpbImFybTY0LXY4YSJdLCJhY3Rpb25VcmwiOiJodHRwczovL2hhb2tlLm9yZy9hcGkvY2xpZW50LXVwZGF0ZXMvdjIvcmVsZWFzZXMvdjItbXV1cWJyd2ctcHJvZHVjdC9BbmRyb2lkL3N0YWJsZS9yZWxlYXNlLTEvZG93bmxvYWQifX19\","
            + "\"signature\":\"vVmJDWXjbDwGW5hbh1F9/B8NHnDnp3b+V4KvahONou0ulCb5E+jPiXbzAj8+yqsKkNiAMdRD+wBq/OeYuC8HAQ==\""
            + "}";

    private static final String ANDROID_WITHDRAWN_ENVELOPE = "{"
            + "\"algorithm\":\"Ed25519\","
            + "\"keyId\":\"haoke-v2-isolated-test\","
            + "\"payload\":\"eyJzY2hlbWFWZXJzaW9uIjoyLCJwbGF0Zm9ybSI6IkFuZHJvaWQiLCJzb2Z0d2FyZUlkIjoidjItbXV1cWJyd2ctcHJvZHVjdCIsImFwcGxpY2F0aW9uSWQiOiJvcmcuaGFva2UudjJtdXVxYnJ3ZyIsImNoYW5uZWwiOiJzdGFibGUiLCJpZGVudGl0eSI6eyJraW5kIjoiYW5kcm9pZCIsImNlcnRpZmljYXRlU2hhMjU2IjoiYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYSJ9LCJyZXZpc2lvbiI6MiwiaXNzdWVkQXQiOiIyMDI2LTEwLTA1VDAwOjAwOjAwLjAwMFoiLCJleHBpcmVzQXQiOiIyMDI2LTEwLTA2VDAwOjAwOjAwLjAwMFoiLCJzdGF0dXMiOiJ3aXRoZHJhd24iLCJyZWxlYXNlIjpudWxsfQ==\","
            + "\"signature\":\"G6oI3UXXdFllIK+Q2OiaAM/BJjsnvIm7MR48cxzEl+K6LYmIgXXv201+Mxh6wEsB779WrXrf/iJQI+SJ24msAA==\""
            + "}";

    private HaokeUpdateClient.Config testConfig() {
        Map<String, String> keys = Collections.singletonMap(TEST_KEY_ID, TEST_PUB_KEY);
        return new HaokeUpdateClient.Config(TEST_SW_ID, TEST_APP_ID, "stable", TEST_CERT, keys);
    }

    private HaokeUpdateClient.DeviceInfo testDevice(int verCode) {
        return new HaokeUpdateClient.DeviceInfo(verCode, 35, Collections.singletonList("arm64-v8a"));
    }

    @Test
    public void verifiesRealServerSignedAndroidNonePublishedAndWithdrawnSequence() throws Exception {
        HaokeUpdateClient.Config cfg = testConfig();
        HaokeUpdateClient.DeviceInfo dev = testDevice(5);

        HaokeUpdateClient.VerificationReceipt r0 =
                HaokeUpdateClient.verifyEnvelope(ANDROID_NONE_ENVELOPE, cfg, dev, null, TEST_NOW);
        assertEquals(HaokeUpdateClient.Availability.NONE, r0.availability);
        assertNull(r0.offer);
        assertEquals(0, r0.nextCheckpoint.revision);

        HaokeUpdateClient.VerificationReceipt r1 =
                HaokeUpdateClient.verifyEnvelope(ANDROID_PUBLISHED_ENVELOPE, cfg, dev, r0.nextCheckpoint, TEST_NOW);
        assertEquals(HaokeUpdateClient.Availability.AVAILABLE, r1.availability);
        assertNotNull(r1.offer);
        assertEquals(10, r1.offer.versionCode);
        assertEquals("1.0", r1.offer.versionName);
        assertEquals("隔离测试版本", r1.offer.notesZh);
        assertEquals(1, r1.nextCheckpoint.revision);

        HaokeUpdateClient.VerificationReceipt r2 =
                HaokeUpdateClient.verifyEnvelope(ANDROID_WITHDRAWN_ENVELOPE, cfg, dev, r1.nextCheckpoint, TEST_NOW);
        assertEquals(HaokeUpdateClient.Availability.WITHDRAWN, r2.availability);
        assertNull(r2.offer);
        assertEquals(2, r2.nextCheckpoint.revision);
    }

    @Test
    public void rejectsTamperedSignatureWrongIdentityExpiryAndRollback() throws Exception {
        HaokeUpdateClient.Config cfg = testConfig();
        HaokeUpdateClient.DeviceInfo dev = testDevice(5);

        // 1. Tampered signature
        String badSig = ANDROID_PUBLISHED_ENVELOPE.replace("vVmJDW", "vVmJDX");
        expectError(() -> HaokeUpdateClient.verifyEnvelope(badSig, cfg, dev, null, TEST_NOW), "INVALID_SIGNATURE");

        // 2. Wrong applicationId (cross-product isolation)
        HaokeUpdateClient.Config otherApp = new HaokeUpdateClient.Config(
                TEST_SW_ID, "de.arnowelzel.android.periodical", "stable", TEST_CERT,
                Collections.singletonMap(TEST_KEY_ID, TEST_PUB_KEY));
        expectError(() -> HaokeUpdateClient.verifyEnvelope(ANDROID_PUBLISHED_ENVELOPE, otherApp, dev, null, TEST_NOW),
                "IDENTITY_MISMATCH");

        // 3. Expired envelope
        expectError(() -> HaokeUpdateClient.verifyEnvelope(ANDROID_PUBLISHED_ENVELOPE, cfg, dev, null,
                TEST_NOW + 3L * HaokeUpdateClient.DAY_MS), "EXPIRED_OR_FUTURE");

        // 4. Revision rollback
        HaokeUpdateClient.VerificationReceipt r2 =
                HaokeUpdateClient.verifyEnvelope(ANDROID_WITHDRAWN_ENVELOPE, cfg, dev, null, TEST_NOW);
        expectError(() -> HaokeUpdateClient.verifyEnvelope(ANDROID_PUBLISHED_ENVELOPE, cfg, dev, r2.nextCheckpoint, TEST_NOW),
                "REVISION_ROLLBACK");
    }

    @Test
    public void evaluatesPromptMemoryAckLaterIgnoreAndNewerVersion() {
        HaokeUpdateClient.PromptMemory mem = new HaokeUpdateClient.PromptMemory();
        long now = 1_000_000L;

        assertFalse(mem.isSuppressed(113, now));
        mem.promptedVersionCode = 113;
        assertTrue(mem.isSuppressed(113, now));
        assertFalse(mem.isSuppressed(114, now));

        // Explicit Later re-arms after 24h
        mem.snoozedVersionCode = 113;
        mem.snoozedUntilMs = now + HaokeUpdateClient.DAY_MS;
        assertTrue(mem.isSuppressed(113, now + 1000L));
        assertFalse(mem.isSuppressed(113, now + HaokeUpdateClient.DAY_MS + 1L));

        // Explicit Ignore stays suppressed indefinitely
        mem.ignoredVersionCode = 113;
        assertTrue(mem.isSuppressed(113, now + 10L * HaokeUpdateClient.DAY_MS));
        assertFalse(mem.isSuppressed(114, now + 10L * HaokeUpdateClient.DAY_MS));
    }

    private interface ThrowingBlock {
        void run() throws Exception;
    }

    private static void expectError(ThrowingBlock block, String expectedCode) {
        try {
            block.run();
            fail("Expected UpdateException " + expectedCode);
        } catch (HaokeUpdateClient.UpdateException e) {
            assertEquals(expectedCode, e.code);
        } catch (Exception e) {
            fail("Unexpected exception: " + e);
        }
    }
}
