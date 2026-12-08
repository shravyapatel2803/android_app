package com.example.billgenerator.utils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure Java duplicate-customer detector & phone normalization helper.
 */
public class CustomerDuplicateFinder {

    public enum MatchReason {
        PHONE_MATCH,
        NAME_AND_VILLAGE_MATCH
    }

    public static final class CustomerCandidate {
        public final int id;
        public final String name;
        public final String phone;
        public final String village;
        public final double debt;
        public final int billCount;
        public final int orderCount;
        public final int schemeCount;

        public CustomerCandidate(int id, String name, String phone, String village, double debt,
                                 int billCount, int orderCount, int schemeCount) {
            this.id = id;
            this.name = name;
            this.phone = phone;
            this.village = village;
            this.debt = debt;
            this.billCount = billCount;
            this.orderCount = orderCount;
            this.schemeCount = schemeCount;
        }

        public int totalActivityCount() {
            return billCount + orderCount + schemeCount;
        }
    }

    public static final class DuplicateGroup {
        public final List<CustomerCandidate> candidates;
        public final MatchReason reason;
        public final int suggestedPrimaryId;

        public DuplicateGroup(List<CustomerCandidate> candidates, MatchReason reason, int suggestedPrimaryId) {
            this.candidates = candidates;
            this.reason = reason;
            this.suggestedPrimaryId = suggestedPrimaryId;
        }
    }

    public static final class PhoneCleanupItem {
        public final int customerId;
        public final String oldPhone;
        public final String cleanedPhone;

        public PhoneCleanupItem(int customerId, String oldPhone, String cleanedPhone) {
            this.customerId = customerId;
            this.oldPhone = oldPhone;
            this.cleanedPhone = cleanedPhone;
        }
    }

    public static String normalizePhoneKey(String rawPhone) {
        if (rawPhone == null) return "";
        String digits = rawPhone.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return "";
        if (digits.length() > 10 && (digits.startsWith("91") || digits.startsWith("0"))) {
            digits = digits.substring(digits.length() - 10);
        }
        return digits;
    }

    public static String normalizeIndianPhoneDisplay(String rawPhone) {
        if (rawPhone == null) return "";
        String trimmed = rawPhone.trim();
        if (trimmed.isEmpty()) return "";
        String digits = trimmed.replaceAll("[^0-9]", "");
        if (digits.length() == 10) {
            return digits;
        }
        if (digits.length() == 11 && digits.startsWith("0")) {
            return digits.substring(1);
        }
        if (digits.length() == 12 && digits.startsWith("91")) {
            return digits.substring(2);
        }
        if (digits.length() == 13 && digits.startsWith("091")) {
            return digits.substring(3);
        }
        return trimmed.replaceAll("\\s+", " ");
    }

    public static String normalizeTextKey(String raw) {
        if (raw == null) return "";
        return raw.toLowerCase(Locale.US)
                .replaceAll("[.,\\-_]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    public static int levenshteinDistance(String a, String b) {
        int lenA = a.length();
        int lenB = b.length();
        int[] prev = new int[lenB + 1];
        int[] curr = new int[lenB + 1];
        for (int j = 0; j <= lenB; j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= lenA; i++) {
            curr[0] = i;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= lenB; j++) {
                int cost = (ca == b.charAt(j - 1)) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[lenB];
    }

    public static List<DuplicateGroup> findDuplicates(List<CustomerCandidate> customers) {
        List<DuplicateGroup> groups = new ArrayList<>();
        if (customers == null || customers.size() < 2) return groups;

        int n = customers.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) parent[i] = i;

        String[] phoneKeys = new String[n];
        String[] nameKeys = new String[n];
        String[] nameCompact = new String[n];
        String[] villageKeys = new String[n];

        for (int i = 0; i < n; i++) {
            CustomerCandidate c = customers.get(i);
            phoneKeys[i] = normalizePhoneKey(c.phone);
            nameKeys[i] = normalizeTextKey(c.name);
            nameCompact[i] = nameKeys[i].replace(" ", "");
            villageKeys[i] = normalizeTextKey(c.village);
        }

        boolean[] componentHasPhoneMatch = new boolean[n];

        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                boolean phoneMatch = phoneKeys[i].length() >= 7 && phoneKeys[i].equals(phoneKeys[j]);
                boolean nameVillageMatch = false;

                if (!phoneMatch && !nameKeys[i].isEmpty() && !nameKeys[j].isEmpty()) {
                    boolean bothVillagesSet = !villageKeys[i].isEmpty() && !villageKeys[j].isEmpty();
                    boolean sameVillage = bothVillagesSet && villageKeys[i].equals(villageKeys[j]);
                    boolean oneVillageMissing = villageKeys[i].isEmpty() || villageKeys[j].isEmpty();

                    boolean exactOrCompactName = nameKeys[i].equals(nameKeys[j])
                            || (!nameCompact[i].isEmpty() && nameCompact[i].equals(nameCompact[j]));
                    boolean fuzzyName = Math.min(nameCompact[i].length(), nameCompact[j].length()) >= 6
                            && Math.abs(nameCompact[i].length() - nameCompact[j].length()) <= 2
                            && levenshteinDistance(nameCompact[i], nameCompact[j]) <= 2;

                    if (sameVillage && (exactOrCompactName || fuzzyName)) {
                        nameVillageMatch = true;
                    } else if (oneVillageMissing && exactOrCompactName && nameKeys[i].contains(" ") && nameKeys[i].length() >= 8) {
                        nameVillageMatch = true;
                    }
                }

                if (phoneMatch || nameVillageMatch) {
                    int ri = findRoot(parent, i);
                    int rj = findRoot(parent, j);
                    if (ri != rj) {
                        parent[rj] = ri;
                        componentHasPhoneMatch[ri] = componentHasPhoneMatch[ri] || componentHasPhoneMatch[rj] || phoneMatch;
                    } else if (phoneMatch) {
                        componentHasPhoneMatch[ri] = true;
                    }
                }
            }
        }

        Map<Integer, List<CustomerCandidate>> grouped = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            int root = findRoot(parent, i);
            grouped.computeIfAbsent(root, k -> new ArrayList<>()).add(customers.get(i));
        }

        for (Map.Entry<Integer, List<CustomerCandidate>> entry : grouped.entrySet()) {
            List<CustomerCandidate> list = entry.getValue();
            if (list.size() < 2) continue;

            int suggestedPrimaryId = pickSuggestedPrimaryId(list);
            MatchReason reason = componentHasPhoneMatch[entry.getKey()]
                    ? MatchReason.PHONE_MATCH
                    : MatchReason.NAME_AND_VILLAGE_MATCH;
            groups.add(new DuplicateGroup(list, reason, suggestedPrimaryId));
        }

        return groups;
    }

    public static List<PhoneCleanupItem> findMessyPhones(List<CustomerCandidate> customers) {
        List<PhoneCleanupItem> items = new ArrayList<>();
        if (customers == null || customers.isEmpty()) return items;

        Set<String> occupiedPhones = new HashSet<>();
        Map<String, Integer> cleanedTargetCounts = new HashMap<>();
        for (CustomerCandidate c : customers) {
            if (c.phone != null) {
                occupiedPhones.add(c.phone);
                String cleaned = normalizeIndianPhoneDisplay(c.phone);
                if (!cleaned.isEmpty()) {
                    cleanedTargetCounts.put(cleaned, cleanedTargetCounts.getOrDefault(cleaned, 0) + 1);
                }
            }
        }

        for (CustomerCandidate c : customers) {
            String raw = c.phone == null ? "" : c.phone;
            String cleaned = normalizeIndianPhoneDisplay(raw);
            if (cleaned.isEmpty() || cleaned.equals(raw)) continue;
            // Only auto-clean if target cleaned phone is unique across all rows and not already taken
            Integer count = cleanedTargetCounts.get(cleaned);
            if (count != null && count == 1 && !occupiedPhones.contains(cleaned)) {
                items.add(new PhoneCleanupItem(c.id, raw, cleaned));
                occupiedPhones.remove(raw);
                occupiedPhones.add(cleaned);
            }
        }
        return items;
    }

    private static int pickSuggestedPrimaryId(List<CustomerCandidate> list) {
        CustomerCandidate best = list.get(0);
        for (int i = 1; i < list.size(); i++) {
            CustomerCandidate curr = list.get(i);
            int currScore = scoreCandidate(curr);
            int bestScore = scoreCandidate(best);
            if (currScore > bestScore || (currScore == bestScore && curr.id < best.id)) {
                best = curr;
            }
        }
        return best.id;
    }

    private static int scoreCandidate(CustomerCandidate c) {
        int score = c.totalActivityCount() * 100;
        String cleanPhone = normalizeIndianPhoneDisplay(c.phone);
        if (cleanPhone.length() == 10 && cleanPhone.equals(c.phone == null ? "" : c.phone.trim())) {
            score += 20;
        }
        if (c.village != null && !c.village.trim().isEmpty()) {
            score += 10;
        }
        if (c.name != null) {
            score += Math.min(15, c.name.trim().length());
        }
        return score;
    }

    private static int findRoot(int[] parent, int x) {
        while (parent[x] != x) {
            parent[x] = parent[parent[x]];
            x = parent[x];
        }
        return x;
    }
}
