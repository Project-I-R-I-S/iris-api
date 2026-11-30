package com.iris.common.util;

import java.time.DateTimeException;
import java.time.ZoneId;

/** IANA timezone validation shared by signup and profile updates. */
public final class Timezones {

    /** Used when a client doesn't send a timezone at signup (older app builds). */
    public static final String DEFAULT = "Asia/Kolkata";

    private Timezones() { }

    /** Returns the canonical zone id, or throws {@link IllegalArgumentException} (a 400). */
    public static String requireValid(String timezone) {
        try {
            return ZoneId.of(timezone.trim()).getId();
        } catch (DateTimeException | NullPointerException ex) {
            throw new IllegalArgumentException("Unknown timezone: " + timezone);
        }
    }

    /** Lenient variant for signup: an absent or unknown zone falls back to {@link #DEFAULT}. */
    public static String orDefault(String timezone) {
        if (timezone == null || timezone.isBlank()) return DEFAULT;
        try {
            return requireValid(timezone);
        } catch (IllegalArgumentException ex) {
            return DEFAULT;
        }
    }
}
