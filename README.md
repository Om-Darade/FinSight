# FinSight

**FinSight** is an offline-first personal finance Android application (Java, XML, SQLite) that converts bank/UPI SMS messages and manual entries into validated, deduplicated, account-tracked financial records.

## Key Features

- **Live Financial Dashboard (`MainActivity`)**: Displays real-time Total Balance, Income, Expenses, Income vs Expense ratio bar, recent transactions, review alerts, and a persisted **Day / Night** theme toggle.
- **Multi-Account Tracking (`AccountsActivity`)**: Register bank accounts with a custom nickname, last 4–5 digits, and starting balance. Transactions from SMS and manual entries automatically update matching account balances and can be filtered per account.
- **On-Device SMS Processing & Inbox Sync (`SmsImportActivity`)**:
  - Paste a single SMS or sync up to 200 recent messages locally via `READ_SMS` (`SmsInboxReader`).
  - Extracts amount (`Rs.`, `INR`, `₹`), type (`Income`, `Expense`, `Refund`), status (`SUCCESS`, `PENDING`, `FAILED`, `REVERSED`, `NEEDS_REVIEW`), category, merchant, payment source, account digits, date, and reference ID.
  - Rejects promotional/OTP messages and prevents duplicate imports across executions (`DuplicateChecker` + `dismissed_sms`).
- **Transaction Validation Rules**:
  - `FAILED`, `PENDING`, `REVERSED`, and `NEEDS_REVIEW` records never corrupt balance or income/expense totals.
  - Deleted SMS transactions are remembered so subsequent inbox syncs do not re-import them.
- **Manual Entry & History (`AddTransactionActivity`, `TransactionHistoryActivity`, `TransactionDetailActivity`)**:
  - Add Income/Expense with category, account assignment, description, and date picker.
  - Filter history by Type (`All`, `Income`, `Expenses`, `Review`), Account, and Date, plus edit/approve or delete records.

## Architecture

```text
com.om.finsight
├── FinSightApp.java
├── MainActivity.java
├── AccountsActivity.java
├── AddTransactionActivity.java
├── SmsImportActivity.java
├── TransactionHistoryActivity.java
├── TransactionDetailActivity.java
├── DatabaseHelper.java            (SQLite finsight.db v4)
├── models/
│   ├── BankAccount.java
│   └── Transaction.java
├── parser/
│   ├── SmsParser.java
│   └── SmsInboxReader.java
├── validation/
│   ├── TransactionValidator.java
│   └── DuplicateChecker.java
├── repositories/
│   └── TransactionRepository.java
└── utils/
    ├── FinanceCalculator.java
    ├── FormatUtils.java
    ├── ThemeManager.java
    └── UiEffects.java
```

## Tech Stack

- **Language**: Java 11
- **UI**: Android XML Layouts, Material Components (`DayNight.NoActionBar`), custom adaptive vector icon
- **Persistence**: Local SQLite (`finsight.db`, `SQLiteOpenHelper`)
- **Min / Target SDK**: `minSdk 23` / `targetSdk 37`

## Building & Testing

```bash
./gradlew testDebugUnitTest assembleDebug
```
