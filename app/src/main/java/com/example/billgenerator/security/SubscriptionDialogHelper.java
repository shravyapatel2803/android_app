package com.example.billgenerator.security;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.billgenerator.R;
import com.example.billgenerator.fragments.ShopProfileFragment;
import com.example.billgenerator.security.SubscriptionLicenseCodec.PlanType;
import com.example.billgenerator.security.SubscriptionLicenseCodec.VerifyStatus;
import com.example.billgenerator.security.SubscriptionManager.AccessState;
import com.example.billgenerator.security.SubscriptionManager.ActivationOutcome;
import com.example.billgenerator.security.SubscriptionManager.SubscriptionStatus;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.TextInputEditText;

public final class SubscriptionDialogHelper {

    private SubscriptionDialogHelper() {}

    public static Dialog showActivationDialog(
            @NonNull AppCompatActivity activity,
            boolean blockingGate,
            @Nullable Runnable onActivated,
            @Nullable Runnable onExportBackup) {

        SubscriptionStatus status = SubscriptionManager.getStatus(activity);
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_subscription_activation, null);

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(view);
        dialog.setCancelable(!blockingGate);
        dialog.setCanceledOnTouchOutside(!blockingGate);

        if (dialog.getWindow() != null) {
            ScreenSecurityHelper.secureWindow(activity, dialog.getWindow());
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }

        TextView titleTv = view.findViewById(R.id.sub_dialog_title);
        TextView subtitleTv = view.findViewById(R.id.sub_dialog_subtitle);
        TextView deviceIdTv = view.findViewById(R.id.sub_device_id_value);
        MaterialButton copyBtn = view.findViewById(R.id.sub_copy_device_id_btn);
        Chip lifetimeChip = view.findViewById(R.id.sub_chip_lifetime);
        MaterialButton whatsappBtn = view.findViewById(R.id.sub_request_whatsapp_btn);
        TextInputEditText codeInput = view.findViewById(R.id.sub_code_input);
        TextView errorTv = view.findViewById(R.id.sub_error_text);
        MaterialButton activateBtn = view.findViewById(R.id.sub_activate_btn);
        MaterialButton backupBtn = view.findViewById(R.id.sub_export_backup_btn);
        MaterialButton cancelBtn = view.findViewById(R.id.sub_cancel_btn);

        deviceIdTv.setText(status.deviceId);

        if (!blockingGate) {
            titleTv.setText(R.string.sub_dialog_title_renew);
            subtitleTv.setText(R.string.sub_dialog_subtitle_renew);
        } else if (status.state == AccessState.EXPIRED) {
            titleTv.setText(R.string.sub_dialog_title_expired);
            String expStr = SubscriptionManager.formatExpiryDate(status.expiryEpochMs);
            subtitleTv.setText(activity.getString(R.string.sub_dialog_subtitle_expired_fmt, expStr));
        } else if (status.state == AccessState.CLOCK_TAMPERED) {
            titleTv.setText(R.string.sub_dialog_title_clock);
            subtitleTv.setText(R.string.sub_dialog_subtitle_clock);
        } else {
            titleTv.setText(R.string.sub_dialog_title_activate);
            subtitleTv.setText(R.string.sub_dialog_subtitle_activate);
        }

        copyBtn.setOnClickListener(v -> copyDeviceId(activity, status.deviceId));

        whatsappBtn.setOnClickListener(v -> {
            String chosenPlan = lifetimeChip.isChecked()
                    ? activity.getString(R.string.sub_plan_lifetime)
                    : activity.getString(R.string.sub_plan_monthly);
            openWhatsAppOtpRequest(activity, status.deviceId, chosenPlan);
        });

        activateBtn.setOnClickListener(v -> {
            String entered = codeInput.getText() != null ? codeInput.getText().toString().trim() : "";
            if (TextUtils.isEmpty(entered)) {
                errorTv.setText(R.string.sub_err_empty);
                errorTv.setVisibility(View.VISIBLE);
                return;
            }
            ActivationOutcome outcome = SubscriptionManager.activateWithCode(activity, entered);
            if (outcome.success) {
                errorTv.setVisibility(View.GONE);
                String msg = outcome.planType == PlanType.LIFETIME
                        ? activity.getString(R.string.sub_toast_lifetime_activated)
                        : activity.getString(R.string.sub_toast_monthly_activated_fmt,
                                SubscriptionManager.formatExpiryDate(outcome.expiryEpochMs));
                Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                dialog.dismiss();
                if (onActivated != null) {
                    onActivated.run();
                }
            } else {
                errorTv.setText(resolveErrorMessage(activity, outcome));
                errorTv.setVisibility(View.VISIBLE);
            }
        });

        if (blockingGate) {
            backupBtn.setVisibility(onExportBackup != null ? View.VISIBLE : View.GONE);
            backupBtn.setOnClickListener(v -> {
                if (onExportBackup != null) onExportBackup.run();
            });
            cancelBtn.setVisibility(View.GONE);
            dialog.setOnKeyListener((d, keyCode, event) -> {
                if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                    d.dismiss();
                    activity.finishAffinity();
                    return true;
                }
                return false;
            });
        } else {
            backupBtn.setVisibility(View.GONE);
            cancelBtn.setVisibility(View.VISIBLE);
            cancelBtn.setOnClickListener(v -> dialog.dismiss());
        }

        dialog.show();
        return dialog;
    }

    public static void copyDeviceId(@NonNull Context context, @NonNull String deviceId) {
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Device ID", deviceId));
            Toast.makeText(context, context.getString(R.string.sub_toast_device_id_copied_fmt, deviceId),
                    Toast.LENGTH_SHORT).show();
        }
    }

    public static void openWhatsAppOtpRequest(@NonNull Context context, @NonNull String deviceId, @NonNull String planLabel) {
        SharedPreferences shopPrefs = context.getSharedPreferences(ShopProfileFragment.PREFS_NAME, Context.MODE_PRIVATE);
        String shopName = shopPrefs.getString(ShopProfileFragment.KEY_SHOP_NAME, "").trim();
        if (shopName.isEmpty()) {
            SharedPreferences appPrefs = context.getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
            shopName = appPrefs.getString("shop_name", "").trim();
        }
        if (shopName.isEmpty()) {
            shopName = context.getString(R.string.app_name);
        }
        String message = context.getString(R.string.sub_whatsapp_request_msg_fmt, shopName, deviceId, planLabel);
        try {
            Intent waIntent = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://wa.me/?text=" + Uri.encode(message)));
            context.startActivity(waIntent);
        } catch (Exception e) {
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_TEXT, message);
            context.startActivity(Intent.createChooser(shareIntent,
                    context.getString(R.string.sub_request_whatsapp_btn)));
        }
    }

    private static String resolveErrorMessage(Context context, ActivationOutcome outcome) {
        if (outcome.cooldownSecondsRemaining > 0) {
            return context.getString(R.string.sub_err_cooldown_fmt, outcome.cooldownSecondsRemaining);
        }
        if (outcome.clockTampered) {
            return context.getString(R.string.sub_err_clock_tampered);
        }
        if (outcome.alreadyLongerActive) {
            return context.getString(R.string.sub_err_already_longer);
        }
        if (outcome.verifyStatus == VerifyStatus.EXPIRED_CODE) {
            return context.getString(R.string.sub_err_expired_fmt,
                    SubscriptionManager.formatExpiryDate(outcome.expiryEpochMs));
        }
        if (outcome.verifyStatus == VerifyStatus.INVALID_SIGNATURE) {
            return context.getString(R.string.sub_err_invalid_signature);
        }
        return context.getString(R.string.sub_err_invalid_format);
    }
}
