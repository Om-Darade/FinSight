package com.om.finsight.utils;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.om.finsight.R;
import com.om.finsight.models.Transaction;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Shared currency, sign, theme-aware color, and row-binding helpers used across UI screens.
 */
public final class FormatUtils {

    private static final DecimalFormatSymbols US_SYMBOLS = DecimalFormatSymbols.getInstance(Locale.US);

    private FormatUtils() {
    }

    public static String formatCurrency(double amount) {
        DecimalFormat df = new DecimalFormat("#,##0.00", US_SYMBOLS);
        if (amount < 0) {
            return "- ₹ " + df.format(Math.abs(amount));
        }
        return "₹ " + df.format(amount);
    }

    public static String formatSignedAmount(Transaction t) {
        if (t == null) {
            return "₹ 0.00";
        }
        DecimalFormat df = new DecimalFormat("#,##0.00", US_SYMBOLS);
        String formatted = "₹" + df.format(t.getAmount());
        if (Transaction.TYPE_INCOME.equalsIgnoreCase(t.getType())
                || Transaction.TYPE_REFUND.equalsIgnoreCase(t.getType())) {
            return "+ " + formatted;
        }
        if (Transaction.TYPE_EXPENSE.equalsIgnoreCase(t.getType())) {
            return "- " + formatted;
        }
        return formatted;
    }

    public static int getAmountColor(Context context, Transaction t) {
        if (t == null) {
            return ContextCompat.getColor(context, R.color.fs_text_primary);
        }
        if (!Transaction.STATUS_SUCCESS.equalsIgnoreCase(t.getStatus())) {
            return ContextCompat.getColor(context, R.color.fs_text_secondary);
        }
        if (Transaction.TYPE_INCOME.equalsIgnoreCase(t.getType())
                || Transaction.TYPE_REFUND.equalsIgnoreCase(t.getType())) {
            return ContextCompat.getColor(context, R.color.fs_income);
        }
        if (Transaction.TYPE_EXPENSE.equalsIgnoreCase(t.getType())) {
            return ContextCompat.getColor(context, R.color.fs_expense);
        }
        return ContextCompat.getColor(context, R.color.fs_text_primary);
    }

    public static int getStatusColor(Context context, String status) {
        if (Transaction.STATUS_SUCCESS.equalsIgnoreCase(status)) {
            return ContextCompat.getColor(context, R.color.fs_income);
        }
        if (Transaction.STATUS_FAILED.equalsIgnoreCase(status)) {
            return ContextCompat.getColor(context, R.color.fs_expense);
        }
        if (Transaction.STATUS_PENDING.equalsIgnoreCase(status)) {
            return ContextCompat.getColor(context, R.color.fs_warning);
        }
        if (Transaction.STATUS_REVERSED.equalsIgnoreCase(status)) {
            return ContextCompat.getColor(context, R.color.fs_reversed);
        }
        if (Transaction.STATUS_NEEDS_REVIEW.equalsIgnoreCase(status)) {
            return ContextCompat.getColor(context, R.color.fs_accent);
        }
        return ContextCompat.getColor(context, R.color.fs_text_secondary);
    }

    public static String formatDisplayStatus(String status) {
        if (status == null || status.trim().isEmpty()) {
            return Transaction.STATUS_SUCCESS;
        }
        if (Transaction.STATUS_NEEDS_REVIEW.equalsIgnoreCase(status)) {
            return "REVIEW";
        }
        return status.toUpperCase(Locale.US);
    }

    /**
     * Populates a transaction row view (item_transaction.xml) consistently across screens.
     */
    public static void bindTransactionRow(View row, Transaction t) {
        if (row == null || t == null) {
            return;
        }
        Context context = row.getContext();
        TextView txtTitle = row.findViewById(R.id.txtItemTitle);
        TextView txtMeta = row.findViewById(R.id.txtItemMeta);
        TextView txtAmount = row.findViewById(R.id.txtItemAmount);
        TextView txtStatus = row.findViewById(R.id.txtItemStatus);

        txtTitle.setText(t.getDisplayTitle());
        String category = (t.getCategory() != null && !t.getCategory().isEmpty())
                ? t.getCategory()
                : t.getType();
        String acct = (t.getAccount() != null && !t.getAccount().trim().isEmpty())
                ? " • ••" + t.getAccount().trim()
                : "";
        String date = t.getDate() != null ? t.getDate() : "";
        txtMeta.setText(category + acct + " • " + date);
        txtAmount.setText(formatSignedAmount(t));
        txtAmount.setTextColor(getAmountColor(context, t));
        txtStatus.setText(formatDisplayStatus(t.getStatus()));
        txtStatus.setTextColor(getStatusColor(context, t.getStatus()));
    }
}
