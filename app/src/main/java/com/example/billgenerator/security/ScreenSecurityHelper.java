package com.example.billgenerator.security;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.os.Build;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.billgenerator.R;

import java.util.function.Consumer;

/**
 * Centralizes screenshot, screen-recording, and recents-thumbnail protection
 * across every Activity and Dialog window in the application.
 */
public final class ScreenSecurityHelper {

    private static final long WARNING_TOAST_DEBOUNCE_MS = 3500L;
    private static long lastWarningToastAtMs = 0L;

    private ScreenSecurityHelper() {
    }

    public static void secureActivity(@Nullable Activity activity) {
        if (activity == null) {
            return;
        }
        if (isSecurityEnabled(activity)) {
            secureWindow(activity, activity.getWindow());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                try {
                    activity.setRecentsScreenshotEnabled(false);
                } catch (RuntimeException ignored) {
                }
            }
        } else {
            unsecureWindow(activity.getWindow());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                try {
                    activity.setRecentsScreenshotEnabled(true);
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    public static void secureWindow(@NonNull Context context, @Nullable Window window) {
        if (window != null && isSecurityEnabled(context)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else if (window != null) {
            unsecureWindow(window);
        }
    }

    public static void unsecureWindow(@Nullable Window window) {
        if (window != null) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    public static void secureDialog(@NonNull Context context, @Nullable Dialog dialog) {
        if (dialog != null) {
            secureWindow(context, dialog.getWindow());
        }
    }

    public static boolean isSecurityEnabled(@NonNull Context context) {
        android.content.SharedPreferences prefs = context.getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        return prefs.getBoolean("enable_screen_security", true);
    }

    @NonNull
    public static <T extends Dialog> T showSecureDialog(@NonNull T dialog) {
        secureDialog(dialog.getContext(), dialog);
        dialog.show();
        return dialog;
    }

    @NonNull
    public static AlertDialog showSecureAlertDialog(@NonNull AlertDialog.Builder builder) {
        AlertDialog dialog = builder.create();
        secureDialog(dialog.getContext(), dialog);
        dialog.show();
        return dialog;
    }

    @NonNull
    public static android.app.AlertDialog showSecurePlatformAlertDialog(@NonNull android.app.AlertDialog.Builder builder) {
        android.app.AlertDialog dialog = builder.create();
        secureDialog(dialog.getContext(), dialog);
        dialog.show();
        return dialog;
    }

    @Nullable
    @SuppressLint("MissingPermission")
    public static Object registerScreenCaptureCallback(@NonNull Activity activity) {
        if (!isSecurityEnabled(activity) || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return null;
        }
        try {
            Activity.ScreenCaptureCallback callback = () -> {
                if (isSecurityEnabled(activity)) {
                    showDebouncedSecurityToast(activity, R.string.security_screenshot_blocked);
                }
            };
            activity.registerScreenCaptureCallback(activity.getMainExecutor(), callback);
            return callback;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    @SuppressLint("MissingPermission")
    public static void unregisterScreenCaptureCallback(@NonNull Activity activity, @Nullable Object token) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || !(token instanceof Activity.ScreenCaptureCallback)) {
            return;
        }
        try {
            activity.unregisterScreenCaptureCallback((Activity.ScreenCaptureCallback) token);
        } catch (RuntimeException ignored) {
        }
    }

    @Nullable
    @SuppressLint("MissingPermission")
    public static Consumer<Integer> registerScreenRecordingCallback(@NonNull Activity activity) {
        if (!isSecurityEnabled(activity) || Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return null;
        }
        WindowManager wm = activity.getWindowManager();
        if (wm == null) {
            return null;
        }
        try {
            Consumer<Integer> callback = state -> {
                if (state != null && state == WindowManager.SCREEN_RECORDING_STATE_VISIBLE && isSecurityEnabled(activity)) {
                    secureActivity(activity);
                    showDebouncedSecurityToast(activity, R.string.security_screen_recording_blocked);
                }
            };
            int initialState = wm.addScreenRecordingCallback(activity.getMainExecutor(), callback);
            if (initialState == WindowManager.SCREEN_RECORDING_STATE_VISIBLE && isSecurityEnabled(activity)) {
                secureActivity(activity);
                showDebouncedSecurityToast(activity, R.string.security_screen_recording_blocked);
            }
            return callback;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    @SuppressLint("MissingPermission")
    public static void unregisterScreenRecordingCallback(@NonNull Activity activity, @Nullable Consumer<Integer> callback) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM || callback == null) {
            return;
        }
        WindowManager wm = activity.getWindowManager();
        if (wm == null) {
            return;
        }
        try {
            wm.removeScreenRecordingCallback(callback);
        } catch (RuntimeException ignored) {
        }
    }

    private static void showDebouncedSecurityToast(@NonNull Context context, int messageResId) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastWarningToastAtMs < WARNING_TOAST_DEBOUNCE_MS) {
            return;
        }
        lastWarningToastAtMs = now;
        Toast.makeText(context.getApplicationContext(), messageResId, Toast.LENGTH_SHORT).show();
    }
}
