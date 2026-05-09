package com.example.quicktrans;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class LanguageMapper {

    private static final Map<String, Locale> LOCALE_MAP = new HashMap<>();

    static {
        // --- Special Overrides ---
        // Hebrew: ML Kit uses "he", Android TTS historically uses "iw"
        LOCALE_MAP.put("he", new Locale("iw", "IL"));

        // Chinese: ML Kit generic "zh" -> Mandarin Simplified
        LOCALE_MAP.put("zh", Locale.SIMPLIFIED_CHINESE);

        // Japanese/Korean: Explicitly using the country locales for better voice quality
        LOCALE_MAP.put("ja", Locale.JAPAN);
        LOCALE_MAP.put("ko", Locale.KOREA);

        // Arabic: Using a specific region can help trigger certain TTS engines
        LOCALE_MAP.put("ar", new Locale("ar", "SA"));

        // Hindi: Specific to India
        LOCALE_MAP.put("hi", new Locale("hi", "IN"));
    }

    /**
     * Converts an ISO 639-1 code (from ML Kit/Settings) to an Android Locale.
     * Falls back to a generic Locale if no special override is defined.
     */
    public static Locale getLocaleFromCode(String isoCode) {
        if (LOCALE_MAP.containsKey(isoCode)) {
            return LOCALE_MAP.get(isoCode);
        }
        // Fallback for standard languages like "fr", "es", "en", "de", "it"
        return new Locale(isoCode);
    }
}