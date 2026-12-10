package com.example.billgenerator.adapters;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.net.Uri;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import com.example.billgenerator.MainActivity;
import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.fragments.GenerateBillFragment;
import com.example.billgenerator.models.BillHistoryModel;
import com.example.billgenerator.utils.PdfUtils;
import com.example.billgenerator.utils.PrinterUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.NumberFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class BillHistoryAdapter extends RecyclerView.Adapter<BillHistoryAdapter.ViewHolder> {

    private final Context context;
    private final ArrayList<BillHistoryModel> billList;
    private final databaseSystem dbHelper;
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));
    private static final String TAG = "BillHistoryAdapter";
    private boolean privacyMode = false;
    private boolean archivedMode = false;
    private OnBillListChangedListener billListChangedListener;

    public interface OnBillListChangedListener {
        void onBillDeleted(int billId);
    }

    public BillHistoryAdapter(Context context, ArrayList<BillHistoryModel> billList) {
        this.context = context;
        this.billList = billList;
        this.dbHelper = databaseSystem.getInstance(context);
        Log.d(TAG, "Adapter created with " + billList.size() + " bills.");
    }

    public void setPrivacyMode(boolean privacyMode) {
        this.privacyMode = privacyMode;
    }

    public void setArchivedMode(boolean archivedMode) {
        this.archivedMode = archivedMode;
    }

    public void setOnBillListChangedListener(OnBillListChangedListener listener) {
        this.billListChangedListener = listener;
    }

    @Nullable
    public BillHistoryModel getItem(int position) {
        if (position >= 0 && position < billList.size()) {
            return billList.get(position);
        }
        return null;
    }

    public void shareBillPdfForModel(@NonNull BillHistoryModel model) {
        sharePdfBillAsync(model.billId, null);
    }

    public void printBillForModel(@NonNull BillHistoryModel model) {
        PrinterUtils.printBill(context, model.billId);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.bill_history_item_layout, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        BillHistoryModel model = billList.get(position);

        holder.customerName.setText(model.customerName);
        holder.billId.setText(context.getString(R.string.bill_number_fmt, model.billId));
        holder.billDate.setText(String.format(Locale.getDefault(), "%s • %s", model.billDate, localizePaymentMode(model.paymentMode)));
        holder.totalAmount.setText(privacyMode ? "₹ ••••" : currencyFormat.format(model.totalAmount));

        if (holder.billTypeBadge != null) {
            boolean isGst = "GST".equalsIgnoreCase(model.billType);
            boolean isReturn = "Return".equalsIgnoreCase(model.billType) || (model.totalAmount < 0 && !isGst);
            if (isGst) {
                holder.billTypeBadge.setText(R.string.bill_type_badge_gst);
                holder.billTypeBadge.setBackgroundResource(R.drawable.bg_badge_gold);
                holder.billTypeBadge.setTextColor(ContextCompat.getColor(context, R.color.jewells_on_gold_container));
            } else if (isReturn) {
                holder.billTypeBadge.setText(R.string.bill_type_badge_ret);
                holder.billTypeBadge.setBackgroundResource(R.drawable.bg_soft_pill);
                holder.billTypeBadge.setTextColor(ContextCompat.getColor(context, R.color.jewells_on_surface));
            } else {
                holder.billTypeBadge.setText(R.string.bill_type_badge_est);
                holder.billTypeBadge.setBackgroundResource(R.drawable.bg_badge_navy);
                holder.billTypeBadge.setTextColor(ContextCompat.getColor(context, R.color.jewells_on_navy_container));
            }
        }

        if (holder.billStatusBadge != null) {
            boolean isReturn = "Return".equalsIgnoreCase(model.billType) || model.totalAmount < 0;
            if (model.debtAmount > 0.001) {
                holder.billStatusBadge.setText(privacyMode
                        ? context.getString(R.string.bill_status_due_upper)
                        : context.getString(R.string.bill_status_due_upper_fmt, currencyFormat.format(model.debtAmount)));
                holder.billStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.status_error));
            } else if (isReturn) {
                holder.billStatusBadge.setText(R.string.bill_status_credit_upper);
                holder.billStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.jewells_gold));
            } else {
                holder.billStatusBadge.setText(R.string.bill_status_paid_upper);
                holder.billStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.status_success));
            }
        }

        holder.itemView.setOnClickListener(v -> {
            Log.d(TAG, "Item clicked: Bill ID " + model.billId);
            showBillDetailDialog(model, holder);
        });
    }

    private String localizePaymentMode(String mode) {
        if (mode == null || mode.trim().isEmpty()) {
            return context.getString(R.string.label_cash);
        }
        String trimmed = mode.trim();
        if ("Cash".equalsIgnoreCase(trimmed)) {
            return context.getString(R.string.label_cash);
        } else if ("Online / UPI".equalsIgnoreCase(trimmed) || "Online".equalsIgnoreCase(trimmed)) {
            return context.getString(R.string.label_online_upi);
        } else if ("Split".equalsIgnoreCase(trimmed)) {
            return context.getString(R.string.label_split);
        } else if ("Credit/Due".equalsIgnoreCase(trimmed) || "Debt".equalsIgnoreCase(trimmed)) {
            return context.getString(R.string.label_credit_due);
        }
        return trimmed;
    }

    private void showBillDetailDialog(final BillHistoryModel model, final ViewHolder holder) {
        Log.d(TAG, "Showing detail dialog for Bill ID: " + model.billId);
        final BottomSheetDialog dialog = new BottomSheetDialog(context);
        dialog.setContentView(R.layout.bill_detail_dialog);
        com.example.billgenerator.security.ScreenSecurityHelper.secureDialog(context, dialog);
        dialog.setOnShowListener(d -> {
            View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                sheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(sheet);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });

        Toolbar toolbar = dialog.findViewById(R.id.toolbar_bill_detail);
        TextView detailCustomerName = dialog.findViewById(R.id.detail_customer_name);
        TextView detailCustomerPhone = dialog.findViewById(R.id.detail_customer_phone);
        TextView detailBillId = dialog.findViewById(R.id.detail_bill_id);
        TextView detailBillDate = dialog.findViewById(R.id.detail_bill_date);
        TextView detailBillTypeBadge = dialog.findViewById(R.id.detail_bill_type_badge);
        TextView detailItemsCount = dialog.findViewById(R.id.detail_items_count);
        View detailGoldRateRow = dialog.findViewById(R.id.detail_gold_rate_row);
        View detailSilverRateRow = dialog.findViewById(R.id.detail_silver_rate_row);
        View detailGstRow = dialog.findViewById(R.id.detail_gst_row);
        TextView detailGoldRate = dialog.findViewById(R.id.detail_gold_rate);
        TextView detailSilverRate = dialog.findViewById(R.id.detail_silver_rate);
        TextView detailGstInfo = dialog.findViewById(R.id.detail_gst_info);
        TextView detailReturnItemInfo = dialog.findViewById(R.id.detail_return_item_info);
        TextView detailBilledAmount = dialog.findViewById(R.id.detail_billed_amount);
        TextView detailPaidAmount = dialog.findViewById(R.id.detail_paid_amount);
        TextView detailDebtStatus = dialog.findViewById(R.id.detail_debt_status);
        TextView detailTotalAmount = dialog.findViewById(R.id.detail_total_amount);
        LinearLayout itemsContainer = dialog.findViewById(R.id.container_bill_items);
        View whatsappButton = dialog.findViewById(R.id.whatsapp_button);
        View shareButton = dialog.findViewById(R.id.share_button);
        View printButton = dialog.findViewById(R.id.print_button);
        Button editButton = dialog.findViewById(R.id.edit_bill_button);
        Button deleteButton = dialog.findViewById(R.id.delete_bill_button);
        Button unarchiveButton = dialog.findViewById(R.id.unarchive_bill_button);

        if (toolbar == null || detailCustomerName == null || detailCustomerPhone == null || detailBillId == null ||
                detailBillDate == null || detailGoldRate == null || detailSilverRate == null ||
                detailBilledAmount == null || detailPaidAmount == null || detailDebtStatus == null ||
                detailTotalAmount == null || detailReturnItemInfo == null || itemsContainer == null) {
            Log.e(TAG, "Error: One or more views not found in bill_detail_dialog.xml");
            Toast.makeText(context, R.string.bill_details_error_display, Toast.LENGTH_SHORT).show();
            return;
        }

        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        if (toolbar.getNavigationIcon() != null) {
            toolbar.getNavigationIcon().setTint(ContextCompat.getColor(context, R.color.jewells_hero_title));
        }
        toolbar.setNavigationOnClickListener(v -> dialog.dismiss());
        toolbar.setTitle(context.getString(R.string.bill_number_fmt, model.billId));

        boolean isGstHeader = "GST".equalsIgnoreCase(model.billType);
        boolean isReturnHeader = "Return".equalsIgnoreCase(model.billType) || (model.totalAmount < 0 && !isGstHeader);
        String headerTypeLabel = context.getString(
                isGstHeader ? R.string.bill_header_gst_invoice
                        : (isReturnHeader ? R.string.bill_header_return_credit : R.string.bill_header_estimate));
        String modeLabel = localizePaymentMode(model.paymentMode);
        toolbar.setSubtitle(headerTypeLabel + " • " + modeLabel);

        if (detailBillTypeBadge != null) {
            if (isGstHeader) {
                detailBillTypeBadge.setText(R.string.bill_type_badge_gst);
                detailBillTypeBadge.setBackgroundResource(R.drawable.bg_badge_gold);
                detailBillTypeBadge.setTextColor(ContextCompat.getColor(context, R.color.jewells_on_gold_container));
            } else if (isReturnHeader) {
                detailBillTypeBadge.setText(R.string.bill_type_badge_return);
                detailBillTypeBadge.setBackgroundResource(R.drawable.bg_badge_gold);
                detailBillTypeBadge.setTextColor(ContextCompat.getColor(context, R.color.jewells_on_gold_container));
            } else {
                detailBillTypeBadge.setText(R.string.bill_type_badge_estimate);
                detailBillTypeBadge.setBackgroundResource(R.drawable.bg_badge_navy);
                detailBillTypeBadge.setTextColor(ContextCompat.getColor(context, R.color.jewells_on_navy_container));
            }
        }

        final String[] customerPhone = new String[1];
        Cursor billCursor = null;
        try {
            billCursor = dbHelper.getBillDetails(model.billId);
            if (billCursor != null && billCursor.moveToFirst()) {
                Log.d(TAG, "Bill details found for ID: " + model.billId);
                detailCustomerName.setText(billCursor.getString(billCursor.getColumnIndexOrThrow("name")));
                customerPhone[0] = billCursor.getString(billCursor.getColumnIndexOrThrow("phone"));
                detailCustomerPhone.setText((customerPhone[0] == null || customerPhone[0].trim().isEmpty())
                        ? context.getString(R.string.label_no_phone)
                        : customerPhone[0]);
                detailBillId.setText(context.getString(R.string.bill_number_fmt, model.billId));
                detailBillDate.setText(formatDialogDateTime(billCursor.getString(billCursor.getColumnIndexOrThrow("bill_date"))));

                double goldRate = billCursor.getDouble(billCursor.getColumnIndexOrThrow("calc_gold_rate"));
                double silverRate = billCursor.getDouble(billCursor.getColumnIndexOrThrow("calc_silver_rate"));
                double totalAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("total_amount"));
                int billedAmountIndex = billCursor.getColumnIndex("billed_amount");
                int paidAmountIndex = billCursor.getColumnIndex("paid_amount");
                double gstPercent = billCursor.getDouble(billCursor.getColumnIndexOrThrow("gst_percent"));
                double debtAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("debt_amount"));
                String returnItemType = billCursor.getString(billCursor.getColumnIndexOrThrow("return_item_type"));
                double returnItemWeight = billCursor.getDouble(billCursor.getColumnIndexOrThrow("return_item_weight"));
                double returnItemDeduction = billCursor.getDouble(billCursor.getColumnIndexOrThrow("return_item_deduct_amount"));

                double billedAmount = billedAmountIndex != -1 ? billCursor.getDouble(billedAmountIndex) : totalAmount;
                double paidAmount = paidAmountIndex != -1 ? billCursor.getDouble(paidAmountIndex) : Math.max(0.0, totalAmount - debtAmount);

                if (Math.abs(billedAmount) <= 0.001) {
                    billedAmount = totalAmount;
                }
                if (paidAmount <= 0.001 && debtAmount <= 0.001 && totalAmount > 0.001) {
                    paidAmount = totalAmount;
                }

                if (goldRate > 0) {
                    detailGoldRate.setText(context.getString(R.string.bill_rate_gold_fmt, currencyFormat.format(goldRate)));
                    if (detailGoldRateRow != null) detailGoldRateRow.setVisibility(View.VISIBLE);
                } else {
                    if (detailGoldRateRow != null) detailGoldRateRow.setVisibility(View.GONE);
                }

                if (silverRate > 0) {
                    detailSilverRate.setText(context.getString(R.string.bill_rate_silver_fmt, currencyFormat.format(silverRate)));
                    if (detailSilverRateRow != null) detailSilverRateRow.setVisibility(View.VISIBLE);
                } else {
                    if (detailSilverRateRow != null) detailSilverRateRow.setVisibility(View.GONE);
                }

                if (returnItemType != null && !returnItemType.trim().isEmpty()) {
                    StringBuilder returnInfoBuilder = new StringBuilder();
                    Cursor returnCursor = null;
                    try {
                        returnCursor = dbHelper.getReturnItemsForBill(model.billId);
                        if (returnCursor != null && returnCursor.moveToFirst()) {
                            int typeCol = returnCursor.getColumnIndexOrThrow("return_type");
                            int weightCol = returnCursor.getColumnIndexOrThrow("return_weight");
                            int deductCol = returnCursor.getColumnIndexOrThrow("return_deduct_amount");
                            do {
                                String type = returnCursor.getString(typeCol);
                                double weight = returnCursor.getDouble(weightCol);
                                double deduction = returnCursor.getDouble(deductCol);

                                if (returnInfoBuilder.length() > 0) returnInfoBuilder.append("\n");
                                returnInfoBuilder.append(context.getString(
                                        R.string.bill_detail_return_line,
                                        (type == null || type.isEmpty()) ? context.getString(R.string.label_na) : type,
                                        weight,
                                        currencyFormat.format(deduction)));
                            } while (returnCursor.moveToNext());
                        }
                    } finally {
                        if (returnCursor != null) returnCursor.close();
                    }

                    if (returnInfoBuilder.length() > 0) {
                        detailReturnItemInfo.setText(returnInfoBuilder.toString());
                        detailReturnItemInfo.setVisibility(View.VISIBLE);
                    } else {
                        detailReturnItemInfo.setText(context.getString(
                                R.string.bill_detail_return_line,
                                returnItemType,
                                returnItemWeight,
                                currencyFormat.format(returnItemDeduction)));
                        detailReturnItemInfo.setVisibility(View.VISIBLE);
                    }
                } else {
                    detailReturnItemInfo.setVisibility(View.GONE);
                }

                if (gstPercent > 0.001 && detailGstInfo != null) {
                    detailGstInfo.setText(String.format(Locale.getDefault(), "%.2f%%", gstPercent));
                    if (detailGstRow != null) detailGstRow.setVisibility(View.VISIBLE);
                } else if (detailGstRow != null) {
                    detailGstRow.setVisibility(View.GONE);
                }

                detailBilledAmount.setText(currencyFormat.format(billedAmount));
                detailPaidAmount.setText(currencyFormat.format(paidAmount));
                if (debtAmount > 0.001) {
                    detailDebtStatus.setText(context.getString(R.string.bill_status_due_fmt, currencyFormat.format(debtAmount)));
                    detailDebtStatus.setTextColor(ContextCompat.getColor(context, R.color.status_error));
                } else {
                    detailDebtStatus.setText(R.string.bill_status_cleared);
                    detailDebtStatus.setTextColor(ContextCompat.getColor(context, R.color.status_success));
                }

                detailTotalAmount.setText(currencyFormat.format(totalAmount));
            } else {
                Log.e(TAG, "Bill details cursor is null or empty for ID: " + model.billId);
                Toast.makeText(context, R.string.bill_details_not_found, Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                return;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error reading bill details cursor: " + e.getMessage());
            Toast.makeText(context, R.string.bill_details_error_read, Toast.LENGTH_SHORT).show();
        } finally {
            if (billCursor != null) billCursor.close();
        }

        itemsContainer.removeAllViews();
        Cursor itemCursor = null;
        int itemCount = 0;
        try {
            itemCursor = dbHelper.getItemsForBill(model.billId);
            if (itemCursor != null && itemCursor.moveToFirst()) {
                Log.d(TAG, "Found " + itemCursor.getCount() + " items for bill ID: " + model.billId);
                int nameCol = itemCursor.getColumnIndexOrThrow("name");
                int weightCol = itemCursor.getColumnIndexOrThrow("weight");
                int typeCol = itemCursor.getColumnIndexOrThrow("type");

                int onSurfaceColor = ContextCompat.getColor(context, R.color.jewells_on_surface);
                int onSurfaceVariantColor = ContextCompat.getColor(context, R.color.jewells_on_surface_variant);
                int dividerColor = ContextCompat.getColor(context, R.color.jewells_card_stroke);
                float density = context.getResources().getDisplayMetrics().density;

                do {
                    if (itemCount > 0) {
                        View divider = new View(context);
                        divider.setLayoutParams(new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, (int) (1 * density))));
                        divider.setBackgroundColor(dividerColor);
                        itemsContainer.addView(divider);
                    }

                    String name = itemCursor.getString(nameCol);
                    double weight = itemCursor.getDouble(weightCol);
                    String type = itemCursor.getString(typeCol);

                    LinearLayout row = new LinearLayout(context);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                    int vPad = (int) (9 * density);
                    row.setPadding(0, vPad, 0, vPad);

                    LinearLayout leftCol = new LinearLayout(context);
                    leftCol.setOrientation(LinearLayout.VERTICAL);
                    leftCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    TextView nameTv = new TextView(context);
                    nameTv.setText(name);
                    nameTv.setTextColor(onSurfaceColor);
                    nameTv.setTextSize(14f);
                    nameTv.setTypeface(null, android.graphics.Typeface.BOLD);
                    leftCol.addView(nameTv);

                    if (type != null && !type.trim().isEmpty()) {
                        TextView typeTv = new TextView(context);
                        typeTv.setText(type.trim());
                        typeTv.setTextColor(onSurfaceVariantColor);
                        typeTv.setTextSize(11.5f);
                        leftCol.addView(typeTv);
                    }

                    TextView weightTv = new TextView(context);
                    weightTv.setText(String.format(Locale.getDefault(), "%.3f g", weight));
                    weightTv.setTextColor(onSurfaceColor);
                    weightTv.setTextSize(13.5f);
                    weightTv.setTypeface(null, android.graphics.Typeface.BOLD);
                    weightTv.setPadding((int) (12 * density), 0, 0, 0);

                    row.addView(leftCol);
                    row.addView(weightTv);
                    itemsContainer.addView(row);
                    itemCount++;
                } while (itemCursor.moveToNext());
            }
        } catch (Exception e) {
            Log.e(TAG, "Error reading item cursor: " + e.getMessage());
            itemCount = 0;
        } finally {
            if (itemCursor != null) itemCursor.close();
        }

        if (detailItemsCount != null) {
            if (itemCount > 0) {
                detailItemsCount.setText(context.getString(
                        itemCount == 1 ? R.string.bill_detail_item_count_one : R.string.bill_detail_item_count_many,
                        itemCount));
                detailItemsCount.setVisibility(View.VISIBLE);
            } else {
                detailItemsCount.setVisibility(View.GONE);
            }
        }

        if (itemCount == 0) {
            Log.d(TAG, "No items found or error reading items for bill ID: " + model.billId);
            TextView noItemsTextView = new TextView(context);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMargins(0, 12, 0, 12);
            noItemsTextView.setLayoutParams(params);
            noItemsTextView.setText(R.string.bill_detail_no_items);
            noItemsTextView.setTextColor(ContextCompat.getColor(context, R.color.jewells_on_surface_variant));
            noItemsTextView.setTextSize(13f);
            itemsContainer.addView(noItemsTextView);
        }

        if (whatsappButton != null) {
            whatsappButton.setOnClickListener(v -> {
                sharePdfBillAsync(model.billId, customerPhone[0]);
                dialog.dismiss();
            });
        }

        if (shareButton != null) {
            shareButton.setOnClickListener(v -> {
                View billView = dialog.findViewById(R.id.bill_details_layout);
                if (billView != null) {
                    Bitmap bitmap = viewToBitmap(billView);
                    shareBillImage(bitmap);
                }
            });
        }

        if (printButton != null) {
            printButton.setOnClickListener(v -> PrinterUtils.printBill(context, model.billId));
        }

        if (editButton != null) {
            editButton.setOnClickListener(v -> {
                if (context instanceof MainActivity) {
                    ((MainActivity) context).navigateToEditBill(model.billId);
                    dialog.dismiss();
                } else {
                    Toast.makeText(context, R.string.bill_edit_only_dashboard, Toast.LENGTH_SHORT).show();
                }
            });
        }

        if (deleteButton != null) {
            deleteButton.setOnClickListener(v -> {
            com.example.billgenerator.security.ScreenSecurityHelper.showSecurePlatformAlertDialog(new AlertDialog.Builder(context)
                    .setTitle(R.string.bill_delete_title)
                    .setMessage(R.string.bill_delete_message)
                    .setPositiveButton(R.string.bill_delete_confirm, (dialogInterface, i) -> {
                        databaseSystem.databaseExecutor.execute(() -> {
                            boolean deleted = dbHelper.deleteBillAndRevertEffects(model.billId);
                            GenerateBillFragment.invalidateStockCache();
                            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                                if (!deleted) {
                                    Toast.makeText(context, R.string.bill_delete_failed_toast, Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                int currentPos = holder.getBindingAdapterPosition();
                                if (currentPos == RecyclerView.NO_POSITION) {
                                    currentPos = billList.indexOf(model);
                                }
                                if (currentPos >= 0 && currentPos < billList.size()) {
                                    billList.remove(currentPos);
                                    notifyItemRemoved(currentPos);
                                    notifyItemRangeChanged(currentPos, billList.size());
                                }
                                if (billListChangedListener != null) {
                                    billListChangedListener.onBillDeleted(model.billId);
                                }
                                Toast.makeText(context, context.getString(R.string.bill_deleted_toast, model.billId), Toast.LENGTH_SHORT).show();
                                if (dialog.isShowing()) {
                                    dialog.dismiss();
                                }
                            });
                        });
                    })
                    .setNegativeButton(R.string.action_cancel, null));
            });
        }

        if (unarchiveButton != null) {
            if (archivedMode) {
                unarchiveButton.setVisibility(View.VISIBLE);
                unarchiveButton.setOnClickListener(v -> databaseSystem.databaseExecutor.execute(() -> {
                    dbHelper.setBillArchived(model.billId, false);
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                        int currentPos = holder.getBindingAdapterPosition();
                        if (currentPos == RecyclerView.NO_POSITION) {
                            currentPos = billList.indexOf(model);
                        }
                        if (currentPos >= 0 && currentPos < billList.size()) {
                            billList.remove(currentPos);
                            notifyItemRemoved(currentPos);
                            notifyItemRangeChanged(currentPos, billList.size());
                        }
                        if (billListChangedListener != null) {
                            billListChangedListener.onBillDeleted(model.billId);
                        }
                        Toast.makeText(context, R.string.toast_bill_unarchived, Toast.LENGTH_SHORT).show();
                        if (dialog.isShowing()) {
                            dialog.dismiss();
                        }
                    });
                }));
            } else {
                unarchiveButton.setVisibility(View.GONE);
            }
        }

        dialog.show();
    }

    private void sharePdfBillAsync(int billId, @Nullable String phoneNumber) {
        final Context appContext = context.getApplicationContext();
        databaseSystem.databaseExecutor.execute(() -> {
            try {
                String targetPhone = phoneNumber;
                if (targetPhone == null || targetPhone.trim().isEmpty()) {
                    try (Cursor cursor = dbHelper.getBillDetails(billId)) {
                        if (cursor != null && cursor.moveToFirst()) {
                            targetPhone = cursor.getString(cursor.getColumnIndexOrThrow("phone"));
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error fetching phone for bill " + billId, e);
                    }
                }

                File pdfFile = PdfUtils.generateBillPdf(appContext, billId);
                SharedPreferences shopPrefs = appContext.getSharedPreferences("shop_profile_prefs", Context.MODE_PRIVATE);
                String message = shopPrefs.getString("whatsapp_note", "Thank you for shopping with us! Your bill is attached.");
                final String finalPhone = targetPhone;
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                        sharePdf(pdfFile, finalPhone, message));
            } catch (IOException e) {
                Log.e(TAG, "Error generating or sharing PDF", e);
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                        Toast.makeText(context, context.getString(R.string.bill_share_pdf_failed, e.getMessage()), Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void sharePdf(File pdfFile, String phoneNumber, String message) {
        Uri pdfUri = FileProvider.getUriForFile(context, "com.example.billgenerator.provider", pdfFile);

        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("application/pdf");
        shareIntent.putExtra(Intent.EXTRA_STREAM, pdfUri);
        shareIntent.putExtra(Intent.EXTRA_TEXT, message);
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        String normalizedPhone = normalizeWhatsAppNumber(phoneNumber);
        if (!normalizedPhone.isEmpty()) {
            shareIntent.setPackage("com.whatsapp");
            shareIntent.putExtra("jid", normalizedPhone + "@s.whatsapp.net");
        }

        try {
            if ("com.whatsapp".equals(shareIntent.getPackage())) {
                context.startActivity(shareIntent);
            } else {
                context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.bill_share_pdf_chooser)));
            }
        } catch (android.content.ActivityNotFoundException ex) {
            Toast.makeText(context, R.string.bill_no_app_handle, Toast.LENGTH_SHORT).show();
        } catch (Exception ex) {
            if (!normalizedPhone.isEmpty()) {
                openWhatsAppChat(normalizedPhone);
            }
            Toast.makeText(context, R.string.bill_whatsapp_fallback, Toast.LENGTH_SHORT).show();
        }
    }

    private String normalizeWhatsAppNumber(String phoneNumber) {
        if (phoneNumber == null) {
            return "";
        }

        String digits = phoneNumber.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return "";
        }

        if (digits.length() == 10) {
            return "91" + digits;
        }
        if (digits.length() == 11 && digits.startsWith("0")) {
            return "91" + digits.substring(1);
        }

        return digits;
    }

    private void openWhatsAppChat(String normalizedPhone) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + normalizedPhone));
            context.startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    private Bitmap viewToBitmap(View view) {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        view.draw(canvas);
        return bitmap;
    }

    private void shareBillImage(Bitmap bitmap) {
        databaseSystem.databaseExecutor.execute(() -> {
            try {
                File cachePath = new File(context.getCacheDir(), "images");
                if (!cachePath.exists() && !cachePath.mkdirs()) {
                    Log.w(TAG, "Could not create image cache directory");
                }
                File newFile = new File(cachePath, "bill_image.png");
                try (FileOutputStream stream = new FileOutputStream(newFile)) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
                } finally {
                    if (!bitmap.isRecycled()) {
                        bitmap.recycle();
                    }
                }
                Uri contentUri = FileProvider.getUriForFile(context, "com.example.billgenerator.provider", newFile);

                if (contentUri != null) {
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                        Intent shareIntent = new Intent();
                        shareIntent.setAction(Intent.ACTION_SEND);
                        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        shareIntent.setDataAndType(contentUri, context.getContentResolver().getType(contentUri));
                        shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
                        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.bill_share_via_chooser)));
                    });
                }
            } catch (IOException e) {
                Log.e(TAG, "Failed sharing bill image", e);
            }
        });
    }

    private String formatDialogDateTime(String dateStr) {
        if (dateStr == null) return context.getString(R.string.label_na);
        SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        SimpleDateFormat outputFormat = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        try {
            Date date = inputFormat.parse(dateStr);
            if (date != null) { return outputFormat.format(date); }
        } catch (ParseException e) { Log.w(TAG, "Could not parse date for dialog: " + dateStr); }
        return dateStr;
    }

    @Override
    public int getItemCount() {
        return billList.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView customerName, billId, billDate, totalAmount, billTypeBadge, billStatusBadge;
        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            customerName = itemView.findViewById(R.id.customer_name_textview);
            billId = itemView.findViewById(R.id.bill_id_textview);
            billDate = itemView.findViewById(R.id.bill_date_textview);
            totalAmount = itemView.findViewById(R.id.total_amount_textview);
            billTypeBadge = itemView.findViewById(R.id.bill_type_badge);
            billStatusBadge = itemView.findViewById(R.id.bill_status_badge);
        }
    }
}
