package com.example.billgenerator.fragments;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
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
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.MainActivity;
import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.models.GoldScheme;
import com.example.billgenerator.models.PendingBillPrefill;
import com.example.billgenerator.ui.UiAnimationHelper;
import com.example.billgenerator.utils.CurrencyUtils;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;

import java.text.NumberFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class SchemesFragment extends Fragment {

    private static final String TAG = "SchemesFragment";

    private databaseSystem dbHelper;
    private RecyclerView recyclerView;
    private View emptyStateView;
    private TextView kpiActive, kpiMatured, kpiCollected, kpiMaturity;
    private TextInputEditText searchInput;
    private ChipGroup filterChipGroup;

    private final ArrayList<GoldScheme> allSchemes = new ArrayList<>();
    private final ArrayList<GoldScheme> filteredSchemes = new ArrayList<>();
    private SchemesAdapter adapter;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));
    private String selectedStatusFilter = "All";
    private String searchQuery = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_schemes, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        dbHelper = databaseSystem.getInstance(requireContext());

        recyclerView = view.findViewById(R.id.schemes_recycler_view);
        emptyStateView = view.findViewById(R.id.schemes_empty_state);
        kpiActive = view.findViewById(R.id.schemes_kpi_active);
        kpiMatured = view.findViewById(R.id.schemes_kpi_matured);
        kpiCollected = view.findViewById(R.id.schemes_kpi_collected);
        kpiMaturity = view.findViewById(R.id.schemes_kpi_maturity);
        searchInput = view.findViewById(R.id.schemes_search_input);
        filterChipGroup = view.findViewById(R.id.schemes_filter_chip_group);
        ExtendedFloatingActionButton fabAdd = view.findViewById(R.id.fab_add_scheme);

        boolean isTablet = getResources().getConfiguration().smallestScreenWidthDp >= 600;
        recyclerView.setLayoutManager(isTablet
                ? new androidx.recyclerview.widget.GridLayoutManager(getContext(), 2)
                : new LinearLayoutManager(getContext()));
        adapter = new SchemesAdapter();
        recyclerView.setAdapter(adapter);
        UiAnimationHelper.setupRecyclerViewAnimations(recyclerView);
        UiAnimationHelper.attachFabScrollBehavior(recyclerView, fabAdd);

        UiAnimationHelper.configureEmptyState(
                emptyStateView,
                R.drawable.ic_empty_items,
                getString(R.string.schemes_empty_title),
                getString(R.string.schemes_empty_msg),
                getString(R.string.schemes_new_btn),
                () -> showSchemeDialog(null)
        );

        if (fabAdd != null) {
            fabAdd.setOnClickListener(v -> showSchemeDialog(null));
        }

        if (searchInput != null) {
            searchInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    searchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.getDefault());
                    applyFilters();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        if (filterChipGroup != null) {
            filterChipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
                if (checkedIds == null || checkedIds.isEmpty()) {
                    selectedStatusFilter = "All";
                } else {
                    int id = checkedIds.get(0);
                    if (id == R.id.chip_schemes_active) selectedStatusFilter = "Active";
                    else if (id == R.id.chip_schemes_matured) selectedStatusFilter = "Matured";
                    else if (id == R.id.chip_schemes_redeemed) selectedStatusFilter = "Redeemed";
                    else selectedStatusFilter = "All";
                }
                applyFilters();
            });
        }

        loadSchemes();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (dbHelper != null) {
            loadSchemes();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
    }

    private void loadSchemes() {
        databaseSystem.databaseExecutor.execute(() -> {
            ArrayList<GoldScheme> loaded = new ArrayList<>();
            try (Cursor c = dbHelper.fetchGoldSchemes()) {
                if (c != null && c.moveToFirst()) {
                    int idCol = c.getColumnIndexOrThrow("id");
                    int custIdCol = c.getColumnIndexOrThrow("customer_id");
                    int nameCol = c.getColumnIndexOrThrow("customer_name");
                    int phoneCol = c.getColumnIndexOrThrow("customer_phone");
                    int villageCol = c.getColumnIndexOrThrow("customer_village");
                    int titleCol = c.getColumnIndexOrThrow("scheme_name");
                    int metalCol = c.getColumnIndexOrThrow("metal_type");
                    int monthlyCol = c.getColumnIndexOrThrow("monthly_amount");
                    int totalMonthsCol = c.getColumnIndexOrThrow("total_months");
                    int bonusCol = c.getColumnIndexOrThrow("bonus_amount");
                    int paidMonthsCol = c.getColumnIndexOrThrow("paid_months");
                    int totalPaidCol = c.getColumnIndexOrThrow("total_paid");
                    int startCol = c.getColumnIndexOrThrow("start_date");
                    int nextDueCol = c.getColumnIndexOrThrow("next_due_date");
                    int statusCol = c.getColumnIndexOrThrow("status");
                    int notesCol = c.getColumnIndexOrThrow("notes");

                    do {
                        long custId = c.isNull(custIdCol) ? -1L : c.getLong(custIdCol);
                        loaded.add(new GoldScheme(
                                c.getInt(idCol),
                                custId,
                                c.getString(nameCol),
                                c.getString(phoneCol),
                                c.getString(villageCol),
                                c.getString(titleCol),
                                c.getString(metalCol),
                                c.getDouble(monthlyCol),
                                c.getInt(totalMonthsCol),
                                c.getDouble(bonusCol),
                                c.getInt(paidMonthsCol),
                                c.getDouble(totalPaidCol),
                                c.getString(startCol),
                                c.getString(nextDueCol),
                                c.getString(statusCol),
                                c.getString(notesCol)
                        ));
                    } while (c.moveToNext());
                }
            } catch (Exception e) {
                Log.e(TAG, "Error loading gold schemes", e);
            }

            mainHandler.post(() -> {
                if (!isAdded() || recyclerView == null) return;
                allSchemes.clear();
                allSchemes.addAll(loaded);
                updateKpiHeader();
                applyFilters();
            });
        });
    }

    private void updateKpiHeader() {
        int activeCount = 0;
        int maturedCount = 0;
        double totalCollected = 0.0;
        double totalMaturityPool = 0.0;

        for (GoldScheme s : allSchemes) {
            if ("Cancelled".equalsIgnoreCase(s.status)) continue;
            totalCollected += s.totalPaid;
            if ("Active".equalsIgnoreCase(s.status)) {
                activeCount++;
                totalMaturityPool += s.getMaturityValue();
            } else if ("Matured".equalsIgnoreCase(s.status)) {
                maturedCount++;
                totalMaturityPool += s.getMaturityValue();
            }
        }

        if (kpiActive != null) kpiActive.setText(String.valueOf(activeCount));
        if (kpiMatured != null) kpiMatured.setText(String.valueOf(maturedCount));
        if (kpiCollected != null) kpiCollected.setText(formatShortMoney(totalCollected));
        if (kpiMaturity != null) kpiMaturity.setText(formatShortMoney(totalMaturityPool));
    }

    private String formatShortMoney(double amount) {
        if (amount >= 100000.0) {
            return String.format(Locale.getDefault(), "₹%.1fL", amount / 100000.0);
        }
        return currencyFormat.format(amount);
    }

    private void applyFilters() {
        filteredSchemes.clear();
        for (GoldScheme s : allSchemes) {
            boolean matchesStatus = "All".equalsIgnoreCase(selectedStatusFilter)
                    || selectedStatusFilter.equalsIgnoreCase(s.status);
            if (!matchesStatus) continue;

            boolean matchesQuery = searchQuery.isEmpty()
                    || s.customerName.toLowerCase(Locale.getDefault()).contains(searchQuery)
                    || s.customerPhone.toLowerCase(Locale.getDefault()).contains(searchQuery)
                    || s.schemeName.toLowerCase(Locale.getDefault()).contains(searchQuery);
            if (matchesQuery) {
                filteredSchemes.add(s);
            }
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
        if (emptyStateView != null) {
            UiAnimationHelper.setVisible(emptyStateView, filteredSchemes.isEmpty());
        }
    }

    private void showSchemeDialog(@Nullable GoldScheme existing) {
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_add_scheme);
        UiAnimationHelper.applyDialogAnimations(dialog);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            int dialogWidth = Math.round(getResources().getDisplayMetrics().widthPixels * 0.94f);
            window.setLayout(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView titleTv = dialog.findViewById(R.id.scheme_dialog_title);
        AutoCompleteTextView customerNameEt = dialog.findViewById(R.id.scheme_input_customer_name);
        TextInputEditText phoneEt = dialog.findViewById(R.id.scheme_input_phone);
        TextInputEditText villageEt = dialog.findViewById(R.id.scheme_input_village);
        TextInputEditText titleEt = dialog.findViewById(R.id.scheme_input_title);
        MaterialButtonToggleGroup metalGroup = dialog.findViewById(R.id.scheme_metal_toggle_group);
        TextInputEditText monthlyEt = dialog.findViewById(R.id.scheme_input_monthly);
        TextInputEditText monthsEt = dialog.findViewById(R.id.scheme_input_months);
        TextInputEditText bonusEt = dialog.findViewById(R.id.scheme_input_bonus);
        TextView dueDateTv = dialog.findViewById(R.id.scheme_input_due_date_text);
        Button pickDateBtn = dialog.findViewById(R.id.btn_scheme_pick_date);
        TextInputEditText notesEt = dialog.findViewById(R.id.scheme_input_notes);
        Button cancelBtn = dialog.findViewById(R.id.btn_scheme_cancel);
        Button saveBtn = dialog.findViewById(R.id.btn_scheme_save);

        CurrencyUtils.setupAmountFormatter(monthlyEt);
        CurrencyUtils.setupAmountFormatter(bonusEt);
        setupCustomerAutocomplete(customerNameEt, phoneEt, villageEt);

        final String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        final String[] selectedDueIso = {existing != null && !existing.nextDueDate.isEmpty() ? existing.nextDueDate : todayIso};

        if (existing != null) {
            titleTv.setText(getString(R.string.schemes_dialog_edit_title_fmt, existing.id));
            saveBtn.setText(R.string.schemes_update_btn);
            customerNameEt.setText(existing.customerName, false);
            phoneEt.setText(existing.customerPhone);
            villageEt.setText(existing.customerVillage);
            titleEt.setText(existing.schemeName);
            if ("Silver".equalsIgnoreCase(existing.metalType)) {
                metalGroup.check(R.id.scheme_metal_silver);
            } else {
                metalGroup.check(R.id.scheme_metal_gold);
            }
            monthlyEt.setText(String.format(Locale.US, "%.0f", existing.monthlyAmount));
            monthsEt.setText(String.valueOf(existing.totalMonths));
            bonusEt.setText(String.format(Locale.US, "%.0f", existing.bonusAmount));
            dueDateTv.setText(getString(R.string.schemes_next_due_fmt, formatDisplayDate(selectedDueIso[0])));
            notesEt.setText(existing.notes);
        } else {
            metalGroup.check(R.id.scheme_metal_gold);
            dueDateTv.setText(getString(R.string.schemes_next_due_fmt, formatDisplayDate(selectedDueIso[0])));
        }

        pickDateBtn.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            com.example.billgenerator.security.ScreenSecurityHelper.showSecureDialog(new DatePickerDialog(requireContext(), (dp, y, m, d) -> {
                Calendar picked = Calendar.getInstance();
                picked.set(y, m, d);
                selectedDueIso[0] = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(picked.getTime());
                dueDateTv.setText(getString(R.string.schemes_next_due_fmt, new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(picked.getTime())));
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)));
        });

        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        saveBtn.setOnClickListener(v -> {
            String custName = customerNameEt.getText() == null ? "" : customerNameEt.getText().toString().trim();
            String phone = phoneEt.getText() == null ? "" : phoneEt.getText().toString().trim();
            String village = villageEt.getText() == null ? "" : villageEt.getText().toString().trim();
            String schemeTitle = titleEt.getText() == null ? "" : titleEt.getText().toString().trim();
            double monthly = parseDoubleSafe(monthlyEt.getText() == null ? "" : monthlyEt.getText().toString());
            int months = (int) Math.round(parseDoubleSafe(monthsEt.getText() == null ? "" : monthsEt.getText().toString()));
            double bonus = parseDoubleSafe(bonusEt.getText() == null ? "" : bonusEt.getText().toString());
            String notes = notesEt.getText() == null ? "" : notesEt.getText().toString().trim();
            String metalType = metalGroup.getCheckedButtonId() == R.id.scheme_metal_silver ? "Silver" : "Gold";

            if (custName.isEmpty() || schemeTitle.isEmpty() || monthly <= 0 || months <= 0) {
                Toast.makeText(getContext(), R.string.toast_schemes_required_fields, Toast.LENGTH_SHORT).show();
                return;
            }

            databaseSystem.databaseExecutor.execute(() -> {
                long customerId = -1;
                if (!phone.isEmpty()) {
                    customerId = dbHelper.insertOrGetCustomer(custName, phone, village);
                }
                if (existing == null) {
                    dbHelper.insertGoldScheme(customerId, custName, phone, village, schemeTitle, metalType,
                            monthly, months, bonus, todayIso, selectedDueIso[0], notes);
                } else {
                    dbHelper.updateGoldScheme(existing.id, customerId, custName, phone, village, schemeTitle, metalType,
                            monthly, months, bonus, selectedDueIso[0], notes);
                }
                mainHandler.post(() -> {
                    if (!isAdded()) return;
                    Toast.makeText(getContext(), existing == null ? R.string.toast_scheme_created : R.string.toast_scheme_updated, Toast.LENGTH_SHORT).show();
                    loadSchemes();
                    dialog.dismiss();
                });
            });
        });

        dialog.show();
    }

    private void showPayInstallmentDialog(GoldScheme scheme) {
        if ("Redeemed".equalsIgnoreCase(scheme.status)) {
            Toast.makeText(getContext(), R.string.toast_scheme_already_redeemed, Toast.LENGTH_SHORT).show();
            return;
        }
        int nextInstNo = scheme.paidMonths + 1;
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText amountEt = new EditText(requireContext());
        amountEt.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amountEt.setHint(R.string.schemes_installment_amt_hint);
        amountEt.setText(String.format(Locale.US, "%.0f", scheme.monthlyAmount));
        CurrencyUtils.setupAmountFormatter(amountEt);

        EditText noteEt = new EditText(requireContext());
        noteEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        noteEt.setHint(R.string.schemes_receipt_note_hint);

        RadioGroup modeGroup = new RadioGroup(requireContext());
        modeGroup.setOrientation(RadioGroup.HORIZONTAL);
        android.widget.RadioButton rbCash = new android.widget.RadioButton(requireContext());
        rbCash.setId(View.generateViewId());
        rbCash.setText(R.string.label_cash);
        rbCash.setChecked(true);
        android.widget.RadioButton rbOnline = new android.widget.RadioButton(requireContext());
        rbOnline.setId(View.generateViewId());
        rbOnline.setText(R.string.label_online_upi);
        modeGroup.addView(rbCash);
        modeGroup.addView(rbOnline);

        container.addView(amountEt);
        container.addView(modeGroup);
        container.addView(noteEt);

        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.schemes_installment_title_fmt, nextInstNo, scheme.customerName))
                .setMessage(getString(R.string.schemes_progress_paid_fmt, scheme.schemeName, scheme.paidMonths, scheme.totalMonths))
                .setView(container)
                .setPositiveButton(R.string.schemes_record_payment, (d, w) -> {
                    double amt = parseDoubleSafe(amountEt.getText().toString());
                    if (amt <= 0) {
                        Toast.makeText(getContext(), R.string.toast_scheme_valid_installment, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String mode = modeGroup.getCheckedRadioButtonId() == rbOnline.getId() ? "Online / UPI" : "Cash";
                    String note = noteEt.getText().toString().trim();
                    String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());

                    databaseSystem.databaseExecutor.execute(() -> {
                        boolean ok = dbHelper.recordSchemeInstallment(scheme.id, amt, mode, todayIso, note);
                        mainHandler.post(() -> {
                            if (!isAdded()) return;
                            if (ok) {
                                Toast.makeText(getContext(), getString(R.string.toast_scheme_installment_recorded_fmt, nextInstNo), Toast.LENGTH_SHORT).show();
                                loadSchemes();
                                promptWhatsAppReceipt(scheme, nextInstNo, amt, mode);
                            } else {
                                Toast.makeText(getContext(), R.string.toast_scheme_installment_failed, Toast.LENGTH_SHORT).show();
                            }
                        });
                    });
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void promptWhatsAppReceipt(GoldScheme scheme, int instNo, double amount, String mode) {
        if (scheme.customerPhone.isEmpty()) return;
        String displayMode = "Online / UPI".equalsIgnoreCase(mode) ? getString(R.string.label_online_upi) : getString(R.string.label_cash);
        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.schemes_whatsapp_receipt_title)
                .setMessage(getString(R.string.schemes_whatsapp_receipt_prompt_fmt, instNo, currencyFormat.format(amount), scheme.customerName))
                .setPositiveButton(R.string.action_share, (d, w) -> sendSchemeWhatsApp(scheme,
                        getString(R.string.schemes_whatsapp_receipt_msg_fmt,
                                scheme.customerName, scheme.schemeName, instNo, currencyFormat.format(amount), displayMode,
                                Math.min(scheme.totalMonths, scheme.paidMonths + 1), scheme.totalMonths,
                                currencyFormat.format(scheme.totalPaid + amount))))
                .setNegativeButton(R.string.action_close, null));
    }

    private void showInstallmentHistoryDialog(GoldScheme scheme) {
        databaseSystem.databaseExecutor.execute(() -> {
            ArrayList<String> lines = new ArrayList<>();
            try (Cursor c = dbHelper.fetchSchemeInstallments(scheme.id)) {
                if (c != null && c.moveToFirst()) {
                    int monthCol = c.getColumnIndexOrThrow("month_no");
                    int amtCol = c.getColumnIndexOrThrow("amount");
                    int modeCol = c.getColumnIndexOrThrow("payment_mode");
                    int dateCol = c.getColumnIndexOrThrow("paid_date");
                    int noteCol = c.getColumnIndexOrThrow("note");
                    do {
                        int mNo = c.getInt(monthCol);
                        double amt = c.getDouble(amtCol);
                        String mode = c.getString(modeCol);
                        String displayMode = (mode != null && mode.toLowerCase(Locale.US).contains("online"))
                                ? getString(R.string.label_online_upi)
                                : getString(R.string.label_cash);
                        String dateStr = formatDisplayDate(c.getString(dateCol));
                        String note = c.getString(noteCol);
                        String line = String.format(Locale.getDefault(), "#%d • %s • %s (%s)",
                                mNo, dateStr, currencyFormat.format(amt), displayMode);
                        if (note != null && !note.trim().isEmpty()) {
                            line += " — " + note.trim();
                        }
                        lines.add(line);
                    } while (c.moveToNext());
                }
            } catch (Exception e) {
                Log.e(TAG, "Error loading installment history", e);
            }

            mainHandler.post(() -> {
                if (!isAdded()) return;
                if (lines.isEmpty()) {
                    Toast.makeText(getContext(), R.string.toast_scheme_no_installments, Toast.LENGTH_SHORT).show();
                    return;
                }
                com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                        .setTitle(getString(R.string.schemes_passbook_title_fmt, scheme.schemeName))
                        .setItems(lines.toArray(new String[0]), null)
                        .setPositiveButton(R.string.action_close, null));
            });
        });
    }

    private void redeemSchemeInBill(GoldScheme scheme) {
        if (!(requireActivity() instanceof MainActivity)) return;
        double redeemable = scheme.getRedeemableValue();
        String bonusNote = scheme.paidMonths >= scheme.totalMonths && scheme.bonusAmount > 0
                ? getString(R.string.schemes_redeem_bonus_note, currencyFormat.format(scheme.bonusAmount))
                : getString(R.string.schemes_redeem_paid_note);

        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.schemes_redeem_title)
                .setMessage(getString(R.string.schemes_redeem_msg_fmt, scheme.schemeName, scheme.customerName,
                        currencyFormat.format(redeemable), bonusNote))
                .setPositiveButton(R.string.schemes_open_in_bill, (d, w) -> {
                    databaseSystem.databaseExecutor.execute(() -> {
                        dbHelper.markSchemeRedeemed(scheme.id);
                        mainHandler.post(() -> {
                            if (!isAdded()) return;
                            PendingBillPrefill prefill = new PendingBillPrefill();
                            prefill.customerName = scheme.customerName;
                            prefill.customerPhone = scheme.customerPhone;
                            prefill.customerVillage = scheme.customerVillage;
                            prefill.sourceNote = getString(R.string.schemes_redeem_prefill_note_fmt, scheme.id, currencyFormat.format(redeemable));
                            ((MainActivity) requireActivity()).navigateToBillWithPrefill(prefill);
                        });
                    });
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void sendSchemeWhatsApp(GoldScheme scheme, String customMessage) {
        if (scheme.customerPhone.isEmpty()) {
            Toast.makeText(getContext(), R.string.toast_no_phone, Toast.LENGTH_SHORT).show();
            return;
        }
        String digits = scheme.customerPhone.replaceAll("[^0-9]", "");
        if (digits.length() == 10) digits = "91" + digits;
        else if (digits.length() == 11 && digits.startsWith("0")) digits = "91" + digits.substring(1);

        String message = customMessage != null ? customMessage : getString(R.string.schemes_whatsapp_reminder_msg_fmt,
                scheme.customerName, scheme.schemeName, getLocalizedMetalType(scheme.metalType),
                currencyFormat.format(scheme.monthlyAmount), scheme.paidMonths, scheme.totalMonths,
                currencyFormat.format(scheme.totalPaid), formatDisplayDate(scheme.nextDueDate));

        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + digits + "?text=" + Uri.encode(message))));
        } catch (Exception e) {
            Toast.makeText(getContext(), R.string.toast_unable_open_whatsapp, Toast.LENGTH_SHORT).show();
        }
    }

    private String getLocalizedMetalType(String metalType) {
        if ("Silver".equalsIgnoreCase(metalType)) return getString(R.string.bill_gen_metal_silver);
        return getString(R.string.bill_gen_metal_gold);
    }

    private String getLocalizedSchemeStatus(String status) {
        if ("Matured".equalsIgnoreCase(status)) return getString(R.string.schemes_stat_matured);
        if ("Redeemed".equalsIgnoreCase(status)) return getString(R.string.schemes_filter_redeemed);
        if ("Cancelled".equalsIgnoreCase(status)) return getString(R.string.orders_status_cancelled);
        return getString(R.string.schemes_stat_active);
    }

    private void setupCustomerAutocomplete(AutoCompleteTextView nameView, TextInputEditText phoneView, TextInputEditText villageView) {
        final ArrayList<CustomerMatch> matches = new ArrayList<>();
        nameView.setOnItemClickListener((parent, v, position, id) -> {
            if (position >= 0 && position < matches.size()) {
                CustomerMatch m = matches.get(position);
                nameView.setText(m.name, false);
                phoneView.setText(m.phone);
                villageView.setText(m.village);
            }
        });
        nameView.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s == null ? "" : s.toString().trim();
                if (q.length() < 2) return;
                databaseSystem.databaseExecutor.execute(() -> {
                    ArrayList<CustomerMatch> found = new ArrayList<>();
                    ArrayList<String> labels = new ArrayList<>();
                    try (Cursor c = dbHelper.searchCustomersByName(q, 6)) {
                        while (c != null && c.moveToNext()) {
                            String n = c.getString(c.getColumnIndexOrThrow("name"));
                            String p = c.getString(c.getColumnIndexOrThrow("phone"));
                            String v = c.getString(c.getColumnIndexOrThrow("village"));
                            found.add(new CustomerMatch(n, p, v));
                            labels.add(n + " • " + p);
                        }
                    } catch (Exception ignored) {}
                    mainHandler.post(() -> {
                        if (!isAdded() || found.isEmpty()) return;
                        matches.clear();
                        matches.addAll(found);
                        nameView.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, labels));
                        nameView.showDropDown();
                    });
                });
            }
        });
    }

    private double parseDoubleSafe(String raw) {
        if (raw == null) return 0.0;
        String clean = raw.replace(",", "").trim();
        if (clean.isEmpty()) return 0.0;
        try {
            return Double.parseDouble(clean);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private String formatDisplayDate(String iso) {
        if (iso == null || iso.trim().isEmpty()) return getString(R.string.label_not_set);
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso.trim());
            if (d != null) return new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(d);
        } catch (ParseException ignored) {}
        return iso;
    }

    private static class CustomerMatch {
        final String name, phone, village;
        CustomerMatch(String name, String phone, String village) {
            this.name = name; this.phone = phone; this.village = village;
        }
    }

    private class SchemesAdapter extends RecyclerView.Adapter<SchemesAdapter.SchemeViewHolder> {

        @NonNull
        @Override
        public SchemeViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_gold_scheme, parent, false);
            return new SchemeViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull SchemeViewHolder holder, int position) {
            GoldScheme s = filteredSchemes.get(position);
            holder.title.setText(s.schemeName + " (" + getLocalizedMetalType(s.metalType) + ")");
            holder.customerLine.setText(s.customerPhone.isEmpty()
                    ? s.customerName
                    : s.customerName + " • " + s.customerPhone);
            holder.statusBadge.setText(getLocalizedSchemeStatus(s.status));
            styleStatusBadge(holder.statusBadge, s.status);

            holder.progressLabel.setText(getString(R.string.schemes_installments_paid_fmt, s.paidMonths, s.totalMonths));
            holder.progressBar.setProgress(s.getProgressPercent());

            String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            if ("Redeemed".equalsIgnoreCase(s.status) || "Matured".equalsIgnoreCase(s.status)) {
                holder.dueDate.setText(R.string.schemes_ready_for_billing);
                holder.dueDate.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_success));
            } else if (!s.nextDueDate.isEmpty()) {
                if (s.nextDueDate.compareTo(todayIso) < 0) {
                    holder.dueDate.setText(getString(R.string.orders_overdue_fmt, formatDisplayDate(s.nextDueDate)));
                    holder.dueDate.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_error));
                } else {
                    holder.dueDate.setText(getString(R.string.orders_due_fmt, formatDisplayDate(s.nextDueDate)));
                    holder.dueDate.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface_variant));
                }
            } else {
                holder.dueDate.setText(R.string.orders_no_due_date);
                holder.dueDate.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface_variant));
            }

            holder.monthlyText.setText(currencyFormat.format(s.monthlyAmount));
            holder.paidText.setText(currencyFormat.format(s.totalPaid));
            holder.maturityText.setText(currencyFormat.format(s.getMaturityValue()));

            boolean canPay = !"Redeemed".equalsIgnoreCase(s.status) && !"Cancelled".equalsIgnoreCase(s.status);
            holder.btnPay.setEnabled(canPay);
            holder.btnRedeem.setEnabled(!"Redeemed".equalsIgnoreCase(s.status) && s.totalPaid > 0);

            holder.itemView.setOnClickListener(v -> showInstallmentHistoryDialog(s));
            holder.btnPay.setOnClickListener(v -> showPayInstallmentDialog(s));
            holder.btnRedeem.setOnClickListener(v -> redeemSchemeInBill(s));
            holder.btnMore.setOnClickListener(v -> showOverflowMenu(v, s));
        }

        private void showOverflowMenu(View anchor, GoldScheme scheme) {
            PopupMenu menu = new PopupMenu(requireContext(), anchor);
            menu.getMenu().add(0, 5, 0, R.string.schemes_card_history);
            menu.getMenu().add(0, 1, 1, R.string.schemes_menu_whatsapp);
            menu.getMenu().add(0, 2, 2, R.string.orders_menu_call);
            menu.getMenu().add(0, 3, 3, R.string.schemes_menu_edit);
            menu.getMenu().add(0, 4, 4, R.string.schemes_menu_delete);
            menu.setOnMenuItemClickListener(item -> {
                int id = item.getItemId();
                if (id == 5) {
                    showInstallmentHistoryDialog(scheme);
                } else if (id == 1) {
                    sendSchemeWhatsApp(scheme, null);
                } else if (id == 2) {
                    if (scheme.customerPhone.isEmpty()) {
                        Toast.makeText(getContext(), R.string.toast_no_phone, Toast.LENGTH_SHORT).show();
                    } else {
                        startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + scheme.customerPhone)));
                    }
                } else if (id == 3) {
                    showSchemeDialog(scheme);
                } else if (id == 4) {
                    com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                            .setTitle(getString(R.string.schemes_delete_title_fmt, scheme.id))
                            .setMessage(getString(R.string.schemes_delete_msg_fmt, scheme.schemeName, scheme.customerName))
                            .setPositiveButton(R.string.action_delete, (d, w) -> databaseSystem.databaseExecutor.execute(() -> {
                                dbHelper.moveGoldSchemeToRecycleBin(scheme.id);
                                mainHandler.post(() -> {
                                    if (!isAdded() || getContext() == null) return;
                                    Toast.makeText(getContext(), R.string.toast_moved_to_recycle_bin, Toast.LENGTH_SHORT).show();
                                    loadSchemes();
                                });
                            }))
                            .setNegativeButton(R.string.action_cancel, null));
                }
                return true;
            });
            menu.show();
        }

        private void styleStatusBadge(TextView badge, String status) {
            if ("Matured".equalsIgnoreCase(status)) {
                badge.setBackgroundResource(R.drawable.bg_badge_gold);
                badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_success));
            } else if ("Redeemed".equalsIgnoreCase(status)) {
                badge.setBackgroundResource(R.drawable.bg_badge_navy);
                badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_navy_container));
            } else if ("Cancelled".equalsIgnoreCase(status)) {
                badge.setBackgroundResource(R.drawable.bg_soft_pill);
                badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_error));
            } else {
                badge.setBackgroundResource(R.drawable.bg_badge_gold);
                badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_gold_container));
            }
        }

        @Override
        public int getItemCount() {
            return filteredSchemes.size();
        }

        class SchemeViewHolder extends RecyclerView.ViewHolder {
            final TextView title, customerLine, statusBadge, progressLabel, dueDate;
            final TextView monthlyText, paidText, maturityText;
            final LinearProgressIndicator progressBar;
            final Button btnPay, btnRedeem, btnMore;

            SchemeViewHolder(@NonNull View itemView) {
                super(itemView);
                title = itemView.findViewById(R.id.scheme_title);
                customerLine = itemView.findViewById(R.id.scheme_customer_line);
                statusBadge = itemView.findViewById(R.id.scheme_status_badge);
                progressLabel = itemView.findViewById(R.id.scheme_progress_label);
                dueDate = itemView.findViewById(R.id.scheme_due_date_text);
                progressBar = itemView.findViewById(R.id.scheme_progress_bar);
                monthlyText = itemView.findViewById(R.id.scheme_monthly_text);
                paidText = itemView.findViewById(R.id.scheme_paid_text);
                maturityText = itemView.findViewById(R.id.scheme_maturity_text);
                btnPay = itemView.findViewById(R.id.btn_scheme_pay);
                btnRedeem = itemView.findViewById(R.id.btn_scheme_redeem);
                btnMore = itemView.findViewById(R.id.btn_scheme_more);
            }
        }
    }
}
