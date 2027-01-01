package com.valarie.android.clock.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.valarie.android.clock.core.AlarmCategory

/**
 * Animated icon slot for [NextAlarmPill].
 *
 * Swaps between categories via [AnimatedContent] driven by Material 3 Expressive motion specs,
 * and applies a subtle per-category [graphicsLayer] ambient animation when an alarm is armed.
 */
@Composable
fun AnimatedAlarmCategoryIcon(
    category: AlarmCategory,
    hasActiveAlarm: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val target = if (hasActiveAlarm) category else null
    val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    AnimatedContent(
        targetState = target,
        transitionSpec = {
            (scaleIn(initialScale = 0.72f, animationSpec = spatialSpec) +
                fadeIn(animationSpec = effectsSpec)) togetherWith
                (scaleOut(targetScale = 0.72f, animationSpec = effectsSpec) +
                    fadeOut(animationSpec = effectsSpec))
        },
        label = "alarmCategoryIcon",
    ) { state ->
        if (state == null) {
            Icon(
                imageVector = Icons.Outlined.AlarmOff,
                contentDescription = null,
                tint = tint,
                modifier = modifier,
            )
        } else {
            CategoryAmbientIcon(
                category = state,
                tint = tint,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun CategoryAmbientIcon(
    category: AlarmCategory,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "alarmCategoryMotion_${category.name}")
    val iconModifier = when (category) {
        AlarmCategory.FITNESS -> {
            val lift by transition.animateFloat(
                initialValue = 0f,
                targetValue = -1f,
                animationSpec = infiniteRepeatable(
                    animation = keyframes {
                        durationMillis = 1600
                        0f at 0 using FastOutSlowInEasing
                        -1f at 350 using FastOutSlowInEasing
                        0f at 700 using FastOutSlowInEasing
                        -0.6f at 950 using FastOutSlowInEasing
                        0f at 1200 using FastOutSlowInEasing
                        0f at 1600
                    },
                    repeatMode = RepeatMode.Restart,
                ),
                label = "fitnessLift",
            )
            modifier.graphicsLayer {
                translationY = lift * 2.4.dp.toPx()
                rotationZ = lift * 6f
            }
        }

        AlarmCategory.FLIGHT -> {
            val glide by transition.animateFloat(
                initialValue = -1f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "flightGlide",
            )
            modifier.graphicsLayer {
                rotationZ = 35f + glide * 3f
                translationX = glide * 1.4.dp.toPx()
                translationY = -glide * 1.2.dp.toPx()
            }
        }

        AlarmCategory.WORK -> {
            val bob by transition.animateFloat(
                initialValue = -1f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = keyframes {
                        durationMillis = 2600
                        0f at 0
                        -1f at 220 using FastOutSlowInEasing
                        1f at 440 using FastOutSlowInEasing
                        0f at 660 using FastOutSlowInEasing
                        0f at 2600
                    },
                    repeatMode = RepeatMode.Restart,
                ),
                label = "workNod",
            )
            modifier.graphicsLayer {
                rotationZ = bob * 5f
                transformOrigin = TransformOrigin(0.5f, 0.85f)
            }
        }

        AlarmCategory.SLEEP -> {
            val sway by transition.animateFloat(
                initialValue = -1f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "sleepSway",
            )
            val breathe = 1f + (sway * 0.04f)
            modifier.graphicsLayer {
                rotationZ = sway * 8f
                scaleX = breathe
                scaleY = breathe
            }
        }

        AlarmCategory.MEDICATION -> {
            val pulse by transition.animateFloat(
                initialValue = 1f,
                targetValue = 1.1f,
                animationSpec = infiniteRepeatable(
                    animation = keyframes {
                        durationMillis = 2000
                        1f at 0
                        1.1f at 160 using FastOutSlowInEasing
                        1f at 340 using FastOutSlowInEasing
                        1.07f at 480 using FastOutSlowInEasing
                        1f at 680 using FastOutSlowInEasing
                        1f at 2000
                    },
                    repeatMode = RepeatMode.Restart,
                ),
                label = "medicationPulse",
            )
            modifier.graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
        }

        AlarmCategory.MORNING -> {
            val spin by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 12000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "morningSpin",
            )
            modifier.graphicsLayer {
                rotationZ = spin
            }
        }

        AlarmCategory.STUDY -> {
            val tilt by transition.animateFloat(
                initialValue = -1f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "studyTilt",
            )
            modifier.graphicsLayer {
                rotationZ = tilt * 4f
                translationY = tilt * 0.6.dp.toPx()
            }
        }

        AlarmCategory.FOOD -> {
            val bob by transition.animateFloat(
                initialValue = 0f,
                targetValue = -1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "foodBob",
            )
            modifier.graphicsLayer {
                translationY = bob * 1.4.dp.toPx()
                rotationZ = bob * 4f
            }
        }

        AlarmCategory.COMMUTE -> {
            val drive by transition.animateFloat(
                initialValue = -1f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "commuteDrive",
            )
            modifier.graphicsLayer {
                translationX = drive * 1.6.dp.toPx()
            }
        }

        AlarmCategory.CHORES -> {
            val sweep by transition.animateFloat(
                initialValue = -1f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "choresSweep",
            )
            modifier.graphicsLayer {
                rotationZ = sweep * 10f
                transformOrigin = TransformOrigin(0.5f, 0.2f)
            }
        }

        AlarmCategory.DEFAULT -> {
            val ring by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = keyframes {
                        durationMillis = 2800
                        0f at 0
                        -10f at 90 using FastOutSlowInEasing
                        10f at 180 using FastOutSlowInEasing
                        -8f at 270 using FastOutSlowInEasing
                        8f at 360 using FastOutSlowInEasing
                        -4f at 440 using FastOutSlowInEasing
                        0f at 540 using FastOutSlowInEasing
                        0f at 2800
                    },
                    repeatMode = RepeatMode.Restart,
                ),
                label = "alarmBellRing",
            )
            modifier.graphicsLayer {
                rotationZ = ring
                transformOrigin = TransformOrigin(0.5f, 0.15f)
            }
        }
    }

    Icon(
        imageVector = category.iconVector(),
        contentDescription = null,
        tint = tint,
        modifier = iconModifier,
    )
}

private fun AlarmCategory.iconVector(): ImageVector = when (this) {
    AlarmCategory.FITNESS -> Icons.Outlined.FitnessCenter
    AlarmCategory.FLIGHT -> Icons.Outlined.Flight
    AlarmCategory.WORK -> Icons.Outlined.WorkOutline
    AlarmCategory.SLEEP -> Icons.Outlined.Bedtime
    AlarmCategory.MEDICATION -> Icons.Outlined.Medication
    AlarmCategory.MORNING -> Icons.Outlined.WbSunny
    AlarmCategory.STUDY -> Icons.AutoMirrored.Outlined.MenuBook
    AlarmCategory.FOOD -> Icons.Outlined.Restaurant
    AlarmCategory.COMMUTE -> Icons.Outlined.DirectionsCar
    AlarmCategory.CHORES -> Icons.Outlined.CleaningServices
    AlarmCategory.DEFAULT -> Icons.Outlined.Alarm
}
