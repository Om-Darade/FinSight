package com.om.finsight;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.om.finsight.models.BankAccount;
import com.om.finsight.repositories.TransactionRepository;
import com.om.finsight.utils.FinanceCalculator;
import com.om.finsight.utils.FormatUtils;
import com.om.finsight.utils.UiEffects;

import java.util.List;
import java.util.Locale;

/**
 * Manages user bank accounts (name, last 4-5 digits, starting balance) and per-account totals.
 */
public class AccountsActivity extends AppCompatActivity {

    private TransactionRepository repository;
    private LinearLayout accountsContainer;
    private View layoutAccountsEmpty;
    private View scrollAccountsList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_accounts);
        UiEffects.applyEdgeToEdgePadding(findViewById(R.id.rootAccounts));

        repository = new TransactionRepository(this);
        accountsContainer = findViewById(R.id.accountsContainer);
        layoutAccountsEmpty = findViewById(R.id.layoutAccountsEmpty);
        scrollAccountsList = findViewById(R.id.scrollAccountsList);

        findViewById(R.id.btnBackAccounts).setOnClickListener(v -> UiEffects.finishWithSlide(this));
        findViewById(R.id.btnAddAccountTop).setOnClickListener(v ->
                AccountDialogHelper.showAccountDialog(this, repository, null, this::renderAccounts));
        findViewById(R.id.btnAddFirstAccount).setOnClickListener(v ->
                AccountDialogHelper.showAccountDialog(this, repository, null, this::renderAccounts));
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderAccounts();
    }

    private void renderAccounts() {
        List<FinanceCalculator.AccountSummary> summaries = repository.getAccountSummaries();
        accountsContainer.removeAllViews();

        if (summaries.isEmpty()) {
            layoutAccountsEmpty.setVisibility(View.VISIBLE);
            scrollAccountsList.setVisibility(View.GONE);
            return;
        }

        layoutAccountsEmpty.setVisibility(View.GONE);
        scrollAccountsList.setVisibility(View.VISIBLE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < summaries.size(); i++) {
            FinanceCalculator.AccountSummary item = summaries.get(i);
            BankAccount acc = item.getAccount();
            View card = inflater.inflate(R.layout.item_account, accountsContainer, false);

            TextView txtName = card.findViewById(R.id.txtAccountName);
            TextView txtDigits = card.findViewById(R.id.txtAccountDigits);
            TextView txtBalance = card.findViewById(R.id.txtAccountBalance);
            TextView txtBreakdown = card.findViewById(R.id.txtAccountBreakdown);

            txtName.setText(acc.getName());
            txtDigits.setText("A/c •••• " + acc.getAccountDigits());
            txtBalance.setText(FormatUtils.formatCurrency(item.getCurrentBalance()));
            txtBreakdown.setText(String.format(
                    Locale.US,
                    "Initial: %s  •  +%s  •  -%s  •  %d txns",
                    FormatUtils.formatCurrency(acc.getInitialBalance()),
                    FormatUtils.formatCurrency(item.getTotalIncome()),
                    FormatUtils.formatCurrency(item.getTotalExpenses()),
                    item.getTransactionCount()
            ));

            card.findViewById(R.id.btnAccountTransactions).setOnClickListener(v -> {
                Intent intent = new Intent(this, TransactionHistoryActivity.class);
                intent.putExtra(TransactionHistoryActivity.EXTRA_ACCOUNT_DIGITS, acc.getAccountDigits());
                UiEffects.startWithSlide(this, intent);
            });

            card.findViewById(R.id.btnEditAccount).setOnClickListener(v ->
                    AccountDialogHelper.showAccountDialog(this, repository, acc, this::renderAccounts));

            card.findViewById(R.id.btnDeleteAccount).setOnClickListener(v -> confirmDelete(acc));

            accountsContainer.addView(card);
            UiEffects.animateEntrance(card, i * 45L);
        }
    }

    private void confirmDelete(BankAccount acc) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Delete Account")
                .setMessage("Remove \"" + acc.getDisplayLabel() + "\"? Existing transactions will stay in History.")
                .setPositiveButton("Delete", (d, w) -> {
                    if (repository.deleteAccount(acc.getId())) {
                        Toast.makeText(this, "Account removed.", Toast.LENGTH_SHORT).show();
                        renderAccounts();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
