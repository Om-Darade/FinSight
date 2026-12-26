package com.om.finsight;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.om.finsight.models.BankAccount;
import com.om.finsight.repositories.TransactionRepository;

import java.util.Locale;

/**
 * Reusable dialog helper to add or edit a BankAccount with validation.
 */
public final class AccountDialogHelper {

    private AccountDialogHelper() {
    }

    public static void showAccountDialog(
            Activity activity,
            TransactionRepository repository,
            BankAccount existing,
            Runnable onSaved) {
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_add_account, null);
        EditText edtName = view.findViewById(R.id.edtAccountName);
        EditText edtDigits = view.findViewById(R.id.edtAccountDigits);
        EditText edtInitial = view.findViewById(R.id.edtInitialBalance);

        boolean isEdit = existing != null;
        if (isEdit) {
            edtName.setText(existing.getName());
            edtDigits.setText(existing.getAccountDigits());
            edtInitial.setText(String.format(Locale.US, "%.2f", existing.getInitialBalance()));
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(isEdit ? "Edit Account" : "Add Bank Account")
                .setView(view)
                .setPositiveButton(isEdit ? "Save" : "Add Account", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setOnClickListener(v -> {
                String name = edtName.getText().toString().trim();
                String digits = BankAccount.normalizeDigits(edtDigits.getText().toString());
                String initialRaw = edtInitial.getText().toString().trim().replace(",", "");

                if (name.isEmpty()) {
                    edtName.setError("Enter account name");
                    return;
                }
                if (!BankAccount.isValidDigits(digits)) {
                    edtDigits.setError("Enter last 4 or 5 digits");
                    return;
                }

                double initialBalance = 0.0;
                if (!initialRaw.isEmpty()) {
                    try {
                        initialBalance = Double.parseDouble(initialRaw);
                        if (!Double.isFinite(initialBalance) || initialBalance < 0) {
                            edtInitial.setError("Balance cannot be negative");
                            return;
                        }
                    } catch (NumberFormatException e) {
                        edtInitial.setError("Enter a valid number");
                        return;
                    }
                }

                if (isEdit) {
                    existing.setName(name);
                    existing.setAccountDigits(digits);
                    existing.setInitialBalance(initialBalance);
                    if (!repository.updateAccount(existing)) {
                        edtDigits.setError("Another account already uses these digits");
                        return;
                    }
                    Toast.makeText(activity, "Account updated.", Toast.LENGTH_SHORT).show();
                } else {
                    BankAccount created = new BankAccount(name, digits, initialBalance);
                    if (repository.addAccount(created) == -1) {
                        edtDigits.setError("An account with these digits already exists");
                        return;
                    }
                    Toast.makeText(activity, "Account added!", Toast.LENGTH_SHORT).show();
                }

                dialog.dismiss();
                if (onSaved != null) {
                    onSaved.run();
                }
            });
        });

        dialog.show();
    }
}
