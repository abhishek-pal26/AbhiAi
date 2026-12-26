package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DeepIndigo
import com.example.ui.theme.PlusJakartaSans
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftCyan

@Composable
fun AbhiFlowLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    animated: Boolean = false
) {
    val transition = rememberInfiniteTransition(label = "logo_flow")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flow_phase"
    )
    val shift = if (animated) phase * 0.25f else 0f

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeMain = w * 0.17f

        // Lower flowing curved ribbon in Deep Indigo
        val crossPath = Path().apply {
            moveTo(w * 0.24f, h * 0.72f)
            cubicTo(
                w * 0.36f, h * (0.48f - shift * 0.12f),
                w * 0.68f, h * 0.45f,
                w * 0.80f, h * 0.78f
            )
        }
        drawPath(
            path = crossPath,
            brush = Brush.linearGradient(
                colors = listOf(DeepIndigo, RoyalBlue),
                start = Offset(w * 0.2f, h * 0.75f),
                end = Offset(w * 0.85f, h * 0.75f)
            ),
            style = Stroke(width = strokeMain * 0.92f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Primary flowing 'A' arch in Royal Blue -> Soft Cyan
        val archPath = Path().apply {
            moveTo(w * 0.18f, h * 0.80f)
            cubicTo(
                w * 0.32f, h * 0.40f,
                w * 0.40f, h * 0.14f,
                w * 0.52f, h * 0.16f
            )
            cubicTo(
                w * 0.64f, h * 0.18f,
                w * 0.72f, h * 0.46f,
                w * 0.82f, h * 0.78f
            )
        }
        drawPath(
            path = archPath,
            brush = Brush.linearGradient(
                colors = if (animated) {
                    listOf(RoyalBlue, SoftCyan, RoyalBlue)
                } else {
                    listOf(RoyalBlue, SoftCyan)
                },
                start = Offset(w * 0.15f, h * 0.8f),
                end = Offset(w * (0.85f - shift * 0.2f), h * 0.15f)
            ),
            style = Stroke(width = strokeMain, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun AbhiFlowWordmark(
    modifier: Modifier = Modifier,
    logoSize: Dp = 28.dp,
    fontSizeSp: Int = 18
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        AbhiFlowLogoMark(size = logoSize)
        val wordmark = buildAnnotatedString {
            withStyle(
                SpanStyle(
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            ) {
                append("Abhi")
            }
            withStyle(
                SpanStyle(
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Bold,
                    brush = Brush.linearGradient(listOf(RoyalBlue, SoftCyan))
                )
            ) {
                append("Flow")
            }
            withStyle(
                SpanStyle(
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = (fontSizeSp - 4).sp
                )
            ) {
                append(" AI")
            }
        }
        Text(
            text = wordmark,
            fontSize = fontSizeSp.sp,
            letterSpacing = (-0.3).sp
        )
    }
}
