package com.example.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.example.data.model.Task
import com.example.data.model.IncomeEntry
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel
import java.util.*

@Composable
fun TasksTab(
    viewModel: FinanceViewModel,
    modifier: Modifier = Modifier,
    workspace: String = "Personal",
    snackbarHostState: SnackbarHostState? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val tasks by viewModel.allTasks.collectAsStateWithLifecycle()
    val filteredTasks = remember(tasks, workspace) {
        tasks.filter { it.workspace.equals(workspace, ignoreCase = true) }
    }
    
    val totalHours by viewModel.totalFreelanceHours.collectAsStateWithLifecycle()
    val totalBilled by viewModel.totalFreelanceBilled.collectAsStateWithLifecycle()
    val totalReceived by viewModel.totalFreelanceReceived.collectAsStateWithLifecycle()

    var showAddTaskDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<Task?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 120.dp)
        ) {
            // --- 1. Workspace specific Header ---
            item {
                when (workspace) {
                    "Freelance" -> FreelanceHeader(totalHours, totalBilled, totalReceived, viewModel, snackbarHostState, filteredTasks)
                    "Office" -> OfficeHeader(filteredTasks, viewModel)
                    "Personal" -> PersonalHeader(filteredTasks)
                }
            }

            // --- 2. Active Timeline Label ---
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (workspace == "Freelance") "Active milestones & timesheets" else "$workspace tasks",
                            fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary
                        )
                        Text(
                            if (workspace == "Freelance") "Deliverables linked to hourly billing" else "Tap a status to advance it",
                            fontSize = 12.sp, color = PolishTextSecondary
                        )
                    }
                    Button(
                        onClick = { showAddTaskDialog = true },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MediumPurple, contentColor = MaterialTheme.colorScheme.onPrimary),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add task", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // --- 3. Task List ---
            if (filteredTasks.isEmpty()) {
                item {
                    EmptyTasksPlaceholder(workspace)
                }
            } else {
                items(filteredTasks, key = { it.id }) { task ->
                    TaskCard(
                        task = task,
                        workspace = workspace,
                        onStatusChange = { newStatus -> viewModel.updateTaskStatus(task, newStatus) },
                        onEdit = { editingTask = task },
                        onDelete = { 
                            if (snackbarHostState != null) {
                                val deletedItem = task
                                viewModel.deleteTask(task)
                                coroutineScope.launch {
                                    val result = snackbarHostState.showSnackbar(
                                        message = "Task deleted",
                                        actionLabel = "Undo",
                                        duration = SnackbarDuration.Short
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        viewModel.addTask(
                                            title = deletedItem.title,
                                            projectName = deletedItem.projectName,
                                            description = deletedItem.description,
                                            dueDate = deletedItem.dueDate,
                                            dueTime = deletedItem.dueTime,
                                            priority = deletedItem.priority,
                                            workspace = deletedItem.workspace,
                                            hours = deletedItem.hours,
                                            rate = deletedItem.hourlyRate,
                                            status = deletedItem.status
                                        )
                                    }
                                }
                            } else {
                                viewModel.deleteTask(task)
                            }
                        }
                    )
                }
            }
            if (workspace == "Freelance") {
                item { SessionTimerCard(filteredTasks, viewModel) }
            }
        }
    }

    if (showAddTaskDialog || editingTask != null) {
        LogActivityDialog(
            workspace = workspace,
            task = editingTask,
            onDismiss = { 
                showAddTaskDialog = false
                editingTask = null
            },
            onConfirm = { title, project, desc, hours, rate, dueDate, dueTime ->
                if (editingTask != null) {
                    viewModel.updateTask(editingTask!!, title, project, desc, hours, rate, dueDate, dueTime)
                } else {
                    viewModel.addTask(
                        title = title,
                        projectName = project,
                        description = desc,
                        dueDate = dueDate,
                        dueTime = dueTime,
                        priority = 1,
                        workspace = workspace,
                        hours = hours,
                        rate = rate,
                        status = "Pending"
                    )
                }
                showAddTaskDialog = false
                editingTask = null
            }
        )
    }
}

@Composable
fun FreelanceHeader(
    totalHours: Double,
    totalBilled: Double,
    totalReceived: Double,
    viewModel: FinanceViewModel,
    snackbarHostState: SnackbarHostState? = null,
    tasks: List<Task> = emptyList()
) {
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    val pending = (totalBilled - totalReceived).coerceAtLeast(0.0)
    val rs = { v: Double -> "₹" + String.format(Locale.getDefault(), "%,.0f", v) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column {
            CapsLabel("Cockpit // Revenue engine")
            Text("Tasks & client billing", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp, color = PolishTextPrimary)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricBox("Hours logged", "${String.format(Locale.getDefault(), "%.1f", totalHours)} hrs", Modifier.weight(1f), Icons.Default.Timer,
                subtitle = "${tasks.count { it.status != "Completed" }} open tasks")
            MetricBox("Total billed", rs(totalBilled), Modifier.weight(1f), Icons.Default.ReceiptLong, subtitle = "completed work only")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricBox("Received", rs(totalReceived), Modifier.weight(1f), Icons.Default.CheckCircle,
                subtitle = if (totalBilled > 0) "${String.format(Locale.getDefault(), "%.1f", (totalReceived / totalBilled * 100).coerceAtMost(100.0))}% realized" else "no billing yet",
                valueColor = EmeraldGreen,
                progress = if (totalBilled > 0) (totalReceived / totalBilled).toFloat() else 0f, progressColor = EmeraldGreen)
            MetricBox("Pending", rs(pending), Modifier.weight(1f), Icons.Default.PendingActions,
                subtitle = if (pending > 0) "follow-up due" else "all settled",
                valueColor = if (pending > 0) SoftRed else PolishTextPrimary)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { showPaymentDialog = true },
                modifier = Modifier.weight(1f).height(44.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = PolishTextPrimary),
                shape = RoundedCornerShape(8.dp)
            ) { Text("Log received payment", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = { showHistoryDialog = true },
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Icon(Icons.Default.History, contentDescription = null, tint = PolishTextSecondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("History", fontSize = 13.sp, color = PolishTextPrimary)
            }
        }

        // Client revenue distribution (hours × rate per project)
        val byClient = remember(tasks) {
            tasks.groupBy { it.projectName.ifBlank { "Unassigned" } }
                .mapValues { (_, ts) -> ts.sumOf { it.hours * it.hourlyRate } }
                .filterValues { it > 0 }.toList().sortedByDescending { it.second }
        }
        if (byClient.isNotEmpty()) {
            val total = byClient.sumOf { it.second }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Client revenue distribution", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                    byClient.forEachIndexed { i, (name, v) ->
                        val share = (v / total).toFloat()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(name, fontSize = 13.sp, color = PolishTextPrimary)
                            Text("${String.format(Locale.getDefault(), "%.1f", share * 100)}%", fontSize = 13.sp, color = PolishTextSecondary)
                        }
                        val c = zenithCatColor(i)
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            Box(Modifier.fillMaxWidth(share).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(c))
                        }
                    }
                }
            }
        }
    }

    if (showPaymentDialog) {
        ReceivePaymentDialog(
            onDismiss = { showPaymentDialog = false },
            onConfirm = { amount, desc ->
                val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                viewModel.receiveFreelancePayment(amount, desc, sdf.format(Date()))
                showPaymentDialog = false
            }
        )
    }

    if (showHistoryDialog) {
        PaymentHistoryDialog(viewModel, snackbarHostState, onDismiss = { showHistoryDialog = false })
    }
}

/** Stopwatch for freelance work: pick a task, run it, then add the elapsed time to that task's hours. */
@Composable
fun SessionTimerCard(tasks: List<Task>, viewModel: FinanceViewModel) {
    val open = tasks.filter { it.status != "Completed" }
    if (open.isEmpty()) return
    var selectedId by remember { mutableStateOf(open.first().id) }
    var baseMs by remember { mutableStateOf(0L) }
    var since by remember { mutableStateOf<Long?>(null) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(since) {
        while (since != null) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) }
    }
    val task = open.firstOrNull { it.id == selectedId } ?: open.first()
    val ms = baseMs + (since?.let { now - it } ?: 0L)
    val secs = ms / 1000
    val clock = String.format(Locale.getDefault(), "%02d:%02d:%02d", secs / 3600, (secs % 3600) / 60, secs % 60)
    var menu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
    ) {
        Box(Modifier.width(3.dp).height(112.dp).background(MediumPurple))
        Column(Modifier.padding(14.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (since != null) EmeraldGreen else PolishTextSecondary.copy(alpha = 0.5f)))
                Spacer(Modifier.width(8.dp))
                Text("Live session · ", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                Box {
                    Text(
                        (if (task.projectName.isNotBlank()) "${task.projectName} / " else "") + task.title + " ▾",
                        fontSize = 13.sp, color = MediumPurple, maxLines = 1,
                        modifier = Modifier.clickable(enabled = ms == 0L) { menu = true }
                    )
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        open.forEach { t -> DropdownMenuItem(text = { Text(t.title) }, onClick = { selectedId = t.id; menu = false }) }
                    }
                }
            }
            Text("$clock elapsed · ₹${String.format(Locale.getDefault(), "%,.0f", ms / 3_600_000.0 * task.hourlyRate)} accruing", fontSize = 12.sp, color = PolishTextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { if (since != null) { baseMs = ms; since = null } else since = System.currentTimeMillis() },
                    shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Icon(if (since != null) Icons.Default.Pause else Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp), tint = PolishTextPrimary)
                    Spacer(Modifier.width(4.dp))
                    Text(if (since != null) "Pause" else if (ms > 0) "Resume" else "Start", fontSize = 13.sp, color = PolishTextPrimary)
                }
                Button(
                    onClick = {
                        val hrs = Math.round(ms / 3_600_000.0 * 100) / 100.0
                        if (hrs > 0) viewModel.updateTask(task, task.title, task.projectName, task.description, Math.round((task.hours + hrs) * 100) / 100.0, task.hourlyRate)
                        baseMs = 0L; since = null
                    },
                    enabled = ms >= 1000,
                    shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MediumPurple, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Commit hours", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
@Composable
fun PaymentHistoryDialog(
    viewModel: FinanceViewModel, 
    snackbarHostState: SnackbarHostState? = null,
    onDismiss: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val incomes by viewModel.allIncomes.collectAsStateWithLifecycle()
    val freelanceIncomes = remember(incomes) {
        incomes.filter { it.source.equals("Freelance", ignoreCase = true) }.reversed()
    }
    var editingPayment by remember { mutableStateOf<IncomeEntry?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
        ) {
            Column(modifier = Modifier.padding(24.dp).fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Payment History", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = null) }
                }
                
                Spacer(modifier = Modifier.height(16.dp))

                if (freelanceIncomes.isEmpty()) {
                    Text("No payments logged yet.", color = PolishTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(vertical = 32.dp).align(Alignment.CenterHorizontally))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                        items(freelanceIncomes) { income ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(income.description, fontSize = 14.sp, color = PolishTextPrimary, fontWeight = FontWeight.Bold)
                                    Text(income.date, fontSize = 11.sp, color = PolishTextSecondary)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("₹${String.format(Locale.getDefault(), "%,.0f", income.amount)}", fontSize = 14.sp, color = EmeraldGreen, fontWeight = FontWeight.ExtraBold)
                                    IconButton(onClick = { editingPayment = income }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Edit, contentDescription = null, tint = PolishTextSecondary, modifier = Modifier.size(14.dp))
                                    }
                                    IconButton(
                                        onClick = { 
                                            if (snackbarHostState != null) {
                                                val deletedItem = income
                                                viewModel.deleteFreelancePayment(income)
                                                coroutineScope.launch {
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = "Payment record deleted",
                                                        actionLabel = "Undo",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        viewModel.receiveFreelancePayment(
                                                            amount = deletedItem.amount,
                                                            description = deletedItem.description,
                                                            date = deletedItem.date
                                                        )
                                                    }
                                                }
                                            } else {
                                                viewModel.deleteFreelancePayment(income)
                                            }
                                        }, 
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = SoftRed.copy(alpha = 0.5f), modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                            HorizontalDivider(color = PolishBorder.copy(alpha = 0.1f))
                        }
                    }
                }
            }
        }
    }

    if (editingPayment != null) {
        ReceivePaymentDialog(
            initialAmount = editingPayment!!.amount.toString(),
            initialDesc = editingPayment!!.description,
            onDismiss = { editingPayment = null },
            onConfirm = { amount, desc ->
                viewModel.updateFreelancePayment(editingPayment!!, amount, desc)
                editingPayment = null
            }
        )
    }
}

@Composable
fun MetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    valueColor: Color = Color.Unspecified,
    progress: Float? = null,
    progressColor: Color = Color.Unspecified
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CapsLabel(label, modifier = Modifier.weight(1f))
                if (icon != null) Icon(icon, contentDescription = null, tint = PolishTextSecondary.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(value, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp,
                color = if (valueColor == Color.Unspecified) PolishTextPrimary else valueColor, maxLines = 1)
            if (subtitle != null) Text(subtitle, fontSize = 11.sp, color = PolishTextSecondary)
            if (progress != null) {
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                        .background(if (progressColor == Color.Unspecified) MediumPurple else progressColor))
                }
            }
        }
    }
}
@Composable
fun TaskCard(
    task: Task,
    workspace: String,
    onStatusChange: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (task.status) {
        "Completed" -> EmeraldGreen
        "In-Progress" -> MediumPurple
        else -> GoldenOrange
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.width(4.dp).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(statusColor))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    (if (task.projectName.isNotBlank()) "${task.projectName} / " else "") + task.title,
                    fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = PolishTextPrimary, maxLines = 2
                )
                val meta = buildList {
                    if (workspace == "Freelance") { add("${task.hours} hrs logged"); add("₹${task.hourlyRate.toInt()}/hr") }
                    if (task.dueDate.isNotBlank()) add("due ${task.dueDate}" + if (task.dueTime.isNotBlank()) " ${task.dueTime}" else "")
                    if (task.description.isNotBlank()) add(task.description)
                }
                if (meta.isNotEmpty()) Text(meta.joinToString("  ·  "), fontSize = 12.sp, color = PolishTextSecondary, maxLines = 2, modifier = Modifier.padding(top = 3.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                if (workspace == "Freelance") {
                    Text("₹${String.format(Locale.getDefault(), "%,.0f", task.hours * task.hourlyRate)}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    task.status.uppercase(),
                    fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp, color = statusColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(statusColor.copy(alpha = 0.14f))
                        .clickable {
                            onStatusChange(when (task.status) { "Pending" -> "In-Progress"; "In-Progress" -> "Completed"; else -> "Pending" })
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Column {
                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = PolishTextSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = SoftRed.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
@Composable
fun LogActivityDialog(
    workspace: String,
    task: Task? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Double, Double, String, String) -> Unit
) {
    val context = LocalContext.current
    var dueDate by remember { mutableStateOf(task?.dueDate ?: "") }   // yyyy-MM-dd or blank
    var dueTime by remember { mutableStateOf(task?.dueTime ?: "") }   // HH:mm or blank
    var title by remember { mutableStateOf(task?.title ?: "") }
    var project by remember { mutableStateOf(task?.projectName ?: "") }
    var desc by remember { mutableStateOf(task?.description ?: "") }
    var hours by remember { mutableStateOf(task?.hours?.toString() ?: "") }
    var rate by remember { mutableStateOf(task?.hourlyRate?.toString() ?: "500") }

    val isFreelance = workspace == "Freelance"

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(
                            text = if (task != null) "Edit ${workspace} Task" else "New ${workspace} Task",
                            fontSize = 20.sp, 
                            fontWeight = FontWeight.Bold, 
                            color = PolishTextPrimary
                        )
                        Text(workspace.uppercase(), fontSize = 10.sp, color = MediumPurple, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = null) }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Task Name", fontSize = 12.sp) },
                        placeholder = { Text("What needs to be done?") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    )

                    if (isFreelance) {
                        OutlinedTextField(
                            value = project,
                            onValueChange = { project = it },
                            label = { Text("Project Name", fontSize = 12.sp) },
                            placeholder = { Text("e.g. Client X") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        )
                    }

                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text(if (isFreelance) "Additional Notes (Optional)" else "Context / Category", fontSize = 12.sp) },
                        placeholder = { Text(if (isFreelance) "Details..." else "e.g. Health, Shopping, Work") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = if (isFreelance) 2 else 1,
                        maxLines = 3,
                        shape = RoundedCornerShape(8.dp)
                    )

                    // Due date (+ optional time). With a time, the home-screen widget counts down to it.
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = {
                                val c = Calendar.getInstance()
                                runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dueDate) }.getOrNull()?.let { c.time = it }
                                android.app.DatePickerDialog(context, { _, y, m, d -> dueDate = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d) },
                                    c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
                            },
                            modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                runCatching { java.text.SimpleDateFormat("d MMM yyyy", Locale.US).format(java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dueDate)!!) }.getOrDefault("Due date"),
                                fontSize = 13.sp, maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val parts = dueTime.split(":").mapNotNull { it.toIntOrNull() }
                                android.app.TimePickerDialog(context, { _, h, m -> dueTime = String.format(Locale.US, "%02d:%02d", h, m) },
                                    parts.getOrNull(0) ?: 9, parts.getOrNull(1) ?: 0, false).show()
                            },
                            enabled = dueDate.isNotBlank(),
                            modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                if (dueTime.isBlank()) "Add time" else runCatching { java.text.SimpleDateFormat("h:mm a", Locale.US).format(java.text.SimpleDateFormat("HH:mm", Locale.US).parse(dueTime)!!) }.getOrDefault(dueTime),
                                fontSize = 13.sp, maxLines = 1
                            )
                        }
                        if (dueDate.isNotBlank()) {
                            IconButton(onClick = { if (dueTime.isNotBlank()) dueTime = "" else dueDate = "" }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.Close, contentDescription = if (dueTime.isNotBlank()) "Clear time" else "Clear due date", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    if (isFreelance) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = hours,
                                onValueChange = { hours = it },
                                label = { Text("Hours", fontSize = 12.sp) },
                                modifier = Modifier.weight(1f),
                                suffix = { Text("HR", fontSize = 10.sp) },
                                shape = RoundedCornerShape(8.dp),
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                            )
                            OutlinedTextField(
                                value = rate,
                                onValueChange = { rate = it },
                                label = { Text("Hourly Rate", fontSize = 12.sp) },
                                modifier = Modifier.weight(1f),
                                prefix = { Text("₹", fontSize = 10.sp) },
                                shape = RoundedCornerShape(8.dp),
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onConfirm(
                                title, 
                                project, 
                                desc, 
                                hours.toDoubleOrNull() ?: 0.0, 
                                rate.toDoubleOrNull() ?: 0.0,
                                dueDate,
                                if (dueDate.isBlank()) "" else dueTime
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (title.isNotBlank()) MediumPurple else Color.Gray.copy(alpha = 0.3f),
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    enabled = title.isNotBlank()
                ) {
                    Text(if (task != null) "Update Task" else "Create Task", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ReceivePaymentDialog(
    initialAmount: String = "",
    initialDesc: String = "Freelance project payment",
    onDismiss: () -> Unit, 
    onConfirm: (Double, String) -> Unit
) {
    var amount by remember { mutableStateOf(initialAmount) }
    var desc by remember { mutableStateOf(initialDesc) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(if (initialAmount.isEmpty()) "Log Received Payment" else "Edit Payment", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("AMOUNT") },
                    modifier = Modifier.fillMaxWidth(),
                    prefix = { Text("₹") },
                    shape = RoundedCornerShape(8.dp)
                )

                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("DESCRIPTION / PROJECT") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                )

                Button(
                    onClick = {
                        val valAmt = amount.toDoubleOrNull() ?: 0.0
                        if (valAmt > 0) onConfirm(valAmt, desc)
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen, contentColor = MaterialTheme.colorScheme.onSecondary),
                    shape = CircleShape
                ) {
                    Text(if (initialAmount.isEmpty()) "Receive & Sync" else "Update & Sync")
                }
            }
        }
    }
}

@Composable
fun OfficeHeader(tasks: List<Task>, viewModel: FinanceViewModel) {
    val completed = tasks.count { it.status == "Completed" }
    val total = tasks.size
    val progress = if (total > 0) completed.toFloat() / total.toFloat() else 0f
    
    // Attempt to get real calendar data if possible, though TasksTab doesn't currently take calendarViewModel
    // For now, let's keep it as is but maybe make it look slightly better or more "placeholder" friendly
    
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        DeepWorkTimerCard(viewModel)

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    CapsLabel("Weekly progress")
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("${(progress * 100).toInt()}%", fontSize = 44.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp, color = PolishTextPrimary)
                    Text("Completion rate for this week", fontSize = 12.sp, color = PolishTextSecondary)
                }

                // Progress Wheel
                val borderColor = PolishBorder
                val accent = MediumPurple
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(100.dp)) {
                    Canvas(modifier = Modifier.size(100.dp)) {
                        drawArc(
                            color = borderColor.copy(alpha = 0.2f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = accent,
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    Icon(Icons.Default.TrendingUp, contentDescription = null, tint = MediumPurple, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@Composable
fun DeepWorkTimerCard(viewModel: FinanceViewModel) {
    val secondsLeft by viewModel.timerSeconds.collectAsStateWithLifecycle()
    val isRunning by viewModel.isTimerRunning.collectAsStateWithLifecycle()
    
    val minutes = secondsLeft / 60
    val seconds = secondsLeft % 60
    val timeStr = String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)

    ZenithGlowCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
        Column(modifier = Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (isRunning) MediumPurple else Color.Gray))
                    CapsLabel("Deep work timer")
                }
                if (secondsLeft > 0 || isRunning) {
                    IconButton(onClick = { viewModel.resetTimer() }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset", tint = PolishTextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(20.dp))
            
            Text(
                text = if (secondsLeft == 0L && !isRunning) "READY" else timeStr,
                fontSize = 72.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-2).sp,
                color = PolishTextPrimary
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            if (!isRunning) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(25, 45, 60).forEach { mins ->
                        Button(
                            onClick = { viewModel.startTimer(mins) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = PolishTextPrimary)
                        ) {
                            Text("${mins}m", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Button(
                    onClick = { viewModel.stopTimer() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MediumPurple, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Icon(Icons.Default.Pause, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pause session", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun PersonalHeader(tasks: List<Task> = emptyList()) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricBox("Open", "${tasks.count { it.status != "Completed" }}", Modifier.weight(1f), Icons.Default.PendingActions, subtitle = "tasks to do")
        MetricBox("In progress", "${tasks.count { it.status == "In-Progress" }}", Modifier.weight(1f), Icons.Default.AutoGraph)
        MetricBox("Done", "${tasks.count { it.status == "Completed" }}", Modifier.weight(1f), Icons.Default.CheckCircle,
            valueColor = EmeraldGreen)
    }
}
@Composable
fun EmptyTasksPlaceholder(workspace: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.FactCheck, contentDescription = null, tint = PolishBorder, modifier = Modifier.size(48.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text("No active tasks in $workspace", fontSize = 14.sp, color = PolishTextSecondary)
    }
}
