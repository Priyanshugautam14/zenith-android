package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeEntry
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel
import java.text.NumberFormat
import java.util.Locale

fun formatCurrency(amount: Double): String {
    val format = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
    format.maximumFractionDigits = 0
    return format.format(amount).replace("INR", "₹")
}

@Composable
fun LabelText(text: String) {
    Text(
        text = text,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = PolishTextSecondary.copy(alpha = 0.6f),
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

/** Small round button that opens the Income & expenses screen (on Home and on the Finance dashboard). */
@Composable
fun TransactionsIconButton(onClick: () -> Unit, modifier: Modifier = Modifier) =
    RoundIconButton(Icons.Default.SwapVert, "Income and expenses", onClick, modifier)

/** Small round button that opens the Calendar (on Home). */
@Composable
fun CalendarIconButton(onClick: () -> Unit, modifier: Modifier = Modifier) =
    RoundIconButton(Icons.Default.CalendarMonth, "Calendar", onClick, modifier)

@Composable
private fun RoundIconButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(MediumPurple.copy(alpha = 0.14f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = MediumPurple, modifier = Modifier.size(20.dp))
    }
}

/** Expense / Income switch at the top of the Transactions screen (the two used to be separate tabs). */
@Composable
fun TransactionTypeToggle(isIncome: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(100.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, PolishBorder.copy(alpha = 0.5f), RoundedCornerShape(100.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf(Triple(false, "Expense", Icons.Default.TrendingDown), Triple(true, "Income", Icons.Default.TrendingUp)).forEach { (income, label, icon) ->
            val selected = income == isIncome
            val tone = if (income) EmeraldGreen else MediumPurple
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(100.dp))
                    .background(if (selected) tone.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onChange(income) }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, tint = if (selected) tone else PolishTextSecondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) tone else PolishTextSecondary)
            }
        }
    }
}

@Composable
fun RadioTile(label: String, isSelected: Boolean, color: Color, onSelect: () -> Unit) {
    Box(
        modifier = Modifier
            .widthIn(min = 60.dp)
            .clip(RoundedCornerShape(100.dp))
            .background(if (isSelected) color.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .border(
                width = 1.dp,
                color = if (isSelected) color else PolishBorder.copy(alpha = 0.5f),
                shape = RoundedCornerShape(100.dp)
            )
            .clickable { onSelect() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (isSelected) color else PolishTextSecondary
        )
    }
}

@Composable
fun ToolButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.size(32.dp).background(MediumPurple.copy(alpha = 0.1f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MediumPurple, modifier = Modifier.size(16.dp))
            }
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
        }
    }
}

@Composable
fun SuccessCheckmark(color: Color) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, animationSpec = tween(1000, easing = FastOutSlowInEasing))
    }
    
    Canvas(modifier = Modifier.size(80.dp)) {
        drawCircle(color = color, style = Stroke(width = 2.dp.toPx()), alpha = 0.2f)
        
        val path = Path().apply {
            moveTo(size.width * 0.25f, size.height * 0.5f)
            lineTo(size.width * 0.45f, size.height * 0.7f)
            lineTo(size.width * 0.75f, size.height * 0.35f)
        }
        val pathMeasure = PathMeasure()
        pathMeasure.setPath(path, false)
        val drawPath = Path()
        pathMeasure.getSegment(0f, progress.value * pathMeasure.length, drawPath, true)
        
        drawPath(path = drawPath, color = color, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
    }
}
