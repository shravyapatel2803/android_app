package com.example.billgenerator.fragments;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.os.LocaleListCompat;
import androidx.fragment.app.Fragment;

import com.example.billgenerator.MainActivity;
import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.security.SubscriptionDialogHelper;
import com.example.billgenerator.security.SubscriptionManager;
import com.example.billgenerator.utils.LiveMetalRateManager;
import com.example.billgenerator.utils.LocaleHelper;
import com.example.billgenerator.workers.AutoBackupWorker;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;

import java.util.List;

public class SettingsFragment extends Fragment {

    private MaterialAutoCompleteTextView appLanguageDropdown, pdfLanguageDropdown, fontSizeDropdown, searchPriorityDropdown, defaultBillTypeDropdown, autoBackupDropdown;
    private MaterialSwitch pdcSwitch, photoSwitch, privacySwitch, barcodeBeepSwitch, autoLiveRatesSwitch, debtLimitWarningSwitch;
    private EditText termsEditText, debtLimitAmountEditText;
    private View debtLimitAmountLayout;
    private TextView lastAutoBackupText, archiveSummaryText, recycleSummaryText;
    private TextView subPlanTitleText, subPlanDetailText, subDeviceIdText;
    private Button saveButton, runBackupNowButton, restoreOldBackupButton, archiveBillsButton, openRecycleBinButton;
    private Button subCopyIdButton, subEnterOtpButton, subRequestOtpButton, subDebugResetButton;
    private SharedPreferences sharedPrefs;
    private databaseSystem dbHelper;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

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
        dbHelper = new databaseSystem(requireContext());

        appLanguageDropdown = view.findViewById(R.id.spinner_app_language);
        pdfLanguageDropdown = view.findViewById(R.id.spinner_pdf_language);
        fontSizeDropdown = view.findViewById(R.id.spinner_font_size);
        searchPriorityDropdown = view.findViewById(R.id.spinner_search_priority);
        defaultBillTypeDropdown = view.findViewById(R.id.spinner_default_bill_type);
        autoBackupDropdown = view.findViewById(R.id.spinner_auto_backup);

        pdcSwitch = view.findViewById(R.id.switch_enable_pdc);
        photoSwitch = view.findViewById(R.id.switch_customer_photo);
        privacySwitch = view.findViewById(R.id.switch_privacy_mode);
        barcodeBeepSwitch = view.findViewById(R.id.switch_barcode_beep);
        autoLiveRatesSwitch = view.findViewById(R.id.switch_auto_live_rates);
        debtLimitWarningSwitch = view.findViewById(R.id.switch_debt_limit_warning);

        termsEditText = view.findViewById(R.id.edit_terms_conditions);
        debtLimitAmountLayout = view.findViewById(R.id.layout_debt_limit_amount);
        debtLimitAmountEditText = view.findViewById(R.id.edit_debt_limit_amount);
        lastAutoBackupText = view.findViewById(R.id.text_last_auto_backup);
        runBackupNowButton = view.findViewById(R.id.btn_run_auto_backup_now);
        restoreOldBackupButton = view.findViewById(R.id.btn_restore_old_backup);
        archiveBillsButton = view.findViewById(R.id.btn_archive_settled_bills);
        archiveSummaryText = view.findViewById(R.id.text_archive_summary);
        openRecycleBinButton = view.findViewById(R.id.btn_open_recycle_bin);
        recycleSummaryText = view.findViewById(R.id.text_recycle_summary);
        saveButton = view.findViewById(R.id.btn_save_settings);

        subPlanTitleText = view.findViewById(R.id.settings_sub_plan_title);
        subPlanDetailText = view.findViewById(R.id.settings_sub_plan_detail);
        subDeviceIdText = view.findViewById(R.id.settings_sub_device_id);
        subCopyIdButton = view.findViewById(R.id.settings_sub_copy_id_btn);
        subEnterOtpButton = view.findViewById(R.id.settings_sub_enter_otp_btn);
        subRequestOtpButton = view.findViewById(R.id.settings_sub_request_otp_btn);
        subDebugResetButton = view.findViewById(R.id.settings_sub_debug_reset_btn);

        bindSubscriptionCard();
        setupDropdowns();
        loadSettings();

        debtLimitWarningSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (debtLimitAmountLayout != null) {
                debtLimitAmountLayout.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            }
        });

        runBackupNowButton.setOnClickListener(v -> runAutoBackupNow());
        if (restoreOldBackupButton != null) {
            restoreOldBackupButton.setOnClickListener(v -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openRestoreBackupPicker();
                }
            });
        }
        if (archiveBillsButton != null) {
            archiveBillsButton.setOnClickListener(v -> showArchiveSettledBillsDialog());
        }
        if (openRecycleBinButton != null) {
            openRecycleBinButton.setOnClickListener(v -> showRecycleBinDialog());
        }
        saveButton.setOnClickListener(v -> saveSettings());
        refreshMaintenanceCounts();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshSubscriptionCard();
        refreshMaintenanceCounts();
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
                if (getActivity() instanceof androidx.appcompat.app.AppCompatActivity) {
                    SubscriptionDialogHelper.showActivationDialog(
                            (androidx.appcompat.app.AppCompatActivity) getActivity(),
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
                String planLabel = st.planType == com.example.billgenerator.security.SubscriptionLicenseCodec.PlanType.MONTHLY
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

    private void setupDropdowns() {
        languageLabels = new String[]{
                getString(R.string.lang_english),
                getString(R.string.lang_hindi),
                getString(R.string.lang_gujarati)
        };
        appLanguageDropdown.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, languageLabels));
        pdfLanguageDropdown.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, languageLabels));

        fontSizeLabels = new String[]{
                getString(R.string.font_small),
                getString(R.string.font_normal),
                getString(R.string.font_large),
                getString(R.string.font_extra_large)
        };
        fontSizeDropdown.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, fontSizeLabels));

        searchPriorityLabels = new String[]{
                getString(R.string.search_priority_name),
                getString(R.string.search_priority_phone)
        };
        searchPriorityDropdown.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, searchPriorityLabels));

        billTypeLabels = new String[]{
                getString(R.string.bill_type_estimate),
                getString(R.string.bill_type_gst)
        };
        defaultBillTypeDropdown.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, billTypeLabels));

        autoBackupLabels = new String[]{
                getString(R.string.auto_backup_off),
                getString(R.string.auto_backup_daily),
                getString(R.string.auto_backup_weekly)
        };
        autoBackupDropdown.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, autoBackupLabels));
    }

    private void loadSettings() {
        String appLangKey = LocaleHelper.normalizeLanguageKey(sharedPrefs.getString("app_language", "English"));
        String pdfLangKey = LocaleHelper.normalizeLanguageKey(sharedPrefs.getString("pdf_language", "English"));
        String fontKey = sharedPrefs.getString("font_size", "Normal");
        String priorityKey = sharedPrefs.getString("search_priority", "Name first");
        String billTypeKey = sharedPrefs.getString("default_bill_type", "Estimate Bill");
        String backupFreqKey = sharedPrefs.getString(AutoBackupWorker.KEY_AUTO_BACKUP_FREQ, AutoBackupWorker.FREQ_OFF);

        appLanguageDropdown.setText(labelForKey(appLangKey, LANGUAGE_KEYS, languageLabels), false);
        pdfLanguageDropdown.setText(labelForKey(pdfLangKey, LANGUAGE_KEYS, languageLabels), false);
        fontSizeDropdown.setText(labelForKey(fontKey, FONT_SIZE_KEYS, fontSizeLabels), false);
        searchPriorityDropdown.setText(labelForKey(priorityKey, SEARCH_PRIORITY_KEYS, searchPriorityLabels), false);
        defaultBillTypeDropdown.setText(labelForKey(billTypeKey, BILL_TYPE_KEYS, billTypeLabels), false);
        autoBackupDropdown.setText(labelForKey(backupFreqKey, AUTO_BACKUP_KEYS, autoBackupLabels), false);

        pdcSwitch.setChecked(sharedPrefs.getBoolean("enable_pdc", true));
        photoSwitch.setChecked(sharedPrefs.getBoolean("enable_customer_photo", true));
        privacySwitch.setChecked(sharedPrefs.getBoolean("enable_privacy_mode", false));
        barcodeBeepSwitch.setChecked(sharedPrefs.getBoolean("enable_barcode_beep", true));
        autoLiveRatesSwitch.setChecked(sharedPrefs.getBoolean(LiveMetalRateManager.KEY_AUTO_LIVE_RATES, true));

        boolean debtLimitEnabled = sharedPrefs.getBoolean(KEY_DEBT_LIMIT_WARNING_ENABLED, false);
        debtLimitWarningSwitch.setChecked(debtLimitEnabled);
        if (debtLimitAmountLayout != null) {
            debtLimitAmountLayout.setVisibility(debtLimitEnabled ? View.VISIBLE : View.GONE);
        }
        debtLimitAmountEditText.setText(sharedPrefs.getString(KEY_DEBT_LIMIT_AMOUNT, "50000"));

        termsEditText.setText(sharedPrefs.getString("pdf_terms", getString(R.string.default_pdf_terms)));
        updateLastBackupLabel();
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

    private String resolveSelectedKey(MaterialAutoCompleteTextView dropdown, String[] keys, String[] labels, String fallbackKey) {
        if (dropdown.getText() == null) return fallbackKey;
        String text = dropdown.getText().toString().trim();
        for (int i = 0; i < labels.length; i++) {
            if (labels[i].equalsIgnoreCase(text) || keys[i].equalsIgnoreCase(text)) {
                return keys[i];
            }
        }
        return fallbackKey;
    }

    private void saveSettings() {
        String appLang = resolveSelectedKey(appLanguageDropdown, LANGUAGE_KEYS, languageLabels, "English");
        String pdfLang = resolveSelectedKey(pdfLanguageDropdown, LANGUAGE_KEYS, languageLabels, "English");
        String fontSize = resolveSelectedKey(fontSizeDropdown, FONT_SIZE_KEYS, fontSizeLabels, "Normal");
        String searchPriority = resolveSelectedKey(searchPriorityDropdown, SEARCH_PRIORITY_KEYS, searchPriorityLabels, "Name first");
        String defaultBillType = resolveSelectedKey(defaultBillTypeDropdown, BILL_TYPE_KEYS, billTypeLabels, "Estimate Bill");
        String autoBackupFreq = resolveSelectedKey(autoBackupDropdown, AUTO_BACKUP_KEYS, autoBackupLabels, AutoBackupWorker.FREQ_OFF);

        String debtLimitStr = debtLimitAmountEditText.getText() == null
                ? "" : debtLimitAmountEditText.getText().toString().trim().replace(",", "");
        if (debtLimitWarningSwitch.isChecked()) {
            try {
                double parsedLimit = Double.parseDouble(debtLimitStr);
                if (parsedLimit <= 0) {
                    Toast.makeText(getContext(), R.string.toast_invalid_debt_limit, Toast.LENGTH_SHORT).show();
                    return;
                }
            } catch (NumberFormatException e) {
                Toast.makeText(getContext(), R.string.toast_invalid_debt_limit, Toast.LENGTH_SHORT).show();
                return;
            }
        } else if (debtLimitStr.isEmpty()) {
            debtLimitStr = "50000";
        }

        SharedPreferences.Editor editor = sharedPrefs.edit();
        editor.putString("app_language", appLang);
        editor.putString("pdf_language", pdfLang);
        editor.putString("font_size", fontSize);
        editor.putString("search_priority", searchPriority);
        editor.putString("default_bill_type", defaultBillType);
        editor.putString(AutoBackupWorker.KEY_AUTO_BACKUP_FREQ, autoBackupFreq);

        editor.putBoolean("enable_pdc", pdcSwitch.isChecked());
        editor.putBoolean("enable_customer_photo", photoSwitch.isChecked());
        editor.putBoolean("enable_privacy_mode", privacySwitch.isChecked());
        editor.putBoolean("enable_barcode_beep", barcodeBeepSwitch.isChecked());
        editor.putBoolean(LiveMetalRateManager.KEY_AUTO_LIVE_RATES, autoLiveRatesSwitch.isChecked());
        editor.putBoolean(KEY_DEBT_LIMIT_WARNING_ENABLED, debtLimitWarningSwitch.isChecked());
        editor.putString(KEY_DEBT_LIMIT_AMOUNT, debtLimitStr);

        editor.putString("pdf_terms", termsEditText.getText().toString());
        editor.apply();

        AutoBackupWorker.scheduleAutoBackup(requireContext(), autoBackupFreq);
        LocaleHelper.setLocale(requireContext(), appLang);

        Toast.makeText(getContext(), R.string.settings_saved_toast, Toast.LENGTH_SHORT).show();

        LocaleListCompat targetLocales = LocaleListCompat.forLanguageTags(LocaleHelper.getLocaleCode(appLang));
        LocaleListCompat currentLocales = AppCompatDelegate.getApplicationLocales();
        if (!targetLocales.toLanguageTags().equals(currentLocales.toLanguageTags())) {
            AppCompatDelegate.setApplicationLocales(targetLocales);
        } else if (getActivity() != null) {
            getActivity().recreate();
        }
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

    private void showArchiveSettledBillsDialog() {
        if (!isAdded() || getContext() == null) return;
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        TextView msg = new TextView(requireContext());
        msg.setText(R.string.settings_archive_dialog_msg);
        msg.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface));
        msg.setTextSize(13.5f);
        msg.setPadding(0, 0, 0, pad);
        container.addView(msg);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.settings_archive_dialog_title)
                .setView(container)
                .setNegativeButton(R.string.action_cancel, null)
                .create();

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
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Math.round(8 * getResources().getDisplayMetrics().density);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> {
                dialog.dismiss();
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

        dialog.show();
    }

    private void showRecycleBinDialog() {
        if (!isAdded() || getContext() == null) return;
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        int smallPad = Math.round(8 * getResources().getDisplayMetrics().density);

        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, smallPad, pad, smallPad);

        TextView subtitle = new TextView(requireContext());
        subtitle.setText(R.string.recycle_bin_subtitle);
        subtitle.setTextSize(12.5f);
        subtitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface));
        subtitle.setPadding(0, 0, 0, smallPad);
        root.addView(subtitle);

        TextView emptyView = new TextView(requireContext());
        emptyView.setText(R.string.recycle_bin_empty);
        emptyView.setTextSize(14f);
        emptyView.setPadding(0, pad, 0, pad);
        emptyView.setGravity(android.view.Gravity.CENTER);
        emptyView.setVisibility(View.GONE);
        root.addView(emptyView);

        ScrollView scroll = new ScrollView(requireContext());
        LinearLayout listContainer = new LinearLayout(requireContext());
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listContainer);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round(320 * getResources().getDisplayMetrics().density));
        scroll.setLayoutParams(scrollLp);
        root.addView(scroll);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.recycle_bin_title)
                .setView(root)
                .setNeutralButton(R.string.recycle_bin_empty_all, null)
                .setPositiveButton(R.string.action_close, null)
                .create();

        final Runnable[] reloadRef = new Runnable[1];
        reloadRef[0] = () -> databaseSystem.databaseExecutor.execute(() -> {
            List<databaseSystem.RecycleBinItem> items = dbHelper.fetchRecycleBinItems();
            mainHandler.post(() -> {
                if (!isAdded() || getContext() == null || !dialog.isShowing()) return;
                listContainer.removeAllViews();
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
                        card.setRadius(12 * getResources().getDisplayMetrics().density);
                        card.setStrokeWidth(Math.round(1 * getResources().getDisplayMetrics().density));
                        card.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.jewells_card_stroke));
                        card.setCardElevation(0f);

                        LinearLayout cardBody = new LinearLayout(requireContext());
                        cardBody.setOrientation(LinearLayout.VERTICAL);
                        cardBody.setPadding(smallPad + 4, smallPad + 2, smallPad + 4, smallPad + 2);

                        TextView titleTv = new TextView(requireContext());
                        String headerTitle = "[" + item.entityType + "] " + (item.title == null ? "" : item.title);
                        titleTv.setText(headerTitle);
                        titleTv.setTextSize(14f);
                        titleTv.setTypeface(null, android.graphics.Typeface.BOLD);
                        titleTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.jewells_on_surface));
                        cardBody.addView(titleTv);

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

        dialog.setOnShowListener(d -> {
            Button emptyAllBtn = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (emptyAllBtn != null) {
                emptyAllBtn.setOnClickListener(v -> databaseSystem.databaseExecutor.execute(() -> {
                    dbHelper.emptyRecycleBin();
                    mainHandler.post(() -> {
                        if (!isAdded() || getContext() == null) return;
                        Toast.makeText(getContext(), R.string.toast_recycle_emptied, Toast.LENGTH_SHORT).show();
                        refreshMaintenanceCounts();
                        if (reloadRef[0] != null) reloadRef[0].run();
                    });
                }));
            }
        });

        dialog.show();
        reloadRef[0].run();
    }
}
