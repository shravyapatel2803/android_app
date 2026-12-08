package com.example.billgenerator.models;

public class GoldScheme {
    public final int id;
    public final long customerId;
    public final String customerName;
    public final String customerPhone;
    public final String customerVillage;
    public final String schemeName;
    public final String metalType;
    public final double monthlyAmount;
    public final int totalMonths;
    public final double bonusAmount;
    public final int paidMonths;
    public final double totalPaid;
    public final String startDate;
    public final String nextDueDate;
    public final String status;
    public final String notes;

    public GoldScheme(int id, long customerId, String customerName, String customerPhone,
                      String customerVillage, String schemeName, String metalType,
                      double monthlyAmount, int totalMonths, double bonusAmount,
                      int paidMonths, double totalPaid, String startDate,
                      String nextDueDate, String status, String notes) {
        this.id = id;
        this.customerId = customerId;
        this.customerName = customerName == null ? "" : customerName;
        this.customerPhone = customerPhone == null ? "" : customerPhone;
        this.customerVillage = customerVillage == null ? "" : customerVillage;
        this.schemeName = schemeName == null ? "" : schemeName;
        this.metalType = metalType == null || metalType.isEmpty() ? "Gold" : metalType;
        this.monthlyAmount = monthlyAmount;
        this.totalMonths = Math.max(1, totalMonths);
        this.bonusAmount = Math.max(0.0, bonusAmount);
        this.paidMonths = Math.max(0, paidMonths);
        this.totalPaid = Math.max(0.0, totalPaid);
        this.startDate = startDate == null ? "" : startDate;
        this.nextDueDate = nextDueDate == null ? "" : nextDueDate;
        this.status = status == null || status.isEmpty() ? "Active" : status;
        this.notes = notes == null ? "" : notes;
    }

    public double getMaturityValue() {
        return (monthlyAmount * totalMonths) + bonusAmount;
    }

    public double getRedeemableValue() {
        double earnedBonus = paidMonths >= totalMonths ? bonusAmount : 0.0;
        return totalPaid + earnedBonus;
    }

    public int getProgressPercent() {
        return Math.min(100, (int) Math.round((paidMonths * 100.0) / Math.max(1, totalMonths)));
    }
}
