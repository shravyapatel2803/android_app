package com.example.billgenerator.models;

import com.example.billgenerator.utils.StatsChatbotEngine;

public class StatsChatMessage {
    public final boolean isUser;
    public final String text;
    public final StatsChatbotEngine.ActionType actionType;
    public final String actionLabel;

    public StatsChatMessage(boolean isUser, String text) {
        this(isUser, text, StatsChatbotEngine.ActionType.NONE, "");
    }

    public StatsChatMessage(boolean isUser, String text,
                            StatsChatbotEngine.ActionType actionType, String actionLabel) {
        this.isUser = isUser;
        this.text = text == null ? "" : text;
        this.actionType = actionType == null ? StatsChatbotEngine.ActionType.NONE : actionType;
        this.actionLabel = actionLabel == null ? "" : actionLabel;
    }
}
