package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun SuccessAnimation(
    text: String,
    color: Color,
    onAnimationFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }
    val circleAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        circleAlpha.animateTo(1f, animationSpec = tween(400))
        progress.animateTo(1f, animationSpec = tween(600))
        delay(1200)
        onAnimationFinished()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Transparent) // Rely on blur on the card
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.Center) {
                // Outline Circle (Unfilled)
                Canvas(modifier = Modifier.size(100.dp)) {
                    drawCircle(
                        color = color,
                        radius = size.minDimension / 2 - 4.dp.toPx(),
                        style = Stroke(width = 4.dp.toPx()),
                        alpha = circleAlpha.value
                    )
                }

                // Animated Checkmark
                Canvas(modifier = Modifier.size(60.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.25f, size.height * 0.5f)
                        lineTo(size.width * 0.45f, size.height * 0.7f)
                        lineTo(size.width * 0.75f, size.height * 0.35f)
                    }

                    val pathMeasure = PathMeasure()
                    pathMeasure.setPath(path, false)
                    val totalLength = pathMeasure.length
                    
                    val drawPath = Path()
                    pathMeasure.getSegment(0f, totalLength * progress.value, drawPath, true)

                    drawPath(
                        path = drawPath,
                        color = color,
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(20.dp))
            
            Text(
                text = text,
                color = color,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
        }
    }
}
