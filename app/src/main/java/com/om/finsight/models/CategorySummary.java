package com.om.finsight.models;

/**
 * Aggregated spending/income totals for a category group (e.g., Quick Commerce, Food & Dining, Medical).
 */
public class CategorySummary {

    private final String category;
    private final double totalExpense;
    private final double totalIncome;
    private final int transactionCount;

    public CategorySummary(String category, double totalExpense, double totalIncome, int transactionCount) {
        this.category = category;
        this.totalExpense = totalExpense;
        this.totalIncome = totalIncome;
        this.transactionCount = transactionCount;
    }

    public String getCategory() {
        return category;
    }

    public double getTotalExpense() {
        return totalExpense;
    }

    public double getTotalIncome() {
        return totalIncome;
    }

    public int getTransactionCount() {
        return transactionCount;
    }
}
