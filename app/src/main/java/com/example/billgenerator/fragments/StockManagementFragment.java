package com.example.billgenerator.fragments;

import android.Manifest;
import android.app.Dialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;
import android.media.AudioManager;
import android.media.ToneGenerator;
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
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.LayoutRes;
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

import com.example.billgenerator.R;
import com.example.billgenerator.adapters.item_recycler_adapter_stocks;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.databinding.FragmentStockManagementBinding;
import com.example.billgenerator.models.item_recycler_model_stocks;
import com.example.billgenerator.ui.UiAnimationHelper;
import com.example.billgenerator.utils.BarcodeUtils;
import com.example.billgenerator.utils.QrCodeGenerator;
import com.example.billgenerator.utils.StockAuditSession;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class StockManagementFragment extends Fragment {

    private FragmentStockManagementBinding binding;
    private item_recycler_adapter_stocks adapter;
    private final ArrayList<item_recycler_model_stocks> itemList = new ArrayList<>();
    private final ArrayList<item_recycler_model_stocks> filteredItemList = new ArrayList<>();
    private databaseSystem dbHelper;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private String queryFilter = "";
    private int statusFilter = 0; // 0=all, 1=available, 2=sold
    private int typeFilter = 0; // 0=all, 1=gold, 2=silver, 3=other
    private int weightFilter = 0; // 0=all, 1=<5g, 2=5-20g, 3=>20g
    private int sortOption = 0; // 0=Default, 1=Weight High->Low, 2=Weight Low->High, 3=Name A->Z
    private GmsBarcodeScanner scanner;
    private ToneGenerator auditBeepGenerator;
    private SearchView activeSearchView;
    private static final String TAG = "StockManagementFragment";

    private String[] getTypeOptions() {
        return new String[]{
                getString(R.string.stock_type_all),
                getString(R.string.stock_metal_gold),
                getString(R.string.stock_metal_silver),
                getString(R.string.bill_gen_metal_other)
        };
    }

    private String[] getWeightOptions() {
        return new String[]{
                getString(R.string.stock_weight_all),
                getString(R.string.stock_weight_light),
                getString(R.string.stock_weight_medium),
                getString(R.string.stock_weight_heavy)
        };
    }

    private String[] getSortOptions() {
        return new String[]{
                getString(R.string.stock_sort_default),
                getString(R.string.stock_sort_wt_desc),
                getString(R.string.stock_sort_wt_asc),
                getString(R.string.stock_sort_name_az)
        };
    }

    private String getLocalizedMetalType(String rawType) {
        if (rawType == null) return getString(R.string.bill_gen_metal_gold);
        if ("Gold".equalsIgnoreCase(rawType.trim())) return getString(R.string.bill_gen_metal_gold);
        if ("Silver".equalsIgnoreCase(rawType.trim())) return getString(R.string.bill_gen_metal_silver);
        if ("Other".equalsIgnoreCase(rawType.trim())) return getString(R.string.bill_gen_metal_other);
        return rawType;
    }

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    Toast.makeText(getContext(), R.string.toast_camera_ready, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(getContext(), R.string.toast_camera_perm_required, Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        GmsBarcodeScannerOptions options = new GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE, Barcode.FORMAT_CODE_128, Barcode.FORMAT_EAN_13, Barcode.FORMAT_UPC_A)
                .enableAutoZoom()
                .build();
        scanner = GmsBarcodeScanning.getClient(requireContext(), options);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentStockManagementBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
        if (auditBeepGenerator != null) {
            auditBeepGenerator.release();
            auditBeepGenerator = null;
        }
        activeSearchView = null;
        binding = null;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.maintain_menu, menu);

                MenuItem searchItem = menu.findItem(R.id.action_search);
                activeSearchView = (SearchView) searchItem.getActionView();
                if (activeSearchView != null) {
                    activeSearchView.setQueryHint(getString(R.string.stock_search_long_hint));
                    if (!queryFilter.isEmpty()) {
                        activeSearchView.setQuery(queryFilter, false);
                    }
                    activeSearchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                        @Override public boolean onQueryTextSubmit(String query) {
                            filter(query);
                            return false;
                        }
                        @Override public boolean onQueryTextChange(String newText) {
                            filter(newText);
                            return true;
                        }
                    });
                }
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                int id = menuItem.getItemId();
                if (id == R.id.action_generate_pdf) {
                    generateStockPdf();
                    return true;
                } else if (id == R.id.action_stock_audit) {
                    showStockAuditDialog();
                    return true;
                } else if (id == R.id.action_export_tag_sheet) {
                    generateTagSheetPdf();
                    return true;
                } else if (id == R.id.action_export_csv) {
                    exportStockCsv();
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        dbHelper = databaseSystem.getInstance(requireContext());

        setupRecyclerView();
        setupStockFilters();
        UiAnimationHelper.configureEmptyState(
                binding.stockEmptyState.getRoot(),
                R.drawable.ic_empty_inventory,
                getString(R.string.stock_empty_title),
                getString(R.string.stock_empty_msg),
                getString(R.string.stock_add_item),
                () -> showAddItemDialog(null)
        );
        loadItemsFromDB();

        binding.fabAddStockItem.setOnClickListener(v -> showAddItemDialog(null));
        binding.stockScanSearchBtn.setOnClickListener(v -> scanBarcodeForSearch());
        binding.stockAuditBtn.setOnClickListener(v -> showStockAuditDialog());
    }

    private void setupRecyclerView() {
        adapter = new item_recycler_adapter_stocks(requireContext(), filteredItemList, this);

        boolean isTablet = getResources().getConfiguration().smallestScreenWidthDp >= 600;
        if (isTablet) {
            binding.stockItemRecyclerView.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(getContext(), 2));
        } else {
            binding.stockItemRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        }

        binding.stockItemRecyclerView.setAdapter(adapter);
        UiAnimationHelper.setupRecyclerViewAnimations(binding.stockItemRecyclerView);
        UiAnimationHelper.attachFabScrollBehavior(binding.stockItemRecyclerView, binding.fabAddStockItem);
    }

    public void onStockDataMutated() {
        if (isAdded() && dbHelper != null) {
            loadItemsFromDB();
        }
    }

    private void loadItemsFromDB() {
        databaseSystem.databaseExecutor.execute(() -> {
            Cursor cursor = dbHelper.fetchItems();
            ArrayList<item_recycler_model_stocks> loadedItems = new ArrayList<>();
            if (cursor != null) {
                int idCol = cursor.getColumnIndexOrThrow("id");
                int nameCol = cursor.getColumnIndexOrThrow("name");
                int weightCol = cursor.getColumnIndexOrThrow("weight");
                int typeCol = cursor.getColumnIndexOrThrow("type");
                int barcodeCol = cursor.getColumnIndexOrThrow("barcode");
                int soldCol = cursor.getColumnIndexOrThrow("is_sold");

                while (cursor.moveToNext()) {
                    loadedItems.add(new item_recycler_model_stocks(
                            cursor.getInt(idCol),
                            cursor.getString(nameCol),
                            cursor.getDouble(weightCol),
                            cursor.getString(typeCol),
                            BarcodeUtils.normalize(cursor.getString(barcodeCol)),
                            cursor.getInt(soldCol) == 1
                    ));
                }
                cursor.close();
            }

            mainHandler.post(() -> {
                if (binding != null) {
                    itemList.clear();
                    itemList.addAll(loadedItems);
                    filter(queryFilter);
                    refreshStockSummary();
                }
            });
        });
    }

    private void filter(String text) {
        if (binding == null) return;
        ArrayList<item_recycler_model_stocks> newFilteredList = new ArrayList<>();
        queryFilter = text == null ? "" : text;
        String searchText = BarcodeUtils.canonicalKey(queryFilter);

        double filteredWeightSum = 0.0;
        for (item_recycler_model_stocks item : itemList) {
            String itemType = item.getType() == null ? "" : item.getType().toLowerCase(Locale.ROOT);
            String itemBarcode = BarcodeUtils.canonicalKey(item.getBarcode());
            String itemName = item.getName() == null ? "" : item.getName().toLowerCase(Locale.ROOT);
            double weight = item.getWeight();

            boolean matchesStatus = statusFilter == 0
                    || (statusFilter == 1 && !item.isSold())
                    || (statusFilter == 2 && item.isSold());

            boolean matchesType = typeFilter == 0
                    || (typeFilter == 1 && itemType.contains("gold"))
                    || (typeFilter == 2 && itemType.contains("silver"))
                    || (typeFilter == 3 && !itemType.contains("gold") && !itemType.contains("silver"));

            boolean matchesWeight = weightFilter == 0
                    || (weightFilter == 1 && weight < 5.0)
                    || (weightFilter == 2 && weight >= 5.0 && weight <= 20.0)
                    || (weightFilter == 3 && weight > 20.0);

            boolean matchesSearch = searchText.isEmpty()
                    || itemName.contains(searchText)
                    || itemType.contains(searchText)
                    || itemBarcode.contains(searchText);

            if (matchesStatus && matchesType && matchesWeight && matchesSearch) {
                newFilteredList.add(item);
                filteredWeightSum += weight;
            }
        }

        applySort(newFilteredList);

        filteredItemList.clear();
        filteredItemList.addAll(newFilteredList);

        if (adapter != null) {
            adapter.notifyDataSetChanged();
            binding.stockItemRecyclerView.scheduleLayoutAnimation();
        }
        binding.stockFilteredSummary.setText(filteredItemList.size() == 1
                ? getString(R.string.stock_showing_one_fmt, 1, filteredWeightSum)
                : getString(R.string.stock_showing_fmt, filteredItemList.size(), filteredWeightSum));

        UiAnimationHelper.setVisible(binding.stockEmptyState.getRoot(), filteredItemList.isEmpty());
    }

    private void applySort(ArrayList<item_recycler_model_stocks> list) {
        switch (sortOption) {
            case 1: // Weight High -> Low
                Collections.sort(list, (a, b) -> Double.compare(b.getWeight(), a.getWeight()));
                break;
            case 2: // Weight Low -> High
                Collections.sort(list, Comparator.comparingDouble(item_recycler_model_stocks::getWeight));
                break;
            case 3: // Name A -> Z
                Collections.sort(list, (a, b) -> {
                    String na = a.getName() == null ? "" : a.getName();
                    String nb = b.getName() == null ? "" : b.getName();
                    return na.compareToIgnoreCase(nb);
                });
                break;
            case 0:
            default:
                // Keep DB order (Available first, newest ID first)
                break;
        }
    }

    private void setupStockFilters() {
        binding.stockStatusChipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds == null || checkedIds.isEmpty()) {
                statusFilter = 0;
            } else {
                int id = checkedIds.get(0);
                if (id == R.id.chip_stock_available) {
                    statusFilter = 1;
                } else if (id == R.id.chip_stock_sold) {
                    statusFilter = 2;
                } else {
                    statusFilter = 0;
                }
            }
            filter(queryFilter);
        });

        String[] typeOpts = getTypeOptions();
        binding.chipStockMetal.setText(typeOpts[typeFilter] + " ▾");
        binding.chipStockMetal.setOnClickListener(v -> {
            String[] currentTypeOpts = getTypeOptions();
            android.widget.PopupMenu popup = new android.widget.PopupMenu(requireContext(), v);
            for (int i = 0; i < currentTypeOpts.length; i++) {
                popup.getMenu().add(0, i, i, currentTypeOpts[i]);
            }
            popup.setOnMenuItemClickListener(item -> {
                typeFilter = item.getItemId();
                binding.chipStockMetal.setText(currentTypeOpts[typeFilter] + " ▾");
                filter(queryFilter);
                return true;
            });
            popup.show();
        });

        String[] weightOpts = getWeightOptions();
        binding.chipStockWeight.setText(weightOpts[weightFilter] + " ▾");
        binding.chipStockWeight.setOnClickListener(v -> {
            String[] currentWeightOpts = getWeightOptions();
            android.widget.PopupMenu popup = new android.widget.PopupMenu(requireContext(), v);
            for (int i = 0; i < currentWeightOpts.length; i++) {
                popup.getMenu().add(0, i, i, currentWeightOpts[i]);
            }
            popup.setOnMenuItemClickListener(item -> {
                weightFilter = item.getItemId();
                binding.chipStockWeight.setText(currentWeightOpts[weightFilter] + " ▾");
                filter(queryFilter);
                return true;
            });
            popup.show();
        });

        String[] sortOpts = getSortOptions();
        binding.chipStockSort.setText(sortOpts[sortOption] + " ▾");
        binding.chipStockSort.setOnClickListener(v -> {
            String[] currentSortOpts = getSortOptions();
            android.widget.PopupMenu popup = new android.widget.PopupMenu(requireContext(), v);
            for (int i = 0; i < currentSortOpts.length; i++) {
                popup.getMenu().add(0, i, i, currentSortOpts[i]);
            }
            popup.setOnMenuItemClickListener(item -> {
                sortOption = item.getItemId();
                binding.chipStockSort.setText(currentSortOpts[sortOption] + " ▾");
                filter(queryFilter);
                return true;
            });
            popup.show();
        });
    }

    private void refreshStockSummary() {
        int total = itemList.size();
        int sold = 0;
        double availableGoldGrams = 0.0;
        double availableSilverGrams = 0.0;

        for (item_recycler_model_stocks item : itemList) {
            if (item.isSold()) {
                sold++;
            } else {
                String t = item.getType() == null ? "" : item.getType().toLowerCase(Locale.getDefault());
                if (t.contains("gold")) {
                    availableGoldGrams += item.getWeight();
                } else if (t.contains("silver")) {
                    availableSilverGrams += item.getWeight();
                }
            }
        }
        int available = total - sold;

        binding.stockTotalCount.setText(String.valueOf(total));
        binding.stockAvailableCount.setText(String.valueOf(available));
        binding.stockSoldCount.setText(String.valueOf(sold));
        binding.stockGoldWeight.setText(getString(R.string.stock_gold_in_stock_fmt, availableGoldGrams));
        binding.stockSilverWeight.setText(getString(R.string.stock_silver_in_stock_fmt, availableSilverGrams));
    }

    private void scanBarcodeForSearch() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
            return;
        }
        if (scanner == null) return;

        scanner.startScan()
                .addOnSuccessListener(barcode -> {
                    if (!isAdded() || getContext() == null) return;
                    String trimmed = BarcodeUtils.normalize(barcode.getRawValue());
                    if (trimmed == null) return;

                    item_recycler_model_stocks exactMatch = null;
                    for (item_recycler_model_stocks item : itemList) {
                        if (BarcodeUtils.matches(item.getBarcode(), trimmed)) {
                            exactMatch = item;
                            break;
                        }
                    }
                    if (exactMatch == null) {
                        int tagId = BarcodeUtils.parseTagItemId(trimmed);
                        if (tagId > 0) {
                            for (item_recycler_model_stocks item : itemList) {
                                if (item.getId() == tagId) {
                                    exactMatch = item;
                                    break;
                                }
                            }
                        }
                    }

                    if (exactMatch != null) {
                        if (activeSearchView != null) {
                            activeSearchView.setIconified(false);
                            activeSearchView.setQuery(trimmed, false);
                        }
                        filter(trimmed);
                        showEditItemDialog(exactMatch);
                    } else {
                        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                                .setTitle(R.string.stock_barcode_not_found_title)
                                .setMessage(getString(R.string.stock_barcode_not_found_msg, trimmed))
                                .setPositiveButton(R.string.stock_add_item, (d, w) -> showAddItemDialog(trimmed))
                                .setNegativeButton(R.string.action_cancel, null));
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Barcode search scan failed", e);
                    Toast.makeText(getContext(), R.string.toast_scan_cancelled, Toast.LENGTH_SHORT).show();
                });
    }

    private BottomSheetDialog createBottomSheetDialog(@LayoutRes int layoutResId) {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        dialog.setContentView(layoutResId);
        com.example.billgenerator.security.ScreenSecurityHelper.secureDialog(requireContext(), dialog);
        dialog.setOnShowListener(d -> {
            View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                sheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(sheet);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });
        return dialog;
    }

    public void showEditItemDialog(item_recycler_model_stocks item) {
        final BottomSheetDialog dialog = createBottomSheetDialog(R.layout.add_item_dialog);

        final TextView title = dialog.findViewById(R.id.dialog_title);
        final EditText editName = dialog.findViewById(R.id.edit_item_name);
        final EditText editWeight = dialog.findViewById(R.id.edit_item_weight);
        final EditText editBarcode = dialog.findViewById(R.id.edit_item_barcode);
        final TextInputLayout barcodeLayout = dialog.findViewById(R.id.layout_item_barcode);
        final RadioGroup typeGroup = dialog.findViewById(R.id.radio_group_type);
        Button saveButton = dialog.findViewById(R.id.save_item_button);

        if (title != null) title.setText(R.string.stock_edit_dialog_title);
        editName.setText(item.getName());
        editWeight.setText(String.valueOf(item.getWeight()));
        editBarcode.setText(item.getBarcode());
        if ("Gold".equalsIgnoreCase(item.getType())) {
            typeGroup.check(R.id.radio_gold);
        } else {
            typeGroup.check(R.id.radio_silver);
        }

        if (barcodeLayout != null) {
            barcodeLayout.setEndIconOnClickListener(v -> {
                if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
                    return;
                }
                if (scanner != null) {
                    scanner.startScan()
                            .addOnSuccessListener(barcode -> {
                                String normalized = BarcodeUtils.normalize(barcode.getRawValue());
                                if (editBarcode != null && normalized != null) editBarcode.setText(normalized);
                            })
                            .addOnFailureListener(e -> {
                                Log.e(TAG, "Barcode scanning failed", e);
                                int errorCode = -1;
                                if (e instanceof com.google.android.gms.common.api.ApiException) {
                                    errorCode = ((com.google.android.gms.common.api.ApiException) e).getStatusCode();
                                }
                                Toast.makeText(getContext(), getString(R.string.toast_scanner_failed_fmt, errorCode), Toast.LENGTH_SHORT).show();
                            });
                }
            });
        }

        saveButton.setText(R.string.stock_update_item_btn);
        saveButton.setOnClickListener(v -> {
            String name = editName.getText().toString().trim();
            String weightStr = editWeight.getText().toString().trim();
            String barcode = BarcodeUtils.normalize(editBarcode.getText().toString());
            if (name.isEmpty() || weightStr.isEmpty()) {
                Toast.makeText(getContext(), R.string.toast_fill_all_fields, Toast.LENGTH_SHORT).show();
                return;
            }

            try {
                double weight = Double.parseDouble(weightStr.replace(",", ""));
                if (weight <= 0) {
                    Toast.makeText(getContext(), R.string.toast_weight_positive, Toast.LENGTH_SHORT).show();
                    return;
                }
                int selectedTypeId = typeGroup.getCheckedRadioButtonId();
                if (selectedTypeId == -1) {
                    Toast.makeText(getContext(), R.string.toast_select_metal_type, Toast.LENGTH_SHORT).show();
                    return;
                }
                String type = (selectedTypeId == R.id.radio_gold) ? "Gold" : "Silver";

                checkDuplicateBarcodeAndSave(barcode, item.getId(), () -> {
                    databaseSystem.databaseExecutor.execute(() -> {
                        dbHelper.updateItem(item.getId(), name, weight, type, barcode);
                        GenerateBillFragment.invalidateStockCache();

                        mainHandler.post(() -> {
                            if (!isAdded()) return;
                            Toast.makeText(getContext(), R.string.toast_item_updated, Toast.LENGTH_SHORT).show();
                            dialog.dismiss();
                            loadItemsFromDB();
                        });
                    });
                });
            } catch (NumberFormatException e) {
                Toast.makeText(getContext(), R.string.toast_invalid_weight_format, Toast.LENGTH_SHORT).show();
            }
        });

        dialog.show();
    }

    private void showAddItemDialog(@Nullable String prefillBarcode) {
        final BottomSheetDialog dialog = createBottomSheetDialog(R.layout.add_item_dialog);

        final TextView title = dialog.findViewById(R.id.dialog_title);
        final EditText editName = dialog.findViewById(R.id.edit_item_name);
        final EditText editWeight = dialog.findViewById(R.id.edit_item_weight);
        final EditText editBarcode = dialog.findViewById(R.id.edit_item_barcode);
        final TextInputLayout barcodeLayout = dialog.findViewById(R.id.layout_item_barcode);
        final RadioGroup typeGroup = dialog.findViewById(R.id.radio_group_type);
        Button saveButton = dialog.findViewById(R.id.save_item_button);

        if (title != null) title.setText(R.string.stock_add_dialog_title);
        if (prefillBarcode != null && editBarcode != null) {
            editBarcode.setText(prefillBarcode);
        }

        if (barcodeLayout != null) {
            barcodeLayout.setEndIconOnClickListener(v -> {
                if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
                    return;
                }
                if (scanner != null) {
                    scanner.startScan()
                            .addOnSuccessListener(barcode -> {
                                String normalized = BarcodeUtils.normalize(barcode.getRawValue());
                                if (editBarcode != null && normalized != null) editBarcode.setText(normalized);
                            })
                            .addOnFailureListener(e -> {
                                Log.e(TAG, "Barcode scanning failed", e);
                                int errorCode = -1;
                                if (e instanceof com.google.android.gms.common.api.ApiException) {
                                    errorCode = ((com.google.android.gms.common.api.ApiException) e).getStatusCode();
                                }
                                Toast.makeText(getContext(), getString(R.string.toast_scanner_failed_fmt, errorCode), Toast.LENGTH_SHORT).show();
                            });
                }
            });
        }

        saveButton.setOnClickListener(v -> {
            String name = editName.getText() != null ? editName.getText().toString().trim() : "";
            String weightStr = editWeight.getText() != null ? editWeight.getText().toString().trim() : "";
            String barcode = editBarcode != null && editBarcode.getText() != null
                    ? BarcodeUtils.normalize(editBarcode.getText().toString())
                    : null;
            if (name.isEmpty() || weightStr.isEmpty()) {
                Toast.makeText(getContext(), R.string.toast_fill_all_fields, Toast.LENGTH_SHORT).show();
                return;
            }

            try {
                double weight = Double.parseDouble(weightStr.replace(",", ""));
                if (weight <= 0) {
                    Toast.makeText(getContext(), R.string.toast_weight_positive, Toast.LENGTH_SHORT).show();
                    return;
                }
                int selectedTypeId = typeGroup.getCheckedRadioButtonId();
                if (selectedTypeId == -1) {
                    Toast.makeText(getContext(), R.string.toast_select_metal_type, Toast.LENGTH_SHORT).show();
                    return;
                }
                String type = (selectedTypeId == R.id.radio_gold) ? "Gold" : "Silver";

                checkDuplicateBarcodeAndSave(barcode, -1, () -> {
                    databaseSystem.databaseExecutor.execute(() -> {
                        dbHelper.insertItem(name, weight, type, barcode, false);
                        GenerateBillFragment.invalidateStockCache();

                        mainHandler.post(() -> {
                            if (!isAdded()) return;
                            Toast.makeText(getContext(), R.string.toast_item_saved, Toast.LENGTH_SHORT).show();
                            dialog.dismiss();
                            loadItemsFromDB();
                        });
                    });
                });
            } catch (NumberFormatException e) {
                Toast.makeText(getContext(), R.string.toast_invalid_weight_format, Toast.LENGTH_SHORT).show();
            }
        });

        dialog.show();
    }

    private void checkDuplicateBarcodeAndSave(@Nullable String barcode, int excludeItemId, Runnable onSave) {
        if (barcode == null) {
            onSave.run();
            return;
        }
        databaseSystem.databaseExecutor.execute(() -> {
            com.example.billgenerator.models.Item conflict = dbHelper.findConflictingAvailableItemByBarcode(barcode, excludeItemId);
            mainHandler.post(() -> {
                if (!isAdded() || getContext() == null) return;
                if (conflict == null) {
                    onSave.run();
                } else {
                    com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(
                            new AlertDialog.Builder(requireContext())
                                    .setTitle(R.string.stock_duplicate_barcode_title)
                                    .setMessage(getString(R.string.stock_duplicate_barcode_msg_fmt,
                                            barcode, conflict.getName(), conflict.getId()))
                                    .setNegativeButton(R.string.stock_duplicate_barcode_change, null)
                                    .setPositiveButton(R.string.stock_duplicate_barcode_save_anyway, (d, w) -> onSave.run())
                    );
                }
            });
        });
    }

    private void exportStockCsv() {
        if (filteredItemList.isEmpty()) {
            Toast.makeText(getContext(), R.string.toast_no_stock_export, Toast.LENGTH_SHORT).show();
            return;
        }
        final ArrayList<item_recycler_model_stocks> snapshot = new ArrayList<>(filteredItemList);
        databaseSystem.databaseExecutor.execute(() -> {
            try {
                StringBuilder sb = new StringBuilder();
                sb.append("ID,Name,Type,Weight(g),Barcode,Status\n");
                for (item_recycler_model_stocks item : snapshot) {
                    sb.append(item.getId()).append(",")
                            .append(csvEscape(item.getName())).append(",")
                            .append(csvEscape(item.getType())).append(",")
                            .append(String.format(Locale.US, "%.3f", item.getWeight())).append(",")
                            .append(csvEscape(item.getBarcode())).append(",")
                            .append(item.isSold() ? "Sold" : "Available").append("\n");
                }

                String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
                String fileName = "Stock_Report_" + timestamp + ".csv";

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
                            ? getString(R.string.stock_saved_csv_downloads_fmt, snapshot.size(), fileName)
                            : getString(R.string.stock_saved_csv_path_fmt, snapshot.size(), localFile.getAbsolutePath());
                    com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                            .setTitle(R.string.stock_csv_exported)
                            .setMessage(locationMsg)
                            .setPositiveButton(R.string.share_csv, (d, w) -> {
                                Uri shareUri = FileProvider.getUriForFile(requireContext(), "com.example.billgenerator.provider", localFile);
                                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                                shareIntent.setType("text/csv");
                                shareIntent.putExtra(Intent.EXTRA_STREAM, shareUri);
                                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                startActivity(Intent.createChooser(shareIntent, getString(R.string.chooser_share_stock_csv)));
                            })
                            .setNegativeButton(R.string.action_done, null));
                });
            } catch (Exception e) {
                Log.e(TAG, "Error exporting stock CSV", e);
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

    private void generateStockPdf() {
        if (filteredItemList.isEmpty()) {
            Toast.makeText(getContext(), R.string.toast_no_stock_pdf, Toast.LENGTH_SHORT).show();
            return;
        }

        PdfDocument document = new PdfDocument();
        int pageWidth = 595;
        int pageHeight = 842;
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create();
        PdfDocument.Page page = document.startPage(pageInfo);
        Canvas canvas = page.getCanvas();
        Paint paint = new Paint();
        Paint titlePaint = new Paint();

        int x = 30, y = 50;
        final int lineSpacing = 16;
        final int marginBottom = 50;

        titlePaint.setColor(Color.BLACK);
        titlePaint.setTextSize(18f);
        titlePaint.setFakeBoldText(true);
        canvas.drawText(getString(R.string.stock_pdf_report_title), x, y, titlePaint);
        y += 22;

        paint.setTextSize(9f);
        String date = new SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(new Date());
        canvas.drawText(getString(R.string.stock_pdf_generated_fmt, date, filteredItemList.size()), x, y, paint);
        y += 26;

        drawStockPdfHeader(canvas, paint, x, y, pageWidth);
        y += 20;

        double totalGoldW = 0, totalSilverW = 0;
        for (item_recycler_model_stocks item : filteredItemList) {
            if (y > pageHeight - marginBottom) {
                document.finishPage(page);
                page = document.startPage(pageInfo);
                canvas = page.getCanvas();
                y = 50;
                drawStockPdfHeader(canvas, paint, x, y, pageWidth);
                y += 20;
            }

            if (item.getType() != null && item.getType().toLowerCase(Locale.getDefault()).contains("gold")) {
                totalGoldW += item.getWeight();
            } else if (item.getType() != null && item.getType().toLowerCase(Locale.getDefault()).contains("silver")) {
                totalSilverW += item.getWeight();
            }

            canvas.drawText(String.valueOf(item.getId()), x, y, paint);
            String nameToDraw = item.getName().length() > 26 ? item.getName().substring(0, 23) + "..." : item.getName();
            canvas.drawText(nameToDraw, x + 36, y, paint);
            canvas.drawText(String.format(Locale.getDefault(), "%.3f", item.getWeight()), x + 215, y, paint);
            canvas.drawText(getLocalizedMetalType(item.getType()), x + 285, y, paint);
            String bc = item.getBarcode() == null ? "-" : (item.getBarcode().length() > 14 ? item.getBarcode().substring(0, 14) : item.getBarcode());
            canvas.drawText(bc, x + 355, y, paint);
            canvas.drawText(getString(item.isSold() ? R.string.stock_filter_sold : R.string.stock_filter_available), x + 470, y, paint);
            y += lineSpacing;
        }

        y += 10;
        if (y > pageHeight - marginBottom) {
            document.finishPage(page);
            page = document.startPage(pageInfo);
            canvas = page.getCanvas();
            y = 50;
        }
        paint.setFakeBoldText(true);
        canvas.drawLine(x, y - 6, pageWidth - x, y - 6, paint);
        y += 10;
        canvas.drawText(getString(R.string.stock_pdf_totals_fmt, totalGoldW, totalSilverW), x, y, paint);

        document.finishPage(page);
        savePdfDocument(document, "Stock_Report");
    }

    private void generateTagSheetPdf() {
        ArrayList<item_recycler_model_stocks> availableItems = new ArrayList<>();
        for (item_recycler_model_stocks item : filteredItemList) {
            if (!item.isSold()) {
                availableItems.add(item);
            }
        }
        if (availableItems.isEmpty()) {
            Toast.makeText(getContext(), R.string.toast_no_unsold_tags, Toast.LENGTH_SHORT).show();
            return;
        }

        String shopName = requireContext()
                .getSharedPreferences("app_settings_prefs", android.content.Context.MODE_PRIVATE)
                .getString("shop_name", "JEWELLS");
        if (shopName == null || shopName.trim().isEmpty()) shopName = "JEWELLS";
        String shopHeader = shopName.trim().length() > 18 ? shopName.trim().substring(0, 18) : shopName.trim();

        PdfDocument document = new PdfDocument();
        final int pageWidth = 595;
        final int pageHeight = 842;
        final int marginX = 28;
        final int topStart = 58;
        final int cols = 3;
        final int rows = 8;
        final int colGap = 10;
        final int rowGap = 10;
        final int tagW = (pageWidth - (marginX * 2) - (colGap * (cols - 1))) / cols;
        final int tagH = 84;
        final int tagsPerPage = cols * rows;

        Paint borderPaint = new Paint();
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(0.8f);
        borderPaint.setColor(Color.LTGRAY);

        Paint headerPaint = new Paint();
        headerPaint.setColor(Color.DKGRAY);
        headerPaint.setTextSize(7.5f);
        headerPaint.setFakeBoldText(true);

        Paint titlePaint = new Paint();
        titlePaint.setColor(Color.BLACK);
        titlePaint.setTextSize(10f);
        titlePaint.setFakeBoldText(true);

        Paint weightPaint = new Paint();
        weightPaint.setColor(Color.BLACK);
        weightPaint.setTextSize(12.5f);
        weightPaint.setFakeBoldText(true);

        Paint subPaint = new Paint();
        subPaint.setColor(Color.DKGRAY);
        subPaint.setTextSize(8f);

        Paint qrPaint = new Paint();
        qrPaint.setFilterBitmap(false);
        qrPaint.setAntiAlias(false);

        Paint pageTitlePaint = new Paint();
        pageTitlePaint.setColor(Color.BLACK);
        pageTitlePaint.setTextSize(14f);
        pageTitlePaint.setFakeBoldText(true);

        String dateLabel = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(new Date());
        PdfDocument.Page page = null;
        Canvas canvas = null;

        for (int i = 0; i < availableItems.size(); i++) {
            int posInPage = i % tagsPerPage;
            if (posInPage == 0) {
                if (page != null) {
                    document.finishPage(page);
                }
                int pageNum = (i / tagsPerPage) + 1;
                PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create();
                page = document.startPage(pageInfo);
                canvas = page.getCanvas();
                canvas.drawText(getString(R.string.stock_tag_sheet_title_fmt, availableItems.size(), dateLabel), marginX, 34, pageTitlePaint);
            }

            item_recycler_model_stocks item = availableItems.get(i);
            int col = posInPage % cols;
            int row = posInPage / cols;
            float left = marginX + col * (tagW + colGap);
            float top = topStart + row * (tagH + rowGap);
            float right = left + tagW;
            float bottom = top + tagH;

            canvas.drawRect(left, top, right, bottom, borderPaint);

            // Shop + ID top line
            canvas.drawText(shopHeader, left + 8, top + 14, headerPaint);
            String idLabel = "#" + item.getId() + " • " + getLocalizedMetalType(item.getType());
            float idWidth = headerPaint.measureText(idLabel);
            canvas.drawText(idLabel, right - 8 - idWidth, top + 14, headerPaint);

            // Real scannable QR code on the right side of the tag
            String code = BarcodeUtils.normalize(item.getBarcode());
            if (code == null) {
                code = String.format(Locale.US, "JWL-%05d", item.getId());
            }
            float qrSize = 48f;
            float qrRight = right - 8f;
            float qrLeft = qrRight - qrSize;
            float qrTop = top + 22f;
            RectF qrRect = new RectF(qrLeft, qrTop, qrRight, qrTop + qrSize);
            Bitmap qrBitmap = QrCodeGenerator.generateQrCode(code, 160);
            if (qrBitmap != null) {
                canvas.drawBitmap(qrBitmap, null, qrRect, qrPaint);
                qrBitmap.recycle();
            }

            // Left column text constrained cleanly left of QR code
            float maxLeftTextWidth = qrLeft - left - 14f;
            String name = item.getName() == null ? getString(R.string.stock_tag_item_fallback) : item.getName().trim();
            name = truncateTextToWidth(name, titlePaint, maxLeftTextWidth);
            canvas.drawText(name, left + 8, top + 33, titlePaint);

            // Weight
            String wt = String.format(Locale.getDefault(), "%.3f g", item.getWeight());
            canvas.drawText(wt, left + 8, top + 51, weightPaint);

            // Human-readable barcode/tag code
            String displayCode = truncateTextToWidth(code, subPaint, maxLeftTextWidth);
            canvas.drawText(displayCode, left + 8, bottom - 8, subPaint);
        }

        if (page != null) {
            document.finishPage(page);
        }
        savePdfDocument(document, "Jewellery_Tags");
    }

    private static String truncateTextToWidth(String text, Paint paint, float maxWidth) {
        if (text == null || maxWidth <= 0f) return "";
        if (paint.measureText(text) <= maxWidth) return text;
        String ellipsis = "...";
        int end = text.length();
        while (end > 0 && paint.measureText(text, 0, end) + paint.measureText(ellipsis) > maxWidth) {
            end--;
        }
        return end <= 0 ? ellipsis : text.substring(0, end) + ellipsis;
    }

    private void drawStockPdfHeader(Canvas canvas, Paint paint, int x, int y, int pageWidth) {
        paint.setTextSize(10.5f);
        paint.setFakeBoldText(true);
        canvas.drawText(getString(R.string.stock_pdf_col_id), x, y, paint);
        canvas.drawText(getString(R.string.stock_pdf_col_name), x + 36, y, paint);
        canvas.drawText(getString(R.string.stock_pdf_col_weight), x + 215, y, paint);
        canvas.drawText(getString(R.string.stock_pdf_col_type), x + 285, y, paint);
        canvas.drawText(getString(R.string.stock_pdf_col_barcode), x + 355, y, paint);
        canvas.drawText(getString(R.string.stock_pdf_col_status), x + 470, y, paint);
        canvas.drawLine(x, y + 6, pageWidth - x, y + 6, paint);
        paint.setFakeBoldText(false);
        paint.setTextSize(9.5f);
    }

    private void savePdfDocument(PdfDocument document, String baseFileName) {
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = baseFileName + "_" + timestamp + ".pdf";

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);

                Uri uri = requireActivity().getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) {
                    throw new IOException("Failed to create new MediaStore record.");
                }
                try (OutputStream outputStream = requireActivity().getContentResolver().openOutputStream(uri)) {
                    if (outputStream == null) {
                        throw new IOException("Failed to get output stream.");
                    }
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
        } finally {
            document.close();
        }
    }

    private void showStockAuditDialog() {
        final Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_stock_audit);
        UiAnimationHelper.applyDialogAnimations(dialog);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int width = Math.round(getResources().getDisplayMetrics().widthPixels * 0.95f);
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        final TextView progressBadge = dialog.findViewById(R.id.audit_progress_badge);
        final ChipGroup scopeChips = dialog.findViewById(R.id.audit_scope_chips);
        final MaterialCardView cardVerified = dialog.findViewById(R.id.card_audit_verified);
        final MaterialCardView cardMissing = dialog.findViewById(R.id.card_audit_missing);
        final MaterialCardView cardSold = dialog.findViewById(R.id.card_audit_sold);
        final MaterialCardView cardUnknown = dialog.findViewById(R.id.card_audit_unknown);
        final TextView txtVerifiedStat = dialog.findViewById(R.id.txt_audit_verified_stat);
        final TextView txtMissingStat = dialog.findViewById(R.id.txt_audit_missing_stat);
        final TextView txtSoldStat = dialog.findViewById(R.id.txt_audit_sold_stat);
        final TextView txtUnknownStat = dialog.findViewById(R.id.txt_audit_unknown_stat);
        final TextView txtLastScan = dialog.findViewById(R.id.txt_audit_last_scan);
        final MaterialButton btnScan = dialog.findViewById(R.id.btn_audit_scan);
        final MaterialSwitch switchAutoNext = dialog.findViewById(R.id.switch_audit_auto_next);
        final EditText editManualBarcode = dialog.findViewById(R.id.edit_audit_manual_barcode);
        final MaterialButton btnManualCheck = dialog.findViewById(R.id.btn_audit_manual_check);
        final RecyclerView recycler = dialog.findViewById(R.id.audit_recycler_view);
        final TextView txtEmptyBucket = dialog.findViewById(R.id.txt_audit_empty_bucket);
        final MaterialButton btnShare = dialog.findViewById(R.id.btn_audit_share);
        final MaterialButton btnExportCsv = dialog.findViewById(R.id.btn_audit_export_csv);
        final MaterialButton btnClose = dialog.findViewById(R.id.btn_audit_close);

        final StockAuditSession[] sessionHolder = new StockAuditSession[]{
                new StockAuditSession(itemList, StockAuditSession.AuditScope.ALL)
        };
        final int[] activeBucket = new int[]{0}; // 0=Missing, 1=Verified, 2=Sold, 3=Unknown
        final List<AuditDisplayRow> rows = new ArrayList<>();

        final Runnable[] refreshUiHolder = new Runnable[1];
        final RecyclerView.Adapter<AuditRowVH> auditAdapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public AuditRowVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_stock_audit_row, parent, false);
                return new AuditRowVH(row);
            }

            @Override
            public void onBindViewHolder(@NonNull AuditRowVH h, int pos) {
                AuditDisplayRow row = rows.get(pos);
                h.title.setText(row.title);
                h.subtitle.setText(row.subtitle);
                if (row.showMarkFound && row.itemId != -1) {
                    h.actionBtn.setVisibility(View.VISIBLE);
                    h.badge.setVisibility(View.GONE);
                    h.actionBtn.setOnClickListener(v -> {
                        if (sessionHolder[0].markVerifiedManually(row.itemId)) {
                            Toast.makeText(getContext(), getString(R.string.toast_audit_marked_found_fmt, row.title), Toast.LENGTH_SHORT).show();
                            refreshUiHolder[0].run();
                        }
                    });
                } else {
                    h.actionBtn.setVisibility(View.GONE);
                    h.badge.setVisibility(View.VISIBLE);
                    h.badge.setText(row.badgeText);
                    h.badge.setTextColor(ContextCompat.getColor(requireContext(), row.badgeColorRes));
                }
            }

            @Override
            public int getItemCount() {
                return rows.size();
            }
        };

        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setAdapter(auditAdapter);

        final int activeStrokePx = Math.round(1.5f * getResources().getDisplayMetrics().density);
        final int idleStrokePx = Math.round(getResources().getDisplayMetrics().density);
        final int activeStrokeColor = ContextCompat.getColor(requireContext(), R.color.jewells_gold);
        final int idleStrokeColor = ContextCompat.getColor(requireContext(), R.color.jewells_card_stroke);

        refreshUiHolder[0] = () -> {
            if (!isAdded()) return;
            StockAuditSession session = sessionHolder[0];
            progressBadge.setText(getString(R.string.stock_audit_progress_fmt,
                    session.getVerifiedCount(), session.getTotalExpectedCount()));
            txtVerifiedStat.setText(getString(R.string.stock_audit_count_weight_fmt,
                    session.getVerifiedCount(), session.getVerifiedWeightGrams()));
            txtMissingStat.setText(getString(R.string.stock_audit_count_weight_fmt,
                    session.getMissingCount(), session.getMissingWeightGrams()));
            txtSoldStat.setText(String.valueOf(session.getSoldMismatchCount()));
            txtUnknownStat.setText(String.valueOf(session.getUnknownCount()));

            cardMissing.setStrokeWidth(activeBucket[0] == 0 ? activeStrokePx : idleStrokePx);
            cardMissing.setStrokeColor(activeBucket[0] == 0 ? activeStrokeColor : idleStrokeColor);
            cardVerified.setStrokeWidth(activeBucket[0] == 1 ? activeStrokePx : idleStrokePx);
            cardVerified.setStrokeColor(activeBucket[0] == 1 ? activeStrokeColor : idleStrokeColor);
            cardSold.setStrokeWidth(activeBucket[0] == 2 ? activeStrokePx : idleStrokePx);
            cardSold.setStrokeColor(activeBucket[0] == 2 ? activeStrokeColor : idleStrokeColor);
            cardUnknown.setStrokeWidth(activeBucket[0] == 3 ? activeStrokePx : idleStrokePx);
            cardUnknown.setStrokeColor(activeBucket[0] == 3 ? activeStrokeColor : idleStrokeColor);

            rows.clear();
            int emptyMsgRes;
            if (activeBucket[0] == 0) {
                emptyMsgRes = R.string.stock_audit_list_empty_missing;
                for (item_recycler_model_stocks item : session.getMissingItems()) {
                    rows.add(buildItemAuditRow(item, true,
                            getString(R.string.stock_audit_tab_missing), R.color.status_warning));
                }
            } else if (activeBucket[0] == 1) {
                emptyMsgRes = R.string.stock_audit_list_empty_verified;
                for (item_recycler_model_stocks item : session.getVerifiedItems()) {
                    boolean manual = session.isManuallyVerified(item.getId());
                    rows.add(buildItemAuditRow(item, false,
                            getString(manual ? R.string.stock_audit_manual_badge : R.string.stock_audit_verified_label),
                            R.color.status_success));
                }
            } else if (activeBucket[0] == 2) {
                emptyMsgRes = R.string.stock_audit_list_empty_sold;
                for (item_recycler_model_stocks item : session.getSoldMismatchItems()) {
                    rows.add(buildItemAuditRow(item, false,
                            getString(R.string.stock_label_sold), R.color.status_error));
                }
            } else {
                emptyMsgRes = R.string.stock_audit_list_empty_unknown;
                for (String bc : session.getUnknownBarcodes()) {
                    rows.add(new AuditDisplayRow(-1, bc,
                            getString(R.string.stock_audit_unknown_label),
                            false, getString(R.string.stock_audit_unknown_label), R.color.jewells_on_surface_variant));
                }
            }

            auditAdapter.notifyDataSetChanged();
            if (rows.isEmpty()) {
                recycler.setVisibility(View.GONE);
                txtEmptyBucket.setVisibility(View.VISIBLE);
                txtEmptyBucket.setText(emptyMsgRes);
            } else {
                recycler.setVisibility(View.VISIBLE);
                txtEmptyBucket.setVisibility(View.GONE);
            }
        };

        cardMissing.setOnClickListener(v -> { activeBucket[0] = 0; refreshUiHolder[0].run(); });
        cardVerified.setOnClickListener(v -> { activeBucket[0] = 1; refreshUiHolder[0].run(); });
        cardSold.setOnClickListener(v -> { activeBucket[0] = 2; refreshUiHolder[0].run(); });
        cardUnknown.setOnClickListener(v -> { activeBucket[0] = 3; refreshUiHolder[0].run(); });

        scopeChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            StockAuditSession.AuditScope newScope = StockAuditSession.AuditScope.ALL;
            if (!checkedIds.isEmpty()) {
                int id = checkedIds.get(0);
                if (id == R.id.chip_audit_scope_gold) newScope = StockAuditSession.AuditScope.GOLD;
                else if (id == R.id.chip_audit_scope_silver) newScope = StockAuditSession.AuditScope.SILVER;
            }
            sessionHolder[0] = new StockAuditSession(itemList, newScope);
            txtLastScan.setText(R.string.stock_audit_ready_prompt);
            txtLastScan.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface));
            refreshUiHolder[0].run();
        });

        final java.util.function.Consumer<String> handleAuditCode = code -> {
            String normalizedCode = BarcodeUtils.normalize(code);
            if (!isAdded() || normalizedCode == null) return;
            playAuditBeepIfEnabled();
            StockAuditSession.ScanResult result = sessionHolder[0].scanBarcode(normalizedCode);
            if (result.outcome == StockAuditSession.ScanOutcome.VERIFIED_NEW && result.item != null) {
                txtLastScan.setText(getString(R.string.stock_audit_status_verified_fmt,
                        result.item.getName(), getLocalizedMetalType(result.item.getType()), result.item.getWeight()));
                txtLastScan.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_success));
            } else if (result.outcome == StockAuditSession.ScanOutcome.ALREADY_VERIFIED && result.item != null) {
                txtLastScan.setText(getString(R.string.stock_audit_status_already_fmt,
                        result.item.getName(), result.item.getWeight()));
                txtLastScan.setTextColor(ContextCompat.getColor(requireContext(), R.color.md_theme_primary));
            } else if (result.outcome == StockAuditSession.ScanOutcome.SOLD_MISMATCH && result.item != null) {
                txtLastScan.setText(getString(R.string.stock_audit_status_sold_fmt,
                        result.item.getName(), result.item.getWeight()));
                txtLastScan.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_error));
                activeBucket[0] = 2;
            } else {
                txtLastScan.setText(getString(R.string.stock_audit_status_unknown_fmt, result.normalizedCode));
                txtLastScan.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_warning));
                activeBucket[0] = 3;
            }
            refreshUiHolder[0].run();
        };

        final Runnable[] launchScannerHolder = new Runnable[1];
        final Runnable delayedRescan = () -> {
            if (dialog.isShowing() && isAdded()) {
                launchScannerHolder[0].run();
            }
        };

        launchScannerHolder[0] = () -> {
            if (!isAdded() || getContext() == null) return;
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
                return;
            }
            if (scanner == null) return;
            scanner.startScan()
                    .addOnSuccessListener(barcode -> {
                        if (!isAdded() || !dialog.isShowing()) return;
                        String raw = BarcodeUtils.normalize(barcode.getRawValue());
                        if (raw != null) {
                            handleAuditCode.accept(raw);
                            if (switchAutoNext.isChecked()) {
                                mainHandler.postDelayed(delayedRescan, 650);
                            }
                        }
                    })
                    .addOnFailureListener(e -> {
                        Log.d(TAG, "Audit scan stopped or failed", e);
                        if (isAdded() && getContext() != null) {
                            Toast.makeText(getContext(), R.string.toast_scan_cancelled, Toast.LENGTH_SHORT).show();
                        }
                    });
        };

        btnScan.setOnClickListener(v -> launchScannerHolder[0].run());

        Runnable checkManualInput = () -> {
            String manual = editManualBarcode.getText() == null ? "" : editManualBarcode.getText().toString().trim();
            if (manual.isEmpty()) return;
            handleAuditCode.accept(manual);
            editManualBarcode.setText("");
        };
        btnManualCheck.setOnClickListener(v -> checkManualInput.run());
        editManualBarcode.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                checkManualInput.run();
                return true;
            }
            return false;
        });

        btnShare.setOnClickListener(v -> {
            String shopName = requireContext()
                    .getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE)
                    .getString("shop_name", "Jewells Manager");
            String now = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(new Date());
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, sessionHolder[0].buildTextSummary(shopName, now));
            startActivity(Intent.createChooser(share, getString(R.string.chooser_share_audit_summary)));
        });

        btnExportCsv.setOnClickListener(v -> exportAuditCsv(sessionHolder[0]));

        btnClose.setOnClickListener(v -> dialog.dismiss());
        dialog.setOnDismissListener(d -> mainHandler.removeCallbacks(delayedRescan));

        refreshUiHolder[0].run();
        dialog.show();
    }

    private AuditDisplayRow buildItemAuditRow(item_recycler_model_stocks item, boolean showMarkFound, String badgeText, int badgeColorRes) {
        String bc = (item.getBarcode() == null || item.getBarcode().trim().isEmpty())
                ? getString(R.string.stock_audit_no_barcode)
                : item.getBarcode().trim();
        String sub = String.format(Locale.getDefault(), "#%d • %s • %.3f g • %s",
                item.getId(), getLocalizedMetalType(item.getType()), item.getWeight(), bc);
        return new AuditDisplayRow(item.getId(), item.getName(), sub, showMarkFound, badgeText, badgeColorRes);
    }

    private void playAuditBeepIfEnabled() {
        if (!isAdded() || getContext() == null) return;
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        if (!sp.getBoolean("enable_barcode_beep", true)) return;
        try {
            if (auditBeepGenerator == null) {
                auditBeepGenerator = new ToneGenerator(AudioManager.STREAM_ALARM, 100);
            }
            auditBeepGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, 150);
        } catch (Exception e) {
            Log.e(TAG, "Error playing audit beep", e);
        }
    }

    private void exportAuditCsv(StockAuditSession session) {
        String generatedAt = new SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(new Date());
        String csvContent = session.buildCsvReport(generatedAt);
        databaseSystem.databaseExecutor.execute(() -> {
            try {
                String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
                String fileName = "Stock_Audit_" + timestamp + ".csv";

                File appDocDir = requireContext().getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                if (appDocDir == null) appDocDir = requireContext().getFilesDir();
                if (!appDocDir.exists() && !appDocDir.mkdirs()) {
                    Log.w(TAG, "Could not create dir: " + appDocDir.getAbsolutePath());
                }
                File localFile = new File(appDocDir, fileName);
                try (FileOutputStream fos = new FileOutputStream(localFile)) {
                    fos.write(csvContent.getBytes(StandardCharsets.UTF_8));
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                    values.put(MediaStore.Downloads.MIME_TYPE, "text/csv");
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/BillGenerator");
                    Uri uri = requireContext().getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri != null) {
                        try (OutputStream os = requireContext().getContentResolver().openOutputStream(uri)) {
                            if (os != null) os.write(csvContent.getBytes(StandardCharsets.UTF_8));
                        }
                    }
                }

                mainHandler.post(() -> {
                    if (!isAdded() || getContext() == null) return;
                    String msg = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                            ? getString(R.string.stock_audit_csv_downloads_fmt, fileName)
                            : getString(R.string.stock_audit_csv_path_fmt, localFile.getAbsolutePath());
                    com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                            .setTitle(R.string.stock_audit_csv_exported_title)
                            .setMessage(msg)
                            .setPositiveButton(R.string.share_csv, (d, w) -> {
                                Uri shareUri = FileProvider.getUriForFile(requireContext(), "com.example.billgenerator.provider", localFile);
                                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                                shareIntent.setType("text/csv");
                                shareIntent.putExtra(Intent.EXTRA_STREAM, shareUri);
                                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                startActivity(Intent.createChooser(shareIntent, getString(R.string.chooser_share_audit_csv)));
                            })
                            .setNegativeButton(R.string.action_done, null));
                });
            } catch (Exception e) {
                Log.e(TAG, "Error exporting stock audit CSV", e);
                mainHandler.post(() -> {
                    if (isAdded() && getContext() != null) {
                        Toast.makeText(getContext(), getString(R.string.toast_export_failed_fmt, e.getMessage()), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private static class AuditDisplayRow {
        final int itemId;
        final String title;
        final String subtitle;
        final boolean showMarkFound;
        final String badgeText;
        final int badgeColorRes;

        AuditDisplayRow(int itemId, String title, String subtitle, boolean showMarkFound, String badgeText, int badgeColorRes) {
            this.itemId = itemId;
            this.title = title;
            this.subtitle = subtitle;
            this.showMarkFound = showMarkFound;
            this.badgeText = badgeText;
            this.badgeColorRes = badgeColorRes;
        }
    }

    private static class AuditRowVH extends RecyclerView.ViewHolder {
        final TextView title, subtitle, badge;
        final MaterialButton actionBtn;

        AuditRowVH(@NonNull View v) {
            super(v);
            title = v.findViewById(R.id.audit_row_title);
            subtitle = v.findViewById(R.id.audit_row_subtitle);
            actionBtn = v.findViewById(R.id.btn_audit_row_action);
            badge = v.findViewById(R.id.txt_audit_row_badge);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (dbHelper != null) {
            loadItemsFromDB();
        }
    }
}
