package com.om.finsight.models;

import java.util.Locale;

/**
 * Core transaction model representing a parsed SMS or manually entered financial record.
 */
public class Transaction {

    public static final String TYPE_INCOME = "Income";
    public static final String TYPE_EXPENSE = "Expense";
    public static final String TYPE_REFUND = "Refund";
    public static final String TYPE_UNKNOWN = "Unknown";

    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_REVERSED = "REVERSED";
    public static final String STATUS_NEEDS_REVIEW = "NEEDS_REVIEW";

    public static final String ORIGIN_MANUAL = "Manual";
    public static final String ORIGIN_SMS = "SMS";

    private long id;
    private double amount;
    private String type;
    private String status;
    private String category;
    private String description;
    private String merchant;
    private String paymentSource;
    private String referenceId;
    private String account;
    private String date;
    private String time;
    private String rawMessage;
    private String origin;
    private String dedupKey;
    private long createdAt;

    public Transaction() {
        this.id = -1;
        this.status = STATUS_SUCCESS;
        this.origin = ORIGIN_MANUAL;
        this.createdAt = System.currentTimeMillis();
    }

    public Transaction(
            double amount,
            String type,
            String status,
            String category,
            String description,
            String merchant,
            String paymentSource,
            String referenceId,
            String account,
            String date,
            String time,
            String rawMessage,
            String origin) {
        this.id = -1;
        this.amount = amount;
        this.type = type;
        this.status = status;
        this.category = category;
        this.description = description;
        this.merchant = merchant;
        this.paymentSource = paymentSource;
        this.referenceId = referenceId;
        this.account = account;
        this.date = date;
        this.time = time;
        this.rawMessage = rawMessage;
        this.origin = origin;
        this.createdAt = System.currentTimeMillis();
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public double getAmount() {
        return amount;
    }

    public void setAmount(double amount) {
        this.amount = amount;
    }

    public String getFormattedAmount() {
        return String.format(Locale.US, "%.2f", amount);
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getMerchant() {
        return merchant;
    }

    public void setMerchant(String merchant) {
        this.merchant = merchant;
    }

    public String getPaymentSource() {
        return paymentSource;
    }

    public void setPaymentSource(String paymentSource) {
        this.paymentSource = paymentSource;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public void setReferenceId(String referenceId) {
        this.referenceId = referenceId;
    }

    public String getAccount() {
        return account;
    }

    public void setAccount(String account) {
        this.account = account;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public String getRawMessage() {
        return rawMessage;
    }

    public void setRawMessage(String rawMessage) {
        this.rawMessage = rawMessage;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }

    public String getDedupKey() {
        return dedupKey;
    }

    public void setDedupKey(String dedupKey) {
        this.dedupKey = dedupKey;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    /**
     * Returns true only when this transaction represents confirmed incoming money.
     */
    public boolean isInflow() {
        return STATUS_SUCCESS.equalsIgnoreCase(status)
                && (TYPE_INCOME.equalsIgnoreCase(type) || TYPE_REFUND.equalsIgnoreCase(type));
    }

    /**
     * Returns true only when this transaction represents confirmed outgoing money.
     */
    public boolean isOutflow() {
        return STATUS_SUCCESS.equalsIgnoreCase(status)
                && TYPE_EXPENSE.equalsIgnoreCase(type);
    }

    /**
     * Returns a user-friendly title preferring description, then merchant, then category.
     */
    public String getDisplayTitle() {
        if (description != null && !description.trim().isEmpty()) {
            return description.trim();
        }
        if (merchant != null && !merchant.trim().isEmpty()) {
            return merchant.trim();
        }
        if (category != null && !category.trim().isEmpty()) {
            return category.trim();
        }
        return type != null ? type : "Transaction";
    }
}
