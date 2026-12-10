package com.example.billgenerator.utils;

import androidx.annotation.Nullable;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java helpers for normalizing scanned/entered barcodes and performing
 * whitespace- and case-insensitive matching.
 */
public final class BarcodeUtils {

    private static final Pattern TAG_ID_PATTERN = Pattern.compile("^JWL-0*(\\d+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern INVISIBLE_AND_CONTROL_PATTERN =
            Pattern.compile("[\\p{Cntrl}\\u200B-\\u200D\\uFEFF]");

    private BarcodeUtils() {}

    /**
     * Strips control characters (such as CR/LF/TAB from hardware/QR scanners),
     * zero-width characters/BOM, and leading/trailing whitespace.
     *
     * @return the normalized barcode, or {@code null} if null or blank after normalization
     */
    @Nullable
    public static String normalize(@Nullable String raw) {
        if (raw == null) return null;
        String cleaned = INVISIBLE_AND_CONTROL_PATTERN
                .matcher(raw.replace('\u00A0', ' '))
                .replaceAll("")
                .trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    /**
     * Same as {@link #normalize(String)}, but returns an empty string instead of {@code null}.
     */
    public static String normalizeOrEmpty(@Nullable String raw) {
        String normalized = normalize(raw);
        return normalized == null ? "" : normalized;
    }

    /**
     * Returns {@code true} if both inputs normalize to non-empty strings that match
     * case-insensitively using {@link Locale#ROOT}.
     */
    public static boolean matches(@Nullable String a, @Nullable String b) {
        String na = normalize(a);
        String nb = normalize(b);
        if (na == null || nb == null) return false;
        return na.toLowerCase(Locale.ROOT).equals(nb.toLowerCase(Locale.ROOT));
    }

    /**
     * Returns a canonical lowercase key for deduplication/map lookups, or {@code ""} if blank.
     */
    public static String canonicalKey(@Nullable String raw) {
        String normalized = normalize(raw);
        return normalized == null ? "" : normalized.toLowerCase(Locale.ROOT);
    }

    /**
     * Parses fallback printed-tag IDs like {@code JWL-00042} or {@code jwl-42} into positive item IDs.
     *
     * @return positive item ID, or {@code -1} if {@code raw} is not a tag ID
     */
    public static int parseTagItemId(@Nullable String raw) {
        String normalized = normalize(raw);
        if (normalized == null) return -1;
        Matcher matcher = TAG_ID_PATTERN.matcher(normalized);
        if (!matcher.matches()) return -1;
        String digits = matcher.group(1);
        if (digits == null) return -1;
        try {
            int id = Integer.parseInt(digits);
            return id > 0 ? id : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
