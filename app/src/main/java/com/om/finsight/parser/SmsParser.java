package com.om.finsight.parser;

import com.om.finsight.models.CategoryRule;
import com.om.finsight.models.Transaction;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses bank and payment SMS messages into structured Transaction objects,
 * applying smart category grouping, custom category keywords, and learned merchant rules.
 */
public class SmsParser {

    private static final Pattern AMOUNT_PATTERN = Pattern.compile(
            "(?:Rs\\.?|INR|₹)\\s*([\\d,]+(?:\\.\\d+)?)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ACCOUNT_PATTERN = Pattern.compile(
            "(?:A/c|Ac|Account|Card)(?:\\s+(?:No\\.?|ending(?:\\s+in)?))?\\s*(?:XX+|X+|\\*+|#|ending(?:\\s+in)?\\s*)?(\\d{4,})",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern REF_PATTERN = Pattern.compile(
            "(?:UPI\\s*Ref(?:\\s*No\\.?)?|Ref(?:erence)?(?:\\s*(?:No\\.?|Id|#))?|UTR(?:\\s*No\\.?)?|Txn\\s*(?:Id|No\\.?))\\s*[:\\-#]?\\s*([A-Z0-9]{6,24})",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern MERCHANT_PATTERN = Pattern.compile(
            "(?:transaction\\s+to|transfer\\s+to|payment\\s+to|\\bpaid\\s+to|\\bsent\\s+to|\\bfrom|\\bat|\\btowards|\\bto)\\s+"
                    + "([A-Za-z0-9][A-Za-z0-9 &._-]*?)"
                    + "(?=\\s+(?:has\\s+(?:been\\s+)?(?:failed|reversed|declined|succeeded|completed)|"
                    + "was\\s+(?:failed|successful|reversed|declined|completed)|"
                    + "is\\s+(?:pending|processing|successful|failed|declined|reversed)|"
                    + "on|dated|at|via|using|through|ref|utr|txn)\\b|[.,;]|$)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SENT_YOU_PATTERN = Pattern.compile(
            "^([A-Za-z][A-Za-z0-9 &._-]{1,30}?)\\s+sent\\s+you\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern DATE_DMY_DASH = Pattern.compile("\\b(\\d{2}-\\d{2}-\\d{4})\\b");
    private static final Pattern DATE_DMY_SLASH = Pattern.compile("\\b(\\d{2}/\\d{2}/\\d{4})\\b");
    private static final Pattern DATE_YMD_DASH = Pattern.compile("\\b(\\d{4}-\\d{2}-\\d{2})\\b");
    private static final Pattern DATE_D_MMM_Y = Pattern.compile("\\b(\\d{1,2}[-\\s][A-Za-z]{3}[-\\s]\\d{4})\\b");

    private SmsParser() {
    }

    public static Transaction parseSMS(String sms) {
        return parseSMS(sms, new Date(), null, null);
    }

    public static Transaction parseSMS(String sms, Date receivedAt) {
        return parseSMS(sms, receivedAt, null, null);
    }

    /**
     * Parses a raw SMS with optional user-defined category rules and learned merchant mappings.
     */
    public static Transaction parseSMS(
            String sms,
            Date receivedAt,
            List<CategoryRule> customCategories,
            Map<String, String> learnedMerchantRules) {
        if (sms == null || sms.trim().isEmpty()) {
            return null;
        }

        String trimmedSms = sms.trim();
        String lowerSms = trimmedSms.toLowerCase(Locale.US);
        Date now = receivedAt != null ? receivedAt : new Date();

        double amount = extractAmount(trimmedSms);
        boolean isOtpOrPromo = isOtpOrPromotionalMessage(lowerSms);

        String status = detectStatus(lowerSms);
        String type = isOtpOrPromo ? Transaction.TYPE_UNKNOWN : detectType(lowerSms);

        if (!isOtpOrPromo && amount > 0 && Transaction.TYPE_UNKNOWN.equals(type) && hasFinancialContext(lowerSms)) {
            status = Transaction.STATUS_NEEDS_REVIEW;
        }

        DateExtraction dateInfo = extractDate(trimmedSms, now);
        String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(now);
        String account = extractGroup(ACCOUNT_PATTERN, trimmedSms);
        String referenceId = extractGroup(REF_PATTERN, trimmedSms);
        String paymentSource = detectPaymentSource(lowerSms, type);
        String merchant = extractMerchant(trimmedSms);
        String category = classifyCategory(
                lowerSms,
                type,
                paymentSource,
                merchant,
                customCategories,
                learnedMerchantRules
        );
        String description = buildDescription(merchant, paymentSource, category, type, account, lowerSms);

        Transaction transaction = new Transaction(
                amount,
                type,
                status,
                category,
                description,
                merchant,
                paymentSource,
                referenceId,
                account,
                dateInfo.isoDate,
                time,
                trimmedSms,
                Transaction.ORIGIN_SMS
        );
        transaction.setCreatedAt(now.getTime());
        transaction.setDedupKey(buildDedupKey(transaction, dateInfo.explicit));
        return transaction;
    }

    private static double extractAmount(String sms) {
        Matcher matcher = AMOUNT_PATTERN.matcher(sms);
        if (!matcher.find()) {
            return 0.0;
        }
        String raw = matcher.group(1);
        if (raw == null) {
            return 0.0;
        }
        try {
            return Double.parseDouble(raw.replace(",", ""));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private static boolean isOtpOrPromotionalMessage(String lowerSms) {
        if (lowerSms.contains("otp") || lowerSms.contains("one time password") || lowerSms.contains("verification code")) {
            return true;
        }
        boolean hasPromoWords = lowerSms.contains("cashback offer")
                || lowerSms.contains("offer valid")
                || lowerSms.contains("pre-approved")
                || lowerSms.contains("congratulations")
                || lowerSms.contains("apply now")
                || lowerSms.contains("win up to");
        boolean hasActionVerb = lowerSms.contains("debited")
                || lowerSms.contains("credited")
                || lowerSms.contains("spent")
                || lowerSms.contains("withdrawn")
                || lowerSms.contains("refunded");
        return hasPromoWords && !hasActionVerb;
    }

    private static boolean hasFinancialContext(String lowerSms) {
        return lowerSms.contains("a/c")
                || lowerSms.contains("account")
                || lowerSms.contains("bank")
                || lowerSms.contains("upi")
                || lowerSms.contains("card")
                || lowerSms.contains("txn")
                || lowerSms.contains("utr")
                || lowerSms.contains("ref");
    }

    private static String detectStatus(String lowerSms) {
        if (lowerSms.contains("reversed") || lowerSms.contains("reversal")) {
            return Transaction.STATUS_REVERSED;
        }
        if (lowerSms.contains("failed")
                || lowerSms.contains("declined")
                || lowerSms.contains("unsuccessful")
                || lowerSms.contains("rejected")
                || lowerSms.contains("cancelled")
                || lowerSms.contains("canceled")) {
            return Transaction.STATUS_FAILED;
        }
        if (lowerSms.contains("pending")
                || lowerSms.contains("processing")
                || lowerSms.contains("in progress")
                || lowerSms.contains("awaiting")) {
            return Transaction.STATUS_PENDING;
        }
        return Transaction.STATUS_SUCCESS;
    }

    private static String detectType(String lowerSms) {
        if (lowerSms.contains("refund")) {
            return Transaction.TYPE_REFUND;
        }
        if (lowerSms.contains("credited")
                || lowerSms.contains("received")
                || lowerSms.contains("deposited")
                || lowerSms.contains("sent you")
                || lowerSms.contains("salary")) {
            return Transaction.TYPE_INCOME;
        }
        if (lowerSms.contains("debited")
                || lowerSms.contains("spent")
                || lowerSms.contains("withdrawn")
                || lowerSms.contains("deducted")
                || lowerSms.contains("paid")
                || lowerSms.contains("sent")
                || lowerSms.contains("transferred")
                || lowerSms.contains("payment of")
                || lowerSms.contains("payment to")
                || lowerSms.contains("purchase")) {
            return Transaction.TYPE_EXPENSE;
        }
        return Transaction.TYPE_UNKNOWN;
    }

    private static String detectPaymentSource(String lowerSms, String type) {
        if (lowerSms.contains("upi") || lowerSms.contains("vpa") || lowerSms.contains("@")) {
            return "UPI";
        }
        if (lowerSms.contains("atm")) {
            return "ATM";
        }
        if (lowerSms.contains("debit card")) {
            return "Debit Card";
        }
        if (lowerSms.contains("credit card")) {
            return "Credit Card";
        }
        if (lowerSms.contains("card")) {
            return "Debit Card";
        }
        if (lowerSms.contains("netbanking") || lowerSms.contains("imps") || lowerSms.contains("neft") || lowerSms.contains("rtgs")) {
            return "Bank Transfer";
        }
        if (Transaction.TYPE_INCOME.equals(type) || Transaction.TYPE_REFUND.equals(type)) {
            return "Bank Credit";
        }
        return "Bank Account";
    }

    private static String classifyCategory(
            String lowerSms,
            String type,
            String paymentSource,
            String merchant,
            List<CategoryRule> customCategories,
            Map<String, String> learnedMerchantRules) {
        if (Transaction.TYPE_UNKNOWN.equals(type)) {
            return "Uncategorized";
        }
        if (Transaction.TYPE_REFUND.equals(type)) {
            return "Refund";
        }

        // 1. Learned exact merchant rule takes highest priority for consistency with user edits.
        if (learnedMerchantRules != null && merchant != null && !merchant.trim().isEmpty()) {
            String learned = learnedMerchantRules.get(merchant.trim().toLowerCase(Locale.US));
            if (learned != null && !learned.trim().isEmpty()) {
                return learned.trim();
            }
        }

        // 2. Custom user-defined categories with matching keywords.
        if (customCategories != null) {
            for (CategoryRule rule : customCategories) {
                if (rule != null && rule.matchesText(lowerSms)) {
                    return rule.getName();
                }
            }
        }

        if (Transaction.TYPE_INCOME.equals(type)) {
            if (lowerSms.contains("salary") || lowerSms.contains("payroll")) {
                return "Salary";
            }
            if ("UPI".equals(paymentSource) || lowerSms.contains("received") || lowerSms.contains("sent you")) {
                return "Money Received";
            }
            if (lowerSms.contains("credited") || lowerSms.contains("deposited")) {
                return "Bank Credit";
            }
            return "Other Income";
        }

        // 3. Built-in Expense Category Groups
        if (containsAny(lowerSms, "zepto", "blinkit", "instamart", "bigbasket", "bb now", "dunzo")) {
            return "Quick Commerce";
        }
        if (containsAny(lowerSms, "apollo", "pharmeasy", "1mg", "netmeds", "medplus",
                "pharmacy", "medical", "medicine", "hospital", "clinic", "doctor", "diagnostic")) {
            return "Medical & Health";
        }
        if (containsAny(lowerSms, "zomato", "swiggy", "dominos", "pizza", "kfc", "mcdonald",
                "burger", "starbucks", "cafe", "restaurant", "bakery", "biryani", "food")) {
            return "Food & Dining";
        }
        if (containsAny(lowerSms, "amazon", "flipkart", "myntra", "ajio", "meesho",
                "nykaa", "tatacliq", "reliance digital", "online", "ecom", "order")) {
            return "Online Purchases";
        }
        if (containsAny(lowerSms, "uber", "ola", "rapido", "irctc", "metro", "redbus",
                "makemytrip", "goibibo", "petrol", "diesel", "fuel", "hpcl", "bpcl", "iocl", "fastag")) {
            return "Travel & Transport";
        }
        if (containsAny(lowerSms, "netflix", "spotify", "hotstar", "prime video",
                "bookmyshow", "pvr", "inox", "movie", "youtube")) {
            return "Entertainment";
        }
        if ("ATM".equals(paymentSource) || lowerSms.contains("withdrawn")) {
            return "ATM Withdrawals";
        }
        if (containsAny(lowerSms, "bill", "electricity", "water", "gas", "broadband",
                "jio", "airtel", "bsnl", "recharge", "dth", "emi", "rent", "insurance")) {
            return "Bill Payments";
        }
        if ("Debit Card".equals(paymentSource) || "Credit Card".equals(paymentSource)) {
            return "Debit Card Payments";
        }

        // If an unknown person/merchant was detected (e.g., friend or local shop), mark Uncategorized for Review.
        if (merchant != null && !merchant.trim().isEmpty()) {
            return "Uncategorized";
        }
        if ("UPI".equals(paymentSource)) {
            return "UPI Payments";
        }
        return "Other Outgoing";
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private static String extractMerchant(String sms) {
        Matcher sentYou = SENT_YOU_PATTERN.matcher(sms);
        if (sentYou.find()) {
            String sender = sentYou.group(1);
            if (sender != null && !sender.trim().isEmpty()) {
                return sender.trim();
            }
        }

        Matcher matcher = MERCHANT_PATTERN.matcher(sms);
        while (matcher.find()) {
            String candidate = matcher.group(1);
            if (candidate == null) {
                continue;
            }
            String cleaned = candidate.trim();
            String lower = cleaned.toLowerCase(Locale.US);
            if (lower.startsWith("your ")
                    || lower.equals("account")
                    || lower.equals("upi payment")
                    || lower.equals("upi transaction")
                    || lower.equals("upi")) {
                continue;
            }
            return cleaned;
        }
        return "";
    }

    private static String buildDescription(
            String merchant,
            String paymentSource,
            String category,
            String type,
            String account,
            String lowerSms) {
        if (merchant != null && !merchant.isEmpty()) {
            if ("UPI".equals(paymentSource) && Transaction.TYPE_EXPENSE.equals(type)) {
                return "UPI payment to " + merchant;
            }
            return merchant;
        }
        if (lowerSms.contains("upi payment")) {
            return "UPI payment";
        }
        if (Transaction.TYPE_INCOME.equals(type)) {
            return account != null && !account.isEmpty()
                    ? category + " (A/c " + account + ")"
                    : category;
        }
        if (Transaction.TYPE_REFUND.equals(type)) {
            return "Refund credited";
        }
        if (Transaction.TYPE_UNKNOWN.equals(type)) {
            return "Needs review";
        }
        return category;
    }

    private static String extractGroup(Pattern pattern, String input) {
        Matcher matcher = pattern.matcher(input);
        if (matcher.find()) {
            String value = matcher.group(1);
            return value != null ? value.trim() : "";
        }
        return "";
    }

    private static DateExtraction extractDate(String sms, Date fallback) {
        String iso;
        if ((iso = tryParseDate(DATE_YMD_DASH, sms, "yyyy-MM-dd")) != null) {
            return new DateExtraction(iso, true);
        }
        if ((iso = tryParseDate(DATE_DMY_DASH, sms, "dd-MM-yyyy")) != null) {
            return new DateExtraction(iso, true);
        }
        if ((iso = tryParseDate(DATE_DMY_SLASH, sms, "dd/MM/yyyy")) != null) {
            return new DateExtraction(iso, true);
        }
        if ((iso = tryParseDate(DATE_D_MMM_Y, sms, "dd-MMM-yyyy")) != null) {
            return new DateExtraction(iso, true);
        }
        if ((iso = tryParseDate(DATE_D_MMM_Y, sms, "dd MMM yyyy")) != null) {
            return new DateExtraction(iso, true);
        }
        return new DateExtraction(new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(fallback), false);
    }

    private static String tryParseDate(Pattern pattern, String sms, String inputFormat) {
        Matcher matcher = pattern.matcher(sms);
        if (!matcher.find()) {
            return null;
        }
        String rawDate = matcher.group(1);
        if (rawDate == null) {
            return null;
        }
        SimpleDateFormat parser = new SimpleDateFormat(inputFormat, Locale.US);
        parser.setLenient(false);
        try {
            Date parsed = parser.parse(rawDate.trim());
            if (parsed != null) {
                return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(parsed);
            }
        } catch (ParseException ignored) {
            // Try next pattern
        }
        return null;
    }

    private static String buildDedupKey(Transaction t, boolean hasExplicitDate) {
        if (t.getReferenceId() != null && !t.getReferenceId().isEmpty()) {
            return "ref:" + t.getReferenceId().trim().toLowerCase(Locale.US);
        }
        String datePart = hasExplicitDate ? clean(t.getDate()) : "undated";
        return "txn:" + t.getFormattedAmount()
                + "|" + clean(t.getType())
                + "|" + clean(t.getStatus())
                + "|" + clean(t.getMerchant())
                + "|" + datePart
                + "|" + clean(t.getAccount());
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.US).replace("|", " ");
    }

    private static final class DateExtraction {
        final String isoDate;
        final boolean explicit;

        DateExtraction(String isoDate, boolean explicit) {
            this.isoDate = isoDate;
            this.explicit = explicit;
        }
    }
}
