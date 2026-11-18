package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.*
import com.example.viewmodel.SavingsViewModel

private const val GOAL_WEEKENDS = 3
private val RULE_PRESETS = listOf(Triple("Takeaway orders", "swiggy, zomato, blinkit, eatsure, food", 50.0), Triple("Cab rides", "uber, ola, rapido, cab", 20.0))

@Composable
private fun PlanRow(title: String, sub: String, on: Boolean, trailing: @Composable (() -> Unit)? = null, onClick: (() -> Unit)? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f).let { if (onClick != null) it.clickable(onClick = onClick) else it }) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = PolishTextPrimary)
            Text(sub, fontSize = 12.sp, color = PolishTextSecondary)
        }
        trailing?.invoke()
        SSwitch(on, onChange)
    }
}

// ------------------------------------------------------------------ 3. Auto-save

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutoSaveScreen(d: SavingsData, sv: SavingsViewModel, modifier: Modifier, onBack: () -> Unit, toast: (String) -> Unit) {
    val c = d.prefs; val ym = d.today.take(7)
    var payOpen by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val paid = d.incomes.filter { it.date.startsWith(ym) && it.source == c.source }.sumOf { it.amount }
    val share = Math.floor(paid * c.percent / 100)
    val doneThisMonth = c.lastAutoMonth >= ym
    val alreadyAuto = d.expenses.any { isSavings(it) && it.date.startsWith(ym) && it.description.startsWith("Payday auto-save") }
    val next = Math.min(30, c.percent + c.smtStep)
    val monthlyRoundUp = d.expenses.filter { !isSavings(it) && it.date >= addDays(d.today, -30) && it.date <= d.today }.sumOf { roundUp(it.amount, c.roundTo) }
    val lockGoal = d.goals.firstOrNull()

    if (adding) NewRuleDialog(onDismiss = { adding = false }) { l, k, a ->
        sv.updatePrefs { it.copy(rules = it.rules + SavingsRule(java.util.UUID.randomUUID().toString(), l, k, a, true, nowStamp())) }; adding = false
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(top = 16.dp, bottom = 130.dp)
    ) {
        item { ScreenHeader("Savings", onBack) }
        item { TitleBlock("Set once, forget it", "Auto-save") }
        item {
            SPanel(color = sMid()) {
                PlanRow(
                    "Payday: save ${c.percent}%",
                    if (paid > 0) "${sInr(share)} from ${sInr(paid)} ${c.source} this month" else "Saved the day your ${c.source} is recorded, before you can spend it",
                    c.autoOn, onClick = { payOpen = !payOpen },
                    onChange = { on -> sv.updatePrefs { if (on) it.copy(autoOn = true, lastAutoMonth = if (it.lastAutoMonth >= ym) it.lastAutoMonth else ym) else it.copy(autoOn = false) } }
                )
                if (payOpen) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(sHighest()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        FilledTonalIconButton(onClick = { sv.updatePrefs { it.copy(percent = Math.max(1, it.percent - 1)) } }) { Icon(Icons.Default.Remove, "Less") }
                        Text("${c.percent}% of income", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                        FilledTonalIconButton(onClick = { sv.updatePrefs { it.copy(percent = Math.min(90, it.percent + 1)) } }) { Icon(Icons.Default.Add, "More") }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        d.incomeSources.forEach { s -> SChip(s, selected = c.source == s) { sv.updatePrefs { it.copy(source = s) } } }
                    }
                    Text(
                        (if (!c.autoOn) "Off. When on, it starts next month so this month is not counted twice."
                        else if (doneThisMonth) "Already handled for this month. Next run: when ${c.source} is recorded next month."
                        else if (paid > 0) "Ready: ${sInr(share)} from ${sInr(paid)} ${c.source}." else "Waiting for ${c.source} income to be recorded this month.") +
                            if (d.goals.size > 1) " Split equally across your goals." else "", fontSize = 12.sp, color = PolishTextSecondary
                    )
                    SButton(if (alreadyAuto) "Already saved this month" else if (share > 0) "Save this month's ${sInr(share)} now" else "Save this month's share now", { sv.autoSaveNow(toast) }, primary = false, enabled = share > 0 && !alreadyAuto)
                }
                HorizontalDivider(color = sHairline())
                PlanRow("Round up purchases", "Spare change goes to a holding balance", c.roundOn) { on -> sv.updatePrefs { if (on) it.copy(roundOn = true, roundSince = nowStamp()) else it.copy(roundOn = false) } }
                c.rules.forEach { r ->
                    HorizontalDivider(color = sHairline())
                    val waiting = d.pend.rules.firstOrNull { it.rule.syncId == r.syncId }
                    PlanRow(
                        "${r.label}: save ${sInr(r.amount)}",
                        r.keywords + if (r.on && waiting != null && waiting.items.isNotEmpty()) " · ${waiting.items.size} waiting" else if (!r.on) " · paused" else "",
                        r.on,
                        onChange = { on -> sv.updatePrefs { s -> s.copy(rules = s.rules.map { x -> if (x.syncId == r.syncId) x.copy(on = on, since = if (on) nowStamp() else x.since) else x }) } },
                        trailing = { IconButton(onClick = { sv.updatePrefs { s -> s.copy(rules = s.rules.filter { it.syncId != r.syncId }) } }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Close, "Delete ${r.label}", tint = PolishMuted, modifier = Modifier.size(16.dp)) } }
                    )
                }
                SButton("+ New rule", { adding = true }, Modifier.fillMaxWidth(), primary = false)
            }
        }
        item {
            SPanel(color = sMid()) {
                SLabel("Round up to the next")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(10, 50, 100).forEach { v -> SChip(sInr(v.toDouble()), selected = c.roundTo == v) { sv.updatePrefs { it.copy(roundTo = v) } } } }
                Text("About ${sInr(monthlyRoundUp)} a month at your current spending.", fontSize = 12.sp, color = PolishTextSecondary)
            }
        }
        item {
            SPanel(color = MediumPurple.copy(alpha = 0.10f), outline = MediumPurple.copy(alpha = 0.30f)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        SLabel("Save More Tomorrow", MediumPurple)
                        Text(if (c.smtOn && c.smtNext.isNotBlank()) "${c.percent}% → $next% in ${monthLabel(c.smtNext)}" else if (c.percent >= 30) "Already at the 30% cap" else "${c.percent}% → $next% in 3 months", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = PolishTextPrimary)
                    }
                    SRing(25.0, 48.dp, 5.dp, MediumPurple, "+${c.smtStep}%", 11)
                }
                Text("Small, scheduled raises are barely noticed and add up fast.", fontSize = 12.sp, color = PolishTextSecondary)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Raise ${c.smtStep}% every 3 months", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PolishTextPrimary)
                    SSwitch(c.smtOn) { on -> sv.updatePrefs { if (on) it.copy(smtOn = true, smtNext = addMonths(ym, 3)) else it.copy(smtOn = false) } }
                }
            }
        }
        lockGoal?.let { g -> item {
            val locked = g.lockUntil > d.today
            SPanel(color = sMid()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SIconBox(Icons.Default.Lock, GoldenOrange)
                    Column(Modifier.weight(1f)) {
                        Text("Lock ${g.name}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PolishTextPrimary)
                        Text(if (locked) "No withdrawals until ${prettyDay(g.lockUntil)} ${g.lockUntil.take(4)}" else "No withdrawals for 90 days", fontSize = 11.sp, color = PolishTextSecondary)
                    }
                    SSwitch(locked) { on -> if (on) sv.saveGoal(g.copy(lockUntil = addDays(d.today, 90))) else toast("A lock cannot be switched off. An emergency exit is in the goal's settings.") }
                }
            }
        } }
    }
}

@Composable
private fun NewRuleDialog(onDismiss: () -> Unit, onAdd: (String, String, Double) -> Unit) {
    var label by remember { mutableStateOf("") }; var keywords by remember { mutableStateOf("") }; var amount by remember { mutableStateOf("") }
    val amt = amount.toDoubleOrNull() ?: 0.0
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("New rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RULE_PRESETS.forEach { (l, k, a) -> SChip(l) { label = l; keywords = k; amount = a.toLong().toString() } }
                }
                OutlinedTextField(label, { label = it.take(30) }, label = { Text("Name") }, placeholder = { Text("Takeaway orders") }, singleLine = true, shape = RoundedCornerShape(10.dp))
                OutlinedTextField(keywords, { keywords = it.take(80) }, label = { Text("When a purchase mentions") }, placeholder = { Text("swiggy, zomato") }, supportingText = { Text("Separate with commas. Checks the note and category of new purchases.") }, shape = RoundedCornerShape(10.dp))
                NumberField(amount, { amount = it }, "Save this much each time (₹)", Modifier.fillMaxWidth(), maxDigits = 5)
            }
        },
        confirmButton = { TextButton(enabled = label.isNotBlank() && keywords.isNotBlank() && amt > 0, onClick = { onAdd(label.trim(), keywords.trim(), amt) }) { Text("Add rule") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ------------------------------------------------------------------ 4. Insights

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InsightsScreen(d: SavingsData, sv: SavingsViewModel, modifier: Modifier, onBack: () -> Unit) {
    val thisWk = weekStart(d.today); val lastWk = addDays(thisWk, -7)
    val entries = savesOnly(d.expenses)
    val weekSaved = entries.filter { weekStart(it.date) == thisWk }.sumOf { it.amount }
    val prevSaved = entries.filter { weekStart(it.date) == lastWk }.sumOf { it.amount }
    // How far ahead of the straight-line plan the first dated goal is, in days
    val planGoal = d.goals.firstOrNull { it.targetDate.isNotBlank() && it.createdAt.isNotBlank() && daysBetween(it.createdAt, it.targetDate) > 0 }
    val ahead = planGoal?.let { g ->
        val total = daysBetween(g.createdAt, g.targetDate).toDouble()
        val planned = g.target * daysBetween(g.createdAt, d.today).coerceIn(0, total.toInt()) / total
        Math.round((progressForGoal(d.expenses, g.name) - planned) / (g.target / total)).toInt()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(top = 16.dp, bottom = 130.dp)
    ) {
        item { ScreenHeader("Savings", onBack) }
        item { TitleBlock("Weekly summary", "Insights") }
        item {
            SPanel(color = sMid(), outline = MediumPurple.copy(alpha = 0.22f)) {
                SLabel(if (ahead != null && ahead > 0) "You are ahead of plan" else if (ahead != null) "Your plan" else "This week")
                Text(
                    if (planGoal != null && ahead != null) (if (ahead > 0) "$ahead day${if (ahead == 1) "" else "s"} ahead on your ${planGoal.name}" else if (ahead < 0) "${-ahead} day${if (ahead == -1) "" else "s"} behind on your ${planGoal.name}" else "On pace for your ${planGoal.name}")
                    else "You saved ${sInr(weekSaved)} this week",
                    fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = PolishTextPrimary
                )
                Text("You saved ${sInr(weekSaved)} this week" + if (prevSaved > 0) ", ${if (weekSaved >= prevSaved) "up" else "down"} from ${sInr(prevSaved)}." else ".", fontSize = 12.sp, color = PolishTextSecondary)
            }
        }
        item { LeaksCard(d, sv) }
        item { WhatIfCard(d) }
        item { ChallengeCard(d, sv) }
    }
}

@Composable
private fun LeaksCard(d: SavingsData, sv: SavingsViewModel) {
    val leaks = findLeaks(d.expenses, d.budgets, d.today, d.prefs.dismissed)
    val total = leaks.sumOf { it.yearly }
    SPanel(color = sMid()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Money leaks", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = PolishTextPrimary)
            if (total > 0) Text("${sInr(total)} / yr", fontWeight = FontWeight.SemiBold, color = SoftRed, fontSize = 12.sp)
        }
        if (leaks.isEmpty()) Text("Nothing found. It looks for repeated charges, overlapping plans, spending well above last month and late fees.", fontSize = 13.sp, color = PolishMuted)
        leaks.forEachIndexed { i, l ->
            if (i > 0) HorizontalDivider(color = sHairline())
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(4.dp).height(38.dp).clip(CircleShape).background(if (l.hi) SoftRed else GoldenOrange))
                Column(Modifier.weight(1f)) { Text(l.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PolishTextPrimary); Text(l.detail, fontSize = 11.sp, color = PolishTextSecondary) }
                Column(horizontalAlignment = Alignment.End) {
                    Text(sInr(l.yearly), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PolishTextPrimary)
                    Text("Fix", color = MediumPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { sv.updatePrefs { it.copy(dismissed = it.dismissed + l.key) } })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhatIfCard(d: SavingsData) {
    var goalId by remember { mutableStateOf(d.goals.firstOrNull()?.syncId ?: "") }
    val goal = d.goals.firstOrNull { it.syncId == goalId } ?: d.goals.firstOrNull()
    SPanel(color = sMid()) {
        Text("What if I skip…", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = PolishTextPrimary)
        if (goal == null) { Text("Create a goal first. This shows how skipping a purchase brings it closer.", fontSize = 13.sp, color = PolishMuted); return@SPanel }
        if (d.goals.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { d.goals.forEach { SChip(it.name, selected = it.syncId == goal.syncId) { goalId = it.syncId } } }
        val saved = progressForGoal(d.expenses, goal.name)
        val left = Math.max(0.0, goal.target - saved)
        if (left <= 0) { Text("${goal.name} is already reached.", fontSize = 13.sp, color = PolishMuted); return@SPanel }
        val cats = d.expenses.filter { !isSavings(it) && it.date >= addDays(d.today, -60) }.map { it.category }.distinct()
        if (cats.isEmpty()) { Text("Log some spending first. This uses your last 60 days.", fontSize = 13.sp, color = PolishMuted); return@SPanel }
        var cat by remember(goal.syncId) { mutableStateOf(cats.firstOrNull { it == "Food" } ?: cats.first()) }
        val stats = purchaseStats(d.expenses, cat, d.today)
        var n by remember(goal.syncId, cat) { mutableStateOf(Math.min(7.0, Math.max(1.0, Math.round(stats.perWeek).toDouble())).toFloat()) }
        var cost by remember(goal.syncId, cat) { mutableStateOf((Math.max(10.0, Math.round(stats.avg / 10) * 10.0)).toLong().toString()) }
        val costV = cost.toDoubleOrNull() ?: 0.0
        val pace = goalPace(goal, saved, d.today)
        val first = entriesForGoal(d.expenses, goal.name).lastOrNull()?.date ?: d.today
        val sinceMonths = Math.max(1.0, daysBetween(first, d.today) / 30.4)
        // Compare against a real monthly pace only: the goal's target date, or what you actually save (at least ₹500 so far).
        val base = pace.perMonth ?: if (saved >= 500) Math.round(saved / sinceMonths).toDouble() else 0.0
        val extra = Math.round(n * costV * 52 / 12).toDouble()
        val m0 = if (base > 0) Math.ceil(left / base).toInt() else null
        val m1 = if (base + extra > 0) Math.ceil(left / (base + extra)).toInt() else null
        fun dateOf(m: Int?) = if (m == null) "—" else if (m > 240) "Many years away" else monthLabel(addMonths(d.today.take(7), m))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { cats.forEach { SChip(it, selected = it == cat) { cat = it } } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${n.toInt()} ${cat.lowercase()} purchase${if (n.toInt() == 1) "" else "s"} a week", fontSize = 13.sp, color = PolishTextPrimary)
            NumberField(cost, { cost = it }, "Each (₹)", Modifier.width(120.dp), maxDigits = 5)
        }
        Slider(value = n, onValueChange = { n = Math.round(it).toFloat() }, valueRange = 0f..7f, steps = 6, colors = SliderDefaults.colors(thumbColor = MediumPurple, activeTrackColor = MediumPurple))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(sHighest()).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                SLabel("${goal.name} ${if (base > 0) "reaches goal" else "from this alone"}")
                Text(dateOf(m1), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                Text("${sInr(extra)} a month kept", fontSize = 11.sp, color = PolishTextSecondary)
            }
            if (m0 != null && m1 != null && m0 > m1) SPill("${m0 - m1} month${if (m0 - m1 == 1) "" else "s"} sooner", EmeraldGreen)
            else if (base == 0.0) Text("Add a target date to compare", fontSize = 11.sp, color = PolishMuted, modifier = Modifier.width(110.dp))
        }
    }
}

@Composable
private fun ChallengeCard(d: SavingsData, sv: SavingsViewModel) {
    val c = d.prefs
    val wk = if (c.challengeSince.isNotBlank()) weekends(d.expenses, d.budgets, c.challengeSince, d.today) else emptyList()
    val done = wk.count { it.status == WeekendStatus.DONE }
    val kept = Math.round(dailyVariableSpend(d.expenses, d.budgets, d.today) * 2 * done)
    SPanel(color = sMid()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("No-spend weekend", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = PolishTextPrimary)
            SPill("${Math.min(done, GOAL_WEEKENDS)} of $GOAL_WEEKENDS", GoldenOrange)
        }
        SMeter(Math.min(100.0, done * 100.0 / GOAL_WEEKENDS), GoldenOrange)
        if (c.challengeSince.isBlank()) {
            Text("A whole Saturday and Sunday without spending, apart from fixed bills. Finish all $GOAL_WEEKENDS for the Steady badge.", fontSize = 12.sp, color = PolishTextSecondary)
            SButton("Start the challenge", { sv.updatePrefs { it.copy(challengeSince = d.today) } })
        } else {
            wk.takeLast(4).forEach { w ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${prettyDay(w.sat)} to ${prettyDay(w.sun)}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PolishTextPrimary)
                        Text(when (w.status) { WeekendStatus.DONE -> "No spending"; WeekendStatus.FAILED -> "Spent ${sInr(w.spent)}"; WeekendStatus.NOW -> "This weekend, in progress"; WeekendStatus.NEXT -> "Starts this Saturday" }, fontSize = 11.sp, color = PolishTextSecondary)
                    }
                    SPill(when (w.status) { WeekendStatus.DONE -> "Done"; WeekendStatus.FAILED -> "Missed"; WeekendStatus.NOW -> "Now"; WeekendStatus.NEXT -> "Next" },
                        when (w.status) { WeekendStatus.DONE -> EmeraldGreen; WeekendStatus.FAILED -> SoftRed; WeekendStatus.NOW -> GoldenOrange; WeekendStatus.NEXT -> PolishMuted })
                }
            }
            Text((if (done >= GOAL_WEEKENDS) "Steady badge earned. " else "") + if (done > 0) "${sInr(kept.toDouble())} kept so far. Finish all $GOAL_WEEKENDS for the Steady badge." else "Finish all $GOAL_WEEKENDS for the Steady badge.", fontSize = 12.sp, color = PolishTextSecondary)
            Text("Stop the challenge", color = MediumPurple, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { sv.updatePrefs { it.copy(challengeSince = "") } })
        }
    }
}
