package com.example.billgenerator.utils;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.billgenerator.MainActivity;
import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class RateAlertManager {

    private static final String TAG = "RateAlertManager";
    public static final String PREFS_RATE_ALERTS = "rate_alert_prefs";
    private static final String CHANNEL_ID = "rate_alert_channel";

    private static final String KEY_GOLD_LOW_ENABLED = "gold_low_enabled";
    private static final String KEY_GOLD_LOW_TARGET = "gold_low_target";
    private static final String KEY_GOLD_HIGH_ENABLED = "gold_high_enabled";
    private static final String KEY_GOLD_HIGH_TARGET = "gold_high_target";

    private static final String KEY_SILVER_LOW_ENABLED = "silver_low_enabled";
    private static final String KEY_SILVER_LOW_TARGET = "silver_low_target";
    private static final String KEY_SILVER_HIGH_ENABLED = "silver_high_enabled";
    private static final String KEY_SILVER_HIGH_TARGET = "silver_high_target";

    private static final String KEY_NOTIFIED_PREFIX = "last_notified_";

    public enum AlertRule {
        GOLD_LOW(3301),
        GOLD_HIGH(3302),
        SILVER_LOW(3303),
        SILVER_HIGH(3304);

        public final int notificationId;

        AlertRule(int notificationId) {
            this.notificationId = notificationId;
        }
    }

    public static final class AlertConfig {
        public final boolean goldLowEnabled;
        public final long goldLowTarget;
        public final boolean goldHighEnabled;
        public final long goldHighTarget;
        public final boolean silverLowEnabled;
        public final long silverLowTarget;
        public final boolean silverHighEnabled;
        public final long silverHighTarget;

        public AlertConfig(boolean goldLowEnabled, long goldLowTarget,
                           boolean goldHighEnabled, long goldHighTarget,
                           boolean silverLowEnabled, long silverLowTarget,
                           boolean silverHighEnabled, long silverHighTarget) {
            this.goldLowEnabled = goldLowEnabled;
            this.goldLowTarget = Math.max(0L, goldLowTarget);
            this.goldHighEnabled = goldHighEnabled;
            this.goldHighTarget = Math.max(0L, goldHighTarget);
            this.silverLowEnabled = silverLowEnabled;
            this.silverLowTarget = Math.max(0L, silverLowTarget);
            this.silverHighEnabled = silverHighEnabled;
            this.silverHighTarget = Math.max(0L, silverHighTarget);
        }

        public boolean hasAnyEnabled() {
            return (goldLowEnabled && goldLowTarget > 0)
                    || (goldHighEnabled && goldHighTarget > 0)
                    || (silverLowEnabled && silverLowTarget > 0)
                    || (silverHighEnabled && silverHighTarget > 0);
        }
    }

    private RateAlertManager() {
    }

    @NonNull
    public static AlertConfig loadConfig(@NonNull Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS_RATE_ALERTS, Context.MODE_PRIVATE);
        return new AlertConfig(
                sp.getBoolean(KEY_GOLD_LOW_ENABLED, false),
                sp.getLong(KEY_GOLD_LOW_TARGET, 0L),
                sp.getBoolean(KEY_GOLD_HIGH_ENABLED, false),
                sp.getLong(KEY_GOLD_HIGH_TARGET, 0L),
                sp.getBoolean(KEY_SILVER_LOW_ENABLED, false),
                sp.getLong(KEY_SILVER_LOW_TARGET, 0L),
                sp.getBoolean(KEY_SILVER_HIGH_ENABLED, false),
                sp.getLong(KEY_SILVER_HIGH_TARGET, 0L)
        );
    }

    public static void saveConfig(@NonNull Context context, @NonNull AlertConfig config) {
        SharedPreferences sp = context.getSharedPreferences(PREFS_RATE_ALERTS, Context.MODE_PRIVATE);
        sp.edit()
                .putBoolean(KEY_GOLD_LOW_ENABLED, config.goldLowEnabled)
                .putLong(KEY_GOLD_LOW_TARGET, config.goldLowTarget)
                .putBoolean(KEY_GOLD_HIGH_ENABLED, config.goldHighEnabled)
                .putLong(KEY_GOLD_HIGH_TARGET, config.goldHighTarget)
                .putBoolean(KEY_SILVER_LOW_ENABLED, config.silverLowEnabled)
                .putLong(KEY_SILVER_LOW_TARGET, config.silverLowTarget)
                .putBoolean(KEY_SILVER_HIGH_ENABLED, config.silverHighEnabled)
                .putLong(KEY_SILVER_HIGH_TARGET, config.silverHighTarget)
                .apply();
    }

    @NonNull
    public static List<AlertRule> evaluateAlerts(long gold24kPer10g, long silverPerKg, @NonNull AlertConfig config) {
        List<AlertRule> triggered = new ArrayList<>();
        if (gold24kPer10g > 0) {
            if (config.goldLowEnabled && config.goldLowTarget > 0 && gold24kPer10g <= config.goldLowTarget) {
                triggered.add(AlertRule.GOLD_LOW);
            }
            if (config.goldHighEnabled && config.goldHighTarget > 0 && gold24kPer10g >= config.goldHighTarget) {
                triggered.add(AlertRule.GOLD_HIGH);
            }
        }
        if (silverPerKg > 0) {
            if (config.silverLowEnabled && config.silverLowTarget > 0 && silverPerKg <= config.silverLowTarget) {
                triggered.add(AlertRule.SILVER_LOW);
            }
            if (config.silverHighEnabled && config.silverHighTarget > 0 && silverPerKg >= config.silverHighTarget) {
                triggered.add(AlertRule.SILVER_HIGH);
            }
        }
        return triggered;
    }

    public static void checkAndNotifyIfTriggered(@NonNull Context context, long gold24kPer10g, long silverPerKg) {
        Context appContext = LocaleHelper.onAttach(context.getApplicationContext());
        AlertConfig config = loadConfig(appContext);
        if (!config.hasAnyEnabled()) {
            return;
        }

        List<AlertRule> triggered = evaluateAlerts(gold24kPer10g, silverPerKg, config);
        if (triggered.isEmpty()) {
            return;
        }

        String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        SharedPreferences sp = appContext.getSharedPreferences(PREFS_RATE_ALERTS, Context.MODE_PRIVATE);
        ensureChannel(appContext);

        try {
            databaseSystem dbHelper = databaseSystem.getInstance(appContext);
            for (AlertRule rule : triggered) {
                String notifiedKey = KEY_NOTIFIED_PREFIX + rule.name();
                if (todayIso.equals(sp.getString(notifiedKey, ""))) {
                    continue;
                }

                String title;
                String message;
                switch (rule) {
                    case GOLD_LOW:
                        title = appContext.getString(R.string.rate_alert_gold_low_title);
                        message = appContext.getString(R.string.rate_alert_gold_low_msg_fmt, gold24kPer10g, config.goldLowTarget);
                        break;
                    case GOLD_HIGH:
                        title = appContext.getString(R.string.rate_alert_gold_high_title);
                        message = appContext.getString(R.string.rate_alert_gold_high_msg_fmt, gold24kPer10g, config.goldHighTarget);
                        break;
                    case SILVER_LOW:
                        title = appContext.getString(R.string.rate_alert_silver_low_title);
                        message = appContext.getString(R.string.rate_alert_silver_low_msg_fmt, silverPerKg, config.silverLowTarget);
                        break;
                    case SILVER_HIGH:
                    default:
                        title = appContext.getString(R.string.rate_alert_silver_high_title);
                        message = appContext.getString(R.string.rate_alert_silver_high_msg_fmt, silverPerKg, config.silverHighTarget);
                        break;
                }

                postNotificationIfPermitted(appContext, rule.notificationId, title, message);
                dbHelper.insertNotificationHistory(0, "Bullion Rate Alert", message, "RATE_ALERT_" + rule.name(), todayIso);
                sp.edit().putString(notifiedKey, todayIso).apply();
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed checking/notifying rate alerts", e);
        }
    }

    private static void postNotificationIfPermitted(@NonNull Context context, int notificationId,
                                                    @NonNull String title, @NonNull String message) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.putExtra(MainActivity.EXTRA_OPEN_DESTINATION, 0);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true);

        NotificationManagerCompat.from(context).notify(notificationId, builder.build());
    }

    private static void ensureChannel(@NonNull Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.rate_alert_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription(context.getString(R.string.rate_alert_channel_desc));
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }
}
