package com.om.finsight.validation;

import com.om.finsight.models.Transaction;

/**
 * Validates parsed or manual transactions and enforces balance-calculation safety rules.
 */
public class TransactionValidator {

    public static final class ValidationResult {
        private final boolean valid;
        private final boolean needsReview;
        private final String reason;

        public ValidationResult(boolean valid, boolean needsReview, String reason) {
            this.valid = valid;
            this.needsReview = needsReview;
            this.reason = reason;
        }

        public boolean isValid() {
            return valid;
        }

        public boolean isNeedsReview() {
            return needsReview;
        }

        public String getReason() {
            return reason;
        }
    }

    private TransactionValidator() {
    }

    public static boolean isValid(Transaction t) {
        ValidationResult result = validate(t);
        return result.isValid() && !result.isNeedsReview();
    }

    public static ValidationResult validate(Transaction t) {
        if (t == null) {
            return new ValidationResult(false, false, "Message is empty or could not be parsed.");
        }

        if (!Double.isFinite(t.getAmount()) || t.getAmount() <= 0) {
            return new ValidationResult(false, false, "No valid transaction amount found.");
        }

        if (Transaction.STATUS_NEEDS_REVIEW.equalsIgnoreCase(t.getStatus())) {
            return new ValidationResult(true, true, "Transaction type is uncertain; saved for review without changing balance.");
        }

        if (!isKnownType(t.getType())) {
            return new ValidationResult(false, false, "Message does not indicate a valid income, expense, or refund transaction.");
        }

        if (!isKnownStatus(t.getStatus())) {
            return new ValidationResult(false, false, "Unrecognized transaction status.");
        }

        return new ValidationResult(true, false, "Valid transaction.");
    }

    /**
     * Only confirmed SUCCESS transactions (Income, Refund, Expense) may change financial totals.
     * Failed, pending, reversed, and review-only transactions are excluded.
     */
    public static boolean affectsFinancialTotals(Transaction t) {
        if (t == null) {
            return false;
        }
        return t.isInflow() || t.isOutflow();
    }

    private static boolean isKnownType(String type) {
        return Transaction.TYPE_EXPENSE.equalsIgnoreCase(type)
                || Transaction.TYPE_INCOME.equalsIgnoreCase(type)
                || Transaction.TYPE_REFUND.equalsIgnoreCase(type);
    }

    private static boolean isKnownStatus(String status) {
        return Transaction.STATUS_SUCCESS.equalsIgnoreCase(status)
                || Transaction.STATUS_FAILED.equalsIgnoreCase(status)
                || Transaction.STATUS_PENDING.equalsIgnoreCase(status)
                || Transaction.STATUS_REVERSED.equalsIgnoreCase(status);
    }
}
