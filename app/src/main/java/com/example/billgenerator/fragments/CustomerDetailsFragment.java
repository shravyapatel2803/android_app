package com.example.billgenerator.fragments;

import android.app.Dialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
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
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SearchView;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.MainActivity;
import com.example.billgenerator.R;
import com.example.billgenerator.adapters.customer_recycler_adapter;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.databinding.FragmentCustomerDetailsBinding;
import com.example.billgenerator.models.customer_recycler_model;
import com.example.billgenerator.ui.UiAnimationHelper;
import com.example.billgenerator.utils.ClipboardPhoneHelper;
import com.example.billgenerator.utils.CustomerDuplicateFinder;
import com.example.billgenerator.utils.OcrTextParser;
import com.example.billgenerator.utils.SmartOcrHelper;
import com.google.android.material.button.MaterialButton;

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

public class CustomerDetailsFragment extends Fragment {

    private enum CustomerBalanceFilter {
        ALL,
        DEBT,
        CREDIT,
        CLEAR
    }

    private FragmentCustomerDetailsBinding binding;
    private customer_recycler_adapter adapter;
    private final ArrayList<customer_recycler_model> customerList = new ArrayList<>();
    private final ArrayList<customer_recycler_model> filteredList = new ArrayList<>();
    private databaseSystem dbHelper;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final String TAG = "CustomerDetailsFrag";
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));
    private CustomerBalanceFilter selectedBalanceFilter = CustomerBalanceFilter.ALL;
    private int selectedSortIndex = 0; // 0=Name A-Z, 1=Highest Debt, 2=Highest Credit
    private String searchQuery = "";
    private boolean privacyMode = false;

    private ActivityResultLauncher<String> ocrCameraPermLauncher;
    private ActivityResultLauncher<Uri> ocrCameraLauncher;
    private ActivityResultLauncher<String> ocrGalleryLauncher;
    private SmartOcrHelper.TempCapture pendingOcrCapture;
    private java.util.function.Consumer<OcrTextParser.CustomerScanResult> pendingOcrConsumer;

    private String[] getSortOptions() {
        return new String[]{
                getString(R.string.cust_sort_name_az),
                getString(R.string.cust_sort_highest_debt),
                getString(R.string.cust_sort_highest_credit)
        };
    }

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
                runCustomerOcr(cap.uri, cap.file);
            } else if (cap != null) {
                SmartOcrHelper.deleteTempFile(cap.file);
            }
        });
        ocrGalleryLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null && isAdded() && getContext() != null) {
                runCustomerOcr(uri, null);
            }
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentCustomerDetailsBinding.inflate(inflater, container, false);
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

        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.customer_details_menu, menu);
                MenuItem searchItem = menu.findItem(R.id.action_search);
                SearchView searchView = (SearchView) searchItem.getActionView();
                if (searchView != null) {
                    searchView.setQueryHint(getString(R.string.cust_search_long_hint));
                    searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                        @Override
                        public boolean onQueryTextSubmit(String query) {
                            searchQuery = query == null ? "" : query;
                            applyCustomerFilters();
                            return false;
                        }

                        @Override
                        public boolean onQueryTextChange(String newText) {
                            searchQuery = newText == null ? "" : newText;
                            applyCustomerFilters();
                            return true;
                        }
                    });
                }
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                int id = menuItem.getItemId();
                if (id == R.id.action_generate_pdf) {
                    generateCustomersPdf();
                    return true;
                } else if (id == R.id.action_merge_duplicates) {
                    showMergeDuplicatesDialog();
                    return true;
                } else if (id == R.id.action_export_csv) {
                    exportCustomersCsv();
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        dbHelper = databaseSystem.getInstance(requireContext());

        UiAnimationHelper.configureEmptyState(
                binding.emptyViewInclude.getRoot(),
                R.drawable.ic_empty_bills,
                getString(R.string.cust_empty_state_title),
                getString(R.string.cust_empty_state_msg),
                getString(R.string.cust_add_new),
                this::showAddCustomerDialog
        );

        setupFilterChips();
        setupSortDropdown();
        binding.btnReviewDuplicates.setOnClickListener(v -> showMergeDuplicatesDialog());

        boolean isTablet = getResources().getConfiguration().smallestScreenWidthDp >= 600;
        if (isTablet) {
            binding.customerDetailRecyclerView.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(getContext(), 2));
        } else {
            binding.customerDetailRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        }

        adapter = new customer_recycler_adapter(requireContext(), filteredList, this);
        binding.customerDetailRecyclerView.setAdapter(adapter);
        UiAnimationHelper.setupRecyclerViewAnimations(binding.customerDetailRecyclerView);
        UiAnimationHelper.attachFabScrollBehavior(binding.customerDetailRecyclerView, binding.fabAddCustomer);

        loadCustomersFromDB();

        binding.fabAddCustomer.setOnClickListener(v -> showAddCustomerDialog());
    }

    private void checkClipboardPhoneBanner() {
        if (binding == null || getContext() == null || !isAdded()) return;
        String copiedPhone = ClipboardPhoneHelper.getCopiedPhoneIfAny(requireContext());
        if (copiedPhone.isEmpty()) {
            binding.customerClipboardBanner.setVisibility(View.GONE);
            return;
        }
        binding.customerClipboardBanner.setVisibility(View.VISIBLE);
        binding.customerClipboardBannerText.setText(getString(R.string.clipboard_cust_lookup_fmt, copiedPhone));
        binding.btnClipboardLookup.setOnClickListener(v -> {
            customer_recycler_model match = null;
            for (customer_recycler_model c : customerList) {
                String norm = CustomerDuplicateFinder.normalizeIndianPhoneDisplay(c.phone);
                if (copiedPhone.equals(norm)) {
                    match = c;
                    break;
                }
            }
            if (match != null) {
                showTransactionTimeline(match);
            } else {
                showAddCustomerDialog(copiedPhone);
            }
        });
    }

    private void startCustomerOcrScan(java.util.function.Consumer<OcrTextParser.CustomerScanResult> consumer) {
        pendingOcrConsumer = consumer;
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

    private void runCustomerOcr(@NonNull Uri uri, @Nullable File tempFile) {
        if (getContext() == null) return;
        Toast.makeText(getContext(), R.string.ocr_scanning, Toast.LENGTH_SHORT).show();
        SmartOcrHelper.recognizeTextFromUri(requireContext(), uri, tempFile, (text, error) -> {
            if (!isAdded() || getContext() == null) return;
            if (error != null) {
                Toast.makeText(getContext(), getString(R.string.ocr_failed_fmt, error), Toast.LENGTH_SHORT).show();
                return;
            }
            OcrTextParser.CustomerScanResult res = OcrTextParser.parseCustomerCard(text);
            if (res.isEmpty()) {
                Toast.makeText(getContext(), R.string.ocr_no_text_found, Toast.LENGTH_SHORT).show();
                return;
            }
            if (pendingOcrConsumer != null) {
                pendingOcrConsumer.accept(res);
                Toast.makeText(getContext(), R.string.ocr_customer_filled, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setupFilterChips() {
        binding.customerFilterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds == null || checkedIds.isEmpty()) {
                selectedBalanceFilter = CustomerBalanceFilter.ALL;
            } else {
                int checkedId = checkedIds.get(0);
                if (checkedId == R.id.chip_customer_debt) {
                    selectedBalanceFilter = CustomerBalanceFilter.DEBT;
                } else if (checkedId == R.id.chip_customer_credit) {
                    selectedBalanceFilter = CustomerBalanceFilter.CREDIT;
                } else if (checkedId == R.id.chip_customer_clear) {
                    selectedBalanceFilter = CustomerBalanceFilter.CLEAR;
                } else {
                    selectedBalanceFilter = CustomerBalanceFilter.ALL;
                }
            }
            applyCustomerFilters();
        });
    }

    private void setupSortDropdown() {
        String[] options = getSortOptions();
        binding.chipCustomerSort.setText(options[selectedSortIndex] + " ▾");
        binding.chipCustomerSort.setOnClickListener(v -> {
            String[] currentOptions = getSortOptions();
            android.widget.PopupMenu popup = new android.widget.PopupMenu(requireContext(), v);
            for (int i = 0; i < currentOptions.length; i++) {
                popup.getMenu().add(0, i, i, currentOptions[i]);
            }
            popup.setOnMenuItemClickListener(item -> {
                selectedSortIndex = item.getItemId();
                binding.chipCustomerSort.setText(currentOptions[selectedSortIndex] + " ▾");
                applyCustomerFilters();
                return true;
            });
            popup.show();
        });
    }

    public void onCustomerDeleted(int deletedCustomerId) {
        for (int i = 0; i < customerList.size(); i++) {
            if (customerList.get(i).id == deletedCustomerId) {
                customerList.remove(i);
                break;
            }
        }
        applyCustomerFilters();
    }

    private void loadCustomersFromDB() {
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        privacyMode = sp.getBoolean("enable_privacy_mode", false);
        if (adapter != null) {
            adapter.setPrivacyMode(privacyMode);
        }

        databaseSystem.databaseExecutor.execute(() -> {
            ArrayList<customer_recycler_model> loaded = new ArrayList<>();
            try (Cursor cursor = dbHelper.fetchCustomers()) {
                if (cursor != null) {
                    int idIndex = cursor.getColumnIndexOrThrow("id");
                    int nameIndex = cursor.getColumnIndexOrThrow("name");
                    int phoneIndex = cursor.getColumnIndexOrThrow("phone");
                    int villageIndex = cursor.getColumnIndexOrThrow("village");
                    int debtIndex = cursor.getColumnIndexOrThrow("debt");

                    while (cursor.moveToNext()) {
                        loaded.add(new customer_recycler_model(
                                cursor.getInt(idIndex),
                                cursor.getString(nameIndex),
                                cursor.getString(phoneIndex),
                                cursor.getString(villageIndex),
                                cursor.getDouble(debtIndex)
                        ));
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Error loading customers", e);
            }

            List<CustomerDuplicateFinder.CustomerCandidate> cleanupCandidates = dbHelper.fetchCustomerCandidatesForCleanup();
            int duplicateGroupCount = CustomerDuplicateFinder.findDuplicates(cleanupCandidates).size();

            mainHandler.post(() -> {
                if (!isAdded() || binding == null || getContext() == null) return;
                customerList.clear();
                customerList.addAll(loaded);
                applyCustomerFilters();
                updateDuplicateBanner(duplicateGroupCount);
                openCustomerFromNotificationIfRequested();
            });
        });
    }

    private void updateDuplicateBanner(int duplicateGroupCount) {
        if (binding == null || !isAdded()) return;
        if (duplicateGroupCount <= 0) {
            binding.customerDuplicatesBanner.setVisibility(View.GONE);
        } else {
            binding.customerDuplicatesBanner.setVisibility(View.VISIBLE);
            binding.customerDuplicatesBannerText.setText(
                    duplicateGroupCount == 1
                            ? getString(R.string.cust_dup_banner_one)
                            : getString(R.string.cust_dup_banner_many_fmt, duplicateGroupCount)
            );
        }
    }

    private void applyCustomerFilters() {
        if (binding == null) return;

        ArrayList<customer_recycler_model> filtered = new ArrayList<>();
        String search = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.getDefault());
        double totalDebt = 0;

        for (customer_recycler_model customer : customerList) {
            boolean matchesSearch = search.isEmpty()
                    || (customer.name != null && customer.name.toLowerCase(Locale.getDefault()).contains(search))
                    || (customer.phone != null && customer.phone.toLowerCase(Locale.getDefault()).contains(search))
                    || (customer.village != null && customer.village.toLowerCase(Locale.getDefault()).contains(search));

            if (!matchesSearch) continue;

            boolean matchesBalance;
            switch (selectedBalanceFilter) {
                case DEBT:
                    matchesBalance = customer.debt > 0.001;
                    break;
                case CREDIT:
                    matchesBalance = customer.debt < -0.001;
                    break;
                case CLEAR:
                    matchesBalance = Math.abs(customer.debt) <= 0.001;
                    break;
                case ALL:
                default:
                    matchesBalance = true;
                    break;
            }

            if (matchesBalance) {
                filtered.add(customer);
                if (customer.debt > 0) totalDebt += customer.debt;
            }
        }

        switch (selectedSortIndex) {
            case 1: // Highest Debt First
                filtered.sort((a, b) -> Double.compare(b.debt, a.debt));
                break;
            case 2: // Highest Credit First (most negative first)
                filtered.sort((a, b) -> Double.compare(a.debt, b.debt));
                break;
            case 0:
            default: // Name A-Z
                filtered.sort((a, b) -> {
                    String na = a.name == null ? "" : a.name;
                    String nb = b.name == null ? "" : b.name;
                    return na.compareToIgnoreCase(nb);
                });
                break;
        }

        filteredList.clear();
        filteredList.addAll(filtered);

        binding.customerTotalCount.setText(String.valueOf(filteredList.size()));
        binding.customerTotalDebt.setText(privacyMode ? "₹ ••••" : currencyFormat.format(totalDebt));

        if (filteredList.isEmpty()) {
            binding.customerDetailRecyclerView.setVisibility(View.GONE);
            binding.emptyViewInclude.getRoot().setVisibility(View.VISIBLE);
        } else {
            binding.customerDetailRecyclerView.setVisibility(View.VISIBLE);
            binding.emptyViewInclude.getRoot().setVisibility(View.GONE);
        }

        if (adapter != null) {
            adapter.updateList(filteredList);
        }
    }

    private void openCustomerFromNotificationIfRequested() {
        if (!isAdded()) return;
        Intent intent = requireActivity().getIntent();
        if (intent == null) return;

        int requestedCustomerId = intent.getIntExtra(MainActivity.EXTRA_OPEN_CUSTOMER_ID, -1);
        if (requestedCustomerId <= 0) return;

        intent.removeExtra(MainActivity.EXTRA_OPEN_CUSTOMER_ID);
        intent.removeExtra(MainActivity.EXTRA_OPEN_BILL_ID);
        intent.removeExtra(MainActivity.EXTRA_OPEN_DESTINATION);

        for (customer_recycler_model customer : customerList) {
            if (customer.id == requestedCustomerId) {
                showTransactionTimeline(customer);
                return;
            }
        }

        Toast.makeText(getContext(), R.string.toast_customer_not_found, Toast.LENGTH_SHORT).show();
    }

    private static class TimelineEntry {
        final String type;
        final int id;
        final String date;
        final double amount;
        final double paid;
        final double balance;
        final String note;

        TimelineEntry(String type, int id, String date, double amount, double paid, double balance, String note) {
            this.type = type;
            this.id = id;
            this.date = date;
            this.amount = amount;
            this.paid = paid;
            this.balance = balance;
            this.note = note;
        }
    }

    public void showTransactionTimeline(customer_recycler_model model) {
        final Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_customer_timeline);
        UiAnimationHelper.applyDialogAnimations(dialog);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView nameTv = dialog.findViewById(R.id.timeline_customer_name);
        TextView metaTv = dialog.findViewById(R.id.timeline_customer_meta);
        TextView balanceBadge = dialog.findViewById(R.id.timeline_balance_badge);
        MaterialButton btnCall = dialog.findViewById(R.id.btn_timeline_call);
        MaterialButton btnWhatsapp = dialog.findViewById(R.id.btn_timeline_whatsapp);
        MaterialButton btnLedger = dialog.findViewById(R.id.btn_timeline_ledger);
        MaterialButton btnKhataPdf = dialog.findViewById(R.id.btn_timeline_khata_pdf);
        MaterialButton btnEdit = dialog.findViewById(R.id.btn_timeline_edit);
        MaterialButton btnClose = dialog.findViewById(R.id.btn_timeline_close);
        RecyclerView rv = dialog.findViewById(R.id.timeline_recycler_view);
        TextView emptyTv = dialog.findViewById(R.id.timeline_empty_text);

        nameTv.setText(model.name);
        String meta = (model.phone != null ? model.phone : "") +
                ((model.village != null && !model.village.trim().isEmpty()) ? " • " + model.village.trim() : "");
        metaTv.setText(meta);

        if (model.debt > 0.001) {
            balanceBadge.setText(privacyMode ? getString(R.string.cust_debt_masked) : getString(R.string.cust_due_prefix_fmt, currencyFormat.format(model.debt)));
            balanceBadge.setTextColor(Color.parseColor("#FF8A80"));
        } else if (model.debt < -0.001) {
            balanceBadge.setText(privacyMode ? getString(R.string.cust_credit_masked) : getString(R.string.cust_credit_prefix_fmt, currencyFormat.format(Math.abs(model.debt))));
            balanceBadge.setTextColor(Color.parseColor("#81C784"));
        } else {
            balanceBadge.setText(R.string.cust_settled);
            balanceBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_gold_light));
        }

        btnCall.setOnClickListener(v -> {
            if (model.phone != null && !model.phone.trim().isEmpty()) {
                startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + model.phone.trim())));
            } else {
                Toast.makeText(getContext(), R.string.toast_no_phone, Toast.LENGTH_SHORT).show();
            }
        });

        btnWhatsapp.setOnClickListener(v -> {
            String digits = model.phone == null ? "" : model.phone.replaceAll("[^0-9]", "");
            if (digits.length() == 10) digits = "91" + digits;
            if (digits.isEmpty()) {
                Toast.makeText(getContext(), R.string.toast_no_phone, Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + digits)));
            } catch (Exception e) {
                Toast.makeText(getContext(), R.string.toast_unable_open_whatsapp, Toast.LENGTH_SHORT).show();
            }
        });

        btnLedger.setOnClickListener(v -> {
            dialog.dismiss();
            DebtHistoryDialogFragment.newInstance(model.id, model.name)
                    .show(getParentFragmentManager(), "debt_history_dialog");
        });

        if (btnKhataPdf != null) {
            btnKhataPdf.setOnClickListener(v -> exportCustomerKhataPdf(model));
        }

        btnEdit.setOnClickListener(v -> {
            dialog.dismiss();
            showEditCustomerDialog(model);
        });

        btnClose.setOnClickListener(v -> dialog.dismiss());

        ArrayList<TimelineEntry> entries = new ArrayList<>();
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        RecyclerView.Adapter<RecyclerView.ViewHolder> timelineAdapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_customer_timeline, parent, false);
                return new RecyclerView.ViewHolder(row) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                TimelineEntry e = entries.get(position);
                TextView typeBadge = holder.itemView.findViewById(R.id.timeline_item_type_badge);
                TextView dateTv = holder.itemView.findViewById(R.id.timeline_item_date);
                TextView amountTv = holder.itemView.findViewById(R.id.timeline_item_amount);
                TextView detailsTv = holder.itemView.findViewById(R.id.timeline_item_details);
                TextView noteTv = holder.itemView.findViewById(R.id.timeline_item_note);

                boolean isBill = "bill".equalsIgnoreCase(e.type);
                typeBadge.setText(isBill
                        ? getString(R.string.cust_timeline_bill_id_fmt, e.id)
                        : getString(R.string.cust_timeline_ledger_id_fmt, e.id));
                typeBadge.setBackgroundResource(isBill ? R.drawable.bg_badge_gold : R.drawable.bg_badge_navy);
                typeBadge.setTextColor(ContextCompat.getColor(requireContext(),
                        isBill ? R.color.jewells_on_gold_container : R.color.jewells_on_navy_container));

                dateTv.setText(formatTimelineDate(e.date));
                amountTv.setText(privacyMode ? "₹ ••••" : currencyFormat.format(e.amount));
                amountTv.setTextColor(ContextCompat.getColor(requireContext(),
                        e.amount < 0 ? R.color.status_success : R.color.jewells_navy_light));

                detailsTv.setText(privacyMode
                        ? getString(R.string.cust_timeline_details_masked)
                        : getString(R.string.cust_timeline_details_fmt,
                                currencyFormat.format(e.paid), currencyFormat.format(e.balance)));

                if (e.note != null && !e.note.trim().isEmpty()) {
                    noteTv.setVisibility(View.VISIBLE);
                    noteTv.setText(getString(R.string.cust_note_fmt, e.note.trim()));
                } else {
                    noteTv.setVisibility(View.GONE);
                }
            }

            @Override
            public int getItemCount() {
                return entries.size();
            }
        };
        rv.setAdapter(timelineAdapter);

        databaseSystem.databaseExecutor.execute(() -> {
            ArrayList<TimelineEntry> loaded = new ArrayList<>();
            try (Cursor cursor = dbHelper.fetchAllTransactionsForCustomer(model.id)) {
                if (cursor != null) {
                    while (cursor.moveToNext()) {
                        loaded.add(new TimelineEntry(
                                cursor.getString(0),
                                cursor.getInt(1),
                                cursor.getString(2),
                                cursor.getDouble(3),
                                cursor.getDouble(4),
                                cursor.getDouble(5),
                                cursor.getString(6)
                        ));
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Error loading timeline", e);
            }

            mainHandler.post(() -> {
                if (!isAdded() || getContext() == null || !dialog.isShowing()) return;
                entries.clear();
                entries.addAll(loaded);
                timelineAdapter.notifyDataSetChanged();
                if (entries.isEmpty()) {
                    rv.setVisibility(View.GONE);
                    emptyTv.setVisibility(View.VISIBLE);
                } else {
                    rv.setVisibility(View.VISIBLE);
                    emptyTv.setVisibility(View.GONE);
                }
            });
        });

        dialog.show();
    }

    private String formatTimelineDate(String raw) {
        if (raw == null || raw.trim().isEmpty()) return getString(R.string.label_na);
        SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        SimpleDateFormat out = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        try {
            Date d = in.parse(raw);
            if (d != null) return out.format(d);
        } catch (ParseException ignored) {}
        return raw;
    }

    private void showAddCustomerDialog() {
        showAddCustomerDialog(null);
    }

    private void showAddCustomerDialog(@Nullable String prefillPhone) {
        final Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.add_customer_dialog);
        UiAnimationHelper.applyDialogAnimations(dialog);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int width = Math.round(getResources().getDisplayMetrics().widthPixels * 0.92f);
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView titleTextView = dialog.findViewById(R.id.dialog_title);
        EditText editName = dialog.findViewById(R.id.edit_customer_name);
        EditText editPhone = dialog.findViewById(R.id.edit_customer_phone);
        EditText editVillage = dialog.findViewById(R.id.edit_customer_village);
        EditText editDebt = dialog.findViewById(R.id.edit_customer_debt);
        Button saveButton = dialog.findViewById(R.id.save_button);
        MaterialButton scanOcrBtn = dialog.findViewById(R.id.btn_scan_customer_ocr);

        if (titleTextView != null) titleTextView.setText(R.string.cust_add_dialog_title);

        editDebt.setText("0.0");
        editPhone.setEnabled(true);
        editPhone.setFocusableInTouchMode(true);
        editPhone.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface));
        if (prefillPhone != null && !prefillPhone.isEmpty()) {
            editPhone.setText(prefillPhone);
        }

        if (scanOcrBtn != null) {
            scanOcrBtn.setOnClickListener(v -> startCustomerOcrScan(scanResult -> {
                if (!scanResult.name.isEmpty()) editName.setText(scanResult.name);
                if (!scanResult.phone.isEmpty()) editPhone.setText(scanResult.phone);
                if (!scanResult.village.isEmpty()) editVillage.setText(scanResult.village);
            }));
        }

        saveButton.setOnClickListener(v -> {
            String name = editName.getText().toString().trim();
            String phone = editPhone.getText().toString().trim();
            String village = editVillage.getText().toString().trim();
            String debtStr = editDebt.getText().toString().trim();

            if (name.isEmpty() || phone.isEmpty() || village.isEmpty()) {
                Toast.makeText(getContext(), R.string.toast_customer_fields_required, Toast.LENGTH_SHORT).show();
                return;
            }

            try (Cursor existing = dbHelper.getCustomerByPhone(phone)) {
                if (existing != null && existing.getCount() > 0) {
                    Toast.makeText(getContext(), R.string.toast_customer_phone_duplicate, Toast.LENGTH_LONG).show();
                    return;
                }
            }

            double initialDebt = 0.0;
            if (!debtStr.isEmpty()) {
                try {
                    initialDebt = Double.parseDouble(debtStr.replace(",", ""));
                } catch (NumberFormatException e) {
                    Toast.makeText(getContext(), R.string.toast_customer_invalid_debt, Toast.LENGTH_SHORT).show();
                    return;
                }
            }

            long result = dbHelper.insertCustomer(name, phone, village);

            if (result != -1) {
                if (Math.abs(initialDebt) > 0.001) {
                    dbHelper.updateCustomerDebt(result, initialDebt);
                }
                Toast.makeText(getContext(), R.string.toast_customer_saved, Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                loadCustomersFromDB();
            } else {
                Toast.makeText(getContext(), R.string.toast_customer_save_error, Toast.LENGTH_SHORT).show();
            }
        });
        dialog.show();
    }

    public void showEditCustomerDialog(final customer_recycler_model customerToEdit) {
        final Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.add_customer_dialog);
        UiAnimationHelper.applyDialogAnimations(dialog);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int width = Math.round(getResources().getDisplayMetrics().widthPixels * 0.92f);
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView titleTextView = dialog.findViewById(R.id.dialog_title);
        EditText editName = dialog.findViewById(R.id.edit_customer_name);
        EditText editPhone = dialog.findViewById(R.id.edit_customer_phone);
        EditText editVillage = dialog.findViewById(R.id.edit_customer_village);
        EditText editDebt = dialog.findViewById(R.id.edit_customer_debt);
        Button saveButton = dialog.findViewById(R.id.save_button);

        if (titleTextView != null) titleTextView.setText(R.string.cust_edit_dialog_title);

        editName.setText(customerToEdit.name);
        editPhone.setText(customerToEdit.phone);
        editPhone.setEnabled(false);
        editPhone.setFocusable(false);
        editPhone.setTextColor(Color.GRAY);
        editVillage.setText(customerToEdit.village);
        editDebt.setText(String.format(Locale.US, "%.2f", customerToEdit.debt));

        saveButton.setText(R.string.cust_update_btn);
        saveButton.setOnClickListener(v -> {
            String name = editName.getText().toString().trim();
            String village = editVillage.getText().toString().trim();
            String debtStr = editDebt.getText().toString().trim();

            if (name.isEmpty() || village.isEmpty() || debtStr.isEmpty()) {
                Toast.makeText(getContext(), R.string.toast_customer_edit_required, Toast.LENGTH_SHORT).show();
                return;
            }

            double debt;
            try {
                debt = Double.parseDouble(debtStr.replace(",", ""));
            } catch (NumberFormatException e) {
                Toast.makeText(getContext(), R.string.toast_customer_debt_invalid, Toast.LENGTH_SHORT).show();
                return;
            }

            int rowsAffected = dbHelper.updateCustomer(customerToEdit.id, name, village, debt);

            if (rowsAffected > 0) {
                Toast.makeText(getContext(), R.string.toast_customer_updated, Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                loadCustomersFromDB();
            } else {
                Toast.makeText(getContext(), R.string.toast_customer_update_error, Toast.LENGTH_SHORT).show();
            }
        });
        dialog.show();
    }

    private void exportCustomersCsv() {
        if (filteredList.isEmpty()) {
            Toast.makeText(getContext(), R.string.toast_no_customers_export, Toast.LENGTH_SHORT).show();
            return;
        }
        final ArrayList<customer_recycler_model> snapshot = new ArrayList<>(filteredList);
        databaseSystem.databaseExecutor.execute(() -> {
            try {
                StringBuilder sb = new StringBuilder();
                sb.append("Customer ID,Name,Phone,Village,Balance(Debt+/Credit-),Bill IDs\n");
                for (customer_recycler_model c : snapshot) {
                    String billIds = dbHelper.getBillIdsForCustomer(c.id);
                    sb.append(c.id).append(",")
                            .append(csvEscape(c.name)).append(",")
                            .append(csvEscape(c.phone)).append(",")
                            .append(csvEscape(c.village)).append(",")
                            .append(String.format(Locale.US, "%.2f", c.debt)).append(",")
                            .append(csvEscape(billIds)).append("\n");
                }

                String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
                String fileName = "Customers_Report_" + timestamp + ".csv";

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
                            ? getString(R.string.cust_saved_csv_downloads_fmt, snapshot.size(), fileName)
                            : getString(R.string.cust_saved_csv_path_fmt, snapshot.size(), localFile.getAbsolutePath());
                    com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                            .setTitle(R.string.cust_csv_exported)
                            .setMessage(locationMsg)
                            .setPositiveButton(R.string.share_csv, (d, w) -> {
                                Uri shareUri = FileProvider.getUriForFile(requireContext(), "com.example.billgenerator.provider", localFile);
                                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                                shareIntent.setType("text/csv");
                                shareIntent.putExtra(Intent.EXTRA_STREAM, shareUri);
                                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                startActivity(Intent.createChooser(shareIntent, getString(R.string.chooser_share_customers_csv)));
                            })
                            .setNegativeButton(R.string.action_done, null));
                });
            } catch (Exception e) {
                Log.e(TAG, "Error exporting customer CSV", e);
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

    private void generateCustomersPdf() {
        ArrayList<customer_recycler_model> exportList = filteredList.isEmpty() ? customerList : filteredList;
        if (exportList.isEmpty()) {
            Toast.makeText(getContext(), R.string.toast_no_customers_pdf, Toast.LENGTH_SHORT).show();
            return;
        }

        PdfDocument document = new PdfDocument();
        int pageWidth = 842;
        int pageHeight = 595;
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create();
        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas();
        Paint paint = new Paint();
        Paint titlePaint = new Paint();

        int x = 30, y = 50;
        final int lineSpacing = 16;
        final int marginBottom = 40;

        titlePaint.setColor(Color.BLACK);
        titlePaint.setTextSize(18f);
        titlePaint.setFakeBoldText(true);
        canvas.drawText(getString(R.string.cust_pdf_report_title), x, y, titlePaint);
        y += 25;

        paint.setTextSize(9f);
        String date = new SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(new Date());
        canvas.drawText(getString(R.string.pdf_generated_on_fmt, date), x, y, paint);
        y += 30;

        paint.setTextSize(11f); paint.setFakeBoldText(true);
        canvas.drawText(getString(R.string.cust_pdf_col_name), x, y, paint);
        canvas.drawText(getString(R.string.cust_pdf_col_phone), x + 180, y, paint);
        canvas.drawText(getString(R.string.cust_pdf_col_village), x + 310, y, paint);
        canvas.drawText(getString(R.string.cust_pdf_col_debt), x + 480, y, paint);
        canvas.drawText(getString(R.string.cust_pdf_col_bill_ids), x + 600, y, paint);
        y += 20;
        canvas.drawLine(x, y - 8, pageWidth - x, y - 8, paint);
        paint.setFakeBoldText(false); paint.setTextSize(10f);

        for (customer_recycler_model customer : exportList) {
            if (y > pageHeight - marginBottom) {
                document.finishPage(page);
                page = document.startPage(pageInfo);
                canvas = page.getCanvas();
                y = 50;
                paint.setTextSize(11f); paint.setFakeBoldText(true);
                canvas.drawText(getString(R.string.cust_pdf_col_name), x, y, paint); canvas.drawText(getString(R.string.cust_pdf_col_phone), x + 180, y, paint); canvas.drawText(getString(R.string.cust_pdf_col_village), x + 310, y, paint);
                canvas.drawText(getString(R.string.cust_pdf_col_debt), x + 480, y, paint); canvas.drawText(getString(R.string.cust_pdf_col_bill_ids), x + 600, y, paint);
                y += 20; canvas.drawLine(x, y - 8, pageWidth - x, y - 8, paint);
                paint.setFakeBoldText(false); paint.setTextSize(10f);
            }

            String billIds = dbHelper.getBillIdsForCustomer(customer.id);

            String nameToDraw = customer.name.length() > 25 ? customer.name.substring(0, 22) + "..." : customer.name;
            canvas.drawText(nameToDraw, x, y, paint);
            canvas.drawText(customer.phone, x + 180, y, paint);
            String villageToDraw = customer.village.length() > 25 ? customer.village.substring(0, 22) + "..." : customer.village;
            canvas.drawText(villageToDraw, x + 310, y, paint);

            if (customer.debt > 0.001) {
                paint.setColor(Color.RED);
            } else {
                paint.setColor(Color.BLACK);
            }
            canvas.drawText(currencyFormat.format(customer.debt), x + 480, y, paint);
            paint.setColor(Color.BLACK);

            String billIdsToDraw = billIds.isEmpty() ? getString(R.string.label_na) : (billIds.length() > 25 ? billIds.substring(0, 22) + "..." : billIds);
            canvas.drawText(billIdsToDraw, x + 600, y, paint);
            y += lineSpacing;
        }
        document.finishPage(page);

        savePdfDocument(document, "Customer_Report");
    }

    private void savePdfDocument(PdfDocument document, String baseFileName) {
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = baseFileName + "_" + timestamp + ".pdf";

        Uri uri = null;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                uri = requireActivity().getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) { throw new IOException("Failed to create new MediaStore record."); }

                try (OutputStream outputStream = requireActivity().getContentResolver().openOutputStream(uri)) {
                    if (outputStream == null) { throw new IOException("Failed to open output stream for URI: " + uri); }
                    document.writeTo(outputStream);
                }
                Toast.makeText(getContext(), getString(R.string.toast_saved_downloads_fmt, fileName), Toast.LENGTH_LONG).show();
            } else {
                File dir = requireContext().getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                if (dir == null) dir = requireContext().getFilesDir();
                if (!dir.exists() && !dir.mkdirs()) {
                    Log.w(TAG, "Could not create dir: " + dir.getAbsolutePath());
                }
                File outFile = new File(dir, fileName);
                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    document.writeTo(fos);
                }
                Toast.makeText(getContext(), getString(R.string.toast_saved_path_fmt, outFile.getAbsolutePath()), Toast.LENGTH_LONG).show();
            }
        } catch (IOException e) {
            Log.e(TAG, "Error saving PDF", e);
            Toast.makeText(getContext(), getString(R.string.toast_error_saving_pdf_fmt, e.getMessage()), Toast.LENGTH_LONG).show();
            if (uri != null) {
                try { requireActivity().getContentResolver().delete(uri, null, null); } catch (Exception ignored) {}
            }
        } finally {
            document.close();
        }
    }

    private void exportCustomerKhataPdf(customer_recycler_model model) {
        if (!isAdded() || getContext() == null) return;
        Toast.makeText(getContext(), R.string.toast_khata_pdf_generating, Toast.LENGTH_SHORT).show();
        final Context appCtx = requireContext().getApplicationContext();
        databaseSystem.databaseExecutor.execute(() -> {
            try {
                com.example.billgenerator.utils.PdfUtils.KhataPdfResult result =
                        com.example.billgenerator.utils.PdfUtils.generateCustomerKhataPdf(appCtx, model.id);
                mainHandler.post(() -> {
                    if (!isAdded() || getContext() == null) return;
                    String msg = result.savedToDownloads
                            ? getString(R.string.khata_pdf_saved_downloads_fmt, result.fileName)
                            : getString(R.string.khata_pdf_saved_path_fmt, result.shareFile.getAbsolutePath());
                    com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                            .setTitle(R.string.khata_pdf_saved_title)
                            .setMessage(msg)
                            .setPositiveButton(R.string.khata_pdf_share_action, (d, w) -> {
                                Uri shareUri = FileProvider.getUriForFile(requireContext(),
                                        "com.example.billgenerator.provider", result.shareFile);
                                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                                shareIntent.setType("application/pdf");
                                shareIntent.putExtra(Intent.EXTRA_STREAM, shareUri);
                                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                startActivity(Intent.createChooser(shareIntent, getString(R.string.chooser_share_khata_pdf)));
                            })
                            .setNegativeButton(R.string.action_done, null));
                });
            } catch (Exception e) {
                Log.e(TAG, "Error generating Khata PDF", e);
                mainHandler.post(() -> {
                    if (isAdded() && getContext() != null) {
                        Toast.makeText(getContext(), getString(R.string.toast_error_saving_pdf_fmt, e.getMessage()), Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    private void showMergeDuplicatesDialog() {
        if (!isAdded() || getContext() == null || dbHelper == null) return;

        final Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_merge_customers);
        UiAnimationHelper.applyDialogAnimations(dialog);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int width = Math.round(getResources().getDisplayMetrics().widthPixels * 0.94f);
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        View cardPhoneCleanup = dialog.findViewById(R.id.card_phone_cleanup);
        TextView txtPhoneCleanupTitle = dialog.findViewById(R.id.txt_phone_cleanup_title);
        MaterialButton btnCleanPhones = dialog.findViewById(R.id.btn_clean_phones);
        RecyclerView recycler = dialog.findViewById(R.id.merge_groups_recycler);
        View emptyContainer = dialog.findViewById(R.id.merge_empty_container);
        MaterialButton btnClose = dialog.findViewById(R.id.btn_merge_dialog_close);

        List<CustomerDuplicateFinder.DuplicateGroup> currentGroups = new ArrayList<>();
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));

        final Runnable[] refreshHolder = new Runnable[1];

        RecyclerView.Adapter<RecyclerView.ViewHolder> mergeAdapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_duplicate_group, parent, false);
                return new RecyclerView.ViewHolder(row) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                CustomerDuplicateFinder.DuplicateGroup group = currentGroups.get(position);
                TextView reasonBadge = holder.itemView.findViewById(R.id.dup_group_reason_badge);
                RadioGroup radioGroup = holder.itemView.findViewById(R.id.dup_group_radio_group);
                TextView previewTv = holder.itemView.findViewById(R.id.dup_group_merged_preview);
                MaterialButton mergeBtn = holder.itemView.findViewById(R.id.btn_dup_group_merge);

                boolean isPhoneMatch = group.reason == CustomerDuplicateFinder.MatchReason.PHONE_MATCH;
                reasonBadge.setText(isPhoneMatch
                        ? R.string.cust_dup_reason_phone
                        : R.string.cust_dup_reason_name_village);
                reasonBadge.setBackgroundResource(isPhoneMatch ? R.drawable.bg_badge_gold : R.drawable.bg_badge_navy);
                reasonBadge.setTextColor(ContextCompat.getColor(requireContext(),
                        isPhoneMatch ? R.color.jewells_on_gold_container : R.color.jewells_on_navy_container));

                final int[] selectedPrimaryId = new int[]{group.suggestedPrimaryId};
                radioGroup.setOnCheckedChangeListener(null);
                radioGroup.removeAllViews();

                int totalBills = 0;
                double combinedDebt = 0.0;
                int padV = Math.round(6 * getResources().getDisplayMetrics().density);

                for (CustomerDuplicateFinder.CustomerCandidate cand : group.candidates) {
                    totalBills += cand.billCount;
                    combinedDebt += cand.debt;

                    RadioButton rb = new RadioButton(requireContext());
                    rb.setId(View.generateViewId());
                    rb.setTag(cand.id);
                    rb.setPadding(padV / 2, padV, padV / 2, padV);
                    rb.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface));
                    rb.setTextSize(12.5f);

                    String safeName = cand.name == null ? "" : cand.name.trim();
                    String phoneDisp = (cand.phone == null || cand.phone.trim().isEmpty())
                            ? getString(R.string.label_na) : cand.phone.trim();
                    String villageDisp = (cand.village == null || cand.village.trim().isEmpty())
                            ? getString(R.string.label_na) : cand.village.trim();
                    String balDisp = privacyMode ? "₹ ••••" : currencyFormat.format(cand.debt);

                    StringBuilder label = new StringBuilder();
                    label.append("#").append(cand.id).append(" • ").append(safeName).append("\n")
                            .append(getString(R.string.cust_dup_candidate_meta_fmt,
                                    phoneDisp, villageDisp, cand.billCount, balDisp));
                    if (cand.orderCount > 0 || cand.schemeCount > 0) {
                        label.append(" • ").append(getString(R.string.cust_dup_extra_counts_fmt,
                                cand.orderCount, cand.schemeCount));
                    }
                    rb.setText(label.toString());
                    radioGroup.addView(rb);
                    if (cand.id == selectedPrimaryId[0]) {
                        rb.setChecked(true);
                    }
                }

                radioGroup.setOnCheckedChangeListener((rg, checkedId) -> {
                    View checked = rg.findViewById(checkedId);
                    if (checked != null && checked.getTag() instanceof Integer) {
                        selectedPrimaryId[0] = (Integer) checked.getTag();
                    }
                });

                final String combinedBalStr = privacyMode ? "₹ ••••" : currencyFormat.format(combinedDebt);
                previewTv.setText(getString(R.string.cust_dup_merged_preview_fmt, totalBills, combinedBalStr));

                mergeBtn.setOnClickListener(v -> {
                    CustomerDuplicateFinder.CustomerCandidate primary = null;
                    List<Integer> secondaryIds = new ArrayList<>();
                    for (CustomerDuplicateFinder.CustomerCandidate cand : group.candidates) {
                        if (cand.id == selectedPrimaryId[0]) {
                            primary = cand;
                        } else {
                            secondaryIds.add(cand.id);
                        }
                    }
                    if (primary == null || secondaryIds.isEmpty()) return;

                    final CustomerDuplicateFinder.CustomerCandidate chosenPrimary = primary;
                    com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                            .setTitle(R.string.cust_dup_confirm_title)
                            .setMessage(getString(R.string.cust_dup_confirm_msg_fmt,
                                    chosenPrimary.name == null ? "" : chosenPrimary.name,
                                    chosenPrimary.id,
                                    secondaryIds.size(),
                                    combinedBalStr))
                            .setPositiveButton(R.string.cust_dup_confirm_positive, (d, w) -> {
                                mergeBtn.setEnabled(false);
                                databaseSystem.databaseExecutor.execute(() -> {
                                    boolean ok = dbHelper.mergeCustomers(chosenPrimary.id, secondaryIds);
                                    mainHandler.post(() -> {
                                        if (!isAdded() || getContext() == null) return;
                                        mergeBtn.setEnabled(true);
                                        if (ok) {
                                            Toast.makeText(getContext(),
                                                    getString(R.string.toast_cust_merged_success_fmt,
                                                            chosenPrimary.name == null ? "" : chosenPrimary.name),
                                                    Toast.LENGTH_SHORT).show();
                                            loadCustomersFromDB();
                                            if (dialog.isShowing() && refreshHolder[0] != null) {
                                                refreshHolder[0].run();
                                            }
                                        } else {
                                            Toast.makeText(getContext(), R.string.toast_cust_merge_failed, Toast.LENGTH_SHORT).show();
                                        }
                                    });
                                });
                            })
                            .setNegativeButton(R.string.action_cancel, null));
                });
            }

            @Override
            public int getItemCount() {
                return currentGroups.size();
            }
        };
        recycler.setAdapter(mergeAdapter);

        refreshHolder[0] = () -> databaseSystem.databaseExecutor.execute(() -> {
            List<CustomerDuplicateFinder.CustomerCandidate> candidates = dbHelper.fetchCustomerCandidatesForCleanup();
            List<CustomerDuplicateFinder.DuplicateGroup> groups = CustomerDuplicateFinder.findDuplicates(candidates);
            List<CustomerDuplicateFinder.PhoneCleanupItem> messyPhones = CustomerDuplicateFinder.findMessyPhones(candidates);

            mainHandler.post(() -> {
                if (!isAdded() || getContext() == null || !dialog.isShowing()) return;

                if (messyPhones.isEmpty()) {
                    cardPhoneCleanup.setVisibility(View.GONE);
                } else {
                    cardPhoneCleanup.setVisibility(View.VISIBLE);
                    txtPhoneCleanupTitle.setText(getString(R.string.cust_phone_cleanup_title_fmt, messyPhones.size()));
                }

                currentGroups.clear();
                currentGroups.addAll(groups);
                mergeAdapter.notifyDataSetChanged();
                updateDuplicateBanner(currentGroups.size());

                if (currentGroups.isEmpty()) {
                    recycler.setVisibility(View.GONE);
                    emptyContainer.setVisibility(View.VISIBLE);
                } else {
                    recycler.setVisibility(View.VISIBLE);
                    emptyContainer.setVisibility(View.GONE);
                }
            });
        });

        btnCleanPhones.setOnClickListener(v -> {
            btnCleanPhones.setEnabled(false);
            databaseSystem.databaseExecutor.execute(() -> {
                int cleaned = dbHelper.normalizeSafeCustomerPhones();
                mainHandler.post(() -> {
                    if (!isAdded() || getContext() == null) return;
                    btnCleanPhones.setEnabled(true);
                    if (cleaned > 0) {
                        Toast.makeText(getContext(), getString(R.string.toast_phones_cleaned_fmt, cleaned), Toast.LENGTH_SHORT).show();
                        loadCustomersFromDB();
                    } else {
                        Toast.makeText(getContext(), R.string.toast_no_phones_to_clean, Toast.LENGTH_SHORT).show();
                    }
                    if (dialog.isShowing() && refreshHolder[0] != null) {
                        refreshHolder[0].run();
                    }
                });
            });
        });

        btnClose.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
        refreshHolder[0].run();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (dbHelper != null) {
            loadCustomersFromDB();
        }
        checkClipboardPhoneBanner();
    }
}
