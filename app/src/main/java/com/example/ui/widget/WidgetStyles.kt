package com.example.ui.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.FinanceApplication
import com.example.data.INVEST_CATEGORY
import com.example.data.cardStats
import com.example.data.isSavings
import com.example.data.portfolio
import com.example.data.prettyDay
import com.example.data.progressForGoal
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * The home-screen widget's selectable designs. "classic" is the original Glance layout in ZenithWidget.kt; every other
 * style is drawn here as one picture at the widget's exact size, with invisible tap areas laid over it (see [bandsFor]).
 * The designs are made for the 4 x 4 size (334 x 385 units) and scale down evenly on a smaller widget.
 */
object WidgetStyles {
    /** id to name, in the order the picker shows them. */
    val all = listOf(
        "classic" to "Classic", "K" to "Bento with half ring", "A" to "Half ring", "B" to "Ledger", "C" to "Bento", "D" to "Rings",
        "E" to "Numbers only", "F" to "Spend, grow, save", "G" to "Month line", "H" to "Daily bars", "I" to "Dot grid", "J" to "Blocks"
    )
    const val W = 334f
    const val H = 385f

    private fun p(c: Context) = c.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
    fun get(c: Context): String = p(c).getString("widget_style", "classic").let { s -> if (all.any { it.first == s }) s!! else "classic" }
    fun set(c: Context, id: String) = p(c).edit().putString("widget_style", id).apply()
    fun potIndex(c: Context) = p(c).getInt("widget_pot", 0)
    fun cardIndex(c: Context) = p(c).getInt("widget_card", 0)
    /** true = the widget shows percentages in place of rupee amounts (the eye button on the widget). */
    fun hidden(c: Context) = p(c).getBoolean("widget_hide_amounts", false)
    fun toggleHidden(c: Context) = p(c).edit().putBoolean("widget_hide_amounts", !hidden(c)).apply()
    /** Moves to the next goal pot ("pot") or credit card ("card"). */
    fun flip(c: Context, which: String) {
        val k = if (which == "pot") "widget_pot" else "widget_card"
        p(c).edit().putInt(k, p(c).getInt(k, 0) + 1).apply()
    }
}

data class WSlice(val name: String, val pct: Float)
/** A goal pot or a credit card: [pct] 1.0 = 100%, [line] is the one line under its name. */
data class WGauge(val name: String, val pct: Float, val line: String)
data class WSpend(val name: String, val amount: Double)

/** Everything the styled widgets show. Amounts are in rupees. */
data class WData(
    val left: Double, val budgetPct: Float?, val daysLeft: Int, val spent: Double, val budget: Double,
    val slices: List<WSlice>, val sipPct: Double?, val sipGain: Double, val invValue: Double,
    val today: Double, val todayCount: Int, val top: List<WSpend>,
    val pots: List<WGauge>, val cards: List<WGauge>, val pot: Int, val card: Int,
    val cum: List<Double>, val daysInMonth: Int, val week: List<Pair<String, Double>>, val overDay: String?,
    val alertTime: String?, val alertTitle: String?, val alertSub: String?,
    /** Money in this month, and whether amounts are hidden (percentages are shown in their place). */
    val income: Double = 0.0, val hide: Boolean = false
) {
    val potNow: WGauge? get() = pots.getOrNull(if (pots.isEmpty()) 0 else Math.floorMod(pot, pots.size))
    val cardNow: WGauge? get() = cards.getOrNull(if (cards.isEmpty()) 0 else Math.floorMod(card, cards.size))
    val potPos: Int get() = if (pots.isEmpty()) 0 else Math.floorMod(pot, pots.size)
    val cardPos: Int get() = if (cards.isEmpty()) 0 else Math.floorMod(card, cards.size)
}

fun wInr(v: Double): String = (if (v < 0) "−" else "") + "₹" + String.format(Locale("en", "IN"), "%,.0f", Math.abs(v))

suspend fun loadWData(context: Context): WData {
    val app = context.applicationContext as FinanceApplication
    val repo = app.repository
    val cal = Calendar.getInstance()
    val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val today = iso.format(Date()); val ym = today.take(7)
    val dim = cal.getActualMaximum(Calendar.DAY_OF_MONTH); val dom = cal.get(Calendar.DAY_OF_MONTH)

    val expenses = repo.allExpenses.first(); val incomes = repo.allIncomes.first(); val budgets = repo.allCategoryBudgets.first()
    val monthExp = expenses.filter { it.date.startsWith(ym) }
    val spent = monthExp.sumOf { it.amount }
    val income = incomes.filter { it.date.startsWith(ym) }.sumOf { it.amount }
    val budget = budgets.sumOf { it.budgetAmount }
    fun plain(c: String) = !c.trim().equals(INVEST_CATEGORY, ignoreCase = true)

    val byCat = monthExp.groupBy { it.category }.mapValues { (_, xs) -> xs.sumOf { it.amount } }.filter { it.value > 0 }.toList().sortedByDescending { it.second }
    val total = byCat.sumOf { it.second }.coerceAtLeast(1.0)
    val rest = byCat.drop(5).sumOf { it.second }
    val slices = byCat.take(5).map { WSlice(it.first, (it.second / total).toFloat()) } + (if (rest > 0) listOf(WSlice("Other", (rest / total).toFloat())) else emptyList())

    // Top spends: the largest single expenses in categories marked variable. Fixed ones (rent, money sent home, savings) are decided in advance.
    val fixed = budgets.filter { !it.isVariable }.map { it.category }.toSet()
    val top = monthExp.filter { it.amount > 0 && it.category !in fixed && !isSavings(it) && plain(it.category) }.sortedByDescending { it.amount }.take(2)
        .map { WSpend(it.description.trim().ifBlank { it.category }.replaceFirstChar { ch -> ch.uppercase() }, it.amount) }
    val todays = expenses.filter { it.date == today && it.amount > 0 && !isSavings(it) && plain(it.category) }

    val hide = WidgetStyles.hidden(context)
    val goals = repo.allSavingsGoals.first().filter { it.target > 0 }
    val pots = goals.map { g ->
        val saved = progressForGoal(expenses, g.name)
        WGauge(g.name, (saved / g.target).toFloat().coerceAtLeast(0f), if (saved >= g.target) "Reached" else if (hide) "${Math.round((1 - saved / g.target) * 100)}% to go" else "${wInr(g.target - saved)} to go")
    }
    val payments = repo.allCardPayments.first()
    val cards = repo.allCards.first().map { c ->
        val st = cardStats(c, expenses, payments, today)
        val name = c.name.split(" ").first() + (if (c.last4.isNotBlank()) " ··${c.last4}" else "")
        WGauge(name, ((st.util ?: 0.0) / 100.0).toFloat().coerceAtLeast(0f), if (st.due <= 0) "No bill due" else if (hide) (st.nextDue?.let { "due ${prettyDay(it)}" } ?: "bill due") else wInr(st.due) + (st.nextDue?.let { " · ${prettyDay(it)}" } ?: ""))
    }

    val inv = app.investRepository
    val pf = portfolio(inv.holdingsOnce(), inv.txnsOnce())

    val perDay = monthExp.groupBy { it.date.takeLast(2).toIntOrNull() ?: 0 }.mapValues { (_, xs) -> xs.sumOf { it.amount } }
    var run = 0.0
    val cum = (1..dom).map { d -> run += perDay[d] ?: 0.0; run }
    val overDay = if (budget > 0) cum.indexOfFirst { it > budget }.takeIf { it >= 0 }?.let { prettyDay(ym + "-" + String.format(Locale.US, "%02d", it + 1)) } else null
    val week = (6 downTo 0).map { back ->
        val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -back) }
        val d = iso.format(c.time)
        SimpleDateFormat("EEEEE", Locale.ENGLISH).format(c.time) to expenses.filter { it.date == d && it.amount > 0 && !isSavings(it) && plain(it.category) }.sumOf { it.amount }
    }

    val now = System.currentTimeMillis()
    val alert = runCatching { MeetingAlert.pick(WidgetEventCache.load(context), WidgetEventCache.dismissed(context), now) }.getOrNull()
    val mins = alert?.let { ((it.event.start - now) / 60000).toInt() }

    return WData(
        left = income - spent, budgetPct = if (budget > 0) (spent / budget).toFloat() else null, daysLeft = dim - dom, spent = spent, budget = budget,
        slices = slices, sipPct = if (pf.invested > 0) pf.gainPct else null, sipGain = pf.gain, invValue = pf.value,
        today = todays.sumOf { it.amount }, todayCount = todays.size, top = top,
        pots = pots, cards = cards, pot = WidgetStyles.potIndex(context), card = WidgetStyles.cardIndex(context),
        cum = cum, daysInMonth = dim, week = week, overDay = overDay,
        alertTime = alert?.let { SimpleDateFormat("HH:mm", Locale.US).format(Date(it.event.start)) }, alertTitle = alert?.event?.title,
        alertSub = mins?.let { if (it <= 0) "Happening now" else "Starts in $it min" },
        income = income, hide = hide
    )
}

// ---------------------------------------------------------------------------------------------- tap areas

/** One row of tap areas: its height, then cells of (width, action) left to right. Units are the design's 334 x 385. */
class WBand(val h: Float, val cells: List<Pair<Float, String>>)

/** Actions: home, eye (hide or show amounts), refresh, expense, income, finance, invest, pot, card. */
fun bandsFor(style: String): List<WBand> {
    val head = WBand(40f, listOf(118f to "home", 28f to "eye", 28f to "refresh", 78f to "expense", 82f to "income"))
    fun full(h: Float, a: String = "finance") = WBand(h, listOf(334f to a))
    return when (style) {
        "B" -> listOf(head, full(121f), full(36f, "invest"), full(72f), full(36f, "pot"), full(36f, "card"), full(44f))
        "E" -> listOf(head, full(118f), WBand(116f, listOf(167f to "invest", 167f to "finance")), full(10f), full(34f, "pot"), full(34f, "card"), full(33f))
        "F" -> listOf(head, full(89f), full(89f, "invest"), full(89f, "pot"), WBand(78f, listOf(167f to "card", 167f to "finance")))
        "D" -> listOf(head, WBand(52f, listOf(167f to "finance", 167f to "finance")), WBand(54f, listOf(167f to "finance", 167f to "pot")), WBand(54f, listOf(167f to "finance", 167f to "card")),
            WBand(74f, listOf(190f to "finance", 144f to "invest")), full(111f))
        "C", "K" -> listOf(head, WBand(191f, listOf(199f to "finance", 135f to "invest")), full(66f), WBand(88f, listOf(167f to "pot", 167f to "card")))
        "J" -> listOf(head, full(245f), WBand(100f, listOf(167f to "pot", 167f to "card")))
        else -> listOf(head, full(175f), WBand(70f, listOf(98f to "invest", 236f to "finance")), WBand(100f, listOf(167f to "pot", 167f to "card")))
    }
}

// ---------------------------------------------------------------------------------------------- drawing

private fun col(v: Long) = v.toInt()
private val INK = col(0xFFF4F2FA); private val MUTED = col(0xFFA9A6BD); private val SOFT = col(0xFFC9C6D8)
private val MINT = col(0xFF5FE6B0); private val CORAL = col(0xFFFFB4AB); private val LAV = col(0xFFC0C1FF); private val ONLAV = col(0xFF1000A9)
private val BG = col(0xFF0F1016); private val TILE = col(0x0EFFFFFF); private val HAIR = col(0x17FFFFFF); private val TRACK = col(0x1AFFFFFF)
private val HEROTEXT = col(0xFFC5B7EA)
private val CATS = listOf(0xFF5B9BFF, 0xFFFF7F4D, 0xFF35CF98, 0xFFF0B429, 0xFFF277AD, 0xFF8F8EA3).map { col(it) }
private val MED: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
private val REG: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)

/** Draws in the design's 334 x 385 units; [k] is pixels per unit. */
private class Ink(val c: Canvas, val k: Float) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private fun fill(color: Int) { p.reset(); p.isAntiAlias = true; p.style = Paint.Style.FILL; p.color = color }
    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float, color: Int) { fill(color); c.drawRoundRect(x * k, y * k, (x + w) * k, (y + h) * k, r * k, r * k, p) }
    fun rrShade(x: Float, y: Float, w: Float, h: Float, r: Float, shader: Shader) { fill(INK); p.shader = shader; c.drawRoundRect(x * k, y * k, (x + w) * k, (y + h) * k, r * k, r * k, p); p.shader = null }
    fun rrLine(x: Float, y: Float, w: Float, h: Float, r: Float, color: Int, sw: Float = 1f) {
        p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.strokeWidth = sw * k; p.color = color
        c.drawRoundRect(x * k, y * k, (x + w) * k, (y + h) * k, r * k, r * k, p)
    }
    fun dot(cx: Float, cy: Float, r: Float, color: Int) { fill(color); c.drawCircle(cx * k, cy * k, r * k, p) }
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, sw: Float = 1f, dash: FloatArray? = null) {
        p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.strokeWidth = sw * k; p.color = color; p.strokeCap = Paint.Cap.ROUND
        if (dash != null) p.pathEffect = DashPathEffect(dash.map { it * k }.toFloatArray(), 0f)
        c.drawLine(x1 * k, y1 * k, x2 * k, y2 * k, p)
    }
    /** An arc of a ring. Angles in degrees, 0 = 3 o'clock, clockwise. */
    fun arc(cx: Float, cy: Float, r: Float, sw: Float, start: Float, sweep: Float, color: Int, round: Boolean = false) {
        p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.strokeWidth = sw * k; p.color = color; p.strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT
        c.drawArc(RectF((cx - r) * k, (cy - r) * k, (cx + r) * k, (cy + r) * k), start, sweep, false, p)
    }
    fun path(path: Path, color: Int, sw: Float? = null, shader: Shader? = null) {
        p.reset(); p.isAntiAlias = true; p.color = color; p.shader = shader
        if (sw != null) { p.style = Paint.Style.STROKE; p.strokeWidth = sw * k; p.strokeJoin = Paint.Join.ROUND; p.strokeCap = Paint.Cap.ROUND } else p.style = Paint.Style.FILL
        c.drawPath(path, p); p.shader = null
    }
    private fun textPaint(size: Float, color: Int, bold: Boolean, track: Float) {
        p.reset(); p.isAntiAlias = true; p.isSubpixelText = true; p.style = Paint.Style.FILL; p.color = color; p.textSize = size * k; p.typeface = if (bold) MED else REG; p.letterSpacing = track
    }
    fun width(s: String, size: Float, bold: Boolean = false, track: Float = 0f): Float { textPaint(size, 0, bold, track); return p.measureText(s) / k }
    /** Text on baseline [y]. [align]: -1 left, 0 centre, 1 right. [maxW] > 0 shortens with an ellipsis. Returns the drawn width. */
    fun t(s: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false, align: Int = -1, maxW: Float = 0f, track: Float = 0f): Float {
        textPaint(size, color, bold, track)
        var str = s
        if (maxW > 0 && p.measureText(str) > maxW * k) {
            while (str.length > 1 && p.measureText("$str…") > maxW * k) str = str.dropLast(1)
            str = str.trimEnd() + "…"
        }
        val w = p.measureText(str)
        val sx = when (align) { 0 -> x * k - w / 2; 1 -> x * k - w; else -> x * k }
        c.drawText(str, sx, y * k, p)
        return w / k
    }
    fun cap(s: String, x: Float, y: Float, color: Int = MUTED, align: Int = -1) = t(s.uppercase(), x, y, 9.5f, color, true, align, track = 0.1f)
    fun lin(x0: Float, y0: Float, x1: Float, y1: Float, vararg colors: Int): Shader = LinearGradient(x0 * k, y0 * k, x1 * k, y1 * k, colors, null, Shader.TileMode.CLAMP)
    fun rad(cx: Float, cy: Float, r: Float, color: Int): Shader = RadialGradient(cx * k, cy * k, r * k, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
}

private fun pctText(p: Float?) = p?.let { "${Math.round(it * 100)}%" } ?: "—"
private fun Ink.shortName(s: String) = s.split(" ").firstOrNull { it.length > 3 && !it.equals("money", true) && !it.equals("to", true) } ?: s

/** Renders [style] for [d] into a bitmap of [wPx] x [hPx]. */
fun renderWidgetStyle(style: String, d: WData, wPx: Int, hPx: Int): Bitmap {
    val bmp = Bitmap.createBitmap(wPx.coerceAtLeast(1), hPx.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val k = Math.min(wPx / WidgetStyles.W, hPx / WidgetStyles.H)
    c.translate((wPx - WidgetStyles.W * k) / 2f, (hPx - WidgetStyles.H * k) / 2f)
    val g = Ink(c, k)
    with(g) {
        // ---- amounts: rupees, or a percentage when the eye is closed
        fun share(v: Double, of: Double) = if (of > 0) String.format(Locale.US, if (Math.abs(v / of) < 0.1) "%.1f%%" else "%.0f%%", v / of * 100) else "—"
        fun leftText(): String = if (!d.hide) wInr(d.left) else if (d.income > 0) (if (d.left < 0) "−" else "") + String.format(Locale.US, "%.1f%%", Math.abs(d.left) / d.income * 100) else "—"
        fun leftCap() = if (d.hide) "Left · of income" else "Left to spend"
        fun todayText(): String = if (d.hide) share(d.today, d.spent) else wInr(d.today)
        fun amt(v: Double) = if (d.hide) share(v, d.spent) else wInr(v)
        // ---- shared pieces
        fun base(glow: Int) {
            rr(0f, 0f, 334f, 385f, 28f, BG)
            when (glow) {
                1 -> rrShade(0f, 0f, 334f, 385f, 28f, rad(167f, -30f, 260f, col(0x6B7C5CFF)))
                2 -> rrShade(0f, 0f, 334f, 385f, 28f, rad(0f, 110f, 250f, col(0x557C5CFF)))
            }
            rrLine(0.5f, 0.5f, 333f, 384f, 28f, col(0x12FFFFFF))
        }
        fun header(x: Float = 12f, y: Float = 12f) {
            rrShade(x, y, 22f, 22f, 7f, lin(x, y, x + 22f, y + 22f, col(0xFF6F7CF7), col(0xFF3ECF9A)))
            val ch = Path().apply {
                moveTo((x + 6.5f) * k, (y + 12f) * k); lineTo((x + 11f) * k, (y + 7.5f) * k); lineTo((x + 15.5f) * k, (y + 12f) * k)
                moveTo((x + 6.5f) * k, (y + 16f) * k); lineTo((x + 11f) * k, (y + 11.5f) * k); lineTo((x + 15.5f) * k, (y + 16f) * k)
            }
            path(ch, col(0xFFFFFFFF), 1.9f)
            t("Zenith", x + 29f, y + 16f, 13.5f, INK, true)
            // Eye: open = rupees shown, struck through = percentages only. Then refresh.
            val ey = y + 11f; val ex = 334f - x - 191f
            dot(ex, ey, 11f, HAIR)
            path(Path().apply { moveTo((ex - 6.5f) * k, ey * k); quadTo(ex * k, (ey - 5.8f) * k, (ex + 6.5f) * k, ey * k); quadTo(ex * k, (ey + 5.8f) * k, (ex - 6.5f) * k, ey * k); close() }, SOFT, 1.4f)
            dot(ex, ey, 1.9f, SOFT)
            if (d.hide) { line(ex - 5.5f, ey + 5.5f, ex + 5.5f, ey - 5.5f, BG, 3.4f); line(ex - 5.5f, ey + 5.5f, ex + 5.5f, ey - 5.5f, SOFT, 1.4f) }
            val rx = 334f - x - 163f
            dot(rx, ey, 11f, HAIR); arc(rx, ey, 5.4f, 1.5f, -40f, 290f, SOFT, true)
            path(Path().apply { moveTo((rx + 7.6f) * k, (ey - 5.6f) * k); lineTo((rx + 7.4f) * k, (ey - 0.9f) * k); lineTo((rx + 2.9f) * k, (ey - 2.6f) * k); close() }, SOFT)
            val r = 334f - x
            rr(r - 66f, y - 1f, 66f, 24f, 12f, HAIR); t("+ Income", r - 33f, y + 15f, 11.5f, MINT, true, 0)
            rr(r - 66f - 6f - 72f, y - 1f, 72f, 24f, 12f, LAV); t("+ Expense", r - 66f - 6f - 36f, y + 15f, 11.5f, ONLAV, true, 0)
        }
        fun budgetLine(): Pair<String, String> = (d.budgetPct?.let { "${Math.round(it * 100)}% of budget" } ?: "No budget set") to "${d.daysLeft} days left"
        fun over() = (d.budgetPct ?: 0f) > 1f
        /** "120% of budget · 15 days left", centred on [cx], the first part coloured by status. */
        fun statusLine(cx: Float, y: Float, size: Float, rest: Int = HEROTEXT) {
            val (a, b) = budgetLine(); val tail = " · $b"
            val w = width(a, size, true) + width(tail, size)
            val x = cx - w / 2
            val w1 = t(a, x, y, size, if (over()) CORAL else MINT, true)
            t(tail, x + w1, y, size, rest)
        }
        fun halfRing(cx: Float, cy: Float, r: Float, sw: Float) {
            arc(cx, cy, r, sw, 180f, 180f, col(0x16FFFFFF))
            var a = 180f
            d.slices.forEachIndexed { i, s -> val sweep = 180f * s.pct; arc(cx, cy, r, sw, a, (sweep - 1.2f).coerceAtLeast(0.5f), CATS[i % CATS.size]); a += sweep }
        }
        fun donut(cx: Float, cy: Float, r: Float, sw: Float) {
            arc(cx, cy, r, sw, 0f, 360f, col(0x16FFFFFF))
            var a = -90f
            d.slices.forEachIndexed { i, s -> val sweep = 360f * s.pct; arc(cx, cy, r, sw, a, (sweep - 2f).coerceAtLeast(0.5f), CATS[i % CATS.size]); a += sweep }
        }
        /** Category names with dots, centred on [cx]. */
        fun legend(cx: Float, y: Float, n: Int, size: Float, withPct: Boolean, color: Int = SOFT) {
            val items = d.slices.take(n).mapIndexed { i, s -> Triple(i, shortName(s.name).take(9) + (if (withPct) " ${Math.round(s.pct * 100)}%" else ""), 0f) }
            val gap = 10f; val dotW = size * 0.6f + 4f
            val widths = items.map { dotW + width(it.second, size) }
            var x = cx - (widths.sum() + gap * (items.size - 1)) / 2
            items.forEachIndexed { j, it -> dot(x + size * 0.3f, y - size * 0.34f, size * 0.3f, CATS[it.first % CATS.size]); t(it.second, x + dotW, y, size, color); x += widths[j] + gap }
        }
        fun topRows(x: Float, y: Float, w: Float, size: Float, gap: Float) {
            if (d.top.isEmpty()) { t("No variable spends yet", x, y, size, MUTED, maxW = w); return }
            d.top.forEachIndexed { i, s ->
                val amt = amt(s.amount); val aw = width(amt, size, true)
                t(s.name, x, y + i * gap, size, col(0xFFD9D7E4), maxW = w - aw - 6f); t(amt, x + w, y + i * gap, size, INK, true, 1)
            }
        }
        fun sipValue() = d.sipPct?.let { (if (it < 0) "−" else "+") + String.format(Locale.US, "%.1f%%", Math.abs(it)) } ?: "—"
        fun sipColor() = if ((d.sipPct ?: 0.0) < 0) CORAL else MINT
        fun sipSub() = if (d.sipPct == null) "no funds yet" else if (d.hide) "overall" else wInr(Math.abs(d.sipGain)) + if (d.sipGain < 0) " loss" else " gain"
        fun todaySub() = if (d.todayCount == 0) "nothing yet" else "${d.todayCount} spend${if (d.todayCount == 1) "" else "s"}"
        /** SIP profit | top 2 variable | today — or the meeting alert when one is close. */
        fun strip(y: Float) {
            if (d.alertTitle != null) {
                rr(12f, y, 310f, 62f, 18f, col(0x2BC0C1FF)); rrLine(12f, y, 310f, 62f, 18f, col(0x5CC0C1FF))
                val tw = t(d.alertTime ?: "", 26f, y + 40f, 25f, LAV, true)
                t(d.alertTitle, 36f + tw, y + 29f, 14f, INK, true, maxW = 262f - tw); t(d.alertSub ?: "", 36f + tw, y + 46f, 11f, SOFT)
                return
            }
            rr(12f, y, 310f, 62f, 18f, TILE)
            line(94f, y + 1f, 94f, y + 61f, HAIR); line(246f, y + 1f, 246f, y + 61f, HAIR)
            cap("SIP profit", 22f, y + 18f); t(sipValue(), 22f, y + 39f, 17f, sipColor(), true); t(sipSub(), 22f, y + 53f, 10.5f, MUTED, maxW = 68f)
            cap("Top 2 variable", 104f, y + 18f); topRows(104f, y + 35f, 132f, 11.5f, 16f)
            cap("Today", 256f, y + 18f); t(todayText(), 256f, y + 39f, 17f, INK, true, maxW = 60f); t(todaySub(), 256f, y + 53f, 10.5f, MUTED, maxW = 60f)
        }
        fun pager(x: Float, y: Float, count: Int, pos: Int) {
            if (count > 1) (0 until count.coerceAtMost(4)).forEach { i -> dot(x - 22f - (count.coerceAtMost(4) - 1 - i) * 7f, y, 2f, if (i == pos % 4) LAV else col(0x38FFFFFF)) }
            if (count > 1) { dot(x - 9f, y, 9f, TRACK); t("›", x - 9f, y + 4f, 12f, INK, false, 0) }
        }
        fun barTile(x: Float, y: Float, label: String, gz: WGauge?, count: Int, pos: Int, empty: String, good: Boolean) {
            rr(x, y, 151f, 84f, 18f, TILE)
            cap(label, x + 11f, y + 19f); pager(x + 140f, y + 15f, count, pos)
            if (gz == null) { t(empty, x + 11f, y + 48f, 12.5f, MUTED, maxW = 129f); return }
            val color = if (good) (if (gz.pct >= 1f) MINT else MINT) else (if (gz.pct > 0.7f) CORAL else if (gz.pct > 0.3f) col(0xFFFFB95F) else MINT)
            t(gz.name, x + 11f, y + 42f, 13.5f, INK, true, maxW = 129f)
            rr(x + 11f, y + 51f, 129f, 5f, 2.5f, TRACK); rr(x + 11f, y + 51f, (129f * gz.pct.coerceIn(0.03f, 1f)), 5f, 2.5f, color)
            val pw = t(pctText(gz.pct), x + 140f, y + 72f, 10.5f, INK, true, 1)
            t(gz.line, x + 11f, y + 72f, 10.5f, MUTED, maxW = 123f - pw)
        }
        fun tiles(y: Float) {
            barTile(12f, y, "Goal pot", d.potNow, d.pots.size, d.potPos, "Add a goal in Savings", true)
            barTile(171f, y, "Credit card", d.cardNow, d.cards.size, d.cardPos, "Add a card", false)
        }
        fun ringTile(x: Float, y: Float, label: String, gz: WGauge?, count: Int, empty: String, color: Int, tint: Int) {
            rr(x, y, 151f, 74f, 20f, tint)
            arc(x + 30f, y + 37f, 16f, 4.5f, 0f, 360f, col(0x1FFFFFFF))
            if (gz != null) arc(x + 30f, y + 37f, 16f, 4.5f, -90f, 360f * gz.pct.coerceIn(0.02f, 1f), color, true)
            t(pctText(gz?.pct), x + 30f, y + 40.5f, 9.5f, INK, true, 0)
            cap(label, x + 58f, y + 24f); if (count > 1) { dot(x + 136f, y + 20f, 8f, TRACK); t("›", x + 136f, y + 24f, 11f, INK, false, 0) }
            t(gz?.name ?: empty, x + 58f, y + 42f, 12.5f, INK, true, maxW = 84f); t(gz?.line ?: "", x + 58f, y + 57f, 10.5f, MUTED, maxW = 84f)
        }
        fun lead(right1: String, right2: String, r2Color: Int = SOFT) {
            cap(leftCap(), 16f, 58f); t(leftText(), 16f, 90f, 30f, INK, true)
            val (a, _) = budgetLine()
            val w2 = width(" of budget", 10.5f); if (d.budgetPct != null) { t(" of budget", 318f, 73f, 10.5f, SOFT, false, 1); t("${Math.round(d.budgetPct * 100)}%", 318f - w2, 73f, 10.5f, if (over()) CORAL else MINT, true, 1) } else t(a, 318f, 73f, 10.5f, SOFT, false, 1)
            t(right1, 318f, 88f, 10.5f, r2Color, false, 1); if (right2.isNotEmpty()) Unit
        }
        fun bentoShell(hero: () -> Unit) {
            base(0); header(12f, 12f)
            rrShade(10f, 44f, 187f, 183f, 20f, lin(10f, 44f, 150f, 227f, col(0xFF2A1559), col(0xFF1A1240), col(0xFF131A33)))
            rrShade(10f, 44f, 187f, 183f, 20f, rad(197f, 44f, 150f, col(0x668C6EFF))); rrLine(10f, 44f, 187f, 183f, 20f, col(0x42C4A0FF))
            hero()
            rr(205f, 44f, 119f, 87.5f, 20f, col(0x1F5FE6B0)); cap("SIP profit", 217f, 68f); t(sipValue(), 217f, 96f, 22f, sipColor(), true); t(sipSub(), 217f, 113f, 10.5f, MUTED, maxW = 96f)
            rr(205f, 139.5f, 119f, 87.5f, 20f, TILE); cap("Today", 217f, 163f); t(todayText(), 217f, 191f, 22f, INK, true, maxW = 96f); t(todaySub(), 217f, 208f, 10.5f, MUTED, maxW = 96f)
            if (d.alertTitle != null) {
                rr(10f, 235f, 314f, 58f, 20f, col(0x2BC0C1FF)); rrLine(10f, 235f, 314f, 58f, 20f, col(0x5CC0C1FF))
                val tw = t(d.alertTime ?: "", 24f, 273f, 24f, LAV, true); t(d.alertTitle, 34f + tw, 262f, 14f, INK, true, maxW = 266f - tw); t(d.alertSub ?: "", 34f + tw, 279f, 11f, SOFT)
            } else {
                rr(10f, 235f, 314f, 58f, 20f, TILE); line(167f, 245f, 167f, 283f, HAIR)
                listOf(22f to 0, 179f to 1).forEach { (x, i) ->
                    cap(if (i == 0) "Top variable" else "Second", x, 252f)
                    val s = d.top.getOrNull(i)
                    t(s?.let { amt(it.amount) } ?: "—", x, 270f, 15f, INK, true); t(s?.name ?: "nothing yet", x, 284f, 10.5f, MUTED, maxW = 133f)
                }
            }
            ringTile(10f, 301f, "Goal pot", d.potNow, d.pots.size, "Add a goal", MINT, TILE)
            ringTile(173f, 301f, "Card", d.cardNow, d.cards.size, "Add a card", if ((d.cardNow?.pct ?: 0f) > 0.7f) CORAL else MINT, col(0x1AFFB4AB))
        }

        when (style) {
            "A" -> {
                base(1); header()
                halfRing(167f, 176f, 104f, 15f)
                cap(leftCap(), 167f, 120f, col(0xFFB9B1DC), 0); t(leftText(), 167f, 158f, 37f, col(0xFFFFFFFF), true, 0); statusLine(167f, 176f, 11f)
                legend(167f, 203f, 4, 10.5f, true)
                strip(219f); tiles(289f)
            }
            "K" -> bentoShell {
                cap(leftCap(), 22f, 63f, HEROTEXT)
                halfRing(103.5f, 170f, 72f, 12.5f)
                t(leftText(), 103.5f, 161f, 26f, col(0xFFFFFFFF), true, 0); statusLine(103.5f, 189f, 10f)
                legend(103.5f, 214f, 3, 9.5f, false, HEROTEXT)
            }
            "C" -> bentoShell {
                cap(leftCap(), 22f, 64f, HEROTEXT); t(leftText(), 22f, 95f, 28f, col(0xFFFFFFFF), true); t("${d.daysLeft} days left", 22f, 111f, 10.5f, HEROTEXT)
                donut(148f, 177f, 31f, 11f); t(pctText(d.budgetPct), 148f, 180f, 15f, col(0xFFFFFFFF), true, 0); t("of budget", 148f, 191f, 7f, HEROTEXT, false, 0)
            }
            "B" -> {
                base(0); header(16f, 14f)
                cap(leftCap() + " · ${d.daysLeft} days left", 16f, 66f); t(leftText(), 14f, 112f, 44f, INK, true)
                val tag = budgetLine().first; val tw = width(tag, 10.5f, true)
                rr(318f - tw - 16f, 90f, tw + 16f, 20f, 10f, if (over()) col(0x26FFB4AB) else col(0x265FE6B0)); t(tag, 310f, 104f, 10.5f, if (over()) CORAL else MINT, true, 1)
                var x = 16f
                d.slices.forEachIndexed { i, s -> val w = 302f * s.pct; rr(x, 124f, (w - 2f).coerceAtLeast(2f), 9f, 3f, CATS[i % CATS.size]); x += w }
                t(d.slices.take(5).joinToString(" · ") { shortName(it.name).take(8) + " " + Math.round(it.pct * 100) }, 16f, 149f, 10.5f, MUTED, maxW = 302f)
                val rows = listOf<Triple<String, String, Int>>(
                    Triple("SIP profit · " + (if (d.sipPct == null) "no funds" else if (d.hide) "overall" else wInr(d.sipGain)), sipValue(), sipColor()),
                    Triple("Top · " + (d.top.getOrNull(0)?.name ?: "nothing yet"), d.top.getOrNull(0)?.let { amt(it.amount) } ?: "—", INK),
                    Triple("2nd · " + (d.top.getOrNull(1)?.name ?: "nothing yet"), d.top.getOrNull(1)?.let { amt(it.amount) } ?: "—", INK),
                    Triple("Today · " + todaySub(), todayText(), INK)
                )
                var y = 161f
                rows.forEach { (k2, v, cc) -> line(16f, y, 318f, y, HAIR); val vw = t(v, 318f, y + 23f, 14f, cc, true, 1); t(k2, 16f, y + 23f, 12.5f, SOFT, maxW = 290f - vw); y += 36f }
                listOf(d.potNow to MINT, d.cardNow to CORAL).forEachIndexed { i, (gz, cc) ->
                    line(16f, y, 318f, y, HAIR)
                    t(gz?.name ?: if (i == 0) "No goal pot" else "No card", 16f, y + 23f, 12.5f, INK, true, maxW = 150f)
                    if (gz != null) { rr(206f, y + 16f, 64f, 5f, 2.5f, TRACK); rr(206f, y + 16f, 64f * gz.pct.coerceIn(0.03f, 1f), 5f, 2.5f, cc); t(pctText(gz.pct), 318f, y + 23f, 14f, INK, true, 1) }
                    if ((if (i == 0) d.pots.size else d.cards.size) > 1) { dot(190f, y + 18f, 8f, TRACK); t("›", 190f, y + 22f, 11f, INK, false, 0) }
                    y += 36f
                }
            }
            "D" -> {
                base(2); header()
                val rings = listOf(Triple(62f, col(0xFFFF8F80), d.budgetPct ?: 0f), Triple(47f, MINT, d.potNow?.pct ?: 0f), Triple(32f, LAV, d.cardNow?.pct ?: 0f))
                rings.forEach { (r, cc, pc) ->
                    arc(86f, 122f, r, 11f, 0f, 360f, (cc and 0x00FFFFFF) or 0x2E000000)
                    if (pc > 0f) arc(86f, 122f, r, 11f, -90f, 360f * pc.coerceAtMost(1f), cc, true)
                    if (pc > 1f) { // past 100%: the extra laps round again, drawn brighter with a dark edge under its tip
                        val extra = 360f * (pc - 1f).coerceAtMost(0.95f)
                        arc(86f, 122f, r, 11f, -90f + extra, 3f, col(0x99000000), true)
                        arc(86f, 122f, r, 11f, -90f, extra, (cc and 0x00FFFFFF) or col(0xFF000000), true); arc(86f, 122f, r, 4f, -90f, extra, col(0x59FFFFFF), true)
                    }
                }
                t("${d.daysLeft}", 86f, 126f, 20f, col(0xFFFFFFFF), true, 0); t("days left", 86f, 138f, 8f, col(0xFFB9B1DC), false, 0)
                val items = listOf(
                    Triple(col(0xFFFF8F80), "Budget" to pctText(d.budgetPct), if (d.budget <= 0) "not set" else if (d.spent > d.budget) "${if (d.hide) share(d.spent - d.budget, d.budget) else wInr(d.spent - d.budget)} over" else "${if (d.hide) share(d.budget - d.spent, d.budget) else wInr(d.budget - d.spent)} left"),
                    Triple(MINT, (d.potNow?.name ?: "No goal pot") to pctText(d.potNow?.pct), d.potNow?.line ?: "add one in Savings"),
                    Triple(LAV, (d.cardNow?.name ?: "No card") to pctText(d.cardNow?.pct), d.cardNow?.line ?: "add one in Credit card")
                )
                items.forEachIndexed { i, (cc, nv, sub) ->
                    val y = 88f + i * 36f
                    dot(176f, y - 4f, 4f, cc); val vw = t(nv.second, 322f, y, 13f, INK, true, 1); t(nv.first, 188f, y, 13f, INK, true, maxW = 128f - vw); t(sub, 188f, y + 14f, 10.5f, MUTED, maxW = 134f)
                }
                rr(12f, 205f, 172f, 66f, 18f, TILE); cap(leftCap(), 24f, 228f); t(leftText(), 24f, 256f, 23f, INK, true)
                rr(192f, 205f, 130f, 66f, 18f, TILE); cap("SIP profit", 204f, 228f); t(sipValue(), 204f, 256f, 23f, sipColor(), true)
                if (d.alertTitle != null) {
                    rr(12f, 279f, 310f, 94f, 18f, col(0x2BC0C1FF)); rrLine(12f, 279f, 310f, 94f, 18f, col(0x5CC0C1FF))
                    cap("Meeting", 24f, 302f, LAV); val tw = t(d.alertTime ?: "", 24f, 340f, 30f, LAV, true); t(d.alertTitle, 36f + tw, 326f, 15f, INK, true, maxW = 274f - tw); t(d.alertSub ?: "", 36f + tw, 345f, 11.5f, SOFT)
                } else { rr(12f, 279f, 310f, 94f, 18f, TILE); cap("Top variable spends", 24f, 302f); topRows(24f, 326f, 286f, 13f, 24f) }
            }
            "E" -> {
                base(2); header(16f, 14f)
                cap(leftCap(), 16f, 74f); t(leftText(), 13f, 126f, 54f, INK, true)
                val (a, b) = budgetLine(); val w1 = t(a, 16f, 146f, 12f, if (over()) CORAL else MINT, true); t(" · $b", 16f + w1, 146f, 12f, SOFT)
                line(16f, 158f, 318f, 158f, HAIR); line(16f, 216f, 318f, 216f, HAIR); line(16f, 274f, 318f, 274f, HAIR); line(167f, 158f, 167f, 274f, HAIR)
                val cells = listOf(
                    Triple("SIP profit", sipValue() to sipColor(), sipSub()), Triple("Today", todayText() to INK, todaySub()),
                    Triple("Top variable", (d.top.getOrNull(0)?.let { amt(it.amount) } ?: "—") to INK, d.top.getOrNull(0)?.name ?: "nothing yet"),
                    Triple("Second", (d.top.getOrNull(1)?.let { amt(it.amount) } ?: "—") to INK, d.top.getOrNull(1)?.name ?: "nothing yet")
                )
                cells.forEachIndexed { i, (cp, v, sub) ->
                    val x = if (i % 2 == 0) 16f else 179f; val y = 158f + (i / 2) * 58f
                    cap(cp, x, y + 18f); t(v.first, x, y + 39f, 19f, v.second, true); t(sub, x, y + 52f, 10.5f, MUTED, maxW = 136f)
                }
                listOf(d.potNow to d.pots.size, d.cardNow to d.cards.size).forEachIndexed { i, (gz, n) ->
                    val y = 284f + i * 34f
                    if (i == 1) line(16f, y, 318f, y, HAIR)
                    val end = if (n > 1) { dot(309f, y + 17f, 8f, TRACK); t("›", 309f, y + 21f, 11f, INK, false, 0); 294f } else 318f
                    val vw = t(if (i == 0) pctText(gz?.pct) else (gz?.line?.substringBefore(" ·") ?: "—"), end, y + 22f, 12.5f, INK, true, 1)
                    val nw = t(gz?.name ?: if (i == 0) "No goal pot" else "No card", 16f, y + 22f, 12.5f, INK, true, maxW = 150f)
                    val tail = if (gz == null) "" else if (i == 0) " · ${gz.line}" else gz.line.substringAfter(" · ", "").let { if (it.isBlank()) "" else " · due $it" }
                    t(tail, 16f + nw, y + 22f, 12.5f, SOFT, maxW = (end - vw - 8f - 16f - nw).coerceAtLeast(1f))
                }
            }
            "F" -> {
                base(0); header(12f, 12f)
                val bands = listOf(
                    Triple(col(0xFFFFB4AB), col(0x47FF8C78) to col(0x14FF8C78), Triple("Spend · left", leftText(), budgetLine().first to "today ${todayText()}")),
                    Triple(MINT, col(0x473ECF9A) to col(0x123ECF9A), Triple("Grow · SIP profit", sipValue(), (if (d.hide) "on money put in" else "${wInr(d.invValue)} value") to sipSub())),
                    Triple(LAV, col(0x577C70FF) to col(0x1A7C70FF), Triple("Save · ${d.potNow?.name ?: "no goal pot"}", pctText(d.potNow?.pct), (d.potNow?.line ?: "add one in Savings") to (if (d.pots.size > 1) "tap for next pot" else "")))
                )
                bands.forEachIndexed { i, (cc, grad, tx) ->
                    val y = 44f + i * 89f
                    rrShade(10f, y, 314f, 81f, 20f, lin(10f, y, 324f, y + 81f, grad.first, grad.second))
                    cap(tx.first, 24f, y + 31f, cc); t(tx.second, 24f, y + 62f, 26f, INK, true)
                    val used = width(tx.second, 26f, true)
                    t(tx.third.first, 310f, y + 38f, 11f, INK, true, 1, maxW = 262f - used); t(tx.third.second, 310f, y + 55f, 11f, col(0xFFD9D7E4), false, 1, maxW = 262f - used)
                }
                rr(10f, 311f, 153f, 62f, 16f, TILE); cap("Card · " + (d.cardNow?.name ?: "none"), 22f, 331f); t(d.cardNow?.line ?: "Add a card", 22f, 352f, 13f, INK, true, maxW = 130f)
                rr(171f, 311f, 153f, 62f, 16f, TILE); cap("Top 2 variable", 183f, 331f); topRows(183f, 348f, 130f, 11f, 15f)
            }
            "G", "H", "I" -> {
                base(1); header()
                when (style) {
                    "G" -> {
                        lead(d.overDay?.let { "passed on $it" } ?: "within budget so far", "")
                        val x0 = 16f; val x1 = 318f; val yb = 194f; val yt = 108f
                        val maxV = Math.max(d.cum.maxOrNull() ?: 1.0, d.budget).coerceAtLeast(1.0) * 1.08
                        fun xd(day: Int) = x0 + (day - 1) / (d.daysInMonth - 1).coerceAtLeast(1).toFloat() * (x1 - x0)
                        fun yv(v: Double) = (yb - v / maxV * (yb - yt)).toFloat()
                        val pts = ArrayList<Pair<Float, Float>>(); pts += xd(1) to yv(0.0)
                        d.cum.forEachIndexed { i, v -> if (i > 0) pts += xd(i + 1) to pts.last().second; pts += xd(i + 1) to yv(v) }
                        val lp = Path().apply { pts.forEachIndexed { i, (px2, py2) -> if (i == 0) moveTo(px2 * k, py2 * k) else lineTo(px2 * k, py2 * k) } }
                        val area = Path(lp).apply { lineTo(pts.last().first * k, yb * k); lineTo(x0 * k, yb * k); close() }
                        path(area, INK, null, lin(0f, yt, 0f, yb, col(0x4DC0C1FF), col(0x00C0C1FF)))
                        if (d.budget > 0) {
                            c.save(); c.clipRect(0f, 0f, 334f * k, yv(d.budget) * k); path(area, col(0x38FFB4AB)); c.restore()
                            line(x0, yv(d.budget), x1, yv(d.budget), CORAL, 1f, floatArrayOf(3f, 4f)); t(if (d.hide) "Budget" else "Budget ${wInr(d.budget)}", x1, yv(d.budget) + 12f, 9f, CORAL, true, 1)
                        }
                        path(lp, LAV, 2.2f)
                        val (lx, ly) = pts.last()
                        line(lx, ly, x1, ly, col(0x59C0C1FF), 1.5f, floatArrayOf(1f, 5f)); dot(lx, ly, 5.5f, BG); dot(lx, ly, 4f, if (over()) CORAL else LAV)
                        t("1st", x0, 208f, 9f, MUTED); t("Today", lx.coerceIn(x0 + 14f, x1 - 40f), 208f, 9f, INK, true, 0); t("${d.daysInMonth}th", x1, 208f, 9f, MUTED, false, 1)
                    }
                    "H" -> {
                        lead(if (d.hide) "share of the last 7 days" else "${wInr(d.week.sumOf { it.second })} this week", "")
                        val mx = (d.week.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1.0); val avg = d.week.sumOf { it.second } / 7
                        d.week.forEachIndexed { i, (lab, v) ->
                            val bx = 22f + i * 42f; val h = Math.max(4.0, v / mx * 62.0).toFloat(); val top = v == mx && v > 0
                            rr(bx, 190f - h, 30f, h, 7f, if (top) CORAL else if (i == 6) LAV else col(0x38FFFFFF))
                            t(if (d.hide) share(v, d.week.sumOf { it.second }) else wInr(v), bx + 15f, 190f - h - 5f, 9f, if (top || i == 6) INK else MUTED, top || i == 6, 0); t(lab, bx + 15f, 206f, 9f, if (i == 6) INK else MUTED, i == 6, 0)
                        }
                        line(16f, (190.0 - avg / mx * 62.0).toFloat(), 318f, (190.0 - avg / mx * 62.0).toFloat(), col(0x66F4F2FA), 1f, floatArrayOf(2f, 4f))
                    }
                    else -> {
                        lead("each dot is 1% of budget", "")
                        // One dot per 1% of the budget, coloured by category in order; dots past 100 are ringed.
                        val per = if (d.budget > 0) d.budget / 100.0 else (d.spent / 100.0).coerceAtLeast(1.0)
                        val amounts = d.slices.map { it.pct * d.spent }
                        val seq = ArrayList<Int>()
                        amounts.forEachIndexed { i, a -> repeat(Math.round(a / per).toInt()) { seq += i } }
                        seq.take(140).forEachIndexed { i, ci ->
                            val cx = 30.2f + (i % 20) * 14.4f; val cy = 108f + (i / 20) * 13.6f
                            dot(cx, cy, 5f, CATS[ci % CATS.size]); if (i >= 100) { p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f * k; p.color = CORAL; c.drawCircle(cx * k, cy * k, 5.6f * k, p) }
                        }
                        legend(167f, 208f, 5, 10.5f, false)
                    }
                }
                strip(219f); tiles(289f)
            }
            "J" -> {
                base(1); header()
                lead("SIP profit ${sipValue()}", "", sipColor())
                // Blocks sized by amount: the largest takes the left column, the next two the middle, the rest the right.
                val s = d.slices; val x0 = 12f; val y0 = 100f; val w = 310f; val h = 181f; val gap = 3f
                fun block(x: Float, y: Float, bw: Float, bh: Float, i: Int) {
                    if (bw <= 1f || bh <= 1f) return
                    rr(x, y, bw, bh, 6f, CATS[i % CATS.size])
                    val dark = col(0xFF0E0F15)
                    if (bh >= 34f && bw >= 44f) { t(shortName(s[i].name), x + 8f, y + bh - 22f, 10.5f, dark, true, maxW = bw - 14f); t(if (d.hide) "${Math.round(s[i].pct * 100)}%" else wInr(s[i].pct * d.spent.toDouble()), x + 8f, y + bh - 8f, 12.5f, dark, true, maxW = bw - 14f) }
                    else if (bh >= 16f && bw >= 26f) t(shortName(s[i].name), x + 5f, y + bh - 6f, 9f, dark, true, maxW = bw - 8f)
                }
                if (s.isEmpty()) t("No spending this month yet", 167f, 190f, 12f, MUTED, false, 0)
                else {
                    val a = s[0].pct; val b = s.drop(1).take(2).sumOf { it.pct.toDouble() }.toFloat(); val rest = (1f - a - b).coerceAtLeast(0f)
                    val cols = listOf(a, b, rest).filter { it > 0.001f }; val usable = w - gap * (cols.size - 1); val tot = cols.sum()
                    val wa = usable * a / tot; val wb = usable * b / tot; val wc = usable * rest / tot
                    block(x0, y0, wa, h, 0)
                    val mid = s.drop(1).take(2); var y = y0
                    mid.forEachIndexed { j, m -> val bh = (h - gap * (mid.size - 1)) * (m.pct / b.coerceAtLeast(0.0001f)); block(x0 + wa + gap, y, wb, bh, j + 1); y += bh + gap }
                    val right = s.drop(3); y = y0
                    right.forEachIndexed { j, m -> val bh = (h - gap * (right.size - 1)) * (m.pct / rest.coerceAtLeast(0.0001f)); block(x0 + wa + wb + gap * 2, y, wc, bh, j + 3); y += bh + gap }
                }
                tiles(289f)
            }
        }
    }
    return bmp
}
