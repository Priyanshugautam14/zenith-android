package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ui.theme.*
import com.example.data.cardStats
import com.example.data.prettyDay
import com.example.data.todayIso
import com.example.viewmodel.FinanceViewModel
import java.util.*

@Composable
fun HomeHubTab(
    viewModel: FinanceViewModel,
    calendarViewModel: com.example.presentation.calendar.viewmodel.CalendarViewModel,
    modifier: Modifier = Modifier,
    onNavigateToFinance: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToTransactions: () -> Unit = {},
    onNavigateToSavings: () -> Unit = {},
    onNavigateToCards: () -> Unit = {},
    onNavigateToInvest: () -> Unit = {},
    investViewModel: com.example.viewmodel.InvestViewModel,
    /** Latest day a savings lock was ended early; the streak restarts from that week. */
    streakBroken: String = ""
) {
    val totalExpenses by viewModel.totalExpenses.collectAsStateWithLifecycle()
    val budgets by viewModel.allCategoryBudgets.collectAsStateWithLifecycle()
    val totalBudget = budgets.sumOf { it.budgetAmount }
    
    val spentPercentage = if (totalBudget > 0) (totalExpenses / totalBudget).coerceIn(0.0, 1.0) else 0.0

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val userFirstName = currentUser?.displayName?.split(" ")?.firstOrNull() ?: "User"
    
    val weeklyTrend by viewModel.expenseTrend.collectAsStateWithLifecycle()
    val selectedPeriod by viewModel.selectedTrendPeriod.collectAsStateWithLifecycle()

    val calendarUiState by calendarViewModel.uiState.collectAsStateWithLifecycle()
    val nextMeeting = calendarUiState.events.firstOrNull { it.startTime > System.currentTimeMillis() }

    var showMagicPaste by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val allExpenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val allCards by viewModel.allCards.collectAsStateWithLifecycle()
    val allCardPayments by viewModel.allCardPayments.collectAsStateWithLifecycle()
    val detectedPending by viewModel.pendingTransactions.collectAsStateWithLifecycle()
    
    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good Morning"
        in 12..16 -> "Good Afternoon"
        in 17..20 -> "Good Evening"
        else -> "Good Night"
    }

    // ---- numbers for the page ----
    val ym = String.format(Locale.US, "%04d-%02d", Calendar.getInstance().get(Calendar.YEAR), Calendar.getInstance().get(Calendar.MONTH) + 1)
    val today = todayIso()
    val fmtMoney = { v: Double -> "₹" + String.format(Locale("en", "IN"), "%,.0f", kotlin.math.abs(v)) }
    val calNow = Calendar.getInstance()
    val daysLeft = calNow.getActualMaximum(Calendar.DAY_OF_MONTH) - calNow.get(Calendar.DAY_OF_MONTH)
    val remaining = totalBudget - totalExpenses
    val onTrack = remaining >= 0
    val pulseTone = if (onTrack) EmeraldGreen else SoftRed
    val dateLine = java.text.SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date()) + " · $daysLeft days left in this cycle"
    // Over-budget categories this month (budget set and spent beyond it)
    val spentByCat = allExpenses.filter { it.date.startsWith(ym) }.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }
    val overCats = budgets.filter { it.budgetAmount > 0 && (spentByCat[it.category] ?: 0.0) > it.budgetAmount }
        .map { it.category to ((spentByCat[it.category] ?: 0.0) - it.budgetAmount) }.sortedByDescending { it.second }
    val cardStatsList = allCards.map { cardStats(it, allExpenses, allCardPayments, today) }
    val cardDue = cardStatsList.sumOf { it.due.coerceAtLeast(0.0) }
    val soonestCard = cardStatsList.filter { it.due > 0 && it.nextDue != null }.minByOrNull { it.daysToDue ?: Int.MAX_VALUE }
    // 7 bars: the last 7 days, or the longer periods grouped into 7 equal slices
    val bars: List<Pair<String, Double>> = if (weeklyTrend.size <= 7) weeklyTrend.map { (d, v) -> weekdayInitial(d) to v }
        else { val per = (weeklyTrend.size + 6) / 7; weeklyTrend.chunked(per).map { "" to it.sumOf { p -> p.second } } }
    val barMax = bars.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0

    // ---- extra numbers for the Overview
    val incomes by viewModel.allIncomes.collectAsStateWithLifecycle()
    val bank by viewModel.bankBalance.collectAsStateWithLifecycle()
    val pf by investViewModel.portfolio.collectAsStateWithLifecycle()
    val invSips by investViewModel.sips.collectAsStateWithLifecycle()
    val invTxns by investViewModel.txns.collectAsStateWithLifecycle()
    val invUnmatched by investViewModel.unmatched.collectAsStateWithLifecycle()

    val monthExp = allExpenses.filter { it.date.startsWith(ym) }
    val moneyOut = monthExp.sumOf { it.amount }
    val savedMonth = monthExp.filter { com.example.data.isSavings(it) }.sumOf { it.amount }
    val investedMonth = monthExp.filter { it.category.trim().equals(com.example.data.INVEST_CATEGORY, ignoreCase = true) }.sumOf { it.amount }
    val moneyIn = incomes.filter { it.date.startsWith(ym) }.sumOf { it.amount }
    // "Spent today" is everyday spending: money moved into savings or investments is not counted as spent.
    val todaySpend = allExpenses.filter { it.date == today && it.amount > 0 && !com.example.data.isSavings(it) && !it.category.trim().equals(com.example.data.INVEST_CATEGORY, ignoreCase = true) }
    val savedTotal = com.example.data.totalSaved(allExpenses)
    val (streakWeeks, _) = com.example.data.savingsStreak(allExpenses, today, streakBroken)
    val dueNow = cardDue.coerceAtLeast(0.0)
    val netWorth = bank + savedTotal + pf.value - dueNow
    val withLimit = allCards.indices.filter { allCards[it].creditLimit > 0 }
    val availableLimit = withLimit.sumOf { cardStatsList[it].available ?: 0.0 }
    val sipStatuses = invSips.map { com.example.data.sipStatus(it, invTxns, today) }
    val missedSips = sipStatuses.filter { it.state == com.example.data.SipState.NOT_SEEN }
    val cats = budgets.filter { it.budgetAmount > 0 }.map { OvCat(it.category, spentByCat[it.category] ?: 0.0, it.budgetAmount) }.sortedByDescending { it.spent }
    // Bills, SIPs and payments that repeat most months, for the next 30 days.
    val horizon = com.example.data.addDays(today, 30)
    val coming = buildList {
        allCards.forEachIndexed { i, c ->
            val st = cardStatsList[i]
            if (st.due > 0 && st.nextDue != null && st.nextDue <= horizon) add(OvComing(st.nextDue, if (allCards.size > 1) "${c.name} bill" else "Credit card bill", st.daysToDue?.let { if (it == 0) "today" else if (it == 1) "tomorrow" else "in $it days" } ?: "", st.due))
        }
        sipStatuses.filter { it.sip.active }.forEach { st ->
            val d = com.example.data.nextSipDate(st, today)
            if (d <= horizon) add(OvComing(d, "SIP · " + (pf.items.firstOrNull { it.h.syncId == st.sip.holdingId }?.h?.name ?: "Investment"), "recorded when the debit is seen", st.sip.amount))
        }
        val plain = allExpenses.filter { !com.example.data.isSavings(it) && !it.category.trim().equals(com.example.data.INVEST_CATEGORY, ignoreCase = true) }
        (allCards.map { it.source } + "Bank").distinct().flatMap { com.example.data.findSubscriptions(plain, it) }
            .filter { it.next in today..horizon }.forEach { add(OvComing(it.next, it.name, "usually repeats · seen in ${it.times} months", it.amount)) }
    }.sortedBy { it.date }.take(6)
    val recent = (allExpenses.map { Triple(it.date + " " + it.time, OvRecent(it.description.ifBlank { it.category }, "${prettyDay(it.date)} · ${it.category}", it.amount, false), 0) } +
        incomes.map { Triple(it.date + " " + it.time, OvRecent(it.description.ifBlank { it.source }, "${prettyDay(it.date)} · ${it.source}", it.amount, true), 0) })
        .sortedByDescending { it.first }.take(4).map { it.second }

    // ---- Needs attention
    val attention = buildList<@Composable () -> Unit> {
        if (overCats.isNotEmpty()) add {
            AttentionRow(SoftRed,
                if (overCats.size == 1) "${overCats[0].first} is over budget" else "${overCats.size} categories over budget",
                "${overCats[0].first} by ${fmtMoney(overCats[0].second)}" + (if (overCats.size > 1) " is the largest" else ""), "View", onNavigateToFinance)
        }
        if (cardDue > 0) add {
            val days = soonestCard?.daysToDue
            AttentionRow(if (days != null && days <= 3) SoftRed else GoldenOrange,
                "Card bill ${fmtMoney(cardDue)}" + (soonestCard?.nextDue?.let { " due ${prettyDay(it)}" } ?: ""),
                when (days) { null -> ""; 0 -> "Today"; 1 -> "Tomorrow"; else -> "In $days days" }, "Open", onNavigateToCards)
        }
        missedSips.forEach { st ->
            add {
                AttentionRow(SoftRed, "${pf.items.firstOrNull { it.h.syncId == st.sip.holdingId }?.h?.name ?: "SIP"} SIP not seen",
                    "${fmtMoney(st.sip.amount)} was due on ${prettyDay(st.due)}", "Check", onNavigateToInvest)
            }
        }
        if (invUnmatched.isNotEmpty()) add {
            AttentionRow(MediumPurple, "${invUnmatched.size} Investment expense${if (invUnmatched.size == 1) "" else "s"} to match",
                "${fmtMoney(invUnmatched.sumOf { it.amount })} not tied to a fund or stock yet", "Match", onNavigateToInvest)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 120.dp)
    ) {
        // ---- Greeting
        item {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("$greeting, $userFirstName", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = PolishTextPrimary)
                    Text(dateLine, fontSize = 12.5.sp, color = PolishTextSecondary)
                }
                // Calendar has no slot in the bottom bar: it opens from here, or from the Meetings block further down.
                CalendarIconButton(onClick = onNavigateToCalendar)
                Spacer(Modifier.width(8.dp))
                // Income & expenses: add one by hand or look through the history
                TransactionsIconButton(onClick = onNavigateToTransactions)
            }
        }

        // ---- Three answers first: today's spend, the next meeting, how much needs you
        item { OvTri(todaySpend.sumOf { it.amount }, todaySpend.size, nextMeeting, attention.size + detectedPending.size, onNavigateToTransactions, onNavigateToCalendar) }

        // ---- Net worth and the four accounts
        item {
            OvAccounts(
                netWorth = netWorth, netNote = "bank + savings + investments\n− card bill",
                bank = bank, bankSub = "in your account now",
                cardValue = if (allCards.isEmpty()) "Add a card" else if (dueNow > 0) fmtMoney(dueNow) else "No bill",
                cardSub = if (allCards.isEmpty()) "Track limit and bill due"
                    else listOfNotNull(
                        if (dueNow > 0) soonestCard?.nextDue?.let { "due ${prettyDay(it)}" } else "nothing due",
                        if (withLimit.isNotEmpty()) (if (availableLimit < 0) "limit over by ${fmtMoney(availableLimit)}" else "${fmtMoney(availableLimit)} limit left") else null
                    ).joinToString(" · "),
                cardTone = if (dueNow > 0) (if ((soonestCard?.daysToDue ?: 99) <= 3) SoftRed else GoldenOrange) else PolishTextPrimary,
                saved = savedTotal, savedSub = (if (streakWeeks > 0) "$streakWeeks wk streak · " else "") + "${fmtMoney(savedMonth)} this month",
                investValue = if (pf.items.isEmpty()) "Start" else fmtMoney(pf.value),
                investSub = if (pf.items.isEmpty()) "Track funds and stocks" else "${com.example.data.signedInr(pf.gain)} overall" + (if (pf.items.any { it.h.prevPrice > 0 }) " · today ${com.example.data.signedInr(pf.dayChange)}" else ""),
                investSubTone = if (pf.items.isEmpty()) PolishTextSecondary else if (pf.gain >= 0) EmeraldGreen else SoftRed,
                onBank = onNavigateToFinance, onCards = onNavigateToCards, onSavings = onNavigateToSavings, onInvest = onNavigateToInvest
            )
        }

        if (detectedPending.isNotEmpty()) {
            item { DetectedTransactionsCard(viewModel = viewModel, items = detectedPending) }
        }

        if (attention.isNotEmpty()) {
            item { OvHeader("Needs attention", badge = "${attention.size}") }
            item {
                val shape = RoundedCornerShape(16.dp)
                Column(Modifier.fillMaxWidth().clip(shape).background(sMid()).border(1.dp, sHairline(), shape).padding(horizontal = 12.dp, vertical = 2.dp)) {
                    attention.forEachIndexed { i, row ->
                        if (i > 0) HorizontalDivider(color = sHairline())
                        row()
                    }
                }
            }
        }

        // ---- This cycle
        item { OvHeader("This cycle", action = "1 – ${calNow.getActualMaximum(Calendar.DAY_OF_MONTH)} " + java.text.SimpleDateFormat("MMM", Locale.ENGLISH).format(Date())) }
        item {
            OvCycle(
                moneyIn = moneyIn, moneyOut = moneyOut, spending = moneyOut - savedMonth - investedMonth, saved = savedMonth, invested = investedMonth,
                budget = totalBudget, daysLeft = daysLeft, cats = cats.take(4), catCount = cats.size, bars = bars, period = selectedPeriod,
                onPeriod = { viewModel.selectedTrendPeriod.value = it }, onSeeAll = onNavigateToFinance, onLog = { showMagicPaste = true }
            )
        }

        // ---- Meetings
        item { OvHeader("Meetings", action = "Open calendar ›", onAction = onNavigateToCalendar) }
        item { OvMeetings(calendarUiState.events, onNavigateToCalendar) }

        // ---- Coming up
        item { OvHeader("Coming up", action = "next 30 days") }
        item { OvComingUp(coming) }

        // ---- Recent
        item { OvHeader("Recent", action = "All transactions ›", onAction = onNavigateToTransactions) }
        item { OvRecentList(recent, onNavigateToTransactions) }
    }

    if (showMagicPaste) {
        Dialog(onDismissRequest = { showMagicPaste = false }) {
            Box(modifier = Modifier.padding(16.dp)) {
                SmartMessageParserCard(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun CommitmentItem(
    title: String,
    subtitle: String,
    time: String,
    date: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            modifier = Modifier.size(60.dp),
            shape = RoundedCornerShape(10.dp),
            color = LightPurple
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val parts = date.split("-")
                val day = parts.getOrNull(2) ?: "01"
                val monthNum = parts.getOrNull(1)?.toIntOrNull() ?: 1
                val monthStr = listOf("", "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC").getOrNull(monthNum) ?: "JAN"
                
                Text(monthStr, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MediumPurple)
                Text(day, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = DeepPurple)
            }
        }
        Column {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = PolishTextPrimary, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(14.dp), tint = PolishTextSecondary)
                Text(time, fontSize = 12.sp, color = PolishTextSecondary)
            }
            Text(subtitle, fontSize = 12.sp, color = PolishTextSecondary, maxLines = 1)
        }
    }
}

@Composable
fun ZenithTrendGraph(
    data: List<Pair<String, Double>>,
    modifier: Modifier = Modifier,
    color: Color
) {
    if (data.isEmpty()) return
    
    val maxVal = data.maxOf { it.second }.coerceAtLeast(1.0)
    
    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val spacing = width / (data.size - 1).coerceAtLeast(1)
        
        val points = data.mapIndexed { index, pair ->
            val x = index * spacing
            val y = height - (pair.second / maxVal * height).toFloat()
            androidx.compose.ui.geometry.Offset(x, y)
        }
        
        val path = Path().apply {
            if (points.isNotEmpty()) {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    // Smooth curve using cubicTo
                    val prevPoint = points[i - 1]
                    val currPoint = points[i]
                    cubicTo(
                        (prevPoint.x + currPoint.x) / 2, prevPoint.y,
                        (prevPoint.x + currPoint.x) / 2, currPoint.y,
                        currPoint.x, currPoint.y
                    )
                }
            }
        }
        
        // Draw Area Fill
        val fillPath = androidx.compose.ui.graphics.Path().apply {
            addPath(path)
            lineTo(points.last().x, height)
            lineTo(points.first().x, height)
            close()
        }
        
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(color.copy(alpha = 0.2f), Color.Transparent),
                startY = 0f,
                endY = height
            )
        )
        
        // Draw Line
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )
        
        // Draw dots at points
        points.forEach { point ->
            drawCircle(
                color = color,
                radius = 3.dp.toPx(),
                center = point
            )
        }
    }
}

private fun weekdayInitial(date: String): String = try {
    java.text.SimpleDateFormat("EEEEE", Locale.getDefault()).format(java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!)
} catch (e: Exception) { "" }

@Composable
private fun AttentionRow(dot: Color, title: String, subtitle: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(dot))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PolishTextPrimary)
            if (subtitle.isNotBlank()) Text(subtitle, fontSize = 11.sp, color = PolishTextSecondary)
        }
        Text(action, color = MediumPurple, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
