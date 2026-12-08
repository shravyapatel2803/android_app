package com.example.billgenerator.adapters;

import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.R;
import com.example.billgenerator.models.StatsChatMessage;
import com.example.billgenerator.utils.StatsChatbotEngine;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.List;

public class StatsChatAdapter extends RecyclerView.Adapter<StatsChatAdapter.VH> {

    public interface OnActionClickListener {
        void onActionClick(StatsChatbotEngine.ActionType actionType);
    }

    private final List<StatsChatMessage> messages;
    private final OnActionClickListener actionListener;

    public StatsChatAdapter(List<StatsChatMessage> messages, OnActionClickListener actionListener) {
        this.messages = messages;
        this.actionListener = actionListener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_stats_chat_message, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        StatsChatMessage msg = messages.get(position);
        h.text.setText(msg.text);

        LinearLayout.LayoutParams cardLp = (LinearLayout.LayoutParams) h.card.getLayoutParams();
        if (msg.isUser) {
            h.root.setGravity(Gravity.END);
            cardLp.setMarginStart(dp(h.card, 48));
            cardLp.setMarginEnd(0);
            h.card.setCardBackgroundColor(ContextCompat.getColor(h.card.getContext(), R.color.jewells_gold_container));
            h.card.setStrokeWidth(dp(h.card, 1));
            h.card.setStrokeColor(ContextCompat.getColor(h.card.getContext(), R.color.jewells_card_stroke));
            h.text.setTextColor(ContextCompat.getColor(h.card.getContext(), R.color.jewells_on_gold_container));
            h.actionBtn.setVisibility(View.GONE);
        } else {
            h.root.setGravity(Gravity.START);
            cardLp.setMarginStart(0);
            cardLp.setMarginEnd(dp(h.card, 32));
            h.card.setCardBackgroundColor(ContextCompat.getColor(h.card.getContext(), R.color.jewells_card_bg));
            h.card.setStrokeWidth(dp(h.card, 1));
            h.card.setStrokeColor(ContextCompat.getColor(h.card.getContext(), R.color.jewells_card_stroke));
            h.text.setTextColor(ContextCompat.getColor(h.card.getContext(), R.color.jewells_on_surface));

            if (msg.actionType != StatsChatbotEngine.ActionType.NONE && !msg.actionLabel.isEmpty()) {
                h.actionBtn.setVisibility(View.VISIBLE);
                h.actionBtn.setText(msg.actionLabel);
                h.actionBtn.setOnClickListener(v -> {
                    if (actionListener != null) {
                        actionListener.onActionClick(msg.actionType);
                    }
                });
            } else {
                h.actionBtn.setVisibility(View.GONE);
            }
        }
        h.card.setLayoutParams(cardLp);
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    private int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }

    public static class VH extends RecyclerView.ViewHolder {
        final LinearLayout root;
        final MaterialCardView card;
        final TextView text;
        final MaterialButton actionBtn;

        VH(@NonNull View itemView) {
            super(itemView);
            root = itemView.findViewById(R.id.chat_msg_root);
            card = itemView.findViewById(R.id.chat_msg_card);
            text = itemView.findViewById(R.id.chat_msg_text);
            actionBtn = itemView.findViewById(R.id.chat_msg_action_btn);
        }
    }
}
