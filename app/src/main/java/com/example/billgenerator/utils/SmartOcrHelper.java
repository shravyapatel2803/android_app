package com.example.billgenerator.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SmartOcrHelper {

    private static final String TAG = "SmartOcrHelper";
    private static final int MAX_OCR_DIMENSION_PX = 1280;
    private static final ExecutorService OCR_DECODE_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    public interface OcrCallback {
        void onResult(@Nullable String recognizedText, @Nullable String errorMessage);
    }

    public static final class TempCapture {
        public final File file;
        public final Uri uri;

        public TempCapture(File file, Uri uri) {
            this.file = file;
            this.uri = uri;
        }
    }

    private SmartOcrHelper() {
    }

    @Nullable
    public static TempCapture createTempOcrImage(@NonNull Context context) {
        try {
            File dir = new File(context.getCacheDir(), "images");
            if (!dir.exists() && !dir.mkdirs()) {
                return null;
            }
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            File file = new File(dir, "ocr_scan_" + stamp + ".jpg");
            Uri uri = FileProvider.getUriForFile(context, "com.example.billgenerator.provider", file);
            return new TempCapture(file, uri);
        } catch (Exception e) {
            Log.e(TAG, "Failed creating temp OCR capture file", e);
            return null;
        }
    }

    public static void deleteTempFile(@Nullable File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    public static void recognizeTextFromUri(@NonNull Context context,
                                            @NonNull Uri imageUri,
                                            @Nullable File tempFileToDelete,
                                            @NonNull OcrCallback callback) {
        Context appContext = context.getApplicationContext();
        OCR_DECODE_EXECUTOR.execute(() -> {
            Bitmap downsampled = decodeDownsampledRgb565Bitmap(appContext, imageUri, MAX_OCR_DIMENSION_PX);
            if (downsampled == null) {
                deleteTempFile(tempFileToDelete);
                MAIN_HANDLER.post(() -> callback.onResult(null, "Unable to decode image"));
                return;
            }

            InputImage inputImage = InputImage.fromBitmap(downsampled, 0);
            TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            recognizer.process(inputImage)
                    .addOnSuccessListener(text -> {
                        String result = text != null ? text.getText() : "";
                        callback.onResult(result, null);
                    })
                    .addOnFailureListener(e -> {
                        Log.w(TAG, "ML Kit OCR failed", e);
                        callback.onResult(null, e.getLocalizedMessage());
                    })
                    .addOnCompleteListener(task -> {
                        try {
                            recognizer.close();
                        } catch (Exception ignored) {}
                        if (!downsampled.isRecycled()) {
                            downsampled.recycle();
                        }
                        deleteTempFile(tempFileToDelete);
                    });
        });
    }

    @Nullable
    private static Bitmap decodeDownsampledRgb565Bitmap(@NonNull Context context,
                                                        @NonNull Uri uri,
                                                        int maxDimPx) {
        ContentResolver resolver = context.getContentResolver();
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream is = resolver.openInputStream(uri)) {
            if (is == null) return null;
            BitmapFactory.decodeStream(is, null, bounds);
        } catch (IOException e) {
            Log.w(TAG, "Failed reading image bounds", e);
            return null;
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }

        int inSampleSize = 1;
        while ((bounds.outWidth / inSampleSize) > maxDimPx || (bounds.outHeight / inSampleSize) > maxDimPx) {
            inSampleSize *= 2;
        }

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = inSampleSize;
        opts.inPreferredConfig = Bitmap.Config.RGB_565;

        Bitmap decoded;
        try (InputStream is = resolver.openInputStream(uri)) {
            if (is == null) return null;
            decoded = BitmapFactory.decodeStream(is, null, opts);
        } catch (IOException | OutOfMemoryError e) {
            Log.w(TAG, "Failed decoding downsampled OCR bitmap", e);
            return null;
        }
        if (decoded == null) return null;

        int rotationDegrees = readExifRotation(resolver, uri);
        if (rotationDegrees != 0) {
            Matrix matrix = new Matrix();
            matrix.postRotate(rotationDegrees);
            try {
                Bitmap rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), matrix, true);
                if (rotated != decoded) {
                    decoded.recycle();
                }
                return rotated;
            } catch (OutOfMemoryError oom) {
                return decoded;
            }
        }
        return decoded;
    }

    private static int readExifRotation(@NonNull ContentResolver resolver, @NonNull Uri uri) {
        try (InputStream is = resolver.openInputStream(uri)) {
            if (is == null) return 0;
            ExifInterface exif = new ExifInterface(is);
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) return 90;
            if (orientation == ExifInterface.ORIENTATION_ROTATE_180) return 180;
            if (orientation == ExifInterface.ORIENTATION_ROTATE_270) return 270;
        } catch (Exception ignored) {}
        return 0;
    }
}
