package com.example.billgenerator.workers;

import android.Manifest;
import android.app.PendingIntent;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.billgenerator.MainActivity;
import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.utils.LocaleHelper;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class DebtReminderWorker extends Worker {

    private static final String CHANNEL_ID = "debt_reminder_channel";
    private static final String NOTIFICATION_TYPE = "DEBT_DUE";
    private static final String NOTIFICATION_TYPE_PDC = "PDC_DUE";

    public DebtReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = LocaleHelper.onAttach(getApplicationContext());
        databaseSystem dbHelper = databaseSystem.getInstance(context);
        ensureNotificationChannel(context);

        SimpleDateFormat isoFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        String todayIso = isoFmt.format(new Date());
        java.util.Calendar tomorrowCal = java.util.Calendar.getInstance();
        tomorrowCal.add(java.util.Calendar.DAY_OF_YEAR, 1);
        String tomorrowIso = isoFmt.format(tomorrowCal.getTime());

        Cursor dueCursor = null;
        try {
            dueCursor = dbHelper.fetchDueDebtBills(todayIso);
            if (dueCursor != null) {
                int billIdCol = dueCursor.getColumnIndexOrThrow("bill_id");
                int customerIdCol = dueCursor.getColumnIndexOrThrow("customer_id");
                int nameCol = dueCursor.getColumnIndexOrThrow("name");
                int phoneCol = dueCursor.getColumnIndexOrThrow("phone");
                int debtAmountCol = dueCursor.getColumnIndexOrThrow("debt_amount");

                while (dueCursor.moveToNext()) {
                    int billId = dueCursor.getInt(billIdCol);
                    int customerId = dueCursor.getInt(customerIdCol);
                    String customerName = dueCursor.getString(nameCol);
                    double debtAmount = dueCursor.getDouble(debtAmountCol);

                    if (dbHelper.hasNotificationSentForBill(billId, NOTIFICATION_TYPE, todayIso)) {
                        continue;
                    }

                    String amountStr = String.format(Locale.US, "%.2f", debtAmount);
                    String message = context.getString(R.string.notif_debt_reminder_msg_fmt, customerName, amountStr);
                    String customerPhone = dueCursor.getString(phoneCol);
                    showNotificationIfAllowed(context, billId, customerId, customerName, message, customerPhone, amountStr);
                    dbHelper.insertNotificationHistory(billId, customerName, message, NOTIFICATION_TYPE, todayIso);
                }
            }

            boolean pdcEnabled = context.getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE)
                    .getBoolean("enable_pdc", true);
            if (pdcEnabled) {
                processDuePdcReminders(context, dbHelper, todayIso, tomorrowIso);
            }
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        } finally {
            if (dueCursor != null) {
                dueCursor.close();
            }
        }
    }

    private void processDuePdcReminders(Context context, databaseSystem dbHelper, String todayIso, String tomorrowIso) {
        try (Cursor pdcCursor = dbHelper.fetchDuePdcBills(todayIso, tomorrowIso)) {
            if (pdcCursor == null) return;
            int billIdCol = pdcCursor.getColumnIndexOrThrow("bill_id");
            int customerIdCol = pdcCursor.getColumnIndexOrThrow("customer_id");
            int nameCol = pdcCursor.getColumnIndexOrThrow("name");
            int billedCol = pdcCursor.getColumnIndexOrThrow("billed_amount");
            int totalCol = pdcCursor.getColumnIndexOrThrow("total_amount");
            int pdcDateCol = pdcCursor.getColumnIndexOrThrow("pdc_date");

            while (pdcCursor.moveToNext()) {
                int billId = pdcCursor.getInt(billIdCol);
                int customerId = pdcCursor.getInt(customerIdCol);
                String customerName = pdcCursor.getString(nameCol);
                double billedAmount = pdcCursor.getDouble(billedCol);
                if (Math.abs(billedAmount) <= 0.001) {
                    billedAmount = pdcCursor.getDouble(totalCol);
                }
                String pdcDate = pdcCursor.getString(pdcDateCol);
                if (pdcDate == null) continue;

                if (dbHelper.hasNotificationSentForBill(billId, NOTIFICATION_TYPE_PDC, todayIso)) {
                    continue;
                }

                boolean isToday = todayIso.equals(pdcDate.trim());
                String title = context.getString(
                        isToday ? R.string.notif_pdc_due_today_title_fmt : R.string.notif_pdc_due_tomorrow_title_fmt,
                        customerName);
                String amountFormatted = String.format(Locale.US, "₹%.2f", Math.abs(billedAmount));
                String message = context.getString(
                        R.string.notif_pdc_due_msg_fmt,
                        billId,
                        customerName,
                        amountFormatted,
                        pdcDate.trim());

                showPdcNotificationIfAllowed(context, billId, customerId, title, message);
                dbHelper.insertNotificationHistory(billId, customerName, message, NOTIFICATION_TYPE_PDC, todayIso);
            }
        } catch (Exception e) {
            Log.e("DebtReminderWorker", "Error processing PDC due reminders", e);
        }
    }

    private void showPdcNotificationIfAllowed(Context context, int billId, int customerId, String title, String message) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.putExtra(MainActivity.EXTRA_OPEN_DESTINATION, 5); // Notification History / Bill detail
        openIntent.putExtra(MainActivity.EXTRA_OPEN_CUSTOMER_ID, customerId);
        openIntent.putExtra(MainActivity.EXTRA_OPEN_BILL_ID, billId);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                10000 + billId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(contentIntent)
                .setAutoCancel(true);

        NotificationManagerCompat.from(context).notify(19000 + billId, builder.build());
    }

    private void ensureNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription(context.getString(R.string.notif_channel_desc));
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void showNotificationIfAllowed(Context context, int billId, int customerId, String customerName, String message, String phone, String amountStr) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.putExtra(MainActivity.EXTRA_OPEN_DESTINATION, 3);
        openIntent.putExtra(MainActivity.EXTRA_OPEN_CUSTOMER_ID, customerId);
        openIntent.putExtra(MainActivity.EXTRA_OPEN_BILL_ID, billId);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                billId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(context.getString(R.string.notif_debt_due_title_fmt, customerName))
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(contentIntent)
                .setAutoCancel(true);

        String normalizedPhone = normalizePhone(phone);
        if (!normalizedPhone.isEmpty()) {
            try {
                String url = "https://api.whatsapp.com/send?phone=" + normalizedPhone + "&text=" +
                        Uri.encode(context.getString(R.string.notif_whatsapp_msg_fmt, customerName, amountStr));
                Intent whatsappIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                PendingIntent whatsappPendingIntent = PendingIntent.getActivity(
                        context,
                        billId + 1000,
                        whatsappIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );
                builder.addAction(R.drawable.ic_whatsapp, context.getString(R.string.notif_whatsapp_remind), whatsappPendingIntent);
            } catch (Exception e) {
                Log.e("DebtReminderWorker", "Error creating WhatsApp URL", e);
            }
        }

        NotificationManagerCompat.from(context).notify(9000 + billId, builder.build());
    }

    private String normalizePhone(String phone) {
        if (phone == null) return "";
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.length() == 10) return "91" + digits;
        if (digits.length() == 11 && digits.startsWith("0")) return "91" + digits.substring(1);
        return digits;
    }
}
