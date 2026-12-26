package com.om.finsight;

import com.om.finsight.models.CategoryRule;
import com.om.finsight.models.Transaction;
import com.om.finsight.parser.SmsParser;
import com.om.finsight.validation.DuplicateChecker;
import com.om.finsight.validation.TransactionValidator;

import org.junit.Test;

import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class SmsParserTest {

    @Test
    public void parsesPromptUpiDebitedExample() {
        Transaction t = SmsParser.parseSMS("Rs. 500 debited from your account towards UPI payment.");
        assertNotNull(t);
        assertTrue(TransactionValidator.isValid(t));
        assertEquals(500.0, t.getAmount(), 0.001);
        assertEquals(Transaction.TYPE_EXPENSE, t.getType());
        assertEquals(Transaction.STATUS_SUCCESS, t.getStatus());
        assertEquals("UPI", t.getPaymentSource());
        assertEquals("UPI Payments", t.getCategory());
        assertEquals("UPI payment", t.getDescription());
    }

    @Test
    public void parsesZomatoUpiAndDateAndAccount() {
        Transaction t = SmsParser.parseSMS(
                "Your A/c XX1234 has been debited by Rs.250.00 on 06-12-2026 for UPI transaction to ZOMATO. Ref No 612345678901."
        );
        assertNotNull(t);
        assertTrue(TransactionValidator.isValid(t));
        assertEquals(250.0, t.getAmount(), 0.001);
        assertEquals(Transaction.TYPE_EXPENSE, t.getType());
        assertEquals(Transaction.STATUS_SUCCESS, t.getStatus());
        assertEquals("ZOMATO", t.getMerchant());
        assertEquals("1234", t.getAccount());
        assertEquals("2026-12-06", t.getDate());
        assertEquals("612345678901", t.getReferenceId());
    }

    @Test
    public void parsesAllStageAMessagesCorrectly() {
        Transaction t1 = SmsParser.parseSMS("Your A/c XX1234 has been debited by Rs.250.00 on 06-12-2026 for UPI transaction to ZOMATO.");
        Transaction t2 = SmsParser.parseSMS("Dear Customer, INR 1500.00 has been credited to your A/c XX5678 on 06-12-2026.");
        Transaction t3 = SmsParser.parseSMS("Rs.499.00 spent on your HDFC Bank Card ending 4321 at AMAZON on 06-12-2026.");
        Transaction t4 = SmsParser.parseSMS("Your account XX9876 is debited for INR 750.00 towards SWIGGY.");
        Transaction t5 = SmsParser.parseSMS("Your payment of Rs.500.00 to AMAZON was successful.");
        Transaction t6 = SmsParser.parseSMS("Your payment of Rs.300.00 to AMAZON has failed.");
        Transaction t7 = SmsParser.parseSMS("Your payment of Rs.700.00 to FLIPKART is pending.");
        Transaction t8 = SmsParser.parseSMS("Your payment of Rs.900.00 to SWIGGY has been reversed.");
        Transaction t9 = SmsParser.parseSMS("Congratulations! Get 20% cashback on your next purchase. Offer valid today.");

        assertTrue(TransactionValidator.isValid(t1));
        assertEquals("ZOMATO", t1.getMerchant());

        assertTrue(TransactionValidator.isValid(t2));
        assertEquals(Transaction.TYPE_INCOME, t2.getType());
        assertEquals(1500.0, t2.getAmount(), 0.001);

        assertTrue(TransactionValidator.isValid(t3));
        assertEquals("Debit Card", t3.getPaymentSource());
        assertEquals("AMAZON", t3.getMerchant());
        assertEquals("4321", t3.getAccount());

        assertTrue(TransactionValidator.isValid(t4));
        assertEquals("SWIGGY", t4.getMerchant());
        assertEquals("9876", t4.getAccount());

        assertEquals("AMAZON", t5.getMerchant());
        assertEquals(Transaction.STATUS_SUCCESS, t5.getStatus());

        assertEquals("AMAZON", t6.getMerchant());
        assertEquals(Transaction.STATUS_FAILED, t6.getStatus());

        assertEquals("FLIPKART", t7.getMerchant());
        assertEquals(Transaction.STATUS_PENDING, t7.getStatus());

        assertEquals("SWIGGY", t8.getMerchant());
        assertEquals(Transaction.STATUS_REVERSED, t8.getStatus());

        assertFalse(TransactionValidator.validate(t9).isValid());
    }

    @Test
    public void parsesBankCreditWithCommasRupeeSymbolAndMultipleDateFormats() {
        Transaction slashDate = SmsParser.parseSMS(
                "Dear Customer, ₹ 1,500.00 has been credited to your A/c XX5678 on 06/12/2026."
        );
        assertEquals(1500.0, slashDate.getAmount(), 0.001);
        assertEquals("2026-12-06", slashDate.getDate());

        Transaction isoDate = SmsParser.parseSMS(
                "INR 2,250.50 debited from A/c XX1122 on 2026-12-08 via UPI. UTR 432198765432"
        );
        assertEquals(2250.50, isoDate.getAmount(), 0.001);
        assertEquals("2026-12-08", isoDate.getDate());
        assertEquals("432198765432", isoDate.getReferenceId());

        Transaction monthNameDate = SmsParser.parseSMS(
                "Rs. 999 spent on Card ending 7788 at MYNTRA on 09-Dec-2026."
        );
        assertEquals("2026-12-09", monthNameDate.getDate());
        assertEquals("MYNTRA", monthNameDate.getMerchant());
    }

    @Test
    public void parsesAllIncomeAndExpenseCategories() {
        Transaction salary = SmsParser.parseSMS("INR 45,000.00 credited to your A/c XX1234 towards Salary.");
        assertEquals(Transaction.TYPE_INCOME, salary.getType());
        assertEquals("Salary", salary.getCategory());

        Transaction refund = SmsParser.parseSMS("Rs.450.00 refunded to your A/c XX1234 from AMAZON on 07-12-2026.");
        assertEquals(Transaction.TYPE_REFUND, refund.getType());
        assertEquals("Refund", refund.getCategory());

        Transaction received = SmsParser.parseSMS("Rs. 800.00 received in your A/c XX1234 via UPI from RAHUL.");
        assertEquals(Transaction.TYPE_INCOME, received.getType());
        assertEquals("Money Received", received.getCategory());
        assertEquals("RAHUL", received.getMerchant());

        Transaction atm = SmsParser.parseSMS("Rs. 2000 withdrawn from ATM using Card ending 4321.");
        assertEquals(Transaction.TYPE_EXPENSE, atm.getType());
        assertEquals("ATM Withdrawals", atm.getCategory());
        assertEquals("ATM", atm.getPaymentSource());

        Transaction bill = SmsParser.parseSMS("Rs. 1,450.00 paid towards Electricity Bill via IMPS.");
        assertEquals(Transaction.TYPE_EXPENSE, bill.getType());
        assertEquals("Bill Payments", bill.getCategory());
        assertEquals("Bank Transfer", bill.getPaymentSource());

        Transaction online = SmsParser.parseSMS("Rs. 1,299.00 deducted for your online order at FLIPKART.");
        assertEquals(Transaction.TYPE_EXPENSE, online.getType());
        assertEquals("Online Purchases", online.getCategory());
        assertEquals("FLIPKART", online.getMerchant());
    }

    @Test
    public void rejectsNullBlankZeroPromoLoanAndOtpMessages() {
        assertNull(SmsParser.parseSMS(null));
        assertNull(SmsParser.parseSMS("   "));

        assertFalse(TransactionValidator.validate(SmsParser.parseSMS("Hello there, how are you?")).isValid());
        assertFalse(TransactionValidator.validate(SmsParser.parseSMS("Rs. 0.00 debited from your account.")).isValid());
        assertFalse(TransactionValidator.validate(SmsParser.parseSMS("Your OTP for Rs. 500 transaction is 123456. Do not share.")).isValid());
        assertFalse(TransactionValidator.validate(SmsParser.parseSMS("Get a pre-approved personal loan of Rs. 500000! Apply now.")).isValid());
        assertFalse(TransactionValidator.validate(SmsParser.parseSMS("Congratulations! Get 20% cashback on your next purchase. Offer valid today.")).isValid());
    }

    @Test
    public void marksAmbiguousFinancialMessageForReview() {
        Transaction uncertain = SmsParser.parseSMS(
                "Alert: Rs. 1,200.00 update on your A/c XX1234 Ref 998877."
        );
        TransactionValidator.ValidationResult result = TransactionValidator.validate(uncertain);
        assertTrue(result.isValid());
        assertTrue(result.isNeedsReview());
        assertEquals(Transaction.STATUS_NEEDS_REVIEW, uncertain.getStatus());
        assertEquals("998877", uncertain.getReferenceId());
        assertFalse(TransactionValidator.affectsFinancialTotals(uncertain));
    }

    @Test
    public void undatedDuplicateSmsProducesIdenticalDedupKeyAcrossDays() {
        Date day1 = new Date(1700000000000L);
        Date day2 = new Date(1700086400000L);
        String sms = "Your payment of Rs.500.00 to AMAZON was successful.";

        Transaction first = SmsParser.parseSMS(sms, day1);
        Transaction second = SmsParser.parseSMS(sms, day2);

        assertEquals(DuplicateChecker.generateKey(first), DuplicateChecker.generateKey(second));
    }

    @Test
    public void extractsFiveDigitAccountNumbersCorrectly() {
        Transaction t1 = SmsParser.parseSMS("Rs. 650 debited from A/c *56789 towards UPI payment.");
        Transaction t2 = SmsParser.parseSMS("INR 1200 credited to Account ending in 98765.");

        assertEquals("56789", t1.getAccount());
        assertEquals("98765", t2.getAccount());
    }

    @Test
    public void groupsQuickCommerceMedicalFoodAndUnknownMerchants() {
        Transaction zepto = SmsParser.parseSMS("Rs. 240 paid to ZEPTO via UPI.");
        Transaction blinkit = SmsParser.parseSMS("Rs. 380 debited for UPI payment to BLINKIT.");
        Transaction apollo = SmsParser.parseSMS("Rs. 620 paid to APOLLO PHARMACY via UPI.");
        Transaction zomato = SmsParser.parseSMS("Rs. 310 paid to ZOMATO via UPI.");
        Transaction amazon = SmsParser.parseSMS("Rs. 999 spent on Card ending 4321 at AMAZON.");
        Transaction unknownFriend = SmsParser.parseSMS("Rs. 500 paid to RAHUL via UPI.");
        Transaction receivedFriend = SmsParser.parseSMS("RAHUL sent you Rs. 300 via UPI.");

        assertEquals("Quick Commerce", zepto.getCategory());
        assertEquals("Quick Commerce", blinkit.getCategory());
        assertEquals("Medical & Health", apollo.getCategory());
        assertEquals("Food & Dining", zomato.getCategory());
        assertEquals("Online Purchases", amazon.getCategory());
        assertEquals("Uncategorized", unknownFriend.getCategory());
        assertEquals("RAHUL", unknownFriend.getMerchant());
        assertEquals(Transaction.TYPE_INCOME, receivedFriend.getType());
        assertEquals("RAHUL", receivedFriend.getMerchant());
    }

    @Test
    public void appliesCustomCategoriesAndLearnedMerchantRules() {
        CategoryRule gymRule = new CategoryRule("Gym", Transaction.TYPE_EXPENSE, "cult, fitness");
        Transaction gym = SmsParser.parseSMS(
                "Rs. 1500 paid to CULT FIT via UPI.",
                new Date(),
                Collections.singletonList(gymRule),
                null
        );
        assertEquals("Gym", gym.getCategory());

        Map<String, String> learned = new HashMap<>();
        learned.put("rahul", "Friends & People");
        Transaction friend = SmsParser.parseSMS(
                "Rs. 400 paid to RAHUL via UPI.",
                new Date(),
                null,
                learned
        );
        assertEquals("Friends & People", friend.getCategory());
    }
}
