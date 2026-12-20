package id.kasaku.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.kasaku.app.ui.theme.MemphisTheme
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

data class MemphisPieSlice(
    val id: String,
    val label: String,
    val amount: Long,
    val color: Color,
    val shapeKey: String = "other",
)

data class ComputedPieSlice(
    val id: String,
    val label: String,
    val amount: Long,
    val percent: Int,
    val startAngle: Float,
    val sweepAngle: Float,
    val color: Color,
    val shapeKey: String,
)

fun computePieSlices(
    slices: List<MemphisPieSlice>,
    otherLabel: String,
    otherColor: Color,
    maxVisibleSlices: Int = 4,
): List<ComputedPieSlice> {
    val positive = slices.filter { it.amount > 0L }.sortedByDescending { it.amount }
    if (positive.isEmpty()) return emptyList()

    val grouped: List<MemphisPieSlice> = if (positive.size <= maxVisibleSlices) {
        positive
    } else {
        val top = positive.take(maxVisibleSlices - 1)
        val restAmount = positive.drop(maxVisibleSlices - 1).sumOf { it.amount }
        top + MemphisPieSlice(
            id = "__other__",
            label = otherLabel,
            amount = restAmount,
            color = otherColor,
            shapeKey = "other",
        )
    }

    val total = grouped.sumOf { it.amount }.coerceAtLeast(1L)
    val rawPercents = grouped.map { (it.amount * 100.0 / total).roundToInt().coerceAtLeast(1) }.toMutableList()
    val pctDiff = 100 - rawPercents.sum()
    if (pctDiff != 0 && rawPercents.isNotEmpty()) {
        rawPercents[0] = (rawPercents[0] + pctDiff).coerceAtLeast(1)
    }

    var cursorAngle = -90f
    return grouped.mapIndexed { index, slice ->
        val sweep = if (index == grouped.lastIndex) {
            (270f - cursorAngle).coerceAtLeast(0f)
        } else {
            (slice.amount.toFloat() / total.toFloat()) * 360f
        }
        val computed = ComputedPieSlice(
            id = slice.id,
            label = slice.label,
            amount = slice.amount,
            percent = rawPercents[index],
            startAngle = cursorAngle,
            sweepAngle = sweep,
            color = slice.color,
            shapeKey = slice.shapeKey,
        )
        cursorAngle += sweep
        computed
    }
}

@Composable
fun MemphisPieChart(
    slices: List<MemphisPieSlice>,
    otherLabel: String,
    emptyLabel: String,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    val reducedMotion = rememberReducedMotion()
    val computed = remember(slices, otherLabel, colors.periwinkle) {
        computePieSlices(
            slices = slices,
            otherLabel = otherLabel,
            otherColor = colors.periwinkle,
            maxVisibleSlices = 4,
        )
    }

    if (computed.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(120.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = emptyLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedInk,
            )
        }
        return
    }

    var selectedId by remember(computed) { mutableStateOf<String?>(null) }
    var entered by remember(computed) { mutableStateOf(reducedMotion) }
    LaunchedEffect(computed, reducedMotion) {
        if (!reducedMotion) {
            entered = true
        }
    }

    val sweepProgress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessLow,
            )
        },
        label = "pieSweepProgress",
    )

    val totalAmount = remember(computed) { computed.sumOf { it.amount } }
    val activeSlice = remember(computed, selectedId) {
        computed.firstOrNull { it.id == selectedId }
    }
    val centerAmount = activeSlice?.amount ?: totalAmount
    val centerCaption = activeSlice?.let { "${it.label} ${it.percent}%" }
        ?: "${computed.first().label} ${computed.first().percent}%"

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier.size(146.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .size(146.dp)
                    .pointerInput(computed) {
                        detectTapGestures { tapOffset ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = tapOffset.x - cx
                            val dy = tapOffset.y - cy
                            val dist = hypot(dx, dy)
                            val outerR = minOf(cx, cy) - 4.dp.toPx()
                            val innerR = outerR * 0.48f
                            if (dist in innerR..outerR) {
                                var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                if (deg < -90f) deg += 360f
                                val hit = computed.firstOrNull { s ->
                                    deg >= s.startAngle && deg <= s.startAngle + s.sweepAngle
                                }
                                if (hit != null) {
                                    selectedId = if (selectedId == hit.id) null else hit.id
                                }
                            } else {
                                selectedId = null
                            }
                        }
                    },
            ) {
                val borderPx = 2.dp.toPx()
                val shadowPx = 3.dp.toPx()
                val maxR = minOf(size.width, size.height) / 2f - shadowPx - 4.dp.toPx()
                val innerR = maxR * 0.54f
                val cx = size.width / 2f
                val cy = size.height / 2f

                // Hard offset Memphis shadow beneath donut
                drawCircle(
                    color = colors.shadow,
                    radius = maxR,
                    center = Offset(cx + shadowPx, cy + shadowPx),
                )

                val factor = sweepProgress.coerceIn(0f, 1f)
                computed.forEach { slice ->
                    val isSelected = slice.id == selectedId
                    val popOffset = if (isSelected) 3.dp.toPx() else 0f
                    val midAngleRad = Math.toRadians((slice.startAngle + slice.sweepAngle / 2f).toDouble())
                    val sliceCx = cx + (popOffset * cos(midAngleRad)).toFloat()
                    val sliceCy = cy + (popOffset * sin(midAngleRad)).toFloat()
                    val arcSize = Size(maxR * 2f, maxR * 2f)
                    val topLeft = Offset(sliceCx - maxR, sliceCy - maxR)
                    val animatedSweep = (slice.sweepAngle * factor).coerceAtLeast(0.5f)

                    drawArc(
                        color = slice.color,
                        startAngle = slice.startAngle,
                        sweepAngle = animatedSweep,
                        useCenter = true,
                        topLeft = topLeft,
                        size = arcSize,
                    )
                    drawArc(
                        color = colors.border,
                        startAngle = slice.startAngle,
                        sweepAngle = animatedSweep,
                        useCenter = true,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = borderPx, cap = StrokeCap.Round),
                    )
                }

                // Donut center hole matching card surface + crisp border
                drawCircle(
                    color = colors.surface,
                    radius = innerR,
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = colors.border,
                    radius = innerR,
                    center = Offset(cx, cy),
                    style = Stroke(width = borderPx),
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedRupiahText(
                    amount = centerAmount,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                )
                AnimatedContent(
                    targetState = centerCaption,
                    transitionSpec = {
                        memphisFadeThroughEnter(reducedMotion) togetherWith
                            memphisFadeThroughExit(reducedMotion)
                    },
                    label = "pieCenterCaption",
                ) { caption ->
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.mutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            computed.forEach { slice ->
                val isSelected = slice.id == selectedId
                val pillBg = if (isSelected) slice.color else colors.surfaceElevated
                val pillInk = if (isSelected) colors.onMemphisAccent else colors.ink
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(pillBg)
                        .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
                        .clickable {
                            selectedId = if (isSelected) null else slice.id
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Canvas(modifier = Modifier.size(10.dp)) {
                        val s = size.minDimension
                        when (slice.shapeKey) {
                            "circle" -> {
                                drawCircle(color = slice.color, radius = s / 2f)
                                drawCircle(color = colors.border, radius = s / 2f, style = Stroke(1.2.dp.toPx()))
                            }
                            "triangle" -> {
                                val p = Path().apply {
                                    moveTo(s / 2f, 0f)
                                    lineTo(s, s)
                                    lineTo(0f, s)
                                    close()
                                }
                                drawPath(p, slice.color)
                                drawPath(p, colors.border, style = Stroke(1.2.dp.toPx()))
                            }
                            "diamond" -> {
                                val p = Path().apply {
                                    moveTo(s / 2f, 0f)
                                    lineTo(s, s / 2f)
                                    lineTo(s / 2f, s)
                                    lineTo(0f, s / 2f)
                                    close()
                                }
                                drawPath(p, slice.color)
                                drawPath(p, colors.border, style = Stroke(1.2.dp.toPx()))
                            }
                            else -> {
                                drawRect(color = slice.color)
                                drawRect(color = colors.border, style = Stroke(1.2.dp.toPx()))
                            }
                        }
                    }
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        ),
                        color = pillInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${slice.percent}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = pillInk,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
