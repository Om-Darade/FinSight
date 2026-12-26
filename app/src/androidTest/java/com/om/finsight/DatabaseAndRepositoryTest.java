package com.om.finsight;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.om.finsight.models.BankAccount;
import com.om.finsight.models.CategoryRule;
import com.om.finsight.models.PersonSummary;
import com.om.finsight.models.Transaction;
import com.om.finsight.parser.SmsInboxReader;
import com.om.finsight.repositories.TransactionRepository;
import com.om.finsight.utils.FinanceCalculator;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DatabaseAndRepositoryTest {

    private Context context;
    private TransactionRepository repository;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase("finsight.db");
        repository = new TransactionRepository(context);
    }

    @Test
    public void fullEndToEndPersistenceDeduplicationUpdateDeleteAndFilters() {
        // 1. Income SMS (₹1,500)
        TransactionRepository.ProcessSmsResult incomeRes = repository.processAndSaveSms(
                "Dear Customer, INR 1,500.00 has been credited to your A/c XX5678 on 06-12-2026."
        );
        assertEquals(TransactionRepository.SmsOutcome.SAVED, incomeRes.getOutcome());

        // 2. Expense SMS (₹250)
        TransactionRepository.ProcessSmsResult expenseRes = repository.processAndSaveSms(
                "Your A/c XX1234 has been debited by Rs.250.00 on 06-12-2026 for UPI transaction to ZOMATO. Ref No 612345678901."
        );
        assertEquals(TransactionRepository.SmsOutcome.SAVED, expenseRes.getOutcome());

        // 3. Duplicate SMS (same message AND same Ref ID in different phrasing)
        assertEquals(TransactionRepository.SmsOutcome.DUPLICATE,
                repository.processAndSaveSms("Your A/c XX1234 has been debited by Rs.250.00 on 06-12-2026 for UPI transaction to ZOMATO. Ref No 612345678901.").getOutcome());
        assertEquals(TransactionRepository.SmsOutcome.DUPLICATE,
                repository.processAndSaveSms("Rs.250.00 debited to ZOMATO Ref No 612345678901.").getOutcome());

        // 4. Failed, Pending, Reversed, Refund, Needs Review, Promo, OTP
        assertEquals(TransactionRepository.SmsOutcome.SAVED,
                repository.processAndSaveSms("Your payment of Rs.300.00 to AMAZON has failed.").getOutcome());
        assertEquals(TransactionRepository.SmsOutcome.SAVED,
                repository.processAndSaveSms("Your payment of Rs.700.00 to FLIPKART is pending.").getOutcome());
        assertEquals(TransactionRepository.SmsOutcome.SAVED,
                repository.processAndSaveSms("Your payment of Rs.900.00 to SWIGGY has been reversed.").getOutcome());
        assertEquals(TransactionRepository.SmsOutcome.SAVED,
                repository.processAndSaveSms("Rs.450.00 refunded to your A/c XX1234 from AMAZON on 07-12-2026.").getOutcome());
        assertEquals(TransactionRepository.SmsOutcome.SAVED_FOR_REVIEW,
                repository.processAndSaveSms("Alert: Rs. 1,200.00 update on your A/c XX1234 Ref 998877.").getOutcome());
        assertEquals(TransactionRepository.SmsOutcome.UNRECOGNIZED,
                repository.processAndSaveSms("Congratulations! Get 20% cashback on your next purchase. Offer valid today.").getOutcome());
        assertEquals(TransactionRepository.SmsOutcome.UNRECOGNIZED,
                repository.processAndSaveSms("Your OTP for Rs. 500 transaction is 123456. Do not share.").getOutcome());

        // 5. Manual entries (identical manual coffees must both save!)
        Transaction manual1 = new Transaction(100.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_SUCCESS,
                "Food", "Coffee", "", "Manual", "", "", "2026-12-07", "09:00:00", null, Transaction.ORIGIN_MANUAL);
        Transaction manual2 = new Transaction(100.0, Transaction.TYPE_EXPENSE, Transaction.STATUS_SUCCESS,
                "Food", "Coffee", "", "Manual", "", "", "2026-12-07", "17:00:00", null, Transaction.ORIGIN_MANUAL);
        assertTrue(repository.saveManualTransaction(manual1) > 0);
        assertTrue(repository.saveManualTransaction(manual2) > 0);

        // 6. Verify totals after reopening repository (app restart simulation)
        // Confirmed inflows = 1500 (Income) + 450 (Refund) = 1950
        // Confirmed outflows = 250 (Zomato) + 100 + 100 = 450
        // Balance = 1500
        TransactionRepository reopened = new TransactionRepository(context);
        FinanceCalculator.FinanceSummary summary = reopened.getFinanceSummary();
        assertEquals(1950.0, summary.getTotalIncome(), 0.001);
        assertEquals(450.0, summary.getTotalExpenses(), 0.001);
        assertEquals(1500.0, summary.getBalance(), 0.001);
        assertEquals(1, summary.getReviewCount());

        // 7. Filter checks: All, Income (includes Refund), Expenses, Needs Review, Date
        assertEquals(9, reopened.getFilteredTransactions("All", null).size());
        assertEquals(2, reopened.getFilteredTransactions(Transaction.TYPE_INCOME, null).size());
        assertEquals(6, reopened.getFilteredTransactions("Expenses", null).size());
        assertEquals(1, reopened.getFilteredTransactions(Transaction.STATUS_NEEDS_REVIEW, null).size());
        assertEquals(2, reopened.getFilteredTransactions("All", "2026-12-06").size());
        assertEquals(3, reopened.getFilteredTransactions("All", "2026-12-07").size());

        // 8. Update status: mark Zomato expense REVERSED -> expenses drop by 250
        Transaction zomato = reopened.getTransactionById(expenseRes.getTransaction().getId());
        assertNotNull(zomato);
        zomato.setStatus(Transaction.STATUS_REVERSED);
        assertTrue(reopened.updateTransaction(zomato));
        FinanceCalculator.FinanceSummary afterReverse = reopened.getFinanceSummary();
        assertEquals(200.0, afterReverse.getTotalExpenses(), 0.001);
        assertEquals(1750.0, afterReverse.getBalance(), 0.001);

        // 9. Delete transaction
        assertTrue(reopened.deleteTransaction(manual1.getId()));
        assertNull(reopened.getTransactionById(manual1.getId()));
        assertEquals(100.0, reopened.getFinanceSummary().getTotalExpenses(), 0.001);
    }

    @Test
    public void upgradesLegacyV1DatabaseWithoutLosingData() {
        context.deleteDatabase("finsight.db");

        // Create a v1 schema database directly
        SQLiteDatabase v1Db = context.openOrCreateDatabase("finsight.db", Context.MODE_PRIVATE, null);
        v1Db.execSQL("CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT, amount REAL, category TEXT, description TEXT, transaction_date TEXT)");
        ContentValues cv = new ContentValues();
        cv.put("type", "Income");
        cv.put("amount", 5000.0);
        cv.put("category", "Salary");
        cv.put("description", "Legacy salary");
        cv.put("transaction_date", "2026-12-01 09:30:00");
        v1Db.insert("transactions", null, cv);
        v1Db.setVersion(1);
        v1Db.close();

        // Reopen with v2 DatabaseHelper -> triggers onUpgrade
        TransactionRepository upgradedRepo = new TransactionRepository(context);
        List<Transaction> list = upgradedRepo.getAllTransactions();
        assertEquals(1, list.size());
        Transaction migrated = list.get(0);
        assertEquals("Income", migrated.getType());
        assertEquals(5000.0, migrated.getAmount(), 0.001);
        assertEquals(Transaction.STATUS_SUCCESS, migrated.getStatus());
        assertEquals("2026-12-01", migrated.getDate());
        assertEquals("09:30:00", migrated.getTime());
        assertEquals(5000.0, upgradedRepo.getFinanceSummary().getBalance(), 0.001);
    }

    @Test
    public void syncInboxMessagesProcessesBatchAndSkipsDuplicatesOnResync() {
        long t1 = 1796550000000L;
        long t2 = 1796553600000L;
        List<SmsInboxReader.InboxSmsMessage> batch = Arrays.asList(
                new SmsInboxReader.InboxSmsMessage("HDFCBK", "Dear Customer, INR 2000.00 has been credited to your A/c XX5678 on 06-12-2026.", t1),
                new SmsInboxReader.InboxSmsMessage("HDFCBK", "Rs. 450 debited from your account towards UPI payment.", t2),
                new SmsInboxReader.InboxSmsMessage("HDFCBK", "Your payment of Rs.300.00 to AMAZON has failed.", t2),
                new SmsInboxReader.InboxSmsMessage("ALERT", "Alert: Rs. 1,200.00 update on your A/c XX1234 Ref 556677.", t2),
                new SmsInboxReader.InboxSmsMessage("PROMO", "Congratulations! Get 20% cashback on your next purchase. Offer valid today.", t2)
        );

        TransactionRepository.InboxSyncSummary firstSync = repository.syncInboxMessages(batch);
        assertEquals(5, firstSync.getScannedCount());
        assertEquals(3, firstSync.getSavedCount());
        assertEquals(1, firstSync.getReviewCount());
        assertEquals(0, firstSync.getDuplicateCount());
        assertEquals(1, firstSync.getIgnoredCount());

        // Balance = 2000 - 450 = 1550 (FAILED and NEEDS_REVIEW excluded)
        assertEquals(1550.0, repository.getFinanceSummary().getBalance(), 0.001);

        // Re-syncing the exact same inbox must skip all 4 previously saved messages as duplicates
        TransactionRepository.InboxSyncSummary secondSync = repository.syncInboxMessages(batch);
        assertEquals(5, secondSync.getScannedCount());
        assertEquals(0, secondSync.getSavedCount());
        assertEquals(0, secondSync.getReviewCount());
        assertEquals(4, secondSync.getDuplicateCount());
        assertEquals(1, secondSync.getIgnoredCount());
        assertEquals(1550.0, repository.getFinanceSummary().getBalance(), 0.001);

        // Delete the UPI Rs. 450 SMS transaction, then re-sync: it must NOT come back!
        Transaction upiTxn = null;
        for (Transaction t : repository.getAllTransactions()) {
            if (Math.abs(t.getAmount() - 450.0) < 0.01) {
                upiTxn = t;
                break;
            }
        }
        assertNotNull(upiTxn);
        assertTrue(repository.deleteTransaction(upiTxn.getId()));
        assertEquals(2000.0, repository.getFinanceSummary().getBalance(), 0.001);

        TransactionRepository.InboxSyncSummary thirdSync = repository.syncInboxMessages(batch);
        assertEquals(0, thirdSync.getSavedCount());
        assertEquals(4, thirdSync.getDuplicateCount());
        assertEquals(2000.0, repository.getFinanceSummary().getBalance(), 0.001);
    }

    @Test
    public void multiAccountTrackingCalculatesBalancesAndFiltersByDigits() {
        BankAccount hdfc = new BankAccount("HDFC Salary", "1234", 10000.0);
        BankAccount sbi = new BankAccount("SBI UPI", "56789", 2000.0);

        assertTrue(repository.addAccount(hdfc) > 0);
        assertTrue(repository.addAccount(sbi) > 0);
        // Duplicate digits rejected
        assertEquals(-1, repository.addAccount(new BankAccount("Dup", "1234", 500.0)));

        repository.processAndSaveSms("Your A/c XX1234 has been debited by Rs.250.00 for UPI transaction to ZOMATO.");
        repository.processAndSaveSms("INR 1500.00 credited to A/c *56789 towards Freelance.");

        List<FinanceCalculator.AccountSummary> summaries = repository.getAccountSummaries();
        assertEquals(2, summaries.size());
        assertEquals(9750.0, summaries.get(0).getCurrentBalance(), 0.001);
        assertEquals(3500.0, summaries.get(1).getCurrentBalance(), 0.001);
        assertEquals(13250.0, repository.getFinanceSummary().getBalance(), 0.001);

        assertEquals(1, repository.getFilteredTransactions("All", null, "1234").size());
        assertEquals(1, repository.getFilteredTransactions("All", null, "56789").size());
    }

    @Test
    public void syncInboxMessagesRespectsCutoffDateAndIgnoresOlderSms() {
        long dec25 = 1798156800000L; // earlier
        long dec26Start = 1798243200000L; // cutoff
        long dec26Noon = dec26Start + 43200000L;

        List<SmsInboxReader.InboxSmsMessage> batch = Arrays.asList(
                new SmsInboxReader.InboxSmsMessage("HDFCBK", "Rs. 999 debited from A/c XX1234 towards ZOMATO.", dec25),
                new SmsInboxReader.InboxSmsMessage("HDFCBK", "Rs. 350 debited from A/c XX1234 towards SWIGGY.", dec26Noon)
        );

        TransactionRepository.InboxSyncSummary summary = repository.syncInboxMessages(batch, dec26Start);
        assertEquals(1, summary.getScannedCount());
        assertEquals(1, summary.getSavedCount());

        List<Transaction> all = repository.getAllTransactions();
        assertEquals(1, all.size());
        assertEquals(350.0, all.get(0).getAmount(), 0.001);
    }

    @Test
    public void categoryLearningCustomTypesAndPeopleDateLedgerWorkEndToEnd() {
        // 1. Custom category with keywords
        assertTrue(repository.addCustomCategory(new CategoryRule("Gym", Transaction.TYPE_EXPENSE, "cult,gym")) > 0);
        TransactionRepository.ProcessSmsResult gymRes = repository.processAndSaveSms(
                "Rs. 1500 paid to CULT FIT on 25-12-2026 via UPI."
        );
        assertEquals("Gym", gymRes.getTransaction().getCategory());

        // 2. Quick Commerce grouping
        TransactionRepository.ProcessSmsResult zeptoRes = repository.processAndSaveSms(
                "Rs. 250 paid to ZEPTO on 25-12-2026 via UPI."
        );
        TransactionRepository.ProcessSmsResult blinkitRes = repository.processAndSaveSms(
                "Rs. 300 paid to BLINKIT on 26-12-2026 via UPI."
        );
        assertEquals("Quick Commerce", zeptoRes.getTransaction().getCategory());
        assertEquals("Quick Commerce", blinkitRes.getTransaction().getCategory());

        // 3. Unknown friend goes to Uncategorized (Review), user labels -> learned rule applies next time!
        TransactionRepository.ProcessSmsResult ramesh1 = repository.processAndSaveSms(
                "Rs. 500 paid to RAMESH on 25-12-2026 via UPI."
        );
        assertEquals("Uncategorized", ramesh1.getTransaction().getCategory());
        assertEquals(1, repository.getFilteredTransactions(Transaction.STATUS_NEEDS_REVIEW, null, null).size());

        Transaction rameshTxn = ramesh1.getTransaction();
        rameshTxn.setCategory("Friends & People");
        assertTrue(repository.updateTransaction(rameshTxn));
        assertEquals(0, repository.getFilteredTransactions(Transaction.STATUS_NEEDS_REVIEW, null, null).size());

        // Next SMS from RAMESH auto-classifies as Friends & People
        TransactionRepository.ProcessSmsResult ramesh2 = repository.processAndSaveSms(
                "RAMESH sent you Rs. 200 on 26-12-2026 via UPI."
        );
        assertEquals("Friends & People", ramesh2.getTransaction().getCategory());

        // 4. Date-filtered People Ledger totals for RAMESH
        List<PersonSummary> allDates = repository.getPeopleSummaries(null, null, "Friends & People");
        assertEquals(1, allDates.size());
        assertEquals(500.0, allDates.get(0).getTotalPaid(), 0.001);
        assertEquals(200.0, allDates.get(0).getTotalReceived(), 0.001);

        List<PersonSummary> dec26Only = repository.getPeopleSummaries("2026-12-26", "2026-12-26", "Friends & People");
        assertEquals(1, dec26Only.size());
        assertEquals(0.0, dec26Only.get(0).getTotalPaid(), 0.001);
        assertEquals(200.0, dec26Only.get(0).getTotalReceived(), 0.001);

        // 5. Sub-sections inside Quick Commerce (Blinkit, Zepto)
        List<PersonSummary> qcSubs = repository.getCategoryMerchantBreakdown("Quick Commerce", null, null);
        assertEquals(2, qcSubs.size());
        assertEquals("BLINKIT", qcSubs.get(0).getName());
        assertEquals("ZEPTO", qcSubs.get(1).getName());
    }
}
