package id.kasaku.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.kasaku.app.ui.i18n.KasakuStrings
import id.kasaku.app.ui.theme.MemphisTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

data class MemphisNavTab(
    val route: String,
    val label: String,
    val icon: MemphisIcon,
)

val DefaultKasakuNavTabs = listOf(
    MemphisNavTab(route = "home", label = "Home", icon = MemphisIcon.Home),
    MemphisNavTab(route = "history", label = "History", icon = MemphisIcon.History),
    MemphisNavTab(route = "sales", label = "Jualan", icon = MemphisIcon.Sales),
    MemphisNavTab(route = "settings", label = "Setelan", icon = MemphisIcon.Settings),
)

fun kasakuNavTabs(strings: KasakuStrings): List<MemphisNavTab> = listOf(
    MemphisNavTab(route = "home", label = strings.navHome, icon = MemphisIcon.Home),
    MemphisNavTab(route = "history", label = strings.navHistory, icon = MemphisIcon.History),
    MemphisNavTab(route = "sales", label = strings.navSales, icon = MemphisIcon.Sales),
    MemphisNavTab(route = "settings", label = strings.navSettings, icon = MemphisIcon.Settings),
)

@Composable
fun MemphisFloatingNavBar(
    tabs: List<MemphisNavTab>,
    selectedRoute: String,
    accentColor: Color,
    onSelectTab: (String) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
    addButtonContentDescription: String = MemphisTheme.strings.navAddTxContentDescription,
) {
    val colors = MemphisTheme.colors
    val reducedMotion = rememberReducedMotion()
    val animatedAccentColor by animateColorAsState(
        targetValue = accentColor,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 220),
        label = "navAccentColor",
    )
    val fabInteractionSource = remember { MutableInteractionSource() }
    val fabPressed by fabInteractionSource.collectIsPressedAsState()
    val fabPressProgress = rememberPressShiftProgress(
        isPressed = fabPressed,
        reducedMotion = reducedMotion,
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .memphisHardBorderAndShadow(
                    containerColor = colors.surface,
                    borderColor = colors.border,
                    shadowColor = colors.shadow,
                    cornerRadius = 32.dp,
                    borderWidth = 2.dp,
                    shadowOffset = 4.dp,
                )
                .height(64.dp)
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            val slotGap = 2.dp
            val selectedIndex = tabs.indexOfFirst { it.route == selectedRoute }
            val slotCount = tabs.size.coerceAtLeast(1)
            val slotWidth = ((maxWidth - slotGap * (slotCount - 1)) / slotCount).coerceAtLeast(0.dp)
            val slotStep = slotWidth + slotGap
            val pillOffsetX by animateDpAsState(
                targetValue = slotStep * selectedIndex.coerceAtLeast(0),
                animationSpec = if (reducedMotion) {
                    snap()
                } else {
                    spring(
                        dampingRatio = 0.72f,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                },
                label = "navPillOffset",
            )

            if (selectedIndex >= 0 && slotWidth > 0.dp) {
                Box(
                    modifier = Modifier
                        .graphicsLayer { translationX = pillOffsetX.toPx() }
                        .width(slotWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(26.dp))
                        .background(animatedAccentColor, RoundedCornerShape(26.dp)),
                )
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(slotGap),
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab.route == selectedRoute
                    val tabContentColor by animateColorAsState(
                        targetValue = if (isSelected) colors.onMemphisAccent else colors.mutedInk,
                        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 180),
                        label = "navTabContentColor",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .semantics {
                                this.selected = isSelected
                                this.role = Role.Tab
                            }
                            .clickable { onSelectTab(tab.route) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            MemphisNavTabIcon(
                                icon = tab.icon,
                                isSelected = isSelected,
                                tint = tabContentColor,
                                reducedMotion = reducedMotion,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                color = tabContentColor,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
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

        Spacer(modifier = Modifier.width(10.dp))

        Box(
            modifier = Modifier
                .semantics {
                    this.role = Role.Button
                    this.contentDescription = addButtonContentDescription
                }
                .clickable(
                    interactionSource = fabInteractionSource,
                    indication = null,
                    onClick = onAddClick,
                )
                .memphisHardBorderAndShadow(
                    containerColor = animatedAccentColor,
                    borderColor = colors.border,
                    shadowColor = colors.shadow,
                    cornerRadius = 30.dp,
                    borderWidth = 2.dp,
                    shadowOffset = 4.dp,
                    pressProgress = fabPressProgress,
                )
                .size(60.dp)
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            MemphisVectorIcon(
                icon = MemphisIcon.Add,
                tint = colors.onMemphisAccent,
                strokeWidth = 2.5.dp,
                modifier = Modifier
                    .graphicsLayer {
                        val shiftPx = (4.dp.toPx() * 0.75f) * fabPressProgress
                        translationX = shiftPx
                        translationY = shiftPx
                        if (!reducedMotion) {
                            rotationZ = 45f * fabPressProgress
                        }
                    }
                    .size(24.dp),
            )
        }
    }
}

@Composable
private fun MemphisNavTabIcon(
    icon: MemphisIcon,
    isSelected: Boolean,
    tint: Color,
    reducedMotion: Boolean,
) {
    var previouslySelected by remember { mutableStateOf(isSelected) }
    val scale = remember { Animatable(1f) }
    val translationYDp = remember { Animatable(0f) }
    val rotationZ = remember { Animatable(0f) }

    LaunchedEffect(isSelected, reducedMotion, icon) {
        if (reducedMotion) {
            scale.snapTo(1f)
            translationYDp.snapTo(0f)
            rotationZ.snapTo(0f)
            previouslySelected = isSelected
            return@LaunchedEffect
        }

        val becameSelected = !previouslySelected && isSelected
        previouslySelected = isSelected
        if (!becameSelected) {
            if (!isSelected) {
                scale.snapTo(1f)
                translationYDp.snapTo(0f)
                rotationZ.snapTo(0f)
            }
            return@LaunchedEffect
        }

        scale.snapTo(1f)
        translationYDp.snapTo(0f)
        rotationZ.snapTo(0f)

        when (icon) {
            MemphisIcon.Home -> {
                coroutineScope {
                    launch {
                        scale.animateTo(1.18f, tween(durationMillis = 120))
                        scale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
                    }
                    launch {
                        translationYDp.animateTo(-3f, tween(durationMillis = 120))
                        translationYDp.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium))
                    }
                }
            }

            MemphisIcon.History -> {
                rotationZ.animateTo(-42f, tween(durationMillis = 130))
                rotationZ.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
            }

            MemphisIcon.Sales -> {
                rotationZ.animateTo(-12f, tween(durationMillis = 70))
                rotationZ.animateTo(10f, tween(durationMillis = 80))
                rotationZ.animateTo(-4f, tween(durationMillis = 70))
                rotationZ.animateTo(0f, tween(durationMillis = 70))
            }

            MemphisIcon.Settings -> {
                rotationZ.animateTo(60f, tween(durationMillis = 140))
                rotationZ.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
            }

            else -> Unit
        }
    }

    MemphisVectorIcon(
        icon = icon,
        tint = tint,
        strokeWidth = if (isSelected) 2.2.dp else 2.dp,
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                translationY = translationYDp.value.dp.toPx()
                this.rotationZ = rotationZ.value
            }
            .size(20.dp),
    )
}
