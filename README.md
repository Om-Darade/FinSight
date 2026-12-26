# FinSight

**FinSight** is an offline-first personal finance Android application (Java, XML, SQLite) that converts bank/UPI SMS messages and manual entries into validated, deduplicated, account-tracked financial records.

## Key Features

- **Accounts-First Dashboard (`MainActivity`)**: Centers on your configured bank accounts (no cluttered global total), shows Income/Expenses overview, review alerts, recent transactions, and a persisted **Day / Night** theme toggle.
- **Multi-Account Tracking (`AccountsActivity`)**: Register bank accounts with a custom nickname, last 4–5 digits, and starting balance. Transactions from SMS and manual entries automatically update matching account balances and can be filtered per account.
- **Smart Category Groups & Sub-Sections (`CategoriesActivity`, `CategoryDetailActivity`)**:
  - Auto-groups expenses into **Quick Commerce** (`Zepto`, `Blinkit`, `Instamart`), **Online Purchases** (`Amazon`, `Flipkart`, `Myntra`), **Food & Dining** (`Zomato`, `Swiggy`, restaurants), **Medical & Health** (`Apollo`, `PharmEasy`, `1mg`), **Travel & Transport**, **Bill Payments**, and **Entertainment**.
  - Inside every category, view dynamic per-merchant/restaurant sub-sections and create **custom transaction types** with auto-match SMS keywords.
  - Unknown merchants route to **Review** (`Uncategorized`), and categorizing them teaches FinSight a local rule for future SMS.
- **People & Friends Payment Ledger (`PeopleLedgerActivity`, `PersonDetailActivity`)**:
  - Tracks total paid, total received, and net balance per friend/payee, with **From / To** date filters that dynamically recalculate totals.
- **On-Device SMS Processing & Date-Limited Inbox Sync (`SmsImportActivity`)**:
  - Paste a single SMS or sync local inbox messages via `READ_SMS` (`SmsInboxReader`) with a persisted **Sync SMS From Date** cutoff so older messages are skipped.
  - Rejects promotional/OTP messages and prevents duplicate or deleted-SMS re-imports (`DuplicateChecker` + `dismissed_sms`).
- **Manual Entry & History (`AddTransactionActivity`, `TransactionHistoryActivity`, `TransactionDetailActivity`)**:
  - Add Income/Expense with category (or `+ New Type`), optional Person/Merchant, account assignment, description, and date picker.
  - Filter history by Type (`All`, `Income`, `Expenses`, `Review`), Account, Category, and Date range, plus edit/approve or delete records.

## Architecture

```text
com.om.finsight
├── FinSightApp.java
├── MainActivity.java
├── AccountsActivity.java
├── CategoriesActivity.java
├── CategoryDetailActivity.java
├── PeopleLedgerActivity.java
├── PersonDetailActivity.java
├── AddTransactionActivity.java
├── SmsImportActivity.java
├── TransactionHistoryActivity.java
├── TransactionDetailActivity.java
├── DatabaseHelper.java            (SQLite finsight.db v5)
├── models/
│   ├── BankAccount.java
│   ├── CategoryRule.java
│   ├── CategorySummary.java
│   ├── PersonSummary.java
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
