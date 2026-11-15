package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.*
import com.example.data.model.ExpenseEntry
import com.example.data.model.InvHolding
import com.example.data.model.InvSip
import com.example.data.model.InvTxn
import com.example.ui.theme.*
import com.example.viewmodel.InvestViewModel
import kotlinx.coroutines.launch

/** What the Record a purchase sheet opens with: a holding to pre-pick, or an existing Investment expense to tie it to. */
internal data class PurchaseReq(val holding: InvHolding? = null, val expense: ExpenseEntry? = null)
/** What the SIP sheet opens with: an existing SIP to edit, or a holding to start one for. */
internal data class SipReq(val sip: InvSip? = null, val holding: InvHolding? = null)

internal val InvBlue = Color(0xFF3987E5)
@Composable internal fun kindColor(kind: String) = if (kind == "mf") MediumPurple else InvBlue
internal fun kindLabel(kind: String) = if (kind == "mf") "Mutual fund" else "Stock"
internal fun unitWord(kind: String, n: Double = 2.0) = if (kind == "mf") "units" else if (n == 1.0) "share" else "shares"

/**
 * Investments section. Bottom bar: Portfolio (tab 30), SIPs (31), Activity (32). A holding opens from the list, with a Back
 * button. The app only tracks what is recorded here; nothing is bought or sold from it.
 */
@Composable
fun InvestTab(iv: InvestViewModel, tab: Int, onTab: (Int) -> Unit, modifier: Modifier = Modifier, snackbarHostState: SnackbarHostState? = null) {
    val pf by iv.portfolio.collectAsStateWithLifecycle()
    val txns by iv.txns.collectAsStateWithLifecycle()
    val sips by iv.sips.collectAsStateWithLifecycle()
    val unmatched by iv.unmatched.collectAsStateWithLifecycle()
    val refreshing by iv.refreshing.collectAsStateWithLifecycle()
    val offline by iv.offline.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val today = todayIso()

    var open by remember { mutableStateOf<String?>(null) }
    var purchase by remember { mutableStateOf<PurchaseReq?>(null) }
    var sale by remember { mutableStateOf<InvHolding?>(null) }
    var saleOpen by remember { mutableStateOf(false) }
    var sipForm by remember { mutableStateOf<SipReq?>(null) }
    var matching by remember { mutableStateOf(false) }
    fun toast(m: String) { scope.launch { snackbarHostState?.showSnackbar(m) } }

    LaunchedEffect(tab) { open = null }
    LaunchedEffect(Unit) { iv.refresh() }
    BackHandler(enabled = open != null) { open = null }

    purchase?.let { RecordPurchaseSheet(iv, pf, sips, it) { purchase = null } }
    if (saleOpen) RecordSaleSheet(iv, pf, sale) { saleOpen = false; sale = null }
    sipForm?.let { SipFormSheet(iv, pf, sips, it) { sipForm = null } }
    if (matching) MatchSheet(unmatched, onMatch = { matching = false; purchase = PurchaseReq(expense = it) }, onIgnore = { iv.ignoreExpense(it) }) { matching = false }

    val statuses = sips.map { sipStatus(it, txns, today) }
    val hs = pf.items.firstOrNull { it.h.syncId == open }
    when {
        hs != null -> HoldingScreen(iv, hs, statuses.firstOrNull { it.sip.holdingId == hs.h.syncId }, today, modifier,
            onBack = { open = null }, onPurchase = { purchase = PurchaseReq(holding = hs.h) }, onSale = { sale = hs.h; saleOpen = true },
            onSip = { sipForm = SipReq(sip = it, holding = hs.h) }, onDeleted = { open = null; toast("Holding removed") })
        tab == 31 -> SipsScreen(iv, pf, statuses, today, modifier, onNew = { sipForm = SipReq() }, onEdit = { sipForm = SipReq(sip = it) }, toast = ::toast)
        tab == 32 -> ActivityScreen(pf, txns, sips, modifier, onOpen = { open = it })
        else -> PortfolioScreen(pf, txns, statuses, unmatched, refreshing, offline, today, modifier,
            onRefresh = { iv.refresh() }, onPurchase = { purchase = PurchaseReq() }, onSale = { sale = null; saleOpen = true },
            onMatch = { matching = true }, onOpen = { open = it }, onSips = { onTab(31) })
    }
}

// ------------------------------------------------------------------ 1. Portfolio

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PortfolioScreen(
    pf: Portfolio, txns: List<InvTxn>, statuses: List<SipStatus>, unmatched: List<ExpenseEntry>, refreshing: Boolean, offline: Boolean, today: String,
    modifier: Modifier, onRefresh: () -> Unit, onPurchase: () -> Unit, onSale: () -> Unit, onMatch: () -> Unit, onOpen: (String) -> Unit, onSips: () -> Unit
) {
    var filter by remember { mutableStateOf("all") }
    val held = pf.items.filter { it.units > 0 || it.txns.isEmpty() }
    val shown = held.filter { filter == "all" || it.h.kind == filter }
    val priceDay = pf.items.map { it.h.priceDate }.filter { it.isNotBlank() }.maxOrNull()
    val yearly = xirrOf(txns, pf.value, today)
    val series = investedSeries(txns)
    val movers = held.filter { it.h.prevPrice > 0 && it.h.price > 0 && it.units > 0 }
    val nextSip = statuses.filter { it.sip.active }.minByOrNull { nextSipDate(it, today) }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(top = 16.dp, bottom = 130.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SLabel("Investments · ${monthLabel(today.take(7))}")
                Row(Modifier.clip(CircleShape).clickable(onClick = onRefresh), verticalAlignment = Alignment.CenterVertically) {
                    SPill(
                        when { refreshing -> "Updating prices…"; offline -> "Prices not reached · retry"; priceDay != null -> "Prices ${prettyDay(priceDay)} · refresh"; else -> "Refresh" },
                        if (offline && !refreshing) GoldenOrange else EmeraldGreen
                    )
                }
            }
        }
        if (pf.items.isEmpty()) {
            item { EmptyInvest(onPurchase) }
            if (unmatched.isNotEmpty()) item { MatchStrip(unmatched, onMatch) }
        } else {
            // ---- Hero
            item {
                val shape = RoundedCornerShape(26.dp)
                val glow = MediumPurple
                val up = pf.gain >= 0
                Box(Modifier.fillMaxWidth().clip(shape)
                    .background(Brush.linearGradient(listOf(HeroTop, HeroMid, HeroBottom)))
                    .border(1.dp, Brush.linearGradient(listOf(Color(0xFFC4A0FF).copy(alpha = 0.6f), Color(0xFF6366F1).copy(alpha = 0.15f), EmeraldGreen.copy(alpha = 0.35f))), shape)
                    .drawBehind { drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.5f), Color.Transparent), center = Offset(size.width - 30.dp.toPx(), 10.dp.toPx()), radius = 130.dp.toPx()), radius = 130.dp.toPx(), center = Offset(size.width - 30.dp.toPx(), 10.dp.toPx())) }
                    .padding(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SLabel("Current value", Color(0xFFD9C2FF))
                            SPill("${held.size} holding${if (held.size == 1) "" else "s"}", Color(0xFFD9C2FF))
                        }
                        Text(sInr(pf.value), fontSize = 40.sp, fontWeight = FontWeight.SemiBold, color = Color.White, letterSpacing = (-1).sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${if (up) "▲" else "▼"} ${sInr(Math.abs(pf.gain))} · ${pct1(pf.gainPct)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                color = if (up) Color(0xFF6EE7B7) else Color(0xFFFFB4AB),
                                modifier = Modifier.clip(CircleShape).background((if (up) EmeraldGreen else SoftRed).copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 3.dp))
                            Text("overall", fontSize = 12.sp, color = HeroText)
                            Spacer(Modifier.weight(1f))
                            if (movers.isNotEmpty()) Text("Today ${signedInr(pf.dayChange)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = HeroText)
                        }
                        if (series.size >= 2) {
                            Sparkline(series, Modifier.fillMaxWidth().padding(top = 6.dp).height(60.dp))
                            Text("Money you have put in, over time", fontSize = 10.sp, color = HeroText.copy(alpha = 0.7f))
                        }
                        if (pf.mfValue > 0 && pf.stockValue > 0) {
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(Modifier.weight((pf.mfValue / pf.value).toFloat().coerceAtLeast(0.02f)).fillMaxHeight().clip(CircleShape).background(Color(0xFFC0C1FF)))
                                Box(Modifier.weight((pf.stockValue / pf.value).toFloat().coerceAtLeast(0.02f)).fillMaxHeight().clip(CircleShape).background(Color(0xFF4EDEA3)))
                            }
                            Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                LegendDot(Color(0xFFC0C1FF), "Mutual funds ${Math.round(pf.mfValue / pf.value * 100)}%")
                                LegendDot(Color(0xFF4EDEA3), "Stocks ${Math.round(pf.stockValue / pf.value * 100)}%")
                            }
                        }
                    }
                }
            }
            // ---- Invested and yearly return
            item {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Invested", sInr(pf.invested), "across ${held.size} holding${if (held.size == 1) "" else "s"}", PolishTextPrimary, Modifier.weight(1f).fillMaxHeight())
                    StatTile("Yearly return", yearly?.let { (if (it < 0) "−" else "") + pct1(it) } ?: "—", if (yearly != null) "annualised (XIRR)" else "needs a month of history",
                        if (yearly == null) PolishTextPrimary else if (yearly >= 0) EmeraldGreen else SoftRed, Modifier.weight(1f).fillMaxHeight())
                }
            }
            // ---- Today's movers
            if (movers.size >= 2) {
                val top = movers.maxBy { it.dayPct }; val low = movers.minBy { it.dayPct }
                item { SLabel("Today's movers") }
                item {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MoverTile(if (top.dayPct >= 0) "Top gainer" else "Smallest fall", top, Modifier.weight(1f).fillMaxHeight()) { onOpen(top.h.syncId) }
                        MoverTile(if (low.dayPct < 0) "Top loser" else "Smallest rise", low, Modifier.weight(1f).fillMaxHeight()) { onOpen(low.h.syncId) }
                    }
                }
            }
            // ---- Next SIP / record
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(MediumPurple.copy(alpha = 0.14f), MediumPurple.copy(alpha = 0.04f))))
                    .border(1.dp, MediumPurple.copy(alpha = 0.32f), RoundedCornerShape(22.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            if (nextSip != null) {
                                SLabel("Next SIP · ${prettyDay(nextSipDate(nextSip, today))}", MediumPurple)
                                Text(sInr(nextSip.sip.amount), fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                            } else {
                                SLabel("Bought something?", MediumPurple)
                                Text("Record it here", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                            }
                        }
                        Button(onClick = onPurchase, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = MediumPurple, contentColor = MaterialTheme.colorScheme.onPrimary),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)) {
                            Icon(Icons.Default.Add, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Add", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                    if (nextSip != null) {
                        val days = daysBetween(today, nextSipDate(nextSip, today))
                        val name = pf.items.firstOrNull { it.h.syncId == nextSip.sip.holdingId }?.h?.name ?: "SIP"
                        Text("$name, ${if (days <= 0) "today" else if (days == 1) "tomorrow" else "in $days days"}. ${statuses.count { it.sip.active }} SIP${if (statuses.count { it.sip.active } == 1) "" else "s"}, ${sInr(statuses.filter { it.sip.active }.sumOf { it.sip.amount })} a month.",
                            fontSize = 12.sp, color = PolishTextSecondary, modifier = Modifier.clickable(onClick = onSips))
                    } else Text("Add a purchase you made in your broker or fund app. Tick \"Repeat every month\" to track it as a SIP.", fontSize = 12.sp, color = PolishTextSecondary)
                }
            }
            // ---- Investment expenses waiting for a holding
            if (unmatched.isNotEmpty()) item { MatchStrip(unmatched, onMatch) }
            // ---- Holdings
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SLabel("Holdings"); Text("${shown.size} shown", fontSize = 11.sp, color = PolishTextSecondary)
                }
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SChip("All", filter == "all") { filter = "all" }
                    SChip("Mutual funds", filter == "mf") { filter = "mf" }
                    SChip("Stocks", filter == "stock") { filter = "stock" }
                }
            }
            if (shown.isEmpty()) item { Text(if (filter == "mf") "No mutual funds yet." else if (filter == "stock") "No stocks yet." else "Nothing held right now.", fontSize = 13.sp, color = PolishTextSecondary) }
            else item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(sLow()).border(1.dp, sHairline(), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp)) {
                    shown.forEachIndexed { i, s ->
                        HoldingRow(s) { onOpen(s.h.syncId) }
                        if (i < shown.lastIndex) HorizontalDivider(color = sHairline())
                    }
                }
            }
            if (pf.items.any { it.units > 0 }) item {
                Text("Sold something elsewhere? Record the sale", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MediumPurple,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onSale).padding(vertical = 8.dp))
            }
        }
    }
}

/** "N expenses to match": Investment expenses that are not tied to a holding yet. */
@Composable
private fun MatchStrip(unmatched: List<ExpenseEntry>, onMatch: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(sMid()).border(1.dp, sHairline(), RoundedCornerShape(20.dp)).clickable(onClick = onMatch).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SIconBox(Icons.Default.Link, GoldenOrange, 40.dp)
        Column(Modifier.weight(1f)) {
            Text("${unmatched.size} expense${if (unmatched.size == 1) "" else "s"} to match", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = PolishTextPrimary)
            Text("${sInr(unmatched.sumOf { it.amount })} logged as Investment, no holding yet", fontSize = 12.sp, color = PolishTextSecondary)
        }
        Icon(Icons.Default.ChevronRight, null, tint = PolishMuted)
    }
}

@Composable
private fun EmptyInvest(onPurchase: () -> Unit) {
    SPanel(color = sMid(), outline = sHairline()) {
        SIconBox(Icons.Default.ShowChart, EmeraldGreen, 44.dp)
        Text("Track your mutual funds and stocks", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = PolishTextPrimary)
        Text("Record what you have bought and the app keeps its value, profit or loss and SIPs up to date with live prices. Nothing is bought or sold from here.", fontSize = 13.sp, color = PolishTextSecondary)
        SButton("Record your first purchase", onPurchase, Modifier.fillMaxWidth())
    }
}

@Composable
private fun LegendDot(color: Color, text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color)); Text(text, fontSize = 11.sp, color = HeroText, maxLines = 1)
}

@Composable
internal fun StatTile(label: String, value: String, sub: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(sLow()).border(1.dp, sHairline(), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SLabel(label)
        Text(value, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = valueColor, maxLines = 1)
        Text(sub, fontSize = 11.sp, color = PolishTextSecondary)
    }
}

@Composable
private fun MoverTile(label: String, s: HoldingStats, modifier: Modifier, onClick: () -> Unit) {
    val up = s.dayChange >= 0
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(sLow()).border(1.dp, sHairline(), RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, fontSize = 11.sp, color = PolishTextSecondary)
        Text(s.h.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 2)
        Text("${signedInr(s.dayChange)} · ${pct1(s.dayPct)}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (up) EmeraldGreen else SoftRed)
    }
}

@Composable
private fun HoldingRow(s: HoldingStats, onClick: () -> Unit) {
    val up = s.gain >= 0
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LetterTile(s.h.name, kindColor(s.h.kind))
        Column(Modifier.weight(1f)) {
            Text(s.h.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 2)
            Text(if (s.units > 0) "${fmtUnits(s.units)} ${unitWord(s.h.kind, s.units)} · avg ${fmtPrice(s.avg)}" else "Nothing held", fontSize = 11.sp, color = PolishTextSecondary)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(sInr(s.value), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
            if (s.h.price <= 0 && s.units > 0) Text("no live price", fontSize = 11.sp, color = PolishMuted)
            else Text("${signedInr(s.gain)} · ${pct1(s.gainPct)}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (up) EmeraldGreen else SoftRed)
        }
    }
}

// ------------------------------------------------------------------ 2. SIPs

@Composable
private fun SipsScreen(iv: InvestViewModel, pf: Portfolio, statuses: List<SipStatus>, today: String, modifier: Modifier, onNew: () -> Unit, onEdit: (InvSip) -> Unit, toast: (String) -> Unit) {
    val names = pf.items.associate { it.h.syncId to it.h }
    val active = statuses.filter { it.sip.active }
    val total = active.filter { it.state != SipState.SKIPPED }.sumOf { it.sip.amount }
    val paid = statuses.filter { it.state == SipState.RECORDED }.sumOf { it.txn?.amount ?: 0.0 }
    val missed = statuses.filter { it.state == SipState.NOT_SEEN }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(top = 16.dp, bottom = 130.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SLabel("SIPs · ${monthLabel(today.take(7))}")
                SPill("${active.size} active", MediumPurple)
            }
        }
        if (statuses.isEmpty()) item {
            SPanel(color = sMid(), outline = sHairline()) {
                SIconBox(Icons.Default.Autorenew, MediumPurple, 44.dp)
                Text("No SIPs yet", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = PolishTextPrimary)
                Text("Add the SIPs you already run. Each month the app matches the bank debit to the SIP and records the instalment, and tells you if one was not seen.", fontSize = 13.sp, color = PolishTextSecondary)
                SButton("Add a SIP", onNew, Modifier.fillMaxWidth())
            }
        } else {
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(MediumPurple.copy(alpha = 0.14f), MediumPurple.copy(alpha = 0.04f))))
                    .border(1.dp, MediumPurple.copy(alpha = 0.32f), RoundedCornerShape(22.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column { SLabel("This month", MediumPurple); Text(sInr(total), fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary) }
                        Column(horizontalAlignment = Alignment.End) { Text("${sInr(paid)} paid", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary); Text("so far", fontSize = 11.sp, color = PolishTextSecondary) }
                    }
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(MediumPurple.copy(alpha = 0.18f))) {
                        if (total > 0 && paid > 0) Box(Modifier.fillMaxWidth((paid / total).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(MediumPurple))
                    }
                    val parts = listOf(
                        statuses.count { it.state == SipState.RECORDED } to "recorded", statuses.count { it.state == SipState.DUE_TODAY } to "due today",
                        statuses.count { it.state == SipState.WAITING } to "waiting for the debit", statuses.count { it.state == SipState.NOT_SEEN } to "not seen",
                        statuses.count { it.state == SipState.UPCOMING } to "still to come", statuses.count { it.state == SipState.SKIPPED } to "skipped"
                    ).filter { it.first > 0 }.joinToString(" · ") { "${it.first} ${it.second}" }
                    if (parts.isNotBlank()) Text(parts, fontSize = 12.sp, color = PolishTextSecondary)
                }
            }
            items(missed, key = { "miss" + it.sip.syncId }) { st ->
                val shape = RoundedCornerShape(16.dp)
                Column(Modifier.fillMaxWidth().clip(shape).background(SoftRed.copy(alpha = 0.08f)).border(1.dp, SoftRed.copy(alpha = 0.34f), shape).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SIconBox(Icons.Default.Autorenew, SoftRed)
                        Column(Modifier.weight(1f)) {
                            Text("${names[st.sip.holdingId]?.name ?: "SIP"} not seen", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = PolishTextPrimary)
                            Text("${sInr(st.sip.amount)} was due on ${prettyDay(st.due)}. No bank debit found in ${st.daysLate} days.", fontSize = 12.sp, color = PolishTextSecondary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SButton("Skip this month", { iv.skipSip(st.sip); toast("Skipped for ${monthLabel(today.take(7))}") }, Modifier.weight(1f), primary = false)
                        SButton("I paid it", { iv.sipPaid(st.sip, st.due); toast("Instalment recorded") }, Modifier.weight(1f))
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SLabel("Your SIPs"); Text("tap one to change it", fontSize = 11.sp, color = PolishTextSecondary)
                }
            }
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(sLow()).border(1.dp, sHairline(), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp)) {
                    statuses.forEachIndexed { i, st ->
                        val h = names[st.sip.holdingId]
                        Row(Modifier.fillMaxWidth().clickable { onEdit(st.sip) }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LetterTile(h?.name ?: "?", kindColor(h?.kind ?: "mf"))
                            Column(Modifier.weight(1f)) {
                                Text(h?.name ?: "Removed holding", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 2)
                                Text("${sInr(st.sip.amount)} · every ${invOrdinal(st.sip.day)}", fontSize = 11.sp, color = PolishTextSecondary)
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                when (st.state) {
                                    SipState.RECORDED -> { SPill("Recorded ${prettyDay(st.txn?.date ?: st.due)}", EmeraldGreen); Text(if (st.txn?.linkId.isNullOrBlank()) "by you" else "matched to the debit", fontSize = 11.sp, color = PolishTextSecondary) }
                                    SipState.DUE_TODAY -> { SPill("Due today", GoldenOrange); Text("waiting for the debit", fontSize = 11.sp, color = PolishTextSecondary) }
                                    SipState.WAITING -> { SPill("Waiting", GoldenOrange); Text("due ${prettyDay(st.due)}", fontSize = 11.sp, color = PolishTextSecondary) }
                                    SipState.NOT_SEEN -> { SPill("Not seen", SoftRed); Text("${st.daysLate} days late", fontSize = 11.sp, color = PolishTextSecondary) }
                                    SipState.SKIPPED -> { SPill("Skipped", PolishMuted); Text("this month", fontSize = 11.sp, color = PolishTextSecondary) }
                                    SipState.PAUSED -> SPill("Paused", PolishMuted)
                                    SipState.UPCOMING -> { SPill("Next ${prettyDay(st.due)}", MediumPurple); Text("in ${daysBetween(today, st.due)} days", fontSize = 11.sp, color = PolishTextSecondary) }
                                }
                            }
                        }
                        if (i < statuses.lastIndex) HorizontalDivider(color = sHairline())
                    }
                }
            }
            item { SButton("Add a SIP", onNew, Modifier.fillMaxWidth(), primary = false) }
        }
    }
}

internal fun invOrdinal(d: Int) = "$d" + if (d % 100 in 11..13) "th" else when (d % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }

// ------------------------------------------------------------------ 3. Activity

@Composable
private fun ActivityScreen(pf: Portfolio, txns: List<InvTxn>, sips: List<InvSip>, modifier: Modifier, onOpen: (String) -> Unit) {
    val names = pf.items.associate { it.h.syncId to it.h }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(top = 16.dp, bottom = 130.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SLabel("Activity"); Text("${txns.size} entr${if (txns.size == 1) "y" else "ies"}", fontSize = 11.sp, color = PolishTextSecondary)
            }
        }
        if (pf.realised != 0.0) item {
            StatTile("Profit booked from sales", signedInr(pf.realised), "money received minus what those units cost", if (pf.realised >= 0) EmeraldGreen else SoftRed, Modifier.fillMaxWidth())
        }
        if (txns.isEmpty()) item { Text("Purchases and sales you record will be listed here, newest first.", fontSize = 13.sp, color = PolishTextSecondary) }
        else item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(sLow()).border(1.dp, sHairline(), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp)) {
                txns.forEachIndexed { i, t ->
                    val h = names[t.holdingId]; val sell = t.kind == "sell"
                    Row(Modifier.fillMaxWidth().clickable(enabled = h != null) { onOpen(t.holdingId) }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SIconBox(if (sell) Icons.Default.Remove else Icons.Default.Add, if (sell) GoldenOrange else EmeraldGreen)
                        Column(Modifier.weight(1f)) {
                            Text(h?.name ?: "Removed holding", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 2)
                            Text(prettyDay(t.date) + " ${t.date.take(4)} · " + (if (sell) "Sale" else if (t.sipId.isNotBlank()) "SIP" else "Purchase") +
                                (if (t.units > 0) " · ${fmtUnits(t.units)} ${unitWord(h?.kind ?: "mf", t.units)}" else ""), fontSize = 11.sp, color = PolishTextSecondary)
                        }
                        Text((if (sell) "+" else "") + sInr(t.amount), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (sell) EmeraldGreen else PolishTextPrimary)
                    }
                    if (i < txns.lastIndex) HorizontalDivider(color = sHairline())
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Home tile

/** The Investments tile on the Home screen. Hidden until something is held, so it never shows an empty zero. */
@Composable
fun HomeInvestTile(iv: InvestViewModel, onOpen: () -> Unit) {
    val pf by iv.portfolio.collectAsStateWithLifecycle()
    val sips by iv.sips.collectAsStateWithLifecycle()
    val txns by iv.txns.collectAsStateWithLifecycle()
    if (pf.items.isEmpty()) return
    val today = todayIso()
    val next = sips.filter { it.active }.map { sipStatus(it, txns, today) }.minByOrNull { nextSipDate(it, today) }
    val shape = RoundedCornerShape(20.dp)
    val green = EmeraldGreen
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(listOf(green.copy(alpha = 0.16f), sMid()))).border(1.dp, green.copy(alpha = 0.3f), shape)
            .clickable(onClick = onOpen).padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
            Icon(Icons.Default.ShowChart, null, tint = green, modifier = Modifier.size(18.dp)); SLabel("Investments", green)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(sInr(pf.value), fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 1)
                Text("current value", fontSize = 11.sp, color = PolishTextSecondary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(signedInr(pf.gain), fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = if (pf.gain >= 0) EmeraldGreen else SoftRed, maxLines = 1)
                Text("overall · ${pct1(pf.gainPct)}", fontSize = 11.sp, color = PolishTextSecondary)
            }
        }
        val line = listOfNotNull(
            if (pf.items.any { it.h.prevPrice > 0 }) "Today ${signedInr(pf.dayChange)}" else null,
            next?.let { "Next SIP ${prettyDay(nextSipDate(it, today))}, ${sInr(it.sip.amount)}" }
        ).joinToString(" · ")
        if (line.isNotBlank()) Text(line, fontSize = 11.sp, color = PolishTextSecondary, modifier = Modifier.padding(top = 4.dp))
    }
}
