package com.om.finsight;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.om.finsight.models.CategoryRule;
import com.om.finsight.models.CategorySummary;
import com.om.finsight.models.PersonSummary;
import com.om.finsight.repositories.TransactionRepository;
import com.om.finsight.utils.FormatUtils;
import com.om.finsight.utils.UiEffects;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Displays transactions grouped into smart categories (Quick Commerce, Food, Medical, etc.)
 * and lets users create custom categories with SMS keywords.
 */
public class CategoriesActivity extends AppCompatActivity {

    private TransactionRepository repository;

    private LinearLayout categoryGroupsContainer;
    private LinearLayout customCategoriesContainer;
    private View cardCustomRules;
    private View txtCategoriesEmpty;
    private Button btnFromDate;
    private Button btnToDate;
    private Button btnClearDates;

    private String fromDate = null;
    private String toDate = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_categories);
        UiEffects.applyEdgeToEdgePadding(findViewById(R.id.rootCategories));

        repository = new TransactionRepository(this);

        categoryGroupsContainer = findViewById(R.id.categoryGroupsContainer);
        customCategoriesContainer = findViewById(R.id.customCategoriesContainer);
        cardCustomRules = findViewById(R.id.cardCustomRules);
        txtCategoriesEmpty = findViewById(R.id.txtCategoriesEmpty);
        btnFromDate = findViewById(R.id.btnCatFromDate);
        btnToDate = findViewById(R.id.btnCatToDate);
        btnClearDates = findViewById(R.id.btnCatClearDates);

        findViewById(R.id.btnBackCategories).setOnClickListener(v -> UiEffects.finishWithSlide(this));
        findViewById(R.id.btnNewCategory).setOnClickListener(v ->
                CategoryDialogHelper.showAddCategoryDialog(this, repository, name -> refresh()));

        btnFromDate.setOnClickListener(v -> pickDate(true));
        btnToDate.setOnClickListener(v -> pickDate(false));
        btnClearDates.setOnClickListener(v -> {
            fromDate = null;
            toDate = null;
            btnFromDate.setText("From: Any");
            btnToDate.setText("To: Any");
            btnClearDates.setVisibility(View.GONE);
            refresh();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void pickDate(boolean isFrom) {
        Calendar cal = Calendar.getInstance();
        new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    String iso = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                    if (isFrom) {
                        fromDate = iso;
                        btnFromDate.setText("From: " + iso);
                    } else {
                        toDate = iso;
                        btnToDate.setText("To: " + iso);
                    }
                    btnClearDates.setVisibility(View.VISIBLE);
                    refresh();
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void refresh() {
        renderCustomRules();
        renderCategoryGroups();
    }

    private void renderCustomRules() {
        List<CategoryRule> rules = repository.getCustomCategories();
        customCategoriesContainer.removeAllViews();

        if (rules.isEmpty()) {
            cardCustomRules.setVisibility(View.GONE);
            return;
        }
        cardCustomRules.setVisibility(View.VISIBLE);

        for (CategoryRule rule : rules) {
            TextView tv = new TextView(this);
            String kw = (rule.getKeywords() != null && !rule.getKeywords().isEmpty())
                    ? "  •  keywords: " + rule.getKeywords()
                    : "";
            tv.setText("• " + rule.getName() + " (" + rule.getType() + ")" + kw + "   [Tap to remove]");
            tv.setTextSize(13f);
            tv.setPadding(4, 10, 4, 10);
            tv.setTextColor(getResources().getColor(R.color.fs_text_secondary, getTheme()));
            tv.setOnClickListener(v -> confirmDeleteCustom(rule));
            customCategoriesContainer.addView(tv);
        }
    }

    private void confirmDeleteCustom(CategoryRule rule) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Remove Custom Category")
                .setMessage("Delete \"" + rule.getName() + "\"? Existing transactions will keep their category text.")
                .setPositiveButton("Remove", (d, w) -> {
                    if (repository.deleteCustomCategory(rule.getId())) {
                        Toast.makeText(this, "Category removed.", Toast.LENGTH_SHORT).show();
                        refresh();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void renderCategoryGroups() {
        List<CategorySummary> groups = repository.getCategorySummaries(fromDate, toDate);
        categoryGroupsContainer.removeAllViews();

        if (groups.isEmpty()) {
            txtCategoriesEmpty.setVisibility(View.VISIBLE);
            return;
        }
        txtCategoriesEmpty.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < groups.size(); i++) {
            CategorySummary item = groups.get(i);
            View card = inflater.inflate(R.layout.item_category_group, categoryGroupsContainer, false);

            TextView txtName = card.findViewById(R.id.txtCategoryGroupName);
            TextView txtCount = card.findViewById(R.id.txtCategoryGroupCount);
            TextView txtExpense = card.findViewById(R.id.txtCategoryGroupExpense);
            TextView txtIncome = card.findViewById(R.id.txtCategoryGroupIncome);

            txtName.setText(item.getCategory());
            int count = item.getTransactionCount();
            List<PersonSummary> merchants = repository.getCategoryMerchantBreakdown(
                    item.getCategory(), fromDate, toDate
            );
            StringBuilder preview = new StringBuilder();
            int limit = Math.min(3, merchants.size());
            for (int m = 0; m < limit; m++) {
                if (m > 0) {
                    preview.append(", ");
                }
                preview.append(merchants.get(m).getName());
            }
            if (merchants.size() > 3) {
                preview.append(" +").append(merchants.size() - 3);
            }
            String countText = count + (count == 1 ? " txn" : " txns");
            txtCount.setText(preview.length() > 0 ? preview + " • " + countText : countText);

            if (item.getTotalExpense() > 0) {
                txtExpense.setVisibility(View.VISIBLE);
                txtExpense.setText("- " + FormatUtils.formatCurrency(item.getTotalExpense()));
            } else {
                txtExpense.setVisibility(View.GONE);
            }

            if (item.getTotalIncome() > 0) {
                txtIncome.setVisibility(View.VISIBLE);
                txtIncome.setText("+ " + FormatUtils.formatCurrency(item.getTotalIncome()));
            } else {
                txtIncome.setVisibility(View.GONE);
            }

            card.setOnClickListener(v -> {
                Intent intent = new Intent(this, CategoryDetailActivity.class);
                intent.putExtra(CategoryDetailActivity.EXTRA_CATEGORY, item.getCategory());
                if (fromDate != null) {
                    intent.putExtra(CategoryDetailActivity.EXTRA_FROM_DATE, fromDate);
                }
                if (toDate != null) {
                    intent.putExtra(CategoryDetailActivity.EXTRA_TO_DATE, toDate);
                }
                UiEffects.startWithSlide(this, intent);
            });

            categoryGroupsContainer.addView(card);
            UiEffects.animateEntrance(card, i * 35L);
        }
    }
}
