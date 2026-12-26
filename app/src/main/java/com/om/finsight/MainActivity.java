package com.om.finsight;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.om.finsight.models.BankAccount;
import com.om.finsight.models.Transaction;
import com.om.finsight.repositories.TransactionRepository;
import com.om.finsight.utils.FinanceCalculator;
import com.om.finsight.utils.FormatUtils;
import com.om.finsight.utils.ThemeManager;
import com.om.finsight.utils.UiEffects;

import java.util.List;
import java.util.Locale;

/**
 * Main financial dashboard centered on user bank accounts, Day/Night toggle,
 * quick actions, review alerts, and recent transactions.
 */
public class MainActivity extends AppCompatActivity {

    private static final int RECENT_LIMIT = 5;

    private TransactionRepository repository;

    private TextView txtTransactionCount;
    private TextView txtReviewBanner;
    private TextView txtIncome;
    private TextView txtExpense;
    private TextView txtOverviewLabel;
    private ProgressBar progressIncomeExpense;
    private TextView txtEmptyRecent;
    private LinearLayout recentTransactionsContainer;
    private LinearLayout accountChipsContainer;
    private View cardSetupAccounts;
    private View scrollAccountChips;
    private Button btnThemeToggle;

    private boolean hasPlayedEntrance = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        UiEffects.applyEdgeToEdgePadding(findViewById(R.id.rootScrollMain));

        repository = new TransactionRepository(this);

        txtTransactionCount = findViewById(R.id.txtTransactionCount);
        txtReviewBanner = findViewById(R.id.txtReviewBanner);
        txtIncome = findViewById(R.id.txtIncome);
        txtExpense = findViewById(R.id.txtExpense);
        txtOverviewLabel = findViewById(R.id.txtOverviewLabel);
        progressIncomeExpense = findViewById(R.id.progressIncomeExpense);
        txtEmptyRecent = findViewById(R.id.txtEmptyRecent);
        recentTransactionsContainer = findViewById(R.id.recentTransactionsContainer);
        accountChipsContainer = findViewById(R.id.accountChipsContainer);
        cardSetupAccounts = findViewById(R.id.cardSetupAccounts);
        scrollAccountChips = findViewById(R.id.scrollAccountChips);
        btnThemeToggle = findViewById(R.id.btnThemeToggle);

        Button btnAddIncome = findViewById(R.id.btnAddIncome);
        Button btnAddExpense = findViewById(R.id.btnAddExpense);
        Button btnAnalyzeSms = findViewById(R.id.btnAnalyzeSms);
        Button btnViewHistory = findViewById(R.id.btnViewHistory);
        TextView txtSeeAll = findViewById(R.id.txtSeeAll);

        updateThemeButtonLabel();
        btnThemeToggle.setOnClickListener(v -> {
            ThemeManager.toggleTheme(this);
            recreate();
        });

        btnAddIncome.setOnClickListener(v -> openTransactionForm(Transaction.TYPE_INCOME));
        btnAddExpense.setOnClickListener(v -> openTransactionForm(Transaction.TYPE_EXPENSE));
        btnAnalyzeSms.setOnClickListener(v ->
                UiEffects.startWithSlide(this, new Intent(this, SmsImportActivity.class)));
        btnViewHistory.setOnClickListener(v -> openHistory(null));
        txtSeeAll.setOnClickListener(v -> openHistory(null));
        txtReviewBanner.setOnClickListener(v -> openHistory(Transaction.STATUS_NEEDS_REVIEW));
        findViewById(R.id.txtManageAccounts).setOnClickListener(v ->
                UiEffects.startWithSlide(this, new Intent(this, AccountsActivity.class)));
        findViewById(R.id.btnCategoryGroups).setOnClickListener(v ->
                UiEffects.startWithSlide(this, new Intent(this, CategoriesActivity.class)));
        findViewById(R.id.btnPeopleLedger).setOnClickListener(v ->
                UiEffects.startWithSlide(this, new Intent(this, PeopleLedgerActivity.class)));
        findViewById(R.id.btnSetupAccount).setOnClickListener(v ->
                AccountDialogHelper.showAccountDialog(this, repository, null, this::refreshDashboard));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDashboard();
        if (!hasPlayedEntrance) {
            hasPlayedEntrance = true;
            UiEffects.animateEntrance(findViewById(R.id.cardSetupAccounts), 0);
            UiEffects.animateEntrance(findViewById(R.id.scrollAccountChips), 0);
            UiEffects.animateEntrance(findViewById(R.id.layoutSummaryCards), 60);
            UiEffects.animateEntrance(findViewById(R.id.cardOverview), 110);
            UiEffects.animateEntrance(findViewById(R.id.layoutQuickActions), 150);
            UiEffects.animateEntrance(findViewById(R.id.cardRecent), 190);
        }
    }

    private void updateThemeButtonLabel() {
        boolean isDark = ThemeManager.isDarkMode(this);
        btnThemeToggle.setText(isDark ? "☀️ Day" : "🌙 Night");
    }

    private void refreshDashboard() {
        FinanceCalculator.FinanceSummary summary = repository.getFinanceSummary();

        UiEffects.animateCurrency(txtIncome, summary.getTotalIncome());
        UiEffects.animateCurrency(txtExpense, summary.getTotalExpenses());
        txtTransactionCount.setText(buildCountText(summary));

        int reviewCount = summary.getReviewCount();
        if (reviewCount > 0) {
            txtReviewBanner.setVisibility(View.VISIBLE);
            txtReviewBanner.setText("⚠ " + reviewCount + " needs review • Tap to resolve");
        } else {
            txtReviewBanner.setVisibility(View.GONE);
        }

        if (summary.getTotalIncome() + summary.getTotalExpenses() > 0) {
            int incomePct = summary.getIncomeSharePercent();
            int expensePct = summary.getExpenseSharePercent();
            UiEffects.animateProgress(progressIncomeExpense, incomePct);
            txtOverviewLabel.setText(String.format(
                    Locale.US,
                    "Income %d%%  •  Expenses %d%%",
                    incomePct,
                    expensePct
            ));
        } else {
            UiEffects.animateProgress(progressIncomeExpense, 0);
            txtOverviewLabel.setText("No confirmed cashflow yet");
        }

        renderAccounts();
        renderRecentTransactions(repository.getRecentTransactions(RECENT_LIMIT));
    }

    private void renderAccounts() {
        List<FinanceCalculator.AccountSummary> summaries = repository.getAccountSummaries();
        accountChipsContainer.removeAllViews();

        if (summaries.isEmpty()) {
            cardSetupAccounts.setVisibility(View.VISIBLE);
            scrollAccountChips.setVisibility(View.GONE);
            return;
        }

        cardSetupAccounts.setVisibility(View.GONE);
        scrollAccountChips.setVisibility(View.VISIBLE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (FinanceCalculator.AccountSummary summary : summaries) {
            BankAccount acc = summary.getAccount();
            View chip = inflater.inflate(R.layout.item_account_chip, accountChipsContainer, false);

            ((TextView) chip.findViewById(R.id.txtChipAccountName)).setText(acc.getName());
            ((TextView) chip.findViewById(R.id.txtChipAccountDigits)).setText("•••• " + acc.getAccountDigits());
            ((TextView) chip.findViewById(R.id.txtChipAccountBalance))
                    .setText(FormatUtils.formatCurrency(summary.getCurrentBalance()));

            chip.setOnClickListener(v -> {
                Intent intent = new Intent(this, TransactionHistoryActivity.class);
                intent.putExtra(TransactionHistoryActivity.EXTRA_ACCOUNT_DIGITS, acc.getAccountDigits());
                UiEffects.startWithSlide(this, intent);
            });

            accountChipsContainer.addView(chip);
        }
    }

    private String buildCountText(FinanceCalculator.FinanceSummary summary) {
        int total = summary.getTotalCount();
        int confirmed = summary.getConfirmedCount();
        if (total == 0) {
            return "0 transactions recorded";
        }
        return total + (total == 1 ? " transaction" : " transactions")
                + " • " + confirmed + " confirmed";
    }

    private void renderRecentTransactions(List<Transaction> recent) {
        recentTransactionsContainer.removeAllViews();

        if (recent == null || recent.isEmpty()) {
            txtEmptyRecent.setVisibility(View.VISIBLE);
            return;
        }

        txtEmptyRecent.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (int i = 0; i < recent.size(); i++) {
            Transaction t = recent.get(i);
            View row = inflater.inflate(R.layout.item_transaction, recentTransactionsContainer, false);
            FormatUtils.bindTransactionRow(row, t);

            row.setOnClickListener(v -> {
                Intent intent = new Intent(this, TransactionDetailActivity.class);
                intent.putExtra(TransactionDetailActivity.EXTRA_TRANSACTION_ID, t.getId());
                UiEffects.startWithSlide(this, intent);
            });

            recentTransactionsContainer.addView(row);

            if (i < recent.size() - 1) {
                View divider = new View(this);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        1
                );
                divider.setLayoutParams(params);
                divider.setBackgroundColor(ContextCompat.getColor(this, R.color.fs_divider));
                recentTransactionsContainer.addView(divider);
            }
        }
    }

    private void openTransactionForm(String type) {
        Intent intent = new Intent(this, AddTransactionActivity.class);
        intent.putExtra("type", type);
        UiEffects.startWithSlide(this, intent);
    }

    private void openHistory(String initialFilter) {
        Intent intent = new Intent(this, TransactionHistoryActivity.class);
        if (initialFilter != null) {
            intent.putExtra(TransactionHistoryActivity.EXTRA_INITIAL_FILTER, initialFilter);
        }
        UiEffects.startWithSlide(this, intent);
    }
}
