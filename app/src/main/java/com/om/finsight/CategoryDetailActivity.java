package com.om.finsight;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.om.finsight.models.PersonSummary;
import com.om.finsight.models.Transaction;
import com.om.finsight.repositories.TransactionRepository;
import com.om.finsight.utils.FormatUtils;
import com.om.finsight.utils.UiEffects;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Displays merchant/restaurant/store sub-sections inside any chosen category
 * (e.g., Zomato & Swiggy inside Food & Dining, Zepto & Blinkit inside Quick Commerce).
 */
public class CategoryDetailActivity extends AppCompatActivity {

    public static final String EXTRA_CATEGORY = "category";
    public static final String EXTRA_FROM_DATE = "from_date";
    public static final String EXTRA_TO_DATE = "to_date";

    private TransactionRepository repository;

    private String categoryName;
    private String fromDate;
    private String toDate;

    private TextView txtSpent;
    private TextView txtReceived;
    private TextView txtMeta;
    private View txtEmpty;
    private LinearLayout subSectionsContainer;
    private Button btnFromDate;
    private Button btnToDate;
    private Button btnClearDates;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_category_detail);
        UiEffects.applyEdgeToEdgePadding(findViewById(R.id.rootCategoryDetail));

        repository = new TransactionRepository(this);
        categoryName = getIntent().getStringExtra(EXTRA_CATEGORY);
        if (categoryName == null || categoryName.trim().isEmpty()) {
            finish();
            return;
        }
        fromDate = getIntent().getStringExtra(EXTRA_FROM_DATE);
        toDate = getIntent().getStringExtra(EXTRA_TO_DATE);

        ((TextView) findViewById(R.id.txtCategoryDetailTitle)).setText(categoryName);
        txtSpent = findViewById(R.id.txtCatDetailSpent);
        txtReceived = findViewById(R.id.txtCatDetailReceived);
        txtMeta = findViewById(R.id.txtCatDetailMeta);
        txtEmpty = findViewById(R.id.txtCdEmpty);
        subSectionsContainer = findViewById(R.id.catSubSectionsContainer);
        btnFromDate = findViewById(R.id.btnCdFromDate);
        btnToDate = findViewById(R.id.btnCdToDate);
        btnClearDates = findViewById(R.id.btnCdClearDates);

        findViewById(R.id.btnBackCategoryDetail).setOnClickListener(v -> UiEffects.finishWithSlide(this));
        findViewById(R.id.txtCatViewAllTxns).setOnClickListener(v -> openCategoryHistory());

        updateDateButtons();
        btnFromDate.setOnClickListener(v -> pickDate(true));
        btnToDate.setOnClickListener(v -> pickDate(false));
        btnClearDates.setOnClickListener(v -> {
            fromDate = null;
            toDate = null;
            updateDateButtons();
            refresh();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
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
        List<PersonSummary> subSections = repository.getCategoryMerchantBreakdown(categoryName, fromDate, toDate);
        subSectionsContainer.removeAllViews();

        double totalSpent = 0.0;
        double totalReceived = 0.0;
        int totalTxns = 0;

        for (PersonSummary sub : subSections) {
            totalSpent += sub.getTotalPaid();
            totalReceived += sub.getTotalReceived();
            totalTxns += sub.getTransactionCount();
        }

        txtSpent.setText(FormatUtils.formatCurrency(totalSpent));
        txtReceived.setText(FormatUtils.formatCurrency(totalReceived));
        txtMeta.setText(String.format(
                Locale.US,
                "%d %s • %d %s",
                subSections.size(),
                subSections.size() == 1 ? "merchant" : "merchants",
                totalTxns,
                totalTxns == 1 ? "transaction" : "transactions"
        ));

        if (subSections.isEmpty()) {
            txtEmpty.setVisibility(View.VISIBLE);
            return;
        }
        txtEmpty.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < subSections.size(); i++) {
            PersonSummary sub = subSections.get(i);
            View card = inflater.inflate(R.layout.item_category_group, subSectionsContainer, false);

            TextView txtName = card.findViewById(R.id.txtCategoryGroupName);
            TextView txtCount = card.findViewById(R.id.txtCategoryGroupCount);
            TextView txtExpense = card.findViewById(R.id.txtCategoryGroupExpense);
            TextView txtIncome = card.findViewById(R.id.txtCategoryGroupIncome);

            txtName.setText(sub.getName());
            int count = sub.getTransactionCount();
            txtCount.setText(count + (count == 1 ? " transaction" : " transactions")
                    + " • Last: " + sub.getLastDate());

            if (sub.getTotalPaid() > 0) {
                txtExpense.setVisibility(View.VISIBLE);
                txtExpense.setText("- " + FormatUtils.formatCurrency(sub.getTotalPaid()));
            } else {
                txtExpense.setVisibility(View.GONE);
            }

            if (sub.getTotalReceived() > 0) {
                txtIncome.setVisibility(View.VISIBLE);
                txtIncome.setText("+ " + FormatUtils.formatCurrency(sub.getTotalReceived()));
            } else {
                txtIncome.setVisibility(View.GONE);
            }

            card.setOnClickListener(v -> openSubSection(sub.getName()));
            subSectionsContainer.addView(card);
            UiEffects.animateEntrance(card, i * 35L);
        }
    }

    private void openSubSection(String subName) {
        List<Transaction> matchingMerchant = repository.getFilteredTransactions(
                "All", fromDate, toDate, null, categoryName, subName
        );
        if (!matchingMerchant.isEmpty()) {
            Intent intent = new Intent(this, PersonDetailActivity.class);
            intent.putExtra(PersonDetailActivity.EXTRA_PERSON_NAME, subName);
            if (fromDate != null) {
                intent.putExtra(PersonDetailActivity.EXTRA_FROM_DATE, fromDate);
            }
            if (toDate != null) {
                intent.putExtra(PersonDetailActivity.EXTRA_TO_DATE, toDate);
            }
            UiEffects.startWithSlide(this, intent);
        } else {
            openCategoryHistory();
        }
    }

    private void openCategoryHistory() {
        Intent intent = new Intent(this, TransactionHistoryActivity.class);
        intent.putExtra(TransactionHistoryActivity.EXTRA_CATEGORY, categoryName);
        if (fromDate != null) {
            intent.putExtra(TransactionHistoryActivity.EXTRA_FROM_DATE, fromDate);
        }
        if (toDate != null) {
            intent.putExtra(TransactionHistoryActivity.EXTRA_TO_DATE, toDate);
        }
        UiEffects.startWithSlide(this, intent);
    }
}
