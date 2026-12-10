package com.example.billgenerator.fragments;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
import android.widget.PopupMenu;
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
import com.example.billgenerator.models.CustomOrder;
import com.example.billgenerator.models.PendingBillPrefill;
import com.example.billgenerator.ui.UiAnimationHelper;
import com.example.billgenerator.utils.CurrencyUtils;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;

import java.text.NumberFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class OrdersFragment extends Fragment {

    private static final String TAG = "OrdersFragment";

    private databaseSystem dbHelper;
    private RecyclerView recyclerView;
    private View emptyStateView;
    private TextView kpiActive, kpiReady, kpiAdvance, kpiBalance;
    private TextInputEditText searchInput;
    private ChipGroup filterChipGroup;

    private final ArrayList<CustomOrder> allOrders = new ArrayList<>();
    private final ArrayList<CustomOrder> filteredOrders = new ArrayList<>();
    private OrdersAdapter adapter;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));
    private String selectedStatusFilter = "All";
    private String searchQuery = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_orders, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        dbHelper = databaseSystem.getInstance(requireContext());

        recyclerView = view.findViewById(R.id.orders_recycler_view);
        emptyStateView = view.findViewById(R.id.orders_empty_state);
        kpiActive = view.findViewById(R.id.orders_kpi_active);
        kpiReady = view.findViewById(R.id.orders_kpi_ready);
        kpiAdvance = view.findViewById(R.id.orders_kpi_advance);
        kpiBalance = view.findViewById(R.id.orders_kpi_balance);
        searchInput = view.findViewById(R.id.orders_search_input);
        filterChipGroup = view.findViewById(R.id.orders_filter_chip_group);
        ExtendedFloatingActionButton fabAdd = view.findViewById(R.id.fab_add_order);

        boolean isTablet = getResources().getConfiguration().smallestScreenWidthDp >= 600;
        recyclerView.setLayoutManager(isTablet
                ? new androidx.recyclerview.widget.GridLayoutManager(getContext(), 2)
                : new LinearLayoutManager(getContext()));
        adapter = new OrdersAdapter();
        recyclerView.setAdapter(adapter);
        UiAnimationHelper.setupRecyclerViewAnimations(recyclerView);
        UiAnimationHelper.attachFabScrollBehavior(recyclerView, fabAdd);

        UiAnimationHelper.configureEmptyState(
                emptyStateView,
                R.drawable.ic_empty_items,
                getString(R.string.orders_empty_title),
                getString(R.string.orders_empty_msg),
                getString(R.string.orders_new_btn),
                () -> showOrderDialog(null)
        );

        if (fabAdd != null) {
            fabAdd.setOnClickListener(v -> showOrderDialog(null));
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
                    if (id == R.id.chip_orders_pending) selectedStatusFilter = "Pending";
                    else if (id == R.id.chip_orders_in_progress) selectedStatusFilter = "In Progress";
                    else if (id == R.id.chip_orders_ready) selectedStatusFilter = "Ready";
                    else if (id == R.id.chip_orders_delivered) selectedStatusFilter = "Delivered";
                    else selectedStatusFilter = "All";
                }
                applyFilters();
            });
        }

        loadOrders();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (dbHelper != null) {
            loadOrders();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
    }

    private void loadOrders() {
        databaseSystem.databaseExecutor.execute(() -> {
            ArrayList<CustomOrder> loaded = new ArrayList<>();
            try (Cursor c = dbHelper.fetchCustomOrders()) {
                if (c != null && c.moveToFirst()) {
                    int idCol = c.getColumnIndexOrThrow("id");
                    int custIdCol = c.getColumnIndexOrThrow("customer_id");
                    int nameCol = c.getColumnIndexOrThrow("customer_name");
                    int phoneCol = c.getColumnIndexOrThrow("customer_phone");
                    int villageCol = c.getColumnIndexOrThrow("customer_village");
                    int titleCol = c.getColumnIndexOrThrow("item_title");
                    int metalCol = c.getColumnIndexOrThrow("metal_type");
                    int purityCol = c.getColumnIndexOrThrow("purity");
                    int weightCol = c.getColumnIndexOrThrow("target_weight");
                    int rateCol = c.getColumnIndexOrThrow("locked_rate");
                    int estCol = c.getColumnIndexOrThrow("estimated_total");
                    int advCol = c.getColumnIndexOrThrow("advance_paid");
                    int dueCol = c.getColumnIndexOrThrow("due_date");
                    int karigarCol = c.getColumnIndexOrThrow("assigned_karigar");
                    int statusCol = c.getColumnIndexOrThrow("status");
                    int notesCol = c.getColumnIndexOrThrow("notes");
                    int createdCol = c.getColumnIndexOrThrow("created_at");

                    do {
                        long custId = c.isNull(custIdCol) ? -1L : c.getLong(custIdCol);
                        loaded.add(new CustomOrder(
                                c.getInt(idCol),
                                custId,
                                c.getString(nameCol),
                                c.getString(phoneCol),
                                c.getString(villageCol),
                                c.getString(titleCol),
                                c.getString(metalCol),
                                c.getString(purityCol),
                                c.getDouble(weightCol),
                                c.getDouble(rateCol),
                                c.getDouble(estCol),
                                c.getDouble(advCol),
                                c.getString(dueCol),
                                c.getString(karigarCol),
                                c.getString(statusCol),
                                c.getString(notesCol),
                                c.getString(createdCol)
                        ));
                    } while (c.moveToNext());
                }
            } catch (Exception e) {
                Log.e(TAG, "Error loading custom orders", e);
            }

            mainHandler.post(() -> {
                if (!isAdded() || recyclerView == null) return;
                allOrders.clear();
                allOrders.addAll(loaded);
                updateKpiHeader();
                applyFilters();
            });
        });
    }

    private void updateKpiHeader() {
        int activeCount = 0;
        int readyCount = 0;
        double totalAdvanceHeld = 0.0;
        double totalBalanceDue = 0.0;

        for (CustomOrder o : allOrders) {
            boolean closed = "Delivered".equalsIgnoreCase(o.status) || "Cancelled".equalsIgnoreCase(o.status);
            if (!closed) {
                activeCount++;
                totalAdvanceHeld += o.advancePaid;
                totalBalanceDue += o.getBalanceDue();
                if ("Ready".equalsIgnoreCase(o.status)) {
                    readyCount++;
                }
            }
        }

        if (kpiActive != null) kpiActive.setText(String.valueOf(activeCount));
        if (kpiReady != null) kpiReady.setText(String.valueOf(readyCount));
        if (kpiAdvance != null) kpiAdvance.setText(formatShortMoney(totalAdvanceHeld));
        if (kpiBalance != null) kpiBalance.setText(formatShortMoney(totalBalanceDue));
    }

    private String formatShortMoney(double amount) {
        if (amount >= 100000.0) {
            return String.format(Locale.getDefault(), "₹%.1fL", amount / 100000.0);
        }
        return currencyFormat.format(amount);
    }

    private void applyFilters() {
        filteredOrders.clear();
        for (CustomOrder o : allOrders) {
            boolean matchesStatus = "All".equalsIgnoreCase(selectedStatusFilter)
                    || selectedStatusFilter.equalsIgnoreCase(o.status);
            if (!matchesStatus) continue;

            boolean matchesQuery = searchQuery.isEmpty()
                    || o.customerName.toLowerCase(Locale.getDefault()).contains(searchQuery)
                    || o.customerPhone.toLowerCase(Locale.getDefault()).contains(searchQuery)
                    || o.itemTitle.toLowerCase(Locale.getDefault()).contains(searchQuery)
                    || o.assignedKarigar.toLowerCase(Locale.getDefault()).contains(searchQuery);
            if (matchesQuery) {
                filteredOrders.add(o);
            }
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
        if (emptyStateView != null) {
            UiAnimationHelper.setVisible(emptyStateView, filteredOrders.isEmpty());
        }
    }

    private void showOrderDialog(@Nullable CustomOrder existingOrder) {
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_add_custom_order);
        UiAnimationHelper.applyDialogAnimations(dialog);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            int dialogWidth = Math.round(getResources().getDisplayMetrics().widthPixels * 0.94f);
            window.setLayout(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView dialogTitle = dialog.findViewById(R.id.order_dialog_title);
        AutoCompleteTextView customerNameEt = dialog.findViewById(R.id.order_input_customer_name);
        TextInputEditText phoneEt = dialog.findViewById(R.id.order_input_phone);
        TextInputEditText villageEt = dialog.findViewById(R.id.order_input_village);
        TextInputEditText itemTitleEt = dialog.findViewById(R.id.order_input_item_title);
        MaterialButtonToggleGroup metalGroup = dialog.findViewById(R.id.order_metal_toggle_group);
        AutoCompleteTextView purityEt = dialog.findViewById(R.id.order_input_purity);
        TextInputEditText weightEt = dialog.findViewById(R.id.order_input_weight);
        TextInputEditText rateEt = dialog.findViewById(R.id.order_input_rate);
        TextInputEditText estTotalEt = dialog.findViewById(R.id.order_input_est_total);
        TextInputEditText advanceEt = dialog.findViewById(R.id.order_input_advance);
        AutoCompleteTextView karigarEt = dialog.findViewById(R.id.order_input_karigar);
        TextView dueDateTv = dialog.findViewById(R.id.order_input_due_date_text);
        Button pickDateBtn = dialog.findViewById(R.id.btn_order_pick_due_date);
        TextInputEditText notesEt = dialog.findViewById(R.id.order_input_notes);
        Button cancelBtn = dialog.findViewById(R.id.btn_order_cancel);
        Button saveBtn = dialog.findViewById(R.id.btn_order_save);

        CurrencyUtils.setupAmountFormatter(estTotalEt);
        CurrencyUtils.setupAmountFormatter(advanceEt);

        String[] purityOptions = new String[]{"24K", "22K", "18K", "14K", "999", "925"};
        purityEt.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, purityOptions));
        purityEt.setOnClickListener(v -> purityEt.showDropDown());

        databaseSystem.databaseExecutor.execute(() -> {
            ArrayList<String> workerNames = dbHelper.fetchWorkerNames();
            mainHandler.post(() -> {
                if (dialog.isShowing() && isAdded() && !workerNames.isEmpty()) {
                    karigarEt.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, workerNames));
                }
            });
        });

        setupOrderCustomerAutocomplete(customerNameEt, phoneEt, villageEt);

        final String[] selectedDueIso = {existingOrder != null ? existingOrder.dueDate : ""};
        final boolean[] isProgrammaticTotal = {false};

        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        if (existingOrder == null) {
            metalGroup.check(R.id.order_metal_gold);
            String rate22k = sp.getString("daily_gold_22k", "");
            if (!rate22k.isEmpty()) rateEt.setText(rate22k);
        }

        metalGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked || existingOrder != null) return;
            if (checkedId == R.id.order_metal_silver) {
                purityEt.setText("999", false);
                String silverRate = sp.getString("daily_silver_rate", "");
                if (!silverRate.isEmpty()) rateEt.setText(silverRate);
            } else if (checkedId == R.id.order_metal_gold) {
                purityEt.setText("22K", false);
                String goldRate = sp.getString("daily_gold_22k", "");
                if (!goldRate.isEmpty()) rateEt.setText(goldRate);
            } else {
                purityEt.setText("", false);
            }
        });

        TextWatcher autoEstimateWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (isProgrammaticTotal[0]) return;
                double w = parseDoubleSafe(weightEt.getText() == null ? "" : weightEt.getText().toString());
                double r = parseDoubleSafe(rateEt.getText() == null ? "" : rateEt.getText().toString());
                if (w > 0 && r > 0) {
                    boolean isSilver = metalGroup.getCheckedButtonId() == R.id.order_metal_silver;
                    double est = isSilver ? (w * (r / 1000.0)) : (w * (r / 10.0));
                    isProgrammaticTotal[0] = true;
                    estTotalEt.setText(String.format(Locale.US, "%.0f", est));
                    isProgrammaticTotal[0] = false;
                }
            }
        };
        weightEt.addTextChangedListener(autoEstimateWatcher);
        rateEt.addTextChangedListener(autoEstimateWatcher);

        if (existingOrder != null) {
            dialogTitle.setText(getString(R.string.orders_dialog_edit_title_fmt, existingOrder.id));
            saveBtn.setText(R.string.orders_update_btn);
            customerNameEt.setText(existingOrder.customerName, false);
            phoneEt.setText(existingOrder.customerPhone);
            villageEt.setText(existingOrder.customerVillage);
            itemTitleEt.setText(existingOrder.itemTitle);
            if ("Silver".equalsIgnoreCase(existingOrder.metalType)) metalGroup.check(R.id.order_metal_silver);
            else if ("Other".equalsIgnoreCase(existingOrder.metalType)) metalGroup.check(R.id.order_metal_other);
            else metalGroup.check(R.id.order_metal_gold);
            purityEt.setText(existingOrder.purity, false);
            if (existingOrder.targetWeight > 0) weightEt.setText(String.format(Locale.US, "%.3f", existingOrder.targetWeight));
            if (existingOrder.lockedRate > 0) rateEt.setText(String.format(Locale.US, "%.0f", existingOrder.lockedRate));
            isProgrammaticTotal[0] = true;
            if (existingOrder.estimatedTotal > 0) estTotalEt.setText(String.format(Locale.US, "%.0f", existingOrder.estimatedTotal));
            isProgrammaticTotal[0] = false;
            if (existingOrder.advancePaid > 0) advanceEt.setText(String.format(Locale.US, "%.0f", existingOrder.advancePaid));
            karigarEt.setText(existingOrder.assignedKarigar, false);
            notesEt.setText(existingOrder.notes);
            if (!existingOrder.dueDate.isEmpty()) {
                dueDateTv.setText(getString(R.string.orders_delivery_date_fmt, formatDisplayDate(existingOrder.dueDate)));
            }
        }

        pickDateBtn.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            com.example.billgenerator.security.ScreenSecurityHelper.showSecureDialog(new DatePickerDialog(requireContext(), (dp, y, m, d) -> {
                Calendar picked = Calendar.getInstance();
                picked.set(y, m, d);
                selectedDueIso[0] = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(picked.getTime());
                dueDateTv.setText(getString(R.string.orders_delivery_date_fmt, new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(picked.getTime())));
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)));
        });

        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        saveBtn.setOnClickListener(v -> {
            String custName = customerNameEt.getText() == null ? "" : customerNameEt.getText().toString().trim();
            String phone = phoneEt.getText() == null ? "" : phoneEt.getText().toString().trim();
            String village = villageEt.getText() == null ? "" : villageEt.getText().toString().trim();
            String title = itemTitleEt.getText() == null ? "" : itemTitleEt.getText().toString().trim();
            String estStr = estTotalEt.getText() == null ? "" : estTotalEt.getText().toString().trim();

            if (custName.isEmpty() || title.isEmpty() || estStr.isEmpty()) {
                Toast.makeText(getContext(), R.string.toast_orders_required_fields, Toast.LENGTH_SHORT).show();
                return;
            }

            int checkedMetalId = metalGroup.getCheckedButtonId();
            String metalType = checkedMetalId == R.id.order_metal_silver ? "Silver"
                    : (checkedMetalId == R.id.order_metal_other ? "Other" : "Gold");
            String purity = purityEt.getText() == null ? "" : purityEt.getText().toString().trim();
            double weight = parseDoubleSafe(weightEt.getText() == null ? "" : weightEt.getText().toString());
            double rate = parseDoubleSafe(rateEt.getText() == null ? "" : rateEt.getText().toString());
            double estTotal = parseDoubleSafe(estStr);
            double advance = parseDoubleSafe(advanceEt.getText() == null ? "" : advanceEt.getText().toString());
            String karigar = karigarEt.getText() == null ? "" : karigarEt.getText().toString().trim();
            String notes = notesEt.getText() == null ? "" : notesEt.getText().toString().trim();

            if (estTotal <= 0) {
                Toast.makeText(getContext(), R.string.toast_orders_est_positive, Toast.LENGTH_SHORT).show();
                return;
            }

            databaseSystem.databaseExecutor.execute(() -> {
                long customerId = -1;
                if (!phone.isEmpty()) {
                    customerId = dbHelper.insertOrGetCustomer(custName, phone, village);
                }
                if (existingOrder == null) {
                    dbHelper.insertCustomOrder(customerId, custName, phone, village, title, metalType, purity,
                            weight, rate, estTotal, advance, selectedDueIso[0], karigar, "Pending", notes);
                } else {
                    dbHelper.updateCustomOrder(existingOrder.id, customerId, custName, phone, village, title, metalType, purity,
                            weight, rate, estTotal, advance, selectedDueIso[0], karigar, existingOrder.status, notes);
                }
                mainHandler.post(() -> {
                    if (!isAdded()) return;
                    Toast.makeText(getContext(), existingOrder == null ? R.string.toast_order_saved : R.string.toast_order_updated, Toast.LENGTH_SHORT).show();
                    loadOrders();
                    dialog.dismiss();
                });
            });
        });

        dialog.show();
    }

    private void setupOrderCustomerAutocomplete(AutoCompleteTextView nameView, TextInputEditText phoneView, TextInputEditText villageView) {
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

    private void showAddAdvanceDialog(CustomOrder order) {
        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setHint(R.string.orders_add_advance_hint);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad / 2, pad, pad / 2);

        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.orders_add_advance_title_fmt, order.itemTitle))
                .setMessage(getString(R.string.orders_advance_summary_fmt, currencyFormat.format(order.advancePaid), currencyFormat.format(order.getBalanceDue())))
                .setView(input)
                .setPositiveButton(R.string.action_add, (d, w) -> {
                    double amt = parseDoubleSafe(input.getText().toString());
                    if (amt <= 0) {
                        Toast.makeText(getContext(), R.string.toast_invalid_amount, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    databaseSystem.databaseExecutor.execute(() -> {
                        dbHelper.addOrderAdvancePayment(order.id, amt);
                        mainHandler.post(() -> {
                            Toast.makeText(getContext(), R.string.toast_advance_updated, Toast.LENGTH_SHORT).show();
                            loadOrders();
                        });
                    });
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private String getLocalizedOrderStatus(String status) {
        if ("In Progress".equalsIgnoreCase(status)) return getString(R.string.orders_status_in_progress);
        if ("Ready".equalsIgnoreCase(status)) return getString(R.string.orders_status_ready);
        if ("Delivered".equalsIgnoreCase(status)) return getString(R.string.orders_status_delivered);
        if ("Cancelled".equalsIgnoreCase(status)) return getString(R.string.orders_status_cancelled);
        return getString(R.string.orders_status_pending);
    }

    private String getLocalizedMetalType(String metalType) {
        if ("Silver".equalsIgnoreCase(metalType)) return getString(R.string.bill_gen_metal_silver);
        if ("Other".equalsIgnoreCase(metalType)) return getString(R.string.bill_gen_metal_other);
        return getString(R.string.bill_gen_metal_gold);
    }

    private void showStatusMenu(View anchor, CustomOrder order) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        String[] statuses = {"Pending", "In Progress", "Ready", "Delivered", "Cancelled"};
        for (int i = 0; i < statuses.length; i++) {
            popup.getMenu().add(0, i, i, getLocalizedOrderStatus(statuses[i]));
        }
        popup.setOnMenuItemClickListener(item -> {
            String newStatus = statuses[item.getItemId()];
            String localizedStatus = getLocalizedOrderStatus(newStatus);
            databaseSystem.databaseExecutor.execute(() -> {
                dbHelper.updateCustomOrderStatus(order.id, newStatus);
                mainHandler.post(() -> {
                    Toast.makeText(getContext(), getString(R.string.toast_order_status_fmt, localizedStatus), Toast.LENGTH_SHORT).show();
                    loadOrders();
                });
            });
            return true;
        });
        popup.show();
    }

    private void convertOrderToBill(CustomOrder order) {
        if (!(requireActivity() instanceof MainActivity)) return;
        PendingBillPrefill prefill = new PendingBillPrefill();
        prefill.customerName = order.customerName;
        prefill.customerPhone = order.customerPhone;
        prefill.customerVillage = order.customerVillage;
        prefill.manualTotal = order.getBalanceDue() > 0.001 ? order.getBalanceDue() : order.estimatedTotal;
        prefill.sourceNote = getString(R.string.orders_loaded_prefill_note_fmt, order.id, order.itemTitle);
        ((MainActivity) requireActivity()).navigateToBillWithPrefill(prefill);
    }

    private void sendOrderWhatsAppUpdate(CustomOrder order) {
        if (order.customerPhone.isEmpty()) {
            Toast.makeText(getContext(), R.string.toast_no_phone, Toast.LENGTH_SHORT).show();
            return;
        }
        String digits = order.customerPhone.replaceAll("[^0-9]", "");
        if (digits.length() == 10) digits = "91" + digits;
        else if (digits.length() == 11 && digits.startsWith("0")) digits = "91" + digits.substring(1);

        String message = getString(R.string.orders_whatsapp_msg_fmt,
                order.customerName, order.id, order.itemTitle, getLocalizedMetalType(order.metalType), order.purity, order.targetWeight,
                getLocalizedOrderStatus(order.status), currencyFormat.format(order.estimatedTotal), currencyFormat.format(order.advancePaid),
                currencyFormat.format(order.getBalanceDue()));

        try {
            Intent intent = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://wa.me/" + digits + "?text=" + Uri.encode(message)));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(getContext(), R.string.toast_unable_open_whatsapp, Toast.LENGTH_SHORT).show();
        }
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

    private class OrdersAdapter extends RecyclerView.Adapter<OrdersAdapter.OrderViewHolder> {

        @NonNull
        @Override
        public OrderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_custom_order, parent, false);
            return new OrderViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull OrderViewHolder holder, int position) {
            CustomOrder order = filteredOrders.get(position);
            holder.title.setText(order.itemTitle);
            StringBuilder spec = new StringBuilder(getLocalizedMetalType(order.metalType));
            if (!order.purity.isEmpty()) spec.append(" • ").append(order.purity);
            if (order.targetWeight > 0) spec.append(String.format(Locale.getDefault(), " • %.3f g", order.targetWeight));
            if (order.lockedRate > 0) spec.append(" @ ").append(currencyFormat.format(order.lockedRate));
            holder.spec.setText(spec.toString());

            holder.statusBadge.setText(getLocalizedOrderStatus(order.status));
            styleStatusBadge(holder.statusBadge, order.status);

            holder.customerLine.setText(order.customerPhone.isEmpty()
                    ? order.customerName
                    : order.customerName + " • " + order.customerPhone);

            String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            boolean closed = "Delivered".equalsIgnoreCase(order.status) || "Cancelled".equalsIgnoreCase(order.status);
            if (!order.dueDate.isEmpty()) {
                holder.dueDate.setText(getString(R.string.orders_due_fmt, formatDisplayDate(order.dueDate)));
                if (!closed && order.dueDate.compareTo(todayIso) < 0) {
                    holder.dueDate.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_error));
                    holder.dueDate.setText(getString(R.string.orders_overdue_fmt, formatDisplayDate(order.dueDate)));
                } else if (!closed && order.dueDate.equals(todayIso)) {
                    holder.dueDate.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_warning));
                    holder.dueDate.setText(getString(R.string.orders_due_today_fmt, formatDisplayDate(order.dueDate)));
                } else {
                    holder.dueDate.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface_variant));
                }
            } else {
                holder.dueDate.setText(R.string.orders_no_due_date);
                holder.dueDate.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface_variant));
            }

            if (!order.assignedKarigar.isEmpty()) {
                holder.karigar.setVisibility(View.VISIBLE);
                holder.karigar.setText(getString(R.string.orders_karigar_fmt, order.assignedKarigar));
            } else {
                holder.karigar.setVisibility(View.GONE);
            }

            if (!order.notes.isEmpty()) {
                holder.notes.setVisibility(View.VISIBLE);
                holder.notes.setText(order.notes);
            } else {
                holder.notes.setVisibility(View.GONE);
            }

            holder.estTotal.setText(currencyFormat.format(order.estimatedTotal));
            holder.advance.setText(currencyFormat.format(order.advancePaid));
            holder.balance.setText(currencyFormat.format(order.getBalanceDue()));

            holder.btnAdvance.setOnClickListener(v -> showAddAdvanceDialog(order));
            holder.statusBadge.setOnClickListener(v -> showStatusMenu(v, order));
            holder.btnBill.setOnClickListener(v -> convertOrderToBill(order));
            holder.btnMore.setOnClickListener(v -> showOverflowMenu(v, order));
        }

        private void showOverflowMenu(View anchor, CustomOrder order) {
            PopupMenu menu = new PopupMenu(requireContext(), anchor);
            menu.getMenu().add(0, 5, 0, R.string.orders_card_status_btn);
            menu.getMenu().add(0, 1, 1, R.string.orders_menu_call);
            menu.getMenu().add(0, 2, 2, R.string.orders_menu_whatsapp);
            menu.getMenu().add(0, 3, 3, R.string.orders_menu_edit);
            menu.getMenu().add(0, 4, 4, R.string.orders_menu_delete);
            menu.setOnMenuItemClickListener(item -> {
                int id = item.getItemId();
                if (id == 5) {
                    showStatusMenu(anchor, order);
                } else if (id == 1) {
                    if (order.customerPhone.isEmpty()) {
                        Toast.makeText(getContext(), R.string.toast_no_phone, Toast.LENGTH_SHORT).show();
                    } else {
                        startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + order.customerPhone)));
                    }
                } else if (id == 2) {
                    sendOrderWhatsAppUpdate(order);
                } else if (id == 3) {
                    showOrderDialog(order);
                } else if (id == 4) {
                    com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                            .setTitle(getString(R.string.orders_delete_title_fmt, order.id))
                            .setMessage(getString(R.string.orders_delete_msg_fmt, order.itemTitle, order.customerName))
                            .setPositiveButton(R.string.action_delete, (d, w) -> databaseSystem.databaseExecutor.execute(() -> {
                                dbHelper.moveCustomOrderToRecycleBin(order.id);
                                mainHandler.post(() -> {
                                    if (!isAdded() || getContext() == null) return;
                                    Toast.makeText(getContext(), R.string.toast_moved_to_recycle_bin, Toast.LENGTH_SHORT).show();
                                    loadOrders();
                                });
                            }))
                            .setNegativeButton(R.string.action_cancel, null));
                }
                return true;
            });
            menu.show();
        }

        private void styleStatusBadge(TextView badge, String status) {
            if ("Ready".equalsIgnoreCase(status) || "Delivered".equalsIgnoreCase(status)) {
                badge.setBackgroundResource(R.drawable.bg_badge_gold);
                badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_success));
            } else if ("In Progress".equalsIgnoreCase(status)) {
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
            return filteredOrders.size();
        }

        class OrderViewHolder extends RecyclerView.ViewHolder {
            final TextView title, spec, statusBadge, customerLine, dueDate, karigar, notes;
            final TextView estTotal, advance, balance;
            final Button btnAdvance, btnBill, btnMore;

            OrderViewHolder(@NonNull View itemView) {
                super(itemView);
                title = itemView.findViewById(R.id.order_item_title);
                spec = itemView.findViewById(R.id.order_spec_subtitle);
                statusBadge = itemView.findViewById(R.id.order_status_badge);
                customerLine = itemView.findViewById(R.id.order_customer_line);
                dueDate = itemView.findViewById(R.id.order_due_date_text);
                karigar = itemView.findViewById(R.id.order_karigar_text);
                notes = itemView.findViewById(R.id.order_notes_text);
                estTotal = itemView.findViewById(R.id.order_est_total_text);
                advance = itemView.findViewById(R.id.order_advance_text);
                balance = itemView.findViewById(R.id.order_balance_text);
                btnAdvance = itemView.findViewById(R.id.btn_order_advance);
                btnBill = itemView.findViewById(R.id.btn_order_bill);
                btnMore = itemView.findViewById(R.id.btn_order_more);
            }
        }
    }
}
