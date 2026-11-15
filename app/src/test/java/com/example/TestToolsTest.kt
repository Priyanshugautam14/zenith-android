package com.example

import com.example.data.LocalParserEngine
import com.example.data.ParserResult
import com.example.data.TestTools
import com.example.data.sms.BankSenders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tester's pretend messages must be read exactly like the real ones they imitate. */
class TestToolsTest {
    private val now = 1_794_750_000_000L

    private fun parse(kind: TestTools.Kind, merchant: String = "Swiggy"): ParserResult {
        val (sender, body) = TestTools.message(kind, 1.0, merchant, now)
        assertTrue("sender $sender must pass the bank filter", BankSenders.matches(sender))
        assertTrue(sender.startsWith(TestTools.SENDER_PREFIX))
        return LocalParserEngine.parseMessage(body, sender, now)
    }
    private fun ok(kind: TestTools.Kind, merchant: String = "Swiggy") = (parse(kind, merchant) as ParserResult.Success).transaction

    @Test fun spend() { val t = ok(TestTools.Kind.SPEND); assertEquals("Expense", t.type); assertEquals(1.0, t.amount, 0.001); assertEquals("Swiggy", t.merchant); assertEquals("Bank", t.account) }
    @Test fun cardSpend() { val t = ok(TestTools.Kind.CARD_SPEND, "Croma"); assertEquals("Expense", t.type); assertEquals(1.0, t.amount, 0.001); assertEquals("Credit Card", t.account) }
    @Test fun received() { val t = ok(TestTools.Kind.RECEIVED, "Amit Kumar"); assertEquals("Income", t.type); assertEquals(1.0, t.amount, 0.001) }
    @Test fun cardBill() { val t = ok(TestTools.Kind.CARD_BILL); assertEquals("CardPayment", t.type); assertEquals(1.0, t.amount, 0.001) }
    @Test fun unreadableIsKeptNotIgnored() { val r = parse(TestTools.Kind.UNREADABLE) as ParserResult.Failure; assertFalse(r.ignored) }
}
