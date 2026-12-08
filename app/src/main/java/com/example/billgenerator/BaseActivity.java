package com.example.billgenerator;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.WindowManager;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.billgenerator.utils.LocaleHelper;

public class BaseActivity extends AppCompatActivity {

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
        super.onCreate(savedInstanceState);
        applyPrivacyScreenFlag();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyPrivacyScreenFlag();
    }

    protected void applyPrivacyScreenFlag() {
        SharedPreferences prefs = getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        if (prefs.getBoolean("enable_privacy_mode", false)) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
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
