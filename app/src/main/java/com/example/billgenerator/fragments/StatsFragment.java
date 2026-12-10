package com.example.billgenerator.fragments;

import android.app.DatePickerDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.MainActivity;
import com.example.billgenerator.R;
import com.example.billgenerator.adapters.ExpenseAdapter;
import com.example.billgenerator.adapters.StatsChatAdapter;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.databinding.FragmentStatsBinding;
import com.example.billgenerator.models.Expense;
import com.example.billgenerator.models.StatsChatMessage;
import com.example.billgenerator.ui.StatsMarkerView;
import com.example.billgenerator.utils.CurrencyUtils;
import com.example.billgenerator.utils.StatsChatbotEngine;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.Legend;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.formatter.PercentFormatter;
import com.github.mikephil.charting.formatter.ValueFormatter;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class StatsFragment extends Fragment {

    private static final String TAG = "StatsFragment";

    private enum ReportMode {
        DAILY,
        MONTHLY,
        YEARLY,
        ALL_TIME
    }

    private enum ChartMetric {
        REVENUE,
        CASHFLOW,
        COUNT
    }

    private FragmentStatsBinding binding;
    private databaseSystem dbHelper;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private ReportMode currentMode = ReportMode.MONTHLY;
    private ChartMetric currentMetric = ChartMetric.REVENUE;
    private boolean useLineChart = false;
    private boolean privacyMode = false;
    private final Calendar selectedDate = Calendar.getInstance();

    private StatsSnapshot latestSnapshot;
    private StatsMarkerView barMarkerView;
    private StatsMarkerView lineMarkerView;
    private final List<StatsChatMessage> chatMessages = new ArrayList<>();
    private static final int MAX_CHAT_MESSAGES = 50;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentStatsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
        binding = null;
        barMarkerView = null;
        lineMarkerView = null;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        dbHelper = databaseSystem.getInstance(requireContext());
        barMarkerView = new StatsMarkerView(requireContext());
        lineMarkerView = new StatsMarkerView(requireContext());
        setupControls();
    }

    @Override
    public void onResume() {
        super.onResume();
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        privacyMode = sp.getBoolean("enable_privacy_mode", false);
        if (binding != null) {
            binding.statsHeaderBadge.setText(privacyMode ? R.string.stats_private_badge : R.string.stats_live_badge);
        }
        loadStatsAsync();
    }

    private void setupControls() {
        binding.statsPeriodToggle.check(R.id.stats_monthly_button);
        binding.statsPeriodToggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            if (checkedId == R.id.stats_daily_button) {
                currentMode = ReportMode.DAILY;
            } else if (checkedId == R.id.stats_yearly_button) {
                currentMode = ReportMode.YEARLY;
            } else if (checkedId == R.id.stats_all_time_button) {
                currentMode = ReportMode.ALL_TIME;
            } else {
                currentMode = ReportMode.MONTHLY;
            }
            loadStatsAsync();
        });

        binding.statsChartMetricGroup.check(R.id.stats_metric_revenue);
        binding.statsChartMetricGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            if (checkedId == R.id.stats_metric_cashflow) {
                currentMetric = ChartMetric.CASHFLOW;
            } else if (checkedId == R.id.stats_metric_count) {
                currentMetric = ChartMetric.COUNT;
            } else {
                currentMetric = ChartMetric.REVENUE;
            }
            if (latestSnapshot != null) {
                renderTrendChart(latestSnapshot);
            }
        });

        binding.statsChartTypeBtn.setOnClickListener(v -> {
            useLineChart = !useLineChart;
            binding.statsChartTypeBtn.setText(useLineChart ? R.string.stats_bar_view : R.string.stats_line_view);
            if (latestSnapshot != null) {
                renderTrendChart(latestSnapshot);
            }
        });

        binding.statsPrevPeriodBtn.setOnClickListener(v -> shiftPeriod(-1));
        binding.statsNextPeriodBtn.setOnClickListener(v -> shiftPeriod(1));
        binding.statsPickPeriodButton.setOnClickListener(v -> showPeriodPicker());
        binding.statsExportButton.setOnClickListener(v -> exportCurrentReportToCsv(false));
        binding.statsShareButton.setOnClickListener(v -> exportCurrentReportToCsv(true));
        binding.statsManageExpensesButton.setOnClickListener(v -> showExpenseManager());
        binding.statsQuickAddExpenseBtn.setOnClickListener(v -> showAddExpenseDialog(null));
        binding.statsAskAiFab.setOnClickListener(v -> openStatsChatbotDialog());
    }

    private void shiftPeriod(int delta) {
        if (currentMode == ReportMode.ALL_TIME) return;
        switch (currentMode) {
            case DAILY:
                selectedDate.add(Calendar.DAY_OF_MONTH, delta);
                break;
            case YEARLY:
                selectedDate.add(Calendar.YEAR, delta);
                break;
            case MONTHLY:
            default:
                selectedDate.add(Calendar.MONTH, delta);
                break;
        }
        loadStatsAsync();
    }

    private void loadStatsAsync() {
        if (binding == null) return;

        final ReportMode modeSnapshot = currentMode;
        final Calendar dateSnapshot = (Calendar) selectedDate.clone();

        binding.statsSelectedPeriodLabel.setText(getSelectedPeriodLabel(modeSnapshot, dateSnapshot));
        boolean allowStep = modeSnapshot != ReportMode.ALL_TIME;
        binding.statsPrevPeriodBtn.setEnabled(allowStep);
        binding.statsNextPeriodBtn.setEnabled(allowStep);
        binding.statsPickPeriodButton.setEnabled(allowStep);
        binding.statsPickPeriodButton.setText(getPickerButtonLabel(modeSnapshot));

        databaseSystem.databaseExecutor.execute(() -> {
            StatsSnapshot snapshot = computeSnapshot(modeSnapshot, dateSnapshot);
            mainHandler.post(() -> {
                if (!isAdded() || binding == null) return;
                latestSnapshot = snapshot;
                renderSnapshot(snapshot);
            });
        });
    }

    private StatsSnapshot computeSnapshot(ReportMode mode, Calendar date) {
        StatsSnapshot s = new StatsSnapshot();
        s.mode = mode;
        s.periodLabel = getSelectedPeriodLabel(mode, date);
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        String billWhere = getWhereClause("bill_date", mode);
        String[] billArgs = getWhereArgs(mode, date);

        String expWhere = getWhereClause("date", mode);
        String[] expArgs = getWhereArgs(mode, date);

        String purWhere = getWhereClause("purchase_date", mode);
        String[] purArgs = getWhereArgs(mode, date);

        // 1. Core Bill Metrics
        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*), " +
                        "IFNULL(SUM(total_amount), 0), " +
                        "IFNULL(SUM(CASE WHEN debt_amount <= 0 AND paid_amount <= 0 AND total_amount > 0 THEN total_amount ELSE paid_amount END), 0), " +
                        "IFNULL(SUM(debt_amount), 0), " +
                        "COUNT(DISTINCT customer_id), " +
                        "SUM(CASE WHEN UPPER(IFNULL(bill_type,'')) = 'GST' THEN 1 ELSE 0 END), " +
                        "IFNULL(SUM(CASE WHEN UPPER(IFNULL(bill_type,'')) = 'GST' THEN total_amount ELSE 0 END), 0), " +
                        "SUM(CASE WHEN UPPER(IFNULL(bill_type,'')) != 'GST' THEN 1 ELSE 0 END), " +
                        "IFNULL(SUM(CASE WHEN UPPER(IFNULL(bill_type,'')) != 'GST' THEN total_amount ELSE 0 END), 0) " +
                        "FROM bills WHERE " + billWhere, billArgs)) {
            if (c.moveToFirst()) {
                s.billCount = c.getInt(0);
                s.grossRevenue = c.getDouble(1);
                s.collectedAmount = c.getDouble(2);
                s.pendingDebt = c.getDouble(3);
                s.uniqueCustomers = c.getInt(4);
                s.gstCount = c.getInt(5);
                s.gstRevenue = c.getDouble(6);
                s.estimateCount = c.getInt(7);
                s.estimateRevenue = c.getDouble(8);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying core bill metrics", e);
        }

        // Repeat customers in this period (customers who have >1 total bills)
        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*) FROM (" +
                        "SELECT b.customer_id FROM bills b WHERE " + billWhere.replace("bill_date", "b.bill_date") +
                        " GROUP BY b.customer_id HAVING (SELECT COUNT(*) FROM bills b2 WHERE b2.customer_id = b.customer_id) > 1" +
                        ")", billArgs)) {
            if (c.moveToFirst()) {
                s.repeatCustomers = c.getInt(0);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying repeat customers", e);
        }

        // 2. Previous Period Comparison
        if (mode != ReportMode.ALL_TIME) {
            Calendar prevCal = (Calendar) date.clone();
            switch (mode) {
                case DAILY: prevCal.add(Calendar.DAY_OF_MONTH, -1); break;
                case YEARLY: prevCal.add(Calendar.YEAR, -1); break;
                case MONTHLY:
                default: prevCal.add(Calendar.MONTH, -1); break;
            }
            String[] prevArgs = getWhereArgs(mode, prevCal);
            try (Cursor c = db.rawQuery(
                    "SELECT COUNT(*), IFNULL(SUM(total_amount), 0) FROM bills WHERE " + billWhere, prevArgs)) {
                if (c.moveToFirst()) {
                    s.hasPreviousComparison = true;
                    s.prevBillCount = c.getInt(0);
                    s.prevRevenue = c.getDouble(1);
                }
            } catch (Exception e) {
                Log.e(TAG, "Error querying prev period", e);
            }
        }

        // 3. Expenses & Supplier Purchases
        try (Cursor c = db.rawQuery("SELECT IFNULL(SUM(amount), 0) FROM expenses WHERE " + expWhere, expArgs)) {
            if (c.moveToFirst()) s.expensesTotal = c.getDouble(0);
        } catch (Exception e) {
            Log.e(TAG, "Error querying expenses total", e);
        }

        try (Cursor c = db.rawQuery("SELECT IFNULL(SUM(total_amount), 0) FROM purchase_bills WHERE " + purWhere, purArgs)) {
            if (c.moveToFirst()) s.purchasesTotal = c.getDouble(0);
        } catch (Exception e) {
            Log.e(TAG, "Error querying purchases total", e);
        }

        // Expense categories
        try (Cursor c = db.rawQuery(
                "SELECT CASE WHEN TRIM(IFNULL(category,'')) = '' THEN 'General' ELSE category END AS cat, " +
                        "IFNULL(SUM(amount), 0) AS total " +
                        "FROM expenses WHERE " + expWhere + " GROUP BY cat ORDER BY total DESC LIMIT 5", expArgs)) {
            while (c.moveToNext()) {
                s.expenseCategories.add(new CategoryAmount(c.getString(0), c.getDouble(1)));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying expense categories", e);
        }

        // 4. Stock On-Hand Summary
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(type,'Other'), COUNT(*), IFNULL(SUM(weight), 0) FROM items WHERE is_sold = 0 GROUP BY type", null)) {
            while (c.moveToNext()) {
                String t = c.getString(0).toLowerCase(Locale.getDefault());
                int cnt = c.getInt(1);
                double wt = c.getDouble(2);
                s.stockTotalCount += cnt;
                if (t.contains("gold")) {
                    s.stockGoldWeight += wt;
                } else if (t.contains("silver")) {
                    s.stockSilverWeight += wt;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying stock", e);
        }

        // 5. Metal Sold Mix
        String billPrefixedWhere = billWhere.replace("bill_date", "b.bill_date");
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(i.type,'Other'), COUNT(*), IFNULL(SUM(i.weight), 0) " +
                        "FROM bill_items bi " +
                        "JOIN items i ON bi.item_id = i.id " +
                        "JOIN bills b ON bi.bill_id = b.id " +
                        "WHERE " + billPrefixedWhere + " GROUP BY i.type", billArgs)) {
            while (c.moveToNext()) {
                String t = c.getString(0).toLowerCase(Locale.getDefault());
                int cnt = c.getInt(1);
                double wt = c.getDouble(2);
                if (t.contains("gold")) {
                    s.soldGoldCount += cnt;
                    s.soldGoldWeight += wt;
                } else if (t.contains("silver")) {
                    s.soldSilverCount += cnt;
                    s.soldSilverWeight += wt;
                } else {
                    s.soldOtherCount += cnt;
                    s.soldOtherWeight += wt;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying sold metal mix", e);
        }

        // Old Metal Returns
        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*), IFNULL(SUM(r.return_weight), 0), IFNULL(SUM(r.return_deduct_amount), 0) " +
                        "FROM bill_return_items r JOIN bills b ON r.bill_id = b.id WHERE " + billPrefixedWhere, billArgs)) {
            if (c.moveToFirst()) {
                s.returnCount = c.getInt(0);
                s.returnWeight = c.getDouble(1);
                s.returnDeduct = c.getDouble(2);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying return items", e);
        }

        // 6. Payment Mode Split
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(payment_mode, 'Cash'), " +
                        "COUNT(*), " +
                        "IFNULL(SUM(CASE WHEN debt_amount <= 0 AND paid_amount <= 0 AND total_amount > 0 THEN total_amount ELSE paid_amount END), 0) " +
                        "FROM bills WHERE " + billWhere + " GROUP BY payment_mode", billArgs)) {
            while (c.moveToNext()) {
                String modeStr = c.getString(0).toLowerCase(Locale.getDefault());
                int cnt = c.getInt(1);
                double amt = c.getDouble(2);
                if (modeStr.contains("split")) {
                    s.splitPayCount += cnt;
                    s.splitPayAmount += amt;
                } else if (modeStr.contains("online") || modeStr.contains("upi")) {
                    s.onlinePayCount += cnt;
                    s.onlinePayAmount += amt;
                } else {
                    s.cashPayCount += cnt;
                    s.cashPayAmount += amt;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying payment mode split", e);
        }

        // 7. Top 5 Customers in Period
        try (Cursor c = db.rawQuery(
                "SELECT c.name, IFNULL(c.phone,''), IFNULL(c.village,''), COUNT(b.id) AS bills_cnt, " +
                        "IFNULL(SUM(b.total_amount), 0) AS spend, IFNULL(SUM(b.debt_amount), 0) AS period_debt " +
                        "FROM bills b JOIN customer c ON b.customer_id = c.id " +
                        "WHERE " + billPrefixedWhere + " " +
                        "GROUP BY c.id, c.name, c.phone, c.village " +
                        "ORDER BY spend DESC LIMIT 5", billArgs)) {
            while (c.moveToNext()) {
                s.topCustomers.add(new TopCustomer(
                        c.getString(0),
                        c.getString(1),
                        c.getString(2),
                        c.getInt(3),
                        c.getDouble(4),
                        c.getDouble(5)
                ));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying top customers", e);
        }

        // 8. Top 5 Sold Items in Period
        try (Cursor c = db.rawQuery(
                "SELECT i.name, IFNULL(i.type,'Other'), COUNT(*) AS qty, IFNULL(SUM(i.weight), 0) AS wt " +
                        "FROM bill_items bi JOIN items i ON bi.item_id = i.id JOIN bills b ON bi.bill_id = b.id " +
                        "WHERE " + billPrefixedWhere + " " +
                        "GROUP BY i.name, i.type ORDER BY wt DESC, qty DESC LIMIT 5", billArgs)) {
            while (c.moveToNext()) {
                s.topItems.add(new TopSoldItem(
                        c.getString(0),
                        c.getString(1),
                        c.getInt(2),
                        c.getDouble(3)
                ));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error querying top items", e);
        }

        // 9. Trend Buckets
        computeTrendBuckets(db, mode, date, s);

        return s;
    }

    private void computeTrendBuckets(SQLiteDatabase db, ReportMode mode, Calendar date, StatsSnapshot s) {
        Map<String, TrendPoint> map = new LinkedHashMap<>();

        if (mode == ReportMode.DAILY) {
            // 7-day context ending at selectedDate
            SimpleDateFormat keyFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            SimpleDateFormat lblFmt = new SimpleDateFormat("dd MMM", Locale.getDefault());
            Calendar start = (Calendar) date.clone();
            start.add(Calendar.DAY_OF_YEAR, -6);
            String startKey = keyFmt.format(start.getTime());
            String endKey = keyFmt.format(date.getTime());
            s.highlightKey = endKey;

            Calendar cursorCal = (Calendar) start.clone();
            for (int i = 0; i < 7; i++) {
                String k = keyFmt.format(cursorCal.getTime());
                map.put(k, new TrendPoint(k, lblFmt.format(cursorCal.getTime())));
                cursorCal.add(Calendar.DAY_OF_YEAR, 1);
            }

            fillTrendFromBills(db, "date(bill_date) AS k", "date(bill_date) BETWEEN date(?) AND date(?)", new String[]{startKey, endKey}, map);
            fillTrendFromExpenses(db, "date(date) AS k", "date(date) BETWEEN date(?) AND date(?)", new String[]{startKey, endKey}, map);

        } else if (mode == ReportMode.MONTHLY) {
            String monthKey = new SimpleDateFormat("yyyy-MM", Locale.US).format(date.getTime());
            int maxDay = date.getActualMaximum(Calendar.DAY_OF_MONTH);
            for (int d = 1; d <= maxDay; d++) {
                String k = String.format(Locale.US, "%s-%02d", monthKey, d);
                map.put(k, new TrendPoint(k, String.valueOf(d)));
            }

            fillTrendFromBills(db, "date(bill_date) AS k", "strftime('%Y-%m', bill_date) = ?", new String[]{monthKey}, map);
            fillTrendFromExpenses(db, "date(date) AS k", "strftime('%Y-%m', date) = ?", new String[]{monthKey}, map);

        } else if (mode == ReportMode.YEARLY) {
            String yearKey = new SimpleDateFormat("yyyy", Locale.US).format(date.getTime());
            SimpleDateFormat monthFmt = new SimpleDateFormat("MMM", Locale.getDefault());
            Calendar monthCal = Calendar.getInstance();
            for (int m = 1; m <= 12; m++) {
                String k = String.format(Locale.US, "%s-%02d", yearKey, m);
                monthCal.set(Calendar.MONTH, m - 1);
                monthCal.set(Calendar.DAY_OF_MONTH, 1);
                map.put(k, new TrendPoint(k, monthFmt.format(monthCal.getTime())));
            }

            fillTrendFromBills(db, "strftime('%Y-%m', bill_date) AS k", "strftime('%Y', bill_date) = ?", new String[]{yearKey}, map);
            fillTrendFromExpenses(db, "strftime('%Y-%m', date) AS k", "strftime('%Y', date) = ?", new String[]{yearKey}, map);

        } else {
            // ALL_TIME: Group by Month across all available bills (up to last 12 active months)
            List<String> keys = new ArrayList<>();
            try (Cursor c = db.rawQuery(
                    "SELECT DISTINCT strftime('%Y-%m', bill_date) AS k FROM bills WHERE bill_date IS NOT NULL ORDER BY k DESC LIMIT 12", null)) {
                while (c.moveToNext()) {
                    String k = c.getString(0);
                    if (k != null && !k.isEmpty()) keys.add(k);
                }
            } catch (Exception e) {
                Log.e(TAG, "Error querying all-time trend keys", e);
            }
            Collections.reverse(keys);
            SimpleDateFormat inFmt = new SimpleDateFormat("yyyy-MM", Locale.US);
            SimpleDateFormat outFmt = new SimpleDateFormat("MMM yy", Locale.getDefault());
            for (String k : keys) {
                String lbl = k;
                try {
                    Date parsed = inFmt.parse(k);
                    if (parsed != null) lbl = outFmt.format(parsed);
                } catch (Exception ignored) {}
                map.put(k, new TrendPoint(k, lbl));
            }
            if (!map.isEmpty()) {
                fillTrendFromBills(db, "strftime('%Y-%m', bill_date) AS k", "1=1", null, map);
                fillTrendFromExpenses(db, "strftime('%Y-%m', date) AS k", "1=1", null, map);
            }
        }

        s.trendPoints.addAll(map.values());
    }

    private void fillTrendFromBills(SQLiteDatabase db, String keyExpr, String where, String[] args, Map<String, TrendPoint> map) {
        String sql = "SELECT " + keyExpr + ", " +
                "IFNULL(SUM(total_amount), 0), " +
                "IFNULL(SUM(CASE WHEN debt_amount <= 0 AND paid_amount <= 0 AND total_amount > 0 THEN total_amount ELSE paid_amount END), 0), " +
                "COUNT(*) " +
                "FROM bills WHERE " + where + " GROUP BY k";
        try (Cursor c = db.rawQuery(sql, args)) {
            while (c.moveToNext()) {
                String k = c.getString(0);
                TrendPoint tp = map.get(k);
                if (tp != null) {
                    tp.revenue = c.getDouble(1);
                    tp.collected = c.getDouble(2);
                    tp.billCount = c.getInt(3);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error filling bill trend", e);
        }
    }

    private void fillTrendFromExpenses(SQLiteDatabase db, String keyExpr, String where, String[] args, Map<String, TrendPoint> map) {
        String sql = "SELECT " + keyExpr + ", IFNULL(SUM(amount), 0) FROM expenses WHERE " + where + " GROUP BY k";
        try (Cursor c = db.rawQuery(sql, args)) {
            while (c.moveToNext()) {
                String k = c.getString(0);
                TrendPoint tp = map.get(k);
                if (tp != null) {
                    tp.expenses = c.getDouble(1);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error filling expense trend", e);
        }
    }

    private void renderSnapshot(StatsSnapshot s) {
        // 1. KPI Cards
        binding.statsTotalRevenue.setText(formatMoney(s.grossRevenue));
        binding.statsRevenueSub.setText(getString(R.string.stats_collected_fmt, formatMoneyCompact(s.collectedAmount)));
        renderDeltaBadge(binding.statsRevenueDelta, s.grossRevenue, s.prevRevenue, s.hasPreviousComparison);

        double netCashflow = s.collectedAmount - s.expensesTotal - s.purchasesTotal;
        binding.statsNetProfit.setText(formatMoney(netCashflow));
        int profitColor = ContextCompat.getColor(requireContext(),
                netCashflow >= 0 ? R.color.status_success : R.color.status_error);
        binding.statsNetProfit.setTextColor(profitColor);
        double marginPct = s.grossRevenue > 0 ? (netCashflow / s.grossRevenue) * 100.0 : 0.0;
        binding.statsProfitMarginBadge.setText(String.format(Locale.getDefault(), "%.1f%%", marginPct));
        binding.statsProfitMarginBadge.setTextColor(profitColor);
        binding.statsProfitSub.setText(getString(R.string.stats_outflow_fmt, formatMoneyCompact(s.expensesTotal + s.purchasesTotal)));

        binding.statsTotalBills.setText(String.valueOf(s.billCount));
        binding.statsBillsSub.setText(getString(R.string.stats_bills_split_fmt, s.gstCount, s.estimateCount));
        renderDeltaBadge(binding.statsBillsDelta, s.billCount, s.prevBillCount, s.hasPreviousComparison);

        double collectionRate = s.grossRevenue > 0 ? Math.min(100.0, (s.collectedAmount / s.grossRevenue) * 100.0) : 0.0;
        binding.statsCollectionRateKpi.setText(String.format(Locale.getDefault(), "%.1f%%", collectionRate));
        binding.statsCollectionProgress.setProgress((int) Math.round(collectionRate));
        binding.statsPendingAmountKpi.setText(getString(R.string.stats_pending_fmt, formatMoneyCompact(s.pendingDebt)));

        binding.statsTotalCustomers.setText(String.valueOf(s.uniqueCustomers));
        double avgTicket = s.billCount > 0 ? s.grossRevenue / s.billCount : 0.0;
        binding.statsCustomersSub.setText(getString(R.string.stats_customers_sub_fmt, s.repeatCustomers, formatMoneyCompact(avgTicket)));

        binding.statsTotalStock.setText(String.valueOf(s.stockTotalCount));
        binding.statsStockWeightSub.setText(getString(R.string.stats_stock_weight_sub_fmt, s.stockGoldWeight, s.stockSilverWeight));

        // 2. Trend Chart
        renderTrendChart(s);

        // 3. Metal & Inventory Mix Pie
        renderMetalPieChart(s);

        // 4. Payment & Billing Split Pie
        renderPaymentSplit(s);

        // 5. Top Customers Leaderboard
        renderTopCustomers(s);

        // 6. Top Sold Items & Outflows
        renderTopItemsAndOutflows(s);
    }

    private void renderDeltaBadge(TextView badge, double current, double previous, boolean show) {
        if (!show) {
            badge.setText("");
            return;
        }
        if (previous <= 0.001) {
            if (current > 0.001) {
                badge.setText(R.string.badge_new_upper);
                badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_success));
            } else {
                badge.setText("0%");
                badge.setTextColor(resolveThemeColor(com.google.android.material.R.attr.colorOnSurfaceVariant));
            }
            return;
        }
        double pct = ((current - previous) / previous) * 100.0;
        String prefix = pct >= 0 ? "▲ +" : "▼ ";
        badge.setText(String.format(Locale.getDefault(), "%s%.1f%%", prefix, Math.abs(pct)));
        badge.setTextColor(ContextCompat.getColor(requireContext(),
                pct >= 0 ? R.color.status_success : R.color.status_error));
    }

    private void renderTrendChart(StatsSnapshot s) {
        binding.statsChartTitle.setText(getChartTitle(s.mode, currentMetric));

        List<TrendPoint> points = s.trendPoints;
        List<String> labels = new ArrayList<>();
        for (TrendPoint p : points) {
            labels.add(p.label);
        }

        int onSurfaceColor = resolveThemeColor(com.google.android.material.R.attr.colorOnSurface);
        int navyColor = ContextCompat.getColor(requireContext(), R.color.jewells_navy_light);
        int goldColor = ContextCompat.getColor(requireContext(), R.color.jewells_gold);
        int successColor = ContextCompat.getColor(requireContext(), R.color.status_success);
        int errorColor = ContextCompat.getColor(requireContext(), R.color.status_error);

        boolean isCurrency = currentMetric != ChartMetric.COUNT;

        // Peak & Average footer
        double sum = 0;
        double peakVal = -1;
        String peakLabel = "-";
        int nonZeroBuckets = 0;
        for (TrendPoint p : points) {
            double v;
            if (currentMetric == ChartMetric.CASHFLOW) v = p.collected;
            else if (currentMetric == ChartMetric.COUNT) v = p.billCount;
            else v = p.revenue;
            sum += v;
            if (v > 0) nonZeroBuckets++;
            if (v > peakVal) {
                peakVal = v;
                peakLabel = p.label;
            }
        }
        double avg = nonZeroBuckets > 0 ? sum / nonZeroBuckets : 0;
        if (points.isEmpty() || peakVal <= 0) {
            binding.statsChartPeakSummary.setText(R.string.stats_no_trend_activity);
        } else if (isCurrency) {
            binding.statsChartPeakSummary.setText(getString(R.string.stats_chart_peak_currency_fmt,
                    peakLabel, formatMoneyCompact(peakVal), formatMoneyCompact(avg)));
        } else {
            binding.statsChartPeakSummary.setText(getString(R.string.stats_chart_peak_count_fmt,
                    peakLabel, (int) Math.round(peakVal), avg));
        }

        if (useLineChart) {
            binding.statsMonthlyChart.setVisibility(View.GONE);
            binding.statsTrendLineChart.setVisibility(View.VISIBLE);
            configureAndBindLineChart(binding.statsTrendLineChart, points, labels, onSurfaceColor, navyColor, goldColor, successColor, errorColor, isCurrency);
        } else {
            binding.statsTrendLineChart.setVisibility(View.GONE);
            binding.statsMonthlyChart.setVisibility(View.VISIBLE);
            configureAndBindBarChart(binding.statsMonthlyChart, points, labels, s.highlightKey, onSurfaceColor, navyColor, goldColor, successColor, errorColor, isCurrency);
        }
    }

    private void configureAndBindBarChart(
            BarChart chart,
            List<TrendPoint> points,
            List<String> labels,
            String highlightKey,
            int onSurfaceColor,
            int navyColor,
            int goldColor,
            int successColor,
            int errorColor,
            boolean isCurrency
    ) {
        chart.clear();
        if (points.isEmpty()) {
            chart.setNoDataText(getString(R.string.stats_chart_no_data));
            chart.setNoDataTextColor(onSurfaceColor);
            chart.invalidate();
            return;
        }

        BarData barData;
        if (currentMetric == ChartMetric.CASHFLOW) {
            List<BarEntry> colEntries = new ArrayList<>();
            List<BarEntry> expEntries = new ArrayList<>();
            for (int i = 0; i < points.size(); i++) {
                colEntries.add(new BarEntry(i, (float) points.get(i).collected));
                expEntries.add(new BarEntry(i, (float) points.get(i).expenses));
            }
            BarDataSet dsCol = new BarDataSet(colEntries, getString(R.string.bill_hist_collected));
            dsCol.setColor(successColor);
            dsCol.setDrawValues(false);

            BarDataSet dsExp = new BarDataSet(expEntries, getString(R.string.stats_expenses));
            dsExp.setColor(errorColor);
            dsExp.setDrawValues(false);

            barData = new BarData(dsCol, dsExp);
            float groupSpace = 0.24f;
            float barSpace = 0.04f;
            float barWidth = 0.34f;
            barData.setBarWidth(barWidth);
            chart.setData(barData);
            chart.getXAxis().setCenterAxisLabels(true);
            chart.getXAxis().setAxisMinimum(0f);
            chart.getXAxis().setAxisMaximum((float) points.size());
            chart.groupBars(0f, groupSpace, barSpace);
            chart.getLegend().setEnabled(true);
            chart.getLegend().setTextColor(onSurfaceColor);
        } else {
            List<BarEntry> entries = new ArrayList<>();
            List<Integer> colors = new ArrayList<>();
            double maxVal = 0;
            for (TrendPoint p : points) {
                double val = currentMetric == ChartMetric.COUNT ? p.billCount : p.revenue;
                if (val > maxVal) maxVal = val;
            }
            for (int i = 0; i < points.size(); i++) {
                TrendPoint p = points.get(i);
                float val = (float) (currentMetric == ChartMetric.COUNT ? p.billCount : p.revenue);
                entries.add(new BarEntry(i, val));
                boolean isHighlight = (highlightKey != null && highlightKey.equals(p.key))
                        || (highlightKey == null && maxVal > 0 && Math.abs(val - maxVal) < 0.01);
                colors.add(isHighlight ? goldColor : navyColor);
            }
            BarDataSet dataSet = new BarDataSet(entries, currentMetric == ChartMetric.COUNT
                    ? getString(R.string.stats_metric_invoices)
                    : getString(R.string.stats_metric_revenue));
            dataSet.setColors(colors);
            dataSet.setDrawValues(points.size() <= 12);
            dataSet.setValueTextColor(onSurfaceColor);
            dataSet.setValueTextSize(9f);
            dataSet.setValueFormatter(new ValueFormatter() {
                @Override
                public String getFormattedValue(float value) {
                    if (value <= 0) return "";
                    return isCurrency ? formatAxisMoney(value) : String.valueOf(Math.round(value));
                }
            });
            barData = new BarData(dataSet);
            barData.setBarWidth(points.size() > 20 ? 0.65f : 0.55f);
            chart.getXAxis().setCenterAxisLabels(false);
            chart.getXAxis().resetAxisMinimum();
            chart.getXAxis().resetAxisMaximum();
            chart.setData(barData);
            chart.getLegend().setEnabled(false);
            chart.setFitBars(true);
        }

        styleCommonCartesianAxes(chart.getXAxis(), chart.getAxisLeft(), chart.getAxisRight(), labels, onSurfaceColor, isCurrency);
        chart.getDescription().setEnabled(false);
        barMarkerView.setChartContext(labels, isCurrency, privacyMode);
        barMarkerView.setChartView(chart);
        chart.setMarker(barMarkerView);
        chart.setExtraBottomOffset(6f);
        chart.animateY(750);
        chart.invalidate();
    }

    private void configureAndBindLineChart(
            LineChart chart,
            List<TrendPoint> points,
            List<String> labels,
            int onSurfaceColor,
            int navyColor,
            int goldColor,
            int successColor,
            int errorColor,
            boolean isCurrency
    ) {
        chart.clear();
        if (points.isEmpty()) {
            chart.setNoDataText(getString(R.string.stats_chart_no_data));
            chart.setNoDataTextColor(onSurfaceColor);
            chart.invalidate();
            return;
        }

        LineData lineData;
        if (currentMetric == ChartMetric.CASHFLOW) {
            List<Entry> colEntries = new ArrayList<>();
            List<Entry> expEntries = new ArrayList<>();
            for (int i = 0; i < points.size(); i++) {
                colEntries.add(new Entry(i, (float) points.get(i).collected));
                expEntries.add(new Entry(i, (float) points.get(i).expenses));
            }
            LineDataSet dsCol = buildLineDataSet(colEntries, getString(R.string.bill_hist_collected), successColor, true);
            LineDataSet dsExp = buildLineDataSet(expEntries, getString(R.string.stats_expenses), errorColor, false);
            lineData = new LineData(dsCol, dsExp);
            chart.getLegend().setEnabled(true);
            chart.getLegend().setTextColor(onSurfaceColor);
        } else {
            List<Entry> entries = new ArrayList<>();
            for (int i = 0; i < points.size(); i++) {
                float val = (float) (currentMetric == ChartMetric.COUNT ? points.get(i).billCount : points.get(i).revenue);
                entries.add(new Entry(i, val));
            }
            int lineColor = currentMetric == ChartMetric.COUNT ? goldColor : navyColor;
            LineDataSet ds = buildLineDataSet(entries, currentMetric == ChartMetric.COUNT
                    ? getString(R.string.stats_metric_invoices)
                    : getString(R.string.stats_metric_revenue), lineColor, true);
            lineData = new LineData(ds);
            chart.getLegend().setEnabled(false);
        }

        chart.setData(lineData);
        styleCommonCartesianAxes(chart.getXAxis(), chart.getAxisLeft(), chart.getAxisRight(), labels, onSurfaceColor, isCurrency);
        chart.getDescription().setEnabled(false);
        lineMarkerView.setChartContext(labels, isCurrency, privacyMode);
        lineMarkerView.setChartView(chart);
        chart.setMarker(lineMarkerView);
        chart.setExtraBottomOffset(6f);
        chart.animateX(700);
        chart.invalidate();
    }

    private LineDataSet buildLineDataSet(List<Entry> entries, String label, int color, boolean filled) {
        LineDataSet ds = new LineDataSet(entries, label);
        ds.setColor(color);
        ds.setCircleColor(color);
        ds.setLineWidth(2.4f);
        ds.setCircleRadius(3.5f);
        ds.setDrawCircleHole(false);
        ds.setMode(LineDataSet.Mode.CUBIC_BEZIER);
        ds.setDrawValues(false);
        ds.setDrawFilled(filled);
        if (filled) {
            ds.setFillColor(color);
            ds.setFillAlpha(38);
        }
        return ds;
    }

    private void styleCommonCartesianAxes(XAxis xAxis, YAxis leftAxis, YAxis rightAxis, List<String> labels, int textColor, boolean isCurrency) {
        rightAxis.setEnabled(false);

        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setValueFormatter(new IndexAxisValueFormatter(labels));
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);
        xAxis.setTextColor(textColor);
        xAxis.setTextSize(10f);
        if (labels.size() > 14) {
            xAxis.setLabelCount(7, false);
        } else {
            xAxis.setLabelCount(labels.size(), false);
        }

        leftAxis.setAxisMinimum(0f);
        leftAxis.setTextColor(textColor);
        leftAxis.setTextSize(10f);
        leftAxis.setGridColor(Color.argb(30, Color.red(textColor), Color.green(textColor), Color.blue(textColor)));
        leftAxis.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                if (privacyMode && isCurrency) return "₹•";
                return isCurrency ? formatAxisMoney(value) : String.valueOf(Math.round(value));
            }
        });
    }

    private void renderMetalPieChart(StatsSnapshot s) {
        int onSurfaceColor = resolveThemeColor(com.google.android.material.R.attr.colorOnSurface);
        PieChart chart = binding.statsMetalPieChart;
        chart.clear();

        int totalItems = s.soldGoldCount + s.soldSilverCount + s.soldOtherCount;
        double totalWeight = s.soldGoldWeight + s.soldSilverWeight + s.soldOtherWeight;

        binding.statsMetalMix.setText(getString(R.string.stats_metal_sold_mix_fmt,
                s.soldGoldCount, s.soldGoldWeight, s.soldSilverCount, s.soldSilverWeight, s.soldOtherCount));

        binding.statsReturnsSummary.setText(s.returnCount == 1
                ? getString(R.string.stats_returns_summary_one_fmt, s.returnCount, s.returnWeight, formatMoneyCompact(s.returnDeduct))
                : getString(R.string.stats_returns_summary_many_fmt, s.returnCount, s.returnWeight, formatMoneyCompact(s.returnDeduct)));

        if (totalItems == 0) {
            chart.setNoDataText(getString(R.string.stats_no_items_sold));
            chart.setNoDataTextColor(onSurfaceColor);
            chart.invalidate();
            return;
        }

        List<PieEntry> entries = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        if (s.soldGoldCount > 0) {
            entries.add(new PieEntry(s.soldGoldCount, getString(R.string.bill_gen_metal_gold)));
            colors.add(ContextCompat.getColor(requireContext(), R.color.jewells_gold));
        }
        if (s.soldSilverCount > 0) {
            entries.add(new PieEntry(s.soldSilverCount, getString(R.string.bill_gen_metal_silver)));
            colors.add(Color.parseColor("#94A3B8"));
        }
        if (s.soldOtherCount > 0) {
            entries.add(new PieEntry(s.soldOtherCount, getString(R.string.bill_gen_metal_other)));
            colors.add(ContextCompat.getColor(requireContext(), R.color.jewells_navy_light));
        }

        PieDataSet ds = new PieDataSet(entries, "");
        ds.setColors(colors);
        ds.setSliceSpace(3f);
        ds.setValueTextColor(Color.WHITE);
        ds.setValueTextSize(11f);

        PieData data = new PieData(ds);
        data.setValueFormatter(new PercentFormatter(chart));
        chart.setData(data);
        chart.setUsePercentValues(true);
        chart.setDrawHoleEnabled(true);
        chart.setHoleColor(Color.TRANSPARENT);
        chart.setHoleRadius(56f);
        chart.setTransparentCircleRadius(61f);
        chart.setCenterText(getString(R.string.stats_pie_center_sold_fmt, totalWeight));
        chart.setCenterTextColor(onSurfaceColor);
        chart.setCenterTextSize(13f);
        chart.setDrawEntryLabels(false);
        chart.getDescription().setEnabled(false);

        Legend legend = chart.getLegend();
        legend.setTextColor(onSurfaceColor);
        legend.setHorizontalAlignment(Legend.LegendHorizontalAlignment.CENTER);
        chart.animateY(700);
        chart.invalidate();
    }

    private void renderPaymentSplit(StatsSnapshot s) {
        int onSurfaceColor = resolveThemeColor(com.google.android.material.R.attr.colorOnSurface);
        PieChart chart = binding.statsPaymentPieChart;
        chart.clear();
        binding.statsPaymentBreakdownContainer.removeAllViews();

        binding.statsGstSummary.setText(getString(R.string.stats_gst_summary_fmt,
                s.gstCount, formatMoneyCompact(s.gstRevenue),
                s.estimateCount, formatMoneyCompact(s.estimateRevenue)));

        double totalVolume = s.cashPayAmount + s.onlinePayAmount + s.splitPayAmount + s.pendingDebt;
        if (totalVolume <= 0.001) {
            chart.setNoDataText(getString(R.string.stats_no_payment_data));
            chart.setNoDataTextColor(onSurfaceColor);
            chart.invalidate();
            return;
        }

        List<PieEntry> entries = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();

        int cashColor = ContextCompat.getColor(requireContext(), R.color.status_success);
        int onlineColor = ContextCompat.getColor(requireContext(), R.color.jewells_navy_light);
        int splitColor = ContextCompat.getColor(requireContext(), R.color.jewells_gold);
        int creditColor = ContextCompat.getColor(requireContext(), R.color.status_error);

        if (s.cashPayAmount > 0) {
            entries.add(new PieEntry((float) s.cashPayAmount, getString(R.string.label_cash)));
            colors.add(cashColor);
        }
        if (s.onlinePayAmount > 0) {
            entries.add(new PieEntry((float) s.onlinePayAmount, getString(R.string.label_online_upi)));
            colors.add(onlineColor);
        }
        if (s.splitPayAmount > 0) {
            entries.add(new PieEntry((float) s.splitPayAmount, getString(R.string.label_split)));
            colors.add(splitColor);
        }
        if (s.pendingDebt > 0) {
            entries.add(new PieEntry((float) s.pendingDebt, getString(R.string.label_credit_due)));
            colors.add(creditColor);
        }

        PieDataSet ds = new PieDataSet(entries, "");
        ds.setColors(colors);
        ds.setSliceSpace(3f);
        ds.setValueTextColor(Color.WHITE);
        ds.setValueTextSize(11f);

        PieData data = new PieData(ds);
        data.setValueFormatter(new PercentFormatter(chart));
        chart.setData(data);
        chart.setUsePercentValues(true);
        chart.setDrawHoleEnabled(true);
        chart.setHoleColor(Color.TRANSPARENT);
        chart.setHoleRadius(56f);
        chart.setCenterText(privacyMode ? "₹ ••••" : formatMoneyCompact(s.grossRevenue));
        chart.setCenterTextColor(onSurfaceColor);
        chart.setCenterTextSize(12f);
        chart.setDrawEntryLabels(false);
        chart.getDescription().setEnabled(false);

        Legend legend = chart.getLegend();
        legend.setTextColor(onSurfaceColor);
        legend.setHorizontalAlignment(Legend.LegendHorizontalAlignment.CENTER);
        chart.animateY(700);
        chart.invalidate();

        addProgressBreakdownRow(binding.statsPaymentBreakdownContainer, getString(R.string.stats_pay_cash_count_fmt, s.cashPayCount), s.cashPayAmount, totalVolume, cashColor);
        addProgressBreakdownRow(binding.statsPaymentBreakdownContainer, getString(R.string.stats_pay_online_count_fmt, s.onlinePayCount), s.onlinePayAmount, totalVolume, onlineColor);
        if (s.splitPayAmount > 0) {
            addProgressBreakdownRow(binding.statsPaymentBreakdownContainer, getString(R.string.stats_pay_split_count_fmt, s.splitPayCount), s.splitPayAmount, totalVolume, splitColor);
        }
        if (s.pendingDebt > 0) {
            addProgressBreakdownRow(binding.statsPaymentBreakdownContainer, getString(R.string.stats_pay_credit_pending), s.pendingDebt, totalVolume, creditColor);
        }
    }

    private void renderTopCustomers(StatsSnapshot s) {
        binding.statsTopCustomersContainer.removeAllViews();
        if (s.topCustomers.isEmpty()) {
            binding.statsTopCustomersEmpty.setVisibility(View.VISIBLE);
            return;
        }
        binding.statsTopCustomersEmpty.setVisibility(View.GONE);

        int goldColor = ContextCompat.getColor(requireContext(), R.color.jewells_gold);
        int navyColor = ContextCompat.getColor(requireContext(), R.color.jewells_navy_light);
        int errorColor = ContextCompat.getColor(requireContext(), R.color.status_error);
        int secondaryTextColor = resolveThemeColor(com.google.android.material.R.attr.colorOnSurfaceVariant);

        for (int i = 0; i < s.topCustomers.size(); i++) {
            TopCustomer tc = s.topCustomers.get(i);
            MaterialCardView rowCard = new MaterialCardView(requireContext());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            rowCard.setLayoutParams(lp);
            rowCard.setRadius(dp(12));
            rowCard.setCardElevation(0f);
            rowCard.setStrokeWidth(dp(1));
            rowCard.setStrokeColor(resolveThemeColor(com.google.android.material.R.attr.colorOutlineVariant));

            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));

            TextView rank = new TextView(requireContext());
            rank.setText(getString(R.string.stats_rank_fmt, i + 1));
            rank.setTextColor(i == 0 ? goldColor : navyColor);
            rank.setTextSize(14f);
            rank.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams rankLp = new LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.WRAP_CONTENT);
            rank.setLayoutParams(rankLp);

            LinearLayout info = new LinearLayout(requireContext());
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView nameView = new TextView(requireContext());
            nameView.setText(tc.name == null || tc.name.trim().isEmpty() ? getString(R.string.pdf_customer) : tc.name.trim());
            nameView.setTextSize(14f);
            nameView.setTypeface(null, Typeface.BOLD);

            String sub = tc.billCount == 1
                    ? getString(R.string.bill_hist_bill_count_one, tc.billCount)
                    : getString(R.string.bill_hist_bills_count_fmt, tc.billCount);
            if (tc.village != null && !tc.village.trim().isEmpty()) {
                sub += " • " + tc.village.trim();
            } else if (tc.phone != null && !tc.phone.trim().isEmpty()) {
                sub += " • " + tc.phone.trim();
            }
            TextView subView = new TextView(requireContext());
            subView.setText(sub);
            subView.setTextSize(11.5f);
            subView.setTextColor(secondaryTextColor);

            info.addView(nameView);
            info.addView(subView);

            LinearLayout amounts = new LinearLayout(requireContext());
            amounts.setOrientation(LinearLayout.VERTICAL);
            amounts.setGravity(Gravity.END);

            TextView spendView = new TextView(requireContext());
            spendView.setText(formatMoneyCompact(tc.totalSpend));
            spendView.setTextSize(13.5f);
            spendView.setTypeface(null, Typeface.BOLD);
            amounts.addView(spendView);

            if (tc.periodDebt > 0.01) {
                TextView debtView = new TextView(requireContext());
                debtView.setText(getString(R.string.stats_due_short_fmt, formatMoneyCompact(tc.periodDebt)));
                debtView.setTextSize(11f);
                debtView.setTextColor(errorColor);
                amounts.addView(debtView);
            }

            row.addView(rank);
            row.addView(info);
            row.addView(amounts);
            rowCard.addView(row);
            binding.statsTopCustomersContainer.addView(rowCard);
        }
    }

    private void renderTopItemsAndOutflows(StatsSnapshot s) {
        binding.statsTopItemsContainer.removeAllViews();
        if (s.topItems.isEmpty()) {
            binding.statsTopItemsEmpty.setVisibility(View.VISIBLE);
        } else {
            binding.statsTopItemsEmpty.setVisibility(View.GONE);
            double maxWeight = 0.0;
            for (TopSoldItem it : s.topItems) {
                if (it.totalWeight > maxWeight) maxWeight = it.totalWeight;
            }
            for (TopSoldItem it : s.topItems) {
                int color = it.type.toLowerCase(Locale.getDefault()).contains("gold")
                        ? ContextCompat.getColor(requireContext(), R.color.jewells_gold)
                        : ContextCompat.getColor(requireContext(), R.color.jewells_navy_light);
                String typeDisplay = it.type;
                if ("Gold".equalsIgnoreCase(typeDisplay)) typeDisplay = getString(R.string.bill_gen_metal_gold);
                else if ("Silver".equalsIgnoreCase(typeDisplay)) typeDisplay = getString(R.string.bill_gen_metal_silver);
                else if ("Other".equalsIgnoreCase(typeDisplay)) typeDisplay = getString(R.string.bill_gen_metal_other);
                String label = getString(R.string.stats_top_item_row_fmt, it.name, typeDisplay, it.count);
                String valueText = getString(R.string.stats_weight_g_compact_fmt, it.totalWeight);
                addProgressRowCustomLabel(binding.statsTopItemsContainer, label, valueText, it.totalWeight, Math.max(1.0, maxWeight), color);
            }
        }

        binding.statsExpensesSummary.setText(getString(R.string.stats_operating_expenses_fmt, formatMoney(s.expensesTotal)));
        binding.statsPurchasesSummary.setText(getString(R.string.stats_supplier_purchases_fmt, formatMoney(s.purchasesTotal)));

        binding.statsExpenseCategoriesContainer.removeAllViews();
        if (!s.expenseCategories.isEmpty()) {
            int errorColor = ContextCompat.getColor(requireContext(), R.color.status_error);
            double maxExp = Math.max(1.0, s.expensesTotal);
            for (CategoryAmount cat : s.expenseCategories) {
                addProgressBreakdownRow(binding.statsExpenseCategoriesContainer, cat.category, cat.amount, maxExp, errorColor);
            }
        }
    }

    private void addProgressBreakdownRow(LinearLayout container, String label, double amount, double total, int color) {
        addProgressRowCustomLabel(container, label, formatMoneyCompact(amount), amount, total, color);
    }

    private void addProgressRowCustomLabel(LinearLayout container, String label, String rightText, double value, double max, int color) {
        LinearLayout wrapper = new LinearLayout(requireContext());
        wrapper.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        wrapper.setLayoutParams(lp);

        LinearLayout header = new LinearLayout(requireContext());
        header.setOrientation(LinearLayout.HORIZONTAL);

        TextView tvLabel = new TextView(requireContext());
        tvLabel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tvLabel.setText(label);
        tvLabel.setTextSize(12.5f);

        TextView tvValue = new TextView(requireContext());
        tvValue.setText(rightText);
        tvValue.setTextSize(12.5f);
        tvValue.setTypeface(null, Typeface.BOLD);

        header.addView(tvLabel);
        header.addView(tvValue);

        LinearProgressIndicator bar = new LinearProgressIndicator(requireContext());
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = dp(4);
        bar.setLayoutParams(barLp);
        bar.setTrackCornerRadius(dp(4));
        bar.setTrackThickness(dp(5));
        bar.setIndicatorColor(color);
        bar.setMax(100);
        int pct = max > 0 ? (int) Math.min(100, Math.round((value / max) * 100.0)) : 0;
        bar.setProgress(pct);

        wrapper.addView(header);
        wrapper.addView(bar);
        container.addView(wrapper);
    }

    private void showExpenseManager() {
        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_expense_list, null);
        RecyclerView recyclerView = dialogView.findViewById(R.id.expense_recycler);
        MaterialButton btnAdd = dialogView.findViewById(R.id.btn_add_expense);

        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        List<Expense> expenses = loadExpensesFromDb();
        ExpenseAdapter adapter = new ExpenseAdapter(expenses, expense -> com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.stats_delete_expense_title)
                .setMessage(R.string.stats_delete_expense_msg)
                .setPositiveButton(R.string.action_delete, (d, w) -> {
                    dbHelper.moveExpenseToRecycleBin(expense.id);
                    Toast.makeText(getContext(), R.string.toast_moved_to_recycle_bin, Toast.LENGTH_SHORT).show();
                    refreshExpenseList(recyclerView);
                    loadStatsAsync();
                })
                .setNegativeButton(R.string.action_cancel, null)));
        recyclerView.setAdapter(adapter);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(dialogView)
                .setPositiveButton(R.string.action_close, null)
                .create();

        btnAdd.setOnClickListener(v -> showAddExpenseDialog(recyclerView));
        com.example.billgenerator.security.ScreenSecurityHelper.showSecureDialog(dialog);
    }

    private List<Expense> loadExpensesFromDb() {
        List<Expense> list = new ArrayList<>();
        try (Cursor cursor = dbHelper.fetchExpenses()) {
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    list.add(new Expense(
                            cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                            cursor.getString(cursor.getColumnIndexOrThrow("title")),
                            cursor.getDouble(cursor.getColumnIndexOrThrow("amount")),
                            cursor.getString(cursor.getColumnIndexOrThrow("category")),
                            cursor.getString(cursor.getColumnIndexOrThrow("date"))
                    ));
                }
            }
        }
        return list;
    }

    private void refreshExpenseList(@Nullable RecyclerView rv) {
        if (rv != null && rv.getAdapter() instanceof ExpenseAdapter) {
            ((ExpenseAdapter) rv.getAdapter()).updateData(loadExpensesFromDb());
        }
    }

    private void showAddExpenseDialog(@Nullable RecyclerView rv) {
        View addView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_add_expense, null);
        TextInputEditText etTitle = addView.findViewById(R.id.expense_title_input);
        TextInputEditText etAmount = addView.findViewById(R.id.expense_amount_input);
        TextInputEditText etCategory = addView.findViewById(R.id.expense_category_input);

        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setView(addView)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    String title = etTitle.getText() != null ? etTitle.getText().toString().trim() : "";
                    String amountStr = etAmount.getText() != null ? etAmount.getText().toString().trim() : "";
                    String category = etCategory.getText() != null ? etCategory.getText().toString().trim() : "";
                    if (category.isEmpty()) category = getString(R.string.stats_expense_general);

                    if (title.isEmpty() || amountStr.isEmpty()) {
                        Toast.makeText(getContext(), R.string.toast_expense_fields_required, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        double amount = Double.parseDouble(amountStr.replace(",", ""));
                        if (amount <= 0) {
                            Toast.makeText(getContext(), R.string.stats_toast_expense_amount_positive, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(selectedDate.getTime());
                        dbHelper.insertExpense(title, amount, category, date);
                        refreshExpenseList(rv);
                        loadStatsAsync();
                    } catch (NumberFormatException e) {
                        Toast.makeText(getContext(), R.string.stats_toast_expense_valid_amount, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void showPeriodPicker() {
        DatePickerDialog datePickerDialog = new DatePickerDialog(
                requireContext(),
                (view, year, month, dayOfMonth) -> {
                    selectedDate.set(Calendar.YEAR, year);
                    selectedDate.set(Calendar.MONTH, month);
                    selectedDate.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                    loadStatsAsync();
                },
                selectedDate.get(Calendar.YEAR),
                selectedDate.get(Calendar.MONTH),
                selectedDate.get(Calendar.DAY_OF_MONTH)
        );
        com.example.billgenerator.security.ScreenSecurityHelper.showSecureDialog(datePickerDialog);
    }

    private void exportCurrentReportToCsv(boolean shareAfterSave) {
        final ReportMode modeSnapshot = currentMode;
        final Calendar dateSnapshot = (Calendar) selectedDate.clone();

        databaseSystem.databaseExecutor.execute(() -> {
            try {
                StatsSnapshot s = latestSnapshot != null ? latestSnapshot : computeSnapshot(modeSnapshot, dateSnapshot);
                String csvContent = buildCsvReport(s, modeSnapshot, dateSnapshot);
                String safePeriod = s.periodLabel.replaceAll("[^a-zA-Z0-9_-]", "_");
                String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
                String fileName = "Analytics_" + safePeriod + "_" + timestamp + ".csv";

                File appDocDir = requireContext().getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                if (appDocDir == null) appDocDir = requireContext().getFilesDir();
                if (!appDocDir.exists() && !appDocDir.mkdirs()) {
                    Log.w(TAG, "Could not create directory: " + appDocDir.getAbsolutePath());
                }
                File localFile = new File(appDocDir, fileName);
                try (FileOutputStream fos = new FileOutputStream(localFile)) {
                    fos.write(csvContent.getBytes(StandardCharsets.UTF_8));
                }

                if (!shareAfterSave && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                    values.put(MediaStore.Downloads.MIME_TYPE, "text/csv");
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/BillGenerator");
                    Uri uri = requireContext().getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri != null) {
                        try (OutputStream os = requireContext().getContentResolver().openOutputStream(uri)) {
                            if (os != null) os.write(csvContent.getBytes(StandardCharsets.UTF_8));
                        }
                    }
                }

                mainHandler.post(() -> {
                    if (!isAdded() || getContext() == null) return;
                    if (shareAfterSave) {
                        Uri shareUri = FileProvider.getUriForFile(requireContext(), "com.example.billgenerator.provider", localFile);
                        Intent shareIntent = new Intent(Intent.ACTION_SEND);
                        shareIntent.setType("text/csv");
                        shareIntent.putExtra(Intent.EXTRA_STREAM, shareUri);
                        shareIntent.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.stats_share_subject_fmt, s.periodLabel));
                        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(shareIntent, getString(R.string.chooser_share_analytics_csv)));
                    } else {
                        String msg = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                                ? getString(R.string.stats_saved_downloads_fmt, fileName)
                                : getString(R.string.toast_saved_path_fmt, localFile.getAbsolutePath());
                        Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Failed exporting CSV", e);
                mainHandler.post(() -> {
                    if (isAdded() && getContext() != null) {
                        Toast.makeText(getContext(), getString(R.string.toast_export_failed_fmt, e.getMessage()), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private String buildCsvReport(StatsSnapshot s, ReportMode mode, Calendar date) {
        StringBuilder sb = new StringBuilder();
        sb.append("Jewells Manager - Business Analytics Report\n");
        sb.append("Period,").append(csvEscape(s.periodLabel)).append("\n");
        sb.append("Generated At,").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())).append("\n\n");

        sb.append("SUMMARY KPIs\n");
        sb.append("Metric,Value\n");
        sb.append("Total Invoices,").append(s.billCount).append("\n");
        sb.append("GST Bills,").append(s.gstCount).append("\n");
        sb.append("Estimate Bills,").append(s.estimateCount).append("\n");
        sb.append("Gross Revenue,").append(String.format(Locale.US, "%.2f", s.grossRevenue)).append("\n");
        sb.append("Collected Amount,").append(String.format(Locale.US, "%.2f", s.collectedAmount)).append("\n");
        sb.append("Pending Debt,").append(String.format(Locale.US, "%.2f", s.pendingDebt)).append("\n");
        sb.append("Operating Expenses,").append(String.format(Locale.US, "%.2f", s.expensesTotal)).append("\n");
        sb.append("Supplier Purchases,").append(String.format(Locale.US, "%.2f", s.purchasesTotal)).append("\n");
        sb.append("Net Cashflow,").append(String.format(Locale.US, "%.2f", s.collectedAmount - s.expensesTotal - s.purchasesTotal)).append("\n");
        sb.append("Unique Clients,").append(s.uniqueCustomers).append("\n");
        sb.append("Gold Sold (g),").append(String.format(Locale.US, "%.2f", s.soldGoldWeight)).append("\n");
        sb.append("Silver Sold (g),").append(String.format(Locale.US, "%.2f", s.soldSilverWeight)).append("\n\n");

        sb.append("TREND BREAKDOWN\n");
        sb.append("Label,Revenue,Collected,Expenses,Invoices\n");
        for (TrendPoint p : s.trendPoints) {
            sb.append(csvEscape(p.label)).append(",")
                    .append(String.format(Locale.US, "%.2f", p.revenue)).append(",")
                    .append(String.format(Locale.US, "%.2f", p.collected)).append(",")
                    .append(String.format(Locale.US, "%.2f", p.expenses)).append(",")
                    .append(p.billCount).append("\n");
        }
        sb.append("\n");

        sb.append("INVOICES IN PERIOD\n");
        sb.append("Bill ID,Date,Customer,Phone,Bill Type,Payment Mode,Total,Paid,Pending Debt\n");
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String where = getWhereClause("b.bill_date", mode);
        String[] args = getWhereArgs(mode, date);
        try (Cursor c = db.rawQuery(
                "SELECT b.id, b.bill_date, c.name, IFNULL(c.phone,''), IFNULL(b.bill_type,'Estimate'), " +
                        "IFNULL(b.payment_mode,'Cash'), b.total_amount, b.paid_amount, b.debt_amount " +
                        "FROM bills b JOIN customer c ON b.customer_id = c.id WHERE " + where + " ORDER BY b.id DESC", args)) {
            while (c.moveToNext()) {
                sb.append(c.getInt(0)).append(",")
                        .append(csvEscape(c.getString(1))).append(",")
                        .append(csvEscape(c.getString(2))).append(",")
                        .append(csvEscape(c.getString(3))).append(",")
                        .append(csvEscape(c.getString(4))).append(",")
                        .append(csvEscape(c.getString(5))).append(",")
                        .append(String.format(Locale.US, "%.2f", c.getDouble(6))).append(",")
                        .append(String.format(Locale.US, "%.2f", c.getDouble(7))).append(",")
                        .append(String.format(Locale.US, "%.2f", c.getDouble(8))).append("\n");
            }
        }
        return sb.toString();
    }

    private String csvEscape(String value) {
        if (value == null) return "";
        String escaped = value.replace("\"", "\"\"");
        if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) {
            return "\"" + escaped + "\"";
        }
        return escaped;
    }

    private String getWhereClause(String colName, ReportMode mode) {
        switch (mode) {
            case DAILY: return "date(" + colName + ") = date(?)";
            case YEARLY: return "strftime('%Y', " + colName + ") = ?";
            case ALL_TIME: return "1=1";
            case MONTHLY:
            default: return "strftime('%Y-%m', " + colName + ") = ?";
        }
    }

    private String[] getWhereArgs(ReportMode mode, Calendar date) {
        if (mode == ReportMode.ALL_TIME) return null;
        SimpleDateFormat sdf;
        switch (mode) {
            case DAILY:
                sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                break;
            case YEARLY:
                sdf = new SimpleDateFormat("yyyy", Locale.US);
                break;
            case MONTHLY:
            default:
                sdf = new SimpleDateFormat("yyyy-MM", Locale.US);
                break;
        }
        return new String[]{sdf.format(date.getTime())};
    }

    private String getSelectedPeriodLabel(ReportMode mode, Calendar date) {
        switch (mode) {
            case DAILY:
                return new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(date.getTime());
            case YEARLY:
                return new SimpleDateFormat("yyyy", Locale.getDefault()).format(date.getTime());
            case ALL_TIME:
                return getString(R.string.stats_period_all_time);
            case MONTHLY:
            default:
                return new SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(date.getTime());
        }
    }

    private String getPickerButtonLabel(ReportMode mode) {
        switch (mode) {
            case DAILY: return getString(R.string.stats_picker_date);
            case YEARLY: return getString(R.string.stats_picker_year);
            case ALL_TIME: return getString(R.string.stats_period_all_time);
            case MONTHLY:
            default: return getString(R.string.stats_picker_month);
        }
    }

    private String getChartTitle(ReportMode mode, ChartMetric metric) {
        String scope;
        switch (mode) {
            case DAILY: scope = getString(R.string.stats_scope_7day); break;
            case YEARLY: scope = getString(R.string.stats_scope_monthly); break;
            case ALL_TIME: scope = getString(R.string.stats_scope_all_time); break;
            case MONTHLY:
            default: scope = getString(R.string.stats_scope_daily); break;
        }
        switch (metric) {
            case CASHFLOW: return getString(R.string.stats_chart_title_cashflow_fmt, scope);
            case COUNT: return getString(R.string.stats_chart_title_count_fmt, scope);
            case REVENUE:
            default: return getString(R.string.stats_chart_title_revenue_fmt, scope);
        }
    }

    private String formatMoney(double amount) {
        if (privacyMode) return "₹ ••••";
        return CurrencyUtils.formatIndianCurrency(amount);
    }

    private String formatMoneyCompact(double amount) {
        if (privacyMode) return "₹ ••••";
        double abs = Math.abs(amount);
        String sign = amount < 0 ? "-" : "";
        if (abs >= 10000000) {
            return String.format(Locale.getDefault(), "%s₹%.2fCr", sign, abs / 10000000.0);
        } else if (abs >= 100000) {
            return String.format(Locale.getDefault(), "%s₹%.2fL", sign, abs / 100000.0);
        } else if (abs >= 10000) {
            return String.format(Locale.getDefault(), "%s₹%.1fK", sign, abs / 1000.0);
        }
        return CurrencyUtils.formatIndianCurrency(amount);
    }

    private String formatAxisMoney(float value) {
        float abs = Math.abs(value);
        if (abs >= 10000000f) {
            return String.format(Locale.getDefault(), "₹%.1fCr", value / 10000000f);
        } else if (abs >= 100000f) {
            return String.format(Locale.getDefault(), "₹%.1fL", value / 100000f);
        } else if (abs >= 1000f) {
            return String.format(Locale.getDefault(), "₹%.0fK", value / 1000f);
        }
        return String.format(Locale.getDefault(), "₹%.0f", value);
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

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static class StatsSnapshot {
        ReportMode mode;
        String periodLabel;
        String highlightKey;

        int billCount;
        int gstCount;
        int estimateCount;
        double gstRevenue;
        double estimateRevenue;

        double grossRevenue;
        double collectedAmount;
        double pendingDebt;

        int uniqueCustomers;
        int repeatCustomers;

        boolean hasPreviousComparison;
        int prevBillCount;
        double prevRevenue;

        double expensesTotal;
        double purchasesTotal;

        int stockTotalCount;
        double stockGoldWeight;
        double stockSilverWeight;

        int soldGoldCount;
        double soldGoldWeight;
        int soldSilverCount;
        double soldSilverWeight;
        int soldOtherCount;
        double soldOtherWeight;

        int returnCount;
        double returnWeight;
        double returnDeduct;

        int cashPayCount;
        double cashPayAmount;
        int onlinePayCount;
        double onlinePayAmount;
        int splitPayCount;
        double splitPayAmount;

        final List<TrendPoint> trendPoints = new ArrayList<>();
        final List<TopCustomer> topCustomers = new ArrayList<>();
        final List<TopSoldItem> topItems = new ArrayList<>();
        final List<CategoryAmount> expenseCategories = new ArrayList<>();
    }

    private static class TrendPoint {
        final String key;
        final String label;
        double revenue;
        double collected;
        double expenses;
        int billCount;

        TrendPoint(String key, String label) {
            this.key = key;
            this.label = label;
        }
    }

    private static class TopCustomer {
        final String name;
        final String phone;
        final String village;
        final int billCount;
        final double totalSpend;
        final double periodDebt;

        TopCustomer(String name, String phone, String village, int billCount, double totalSpend, double periodDebt) {
            this.name = name;
            this.phone = phone;
            this.village = village;
            this.billCount = billCount;
            this.totalSpend = totalSpend;
            this.periodDebt = periodDebt;
        }
    }

    private static class TopSoldItem {
        final String name;
        final String type;
        final int count;
        final double totalWeight;

        TopSoldItem(String name, String type, int count, double totalWeight) {
            this.name = name;
            this.type = type;
            this.count = count;
            this.totalWeight = totalWeight;
        }
    }

    private static class CategoryAmount {
        final String category;
        final double amount;

        CategoryAmount(String category, double amount) {
            this.category = category;
            this.amount = amount;
        }
    }

    private void openStatsChatbotDialog() {
        if (!isAdded() || getContext() == null) return;
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_stats_chatbot, null);
        RecyclerView recycler = dialogView.findViewById(R.id.stats_chat_recycler);
        TextInputEditText input = dialogView.findViewById(R.id.stats_chat_input);
        MaterialButton sendBtn = dialogView.findViewById(R.id.stats_chat_send_btn);
        MaterialButton closeBtn = dialogView.findViewById(R.id.stats_chat_close_btn);

        if (chatMessages.isEmpty()) {
            chatMessages.add(new StatsChatMessage(false, getString(R.string.stats_chat_welcome)));
        }

        final AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(dialogView)
                .create();
        com.example.billgenerator.security.ScreenSecurityHelper.secureDialog(requireContext(), dialog);

        LinearLayoutManager lm = new LinearLayoutManager(requireContext());
        lm.setStackFromEnd(true);
        recycler.setLayoutManager(lm);
        final StatsChatAdapter[] adapterHolder = new StatsChatAdapter[1];
        adapterHolder[0] = new StatsChatAdapter(chatMessages, actionType -> handleChatbotAction(actionType, dialog));
        recycler.setAdapter(adapterHolder[0]);
        if (!chatMessages.isEmpty()) {
            recycler.scrollToPosition(chatMessages.size() - 1);
        }

        closeBtn.setOnClickListener(v -> dialog.dismiss());

        View.OnClickListener sendAction = v -> {
            String query = input.getText() != null ? input.getText().toString().trim() : "";
            if (query.isEmpty()) return;
            input.setText("");
            submitChatbotQuery(query, recycler, adapterHolder[0]);
        };
        sendBtn.setOnClickListener(sendAction);
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendAction.onClick(v);
                return true;
            }
            return false;
        });

        bindChipPrompt(dialogView, R.id.stats_chat_chip_today, recycler, adapterHolder[0]);
        bindChipPrompt(dialogView, R.id.stats_chat_chip_udhar, recycler, adapterHolder[0]);
        bindChipPrompt(dialogView, R.id.stats_chat_chip_metals, recycler, adapterHolder[0]);
        bindChipPrompt(dialogView, R.id.stats_chat_chip_customers, recycler, adapterHolder[0]);
        bindChipPrompt(dialogView, R.id.stats_chat_chip_cashflow, recycler, adapterHolder[0]);
        bindChipPrompt(dialogView, R.id.stats_chat_chip_stock, recycler, adapterHolder[0]);
        bindChipPrompt(dialogView, R.id.stats_chat_chip_gst, recycler, adapterHolder[0]);

        dialog.show();
    }

    private void bindChipPrompt(View root, int chipId, RecyclerView recycler, StatsChatAdapter adapter) {
        Chip chip = root.findViewById(chipId);
        if (chip != null) {
            chip.setOnClickListener(v -> submitChatbotQuery(chip.getText().toString(), recycler, adapter));
        }
    }

    private void submitChatbotQuery(String query, RecyclerView recycler, StatsChatAdapter adapter) {
        if (query == null || query.trim().isEmpty()) return;
        appendChatMessage(new StatsChatMessage(true, query.trim()), recycler, adapter);

        final boolean privacySnapshot = privacyMode;
        final ReportMode modeSnapshot = currentMode;
        final Calendar dateSnapshot = (Calendar) selectedDate.clone();
        final String selectedLabelSnapshot = getSelectedPeriodLabel(modeSnapshot, dateSnapshot);

        databaseSystem.databaseExecutor.execute(() -> {
            StatsChatbotEngine.BotReply reply = StatsChatbotEngine.answer(
                    query,
                    buildSqliteStatsDataSource(modeSnapshot, dateSnapshot, selectedLabelSnapshot),
                    privacySnapshot
            );
            mainHandler.post(() -> {
                if (!isAdded()) return;
                String actionLabel = resolveActionLabel(reply.actionType);
                appendChatMessage(
                        new StatsChatMessage(false, reply.text, reply.actionType, actionLabel),
                        recycler,
                        adapter
                );
            });
        });
    }

    private void appendChatMessage(StatsChatMessage msg, RecyclerView recycler, StatsChatAdapter adapter) {
        while (chatMessages.size() >= MAX_CHAT_MESSAGES) {
            chatMessages.remove(0);
            adapter.notifyItemRemoved(0);
        }
        chatMessages.add(msg);
        int insertedPos = chatMessages.size() - 1;
        adapter.notifyItemInserted(insertedPos);
        recycler.smoothScrollToPosition(insertedPos);
    }

    private String resolveActionLabel(StatsChatbotEngine.ActionType actionType) {
        if (actionType == null || !isAdded()) return "";
        switch (actionType) {
            case OPEN_UDHAR:
                return getString(R.string.stats_chat_action_udhar);
            case OPEN_STOCK:
                return getString(R.string.stats_chat_action_stock);
            case OPEN_EXPENSES:
                return getString(R.string.stats_chat_action_expenses);
            case EXPORT_CSV:
                return getString(R.string.stats_chat_action_export);
            case NONE:
            default:
                return "";
        }
    }

    private void handleChatbotAction(StatsChatbotEngine.ActionType actionType, AlertDialog dialog) {
        if (actionType == null || !isAdded()) return;
        dialog.dismiss();
        switch (actionType) {
            case OPEN_UDHAR:
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).navigateToDestination(7);
                }
                break;
            case OPEN_STOCK:
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).navigateToDestination(4);
                }
                break;
            case OPEN_EXPENSES:
                showExpenseManager();
                break;
            case EXPORT_CSV:
                exportCurrentReportToCsv(false);
                break;
            case NONE:
            default:
                break;
        }
    }

    private StatsChatbotEngine.StatsDataSource buildSqliteStatsDataSource(
            ReportMode selectedMode, Calendar selectedCal, String selectedPeriodLabel) {
        return new StatsChatbotEngine.StatsDataSource() {
            @Override
            public StatsChatbotEngine.StatsPeriodSummary fetchPeriodSummary(StatsChatbotEngine.Timeframe timeframe) {
                return queryChatbotPeriodSummary(timeframe, selectedMode, selectedCal, selectedPeriodLabel);
            }

            @Override
            public StatsChatbotEngine.UdharSummary fetchUdharSummary() {
                StatsChatbotEngine.UdharSummary u = new StatsChatbotEngine.UdharSummary();
                SQLiteDatabase db = dbHelper.getReadableDatabase();
                try (Cursor c = db.rawQuery(
                        "SELECT COUNT(*), IFNULL(SUM(debt), 0) FROM customer WHERE debt > 0.01", null)) {
                    if (c.moveToFirst()) {
                        u.totalDebtors = c.getInt(0);
                        u.totalPendingDebt = c.getDouble(1);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Chatbot udhar summary failed", e);
                }
                try (Cursor c = db.rawQuery(
                        "SELECT IFNULL(name, ''), IFNULL(debt, 0) FROM customer WHERE debt > 0.01 ORDER BY debt DESC LIMIT 3", null)) {
                    while (c.moveToNext()) {
                        u.topDebtors.add(new StatsChatbotEngine.NameAmount(c.getString(0), 1, c.getDouble(1), 0));
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Chatbot top debtors failed", e);
                }
                return u;
            }

            @Override
            public StatsChatbotEngine.StockSummary fetchStockSummary() {
                StatsChatbotEngine.StockSummary s = new StatsChatbotEngine.StockSummary();
                SQLiteDatabase db = dbHelper.getReadableDatabase();
                try (Cursor c = db.rawQuery(
                        "SELECT IFNULL(type, 'Other'), COUNT(*), IFNULL(SUM(weight), 0) FROM items WHERE is_sold = 0 GROUP BY type", null)) {
                    while (c.moveToNext()) {
                        String t = c.getString(0).toLowerCase(Locale.US);
                        int cnt = c.getInt(1);
                        double wt = c.getDouble(2);
                        s.totalItems += cnt;
                        if (t.contains("gold")) {
                            s.goldWeight += wt;
                        } else if (t.contains("silver")) {
                            s.silverWeight += wt;
                        } else {
                            s.otherCount += cnt;
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Chatbot stock summary failed", e);
                }
                return s;
            }
        };
    }

    private StatsChatbotEngine.StatsPeriodSummary queryChatbotPeriodSummary(
            StatsChatbotEngine.Timeframe timeframe,
            ReportMode selectedMode,
            Calendar selectedCal,
            String selectedPeriodLabel) {

        StatsChatbotEngine.StatsPeriodSummary s = new StatsChatbotEngine.StatsPeriodSummary();
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        String billWhere;
        String[] billArgs = null;
        String expWhere;
        String[] expArgs = null;
        String purWhere;
        String[] purArgs = null;

        String prevBillWhere = null;
        String[] prevBillArgs = null;

        switch (timeframe) {
            case TODAY:
                s.periodLabel = "Today";
                billWhere = "date(bill_date) = date('now','localtime')";
                expWhere = "date(date) = date('now','localtime')";
                purWhere = "date(purchase_date) = date('now','localtime')";
                prevBillWhere = "date(bill_date) = date('now','localtime','-1 day')";
                break;
            case YESTERDAY:
                s.periodLabel = "Yesterday";
                billWhere = "date(bill_date) = date('now','localtime','-1 day')";
                expWhere = "date(date) = date('now','localtime','-1 day')";
                purWhere = "date(purchase_date) = date('now','localtime','-1 day')";
                prevBillWhere = "date(bill_date) = date('now','localtime','-2 day')";
                break;
            case THIS_WEEK:
                s.periodLabel = "Last 7 Days";
                billWhere = "date(bill_date) >= date('now','localtime','-6 days') AND date(bill_date) <= date('now','localtime')";
                expWhere = "date(date) >= date('now','localtime','-6 days') AND date(date) <= date('now','localtime')";
                purWhere = "date(purchase_date) >= date('now','localtime','-6 days') AND date(purchase_date) <= date('now','localtime')";
                prevBillWhere = "date(bill_date) >= date('now','localtime','-13 days') AND date(bill_date) <= date('now','localtime','-7 days')";
                break;
            case THIS_MONTH:
                s.periodLabel = "This Month";
                billWhere = "strftime('%Y-%m', bill_date) = strftime('%Y-%m', 'now', 'localtime')";
                expWhere = "strftime('%Y-%m', date) = strftime('%Y-%m', 'now', 'localtime')";
                purWhere = "strftime('%Y-%m', purchase_date) = strftime('%Y-%m', 'now', 'localtime')";
                prevBillWhere = "strftime('%Y-%m', bill_date) = strftime('%Y-%m', 'now', 'localtime', '-1 month')";
                break;
            case LAST_MONTH:
                s.periodLabel = "Last Month";
                billWhere = "strftime('%Y-%m', bill_date) = strftime('%Y-%m', 'now', 'localtime', '-1 month')";
                expWhere = "strftime('%Y-%m', date) = strftime('%Y-%m', 'now', 'localtime', '-1 month')";
                purWhere = "strftime('%Y-%m', purchase_date) = strftime('%Y-%m', 'now', 'localtime', '-1 month')";
                prevBillWhere = "strftime('%Y-%m', bill_date) = strftime('%Y-%m', 'now', 'localtime', '-2 month')";
                break;
            case THIS_YEAR:
                s.periodLabel = "This Year";
                billWhere = "strftime('%Y', bill_date) = strftime('%Y', 'now', 'localtime')";
                expWhere = "strftime('%Y', date) = strftime('%Y', 'now', 'localtime')";
                purWhere = "strftime('%Y', purchase_date) = strftime('%Y', 'now', 'localtime')";
                prevBillWhere = "strftime('%Y', bill_date) = strftime('%Y', 'now', 'localtime', '-1 year')";
                break;
            case ALL_TIME:
                s.periodLabel = "All Time";
                billWhere = "1=1";
                expWhere = "1=1";
                purWhere = "1=1";
                break;
            case SELECTED_PERIOD:
            default:
                s.periodLabel = selectedPeriodLabel;
                billWhere = getWhereClause("bill_date", selectedMode);
                billArgs = getWhereArgs(selectedMode, selectedCal);
                expWhere = getWhereClause("date", selectedMode);
                expArgs = getWhereArgs(selectedMode, selectedCal);
                purWhere = getWhereClause("purchase_date", selectedMode);
                purArgs = getWhereArgs(selectedMode, selectedCal);
                if (selectedMode != ReportMode.ALL_TIME) {
                    Calendar prevCal = (Calendar) selectedCal.clone();
                    if (selectedMode == ReportMode.DAILY) prevCal.add(Calendar.DAY_OF_MONTH, -1);
                    else if (selectedMode == ReportMode.YEARLY) prevCal.add(Calendar.YEAR, -1);
                    else prevCal.add(Calendar.MONTH, -1);
                    prevBillWhere = billWhere;
                    prevBillArgs = getWhereArgs(selectedMode, prevCal);
                }
                break;
        }

        // Core bill metrics
        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*), " +
                        "IFNULL(SUM(total_amount), 0), " +
                        "IFNULL(SUM(CASE WHEN debt_amount <= 0 AND paid_amount <= 0 AND total_amount > 0 THEN total_amount ELSE paid_amount END), 0), " +
                        "IFNULL(SUM(debt_amount), 0), " +
                        "COUNT(DISTINCT customer_id), " +
                        "SUM(CASE WHEN UPPER(IFNULL(bill_type,'')) = 'GST' THEN 1 ELSE 0 END), " +
                        "IFNULL(SUM(CASE WHEN UPPER(IFNULL(bill_type,'')) = 'GST' THEN total_amount ELSE 0 END), 0), " +
                        "SUM(CASE WHEN UPPER(IFNULL(bill_type,'')) != 'GST' THEN 1 ELSE 0 END), " +
                        "IFNULL(SUM(CASE WHEN UPPER(IFNULL(bill_type,'')) != 'GST' THEN total_amount ELSE 0 END), 0) " +
                        "FROM bills WHERE " + billWhere, billArgs)) {
            if (c.moveToFirst()) {
                s.billCount = c.getInt(0);
                s.grossRevenue = c.getDouble(1);
                s.collectedAmount = c.getDouble(2);
                s.pendingDebt = c.getDouble(3);
                s.uniqueCustomers = c.getInt(4);
                s.gstCount = c.getInt(5);
                s.gstRevenue = c.getDouble(6);
                s.estimateCount = c.getInt(7);
                s.estimateRevenue = c.getDouble(8);
            }
        } catch (Exception e) {
            Log.e(TAG, "Chatbot core bill query failed", e);
        }

        String billPrefixedWhere = billWhere.replace("bill_date", "b.bill_date");

        // Repeat customers
        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*) FROM (" +
                        "SELECT b.customer_id FROM bills b WHERE " + billPrefixedWhere +
                        " GROUP BY b.customer_id HAVING (SELECT COUNT(*) FROM bills b2 WHERE b2.customer_id = b.customer_id) > 1" +
                        ")", billArgs)) {
            if (c.moveToFirst()) s.repeatCustomers = c.getInt(0);
        } catch (Exception e) {
            Log.e(TAG, "Chatbot repeat customer query failed", e);
        }

        // Previous comparison
        if (prevBillWhere != null) {
            try (Cursor c = db.rawQuery(
                    "SELECT COUNT(*), IFNULL(SUM(total_amount), 0) FROM bills WHERE " + prevBillWhere, prevBillArgs)) {
                if (c.moveToFirst()) {
                    s.hasPrev = true;
                    s.prevBillCount = c.getInt(0);
                    s.prevRevenue = c.getDouble(1);
                }
            } catch (Exception e) {
                Log.e(TAG, "Chatbot prev comparison failed", e);
            }
        }

        // Metal sold mix
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(i.type,'Other'), COUNT(*), IFNULL(SUM(i.weight), 0) " +
                        "FROM bill_items bi JOIN items i ON bi.item_id = i.id JOIN bills b ON bi.bill_id = b.id " +
                        "WHERE " + billPrefixedWhere + " GROUP BY i.type", billArgs)) {
            while (c.moveToNext()) {
                String t = c.getString(0).toLowerCase(Locale.US);
                int cnt = c.getInt(1);
                double wt = c.getDouble(2);
                if (t.contains("gold")) {
                    s.soldGoldCount += cnt;
                    s.soldGoldWeight += wt;
                } else if (t.contains("silver")) {
                    s.soldSilverCount += cnt;
                    s.soldSilverWeight += wt;
                } else {
                    s.soldOtherCount += cnt;
                    s.soldOtherWeight += wt;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Chatbot metal mix failed", e);
        }

        // Old metal returns
        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*), IFNULL(SUM(r.return_weight), 0), IFNULL(SUM(r.return_deduct_amount), 0) " +
                        "FROM bill_return_items r JOIN bills b ON r.bill_id = b.id WHERE " + billPrefixedWhere, billArgs)) {
            if (c.moveToFirst()) {
                s.returnCount = c.getInt(0);
                s.returnWeight = c.getDouble(1);
                s.returnDeduct = c.getDouble(2);
            }
        } catch (Exception e) {
            Log.e(TAG, "Chatbot return query failed", e);
        }

        // Payment mode split
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(payment_mode, 'Cash'), COUNT(*), " +
                        "IFNULL(SUM(CASE WHEN debt_amount <= 0 AND paid_amount <= 0 AND total_amount > 0 THEN total_amount ELSE paid_amount END), 0) " +
                        "FROM bills WHERE " + billWhere + " GROUP BY payment_mode", billArgs)) {
            while (c.moveToNext()) {
                String m = c.getString(0).toLowerCase(Locale.US);
                int cnt = c.getInt(1);
                double amt = c.getDouble(2);
                if (m.contains("split")) {
                    s.splitCount += cnt;
                    s.splitAmount += amt;
                } else if (m.contains("online") || m.contains("upi")) {
                    s.onlineCount += cnt;
                    s.onlineAmount += amt;
                } else {
                    s.cashCount += cnt;
                    s.cashAmount += amt;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Chatbot payment split failed", e);
        }

        // Expenses & purchases
        try (Cursor c = db.rawQuery("SELECT IFNULL(SUM(amount), 0) FROM expenses WHERE " + expWhere, expArgs)) {
            if (c.moveToFirst()) s.expensesTotal = c.getDouble(0);
        } catch (Exception e) {
            Log.e(TAG, "Chatbot expenses failed", e);
        }
        try (Cursor c = db.rawQuery("SELECT IFNULL(SUM(total_amount), 0) FROM purchase_bills WHERE " + purWhere, purArgs)) {
            if (c.moveToFirst()) s.purchasesTotal = c.getDouble(0);
        } catch (Exception e) {
            Log.e(TAG, "Chatbot purchases failed", e);
        }

        // Top 3 expense categories
        try (Cursor c = db.rawQuery(
                "SELECT CASE WHEN TRIM(IFNULL(category,'')) = '' THEN 'General' ELSE category END AS cat, " +
                        "IFNULL(SUM(amount), 0) AS total " +
                        "FROM expenses WHERE " + expWhere + " GROUP BY cat ORDER BY total DESC LIMIT 3", expArgs)) {
            while (c.moveToNext()) {
                s.topExpenseCategories.add(new StatsChatbotEngine.NameAmount(c.getString(0), 1, c.getDouble(1), 0));
            }
        } catch (Exception e) {
            Log.e(TAG, "Chatbot expense categories failed", e);
        }

        // Top 5 customers
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(c.name, ''), COUNT(b.id) AS bills_cnt, IFNULL(SUM(b.total_amount), 0) AS spend, IFNULL(SUM(b.debt_amount), 0) AS period_debt " +
                        "FROM bills b JOIN customer c ON b.customer_id = c.id " +
                        "WHERE " + billPrefixedWhere + " " +
                        "GROUP BY c.id, c.name ORDER BY spend DESC LIMIT 5", billArgs)) {
            while (c.moveToNext()) {
                s.topCustomers.add(new StatsChatbotEngine.NameAmount(c.getString(0), c.getInt(1), c.getDouble(2), c.getDouble(3)));
            }
        } catch (Exception e) {
            Log.e(TAG, "Chatbot top customers failed", e);
        }

        // Top 5 items
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(i.name, ''), IFNULL(i.type, 'Other'), COUNT(*) AS qty, IFNULL(SUM(i.weight), 0) AS wt " +
                        "FROM bill_items bi JOIN items i ON bi.item_id = i.id JOIN bills b ON bi.bill_id = b.id " +
                        "WHERE " + billPrefixedWhere + " " +
                        "GROUP BY i.name, i.type ORDER BY wt DESC, qty DESC LIMIT 5", billArgs)) {
            while (c.moveToNext()) {
                s.topItems.add(new StatsChatbotEngine.NameWeight(c.getString(0), c.getString(1), c.getInt(2), c.getDouble(3)));
            }
        } catch (Exception e) {
            Log.e(TAG, "Chatbot top items failed", e);
        }

        return s;
    }
}
