package com.example.billgenerator.utils;

import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;

import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.Locale;

public class CurrencyUtils {

    private static final NumberFormat indianCurrencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));

    static {
        // Remove the currency symbol (₹) from the format for use in EditText
        if (indianCurrencyFormat instanceof DecimalFormat) {
            DecimalFormat df = (DecimalFormat) indianCurrencyFormat;
            df.setPositivePrefix("");
            df.setNegativePrefix("-");
        }
    }

    public static String formatIndianCurrency(double amount) {
        return NumberFormat.getCurrencyInstance(new Locale("en", "IN")).format(amount);
    }

    public static String formatAmountWithoutSymbol(double amount) {
        return indianCurrencyFormat.format(amount).trim();
    }

    public static void setupAmountFormatter(EditText editText) {
        editText.addTextChangedListener(new TextWatcher() {
            private String current = "";

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!s.toString().equals(current)) {
                    editText.removeTextChangedListener(this);

                    String raw = s.toString();
                    StringBuilder cleanBuilder = new StringBuilder();
                    boolean hasDot = false;
                    for (int i = 0; i < raw.length(); i++) {
                        char c = raw.charAt(i);
                        if (Character.isDigit(c)) {
                            cleanBuilder.append(c);
                        } else if (c == '.' && !hasDot) {
                            hasDot = true;
                            cleanBuilder.append('.');
                        }
                    }
                    String cleanString = cleanBuilder.toString();

                    if (!cleanString.isEmpty()) {
                        String formatted = formatWithIndianCommas(cleanString);
                        current = formatted;
                        editText.setText(formatted);
                        editText.setSelection(formatted.length());
                    } else {
                        current = "";
                        editText.setText("");
                    }

                    editText.addTextChangedListener(this);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private static String formatWithIndianCommas(String cleanString) {
        if (cleanString == null || cleanString.isEmpty()) return "";

        int dotIndex = cleanString.indexOf('.');
        String intPart = dotIndex >= 0 ? cleanString.substring(0, dotIndex) : cleanString;
        String decPart = dotIndex >= 0 ? cleanString.substring(dotIndex) : "";

        if (intPart.length() <= 3) {
            return intPart + decPart;
        }

        StringBuilder sb = new StringBuilder(intPart);
        int n = sb.length();
        sb.insert(n - 3, ",");
        int pos = n - 3;

        while (pos > 2) {
            pos -= 2;
            sb.insert(pos, ",");
        }

        return sb.toString() + decPart;
    }
}
