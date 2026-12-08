package com.example.billgenerator.models;

public class Supplier {
    private int id;
    private String name;
    private String phone;
    private String address;
    private double cashBalance;
    private double goldBalanceG;
    private double silverBalanceG;

    public Supplier(int id, String name, String phone, String address) {
        this(id, name, phone, address, 0.0, 0.0, 0.0);
    }

    public Supplier(int id, String name, String phone, String address,
                    double cashBalance, double goldBalanceG, double silverBalanceG) {
        this.id = id;
        this.name = name;
        this.phone = phone;
        this.address = address;
        this.cashBalance = cashBalance;
        this.goldBalanceG = goldBalanceG;
        this.silverBalanceG = silverBalanceG;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public String getAddress() { return address; }
    public double getCashBalance() { return cashBalance; }
    public double getGoldBalanceG() { return goldBalanceG; }
    public double getSilverBalanceG() { return silverBalanceG; }
}
