package com.example.billgenerator.fragments;

import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.R;
import com.example.billgenerator.adapters.DebtCustomerAdapter;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.databinding.FragmentDebtCustomersBinding;
import com.example.billgenerator.models.DebtCustomerItem;
import com.example.billgenerator.ui.UiAnimationHelper;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.Locale;
import java.text.SimpleDateFormat;
import java.util.Date;

public class DebtCustomersFragment extends Fragment {

    public static final String PREFS_NAME = "bill_generator_prefs";
    public static final String KEY_DEBT_WHATSAPP_TEMPLATE = "debt_whatsapp_template";

    private FragmentDebtCustomersBinding binding;
    private final ArrayList<DebtCustomerItem> allItems = new ArrayList<>();
    private final ArrayList<DebtCustomerItem> filteredItems = new ArrayList<>();
    private DebtCustomerAdapter adapter;
    private databaseSystem dbHelper;
    private String queryFilter = "";
    private int dueFilter = 0; // 0 all, 1 overdue, 2 today, 3 upcoming
    private int amountFilter = 0; // 0 all, 1 low, 2 medium, 3 high

    private String[] getDueFilterOptions() {
        return new String[]{
                getString(R.string.debt_due_all),
                getString(R.string.debt_due_overdue),
                getString(R.string.debt_due_today),
                getString(R.string.debt_due_upcoming)
        };
    }

    private String[] getAmountFilterOptions() {
        return new String[]{
                getString(R.string.debt_amount_all),
                getString(R.string.debt_amount_low),
                getString(R.string.debt_amount_medium),
                getString(R.string.debt_amount_high)
        };
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentDebtCustomersBinding.inflate(inflater, container, false);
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
        dbHelper = databaseSystem.getInstance(requireContext());

        adapter = new DebtCustomerAdapter(requireContext(), filteredItems, this::openDebtHistory);
        
        int sw = requireContext().getResources().getConfiguration().smallestScreenWidthDp;
        if (sw >= 600) {
            binding.debtCustomersRecycler.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        } else {
            binding.debtCustomersRecycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        }
        binding.debtCustomersRecycler.setAdapter(adapter);
        UiAnimationHelper.setupRecyclerViewAnimations(binding.debtCustomersRecycler);
        
        UiAnimationHelper.configureEmptyState(
                binding.debtCustomersEmpty.getRoot(),
                R.drawable.ic_empty_debt,
                getString(R.string.debt_empty_title),
                getString(R.string.debt_empty_msg),
                null,
                null
        );

        if (binding.debtCustomizeMessageButton != null) {
            binding.debtCustomizeMessageButton.setOnClickListener(v -> showTemplateCustomizationDialog());
        }

        if (binding.debtOpenFiltersButton != null) {
            binding.debtOpenFiltersButton.setOnClickListener(v -> showFilterDialog());
        }

        setupFilters();
        getChildFragmentManager().setFragmentResultListener(
                DebtHistoryDialogFragment.RESULT_KEY,
                getViewLifecycleOwner(),
                (requestKey, result) -> loadData()
        );
        loadData();
        updateFilterButtonLabel();
    }

    @Override
    public void onResume() {
        super.onResume();
        loadData();
    }

    private void loadData() {
        allItems.clear();
        Cursor cursor = null;
        try {
            cursor = dbHelper.fetchDebtCustomerDetails();
            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow("customer_id");
                int nameCol = cursor.getColumnIndexOrThrow("customer_name");
                int phoneCol = cursor.getColumnIndexOrThrow("customer_phone");
                int villageCol = cursor.getColumnIndexOrThrow("customer_village");
                int totalDebtCol = cursor.getColumnIndexOrThrow("customer_total_debt");
                int activeDebtCol = cursor.getColumnIndexOrThrow("active_bill_debt");
                int dueDateCol = cursor.getColumnIndexOrThrow("nearest_due_date");
                int lastBillCol = cursor.getColumnIndexOrThrow("last_bill_date");

                do {
                    double rowDebt = cursor.getDouble(totalDebtCol);
                    allItems.add(new DebtCustomerItem(
                            cursor.getInt(idCol),
                            cursor.getString(nameCol),
                            cursor.getString(phoneCol),
                            cursor.getString(villageCol),
                            rowDebt,
                            cursor.getDouble(activeDebtCol),
                            cursor.getString(dueDateCol),
                            cursor.getString(lastBillCol)
                    ));
                } while (cursor.moveToNext());
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }

        applyFilters();
    }

    private void setupFilters() {
        if (binding.debtSearchInput != null) {
            binding.debtSearchInput.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    queryFilter = s == null ? "" : s.toString().trim();
                    applyFilters();
                }

                @Override
                public void afterTextChanged(Editable s) {
                }
            });
        }
    }

    private void showFilterDialog() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        dialog.setContentView(R.layout.dialog_debt_filters);
        com.example.billgenerator.security.ScreenSecurityHelper.secureDialog(requireContext(), dialog);
        dialog.setOnShowListener(d -> {
            View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                sheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(sheet);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });

        AutoCompleteTextView dueDropdown = dialog.findViewById(R.id.dialog_debt_due_filter_dropdown);
        AutoCompleteTextView amountDropdown = dialog.findViewById(R.id.dialog_debt_amount_filter_dropdown);
        View resetBtn = dialog.findViewById(R.id.btn_debt_filter_reset);
        View cancelBtn = dialog.findViewById(R.id.btn_debt_filter_cancel);
        View applyBtn = dialog.findViewById(R.id.btn_debt_filter_apply);
        String[] dueOptions = getDueFilterOptions();
        String[] amountOptions = getAmountFilterOptions();

        if (dueDropdown != null) {
            ArrayAdapter<String> dueAdapter = new ArrayAdapter<>(
                    requireContext(),
                    android.R.layout.simple_list_item_1,
                    dueOptions
            );
            dueDropdown.setAdapter(dueAdapter);
            dueDropdown.setText(dueOptions[Math.max(0, Math.min(dueFilter, dueOptions.length - 1))], false);
        }

        if (amountDropdown != null) {
            ArrayAdapter<String> amountAdapter = new ArrayAdapter<>(
                    requireContext(),
                    android.R.layout.simple_list_item_1,
                    amountOptions
            );
            amountDropdown.setAdapter(amountAdapter);
            amountDropdown.setText(amountOptions[Math.max(0, Math.min(amountFilter, amountOptions.length - 1))], false);
        }

        if (cancelBtn != null) {
            cancelBtn.setOnClickListener(v -> dialog.dismiss());
        }
        if (resetBtn != null) {
            resetBtn.setOnClickListener(v -> {
                dueFilter = 0;
                amountFilter = 0;
                updateFilterButtonLabel();
                applyFilters();
                dialog.dismiss();
            });
        }
        if (applyBtn != null) {
            applyBtn.setOnClickListener(v -> {
                dueFilter = indexOfOption(dueDropdown != null && dueDropdown.getText() != null ? dueDropdown.getText().toString() : null, dueOptions);
                amountFilter = indexOfOption(amountDropdown != null && amountDropdown.getText() != null ? amountDropdown.getText().toString() : null, amountOptions);
                updateFilterButtonLabel();
                applyFilters();
                dialog.dismiss();
            });
        }

        dialog.show();
    }

    private int indexOfOption(String value, String[] options) {
        if (value == null) {
            return 0;
        }
        for (int i = 0; i < options.length; i++) {
            if (value.equalsIgnoreCase(options[i])) {
                return i;
            }
        }
        return 0;
    }

    private void updateFilterButtonLabel() {
        int activeCount = 0;
        if (dueFilter != 0) activeCount++;
        if (amountFilter != 0) activeCount++;
        
        if (binding.debtOpenFiltersButton instanceof TextView) {
            ((TextView) binding.debtOpenFiltersButton).setText(
                    activeCount == 0
                            ? getString(R.string.debt_btn_filter)
                            : getString(R.string.debt_filter_count_fmt, activeCount));
        }

        if (binding.debtActiveFiltersText != null) {
            String[] dueOptions = getDueFilterOptions();
            String[] amountOptions = getAmountFilterOptions();
            String due = dueOptions[dueFilter];
            String amount = amountOptions[amountFilter];
            if (dueFilter == 0 && amountFilter == 0) {
                binding.debtActiveFiltersText.setText(R.string.debt_no_filters);
            } else {
                binding.debtActiveFiltersText.setText(getString(R.string.debt_active_filters_fmt, due, amount));
            }
        }
    }

    private void applyFilters() {
        if (binding == null) return;
        filteredItems.clear();
        String search = queryFilter == null ? "" : queryFilter.toLowerCase(Locale.getDefault()).trim();
        String[] searchTokens = search.isEmpty() ? new String[0] : search.split("\\s+");
        String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());

        double filteredTotalDebt = 0.0;
        for (DebtCustomerItem item : allItems) {
            String name = item.name == null ? "" : item.name.toLowerCase(Locale.getDefault());
            String phone = item.phone == null ? "" : item.phone.toLowerCase(Locale.getDefault());
            String village = item.village == null ? "" : item.village.toLowerCase(Locale.getDefault());

            boolean matchesSearch = true;
            for (String token : searchTokens) {
                if (token.isEmpty()) continue;
                if (!name.contains(token) && !village.contains(token) && !phone.contains(token)) {
                    matchesSearch = false;
                    break;
                }
            }

            boolean matchesDue = matchesDueFilter(item.nearestDueDate, todayIso);
            boolean matchesAmount = matchesAmountFilter(item.totalDebt);

            if (matchesSearch && matchesDue && matchesAmount) {
                filteredItems.add(item);
                filteredTotalDebt += item.totalDebt;
            }
        }

        binding.debtCustomersSummary.setText(getString(
                R.string.debt_summary_of_fmt,
                filteredItems.size(),
                allItems.size(),
                filteredTotalDebt
        ));

        adapter.notifyDataSetChanged();
        if (!filteredItems.isEmpty()) {
            binding.debtCustomersRecycler.scheduleLayoutAnimation();
        }
        UiAnimationHelper.setVisible(binding.debtCustomersEmpty.getRoot(), filteredItems.isEmpty());
    }

    private boolean matchesDueFilter(String dueDate, String todayIso) {
        if (dueFilter == 0) return true;
        if (dueDate == null || dueDate.trim().isEmpty()) return false;
        
        String trimmed = dueDate.trim();
        if (dueFilter == 1) return trimmed.compareTo(todayIso) < 0; // Overdue
        if (dueFilter == 2) return trimmed.equals(todayIso); // Due Today
        return trimmed.compareTo(todayIso) > 0; // Upcoming
    }

    private boolean matchesAmountFilter(double amount) {
        double absoluteAmount = Math.abs(amount);
        if (amountFilter == 0) return true;
        if (amountFilter == 1) return absoluteAmount < 10000.0;
        if (amountFilter == 2) return absoluteAmount >= 10000.0 && absoluteAmount <= 50000.0;
        return absoluteAmount > 50000.0;
    }

    private void openDebtHistory(DebtCustomerItem item) {
        DebtHistoryDialogFragment dialog = DebtHistoryDialogFragment.newInstance(item.customerId, item.name);
        dialog.show(getChildFragmentManager(), "DebtHistoryDialogFragment");
    }

    private void showTemplateCustomizationDialog() {
        SharedPreferences prefs = requireContext().getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE);
        String defaultTemplate = getString(R.string.debt_whatsapp_default_template);
        String existingTemplate = prefs.getString(KEY_DEBT_WHATSAPP_TEMPLATE, defaultTemplate);

        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMinLines(4);
        input.setMaxLines(8);
        input.setText(existingTemplate);
        input.setSelection(input.getText().length());

        int padding = (int) (16 * requireContext().getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding, padding, padding);

        String hint = getString(R.string.debt_whatsapp_hint);
        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.debt_customize_msg_title)
                .setMessage(hint)
                .setView(input)
                .setNegativeButton(R.string.action_cancel, null)
                .setNeutralButton(R.string.action_reset, (dialog, which) -> {
                    prefs.edit().putString(KEY_DEBT_WHATSAPP_TEMPLATE, defaultTemplate).apply();
                    Toast.makeText(requireContext(), R.string.toast_template_reset, Toast.LENGTH_SHORT).show();
                })
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    String template = input.getText() == null ? "" : input.getText().toString().trim();
                    if (template.isEmpty()) {
                        template = defaultTemplate;
                    }
                    prefs.edit().putString(KEY_DEBT_WHATSAPP_TEMPLATE, template).apply();
                    Toast.makeText(requireContext(), R.string.toast_template_saved, Toast.LENGTH_SHORT).show();
                }));
    }
}
