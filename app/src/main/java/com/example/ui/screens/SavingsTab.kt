package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.*
import com.example.data.model.CategoryBudget
import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeEntry
import com.example.data.model.SavingsGoal
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel
import com.example.viewmodel.SavingsViewModel
import kotlinx.coroutines.launch

/** What the Save money screen opens with: a plain save, a save to one goal, or a sweep of round-ups and rules. */
data class SaveRequest(val amount: Double? = null, val goal: String? = null, val sweep: PendingAll? = null)

/** Everything the Savings screens need, gathered once. */
internal class SavingsData(
    val expenses: List<ExpenseEntry>, val goals: List<SavingsGoal>, val prefs: SavingsPrefs, val today: String,
    val safe: SafeToSave, val pend: PendingAll, val budgets: List<CategoryBudget>,
    val incomes: List<IncomeEntry>, val incomeSources: List<String>, val cardDueDate: String?, val bank: Double,
    /** Where a purchase can be paid from: account id (the expense's source) to its label. */
    val accounts: List<Pair<String, String>> = listOf("Bank" to "Bank", "Cash" to "Cash")
)

private sealed interface Screen { object Tabs : Screen; data class Goal(val id: String) : Screen; data class Save(val req: SaveRequest) : Screen }

/**
 * Savings section. Bottom bar: Savings (tab 20), Auto-save (21), Insights (22).
 * Two screens open from buttons: a goal (tap it) and Save money (any Save button), each with a Back button.
 */
@Composable
fun SavingsTab(viewModel: FinanceViewModel, sv: SavingsViewModel, tab: Int, onTab: (Int) -> Unit, modifier: Modifier = Modifier, snackbarHostState: SnackbarHostState? = null) {
    val expenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val incomes by viewModel.allIncomes.collectAsStateWithLifecycle()
    val budgets by viewModel.allCategoryBudgets.collectAsStateWithLifecycle()
    val incomeCats by viewModel.allIncomeCategories.collectAsStateWithLifecycle()
    val cards by viewModel.allCards.collectAsStateWithLifecycle()
    val bank by viewModel.bankBalance.collectAsStateWithLifecycle()
    val cardDue by viewModel.creditCardDue.collectAsStateWithLifecycle()
    val goals by sv.goals.collectAsStateWithLifecycle()
    val prefs by sv.prefs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val today = todayIso()

    var screen by remember { mutableStateOf<Screen>(Screen.Tabs) }
    var goalForm by remember { mutableStateOf<SavingsGoal?>(null) }
    var newGoal by remember { mutableStateOf(false) }
    var breakdown by remember { mutableStateOf(false) }
    fun toast(m: String) { scope.launch { snackbarHostState?.showSnackbar(m) } }

    val dueDay = cards.firstOrNull { it.dueDay > 0 }?.dueDay
    val data = SavingsData(
        expenses, goals, prefs, today, safeToSave(bank, budgets, expenses, cardDue, prefs.buffer, today),
        pendingAll(expenses, prefs), budgets, incomes, incomeCats.map { it.name }.ifEmpty { listOf("Salary") }, dueDay?.let { nextOnDay(it, today) }, bank,
        listOf("Bank" to "Bank", "Cash" to "Cash") + cards.map { it.source to it.name }.ifEmpty { listOf("Credit Card" to "Credit Card") }
    )
    // Switching tabs closes any open goal or Save screen; Back returns to the tab you were on.
    LaunchedEffect(tab) { screen = Screen.Tabs }
    BackHandler(enabled = screen != Screen.Tabs) { screen = Screen.Tabs }

    if (newGoal || goalForm != null) {
        GoalFormSheet(goalForm, goals, expenses, sv, onDismiss = { newGoal = false; goalForm = null },
            onSaved = { id -> if (goalForm == null) { onTab(20); screen = Screen.Goal(id) }; newGoal = false; goalForm = null },
            onDeleted = { newGoal = false; goalForm = null; screen = Screen.Tabs })
    }
    if (breakdown) SafeBreakdown(data, sv) { breakdown = false }

    val openSave = { amt: Double?, g: String? -> screen = Screen.Save(SaveRequest(amt, g)) }
    val sweep = { screen = Screen.Save(SaveRequest(Math.floor(data.pend.total), null, data.pend)) }
    val s = screen
    when {
        s is Screen.Save -> SaveScreen(data, sv, s.req, modifier, onBack = { screen = Screen.Tabs }, onDone = { screen = Screen.Tabs; toast(it) })
        s is Screen.Goal && goals.any { it.syncId == s.id } -> GoalScreen(data, goals.first { it.syncId == s.id }, sv, modifier, onBack = { screen = Screen.Tabs }, onEdit = { goalForm = it }, onSave = { amt -> openSave(amt, goals.first { g -> g.syncId == s.id }.name) }, toast = ::toast)
        tab == 21 -> AutoSaveScreen(data, sv, modifier, onBack = { onTab(20) }, toast = ::toast)
        tab == 22 -> InsightsScreen(data, sv, modifier, onBack = { onTab(20) })
        else -> HomeScreen(data, modifier, onSave = openSave, onNewGoal = { newGoal = true }, onOpenGoal = { screen = Screen.Goal(it.syncId) }, onSweep = sweep, onBreakdown = { breakdown = true })
    }
}

@Composable
private fun SafeBreakdown(d: SavingsData, sv: SavingsViewModel, onClose: () -> Unit) {
    var buffer by remember { mutableStateOf(d.prefs.buffer.toLong().toString()) }
    AlertDialog(
        onDismissRequest = onClose, title = { Text("How this is worked out") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SafeLine("Bank balance", sInr(d.safe.bank))
                SafeLine("− Fixed bills still to pay this month", sInr(d.safe.bills))
                SafeLine("− Credit card due", sInr(d.safe.card))
                NumberField(buffer, { buffer = it }, "Buffer to keep aside (₹)", Modifier.fillMaxWidth(), maxDigits = 7)
                Text("Rounded down to the nearest ₹50.", fontSize = 12.sp, color = PolishMuted)
            }
        },
        confirmButton = { TextButton(onClick = { sv.updatePrefs { it.copy(buffer = buffer.toDoubleOrNull() ?: 0.0) }; onClose() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}

@Composable private fun SafeLine(label: String, value: String) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 13.sp, color = PolishTextSecondary); Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
    }

@Composable
internal fun ScreenHeader(label: String, onBack: () -> Unit, trailing: @Composable () -> Unit = { Spacer(Modifier.size(36.dp)) }) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        SCircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
        SLabel(label)
        trailing()
    }
}

@Composable
internal fun TitleBlock(eyebrow: String, title: String) = Column {
    SLabel(eyebrow, MediumPurple)
    Text(title, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = PolishTextPrimary)
}

// ------------------------------------------------------------------ 1. Savings

internal val HeroTop = Color(0xFF2A1559)
internal val HeroMid = Color(0xFF1A1240)
internal val HeroBottom = Color(0xFF10162B)
internal val HeroText = Color(0xFFC9B8EE)

@Composable
private fun HomeScreen(d: SavingsData, modifier: Modifier, onSave: (Double?, String?) -> Unit, onNewGoal: () -> Unit, onOpenGoal: (SavingsGoal) -> Unit, onSweep: () -> Unit, onBreakdown: () -> Unit) {
    val total = totalSaved(d.expenses)
    val broken = lastBroken(d.goals)
    val (weeks, thisWeek) = savingsStreak(d.expenses, d.today, broken)
    val ym = d.today.take(7)
    val monthSaved = savedInMonth(d.expenses, ym)
    val monthIncome = d.incomes.filter { it.date.startsWith(ym) }.sumOf { it.amount }
    val waitingItems = d.pend.roundups.items.size + d.pend.rules.sumOf { it.items.size }
    val perGoal = d.goals.map { savedForGoal(d.expenses, it.name).coerceAtLeast(0.0) }
    val perGoalTotal = perGoal.sum()
    val series = savingsSeries(d.expenses, d.today)
    // Last 7 weeks, oldest first: filled when ₹10+ was saved that week, dashed for the current week
    val weekTotals = savesOnly(d.expenses).groupBy { weekStart(it.date) }.mapValues { (_, v) -> v.sumOf { it.amount } }
    val bars = (6 downTo 0).map { i -> val w = addDays(weekStart(d.today), -7 * i); Pair((weekTotals[w] ?: 0.0) >= 10.0 && (broken.isBlank() || w >= weekStart(broken)), i == 0) }
    val safeFrac = if (d.bank > 0) (d.safe.amount / d.bank).toFloat().coerceIn(0.03f, 1f) else 0f

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(top = 16.dp, bottom = 130.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SLabel("Savings · ${monthLabel(ym)}")
                if (weeks > 0 || total > 0) SPill(if (weeks > 0 && !thisWeek) "Save to keep streak" else "On track", if (weeks > 0 && !thisWeek) GoldenOrange else EmeraldGreen)
            }
        }
        // ---- Hero
        item {
            val shape = RoundedCornerShape(26.dp)
            val glowColor = MediumPurple
            Box(Modifier.fillMaxWidth().clip(shape)
                .background(Brush.linearGradient(listOf(HeroTop, HeroMid, HeroBottom)))
                .border(1.dp, Brush.linearGradient(listOf(Color(0xFFC4A0FF).copy(alpha = 0.6f), Color(0xFF6366F1).copy(alpha = 0.15f), EmeraldGreen.copy(alpha = 0.35f))), shape)
                .drawBehind { drawCircle(Brush.radialGradient(listOf(glowColor.copy(alpha = 0.5f), Color.Transparent), center = Offset(size.width - 30.dp.toPx(), 10.dp.toPx()), radius = 130.dp.toPx()), radius = 130.dp.toPx(), center = Offset(size.width - 30.dp.toPx(), 10.dp.toPx())) }
                .padding(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SLabel("Total saved", Color(0xFFD9C2FF))
                        SPill("since ${prettyDay(SAVINGS_START)}", Color(0xFFD9C2FF))
                    }
                    Text(sInr(total), fontSize = 42.sp, fontWeight = FontWeight.SemiBold, color = Color.White, letterSpacing = (-1).sp)
                    if (total > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("▲ ${sInr(monthSaved)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF6EE7B7),
                            modifier = Modifier.clip(CircleShape).background(EmeraldGreen.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 3.dp))
                        Text("this month" + if (monthIncome > 0) " · ${Math.round(monthSaved / monthIncome * 100)}% of income" else "", fontSize = 12.sp, color = HeroText)
                    } else Text("Counting from ${prettyDay(SAVINGS_START)} 2026. Your first save starts the streak.", fontSize = 12.sp, color = HeroText)
                    if (total > 0 && series.size >= 2) Sparkline(series, Modifier.fillMaxWidth().padding(top = 6.dp).height(64.dp))
                    if (perGoalTotal > 0) {
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            perGoal.forEachIndexed { i, v -> if (v > 0) Box(Modifier.weight((v / perGoalTotal).toFloat().coerceAtLeast(0.02f)).fillMaxHeight().clip(CircleShape).background(goalColor(i))) }
                        }
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            d.goals.forEachIndexed { i, g -> if (perGoal[i] > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(goalColor(i)))
                                Text(g.name, fontSize = 11.sp, color = HeroText, maxLines = 1)
                            } }
                        }
                    }
                }
            }
        }
        // ---- Safe to save
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(Brush.verticalGradient(listOf(MediumPurple.copy(alpha = 0.14f), MediumPurple.copy(alpha = 0.04f))))
                .border(1.dp, MediumPurple.copy(alpha = 0.32f), RoundedCornerShape(22.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        SLabel("Safe to save today", MediumPurple)
                        Text(sInr(d.safe.amount), fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                    }
                    Button(onClick = { onSave(d.safe.amount, null) }, enabled = d.safe.amount > 0, shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MediumPurple, contentColor = MaterialTheme.colorScheme.onPrimary, disabledContainerColor = sHighest(), disabledContentColor = PolishMuted),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 13.dp)) {
                        Icon(Icons.Default.Add, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Save", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(MediumPurple.copy(alpha = 0.18f))) {
                    if (safeFrac > 0) Box(Modifier.fillMaxWidth(safeFrac).fillMaxHeight().clip(CircleShape).background(MediumPurple))
                }
                Text(
                    "After ${sInr(d.safe.bills)} bills, ${sInr(d.safe.card)} card due${d.cardDueDate?.let { " on ${prettyDay(it)}" } ?: ""} and a ${sInr(d.safe.buffer)} buffer.",
                    fontSize = 12.sp, color = PolishTextSecondary, modifier = Modifier.clickable(onClick = onBreakdown)
                )
            }
        }
        // ---- Streak
        item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(sMid()).border(1.dp, sHairline(), RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SIconBox(Icons.Default.Bolt, GoldenOrange, 40.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("$weeks", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = GoldenOrange)
                        Text("week streak", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PolishTextPrimary, modifier = Modifier.padding(bottom = 3.dp))
                    }
                    Text(if (weeks > 0 && !thisWeek) "Save ₹10+ by Sunday to keep it" else if (weeks == 0) "Save ₹10+ to start" else "Kept this week", fontSize = 11.sp, color = PolishTextSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    bars.forEach { (on, now) ->
                        Box(Modifier.size(10.dp, 28.dp).clip(RoundedCornerShape(5.dp))
                            .background(if (on) GoldenOrange else sHighest())
                            .let { if (now && !on) it.border(1.5.dp, GoldenOrange, RoundedCornerShape(5.dp)) else it })
                    }
                }
            }
        }
        // ---- Goal pots
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Goal pots", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = PolishTextPrimary)
                Text("+ New", color = MediumPurple, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onNewGoal))
            }
        }
        item {
            if (d.goals.isEmpty()) {
                SPanel(color = sMid()) {
                    Text("No goals yet. Name something you are saving for, like an emergency fund or a trip.", fontSize = 13.sp, color = PolishTextSecondary)
                    SButton("Create a goal", onNewGoal)
                }
            } else LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 0.dp)) {
                itemsIndexed(d.goals) { i, g ->
                    val c = goalColor(i)
                    val saved = savedForGoal(d.expenses, g.name)
                    val used = usedForGoal(d.expenses, g.name)
                    val pct = if (g.target > 0) ((saved + used) / g.target * 100).coerceIn(0.0, 100.0) else 0.0
                    val tag = when { g.lockUntil > d.today -> "Locked"; g.coolDown -> "24h wait"; g.targetDate.isNotBlank() -> monthLabel(g.targetDate.take(7)); else -> "" }
                    val shape = RoundedCornerShape(22.dp)
                    Column(Modifier.width(158.dp).clip(shape)
                        .background(Brush.linearGradient(listOf(c.copy(alpha = 0.22f), sMid())))
                        .border(1.dp, c.copy(alpha = 0.35f), shape).clickable { onOpenGoal(g) }.padding(14.dp)) {
                        SRing(pct, 64.dp, 7.dp, c, "${Math.round(pct)}%", 13)
                        Text(g.name, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = PolishTextPrimary, maxLines = 1, modifier = Modifier.padding(top = 12.dp))
                        Text(if (used > 0) "${sInr(saved)} in pot · ${sInr(used)} spent" else "${sInr(saved)} of ${sInr(g.target)}", fontSize = 11.sp, color = PolishTextSecondary, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                        if (tag.isNotBlank()) Box(Modifier.padding(top = 12.dp)) { SPill(tag, if (tag == "Locked") GoldenOrange else PolishTextSecondary) }
                    }
                }
                item {
                    val shape = RoundedCornerShape(22.dp)
                    Column(Modifier.width(110.dp).height(180.dp).clip(shape).border(1.5.dp, sHairline(), shape).clickable(onClick = onNewGoal),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(sHighest()), contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, null, tint = PolishTextSecondary, modifier = Modifier.size(20.dp)) }
                        Text("New pot", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PolishTextSecondary, modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
        }
        // ---- Round-ups
        if (d.prefs.roundOn || d.prefs.rules.any { it.on }) item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(sMid()).border(1.dp, sHairline(), RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SIconBox(Icons.Default.Bolt, EmeraldGreen)
                Column(Modifier.weight(1f)) {
                    Text("${sInr(d.pend.total)} ${if (d.prefs.rules.any { it.on }) "waiting to sweep" else "round-ups waiting"}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PolishTextPrimary)
                    Text("From $waitingItems purchase${if (waitingItems == 1) "" else "s"}", fontSize = 11.sp, color = PolishTextSecondary)
                }
                Text("Sweep", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (d.pend.total >= 1) EmeraldGreen else PolishMuted,
                    modifier = Modifier.clip(CircleShape).background(if (d.pend.total >= 1) EmeraldGreen.copy(alpha = 0.12f) else sHighest())
                        .border(1.dp, EmeraldGreen.copy(alpha = if (d.pend.total >= 1) 0.35f else 0f), CircleShape)
                        .clickable(enabled = d.pend.total >= 1, onClick = onSweep).padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }
}

/** Running total, one point per day from the start date to today, so a single big save still draws a line. */
internal fun savingsSeries(expenses: List<ExpenseEntry>, today: String): List<Double> {
    val byDay = savingsEntries(expenses).groupBy { it.date }.mapValues { (_, v) -> v.sumOf { it.amount } }
    var run = 0.0
    return (0..daysBetween(SAVINGS_START, today).coerceAtLeast(1)).map { i -> run += byDay[addDays(SAVINGS_START, i)] ?: 0.0; run }
}

/** Running-total line with a soft fill and a dot on the latest point, drawn on the hero card. */
@Composable
internal fun Sparkline(values: List<Double>, modifier: Modifier) {
    val line = Color(0xFFC4A0FF)
    Canvas(modifier) {
        val max = (values.max() * 1.1).coerceAtLeast(1.0)
        val pad = 6.dp.toPx()
        val h = size.height - pad
        val pts = values.mapIndexed { i, v -> Offset(i * size.width / (values.size - 1), (h - (v / max * h)).toFloat() + pad / 2) }
        val path = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        // Faint dashed guide lines at 25%, 50% and 75% of the height, like the artifact.
        val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))
        listOf(0.25f, 0.5f, 0.75f).forEach { f -> drawLine(Color.White.copy(alpha = 0.16f), Offset(0f, size.height * f), Offset(size.width, size.height * f), strokeWidth = 1.dp.toPx(), pathEffect = dash) }
        val fill = Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(fill, Brush.verticalGradient(listOf(line.copy(alpha = 0.35f), Color.Transparent)))
        drawPath(path, line, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        pts.last().let { drawCircle(line.copy(alpha = 0.25f), 9.dp.toPx(), it); drawCircle(line, 5.dp.toPx(), it) }
    }
}

// ------------------------------------------------------------------ 2. Goal pot

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun GoalScreen(d: SavingsData, goal: SavingsGoal, sv: SavingsViewModel, modifier: Modifier, onBack: () -> Unit, onEdit: (SavingsGoal) -> Unit, onSave: (Double?) -> Unit, toast: (String) -> Unit) {
    val color = goalColor(Math.max(0, d.goals.indexOfFirst { it.syncId == goal.syncId }))
    val entries = entriesForGoal(d.expenses, goal.name)
    // `saved` is what is in the pot now; `reached` also counts what was already spent on the goal itself.
    val saved = entries.sumOf { it.amount }
    val used = usedForGoal(d.expenses, goal.name)
    val reached = saved + used
    val pct = if (goal.target > 0) (reached / goal.target * 100).coerceIn(0.0, 100.0) else 0.0
    val pace = goalPace(goal, reached, d.today)
    val nextMilestone = listOf(25, 50, 75, 100).firstOrNull { reached < goal.target * it / 100 }
    var settings by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val locked = goal.lockUntil > d.today
    // A locked goal cannot be removed early (that would defeat the lock); the saves themselves stay in the expenses either way.
    val askDelete = {
        if (locked) toast("Locked until ${prettyDay(goal.lockUntil)} ${goal.lockUntil.take(4)}, so it cannot be deleted yet.")
        else if (saved > 0 && reached < goal.target) toast("A goal with money in it cannot be deleted until it is reached.")
        else confirmDelete = true
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete \"${goal.name}\"?") },
        text = { Text("The goal pot is removed. The money you saved stays in your expenses as Savings.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; settings = false; sv.deleteGoal(goal.syncId); toast("Goal deleted"); onBack() }) { Text("Delete", color = SoftRed) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
    )

    if (settings) ModalBottomSheet(onDismissRequest = { settings = false }, containerColor = sMid()) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(goal.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = PolishTextPrimary)
            SButton("Edit name, target or date", { settings = false; onEdit(goal) }, Modifier.fillMaxWidth(), primary = false)
            LockCard(d, goal, saved, reached, sv, toast)
            TextButton(onClick = { askDelete() }, modifier = Modifier.fillMaxWidth()) { Text("Delete this goal", color = SoftRed, fontWeight = FontWeight.SemiBold) }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(top = 16.dp, bottom = 130.dp)
    ) {
        item { ScreenHeader("Goal pot", onBack, trailing = { SCircleButton(Icons.Default.Settings, "Goal settings") { settings = true } }) }
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(goal.name, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = PolishTextPrimary, textAlign = TextAlign.Center)
                SRing(pct, 150.dp, 12.dp, color, "${Math.round(pct)}%", 30)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(sInr(reached), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                    Text("of ${sInr(goal.target)}", fontSize = 13.sp, color = PolishTextSecondary, modifier = Modifier.padding(bottom = 2.dp))
                }
                if (used > 0) Text("${sInr(saved)} in the pot · ${sInr(used)} already spent on it", fontSize = 12.sp, color = PolishTextSecondary)
                when {
                    reached >= goal.target -> SPill("Goal reached", EmeraldGreen)
                    pace.perMonth != null -> SPill("On pace for ${monthLabel(goal.targetDate.take(7))}", EmeraldGreen)
                    else -> SPill("Edit the goal to add a target date", PolishMuted)
                }
            }
        }
        item { SPanel(color = sMid()) { GoalChart(cumulative(entries.filter { !isSpend(it) }), reached, goal, d.today, color) } }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(25, 50, 75, 100).forEach { m ->
                    val hit = reached >= goal.target * m / 100; val next = m == nextMilestone
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (hit) EmeraldGreen.copy(alpha = 0.12f) else sMid())
                            .border(1.dp, if (hit) EmeraldGreen.copy(alpha = 0.4f) else if (next) MediumPurple.copy(alpha = 0.5f) else sHairline(), RoundedCornerShape(10.dp))
                            .padding(vertical = 10.dp), contentAlignment = Alignment.Center
                    ) { Text((if (hit) "✓ " else "") + if (m == 100) goal.name.split(" ").first() + "!" else "$m%", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (hit) EmeraldGreen else if (next) MediumPurple else PolishMuted) }
                }
            }
        }
        item {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(100.0, 500.0, 1000.0).forEach { SChip("+${sInr(it)}") { onSave(it) } }
                SChip("Custom", selected = true) { onSave(null) }
            }
        }
        item {
            SPanel(color = sMid()) {
                Text("Recent", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = PolishTextPrimary)
                if (goal.brokenAt.isNotBlank()) Text("Lock ended early on ${prettyDay(goal.brokenAt)} ${goal.brokenAt.take(4)}.", fontSize = 12.sp, color = GoldenOrange)
                if (entries.isEmpty()) Text("Nothing saved to this goal yet. Use the buttons above to make your first save.", fontSize = 13.sp, color = PolishMuted)
                entries.take(8).forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(color = sHairline())
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(kindOf(e), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PolishTextPrimary)
                            Text(if (e.date == d.today) "Today" else prettyDay(e.date), fontSize = 11.sp, color = PolishTextSecondary)
                        }
                        Text(sInrSigned(e.amount), fontWeight = FontWeight.SemiBold, color = if (e.amount < 0) SoftRed else EmeraldGreen)
                    }
                }
            }
        }
        item { SButton("Add money", { onSave(null) }, Modifier.fillMaxWidth()) }
        item { PotExit(d, goal, saved, reached, sv, toast) }
        item { TextButton(onClick = { askDelete() }, modifier = Modifier.fillMaxWidth()) { Text("Delete this goal", color = SoftRed, fontWeight = FontWeight.SemiBold) } }
    }
}

@Composable
private fun GoalChart(points: List<Pair<String, Double>>, saved: Double, goal: SavingsGoal, today: String, color: Color) {
    val first = points.firstOrNull()?.first ?: today
    val min = if (first >= today) addDays(today, -6) else first
    val end = if (goal.targetDate > today) goal.targetDate else addDays(today, Math.max(6, Math.round(daysBetween(min, today) * 0.4).toInt()))
    val span = Math.max(1, daysBetween(min, end)).toDouble()
    val yMax = Math.max(Math.max(goal.target, saved), 1.0)
    val grid = sHairline(); val accent = MediumPurple
    Column {
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val w = size.width; val h = size.height; val padY = 8f
            fun x(date: String) = (daysBetween(min, date) / span * w).toFloat()
            fun y(v: Double) = (padY + (1 - v / yMax) * (h - 2 * padY)).toFloat()
            listOf(0.25f, 0.5f, 0.75f).forEach { f -> drawLine(grid, Offset(0f, padY + f * (h - 2 * padY)), Offset(w, padY + f * (h - 2 * padY)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 10f))) }
            val pts = listOf(min to 0.0) + points.filter { it.first >= min } + listOf(today to saved)
            val line = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(x(p.first), y(p.second)) else lineTo(x(p.first), y(p.second)) } }
            val area = Path().apply { addPath(line); lineTo(x(today), y(0.0)); lineTo(x(min), y(0.0)); close() }
            drawPath(area, color.copy(alpha = 0.16f))
            drawPath(line, color, style = Stroke(6f, cap = StrokeCap.Round))
            if (goal.targetDate > today && saved < goal.target)
                drawLine(accent, Offset(x(today), y(saved)), Offset(x(goal.targetDate), y(goal.target)), 5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 14f)))
            drawCircle(color.copy(alpha = 0.22f), 18f, Offset(x(today), y(saved))); drawCircle(color, 9f, Offset(x(today), y(saved)))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(prettyDay(min), fontSize = 10.sp, color = PolishMuted)
            Text("Today", fontSize = 10.sp, color = PolishMuted)
            Text(if (goal.targetDate > today) "${prettyDay(goal.targetDate)} · ${sInr(goal.target)}" else sInr(goal.target), fontSize = 10.sp, color = PolishMuted)
        }
    }
}

// ------------------------------------------------------------------ lock, wait and withdraw (inside the goal's settings)

private val LOCK_TYPES = listOf(
    Triple("goal", "Goal purchases allowed", "Money leaves only against a real purchase that is already logged."),
    Triple("strict", "Strict", "Nothing leaves this pot until the lock ends.")
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun LockCard(d: SavingsData, goal: SavingsGoal, saved: Double, reached: Double, sv: SavingsViewModel, toast: (String) -> Unit) {
    val locked = goal.lockUntil > d.today
    val done = reachedGoal(goal, reached)
    val exit = exitFor(goal, d.today, true) // the lock's own rule, shown even before the goal is reached
    val waiting = !locked && goal.wdAmount > 0 && goal.wdAt.isNotBlank()
    val ready = waiting && isReady(goal.wdAt)
    val breaking = locked && goal.reqKind == "break"
    var open by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var type by remember { mutableStateOf("goal") }
    val withdraw = { amount: Double ->
        sv.withdraw(goal, amount)
        val pace = goalPace(goal, reached - amount, d.today)
        toast("Withdrew ${sInr(amount)} from ${goal.name}." + when {
            pace.left <= 0 -> ""
            pace.perMonth != null -> " To still reach the goal by ${monthLabel(goal.targetDate.take(7))} you now need ${sInr(pace.perMonth)} a month."
            else -> " You are now ${sInr(pace.left)} short of the goal."
        })
    }

    if (open) {
        var amount by remember { mutableStateOf("") }
        val n = amount.toDoubleOrNull() ?: 0.0
        AlertDialog(
            onDismissRequest = { open = false }, title = { Text("Withdraw from ${goal.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField(amount, { amount = it }, "Amount (up to ${sInr(saved)})", Modifier.fillMaxWidth())
                    if (n > saved) Text("You only have ${sInr(saved)} in this goal.", fontSize = 12.sp, color = GoldenOrange)
                    Text("Is this really needed? You are ${if (goal.target > 0) Math.round(saved / goal.target * 100) else 0}% of the way to ${sInr(goal.target)}.", fontSize = 13.sp, color = PolishTextSecondary)
                    Text("Recorded as a negative Savings expense, so your bank balance goes back up.", fontSize = 12.sp, color = PolishMuted)
                }
            },
            confirmButton = {
                TextButton(enabled = n > 0 && n <= saved, onClick = {
                    if (goal.coolDown) { sv.saveGoal(goal.copy(wdAmount = n, wdAt = nowStamp())); toast("Withdrawal of ${sInr(n)} requested. You can confirm it in 24 hours.") }
                    else withdraw(n)
                    open = false
                }) { Text(if (goal.coolDown) "Request (confirm in 24 hours)" else "Withdraw now") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
        )
    }

    @Composable fun typeRow(t: Triple<String, String, String>, on: Boolean, onClick: () -> Unit) =
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (on) MediumPurple else sHairline(), CircleShape), contentAlignment = Alignment.Center) { if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(MediumPurple)) }
            Column {
                Text(t.second, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PolishTextPrimary)
                Text(t.third, fontSize = 11.sp, color = PolishTextSecondary)
            }
        }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SIconBox(Icons.Default.Lock, GoldenOrange)
            Column(Modifier.weight(1f)) {
                Text(if (locked) "Locked until ${prettyDay(goal.lockUntil)} ${goal.lockUntil.take(4)}" else "Lock this goal", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PolishTextPrimary)
                Text(when {
                    !locked -> "Set the rules now, while you are not tempted."
                    exit == "claim" -> "Goal purchases allowed: money leaves only against a real purchase you claim. The type cannot be changed."
                    exit == "strict" -> "Strict: nothing leaves this pot before then. The type cannot be changed."
                    else -> "This lock has no type yet. Choose it once; it cannot be changed after that."
                }, fontSize = 11.sp, color = PolishTextSecondary)
            }
            SSwitch(locked || choosing) { on -> if (locked) toast("A lock cannot be switched off. Use \"End the lock early\" below if it is an emergency.") else choosing = on }
        }
        if (exit == "choose") LOCK_TYPES.forEach { t -> typeRow(t, false) { sv.saveGoal(goal.copy(lockMode = t.first)) } }
        if (choosing && !locked) {
            LOCK_TYPES.forEach { t -> typeRow(t, type == t.first) { type = t.first } }
            Text("How long? A lock cannot be loosened or removed with a tap.", fontSize = 12.sp, color = PolishTextSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30 to "30 days", 90 to "90 days", 180 to "6 months", 365 to "1 year").forEach { (days, label) ->
                    SChip(label) { sv.saveGoal(goal.copy(lockUntil = addDays(d.today, days), lockMode = type, reqKind = "", reqRef = "", reqAt = "", wdAmount = 0.0, wdAt = "")); choosing = false }
                }
            }
        }
        HorizontalDivider(color = sHairline())
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("24-hour wait", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PolishTextPrimary)
                Text("Withdrawals are asked for first and confirmed a day later. Spending goes through \"Claim a purchase\".", fontSize = 11.sp, color = PolishTextSecondary)
            }
            SSwitch(goal.coolDown) { sv.saveGoal(goal.copy(coolDown = it)) }
        }
        HorizontalDivider(color = sHairline())
        when {
            !done -> {
                Text("Nothing can be taken out yet", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PolishTextPrimary)
                Text("Money stays in this pot until it reaches ${sInr(goal.target)}. ${sInr(goal.target - reached)} to go. There is no early exit, and the target cannot be lowered to get around it.", fontSize = 11.sp, color = PolishTextSecondary)
            }
            breaking -> {
                Text("Ending the lock early", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PolishTextPrimary)
                Text((if (isReady(goal.reqAt)) "The 24 hours are up. End the lock if you still need to." else "You can end it after ${whenReady(goal.reqAt)}.") + " Your streak will start again.", fontSize = 11.sp, color = PolishTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SButton("Keep the lock", { sv.saveGoal(goal.copy(reqKind = "", reqRef = "", reqAt = "")) }, primary = false)
                    SButton("End lock", {
                        sv.saveGoal(goal.copy(lockUntil = "", lockMode = "", reqKind = "", reqRef = "", reqAt = "", brokenAt = d.today))
                        toast("The lock on ${goal.name} has ended early. Your streak starts again from this week.")
                    }, enabled = isReady(goal.reqAt), danger = true)
                }
            }
            locked -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("End the lock early", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PolishTextPrimary)
                    Text(if (goal.reqKind == "claim") "Cancel the waiting claim first." else "For emergencies. You ask now and confirm after 24 hours. The lock then ends, your streak starts again and it stays in this pot's history.", fontSize = 11.sp, color = PolishTextSecondary)
                }
                SButton("Ask", { sv.saveGoal(goal.copy(reqKind = "break", reqRef = "", reqAt = nowStamp())); toast("Asked to end the lock on ${goal.name}. You can confirm in 24 hours.") }, primary = false, enabled = goal.reqKind != "claim")
            }
            waiting -> {
                Text("Withdrawal of ${sInr(goal.wdAmount)} ${if (ready) "is ready" else "is waiting"}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PolishTextPrimary)
                Text(if (ready) "The 24 hours are up. Confirm if you still want it." else "Available after ${whenReady(goal.wdAt)}.", fontSize = 11.sp, color = PolishTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SButton("Cancel", { sv.saveGoal(goal.copy(wdAmount = 0.0, wdAt = "")) }, primary = false)
                    SButton("Withdraw", { withdraw(goal.wdAmount) }, enabled = ready && goal.wdAmount <= saved)
                }
            }
            else -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Withdraw money", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PolishTextPrimary)
                    Text(if (saved <= 0) "Nothing saved here yet." else "Takes it back to your bank balance and sets the goal back.", fontSize = 11.sp, color = PolishTextSecondary)
                }
                SButton("Withdraw…", { open = true }, primary = false, enabled = saved > 0)
            }
        }
    }
}
