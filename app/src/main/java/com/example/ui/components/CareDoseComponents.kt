package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.MedicationForm

fun parseHexColor(hex: String, fallback: Color = Color(0xFF0F6B66)): Color {
    return try {
        val cleaned = hex.removePrefix("#")
        val value = cleaned.toLong(16)
        when (cleaned.length) {
            6 -> Color(0xFF000000L or value)
            8 -> Color(value)
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}

@Composable
fun MedicationShapeBadge(
    form: MedicationForm,
    colorHex: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val pillColor = parseHexColor(colorHex)
    val bgTint = pillColor.copy(alpha = 0.14f)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgTint),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.56f)) {
            val w = this.size.width
            val h = this.size.height
            when (form) {
                MedicationForm.CAPSULE -> {
                    rotate(-35f) {
                        val capW = w * 0.9f
                        val capH = h * 0.44f
                        val left = (w - capW) / 2f
                        val top = (h - capH) / 2f
                        drawRoundRect(
                            color = pillColor,
                            topLeft = Offset(left, top),
                            size = Size(capW, capH),
                            cornerRadius = CornerRadius(capH / 2f, capH / 2f)
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.55f),
                            topLeft = Offset(left + capW * 0.5f, top),
                            size = Size(capW * 0.5f, capH),
                            cornerRadius = CornerRadius(capH / 2f, capH / 2f)
                        )
                    }
                }
                MedicationForm.TABLET -> {
                    val r = minOf(w, h) * 0.42f
                    drawCircle(color = pillColor, radius = r)
                    drawLine(
                        color = Color.White.copy(alpha = 0.7f),
                        start = Offset(center.x - r * 0.6f, center.y - r * 0.25f),
                        end = Offset(center.x + r * 0.6f, center.y + r * 0.25f),
                        strokeWidth = 2.5f,
                        cap = StrokeCap.Round
                    )
                }
                MedicationForm.SYRUP -> {
                    drawRoundRect(
                        color = pillColor,
                        topLeft = Offset(w * 0.25f, h * 0.28f),
                        size = Size(w * 0.5f, h * 0.64f),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                    drawRoundRect(
                        color = pillColor.copy(alpha = 0.7f),
                        topLeft = Offset(w * 0.36f, h * 0.1f),
                        size = Size(w * 0.28f, h * 0.2f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
                MedicationForm.DROPS -> {
                    val drop = Path().apply {
                        moveTo(w / 2f, h * 0.1f)
                        cubicTo(w * 0.85f, h * 0.5f, w * 0.85f, h * 0.88f, w / 2f, h * 0.9f)
                        cubicTo(w * 0.15f, h * 0.88f, w * 0.15f, h * 0.5f, w / 2f, h * 0.1f)
                        close()
                    }
                    drawPath(drop, color = pillColor)
                }
                MedicationForm.INJECTION -> {
                    rotate(-40f) {
                        drawRoundRect(
                            color = pillColor,
                            topLeft = Offset(w * 0.2f, h * 0.36f),
                            size = Size(w * 0.54f, h * 0.28f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                        drawLine(
                            color = pillColor,
                            start = Offset(w * 0.74f, h * 0.5f),
                            end = Offset(w * 0.95f, h * 0.5f),
                            strokeWidth = 3f,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = pillColor,
                            start = Offset(w * 0.08f, h * 0.5f),
                            end = Offset(w * 0.2f, h * 0.5f),
                            strokeWidth = 4f
                        )
                    }
                }
                MedicationForm.INHALER -> {
                    drawRoundRect(
                        color = pillColor,
                        topLeft = Offset(w * 0.35f, h * 0.12f),
                        size = Size(w * 0.34f, h * 0.68f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    drawRoundRect(
                        color = pillColor,
                        topLeft = Offset(w * 0.35f, h * 0.58f),
                        size = Size(w * 0.54f, h * 0.26f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
                MedicationForm.CREAM -> {
                    drawRoundRect(
                        color = pillColor,
                        topLeft = Offset(w * 0.24f, h * 0.24f),
                        size = Size(w * 0.52f, h * 0.58f),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                    drawRoundRect(
                        color = pillColor.copy(alpha = 0.6f),
                        topLeft = Offset(w * 0.38f, h * 0.8f),
                        size = Size(w * 0.24f, h * 0.12f),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }
            }
        }
    }
}

@Composable
fun AdherenceRing(
    takenCount: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
    size: Dp = 76.dp
) {
    val progress = if (totalCount > 0) takenCount.toFloat() / totalCount.toFloat() else 0f
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(),
        label = "adherence_ring"
    )
    val trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f)
    val activeColor = MaterialTheme.colorScheme.onPrimary

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = 7.dp.toPx()
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = activeColor,
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (totalCount == 0) "0%" else "${(animated * 100).toInt()}%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Text(
                text = "$takenCount/$totalCount",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
            )
        }
    }
}
