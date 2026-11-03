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
import com.example.viewmodel.FinanceViewModel
import java.util.*

@Composable
fun HomeHubTab(
    viewModel: FinanceViewModel,
    calendarViewModel: com.example.presentation.calendar.viewmodel.CalendarViewModel,
    modifier: Modifier = Modifier,
    onNavigateToFinance: () -> Unit,
    onNavigateToTasks: () -> Unit,
    onNavigateToCalendar: () -> Unit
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

    var showDaySummaryDialog by remember { mutableStateOf(false) }
    var summaryText by remember { mutableStateOf("") }
    var summaryLoading by remember { mutableStateOf(false) }
    var showMagicPaste by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val detectedPending by viewModel.pendingTransactions.collectAsStateWithLifecycle()
    
    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good Morning"
        in 12..16 -> "Good Afternoon"
        in 17..20 -> "Good Evening"
        else -> "Good Night"
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 120.dp)
    ) {
        // --- Greeting Section ---
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$greeting, $userFirstName",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = PolishTextPrimary
                    )
                    Text(
                        text = "Your day is looking balanced. Here's your pulse.",
                        fontSize = 14.sp,
                        color = PolishTextSecondary
                    )
                }
                
                IconButton(
                    onClick = {
                        summaryLoading = true
                        showDaySummaryDialog = true
                        viewModel.fetchDaySummary(
                            userApiKey = null,
                            onSuccess = { 
                                summaryText = it
                                summaryLoading = false
                            },
                            onError = {
                                summaryText = "Failed to load summary: $it"
                                summaryLoading = false
                            }
                        )
                    },
                    modifier = Modifier.size(48.dp).background(MediumPurple.copy(alpha = 0.1f), CircleShape)
                ) {
                    if (summaryLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = MediumPurple)
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "Day Summary", tint = MediumPurple)
                    }
                }
            }
        }

        if (detectedPending.isNotEmpty()) {
            item { DetectedTransactionsCard(viewModel = viewModel, items = detectedPending) }
        }

        // --- Financial Summary Card ---
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FINANCIAL SUMMARY",
                        style = MaterialTheme.typography.labelMedium,
                        color = PolishTextSecondary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Log",
                            fontSize = 12.sp,
                            color = MediumPurple,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { showMagicPaste = true }
                        )
                        Text(
                            text = "Details",
                            fontSize = 12.sp,
                            color = MediumPurple,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { onNavigateToFinance() }
                        )
                    }
                }

                val cal = Calendar.getInstance()
                val daysLeft = cal.getActualMaximum(Calendar.DAY_OF_MONTH) - cal.get(Calendar.DAY_OF_MONTH)
                val remaining = totalBudget - totalExpenses
                val onTrack = remaining >= 0
                val fmt = { v: Double -> "₹" + String.format(Locale.getDefault(), "%,.0f", kotlin.math.abs(v)) }
                ZenithGlowCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        CapsLabel("Spent vs. budget")
                        Text(
                            text = if (onTrack) "● On track (${(spentPercentage * 100).toInt()}%)" else "▲ Over budget",
                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            color = if (onTrack) EmeraldGreen else SoftRed,
                            modifier = Modifier
                                .background((if (onTrack) EmeraldGreen else SoftRed).copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(fmt(totalExpenses), fontSize = 38.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp, color = PolishTextPrimary)
                        Text(" / ${fmt(totalBudget)} budgeted", fontSize = 15.sp, color = PolishTextSecondary, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column {
                            CapsLabel(if (onTrack) "Safety buffer" else "Over by")
                            Text((if (onTrack) "+" else "−") + fmt(remaining), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = if (onTrack) EmeraldGreen else SoftRed)
                        }
                        if (onTrack && totalBudget > 0) Column {
                            CapsLabel("Daily burn cap")
                            Text("${fmt(remaining / (daysLeft + 1))} / day", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MediumPurple)
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    ZenithProgressBar(fraction = spentPercentage.toFloat(), over = !onTrack)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Utilized ${String.format(Locale.getDefault(), "%.1f", spentPercentage * 100)}%", fontSize = 12.sp, color = PolishTextSecondary)
                        Text("$daysLeft days left in cycle", fontSize = 12.sp, color = PolishTextSecondary)
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Spending trend", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                        // Segmented 7D / 1M / 3M / ALL control
                        Row(
                            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerLowest, RoundedCornerShape(8.dp)).padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf("7D", "1M", "3M", "ALL").forEach { period ->
                                val on = selectedPeriod == period
                                Text(
                                    period, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (on) PolishTextPrimary else PolishTextSecondary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (on) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                                        .clickable { viewModel.selectedTrendPeriod.value = period }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                    ZenithTrendGraph(
                        data = weeklyTrend,
                        modifier = Modifier.fillMaxWidth().height(130.dp).padding(vertical = 8.dp),
                        color = MediumPurple
                    )
                }
            }
        }

        // --- Professional Priorities ---
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PROFESSIONAL PRIORITIES",
                        style = MaterialTheme.typography.labelMedium,
                        color = PolishTextSecondary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    IconButton(onClick = { onNavigateToTasks() }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.MoreHoriz, contentDescription = null, tint = PolishTextSecondary)
                    }
                }

                if (priorityTasks.isEmpty()) {
                    Text("No pending tasks. You're all clear!", fontSize = 13.sp, color = PolishTextSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        priorityTasks.take(3).forEach { task ->
                            TaskSummaryItem(
                                task = task,
                                onStatusToggle = { 
                                    val next = if (task.status == "Pending") "In-Progress" else "Completed"
                                    viewModel.updateTaskStatus(task, next)
                                }
                            )
                        }
                        if (priorityTasks.size > 3) {
                            Text(
                                text = "+ ${priorityTasks.size - 3} more tasks",
                                fontSize = 12.sp,
                                color = MediumPurple,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 12.dp).clickable { onNavigateToTasks() }
                            )
                        }
                    }
                }
            }
        }

        // --- Next Up (Commitments) ---
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "NEXT UP",
                        style = MaterialTheme.typography.labelMedium,
                        color = PolishTextSecondary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "View Calendar",
                        fontSize = 12.sp,
                        color = MediumPurple,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onNavigateToCalendar() }
                    )
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        if (nextMeeting == null && personalTasks.isEmpty()) {
                            Text(
                                "No upcoming commitments.",
                                fontSize = 13.sp,
                                color = PolishTextSecondary,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                if (nextMeeting != null) {
                                    val sdfDate = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                                    val sdfTime = java.text.SimpleDateFormat("hh:mm a", Locale.getDefault())
                                    CommitmentItem(
                                        title = nextMeeting.title,
                                        subtitle = nextMeeting.accountEmail,
                                        time = if (nextMeeting.isAllDay) "All Day" else sdfTime.format(Date(nextMeeting.startTime)),
                                        date = sdfDate.format(Date(nextMeeting.startTime))
                                    )
                                } else {
                                    personalTasks.take(1).forEach { commitment ->
                                        CommitmentItem(
                                            title = commitment.title,
                                            subtitle = commitment.projectName,
                                            time = "Due Today",
                                            date = commitment.dueDate
                                        )
                                    }
                                }
                            }
                        }
                        
                        HorizontalDivider(color = PolishBorder.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 12.dp))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onNavigateToCalendar() },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = MediumPurple, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add commitment", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MediumPurple)
                        }
                    }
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

    if (showDaySummaryDialog) {
        Dialog(onDismissRequest = { showDaySummaryDialog = false }) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Day Summary",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = PolishTextPrimary
                        )
                        IconButton(onClick = { showDaySummaryDialog = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    if (summaryLoading) {
                        Box(modifier = Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = MediumPurple)
                        }
                    } else {
                        Text(
                            text = summaryText,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            color = PolishTextPrimary
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    Button(
                        onClick = { showDaySummaryDialog = false },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MediumPurple)
                    ) {
                        Text("Got it", fontWeight = FontWeight.Bold)
                    }
                }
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
