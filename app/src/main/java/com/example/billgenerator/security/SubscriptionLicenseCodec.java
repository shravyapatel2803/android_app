package com.example.billgenerator.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Pure Java offline device-bound subscription activation codec using HMAC-SHA256.
 *
 * Formats:
 * - Device ID: JW-XXXX-XXXX (8 Base32 chars derived from SHA-256 of ANDROID_ID)
 * - Monthly code: M-YYMMDD-XXXX-XXXX (valid until 23:59:59.999 local time on YYMMDD)
 * - Lifetime code: L-NONCE6-XXXX-XXXX (unique one-time code bound to this Device ID)
 */
public final class SubscriptionLicenseCodec {

    public static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static final int MASK = 0x5A;
    private static final byte[] OBFUSCATED_SECRET = new byte[]{
            (byte) (74 ^ MASK), (byte) (119 ^ MASK), (byte) (77 ^ MASK), (byte) (103 ^ MASK),
            (byte) (114 ^ MASK), (byte) (33 ^ MASK), (byte) (50 ^ MASK), (byte) (48 ^ MASK),
            (byte) (50 ^ MASK), (byte) (54 ^ MASK), (byte) (35 ^ MASK), (byte) (79 ^ MASK),
            (byte) (102 ^ MASK), (byte) (102 ^ MASK), (byte) (108 ^ MASK), (byte) (105 ^ MASK),
            (byte) (110 ^ MASK), (byte) (101 ^ MASK), (byte) (76 ^ MASK), (byte) (105 ^ MASK),
            (byte) (99 ^ MASK), (byte) (101 ^ MASK), (byte) (110 ^ MASK), (byte) (115 ^ MASK),
            (byte) (101 ^ MASK), (byte) (36 ^ MASK), (byte) (57 ^ MASK), (byte) (75 ^ MASK),
            (byte) (55 ^ MASK), (byte) (112 ^ MASK), (byte) (81 ^ MASK), (byte) (50 ^ MASK)
    };

    public enum PlanType {
        NONE,
        MONTHLY,
        LIFETIME
    }

    public enum VerifyStatus {
        VALID_MONTHLY,
        VALID_LIFETIME,
        INVALID_FORMAT,
        INVALID_SIGNATURE,
        EXPIRED_CODE
    }

    public static final class VerificationResult {
        public final VerifyStatus status;
        public final PlanType planType;
        public final String normalizedCode;
        public final String param;
        public final long expiryEpochMs;

        public VerificationResult(VerifyStatus status, PlanType planType,
                                  String normalizedCode, String param, long expiryEpochMs) {
            this.status = status;
            this.planType = planType;
            this.normalizedCode = normalizedCode;
            this.param = param;
            this.expiryEpochMs = expiryEpochMs;
        }

        public boolean isSuccess() {
            return status == VerifyStatus.VALID_MONTHLY || status == VerifyStatus.VALID_LIFETIME;
        }
    }

    private SubscriptionLicenseCodec() {}

    static byte[] getSecretBytes() {
        byte[] out = new byte[OBFUSCATED_SECRET.length];
        for (int i = 0; i < OBFUSCATED_SECRET.length; i++) {
            out[i] = (byte) (OBFUSCATED_SECRET[i] ^ MASK);
        }
        return out;
    }

    /**
     * Derives a short, readable Shop Device ID (e.g., JW-7K4M-9P2X) from raw ANDROID_ID.
     */
    public static String formatDeviceId(String rawAndroidId) {
        String input = "JW_DEV_V1:" + (rawAndroidId == null ? "" : rawAndroidId.trim());
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            String code8 = encodeBase32First5Bytes(digest);
            return "JW-" + code8.substring(0, 4) + "-" + code8.substring(4, 8);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /**
     * Extracts the 8-char Base32 device token from either "JW-XXXX-XXXX" or "XXXXXXXX".
     */
    public static String normalizeDeviceToken(String deviceId) {
        if (deviceId == null) return "";
        String clean = deviceId.trim().toUpperCase(Locale.US).replaceAll("[^A-Z0-9]", "");
        if (clean.startsWith("JW") && clean.length() == 10) {
            clean = clean.substring(2);
        }
        if (clean.length() != 8) return "";
        for (int i = 0; i < 8; i++) {
            if (ALPHABET.indexOf(clean.charAt(i)) < 0) return "";
        }
        return clean;
    }

    public static String computeTag8(String deviceId, char planChar, String param6) {
        String devToken = normalizeDeviceToken(deviceId);
        if (devToken.isEmpty() || param6 == null || param6.length() != 6) {
            return "";
        }
        String payload = devToken + "|" + planChar + "|" + param6.toUpperCase(Locale.US);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(getSecretBytes(), "HmacSHA256"));
            byte[] hmac = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return encodeBase32First5Bytes(hmac);
        } catch (Exception e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    public static String generateMonthlyCode(String deviceId, String yymmdd) {
        if (parseExpiryEndOfDayMs(yymmdd) <= 0L) {
            throw new IllegalArgumentException("Invalid YYMMDD date: " + yymmdd);
        }
        String tag8 = computeTag8(deviceId, 'M', yymmdd);
        if (tag8.isEmpty()) {
            throw new IllegalArgumentException("Invalid device ID");
        }
        return "M-" + yymmdd + "-" + tag8.substring(0, 4) + "-" + tag8.substring(4, 8);
    }

    public static String generateLifetimeCode(String deviceId, String nonce6) {
        if (nonce6 == null || !nonce6.toUpperCase(Locale.US).matches("[A-Z0-9]{6}")) {
            throw new IllegalArgumentException("Nonce must be 6 alphanumeric characters");
        }
        String normNonce = nonce6.toUpperCase(Locale.US);
        String tag8 = computeTag8(deviceId, 'L', normNonce);
        if (tag8.isEmpty()) {
            throw new IllegalArgumentException("Invalid device ID");
        }
        return "L-" + normNonce + "-" + tag8.substring(0, 4) + "-" + tag8.substring(4, 8);
    }

    public static VerificationResult verifyCode(String deviceId, String rawInput, long nowMs) {
        String devToken = normalizeDeviceToken(deviceId);
        if (devToken.isEmpty() || rawInput == null) {
            return new VerificationResult(VerifyStatus.INVALID_FORMAT, PlanType.NONE, "", "", 0L);
        }
        String cleaned = rawInput.trim().toUpperCase(Locale.US).replaceAll("[\\s-]+", "");
        if (cleaned.length() != 15) {
            return new VerificationResult(VerifyStatus.INVALID_FORMAT, PlanType.NONE, "", "", 0L);
        }
        char planChar = cleaned.charAt(0);
        String param = cleaned.substring(1, 7);
        String actualTag = cleaned.substring(7, 15);

        if (planChar != 'M' && planChar != 'L') {
            return new VerificationResult(VerifyStatus.INVALID_FORMAT, PlanType.NONE, "", "", 0L);
        }
        if (planChar == 'M') {
            if (!param.matches("\\d{6}")) {
                return new VerificationResult(VerifyStatus.INVALID_FORMAT, PlanType.NONE, "", "", 0L);
            }
            long expiryMs = parseExpiryEndOfDayMs(param);
            if (expiryMs <= 0L) {
                return new VerificationResult(VerifyStatus.INVALID_FORMAT, PlanType.NONE, "", "", 0L);
            }
            String expectedTag = computeTag8(devToken, 'M', param);
            if (!constantTimeEquals(expectedTag, actualTag)) {
                return new VerificationResult(VerifyStatus.INVALID_SIGNATURE, PlanType.NONE, "", "", 0L);
            }
            if (nowMs > expiryMs) {
                return new VerificationResult(VerifyStatus.EXPIRED_CODE, PlanType.MONTHLY, cleaned, param, expiryMs);
            }
            return new VerificationResult(VerifyStatus.VALID_MONTHLY, PlanType.MONTHLY, cleaned, param, expiryMs);
        } else {
            if (!param.matches("[A-Z0-9]{6}")) {
                return new VerificationResult(VerifyStatus.INVALID_FORMAT, PlanType.NONE, "", "", 0L);
            }
            String expectedTag = computeTag8(devToken, 'L', param);
            if (!constantTimeEquals(expectedTag, actualTag)) {
                return new VerificationResult(VerifyStatus.INVALID_SIGNATURE, PlanType.NONE, "", "", 0L);
            }
            return new VerificationResult(VerifyStatus.VALID_LIFETIME, PlanType.LIFETIME, cleaned, param, Long.MAX_VALUE);
        }
    }

    public static long parseExpiryEndOfDayMs(String yymmdd) {
        if (yymmdd == null || !yymmdd.matches("\\d{6}")) return 0L;
        SimpleDateFormat sdf = new SimpleDateFormat("yyMMdd", Locale.US);
        sdf.setLenient(false);
        try {
            Date date = sdf.parse(yymmdd);
            if (date == null) return 0L;
            Calendar cal = Calendar.getInstance();
            cal.setTime(date);
            cal.set(Calendar.HOUR_OF_DAY, 23);
            cal.set(Calendar.MINUTE, 59);
            cal.set(Calendar.SECOND, 59);
            cal.set(Calendar.MILLISECOND, 999);
            return cal.getTimeInMillis();
        } catch (ParseException e) {
            return 0L;
        }
    }

    public static String encodeBase32First5Bytes(byte[] bytes) {
        if (bytes == null || bytes.length < 5) {
            throw new IllegalArgumentException("Need at least 5 bytes");
        }
        StringBuilder sb = new StringBuilder(8);
        int buffer = 0;
        int bitsLeft = 0;
        for (int i = 0; i < 5; i++) {
            buffer = (buffer << 8) | (bytes[i] & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                bitsLeft -= 5;
                int index = (buffer >> bitsLeft) & 0x1F;
                sb.append(ALPHABET.charAt(index));
            }
        }
        return sb.toString();
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }
}
