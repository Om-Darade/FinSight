package com.om.finsight;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.transition.TransitionManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.om.finsight.models.Transaction;
import com.om.finsight.parser.SmsInboxReader;
import com.om.finsight.repositories.TransactionRepository;
import com.om.finsight.utils.FormatUtils;
import com.om.finsight.utils.UiEffects;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Allows the user to sync bank SMS from a chosen cutoff date or paste a single SMS to analyze and save.
 */
public class SmsImportActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "finsight_prefs";
    private static final String KEY_SMS_CUTOFF_MILLIS = "sms_cutoff_millis";

    private TransactionRepository repository;
    private ExecutorService executor;

    private ViewGroup layoutSmsRoot;
    private EditText edtSmsMessage;
    private Button btnSyncInbox;
    private Button btnSmsCutoffDate;
    private Button btnClearSmsCutoff;
    private TextView txtSmsSyncNote;
    private LinearLayout layoutSmsResult;
    private TextView txtResultOutcome;
    private TextView txtResultMessage;
    private TextView txtResultBreakdown;

    private final ActivityResultLauncher<String> readSmsPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    runInboxSync();
                } else if (!shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS)) {
                    showPermissionSettingsDialog();
                } else {
                    Toast.makeText(
                            this,
                            "SMS permission is required to scan your inbox. You can still paste SMS below.",
                            Toast.LENGTH_LONG
                    ).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sms_import);
        UiEffects.applyEdgeToEdgePadding(findViewById(R.id.rootScrollSms));

        repository = new TransactionRepository(this);
        executor = Executors.newSingleThreadExecutor();

        layoutSmsRoot = findViewById(R.id.layoutSmsRoot);
        edtSmsMessage = findViewById(R.id.edtSmsMessage);
        btnSyncInbox = findViewById(R.id.btnSyncInbox);
        btnSmsCutoffDate = findViewById(R.id.btnSmsCutoffDate);
        btnClearSmsCutoff = findViewById(R.id.btnClearSmsCutoff);
        txtSmsSyncNote = findViewById(R.id.txtSmsSyncNote);
        layoutSmsResult = findViewById(R.id.layoutSmsResult);
        txtResultOutcome = findViewById(R.id.txtResultOutcome);
        txtResultMessage = findViewById(R.id.txtResultMessage);
        txtResultBreakdown = findViewById(R.id.txtResultBreakdown);

        findViewById(R.id.btnBackSms).setOnClickListener(v -> UiEffects.finishWithSlide(this));

        Button btnAnalyze = findViewById(R.id.btnAnalyzeSmsAction);
        Button btnClear = findViewById(R.id.btnClearSms);

        updateCutoffUi();
        btnSmsCutoffDate.setOnClickListener(v -> pickCutoffDate());
        btnClearSmsCutoff.setOnClickListener(v -> {
            saveCutoffMillis(-1L);
            updateCutoffUi();
        });
        btnSyncInbox.setOnClickListener(v -> startInboxSyncFlow());
        btnAnalyze.setOnClickListener(v -> analyzeAndSave());
        btnClear.setOnClickListener(v -> {
            TransitionManager.beginDelayedTransition(layoutSmsRoot);
            edtSmsMessage.setText("");
            layoutSmsResult.setVisibility(View.GONE);
        });

        bindSample(R.id.btnSampleExpense,
                "Your A/c XX1234 has been debited by Rs.250.00 on 06-12-2026 for UPI transaction to ZOMATO. Ref No 612345678901.");
        bindSample(R.id.btnSampleIncome,
                "Dear Customer, INR 1500.00 has been credited to your A/c XX5678 on 06-12-2026.");
        bindSample(R.id.btnSampleFailed,
                "Your payment of Rs.300.00 to AMAZON has failed.");
        bindSample(R.id.btnSamplePending,
                "Your payment of Rs.700.00 to FLIPKART is pending.");
        bindSample(R.id.btnSampleReversed,
                "Your payment of Rs.900.00 to SWIGGY has been reversed.");
        bindSample(R.id.btnSampleRefund,
                "Rs.450.00 refunded to your A/c XX1234 from AMAZON on 07-12-2026.");
        bindSample(R.id.btnSamplePromo,
                "Congratulations! Get 20% cashback on your next purchase. Offer valid today.");

        UiEffects.animateEntrance(findViewById(R.id.cardInboxSync), 30);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    private void startInboxSyncFlow() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED) {
            runInboxSync();
            return;
        }

        if (shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("SMS Permission Needed")
                    .setMessage("FinSight reads your SMS inbox strictly on your device to detect bank and UPI transactions. Messages are never uploaded.")
                    .setPositiveButton("Continue", (d, w) ->
                            readSmsPermissionLauncher.launch(Manifest.permission.READ_SMS))
                    .setNegativeButton("Cancel", null)
                    .show();
        } else {
            readSmsPermissionLauncher.launch(Manifest.permission.READ_SMS);
        }
    }

    private void showPermissionSettingsDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Enable SMS Permission")
                .setMessage("SMS permission was denied. Enable SMS permission in App Settings to sync your inbox, or paste messages manually below.")
                .setPositiveButton("Open Settings", (d, w) -> {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    intent.setData(Uri.fromParts("package", getPackageName(), null));
                    startActivity(intent);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private long getSavedCutoffMillis() {
        SharedPreferences prefs = getApplicationContext().getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        return prefs.getLong(KEY_SMS_CUTOFF_MILLIS, -1L);
    }

    private void saveCutoffMillis(long millis) {
        getApplicationContext()
                .getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putLong(KEY_SMS_CUTOFF_MILLIS, millis)
                .apply();
    }

    private void updateCutoffUi() {
        long cutoff = getSavedCutoffMillis();
        if (cutoff > 0) {
            String formatted = new SimpleDateFormat("dd MMM yyyy", Locale.US).format(new Date(cutoff));
            btnSmsCutoffDate.setText("From: " + formatted);
            btnClearSmsCutoff.setVisibility(View.VISIBLE);
            txtSmsSyncNote.setText(
                    "Only SMS from " + formatted + " onward will be synced. Older SMS are skipped until you change or reset this date."
            );
        } else {
            btnSmsCutoffDate.setText("All dates (Last 200 SMS)");
            btnClearSmsCutoff.setVisibility(View.GONE);
            txtSmsSyncNote.setText(
                    "Scans up to 200 recent SMS locally on-device. Set a start date below to skip older SMS."
            );
        }
    }

    private void pickCutoffDate() {
        Calendar cal = Calendar.getInstance();
        long saved = getSavedCutoffMillis();
        if (saved > 0) {
            cal.setTimeInMillis(saved);
        }
        new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    Calendar chosen = Calendar.getInstance();
                    chosen.set(year, month, dayOfMonth, 0, 0, 0);
                    chosen.set(Calendar.MILLISECOND, 0);
                    saveCutoffMillis(chosen.getTimeInMillis());
                    updateCutoffUi();
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void runInboxSync() {
        btnSyncInbox.setEnabled(false);
        btnSyncInbox.setText("Syncing Inbox...");

        long savedCutoff = getSavedCutoffMillis();
        Long cutoffArg = savedCutoff > 0 ? savedCutoff : null;
        int limit = cutoffArg != null
                ? SmsInboxReader.DATE_FILTERED_MAX_MESSAGES
                : SmsInboxReader.DEFAULT_MAX_MESSAGES;

        executor.execute(() -> {
            TransactionRepository.InboxSyncSummary summary =
                    repository.syncFromDeviceInbox(getApplicationContext(), limit, cutoffArg);

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                btnSyncInbox.setEnabled(true);
                btnSyncInbox.setText("Sync SMS Inbox");
                showSyncSummary(summary);
            });
        });
    }

    private void showSyncSummary(TransactionRepository.InboxSyncSummary summary) {
        TransitionManager.beginDelayedTransition(layoutSmsRoot);
        layoutSmsResult.setVisibility(View.VISIBLE);
        if (summary.getScannedCount() == 0) {
            txtResultOutcome.setText("Inbox Empty");
            txtResultOutcome.setTextColor(ContextCompat.getColor(this, R.color.fs_text_secondary));
            txtResultMessage.setText("No SMS messages were found in the device inbox.");
        } else {
            txtResultOutcome.setText("SMS Inbox Sync Complete");
            txtResultOutcome.setTextColor(ContextCompat.getColor(this, R.color.fs_income));
            txtResultMessage.setText(String.format(
                    Locale.US,
                    "Scanned %d inbox messages locally.",
                    summary.getScannedCount()
            ));
        }

        String breakdown = String.format(
                Locale.US,
                "Scanned: %d\nNew Transactions Saved: %d\nSaved for Review: %d\nDuplicates Skipped: %d\nIgnored (Promo/OTP/Other): %d",
                summary.getScannedCount(),
                summary.getSavedCount(),
                summary.getReviewCount(),
                summary.getDuplicateCount(),
                summary.getIgnoredCount()
        );
        txtResultBreakdown.setText(breakdown);
    }

    private void bindSample(int buttonId, String sampleSms) {
        Button btn = findViewById(buttonId);
        btn.setOnClickListener(v -> edtSmsMessage.setText(sampleSms));
    }

    private void analyzeAndSave() {
        String sms = edtSmsMessage.getText().toString().trim();
        if (sms.isEmpty()) {
            Toast.makeText(this, "Paste an SMS message first.", Toast.LENGTH_SHORT).show();
            return;
        }

        TransactionRepository.ProcessSmsResult result = repository.processAndSaveSms(sms);
        TransitionManager.beginDelayedTransition(layoutSmsRoot);
        layoutSmsResult.setVisibility(View.VISIBLE);
        txtResultMessage.setText(result.getMessage());

        switch (result.getOutcome()) {
            case SAVED:
                txtResultOutcome.setText("Transaction Processed");
                txtResultOutcome.setTextColor(ContextCompat.getColor(this, R.color.fs_income));
                break;
            case SAVED_FOR_REVIEW:
                txtResultOutcome.setText("Saved for Review");
                txtResultOutcome.setTextColor(ContextCompat.getColor(this, R.color.fs_accent));
                break;
            case DUPLICATE:
                txtResultOutcome.setText("Duplicate Detected");
                txtResultOutcome.setTextColor(ContextCompat.getColor(this, R.color.fs_warning));
                break;
            case UNRECOGNIZED:
            default:
                txtResultOutcome.setText("Unrecognized Message");
                txtResultOutcome.setTextColor(ContextCompat.getColor(this, R.color.fs_expense));
                break;
        }

        txtResultBreakdown.setText(formatBreakdown(result.getTransaction()));
    }

    private String formatBreakdown(Transaction t) {
        if (t == null) {
            return "No structured fields could be extracted.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Type: ").append(valueOrDash(t.getType())).append("\n");
        sb.append("Amount: ").append(t.getAmount() > 0 ? FormatUtils.formatCurrency(t.getAmount()) : "—").append("\n");
        sb.append("Status: ").append(valueOrDash(t.getStatus())).append("\n");
        sb.append("Category: ").append(valueOrDash(t.getCategory())).append("\n");
        sb.append("Source: ").append(valueOrDash(t.getPaymentSource())).append("\n");
        sb.append("Merchant: ").append(valueOrDash(t.getMerchant())).append("\n");
        sb.append("Description: ").append(valueOrDash(t.getDescription())).append("\n");
        sb.append("Date: ").append(valueOrDash(t.getDate())).append("\n");
        sb.append("Account: ").append(valueOrDash(t.getAccount())).append("\n");
        sb.append("Ref ID: ").append(valueOrDash(t.getReferenceId()));
        return sb.toString();
    }

    private String valueOrDash(String value) {
        return (value == null || value.trim().isEmpty()) ? "—" : value.trim();
    }
}
