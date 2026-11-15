package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.data.model.InvSip
import com.example.data.model.InvTxn
import com.example.ui.theme.*
import com.example.viewmodel.InvestViewModel

/** One holding: value, price chart, the numbers behind the gain, its SIP and every purchase and sale. */
@Composable
internal fun HoldingScreen(
    iv: InvestViewModel, s: HoldingStats, sip: SipStatus?, today: String, modifier: Modifier,
    onBack: () -> Unit, onPurchase: () -> Unit, onSale: () -> Unit, onSip: (InvSip?) -> Unit, onDeleted: () -> Unit
) {
    val h = s.h
    var range by remember { mutableStateOf("1Y") }
    var all by remember(h.syncId) { mutableStateOf<List<Pair<String, Double>>>(emptyList()) }
    var loading by remember(h.syncId) { mutableStateOf(h.code.isNotBlank()) }
    var editTxn by remember { mutableStateOf<InvTxn?>(null) }
    var editHolding by remember { mutableStateOf(false) }
    val up = s.gain >= 0
    val yearly = xirrOf(s.txns, s.value, today)

    // Funds come with their whole history in one call; stocks are fetched for 5 years once and cut down per range.
    LaunchedEffect(h.syncId, h.code) {
        if (h.code.isNotBlank()) { loading = true; all = iv.history(h, "5y"); loading = false }
    }
    val from = when (range) { "1M" -> addDays(today, -31); "6M" -> addDays(today, -183); "1Y" -> addDays(today, -365); "3Y" -> addDays(today, -1095); else -> "" }
    val points = all.filter { it.first >= from }

    editTxn?.let { t -> TxnDialog(t, h.kind, onSave = { u, a -> iv.correctTxn(t, u, a); editTxn = null }, onDelete = { iv.deleteTxn(t); editTxn = null }) { editTxn = null } }
    if (editHolding) HoldingDialog(s, onSave = { iv.saveHolding(it); editHolding = false }, onDelete = { editHolding = false; iv.deleteHolding(h); onDeleted() }) { editHolding = false }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(top = 16.dp, bottom = 130.dp)
    ) {
        item { ScreenHeader(kindLabel(h.kind), onBack) { SCircleButton(Icons.Default.Edit, "Edit holding") { editHolding = true } } }
        item {
            Column {
                SLabel(if (h.code.isBlank()) "No live price" else if (h.kind == "mf") "Scheme ${h.code}" else h.code, kindColor(h.kind))
                Text(h.name, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = PolishTextPrimary, lineHeight = 26.sp)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(sInr(s.value), fontSize = 36.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, letterSpacing = (-1).sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SPill("${if (up) "▲" else "▼"} ${sInr(Math.abs(s.gain))} · ${pct1(s.gainPct)}", if (up) EmeraldGreen else SoftRed)
                    Text(
                        if (h.price > 0) "${if (h.kind == "mf") "NAV" else "Price"} ${fmtPrice(h.price)}" + (if (h.priceDate.isNotBlank()) " on ${prettyDay(h.priceDate)}" else "")
                        else "Add a price to see profit", fontSize = 12.sp, color = PolishTextSecondary
                    )
                }
            }
        }
        if (h.code.isNotBlank()) item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(sLow()).border(1.dp, sHairline(), RoundedCornerShape(16.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (points.size >= 2) {
                    PriceChart(points.map { it.second }, s.avg.takeIf { it > 0 }, if (points.last().second >= points.first().second) EmeraldGreen else SoftRed, Modifier.fillMaxWidth().height(120.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(prettyDay(points.first().first) + " " + points.first().first.take(4), fontSize = 10.sp, color = PolishMuted)
                        if (s.avg > 0) Text("- - your average ${fmtPrice(s.avg)}", fontSize = 10.sp, color = PolishMuted)
                        Text(prettyDay(points.last().first) + " " + points.last().first.take(4), fontSize = 10.sp, color = PolishMuted)
                    }
                } else Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    Text(if (loading) "Loading price history…" else "Price history could not be loaded. Check your connection.", fontSize = 12.sp, color = PolishTextSecondary)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("1M", "6M", "1Y", "3Y", "All").forEach { r -> SChip(r, range == r) { range = r } }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, sHairline(), RoundedCornerShape(16.dp)).background(sLow())) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Cell(if (h.kind == "mf") "Units" else "Shares", fmtUnits(s.units), PolishTextPrimary, Modifier.weight(1f))
                    VerticalDivider(color = sHairline())
                    Cell(if (h.kind == "mf") "Average NAV" else "Average price", if (s.avg > 0) fmtPrice(s.avg) else "—", PolishTextPrimary, Modifier.weight(1f))
                }
                HorizontalDivider(color = sHairline())
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Cell("Invested", sInr(s.invested), PolishTextPrimary, Modifier.weight(1f))
                    VerticalDivider(color = sHairline())
                    Cell("Yearly return", yearly?.let { (if (it < 0) "−" else "") + pct1(it) } ?: "—", if (yearly == null) PolishTextPrimary else if (yearly >= 0) EmeraldGreen else SoftRed, Modifier.weight(1f))
                }
                if (s.realised != 0.0) {
                    HorizontalDivider(color = sHairline())
                    Cell("Profit booked from sales", signedInr(s.realised), if (s.realised >= 0) EmeraldGreen else SoftRed, Modifier.fillMaxWidth())
                }
            }
        }
        // ---- SIP
        item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(sMid()).border(1.dp, sHairline(), RoundedCornerShape(20.dp)).clickable { onSip(sip?.sip) }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SIconBox(Icons.Default.Autorenew, MediumPurple, 40.dp)
                Column(Modifier.weight(1f)) {
                    if (sip != null) {
                        Text("SIP ${sInr(sip.sip.amount)} on the ${invOrdinal(sip.sip.day)}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = PolishTextPrimary)
                        val n = s.txns.count { it.sipId == sip.sip.syncId }
                        Text((if (n > 0) "$n instalment${if (n == 1) "" else "s"} · " else "") + if (sip.sip.active) "next ${prettyDay(nextSipDate(sip, today))}" else "paused", fontSize = 12.sp, color = PolishTextSecondary)
                    } else {
                        Text("Set up a SIP", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = PolishTextPrimary)
                        Text("Track a monthly instalment for this holding", fontSize = 12.sp, color = PolishTextSecondary)
                    }
                }
                Icon(Icons.Default.ChevronRight, null, tint = PolishMuted)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SButton("Record sale", onSale, Modifier.weight(1f), enabled = s.units > 0, primary = false)
                SButton("Record purchase", onPurchase, Modifier.weight(1f))
            }
        }
        // ---- Purchases and sales
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SLabel("Purchases and sales"); Text("${s.txns.size} in all · tap one to correct it", fontSize = 11.sp, color = PolishTextSecondary)
            }
        }
        if (s.txns.isEmpty()) item { Text("Nothing recorded for this holding yet.", fontSize = 13.sp, color = PolishTextSecondary) }
        else item {
            val rows = s.txns.reversed()
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(sLow()).border(1.dp, sHairline(), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp)) {
                rows.forEachIndexed { i, t ->
                    val sell = t.kind == "sell"
                    Row(Modifier.fillMaxWidth().clickable { editTxn = t }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SIconBox(if (sell) Icons.Default.Remove else Icons.Default.Add, if (sell) GoldenOrange else EmeraldGreen)
                        Column(Modifier.weight(1f)) {
                            Text("${prettyDay(t.date)} ${t.date.take(4)} · " + if (sell) "Sale" else if (t.sipId.isNotBlank()) "SIP" else "Purchase", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                            Text(
                                if (t.units > 0) "${fmtUnits(t.units)} ${unitWord(h.kind, t.units)} at ${fmtPrice(t.amount / t.units)}" + (if (t.estimated) " · estimated" else "")
                                else "Units not set · tap to add", fontSize = 11.sp, color = if (t.units > 0) PolishTextSecondary else GoldenOrange
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text((if (sell) "+" else "") + sInr(t.amount), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                            if (!sell && t.units > 0 && h.price > 0) {
                                val g = t.units * h.price - t.amount
                                Text(signedInr(g), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (g >= 0) EmeraldGreen else SoftRed)
                            }
                        }
                    }
                    if (i < rows.lastIndex) HorizontalDivider(color = sHairline())
                }
            }
        }
    }
}

@Composable
private fun Cell(label: String, value: String, color: Color, modifier: Modifier) =
    Column(modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SLabel(label); Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = color)
    }

/** Price line with a soft fill, an end dot and a dashed line at the user's average buy price (when it falls inside the range shown). */
@Composable
private fun PriceChart(values: List<Double>, avg: Double?, color: Color, modifier: Modifier) {
    val guide = PolishMuted
    Canvas(modifier) {
        val lo = Math.min(values.min(), avg ?: values.min()); val hi = Math.max(values.max(), avg ?: values.max())
        val span = (hi - lo).coerceAtLeast(hi * 0.001).coerceAtLeast(0.0001)
        val pad = 8.dp.toPx(); val h = size.height - pad * 2
        fun y(v: Double) = (pad + h - ((v - lo) / span * h)).toFloat()
        val pts = values.mapIndexed { i, v -> Offset(i * size.width / (values.size - 1), y(v)) }
        val path = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        if (avg != null) drawLine(guide, Offset(0f, y(avg)), Offset(size.width, y(avg)), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx())))
        val fill = Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent)))
        drawPath(path, color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, 4.dp.toPx(), pts.last())
    }
}

/** Correct the units of one purchase or sale, or remove it. The amount is shown but cannot be changed here. */
@Composable
private fun TxnDialog(t: InvTxn, kind: String, onSave: (Double, Double) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    var units by remember { mutableStateOf(if (t.units > 0) t.units.toBigDecimal().stripTrailingZeros().toPlainString() else "") }
    var amount by remember { mutableStateOf(t.amount.toBigDecimal().stripTrailingZeros().toPlainString()) }
    val a = amount.toDoubleOrNull() ?: 0.0
    var confirm by remember { mutableStateOf(false) }
    val u = units.toDoubleOrNull() ?: 0.0
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (confirm) "Remove this entry?" else "${prettyDay(t.date)} ${t.date.take(4)} · ${if (t.kind == "sell") "Sale" else "Purchase"}") },
        text = {
            if (confirm) Text("The ${if (t.kind == "sell") "sale" else "purchase"} is removed from this holding. Any expense it was tied to stays in your expenses.")
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = units, onValueChange = { v -> units = v.filter { it.isDigit() || it == '.' }.take(12) }, singleLine = true,
                    label = { Text(if (kind == "mf") "Units" else "Shares") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amount, onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' }.take(12) }, singleLine = true,
                    label = { Text(if (t.kind == "sell") "Money received (₹)" else "Amount invested (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()
                )
                Text(
                    (if (u > 0 && a > 0) "That is ${fmtPrice(a / u)} each. " else "") + "Copy both from your statement: profit is the units at today's price minus this amount." +
                        (if (t.linkId.isNotBlank()) " The expense this is tied to stays as it was logged." else ""),
                    fontSize = 12.sp, color = PolishTextSecondary
                )
            }
        },
        confirmButton = {
            if (confirm) TextButton(onClick = onDelete) { Text("Remove", color = SoftRed) }
            else TextButton(onClick = { onSave(u, a) }, enabled = u > 0 && a > 0) { Text("Save") }
        },
        dismissButton = {
            Row { if (!confirm) TextButton(onClick = { confirm = true }) { Text("Remove", color = SoftRed) }; TextButton(onClick = { if (confirm) confirm = false else onClose() }) { Text(if (confirm) "Back" else "Cancel") } }
        }
    )
}

/** Rename a holding, type its price when it has no live one, or remove it with everything recorded under it. */
@Composable
private fun HoldingDialog(s: HoldingStats, onSave: (com.example.data.model.InvHolding) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    val h = s.h
    var name by remember { mutableStateOf(h.name) }
    var price by remember { mutableStateOf(if (h.price > 0) h.price.toBigDecimal().stripTrailingZeros().toPlainString() else "") }
    var confirm by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (confirm) "Remove ${h.name}?" else "Edit holding") },
        text = {
            if (confirm) Text("This removes the holding with its ${s.txns.size} purchase${if (s.txns.size == 1) "" else "s"} and sales and its SIP. Expenses already logged stay in your expenses.")
            else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it.take(80) }, label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
                if (h.code.isBlank()) {
                    OutlinedTextField(
                        value = price, onValueChange = { v -> price = v.filter { it.isDigit() || it == '.' }.take(12) }, singleLine = true,
                        label = { Text("Current price of one ${if (h.kind == "mf") "unit" else "share"} (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()
                    )
                    Text("This holding is not linked to a price source, so its value uses the price you type here.", fontSize = 12.sp, color = PolishTextSecondary)
                } else Text("Price comes from ${if (h.kind == "mf") "mfapi.in (daily NAV)" else "Yahoo Finance (delayed a few minutes)"}.", fontSize = 12.sp, color = PolishTextSecondary)
            }
        },
        confirmButton = {
            if (confirm) TextButton(onClick = onDelete) { Text("Remove", color = SoftRed) }
            else TextButton(onClick = {
                val p = price.toDoubleOrNull()
                onSave(if (h.code.isBlank() && p != null && p > 0 && p != h.price) h.copy(name = name.trim(), price = p, prevPrice = 0.0, priceDate = todayIso()) else h.copy(name = name.trim()))
            }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismissButton = {
            Row { if (!confirm) TextButton(onClick = { confirm = true }) { Text("Remove", color = SoftRed) }; TextButton(onClick = { if (confirm) confirm = false else onClose() }) { Text(if (confirm) "Back" else "Cancel") } }
        }
    )
}
