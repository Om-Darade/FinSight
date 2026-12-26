package com.om.finsight.utils;

import com.om.finsight.models.BankAccount;
import com.om.finsight.models.Transaction;
import com.om.finsight.validation.TransactionValidator;

import java.util.ArrayList;
import java.util.List;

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
            totalCount = transactions.size();
            for (Transaction t : transactions) {
                if (t == null) {
                    continue;
                }
                if (Transaction.STATUS_NEEDS_REVIEW.equalsIgnoreCase(t.getStatus())) {
                    reviewCount++;
                    excludedCount++;
                    continue;
                }
                if (!TransactionValidator.affectsFinancialTotals(t)) {
                    excludedCount++;
                    continue;
                }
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
}
