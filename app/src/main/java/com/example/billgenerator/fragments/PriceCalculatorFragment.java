package com.example.billgenerator.fragments;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.billgenerator.MainActivity;
import com.example.billgenerator.R;
import com.example.billgenerator.models.PendingBillPrefill;
import com.example.billgenerator.models.ReturnItem;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.text.NumberFormat;
import java.util.Locale;

public class PriceCalculatorFragment extends Fragment {

    private ChipGroup purityChipGroup;
    private TextInputLayout rateInputLayout, makingInputLayout, gstPercentLayout, oldRateLayout;
    private TextInputEditText rateInput, weightInput, makingInput, stoneInput, discountInput, gstPercentInput;
    private TextInputEditText oldWeightInput, oldPurityInput, oldRateInput;
    private MaterialButtonToggleGroup makingModeGroup;
    private MaterialSwitch gstSwitch, exchangeSwitch;
    private View exchangeContainer;
    private RadioGroup oldMetalGroup;
    private TextView oldSummaryText, breakdownMetal, breakdownMaking, breakdownExtras, breakdownGst, breakdownExchange, netPayableText;

    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));
    private boolean suppressRateUpdates = false;

    private double lastGrossTotal = 0.0;
    private double lastNetPayable = 0.0;
    private double lastExchangeDeduction = 0.0;
    private double lastOldWeight = 0.0;
    private double lastGstPercent = 0.0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_price_calculator, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        purityChipGroup = view.findViewById(R.id.calc_purity_chip_group);
        rateInputLayout = view.findViewById(R.id.calc_rate_input_layout);
        rateInput = view.findViewById(R.id.calc_rate_input);
        weightInput = view.findViewById(R.id.calc_weight_input);
        makingModeGroup = view.findViewById(R.id.calc_making_mode_group);
        makingInputLayout = view.findViewById(R.id.calc_making_input_layout);
        makingInput = view.findViewById(R.id.calc_making_input);
        stoneInput = view.findViewById(R.id.calc_stone_input);
        discountInput = view.findViewById(R.id.calc_discount_input);
        gstSwitch = view.findViewById(R.id.calc_gst_switch);
        gstPercentLayout = view.findViewById(R.id.calc_gst_percent_layout);
        gstPercentInput = view.findViewById(R.id.calc_gst_percent_input);

        exchangeSwitch = view.findViewById(R.id.calc_exchange_switch);
        exchangeContainer = view.findViewById(R.id.calc_exchange_container);
        oldMetalGroup = view.findViewById(R.id.calc_old_metal_group);
        oldWeightInput = view.findViewById(R.id.calc_old_weight_input);
        oldPurityInput = view.findViewById(R.id.calc_old_purity_input);
        oldRateLayout = view.findViewById(R.id.calc_old_rate_layout);
        oldRateInput = view.findViewById(R.id.calc_old_rate_input);
        oldSummaryText = view.findViewById(R.id.calc_old_summary_text);

        breakdownMetal = view.findViewById(R.id.calc_breakdown_metal);
        breakdownMaking = view.findViewById(R.id.calc_breakdown_making);
        breakdownExtras = view.findViewById(R.id.calc_breakdown_extras);
        breakdownGst = view.findViewById(R.id.calc_breakdown_gst);
        breakdownExchange = view.findViewById(R.id.calc_breakdown_exchange);
        netPayableText = view.findViewById(R.id.calc_net_payable_text);

        Button btnReset = view.findViewById(R.id.btn_calc_reset);
        Button btnShare = view.findViewById(R.id.btn_calc_share);
        Button btnCreateBill = view.findViewById(R.id.btn_calc_create_bill);

        makingModeGroup.check(R.id.btn_making_percent);
        applyBoardRatesForSelection();

        TextWatcher recalcWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (!suppressRateUpdates) recalculate();
            }
        };

        rateInput.addTextChangedListener(recalcWatcher);
        weightInput.addTextChangedListener(recalcWatcher);
        makingInput.addTextChangedListener(recalcWatcher);
        stoneInput.addTextChangedListener(recalcWatcher);
        discountInput.addTextChangedListener(recalcWatcher);
        gstPercentInput.addTextChangedListener(recalcWatcher);
        oldWeightInput.addTextChangedListener(recalcWatcher);
        oldPurityInput.addTextChangedListener(recalcWatcher);
        oldRateInput.addTextChangedListener(recalcWatcher);

        purityChipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            applyBoardRatesForSelection();
            recalculate();
        });

        makingModeGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            if (checkedId == R.id.btn_making_percent) makingInputLayout.setHint(getString(R.string.calc_hint_making_pct));
            else if (checkedId == R.id.btn_making_per_gram) makingInputLayout.setHint(getString(R.string.calc_hint_making_gram));
            else makingInputLayout.setHint(getString(R.string.calc_hint_making_flat));
            recalculate();
        });

        gstSwitch.setOnCheckedChangeListener((btn, checked) -> {
            gstPercentLayout.setVisibility(checked ? View.VISIBLE : View.GONE);
            recalculate();
        });

        exchangeSwitch.setOnCheckedChangeListener((btn, checked) -> {
            exchangeContainer.setVisibility(checked ? View.VISIBLE : View.GONE);
            if (checked && TextUtils.isEmpty(oldRateInput.getText())) {
                applyOldMetalBoardRate();
            }
            recalculate();
        });

        oldMetalGroup.setOnCheckedChangeListener((group, checkedId) -> {
            applyOldMetalBoardRate();
            recalculate();
        });

        btnReset.setOnClickListener(v -> resetCalculator());
        btnShare.setOnClickListener(v -> shareQuote());
        btnCreateBill.setOnClickListener(v -> sendQuoteToBillGenerator());

        recalculate();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (rateInput != null && TextUtils.isEmpty(rateInput.getText())) {
            applyBoardRatesForSelection();
            recalculate();
        }
    }

    private void applyBoardRatesForSelection() {
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        double rate24k = parseDoubleSafe(sp.getString("daily_gold_24k", ""));
        double rate22k = parseDoubleSafe(sp.getString("daily_gold_22k", ""));
        double rateSilver = parseDoubleSafe(sp.getString("daily_silver_rate", ""));

        int checkedId = purityChipGroup.getCheckedChipId();
        suppressRateUpdates = true;
        if (checkedId == R.id.chip_calc_silver) {
            rateInputLayout.setHint(getString(R.string.calc_hint_rate_1kg));
            rateInput.setText(rateSilver > 0 ? String.format(Locale.US, "%.0f", rateSilver) : "");
        } else {
            rateInputLayout.setHint(getString(R.string.calc_hint_rate_10g));
            double chosen = 0.0;
            if (checkedId == R.id.chip_calc_24k) {
                chosen = rate24k;
            } else if (checkedId == R.id.chip_calc_22k) {
                chosen = rate22k > 0 ? rate22k : (rate24k > 0 ? rate24k * 0.916 : 0.0);
            } else if (checkedId == R.id.chip_calc_18k) {
                chosen = rate24k > 0 ? rate24k * 0.75 : (rate22k > 0 ? (rate22k / 0.916) * 0.75 : 0.0);
            } else if (checkedId == R.id.chip_calc_14k) {
                chosen = rate24k > 0 ? rate24k * 0.585 : (rate22k > 0 ? (rate22k / 0.916) * 0.585 : 0.0);
            }
            rateInput.setText(chosen > 0 ? String.format(Locale.US, "%.0f", chosen) : "");
        }
        suppressRateUpdates = false;
    }

    private void applyOldMetalBoardRate() {
        SharedPreferences sp = requireContext().getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        suppressRateUpdates = true;
        if (oldMetalGroup.getCheckedRadioButtonId() == R.id.calc_old_silver) {
            oldRateLayout.setHint(getString(R.string.calc_hint_old_silver_rate));
            String s = sp.getString("daily_silver_rate", "");
            oldRateInput.setText(s);
            if ("91.6".equals(getText(oldPurityInput))) {
                oldPurityInput.setText("80");
            }
        } else {
            oldRateLayout.setHint(getString(R.string.calc_hint_old_gold_rate));
            String g24 = sp.getString("daily_gold_24k", "");
            oldRateInput.setText(g24);
            if ("80".equals(getText(oldPurityInput))) {
                oldPurityInput.setText("91.6");
            }
        }
        suppressRateUpdates = false;
    }

    private void recalculate() {
        boolean isSilver = purityChipGroup.getCheckedChipId() == R.id.chip_calc_silver;
        double rate = parseDoubleSafe(getText(rateInput));
        double weight = parseDoubleSafe(getText(weightInput));
        double ratePerGram = isSilver ? (rate / 1000.0) : (rate / 10.0);
        double metalValue = weight * ratePerGram;

        double makingArg = parseDoubleSafe(getText(makingInput));
        double makingCharges = 0.0;
        int makingModeId = makingModeGroup.getCheckedButtonId();
        if (makingModeId == R.id.btn_making_percent) {
            makingCharges = metalValue * (makingArg / 100.0);
        } else if (makingModeId == R.id.btn_making_per_gram) {
            makingCharges = weight * makingArg;
        } else {
            makingCharges = makingArg;
        }

        double stoneCharges = parseDoubleSafe(getText(stoneInput));
        double discount = parseDoubleSafe(getText(discountInput));
        double subtotal = Math.max(0.0, metalValue + makingCharges + stoneCharges - discount);

        double gstPercent = gstSwitch.isChecked() ? Math.max(0.0, parseDoubleSafe(getText(gstPercentInput))) : 0.0;
        double gstAmount = subtotal * (gstPercent / 100.0);
        double grossTotal = subtotal + gstAmount;

        double exchangeValue = 0.0;
        double oldWeight = 0.0;
        if (exchangeSwitch.isChecked()) {
            oldWeight = parseDoubleSafe(getText(oldWeightInput));
            double oldPurity = Math.max(0.0, Math.min(100.0, parseDoubleSafe(getText(oldPurityInput))));
            double oldRate = parseDoubleSafe(getText(oldRateInput));
            boolean oldSilver = oldMetalGroup.getCheckedRadioButtonId() == R.id.calc_old_silver;
            double oldRatePerGram = oldSilver ? (oldRate / 1000.0) : (oldRate / 10.0);
            double pureWeight = oldWeight * (oldPurity / 100.0);
            exchangeValue = pureWeight * oldRatePerGram;
            oldSummaryText.setText(getString(R.string.calc_pure_wt_summary_fmt, pureWeight, currencyFormat.format(exchangeValue)));
        }

        double netPayable = grossTotal - exchangeValue;

        lastGrossTotal = grossTotal;
        lastNetPayable = netPayable;
        lastExchangeDeduction = exchangeValue;
        lastOldWeight = oldWeight;
        lastGstPercent = gstPercent;

        breakdownMetal.setText(getString(R.string.calc_breakdown_metal_fmt,
                weight, currencyFormat.format(ratePerGram), currencyFormat.format(metalValue)));
        breakdownMaking.setText(getString(R.string.calc_making_fmt, currencyFormat.format(makingCharges)));
        breakdownExtras.setText(getString(R.string.calc_breakdown_extras_fmt,
                currencyFormat.format(stoneCharges), currencyFormat.format(discount)));

        if (gstSwitch.isChecked()) {
            double halfGst = gstAmount / 2.0;
            breakdownGst.setVisibility(View.VISIBLE);
            breakdownGst.setText(getString(R.string.calc_breakdown_gst_fmt,
                    gstPercent, currencyFormat.format(halfGst), currencyFormat.format(halfGst), currencyFormat.format(gstAmount)));
        } else {
            breakdownGst.setVisibility(View.GONE);
        }

        if (exchangeSwitch.isChecked() && exchangeValue > 0) {
            breakdownExchange.setVisibility(View.VISIBLE);
            breakdownExchange.setText(getString(R.string.calc_exchange_fmt, currencyFormat.format(exchangeValue)));
        } else {
            breakdownExchange.setVisibility(View.GONE);
        }

        netPayableText.setText(currencyFormat.format(netPayable));
    }

    private void resetCalculator() {
        suppressRateUpdates = true;
        weightInput.setText("");
        makingInput.setText("");
        stoneInput.setText("");
        discountInput.setText("");
        gstSwitch.setChecked(true);
        gstPercentInput.setText("3");
        exchangeSwitch.setChecked(false);
        oldWeightInput.setText("");
        oldPurityInput.setText("91.6");
        suppressRateUpdates = false;
        applyBoardRatesForSelection();
        recalculate();
    }

    private void shareQuote() {
        if (lastGrossTotal <= 0 && lastExchangeDeduction <= 0) {
            Toast.makeText(getContext(), R.string.toast_calc_quote_required, Toast.LENGTH_SHORT).show();
            return;
        }
        String purityLabel = getSelectedPurityLabel();
        StringBuilder details = new StringBuilder();
        details.append(breakdownMetal.getText()).append("\n")
                .append(breakdownMaking.getText()).append("\n")
                .append(breakdownExtras.getText());
        if (gstSwitch.isChecked()) {
            details.append("\n").append(breakdownGst.getText());
        }
        if (exchangeSwitch.isChecked() && lastExchangeDeduction > 0) {
            details.append("\n").append(breakdownExchange.getText());
        }
        String quote = getString(R.string.calc_share_quote_fmt, purityLabel, details.toString(), currencyFormat.format(lastNetPayable));

        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_TEXT, quote);
        startActivity(Intent.createChooser(sendIntent, getString(R.string.chooser_share_quote)));
    }

    private void sendQuoteToBillGenerator() {
        if (lastGrossTotal <= 0 && lastExchangeDeduction <= 0) {
            Toast.makeText(getContext(), R.string.toast_calc_bill_required, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!(requireActivity() instanceof MainActivity)) return;

        PendingBillPrefill prefill = new PendingBillPrefill();
        if (lastGrossTotal <= 0 && exchangeSwitch.isChecked() && lastExchangeDeduction > 0) {
            prefill.openReturnOnlyMode = true;
            String oldType = oldMetalGroup.getCheckedRadioButtonId() == R.id.calc_old_silver ? "Silver" : "Gold";
            prefill.returnItem = new ReturnItem(oldType, lastOldWeight, lastExchangeDeduction);
            prefill.sourceNote = getString(R.string.calc_prefill_return_note);
        } else {
            prefill.manualTotal = lastGrossTotal;
            prefill.includeGst = gstSwitch.isChecked() && lastGstPercent > 0;
            prefill.gstPercent = lastGstPercent;
            if (exchangeSwitch.isChecked() && lastExchangeDeduction > 0) {
                String oldType = oldMetalGroup.getCheckedRadioButtonId() == R.id.calc_old_silver ? "Silver" : "Gold";
                prefill.returnItem = new ReturnItem(oldType, lastOldWeight, lastExchangeDeduction);
            }
            prefill.sourceNote = getString(R.string.calc_prefill_quote_note);
        }

        ((MainActivity) requireActivity()).navigateToBillWithPrefill(prefill);
    }

    private String getSelectedPurityLabel() {
        int id = purityChipGroup.getCheckedChipId();
        if (id == R.id.chip_calc_24k) return getString(R.string.calc_chip_24k);
        if (id == R.id.chip_calc_18k) return getString(R.string.calc_chip_18k);
        if (id == R.id.chip_calc_14k) return getString(R.string.calc_chip_14k);
        if (id == R.id.chip_calc_silver) return getString(R.string.stock_metal_silver);
        return getString(R.string.calc_chip_22k);
    }

    private String getText(TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    private double parseDoubleSafe(String raw) {
        if (raw == null || raw.isEmpty()) return 0.0;
        try {
            return Double.parseDouble(raw.replace(",", "").trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }
}
