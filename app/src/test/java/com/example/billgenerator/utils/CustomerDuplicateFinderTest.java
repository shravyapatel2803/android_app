package com.example.billgenerator.utils;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CustomerDuplicateFinderTest {

    @Test
    public void phoneNormalization_handlesCountryCodeZeroAndSpaces() {
        assertEquals("9825985857", CustomerDuplicateFinder.normalizePhoneKey("+91 98259 85857"));
        assertEquals("9825985857", CustomerDuplicateFinder.normalizePhoneKey("098259-85857"));
        assertEquals("9825985857", CustomerDuplicateFinder.normalizePhoneKey("9825985857"));

        assertEquals("9825985857", CustomerDuplicateFinder.normalizeIndianPhoneDisplay(" +91 98259 85857 "));
        assertEquals("9825985857", CustomerDuplicateFinder.normalizeIndianPhoneDisplay("09825985857"));
    }

    @Test
    public void findDuplicates_groupsSamePhoneAndSuggestsHighestActivityPrimary() {
        List<CustomerDuplicateFinder.CustomerCandidate> list = Arrays.asList(
                new CustomerDuplicateFinder.CustomerCandidate(1, "Ramesh Patel", "+91 98259 85857", "Vijapur", 500.0, 1, 0, 0),
                new CustomerDuplicateFinder.CustomerCandidate(2, "Rameshbhai Patel", "9825985857", "Vijapur", 1500.0, 5, 1, 0),
                new CustomerDuplicateFinder.CustomerCandidate(3, "Ramesh S Patel", "09825985857", "", 0.0, 0, 0, 0),
                new CustomerDuplicateFinder.CustomerCandidate(4, "Suresh Shah", "9876543210", "Mehsana", 0.0, 2, 0, 0)
        );

        List<CustomerDuplicateFinder.DuplicateGroup> groups = CustomerDuplicateFinder.findDuplicates(list);
        assertEquals(1, groups.size());
        CustomerDuplicateFinder.DuplicateGroup g = groups.get(0);
        assertEquals(CustomerDuplicateFinder.MatchReason.PHONE_MATCH, g.reason);
        assertEquals(3, g.candidates.size());
        assertEquals(2, g.suggestedPrimaryId);
    }

    @Test
    public void findDuplicates_matchesFuzzyNameInSameVillage_butNotDifferentVillage() {
        List<CustomerDuplicateFinder.CustomerCandidate> list = Arrays.asList(
                new CustomerDuplicateFinder.CustomerCandidate(10, "Mahesh Kumar", "9900112233", "Vijapur", 200.0, 2, 0, 0),
                new CustomerDuplicateFinder.CustomerCandidate(11, "Mahesh Kumarr", "9900112244", "Vijapur", 300.0, 1, 0, 0),
                new CustomerDuplicateFinder.CustomerCandidate(12, "Mahesh Kumar", "9900112255", "Surat", 100.0, 3, 0, 0)
        );

        List<CustomerDuplicateFinder.DuplicateGroup> groups = CustomerDuplicateFinder.findDuplicates(list);
        assertEquals(1, groups.size());
        CustomerDuplicateFinder.DuplicateGroup g = groups.get(0);
        assertEquals(CustomerDuplicateFinder.MatchReason.NAME_AND_VILLAGE_MATCH, g.reason);
        assertEquals(2, g.candidates.size());
        assertEquals(10, g.suggestedPrimaryId);
    }

    @Test
    public void findMessyPhones_skipsCollisionsAndIncludesSafeFormats() {
        List<CustomerDuplicateFinder.CustomerCandidate> list = Arrays.asList(
                new CustomerDuplicateFinder.CustomerCandidate(1, "A", "+91 98250 11111", "V", 0, 0, 0, 0),
                new CustomerDuplicateFinder.CustomerCandidate(2, "B", "098250 22222", "V", 0, 0, 0, 0),
                // Collision pair for 9825033333 -> should NOT auto-clean
                new CustomerDuplicateFinder.CustomerCandidate(3, "C1", "+91 98250 33333", "V", 0, 0, 0, 0),
                new CustomerDuplicateFinder.CustomerCandidate(4, "C2", "9825033333", "V", 0, 0, 0, 0),
                // Already clean
                new CustomerDuplicateFinder.CustomerCandidate(5, "D", "9825044444", "V", 0, 0, 0, 0)
        );

        List<CustomerDuplicateFinder.PhoneCleanupItem> cleanups = CustomerDuplicateFinder.findMessyPhones(list);
        assertEquals(2, cleanups.size());
        assertEquals(1, cleanups.get(0).customerId);
        assertEquals("9825011111", cleanups.get(0).cleanedPhone);
        assertEquals(2, cleanups.get(1).customerId);
        assertEquals("9825022222", cleanups.get(1).cleanedPhone);
        assertTrue(cleanups.stream().noneMatch(i -> i.customerId == 3 || i.customerId == 4 || i.customerId == 5));
    }
}
