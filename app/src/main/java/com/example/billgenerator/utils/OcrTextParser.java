package com.example.billgenerator.utils;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class OcrTextParser {

    public static final class CustomerScanResult {
        public final String name;
        public final String phone;
        public final String village;

        public CustomerScanResult(String name, String phone, String village) {
            this.name = name == null ? "" : name;
            this.phone = phone == null ? "" : phone;
            this.village = village == null ? "" : village;
        }

        public boolean isEmpty() {
            return name.isEmpty() && phone.isEmpty() && village.isEmpty();
        }
    }

    public static final class SupplierSlipResult {
        public final double totalAmount;
        public final double paidAmount;
        public final double fineGoldG;
        public final double fineSilverG;
        public final String notes;

        public SupplierSlipResult(double totalAmount, double paidAmount, double fineGoldG, double fineSilverG, String notes) {
            this.totalAmount = totalAmount;
            this.paidAmount = paidAmount;
            this.fineGoldG = fineGoldG;
            this.fineSilverG = fineSilverG;
            this.notes = notes == null ? "" : notes;
        }

        public boolean hasUsefulValues() {
            return totalAmount > 0 || paidAmount > 0 || fineGoldG > 0 || fineSilverG > 0 || !notes.isEmpty();
        }
    }

    private static final Pattern AMOUNT_PATTERN = Pattern.compile("(?:₹|rs\\.?|inr)?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern WEIGHT_PATTERN = Pattern.compile("([0-9]+(?:\\.[0-9]{1,3})?)\\s*(?:g|gm|gms|gram|grams|kg)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern PINCODE_PATTERN = Pattern.compile("\\b[1-9][0-9]{5}\\b");

    private OcrTextParser() {
    }

    public static CustomerScanResult parseCustomerCard(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            return new CustomerScanResult("", "", "");
        }
        String phone = ClipboardPhoneHelper.extractIndianMobileFromText(rawText);
        String name = "";
        String village = "";

        String[] lines = rawText.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String lower = line.toLowerCase(Locale.US);

            if (name.isEmpty()) {
                if (lower.startsWith("name") || lower.contains("name:") || lower.contains("cust")) {
                    String afterColon = extractAfterLabel(line, "name");
                    if (isValidCandidateName(afterColon)) {
                        name = cleanName(afterColon);
                    }
                }
            }

            if (village.isEmpty()) {
                if (lower.contains("village") || lower.contains("address") || lower.contains("addr")
                        || lower.contains("city") || lower.startsWith("at ") || lower.startsWith("at:")) {
                    String extracted = extractAddressValue(line);
                    if (!extracted.isEmpty()) {
                        village = extracted;
                    } else if (i + 1 < lines.length) {
                        String nextLine = lines[i + 1].trim();
                        if (!nextLine.isEmpty() && nextLine.length() <= 60) {
                            village = nextLine;
                        }
                    }
                } else if (PINCODE_PATTERN.matcher(line).find()) {
                    village = line.replaceAll("\\b[1-9][0-9]{5}\\b", "").replaceAll("[,\\-]+$", "").trim();
                }
            }
        }

        if (name.isEmpty()) {
            for (String rawLine : lines) {
                String line = rawLine.trim();
                if (isValidCandidateName(line)) {
                    name = cleanName(line);
                    break;
                }
            }
        }

        if (village.length() > 80) {
            village = village.substring(0, 80).trim();
        }
        return new CustomerScanResult(name, phone, village);
    }

    public static SupplierSlipResult parseSupplierSlip(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            return new SupplierSlipResult(0, 0, 0, 0, "");
        }

        double totalAmount = 0;
        double paidAmount = 0;
        double fineGoldG = 0;
        double fineSilverG = 0;
        double maxStandaloneAmount = 0;

        String[] lines = rawText.split("\\r?\\n");
        StringBuilder compactNotes = new StringBuilder();
        int noteLines = 0;

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) continue;

            if (noteLines < 4 && compactNotes.length() < 160) {
                if (compactNotes.length() > 0) compactNotes.append(" | ");
                compactNotes.append(line);
                noteLines++;
            }

            String lower = line.toLowerCase(Locale.US);

            if (lower.contains("gold") || lower.contains("24k") || lower.contains("999") || lower.contains("au ")) {
                double wt = extractFirstWeight(line);
                if (wt > 0 && wt < 10000 && fineGoldG == 0) {
                    fineGoldG = wt;
                }
            }

            if (lower.contains("silver") || lower.contains("chandi") || lower.contains("ag ")) {
                double wt = extractFirstWeight(line);
                if (wt > 0 && wt < 100000 && fineSilverG == 0) {
                    if (lower.contains("kg")) {
                        wt *= 1000.0;
                    }
                    fineSilverG = wt;
                }
            }

            if (lower.contains("paid") || lower.contains("cash") || lower.contains("advance") || lower.contains("recvd") || lower.contains("received")) {
                double amt = extractLargestAmount(line);
                if (amt > 0 && paidAmount == 0) {
                    paidAmount = amt;
                }
            } else if (lower.contains("total") || lower.contains("net") || lower.contains("bill") || lower.contains("amount") || lower.contains("amt")) {
                double amt = extractLargestAmount(line);
                if (amt > totalAmount) {
                    totalAmount = amt;
                }
            } else if (!lower.contains("phone") && !lower.contains("mob") && !lower.contains("gst") && !lower.contains("date")) {
                double amt = extractLargestAmount(line);
                if (amt >= 100 && amt <= 50000000 && amt > maxStandaloneAmount) {
                    maxStandaloneAmount = amt;
                }
            }
        }

        if (totalAmount == 0 && maxStandaloneAmount > 0) {
            totalAmount = maxStandaloneAmount;
        }

        String notes = compactNotes.toString();
        if (notes.length() > 180) {
            notes = notes.substring(0, 180).trim();
        }
        return new SupplierSlipResult(totalAmount, paidAmount, fineGoldG, fineSilverG, notes);
    }

    private static String extractAfterLabel(String line, String label) {
        int idx = line.toLowerCase(Locale.US).indexOf(label);
        if (idx == -1) return line;
        String tail = line.substring(idx + label.length()).replaceFirst("^[:\\-\\s.]+", "").trim();
        return tail;
    }

    private static String extractAddressValue(String line) {
        String lower = line.toLowerCase(Locale.US);
        String[] labels = {"address", "addr", "village", "city", "at"};
        for (String label : labels) {
            int idx = lower.indexOf(label);
            if (idx != -1) {
                return line.substring(idx + label.length()).replaceFirst("^[:\\-\\s.]+", "").trim();
            }
        }
        return line.trim();
    }

    private static boolean isValidCandidateName(String line) {
        if (line == null) return false;
        String trimmed = line.trim();
        if (trimmed.length() < 3 || trimmed.length() > 45) return false;
        if (trimmed.matches(".*\\d{4,}.*")) return false;
        String lower = trimmed.toLowerCase(Locale.US);
        String[] ignoreTokens = {
                "government", "india", "income tax", "department", "aadhaar", "unique identification",
                "permanent account", "dob", "date of birth", "male", "female", "mobile", "phone",
                "gstin", "invoice", "estimate", "jewellers", "jewellers", "signature", "address", "pin"
        };
        for (String token : ignoreTokens) {
            if (lower.contains(token)) return false;
        }
        int letters = 0;
        for (int i = 0; i < trimmed.length(); i++) {
            if (Character.isLetter(trimmed.charAt(i))) letters++;
        }
        return letters >= 3;
    }

    private static String cleanName(String raw) {
        return raw.replaceAll("[^\\p{L}\\s.]", " ").replaceAll("\\s{2,}", " ").trim();
    }

    private static double extractFirstWeight(String line) {
        String cleaned = line.replaceAll("(?i)(24k|22k|18k|999|995|916)", " ");
        Matcher m = WEIGHT_PATTERN.matcher(cleaned);
        while (m.find()) {
            try {
                String g = m.group(1);
                if (g == null) continue;
                double val = Double.parseDouble(g);
                if (val > 0) return val;
            } catch (Exception ignored) {}
        }
        return 0;
    }

    private static double extractLargestAmount(String line) {
        Matcher m = AMOUNT_PATTERN.matcher(line);
        double best = 0;
        while (m.find()) {
            try {
                String g = m.group(1);
                if (g == null) continue;
                String numStr = g.replace(",", "");
                double val = Double.parseDouble(numStr);
                if (val > best) best = val;
            } catch (Exception ignored) {}
        }
        return best;
    }
}
