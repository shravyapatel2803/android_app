package com.example.billgenerator.adapters;

import android.app.AlertDialog;
import android.content.Context;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Filter;
import android.widget.Filterable;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.fragments.CustomerDetailsFragment;
import com.example.billgenerator.models.customer_recycler_model;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class customer_recycler_adapter extends RecyclerView.Adapter<customer_recycler_adapter.ViewHolder> implements Filterable {
    ArrayList<customer_recycler_model> arrayList;
    ArrayList<customer_recycler_model> arrayListFull;
    Context context;
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));
    private static final String TAG = "CustomerAdapter";
    private boolean privacyMode = false;

    private final CustomerDetailsFragment fragment;

    public customer_recycler_adapter(Context context, ArrayList<customer_recycler_model> arrayList, CustomerDetailsFragment fragment) {
        this.context = context;
        this.arrayList = arrayList;
        this.fragment = fragment;
        this.arrayListFull = new ArrayList<>(arrayList);
        Log.d(TAG, "Adapter created with " + arrayList.size() + " items.");
    }

    public void setPrivacyMode(boolean privacyMode) {
        this.privacyMode = privacyMode;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.customer_layout_recyclerview, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        customer_recycler_model model = arrayList.get(position);

        holder.customerName.setText(model.name);
        holder.customerPhone.setText(model.phone);
        holder.customerVillage.setText(model.village);

        if (model.debt > 0.001) {
            holder.customerDebt.setText(privacyMode ? context.getString(R.string.cust_debt_masked) : context.getString(R.string.cust_debt_fmt, currencyFormat.format(model.debt)));
            holder.customerDebt.setTextColor(ContextCompat.getColor(context, R.color.status_error));
            holder.customerDebt.setVisibility(View.VISIBLE);
        } else if (model.debt < -0.001) {
            holder.customerDebt.setText(privacyMode ? context.getString(R.string.cust_credit_masked) : context.getString(R.string.cust_credit_fmt, currencyFormat.format(Math.abs(model.debt))));
            holder.customerDebt.setTextColor(ContextCompat.getColor(context, R.color.status_success));
            holder.customerDebt.setVisibility(View.VISIBLE);
        } else {
            holder.customerDebt.setVisibility(View.GONE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (fragment != null) {
                fragment.showTransactionTimeline(model);
            }
        });

        holder.itemView.setOnLongClickListener(v -> {
            com.example.billgenerator.security.ScreenSecurityHelper.showSecurePlatformAlertDialog(new AlertDialog.Builder(context)
                    .setTitle(R.string.cust_delete_title)
                    .setMessage(context.getString(R.string.cust_delete_msg, model.name))
                    .setIcon(android.R.drawable.ic_dialog_alert)
                    .setPositiveButton(R.string.action_yes, (dialog, which) -> {
                        int currentPosition = holder.getBindingAdapterPosition();
                        if (currentPosition != RecyclerView.NO_POSITION) {
                            customer_recycler_model target = arrayList.get(currentPosition);
                            databaseSystem db = databaseSystem.getInstance(context);
                            boolean isDeleted = db.deleteCustomer(target.id);

                            if (isDeleted) {
                                arrayListFull.remove(target);
                                arrayList.remove(currentPosition);
                                notifyItemRemoved(currentPosition);
                                Toast.makeText(context, R.string.toast_customer_deleted, Toast.LENGTH_SHORT).show();
                                if (fragment != null) {
                                    fragment.onCustomerDeleted(target.id);
                                }
                            } else {
                                Toast.makeText(context, R.string.toast_customer_delete_has_bills, Toast.LENGTH_LONG).show();
                            }
                        }
                    })
                    .setNegativeButton(R.string.action_no, null));
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return arrayList.size();
    }

    @Override
    public Filter getFilter() {
        return customerFilter;
    }

    private final Filter customerFilter = new Filter() {
        @Override
        protected FilterResults performFiltering(CharSequence constraint) {
            List<customer_recycler_model> filteredList = new ArrayList<>();
            if (constraint == null || constraint.length() == 0) {
                filteredList.addAll(arrayListFull);
            } else {
                String filterPattern = constraint.toString().toLowerCase().trim();
                for (customer_recycler_model item : arrayListFull) {
                    if (item.name.toLowerCase().contains(filterPattern) ||
                            item.phone.toLowerCase().contains(filterPattern) ||
                            item.village.toLowerCase().contains(filterPattern)) {
                        filteredList.add(item);
                    }
                }
            }
            FilterResults results = new FilterResults();
            results.values = filteredList;
            return results;
        }

        @Override
        @SuppressWarnings("unchecked")
        protected void publishResults(CharSequence constraint, FilterResults results) {
            arrayList.clear();
            arrayList.addAll((List<customer_recycler_model>) results.values);
            notifyDataSetChanged();
        }
    };

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView customerName;
        TextView customerPhone;
        TextView customerVillage;
        TextView customerDebt;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            customerName = itemView.findViewById(R.id.customer_name_textview);
            customerPhone = itemView.findViewById(R.id.customer_phone_textview);
            customerVillage = itemView.findViewById(R.id.customer_village_textview);
            customerDebt = itemView.findViewById(R.id.customer_debt_textview);
        }
    }

    public void updateList(ArrayList<customer_recycler_model> newList) {
        this.arrayList = newList;
        this.arrayListFull = new ArrayList<>(newList);
        notifyDataSetChanged();
    }
}
