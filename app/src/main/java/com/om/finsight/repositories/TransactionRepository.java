package com.om.finsight.repositories;

import android.content.Context;

import com.om.finsight.DatabaseHelper;
import com.om.finsight.models.BankAccount;
import com.om.finsight.models.CategoryRule;
import com.om.finsight.models.CategorySummary;
import com.om.finsight.models.PersonSummary;
import com.om.finsight.models.Transaction;
import com.om.finsight.parser.SmsInboxReader;
import com.om.finsight.parser.SmsParser;
import com.om.finsight.utils.FinanceCalculator;
import com.om.finsight.validation.DuplicateChecker;
import com.om.finsight.validation.TransactionValidator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
        List<CategoryRule> customRules = dbHelper.getCustomCategories();
        Map<String, String> merchantRules = dbHelper.getMerchantRulesMap();
        Transaction parsed = SmsParser.parseSMS(rawSms, receivedAt, customRules, merchantRules);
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
        return syncFromDeviceInbox(context, maxMessages, null);
    }

    public InboxSyncSummary syncFromDeviceInbox(Context context, int maxMessages, Long fromDateStartMillis) {
        List<SmsInboxReader.InboxSmsMessage> messages =
                SmsInboxReader.readInboxMessages(context, maxMessages, fromDateStartMillis);
        return syncInboxMessages(messages, fromDateStartMillis);
    }

    /**
     * Processes a batch of inbox messages (oldest first) while preserving deduplication rules.
     */
    public InboxSyncSummary syncInboxMessages(List<SmsInboxReader.InboxSmsMessage> messages) {
        return syncInboxMessages(messages, null);
    }

    public InboxSyncSummary syncInboxMessages(
            List<SmsInboxReader.InboxSmsMessage> messages,
            Long fromDateStartMillis) {
        if (messages == null || messages.isEmpty()) {
            return new InboxSyncSummary(0, 0, 0, 0, 0);
        }

        int scanned = 0;
        int saved = 0;
        int review = 0;
        int duplicates = 0;
        int ignored = 0;

        // Process from oldest to newest so earlier records establish chronological order.
        for (int i = messages.size() - 1; i >= 0; i--) {
            SmsInboxReader.InboxSmsMessage msg = messages.get(i);
            if (msg == null || msg.getBody() == null) {
                continue;
            }
            if (fromDateStartMillis != null
                    && fromDateStartMillis > 0
                    && msg.getTimestampMillis() < fromDateStartMillis) {
                continue;
            }
            scanned++;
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

        return new InboxSyncSummary(scanned, saved, review, duplicates, ignored);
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
        boolean updated = dbHelper.updateTransaction(transaction);
        if (updated && transaction != null
                && transaction.getMerchant() != null
                && !transaction.getMerchant().trim().isEmpty()) {
            dbHelper.saveMerchantRule(transaction.getMerchant(), transaction.getCategory());
        }
        return updated;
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
        return getFilteredTransactions(typeFilter, dateFilter, dateFilter, accountDigitsFilter, null, null);
    }

    public List<Transaction> getFilteredTransactions(
            String typeFilter,
            String fromDate,
            String toDate,
            String accountDigitsFilter,
            String categoryFilter,
            String exactPayeeName) {
        List<Transaction> base = dbHelper.getFilteredTransactions(
                typeFilter, fromDate, toDate, null, categoryFilter, exactPayeeName
        );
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

    // ---------- Categories & People Ledger ----------

    public long addCustomCategory(CategoryRule rule) {
        return dbHelper.insertCustomCategory(rule);
    }

    public boolean deleteCustomCategory(long id) {
        return dbHelper.deleteCustomCategory(id);
    }

    public List<CategoryRule> getCustomCategories() {
        return dbHelper.getCustomCategories();
    }

    public List<String> getAllCategoryNames(String type) {
        Set<String> names = new LinkedHashSet<>();
        if (Transaction.TYPE_INCOME.equalsIgnoreCase(type) || Transaction.TYPE_REFUND.equalsIgnoreCase(type)) {
            names.addAll(Arrays.asList(
                    "Salary", "Refund", "Money Received", "Bank Credit",
                    "Friends & People", "Freelancing", "Business", "Investment", "Other Income"
            ));
        } else {
            names.addAll(Arrays.asList(
                    "Quick Commerce", "Online Purchases", "Food & Dining",
                    "Medical & Health", "Travel & Transport", "Bill Payments",
                    "Entertainment", "Friends & People", "UPI Payments",
                    "Debit Card Payments", "ATM Withdrawals", "Other Outgoing"
            ));
        }
        for (CategoryRule rule : dbHelper.getCustomCategories()) {
            if (type == null || type.isEmpty() || rule.getType().equalsIgnoreCase(type)) {
                names.add(rule.getName());
            }
        }
        return new ArrayList<>(names);
    }

    public List<String> getAllCategoryNames() {
        Set<String> all = new LinkedHashSet<>();
        all.addAll(getAllCategoryNames(Transaction.TYPE_EXPENSE));
        all.addAll(getAllCategoryNames(Transaction.TYPE_INCOME));
        return new ArrayList<>(all);
    }

    public List<CategorySummary> getCategorySummaries(String fromDate, String toDate) {
        List<Transaction> txns = getFilteredTransactions("All", fromDate, toDate, null, null, null);
        return FinanceCalculator.calculateCategorySummaries(txns);
    }

    public List<PersonSummary> getPeopleSummaries(String fromDate, String toDate, String categoryFilter) {
        List<Transaction> txns = getFilteredTransactions("All", fromDate, toDate, null, categoryFilter, null);
        return FinanceCalculator.calculatePeopleSummaries(txns);
    }

    public List<PersonSummary> getCategoryMerchantBreakdown(String category, String fromDate, String toDate) {
        List<Transaction> txns = getFilteredTransactions("All", fromDate, toDate, null, category, null);
        return FinanceCalculator.calculateCategoryMerchantBreakdown(txns);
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
