package com.example.billgenerator.models;

public class CustomOrder {
    public final int id;
    public final long customerId;
    public final String customerName;
    public final String customerPhone;
    public final String customerVillage;
    public final String itemTitle;
    public final String metalType;
    public final String purity;
    public final double targetWeight;
    public final double lockedRate;
    public final double estimatedTotal;
    public final double advancePaid;
    public final String dueDate;
    public final String assignedKarigar;
    public final String status;
    public final String notes;
    public final String createdAt;

    public CustomOrder(int id, long customerId, String customerName, String customerPhone, String customerVillage,
                       String itemTitle, String metalType, String purity, double targetWeight, double lockedRate,
                       double estimatedTotal, double advancePaid, String dueDate, String assignedKarigar,
                       String status, String notes, String createdAt) {
        this.id = id;
        this.customerId = customerId;
        this.customerName = customerName == null ? "" : customerName;
        this.customerPhone = customerPhone == null ? "" : customerPhone;
        this.customerVillage = customerVillage == null ? "" : customerVillage;
        this.itemTitle = itemTitle == null ? "" : itemTitle;
        this.metalType = metalType == null ? "Gold" : metalType;
        this.purity = purity == null ? "22K" : purity;
        this.targetWeight = targetWeight;
        this.lockedRate = lockedRate;
        this.estimatedTotal = estimatedTotal;
        this.advancePaid = advancePaid;
        this.dueDate = dueDate == null ? "" : dueDate;
        this.assignedKarigar = assignedKarigar == null ? "" : assignedKarigar;
        this.status = (status == null || status.trim().isEmpty()) ? "Pending" : status;
        this.notes = notes == null ? "" : notes;
        this.createdAt = createdAt == null ? "" : createdAt;
    }

    public double getBalanceDue() {
        return Math.max(0.0, estimatedTotal - advancePaid);
    }
}
