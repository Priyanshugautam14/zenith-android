package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Text or icon colour that stays readable on a filled background of any colour: dark ink on pale fills, white on deep ones. */
fun onFill(bg: Color): Color = if (bg.luminance() > 0.5f) Color(0xFF14151B) else Color.White

/** True when the Zenith dark palette is active. */
val isZenithDark: Boolean
    @Composable get() = MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * Card with the soft colour "fade" used on the web app:
 * - [corners] = green glow top-right + indigo glow bottom-left (hero cards)
 * - otherwise  = a soft indigo wash across the top (form cards)
 */
@Composable
fun ZenithGlowCard(
    modifier: Modifier = Modifier,
    corners: Boolean = true,
    padding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = isZenithDark
    val shape = RoundedCornerShape(8.dp)
    val green = if (dark) Color(0xFF4EDEA3).copy(alpha = 0.16f) else Color(0xFF00A572).copy(alpha = 0.22f)
    val indigo = if (dark) Color(0xFFC0C1FF).copy(alpha = 0.15f) else Color(0xFF494BD6).copy(alpha = 0.20f)
    val wash = if (dark) Color(0xFFC0C1FF).copy(alpha = 0.12f) else Color(0xFF494BD6).copy(alpha = 0.14f)
    val base: Brush = if (dark || !corners) Brush.linearGradient(listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surface))
    else Brush.linearGradient(listOf(Color.White, Color(0xFFEFEDFF), Color(0xFFE6F8F0)), start = Offset.Zero, end = Offset.Infinite)
    Box(
        modifier
            .clip(shape)
            .background(base)
            .drawBehind {
                if (corners) {
                    val r = size.maxDimension * 0.55f
                    drawRect(Brush.radialGradient(listOf(green, Color.Transparent), center = Offset(size.width, 0f), radius = r))
                    drawRect(Brush.radialGradient(listOf(indigo, Color.Transparent), center = Offset(0f, size.height), radius = r))
                } else {
                    drawRect(Brush.radialGradient(listOf(wash, Color.Transparent), center = Offset(size.width / 2f, 0f), radius = size.width * 0.6f))
                }
            }
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (dark) 0.6f else 1f), shape)
    ) {
        Column(Modifier.padding(padding), content = content)
    }
}

/** Gradient budget bar (green → mint → indigo, red when over) with a bright end knob. */
@Composable
fun ZenithProgressBar(fraction: Float, over: Boolean, modifier: Modifier = Modifier) {
    val f = fraction.coerceIn(0f, 1f)
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val brush = if (over) Brush.horizontalGradient(listOf(Color(0xFFFF516A), Color(0xFFFFB4AB)))
    else Brush.horizontalGradient(listOf(Color(0xFF00A572), Color(0xFF4EDEA3), Color(0xFF8083FF)))
    val knob = MaterialTheme.colorScheme.onBackground
    Box(modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(50)).background(track).padding(2.dp)) {
        if (f > 0f) Box(
            Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(50)).background(brush)
                .drawBehind { drawCircle(knob, radius = size.height / 2f, center = Offset(size.width - size.height / 2f, size.height / 2f)) }
        )
    }
}

/** Small uppercase label, like the web's "label-caps". */
@Composable
fun CapsLabel(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.outline) {
    Text(text.uppercase(), modifier = modifier, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp, color = color)
}

/** Categorical colours (same order as the web app), picked by a category's position. */
@Composable
fun zenithCatColor(index: Int): Color {
    val dark = isZenithDark
    val p = if (dark) listOf(0xFF3987E5, 0xFFD95926, 0xFF199E70, 0xFFC98500, 0xFFD55181, 0xFF008300, 0xFF9085E9, 0xFFE66767)
    else listOf(0xFF2A78D6, 0xFFEB6834, 0xFF1BAF7A, 0xFFEDA100, 0xFFE87BA4, 0xFF008300, 0xFF6250D6, 0xFFE34948)
    return if (index in p.indices) Color(p[index]) else MaterialTheme.colorScheme.outline
}

/** Tinted rounded square with the first letter of [name] (category avatar). */
@Composable
fun LetterTile(name: String, color: Color, size: Dp = 34.dp) {
    Box(
        modifier = Modifier.size(size).clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center
    ) {
        Text(name.trim().take(1).uppercase().ifEmpty { "?" }, color = color, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

/** Card title row: tinted icon tile + title + optional subtitle (web card-head). */
@Composable
fun ZenithCardTitle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    androidx.compose.foundation.layout.Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
        Column {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
            if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
