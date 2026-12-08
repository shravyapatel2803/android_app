package com.example.billgenerator.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OcrTextParserTest {

    @Test
    public void parseCustomerCard_extractsNamePhoneAndVillage() {
        String sample = "Rameshbhai Patel\nMob: +91 98259 85857\nVillage: Vijapur, 382870";
        OcrTextParser.CustomerScanResult result = OcrTextParser.parseCustomerCard(sample);

        assertFalse(result.isEmpty());
        assertEquals("Rameshbhai Patel", result.name);
        assertEquals("9825985857", result.phone);
        assertTrue(result.village.contains("Vijapur"));
    }

    @Test
    public void parseCustomerCard_ignoresHeaderKeywordsForName() {
        String sample = "Government of India\nINCOME TAX DEPARTMENT\nSuresh Shah\nPhone 9876543210";
        OcrTextParser.CustomerScanResult result = OcrTextParser.parseCustomerCard(sample);

        assertEquals("Suresh Shah", result.name);
        assertEquals("9876543210", result.phone);
    }

    @Test
    public void parseCustomerCard_emptyInput_returnsEmptyResult() {
        OcrTextParser.CustomerScanResult result = OcrTextParser.parseCustomerCard("   ");
        assertTrue(result.isEmpty());
    }

    @Test
    public void parseSupplierSlip_extractsAmountsAndFineWeights() {
        String slip = "Shree Bullion Refinery\n"
                + "Fine Gold 24k: 12.500 g\n"
                + "Fine Silver: 1.250 kg\n"
                + "Total Amount: Rs. 95,400.50\n"
                + "Paid Cash: 50,000";

        OcrTextParser.SupplierSlipResult result = OcrTextParser.parseSupplierSlip(slip);

        assertTrue(result.hasUsefulValues());
        assertEquals(12.5, result.fineGoldG, 0.001);
        assertEquals(1250.0, result.fineSilverG, 0.001);
        assertEquals(95400.50, result.totalAmount, 0.01);
        assertEquals(50000.0, result.paidAmount, 0.01);
        assertFalse(result.notes.isEmpty());
    }

    @Test
    public void parseSupplierSlip_fallsBackToLargestStandaloneAmount() {
        String slip = "Kachha Slip\n916 Gold 5.2 g\n42500";
        OcrTextParser.SupplierSlipResult result = OcrTextParser.parseSupplierSlip(slip);

        assertEquals(5.2, result.fineGoldG, 0.001);
        assertEquals(42500.0, result.totalAmount, 0.01);
    }
}
