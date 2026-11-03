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
    val events: List<Pair<String, String>>,          // when, title
    val tasks: List<Triple<String, String, Int>>,    // title, detail, colour (0 good / 1 accent / 2 warn / 3 bad)
    val updatedAt: String,
    val alert: MeetingAlertInfo?,  // the next meeting, when it is close — shown above everything else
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
        val countdown = pulse.alert?.let { countdownViews(context, it, pal) }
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
            .map { whenLabel(it.start, it.allDay) to it.title }

        // Open tasks: nearest due date first, then highest priority.
        val tasks = repo.allTasks.first()
            .filter { it.status != "Completed" }
            .sortedWith(compareBy<com.example.data.model.Task>({ it.dueDate.ifBlank { "9999" } }, { -it.priority }))
            .map { t ->
                val overdue = t.dueDate.isNotBlank() && t.dueDate < today
                val detail = when {
                    overdue -> "overdue"
                    t.dueDate == today -> "due today"
                    t.dueDate.isNotBlank() -> "due " + runCatching { SimpleDateFormat("d MMM", Locale.US).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(t.dueDate)!!) }.getOrDefault(t.dueDate)
                    else -> t.status.lowercase()
                }
                val title = if (t.projectName.isNotBlank()) "${t.projectName} / ${t.title}" else t.title
                Triple(title, detail, if (overdue) 3 else if (t.status == "In-Progress") 1 else if (t.priority >= 2) 2 else 0)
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
        text.typeface = semi; text.textSize = 66f; text.letterSpacing = -0.03f
        text.color = (p.budgetUsed?.let { if (it > 1f) pal.bad else pal.ink } ?: pal.ink).toArgb()
        c.drawText(big, s / 2f, s / 2f + 14f, text)
        text.typeface = reg; text.textSize = 21f; text.letterSpacing = 0.02f; text.color = pal.muted.toArgb()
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

/** "Today 14:30", "Tomorrow · all day", "Mon 10:00" … */
private fun whenLabel(start: Long, allDay: Boolean): String {
    val day = Calendar.getInstance().apply { timeInMillis = start }
    val today = Calendar.getInstance()
    val diff = ((day.apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis -
        today.apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis) / 86_400_000L).toInt()
    val d = when (diff) { 0 -> "Today"; 1 -> "Tomorrow"; in 2..6 -> SimpleDateFormat("EEE", Locale.US).format(Date(start)); else -> SimpleDateFormat("d MMM", Locale.US).format(Date(start)) }
    return if (allDay) "$d · all day" else "$d " + SimpleDateFormat("HH:mm", Locale.US).format(Date(start))
}

private fun pct(v: Float?) = v?.let { "${(it * 100).roundToInt()}%" } ?: "—"

@Composable
private fun WidgetContent(p: Pulse, pal: Pal, bg: Bitmap, donut: Bitmap, countdown: RemoteViews?) {
    val size = LocalSize.current
    val wide = size.width >= 230.dp
    val alert = if (countdown != null) p.alert else null
    // The meeting alert is the first priority: it claims its height before anything else, and on a very
    // short widget it is the only thing shown (no header, no quick-add).
    val tight = alert != null && size.height.value < 190f
    // Height left after padding (32), header (52) and the buttons row (50).
    var room = size.height.value - 134f
    if (alert != null) room -= (if (wide) 104f else 92f) + (if (wide && alert.next != null) 18f else 0f) + 12f
    val showOverview = !tight && (alert == null || room >= 90f)
    val chart = if (room >= 150f) 132 else 92
    if (showOverview) room -= chart + 14f

    // Priority order: where it went → calendar → tasks. Empty sections are skipped so the next one moves up;
    // a section only appears if at least one row fits, and nothing below it is shown once space runs out.
    val label = 20f; val row = 25f; val gap = if (alert != null) 8f else 14f
    fun fit(want: Int): Int {
        if (want == 0) return 0
        val n = minOf(want, ((room - label - gap) / row).toInt())
        if (n > 0) room -= label + gap + n * row
        return maxOf(n, 0)
    }
    val showSlices = if (wide) fit(minOf(p.slices.size, if (alert != null) 1 else p.slices.size)) else 0
    val stop1 = p.slices.isNotEmpty() && showSlices == 0
    val showEvents = if (!wide || stop1) 0 else fit(minOf(p.events.size, if (alert != null) 2 else 3))
    val stop2 = stop1 || (p.events.isNotEmpty() && showEvents == 0)
    val showTasks = if (!wide || stop2) 0 else fit(minOf(p.tasks.size, if (alert != null) 1 else 3))

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(22.dp)
            .background(ImageProvider(bg), contentScale = ContentScale.FillBounds)
            .clickable(open("FINANCE", 2))
            .padding(16.dp)
    ) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            if (!tight) { Header(p, pal); Spacer(GlanceModifier.height(12.dp)) }
            if (alert != null && countdown != null) { MeetingAlertCard(alert, pal, countdown, compact = !wide); Spacer(GlanceModifier.height(12.dp)) }
            if (showOverview) Column(modifier = GlanceModifier.fillMaxWidth()) {
                if (wide) Overview(p, pal, donut, chart)
                else Image(ImageProvider(donut), contentDescription = "Budget used ${pct(p.budgetUsed)}", modifier = GlanceModifier.size(if (size.height >= 230.dp) 120.dp else 76.dp))
            }
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                if (showSlices > 0) { Spacer(GlanceModifier.height(gap.dp)); Column(GlanceModifier.fillMaxWidth()) { Breakdown(p, pal, showSlices) } }
                if (showEvents > 0) { Spacer(GlanceModifier.height(gap.dp)); Column(GlanceModifier.fillMaxWidth()) { Events(p, pal, showEvents) } }
                if (showTasks > 0) { Spacer(GlanceModifier.height(gap.dp)); Column(GlanceModifier.fillMaxWidth()) { Tasks(p, pal, showTasks) } }
            }
            Spacer(GlanceModifier.defaultWeight())
            if (!tight) QuickAdd(pal, compact = !wide)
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
private fun countdownViews(context: Context, a: MeetingAlertInfo, pal: Pal): RemoteViews {
    val now = System.currentTimeMillis()
    val rv = RemoteViews(context.packageName, R.layout.widget_countdown)
    rv.setChronometerCountDown(R.id.countdown, a.event.start > now)
    rv.setChronometer(R.id.countdown, SystemClock.elapsedRealtime() + (a.event.start - now), null, true)
    rv.setTextColor(R.id.countdown, alertColors(a.tone, pal).count.toArgb())
    return rv
}

private fun callLabel(link: String?): String = when {
    link.isNullOrBlank() -> ""
    link.contains("meet.google") -> "Google Meet"
    link.contains("zoom.") -> "Zoom"
    link.contains("teams.") -> "Teams"
    else -> "Video call"
}

@Composable
private fun MeetingAlertCard(a: MeetingAlertInfo, pal: Pal, countdown: RemoteViews, compact: Boolean) {
    val c = alertColors(a.tone, pal)
    val e = a.event
    val kicker = when (a.tone) { AlertTone.CALM -> "Next up"; AlertTone.SOON, AlertTone.YELLOW -> "Starting soon"; AlertTone.ORANGE -> "Almost time"; AlertTone.NOW -> if (e.start > System.currentTimeMillis()) "Starting now" else "In progress" }
    val time = SimpleDateFormat("h:mm a", Locale.US).format(Date(e.start))
    val sub = listOf(time, callLabel(e.joinLink)).filter { it.isNotBlank() }.joinToString(" · ")
    val hasLink = !e.joinLink.isNullOrBlank()
    val openEvent = open("CALENDAR", 13)
    val joinAction: Action = if (hasLink) actionStartIntent(Intent(Intent.ACTION_VIEW, Uri.parse(e.joinLink))) else openEvent
    val joinText = if (hasLink) (if (compact) "Join" else "Join meeting") else (if (compact) "Open" else "Open event")
    fun fg(alpha: Float) = ColorProvider(c.fg.copy(alpha = alpha))

    Column(modifier = GlanceModifier.fillMaxWidth().cornerRadius(16.dp).background(ColorProvider(c.bg)).padding(12.dp)) {
        Row(modifier = GlanceModifier.fillMaxWidth().clickable(openEvent), verticalAlignment = Alignment.CenterVertically) {
            if (!compact) {
                Box(modifier = GlanceModifier.size(34.dp).cornerRadius(10.dp).background(fg(0.16f)), contentAlignment = Alignment.Center) {
                    Image(ImageProvider(R.drawable.ic_widget_event), contentDescription = null, modifier = GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(ColorProvider(c.fg)))
                }
                Spacer(GlanceModifier.width(10.dp))
            }
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(kicker.uppercase(), style = TextStyle(color = fg(0.8f), fontSize = 10.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
                Text(e.title, style = TextStyle(color = ColorProvider(c.fg), fontSize = 15.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
                if (!compact) Text(sub, style = TextStyle(color = fg(0.82f), fontSize = 12.sp, fontFamily = Sans), maxLines = 1)
            }
            Spacer(GlanceModifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                AndroidRemoteViews(countdown, modifier = GlanceModifier.width(80.dp))
                Text(if (e.start > System.currentTimeMillis()) "until start" else "since start", style = TextStyle(color = fg(0.75f), fontSize = 10.sp, fontFamily = Sans), maxLines = 1)
            }
        }
        Spacer(GlanceModifier.height(10.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Box(
                modifier = GlanceModifier.defaultWeight().height(38.dp).cornerRadius(11.dp).background(ColorProvider(c.joinBg)).clickable(joinAction),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasLink) {
                        Image(ImageProvider(R.drawable.ic_widget_video), contentDescription = null, modifier = GlanceModifier.size(15.dp), colorFilter = ColorFilter.tint(ColorProvider(c.joinFg)))
                        Spacer(GlanceModifier.width(7.dp))
                    }
                    Text(joinText, style = TextStyle(color = ColorProvider(c.joinFg), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Sans))
                }
            }
            if (!compact) {
                Spacer(GlanceModifier.width(8.dp))
                Box(
                    modifier = GlanceModifier.height(38.dp).cornerRadius(11.dp).background(fg(0.14f)).padding(horizontal = 14.dp)
                        .clickable(actionRunCallback<DismissMeetingAction>(actionParametersOf(DismissMeetingAction.EVENT_ID to e.id))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Dismiss", style = TextStyle(color = ColorProvider(c.fg), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Sans))
                }
            }
        }
        a.next?.let { n ->
            if (!compact) {
                Spacer(GlanceModifier.height(8.dp))
                Text("+1 more · ${n.title} at ${SimpleDateFormat("h:mm a", Locale.US).format(Date(n.start))}", style = TextStyle(color = fg(0.85f), fontSize = 11.sp, fontFamily = Sans), maxLines = 1)
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, pal: Pal, action: Action? = null) {
    Text(
        text.uppercase(),
        style = TextStyle(color = ColorProvider(pal.muted), fontSize = 10.sp, fontWeight = FontWeight.Medium, fontFamily = Sans),
        maxLines = 1,
        modifier = if (action != null) GlanceModifier.clickable(action) else GlanceModifier
    )
    Spacer(GlanceModifier.height(6.dp))
}

@Composable
private fun Events(p: Pulse, pal: Pal, n: Int) {
    SectionLabel("Calendar · next up", pal, open("CALENDAR", 13))
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        p.events.take(n).forEach { (whenTxt, title) ->
            Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.width(3.dp).height(16.dp).cornerRadius(2.dp).background(ColorProvider(pal.accent))) {}
                Spacer(GlanceModifier.width(10.dp))
                Text(title, style = TextStyle(color = ColorProvider(pal.ink), fontSize = 13.sp, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.width(8.dp))
                Text(whenTxt, style = TextStyle(color = ColorProvider(pal.ink2), fontSize = 12.sp, fontFamily = Sans), maxLines = 1)
            }
        }
    }
}

@Composable
private fun Tasks(p: Pulse, pal: Pal, n: Int) {
    SectionLabel("My tasks · ${p.tasks.size} open", pal, open("TASKS", 8))
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        p.tasks.take(n).forEach { (title, detail, tone) ->
            val c = when (tone) { 3 -> pal.bad; 2 -> pal.warn; 1 -> pal.accent; else -> pal.good }
            Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.size(10.dp).cornerRadius(5.dp).background(ColorProvider(c))) {}
                Spacer(GlanceModifier.width(10.dp))
                Text(title, style = TextStyle(color = ColorProvider(pal.ink), fontSize = 13.sp, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.width(8.dp))
                Text(detail, style = TextStyle(color = ColorProvider(if (tone == 3) pal.bad else pal.ink2), fontSize = 12.sp, fontFamily = Sans), maxLines = 1)
            }
        }
    }
}

@Composable
private fun Header(p: Pulse, pal: Pal) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = GlanceModifier.size(24.dp).cornerRadius(7.dp)) {
            Image(ImageProvider(R.drawable.ic_launcher_background), contentDescription = null, modifier = GlanceModifier.size(24.dp))
            Image(ImageProvider(R.drawable.ic_launcher_foreground), contentDescription = "Zenith", modifier = GlanceModifier.size(24.dp))
        }
        Spacer(GlanceModifier.width(10.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text("Zenith", style = TextStyle(color = ColorProvider(pal.ink), fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
            Text("${p.month} · updated ${p.updatedAt}", style = TextStyle(color = ColorProvider(pal.muted), fontSize = 11.sp, fontFamily = Sans), maxLines = 1)
        }
        Box(modifier = GlanceModifier.size(32.dp).cornerRadius(16.dp).clickable(actionRunCallback<RefreshWidgetAction>()), contentAlignment = Alignment.Center) {
            Image(ImageProvider(R.drawable.ic_widget_refresh), contentDescription = "Refresh", modifier = GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(ColorProvider(pal.muted)))
        }
    }
}

/** Donut on the left, the key percentages on the right. */
@Composable
private fun Overview(p: Pulse, pal: Pal, donut: Bitmap, chart: Int) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Image(ImageProvider(donut), contentDescription = "Budget used ${pct(p.budgetUsed)}", modifier = GlanceModifier.size(chart.dp))
        Spacer(GlanceModifier.width(16.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Stat("Today's allowance used", p.todayUsed, pal)
            Spacer(GlanceModifier.height(10.dp))
            Stat("Month gone by", p.monthElapsed, pal, neutral = true)
            Spacer(GlanceModifier.height(10.dp))
            Stat("Income spent", p.incomeSpent, pal)
        }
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

/** Where this month's money went — category shares, matching the donut colours. */
@Composable
private fun Breakdown(p: Pulse, pal: Pal, n: Int) {
    SectionLabel("Where it went · ${p.slicesLabel}", pal)
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        p.slices.take(n).forEachIndexed { i, sl ->
            Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.size(10.dp).cornerRadius(3.dp).background(ColorProvider(if (sl.name == "Other") pal.muted else pal.cat(i)))) {}
                Spacer(GlanceModifier.width(10.dp))
                Text(sl.name, style = TextStyle(color = ColorProvider(pal.ink), fontSize = 13.sp, fontFamily = Sans), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                if (sl.overBudget) {
                    Text("over budget  ", style = TextStyle(color = ColorProvider(pal.bad), fontSize = 10.sp, fontFamily = Sans), maxLines = 1)
                }
                Text(pct(sl.pct), style = TextStyle(color = ColorProvider(pal.ink2), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Sans), maxLines = 1)
            }
        }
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
                .background(ColorProvider(pal.chip)).clickable(open("FINANCE", 4)),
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
