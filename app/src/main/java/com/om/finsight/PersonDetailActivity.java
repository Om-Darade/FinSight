package com.om.finsight;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.om.finsight.models.Transaction;
import com.om.finsight.repositories.TransactionRepository;
import com.om.finsight.utils.FormatUtils;
import com.om.finsight.utils.UiEffects;
import com.om.finsight.validation.TransactionValidator;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Shows transaction history and date-updatable Paid / Received / Net totals for a specific person or payee.
 */
public class PersonDetailActivity extends AppCompatActivity {

    public static final String EXTRA_PERSON_NAME = "person_name";
    public static final String EXTRA_FROM_DATE = "from_date";
    public static final String EXTRA_TO_DATE = "to_date";

    private TransactionRepository repository;
    private TransactionAdapter adapter;

    private String personName;
    private String fromDate;
    private String toDate;
    private String typeFilter = "All";

    private TextView txtPaid;
    private TextView txtReceived;
    private TextView txtNet;
    private TextView txtEmpty;
    private RecyclerView recyclerView;
    private Button btnFromDate;
    private Button btnToDate;
    private Button btnClearDates;
    private MaterialButton btnFilterAll;
    private MaterialButton btnFilterPaid;
    private MaterialButton btnFilterReceived;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_person_detail);
        UiEffects.applyEdgeToEdgePadding(findViewById(R.id.rootPersonDetail));

        repository = new TransactionRepository(this);
        personName = getIntent().getStringExtra(EXTRA_PERSON_NAME);
        if (personName == null || personName.trim().isEmpty()) {
            finish();
            return;
        }
        fromDate = getIntent().getStringExtra(EXTRA_FROM_DATE);
        toDate = getIntent().getStringExtra(EXTRA_TO_DATE);

        ((TextView) findViewById(R.id.txtPersonDetailHeader)).setText(personName);
        txtPaid = findViewById(R.id.txtPersonDetailPaid);
        txtReceived = findViewById(R.id.txtPersonDetailReceived);
        txtNet = findViewById(R.id.txtPersonDetailNet);
        txtEmpty = findViewById(R.id.txtPdEmpty);
        recyclerView = findViewById(R.id.recyclerPersonDetail);
        btnFromDate = findViewById(R.id.btnPdFromDate);
        btnToDate = findViewById(R.id.btnPdToDate);
        btnClearDates = findViewById(R.id.btnPdClearDates);
        btnFilterAll = findViewById(R.id.btnPdFilterAll);
        btnFilterPaid = findViewById(R.id.btnPdFilterPaid);
        btnFilterReceived = findViewById(R.id.btnPdFilterReceived);

        findViewById(R.id.btnBackPersonDetail).setOnClickListener(v -> UiEffects.finishWithSlide(this));

        adapter = new TransactionAdapter(transaction -> {
            Intent intent = new Intent(this, TransactionDetailActivity.class);
            intent.putExtra(TransactionDetailActivity.EXTRA_TRANSACTION_ID, transaction.getId());
            UiEffects.startWithSlide(this, intent);
        });
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
        recyclerView.setAdapter(adapter);

        updateDateButtons();
        btnFromDate.setOnClickListener(v -> pickDate(true));
        btnToDate.setOnClickListener(v -> pickDate(false));
        btnClearDates.setOnClickListener(v -> {
            fromDate = null;
            toDate = null;
            updateDateButtons();
            refresh();
        });

        btnFilterAll.setOnClickListener(v -> selectType("All"));
        btnFilterPaid.setOnClickListener(v -> selectType("Expenses"));
        btnFilterReceived.setOnClickListener(v -> selectType(Transaction.TYPE_INCOME));
        updateTypeChips();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void selectType(String filter) {
        typeFilter = filter;
        updateTypeChips();
        refresh();
    }

    private void updateTypeChips() {
        styleChip(btnFilterAll, "All".equals(typeFilter));
        styleChip(btnFilterPaid, "Expenses".equals(typeFilter));
        styleChip(btnFilterReceived, Transaction.TYPE_INCOME.equals(typeFilter));
    }

    private void styleChip(MaterialButton btn, boolean active) {
        int bg = ContextCompat.getColor(this, active ? R.color.fs_accent : R.color.fs_bg_card);
        int fg = ContextCompat.getColor(this, active ? R.color.white : R.color.fs_text_primary);
        btn.setBackgroundTintList(ColorStateList.valueOf(bg));
        btn.setTextColor(fg);
    }

    private void updateDateButtons() {
        btnFromDate.setText(fromDate != null ? "From: " + fromDate : "From: Any");
        btnToDate.setText(toDate != null ? "To: " + toDate : "To: Any");
        btnClearDates.setVisibility((fromDate != null || toDate != null) ? View.VISIBLE : View.GONE);
    }

    private void pickDate(boolean isFrom) {
        Calendar cal = Calendar.getInstance();
        new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    String iso = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                    if (isFrom) {
                        fromDate = iso;
                    } else {
                        toDate = iso;
                    }
                    updateDateButtons();
                    refresh();
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void refresh() {
        // Compute totals across all transactions with this person in the active date range.
        List<Transaction> allInDateRange = repository.getFilteredTransactions(
                "All", fromDate, toDate, null, null, personName
        );
        double totalPaid = 0.0;
        double totalReceived = 0.0;
        for (Transaction t : allInDateRange) {
            if (!TransactionValidator.affectsFinancialTotals(t)) {
                continue;
            }
            if (t.isOutflow()) {
                totalPaid += t.getAmount();
            } else if (t.isInflow()) {
                totalReceived += t.getAmount();
            }
        }

        txtPaid.setText(FormatUtils.formatCurrency(totalPaid));
        txtReceived.setText(FormatUtils.formatCurrency(totalReceived));

        double net = totalReceived - totalPaid;
        if (Math.abs(net) < 0.01) {
            txtNet.setText("Net Balance: Settled (₹ 0.00)");
        } else if (net > 0) {
            txtNet.setText("Net Received: + " + FormatUtils.formatCurrency(net));
        } else {
            txtNet.setText("Net Spent: - " + FormatUtils.formatCurrency(Math.abs(net)));
        }

        List<Transaction> visible = "All".equals(typeFilter)
                ? allInDateRange
                : repository.getFilteredTransactions(typeFilter, fromDate, toDate, null, null, personName);
        adapter.setTransactions(visible);

        if (visible.isEmpty()) {
            txtEmpty.setVisibility(View.VISIBLE);
            recyclerView.setVisibility(View.GONE);
        } else {
            txtEmpty.setVisibility(View.GONE);
            recyclerView.setVisibility(View.VISIBLE);
            recyclerView.scheduleLayoutAnimation();
        }
    }
}
