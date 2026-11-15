package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.data.invest.Found
import com.example.data.invest.InvestPrefs
import com.example.data.model.ExpenseEntry
import com.example.data.model.InvHolding
import com.example.data.model.InvSip
import com.example.ui.theme.*
import com.example.viewmodel.InvestViewModel
import kotlinx.coroutines.delay
import java.util.Locale

// Sheets for Investments: record a purchase, record a sale, set up a SIP, and match old Investment expenses.

private fun dec(v: Double, places: Int = 3): String = String.format(Locale.US, "%.${places}f", v).trimEnd('0').trimEnd('.')
private fun cleanDecimal(s: String, max: Int = 12): String {
    val f = s.filter { it.isDigit() || it == '.' }
    val i = f.indexOf('.')
    return (if (i < 0) f else f.substring(0, i + 1) + f.substring(i + 1).replace(".", "")).take(max)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InvestSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = sMid(), sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/** The same success view the income and expense forms show: the tick draws itself, "Success!", then Done. */
@Composable
private fun InvestSuccess(sub: String, detail: String, onDone: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SuccessCheckmark(color = EmeraldGreen)
        Spacer(Modifier.height(24.dp))
        Text("Success!", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = EmeraldGreen)
        Text(sub, fontSize = 14.sp, color = PolishTextSecondary)
        if (detail.isNotBlank()) Text(detail, fontSize = 12.sp, color = PolishMuted, modifier = Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(36.dp))
        Button(onClick = onDone, modifier = Modifier.height(48.dp), shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 40.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PolishBorder, contentColor = PolishTextPrimary)) { Text("Done", fontWeight = FontWeight.Bold) }
    }
}

/** Form on top, success view after saving, with the same fade-and-scale swap as the expense form. */
@Composable
private fun FormOrSuccess(done: Boolean, success: @Composable () -> Unit, form: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        AnimatedVisibility(visible = !done, enter = fadeIn() + scaleIn(initialScale = 0.95f), exit = fadeOut() + scaleOut(targetScale = 0.95f)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = form)
        }
        AnimatedVisibility(visible = done, enter = fadeIn() + scaleIn(initialScale = 1.1f), exit = fadeOut() + scaleOut(targetScale = 1.1f)) { success() }
    }
}

@Composable
private fun DateField(date: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    val context = LocalContext.current
    Box(modifier) {
        OutlinedTextField(
            value = "${prettyDay(date)} ${date.take(4)}", onValueChange = {}, readOnly = true, singleLine = true, label = { Text("Date") },
            trailingIcon = { Icon(Icons.Default.CalendarMonth, null, Modifier.size(18.dp)) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()
        )
        Box(Modifier.matchParentSize().clip(RoundedCornerShape(10.dp)).clickable {
            val p = date.split("-").map { it.toInt() }
            android.app.DatePickerDialog(context, { _, y, m, d -> onPick(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)) }, p[0], p[1] - 1, p[2])
                .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
        })
    }
}

@Composable
private fun SwitchRow(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = PolishTextPrimary)
            Text(sub, fontSize = 12.sp, color = PolishTextSecondary)
        }
        SSwitch(on, onChange)
    }
}

/**
 * "Fund or stock" bar. It is a dropdown of what is already held; the last entry, "+ Add new", turns the bar into a
 * text box. While typing, matching funds or stocks are listed underneath so the new holding can get live prices.
 */
@Composable
private fun HoldingPicker(
    held: List<InvHolding>, selected: InvHolding?, onSelect: (InvHolding) -> Unit,
    adding: Boolean, onAdding: (Boolean) -> Unit, name: String, onName: (String) -> Unit, allowNew: Boolean = true
) {
    var open by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(adding) { if (adding) runCatching { focus.requestFocus() } }
    Box(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = if (adding) name else selected?.name ?: "", onValueChange = { if (adding) onName(it.take(80)) }, readOnly = !adding, singleLine = true,
            label = { Text(if (adding) "New fund or stock name" else "Fund or stock") },
            placeholder = { Text(if (adding) "Type at least 3 letters" else "Choose one") },
            trailingIcon = { IconButton(onClick = { if (held.isNotEmpty()) { if (adding) onAdding(false); open = true } }) { Icon(Icons.Default.ArrowDropDown, "Choose from your holdings") } },
            shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().focusRequester(focus)
        )
        if (!adding) Box(Modifier.matchParentSize().clip(RoundedCornerShape(10.dp)).clickable { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 300.dp).widthIn(min = 280.dp)) {
            held.forEach { h ->
                DropdownMenuItem(
                    text = { Column { Text(h.name, fontSize = 14.sp, fontWeight = if (h.syncId == selected?.syncId) FontWeight.SemiBold else FontWeight.Normal); Text(kindLabel(h.kind), fontSize = 11.sp, color = PolishTextSecondary) } },
                    leadingIcon = { LetterTile(h.name, kindColor(h.kind), 28.dp) },
                    onClick = { onSelect(h); onAdding(false); open = false }
                )
            }
            if (allowNew) {
                if (held.isNotEmpty()) HorizontalDivider()
                DropdownMenuItem(text = { Text("+ Add new", color = MediumPurple, fontWeight = FontWeight.SemiBold) }, onClick = { onAdding(true); open = false })
            }
        }
    }
}

// ------------------------------------------------------------------ Record a purchase

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecordPurchaseSheet(iv: InvestViewModel, pf: Portfolio, sips: List<InvSip>, req: PurchaseReq, onDismiss: () -> Unit) {
    val held = pf.items.map { it.h }.sortedBy { it.name.lowercase() }
    val exp: ExpenseEntry? = req.expense
    // An old Investment expense is pre-matched to the holding whose name it mentions, when there is one.
    val guess = exp?.let { e -> held.firstOrNull { e.description.contains(it.name, ignoreCase = true) || it.name.contains(e.description.trim(), ignoreCase = true) && e.description.trim().length >= 4 } }
    var selected by remember { mutableStateOf(req.holding ?: guess ?: if (exp == null) held.firstOrNull() else null) }
    var adding by remember { mutableStateOf(held.isEmpty() || (exp != null && guess == null && req.holding == null)) }
    var name by remember { mutableStateOf(if (exp != null && guess == null) exp.description.take(80) else "") }
    var kind by remember { mutableStateOf("mf") }
    var code by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Found>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf(exp?.amount?.let { dec(it, 2) } ?: "") }
    var date by remember { mutableStateOf(exp?.date ?: todayIso()) }
    var units by remember { mutableStateOf("") }
    var unitsEdited by remember { mutableStateOf(false) }
    var priceUsed by remember { mutableStateOf<Double?>(null) }
    var logExpense by remember { mutableStateOf(true) }
    var repeat by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

    val n = amount.toDoubleOrNull() ?: 0.0
    val curKind = if (adding) kind else selected?.kind ?: "mf"
    val curCode = if (adding) code else selected?.code ?: ""
    val curName = if (adding) name.trim() else selected?.name ?: ""
    val hasSip = !adding && selected != null && sips.any { it.holdingId == selected!!.syncId }
    val day = date.takeLast(2).toInt()

    // Search while typing a new name (a short pause so every keystroke does not hit the network).
    LaunchedEffect(name, kind, adding) {
        results = emptyList()
        if (adding && code.isBlank() && name.trim().length >= 3) { searching = true; delay(450); results = iv.search(name, kind); searching = false } else searching = false
    }
    // Units follow the amount and the price on the chosen date, until the user types their own.
    LaunchedEffect(curKind, curCode, date, n, adding, selected?.syncId) {
        if (unitsEdited) return@LaunchedEffect
        val p = iv.priceOn(curKind, curCode, date, fallback = if (adding) 0.0 else selected?.price ?: 0.0)
        priceUsed = p
        units = if (p != null && p > 0 && n > 0) dec(n / p) else ""
    }

    InvestSheet(onDismiss) {
        FormOrSuccess(done, success = {
            InvestSuccess("Purchase recorded", "${sInr(n)} · $curName" + (if (adding) " · new investment" else "") + (if (repeat && !hasSip) " · SIP on the ${invOrdinal(day)}" else ""), onDismiss)
        }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Record a purchase", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                SPill(if (adding) "New investment" else kindLabel(curKind), MediumPurple)
            }
            Text(if (exp != null) "Pick the holding this ${sInr(exp.amount)} expense from ${prettyDay(exp.date)} was for. No second expense is added."
                else "For something you already bought in your broker or fund app. Nothing is bought from here.", fontSize = 12.sp, color = PolishTextSecondary)

            HoldingPicker(held, selected, onSelect = { selected = it; unitsEdited = false }, adding = adding, onAdding = { adding = it; unitsEdited = false },
                name = name, onName = { name = it; code = ""; unitsEdited = false })

            if (adding) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SChip("Mutual fund", kind == "mf") { kind = "mf"; code = ""; unitsEdited = false }
                    SChip("Stock", kind == "stock") { kind = "stock"; code = ""; unitsEdited = false }
                }
                when {
                    code.isNotBlank() -> Text("Linked to live prices" + (if (kind == "mf") " (scheme $code)." else " ($code)."), fontSize = 12.sp, color = EmeraldGreen)
                    searching -> Text("Searching…", fontSize = 12.sp, color = PolishTextSecondary)
                    results.isNotEmpty() -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(sLow()).border(1.dp, sHairline(), RoundedCornerShape(12.dp))) {
                        Text("Pick the exact one to get live prices", fontSize = 11.sp, color = PolishMuted, modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp))
                        results.take(6).forEach { f ->
                            Column(Modifier.fillMaxWidth().clickable { name = f.name; code = f.code; results = emptyList(); unitsEdited = false }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(f.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = PolishTextPrimary)
                                if (f.note.isNotBlank() || kind == "stock") Text(listOf(f.code, f.note).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 11.sp, color = PolishTextSecondary)
                            }
                        }
                    }
                    name.trim().length >= 3 -> Text("No match found. It will be saved as typed, without live prices; you can set its price yourself later.", fontSize = 12.sp, color = PolishTextSecondary)
                    else -> Text("Type the name and pick the match. Anything you save here becomes a new investment.", fontSize = 12.sp, color = PolishTextSecondary)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amount, onValueChange = { amount = cleanDecimal(it, 10) }, readOnly = exp != null, singleLine = true, label = { Text("Amount") }, prefix = { Text("₹") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)
                )
                DateField(date, Modifier.weight(1f)) { if (exp == null) { date = it } }
            }

            OutlinedTextField(
                value = units, onValueChange = { units = cleanDecimal(it); unitsEdited = true }, singleLine = true,
                label = { Text(if (curKind == "mf") "Units" else "Shares") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth(),
                supportingText = {
                    Text(when {
                        unitsEdited -> "Your own figure. The amount invested stays ${sInr(n)}."
                        priceUsed != null && units.isNotBlank() -> "Estimated from ${if (curKind == "mf") "the NAV" else "the price"} of ${fmtPrice(priceUsed!!)} for ${prettyDay(date)}. Change it if your statement differs."
                        n <= 0 -> "Enter the amount and the ${if (curKind == "mf") "units" else "shares"} are worked out for you."
                        curKind == "stock" -> "Type the number of shares you bought."
                        else -> "No price found for this yet. Type the units, or leave it blank and add them later."
                    })
                }
            )

            if (exp == null) SwitchRow("Also log as an expense", "Under Investment, from your bank, so cash flow stays right", logExpense) { logExpense = it }
            if (!hasSip) SwitchRow("Repeat every month", "Sets this up as a SIP of ${if (n > 0) sInr(n) else "this amount"} on the ${invOrdinal(day)}", repeat) { repeat = it }

            SButton(if (n > 0) "Record ${sInr(n)} purchase" else "Record purchase", onClick = {
                saving = true
                iv.recordPurchase(if (adding) null else selected, curName, curKind, curCode, n, date, units.toDoubleOrNull() ?: 0.0, estimated = !unitsEdited,
                    logExpense = exp == null && logExpense, sipDay = if (repeat && !hasSip) day else 0, linkId = exp?.syncId ?: "") { saving = false; done = true }
            }, modifier = Modifier.fillMaxWidth(), enabled = !saving && n > 0 && curName.isNotBlank())
        }
    }
}

// ------------------------------------------------------------------ Record a sale

@Composable
internal fun RecordSaleSheet(iv: InvestViewModel, pf: Portfolio, start: InvHolding?, onDismiss: () -> Unit) {
    val owned = pf.items.filter { it.units > 0 }
    var selected by remember { mutableStateOf(start?.takeIf { s -> owned.any { it.h.syncId == s.syncId } } ?: owned.firstOrNull()?.h) }
    val st = owned.firstOrNull { it.h.syncId == selected?.syncId }
    var units by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var amountEdited by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(todayIso()) }
    var logMoney by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    // What was recorded, kept for the success view (the holding's numbers change the moment the sale is saved).
    var summary by remember { mutableStateOf("") }

    val u = units.toDoubleOrNull() ?: 0.0
    val got = amount.toDoubleOrNull() ?: 0.0
    val tooMany = st != null && u > st.units + 1e-6
    val basis = if (st != null && st.units > 0) st.invested * (u.coerceAtMost(st.units) / st.units) else 0.0
    val profit = got - basis

    LaunchedEffect(u, st?.h?.syncId, st?.price) { if (!amountEdited) amount = if (st != null && u > 0 && st.price > 0) dec(Math.round(u * st.price).toDouble(), 2) else "" }

    InvestSheet(onDismiss) {
        FormOrSuccess(done, success = { InvestSuccess("Sale recorded", summary, onDismiss) }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Record a sale", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                if (st != null) SPill(kindLabel(st.h.kind), MediumPurple)
            }
            Text("For something you already sold in your broker or fund app, so the holding and your booked profit stay right. Nothing is sold from here.", fontSize = 12.sp, color = PolishTextSecondary)
            if (owned.isEmpty()) Text("You have nothing to sell yet.", fontSize = 14.sp, color = PolishTextPrimary)
            else {
                HoldingPicker(owned.map { it.h }, selected, onSelect = { selected = it; units = ""; amountEdited = false }, adding = false, onAdding = {}, name = "", onName = {}, allowNew = false)
                if (st != null) Text("You hold ${fmtUnits(st.units)} ${unitWord(st.h.kind, st.units)}, bought at an average of ${fmtPrice(st.avg)}.", fontSize = 12.sp, color = PolishTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = units, onValueChange = { units = cleanDecimal(it) }, singleLine = true, isError = tooMany,
                        label = { Text(if (st?.h?.kind == "stock") "Shares sold" else "Units sold") },
                        trailingIcon = { TextButton(onClick = { st?.let { units = dec(it.units, 4) } }) { Text("All") } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)
                    )
                    DateField(date, Modifier.weight(1f)) { date = it }
                }
                OutlinedTextField(
                    value = amount, onValueChange = { amount = cleanDecimal(it, 10); amountEdited = true }, singleLine = true, label = { Text("Money received") }, prefix = { Text("₹") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth(),
                    supportingText = {
                        Text(when {
                            tooMany -> "That is more than you hold."
                            u > 0 && got > 0 -> (if (profit >= 0) "Profit booked ${sInr(profit)}" else "Loss booked ${sInr(-profit)}") + (if (!amountEdited) ". Worked out from today's price; change it to what reached your bank." else ".")
                            else -> "Enter the units, then check the amount against your bank."
                        }, color = if (tooMany) SoftRed else if (u > 0 && got > 0 && profit < 0) SoftRed else PolishTextSecondary)
                    }
                )
                SwitchRow("Log the money received", "Goes back into your bank; only the profit counts as income", logMoney) { logMoney = it }
                SButton(if (u > 0 && !tooMany) "Record sale of ${fmtUnits(u)} ${unitWord(st?.h?.kind ?: "mf", u)}" else "Record sale", onClick = {
                    val h = st!!.h
                    summary = "${fmtUnits(u)} ${unitWord(h.kind, u)} of ${h.name} · ${sInr(got)} received · " + if (profit >= 0) "${sInr(profit)} profit" else "${sInr(-profit)} loss"
                    saving = true
                    iv.recordSale(h, u, got, date, logMoney) { saving = false; done = true }
                }, modifier = Modifier.fillMaxWidth(), enabled = !saving && st != null && u > 0 && got > 0 && !tooMany)
            }
        }
    }
}

// ------------------------------------------------------------------ SIP

@Composable
internal fun SipFormSheet(iv: InvestViewModel, pf: Portfolio, sips: List<InvSip>, req: SipReq, onDismiss: () -> Unit) {
    val sip = req.sip
    val free = pf.items.map { it.h }.filter { h -> sips.none { it.holdingId == h.syncId } || h.syncId == sip?.holdingId }.sortedBy { it.name.lowercase() }
    var selected by remember { mutableStateOf(pf.items.firstOrNull { it.h.syncId == (sip?.holdingId ?: req.holding?.syncId) }?.h ?: free.firstOrNull()) }
    var amount by remember { mutableStateOf(sip?.amount?.let { dec(it, 2) } ?: "") }
    var day by remember { mutableStateOf(sip?.day?.toString() ?: todayIso().takeLast(2).toInt().toString()) }
    var active by remember { mutableStateOf(sip?.active ?: true) }
    var confirm by remember { mutableStateOf(false) }
    val n = amount.toDoubleOrNull() ?: 0.0
    val d = day.toIntOrNull() ?: 0

    InvestSheet(onDismiss) {
        Text(if (sip != null) "Change SIP" else "Add a SIP", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
        Text("A SIP you already run with your fund house or broker. Each month the app matches the bank debit to it and records the instalment.", fontSize = 12.sp, color = PolishTextSecondary)
        if (free.isEmpty()) {
            Text("Record a purchase of the fund first, then set up its SIP. Every holding you have already has one.", fontSize = 14.sp, color = PolishTextPrimary)
            return@InvestSheet
        }
        if (sip != null || req.holding != null) Text(selected?.name ?: "", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
        else HoldingPicker(free, selected, onSelect = { selected = it }, adding = false, onAdding = {}, name = "", onName = {}, allowNew = false)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = amount, onValueChange = { amount = cleanDecimal(it, 10) }, singleLine = true, label = { Text("Amount each month") }, prefix = { Text("₹") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1.4f)
            )
            OutlinedTextField(
                value = day, onValueChange = { v -> day = v.filter(Char::isDigit).take(2) }, singleLine = true, label = { Text("Day") }, isError = day.isNotBlank() && d !in 1..31,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)
            )
        }
        Text(if (d in 1..31) "Expected on the ${invOrdinal(d)} of every month" + (if (d > 28) " (the last day in shorter months)." else ".") else "Day of the month, 1 to 31.", fontSize = 12.sp, color = PolishTextSecondary)
        if (sip != null) SwitchRow("Active", "Turn off to pause it without losing its history", active) { active = it }
        SButton(if (sip != null) "Save changes" else "Add SIP", onClick = {
            iv.saveSip((sip ?: InvSip(holdingId = selected!!.syncId, amount = n, day = d)).copy(amount = n, day = d, active = active)); onDismiss()
        }, modifier = Modifier.fillMaxWidth(), enabled = selected != null && n > 0 && d in 1..31)
        if (sip != null) {
            if (!confirm) Text("Remove this SIP", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SoftRed, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { confirm = true }.padding(vertical = 6.dp))
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Instalments already recorded stay.", fontSize = 12.sp, color = PolishTextSecondary, modifier = Modifier.weight(1f))
                SButton("Remove", { iv.deleteSip(sip); onDismiss() }, danger = true)
            }
        }
    }
}

// ------------------------------------------------------------------ Investment expenses with no holding yet

@Composable
internal fun MatchSheet(items: List<ExpenseEntry>, onMatch: (ExpenseEntry) -> Unit, onIgnore: (ExpenseEntry) -> Unit, onDismiss: () -> Unit) {
    InvestSheet(onDismiss) {
        Text("Expenses to match", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
        Text("These were logged under Investment but are not tied to a holding. Match each to the fund or stock it bought, or ignore it if it was something else.", fontSize = 12.sp, color = PolishTextSecondary)
        if (items.isEmpty()) Text("All matched.", fontSize = 14.sp, color = EmeraldGreen)
        items.take(40).forEach { e ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(sLow()).border(1.dp, sHairline(), RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(e.description.ifBlank { "Investment" }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 2)
                        Text("${prettyDay(e.date)} ${e.date.take(4)} · ${e.source}", fontSize = 11.sp, color = PolishTextSecondary)
                    }
                    Text(sInr(e.amount), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SButton("Ignore", { onIgnore(e) }, Modifier.weight(1f), primary = false)
                    SButton("Match to a holding", { onMatch(e) }, Modifier.weight(1.4f))
                }
            }
        }
        if (items.size > 40) Text("${items.size - 40} more will show as you clear these.", fontSize = 12.sp, color = PolishTextSecondary)
    }
}

// ------------------------------------------------------------------ Profile switches

/** The two Investments switches shown in Profile: record SIPs from bank SMS, and alert when one is missed. */
@Composable
fun InvestSettings() {
    val context = LocalContext.current
    var sms by remember { mutableStateOf(InvestPrefs.recordFromSms(context)) }
    var alert by remember { mutableStateOf(InvestPrefs.alertMissed(context)) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(sLow()).border(1.dp, sHairline(), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SLabel("Investments")
        SwitchRow("Record SIPs from bank SMS", "Matches the debit to a SIP by amount and date", sms) { sms = it; InvestPrefs.setRecordFromSms(context, it) }
        SwitchRow("Alert me if a SIP is missed", "3 days after its date with no debit", alert) { alert = it; InvestPrefs.setAlertMissed(context, it) }
    }
}
