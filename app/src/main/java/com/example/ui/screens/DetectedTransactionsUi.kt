package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.PendingTransaction
import com.example.data.sms.AutoDetectPrefs
import com.example.data.sms.PendingActions
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel

/** Transactions found in bank SMS, waiting for a tap. Nothing here is in the ledger until it is confirmed. */
@Composable
fun DetectedTransactionsCard(
    viewModel: FinanceViewModel,
    items: List<PendingTransaction>,
    modifier: Modifier = Modifier
) {
    val expenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val incomes by viewModel.allIncomes.collectAsStateWithLifecycle()
    val budgets by viewModel.allCategoryBudgets.collectAsStateWithLifecycle()
    val incomeCategories by viewModel.allIncomeCategories.collectAsStateWithLifecycle()

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ZenithCardTitle(
                Icons.Default.Sms, "Detected from bank SMS",
                "${items.size} waiting for your OK", tint = EmeraldGreen
            )
            items.forEach { item ->
                val isCardPay = item.type == "CardPayment"
                val isExpense = item.type == "Expense"
                val unreadable = item.amount <= 0.0
                val cardPayments by viewModel.allCardPayments.collectAsStateWithLifecycle()
                val duplicate = !unreadable && if (isCardPay) {
                    cardPayments.any { it.date == item.date && it.amount == item.amount }
                } else if (isExpense) {
                    expenses.any { it.date == item.date && it.amount == item.amount }
                } else {
                    incomes.any { it.date == item.date && it.amount == item.amount }
                }
                var category by remember(item.id) { mutableStateOf(item.suggestedCategory) }
                var description by remember(item.id) { mutableStateOf(item.merchant) }
                var menuOpen by remember(item.id) { mutableStateOf(false) }
                val options = if (isExpense) budgets.map { it.category } else incomeCategories.map { it.name }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (unreadable) "Couldn't read this message" else PendingActions.amountLabel(item.amount),
                            fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                            color = if (unreadable) PolishTextPrimary else if (isExpense) ErrorRed else EmeraldGreen
                        )
                        Text(item.date, fontSize = 11.sp, color = PolishTextSecondary)
                    }
                    Text(
                        if (unreadable) "Review the text below and add it by hand if it matters."
                        else "${item.merchant} · ${item.account}" + (item.accountLast4?.let { " •$it" } ?: ""),
                        fontSize = 13.sp, color = PolishTextSecondary
                    )
                    if (item.rawText != null) {
                        Text(item.rawText, fontSize = 11.sp, color = PolishTextSecondary, maxLines = 4)
                    }
                    if (duplicate) {
                        Text("An entry with the same amount and date already exists. Possible duplicate.", fontSize = 11.sp, color = ErrorRed, fontWeight = FontWeight.Medium)
                    }
                    if (isCardPay && !unreadable) {
                        Text("Credit card bill payment. It will reduce your card due.", fontSize = 12.sp, color = PolishTextSecondary)
                    }
                    if (!unreadable && !isCardPay) {
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Description", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        )
                        Box {
                            TextButton(onClick = { menuOpen = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                                Text(if (isExpense) "Category: $category" else "Source: $category", fontSize = 12.sp, color = MediumPurple)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MediumPurple)
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                (options + category).distinct().forEach { name ->
                                    DropdownMenuItem(text = { Text(name) }, onClick = { category = name; menuOpen = false })
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { viewModel.dismissPending(item) },
                            modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)
                        ) { Text(if (unreadable) "Dismiss" else "Not mine", fontSize = 13.sp) }
                        if (!unreadable) {
                            Button(
                                onClick = { viewModel.confirmPending(item, category, description) },
                                modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (isExpense) ErrorRed else EmeraldGreen)
                            ) { Text(if (isCardPay) "Record payment" else "Log it", fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                        }
                    }
                }
            }
        }
    }
}

/** The on/off switch. Asking for the SMS permission only happens here, when you turn it on. */
@Composable
fun AutoDetectSettingsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    fun smsGranted() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
    var enabled by remember { mutableStateOf(AutoDetectPrefs.isEnabled(context) && smsGranted()) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (smsGranted()) {
            AutoDetectPrefs.setEnabled(context, true)
            enabled = true
        } else {
            AutoDetectPrefs.setEnabled(context, false)
            enabled = false
            Toast.makeText(context, "SMS permission is needed for auto-detect.", Toast.LENGTH_LONG).show()
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ZenithCardTitle(Icons.Default.FlashOn, "Auto-detect bank SMS", "HDFC and ICICI only", tint = EmeraldGreen, modifier = Modifier.weight(1f))
                Switch(
                    checked = enabled,
                    onCheckedChange = { on ->
                        if (!on) {
                            AutoDetectPrefs.setEnabled(context, false)
                            enabled = false
                        } else if (smsGranted()) {
                            AutoDetectPrefs.setEnabled(context, true)
                            enabled = true
                        } else {
                            val perms = mutableListOf(Manifest.permission.RECEIVE_SMS)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) perms += Manifest.permission.POST_NOTIFICATIONS
                            launcher.launch(perms.toTypedArray())
                        }
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = EmeraldGreen)
                )
            }
            Text(
                "When a bank SMS arrives, Zenith reads it and adds it to a waiting list. You confirm each one before it " +
                    "touches your ledger. Only messages from HDFC and ICICI sender IDs are read; everything else is ignored, " +
                    "and nothing leaves your phone until you confirm.",
                fontSize = 12.sp, color = PolishTextSecondary
            )

            // Open the category + description card by itself, without tapping the notification.
            var autoOpen by remember { mutableStateOf(com.example.ui.quicklog.QuickLogLauncher.isOn(context)) }
            // Coming back from the phone's settings screen: show whether the permission was actually given.
            androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                autoOpen = com.example.ui.quicklog.QuickLogLauncher.isOn(context)
                onPauseOrDispose { }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Open the card by itself", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                    Text(
                        "When a spend is detected, the category and description card appears straight away, without tapping the notification. " +
                            "Needs the \"Appear on top\" permission.",
                        fontSize = 12.sp, color = PolishTextSecondary
                    )
                }
                Switch(
                    checked = autoOpen,
                    onCheckedChange = { on ->
                        AutoDetectPrefs.setAutoOpen(context, on)
                        if (on && !com.example.ui.quicklog.QuickLogLauncher.hasPermission(context)) {
                            Toast.makeText(context, "Allow Zenith to appear on top, then come back.", Toast.LENGTH_LONG).show()
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${context.packageName}"))
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                        autoOpen = com.example.ui.quicklog.QuickLogLauncher.isOn(context)
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = EmeraldGreen)
                )
            }
        }
    }
}
