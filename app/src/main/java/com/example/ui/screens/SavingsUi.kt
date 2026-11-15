package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import java.util.Locale

// Small building blocks shared by the Savings screens (kept separate from the Credit Card ones so each file stays self-contained).

internal fun sInr(v: Double) = (if (v < 0) "-" else "") + "₹" + String.format(Locale("en", "IN"), "%,.0f", Math.abs(v))
internal fun sInrSigned(v: Double) = (if (v < 0) "−" else "+") + "₹" + String.format(Locale("en", "IN"), "%,.0f", Math.abs(v))

@Composable internal fun sLow() = MaterialTheme.colorScheme.surfaceContainerLow
@Composable internal fun sMid() = MaterialTheme.colorScheme.surfaceContainer
@Composable internal fun sHighest() = MaterialTheme.colorScheme.surfaceContainerHighest
/** Card outline and divider colour. Solid, so a card's edge stays visible against the page (it used to be 30% see-through and faded out). */
@Composable internal fun sHairline() = if (isZenithDark) Color(0xFF3A3B47) else MaterialTheme.colorScheme.outlineVariant

/** Colour for the n-th goal (the theme colours are read at composition time, so this is a function, not a constant). */
@Composable internal fun goalColor(i: Int): Color = listOf(MediumPurple, EmeraldGreen, GoldenOrange, Color(0xFF3987E5), Color(0xFFD55181), Color(0xFF199E70))[Math.floorMod(i, 6)]

@Composable
internal fun SPanel(modifier: Modifier = Modifier, color: Color = sLow(), outline: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(color)
            .let { if (outline != null) it.border(1.dp, outline, RoundedCornerShape(12.dp)) else it }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content
    )
}

@Composable
internal fun SLabel(text: String, color: Color = PolishMuted) =
    Text(text.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = color, letterSpacing = 1.sp)

@Composable
internal fun SPill(text: String, color: Color) =
    Text(text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = color,
        modifier = Modifier.clip(CircleShape).background(color.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp))

@Composable
internal fun SMeter(pct: Double, color: Color, height: Int = 6) {
    Box(Modifier.fillMaxWidth().height(height.dp).clip(CircleShape).background(sHighest())) {
        Box(Modifier.fillMaxWidth((pct / 100).toFloat().coerceIn(0.01f, 1f)).fillMaxHeight().clip(CircleShape).background(color))
    }
}

@Composable
internal fun SRing(pct: Double, size: Dp, stroke: Dp, color: Color, label: String, labelSize: Int = 12) {
    val track = sHighest()
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            drawArc(track, -90f, 360f, false, topLeft = Offset(s / 2, s / 2), size = Size(this.size.width - s, this.size.height - s), style = Stroke(s))
            if (pct > 0) drawArc(color, -90f, (360f * (pct / 100).coerceIn(0.0, 1.0)).toFloat(), false, topLeft = Offset(s / 2, s / 2), size = Size(this.size.width - s, this.size.height - s), style = Stroke(s, cap = StrokeCap.Round))
        }
        Text(label, fontSize = labelSize.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
    }
}

@Composable
internal fun SChip(text: String, selected: Boolean = false, onClick: () -> Unit) {
    Text(
        text, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        color = if (selected) MediumPurple else PolishTextSecondary,
        modifier = Modifier.clip(CircleShape).background(if (selected) MediumPurple.copy(alpha = 0.15f) else sMid())
            .border(1.dp, if (selected) MediumPurple.copy(alpha = 0.4f) else sHairline(), CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

@Composable
internal fun SButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, primary: Boolean = true, danger: Boolean = false) {
    val bg = when { danger -> SoftRed; primary -> MediumPurple; else -> sHighest() }
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = if (danger) MaterialTheme.colorScheme.onError else if (primary) MaterialTheme.colorScheme.onPrimary else PolishTextPrimary,
            disabledContainerColor = sHighest(), disabledContentColor = PolishMuted),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
}

@Composable
internal fun SSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = on, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(checkedTrackColor = MediumPurple, checkedThumbColor = MaterialTheme.colorScheme.onPrimary, uncheckedTrackColor = sHighest(), uncheckedThumbColor = PolishMuted, uncheckedBorderColor = sHairline())
    )
}

/** A whole-number field (rupees or percent). [value] is digits only. */
@Composable
internal fun NumberField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, prefix: String? = null, maxDigits: Int = 8) {
    OutlinedTextField(
        value = value, onValueChange = { onChange(it.filter(Char::isDigit).take(maxDigits)) },
        label = { Text(label) }, prefix = prefix?.let { { Text(it) } }, singleLine = true, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(10.dp)
    )
}

/** Title with a switch on the right, used by the Plan cards. */
@Composable
internal fun SwitchHeader(title: String, subtitle: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PolishTextPrimary)
            Text(subtitle, fontSize = 12.sp, color = PolishTextSecondary)
        }
        SSwitch(on, onChange)
    }
}

/** Rounded square holding an icon (the artifact's "iconbox"). */
@Composable
internal fun SIconBox(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, size: Dp = 36.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

/** Circular back / settings button used in the screen headers. */
@Composable
internal fun SCircleButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(sMid()).border(1.dp, sHairline(), CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Icon(icon, label, tint = PolishTextPrimary, modifier = Modifier.size(18.dp))
    }
}

/** Tappable row with an icon box, two lines of text and a chevron (the shortcut rows on the Savings home). */
@Composable
internal fun SShortcut(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, title: String, subtitle: String, subtitleColor: Color = PolishTextSecondary, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SIconBox(icon, tint)
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = PolishTextPrimary); Text(subtitle, fontSize = 12.sp, color = subtitleColor) }
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.ChevronRight, null, tint = PolishMuted)
    }
}
