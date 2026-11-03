package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.*
import com.example.data.model.CardInfo
import com.example.data.model.CardPayment
import com.example.data.model.ExpenseEntry
import com.example.data.model.PendingTransaction
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// ------------------------------------------------------------------ helpers

private fun inr(v: Double) = (if (v < 0) "-" else "") + "₹" + String.format(Locale("en", "IN"), "%,.0f", Math.abs(v))
private fun cardLabel(c: CardInfo) = c.name + if (c.last4.isNotBlank()) " ····${c.last4}" else ""
private fun dueText(d: Int?) = when (d) { null -> "Set a due day"; 0 -> "Due today"; 1 -> "Due tomorrow"; else -> "Due in $d days" }
private fun ordinal(n: Int) = "$n" + if (n in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
private fun changeText(cur: Double, prev: Double) =
    if (prev <= 0) null else Math.round((cur - prev) / prev * 100).let { "${if (it >= 0) "+" else ""}$it%" }
private fun prettyDate(date: String, time: String): String {
    val today = todayIso()
    val d = when (date) { today -> "Today"; addDays(today, -1) -> "Yesterday"; else -> prettyDay(date) }
    return if (time.isBlank()) d else "$d, $time"
}

private fun categoryIcon(name: String): ImageVector = name.lowercase().let {
    when {
        Regex("food|din|restaurant|cafe|swiggy|zomato").containsMatchIn(it) -> Icons.Default.Restaurant
        Regex("shop|amazon|myntra|cloth").containsMatchIn(it) -> Icons.Default.ShoppingBag
        Regex("travel|fuel|cab|flight|uber|ola|rapido|metro").containsMatchIn(it) -> Icons.Default.DirectionsCar
        Regex("bill|electric|utilit|rent|recharge").containsMatchIn(it) -> Icons.Default.Bolt
        Regex("entertain|movie|game").containsMatchIn(it) -> Icons.Default.Movie
        else -> Icons.Default.Receipt
    }
}
private fun subscriptionIcon(name: String): ImageVector = name.lowercase().let {
    when {
        Regex("netflix|hotstar|prime|youtube|disney|zee5|sony").containsMatchIn(it) -> Icons.Default.PlayCircle
        Regex("spotify|music|gaana|wynk").containsMatchIn(it) -> Icons.Default.MusicNote
        Regex("google|icloud|drive|dropbox|cloud").containsMatchIn(it) -> Icons.Default.Cloud
        else -> Icons.Default.Repeat
    }
}

private val TABS = listOf("Overview", "Insights", "Subscriptions", "Activity", "Card settings")

@Composable private fun low() = MaterialTheme.colorScheme.surfaceContainerLow
@Composable private fun mid() = MaterialTheme.colorScheme.surfaceContainer
@Composable private fun high() = MaterialTheme.colorScheme.surfaceContainerHigh
@Composable private fun highest() = MaterialTheme.colorScheme.surfaceContainerHighest
@Composable private fun hairline() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
@Composable private fun meterColor(pct: Double, warnAt: Double = 30.0, badAt: Double = 80.0) = if (pct >= badAt) SoftRed else if (pct >= warnAt) GoldenOrange else EmeraldGreen

@Composable
private fun Panel(modifier: Modifier = Modifier, color: Color = low(), outline: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(color)
            .let { if (outline != null) it.border(1.dp, outline, RoundedCornerShape(12.dp)) else it },
        content = content
    )
}

@Composable
private fun Meter(pct: Double, color: Color, height: Int = 6) {
    Box(Modifier.fillMaxWidth().height(height.dp).clip(CircleShape).background(highest())) {
        Box(Modifier.fillMaxWidth((pct / 100).toFloat().coerceIn(0.01f, 1f)).fillMaxHeight().clip(CircleShape).background(color))
    }
}

@Composable
private fun Label(text: String, color: Color = PolishMuted, bold: Boolean = true) =
    Text(text.uppercase(), fontSize = 10.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, color = color, letterSpacing = 1.sp)

@Composable
private fun SmallPill(text: String, color: Color) =
    Text(text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = color,
        modifier = Modifier.clip(CircleShape).background(color.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 2.dp))

// ------------------------------------------------------------------ screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditCardTab(viewModel: FinanceViewModel, modifier: Modifier = Modifier, snackbarHostState: SnackbarHostState? = null) {
    val cards by viewModel.allCards.collectAsStateWithLifecycle()
    val expenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val payments by viewModel.allCardPayments.collectAsStateWithLifecycle()
    val pending by viewModel.pendingTransactions.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var selectedId by remember { mutableStateOf(PRIMARY_CARD_ID) }
    var adding by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf("Overview") }
    var sheet by remember { mutableStateOf<String?>(null) } // "pay" | "reconcile"
    val card = cards.firstOrNull { it.syncId == selectedId } ?: cards.first()
    val st = remember(card, expenses, payments) { cardStats(card, expenses, payments) }
    val cardPayPending = pending.filter { it.type == "CardPayment" && it.status == PendingTransaction.STATUS_PENDING && it.amount > 0 }

    val alerts = remember(cards, expenses, payments) {
        cards.flatMap { c ->
            val x = cardStats(c, expenses, payments); val out = mutableListOf<Pair<Boolean, String>>()
            if (x.due > 0 && x.daysToDue != null && x.daysToDue <= 5) out += (x.daysToDue <= 1) to "${cardLabel(c)}: ${inr(x.due)} ${dueText(x.daysToDue).lowercase()} (${prettyDay(x.nextDue!!)})"
            if (x.budgetPct != null && x.budgetPct >= 80) out += (x.budgetPct >= 100) to "${cardLabel(c)}: ${Math.round(x.budgetPct)}% of the ${inr(c.monthlyBudget)} monthly budget used"
            if (x.util != null && x.util >= 30) out += (x.util >= 80) to "${cardLabel(c)}: ${Math.round(x.util)}% of the credit limit is used"
            out
        }
    }

    if (sheet != null) {
        ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = mid()) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
                if (sheet == "pay") PaymentSheet(card, st, viewModel) { sheet = null }
                else ReconcileSheet(card, st)
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 20.dp, bottom = 130.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(MediumPurple))
                    Label("Credit Card", PolishTextSecondary)
                }
                Row(
                    Modifier.clip(CircleShape).background(MediumPurple.copy(alpha = 0.12f)).clickable { adding = true; tab = "Card settings" }.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) { Icon(Icons.Default.Add, null, tint = MediumPurple, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Add card", color = MediumPurple, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        if (!adding) item { CardPreview(card, st) }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cards.forEach { c ->
                    val on = !adding && c.syncId == card.syncId
                    Row(
                        Modifier.clip(CircleShape).background(if (on) MediumPurple.copy(alpha = 0.15f) else mid())
                            .border(1.dp, if (on) MediumPurple.copy(alpha = 0.4f) else hairline(), CircleShape)
                            .clickable { selectedId = c.syncId; adding = false }.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(if (on) MediumPurple else PolishMuted))
                        Text(cardLabel(c), fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) MediumPurple else PolishTextSecondary)
                    }
                }
            }
        }
        if (alerts.isNotEmpty() && !adding) item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                alerts.forEach { (bad, text) ->
                    val c = if (bad) SoftRed else GoldenOrange
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.copy(alpha = 0.08f)).border(1.dp, c.copy(alpha = 0.35f), RoundedCornerShape(10.dp)).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) { Icon(Icons.Default.Warning, null, tint = c, modifier = Modifier.size(16.dp)); Text(text, fontSize = 12.sp, color = PolishTextPrimary) }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TABS.forEach { t ->
                    val on = tab == t
                    Column(Modifier.clickable { tab = t }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(t, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) PolishTextPrimary else PolishMuted, maxLines = 1)
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.height(2.dp).fillMaxWidth().clip(CircleShape).background(if (on) MediumPurple else Color.Transparent))
                    }
                }
            }
        }

        if (tab == "Card settings") item {
            CardSettings(
                key = if (adding) "new" else card.syncId, card = if (adding) null else card,
                onSave = { saved, isNew ->
                    viewModel.saveCard(saved)
                    scope.launch { snackbarHostState?.showSnackbar("Saved successfully") }
                    if (isNew) { adding = false; selectedId = saved.syncId; tab = "Overview" }
                },
                onDelete = { viewModel.deleteCard(card); selectedId = PRIMARY_CARD_ID; tab = "Overview" }
            )
        } else if (adding) {
            item { Text("Fill in the new card's details under Card settings first.", fontSize = 13.sp, color = PolishTextSecondary) }
        } else when (tab) {
            "Overview" -> overview(card, st, cardPayPending, viewModel, onPay = { sheet = "pay" }, onReconcile = { sheet = "reconcile" })
            "Insights" -> insights(card, st, expenses)
            "Subscriptions" -> subscriptions(card, expenses)
            "Activity" -> activity(card, expenses, payments, viewModel)
        }
    }
}

// ------------------------------------------------------------------ card preview

@Composable
private fun CardPreview(card: CardInfo, st: CardStats) {
    val green = EmeraldGreen; val purple = MediumPurple
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(high()).border(1.dp, hairline(), RoundedCornerShape(14.dp))
            .drawBehind {
                drawCircle(Brush.radialGradient(listOf(green.copy(alpha = 0.16f), Color.Transparent), Offset(size.width, size.height), 240f), 240f, Offset(size.width, size.height))
                drawCircle(Brush.radialGradient(listOf(purple.copy(alpha = 0.16f), Color.Transparent), Offset(0f, 0f), 240f), 240f, Offset(0f, 0f))
            }
            .padding(18.dp)
    ) {
        Column(Modifier.fillMaxWidth().height(130.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column {
                    Label("Zenith", PolishMuted)
                    Text(card.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(
                    Modifier.clip(CircleShape).background(green.copy(alpha = 0.12f)).border(1.dp, green.copy(alpha = 0.3f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) { Box(Modifier.size(6.dp).clip(CircleShape).background(green)); Text("ACTIVE", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = green, letterSpacing = 1.sp) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column {
                    Label("Available credit", PolishMuted, bold = false)
                    Text(if (st.available != null) inr(st.available) else "Set a limit", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = green)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Label("Card number", PolishMuted, bold = false)
                    Text("···· " + card.last4.ifBlank { "····" }, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, letterSpacing = 2.sp)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Overview

private fun LazyListScope.overview(
    card: CardInfo, st: CardStats, detected: List<PendingTransaction>, vm: FinanceViewModel, onPay: () -> Unit, onReconcile: () -> Unit
) {
    item {
        Panel(color = low(), outline = hairline()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (st.due > 0) SoftRed else EmeraldGreen))
                        Label("Total statement due", PolishMuted)
                    }
                    Text(card.name, fontSize = 11.sp, color = PolishMuted, maxLines = 1)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    Column {
                        Text(inr(st.due), fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = if (st.due > 0) SoftRed else EmeraldGreen)
                        Text(
                            if (st.due > 0 && st.nextDue != null) "${dueText(st.daysToDue)} (${prettyDay(st.nextDue)})" else if (st.due <= 0) "Nothing to pay" else "Set a due day in Card settings",
                            fontSize = 12.sp, color = PolishTextSecondary, fontWeight = FontWeight.Medium
                        )
                    }
                    if (st.available != null) Text("${inr(st.available)} available", fontSize = 11.sp, color = EmeraldGreen, fontWeight = FontWeight.Medium)
                }
                if (st.util != null) {
                    Meter(st.util, meterColor(st.util))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${String.format(Locale.US, "%.1f", st.util)}% of ${inr(card.creditLimit)} used", fontSize = 11.sp, color = PolishMuted)
                        st.nextStatement?.let { Text("Statement cutoff: ${prettyDay(it)}", fontSize = 11.sp, color = PolishMuted) }
                    }
                } else Text("Add a credit limit in Card settings to see how much of it you use.", fontSize = 11.sp, color = PolishMuted)
                Row(
                    Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).background(mid()).border(1.dp, hairline(), RoundedCornerShape(8.dp)).clickable(onClick = onPay).padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) { Icon(Icons.Default.EditCalendar, null, tint = PolishTextPrimary, modifier = Modifier.size(16.dp)); Text("Record paid", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary) }
            }
        }
    }

    // Bill payments found in bank SMS, waiting for a tap.
    detected.forEach { p ->
        item(key = "sms${p.id}") {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(low()).border(1.dp, EmeraldGreen.copy(alpha = 0.25f), RoundedCornerShape(12.dp)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(EmeraldGreen.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Sms, null, tint = EmeraldGreen, modifier = Modifier.size(16.dp))
                }
                Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Label("SMS detected", EmeraldGreen)
                        Text(inr(p.amount), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                    }
                    Text("${p.bank ?: "Bank"} card bill payment detected${p.accountLast4?.let { " ·$it" } ?: ""}", fontSize = 12.sp, color = PolishTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(EmeraldGreen).clickable { vm.confirmPending(p, null, null) }.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) { Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.onSecondary, modifier = Modifier.size(14.dp)); Text("Record", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSecondary) }
                Text("Dismiss", fontSize = 11.sp, color = PolishMuted, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(mid()).clickable { vm.dismissPending(p) }.padding(horizontal = 8.dp, vertical = 6.dp))
            }
        }
    }

    item {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(low()).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val dueColor = if (st.due > 0 && (st.daysToDue ?: 99) <= 5) GoldenOrange else PolishTextSecondary
            Badge(Icons.Default.Schedule, dueColor, if (st.due > 0) "${inr(st.due)} due" else "No dues", st.daysToDue?.let { if (st.due > 0) "in $it days" else "all clear" } ?: "set due day", Modifier.weight(1f))
            val bp = st.budgetPct
            Badge(Icons.Default.PieChart, if (bp != null && bp >= 80) GoldenOrange else PolishTextSecondary,
                if (bp != null) "${Math.round(bp)}% budget" else "No budget", if (bp != null) "${inr((card.monthlyBudget - st.monthSpent).coerceAtLeast(0.0))} left" else "set in settings", Modifier.weight(1f))
            val u = st.util
            Badge(Icons.Default.VerifiedUser, if (u == null) PolishTextSecondary else meterColor(u),
                if (u != null) "${String.format(Locale.US, "%.1f", u)}% limit" else "No limit", if (u == null) "set in settings" else if (u < 30) "Healthy <30%" else if (u < 80) "Watch it" else "High", Modifier.weight(1f))
        }
    }

    item {
        val change = changeText(st.monthSpent, st.prevMonthSpent)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric("Cycle spend", inr(st.periodSpent), st.periodLabel, Icons.Default.Autorenew, Modifier.weight(1f))
                Metric("Spent since Nov", inr(st.spent), "before payments", Icons.Default.Today, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric("Paid so far", inr(st.paid), "${st.paymentCount} payment(s)", Icons.Default.Verified, Modifier.weight(1f), EmeraldGreen)
                Metric("This month", inr(st.monthSpent), change?.let { "$it vs last month" } ?: "no earlier month", Icons.Default.TrendingUp, Modifier.weight(1f), GoldenOrange)
            }
        }
    }

    item {
        Panel(color = low()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val bp = st.budgetPct
                val tone = if (bp == null) PolishTextSecondary else meterColor(bp, 80.0, 100.0)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.AccountBalance, null, tint = GoldenOrange, modifier = Modifier.size(18.dp))
                        Text("Monthly budget", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = PolishTextPrimary)
                    }
                    if (bp != null) SmallPill("${Math.round(bp)}% used", tone)
                }
                if (bp != null) {
                    Meter(bp, tone)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (bp >= 100) "Over by ${inr(st.monthSpent - card.monthlyBudget)}" else "${inr(card.monthlyBudget - st.monthSpent)} left of ${inr(card.monthlyBudget)}", fontSize = 11.sp, color = tone, fontWeight = FontWeight.Medium)
                        Text("Alert at 80%", fontSize = 11.sp, color = PolishMuted)
                    }
                } else Text("Set a monthly spending budget in Card settings to get an alert at 80%.", fontSize = 12.sp, color = PolishMuted)
            }
        }
    }

    item {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(low()).border(1.dp, hairline(), RoundedCornerShape(12.dp)).clickable(onClick = onReconcile).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(MediumPurple.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) { Icon(Icons.Default.SyncAlt, null, tint = MediumPurple, modifier = Modifier.size(18.dp)) }
            Column(Modifier.weight(1f)) {
                Text("Reconcile bank app", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = PolishTextPrimary)
                Text("Compare with your bank's \"limit used\"", fontSize = 11.sp, color = PolishMuted)
            }
            Text("Reconcile", color = MediumPurple, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Default.ChevronRight, null, tint = MediumPurple, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun Badge(icon: ImageVector, color: Color, title: String, sub: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(mid().copy(alpha = 0.6f)).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
        Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
        Text(sub, fontSize = 10.sp, color = PolishMuted, maxLines = 1)
    }
}

@Composable
private fun Metric(label: String, value: String, sub: String, icon: ImageVector, modifier: Modifier = Modifier, tone: Color = PolishTextPrimary) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(low()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 11.sp, color = if (tone == PolishTextPrimary) PolishMuted else tone, fontWeight = FontWeight.Medium, maxLines = 1)
            Icon(icon, null, tint = if (tone == PolishTextPrimary) PolishMuted else tone, modifier = Modifier.size(14.dp))
        }
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = tone)
        Text(sub, fontSize = 10.sp, color = PolishMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ------------------------------------------------------------------ bottom sheets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaymentSheet(card: CardInfo, st: CardStats, vm: FinanceViewModel, onDone: () -> Unit) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var amountInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var dateInput by remember { mutableStateOf(today) }
    var showDatePicker by remember { mutableStateOf(false) }
    val amount = amountInput.toDoubleOrNull() ?: 0.0

    if (showDatePicker) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = it }
                        dateInput = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(cal.time)
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Paid your card bill? Enter the amount here", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = PolishTextPrimary)
        Text("This lowers the due on ${cardLabel(card)} and your Bank balance. To add something you bought with the card, use the expense tab and pick this card.", fontSize = 12.sp, color = PolishTextSecondary)
        OutlinedTextField(
            value = amountInput, onValueChange = { amountInput = it },
            label = { Text("Amount you paid to the card (₹)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(10.dp)
        )
        OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) { Text("Date paid: $dateInput") }
        OutlinedTextField(value = noteInput, onValueChange = { noteInput = it }, label = { Text("Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = amount > 0, shape = RoundedCornerShape(10.dp), onClick = {
                vm.addCardPayment(dateInput, amount, noteInput.trim(), card.source)
                onDone()
            }) { Text("Submit bill payment") }
            if (st.due > 0) TextButton(onClick = { amountInput = Math.round(st.due).toString() }) { Text("Pay full due (${inr(st.due)})") }
        }
    }
}

@Composable
private fun ReconcileSheet(card: CardInfo, st: CardStats) {
    var bank by remember { mutableStateOf("") }
    val diff = bank.toDoubleOrNull()?.let { it - st.due }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Reconcile bank app", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = PolishTextPrimary)
        Text("Type the \"limit used\" your bank app shows for ${cardLabel(card)}. Zenith compares it with its own due of ${inr(st.due)}.", fontSize = 12.sp, color = PolishTextSecondary)
        OutlinedTextField(value = bank, onValueChange = { bank = it }, label = { Text("Bank limit used (₹)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(10.dp))
        if (diff != null) {
            if (Math.abs(diff) < 0.5) Text("Verified · matches", color = EmeraldGreen, fontWeight = FontWeight.Bold)
            else {
                Text("${inr(Math.abs(diff))} ${if (diff > 0) "more" else "less"} in the bank", color = GoldenOrange, fontWeight = FontWeight.Bold)
                Text(
                    if (diff > 0) "The bank shows more than Zenith: look for card purchases you have not logged, fees, GST or interest, or an older balance from before 1 Nov."
                    else "Zenith shows more than the bank: look for a bill payment the bank has not posted yet, a refund, or a purchase logged against the wrong card.",
                    fontSize = 12.sp, color = PolishTextSecondary
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Insights

private fun LazyListScope.insights(card: CardInfo, st: CardStats, expenses: List<ExpenseEntry>) {
    item {
        val today = todayIso()
        val cats = categoryBreakdown(expenses, card.source, st.periodStart, today)
        val total = cats.sumOf { it.second }
        val primaryContainer = MaterialTheme.colorScheme.primaryContainer
        val palette = listOf(MediumPurple, primaryContainer, GoldenOrange, EmeraldGreen, PolishMuted)
        Panel(color = mid()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column {
                        Text("Total spend", fontSize = 12.sp, color = PolishTextSecondary)
                        Text(inr(total), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = PolishTextPrimary)
                    }
                    Row(Modifier.clip(CircleShape).background(high()).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.CalendarToday, null, tint = EmeraldGreen, modifier = Modifier.size(13.dp)); Text(st.periodLabel, fontSize = 11.sp, color = PolishTextPrimary)
                    }
                }
                if (cats.isEmpty()) Text("No card spends in this period.", fontSize = 13.sp, color = PolishMuted)
                else {
                    Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(highest()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        cats.forEachIndexed { i, (_, v) -> if (v > 0) Box(Modifier.weight((v / total).toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(palette[i.coerceAtMost(4)])) }
                    }
                    cats.forEachIndexed { i, (name, value) ->
                        val c = palette[i.coerceAtMost(4)]
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                                    Text(name, fontSize = 13.sp, color = PolishTextPrimary)
                                    Text("${Math.round(value / total * 100)}%", fontSize = 11.sp, color = PolishMuted)
                                }
                                Text(inr(value), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                            }
                            Meter(value / total * 100, c)
                        }
                    }
                }
            }
        }
    }
    item {
        val today = todayIso()
        val day = today.takeLast(2).toInt()
        val change = changeText(st.monthSpent, st.prevMonthSpent)
        Panel(color = mid()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Monthly summary", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = PolishTextPrimary)
                    SmallPill("1 – $day ${SimpleDateFormat("MMM", Locale.ENGLISH).format(Date())}", PolishMuted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(high().copy(alpha = 0.6f)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("This month", fontSize = 11.sp, color = PolishTextSecondary)
                        Text(inr(st.monthSpent), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                        if (change != null) Text("$change vs last month", fontSize = 11.sp, color = if (change.startsWith("+")) SoftRed else EmeraldGreen)
                    }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(high().copy(alpha = 0.6f)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Last month", fontSize = 11.sp, color = PolishTextSecondary)
                        Text(inr(st.prevMonthSpent), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                        Text("full month", fontSize = 11.sp, color = PolishMuted)
                    }
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(high().copy(alpha = 0.6f)).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(EmeraldGreen.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { Icon(Icons.Default.QueryStats, null, tint = EmeraldGreen, modifier = Modifier.size(18.dp)) }
                    Column(Modifier.weight(1f)) { Text("Average spend", fontSize = 11.sp, color = PolishTextSecondary); Text("Daily burn rate", fontSize = 11.sp, color = PolishMuted) }
                    Text(inr(st.monthSpent / day.coerceAtLeast(1)), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                    Text("/ day", fontSize = 11.sp, color = PolishMuted)
                }
            }
        }
    }
    item {
        val rows = expenses.filter { it.source == card.source && it.date.startsWith(st.monthKey) }.sortedByDescending { it.amount }.take(3)
        Panel(color = mid()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Biggest purchases", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = PolishTextPrimary)
                if (rows.isEmpty()) Text("No purchases yet this month.", fontSize = 13.sp, color = PolishMuted)
                rows.forEach { e ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(MediumPurple.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { Icon(categoryIcon(e.category + " " + e.description), null, tint = MediumPurple, modifier = Modifier.size(20.dp)) }
                        Column(Modifier.weight(1f)) {
                            Text(e.description.ifBlank { e.category }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(prettyDay(e.date), fontSize = 11.sp, color = PolishMuted)
                                Text(e.category, fontSize = 10.sp, color = PolishTextSecondary, modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(highest()).padding(horizontal = 6.dp, vertical = 1.dp))
                            }
                        }
                        Text(inr(e.amount), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Subscriptions

private fun LazyListScope.subscriptions(card: CardInfo, expenses: List<ExpenseEntry>) {
    val subs = findSubscriptions(expenses, card.source)
    val today = todayIso()
    val upcoming = subs.filter { it.next >= today }.minByOrNull { it.next }
    if (upcoming != null) item {
        val n = daysBetween(today, upcoming.next)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MediumPurple.copy(alpha = 0.10f)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.EventRepeat, null, tint = MediumPurple, modifier = Modifier.size(18.dp))
            Text("Next: ${upcoming.name} ${if (n == 0) "today" else "in $n days"}", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = PolishTextPrimary, modifier = Modifier.weight(1f))
            Text(prettyDay(upcoming.next), fontSize = 11.sp, color = PolishMuted)
        }
    }
    item {
        Panel(color = mid()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text("Repeating charges", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = PolishTextPrimary)
                        Text("Smart pattern auto-detection", fontSize = 11.sp, color = PolishMuted)
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(inr(subs.sumOf { it.amount }), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = PolishTextPrimary)
                        Text(" / mo", fontSize = 11.sp, color = PolishMuted)
                    }
                }
                if (subs.isEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Repeat, null, tint = PolishMuted, modifier = Modifier.size(28.dp))
                        Text("No repeating charges found yet", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                        Text("Write the merchant in the note when you log a card spend (for example \"Netflix\") and it will show up here from the second month.", fontSize = 12.sp, color = PolishMuted)
                    }
                }
                subs.forEach { x ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(EmeraldGreen.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) { Icon(subscriptionIcon(x.name), null, tint = EmeraldGreen, modifier = Modifier.size(20.dp)) }
                        Column(Modifier.weight(1f)) {
                            Text(x.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Seen in ${x.times} months · last ${prettyDay(x.last)} · next ~${prettyDay(x.next)}", fontSize = 11.sp, color = PolishMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Row(verticalAlignment = Alignment.Bottom) { Text(inr(x.amount), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary); Text(" / mo", fontSize = 10.sp, color = PolishMuted) }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Activity

private data class CardEntry(val key: String, val isPayment: Boolean, val date: String, val time: String, val label: String, val amount: Double, val paymentId: Int?, val fromSms: Boolean)

private fun LazyListScope.activity(card: CardInfo, expenses: List<ExpenseEntry>, payments: List<CardPayment>, vm: FinanceViewModel) {
    val entries = (expenses.filter { it.source == card.source && it.date >= CARD_DUE_FROM }
        .map { CardEntry("e${it.id}", false, it.date, it.time, it.category + if (it.description.isNotBlank()) " · ${it.description}" else "", it.amount, null, false) } +
        payments.filter { it.source == card.source }.map { CardEntry("p${it.id}", true, it.date, it.time, it.note, it.amount, it.id, it.note.contains("SMS", true)) })
        .sortedByDescending { it.date + " " + it.time }
    item {
        var filter by remember { mutableStateOf("All") }
        var query by remember { mutableStateOf("") }
        val shown = entries.filter { (filter == "All" || (filter == "Payments") == it.isPayment) && (query.isBlank() || it.label.contains(query, true)) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                placeholder = { Text("Search card activity") }, leadingIcon = { Icon(Icons.Default.Search, null) }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Spends", "Payments").forEach { f ->
                        val on = filter == f
                        Text(f, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (on) MediumPurple else PolishTextSecondary,
                            modifier = Modifier.clip(CircleShape).background(if (on) MediumPurple.copy(alpha = 0.15f) else mid()).clickable { filter = f }.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
                Text("${shown.size} records", fontSize = 11.sp, color = PolishMuted)
            }
            if (shown.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.ReceiptLong, null, tint = PolishMuted, modifier = Modifier.size(28.dp))
                    Text("No transactions found", fontSize = 13.sp, color = PolishMuted)
                }
            }
            shown.forEach { e ->
                val tone = if (e.isPayment) EmeraldGreen else SoftRed
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(low()).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(tone.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        Icon(if (e.isPayment) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward, null, tint = tone, modifier = Modifier.size(18.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(e.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(prettyDate(e.date, e.time), fontSize = 11.sp, color = PolishMuted)
                            if (e.fromSms) Icon(Icons.Default.Sms, "From SMS", tint = EmeraldGreen, modifier = Modifier.size(12.dp))
                        }
                    }
                    Text((if (e.isPayment) "+" else "−") + inr(e.amount), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = tone)
                    if (e.isPayment) Icon(
                        Icons.Default.Delete, "Delete payment", tint = SoftRed,
                        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(SoftRed.copy(alpha = 0.10f)).clickable { payments.find { it.id == e.paymentId }?.let(vm::deleteCardPayment) }.padding(7.dp)
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Card settings

@Composable
private fun CardSettings(key: String, card: CardInfo?, onSave: (CardInfo, Boolean) -> Unit, onDelete: () -> Unit) {
    var name by remember(key) { mutableStateOf(card?.name ?: "") }
    var last4 by remember(key) { mutableStateOf(card?.last4 ?: "") }
    var limit by remember(key) { mutableStateOf(card?.creditLimit?.takeIf { it > 0 }?.let { Math.round(it).toString() } ?: "") }
    var stmt by remember(key) { mutableStateOf(card?.statementDay?.takeIf { it > 0 }?.toString() ?: "") }
    var due by remember(key) { mutableStateOf(card?.dueDay?.takeIf { it > 0 }?.toString() ?: "") }
    var budget by remember(key) { mutableStateOf(card?.monthlyBudget?.takeIf { it > 0 }?.let { Math.round(it).toString() } ?: "") }
    fun day(v: String) = v.toIntOrNull()?.takeIf { it in 1..31 } ?: 0
    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
    val dec = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    val shape = RoundedCornerShape(10.dp)
    val s = day(stmt); val d = day(due)
    val grace = if (s > 0 && d > 0) (if (d >= s) d - s else d + 30 - s) else null

    Panel(color = mid()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(EmeraldGreen))
                Text(if (card != null) "Parameters & limits" else "Add a new card", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = PolishTextPrimary)
            }
            OutlinedTextField(name, { name = it }, label = { Text("Card name") }, leadingIcon = { Icon(Icons.Default.CreditCard, null) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = shape)
            OutlinedTextField(last4, { last4 = it.filter(Char::isDigit).takeLast(4) }, label = { Text("Last 4 digits") }, supportingText = { Text("Used to match bank SMS") },
                leadingIcon = { Icon(Icons.Default.Pin, null) }, trailingIcon = { Icon(Icons.Default.Sms, null, tint = EmeraldGreen) }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = num, shape = shape)
            OutlinedTextField(limit, { limit = it }, label = { Text("Credit limit (₹)") }, leadingIcon = { Icon(Icons.Default.AccountBalance, null) }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = dec, shape = shape)
            OutlinedTextField(budget, { budget = it }, label = { Text("Monthly spending budget (₹)") }, supportingText = { Text("Alert at 80%") },
                leadingIcon = { Icon(Icons.Default.NotificationsActive, null) }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = dec, shape = shape)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(stmt, { stmt = it }, label = { Text("Statement day") }, supportingText = { Text(if (s > 0) "${ordinal(s)} · monthly cycle" else "1–31") },
                    leadingIcon = { Icon(Icons.Default.Event, null) }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = num, shape = shape)
                OutlinedTextField(due, { due = it }, label = { Text("Due day") }, supportingText = { Text(if (d > 0) "${ordinal(d)}${grace?.let { " · grace $it days" } ?: ""}" else "1–31") },
                    leadingIcon = { Icon(Icons.Default.EventRepeat, null) }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = num, shape = shape)
            }
            Button(
                enabled = name.isNotBlank(), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                onClick = {
                    onSave(
                        (card ?: CardInfo(name = name, source = cardSourceFor(name))).copy(
                            name = name.trim(), last4 = last4, creditLimit = limit.toDoubleOrNull() ?: 0.0,
                            statementDay = day(stmt), dueDay = day(due), monthlyBudget = budget.toDoubleOrNull() ?: 0.0
                        ),
                        card == null
                    )
                }
            ) { Icon(Icons.Default.Save, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(if (card != null) "Save changes" else "Add card", fontWeight = FontWeight.SemiBold) }
            if (card != null && card.source != "Credit Card") {
                OutlinedButton(
                    onClick = onDelete, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftRed), border = BorderStroke(1.dp, SoftRed.copy(alpha = 0.4f))
                ) { Icon(Icons.Default.DeleteOutline, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Remove card") }
            }
            if (card != null) Text("Expenses logged to \"${card.source}\" stay in your ledger even if you remove the card.", fontSize = 11.sp, color = PolishMuted)
        }
    }
}
