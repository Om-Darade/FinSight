package com.om.finsight;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.om.finsight.models.PersonSummary;
import com.om.finsight.repositories.TransactionRepository;
import com.om.finsight.utils.FormatUtils;
import com.om.finsight.utils.UiEffects;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Displays all friends, people, and merchants with Paid / Received / Net totals.
 */
public class PeopleLedgerActivity extends AppCompatActivity {

    private TransactionRepository repository;

    private LinearLayout peopleContainer;
    private View txtPeopleEmpty;
    private EditText edtSearchPerson;
    private MaterialButton btnPeopleAll;
    private MaterialButton btnPeopleFriends;
    private Button btnFromDate;
    private Button btnToDate;
    private Button btnClearDates;

    private boolean friendsOnly = false;
    private String searchQuery = "";
    private String fromDate = null;
    private String toDate = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_people_ledger);
        UiEffects.applyEdgeToEdgePadding(findViewById(R.id.rootPeopleLedger));

        repository = new TransactionRepository(this);

        peopleContainer = findViewById(R.id.peopleContainer);
        txtPeopleEmpty = findViewById(R.id.txtPeopleEmpty);
        edtSearchPerson = findViewById(R.id.edtSearchPerson);
        btnPeopleAll = findViewById(R.id.btnPeopleAll);
        btnPeopleFriends = findViewById(R.id.btnPeopleFriends);
        btnFromDate = findViewById(R.id.btnPeopleFromDate);
        btnToDate = findViewById(R.id.btnPeopleToDate);
        btnClearDates = findViewById(R.id.btnPeopleClearDates);

        findViewById(R.id.btnBackPeople).setOnClickListener(v -> UiEffects.finishWithSlide(this));

        btnPeopleAll.setOnClickListener(v -> {
            friendsOnly = false;
            updateChipStyles();
            renderPeople();
        });
        btnPeopleFriends.setOnClickListener(v -> {
            friendsOnly = true;
            updateChipStyles();
            renderPeople();
        });

        edtSearchPerson.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.US) : "";
                renderPeople();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        btnFromDate.setOnClickListener(v -> pickDate(true));
        btnToDate.setOnClickListener(v -> pickDate(false));
        btnClearDates.setOnClickListener(v -> {
            fromDate = null;
            toDate = null;
            btnFromDate.setText("From: Any");
            btnToDate.setText("To: Any");
            btnClearDates.setVisibility(View.GONE);
            renderPeople();
        });

        updateChipStyles();
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderPeople();
    }

    private void updateChipStyles() {
        styleChip(btnPeopleAll, !friendsOnly);
        styleChip(btnPeopleFriends, friendsOnly);
    }

    private void styleChip(MaterialButton btn, boolean active) {
        int bg = ContextCompat.getColor(this, active ? R.color.fs_accent : R.color.fs_bg_card);
        int fg = ContextCompat.getColor(this, active ? R.color.white : R.color.fs_text_primary);
        btn.setBackgroundTintList(ColorStateList.valueOf(bg));
        btn.setTextColor(fg);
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
                    renderPeople();
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void renderPeople() {
        String catFilter = friendsOnly ? "Friends & People" : null;
        List<PersonSummary> list = repository.getPeopleSummaries(fromDate, toDate, catFilter);
        peopleContainer.removeAllViews();

        LayoutInflater inflater = LayoutInflater.from(this);
        int rendered = 0;

        for (PersonSummary person : list) {
            if (!searchQuery.isEmpty() && !person.getName().toLowerCase(Locale.US).contains(searchQuery)) {
                continue;
            }
            View card = inflater.inflate(R.layout.item_person_ledger, peopleContainer, false);
            TextView txtName = card.findViewById(R.id.txtPersonName);
            TextView txtMeta = card.findViewById(R.id.txtPersonMeta);
            TextView txtNet = card.findViewById(R.id.txtPersonNet);
            TextView txtPaid = card.findViewById(R.id.txtPersonPaid);
            TextView txtReceived = card.findViewById(R.id.txtPersonReceived);

            txtName.setText(person.getName());
            int count = person.getTransactionCount();
            txtMeta.setText(count + (count == 1 ? " txn" : " txns")
                    + " • " + person.getLastCategory()
                    + " • " + person.getLastDate());

            txtPaid.setText("Paid: " + FormatUtils.formatCurrency(person.getTotalPaid()));
            txtReceived.setText("Received: " + FormatUtils.formatCurrency(person.getTotalReceived()));

            double net = person.getNetBalance();
            if (Math.abs(net) < 0.01) {
                txtNet.setText("Settled");
                txtNet.setTextColor(ContextCompat.getColor(this, R.color.fs_text_secondary));
            } else if (net > 0) {
                txtNet.setText("Net + " + FormatUtils.formatCurrency(net));
                txtNet.setTextColor(ContextCompat.getColor(this, R.color.fs_income));
            } else {
                txtNet.setText("Net - " + FormatUtils.formatCurrency(Math.abs(net)));
                txtNet.setTextColor(ContextCompat.getColor(this, R.color.fs_expense));
            }

            card.setOnClickListener(v -> {
                Intent intent = new Intent(this, PersonDetailActivity.class);
                intent.putExtra(PersonDetailActivity.EXTRA_PERSON_NAME, person.getName());
                if (fromDate != null) {
                    intent.putExtra(PersonDetailActivity.EXTRA_FROM_DATE, fromDate);
                }
                if (toDate != null) {
                    intent.putExtra(PersonDetailActivity.EXTRA_TO_DATE, toDate);
                }
                UiEffects.startWithSlide(this, intent);
            });

            peopleContainer.addView(card);
            rendered++;
        }

        txtPeopleEmpty.setVisibility(rendered == 0 ? View.VISIBLE : View.GONE);
    }
}
