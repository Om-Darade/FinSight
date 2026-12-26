package com.om.finsight.models;

import java.util.Locale;

/**
 * Represents a user-configured bank account or card identified by its last 4-5 digits.
 */
public class BankAccount {

    private long id;
    private String name;
    private String accountDigits;
    private double initialBalance;
    private long createdAt;

    public BankAccount() {
        this.id = -1;
        this.createdAt = System.currentTimeMillis();
    }

    public BankAccount(String name, String accountDigits, double initialBalance) {
        this.id = -1;
        this.name = name != null ? name.trim() : "";
        this.accountDigits = normalizeDigits(accountDigits);
        this.initialBalance = initialBalance;
        this.createdAt = System.currentTimeMillis();
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name != null ? name.trim() : "";
    }

    public String getAccountDigits() {
        return accountDigits;
    }

    public void setAccountDigits(String accountDigits) {
        this.accountDigits = normalizeDigits(accountDigits);
    }

    public double getInitialBalance() {
        return initialBalance;
    }

    public void setInitialBalance(double initialBalance) {
        this.initialBalance = initialBalance;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public String getDisplayLabel() {
        return name + " (••" + accountDigits + ")";
    }

    public static String normalizeDigits(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("\\D+", "");
    }

    public static boolean isValidDigits(String raw) {
        String digits = normalizeDigits(raw);
        return digits.length() == 4 || digits.length() == 5;
    }

    /**
     * Matches an account's 4-5 digits against the digits extracted from a transaction.
     */
    public boolean matchesTransactionAccount(String txnAccount) {
        String txDigits = normalizeDigits(txnAccount);
        if (accountDigits == null || accountDigits.isEmpty() || txDigits.isEmpty()) {
            return false;
        }
        if (txDigits.equals(accountDigits)) {
            return true;
        }
        if (txDigits.length() > accountDigits.length() && txDigits.endsWith(accountDigits)) {
            return true;
        }
        return accountDigits.length() > txDigits.length()
                && txDigits.length() >= 4
                && accountDigits.endsWith(txDigits);
    }

    @Override
    public String toString() {
        return String.format(Locale.US, "%s (••%s)", name, accountDigits);
    }
}
