package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.*
import com.example.data.model.CardInfo
import com.example.data.model.CardPayment
import com.example.data.model.ExpenseEntry
import com.example.ui.theme.*

/** Two compact tiles for the main dashboard: Savings on the left, Credit cards on the right. Each opens its own section. */
@Composable
internal fun HomeSavingsAndCards(
    expenses: List<ExpenseEntry>, cards: List<CardInfo>, payments: List<CardPayment>,
    onOpenSavings: () -> Unit, onOpenCards: () -> Unit
) {
    val today = todayIso()
    val total = totalSaved(expenses)
    val monthSaved = savedInMonth(expenses, today.take(7))
    val (weeks, thisWeek) = savingsStreak(expenses, today)

    val stats = cards.map { cardStats(it, expenses, payments, today) }
    val due = stats.sumOf { it.due.coerceAtLeast(0.0) }
    val withLimit = cards.indices.filter { cards[it].creditLimit > 0 }
    val available = withLimit.sumOf { stats[it].available ?: 0.0 }
    val soonest = stats.filter { it.due > 0 && it.nextDue != null }.minByOrNull { it.daysToDue ?: Int.MAX_VALUE }
    val days = soonest?.daysToDue

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // ---- Savings: same card as the Savings home
        val shape = RoundedCornerShape(26.dp)
        val glow = MediumPurple
        val series = savingsSeries(expenses, today)
        Box(Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(HeroTop, HeroMid, HeroBottom)))
            .border(1.dp, Brush.linearGradient(listOf(Color(0xFFC4A0FF).copy(alpha = 0.6f), Color(0xFF6366F1).copy(alpha = 0.15f), EmeraldGreen.copy(alpha = 0.35f))), shape)
            .drawBehind { drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.5f), Color.Transparent), center = Offset(size.width - 30.dp.toPx(), 10.dp.toPx()), radius = 130.dp.toPx()), radius = 130.dp.toPx(), center = Offset(size.width - 30.dp.toPx(), 10.dp.toPx())) }
            .clickable(onClick = onOpenSavings).padding(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SLabel("Total saved", Color(0xFFD9C2FF))
                    SPill("since ${prettyDay(SAVINGS_START)}", Color(0xFFD9C2FF))
                }
                Text(sInr(total), fontSize = 38.sp, fontWeight = FontWeight.SemiBold, color = Color.White, letterSpacing = (-1).sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (total > 0) Text("▲ ${sInr(monthSaved)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF6EE7B7),
                        modifier = Modifier.clip(CircleShape).background(EmeraldGreen.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 3.dp))
                    Text(if (total > 0) "this month" else "Start saving from ${prettyDay(SAVINGS_START)}", fontSize = 12.sp, color = HeroText)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.Bolt, null, tint = GoldenOrange, modifier = Modifier.size(14.dp))
                    Text(if (weeks > 0) "$weeks wk streak" else "No streak", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = HeroText)
                    if (weeks > 0 && !thisWeek) Box(Modifier.size(6.dp).clip(CircleShape).background(GoldenOrange))
                }
                if (total > 0 && series.size >= 2) Sparkline(series, Modifier.fillMaxWidth().padding(top = 6.dp).height(56.dp))
            }
        }
        // ---- Credit card
        val overdue = days != null && days <= 3
        val tone = if (overdue) SoftRed else GoldenOrange
        val blue = Color(0xFF3987E5)
        HomeTile(Modifier.fillMaxWidth(), blue, onOpenCards) {
            TileHeader(Icons.Default.CreditCard, "Credit card", blue)
            if (cards.isEmpty()) {
                Text("Add a card", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                Text("Track limit and bill due", fontSize = 11.sp, color = PolishTextSecondary)
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (withLimit.isNotEmpty()) sInr(available) else "No limit set", fontSize = if (withLimit.isNotEmpty()) 24.sp else 16.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                    Text(if (withLimit.isNotEmpty()) "available limit" else "Set it in Credit cards", fontSize = 11.sp, color = PolishTextSecondary)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (due > 0) {
                        Text(sInr(due), fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = tone, maxLines = 1)
                        Text("bill due" + (soonest?.nextDue?.let { " · " + (if (days == 0) "today" else if (days == 1) "tomorrow" else "${prettyDay(it)}, in $days days") } ?: ""), fontSize = 11.sp, color = PolishTextSecondary)
                    } else {
                        Text("None", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = EmeraldGreen)
                        Text("bill due", fontSize = 11.sp, color = PolishTextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTile(modifier: Modifier, accent: Color, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.16f), sMid())))
            .border(1.dp, accent.copy(alpha = 0.3f), shape)
            .clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp), content = content
    )
}

@Composable
private fun TileHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        SLabel(title, tint)
    }
}
