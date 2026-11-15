package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CsvImportExportDialog(
    viewModel: FinanceViewModel,
    defaultType: String, // "Expense" or "Income"
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) } // 0: Guide/Requirements, 1: Column Mapping, 2: Loading/Status
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var csvHeaders by remember { mutableStateOf<List<String>>(emptyList()) }
    var mappingState by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var currentDefaultType by remember { mutableStateOf(defaultType) }
    var importResults by remember { mutableStateOf<Pair<Int, Int>?>(null) } // incomes, expenses
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val appFields = listOf(
        "Amount" to "Amount (e.g. 250.50)",
        "Date" to "Date (e.g. YYYY-MM-DD)",
        "CategoryOrSource" to "Category / Source Name",
        "Account" to "Account / Paid From",
        "Type" to "Transaction Type (Income/Expense)",
        "Description" to "Description / Notes (Optional)",
        "Time" to "Time (Optional)",
        "Month" to "Month (Optional)",
        "Year" to "Year (Optional)"
    )

    fun autoMap(headers: List<String>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val matchKeywords = listOf(
            "Amount" to listOf("amount", "value", "price", "cost", "sum", "rupees", "inr", "money"),
            "Date" to listOf("date", "transaction date", "day", "timestamp", "time_stamp"),
            "CategoryOrSource" to listOf("category", "source", "categoryorsource", "tag", "group", "item"),
            "Account" to listOf("account", "paid from", "paid_from", "destination", "source", "wallet", "method", "payment method", "pay method", "bank"),
            "Type" to listOf("type", "transaction type", "kind"),
            "Description" to listOf("description", "note", "notes", "memo", "comment", "desc"),
            "Time" to listOf("time", "clock"),
            "Month" to listOf("month"),
            "Year" to listOf("year")
        )
        for ((field, matches) in matchKeywords) {
            val matchedHeader = headers.firstOrNull { h ->
                matches.any { m -> h.equals(m, ignoreCase = true) || h.lowercase().contains(m) }
            }
            if (matchedHeader != null) {
                result[field] = matchedHeader
            }
        }
        return result
    }

    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            val headers = viewModel.getCsvHeaders(context, uri)
            if (headers.isNotEmpty()) {
                csvHeaders = headers
                mappingState = autoMap(headers)
                step = 1
            } else {
                Toast.makeText(context, "Failed to read CSV headers. Make sure file is valid.", Toast.LENGTH_LONG).show()
            }
        }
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
                .fillMaxHeight(0.9f)
                .padding(16.dp)
                .testTag("csv_import_dialog_card")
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
                            imageVector = Icons.Default.FileUpload,
                            contentDescription = null,
                            tint = MediumPurple,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "CSV Import Wizard",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PolishTextPrimary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = PolishTextSecondary)
                    }
                }

                HorizontalDivider(color = PolishBorder, modifier = Modifier.padding(vertical = 12.dp))

                when (step) {
                    0 -> {
                        // GUIDE / REQUIREMENTS STEP
                        Text(
                            text = "STEP 1: UNDERSTAND REQUIRED COLUMNS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MediumPurple,
                            letterSpacing = 1.2.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "To import transactions correctly, please match your sheet's columns with our app fields. Here are the core fields:",
                            fontSize = 13.sp,
                            color = PolishTextSecondary
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Box(modifier = Modifier.weight(1f)) {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Required Fields", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text("• Amount: Numeric value (e.g. 500, 1200.50)\n• Date: Transaction date (e.g. 2026-07-08)\n• Category/Source: E.g., Rent, Food, Salary\n• Account / Paid From: E.g., Cash, Bank, Credit Card", fontSize = 12.sp, color = PolishTextSecondary, lineHeight = 18.sp)
                                        }
                                    }
                                }

                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.Info, contentDescription = null, tint = MediumPurple, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Optional Fields", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text("• Type: Defines if it's 'Income' or 'Expense' (If not provided, we will default all rows to what you select next)\n• Description: Details or notes\n• Time / Month / Year", fontSize = 12.sp, color = PolishTextSecondary, lineHeight = 18.sp)
                                        }
                                    }
                                }

                                item {
                                    Text(
                                        text = "Tip: You don't need exact column names! Once you pick the file, you can map any column in your sheet to our app fields dynamically.",
                                        fontSize = 11.sp,
                                        color = MediumPurple,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = { getContentLauncher.launch("text/csv") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("select_csv_file_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = MediumPurple),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Select CSV File", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }

                    1 -> {
                        // COLUMN MAPPING STEP
                        Text(
                            text = "STEP 2: MAP YOUR CSV COLUMNS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MediumPurple,
                            letterSpacing = 1.2.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Match each app field on the left with a column from your uploaded sheet on the right.",
                            fontSize = 12.sp,
                            color = PolishTextSecondary
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Box(modifier = Modifier.weight(1f)) {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Default fallback type selection
                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Default Row Type", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                                                Text("Used if 'Type' column is not matched or empty.", fontSize = 11.sp, color = PolishTextSecondary)
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                FilterChip(
                                                    selected = currentDefaultType == "Expense",
                                                    onClick = { currentDefaultType = "Expense" },
                                                    label = { Text("Expense", fontSize = 11.sp) }
                                                )
                                                FilterChip(
                                                    selected = currentDefaultType == "Income",
                                                    onClick = { currentDefaultType = "Income" },
                                                    label = { Text("Income", fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                    }
                                }

                                items(appFields) { (fieldKey, fieldLabel) ->
                                    var dropdownExpanded by remember { mutableStateOf(false) }
                                    val mappedValue = mappingState[fieldKey] ?: ""

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, PolishBorder, RoundedCornerShape(8.dp))
                                            .padding(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = if (fieldKey == "Account") "Account / Paid From" else fieldKey,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = PolishTextPrimary
                                                    )
                                                    val isRequired = fieldKey in listOf("Amount", "Date", "CategoryOrSource", "Account")
                                                    if (isRequired) {
                                                        Text(
                                                            text = " *Required",
                                                            fontSize = 11.sp,
                                                            color = SoftRed,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = fieldLabel,
                                                    fontSize = 11.sp,
                                                    color = PolishTextSecondary
                                                )
                                            }

                                            Box(modifier = Modifier.wrapContentSize(Alignment.TopEnd)) {
                                                Button(
                                                    onClick = { dropdownExpanded = true },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = if (mappedValue.isNotEmpty()) MediumPurple.copy(alpha = 0.15f) else Color.Transparent
                                                    ),
                                                    border = androidx.compose.foundation.BorderStroke(1.dp, if (mappedValue.isNotEmpty()) MediumPurple else PolishBorder),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = mappedValue.ifEmpty { "Select Column..." },
                                                            fontSize = 12.sp,
                                                            color = if (mappedValue.isNotEmpty()) MediumPurple else PolishTextSecondary,
                                                            fontWeight = if (mappedValue.isNotEmpty()) FontWeight.Bold else FontWeight.Normal
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Icon(
                                                            imageVector = Icons.Default.ArrowDropDown,
                                                            contentDescription = null,
                                                            tint = if (mappedValue.isNotEmpty()) MediumPurple else PolishTextSecondary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }

                                                DropdownMenu(
                                                    expanded = dropdownExpanded,
                                                    onDismissRequest = { dropdownExpanded = false }
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text("[ Don't Map / None ]", color = SoftRed, fontSize = 13.sp) },
                                                        onClick = {
                                                            mappingState = mappingState.toMutableMap().apply { remove(fieldKey) }
                                                            dropdownExpanded = false
                                                        }
                                                    )
                                                    csvHeaders.forEach { header ->
                                                        DropdownMenuItem(
                                                            text = { Text(header, fontSize = 13.sp) },
                                                            onClick = {
                                                                mappingState = mappingState.toMutableMap().apply { put(fieldKey, header) }
                                                                dropdownExpanded = false
                                                            }
                                                        )
                                                    }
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
                                onClick = { step = 0 },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(8.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
                            ) {
                                Text("Back", color = PolishTextSecondary)
                            }

                            Button(
                                onClick = {
                                    val amountMapped = mappingState["Amount"]?.isNotEmpty() == true
                                    val dateMapped = mappingState["Date"]?.isNotEmpty() == true
                                    val catMapped = mappingState["CategoryOrSource"]?.isNotEmpty() == true
                                    val acctMapped = mappingState["Account"]?.isNotEmpty() == true

                                    if (!amountMapped || !dateMapped || !catMapped || !acctMapped) {
                                        Toast.makeText(context, "Please map all required fields: Amount, Date, Category, and Account.", Toast.LENGTH_LONG).show()
                                        return@Button
                                    }

                                    step = 2
                                    val uri = selectedUri
                                    if (uri != null) {
                                        viewModel.importCsvWithMapping(
                                            context = context,
                                            uri = uri,
                                            mapping = mappingState,
                                            defaultType = currentDefaultType,
                                            onSuccess = { inc, exp ->
                                                importResults = Pair(inc, exp)
                                                errorMessage = null
                                            },
                                            onError = { err ->
                                                errorMessage = err
                                                importResults = null
                                            }
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1.5f)
                                    .height(48.dp)
                                    .testTag("confirm_import_mapping_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = MediumPurple),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Proceed Import", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }

                    2 -> {
                        // IMPORT PROCESSING / STATUS STEP
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            val results = importResults
                            val error = errorMessage

                            if (results == null && error == null) {
                                CircularProgressIndicator(color = MediumPurple, modifier = Modifier.size(48.dp))
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Processing CSV file and importing transactions...",
                                    fontSize = 14.sp,
                                    color = PolishTextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            } else if (error != null) {
                                Icon(Icons.Default.Error, contentDescription = null, tint = SoftRed, modifier = Modifier.size(64.dp))
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Import Failed",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SoftRed
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = error,
                                    fontSize = 14.sp,
                                    color = PolishTextSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            } else if (results != null) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(64.dp))
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Import Successful!",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PolishTextPrimary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = PolishBorder.copy(alpha = 0.3f)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .padding(16.dp)
                                            .fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Expenses Imported:", fontSize = 13.sp, color = PolishTextSecondary)
                                            Text("${results.second}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ErrorRed)
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Incomes Imported:", fontSize = 13.sp, color = PolishTextSecondary)
                                            Text("${results.first}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = EmeraldGreen)
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        HorizontalDivider(color = PolishBorder.copy(alpha = 0.5f))
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Total Transactions:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                                            Text("${results.first + results.second}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MediumPurple)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MediumPurple),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Done", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            }
        }
    }
}
