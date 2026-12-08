package com.example.billgenerator.widgets;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;

import com.example.billgenerator.MainActivity;
import com.example.billgenerator.R;
import com.example.billgenerator.utils.LiveMetalRateManager;
import com.example.billgenerator.utils.LocaleHelper;

import java.text.NumberFormat;
import java.util.Locale;

public class MetalRateWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_REFRESH_RATES = "com.example.billgenerator.ACTION_WIDGET_REFRESH_RATES";

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent != null && ACTION_REFRESH_RATES.equals(intent.getAction())) {
            Context appContext = LocaleHelper.onAttach(context.getApplicationContext());
            showUpdatingLabel(appContext);
            CompactRateWidgetProvider.showUpdatingLabel(appContext);
            PendingResult pendingResult = goAsync();
            LiveMetalRateManager.fetchIfEligible(appContext, true, (status, snapshot) -> {
                try {
                    updateAllWidgets(appContext);
                } finally {
                    pendingResult.finish();
                }
            });
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        Context localized = LocaleHelper.onAttach(context.getApplicationContext());
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(localized, appWidgetManager, appWidgetId, false);
        }
    }

    public static void updateAllWidgets(@NonNull Context context) {
        Context appContext = LocaleHelper.onAttach(context.getApplicationContext());
        AppWidgetManager manager = AppWidgetManager.getInstance(appContext);
        if (manager != null) {
            ComponentName componentName = new ComponentName(appContext, MetalRateWidgetProvider.class);
            int[] ids = manager.getAppWidgetIds(componentName);
            if (ids != null) {
                for (int id : ids) {
                    updateAppWidget(appContext, manager, id, false);
                }
            }
        }
        CompactRateWidgetProvider.updateAllWidgets(appContext);
        QuickActionsWidgetProvider.updateAllWidgets(appContext);
    }

    private static void showUpdatingLabel(@NonNull Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return;
        ComponentName componentName = new ComponentName(context, MetalRateWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(componentName);
        if (ids != null) {
            for (int id : ids) {
                updateAppWidget(context, manager, id, true);
            }
        }
    }

    private static void updateAppWidget(@NonNull Context context,
                                        @NonNull AppWidgetManager appWidgetManager,
                                        int appWidgetId,
                                        boolean isRefreshing) {
        SharedPreferences appPrefs = context.getSharedPreferences(LiveMetalRateManager.PREFS_APP_SETTINGS, Context.MODE_PRIVATE);
        SharedPreferences shopPrefs = context.getSharedPreferences(LiveMetalRateManager.PREFS_SHOP_PROFILE, Context.MODE_PRIVATE);

        String shopName = shopPrefs.getString("shop_name", "").trim();
        if (shopName.isEmpty()) {
            shopName = appPrefs.getString("shop_name", "").trim();
        }
        if (shopName.isEmpty()) {
            shopName = context.getString(R.string.app_name);
        }

        String g24 = appPrefs.getString(LiveMetalRateManager.KEY_GOLD_24K, "").trim();
        String g22 = appPrefs.getString(LiveMetalRateManager.KEY_GOLD_22K, "").trim();
        String silver = appPrefs.getString(LiveMetalRateManager.KEY_SILVER, "").trim();
        String updatedAt = appPrefs.getString(LiveMetalRateManager.KEY_UPDATED_AT, "").trim();
        String location = appPrefs.getString(LiveMetalRateManager.KEY_LOCATION, "").trim();

        String notSet = context.getString(R.string.dashboard_rate_not_set);
        String g24Text = formatRate(g24, notSet);
        String g22Text = formatRate(g22, notSet);
        String silverText = formatRate(silver, notSet);

        String updatedLabel;
        if (isRefreshing) {
            updatedLabel = context.getString(R.string.widget_refreshing);
        } else if (!TextUtils.isEmpty(updatedAt) && !TextUtils.isEmpty(location)) {
            updatedLabel = context.getString(R.string.widget_updated_loc_fmt, location, updatedAt);
        } else if (!TextUtils.isEmpty(updatedAt)) {
            updatedLabel = updatedAt;
        } else {
            updatedLabel = notSet;
        }

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_metal_rates);
        views.setTextViewText(R.id.widget_shop_name, shopName);
        views.setTextViewText(R.id.widget_updated_at, updatedLabel);
        views.setTextViewText(R.id.widget_gold_24k, g24Text);
        views.setTextViewText(R.id.widget_gold_22k, g22Text);
        views.setTextViewText(R.id.widget_silver, silverText);

        views.setOnClickPendingIntent(R.id.widget_root, createOpenIntent(context, 0, 2700));
        views.setOnClickPendingIntent(R.id.widget_btn_new_bill, createOpenIntent(context, 1, 2701));
        views.setOnClickPendingIntent(R.id.widget_btn_calc, createOpenIntent(context, 12, 2702));
        views.setOnClickPendingIntent(R.id.widget_btn_refresh, createRefreshIntent(context, MetalRateWidgetProvider.class, 2703));

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }

    static String formatRate(String raw, String fallback) {
        if (TextUtils.isEmpty(raw)) return fallback;
        try {
            double val = Double.parseDouble(raw.replace(",", "").trim());
            NumberFormat nf = NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-IN"));
            return "₹" + nf.format(Math.round(val));
        } catch (NumberFormatException ignored) {
            return "₹" + raw;
        }
    }

    static PendingIntent createOpenIntent(@NonNull Context context, int destination, int requestCode) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.putExtra(MainActivity.EXTRA_OPEN_DESTINATION, destination);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    static PendingIntent createRefreshIntent(@NonNull Context context, Class<?> targetClass, int requestCode) {
        Intent intent = new Intent(context, targetClass);
        intent.setAction(ACTION_REFRESH_RATES);
        return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }
}
