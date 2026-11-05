package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.data.model.SavingsGoal
import com.example.ui.theme.*
import com.example.viewmodel.SavingsViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

// ------------------------------------------------------------------ 5. Save money (also sweeps round-ups and rules)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SaveScreen(d: SavingsData, sv: SavingsViewModel, req: SaveRequest, modifier: Modifier, onBack: () -> Unit, onDone: (String) -> Unit) {
    val sweep = req.sweep
    var amount by remember { mutableStateOf(req.amount?.takeIf { it > 0 }?.toLong()?.toString() ?: "") }
    var goal by remember { mutableStateOf(req.goal ?: d.goals.firstOrNull()?.name ?: "") }
    var source by remember { mutableStateOf("Bank") }
    val focus = androidx.compose.ui.focus.FocusRequester()
    val n = amount.toDoubleOrNull() ?: 0.0
    val g = d.goals.firstOrNull { it.name == goal }
    val before = g?.let { savedForGoal(d.expenses, it.name) } ?: 0.0
    val after = before + n
    // How much sooner the goal is reached at the current monthly pace
    val sinceMonths = g?.let { Math.max(1.0, daysBetween(entriesForGoal(d.expenses, it.name).lastOrNull()?.date ?: d.today, d.today) / 30.4) } ?: 1.0
    val base = g?.let { goalPace(it, before, d.today).perMonth ?: if (before >= 500) Math.round(before / sinceMonths).toDouble() else 0.0 } ?: 0.0
    val m0 = if (g != null && base > 0 && g.target > before) Math.ceil((g.target - before) / base).toInt() else null
    val m1 = if (g != null && base > 0 && g.target > after) Math.ceil((g.target - after) / base).toInt() else if (g != null && after >= g.target) 0 else null
    val pctAfter = if (g != null && g.target > 0) Math.min(100L, Math.round(after / g.target * 100)) else 0L

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(top = 16.dp, bottom = 130.dp)
    ) {
        item { ScreenHeader(if (sweep != null) "Sweep" else "Save money", onBack) }
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SLabel("Amount")
                androidx.compose.foundation.text.BasicTextField(
                    value = if (n > 0) sInr(n) else "", onValueChange = { if (sweep == null) amount = it.filter(Char::isDigit).take(8) },
                    readOnly = sweep != null, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 52.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MediumPurple),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    decorationBox = { inner -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { if (n <= 0) Text("₹0", fontSize = 52.sp, fontWeight = FontWeight.SemiBold, color = PolishMuted); inner() } }
                )
                if (n > 0 && n == d.safe.amount) SPill("Safe-to-save amount", MediumPurple)
                if (sweep != null) SPill("Round-ups and rules waiting", EmeraldGreen)
            }
        }
        if (sweep == null) item {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SChip(sInr(500.0), selected = n == 500.0) { amount = "500" }
                SChip(sInr(1000.0), selected = n == 1000.0) { amount = "1000" }
                if (d.safe.amount > 0) SChip("Safe ${sInr(d.safe.amount)}", selected = n == d.safe.amount) { amount = d.safe.amount.toLong().toString() }
                SChip("Other") { focus.requestFocus() }
            }
        }
        if (d.goals.isNotEmpty()) item {
            SPanel(color = sMid()) {
                SLabel("Move into")
                (d.goals.map { it.name } + "").forEach { name ->
                    val x = d.goals.firstOrNull { it.name == name }
                    val on = goal == name
                    val b = x?.let { savedForGoal(d.expenses, it.name) } ?: 0.0
                    Row(Modifier.fillMaxWidth().clickable { goal = name }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (on) MediumPurple else sHairline(), CircleShape), contentAlignment = Alignment.Center) { if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(MediumPurple)) }
                        Column {
                            Text(x?.name ?: "No goal", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = PolishTextPrimary)
                            if (x != null) Text("${sInr(b)} → ${sInr(b + if (on) n else 0.0)}", fontSize = 12.sp, color = PolishTextSecondary)
                        }
                    }
                }
            }
        }
        if (g != null && n > 0) item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(EmeraldGreen.copy(alpha = 0.12f)).border(1.dp, EmeraldGreen.copy(alpha = 0.3f), RoundedCornerShape(12.dp)).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.Check, null, tint = EmeraldGreen, modifier = Modifier.size(20.dp))
                Column {
                    if (after >= g.target) Text("${g.name} would be fully funded", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PolishTextPrimary)
                    else if (m0 != null && m1 != null && m0 > m1) Text("${g.name} moves to ${monthLabel(addMonths(d.today.take(7), m1))}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PolishTextPrimary)
                    else Text("${g.name} gets closer", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PolishTextPrimary)
                    Text((if (m0 != null && m1 != null && m0 > m1) "That is ${m0 - m1} month${if (m0 - m1 == 1) "" else "s"} earlier than today, and " else "That brings it to ") + "$pctAfter% of your goal.", fontSize = 12.sp, color = PolishTextSecondary)
                }
            }
        }
        item {
            SPanel(color = sMid()) {
                SLabel("Recorded as")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Expense · $SAVINGS_CATEGORY" + if (g != null) " · ${g.name}" else "", fontSize = 13.sp, color = PolishTextPrimary)
                    Text(if (n > 0) "−${sInr(n)}" else "", fontWeight = FontWeight.SemiBold, color = SoftRed)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Paid from", fontSize = 12.sp, color = PolishTextSecondary)
                    listOf("Bank", "Cash").forEach { SChip(it, selected = source == it) { source = it } }
                }
                if (sweep == null && n > d.safe.amount && d.safe.amount > 0) Text("That is more than your safe amount of ${sInr(d.safe.amount)}.", fontSize = 12.sp, color = GoldenOrange)
                if (source == "Bank" && n > d.bank) Text("That is more than your bank balance of ${sInr(d.bank)}.", fontSize = 12.sp, color = GoldenOrange)
            }
        }
        item {
            SButton(if (n > 0) "Save ${sInr(n)}" else "Enter an amount", {
                sv.save(n, goal, source, sweep)
                onDone("${if (sweep != null) "Swept" else "Saved"} ${sInr(n)}${if (goal.isNotBlank()) " to $goal" else ""}. It is in your expenses as $SAVINGS_CATEGORY.")
            }, Modifier.fillMaxWidth(), enabled = n > 0)
        }
    }
}

// ------------------------------------------------------------------ goal form

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalFormSheet(goal: SavingsGoal?, goals: List<SavingsGoal>, sv: SavingsViewModel, onDismiss: () -> Unit, onSaved: (String) -> Unit, onDeleted: () -> Unit) {
    val today = todayIso()
    var name by remember { mutableStateOf(goal?.name ?: "") }
    var target by remember { mutableStateOf(goal?.target?.toLong()?.toString() ?: "") }
    var date by remember { mutableStateOf(goal?.targetDate ?: "") }
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val t = target.toDoubleOrNull() ?: 0.0
    val clash = goal == null && goals.any { it.name.trim().equals(name.trim(), ignoreCase = true) }
    val badDate = date.isNotBlank() && date <= today
    val ok = name.isNotBlank() && t > 0 && !clash && !badDate

    if (picking) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = it }
                        date = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(cal.time)
                    }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = sMid()) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (goal == null) "New goal" else "Edit goal", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = PolishTextPrimary)
            OutlinedTextField(name, { name = it.take(30) }, label = { Text("Name") }, placeholder = { Text("Goa trip") }, singleLine = true, enabled = goal == null, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
            if (clash) Text("You already have a goal with this name.", fontSize = 12.sp, color = GoldenOrange)
            if (goal != null) Text("The name cannot change, because your saves are linked to it.", fontSize = 12.sp, color = PolishMuted)
            NumberField(target, { target = it }, "Target amount (₹)", Modifier.fillMaxWidth(), maxDigits = 9)
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) { Text(if (date.isBlank()) "Target date (optional)" else "Target date: $date") }
            if (date.isNotBlank()) TextButton(onClick = { date = "" }) { Text("Clear the date") }
            if (badDate) Text("The target date has to be in the future.", fontSize = 12.sp, color = GoldenOrange)
            SButton(if (goal == null) "Create goal" else "Save changes", {
                val id = goal?.syncId ?: java.util.UUID.randomUUID().toString()
                sv.saveGoal(goal?.copy(target = t, targetDate = date) ?: SavingsGoal(name = name.trim(), target = t, targetDate = date, createdAt = today, syncId = id))
                onSaved(id)
            }, Modifier.fillMaxWidth(), enabled = ok)
            if (goal != null) {
                if (confirmDelete) SButton("Delete goal (saves stay in your expenses)", { sv.deleteGoal(goal.syncId); onDeleted() }, Modifier.fillMaxWidth(), danger = true)
                else TextButton(onClick = { confirmDelete = true }) { Text("Delete this goal", color = SoftRed) }
            }
        }
    }
}
