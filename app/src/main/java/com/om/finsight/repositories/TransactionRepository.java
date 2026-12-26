package com.om.finsight.repositories;

import android.content.Context;

import com.om.finsight.DatabaseHelper;
import com.om.finsight.models.BankAccount;
import com.om.finsight.models.Transaction;
import com.om.finsight.parser.SmsInboxReader;
import com.om.finsight.parser.SmsParser;
import com.om.finsight.utils.FinanceCalculator;
import com.om.finsight.validation.DuplicateChecker;
import com.om.finsight.validation.TransactionValidator;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Coordinates SMS parsing, validation, duplicate checking, SQLite persistence, and calculations.
 */
public class TransactionRepository {

    public enum SmsOutcome {
        SAVED,
        SAVED_FOR_REVIEW,
        DUPLICATE,
        UNRECOGNIZED
    }

    public static final class ProcessSmsResult {
        private final SmsOutcome outcome;
        private final Transaction transaction;
        private final String message;

        public ProcessSmsResult(SmsOutcome outcome, Transaction transaction, String message) {
            this.outcome = outcome;
            this.transaction = transaction;
            this.message = message;
        }

        public SmsOutcome getOutcome() {
            return outcome;
        }

        public Transaction getTransaction() {
            return transaction;
        }

        public String getMessage() {
            return message;
        }
    }

    public static final class InboxSyncSummary {
        private final int scannedCount;
        private final int savedCount;
        private final int reviewCount;
        private final int duplicateCount;
        private final int ignoredCount;

        public InboxSyncSummary(
                int scannedCount,
                int savedCount,
                int reviewCount,
                int duplicateCount,
                int ignoredCount) {
            this.scannedCount = scannedCount;
            this.savedCount = savedCount;
            this.reviewCount = reviewCount;
            this.duplicateCount = duplicateCount;
            this.ignoredCount = ignoredCount;
        }

        public int getScannedCount() {
            return scannedCount;
        }

        public int getSavedCount() {
            return savedCount;
        }

        public int getReviewCount() {
            return reviewCount;
        }

        public int getDuplicateCount() {
            return duplicateCount;
        }

        public int getIgnoredCount() {
            return ignoredCount;
        }
    }

    private final DatabaseHelper dbHelper;

    public TransactionRepository(Context context) {
        this.dbHelper = new DatabaseHelper(context.getApplicationContext());
    }

    /**
     * Executes the complete SMS processing workflow:
     * parse -> validate -> duplicate check -> persist to SQLite.
     */
    public ProcessSmsResult processAndSaveSms(String rawSms) {
        return processAndSaveSms(rawSms, new Date());
    }

    public ProcessSmsResult processAndSaveSms(String rawSms, Date receivedAt) {
        return processAndSaveSms(rawSms, receivedAt, false);
    }

    private ProcessSmsResult processAndSaveSms(String rawSms, Date receivedAt, boolean skipDismissed) {
        Transaction parsed = SmsParser.parseSMS(rawSms, receivedAt);
        TransactionValidator.ValidationResult validation = TransactionValidator.validate(parsed);

        if (!validation.isValid()) {
            return new ProcessSmsResult(
                    SmsOutcome.UNRECOGNIZED,
                    parsed,
                    validation.getReason()
            );
        }

        if (DuplicateChecker.isDuplicate(parsed, dbHelper)
                || (skipDismissed && dbHelper.isDismissedSms(parsed))) {
            return new ProcessSmsResult(
                    SmsOutcome.DUPLICATE,
                    parsed,
                    "Duplicate transaction detected. Existing record kept without adding a duplicate."
            );
        }

        if (parsed.getDedupKey() == null || parsed.getDedupKey().isEmpty()) {
            parsed.setDedupKey(DuplicateChecker.generateKey(parsed));
        }

        long id = dbHelper.insertTransaction(parsed);
        if (id == -1) {
            return new ProcessSmsResult(
                    SmsOutcome.UNRECOGNIZED,
                    parsed,
                    "Failed to save transaction to database."
            );
        }

        if (validation.isNeedsReview()) {
            return new ProcessSmsResult(
                    SmsOutcome.SAVED_FOR_REVIEW,
                    parsed,
                    validation.getReason()
            );
        }

        return new ProcessSmsResult(
                SmsOutcome.SAVED,
                parsed,
                buildStatusSummaryMessage(parsed)
        );
    }

    /**
     * Reads recent SMS from the device inbox and processes them through the standard pipeline.
     * Caller must ensure READ_SMS permission has been granted.
     */
    public InboxSyncSummary syncFromDeviceInbox(Context context, int maxMessages) {
        List<SmsInboxReader.InboxSmsMessage> messages =
                SmsInboxReader.readRecentInboxMessages(context, maxMessages);
        return syncInboxMessages(messages);
    }

    /**
     * Processes a batch of inbox messages (oldest first) while preserving deduplication rules.
     */
    public InboxSyncSummary syncInboxMessages(List<SmsInboxReader.InboxSmsMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return new InboxSyncSummary(0, 0, 0, 0, 0);
        }

        int saved = 0;
        int review = 0;
        int duplicates = 0;
        int ignored = 0;

        // Process from oldest to newest so earlier records establish chronological order.
        for (int i = messages.size() - 1; i >= 0; i--) {
            SmsInboxReader.InboxSmsMessage msg = messages.get(i);
            if (msg == null || msg.getBody() == null) {
                ignored++;
                continue;
            }
            Date receivedAt = new Date(msg.getTimestampMillis());
            ProcessSmsResult result = processAndSaveSms(msg.getBody(), receivedAt, true);
            switch (result.getOutcome()) {
                case SAVED:
                    saved++;
                    break;
                case SAVED_FOR_REVIEW:
                    review++;
                    break;
                case DUPLICATE:
                    duplicates++;
                    break;
                case UNRECOGNIZED:
                default:
                    ignored++;
                    break;
            }
        }

        return new InboxSyncSummary(messages.size(), saved, review, duplicates, ignored);
    }

    public long saveManualTransaction(Transaction transaction) {
        if (transaction == null) {
            return -1;
        }
        transaction.setOrigin(Transaction.ORIGIN_MANUAL);
        if (transaction.getStatus() == null || transaction.getStatus().trim().isEmpty()) {
            transaction.setStatus(Transaction.STATUS_SUCCESS);
        }
        return dbHelper.insertTransaction(transaction);
    }

    public boolean updateTransaction(Transaction transaction) {
        return dbHelper.updateTransaction(transaction);
    }

    public boolean deleteTransaction(long id) {
        return dbHelper.deleteTransaction(id);
    }

    public Transaction getTransactionById(long id) {
        return dbHelper.getTransactionById(id);
    }

    public List<Transaction> getAllTransactions() {
        return dbHelper.getAllTransactions();
    }

    public List<Transaction> getRecentTransactions(int limit) {
        return dbHelper.getRecentTransactions(limit);
    }

    public List<Transaction> getFilteredTransactions(String typeFilter, String dateFilter) {
        return getFilteredTransactions(typeFilter, dateFilter, null);
    }

    public List<Transaction> getFilteredTransactions(String typeFilter, String dateFilter, String accountDigitsFilter) {
        List<Transaction> base = dbHelper.getFilteredTransactions(typeFilter, dateFilter);
        if (accountDigitsFilter == null || accountDigitsFilter.trim().isEmpty()) {
            return base;
        }
        BankAccount matcher = new BankAccount("", accountDigitsFilter, 0);
        List<Transaction> filtered = new ArrayList<>();
        for (Transaction t : base) {
            if (matcher.matchesTransactionAccount(t.getAccount())) {
                filtered.add(t);
            }
        }
        return filtered;
    }

    public FinanceCalculator.FinanceSummary getFinanceSummary() {
        return FinanceCalculator.calculate(dbHelper.getAllTransactions(), dbHelper.getAllAccounts());
    }

    public long addAccount(BankAccount account) {
        return dbHelper.insertAccount(account);
    }

    public boolean updateAccount(BankAccount account) {
        return dbHelper.updateAccount(account);
    }

    public boolean deleteAccount(long accountId) {
        return dbHelper.deleteAccount(accountId);
    }

    public List<BankAccount> getAllAccounts() {
        return dbHelper.getAllAccounts();
    }

    public BankAccount findAccountForDigits(String digits) {
        if (digits == null || digits.trim().isEmpty()) {
            return null;
        }
        for (BankAccount acc : dbHelper.getAllAccounts()) {
            if (acc.matchesTransactionAccount(digits)) {
                return acc;
            }
        }
        return null;
    }

    public List<FinanceCalculator.AccountSummary> getAccountSummaries() {
        return FinanceCalculator.calculateAccountSummaries(dbHelper.getAllTransactions(), dbHelper.getAllAccounts());
    }

    private String buildStatusSummaryMessage(Transaction t) {
        String status = t.getStatus();
        if (Transaction.STATUS_FAILED.equalsIgnoreCase(status)) {
            return "Recorded as FAILED. Balance is unchanged.";
        }
        if (Transaction.STATUS_PENDING.equalsIgnoreCase(status)) {
            return "Recorded as PENDING. Not counted toward confirmed totals yet.";
        }
        if (Transaction.STATUS_REVERSED.equalsIgnoreCase(status)) {
            return "Recorded as REVERSED. Excluded from expenses and balance.";
        }
        if (Transaction.TYPE_REFUND.equalsIgnoreCase(t.getType())) {
            return "Refund recorded and added to balance.";
        }
        return "Transaction verified and saved to SQLite.";
    }
}
