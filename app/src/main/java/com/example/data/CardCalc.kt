package com.example.data

import com.example.data.model.CardInfo
import com.example.data.model.CardPayment
import com.example.data.model.ExpenseEntry
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Card spends before this date are treated as already paid (dues are cleared up to 31 Oct 2026). */
const val CARD_DUE_FROM = "2026-11-01"
const val PRIMARY_CARD_ID = "primary"

/**
 * Bank balance = this opening balance (it already includes everything deposited on 1 Nov 2026, e.g. the salary)
 * + bank income after 1 Nov - bank expenses and card bill payments from 1 Nov on.
 */
const val BANK_OPENING = 101197.0
const val BANK_FROM = "2026-11-01"

fun isCardSource(s: String) = s.startsWith("Credit Card")
fun cardSourceFor(name: String) = "Credit Card · ${name.trim()}"
fun blankPrimaryCard() = CardInfo(name = "Credit Card", source = "Credit Card", syncId = PRIMARY_CARD_ID)

/** Saved cards, with the first card ("Credit Card") always present so older data keeps working. */
fun withPrimary(cards: List<CardInfo>): List<CardInfo> =
    if (cards.any { it.source == "Credit Card" }) cards else listOf(blankPrimaryCard()) + cards

// ---------------------------------------------------------------- dates (YYYY-MM-DD strings)

private val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US)
private fun parse(s: String): Calendar = Calendar.getInstance().apply { time = iso.parse(s)!!; set(Calendar.HOUR_OF_DAY, 12) }
private fun fmt(c: Calendar): String = iso.format(c.time)
private fun onDay(year: Int, month0: Int, day: Int): String {
    val c = Calendar.getInstance().apply { clear(); set(year, month0, 1, 12, 0) }
    c.set(Calendar.DAY_OF_MONTH, day.coerceAtMost(c.getActualMaximum(Calendar.DAY_OF_MONTH)))
    return fmt(c)
}
fun addDays(s: String, n: Int): String = fmt(parse(s).apply { add(Calendar.DAY_OF_MONTH, n) })
fun daysBetween(a: String, b: String): Int = Math.round((parse(b).timeInMillis - parse(a).timeInMillis) / 86400000.0).toInt()
fun todayIso(): String = iso.format(Calendar.getInstance().time)
fun nextOnDay(day: Int, today: String): String {
    val t = parse(today); val here = onDay(t.get(Calendar.YEAR), t.get(Calendar.MONTH), day)
    if (here >= today) return here
    val n = parse(today).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, 1) }
    return onDay(n.get(Calendar.YEAR), n.get(Calendar.MONTH), day)
}
fun prevOnDay(day: Int, today: String): String {
    val t = parse(today); val here = onDay(t.get(Calendar.YEAR), t.get(Calendar.MONTH), day)
    if (here <= today) return here
    val p = parse(today).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, -1) }
    return onDay(p.get(Calendar.YEAR), p.get(Calendar.MONTH), day)
}
fun prettyDay(s: String): String = SimpleDateFormat("d MMM", Locale.ENGLISH).format(parse(s).time)

// ---------------------------------------------------------------- per-card numbers

data class CardStats(
    val spent: Double, val paid: Double, val due: Double, val paymentCount: Int,
    val util: Double?, val available: Double?,
    val nextDue: String?, val daysToDue: Int?, val nextStatement: String?, val daysToStatement: Int?,
    val periodStart: String, val periodLabel: String, val periodSpent: Double,
    val monthSpent: Double, val prevMonthSpent: Double, val monthKey: String, val budgetPct: Double?
)

fun cardStats(card: CardInfo, expenses: List<ExpenseEntry>, payments: List<CardPayment>, today: String = todayIso()): CardStats {
    val mine = expenses.filter { it.source == card.source }
    val spent = mine.filter { it.date >= CARD_DUE_FROM }.sumOf { it.amount }
    val pays = payments.filter { it.source == card.source }
    val paid = pays.sumOf { it.amount }
    val due = spent - paid
    val nextDue = if (card.dueDay > 0) nextOnDay(card.dueDay, today) else null
    val nextStatement = if (card.statementDay > 0) nextOnDay(card.statementDay, today) else null
    val monthKey = today.take(7)
    val prev = parse(today).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, -1) }
    val prevKey = fmt(prev).take(7)
    val cycleStart = if (card.statementDay > 0) addDays(prevOnDay(card.statementDay, today), 1) else "$monthKey-01"
    return CardStats(
        spent = spent, paid = paid, due = due, paymentCount = pays.size,
        util = if (card.creditLimit > 0) (due.coerceAtLeast(0.0) / card.creditLimit) * 100 else null,
        available = if (card.creditLimit > 0) card.creditLimit - due else null,
        nextDue = nextDue, daysToDue = nextDue?.let { daysBetween(today, it) },
        nextStatement = nextStatement, daysToStatement = nextStatement?.let { daysBetween(today, it) },
        periodStart = cycleStart, periodLabel = if (card.statementDay > 0) "Cycle from ${prettyDay(cycleStart)}" else "This month",
        periodSpent = mine.filter { it.date >= cycleStart && it.date <= today }.sumOf { it.amount },
        monthSpent = mine.filter { it.date.startsWith(monthKey) }.sumOf { it.amount },
        prevMonthSpent = mine.filter { it.date.startsWith(prevKey) }.sumOf { it.amount },
        monthKey = monthKey,
        budgetPct = if (card.monthlyBudget > 0) mine.filter { it.date.startsWith(monthKey) }.sumOf { it.amount } / card.monthlyBudget * 100 else null
    )
}

// ---------------------------------------------------------------- insights

fun categoryBreakdown(expenses: List<ExpenseEntry>, source: String, from: String, to: String = todayIso()): List<Pair<String, Double>> =
    expenses.filter { it.source == source && it.date >= from && it.date <= to }
        .groupBy { it.category }.map { (k, v) -> k to v.sumOf { it.amount } }.sortedByDescending { it.second }

data class Subscription(val name: String, val amount: Double, val times: Int, val last: String, val next: String)

private val generic = Regex("""^(logged via|card payment|credit card)""", RegexOption.IGNORE_CASE)

/** Charges that repeat in at least two different months with a similar amount. */
fun findSubscriptions(expenses: List<ExpenseEntry>, source: String): List<Subscription> =
    expenses.filter { it.source == source && it.description.isNotBlank() && !generic.containsMatchIn(it.description.trim()) }
        .groupBy { it.description.lowercase().replace(Regex("""[0-9#.,:_/-]+"""), " ").replace(Regex("""\s+"""), " ").trim() }
        .filterKeys { it.length >= 2 }
        .mapNotNull { (_, list) ->
            val latest = list.maxByOrNull { it.date } ?: return@mapNotNull null
            val similar = list.filter { Math.abs(it.amount - latest.amount) <= latest.amount * 0.15 }
            val months = similar.map { it.date.take(7) }.toSet()
            if (months.size < 2) null else Subscription(latest.description.trim(), latest.amount, months.size, latest.date, addDays(latest.date, 30))
        }.sortedByDescending { it.amount }
