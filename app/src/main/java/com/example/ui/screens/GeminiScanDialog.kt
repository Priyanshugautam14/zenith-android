package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.api.TransactionAnalysisResult
import com.example.ui.parseMarkdown
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeminiScanDialog(
    viewModel: FinanceViewModel,
    imageUri: Uri,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var analysisState by remember { mutableStateOf("Analyzing") } // "Analyzing", "Success", "Error"
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Form fields editable by user
    var transactionType by remember { mutableStateOf("Expense") } // "Expense" or "Income"
    var amountText by remember { mutableStateOf("") }
    var descriptionText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }
    var timeText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Others") }
    var selectedAccount by remember { mutableStateOf("Bank") }
    var explanationText by remember { mutableStateOf("") }

    val expenseCategories = listOf(
        "Rent", "Food", "Delhi Home Utilities", "Traveling Costs",
        "Investment", "Personal Expense", "Metro card", "Rikshaw",
        "My Mobile Recharge", "Wifi", "Electricity", "Water Bill",
        "Food From outside", "Shopping for me", "Home grocery / Food",
        "Office Travel", "Mumbai Electricity", "Others"
    )

    val incomeSources = listOf(
        "Salary", "Gift", "Reward", "Reimbursement", "Cash in wallet",
        "Refund", "Bonus", "Sudexo", "Freelancing", "Other"
    )

    val accountsList = listOf("Bank", "Emergency Fund", "Cash")

    var categoryDropdownExpanded by remember { mutableStateOf(false) }
    var accountDropdownExpanded by remember { mutableStateOf(false) }

    var useAiScanning by remember { mutableStateOf(false) }
    val sharedPrefs = remember { context.getSharedPreferences("chatbot_prefs", Context.MODE_PRIVATE) }
    val userApiKey = remember { sharedPrefs.getString("user_gemini_api_key", "") }

    // Start analysis function
    fun startAnalysis(isAi: Boolean) {
        analysisState = "Analyzing"
        viewModel.analyzeTransactionImage(
            context = context,
            uri = imageUri,
            useAi = isAi,
            userApiKey = userApiKey,
            onSuccess = { result ->
                transactionType = result.type
                amountText = result.amount.toString()
                descriptionText = result.description
                dateText = result.date
                timeText = result.time
                selectedCategory = result.categoryOrSource
                selectedAccount = result.account
                explanationText = result.explanation
                analysisState = "Success"
            },
            onError = { err ->
                errorMessage = err
                analysisState = "Error"
            }
        )
    }

    // Initial analysis on launch (Local first)
    LaunchedEffect(imageUri) {
        startAnalysis(false)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.95f)
                .padding(16.dp)
                .testTag("local_scan_dialog_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.DocumentScanner,
                            contentDescription = null,
                            tint = MediumPurple,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = if (useAiScanning) "AI Receipt Scanner" else "Smart Local Scanner",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PolishTextPrimary
                            )
                            if (analysisState == "Analyzing") {
                                Text(
                                    text = if (useAiScanning) "Using Gemini AI" else "Processing Locally (Offline)",
                                    fontSize = 11.sp,
                                    color = MediumPurple,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (analysisState != "Success") {
                            Text("AI", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (useAiScanning) MediumPurple else PolishTextSecondary)
                            Switch(
                                checked = useAiScanning,
                                onCheckedChange = { 
                                    useAiScanning = it
                                    startAnalysis(it)
                                },
                                modifier = Modifier.scale(0.7f),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = AccentWhite,
                                    checkedTrackColor = MediumPurple,
                                    uncheckedThumbColor = PolishTextSecondary,
                                    uncheckedTrackColor = PolishBorder
                                )
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = PolishTextSecondary)
                        }
                    }
                }

                HorizontalDivider(color = PolishBorder, modifier = Modifier.padding(vertical = 12.dp))

                when (analysisState) {
                    "Analyzing" -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            // Thumbnail
                            AsyncImage(
                                model = imageUri,
                                contentDescription = "Selected Receipt",
                                modifier = Modifier
                                    .size(160.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, PolishBorder, RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            CircularProgressIndicator(color = MediumPurple, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (useAiScanning) "AI is analyzing your transaction details..." else "Smart Local Scanner is reading your image...",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PolishTextPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (useAiScanning) "Using advanced Gemini models to extract amount, merchant, and details." else "Extracting text locally without using internet or AI.",
                                fontSize = 12.sp,
                                color = PolishTextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                    }
                    "Error" -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Error, contentDescription = null, tint = SoftRed, modifier = Modifier.size(64.dp))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Scanning Failed",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = SoftRed
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = errorMessage ?: "Could not extract data from this image.",
                                fontSize = 14.sp,
                                color = PolishTextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
                                ) {
                                    Text("Close", color = PolishTextSecondary)
                                }
                                Button(
                                    onClick = { startAnalysis(useAiScanning) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MediumPurple)
                                ) {
                                    Text("Retry", color = AccentWhite)
                                }
                                
                                if (!useAiScanning) {
                                    Button(
                                        onClick = { 
                                            useAiScanning = true
                                            startAnalysis(true) 
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
                                    ) {
                                        Text("Try AI Scan", color = AccentWhite)
                                    }
                                }
                            }
                        }
                    }
                    "Success" -> {
                        Box(modifier = Modifier.weight(1f)) {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Image and explanation side-by-side or stacked
                                item {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, PolishBorder, RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f))
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = imageUri,
                                            contentDescription = "Selected Receipt",
                                            modifier = Modifier
                                                .size(80.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .border(1.dp, PolishBorder, RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (useAiScanning) "AI CLASSIFICATION ANALYSIS" else "LOCAL EXTRACTION RESULT",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MediumPurple,
                                                letterSpacing = 1.sp
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = explanationText,
                                                fontSize = 12.sp,
                                                color = PolishTextSecondary,
                                                lineHeight = 16.sp
                                            )
                                        }
                                    }
                                }

                                // Type Selector
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Transaction Type", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            FilterChip(
                                                selected = transactionType.equals("Expense", ignoreCase = true),
                                                onClick = {
                                                    transactionType = "Expense"
                                                    if (selectedCategory !in expenseCategories) {
                                                        selectedCategory = "Others"
                                                    }
                                                },
                                                label = { Text("Expense", fontSize = 13.sp) },
                                                modifier = Modifier.weight(1f),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = ErrorRed.copy(alpha = 0.15f),
                                                    selectedLabelColor = ErrorRed
                                                )
                                            )
                                            FilterChip(
                                                selected = transactionType.equals("Income", ignoreCase = true),
                                                onClick = {
                                                    transactionType = "Income"
                                                    if (selectedCategory !in incomeSources) {
                                                        selectedCategory = "Other"
                                                    }
                                                },
                                                label = { Text("Income", fontSize = 13.sp) },
                                                modifier = Modifier.weight(1f),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = EmeraldGreen.copy(alpha = 0.15f),
                                                    selectedLabelColor = EmeraldGreen
                                                )
                                            )
                                        }
                                    }
                                }

                                // Amount & Description Row
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = amountText,
                                            onValueChange = { amountText = it },
                                            label = { Text("Amount") },
                                            modifier = Modifier.weight(1f).testTag("local_amount_input"),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )

                                        OutlinedTextField(
                                            value = dateText,
                                            onValueChange = { dateText = it },
                                            label = { Text("Date (YYYY-MM-DD)") },
                                            modifier = Modifier.weight(1.2f).testTag("local_date_input"),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                    }
                                }

                                // Description Text Field
                                item {
                                    OutlinedTextField(
                                        value = descriptionText,
                                        onValueChange = { descriptionText = it },
                                        label = { Text("Description") },
                                        modifier = Modifier.fillMaxWidth().testTag("local_desc_input"),
                                        singleLine = true,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }

                                // Category & Account Selection
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        // Category Box Dropdown
                                        Box(modifier = Modifier.weight(1f)) {
                                            OutlinedTextField(
                                                value = selectedCategory,
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text(if (transactionType.equals("Expense", ignoreCase = true)) "Category" else "Source") },
                                                shape = RoundedCornerShape(8.dp),
                                                trailingIcon = {
                                                    IconButton(onClick = { categoryDropdownExpanded = true }) {
                                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth().clickable { categoryDropdownExpanded = true }
                                            )
                                            DropdownMenu(
                                                expanded = categoryDropdownExpanded,
                                                onDismissRequest = { categoryDropdownExpanded = false }
                                            ) {
                                                val categories = if (transactionType.equals("Expense", ignoreCase = true)) expenseCategories else incomeSources
                                                categories.forEach { cat ->
                                                    DropdownMenuItem(
                                                        text = { Text(cat) },
                                                        onClick = {
                                                            selectedCategory = cat
                                                            categoryDropdownExpanded = false
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        // Account Box Dropdown
                                        Box(modifier = Modifier.weight(1f)) {
                                            OutlinedTextField(
                                                value = selectedAccount,
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text("Payment Account") },
                                                shape = RoundedCornerShape(8.dp),
                                                trailingIcon = {
                                                    IconButton(onClick = { accountDropdownExpanded = true }) {
                                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth().clickable { accountDropdownExpanded = true }
                                            )
                                            DropdownMenu(
                                                expanded = accountDropdownExpanded,
                                                onDismissRequest = { accountDropdownExpanded = false }
                                            ) {
                                                accountsList.forEach { acct ->
                                                    DropdownMenuItem(
                                                        text = { Text(acct) },
                                                        onClick = {
                                                            selectedAccount = acct
                                                            accountDropdownExpanded = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(8.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
                            ) {
                                Text("Cancel", color = PolishTextSecondary)
                            }

                            Button(
                                onClick = {
                                    val finalAmount = amountText.toDoubleOrNull() ?: 0.0
                                    if (finalAmount <= 0.0) {
                                        Toast.makeText(context, "Please enter a valid amount.", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }

                                    val updatedResult = TransactionAnalysisResult(
                                        type = transactionType,
                                        amount = finalAmount,
                                        categoryOrSource = selectedCategory,
                                        account = selectedAccount,
                                        description = descriptionText.ifBlank { "Scanned Transaction" },
                                        date = dateText,
                                        time = timeText,
                                        explanation = explanationText
                                    )

                                    viewModel.insertAnalyzedTransaction(updatedResult) {
                                        Toast.makeText(context, "Transaction successfully added to logs!", Toast.LENGTH_LONG).show()
                                        onDismiss()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1.5f)
                                    .height(48.dp)
                                    .testTag("confirm_scanned_transaction_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = MediumPurple),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Approve & Save", fontWeight = FontWeight.Bold, color = AccentWhite)
                            }
                        }
                    }
                }
            }
        }
    }
}
