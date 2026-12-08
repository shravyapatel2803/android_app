package com.example.billgenerator.utils;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ClipboardPhoneHelper {

    private static final Pattern PHONE_CANDIDATE = Pattern.compile("(?<!\\d)(?:\\+?91[\\s\\-]*|0[\\s\\-]*)?([6-9](?:[\\s\\-]*\\d){9})(?!\\d)");

    private ClipboardPhoneHelper() {
    }

    @NonNull
    public static String extractIndianMobileFromText(@Nullable String rawText) {
        if (rawText == null) return "";
        String trimmed = rawText.trim();
        if (trimmed.isEmpty() || trimmed.length() > 500) {
            return "";
        }
        Matcher matcher = PHONE_CANDIDATE.matcher(trimmed);
        while (matcher.find()) {
            String candidate = matcher.group(1);
            if (candidate == null) continue;
            String digits = candidate.replaceAll("[^0-9]", "");
            if (digits.length() == 10 && digits.charAt(0) >= '6' && digits.charAt(0) <= '9') {
                return digits;
            }
        }
        return "";
    }

    @NonNull
    public static String getCopiedPhoneIfAny(@NonNull Context context) {
        try {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) {
                return "";
            }
            ClipDescription desc = cm.getPrimaryClipDescription();
            if (desc != null && !desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN)
                    && !desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)) {
                return "";
            }
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                return "";
            }
            CharSequence text = clip.getItemAt(0).coerceToText(context);
            return text != null ? extractIndianMobileFromText(text.toString()) : "";
        } catch (Exception ignored) {
            return "";
        }
    }
}
