package com.example.billgenerator.fragments;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SearchView;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.R;
import com.example.billgenerator.adapters.BillHistoryAdapter;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.models.BillHistoryModel;
import com.example.billgenerator.ui.UiAnimationHelper;
import com.example.billgenerator.utils.BillReportSplitter;
import com.example.billgenerator.utils.LocaleHelper;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class BillHistoryFragment extends Fragment {

    private enum BillFilterMode {
        ALL,
        TODAY,
        THIS_MONTH,
        PENDING_DEBT,
        ARCHIVED
    }

    private RecyclerView recyclerView;
    private View billHistoryEmpty;
    private TextView totalSalesText, totalCollectedText, totalPendingText, countBadgeText;
    private Chip billTypeChip, billSortChip;
    private BillHistoryAdapter adapter;
    private final ArrayList<BillHistoryModel> allBillsList = new ArrayList<>();
    private final ArrayList<BillHistoryModel> filteredList = new ArrayList<>();
    private databaseSystem dbHelper;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));
    private static final String TAG = "BillHistoryFragment";
    private BillFilterMode selectedFilterMode = BillFilterMode.ALL;
    private int selectedBillTypeIndex = 0; // 0=All, 1=GST, 2=Estimate
    private int selectedSortIndex = 0; // 0=Newest, 1=Oldest, 2=Highest Total, 3=Highest Pending
    private String searchQuery = "";
    private boolean privacyMode = false;
    private boolean showingArchived = false;

    private String[] getBillTypeOptions() {
        return new String[]{
                getString(R.string.bill_type_opt_all),
                getString(R.string.bill_type_opt_gst),
                getString(R.string.bill_type_opt_estimate),
                getString(R.string.bill_type_opt_return)
        };
    }

    private String[] getBillSortOptions() {
        return new String[]{
                getString(R.string.bill_sort_opt_newest),
                getString(R.string.bill_sort_opt_oldest),
                getString(R.string.bill_sort_opt_amount_desc),
                getString(R.string.bill_sort_opt_pending_first)
        };
    }

    private String getLocalizedBillType(String billType) {
        if ("GST".equalsIgnoreCase(billType)) return getString(R.string.bill_type_badge_gst);
        if ("Return".equalsIgnoreCase(billType)) return getString(R.string.pdf_return_bill);
        return getString(R.string.bill_header_estimate);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.d(TAG, "onCreate called");
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        Log.d(TAG, "onCreateView called");
        return inflater.inflate(R.layout.fragment_bill_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Log.d(TAG, "onViewCreated called");

        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.bill_history_menu, menu);
                MenuItem searchItem = menu.findItem(R.id.action_search);
                SearchView searchView = (SearchView) searchItem.getActionView();
                if (searchView != null) {
                    searchView.setQueryHint(getString(R.string.bill_hist_search_hint));
                    searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                        @Override public boolean onQueryTextSubmit(String query) {
                            searchQuery = query == null ? "" : query;
                            applyFilters();
                            return false;
                        }
                        @Override public boolean onQueryTextChange(String newText) {
                            searchQuery = newText == null ? "" : newText;
                            applyFilters();
                            return true;
                        }
                    });
                }
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                int itemId = menuItem.getItemId();
                if (itemId == R.id.action_generate_simple_pdf) {
                    generateSimpleBillsPdf();
                    return true;
                } else if (itemId == R.id.action_generate_detailed_pdf) {
                    showDetailedPdfOptionsDialog();
                    return true;
                } else if (itemId == R.id.action_export_csv) {
                    exportFilteredBillsCsv();
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        dbHelper = databaseSystem.getInstance(requireContext());
        recyclerView = view.findViewById(R.id.bill_history_recyclerView);
        billHistoryEmpty = view.findViewById(R.id.bill_history_empty);
        totalSalesText = view.findViewById(R.id.bill_history_total_sales);
        totalCollectedText = view.findViewById(R.id.bill_history_total_collected);
        totalPendingText = view.findViewById(R.id.bill_history_total_pending);
        countBadgeText = view.findViewById(R.id.bill_history_count_badge);
        billTypeChip = view.findViewById(R.id.chip_bill_type);
        billSortChip = view.findViewById(R.id.chip_bill_sort);

        setupFilterChips(view);
        setupTypeAndSortDropdowns();
        setupRecyclerView();
        UiAnimationHelper.configureEmptyState(
                billHistoryEmpty,
                R.drawable.ic_empty_bills,
                getString(R.string.bill_hist_empty_title),
                getString(R.string.bill_hist_empty_msg),
                null,
                null
        );
        loadBillHistory();
    }

    private void setupFilterChips(View view) {
        ChipGroup filterGroup = view.findViewById(R.id.bill_history_filter_group);
        if (filterGroup == null) {
            return;
        }

        filterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            boolean wantArchived = false;
            if (checkedIds == null || checkedIds.isEmpty()) {
                selectedFilterMode = BillFilterMode.ALL;
            } else {
                int checkedId = checkedIds.get(0);
                if (checkedId == R.id.chip_bill_filter_today) {
                    selectedFilterMode = BillFilterMode.TODAY;
                } else if (checkedId == R.id.chip_bill_filter_month) {
                    selectedFilterMode = BillFilterMode.THIS_MONTH;
                } else if (checkedId == R.id.chip_bill_filter_debt) {
                    selectedFilterMode = BillFilterMode.PENDING_DEBT;
                } else if (checkedId == R.id.chip_bill_filter_archive) {
                    selectedFilterMode = BillFilterMode.ARCHIVED;
                    wantArchived = true;
                } else {
                    selectedFilterMode = BillFilterMode.ALL;
                }
            }
            if (wantArchived != showingArchived) {
                showingArchived = wantArchived;
                loadBillHistory();
            } else {
                applyFilters();
            }
        });
    }

    private void setupTypeAndSortDropdowns() {
        if (billTypeChip != null) {
            String[] typeOpts = getBillTypeOptions();
            billTypeChip.setText(typeOpts[selectedBillTypeIndex] + " ▾");
            billTypeChip.setOnClickListener(v -> {
                String[] currentTypeOpts = getBillTypeOptions();
                android.widget.PopupMenu popup = new android.widget.PopupMenu(requireContext(), v);
                for (int i = 0; i < currentTypeOpts.length; i++) {
                    popup.getMenu().add(0, i, i, currentTypeOpts[i]);
                }
                popup.setOnMenuItemClickListener(item -> {
                    selectedBillTypeIndex = item.getItemId();
                    billTypeChip.setText(currentTypeOpts[selectedBillTypeIndex] + " ▾");
                    applyFilters();
                    return true;
                });
                popup.show();
            });
        }
        if (billSortChip != null) {
            String[] sortOpts = getBillSortOptions();
            billSortChip.setText(sortOpts[selectedSortIndex] + " ▾");
            billSortChip.setOnClickListener(v -> {
                String[] currentSortOpts = getBillSortOptions();
                android.widget.PopupMenu popup = new android.widget.PopupMenu(requireContext(), v);
                for (int i = 0; i < currentSortOpts.length; i++) {
                    popup.getMenu().add(0, i, i, currentSortOpts[i]);
                }
                popup.setOnMenuItemClickListener(item -> {
                    selectedSortIndex = item.getItemId();
                    billSortChip.setText(currentSortOpts[selectedSortIndex] + " ▾");
                    applyFilters();
                    return true;
                });
                popup.show();
            });
        }
    }

    private void setupRecyclerView() {
        adapter = new BillHistoryAdapter(requireContext(), filteredList);
        adapter.setOnBillListChangedListener(deletedBillId -> {
            for (int i = 0; i < allBillsList.size(); i++) {
                if (allBillsList.get(i).billId == deletedBillId) {
                    allBillsList.remove(i);
                    break;
                }
            }
            updateHeaderSummaryFromFiltered();
            UiAnimationHelper.setVisible(billHistoryEmpty, filteredList.isEmpty());
        });

        boolean isTablet = getResources().getConfiguration().smallestScreenWidthDp >= 600;
        if (isTablet) {
            recyclerView.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(getContext(), 2));
        } else {
            recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        }

        recyclerView.setAdapter(adapter);
        UiAnimationHelper.setupRecyclerViewAnimations(recyclerView);
        attachSwipeActions();
    }

    private void attachSwipeActions() {
        final float density = getResources().getDisplayMetrics().density;
        final float cornerRadius = 16f * density;
        final float verticalMargin = 4f * density;
        final float iconSize = 22f * density;
        final float padding = 18f * density;

        final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(13f * density);
        textPaint.setFakeBoldText(true);

        final int shareColor = ContextCompat.getColor(requireContext(), R.color.status_success);
        final int printColor = ContextCompat.getColor(requireContext(), R.color.jewells_gold);
        final String shareLabel = getString(R.string.bill_hist_swipe_share);
        final String printLabel = getString(R.string.bill_hist_swipe_print);

        ItemTouchHelper.SimpleCallback callback = new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) {
            @Override
            public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh, @NonNull RecyclerView.ViewHolder target) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int pos = viewHolder.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return;
                BillHistoryModel model = adapter.getItem(pos);
                adapter.notifyItemChanged(pos);
                if (model == null) return;
                if (direction == ItemTouchHelper.RIGHT) {
                    adapter.shareBillPdfForModel(model);
                } else if (direction == ItemTouchHelper.LEFT) {
                    adapter.printBillForModel(model);
                }
            }

            @Override
            public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder viewHolder,
                                    float dX, float dY, int actionState, boolean isCurrentlyActive) {
                View itemView = viewHolder.itemView;
                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && Math.abs(dX) > 4f) {
                    float top = itemView.getTop() + verticalMargin;
                    float bottom = itemView.getBottom() - verticalMargin;
                    float left = itemView.getLeft() + (4f * density);
                    float right = itemView.getRight() - (4f * density);

                    if (dX > 0) {
                        bgPaint.setColor(shareColor);
                        RectF rect = new RectF(left, top, Math.min(right, left + dX + cornerRadius), bottom);
                        c.save();
                        c.clipRect(left, top, left + dX, bottom);
                        c.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint);

                        Drawable icon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_share);
                        float iconLeft = left + padding;
                        if (icon != null) {
                            Drawable tinted = DrawableCompat.wrap(icon.mutate());
                            DrawableCompat.setTint(tinted, Color.WHITE);
                            int iTop = (int) ((top + bottom - iconSize) / 2f);
                            tinted.setBounds((int) iconLeft, iTop, (int) (iconLeft + iconSize), (int) (iTop + iconSize));
                            tinted.draw(c);
                        }
                        float textY = (top + bottom) / 2f - (textPaint.descent() + textPaint.ascent()) / 2f;
                        c.drawText(shareLabel, iconLeft + iconSize + (8f * density), textY, textPaint);
                        c.restore();
                    } else {
                        bgPaint.setColor(printColor);
                        RectF rect = new RectF(Math.max(left, right + dX - cornerRadius), top, right, bottom);
                        c.save();
                        c.clipRect(right + dX, top, right, bottom);
                        c.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint);

                        Drawable icon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_print);
                        float iconRight = right - padding;
                        if (icon != null) {
                            Drawable tinted = DrawableCompat.wrap(icon.mutate());
                            DrawableCompat.setTint(tinted, Color.WHITE);
                            int iTop = (int) ((top + bottom - iconSize) / 2f);
                            tinted.setBounds((int) (iconRight - iconSize), iTop, (int) iconRight, (int) (iTop + iconSize));
                            tinted.draw(c);
                        }
                        float textWidth = textPaint.measureText(printLabel);
                        float textY = (top + bottom) / 2f - (textPaint.descent() + textPaint.ascent()) / 2f;
                        c.drawText(printLabel, iconRight - iconSize - (8f * density) - textWidth, textY, textPaint);
                        c.restore();
                    }
                }
                super.onChildDraw(c, rv, viewHolder, dX, dY, actionState, isCurrentlyActive);
            }
        };
        new ItemTouchHelper(callback).attachToRecyclerView(recyclerView);
    }

    private void loadBillHistory() {
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        privacyMode = sp.getBoolean("enable_privacy_mode", false);
        if (adapter != null) {
            adapter.setPrivacyMode(privacyMode);
            adapter.setArchivedMode(showingArchived);
        }

        final boolean fetchArchived = showingArchived;
        databaseSystem.databaseExecutor.execute(() -> {
            ArrayList<BillHistoryModel> loaded = new ArrayList<>();
            try (Cursor cursor = fetchArchived ? dbHelper.fetchArchivedBillHistory() : dbHelper.fetchBillHistory()) {
                if (cursor != null && cursor.moveToFirst()) {
                    int billIdCol = cursor.getColumnIndexOrThrow("id");
                    int customerNameCol = cursor.getColumnIndexOrThrow("name");
                    int dateCol = cursor.getColumnIndexOrThrow("bill_date");
                    int totalCol = cursor.getColumnIndexOrThrow("total_amount");
                    int debtCol = cursor.getColumnIndexOrThrow("debt_amount");
                    int paidCol = cursor.getColumnIndex("paid_amount");
                    int typeCol = cursor.getColumnIndex("bill_type");
                    int modeCol = cursor.getColumnIndex("payment_mode");

                    do {
                        int billId = cursor.getInt(billIdCol);
                        String customerName = cursor.getString(customerNameCol);
                        String rawDate = cursor.getString(dateCol);
                        double totalAmount = cursor.getDouble(totalCol);
                        double debtAmount = cursor.getDouble(debtCol);
                        double paidAmount = paidCol != -1 ? cursor.getDouble(paidCol) : Math.max(0.0, totalAmount - debtAmount);
                        if (paidAmount <= 0.001 && debtAmount <= 0.001) {
                            paidAmount = totalAmount;
                        }
                        String billType = typeCol != -1 ? cursor.getString(typeCol) : "Estimate";
                        String paymentMode = modeCol != -1 ? cursor.getString(modeCol) : "Cash";

                        String formattedListDate = formatListDate(rawDate);
                        loaded.add(new BillHistoryModel(billId, customerName, formattedListDate, rawDate,
                                totalAmount, debtAmount, paidAmount, billType, paymentMode));
                    } while (cursor.moveToNext());
                }
            } catch (Exception e) {
                Log.e(TAG, "Error loading bill history", e);
            }

            mainHandler.post(() -> {
                if (!isAdded() || recyclerView == null) return;
                allBillsList.clear();
                allBillsList.addAll(loaded);
                applyFilters();
            });
        });
    }

    private String formatListDate(String dateStr) {
        if (dateStr == null) return getString(R.string.label_na);
        SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        SimpleDateFormat outputFormat = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
        try {
            Date date = inputFormat.parse(dateStr);
            if (date != null) return outputFormat.format(date);
        } catch (ParseException e) {
            Log.w(TAG, "Could not parse list date: " + dateStr);
        }
        return dateStr;
    }

    private String formatPdfDateTime(String dateStr) {
        if (dateStr == null) return getString(R.string.label_na);
        SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        SimpleDateFormat outputFormat = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        try {
            Date date = inputFormat.parse(dateStr);
            if (date != null) return outputFormat.format(date);
        } catch (ParseException e) {
            Log.w(TAG, "Could not parse PDF date/time: " + dateStr);
        }
        return dateStr;
    }

    private void applyFilters() {
        filteredList.clear();
        String searchText = (searchQuery == null) ? "" : searchQuery.trim().toLowerCase(Locale.getDefault());

        String todayPrefix = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        String monthPrefix = new SimpleDateFormat("yyyy-MM", Locale.US).format(new Date());

        for (BillHistoryModel bill : allBillsList) {
            boolean matchesSearch = searchText.isEmpty()
                    || (bill.customerName != null && bill.customerName.toLowerCase(Locale.getDefault()).contains(searchText))
                    || String.valueOf(bill.billId).contains(searchText)
                    || (bill.paymentMode != null && bill.paymentMode.toLowerCase(Locale.getDefault()).contains(searchText));

            if (!matchesSearch) continue;

            boolean isGst = BillReportSplitter.isGstBill(bill);
            boolean isReturn = BillReportSplitter.isReturnBill(bill);
            boolean matchesType = selectedBillTypeIndex == 0
                    || (selectedBillTypeIndex == 1 && isGst)
                    || (selectedBillTypeIndex == 2 && !isGst && !isReturn)
                    || (selectedBillTypeIndex == 3 && isReturn);

            if (!matchesType) continue;

            boolean matchesMode;
            switch (selectedFilterMode) {
                case TODAY:
                    matchesMode = bill.rawBillDate != null && bill.rawBillDate.startsWith(todayPrefix);
                    break;
                case THIS_MONTH:
                    matchesMode = bill.rawBillDate != null && bill.rawBillDate.startsWith(monthPrefix);
                    break;
                case PENDING_DEBT:
                    matchesMode = bill.debtAmount > 0.001;
                    break;
                case ALL:
                default:
                    matchesMode = true;
                    break;
            }

            if (matchesMode) {
                filteredList.add(bill);
            }
        }

        switch (selectedSortIndex) {
            case 1: // Oldest
                filteredList.sort((a, b) -> Integer.compare(a.billId, b.billId));
                break;
            case 2: // Highest Total
                filteredList.sort((a, b) -> Double.compare(b.totalAmount, a.totalAmount));
                break;
            case 3: // Pending Due First
                filteredList.sort((a, b) -> Double.compare(b.debtAmount, a.debtAmount));
                break;
            case 0:
            default: // Newest
                filteredList.sort((a, b) -> Integer.compare(b.billId, a.billId));
                break;
        }

        updateHeaderSummaryFromFiltered();

        if (adapter != null) {
            adapter.notifyDataSetChanged();
            if (recyclerView != null) {
                recyclerView.scheduleLayoutAnimation();
            }
        }
        UiAnimationHelper.setVisible(billHistoryEmpty, filteredList.isEmpty());
    }

    private void updateHeaderSummaryFromFiltered() {
        double filteredSales = 0.0;
        double filteredCollected = 0.0;
        double filteredPending = 0.0;

        for (BillHistoryModel bill : filteredList) {
            filteredSales += bill.totalAmount;
            filteredCollected += Math.max(0.0, bill.totalAmount - bill.debtAmount);
            if (bill.debtAmount > 0.001) {
                filteredPending += bill.debtAmount;
            }
        }

        if (countBadgeText != null) {
            countBadgeText.setText(filteredList.size() == 1
                    ? getString(R.string.bill_hist_bill_count_one, 1)
                    : getString(R.string.bill_hist_bills_count_fmt, filteredList.size()));
        }
        if (totalSalesText != null) {
            totalSalesText.setText(privacyMode ? "₹ ••••" : currencyFormat.format(filteredSales));
        }
        if (totalCollectedText != null) {
            totalCollectedText.setText(privacyMode ? "₹ ••••" : currencyFormat.format(filteredCollected));
        }
        if (totalPendingText != null) {
            totalPendingText.setText(privacyMode ? "₹ ••••" : currencyFormat.format(filteredPending));
        }
    }

    private void exportFilteredBillsCsv() {
        if (filteredList.isEmpty()) {
            Toast.makeText(getContext(), R.string.bill_hist_no_export, Toast.LENGTH_SHORT).show();
            return;
        }
        final ArrayList<BillHistoryModel> snapshot = new ArrayList<>(filteredList);
        databaseSystem.databaseExecutor.execute(() -> {
            try {
                StringBuilder sb = new StringBuilder();
                sb.append("Bill ID,Date,Customer,Bill Type,Payment Mode,Total Amount,Paid Amount,Pending Debt\n");
                for (BillHistoryModel b : snapshot) {
                    sb.append(b.billId).append(",")
                            .append(csvEscape(b.rawBillDate != null ? b.rawBillDate : b.billDate)).append(",")
                            .append(csvEscape(b.customerName)).append(",")
                            .append(csvEscape(b.billType)).append(",")
                            .append(csvEscape(b.paymentMode)).append(",")
                            .append(String.format(Locale.US, "%.2f", b.totalAmount)).append(",")
                            .append(String.format(Locale.US, "%.2f", b.paidAmount)).append(",")
                            .append(String.format(Locale.US, "%.2f", b.debtAmount)).append("\n");
                }

                String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
                String fileName = "Bill_History_" + timestamp + ".csv";

                File appDocDir = requireContext().getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                if (appDocDir == null) appDocDir = requireContext().getFilesDir();
                if (!appDocDir.exists() && !appDocDir.mkdirs()) {
                    Log.w(TAG, "Could not create dir: " + appDocDir.getAbsolutePath());
                }
                File localFile = new File(appDocDir, fileName);
                try (FileOutputStream fos = new FileOutputStream(localFile)) {
                    fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                    values.put(MediaStore.Downloads.MIME_TYPE, "text/csv");
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/BillGenerator");
                    Uri uri = requireContext().getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri != null) {
                        try (OutputStream os = requireContext().getContentResolver().openOutputStream(uri)) {
                            if (os != null) os.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                        }
                    }
                }

                mainHandler.post(() -> {
                    if (!isAdded() || getContext() == null) return;
                    String locationMsg = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                            ? getString(R.string.bill_hist_saved_csv_downloads_fmt, snapshot.size(), fileName)
                            : getString(R.string.bill_hist_saved_csv_path_fmt, snapshot.size(), localFile.getAbsolutePath());
                    com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                            .setTitle(R.string.bill_hist_csv_exported)
                            .setMessage(locationMsg)
                            .setPositiveButton(R.string.share_csv, (d, w) -> {
                                Uri shareUri = FileProvider.getUriForFile(requireContext(), "com.example.billgenerator.provider", localFile);
                                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                                shareIntent.setType("text/csv");
                                shareIntent.putExtra(Intent.EXTRA_STREAM, shareUri);
                                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                startActivity(Intent.createChooser(shareIntent, getString(R.string.chooser_share_bill_csv)));
                            })
                            .setNegativeButton(R.string.action_done, null));
                });
            } catch (Exception e) {
                Log.e(TAG, "Error exporting bill history CSV", e);
                mainHandler.post(() -> {
                    if (isAdded() && getContext() != null) Toast.makeText(getContext(), getString(R.string.toast_export_failed_fmt, e.getMessage()), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private String csvEscape(String value) {
        if (value == null) return "";
        String escaped = value.replace("\"", "\"\"");
        if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) {
            return "\"" + escaped + "\"";
        }
        return escaped;
    }

    private void generateSimpleBillsPdf() {
        if (filteredList.isEmpty()) {
            Toast.makeText(getContext(), R.string.bill_hist_no_pdf, Toast.LENGTH_SHORT).show();
            return;
        }

        PdfDocument document = new PdfDocument();
        int pageWidth = 595, pageHeight = 842;
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create();
        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas();
        Paint paint = new Paint();
        Paint titlePaint = new Paint();

        int x = 30, y = 50;
        final int marginBottom = 50;
        final int lineSpacing = 18;

        titlePaint.setColor(Color.BLACK);
        titlePaint.setTextSize(18f);
        titlePaint.setFakeBoldText(true);
        canvas.drawText(getString(R.string.bill_hist_summary_pdf_title), x, y, titlePaint);
        y += 25;

        paint.setTextSize(9f);
        String date = new SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(new Date());
        canvas.drawText(getString(R.string.pdf_generated_on_fmt, date), x, y, paint);
        y += 30;

        paint.setTextSize(11f);
        paint.setFakeBoldText(true);
        canvas.drawText(getString(R.string.bill_hist_col_bill_id), x, y, paint);
        canvas.drawText(getString(R.string.bill_hist_col_customer), x + 60, y, paint);
        canvas.drawText(getString(R.string.bill_hist_col_date), x + 280, y, paint);
        canvas.drawText(getString(R.string.bill_hist_col_type), x + 365, y, paint);
        canvas.drawText(getString(R.string.bill_hist_col_total), x + 430, y, paint);
        y += 20;
        canvas.drawLine(x, y - 8, pageWidth - x, y - 8, paint);
        paint.setFakeBoldText(false);
        paint.setTextSize(10f);

        for (BillHistoryModel bill : filteredList) {
            if (y > pageHeight - marginBottom) {
                document.finishPage(page);
                page = document.startPage(pageInfo);
                canvas = page.getCanvas();
                y = 50;
                paint.setTextSize(11f); paint.setFakeBoldText(true);
                canvas.drawText(getString(R.string.bill_hist_col_bill_id), x, y, paint); canvas.drawText(getString(R.string.bill_hist_col_customer), x + 60, y, paint);
                canvas.drawText(getString(R.string.bill_hist_col_date), x + 280, y, paint); canvas.drawText(getString(R.string.bill_hist_col_type), x + 365, y, paint);
                canvas.drawText(getString(R.string.bill_hist_col_total), x + 430, y, paint);
                y += 20; canvas.drawLine(x, y - 8, pageWidth - x, y - 8, paint);
                paint.setFakeBoldText(false); paint.setTextSize(10f);
            }

            canvas.drawText(String.valueOf(bill.billId), x, y, paint);
            String nameToDraw = bill.customerName.length() > 26 ? bill.customerName.substring(0, 23) + "..." : bill.customerName;
            canvas.drawText(nameToDraw, x + 60, y, paint);
            canvas.drawText(bill.billDate, x + 280, y, paint);
            canvas.drawText(getLocalizedBillType(bill.billType), x + 365, y, paint);
            canvas.drawText(currencyFormat.format(bill.totalAmount), x + 430, y, paint);
            y += lineSpacing;
        }
        document.finishPage(page);

        savePdfDocument(document, "Bill_History_Summary");
    }

    private void showDetailedPdfOptionsDialog() {
        if (filteredList.isEmpty()) {
            Toast.makeText(getContext(), R.string.bill_hist_no_detailed_pdf, Toast.LENGTH_SHORT).show();
            return;
        }
        final List<BillHistoryModel> snapshot = new ArrayList<>(filteredList);
        final BillReportSplitter.SplitResult split = BillReportSplitter.split(snapshot);

        String[] options = new String[]{
                getString(R.string.bill_hist_pdf_opt_all_fmt, snapshot.size()),
                getString(R.string.bill_hist_pdf_opt_estimate_fmt, split.estimateBills.size()),
                getString(R.string.bill_hist_pdf_opt_gst_fmt, split.gstBills.size()),
                getString(R.string.bill_hist_pdf_opt_return_fmt, split.returnBills.size()),
                getString(R.string.bill_hist_pdf_opt_separate_all)
        };

        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.bill_hist_detailed_pdf_dialog_title)
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            exportDetailedPdfAsync(
                                    snapshot,
                                    getString(R.string.bill_hist_detailed_pdf_title),
                                    BillReportSplitter.getBaseFileName(BillReportSplitter.ReportCategory.ALL)
                            );
                            break;
                        case 1:
                            if (split.estimateBills.isEmpty()) {
                                Toast.makeText(getContext(), R.string.bill_hist_no_estimate_bills, Toast.LENGTH_SHORT).show();
                            } else {
                                exportDetailedPdfAsync(
                                        split.estimateBills,
                                        getString(R.string.bill_hist_detailed_estimate_title),
                                        BillReportSplitter.getBaseFileName(BillReportSplitter.ReportCategory.ESTIMATE)
                                );
                            }
                            break;
                        case 2:
                            if (split.gstBills.isEmpty()) {
                                Toast.makeText(getContext(), R.string.bill_hist_no_gst_bills, Toast.LENGTH_SHORT).show();
                            } else {
                                exportDetailedPdfAsync(
                                        split.gstBills,
                                        getString(R.string.bill_hist_detailed_gst_title),
                                        BillReportSplitter.getBaseFileName(BillReportSplitter.ReportCategory.GST)
                                );
                            }
                            break;
                        case 3:
                            if (split.returnBills.isEmpty()) {
                                Toast.makeText(getContext(), R.string.bill_hist_no_return_bills, Toast.LENGTH_SHORT).show();
                            } else {
                                exportDetailedPdfAsync(
                                        split.returnBills,
                                        getString(R.string.bill_hist_detailed_return_title),
                                        BillReportSplitter.getBaseFileName(BillReportSplitter.ReportCategory.RETURN)
                                );
                            }
                            break;
                        case 4:
                            exportAllSeparateDetailedPdfsAsync(split);
                            break;
                    }
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void exportDetailedPdfAsync(List<BillHistoryModel> bills, String reportTitle, String baseFileName) {
        if (bills == null || bills.isEmpty() || getContext() == null) return;
        final Context resCtx = LocaleHelper.onAttach(requireContext().getApplicationContext());
        final List<BillHistoryModel> billsCopy = new ArrayList<>(bills);

        databaseSystem.databaseExecutor.execute(() -> {
            PdfDocument document = buildDetailedBillsPdfDocument(resCtx, billsCopy, reportTitle);
            String savedTarget = savePdfDocumentToStorage(resCtx, document, baseFileName);
            mainHandler.post(() -> {
                if (!isAdded() || getContext() == null) return;
                if (savedTarget != null) {
                    String msg = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                            ? getString(R.string.toast_saved_downloads_fmt, savedTarget)
                            : getString(R.string.toast_saved_path_fmt, savedTarget);
                    Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(getContext(), getString(R.string.toast_error_saving_pdf_fmt, "IO Error"), Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void exportAllSeparateDetailedPdfsAsync(BillReportSplitter.SplitResult split) {
        if (getContext() == null) return;
        final Context resCtx = LocaleHelper.onAttach(requireContext().getApplicationContext());
        final String estTitle = getString(R.string.bill_hist_detailed_estimate_title);
        final String gstTitle = getString(R.string.bill_hist_detailed_gst_title);
        final String retTitle = getString(R.string.bill_hist_detailed_return_title);

        databaseSystem.databaseExecutor.execute(() -> {
            List<String> savedNames = new ArrayList<>();
            if (!split.estimateBills.isEmpty()) {
                PdfDocument doc = buildDetailedBillsPdfDocument(resCtx, split.estimateBills, estTitle);
                String saved = savePdfDocumentToStorage(resCtx, doc, BillReportSplitter.getBaseFileName(BillReportSplitter.ReportCategory.ESTIMATE));
                if (saved != null) savedNames.add(saved);
            }
            if (!split.gstBills.isEmpty()) {
                PdfDocument doc = buildDetailedBillsPdfDocument(resCtx, split.gstBills, gstTitle);
                String saved = savePdfDocumentToStorage(resCtx, doc, BillReportSplitter.getBaseFileName(BillReportSplitter.ReportCategory.GST));
                if (saved != null) savedNames.add(saved);
            }
            if (!split.returnBills.isEmpty()) {
                PdfDocument doc = buildDetailedBillsPdfDocument(resCtx, split.returnBills, retTitle);
                String saved = savePdfDocumentToStorage(resCtx, doc, BillReportSplitter.getBaseFileName(BillReportSplitter.ReportCategory.RETURN));
                if (saved != null) savedNames.add(saved);
            }

            mainHandler.post(() -> {
                if (!isAdded() || getContext() == null) return;
                if (savedNames.isEmpty()) {
                    Toast.makeText(getContext(), R.string.bill_hist_no_detailed_pdf, Toast.LENGTH_SHORT).show();
                } else {
                    String joined = String.join("\n• ", savedNames);
                    Toast.makeText(
                            getContext(),
                            getString(R.string.bill_hist_saved_separate_pdfs_fmt, savedNames.size(), "• " + joined),
                            Toast.LENGTH_LONG
                    ).show();
                }
            });
        });
    }

    private String getLocalizedBillType(Context ctx, String billType) {
        if ("GST".equalsIgnoreCase(billType) || "GST Bill".equalsIgnoreCase(billType)) {
            return ctx.getString(R.string.bill_type_badge_gst);
        }
        if ("Return".equalsIgnoreCase(billType)) {
            return ctx.getString(R.string.pdf_return_bill);
        }
        return ctx.getString(R.string.bill_header_estimate);
    }

    private String getLocalizedPaymentMode(Context ctx, String paymentMode) {
        if (paymentMode == null || paymentMode.trim().isEmpty()) return ctx.getString(R.string.label_na);
        if ("Cash".equalsIgnoreCase(paymentMode)) return ctx.getString(R.string.label_cash);
        if ("Online / UPI".equalsIgnoreCase(paymentMode) || "Online".equalsIgnoreCase(paymentMode)) return ctx.getString(R.string.label_online_upi);
        if ("Split".equalsIgnoreCase(paymentMode)) return ctx.getString(R.string.label_split);
        if ("Credit/Due".equalsIgnoreCase(paymentMode)) return ctx.getString(R.string.label_credit_due);
        return paymentMode.trim();
    }

    private String safeValue(Context ctx, String value) {
        return (value == null || value.trim().isEmpty()) ? ctx.getString(R.string.label_na) : value.trim();
    }

    private PdfDocument buildDetailedBillsPdfDocument(Context ctx, List<BillHistoryModel> bills, String reportTitle) {
        PdfDocument document = new PdfDocument();
        int pageWidth = 595, pageHeight = 842;
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create();
        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas();

        Paint paint = new Paint();
        paint.setTextSize(10f);
        paint.setColor(Color.BLACK);

        Paint boldPaint = new Paint(paint);
        boldPaint.setFakeBoldText(true);

        Paint headerPaint = new Paint(boldPaint);
        headerPaint.setTextSize(12f);

        Paint titlePaint = new Paint(headerPaint);
        titlePaint.setTextSize(18f);

        Paint smallPaint = new Paint(paint);
        smallPaint.setTextSize(9f);

        int x = 30;
        int y = 50;
        final int lineSpacing = 16;
        final int itemIndent = x + 15;
        final int sectionSpacing = 25;
        final int marginBottom = 50;

        canvas.drawText(reportTitle, x, y, titlePaint);
        y += 25;
        String date = new SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(new Date());
        canvas.drawText(ctx.getString(R.string.pdf_generated_on_fmt, date), x, y, smallPaint);
        y += sectionSpacing;

        for (BillHistoryModel billSummary : bills) {
            int estimatedHeight = 8 * lineSpacing;
            if (y > pageHeight - marginBottom - estimatedHeight) {
                document.finishPage(page);
                page = document.startPage(pageInfo);
                canvas = page.getCanvas();
                y = 50;
            }

            Cursor billCursor = dbHelper.getBillDetails(billSummary.billId);
            if (billCursor != null && billCursor.moveToFirst()) {
                try {
                    String custName = billCursor.getString(billCursor.getColumnIndexOrThrow("name"));
                    String custPhone = billCursor.getString(billCursor.getColumnIndexOrThrow("phone"));
                    String billDateTime = formatPdfDateTime(billCursor.getString(billCursor.getColumnIndexOrThrow("bill_date")));
                    double goldRate = billCursor.getDouble(billCursor.getColumnIndexOrThrow("calc_gold_rate"));
                    double silverRate = billCursor.getDouble(billCursor.getColumnIndexOrThrow("calc_silver_rate"));
                    double totalAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("total_amount"));
                    int billedAmountIndex = billCursor.getColumnIndex("billed_amount");
                    int paidAmountIndex = billCursor.getColumnIndex("paid_amount");
                    double billedAmount = billedAmountIndex != -1 ? billCursor.getDouble(billedAmountIndex) : totalAmount;
                    double paidAmount = paidAmountIndex != -1 ? billCursor.getDouble(paidAmountIndex) : totalAmount;
                    double gstPercent = billCursor.getDouble(billCursor.getColumnIndexOrThrow("gst_percent"));
                    String paymentMode = billCursor.getString(billCursor.getColumnIndexOrThrow("payment_mode"));
                    String paymentDetails = billCursor.getString(billCursor.getColumnIndexOrThrow("payment_details"));
                    String returnItemType = billCursor.getString(billCursor.getColumnIndexOrThrow("return_item_type"));
                    double returnItemWeight = billCursor.getDouble(billCursor.getColumnIndexOrThrow("return_item_weight"));
                    double returnItemDeduction = billCursor.getDouble(billCursor.getColumnIndexOrThrow("return_item_deduct_amount"));
                    String debtDueDate = billCursor.getString(billCursor.getColumnIndexOrThrow("debt_due_date"));
                    double debtAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("debt_amount"));

                    canvas.drawText(ctx.getString(R.string.bill_hist_pdf_bill_header_fmt, billSummary.billId, getLocalizedBillType(ctx, billSummary.billType)), x, y, headerPaint);
                    y += lineSpacing;
                    canvas.drawText(ctx.getString(R.string.bill_hist_pdf_customer_fmt, safeValue(ctx, custName), safeValue(ctx, custPhone)), x, y, paint);
                    y += lineSpacing;
                    canvas.drawText(ctx.getString(R.string.bill_hist_pdf_date_fmt, billDateTime), x, y, paint);
                    y += lineSpacing;
                    canvas.drawText(ctx.getString(R.string.bill_hist_pdf_payment_fmt, getLocalizedPaymentMode(ctx, paymentMode), safeValue(ctx, paymentDetails)), x, y, paint);
                    y += lineSpacing;
                    canvas.drawText(ctx.getString(R.string.bill_hist_pdf_amounts_fmt,
                            currencyFormat.format(billedAmount),
                            currencyFormat.format(paidAmount),
                            currencyFormat.format(debtAmount)), x, y, paint);
                    y += lineSpacing;
                    if (debtAmount > 0.001) {
                        canvas.drawText(ctx.getString(R.string.bill_hist_pdf_due_date_fmt, safeValue(ctx, debtDueDate)), x, y, paint);
                        y += lineSpacing;
                    }
                    if (goldRate > 0 || silverRate > 0) {
                        canvas.drawText(ctx.getString(R.string.bill_hist_pdf_rates_fmt,
                                currencyFormat.format(goldRate), currencyFormat.format(silverRate)), x, y, paint);
                        y += lineSpacing;
                    }
                    if (gstPercent > 0) {
                        canvas.drawText(ctx.getString(R.string.bill_hist_pdf_gst_fmt, gstPercent), x, y, paint);
                        y += lineSpacing;
                    }

                    boolean hasReturnItems = false;
                    try (Cursor returnCursor = dbHelper.getReturnItemsForBill(billSummary.billId)) {
                        if (returnCursor != null && returnCursor.moveToFirst()) {
                            hasReturnItems = true;
                            int rTypeCol = returnCursor.getColumnIndexOrThrow("return_type");
                            int rWeightCol = returnCursor.getColumnIndexOrThrow("return_weight");
                            int rDeductCol = returnCursor.getColumnIndexOrThrow("return_deduct_amount");

                            canvas.drawText(ctx.getString(R.string.bill_hist_pdf_return_items), x, y, boldPaint);
                            y += lineSpacing;

                            do {
                                if (y > pageHeight - marginBottom) {
                                    document.finishPage(page);
                                    page = document.startPage(pageInfo);
                                    canvas = page.getCanvas();
                                    y = 50;
                                    canvas.drawText(ctx.getString(R.string.bill_hist_pdf_bill_continued_fmt, billSummary.billId), x, y, headerPaint); y += lineSpacing;
                                    canvas.drawText(ctx.getString(R.string.bill_hist_pdf_return_items_cont), x, y, boldPaint); y += lineSpacing;
                                }

                                String rType = returnCursor.getString(rTypeCol);
                                double rWeight = returnCursor.getDouble(rWeightCol);
                                double rDeduct = returnCursor.getDouble(rDeductCol);

                                canvas.drawText(ctx.getString(R.string.bill_hist_pdf_return_line_fmt,
                                        rType, rWeight, currencyFormat.format(rDeduct)), itemIndent, y, paint);
                                y += lineSpacing;
                            } while (returnCursor.moveToNext());
                        }
                    }

                    if (!hasReturnItems) {
                        boolean hasOldReturn = (returnItemType != null && !returnItemType.trim().isEmpty())
                                || returnItemWeight > 0.001
                                || returnItemDeduction > 0.001;

                        if (hasOldReturn) {
                            canvas.drawText(ctx.getString(R.string.bill_hist_pdf_return_item), x, y, boldPaint);
                            y += lineSpacing;
                            canvas.drawText(ctx.getString(R.string.bill_hist_pdf_return_line_fmt,
                                    safeValue(ctx, returnItemType), returnItemWeight, currencyFormat.format(returnItemDeduction)), itemIndent, y, paint);
                            y += lineSpacing;
                        }
                    }

                    y += 5;
                    canvas.drawText(ctx.getString(R.string.bill_hist_pdf_items_purchased), x, y, boldPaint);
                    y += lineSpacing;

                } catch (Exception e) {
                    Log.e(TAG, "Error reading bill details cursor for PDF", e);
                    canvas.drawText(ctx.getString(R.string.bill_hist_pdf_error_loading_fmt, billSummary.billId), x, y, paint);
                    y += lineSpacing;
                } finally {
                    billCursor.close();
                }

                Cursor itemCursor = dbHelper.getItemsForBill(billSummary.billId);
                boolean itemsFound = false;
                if (itemCursor != null) {
                    try {
                        if (itemCursor.moveToFirst()) {
                            itemsFound = true;
                            int nameCol = itemCursor.getColumnIndexOrThrow("name");
                            int weightCol = itemCursor.getColumnIndexOrThrow("weight");
                            int typeCol = itemCursor.getColumnIndexOrThrow("type");
                            int itemIndex = 1;
                            do {
                                if (y > pageHeight - marginBottom) {
                                    document.finishPage(page);
                                    page = document.startPage(pageInfo);
                                    canvas = page.getCanvas();
                                    y = 50;
                                    canvas.drawText(ctx.getString(R.string.bill_hist_pdf_bill_continued_fmt, billSummary.billId), x, y, headerPaint); y += lineSpacing;
                                    canvas.drawText(ctx.getString(R.string.bill_hist_pdf_items_purchased_cont), x, y, boldPaint); y += lineSpacing;
                                }

                                String iName = itemCursor.getString(nameCol);
                                double iWeight = itemCursor.getDouble(weightCol);
                                String iType = itemCursor.getString(typeCol);
                                canvas.drawText(ctx.getString(R.string.bill_hist_pdf_item_line_fmt,
                                        itemIndex, safeValue(ctx, iName), safeValue(ctx, iType), iWeight), itemIndent, y, paint);
                                y += lineSpacing;
                                itemIndex++;
                            } while (itemCursor.moveToNext());
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error reading item cursor for PDF", e);
                        canvas.drawText(ctx.getString(R.string.bill_hist_pdf_error_items), itemIndent, y, paint);
                        y += lineSpacing;
                    } finally {
                        itemCursor.close();
                    }
                }

                if (!itemsFound) {
                    canvas.drawText(ctx.getString(R.string.bill_hist_pdf_no_items), itemIndent, y, paint);
                    y += lineSpacing;
                }

                if (y > pageHeight - marginBottom - lineSpacing) {
                    document.finishPage(page);
                    page = document.startPage(pageInfo);
                    canvas = page.getCanvas();
                    y = 50;
                }
                canvas.drawText(ctx.getString(R.string.bill_hist_pdf_total_fmt, currencyFormat.format(billSummary.totalAmount)), x, y, boldPaint);
                y += sectionSpacing;

                if (y < pageHeight - marginBottom) {
                    canvas.drawLine(x, y - (sectionSpacing / 2f), pageWidth - x, y - (sectionSpacing / 2f), paint);
                }
            } else {
                canvas.drawText(ctx.getString(R.string.bill_hist_pdf_bill_id_only_fmt, billSummary.billId), x, y, headerPaint); y += lineSpacing;
                canvas.drawText(ctx.getString(R.string.bill_hist_pdf_customer_only_fmt, billSummary.customerName), x, y, paint); y += lineSpacing;
                canvas.drawText(ctx.getString(R.string.bill_hist_pdf_error_details), x, y, paint); y += lineSpacing;
                canvas.drawText(ctx.getString(R.string.bill_hist_pdf_total_fmt, currencyFormat.format(billSummary.totalAmount)), x, y, boldPaint); y += sectionSpacing;
                if (y < pageHeight - marginBottom) canvas.drawLine(x, y - (sectionSpacing / 2f), pageWidth - x, y - (sectionSpacing / 2f), paint);
                if (billCursor != null) billCursor.close();
            }
        }

        document.finishPage(page);
        return document;
    }

    private void savePdfDocument(PdfDocument document, String baseFileName) {
        String savedTarget = savePdfDocumentToStorage(requireContext().getApplicationContext(), document, baseFileName);
        if (savedTarget != null) {
            String msg = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    ? getString(R.string.toast_saved_downloads_fmt, savedTarget)
                    : getString(R.string.toast_saved_path_fmt, savedTarget);
            Toast.makeText(getContext(), msg, Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(getContext(), getString(R.string.toast_error_saving_pdf_fmt, "IO Error"), Toast.LENGTH_LONG).show();
        }
    }

    @Nullable
    private String savePdfDocumentToStorage(Context ctx, PdfDocument document, String baseFileName) {
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = baseFileName + "_" + timestamp + ".pdf";

        Uri uri = null;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                uri = ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) { throw new IOException("Failed to create MediaStore entry for PDF."); }

                try (OutputStream outputStream = ctx.getContentResolver().openOutputStream(uri)) {
                    if (outputStream == null) { throw new IOException("Failed to open output stream for URI: " + uri); }
                    document.writeTo(outputStream);
                }
                return fileName;
            } else {
                File dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                if (dir == null) dir = ctx.getFilesDir();
                if (!dir.exists() && !dir.mkdirs()) {
                    Log.w(TAG, "Could not create dir: " + dir.getAbsolutePath());
                }
                File outFile = new File(dir, fileName);
                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    document.writeTo(fos);
                }
                return outFile.getAbsolutePath();
            }
        } catch (IOException | IllegalStateException e) {
            Log.e(TAG, "Error saving PDF", e);
            if (uri != null) {
                try { ctx.getContentResolver().delete(uri, null, null); } catch (Exception ignored) {}
            }
            return null;
        } finally {
            document.close();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
        recyclerView = null;
        billHistoryEmpty = null;
        totalSalesText = null;
        totalCollectedText = null;
        totalPendingText = null;
        countBadgeText = null;
        billTypeChip = null;
        billSortChip = null;
        adapter = null;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (dbHelper != null) {
            loadBillHistory();
        }
    }
}
