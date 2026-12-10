package com.example.billgenerator.fragments;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.databinding.FragmentSupplierManagementBinding;
import com.example.billgenerator.ui.UiAnimationHelper;
import com.example.billgenerator.utils.CurrencyUtils;
import com.example.billgenerator.utils.OcrTextParser;
import com.example.billgenerator.utils.SmartOcrHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SupplierManagementFragment extends Fragment {

    private FragmentSupplierManagementBinding binding;
    private databaseSystem dbHelper;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<SupplierSummary> allSuppliers = new ArrayList<>();
    private final List<SupplierSummary> filteredSuppliers = new ArrayList<>();
    private SupplierAdapter adapter;
    private String searchQuery = "";
    private boolean privacyMode = false;

    private ActivityResultLauncher<String> ocrCameraPermLauncher;
    private ActivityResultLauncher<Uri> ocrCameraLauncher;
    private ActivityResultLauncher<String> ocrGalleryLauncher;
    private SmartOcrHelper.TempCapture pendingOcrCapture;
    private java.util.function.Consumer<OcrTextParser.SupplierSlipResult> pendingSupplierOcrConsumer;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ocrCameraPermLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (granted && isAdded()) {
                launchCameraOcr();
            } else if (isAdded() && getContext() != null) {
                Toast.makeText(getContext(), R.string.toast_camera_perm_generic, Toast.LENGTH_SHORT).show();
            }
        });
        ocrCameraLauncher = registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
            SmartOcrHelper.TempCapture cap = pendingOcrCapture;
            pendingOcrCapture = null;
            if (success && cap != null && isAdded() && getContext() != null) {
                runSupplierOcr(cap.uri, cap.file);
            } else if (cap != null) {
                SmartOcrHelper.deleteTempFile(cap.file);
            }
        });
        ocrGalleryLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null && isAdded() && getContext() != null) {
                runSupplierOcr(uri, null);
            }
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentSupplierManagementBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
        binding = null;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        dbHelper = databaseSystem.getInstance(requireContext());

        boolean isTablet = getResources().getConfiguration().smallestScreenWidthDp >= 600;
        binding.supplierRecyclerView.setLayoutManager(
                isTablet ? new GridLayoutManager(requireContext(), 2) : new LinearLayoutManager(requireContext()));
        adapter = new SupplierAdapter();
        binding.supplierRecyclerView.setAdapter(adapter);
        UiAnimationHelper.setupRecyclerViewAnimations(binding.supplierRecyclerView);
        UiAnimationHelper.attachFabScrollBehavior(binding.supplierRecyclerView, binding.fabAddSupplier);

        UiAnimationHelper.configureEmptyState(
                binding.supplierEmptyState.getRoot(),
                R.drawable.ic_empty_inventory,
                getString(R.string.supplier_empty_title),
                getString(R.string.supplier_empty_msg),
                getString(R.string.supplier_add_new),
                () -> showAddOrEditSupplierDialog(null)
        );

        binding.supplierSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.getDefault());
                applyFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        binding.fabAddSupplier.setOnClickListener(v -> showAddOrEditSupplierDialog(null));
    }

    @Override
    public void onResume() {
        super.onResume();
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        privacyMode = sp.getBoolean("enable_privacy_mode", false);
        loadSuppliers();
    }

    private void loadSuppliers() {
        databaseSystem.databaseExecutor.execute(() -> {
            List<SupplierSummary> loaded = new ArrayList<>();
            int totalPurchases = 0;
            double totalSpend = 0.0;
            double totalCashPayable = 0.0;
            double totalGoldPayable = 0.0;
            double totalSilverPayable = 0.0;

            try (Cursor cursor = dbHelper.fetchSuppliersWithStats()) {
                if (cursor != null) {
                    while (cursor.moveToNext()) {
                        int count = cursor.getInt(cursor.getColumnIndexOrThrow("purchase_count"));
                        double spend = cursor.getDouble(cursor.getColumnIndexOrThrow("total_purchased"));
                        double cashBal = cursor.getDouble(cursor.getColumnIndexOrThrow("cash_balance"));
                        double goldBal = cursor.getDouble(cursor.getColumnIndexOrThrow("gold_balance_g"));
                        double silverBal = cursor.getDouble(cursor.getColumnIndexOrThrow("silver_balance_g"));

                        totalPurchases += count;
                        totalSpend += spend;
                        totalCashPayable += cashBal;
                        totalGoldPayable += goldBal;
                        totalSilverPayable += silverBal;

                        loaded.add(new SupplierSummary(
                                cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                                cursor.getString(cursor.getColumnIndexOrThrow("name")),
                                cursor.getString(cursor.getColumnIndexOrThrow("phone")),
                                cursor.getString(cursor.getColumnIndexOrThrow("address")),
                                count,
                                spend,
                                cursor.getString(cursor.getColumnIndexOrThrow("last_purchase_date")),
                                cashBal,
                                goldBal,
                                silverBal
                        ));
                    }
                }
            }

            final int finalPurchases = totalPurchases;
            final double finalSpend = totalSpend;
            final double finalCashPayable = totalCashPayable;
            final double finalGoldPayable = totalGoldPayable;
            final double finalSilverPayable = totalSilverPayable;
            mainHandler.post(() -> {
                if (!isAdded() || binding == null) return;
                allSuppliers.clear();
                allSuppliers.addAll(loaded);
                binding.supplierTotalCount.setText(String.valueOf(loaded.size()));
                binding.supplierTotalPurchases.setText(String.valueOf(finalPurchases));
                binding.supplierTotalSpend.setText(privacyMode ? "₹ ••••" : CurrencyUtils.formatIndianCurrency(finalSpend));
                binding.supplierTotalCashPayable.setText(privacyMode ? "₹ ••••" : CurrencyUtils.formatIndianCurrency(finalCashPayable));
                binding.supplierTotalGoldPayable.setText(getString(R.string.supplier_weight_g_fmt, finalGoldPayable));
                binding.supplierTotalSilverPayable.setText(getString(R.string.supplier_weight_g_fmt, finalSilverPayable));
                applyFilter();
            });
        });
    }

    private void applyFilter() {
        if (binding == null) return;
        filteredSuppliers.clear();
        for (SupplierSummary s : allSuppliers) {
            boolean matches = searchQuery.isEmpty()
                    || (s.name != null && s.name.toLowerCase(Locale.getDefault()).contains(searchQuery))
                    || (s.phone != null && s.phone.toLowerCase(Locale.getDefault()).contains(searchQuery))
                    || (s.address != null && s.address.toLowerCase(Locale.getDefault()).contains(searchQuery));
            if (matches) filteredSuppliers.add(s);
        }
        adapter.notifyDataSetChanged();
        UiAnimationHelper.setVisible(binding.supplierEmptyState.getRoot(), filteredSuppliers.isEmpty());
    }

    private void showAddOrEditSupplierDialog(@Nullable SupplierSummary existing) {
        final Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_add_supplier);
        UiAnimationHelper.applyDialogAnimations(dialog);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int width = Math.round(getResources().getDisplayMetrics().widthPixels * 0.92f);
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        final EditText editName = dialog.findViewById(R.id.edit_supplier_name);
        final EditText editPhone = dialog.findViewById(R.id.edit_supplier_phone);
        final EditText editAddress = dialog.findViewById(R.id.edit_supplier_address);
        Button saveButton = dialog.findViewById(R.id.save_supplier_button);

        if (existing != null) {
            editName.setText(existing.name);
            editPhone.setText(existing.phone);
            editAddress.setText(existing.address);
            saveButton.setText(R.string.supplier_update_btn);
        }

        saveButton.setOnClickListener(v -> {
            String name = editName.getText().toString().trim();
            String phone = editPhone.getText().toString().trim();
            String address = editAddress.getText().toString().trim();

            if (name.isEmpty()) {
                Toast.makeText(getContext(), R.string.toast_name_required, Toast.LENGTH_SHORT).show();
                return;
            }

            databaseSystem.databaseExecutor.execute(() -> {
                if (existing == null) {
                    dbHelper.insertSupplier(name, phone, address);
                } else {
                    dbHelper.updateSupplier(existing.id, name, phone, address);
                }
                mainHandler.post(() -> {
                    if (!isAdded() || getContext() == null) return;
                    Toast.makeText(getContext(), existing == null ? R.string.toast_supplier_added : R.string.toast_supplier_updated, Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                    loadSuppliers();
                });
            });
        });

        dialog.show();
    }

    private void showLogPurchaseDialog(SupplierSummary supplier) {
        final Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_supplier_purchase);
        UiAnimationHelper.applyDialogAnimations(dialog);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int width = Math.round(getResources().getDisplayMetrics().widthPixels * 0.93f);
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView titleView = dialog.findViewById(R.id.purchase_dialog_title);
        EditText etTotal = dialog.findViewById(R.id.edit_purchase_total_amount);
        EditText etPaidNow = dialog.findViewById(R.id.edit_purchase_paid_now);
        EditText etFineGold = dialog.findViewById(R.id.edit_purchase_fine_gold);
        EditText etFineSilver = dialog.findViewById(R.id.edit_purchase_fine_silver);
        EditText etDetails = dialog.findViewById(R.id.edit_purchase_details);
        TextView previewView = dialog.findViewById(R.id.txt_purchase_udhar_preview);
        MaterialButton btnFullPaid = dialog.findViewById(R.id.btn_purchase_full_paid);
        MaterialButton btnScanSlip = dialog.findViewById(R.id.btn_scan_supplier_slip_ocr);
        MaterialButton btnCancel = dialog.findViewById(R.id.btn_purchase_cancel);
        MaterialButton btnSave = dialog.findViewById(R.id.btn_purchase_save);

        if (btnScanSlip != null) {
            btnScanSlip.setOnClickListener(v -> startSupplierSlipOcrScan(res -> {
                if (res.totalAmount > 0) etTotal.setText(String.format(Locale.US, "%.2f", res.totalAmount));
                if (res.paidAmount > 0) etPaidNow.setText(String.format(Locale.US, "%.2f", res.paidAmount));
                if (res.fineGoldG > 0) etFineGold.setText(String.format(Locale.US, "%.3f", res.fineGoldG));
                if (res.fineSilverG > 0) etFineSilver.setText(String.format(Locale.US, "%.3f", res.fineSilverG));
                if (!res.notes.isEmpty() && (etDetails.getText() == null || etDetails.getText().toString().trim().isEmpty())) {
                    etDetails.setText(res.notes);
                }
            }));
        }

        titleView.setText(getString(R.string.supplier_log_purchase_title_fmt, supplier.name));

        Runnable updatePreview = () -> {
            double total = parseDoubleOrZero(etTotal.getText() == null ? "" : etTotal.getText().toString());
            double paid = parseDoubleOrZero(etPaidNow.getText() == null ? "" : etPaidNow.getText().toString());
            double gold = parseDoubleOrZero(etFineGold.getText() == null ? "" : etFineGold.getText().toString());
            double silver = parseDoubleOrZero(etFineSilver.getText() == null ? "" : etFineSilver.getText().toString());
            double udhar = total - paid;
            if (udhar < -0.01) {
                previewView.setText(getString(R.string.supplier_purchase_advance_preview_fmt, CurrencyUtils.formatIndianCurrency(Math.abs(udhar))));
                previewView.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_success));
            } else {
                previewView.setText(getString(R.string.supplier_purchase_udhar_preview_fmt,
                        CurrencyUtils.formatIndianCurrency(Math.max(0.0, udhar)), gold, silver));
                previewView.setTextColor(ContextCompat.getColor(requireContext(),
                        udhar > 0.01 || gold > 0.0005 || silver > 0.0005 ? R.color.status_error : R.color.status_success));
            }
        };

        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updatePreview.run(); }
            @Override public void afterTextChanged(Editable s) {}
        };
        etTotal.addTextChangedListener(watcher);
        etPaidNow.addTextChangedListener(watcher);
        etFineGold.addTextChangedListener(watcher);
        etFineSilver.addTextChangedListener(watcher);
        updatePreview.run();

        btnFullPaid.setOnClickListener(v -> {
            String t = etTotal.getText() == null ? "" : etTotal.getText().toString().trim();
            if (!t.isEmpty()) {
                etPaidNow.setText(t);
            }
        });

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnSave.setOnClickListener(v -> {
            String totalStr = etTotal.getText() == null ? "" : etTotal.getText().toString().trim();
            String paidStr = etPaidNow.getText() == null ? "" : etPaidNow.getText().toString().trim();
            String goldStr = etFineGold.getText() == null ? "" : etFineGold.getText().toString().trim();
            String silverStr = etFineSilver.getText() == null ? "" : etFineSilver.getText().toString().trim();
            String details = etDetails.getText() == null ? "" : etDetails.getText().toString().trim();

            if (totalStr.isEmpty() && goldStr.isEmpty() && silverStr.isEmpty()) {
                Toast.makeText(getContext(), R.string.toast_enter_purchase_amount, Toast.LENGTH_SHORT).show();
                return;
            }

            try {
                double totalAmount = totalStr.isEmpty() ? 0.0 : Double.parseDouble(totalStr.replace(",", ""));
                double paidNow = paidStr.isEmpty() ? 0.0 : Double.parseDouble(paidStr.replace(",", ""));
                double fineGold = goldStr.isEmpty() ? 0.0 : Double.parseDouble(goldStr.replace(",", ""));
                double fineSilver = silverStr.isEmpty() ? 0.0 : Double.parseDouble(silverStr.replace(",", ""));

                if (totalAmount < 0 || paidNow < 0 || fineGold < 0 || fineSilver < 0
                        || (totalAmount == 0 && fineGold == 0 && fineSilver == 0)) {
                    Toast.makeText(getContext(), R.string.toast_amount_positive, Toast.LENGTH_SHORT).show();
                    return;
                }

                databaseSystem.databaseExecutor.execute(() -> {
                    dbHelper.recordSupplierPurchase(supplier.id, totalAmount, paidNow, fineGold, fineSilver, details);
                    mainHandler.post(() -> {
                        if (!isAdded() || getContext() == null) return;
                        Toast.makeText(getContext(), R.string.toast_purchase_recorded, Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                        loadSuppliers();
                    });
                });
            } catch (NumberFormatException e) {
                Toast.makeText(getContext(), R.string.toast_invalid_amount, Toast.LENGTH_SHORT).show();
            }
        });

        dialog.show();
    }

    private void showSettleBalanceDialog(SupplierSummary supplier) {
        final Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_supplier_settle);
        UiAnimationHelper.applyDialogAnimations(dialog);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int width = Math.round(getResources().getDisplayMetrics().widthPixels * 0.93f);
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView titleView = dialog.findViewById(R.id.settle_dialog_title);
        TextView pendingView = dialog.findViewById(R.id.txt_settle_pending);
        MaterialButton btnFillPending = dialog.findViewById(R.id.btn_settle_fill_pending);
        EditText etCash = dialog.findViewById(R.id.edit_settle_cash);
        EditText etGold = dialog.findViewById(R.id.edit_settle_gold);
        EditText etSilver = dialog.findViewById(R.id.edit_settle_silver);
        EditText etNote = dialog.findViewById(R.id.edit_settle_note);
        MaterialButton btnCancel = dialog.findViewById(R.id.btn_settle_cancel);
        MaterialButton btnSave = dialog.findViewById(R.id.btn_settle_save);

        titleView.setText(getString(R.string.supplier_settle_title_fmt, supplier.name));
        pendingView.setText(getString(R.string.supplier_settle_pending_fmt,
                CurrencyUtils.formatIndianCurrency(supplier.cashBalance),
                supplier.goldBalanceG,
                supplier.silverBalanceG));

        btnFillPending.setOnClickListener(v -> {
            if (supplier.cashBalance > 0.01) {
                etCash.setText(String.format(Locale.US, "%.2f", supplier.cashBalance));
            }
            if (supplier.goldBalanceG > 0.0005) {
                etGold.setText(String.format(Locale.US, "%.3f", supplier.goldBalanceG));
            }
            if (supplier.silverBalanceG > 0.0005) {
                etSilver.setText(String.format(Locale.US, "%.3f", supplier.silverBalanceG));
            }
        });

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnSave.setOnClickListener(v -> {
            String cashStr = etCash.getText() == null ? "" : etCash.getText().toString().trim();
            String goldStr = etGold.getText() == null ? "" : etGold.getText().toString().trim();
            String silverStr = etSilver.getText() == null ? "" : etSilver.getText().toString().trim();
            String note = etNote.getText() == null ? "" : etNote.getText().toString().trim();

            if (cashStr.isEmpty() && goldStr.isEmpty() && silverStr.isEmpty()) {
                Toast.makeText(getContext(), R.string.toast_enter_settlement_value, Toast.LENGTH_SHORT).show();
                return;
            }

            try {
                double cashPaid = cashStr.isEmpty() ? 0.0 : Double.parseDouble(cashStr.replace(",", ""));
                double goldGiven = goldStr.isEmpty() ? 0.0 : Double.parseDouble(goldStr.replace(",", ""));
                double silverGiven = silverStr.isEmpty() ? 0.0 : Double.parseDouble(silverStr.replace(",", ""));

                if (cashPaid < 0 || goldGiven < 0 || silverGiven < 0
                        || (cashPaid == 0 && goldGiven == 0 && silverGiven == 0)) {
                    Toast.makeText(getContext(), R.string.toast_invalid_metal_weight, Toast.LENGTH_SHORT).show();
                    return;
                }

                databaseSystem.databaseExecutor.execute(() -> {
                    dbHelper.recordSupplierSettlement(supplier.id, cashPaid, goldGiven, silverGiven, note);
                    mainHandler.post(() -> {
                        if (!isAdded() || getContext() == null) return;
                        Toast.makeText(getContext(), R.string.toast_settlement_recorded, Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                        loadSuppliers();
                    });
                });
            } catch (NumberFormatException e) {
                Toast.makeText(getContext(), R.string.toast_invalid_amount, Toast.LENGTH_SHORT).show();
            }
        });

        dialog.show();
    }

    private void showSupplierLedgerDialog(SupplierSummary supplier) {
        databaseSystem.databaseExecutor.execute(() -> {
            List<LedgerEntry> entries = new ArrayList<>();
            try (Cursor c = dbHelper.fetchSupplierLedger(supplier.id)) {
                if (c != null) {
                    int idIdx = c.getColumnIndexOrThrow("id");
                    int typeIdx = c.getColumnIndexOrThrow("entry_type");
                    int billIdx = c.getColumnIndexOrThrow("total_amount");
                    int paidIdx = c.getColumnIndexOrThrow("paid_amount");
                    int cashChIdx = c.getColumnIndexOrThrow("cash_change");
                    int goldChIdx = c.getColumnIndexOrThrow("gold_change_g");
                    int silverChIdx = c.getColumnIndexOrThrow("silver_change_g");
                    int resCashIdx = c.getColumnIndexOrThrow("resulting_cash");
                    int resGoldIdx = c.getColumnIndexOrThrow("resulting_gold_g");
                    int resSilverIdx = c.getColumnIndexOrThrow("resulting_silver_g");
                    int noteIdx = c.getColumnIndexOrThrow("note");
                    int dateIdx = c.getColumnIndexOrThrow("created_at");

                    while (c.moveToNext()) {
                        entries.add(new LedgerEntry(
                                c.getInt(idIdx),
                                c.getString(typeIdx),
                                c.getDouble(billIdx),
                                c.getDouble(paidIdx),
                                c.getDouble(cashChIdx),
                                c.getDouble(goldChIdx),
                                c.getDouble(silverChIdx),
                                c.getDouble(resCashIdx),
                                c.getDouble(resGoldIdx),
                                c.getDouble(resSilverIdx),
                                c.getString(noteIdx),
                                c.getString(dateIdx)
                        ));
                    }
                }
            }

            // Fallback for pre-v20 purchase_bills rows if ledger has no entries yet
            if (entries.isEmpty()) {
                try (Cursor c = dbHelper.fetchPurchaseBillsForSupplier(supplier.id)) {
                    if (c != null) {
                        while (c.moveToNext()) {
                            double amt = c.getDouble(c.getColumnIndexOrThrow("total_amount"));
                            entries.add(new LedgerEntry(
                                    c.getInt(c.getColumnIndexOrThrow("id")),
                                    "PURCHASE",
                                    amt,
                                    amt,
                                    0.0, 0.0, 0.0,
                                    supplier.cashBalance, supplier.goldBalanceG, supplier.silverBalanceG,
                                    c.getString(c.getColumnIndexOrThrow("payment_details")),
                                    c.getString(c.getColumnIndexOrThrow("purchase_date"))
                            ));
                        }
                    }
                }
            }

            mainHandler.post(() -> {
                if (!isAdded()) return;
                ScrollView scroll = new ScrollView(requireContext());
                LinearLayout list = new LinearLayout(requireContext());
                list.setOrientation(LinearLayout.VERTICAL);
                list.setPadding(dp(16), dp(10), dp(16), dp(12));

                // Balance summary card at top of ledger
                MaterialCardView summaryCard = new MaterialCardView(requireContext());
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                slp.bottomMargin = dp(10);
                summaryCard.setLayoutParams(slp);
                summaryCard.setRadius(dp(12));
                summaryCard.setCardElevation(0f);
                summaryCard.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.jewells_pill_bg));

                TextView summaryText = new TextView(requireContext());
                summaryText.setPadding(dp(12), dp(10), dp(12), dp(10));
                summaryText.setText(getString(R.string.supplier_settle_pending_fmt,
                        privacyMode ? "₹ ••••" : CurrencyUtils.formatIndianCurrency(supplier.cashBalance),
                        supplier.goldBalanceG,
                        supplier.silverBalanceG));
                summaryText.setTypeface(null, Typeface.BOLD);
                summaryText.setTextSize(12.5f);
                summaryCard.addView(summaryText);
                list.addView(summaryCard);

                if (entries.isEmpty()) {
                    TextView empty = new TextView(requireContext());
                    empty.setText(getString(R.string.supplier_ledger_empty_fmt, supplier.name));
                    empty.setPadding(dp(8), dp(16), dp(8), dp(16));
                    list.addView(empty);
                } else {
                    for (LedgerEntry e : entries) {
                        MaterialCardView card = new MaterialCardView(requireContext());
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        lp.bottomMargin = dp(8);
                        card.setLayoutParams(lp);
                        card.setRadius(dp(12));
                        card.setCardElevation(0f);
                        card.setStrokeWidth(dp(1));
                        card.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.jewells_card_stroke));

                        LinearLayout box = new LinearLayout(requireContext());
                        box.setOrientation(LinearLayout.VERTICAL);
                        box.setPadding(dp(12), dp(10), dp(12), dp(10));

                        TextView top = new TextView(requireContext());
                        String typeLabel = getLocalizedLedgerType(e.entryType);
                        String deltaSummary = buildDeltaSummary(e);
                        top.setText(String.format(Locale.getDefault(), "%s  •  %s", typeLabel, deltaSummary));
                        top.setTypeface(null, Typeface.BOLD);
                        top.setTextSize(13.5f);
                        boolean isPurchase = "PURCHASE".equalsIgnoreCase(e.entryType);
                        top.setTextColor(ContextCompat.getColor(requireContext(),
                                isPurchase ? R.color.jewells_gold : R.color.status_success));

                        box.addView(top);

                        if (isPurchase && e.billAmount > 0) {
                            TextView billLine = new TextView(requireContext());
                            billLine.setText(getString(R.string.supplier_ledger_bill_paid_fmt,
                                    privacyMode ? "₹ ••••" : CurrencyUtils.formatIndianCurrency(e.billAmount),
                                    privacyMode ? "₹ ••••" : CurrencyUtils.formatIndianCurrency(e.paidAmount)));
                            billLine.setTextSize(12f);
                            box.addView(billLine);
                        }

                        TextView sub = new TextView(requireContext());
                        String noteText = (e.note == null || e.note.trim().isEmpty())
                                ? getString(R.string.supplier_no_notes)
                                : e.note.trim();
                        sub.setText(String.format(Locale.getDefault(), "%s  •  %s\n%s",
                                e.createdAt == null ? "" : e.createdAt,
                                noteText,
                                getString(R.string.supplier_ledger_balance_after_fmt,
                                        privacyMode ? "₹ ••••" : CurrencyUtils.formatIndianCurrency(e.resultingCash),
                                        e.resultingGoldG,
                                        e.resultingSilverG)));
                        sub.setTextSize(11.5f);
                        sub.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface_variant));
                        box.addView(sub);

                        card.addView(box);
                        list.addView(card);
                    }
                }

                scroll.addView(list);
                com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                        .setTitle(getString(R.string.supplier_ledger_title_fmt, supplier.name))
                        .setView(scroll)
                        .setPositiveButton(R.string.supplier_settle_btn, (d, w) -> showSettleBalanceDialog(supplier))
                        .setNeutralButton(R.string.supplier_share_ledger, (d, w) -> shareSupplierSummary(supplier, entries))
                        .setNegativeButton(R.string.action_close, null));
            });
        });
    }

    private String getLocalizedLedgerType(String entryType) {
        if ("CASH_PAYMENT".equalsIgnoreCase(entryType)) return getString(R.string.supplier_ledger_type_cash_pay);
        if ("GOLD_SETTLEMENT".equalsIgnoreCase(entryType)) return getString(R.string.supplier_ledger_type_gold_settle);
        if ("SILVER_SETTLEMENT".equalsIgnoreCase(entryType)) return getString(R.string.supplier_ledger_type_silver_settle);
        if ("SETTLEMENT".equalsIgnoreCase(entryType)) return getString(R.string.supplier_ledger_type_settlement);
        return getString(R.string.supplier_ledger_type_purchase);
    }

    private String buildDeltaSummary(LedgerEntry e) {
        List<String> parts = new ArrayList<>();
        if (Math.abs(e.cashChange) >= 0.01) {
            String sign = e.cashChange > 0 ? "+" : "-";
            parts.add(sign + (privacyMode ? "₹ ••••" : CurrencyUtils.formatIndianCurrency(Math.abs(e.cashChange))));
        }
        if (Math.abs(e.goldChangeG) >= 0.0005) {
            String sign = e.goldChangeG > 0 ? "+" : "-";
            parts.add(String.format(Locale.getDefault(), "%s%.3fg Au", sign, Math.abs(e.goldChangeG)));
        }
        if (Math.abs(e.silverChangeG) >= 0.0005) {
            String sign = e.silverChangeG > 0 ? "+" : "-";
            parts.add(String.format(Locale.getDefault(), "%s%.3fg Ag", sign, Math.abs(e.silverChangeG)));
        }
        if (parts.isEmpty() && e.billAmount > 0) {
            parts.add(privacyMode ? "₹ ••••" : CurrencyUtils.formatIndianCurrency(e.billAmount));
        }
        return parts.isEmpty() ? "—" : android.text.TextUtils.join(" • ", parts);
    }

    private void shareSupplierSummary(SupplierSummary supplier, List<LedgerEntry> entries) {
        StringBuilder sb = new StringBuilder();
        sb.append(getString(R.string.supplier_share_header_fmt,
                supplier.name,
                (supplier.phone == null || supplier.phone.isEmpty()) ? "-" : supplier.phone,
                CurrencyUtils.formatIndianCurrency(supplier.cashBalance),
                supplier.goldBalanceG,
                supplier.silverBalanceG,
                supplier.purchaseCount,
                CurrencyUtils.formatIndianCurrency(supplier.totalPurchased)));
        if (!entries.isEmpty()) {
            sb.append("\n\nRecent Entries:");
            int limit = Math.min(8, entries.size());
            for (int i = 0; i < limit; i++) {
                LedgerEntry e = entries.get(i);
                sb.append("\n• ").append(e.createdAt == null ? "" : e.createdAt)
                        .append(" | ").append(getLocalizedLedgerType(e.entryType))
                        .append(" | ").append(buildDeltaSummary(e));
                if (e.note != null && !e.note.trim().isEmpty()) {
                    sb.append(" (").append(e.note.trim()).append(")");
                }
            }
        }
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_TEXT, sb.toString());
        startActivity(Intent.createChooser(sendIntent, getString(R.string.chooser_share_supplier_ledger)));
    }

    private double parseDoubleOrZero(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0.0;
        try {
            return Double.parseDouble(raw.trim().replace(",", ""));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private void dialPhone(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            Toast.makeText(getContext(), R.string.toast_no_phone, Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.trim())));
    }

    private void startSupplierSlipOcrScan(java.util.function.Consumer<OcrTextParser.SupplierSlipResult> consumer) {
        pendingSupplierOcrConsumer = consumer;
        String[] opts = new String[]{
                getString(R.string.ocr_source_camera),
                getString(R.string.ocr_source_gallery)
        };
        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.ocr_source_title)
                .setItems(opts, (d, which) -> {
                    if (which == 0) {
                        if (ContextCompat.checkSelfPermission(requireContext(), android.Manifest.permission.CAMERA)
                                == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                            launchCameraOcr();
                        } else {
                            ocrCameraPermLauncher.launch(android.Manifest.permission.CAMERA);
                        }
                    } else {
                        ocrGalleryLauncher.launch("image/*");
                    }
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void launchCameraOcr() {
        if (getContext() == null) return;
        SmartOcrHelper.TempCapture cap = SmartOcrHelper.createTempOcrImage(requireContext());
        if (cap == null) {
            Toast.makeText(getContext(), R.string.toast_camera_open_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        pendingOcrCapture = cap;
        ocrCameraLauncher.launch(cap.uri);
    }

    private void runSupplierOcr(@NonNull Uri uri, @Nullable File tempFile) {
        if (getContext() == null) return;
        Toast.makeText(getContext(), R.string.ocr_scanning, Toast.LENGTH_SHORT).show();
        SmartOcrHelper.recognizeTextFromUri(requireContext(), uri, tempFile, (text, error) -> {
            if (!isAdded() || getContext() == null) return;
            if (error != null) {
                Toast.makeText(getContext(), getString(R.string.ocr_failed_fmt, error), Toast.LENGTH_SHORT).show();
                return;
            }
            OcrTextParser.SupplierSlipResult res = OcrTextParser.parseSupplierSlip(text);
            if (!res.hasUsefulValues()) {
                Toast.makeText(getContext(), R.string.ocr_no_text_found, Toast.LENGTH_SHORT).show();
                return;
            }
            if (pendingSupplierOcrConsumer != null) {
                pendingSupplierOcrConsumer.accept(res);
                Toast.makeText(getContext(), R.string.ocr_supplier_filled, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void confirmDeleteSupplier(SupplierSummary supplier) {
        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.supplier_delete_title)
                .setMessage(getString(R.string.supplier_delete_msg_ledger_fmt, supplier.name))
                .setPositiveButton(R.string.action_delete, (d, w) -> databaseSystem.databaseExecutor.execute(() -> {
                    dbHelper.moveSupplierToRecycleBin(supplier.id);
                    mainHandler.post(() -> {
                        if (!isAdded() || binding == null) return;
                        Toast.makeText(getContext(), R.string.toast_moved_to_recycle_bin, Toast.LENGTH_SHORT).show();
                        loadSuppliers();
                    });
                }))
                .setNegativeButton(R.string.action_cancel, null));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private class SupplierAdapter extends RecyclerView.Adapter<SupplierAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_supplier, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            SupplierSummary s = filteredSuppliers.get(position);
            h.name.setText(s.name);
            String contact = (s.phone == null || s.phone.isEmpty()) ? getString(R.string.label_no_phone) : s.phone;
            if (s.address != null && !s.address.isEmpty()) contact += " • " + s.address;
            h.contact.setText(contact);

            h.spend.setText(privacyMode ? "₹ ••••" : CurrencyUtils.formatIndianCurrency(s.totalPurchased));
            h.count.setText(s.purchaseCount == 1
                    ? getString(R.string.supplier_purchase_count_one_fmt, 1)
                    : getString(R.string.supplier_purchase_count_many_fmt, s.purchaseCount));
            h.lastDate.setText(s.lastPurchaseDate == null || s.lastPurchaseDate.isEmpty()
                    ? getString(R.string.supplier_no_purchases_yet)
                    : getString(R.string.supplier_last_purchase_fmt, s.lastPurchaseDate));

            boolean hasCash = Math.abs(s.cashBalance) >= 0.01;
            boolean hasGold = Math.abs(s.goldBalanceG) >= 0.0005;
            boolean hasSilver = Math.abs(s.silverBalanceG) >= 0.0005;

            if (hasCash) {
                h.cashBadge.setVisibility(View.VISIBLE);
                String cashTxt = privacyMode ? "₹ ••••" : CurrencyUtils.formatIndianCurrency(Math.abs(s.cashBalance));
                h.cashBadge.setText(getString(s.cashBalance > 0
                        ? R.string.supplier_cash_due_badge_fmt
                        : R.string.supplier_cash_adv_badge_fmt, cashTxt));
                h.cashBadge.setTextColor(ContextCompat.getColor(requireContext(),
                        s.cashBalance > 0 ? R.color.status_error : R.color.status_success));
            } else {
                h.cashBadge.setVisibility(View.GONE);
            }

            if (hasGold) {
                h.goldBadge.setVisibility(View.VISIBLE);
                h.goldBadge.setText(getString(s.goldBalanceG > 0
                        ? R.string.supplier_gold_due_badge_fmt
                        : R.string.supplier_gold_adv_badge_fmt, Math.abs(s.goldBalanceG)));
                h.goldBadge.setTextColor(ContextCompat.getColor(requireContext(),
                        s.goldBalanceG > 0 ? R.color.jewells_gold : R.color.status_success));
            } else {
                h.goldBadge.setVisibility(View.GONE);
            }

            if (hasSilver) {
                h.silverBadge.setVisibility(View.VISIBLE);
                h.silverBadge.setText(getString(s.silverBalanceG > 0
                        ? R.string.supplier_silver_due_badge_fmt
                        : R.string.supplier_silver_adv_badge_fmt, Math.abs(s.silverBalanceG)));
                h.silverBadge.setTextColor(ContextCompat.getColor(requireContext(),
                        s.silverBalanceG > 0 ? R.color.md_theme_primary : R.color.status_success));
            } else {
                h.silverBadge.setVisibility(View.GONE);
            }

            if (!hasCash && !hasGold && !hasSilver) {
                h.settledBadge.setVisibility(View.VISIBLE);
                h.settledBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_success));
            } else {
                h.settledBadge.setVisibility(View.GONE);
            }

            h.btnAddPurchase.setOnClickListener(v -> showLogPurchaseDialog(s));
            h.btnSettle.setOnClickListener(v -> showSettleBalanceDialog(s));
            h.btnCall.setOnClickListener(v -> dialPhone(s.phone));
            h.btnMore.setOnClickListener(v -> {
                PopupMenu popup = new PopupMenu(requireContext(), v);
                popup.getMenu().add(0, 3, 0, R.string.supplier_ledger_btn);
                popup.getMenu().add(0, 1, 1, R.string.supplier_edit_menu);
                popup.getMenu().add(0, 2, 2, R.string.supplier_delete_title);
                popup.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == 3) showSupplierLedgerDialog(s);
                    else if (item.getItemId() == 1) showAddOrEditSupplierDialog(s);
                    else if (item.getItemId() == 2) confirmDeleteSupplier(s);
                    return true;
                });
                popup.show();
            });
            h.itemView.setOnClickListener(v -> showSupplierLedgerDialog(s));
        }

        @Override
        public int getItemCount() {
            return filteredSuppliers.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView name, contact, spend, count, lastDate;
            final TextView cashBadge, goldBadge, silverBadge, settledBadge;
            final MaterialButton btnAddPurchase, btnSettle, btnCall, btnMore;

            VH(@NonNull View v) {
                super(v);
                name = v.findViewById(R.id.item_supplier_name);
                contact = v.findViewById(R.id.item_supplier_contact);
                spend = v.findViewById(R.id.item_supplier_spend);
                count = v.findViewById(R.id.item_supplier_bills_count);
                lastDate = v.findViewById(R.id.item_supplier_last_date);
                cashBadge = v.findViewById(R.id.item_supplier_cash_badge);
                goldBadge = v.findViewById(R.id.item_supplier_gold_badge);
                silverBadge = v.findViewById(R.id.item_supplier_silver_badge);
                settledBadge = v.findViewById(R.id.item_supplier_settled_badge);
                btnAddPurchase = v.findViewById(R.id.btn_supplier_add_purchase);
                btnSettle = v.findViewById(R.id.btn_supplier_settle);
                btnCall = v.findViewById(R.id.btn_supplier_call);
                btnMore = v.findViewById(R.id.btn_supplier_more);
            }
        }
    }

    private static class SupplierSummary {
        final int id;
        final String name, phone, address, lastPurchaseDate;
        final int purchaseCount;
        final double totalPurchased;
        final double cashBalance;
        final double goldBalanceG;
        final double silverBalanceG;

        SupplierSummary(int id, String name, String phone, String address,
                        int purchaseCount, double totalPurchased, String lastPurchaseDate,
                        double cashBalance, double goldBalanceG, double silverBalanceG) {
            this.id = id;
            this.name = name;
            this.phone = phone;
            this.address = address;
            this.purchaseCount = purchaseCount;
            this.totalPurchased = totalPurchased;
            this.lastPurchaseDate = lastPurchaseDate;
            this.cashBalance = cashBalance;
            this.goldBalanceG = goldBalanceG;
            this.silverBalanceG = silverBalanceG;
        }
    }

    private static class LedgerEntry {
        final int id;
        final String entryType, note, createdAt;
        final double billAmount, paidAmount, cashChange, goldChangeG, silverChangeG;
        final double resultingCash, resultingGoldG, resultingSilverG;

        LedgerEntry(int id, String entryType, double billAmount, double paidAmount,
                    double cashChange, double goldChangeG, double silverChangeG,
                    double resultingCash, double resultingGoldG, double resultingSilverG,
                    String note, String createdAt) {
            this.id = id;
            this.entryType = entryType;
            this.billAmount = billAmount;
            this.paidAmount = paidAmount;
            this.cashChange = cashChange;
            this.goldChangeG = goldChangeG;
            this.silverChangeG = silverChangeG;
            this.resultingCash = resultingCash;
            this.resultingGoldG = resultingGoldG;
            this.resultingSilverG = resultingSilverG;
            this.note = note;
            this.createdAt = createdAt;
        }
    }
}
