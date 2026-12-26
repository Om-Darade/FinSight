package com.om.finsight;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.om.finsight.models.BankAccount;
import com.om.finsight.models.CategoryRule;
import com.om.finsight.models.Transaction;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * SQLite persistence helper for finsight.db managing transactions CRUD, queries, and migrations.
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "finsight.db";
    private static final int DATABASE_VERSION = 5;

    public static final String TABLE_TRANSACTIONS = "transactions";
    public static final String TABLE_DISMISSED_SMS = "dismissed_sms";
    public static final String TABLE_ACCOUNTS = "accounts";
    public static final String TABLE_CUSTOM_CATEGORIES = "custom_categories";
    public static final String TABLE_MERCHANT_RULES = "merchant_rules";

    public static final String COL_ID = "id";
    public static final String COL_TYPE = "type";
    public static final String COL_AMOUNT = "amount";
    public static final String COL_STATUS = "status";
    public static final String COL_CATEGORY = "category";
    public static final String COL_DESCRIPTION = "description";
    public static final String COL_MERCHANT = "merchant";
    public static final String COL_PAYMENT_SOURCE = "payment_source";
    public static final String COL_REFERENCE_ID = "reference_id";
    public static final String COL_ACCOUNT = "account";
    public static final String COL_DATE = "date";
    public static final String COL_TIME = "time";
    public static final String COL_TRANSACTION_DATE = "transaction_date";
    public static final String COL_RAW_MESSAGE = "raw_message";
    public static final String COL_ORIGIN = "origin";
    public static final String COL_DEDUP_KEY = "dedup_key";
    public static final String COL_CREATED_AT = "created_at";

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createTable = "CREATE TABLE " + TABLE_TRANSACTIONS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_TYPE + " TEXT NOT NULL, "
                + COL_AMOUNT + " REAL NOT NULL, "
                + COL_STATUS + " TEXT NOT NULL DEFAULT 'SUCCESS', "
                + COL_CATEGORY + " TEXT, "
                + COL_DESCRIPTION + " TEXT, "
                + COL_MERCHANT + " TEXT, "
                + COL_PAYMENT_SOURCE + " TEXT, "
                + COL_REFERENCE_ID + " TEXT, "
                + COL_ACCOUNT + " TEXT, "
                + COL_DATE + " TEXT NOT NULL, "
                + COL_TIME + " TEXT, "
                + COL_TRANSACTION_DATE + " TEXT, "
                + COL_RAW_MESSAGE + " TEXT, "
                + COL_ORIGIN + " TEXT NOT NULL DEFAULT 'Manual', "
                + COL_DEDUP_KEY + " TEXT, "
                + COL_CREATED_AT + " INTEGER NOT NULL DEFAULT 0"
                + ")";
        db.execSQL(createTable);
        createDismissedSmsTable(db);
        createAccountsTable(db);
        createCategoryTables(db);
        createIndexes(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE " + TABLE_TRANSACTIONS + " ADD COLUMN " + COL_STATUS + " TEXT NOT NULL DEFAULT 'SUCCESS'");
            db.execSQL("ALTER TABLE " + TABLE_TRANSACTIONS + " ADD COLUMN " + COL_MERCHANT + " TEXT");
            db.execSQL("ALTER TABLE " + TABLE_TRANSACTIONS + " ADD COLUMN " + COL_PAYMENT_SOURCE + " TEXT");
            db.execSQL("ALTER TABLE " + TABLE_TRANSACTIONS + " ADD COLUMN " + COL_REFERENCE_ID + " TEXT");
            db.execSQL("ALTER TABLE " + TABLE_TRANSACTIONS + " ADD COLUMN " + COL_ACCOUNT + " TEXT");
            db.execSQL("ALTER TABLE " + TABLE_TRANSACTIONS + " ADD COLUMN " + COL_DATE + " TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE " + TABLE_TRANSACTIONS + " ADD COLUMN " + COL_TIME + " TEXT");
            db.execSQL("ALTER TABLE " + TABLE_TRANSACTIONS + " ADD COLUMN " + COL_RAW_MESSAGE + " TEXT");
            db.execSQL("ALTER TABLE " + TABLE_TRANSACTIONS + " ADD COLUMN " + COL_ORIGIN + " TEXT NOT NULL DEFAULT 'Manual'");
            db.execSQL("ALTER TABLE " + TABLE_TRANSACTIONS + " ADD COLUMN " + COL_DEDUP_KEY + " TEXT");
            db.execSQL("ALTER TABLE " + TABLE_TRANSACTIONS + " ADD COLUMN " + COL_CREATED_AT + " INTEGER NOT NULL DEFAULT 0");

            // Preserve existing v1 timestamps in the structured date and time columns.
            db.execSQL("UPDATE " + TABLE_TRANSACTIONS
                    + " SET " + COL_DATE + " = CASE WHEN length(" + COL_TRANSACTION_DATE + ") >= 10 THEN substr(" + COL_TRANSACTION_DATE + ", 1, 10) ELSE '' END, "
                    + COL_TIME + " = CASE WHEN length(" + COL_TRANSACTION_DATE + ") >= 19 THEN substr(" + COL_TRANSACTION_DATE + ", 12, 8) ELSE '' END");
            createIndexes(db);
        }
        if (oldVersion < 3) {
            createDismissedSmsTable(db);
        }
        if (oldVersion < 4) {
            createAccountsTable(db);
        }
        if (oldVersion < 5) {
            createCategoryTables(db);
        }
    }

    private void createCategoryTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_CUSTOM_CATEGORIES + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "name TEXT NOT NULL UNIQUE, "
                + "type TEXT NOT NULL DEFAULT 'Expense', "
                + "keywords TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_MERCHANT_RULES + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "merchant_key TEXT NOT NULL UNIQUE, "
                + "category TEXT NOT NULL)");
    }

    private void createAccountsTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_ACCOUNTS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "name TEXT NOT NULL, "
                + "account_digits TEXT NOT NULL UNIQUE, "
                + "initial_balance REAL NOT NULL DEFAULT 0, "
                + "created_at INTEGER NOT NULL DEFAULT 0)");
    }

    private void createDismissedSmsTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_DISMISSED_SMS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "dedup_key TEXT, "
                + "reference_id TEXT, "
                + "raw_message TEXT)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_dismissed_dedup ON " + TABLE_DISMISSED_SMS + " (dedup_key)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_dismissed_ref ON " + TABLE_DISMISSED_SMS + " (reference_id)");
    }

    private void createIndexes(SQLiteDatabase db) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_transactions_date ON " + TABLE_TRANSACTIONS + " (" + COL_DATE + ")");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_transactions_dedup ON " + TABLE_TRANSACTIONS + " (" + COL_DEDUP_KEY + ")");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_transactions_ref ON " + TABLE_TRANSACTIONS + " (" + COL_REFERENCE_ID + ")");
    }

    /**
     * Backward-compatible insert helper for manual entries.
     */
    public boolean insertTransaction(String type, double amount, String category, String description) {
        Date now = new Date();
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now);
        String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(now);

        Transaction transaction = new Transaction(
                amount,
                type,
                Transaction.STATUS_SUCCESS,
                category,
                description,
                null,
                "Manual",
                null,
                null,
                date,
                time,
                null,
                Transaction.ORIGIN_MANUAL
        );
        return insertTransaction(transaction) != -1;
    }

    public long insertTransaction(Transaction t) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = toContentValues(t);
        long id = db.insert(TABLE_TRANSACTIONS, null, values);
        if (id != -1) {
            t.setId(id);
        }
        return id;
    }

    public boolean updateTransaction(Transaction t) {
        if (t == null || t.getId() <= 0) {
            return false;
        }
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = toContentValues(t);
        int rows = db.update(TABLE_TRANSACTIONS, values, COL_ID + " = ?", new String[]{String.valueOf(t.getId())});
        return rows > 0;
    }

    public boolean deleteTransaction(long id) {
        Transaction existing = getTransactionById(id);
        SQLiteDatabase db = this.getWritableDatabase();
        if (existing != null && Transaction.ORIGIN_SMS.equalsIgnoreCase(existing.getOrigin())) {
            recordDismissedSms(db, existing);
        }
        int rows = db.delete(TABLE_TRANSACTIONS, COL_ID + " = ?", new String[]{String.valueOf(id)});
        return rows > 0;
    }

    private void recordDismissedSms(SQLiteDatabase db, Transaction t) {
        ContentValues cv = new ContentValues();
        cv.put("dedup_key", t.getDedupKey());
        cv.put("reference_id", t.getReferenceId());
        cv.put("raw_message", t.getRawMessage() != null ? t.getRawMessage().trim() : null);
        db.insert(TABLE_DISMISSED_SMS, null, cv);
    }

    public boolean isDismissedSms(Transaction t) {
        if (t == null) {
            return false;
        }
        if (t.getReferenceId() != null && !t.getReferenceId().trim().isEmpty()) {
            if (existsInTable(TABLE_DISMISSED_SMS, "LOWER(reference_id) = LOWER(?)",
                    new String[]{t.getReferenceId().trim()})) {
                return true;
            }
        }
        if (t.getDedupKey() != null && !t.getDedupKey().trim().isEmpty()) {
            if (existsInTable(TABLE_DISMISSED_SMS, "dedup_key = ?",
                    new String[]{t.getDedupKey().trim()})) {
                return true;
            }
        }
        if (t.getRawMessage() != null && !t.getRawMessage().trim().isEmpty()) {
            return existsInTable(TABLE_DISMISSED_SMS, "LOWER(TRIM(raw_message)) = ?",
                    new String[]{t.getRawMessage().trim().toLowerCase(Locale.US)});
        }
        return false;
    }

    public Transaction getTransactionById(long id) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = null;
        try {
            cursor = db.query(
                    TABLE_TRANSACTIONS,
                    null,
                    COL_ID + " = ?",
                    new String[]{String.valueOf(id)},
                    null,
                    null,
                    null
            );
            if (cursor.moveToFirst()) {
                return cursorToTransaction(cursor);
            }
            return null;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    public List<Transaction> getAllTransactions() {
        return queryTransactions(null, null, null);
    }

    public List<Transaction> getRecentTransactions(int limit) {
        return queryTransactions(null, null, String.valueOf(limit));
    }

    public List<Transaction> getTransactionsByDate(String date) {
        return queryTransactions(COL_DATE + " = ?", new String[]{date}, null);
    }

    public List<Transaction> getFilteredTransactions(String typeFilter, String dateFilter) {
        return getFilteredTransactions(typeFilter, dateFilter, null);
    }

    public List<Transaction> getFilteredTransactions(String typeFilter, String dateFilter, String accountDigitsFilter) {
        return getFilteredTransactions(typeFilter, dateFilter, dateFilter, accountDigitsFilter, null, null);
    }

    public List<Transaction> getFilteredTransactions(
            String typeFilter,
            String fromDate,
            String toDate,
            String accountDigitsFilter,
            String categoryFilter,
            String exactPayeeName) {
        List<String> clauses = new ArrayList<>();
        List<String> args = new ArrayList<>();

        if (typeFilter != null && !typeFilter.isEmpty() && !"All".equalsIgnoreCase(typeFilter)) {
            if (Transaction.TYPE_INCOME.equalsIgnoreCase(typeFilter)) {
                clauses.add("(" + COL_TYPE + " = ? OR " + COL_TYPE + " = ?)");
                args.add(Transaction.TYPE_INCOME);
                args.add(Transaction.TYPE_REFUND);
            } else if ("Expenses".equalsIgnoreCase(typeFilter) || Transaction.TYPE_EXPENSE.equalsIgnoreCase(typeFilter)) {
                clauses.add(COL_TYPE + " = ?");
                args.add(Transaction.TYPE_EXPENSE);
            } else if (Transaction.STATUS_NEEDS_REVIEW.equalsIgnoreCase(typeFilter)) {
                clauses.add("(" + COL_STATUS + " = ? OR " + COL_CATEGORY + " = ?)");
                args.add(Transaction.STATUS_NEEDS_REVIEW);
                args.add("Uncategorized");
            }
        }

        if (fromDate != null && !fromDate.trim().isEmpty()) {
            clauses.add(COL_DATE + " >= ?");
            args.add(fromDate.trim());
        }

        if (toDate != null && !toDate.trim().isEmpty()) {
            clauses.add(COL_DATE + " <= ?");
            args.add(toDate.trim());
        }

        if (categoryFilter != null && !categoryFilter.trim().isEmpty()) {
            clauses.add("LOWER(" + COL_CATEGORY + ") = LOWER(?)");
            args.add(categoryFilter.trim());
        }

        if (exactPayeeName != null && !exactPayeeName.trim().isEmpty()) {
            clauses.add("LOWER(TRIM(COALESCE(" + COL_MERCHANT + ", ''))) = LOWER(?)");
            args.add(exactPayeeName.trim());
        }

        if (accountDigitsFilter != null && !accountDigitsFilter.trim().isEmpty()) {
            String digits = BankAccount.normalizeDigits(accountDigitsFilter);
            if (!digits.isEmpty()) {
                clauses.add("(" + COL_ACCOUNT + " = ? OR " + COL_ACCOUNT + " LIKE ?)");
                args.add(digits);
                args.add("%" + digits);
            }
        }

        String selection = clauses.isEmpty() ? null : android.text.TextUtils.join(" AND ", clauses);
        String[] selectionArgs = args.isEmpty() ? null : args.toArray(new String[0]);
        return queryTransactions(selection, selectionArgs, null);
    }

    // ---------- Custom Categories & Learned Merchant Rules ----------

    public long insertCustomCategory(CategoryRule rule) {
        if (rule == null || rule.getName().isEmpty()) {
            return -1;
        }
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("name", rule.getName());
        cv.put("type", nonEmptyOrDefault(rule.getType(), Transaction.TYPE_EXPENSE));
        cv.put("keywords", rule.getKeywords());
        long id = db.insertWithOnConflict(TABLE_CUSTOM_CATEGORIES, null, cv, SQLiteDatabase.CONFLICT_IGNORE);
        if (id != -1) {
            rule.setId(id);
        }
        return id;
    }

    public boolean deleteCustomCategory(long id) {
        SQLiteDatabase db = this.getWritableDatabase();
        return db.delete(TABLE_CUSTOM_CATEGORIES, "id = ?", new String[]{String.valueOf(id)}) > 0;
    }

    public List<CategoryRule> getCustomCategories() {
        List<CategoryRule> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = null;
        try {
            cursor = db.query(TABLE_CUSTOM_CATEGORIES, null, null, null, null, null, "name ASC");
            while (cursor.moveToNext()) {
                CategoryRule rule = new CategoryRule();
                rule.setId(cursor.getLong(cursor.getColumnIndexOrThrow("id")));
                rule.setName(cursor.getString(cursor.getColumnIndexOrThrow("name")));
                rule.setType(cursor.getString(cursor.getColumnIndexOrThrow("type")));
                rule.setKeywords(cursor.getString(cursor.getColumnIndexOrThrow("keywords")));
                list.add(rule);
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return list;
    }

    public void saveMerchantRule(String merchantName, String category) {
        if (merchantName == null || merchantName.trim().isEmpty()
                || category == null || category.trim().isEmpty()
                || "Uncategorized".equalsIgnoreCase(category.trim())) {
            return;
        }
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("merchant_key", merchantName.trim().toLowerCase(Locale.US));
        cv.put("category", category.trim());
        db.insertWithOnConflict(TABLE_MERCHANT_RULES, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public Map<String, String> getMerchantRulesMap() {
        Map<String, String> map = new HashMap<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = null;
        try {
            cursor = db.query(TABLE_MERCHANT_RULES, null, null, null, null, null, null);
            while (cursor.moveToNext()) {
                String key = cursor.getString(cursor.getColumnIndexOrThrow("merchant_key"));
                String cat = cursor.getString(cursor.getColumnIndexOrThrow("category"));
                if (key != null && cat != null) {
                    map.put(key.trim().toLowerCase(Locale.US), cat);
                }
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return map;
    }

    // ---------- Bank Accounts CRUD ----------

    public long insertAccount(BankAccount account) {
        if (account == null || !BankAccount.isValidDigits(account.getAccountDigits())) {
            return -1;
        }
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("name", account.getName());
        values.put("account_digits", account.getAccountDigits());
        values.put("initial_balance", account.getInitialBalance());
        values.put("created_at", account.getCreatedAt() > 0 ? account.getCreatedAt() : System.currentTimeMillis());

        long id = db.insertWithOnConflict(TABLE_ACCOUNTS, null, values, SQLiteDatabase.CONFLICT_IGNORE);
        if (id != -1) {
            account.setId(id);
        }
        return id;
    }

    public boolean updateAccount(BankAccount account) {
        if (account == null || account.getId() <= 0 || !BankAccount.isValidDigits(account.getAccountDigits())) {
            return false;
        }
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("name", account.getName());
        values.put("account_digits", account.getAccountDigits());
        values.put("initial_balance", account.getInitialBalance());
        int rows = db.updateWithOnConflict(
                TABLE_ACCOUNTS,
                values,
                "id = ?",
                new String[]{String.valueOf(account.getId())},
                SQLiteDatabase.CONFLICT_IGNORE
        );
        return rows > 0;
    }

    public boolean deleteAccount(long accountId) {
        SQLiteDatabase db = this.getWritableDatabase();
        int rows = db.delete(TABLE_ACCOUNTS, "id = ?", new String[]{String.valueOf(accountId)});
        return rows > 0;
    }

    public List<BankAccount> getAllAccounts() {
        List<BankAccount> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = null;
        try {
            cursor = db.query(TABLE_ACCOUNTS, null, null, null, null, null, "id ASC");
            while (cursor.moveToNext()) {
                BankAccount acc = new BankAccount();
                acc.setId(cursor.getLong(cursor.getColumnIndexOrThrow("id")));
                acc.setName(cursor.getString(cursor.getColumnIndexOrThrow("name")));
                acc.setAccountDigits(cursor.getString(cursor.getColumnIndexOrThrow("account_digits")));
                acc.setInitialBalance(cursor.getDouble(cursor.getColumnIndexOrThrow("initial_balance")));
                acc.setCreatedAt(cursor.getLong(cursor.getColumnIndexOrThrow("created_at")));
                list.add(acc);
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return list;
    }

    public boolean existsByDedupKey(String dedupKey) {
        if (dedupKey == null || dedupKey.trim().isEmpty()) {
            return false;
        }
        return existsWhere(COL_DEDUP_KEY + " = ?", new String[]{dedupKey});
    }

    public boolean existsByReferenceId(String referenceId) {
        if (referenceId == null || referenceId.trim().isEmpty()) {
            return false;
        }
        return existsWhere("LOWER(" + COL_REFERENCE_ID + ") = LOWER(?)", new String[]{referenceId.trim()});
    }

    public boolean existsByRawSms(String normalizedRawMessage) {
        if (normalizedRawMessage == null || normalizedRawMessage.trim().isEmpty()) {
            return false;
        }
        return existsWhere(
                COL_ORIGIN + " = ? AND LOWER(TRIM(" + COL_RAW_MESSAGE + ")) = ?",
                new String[]{Transaction.ORIGIN_SMS, normalizedRawMessage.trim().toLowerCase(Locale.US)}
        );
    }

    public double getTotalIncome() {
        return sumAmount(
                COL_STATUS + " = ? AND (" + COL_TYPE + " = ? OR " + COL_TYPE + " = ?)",
                new String[]{Transaction.STATUS_SUCCESS, Transaction.TYPE_INCOME, Transaction.TYPE_REFUND}
        );
    }

    public double getTotalExpenses() {
        return sumAmount(
                COL_STATUS + " = ? AND " + COL_TYPE + " = ?",
                new String[]{Transaction.STATUS_SUCCESS, Transaction.TYPE_EXPENSE}
        );
    }

    public int getTransactionCount() {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = null;
        try {
            cursor = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_TRANSACTIONS, null);
            if (cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
            return 0;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    private boolean existsWhere(String selection, String[] args) {
        return existsInTable(TABLE_TRANSACTIONS, selection, args);
    }

    private boolean existsInTable(String table, String selection, String[] args) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = null;
        try {
            cursor = db.query(
                    table,
                    new String[]{COL_ID},
                    selection,
                    args,
                    null,
                    null,
                    null,
                    "1"
            );
            return cursor.moveToFirst();
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    private double sumAmount(String selection, String[] args) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = null;
        try {
            cursor = db.rawQuery(
                    "SELECT COALESCE(SUM(" + COL_AMOUNT + "), 0) FROM " + TABLE_TRANSACTIONS + " WHERE " + selection,
                    args
            );
            if (cursor.moveToFirst()) {
                return cursor.getDouble(0);
            }
            return 0.0;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    private List<Transaction> queryTransactions(String selection, String[] args, String limit) {
        List<Transaction> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = null;
        try {
            String orderBy = COL_DATE + " DESC, " + COL_TIME + " DESC, " + COL_ID + " DESC";
            cursor = db.query(
                    TABLE_TRANSACTIONS,
                    null,
                    selection,
                    args,
                    null,
                    null,
                    orderBy,
                    limit
            );
            while (cursor.moveToNext()) {
                list.add(cursorToTransaction(cursor));
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return list;
    }

    private ContentValues toContentValues(Transaction t) {
        ContentValues values = new ContentValues();
        String date = nonEmptyOrDefault(t.getDate(), new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()));
        String time = nonEmptyOrDefault(t.getTime(), new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()));

        values.put(COL_TYPE, nonEmptyOrDefault(t.getType(), Transaction.TYPE_UNKNOWN));
        values.put(COL_AMOUNT, t.getAmount());
        values.put(COL_STATUS, nonEmptyOrDefault(t.getStatus(), Transaction.STATUS_SUCCESS));
        values.put(COL_CATEGORY, t.getCategory());
        values.put(COL_DESCRIPTION, t.getDescription());
        values.put(COL_MERCHANT, t.getMerchant());
        values.put(COL_PAYMENT_SOURCE, t.getPaymentSource());
        values.put(COL_REFERENCE_ID, t.getReferenceId());
        values.put(COL_ACCOUNT, t.getAccount());
        values.put(COL_DATE, date);
        values.put(COL_TIME, time);
        values.put(COL_TRANSACTION_DATE, (date + " " + time).trim());
        values.put(COL_RAW_MESSAGE, t.getRawMessage());
        values.put(COL_ORIGIN, nonEmptyOrDefault(t.getOrigin(), Transaction.ORIGIN_MANUAL));
        values.put(COL_DEDUP_KEY, t.getDedupKey());
        values.put(COL_CREATED_AT, t.getCreatedAt() > 0 ? t.getCreatedAt() : System.currentTimeMillis());
        return values;
    }

    private Transaction cursorToTransaction(Cursor cursor) {
        Transaction t = new Transaction();
        t.setId(cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID)));
        t.setType(cursor.getString(cursor.getColumnIndexOrThrow(COL_TYPE)));
        t.setAmount(cursor.getDouble(cursor.getColumnIndexOrThrow(COL_AMOUNT)));
        t.setStatus(cursor.getString(cursor.getColumnIndexOrThrow(COL_STATUS)));
        t.setCategory(cursor.getString(cursor.getColumnIndexOrThrow(COL_CATEGORY)));
        t.setDescription(cursor.getString(cursor.getColumnIndexOrThrow(COL_DESCRIPTION)));
        t.setMerchant(cursor.getString(cursor.getColumnIndexOrThrow(COL_MERCHANT)));
        t.setPaymentSource(cursor.getString(cursor.getColumnIndexOrThrow(COL_PAYMENT_SOURCE)));
        t.setReferenceId(cursor.getString(cursor.getColumnIndexOrThrow(COL_REFERENCE_ID)));
        t.setAccount(cursor.getString(cursor.getColumnIndexOrThrow(COL_ACCOUNT)));

        String date = cursor.getString(cursor.getColumnIndexOrThrow(COL_DATE));
        String time = cursor.getString(cursor.getColumnIndexOrThrow(COL_TIME));
        if ((date == null || date.isEmpty())) {
            String legacy = cursor.getString(cursor.getColumnIndexOrThrow(COL_TRANSACTION_DATE));
            if (legacy != null && legacy.length() >= 10) {
                date = legacy.substring(0, 10);
                if ((time == null || time.isEmpty()) && legacy.length() >= 19) {
                    time = legacy.substring(11, 19);
                }
            }
        }
        t.setDate(date);
        t.setTime(time);
        t.setRawMessage(cursor.getString(cursor.getColumnIndexOrThrow(COL_RAW_MESSAGE)));
        t.setOrigin(cursor.getString(cursor.getColumnIndexOrThrow(COL_ORIGIN)));
        t.setDedupKey(cursor.getString(cursor.getColumnIndexOrThrow(COL_DEDUP_KEY)));
        t.setCreatedAt(cursor.getLong(cursor.getColumnIndexOrThrow(COL_CREATED_AT)));
        return t;
    }

    private String nonEmptyOrDefault(String value, String fallback) {
        return (value == null || value.trim().isEmpty()) ? fallback : value.trim();
    }
}
