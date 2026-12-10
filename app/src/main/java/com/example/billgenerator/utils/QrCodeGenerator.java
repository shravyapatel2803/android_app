package com.example.billgenerator.utils;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.EnumMap;
import java.util.Map;

public class QrCodeGenerator {

    public static Bitmap generateUpiQrCode(String upiId, String name, String amount, String note) {
        // UPI URL format: upi://pay?pa=upiId&pn=name&am=amount&tn=note&cu=INR
        StringBuilder uri = new StringBuilder("upi://pay?pa=").append(Uri.encode(upiId == null ? "" : upiId.trim()));
        if (name != null && !name.isEmpty()) {
            uri.append("&pn=").append(Uri.encode(name));
        }
        if (amount != null && !amount.isEmpty()) {
            uri.append("&am=").append(Uri.encode(amount));
        }
        if (note != null && !note.isEmpty()) {
            uri.append("&tn=").append(Uri.encode(note));
        }
        uri.append("&cu=INR");

        return generateQrCode(uri.toString(), 500);
    }

    public static Bitmap generateQrCode(String data) {
        return generateQrCode(data, 500);
    }

    public static Bitmap generateQrCode(String data, int sizePx) {
        if (data == null || data.trim().isEmpty() || sizePx <= 0) return null;
        MultiFormatWriter writer = new MultiFormatWriter();
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.MARGIN, 1);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        try {
            BitMatrix matrix = writer.encode(data, BarcodeFormat.QR_CODE, sizePx, sizePx, hints);
            int width = matrix.getWidth();
            int height = matrix.getHeight();
            int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                int offset = y * width;
                for (int x = 0; x < width; x++) {
                    pixels[offset + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
                }
            }
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565);
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
            return bitmap;
        } catch (WriterException e) {
            return null;
        }
    }
}
