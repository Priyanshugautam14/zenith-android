package com.example.data

import com.example.data.model.CategoryBudget
import com.example.data.model.ExpenseEntry
import com.example.data.model.SavingsGoal
import com.example.data.model.SavingsSettingsRow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/*
 * Savings: tracked, not moved. Every save is a normal expense with category "Savings"; a save toward a goal carries
 * "Goal: <name>" in its description. Everything here is plain functions on the expense list (the same rules as the web
 * app's savings.ts), so the phone and the website always agree.
 */

const val SAVINGS_CATEGORY = "Savings"
const val SAVINGS_START = "2026-11-01"
fun goalTag(name: String) = "Goal: $name"

/** "If a purchase mentions <keywords>, save ₹<amount>". Counts purchases made after [since] ("YYYY-MM-DD HH:mm"). */
data class SavingsRule(val syncId: String, val label: String, val keywords: String, val amount: Double, val on: Boolean, val since: String)

data class SavingsPrefs(
    val autoOn: Boolean = false, val percent: Int = 10, val source: String = "Salary", val buffer: Double = 3500.0, val lastAutoMonth: String = "",
    val roundOn: Boolean = false, val roundTo: Int = 10, val roundSince: String = "",
    val rules: List<SavingsRule> = emptyList(),
    val smtOn: Boolean = false, val smtStep: Int = 1, val smtNext: String = "",
    val dismissed: List<String> = emptyList(), val challengeSince: String = ""
)

// ---------------------------------------------------------------- storage helpers (rules and dismissed leaks are JSON text in Room)

fun rulesToJson(rules: List<SavingsRule>): String = JSONArray().also { arr ->
    rules.forEach { arr.put(JSONObject().put("syncId", it.syncId).put("label", it.label).put("keywords", it.keywords).put("amount", it.amount).put("on", it.on).put("since", it.since)) }
}.toString()

fun rulesFromJson(json: String): List<SavingsRule> = runCatching {
    val a = JSONArray(json)
    (0 until a.length()).map { i -> a.getJSONObject(i).let { SavingsRule(it.optString("syncId"), it.optString("label"), it.optString("keywords"), it.optDouble("amount", 0.0), it.optBoolean("on"), it.optString("since")) } }
}.getOrDefault(emptyList())

fun stringsToJson(xs: List<String>): String = JSONArray(xs).toString()
fun stringsFromJson(json: String): List<String> = runCatching { val a = JSONArray(json); (0 until a.length()).map { a.getString(it) } }.getOrDefault(emptyList())

fun SavingsSettingsRow.toPrefs() = SavingsPrefs(
    autoOn, percent, source, buffer, lastAutoMonth, roundOn, roundTo, roundSince, rulesFromJson(rulesJson), smtOn, smtStep, smtNext, stringsFromJson(dismissedJson), challengeSince
)
fun SavingsPrefs.toRow() = SavingsSettingsRow(
    key = "main", autoOn = autoOn, percent = percent, source = source, buffer = buffer, lastAutoMonth = lastAutoMonth, roundOn = roundOn, roundTo = roundTo,
    roundSince = roundSince, rulesJson = rulesToJson(rules), smtOn = smtOn, smtStep = smtStep, smtNext = smtNext, dismissedJson = stringsToJson(dismissed), challengeSince = challengeSince
)

// ---------------------------------------------------------------- dates

private val isoDay = SimpleDateFormat("yyyy-MM-dd", Locale.US)
private fun cal(s: String): Calendar = Calendar.getInstance().apply { time = isoDay.parse(s)!!; set(Calendar.HOUR_OF_DAY, 12) }
private fun dow(s: String) = cal(s).get(Calendar.DAY_OF_WEEK)

fun addMonths(ym: String, n: Int): String {
    val c = Calendar.getInstance().apply { clear(); set(ym.take(4).toInt(), ym.substring(5, 7).toInt() - 1, 1, 12, 0); add(Calendar.MONTH, n) }
    return String.format(Locale.US, "%04d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
}
fun monthLabel(ym: String): String = SimpleDateFormat("MMM yyyy", Locale.ENGLISH).format(cal("$ym-01").time)

/** Monday of the week containing the date. */
fun weekStart(date: String): String = addDays(date, -((dow(date) + 5) % 7))

private fun daysInMonth(ym: String) = Calendar.getInstance().apply { clear(); set(ym.take(4).toInt(), ym.substring(5, 7).toInt() - 1, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)

/** "YYYY-MM-DD HH:mm" for right now, time in IST (the app and the website both stamp entries that way). */
fun nowStamp(): String {
    val now = Calendar.getInstance()
    val t = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Kolkata") }.format(now.time)
    return "${isoDay.format(now.time)} $t"
}
private fun stampOf(e: ExpenseEntry) = "${e.date} ${e.time.ifBlank { "00:00" }}"

fun inr0(n: Double) = "₹" + String.format(Locale("en", "IN"), "%,.0f", Math.round(n).toDouble())

// ---------------------------------------------------------------- totals

fun isSavings(e: ExpenseEntry) = e.category.trim().lowercase() in listOf("saving", "savings")
fun goalOf(e: ExpenseEntry): String = e.description.indexOf("Goal: ").let { if (it >= 0) e.description.substring(it + 6).trim() else "" }

fun savingsEntries(expenses: List<ExpenseEntry>) =
    expenses.filter { isSavings(it) && it.date >= SAVINGS_START }.sortedByDescending { it.date + it.time }
fun totalSaved(expenses: List<ExpenseEntry>) = savingsEntries(expenses).sumOf { it.amount }
fun entriesForGoal(expenses: List<ExpenseEntry>, name: String) = savingsEntries(expenses).filter { goalOf(it) == name }
fun savedForGoal(expenses: List<ExpenseEntry>, name: String) = entriesForGoal(expenses, name).sumOf { it.amount }
fun savedInMonth(expenses: List<ExpenseEntry>, ym: String) = savingsEntries(expenses).filter { it.date.startsWith(ym) }.sumOf { it.amount }

fun kindOf(e: ExpenseEntry) = when {
    e.amount < 0 -> "Withdrawal"
    e.description.startsWith("Payday") -> "Payday auto-save"
    e.description.startsWith("Round-ups") -> "Round-ups & rules swept"
    else -> "Added by you"
}

/** Consecutive weeks (Mon to Sun) with at least ₹10 saved. The current week counts once it has a save; until then last week keeps the streak alive. */
fun savingsStreak(expenses: List<ExpenseEntry>, today: String): Pair<Int, Boolean> {
    val perWeek = HashMap<String, Double>()
    savingsEntries(expenses).forEach { perWeek[weekStart(it.date)] = (perWeek[weekStart(it.date)] ?: 0.0) + it.amount }
    fun ok(w: String) = (perWeek[w] ?: 0.0) >= 10.0
    var w = weekStart(today)
    val thisWeek = ok(w)
    if (!thisWeek) w = addDays(w, -7)
    var weeks = 0
    while (ok(w)) { weeks++; w = addDays(w, -7) }
    return weeks to thisWeek
}

// ---------------------------------------------------------------- safe to save

data class SafeToSave(val amount: Double, val bank: Double, val bills: Double, val card: Double, val buffer: Double)

/** Bank balance minus fixed bills still to pay this month, minus the card due, minus a buffer. Rounded down to ₹50. */
fun safeToSave(bank: Double, budgets: List<CategoryBudget>, expenses: List<ExpenseEntry>, cardDue: Double, buffer: Double, today: String): SafeToSave {
    val ym = today.take(7)
    val bills = budgets.filter { !it.isVariable }.sumOf { b ->
        val paid = expenses.filter { it.category == b.category && it.date.startsWith(ym) }.sumOf { it.amount }
        Math.max(0.0, b.budgetAmount - paid)
    }
    val card = Math.max(0.0, cardDue)
    val raw = bank - bills - card - buffer
    return SafeToSave(Math.max(0.0, Math.floor(raw / 50) * 50), bank, bills, card, buffer)
}

// ---------------------------------------------------------------- goals

data class Pace(val left: Double, val perMonth: Double?, val months: Int?)

fun goalPace(g: SavingsGoal, saved: Double, today: String): Pace {
    val left = Math.max(0.0, g.target - saved)
    if (g.targetDate.isBlank() || left == 0.0) return Pace(left, null, null)
    val months = Math.max(1, Math.ceil(daysBetween(today, g.targetDate) / 30.4).toInt())
    return Pace(left, Math.ceil(left / months / 10) * 10, months)
}

/** Running total of saved money, one point per day with a save. */
fun cumulative(entries: List<ExpenseEntry>): List<Pair<String, Double>> {
    var run = 0.0
    return entries.sortedBy { it.date }.groupBy { it.date }.map { (d, xs) -> run += xs.sumOf { it.amount }; d to run }
}

/** Split an auto-save amount equally across goals; the remainder goes to the first goal. Blank goal = no goal. */
fun splitAuto(total: Double, goals: List<SavingsGoal>): List<Pair<String, Double>> {
    if (goals.isEmpty()) return listOf("" to total)
    val each = Math.floor(total / goals.size); val rest = total - each * goals.size
    return goals.mapIndexed { i, g -> g.name to (each + if (i == 0) rest else 0.0) }.filter { it.second > 0 }
}

// ---------------------------------------------------------------- round-ups, rules, sweeping

/** Spare change to the next multiple of [step]. A purchase already on a multiple adds nothing. */
fun roundUp(amount: Double, step: Int): Double {
    val up = Math.ceil(amount / step - 1e-9) * step
    return Math.round((up - amount) * 100) / 100.0
}

data class RoundItem(val e: ExpenseEntry, val add: Double)
data class RoundUps(val items: List<RoundItem>, val total: Double)

fun pendingRoundUps(expenses: List<ExpenseEntry>, step: Int, since: String): RoundUps {
    val eligible = expenses.filter { !isSavings(it) && since.isNotEmpty() && stampOf(it) > since }.sortedByDescending { stampOf(it) }
    val items = eligible.map { RoundItem(it, roundUp(it.amount, step)) }.filter { it.add > 0 }
    return RoundUps(items, Math.round(items.sumOf { it.add } * 100) / 100.0)
}

fun ruleHit(r: SavingsRule, e: ExpenseEntry): Boolean {
    if (isSavings(e)) return false
    val ks = r.keywords.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    val hay = "${e.description} ${e.category}".lowercase()
    return ks.isNotEmpty() && ks.any { hay.contains(it) }
}

data class RulePending(val rule: SavingsRule, val items: List<ExpenseEntry>, val total: Double)
data class PendingAll(val roundups: RoundUps, val rules: List<RulePending>, val total: Double, val patch: (SavingsPrefs) -> SavingsPrefs)

/** Everything waiting to be swept: round-ups plus each rule's purchases. [PendingAll.patch] moves every marker forward once swept. */
fun pendingAll(expenses: List<ExpenseEntry>, c: SavingsPrefs): PendingAll {
    val ru = pendingRoundUps(expenses, c.roundTo, if (c.roundOn) c.roundSince else "")
    val rules = c.rules.map { r ->
        val items = if (r.on && r.since.isNotEmpty()) expenses.filter { stampOf(it) > r.since && ruleHit(r, it) }.sortedByDescending { stampOf(it) } else emptyList()
        RulePending(r, items, items.size * r.amount)
    }
    val total = Math.round((ru.total + rules.sumOf { it.total }) * 100) / 100.0
    val latest = expenses.filter { !isSavings(it) }.maxOfOrNull { stampOf(it) } ?: ""
    return PendingAll(ru, rules, total) { p ->
        p.copy(
            roundSince = if (p.roundOn) maxOf(p.roundSince, latest) else p.roundSince,
            rules = p.rules.map { r -> if (r.on && r.since.isNotEmpty()) r.copy(since = maxOf(r.since, latest)) else r }
        )
    }
}

// ---------------------------------------------------------------- what-if

data class PurchaseStats(val avg: Double, val perWeek: Double, val count: Int)
fun purchaseStats(expenses: List<ExpenseEntry>, category: String, today: String, days: Int = 60): PurchaseStats {
    val from = addDays(today, -days)
    val xs = expenses.filter { it.category == category && !isSavings(it) && it.date >= from && it.date <= today }
    return PurchaseStats(if (xs.isEmpty()) 0.0 else xs.sumOf { it.amount } / xs.size, xs.size / (days / 7.0), xs.size)
}

// ---------------------------------------------------------------- money leaks

data class Leak(val key: String, val title: String, val detail: String, val yearly: Double, val hi: Boolean)
private val OVERLAP = listOf(
    Triple("music", "music", Regex("spotify|music|gaana|wynk|jiosaavn", RegexOption.IGNORE_CASE)),
    Triple("video", "video streaming", Regex("netflix|prime|hotstar|disney|zee5|sony ?liv|youtube|voot|jio ?cinema", RegexOption.IGNORE_CASE))
)
private val FEES = Regex("late fee|late payment|penalty|overdue|interest charge|finance charge", RegexOption.IGNORE_CASE)

fun findLeaks(expenses: List<ExpenseEntry>, budgets: List<CategoryBudget>, today: String, dismissed: List<String>): List<Leak> {
    val out = mutableListOf<Leak>()
    val ym = today.take(7); val prevYm = addMonths(ym, -1)
    // 1. recurring charges, and overlapping plans in the same family
    // Card charges only (that is where subscriptions live); everyday food, transfers and investments repeat too but are not leaks.
    val cardSpend = expenses.filter { isCardSource(it.source) && !isSavings(it) && !it.category.equals("Investment", ignoreCase = true) }
    val subs = cardSpend.map { it.source }.distinct().flatMap { findSubscriptions(cardSpend, it) }.filter { it.last >= addDays(today, -45) }
    val used = HashSet<String>()
    OVERLAP.forEach { (id, name, re) ->
        val hit = subs.filter { re.containsMatchIn(it.name) && it.name !in used }
        if (hit.size < 2) return@forEach
        used += hit.map { it.name }
        val sorted = hit.sortedByDescending { it.amount }
        out += Leak("overlap:$id", "${hit.size} $name plans", sorted.joinToString(" + ") { it.name }, sorted.drop(1).sumOf { it.amount } * 12, false)
    }
    subs.filter { it.name !in used }.take(4).forEach {
        out += Leak("sub:${it.name.lowercase()}", "Recurring: ${it.name}", "${inr0(it.amount)} a month, seen in ${it.times} months. Still needed?", it.amount * 12, false)
    }
    // 2. spending pace well above last month (only once the month is 10 days in)
    val fixed = budgets.filter { !it.isVariable }.map { it.category }.toSet()
    val d = today.substring(8, 10).toInt(); val dim = daysInMonth(ym)
    if (d >= 10) expenses.filter { !isSavings(it) && it.category !in fixed && !it.category.equals("Investment", ignoreCase = true) }.map { it.category }.distinct().forEach { cat ->
        val mine = expenses.filter { it.category == cat }
        val spent = mine.filter { it.date.startsWith(ym) }.sumOf { it.amount }
        val prev = mine.filter { it.date.startsWith(prevYm) }.sumOf { it.amount }
        val proj = spent / d * dim
        if (prev >= 500 && proj > prev * 1.3 && proj - prev >= 500) {
            val up = Math.round((proj / prev - 1) * 100).toInt()
            out += Leak("spike:$cat:$ym", "$cat pace is $up% above last month", "On track for ${inr0(proj)} against ${inr0(prev)}", Math.round((proj - prev) * 12).toDouble(), up >= 50)
        }
    }
    // 3. fees and penalties
    val fees = expenses.filter { !isSavings(it) && it.date >= addDays(today, -90) && FEES.containsMatchIn(it.description) }
    if (fees.isNotEmpty()) {
        val t = fees.sumOf { it.amount }
        out += Leak("fees:$ym", "Fees and penalties", "${inr0(t)} in the last 90 days. Autopay avoids late fees.", Math.round(t * 4).toDouble(), true)
    }
    return out.filter { it.key !in dismissed }.sortedByDescending { it.yearly }
}

// ---------------------------------------------------------------- no-spend weekends

enum class WeekendStatus { DONE, FAILED, NOW, NEXT }
data class Weekend(val sat: String, val sun: String, val status: WeekendStatus, val spent: Double)

/** Weekends since the challenge started. "Spend" ignores savings and fixed bills such as rent. */
fun weekends(expenses: List<ExpenseEntry>, budgets: List<CategoryBudget>, since: String, today: String): List<Weekend> {
    val fixed = budgets.filter { !it.isVariable }.map { it.category }.toSet()
    var sat = since
    while (dow(sat) != Calendar.SATURDAY) sat = addDays(sat, 1)
    val out = mutableListOf<Weekend>()
    for (i in 0 until 60) {
        val sun = addDays(sat, 1)
        val spent = expenses.filter { !isSavings(it) && it.category !in fixed && (it.date == sat || it.date == sun) }.sumOf { it.amount }
        val status = when {
            sun < today -> if (spent > 0) WeekendStatus.FAILED else WeekendStatus.DONE
            sat <= today -> if (spent > 0) WeekendStatus.FAILED else WeekendStatus.NOW
            else -> WeekendStatus.NEXT
        }
        out += Weekend(sat, sun, status, spent)
        if (status == WeekendStatus.NOW || status == WeekendStatus.NEXT) break
        sat = addDays(sat, 7)
    }
    return out
}

/** Typical spend per day on variable categories over the last 30 days. */
fun dailyVariableSpend(expenses: List<ExpenseEntry>, budgets: List<CategoryBudget>, today: String): Double {
    val fixed = budgets.filter { !it.isVariable }.map { it.category }.toSet(); val from = addDays(today, -30)
    return expenses.filter { !isSavings(it) && it.category !in fixed && it.date >= from && it.date <= today }.sumOf { it.amount } / 30.0
}
