package de.arnowelzel.android.periodical;

import org.junit.Test;

import java.util.Arrays;
import java.util.GregorianCalendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for Batch 2 pure-Java helpers (status banner state machine,
 * Chinese lunar calendar, custom/pinned tags, and PIN validation/hashing).
 */
public class Batch2FeaturesTest {

    private static GregorianCalendarExt makeDate(int year, int monthZeroBased, int day) {
        GregorianCalendarExt c = new GregorianCalendarExt();
        c.clear();
        c.set(year, monthZeroBased, day);
        return c;
    }

    @Test
    public void cycleStatusSummaryHandlesPausedCountdownAndDelayedStates() {
        GregorianCalendarExt today = makeDate(2026, 11, 22);
        GregorianCalendarExt lastStart = makeDate(2026, 11, 1);

        CycleStatusSummary paused = CycleStatusSummary.compute(true, today, lastStart, false, 0, true, 28);
        assertEquals(CycleStatusSummary.STATE_PAUSED, paused.state);

        CycleStatusSummary countdown = CycleStatusSummary.compute(false, today, lastStart, false, 0, true, 28);
        assertEquals(CycleStatusSummary.STATE_COUNTDOWN, countdown.state);
        assertEquals(22, countdown.cycleDay);
        assertEquals(7, countdown.daysUntilNextPeriod);

        GregorianCalendarExt delayedToday = makeDate(2027, 0, 2);
        CycleStatusSummary delayed = CycleStatusSummary.compute(false, delayedToday, lastStart, false, 0, true, 28);
        assertEquals(CycleStatusSummary.STATE_DELAYED, delayed.state);
        assertEquals(4, delayed.daysDelayed);
    }

    @Test
    public void chineseLunarCalendarReturnsValidSolarTermsAndLunarDates() {
        // 2026-02-17 is Lunar New Year (正月初一)
        String lny = ChineseLunarCalendar.getCompactLabel(2026, 2, 17);
        assertEquals("正月", lny);

        // 2026-12-22 is Winter Solstice (冬至)
        String solstice = ChineseLunarCalendar.getCompactLabel(2026, 12, 22);
        assertEquals("冬至", solstice);

        // Out-of-range year degrades gracefully to empty string
        assertEquals("", ChineseLunarCalendar.getCompactLabel(1899, 1, 1));
    }

    @Test
    public void customSymptomManagerRoundTripsTagsAndPinnedIds() {
        List<CustomSymptomManager.CustomTag> tags = Arrays.asList(
                new CustomSymptomManager.CustomTag(101, "Ibuprofen"),
                new CustomSymptomManager.CustomTag(102, "Exercise")
        );
        String json = CustomSymptomManager.serializeCustomTags(tags);
        List<CustomSymptomManager.CustomTag> parsed = CustomSymptomManager.parseCustomTags(json);
        assertEquals(2, parsed.size());
        assertEquals(101, parsed.get(0).id);
        assertEquals("Ibuprofen", parsed.get(0).name);
        assertEquals(103, CustomSymptomManager.allocateNextCustomId(parsed));

        Set<Integer> pinned = new LinkedHashSet<>(Arrays.asList(17, 101));
        String serializedPins = CustomSymptomManager.serializePinnedIds(pinned);
        assertEquals(pinned, CustomSymptomManager.parsePinnedIds(serializedPins));
    }

    @Test
    public void privacyLockValidatesPinFormatAndSaltsHash() {
        assertFalse(PrivacyLockManager.isValidPinFormat("123"));
        assertFalse(PrivacyLockManager.isValidPinFormat("123456789"));
        assertFalse(PrivacyLockManager.isValidPinFormat("12a4"));
        assertTrue(PrivacyLockManager.isValidPinFormat("2580"));
        assertTrue(PrivacyLockManager.isValidPinFormat("20261222"));

        String hashA = PrivacyLockManager.hashPinWithSalt("2580", "salt1");
        String hashB = PrivacyLockManager.hashPinWithSalt("2580", "salt2");
        assertEquals(64, hashA.length());
        assertNotEquals(hashA, hashB);
        assertEquals(hashA, PrivacyLockManager.hashPinWithSalt("2580", "salt1"));
    }
}
