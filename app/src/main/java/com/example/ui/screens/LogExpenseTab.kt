package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.example.data.model.ExpenseEntry
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogExpenseTab(
    viewModel: FinanceViewModel,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null,
    header: (@Composable () -> Unit)? = null
) {
    val budgetCategories by viewModel.allCategoryBudgets.collectAsStateWithLifecycle()
    
    val defaultCategories = listOf("Food", "Rent", "Travel", "Shopping", "Other")
    val displayCategories = budgetCategories.map { it.category }.distinct().ifEmpty { defaultCategories }
    val cards by viewModel.allCards.collectAsStateWithLifecycle()
    val paymentSources = listOf("Bank", "Cash") + cards.map { it.source }

    val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val todayStr = dateFormat.format(Date())

    var dateInput by remember { mutableStateOf(todayStr) }
    var selectedCategory by remember { mutableStateOf("Food") }
    var amountInput by remember { mutableStateOf("") }
    var descriptionInput by remember { mutableStateOf("") }
    var selectedSource by remember { mutableStateOf("Cash") }
    var showSuccess by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseEntry?>(null) }
    var selectedCategoryFilter by remember { mutableStateOf("All") }

    val displayExpenses by viewModel.filteredExpenses.collectAsStateWithLifecycle()
    val filteredHistory = remember(displayExpenses, selectedCategoryFilter) {
        if (selectedCategoryFilter == "All") displayExpenses
        else displayExpenses.filter { it.category.equals(selectedCategoryFilter, ignoreCase = true) }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
                        utcCal.timeInMillis = it
                        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                        sdf.timeZone = TimeZone.getTimeZone("UTC")
                        dateInput = sdf.format(utcCal.time)
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            contentPadding = PaddingValues(top = 24.dp, bottom = 120.dp)
        ) {
            if (header != null) item { header() }
            item {
                PrecisionExpenseFormCard(
                    amount = amountInput,
                    onAmountChange = { amountInput = it },
                    description = descriptionInput,
                    onDescriptionChange = { descriptionInput = it },
                    date = dateInput,
                    onDateClick = { showDatePicker = true },
                    categories = displayCategories,
                    selectedCategory = selectedCategory,
                    onCategorySelect = { selectedCategory = it },
                    sources = paymentSources,
                    selectedSource = selectedSource,
                    onSourceSelect = { selectedSource = it },
                    onSubmit = {
                        val amt = amountInput.toDoubleOrNull() ?: 0.0
                        if (amt > 0) {
                            val currentEdit = editingExpense
                            val descText = descriptionInput.ifBlank { selectedCategory }
                            if (currentEdit != null) {
                                viewModel.updateExpense(
                                    currentEdit.copy(
                                        date = dateInput,
                                        category = selectedCategory,
                                        amount = amt,
                                        description = descText,
                                        source = selectedSource
                                    )
                                )
                                editingExpense = null
                            } else {
                                viewModel.addExpense(
                                    date = dateInput,
                                    category = selectedCategory,
                                    amount = amt,
                                    description = descText,
                                    source = selectedSource
                                )
                            }
                            showSuccess = true
                        }
                    },
                    isEditing = editingExpense != null,
                    showSuccess = showSuccess,
                    onDone = {
                        showSuccess = false
                        amountInput = ""
                        descriptionInput = ""
                        editingExpense = null
                        dateInput = todayStr
                    }
                )
            }

            // Spacer for clean layout
            item {
                Spacer(modifier = Modifier.height(8.dp))
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "EXPENSE TRANSACTIONS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp,
                            color = PolishTextSecondary,
                            modifier = Modifier.padding(start = 4.dp)
                        )

                        // Mode toggle
                        val filterMode by viewModel.dashboardFilterMode.collectAsStateWithLifecycle()
                        Surface(
                            onClick = { 
                                viewModel.dashboardFilterMode.value = if (filterMode == 2) 0 else 2 
                            },
                            color = if (filterMode == 2) SoftRed else PolishBorder.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(100.dp)
                        ) {
                            Text(
                                text = if (filterMode == 2) "ALL TIME" else "THIS MONTH",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (filterMode == 2) MaterialTheme.colorScheme.onError else PolishTextSecondary
                            )
                        }
                    }
                    
                    // Category Filter Dropdown
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        Surface(
                            onClick = { expanded = true },
                            color = SoftRed.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(0.5.dp, SoftRed.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(14.dp), tint = SoftRed)
                                Text(selectedCategoryFilter, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SoftRed)
                            }
                        }
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            modifier = Modifier.requiredHeightIn(max = 250.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Categories", fontSize = 13.sp) },
                                onClick = {
                                    selectedCategoryFilter = "All"
                                    expanded = false
                                }
                            )
                            displayCategories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat, fontSize = 13.sp) },
                                    onClick = {
                                        selectedCategoryFilter = cat
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            items(filteredHistory) { expense ->
                ExpenseHistoryItem(
                    expense = expense,
                    onEdit = {
                        editingExpense = expense
                        amountInput = if (expense.amount % 1.0 == 0.0) expense.amount.toInt().toString() else expense.amount.toString()
                        descriptionInput = expense.description
                        dateInput = expense.date
                        selectedCategory = expense.category
                        selectedSource = expense.source
                    },
                    onDelete = { viewModel.deleteExpense(expense) }
                )
            }
        }
    }
}

@Composable
fun PrecisionExpenseFormCard(
    amount: String,
    onAmountChange: (String) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit,
    date: String,
    onDateClick: () -> Unit,
    categories: List<String>,
    selectedCategory: String,
    onCategorySelect: (String) -> Unit,
    sources: List<String>,
    selectedSource: String,
    onSourceSelect: (String) -> Unit,
    onSubmit: () -> Unit,
    isEditing: Boolean = false,
    showSuccess: Boolean,
    onDone: () -> Unit
) {
    ZenithGlowCard(modifier = Modifier.fillMaxWidth().heightIn(min = 420.dp), corners = false, padding = 0.dp) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Form Content
            androidx.compose.animation.AnimatedVisibility(
                visible = !showSuccess,
                enter = fadeIn() + scaleIn(initialScale = 0.95f),
                exit = fadeOut() + scaleOut(targetScale = 0.95f)
            ) {
                ZenithEntryFormBody(
                    amount = amount, onAmountChange = onAmountChange,
                    description = description, onDescriptionChange = onDescriptionChange,
                    date = date, onDateClick = onDateClick,
                    categoryLabel = "Expense category", categories = categories,
                    selectedCategory = selectedCategory, onCategorySelect = onCategorySelect,
                    accountLabel = "Paid from account", accounts = sources,
                    selectedAccount = selectedSource, onAccountSelect = onSourceSelect,
                    submitLabel = if (isEditing) "Update expense" else "Save expense entry",
                    submitIcon = if (isEditing) Icons.Default.EditNote else Icons.Default.DoneAll,
                    accent = MediumPurple, onAccent = MaterialTheme.colorScheme.onPrimary,
                    onSubmit = onSubmit
                )
            }

            // Success View
            androidx.compose.animation.AnimatedVisibility(
                visible = showSuccess,
                enter = fadeIn() + scaleIn(initialScale = 1.1f),
                exit = fadeOut() + scaleOut(targetScale = 1.1f)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    SuccessCheckmark(color = SoftRed)
                    Spacer(modifier = Modifier.height(24.dp))
                    Text("Success!", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = SoftRed)
                    Text(if (isEditing) "Expense updated" else "Expense logged successfully", fontSize = 14.sp, color = PolishTextSecondary)
                    Spacer(modifier = Modifier.height(40.dp))
                    Button(
                        onClick = onDone,
                        modifier = Modifier.padding(horizontal = 40.dp).height(48.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PolishBorder, contentColor = PolishTextPrimary)
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun ExpenseHistoryItem(
    expense: ExpenseEntry,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("expense_item_${expense.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(10.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = expense.category,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = PolishTextPrimary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    // Only show badge if source is different from category to avoid "Food [Food]" redundancy
                    if (expense.source.isNotBlank() && !expense.source.trim().equals(expense.category.trim(), ignoreCase = true)) {
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = SoftRed.copy(alpha = 0.1f),
                                contentColor = SoftRed
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Text(
                                text = expense.source,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                if (expense.description.isNotBlank()) {
                    Text(
                        text = expense.description,
                        fontSize = 13.sp,
                        color = PolishTextSecondary
                    )
                }
                Text(
                    text = "${expense.date} • ${expense.time}",
                    fontSize = 11.sp,
                    color = PolishTextSecondary.copy(alpha = 0.6f)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "- ₹${expense.amount.toInt()}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = SoftRed
                )
                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = MediumPurple, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp).testTag("delete_expense_${expense.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete entry",
                        tint = SoftRed.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
