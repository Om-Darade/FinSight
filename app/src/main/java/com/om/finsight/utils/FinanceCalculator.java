package com.om.finsight.utils;

import com.om.finsight.models.BankAccount;
import com.om.finsight.models.CategorySummary;
import com.om.finsight.models.PersonSummary;
import com.om.finsight.models.Transaction;
import com.om.finsight.validation.TransactionValidator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Computes overall and per-account financial summaries strictly from confirmed (SUCCESS) transactions.
 */
public class FinanceCalculator {

    public static final class FinanceSummary {
        private final double initialBalance;
        private final double totalIncome;
        private final double totalExpenses;
        private final double balance;
        private final int totalCount;
        private final int confirmedCount;
        private final int excludedCount;
        private final int reviewCount;

        public FinanceSummary(
                double totalIncome,
                double totalExpenses,
                int totalCount,
                int confirmedCount,
                int excludedCount,
                int reviewCount) {
            this(0.0, totalIncome, totalExpenses, totalCount, confirmedCount, excludedCount, reviewCount);
        }

        public FinanceSummary(
                double initialBalance,
                double totalIncome,
                double totalExpenses,
                int totalCount,
                int confirmedCount,
                int excludedCount,
                int reviewCount) {
            this.initialBalance = initialBalance;
            this.totalIncome = totalIncome;
            this.totalExpenses = totalExpenses;
            this.balance = initialBalance + totalIncome - totalExpenses;
            this.totalCount = totalCount;
            this.confirmedCount = confirmedCount;
            this.excludedCount = excludedCount;
            this.reviewCount = reviewCount;
        }

        public double getInitialBalance() {
            return initialBalance;
        }

        public double getTotalIncome() {
            return totalIncome;
        }

        public double getTotalExpenses() {
            return totalExpenses;
        }

        public double getBalance() {
            return balance;
        }

        public int getTotalCount() {
            return totalCount;
        }

        public int getConfirmedCount() {
            return confirmedCount;
        }

        public int getExcludedCount() {
            return excludedCount;
        }

        public int getReviewCount() {
            return reviewCount;
        }

        /**
         * Returns the income share (0-100) relative to total cashflow (income + expenses).
         */
        public int getIncomeSharePercent() {
            double totalVolume = totalIncome + totalExpenses;
            if (totalVolume <= 0) {
                return 0;
            }
            return (int) Math.round((totalIncome * 100.0) / totalVolume);
        }

        public int getExpenseSharePercent() {
            double totalVolume = totalIncome + totalExpenses;
            if (totalVolume <= 0) {
                return 0;
            }
            return 100 - getIncomeSharePercent();
        }
    }

    public static final class AccountSummary {
        private final BankAccount account;
        private final double totalIncome;
        private final double totalExpenses;
        private final double currentBalance;
        private final int transactionCount;

        public AccountSummary(
                BankAccount account,
                double totalIncome,
                double totalExpenses,
                int transactionCount) {
            this.account = account;
            this.totalIncome = totalIncome;
            this.totalExpenses = totalExpenses;
            this.currentBalance = account.getInitialBalance() + totalIncome - totalExpenses;
            this.transactionCount = transactionCount;
        }

        public BankAccount getAccount() {
            return account;
        }

        public double getTotalIncome() {
            return totalIncome;
        }

        public double getTotalExpenses() {
            return totalExpenses;
        }

        public double getCurrentBalance() {
            return currentBalance;
        }

        public int getTransactionCount() {
            return transactionCount;
        }
    }

    private FinanceCalculator() {
    }

    public static FinanceSummary calculate(List<Transaction> transactions) {
        return calculate(transactions, null);
    }

    public static FinanceSummary calculate(List<Transaction> transactions, List<BankAccount> accounts) {
        double initialBalance = 0.0;
        if (accounts != null) {
            for (BankAccount acc : accounts) {
                if (acc != null) {
                    initialBalance += acc.getInitialBalance();
                }
            }
        }

        double income = 0.0;
        double expenses = 0.0;
        int totalCount = 0;
        int confirmedCount = 0;
        int excludedCount = 0;
        int reviewCount = 0;

        if (transactions != null) {
            boolean hasAccounts = accounts != null && !accounts.isEmpty();
            for (Transaction t : transactions) {
                if (t == null) {
                    continue;
                }
                if (Transaction.STATUS_NEEDS_REVIEW.equalsIgnoreCase(t.getStatus())
                        || "Uncategorized".equalsIgnoreCase(t.getCategory())) {
                    totalCount++;
                    reviewCount++;
                    if (Transaction.STATUS_NEEDS_REVIEW.equalsIgnoreCase(t.getStatus())) {
                        excludedCount++;
                        continue;
                    }
                    // Uncategorized confirmed transactions still count toward totals if they match accounts.
                }
                if (!TransactionValidator.affectsFinancialTotals(t)) {
                    totalCount++;
                    excludedCount++;
                    continue;
                }
                // When user has configured accounts, scope dashboard totals to those accounts or manual cash entries.
                if (hasAccounts && !matchesAnyAccountOrManual(t, accounts)) {
                    continue;
                }
                totalCount++;
                confirmedCount++;
                if (t.isInflow()) {
                    income += t.getAmount();
                } else if (t.isOutflow()) {
                    expenses += t.getAmount();
                }
            }
        }

        return new FinanceSummary(initialBalance, income, expenses, totalCount, confirmedCount, excludedCount, reviewCount);
    }

    private static boolean matchesAnyAccountOrManual(Transaction t, List<BankAccount> accounts) {
        if (Transaction.ORIGIN_MANUAL.equalsIgnoreCase(t.getOrigin())
                && (t.getAccount() == null || t.getAccount().trim().isEmpty())) {
            return true;
        }
        for (BankAccount acc : accounts) {
            if (acc != null && acc.matchesTransactionAccount(t.getAccount())) {
                return true;
            }
        }
        return false;
    }

    public static List<AccountSummary> calculateAccountSummaries(
            List<Transaction> transactions,
            List<BankAccount> accounts) {
        List<AccountSummary> summaries = new ArrayList<>();
        if (accounts == null || accounts.isEmpty()) {
            return summaries;
        }

        for (BankAccount acc : accounts) {
            if (acc == null) {
                continue;
            }
            double accIncome = 0.0;
            double accExpense = 0.0;
            int count = 0;

            if (transactions != null) {
                for (Transaction t : transactions) {
                    if (t == null || !acc.matchesTransactionAccount(t.getAccount())) {
                        continue;
                    }
                    count++;
                    if (!TransactionValidator.affectsFinancialTotals(t)) {
                        continue;
                    }
                    if (t.isInflow()) {
                        accIncome += t.getAmount();
                    } else if (t.isOutflow()) {
                        accExpense += t.getAmount();
                    }
                }
            }
            summaries.add(new AccountSummary(acc, accIncome, accExpense, count));
        }

        return summaries;
    }

    /**
     * Groups confirmed transactions into spending/income category summaries.
     */
    public static List<CategorySummary> calculateCategorySummaries(List<Transaction> transactions) {
        Map<String, double[]> totals = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();

        if (transactions != null) {
            for (Transaction t : transactions) {
                if (t == null || !TransactionValidator.affectsFinancialTotals(t)) {
                    continue;
                }
                String cat = (t.getCategory() != null && !t.getCategory().trim().isEmpty())
                        ? t.getCategory().trim()
                        : "Uncategorized";
                double[] pair = totals.get(cat);
                if (pair == null) {
                    pair = new double[2]; // [0]=expense, [1]=income
                    totals.put(cat, pair);
                    counts.put(cat, 0);
                }
                if (t.isOutflow()) {
                    pair[0] += t.getAmount();
                } else if (t.isInflow()) {
                    pair[1] += t.getAmount();
                }
                counts.put(cat, counts.get(cat) + 1);
            }
        }

        List<CategorySummary> result = new ArrayList<>();
        for (Map.Entry<String, double[]> entry : totals.entrySet()) {
            double[] pair = entry.getValue();
            result.add(new CategorySummary(entry.getKey(), pair[0], pair[1], counts.get(entry.getKey())));
        }
        Collections.sort(result, (a, b) -> Double.compare(
                b.getTotalExpense() + b.getTotalIncome(),
                a.getTotalExpense() + a.getTotalIncome()
        ));
        return result;
    }

    /**
     * Aggregates confirmed transactions per payee/friend/merchant (case-insensitive).
     */
    public static List<PersonSummary> calculatePeopleSummaries(List<Transaction> transactions) {
        return aggregateByLabel(transactions, false);
    }

    /**
     * Aggregates transactions within a category into merchant/restaurant/store sub-sections,
     * falling back to display title when merchant is absent.
     */
    public static List<PersonSummary> calculateCategoryMerchantBreakdown(List<Transaction> transactions) {
        return aggregateByLabel(transactions, true);
    }

    private static List<PersonSummary> aggregateByLabel(
            List<Transaction> transactions,
            boolean fallbackToTitle) {
        Map<String, String> displayNames = new LinkedHashMap<>();
        Map<String, double[]> totals = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, String> lastCat = new LinkedHashMap<>();
        Map<String, String> lastDate = new LinkedHashMap<>();

        if (transactions != null) {
            for (Transaction t : transactions) {
                if (t == null || !TransactionValidator.affectsFinancialTotals(t)) {
                    continue;
                }
                String rawName = t.getMerchant();
                if ((rawName == null || rawName.trim().isEmpty()) && fallbackToTitle) {
                    rawName = t.getDisplayTitle();
                }
                if (rawName == null || rawName.trim().isEmpty()) {
                    continue;
                }
                String key = rawName.trim().toLowerCase(Locale.US);
                if (!displayNames.containsKey(key)) {
                    displayNames.put(key, rawName.trim());
                    totals.put(key, new double[2]); // [0]=paid, [1]=received
                    counts.put(key, 0);
                    lastCat.put(key, t.getCategory() != null ? t.getCategory() : "");
                    lastDate.put(key, t.getDate() != null ? t.getDate() : "");
                }
                double[] pair = totals.get(key);
                if (t.isOutflow()) {
                    pair[0] += t.getAmount();
                } else if (t.isInflow()) {
                    pair[1] += t.getAmount();
                }
                counts.put(key, counts.get(key) + 1);
            }
        }

        List<PersonSummary> list = new ArrayList<>();
        for (String key : displayNames.keySet()) {
            double[] pair = totals.get(key);
            list.add(new PersonSummary(
                    displayNames.get(key),
                    pair[0],
                    pair[1],
                    counts.get(key),
                    lastCat.get(key),
                    lastDate.get(key)
            ));
        }
        Collections.sort(list, (a, b) -> Double.compare(
                b.getTotalPaid() + b.getTotalReceived(),
                a.getTotalPaid() + a.getTotalReceived()
        ));
        return list;
    }
}
