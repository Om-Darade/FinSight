package com.om.finsight;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.om.finsight.models.BankAccount;
import com.om.finsight.models.Transaction;
import com.om.finsight.repositories.TransactionRepository;
import com.om.finsight.utils.FormatUtils;
import com.om.finsight.utils.UiEffects;

import java.util.ArrayList;
import java.util.List;

/**
 * Displays full details of a transaction and lets the user approve, categorize,
 * create custom categories, or delete it.
 */
public class TransactionDetailActivity extends AppCompatActivity {

    public static final String EXTRA_TRANSACTION_ID = "transaction_id";

    private static final String[] TYPES = {
            Transaction.TYPE_EXPENSE,
            Transaction.TYPE_INCOME,
            Transaction.TYPE_REFUND,
            Transaction.TYPE_UNKNOWN
    };

    private static final String[] STATUSES = {
            Transaction.STATUS_SUCCESS,
            Transaction.STATUS_PENDING,
            Transaction.STATUS_FAILED,
            Transaction.STATUS_REVERSED,
            Transaction.STATUS_NEEDS_REVIEW
    };

    private TransactionRepository repository;
    private Transaction transaction;
    private boolean userInteractedWithType = false;
    private List<String> categoryOptions = new ArrayList<>();

    private TextView txtDetailTitle;
    private TextView txtDetailAmount;
    private TextView txtDetailMeta;
    private TextView txtReviewHint;
    private Spinner spinnerDetailType;
    private Spinner spinnerDetailStatus;
    private Spinner spinnerDetailCategory;
    private EditText edtDetailMerchant;
    private EditText edtDetailDescription;
    private TextView txtDetailExtraFields;
    private LinearLayout layoutRawMessage;
    private TextView txtDetailRawMessage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_transaction_detail);
        UiEffects.applyEdgeToEdgePadding(findViewById(R.id.rootScrollDetail));

        repository = new TransactionRepository(this);

        long id = getIntent().getLongExtra(EXTRA_TRANSACTION_ID, -1);
        transaction = repository.getTransactionById(id);
        if (transaction == null) {
            Toast.makeText(this, "Transaction not found.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        txtDetailTitle = findViewById(R.id.txtDetailTitle);
        txtDetailAmount = findViewById(R.id.txtDetailAmount);
        txtDetailMeta = findViewById(R.id.txtDetailMeta);
        txtReviewHint = findViewById(R.id.txtReviewHint);
        spinnerDetailType = findViewById(R.id.spinnerDetailType);
        spinnerDetailStatus = findViewById(R.id.spinnerDetailStatus);
        spinnerDetailCategory = findViewById(R.id.spinnerDetailCategory);
        edtDetailMerchant = findViewById(R.id.edtDetailMerchant);
        edtDetailDescription = findViewById(R.id.edtDetailDescription);
        txtDetailExtraFields = findViewById(R.id.txtDetailExtraFields);
        layoutRawMessage = findViewById(R.id.layoutRawMessage);
        txtDetailRawMessage = findViewById(R.id.txtDetailRawMessage);

        findViewById(R.id.btnBackDetail).setOnClickListener(v -> UiEffects.finishWithSlide(this));
        findViewById(R.id.txtNewCategoryDetail).setOnClickListener(v ->
                CategoryDialogHelper.showAddCategoryDialog(this, repository, this::setupCategorySpinner));

        setupSpinner(spinnerDetailType, TYPES, transaction.getType());
        setupSpinner(spinnerDetailStatus, STATUSES, transaction.getStatus());
        setupCategorySpinner(transaction.getCategory());

        spinnerDetailType.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long rowId) {
                if (!userInteractedWithType) {
                    userInteractedWithType = true;
                    return;
                }
                String chosenType = TYPES[position];
                String currentStatus = spinnerDetailStatus.getSelectedItem().toString();
                if (!Transaction.TYPE_UNKNOWN.equalsIgnoreCase(chosenType)
                        && Transaction.STATUS_NEEDS_REVIEW.equalsIgnoreCase(currentStatus)) {
                    spinnerDetailStatus.setSelection(0); // STATUS_SUCCESS
                    Toast.makeText(
                            TransactionDetailActivity.this,
                            "Status updated to SUCCESS — tap Save Changes to confirm.",
                            Toast.LENGTH_SHORT
                    ).show();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        populateFields();

        findViewById(R.id.btnUpdateTransaction).setOnClickListener(v -> saveChanges());
        findViewById(R.id.btnDeleteTransaction).setOnClickListener(v -> confirmDelete());
        UiEffects.animateEntrance(findViewById(R.id.cardDetailEdit), 40);
    }

    private void setupSpinner(Spinner spinner, String[] options, String selected) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                R.layout.spinner_item_finsight,
                options
        );
        adapter.setDropDownViewResource(R.layout.spinner_dropdown_finsight);
        spinner.setAdapter(adapter);

        for (int i = 0; i < options.length; i++) {
            if (options[i].equalsIgnoreCase(selected)) {
                spinner.setSelection(i);
                break;
            }
        }
    }

    private void setupCategorySpinner(String selectedCategory) {
        categoryOptions = repository.getAllCategoryNames();
        if (!categoryOptions.contains("Uncategorized")) {
            categoryOptions.add(0, "Uncategorized");
        }
        if (selectedCategory != null && !selectedCategory.trim().isEmpty()) {
            boolean found = false;
            for (String opt : categoryOptions) {
                if (opt.equalsIgnoreCase(selectedCategory.trim())) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                categoryOptions.add(selectedCategory.trim());
            }
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                R.layout.spinner_item_finsight,
                categoryOptions
        );
        adapter.setDropDownViewResource(R.layout.spinner_dropdown_finsight);
        spinnerDetailCategory.setAdapter(adapter);

        if (selectedCategory != null) {
            for (int i = 0; i < categoryOptions.size(); i++) {
                if (categoryOptions.get(i).equalsIgnoreCase(selectedCategory.trim())) {
                    spinnerDetailCategory.setSelection(i);
                    break;
                }
            }
        }
    }

    private void populateFields() {
        txtDetailTitle.setText(transaction.getDisplayTitle());
        txtDetailAmount.setText(FormatUtils.formatSignedAmount(transaction));
        txtDetailMeta.setText(
                valueOrDash(transaction.getDate())
                        + " " + valueOrDash(transaction.getTime())
                        + " • " + valueOrDash(transaction.getOrigin())
        );

        boolean needsReview = Transaction.STATUS_NEEDS_REVIEW.equalsIgnoreCase(transaction.getStatus())
                || "Uncategorized".equalsIgnoreCase(transaction.getCategory());
        txtReviewHint.setVisibility(needsReview ? View.VISIBLE : View.GONE);

        edtDetailMerchant.setText(transaction.getMerchant() != null ? transaction.getMerchant() : "");
        edtDetailDescription.setText(transaction.getDescription() != null ? transaction.getDescription() : "");

        BankAccount matched = repository.findAccountForDigits(transaction.getAccount());
        String accountLabel = matched != null
                ? matched.getDisplayLabel()
                : valueOrDash(transaction.getAccount());

        StringBuilder extra = new StringBuilder();
        extra.append("Payment Source: ").append(valueOrDash(transaction.getPaymentSource())).append("\n");
        extra.append("Account: ").append(accountLabel).append("\n");
        extra.append("Reference ID: ").append(valueOrDash(transaction.getReferenceId()));
        txtDetailExtraFields.setText(extra.toString());

        if (transaction.getRawMessage() != null && !transaction.getRawMessage().trim().isEmpty()) {
            layoutRawMessage.setVisibility(View.VISIBLE);
            txtDetailRawMessage.setText(transaction.getRawMessage());
        } else {
            layoutRawMessage.setVisibility(View.GONE);
        }
    }

    private void saveChanges() {
        String selectedType = spinnerDetailType.getSelectedItem().toString();
        String selectedStatus = spinnerDetailStatus.getSelectedItem().toString();
        String selectedCategory = spinnerDetailCategory.getSelectedItem().toString();

        if (Transaction.STATUS_NEEDS_REVIEW.equalsIgnoreCase(selectedStatus)
                && !Transaction.TYPE_UNKNOWN.equalsIgnoreCase(selectedType)) {
            selectedStatus = Transaction.STATUS_SUCCESS;
        }

        transaction.setType(selectedType);
        transaction.setStatus(selectedStatus);
        transaction.setCategory(selectedCategory);
        transaction.setMerchant(edtDetailMerchant.getText().toString().trim());
        transaction.setDescription(edtDetailDescription.getText().toString().trim());

        if (repository.updateTransaction(transaction)) {
            Toast.makeText(this, "Transaction updated.", Toast.LENGTH_SHORT).show();
            UiEffects.finishWithSlide(this);
        } else {
            Toast.makeText(this, "Failed to update transaction.", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmDelete() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Delete Transaction")
                .setMessage("Remove this transaction from FinSight?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    if (repository.deleteTransaction(transaction.getId())) {
                        Toast.makeText(this, "Transaction deleted.", Toast.LENGTH_SHORT).show();
                        UiEffects.finishWithSlide(this);
                    } else {
                        Toast.makeText(this, "Unable to delete transaction.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String valueOrDash(String value) {
        return (value == null || value.trim().isEmpty()) ? "—" : value.trim();
    }
}
