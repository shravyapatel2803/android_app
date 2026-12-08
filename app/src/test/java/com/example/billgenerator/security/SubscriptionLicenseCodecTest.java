package com.example.billgenerator.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.example.billgenerator.security.SubscriptionLicenseCodec.PlanType;
import com.example.billgenerator.security.SubscriptionLicenseCodec.VerificationResult;
import com.example.billgenerator.security.SubscriptionLicenseCodec.VerifyStatus;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Calendar;

public class SubscriptionLicenseCodecTest {

    @Test
    public void obfuscatedSecretMatchesExpectedKey() {
        assertEquals("JwMgr!2026#OfflineLicense$9K7pQ2",
                new String(SubscriptionLicenseCodec.getSecretBytes(), StandardCharsets.UTF_8));
    }

    @Test
    public void deviceIdFormattingIsDeterministicAndValid() {
        String id1 = SubscriptionLicenseCodec.formatDeviceId("9a8b7c6d5e4f3210");
        String id2 = SubscriptionLicenseCodec.formatDeviceId("9a8b7c6d5e4f3210");
        String other = SubscriptionLicenseCodec.formatDeviceId("1111222233334444");

        assertEquals(id1, id2);
        assertTrue(id1.matches("JW-[A-Z2-9]{4}-[A-Z2-9]{4}"));
        assertNotEquals(id1, other);
    }

    @Test
    public void monthlyCodeVerifiesForMatchingDeviceAndActiveDate() {
        String deviceId = SubscriptionLicenseCodec.formatDeviceId("pixel-shop-01");
        String code = SubscriptionLicenseCodec.generateMonthlyCode(deviceId, "270107");

        long dec2026 = epochOf(2026, Calendar.DECEMBER, 8, 10, 0);
        VerificationResult res = SubscriptionLicenseCodec.verifyCode(deviceId, code, dec2026);
        assertTrue(res.isSuccess());
        assertEquals(VerifyStatus.VALID_MONTHLY, res.status);
        assertEquals(PlanType.MONTHLY, res.planType);

        // Lowercase without dashes also works
        VerificationResult resNoDash = SubscriptionLicenseCodec.verifyCode(
                deviceId, code.replace("-", "").toLowerCase(), dec2026);
        assertTrue(resNoDash.isSuccess());
    }

    @Test
    public void monthlyCodeRejectsExpiredDateAndOtherDevice() {
        String deviceA = SubscriptionLicenseCodec.formatDeviceId("shop-phone-A");
        String deviceB = SubscriptionLicenseCodec.formatDeviceId("shop-phone-B");
        String codeA = SubscriptionLicenseCodec.generateMonthlyCode(deviceA, "261207");

        long dec8 = epochOf(2026, Calendar.DECEMBER, 8, 9, 0);
        VerificationResult expired = SubscriptionLicenseCodec.verifyCode(deviceA, codeA, dec8);
        assertFalse(expired.isSuccess());
        assertEquals(VerifyStatus.EXPIRED_CODE, expired.status);

        VerificationResult wrongPhone = SubscriptionLicenseCodec.verifyCode(deviceB, codeA,
                epochOf(2026, Calendar.DECEMBER, 1, 9, 0));
        assertFalse(wrongPhone.isSuccess());
        assertEquals(VerifyStatus.INVALID_SIGNATURE, wrongPhone.status);
    }

    @Test
    public void lifetimeCodesChangePerNonceAndAreBoundToDevice() {
        String deviceA = SubscriptionLicenseCodec.formatDeviceId("shop-lifetime-A");
        String deviceB = SubscriptionLicenseCodec.formatDeviceId("shop-lifetime-B");

        String otp1 = SubscriptionLicenseCodec.generateLifetimeCode(deviceA, "261208");
        String otp2 = SubscriptionLicenseCodec.generateLifetimeCode(deviceA, "9X4K2M");
        assertNotEquals(otp1, otp2);

        long future2035 = epochOf(2035, Calendar.JUNE, 15, 12, 0);
        VerificationResult res1 = SubscriptionLicenseCodec.verifyCode(deviceA, otp1, future2035);
        VerificationResult res2 = SubscriptionLicenseCodec.verifyCode(deviceA, otp2, future2035);
        assertEquals(VerifyStatus.VALID_LIFETIME, res1.status);
        assertEquals(VerifyStatus.VALID_LIFETIME, res2.status);
        assertEquals(PlanType.LIFETIME, res1.planType);

        // Tampered or shared to another phone fails
        VerificationResult shared = SubscriptionLicenseCodec.verifyCode(deviceB, otp1, future2035);
        assertEquals(VerifyStatus.INVALID_SIGNATURE, shared.status);

        String tampered = otp1.substring(0, otp1.length() - 1)
                + (otp1.endsWith("A") ? "B" : "A");
        VerificationResult tamperedRes = SubscriptionLicenseCodec.verifyCode(deviceA, tampered, future2035);
        assertEquals(VerifyStatus.INVALID_SIGNATURE, tamperedRes.status);
    }

    private static long epochOf(int year, int month, int day, int hour, int minute) {
        Calendar cal = Calendar.getInstance();
        cal.set(year, month, day, hour, minute, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }
}
