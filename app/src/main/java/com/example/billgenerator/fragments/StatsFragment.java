package com.example.billgenerator.fragments;

import android.app.DatePickerDialog;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.R;
import com.example.billgenerator.adapters.ExpenseAdapter;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.databinding.FragmentStatsBinding;
import com.example.billgenerator.models.Expense;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class StatsFragment extends Fragment {

    private enum ReportMode {
        DAILY,
        MONTHLY,
        YEARLY
    }

    private FragmentStatsBinding binding;
    private databaseSystem dbHelper;

    private ReportMode currentMode = ReportMode.MONTHLY;
    private final Calendar selectedDate = Calendar.getInstance();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentStatsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        dbHelper = new databaseSystem(requireContext());

        setupControls();
    }

    @Override
    public void onResume() {
        super.onResume();
        loadStats();
    }

    private void setupControls() {
        binding.statsPeriodToggle.check(R.id.stats_monthly_button);
        binding.statsPeriodToggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) {
                return;
            }

            if (checkedId == R.id.stats_daily_button) {
                currentMode = ReportMode.DAILY;
            } else if (checkedId == R.id.stats_yearly_button) {
                currentMode = ReportMode.YEARLY;
            } else {
                currentMode = ReportMode.MONTHLY;
            }
            loadStats();
        });

        binding.statsPickPeriodButton.setOnClickListener(v -> showPeriodPicker());
        binding.statsExportButton.setOnClickListener(v -> exportCurrentReportToCsv());
        if (binding.statsManageExpensesButton != null) {
            binding.statsManageExpensesButton.setOnClickListener(v -> showExpenseManager());
        }
    }

    private void showExpenseManager() {
        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_expense_list, null);
        RecyclerView recyclerView = dialogView.findViewById(R.id.expense_recycler);
        MaterialButton btnAdd = dialogView.findViewById(R.id.btn_add_expense);

        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        List<Expense> expenses = loadExpensesFromDb();
        ExpenseAdapter adapter = new ExpenseAdapter(expenses, expense -> {
            new AlertDialog.Builder(getContext())
                    .setTitle("Delete Expense")
                    .setMessage("Are you sure you want to delete this expense?")
                    .setPositiveButton("Delete", (d, w) -> {
                        dbHelper.deleteExpense(expense.id);
                        refreshExpenseList(recyclerView);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });
        recyclerView.setAdapter(adapter);

        AlertDialog dialog = new AlertDialog.Builder(getContext())
                .setView(dialogView)
                .setPositiveButton("Close", null)
                .create();

        btnAdd.setOnClickListener(v -> showAddExpenseDialog(recyclerView));

        dialog.show();
    }

    private List<Expense> loadExpensesFromDb() {
        List<Expense> list = new ArrayList<>();
        Cursor cursor = dbHelper.fetchExpenses();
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
            cursor.close();
        }
        return list;
    }

    private void refreshExpenseList(RecyclerView rv) {
        if (rv.getAdapter() instanceof ExpenseAdapter) {
            ((ExpenseAdapter) rv.getAdapter()).updateData(loadExpensesFromDb());
        }
    }

    private void showAddExpenseDialog(RecyclerView rv) {
        View addView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_add_expense, null);
        TextInputEditText etTitle = addView.findViewById(R.id.expense_title_input);
        TextInputEditText etAmount = addView.findViewById(R.id.expense_amount_input);
        TextInputEditText etCategory = addView.findViewById(R.id.expense_category_input);

        new AlertDialog.Builder(getContext())
                .setView(addView)
                .setPositiveButton("Save", (d, w) -> {
                    String title = etTitle.getText().toString();
                    String amountStr = etAmount.getText().toString();
                    String category = etCategory.getText().toString();

                    if (!title.isEmpty() && !amountStr.isEmpty()) {
                        double amount = Double.parseDouble(amountStr);
                        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new java.util.Date());
                        dbHelper.insertExpense(title, amount, category, date);
                        refreshExpenseList(rv);
                        loadStats(); // Refresh revenue/stats to account for new expenses if needed
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void loadStats() {
        if (binding == null) return;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String where = getWhereClauseForMode();
        String[] args = getWhereArgsForMode();

        binding.statsTotalBills.setText(querySingleInt(db, "SELECT COUNT(*) FROM bills WHERE " + where, args));
        binding.statsTotalRevenue.setText("₹ " + querySingleDouble(db, "SELECT SUM(total_amount) FROM bills WHERE " + where, args));
        binding.statsTotalCustomers.setText(querySingleInt(db, "SELECT COUNT(DISTINCT customer_id) FROM bills WHERE " + where, args));
        binding.statsTotalStock.setText(querySingleInt(db, "SELECT COUNT(*) FROM items WHERE is_sold = 0", null));
        
        binding.statsSelectedPeriodLabel.setText("Selected: " + getSelectedPeriodLabel());
        binding.statsPickPeriodButton.setText(getPickerButtonLabel());
        binding.statsChartTitle.setText(getChartTitle());

        loadAdvancedInsights(db, where, args);
        setupTrendChart(db);
    }

    private void loadAdvancedInsights(SQLiteDatabase db, String where, String[] args) {
        // Detailed metrics
    }

    private String querySingleInt(SQLiteDatabase db, String query, String[] args) {
        Cursor cursor = db.rawQuery(query, args);
        String result = "0";
        if (cursor.moveToFirst()) {
            result = String.valueOf(cursor.getInt(0));
        }
        cursor.close();
        return result;
    }

    private String querySingleDouble(SQLiteDatabase db, String query, String[] args) {
        Cursor cursor = db.rawQuery(query, args);
        String result = "0.00";
        if (cursor.moveToFirst()) {
            result = String.format(Locale.getDefault(), "%.2f", cursor.getDouble(0));
        }
        cursor.close();
        return result;
    }

    private void setupTrendChart(SQLiteDatabase db) {
        // Chart setup logic
    }

    private void showPeriodPicker() {
        DatePickerDialog datePickerDialog = new DatePickerDialog(
                getContext(),
                (view, year, month, dayOfMonth) -> {
                    selectedDate.set(Calendar.YEAR, year);
                    selectedDate.set(Calendar.MONTH, month);
                    selectedDate.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                    loadStats();
                },
                selectedDate.get(Calendar.YEAR),
                selectedDate.get(Calendar.MONTH),
                selectedDate.get(Calendar.DAY_OF_MONTH)
        );
        datePickerDialog.show();
    }

    private String getWhereClauseForMode() {
        switch (currentMode) {
            case DAILY: return "date(bill_date) = date(?)";
            case YEARLY: return "strftime('%Y', bill_date) = ?";
            case MONTHLY:
            default: return "strftime('%Y-%m', bill_date) = ?";
        }
    }

    private String[] getWhereArgsForMode() {
        SimpleDateFormat sdf;
        switch (currentMode) {
            case DAILY:
                sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
                break;
            case YEARLY:
                sdf = new SimpleDateFormat("yyyy", Locale.getDefault());
                break;
            case MONTHLY:
            default:
                sdf = new SimpleDateFormat("yyyy-MM", Locale.getDefault());
                break;
        }
        return new String[]{sdf.format(selectedDate.getTime())};
    }

    private String getSelectedPeriodLabel() {
        SimpleDateFormat sdf;
        switch (currentMode) {
            case DAILY:
                sdf = new SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault());
                break;
            case YEARLY:
                sdf = new SimpleDateFormat("yyyy", Locale.getDefault());
                break;
            case MONTHLY:
            default:
                sdf = new SimpleDateFormat("MMMM yyyy", Locale.getDefault());
                break;
        }
        return sdf.format(selectedDate.getTime());
    }

    private String getPickerButtonLabel() {
        switch (currentMode) {
            case DAILY: return "Change Date";
            case YEARLY: return "Change Year";
            case MONTHLY:
            default: return "Change Month";
        }
    }

    private String getChartTitle() {
        return currentMode.name() + " Revenue Trend";
    }

    private void exportCurrentReportToCsv() {
        Toast.makeText(getContext(), "Exporting " + getSelectedPeriodLabel() + " report...", Toast.LENGTH_SHORT).show();
    }
}
