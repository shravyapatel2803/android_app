package com.example.billgenerator.fragments;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.R;
import com.example.billgenerator.adapters.NotificationHistoryAdapter;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.models.NotificationHistoryItem;
import com.example.billgenerator.ui.UiAnimationHelper;

import java.text.NumberFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class NotificationHistoryFragment extends Fragment {

    private final ArrayList<NotificationHistoryItem> items = new ArrayList<>();
    private NotificationHistoryAdapter adapter;
    private databaseSystem dbHelper;
    private View emptyView;
    private RecyclerView recyclerView;
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));
    private static final String TAG = "NotificationHistoryFrag";
    private static final String PREFS_NAME = "notification_prefs";
    private static final String KEY_AUTO_CLEAR_DAYS = "auto_clear_days";

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_notification_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menu.add(0, 1, 0, R.string.notif_menu_autoclear).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
                menu.add(0, 2, 1, R.string.notif_menu_clear_all).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                if (menuItem.getItemId() == 1) {
                    showAutoClearDialog();
                    return true;
                } else if (menuItem.getItemId() == 2) {
                    com.example.billgenerator.security.ScreenSecurityHelper.showSecurePlatformAlertDialog(new AlertDialog.Builder(requireContext())
                            .setTitle(R.string.notif_clear_title)
                            .setMessage(R.string.notif_clear_msg)
                            .setPositiveButton(R.string.notif_menu_clear_all, (dialog, which) -> {
                                dbHelper.clearAllNotifications();
                                loadData();
                                Toast.makeText(requireContext(), R.string.action_done, Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton(R.string.action_cancel, null));
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        dbHelper = databaseSystem.getInstance(requireContext());

        recyclerView = view.findViewById(R.id.notification_history_recycler);
        emptyView = view.findViewById(R.id.notification_history_empty);

        adapter = new NotificationHistoryAdapter(items);
        adapter.setOnItemClickListener(this::showBillDetailDialog);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setAdapter(adapter);
        UiAnimationHelper.setupRecyclerViewAnimations(recyclerView);
        UiAnimationHelper.configureEmptyState(
                emptyView,
                R.drawable.ic_empty_notifications,
                getString(R.string.notif_empty_title),
                getString(R.string.notif_empty_msg),
                null,
                null
        );
    }

    @Override
    public void onResume() {
        super.onResume();
        performAutoClear();
        loadData();
    }

    private void performAutoClear() {
        SharedPreferences prefs = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int days = prefs.getInt(KEY_AUTO_CLEAR_DAYS, -1); // -1 means never
        if (days > 0) {
            dbHelper.clearOldNotifications(days);
        }
    }

    private void loadData() {
        items.clear();
        Cursor cursor = null;
        try {
            cursor = dbHelper.fetchNotificationHistory();
            if (cursor != null && cursor.moveToFirst()) {
                int billIdCol = cursor.getColumnIndexOrThrow("bill_id");
                int customerCol = cursor.getColumnIndexOrThrow("customer_name");
                int messageCol = cursor.getColumnIndexOrThrow("message");
                int typeCol = cursor.getColumnIndexOrThrow("notification_type");
                int dateCol = cursor.getColumnIndexOrThrow("notified_date");
                int createdCol = cursor.getColumnIndexOrThrow("created_at");
                do {
                    items.add(new NotificationHistoryItem(
                            cursor.getInt(billIdCol),
                            cursor.getString(customerCol),
                            cursor.getString(messageCol),
                            cursor.getString(typeCol),
                            cursor.getString(dateCol),
                            cursor.getString(createdCol)
                    ));
                } while (cursor.moveToNext());
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }

        adapter.notifyDataSetChanged();
        if (!items.isEmpty() && recyclerView != null) {
            recyclerView.scheduleLayoutAnimation();
        }
        UiAnimationHelper.setVisible(emptyView, items.isEmpty());
    }

    private void showBillDetailDialog(NotificationHistoryItem item) {
        final Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.bill_detail_dialog);

        Window window = dialog.getWindow();
        if (window != null) {
            com.example.billgenerator.security.ScreenSecurityHelper.secureWindow(requireContext(), window);
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        Toolbar toolbar = dialog.findViewById(R.id.toolbar_bill_detail);
        TextView detailCustomerName = dialog.findViewById(R.id.detail_customer_name);
        TextView detailCustomerPhone = dialog.findViewById(R.id.detail_customer_phone);
        TextView detailBillId = dialog.findViewById(R.id.detail_bill_id);
        TextView detailBillDate = dialog.findViewById(R.id.detail_bill_date);
        TextView detailBillTypeBadge = dialog.findViewById(R.id.detail_bill_type_badge);
        TextView detailItemsCount = dialog.findViewById(R.id.detail_items_count);
        TextView detailBilledAmount = dialog.findViewById(R.id.detail_billed_amount);
        TextView detailPaidAmount = dialog.findViewById(R.id.detail_paid_amount);
        TextView detailDebtStatus = dialog.findViewById(R.id.detail_debt_status);
        TextView detailTotalAmount = dialog.findViewById(R.id.detail_total_amount);
        LinearLayout itemsContainer = dialog.findViewById(R.id.container_bill_items);

        // Hide action buttons as this is a read-only view from notifications
        View actionsContainer = dialog.findViewById(R.id.bill_detail_actions_container);
        if (actionsContainer != null) {
            actionsContainer.setVisibility(View.GONE);
        }

        if (toolbar != null) {
            toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
            if (toolbar.getNavigationIcon() != null) {
                toolbar.getNavigationIcon().setTint(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.jewells_hero_title));
            }
            toolbar.setNavigationOnClickListener(v -> dialog.dismiss());
            toolbar.setTitle(getString(R.string.bill_number_fmt, item.billId));
        }

        Cursor billCursor = dbHelper.getBillDetails(item.billId);
        if (billCursor != null && billCursor.moveToFirst()) {
            try {
                if (detailCustomerName != null) detailCustomerName.setText(billCursor.getString(billCursor.getColumnIndexOrThrow("name")));
                if (detailCustomerPhone != null) detailCustomerPhone.setText(billCursor.getString(billCursor.getColumnIndexOrThrow("phone")));
                if (detailBillId != null) detailBillId.setText(getString(R.string.bill_number_fmt, item.billId));
                if (detailBillDate != null) detailBillDate.setText(formatDialogDateTime(billCursor.getString(billCursor.getColumnIndexOrThrow("bill_date"))));

                double totalAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("total_amount"));
                double debtAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("debt_amount"));
                int billTypeCol = billCursor.getColumnIndex("bill_type");
                String billType = billTypeCol != -1 ? billCursor.getString(billTypeCol) : "Estimate";
                if (detailBillTypeBadge != null) {
                    boolean isGst = "GST".equalsIgnoreCase(billType);
                    boolean isReturn = "Return".equalsIgnoreCase(billType) || (totalAmount < 0 && !isGst);
                    if (isGst) {
                        detailBillTypeBadge.setText(R.string.bill_type_badge_gst);
                        detailBillTypeBadge.setBackgroundResource(R.drawable.bg_badge_gold);
                        detailBillTypeBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_gold_container));
                    } else if (isReturn) {
                        detailBillTypeBadge.setText(R.string.bill_type_badge_return);
                        detailBillTypeBadge.setBackgroundResource(R.drawable.bg_badge_gold);
                        detailBillTypeBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_gold_container));
                    } else {
                        detailBillTypeBadge.setText(R.string.bill_type_badge_estimate);
                        detailBillTypeBadge.setBackgroundResource(R.drawable.bg_badge_navy);
                        detailBillTypeBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_navy_container));
                    }
                }

                int billedAmountIndex = billCursor.getColumnIndex("billed_amount");
                int paidAmountIndex = billCursor.getColumnIndex("paid_amount");
                double billedAmount = billedAmountIndex != -1 ? billCursor.getDouble(billedAmountIndex) : totalAmount;
                double paidAmount = paidAmountIndex != -1 ? billCursor.getDouble(paidAmountIndex) : Math.max(0.0, totalAmount - debtAmount);

                if (detailBilledAmount != null) detailBilledAmount.setText(currencyFormat.format(billedAmount));
                if (detailPaidAmount != null) detailPaidAmount.setText(currencyFormat.format(paidAmount));
                if (detailDebtStatus != null) {
                    if (debtAmount > 0.001) {
                        detailDebtStatus.setText(getString(R.string.bill_status_due_fmt, currencyFormat.format(debtAmount)));
                        detailDebtStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_error));
                    } else {
                        detailDebtStatus.setText(R.string.bill_status_cleared);
                        detailDebtStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_success));
                    }
                }
                if (detailTotalAmount != null) detailTotalAmount.setText(currencyFormat.format(totalAmount));

                if (itemsContainer != null) {
                    itemsContainer.removeAllViews();
                    int itemCount = 0;
                    int onSurfaceColor = ContextCompat.getColor(requireContext(), R.color.jewells_on_surface);
                    int onSurfaceVariantColor = ContextCompat.getColor(requireContext(), R.color.jewells_on_surface_variant);
                    int dividerColor = ContextCompat.getColor(requireContext(), R.color.jewells_card_stroke);
                    float density = getResources().getDisplayMetrics().density;

                    try (Cursor itemCursor = dbHelper.getItemsForBill(item.billId)) {
                        if (itemCursor != null && itemCursor.moveToFirst()) {
                            do {
                                if (itemCount > 0) {
                                    View divider = new View(requireContext());
                                    divider.setLayoutParams(new LinearLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, (int) (1 * density))));
                                    divider.setBackgroundColor(dividerColor);
                                    itemsContainer.addView(divider);
                                }
                                String name = itemCursor.getString(itemCursor.getColumnIndexOrThrow("name"));
                                double weight = itemCursor.getDouble(itemCursor.getColumnIndexOrThrow("weight"));

                                LinearLayout row = new LinearLayout(requireContext());
                                row.setOrientation(LinearLayout.HORIZONTAL);
                                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                                int vPad = (int) (8 * density);
                                row.setPadding(0, vPad, 0, vPad);

                                TextView nameTv = new TextView(requireContext());
                                nameTv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                                nameTv.setText(name);
                                nameTv.setTextColor(onSurfaceColor);
                                nameTv.setTextSize(14f);
                                nameTv.setTypeface(null, android.graphics.Typeface.BOLD);

                                TextView weightTv = new TextView(requireContext());
                                weightTv.setText(String.format(Locale.getDefault(), "%.3f g", weight));
                                weightTv.setTextColor(onSurfaceVariantColor);
                                weightTv.setTextSize(13.5f);
                                weightTv.setTypeface(null, android.graphics.Typeface.BOLD);

                                row.addView(nameTv);
                                row.addView(weightTv);
                                itemsContainer.addView(row);
                                itemCount++;
                            } while (itemCursor.moveToNext());
                        }
                    }
                    if (detailItemsCount != null) {
                        if (itemCount > 0) {
                            detailItemsCount.setText(getString(
                                    itemCount == 1 ? R.string.bill_detail_item_count_one : R.string.bill_detail_item_count_many,
                                    itemCount));
                            detailItemsCount.setVisibility(View.VISIBLE);
                        } else {
                            detailItemsCount.setVisibility(View.GONE);
                        }
                    }
                }

            } catch (Exception e) {
                Log.e(TAG, "Error showing bill details", e);
            } finally {
                billCursor.close();
            }
        } else if (billCursor != null) {
            billCursor.close();
        }

        dialog.show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        recyclerView = null;
        emptyView = null;
    }

    private String formatDialogDateTime(String dateStr) {
        if (dateStr == null) return getString(R.string.label_na);
        SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        SimpleDateFormat outputFormat = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        try {
            Date date = inputFormat.parse(dateStr);
            if (date != null) return outputFormat.format(date);
        } catch (ParseException e) {
            Log.w(TAG, "Could not parse date: " + dateStr);
        }
        return dateStr;
    }

    private void showAutoClearDialog() {
        String[] options = {
                getString(R.string.notif_opt_24h),
                getString(R.string.notif_opt_7d),
                getString(R.string.notif_opt_15d),
                getString(R.string.notif_opt_90d),
                getString(R.string.notif_opt_never)
        };
        final int[] values = {1, 7, 15, 90, -1};

        SharedPreferences prefs = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int currentDays = prefs.getInt(KEY_AUTO_CLEAR_DAYS, -1);
        int selectedIndex = 4;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == currentDays) {
                selectedIndex = i;
                break;
            }
        }

        com.example.billgenerator.security.ScreenSecurityHelper.showSecurePlatformAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.notif_autoclear_title)
                .setSingleChoiceItems(options, selectedIndex, (dialog, which) -> {
                    prefs.edit().putInt(KEY_AUTO_CLEAR_DAYS, values[which]).apply();
                    Toast.makeText(requireContext(), R.string.action_done, Toast.LENGTH_SHORT).show();
                    performAutoClear();
                    loadData();
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.action_cancel, null));
    }
}
