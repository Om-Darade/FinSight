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
 * Displays full transaction history with All/Income/Expenses/Review, Account, Category, and Date-Range filters.
 */
public class TransactionHistoryActivity extends AppCompatActivity {

    public static final String EXTRA_INITIAL_FILTER = "initial_filter";
    public static final String EXTRA_ACCOUNT_DIGITS = "account_digits";
    public static final String EXTRA_CATEGORY = "category";
    public static final String EXTRA_FROM_DATE = "from_date";
    public static final String EXTRA_TO_DATE = "to_date";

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
    private Spinner spinnerCategoryFilter;
    private Button btnFilterFromDate;
    private Button btnFilterToDate;
    private Button btnClearDateFilter;

    private List<BankAccount> savedAccounts = new ArrayList<>();
    private List<String> categoryOptions = new ArrayList<>();
    private String currentTypeFilter = "All";
    private String currentFromDate = null;
    private String currentToDate = null;
    private String currentAccountDigits = null;
    private String currentCategory = null;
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
        String initialCat = getIntent().getStringExtra(EXTRA_CATEGORY);
        if (initialCat != null && !initialCat.trim().isEmpty()) {
            currentCategory = initialCat.trim();
        }
        currentFromDate = getIntent().getStringExtra(EXTRA_FROM_DATE);
        currentToDate = getIntent().getStringExtra(EXTRA_TO_DATE);

        recyclerHistory = findViewById(R.id.recyclerHistory);
        txtHistoryEmpty = findViewById(R.id.txtHistoryEmpty);
        txtHistoryCount = findViewById(R.id.txtHistoryCount);
        btnFilterAll = findViewById(R.id.btnFilterAll);
        btnFilterIncome = findViewById(R.id.btnFilterIncome);
        btnFilterExpense = findViewById(R.id.btnFilterExpense);
        btnFilterReview = findViewById(R.id.btnFilterReview);
        spinnerAccountFilter = findViewById(R.id.spinnerAccountFilter);
        spinnerCategoryFilter = findViewById(R.id.spinnerCategoryFilter);
        btnFilterFromDate = findViewById(R.id.btnFilterDate);
        btnFilterToDate = findViewById(R.id.btnFilterToDate);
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

        updateDateButtons();
        btnFilterFromDate.setOnClickListener(v -> pickFilterDate(true));
        btnFilterToDate.setOnClickListener(v -> pickFilterDate(false));
        btnClearDateFilter.setOnClickListener(v -> {
            currentFromDate = null;
            currentToDate = null;
            updateDateButtons();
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

        spinnerCategoryFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (suppressSpinnerCallback) {
                    return;
                }
                if (position <= 0 || position >= categoryOptions.size()) {
                    currentCategory = null;
                } else {
                    currentCategory = categoryOptions.get(position);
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
        refreshFilterSpinners();
        loadTransactions();
    }

    private void refreshFilterSpinners() {
        suppressSpinnerCallback = true;

        savedAccounts = repository.getAllAccounts();
        List<String> acctLabels = new ArrayList<>();
        acctLabels.add("All Accounts");
        int acctSel = 0;
        for (int i = 0; i < savedAccounts.size(); i++) {
            BankAccount acc = savedAccounts.get(i);
            acctLabels.add(acc.getDisplayLabel());
            if (currentAccountDigits != null && acc.matchesTransactionAccount(currentAccountDigits)) {
                acctSel = i + 1;
            }
        }
        ArrayAdapter<String> acctAdapter = new ArrayAdapter<>(this, R.layout.spinner_item_finsight, acctLabels);
        acctAdapter.setDropDownViewResource(R.layout.spinner_dropdown_finsight);
        spinnerAccountFilter.setAdapter(acctAdapter);
        spinnerAccountFilter.setSelection(acctSel);

        categoryOptions = new ArrayList<>();
        categoryOptions.add("All Categories");
        categoryOptions.add("Uncategorized");
        categoryOptions.addAll(repository.getAllCategoryNames());
        int catSel = 0;
        if (currentCategory != null) {
            for (int i = 1; i < categoryOptions.size(); i++) {
                if (categoryOptions.get(i).equalsIgnoreCase(currentCategory)) {
                    catSel = i;
                    break;
                }
            }
        }
        ArrayAdapter<String> catAdapter = new ArrayAdapter<>(this, R.layout.spinner_item_finsight, categoryOptions);
        catAdapter.setDropDownViewResource(R.layout.spinner_dropdown_finsight);
        spinnerCategoryFilter.setAdapter(catAdapter);
        spinnerCategoryFilter.setSelection(catSel);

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

    private void updateDateButtons() {
        btnFilterFromDate.setText(currentFromDate != null ? "From: " + currentFromDate : "From: Any");
        btnFilterToDate.setText(currentToDate != null ? "To: " + currentToDate : "To: Any");
        btnClearDateFilter.setVisibility(
                (currentFromDate != null || currentToDate != null) ? View.VISIBLE : View.GONE
        );
    }

    private void pickFilterDate(boolean isFrom) {
        Calendar cal = Calendar.getInstance();
        new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    String iso = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                    if (isFrom) {
                        currentFromDate = iso;
                    } else {
                        currentToDate = iso;
                    }
                    updateDateButtons();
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
                currentFromDate,
                currentToDate,
                currentAccountDigits,
                currentCategory,
                null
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
