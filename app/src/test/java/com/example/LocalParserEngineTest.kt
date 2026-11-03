package com.example

import com.example.data.Confidence
import com.example.data.LocalParserEngine
import com.example.data.ParsedTransaction
import com.example.data.ParserConfig
import com.example.data.ParserResult
import org.junit.Assert.*
import org.junit.Test

/**
 * Messages below are masked copies of real HDFC / ICICI formats
 * (account digits, names, references and amounts are replaced).
 */
class LocalParserEngineTest {
    private fun ok(msg: String, sender: String? = null, cfg: ParserConfig = ParserConfig()): ParsedTransaction =
        (LocalParserEngine.parseMessage(msg, sender, null, cfg) as ParserResult.Success).transaction

    private fun ignored(msg: String, sender: String? = null, cfg: ParserConfig = ParserConfig()) {
        val r = LocalParserEngine.parseMessage(msg, sender, null, cfg)
        assertTrue("expected ignored but got $r", r is ParserResult.Failure && r.ignored)
    }

    // ---------- original behaviour ----------
    @Test fun upiSentExpense() {
        val t = ok("Sent Rs.250.50 From HDFC Bank A/C *1234 To Swiggy On 12/05/24 Ref 123456")
        assertEquals("Expense", t.type); assertEquals(250.50, t.amount, 0.001)
        assertEquals("Swiggy", t.merchant); assertEquals("2024-05-12", t.date); assertEquals("Bank", t.account)
    }
    @Test fun creditedIncome() {
        val t = ok("INR 45,000.00 credited to your a/c from ACME CORP.")
        assertEquals("Income", t.type); assertEquals(45000.0, t.amount, 0.001)
        assertEquals("ACME CORP", t.merchant)
    }
    @Test fun hrsIsNotAmount() {
        assertEquals(120.0, ok("Worked 5 Hrs 3 then paid Rs 120 to Cafe").amount, 0.001)
    }
    @Test fun cashbackIsNotCashAccount() {
        assertEquals("Bank", ok("Rs 100 debited, cashback of Rs 5 credited to Shop").account)
    }
    @Test fun autoWordDoesNotBreakMerchant() {
        assertEquals("Auto Stand", ok("Rs 80 paid to Auto Stand On 01-05-2024").merchant)
    }
    @Test fun billReminderIgnored() {
        ignored("Your statement is ready. Minimum of Rs 500 due by 5th")
    }

    // ---------- HDFC formats ----------
    @Test fun hdfcUpiSent() {
        val t = ok("Sent Rs.450.00 From HDFC Bank A/C *1234 To Swiggy On 12/05/26 Ref 600000000001 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808", "VM-HDFCBK-S")
        assertEquals("Expense", t.type); assertEquals(450.0, t.amount, 0.001); assertEquals("Swiggy", t.merchant)
        assertEquals("2026-05-12", t.date); assertEquals("HDFC", t.bank); assertEquals("1234", t.accountLast4)
        assertEquals("600000000001", t.reference); assertEquals(Confidence.HIGH, t.confidence)
    }
    @Test fun hdfcUpiMandateDebit() {
        val t = ok("UPI Mandate: Sent Rs.1600.00 from HDFC Bank A/c 1234 To Indian Clearing Corpor 01/11/26 Ref 600000000002 Not You? Call 18002586161")
        assertEquals("Expense", t.type); assertEquals("Indian Clearing Corpor", t.merchant); assertEquals("2026-11-01", t.date)
    }
    @Test fun hdfcCreditAlert() {
        val t = ok("Credit Alert! Rs.890.00 credited to HDFC Bank A/c XX1234 on 28-10-26 from VPA *ab12@okicici (UPI 600000000003)")
        assertEquals("Income", t.type); assertEquals(890.0, t.amount, 0.001)
        assertEquals("ab12@okicici", t.merchant); assertEquals("2026-10-28", t.date)
    }
    @Test fun hdfcAccountToAccountIsExpenseUnlessOwn() {
        val msg = "HDFC Bank:Rs. 20000.00 debited from a/c *1234 on 24/10/26 to a/c **5678 (UPI Ref No. 600000000004). Not you? Call on 18002586161 to report"
        assertEquals("A/c 5678", ok(msg).merchant)
        ignored(msg, cfg = ParserConfig(ownAccountSuffixes = listOf("5678")))
    }
    @Test fun hdfcAtmWithdrawal() {
        val t = ok("UPI ATM Withdrawal:Rs.4000. From:HDFC Bank A/c 1234 At:SBI ATM CASH ATM UPI RRN:600000000005 on 31/08/26 Not you? Call 18002586161")
        assertEquals(4000.0, t.amount, 0.001); assertEquals("ATM withdrawal", t.merchant); assertEquals("2026-08-31", t.date)
    }
    @Test fun hdfcDebitCardSpent() {
        val t = ok("Spent Rs.3165.1 From HDFC Bank Card x4321 At CROMA On 2026-03-30:21:34:08 Bal Rs.62000.94 Not You? Call 18002586161")
        assertEquals(3165.1, t.amount, 0.001); assertEquals("CROMA", t.merchant); assertEquals("2026-03-30", t.date)
    }
    @Test fun hdfcSalaryDeposit() {
        val t = ok("Update! INR 37,000.00 deposited in HDFC Bank A/c XX1234 on 28-NOV-25 for A2AINT01- GREAT EMPLOYERS PRIVATE LIMITED- Salary- Salarypayment.Avl bal INR 66,000.42. Cheque deposits in A/C are subject to clearing")
        assertEquals("Income", t.type); assertEquals(37000.0, t.amount, 0.001)
        assertEquals("GREAT EMPLOYERS PRIVATE LIMITED", t.merchant); assertEquals("2025-11-28", t.date)
    }

    // ---------- ICICI formats ----------
    @Test fun iciciAccountDebitUpi() {
        val t = ok("ICICI Bank Acct XX123 debited for Rs 250.00 on 05-Oct-25; RAVI credited. UPI:500000000001. Call 18002662 for dispute. SMS BLOCK 123 to 9215676766", "AD-ICICIT")
        assertEquals("Expense", t.type); assertEquals(250.0, t.amount, 0.001); assertEquals("RAVI", t.merchant)
        assertEquals("2025-10-05", t.date); assertEquals("ICICI", t.bank); assertEquals("500000000001", t.reference)
    }
    @Test fun iciciAccountCredited() {
        val t = ok("Dear Customer, Acct XX123 is credited with Rs 5,000.00 on 05-Apr-26 from AMIT KUMAR. UPI:500000000002-ICICI Bank.")
        assertEquals("Income", t.type); assertEquals(5000.0, t.amount, 0.001); assertEquals("AMIT KUMAR", t.merchant)
    }
    @Test fun iciciNeftCredit() {
        val t = ok("ICICI Bank Account XX123 credited:Rs. 30,601.00 on 31-Oct-24. Info NEFT-N000000000000001-COLLEG. Available Balance is Rs. 1,36,471.30.")
        assertEquals("Income", t.type); assertEquals(30601.0, t.amount, 0.001); assertEquals("COLLEG", t.merchant)
    }
    @Test fun iciciCardSpent() {
        val t = ok("INR 1,299.00 spent using ICICI Bank Card XX4321 on 02-Mar-26 on RELIANCE RETAIL. Avl Limit: INR 9,000.00. If not you, call 18002662/SMS BLOCK 4321 to 9215676766")
        assertEquals("Expense", t.type); assertEquals(1299.0, t.amount, 0.001); assertEquals("RELIANCE RETAIL", t.merchant)
        assertEquals("Credit Card", t.account); assertEquals("4321", t.accountLast4)
    }
    @Test fun iciciCardSpentOldFormat() {
        val t = ok("INR 666.00 spent on ICICI Bank Card XX4321 on 28-Jun-24 at JIO PLATFORMS L. Avl Lmt: INR 1,424.55. To dispute,call 18002662/SMS BLOCK 4321 to 9215676766")
        assertEquals("JIO PLATFORMS L", t.merchant); assertEquals("Credit Card", t.account); assertEquals(666.0, t.amount, 0.001)
    }
    @Test fun iciciStandingInstructionPayment() {
        val t = ok("We have successfully processed payment of INR 99.00 to Merchant Google Play, as per Standing Instruction AbCdEfGhIj on 26/10/2026 for ICICI Bank Credit Card 4321. To manage your Standing Instructions, visit www.icici.bank.in")
        assertEquals("Expense", t.type); assertEquals("Google Play", t.merchant); assertEquals("2026-10-26", t.date)
    }
    @Test fun iciciStandingInstructionPaymentVariant() {
        val t = ok("Dear Customer, we have successfully processed the payment of INR 149.00 for HOTSTAR, as per the Standing Instruction X680dRQdlG, on 29/05/2024 for your ICICI Bank Credit Card 4321. To manage your Standing Instructions, visit www.icici.bank.in")
        assertEquals("HOTSTAR", t.merchant); assertEquals(149.0, t.amount, 0.001)
    }
    @Test fun iciciCardRefundIsIncome() {
        val t = ok("GOOGLE PLAY refund of Rs 2.00 credited to ICICI Bank Credit Card XX4321 on 02-AUG-26. Revised total due Rs 0, minimum due Rs .00")
        assertEquals("Income", t.type); assertEquals(2.0, t.amount, 0.001); assertEquals("GOOGLE PLAY refund", t.merchant)
    }
    @Test fun iciciCardReversalIsIncome() {
        val t = ok("Dear Customer, your transaction of INR 2,172.00 on ICICI Bank Credit Card XX4321 at MYNTRA dated 21-Dec-25 at 19:58:36 PM has been reversed. Available Credit limit is INR 7,371.18.")
        assertEquals("Income", t.type); assertEquals("MYNTRA reversal", t.merchant); assertEquals("2025-12-21", t.date)
    }
    @Test fun iciciAtmWithdrawalIsBankNotCash() {
        val t = ok("ICICI Bank Acc XX123 debited Rs. 1,000.00 on 16-Mar-26 NFS*CASH WDL*. Avb Bal Rs. 39,732.04. To dispute Call 18002662 or SMS BLOCK 123 to 9215676766 .")
        assertEquals("ATM withdrawal", t.merchant); assertEquals("Bank", t.account)
    }
    @Test fun iciciAutopayFromAccount() {
        val t = ok("Your account has been successfully debited with Rs 199.00 on 03-Oct-24 towards Disney Hotstar for Autopay AutoPay, RRN 400000000001-ICICI Bank.")
        assertEquals("Disney Hotstar", t.merchant); assertEquals("2024-10-03", t.date)
    }
    @Test fun iciciAccountToAccount() {
        val msg = "ICICI Bank Acct XXX123 debited with INR 10000.00 on 05-Apr-26. Acct XXX901 credited.UPI:600000000006.Call 18002662 for dispute or SMS BLOCK 123 to 9215676766."
        assertEquals("A/c 901", ok(msg).merchant)
        ignored(msg, cfg = ParserConfig(ownAccountSuffixes = listOf("901")))
    }
    @Test fun iciciEazypay() {
        val t = ok("Dear Sir/Madam, you have made a payment of Rs. 1000.00 to SOME BOARD vide ICICI Bank eazypay reference ID 260000000001.")
        assertEquals("SOME BOARD", t.merchant); assertEquals(1000.0, t.amount, 0.001)
    }

    // ---------- self-transfers are hidden ----------
    @Test fun selfTransfersHidden() {
        ignored("Sent Rs.5000.00 From HDFC Bank A/C *1234 To PRIYANSHU GAUTAM On 12/05/26 Ref 600000000007 Not You? Call 18002586161")
        ignored("Dear Customer, Acct XX123 is credited with Rs 5,000.00 on 05-Apr-26 from PRIYANSHU GAUTA. UPI:500000000003-ICICI Bank.")
        ignored("ICICI Bank Acct XX123 debited for Rs 100.00 on 05-Oct-25; PRIYANSHU GAUTA credited. UPI:500000000004. Call 18002662 for dispute.")
    }
    @Test fun otherPeopleWithSimilarNamesAreNotHidden() {
        assertEquals("ANU GAUTAM", ok("Sent Rs.100.00 From HDFC Bank A/C *1234 To ANU GAUTAM On 12/05/26 Ref 600000000008 Not You? Call 18002586161").merchant)
    }

    // ---------- things that must NOT be logged ----------
    @Test fun otpIgnored() { ignored("123456 is your OTP for payment of Rs 500 at SHOP. Do not share it with anyone.") }
    @Test fun promoSenderIgnored() { ignored("Get Rs.5000 Amazon voucher with Lifetime FREE HDFC Bank Credit Card https://x.hdfc.bank.in", "JM-HDFCBN-P") }
    @Test fun promoTextIgnoredEvenWithoutSender() { ignored("Get pre-approved Personal Loan of Rs 500000 on your ICICI Bank Credit Card. Click icici.co/abc") }
    @Test fun cardStatementIgnored() {
        ignored("ICICI Bank Credit Card XX4321 Statement is sent to ab***@gmail.com. Total of Rs 14,688.16 or minimum of Rs 740.00 is due by 07-NOV-26.")
    }
    @Test fun cardDueReminderIgnoredButRefundWithDueTextKept() {
        ignored("Pay Total Due of Rs 11,331.08 or Minimum Due Rs 469.25 by 07-Feb-26 for ICICI Bank Credit Card XX4321. Delayed/No payments are reported to Credit Bureaus.")
        ignored("Total Due INR 4533.72 & Min Due INR 230 to be paid by 07-Nov-24 on ICICI Bank Credit Card XX4321.")
        assertEquals("Income", ok("GOOGLE PLAY refund of Rs 2.00 credited to ICICI Bank Credit Card XX4321 on 02-AUG-26. Revised total due Rs 0, minimum due Rs .00").type)
    }
    @Test fun upcomingDebitReminderIgnored() {
        ignored("E-Mandate! Rs.1600.00 will be deducted on 01/11/26, 00:00:00 For Indian Clearing Corporation Ltd mandate UMN abc@okhdfcbank Maintain Balance -HDFC Bank")
        ignored("Payment of INR 99.00 towards Merchant Google Play to be debited from ICICI Bank Credit Card 4321, as per Standing Instruction X, is due by 01/11/2026.")
    }
    @Test fun declinedIgnored() {
        ignored("Your transaction of INR 426.00 on ICICI Bank Credit Card XX4321 is declined due to insufficient limit. Limit available: INR 420.86.")
    }
    @Test fun cardBillPaymentDetected() {
        val t = ok("Dear Customer, Payment of INR 36,922.53 has been received on your ICICI Bank Credit Card Account 4xxx1009 on 01-NOV-26.Thank you.")
        assertEquals("CardPayment", t.type); assertEquals(36922.53, t.amount, 0.001)
        assertEquals("2026-11-01", t.date); assertEquals("ICICI", t.bank); assertEquals("1009", t.accountLast4)
    }
    @Test fun hdfcCardBillPaymentDetected() {
        val t = ok("Payment of Rs. 5000.00 has been received on your HDFC Bank Credit Card ending 4321 on 05-Nov-2026.")
        assertEquals("CardPayment", t.type); assertEquals(5000.0, t.amount, 0.001); assertEquals("HDFC", t.bank); assertEquals("4321", t.accountLast4)
    }
    @Test fun cardRefundIsNotAPayment() {
        assertEquals("Income", ok("Dear Customer, GOOGLE PLAY refund of Rs 2.00 credited to ICICI Bank Credit Card XX1009 on 02-AUG-26.").type)
    }
    @Test fun mandateAndSettingsNoticesIgnored() {
        ignored("Update: Rs. 12.00 UPI mandate to SomeShop has been cancelled from HDFC Bank A/c x1234. UMN: abc@okhdfcb")
        ignored("Mandate Set Rs.10.00 For SomeShop From HDFC Bank A/c x1234 UMN: abc@ok Not you? Call 18002586161")
        ignored("Dear Customer, we have activated Standing Instructions on your ICICI Bank Credit Card XX4321. Merchant: SHOP, Maximum Amount: Rs 5000, Frequency: as_presented")
        ignored("Dear Customer, we have changed the spend limit on your ICICI Bank Credit Card 4035X4321 from INR 12500 to INR 15000 on 2025-09-16.")
        ignored("Post your authentication, Standing Instruction Y6lESfnvLQ for Merchant Amazon on ICICI Bank Credit Card 4321 has been paused. Maximum Amount: INR 399.00")
        ignored("Dear Customer, your transaction of Rs 23,762.00 using ICICI Bank Credit Card XX4321 has been converted into EMI on 18-10-25.")
    }
    @Test fun messageWithoutAmountIgnored() { ignored("Login Alert! Thank you for using HDFC Bank online banking. Not you? Call 18002586161") }
    @Test fun linkOnlyUnknownFormatIgnored() { ignored("Update: Rs 5000 limit enabled for you. Check details: https://1.hdfc.bank.in/HDFCBK/s/abc debited") }

    // ---------- generic fallback robustness ----------
    @Test fun balanceBeforeAmountIsNotTheAmount() {
        val t = ok("Avl Bal Rs 12,000. Rs 200 debited at CAFE on 01-05-2026")
        assertEquals(200.0, t.amount, 0.001); assertEquals("Expense", t.type)
    }
    @Test fun unknownFormatIsNotHighConfidence() {
        val t = ok("Rs 300 paid to Corner Shop")
        assertNotEquals(Confidence.HIGH, t.confidence)
    }
    @Test fun invalidDatesAreRejected() {
        assertNull(LocalParserEngine.toIsoDate("31/02/26"))
        assertEquals("2026-02-28", LocalParserEngine.toIsoDate("28/02/26"))
        assertEquals("2025-11-28", LocalParserEngine.toIsoDate("28-NOV-25"))
        assertEquals("2026-03-30", LocalParserEngine.toIsoDate("2026-03-30:21:34:08"))
    }
    @Test fun messageTimestampUsedWhenDateMissing() {
        val millis = java.util.GregorianCalendar(2026, 0, 15, 12, 0).timeInMillis
        val r = LocalParserEngine.parseMessage("Rs 300 paid to Corner Shop", null, millis) as ParserResult.Success
        assertEquals("2026-01-15", r.transaction.date)
    }
}
