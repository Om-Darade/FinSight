package com.om.finsight.models;

/**
 * Aggregated payment totals for a specific person, friend, or merchant.
 */
public class PersonSummary {

    private final String name;
    private final double totalPaid;
    private final double totalReceived;
    private final int transactionCount;
    private final String lastCategory;
    private final String lastDate;

    public PersonSummary(
            String name,
            double totalPaid,
            double totalReceived,
            int transactionCount,
            String lastCategory,
            String lastDate) {
        this.name = name;
        this.totalPaid = totalPaid;
        this.totalReceived = totalReceived;
        this.transactionCount = transactionCount;
        this.lastCategory = lastCategory;
        this.lastDate = lastDate;
    }

    public String getName() {
        return name;
    }

    public double getTotalPaid() {
        return totalPaid;
    }

    public double getTotalReceived() {
        return totalReceived;
    }

    public double getNetBalance() {
        return totalReceived - totalPaid;
    }

    public int getTransactionCount() {
        return transactionCount;
    }

    public String getLastCategory() {
        return lastCategory;
    }

    public String getLastDate() {
        return lastDate;
    }
}
