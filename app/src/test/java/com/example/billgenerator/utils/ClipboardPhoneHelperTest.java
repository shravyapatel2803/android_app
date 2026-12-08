package com.example.billgenerator.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ClipboardPhoneHelperTest {

    @Test
    public void extractIndianMobileFromText_handlesCommonFormats() {
        assertEquals("9825985857", ClipboardPhoneHelper.extractIndianMobileFromText("+91 98259 85857"));
        assertEquals("9825985857", ClipboardPhoneHelper.extractIndianMobileFromText("098259-85857"));
        assertEquals("9876543210", ClipboardPhoneHelper.extractIndianMobileFromText("Call Ramesh at 98765 43210 today"));
        assertEquals("6123456789", ClipboardPhoneHelper.extractIndianMobileFromText("6123456789"));
    }

    @Test
    public void extractIndianMobileFromText_rejectsInvalidOrLongText() {
        assertEquals("", ClipboardPhoneHelper.extractIndianMobileFromText(null));
        assertEquals("", ClipboardPhoneHelper.extractIndianMobileFromText(""));
        assertEquals("", ClipboardPhoneHelper.extractIndianMobileFromText("1234567890"));
        assertEquals("", ClipboardPhoneHelper.extractIndianMobileFromText("987654321"));
        assertEquals("", ClipboardPhoneHelper.extractIndianMobileFromText("987654321012"));
        StringBuilder huge = new StringBuilder();
        while (huge.length() < 600) {
            huge.append('a');
        }
        huge.append("9876543210");
        assertEquals("", ClipboardPhoneHelper.extractIndianMobileFromText(huge.toString()));
    }
}
