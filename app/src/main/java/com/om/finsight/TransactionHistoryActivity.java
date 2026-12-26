package com.om.finsight;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.om.finsight.models.BankAccount;
import com.om.finsight.models.Transaction;
import com.om.finsight.repositories.TransactionRepository;
import com.om.finsight.utils.UiEffects;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Displays full transaction history with All/Income/Expenses/Review, Account, and Date filters.
 */
public class TransactionHistoryActivity extends AppCompatActivity {

    public static final String EXTRA_INITIAL_FILTER = "initial_filter";
    public static final String EXTRA_ACCOUNT_DIGITS = "account_digits";

    private TransactionRepository repository;
    private TransactionAdapter adapter;

    private RecyclerView recyclerHistory;
    private TextView txtHistoryEmpty;
    private TextView txtHistoryCount;
    private MaterialButton btnFilterAll;
    private MaterialButton btnFilterIncome;
    private MaterialButton btnFilterExpense;
    private MaterialButton btnFilterReview;
    private Spinner spinnerAccountFilter;
    private Button btnFilterDate;
    private Button btnClearDateFilter;

    private List<BankAccount> savedAccounts = new ArrayList<>();
    private String currentTypeFilter = "All";
    private String currentDateFilter = null;
    private String currentAccountDigits = null;
    private boolean suppressSpinnerCallback = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_transaction_history);
        UiEffects.applyEdgeToEdgePadding(findViewById(R.id.rootHistory));

        repository = new TransactionRepository(this);

        String initial = getIntent().getStringExtra(EXTRA_INITIAL_FILTER);
        if (initial != null && !initial.trim().isEmpty()) {
            currentTypeFilter = initial;
        }
        String initialAcct = getIntent().getStringExtra(EXTRA_ACCOUNT_DIGITS);
        if (initialAcct != null && !initialAcct.trim().isEmpty()) {
            currentAccountDigits = BankAccount.normalizeDigits(initialAcct);
        }

        recyclerHistory = findViewById(R.id.recyclerHistory);
        txtHistoryEmpty = findViewById(R.id.txtHistoryEmpty);
        txtHistoryCount = findViewById(R.id.txtHistoryCount);
        btnFilterAll = findViewById(R.id.btnFilterAll);
        btnFilterIncome = findViewById(R.id.btnFilterIncome);
        btnFilterExpense = findViewById(R.id.btnFilterExpense);
        btnFilterReview = findViewById(R.id.btnFilterReview);
        spinnerAccountFilter = findViewById(R.id.spinnerAccountFilter);
        btnFilterDate = findViewById(R.id.btnFilterDate);
        btnClearDateFilter = findViewById(R.id.btnClearDateFilter);

        findViewById(R.id.btnBackHistory).setOnClickListener(v -> UiEffects.finishWithSlide(this));

        adapter = new TransactionAdapter(transaction -> {
            Intent intent = new Intent(this, TransactionDetailActivity.class);
            intent.putExtra(TransactionDetailActivity.EXTRA_TRANSACTION_ID, transaction.getId());
            UiEffects.startWithSlide(this, intent);
        });

        recyclerHistory.setLayoutManager(new LinearLayoutManager(this));
        recyclerHistory.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
        recyclerHistory.setAdapter(adapter);

        btnFilterAll.setOnClickListener(v -> selectTypeFilter("All"));
        btnFilterIncome.setOnClickListener(v -> selectTypeFilter(Transaction.TYPE_INCOME));
        btnFilterExpense.setOnClickListener(v -> selectTypeFilter("Expenses"));
        btnFilterReview.setOnClickListener(v -> selectTypeFilter(Transaction.STATUS_NEEDS_REVIEW));

        btnFilterDate.setOnClickListener(v -> pickFilterDate());
        btnClearDateFilter.setOnClickListener(v -> {
            currentDateFilter = null;
            btnFilterDate.setText("Filter by Date: Any");
            btnClearDateFilter.setVisibility(View.GONE);
            loadTransactions();
        });

        spinnerAccountFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (suppressSpinnerCallback) {
                    return;
                }
                if (position <= 0 || position - 1 >= savedAccounts.size()) {
                    currentAccountDigits = null;
                } else {
                    currentAccountDigits = savedAccounts.get(position - 1).getAccountDigits();
                }
                loadTransactions();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        updateFilterButtonStates();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAccountSpinner();
        loadTransactions();
    }

    private void refreshAccountSpinner() {
        savedAccounts = repository.getAllAccounts();
        List<String> labels = new ArrayList<>();
        labels.add("All Accounts");
        int selectedIndex = 0;
        for (int i = 0; i < savedAccounts.size(); i++) {
            BankAccount acc = savedAccounts.get(i);
            labels.add(acc.getDisplayLabel());
            if (currentAccountDigits != null && acc.matchesTransactionAccount(currentAccountDigits)) {
                selectedIndex = i + 1;
            }
        }
        suppressSpinnerCallback = true;
        ArrayAdapter<String> acctAdapter = new ArrayAdapter<>(
                this,
                R.layout.spinner_item_finsight,
                labels
        );
        acctAdapter.setDropDownViewResource(R.layout.spinner_dropdown_finsight);
        spinnerAccountFilter.setAdapter(acctAdapter);
        spinnerAccountFilter.setSelection(selectedIndex);
        suppressSpinnerCallback = false;
    }

    private void selectTypeFilter(String filter) {
        currentTypeFilter = filter;
        updateFilterButtonStates();
        loadTransactions();
    }

    private void updateFilterButtonStates() {
        styleFilterButton(btnFilterAll, "All".equals(currentTypeFilter));
        styleFilterButton(btnFilterIncome, Transaction.TYPE_INCOME.equals(currentTypeFilter));
        styleFilterButton(btnFilterExpense, "Expenses".equals(currentTypeFilter));
        styleFilterButton(btnFilterReview, Transaction.STATUS_NEEDS_REVIEW.equals(currentTypeFilter));
    }

    private void styleFilterButton(MaterialButton button, boolean selected) {
        int bgColor = ContextCompat.getColor(this, selected ? R.color.fs_accent : R.color.fs_bg_card);
        int textColor = ContextCompat.getColor(this, selected ? R.color.white : R.color.fs_text_primary);
        button.setBackgroundTintList(ColorStateList.valueOf(bgColor));
        button.setTextColor(textColor);
    }

    private void pickFilterDate() {
        Calendar cal = Calendar.getInstance();
        new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    currentDateFilter = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                    btnFilterDate.setText("Date: " + currentDateFilter);
                    btnClearDateFilter.setVisibility(View.VISIBLE);
                    loadTransactions();
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void loadTransactions() {
        List<Transaction> results = repository.getFilteredTransactions(
                currentTypeFilter,
                currentDateFilter,
                currentAccountDigits
        );
        adapter.setTransactions(results);

        int count = results.size();
        txtHistoryCount.setText(count + (count == 1 ? " transaction" : " transactions"));

        if (results.isEmpty()) {
            txtHistoryEmpty.setVisibility(View.VISIBLE);
            recyclerHistory.setVisibility(View.GONE);
        } else {
            txtHistoryEmpty.setVisibility(View.GONE);
            recyclerHistory.setVisibility(View.VISIBLE);
            recyclerHistory.scheduleLayoutAnimation();
        }
    }
}
