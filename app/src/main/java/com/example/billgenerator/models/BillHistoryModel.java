package com.example.billgenerator.models;

public class BillHistoryModel {
    public final int billId;
    public final String customerName;
    public final String billDate;
    public final String rawBillDate;
    public final double totalAmount;
    public final double debtAmount;
    public final double paidAmount;
    public final String billType;
    public final String paymentMode;

    public BillHistoryModel(int billId, String customerName, String billDate, double totalAmount) {
        this(billId, customerName, billDate, billDate, totalAmount, 0.0);
    }

    public BillHistoryModel(int billId, String customerName, String billDate, String rawBillDate, double totalAmount, double debtAmount) {
        this(billId, customerName, billDate, rawBillDate, totalAmount, debtAmount,
                Math.max(0.0, totalAmount - debtAmount), "Estimate", "Cash");
    }

    public BillHistoryModel(int billId, String customerName, String billDate, String rawBillDate,
                            double totalAmount, double debtAmount, double paidAmount,
                            String billType, String paymentMode) {
        this.billId = billId;
        this.customerName = customerName;
        this.billDate = billDate;
        this.rawBillDate = rawBillDate;
        this.totalAmount = totalAmount;
        this.debtAmount = debtAmount;
        this.paidAmount = paidAmount;
        this.billType = (billType == null || billType.trim().isEmpty()) ? "Estimate" : billType.trim();
        this.paymentMode = (paymentMode == null || paymentMode.trim().isEmpty()) ? "Cash" : paymentMode.trim();
    }
}
