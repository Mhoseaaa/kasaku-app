package id.kasaku.app.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.ui.theme.MemphisTheme
import id.kasaku.app.ui.theme.defaultMemphisContentColorFor
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun rememberReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

@Composable
internal fun rememberPressShiftProgress(
    isPressed: Boolean,
    reducedMotion: Boolean,
): Float {
    if (reducedMotion) return if (isPressed) 1f else 0f
    val animated by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "memphisPress",
    )
    return animated
}

internal fun Modifier.memphisHardBorderAndShadow(
    containerColor: Color,
    borderColor: Color,
    shadowColor: Color,
    cornerRadius: Dp,
    borderWidth: Dp = 2.dp,
    shadowOffset: Dp = 3.dp,
    pressProgress: Float = 0f,
): Modifier = this
    .padding(end = shadowOffset, bottom = shadowOffset)
    .drawBehind {
        val shadowPx = shadowOffset.toPx()
        val borderPx = borderWidth.toPx()
        val halfBorder = borderPx / 2f
        val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
        val corner = CornerRadius(radiusPx, radiusPx)
        val shiftPx = (shadowPx * 0.75f) * pressProgress

        drawRoundRect(
            color = shadowColor,
            topLeft = Offset(shadowPx, shadowPx),
            size = size,
            cornerRadius = corner,
        )
        drawRoundRect(
            color = containerColor,
            topLeft = Offset(shiftPx, shiftPx),
            size = size,
            cornerRadius = corner,
        )
        if (borderPx > 0f && size.width > borderPx && size.height > borderPx) {
            drawRoundRect(
                color = borderColor,
                topLeft = Offset(shiftPx + halfBorder, shiftPx + halfBorder),
                size = Size(size.width - borderPx, size.height - borderPx),
                cornerRadius = CornerRadius(
                    (radiusPx - halfBorder).coerceAtLeast(0f),
                    (radiusPx - halfBorder).coerceAtLeast(0f),
                ),
                style = Stroke(width = borderPx),
            )
        }
    }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MemphisCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MemphisTheme.colors.surface,
    contentColor: Color = defaultMemphisContentColorFor(containerColor, MemphisTheme.colors),
    borderColor: Color = MemphisTheme.colors.border,
    shadowColor: Color = MemphisTheme.colors.shadow,
    cornerRadius: Dp = 18.dp,
    borderWidth: Dp = 2.dp,
    shadowOffset: Dp = 3.dp,
    showDots: Boolean = false,
    dotsColor: Color = contentColor.copy(alpha = 0.28f),
    accentStripeColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress = if (onClick != null || onLongClick != null) {
        rememberPressShiftProgress(isPressed = isPressed, reducedMotion = reducedMotion)
    } else {
        0f
    }

    val clickableModifier = if (onClick != null || onLongClick != null) {
        Modifier
            .defaultMinSize(minHeight = 48.dp)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick ?: {},
                        onLongClick = onLongClick,
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick!!,
                    )
                },
            )
    } else {
        Modifier
    }

    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .then(clickableModifier)
            .memphisHardBorderAndShadow(
                containerColor = containerColor,
                borderColor = borderColor,
                shadowColor = shadowColor,
                cornerRadius = cornerRadius,
                borderWidth = borderWidth,
                shadowOffset = shadowOffset,
                pressProgress = pressProgress,
            ),
        propagateMinConstraints = true,
    ) {
        Column(
            modifier = Modifier
                .graphicsLayer {
                    val shiftPx = (shadowOffset.toPx() * 0.75f) * pressProgress
                    translationX = shiftPx
                    translationY = shiftPx
                }
                .clip(shape)
                .drawBehind {
                    if (showDots) {
                        val dotRadius = 2.dp.toPx()
                        val gap = 7.dp.toPx()
                        val startX = size.width - 14.dp.toPx() - gap * 2f
                        val startY = 12.dp.toPx() + if (accentStripeColor != null) 8.dp.toPx() else 0f
                        for (row in 0 until 3) {
                            for (col in 0 until 3) {
                                drawCircle(
                                    color = dotsColor,
                                    radius = dotRadius,
                                    center = Offset(startX + col * gap, startY + row * gap),
                                )
                            }
                        }
                    }
                },
        ) {
            if (accentStripeColor != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(accentStripeColor),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(borderWidth)
                        .background(borderColor),
                )
            }
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Column(
                    modifier = Modifier.padding(contentPadding),
                    content = content,
                )
            }
        }
    }
}

@Composable
fun MemphisButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MemphisTheme.colors.yellow,
    contentColor: Color = MemphisTheme.colors.onMemphisAccent,
    borderColor: Color = MemphisTheme.colors.border,
    shadowColor: Color = MemphisTheme.colors.shadow,
    cornerRadius: Dp = 14.dp,
    borderWidth: Dp = 2.dp,
    shadowOffset: Dp = 3.dp,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MemphisTheme.colors
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress = rememberPressShiftProgress(
        isPressed = enabled && isPressed,
        reducedMotion = reducedMotion,
    )

    val effectiveContainer = if (enabled) containerColor else colors.surfaceElevated
    val effectiveContent = if (enabled) contentColor else colors.mutedInk
    val effectiveBorder = if (enabled) borderColor else colors.border.copy(alpha = 0.5f)
    val effectiveShadow = if (enabled) shadowColor else shadowColor.copy(alpha = 0.4f)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .memphisHardBorderAndShadow(
                containerColor = effectiveContainer,
                borderColor = effectiveBorder,
                shadowColor = effectiveShadow,
                cornerRadius = cornerRadius,
                borderWidth = borderWidth,
                shadowOffset = shadowOffset,
                pressProgress = pressProgress,
            ),
        contentAlignment = Alignment.Center,
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(LocalContentColor provides effectiveContent) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                Row(
                    modifier = Modifier
                        .graphicsLayer {
                            val shiftPx = (shadowOffset.toPx() * 0.75f) * pressProgress
                            translationX = shiftPx
                            translationY = shiftPx
                        }
                        .padding(contentPadding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

@Composable
fun MemphisChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    selectedColor: Color = MemphisTheme.colors.yellow,
    unselectedColor: Color = MemphisTheme.colors.surface,
    leadingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = MemphisTheme.colors
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress = rememberPressShiftProgress(
        isPressed = enabled && isPressed,
        reducedMotion = reducedMotion,
    )
    var wasSelected by remember { mutableStateOf(selected) }
    val selectionPop = remember { Animatable(1f) }
    LaunchedEffect(selected, reducedMotion) {
        if (!reducedMotion && !wasSelected && selected) {
            selectionPop.snapTo(1f)
            selectionPop.animateTo(1.05f, tween(90))
            selectionPop.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium))
        } else if (reducedMotion) {
            selectionPop.snapTo(1f)
        }
        wasSelected = selected
    }

    val targetContainer = when {
        !enabled -> colors.surfaceElevated
        selected -> selectedColor
        else -> unselectedColor
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 160),
        label = "chipBg",
    )
    val contentColor = when {
        !enabled -> colors.mutedInk
        selected -> defaultMemphisContentColorFor(selectedColor, colors)
        else -> colors.ink
    }
    val shadowOffset = if (selected) 2.dp else 1.dp

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .graphicsLayer {
                scaleX = selectionPop.value
                scaleY = selectionPop.value
            }
            .semantics {
                this.selected = selected
                this.role = Role.Button
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .memphisHardBorderAndShadow(
                containerColor = containerColor,
                borderColor = colors.border,
                shadowColor = colors.shadow,
                cornerRadius = 24.dp,
                borderWidth = 2.dp,
                shadowOffset = shadowOffset,
                pressProgress = pressProgress,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Row(
                modifier = Modifier
                    .graphicsLayer {
                        val shiftPx = (shadowOffset.toPx() * 0.75f) * pressProgress
                        translationX = shiftPx
                        translationY = shiftPx
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

data class MemphisSwitchOption<T>(
    val value: T,
    val label: String,
    val activeColor: Color,
)

@Composable
fun MemphisPillSwitch(
    selected: BookKind,
    onSelect: (BookKind) -> Unit,
    modifier: Modifier = Modifier,
    personalLabel: String = "Pribadi",
    businessLabel: String = "Usaha",
) {
    val colors = MemphisTheme.colors
    val options = remember(personalLabel, businessLabel, colors.yellow, colors.teal) {
        listOf(
            MemphisSwitchOption(
                value = BookKind.PERSONAL,
                label = personalLabel,
                activeColor = colors.yellow,
            ),
            MemphisSwitchOption(
                value = BookKind.BUSINESS,
                label = businessLabel,
                activeColor = colors.teal,
            ),
        )
    }
    MemphisPillSwitch(
        selected = selected,
        options = options,
        onSelect = onSelect,
        modifier = modifier,
    )
}

@Composable
fun <T> MemphisPillSwitch(
    selected: T,
    options: List<MemphisSwitchOption<T>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    val reducedMotion = rememberReducedMotion()
    val selectedIndex = options.indexOfFirst { it.value == selected }.coerceAtLeast(0)
    val activeThumbColor = options.getOrNull(selectedIndex)?.activeColor ?: colors.yellow
    val animatedThumbColor by animateColorAsState(
        targetValue = activeThumbColor,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 200),
        label = "pillThumbColor",
    )

    BoxWithConstraints(
        modifier = modifier
            .memphisHardBorderAndShadow(
                containerColor = colors.surface,
                borderColor = colors.border,
                shadowColor = colors.shadow,
                cornerRadius = 28.dp,
                borderWidth = 2.dp,
                shadowOffset = 2.dp,
            )
            .padding(3.dp),
    ) {
        val gap = 4.dp
        val count = options.size.coerceAtLeast(1)
        val segmentWidth = ((maxWidth - gap * (count - 1)) / count).coerceAtLeast(0.dp)
        val segmentStep = segmentWidth + gap
        val thumbOffsetX by animateDpAsState(
            targetValue = segmentStep * selectedIndex,
            animationSpec = if (reducedMotion) {
                snap()
            } else {
                spring(
                    dampingRatio = 0.74f,
                    stiffness = Spring.StiffnessMediumLow,
                )
            },
            label = "pillThumbOffset",
        )

        if (options.isNotEmpty() && segmentWidth > 0.dp) {
            Box(
                modifier = Modifier
                    .matchParentSize(),
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer { translationX = thumbOffsetX.toPx() }
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                        .background(animatedThumbColor, RoundedCornerShape(24.dp))
                        .drawBehind {
                            val borderPx = 2.dp.toPx()
                            val half = borderPx / 2f
                            val r = (size.height / 2f - half).coerceAtLeast(0f)
                            drawRoundRect(
                                color = colors.border,
                                topLeft = Offset(half, half),
                                size = Size(size.width - borderPx, size.height - borderPx),
                                cornerRadius = CornerRadius(r, r),
                                style = Stroke(width = borderPx),
                            )
                        },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            options.forEach { option ->
                val isSelected = option.value == selected
                val colorSpec = if (reducedMotion) snap<Color>() else tween<Color>(durationMillis = 180)
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) colors.onMemphisAccent else colors.mutedInk,
                    animationSpec = colorSpec,
                    label = "pillSwitchText",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .semantics {
                            this.selected = isSelected
                            this.role = Role.Tab
                        }
                        .clickable { onSelect(option.value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = option.label,
                        color = textColor,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

internal fun memphisBookKindTransition(
    reducedMotion: Boolean,
): AnimatedContentTransitionScope<BookKind>.() -> ContentTransform = {
    if (reducedMotion) {
        fadeIn(tween(durationMillis = 90)) togetherWith fadeOut(tween(durationMillis = 90))
    } else if (targetState == BookKind.BUSINESS && initialState == BookKind.PERSONAL) {
        (slideInHorizontally(tween(durationMillis = 220)) { it / 5 } +
            fadeIn(tween(durationMillis = 220))) togetherWith
            (slideOutHorizontally(tween(durationMillis = 220)) { -it / 5 } +
                fadeOut(tween(durationMillis = 180)))
    } else {
        (slideInHorizontally(tween(durationMillis = 220)) { -it / 5 } +
            fadeIn(tween(durationMillis = 220))) togetherWith
            (slideOutHorizontally(tween(durationMillis = 220)) { it / 5 } +
                fadeOut(tween(durationMillis = 180)))
    }
}

@Composable
fun MemphisSquiggle(
    modifier: Modifier = Modifier,
    color: Color = MemphisTheme.colors.coral,
    strokeWidth: Dp = 2.dp,
    amplitude: Dp = 4.dp,
    wavelength: Dp = 16.dp,
    zigZag: Boolean = false,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(amplitude * 2 + strokeWidth + 4.dp),
    ) {
        val strokePx = strokeWidth.toPx()
        val ampPx = amplitude.toPx()
        val wavePx = wavelength.toPx().coerceAtLeast(4f)
        val midY = size.height / 2f
        val startX = strokePx
        val endX = (size.width - strokePx).coerceAtLeast(startX + 1f)

        val path = Path().apply {
            moveTo(startX, midY)
            if (zigZag) {
                val halfWave = wavePx / 2f
                var x = startX
                var sign = -1f
                while (x + halfWave <= endX) {
                    val nextX = x + halfWave
                    val midX = (x + nextX) / 2f
                    lineTo(midX, midY + sign * ampPx)
                    lineTo(nextX, midY)
                    x = nextX
                    sign *= -1f
                }
                if (x < endX) {
                    lineTo(endX, midY + sign * ampPx * ((endX - x) / halfWave))
                }
            } else {
                val step = 3.dp.toPx().coerceAtLeast(2f)
                var x = startX
                while (x <= endX) {
                    val phase = ((x - startX) / wavePx) * (2.0 * PI)
                    val y = midY + (sin(phase) * ampPx).toFloat()
                    lineTo(x, y)
                    x += step
                }
                val lastDrawnX = x - step
                if (lastDrawnX < endX) {
                    val endPhase = ((endX - startX) / wavePx) * (2.0 * PI)
                    lineTo(endX, midY + (sin(endPhase) * ampPx).toFloat())
                }
            }
        }

        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = strokePx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

data class MemphisBarEntry(
    val label: String,
    val value: Long,
    val color: Color,
    val valueLabel: String? = null,
)

@Composable
fun MemphisBarChart(
    entries: List<MemphisBarEntry>,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 132.dp,
    emptyLabel: String = "Belum ada data",
) {
    val colors = MemphisTheme.colors
    if (entries.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(chartHeight),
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

    val maxValue = entries.maxOf { it.value.coerceAtLeast(0L) }.coerceAtLeast(1L)
    val hasTopLabels = entries.any { !it.valueLabel.isNullOrBlank() }
    val reducedMotion = rememberReducedMotion()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            entries.forEachIndexed { index, entry ->
                val targetFraction = (entry.value.coerceAtLeast(0L).toFloat() / maxValue.toFloat())
                    .coerceIn(0f, 1f)
                var entered by remember(entries.size) { mutableStateOf(reducedMotion) }
                LaunchedEffect(entries.size, reducedMotion) {
                    if (!reducedMotion && !entered) {
                        delay(minOf(index, 6) * 30L)
                        entered = true
                    }
                }
                val animatedFraction by animateFloatAsState(
                    targetValue = if (entered) targetFraction else 0f,
                    animationSpec = if (reducedMotion) {
                        snap()
                    } else {
                        spring(
                            dampingRatio = 0.76f,
                            stiffness = Spring.StiffnessMediumLow,
                        )
                    },
                    label = "barFraction_$index",
                )
                val fraction = animatedFraction.coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    if (hasTopLabels) {
                        Text(
                            text = entry.valueLabel.orEmpty(),
                            style = MemphisTheme.numericTypography.amountCaption,
                            color = colors.mutedInk,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .fillMaxHeight(),
                        ) {
                            val borderPx = 2.dp.toPx()
                            val shadowPx = 2.dp.toPx()
                            val w = (size.width - shadowPx).coerceAtLeast(0f)
                            val maxDrawH = (size.height - shadowPx).coerceAtLeast(0f)
                            if (w <= 0f || maxDrawH <= 0f) return@Canvas

                            val minBarH = minOf(borderPx * 2f, maxDrawH)
                            val h = (maxDrawH * fraction.coerceAtLeast(0.06f)).coerceIn(minBarH, maxDrawH)
                            val barTop = (maxDrawH - h).coerceAtLeast(0f)
                            val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                            drawRoundRect(
                                color = colors.shadow,
                                topLeft = Offset(shadowPx, barTop + shadowPx),
                                size = Size(w, h),
                                cornerRadius = radius,
                            )
                            drawRoundRect(
                                color = entry.color,
                                topLeft = Offset(0f, barTop),
                                size = Size(w, h),
                                cornerRadius = radius,
                            )
                            drawRoundRect(
                                color = colors.border,
                                topLeft = Offset(borderPx / 2f, barTop + borderPx / 2f),
                                size = Size((w - borderPx).coerceAtLeast(0f), (h - borderPx).coerceAtLeast(0f)),
                                cornerRadius = radius,
                                style = Stroke(width = borderPx),
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(colors.border),
        )
        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            entries.forEach { entry ->
                Text(
                    text = entry.label,
                    modifier = Modifier.weight(1f),
                    style = MemphisTheme.numericTypography.amountCaption,
                    color = colors.mutedInk,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun MemphisProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    fillColor: Color = MemphisTheme.colors.teal,
    trackColor: Color = MemphisTheme.colors.surfaceElevated,
    borderColor: Color = MemphisTheme.colors.border,
    height: Dp = 16.dp,
) {
    val reducedMotion = rememberReducedMotion()
    val targetClamped = progress.coerceIn(0f, 1f)
    val clamped by animateFloatAsState(
        targetValue = targetClamped,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = 0.8f,
                stiffness = Spring.StiffnessMediumLow,
            )
        },
        label = "memphisProgress",
    )
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
            },
    ) {
        val borderPx = 2.dp.toPx()
        val halfBorder = borderPx / 2f
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        val pillPath = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(Offset.Zero, size),
                    cornerRadius = radius,
                ),
            )
        }

        drawRoundRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = radius,
        )

        if (clamped > 0f) {
            val fillWidth = (size.width * clamped).coerceIn(0f, size.width)
            withTransform({ clipPath(pillPath) }) {
                drawRect(
                    color = fillColor,
                    topLeft = Offset.Zero,
                    size = Size(fillWidth, size.height),
                )
                if (clamped < 0.995f && fillWidth > borderPx) {
                    drawLine(
                        color = borderColor,
                        start = Offset(fillWidth - halfBorder, halfBorder),
                        end = Offset(fillWidth - halfBorder, size.height - halfBorder),
                        strokeWidth = borderPx,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        drawRoundRect(
            color = borderColor,
            topLeft = Offset(halfBorder, halfBorder),
            size = Size((size.width - borderPx).coerceAtLeast(0f), (size.height - borderPx).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(
                (size.height / 2f - halfBorder).coerceAtLeast(0f),
                (size.height / 2f - halfBorder).coerceAtLeast(0f),
            ),
            style = Stroke(width = borderPx),
        )
    }
}

@Composable
fun memphisDestructiveInk(): Color {
    val colors = MemphisTheme.colors
    return if (colors.isDark) colors.coral else Color(0xFFA81B48)
}

@Composable
fun memphisTextFieldColors(
    containerColor: Color = MemphisTheme.colors.surface,
) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MemphisTheme.colors.border,
    unfocusedBorderColor = MemphisTheme.colors.border,
    focusedContainerColor = containerColor,
    unfocusedContainerColor = containerColor,
    focusedTextColor = MemphisTheme.colors.ink,
    unfocusedTextColor = MemphisTheme.colors.ink,
    focusedLabelColor = MemphisTheme.colors.ink,
    unfocusedLabelColor = MemphisTheme.colors.mutedInk,
)
