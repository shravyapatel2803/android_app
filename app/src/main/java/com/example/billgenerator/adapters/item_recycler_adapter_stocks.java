package com.example.billgenerator.adapters;

import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.models.item_recycler_model_stocks;
import com.example.billgenerator.utils.BarcodeUtils;

import java.util.ArrayList;
import java.util.Locale;

public class item_recycler_adapter_stocks extends RecyclerView.Adapter<item_recycler_adapter_stocks.ViewHolder> {
    Context context;
    ArrayList<item_recycler_model_stocks> itemList;
    databaseSystem dbHelper;
    Fragment parentFragment;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public item_recycler_adapter_stocks(Context context, ArrayList<item_recycler_model_stocks> itemList, Fragment fragment) {
        this.context = context;
        this.itemList = itemList;
        this.dbHelper = databaseSystem.getInstance(context);
        this.parentFragment = fragment;
    }

    public item_recycler_adapter_stocks(Context context, ArrayList<item_recycler_model_stocks> itemList) {
        this(context, itemList, null);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_layout_recyclerview, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        item_recycler_model_stocks model = itemList.get(position);

        String safeType = model.getType() == null ? "" : model.getType();
        holder.itemName.setText(model.getName());
        holder.itemType.setText(getLocalizedMetalType(safeType).toUpperCase(Locale.getDefault()));
        holder.itemWeight.setText(context.getString(R.string.stock_weight_grams_fmt, model.getWeight()));

        String normalizedBarcode = BarcodeUtils.normalize(model.getBarcode());
        if (normalizedBarcode != null && !normalizedBarcode.isEmpty()) {
            holder.itemBarcode.setText(String.format(Locale.getDefault(), "• %s", normalizedBarcode));
            holder.itemBarcode.setVisibility(View.VISIBLE);
        } else {
            holder.itemBarcode.setText("");
            holder.itemBarcode.setVisibility(View.GONE);
        }

        if ("Gold".equalsIgnoreCase(safeType)) {
            holder.itemIcon.setImageResource(R.drawable.ic_gold_ingot);
        } else {
            holder.itemIcon.setImageResource(R.drawable.ic_silver_bar);
        }

        if (model.isSold()) {
            holder.layoutRoot.setAlpha(0.5f);
            holder.soldIconOverlay.setVisibility(View.VISIBLE);
        } else {
            holder.layoutRoot.setAlpha(1.0f);
            holder.soldIconOverlay.setVisibility(View.GONE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (parentFragment instanceof com.example.billgenerator.fragments.StockManagementFragment) {
                ((com.example.billgenerator.fragments.StockManagementFragment) parentFragment).showEditItemDialog(model);
            }
        });

        holder.itemView.setOnLongClickListener(v -> {
            confirmToggleSoldStatus(model, holder);
            return true;
        });

        holder.moreButton.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(context, v);
            popup.getMenu().add(0, 1, 0, R.string.stock_menu_edit);
            popup.getMenu().add(0, 2, 1, model.isSold() ? R.string.stock_menu_mark_available : R.string.stock_menu_mark_sold);
            popup.getMenu().add(0, 3, 2, R.string.stock_menu_delete);
            popup.setOnMenuItemClickListener(menuItem -> {
                int itemId = menuItem.getItemId();
                if (itemId == 1) {
                    if (parentFragment instanceof com.example.billgenerator.fragments.StockManagementFragment) {
                        ((com.example.billgenerator.fragments.StockManagementFragment) parentFragment).showEditItemDialog(model);
                    }
                    return true;
                } else if (itemId == 2) {
                    confirmToggleSoldStatus(model, holder);
                    return true;
                } else if (itemId == 3) {
                    confirmDeleteItem(model, holder);
                    return true;
                }
                return false;
            });
            popup.show();
        });
    }

    private void confirmToggleSoldStatus(item_recycler_model_stocks model, ViewHolder holder) {
        boolean newSoldStatus = !model.isSold();
        int messageRes = newSoldStatus ? R.string.stock_mark_sold_msg : R.string.stock_mark_available_msg;

        com.example.billgenerator.security.ScreenSecurityHelper.showSecurePlatformAlertDialog(new AlertDialog.Builder(context)
                .setTitle(R.string.stock_update_status_title)
                .setMessage(messageRes)
                .setPositiveButton(R.string.action_yes, (dialog, which) -> {
                    databaseSystem.databaseExecutor.execute(() -> {
                        dbHelper.updateItemSoldStatus(model.getId(), newSoldStatus);
                        com.example.billgenerator.fragments.GenerateBillFragment.invalidateStockCache();
                        mainHandler.post(() -> {
                            if (parentFragment != null && !parentFragment.isAdded()) return;
                            model.isSold = newSoldStatus;
                            int pos = holder.getBindingAdapterPosition();
                            if (pos != RecyclerView.NO_POSITION) {
                                notifyItemChanged(pos);
                            }
                            Toast.makeText(context, R.string.toast_status_updated, Toast.LENGTH_SHORT).show();
                            if (parentFragment instanceof com.example.billgenerator.fragments.StockManagementFragment) {
                                ((com.example.billgenerator.fragments.StockManagementFragment) parentFragment).onStockDataMutated();
                            }
                        });
                    });
                })
                .setNegativeButton(R.string.action_no, null));
    }

    private void confirmDeleteItem(item_recycler_model_stocks model, ViewHolder holder) {
        com.example.billgenerator.security.ScreenSecurityHelper.showSecurePlatformAlertDialog(new AlertDialog.Builder(context)
                .setTitle(R.string.stock_delete_item_title)
                .setMessage(R.string.stock_delete_item_msg)
                .setPositiveButton(R.string.action_yes, (dialog, which) -> {
                    databaseSystem.databaseExecutor.execute(() -> {
                        boolean deleted = dbHelper.moveItemToRecycleBin(model.getId());
                        if (deleted) {
                            com.example.billgenerator.fragments.GenerateBillFragment.invalidateStockCache();
                        }
                        mainHandler.post(() -> {
                            if (parentFragment != null && !parentFragment.isAdded()) return;
                            if (!deleted) {
                                Toast.makeText(context, R.string.toast_item_delete_linked, Toast.LENGTH_LONG).show();
                                return;
                            }
                            int pos = holder.getBindingAdapterPosition();
                            if (pos != RecyclerView.NO_POSITION && pos < itemList.size()) {
                                itemList.remove(pos);
                                notifyItemRemoved(pos);
                                notifyItemRangeChanged(pos, itemList.size());
                                Toast.makeText(context, R.string.toast_moved_to_recycle_bin, Toast.LENGTH_SHORT).show();
                            }
                            if (parentFragment instanceof com.example.billgenerator.fragments.StockManagementFragment) {
                                ((com.example.billgenerator.fragments.StockManagementFragment) parentFragment).onStockDataMutated();
                            }
                        });
                    });
                })
                .setNegativeButton(R.string.action_no, null));
    }

    private String getLocalizedMetalType(String rawType) {
        if ("Gold".equalsIgnoreCase(rawType)) {
            return context.getString(R.string.stock_metal_gold);
        }
        if ("Silver".equalsIgnoreCase(rawType)) {
            return context.getString(R.string.stock_metal_silver);
        }
        return rawType;
    }

    @Override
    public int getItemCount() {
        return itemList.size();
    }

    public interface OnItemStatusChangedListener {

    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView itemIcon, soldIconOverlay;
        TextView itemName, itemType, itemWeight, itemBarcode;
        ConstraintLayout layoutRoot;
        ImageButton moreButton;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            itemIcon = itemView.findViewById(R.id.item_icon);
            itemName = itemView.findViewById(R.id.item_name_textview);
            itemType = itemView.findViewById(R.id.item_type_textview);
            itemWeight = itemView.findViewById(R.id.item_weight_textview);
            itemBarcode = itemView.findViewById(R.id.item_barcode_textview);
            soldIconOverlay = itemView.findViewById(R.id.sold_icon_overlay);
            layoutRoot = itemView.findViewById(R.id.constraint_layout_root);
            moreButton = itemView.findViewById(R.id.item_more_button);
        }
    }
}
