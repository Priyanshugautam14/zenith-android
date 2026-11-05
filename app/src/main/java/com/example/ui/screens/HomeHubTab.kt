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
    onNavigateToTasks: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToSavings: () -> Unit = {},
    onNavigateToCards: () -> Unit = {}
) {
    val totalExpenses by viewModel.totalExpenses.collectAsStateWithLifecycle()
    val budgets by viewModel.allCategoryBudgets.collectAsStateWithLifecycle()
    val totalBudget = budgets.sumOf { it.budgetAmount }
    
    val spentPercentage = if (totalBudget > 0) (totalExpenses / totalBudget).coerceIn(0.0, 1.0) else 0.0

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val userFirstName = currentUser?.displayName?.split(" ")?.firstOrNull() ?: "User"
    
    val weeklyTrend by viewModel.expenseTrend.collectAsStateWithLifecycle()
    val selectedPeriod by viewModel.selectedTrendPeriod.collectAsStateWithLifecycle()
    val pendingTasks by viewModel.pendingTasksSummary.collectAsStateWithLifecycle()
    val priorityTasks = pendingTasks.sortedByDescending { it.priority }
    val personalTasks = pendingTasks.filter { it.workspace.equals("Personal", ignoreCase = true) }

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

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 120.dp)
    ) {
        // ---- Greeting
        item {
            Column(Modifier.padding(top = 4.dp)) {
                Text("$greeting, $userFirstName", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = PolishTextPrimary)
                Text(dateLine, fontSize = 12.5.sp, color = PolishTextSecondary)
            }
        }

        // ---- Spend vs budget
        item {
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier.fillMaxWidth().clip(shape)
                    .background(Brush.linearGradient(listOf(pulseTone.copy(alpha = 0.14f), sMid())))
                    .border(1.dp, pulseTone.copy(alpha = 0.28f), shape).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SLabel("Spent vs budget")
                    SPill(if (onTrack) "${fmtMoney(remaining)} left" else "Over by ${fmtMoney(remaining)}", pulseTone)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    SRing(spentPercentage * 100, 76.dp, 9.dp, pulseTone, "${Math.round(spentPercentage * 100)}%", 15)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(fmtMoney(totalExpenses), fontSize = 23.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, letterSpacing = (-0.5).sp)
                        Text("of ${fmtMoney(totalBudget)} budgeted", fontSize = 12.sp, color = PolishTextSecondary)
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SPill((if (onTrack && totalBudget > 0) fmtMoney(remaining / (daysLeft + 1)) else "₹0") + " / day left", PolishTextSecondary)
                            Text("Log", fontSize = 12.sp, color = MediumPurple, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { showMagicPaste = true })
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(when (selectedPeriod) { "7D" -> "Last 7 days"; "1M" -> "Last 30 days"; "3M" -> "Last 90 days"; else -> "Last 7 days" }, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = PolishTextPrimary)
                    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf("7D", "1M", "3M").forEach { period ->
                            val on = selectedPeriod == period
                            Text(period, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (on) PolishTextPrimary else PolishTextSecondary,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                                    .clickable { viewModel.selectedTrendPeriod.value = period }.padding(horizontal = 9.dp, vertical = 4.dp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(70.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Bottom) {
                    bars.forEachIndexed { i, (label, v) ->
                        val isPeak = v == barMax && v > 0
                        val isLast = i == bars.lastIndex
                        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            Box(Modifier.fillMaxWidth().height((6 + (v / barMax * 34)).dp).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(when { isPeak && !onTrack -> SoftRed; isLast -> MediumPurple; else -> sHighest() }))
                            Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = PolishMuted, lineHeight = 11.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }

        if (detectedPending.isNotEmpty()) {
            item { DetectedTransactionsCard(viewModel = viewModel, items = detectedPending) }
        }

        // ---- Needs attention
        val attention = buildList<@Composable () -> Unit> {
            if (overCats.isNotEmpty()) add {
                AttentionRow(SoftRed,
                    if (overCats.size == 1) "${overCats[0].first} is over budget" else "${overCats[0].first} and ${overCats.size - 1} more are over budget",
                    overCats.take(2).joinToString(" · ") { "${it.first} by ${fmtMoney(it.second)}" }, "View", onNavigateToFinance)
            }
            if (cardDue > 0) add {
                val days = soonestCard?.daysToDue
                AttentionRow(if (days != null && days <= 3) SoftRed else GoldenOrange,
                    "Card bill ${fmtMoney(cardDue)}" + (soonestCard?.nextDue?.let { " due ${prettyDay(it)}" } ?: ""),
                    when (days) { null -> ""; 0 -> "Today"; 1 -> "Tomorrow"; else -> "In $days days" }, "Open", onNavigateToCards)
            }
        }
        if (attention.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Needs attention", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = PolishTextPrimary)
                    SPill("${attention.size}", GoldenOrange)
                }
            }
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

        // ---- Money
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Money", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = PolishTextPrimary)
                Text("tap a card to open it", fontSize = 12.sp, color = PolishTextSecondary)
            }
        }
        item { HomeSavingsAndCards(allExpenses, allCards, allCardPayments, onNavigateToSavings, onNavigateToCards) }

        // ---- Today
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Today", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = PolishTextPrimary)
                Text("Calendar", color = MediumPurple, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onNavigateToCalendar() })
            }
        }
        item {
            val shape = RoundedCornerShape(18.dp)
            Column(Modifier.fillMaxWidth().clip(shape).background(sMid()).border(1.dp, sHairline(), shape).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (nextMeeting != null) {
                    val sdfTime = java.text.SimpleDateFormat("h:mm a", Locale.getDefault())
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(if (nextMeeting.isAllDay) "All day" else sdfTime.format(Date(nextMeeting.startTime)).lowercase(), fontSize = 11.sp, color = PolishTextSecondary, modifier = Modifier.width(58.dp).padding(top = 2.dp), maxLines = 1)
                        Column(Modifier.weight(1f)) {
                            Text(nextMeeting.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PolishTextPrimary)
                            if (nextMeeting.accountEmail.isNotBlank()) Text(nextMeeting.accountEmail, fontSize = 11.5.sp, color = PolishTextSecondary, maxLines = 1)
                        }
                    }
                } else Text("No upcoming events", fontSize = 13.sp, color = PolishTextSecondary)
                HorizontalDivider(color = sHairline())
                if (priorityTasks.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SIconBox(Icons.Default.Check, EmeraldGreen, 32.dp)
                        Column(Modifier.weight(1f)) {
                            Text("All tasks done", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PolishTextPrimary)
                            Text("No open tasks today", fontSize = 11.sp, color = PolishTextSecondary)
                        }
                        Text("+ Task", color = MediumPurple, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onNavigateToTasks() })
                    }
                } else {
                    priorityTasks.take(3).forEach { task ->
                        TaskSummaryItem(task = task, onStatusToggle = {
                            val next = if (task.status == "Pending") "In-Progress" else "Completed"
                            viewModel.updateTaskStatus(task, next)
                        })
                    }
                    if (priorityTasks.size > 3) Text("+ ${priorityTasks.size - 3} more tasks", fontSize = 12.sp, color = MediumPurple, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onNavigateToTasks() })
                }
            }
        }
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
fun TaskSummaryItem(task: com.example.data.model.Task, onStatusToggle: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onStatusToggle() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)),
        shape = RoundedCornerShape(10.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when (task.priority) {
                            2 -> SoftRed
                            1 -> GoldenOrange
                            else -> EmeraldGreen
                        }
                    )
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = PolishTextPrimary,
                    maxLines = 1
                )
                Text(
                    text = "${task.workspace} • Due ${task.dueDate}",
                    fontSize = 11.sp,
                    color = PolishTextSecondary
                )
            }
            Icon(
                imageVector = if (task.status == "In-Progress") Icons.Default.TrendingUp else Icons.Default.Pending,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MediumPurple.copy(alpha = 0.6f)
            )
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
