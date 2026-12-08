package com.example.billgenerator.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class StatsChatbotEngine {

    public enum IntentType {
        HELP,
        UDHAR_DEBT,
        METAL_MIX,
        TOP_CUSTOMERS,
        TOP_ITEMS,
        EXPENSES_CASHFLOW,
        PAYMENT_SPLIT,
        GST_VS_ESTIMATE,
        STOCK_ON_HAND,
        SALES_SUMMARY
    }

    public enum Timeframe {
        TODAY,
        YESTERDAY,
        THIS_WEEK,
        THIS_MONTH,
        LAST_MONTH,
        THIS_YEAR,
        ALL_TIME,
        SELECTED_PERIOD
    }

    public enum ActionType {
        NONE,
        OPEN_UDHAR,
        OPEN_STOCK,
        OPEN_EXPENSES,
        EXPORT_CSV
    }

    public static final class NameAmount {
        public final String name;
        public final int count;
        public final double amount;
        public final double extraAmount;

        public NameAmount(String name, int count, double amount, double extraAmount) {
            this.name = name == null ? "" : name;
            this.count = count;
            this.amount = amount;
            this.extraAmount = extraAmount;
        }
    }

    public static final class NameWeight {
        public final String name;
        public final String type;
        public final int count;
        public final double weightG;

        public NameWeight(String name, String type, int count, double weightG) {
            this.name = name == null ? "" : name;
            this.type = type == null ? "" : type;
            this.count = count;
            this.weightG = weightG;
        }
    }

    public static final class StatsPeriodSummary {
        public String periodLabel = "";
        public int billCount;
        public double grossRevenue;
        public double collectedAmount;
        public double pendingDebt;

        public int gstCount;
        public double gstRevenue;
        public int estimateCount;
        public double estimateRevenue;

        public int uniqueCustomers;
        public int repeatCustomers;

        public boolean hasPrev;
        public int prevBillCount;
        public double prevRevenue;

        public int soldGoldCount;
        public double soldGoldWeight;
        public int soldSilverCount;
        public double soldSilverWeight;
        public int soldOtherCount;
        public double soldOtherWeight;

        public int returnCount;
        public double returnWeight;
        public double returnDeduct;

        public int cashCount;
        public double cashAmount;
        public int onlineCount;
        public double onlineAmount;
        public int splitCount;
        public double splitAmount;

        public double expensesTotal;
        public double purchasesTotal;

        public final List<NameAmount> topCustomers = new ArrayList<>();
        public final List<NameWeight> topItems = new ArrayList<>();
        public final List<NameAmount> topExpenseCategories = new ArrayList<>();
    }

    public static final class UdharSummary {
        public int totalDebtors;
        public double totalPendingDebt;
        public final List<NameAmount> topDebtors = new ArrayList<>();
    }

    public static final class StockSummary {
        public int totalItems;
        public double goldWeight;
        public double silverWeight;
        public int otherCount;
    }

    public interface StatsDataSource {
        StatsPeriodSummary fetchPeriodSummary(Timeframe timeframe);
        UdharSummary fetchUdharSummary();
        StockSummary fetchStockSummary();
    }

    public static final class BotReply {
        public final IntentType intent;
        public final Timeframe timeframe;
        public final String text;
        public final ActionType actionType;

        public BotReply(IntentType intent, Timeframe timeframe, String text, ActionType actionType) {
            this.intent = intent;
            this.timeframe = timeframe;
            this.text = text;
            this.actionType = actionType;
        }
    }

    private StatsChatbotEngine() {
    }

    public static Timeframe detectTimeframe(String rawQuery) {
        if (rawQuery == null) return Timeframe.SELECTED_PERIOD;
        String q = rawQuery.toLowerCase(Locale.US);

        if (containsAny(q, "today", "aaj", "aaaj", "आज", "આજ")) {
            return Timeframe.TODAY;
        }
        if (q.equals("kal") || containsAny(q, "yesterday", "kal ", " kal", "बीता कल", "कल ", " कल", "गईकाल", "ગઈકાલ")) {
            return Timeframe.YESTERDAY;
        }
        if (containsAny(q, "last month", "prev month", "previous month", "pichle mahine", "gaya mahine", "ગયા મહિને")) {
            return Timeframe.LAST_MONTH;
        }
        if (containsAny(q, "week", "7 day", "7day", "weekly", "hafta", "saptah")) {
            return Timeframe.THIS_WEEK;
        }
        if (containsAny(q, "this month", "month", "monthly", "mahine", "mahina", "महीना", "મહિના")) {
            return Timeframe.THIS_MONTH;
        }
        if (containsAny(q, "year", "yearly", "annual", "saal", "varsh", "साल", "વર્ષ")) {
            return Timeframe.THIS_YEAR;
        }
        if (containsAny(q, "all time", "alltime", "overall", "lifetime", "ab tak", "total ever")) {
            return Timeframe.ALL_TIME;
        }
        return Timeframe.SELECTED_PERIOD;
    }

    public static IntentType detectIntent(String rawQuery) {
        if (rawQuery == null || rawQuery.trim().isEmpty()) {
            return IntentType.HELP;
        }
        String q = rawQuery.toLowerCase(Locale.US).trim();

        if (q.equals("hi") || q.equals("hello") || q.equals("hey")
                || containsAny(q, "help", "what can you", "how to", "madad", "namaste", "kem cho")) {
            return IntentType.HELP;
        }
        if (containsAny(q, "udhar", "udhaar", "debt", "debtor", "dues", "due", "pending", "baki", "baaki", "recover", "receivable", "owe", "उधार", "ઉધાર")) {
            return IntentType.UDHAR_DEBT;
        }
        if (containsAny(q, "stock", "inventory", "unsold", "remaining", "in hand", "left", "maal", "स्टॉक", "સ્ટોક")) {
            return IntentType.STOCK_ON_HAND;
        }
        if (containsAny(q, "expense", "expenses", "kharch", "kharcha", "outflow", "supplier", "purchase", "cashflow", "cash flow", "net ", "profit", "margin", "bachat", "खर्च", "ખર્ચ")) {
            return IntentType.EXPENSES_CASHFLOW;
        }
        if (containsAny(q, "customer", "customers", "client", "buyer", "grahak", "who bought", "repeat", "ग्राहक", "ગ્રાહક")) {
            return IntentType.TOP_CUSTOMERS;
        }
        if (containsAny(q, "top item", "best item", "bestseller", "most sold", "items sold", "product", "dagina", "ring", "chain", "bangle", "necklace")) {
            return IntentType.TOP_ITEMS;
        }
        if (containsAny(q, "gold", "silver", "sona", "chandi", "metal", "gram", "grams", "weight", "return", "exchange", "melt", "सोना", "चांदी", "સોનું", "ચાંદી")) {
            return IntentType.METAL_MIX;
        }
        if (containsAny(q, "payment", "upi", "online", "cash", "split", "gpay", "phonepe", "mode")) {
            return IntentType.PAYMENT_SPLIT;
        }
        if (containsAny(q, "gst", "tax", "estimate", "pakka", "kachcha", "bill type", "invoice type")) {
            return IntentType.GST_VS_ESTIMATE;
        }
        if (containsAny(q, "sale", "sales", "revenue", "income", "earning", "bill", "bills", "summary", "how much", "kitna", "ketla", "dhandha", "business", "compare", "vs", "growth", "बिक्री", "વેચાણ")) {
            return IntentType.SALES_SUMMARY;
        }
        return IntentType.SALES_SUMMARY;
    }

    public static BotReply answer(String query, StatsDataSource dataSource, boolean privacyMode) {
        IntentType intent = detectIntent(query);
        Timeframe timeframe = detectTimeframe(query);

        switch (intent) {
            case HELP:
                return new BotReply(
                        intent,
                        timeframe,
                        "Here are things you can ask me:\n"
                                + "• Today vs yesterday sales\n"
                                + "• Pending Udhar & top debtors\n"
                                + "• Gold & silver sold this month\n"
                                + "• Top customers or top items\n"
                                + "• Expenses & net cashflow\n"
                                + "• Cash vs UPI payment split\n"
                                + "• GST vs Estimate bills\n"
                                + "• Unsold stock left in hand",
                        ActionType.NONE
                );

            case UDHAR_DEBT: {
                UdharSummary udhar = dataSource.fetchUdharSummary();
                StatsPeriodSummary period = dataSource.fetchPeriodSummary(timeframe);
                StringBuilder sb = new StringBuilder();
                sb.append("Active Udhar Summary:\n");
                sb.append("• Total Receivable: ").append(fmtMoney(udhar.totalPendingDebt, privacyMode))
                        .append(" across ").append(udhar.totalDebtors).append(" customer(s)\n");
                sb.append("• New Udhar in ").append(period.periodLabel).append(": ")
                        .append(fmtMoney(period.pendingDebt, privacyMode));
                if (!udhar.topDebtors.isEmpty()) {
                    sb.append("\n\nTop Debtors:");
                    int idx = 1;
                    for (NameAmount d : udhar.topDebtors) {
                        sb.append("\n").append(idx++).append(". ").append(d.name)
                                .append(" — ").append(fmtMoney(d.amount, privacyMode));
                    }
                }
                return new BotReply(intent, timeframe, sb.toString(), ActionType.OPEN_UDHAR);
            }

            case STOCK_ON_HAND: {
                StockSummary stock = dataSource.fetchStockSummary();
                String text = String.format(Locale.US,
                        "Unsold Stock in Hand:\n"
                                + "• Total Items: %d\n"
                                + "• Gold Weight: %.2f g\n"
                                + "• Silver Weight: %.2f g\n"
                                + "• Other Items: %d",
                        stock.totalItems, stock.goldWeight, stock.silverWeight, stock.otherCount);
                return new BotReply(intent, timeframe, text, ActionType.OPEN_STOCK);
            }

            case METAL_MIX: {
                StatsPeriodSummary s = dataSource.fetchPeriodSummary(timeframe);
                StringBuilder sb = new StringBuilder();
                sb.append("Metal Breakdown (").append(s.periodLabel).append("):\n");
                sb.append(String.format(Locale.US, "• Gold Sold: %d items (%.2f g)\n", s.soldGoldCount, s.soldGoldWeight));
                sb.append(String.format(Locale.US, "• Silver Sold: %d items (%.2f g)\n", s.soldSilverCount, s.soldSilverWeight));
                if (s.soldOtherCount > 0) {
                    sb.append(String.format(Locale.US, "• Other Sold: %d items (%.2f g)\n", s.soldOtherCount, s.soldOtherWeight));
                }
                sb.append(String.format(Locale.US, "• Old Metal Returns: %d items (%.2f g, %s deducted)",
                        s.returnCount, s.returnWeight, fmtMoney(s.returnDeduct, privacyMode)));
                return new BotReply(intent, timeframe, sb.toString(), ActionType.EXPORT_CSV);
            }

            case TOP_CUSTOMERS: {
                StatsPeriodSummary s = dataSource.fetchPeriodSummary(timeframe);
                StringBuilder sb = new StringBuilder();
                sb.append("Customers (").append(s.periodLabel).append("):\n");
                sb.append("• Unique Customers: ").append(s.uniqueCustomers)
                        .append(" (Repeat: ").append(s.repeatCustomers).append(")");
                if (s.topCustomers.isEmpty()) {
                    sb.append("\nNo billed customers found in this period.");
                } else {
                    sb.append("\n\nTop Customers:");
                    int idx = 1;
                    for (NameAmount c : s.topCustomers) {
                        sb.append("\n").append(idx++).append(". ").append(c.name)
                                .append(" (").append(c.count).append(" bills) — ")
                                .append(fmtMoney(c.amount, privacyMode));
                    }
                }
                return new BotReply(intent, timeframe, sb.toString(), ActionType.EXPORT_CSV);
            }

            case TOP_ITEMS: {
                StatsPeriodSummary s = dataSource.fetchPeriodSummary(timeframe);
                StringBuilder sb = new StringBuilder();
                sb.append("Top Sold Items (").append(s.periodLabel).append("):");
                if (s.topItems.isEmpty()) {
                    sb.append("\nNo sold items recorded in this period.");
                } else {
                    int idx = 1;
                    for (NameWeight item : s.topItems) {
                        sb.append(String.format(Locale.US, "\n%d. %s [%s] — %d pcs (%.2f g)",
                                idx++, item.name, item.type, item.count, item.weightG));
                    }
                }
                return new BotReply(intent, timeframe, sb.toString(), ActionType.EXPORT_CSV);
            }

            case EXPENSES_CASHFLOW: {
                StatsPeriodSummary s = dataSource.fetchPeriodSummary(timeframe);
                double netCashflow = s.collectedAmount - s.expensesTotal - s.purchasesTotal;
                StringBuilder sb = new StringBuilder();
                sb.append("Cashflow & Outflows (").append(s.periodLabel).append("):\n");
                sb.append("• Collected Inflow: ").append(fmtMoney(s.collectedAmount, privacyMode)).append("\n");
                sb.append("• Operating Expenses: ").append(fmtMoney(s.expensesTotal, privacyMode)).append("\n");
                sb.append("• Supplier Purchases: ").append(fmtMoney(s.purchasesTotal, privacyMode)).append("\n");
                sb.append("• Net Cashflow: ").append(fmtMoney(netCashflow, privacyMode));
                if (!s.topExpenseCategories.isEmpty()) {
                    sb.append("\n\nTop Expense Categories:");
                    for (NameAmount cat : s.topExpenseCategories) {
                        sb.append("\n• ").append(cat.name).append(": ").append(fmtMoney(cat.amount, privacyMode));
                    }
                }
                return new BotReply(intent, timeframe, sb.toString(), ActionType.OPEN_EXPENSES);
            }

            case PAYMENT_SPLIT: {
                StatsPeriodSummary s = dataSource.fetchPeriodSummary(timeframe);
                String text = "Payment Mode Split (" + s.periodLabel + "):\n"
                        + "• Cash: " + s.cashCount + " bills — " + fmtMoney(s.cashAmount, privacyMode) + "\n"
                        + "• Online / UPI: " + s.onlineCount + " bills — " + fmtMoney(s.onlineAmount, privacyMode) + "\n"
                        + "• Split: " + s.splitCount + " bills — " + fmtMoney(s.splitAmount, privacyMode);
                return new BotReply(intent, timeframe, text, ActionType.EXPORT_CSV);
            }

            case GST_VS_ESTIMATE: {
                StatsPeriodSummary s = dataSource.fetchPeriodSummary(timeframe);
                String text = "GST vs Estimate (" + s.periodLabel + "):\n"
                        + "• GST Tax Invoices: " + s.gstCount + " bills — " + fmtMoney(s.gstRevenue, privacyMode) + "\n"
                        + "• Estimate Bills: " + s.estimateCount + " bills — " + fmtMoney(s.estimateRevenue, privacyMode);
                return new BotReply(intent, timeframe, text, ActionType.EXPORT_CSV);
            }

            case SALES_SUMMARY:
            default: {
                StatsPeriodSummary s = dataSource.fetchPeriodSummary(timeframe);
                StringBuilder sb = new StringBuilder();
                sb.append("Sales Summary (").append(s.periodLabel).append("):\n");
                sb.append("• Bills: ").append(s.billCount)
                        .append(" (GST ").append(s.gstCount).append(", Est ").append(s.estimateCount).append(")\n");
                sb.append("• Gross Sales: ").append(fmtMoney(s.grossRevenue, privacyMode)).append("\n");
                sb.append("• Collected: ").append(fmtMoney(s.collectedAmount, privacyMode)).append("\n");
                sb.append("• Pending Udhar: ").append(fmtMoney(s.pendingDebt, privacyMode));
                if (s.hasPrev) {
                    double diff = s.grossRevenue - s.prevRevenue;
                    String sign = diff >= 0 ? "+" : "-";
                    String pctStr;
                    if (s.prevRevenue > 0.01) {
                        double pct = (diff / s.prevRevenue) * 100.0;
                        pctStr = String.format(Locale.US, " (%s%.1f%%)", pct >= 0 ? "+" : "", pct);
                    } else {
                        pctStr = "";
                    }
                    sb.append("\n• Vs Previous Period: ")
                            .append(sign).append(fmtMoney(Math.abs(diff), privacyMode))
                            .append(pctStr)
                            .append(" | Prev bills: ").append(s.prevBillCount);
                }
                return new BotReply(intent, timeframe, sb.toString(), ActionType.EXPORT_CSV);
            }
        }
    }

    private static boolean containsAny(String text, String... tokens) {
        for (String token : tokens) {
            if (text.contains(token)) return true;
        }
        return false;
    }

    private static String fmtMoney(double amount, boolean privacyMode) {
        if (privacyMode) return "₹ ••••";
        boolean neg = amount < 0;
        long rounded = Math.round(Math.abs(amount));
        String digits = Long.toString(rounded);
        if (digits.length() <= 3) {
            return (neg ? "-₹" : "₹") + digits;
        }
        StringBuilder sb = new StringBuilder(digits);
        int pos = sb.length() - 3;
        sb.insert(pos, ',');
        while (pos > 2) {
            pos -= 2;
            sb.insert(pos, ',');
        }
        return (neg ? "-₹" : "₹") + sb;
    }
}
