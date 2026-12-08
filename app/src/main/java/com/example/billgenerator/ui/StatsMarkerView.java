package com.example.billgenerator.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.widget.TextView;

import com.example.billgenerator.R;
import com.example.billgenerator.utils.CurrencyUtils;
import com.github.mikephil.charting.components.MarkerView;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.highlight.Highlight;
import com.github.mikephil.charting.utils.MPPointF;

import java.util.Collections;
import java.util.List;

@SuppressLint("ViewConstructor")
public class StatsMarkerView extends MarkerView {

    private final TextView labelView;
    private final TextView valueView;
    private List<String> labels = Collections.emptyList();
    private boolean isCurrency = true;
    private boolean privacyMode = false;

    public StatsMarkerView(Context context) {
        super(context, R.layout.marker_stats_chart);
        labelView = findViewById(R.id.marker_label);
        valueView = findViewById(R.id.marker_value);
    }

    public void setChartContext(List<String> labels, boolean isCurrency, boolean privacyMode) {
        this.labels = labels != null ? labels : Collections.emptyList();
        this.isCurrency = isCurrency;
        this.privacyMode = privacyMode;
    }

    @Override
    public void refreshContent(Entry e, Highlight highlight) {
        int idx = Math.round(e.getX());
        String label = (idx >= 0 && idx < labels.size()) ? labels.get(idx) : "";
        labelView.setText(label);

        if (privacyMode && isCurrency) {
            valueView.setText("₹ ••••");
        } else if (isCurrency) {
            valueView.setText(CurrencyUtils.formatIndianCurrency(e.getY()));
        } else {
            int count = Math.round(e.getY());
            valueView.setText(count == 1
                    ? getContext().getString(R.string.bill_hist_bill_count_one, count)
                    : getContext().getString(R.string.bill_hist_bills_count_fmt, count));
        }
        super.refreshContent(e, highlight);
    }

    @Override
    public MPPointF getOffset() {
        return new MPPointF(-(getWidth() / 2f), -getHeight() - 12f);
    }
}
