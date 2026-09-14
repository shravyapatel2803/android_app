package com.example.billgenerator.utils;

import android.Manifest;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;

import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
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

    public static void printBill(Context context, int billId) {
        if (!checkPermissions(context)) {
            Toast.makeText(context, "Bluetooth permissions required", Toast.LENGTH_SHORT).show();
            return;
        }

        BluetoothAdapter bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled()) {
            Toast.makeText(context, "Please enable Bluetooth", Toast.LENGTH_SHORT).show();
            return;
        }

        if (ActivityCompat.checkSelfPermission(context, 
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? Manifest.permission.BLUETOOTH_CONNECT : Manifest.permission.BLUETOOTH) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(context, "Bluetooth permissions required", Toast.LENGTH_SHORT).show();
            return;
        }

        Set<BluetoothDevice> pairedDevices = bluetoothAdapter.getBondedDevices();
        if (pairedDevices.isEmpty()) {
            Toast.makeText(context, "No paired Bluetooth printers found", Toast.LENGTH_SHORT).show();
            return;
        }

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

        new AlertDialog.Builder(context)
                .setTitle("Select Printer (OpenLabel Mode)")
                .setItems(deviceNames, (dialog, which) -> {
                    BluetoothDevice device = printerList.get(which);
                    new Thread(() -> performPrint(context, device, billId)).start();
                })
                .show();
    }

    private static void performPrint(Context context, BluetoothDevice device, int billId) {
        if (ActivityCompat.checkSelfPermission(context, 
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? Manifest.permission.BLUETOOTH_CONNECT : Manifest.permission.BLUETOOTH) != PackageManager.PERMISSION_GRANTED) {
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
            
            Thread.sleep(1000); 
            OutputStream out = socket.getOutputStream();

            // 1. Reset and Wake-up
            out.write(new byte[]{0x1B, 0x40}); 
            out.flush();
            Thread.sleep(200);

            // 2. Convert Bill to Image (OpenLabel uses this for 100% compatibility)
            Bitmap billBitmap = createBillBitmap(context, billId);
            byte[] imageBytes = decodeBitmapToEscPos(billBitmap);

            // 3. Send Image Data in chunks
            int chunkSize = 256;
            for (int i = 0; i < imageBytes.length; i += chunkSize) {
                int end = Math.min(imageBytes.length, i + chunkSize);
                out.write(imageBytes, i, end - i);
                out.flush();
                Thread.sleep(50);
            }

            // 4. Feed paper
            out.write(new byte[]{0x1B, 0x64, 0x05});
            out.flush();
            
            Thread.sleep(2000);
            socket.close();

            new android.os.Handler(context.getMainLooper()).post(() -> 
                Toast.makeText(context, "Print Sent Successfully", Toast.LENGTH_SHORT).show());
        } catch (Exception e) {
            Log.e(TAG, "Print failed", e);
            new android.os.Handler(context.getMainLooper()).post(() -> 
                Toast.makeText(context, "Printing failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
        } finally {
            if (socket != null) {
                try { socket.close(); } catch (IOException ignored) {}
            }
        }
    }

    private static Bitmap createBillBitmap(Context context, int billId) {
        databaseSystem dbHelper = new databaseSystem(context);
        SharedPreferences prefs = context.getSharedPreferences("shop_profile_prefs", Context.MODE_PRIVATE);

        String shopName = prefs.getString("shop_name", "Bill Generator");
        String address = prefs.getString("address", "");
        String phone = prefs.getString("phone", "");

        Cursor billCursor = dbHelper.getBillDetails(billId);
        if (billCursor == null || !billCursor.moveToFirst()) return null;

        // Inflate the layout
        LayoutInflater inflater = LayoutInflater.from(context);
        View view = inflater.inflate(R.layout.layout_print_bill, null);

        // Populate Shop Details
        ((TextView) view.findViewById(R.id.shop_name)).setText(shopName.toUpperCase());
        TextView tvAddress = view.findViewById(R.id.shop_address);
        if (!address.isEmpty()) tvAddress.setText(address); else tvAddress.setVisibility(View.GONE);
        
        TextView tvPhone = view.findViewById(R.id.shop_phone);
        if (!phone.isEmpty()) tvPhone.setText("Ph: " + phone); else tvPhone.setVisibility(View.GONE);

        // Shop GSTIN
        String shopGstin = prefs.getString("shop_gstin", "");
        TextView tvGstin = view.findViewById(R.id.shop_gstin);
        String billType = billCursor.getString(billCursor.getColumnIndexOrThrow("bill_type"));
        boolean isGstBill = "GST".equalsIgnoreCase(billType) || "GST Bill".equalsIgnoreCase(billType);

        if (isGstBill && !shopGstin.isEmpty()) {
            tvGstin.setText("GSTIN: " + shopGstin);
            tvGstin.setVisibility(View.VISIBLE);
        } else {
            tvGstin.setVisibility(View.GONE);
        }

        // Populate Bill Details
        String billDate = billCursor.getString(billCursor.getColumnIndexOrThrow("bill_date"));
        ((TextView) view.findViewById(R.id.bill_id)).setText("Bill ID: #" + billId);
        
        TextView tvBillTypeLabel = view.findViewById(R.id.bill_type_label);
        if (isGstBill) {
            tvBillTypeLabel.setText("TAX INVOICE");
            tvBillTypeLabel.setVisibility(View.VISIBLE);
        } else {
            tvBillTypeLabel.setVisibility(View.GONE);
        }
        ((TextView) view.findViewById(R.id.bill_date)).setText("Date: " + formatDate(billDate));
        ((TextView) view.findViewById(R.id.customer_name)).setText("Cust: " + billCursor.getString(billCursor.getColumnIndexOrThrow("name")));

        // Populate Items
        LinearLayout itemsContainer = view.findViewById(R.id.items_container);
        Cursor itemCursor = dbHelper.getItemsForBill(billId);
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
            itemCursor.close();
        }

        // Populate Total
        double totalAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("total_amount"));
        double billedAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("billed_amount"));
        double paidAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("paid_amount"));
        double debtAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("debt_amount"));

        ((TextView) view.findViewById(R.id.billed_amount)).setText("Rs. " + String.format(Locale.getDefault(), "%.2f", billedAmount));
        ((TextView) view.findViewById(R.id.total_amount)).setText("Rs. " + String.format(Locale.getDefault(), "%.2f", totalAmount));
        ((TextView) view.findViewById(R.id.paid_amount)).setText("Rs. " + String.format(Locale.getDefault(), "%.2f", paidAmount));
        ((TextView) view.findViewById(R.id.remaining_amount)).setText("Rs. " + String.format(Locale.getDefault(), "%.2f", debtAmount));

        // Payment Breakdown
        String paymentDetails = billCursor.getString(billCursor.getColumnIndexOrThrow("payment_details"));
        if (paymentDetails != null && (paymentDetails.contains("Cash:") || paymentDetails.contains("Online:"))) {
            TextView tvBreakdown = view.findViewById(R.id.payment_breakdown_text);
            tvBreakdown.setVisibility(View.VISIBLE);
            tvBreakdown.setText(paymentDetails);
        }

        // Populate Returns
        LinearLayout returnContainer = view.findViewById(R.id.return_items_container);
        double totalDeduction = 0;
        boolean hasReturns = false;

        // 1. Check for return data in the main bill row (Legacy/Single return support)
        String mainReturnType = billCursor.getString(billCursor.getColumnIndexOrThrow("return_item_type"));
        double mainReturnWeight = billCursor.getDouble(billCursor.getColumnIndexOrThrow("return_item_weight"));
        double mainReturnDeduct = billCursor.getDouble(billCursor.getColumnIndexOrThrow("return_item_deduct_amount"));

        if (mainReturnType != null && !mainReturnType.isEmpty() && mainReturnWeight > 0) {
            hasReturns = true;
            View row = inflater.inflate(R.layout.layout_print_item_row, returnContainer, false);
            ((TextView) row.findViewById(R.id.item_name)).setText(mainReturnType + " (Return)");
            ((TextView) row.findViewById(R.id.item_weight)).setText(String.format(Locale.getDefault(), "%.3f g", mainReturnWeight));
            returnContainer.addView(row);
            totalDeduction += mainReturnDeduct;
        }

        // 2. Check for return data in the separate return items table (Multi-return support)
        Cursor returnCursor = dbHelper.getReturnItemsForBill(billId);
        if (returnCursor != null && returnCursor.moveToFirst()) {
            hasReturns = true;
            do {
                String type = returnCursor.getString(returnCursor.getColumnIndexOrThrow("return_type"));
                double weight = returnCursor.getDouble(returnCursor.getColumnIndexOrThrow("return_weight"));
                double deduct = returnCursor.getDouble(returnCursor.getColumnIndexOrThrow("return_deduct_amount"));
                
                // Avoid duplicating if it was already added from the main bill row
                if (type.equals(mainReturnType) && Math.abs(weight - mainReturnWeight) < 0.001) continue;

                View row = inflater.inflate(R.layout.layout_print_item_row, returnContainer, false);
                ((TextView) row.findViewById(R.id.item_name)).setText(type + " (Return)");
                ((TextView) row.findViewById(R.id.item_weight)).setText(String.format(Locale.getDefault(), "%.3f g", weight));
                
                returnContainer.addView(row);
                totalDeduction += deduct;
            } while (returnCursor.moveToNext());
            returnCursor.close();
        }

        if (hasReturns) {
            view.findViewById(R.id.return_section).setVisibility(View.VISIBLE);
        }

        if (totalDeduction > 0) {
            view.findViewById(R.id.deduction_row).setVisibility(View.VISIBLE);
            ((TextView) view.findViewById(R.id.deduction_amount)).setText("- Rs. " + String.format(Locale.getDefault(), "%.2f", totalDeduction));
        }

        // Measure and Layout the view (Width is 384px for 58mm printer)
        view.measure(View.MeasureSpec.makeMeasureSpec(384, View.MeasureSpec.EXACTLY),
                     View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());

        // Draw to Bitmap
        Bitmap bitmap = Bitmap.createBitmap(view.getMeasuredWidth(), view.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        view.draw(canvas);
        
        billCursor.close();
        return bitmap;
    }

    private static byte[] decodeBitmapToEscPos(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int bwWidth = (width + 7) / 8;
        
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        
        // GS v 0 (Bit image command)
        bytes.write(0x1D);
        bytes.write(0x76);
        bytes.write(0x30);
        bytes.write(0x00);
        bytes.write(bwWidth % 256);
        bytes.write(bwWidth / 256);
        bytes.write(height % 256);
        bytes.write(height / 256);

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < bwWidth; x++) {
                byte b = 0;
                for (int bit = 0; bit < 8; bit++) {
                    int px = x * 8 + bit;
                    if (px < width) {
                        int pixel = bitmap.getPixel(px, y);
                        int red = (pixel >> 16) & 0xff;
                        int green = (pixel >> 8) & 0xff;
                        int blue = pixel & 0xff;
                        if ((red + green + blue) / 3 < 128) { // Black
                            b |= (1 << (7 - bit));
                        }
                    }
                }
                bytes.write(b);
            }
        }
        return bytes.toByteArray();
    }

    private static String formatDate(String dateStr) {
        try {
            SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
            SimpleDateFormat outputFormat = new SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault());
            Date date = inputFormat.parse(dateStr);
            return outputFormat.format(date);
        } catch (Exception e) { return dateStr; }
    }

    private static boolean checkPermissions(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        }
        return ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED;
    }
}
