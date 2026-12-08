package com.example.billgenerator.widgets;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

import androidx.annotation.NonNull;

import com.example.billgenerator.R;
import com.example.billgenerator.utils.LiveMetalRateManager;
import com.example.billgenerator.utils.LocaleHelper;

public class QuickActionsWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        Context localized = LocaleHelper.onAttach(context.getApplicationContext());
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(localized, appWidgetManager, appWidgetId);
        }
    }

    public static void updateAllWidgets(@NonNull Context context) {
        Context appContext = LocaleHelper.onAttach(context.getApplicationContext());
        AppWidgetManager manager = AppWidgetManager.getInstance(appContext);
        if (manager == null) return;
        ComponentName componentName = new ComponentName(appContext, QuickActionsWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(componentName);
        if (ids != null) {
            for (int id : ids) {
                updateAppWidget(appContext, manager, id);
            }
        }
    }

    private static void updateAppWidget(@NonNull Context context,
                                        @NonNull AppWidgetManager appWidgetManager,
                                        int appWidgetId) {
        SharedPreferences appPrefs = context.getSharedPreferences(LiveMetalRateManager.PREFS_APP_SETTINGS, Context.MODE_PRIVATE);
        SharedPreferences shopPrefs = context.getSharedPreferences(LiveMetalRateManager.PREFS_SHOP_PROFILE, Context.MODE_PRIVATE);

        String shopName = shopPrefs.getString("shop_name", "").trim();
        if (shopName.isEmpty()) {
            shopName = appPrefs.getString("shop_name", "").trim();
        }
        if (shopName.isEmpty()) {
            shopName = context.getString(R.string.app_name);
        }

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_quick_actions);
        views.setTextViewText(R.id.widget_quick_shop_name, shopName);

        views.setOnClickPendingIntent(R.id.widget_quick_root, MetalRateWidgetProvider.createOpenIntent(context, 0, 2710));
        views.setOnClickPendingIntent(R.id.widget_qa_new_bill, MetalRateWidgetProvider.createOpenIntent(context, 1, 2711));
        views.setOnClickPendingIntent(R.id.widget_qa_calc, MetalRateWidgetProvider.createOpenIntent(context, 12, 2712));
        views.setOnClickPendingIntent(R.id.widget_qa_stock, MetalRateWidgetProvider.createOpenIntent(context, 4, 2713));
        views.setOnClickPendingIntent(R.id.widget_qa_udhar, MetalRateWidgetProvider.createOpenIntent(context, 7, 2714));

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }
}
