package com.example.billgenerator.utils;

import androidx.annotation.Nullable;

import com.example.billgenerator.models.ReturnItem;

import java.util.List;

/**
 * Pure Java financial and settlement calculations for bill generation,
 * split cash/online payments, old-metal return deductions, and debt limits.
 */
public final class BillingCalculator {

    public static final double EPSILON = 0.001;

    private BillingCalculator() {}

    public static final class SplitPaymentSummary {
        public final double cashPaid;
        public final double onlinePaid;
        public final double totalPaid;
        public final double effectiveBillTotal;
        public final double remainingDebt;
        public final double debtToAdd;
        public final boolean isCreditAdjustment;

        public SplitPaymentSummary(double cashPaid,
                                   double onlinePaid,
                                   double totalPaid,
                                   double effectiveBillTotal,
                                   double remainingDebt,
                                   double debtToAdd,
                                   boolean isCreditAdjustment) {
            this.cashPaid = cashPaid;
            this.onlinePaid = onlinePaid;
            this.totalPaid = totalPaid;
            this.effectiveBillTotal = effectiveBillTotal;
            this.remainingDebt = remainingDebt;
            this.debtToAdd = debtToAdd;
            this.isCreditAdjustment = isCreditAdjustment;
        }
    }

    public static final class ReturnSettlementSummary {
        public final double totalReturnCredit;
        public final double finalBillTotal;
        public final double totalPaidOut;
        public final double netDebtChange;
        public final double extraPayoutDebt;

        public ReturnSettlementSummary(double totalReturnCredit,
                                       double finalBillTotal,
                                       double totalPaidOut,
                                       double netDebtChange,
                                       double extraPayoutDebt) {
            this.totalReturnCredit = totalReturnCredit;
            this.finalBillTotal = finalBillTotal;
            this.totalPaidOut = totalPaidOut;
            this.netDebtChange = netDebtChange;
            this.extraPayoutDebt = extraPayoutDebt;
        }
    }

    /**
     * Parses a formatted currency/number string (tolerating commas and whitespace).
     * Returns {@code 0.0} for null, blank, or invalid input.
     */
    public static double parseSafeAmount(@Nullable String raw) {
        if (raw == null) return 0.0;
        String clean = raw.trim().replace(",", "");
        if (clean.isEmpty()) return 0.0;
        try {
            double val = Double.parseDouble(clean);
            return Double.isFinite(val) ? val : 0.0;
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    public static double computeReturnDeductionTotal(@Nullable List<ReturnItem> returnItems) {
        if (returnItems == null || returnItems.isEmpty()) return 0.0;
        double sum = 0.0;
        for (ReturnItem item : returnItems) {
            if (item != null && item.getDeductAmount() > 0) {
                sum += item.getDeductAmount();
            }
        }
        return sum;
    }

    public static double computeNetAfterReturns(double originalManualTotal,
                                                @Nullable List<ReturnItem> returnItems,
                                                boolean returnsEnabled) {
        if (!returnsEnabled) return originalManualTotal;
        return originalManualTotal - computeReturnDeductionTotal(returnItems);
    }

    public static SplitPaymentSummary computeSplitPayment(double billTotal,
                                                            double cashPaid,
                                                            double onlinePaid,
                                                            boolean updateTotalToPaid) {
        double safeCash = Math.max(0.0, cashPaid);
        double safeOnline = Math.max(0.0, onlinePaid);
        double totalPaid = safeCash + safeOnline;

        if (updateTotalToPaid) {
            return new SplitPaymentSummary(safeCash, safeOnline, totalPaid, totalPaid, 0.0, 0.0, false);
        }

        double remainingDebt = billTotal - totalPaid;
        double debtToAdd = remainingDebt > EPSILON ? remainingDebt : 0.0;
        boolean isCredit = remainingDebt < -EPSILON;
        return new SplitPaymentSummary(safeCash, safeOnline, totalPaid, billTotal, remainingDebt, debtToAdd, isCredit);
    }

    public static ReturnSettlementSummary computeReturnOnlySettlement(double returnCreditTotal,
                                                                      double cashPaidOut,
                                                                      double onlinePaidOut) {
        double safeCredit = Math.max(0.0, returnCreditTotal);
        double finalTotal = -safeCredit;
        double totalPaidOut = Math.max(0.0, cashPaidOut) + Math.max(0.0, onlinePaidOut);
        double netDebtChange = finalTotal - totalPaidOut;
        double extraPayoutDebt = netDebtChange > EPSILON ? netDebtChange : 0.0;
        return new ReturnSettlementSummary(safeCredit, finalTotal, totalPaidOut, netDebtChange, extraPayoutDebt);
    }

    public static boolean isDebtLimitExceeded(double existingDebt, double newDebtToAdd, double limitAmount) {
        if (newDebtToAdd <= EPSILON || limitAmount <= 0.0) return false;
        return (existingDebt + newDebtToAdd) > (limitAmount + EPSILON);
    }

    public static String resolvePaymentMode(@Nullable String billType,
                                            @Nullable String customPaymentDetails) {
        if ("Return".equalsIgnoreCase(billType)
                && (customPaymentDetails == null || customPaymentDetails.contains("Return Credit"))) {
            return "Return Credit";
        }
        if (customPaymentDetails != null
                && customPaymentDetails.contains("Online")
                && customPaymentDetails.contains("Cash")) {
            return "Split (Cash/Online)";
        }
        if (customPaymentDetails != null && customPaymentDetails.contains("Online")) {
            return "Online / UPI";
        }
        return "Cash";
    }
}
