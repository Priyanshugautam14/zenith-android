package com.example

import com.example.data.sms.BankSenders
import com.example.data.sms.CategorySuggester
import com.example.data.sms.PendingActions
import com.example.data.sms.SmsKeys
import org.junit.Assert.*
import org.junit.Test

class SmsAutoDetectTest {

    @Test fun onlyHdfcAndIciciSenderIdsPassTheGate() {
        listOf("AD-HDFCBK-S", "VM-HDFCBK-T", "JM-HDFCBN-P", "AD-ICICIT", "VM-ICICIT-S", "CP-ICICIS", "HDFCBK", "ICICIB").forEach {
            assertTrue("$it should pass", BankSenders.matches(it))
        }
    }

    @Test fun everyoneElseIsBlocked() {
        listOf("+919876543210", "9876543210", "AX-SBIINB-S", "VM-AMAZON", "MOM", "AD-HDFCBK-S; DROP", "http://hdfc.example.com", "", "  ").forEach {
            assertFalse("$it should be blocked", BankSenders.matches(it))
        }
        assertFalse(BankSenders.matches(null))
    }

    @Test fun referenceMakesTheKeyExactAndIgnoresResendTiming() {
        val a = SmsKeys.dedupeKey("AD-HDFCBK-S", "body one", 1000L, "HDFC", "600000000001")
        val b = SmsKeys.dedupeKey("VM-HDFCBK-T", "different body", 9999L, "HDFC", "600000000001")
        assertEquals(a, b)
    }

    @Test fun withoutReferenceTheMessageItselfIsTheKey() {
        val a = SmsKeys.dedupeKey("AD-ICICIT-S", "INR 100 spent", 1000L, "ICICI", null)
        assertEquals(a, SmsKeys.dedupeKey("AD-ICICIT-S", "INR 100 spent", 1000L, "ICICI", null))
        // same shop, same amount, bought again later = a different transaction
        assertNotEquals(a, SmsKeys.dedupeKey("AD-ICICIT-S", "INR 100 spent", 2000L, "ICICI", null))
    }

    @Test fun smsTimeIsShownInIndianTime() {
        // 2026-01-15 08:00 UTC = 13:30 IST
        val ts = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply { clear(); set(2026, 0, 15, 8, 0) }.timeInMillis
        assertEquals("13:30", SmsKeys.istTime(ts))
    }

    @Test fun keywordCategories() {
        assertEquals("Food", CategorySuggester.keywordCategory("ZEPTO MARKETPLA"))
        assertEquals("Traveling Costs", CategorySuggester.keywordCategory("Rapido"))
        assertNull(CategorySuggester.keywordCategory("RELIANCE RETAIL"))
    }

    @Test fun monthAndYearFromDate() {
        assertEquals("November" to 2026, PendingActions.monthAndYear("2026-11-01"))
        assertEquals("December" to 2025, PendingActions.monthAndYear("2025-12-31"))
    }

    @Test fun amountLabels() {
        assertEquals("₹450", PendingActions.amountLabel(450.0))
        assertEquals("₹1,299.50", PendingActions.amountLabel(1299.5))
    }
}
