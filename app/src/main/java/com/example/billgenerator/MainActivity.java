package com.example.billgenerator;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.concurrent.TimeUnit;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.biometric.BiometricPrompt;
import androidx.viewpager2.widget.ViewPager2;

import com.example.billgenerator.adapters.ViewPagerAdapter;
import com.example.billgenerator.databinding.ActivityMainBinding;
import com.example.billgenerator.workers.DebtReminderWorker;
import com.google.android.material.navigation.NavigationView;
import com.google.android.material.snackbar.Snackbar;
import com.example.billgenerator.security.BiometricAuthHelper;
import com.example.billgenerator.security.SubscriptionDialogHelper;
import com.example.billgenerator.security.SubscriptionManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.time.LocalDateTime;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class MainActivity extends BaseActivity implements NavigationView.OnNavigationItemSelectedListener {

    public static final String EXTRA_OPEN_DESTINATION = "extra_open_destination";
    public static final String EXTRA_OPEN_CUSTOMER_ID = "extra_open_customer_id";
    public static final String EXTRA_OPEN_BILL_ID = "extra_open_bill_id";

    private ActivityMainBinding binding;
    private ViewPagerAdapter viewPagerAdapter;
    private ActionBarDrawerToggle drawerToggle;

    private boolean isAuthenticated = false;
    private static boolean isAuthenticatedForSession = false;
    private static final String TAG = "MainActivity";
    private static final int REQUEST_ALL_PERMISSIONS = 2202;
    private int pendingDestinationIndex = -1;
    private int pendingEditBillId = -1;
    private boolean pendingReturnOnlyMode = false;
    private com.example.billgenerator.models.PendingBillPrefill pendingBillPrefill = null;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean splashDismissed = false;
    private android.app.Dialog subscriptionGateDialog = null;
    private boolean expiryWarningShownThisSession = false;

    private final ActivityResultLauncher<Intent> backupLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri uri = result.getData().getData();
                    if (uri != null) {
                        exportDatabase(uri);
                    }
                }
            }
    );

    private final ActivityResultLauncher<Intent> restoreLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri uri = result.getData().getData();
                    if (uri != null) {
                        String displayName = resolveUriDisplayName(uri);
                        confirmAndRestoreFromUri(uri, displayName);
                    }
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.d(TAG, "onCreate called");
        applyPendingRestoreIfPresent();
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayShowTitleEnabled(true);
        }
        updateToolbarTitle(0);
        setupEdgeToEdgeInsets();

        if (binding.drawerLayout != null && binding.toolbar != null && binding.navigationView.getParent() == binding.drawerLayout) {
            drawerToggle = new ActionBarDrawerToggle(this, binding.drawerLayout, binding.toolbar, R.string.drawer_open, R.string.drawer_close);
            binding.drawerLayout.addDrawerListener(drawerToggle);
            binding.drawerLayout.addDrawerListener(new androidx.drawerlayout.widget.DrawerLayout.SimpleDrawerListener() {
                @Override
                public void onDrawerOpened(View drawerView) {
                    updateNavHeaderShopInfo();
                }
            });
            drawerToggle.syncState();
            drawerToggle.getDrawerArrowDrawable().setColor(ContextCompat.getColor(this, R.color.jewells_on_surface));
        }
        binding.navigationView.setNavigationItemSelectedListener(this);
        selectDrawerItem(R.id.nav_dashboard);
        updateNavHeaderShopInfo();

        handleLaunchIntent(getIntent());

        isAuthenticated = isAuthenticatedForSession;

        Log.d(TAG, "onCreate finished, basic views found, authentication pending.");

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (binding.drawerLayout != null && binding.navigationView != null && binding.navigationView.getParent() == binding.drawerLayout) {
                    if (binding.drawerLayout.isDrawerOpen(binding.navigationView)) {
                        binding.drawerLayout.closeDrawer(binding.navigationView);
                        return;
                    }
                }
                if (binding.viewPager != null && binding.viewPager.getCurrentItem() != 0) {
                    binding.viewPager.setCurrentItem(0, false);
                    selectDrawerItem(R.id.nav_dashboard);
                    updateToolbarTitle(0);
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        isAuthenticated = isAuthenticatedForSession;
        Log.d(TAG, "onResume called. isAuthenticated: " + isAuthenticated);

        SubscriptionManager.SubscriptionStatus subStatus = SubscriptionManager.getStatus(this);
        if (!subStatus.isAccessAllowed()) {
            Log.i(TAG, "Subscription not active (" + subStatus.state + "), showing activation gate.");
            isAuthenticated = false;
            isAuthenticatedForSession = false;
            binding.viewPager.setVisibility(View.GONE);
            View splashView = findViewById(R.id.splash_screen);
            if (splashView != null) {
                splashView.setVisibility(View.GONE);
            }
            if (subscriptionGateDialog == null || !subscriptionGateDialog.isShowing()) {
                subscriptionGateDialog = SubscriptionDialogHelper.showActivationDialog(
                        this,
                        true,
                        () -> {
                            subscriptionGateDialog = null;
                            proceedAfterSubscriptionVerified();
                        },
                        this::backupDatabase
                );
            }
            return;
        }

        if (subscriptionGateDialog != null && subscriptionGateDialog.isShowing()) {
            subscriptionGateDialog.dismiss();
            subscriptionGateDialog = null;
        }
        proceedAfterSubscriptionVerified();
    }

    private void proceedAfterSubscriptionVerified() {
        isAuthenticated = isAuthenticatedForSession;
        if (!isAuthenticated) {
            Log.i(TAG, "User not authenticated, showing biometric prompt.");
            binding.viewPager.setVisibility(View.GONE);

            showAuthenticationPrompt();
        } else {
            Log.d(TAG, "User already authenticated, ensuring UI is visible.");
            if (binding.viewPager.getVisibility() == View.GONE) {
                Log.d(TAG, "UI was hidden, setting up and showing.");
                setupMainNavigation();
            } else {
                Log.d(TAG, "UI seems already visible.");
            }
            updateNavHeaderShopInfo();
        }
    }

    public void reopenActivationGateForDebug() {
        if (!SubscriptionManager.isDebuggable(this)) return;
        isAuthenticated = false;
        isAuthenticatedForSession = false;
        expiryWarningShownThisSession = false;
        recreate();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchIntent(intent);
        if (isAuthenticated && binding.viewPager.getAdapter() != null) {
            applyPendingNavigationRequest();
        }
    }

    private void setupMainNavigation() {
        Log.d(TAG, "Setting up main navigation...");

        if (binding.viewPager.getAdapter() == null) {
            viewPagerAdapter = new ViewPagerAdapter(this);
            binding.viewPager.setAdapter(viewPagerAdapter);
        }
        binding.viewPager.setUserInputEnabled(false);
        
        // Show a brief loading screen to pre-load critical data
        View splashView = findViewById(R.id.splash_screen);
        if (splashView != null && !splashDismissed && splashView.getVisibility() == View.VISIBLE) {
            mainHandler.removeCallbacksAndMessages(null);
            mainHandler.postDelayed(() -> {
                if (isFinishing() || isDestroyed() || binding == null) return;
                splashDismissed = true;
                splashView.animate()
                        .alpha(0f)
                        .setDuration(400)
                        .withEndAction(() -> {
                            if (isFinishing() || isDestroyed() || binding == null) return;
                            splashView.setVisibility(View.GONE);
                            binding.viewPager.setVisibility(View.VISIBLE);
                            showExpiringSoonReminderIfNeeded();
                        });
            }, 150); // Brief handoff after auth so low-end devices open fast
        } else {
            splashDismissed = true;
            if (splashView != null) splashView.setVisibility(View.GONE);
            binding.viewPager.setVisibility(View.VISIBLE);
            showExpiringSoonReminderIfNeeded();
        }

        applyPendingNavigationRequest();
        selectDrawerItem(getDrawerItemForDestination(binding.viewPager.getCurrentItem()));

        scheduleDebtReminderWorker();
        String autoBackupFreq = getSharedPreferences("app_settings_prefs", MODE_PRIVATE)
                .getString(com.example.billgenerator.workers.AutoBackupWorker.KEY_AUTO_BACKUP_FREQ,
                        com.example.billgenerator.workers.AutoBackupWorker.FREQ_OFF);
        com.example.billgenerator.workers.AutoBackupWorker.scheduleAutoBackup(this, autoBackupFreq);
        requestPermissionsIfNeeded();
    }

    private void showExpiringSoonReminderIfNeeded() {
        if (expiryWarningShownThisSession || binding == null) return;
        SubscriptionManager.SubscriptionStatus subStatus = SubscriptionManager.getStatus(this);
        if (subStatus.state == SubscriptionManager.AccessState.ACTIVE_EXPIRING_SOON) {
            expiryWarningShownThisSession = true;
            String msg = getString(
                    R.string.sub_banner_expiring_fmt,
                    Math.max(1, subStatus.daysRemaining),
                    SubscriptionManager.formatExpiryDate(subStatus.expiryEpochMs)
            );
            Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_LONG)
                    .setAction(R.string.sub_action_renew, v -> navigateToDestination(13))
                    .show();
        }
    }

    private void handleLaunchIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        int destination = intent.getIntExtra(EXTRA_OPEN_DESTINATION, -1);
        if (destination < 0 && intent.hasExtra(EXTRA_OPEN_DESTINATION)) {
            String rawDest = intent.getStringExtra(EXTRA_OPEN_DESTINATION);
            if (rawDest != null) {
                try {
                    destination = Integer.parseInt(rawDest.trim());
                } catch (NumberFormatException ignored) {}
            }
        }
        if (destination >= 0) {
            pendingDestinationIndex = destination;
        }
    }

    private void applyPendingNavigationRequest() {
        if (pendingDestinationIndex < 0) {
            return;
        }

        int destination = pendingDestinationIndex;
        pendingDestinationIndex = -1;
        binding.viewPager.setCurrentItem(destination, false);

        if (destination == 1) { // Generate Bill
            int editBillId = getIntent() != null ? getIntent().getIntExtra(EXTRA_OPEN_BILL_ID, -1) : -1;
            if (editBillId != -1) {
                pendingEditBillId = editBillId;
                getIntent().removeExtra(EXTRA_OPEN_BILL_ID);
            }
            if (pendingEditBillId != -1) {
                dispatchGenerateBillAction();
            } else if (pendingBillPrefill != null || pendingReturnOnlyMode) {
                dispatchGenerateBillAction();
            }
        }

        selectDrawerItem(getDrawerItemForDestination(destination));
        updateToolbarTitle(destination);
    }

    private void dispatchGenerateBillAction() {
        Fragment fragment = getSupportFragmentManager().findFragmentByTag("f" + 1);
        if (fragment instanceof com.example.billgenerator.fragments.GenerateBillFragment) {
            applyActionToGenerateBill((com.example.billgenerator.fragments.GenerateBillFragment) fragment);
        } else {
            binding.viewPager.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                Fragment postedFragment = getSupportFragmentManager().findFragmentByTag("f" + 1);
                if (postedFragment instanceof com.example.billgenerator.fragments.GenerateBillFragment) {
                    applyActionToGenerateBill((com.example.billgenerator.fragments.GenerateBillFragment) postedFragment);
                }
            });
        }
    }

    private void applyActionToGenerateBill(com.example.billgenerator.fragments.GenerateBillFragment fragment) {
        if (pendingEditBillId != -1) {
            int idToLoad = consumePendingEditBillId();
            if (idToLoad != -1) {
                fragment.loadBillForEditing(idToLoad);
            }
        } else if (pendingBillPrefill != null) {
            com.example.billgenerator.models.PendingBillPrefill prefill = consumePendingBillPrefill();
            if (prefill != null) {
                fragment.applyPendingPrefill(prefill);
            }
        } else if (pendingReturnOnlyMode) {
            pendingReturnOnlyMode = false;
            fragment.openReturnOnlyMode();
        }
    }

    private int getDrawerItemForDestination(int destination) {
        if (destination == 1) return R.id.nav_generate_bill;
        if (destination == 2) return R.id.nav_bill_history;
        if (destination == 3) return R.id.nav_customers;
        if (destination == 4) return R.id.nav_stock;
        if (destination == 5) return R.id.nav_notifications;
        if (destination == 6) return R.id.nav_stats;
        if (destination == 7) return R.id.nav_debt_customers;
        if (destination == 8) return R.id.nav_orders;
        if (destination == 9) return R.id.nav_shop_profile;
        if (destination == 10) return R.id.nav_suppliers;
        if (destination == 11) return R.id.nav_worker_ledger;
        if (destination == 12) return R.id.nav_price_calculator;
        if (destination == 13) return R.id.nav_settings;
        if (destination == 14) return R.id.nav_kyc_gallery;
        if (destination == 15) return R.id.nav_schemes;
        return R.id.nav_dashboard;
    }

    public void navigateToDestination(int destination) {
        pendingDestinationIndex = destination;
        applyPendingNavigationRequest();
    }

    public void navigateToReturnBill() {
        pendingReturnOnlyMode = true;
        pendingBillPrefill = null;
        pendingEditBillId = -1;
        pendingDestinationIndex = 1;
        applyPendingNavigationRequest();
    }

    public void navigateToBillWithPrefill(com.example.billgenerator.models.PendingBillPrefill prefill) {
        pendingBillPrefill = prefill;
        pendingReturnOnlyMode = false;
        pendingEditBillId = -1;
        pendingDestinationIndex = 1;
        applyPendingNavigationRequest();
    }

    public com.example.billgenerator.models.PendingBillPrefill consumePendingBillPrefill() {
        com.example.billgenerator.models.PendingBillPrefill prefill = pendingBillPrefill;
        pendingBillPrefill = null;
        return prefill;
    }

    public void navigateToEditBill(int billId) {
        pendingDestinationIndex = 1; // R.id.nav_generate_bill
        pendingEditBillId = billId;
        if (getIntent() != null) {
            getIntent().putExtra(EXTRA_OPEN_BILL_ID, billId);
        }
        applyPendingNavigationRequest();
    }

    public int consumePendingEditBillId() {
        int id = pendingEditBillId;
        pendingEditBillId = -1;
        return id;
    }

    private void showAuthenticationPrompt() {
        Log.d(TAG, "Calling BiometricAuthHelper.showBiometricPrompt");
        BiometricAuthHelper.showBiometricPrompt(this, new BiometricAuthHelper.AuthCallback() {
            @Override
            public void onAuthenticationSuccess() {
                Log.i(TAG, "BiometricAuthHelper reported SUCCESS.");
                isAuthenticated = true;
                isAuthenticatedForSession = true;
                runOnUiThread(() -> {
                    Log.d(TAG, "Auth Success: Setting up UI.");
                    if (binding.viewPager != null) {
                        setupMainNavigation();
                    } else {
                        Log.e(TAG, "Auth Success but views became null! Cannot setup UI.");
                        Toast.makeText(MainActivity.this, R.string.toast_ui_error_after_auth, Toast.LENGTH_SHORT).show();
                        finish();
                    }
                });
            }

            @Override
            public void onAuthenticationError(int errorCode, CharSequence errString) {
                Log.e(TAG, "BiometricAuthHelper reported ERROR: Code " + errorCode + " - " + errString);
                isAuthenticated = false;

                if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_CANCELED ) {
                    Log.w(TAG, "Authentication explicitly cancelled by user. Finishing activity.");
                    Toast.makeText(MainActivity.this, R.string.toast_auth_required, Toast.LENGTH_SHORT).show();
                    finishAffinity();
                } else if (errorCode == BiometricPrompt.ERROR_LOCKOUT || errorCode == BiometricPrompt.ERROR_LOCKOUT_PERMANENT) {
                    Log.w(TAG, "Authentication locked out. System message shown.");
                    finishAffinity();
                }
                else {
                    Log.e(TAG, "Unrecoverable authentication error or unsupported setup. Finishing activity.");
                    finishAffinity();
                }
            }

            @Override
            public void onAuthenticationFailed() {
                Log.w(TAG, "BiometricAuthHelper reported FAILURE (e.g., wrong pin/fingerprint). Prompt should handle retries.");
                isAuthenticated = false;
            }

            @Override
            public void onDeviceNotSecured() {
                Log.e(TAG, "Device not secured. Cannot authenticate.");
                isAuthenticated = false;
                Toast.makeText(MainActivity.this, R.string.toast_device_not_secured, Toast.LENGTH_LONG).show();
                finishAffinity();
            }

            @Override
            public void onBiometricsUnavailable() {
                Log.e(TAG, "Biometrics unavailable (hardware error, security update needed, etc.).");
                isAuthenticated = false;
                finishAffinity();
            }
        });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_activity_menu, menu);
        int iconTint = ContextCompat.getColor(this, R.color.jewells_on_surface_variant);
        for (int i = 0; i < menu.size(); i++) {
            MenuItem mi = menu.getItem(i);
            if (mi.getIcon() != null) {
                android.graphics.drawable.Drawable wrapped = androidx.core.graphics.drawable.DrawableCompat.wrap(mi.getIcon().mutate());
                androidx.core.graphics.drawable.DrawableCompat.setTint(wrapped, iconTint);
                mi.setIcon(wrapped);
            }
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_quick_history) {
            navigateToDestination(2);
            return true;
        } else if (id == R.id.action_quick_stock) {
            navigateToDestination(4);
            return true;
        } else if (id == R.id.action_backup) {
            backupDatabase();
            return true;
        } else if (id == R.id.action_restore_backup) {
            restoreDatabaseFromBackup();
            return true;
        } else if (id == R.id.action_run_debt_reminder_now) {
            triggerDebtReminderNow();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void triggerDebtReminderNow() {
        OneTimeWorkRequest runNowRequest = new OneTimeWorkRequest.Builder(DebtReminderWorker.class).build();
        WorkManager.getInstance(getApplicationContext())
                .enqueueUniqueWork("debt_due_reminder_manual", ExistingWorkPolicy.REPLACE, runNowRequest);
        Toast.makeText(this, R.string.debt_reminder_triggered, Toast.LENGTH_SHORT).show();
    }

    private void backupDatabase() {
        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = "BillGenerator_Backup_" + timeStamp + ".db";

        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        intent.putExtra(Intent.EXTRA_TITLE, fileName);

        backupLauncher.launch(intent);
    }

    private void restoreDatabaseFromBackup() {
        openRestoreBackupPicker();
    }

    public void openRestoreBackupPicker() {
        java.util.List<File> localBackups = com.example.billgenerator.workers.AutoBackupWorker.listLocalBackups(this);
        String[] options = new String[]{
                getString(R.string.restore_from_auto_backups, localBackups.size()),
                getString(R.string.restore_from_file_picker)
        };

        showSecureAlertDialog(new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.restore_choose_source_title)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        if (localBackups.isEmpty()) {
                            Toast.makeText(this, R.string.restore_no_auto_backups, Toast.LENGTH_SHORT).show();
                            launchStorageBackupPicker();
                        } else {
                            showLocalAutoBackupsDialog(localBackups);
                        }
                    } else {
                        launchStorageBackupPicker();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void showLocalAutoBackupsDialog(java.util.List<File> localBackups) {
        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        String[] labels = new String[localBackups.size()];
        for (int i = 0; i < localBackups.size(); i++) {
            File f = localBackups.get(i);
            long kb = Math.max(1L, f.length() / 1024L);
            labels[i] = f.getName() + "\n" + fmt.format(new Date(f.lastModified())) + " • " + kb + " KB";
        }
        showSecureAlertDialog(new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.restore_pick_auto_backup_title)
                .setItems(labels, (d, idx) -> {
                    File chosen = localBackups.get(idx);
                    confirmAndRestoreFromFile(chosen);
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void launchStorageBackupPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        restoreLauncher.launch(intent);
    }

    private String resolveUriDisplayName(Uri uri) {
        try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx != -1) {
                    String name = c.getString(idx);
                    if (name != null && !name.trim().isEmpty()) return name.trim();
                }
            }
        } catch (Exception ignored) {}
        String last = uri.getLastPathSegment();
        return last != null ? last : "backup.db";
    }

    private void confirmAndRestoreFromUri(Uri uri, String displayName) {
        showSecureAlertDialog(new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.restore_confirm_title)
                .setMessage(getString(R.string.restore_confirm_msg_fmt, displayName))
                .setPositiveButton(R.string.restore_confirm_positive, (d, w) -> importDatabase(uri))
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void confirmAndRestoreFromFile(File file) {
        showSecureAlertDialog(new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.restore_confirm_title)
                .setMessage(getString(R.string.restore_confirm_msg_fmt, file.getName()))
                .setPositiveButton(R.string.restore_confirm_positive, (d, w) -> importDatabaseFromFile(file))
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void importDatabaseFromFile(File backupFile) {
        com.example.billgenerator.database.databaseSystem.databaseExecutor.execute(() -> {
            File tempDb = new File(getCacheDir(), "restore_verify.db");
            try (InputStream in = new FileInputStream(backupFile);
                 OutputStream out = new FileOutputStream(tempDb, false)) {
                byte[] buffer = new byte[8192];
                int length;
                while ((length = in.read(buffer)) > 0) {
                    out.write(buffer, 0, length);
                }
                out.flush();
            } catch (IOException e) {
                Log.e(TAG, "Error staging local backup file", e);
                //noinspection ResultOfMethodCallIgnored
                tempDb.delete();
                mainHandler.post(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, R.string.toast_restore_failed, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }
            performVerifiedRestoreFromTempFile(tempDb);
        });
    }

    private void importDatabase(Uri uri) {
        com.example.billgenerator.database.databaseSystem.databaseExecutor.execute(() -> {
            File tempDb = new File(getCacheDir(), "restore_verify.db");
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(tempDb, false)) {
                if (in == null) {
                    mainHandler.post(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, R.string.toast_restore_read_failed, Toast.LENGTH_LONG).show();
                        }
                    });
                    return;
                }

                byte[] buffer = new byte[8192];
                int length;
                while ((length = in.read(buffer)) > 0) {
                    out.write(buffer, 0, length);
                }
                out.flush();
            } catch (IOException e) {
                Log.e(TAG, "Error copying backup to temp file", e);
                //noinspection ResultOfMethodCallIgnored
                tempDb.delete();
                mainHandler.post(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, R.string.toast_restore_failed, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }
            performVerifiedRestoreFromTempFile(tempDb);
        });
    }

    private void performVerifiedRestoreFromTempFile(File tempDb) {
        try {
            File targetDb = getDatabasePath(com.example.billgenerator.database.databaseSystem.getDatabaseNamePublic());
            File parent = targetDb.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                mainHandler.post(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, R.string.toast_restore_dir_failed, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }

            if (!com.example.billgenerator.database.databaseSystem.prepareStandaloneBackupForRestore(getApplicationContext(), tempDb)) {
                mainHandler.post(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, R.string.toast_restore_invalid, Toast.LENGTH_LONG).show();
                    }
                });
                return;
            }

            // Create a pre-restore safety backup before replacing current data
            createPreRestoreSafetyBackup(targetDb);

            File pendingRestoreTmp = new File(getFilesDir(), "pending_restore.db.tmp");
            File pendingRestore = new File(getFilesDir(), "pending_restore.db");
            try (InputStream in = new FileInputStream(tempDb);
                 OutputStream out = new FileOutputStream(pendingRestoreTmp, false)) {
                byte[] buffer = new byte[8192];
                int length;
                while ((length = in.read(buffer)) > 0) {
                    out.write(buffer, 0, length);
                }
                out.flush();
            }
            if (pendingRestore.exists()) {
                //noinspection ResultOfMethodCallIgnored
                pendingRestore.delete();
            }
            if (!pendingRestoreTmp.renameTo(pendingRestore)) {
                try (InputStream in = new FileInputStream(pendingRestoreTmp);
                     OutputStream out = new FileOutputStream(pendingRestore, false)) {
                    byte[] buffer = new byte[8192];
                    int length;
                    while ((length = in.read(buffer)) > 0) {
                        out.write(buffer, 0, length);
                    }
                    out.flush();
                }
                //noinspection ResultOfMethodCallIgnored
                pendingRestoreTmp.delete();
            }

            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (binding != null) {
                    binding.viewPager.setAdapter(null);
                }
                if (applyPendingRestoreIfPresent()) {
                    Toast.makeText(this, R.string.toast_restore_success_reloading, Toast.LENGTH_LONG).show();
                    recreate();
                } else {
                    Toast.makeText(this, R.string.toast_restore_failed, Toast.LENGTH_SHORT).show();
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error preparing database restore", e);
            mainHandler.post(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(this, R.string.toast_restore_failed, Toast.LENGTH_SHORT).show();
                }
            });
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tempDb.delete();
        }
    }

    private boolean applyPendingRestoreIfPresent() {
        File pendingRestore = new File(getFilesDir(), "pending_restore.db");
        if (!pendingRestore.exists() || pendingRestore.length() < 100) {
            return false;
        }
        try {
            File targetDb = getDatabasePath(com.example.billgenerator.database.databaseSystem.getDatabaseNamePublic());
            File parent = targetDb.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                return false;
            }

            com.example.billgenerator.database.databaseSystem.closeAllTrackedInstances();
            deleteDbSidecar(targetDb, "-wal");
            deleteDbSidecar(targetDb, "-shm");
            deleteDbSidecar(targetDb, "-journal");

            File stagedTarget = new File(parent, targetDb.getName() + ".restore_staging");
            try (InputStream in = new FileInputStream(pendingRestore);
                 OutputStream out = new FileOutputStream(stagedTarget, false)) {
                byte[] buffer = new byte[8192];
                int length;
                while ((length = in.read(buffer)) > 0) {
                    out.write(buffer, 0, length);
                }
                out.flush();
            }

            if (targetDb.exists()) {
                //noinspection ResultOfMethodCallIgnored
                targetDb.delete();
            }
            if (!stagedTarget.renameTo(targetDb)) {
                try (InputStream in = new FileInputStream(stagedTarget);
                     OutputStream out = new FileOutputStream(targetDb, false)) {
                    byte[] buffer = new byte[8192];
                    int length;
                    while ((length = in.read(buffer)) > 0) {
                        out.write(buffer, 0, length);
                    }
                    out.flush();
                }
                //noinspection ResultOfMethodCallIgnored
                stagedTarget.delete();
            }

            deleteDbSidecar(targetDb, "-wal");
            deleteDbSidecar(targetDb, "-shm");
            deleteDbSidecar(targetDb, "-journal");
            //noinspection ResultOfMethodCallIgnored
            pendingRestore.delete();
            com.example.billgenerator.fragments.GenerateBillFragment.invalidateStockCache();
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error applying pending database restore", e);
            return false;
        }
    }

    private void createPreRestoreSafetyBackup(File currentDb) {
        if (currentDb == null || !currentDb.exists()) return;
        try {
            try (com.example.billgenerator.database.databaseSystem dbHelper = new com.example.billgenerator.database.databaseSystem(getApplicationContext())) {
                dbHelper.checkpointWal();
            } catch (Exception ignored) {}
            File backupDir = com.example.billgenerator.workers.AutoBackupWorker.getAppBackupsDir(getApplicationContext());
            if (!backupDir.exists() && !backupDir.mkdirs()) return;
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            File safetyFile = new File(backupDir, "PreRestore_SafetyBackup_" + stamp + ".db");
            try (InputStream in = new FileInputStream(currentDb);
                 OutputStream out = new FileOutputStream(safetyFile, false)) {
                byte[] buffer = new byte[8192];
                int len;
                while ((len = in.read(buffer)) > 0) {
                    out.write(buffer, 0, len);
                }
                out.flush();
            }
        } catch (Exception e) {
            Log.w(TAG, "Pre-restore safety backup failed (non-fatal)", e);
        }
    }

    private void deleteDbSidecar(File dbFile, String suffix) {
        File sidecar = new File(dbFile.getAbsolutePath() + suffix);
        if (sidecar.exists()) {
            //noinspection ResultOfMethodCallIgnored
            sidecar.delete();
        }
    }

    private void exportDatabase(Uri uri) {
        File sourceDb = getDatabasePath("my_database.db");
        if (!sourceDb.exists()) {
            Toast.makeText(this, R.string.toast_no_db_export, Toast.LENGTH_SHORT).show();
            return;
        }

        com.example.billgenerator.database.databaseSystem.databaseExecutor.execute(() -> {
            try (com.example.billgenerator.database.databaseSystem dbHelper = new com.example.billgenerator.database.databaseSystem(getApplicationContext())) {
                dbHelper.checkpointWal();
            } catch (Exception e) {
                Log.w(TAG, "Failed WAL checkpoint before export", e);
            }

            try (InputStream in = new FileInputStream(sourceDb);
                 OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) {
                    mainHandler.post(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, R.string.toast_export_write_failed, Toast.LENGTH_SHORT).show();
                        }
                    });
                    return;
                }
                byte[] buffer = new byte[8192];
                int length;
                while ((length = in.read(buffer)) > 0) {
                    out.write(buffer, 0, length);
                }
                out.flush();
                mainHandler.post(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, R.string.toast_backup_success, Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (IOException e) {
                Log.e(TAG, "Error exporting database", e);
                mainHandler.post(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, R.string.toast_backup_failed, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        Log.d(TAG, "onPause called.");
    }

    private void scheduleDebtReminderWorker() {
        Calendar now = Calendar.getInstance();
        Calendar nextRun = (Calendar) now.clone();
        nextRun.set(Calendar.HOUR_OF_DAY, 9);
        nextRun.set(Calendar.MINUTE, 0);
        nextRun.set(Calendar.SECOND, 0);
        nextRun.set(Calendar.MILLISECOND, 0);

        if (!nextRun.after(now)) {
            nextRun.add(Calendar.DAY_OF_YEAR, 1);
        }

        long diffMillis = nextRun.getTimeInMillis() - now.getTimeInMillis();
        long initialDelayMinutes = diffMillis / (1000 * 60);

        if (initialDelayMinutes < 1) {
            initialDelayMinutes = 1;
        }

        PeriodicWorkRequest reminderRequest = new PeriodicWorkRequest.Builder(DebtReminderWorker.class, 24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
                .build();

        WorkManager.getInstance(getApplicationContext())
                .enqueueUniquePeriodicWork("debt_due_reminder_work", ExistingPeriodicWorkPolicy.UPDATE, reminderRequest);
    }

    private void requestPermissionsIfNeeded() {
        ArrayList<String> permissionsToRequest = new ArrayList<>();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(android.Manifest.permission.POST_NOTIFICATIONS);
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(android.Manifest.permission.BLUETOOTH_SCAN);
            }
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(android.Manifest.permission.BLUETOOTH_CONNECT);
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(android.Manifest.permission.BLUETOOTH);
            }
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_ADMIN) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(android.Manifest.permission.BLUETOOTH_ADMIN);
            }
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(android.Manifest.permission.ACCESS_FINE_LOCATION);
            }
        }

        if (!permissionsToRequest.isEmpty()) {
            ActivityCompat.requestPermissions(this, permissionsToRequest.toArray(new String[0]), REQUEST_ALL_PERMISSIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_ALL_PERMISSIONS) {
            boolean bluetoothDenied = false;
            boolean notificationsDenied = false;

            for (int i = 0; i < permissions.length; i++) {
                if (permissions[i].equals(android.Manifest.permission.POST_NOTIFICATIONS) && grantResults[i] != PackageManager.PERMISSION_GRANTED) {
                    notificationsDenied = true;
                }
                if ((permissions[i].equals(android.Manifest.permission.BLUETOOTH_CONNECT) || 
                     permissions[i].equals(android.Manifest.permission.BLUETOOTH_SCAN) ||
                     permissions[i].equals(android.Manifest.permission.BLUETOOTH)) && 
                    grantResults[i] != PackageManager.PERMISSION_GRANTED) {
                    bluetoothDenied = true;
                }
            }

            if (notificationsDenied) {
                Toast.makeText(this, R.string.toast_perm_notifications_denied, Toast.LENGTH_LONG).show();
            }
            if (bluetoothDenied) {
                Toast.makeText(this, R.string.toast_perm_bluetooth_denied, Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        if (binding.viewPager == null) {
            return false;
        }
        int destination = 0;
        int itemId = item.getItemId();
        if (itemId == R.id.nav_dashboard) {
            destination = 0;
        } else if (itemId == R.id.nav_generate_bill) {
            destination = 1;
        } else if (itemId == R.id.nav_bill_history) {
            destination = 2;
        } else if (itemId == R.id.nav_customers) {
            destination = 3;
        } else if (itemId == R.id.nav_stock) {
            destination = 4;
        } else if (itemId == R.id.nav_notifications) {
            destination = 5;
        } else if (itemId == R.id.nav_stats) {
            destination = 6;
        } else if (itemId == R.id.nav_debt_customers) {
            destination = 7;
        } else if (itemId == R.id.nav_orders) {
            destination = 8;
        } else if (itemId == R.id.nav_shop_profile) {
            destination = 9;
        } else if (itemId == R.id.nav_suppliers) {
            destination = 10;
        } else if (itemId == R.id.nav_worker_ledger) {
            destination = 11;
        } else if (itemId == R.id.nav_price_calculator) {
            destination = 12;
        } else if (itemId == R.id.nav_settings) {
            destination = 13;
        } else if (itemId == R.id.nav_kyc_gallery) {
            destination = 14;
        } else if (itemId == R.id.nav_schemes) {
            destination = 15;
        }
        binding.viewPager.setCurrentItem(destination, false);
        selectDrawerItem(itemId);
        updateToolbarTitle(destination);
        if (binding.drawerLayout != null) {
            binding.drawerLayout.closeDrawers();
        }
        return true;
    }

    private void updateToolbarTitle(int destination) {
        if (getSupportActionBar() == null) return;
        int titleRes = R.string.nav_dashboard;
        switch (destination) {
            case 1: titleRes = R.string.nav_generate_bill; break;
            case 2: titleRes = R.string.nav_bill_history; break;
            case 3: titleRes = R.string.nav_customers; break;
            case 4: titleRes = R.string.nav_stock; break;
            case 5: titleRes = R.string.nav_notifications; break;
            case 6: titleRes = R.string.nav_stats; break;
            case 7: titleRes = R.string.nav_debt_customers; break;
            case 8: titleRes = R.string.nav_orders; break;
            case 9: titleRes = R.string.nav_shop_profile; break;
            case 10: titleRes = R.string.nav_suppliers; break;
            case 11: titleRes = R.string.nav_worker_ledger; break;
            case 12: titleRes = R.string.nav_price_calculator; break;
            case 13: titleRes = R.string.nav_settings; break;
            case 14: titleRes = R.string.nav_kyc_gallery; break;
            case 15: titleRes = R.string.nav_schemes; break;
        }
        getSupportActionBar().setTitle(titleRes);
    }

    private void setupEdgeToEdgeInsets() {
        if (binding == null) return;
        if (binding.appBarLayout != null) {
            ViewCompat.setOnApplyWindowInsetsListener(binding.appBarLayout, (v, windowInsets) -> {
                Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars());
                v.setPadding(v.getPaddingLeft(), bars.top, v.getPaddingRight(), v.getPaddingBottom());
                return windowInsets;
            });
        }
        if (binding.navigationView != null) {
            ViewCompat.setOnApplyWindowInsetsListener(binding.navigationView, (v, windowInsets) -> {
                Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(v.getPaddingLeft(), bars.top, v.getPaddingRight(), bars.bottom);
                return windowInsets;
            });
        }
        if (binding.viewPager != null) {
            ViewCompat.setOnApplyWindowInsetsListener(binding.viewPager, (v, windowInsets) -> {
                Insets navBars = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars());
                Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), Math.max(navBars.bottom, ime.bottom));
                return windowInsets;
            });
        }
    }

    public void openPdfRestoreFromSettings() {
        Fragment f = getSupportFragmentManager().findFragmentByTag("f0");
        if (f instanceof com.example.billgenerator.fragments.DashboardFragment) {
            ((com.example.billgenerator.fragments.DashboardFragment) f).showRestoreConfirmation();
        } else {
            navigateToDestination(0);
            if (binding != null && binding.viewPager != null) {
                binding.viewPager.post(() -> {
                    Fragment posted = getSupportFragmentManager().findFragmentByTag("f0");
                    if (posted instanceof com.example.billgenerator.fragments.DashboardFragment) {
                        ((com.example.billgenerator.fragments.DashboardFragment) posted).showRestoreConfirmation();
                    }
                });
            }
        }
    }

    private void selectDrawerItem(int checkedItemId) {
        if (binding == null) return;
        Menu menu = binding.navigationView.getMenu();
        clearAndCheckMenuRecursive(menu, checkedItemId);
    }

    private void clearAndCheckMenuRecursive(Menu menu, int checkedItemId) {
        for (int i = 0; i < menu.size(); i++) {
            MenuItem mi = menu.getItem(i);
            android.view.SubMenu subMenu = mi.getSubMenu();
            if (subMenu != null) {
                clearAndCheckMenuRecursive(subMenu, checkedItemId);
            } else if (mi.isCheckable()) {
                mi.setChecked(mi.getItemId() == checkedItemId);
            }
        }
    }

    private void updateNavHeaderShopInfo() {
        if (binding == null || binding.navigationView.getHeaderCount() == 0) return;
        View header = binding.navigationView.getHeaderView(0);
        android.widget.TextView titleTv = header.findViewById(R.id.nav_header_title);
        android.widget.TextView subTv = header.findViewById(R.id.nav_header_subtitle);
        android.content.SharedPreferences sp = getSharedPreferences("app_settings_prefs", MODE_PRIVATE);
        String shopName = sp.getString("shop_name", "").trim();
        String shopPhone = sp.getString("shop_phone", "").trim();
        if (titleTv != null) {
            titleTv.setText(shopName.isEmpty() ? getString(R.string.app_name) : shopName);
        }
        if (subTv != null) {
            subTv.setText(shopPhone.isEmpty() ? getString(R.string.app_subtitle) : shopPhone);
        }
    }



    @Override
    protected void onStop() {
        super.onStop();
        Log.d(TAG, "onStop called.");
    }

    @Override
    protected void onDestroy() {
        if (subscriptionGateDialog != null && subscriptionGateDialog.isShowing()) {
            subscriptionGateDialog.dismiss();
            subscriptionGateDialog = null;
        }
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
