package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

private val QUICK = listOf(100, 500, 1000, 5000)

private fun accountIcon(name: String): ImageVector = when {
    name.contains("bank", true) -> Icons.Default.AccountBalance
    name.contains("card", true) -> Icons.Default.CreditCard
    name.contains("cash", true) -> Icons.Default.Payments
    else -> Icons.Default.AccountBalanceWallet
}

private fun plain(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

/** Zenith-style entry form shared by Log Expense and Log Income (mirrors the web Transactions page). */
@Composable
fun ZenithEntryFormBody(
    amount: String,
    onAmountChange: (String) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit,
    date: String,
    onDateClick: () -> Unit,
    categoryLabel: String,
    categories: List<String>,
    selectedCategory: String,
    onCategorySelect: (String) -> Unit,
    accountLabel: String,
    accounts: List<String>,
    selectedAccount: String,
    onAccountSelect: (String) -> Unit,
    submitLabel: String,
    submitIcon: ImageVector,
    accent: Color,
    onAccent: Color,
    onSubmit: () -> Unit,
) {
    val well = MaterialTheme.colorScheme.surfaceContainerLowest
    val high = MaterialTheme.colorScheme.surfaceContainerHigh
    val line = MaterialTheme.colorScheme.outlineVariant
    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {

        // ---- Amount (centred, like the web) ----
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            CapsLabel("Enter total amount (INR)")
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("₹", fontSize = 26.sp, color = PolishMuted, modifier = Modifier.width(36.dp), textAlign = TextAlign.Center)
                BasicTextField(
                    value = amount,
                    onValueChange = onAmountChange,
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = Geist, fontSize = 44.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp, color = PolishTextPrimary, textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.Center) {
                            if (amount.isEmpty()) Text("0", fontSize = 44.sp, fontWeight = FontWeight.SemiBold, color = PolishMuted.copy(alpha = 0.5f))
                            inner()
                        }
                    }
                )
                IconButton(onClick = { onAmountChange(amount.dropLast(1)) }, modifier = Modifier.width(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace", tint = PolishMuted)
                }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val cur = amount.toDoubleOrNull() ?: 0.0
                QUICK.forEach { n -> QuickChip("+₹%,d".format(n)) { onAmountChange(plain(cur + n)) } }
                QuickChip("Round 100") { onAmountChange(plain(kotlin.math.ceil(cur / 100.0) * 100)) }
            }
        }

        // ---- Category tiles ----
        Column {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                CapsLabel(categoryLabel)
                Text("${categories.size} buckets", fontSize = 11.sp, color = PolishMuted)
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.forEachIndexed { i, cat ->
                    val on = cat == selectedCategory
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(78.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (on) high else Color.Transparent)
                            .then(if (on) Modifier.border(1.dp, line, RoundedCornerShape(8.dp)) else Modifier)
                            .clickable { onCategorySelect(cat) }
                            .padding(vertical = 10.dp, horizontal = 4.dp)
                    ) {
                        LetterTile(cat, zenithCatColor(i))
                        Spacer(Modifier.height(6.dp))
                        Text(cat, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) PolishTextPrimary else PolishTextSecondary)
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.size(4.dp).clip(CircleShape).background(if (on) accent else Color.Transparent))
                    }
                }
            }
        }

        // ---- Accounts ----
        Column {
            CapsLabel(accountLabel, modifier = Modifier.padding(bottom = 10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                accounts.forEach { acc ->
                    val on = acc == selectedAccount
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (on) high else Color.Transparent)
                            .border(1.dp, if (on) accent.copy(alpha = 0.6f) else line, RoundedCornerShape(8.dp))
                            .clickable { onAccountSelect(acc) }
                            .padding(10.dp)
                    ) {
                        Box(Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)).background(high), contentAlignment = Alignment.Center) {
                            Icon(accountIcon(acc), contentDescription = null, tint = MediumPurple, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(acc, fontSize = 12.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // ---- Timestamp + description ----
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CapsLabel("Timestamp & description")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).background(well)
                    .border(1.dp, line, RoundedCornerShape(8.dp)).clickable { onDateClick() }.padding(horizontal = 12.dp)
            ) {
                Icon(Icons.Default.CalendarToday, null, tint = PolishMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text(date, fontSize = 14.sp, color = PolishTextPrimary, modifier = Modifier.weight(1f))
                Icon(Icons.Default.Schedule, null, tint = PolishMuted, modifier = Modifier.size(14.dp))
                Text(" time auto", fontSize = 11.sp, color = PolishMuted)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).background(well)
                    .border(1.dp, line, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Default.Notes, null, tint = PolishMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = description,
                    onValueChange = onDescriptionChange,
                    textStyle = TextStyle(fontFamily = Geist, fontSize = 14.sp, color = PolishTextPrimary),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box { if (description.isEmpty()) Text("e.g. Dinner with the team", fontSize = 14.sp, color = PolishMuted); inner() }
                    }
                )
            }
        }

        HorizontalDivider(color = line)
        Button(
            onClick = onSubmit,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent)
        ) {
            Icon(submitIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(submitLabel, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    Text(
        label, fontSize = 12.sp, color = PolishTextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}
