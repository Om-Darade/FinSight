package com.om.finsight;

import android.app.DatePickerDialog;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.om.finsight.models.BankAccount;
import com.om.finsight.models.Transaction;
import com.om.finsight.repositories.TransactionRepository;
import com.om.finsight.utils.UiEffects;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Manual transaction entry screen saving income and expense records directly to SQLite.
 */
public class AddTransactionActivity extends AppCompatActivity {

    private TransactionRepository repository;

    private EditText edtAmount;
    private EditText edtDescription;
    private EditText edtMerchant;
    private Spinner spinnerCategory;
    private Spinner spinnerAccount;
    private Button btnPickDate;
    private MaterialButton btnSave;
    private TextView txtType;
    private RadioGroup radioGroupType;
    private RadioButton radioExpense;
    private RadioButton radioIncome;

    private List<BankAccount> savedAccounts = new ArrayList<>();
    private String transactionType;
    private String selectedDate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_transaction);
        UiEffects.applyEdgeToEdgePadding(findViewById(R.id.rootScrollAdd));

        repository = new TransactionRepository(this);

        edtAmount = findViewById(R.id.edtAmount);
        edtDescription = findViewById(R.id.edtDescription);
        edtMerchant = findViewById(R.id.edtMerchant);
        spinnerCategory = findViewById(R.id.spinnerCategory);
        findViewById(R.id.txtNewCategoryAdd).setOnClickListener(v ->
                CategoryDialogHelper.showAddCategoryDialog(this, repository, createdName -> {
                    updateTypeUi();
                    selectCategory(createdName);
                }));
        spinnerAccount = findViewById(R.id.spinnerAccount);
        btnPickDate = findViewById(R.id.btnPickDate);
        btnSave = findViewById(R.id.btnSaveTransaction);
        txtType = findViewById(R.id.txtTransactionType);
        radioGroupType = findViewById(R.id.radioGroupType);
        radioExpense = findViewById(R.id.radioExpense);
        radioIncome = findViewById(R.id.radioIncome);

        findViewById(R.id.btnBackAdd).setOnClickListener(v -> UiEffects.finishWithSlide(this));

        transactionType = getIntent().getStringExtra("type");
        if (!Transaction.TYPE_INCOME.equalsIgnoreCase(transactionType)) {
            transactionType = Transaction.TYPE_EXPENSE;
        } else {
            transactionType = Transaction.TYPE_INCOME;
        }

        selectedDate = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        btnPickDate.setText(selectedDate);
        btnPickDate.setOnClickListener(v -> showDatePicker());

        if (Transaction.TYPE_INCOME.equals(transactionType)) {
            radioIncome.setChecked(true);
        } else {
            radioExpense.setChecked(true);
        }
        updateTypeUi();

        radioGroupType.setOnCheckedChangeListener((group, checkedId) -> {
            transactionType = (checkedId == R.id.radioIncome)
                    ? Transaction.TYPE_INCOME
                    : Transaction.TYPE_EXPENSE;
            updateTypeUi();
        });

        btnSave.setOnClickListener(v -> saveTransaction());
        setupAccountSpinner();
        UiEffects.animateEntrance(findViewById(R.id.cardAddForm), 40);
    }

    private void setupAccountSpinner() {
        savedAccounts = repository.getAllAccounts();
        List<String> labels = new ArrayList<>();
        for (BankAccount acc : savedAccounts) {
            labels.add(acc.getDisplayLabel());
        }
        labels.add("Cash / General (No Account)");

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                R.layout.spinner_item_finsight,
                labels
        );
        adapter.setDropDownViewResource(R.layout.spinner_dropdown_finsight);
        spinnerAccount.setAdapter(adapter);
    }

    private void updateTypeUi() {
        boolean isIncome = Transaction.TYPE_INCOME.equals(transactionType);
        txtType.setText(isIncome ? "Recording Income" : "Recording Expense");
        int tint = ContextCompat.getColor(this, isIncome ? R.color.fs_income : R.color.fs_expense);
        txtType.setTextColor(tint);
        btnSave.setBackgroundTintList(ColorStateList.valueOf(tint));

        List<String> categories = repository.getAllCategoryNames(transactionType);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                R.layout.spinner_item_finsight,
                categories
        );
        adapter.setDropDownViewResource(R.layout.spinner_dropdown_finsight);
        spinnerCategory.setAdapter(adapter);
    }

    private void selectCategory(String name) {
        if (name == null || spinnerCategory.getAdapter() == null) {
            return;
        }
        for (int i = 0; i < spinnerCategory.getAdapter().getCount(); i++) {
            if (name.equalsIgnoreCase(String.valueOf(spinnerCategory.getAdapter().getItem(i)))) {
                spinnerCategory.setSelection(i);
                break;
            }
        }
    }

    private void showDatePicker() {
        Calendar cal = Calendar.getInstance();
        String[] parts = selectedDate.split("-");
        if (parts.length == 3) {
            try {
                cal.set(
                        Integer.parseInt(parts[0]),
                        Integer.parseInt(parts[1]) - 1,
                        Integer.parseInt(parts[2])
                );
            } catch (NumberFormatException ignored) {
                // Keep today's date
            }
        }

        new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    selectedDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                    btnPickDate.setText(selectedDate);
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void saveTransaction() {
        String amountText = edtAmount.getText().toString().trim().replace(",", "");
        String description = edtDescription.getText().toString().trim();

        if (amountText.isEmpty()) {
            edtAmount.setError("Enter amount");
            return;
        }

        double value;
        try {
            value = Double.parseDouble(amountText);
        } catch (NumberFormatException e) {
            edtAmount.setError("Enter a valid amount");
            return;
        }

        if (!Double.isFinite(value) || value <= 0) {
            edtAmount.setError("Amount must be greater than zero");
            return;
        }

        String category = spinnerCategory.getSelectedItem().toString();
        String merchant = edtMerchant.getText().toString().trim();
        String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        int acctPos = spinnerAccount.getSelectedItemPosition();
        String accountDigits = (acctPos >= 0 && acctPos < savedAccounts.size())
                ? savedAccounts.get(acctPos).getAccountDigits()
                : "";

        Transaction transaction = new Transaction(
                value,
                transactionType,
                Transaction.STATUS_SUCCESS,
                category,
                description.isEmpty() ? (merchant.isEmpty() ? category : merchant) : description,
                merchant,
                accountDigits.isEmpty() ? "Manual" : "Bank Account",
                "",
                accountDigits,
                selectedDate,
                time,
                null,
                Transaction.ORIGIN_MANUAL
        );

        long id = repository.saveManualTransaction(transaction);
        if (id != -1) {
            Toast.makeText(this, "Transaction saved successfully!", Toast.LENGTH_SHORT).show();
            UiEffects.finishWithSlide(this);
        } else {
            Toast.makeText(this, "Unable to save transaction!", Toast.LENGTH_SHORT).show();
        }
    }
}
