package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.prettyDay
import com.example.domain.calendar.model.ZenithEvent
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// The Home (Overview) screen's sections. HomeHubTab works the numbers out and hands them to these.

internal data class OvCat(val name: String, val spent: Double, val budget: Double)
internal data class OvComing(val date: String, val title: String, val sub: String, val amount: Double, val moneyIn: Boolean = false)
internal data class OvRecent(val title: String, val sub: String, val amount: Double, val income: Boolean)

/** "in 1 h 12 min", "in 25 min", "now" for a start time. */
internal fun untilText(start: Long, now: Long = System.currentTimeMillis()): String {
    val mins = ((start - now) / 60000).toInt()
    return when {
        mins <= 0 -> "now"
        mins < 60 -> "in $mins min"
        mins < 24 * 60 -> "in ${mins / 60} h" + (if (mins % 60 > 0) " ${mins % 60} min" else "")
        else -> "in ${mins / (24 * 60)} day${if (mins / (24 * 60) == 1) "" else "s"}"
    }
}

private fun dayKey(ms: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))
private fun clock(ms: Long): String = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ms)).lowercase()

@Composable
internal fun OvHeader(title: String, action: String? = null, badge: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = PolishTextPrimary)
        if (badge != null) SPill(badge, GoldenOrange)
        else if (action != null) Text(action, color = if (onAction != null) MediumPurple else PolishTextSecondary, fontSize = 12.sp, fontWeight = if (onAction != null) FontWeight.Bold else FontWeight.Normal,
            modifier = if (onAction != null) Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onAction) else Modifier)
    }
}

@Composable
private fun OvBox(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).background(sLow()).border(1.dp, sHairline(), shape).let { if (onClick != null) it.clickable(onClick = onClick) else it }, content = content)
}

// ------------------------------------------------------------------ Three answers first

@Composable
internal fun OvTri(spentToday: Double, paymentsToday: Int, next: ZenithEvent?, review: Int, onSpend: () -> Unit, onMeeting: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TriTile("Spent today", sInr(spentToday), if (paymentsToday == 0) "nothing yet" else "$paymentsToday payment${if (paymentsToday == 1) "" else "s"}", Modifier.weight(1f).fillMaxHeight(), onSpend)
        TriTile("Next meeting", if (next == null) "None" else if (next.isAllDay) "All day" else clock(next.startTime),
            if (next == null) "next 30 days" else if (next.isAllDay) prettyDay(dayKey(next.startTime)) else untilText(next.startTime), Modifier.weight(1f).fillMaxHeight(), onMeeting)
        TriTile("To review", "$review", if (review == 0) "all clear" else "need${if (review == 1) "s" else ""} attention", Modifier.weight(1f).fillMaxHeight(), null,
            if (review > 0) GoldenOrange else EmeraldGreen)
    }
}

@Composable
private fun TriTile(label: String, value: String, sub: String, modifier: Modifier, onClick: (() -> Unit)?, valueColor: Color = PolishTextPrimary) {
    OvBox(modifier, onClick) {
        Column(Modifier.padding(horizontal = 11.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SLabel(label)
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = valueColor, maxLines = 1)
            Text(sub, fontSize = 11.sp, color = PolishTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ------------------------------------------------------------------ Net worth and the four accounts

@Composable
internal fun OvAccounts(
    netWorth: Double, netNote: String,
    bank: Double, bankSub: String, cardValue: String, cardSub: String, cardTone: Color,
    saved: Double, savedSub: String, investValue: String, investSub: String, investSubTone: Color,
    onBank: () -> Unit, onCards: () -> Unit, onSavings: () -> Unit, onInvest: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val shape = RoundedCornerShape(16.dp)
        Row(Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(listOf(HeroTop, HeroMid, HeroBottom)))
            .border(1.dp, Color(0xFFC4A0FF).copy(alpha = 0.4f), shape).padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                SLabel("Net worth", Color(0xFFD9C2FF))
                Text((if (netWorth < 0) "−" else "") + sInr(Math.abs(netWorth)), fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = Color.White, letterSpacing = (-0.5).sp)
            }
            Text(netNote, fontSize = 11.sp, color = HeroText, textAlign = androidx.compose.ui.text.style.TextAlign.End, lineHeight = 15.sp)
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccountTile(Icons.Default.AccountBalance, "Bank", Color(0xFF3987E5), (if (bank < 0) "−" else "") + sInr(Math.abs(bank)), bankSub, PolishTextPrimary, PolishTextSecondary, Modifier.weight(1f).fillMaxHeight(), onBank)
            AccountTile(Icons.Default.CreditCard, "Credit card", GoldenOrange, cardValue, cardSub, cardTone, PolishTextSecondary, Modifier.weight(1f).fillMaxHeight(), onCards)
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccountTile(Icons.Default.Savings, "Savings", MediumPurple, sInr(saved), savedSub, PolishTextPrimary, PolishTextSecondary, Modifier.weight(1f).fillMaxHeight(), onSavings)
            AccountTile(Icons.Default.ShowChart, "Investments", EmeraldGreen, investValue, investSub, PolishTextPrimary, investSubTone, Modifier.weight(1f).fillMaxHeight(), onInvest)
        }
    }
}

@Composable
private fun AccountTile(icon: ImageVector, label: String, tone: Color, value: String, sub: String, valueColor: Color, subColor: Color, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(Brush.linearGradient(listOf(tone.copy(alpha = 0.14f), sLow()))).border(1.dp, tone.copy(alpha = 0.3f), shape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = tone, modifier = Modifier.size(15.dp)); SLabel(label, tone)
        }
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = valueColor, maxLines = 1, letterSpacing = (-0.3).sp)
        Text(sub, fontSize = 11.sp, color = subColor, maxLines = 2, lineHeight = 14.sp)
    }
}

// ------------------------------------------------------------------ This cycle

/**
 * Money in, out and left; one budget line; then one detail at a time: where the money went, the largest categories,
 * or the daily bars.
 */
@Composable
internal fun OvCycle(
    moneyIn: Double, moneyOut: Double, spending: Double, saved: Double, invested: Double, budget: Double, daysLeft: Int,
    cats: List<OvCat>, catCount: Int, bars: List<Pair<String, Double>>, period: String, onPeriod: (String) -> Unit, onSeeAll: () -> Unit, onLog: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    val left = moneyIn - moneyOut
    val over = budget > 0 && moneyOut > budget
    val tone = if (over) SoftRed else EmeraldGreen
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(sLow()).border(1.dp, sHairline(), shape).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Three numbers
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            CycleStat("Money in", sInr(moneyIn), EmeraldGreen, Modifier.weight(1f))
            VerticalDivider(color = sHairline(), modifier = Modifier.padding(horizontal = 10.dp))
            CycleStat("Money out", sInr(moneyOut), PolishTextPrimary, Modifier.weight(1f))
            VerticalDivider(color = sHairline(), modifier = Modifier.padding(horizontal = 10.dp))
            CycleStat("Left", (if (left < 0) "−" else "") + sInr(Math.abs(left)), if (left < 0) SoftRed else PolishTextPrimary, Modifier.weight(1f))
        }
        HorizontalDivider(color = sHairline())
        // 2. One budget line
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Budget", fontSize = 12.sp, color = PolishTextSecondary)
                    Text(if (budget > 0) sInr(budget) else "not set", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                }
                if (budget > 0) SPill(if (over) "Over by ${sInr(moneyOut - budget)}" else "${sInr(budget - moneyOut)} left", tone)
            }
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(sHighest())) {
                if (budget > 0 && moneyOut > 0) Box(Modifier.fillMaxWidth((moneyOut / budget).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(tone))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    if (budget > 0) "${Math.round(moneyOut / budget * 100)}% used · " + (if (over) "₹0" else sInr((budget - moneyOut) / (daysLeft + 1))) + " a day left for ${daysLeft + 1} day${if (daysLeft == 0) "" else "s"}"
                    else "Set budgets in Finance to see how you are doing", fontSize = 11.sp, color = PolishTextSecondary
                )
                Text("Log", fontSize = 12.sp, color = MediumPurple, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onLog))
            }
        }
        // 3. One detail at a time
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(sMid()).padding(3.dp)) {
            listOf("Where it went", "Categories", "Trend").forEachIndexed { i, label ->
                val on = tab == i
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (on) PolishTextPrimary else PolishTextSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (on) MaterialTheme.colorScheme.background else Color.Transparent).clickable { tab = i }.padding(vertical = 7.dp))
            }
        }
        when (tab) {
            0 -> {
                val parts = listOf(Triple("Spending", spending, Color(0xFF3987E5)), Triple("Saved", saved, MediumPurple), Triple("Invested", invested, EmeraldGreen))
                val total = parts.sumOf { it.second.coerceAtLeast(0.0) }
                if (total <= 0) Text("Nothing has gone out this month yet.", fontSize = 12.sp, color = PolishTextSecondary)
                else {
                    Row(Modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        parts.forEach { (_, v, c) -> if (v > 0) Box(Modifier.weight((v / total).toFloat().coerceAtLeast(0.02f)).fillMaxHeight().clip(CircleShape).background(c)) }
                    }
                    Column {
                        parts.forEachIndexed { i, (name, v, c) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                                Text(name, fontSize = 13.sp, color = PolishTextPrimary, modifier = Modifier.weight(1f))
                                Text(String.format(Locale.US, "%.1f%%", v.coerceAtLeast(0.0) / total * 100), fontSize = 11.sp, color = PolishTextSecondary)
                                Text(sInr(v), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.widthIn(min = 72.dp))
                            }
                            if (i < parts.lastIndex) HorizontalDivider(color = sHairline())
                        }
                    }
                    if (over && saved + invested > 0) Text(
                        "${sInr(Math.min(saved + invested, moneyOut - budget))} of the ${sInr(moneyOut - budget)} overrun is money you saved or invested.", fontSize = 11.sp, color = PolishTextSecondary)
                }
            }
            1 -> {
                if (cats.isEmpty()) Text("No category has a budget yet.", fontSize = 12.sp, color = PolishTextSecondary)
                cats.forEach { c ->
                    val isOver = c.spent > c.budget
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(c.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 1, modifier = Modifier.weight(1f))
                            Text(if (isOver) "over ${sInr(c.spent - c.budget)}" else if (c.spent == c.budget) "on budget" else "${sInr(c.budget - c.spent)} left", fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                color = if (isOver) SoftRed else if (c.spent == c.budget) PolishTextSecondary else EmeraldGreen)
                        }
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(sHighest())) {
                            if (c.spent > 0) Box(Modifier.fillMaxWidth((c.spent / c.budget).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(if (isOver) SoftRed else EmeraldGreen))
                        }
                        Text("${sInr(c.spent)} of ${sInr(c.budget)}", fontSize = 11.sp, color = PolishTextSecondary)
                    }
                }
                if (cats.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Largest ${cats.size} of $catCount categories", fontSize = 11.sp, color = PolishTextSecondary)
                    Text("See all", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MediumPurple, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onSeeAll))
                }
            }
            else -> {
                val max = bars.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(when (period) { "1M" -> "Last 30 days"; "3M" -> "Last 90 days"; else -> "Last 7 days" }, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = PolishTextPrimary)
                    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf("7D", "1M", "3M").forEach { p ->
                            val on = period == p
                            Text(p, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (on) PolishTextPrimary else PolishTextSecondary,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent).clickable { onPeriod(p) }.padding(horizontal = 9.dp, vertical = 4.dp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(70.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Bottom) {
                    bars.forEachIndexed { i, (label, v) ->
                        val peak = v == max && v > 0
                        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            Box(Modifier.fillMaxWidth().height((6 + (v.coerceAtLeast(0.0) / max * 34)).dp).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(when { peak && over -> SoftRed; i == bars.lastIndex -> MediumPurple; else -> sHighest() }))
                            Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = PolishMuted, lineHeight = 11.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                bars.maxByOrNull { it.second }?.takeIf { it.second > 0 }?.let { Text("The highest bar is ${sInr(it.second)}.", fontSize = 11.sp, color = PolishTextSecondary) }
            }
        }
    }
}

@Composable
private fun CycleStat(label: String, value: String, color: Color, modifier: Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SLabel(label); Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, letterSpacing = (-0.3).sp)
    }

// ------------------------------------------------------------------ Meetings

/** Today's and tomorrow's meetings with a countdown and a Join button, then how many there are in the next 7 days. */
@Composable
internal fun OvMeetings(events: List<ZenithEvent>, onCalendar: () -> Unit) {
    val uri = LocalUriHandler.current
    val now = System.currentTimeMillis()
    val today = dayKey(now)
    val tomorrow = dayKey(Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 1) }.timeInMillis)
    val upcoming = events.filter { it.endTime > now || (it.isAllDay && dayKey(it.startTime) >= today) }.sortedBy { it.startTime }
    val todays = upcoming.filter { dayKey(it.startTime) == today }
    val tomorrows = upcoming.filter { dayKey(it.startTime) == tomorrow }
    val week = upcoming.count { it.startTime < now + 7L * 86400000 }
    OvBox(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp)) {
            DayLabel("Today · " + SimpleDateFormat("EEE d MMM", Locale.ENGLISH).format(Date(now)))
            if (todays.isEmpty()) Text("Nothing more today", fontSize = 13.sp, color = PolishTextSecondary, modifier = Modifier.padding(vertical = 10.dp))
            todays.take(4).forEach { e -> MeetingRow(e, now, showJoin = true, onJoin = { e.conferenceLink?.let { runCatching { uri.openUri(it) } } }, onClick = onCalendar); HorizontalDivider(color = sHairline()) }
            if (todays.isEmpty()) HorizontalDivider(color = sHairline())
            DayLabel("Tomorrow · " + SimpleDateFormat("EEE d MMM", Locale.ENGLISH).format(Date(now + 86400000)))
            if (tomorrows.isEmpty()) Text("Nothing scheduled", fontSize = 13.sp, color = PolishTextSecondary, modifier = Modifier.padding(vertical = 10.dp))
            tomorrows.take(4).forEach { e -> MeetingRow(e, now, showJoin = false, onJoin = {}, onClick = onCalendar); HorizontalDivider(color = sHairline()) }
            if (tomorrows.isEmpty()) HorizontalDivider(color = sHairline())
            Row(Modifier.fillMaxWidth().clickable(onClick = onCalendar).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (week == 0) "No meetings in the next 7 days" else "$week meeting${if (week == 1) "" else "s"} in the next 7 days", fontSize = 12.sp, color = PolishTextSecondary, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ChevronRight, null, tint = PolishMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable private fun DayLabel(text: String) = Box(Modifier.padding(top = 11.dp)) { SLabel(text) }

@Composable
private fun MeetingRow(e: ZenithEvent, now: Long, showJoin: Boolean, onJoin: () -> Unit, onClick: () -> Unit) {
    val live = !e.isAllDay && e.startTime <= now && e.endTime > now
    val mins = ((e.endTime - e.startTime) / 60000).toInt()
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (e.isAllDay) "All day" else clock(e.startTime), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PolishTextSecondary, modifier = Modifier.width(60.dp), maxLines = 1)
        Column(Modifier.weight(1f)) {
            Text(e.title.ifBlank { "(No title)" }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 2)
            Text(
                when { live -> "happening now"; e.isAllDay -> "all day"; showJoin -> untilText(e.startTime, now) + (if (mins in 1..600) " · $mins min" else ""); mins in 1..600 -> "$mins min"; else -> "" },
                fontSize = 11.sp, color = if (live) EmeraldGreen else PolishTextSecondary
            )
        }
        if (showJoin && !e.conferenceLink.isNullOrBlank()) Row(
            Modifier.clip(CircleShape).background(MediumPurple).clickable(onClick = onJoin).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(Icons.Default.Videocam, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
            Text("Join", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

// ------------------------------------------------------------------ Coming up and Recent

@Composable
internal fun OvComingUp(items: List<OvComing>) {
    OvBox(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp)) {
            if (items.isEmpty()) Text("No bills, SIPs or repeating payments in the next 30 days.", fontSize = 13.sp, color = PolishTextSecondary, modifier = Modifier.padding(vertical = 12.dp))
            items.forEachIndexed { i, c ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.width(44.dp).clip(RoundedCornerShape(10.dp)).background(sMid()).padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(prettyDay(c.date).substringAfter(" ").uppercase(), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = PolishMuted, lineHeight = 11.sp)
                        Text(prettyDay(c.date).substringBefore(" "), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary, lineHeight = 17.sp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(c.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.sub, fontSize = 11.sp, color = PolishTextSecondary, maxLines = 1)
                    }
                    Text((if (c.moneyIn) "+" else "−") + sInr(c.amount), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (c.moneyIn) EmeraldGreen else PolishTextPrimary)
                }
                if (i < items.lastIndex) HorizontalDivider(color = sHairline())
            }
        }
    }
}

@Composable
internal fun OvRecentList(rows: List<OvRecent>, onOpen: () -> Unit) {
    OvBox(Modifier.fillMaxWidth(), onOpen) {
        Column(Modifier.padding(horizontal = 14.dp)) {
            if (rows.isEmpty()) Text("Nothing logged yet.", fontSize = 13.sp, color = PolishTextSecondary, modifier = Modifier.padding(vertical = 12.dp))
            rows.forEachIndexed { i, r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LetterTile(r.title, if (r.income) EmeraldGreen else Color(0xFF3987E5))
                    Column(Modifier.weight(1f)) {
                        Text(r.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(r.sub, fontSize = 11.sp, color = PolishTextSecondary, maxLines = 1)
                    }
                    Text((if (r.income) "+" else if (r.amount < 0) "+" else "−") + sInr(Math.abs(r.amount)), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (r.income) EmeraldGreen else PolishTextPrimary)
                }
                if (i < rows.lastIndex) HorizontalDivider(color = sHairline())
            }
        }
    }
}
