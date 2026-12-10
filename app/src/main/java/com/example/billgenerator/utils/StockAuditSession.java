package com.example.billgenerator.utils;

import com.example.billgenerator.models.item_recycler_model_stocks;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure Java state machine for Physical Barcode Stock Audit / Tray Tally mode.
 */
public class StockAuditSession {

    public enum AuditScope {
        ALL,
        GOLD,
        SILVER
    }

    public enum ScanOutcome {
        VERIFIED_NEW,
        ALREADY_VERIFIED,
        SOLD_MISMATCH,
        UNKNOWN_BARCODE
    }

    public static final class ScanResult {
        public final ScanOutcome outcome;
        public final String normalizedCode;
        public final item_recycler_model_stocks item;

        public ScanResult(ScanOutcome outcome, String normalizedCode, item_recycler_model_stocks item) {
            this.outcome = outcome;
            this.normalizedCode = normalizedCode;
            this.item = item;
        }
    }

    private final AuditScope scope;
    private final List<item_recycler_model_stocks> inScopeAvailable = new ArrayList<>();
    private final List<item_recycler_model_stocks> allSoldItems = new ArrayList<>();

    private final Set<Integer> verifiedIds = new LinkedHashSet<>();
    private final Set<Integer> manuallyVerifiedIds = new LinkedHashSet<>();
    private final List<item_recycler_model_stocks> verifiedItems = new ArrayList<>();

    private final Set<Integer> soldMismatchIds = new LinkedHashSet<>();
    private final List<item_recycler_model_stocks> soldMismatchItems = new ArrayList<>();

    private final Set<String> unknownBarcodeSet = new LinkedHashSet<>();
    private final List<String> unknownBarcodes = new ArrayList<>();

    public StockAuditSession(List<item_recycler_model_stocks> allDbItems, AuditScope scope) {
        this.scope = scope == null ? AuditScope.ALL : scope;
        if (allDbItems != null) {
            for (item_recycler_model_stocks item : allDbItems) {
                if (item == null) continue;
                if (item.isSold()) {
                    allSoldItems.add(item);
                } else if (matchesScope(item, this.scope)) {
                    inScopeAvailable.add(item);
                }
            }
        }
    }

    private static boolean matchesScope(item_recycler_model_stocks item, AuditScope scope) {
        if (scope == AuditScope.ALL) return true;
        String type = item.getType() == null ? "" : item.getType().trim().toLowerCase(Locale.ROOT);
        if (scope == AuditScope.GOLD) return type.contains("gold");
        if (scope == AuditScope.SILVER) return type.contains("silver");
        return true;
    }

    public AuditScope getScope() {
        return scope;
    }

    public ScanResult scanBarcode(String rawCode) {
        String code = BarcodeUtils.normalizeOrEmpty(rawCode);
        if (code.isEmpty()) {
            return new ScanResult(ScanOutcome.UNKNOWN_BARCODE, "", null);
        }

        // 1. Prefer an unverified available item in scope matching this barcode
        item_recycler_model_stocks alreadyVerifiedMatch = null;
        for (item_recycler_model_stocks item : inScopeAvailable) {
            if (BarcodeUtils.matches(item.getBarcode(), code)) {
                if (!verifiedIds.contains(item.getId())) {
                    verifiedIds.add(item.getId());
                    verifiedItems.add(0, item);
                    return new ScanResult(ScanOutcome.VERIFIED_NEW, code, item);
                } else if (alreadyVerifiedMatch == null) {
                    alreadyVerifiedMatch = item;
                }
            }
        }

        if (alreadyVerifiedMatch != null) {
            return new ScanResult(ScanOutcome.ALREADY_VERIFIED, code, alreadyVerifiedMatch);
        }

        // 2. Check if barcode belongs to an item already marked SOLD in DB
        for (item_recycler_model_stocks soldItem : allSoldItems) {
            if (BarcodeUtils.matches(soldItem.getBarcode(), code)) {
                if (soldMismatchIds.add(soldItem.getId())) {
                    soldMismatchItems.add(0, soldItem);
                }
                return new ScanResult(ScanOutcome.SOLD_MISMATCH, code, soldItem);
            }
        }

        // 3. Fallback: printed tag ID (e.g. JWL-00004) matching an untagged item ID
        int tagItemId = BarcodeUtils.parseTagItemId(code);
        if (tagItemId > 0) {
            for (item_recycler_model_stocks item : inScopeAvailable) {
                if (item.getId() == tagItemId) {
                    if (!verifiedIds.contains(item.getId())) {
                        verifiedIds.add(item.getId());
                        verifiedItems.add(0, item);
                        return new ScanResult(ScanOutcome.VERIFIED_NEW, code, item);
                    } else {
                        return new ScanResult(ScanOutcome.ALREADY_VERIFIED, code, item);
                    }
                }
            }
            for (item_recycler_model_stocks soldItem : allSoldItems) {
                if (soldItem.getId() == tagItemId) {
                    if (soldMismatchIds.add(soldItem.getId())) {
                        soldMismatchItems.add(0, soldItem);
                    }
                    return new ScanResult(ScanOutcome.SOLD_MISMATCH, code, soldItem);
                }
            }
        }

        // 4. Unknown barcode
        String dedupKey = BarcodeUtils.canonicalKey(code);
        if (unknownBarcodeSet.add(dedupKey)) {
            unknownBarcodes.add(0, code);
        }
        return new ScanResult(ScanOutcome.UNKNOWN_BARCODE, code, null);
    }

    public boolean markVerifiedManually(int itemId) {
        if (verifiedIds.contains(itemId)) return false;
        for (item_recycler_model_stocks item : inScopeAvailable) {
            if (item.getId() == itemId) {
                verifiedIds.add(itemId);
                manuallyVerifiedIds.add(itemId);
                verifiedItems.add(0, item);
                return true;
            }
        }
        return false;
    }

    public boolean isManuallyVerified(int itemId) {
        return manuallyVerifiedIds.contains(itemId);
    }

    public List<item_recycler_model_stocks> getVerifiedItems() {
        return new ArrayList<>(verifiedItems);
    }

    public List<item_recycler_model_stocks> getMissingItems() {
        List<item_recycler_model_stocks> missing = new ArrayList<>();
        for (item_recycler_model_stocks item : inScopeAvailable) {
            if (!verifiedIds.contains(item.getId())) {
                missing.add(item);
            }
        }
        return missing;
    }

    public List<item_recycler_model_stocks> getSoldMismatchItems() {
        return new ArrayList<>(soldMismatchItems);
    }

    public List<String> getUnknownBarcodes() {
        return new ArrayList<>(unknownBarcodes);
    }

    public int getTotalExpectedCount() {
        return inScopeAvailable.size();
    }

    public int getVerifiedCount() {
        return verifiedItems.size();
    }

    public int getMissingCount() {
        return Math.max(0, inScopeAvailable.size() - verifiedItems.size());
    }

    public int getSoldMismatchCount() {
        return soldMismatchItems.size();
    }

    public int getUnknownCount() {
        return unknownBarcodes.size();
    }

    public double getExpectedWeightGrams() {
        double sum = 0.0;
        for (item_recycler_model_stocks item : inScopeAvailable) {
            sum += item.getWeight();
        }
        return sum;
    }

    public double getVerifiedWeightGrams() {
        double sum = 0.0;
        for (item_recycler_model_stocks item : verifiedItems) {
            sum += item.getWeight();
        }
        return sum;
    }

    public double getMissingWeightGrams() {
        double sum = 0.0;
        for (item_recycler_model_stocks item : inScopeAvailable) {
            if (!verifiedIds.contains(item.getId())) {
                sum += item.getWeight();
            }
        }
        return sum;
    }

    public String buildCsvReport(String generatedAt) {
        StringBuilder sb = new StringBuilder();
        sb.append("Audit Timestamp,").append(csvEscape(generatedAt)).append("\n");
        sb.append("Scope,").append(scope.name()).append("\n");
        sb.append("Expected Count,").append(getTotalExpectedCount())
                .append(",Expected Weight(g),").append(String.format(Locale.US, "%.3f", getExpectedWeightGrams())).append("\n");
        sb.append("Verified Count,").append(getVerifiedCount())
                .append(",Verified Weight(g),").append(String.format(Locale.US, "%.3f", getVerifiedWeightGrams())).append("\n");
        sb.append("Missing Count,").append(getMissingCount())
                .append(",Missing Weight(g),").append(String.format(Locale.US, "%.3f", getMissingWeightGrams())).append("\n");
        sb.append("Sold Mismatches,").append(getSoldMismatchCount())
                .append(",Unknown Barcodes,").append(getUnknownCount()).append("\n\n");

        sb.append("Audit Bucket,Item ID,Name,Type,Weight(g),Barcode,Verification Method\n");
        for (item_recycler_model_stocks item : getMissingItems()) {
            appendItemCsvRow(sb, "MISSING", item, "Not Scanned");
        }
        for (item_recycler_model_stocks item : verifiedItems) {
            appendItemCsvRow(sb, "VERIFIED", item,
                    manuallyVerifiedIds.contains(item.getId()) ? "Manual" : "Barcode Scan");
        }
        for (item_recycler_model_stocks item : soldMismatchItems) {
            appendItemCsvRow(sb, "SOLD_MISMATCH", item, "Barcode Scan (Sold in DB)");
        }
        for (String bc : unknownBarcodes) {
            sb.append("UNKNOWN,,,,").append(",").append(csvEscape(bc)).append(",Barcode Scan\n");
        }
        return sb.toString();
    }

    public String buildTextSummary(String shopName, String generatedAt) {
        String safeShop = (shopName == null || shopName.trim().isEmpty()) ? "Jewells Shop" : shopName.trim();
        StringBuilder sb = new StringBuilder();
        sb.append(safeShop).append(" — Stock Audit Report (").append(scope.name()).append(")\n");
        sb.append("Date: ").append(generatedAt).append("\n\n");
        sb.append(String.format(Locale.US, "Verified: %d / %d (%.3f g)\n",
                getVerifiedCount(), getTotalExpectedCount(), getVerifiedWeightGrams()));
        sb.append(String.format(Locale.US, "Missing / Unscanned: %d (%.3f g)\n",
                getMissingCount(), getMissingWeightGrams()));
        sb.append("Sold-in-DB Alerts: ").append(getSoldMismatchCount()).append("\n");
        sb.append("Unknown Barcodes: ").append(getUnknownCount()).append("\n");

        List<item_recycler_model_stocks> missing = getMissingItems();
        if (!missing.isEmpty()) {
            sb.append("\nMissing Items:");
            int limit = Math.min(10, missing.size());
            for (int i = 0; i < limit; i++) {
                item_recycler_model_stocks m = missing.get(i);
                sb.append(String.format(Locale.US, "\n• #%d %s (%s, %.3f g)",
                        m.getId(), m.getName(), m.getType(), m.getWeight()));
                if (m.getBarcode() != null && !m.getBarcode().trim().isEmpty()) {
                    sb.append(" [").append(m.getBarcode().trim()).append("]");
                }
            }
            if (missing.size() > limit) {
                sb.append("\n... and ").append(missing.size() - limit).append(" more");
            }
        }
        if (!soldMismatchItems.isEmpty()) {
            sb.append("\n\nSold-in-DB Mismatches:");
            for (item_recycler_model_stocks s : soldMismatchItems) {
                sb.append(String.format(Locale.US, "\n• #%d %s [BC: %s]",
                        s.getId(), s.getName(), s.getBarcode()));
            }
        }
        return sb.toString();
    }

    private static void appendItemCsvRow(StringBuilder sb, String bucket, item_recycler_model_stocks item, String method) {
        sb.append(bucket).append(",")
                .append(item.getId()).append(",")
                .append(csvEscape(item.getName())).append(",")
                .append(csvEscape(item.getType())).append(",")
                .append(String.format(Locale.US, "%.3f", item.getWeight())).append(",")
                .append(csvEscape(item.getBarcode())).append(",")
                .append(csvEscape(method)).append("\n");
    }

    private static String csvEscape(String value) {
        if (value == null) return "";
        String escaped = value.replace("\"", "\"\"");
        if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) {
            return "\"" + escaped + "\"";
        }
        return escaped;
    }
}
