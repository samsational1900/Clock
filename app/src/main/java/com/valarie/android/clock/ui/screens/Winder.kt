package com.valarie.android.clock.ui.screens

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.SystemClock
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Lightweight synthesized mechanical ratchet tick played as the winder crosses detents.
 *
 * Uses a single tiny static PCM buffer so there is zero latency, no external audio asset
 * required, and no overlap lag. Respects the device ringer mode so muted/vibrate devices stay silent.
 */
private const val MIN_TICK_INTERVAL_MS = 58L

private class WinderSound(context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val tick = createTickTrack(frequencyHz = 1180.0, durationMs = 10, gain = 0.09)
    private var lastTickMs = 0L

    fun playTick() {
        if (audioManager?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val now = SystemClock.elapsedRealtime()
        // Enforce a gentle cadence during fast scrubs so ticks never clip or overlap noisily.
        if (now - lastTickMs < MIN_TICK_INTERVAL_MS) return
        lastTickMs = now
        val track = tick ?: return
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
            track.setPlaybackHeadPosition(0)
            track.play()
        }
    }

    fun release() {
        runCatching { tick?.release() }
    }

    private fun createTickTrack(frequencyHz: Double, durationMs: Int, gain: Double): AudioTrack? =
        runCatching {
            val sampleRate = 22050
            val count = (sampleRate * durationMs) / 1000
            val attackSamples = (sampleRate * 0.0012).toInt().coerceAtLeast(1)
            val pcm = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val progress = i.toDouble() / count
                // Smooth raised-cosine attack and soft exponential tail to avoid harsh pops/clicks.
                val attack = if (i < attackSamples) 0.5 * (1.0 - cos(PI * i / attackSamples)) else 1.0
                val release = 1.0 - progress * progress
                val envelope = attack * exp(-progress * 7.5) * release
                val body = sin(2.0 * PI * frequencyHz * t)
                val sample = body * envelope * gain
                pcm[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }
            val bufferBytes = pcm.size * 2
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
                .apply { write(pcm, 0, pcm.size) }
        }.getOrNull()
}

/**
 * A spring-wound timer's dial: the disc seen **edge-on**, wearing M3 Expressive's slider anatomy.
 */
@Composable
fun Winder(
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 76.dp,
    stepRadians: Float = 0.080f,
    majorEvery: Int = 5,
    animateToValue: Int? = null,
    animationRequest: Int = 0,
) {
    val snapSpec = remember {
        spring<Float>(dampingRatio = 0.58f, stiffness = Spring.StiffnessHigh)
    }
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary
    val ridge = MaterialTheme.colorScheme.onSurfaceVariant
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val onChange by rememberUpdatedState(onValueChange)
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val sound = remember(context) { WinderSound(context) }

    DisposableEffect(sound) {
        onDispose { sound.release() }
    }

    var pos by remember { mutableFloatStateOf(value.toFloat()) }
    var emitted by remember { mutableIntStateOf(value) }
    var snapJob by remember { mutableStateOf<Job?>(null) }

    if (value != emitted && abs(pos - value) > 0.5f) {
        pos = value.toFloat()
        emitted = value
    }

    fun settleToNearest() {
        val targetInt = pos.roundToInt().coerceIn(range.first, range.last)
        val target = targetInt.toFloat()
        if (targetInt != emitted) {
            emitted = targetInt
            sound.playTick()
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onChange(emitted)
        }
        snapJob?.cancel()
        snapJob = scope.launch {
            animate(initialValue = pos, targetValue = target, animationSpec = snapSpec) { v, _ ->
                pos = v
            }
        }
    }

    // Preset taps wind the dial across its detents instead of teleporting it to the endpoint.
    LaunchedEffect(animationRequest, animateToValue, range) {
        val requested = animateToValue ?: return@LaunchedEffect
        if (animationRequest == 0) return@LaunchedEffect
        val targetInt = requested.coerceIn(range.first, range.last)
        val target = targetInt.toFloat()
        snapJob?.cancel()
        if (abs(pos - target) <= 0.01f) {
            pos = target
            return@LaunchedEffect
        }
        val duration = (300 + abs(target - pos) * 12).roundToInt().coerceIn(360, 1050)
        snapJob = scope.launch {
            animate(
                initialValue = pos,
                targetValue = target,
                animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
            ) { v, _ ->
                pos = v
                val rounded = v.roundToInt().coerceIn(range.first, range.last)
                if (rounded != emitted) {
                    emitted = rounded
                    sound.playTick()
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onChange(rounded)
                }
            }
            pos = target
            if (emitted != targetInt) {
                emitted = targetInt
                sound.playTick()
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onChange(targetInt)
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                contentDescription = "Winder"
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value.toFloat(),
                    range = range.first.toFloat()..range.last.toFloat(),
                    steps = range.last - range.first,
                )
            }
            .pointerInput(range, majorEvery) {
                awaitEachGesture {
                    // Claim the complete pointer sequence as soon as it starts over the winder.
                    // That keeps HorizontalPager from taking over if the finger leaves the canvas.
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    snapJob?.cancel()

                    var lastX = down.position.x
                    var accumulatedX = 0f
                    var dragging = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val dx = change.position.x - lastX

                            if (change.pressed) {
                                lastX = change.position.x
                                accumulatedX += dx
                                var dragDelta = 0f
                                if (!dragging && abs(accumulatedX) > viewConfiguration.touchSlop) {
                                    dragging = true
                                    dragDelta = accumulatedX - sign(accumulatedX) * viewConfiguration.touchSlop
                                } else if (dragging) {
                                    dragDelta = dx
                                }
                                if (dragging && dragDelta != 0f) {
                                    val delta = -(dragDelta / (size.width / 2f)) / stepRadians
                                    pos = (pos + delta).coerceIn(range.first.toFloat(), range.last.toFloat())
                                    val rounded = pos.roundToInt()
                                    if (rounded != emitted) {
                                        emitted = rounded
                                        sound.playTick()
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onChange(rounded)
                                    }
                                }
                                change.consume()
                            } else {
                                change.consume()
                                break
                            }
                        }
                    } finally {
                        if (dragging) settleToNearest()
                    }
                }
            },
    ) {
        // Magnetic detent curve: smoothly hugs whole-minute ticks and snaps briskly across midpoints.
        val nearest = pos.roundToInt()
        val frac = pos - nearest
        val detentFrac = frac - 0.58f * sin(2f * PI.toFloat() * frac) / (2f * PI.toFloat())
        val displayPos = (nearest + detentFrac).coerceIn(range.first.toFloat(), range.last.toFloat())

        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.width / 2f
        val trackH = size.height
        val corner = 18.dp.toPx()
        val ridgeLen = trackH * 0.68f

        drawRoundRect(
            color = track,
            topLeft = Offset(0f, cy - trackH / 2f),
            size = Size(size.width, trackH),
            cornerRadius = CornerRadius(corner),
        )
        val halfTurn = (PI / 2 / stepRadians).toInt()
        val selectRange = stepRadians * 1.6f

        for (i in -halfTurn..halfTurn) {
            val unit = displayPos.roundToInt() + i
            val theta = (unit - displayPos) * stepRadians
            val depth = cos(theta)
            if (depth <= 0.02f) continue

            val x = cx + r * sin(theta)
            val inRange = unit >= range.first && unit <= range.last
            val major = unit % majorEvery == 0 && inRange

            val t = (1f - (abs(theta) / selectRange)).coerceIn(0f, 1f)
            val sel = t * t * (3f - 2f * t)

            val baseAlpha = ((if (major) 0.34f else 0.14f) + 0.66f * depth * depth) *
                (if (inRange) 1f else 0.22f)
            val h = ridgeLen * (1f + 0.22f * sel)
            val w = (6.4f * (0.26f + 0.74f * depth)) * (1f + 1.05f * sel)
            val color = lerp(
                (if (major) accent else ridge).copy(alpha = baseAlpha.coerceIn(0f, 1f)),
                accent,
                sel,
            )

            drawLine(
                color = color,
                start = Offset(x, cy - h / 2f),
                end = Offset(x, cy + h / 2f),
                strokeWidth = w,
                cap = StrokeCap.Round,
            )
        }
    }
}
