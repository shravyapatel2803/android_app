package com.example.billgenerator.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class BarcodeUtilsTest {

    @Test
    public void normalize_stripsWhitespaceAndScannerControlChars() {
        assertNull(BarcodeUtils.normalize(null));
        assertNull(BarcodeUtils.normalize(""));
        assertNull(BarcodeUtils.normalize("   \t\r\n\u200B\uFEFF\u00A0  "));

        assertEquals("10NB", BarcodeUtils.normalize(" 10NB\r\n"));
        assertEquals("10NB", BarcodeUtils.normalize("\uFEFF\t10NB\u200B "));
        assertEquals("JWL-00012", BarcodeUtils.normalize("\u00A0 JWL-00012 \n"));
    }

    @Test
    public void normalizeOrEmpty_returnsEmptyForBlank() {
        assertEquals("", BarcodeUtils.normalizeOrEmpty(null));
        assertEquals("", BarcodeUtils.normalizeOrEmpty(" \r\n "));
        assertEquals("abc-123", BarcodeUtils.normalizeOrEmpty(" abc-123\t"));
    }

    @Test
    public void matches_isCaseAndWhitespaceInsensitive() {
        assertTrue(BarcodeUtils.matches("10NB", "10nb"));
        assertTrue(BarcodeUtils.matches("  10nb\r\n", "\uFEFF10NB "));
        assertTrue(BarcodeUtils.matches("Jwl-001", "jwl-001"));

        assertFalse(BarcodeUtils.matches(null, "10NB"));
        assertFalse(BarcodeUtils.matches("10NB", null));
        assertFalse(BarcodeUtils.matches("   ", ""));
        assertFalse(BarcodeUtils.matches("10NB", "10NC"));
    }

    @Test
    public void canonicalKey_normalizesAndLowercases() {
        assertEquals("10nb", BarcodeUtils.canonicalKey(" 10NB\r\n"));
        assertEquals("", BarcodeUtils.canonicalKey(" \u200B "));
    }

    @Test
    public void parseTagItemId_parsesFallbackTagIdsCaseInsensitively() {
        assertEquals(1, BarcodeUtils.parseTagItemId("JWL-00001"));
        assertEquals(42, BarcodeUtils.parseTagItemId(" jwl-42\r\n"));
        assertEquals(123, BarcodeUtils.parseTagItemId("Jwl-00123"));

        assertEquals(-1, BarcodeUtils.parseTagItemId(null));
        assertEquals(-1, BarcodeUtils.parseTagItemId(""));
        assertEquals(-1, BarcodeUtils.parseTagItemId("JWL-0"));
        assertEquals(-1, BarcodeUtils.parseTagItemId("JWL-00000"));
        assertEquals(-1, BarcodeUtils.parseTagItemId("10NB"));
        assertEquals(-1, BarcodeUtils.parseTagItemId("JWL-ABC"));
    }
}
