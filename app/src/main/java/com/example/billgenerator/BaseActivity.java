package com.example.billgenerator;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Window;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.billgenerator.security.ScreenSecurityHelper;
import com.example.billgenerator.utils.LocaleHelper;

import java.util.function.Consumer;

public class BaseActivity extends AppCompatActivity {

    @Nullable
    private Object screenCaptureCallbackToken;
    @Nullable
    private Consumer<Integer> screenRecordingCallback;

    @Override
    protected void attachBaseContext(Context newBase) {
        // Apply Language
        super.attachBaseContext(LocaleHelper.onAttach(newBase));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        LocaleHelper.syncApplicationResources(this);
        // Apply Font Size Theme
        applyFontSizeTheme();
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        applyPrivacyScreenFlag();
    }

    @Override
    protected void onStart() {
        super.onStart();
        applyPrivacyScreenFlag();
        screenCaptureCallbackToken = ScreenSecurityHelper.registerScreenCaptureCallback(this);
        screenRecordingCallback = ScreenSecurityHelper.registerScreenRecordingCallback(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyPrivacyScreenFlag();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        applyPrivacyScreenFlag();
    }

    @Override
    protected void onStop() {
        ScreenSecurityHelper.unregisterScreenCaptureCallback(this, screenCaptureCallbackToken);
        screenCaptureCallbackToken = null;
        ScreenSecurityHelper.unregisterScreenRecordingCallback(this, screenRecordingCallback);
        screenRecordingCallback = null;
        super.onStop();
    }

    protected void applyPrivacyScreenFlag() {
        ScreenSecurityHelper.secureActivity(this);
    }

    public void secureWindow(@Nullable Window window) {
        ScreenSecurityHelper.secureWindow(this, window);
    }

    public void secureDialog(@Nullable Dialog dialog) {
        ScreenSecurityHelper.secureDialog(this, dialog);
    }

    @NonNull
    public static <T extends Dialog> T showSecureDialog(@NonNull T dialog) {
        return ScreenSecurityHelper.showSecureDialog(dialog);
    }

    @NonNull
    public static AlertDialog showSecureAlertDialog(@NonNull AlertDialog.Builder builder) {
        return ScreenSecurityHelper.showSecureAlertDialog(builder);
    }

    private void applyFontSizeTheme() {
        SharedPreferences prefs = getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        String fontSize = prefs.getString("font_size", "Normal");

        switch (fontSize) {
            case "Small":
                setTheme(R.style.Theme_BillGenerator_Small);
                break;
            case "Large":
                setTheme(R.style.Theme_BillGenerator_Large);
                break;
            case "Extra Large":
                setTheme(R.style.Theme_BillGenerator_ExtraLarge);
                break;
            default:
                setTheme(R.style.Theme_BillGenerator);
                break;
        }
    }
}
