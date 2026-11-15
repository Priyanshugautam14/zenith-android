package com.example

import com.example.data.*
import com.example.data.model.ExpenseEntry
import com.example.data.model.InvHolding
import com.example.data.model.InvSip
import com.example.data.model.InvTxn
import org.junit.Assert.*
import org.junit.Test

class InvestLogicTest {
    private val fund = InvHolding(name = "Parag Parikh Flexi Cap", kind = "mf", code = "122639", price = 100.0, prevPrice = 99.0, priceDate = "2026-11-13", syncId = "h1")
    private fun buy(date: String, amount: Double, units: Double, sip: String = "", link: String = "") =
        InvTxn(holdingId = "h1", date = date, amount = amount, units = units, kind = "buy", sipId = sip, linkId = link)

    @Test fun valueGainAndTodayComeFromUnitsAndPrice() {
        val s = holdingStats(fund, listOf(buy("2026-09-05", 5000.0, 60.0), buy("2026-10-05", 5000.0, 40.0)))
        assertEquals(100.0, s.units, 1e-9)
        assertEquals(10000.0, s.invested, 1e-9)
        assertEquals(100.0, s.avg, 1e-9)
        assertEquals(10000.0, s.value, 1e-9)
        assertEquals(0.0, s.gain, 1e-9)
        assertEquals(100.0, s.dayChange, 1e-9)   // 100 units x (100 - 99)
    }

    @Test fun editingUnitsChangesValueButNotInvested() {
        val before = holdingStats(fund, listOf(buy("2026-10-05", 5000.0, 50.0)))
        val after = holdingStats(fund, listOf(buy("2026-10-05", 5000.0, 52.5)))
        assertEquals(before.invested, after.invested, 1e-9)
        assertEquals(5000.0, before.value, 1e-9)
        assertEquals(5250.0, after.value, 1e-9)
        assertEquals(250.0, after.gain, 1e-9)
    }

    @Test fun aSaleTakesItsCostOutAndBooksTheRest() {
        val txns = listOf(buy("2026-01-05", 8000.0, 100.0), InvTxn(holdingId = "h1", date = "2026-11-10", amount = 5000.0, units = 50.0, kind = "sell"))
        val s = holdingStats(fund, txns)
        assertEquals(50.0, s.units, 1e-9)
        assertEquals(4000.0, s.invested, 1e-9)    // half the cost left
        assertEquals(1000.0, s.realised, 1e-9)    // 5,000 received - 4,000 cost
        assertEquals(1000.0, s.gain, 1e-9)        // 50 x 100 - 4,000
    }

    @Test fun salesUseTheOldestUnitsFirstLikeABrokerStatement() {
        // Bought 10 units at 100, then 10 at 200, then sold 10 for 1,800: the 100-rupee units are the ones sold.
        val txns = listOf(buy("2026-01-05", 1000.0, 10.0), buy("2026-02-05", 2000.0, 10.0), InvTxn(holdingId = "h1", date = "2026-03-01", amount = 1800.0, units = 10.0, kind = "sell"))
        val s = holdingStats(fund, txns)
        assertEquals(10.0, s.units, 1e-9)
        assertEquals(2000.0, s.invested, 1e-9)    // the dearer lot is what is left (average cost would say 1,500)
        assertEquals(800.0, s.realised, 1e-9)     // 1,800 received - 1,000 cost
        assertEquals(200.0, s.avg, 1e-9)
        assertEquals(2000.0 * 0.5, fifoBasis(txns, 5.0), 1e-9)
    }

    @Test fun holdingWithoutAPriceIsValuedAtCost() {
        val s = holdingStats(fund.copy(price = 0.0, prevPrice = 0.0), listOf(buy("2026-10-05", 5000.0, 50.0)))
        assertEquals(5000.0, s.value, 1e-9)
        assertEquals(0.0, s.gain, 1e-9)
    }

    @Test fun xirrOfDoublingInAYearIsAHundredPercent() {
        val r = xirr(listOf("2025-11-15" to -1000.0, "2026-11-15" to 2000.0))!!
        assertEquals(100.0, r, 0.5)
        assertNull(xirr(listOf("2026-11-01" to -1000.0, "2026-11-15" to 1010.0)))   // under a month
    }

    @Test fun sipStatusFollowsTheMonth() {
        val sip = InvSip(holdingId = "h1", amount = 5000.0, day = 10, createdAt = "2026-01-01", syncId = "s1")
        assertEquals(SipState.UPCOMING, sipStatus(sip, emptyList(), "2026-11-08").state)
        assertEquals(SipState.DUE_TODAY, sipStatus(sip, emptyList(), "2026-11-10").state)
        assertEquals(SipState.WAITING, sipStatus(sip, emptyList(), "2026-11-13").state)
        val late = sipStatus(sip, emptyList(), "2026-11-15")
        assertEquals(SipState.NOT_SEEN, late.state); assertEquals(5, late.daysLate)
        assertEquals(SipState.RECORDED, sipStatus(sip, listOf(buy("2026-11-11", 5000.0, 50.0, sip = "s1")), "2026-11-15").state)
        assertEquals(SipState.SKIPPED, sipStatus(sip.copy(skipMonth = "2026-11"), emptyList(), "2026-11-15").state)
        // Set up after this month's date: it starts next month instead of showing as missed.
        val fresh = sipStatus(sip.copy(createdAt = "2026-11-14"), emptyList(), "2026-11-15")
        assertEquals(SipState.UPCOMING, fresh.state); assertEquals("2026-12-10", fresh.due)
        assertEquals("2026-02-28", sipDate(31, "2026-02"))
    }

    @Test fun investmentExpensesAreMatchedOnceAndToTheRightSip() {
        fun exp(id: String, date: String, amount: Double, cat: String = "Investment") =
            ExpenseEntry(date = date, month = "November", year = 2026, time = "09:00", category = cat, amount = amount, description = "SIP", source = "Bank", syncId = id)
        val all = listOf(exp("a", "2026-11-05", 5000.0), exp("b", "2026-11-06", 5000.0, "Food"), exp("c", "2026-11-10", 3000.0), exp("d", "2026-10-05", 5000.0))
        val open = unmatchedInvestExpenses(all, listOf(buy("2026-10-05", 5000.0, 50.0, link = "d")), setOf("c"))
        assertEquals(listOf("a"), open.map { it.syncId })
        val sip = InvSip(holdingId = "h1", amount = 5000.0, day = 5, syncId = "s1")
        assertEquals("a", expenseForSip(sip, "2026-11-05", open)?.syncId)
        assertNull(expenseForSip(sip.copy(amount = 2500.0), "2026-11-05", open))
    }

    @Test fun priceForADateUsesThatDayOrTheNextPublishedOne() {
        val h = listOf("2026-11-04" to 90.0, "2026-11-06" to 92.0, "2026-11-09" to 93.0)
        assertEquals(92.0, priceOn(h, "2026-11-05")!!, 1e-9)
        assertEquals(92.0, priceOn(h, "2026-11-06")!!, 1e-9)
        assertEquals(93.0, priceOn(h, "2026-11-15")!!, 1e-9)
        assertTrue(looksLikeSip("ACH D- INDIAN CLEARING CORP", "Parag Parikh Flexi Cap"))
        assertFalse(looksLikeSip("UPI to Ramesh Kumar", "Parag Parikh Flexi Cap"))
    }
}
