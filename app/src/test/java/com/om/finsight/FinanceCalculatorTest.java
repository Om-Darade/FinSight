package com.om.finsight;

import com.om.finsight.models.BankAccount;
import com.om.finsight.models.CategorySummary;
import com.om.finsight.models.PersonSummary;
import com.om.finsight.models.Transaction;
import com.om.finsight.utils.FinanceCalculator;
import com.om.finsight.validation.TransactionValidator;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class FinanceCalculatorTest {

    @Test
    public void calculatesTotalsIgnoringFailedPendingReversedAndReview() {
        Transaction income = makeTxn(1500.0, Transaction.TYPE_INCOME, Transaction.STATUS_SUCCESS);
        Transaction refund = makeTxn(450.0, Transaction.TYPE_REFUND, Transaction.STATUS_SUCCESS);
        Transaction expense = makeTxn(250.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_SUCCESS);
        Transaction failed = makeTxn(300.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_FAILED);
        Transaction pending = makeTxn(700.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_PENDING);
        Transaction reversed = makeTxn(900.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_REVERSED);
        Transaction review = makeTxn(1200.0, Transaction.TYPE_UNKNOWN, Transaction.STATUS_NEEDS_REVIEW);

        FinanceCalculator.FinanceSummary summary = FinanceCalculator.calculate(
                Arrays.asList(income, refund, expense, failed, pending, reversed, review)
        );

        assertEquals(1950.0, summary.getTotalIncome(), 0.001);
        assertEquals(250.0, summary.getTotalExpenses(), 0.001);
        assertEquals(1700.0, summary.getBalance(), 0.001);
        assertEquals(7, summary.getTotalCount());
        assertEquals(3, summary.getConfirmedCount());
        assertEquals(4, summary.getExcludedCount());
        assertEquals(1, summary.getReviewCount());
    }

    @Test
    public void handlesEmptyListGracefully() {
        FinanceCalculator.FinanceSummary summary = FinanceCalculator.calculate(Collections.emptyList());
        assertEquals(0.0, summary.getTotalIncome(), 0.001);
        assertEquals(0.0, summary.getTotalExpenses(), 0.001);
        assertEquals(0.0, summary.getBalance(), 0.001);
        assertEquals(0, summary.getIncomeSharePercent());
        assertEquals(0, summary.getExpenseSharePercent());
    }

    @Test
    public void rejectsZeroAndNegativeAmounts() {
        Transaction zero = makeTxn(0.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_SUCCESS);
        Transaction negative = makeTxn(-50.0, Transaction.TYPE_INCOME, Transaction.STATUS_SUCCESS);

        assertFalse(TransactionValidator.validate(zero).isValid());
        assertFalse(TransactionValidator.validate(negative).isValid());
    }

    @Test
    public void calculatesPerAccountAndOverallBalancesFromInitialBalances() {
        BankAccount hdfc = new BankAccount("HDFC", "1234", 10000.0);
        BankAccount sbi = new BankAccount("SBI", "56789", 5000.0);

        Transaction hdfcIncome = makeTxnWithAccount(2000.0, Transaction.TYPE_INCOME, Transaction.STATUS_SUCCESS, "1234");
        Transaction hdfcExpense = makeTxnWithAccount(500.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_SUCCESS, "1234");
        Transaction hdfcFailed = makeTxnWithAccount(900.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_FAILED, "1234");
        Transaction sbiExpense = makeTxnWithAccount(1200.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_SUCCESS, "56789");

        List<Transaction> txns = Arrays.asList(hdfcIncome, hdfcExpense, hdfcFailed, sbiExpense);
        List<BankAccount> accounts = Arrays.asList(hdfc, sbi);

        List<FinanceCalculator.AccountSummary> perAccount =
                FinanceCalculator.calculateAccountSummaries(txns, accounts);
        assertEquals(2, perAccount.size());
        assertEquals(11500.0, perAccount.get(0).getCurrentBalance(), 0.001); // 10000 + 2000 - 500
        assertEquals(3800.0, perAccount.get(1).getCurrentBalance(), 0.001);  // 5000 - 1200

        FinanceCalculator.FinanceSummary overall = FinanceCalculator.calculate(txns, accounts);
        assertEquals(15000.0, overall.getInitialBalance(), 0.001);
        assertEquals(15300.0, overall.getBalance(), 0.001); // 15000 + 2000 - 1700
    }

    @Test
    public void calculatesCategoryGroupsAndPeopleLedgerTotals() {
        Transaction zepto = new Transaction(200.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_SUCCESS,
                "Quick Commerce", "Zepto", "ZEPTO", "UPI", "", "1234", "2026-12-26", "10:00:00", null, Transaction.ORIGIN_SMS);
        Transaction blinkit = new Transaction(300.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_SUCCESS,
                "Quick Commerce", "Blinkit", "BLINKIT", "UPI", "", "1234", "2026-12-26", "11:00:00", null, Transaction.ORIGIN_SMS);
        Transaction paidRahul = new Transaction(500.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_SUCCESS,
                "Friends & People", "Rahul", "RAHUL", "UPI", "", "1234", "2026-12-26", "12:00:00", null, Transaction.ORIGIN_SMS);
        Transaction recvRahul = new Transaction(200.0, Transaction.TYPE_INCOME, Transaction.STATUS_SUCCESS,
                "Friends & People", "Rahul", "Rahul", "UPI", "", "1234", "2026-12-26", "13:00:00", null, Transaction.ORIGIN_SMS);

        List<Transaction> txns = Arrays.asList(zepto, blinkit, paidRahul, recvRahul);

        List<CategorySummary> cats = FinanceCalculator.calculateCategorySummaries(txns);
        assertEquals(2, cats.size());
        assertEquals("Friends & People", cats.get(0).getCategory());
        assertEquals(500.0, cats.get(0).getTotalExpense(), 0.001);
        assertEquals(200.0, cats.get(0).getTotalIncome(), 0.001);
        assertEquals("Quick Commerce", cats.get(1).getCategory());
        assertEquals(500.0, cats.get(1).getTotalExpense(), 0.001);

        List<PersonSummary> people = FinanceCalculator.calculatePeopleSummaries(txns);
        assertEquals(3, people.size());
        PersonSummary rahul = people.get(0);
        assertEquals("RAHUL", rahul.getName());
        assertEquals(500.0, rahul.getTotalPaid(), 0.001);
        assertEquals(200.0, rahul.getTotalReceived(), 0.001);
        assertEquals(-300.0, rahul.getNetBalance(), 0.001);

        List<PersonSummary> qcSubs = FinanceCalculator.calculateCategoryMerchantBreakdown(
                Arrays.asList(zepto, blinkit)
        );
        assertEquals(2, qcSubs.size());
        assertEquals("BLINKIT", qcSubs.get(0).getName());
        assertEquals(300.0, qcSubs.get(0).getTotalPaid(), 0.001);
        assertEquals("ZEPTO", qcSubs.get(1).getName());
        assertEquals(200.0, qcSubs.get(1).getTotalPaid(), 0.001);
    }

    private Transaction makeTxn(double amount, String type, String status) {
        return makeTxnWithAccount(amount, type, status, "");
    }

    private Transaction makeTxnWithAccount(double amount, String type, String status, String account) {
        return new Transaction(
                amount,
                type,
                status,
                "Test",
                "Test",
                "",
                "UPI",
                "",
                account,
                "2026-12-25",
                "10:00:00",
                null,
                Transaction.ORIGIN_SMS
        );
    }
}
