package com.example.billgenerator.widgets;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;

import com.example.billgenerator.R;
import com.example.billgenerator.utils.LiveMetalRateManager;
import com.example.billgenerator.utils.LocaleHelper;

public class CompactRateWidgetProvider extends AppWidgetProvider {

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent != null && MetalRateWidgetProvider.ACTION_REFRESH_RATES.equals(intent.getAction())) {
            Context appContext = LocaleHelper.onAttach(context.getApplicationContext());
            showUpdatingLabel(appContext);
            PendingResult pendingResult = goAsync();
            LiveMetalRateManager.fetchIfEligible(appContext, true, (status, snapshot) -> {
                try {
                    MetalRateWidgetProvider.updateAllWidgets(appContext);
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
        updateInternal(context, false);
    }

    static void showUpdatingLabel(@NonNull Context context) {
        updateInternal(context, true);
    }

    private static void updateInternal(@NonNull Context context, boolean isRefreshing) {
        Context appContext = LocaleHelper.onAttach(context.getApplicationContext());
        AppWidgetManager manager = AppWidgetManager.getInstance(appContext);
        if (manager == null) return;
        ComponentName componentName = new ComponentName(appContext, CompactRateWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(componentName);
        if (ids != null) {
            for (int id : ids) {
                updateAppWidget(appContext, manager, id, isRefreshing);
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
        String g24Text = MetalRateWidgetProvider.formatRate(g24, notSet);
        String g22Text = MetalRateWidgetProvider.formatRate(g22, notSet);
        String silverText = MetalRateWidgetProvider.formatRate(silver, notSet);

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

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_rates_compact);
        views.setTextViewText(R.id.widget_compact_shop_name, shopName);
        views.setTextViewText(R.id.widget_compact_updated_at, updatedLabel);
        views.setTextViewText(R.id.widget_compact_gold_24k, g24Text);
        views.setTextViewText(R.id.widget_compact_gold_22k, g22Text);
        views.setTextViewText(R.id.widget_compact_silver, silverText);

        views.setOnClickPendingIntent(R.id.widget_compact_root, MetalRateWidgetProvider.createOpenIntent(context, 0, 2720));
        views.setOnClickPendingIntent(R.id.widget_compact_refresh, MetalRateWidgetProvider.createRefreshIntent(context, CompactRateWidgetProvider.class, 2721));

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }
}
