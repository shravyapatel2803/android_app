package com.example.billgenerator.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.R;
import com.example.billgenerator.fragments.GenerateBillFragment;
import com.example.billgenerator.models.SelectedItem;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Adapter for the list of items *added* to the bill in GenerateBillFragment.
 * Allows items to be removed without prematurely mutating stock sold status.
 */
public class SelectedItemAdapter extends RecyclerView.Adapter<SelectedItemAdapter.ViewHolder> {

    private final ArrayList<SelectedItem> selectedItems;
    private final GenerateBillFragment parentFragment;
    private Context context;

    public SelectedItemAdapter(ArrayList<SelectedItem> selectedItems, GenerateBillFragment fragment) {
        this.selectedItems = selectedItems;
        this.parentFragment = fragment;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        this.context = parent.getContext();
        View view = LayoutInflater.from(context).inflate(R.layout.selected_item_layout, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        SelectedItem item = selectedItems.get(position);

        holder.itemName.setText(item.getName());
        String metalLabel;
        if ("Gold".equalsIgnoreCase(item.getType())) {
            metalLabel = context.getString(R.string.bill_gen_metal_gold).toUpperCase(Locale.getDefault());
            holder.itemIcon.setImageResource(R.drawable.ic_gold_ingot);
        } else if ("Silver".equalsIgnoreCase(item.getType())) {
            metalLabel = context.getString(R.string.bill_gen_metal_silver).toUpperCase(Locale.getDefault());
            holder.itemIcon.setImageResource(R.drawable.ic_silver_bar);
        } else {
            String rawType = item.getType() == null ? context.getString(R.string.bill_gen_metal_other) : item.getType();
            metalLabel = rawType.toUpperCase(Locale.getDefault());
            holder.itemIcon.setImageResource(R.drawable.ic_silver_bar);
        }
        holder.itemWeight.setText(String.format(Locale.getDefault(), "%s • %.3f g", metalLabel, item.getWeight()));

        holder.removeButton.setOnClickListener(v -> {
            int currentPosition = holder.getBindingAdapterPosition();
            if (currentPosition != RecyclerView.NO_POSITION) {
                SelectedItem removedItem = selectedItems.remove(currentPosition);
                notifyItemRemoved(currentPosition);

                if (parentFragment != null) {
                    parentFragment.onSelectedItemRemoved(removedItem);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return selectedItems.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView itemIcon;
        TextView itemName, itemWeight;
        ImageButton removeButton;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            itemIcon = itemView.findViewById(R.id.item_icon);
            itemName = itemView.findViewById(R.id.item_name_textview);
            itemWeight = itemView.findViewById(R.id.item_weight_textview);
            removeButton = itemView.findViewById(R.id.remove_item_button);
        }
    }
}
