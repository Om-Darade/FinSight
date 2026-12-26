package com.om.finsight.validation;

import com.om.finsight.DatabaseHelper;
import com.om.finsight.models.Transaction;

import java.util.Locale;

/**
 * Checks SQLite persistence to prevent duplicate SMS transactions from being recorded multiple times.
 */
public class DuplicateChecker {

    private DuplicateChecker() {
    }

    /**
     * Builds a deterministic deduplication key for a transaction.
     */
    public static String generateKey(Transaction t) {
        if (t == null) {
            return "";
        }
        if (t.getDedupKey() != null && !t.getDedupKey().trim().isEmpty()) {
            return t.getDedupKey().trim();
        }
        if (t.getReferenceId() != null && !t.getReferenceId().trim().isEmpty()) {
            return "ref:" + clean(t.getReferenceId());
        }
        return "txn:" + t.getFormattedAmount()
                + "|" + clean(t.getType())
                + "|" + clean(t.getStatus())
                + "|" + clean(t.getMerchant())
                + "|" + clean(t.getDate())
                + "|" + clean(t.getAccount());
    }

    public static boolean isDuplicate(Transaction t, DatabaseHelper dbHelper) {
        if (t == null || dbHelper == null) {
            return false;
        }
        if (t.getReferenceId() != null && !t.getReferenceId().trim().isEmpty()) {
            if (dbHelper.existsByReferenceId(t.getReferenceId())) {
                return true;
            }
        }
        String key = generateKey(t);
        if (!key.isEmpty() && dbHelper.existsByDedupKey(key)) {
            return true;
        }
        if (Transaction.ORIGIN_SMS.equalsIgnoreCase(t.getOrigin())
                && t.getRawMessage() != null
                && !t.getRawMessage().trim().isEmpty()) {
            return dbHelper.existsByRawSms(t.getRawMessage());
        }
        return false;
    }

    private static String clean(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().toLowerCase(Locale.US).replace("|", " ");
    }
}
