package com.example.ui.screens

import androidx.compose.ui.graphics.compositeOver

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
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeEntry
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel
import java.util.*

@Composable
fun DashboardTab(
    viewModel: FinanceViewModel,
    snackbarHostState: SnackbarHostState? = null,
    onOpenTransactions: () -> Unit = {}
) {
    val totalIncome by viewModel.totalIncome.collectAsStateWithLifecycle()
    val totalExpenses by viewModel.totalExpenses.collectAsStateWithLifecycle()
    
    val leftToBudget by viewModel.leftToBudget.collectAsStateWithLifecycle()
    val leftToSpend by viewModel.leftToSpend.collectAsStateWithLifecycle()
    val overallCashFlow by viewModel.overallCashFlow.collectAsStateWithLifecycle()
    val bankBalance by viewModel.bankBalance.collectAsStateWithLifecycle()
    val emergencyFund by viewModel.emergencyFund.collectAsStateWithLifecycle()
    val cashBalance by viewModel.cashBalance.collectAsStateWithLifecycle()
    val creditCardDue by viewModel.creditCardDue.collectAsStateWithLifecycle()
    
    val billsBreakdown by viewModel.billsBreakdown.collectAsStateWithLifecycle()
    val variableBreakdown by viewModel.variableBreakdown.collectAsStateWithLifecycle()

    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val selectedYear by viewModel.selectedYear.collectAsStateWithLifecycle()

    var selectedCategoryForBudget by remember { mutableStateOf<com.example.viewmodel.FinanceViewModel.BreakdownItem?>(null) }
    var showMasterLedgerDialog by remember { mutableStateOf(false) }

    if (showMasterLedgerDialog) {
        MasterTransactionReportDialog(
            viewModel = viewModel,
            onDismiss = { showMasterLedgerDialog = false }
        )
    }

    if (selectedCategoryForBudget != null) {
        QuickAssignBudgetDialog(
            item = selectedCategoryForBudget!!,
            onDismiss = { selectedCategoryForBudget = null },
            onConfirm = { amount, isVariable ->
                viewModel.updateBudget(selectedCategoryForBudget!!.category, amount, isVariable)
                selectedCategoryForBudget = null
            }
        )
    }

    val detectedPending by viewModel.pendingTransactions.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(top = 24.dp, bottom = 140.dp)
    ) {
        if (detectedPending.isNotEmpty()) {
            item { DetectedTransactionsCard(viewModel = viewModel, items = detectedPending) }
        }
        // --- Header ---
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        text = "PERSONAL FINANCE",
                        style = MaterialTheme.typography.labelSmall,
                        color = PolishTextSecondary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = "Finance Hub",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = PolishTextPrimary
                    )
                }
                
                // Income & expenses: add one by hand or look through the history
                TransactionsIconButton(onClick = onOpenTransactions)
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = MediumPurple.copy(alpha = 0.1f),
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.CloudQueue, contentDescription = null, modifier = Modifier.size(16.dp), tint = MediumPurple)
                        Text(selectedMonth, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MediumPurple)
                    }
                }
            }
        }

        // --- 1. Total Summary Card (Deep Purple) ---
        item {
            ZenithGlowCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                        CapsLabel("Total income")
                        Text("₹${String.format(Locale.getDefault(), "%,.0f", totalIncome)}", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = EmeraldGreen)
                    }
                    Box(modifier = Modifier.width(1.dp).height(28.dp).background(PolishBorder))
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        CapsLabel("Total expense")
                        Text("₹${String.format(Locale.getDefault(), "%,.0f", totalExpenses)}", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                    }
                }
            }
        }


        // --- 2. Control Center (Selectors) ---
        item {
            val filterMode by viewModel.dashboardFilterMode.collectAsStateWithLifecycle()

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("CONTROL CENTER", style = MaterialTheme.typography.labelSmall, color = PolishTextSecondary, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text("Filter: ${when(filterMode) { 0 -> "Monthly"; 1 -> "Yearly"; else -> "All-Time" }}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MediumPurple)
                }
                
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Scope Toggle: Monthly / Yearly / All-Time
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder.copy(alpha = 0.3f))
                        ) {
                            Row(modifier = Modifier.padding(3.dp)) {
                                listOf("Monthly" to 0, "Yearly" to 1, "All-Time" to 2).forEach { (label, mode) ->
                                    val isSelected = filterMode == mode
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) MediumPurple else Color.Transparent)
                                            .clickable { viewModel.dashboardFilterMode.value = mode },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else PolishTextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        // Month & Year Dropdowns (Visible when relevant)
                        if (filterMode != 2) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (filterMode == 0) {
                                    // Month Dropdown
                                    Box(modifier = Modifier.weight(1f)) {
                                        var expanded by remember { mutableStateOf(false) }
                                        val months = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
                                        
                                        OutlinedCard(
                                            onClick = { expanded = true },
                                            shape = RoundedCornerShape(12.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder.copy(alpha = 0.5f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text("Month:", fontSize = 12.sp, color = PolishTextSecondary); Text(selectedMonth, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary) }
                                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = PolishTextSecondary)
                                            }
                                        }
                                        
                                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                            months.forEach { month ->
                                                DropdownMenuItem(
                                                    text = { Text(month) },
                                                    onClick = {
                                                        viewModel.selectedMonth.value = month
                                                        expanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                // Year Dropdown
                                Box(modifier = Modifier.weight(1f)) {
                                    var expanded by remember { mutableStateOf(false) }
                                    val years = (2024..2030).map { it.toString() }
                                    
                                    OutlinedCard(
                                        onClick = { expanded = true },
                                        shape = RoundedCornerShape(10.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder.copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text("Year:", fontSize = 12.sp, color = PolishTextSecondary); Text("$selectedYear", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, color = PolishTextPrimary) }
                                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = PolishTextSecondary)
                                        }
                                    }
                                    
                                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                        years.forEach { year ->
                                            DropdownMenuItem(
                                                text = { Text(year) },
                                                onClick = {
                                                    viewModel.selectedYear.value = year.toInt()
                                                    expanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Master Ledger Button
                        Button(
                            onClick = { showMasterLedgerDialog = true },
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MediumPurple.copy(alpha = 0.12f), contentColor = MediumPurple)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("VIEW ALL TRANSACTIONS REPORT", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }

        // --- 3. High Level KPIs Grid ---
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("HIGH-LEVEL KPIs", style = MaterialTheme.typography.labelSmall, color = PolishTextSecondary, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text("7 Metrics", fontSize = 10.sp, color = PolishTextSecondary, fontFamily = FontFamily.Monospace)
                }
                Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(label = "Left To Budget", value = leftToBudget, icon = Icons.Default.GridOn, color = GoldenOrange, modifier = Modifier.weight(1f).fillMaxHeight(), subtitle = "Income - Budgets")
                    KpiCard(label = "Left To Spend", value = leftToSpend, icon = Icons.Default.Wallet, color = MediumPurple, modifier = Modifier.weight(1f).fillMaxHeight(), subtitle = "Income - Expenses", containerColor = LightPurple)
                }
                Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(label = "Net Cash Flow", value = overallCashFlow, icon = Icons.Default.SwapHoriz, color = MediumPurple, modifier = Modifier.weight(1f).fillMaxHeight(), subtitle = "Income - Expense")
                    KpiCard(label = "Bank Balance", value = bankBalance, icon = Icons.Default.AccountBalance, color = PolishTextPrimary, modifier = Modifier.weight(1f).fillMaxHeight(), subtitle = "₹1,01,197 opening + in − out", isDark = true)
                }
                Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(label = "Emergency Fund", value = emergencyFund, icon = Icons.Default.Savings, color = GoldenOrange, modifier = Modifier.weight(1f).fillMaxHeight(), subtitle = "All-time savings + surplus")
                    KpiCard(label = "Cash in Hand", value = cashBalance, icon = Icons.Default.Payments, color = EmeraldGreen, modifier = Modifier.weight(1f).fillMaxHeight(), subtitle = "All-time cash activity")
                }
                CreditCardDueCard(due = creditCardDue, modifier = Modifier.fillMaxWidth())
            }
        }

        // --- 3b. Budget vs Actual progress ---
        item { BudgetVsActualCard(totalExpenses = totalExpenses, totalIncome = totalIncome) }

        // --- 4. Breakdown Tables ---
        item {
            BreakdownSection("BILLS & RECURRING EXPENSES", billsBreakdown, onRowClick = { selectedCategoryForBudget = it })
        }

        item {
            BreakdownSection("VARIABLE & MISC EXPENSES", variableBreakdown, onRowClick = { selectedCategoryForBudget = it })
        }
    }
}

@Composable
fun QuickAssignBudgetDialog(
    item: com.example.viewmodel.FinanceViewModel.BreakdownItem,
    onDismiss: () -> Unit,
    onConfirm: (Double, Boolean) -> Unit
) {
    var budgetAmount by remember { mutableStateOf(if (item.budget > 0) item.budget.toInt().toString() else "") }
    // We assume the section title gives us context, but let's default to current state if possible.
    // In this quick dialog, we'll let user toggle.
    var isVariable by remember { mutableStateOf(item.budget == 0.0 || item.left < 0) } 

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Assign Budget", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                Text("Set monthly budget for ${item.category}", fontSize = 14.sp, color = PolishTextSecondary)
                
                OutlinedTextField(
                    value = budgetAmount,
                    onValueChange = { budgetAmount = it },
                    label = { Text("Budget Amount") },
                    prefix = { Text("₹") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(checked = isVariable, onCheckedChange = { isVariable = it })
                    Text("This is a Variable Expense", fontSize = 13.sp, color = PolishTextPrimary)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { 
                            val amt = budgetAmount.toDoubleOrNull() ?: 0.0
                            onConfirm(amt, isVariable)
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Save Budget")
                    }
                }
            }
        }
    }
}

private val kpiShape = RoundedCornerShape(14.dp)

/** Small tinted square that holds a KPI icon. */
@Composable
private fun KpiIconChip(icon: ImageVector, color: Color, size: Int = 28, iconSize: Int = 14, radius: Int = 8) {
    Box(
        modifier = Modifier.size(size.dp).clip(RoundedCornerShape(radius.dp))
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.20f), RoundedCornerShape(radius.dp)),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(iconSize.dp)) }
}

/** Full-width Credit Card Due tile: label, amount and note on the left, icon on the right. */
@Composable
fun CreditCardDueCard(due: Double, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = kpiShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Credit Card Due", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PolishTextSecondary)
                Text(
                    text = (if (due < 0) "-" else "") + "₹" + String.format(Locale("en", "IN"), "%,.0f", Math.abs(due)),
                    fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                    color = if (due > 0) SoftRed else PolishTextPrimary,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Text("Spends since 1 Nov − payments", fontSize = 10.sp, color = PolishTextSecondary.copy(alpha = 0.7f))
            }
            KpiIconChip(Icons.Default.CreditCard, SoftRed, size = 40, iconSize = 20, radius = 12)
        }
    }
}

@Composable
fun KpiCard(
    label: String,
    value: Double,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    isDark: Boolean = false,
    containerColor: Color? = null
) {
    // Same container colours as before: a soft accent tint for highlighted tiles, a raised surface for the dark one.
    val kpiContainerColor = when {
        isDark -> MaterialTheme.colorScheme.surfaceContainerHigh
        containerColor != null -> MediumPurple.copy(alpha = 0.10f).compositeOver(MaterialTheme.colorScheme.surface)
        else -> MaterialTheme.colorScheme.surface
    }
    Card(
        modifier = modifier,
        shape = kpiShape,
        colors = CardDefaults.cardColors(containerColor = kpiContainerColor),
        border = if (isDark) null else androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp).defaultMinSize(minHeight = 68.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PolishTextSecondary, maxLines = 1, modifier = Modifier.weight(1f))
                KpiIconChip(icon, color)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column {
                Text(
                    text = (if (value < 0) "-" else "") + "₹" + String.format(Locale("en", "IN"), "%,.0f", Math.abs(value)),
                    fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                    color = if (value < 0) SoftRed else PolishTextPrimary, maxLines = 1
                )
                if (subtitle != null) Text(subtitle, fontSize = 10.sp, color = PolishTextSecondary.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** How much of the period's income has been spent. The bar fills green → amber → red as it gets full. */
@Composable
fun BudgetVsActualCard(totalExpenses: Double, totalIncome: Double) {
    val pct = if (totalIncome > 0) totalExpenses / totalIncome * 100 else 0.0
    val tone = if (pct >= 100) SoftRed else if (pct >= 80) GoldenOrange else EmeraldGreen
    fun rupees(v: Double) = "₹" + String.format(Locale("en", "IN"), "%,.0f", v)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = kpiShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("BUDGET VS ACTUAL PROGRESS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PolishTextSecondary, letterSpacing = 1.sp)
                Text("${Math.round(pct)}%", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, color = tone)
            }
            Text(
                buildAnnotatedString {
                    append("Total Expenses: ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)) { append(rupees(totalExpenses)) }
                    append(" of ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)) { append(rupees(totalIncome)) }
                    append(" Income")
                },
                fontSize = 12.sp, color = PolishTextPrimary
            )
            Box(
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, PolishBorder.copy(alpha = 0.4f), CircleShape).padding(2.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth((pct / 100).toFloat().coerceIn(0.01f, 1f)).fillMaxHeight().clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(EmeraldGreen, GoldenOrange, SoftRed)))
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Income Target Tracked", fontSize = 10.sp, color = PolishTextSecondary)
                Text("${Math.round(pct)}% of Income Spent", fontSize = 10.sp, color = PolishTextSecondary)
            }
        }
    }
}

@Composable
fun BreakdownSection(
    title: String,
    items: List<com.example.viewmodel.FinanceViewModel.BreakdownItem>,
    onRowClick: (com.example.viewmodel.FinanceViewModel.BreakdownItem) -> Unit
) {
    fun money(v: Double) = "₹" + String.format(Locale("en", "IN"), "%,.0f", Math.abs(v))
    val head = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = PolishTextSecondary, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Text("${items.size} Categories", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MediumPurple)
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = kpiShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
        ) {
            Column {
                // Table header
                Row(
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f)).padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text("CATEGORY", modifier = Modifier.weight(3.2f), style = head, color = PolishTextSecondary)
                    Text("BUDGET", modifier = Modifier.weight(2.5f), style = head, color = PolishTextSecondary, textAlign = TextAlign.End)
                    Text("ACTUAL", modifier = Modifier.weight(2.5f), style = head, color = PolishTextSecondary, textAlign = TextAlign.End)
                    Text("LEFT", modifier = Modifier.weight(2.5f), style = head, color = PolishTextSecondary, textAlign = TextAlign.End)
                    Text("%", modifier = Modifier.weight(1.3f), style = head, color = PolishTextSecondary, textAlign = TextAlign.End)
                }

                if (items.isEmpty()) {
                    Text("No categories tracked yet.", modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), textAlign = TextAlign.Center, color = PolishTextSecondary, fontSize = 13.sp)
                } else {
                    items.forEachIndexed { index, item ->
                        val over = item.left < 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (over) SoftRed.copy(alpha = 0.05f) else Color.Transparent)
                                .clickable { onRowClick(item) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item.category, modifier = Modifier.weight(3.2f).padding(end = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(money(item.budget), modifier = Modifier.weight(2.5f), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = PolishTextSecondary, textAlign = TextAlign.End, maxLines = 1, softWrap = false)
                            Text(money(item.actual), modifier = Modifier.weight(2.5f), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = PolishTextPrimary, fontWeight = if (over) FontWeight.SemiBold else FontWeight.Normal, textAlign = TextAlign.End, maxLines = 1, softWrap = false)
                            Text(
                                (if (over) "-" else "") + money(item.left), modifier = Modifier.weight(2.5f), fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, maxLines = 1, softWrap = false,
                                color = if (over) SoftRed else if (item.left > 0) EmeraldGreen else PolishTextSecondary
                            )
                            Text(
                                "${item.spendPercentage.toInt()}%", modifier = Modifier.weight(1.3f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End, maxLines = 1,
                                fontWeight = if (item.spendPercentage >= 10 || item.spendPercentage > 100) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (item.spendPercentage > 100) SoftRed else if (item.spendPercentage >= 10) MediumPurple else PolishTextSecondary
                            )
                        }
                        if (index < items.lastIndex) HorizontalDivider(color = PolishBorder.copy(alpha = 0.3f))
                    }
                }
            }
        }

    }
}

// Unified Master Transaction Entry for Reports
data class UnifiedTransaction(
    val id: Int,
    val type: String, // "EXPENSE" or "INCOME"
    val date: String,
    val month: String,
    val year: Int,
    val time: String,
    val categoryOrSource: String,
    val account: String,
    val amount: Double,
    val description: String,
    val rawExpense: ExpenseEntry? = null,
    val rawIncome: IncomeEntry? = null
)

@Composable
fun MasterTransactionReportDialog(
    viewModel: FinanceViewModel,
    onDismiss: () -> Unit
) {
    val allExpenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val allIncomes by viewModel.allIncomes.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf("ALL") } // ALL, EXPENSE, INCOME

    // Combine and sort chronologically (newest first)
    val combinedList = remember(allExpenses, allIncomes) {
        val expensesList = allExpenses.map { e ->
            UnifiedTransaction(
                id = e.id,
                type = "EXPENSE",
                date = e.date,
                month = e.month,
                year = e.year,
                time = e.time,
                categoryOrSource = e.category,
                account = e.source,
                amount = e.amount,
                description = e.description,
                rawExpense = e
            )
        }
        val incomesList = allIncomes.map { i ->
            UnifiedTransaction(
                id = i.id,
                type = "INCOME",
                date = i.date,
                month = i.month,
                year = i.year,
                time = i.time,
                categoryOrSource = i.source,
                account = i.destination,
                amount = i.amount,
                description = i.description,
                rawIncome = i
            )
        }
        (expensesList + incomesList).sortedWith(
            compareByDescending<UnifiedTransaction> { it.date }.thenByDescending { it.time }
        )
    }

    // Filter by type and search query
    val filteredList = remember(combinedList, searchQuery, selectedTypeFilter) {
        combinedList.filter { t ->
            val matchesType = when (selectedTypeFilter) {
                "EXPENSE" -> t.type == "EXPENSE"
                "INCOME" -> t.type == "INCOME"
                else -> true
            }
            val matchesSearch = searchQuery.isBlank() ||
                    t.description.contains(searchQuery, ignoreCase = true) ||
                    t.categoryOrSource.contains(searchQuery, ignoreCase = true) ||
                    t.account.contains(searchQuery, ignoreCase = true) ||
                    t.date.contains(searchQuery, ignoreCase = true) ||
                    t.amount.toString().contains(searchQuery)

            matchesType && matchesSearch
        }
    }

    val totalIncome = filteredList.filter { it.type == "INCOME" }.sumOf { it.amount }
    val totalExpense = filteredList.filter { it.type == "EXPENSE" }.sumOf { it.amount }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.85f),
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
        ) {
            Column(modifier = Modifier.padding(20.dp).fillMaxSize()) {
                // Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("ALL TRANSACTIONS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PolishTextSecondary, letterSpacing = 1.5.sp)
                        Text("Master Financial Ledger", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.background(MediumPurple.copy(alpha = 0.1f), CircleShape).size(36.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = MediumPurple, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Stats Banner
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("ENTRIES", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = PolishTextSecondary)
                            Text("${filteredList.size}", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = PolishTextPrimary)
                        }
                        Box(modifier = Modifier.width(1.dp).height(24.dp).background(PolishBorder))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("INFLOW", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = EmeraldGreen)
                            Text("₹${String.format(Locale.getDefault(), "%,.0f", totalIncome)}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldGreen)
                        }
                        Box(modifier = Modifier.width(1.dp).height(24.dp).background(PolishBorder))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("OUTFLOW", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = SoftRed)
                            Text("₹${String.format(Locale.getDefault(), "%,.0f", totalExpense)}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = SoftRed)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search description, category, date...", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = PolishTextSecondary, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = PolishTextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Type Filter Segmented Control
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("ALL", "EXPENSE", "INCOME").forEach { type ->
                        val isSelected = selectedTypeFilter == type
                        val color = when(type) {
                            "EXPENSE" -> SoftRed
                            "INCOME" -> EmeraldGreen
                            else -> MediumPurple
                        }
                        Surface(
                            onClick = { selectedTypeFilter = type },
                            modifier = Modifier.weight(1f).height(32.dp),
                            shape = RoundedCornerShape(100.dp),
                            color = if (isSelected) color else color.copy(alpha = 0.08f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) color else PolishBorder.copy(alpha = 0.5f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = type,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) onFill(color) else color
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Transactions List
                if (filteredList.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (searchQuery.isNotBlank()) "No transactions found for '$searchQuery'" else "No transaction history recorded.",
                            fontSize = 13.sp,
                            color = PolishTextSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredList) { item ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
                                border = androidx.compose.foundation.BorderStroke(0.5.dp, PolishBorder.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(if (item.type == "INCOME") EmeraldGreen.copy(alpha = 0.15f) else SoftRed.copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (item.type == "INCOME") Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                                                contentDescription = null,
                                                tint = if (item.type == "INCOME") EmeraldGreen else SoftRed,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = if (item.description.isNotBlank()) item.description else item.categoryOrSource,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = PolishTextPrimary,
                                                maxLines = 1
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("${item.categoryOrSource} • ${item.account}", fontSize = 10.sp, color = PolishTextSecondary)
                                                Text("• ${item.date}", fontSize = 10.sp, color = PolishTextSecondary)
                                            }
                                        }
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "${if (item.type == "INCOME") "+" else "-"}₹${String.format(Locale.getDefault(), "%,.0f", item.amount)}",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (item.type == "INCOME") EmeraldGreen else PolishTextPrimary
                                        )
                                        IconButton(
                                            onClick = {
                                                if (item.type == "EXPENSE" && item.rawExpense != null) {
                                                    viewModel.deleteExpense(item.rawExpense)
                                                } else if (item.type == "INCOME" && item.rawIncome != null) {
                                                    viewModel.deleteIncome(item.rawIncome)
                                                }
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Delete",
                                                tint = SoftRed.copy(alpha = 0.4f),
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
