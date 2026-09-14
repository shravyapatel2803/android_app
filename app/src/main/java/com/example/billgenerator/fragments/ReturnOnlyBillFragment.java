package com.example.billgenerator.fragments;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Filter;
import android.widget.Filterable;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.R;
import com.example.billgenerator.adapters.ReturnItemAdapter;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.models.ReturnItem;
import com.example.billgenerator.models.SelectedItem;
import com.example.billgenerator.ui.UiAnimationHelper;
import com.example.billgenerator.utils.CurrencyUtils;
import com.example.billgenerator.utils.PdfUtils;
import com.google.android.material.chip.Chip;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ReturnOnlyBillFragment extends Fragment {

    private AutoCompleteTextView nameEditText, phoneEditText;
    private TextInputEditText villageEditText;
    private RadioGroup returnItemTypeRadioGroup;
    private TextInputEditText returnItemWeightEditText, returnItemDeductAmountEditText;
    private RecyclerView returnItemsRecyclerView;
    private Button addReturnItemButton, generateReturnBillButton;
    private View returnItemsEmpty;
    private TextView customerLookupHint;
    private LinearLayout recentCustomersContainer;

    private databaseSystem dbHelper;
    private ArrayList<ReturnItem> returnItemsList = new ArrayList<>();
    private ReturnItemAdapter returnItemAdapter;
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
    private static final String TAG = "ReturnOnlyBillFragment";
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean applyingSuggestion = false;
    private final ArrayList<CustomerSuggestion> nameSuggestions = new ArrayList<>();
    private final ArrayList<CustomerSuggestion> phoneSuggestions = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_return_bill, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        dbHelper = new databaseSystem(requireContext());

        nameEditText = view.findViewById(R.id.return_name_editText);
        phoneEditText = view.findViewById(R.id.return_phone_editText);
        villageEditText = view.findViewById(R.id.return_village_editText);
        customerLookupHint = view.findViewById(R.id.return_customer_lookup_hint);
        recentCustomersContainer = view.findViewById(R.id.return_recent_customers_container);
        returnItemTypeRadioGroup = view.findViewById(R.id.return_only_item_type_radio_group);
        returnItemWeightEditText = view.findViewById(R.id.return_only_weight_editText);
        returnItemDeductAmountEditText = view.findViewById(R.id.return_only_deduct_amount_editText);
        returnItemsRecyclerView = view.findViewById(R.id.return_only_items_recycler_view);
        addReturnItemButton = view.findViewById(R.id.add_return_only_item_button);
        generateReturnBillButton = view.findViewById(R.id.generate_return_bill_button);
        returnItemsEmpty = view.findViewById(R.id.return_only_items_empty);

        setupReturnItemsRecyclerView();
        setupCustomerAutoFill();
        loadRecentCustomerChips();

        CurrencyUtils.setupAmountFormatter(returnItemDeductAmountEditText);

        generateReturnBillButton.setOnClickListener(v -> validateAndShowFinalizeDialog());
    }

    private void setupReturnItemsRecyclerView() {
        returnItemsRecyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        returnItemAdapter = new ReturnItemAdapter(returnItemsList, position -> {
            returnItemsList.remove(position);
            returnItemAdapter.notifyItemRemoved(position);
            updateEmptyState();
        });
        returnItemsRecyclerView.setAdapter(returnItemAdapter);
        UiAnimationHelper.setupRecyclerViewAnimations(returnItemsRecyclerView);
        
        UiAnimationHelper.configureEmptyState(
                returnItemsEmpty,
                R.drawable.ic_empty_items,
                "No return items",
                "Add items that customer is returning.",
                null, null
        );
        updateEmptyState();

        addReturnItemButton.setOnClickListener(v -> {
            int selectedId = returnItemTypeRadioGroup.getCheckedRadioButtonId();
            RadioButton radioButton = returnItemTypeRadioGroup.findViewById(selectedId);
            String type = radioButton != null ? radioButton.getText().toString() : "Unknown";
            String weightStr = returnItemWeightEditText.getText().toString();
            String deductStr = returnItemDeductAmountEditText.getText().toString();

            if (TextUtils.isEmpty(weightStr) || TextUtils.isEmpty(deductStr)) {
                Toast.makeText(requireContext(), "Please enter weight and amount", Toast.LENGTH_SHORT).show();
                return;
            }

            try {
                double weight = Double.parseDouble(weightStr.replace(",", ""));
                double deduct = Double.parseDouble(deductStr.replace(",", ""));
                returnItemsList.add(new ReturnItem(type, weight, deduct));
                returnItemAdapter.notifyItemInserted(returnItemsList.size() - 1);
                updateEmptyState();

                // Clear inputs
                returnItemWeightEditText.setText("");
                returnItemDeductAmountEditText.setText("");
            } catch (NumberFormatException e) {
                Toast.makeText(requireContext(), "Invalid number format", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateEmptyState() {
        UiAnimationHelper.setVisible(returnItemsEmpty, returnItemsList.isEmpty());
    }

    private void validateAndShowFinalizeDialog() {
        String name = nameEditText.getText().toString().trim();
        String phone = phoneEditText.getText().toString().trim();
        String village = villageEditText.getText().toString().trim();

        if (name.isEmpty() || phone.isEmpty() || village.isEmpty()) {
            Toast.makeText(getContext(), "Please fill customer details", Toast.LENGTH_SHORT).show();
            return;
        }
        if (returnItemsList.isEmpty()) {
            Toast.makeText(getContext(), "Please add at least one return item", Toast.LENGTH_SHORT).show();
            return;
        }

        showFinalizeBillDialog();
    }

    private void showFinalizeBillDialog() {
        final Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_finalize_bill);
        UiAnimationHelper.applyDialogAnimations(dialog);
        dialog.setCancelable(false);

        Window window = dialog.getWindow();
        if (window != null) { window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); }

        TextView totalTextView = dialog.findViewById(R.id.dialog_bill_total_textview);
        EditText amountPaidEditText = dialog.findViewById(R.id.dialog_amount_paid_editText);
        SwitchMaterial updateTotalSwitch = dialog.findViewById(R.id.dialog_update_total_switch);
        TextView debtTextView = dialog.findViewById(R.id.dialog_debt_textview);
        LinearLayout dueDateContainer = dialog.findViewById(R.id.dialog_due_date_container);
        TextView dueDateTextView = dialog.findViewById(R.id.dialog_due_date_text);
        Button pickDueDateButton = dialog.findViewById(R.id.dialog_pick_due_date_button);
        TextView pdcDateTextView = dialog.findViewById(R.id.dialog_pdc_date_text);
        Button pickPdcButton = dialog.findViewById(R.id.dialog_pick_pdc_button);
        View pdcContainer = dialog.findViewById(R.id.dialog_pdc_container);
        TextView finalTotalTextView = dialog.findViewById(R.id.dialog_final_total_textview);
        Button cancelButton = dialog.findViewById(R.id.dialog_cancel_button);
        Button saveButton = dialog.findViewById(R.id.dialog_save_button);

        // Hide update total switch as it doesn't make much sense for return-only bill
        if (updateTotalSwitch != null) updateTotalSwitch.setVisibility(View.GONE);
        if (dialog.findViewById(R.id.dialog_pdc_container) != null) {
            SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
            dialog.findViewById(R.id.dialog_pdc_container).setVisibility(sp.getBoolean("enable_pdc", true) ? View.VISIBLE : View.GONE);
        }

        double deduction = 0;
        for (ReturnItem item : returnItemsList) {
            deduction += item.getDeductAmount();
        }
        final double finalTotal = -deduction; // Negative total for returns

        totalTextView.setText(String.format("Return Credit: %s", currencyFormat.format(deduction)));
        CurrencyUtils.setupAmountFormatter(amountPaidEditText);

        final String[] selectedDueDateIso = {null};
        pickDueDateButton.setOnClickListener(v -> showDueDatePicker(selectedDueDateIso, dueDateTextView));

        final String[] selectedPdcDateIso = {null};
        if (pickPdcButton != null) {
            pickPdcButton.setOnClickListener(v -> showDueDatePicker(selectedPdcDateIso, pdcDateTextView));
        }

        amountPaidEditText.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                updateDialogDisplay(s.toString(), finalTotal, debtTextView, dueDateContainer);
            }
        });

        updateDialogDisplay("", finalTotal, debtTextView, dueDateContainer);

        cancelButton.setOnClickListener(v -> dialog.dismiss());

        saveButton.setOnClickListener(v -> {
            String amountPaidStr = amountPaidEditText.getText().toString().trim();
            double amountPaid = 0;
            if (!amountPaidStr.isEmpty()) {
                amountPaid = Double.parseDouble(amountPaidStr.replace(",", ""));
            }

            saveBillToDatabase(finalTotal, amountPaid, selectedDueDateIso[0], selectedPdcDateIso[0]);
            dialog.dismiss();
        });

        dialog.show();
    }

    private void updateDialogDisplay(String amountPaidStr, double finalTotal, TextView debtTextView, LinearLayout dueDateContainer) {
        try {
            double amountPaid = amountPaidStr.isEmpty() ? 0.0 : Double.parseDouble(amountPaidStr.replace(",", ""));
            double netChange = finalTotal - amountPaid;

            if (netChange < -0.001) {
                debtTextView.setText(String.format(Locale.getDefault(),
                        "Total Credit: %s will reduce old debt.", currencyFormat.format(Math.abs(netChange))));
                debtTextView.setVisibility(View.VISIBLE);
                dueDateContainer.setVisibility(View.GONE);
            } else if (netChange > 0.001) {
                // This case happens if amountPaid is negative, which we don't support in UI
                debtTextView.setVisibility(View.GONE);
                dueDateContainer.setVisibility(View.GONE);
            } else {
                debtTextView.setVisibility(View.GONE);
                dueDateContainer.setVisibility(View.GONE);
            }
        } catch (NumberFormatException e) {
            debtTextView.setVisibility(View.GONE);
            dueDateContainer.setVisibility(View.GONE);
        }
    }

    private void showDueDatePicker(String[] selectedDueDateIso, TextView dueDateTextView) {
        final Calendar now = Calendar.getInstance();
        DatePickerDialog pickerDialog = new DatePickerDialog(requireContext(), (view, year, month, dayOfMonth) -> {
            Calendar selected = Calendar.getInstance();
            selected.set(Calendar.YEAR, year);
            selected.set(Calendar.MONTH, month);
            selected.set(Calendar.DAY_OF_MONTH, dayOfMonth);
            SimpleDateFormat isoFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            SimpleDateFormat displayFormat = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
            selectedDueDateIso[0] = isoFormat.format(selected.getTime());
            dueDateTextView.setText("Due date: " + displayFormat.format(selected.getTime()));
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));
        pickerDialog.show();
    }

    private void saveBillToDatabase(double finalTotal, double amountPaid, String dueDate, String pdcDate) {
        String name = nameEditText.getText().toString().trim();
        String phone = phoneEditText.getText().toString().trim();
        String village = villageEditText.getText().toString().trim();

        databaseSystem.databaseExecutor.execute(() -> {
            try {
                long customerId = dbHelper.insertOrGetCustomer(name, phone, village);
                if (customerId == -1) return;

                double netDebtChange = finalTotal - amountPaid;
                dbHelper.updateCustomerDebt(customerId, netDebtChange);

                long billId = dbHelper.insertBill(null, customerId, 0.0, 0.0, finalTotal, 0.0, "Cash", "Return Only Bill", new ArrayList<SelectedItem>(), returnItemsList, dueDate, 0.0, finalTotal, amountPaid, pdcDate, "Estimate");

                if (billId != -1) {
                    double resultingBalance = dbHelper.getCustomerDebt(customerId);
                    dbHelper.insertDebtUpdate(customerId, billId, netDebtChange, resultingBalance, finalTotal, amountPaid, dueDate, "Credit from returns");

                    mainHandler.post(() -> {
                        Toast.makeText(getContext(), "Return Bill Generated!", Toast.LENGTH_SHORT).show();
                        autoShareBillViaWhatsApp((int) billId, phone);
                        clearForm();
                    });
                }
            } catch (Exception e) {
                Log.e(TAG, "Error saving return bill", e);
            }
        });
    }

    private void clearForm() {
        nameEditText.setText("");
        phoneEditText.setText("");
        villageEditText.setText("");
        returnItemsList.clear();
        returnItemAdapter.notifyDataSetChanged();
        updateEmptyState();
        loadRecentCustomerChips();
    }

    private void autoShareBillViaWhatsApp(int billId, String phoneNumber) {
        try {
            File pdfFile = PdfUtils.generateBillPdf(requireContext(), billId);
            Uri pdfUri = androidx.core.content.FileProvider.getUriForFile(requireContext(), "com.example.billgenerator.provider", pdfFile);

            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("application/pdf");
            shareIntent.putExtra(Intent.EXTRA_STREAM, pdfUri);
            shareIntent.putExtra(Intent.EXTRA_TEXT, "Return Bill Attached.");
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            String digits = phoneNumber.replaceAll("[^0-9]", "");
            if (digits.length() == 10) digits = "91" + digits;

            if (!digits.isEmpty()) {
                shareIntent.setPackage("com.whatsapp");
                shareIntent.putExtra("jid", digits + "@s.whatsapp.net");
            }
            startActivity(Intent.createChooser(shareIntent, "Send via WhatsApp"));
        } catch (Exception e) {
            Log.e(TAG, "Error auto-sharing", e);
        }
    }

    // Reuse CustomerSuggestion and helper methods from GenerateBillFragment
    private static class CustomerSuggestion {
        final int id;
        final String name;
        final String phone;
        final String village;
        final double debt;
        CustomerSuggestion(int id, String name, String phone, String village, double debt) {
            this.id = id; this.name = name; this.phone = phone; this.village = village; this.debt = debt;
        }
    }

    private void setupCustomerAutoFill() {
        nameEditText.setOnItemClickListener((parent, view1, position, id) -> {
            CustomerSuggestion suggestion = (CustomerSuggestion) parent.getItemAtPosition(position);
            if (suggestion != null) applyCustomerSuggestion(suggestion);
        });
        phoneEditText.setOnItemClickListener((parent, view1, position, id) -> {
            CustomerSuggestion suggestion = (CustomerSuggestion) parent.getItemAtPosition(position);
            if (suggestion != null) applyCustomerSuggestion(suggestion);
        });

        nameEditText.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (!applyingSuggestion) loadNameSuggestions(s.toString().trim());
            }
        });
        phoneEditText.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (!applyingSuggestion) loadPhoneSuggestions(s.toString().trim());
            }
        });
    }

    private void applyCustomerSuggestion(CustomerSuggestion suggestion) {
        applyingSuggestion = true;
        nameEditText.setText(suggestion.name, false);
        phoneEditText.setText(suggestion.phone, false);
        villageEditText.setText(suggestion.village);
        applyingSuggestion = false;
        updateCustomerLookupHint(suggestion.debt, true);
    }

    private void updateCustomerLookupHint(double debtAmount, boolean existingCustomer) {
        if (customerLookupHint == null) return;
        if (!existingCustomer) {
            customerLookupHint.setText("New customer.");
            customerLookupHint.setTextColor(Color.WHITE);
            customerLookupHint.setVisibility(View.VISIBLE);
            return;
        }
        customerLookupHint.setText(String.format(Locale.getDefault(), "Debt: %s", currencyFormat.format(debtAmount)));
        customerLookupHint.setTextColor(Color.WHITE);
        customerLookupHint.setVisibility(View.VISIBLE);
    }

    private void loadRecentCustomerChips() {
        if (recentCustomersContainer == null) return;
        recentCustomersContainer.removeAllViews();
        databaseSystem.databaseExecutor.execute(() -> {
            Cursor cursor = dbHelper.fetchRecentCustomers(8);
            ArrayList<CustomerSuggestion> suggestions = new ArrayList<>();
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    suggestions.add(new CustomerSuggestion(
                            cursor.getInt(cursor.getColumnIndexOrThrow("customer_id")),
                            cursor.getString(cursor.getColumnIndexOrThrow("name")),
                            cursor.getString(cursor.getColumnIndexOrThrow("phone")),
                            cursor.getString(cursor.getColumnIndexOrThrow("village")),
                            cursor.getDouble(cursor.getColumnIndexOrThrow("debt"))
                    ));
                }
                cursor.close();
            }
            mainHandler.post(() -> {
                for (CustomerSuggestion suggestion : suggestions) {
                    Chip chip = new Chip(requireContext());
                    chip.setText(suggestion.name);
                    chip.setOnClickListener(v -> applyCustomerSuggestion(suggestion));
                    recentCustomersContainer.addView(chip);
                }
                recentCustomersContainer.setVisibility(suggestions.isEmpty() ? View.GONE : View.VISIBLE);
            });
        });
    }

    private void loadNameSuggestions(String query) {
        if (query.length() < 1) return;
        databaseSystem.databaseExecutor.execute(() -> {
            Cursor cursor = dbHelper.searchCustomersByName(query, 8);
            ArrayList<CustomerSuggestion> suggestions = new ArrayList<>();
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    suggestions.add(new CustomerSuggestion(
                            cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                            cursor.getString(cursor.getColumnIndexOrThrow("name")),
                            cursor.getString(cursor.getColumnIndexOrThrow("phone")),
                            cursor.getString(cursor.getColumnIndexOrThrow("village")),
                            cursor.getDouble(cursor.getColumnIndexOrThrow("debt"))
                    ));
                }
                cursor.close();
            }
            mainHandler.post(() -> {
                if (!suggestions.isEmpty()) {
                    MultiCustomerAdapter adapter = new MultiCustomerAdapter(requireContext(), suggestions, true);
                    nameEditText.setAdapter(adapter);
                    nameEditText.showDropDown();
                }
            });
        });
    }

    private void loadPhoneSuggestions(String query) {
        if (query.length() < 3) return;
        databaseSystem.databaseExecutor.execute(() -> {
            Cursor cursor = dbHelper.searchCustomersByPhone(query, 8);
            ArrayList<CustomerSuggestion> suggestions = new ArrayList<>();
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    suggestions.add(new CustomerSuggestion(
                            cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                            cursor.getString(cursor.getColumnIndexOrThrow("name")),
                            cursor.getString(cursor.getColumnIndexOrThrow("phone")),
                            cursor.getString(cursor.getColumnIndexOrThrow("village")),
                            cursor.getDouble(cursor.getColumnIndexOrThrow("debt"))
                    ));
                }
                cursor.close();
            }
            mainHandler.post(() -> {
                if (!suggestions.isEmpty()) {
                    MultiCustomerAdapter adapter = new MultiCustomerAdapter(requireContext(), suggestions, false);
                    phoneEditText.setAdapter(adapter);
                    phoneEditText.showDropDown();
                }
            });
        });
    }

    private static class MultiCustomerAdapter extends ArrayAdapter<CustomerSuggestion> implements Filterable {
        private final List<CustomerSuggestion> customers;
        private final boolean isNameQuery;
        public MultiCustomerAdapter(Context context, List<CustomerSuggestion> customers, boolean isNameQuery) {
            super(context, android.R.layout.simple_dropdown_item_1line, customers);
            this.customers = customers; this.isNameQuery = isNameQuery;
        }
        @NonNull @Override public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            if (convertView == null) convertView = LayoutInflater.from(getContext()).inflate(android.R.layout.simple_dropdown_item_1line, parent, false);
            TextView tv = convertView.findViewById(android.R.id.text1);
            CustomerSuggestion s = getItem(position);
            if (s != null) tv.setText(isNameQuery ? s.name + " • " + s.phone : s.phone + " • " + s.name);
            return convertView;
        }
        @NonNull @Override public Filter getFilter() {
            return new Filter() {
                @Override protected FilterResults performFiltering(CharSequence constraint) {
                    FilterResults r = new FilterResults(); r.values = customers; r.count = customers.size(); return r;
                }
                @Override protected void publishResults(CharSequence constraint, FilterResults results) { notifyDataSetChanged(); }
                @Override public CharSequence convertResultToString(Object resultValue) {
                    return isNameQuery ? ((CustomerSuggestion) resultValue).name : ((CustomerSuggestion) resultValue).phone;
                }
            };
        }
    }
}
