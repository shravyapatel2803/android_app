package com.example.billgenerator.fragments;

import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.databinding.FragmentWorkerLedgerBinding;
import com.example.billgenerator.ui.UiAnimationHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class WorkerLedgerFragment extends Fragment {

    private FragmentWorkerLedgerBinding binding;
    private databaseSystem dbHelper;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<WorkerModel> allWorkers = new ArrayList<>();
    private final List<WorkerModel> filteredWorkers = new ArrayList<>();
    private WorkerAdapter adapter;
    private String searchQuery = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentWorkerLedgerBinding.inflate(inflater, container, false);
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
        binding.workerRecyclerView.setLayoutManager(
                isTablet ? new GridLayoutManager(requireContext(), 2) : new LinearLayoutManager(requireContext()));
        adapter = new WorkerAdapter();
        binding.workerRecyclerView.setAdapter(adapter);
        UiAnimationHelper.setupRecyclerViewAnimations(binding.workerRecyclerView);
        UiAnimationHelper.attachFabScrollBehavior(binding.workerRecyclerView, binding.fabAddWorker);

        UiAnimationHelper.configureEmptyState(
                binding.workerEmptyState.getRoot(),
                R.drawable.ic_empty_inventory,
                getString(R.string.worker_empty_title),
                getString(R.string.worker_empty_msg),
                getString(R.string.worker_add_new),
                this::showAddWorkerDialog
        );

        binding.workerSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.getDefault());
                applyFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        binding.fabAddWorker.setOnClickListener(v -> showAddWorkerDialog());
    }

    @Override
    public void onResume() {
        super.onResume();
        loadWorkers();
    }

    private void loadWorkers() {
        databaseSystem.databaseExecutor.execute(() -> {
            List<WorkerModel> temp = new ArrayList<>();
            double totalGold = 0.0;
            double totalSilver = 0.0;

            try (Cursor cursor = dbHelper.fetchWorkers()) {
                if (cursor != null) {
                    while (cursor.moveToNext()) {
                        double g = cursor.getDouble(cursor.getColumnIndexOrThrow("gold_balance"));
                        double s = cursor.getDouble(cursor.getColumnIndexOrThrow("silver_balance"));
                        totalGold += g;
                        totalSilver += s;
                        temp.add(new WorkerModel(
                                cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                                cursor.getString(cursor.getColumnIndexOrThrow("name")),
                                cursor.getString(cursor.getColumnIndexOrThrow("phone")),
                                g,
                                s
                        ));
                    }
                }
            }

            final double finalGold = totalGold;
            final double finalSilver = totalSilver;
            mainHandler.post(() -> {
                if (!isAdded() || binding == null) return;
                allWorkers.clear();
                allWorkers.addAll(temp);
                binding.workerTotalCount.setText(String.valueOf(temp.size()));
                binding.workerTotalGold.setText(String.format(Locale.getDefault(), "%.3f g", finalGold));
                binding.workerTotalSilver.setText(String.format(Locale.getDefault(), "%.3f g", finalSilver));
                applyFilter();
            });
        });
    }

    private void applyFilter() {
        if (binding == null) return;
        filteredWorkers.clear();
        for (WorkerModel w : allWorkers) {
            boolean matches = searchQuery.isEmpty()
                    || (w.name != null && w.name.toLowerCase(Locale.getDefault()).contains(searchQuery))
                    || (w.phone != null && w.phone.toLowerCase(Locale.getDefault()).contains(searchQuery));
            if (matches) filteredWorkers.add(w);
        }
        adapter.notifyDataSetChanged();
        UiAnimationHelper.setVisible(binding.workerEmptyState.getRoot(), filteredWorkers.isEmpty());
    }

    private void showAddWorkerDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        View v = getLayoutInflater().inflate(R.layout.add_customer_dialog, null);
        ((TextView) v.findViewById(R.id.dialog_title)).setText(R.string.worker_add_dialog_title);
        EditText name = v.findViewById(R.id.edit_customer_name);
        EditText phone = v.findViewById(R.id.edit_customer_phone);
        v.findViewById(R.id.edit_customer_village).setVisibility(View.GONE);
        View debtInput = v.findViewById(R.id.edit_customer_debt);
        if (debtInput != null) debtInput.setVisibility(View.GONE);

        builder.setView(v);
        AlertDialog dialog = builder.create();
        v.findViewById(R.id.save_button).setOnClickListener(view -> {
            String n = name.getText().toString().trim();
            String p = phone.getText().toString().trim();
            if (n.isEmpty()) {
                Toast.makeText(getContext(), R.string.toast_name_required, Toast.LENGTH_SHORT).show();
                return;
            }
            databaseSystem.databaseExecutor.execute(() -> {
                dbHelper.insertWorker(n, p);
                mainHandler.post(() -> {
                    if (!isAdded()) return;
                    loadWorkers();
                    dialog.dismiss();
                });
            });
        });
        com.example.billgenerator.security.ScreenSecurityHelper.showSecureDialog(dialog);
    }

    private void showTransactionDialog(WorkerModel worker) {
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(8));

        TextView metalLabel = new TextView(requireContext());
        metalLabel.setText(R.string.stock_metal_type_label);
        metalLabel.setTypeface(null, Typeface.BOLD);
        root.addView(metalLabel);

        RadioGroup metalGroup = new RadioGroup(requireContext());
        metalGroup.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton rbGold = new RadioButton(requireContext());
        rbGold.setId(View.generateViewId());
        rbGold.setText(R.string.bill_gen_metal_gold);
        rbGold.setChecked(true);
        RadioButton rbSilver = new RadioButton(requireContext());
        rbSilver.setId(View.generateViewId());
        rbSilver.setText(R.string.bill_gen_metal_silver);
        metalGroup.addView(rbGold);
        metalGroup.addView(rbSilver);
        root.addView(metalGroup);

        TextView actionLabel = new TextView(requireContext());
        actionLabel.setText(R.string.worker_entry_type_label);
        actionLabel.setTypeface(null, Typeface.BOLD);
        actionLabel.setPadding(0, dp(10), 0, 0);
        root.addView(actionLabel);

        RadioGroup actionGroup = new RadioGroup(requireContext());
        actionGroup.setOrientation(RadioGroup.VERTICAL);
        RadioButton rbGiven = new RadioButton(requireContext());
        rbGiven.setId(View.generateViewId());
        rbGiven.setText(R.string.worker_entry_given);
        rbGiven.setChecked(true);
        RadioButton rbReceived = new RadioButton(requireContext());
        rbReceived.setId(View.generateViewId());
        rbReceived.setText(R.string.worker_entry_received);
        RadioButton rbLoss = new RadioButton(requireContext());
        rbLoss.setId(View.generateViewId());
        rbLoss.setText(R.string.worker_entry_loss);
        actionGroup.addView(rbGiven);
        actionGroup.addView(rbReceived);
        actionGroup.addView(rbLoss);
        root.addView(actionGroup);

        EditText etWeight = new EditText(requireContext());
        etWeight.setHint(R.string.worker_weight_grams_hint);
        etWeight.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        root.addView(etWeight);

        EditText etNote = new EditText(requireContext());
        etNote.setHint(R.string.worker_note_hint);
        etNote.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        root.addView(etNote);

        com.example.billgenerator.security.ScreenSecurityHelper.showSecurePlatformAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.worker_metal_entry_title_fmt, worker.name))
                .setView(root)
                .setPositiveButton(R.string.worker_save_entry, (d, w) -> {
                    String wStr = etWeight.getText().toString().trim();
                    String nStr = etNote.getText().toString().trim();
                    if (wStr.isEmpty()) {
                        Toast.makeText(getContext(), R.string.toast_enter_weight_grams, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String metal = metalGroup.getCheckedRadioButtonId() == rbSilver.getId() ? "SILVER" : "GOLD";
                    String type = "GIVEN";
                    int checkedAction = actionGroup.getCheckedRadioButtonId();
                    if (checkedAction == rbReceived.getId()) type = "RECEIVED";
                    else if (checkedAction == rbLoss.getId()) type = "LOSS";

                    handleWorkerLog(worker, type, metal, wStr, nStr);
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private String getLocalizedLogType(String type) {
        if ("RECEIVED".equalsIgnoreCase(type)) return getString(R.string.worker_type_received_short);
        if ("LOSS".equalsIgnoreCase(type)) return getString(R.string.worker_type_loss_short);
        return getString(R.string.worker_type_given_short);
    }

    private String getLocalizedMetalType(String metalType) {
        if ("SILVER".equalsIgnoreCase(metalType)) return getString(R.string.bill_gen_metal_silver);
        return getString(R.string.bill_gen_metal_gold);
    }

    private void showPassbookDialog(WorkerModel worker) {
        databaseSystem.databaseExecutor.execute(() -> {
            List<WorkerLog> logs = new ArrayList<>();
            try (Cursor c = dbHelper.fetchWorkerLogs(worker.id)) {
                if (c != null) {
                    while (c.moveToNext()) {
                        logs.add(new WorkerLog(
                                c.getString(c.getColumnIndexOrThrow("type")),
                                c.getString(c.getColumnIndexOrThrow("metal_type")),
                                c.getDouble(c.getColumnIndexOrThrow("weight")),
                                c.getString(c.getColumnIndexOrThrow("note")),
                                c.getString(c.getColumnIndexOrThrow("created_at"))
                        ));
                    }
                }
            }

            mainHandler.post(() -> {
                if (!isAdded()) return;
                ScrollView scroll = new ScrollView(requireContext());
                LinearLayout list = new LinearLayout(requireContext());
                list.setOrientation(LinearLayout.VERTICAL);
                list.setPadding(dp(16), dp(12), dp(16), dp(12));

                if (logs.isEmpty()) {
                    TextView empty = new TextView(requireContext());
                    empty.setText(getString(R.string.worker_passbook_empty_fmt, worker.name));
                    empty.setPadding(dp(8), dp(16), dp(8), dp(16));
                    list.addView(empty);
                } else {
                    int successColor = ContextCompat.getColor(requireContext(), R.color.status_success);
                    int errorColor = ContextCompat.getColor(requireContext(), R.color.status_error);
                    int warnColor = ContextCompat.getColor(requireContext(), R.color.status_warning);

                    for (WorkerLog log : logs) {
                        MaterialCardView card = new MaterialCardView(requireContext());
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        lp.bottomMargin = dp(8);
                        card.setLayoutParams(lp);
                        card.setRadius(dp(12));
                        card.setCardElevation(0f);
                        card.setStrokeWidth(dp(1));

                        LinearLayout box = new LinearLayout(requireContext());
                        box.setOrientation(LinearLayout.VERTICAL);
                        box.setPadding(dp(12), dp(10), dp(12), dp(10));

                        TextView top = new TextView(requireContext());
                        String sign = "GIVEN".equalsIgnoreCase(log.type) ? "+" : "-";
                        top.setText(String.format(Locale.getDefault(), "%s  •  %s  •  %s%.3f g",
                                getLocalizedLogType(log.type), getLocalizedMetalType(log.metalType), sign, log.weight));
                        top.setTypeface(null, Typeface.BOLD);
                        top.setTextSize(14f);
                        if ("GIVEN".equalsIgnoreCase(log.type)) top.setTextColor(errorColor);
                        else if ("LOSS".equalsIgnoreCase(log.type)) top.setTextColor(warnColor);
                        else top.setTextColor(successColor);

                        TextView sub = new TextView(requireContext());
                        String noteText = (log.note == null || log.note.trim().isEmpty()) ? getString(R.string.worker_no_note) : log.note.trim();
                        sub.setText(log.createdAt + "\n" + noteText);
                        sub.setTextSize(12f);

                        box.addView(top);
                        box.addView(sub);
                        card.addView(box);
                        list.addView(card);
                    }
                }

                scroll.addView(list);
                com.example.billgenerator.security.ScreenSecurityHelper.showSecurePlatformAlertDialog(new AlertDialog.Builder(requireContext())
                        .setTitle(getString(R.string.worker_passbook_title_fmt, worker.name))
                        .setView(scroll)
                        .setPositiveButton(R.string.action_close, null)
                        .setNeutralButton(R.string.worker_plus_entry, (d, w) -> showTransactionDialog(worker)));
            });
        });
    }

    private void handleWorkerLog(WorkerModel w, String type, String metalType, String weightStr, String note) {
        try {
            double weight = Double.parseDouble(weightStr.replace(",", ""));
            if (weight <= 0) {
                Toast.makeText(getContext(), R.string.toast_weight_positive, Toast.LENGTH_SHORT).show();
                return;
            }
            databaseSystem.databaseExecutor.execute(() -> {
                dbHelper.logWorkerTransaction(w.id, type, metalType, weight, note);
                mainHandler.post(() -> {
                    if (!isAdded() || getContext() == null) return;
                    Toast.makeText(getContext(), R.string.toast_entry_saved, Toast.LENGTH_SHORT).show();
                    loadWorkers();
                });
            });
        } catch (NumberFormatException e) {
            Toast.makeText(getContext(), R.string.toast_invalid_weight_value, Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmDeleteWorker(WorkerModel worker) {
        com.example.billgenerator.security.ScreenSecurityHelper.showSecurePlatformAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.worker_delete_title)
                .setMessage(getString(R.string.worker_delete_msg_fmt, worker.name))
                .setPositiveButton(R.string.action_delete, (d, w) -> databaseSystem.databaseExecutor.execute(() -> {
                    dbHelper.deleteWorker(worker.id);
                    mainHandler.post(() -> {
                        if (!isAdded() || binding == null) return;
                        loadWorkers();
                    });
                }))
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void dialPhone(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            Toast.makeText(getContext(), R.string.toast_no_phone, Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.trim())));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private class WorkerAdapter extends RecyclerView.Adapter<WorkerAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_worker, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int pos) {
            WorkerModel m = filteredWorkers.get(pos);
            h.name.setText(m.name);
            h.phone.setText(m.phone == null || m.phone.trim().isEmpty() ? getString(R.string.label_no_phone) : m.phone);
            h.goldBalance.setText(String.format(Locale.getDefault(), "%.3f g", m.gold));
            h.silverBalance.setText(String.format(Locale.getDefault(), "%.3f g", m.silver));

            h.btnEntry.setOnClickListener(v -> showTransactionDialog(m));
            h.btnPassbook.setOnClickListener(v -> showPassbookDialog(m));
            h.btnCall.setOnClickListener(v -> dialPhone(m.phone));
            h.btnMore.setOnClickListener(v -> {
                PopupMenu popup = new PopupMenu(requireContext(), v);
                popup.getMenu().add(0, 1, 0, R.string.worker_delete_title);
                popup.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == 1) confirmDeleteWorker(m);
                    return true;
                });
                popup.show();
            });
            h.itemView.setOnClickListener(v -> showPassbookDialog(m));
        }

        @Override
        public int getItemCount() {
            return filteredWorkers.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView name, phone, goldBalance, silverBalance;
            final MaterialButton btnEntry, btnPassbook, btnCall, btnMore;

            VH(@NonNull View v) {
                super(v);
                name = v.findViewById(R.id.item_worker_name);
                phone = v.findViewById(R.id.item_worker_phone);
                goldBalance = v.findViewById(R.id.item_worker_gold_balance);
                silverBalance = v.findViewById(R.id.item_worker_silver_balance);
                btnEntry = v.findViewById(R.id.btn_worker_entry);
                btnPassbook = v.findViewById(R.id.btn_worker_passbook);
                btnCall = v.findViewById(R.id.btn_worker_call);
                btnMore = v.findViewById(R.id.btn_worker_more);
            }
        }
    }

    private static class WorkerModel {
        final int id;
        final String name, phone;
        final double gold, silver;

        WorkerModel(int id, String name, String phone, double gold, double silver) {
            this.id = id;
            this.name = name;
            this.phone = phone;
            this.gold = gold;
            this.silver = silver;
        }
    }

    private static class WorkerLog {
        final String type, metalType, note, createdAt;
        final double weight;

        WorkerLog(String type, String metalType, double weight, String note, String createdAt) {
            this.type = type;
            this.metalType = metalType;
            this.weight = weight;
            this.note = note;
            this.createdAt = createdAt;
        }
    }
}
