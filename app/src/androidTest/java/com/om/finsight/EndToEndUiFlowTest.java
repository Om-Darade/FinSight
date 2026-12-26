package com.om.finsight;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.om.finsight.models.Transaction;
import com.om.finsight.repositories.TransactionRepository;
import com.om.finsight.utils.ThemeManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

/**
 * End-to-end UI test launching every FinSight Activity on the emulator and verifying real view states
 * and SQLite persistence across Activity lifecycles.
 */
@RunWith(AndroidJUnit4.class)
public class EndToEndUiFlowTest {

    private Context targetContext;

    @Before
    public void resetDatabase() {
        targetContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        targetContext.deleteDatabase("finsight.db");
        ThemeManager.setThemeMode(targetContext, ThemeManager.MODE_LIGHT);
    }

    @Test
    public void completeUserJourneyAcrossAllScreensAndRestart() throws InterruptedException {
        // 1. Launch MainActivity -> verify empty state and Day/Night toggle button
        try (ActivityScenario<MainActivity> main = ActivityScenario.launch(MainActivity.class)) {
            Thread.sleep(650);
            main.onActivity(activity -> {
                assertEquals("₹ 0.00", textOf(activity, R.id.txtBalance));
                assertEquals("₹ 0.00", textOf(activity, R.id.txtIncome));
                assertEquals("₹ 0.00", textOf(activity, R.id.txtExpense));
                assertEquals(View.VISIBLE, activity.findViewById(R.id.txtEmptyRecent).getVisibility());
                assertEquals("🌙 Night", textOf(activity, R.id.btnThemeToggle));
            });
        }

        // 2. Manual Income via AddTransactionActivity (+ ₹2,500)
        Intent incomeIntent = new Intent(targetContext, AddTransactionActivity.class);
        incomeIntent.putExtra("type", Transaction.TYPE_INCOME);
        try (ActivityScenario<AddTransactionActivity> addIncome = ActivityScenario.launch(incomeIntent)) {
            addIncome.onActivity(activity -> {
                assertEquals("Income", textOf(activity, R.id.txtTransactionType));
                ((EditText) activity.findViewById(R.id.edtAmount)).setText("2500");
                ((EditText) activity.findViewById(R.id.edtDescription)).setText("Monthly Salary");
                activity.findViewById(R.id.btnSaveTransaction).performClick();
                assertTrue(activity.isFinishing());
            });
        }

        // 3. Manual Expense via AddTransactionActivity (- ₹300)
        Intent expenseIntent = new Intent(targetContext, AddTransactionActivity.class);
        expenseIntent.putExtra("type", Transaction.TYPE_EXPENSE);
        try (ActivityScenario<AddTransactionActivity> addExpense = ActivityScenario.launch(expenseIntent)) {
            addExpense.onActivity(activity -> {
                assertEquals("Expense", textOf(activity, R.id.txtTransactionType));
                ((EditText) activity.findViewById(R.id.edtAmount)).setText("300");
                ((EditText) activity.findViewById(R.id.edtDescription)).setText("Lunch");
                activity.findViewById(R.id.btnSaveTransaction).performClick();
                assertTrue(activity.isFinishing());
            });
        }

        // 4. SmsImportActivity: test every SMS type (UPI Expense, Duplicate, Failed, Pending, Reversed, Refund, Needs Review, Promo)
        try (ActivityScenario<SmsImportActivity> smsScreen = ActivityScenario.launch(SmsImportActivity.class)) {
            smsScreen.onActivity(activity -> {
                EditText input = activity.findViewById(R.id.edtSmsMessage);
                Button analyze = activity.findViewById(R.id.btnAnalyzeSmsAction);
                TextView outcome = activity.findViewById(R.id.txtResultOutcome);
                TextView message = activity.findViewById(R.id.txtResultMessage);

                // 4a. Valid UPI Expense (₹500)
                input.setText("Rs. 500 debited from your account towards UPI payment.");
                analyze.performClick();
                assertEquals("Transaction Processed", outcome.getText().toString());

                // 4b. Duplicate of same SMS
                analyze.performClick();
                assertEquals("Duplicate Detected", outcome.getText().toString());

                // 4c. Failed SMS
                activity.findViewById(R.id.btnSampleFailed).performClick();
                analyze.performClick();
                assertEquals("Transaction Processed", outcome.getText().toString());
                assertTrue(message.getText().toString().contains("FAILED"));

                // 4d. Pending SMS
                activity.findViewById(R.id.btnSamplePending).performClick();
                analyze.performClick();
                assertTrue(message.getText().toString().contains("PENDING"));

                // 4e. Reversed SMS
                activity.findViewById(R.id.btnSampleReversed).performClick();
                analyze.performClick();
                assertTrue(message.getText().toString().contains("REVERSED"));

                // 4f. Refund SMS (+ ₹450)
                activity.findViewById(R.id.btnSampleRefund).performClick();
                analyze.performClick();
                assertEquals("Transaction Processed", outcome.getText().toString());

                // 4g. Uncertain banking alert -> Saved for Review
                input.setText("Alert: Rs. 1,200.00 update on your A/c XX1234 Ref 998877.");
                analyze.performClick();
                assertEquals("Saved for Review", outcome.getText().toString());

                // 4h. Promotional SMS -> Unrecognized
                activity.findViewById(R.id.btnSamplePromo).performClick();
                analyze.performClick();
                assertEquals("Unrecognized Message", outcome.getText().toString());
            });
        }

        // 5. Verify MainActivity Dashboard reflects live SQLite totals:
        // Income = 2500 + 450 = 2950; Expenses = 300 + 500 = 800; Balance = 2150
        try (ActivityScenario<MainActivity> main = ActivityScenario.launch(MainActivity.class)) {
            Thread.sleep(650);
            main.onActivity(activity -> {
                assertEquals("₹ 2,950.00", textOf(activity, R.id.txtIncome));
                assertEquals("₹ 800.00", textOf(activity, R.id.txtExpense));
                assertEquals("₹ 2,150.00", textOf(activity, R.id.txtBalance));
                assertTrue(textOf(activity, R.id.txtTransactionCount).contains("8 transactions"));
                assertTrue(textOf(activity, R.id.txtTransactionCount).contains("4 confirmed"));
                assertEquals(View.VISIBLE, activity.findViewById(R.id.txtReviewBanner).getVisibility());

                LinearLayout recent = activity.findViewById(R.id.recentTransactionsContainer);
                assertTrue(recent.getChildCount() > 0);
            });
        }

        // 6. Verify TransactionHistoryActivity filters (All=8, Income=2, Expenses=5, Review=1)
        try (ActivityScenario<TransactionHistoryActivity> history = ActivityScenario.launch(TransactionHistoryActivity.class)) {
            history.onActivity(activity -> {
                RecyclerView rv = activity.findViewById(R.id.recyclerHistory);
                assertEquals("8 transactions", textOf(activity, R.id.txtHistoryCount));
                assertEquals(8, rv.getAdapter().getItemCount());

                activity.findViewById(R.id.btnFilterIncome).performClick();
                assertEquals("2 transactions", textOf(activity, R.id.txtHistoryCount));
                assertEquals(2, rv.getAdapter().getItemCount());

                activity.findViewById(R.id.btnFilterExpense).performClick();
                assertEquals("5 transactions", textOf(activity, R.id.txtHistoryCount));
                assertEquals(5, rv.getAdapter().getItemCount());

                activity.findViewById(R.id.btnFilterReview).performClick();
                assertEquals("1 transaction", textOf(activity, R.id.txtHistoryCount));
                assertEquals(1, rv.getAdapter().getItemCount());

                activity.findViewById(R.id.btnFilterAll).performClick();
                assertEquals(8, rv.getAdapter().getItemCount());
            });
        }

        // 7. Open TransactionDetailActivity for "Lunch" (manual ₹300), update description, verify, then delete
        TransactionRepository repo = new TransactionRepository(targetContext);
        Transaction lunch = null;
        for (Transaction t : repo.getAllTransactions()) {
            if ("Lunch".equals(t.getDescription())) {
                lunch = t;
                break;
            }
        }
        assertNotNull(lunch);

        Intent detailIntent = new Intent(targetContext, TransactionDetailActivity.class);
        detailIntent.putExtra(TransactionDetailActivity.EXTRA_TRANSACTION_ID, lunch.getId());
        try (ActivityScenario<TransactionDetailActivity> detail = ActivityScenario.launch(detailIntent)) {
            detail.onActivity(activity -> {
                EditText desc = activity.findViewById(R.id.edtDetailDescription);
                assertEquals("Lunch", desc.getText().toString());
                desc.setText("Team Lunch");
                activity.findViewById(R.id.btnUpdateTransaction).performClick();
                assertTrue(activity.isFinishing());
            });
        }
        assertEquals("Team Lunch", repo.getTransactionById(lunch.getId()).getDescription());

        // Delete it via repository and verify MainActivity recalculates after "restart"
        assertTrue(repo.deleteTransaction(lunch.getId()));

        // Complete Review on the ₹1,200 NEEDS_REVIEW item -> must disappear from Review tab
        Transaction reviewTxn = repo.getFilteredTransactions(Transaction.STATUS_NEEDS_REVIEW, null).get(0);
        Intent reviewDetailIntent = new Intent(targetContext, TransactionDetailActivity.class);
        reviewDetailIntent.putExtra(TransactionDetailActivity.EXTRA_TRANSACTION_ID, reviewTxn.getId());
        try (ActivityScenario<TransactionDetailActivity> reviewDetail = ActivityScenario.launch(reviewDetailIntent)) {
            reviewDetail.onActivity(activity -> {
                Spinner typeSpinner = activity.findViewById(R.id.spinnerDetailType);
                typeSpinner.setSelection(0); // Expense
                activity.findViewById(R.id.btnUpdateTransaction).performClick();
                assertTrue(activity.isFinishing());
            });
        }
        assertEquals(0, repo.getFilteredTransactions(Transaction.STATUS_NEEDS_REVIEW, null).size());

        try (ActivityScenario<MainActivity> relaunched = ActivityScenario.launch(MainActivity.class)) {
            Thread.sleep(650);
            relaunched.onActivity(activity -> {
                assertEquals("₹ 2,950.00", textOf(activity, R.id.txtIncome));
                assertEquals("₹ 1,700.00", textOf(activity, R.id.txtExpense));
                assertEquals("₹ 1,250.00", textOf(activity, R.id.txtBalance));
                assertEquals(View.GONE, activity.findViewById(R.id.txtReviewBanner).getVisibility());
            });
        }
    }

    private String textOf(android.app.Activity activity, int viewId) {
        return ((TextView) activity.findViewById(viewId)).getText().toString();
    }
}
