package com.example.billgenerator.utils;

import com.example.billgenerator.models.item_recycler_model_stocks;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class StockAuditSessionTest {

    private List<item_recycler_model_stocks> sampleInventory() {
        return Arrays.asList(
                new item_recycler_model_stocks(1, "Gold Ring", 4.500, "Gold", "JWL-001", false),
                new item_recycler_model_stocks(2, "Gold Chain", 18.250, "Gold", "JWL-002", false),
                new item_recycler_model_stocks(3, "Silver Payal", 35.000, "Silver", "SLV-001", false),
                new item_recycler_model_stocks(4, "Untagged Bangle", 12.000, "Gold", null, false),
                new item_recycler_model_stocks(5, "Sold Necklace", 24.000, "Gold", "JWL-SOLD", true)
        );
    }

    @Test
    public void scanWorkflow_tracksVerifiedMissingSoldAndUnknown() {
        StockAuditSession session = new StockAuditSession(sampleInventory(), StockAuditSession.AuditScope.ALL);

        assertEquals(4, session.getTotalExpectedCount());
        assertEquals(0, session.getVerifiedCount());
        assertEquals(4, session.getMissingCount());
        assertEquals(69.750, session.getExpectedWeightGrams(), 0.001);

        // Scan valid available item (case-insensitive + whitespace)
        StockAuditSession.ScanResult r1 = session.scanBarcode("  jwl-001 ");
        assertEquals(StockAuditSession.ScanOutcome.VERIFIED_NEW, r1.outcome);
        assertNotNull(r1.item);
        assertEquals(1, r1.item.getId());
        assertEquals(1, session.getVerifiedCount());
        assertEquals(3, session.getMissingCount());
        assertEquals(4.500, session.getVerifiedWeightGrams(), 0.001);

        // Re-scan same barcode -> ALREADY_VERIFIED
        StockAuditSession.ScanResult rDup = session.scanBarcode("JWL-001");
        assertEquals(StockAuditSession.ScanOutcome.ALREADY_VERIFIED, rDup.outcome);
        assertEquals(1, session.getVerifiedCount());

        // Scan sold item -> SOLD_MISMATCH
        StockAuditSession.ScanResult rSold = session.scanBarcode("JWL-SOLD");
        assertEquals(StockAuditSession.ScanOutcome.SOLD_MISMATCH, rSold.outcome);
        assertEquals(1, session.getSoldMismatchCount());
        assertEquals(5, session.getSoldMismatchItems().get(0).getId());

        // Scan unknown barcode -> UNKNOWN_BARCODE (deduplicated)
        StockAuditSession.ScanResult rUnk1 = session.scanBarcode("XYZ-999");
        StockAuditSession.ScanResult rUnk2 = session.scanBarcode("xyz-999");
        assertEquals(StockAuditSession.ScanOutcome.UNKNOWN_BARCODE, rUnk1.outcome);
        assertEquals(StockAuditSession.ScanOutcome.UNKNOWN_BARCODE, rUnk2.outcome);
        assertNull(rUnk1.item);
        assertEquals(1, session.getUnknownCount());

        // Manual verification of untagged item
        assertTrue(session.markVerifiedManually(4));
        assertFalse(session.markVerifiedManually(4)); // idempotent
        assertTrue(session.isManuallyVerified(4));
        assertFalse(session.isManuallyVerified(1));
        assertEquals(2, session.getVerifiedCount());
        assertEquals(2, session.getMissingCount());
        assertEquals(16.500, session.getVerifiedWeightGrams(), 0.001);
        assertEquals(53.250, session.getMissingWeightGrams(), 0.001);

        String csv = session.buildCsvReport("2026-12-06 11:00");
        assertTrue(csv.contains("VERIFIED,4,Untagged Bangle,Gold,12.000,,Manual"));
        assertTrue(csv.contains("SOLD_MISMATCH,5,Sold Necklace,Gold,24.000,JWL-SOLD"));
        assertTrue(csv.contains("UNKNOWN,,,,,XYZ-999"));

        String summary = session.buildTextSummary("Test Jewellers", "2026-12-06 11:00");
        assertTrue(summary.contains("Verified: 2 / 4"));
        assertTrue(summary.contains("Sold-in-DB Alerts: 1"));
    }

    @Test
    public void goldOnlyScope_excludesSilverItemsFromExpected() {
        StockAuditSession session = new StockAuditSession(sampleInventory(), StockAuditSession.AuditScope.GOLD);

        assertEquals(3, session.getTotalExpectedCount());
        assertEquals(34.750, session.getExpectedWeightGrams(), 0.001);

        // Silver item is not in GOLD scope
        StockAuditSession.ScanResult rSilver = session.scanBarcode("SLV-001");
        assertEquals(StockAuditSession.ScanOutcome.UNKNOWN_BARCODE, rSilver.outcome);
    }

    @Test
    public void scanBarcode_stripsControlCharsAndMatchesTagIdFallback() {
        StockAuditSession session = new StockAuditSession(sampleInventory(), StockAuditSession.AuditScope.ALL);

        // Hardware/QR scanner CR/LF + BOM + non-breaking space + lowercase
        StockAuditSession.ScanResult r1 = session.scanBarcode("\uFEFF\u00A0 jwl-002\r\n");
        assertEquals(StockAuditSession.ScanOutcome.VERIFIED_NEW, r1.outcome);
        assertEquals("jwl-002", r1.normalizedCode);
        assertNotNull(r1.item);
        assertEquals(2, r1.item.getId());

        // Printed fallback tag JWL-00004 resolves untagged item #4
        StockAuditSession.ScanResult rTag = session.scanBarcode(" jwl-00004\n");
        assertEquals(StockAuditSession.ScanOutcome.VERIFIED_NEW, rTag.outcome);
        assertNotNull(rTag.item);
        assertEquals(4, rTag.item.getId());

        // Re-scanning tag JWL-00004 reports ALREADY_VERIFIED
        StockAuditSession.ScanResult rTagDup = session.scanBarcode("JWL-00004");
        assertEquals(StockAuditSession.ScanOutcome.ALREADY_VERIFIED, rTagDup.outcome);
    }
}
