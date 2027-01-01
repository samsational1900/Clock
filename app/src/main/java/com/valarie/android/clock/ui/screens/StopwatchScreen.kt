package com.valarie.android.clock.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.util.lerp
import com.valarie.android.clock.core.Lap
import com.valarie.android.clock.core.Stopwatch
import com.valarie.android.clock.core.stopwatchParts
import com.valarie.android.clock.ui.theme.ClockFace
import com.valarie.android.clock.ui.theme.Numerals
import kotlin.math.roundToInt

/**
 * The stopwatch.
 *
 * When the user scrolls through recorded laps, the stacked 3-row readout smoothly morphs and
 * shrinks into a compact horizontal single-line readout (`⏱ 00:00:00`) so more laps fit on screen.
 */
@Composable
fun StopwatchScreen(
    stopwatch: Stopwatch,
    nowElapsedMillis: Long,
    onToggle: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val elapsed = stopwatch.elapsed(nowElapsedMillis)
    val (a, b, c) = elapsed.stopwatchParts()
    val fastest = stopwatch.fastest
    val slowest = stopwatch.slowest

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val collapseRangePx = with(density) { 180.dp.toPx() }
    val collapseState = remember { mutableFloatStateOf(0f) }
    val lapCount = stopwatch.laps.size

    LaunchedEffect(lapCount) {
        if (lapCount > 0) {
            listState.animateScrollToItem(0)
        }
    }

    val collapse = collapseState.floatValue.coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding(),
            ),
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
            // Keep enough room for the full three-row readout. Laps may fill and scroll
            // below it, but their count must not squeeze the clock until it overlaps the rows.
            val minimumHeaderHeight = READOUT_CAP * 3 + STACK_GAP * 2 + 12.dp
            val availableForRows = (maxHeight - minimumHeaderHeight).coerceAtLeast(0.dp)
            val rowsThatFit = (LAP_ROW_HEIGHT + LAP_GAP) * lapCount.toFloat()
            val lapAreaHeight = rowsThatFit.coerceAtMost(availableForRows)
            val expandedHeaderHeight = (maxHeight - lapAreaHeight).coerceAtLeast(0.dp)
            val collapsedHeaderHeight = expandedHeaderHeight.coerceAtMost(COLLAPSED_HEADER_HEIGHT)
            val headerHeight = lerpDp(expandedHeaderHeight, collapsedHeaderHeight, collapse)

            // Require enough laps to fill most of the collapsed viewport before enabling the
            // readout collapse so short lists do not trigger a partial or snapping animation.
            val totalLapContentHeight = if (lapCount > 0) {
                (LAP_ROW_HEIGHT + LAP_GAP) * lapCount - LAP_GAP
            } else {
                0.dp
            }
            val collapsedViewportHeight = (maxHeight - COLLAPSED_HEADER_HEIGHT).coerceAtLeast(1.dp)
            val canCollapseLaps = lapCount >= MIN_LAPS_TO_COLLAPSE &&
                totalLapContentHeight >= collapsedViewportHeight * MIN_LAP_COLLAPSE_RATIO &&
                rowsThatFit > availableForRows

            // If laps are removed so they no longer meet the threshold, return to expanded state.
            LaunchedEffect(canCollapseLaps) {
                if (!canCollapseLaps && collapseState.floatValue > 0f) {
                    animate(
                        initialValue = collapseState.floatValue,
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    ) { value, _ -> collapseState.floatValue = value }
                }
            }

            val nestedScrollConnection = remember(collapseRangePx, listState, canCollapseLaps) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (source != NestedScrollSource.UserInput) return Offset.Zero
                        val current = collapseState.floatValue
                        // Update in the scroll callback itself so every drag delta is reflected
                        // exactly once. Queuing one coroutine per pointer event can reorder or
                        // skip these values.
                        if (available.y < 0f && current < 1f && canCollapseLaps) {
                            val delta = -available.y / collapseRangePx
                            val next = (current + delta).coerceIn(0f, 1f)
                            val consumedY = -(next - current) * collapseRangePx
                            collapseState.floatValue = next
                            return Offset(0f, consumedY)
                        }
                        // Only expand on downward drag once the lap list is back at the top.
                        if (available.y > 0f && current > 0f &&
                            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                        ) {
                            val delta = -available.y / collapseRangePx
                            val next = (current + delta).coerceIn(0f, 1f)
                            val consumedY = -(next - current) * collapseRangePx
                            collapseState.floatValue = next
                            return Offset(0f, consumedY)
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                        val current = collapseState.floatValue
                        if (current > 0f && current < 1f) {
                            val target = when {
                                available.y < -300f && canCollapseLaps -> 1f
                                available.y > 300f -> 0f
                                current >= 0.5f && canCollapseLaps -> 1f
                                else -> 0f
                            }
                            animate(
                                initialValue = current,
                                targetValue = target,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ) { value, _ -> collapseState.floatValue = value }
                        }
                        return Velocity.Zero
                    }
                }
            }

            Column(Modifier.fillMaxSize().nestedScroll(nestedScrollConnection)) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(headerHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    StopwatchReadout(
                        parts = listOf(a, b, c),
                        progress = collapse,
                        color = MaterialTheme.colorScheme.primary,
                        label = "Stopwatch, $a minutes $b seconds $c hundredths" +
                            if (stopwatch.running) ", running" else ", stopped",
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(LAP_GAP),
                ) {
                    items(stopwatch.laps, key = { it.index }) { lap ->
                        LapRow(lap, fastest == lap.index, slowest == lap.index)
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        StopwatchControls(
            idle = !stopwatch.running && elapsed.isZero,
            running = stopwatch.running,
            onToggle = onToggle,
            onLap = onLap,
            onReset = onReset,
        )
        Spacer(Modifier.height(4.dp))
    }
}

/**
 * Morphs the three stacked digit pairs smoothly from vertical (`00` / `:00` / `:00`) to a
 * compact horizontal row (`⏱ 00:00:00`) using pure layout interpolation + GPU scaling so there
 * is zero text re-layout jitter during the collapse animation.
 */
@Composable
private fun StopwatchReadout(
    parts: List<String>,
    progress: Float,
    color: Color,
    label: String,
    modifier: Modifier = Modifier,
) {
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = label },
        content = {
            Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(READOUT_ICON_SIZE),
            )
            repeat(2) {
                Column(verticalArrangement = Arrangement.spacedBy(22.8.dp)) {
                    repeat(2) {
                        Surface(
                            color = color,
                            shape = CircleShape,
                            modifier = Modifier.size(READOUT_DOT_SIZE),
                        ) {}
                    }
                }
            }
            parts.forEach { part ->
                Numerals(
                    text = part,
                    capHeight = READOUT_CAP,
                    color = color,
                    width = ClockFace.TIMER_WIDTH,
                    weight = ClockFace.TIMER_WEIGHT,
                    slashedZero = true,
                )
            }
        },
    ) { measurables, constraints ->
        val unbounded = Constraints()
        val iconP = measurables[0].measure(unbounded)
        val sep1P = measurables[1].measure(unbounded)
        val sep2P = measurables[2].measure(unbounded)
        val digitPs = (3..5).map { measurables[it].measure(unbounded) }

        val maxW = constraints.maxWidth.toFloat()
        val dh = digitPs.first().height.toFloat()
        val dw = digitPs.maxOf { it.width }.toFloat()
        val stackGapPx = STACK_GAP.toPx()
        val sepCellPx = READOUT_SEP_CELL.toPx()

        // Expanded vertical layout geometry.
        val expRowW = sepCellPx + dw
        val expStartX = (maxW - expRowW) / 2f
        val expH = dh * 3f + stackGapPx * 2f

        // Collapsed horizontal layout geometry.
        val colIconSize = 26.dp.toPx()
        val colIconGap = 10.dp.toPx()
        val colColonW = 14.dp.toPx()
        val baseScale = COLLAPSED_CAP.toPx() / READOUT_CAP.toPx()
        val rawColW = colIconSize + colIconGap + dw * baseScale * 3f + colColonW * 2f
        val colScale = if (rawColW > maxW) baseScale * (maxW / rawColW) else baseScale
        val cdw = dw * colScale
        val cdh = dh * colScale
        val colH = maxOf(cdh, colIconSize) + 12.dp.toPx()
        val totalColW = colIconSize + colIconGap + cdw * 3f + colColonW * 2f
        val colStartX = (maxW - totalColW) / 2f
        val colDigitY = (colH - cdh) / 2f

        val p = progress.coerceIn(0f, 1f)
        val layoutH = lerp(expH, colH, p).roundToInt().coerceAtLeast(1)

        layout(constraints.maxWidth, layoutH) {
            // Timer icon: row 0 leading cell -> left of horizontal readout.
            val iconScale = lerp(1f, colIconSize / iconP.width.toFloat(), p)
            val expIconX = expStartX + (sepCellPx - iconP.width) / 2f
            val expIconY = (dh - iconP.height) / 2f
            val colIconX = colStartX + (colIconSize - iconP.width) / 2f
            val colIconY = (colH - iconP.height) / 2f
            iconP.placeWithLayer(
                x = lerp(expIconX, colIconX, p).roundToInt(),
                y = lerp(expIconY, colIconY, p).roundToInt(),
            ) {
                scaleX = iconScale
                scaleY = iconScale
                transformOrigin = TransformOrigin.Center
            }

            // Two colon separators: leading cells of rows 1 & 2 -> inline between pairs.
            val sepScale = lerp(1f, 0.36f, p)
            listOf(sep1P, sep2P).forEachIndexed { idx, sepP ->
                val rowIdx = idx + 1
                val expSepX = expStartX + (sepCellPx - sepP.width) / 2f
                val expSepY = rowIdx * (dh + stackGapPx) + (dh - sepP.height) / 2f
                val colPairX = colStartX + colIconSize + colIconGap + rowIdx * (cdw + colColonW)
                val colSepX = colPairX - colColonW / 2f - sepP.width / 2f
                val colSepY = (colH - sepP.height) / 2f
                sepP.placeWithLayer(
                    x = lerp(expSepX, colSepX, p).roundToInt(),
                    y = lerp(expSepY, colSepY, p).roundToInt(),
                ) {
                    scaleX = sepScale
                    scaleY = sepScale
                    transformOrigin = TransformOrigin.Center
                }
            }

            // Three digit pairs: stacked vertically -> side-by-side horizontally.
            val digitScale = lerp(1f, colScale, p)
            digitPs.forEachIndexed { i, digitP ->
                val expX = expStartX + sepCellPx
                val expY = i * (dh + stackGapPx)
                val colX = colStartX + colIconSize + colIconGap + i * (cdw + colColonW)
                digitP.placeWithLayer(
                    x = lerp(expX, colX, p).roundToInt(),
                    y = lerp(expY, colDigitY, p).roundToInt(),
                ) {
                    scaleX = digitScale
                    scaleY = digitScale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StopwatchControls(
    idle: Boolean,
    running: Boolean,
    onToggle: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
) {
    val expanded = !idle
    val label by animateFloatAsState(
        targetValue = if (expanded) 0f else 1f,
        animationSpec = tween(durationMillis = LABEL_FADE_MS, easing = FastOutSlowInEasing),
        label = "label",
    )
    val split by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(durationMillis = SPLIT_MS, easing = FastOutSlowInEasing),
        label = "split",
    )
    val startStop: @Composable (Boolean, MutableInteractionSource?) -> Unit = { compact, interactionSource ->
        AnimatedContent(
            targetState = running,
            modifier = Modifier.fillMaxWidth().height(ROW_HEIGHT),
            transitionSpec = {
                (
                    fadeIn(tween(durationMillis = 160, easing = FastOutSlowInEasing)) +
                        scaleIn(
                            initialScale = 0.94f,
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        )
                    ) togetherWith (
                    fadeOut(tween(durationMillis = 120, easing = FastOutSlowInEasing)) +
                        scaleOut(
                            targetScale = 0.94f,
                            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                        )
                    )
            },
            label = "stopwatchStartStopState",
        ) { isRunning ->
            WidePill(
                text = if (isRunning) "Stop" else "Start",
                icon = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                onClick = onToggle,
                container = if (isRunning) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                content = if (isRunning) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
                height = ROW_HEIGHT,
                compact = compact,
                interactionSource = interactionSource,
            )
        }
    }

    SubcomposeLayout(
        Modifier.fillMaxWidth().height(START_BUTTON_HEIGHT).padding(horizontal = 20.dp),
    ) { constraints ->
        val full = constraints.maxWidth
        val h = START_BUTTON_HEIGHT.roundToPx()

        // Match the timer screen's primary action: a full-width, 76 dp expressive pill.
        val w = full
        val x = 0

        val single = if (split < 1f) {
            subcompose("single") {
                Box(
                    Modifier.graphicsLayer {
                        val visibility = 1f - split
                        alpha = visibility
                        scaleX = 0.94f + 0.06f * visibility
                        scaleY = 0.94f + 0.06f * visibility
                    },
                ) {
                    WidePill(
                        text = "Start",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = onToggle,
                        container = MaterialTheme.colorScheme.primaryContainer,
                        content = MaterialTheme.colorScheme.onPrimaryContainer,
                        height = START_BUTTON_HEIGHT,
                        contentAlpha = label,
                    )
                }
            }.first().measure(Constraints.fixed(w, h))
        } else {
            null
        }

        val trio = if (split > 0f) {
            subcompose("trio") {
                Box(
                    Modifier.graphicsLayer {
                        alpha = split
                        scaleX = 0.94f + 0.06f * split
                        scaleY = 0.94f + 0.06f * split
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    ButtonGroup(
                        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(GAP * split),
                    ) {
                        val groupScope = this
                        groupScope.customItem(
                            buttonGroupContent = {
                                val interactionSource = remember { MutableInteractionSource() }
                                val itemModifier = groupScope.run {
                                    Modifier.weight(1f).animateWidth(interactionSource)
                                }
                                Box(itemModifier) {
                                    WidePill(
                                        text = "Lap",
                                        onClick = onLap,
                                        height = ROW_HEIGHT,
                                        compact = true,
                                        interactionSource = interactionSource,
                                    )
                                }
                            },
                            menuContent = {},
                        )
                        groupScope.customItem(
                            buttonGroupContent = {
                                val interactionSource = remember { MutableInteractionSource() }
                                val itemModifier = groupScope.run {
                                    Modifier.weight(1f).animateWidth(interactionSource)
                                }
                                Box(itemModifier) {
                                    WidePill(
                                        text = "Reset",
                                        onClick = onReset,
                                        outlined = true,
                                        content = MaterialTheme.colorScheme.onSurface,
                                        height = ROW_HEIGHT,
                                        compact = true,
                                        interactionSource = interactionSource,
                                    )
                                }
                            },
                            menuContent = {},
                        )
                        groupScope.customItem(
                            buttonGroupContent = {
                                val interactionSource = remember { MutableInteractionSource() }
                                val itemModifier = groupScope.run {
                                    Modifier.weight(1f).animateWidth(interactionSource)
                                }
                                Box(itemModifier) {
                                    startStop(true, interactionSource)
                                }
                            },
                            menuContent = {},
                        )
                    }
                }
            }.first().measure(Constraints.fixed(full, h))
        } else {
            null
        }

        layout(full, h) {
            single?.place(x, 0)
            trio?.place(0, 0)
        }
    }
}

private const val SPLIT_MS = 240
private const val LABEL_FADE_MS = 180

private val STACK_GAP = 16.dp
private val READOUT_CAP = 66.dp
private val COLLAPSED_CAP = 32.dp
private val COLLAPSED_HEADER_HEIGHT = 96.dp
private val READOUT_SEP_CELL = 67.2.dp
private val READOUT_ICON_SIZE = 46.dp
private val READOUT_DOT_SIZE = 18.dp

private val GAP = 6.dp
private val ROW_HEIGHT = 56.dp
private val START_BUTTON_HEIGHT = 76.dp

private val LAP_ROW_HEIGHT = 48.dp
private val LAP_GAP = 4.dp
private const val MIN_LAPS_TO_COLLAPSE = 8
private const val MIN_LAP_COLLAPSE_RATIO = 0.9f

@Composable
private fun LapRow(lap: Lap, isFastest: Boolean, isSlowest: Boolean) {
    val badge = when {
        isFastest -> MaterialTheme.colorScheme.tertiaryContainer
        isSlowest -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val onBadge = when {
        isFastest -> MaterialTheme.colorScheme.onTertiaryContainer
        isSlowest -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val (m, s, cs) = lap.split.stopwatchParts()
    val (tm, ts, tcs) = lap.total.stopwatchParts()

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(percent = 50),
        modifier = Modifier.fillMaxWidth().height(LAP_ROW_HEIGHT),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(color = badge, shape = CircleShape, modifier = Modifier.size(28.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        lap.index.toString(),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        color = onBadge,
                    )
                }
            }
            Text(
                "$m:$s.$cs",
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                "$tm:$ts.$tcs",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
