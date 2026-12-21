package id.kasaku.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.ui.theme.MemphisTheme
import kotlin.math.roundToLong

object MemphisMotionSpecs {
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val TactileSpring = spring<Float>(
        dampingRatio = 0.74f,
        stiffness = Spring.StiffnessMediumLow,
    )
}

fun memphisFadeThroughEnter(reducedMotion: Boolean): EnterTransition {
    if (reducedMotion) return fadeIn(tween(90))
    return fadeIn(
        animationSpec = tween(
            durationMillis = 210,
            delayMillis = 70,
            easing = MemphisMotionSpecs.EmphasizedDecelerate,
        ),
    ) + scaleIn(
        initialScale = 0.96f,
        animationSpec = tween(
            durationMillis = 210,
            delayMillis = 70,
            easing = MemphisMotionSpecs.EmphasizedDecelerate,
        ),
    )
}

fun memphisFadeThroughExit(reducedMotion: Boolean): ExitTransition {
    if (reducedMotion) return fadeOut(tween(90))
    return fadeOut(
        animationSpec = tween(
            durationMillis = 90,
            easing = MemphisMotionSpecs.EmphasizedAccelerate,
        ),
    )
}

fun memphisSharedAxisXEnter(
    forward: Boolean,
    reducedMotion: Boolean,
): EnterTransition {
    if (reducedMotion) return fadeIn(tween(90))
    return slideInHorizontally(
        animationSpec = tween(
            durationMillis = 200,
            delayMillis = 80,
            easing = MemphisMotionSpecs.EmphasizedDecelerate,
        ),
        initialOffsetX = { fullWidth -> if (forward) fullWidth / 5 else -fullWidth / 5 },
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = 200,
            delayMillis = 80,
            easing = MemphisMotionSpecs.EmphasizedDecelerate,
        ),
    )
}

fun memphisSharedAxisXExit(
    forward: Boolean,
    reducedMotion: Boolean,
): ExitTransition {
    if (reducedMotion) return fadeOut(tween(90))
    return slideOutHorizontally(
        animationSpec = tween(
            durationMillis = 80,
            easing = MemphisMotionSpecs.EmphasizedAccelerate,
        ),
        targetOffsetX = { fullWidth -> if (forward) -fullWidth / 6 else fullWidth / 6 },
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = 80,
            easing = MemphisMotionSpecs.EmphasizedAccelerate,
        ),
    )
}

fun memphisSharedAxisYEnter(
    forward: Boolean,
    reducedMotion: Boolean,
): EnterTransition {
    if (reducedMotion) return fadeIn(tween(90))
    return slideInVertically(
        animationSpec = tween(
            durationMillis = 200,
            delayMillis = 80,
            easing = MemphisMotionSpecs.EmphasizedDecelerate,
        ),
        initialOffsetY = { fullHeight -> if (forward) fullHeight / 8 else -fullHeight / 8 },
    ) + scaleIn(
        initialScale = 0.96f,
        animationSpec = tween(
            durationMillis = 200,
            delayMillis = 80,
            easing = MemphisMotionSpecs.EmphasizedDecelerate,
        ),
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = 200,
            delayMillis = 80,
            easing = MemphisMotionSpecs.EmphasizedDecelerate,
        ),
    )
}

fun memphisSharedAxisYExit(
    forward: Boolean,
    reducedMotion: Boolean,
): ExitTransition {
    if (reducedMotion) return fadeOut(tween(90))
    return slideOutVertically(
        animationSpec = tween(
            durationMillis = 80,
            easing = MemphisMotionSpecs.EmphasizedAccelerate,
        ),
        targetOffsetY = { fullHeight -> if (forward) -fullHeight / 8 else fullHeight / 8 },
    ) + scaleOut(
        targetScale = 0.97f,
        animationSpec = tween(
            durationMillis = 80,
            easing = MemphisMotionSpecs.EmphasizedAccelerate,
        ),
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = 80,
            easing = MemphisMotionSpecs.EmphasizedAccelerate,
        ),
    )
}

fun memphisClippedSizeTransform(): SizeTransform =
    SizeTransform(clip = true) { _, _ ->
        tween(
            durationMillis = 220,
            easing = MemphisMotionSpecs.EmphasizedDecelerate,
        )
    }

fun memphisModalSheetEnter(reducedMotion: Boolean): EnterTransition {
    if (reducedMotion) return fadeIn(tween(90))
    return slideInVertically(
        animationSpec = tween(
            durationMillis = 260,
            easing = MemphisMotionSpecs.EmphasizedDecelerate,
        ),
        initialOffsetY = { fullHeight -> fullHeight / 5 },
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = 160,
            easing = MemphisMotionSpecs.EmphasizedDecelerate,
        ),
    )
}

fun memphisModalSheetExit(reducedMotion: Boolean): ExitTransition {
    if (reducedMotion) return fadeOut(tween(90))
    return slideOutVertically(
        animationSpec = tween(
            durationMillis = 200,
            easing = MemphisMotionSpecs.EmphasizedAccelerate,
        ),
        targetOffsetY = { fullHeight -> fullHeight / 5 },
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = 150,
            easing = MemphisMotionSpecs.EmphasizedAccelerate,
        ),
    )
}

fun memphisModalBackdropExit(reducedMotion: Boolean): ExitTransition {
    if (reducedMotion) return fadeOut(tween(90))
    return fadeOut(
        animationSpec = tween(
            durationMillis = 200,
            easing = MemphisMotionSpecs.EmphasizedAccelerate,
        ),
        targetAlpha = 0.88f,
    )
}

fun memphisModalBackdropPopEnter(reducedMotion: Boolean): EnterTransition {
    if (reducedMotion) return fadeIn(tween(90))
    return fadeIn(
        animationSpec = tween(
            durationMillis = 180,
            easing = MemphisMotionSpecs.EmphasizedDecelerate,
        ),
        initialAlpha = 0.88f,
    )
}

@Composable
fun AnimatedRupiahText(
    amount: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MemphisTheme.numericTypography.amountCard,
    color: Color = MemphisTheme.colors.ink,
    prefix: String = "",
    maxLines: Int = 1,
) {
    val reducedMotion = rememberReducedMotion()
    val startAmount = androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(amount) }
    val targetAmount = androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(amount) }
    val progress = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    androidx.compose.runtime.LaunchedEffect(amount, reducedMotion) {
        if (reducedMotion || targetAmount.longValue == amount) {
            startAmount.longValue = amount
            targetAmount.longValue = amount
            progress.snapTo(1f)
        } else {
            val currentInterpolated = (
                startAmount.longValue +
                    (targetAmount.longValue - startAmount.longValue).toDouble() * progress.value.toDouble()
                ).roundToLong()
            startAmount.longValue = currentInterpolated
            targetAmount.longValue = amount
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 320,
                    easing = MemphisMotionSpecs.EmphasizedDecelerate,
                ),
            )
        }
    }
    val displayAmount = if (progress.value >= 0.999f || reducedMotion) {
        targetAmount.longValue
    } else {
        (
            startAmount.longValue +
                (targetAmount.longValue - startAmount.longValue).toDouble() * progress.value.toDouble()
            ).roundToLong()
    }

    Text(
        text = "$prefix${Rupiah.format(displayAmount)}",
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun MemphisAccordionCard(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    summaryBadge: String? = null,
    summaryBadgeColor: Color = MemphisTheme.colors.surfaceElevated,
    summaryBadgeTextColor: Color = MemphisTheme.colors.ink,
    accentStripeColor: Color = MemphisTheme.colors.yellow,
    headerTrailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MemphisTheme.colors
    val reducedMotion = rememberReducedMotion()
    val chevronAngle by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = if (reducedMotion) snap() else MemphisMotionSpecs.TactileSpring,
        label = "accordionChevron",
    )

    MemphisCard(
        modifier = modifier,
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = accentStripeColor,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .semantics { role = Role.Button }
                .clickable(onClick = onToggle)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (headerTrailing != null) {
                headerTrailing()
            } else if (!summaryBadge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(summaryBadgeColor)
                        .border(1.5.dp, colors.border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = summaryBadge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = summaryBadgeTextColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            MemphisVectorIcon(
                icon = MemphisIcon.ArrowRight,
                tint = colors.ink,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(chevronAngle),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = if (reducedMotion) {
                fadeIn(tween(90))
            } else {
                expandVertically(
                    animationSpec = tween(240, easing = MemphisMotionSpecs.EmphasizedDecelerate),
                ) + fadeIn(tween(200))
            },
            exit = if (reducedMotion) {
                fadeOut(tween(90))
            } else {
                shrinkVertically(
                    animationSpec = tween(180, easing = MemphisMotionSpecs.EmphasizedAccelerate),
                ) + fadeOut(tween(140))
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                content = content,
            )
        }
    }
}

@Composable
fun MemphisSwipeActionRow(
    onDelete: () -> Unit,
    deleteLabel: String,
    modifier: Modifier = Modifier,
    onToggleArchive: (() -> Unit)? = null,
    archiveLabel: String? = null,
    isArchived: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = MemphisTheme.colors
    val currentOnDelete by rememberUpdatedState(onDelete)
    val currentOnToggleArchive by rememberUpdatedState(onToggleArchive)

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { targetValue ->
            when (targetValue) {
                SwipeToDismissBoxValue.EndToStart -> {
                    currentOnDelete()
                    false
                }
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (currentOnToggleArchive != null) {
                        currentOnToggleArchive?.invoke()
                    }
                    false
                }
                SwipeToDismissBoxValue.Settled -> true
            }
        },
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.fillMaxWidth(),
        enableDismissFromEndToStart = true,
        enableDismissFromStartToEnd = onToggleArchive != null,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val isRightSwipe = direction == SwipeToDismissBoxValue.StartToEnd
            val isLeftSwipe = direction == SwipeToDismissBoxValue.EndToStart
            val bgColor = when {
                isLeftSwipe -> colors.coral
                isRightSwipe && isArchived -> colors.teal
                isRightSwipe -> colors.yellow
                else -> colors.surfaceElevated
            }
            val rowShape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(rowShape)
                    .background(bgColor)
                    .border(2.dp, colors.border, rowShape)
                    .padding(horizontal = 14.dp),
            ) {
                if (isRightSwipe && archiveLabel != null) {
                    Row(
                        modifier = Modifier.align(Alignment.CenterStart),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MemphisVectorIcon(
                            icon = if (isArchived) MemphisIcon.Check else MemphisIcon.History,
                            tint = colors.onMemphisAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = archiveLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.onMemphisAccent,
                            maxLines = 1,
                        )
                    }
                }
                if (isLeftSwipe) {
                    Row(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = deleteLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.onMemphisAccent,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        MemphisVectorIcon(
                            icon = MemphisIcon.Delete,
                            tint = colors.onMemphisAccent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
        content = { content() },
    )
}
