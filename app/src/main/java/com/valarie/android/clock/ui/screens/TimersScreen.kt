package com.valarie.android.clock.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.valarie.android.clock.core.ClockTimer
import com.valarie.android.clock.core.TimerState
import com.valarie.android.clock.ui.theme.ClockFace
import com.valarie.android.clock.ui.theme.Numerals
import com.valarie.android.clock.ui.theme.clockFaceFamily
import java.time.Duration

/**
 * The timer, in two states.
 *
 * **Setting** shows the entered time on one line, a ten-digit keypad, and a winder below it. The
 * winder is a drum seen edge-on rather than a slider; see [Winder] for why a slider was the wrong
 * shape for it. It and the keypad drive the same value, so you can type an exact 90 seconds or
 * wind roughly to twenty minutes, whichever the moment calls for.
 *
 * **Running** is a wavy circular ring with the remaining time inside it, and two controls: pause
 * and +10 s. `CircularWavyProgressIndicator` is genuinely expressive rather than a restyled
 * baseline ring, and the wave is the one thing on the screen in motion.
 *
 * A null timer *is* the setting state. There is no mode flag to fall out of step with the UI.
 */
private const val WIND_MAX_MINUTES = 60
private const val RING_SIZE_DP = 300

@Composable
fun TimersScreen(
    timer: ClockTimer?,
    draft: Duration,
    nowElapsedMillis: Long,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onWind: (Int) -> Unit,
    onStart: () -> Unit,
    onPauseResume: () -> Unit,
    onAddTen: () -> Unit,
    onCancel: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = timer != null,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "timer-state",
        modifier = modifier.fillMaxSize().padding(contentPadding),
    ) { running ->
        if (running && timer != null) {
            RunningTimer(timer, nowElapsedMillis, onPauseResume, onAddTen, onCancel)
        } else {
            SetTimer(draft, onDigit, onBackspace, onWind, onStart)
        }
    }
}

/* ── Setting ───────────────────────────────────────────────────────────────────────────────── */

@Composable
private fun SetTimer(
    draft: Duration,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onWind: (Int) -> Unit,
    onStart: () -> Unit,
) {
    val total = draft.seconds
    val hh = "%02d".format(total / 3600)
    val mm = "%02d".format((total % 3600) / 60)
    val ss = "%02d".format(total % 60)
    val armed = total > 0
    val presetTarget = remember { mutableIntStateOf((total / 60).toInt().coerceAtMost(WIND_MAX_MINUTES)) }
    val presetRequest = remember { mutableIntStateOf(0) }
    val windToPreset: (Int) -> Unit = { minutes ->
        presetTarget.intValue = minutes
        presetRequest.intValue += 1
    }

    Box(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(4.dp))
            DraftReadout(hh, mm, ss)
            Spacer(Modifier.height(22.dp))
            Keypad(onDigit = onDigit, onBackspace = onBackspace)
            Spacer(Modifier.height(10.dp))
            // The presets are one-choice quick settings for common timer durations.
            Winder(
                value = (total / 60).toInt().coerceAtMost(WIND_MAX_MINUTES),
                range = 0..WIND_MAX_MINUTES,
                onValueChange = onWind,
                animateToValue = presetTarget.intValue,
                animationRequest = presetRequest.intValue,
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PresetRow(listOf(1, 2, 5, 10), total, windToPreset)
                PresetRow(listOf(15, 20, 30, 60), total, windToPreset)
            }
            Spacer(Modifier.height(10.dp))
            WidePill(
                text = "Start",
                icon = Icons.Rounded.PlayArrow,
                onClick = onStart,
                height = 76.dp,
                container = if (armed) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                content = if (armed) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PresetRow(minutes: List<Int>, totalSeconds: Long, onPreset: (Int) -> Unit) {
    ButtonGroup(
        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        minutes.forEach { minute ->
            customItem(
                buttonGroupContent = {
                    PresetButton(
                        minutes = minute,
                        selected = totalSeconds == minute * 60L,
                        onClick = { onPreset(minute) },
                    )
                },
                menuContent = {},
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ButtonGroupScope.PresetButton(
    minutes: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember(minutes) { MutableInteractionSource() }
    val containerColor = animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "timerPresetContainer-$minutes",
    ).value
    val contentColor = animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "timerPresetContent-$minutes",
    ).value
    FilledTonalButton(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .weight(1f)
            .animateWidth(interactionSource)
            .height(54.dp)
            .semantics { this.selected = selected },
        shape = CircleShape,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        ),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        contentPadding = PaddingValues(horizontal = 2.dp),
    ) {
        Text(
            text = if (minutes == 60) "1 hour" else "$minutes min",
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

/**
 * `00:25:00` on one line, with the digits not yet reached dimmed.
 *
 * Two runs rather than a per-character colour, because each numeral run is one ink-tight box.
 * Dimming the lead-in is what makes the keypad feel like it is filling from the right rather than
 * replacing a whole field.
 */
@Composable
private fun DraftReadout(hh: String, mm: String, ss: String) {
    val text = "$hh:$mm:$ss"
    val firstReal = text.indexOfFirst { it in '1'..'9' }.let { if (it < 0) text.length - 1 else it }
    val cap = 56.dp
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = "$hh hours, $mm minutes, $ss seconds"
        },
    ) {
        if (firstReal > 0) {
            Numerals(
                text = text.take(firstReal),
                capHeight = cap,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f),
                width = ClockFace.TIMER_WIDTH,
                weight = ClockFace.TIMER_WEIGHT,
                slashedZero = true,
            )
        }
        Numerals(
            text = text.drop(firstReal),
            capHeight = cap,
            color = MaterialTheme.colorScheme.onSurface,
            width = ClockFace.TIMER_WIDTH,
            weight = ClockFace.TIMER_WEIGHT,
            slashedZero = true,
        )
    }
}

/** Ten digits and a backspace on a 3 × 4 grid, grouped by row. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Keypad(onDigit: (Char) -> Unit, onBackspace: () -> Unit) {
    val rows = listOf("123", "456", "789")
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEach { row ->
            ButtonGroup(
                overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { digit ->
                    customItem(
                        buttonGroupContent = { DigitKey(digit = digit, onDigit = onDigit) },
                        menuContent = {},
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            ButtonGroup(
                overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
                modifier = Modifier.weight(2f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                customItem(
                    buttonGroupContent = { DigitKey(digit = '0', onDigit = onDigit) },
                    menuContent = {},
                )
                customItem(
                    buttonGroupContent = { BackspaceKey(onBackspace = onBackspace) },
                    menuContent = {},
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ButtonGroupScope.DigitKey(digit: Char, onDigit: (Char) -> Unit) {
    val interactionSource = remember(digit) { MutableInteractionSource() }
    KeyBox(
        modifier = Modifier.weight(1f).animateWidth(interactionSource),
        interactionSource = interactionSource,
        onClick = { onDigit(digit) },
        label = digit.toString(),
    ) {
        Text(
            digit.toString(),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = clockFaceFamily(opticalSize = 28f, width = 100f, weight = 500),
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ButtonGroupScope.BackspaceKey(onBackspace: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    KeyBox(
        modifier = Modifier.weight(1f).animateWidth(interactionSource),
        interactionSource = interactionSource,
        onClick = onBackspace,
        container = Color.Transparent,
        label = "Delete",
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.Backspace,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(26.dp),
        )
    }
}

@Composable
private fun KeyBox(
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
    container: Color = MaterialTheme.colorScheme.surfaceContainer,
    label: String,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        color = container,
        shape = CircleShape,
        modifier = modifier
            .height(58.dp)
            .clearAndSetSemantics { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/* ── Running ───────────────────────────────────────────────────────────────────────────────── */

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ButtonGroupScope.TimerActionButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    content: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    val interactionSource = remember { MutableInteractionSource() }
    WidePill(
        text = text,
        icon = icon,
        onClick = onClick,
        modifier = Modifier.weight(1f).animateWidth(interactionSource),
        interactionSource = interactionSource,
        height = 78.dp,
        container = container,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RunningTimer(
    timer: ClockTimer,
    nowElapsedMillis: Long,
    onPauseResume: () -> Unit,
    onAddTen: () -> Unit,
    onCancel: () -> Unit,
) {
    val remaining = timer.remaining(nowElapsedMillis)
    val secs = remaining.seconds
    val text = if (secs >= 3600) {
        "%d:%02d:%02d".format(secs / 3600, (secs % 3600) / 60, secs % 60)
    } else {
        "%02d:%02d".format((secs % 3600) / 60, secs % 60)
    }
    val running = timer.state == TimerState.RUNNING

    // The readout is fitted, not fixed. "25:00" and "1:05:00" are different widths and the second
    // one ran straight out of the ring: a timer set past an hour is exactly when you would not be
    // watching it closely, so it must not be the case that breaks. Measured against the chord
    // available inside the stroke, then scaled down only if it does not fit, so short times keep
    // the full 62 dp.
    val measurer = rememberTextMeasurer()
    val maxTextWidth = RING_SIZE_DP.dp * 0.62f
    val capHeight = with(LocalDensity.current) {
        val ref = 62.dp
        val refStyle = ClockFace.numerals(
            capHeight = ref,
            width = ClockFace.TIMER_WIDTH,
            weight = ClockFace.TIMER_WEIGHT,
            slashedZero = true,
        )
        val measured = measurer.measure(text, refStyle).size.width.toDp()
        if (measured <= maxTextWidth) ref else ref * (maxTextWidth / measured)
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(contentAlignment = Alignment.Center) {
            CircularWavyProgressIndicator(
                progress = { timer.fractionLeft(nowElapsedMillis) },
                modifier = Modifier.size(RING_SIZE_DP.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                stroke = Stroke(width = with(LocalDensity.current) { 18.dp.toPx() }, cap = StrokeCap.Round),
                trackStroke = Stroke(width = with(LocalDensity.current) { 18.dp.toPx() }, cap = StrokeCap.Round),
                gapSize = 10.dp,
                // Retuned for the size it is actually drawn at. The defaults come from
                // CircularProgressIndicatorTokens, which describe a **40 dp** indicator: 15 dp
                // wavelength, 1.6 dp amplitude, 4 dp stroke. Rendered at 300 dp with those, the
                // circumference fits about 63 waves and the amplitude is under a percent of the
                // radius, which is why it read as a fuzzy edge rather than a wave. At 76 dp the
                // ring carries about twelve, each big enough to see.
                wavelength = 76.dp,
                amplitude = { if (running) 1f else 0f },
                // The one thing on the screen that moves. A countdown that is visibly running is
                // the entire point of the state, and a still ring made it look paused.
                waveSpeed = if (running) 28.dp else 0.dp,
            )
            Numerals(
                text = text,
                capHeight = capHeight,
                color = MaterialTheme.colorScheme.onSurface,
                width = ClockFace.TIMER_WIDTH,
                weight = ClockFace.TIMER_WEIGHT,
                slashedZero = true,
            )
        }
        Spacer(Modifier.weight(1f))

        ButtonGroup(
            overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            customItem(
                buttonGroupContent = {
                    TimerActionButton(
                        text = if (running) "Pause" else "Resume",
                        icon = if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        onClick = onPauseResume,
                    )
                },
                menuContent = {},
            )
            customItem(
                buttonGroupContent = {
                    TimerActionButton(
                        text = "+10s",
                        icon = Icons.Rounded.Add,
                        onClick = onAddTen,
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                },
                menuContent = {},
            )
        }
        Spacer(Modifier.height(8.dp))
        WidePill(
            text = "Cancel",
            icon = Icons.Rounded.Close,
            onClick = onCancel,
            outlined = true,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
            height = 78.dp,
        )
        Spacer(Modifier.height(10.dp))
    }
}
