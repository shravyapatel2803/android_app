package com.example.billgenerator.models;

public class Expense {
    public int id;
    public String title;
    public double amount;
    public String category;
    public String date;

    public Expense(int id, String title, double amount, String category, String date) {
        this.id = id;
        this.title = title;
        this.amount = amount;
        this.category = category;
        this.date = date;
    }
}
