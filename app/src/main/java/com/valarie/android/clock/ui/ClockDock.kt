package com.valarie.android.clock.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * The app's primary navigation: responsive floating pill dock (vertical on tablets/large displays, horizontal at the bottom on phones).
 */
@Composable
fun ClockDock(
    destinations: List<Tab>,
    selected: Tab,
    onSelect: (Tab) -> Unit,
    showAdd: Boolean,
    addLabel: String,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    isVertical: Boolean = LocalConfiguration.current.screenWidthDp >= 600,
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    if (isVertical) {
        Column(
            modifier = modifier.padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = if (dark) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                shadowElevation = 6.dp,
                modifier = Modifier.selectableGroup(),
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    destinations.forEach { d ->
                        DockItem(tab = d, selected = d == selected, dark = dark, onClick = { onSelect(d) })
                    }
                }
            }
            PlusButton(visible = showAdd, label = addLabel, isVertical = true, onClick = onAdd)
        }
    } else {
        Row(
            modifier = modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = if (dark) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                shadowElevation = 6.dp,
                modifier = Modifier.selectableGroup(),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    destinations.forEach { d ->
                        DockItem(tab = d, selected = d == selected, dark = dark, onClick = { onSelect(d) })
                    }
                }
            }
            PlusButton(visible = showAdd, label = addLabel, isVertical = false, onClick = onAdd)
        }
    }
}

@Composable
private fun DockItem(tab: Tab, selected: Boolean, dark: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val targetContainer = when {
        !selected -> Color.Transparent
        dark -> scheme.primary
        else -> scheme.surfaceContainer
    }
    val targetContent = when {
        !selected -> LocalContentColor.current
        dark -> scheme.onPrimary
        else -> scheme.onSurface
    }
    val container by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "dockContainer",
    )
    val content by animateColorAsState(
        targetValue = targetContent,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "dockContent",
    )

    val iconScale = remember { Animatable(1f) }
    val iconRotation = remember { Animatable(0f) }
    val iconOffsetY = remember { Animatable(0f) }

    LaunchedEffect(selected) {
        if (selected) {
            launch {
                iconScale.snapTo(0.82f)
                iconScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
            when (tab) {
                Tab.ALARMS -> {
                    iconRotation.snapTo(0f)
                    iconRotation.animateTo(
                        targetValue = 0f,
                        animationSpec = keyframes {
                            durationMillis = 420
                            -18f at 70
                            16f at 160
                            -10f at 250
                            6f at 330
                            0f at 420
                        },
                    )
                }
                Tab.WORLD -> {
                    iconRotation.snapTo(0f)
                    iconRotation.animateTo(
                        targetValue = 360f,
                        animationSpec = tween(durationMillis = 480),
                    )
                    iconRotation.snapTo(0f)
                }
                Tab.TIMERS -> {
                    iconRotation.snapTo(0f)
                    iconRotation.animateTo(
                        targetValue = 180f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                    iconRotation.snapTo(0f)
                }
                Tab.STOPWATCH -> {
                    iconOffsetY.snapTo(-4f)
                    iconOffsetY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    )
                }
            }
        } else {
            iconRotation.snapTo(0f)
            iconOffsetY.snapTo(0f)
            iconScale.snapTo(1f)
        }
    }

    Box(
        modifier = Modifier
            .size(ITEM_SIZE)
            .clip(RoundedCornerShape(20.dp))
            .background(container)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (selected) tab.selectedIcon else tab.icon,
            contentDescription = tab.label,
            tint = content,
            modifier = Modifier
                .size(ICON_SIZE)
                .graphicsLayer {
                    scaleX = iconScale.value
                    scaleY = iconScale.value
                    rotationZ = iconRotation.value
                    translationY = iconOffsetY.value
                },
        )
    }
}

@Composable
private fun PlusButton(visible: Boolean, label: String, isVertical: Boolean, onClick: () -> Unit) {
    val space by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (visible) 260 else 220,
            delayMillis = if (visible) 0 else 40,
            easing = FastOutSlowInEasing,
        ),
        label = "plusSpace",
    )
    val visibility by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (visible) 220 else 140,
            delayMillis = if (visible) 40 else 0,
            easing = FastOutSlowInEasing,
        ),
        label = "plusVisibility",
    )
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.72f,
        animationSpec = tween(
            durationMillis = if (visible) 260 else 180,
            delayMillis = if (visible) 30 else 0,
            easing = FastOutSlowInEasing,
        ),
        label = "plusScale",
    )

    Layout(
        content = {
            FloatingActionButton(
                onClick = { if (visible) onClick() },
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                shape = CircleShape,
                modifier = Modifier
                    .size(FAB_SIZE)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        alpha = visibility.coerceIn(0f, 1f)
                    },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = label,
                    modifier = Modifier.size(28.dp),
                )
            }
        },
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val gap = FAB_GAP.toPx()
        val show = space > 0.001f || visibility > 0.001f
        if (!show) {
            return@Layout layout(0, 0) {}
        }
        // Keep the FAB anchored beside the dock pill at the exact gap while the reserved space
        // expands or collapses so it glides smoothly with the dock without overlapping.
        if (isVertical) {
            val height = ((placeable.height + gap) * space.coerceIn(0f, 1f)).roundToInt()
            layout(placeable.width, height) {
                placeable.place(0, gap.roundToInt())
            }
        } else {
            val width = ((placeable.width + gap) * space.coerceIn(0f, 1f)).roundToInt()
            layout(width, placeable.height) {
                placeable.place(gap.roundToInt(), 0)
            }
        }
    }
}

val DOCK_HEIGHT = 72.dp
private val ITEM_SIZE = 52.dp
private val ICON_SIZE = 24.dp

private val FAB_SIZE = DOCK_HEIGHT
private val FAB_GAP = 10.dp
