package com.example.billgenerator.utils;

import android.Manifest;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Build;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;

import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;

import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class PrinterUtils {

    private static final String TAG = "PrinterUtils";
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private static final String PREF_PRINT_WIDTH_PX = "thermal_print_width_px";
    private static final String PREF_PRINT_DUPLICATE = "thermal_print_duplicate_copy";
    public static final int WIDTH_58MM_PX = 384;
    public static final int WIDTH_80MM_PX = 576;

    public static void printBill(Context context, int billId) {
        if (!checkPermissions(context)) {
            Toast.makeText(context, R.string.print_bt_perm_required, Toast.LENGTH_SHORT).show();
            return;
        }

        BluetoothManager bluetoothManager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter bluetoothAdapter = bluetoothManager != null ? bluetoothManager.getAdapter() : null;
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled()) {
            Toast.makeText(context, R.string.print_enable_bt, Toast.LENGTH_SHORT).show();
            return;
        }

        if (ActivityCompat.checkSelfPermission(context,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? Manifest.permission.BLUETOOTH_CONNECT : Manifest.permission.BLUETOOTH) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(context, R.string.print_bt_perm_required, Toast.LENGTH_SHORT).show();
            return;
        }

        Set<BluetoothDevice> pairedDevices = bluetoothAdapter.getBondedDevices();
        if (pairedDevices == null || pairedDevices.isEmpty()) {
            Toast.makeText(context, R.string.print_no_paired_printers, Toast.LENGTH_SHORT).show();
            return;
        }

        showPrintOptionsDialog(context, billId, pairedDevices);
    }

    private static void showPrintOptionsDialog(Context context, int billId, Set<BluetoothDevice> pairedDevices) {
        SharedPreferences prefs = context.getSharedPreferences(LiveMetalRateManager.PREFS_APP_SETTINGS, Context.MODE_PRIVATE);
        int savedWidth = prefs.getInt(PREF_PRINT_WIDTH_PX, WIDTH_58MM_PX);
        boolean savedDup = prefs.getBoolean(PREF_PRINT_DUPLICATE, false);

        int padPx = Math.round(16 * context.getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padPx, padPx / 2, padPx, padPx / 2);

        RadioGroup radioGroup = new RadioGroup(context);
        RadioButton rb58 = new RadioButton(context);
        rb58.setId(View.generateViewId());
        rb58.setText(R.string.print_width_58mm);
        RadioButton rb80 = new RadioButton(context);
        rb80.setId(View.generateViewId());
        rb80.setText(R.string.print_width_80mm);
        radioGroup.addView(rb58);
        radioGroup.addView(rb80);
        if (savedWidth == WIDTH_80MM_PX) {
            rb80.setChecked(true);
        } else {
            rb58.setChecked(true);
        }
        container.addView(radioGroup);

        CheckBox cbDup = new CheckBox(context);
        cbDup.setText(R.string.print_duplicate_copy_check);
        cbDup.setChecked(savedDup);
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cbLp.topMargin = padPx / 2;
        cbDup.setLayoutParams(cbLp);
        container.addView(cbDup);

        com.example.billgenerator.security.ScreenSecurityHelper.showSecurePlatformAlertDialog(new AlertDialog.Builder(context)
                .setTitle(R.string.print_options_title)
                .setView(container)
                .setPositiveButton(R.string.print_continue_btn, (d, w) -> {
                    int widthPx = rb80.isChecked() ? WIDTH_80MM_PX : WIDTH_58MM_PX;
                    boolean duplicateCopy = cbDup.isChecked();
                    prefs.edit()
                            .putInt(PREF_PRINT_WIDTH_PX, widthPx)
                            .putBoolean(PREF_PRINT_DUPLICATE, duplicateCopy)
                            .apply();
                    showPrinterPicker(context, billId, pairedDevices, widthPx, duplicateCopy);
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private static void showPrinterPicker(Context context, int billId, Set<BluetoothDevice> pairedDevices,
                                          int widthPx, boolean duplicateCopy) {
        List<BluetoothDevice> printerList = new ArrayList<>(pairedDevices);
        String[] deviceNames = new String[printerList.size()];
        for (int i = 0; i < printerList.size(); i++) {
            BluetoothDevice device = printerList.get(i);
            String name = "Unknown Device";
            try {
                if (ActivityCompat.checkSelfPermission(context,
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? Manifest.permission.BLUETOOTH_CONNECT : Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED) {
                    name = device.getName();
                }
            } catch (SecurityException ignored) {}
            deviceNames[i] = (name != null ? name : "Unknown") + "\n" + device.getAddress();
        }

        com.example.billgenerator.security.ScreenSecurityHelper.showSecurePlatformAlertDialog(new AlertDialog.Builder(context)
                .setTitle(R.string.print_select_printer)
                .setItems(deviceNames, (dialog, which) -> {
                    BluetoothDevice device = printerList.get(which);
                    Bitmap billBitmap = createBillBitmap(context, billId, widthPx, duplicateCopy);
                    if (billBitmap == null) {
                        Toast.makeText(context, context.getString(R.string.print_failed_fmt, "Bill not found"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    new Thread(() -> performPrint(context, device, billBitmap)).start();
                }));
    }

    private static void performPrint(Context context, BluetoothDevice device, Bitmap billBitmap) {
        if (ActivityCompat.checkSelfPermission(context,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? Manifest.permission.BLUETOOTH_CONNECT : Manifest.permission.BLUETOOTH) != PackageManager.PERMISSION_GRANTED) {
            if (billBitmap != null && !billBitmap.isRecycled()) {
                billBitmap.recycle();
            }
            return;
        }

        BluetoothSocket socket = null;
        try {
            try {
                socket = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID);
                socket.connect();
            } catch (Exception e) {
                socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                socket.connect();
            }

            Thread.sleep(800);
            OutputStream out = socket.getOutputStream();

            // 1. Reset and Wake-up
            out.write(new byte[]{0x1B, 0x40});
            out.flush();
            Thread.sleep(200);

            // 2. Render crisp monochrome-ready bitmap (supports Hindi/Gujarati natively)
            byte[] imageBytes = decodeBitmapToEscPos(billBitmap);

            // 3. Send Image Data in chunks
            int chunkSize = 256;
            for (int i = 0; i < imageBytes.length; i += chunkSize) {
                int end = Math.min(imageBytes.length, i + chunkSize);
                out.write(imageBytes, i, end - i);
                out.flush();
                Thread.sleep(45);
            }

            // 4. Feed paper
            out.write(new byte[]{0x1B, 0x64, 0x05});
            out.flush();

            Thread.sleep(1500);
            socket.close();

            new android.os.Handler(context.getMainLooper()).post(() ->
                    Toast.makeText(context, R.string.print_sent_success, Toast.LENGTH_SHORT).show());
        } catch (Exception e) {
            Log.e(TAG, "Print failed", e);
            new android.os.Handler(context.getMainLooper()).post(() ->
                    Toast.makeText(context, context.getString(R.string.print_failed_fmt, e.getMessage()), Toast.LENGTH_LONG).show());
        } finally {
            if (billBitmap != null && !billBitmap.isRecycled()) {
                billBitmap.recycle();
            }
            if (socket != null) {
                try { socket.close(); } catch (IOException ignored) {}
            }
        }
    }

    private static Bitmap createBillBitmap(Context context, int billId, int widthPx, boolean duplicateCopy) {
        databaseSystem dbHelper = databaseSystem.getInstance(context);
        SharedPreferences prefs = context.getSharedPreferences("shop_profile_prefs", Context.MODE_PRIVATE);

        String shopName = prefs.getString("shop_name", context.getString(R.string.app_name));
        String address = prefs.getString("address", "");
        String phone = prefs.getString("phone", "");

        Cursor billCursor = dbHelper.getBillDetails(billId);
        if (billCursor == null) return null;
        try {
            if (!billCursor.moveToFirst()) return null;

            LayoutInflater inflater = LayoutInflater.from(context);
            View view = inflater.inflate(R.layout.layout_print_bill, null);

            TextView tvDupBanner = view.findViewById(R.id.print_token_copy_banner);
            if (tvDupBanner != null) {
                tvDupBanner.setVisibility(duplicateCopy ? View.VISIBLE : View.GONE);
            }

            ((TextView) view.findViewById(R.id.shop_name)).setText(shopName.toUpperCase());
            TextView tvAddress = view.findViewById(R.id.shop_address);
            if (!address.isEmpty()) tvAddress.setText(address); else tvAddress.setVisibility(View.GONE);

            TextView tvPhone = view.findViewById(R.id.shop_phone);
            if (!phone.isEmpty()) tvPhone.setText(context.getString(R.string.pdf_phone) + ": " + phone); else tvPhone.setVisibility(View.GONE);

            String shopGstin = prefs.getString("gstin", "");
            TextView tvGstin = view.findViewById(R.id.shop_gstin);
            String billType = billCursor.getString(billCursor.getColumnIndexOrThrow("bill_type"));
            boolean isGstBill = "GST".equalsIgnoreCase(billType) || "GST Bill".equalsIgnoreCase(billType);

            if (isGstBill && !shopGstin.isEmpty()) {
                tvGstin.setText("GSTIN: " + shopGstin);
                tvGstin.setVisibility(View.VISIBLE);
            } else {
                tvGstin.setVisibility(View.GONE);
            }

            String billDate = billCursor.getString(billCursor.getColumnIndexOrThrow("bill_date"));
            ((TextView) view.findViewById(R.id.bill_id)).setText(context.getString(R.string.print_bill_id_fmt, billId));

            TextView tvBillTypeLabel = view.findViewById(R.id.bill_type_label);
            if (isGstBill) {
                tvBillTypeLabel.setText(R.string.tax_invoice);
                tvBillTypeLabel.setVisibility(View.VISIBLE);
            } else {
                tvBillTypeLabel.setVisibility(View.GONE);
            }
            ((TextView) view.findViewById(R.id.bill_date)).setText(context.getString(R.string.print_date_fmt, formatDate(billDate)));
            ((TextView) view.findViewById(R.id.customer_name)).setText(context.getString(R.string.print_cust_fmt, billCursor.getString(billCursor.getColumnIndexOrThrow("name"))));

            LinearLayout itemsContainer = view.findViewById(R.id.items_container);
            try (Cursor itemCursor = dbHelper.getItemsForBill(billId)) {
                if (itemCursor != null && itemCursor.moveToFirst()) {
                    do {
                        View row = inflater.inflate(R.layout.layout_print_item_row, itemsContainer, false);
                        String name = itemCursor.getString(itemCursor.getColumnIndexOrThrow("name"));
                        double weight = itemCursor.getDouble(itemCursor.getColumnIndexOrThrow("weight"));
                        String weightStr = String.format(Locale.getDefault(), "%.3f g", weight);

                        ((TextView) row.findViewById(R.id.item_name)).setText(name);
                        ((TextView) row.findViewById(R.id.item_weight)).setText(weightStr);

                        itemsContainer.addView(row);
                    } while (itemCursor.moveToNext());
                }
            }

            double totalAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("total_amount"));
            double billedAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("billed_amount"));
            double paidAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("paid_amount"));
            double debtAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("debt_amount"));

            ((TextView) view.findViewById(R.id.billed_amount)).setText(String.format(Locale.getDefault(), "₹%.2f", billedAmount));
            ((TextView) view.findViewById(R.id.total_amount)).setText(String.format(Locale.getDefault(), "₹%.2f", totalAmount));
            ((TextView) view.findViewById(R.id.paid_amount)).setText(String.format(Locale.getDefault(), "₹%.2f", paidAmount));
            ((TextView) view.findViewById(R.id.remaining_amount)).setText(String.format(Locale.getDefault(), "₹%.2f", debtAmount));

            String paymentDetails = billCursor.getString(billCursor.getColumnIndexOrThrow("payment_details"));
            if (paymentDetails != null && (paymentDetails.contains("Cash:") || paymentDetails.contains("Online:"))) {
                TextView tvBreakdown = view.findViewById(R.id.payment_breakdown_text);
                tvBreakdown.setVisibility(View.VISIBLE);
                tvBreakdown.setText(paymentDetails);
            }

            LinearLayout returnContainer = view.findViewById(R.id.return_items_container);
            double totalDeduction = 0;
            boolean hasReturns = false;

            String mainReturnType = billCursor.getString(billCursor.getColumnIndexOrThrow("return_item_type"));
            double mainReturnWeight = billCursor.getDouble(billCursor.getColumnIndexOrThrow("return_item_weight"));
            double mainReturnDeduct = billCursor.getDouble(billCursor.getColumnIndexOrThrow("return_item_deduct_amount"));

            if (mainReturnType != null && !mainReturnType.isEmpty() && mainReturnWeight > 0) {
                hasReturns = true;
                View row = inflater.inflate(R.layout.layout_print_item_row, returnContainer, false);
                ((TextView) row.findViewById(R.id.item_name)).setText(context.getString(R.string.print_return_item_suffix, mainReturnType));
                ((TextView) row.findViewById(R.id.item_weight)).setText(String.format(Locale.getDefault(), "%.3f g", mainReturnWeight));
                returnContainer.addView(row);
                totalDeduction += mainReturnDeduct;
            }

            try (Cursor returnCursor = dbHelper.getReturnItemsForBill(billId)) {
                if (returnCursor != null && returnCursor.moveToFirst()) {
                    hasReturns = true;
                    do {
                        String type = returnCursor.getString(returnCursor.getColumnIndexOrThrow("return_type"));
                        double weight = returnCursor.getDouble(returnCursor.getColumnIndexOrThrow("return_weight"));
                        double deduct = returnCursor.getDouble(returnCursor.getColumnIndexOrThrow("return_deduct_amount"));

                        if (java.util.Objects.equals(type, mainReturnType) && Math.abs(weight - mainReturnWeight) < 0.001) continue;

                        View row = inflater.inflate(R.layout.layout_print_item_row, returnContainer, false);
                        ((TextView) row.findViewById(R.id.item_name)).setText(
                                context.getString(R.string.print_return_item_suffix, type != null ? type : context.getString(R.string.pdf_metal_fallback)));
                        ((TextView) row.findViewById(R.id.item_weight)).setText(String.format(Locale.getDefault(), "%.3f g", weight));

                        returnContainer.addView(row);
                        totalDeduction += deduct;
                    } while (returnCursor.moveToNext());
                }
            }

            if (hasReturns) {
                view.findViewById(R.id.return_section).setVisibility(View.VISIBLE);
            }

            if (totalDeduction > 0) {
                view.findViewById(R.id.deduction_row).setVisibility(View.VISIBLE);
                ((TextView) view.findViewById(R.id.deduction_amount)).setText(String.format(Locale.getDefault(), "- ₹%.2f", totalDeduction));
            }

            view.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());

            Bitmap bitmap = Bitmap.createBitmap(view.getMeasuredWidth(), view.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.WHITE);
            view.draw(canvas);
            return bitmap;
        } finally {
            billCursor.close();
        }
    }

    private static byte[] decodeBitmapToEscPos(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int bwWidth = (width + 7) / 8;

        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream(8 + bwWidth * height);

        bytes.write(0x1D);
        bytes.write(0x76);
        bytes.write(0x30);
        bytes.write(0x00);
        bytes.write(bwWidth % 256);
        bytes.write(bwWidth / 256);
        bytes.write(height % 256);
        bytes.write(height / 256);

        int[] rowPixels = new int[width];
        for (int y = 0; y < height; y++) {
            bitmap.getPixels(rowPixels, 0, width, 0, y, width, 1);
            for (int x = 0; x < bwWidth; x++) {
                byte b = 0;
                for (int bit = 0; bit < 8; bit++) {
                    int px = x * 8 + bit;
                    if (px < width) {
                        int pixel = rowPixels[px];
                        int alpha = (pixel >>> 24) & 0xff;
                        if (alpha > 64) {
                            int red = (pixel >> 16) & 0xff;
                            int green = (pixel >> 8) & 0xff;
                            int blue = pixel & 0xff;
                            int luma = (77 * red + 150 * green + 29 * blue) >> 8;
                            if (luma < 140) {
                                b |= (1 << (7 - bit));
                            }
                        }
                    }
                }
                bytes.write(b);
            }
        }
        return bytes.toByteArray();
    }

    private static String formatDate(String dateStr) {
        if (dateStr == null) return "";
        try {
            SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            SimpleDateFormat outputFormat = new SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault());
            Date date = inputFormat.parse(dateStr);
            return date != null ? outputFormat.format(date) : dateStr;
        } catch (Exception e) { return dateStr; }
    }

    private static boolean checkPermissions(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        }
        return ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED;
    }
}
