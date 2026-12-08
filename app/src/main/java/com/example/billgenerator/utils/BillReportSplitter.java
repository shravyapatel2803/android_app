package com.example.billgenerator.utils;

import com.example.billgenerator.models.BillHistoryModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class BillReportSplitter {

    public enum ReportCategory {
        ALL,
        ESTIMATE,
        GST,
        RETURN
    }

    public static final class SplitResult {
        public final List<BillHistoryModel> estimateBills;
        public final List<BillHistoryModel> gstBills;
        public final List<BillHistoryModel> returnBills;

        public SplitResult(List<BillHistoryModel> estimateBills,
                           List<BillHistoryModel> gstBills,
                           List<BillHistoryModel> returnBills) {
            this.estimateBills = Collections.unmodifiableList(estimateBills);
            this.gstBills = Collections.unmodifiableList(gstBills);
            this.returnBills = Collections.unmodifiableList(returnBills);
        }
    }

    private BillReportSplitter() {
    }

    public static boolean isGstBill(BillHistoryModel bill) {
        if (bill == null || bill.billType == null) return false;
        return "GST".equalsIgnoreCase(bill.billType.trim())
                || "GST Bill".equalsIgnoreCase(bill.billType.trim());
    }

    public static boolean isReturnBill(BillHistoryModel bill) {
        if (bill == null) return false;
        if (bill.billType != null && "Return".equalsIgnoreCase(bill.billType.trim())) {
            return true;
        }
        return !isGstBill(bill) && bill.totalAmount < 0;
    }

    public static boolean isEstimateBill(BillHistoryModel bill) {
        return bill != null && !isGstBill(bill) && !isReturnBill(bill);
    }

    public static List<BillHistoryModel> filterByCategory(List<BillHistoryModel> bills, ReportCategory category) {
        if (bills == null || bills.isEmpty()) {
            return new ArrayList<>();
        }
        if (category == null || category == ReportCategory.ALL) {
            return new ArrayList<>(bills);
        }
        List<BillHistoryModel> result = new ArrayList<>();
        for (BillHistoryModel bill : bills) {
            if (bill == null) continue;
            switch (category) {
                case GST:
                    if (isGstBill(bill)) result.add(bill);
                    break;
                case RETURN:
                    if (isReturnBill(bill)) result.add(bill);
                    break;
                case ESTIMATE:
                default:
                    if (isEstimateBill(bill)) result.add(bill);
                    break;
            }
        }
        return result;
    }

    public static SplitResult split(List<BillHistoryModel> bills) {
        List<BillHistoryModel> estimates = new ArrayList<>();
        List<BillHistoryModel> gsts = new ArrayList<>();
        List<BillHistoryModel> returns = new ArrayList<>();
        if (bills != null) {
            for (BillHistoryModel bill : bills) {
                if (bill == null) continue;
                if (isGstBill(bill)) {
                    gsts.add(bill);
                } else if (isReturnBill(bill)) {
                    returns.add(bill);
                } else {
                    estimates.add(bill);
                }
            }
        }
        return new SplitResult(estimates, gsts, returns);
    }

    public static String getBaseFileName(ReportCategory category) {
        if (category == null) return "Detailed_Bill_Report";
        switch (category) {
            case ESTIMATE:
                return "Detailed_Estimate_Bills";
            case GST:
                return "Detailed_GST_Bills";
            case RETURN:
                return "Detailed_Return_Bills";
            case ALL:
            default:
                return "Detailed_Bill_Report";
        }
    }
}
