package com.example.billgenerator.fragments;

import android.Manifest;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.billgenerator.MainActivity;
import com.example.billgenerator.R;
import com.example.billgenerator.databinding.FragmentDashboardBinding;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.ui.StatsMarkerView;
import com.example.billgenerator.ui.UiAnimationHelper;
import com.example.billgenerator.utils.LiveMetalRateManager;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.android.material.card.MaterialCardView;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.text.NumberFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DashboardFragment extends Fragment {

    private FragmentDashboardBinding binding;
    private databaseSystem dbHelper;
    private static final String TAG = "DashboardFragment";
    private ActivityResultLauncher<String[]> importPdfsLauncher;
    private ActivityResultLauncher<String> locationPermissionLauncher;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean networkCallbackRegistered = false;
    private final ExecutorService importExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));
    private databaseSystem.DailyCashbookSummary latestCashbook = new databaseSystem.DailyCashbookSummary();
    private double latestTodaySales = 0.0;
    private int latestTodayBills = 0;

    private enum RestoreMode {
        FULL,
        CUSTOMERS_ONLY,
        STOCK_ONLY,
        BILLS_ONLY
    }

    private RestoreMode currentRestoreMode = RestoreMode.FULL;

    private enum ReportType {
        STOCK,
        CUSTOMER,
        DETAILED_BILL,
        SUMMARY_BILL,
        UNKNOWN
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        PDFBoxResourceLoader.init(requireContext().getApplicationContext());
        importPdfsLauncher = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), this::onPdfFilesSelected);
        locationPermissionLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
            if (isAdded() && getContext() != null) {
                fetchLiveRatesNow(true);
            }
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentDashboardBinding.inflate(inflater, container, false);

        dbHelper = databaseSystem.getInstance(requireContext());

        binding.dashboardOpenDebtCustomers.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).navigateToDestination(7);
            }
        });

        binding.dashboardOpenNotifications.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).navigateToDestination(5);
            }
        });

        binding.dashboardBtnGenerateBill.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).navigateToDestination(1);
            }
        });

        binding.dashboardBtnReturnBill.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).navigateToReturnBill();
            }
        });

        binding.dashboardOpenOrders.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).navigateToDestination(8);
            }
        });

        binding.dashboardOpenCalculator.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).navigateToDestination(12);
            }
        });

        if (binding.dashboardOpenSchemes != null) {
            binding.dashboardOpenSchemes.setOnClickListener(v -> {
                if (requireActivity() instanceof MainActivity) {
                    ((MainActivity) requireActivity()).navigateToDestination(15);
                }
            });
        }

        if (binding.dashboardBtnShareClosing != null) {
            binding.dashboardBtnShareClosing.setOnClickListener(v -> shareDayClosingReport());
        }

        if (binding.dashboardOpenStatsBtn != null) {
            binding.dashboardOpenStatsBtn.setOnClickListener(v -> {
                if (requireActivity() instanceof MainActivity) {
                    ((MainActivity) requireActivity()).navigateToDestination(6);
                }
            });
        }

        if (binding.dashboardEditRatesBtn != null) {
            binding.dashboardEditRatesBtn.setOnClickListener(v -> showEditMetalRatesDialog());
        }

        if (binding.dashboardFetchLiveRatesBtn != null) {
            binding.dashboardFetchLiveRatesBtn.setOnClickListener(v -> onFetchLiveRatesClicked());
        }

        if (binding.dashboardRateAlertsBtn != null) {
            binding.dashboardRateAlertsBtn.setOnClickListener(v -> showRateAlertsDialog());
        }

        final View gallaBreakdown = binding.dashboardGallaBreakdownContainer;
        final View gallaChevron = binding.dashboardGallaChevron;
        if (binding.dashboardGallaHeader != null && gallaBreakdown != null) {
            binding.dashboardGallaHeader.setOnClickListener(v -> {
                boolean expanded = gallaBreakdown.getVisibility() == View.VISIBLE;
                gallaBreakdown.setVisibility(expanded ? View.GONE : View.VISIBLE);
                if (gallaChevron != null) {
                    gallaChevron.animate().rotation(expanded ? 0f : 180f).setDuration(180).start();
                }
            });
        }

        String dateStr = new SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(new Date());
        binding.dashboardLiveStatusText.setText(getString(R.string.dashboard_live_status_fmt, dateStr, 0));

        UiAnimationHelper.configureEmptyState(
                binding.dashboardDebtorsEmpty.getRoot(),
                R.drawable.ic_empty_debt,
                getString(R.string.empty_debt_title),
                getString(R.string.empty_debt_msg),
                getString(R.string.empty_debt_btn),
                () -> {
                    if (requireActivity() instanceof MainActivity) {
                        ((MainActivity) requireActivity()).navigateToDestination(7);
                    }
                }
        );

        return binding.getRoot();
    }

    @Override
    public void onStart() {
        super.onStart();
        registerNetworkCallback();
    }

    @Override
    public void onStop() {
        unregisterNetworkCallback();
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
        binding = null;
    }

    @Override
    public void onResume() {
        super.onResume();
        // Reload data every time fragment becomes visible
        loadDashboardData();
        applyPrivacyMode();
        if (getContext() != null) {
            LiveMetalRateManager.fetchIfEligible(requireContext(), false, (status, snapshot) -> {
                if (isAdded() && binding != null && status == LiveMetalRateManager.FetchStatus.UPDATED) {
                    loadMetalRates();
                }
            });
        }
    }

    private void applyPrivacyMode() {
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        boolean privacyMode = sp.getBoolean("enable_privacy_mode", false);

        if (privacyMode) {
            binding.tvDueTodayAmount.setText("₹ ••••");
            binding.tvOverdueAmount.setText("₹ ••••");
            binding.tvTotalDebt.setText("₹ ••••");
            if (binding.dashboardTodaySales != null) binding.dashboardTodaySales.setText("₹ ••••");
            if (binding.dashboardTodayCollected != null) binding.dashboardTodayCollected.setText("₹ ••••");
            if (binding.dashboardTodayExpenses != null) binding.dashboardTodayExpenses.setText(getString(R.string.dashboard_expenses_masked));
            if (binding.dashboardGallaNet != null) binding.dashboardGallaNet.setText(getString(R.string.dashboard_galla_net_masked));
            if (binding.dashboardGallaInflowTotal != null) binding.dashboardGallaInflowTotal.setText("₹ ••••");
            if (binding.dashboardGallaInflowBreakdown != null) binding.dashboardGallaInflowBreakdown.setText(getString(R.string.dashboard_hidden_privacy));
            if (binding.dashboardGallaOutflowTotal != null) binding.dashboardGallaOutflowTotal.setText("₹ ••••");
            if (binding.dashboardGallaOutflowBreakdown != null) binding.dashboardGallaOutflowBreakdown.setText(getString(R.string.dashboard_hidden_privacy));
        }
    }

    private void loadDashboardData() {
        loadTodayPulse();
        loadCashbookPulse();
        loadMetalRates();
        loadTotalDebt();
        loadDebtDueInsights();
        loadTopDebtors();
        loadSalesChart();
    }

    private void loadTodayPulse() {
        if (binding == null || binding.dashboardTodaySales == null) return;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());

        double todaySales = 0.0;
        double todayCollected = 0.0;
        int todayBills = 0;
        double todayExpenses = 0.0;

        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*), IFNULL(SUM(total_amount), 0), " +
                        "IFNULL(SUM(CASE WHEN debt_amount <= 0 AND paid_amount <= 0 AND total_amount > 0 THEN total_amount ELSE paid_amount END), 0) " +
                        "FROM bills WHERE date(bill_date) = date(?) AND UPPER(IFNULL(bill_type,'')) != 'RETURN' AND total_amount >= 0", new String[]{todayIso})) {
            if (c.moveToFirst()) {
                todayBills = c.getInt(0);
                todaySales = c.getDouble(1);
                todayCollected = c.getDouble(2);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error loading today pulse", e);
        }

        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(SUM(amount), 0) FROM expenses WHERE date(date) = date(?)", new String[]{todayIso})) {
            if (c.moveToFirst()) {
                todayExpenses = c.getDouble(0);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error loading today expenses", e);
        }

        latestTodaySales = todaySales;
        latestTodayBills = todayBills;

        binding.dashboardTodaySales.setText(currencyFormat.format(todaySales));
        binding.dashboardTodayBills.setText(todayBills == 1
                ? getString(R.string.dashboard_bill_today_one_fmt, todayBills)
                : getString(R.string.dashboard_bills_today_fmt, todayBills));
        if (binding.dashboardLiveStatusText != null) {
            String dateStr = new SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(new Date());
            binding.dashboardLiveStatusText.setText(todayBills == 1
                    ? getString(R.string.dashboard_live_status_one_fmt, dateStr, todayBills)
                    : getString(R.string.dashboard_live_status_fmt, dateStr, todayBills));
        }
        binding.dashboardTodayCollected.setText(currencyFormat.format(todayCollected));
        binding.dashboardTodayExpenses.setText(getString(R.string.dashboard_expenses_fmt, currencyFormat.format(todayExpenses)));
    }

    private void loadCashbookPulse() {
        if (binding == null || binding.dashboardGallaNet == null) return;
        String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        databaseSystem.databaseExecutor.execute(() -> {
            databaseSystem.DailyCashbookSummary summary = dbHelper.getDailyCashbookSummary(todayIso);
            mainHandler.post(() -> {
                if (!isAdded() || binding == null) return;
                latestCashbook = summary;
                double net = summary.getNetBalance();
                binding.dashboardGallaNet.setText(getString(R.string.dashboard_galla_net_fmt, currencyFormat.format(net)));
                binding.dashboardGallaNet.setTextColor(ContextCompat.getColor(requireContext(),
                        net >= 0 ? R.color.status_success : R.color.status_error));
                binding.dashboardGallaInflowTotal.setText(currencyFormat.format(summary.getTotalInflow()));
                binding.dashboardGallaInflowBreakdown.setText(getString(R.string.dashboard_galla_inflow_fmt,
                        formatCompact(summary.billsCollected),
                        formatCompact(summary.debtPaymentsIn),
                        formatCompact(summary.orderAdvancesIn),
                        formatCompact(summary.schemeInstallmentsIn)));
                binding.dashboardGallaOutflowTotal.setText(currencyFormat.format(summary.getTotalOutflow()));
                binding.dashboardGallaOutflowBreakdown.setText(getString(R.string.dashboard_galla_outflow_fmt,
                        formatCompact(summary.expensesOut),
                        formatCompact(summary.returnPayoutsOut)));
                applyPrivacyMode();
            });
        });
    }

    private String formatCompact(double amount) {
        if (amount >= 100000.0) return String.format(Locale.getDefault(), "₹%.1fL", amount / 100000.0);
        if (amount >= 1000.0) return String.format(Locale.getDefault(), "₹%.1fK", amount / 1000.0);
        return String.format(Locale.getDefault(), "₹%.0f", amount);
    }

    private void shareDayClosingReport() {
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        String shopName = sp.getString("shop_name", getString(R.string.app_name));
        String dateLabel = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(new Date());
        String report = getString(R.string.dashboard_closing_report_body_fmt,
                shopName, dateLabel,
                currencyFormat.format(latestTodaySales), latestTodayBills,
                currencyFormat.format(latestCashbook.getTotalInflow()),
                currencyFormat.format(latestCashbook.billsCollected),
                currencyFormat.format(latestCashbook.debtPaymentsIn),
                currencyFormat.format(latestCashbook.orderAdvancesIn),
                currencyFormat.format(latestCashbook.schemeInstallmentsIn),
                currencyFormat.format(latestCashbook.getTotalOutflow()),
                currencyFormat.format(latestCashbook.expensesOut),
                currencyFormat.format(latestCashbook.returnPayoutsOut),
                currencyFormat.format(latestCashbook.getNetBalance()));

        android.content.Intent shareIntent = new android.content.Intent(android.content.Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(android.content.Intent.EXTRA_SUBJECT, getString(R.string.dashboard_closing_report_subject_fmt, shopName));
        shareIntent.putExtra(android.content.Intent.EXTRA_TEXT, report);
        startActivity(android.content.Intent.createChooser(shareIntent, getString(R.string.chooser_share_closing_report)));
    }

    private void loadMetalRates() {
        if (binding == null || binding.dashboardGold24kValue == null) return;
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        String g24 = sp.getString(LiveMetalRateManager.KEY_GOLD_24K, "");
        String g22 = sp.getString(LiveMetalRateManager.KEY_GOLD_22K, "");
        String silver = sp.getString(LiveMetalRateManager.KEY_SILVER, "");
        String updated = sp.getString(LiveMetalRateManager.KEY_UPDATED_AT, "");
        String source = sp.getString(LiveMetalRateManager.KEY_SOURCE, "");
        String location = sp.getString(LiveMetalRateManager.KEY_LOCATION, "");

        String notSet = getString(R.string.dashboard_rate_not_set);
        binding.dashboardGold24kValue.setText(formatRateDisplay(g24, notSet));
        binding.dashboardGold22kValue.setText(formatRateDisplay(g22, notSet));
        binding.dashboardSilverValue.setText(formatRateDisplay(silver, notSet));
        if (binding.dashboardRatesUpdatedText != null) {
            String conciseUpdated = updated;
            int commaIdx = updated.indexOf(", ");
            if (commaIdx != -1 && commaIdx + 2 < updated.length()) {
                conciseUpdated = updated.substring(commaIdx + 2);
            }
            if (updated.isEmpty()) {
                binding.dashboardRatesUpdatedText.setText(R.string.dashboard_rates_subtitle);
            } else if (LiveMetalRateManager.SOURCE_LIVE.equals(source) && !TextUtils.isEmpty(location)) {
                binding.dashboardRatesUpdatedText.setText(getString(R.string.dashboard_rates_live_loc_fmt, location, conciseUpdated));
            } else if (LiveMetalRateManager.SOURCE_MANUAL.equals(source)) {
                binding.dashboardRatesUpdatedText.setText(getString(R.string.dashboard_rates_manual_fmt, conciseUpdated));
            } else {
                binding.dashboardRatesUpdatedText.setText(getString(R.string.dashboard_rates_updated_fmt, conciseUpdated));
            }
        }
    }

    private String formatRateDisplay(String raw, String fallback) {
        if (raw == null || raw.trim().isEmpty()) return fallback;
        try {
            double val = Double.parseDouble(raw.trim().replace(",", ""));
            java.text.NumberFormat inFmt = java.text.NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN"));
            inFmt.setMaximumFractionDigits(0);
            return "₹" + inFmt.format(Math.round(val));
        } catch (NumberFormatException e) {
            return "₹" + raw.trim();
        }
    }

    private void onFetchLiveRatesClicked() {
        if (getContext() == null) return;
        if (!LiveMetalRateManager.isOnline(requireContext())) {
            Toast.makeText(getContext(), R.string.toast_rates_offline_kept, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!LiveMetalRateManager.hasLocationPermission(requireContext()) && locationPermissionLauncher != null) {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION);
            return;
        }
        fetchLiveRatesNow(true);
    }

    private void fetchLiveRatesNow(boolean showUserFeedback) {
        if (getContext() == null) return;
        if (showUserFeedback) {
            Toast.makeText(getContext(), R.string.toast_rates_fetching, Toast.LENGTH_SHORT).show();
        }
        LiveMetalRateManager.fetchIfEligible(requireContext(), showUserFeedback, (status, snapshot) -> {
            if (!isAdded() || getContext() == null) return;
            if (status == LiveMetalRateManager.FetchStatus.UPDATED && snapshot != null) {
                loadMetalRates();
                if (showUserFeedback) {
                    Toast.makeText(getContext(), getString(R.string.toast_rates_updated_loc_fmt, snapshot.locationLabel), Toast.LENGTH_SHORT).show();
                }
            } else if (showUserFeedback) {
                if (status == LiveMetalRateManager.FetchStatus.OFFLINE_KEPT_EXISTING) {
                    Toast.makeText(getContext(), R.string.toast_rates_offline_kept, Toast.LENGTH_SHORT).show();
                } else if (status == LiveMetalRateManager.FetchStatus.FAILED_KEPT_EXISTING) {
                    Toast.makeText(getContext(), R.string.toast_rates_fetch_failed, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void registerNetworkCallback() {
        if (getContext() == null || networkCallbackRegistered) return;
        connectivityManager = (ConnectivityManager) requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivityManager == null) return;

        NetworkRequest request = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@NonNull Network network) {
                mainHandler.post(() -> {
                    if (isAdded() && getContext() != null) {
                        LiveMetalRateManager.fetchIfEligible(requireContext(), false, (status, snapshot) -> {
                            if (isAdded() && binding != null && status == LiveMetalRateManager.FetchStatus.UPDATED) {
                                loadMetalRates();
                            }
                        });
                    }
                });
            }
        };
        try {
            connectivityManager.registerNetworkCallback(request, networkCallback);
            networkCallbackRegistered = true;
        } catch (Exception e) {
            Log.w(TAG, "Failed registering network callback", e);
        }
    }

    private void unregisterNetworkCallback() {
        if (connectivityManager != null && networkCallback != null && networkCallbackRegistered) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
            } catch (Exception ignored) {
            }
        }
        networkCallbackRegistered = false;
    }

    private void showEditMetalRatesDialog() {
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        container.setPadding(pad, dp(12), pad, dp(4));

        EditText et24k = new EditText(requireContext());
        et24k.setHint(R.string.hint_24k_gold_rate);
        et24k.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        et24k.setText(sp.getString("daily_gold_24k", ""));

        EditText et22k = new EditText(requireContext());
        et22k.setHint(R.string.hint_22k_gold_rate);
        et22k.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        et22k.setText(sp.getString("daily_gold_22k", ""));

        EditText etSilver = new EditText(requireContext());
        etSilver.setHint(R.string.hint_silver_rate);
        etSilver.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etSilver.setText(sp.getString("daily_silver_rate", ""));

        container.addView(et24k);
        container.addView(et22k);
        container.addView(etSilver);

        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.dialog_rates_title)
                .setView(container)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    LiveMetalRateManager.markManualRatesSaved(
                            requireContext(),
                            et24k.getText().toString(),
                            et22k.getText().toString(),
                            etSilver.getText().toString());
                    loadMetalRates();
                    Toast.makeText(getContext(), R.string.toast_rates_updated, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void showRateAlertsDialog() {
        Context ctx = requireContext();
        com.example.billgenerator.utils.RateAlertManager.AlertConfig current =
                com.example.billgenerator.utils.RateAlertManager.loadConfig(ctx);

        android.widget.ScrollView scrollView = new android.widget.ScrollView(ctx);
        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        container.setPadding(pad, dp(10), pad, dp(4));

        TextView subtitle = new TextView(ctx);
        subtitle.setText(R.string.rate_alerts_dialog_subtitle);
        subtitle.setTextSize(12.5f);
        subtitle.setPadding(0, 0, 0, dp(10));
        container.addView(subtitle);

        androidx.appcompat.widget.SwitchCompat swGoldLow = new androidx.appcompat.widget.SwitchCompat(ctx);
        swGoldLow.setText(R.string.rate_alert_gold_low_switch);
        swGoldLow.setChecked(current.goldLowEnabled);
        EditText etGoldLow = new EditText(ctx);
        etGoldLow.setHint(R.string.rate_alert_target_hint);
        etGoldLow.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (current.goldLowTarget > 0) etGoldLow.setText(String.valueOf(current.goldLowTarget));

        androidx.appcompat.widget.SwitchCompat swGoldHigh = new androidx.appcompat.widget.SwitchCompat(ctx);
        swGoldHigh.setText(R.string.rate_alert_gold_high_switch);
        swGoldHigh.setChecked(current.goldHighEnabled);
        EditText etGoldHigh = new EditText(ctx);
        etGoldHigh.setHint(R.string.rate_alert_target_hint);
        etGoldHigh.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (current.goldHighTarget > 0) etGoldHigh.setText(String.valueOf(current.goldHighTarget));

        androidx.appcompat.widget.SwitchCompat swSilverLow = new androidx.appcompat.widget.SwitchCompat(ctx);
        swSilverLow.setText(R.string.rate_alert_silver_low_switch);
        swSilverLow.setChecked(current.silverLowEnabled);
        EditText etSilverLow = new EditText(ctx);
        etSilverLow.setHint(R.string.rate_alert_target_hint);
        etSilverLow.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (current.silverLowTarget > 0) etSilverLow.setText(String.valueOf(current.silverLowTarget));

        androidx.appcompat.widget.SwitchCompat swSilverHigh = new androidx.appcompat.widget.SwitchCompat(ctx);
        swSilverHigh.setText(R.string.rate_alert_silver_high_switch);
        swSilverHigh.setChecked(current.silverHighEnabled);
        EditText etSilverHigh = new EditText(ctx);
        etSilverHigh.setHint(R.string.rate_alert_target_hint);
        etSilverHigh.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (current.silverHighTarget > 0) etSilverHigh.setText(String.valueOf(current.silverHighTarget));

        container.addView(swGoldLow);
        container.addView(etGoldLow);
        container.addView(swGoldHigh);
        container.addView(etGoldHigh);
        container.addView(swSilverLow);
        container.addView(etSilverLow);
        container.addView(swSilverHigh);
        container.addView(etSilverHigh);
        scrollView.addView(container);

        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(ctx)
                .setTitle(R.string.rate_alerts_dialog_title)
                .setView(scrollView)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    com.example.billgenerator.utils.RateAlertManager.AlertConfig updated =
                            new com.example.billgenerator.utils.RateAlertManager.AlertConfig(
                                    swGoldLow.isChecked(), parseLongSafe(etGoldLow.getText().toString()),
                                    swGoldHigh.isChecked(), parseLongSafe(etGoldHigh.getText().toString()),
                                    swSilverLow.isChecked(), parseLongSafe(etSilverLow.getText().toString()),
                                    swSilverHigh.isChecked(), parseLongSafe(etSilverHigh.getText().toString())
                            );
                    com.example.billgenerator.utils.RateAlertManager.saveConfig(ctx, updated);
                    Toast.makeText(ctx, R.string.rate_alert_saved_toast, Toast.LENGTH_SHORT).show();

                    SharedPreferences sp = ctx.getSharedPreferences(LiveMetalRateManager.PREFS_APP_SETTINGS, Context.MODE_PRIVATE);
                    long g24 = parseLongSafe(sp.getString(LiveMetalRateManager.KEY_GOLD_24K, ""));
                    long sil = parseLongSafe(sp.getString(LiveMetalRateManager.KEY_SILVER, ""));
                    if (g24 > 0 || sil > 0) {
                        databaseSystem.databaseExecutor.execute(() ->
                                com.example.billgenerator.utils.RateAlertManager.checkAndNotifyIfTriggered(ctx, g24, sil));
                    }
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private long parseLongSafe(String raw) {
        if (raw == null) return 0L;
        try {
            String digits = raw.replaceAll("[^0-9]", "");
            return digits.isEmpty() ? 0L : Long.parseLong(digits);
        } catch (Exception e) {
            return 0L;
        }
    }

    private void loadSalesChart() {
        ArrayList<BarEntry> entries = new ArrayList<>();
        ArrayList<String> labels = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        // Get sales data for the last 7 days
        Map<String, Float> salesData = new HashMap<>();
        String query = "SELECT date(bill_date) AS day_key, SUM(total_amount) AS day_total " +
                "FROM bills WHERE date(bill_date) BETWEEN date('now', '-6 day') AND date('now') " +
                "GROUP BY day_key";

        Cursor cursor = null;
        try {
            cursor = db.rawQuery(query, null);
            while (cursor.moveToNext()) {
                salesData.put(cursor.getString(0), cursor.getFloat(1));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error loading sales chart", e);
        } finally {
            if (cursor != null) cursor.close();
        }

        // Fill all 7 days even if no sales
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat labelFormat = new SimpleDateFormat("dd MMM", Locale.getDefault());
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -6);

        float maxVal = 0f;
        for (int i = 0; i < 7; i++) {
            String dateKey = sdf.format(cal.getTime());
            String label = labelFormat.format(cal.getTime());
            Float salesVal = salesData.get(dateKey);
            float amount = salesVal != null ? salesVal : 0f;
            if (amount > maxVal) maxVal = amount;

            labels.add(label);
            entries.add(new BarEntry(i, amount));
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }

        int navyColor = ContextCompat.getColor(requireContext(), R.color.jewells_navy_light);
        int goldColor = ContextCompat.getColor(requireContext(), R.color.jewells_gold);
        ArrayList<Integer> barColors = new ArrayList<>();
        for (BarEntry e : entries) {
            barColors.add(maxVal > 0 && Math.abs(e.getY() - maxVal) < 0.01f ? goldColor : navyColor);
        }

        int onSurfaceColor = resolveThemeColor(com.google.android.material.R.attr.colorOnSurface);
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        boolean privacyMode = sp.getBoolean("enable_privacy_mode", false);

        BarDataSet dataSet = new BarDataSet(entries, getString(R.string.dashboard_chart_daily_sales));
        dataSet.setColors(barColors);
        dataSet.setValueTextSize(10f);
        dataSet.setValueTextColor(onSurfaceColor);
        dataSet.setValueFormatter(new com.github.mikephil.charting.formatter.ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                if (value <= 0) return "";
                if (privacyMode) return "₹•";
                if (value >= 100000f) return String.format(Locale.getDefault(), "₹%.1fL", value / 100000f);
                if (value >= 1000f) return String.format(Locale.getDefault(), "₹%.0fK", value / 1000f);
                return String.format(Locale.getDefault(), "₹%.0f", value);
            }
        });

        BarData data = new BarData(dataSet);
        data.setBarWidth(0.55f);
        binding.dashboardSalesChart.setData(data);
        binding.dashboardSalesChart.getDescription().setEnabled(false);
        binding.dashboardSalesChart.getAxisRight().setEnabled(false);
        binding.dashboardSalesChart.getLegend().setEnabled(false);

        XAxis xAxis = binding.dashboardSalesChart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setValueFormatter(new IndexAxisValueFormatter(labels));
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);
        xAxis.setTextColor(onSurfaceColor);

        binding.dashboardSalesChart.getAxisLeft().setAxisMinimum(0f);
        binding.dashboardSalesChart.getAxisLeft().setDrawGridLines(true);
        binding.dashboardSalesChart.getAxisLeft().setTextColor(onSurfaceColor);
        binding.dashboardSalesChart.getAxisLeft().setGridColor(Color.argb(30, Color.red(onSurfaceColor), Color.green(onSurfaceColor), Color.blue(onSurfaceColor)));
        binding.dashboardSalesChart.setFitBars(true);

        StatsMarkerView marker = new StatsMarkerView(requireContext());
        marker.setChartContext(labels, true, privacyMode);
        marker.setChartView(binding.dashboardSalesChart);
        binding.dashboardSalesChart.setMarker(marker);

        binding.dashboardSalesChart.animateY(800);
        binding.dashboardSalesChart.invalidate();
    }

    private int resolveThemeColor(int attr) {
        TypedValue tv = new TypedValue();
        if (requireContext().getTheme().resolveAttribute(attr, tv, true)) {
            if (tv.resourceId != 0) {
                return ContextCompat.getColor(requireContext(), tv.resourceId);
            }
            return tv.data;
        }
        return Color.BLACK;
    }

    private void loadDebtDueInsights() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor dueTodayCursor = null;
        Cursor overdueCursor = null;

        String dueTodayQuery = "SELECT COUNT(*), IFNULL(SUM(debt_amount), 0) FROM bills WHERE debt_amount > 0 AND date(debt_due_date) = date('now', 'localtime')";
        String overdueQuery = "SELECT COUNT(*), IFNULL(SUM(debt_amount), 0) FROM bills WHERE debt_amount > 0 AND date(debt_due_date) < date('now', 'localtime')";

        try {
            dueTodayCursor = db.rawQuery(dueTodayQuery, null);
            if (dueTodayCursor.moveToFirst()) {
                int count = dueTodayCursor.getInt(0);
                double amount = dueTodayCursor.getDouble(1);
                binding.tvDueTodayCount.setText(count == 1
                        ? getString(R.string.bill_hist_bill_count_one, count)
                        : getString(R.string.bill_hist_bills_count_fmt, count));
                binding.tvDueTodayAmount.setText(currencyFormat.format(amount));
            }

            overdueCursor = db.rawQuery(overdueQuery, null);
            if (overdueCursor.moveToFirst()) {
                int count = overdueCursor.getInt(0);
                double amount = overdueCursor.getDouble(1);
                binding.tvOverdueCount.setText(count == 1
                        ? getString(R.string.bill_hist_bill_count_one, count)
                        : getString(R.string.bill_hist_bills_count_fmt, count));
                binding.tvOverdueAmount.setText(currencyFormat.format(amount));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error loading due insights", e);
        } finally {
            if (dueTodayCursor != null) {
                dueTodayCursor.close();
            }
            if (overdueCursor != null) {
                overdueCursor.close();
            }
        }
    }

    private void loadTopDebtors() {
        binding.dashboardTopDebtorsContainer.removeAllViews();
        Cursor cursor = null;
        int shown = 0;

        try {
            cursor = dbHelper.fetchDebtCustomerDetails();
            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndex("customer_id");
                int nameCol = cursor.getColumnIndex("customer_name");
                int villageCol = cursor.getColumnIndex("customer_village");
                int phoneCol = cursor.getColumnIndex("customer_phone");
                int debtCol = cursor.getColumnIndex("customer_total_debt");
                int dueDateCol = cursor.getColumnIndex("nearest_due_date");

                do {
                    if (shown >= 3) {
                        break;
                    }

                    int customerId = idCol != -1 ? cursor.getInt(idCol) : -1;
                    String name = nameCol != -1 ? cursor.getString(nameCol) : getString(R.string.pdf_customer);
                    String village = villageCol != -1 ? cursor.getString(villageCol) : "";
                    String phone = phoneCol != -1 ? cursor.getString(phoneCol) : "";
                    double debt = debtCol != -1 ? cursor.getDouble(debtCol) : 0.0;
                    String dueDate = dueDateCol != -1 ? cursor.getString(dueDateCol) : null;

                    binding.dashboardTopDebtorsContainer.addView(createDebtorRow(customerId, name, village, phone, debt, dueDate));
                    shown++;
                } while (cursor.moveToNext());
            }
        } catch (Exception e) {
            Log.e(TAG, "Error loading top debtors", e);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }

        UiAnimationHelper.setVisible(binding.dashboardDebtorsEmpty.getRoot(), shown == 0);
    }

    private View createDebtorRow(int customerId, String name, String village, String phone, double debt, String dueDate) {
        MaterialCardView rowCard = new MaterialCardView(requireContext());
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rowParams.bottomMargin = dp(6);
        rowCard.setLayoutParams(rowParams);
        rowCard.setCardElevation(0f);
        rowCard.setRadius(dp(12));
        if (customerId > 0) {
            rowCard.setClickable(true);
            rowCard.setFocusable(true);
            rowCard.setOnClickListener(v -> {
                DebtHistoryDialogFragment dialog = DebtHistoryDialogFragment.newInstance(customerId, name);
                dialog.show(getChildFragmentManager(), "DebtHistoryDialogFragment");
            });
        }

        LinearLayout content = new LinearLayout(requireContext());
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(10), dp(10), dp(10), dp(10));

        TextView nameView = new TextView(requireContext());
        nameView.setText(name == null || name.trim().isEmpty() ? getString(R.string.pdf_customer) : name.trim());
        nameView.setTextSize(14f);
        nameView.setTypeface(nameView.getTypeface(), Typeface.BOLD);

        TextView detailView = new TextView(requireContext());
        StringBuilder detailBuilder = new StringBuilder();
        if (village != null && !village.trim().isEmpty()) {
            detailBuilder.append(village.trim());
        }
        if (phone != null && !phone.trim().isEmpty()) {
            if (detailBuilder.length() > 0) {
                detailBuilder.append(" • ");
            }
            detailBuilder.append(phone.trim());
        }
        if (dueDate != null && !dueDate.trim().isEmpty()) {
            if (detailBuilder.length() > 0) {
                detailBuilder.append(" • ");
            }
            detailBuilder.append(getString(R.string.debt_due_date, dueDate.trim()));
        }
        if (detailBuilder.length() == 0) {
            detailBuilder.append(getString(R.string.dashboard_no_additional_details));
        }
        detailView.setText(detailBuilder.toString());
        detailView.setTextSize(12f);

        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        boolean privacyMode = sp.getBoolean("enable_privacy_mode", false);
        TextView debtView = new TextView(requireContext());
        debtView.setText(privacyMode ? getString(R.string.cust_debt_masked) : getString(R.string.cust_debt_fmt, currencyFormat.format(debt)));
        debtView.setTextSize(13f);
        debtView.setTypeface(debtView.getTypeface(), Typeface.BOLD);

        content.addView(nameView);
        content.addView(detailView);
        content.addView(debtView);
        rowCard.addView(content);
        return rowCard;
    }

    private int dp(int value) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }

    public void showRestoreConfirmation() {
        String[] options = {
                getString(R.string.restore_opt_full),
                getString(R.string.restore_opt_customers),
                getString(R.string.restore_opt_stock),
                getString(R.string.restore_opt_bills)
        };
        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.dialog_restore_option_title)
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0: currentRestoreMode = RestoreMode.FULL; break;
                        case 1: currentRestoreMode = RestoreMode.CUSTOMERS_ONLY; break;
                        case 2: currentRestoreMode = RestoreMode.STOCK_ONLY; break;
                        case 3: currentRestoreMode = RestoreMode.BILLS_ONLY; break;
                    }
                    proceedWithPdfSelection();
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void proceedWithPdfSelection() {
        String message = currentRestoreMode == RestoreMode.FULL
                ? getString(R.string.dashboard_restore_full_msg)
                : getString(R.string.dashboard_restore_append_msg);

        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.dialog_restore_pdfs_title)
                .setMessage(message)
                .setPositiveButton(R.string.action_continue, (dialog, which) -> {
                    if (importPdfsLauncher != null) {
                        importPdfsLauncher.launch(new String[]{"application/pdf"});
                    }
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void onPdfFilesSelected(List<Uri> uris) {
        if (uris == null || uris.isEmpty()) {
            Toast.makeText(getContext(), R.string.toast_no_pdf_selected, Toast.LENGTH_SHORT).show();
            return;
        }

        Toast.makeText(getContext(), R.string.toast_import_started, Toast.LENGTH_SHORT).show();
        importExecutor.execute(() -> {
            try {
                ImportBundle importBundle = parseSelectedReports(uris);
                ImportResult result = restoreIntoDatabase(importBundle);
                GenerateBillFragment.invalidateStockCache();
                mainHandler.post(() -> {
                    if (!isAdded() || binding == null || getContext() == null) return;
                    loadDashboardData();
                    applyPrivacyMode();
                    Toast.makeText(getContext(), buildImportResultMessage(result), Toast.LENGTH_LONG).show();
                });
            } catch (Exception e) {
                Log.e(TAG, "Bulk restore failed", e);
                mainHandler.post(() -> {
                    if (!isAdded() || getContext() == null) return;
                    Toast.makeText(getContext(), getString(R.string.toast_restore_failed_fmt, e.getMessage()), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private ImportBundle parseSelectedReports(List<Uri> uris) throws IOException {
        ImportBundle bundle = new ImportBundle();
        for (Uri uri : uris) {
            String text = extractPdfText(uri);
            ReportType type = detectReportType(text, uri);
            switch (type) {
                case STOCK:
                    bundle.stockItems.addAll(parseStockReport(text));
                    break;
                case CUSTOMER:
                    bundle.customers.addAll(parseCustomerReport(text));
                    break;
                case DETAILED_BILL:
                    addBills(bundle.billsById, parseDetailedBillReport(text));
                    break;
                case SUMMARY_BILL:
                    addBills(bundle.summaryBillsById, parseSummaryBillReport(text));
                    break;
                default:
                    bundle.ignoredFiles++;
                    break;
            }
        }

        if (bundle.billsById.isEmpty() && !bundle.summaryBillsById.isEmpty()) {
            bundle.billsById.putAll(bundle.summaryBillsById);
        }

        return bundle;
    }

    private ImportResult restoreIntoDatabase(ImportBundle bundle) {
        ImportResult result = new ImportResult();
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            if (currentRestoreMode == RestoreMode.FULL) {
                dbHelper.clearAllDataForImport(db);
            }

            Map<String, List<Integer>> stockKeyToIds = new HashMap<>();
            if (currentRestoreMode == RestoreMode.FULL || currentRestoreMode == RestoreMode.STOCK_ONLY) {
                for (StockRow row : bundle.stockItems) {
                    long insertedId = dbHelper.insertItemForImport(db, row.id, row.name, row.weight, row.type, row.isSold);
                    if (insertedId != -1) {
                        int finalId = (int) insertedId;
                        stockKeyToIds.computeIfAbsent(buildItemKey(row.name, row.type, row.weight), k -> new ArrayList<>()).add(finalId);
                        result.stockCount++;
                    }
                }
            }

            Map<String, CustomerRow> customerByPhone = new HashMap<>();
            if (currentRestoreMode == RestoreMode.FULL || currentRestoreMode == RestoreMode.CUSTOMERS_ONLY || currentRestoreMode == RestoreMode.BILLS_ONLY) {
                for (CustomerRow row : bundle.customers) {
                    if (!isUsablePhone(row.phone)) {
                        continue;
                    }
                    customerByPhone.put(normalizePhone(row.phone), row);
                    long customerId = dbHelper.upsertCustomerForImport(db, row.name, normalizePhone(row.phone), row.village, row.debt);
                    if (customerId != -1) {
                        result.customerCount++;
                    }
                }
            }

            if (currentRestoreMode == RestoreMode.FULL || currentRestoreMode == RestoreMode.BILLS_ONLY) {
                Set<Integer> usedItemIds = new HashSet<>();
                for (BillRow bill : bundle.billsById.values()) {
                    String normalizedPhone = normalizePhone(bill.customerPhone);
                    CustomerRow linkedCustomer = customerByPhone.get(normalizedPhone);
                    String customerName = linkedCustomer != null ? linkedCustomer.name : bill.customerName;
                    String village = linkedCustomer != null ? linkedCustomer.village : "";
                    double debt = linkedCustomer != null ? linkedCustomer.debt : 0.0;

                    long customerId = dbHelper.upsertCustomerForImport(db, customerName, normalizedPhone, village, debt);
                    if (customerId == -1) {
                        continue;
                    }

                    String dbDate = toDatabaseDate(bill.billDateRaw);
                    String billType = (bill.gstPercent > 0.001) ? "GST" : "Estimate";
                    long billId = dbHelper.insertBillForImport(
                            db,
                            bill.billId,
                            customerId,
                            bill.totalAmount,
                            bill.gstPercent,
                            "Cash",
                            "",
                            dbDate,
                            billType
                    );
                    if (billId == -1) {
                        continue;
                    }
                    result.billCount++;

                    for (BillItemRow billItem : bill.items) {
                        Integer resolvedItemId = consumeMatchingItemId(stockKeyToIds, usedItemIds, billItem);
                        if (resolvedItemId == null) {
                            long newItemId = dbHelper.insertItemForImport(db, null, billItem.name, billItem.weight, billItem.type, true);
                            if (newItemId != -1) {
                                resolvedItemId = (int) newItemId;
                                result.stockCount++;
                                registerImportedStockItem(stockKeyToIds, resolvedItemId, billItem);
                            }
                        }

                        if (resolvedItemId != null) {
                            usedItemIds.add(resolvedItemId);
                            ContentValues soldValues = new ContentValues();
                            soldValues.put("is_sold", 1);
                            db.update("items", soldValues, "id = ?", new String[]{String.valueOf(resolvedItemId)});
                            long linkId = dbHelper.insertBillItemForImport(db, billId, resolvedItemId);
                            if (linkId != -1) {
                                result.billItemCount++;
                            }
                        }
                    }
                }
            }

            result.ignoredFiles = bundle.ignoredFiles;
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return result;
    }

    private void registerImportedStockItem(Map<String, List<Integer>> stockKeyToIds, int itemId, BillItemRow billItem) {
        String key = buildItemKey(billItem.name, billItem.type, billItem.weight);
        stockKeyToIds.computeIfAbsent(key, ignored -> new ArrayList<>()).add(itemId);
    }

    private void addBills(Map<Integer, BillRow> target, Map<Integer, BillRow> source) {
        target.putAll(source);
    }

    private String extractPdfText(Uri uri) throws IOException {
        try (InputStream inputStream = requireContext().getContentResolver().openInputStream(uri);
             PDDocument document = inputStream != null ? PDDocument.load(inputStream) : null) {
            if (document == null) {
                throw new IOException("Could not open PDF");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(document);
        }
    }

    private ReportType detectReportType(String text, Uri uri) {
        String lowerText = text == null ? "" : text.toLowerCase(Locale.getDefault());
        String lowerUri = uri.toString().toLowerCase(Locale.getDefault());

        if (lowerText.contains("stock report") || lowerUri.contains("stock_report")) {
            return ReportType.STOCK;
        }
        if (lowerText.contains("customer report") || lowerUri.contains("customer_report")) {
            return ReportType.CUSTOMER;
        }
        if (lowerText.contains("detailed bill report") || lowerUri.contains("detailed_bill_report")) {
            return ReportType.DETAILED_BILL;
        }
        if (lowerText.contains("bill history summary") || lowerUri.contains("bill_history_summary") || lowerText.contains("bill history report")) {
            return ReportType.SUMMARY_BILL;
        }
        return ReportType.UNKNOWN;
    }

    private Map<Integer, BillRow> parseDetailedBillReport(String text) {
        Map<Integer, BillRow> bills = new HashMap<>();
        List<String> lines = nonEmptyLines(text);

        BillRow current = null;
        Pattern billHeaderPattern = Pattern.compile("^Bill #(\\d+)(?: \\(.+\\))?$");
        Pattern customerPattern = Pattern.compile("^Customer:\\s*(.*?)\\s*\\((.*?)\\)\\s*$", Pattern.CASE_INSENSITIVE);
        Pattern datePattern = Pattern.compile("^Date:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
        Pattern gstPattern = Pattern.compile("^GST Applied:\\s*([0-9]+(?:\\.[0-9]+)?)%$", Pattern.CASE_INSENSITIVE);
        Pattern totalPattern = Pattern.compile("^Total Amount:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
        Pattern itemPattern = Pattern.compile("^[•\\-]?\\s*(.+?)\\s*\\((Gold|Silver)\\)\\s*[-–]\\s*([0-9.,]+)\\s*g\\s*$", Pattern.CASE_INSENSITIVE);

        for (String line : lines) {
            Matcher billHeaderMatcher = billHeaderPattern.matcher(line);
            if (billHeaderMatcher.find()) {
                int billId = parseIntSafe(billHeaderMatcher.group(1), -1);
                if (billId > 0) {
                    current = bills.computeIfAbsent(billId, BillRow::new);
                }
                continue;
            }

            if (current == null) {
                continue;
            }

            Matcher customerMatcher = customerPattern.matcher(line);
            if (customerMatcher.find()) {
                current.customerName = Objects.requireNonNull(customerMatcher.group(1)).trim();
                current.customerPhone = normalizePhone(customerMatcher.group(2));
                continue;
            }

            Matcher dateMatcher = datePattern.matcher(line);
            if (dateMatcher.find()) {
                String rawDate = dateMatcher.group(1);
                current.billDateRaw = rawDate != null ? rawDate.trim() : null;
                continue;
            }

            Matcher gstMatcher = gstPattern.matcher(line);
            if (gstMatcher.find()) {
                current.gstPercent = parseDoubleSafe(gstMatcher.group(1), 0.0);
                continue;
            }

            Matcher totalMatcher = totalPattern.matcher(line);
            if (totalMatcher.find()) {
                current.totalAmount = parseMoney(totalMatcher.group(1));
                continue;
            }

            Matcher itemMatcher = itemPattern.matcher(line);
            if (itemMatcher.find()) {
                String itemName = Objects.requireNonNull(itemMatcher.group(1)).trim();
                String itemType = capitalize(Objects.requireNonNull(itemMatcher.group(2)).trim());
                double weight = parseDoubleSafe(itemMatcher.group(3), 0.0);
                if (!itemName.isEmpty() && weight > 0) {
                    current.items.add(new BillItemRow(itemName, itemType, weight));
                }
            }
        }

        bills.values().removeIf(bill -> !isUsablePhone(bill.customerPhone));
        return bills;
    }

    private Map<Integer, BillRow> parseSummaryBillReport(String text) {
        Map<Integer, BillRow> bills = new HashMap<>();
        List<String> lines = nonEmptyLines(text);
        Pattern summaryPattern = Pattern.compile("^(\\d+)\\s+(.+?)\\s+(\\d{2}\\s+[A-Za-z]{3}\\s+\\d{4})\\s+(.+)$");

        for (String line : lines) {
            Matcher matcher = summaryPattern.matcher(line);
            if (!matcher.find()) {
                continue;
            }

            int billId = parseIntSafe(matcher.group(1), -1);
            if (billId <= 0) {
                continue;
            }

            BillRow bill = new BillRow(billId);
            bill.customerName = Objects.requireNonNull(matcher.group(2)).trim();
            bill.customerPhone = "";
            bill.billDateRaw = Objects.requireNonNull(matcher.group(3)).trim();
            bill.totalAmount = parseMoney(matcher.group(4));
            bills.put(billId, bill);
        }

        return bills;
    }

    private List<StockRow> parseStockReport(String text) {
        List<StockRow> rows = new ArrayList<>();
        List<String> lines = nonEmptyLines(text);
        Pattern rowPattern = Pattern.compile("^(\\d+)\\s+(.+?)\\s+([0-9]+(?:\\.[0-9]+)?)\\s+(Gold|Silver)\\s+(Sold|Available)$", Pattern.CASE_INSENSITIVE);

        for (String line : lines) {
            Matcher matcher = rowPattern.matcher(line);
            if (!matcher.find()) {
                continue;
            }

            int id = parseIntSafe(matcher.group(1), -1);
            if (id <= 0) {
                continue;
            }

            String name = Objects.requireNonNull(matcher.group(2)).trim();
            double weight = parseDoubleSafe(Objects.requireNonNull(matcher.group(3)), 0.0);
            String type = capitalize(Objects.requireNonNull(matcher.group(4)).trim());
            boolean sold = Objects.requireNonNull(matcher.group(5)).equalsIgnoreCase("Sold");
            rows.add(new StockRow(id, name, weight, type, sold));
        }

        return rows;
    }

    private List<CustomerRow> parseCustomerReport(String text) {
        List<CustomerRow> rows = new ArrayList<>();
        List<String> lines = nonEmptyLines(text);
        Pattern rowPattern = Pattern.compile("^(.*?)\\s+(\\+?\\d[\\d\\s-]{7,}\\d)\\s+(.*?)\\s+(₹?\\s*[0-9,]+(?:\\.[0-9]+)?)\\s+(.*)$");

        for (String line : lines) {
            Matcher matcher = rowPattern.matcher(line);
            if (!matcher.find()) {
                continue;
            }

            String name = Objects.requireNonNull(matcher.group(1)).trim();
            String phone = normalizePhone(Objects.requireNonNull(matcher.group(2)));
            String village = Objects.requireNonNull(matcher.group(3)).trim();
            double debt = parseMoney(Objects.requireNonNull(matcher.group(4)));

            if (!isUsablePhone(phone)) {
                continue;
            }

            rows.add(new CustomerRow(name, phone, village, debt));
        }

        return rows;
    }

    private String buildImportResultMessage(ImportResult result) {
        String base = getString(R.string.dashboard_restore_complete_fmt,
                result.stockCount, result.customerCount, result.billCount, result.billItemCount);
        return result.ignoredFiles > 0
                ? base + getString(R.string.dashboard_restore_ignored_fmt, result.ignoredFiles)
                : base;
    }

    private Integer consumeMatchingItemId(Map<String, List<Integer>> keyMap, Set<Integer> usedIds, BillItemRow item) {
        String key = buildItemKey(item.name, item.type, item.weight);
        List<Integer> candidateIds = keyMap.get(key);
        if (candidateIds == null || candidateIds.isEmpty()) {
            return null;
        }

        for (Integer id : candidateIds) {
            if (!usedIds.contains(id)) {
                usedIds.add(id);
                return id;
            }
        }
        return null;
    }

    private String buildItemKey(String name, String type, double weight) {
        String normalizedName = name == null ? "" : name.trim().toLowerCase(Locale.getDefault()).replaceAll("\\s+", " ");
        String normalizedType = type == null ? "" : type.trim().toLowerCase(Locale.getDefault());
        return normalizedName + "|" + normalizedType + "|" + String.format(Locale.US, "%.3f", weight);
    }

    private List<String> nonEmptyLines(String text) {
        List<String> lines = new ArrayList<>();
        if (text == null) {
            return lines;
        }
        String normalized = text.replace('\r', '\n');
        for (String line : normalized.split("\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                lines.add(trimmed);
            }
        }
        return lines;
    }

    private String normalizePhone(String phone) {
        if (phone == null) {
            return "";
        }
        return phone.replaceAll("[^0-9+]", "").trim();
    }

    private boolean isUsablePhone(String phone) {
        String normalized = normalizePhone(phone);
        return normalized.length() >= 10;
    }

    private String toDatabaseDate(String rawDate) {
        if (rawDate == null || rawDate.trim().isEmpty()) {
            return null;
        }

        List<SimpleDateFormat> inputFormats = new ArrayList<>();
        inputFormats.add(new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US));
        inputFormats.add(new SimpleDateFormat("dd MMM yyyy", Locale.US));
        inputFormats.add(new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()));
        inputFormats.add(new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()));

        SimpleDateFormat outputFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        for (SimpleDateFormat inputFormat : inputFormats) {
            try {
                Date parsed = inputFormat.parse(rawDate.trim());
                if (parsed != null) {
                    return outputFormat.format(parsed);
                }
            } catch (ParseException ignored) {
            }
        }
        return null;
    }

    private String capitalize(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String lower = value.toLowerCase(Locale.getDefault());
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private int parseIntSafe(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private double parseDoubleSafe(String value, double fallback) {
        try {
            return Double.parseDouble(value.replace(",", "").trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private double parseMoney(String value) {
        if (value == null) {
            return 0.0;
        }
        String cleaned = value.replace("₹", "")
                .replace("Rs.", "")
                .replace("Rs", "")
                .replace(",", "")
                .trim();
        return parseDoubleSafe(cleaned, 0.0);
    }

    private void loadTotalDebt() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = null;
        try {
            // Query sum of debt from customer table
            cursor = db.rawQuery("SELECT SUM(debt) FROM customer", null);
            if (cursor.moveToFirst()) {
                double totalDebt = cursor.getDouble(0);
                binding.tvTotalDebt.setText(currencyFormat.format(totalDebt));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error fetching debt", e);
            binding.tvTotalDebt.setText(R.string.toast_error_label);
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        importExecutor.shutdownNow();
    }

    private static class StockRow {
        final Integer id;
        final String name;
        final double weight;
        final String type;
        final boolean isSold;

        StockRow(Integer id, String name, double weight, String type, boolean isSold) {
            this.id = id;
            this.name = name;
            this.weight = weight;
            this.type = type;
            this.isSold = isSold;
        }
    }

    private static class CustomerRow {
        final String name;
        final String phone;
        final String village;
        final double debt;

        CustomerRow(String name, String phone, String village, double debt) {
            this.name = name;
            this.phone = phone;
            this.village = village;
            this.debt = debt;
        }
    }

    private static class BillItemRow {
        final String name;
        final String type;
        final double weight;

        BillItemRow(String name, String type, double weight) {
            this.name = name;
            this.type = type;
            this.weight = weight;
        }
    }

    private static class BillRow {
        final Integer billId;
        String customerName = "Unknown";
        String customerPhone = "";
        String billDateRaw = null;
        double totalAmount = 0.0;
        double gstPercent = 0.0;
        final List<BillItemRow> items = new ArrayList<>();

        BillRow(Integer billId) {
            this.billId = billId;
        }
    }

    private static class ImportBundle {
        final List<StockRow> stockItems = new ArrayList<>();
        final List<CustomerRow> customers = new ArrayList<>();
        final Map<Integer, BillRow> billsById = new HashMap<>();
        final Map<Integer, BillRow> summaryBillsById = new HashMap<>();
        int ignoredFiles = 0;
    }

    private static class ImportResult {
        int stockCount;
        int customerCount;
        int billCount;
        int billItemCount;
        int ignoredFiles;
    }
}