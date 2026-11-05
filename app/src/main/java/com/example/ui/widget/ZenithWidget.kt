package com.example.ui.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.RemoteViews
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity as actionStartIntent
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.FinanceApplication
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** One slice of this month's spending. */
private data class Slice(val name: String, val pct: Float, val overBudget: Boolean)

/** One meeting row: "21:00  Eligo Project  Today". */
private data class EventRow(val day: String, val time: String, val title: String, val today: Boolean, val dayIdx: Int)

private enum class DueKind { LATE, TODAY, LATER, NONE }

/** One task row: title plus a short due tag ("2d late", "Today", "Thu"). */
private data class TaskRow(val title: String, val tag: String, val kind: DueKind)

/** Everything the widget shows — percentages only, never amounts. */
private data class Pulse(
    val budgetUsed: Float?,   // month spend / monthly budget (or income when no budget)
    val planIsIncome: Boolean,
    val todayUsed: Float?,    // today's spend / today's allowance
    val monthElapsed: Float,  // share of the month gone by
    val incomeSpent: Float?,  // month spend / month income
    val month: String,
    val slices: List<Slice>,  // share of spending per category
    val slicesLabel: String,  // which month the breakdown covers
    val events: List<EventRow>,
    val tasks: List<TaskRow>,    // open tasks, nearest due date first
    val updatedAt: String,
    val alert: MeetingAlertInfo?,  // the next meeting, when it is close — shown above everything else
    val taskAlert: TaskAlertInfo?, // the most urgent due task — the top card when no meeting is close, else a slim line under it
)

/** Zenith palette (same tokens as the app and web). */
private class Pal(val dark: Boolean) {
    val ink = Color(if (dark) 0xFFE3E1E9 else 0xFF1A1B21)
    val ink2 = Color(if (dark) 0xFFC7C4D7 else 0xFF464554)
    val muted = Color(if (dark) 0xFF908FA0 else 0xFF777586)
    val accent = Color(if (dark) 0xFFC0C1FF else 0xFF494BD6)
    val onAccent = Color(if (dark) 0xFF1000A9 else 0xFFFFFFFF)
    val good = Color(if (dark) 0xFF4EDEA3 else 0xFF006C49)
    val bad = Color(if (dark) 0xFFFFB4AB else 0xFFBA1A1A)
    val warn = Color(if (dark) 0xFFFFB95F else 0xFF8C5A00)
    val track = Color(if (dark) 0xFF2E2F37 else 0xFFE6E5EF)
    val chip = Color(if (dark) 0xFF292A2F else 0xFFEEEDF6)
    /** Fill of the rounded cards that hold each section: the text colour at 5% opacity. */
    val panel = Color(if (dark) 0x0DE3E1E9 else 0x0D1A1B21)
    /** Background of the small "Fri" / "Thu" due tags. */
    val pillBg = Color(if (dark) 0x26E3E1E9 else 0x1A1A1B21)
    /** A step stronger, for chips that sit on a card. */
    val panel2 = Color(if (dark) 0x14E3E1E9 else 0x101A1B21)
    /** Opaque stand-in for the card colour (used where a see-through fill would show what is under it, like the task ring). */
    val panelSolid = Color(if (dark) 0xFF212227 else 0xFFF6F5FB)
    val onWarn = Color(if (dark) 0xFF3A2500 else 0xFFFFFFFF)
    val onBad = Color(if (dark) 0xFF690005 else 0xFFFFFFFF)
    val cats = (if (dark) listOf(0xFF3987E5, 0xFFD95926, 0xFF199E70, 0xFFC98500, 0xFFD55181, 0xFF9085E9)
    else listOf(0xFF2A78D6, 0xFFEB6834, 0xFF1BAF7A, 0xFFEDA100, 0xFFE87BA4, 0xFF6250D6)).map { Color(it) }
    fun cat(i: Int) = cats[i % cats.size]
    /** Colour for a "used" percentage: calm → amber → red. */
    fun level(p: Float) = when { p > 1f -> bad; p > 0.85f -> warn; else -> good }
}

class ZenithWidget : GlanceAppWidget() {

    companion object {
        /** Re-render every placed Zenith widget (after data or theme changes). */
        suspend fun refreshAll(context: Context) {
            WidgetTick.bump()
            GlanceAppWidgetManager(context).getGlanceIds(ZenithWidget::class.java).forEach { ZenithWidget().update(context, it) }
        }
    }

    // Exact = one render for the widget's real size, so the chart bitmaps are sent only once.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Everything the widget shows is read here, and read again every time the app asks for a refresh.
        // (Glance can keep a widget's composition alive for a short while after an update, and then
        // update() only recomposes — it would not re-run this function, so a tap on Dismiss would not redraw.)
        val firstTick = WidgetTick.flow.value
        val first = buildShown(context)
        provideContent {
            val tick by WidgetTick.flow.collectAsState()
            val shown by produceState(first, tick) {
                if (tick != firstTick) value = withContext(Dispatchers.IO) { buildShown(context) }
            }
            WidgetContent(shown.pulse, shown.pal, shown.bg, shown.donut, shown.countdown)
        }
    }

    private class Shown(val pulse: Pulse, val pal: Pal, val bg: Bitmap, val donut: Bitmap, val countdown: RemoteViews?)

    private suspend fun buildShown(context: Context): Shown {
        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = when (prefs.getInt("theme_mode", 0)) { 1 -> false; 2 -> true; else -> systemDark }
        val pal = Pal(dark)
        val pulse = loadPulse(context)
        val countdown = when {
            pulse.alert != null -> countdownViews(context, pulse.alert.event.start, pulse.alert.tone, pal)
            pulse.taskAlert?.task?.hasTime == true -> countdownViews(context, pulse.taskAlert.task.dueMs, pulse.taskAlert.tone, pal)
            else -> null
        }
        MeetingAlarms.scheduleNext(context)
        return Shown(pulse, pal, cardBitmap(dark), donutBitmap(context, pulse, pal), countdown)
    }

    private suspend fun loadPulse(context: Context): Pulse {
        val repo = (context.applicationContext as FinanceApplication).repository
        val cal = Calendar.getInstance()
        val month = cal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US) ?: ""
        val year = cal.get(Calendar.YEAR)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)

        val expenses = repo.allExpenses.first()
        val incomes = repo.allIncomes.first()
        val budgets = repo.allCategoryBudgets.first()

        val monthExp = expenses.filter { it.month.equals(month, true) && it.year == year }
        val monthSpent = monthExp.sumOf { it.amount }
        val monthIncome = incomes.filter { it.month.equals(month, true) && it.year == year }.sumOf { it.amount }
        val spentToday = expenses.filter { it.date == today }.sumOf { it.amount }
        val budgetTotal = budgets.sumOf { it.budgetAmount }
        val plan = if (budgetTotal > 0) budgetTotal else monthIncome

        // Today's allowance = what was left this morning, spread over the remaining days.
        val allowance = if (plan > 0) (plan - (monthSpent - spentToday)) / (daysInMonth - dayOfMonth + 1) else 0.0

        val budgetByCat = budgets.associate { it.category to it.budgetAmount }
        // Breakdown covers this month only; with no spending yet the section is hidden and the next one moves up.
        val breakExp = monthExp
        val breakLabel = "this month"
        val breakTotal = breakExp.sumOf { it.amount }
        val byCat = breakExp.groupBy { it.category }.mapValues { (_, xs) -> xs.sumOf { it.amount } }.toList().sortedByDescending { it.second }
        val top = byCat.take(5)
        val rest = byCat.drop(5).sumOf { it.second }
        val slices = (top.map { (c, v) -> Slice(c, (v / breakTotal).toFloat(), (budgetByCat[c] ?: 0.0).let { b -> b > 0 && v > b }) } +
            (if (rest > 0) listOf(Slice("Other", (rest / breakTotal).toFloat(), false)) else emptyList()))

        // Upcoming meetings come from the cache the app and the background sync keep up to date.
        // The one that is about to start becomes the alert at the top, so it is left out of the list below.
        val now = System.currentTimeMillis()
        val cached = WidgetEventCache.load(context)
        val alert = MeetingAlert.pick(cached, WidgetEventCache.dismissed(context), now)
        val events = cached
            .filter { it.end > now && !it.declined && it.id != alert?.event?.id }
            .sortedBy { it.start }
            .map { e ->
                val day = dayLabel(e.start)
                EventRow(day, if (e.allDay) "All day" else SimpleDateFormat("HH:mm", Locale.US).format(Date(e.start)), e.title, day == "Today", dayIndex(e.start))
            }

        // Open tasks: nearest due date first, then highest priority.
        val allTasks = repo.allTasks.first()
        val widgetTasks = allTasks.mapNotNull { TaskAlert.toWidget(it) }
        TaskAlert.remember(context, widgetTasks)
        val taskAlert = TaskAlert.pick(widgetTasks, TaskAlert.dismissed(context), now)
        // The alerted task is left out of the list (it is already the card above) — unless it is the only open task,
        // so the section never looks empty while a task is due.
        val open = allTasks.filter { it.status != "Completed" }
        val tasks = open
            .filter { TaskAlert.idOf(it) != taskAlert?.task?.id }
            .ifEmpty { open }
            .sortedWith(compareBy<com.example.data.model.Task>({ it.dueDate.ifBlank { "9999" } }, { -it.priority }))
            .map { t ->
                val title = if (t.projectName.isNotBlank()) "${t.projectName} / ${t.title}" else t.title
                val dayMs = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(t.dueDate)?.time }.getOrNull()
                when {
                    dayMs == null -> TaskRow(title, t.status.lowercase(), DueKind.NONE)
                    t.dueDate < today -> {
                        val late = ((startOfDay(System.currentTimeMillis()) - dayMs) / 86_400_000L).toInt().coerceAtLeast(1)
                        TaskRow(title, "${late}d late", DueKind.LATE)
                    }
                    t.dueDate == today -> TaskRow(title, if (t.dueTime.isNotBlank()) t.dueTime else "Today", DueKind.TODAY)
                    else -> TaskRow(title, dayLabel(dayMs), DueKind.LATER)
                }
            }

        return Pulse(
            budgetUsed = if (plan > 0) (monthSpent / plan).toFloat() else null,
            planIsIncome = budgetTotal <= 0,
            todayUsed = if (allowance > 0) (spentToday / allowance).toFloat() else if (spentToday > 0) 2f else null,
            monthElapsed = dayOfMonth.toFloat() / daysInMonth,
            incomeSpent = if (monthIncome > 0) (monthSpent / monthIncome).toFloat() else null,
            month = month,
            slices = slices,
            slicesLabel = breakLabel,
            events = events,
            tasks = tasks,
            updatedAt = SimpleDateFormat("HH:mm", Locale.US).format(Date()),
            alert = alert,
            taskAlert = taskAlert,
        )
    }

    /** Soft green/indigo "fade" background (tiny on purpose — widget updates have a ~1 MB limit). */
    private fun cardBitmap(dark: Boolean): Bitmap {
        val w = 96; val h = 96
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (dark) { p.color = 0xFF1A1B21.toInt(); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p) }
        else {
            p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(0xFFFFFFFF.toInt(), 0xFFEFEDFF.toInt(), 0xFFE6F8F0.toInt()), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        }
        p.shader = RadialGradient(w.toFloat(), 0f, w * 0.8f, if (dark) 0x2E4EDEA3 else 0x3800A572, 0x004EDEA3, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = RadialGradient(0f, h.toFloat(), w * 0.8f, if (dark) 0x2AC0C1FF else 0x33494BD6, 0x00494BD6, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        return bmp
    }

    /** Donut of where this month's money went, with "% of budget used" in the centre — drawn in Geist. */
    private fun donutBitmap(context: Context, p: Pulse, pal: Pal): Bitmap {
        val s = 300
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val stroke = 34f
        val rect = RectF(stroke / 2 + 4, stroke / 2 + 4, s - stroke / 2 - 4, s - stroke / 2 - 4)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.BUTT }
        ring.color = pal.track.toArgb()
        c.drawArc(rect, 0f, 360f, false, ring)
        var start = -90f
        val gap = if (p.slices.size > 1) 2.5f else 0f
        p.slices.forEachIndexed { i, sl ->
            val sweep = sl.pct * 360f
            ring.color = (if (sl.name == "Other") pal.muted else pal.cat(i)).toArgb()
            if (sweep - gap > 0.5f) c.drawArc(rect, start + gap / 2, sweep - gap, false, ring)
            start += sweep
        }
        val semi = ResourcesCompat.getFont(context, R.font.geist_600) ?: Typeface.DEFAULT_BOLD
        val reg = ResourcesCompat.getFont(context, R.font.geist_400) ?: Typeface.DEFAULT
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        val big = p.budgetUsed?.let { "${(it * 100).roundToInt()}%" } ?: "—"
        text.typeface = semi; text.textSize = 61f; text.letterSpacing = -0.03f
        text.color = (p.budgetUsed?.let { if (it > 1f) pal.bad else pal.ink } ?: pal.ink).toArgb()
        c.drawText(big, s / 2f, s / 2f + 14f, text)
        text.typeface = reg; text.textSize = 23f; text.letterSpacing = 0.02f; text.color = pal.muted.toArgb()
        c.drawText(if (p.planIsIncome) "of income spent" else "of budget used", s / 2f, s / 2f + 46f, text)
        return bmp
    }
}

// ---------------------------------------------------------------- UI

private val Sans = FontFamily.SansSerif

private fun open(mode: String, tab: Int): Action = actionStartActivity<com.example.MainActivity>(
    actionParametersOf(
        ActionParameters.Key<String>("nav_mode") to mode,
        ActionParameters.Key<Int>("target_tab") to tab
    )
)

private fun startOfDay(ms: Long): Long =
    Calendar.getInstance().apply { timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

/** "Today", "Tomorrow", "Thu" (within a week) or "12 Nov". */
/** Whole days from today to [ms]'s day (0 = today). */
private fun dayIndex(ms: Long): Int = Math.round((startOfDay(ms) - startOfDay(System.currentTimeMillis())) / 86_400_000.0).toInt()

private fun dayLabel(ms: Long): String {
    val diff = dayIndex(ms)
    return when (diff) {
        0 -> "Today"; 1 -> "Tomorrow"
        in 2..6 -> SimpleDateFormat("EEE", Locale.US).format(Date(ms))
        else -> SimpleDateFormat("d MMM", Locale.US).format(Date(ms))
    }
}

private fun pct(v: Float?) = v?.let { "${(it * 100).roundToInt()}%" } ?: "—"

// ---------------------------------------------------------------- layout
//
// Size tiers (dp, measured on the phone: 4 columns ≈ 401 wide; 1 row ≈ 96 tall, 2 ≈ 218, 3 ≈ 340, 4 ≈ 462, 6 ≈ 706):
//  • narrow (< 230 wide)  → compact column: alert, donut, quick-add buttons.
//  • wide                 → header (with + Expense / + Income / refresh), then the alert, then the lists.
//      – alert: the larger card from 400 dp tall, a single row below that
//      – lists: donut tile on the left, calendar and tasks tiles on the right; rows are counted from the height left
//      – too short for the lists → one summary row; shorter still → the alert (or header) alone.

@Composable
private fun WidgetContent(p: Pulse, pal: Pal, bg: Bitmap, donut: Bitmap, countdown: RemoteViews?) {
    val size = LocalSize.current
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(22.dp)
            .background(ImageProvider(bg), contentScale = ContentScale.FillBounds)
            .clickable(open("FINANCE", 2))
            .padding(16.dp)
    ) {
        if (size.width >= 230.dp) DenseLayout(p, pal, donut, countdown, size.width.value - 32f, size.height.value - 32f)
        else NarrowLayout(p, pal, donut, countdown, size.height.value)
    }
}

@Composable
private fun topAlert(p: Pulse, compact: Boolean): CardData? = when {
    p.alert != null -> meetingCard(p.alert, compact)
    p.taskAlert != null -> taskCard(p.taskAlert, compact)
    else -> null
}

/** Two-column widgets: the alert (short buttons), the donut and the two quick-add buttons. */
@Composable
private fun NarrowLayout(p: Pulse, pal: Pal, donut: Bitmap, countdown: RemoteViews?, fullHeight: Float) {
    val card = topAlert(p, compact = true)
    val tight = card != null && fullHeight < 190f
    val room = fullHeight - 134f - (if (card != null) 104f else 0f)
    Column(modifier = GlanceModifier.fillMaxSize()) {
        if (!tight) { Header(p, pal, pills = false, short = true); Spacer(GlanceModifier.height(12.dp)) }
        if (card != null) { AlertCard(card, pal, countdown, compact = true); Spacer(GlanceModifier.height(12.dp)) }
        if (!tight && (card == null || room >= 90f)) {
            Image(ImageProvider(donut), contentDescription = "Budget used ${pct(p.budgetUsed)}", modifier = GlanceModifier.size(if (fullHeight >= 230f) 120.dp else 76.dp))
        }
        Spacer(GlanceModifier.defaultWeight())
        if (!tight) QuickAdd(pal, compact = true)
    }
}

/** Four-column widgets. [w] and [h] are the usable width and height (padding already removed). */
@Composable
private fun DenseLayout(p: Pulse, pal: Pal, donut: Bitmap, countdown: RemoteViews?, w: Float, h: Float) {
    // 4×5 and taller: the full "one breakdown" layout.
    if (h >= 520f) { TallLayout(p, pal, donut, countdown, w, h); return }
    val big = h >= 400f
    val card = topAlert(p, compact = !big)
    val slim = if (p.alert != null && p.taskAlert != null && big) p.taskAlert else null
    // With an alert on a very short widget (4×1) the alert is all there is room for.
    // Nothing urgent and room for it: the calm overview (donut card + calendar + tasks).
    if (card == null && h - 40f >= 250f) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            Header(p, pal, pills = true, short = w < 360f)
            Spacer(GlanceModifier.height(8.dp))
            NoAlertBody(p, pal, donut, w, h - 40f)
        }
        return
    }
    val showHeader = card == null || h >= 120f
    var gridH = h - (if (showHeader) 40f else 0f) - (if (card != null) (if (big) 122f else 64f) + 8f else 0f) - (if (slim != null) 42f else 0f)
    if (!showHeader) gridH = 0f

    Column(modifier = GlanceModifier.fillMaxSize()) {
        if (showHeader) { Header(p, pal, pills = true, short = w < 360f); Spacer(GlanceModifier.height(8.dp)) }
        if (card != null) {
            if (big) AlertCard(card, pal, countdown, compact = false, footer = false) else AlertRow(card, pal, countdown)
            Spacer(GlanceModifier.height(8.dp))
        }
        if (slim != null) { TaskSlim(slim, pal); Spacer(GlanceModifier.height(8.dp)) }
        when {
            gridH >= 110f -> Grid(p, pal, donut, w, gridH)
            gridH >= 50f -> SummaryRow(p, pal, donut)
        }
    }
}

/** Donut tile on the left, calendar and tasks on the right. */
@Composable
private fun Grid(p: Pulse, pal: Pal, donut: Bitmap, w: Float, gridH: Float) {
    val leftW = (w * 0.42f).coerceIn(130f, 170f)
    Row(modifier = GlanceModifier.fillMaxWidth().height(gridH.dp)) {
        DonutTile(p, pal, donut, leftW, gridH)
        Spacer(GlanceModifier.width(8.dp))
        ListsColumn(p, pal, gridH, GlanceModifier.defaultWeight())
    }
}

private val RowH = 22f

@Composable
private fun DonutTile(p: Pulse, pal: Pal, donut: Bitmap, width: Float, gridH: Float) {
    val inner = gridH - 20f
    val d = (inner * 0.45f).coerceIn(60f, 112f)
    var room = inner - d - 8f
    val legendH = 17f
    val total = p.slices.size
    var legend = minOf(total, 3, (room / legendH).toInt().coerceAtLeast(0))
    room -= legend * legendH
    // The two stat bars come once the first three categories fit; extra categories fill what is left.
    val stats = legend >= minOf(total, 3) && room >= 68f
    if (stats) room -= 68f
    legend += minOf(total - legend, (room / legendH).toInt().coerceAtLeast(0))
    Column(
        modifier = GlanceModifier.width(width.dp).fillMaxHeight().cornerRadius(16.dp).background(ColorProvider(pal.panel))
            .padding(horizontal = 12.dp, vertical = 10.dp).clickable(open("FINANCE", 2)),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(ImageProvider(donut), contentDescription = "Budget used ${pct(p.budgetUsed)}", modifier = GlanceModifier.size(d.dp))
        if (legend > 0) {
            Spacer(GlanceModifier.height(8.dp))
            Column(modifier = GlanceModifier.fillMaxWidth()) { p.slices.take(legend).forEachIndexed { i, sl -> LegendLine(i, sl, pal) } }
        }
        if (stats) {
            Spacer(GlanceModifier.height(8.dp))
            Stat("Month gone by", p.monthElapsed, pal, neutral = true)
            Spacer(GlanceModifier.height(8.dp))
            Stat("Income spent", p.incomeSpent, pal)
        }
    }
}

@Composable
private fun LegendLine(i: Int, sl: Slice, pal: Pal, modifier: GlanceModifier = GlanceModifier.fillMaxWidth(), rowH: Float = 17f, fontSize: Float = 12f) {
    Row(modifier = modifier.height(rowH.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.size(8.dp).cornerRadius(3.dp).background(ColorProvider(if (sl.name == "Other") pal.muted else pal.cat(i)))) {}
        Spacer(GlanceModifier.width(6.dp))
        Text(sl.name, style = TextStyle(color = ColorProvider(pal.ink2), fontSize = fontSize.sp, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        if (sl.overBudget) { Spacer(GlanceModifier.width(4.dp)); Pill("Over", pal.warn, pal.warn.copy(alpha = 0.22f)) }
        Spacer(GlanceModifier.width(4.dp))
        Text(pct(sl.pct), style = TextStyle(color = ColorProvider(pal.ink), fontSize = fontSize.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
    }
}

/** Calendar and tasks tiles; the rows that fit are counted from the height, tasks give way first. */
@Composable
private fun ListsColumn(p: Pulse, pal: Pal, gridH: Float, modifier: GlanceModifier) {
    val overhead = 40f; val gap = 8f
    var showE = p.events.isNotEmpty(); var showT = p.tasks.isNotEmpty()
    fun rowsFor(tiles: Int) = ((gridH - overhead * tiles - gap * (tiles - 1)) / RowH).toInt()
    if (showE && showT && rowsFor(2) < 2) showT = false
    val tiles = (if (showE) 1 else 0) + (if (showT) 1 else 0)
    val cap = if (tiles == 0) 0 else rowsFor(tiles).coerceAtMost(8)   // a Glance column holds at most 10 children
    var nc = 0; var nt = 0
    when {
        showE && showT -> {
            nt = minOf(p.tasks.size, maxOf(1, Math.round(cap * 0.4f)))
            nc = minOf(p.events.size, cap - nt)
            nt = minOf(p.tasks.size, cap - nc)   // meetings that do not need their share go to the tasks
        }
        showE -> nc = minOf(p.events.size, cap)
        showT -> nt = minOf(p.tasks.size, cap)
    }
    val late = p.tasks.count { it.kind == DueKind.LATE }
    Column(modifier = modifier.fillMaxHeight()) {
        if (nc > 0) {
            Tile(pal, open("CALENDAR", 13)) {
                TileHead("Calendar", if (p.events.size > nc) "+${p.events.size - nc} more" else "next up", pal)
                p.events.take(nc).forEachIndexed { i, e -> EventLine(e, pal, first = i == 0 && e.today) }
            }
        }
        if (nc > 0 && nt > 0) Spacer(GlanceModifier.height(gap.dp))
        if (nt > 0) {
            Tile(pal, open("TASKS", 8)) {
                TileHead("Tasks", "${p.tasks.size} open" + if (late > 0) " · $late late" else "", pal)
                p.tasks.take(nt).forEach { TaskLine(it, pal) }
            }
        }
        if (tiles == 0) {
            Tile(pal, null) {
                Text("Nothing coming up", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 12.sp, fontFamily = Sans), maxLines = 1)
            }
        }
    }
}

@Composable
private fun Tile(pal: Pal, action: Action?, content: @Composable () -> Unit) {
    Column(
        modifier = GlanceModifier.fillMaxWidth().cornerRadius(16.dp).background(ColorProvider(pal.panel)).padding(horizontal = 12.dp, vertical = 10.dp)
            .let { if (action != null) it.clickable(action) else it }
    ) { content() }
}

@Composable
private fun TileHead(label: String, meta: String, pal: Pal, size: Float = 10f, strong: Boolean = false) {
    Row(modifier = GlanceModifier.fillMaxWidth().height((size + 4f).dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label.uppercase(), style = TextStyle(color = ColorProvider(if (strong) pal.ink2 else pal.muted), fontSize = size.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        Text(meta, style = TextStyle(color = ColorProvider(pal.muted), fontSize = size.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal, fontFamily = Sans), maxLines = 1)
    }
    Spacer(GlanceModifier.height(6.dp))
}

@Composable
private fun EventLine(e: EventRow, pal: Pal, first: Boolean) {
    Row(modifier = GlanceModifier.fillMaxWidth().height(RowH.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            e.time, style = TextStyle(color = ColorProvider(if (first) pal.accent else pal.ink), fontSize = if (e.time == "All day") 10.sp else 12.5.sp, fontWeight = FontWeight.Bold, fontFamily = Sans),
            maxLines = 1, modifier = GlanceModifier.width(42.dp)
        )
        Text(e.title, style = TextStyle(color = ColorProvider(pal.ink), fontSize = 12.5.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        Spacer(GlanceModifier.width(6.dp))
        Text(e.day, style = TextStyle(color = ColorProvider(pal.muted), fontSize = 11.sp, fontFamily = Sans), maxLines = 1)
    }
}

@Composable
private fun TaskLine(t: TaskRow, pal: Pal) {
    val (fg, bg) = when (t.kind) {
        DueKind.LATE -> pal.bad to pal.bad.copy(alpha = 0.2f)
        DueKind.TODAY -> pal.warn to pal.warn.copy(alpha = 0.22f)
        else -> pal.ink2 to pal.pillBg
    }
    val ring =when (t.kind) { DueKind.LATE -> pal.bad; DueKind.TODAY -> pal.warn; else -> pal.muted }
    Row(modifier = GlanceModifier.fillMaxWidth().height(RowH.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.size(12.dp).cornerRadius(6.dp).background(ColorProvider(ring)), contentAlignment = Alignment.Center) {
            Box(GlanceModifier.size(7.dp).cornerRadius(4.dp).background(ColorProvider(pal.panelSolid))) {}
        }
        Spacer(GlanceModifier.width(8.dp))
        Text(t.title, style = TextStyle(color = ColorProvider(pal.ink), fontSize = 12.5.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        Spacer(GlanceModifier.width(6.dp))
        Pill(t.tag, fg, bg)
    }
}

@Composable
private fun Pill(text: String, fg: Color, bg: Color) {
    Box(modifier = GlanceModifier.cornerRadius(8.dp).background(ColorProvider(bg)).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text(text, style = TextStyle(color = ColorProvider(fg), fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
    }
}

// ---------------------------------------------------------------- tall layout (4×5 and taller)
//
// "One breakdown" Option A: header, the alert (when there is one), a single breakdown card (donut with the
// category list beside it, then three stat chips), a calendar timeline next to a tasks tile, and the two
// quick-add buttons at the bottom.

private const val TimelineH = 48f   // 36 dp of text plus the 12 dp gap between entries, as in the design

@Composable
private fun TallLayout(p: Pulse, pal: Pal, donut: Bitmap, countdown: RemoteViews?, w: Float, h: Float) {
    val card = topAlert(p, compact = false)
    val slim = if (p.alert != null && p.taskAlert != null) p.taskAlert else null
    val d = if (card == null) 132f else 124f
    val legendMax = if (card == null) p.slices.size else minOf(p.slices.size, 4)
    val legendH = legendMax * 27f + (if (p.slices.size > legendMax) 16f else 0f)
    val breakdownH = 24f + 23f + maxOf(d, legendH) + 12f + 52f + 6f
    val fixed = 44f + (if (card != null) 130f else 0f) + (if (slim != null) 42f else 0f) + breakdownH + 8f + 8f + 40f
    val pairH = (h - fixed).coerceAtLeast(0f)

    Column(modifier = GlanceModifier.fillMaxSize()) {
        Header(p, pal, pills = false, short = false, subSp = 12f)
        Spacer(GlanceModifier.height(8.dp))
        if (card != null) { AlertCard(card, pal, countdown, compact = false, footer = false); Spacer(GlanceModifier.height(8.dp)) }
        if (slim != null) { TaskSlim(slim, pal); Spacer(GlanceModifier.height(8.dp)) }
        BreakdownCard(p, pal, donut, d, legendMax)
        if (pairH >= 100f) {
            Spacer(GlanceModifier.height(8.dp))
            Row(modifier = GlanceModifier.fillMaxWidth().height(pairH.dp)) {
                CalendarTall(p, pal, (w - 8f) * 0.59f, pairH)
                Spacer(GlanceModifier.width(8.dp))
                TasksTall(p, pal, pairH, GlanceModifier.defaultWeight())
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        QuickAdd(pal, compact = false)
    }
}

/** Donut on the left with the category list beside it, then the three stats as chips. */
@Composable
private fun BreakdownCard(p: Pulse, pal: Pal, donut: Bitmap, d: Float, legendMax: Int) {
    Column(
        modifier = GlanceModifier.fillMaxWidth().cornerRadius(18.dp).background(ColorProvider(pal.panel)).padding(12.dp).clickable(open("FINANCE", 2))
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth().height(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("WHERE IT WENT", style = TextStyle(color = ColorProvider(pal.ink2), fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            Text(p.slicesLabel, style = TextStyle(color = ColorProvider(pal.muted), fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
        }
        Spacer(GlanceModifier.height(8.dp))
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(donut), contentDescription = "Budget used ${pct(p.budgetUsed)}", modifier = GlanceModifier.size(d.dp))
            Spacer(GlanceModifier.width(16.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                // Rows are 27 dp tall with the text centred (22 dp + 5 dp gap) — a Glance column holds at most 10 children, so no spacers.
                p.slices.take(legendMax).forEachIndexed { i, sl ->
                    LegendLine(i, sl, pal, GlanceModifier.fillMaxWidth(), 27f, 13f)
                }
                if (p.slices.size > legendMax) {
                    Text("+${p.slices.size - legendMax} more", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 11.sp, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.height(16.dp))
                }
            }
        }
        Spacer(GlanceModifier.height(12.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            StatChip("Today", p.todayUsed, pal, GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(8.dp))
            StatChip("Month gone", p.monthElapsed, pal, GlanceModifier.defaultWeight(), neutral = true)
            Spacer(GlanceModifier.width(8.dp))
            StatChip("Income spent", p.incomeSpent, pal, GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun StatChip(label: String, value: Float?, pal: Pal, modifier: GlanceModifier, neutral: Boolean = false) {
    Column(modifier = modifier.cornerRadius(12.dp).background(ColorProvider(pal.panel2)).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(label.uppercase(), style = TextStyle(color = ColorProvider(pal.muted), fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
        Text(pct(value), style = TextStyle(color = ColorProvider(if (value != null && !neutral && value > 1f) pal.bad else pal.ink), fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
    }
}

/** Calendar as a timeline: a dot per meeting joined by a line, the next one highlighted. */
@Composable
private fun CalendarTall(p: Pulse, pal: Pal, width: Float, h: Float) {
    val n = minOf(p.events.size, ((h - 24f - 21f) / TimelineH).toInt().coerceIn(0, 10))
    Column(
        modifier = GlanceModifier.width(width.dp).fillMaxHeight().cornerRadius(18.dp).background(ColorProvider(pal.panel))
            .padding(12.dp).clickable(open("CALENDAR", 13))
    ) {
        TileHead("Calendar", if (p.events.size > n && n > 0) "+${p.events.size - n} more" else "next up", pal, 11f, true)
        if (n == 0) {
            Text("Nothing coming up", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 12.sp, fontFamily = Sans), maxLines = 1)
        } else {
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                p.events.take(n).forEachIndexed { i, e -> TimelineItem(e, pal, first = i == 0, last = i == n - 1) }
            }
        }
    }
}

@Composable
private fun TimelineItem(e: EventRow, pal: Pal, first: Boolean, last: Boolean) {
    Row(modifier = GlanceModifier.fillMaxWidth().height(TimelineH.dp)) {
        Column(modifier = GlanceModifier.width(14.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(GlanceModifier.height(2.dp))
            if (first) {
                Box(GlanceModifier.size(14.dp).cornerRadius(7.dp).background(ColorProvider(pal.accent.copy(alpha = 0.25f))), contentAlignment = Alignment.Center) {
                    Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(ColorProvider(pal.accent))) {}
                }
            } else {
                Box(GlanceModifier.size(10.dp).cornerRadius(5.dp).background(ColorProvider(pal.muted)), contentAlignment = Alignment.Center) {
                    Box(GlanceModifier.size(5.dp).cornerRadius(3.dp).background(ColorProvider(pal.panelSolid))) {}
                }
            }
            if (!last) Box(GlanceModifier.width(2.dp).defaultWeight().cornerRadius(1.dp).background(ColorProvider(pal.track))) {}
        }
        Spacer(GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            Text("${e.day} · ${e.time}", style = TextStyle(color = ColorProvider(if (first) pal.accent else pal.muted), fontSize = 11.sp, fontWeight = if (first) FontWeight.Bold else FontWeight.Normal, fontFamily = Sans), maxLines = 1)
            Text(e.title, style = TextStyle(color = ColorProvider(pal.ink), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
        }
    }
}

/** A task as the tall tile shows it: title on the left, due tag on the right (no ring). */
@Composable
private fun TaskNameLine(t: TaskRow, pal: Pal) {
    val (fg, bg) = when (t.kind) {
        DueKind.LATE -> pal.bad to pal.bad.copy(alpha = 0.2f)
        DueKind.TODAY -> pal.warn to pal.warn.copy(alpha = 0.22f)
        else -> pal.ink2 to pal.pillBg
    }
    Row(modifier = GlanceModifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t.title, style = TextStyle(color = ColorProvider(pal.ink), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        Spacer(GlanceModifier.width(6.dp))
        Pill(t.tag, fg, bg)
    }
}

/** Tasks tile: a big open count, then the most urgent tasks with their due tags. */
@Composable
private fun TasksTall(p: Pulse, pal: Pal, h: Float, modifier: GlanceModifier) {
    val late = p.tasks.count { it.kind == DueKind.LATE }
    val rows = minOf(p.tasks.size, ((h - 24f - 21f - 40f - 12f - 16f) / 28f).toInt().coerceIn(0, 10))
    Column(modifier = modifier.fillMaxHeight().cornerRadius(18.dp).background(ColorProvider(pal.panel)).padding(12.dp).clickable(open("TASKS", 8))) {
        TileHead("Tasks", "", pal, 11f, true)
        if (p.tasks.isEmpty()) {
            Spacer(GlanceModifier.defaultWeight())
            Column(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                CheckBadge(40f, pal)
                Spacer(GlanceModifier.height(8.dp))
                Text("All caught up", style = TextStyle(color = ColorProvider(pal.ink), fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
                Text("No open tasks", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 11.sp, fontFamily = Sans), maxLines = 1)
            }
            Spacer(GlanceModifier.defaultWeight())
        } else {
            Row(modifier = GlanceModifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${p.tasks.size}", style = TextStyle(color = ColorProvider(pal.ink), fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
                Spacer(GlanceModifier.width(6.dp))
                Text("open", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 12.sp, fontFamily = Sans), maxLines = 1)
                if (late > 0) {
                    Text(" · ", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 12.sp, fontFamily = Sans), maxLines = 1)
                    Text("$late late", style = TextStyle(color = ColorProvider(pal.bad), fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
                }
            }
            Spacer(GlanceModifier.height(12.dp))
            Column(modifier = GlanceModifier.fillMaxWidth()) { p.tasks.take(rows).forEach { TaskNameLine(it, pal) } }
            if (p.tasks.size > rows) {
                Text("+${p.tasks.size - rows} more", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 11.sp, fontFamily = Sans), maxLines = 1)
            }
        }
    }
}

// ---------------------------------------------------------------- no-alert layout
//
// With nothing urgent the widget is a calm overview: one card with the donut, the three key numbers and every
// category, then a calendar tile and a tasks tile. Meetings that repeat are shown once instead of as a long
// column of identical rows, and an empty task list says so instead of leaving a gap.

/** "Repeats daily · 7 this week" when the next meeting's title turns up on several days (null if it does not repeat). */
private fun repeatNote(events: List<EventRow>, next: EventRow): String? {
    val days = events.filter { it.title == next.title && it.dayIdx in 0..6 }.map { it.dayIdx }.distinct().sorted()
    if (days.size < 2) return null
    val daily = days.size >= 3 && days.zipWithNext().all { (a, b) -> b - a == 1 }
    return if (daily) "Repeats daily · ${days.size} this week" else "${days.size} times this week"
}

@Composable
private fun NoAlertBody(p: Pulse, pal: Pal, donut: Bitmap, w: Float, avail: Float) {
    val full = avail >= 370f
    val d = if (full) 118f else 92f
    val pad = if (full) 14f else 12f
    val rows = minOf(3, (p.slices.size + 1) / 2)
    val heroH = pad * 2 + d + (if (rows > 0) 12f + rows * 20f + (rows - 1) * 7f else 0f) + 6f
    val bottomH = avail - heroH - 8f

    Column(modifier = GlanceModifier.fillMaxWidth().cornerRadius(18.dp).background(ColorProvider(pal.panel)).padding(pad.dp).clickable(open("FINANCE", 2))) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(donut), contentDescription = "Budget used ${pct(p.budgetUsed)}", modifier = GlanceModifier.size(d.dp))
            Spacer(GlanceModifier.width(14.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Stat("Today's allowance used", p.todayUsed, pal)
                Spacer(GlanceModifier.height(10.dp))
                Stat("Month gone by", p.monthElapsed, pal, neutral = true)
                Spacer(GlanceModifier.height(10.dp))
                Stat("Income spent", p.incomeSpent, pal)
            }
        }
        if (rows > 0) {
            Spacer(GlanceModifier.height(12.dp))
            for (r in 0 until rows) {
                if (r > 0) Spacer(GlanceModifier.height(7.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    LegendLine(r, p.slices[r], pal, GlanceModifier.defaultWeight(), 20f)
                    Spacer(GlanceModifier.width(16.dp))
                    val j = r + rows
                    if (j < p.slices.size) LegendLine(j, p.slices[j], pal, GlanceModifier.defaultWeight(), 20f) else Spacer(GlanceModifier.defaultWeight())
                }
            }
        }
    }
    if (bottomH >= 52f) {
        Spacer(GlanceModifier.height(8.dp))
        if (bottomH >= 130f) BigTiles(p, pal, w, bottomH) else MiniTiles(p, pal, w, bottomH)
    }
}

@Composable
private fun BigTiles(p: Pulse, pal: Pal, w: Float, h: Float) {
    Row(modifier = GlanceModifier.fillMaxWidth().height(h.dp)) {
        CalendarTile(p, pal, (w - 8f) * 0.58f, h)
        Spacer(GlanceModifier.width(8.dp))
        TasksTile(p, pal, h, GlanceModifier.defaultWeight())
    }
}

@Composable
private fun CalendarTile(p: Pulse, pal: Pal, width: Float, h: Float) {
    val next = p.events.firstOrNull()
    val note = next?.let { repeatNote(p.events, it) }
    var room = h - 24f - 20f   // padding and heading
    Column(
        modifier = GlanceModifier.width(width.dp).fillMaxHeight().cornerRadius(18.dp).background(ColorProvider(pal.panel))
            .padding(12.dp).clickable(open("CALENDAR", 13))
    ) {
        TileHead("Calendar", if (next != null) "this week" else "", pal)
        if (next == null) {
            Text("Nothing coming up", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 12.sp, fontFamily = Sans), maxLines = 1)
        } else {
            NextBlock(next, pal)
            room -= 36f
            if (note != null) {
                Spacer(GlanceModifier.height(8.dp))
                Text(note, style = TextStyle(color = ColorProvider(pal.muted), fontSize = 11.sp, fontFamily = Sans), maxLines = 1)
                room -= 23f
            }
            val others = p.events.filter { it.title != next.title }
            val n = minOf(others.size, ((room - 6f) / RowH).toInt().coerceAtLeast(0))
            if (n > 0) {
                Spacer(GlanceModifier.height(6.dp))
                others.take(n).forEach { EventLine(it, pal, first = false) }
            } else if (room >= 36f) {
                Spacer(GlanceModifier.height(8.dp))
                WeekStrip(p.events, pal)
            }
        }
    }
}

/** The next meeting, big: "21:00  TODAY / Eligo Project". */
@Composable
private fun NextBlock(next: EventRow, pal: Pal) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(next.time, style = TextStyle(color = ColorProvider(pal.accent), fontSize = if (next.time == "All day") 16.sp else 28.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
        Spacer(GlanceModifier.width(12.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(next.day.uppercase(), style = TextStyle(color = ColorProvider(pal.muted), fontSize = 10.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
            Text(next.title, style = TextStyle(color = ColorProvider(pal.ink), fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
        }
    }
}

/** Seven days from today, a dot under each day that has a meeting. */
@Composable
private fun WeekStrip(events: List<EventRow>, pal: Pal) {
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        for (i in 0..6) {
            val day = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, i) }
            val letter = SimpleDateFormat("EEE", Locale.US).format(day.time).take(1)
            val has = events.any { it.dayIdx == i }
            Column(modifier = GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(letter, style = TextStyle(color = ColorProvider(if (i == 0) pal.ink else pal.muted), fontSize = 10.sp, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal, fontFamily = Sans))
                Spacer(GlanceModifier.height(4.dp))
                Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(ColorProvider(if (has) pal.accent else pal.track))) {}
            }
        }
    }
}

@Composable
private fun TasksTile(p: Pulse, pal: Pal, h: Float, modifier: GlanceModifier) {
    val late = p.tasks.count { it.kind == DueKind.LATE }
    Column(
        modifier = modifier.fillMaxHeight().cornerRadius(18.dp).background(ColorProvider(pal.panel)).padding(12.dp).clickable(open("TASKS", 8))
    ) {
        TileHead("Tasks", "${p.tasks.size} open" + if (late > 0) " · $late late" else "", pal)
        if (p.tasks.isEmpty()) {
            Spacer(GlanceModifier.defaultWeight())
            Column(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                CheckBadge(40f, pal)
                Spacer(GlanceModifier.height(8.dp))
                Text("All caught up", style = TextStyle(color = ColorProvider(pal.ink), fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
                Text("No open tasks", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 11.sp, fontFamily = Sans), maxLines = 1)
            }
            Spacer(GlanceModifier.defaultWeight())
        } else {
            val n = minOf(p.tasks.size, ((h - 24f - 20f) / RowH).toInt())
            p.tasks.take(n).forEach { TaskLine(it, pal) }
        }
    }
}

@Composable
private fun CheckBadge(size: Float, pal: Pal) {
    Box(
        modifier = GlanceModifier.size(size.dp).cornerRadius((size / 2f).dp).background(ColorProvider(pal.good.copy(alpha = 0.18f))),
        contentAlignment = Alignment.Center
    ) {
        Image(ImageProvider(R.drawable.ic_widget_check), contentDescription = null, modifier = GlanceModifier.size((size * 0.55f).dp), colorFilter = ColorFilter.tint(ColorProvider(pal.good)))
    }
}

/** The same two tiles squeezed into one short row (4×3 and similar). */
@Composable
private fun MiniTiles(p: Pulse, pal: Pal, w: Float, h: Float) {
    val next = p.events.firstOrNull()
    val note = next?.let { repeatNote(p.events, it) }
    val late = p.tasks.count { it.kind == DueKind.LATE }
    Row(modifier = GlanceModifier.fillMaxWidth().height(h.dp)) {
        Row(
            modifier = GlanceModifier.width(((w - 8f) * 0.58f).dp).fillMaxHeight().cornerRadius(16.dp).background(ColorProvider(pal.panel))
                .padding(horizontal = 12.dp).clickable(open("CALENDAR", 13)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (next == null) {
                Text("No meetings coming up", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 12.sp, fontFamily = Sans), maxLines = 1)
            } else {
                Text(next.time, style = TextStyle(color = ColorProvider(pal.accent), fontSize = if (next.time == "All day") 14.sp else 22.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
                Spacer(GlanceModifier.width(10.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text((next.day + if (note != null && note.startsWith("Repeats daily")) " · repeats daily" else "").uppercase(), style = TextStyle(color = ColorProvider(pal.muted), fontSize = 9.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
                    Text(next.title, style = TextStyle(color = ColorProvider(pal.ink), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
                }
            }
        }
        Spacer(GlanceModifier.width(8.dp))
        Row(
            modifier = GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(16.dp).background(ColorProvider(pal.panel))
                .padding(horizontal = 12.dp).clickable(open("TASKS", 8)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (p.tasks.isEmpty()) {
                CheckBadge(28f, pal)
                Spacer(GlanceModifier.width(8.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text("All caught up", style = TextStyle(color = ColorProvider(pal.ink), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
                    Text("No open tasks", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 10.sp, fontFamily = Sans), maxLines = 1)
                }
            } else {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text("${p.tasks.size} open" + if (late > 0) " · $late late" else "", style = TextStyle(color = ColorProvider(if (late > 0) pal.bad else pal.ink), fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
                    Text(p.tasks.first().title, style = TextStyle(color = ColorProvider(pal.muted), fontSize = 11.sp, fontFamily = Sans), maxLines = 1)
                }
            }
        }
    }
}

/** When there is no room for the lists: a mini donut and the headline number. */
@Composable
private fun SummaryRow(p: Pulse, pal: Pal, donut: Bitmap) {
    val late = p.tasks.count { it.kind == DueKind.LATE }
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(50.dp).cornerRadius(16.dp).background(ColorProvider(pal.panel)).padding(horizontal = 10.dp).clickable(open("FINANCE", 2)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(ImageProvider(donut), contentDescription = null, modifier = GlanceModifier.size(34.dp))
        Spacer(GlanceModifier.width(10.dp))
        Text(pct(p.budgetUsed), style = TextStyle(color = ColorProvider(if ((p.budgetUsed ?: 0f) > 1f) pal.bad else pal.ink), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
        Spacer(GlanceModifier.width(6.dp))
        Text(if (p.planIsIncome) "of income spent" else "of budget used", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 12.sp, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        if (p.tasks.isNotEmpty()) {
            Text("${p.tasks.size} tasks" + if (late > 0) " · $late late" else "", style = TextStyle(color = ColorProvider(if (late > 0) pal.bad else pal.muted), fontSize = 11.sp, fontFamily = Sans), maxLines = 1)
        }
    }
}

/** The one-row alert used below 400 dp tall: icon, title with time, countdown, Join and a small ✕. */
@Composable
private fun AlertRow(a: CardData, pal: Pal, countdown: RemoteViews?) {
    val c = alertColors(a.tone, pal)
    fun fg(alpha: Float) = ColorProvider(c.fg.copy(alpha = alpha))
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(64.dp).cornerRadius(16.dp).background(ColorProvider(c.bg)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = GlanceModifier.size(32.dp).cornerRadius(10.dp).background(fg(0.16f)).clickable(a.action), contentAlignment = Alignment.Center) {
            Image(ImageProvider(a.icon), contentDescription = null, modifier = GlanceModifier.size(17.dp), colorFilter = ColorFilter.tint(ColorProvider(c.fg)))
        }
        Spacer(GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight().clickable(a.action)) {
            Text(a.kicker.uppercase(), style = TextStyle(color = fg(0.8f), fontSize = 9.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
            Text(a.title, style = TextStyle(color = ColorProvider(c.fg), fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
            Text(a.sub, style = TextStyle(color = fg(0.82f), fontSize = 10.5.sp, fontFamily = Sans), maxLines = 1)
        }
        Spacer(GlanceModifier.width(6.dp))
        if (a.target != null && countdown != null) AndroidRemoteViews(countdown, modifier = GlanceModifier.width(80.dp))
        else Text(a.rightText, style = TextStyle(color = ColorProvider(c.count), fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
        Spacer(GlanceModifier.width(6.dp))
        Box(modifier = GlanceModifier.height(32.dp).cornerRadius(10.dp).background(ColorProvider(c.joinBg)).padding(horizontal = 12.dp).clickable(a.action), contentAlignment = Alignment.Center) {
            Text(a.actionText, style = TextStyle(color = ColorProvider(c.joinFg), fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
        }
        Box(modifier = GlanceModifier.size(width = 26.dp, height = 32.dp).clickable(a.dismiss), contentAlignment = Alignment.Center) {
            Image(ImageProvider(R.drawable.ic_widget_close), contentDescription = "Dismiss", modifier = GlanceModifier.size(14.dp), colorFilter = ColorFilter.tint(fg(0.75f)))
        }
    }
}

private class AlertColors(val bg: Color, val fg: Color, val joinBg: Color, val joinFg: Color, val count: Color)

private fun alertColors(tone: AlertTone, pal: Pal): AlertColors {
    fun c(bg: Long, fg: Long, joinBg: Long, joinFg: Long, count: Long = fg) =
        AlertColors(Color(bg), Color(fg), Color(joinBg), Color(joinFg), Color(count))
    // Dark mode uses deep, muted fills with soft light text (a bright fill glares on a dark screen);
    // light mode keeps solid colours, a touch less saturated.
    return if (pal.dark) when (tone) {
        AlertTone.CALM -> AlertColors(pal.accent.copy(alpha = 0.14f), pal.ink, pal.accent, pal.onAccent, pal.accent)
        AlertTone.SOON -> c(0xFF35377F, 0xFFE1E0FF, 0xFFA9ABEB, 0xFF0E0A60)
        AlertTone.YELLOW -> c(0xFF6B5A12, 0xFFFFF0B8, 0xFFE3C547, 0xFF2E2500)
        AlertTone.ORANGE -> c(0xFF7A3A12, 0xFFFFE0CC, 0xFFE8873F, 0xFF2E1200)
        AlertTone.NOW -> c(0xFF7F2A26, 0xFFFFDAD6, 0xFFE8736B, 0xFF3A0705)
    } else when (tone) {
        AlertTone.CALM -> AlertColors(pal.accent.copy(alpha = 0.14f), pal.ink, pal.accent, pal.onAccent, pal.accent)
        AlertTone.SOON -> c(0xFF494BD6, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF494BD6)
        AlertTone.YELLOW -> c(0xFFE9C84A, 0xFF3A2F00, 0xFF3A2F00, 0xFFE9C84A)
        AlertTone.ORANGE -> c(0xFFD9672B, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFD9672B)
        AlertTone.NOW -> c(0xFFBA1A1A, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFBA1A1A)
    }
}

/**
 * The countdown is a system Chronometer, so it keeps ticking on the home screen with no widget updates.
 * Before the start it counts down to it; once started it counts up ("how late are you").
 */
private fun countdownViews(context: Context, target: Long, tone: AlertTone, pal: Pal): RemoteViews {
    val now = System.currentTimeMillis()
    val rv = RemoteViews(context.packageName, R.layout.widget_countdown)
    rv.setChronometerCountDown(R.id.countdown, target > now)
    rv.setChronometer(R.id.countdown, SystemClock.elapsedRealtime() + (target - now), null, true)
    rv.setTextColor(R.id.countdown, alertColors(tone, pal).count.toArgb())
    return rv
}

private fun callLabel(link: String?): String = when {
    link.isNullOrBlank() -> ""
    link.contains("meet.google") -> "Google Meet"
    link.contains("zoom.") -> "Zoom"
    link.contains("teams.") -> "Teams"
    else -> "Video call"
}

/** What one alert card shows — filled from a meeting or from a task, drawn the same way. */
private class CardData(
    val kicker: String, val title: String, val sub: String, val tone: AlertTone,
    val target: Long?,          // moment the system countdown ticks towards; null = show [rightText] instead
    val rightText: String, val caption: String,
    val icon: Int, val actionText: String, val actionIcon: Int?,
    val action: Action, val dismiss: Action, val footer: String?,
)

@Composable
private fun meetingCard(a: MeetingAlertInfo, compact: Boolean): CardData {
    val e = a.event
    val started = e.start <= System.currentTimeMillis()
    val kicker = when (a.tone) { AlertTone.CALM -> "Next up"; AlertTone.SOON, AlertTone.YELLOW -> "Starting soon"; AlertTone.ORANGE -> "Almost time"; AlertTone.NOW -> if (!started) "Starting now" else "In progress" }
    val hasLink = !e.joinLink.isNullOrBlank()
    val openEvent = open("CALENDAR", 13)
    return CardData(
        kicker = kicker, title = e.title,
        sub = listOf(SimpleDateFormat("h:mm a", Locale.US).format(Date(e.start)), callLabel(e.joinLink)).filter { it.isNotBlank() }.joinToString(" · "),
        tone = a.tone, target = e.start, rightText = "", caption = if (started) "since start" else "until start",
        icon = R.drawable.ic_widget_event,
        actionText = if (hasLink) (if (compact) "Join" else "Join meeting") else (if (compact) "Open" else "Open event"),
        actionIcon = if (hasLink) R.drawable.ic_widget_video else null,
        action = if (hasLink) actionStartIntent(Intent(Intent.ACTION_VIEW, Uri.parse(e.joinLink))) else openEvent,
        dismiss = actionRunCallback<DismissMeetingAction>(actionParametersOf(DismissMeetingAction.EVENT_ID to e.id)),
        footer = a.next?.let { "+1 more · ${it.title} at ${SimpleDateFormat("h:mm a", Locale.US).format(Date(it.start))}" },
    )
}

@Composable
private fun taskCard(a: TaskAlertInfo, compact: Boolean): CardData {
    val t = a.task
    val now = System.currentTimeMillis()
    val overdue = t.hasTime && t.dueMs <= now
    val kicker = when {
        !t.hasTime -> if (a.tone == AlertTone.ORANGE) "Due tonight" else "Due today"
        a.tone == AlertTone.CALM -> "Task coming up"
        a.tone == AlertTone.SOON || a.tone == AlertTone.YELLOW -> "Task due soon"
        a.tone == AlertTone.ORANGE -> "Almost due"
        else -> if (overdue) "Overdue" else "Due now"
    }
    val sub = listOfNotNull(
        if (t.hasTime) "Due " + SimpleDateFormat("h:mm a", Locale.US).format(Date(t.dueMs)) else "Any time today",
        if (t.priority >= 2) "High priority" else null,
    ).joinToString(" · ")
    return CardData(
        kicker = kicker, title = t.title, sub = sub, tone = a.tone,
        target = if (t.hasTime) t.dueMs else null,
        rightText = if (a.tone == AlertTone.ORANGE) "Tonight" else "Today",
        caption = if (!t.hasTime) "due" else if (overdue) "overdue" else "until due",
        icon = R.drawable.ic_widget_task,
        actionText = if (compact) "Open" else "Open task", actionIcon = null,
        action = open("TASKS", t.tab),
        dismiss = actionRunCallback<DismissTaskAction>(actionParametersOf(DismissTaskAction.TASK_ID to t.id)),
        footer = if (a.more > 0) "+${a.more} more task${if (a.more > 1) "s" else ""} due today" else null,
    )
}

@Composable
private fun AlertCard(a: CardData, pal: Pal, countdown: RemoteViews?, compact: Boolean, footer: Boolean = true) {
    val c = alertColors(a.tone, pal)
    fun fg(alpha: Float) = ColorProvider(c.fg.copy(alpha = alpha))

    Column(modifier = GlanceModifier.fillMaxWidth().cornerRadius(16.dp).background(ColorProvider(c.bg)).padding(12.dp)) {
        Row(modifier = GlanceModifier.fillMaxWidth().clickable(a.action), verticalAlignment = Alignment.CenterVertically) {
            if (!compact) {
                Box(modifier = GlanceModifier.size(34.dp).cornerRadius(10.dp).background(fg(0.16f)), contentAlignment = Alignment.Center) {
                    Image(ImageProvider(a.icon), contentDescription = null, modifier = GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(ColorProvider(c.fg)))
                }
                Spacer(GlanceModifier.width(10.dp))
            }
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(a.kicker.uppercase(), style = TextStyle(color = fg(0.8f), fontSize = 10.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
                Text(a.title, style = TextStyle(color = ColorProvider(c.fg), fontSize = 15.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
                if (!compact) Text(a.sub, style = TextStyle(color = fg(0.82f), fontSize = 12.sp, fontFamily = Sans), maxLines = 1)
            }
            Spacer(GlanceModifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (a.target != null && countdown != null) AndroidRemoteViews(countdown, modifier = GlanceModifier.width(80.dp))
                else Text(a.rightText, style = TextStyle(color = ColorProvider(c.count), fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Sans), maxLines = 1)
                Text(a.caption, style = TextStyle(color = fg(0.75f), fontSize = 10.sp, fontFamily = Sans), maxLines = 1)
            }
        }
        Spacer(GlanceModifier.height(10.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Box(
                modifier = GlanceModifier.defaultWeight().height(38.dp).cornerRadius(11.dp).background(ColorProvider(c.joinBg)).clickable(a.action),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    a.actionIcon?.let {
                        Image(ImageProvider(it), contentDescription = null, modifier = GlanceModifier.size(15.dp), colorFilter = ColorFilter.tint(ColorProvider(c.joinFg)))
                        Spacer(GlanceModifier.width(7.dp))
                    }
                    Text(a.actionText, style = TextStyle(color = ColorProvider(c.joinFg), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Sans))
                }
            }
            if (!compact) {
                Spacer(GlanceModifier.width(8.dp))
                Box(
                    modifier = GlanceModifier.height(38.dp).cornerRadius(11.dp).background(fg(0.14f)).padding(horizontal = 14.dp).clickable(a.dismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Dismiss", style = TextStyle(color = ColorProvider(c.fg), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Sans))
                }
            }
        }
        a.footer?.let { f ->
            if (!compact && footer) {
                Spacer(GlanceModifier.height(8.dp))
                Text(f, style = TextStyle(color = fg(0.85f), fontSize = 11.sp, fontFamily = Sans), maxLines = 1)
            }
        }
    }
}

/** A due task shown as a thin strip under a meeting alert. */
@Composable
private fun TaskSlim(a: TaskAlertInfo, pal: Pal) {
    val c = alertColors(a.tone, pal)
    val t = a.task
    val whenText = if (t.hasTime) "due " + SimpleDateFormat("h:mm a", Locale.US).format(Date(t.dueMs)) else "due today"
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(34.dp).cornerRadius(12.dp).background(ColorProvider(c.bg)).padding(horizontal = 10.dp).clickable(open("TASKS", t.tab)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(ImageProvider(R.drawable.ic_widget_task), contentDescription = null, modifier = GlanceModifier.size(15.dp), colorFilter = ColorFilter.tint(ColorProvider(c.fg)))
        Spacer(GlanceModifier.width(8.dp))
        Text(t.title, style = TextStyle(color = ColorProvider(c.fg), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        Spacer(GlanceModifier.width(8.dp))
        Text(whenText + if (a.more > 0) " · +${a.more}" else "", style = TextStyle(color = ColorProvider(c.fg.copy(alpha = 0.85f)), fontSize = 12.sp, fontFamily = Sans), maxLines = 1)
    }
}

@Composable
private fun Header(p: Pulse, pal: Pal, pills: Boolean, short: Boolean, subSp: Float = 11f) {
    Row(modifier = GlanceModifier.fillMaxWidth().height(if (subSp > 11f) 36.dp else 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = GlanceModifier.size(24.dp).cornerRadius(7.dp)) {
            Image(ImageProvider(R.drawable.ic_launcher_background), contentDescription = null, modifier = GlanceModifier.size(24.dp))
            Image(ImageProvider(R.drawable.ic_launcher_foreground), contentDescription = "Zenith", modifier = GlanceModifier.size(24.dp))
        }
        Spacer(GlanceModifier.width(10.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text("Zenith", style = TextStyle(color = ColorProvider(pal.ink), fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
            Text("Updated ${p.updatedAt}", style = TextStyle(color = ColorProvider(pal.muted), fontSize = subSp.sp, fontFamily = Sans), maxLines = 1)
        }
        if (pills) {
            HeaderPill(if (short) "+ Spend" else "+ Expense", pal.onAccent, pal.accent, open("FINANCE", 3), pal)
            Spacer(GlanceModifier.width(6.dp))
            HeaderPill(if (short) "+ In" else "+ Income", pal.good, pal.panel, open("FINANCE", 4), pal)
            Spacer(GlanceModifier.width(4.dp))
        }
        Box(modifier = GlanceModifier.size(32.dp).cornerRadius(16.dp).clickable(actionRunCallback<RefreshWidgetAction>()), contentAlignment = Alignment.Center) {
            Image(ImageProvider(R.drawable.ic_widget_refresh), contentDescription = "Refresh", modifier = GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(ColorProvider(pal.muted)))
        }
    }
}

@Composable
private fun HeaderPill(text: String, fg: Color, bg: Color, action: Action, pal: Pal) {
    Box(modifier = GlanceModifier.height(28.dp).cornerRadius(14.dp).background(ColorProvider(bg)).padding(horizontal = 11.dp).clickable(action), contentAlignment = Alignment.Center) {
        Text(text, style = TextStyle(color = ColorProvider(fg), fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
    }
}

@Composable
private fun Stat(label: String, value: Float?, pal: Pal, neutral: Boolean = false) {
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = TextStyle(color = ColorProvider(pal.ink2), fontSize = 12.sp, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            Text(
                pct(value),
                style = TextStyle(color = ColorProvider(if (value != null && !neutral && value > 1f) pal.bad else pal.ink), fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Sans),
                maxLines = 1
            )
        }
        Spacer(GlanceModifier.height(4.dp))
        LinearProgressIndicator(
            progress = (value ?: 0f).coerceIn(0f, 1f),
            modifier = GlanceModifier.fillMaxWidth().height(5.dp).cornerRadius(3.dp),
            color = ColorProvider(if (neutral) pal.accent else pal.level(value ?: 0f)),
            backgroundColor = ColorProvider(pal.track)
        )
    }
}

@Composable
private fun QuickAdd(pal: Pal, compact: Boolean) {
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Box(
            modifier = GlanceModifier.defaultWeight().height(40.dp).cornerRadius(12.dp)
                .background(ColorProvider(pal.accent)).clickable(open("FINANCE", 3)),
            contentAlignment = Alignment.Center
        ) {
            Text(if (compact) "+ Spend" else "+ Expense", style = TextStyle(color = ColorProvider(pal.onAccent), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Sans))
        }
        Spacer(GlanceModifier.width(10.dp))
        Box(
            modifier = GlanceModifier.defaultWeight().height(40.dp).cornerRadius(12.dp)
                .background(ColorProvider(pal.panel)).clickable(open("FINANCE", 4)),
            contentAlignment = Alignment.Center
        ) {
            Text(if (compact) "+ In" else "+ Income", style = TextStyle(color = ColorProvider(pal.good), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Sans))
        }
    }
}

// ---------------------------------------------------------------- actions

/** Bumped on every refresh request so an already-running widget composition reloads its data. */
object WidgetTick {
    val flow = MutableStateFlow(0L)
    fun bump() { flow.value = flow.value + 1 }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        MeetingSync.syncNow(context) // pick up meetings added since the last sync; the worker redraws when done
        WidgetTick.bump()
        ZenithWidget().update(context, glanceId)
    }
}

class ZenithWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ZenithWidget()
}
