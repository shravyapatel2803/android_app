package com.example.billgenerator.workers;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.billgenerator.database.databaseSystem;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class AutoBackupWorker extends Worker {

    private static final String TAG = "AutoBackupWorker";
    public static final String PERIODIC_WORK_NAME = "auto_db_backup_work";
    public static final String MANUAL_WORK_NAME = "auto_db_backup_now";

    public static final String PREFS_APP_SETTINGS = "app_settings_prefs";
    public static final String KEY_AUTO_BACKUP_FREQ = "auto_backup_frequency"; // Off | Daily | Weekly
    public static final String KEY_LAST_AUTO_BACKUP_AT = "last_auto_backup_at";
    public static final String KEY_LAST_AUTO_BACKUP_PATH = "last_auto_backup_path";

    public static final String FREQ_OFF = "Off";
    public static final String FREQ_DAILY = "Daily";
    public static final String FREQ_WEEKLY = "Weekly";

    private static final int MAX_LOCAL_BACKUPS = 7;

    public AutoBackupWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        boolean success = performBackupNow(getApplicationContext());
        return success ? Result.success() : Result.retry();
    }

    public static boolean performBackupNow(@NonNull Context context) {
        Context appContext = context.getApplicationContext();
        File sourceDb = appContext.getDatabasePath(databaseSystem.getDatabaseNamePublic());
        if (!sourceDb.exists()) {
            Log.w(TAG, "Source DB does not exist yet, skipping auto-backup.");
            return false;
        }

        try {
            databaseSystem dbHelper = databaseSystem.getInstance(appContext);
            dbHelper.checkpointWal();
        } catch (Exception e) {
            Log.w(TAG, "WAL checkpoint before auto-backup failed", e);
        }

        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = "BillGenerator_AutoBackup_" + timeStamp + ".db";

        File localDir = getAppBackupsDir(appContext);
        if (!localDir.exists() && !localDir.mkdirs()) {
            Log.e(TAG, "Failed to create local backup directory: " + localDir.getAbsolutePath());
            return false;
        }

        File localBackupFile = new File(localDir, fileName);
        try {
            copyFile(sourceDb, localBackupFile);
        } catch (IOException e) {
            Log.e(TAG, "Failed writing local auto-backup", e);
            return false;
        }

        pruneOldBackups(localDir, MAX_LOCAL_BACKUPS);

        String savedLocation = localBackupFile.getAbsolutePath();
        String downloadsCopy = saveCopyToDownloads(appContext, localBackupFile, fileName);
        if (downloadsCopy != null) {
            savedLocation = downloadsCopy;
        }

        String displayTimestamp = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(new Date());
        SharedPreferences sp = appContext.getSharedPreferences(PREFS_APP_SETTINGS, Context.MODE_PRIVATE);
        sp.edit()
                .putString(KEY_LAST_AUTO_BACKUP_AT, displayTimestamp)
                .putString(KEY_LAST_AUTO_BACKUP_PATH, savedLocation)
                .apply();

        Log.i(TAG, "Auto-backup completed: " + savedLocation);
        return true;
    }

    @NonNull
    public static File getAppBackupsDir(@NonNull Context context) {
        File base = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (base == null) {
            base = context.getFilesDir();
        }
        return new File(base, "Backups");
    }

    @NonNull
    public static java.util.List<File> listLocalBackups(@NonNull Context context) {
        File dir = getAppBackupsDir(context.getApplicationContext());
        File[] files = dir.listFiles((d, name) -> name.toLowerCase(Locale.US).endsWith(".db"));
        java.util.List<File> list = new java.util.ArrayList<>();
        if (files != null && files.length > 0) {
            Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
            list.addAll(Arrays.asList(files));
        }
        return list;
    }

    private static String saveCopyToDownloads(@NonNull Context context, @NonNull File sourceFile, @NonNull String fileName) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver resolver = context.getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/BillGenerator/Backups");

            Uri uri = null;
            try {
                uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) return null;
                try (InputStream in = new FileInputStream(sourceFile);
                     OutputStream out = resolver.openOutputStream(uri)) {
                    if (out == null) return null;
                    byte[] buffer = new byte[8192];
                    int len;
                    while ((len = in.read(buffer)) > 0) {
                        out.write(buffer, 0, len);
                    }
                    out.flush();
                }
                return "Downloads/BillGenerator/Backups/" + fileName;
            } catch (Exception e) {
                Log.w(TAG, "Failed saving auto-backup to MediaStore Downloads", e);
                if (uri != null) {
                    try { resolver.delete(uri, null, null); } catch (Exception ignored) {}
                }
            }
        }
        return null;
    }

    private static void copyFile(@NonNull File src, @NonNull File dst) throws IOException {
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst, false)) {
            byte[] buffer = new byte[8192];
            int len;
            while ((len = in.read(buffer)) > 0) {
                out.write(buffer, 0, len);
            }
            out.flush();
        }
    }

    private static void pruneOldBackups(@NonNull File dir, int keepCount) {
        File[] files = dir.listFiles((d, name) -> name.startsWith("BillGenerator_AutoBackup_") && name.endsWith(".db"));
        if (files == null || files.length <= keepCount) return;

        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        for (int i = keepCount; i < files.length; i++) {
            //noinspection ResultOfMethodCallIgnored
            files[i].delete();
        }
    }

    public static void scheduleAutoBackup(@NonNull Context context, String frequencyKey) {
        WorkManager workManager = WorkManager.getInstance(context.getApplicationContext());
        if (FREQ_DAILY.equalsIgnoreCase(frequencyKey)) {
            PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(AutoBackupWorker.class, 24, TimeUnit.HOURS)
                    .setInitialDelay(12, TimeUnit.HOURS)
                    .build();
            workManager.enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request);
        } else if (FREQ_WEEKLY.equalsIgnoreCase(frequencyKey)) {
            PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(AutoBackupWorker.class, 7, TimeUnit.DAYS)
                    .setInitialDelay(1, TimeUnit.DAYS)
                    .build();
            workManager.enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request);
        } else {
            workManager.cancelUniqueWork(PERIODIC_WORK_NAME);
        }
    }

    public static void triggerImmediateBackup(@NonNull Context context) {
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(AutoBackupWorker.class).build();
        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniqueWork(MANUAL_WORK_NAME, ExistingWorkPolicy.REPLACE, request);
    }
}
