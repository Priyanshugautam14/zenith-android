package com.example.data

import com.example.data.model.ExpenseEntry
import com.example.data.model.InvHolding
import com.example.data.model.InvSip
import com.example.data.model.InvTxn
import java.util.Calendar
import java.util.Locale

// Investments: the sums behind the Portfolio, holding and SIP screens. Pure functions, no Android.

const val INVEST_CATEGORY = "Investment"
const val INVEST_INCOME = "Investment returns"

/** One holding with everything worked out from its purchases and sales (average-cost method). */
data class HoldingStats(
    val h: InvHolding, val txns: List<InvTxn>,
    val units: Double, val invested: Double, val avg: Double, val price: Double,
    val value: Double, val gain: Double, val gainPct: Double,
    val dayChange: Double, val dayPct: Double, val realised: Double
)

fun holdingStats(h: InvHolding, all: List<InvTxn>): HoldingStats {
    val txns = all.filter { it.holdingId == h.syncId }.sortedWith(compareBy({ it.date }, { it.id }))
    var units = 0.0; var cost = 0.0; var realised = 0.0
    for (t in txns) {
        if (t.kind == "sell") {
            val sold = t.units.coerceAtMost(units)
            val basis = if (units > 0) cost * (sold / units) else 0.0
            realised += t.amount - basis
            units -= sold; cost -= basis
        } else { units += t.units; cost += t.amount }
    }
    if (units < 1e-6) { units = 0.0; cost = 0.0 }
    val avg = if (units > 0) cost / units else 0.0
    // No live price yet: value the holding at what was paid, so it shows no gain rather than a loss of everything.
    val price = if (h.price > 0) h.price else avg
    val value = units * price
    val gain = value - cost
    val day = if (h.price > 0 && h.prevPrice > 0) units * (h.price - h.prevPrice) else 0.0
    return HoldingStats(
        h, txns, units, cost, avg, price, value, gain, if (cost > 0) gain / cost * 100 else 0.0,
        day, if (h.prevPrice > 0 && h.price > 0) (h.price - h.prevPrice) / h.prevPrice * 100 else 0.0, realised
    )
}

data class Portfolio(
    val items: List<HoldingStats>, val invested: Double, val value: Double, val gain: Double, val gainPct: Double,
    val dayChange: Double, val mfValue: Double, val stockValue: Double, val realised: Double
)

fun portfolio(holdings: List<InvHolding>, txns: List<InvTxn>): Portfolio {
    val items = holdings.map { holdingStats(it, txns) }.sortedByDescending { it.value }
    val invested = items.sumOf { it.invested }; val value = items.sumOf { it.value }
    return Portfolio(
        items, invested, value, value - invested, if (invested > 0) (value - invested) / invested * 100 else 0.0,
        items.sumOf { it.dayChange }, items.filter { it.h.kind == "mf" }.sumOf { it.value }, items.filter { it.h.kind != "mf" }.sumOf { it.value },
        items.sumOf { it.realised }
    )
}

/** Money put in so far, date by date (purchases add, sales take the amount back out). Used for the small chart. */
fun investedSeries(txns: List<InvTxn>): List<Double> {
    var run = 0.0
    return txns.sortedWith(compareBy({ it.date }, { it.id })).map { run += if (it.kind == "sell") -it.amount else it.amount; run.coerceAtLeast(0.0) }
}

/**
 * Yearly return (XIRR) in percent for dated cash flows: money out is negative, money in (and today's value) positive.
 * null when it cannot be worked out (too little history, or no sign change).
 */
fun xirr(flows: List<Pair<String, Double>>): Double? {
    if (flows.size < 2 || flows.none { it.second > 0 } || flows.none { it.second < 0 }) return null
    val t0 = flows.minOf { it.first }
    val pts = flows.map { daysBetween(t0, it.first) / 365.0 to it.second }
    if (pts.maxOf { it.first } < 30 / 365.0) return null   // under a month: an annualised figure would be noise
    fun npv(r: Double) = pts.sumOf { (t, v) -> v / Math.pow(1 + r, t) }
    var lo = -0.99; var hi = 10.0
    if (npv(lo) * npv(hi) > 0) return null
    repeat(80) { val mid = (lo + hi) / 2; if (npv(lo) * npv(mid) <= 0) hi = mid else lo = mid }
    return (lo + hi) / 2 * 100
}

fun xirrOf(txns: List<InvTxn>, value: Double, today: String): Double? =
    xirr(txns.map { it.date to (if (it.kind == "sell") it.amount else -it.amount) } + (today to value))

// ---------------------------------------------------------------- SIPs

enum class SipState { RECORDED, UPCOMING, DUE_TODAY, WAITING, NOT_SEEN, SKIPPED, PAUSED }

data class SipStatus(val sip: InvSip, val state: SipState, val due: String, val txn: InvTxn?, val daysLate: Int)

/** The date a SIP falls on in a month ("YYYY-MM"); a day past the month's end moves to its last day. */
fun sipDate(day: Int, ym: String): String {
    val c = Calendar.getInstance().apply { clear(); set(ym.take(4).toInt(), ym.substring(5, 7).toInt() - 1, 1) }
    return ym + "-" + String.format(Locale.US, "%02d", day.coerceIn(1, c.getActualMaximum(Calendar.DAY_OF_MONTH)))
}

/** Where a SIP stands for the current month. A debit is waited for up to [graceDays] days before it counts as not seen. */
fun sipStatus(sip: InvSip, txns: List<InvTxn>, today: String, graceDays: Int = 3): SipStatus {
    val ym = today.take(7)
    val due = sipDate(sip.day, ym)
    val next = sipDate(sip.day, addMonths(ym, 1))
    val txn = txns.firstOrNull { it.sipId == sip.syncId && it.kind == "buy" && it.date.startsWith(ym) }
    return when {
        txn != null -> SipStatus(sip, SipState.RECORDED, due, txn, 0)
        !sip.active -> SipStatus(sip, SipState.PAUSED, due, null, 0)
        sip.skipMonth == ym -> SipStatus(sip, SipState.SKIPPED, due, null, 0)
        today < due -> SipStatus(sip, SipState.UPCOMING, due, null, 0)
        // A SIP set up after this month's date starts from next month.
        sip.createdAt > due -> SipStatus(sip, SipState.UPCOMING, next, null, 0)
        today == due -> SipStatus(sip, SipState.DUE_TODAY, due, null, 0)
        daysBetween(due, today) <= graceDays -> SipStatus(sip, SipState.WAITING, due, null, daysBetween(due, today))
        else -> SipStatus(sip, SipState.NOT_SEEN, due, null, daysBetween(due, today))
    }
}

/** The next date an active SIP is expected on (today counts while this month's instalment is still open). */
fun nextSipDate(st: SipStatus, today: String): String =
    if (st.state == SipState.UPCOMING || st.state == SipState.DUE_TODAY) st.due else sipDate(st.sip.day, addMonths(today.take(7), 1))

/** Expenses logged under Investment that no purchase is tied to yet (newest first). */
fun unmatchedInvestExpenses(expenses: List<ExpenseEntry>, txns: List<InvTxn>, ignored: Set<String>): List<ExpenseEntry> {
    val linked = txns.map { it.linkId }.filter { it.isNotBlank() }.toSet()
    return expenses.filter { it.category.trim().equals(INVEST_CATEGORY, ignoreCase = true) && it.amount > 0 && it.syncId !in linked && it.syncId !in ignored }
        .sortedByDescending { it.date }
}

/** An Investment expense that looks like this month's instalment of [sip]: same amount, dated from 2 days before to 10 days after. */
fun expenseForSip(sip: InvSip, due: String, candidates: List<ExpenseEntry>): ExpenseEntry? =
    candidates.filter { Math.abs(it.amount - sip.amount) < 1.0 && daysBetween(due, it.date) in -2..10 }.minByOrNull { Math.abs(daysBetween(due, it.date)) }

/** Words in a bank SMS that mark a debit as a mutual fund instalment. */
private val SIP_WORDS = listOf("sip", "mutual", " mf", "fund", "iccl", "indian clearing", "bse star", "nse clearing", "nach", "ach d", "groww", "zerodha", "kuvera", "cams", "kfin", "bill desk mf", "razorpay mf")

fun looksLikeSip(text: String, holdingName: String): Boolean {
    val t = " " + text.lowercase()
    val first = holdingName.trim().lowercase().split(" ").firstOrNull { it.length >= 4 }
    return SIP_WORDS.any { t.contains(it) } || (first != null && t.contains(first))
}

/** The price to use for a date from a history sorted oldest first: that day's, else the next published one, else the latest. */
fun priceOn(history: List<Pair<String, Double>>, date: String): Double? =
    (history.firstOrNull { it.first >= date } ?: history.lastOrNull())?.second?.takeIf { it > 0 }

fun fmtUnits(u: Double): String = String.format(Locale("en", "IN"), if (u % 1.0 == 0.0) "%,.0f" else "%,.3f", u)
fun fmtPrice(p: Double): String = "₹" + String.format(Locale("en", "IN"), "%,.2f", p)
fun signedInr(v: Double): String = (if (v < 0) "−" else "+") + inr0(Math.abs(v))
fun pct1(v: Double): String = String.format(Locale.US, "%.1f%%", Math.abs(v))
