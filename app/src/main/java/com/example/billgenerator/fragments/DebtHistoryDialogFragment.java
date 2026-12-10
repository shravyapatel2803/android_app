package com.example.billgenerator.fragments;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;
import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.ManualDebtUpdateActivity;
import com.example.billgenerator.R;
import com.example.billgenerator.adapters.DebtUpdateAdapter;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.models.DebtUpdateItem;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Locale;

public class DebtHistoryDialogFragment extends DialogFragment {

    public static final String RESULT_KEY = "debt_history_updated";
    private static final String ARG_CUSTOMER_ID = "customer_id";
    private static final String ARG_CUSTOMER_NAME = "customer_name";

    private databaseSystem dbHelper;
    private final ArrayList<DebtUpdateItem> updates = new ArrayList<>();
    private DebtUpdateAdapter adapter;
    private long customerId;
    private String customerName;
    private double currentBalance;
    private String customerPhone = "";
    private TextView balanceText;
    private TextView emptyText;
    private ProgressBar paymentProgressBar;
    private TextView amountPaidText;
    private TextView amountRemainingText;

    private final ActivityResultLauncher<Intent> addEntryLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    loadDebtUpdates();
                    updateHeaderViews();
                }
            });

    public static DebtHistoryDialogFragment newInstance(int customerId, String name) {
        DebtHistoryDialogFragment fragment = new DebtHistoryDialogFragment();
        Bundle args = new Bundle();
        args.putLong(ARG_CUSTOMER_ID, customerId);
        args.putString(ARG_CUSTOMER_NAME, name);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            customerId = getArguments().getLong(ARG_CUSTOMER_ID, -1);
            customerName = getArguments().getString(ARG_CUSTOMER_NAME);
        }
        setStyle(DialogFragment.STYLE_NORMAL, R.style.Theme_BillGenerator);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.activity_debt_history, container, false);
    }

    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        dbHelper = databaseSystem.getInstance(requireContext());

        Toolbar toolbar = view.findViewById(R.id.debt_history_toolbar);
        if (toolbar != null) {
            toolbar.setTitle(customerName);
            toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
            toolbar.setNavigationOnClickListener(v -> dismiss());
        }

        TextView nameText = view.findViewById(R.id.debt_history_customer_name);
        balanceText = view.findViewById(R.id.debt_history_balance);
        RecyclerView recyclerView = view.findViewById(R.id.debt_history_recycler);
        emptyText = view.findViewById(R.id.debt_history_empty);
        MaterialButton downloadButton = view.findViewById(R.id.debt_history_download_button);
        MaterialButton shareButton = view.findViewById(R.id.debt_history_share_button);
        MaterialButton printButton = view.findViewById(R.id.debt_history_print_button);
        MaterialButton addEntryButton = view.findViewById(R.id.debt_history_add_entry_button);
        MaterialButton whatsappButton = view.findViewById(R.id.debt_history_whatsapp_button);
        MaterialButton addPaymentButton = view.findViewById(R.id.debt_history_add_payment_button);

        paymentProgressBar = view.findViewById(R.id.debt_payment_progress);
        amountPaidText = view.findViewById(R.id.debt_amount_paid);
        amountRemainingText = view.findViewById(R.id.debt_amount_remaining);

        if (customerId <= 0) {
            Toast.makeText(requireContext(), R.string.toast_invalid_customer, Toast.LENGTH_SHORT).show();
            dismiss();
            return;
        }

        adapter = new DebtUpdateAdapter(updates);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setAdapter(adapter);

        if (customerName == null || customerName.trim().isEmpty()) {
            customerName = getString(R.string.customer_id_fmt, customerId);
        }
        nameText.setText(customerName);
        customerPhone = dbHelper.getCustomerPhoneById(customerId);

        loadDebtUpdates();
        updateHeaderViews();

        downloadButton.setOnClickListener(v -> saveDebtHistoryPdfToDownloads());
        shareButton.setOnClickListener(v -> shareDebtHistoryPdf());
        printButton.setOnClickListener(v -> openDebtHistoryPdfForPrint());
        addEntryButton.setOnClickListener(v -> openManualEntryScreen());
        whatsappButton.setOnClickListener(v -> shareDebtSummaryOnWhatsApp());
        if (addPaymentButton != null) {
            addPaymentButton.setOnClickListener(v -> showAddPaymentDialog());
        }
    }

    private void showAddPaymentDialog() {
        View view = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_payment, null);
        TextInputEditText amountInput = view.findViewById(R.id.payment_amount_input);
        TextInputEditText noteInput = view.findViewById(R.id.payment_note_input);

        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setView(view)
                .setPositiveButton(R.string.debt_history_save_payment, (dialog, which) -> {
                    String amountStr = amountInput.getText() == null ? "" : amountInput.getText().toString().trim().replace(",", "");
                    if (amountStr.isEmpty()) {
                        Toast.makeText(requireContext(), R.string.toast_enter_payment_amount, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    double amount;
                    try {
                        amount = Double.parseDouble(amountStr);
                    } catch (NumberFormatException e) {
                        Toast.makeText(requireContext(), R.string.toast_invalid_payment_amount, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (amount <= 0) {
                        Toast.makeText(requireContext(), R.string.toast_amount_positive, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String note = noteInput.getText() == null ? "" : noteInput.getText().toString().trim();
                    processPartialPayment(amount, note);
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void processPartialPayment(double amount, String note) {
        dbHelper.recordPartialDebtPayment(customerId, amount, note);
        Toast.makeText(requireContext(), getString(R.string.toast_payment_saved_fmt, amount), Toast.LENGTH_SHORT).show();
        loadDebtUpdates();
        updateHeaderViews();
        getParentFragmentManager().setFragmentResult(RESULT_KEY, new Bundle());
    }

    @Override
    public void onDismiss(@androidx.annotation.NonNull android.content.DialogInterface dialog) {
        super.onDismiss(dialog);
        try {
            getParentFragmentManager().setFragmentResult(RESULT_KEY, new Bundle());
        } catch (Exception ignored) {}
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() != null) {
            Window window = getDialog().getWindow();
            if (window != null) {
                com.example.billgenerator.security.ScreenSecurityHelper.secureWindow(requireContext(), window);
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, (int) (getResources().getDisplayMetrics().heightPixels * 0.9));
            }
        }
    }

    private void loadDebtUpdates() {
        currentBalance = dbHelper.getCustomerDebt(customerId);
        updates.clear();
        double totalPaid = 0;
        double totalDebt = 0;
        Cursor cursor = null;
        try {
            cursor = dbHelper.fetchDebtUpdatesForCustomer(customerId);
            if (cursor != null && cursor.moveToFirst()) {
                int idCol = cursor.getColumnIndexOrThrow("id");
                int billCol = cursor.getColumnIndexOrThrow("bill_id");
                int changeCol = cursor.getColumnIndexOrThrow("change_amount");
                int balanceCol = cursor.getColumnIndexOrThrow("resulting_balance");
                int billedCol = cursor.getColumnIndexOrThrow("billed_amount");
                int paidCol = cursor.getColumnIndexOrThrow("paid_amount");
                int dueCol = cursor.getColumnIndexOrThrow("due_date");
                int noteCol = cursor.getColumnIndexOrThrow("note");
                int createdCol = cursor.getColumnIndexOrThrow("created_at");
                do {
                    double change = cursor.getDouble(changeCol);
                    if (change > 0) totalDebt += change;
                    else totalPaid += Math.abs(change);

                    updates.add(new DebtUpdateItem(
                            cursor.getLong(idCol),
                            cursor.getLong(billCol),
                            change,
                            cursor.getDouble(balanceCol),
                            cursor.getDouble(billedCol),
                            cursor.getDouble(paidCol),
                            cursor.getString(dueCol),
                            cursor.getString(noteCol),
                            cursor.getString(createdCol)
                    ));
                } while (cursor.moveToNext());
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        updateDebtProgressUI(totalDebt, totalPaid);
        adapter.notifyDataSetChanged();
    }

    private void updateDebtProgressUI(double totalDebt, double totalPaid) {
        if (paymentProgressBar != null) {
            if (totalDebt > 0) {
                int progress = Math.max(0, Math.min(100, (int) ((totalPaid / totalDebt) * 100)));
                paymentProgressBar.setProgress(progress);
            } else {
                paymentProgressBar.setProgress(0);
            }
        }
        if (amountPaidText != null) {
            amountPaidText.setText(String.format(Locale.getDefault(), "₹%.2f", totalPaid));
        }
        if (amountRemainingText != null) {
            amountRemainingText.setText(String.format(Locale.getDefault(), "₹%.2f", Math.max(0, currentBalance)));
        }
    }

    private void updateHeaderViews() {
        if (balanceText != null) {
            if (currentBalance >= 0) {
                balanceText.setText(getString(R.string.debt_current_debt_fmt, currentBalance));
            } else {
                balanceText.setText(getString(R.string.debt_current_credit_fmt, Math.abs(currentBalance)));
            }
        }
        if (emptyText != null) {
            emptyText.setVisibility(updates.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void openManualEntryScreen() {
        Intent intent = new Intent(requireContext(), ManualDebtUpdateActivity.class);
        intent.putExtra(ManualDebtUpdateActivity.EXTRA_CUSTOMER_ID, customerId);
        intent.putExtra(ManualDebtUpdateActivity.EXTRA_CUSTOMER_NAME, customerName);
        addEntryLauncher.launch(intent);
    }

    private void shareDebtSummaryOnWhatsApp() {
        String normalizedPhone = normalizeWhatsAppNumber(customerPhone);
        if (normalizedPhone.isEmpty()) {
            Toast.makeText(requireContext(), R.string.toast_no_phone, Toast.LENGTH_SHORT).show();
            return;
        }
        String message = buildDebtSummaryMessage();
        Intent intent = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://wa.me/" + normalizedPhone + "?text=" + Uri.encode(message)));
        try {
            startActivity(intent);
        } catch (Exception ex) {
            Toast.makeText(requireContext(), R.string.toast_unable_open_whatsapp, Toast.LENGTH_SHORT).show();
        }
    }

    private String buildDebtSummaryMessage() {
        String balanceLine = currentBalance >= 0
                ? getString(R.string.debt_current_debt_fmt, currentBalance)
                : getString(R.string.debt_current_credit_fmt, Math.abs(currentBalance));
        return getString(R.string.debt_history_whatsapp_msg_fmt, safe(customerName), balanceLine, updates.size());
    }

    private String normalizeWhatsAppNumber(String phoneNumber) {
        if (phoneNumber == null) {
            return "";
        }
        String digits = phoneNumber.replaceAll("[^0-9]", "");
        if (digits.length() == 10) {
            return "91" + digits;
        }
        return digits;
    }

    private void saveDebtHistoryPdfToDownloads() {
        String fileName = buildFileName();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                android.content.ContentValues values = new android.content.ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, "application/pdf");
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/BillGenerator");
                Uri uri = requireContext().getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) {
                    Toast.makeText(requireContext(), R.string.toast_pdf_create_failed, Toast.LENGTH_SHORT).show();
                    return;
                }
                try (OutputStream outputStream = requireContext().getContentResolver().openOutputStream(uri)) {
                    if (outputStream == null) {
                        Toast.makeText(requireContext(), R.string.toast_pdf_stream_failed, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    writeDebtHistoryPdf(outputStream);
                }
                Toast.makeText(requireContext(), R.string.toast_debt_pdf_downloaded, Toast.LENGTH_SHORT).show();
            } else {
                File dir = requireContext().getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                if (dir == null || (!dir.exists() && !dir.mkdirs())) {
                    Toast.makeText(requireContext(), R.string.toast_folder_create_failed, Toast.LENGTH_SHORT).show();
                    return;
                }
                File file = new File(dir, fileName);
                try (OutputStream outputStream = new FileOutputStream(file)) {
                    writeDebtHistoryPdf(outputStream);
                }
                Toast.makeText(requireContext(), getString(R.string.toast_saved_documents_fmt, fileName), Toast.LENGTH_LONG).show();
            }
        } catch (Exception ex) {
            Toast.makeText(requireContext(), getString(R.string.toast_pdf_save_failed_fmt, ex.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void shareDebtHistoryPdf() {
        try {
            File file = new File(requireContext().getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), buildFileName());
            FileOutputStream outputStream = new FileOutputStream(file);
            writeDebtHistoryPdf(outputStream);
            outputStream.close();

            Uri uri = FileProvider.getUriForFile(requireContext(), "com.example.billgenerator.provider", file);
            android.content.Intent shareIntent = new android.content.Intent(android.content.Intent.ACTION_SEND);
            shareIntent.setType("application/pdf");
            shareIntent.putExtra(android.content.Intent.EXTRA_STREAM, uri);
            shareIntent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(android.content.Intent.createChooser(shareIntent, getString(R.string.chooser_send_debt_pdf)));
        } catch (Exception ex) {
            Toast.makeText(requireContext(), getString(R.string.toast_pdf_send_failed_fmt, ex.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void openDebtHistoryPdfForPrint() {
        try {
            File file = new File(requireContext().getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), buildFileName());
            FileOutputStream outputStream = new FileOutputStream(file);
            writeDebtHistoryPdf(outputStream);
            outputStream.close();

            Uri uri = FileProvider.getUriForFile(requireContext(), "com.example.billgenerator.provider", file);
            android.content.Intent openIntent = new android.content.Intent(android.content.Intent.ACTION_VIEW);
            openIntent.setDataAndType(uri, "application/pdf");
            openIntent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(android.content.Intent.createChooser(openIntent, getString(R.string.chooser_open_pdf_print)));
        } catch (Exception ex) {
            Toast.makeText(requireContext(), getString(R.string.toast_pdf_open_failed_fmt, ex.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private String buildFileName() {
        return "debt_history_" + customerId + ".pdf";
    }

    private void writeDebtHistoryPdf(OutputStream outputStream) throws Exception {
        PdfDocument document = new PdfDocument();
        Paint titlePaint = new Paint();
        titlePaint.setTextSize(18f);
        titlePaint.setFakeBoldText(true);

        Paint textPaint = new Paint();
        textPaint.setTextSize(12f);

        int pageNumber = 1;
        int y = 50;
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(595, 842, pageNumber).create();
        PdfDocument.Page page = document.startPage(pageInfo);

        page.getCanvas().drawText(getString(R.string.debt_pdf_title), 40, y, titlePaint);
        y += 24;
        page.getCanvas().drawText(getString(R.string.debt_pdf_customer_fmt, customerName), 40, y, textPaint);
        y += 20;
        page.getCanvas().drawText(getString(R.string.debt_pdf_balance_fmt, currentBalance), 40, y, textPaint);
        y += 24;

        for (DebtUpdateItem update : updates) {
            if (y > 780) {
                document.finishPage(page);
                pageNumber++;
                pageInfo = new PdfDocument.PageInfo.Builder(595, 842, pageNumber).create();
                page = document.startPage(pageInfo);
                y = 50;
            }

            String changeText = update.debtChange >= 0
                    ? getString(R.string.debt_pdf_change_plus_fmt, update.debtChange)
                    : getString(R.string.debt_pdf_change_credit_fmt, Math.abs(update.debtChange));

            page.getCanvas().drawText(getString(R.string.debt_pdf_date_fmt, safe(update.createdAt)), 40, y, textPaint);
            y += 16;
            page.getCanvas().drawText(getString(R.string.debt_pdf_change_line_fmt, changeText, update.resultingBalance), 40, y, textPaint);
            y += 16;
            page.getCanvas().drawText(getString(R.string.debt_pdf_bill_line_fmt, update.billId, update.billedAmount, update.paidAmount), 40, y, textPaint);
            y += 16;
            page.getCanvas().drawText(getString(R.string.debt_pdf_due_note_fmt, safe(update.dueDate), safe(update.note)), 40, y, textPaint);
            y += 20;
        }

        document.finishPage(page);
        document.writeTo(outputStream);
        document.close();
    }

    private String safe(String value) {
        return value == null || value.trim().isEmpty() ? "-" : value;
    }
}
