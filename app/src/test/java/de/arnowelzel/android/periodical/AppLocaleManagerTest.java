package de.arnowelzel.android.periodical;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;

/**
 * Unit tests for deterministic primary-language selection rules.
 */
public class AppLocaleManagerTest {

    @Test
    public void chineseVariantsResolveToSimplifiedChinese() {
        assertEquals("zh-CN", AppLocaleManager.resolveLanguageTag(Collections.singletonList("zh"), "system"));
        assertEquals("zh-CN", AppLocaleManager.resolveLanguageTag(Collections.singletonList("zh-CN"), "system"));
        assertEquals("zh-CN", AppLocaleManager.resolveLanguageTag(Collections.singletonList("zh-SG"), "system"));
        assertEquals("zh-CN", AppLocaleManager.resolveLanguageTag(Collections.singletonList("zh-TW"), "system"));
        assertEquals("zh-CN", AppLocaleManager.resolveLanguageTag(Collections.singletonList("zh-HK"), "system"));
        assertEquals("zh-CN", AppLocaleManager.resolveLanguageTag(Collections.singletonList("zh-Hans-CN"), "system"));
        assertEquals("zh-CN", AppLocaleManager.resolveLanguageTag(Collections.singletonList("zh-Hant-TW"), "system"));
        assertEquals("zh-CN", AppLocaleManager.resolveLanguageTag(Arrays.asList("zh-TW", "en-US"), "system"));
        assertEquals("zh-CN", AppLocaleManager.resolveLanguageTag(Arrays.asList("zh_HK", "en_US"), "system"));
    }

    @Test
    public void englishAndNonChinesePrimaryNeverBiasedBySecondaryChinese() {
        assertEquals("en", AppLocaleManager.resolveLanguageTag(Collections.singletonList("en"), "system"));
        assertEquals("en", AppLocaleManager.resolveLanguageTag(Collections.singletonList("en-US"), "system"));
        assertEquals("en", AppLocaleManager.resolveLanguageTag(Arrays.asList("en-US", "zh-CN"), "system"));
        assertEquals("en", AppLocaleManager.resolveLanguageTag(Arrays.asList("ja-JP", "zh-TW"), "system"));
        assertEquals("en", AppLocaleManager.resolveLanguageTag(Arrays.asList("de-DE", "zh-Hans-CN"), "system"));
        assertEquals("en", AppLocaleManager.resolveLanguageTag(Collections.emptyList(), "system"));
        assertEquals("en", AppLocaleManager.resolveLanguageTag(null, "system"));
    }

    @Test
    public void explicitUserPreferenceOverridesSystem() {
        assertEquals("zh-CN", AppLocaleManager.resolveLanguageTag(Collections.singletonList("en-US"), "zh"));
        assertEquals("en", AppLocaleManager.resolveLanguageTag(Collections.singletonList("zh-CN"), "en"));
        assertEquals("en", AppLocaleManager.resolveLanguageTag(Arrays.asList("fr-FR", "zh-CN"), "de"));
    }
}
