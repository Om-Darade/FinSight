package com.om.finsight;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.om.finsight.models.CategoryRule;
import com.om.finsight.models.Transaction;
import com.om.finsight.repositories.TransactionRepository;

/**
 * Shared dialog to create a custom transaction category with optional SMS auto-match keywords.
 */
public final class CategoryDialogHelper {

    public interface OnCategoryCreatedListener {
        void onCategoryCreated(String categoryName);
    }

    private CategoryDialogHelper() {
    }

    public static void showAddCategoryDialog(
            Activity activity,
            TransactionRepository repository,
            OnCategoryCreatedListener listener) {
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_add_category, null);
        EditText edtName = view.findViewById(R.id.edtCustomCategoryName);
        RadioButton radioIncome = view.findViewById(R.id.radioCatIncome);
        EditText edtKeywords = view.findViewById(R.id.edtCustomCategoryKeywords);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("New Transaction Type / Category")
                .setView(view)
                .setPositiveButton("Create", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setOnClickListener(v -> {
                String name = edtName.getText().toString().trim();
                if (name.isEmpty()) {
                    edtName.setError("Enter category name");
                    return;
                }
                String type = radioIncome.isChecked()
                        ? Transaction.TYPE_INCOME
                        : Transaction.TYPE_EXPENSE;
                String keywords = edtKeywords.getText().toString().trim();

                CategoryRule rule = new CategoryRule(name, type, keywords);
                long id = repository.addCustomCategory(rule);
                if (id == -1) {
                    edtName.setError("Category already exists");
                    return;
                }
                Toast.makeText(activity, "Category \"" + name + "\" added!", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                if (listener != null) {
                    listener.onCategoryCreated(name);
                }
            });
        });

        dialog.show();
    }
}
