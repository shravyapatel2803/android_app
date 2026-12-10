package com.example.billgenerator.fragments;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Filterable;
import android.widget.Filter;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.core.view.MenuProvider;
import androidx.lifecycle.Lifecycle;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.textfield.TextInputEditText;

import com.example.billgenerator.adapters.ReturnItemAdapter;
import com.example.billgenerator.adapters.DraftAdapter;
import com.example.billgenerator.models.DraftItem;
import com.example.billgenerator.models.Item;
import com.example.billgenerator.models.ReturnItem;
import com.example.billgenerator.models.item_recycler_model_stocks;
import com.example.billgenerator.R;
import com.example.billgenerator.models.SelectedItem;
import com.example.billgenerator.adapters.SelectedItemAdapter;
import com.example.billgenerator.adapters.generate_add_item_adapter;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.ui.UiAnimationHelper;
import com.example.billgenerator.utils.BarcodeUtils;
import com.example.billgenerator.utils.BillingCalculator;
import com.example.billgenerator.utils.ClipboardPhoneHelper;
import com.example.billgenerator.utils.CurrencyUtils;
import com.example.billgenerator.utils.QrCodeGenerator;
import com.example.billgenerator.utils.PdfUtils;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import android.Manifest;
import android.content.pm.PackageManager;
import androidx.core.content.ContextCompat;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.google.android.gms.common.moduleinstall.ModuleInstall;
import com.google.android.gms.common.moduleinstall.ModuleInstallClient;
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest;
import com.google.android.gms.common.api.OptionalModuleApi;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;

public class GenerateBillFragment extends Fragment {

    private AutoCompleteTextView nameEditText, phoneEditText;
    private TextInputEditText villageEditText;
    private RecyclerView selectedItemsRecyclerView;
    private Button addItemButton;
    private Button generateBillButton;
    private MaterialSwitch gstSwitch, returnItemSwitch;
    private MaterialButtonToggleGroup billTypeToggleGroup;
    private TextInputLayout gstPercentageLayout;
    private TextInputEditText gstPercentageEditText;
    private TextInputEditText manualTotalEditText;
    private MaterialButtonToggleGroup paymentModeToggleGroup, returnItemTypeToggleGroup;
    private View paymentDetailsLayout;
    private TextInputEditText paymentDetailsEditText, returnItemWeightEditText, returnItemDeductAmountEditText;
    private View customerSummaryBar, btnEditCustomer, customerCollapseBtn, customerInputsContainer;
    private TextView customerSummaryText;
    private boolean isCustomerCardCollapsed = false;
    private LinearLayout returnItemDetailsLayout;
    private View generateBillItemsEmpty;
    private RecyclerView returnItemsRecyclerView;
    private Button addReturnItemButton;
    private ImageView kycImageView;
    private View kycContainer;
    private com.google.android.material.chip.Chip chipToggleKyc;
    private TextView dockNetPayableText;
    private String currentKycPhotoPath = null;

    private databaseSystem dbHelper;
    private ArrayList<SelectedItem> selectedItemsList = new ArrayList<>();
    private ArrayList<ReturnItem> returnItemsList = new ArrayList<>();
    private SelectedItemAdapter selectedItemAdapter;
    private ReturnItemAdapter returnItemAdapter;
    private GmsBarcodeScanner scanner;
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));
    private static final String TAG = "GenerateBillFragment";
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private TextView customerLookupHint;
    private Chip billClipboardChip;
    private LinearLayout recentCustomersContainer;
    private View itemsPurchasedCard;
    private View totalsCard;
    private View returnItemsEmpty;
    private TextView billHeaderTitle;
    private TextView billHeaderSubtitle;
    private TextView paymentReturnsTitle;
    private TextView returnCreditSummaryText;
    private boolean applyingSuggestion = false;
    private boolean billTypeListenerAttached = false;
    private boolean pendingReturnOnlyMode = false;
    private com.example.billgenerator.models.PendingBillPrefill pendingPrefill = null;
    private final ArrayList<CustomerSuggestion> nameSuggestions = new ArrayList<>();
    private final ArrayList<CustomerSuggestion> phoneSuggestions = new ArrayList<>();
    
    private android.media.ToneGenerator beepGenerator;
    private static ArrayList<item_recycler_model_stocks> cachedStockItems = null;
    private static final Object CACHE_LOCK = new Object();
    private Dialog reusableAddItemDialog;
    private generate_add_item_adapter addItemAdapter;
    private ArrayList<item_recycler_model_stocks> dialogStockItems = new ArrayList<>();
    private final Set<Integer> reservedDraftItemIds = new HashSet<>();
    
    private int editingBillId = -1;
    private int pendingEditBillId = -1;

    private enum PendingCameraAction { SCAN, KYC }
    private PendingCameraAction pendingCameraAction = PendingCameraAction.SCAN;

    public static void invalidateStockCache() {
        synchronized (CACHE_LOCK) {
            cachedStockItems = null;
        }
    }

    private final ActivityResultLauncher<Intent> kycPhotoLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == android.app.Activity.RESULT_OK && result.getData() != null) {
                    Bundle extras = result.getData().getExtras();
                    if (extras != null) {
                        android.graphics.Bitmap imageBitmap = (android.graphics.Bitmap) extras.get("data");
                        if (imageBitmap != null) {
                            if (kycImageView != null) {
                                kycImageView.setImageBitmap(imageBitmap);
                                kycImageView.setPadding(0, 0, 0, 0);
                            }
                            if (chipToggleKyc != null) {
                                chipToggleKyc.setText(R.string.bill_gen_kyc_attached_chip);
                            }
                            if (kycContainer != null) {
                                kycContainer.setVisibility(View.VISIBLE);
                            }
                            saveKycPhotoLocally(imageBitmap);
                        }
                    }
                }
            });

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    if (pendingCameraAction == PendingCameraAction.KYC) {
                        launchKycCameraIntent();
                    } else {
                        startBarcodeScanning();
                    }
                } else {
                    Toast.makeText(getContext(), R.string.toast_camera_perm_generic, Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        GmsBarcodeScannerOptions options = new GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                .enableAutoZoom()
                .build();
        // Use requireActivity() as it's more stable for GMS UI components
        scanner = GmsBarcodeScanning.getClient(requireActivity(), options);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        Log.d(TAG, "onCreateView called");
        return inflater.inflate(R.layout.activity_bill_generator, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Log.d(TAG, "onViewCreated called");

        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                if (editingBillId != -1) {
                    MenuItem cancelEdit = menu.add(0, 100, 0, R.string.gen_menu_cancel_edit);
                    cancelEdit.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                }
                MenuItem parkBill = menu.add(0, 101, 0, R.string.gen_menu_park_bill);
                parkBill.setIcon(R.drawable.ic_inventory); // Reusing an icon
                parkBill.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
                
                MenuItem resumeDraft = menu.add(0, 102, 0, R.string.gen_menu_saved_drafts);
                resumeDraft.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);

                MenuItem clearForm = menu.add(0, 103, 0, R.string.gen_menu_clear_form);
                clearForm.setIcon(android.R.drawable.ic_menu_close_clear_cancel);
                clearForm.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                if (menuItem.getItemId() == 100) {
                    clearForm();
                    requireActivity().invalidateOptionsMenu();
                    Toast.makeText(getContext(), R.string.toast_editing_cancelled, Toast.LENGTH_SHORT).show();
                    return true;
                } else if (menuItem.getItemId() == 101) {
                    parkCurrentBill();
                    return true;
                } else if (menuItem.getItemId() == 102) {
                    showDraftsDialog();
                    return true;
                } else if (menuItem.getItemId() == 103) {
                    confirmClearForm();
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        dbHelper = databaseSystem.getInstance(requireContext());

        nameEditText = view.findViewById(R.id.name_editText);
        phoneEditText = view.findViewById(R.id.phone_editText);
        billClipboardChip = view.findViewById(R.id.bill_clipboard_chip);
        villageEditText = view.findViewById(R.id.village_editText);
        customerLookupHint = view.findViewById(R.id.customer_lookup_hint);
        recentCustomersContainer = view.findViewById(R.id.recent_customers_container);
        selectedItemsRecyclerView = view.findViewById(R.id.item_recycler_view);
        addItemButton = view.findViewById(R.id.add_button_new_item);
        Button scanBarcodeButton = view.findViewById(R.id.btn_scan_barcode);
        generateBillButton = view.findViewById(R.id.generate_bill_button);
        gstSwitch = view.findViewById(R.id.gst_switch);
        gstPercentageLayout = view.findViewById(R.id.gst_percentage_layout);
        gstPercentageEditText = view.findViewById(R.id.gst_percentage_editText);
        manualTotalEditText = view.findViewById(R.id.manual_total_editText);
        paymentModeToggleGroup = view.findViewById(R.id.payment_mode_toggle_group);
        paymentDetailsLayout = view.findViewById(R.id.payment_details_layout);
        paymentDetailsEditText = view.findViewById(R.id.payment_details_editText);
        returnItemSwitch = view.findViewById(R.id.return_item_switch);
        returnItemDetailsLayout = view.findViewById(R.id.return_item_details_layout);
        returnItemTypeToggleGroup = view.findViewById(R.id.return_item_type_toggle_group);
        customerSummaryBar = view.findViewById(R.id.customer_summary_bar);
        customerSummaryText = view.findViewById(R.id.customer_summary_text);
        btnEditCustomer = view.findViewById(R.id.btn_edit_customer);
        customerCollapseBtn = view.findViewById(R.id.customer_collapse_btn);
        customerInputsContainer = view.findViewById(R.id.customer_inputs_container);
        if (customerCollapseBtn != null) {
            customerCollapseBtn.setRotation(180f);
            customerCollapseBtn.setOnClickListener(v -> setCustomerCardCollapsed(!isCustomerCardCollapsed));
        }
        if (btnEditCustomer != null) {
            btnEditCustomer.setOnClickListener(v -> setCustomerCardCollapsed(false));
        }
        returnItemWeightEditText = view.findViewById(R.id.return_item_weight_editText);
        returnItemDeductAmountEditText = view.findViewById(R.id.return_item_deduct_amount_editText);
        billTypeToggleGroup = view.findViewById(R.id.bill_type_toggle_group);
        generateBillItemsEmpty = view.findViewById(R.id.generate_bill_items_empty);
        returnItemsRecyclerView = view.findViewById(R.id.return_items_recycler_view);
        addReturnItemButton = view.findViewById(R.id.add_return_item_button);
        kycImageView = view.findViewById(R.id.img_customer_kyc);
        kycContainer = view.findViewById(R.id.kyc_photo_container);
        chipToggleKyc = view.findViewById(R.id.chip_toggle_kyc);
        dockNetPayableText = view.findViewById(R.id.dock_net_payable_text);
        itemsPurchasedCard = view.findViewById(R.id.items_purchased_card);
        totalsCard = view.findViewById(R.id.totals_card);
        billHeaderTitle = view.findViewById(R.id.bill_header_title);
        billHeaderSubtitle = view.findViewById(R.id.bill_header_subtitle);
        paymentReturnsTitle = view.findViewById(R.id.payment_returns_title);
        returnCreditSummaryText = view.findViewById(R.id.return_credit_summary_text);
        returnItemsEmpty = view.findViewById(R.id.return_items_empty);

        loadSettingsAndApplyVisibility();

        if (chipToggleKyc != null && kycContainer != null) {
            chipToggleKyc.setOnClickListener(v -> {
                boolean isOpen = kycContainer.getVisibility() == View.VISIBLE;
                kycContainer.setVisibility(isOpen ? View.GONE : View.VISIBLE);
            });
        }
        if (kycImageView != null) {
            kycImageView.setOnClickListener(v -> takeKycPhoto());
        }


        if (nameEditText == null || phoneEditText == null || villageEditText == null ||
                selectedItemsRecyclerView == null || addItemButton == null || generateBillButton == null ||
                gstSwitch == null || gstPercentageLayout == null || gstPercentageEditText == null ||
                manualTotalEditText == null || paymentModeToggleGroup == null || paymentDetailsEditText == null) {
            Log.e(TAG, "CRITICAL ERROR: One or more views not found. Check layout IDs in activity_bill_generator.xml.");
            Toast.makeText(getContext(), R.string.toast_layout_error, Toast.LENGTH_LONG).show();
            if (generateBillButton != null) generateBillButton.setEnabled(false);
            if (addItemButton != null) addItemButton.setEnabled(false);
            return;
        }

        setupRecyclerView();
        setupReturnItemsRecyclerView();
        setupGstSwitch();
        setupPaymentMode();
        setupReturnItemSwitch();
        setupBillTypeToggle();
        setupCustomerAutoFill();
        loadRecentCustomerChips();
        addItemButton.setOnClickListener(v -> showAddItemDialog());
        if (scanBarcodeButton != null) {
            scanBarcodeButton.setOnClickListener(v -> startBarcodeScanning());
        }
        
        // Setup Indian currency formatting for manual total
        CurrencyUtils.setupAmountFormatter(manualTotalEditText);
        CurrencyUtils.setupAmountFormatter(returnItemDeductAmountEditText);
        manualTotalEditText.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) { updateDockNetPayable(); }
        });
        updateDockNetPayable();

        generateBillButton.setOnClickListener(v -> validateAndShowFinalizeDialog());
        
        // Preload stock items if not already cached
        preloadStockItems();

        if (pendingEditBillId == -1 && getActivity() instanceof com.example.billgenerator.MainActivity) {
            pendingEditBillId = ((com.example.billgenerator.MainActivity) getActivity()).consumePendingEditBillId();
        }

        if (pendingEditBillId != -1) {
            int idToLoad = pendingEditBillId;
            pendingEditBillId = -1;
            mainHandler.postDelayed(() -> {
                if (isAdded()) {
                    loadBillForEditing(idToLoad);
                }
            }, 200);
        } else {
            if (pendingPrefill == null && getActivity() instanceof com.example.billgenerator.MainActivity) {
                pendingPrefill = ((com.example.billgenerator.MainActivity) getActivity()).consumePendingBillPrefill();
            }
            if (pendingPrefill != null) {
                com.example.billgenerator.models.PendingBillPrefill prefillToApply = pendingPrefill;
                pendingPrefill = null;
                mainHandler.postDelayed(() -> {
                    if (isAdded()) {
                        applyPendingPrefill(prefillToApply);
                    }
                }, 150);
            } else if (pendingReturnOnlyMode) {
                pendingReturnOnlyMode = false;
                openReturnOnlyMode();
            }
        }

        Log.d(TAG, "View setup complete");
    }

    private void parkCurrentBill() {
        if (nameEditText == null || phoneEditText == null || villageEditText == null || manualTotalEditText == null) return;
        
        String name = nameEditText.getText().toString().trim();
        if (selectedItemsList.isEmpty() && name.isEmpty()) {
            Toast.makeText(getContext(), R.string.toast_nothing_to_park, Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            JSONObject draft = new JSONObject();
            draft.put("name", name);
            draft.put("phone", phoneEditText.getText() != null ? phoneEditText.getText().toString().trim() : "");
            draft.put("village", villageEditText.getText() != null ? villageEditText.getText().toString().trim() : "");
            draft.put("total", manualTotalEditText.getText() != null ? manualTotalEditText.getText().toString().trim() : "");
            
            JSONArray itemsArr = new JSONArray();
            for (SelectedItem item : selectedItemsList) {
                JSONObject itemObj = new JSONObject();
                itemObj.put("id", item.getId());
                itemObj.put("name", item.getName());
                itemObj.put("weight", item.getWeight());
                itemObj.put("type", item.getType());
                itemsArr.put(itemObj);
            }
            draft.put("items", itemsArr);

            String customerDisplayName = name.isEmpty() ? getString(R.string.gen_unnamed_customer) : name;
            ArrayList<SelectedItem> itemsToPark = new ArrayList<>(selectedItemsList);
            databaseSystem.databaseExecutor.execute(() -> {
                for (SelectedItem item : itemsToPark) {
                    dbHelper.updateItemSoldStatus(item.getId(), true);
                }
                invalidateStockCache();
                dbHelper.insertDraft(customerDisplayName, draft.toString());
                mainHandler.post(() -> {
                    if (!isAdded()) return;
                    Toast.makeText(getContext(), R.string.toast_bill_parked, Toast.LENGTH_SHORT).show();
                    reservedDraftItemIds.clear();
                    clearForm();
                });
            });
        } catch (Exception e) {
            Log.e(TAG, "Error parking bill", e);
        }
    }

    private void showDraftsDialog() {
        databaseSystem.databaseExecutor.execute(() -> {
            Cursor cursor = null;
            ArrayList<DraftItem> drafts = new ArrayList<>();
            try {
                cursor = dbHelper.fetchDrafts();
                if (cursor != null) {
                    while (cursor.moveToNext()) {
                        drafts.add(new DraftItem(
                            cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                            cursor.getString(cursor.getColumnIndexOrThrow("customer_name")),
                            cursor.getString(cursor.getColumnIndexOrThrow("draft_data")),
                            cursor.getString(cursor.getColumnIndexOrThrow("created_at"))
                        ));
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Error fetching drafts", e);
            } finally {
                if (cursor != null) cursor.close();
            }

            mainHandler.post(() -> {
                if (drafts.isEmpty()) {
                    Toast.makeText(getContext(), R.string.toast_no_drafts, Toast.LENGTH_SHORT).show();
                    return;
                }

                Dialog dialog = new Dialog(requireContext());
                dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
                dialog.setContentView(R.layout.dialog_saved_drafts);
                UiAnimationHelper.applyDialogAnimations(dialog);
                
                Window window = dialog.getWindow();
                if (window != null) {
                    window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                }

                RecyclerView recyclerView = dialog.findViewById(R.id.drafts_recycler_view);
                Button closeButton = dialog.findViewById(R.id.btn_close_drafts);

                DraftAdapter adapter = new DraftAdapter(drafts, new DraftAdapter.OnDraftInteractionListener() {
                    @Override
                    public void onResume(DraftItem draft) {
                        resumeDraft(draft);
                        dialog.dismiss();
                    }

                    @Override
                    public void onDelete(DraftItem draft) {
                        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                            .setTitle(R.string.draft_delete_title)
                            .setMessage(R.string.draft_delete_msg)
                            .setPositiveButton(R.string.action_delete, (d, which) -> {
                                databaseSystem.databaseExecutor.execute(() -> {
                                    // REVERT items to UNSOLD before deleting draft
                                    try {
                                        JSONObject obj = new JSONObject(draft.jsonData);
                                        JSONArray itemsArr = obj.optJSONArray("items");
                                        if (itemsArr != null) {
                                            for (int i = 0; i < itemsArr.length(); i++) {
                                                int itemId = itemsArr.getJSONObject(i).getInt("id");
                                                dbHelper.updateItemSoldStatus(itemId, false);
                                            }
                                        }
                                    } catch (Exception e) {
                                        Log.e(TAG, "Error reverting items on draft delete", e);
                                    }

                                    dbHelper.moveDraftToRecycleBin(draft.id);
                                    mainHandler.post(() -> {
                                        if (!isAdded() || getContext() == null) return;
                                        Toast.makeText(getContext(), R.string.toast_moved_to_recycle_bin, Toast.LENGTH_SHORT).show();
                                        drafts.remove(draft);
                                        if (drafts.isEmpty()) {
                                            dialog.dismiss();
                                        } else if (recyclerView.getAdapter() != null) {
                                            recyclerView.getAdapter().notifyDataSetChanged();
                                        }
                                    });
                                });
                            })
                            .setNegativeButton(R.string.action_cancel, null));
                    }
                });

                recyclerView.setAdapter(adapter);
                recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
                
                closeButton.setOnClickListener(v -> dialog.dismiss());
                dialog.show();
            });
        });
    }

    private void resumeDraft(DraftItem draftItem) {
        try {
            clearForm();
            JSONObject draft = new JSONObject(draftItem.jsonData);
            nameEditText.setText(draft.optString("name"), false);
            phoneEditText.setText(draft.optString("phone"), false);
            villageEditText.setText(draft.optString("village"));
            manualTotalEditText.setText(draft.optString("total"));

            JSONArray itemsArr = draft.getJSONArray("items");
            reservedDraftItemIds.clear();
            for (int i = 0; i < itemsArr.length(); i++) {
                JSONObject itemObj = itemsArr.getJSONObject(i);
                int itemId = itemObj.getInt("id");
                reservedDraftItemIds.add(itemId);
                selectedItemsList.add(new SelectedItem(
                    itemId,
                    itemObj.getString("name"),
                    itemObj.getDouble("weight"),
                    itemObj.getString("type")
                ));
            }
            selectedItemAdapter.notifyDataSetChanged();
            updateSelectedItemsEmptyState();
            
            databaseSystem.databaseExecutor.execute(() -> dbHelper.deleteDraft(draftItem.id));
            Toast.makeText(getContext(), R.string.toast_draft_resumed, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Log.e(TAG, "Error resuming draft", e);
        }
    }

    private void preloadStockItems() {
        synchronized (CACHE_LOCK) {
            if (cachedStockItems != null) return;
        }
        
        databaseSystem.databaseExecutor.execute(() -> {
            try {
                List<Item> availableItemsList = dbHelper.fetchAllItems();
                ArrayList<item_recycler_model_stocks> loadedItems = new ArrayList<>();
                for (Item item : availableItemsList) {
                    loadedItems.add(new item_recycler_model_stocks(
                            item.getId(), item.getName(), item.getWeight(), item.getType(), item.getBarcode(), false
                    ));
                }
                synchronized (CACHE_LOCK) {
                    cachedStockItems = loadedItems;
                }
                Log.d(TAG, "Stock items pre-loaded into cache: " + loadedItems.size());
            } catch (Exception e) {
                Log.e(TAG, "Error pre-loading stock items", e);
            }
        });
    }

    private void setupReturnItemsRecyclerView() {
        if (returnItemsRecyclerView != null) {
            returnItemsRecyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
            returnItemAdapter = new ReturnItemAdapter(returnItemsList, position -> {
                returnItemsList.remove(position);
                returnItemAdapter.notifyItemRemoved(position);
                updateReturnSummaryUi();
            });
            returnItemsRecyclerView.setAdapter(returnItemAdapter);
            UiAnimationHelper.setupRecyclerViewAnimations(returnItemsRecyclerView);
        }

        if (returnItemsEmpty != null) {
            UiAnimationHelper.configureEmptyState(
                    returnItemsEmpty,
                    R.drawable.ic_empty_items,
                    getString(R.string.gen_no_return_items_title),
                    getString(R.string.gen_no_return_items_msg),
                    null,
                    null
            );
        }

        if (addReturnItemButton != null) {
            addReturnItemButton.setOnClickListener(v -> {
                int selectedId = returnItemTypeToggleGroup != null ? returnItemTypeToggleGroup.getCheckedButtonId() : View.NO_ID;
                String type;
                if (selectedId == R.id.btn_return_gold) {
                    type = "Gold";
                } else if (selectedId == R.id.btn_return_silver) {
                    type = "Silver";
                } else if (selectedId == R.id.btn_return_other) {
                    type = "Other";
                } else {
                    type = "Unknown";
                }
                String weightStr = returnItemWeightEditText.getText().toString();
                String deductStr = returnItemDeductAmountEditText.getText().toString();

                if (TextUtils.isEmpty(weightStr) || TextUtils.isEmpty(deductStr)) {
                    Toast.makeText(requireContext(), R.string.toast_enter_weight_amount, Toast.LENGTH_SHORT).show();
                    return;
                }

                try {
                    String cleanWeight = weightStr.replace(",", "");
                    String cleanDeduct = deductStr.replace(",", "");
                    double weight = Double.parseDouble(cleanWeight);
                    double deduct = Double.parseDouble(cleanDeduct);
                    if (weight <= 0 || deduct <= 0) {
                        Toast.makeText(requireContext(), R.string.toast_weight_deduction_positive, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    returnItemsList.add(new ReturnItem(type, weight, deduct));
                    returnItemAdapter.notifyItemInserted(returnItemsList.size() - 1);
                    updateReturnSummaryUi();

                    // Clear inputs
                    returnItemWeightEditText.setText("");
                    returnItemDeductAmountEditText.setText("");
                } catch (NumberFormatException e) {
                    Toast.makeText(requireContext(), R.string.toast_invalid_number_format, Toast.LENGTH_SHORT).show();
                }
            });
        }
        updateReturnSummaryUi();
    }

    private void updateReturnSummaryUi() {
        double totalDeduction = 0.0;
        for (ReturnItem item : returnItemsList) {
            totalDeduction += item.getDeductAmount();
        }
        if (returnCreditSummaryText != null) {
            if (returnItemsList.isEmpty()) {
                returnCreditSummaryText.setVisibility(View.GONE);
            } else {
                returnCreditSummaryText.setVisibility(View.VISIBLE);
                returnCreditSummaryText.setText(getString(R.string.bill_return_credit_summary_fmt, currencyFormat.format(totalDeduction)));
            }
        }
        if (returnItemsEmpty != null) {
            boolean showEmpty = isReturnOnlyMode() && returnItemsList.isEmpty();
            UiAnimationHelper.setVisible(returnItemsEmpty, showEmpty);
        }
        updateDockNetPayable();
    }

    private void updateDockNetPayable() {
        if (dockNetPayableText == null) return;
        double totalReturn = 0.0;
        for (ReturnItem item : returnItemsList) {
            totalReturn += item.getDeductAmount();
        }
        if (isReturnOnlyMode()) {
            dockNetPayableText.setText(currencyFormat.format(totalReturn));
            return;
        }
        double gross = 0.0;
        if (manualTotalEditText != null && manualTotalEditText.getText() != null) {
            String raw = manualTotalEditText.getText().toString().trim().replace(",", "");
            if (!raw.isEmpty()) {
                try {
                    gross = Double.parseDouble(raw);
                } catch (NumberFormatException ignored) {}
            }
        }
        double net = Math.max(0.0, gross - totalReturn);
        dockNetPayableText.setText(currencyFormat.format(net));
    }

    private boolean isReturnOnlyMode() {
        return billTypeToggleGroup != null && billTypeToggleGroup.getCheckedButtonId() == R.id.btn_type_return_only;
    }

    private void setupCustomerAutoFill() {
        if (phoneEditText == null || nameEditText == null) {
            return;
        }

        nameEditText.setOnItemClickListener((parent, view1, position, id) -> {
            CustomerSuggestion suggestion = (CustomerSuggestion) parent.getItemAtPosition(position);
            if (suggestion != null) {
                applyCustomerSuggestion(suggestion);
                // Explicitly fix the text to ensure no phone number is appended
                nameEditText.post(() -> {
                    applyingSuggestion = true;
                    nameEditText.setText(suggestion.name, false);
                    nameEditText.setSelection(suggestion.name.length());
                    applyingSuggestion = false;
                });
            }
        });

        phoneEditText.setOnItemClickListener((parent, view1, position, id) -> {
            CustomerSuggestion suggestion = (CustomerSuggestion) parent.getItemAtPosition(position);
            if (suggestion != null) {
                applyCustomerSuggestion(suggestion);
                // Explicitly fix the text
                phoneEditText.post(() -> {
                    applyingSuggestion = true;
                    phoneEditText.setText(suggestion.phone, false);
                    phoneEditText.setSelection(suggestion.phone.length());
                    applyingSuggestion = false;
                });
            }
        });

        phoneEditText.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                lookupCustomerByPhone();
            }
        });

        nameEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (applyingSuggestion) {
                    return;
                }
                String nameText = s == null ? "" : s.toString().trim();
                loadNameSuggestions(nameText);
            }
        });

        phoneEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (applyingSuggestion) {
                    return;
                }
                String phone = s == null ? "" : s.toString().trim();
                loadPhoneSuggestions(phone);
                if (phone.length() < 10) {
                    if (customerLookupHint != null) {
                        customerLookupHint.setVisibility(View.GONE);
                        customerLookupHint.setText("");
                    }
                    return;
                }
                lookupCustomerByPhone();
            }
        });
    }

    private void loadNameSuggestions(String queryText) {
        nameSuggestions.clear();
        if (TextUtils.isEmpty(queryText) || queryText.length() < 1) {
            return;
        }

        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        String priority = sp.getString("search_priority", "Name first");

        Cursor cursor = null;
        try {
            if ("Phone first".equals(priority) && TextUtils.isDigitsOnly(queryText)) {
                cursor = dbHelper.searchCustomersByPhone(queryText, 8);
            } else {
                cursor = dbHelper.searchCustomersByName(queryText, 8);
            }
            while (cursor != null && cursor.moveToNext()) {
                nameSuggestions.add(readSuggestionFromCursor(cursor));
            }
            if (!nameSuggestions.isEmpty()) {
                MultiCustomerAdapter adapter = new MultiCustomerAdapter(requireContext(), new ArrayList<>(nameSuggestions), true);
                nameEditText.setAdapter(adapter);
                nameEditText.showDropDown();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error loading name suggestions", e);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    private void loadPhoneSuggestions(String queryText) {
        phoneSuggestions.clear();
        if (TextUtils.isEmpty(queryText) || queryText.length() < 3) {
            return;
        }

        try (Cursor cursor = dbHelper.searchCustomersByPhone(queryText, 8)) {
            while (cursor != null && cursor.moveToNext()) {
                phoneSuggestions.add(readSuggestionFromCursor(cursor));
            }
            if (!phoneSuggestions.isEmpty()) {
                MultiCustomerAdapter adapter = new MultiCustomerAdapter(requireContext(), new ArrayList<>(phoneSuggestions), false);
                phoneEditText.setAdapter(adapter);
                phoneEditText.showDropDown();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error loading phone suggestions", e);
        }
    }

    private static class MultiCustomerAdapter extends ArrayAdapter<CustomerSuggestion> implements Filterable {
        private final ArrayList<CustomerSuggestion> customers;
        private final boolean isNameQuery;

        public MultiCustomerAdapter(android.content.Context context, ArrayList<CustomerSuggestion> customers, boolean isNameQuery) {
            super(context, android.R.layout.simple_dropdown_item_1line, customers);
            this.customers = customers;
            this.isNameQuery = isNameQuery;
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(getContext()).inflate(android.R.layout.simple_dropdown_item_1line, parent, false);
            }
            TextView textView = (TextView) convertView.findViewById(android.R.id.text1);
            CustomerSuggestion suggestion = getItem(position);
            if (suggestion != null) {
                textView.setText(isNameQuery ? suggestion.name + " • " + suggestion.phone : suggestion.phone + " • " + suggestion.name);
            }
            return convertView;
        }

        @NonNull
        @Override
        public Filter getFilter() {
            return new Filter() {
                @Override
                protected FilterResults performFiltering(CharSequence constraint) {
                    FilterResults results = new FilterResults();
                    results.values = customers;
                    results.count = customers.size();
                    return results;
                }

                @Override
                protected void publishResults(CharSequence constraint, FilterResults results) {
                    notifyDataSetChanged();
                }

                @Override
                public CharSequence convertResultToString(Object resultValue) {
                    if (resultValue instanceof CustomerSuggestion) {
                        return isNameQuery ? ((CustomerSuggestion) resultValue).name : ((CustomerSuggestion) resultValue).phone;
                    }
                    return super.convertResultToString(resultValue);
                }
            };
        }
    }

    private CustomerSuggestion readSuggestionFromCursor(Cursor cursor) {
        int id = cursor.getInt(cursor.getColumnIndexOrThrow("id"));
        String name = cursor.getString(cursor.getColumnIndexOrThrow("name"));
        String phone = cursor.getString(cursor.getColumnIndexOrThrow("phone"));
        String village = cursor.getString(cursor.getColumnIndexOrThrow("village"));
        double debt = cursor.getDouble(cursor.getColumnIndexOrThrow("debt"));
        return new CustomerSuggestion(id, name, phone, village, debt);
    }

    private void applyCustomerSuggestion(CustomerSuggestion suggestion) {
        applyingSuggestion = true;
        nameEditText.setText(suggestion.name, false);
        phoneEditText.setText(suggestion.phone, false);
        villageEditText.setText(suggestion.village);
        applyingSuggestion = false;
        updateCustomerLookupHint(suggestion.debt, true);
        setCustomerCardCollapsed(true);
    }

    private void setCustomerCardCollapsed(boolean collapse) {
        if (customerInputsContainer == null || customerSummaryBar == null) {
            return;
        }
        String name = nameEditText != null && nameEditText.getText() != null
                ? nameEditText.getText().toString().trim() : "";
        String phone = phoneEditText != null && phoneEditText.getText() != null
                ? phoneEditText.getText().toString().trim() : "";
        if (collapse && name.isEmpty() && phone.isEmpty()) {
            collapse = false;
        }
        isCustomerCardCollapsed = collapse;
        if (collapse) {
            String displayName = name.isEmpty() ? getString(R.string.gen_unnamed_customer) : name;
            String displayPhone = phone.isEmpty() ? getString(R.string.label_no_phone) : phone;
            if (customerSummaryText != null) {
                customerSummaryText.setText(getString(R.string.bill_gen_customer_summary_fmt, displayName, displayPhone));
            }
            customerSummaryBar.setVisibility(View.VISIBLE);
            customerInputsContainer.setVisibility(View.GONE);
            if (customerCollapseBtn != null) {
                customerCollapseBtn.animate().rotation(0f).setDuration(150).start();
            }
        } else {
            customerSummaryBar.setVisibility(View.GONE);
            customerInputsContainer.setVisibility(View.VISIBLE);
            if (customerCollapseBtn != null) {
                customerCollapseBtn.animate().rotation(180f).setDuration(150).start();
            }
        }
    }

    private void loadRecentCustomerChips() {
        if (recentCustomersContainer == null) {
            return;
        }
        recentCustomersContainer.removeAllViews();

        Cursor cursor = null;
        try {
            cursor = dbHelper.fetchRecentCustomers(8);
            int count = 0;
            while (cursor != null && cursor.moveToNext()) {
                CustomerSuggestion suggestion = new CustomerSuggestion(
                        cursor.getInt(cursor.getColumnIndexOrThrow("customer_id")),
                        cursor.getString(cursor.getColumnIndexOrThrow("name")),
                        cursor.getString(cursor.getColumnIndexOrThrow("phone")),
                        cursor.getString(cursor.getColumnIndexOrThrow("village")),
                        cursor.getDouble(cursor.getColumnIndexOrThrow("debt"))
                );
                Chip chip = new Chip(requireContext());
                // Display both name and phone in the chip for clarity
                chip.setText(suggestion.name + " • " + suggestion.phone);
                chip.setClickable(true);
                chip.setCheckable(false);
                chip.setChipMinHeight(44f);
                chip.setTextSize(12f);
                chip.setEnsureMinTouchTargetSize(true);
                chip.setChipStartPadding(12f);
                chip.setChipEndPadding(12f);
                chip.setChipBackgroundColorResource(R.color.chip_bg_selector);
                LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                chipParams.setMargins(0, 0, 12, 8);
                chip.setLayoutParams(chipParams);
                chip.setOnClickListener(v -> applyCustomerSuggestion(suggestion));
                recentCustomersContainer.addView(chip);
                count++;
            }
            if (count == 0) {
                recentCustomersContainer.setVisibility(View.GONE);
            } else {
                recentCustomersContainer.setVisibility(View.VISIBLE);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error loading recent customer chips", e);
            recentCustomersContainer.setVisibility(View.GONE);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    private void lookupCustomerByPhone() {
        if (phoneEditText == null) {
            return;
        }

        String phone = phoneEditText.getText() == null ? "" : phoneEditText.getText().toString().trim();
        if (phone.length() < 10) {
            return;
        }

        databaseSystem.databaseExecutor.execute(() -> {
            boolean found = false;
            String existingName = null;
            String existingVillage = null;
            double existingDebt = 0.0;
            try (Cursor cursor = dbHelper.getCustomerByPhone(phone)) {
                if (cursor != null && cursor.moveToFirst()) {
                    found = true;
                    existingName = cursor.getString(cursor.getColumnIndexOrThrow("name"));
                    existingVillage = cursor.getString(cursor.getColumnIndexOrThrow("village"));
                    existingDebt = cursor.getDouble(cursor.getColumnIndexOrThrow("debt"));
                }
            } catch (Exception e) {
                Log.e(TAG, "Error while looking up customer by phone", e);
            }

            final boolean isFound = found;
            final String foundName = existingName;
            final String foundVillage = existingVillage;
            final double foundDebt = existingDebt;
            mainHandler.post(() -> {
                if (!isAdded() || phoneEditText == null) return;
                String currentPhone = phoneEditText.getText() == null ? "" : phoneEditText.getText().toString().trim();
                if (!phone.equals(currentPhone)) return;

                if (isFound) {
                    if (nameEditText != null && TextUtils.isEmpty(nameEditText.getText())) {
                        nameEditText.setText(foundName);
                    }
                    if (villageEditText != null && TextUtils.isEmpty(villageEditText.getText())) {
                        villageEditText.setText(foundVillage);
                    }
                    if (customerLookupHint != null) {
                        updateCustomerLookupHint(foundDebt, true);
                    }
                    if (!phoneEditText.hasFocus()
                            && nameEditText != null && !TextUtils.isEmpty(nameEditText.getText())
                            && villageEditText != null && !TextUtils.isEmpty(villageEditText.getText())) {
                        setCustomerCardCollapsed(true);
                    }
                } else if (customerLookupHint != null) {
                    updateCustomerLookupHint(0.0, false);
                }
            });
        });
    }

    private void updateCustomerLookupHint(double debtAmount, boolean existingCustomer) {
        if (customerLookupHint == null || !isAdded()) {
            return;
        }
        int normalColor = ContextCompat.getColor(requireContext(), R.color.jewells_on_surface);
        int debtColor = ContextCompat.getColor(requireContext(), R.color.status_error);
        if (!existingCustomer) {
            customerLookupHint.setText(R.string.gen_new_customer_hint);
            customerLookupHint.setTextColor(normalColor);
            customerLookupHint.setVisibility(View.VISIBLE);
            return;
        }

        if (debtAmount > 0.001) {
            customerLookupHint.setText(getString(R.string.gen_existing_customer_debt_fmt, currencyFormat.format(debtAmount)));
            customerLookupHint.setTextColor(debtColor);
        } else {
            customerLookupHint.setText(R.string.gen_existing_customer_clear_hint);
            customerLookupHint.setTextColor(normalColor);
        }
        customerLookupHint.setVisibility(View.VISIBLE);
    }

    private void setupRecyclerView() {
        Log.d(TAG, "Setting up RecyclerView for selected items");
        selectedItemsRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        selectedItemAdapter = new SelectedItemAdapter(selectedItemsList, this);
        selectedItemsRecyclerView.setAdapter(selectedItemAdapter);
        UiAnimationHelper.setupRecyclerViewAnimations(selectedItemsRecyclerView);
        UiAnimationHelper.configureEmptyState(
                generateBillItemsEmpty,
                R.drawable.ic_empty_items,
                getString(R.string.gen_no_items_empty_title),
                getString(R.string.gen_no_items_empty_msg),
                getString(R.string.gen_btn_add_item),
                () -> {
                    if (addItemButton != null) {
                        addItemButton.performClick();
                    }
                }
        );
        updateSelectedItemsEmptyState();
    }

    public void onSelectedItemRemoved(SelectedItem removedItem) {
        if (removedItem != null && reservedDraftItemIds.remove(removedItem.getId())) {
            int itemId = removedItem.getId();
            databaseSystem.databaseExecutor.execute(() -> {
                dbHelper.updateItemSoldStatus(itemId, false);
                invalidateStockCache();
            });
        }
        updateSelectedItemsEmptyState();
    }

    public void updateSelectedItemsEmptyState() {
        UiAnimationHelper.setVisible(generateBillItemsEmpty, selectedItemsList.isEmpty());
        if (selectedItemsRecyclerView != null && !selectedItemsList.isEmpty()) {
            selectedItemsRecyclerView.scheduleLayoutAnimation();
        }
    }

    private void setupGstSwitch() {
        Log.d(TAG, "Setting up GST Switch listener");
        gstSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            Log.d(TAG, "GST Switch toggled: " + isChecked);
            gstPercentageLayout.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            if (!isChecked) {
                gstPercentageEditText.setText("");
            }
        });
    }

    private void setupPaymentMode() {
        if (paymentModeToggleGroup == null) return;
        paymentModeToggleGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            boolean isOnline = (checkedId == R.id.btn_payment_online);
            if (paymentDetailsLayout != null) {
                paymentDetailsLayout.setVisibility(isOnline ? View.VISIBLE : View.GONE);
            }
            if (paymentDetailsEditText != null) {
                paymentDetailsEditText.setVisibility(isOnline ? View.VISIBLE : View.GONE);
            }
        });
    }

    private void setupReturnItemSwitch() {
        returnItemSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            returnItemDetailsLayout.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            if (!isChecked) {
                returnItemWeightEditText.setText("");
                returnItemDeductAmountEditText.setText("");
            }
        });
    }

    private void setupBillTypeToggle() {
        if (billTypeToggleGroup == null) return;

        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        String defaultType = sp.getString("default_bill_type", "Estimate Bill");

        if ("GST Bill".equals(defaultType)) {
            billTypeToggleGroup.check(R.id.btn_type_gst);
        } else {
            billTypeToggleGroup.check(R.id.btn_type_estimate);
        }
        applyBillModeUi(billTypeToggleGroup.getCheckedButtonId());

        if (!billTypeListenerAttached) {
            billTypeListenerAttached = true;
            billTypeToggleGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
                if (isChecked) {
                    applyBillModeUi(checkedId);
                }
            });
        }
    }

    private void applyBillModeUi(int checkedId) {
        if (!isAdded()) return;
        boolean isReturnOnly = (checkedId == R.id.btn_type_return_only);
        boolean isGst = (checkedId == R.id.btn_type_gst);

        if (isReturnOnly) {
            if (billHeaderTitle != null) billHeaderTitle.setText(R.string.gen_return_only_title);
            if (billHeaderSubtitle != null) billHeaderSubtitle.setText(R.string.gen_return_only_subtitle);
            if (itemsPurchasedCard != null) itemsPurchasedCard.setVisibility(View.GONE);
            if (totalsCard != null) totalsCard.setVisibility(View.GONE);
            if (gstSwitch != null) {
                gstSwitch.setChecked(false);
                gstSwitch.setVisibility(View.GONE);
            }
            if (paymentReturnsTitle != null) paymentReturnsTitle.setText(R.string.gen_old_metal_return_details);
            if (paymentModeToggleGroup != null) paymentModeToggleGroup.setVisibility(View.GONE);
            if (paymentDetailsLayout != null) paymentDetailsLayout.setVisibility(View.GONE);
            if (paymentDetailsEditText != null) paymentDetailsEditText.setVisibility(View.GONE);
            if (returnItemSwitch != null) {
                returnItemSwitch.setChecked(true);
                returnItemSwitch.setVisibility(View.GONE);
            }
            if (returnItemDetailsLayout != null) returnItemDetailsLayout.setVisibility(View.VISIBLE);
            if (generateBillButton != null) {
                generateBillButton.setText(editingBillId != -1
                        ? getString(R.string.gen_update_return_bill_fmt, editingBillId)
                        : getString(R.string.gen_finalize_return_bill));
            }
        } else {
            if (billHeaderTitle != null) billHeaderTitle.setText(getString(R.string.bill_gen_new_invoice));
            if (billHeaderSubtitle != null) billHeaderSubtitle.setText(getString(R.string.bill_gen_header_subtitle));
            if (itemsPurchasedCard != null) itemsPurchasedCard.setVisibility(View.VISIBLE);
            if (totalsCard != null) totalsCard.setVisibility(View.VISIBLE);
            if (gstSwitch != null) {
                gstSwitch.setVisibility(isGst ? View.VISIBLE : View.GONE);
                if (!isGst) gstSwitch.setChecked(false);
            }
            if (paymentReturnsTitle != null) paymentReturnsTitle.setText(getString(R.string.bill_gen_payment_returns));
            if (paymentModeToggleGroup != null) {
                paymentModeToggleGroup.setVisibility(View.VISIBLE);
                boolean isOnline = paymentModeToggleGroup.getCheckedButtonId() == R.id.btn_payment_online;
                if (paymentDetailsLayout != null) {
                    paymentDetailsLayout.setVisibility(isOnline ? View.VISIBLE : View.GONE);
                }
                if (paymentDetailsEditText != null) {
                    paymentDetailsEditText.setVisibility(isOnline ? View.VISIBLE : View.GONE);
                }
            }
            if (returnItemSwitch != null) {
                returnItemSwitch.setVisibility(View.VISIBLE);
                if (returnItemDetailsLayout != null) {
                    returnItemDetailsLayout.setVisibility(returnItemSwitch.isChecked() ? View.VISIBLE : View.GONE);
                }
            }
            if (generateBillButton != null) {
                generateBillButton.setText(editingBillId != -1
                        ? getString(R.string.gen_update_regen_bill_fmt, editingBillId)
                        : getString(R.string.bill_gen_btn_finalize));
            }
        }
        updateReturnSummaryUi();
    }

    private void showAddItemDialog() {
        if (reusableAddItemDialog == null) {
            reusableAddItemDialog = new Dialog(requireContext());
            reusableAddItemDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            reusableAddItemDialog.setContentView(R.layout.add_new_item);
            UiAnimationHelper.applyDialogAnimations(reusableAddItemDialog);
            
            Window window = reusableAddItemDialog.getWindow();
            if (window != null) {
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            }

            RecyclerView itemsRecyclerView = reusableAddItemDialog.findViewById(R.id.add_item_recycler_view);
            EditText searchEditText = reusableAddItemDialog.findViewById(R.id.item_search_editText);
            View closeButton = reusableAddItemDialog.findViewById(R.id.add_item_dialog_close_button);

            if (closeButton != null) {
                closeButton.setOnClickListener(v -> reusableAddItemDialog.dismiss());
            }

            itemsRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
            itemsRecyclerView.setItemViewCacheSize(12);
            
            // Initialize with cached items if available (excluding items already added to current bill)
            Set<Integer> selectedIds = getSelectedItemIdSet();
            synchronized (CACHE_LOCK) {
                if (cachedStockItems != null) {
                    dialogStockItems.clear();
                    for (item_recycler_model_stocks stockItem : cachedStockItems) {
                        if (!selectedIds.contains(stockItem.getId())) {
                            dialogStockItems.add(stockItem);
                        }
                    }
                }
            }

            addItemAdapter = new generate_add_item_adapter(
                    requireContext(),
                    this,
                    dialogStockItems,
                    selectedItemsList,
                    reusableAddItemDialog
            );
            itemsRecyclerView.setAdapter(addItemAdapter);

            if (searchEditText != null) {
                searchEditText.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                        addItemAdapter.filter(s.toString());
                    }
                    @Override public void afterTextChanged(Editable s) {}
                });
            }
        } else {
            EditText searchEditText = reusableAddItemDialog.findViewById(R.id.item_search_editText);
            if (searchEditText != null) {
                searchEditText.setText("");
            }
        }

        // Show dialog immediately
        reusableAddItemDialog.show();

        // Refresh data silently in background
        Set<Integer> selectedIdsSnapshot = getSelectedItemIdSet();
        databaseSystem.databaseExecutor.execute(() -> {
            try {
                List<Item> items = dbHelper.fetchAllItems();
                ArrayList<item_recycler_model_stocks> allAvailable = new ArrayList<>();
                ArrayList<item_recycler_model_stocks> loadedForDialog = new ArrayList<>();
                for (Item item : items) {
                    item_recycler_model_stocks model = new item_recycler_model_stocks(
                            item.getId(),
                            item.getName(),
                            item.getWeight(),
                            item.getType(),
                            item.getBarcode(),
                            false
                    );
                    allAvailable.add(model);
                    if (!selectedIdsSnapshot.contains(item.getId())) {
                        loadedForDialog.add(model);
                    }
                }
                
                synchronized (CACHE_LOCK) {
                    cachedStockItems = allAvailable;
                }

                mainHandler.post(() -> {
                    if (reusableAddItemDialog != null && reusableAddItemDialog.isShowing() && addItemAdapter != null) {
                        addItemAdapter.updateData(loadedForDialog);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error refreshing stock data", e);
            }
        });
    }

    private Set<Integer> getSelectedItemIdSet() {
        Set<Integer> ids = new HashSet<>();
        for (SelectedItem si : selectedItemsList) {
            ids.add(si.getId());
        }
        return ids;
    }

    private void loadSettingsAndApplyVisibility() {
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        boolean showKyc = sp.getBoolean("enable_customer_photo", true);
        if (chipToggleKyc != null) {
            chipToggleKyc.setVisibility(showKyc ? View.VISIBLE : View.GONE);
            chipToggleKyc.setText(currentKycPhotoPath != null
                    ? R.string.bill_gen_kyc_attached_chip : R.string.bill_gen_add_kyc_chip);
        }
        if (kycContainer != null) {
            kycContainer.setVisibility((showKyc && currentKycPhotoPath != null) ? View.VISIBLE : View.GONE);
        }
    }

    private void takeKycPhoto() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingCameraAction = PendingCameraAction.KYC;
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
            return;
        }
        launchKycCameraIntent();
    }

    private void launchKycCameraIntent() {
        Intent takePictureIntent = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
        try {
            kycPhotoLauncher.launch(takePictureIntent);
        } catch (Exception e) {
            Log.e(TAG, "Error launching camera", e);
            Toast.makeText(getContext(), R.string.toast_camera_open_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void saveKycPhotoLocally(android.graphics.Bitmap bitmap) {
        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = "KYC_" + timeStamp + ".jpg";
        File storageDir = requireContext().getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        if (storageDir == null) return;
        File imageFile = new File(storageDir, fileName);
        try (FileOutputStream out = new FileOutputStream(imageFile)) {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out);
            currentKycPhotoPath = imageFile.getAbsolutePath();
        } catch (IOException e) {
            Log.e(TAG, "Error saving KYC photo", e);
        }
    }

    private void validateAndShowFinalizeDialog() {
        Log.d(TAG, "Validating bill details...");
        String name = nameEditText.getText().toString().trim();
        String phone = phoneEditText.getText().toString().trim();
        String village = villageEditText.getText().toString().trim();

        if (name.isEmpty() || phone.isEmpty() || village.isEmpty()) {
            Log.w(TAG, "Validation failed: Missing customer details.");
            Toast.makeText(getContext(), R.string.toast_fill_customer_details, Toast.LENGTH_SHORT).show();
            return;
        }

        if (isReturnOnlyMode()) {
            if (returnItemsList.isEmpty()) {
                Toast.makeText(getContext(), R.string.toast_add_return_item, Toast.LENGTH_SHORT).show();
                return;
            }
            showReturnOnlyFinalizeDialog();
            return;
        }

        String manualTotalStr = manualTotalEditText.getText().toString().trim();
        boolean isGstApplied = gstSwitch.isChecked();
        String gstPercentStr = gstPercentageEditText.getText().toString().trim();

        if (manualTotalStr.isEmpty()) {
            Log.w(TAG,"Validation failed: Missing final amount.");
            Toast.makeText(getContext(), R.string.toast_fill_customer_and_amount, Toast.LENGTH_SHORT).show();
            return;
        }
        if (selectedItemsList.isEmpty()) {
            Log.w(TAG,"Validation failed: No items selected.");
            Toast.makeText(getContext(), R.string.toast_add_one_item, Toast.LENGTH_SHORT).show();
            return;
        }
        double manualTotal;
        try {
            String cleanTotal = manualTotalStr.replace(",", "");
            manualTotal = Double.parseDouble(cleanTotal);
            if(manualTotal <= 0){
                Log.w(TAG,"Validation failed: Final amount <= 0.");
                Toast.makeText(getContext(), R.string.toast_final_amount_positive, Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (NumberFormatException e) {
            Log.w(TAG,"Validation failed: Invalid final amount format.");
            Toast.makeText(getContext(), R.string.toast_invalid_final_amount, Toast.LENGTH_SHORT).show();
            return;
        }
        double gstPercent = 0.0;
        if (isGstApplied) {
            if (gstPercentStr.isEmpty()) {
                Log.w(TAG,"Validation failed: GST applied but percentage missing.");
                Toast.makeText(getContext(), R.string.toast_enter_gst, Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                gstPercent = Double.parseDouble(gstPercentStr);
                if(gstPercent < 0){
                    Log.w(TAG,"Validation failed: Negative GST percentage.");
                    Toast.makeText(getContext(), R.string.toast_gst_negative, Toast.LENGTH_SHORT).show();
                    return;
                }
            } catch (NumberFormatException e) {
                Log.w(TAG,"Validation failed: Invalid GST percentage format.");
                Toast.makeText(getContext(), R.string.toast_invalid_gst, Toast.LENGTH_SHORT).show();
                return;
            }
        }

        Log.d(TAG, "Validation successful. Showing finalize dialog.");
        showFinalizeBillDialog(manualTotal, gstPercent);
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

    private String formatPresetAmount(double amount) {
        if (Math.abs(amount - Math.rint(amount)) < 0.005) {
            return String.format(Locale.US, "%.0f", amount);
        }
        return String.format(Locale.US, "%.2f", amount);
    }

    private void showReturnOnlyFinalizeDialog() {
        final BottomSheetDialog dialog = createBottomSheetDialog(R.layout.dialog_finalize_bill);
        dialog.setCancelable(false);

        View presetsScroll = dialog.findViewById(R.id.dialog_payment_presets_scroll);
        if (presetsScroll != null) {
            presetsScroll.setVisibility(View.GONE);
        }

        TextView totalTextView = dialog.findViewById(R.id.dialog_bill_total_textview);
        EditText cashPaidEditText = dialog.findViewById(R.id.dialog_cash_paid_editText);
        EditText onlinePaidEditText = dialog.findViewById(R.id.dialog_online_paid_editText);
        TextView totalPaidText = dialog.findViewById(R.id.dialog_total_paid_text);
        MaterialSwitch updateTotalSwitch = dialog.findViewById(R.id.dialog_update_total_switch);
        TextView debtTextView = dialog.findViewById(R.id.dialog_debt_textview);
        LinearLayout dueDateContainer = dialog.findViewById(R.id.dialog_due_date_container);
        TextView dueDateTextView = dialog.findViewById(R.id.dialog_due_date_text);
        com.google.android.material.button.MaterialButton pickDueDateButton = dialog.findViewById(R.id.dialog_pick_due_date_button);
        TextView pdcDateTextView = dialog.findViewById(R.id.dialog_pdc_date_text);
        com.google.android.material.button.MaterialButton pickPdcButton = dialog.findViewById(R.id.dialog_pick_pdc_button);
        View pdcContainer = dialog.findViewById(R.id.dialog_pdc_container);
        TextView finalTotalTextView = dialog.findViewById(R.id.dialog_final_total_textview);
        View upiQrContainer = dialog.findViewById(R.id.upi_qr_container);
        Button cancelButton = dialog.findViewById(R.id.dialog_cancel_button);
        Button saveButton = dialog.findViewById(R.id.dialog_save_button);

        if (totalTextView == null || cashPaidEditText == null || onlinePaidEditText == null ||
                debtTextView == null || dueDateContainer == null || cancelButton == null || saveButton == null) {
            dialog.dismiss();
            return;
        }

        if (updateTotalSwitch != null && updateTotalSwitch.getParent() != null && updateTotalSwitch.getParent().getParent() instanceof View) {
            ((View) updateTotalSwitch.getParent().getParent()).setVisibility(View.GONE);
        } else if (updateTotalSwitch != null) {
            updateTotalSwitch.setVisibility(View.GONE);
        }
        if (finalTotalTextView != null) finalTotalTextView.setVisibility(View.GONE);
        if (upiQrContainer != null) upiQrContainer.setVisibility(View.GONE);

        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        if (pdcContainer != null) {
            pdcContainer.setVisibility(sp.getBoolean("enable_pdc", true) ? View.VISIBLE : View.GONE);
        }

        double deduction = BillingCalculator.computeReturnDeductionTotal(returnItemsList);
        final double finalTotal = -deduction;

        totalTextView.setText(getString(R.string.finalize_return_credit_fmt, currencyFormat.format(deduction)));
        CurrencyUtils.setupAmountFormatter(cashPaidEditText);
        CurrencyUtils.setupAmountFormatter(onlinePaidEditText);

        final String[] selectedDueDateIso = {null};
        if (pickDueDateButton != null) {
            pickDueDateButton.setOnClickListener(v -> showDueDatePicker(selectedDueDateIso, dueDateTextView));
        }
        final String[] selectedPdcDateIso = {null};
        if (pickPdcButton != null) {
            pickPdcButton.setOnClickListener(v -> showDueDatePicker(selectedPdcDateIso, pdcDateTextView));
        }

        TextWatcher paymentWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                updateReturnDialogDisplay(
                        cashPaidEditText.getText().toString(),
                        onlinePaidEditText.getText().toString(),
                        finalTotal,
                        totalPaidText,
                        debtTextView,
                        dueDateContainer
                );
            }
        };
        cashPaidEditText.addTextChangedListener(paymentWatcher);
        onlinePaidEditText.addTextChangedListener(paymentWatcher);
        updateReturnDialogDisplay("", "", finalTotal, totalPaidText, debtTextView, dueDateContainer);

        cancelButton.setOnClickListener(v -> dialog.dismiss());
        saveButton.setOnClickListener(v -> {
            double cashPaid = BillingCalculator.parseSafeAmount(cashPaidEditText.getText().toString());
            double onlinePaid = BillingCalculator.parseSafeAmount(onlinePaidEditText.getText().toString());
            BillingCalculator.ReturnSettlementSummary settlement =
                    BillingCalculator.computeReturnOnlySettlement(deduction, cashPaid, onlinePaid);
            double amountPaid = settlement.totalPaidOut;

            StringBuilder detailsBuilder = new StringBuilder();
            if (cashPaid > 0) detailsBuilder.append("Cash Paid: ").append(currencyFormat.format(cashPaid));
            if (onlinePaid > 0) {
                if (detailsBuilder.length() > 0) detailsBuilder.append(", ");
                detailsBuilder.append("Online Paid: ").append(currencyFormat.format(onlinePaid));
            }
            String paymentDetails = detailsBuilder.length() > 0 ? detailsBuilder.toString() : "Return Credit Applied";

            double debtToAdd = settlement.extraPayoutDebt;
            if (debtToAdd > BillingCalculator.EPSILON && TextUtils.isEmpty(selectedDueDateIso[0])) {
                Toast.makeText(getContext(), R.string.toast_select_payout_due, Toast.LENGTH_SHORT).show();
                return;
            }

            checkDebtLimitAndProceed(debtToAdd, () -> {
                saveBillToDatabase(finalTotal, 0.0, debtToAdd, selectedDueDateIso[0], finalTotal, amountPaid, selectedPdcDateIso[0], paymentDetails, "Return");
                dialog.dismiss();
            });
        });

        dialog.show();
    }

    private void updateReturnDialogDisplay(String cashStr, String onlineStr, double finalTotal,
                                           TextView totalPaidText, TextView debtTextView, LinearLayout dueDateContainer) {
        double cash = BillingCalculator.parseSafeAmount(cashStr);
        double online = BillingCalculator.parseSafeAmount(onlineStr);
        double amountPaid = cash + online;
        if (totalPaidText != null) {
            totalPaidText.setText(getString(R.string.finalize_paid_out_fmt, currencyFormat.format(amountPaid)));
        }
        double netChange = finalTotal - amountPaid;
        if (netChange < -BillingCalculator.EPSILON) {
            debtTextView.setText(getString(R.string.finalize_net_credit_reduce_fmt, currencyFormat.format(Math.abs(netChange))));
            debtTextView.setVisibility(View.VISIBLE);
            dueDateContainer.setVisibility(View.GONE);
        } else if (netChange > BillingCalculator.EPSILON) {
            debtTextView.setText(getString(R.string.finalize_extra_payout_fmt, currencyFormat.format(netChange)));
            debtTextView.setVisibility(View.VISIBLE);
            dueDateContainer.setVisibility(View.VISIBLE);
        } else {
            debtTextView.setVisibility(View.GONE);
            dueDateContainer.setVisibility(View.GONE);
        }
    }

    private void showFinalizeBillDialog(final double originalManualTotal, double gstPercent) {
        Log.d(TAG, "Showing Finalize Bill dialog. Original Amount: " + originalManualTotal + ", GST: " + gstPercent + "%");

        final BottomSheetDialog dialog = createBottomSheetDialog(R.layout.dialog_finalize_bill);
        dialog.setCancelable(false);

        TextView totalTextView = dialog.findViewById(R.id.dialog_bill_total_textview);
        EditText cashPaidEditText = dialog.findViewById(R.id.dialog_cash_paid_editText);
        EditText onlinePaidEditText = dialog.findViewById(R.id.dialog_online_paid_editText);
        TextView totalPaidText = dialog.findViewById(R.id.dialog_total_paid_text);
        MaterialSwitch updateTotalSwitch = dialog.findViewById(R.id.dialog_update_total_switch);
        TextView debtTextView = dialog.findViewById(R.id.dialog_debt_textview);
        LinearLayout dueDateContainer = dialog.findViewById(R.id.dialog_due_date_container);
        TextView dueDateTextView = dialog.findViewById(R.id.dialog_due_date_text);
        com.google.android.material.button.MaterialButton pickDueDateButton = dialog.findViewById(R.id.dialog_pick_due_date_button);
        TextView pdcDateTextView = dialog.findViewById(R.id.dialog_pdc_date_text);
        com.google.android.material.button.MaterialButton pickPdcButton = dialog.findViewById(R.id.dialog_pick_pdc_button);
        View pdcContainer = dialog.findViewById(R.id.dialog_pdc_container);
        TextView finalTotalTextView = dialog.findViewById(R.id.dialog_final_total_textview);
        View upiQrContainer = dialog.findViewById(R.id.upi_qr_container);
        android.widget.ImageView upiQrImage = dialog.findViewById(R.id.upi_qr_image);
        Button cancelButton = dialog.findViewById(R.id.dialog_cancel_button);
        Button saveButton = dialog.findViewById(R.id.dialog_save_button);

        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        boolean showPdc = sp.getBoolean("enable_pdc", true);
        if (pdcContainer != null) pdcContainer.setVisibility(showPdc ? View.VISIBLE : View.GONE);

        if (totalTextView == null || cashPaidEditText == null || onlinePaidEditText == null || totalPaidText == null ||
                updateTotalSwitch == null || debtTextView == null || dueDateContainer == null ||
                dueDateTextView == null || pickDueDateButton == null || finalTotalTextView == null ||
                cancelButton == null || saveButton == null) {
            Log.e(TAG, "CRITICAL ERROR: One or more views not found in dialog_finalize_bill.xml. Check IDs.");
            Toast.makeText(getContext(), R.string.toast_finalize_layout_invalid, Toast.LENGTH_LONG).show();
            dialog.dismiss();
            return;
        }

        // Load Shop UPI Details
        android.content.SharedPreferences shopPrefs = requireContext().getSharedPreferences("shop_profile_prefs", android.content.Context.MODE_PRIVATE);
        String upiId = shopPrefs.getString("upi_id", "");
        String shopName = shopPrefs.getString("shop_name", "Shop");

        double finalTotal = BillingCalculator.computeNetAfterReturns(
                originalManualTotal, returnItemsList, returnItemSwitch.isChecked());

        totalTextView.setText(getString(R.string.finalize_original_total_fmt, currencyFormat.format(finalTotal)));

        // Setup Indian currency formatting
        CurrencyUtils.setupAmountFormatter(cashPaidEditText);
        CurrencyUtils.setupAmountFormatter(onlinePaidEditText);

        final String[] selectedDueDateIso = {null};
        pickDueDateButton.setOnClickListener(v -> showDueDatePicker(selectedDueDateIso, dueDateTextView));

        final String[] selectedPdcDateIso = {null};
        if (pickPdcButton != null) {
            pickPdcButton.setOnClickListener(v -> showDueDatePicker(selectedPdcDateIso, pdcDateTextView));
        }

        TextWatcher amountWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                updateSplitPaymentDisplay(cashPaidEditText.getText().toString(), onlinePaidEditText.getText().toString(),
                        finalTotal, updateTotalSwitch.isChecked(), totalPaidText, debtTextView, dueDateContainer,
                        finalTotalTextView, upiId, shopName, upiQrContainer, upiQrImage);
            }
        };
        cashPaidEditText.addTextChangedListener(amountWatcher);
        onlinePaidEditText.addTextChangedListener(amountWatcher);

        updateTotalSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            updateSplitPaymentDisplay(cashPaidEditText.getText().toString(), onlinePaidEditText.getText().toString(),
                    finalTotal, isChecked, totalPaidText, debtTextView, dueDateContainer,
                    finalTotalTextView, upiId, shopName, upiQrContainer, upiQrImage);
        });

        updateSplitPaymentDisplay("", "", finalTotal, false, totalPaidText, debtTextView, dueDateContainer,
                finalTotalTextView, upiId, shopName, upiQrContainer, upiQrImage);

        Chip chipFullCash = dialog.findViewById(R.id.chip_preset_full_cash);
        Chip chipFullUpi = dialog.findViewById(R.id.chip_preset_full_upi);
        Chip chipSplitHalf = dialog.findViewById(R.id.chip_preset_split_half);
        Chip chipFullUdhar = dialog.findViewById(R.id.chip_preset_full_udhar);

        String fullAmtStr = formatPresetAmount(Math.max(0.0, finalTotal));
        double halfFirst = Math.round(Math.max(0.0, finalTotal) / 2.0);
        double halfSecond = Math.max(0.0, finalTotal - halfFirst);

        if (chipFullCash != null) {
            chipFullCash.setOnClickListener(v -> {
                updateTotalSwitch.setChecked(false);
                cashPaidEditText.setText(fullAmtStr);
                onlinePaidEditText.setText("");
            });
        }
        if (chipFullUpi != null) {
            chipFullUpi.setOnClickListener(v -> {
                updateTotalSwitch.setChecked(false);
                cashPaidEditText.setText("");
                onlinePaidEditText.setText(fullAmtStr);
            });
        }
        if (chipSplitHalf != null) {
            chipSplitHalf.setOnClickListener(v -> {
                updateTotalSwitch.setChecked(false);
                cashPaidEditText.setText(formatPresetAmount(halfFirst));
                onlinePaidEditText.setText(formatPresetAmount(halfSecond));
            });
        }
        if (chipFullUdhar != null) {
            chipFullUdhar.setOnClickListener(v -> {
                updateTotalSwitch.setChecked(false);
                cashPaidEditText.setText("");
                onlinePaidEditText.setText("");
                if (TextUtils.isEmpty(selectedDueDateIso[0])) {
                    showDueDatePicker(selectedDueDateIso, dueDateTextView);
                }
            });
        }


        cancelButton.setOnClickListener(v -> {
            Log.d(TAG, "Finalize dialog cancelled.");
            dialog.dismiss();
        });

        saveButton.setOnClickListener(v -> {
            Log.d(TAG, "Save button clicked in finalize dialog.");
            String cashPaidStr = cashPaidEditText.getText().toString().trim().replace(",", "");
            String onlinePaidStr = onlinePaidEditText.getText().toString().trim().replace(",", "");
            boolean updateBillTotal = updateTotalSwitch.isChecked();

            double cashPaid;
            double onlinePaid;
            try {
                cashPaid = cashPaidStr.isEmpty() ? 0.0 : Double.parseDouble(cashPaidStr);
                onlinePaid = onlinePaidStr.isEmpty() ? 0.0 : Double.parseDouble(onlinePaidStr);
            } catch (NumberFormatException e) {
                Toast.makeText(getContext(), R.string.toast_invalid_payment_format, Toast.LENGTH_SHORT).show();
                return;
            }
            BillingCalculator.SplitPaymentSummary split =
                    BillingCalculator.computeSplitPayment(finalTotal, cashPaid, onlinePaid, updateBillTotal);
            double totalPaid = split.totalPaid;

            double finalAmountToSave = split.effectiveBillTotal;
            double debtToAdd = split.debtToAdd;

            if (totalPaid <= BillingCalculator.EPSILON && !updateBillTotal && debtToAdd <= BillingCalculator.EPSILON) {
                Toast.makeText(getContext(), R.string.toast_enter_amount_received, Toast.LENGTH_SHORT).show();
                return;
            }

            if (debtToAdd > BillingCalculator.EPSILON && TextUtils.isEmpty(selectedDueDateIso[0])) {
                Toast.makeText(getContext(), R.string.toast_select_debt_due, Toast.LENGTH_SHORT).show();
                return;
            }

            // Create detailed payment string
            StringBuilder paymentDetailsBuilder = new StringBuilder();
            if (cashPaid > 0) paymentDetailsBuilder.append("Cash: ").append(currencyFormat.format(cashPaid));
            if (onlinePaid > 0) {
                if (paymentDetailsBuilder.length() > 0) paymentDetailsBuilder.append(", ");
                paymentDetailsBuilder.append("Online: ").append(currencyFormat.format(onlinePaid));
            }
            String detailedPaymentInfo = paymentDetailsBuilder.toString();

            String phone = phoneEditText.getText() == null ? "" : phoneEditText.getText().toString().trim();
            final double saveFinalAmountToSave = finalAmountToSave;
            final double saveGstPercent = gstPercent;
            final double saveDebtToAdd = debtToAdd;
            final String saveDebtDueDate = selectedDueDateIso[0];
            final String savePdcDate = selectedPdcDateIso[0];
            final double saveBilledAmount = split.effectiveBillTotal;
            final double saveAmountPaid = totalPaid;
            final String savePaymentDetails = detailedPaymentInfo;
            final String saveBillType = (billTypeToggleGroup != null && billTypeToggleGroup.getCheckedButtonId() == R.id.btn_type_gst) ? "GST" : "Estimate";
            final int editIdSnapshot = editingBillId;

            if (editIdSnapshot == -1 && !TextUtils.isEmpty(phone)) {
                databaseSystem.databaseExecutor.execute(() -> {
                    boolean looksDuplicate = dbHelper.hasRecentSimilarBillByPhone(phone, finalTotal, 10);
                    mainHandler.post(() -> {
                        if (!isAdded() || getContext() == null) return;
                        if (looksDuplicate) {
                            com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                                    .setTitle(R.string.gen_duplicate_bill_title)
                                    .setMessage(R.string.gen_duplicate_bill_msg)
                                    .setNegativeButton(R.string.action_cancel, null)
                                    .setPositiveButton(R.string.gen_save_anyway, (d, which) ->
                                            checkDebtLimitAndProceed(saveDebtToAdd, () -> {
                                                saveBillToDatabase(saveFinalAmountToSave, saveGstPercent, saveDebtToAdd, saveDebtDueDate, saveBilledAmount, saveAmountPaid, savePdcDate, savePaymentDetails, saveBillType);
                                                dialog.dismiss();
                                            })));
                        } else {
                            checkDebtLimitAndProceed(saveDebtToAdd, () -> {
                                saveBillToDatabase(saveFinalAmountToSave, saveGstPercent, saveDebtToAdd, saveDebtDueDate, saveBilledAmount, saveAmountPaid, savePdcDate, savePaymentDetails, saveBillType);
                                dialog.dismiss();
                            });
                        }
                    });
                });
                return;
            }

            checkDebtLimitAndProceed(saveDebtToAdd, () -> {
                saveBillToDatabase(saveFinalAmountToSave, saveGstPercent, saveDebtToAdd, saveDebtDueDate, saveBilledAmount, saveAmountPaid, savePdcDate, savePaymentDetails, saveBillType);
                dialog.dismiss();
            });
        });

        dialog.show();
        Log.d(TAG, "Finalize Bill dialog shown.");
    }

    private void updateSplitPaymentDisplay(String cashPaidStr, String onlinePaidStr, double originalTotal, boolean updateTotal,
                                           TextView totalPaidText, TextView debtTextView, LinearLayout dueDateContainer,
                                           TextView finalTotalTextView, String upiId, String shopName,
                                           View upiQrContainer, android.widget.ImageView upiQrImage) {
        double cash = BillingCalculator.parseSafeAmount(cashPaidStr);
        double online = BillingCalculator.parseSafeAmount(onlinePaidStr);
        BillingCalculator.SplitPaymentSummary split =
                BillingCalculator.computeSplitPayment(originalTotal, cash, online, updateTotal);
        double totalPaid = split.totalPaid;

        totalPaidText.setText(getString(R.string.finalize_total_paid_fmt, currencyFormat.format(totalPaid)));

        if (updateTotal) {
            debtTextView.setVisibility(View.GONE);
            dueDateContainer.setVisibility(View.GONE);
            finalTotalTextView.setText(getString(R.string.finalize_final_total_will_be_fmt, currencyFormat.format(totalPaid)));
            finalTotalTextView.setVisibility(View.VISIBLE);
        } else {
            finalTotalTextView.setVisibility(View.GONE);
            if (split.debtToAdd > BillingCalculator.EPSILON) {
                debtTextView.setText(getString(R.string.finalize_remaining_debt_fmt, currencyFormat.format(split.remainingDebt)));
                debtTextView.setVisibility(View.VISIBLE);
                dueDateContainer.setVisibility(View.VISIBLE);
            } else if (split.isCreditAdjustment) {
                debtTextView.setText(getString(R.string.finalize_extra_payment_credit_fmt, currencyFormat.format(Math.abs(split.remainingDebt))));
                debtTextView.setVisibility(View.VISIBLE);
                dueDateContainer.setVisibility(View.GONE);
            } else {
                debtTextView.setVisibility(View.GONE);
                dueDateContainer.setVisibility(View.GONE);
            }
        }

        // QR Code for the Online portion if any
        if (upiId != null && !upiId.isEmpty() && upiQrContainer != null && upiQrImage != null) {
            if (online <= BillingCalculator.EPSILON) {
                upiQrContainer.setVisibility(View.GONE);
            } else {
                upiQrContainer.setVisibility(View.VISIBLE);
                String qrAmountStr = String.format(Locale.US, "%.2f", online);
                android.graphics.Bitmap qr = QrCodeGenerator.generateUpiQrCode(upiId, shopName, qrAmountStr, "Jewelry Purchase");
                if (qr != null) upiQrImage.setImageBitmap(qr);
            }
        }
    }

    private void checkDebtLimitAndProceed(double newDebtToAdd, Runnable onProceed) {
        if (newDebtToAdd <= BillingCalculator.EPSILON || !isAdded() || getContext() == null) {
            onProceed.run();
            return;
        }
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        if (!sp.getBoolean(SettingsFragment.KEY_DEBT_LIMIT_WARNING_ENABLED, false)) {
            onProceed.run();
            return;
        }
        double limitAmount;
        try {
            String raw = sp.getString(SettingsFragment.KEY_DEBT_LIMIT_AMOUNT, "50000");
            limitAmount = Double.parseDouble(raw.trim().replace(",", ""));
        } catch (NumberFormatException e) {
            limitAmount = 50000.0;
        }
        if (limitAmount <= 0.0) {
            onProceed.run();
            return;
        }

        String phone = phoneEditText.getText() == null ? "" : phoneEditText.getText().toString().trim();
        String rawName = nameEditText.getText() == null ? "" : nameEditText.getText().toString().trim();
        String displayName = rawName.isEmpty() ? getString(R.string.gen_unnamed_customer) : rawName;
        final double finalLimit = limitAmount;

        if (TextUtils.isEmpty(phone)) {
            if (BillingCalculator.isDebtLimitExceeded(0.0, newDebtToAdd, finalLimit)) {
                showDebtLimitWarningDialog(displayName, 0.0, newDebtToAdd, finalLimit, onProceed);
            } else {
                onProceed.run();
            }
            return;
        }

        databaseSystem.databaseExecutor.execute(() -> {
            double existingDebt = 0.0;
            try (Cursor c = dbHelper.getCustomerByPhone(phone)) {
                if (c != null && c.moveToFirst()) {
                    int debtCol = c.getColumnIndex("debt");
                    if (debtCol != -1) {
                        existingDebt = c.getDouble(debtCol);
                    }
                }
            } catch (Exception ignored) {
            }
            final double fetchedDebt = existingDebt;
            mainHandler.post(() -> {
                if (!isAdded() || getContext() == null) return;
                if (BillingCalculator.isDebtLimitExceeded(fetchedDebt, newDebtToAdd, finalLimit)) {
                    showDebtLimitWarningDialog(displayName, fetchedDebt, newDebtToAdd, finalLimit, onProceed);
                } else {
                    onProceed.run();
                }
            });
        });
    }

    private void showDebtLimitWarningDialog(String name, double existingDebt, double newDebtToAdd, double limitAmount, Runnable onProceed) {
        double projectedDebt = existingDebt + newDebtToAdd;
        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.debt_limit_warning_title)
                .setMessage(getString(R.string.debt_limit_warning_msg_fmt,
                        name,
                        currencyFormat.format(existingDebt),
                        currencyFormat.format(newDebtToAdd),
                        currencyFormat.format(projectedDebt),
                        currencyFormat.format(limitAmount)))
                .setIcon(android.R.drawable.ic_dialog_alert)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.debt_limit_proceed_anyway, (d, which) -> onProceed.run()));
    }

    private void saveBillToDatabase(double finalTotalAmount, double gstPercent, double debtToAdd, String debtDueDateIso, double billedAmount, double paidAmount, String pdcDate, String customPaymentDetails, String billType) {
        Log.i(TAG, "Attempting to save bill with split payment details.");
        
        String name = nameEditText.getText().toString().trim();
        String phone = phoneEditText.getText().toString().trim();
        String village = villageEditText.getText().toString().trim();
        
        ArrayList<SelectedItem> itemsToSave = new ArrayList<>(selectedItemsList);
        ArrayList<ReturnItem> returnsToSave = new ArrayList<>(returnItemsList);
        boolean isReturnApplied = returnItemSwitch.isChecked();
        String kycPath = currentKycPhotoPath;
        int editIdSnapshot = editingBillId;

        databaseSystem.databaseExecutor.execute(() -> {
            try {
                if (editIdSnapshot != -1) {
                    dbHelper.deleteBillAndRevertEffects(editIdSnapshot);
                }

                long customerId = dbHelper.insertOrGetCustomer(name, phone, village);
                if (customerId == -1) return;

                if (kycPath != null) dbHelper.updateCustomer(customerId, name, village, dbHelper.getCustomerDebt(customerId), kycPath);

                double netDebtChange = billedAmount - paidAmount;
                boolean debtWasUpdated = false;
                if (Math.abs(netDebtChange) > BillingCalculator.EPSILON) {
                    int updatedRows = dbHelper.updateCustomerDebt(customerId, netDebtChange);
                    debtWasUpdated = updatedRows > 0;
                }

                List<ReturnItem> finalReturnItems = isReturnApplied ? returnsToSave : new ArrayList<>();
                double billDebtAmount = Math.max(0.0, billedAmount - paidAmount);
                String billDebtDueDate = billDebtAmount > BillingCalculator.EPSILON ? debtDueDateIso : null;
                Integer explicitId = (editIdSnapshot != -1) ? editIdSnapshot : null;

                String paymentMode = BillingCalculator.resolvePaymentMode(billType, customPaymentDetails);

                long billId = dbHelper.insertBill(explicitId, customerId, 0.0, 0.0, finalTotalAmount, gstPercent, paymentMode, customPaymentDetails, itemsToSave, finalReturnItems, billDebtDueDate, billDebtAmount, billedAmount, paidAmount, pdcDate, billType);

                if (billId != -1) {
                    for (SelectedItem item : itemsToSave) dbHelper.updateItemSoldStatus(item.getId(), true);
                    invalidateStockCache();
                    if (debtWasUpdated && Math.abs(netDebtChange) > 0.001) {
                        String debtNote;
                        if (itemsToSave.isEmpty() && !finalReturnItems.isEmpty() && netDebtChange < 0) {
                            debtNote = "Credit from returns";
                        } else if (netDebtChange > 0) {
                            debtNote = "Debt added from bill";
                        } else {
                            debtNote = "Credit adjustment";
                        }
                        dbHelper.insertDebtUpdate(customerId, billId, netDebtChange, dbHelper.getCustomerDebt(customerId), billedAmount, paidAmount, billDebtDueDate, debtNote);
                    }
                    mainHandler.post(() -> {
                        if (isAdded() && getContext() != null) {
                            Toast.makeText(getContext(), getString(R.string.toast_bill_generated_fmt, (int) billId), Toast.LENGTH_SHORT).show();
                            autoShareBillViaWhatsApp((int) billId, phone);
                            clearForm();
                            if (getActivity() != null) getActivity().invalidateOptionsMenu();
                        }
                    });
                }
            } catch (Exception e) {
                Log.e(TAG, "Critical error saving bill", e);
            }
        });
    }

    private void showDueDatePicker(String[] selectedDueDateIso, TextView dueDateTextView) {
        final Calendar now = Calendar.getInstance();
        DatePickerDialog pickerDialog = new DatePickerDialog(requireContext(), (view, year, month, dayOfMonth) -> {
            Calendar selected = Calendar.getInstance();
            selected.set(Calendar.YEAR, year);
            selected.set(Calendar.MONTH, month);
            selected.set(Calendar.DAY_OF_MONTH, dayOfMonth);
            SimpleDateFormat isoFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            SimpleDateFormat displayFormat = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
            selectedDueDateIso[0] = isoFormat.format(selected.getTime());
            dueDateTextView.setText(getString(R.string.finalize_due_date_fmt, displayFormat.format(selected.getTime())));
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));
        pickerDialog.getDatePicker().setMinDate(System.currentTimeMillis() - 1000);
        com.example.billgenerator.security.ScreenSecurityHelper.showSecureDialog(pickerDialog);
    }

    private void autoShareBillViaWhatsApp(int billId, String phoneNumber) {
        final Context appContext = getContext() != null ? getContext().getApplicationContext() : null;
        if (appContext == null) return;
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
                String message = shopPrefs.getString("whatsapp_note", getString(R.string.bill_default_whatsapp_msg));
                Uri pdfUri = FileProvider.getUriForFile(appContext, "com.example.billgenerator.provider", pdfFile);

                String digits = targetPhone != null ? targetPhone.replaceAll("[^0-9]", "") : "";
                String normalizedPhone = digits;
                if (digits.length() == 10) normalizedPhone = "91" + digits;
                else if (digits.length() == 11 && digits.startsWith("0")) normalizedPhone = "91" + digits.substring(1);
                final String finalNormalizedPhone = normalizedPhone;

                mainHandler.post(() -> {
                    if (!isAdded() || getContext() == null) return;
                    Intent shareIntent = new Intent(Intent.ACTION_SEND);
                    shareIntent.setType("application/pdf");
                    shareIntent.putExtra(Intent.EXTRA_STREAM, pdfUri);
                    shareIntent.putExtra(Intent.EXTRA_TEXT, message);
                    shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                    if (!finalNormalizedPhone.isEmpty()) {
                        shareIntent.setPackage("com.whatsapp");
                        shareIntent.putExtra("jid", finalNormalizedPhone + "@s.whatsapp.net");
                    }
                    try {
                        startActivity(Intent.createChooser(shareIntent, getString(R.string.chooser_send_bill_whatsapp)));
                    } catch (Exception ex) {
                        Toast.makeText(getContext(), R.string.toast_bill_autoshare_failed, Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error in auto-sharing bill", e);
                mainHandler.post(() -> {
                    if (isAdded() && getContext() != null) {
                        Toast.makeText(getContext(), R.string.toast_bill_autoshare_failed, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void confirmClearForm() {
        if (selectedItemsList.isEmpty() && nameEditText.getText().toString().isEmpty()) {
            clearForm();
            return;
        }

        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(new AlertDialog.Builder(requireContext())
                .setTitle(R.string.gen_clear_all_title)
                .setMessage(R.string.gen_clear_all_msg)
                .setPositiveButton(R.string.gen_clear_action, (dialog, which) -> {
                    if (editingBillId == -1 && !reservedDraftItemIds.isEmpty()) {
                        Set<Integer> toRevert = new HashSet<>(reservedDraftItemIds);
                        databaseSystem.databaseExecutor.execute(() -> {
                            for (int id : toRevert) {
                                dbHelper.updateItemSoldStatus(id, false);
                            }
                            invalidateStockCache();
                        });
                    }
                    reservedDraftItemIds.clear();
                    clearForm();
                    if (getActivity() != null) getActivity().invalidateOptionsMenu();
                    Toast.makeText(getContext(), R.string.toast_form_cleared, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    @SuppressLint("NotifyDataSetChanged")
    private void clearForm() {
        Log.d(TAG, "Clearing the form.");
        
        // IMPORTANT: If we were editing a bill or a draft was loaded, 
        // we should NOT mark items as unsold here automatically,
        // UNLESS the user explicitly canceled.
        // For simple clear, if items were marked sold in DB, they stay sold.

        editingBillId = -1;
        setCustomerCardCollapsed(false);
        if (generateBillButton != null) generateBillButton.setText(R.string.bill_gen_btn_finalize);

        if(nameEditText != null) nameEditText.setText("");
        if(phoneEditText != null) phoneEditText.setText("");
        if(villageEditText != null) villageEditText.setText("");
        if(manualTotalEditText != null) manualTotalEditText.setText("");
        if(gstSwitch != null) gstSwitch.setChecked(false);
        if(gstPercentageEditText != null) gstPercentageEditText.setText("");
        if(paymentModeToggleGroup != null) paymentModeToggleGroup.check(R.id.btn_payment_cash);
        if(paymentDetailsLayout != null) paymentDetailsLayout.setVisibility(View.GONE);
        if(paymentDetailsEditText != null) paymentDetailsEditText.setText("");
        if(returnItemSwitch != null) returnItemSwitch.setChecked(false);
        if(returnItemTypeToggleGroup != null) returnItemTypeToggleGroup.check(R.id.btn_return_gold);
        setupBillTypeToggle();
        currentKycPhotoPath = null;
        if (kycImageView != null) {
            kycImageView.setImageResource(android.R.drawable.ic_menu_camera);
            kycImageView.setPadding(16, 16, 16, 16);
        }
        loadSettingsAndApplyVisibility();
        reservedDraftItemIds.clear();
        selectedItemsList.clear();
        returnItemsList.clear();
        if(selectedItemAdapter != null) selectedItemAdapter.notifyDataSetChanged();
        if(returnItemAdapter != null) returnItemAdapter.notifyDataSetChanged();
        updateSelectedItemsEmptyState();
        updateReturnSummaryUi();

        View currentFocus = getActivity() != null ? getActivity().getCurrentFocus() : null;
        if (currentFocus != null) {
            currentFocus.clearFocus();
        }

        if (customerLookupHint != null) {
            customerLookupHint.setVisibility(View.GONE);
            customerLookupHint.setText("");
        }
        loadRecentCustomerChips();
    }

    private static class CustomerSuggestion {
        final int id;
        final String name;
        final String phone;
        final String village;
        final double debt;

        CustomerSuggestion(int id, String name, String phone, String village, double debt) {
            this.id = id;
            this.name = name;
            this.phone = phone;
            this.village = village;
            this.debt = debt;
        }
    }

    private void startBarcodeScanning() {
        if (scanner == null) {
            Log.e(TAG, "Barcode scanner not initialized");
            return;
        }

        // Camera permission check (kept as a fallback for specific devices)
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingCameraAction = PendingCameraAction.SCAN;
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
            return;
        }

        // Ensure the barcode module is installed via Google Play Services
        ModuleInstallClient moduleInstallClient = ModuleInstall.getClient(requireContext());
        moduleInstallClient
                .areModulesAvailable(scanner)
                .addOnSuccessListener(response -> {
                    if (response.areModulesAvailable()) {
                        performScan();
                    } else {
                        Log.d(TAG, "Barcode module not available, requesting installation");
                        ModuleInstallRequest moduleInstallRequest = ModuleInstallRequest.newBuilder()
                                .addApi(scanner)
                                .build();
                        
                        moduleInstallClient.installModules(moduleInstallRequest)
                                .addOnSuccessListener(installResponse -> {
                                    if (installResponse.areModulesAlreadyInstalled()) {
                                        performScan();
                                    } else {
                                        Toast.makeText(getContext(), R.string.toast_scanner_downloading, Toast.LENGTH_LONG).show();
                                    }
                                })
                                .addOnFailureListener(e -> {
                                    Log.e(TAG, "Module installation failed", e);
                                    Toast.makeText(getContext(), getString(R.string.toast_scanner_install_failed_fmt, e.getMessage()), Toast.LENGTH_SHORT).show();
                                });
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Module check failed, attempting scan anyway", e);
                    performScan();
                });
    }

    private void performScan() {
        if (scanner == null) return;

        scanner.startScan()
                .addOnSuccessListener(barcode -> {
                    String rawValue = barcode.getRawValue();
                    if (rawValue != null) {
                        processScannedBarcode(rawValue);
                    }
                })
                .addOnCanceledListener(() -> Log.d(TAG, "Barcode scanning canceled"))
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Barcode scanning failed", e);
                    int errorCode = -1;
                    if (e instanceof com.google.android.gms.common.api.ApiException) {
                        errorCode = ((com.google.android.gms.common.api.ApiException) e).getStatusCode();
                    }
                    
                    String userMessage;
                    if (errorCode == 17) {
                        userMessage = getString(R.string.gen_scanner_err_17);
                    } else if (errorCode == 16) {
                        userMessage = getString(R.string.gen_scanner_err_16);
                    } else if (errorCode == 7) {
                        userMessage = getString(R.string.gen_scanner_err_7);
                    } else if (errorCode == 13) {
                        userMessage = getString(R.string.gen_scanner_err_13);
                    } else {
                        userMessage = getString(R.string.gen_scanner_err_generic_fmt, e.getMessage());
                    }
                    
                    if (isAdded()) {
                        Toast.makeText(getContext(), userMessage, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void processScannedBarcode(String barcode) {
        String cleanBarcode = BarcodeUtils.normalize(barcode);
        if (cleanBarcode == null || !isAdded() || getContext() == null) return;

        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        if (sp.getBoolean("enable_barcode_beep", true)) {
            try {
                if (beepGenerator == null) {
                    beepGenerator = new android.media.ToneGenerator(android.media.AudioManager.STREAM_ALARM, 100);
                }
                beepGenerator.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 150);
            } catch (Exception e) {
                Log.e(TAG, "Error playing barcode beep", e);
            }
        }

        Log.d(TAG, "Processing barcode: " + cleanBarcode);
        databaseSystem.databaseExecutor.execute(() -> {
            Item item = dbHelper.findItemByBarcode(cleanBarcode);
            Item soldItem = (item == null) ? dbHelper.findSoldItemByBarcode(cleanBarcode) : null;

            mainHandler.post(() -> {
                if (!isAdded() || getContext() == null) return;
                if (item != null) {
                    boolean alreadyAdded = false;
                    for (SelectedItem si : selectedItemsList) {
                        if (si.getId() == item.getId()) {
                            alreadyAdded = true;
                            break;
                        }
                    }

                    if (alreadyAdded) {
                        Toast.makeText(getContext(), R.string.toast_item_already_in_bill, Toast.LENGTH_SHORT).show();
                    } else {
                        selectedItemsList.add(new SelectedItem(item.getId(), item.getName(), item.getWeight(), item.getType()));
                        if (selectedItemAdapter != null) {
                            selectedItemAdapter.notifyItemInserted(selectedItemsList.size() - 1);
                            selectedItemsRecyclerView.smoothScrollToPosition(selectedItemsList.size() - 1);
                        }
                        updateSelectedItemsEmptyState();
                        Toast.makeText(getContext(), getString(R.string.toast_added_item_fmt, item.getName()), Toast.LENGTH_SHORT).show();
                    }
                } else if (soldItem != null) {
                    Log.w(TAG, "Scanned barcode belongs to already sold item: " + cleanBarcode);
                    Toast.makeText(getContext(),
                            getString(R.string.toast_scanned_already_sold_fmt, soldItem.getName(), cleanBarcode),
                            Toast.LENGTH_LONG).show();
                } else {
                    Log.w(TAG, "No item found in database for barcode: " + cleanBarcode);
                    showScannedBarcodeNotFoundDialog(cleanBarcode);
                }
            });
        });
    }

    private void showScannedBarcodeNotFoundDialog(String scannedBarcode) {
        if (!isAdded() || getContext() == null) return;
        com.example.billgenerator.security.ScreenSecurityHelper.showSecureAlertDialog(
                new AlertDialog.Builder(requireContext())
                        .setTitle(R.string.bill_gen_barcode_not_found_title)
                        .setMessage(getString(R.string.bill_gen_barcode_not_found_msg, scannedBarcode))
                        .setPositiveButton(R.string.bill_gen_add_and_include_btn, (d, w) -> showQuickAddAndIncludeDialog(scannedBarcode))
                        .setNegativeButton(R.string.action_cancel, null)
        );
    }

    private void showQuickAddAndIncludeDialog(String prefillBarcode) {
        if (!isAdded() || getContext() == null) return;
        final BottomSheetDialog dialog = createBottomSheetDialog(R.layout.add_item_dialog);

        final TextView title = dialog.findViewById(R.id.dialog_title);
        final EditText editName = dialog.findViewById(R.id.edit_item_name);
        final EditText editWeight = dialog.findViewById(R.id.edit_item_weight);
        final EditText editBarcode = dialog.findViewById(R.id.edit_item_barcode);
        final TextInputLayout barcodeLayout = dialog.findViewById(R.id.layout_item_barcode);
        final RadioGroup typeGroup = dialog.findViewById(R.id.radio_group_type);
        Button saveButton = dialog.findViewById(R.id.save_item_button);

        if (title != null) title.setText(R.string.stock_add_dialog_title);
        if (editBarcode != null && prefillBarcode != null) {
            editBarcode.setText(prefillBarcode);
        }
        if (barcodeLayout != null) {
            barcodeLayout.setEndIconVisible(false);
        }
        if (saveButton != null) {
            saveButton.setText(R.string.bill_gen_add_and_include_btn);
            saveButton.setOnClickListener(v -> {
                String name = editName != null && editName.getText() != null ? editName.getText().toString().trim() : "";
                String weightStr = editWeight != null && editWeight.getText() != null ? editWeight.getText().toString().trim() : "";
                String barcodeText = editBarcode != null && editBarcode.getText() != null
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
                    int selectedTypeId = typeGroup != null ? typeGroup.getCheckedRadioButtonId() : -1;
                    if (selectedTypeId == -1) {
                        Toast.makeText(getContext(), R.string.toast_select_metal_type, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String type = (selectedTypeId == R.id.radio_gold) ? "Gold" : "Silver";

                    databaseSystem.databaseExecutor.execute(() -> {
                        long newId = dbHelper.insertItem(name, weight, type, barcodeText, false);
                        invalidateStockCache();
                        mainHandler.post(() -> {
                            if (!isAdded()) return;
                            if (newId > 0) {
                                selectedItemsList.add(new SelectedItem((int) newId, name, weight, type));
                                if (selectedItemAdapter != null) {
                                    selectedItemAdapter.notifyItemInserted(selectedItemsList.size() - 1);
                                    selectedItemsRecyclerView.smoothScrollToPosition(selectedItemsList.size() - 1);
                                }
                                updateSelectedItemsEmptyState();
                                Toast.makeText(getContext(), getString(R.string.toast_added_item_fmt, name), Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(getContext(), getString(R.string.toast_scanned_not_found_fmt, String.valueOf(barcodeText)), Toast.LENGTH_SHORT).show();
                            }
                            dialog.dismiss();
                        });
                    });
                } catch (NumberFormatException e) {
                    Toast.makeText(getContext(), R.string.toast_invalid_weight_format, Toast.LENGTH_SHORT).show();
                }
            });
        }

        dialog.show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
        if (reusableAddItemDialog != null && reusableAddItemDialog.isShowing()) {
            reusableAddItemDialog.dismiss();
        }
        reusableAddItemDialog = null;
        addItemAdapter = null;
        if (beepGenerator != null) {
            beepGenerator.release();
            beepGenerator = null;
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
    }

    @Override
    public void onResume() {
        super.onResume();
        Log.d(TAG, "onResume called");
        if (getActivity() != null) getActivity().invalidateOptionsMenu();
        updateClipboardPhoneChip();
    }

    private void updateClipboardPhoneChip() {
        if (billClipboardChip == null || phoneEditText == null || getContext() == null || !isAdded()) {
            return;
        }
        String currentPhone = phoneEditText.getText() == null ? "" : phoneEditText.getText().toString().trim();
        String copiedPhone = ClipboardPhoneHelper.getCopiedPhoneIfAny(requireContext());
        if (copiedPhone.isEmpty() || !currentPhone.isEmpty()) {
            billClipboardChip.setVisibility(View.GONE);
            return;
        }
        billClipboardChip.setVisibility(View.VISIBLE);
        billClipboardChip.setText(getString(R.string.clipboard_use_number_fmt, copiedPhone));
        billClipboardChip.setOnClickListener(v -> {
            phoneEditText.setText(copiedPhone, false);
            phoneEditText.setSelection(copiedPhone.length());
            lookupCustomerByPhone();
            billClipboardChip.setVisibility(View.GONE);
        });
    }



    @SuppressLint("SetTextI18n")
    public void loadBillForEditing(int billId) {
        if (nameEditText == null) {
            Log.d(TAG, "Views not ready, queuing bill load: " + billId);
            this.pendingEditBillId = billId;
            return;
        }

        this.editingBillId = billId;
        Log.d(TAG, "Loading bill for editing: " + billId);
        
        clearForm(); // Reset everything first
        this.editingBillId = billId; // Set it back after clear

        Cursor billCursor = dbHelper.getBillDetails(billId);
        if (billCursor != null) {
            try {
                if (billCursor.moveToFirst()) {
                    String name = billCursor.getString(billCursor.getColumnIndexOrThrow("name"));
                    String phone = billCursor.getString(billCursor.getColumnIndexOrThrow("phone"));
                    int villageIdx = billCursor.getColumnIndex("village");
                    String village = villageIdx != -1 ? billCursor.getString(villageIdx) : "";
                    double total = billCursor.getDouble(billCursor.getColumnIndexOrThrow("total_amount"));
                    double gst = billCursor.getDouble(billCursor.getColumnIndexOrThrow("gst_percent"));
                    String payMode = billCursor.getString(billCursor.getColumnIndexOrThrow("payment_mode"));
                    String payDetails = billCursor.getString(billCursor.getColumnIndexOrThrow("payment_details"));
                    String billType = billCursor.getString(billCursor.getColumnIndexOrThrow("bill_type"));

                    if ("GST".equalsIgnoreCase(billType)) {
                        billTypeToggleGroup.check(R.id.btn_type_gst);
                        gstSwitch.setVisibility(View.VISIBLE);
                    } else {
                        billTypeToggleGroup.check(R.id.btn_type_estimate);
                        gstSwitch.setVisibility(View.GONE);
                    }

                    nameEditText.setText(name, false);
                    phoneEditText.setText(phone, false);
                    villageEditText.setText(village != null ? village : "");
                    setCustomerCardCollapsed(true);

                    if (gst > 0) {
                        gstSwitch.setChecked(true);
                        gstPercentageEditText.setText(String.format(Locale.US, "%.2f", gst));
                    }

                    if (payMode != null && (payMode.contains("Online") || payMode.contains("Split"))) {
                        if (paymentModeToggleGroup != null) paymentModeToggleGroup.check(R.id.btn_payment_online);
                        if (paymentDetailsLayout != null) paymentDetailsLayout.setVisibility(View.VISIBLE);
                        if (paymentDetailsEditText != null) {
                            paymentDetailsEditText.setText(payDetails != null ? payDetails : "");
                            paymentDetailsEditText.setVisibility(View.VISIBLE);
                        }
                    } else {
                        if (paymentModeToggleGroup != null) paymentModeToggleGroup.check(R.id.btn_payment_cash);
                        if (paymentDetailsLayout != null) paymentDetailsLayout.setVisibility(View.GONE);
                    }

                    // Load items
                    try (Cursor itemCursor = dbHelper.getItemsForBill(billId)) {
                        if (itemCursor != null) {
                            selectedItemsList.clear();
                            while (itemCursor.moveToNext()) {
                                int itemId = itemCursor.getInt(itemCursor.getColumnIndexOrThrow("id"));
                                String itemName = itemCursor.getString(itemCursor.getColumnIndexOrThrow("name"));
                                double itemWeight = itemCursor.getDouble(itemCursor.getColumnIndexOrThrow("weight"));
                                String itemType = itemCursor.getString(itemCursor.getColumnIndexOrThrow("type"));
                                selectedItemsList.add(new SelectedItem(itemId, itemName, itemWeight, itemType));
                            }
                            selectedItemAdapter.notifyDataSetChanged();
                            updateSelectedItemsEmptyState();
                        }
                    }

                    // Load return items and compute deduction so manualTotalEditText keeps original pre-deduction total
                    double returnDeductionSum = 0.0;
                    try (Cursor returnCursor = dbHelper.getReturnItemsForBill(billId)) {
                        if (returnCursor != null) {
                            returnItemsList.clear();
                            while (returnCursor.moveToNext()) {
                                String rType = returnCursor.getString(returnCursor.getColumnIndexOrThrow("return_type"));
                                double rWeight = returnCursor.getDouble(returnCursor.getColumnIndexOrThrow("return_weight"));
                                double rDeduct = returnCursor.getDouble(returnCursor.getColumnIndexOrThrow("return_deduct_amount"));
                                returnItemsList.add(new ReturnItem(rType, rWeight, rDeduct));
                                returnDeductionSum += rDeduct;
                            }
                            if (!returnItemsList.isEmpty()) {
                                returnItemSwitch.setChecked(true);
                                returnItemDetailsLayout.setVisibility(View.VISIBLE);
                                returnItemAdapter.notifyDataSetChanged();
                            }
                        }
                    }

                    boolean isReturnBill = "Return".equalsIgnoreCase(billType)
                            || (selectedItemsList.isEmpty() && !returnItemsList.isEmpty() && total < 0);
                    if (isReturnBill) {
                        billTypeToggleGroup.check(R.id.btn_type_return_only);
                        applyBillModeUi(R.id.btn_type_return_only);
                    } else {
                        double originalManualTotal = total + returnDeductionSum;
                        manualTotalEditText.setText(String.format(Locale.US, "%.2f", originalManualTotal));
                        applyBillModeUi(billTypeToggleGroup.getCheckedButtonId());
                    }
                    updateReturnSummaryUi();

                    if (getActivity() != null) getActivity().invalidateOptionsMenu();
                    Toast.makeText(getContext(), getString(R.string.toast_editing_bill_fmt, billId), Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                Log.e(TAG, "Error loading bill for edit", e);
            } finally {
                billCursor.close();
            }
        }
    }

    public void openReturnOnlyMode() {
        if (billTypeToggleGroup == null) {
            pendingReturnOnlyMode = true;
            return;
        }
        clearForm();
        billTypeToggleGroup.check(R.id.btn_type_return_only);
        applyBillModeUi(R.id.btn_type_return_only);
    }

    public void applyPendingPrefill(com.example.billgenerator.models.PendingBillPrefill prefill) {
        if (prefill == null) return;
        if (nameEditText == null || billTypeToggleGroup == null) {
            pendingPrefill = prefill;
            return;
        }
        clearForm();
        if (prefill.openReturnOnlyMode) {
            billTypeToggleGroup.check(R.id.btn_type_return_only);
            applyBillModeUi(R.id.btn_type_return_only);
        } else if (prefill.includeGst) {
            billTypeToggleGroup.check(R.id.btn_type_gst);
            applyBillModeUi(R.id.btn_type_gst);
            gstSwitch.setChecked(true);
            if (prefill.gstPercent > 0) {
                gstPercentageEditText.setText(String.format(Locale.US, "%.2f", prefill.gstPercent));
            }
        } else {
            billTypeToggleGroup.check(R.id.btn_type_estimate);
            applyBillModeUi(R.id.btn_type_estimate);
        }

        applyingSuggestion = true;
        if (!TextUtils.isEmpty(prefill.customerName)) {
            nameEditText.setText(prefill.customerName, false);
        }
        if (!TextUtils.isEmpty(prefill.customerPhone)) {
            phoneEditText.setText(prefill.customerPhone, false);
        }
        if (!TextUtils.isEmpty(prefill.customerVillage)) {
            villageEditText.setText(prefill.customerVillage);
        }
        applyingSuggestion = false;

        if (!TextUtils.isEmpty(prefill.customerPhone)) {
            lookupCustomerByPhone();
        }

        if (!prefill.openReturnOnlyMode && prefill.manualTotal > 0.001) {
            manualTotalEditText.setText(String.format(Locale.US, "%.2f", prefill.manualTotal));
        }

        if (prefill.returnItem != null) {
            returnItemSwitch.setChecked(true);
            returnItemDetailsLayout.setVisibility(View.VISIBLE);
            returnItemsList.add(prefill.returnItem);
            if (returnItemAdapter != null) {
                returnItemAdapter.notifyItemInserted(returnItemsList.size() - 1);
            }
            updateReturnSummaryUi();
        }

        if (!TextUtils.isEmpty(prefill.sourceNote) && getContext() != null) {
            Toast.makeText(getContext(), prefill.sourceNote, Toast.LENGTH_SHORT).show();
        }
    }
}
