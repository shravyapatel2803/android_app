package com.example.billgenerator.fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.os.LocaleListCompat;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;

import com.example.billgenerator.MainActivity;
import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.security.ScreenSecurityHelper;
import com.example.billgenerator.security.SubscriptionDialogHelper;
import com.example.billgenerator.security.SubscriptionLicenseCodec;
import com.example.billgenerator.security.SubscriptionManager;
import com.example.billgenerator.utils.LiveMetalRateManager;
import com.example.billgenerator.utils.LocaleHelper;
import com.example.billgenerator.workers.AutoBackupWorker;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;

public class SettingsFragment extends Fragment {

    private TextView valAppLanguage, valPdfLanguage, valFontSize, valSearchPriority, valDefaultBillType, valAutoBackup;
    private TextView valTermsConditions, valDebtLimitAmount;
    private View rowAppLanguage, rowPdfLanguage, rowFontSize, rowSearchPriority, rowDefaultBillType, rowAutoBackup;
    private View rowTermsConditions, rowDebtLimitAmount, rowRestorePdfs;
    private View restoreOldBackupRow, archiveBillsRow, openRecycleBinRow;

    private MaterialSwitch pdcSwitch, photoSwitch, screenSecuritySwitch, privacySwitch, barcodeBeepSwitch, autoLiveRatesSwitch, debtLimitWarningSwitch;
    private TextView lastAutoBackupText, archiveSummaryText, recycleSummaryText;
    private TextView subPlanTitleText, subPlanDetailText, subDeviceIdText;
    private Button runBackupNowButton;
    private Button subCopyIdButton, subEnterOtpButton, subRequestOtpButton, subDebugResetButton;

    private SharedPreferences sharedPrefs;
    private databaseSystem dbHelper;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean suppressSwitchCallbacks = false;

    private static final String PREFS_NAME = "app_settings_prefs";
    public static final String KEY_DEBT_LIMIT_WARNING_ENABLED = "debt_limit_warning_enabled";
    public static final String KEY_DEBT_LIMIT_AMOUNT = "debt_limit_amount";

    private static final String[] LANGUAGE_KEYS = {"English", "Hindi", "Gujarati"};
    private static final String[] FONT_SIZE_KEYS = {"Small", "Normal", "Large", "Extra Large"};
    private static final String[] SEARCH_PRIORITY_KEYS = {"Name first", "Phone first"};
    private static final String[] BILL_TYPE_KEYS = {"Estimate Bill", "GST Bill"};
    private static final String[] AUTO_BACKUP_KEYS = {
            AutoBackupWorker.FREQ_OFF,
            AutoBackupWorker.FREQ_DAILY,
            AutoBackupWorker.FREQ_WEEKLY
    };

    private String[] languageLabels;
    private String[] fontSizeLabels;
    private String[] searchPriorityLabels;
    private String[] billTypeLabels;
    private String[] autoBackupLabels;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        sharedPrefs = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        dbHelper = databaseSystem.getInstance(requireContext());

        rowAppLanguage = view.findViewById(R.id.row_app_language);
        rowPdfLanguage = view.findViewById(R.id.row_pdf_language);
        rowFontSize = view.findViewById(R.id.row_font_size);
        rowSearchPriority = view.findViewById(R.id.row_search_priority);
        rowDefaultBillType = view.findViewById(R.id.row_default_bill_type);
        rowAutoBackup = view.findViewById(R.id.row_auto_backup);
        rowTermsConditions = view.findViewById(R.id.row_terms_conditions);
        rowDebtLimitAmount = view.findViewById(R.id.row_debt_limit_amount);
        rowRestorePdfs = view.findViewById(R.id.row_restore_pdfs);

        valAppLanguage = view.findViewById(R.id.val_app_language);
        valPdfLanguage = view.findViewById(R.id.val_pdf_language);
        valFontSize = view.findViewById(R.id.val_font_size);
        valSearchPriority = view.findViewById(R.id.val_search_priority);
        valDefaultBillType = view.findViewById(R.id.val_default_bill_type);
        valAutoBackup = view.findViewById(R.id.val_auto_backup);
        valTermsConditions = view.findViewById(R.id.val_terms_conditions);
        valDebtLimitAmount = view.findViewById(R.id.val_debt_limit_amount);

        pdcSwitch = view.findViewById(R.id.switch_enable_pdc);
        photoSwitch = view.findViewById(R.id.switch_customer_photo);
        screenSecuritySwitch = view.findViewById(R.id.switch_screen_security);
        privacySwitch = view.findViewById(R.id.switch_privacy_mode);
        barcodeBeepSwitch = view.findViewById(R.id.switch_barcode_beep);
        autoLiveRatesSwitch = view.findViewById(R.id.switch_auto_live_rates);
        debtLimitWarningSwitch = view.findViewById(R.id.switch_debt_limit_warning);

        lastAutoBackupText = view.findViewById(R.id.text_last_auto_backup);
        runBackupNowButton = view.findViewById(R.id.btn_run_auto_backup_now);
        restoreOldBackupRow = view.findViewById(R.id.btn_restore_old_backup);
        archiveBillsRow = view.findViewById(R.id.btn_archive_settled_bills);
        archiveSummaryText = view.findViewById(R.id.text_archive_summary);
        openRecycleBinRow = view.findViewById(R.id.btn_open_recycle_bin);
        recycleSummaryText = view.findViewById(R.id.text_recycle_summary);

        subPlanTitleText = view.findViewById(R.id.settings_sub_plan_title);
        subPlanDetailText = view.findViewById(R.id.settings_sub_plan_detail);
        subDeviceIdText = view.findViewById(R.id.settings_sub_device_id);
        subCopyIdButton = view.findViewById(R.id.settings_sub_copy_id_btn);
        subEnterOtpButton = view.findViewById(R.id.settings_sub_enter_otp_btn);
        subRequestOtpButton = view.findViewById(R.id.settings_sub_request_otp_btn);
        subDebugResetButton = view.findViewById(R.id.settings_sub_debug_reset_btn);

        initOptionLabels();
        bindSubscriptionCard();
        loadSettings();
        wireAutoSaveControls();

        runBackupNowButton.setOnClickListener(v -> runAutoBackupNow());
        if (restoreOldBackupRow != null) {
            restoreOldBackupRow.setOnClickListener(v -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openRestoreBackupPicker();
                }
            });
        }
        if (rowRestorePdfs != null) {
            rowRestorePdfs.setOnClickListener(v -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openPdfRestoreFromSettings();
                }
            });
        }
        if (archiveBillsRow != null) {
            archiveBillsRow.setOnClickListener(v -> showArchiveSettledBillsSheet());
        }
        if (openRecycleBinRow != null) {
            openRecycleBinRow.setOnClickListener(v -> showRecycleBinSheet());
        }
        refreshMaintenanceCounts();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshSubscriptionCard();
        refreshMaintenanceCounts();
    }

    private void initOptionLabels() {
        languageLabels = new String[]{
                getString(R.string.lang_english),
                getString(R.string.lang_hindi),
                getString(R.string.lang_gujarati)
        };
        fontSizeLabels = new String[]{
                getString(R.string.font_small),
                getString(R.string.font_normal),
                getString(R.string.font_large),
                getString(R.string.font_extra_large)
        };
        searchPriorityLabels = new String[]{
                getString(R.string.search_priority_name),
                getString(R.string.search_priority_phone)
        };
        billTypeLabels = new String[]{
                getString(R.string.bill_type_estimate),
                getString(R.string.bill_type_gst)
        };
        autoBackupLabels = new String[]{
                getString(R.string.auto_backup_off),
                getString(R.string.auto_backup_daily),
                getString(R.string.auto_backup_weekly)
        };
    }

    private void loadSettings() {
        suppressSwitchCallbacks = true;

        String appLangKey = LocaleHelper.normalizeLanguageKey(sharedPrefs.getString("app_language", "English"));
        String pdfLangKey = LocaleHelper.normalizeLanguageKey(sharedPrefs.getString("pdf_language", "English"));
        String fontKey = sharedPrefs.getString("font_size", "Normal");
        String priorityKey = sharedPrefs.getString("search_priority", "Name first");
        String billTypeKey = sharedPrefs.getString("default_bill_type", "Estimate Bill");
        String backupFreqKey = sharedPrefs.getString(AutoBackupWorker.KEY_AUTO_BACKUP_FREQ, AutoBackupWorker.FREQ_OFF);

        valAppLanguage.setText(labelForKey(appLangKey, LANGUAGE_KEYS, languageLabels));
        valPdfLanguage.setText(labelForKey(pdfLangKey, LANGUAGE_KEYS, languageLabels));
        valFontSize.setText(labelForKey(fontKey, FONT_SIZE_KEYS, fontSizeLabels));
        valSearchPriority.setText(labelForKey(priorityKey, SEARCH_PRIORITY_KEYS, searchPriorityLabels));
        valDefaultBillType.setText(labelForKey(billTypeKey, BILL_TYPE_KEYS, billTypeLabels));
        valAutoBackup.setText(labelForKey(backupFreqKey, AUTO_BACKUP_KEYS, autoBackupLabels));

        pdcSwitch.setChecked(sharedPrefs.getBoolean("enable_pdc", true));
        photoSwitch.setChecked(sharedPrefs.getBoolean("enable_customer_photo", true));
        screenSecuritySwitch.setChecked(sharedPrefs.getBoolean("enable_screen_security", true));
        privacySwitch.setChecked(sharedPrefs.getBoolean("enable_privacy_mode", false));
        barcodeBeepSwitch.setChecked(sharedPrefs.getBoolean("enable_barcode_beep", true));
        autoLiveRatesSwitch.setChecked(sharedPrefs.getBoolean(LiveMetalRateManager.KEY_AUTO_LIVE_RATES, true));

        boolean debtLimitEnabled = sharedPrefs.getBoolean(KEY_DEBT_LIMIT_WARNING_ENABLED, false);
        debtLimitWarningSwitch.setChecked(debtLimitEnabled);
        rowDebtLimitAmount.setVisibility(debtLimitEnabled ? View.VISIBLE : View.GONE);
        String limitVal = sharedPrefs.getString(KEY_DEBT_LIMIT_AMOUNT, "50000");
        valDebtLimitAmount.setText(getString(R.string.settings_debt_limit_fmt, limitVal));

        String terms = sharedPrefs.getString("pdf_terms", getString(R.string.default_pdf_terms));
        valTermsConditions.setText(TextUtils.isEmpty(terms) ? getString(R.string.settings_terms_not_set) : terms);

        updateLastBackupLabel();
        suppressSwitchCallbacks = false;
    }

    private void wireAutoSaveControls() {
        rowAppLanguage.setOnClickListener(v -> showSingleChoiceSheet(
                getString(R.string.settings_hint_app_language),
                LANGUAGE_KEYS, languageLabels,
                LocaleHelper.normalizeLanguageKey(sharedPrefs.getString("app_language", "English")),
                selectedKey -> {
                    sharedPrefs.edit().putString("app_language", selectedKey).apply();
                    valAppLanguage.setText(labelForKey(selectedKey, LANGUAGE_KEYS, languageLabels));
                    LocaleHelper.setLocale(requireContext(), selectedKey);
                    LocaleListCompat targetLocales = LocaleListCompat.forLanguageTags(LocaleHelper.getLocaleCode(selectedKey));
                    LocaleListCompat currentLocales = AppCompatDelegate.getApplicationLocales();
                    if (!targetLocales.toLanguageTags().equals(currentLocales.toLanguageTags())) {
                        AppCompatDelegate.setApplicationLocales(targetLocales);
                    } else if (getActivity() != null) {
                        getActivity().recreate();
                    }
                }
        ));

        rowPdfLanguage.setOnClickListener(v -> showSingleChoiceSheet(
                getString(R.string.settings_hint_pdf_language),
                LANGUAGE_KEYS, languageLabels,
                LocaleHelper.normalizeLanguageKey(sharedPrefs.getString("pdf_language", "English")),
                selectedKey -> {
                    sharedPrefs.edit().putString("pdf_language", selectedKey).apply();
                    valPdfLanguage.setText(labelForKey(selectedKey, LANGUAGE_KEYS, languageLabels));
                    showSavedSnackbar();
                }
        ));

        rowFontSize.setOnClickListener(v -> showSingleChoiceSheet(
                getString(R.string.settings_hint_font_size),
                FONT_SIZE_KEYS, fontSizeLabels,
                sharedPrefs.getString("font_size", "Normal"),
                selectedKey -> {
                    sharedPrefs.edit().putString("font_size", selectedKey).apply();
                    valFontSize.setText(labelForKey(selectedKey, FONT_SIZE_KEYS, fontSizeLabels));
                    if (getActivity() != null) {
                        getActivity().recreate();
                    }
                }
        ));

        rowSearchPriority.setOnClickListener(v -> showSingleChoiceSheet(
                getString(R.string.settings_hint_search_priority),
                SEARCH_PRIORITY_KEYS, searchPriorityLabels,
                sharedPrefs.getString("search_priority", "Name first"),
                selectedKey -> {
                    sharedPrefs.edit().putString("search_priority", selectedKey).apply();
                    valSearchPriority.setText(labelForKey(selectedKey, SEARCH_PRIORITY_KEYS, searchPriorityLabels));
                    showSavedSnackbar();
                }
        ));

        rowDefaultBillType.setOnClickListener(v -> showSingleChoiceSheet(
                getString(R.string.settings_hint_default_bill_type),
                BILL_TYPE_KEYS, billTypeLabels,
                sharedPrefs.getString("default_bill_type", "Estimate Bill"),
                selectedKey -> {
                    sharedPrefs.edit().putString("default_bill_type", selectedKey).apply();
                    valDefaultBillType.setText(labelForKey(selectedKey, BILL_TYPE_KEYS, billTypeLabels));
                    showSavedSnackbar();
                }
        ));

        rowAutoBackup.setOnClickListener(v -> showSingleChoiceSheet(
                getString(R.string.settings_hint_auto_backup),
                AUTO_BACKUP_KEYS, autoBackupLabels,
                sharedPrefs.getString(AutoBackupWorker.KEY_AUTO_BACKUP_FREQ, AutoBackupWorker.FREQ_OFF),
                selectedKey -> {
                    sharedPrefs.edit().putString(AutoBackupWorker.KEY_AUTO_BACKUP_FREQ, selectedKey).apply();
                    valAutoBackup.setText(labelForKey(selectedKey, AUTO_BACKUP_KEYS, autoBackupLabels));
                    AutoBackupWorker.scheduleAutoBackup(requireContext(), selectedKey);
                    showSavedSnackbar();
                }
        ));

        rowTermsConditions.setOnClickListener(v -> showTextInputSheet(
                getString(R.string.settings_hint_terms),
                sharedPrefs.getString("pdf_terms", getString(R.string.default_pdf_terms)),
                true,
                newValue -> {
                    sharedPrefs.edit().putString("pdf_terms", newValue).apply();
                    valTermsConditions.setText(TextUtils.isEmpty(newValue)
                            ? getString(R.string.settings_terms_not_set) : newValue);
                    showSavedSnackbar();
                }
        ));

        rowDebtLimitAmount.setOnClickListener(v -> showTextInputSheet(
                getString(R.string.settings_hint_debt_limit),
                sharedPrefs.getString(KEY_DEBT_LIMIT_AMOUNT, "50000"),
                false,
                newValue -> {
                    String clean = newValue.trim().replace(",", "");
                    try {
                        double parsed = Double.parseDouble(clean);
                        if (parsed <= 0) {
                            Toast.makeText(getContext(), R.string.toast_invalid_debt_limit, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        sharedPrefs.edit().putString(KEY_DEBT_LIMIT_AMOUNT, clean).apply();
                        valDebtLimitAmount.setText(getString(R.string.settings_debt_limit_fmt, clean));
                        showSavedSnackbar();
                    } catch (NumberFormatException e) {
                        Toast.makeText(getContext(), R.string.toast_invalid_debt_limit, Toast.LENGTH_SHORT).show();
                    }
                }
        ));

        bindBooleanSwitch(pdcSwitch, "enable_pdc", null);
        bindBooleanSwitch(photoSwitch, "enable_customer_photo", null);
        bindBooleanSwitch(screenSecuritySwitch, "enable_screen_security", checked -> {
            if (getActivity() != null) {
                ScreenSecurityHelper.secureActivity(getActivity());
            }
        });
        bindBooleanSwitch(privacySwitch, "enable_privacy_mode", null);
        bindBooleanSwitch(barcodeBeepSwitch, "enable_barcode_beep", null);
        bindBooleanSwitch(autoLiveRatesSwitch, LiveMetalRateManager.KEY_AUTO_LIVE_RATES, null);
        bindBooleanSwitch(debtLimitWarningSwitch, KEY_DEBT_LIMIT_WARNING_ENABLED, checked ->
                rowDebtLimitAmount.setVisibility(checked ? View.VISIBLE : View.GONE));
    }

    private interface BooleanCallback {
        void onChanged(boolean isChecked);
    }

    private interface StringCallback {
        void onSelected(String value);
    }

    private void bindBooleanSwitch(MaterialSwitch sw, String prefKey, @Nullable BooleanCallback extra) {
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSwitchCallbacks) return;
            sharedPrefs.edit().putBoolean(prefKey, isChecked).apply();
            if (extra != null) extra.onChanged(isChecked);
            showSavedSnackbar();
        });
    }

    private void showSavedSnackbar() {
        if (!isAdded() || getView() == null) return;
        Snackbar.make(getView(), R.string.settings_auto_saved_toast, Snackbar.LENGTH_SHORT).show();
    }

    private void showSingleChoiceSheet(String title, String[] keys, String[] labels, String currentKey, StringCallback onSelect) {
        if (!isAdded() || getContext() == null) return;
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        ScreenSecurityHelper.secureDialog(requireContext(), sheet);

        int pad = dp(20);
        int smallPad = dp(8);
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(12), pad, dp(24));

        addSheetHandle(root);

        TextView titleTv = new TextView(requireContext());
        titleTv.setText(title);
        titleTv.setTextSize(17f);
        titleTv.setTypeface(null, android.graphics.Typeface.BOLD);
        titleTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface));
        titleTv.setPadding(0, dp(10), 0, dp(12));
        root.addView(titleTv);

        for (int i = 0; i < keys.length; i++) {
            final String key = keys[i];
            boolean selected = key.equalsIgnoreCase(currentKey);

            MaterialCardView rowCard = new MaterialCardView(requireContext());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = smallPad;
            rowCard.setLayoutParams(lp);
            rowCard.setRadius(dp(14));
            rowCard.setCardElevation(0f);
            rowCard.setStrokeWidth(dp(1));
            rowCard.setStrokeColor(ContextCompat.getColor(requireContext(),
                    selected ? R.color.jewells_gold : R.color.jewells_card_stroke));
            rowCard.setCardBackgroundColor(ContextCompat.getColor(requireContext(),
                    selected ? R.color.jewells_gold_container : R.color.jewells_card_bg));

            TextView itemTv = new TextView(requireContext());
            itemTv.setText(labels[i]);
            itemTv.setTextSize(15f);
            itemTv.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            itemTv.setTextColor(ContextCompat.getColor(requireContext(),
                    selected ? R.color.jewells_on_gold_container : R.color.jewells_on_surface));
            itemTv.setPadding(dp(16), dp(14), dp(16), dp(14));

            rowCard.addView(itemTv);
            rowCard.setOnClickListener(v -> {
                sheet.dismiss();
                if (!key.equalsIgnoreCase(currentKey)) {
                    onSelect.onSelected(key);
                }
            });
            root.addView(rowCard);
        }

        sheet.setContentView(root);
        sheet.show();
    }

    private void showTextInputSheet(String title, String initialValue, boolean multiline, StringCallback onSave) {
        if (!isAdded() || getContext() == null) return;
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        ScreenSecurityHelper.secureDialog(requireContext(), sheet);

        int pad = dp(20);
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(12), pad, dp(24));

        addSheetHandle(root);

        TextView titleTv = new TextView(requireContext());
        titleTv.setText(title);
        titleTv.setTextSize(17f);
        titleTv.setTypeface(null, android.graphics.Typeface.BOLD);
        titleTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface));
        titleTv.setPadding(0, dp(10), 0, dp(12));
        root.addView(titleTv);

        TextInputLayout inputLayout = new TextInputLayout(requireContext(), null,
                com.google.android.material.R.style.Widget_Material3_TextInputLayout_OutlinedBox);
        inputLayout.setBoxCornerRadii(dp(12), dp(12), dp(12), dp(12));
        TextInputEditText editText = new TextInputEditText(inputLayout.getContext());
        editText.setText(initialValue);
        if (multiline) {
            editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            editText.setMinLines(3);
            editText.setGravity(Gravity.TOP | Gravity.START);
        } else {
            editText.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        }
        inputLayout.addView(editText);
        root.addView(inputLayout);

        MaterialButton saveBtn = new MaterialButton(requireContext());
        saveBtn.setText(R.string.action_save);
        saveBtn.setCornerRadius(dp(14));
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        btnLp.topMargin = dp(16);
        saveBtn.setLayoutParams(btnLp);
        saveBtn.setOnClickListener(v -> {
            String val = editText.getText() == null ? "" : editText.getText().toString();
            sheet.dismiss();
            onSave.onSelected(val);
        });
        root.addView(saveBtn);

        sheet.setContentView(root);
        sheet.show();
    }

    private void addSheetHandle(LinearLayout root) {
        View handle = new View(requireContext());
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(36), dp(4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handle.setLayoutParams(handleLp);
        handle.setBackgroundResource(R.drawable.bg_soft_pill);
        root.addView(handle);
    }

    private int dp(int val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }

    private void bindSubscriptionCard() {
        if (subCopyIdButton != null) {
            subCopyIdButton.setOnClickListener(v -> {
                if (!isAdded()) return;
                String devId = SubscriptionManager.getDeviceId(requireContext());
                SubscriptionDialogHelper.copyDeviceId(requireContext(), devId);
            });
        }
        if (subEnterOtpButton != null) {
            subEnterOtpButton.setOnClickListener(v -> {
                if (getActivity() instanceof AppCompatActivity) {
                    SubscriptionDialogHelper.showActivationDialog(
                            (AppCompatActivity) getActivity(),
                            false,
                            this::refreshSubscriptionCard,
                            null
                    );
                }
            });
        }
        if (subRequestOtpButton != null) {
            subRequestOtpButton.setOnClickListener(v -> {
                if (!isAdded()) return;
                String devId = SubscriptionManager.getDeviceId(requireContext());
                SubscriptionManager.SubscriptionStatus st = SubscriptionManager.getStatus(requireContext());
                String planLabel = st.planType == SubscriptionLicenseCodec.PlanType.MONTHLY
                        ? getString(R.string.sub_plan_monthly)
                        : getString(R.string.sub_plan_lifetime);
                SubscriptionDialogHelper.openWhatsAppOtpRequest(requireContext(), devId, planLabel);
            });
        }
        if (subDebugResetButton != null && getContext() != null) {
            if (SubscriptionManager.isDebuggable(requireContext())) {
                subDebugResetButton.setVisibility(View.VISIBLE);
                subDebugResetButton.setOnClickListener(v -> {
                    SubscriptionManager.resetForDebugTesting(requireContext());
                    if (getActivity() instanceof MainActivity) {
                        ((MainActivity) getActivity()).reopenActivationGateForDebug();
                    }
                });
            } else {
                subDebugResetButton.setVisibility(View.GONE);
            }
        }
        refreshSubscriptionCard();
    }

    private void refreshSubscriptionCard() {
        if (!isAdded() || getContext() == null) return;
        SubscriptionManager.SubscriptionStatus status = SubscriptionManager.getStatus(requireContext());
        if (subDeviceIdText != null) {
            subDeviceIdText.setText(getString(R.string.sub_device_id_label) + ": " + status.deviceId);
        }
        if (subPlanTitleText != null && subPlanDetailText != null) {
            if (status.state == SubscriptionManager.AccessState.ACTIVE_LIFETIME) {
                subPlanTitleText.setText(R.string.settings_sub_plan_lifetime);
                subPlanDetailText.setText(R.string.settings_sub_detail_lifetime);
            } else if (status.state == SubscriptionManager.AccessState.ACTIVE_MONTHLY
                    || status.state == SubscriptionManager.AccessState.ACTIVE_EXPIRING_SOON) {
                subPlanTitleText.setText(R.string.settings_sub_plan_monthly);
                subPlanDetailText.setText(getString(
                        R.string.settings_sub_detail_monthly_fmt,
                        SubscriptionManager.formatExpiryDate(status.expiryEpochMs),
                        Math.max(1, status.daysRemaining)
                ));
            } else {
                subPlanTitleText.setText(R.string.settings_sub_plan_inactive);
                subPlanDetailText.setText(R.string.settings_sub_detail_inactive);
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mainHandler.removeCallbacksAndMessages(null);
    }

    private void updateLastBackupLabel() {
        if (lastAutoBackupText == null) return;
        String lastAt = sharedPrefs.getString(AutoBackupWorker.KEY_LAST_AUTO_BACKUP_AT, "");
        if (TextUtils.isEmpty(lastAt)) {
            lastAutoBackupText.setText(R.string.settings_last_backup_never);
        } else {
            lastAutoBackupText.setText(getString(R.string.settings_last_backup_fmt, lastAt));
        }
    }

    private void runAutoBackupNow() {
        Toast.makeText(getContext(), R.string.toast_auto_backup_started, Toast.LENGTH_SHORT).show();
        runBackupNowButton.setEnabled(false);
        final Context appCtx = requireContext().getApplicationContext();
        databaseSystem.databaseExecutor.execute(() -> {
            boolean ok = AutoBackupWorker.performBackupNow(appCtx);
            mainHandler.post(() -> {
                if (!isAdded() || getContext() == null) return;
                runBackupNowButton.setEnabled(true);
                if (ok) {
                    updateLastBackupLabel();
                    Toast.makeText(getContext(), R.string.toast_auto_backup_done, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(getContext(), R.string.toast_backup_failed, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private String labelForKey(String key, String[] keys, String[] labels) {
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equalsIgnoreCase(key)) {
                return labels[i];
            }
        }
        return labels[0];
    }

    private void refreshMaintenanceCounts() {
        if (dbHelper == null || !isAdded()) return;
        databaseSystem.databaseExecutor.execute(() -> {
            int archivedCount = dbHelper.countArchivedBills();
            int recycleCount = dbHelper.countRecycleBinItems();
            mainHandler.post(() -> {
                if (!isAdded() || getContext() == null) return;
                if (archiveSummaryText != null) {
                    archiveSummaryText.setText(getString(R.string.settings_archive_summary_fmt, archivedCount));
                }
                if (recycleSummaryText != null) {
                    recycleSummaryText.setText(getString(R.string.settings_recycle_summary_fmt, recycleCount));
                }
            });
        });
    }

    private void showArchiveSettledBillsSheet() {
        if (!isAdded() || getContext() == null) return;
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        ScreenSecurityHelper.secureDialog(requireContext(), sheet);

        int pad = dp(20);
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(12), pad, dp(24));

        addSheetHandle(container);

        TextView title = new TextView(requireContext());
        title.setText(R.string.settings_archive_dialog_title);
        title.setTextSize(17f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface));
        title.setPadding(0, dp(10), 0, dp(4));
        container.addView(title);

        TextView msg = new TextView(requireContext());
        msg.setText(R.string.settings_archive_dialog_msg);
        msg.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface_variant));
        msg.setTextSize(13f);
        msg.setPadding(0, 0, 0, dp(14));
        container.addView(msg);

        int[] monthsChoices = new int[]{6, 12, 24};
        int[] labelIds = new int[]{
                R.string.settings_archive_6m,
                R.string.settings_archive_1y,
                R.string.settings_archive_2y
        };

        for (int i = 0; i < monthsChoices.length; i++) {
            final int months = monthsChoices[i];
            MaterialButton btn = new MaterialButton(requireContext(), null,
                    com.google.android.material.R.attr.materialButtonTonalStyle);
            btn.setText(labelIds[i]);
            btn.setCornerRadius(dp(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> {
                sheet.dismiss();
                databaseSystem.databaseExecutor.execute(() -> {
                    int archived = dbHelper.archiveSettledBillsOlderThanMonths(months);
                    mainHandler.post(() -> {
                        if (!isAdded() || getContext() == null) return;
                        if (archived > 0) {
                            Toast.makeText(getContext(),
                                    getString(R.string.toast_bills_archived_fmt, archived),
                                    Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(getContext(),
                                    R.string.toast_no_bills_to_archive,
                                    Toast.LENGTH_SHORT).show();
                        }
                        refreshMaintenanceCounts();
                    });
                });
            });
            container.addView(btn);
        }

        sheet.setContentView(container);
        sheet.show();
    }

    private void showRecycleBinSheet() {
        if (!isAdded() || getContext() == null) return;
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        ScreenSecurityHelper.secureDialog(requireContext(), sheet);

        int pad = dp(16);
        int smallPad = dp(8);

        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(12), pad, dp(20));

        addSheetHandle(root);

        LinearLayout headerRow = new LinearLayout(requireContext());
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, dp(10), 0, dp(4));

        TextView titleTv = new TextView(requireContext());
        titleTv.setText(R.string.recycle_bin_title);
        titleTv.setTextSize(17f);
        titleTv.setTypeface(null, android.graphics.Typeface.BOLD);
        titleTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface));
        titleTv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headerRow.addView(titleTv);

        MaterialButton emptyAllBtn = new MaterialButton(requireContext(), null,
                android.R.attr.borderlessButtonStyle);
        emptyAllBtn.setText(R.string.recycle_bin_empty_all);
        emptyAllBtn.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_error));
        headerRow.addView(emptyAllBtn);
        root.addView(headerRow);

        TextView subtitle = new TextView(requireContext());
        subtitle.setText(R.string.recycle_bin_subtitle);
        subtitle.setTextSize(12.5f);
        subtitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface_variant));
        subtitle.setPadding(0, 0, 0, smallPad);
        root.addView(subtitle);

        TextView emptyView = new TextView(requireContext());
        emptyView.setText(R.string.recycle_bin_empty);
        emptyView.setTextSize(14f);
        emptyView.setPadding(0, pad * 2, 0, pad * 2);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setVisibility(View.GONE);
        root.addView(emptyView);

        ScrollView scroll = new ScrollView(requireContext());
        LinearLayout listContainer = new LinearLayout(requireContext());
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listContainer);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(340));
        scroll.setLayoutParams(scrollLp);
        root.addView(scroll);

        final Runnable[] reloadRef = new Runnable[1];
        reloadRef[0] = () -> databaseSystem.databaseExecutor.execute(() -> {
            List<databaseSystem.RecycleBinItem> items = dbHelper.fetchRecycleBinItems();
            mainHandler.post(() -> {
                if (!isAdded() || getContext() == null || !sheet.isShowing()) return;
                listContainer.removeAllViews();
                emptyAllBtn.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
                if (items.isEmpty()) {
                    emptyView.setVisibility(View.VISIBLE);
                    scroll.setVisibility(View.GONE);
                } else {
                    emptyView.setVisibility(View.GONE);
                    scroll.setVisibility(View.VISIBLE);
                    for (databaseSystem.RecycleBinItem item : items) {
                        MaterialCardView card = new MaterialCardView(requireContext());
                        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        cardLp.bottomMargin = smallPad;
                        card.setLayoutParams(cardLp);
                        card.setRadius(dp(12));
                        card.setStrokeWidth(dp(1));
                        card.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.jewells_card_stroke));
                        card.setCardElevation(0f);

                        LinearLayout cardBody = new LinearLayout(requireContext());
                        cardBody.setOrientation(LinearLayout.VERTICAL);
                        cardBody.setPadding(smallPad + 4, smallPad + 2, smallPad + 4, smallPad + 2);

                        TextView itemTitleTv = new TextView(requireContext());
                        String headerTitle = "[" + item.entityType + "] " + (item.title == null ? "" : item.title);
                        itemTitleTv.setText(headerTitle);
                        itemTitleTv.setTextSize(14f);
                        itemTitleTv.setTypeface(null, android.graphics.Typeface.BOLD);
                        itemTitleTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface));
                        cardBody.addView(itemTitleTv);

                        if (item.subtitle != null && !item.subtitle.isEmpty()) {
                            TextView subTv = new TextView(requireContext());
                            subTv.setText(item.subtitle);
                            subTv.setTextSize(12.5f);
                            cardBody.addView(subTv);
                        }

                        TextView dateTv = new TextView(requireContext());
                        dateTv.setText(getString(R.string.recycle_bin_deleted_ago_fmt, item.deletedAt == null ? "" : item.deletedAt));
                        dateTv.setTextSize(11.5f);
                        dateTv.setPadding(0, 2, 0, smallPad);
                        cardBody.addView(dateTv);

                        LinearLayout btnRow = new LinearLayout(requireContext());
                        btnRow.setOrientation(LinearLayout.HORIZONTAL);

                        MaterialButton restoreBtn = new MaterialButton(requireContext(), null,
                                com.google.android.material.R.attr.materialButtonTonalStyle);
                        restoreBtn.setText(R.string.recycle_bin_restore);
                        restoreBtn.setTextSize(12f);
                        restoreBtn.setCornerRadius(dp(10));
                        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                        btnLp.setMarginEnd(smallPad);
                        restoreBtn.setLayoutParams(btnLp);
                        restoreBtn.setOnClickListener(v -> databaseSystem.databaseExecutor.execute(() -> {
                            boolean ok = dbHelper.restoreFromRecycleBin(item.id);
                            if (ok) {
                                GenerateBillFragment.invalidateStockCache();
                            }
                            mainHandler.post(() -> {
                                if (!isAdded() || getContext() == null) return;
                                Toast.makeText(getContext(),
                                        ok ? R.string.toast_recycle_restored : R.string.toast_recycle_restore_failed,
                                        Toast.LENGTH_SHORT).show();
                                refreshMaintenanceCounts();
                                if (reloadRef[0] != null) reloadRef[0].run();
                            });
                        }));

                        MaterialButton delBtn = new MaterialButton(requireContext(), null,
                                com.google.android.material.R.attr.materialButtonOutlinedStyle);
                        delBtn.setText(R.string.recycle_bin_delete_forever);
                        delBtn.setTextSize(12f);
                        delBtn.setCornerRadius(dp(10));
                        delBtn.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_error));
                        delBtn.setLayoutParams(new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                        delBtn.setOnClickListener(v -> databaseSystem.databaseExecutor.execute(() -> {
                            dbHelper.permanentlyDeleteFromRecycleBin(item.id);
                            mainHandler.post(() -> {
                                if (!isAdded() || getContext() == null) return;
                                Toast.makeText(getContext(), R.string.toast_recycle_deleted_forever, Toast.LENGTH_SHORT).show();
                                refreshMaintenanceCounts();
                                if (reloadRef[0] != null) reloadRef[0].run();
                            });
                        }));

                        btnRow.addView(restoreBtn);
                        btnRow.addView(delBtn);
                        cardBody.addView(btnRow);
                        card.addView(cardBody);
                        listContainer.addView(card);
                    }
                }
            });
        });

        emptyAllBtn.setOnClickListener(v -> databaseSystem.databaseExecutor.execute(() -> {
            dbHelper.emptyRecycleBin();
            mainHandler.post(() -> {
                if (!isAdded() || getContext() == null) return;
                Toast.makeText(getContext(), R.string.toast_recycle_emptied, Toast.LENGTH_SHORT).show();
                refreshMaintenanceCounts();
                if (reloadRef[0] != null) reloadRef[0].run();
            });
        }));

        sheet.setContentView(root);
        sheet.show();
        reloadRef[0].run();
    }
}
