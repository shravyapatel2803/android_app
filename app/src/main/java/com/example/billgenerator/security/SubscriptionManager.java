package com.example.billgenerator.security;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.provider.Settings;
import android.text.TextUtils;

import com.example.billgenerator.security.SubscriptionLicenseCodec.PlanType;
import com.example.billgenerator.security.SubscriptionLicenseCodec.VerificationResult;
import com.example.billgenerator.security.SubscriptionLicenseCodec.VerifyStatus;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

/**
 * Persists and validates offline device-bound subscription licenses (Monthly & Lifetime)
 * with monotonic clock rollback protection and brute-force attempt cooldown.
 */
public final class SubscriptionManager {

    private static final String PREFS_NAME = "subscription_license_prefs";
    private static final String KEY_FALLBACK_ID = "fallback_device_id";
    private static final String KEY_PLAN = "sub_plan";
    private static final String KEY_CODE = "sub_code";
    private static final String KEY_PARAM = "sub_param";
    private static final String KEY_ACTIVATED_AT = "sub_activated_at";
    private static final String KEY_MAX_SEEN_MS = "sub_max_seen_ms";
    private static final String KEY_FAILED_ATTEMPTS = "sub_failed_attempts";
    private static final String KEY_COOLDOWN_UNTIL_MS = "sub_cooldown_until_ms";

    private static final long TWELVE_HOURS_MS = 12L * 60L * 60L * 1000L;
    private static final long DAY_MS = 24L * 60L * 60L * 1000L;
    private static final int EXPIRY_WARNING_DAYS = 5;
    private static final int MAX_FAILED_BEFORE_COOLDOWN = 5;
    private static final long COOLDOWN_DURATION_MS = 30_000L;

    public enum AccessState {
        NOT_ACTIVATED,
        ACTIVE_MONTHLY,
        ACTIVE_EXPIRING_SOON,
        ACTIVE_LIFETIME,
        EXPIRED,
        CLOCK_TAMPERED
    }

    public static final class SubscriptionStatus {
        public final AccessState state;
        public final PlanType planType;
        public final String deviceId;
        public final long expiryEpochMs;
        public final int daysRemaining;
        public final String activatedParam;

        public SubscriptionStatus(AccessState state, PlanType planType, String deviceId,
                                  long expiryEpochMs, int daysRemaining, String activatedParam) {
            this.state = state;
            this.planType = planType;
            this.deviceId = deviceId;
            this.expiryEpochMs = expiryEpochMs;
            this.daysRemaining = daysRemaining;
            this.activatedParam = activatedParam;
        }

        public boolean isAccessAllowed() {
            return state == AccessState.ACTIVE_MONTHLY
                    || state == AccessState.ACTIVE_EXPIRING_SOON
                    || state == AccessState.ACTIVE_LIFETIME;
        }
    }

    public static final class ActivationOutcome {
        public final boolean success;
        public final VerifyStatus verifyStatus;
        public final PlanType planType;
        public final long expiryEpochMs;
        public final int cooldownSecondsRemaining;
        public final boolean clockTampered;
        public final boolean alreadyLongerActive;

        public ActivationOutcome(boolean success, VerifyStatus verifyStatus, PlanType planType,
                                 long expiryEpochMs, int cooldownSecondsRemaining,
                                 boolean clockTampered, boolean alreadyLongerActive) {
            this.success = success;
            this.verifyStatus = verifyStatus;
            this.planType = planType;
            this.expiryEpochMs = expiryEpochMs;
            this.cooldownSecondsRemaining = cooldownSecondsRemaining;
            this.clockTampered = clockTampered;
            this.alreadyLongerActive = alreadyLongerActive;
        }
    }

    private SubscriptionManager() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    @SuppressLint("HardwareIds")
    public static String getDeviceId(Context context) {
        Context app = context.getApplicationContext();
        String androidId = null;
        try {
            androidId = Settings.Secure.getString(app.getContentResolver(), Settings.Secure.ANDROID_ID);
        } catch (Exception ignored) {}

        if (TextUtils.isEmpty(androidId) || "9774d56d682e549c".equalsIgnoreCase(androidId)) {
            SharedPreferences sp = prefs(app);
            String fallback = sp.getString(KEY_FALLBACK_ID, "");
            if (TextUtils.isEmpty(fallback)) {
                fallback = UUID.randomUUID().toString();
                sp.edit().putString(KEY_FALLBACK_ID, fallback).apply();
            }
            androidId = fallback;
        }
        return SubscriptionLicenseCodec.formatDeviceId(androidId);
    }

    public static SubscriptionStatus getStatus(Context context) {
        SharedPreferences sp = prefs(context);
        String deviceId = getDeviceId(context);
        long nowMs = System.currentTimeMillis();

        String planStr = sp.getString(KEY_PLAN, PlanType.NONE.name());
        String savedCode = sp.getString(KEY_CODE, "");
        String savedParam = sp.getString(KEY_PARAM, "");
        long maxSeenMs = sp.getLong(KEY_MAX_SEEN_MS, 0L);

        if (PlanType.NONE.name().equals(planStr) || TextUtils.isEmpty(savedCode)) {
            if (nowMs > maxSeenMs) {
                sp.edit().putLong(KEY_MAX_SEEN_MS, nowMs).apply();
            }
            return new SubscriptionStatus(AccessState.NOT_ACTIVATED, PlanType.NONE, deviceId, 0L, 0, "");
        }

        VerificationResult vr = SubscriptionLicenseCodec.verifyCode(deviceId, savedCode, nowMs);

        if (PlanType.LIFETIME.name().equals(planStr) && vr.status == VerifyStatus.VALID_LIFETIME) {
            if (nowMs > maxSeenMs) {
                sp.edit().putLong(KEY_MAX_SEEN_MS, nowMs).apply();
            }
            return new SubscriptionStatus(
                    AccessState.ACTIVE_LIFETIME,
                    PlanType.LIFETIME,
                    deviceId,
                    Long.MAX_VALUE,
                    Integer.MAX_VALUE,
                    savedParam
            );
        }

        if (PlanType.MONTHLY.name().equals(planStr)) {
            if (maxSeenMs > 0L && nowMs < maxSeenMs - TWELVE_HOURS_MS) {
                return new SubscriptionStatus(AccessState.CLOCK_TAMPERED, PlanType.MONTHLY, deviceId,
                        vr.expiryEpochMs, 0, savedParam);
            }
            if (nowMs > maxSeenMs) {
                sp.edit().putLong(KEY_MAX_SEEN_MS, nowMs).apply();
            }
            if (vr.status == VerifyStatus.VALID_MONTHLY) {
                long remainingMs = Math.max(0L, vr.expiryEpochMs - nowMs);
                int daysLeft = (int) Math.ceil(remainingMs / (double) DAY_MS);
                AccessState state = daysLeft <= EXPIRY_WARNING_DAYS
                        ? AccessState.ACTIVE_EXPIRING_SOON
                        : AccessState.ACTIVE_MONTHLY;
                return new SubscriptionStatus(state, PlanType.MONTHLY, deviceId,
                        vr.expiryEpochMs, daysLeft, savedParam);
            }
            if (vr.status == VerifyStatus.EXPIRED_CODE) {
                return new SubscriptionStatus(AccessState.EXPIRED, PlanType.MONTHLY, deviceId,
                        vr.expiryEpochMs, 0, savedParam);
            }
        }

        return new SubscriptionStatus(AccessState.NOT_ACTIVATED, PlanType.NONE, deviceId, 0L, 0, "");
    }

    public static ActivationOutcome activateWithCode(Context context, String rawCode) {
        SharedPreferences sp = prefs(context);
        long nowMs = System.currentTimeMillis();

        long cooldownUntil = sp.getLong(KEY_COOLDOWN_UNTIL_MS, 0L);
        if (cooldownUntil > nowMs) {
            int secs = (int) Math.ceil((cooldownUntil - nowMs) / 1000.0);
            return new ActivationOutcome(false, VerifyStatus.INVALID_SIGNATURE, PlanType.NONE,
                    0L, Math.max(1, secs), false, false);
        }

        long maxSeenMs = sp.getLong(KEY_MAX_SEEN_MS, 0L);
        if (maxSeenMs > 0L && nowMs < maxSeenMs - TWELVE_HOURS_MS) {
            return new ActivationOutcome(false, VerifyStatus.INVALID_FORMAT, PlanType.NONE,
                    0L, 0, true, false);
        }

        String deviceId = getDeviceId(context);
        VerificationResult vr = SubscriptionLicenseCodec.verifyCode(deviceId, rawCode, nowMs);

        if (!vr.isSuccess()) {
            int fails = sp.getInt(KEY_FAILED_ATTEMPTS, 0) + 1;
            SharedPreferences.Editor ed = sp.edit();
            if (fails >= MAX_FAILED_BEFORE_COOLDOWN) {
                ed.putInt(KEY_FAILED_ATTEMPTS, 0);
                ed.putLong(KEY_COOLDOWN_UNTIL_MS, nowMs + COOLDOWN_DURATION_MS);
            } else {
                ed.putInt(KEY_FAILED_ATTEMPTS, fails);
            }
            ed.apply();
            int cdSecs = fails >= MAX_FAILED_BEFORE_COOLDOWN ? (int) (COOLDOWN_DURATION_MS / 1000L) : 0;
            return new ActivationOutcome(false, vr.status, vr.planType, vr.expiryEpochMs, cdSecs, false, false);
        }

        // Do not downgrade an active Lifetime plan or replace a longer Monthly expiry with a shorter one
        SubscriptionStatus current = getStatus(context);
        if (current.state == AccessState.ACTIVE_LIFETIME && vr.planType == PlanType.MONTHLY) {
            return new ActivationOutcome(false, VerifyStatus.VALID_MONTHLY, PlanType.LIFETIME,
                    Long.MAX_VALUE, 0, false, true);
        }
        if (vr.planType == PlanType.MONTHLY && current.isAccessAllowed()
                && current.planType == PlanType.MONTHLY && vr.expiryEpochMs < current.expiryEpochMs) {
            return new ActivationOutcome(false, VerifyStatus.VALID_MONTHLY, PlanType.MONTHLY,
                    current.expiryEpochMs, 0, false, true);
        }

        sp.edit()
                .putString(KEY_PLAN, vr.planType.name())
                .putString(KEY_CODE, vr.normalizedCode)
                .putString(KEY_PARAM, vr.param)
                .putLong(KEY_ACTIVATED_AT, nowMs)
                .putLong(KEY_MAX_SEEN_MS, Math.max(maxSeenMs, nowMs))
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_COOLDOWN_UNTIL_MS, 0L)
                .apply();

        return new ActivationOutcome(true, vr.status, vr.planType, vr.expiryEpochMs, 0, false, false);
    }

    public static String formatExpiryDate(long epochMs) {
        if (epochMs <= 0L || epochMs == Long.MAX_VALUE) return "";
        return new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(new Date(epochMs));
    }

    public static boolean isDebuggable(Context context) {
        return (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }

    public static void resetForDebugTesting(Context context) {
        if (!isDebuggable(context)) return;
        prefs(context).edit()
                .remove(KEY_PLAN)
                .remove(KEY_CODE)
                .remove(KEY_PARAM)
                .remove(KEY_ACTIVATED_AT)
                .remove(KEY_MAX_SEEN_MS)
                .remove(KEY_FAILED_ATTEMPTS)
                .remove(KEY_COOLDOWN_UNTIL_MS)
                .apply();
    }
}
