package com.valarie.android.clock.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp as lerpFloat
import com.valarie.android.clock.core.Alarm
import com.valarie.android.clock.core.AlarmCategory
import com.valarie.android.clock.core.alarmCountdownCompact
import com.valarie.android.clock.core.formatSentenceCase
import com.valarie.android.clock.data.AlarmCategoryPipeline
import com.valarie.android.clock.data.WeekStart
import com.valarie.android.clock.data.order
import com.valarie.android.clock.ui.rememberDeviceUses24HourFormat
import com.valarie.android.clock.ui.rememberWallTicker
import com.valarie.android.clock.ui.sheets.systemFirstDay
import com.valarie.android.clock.ui.theme.CapText
import com.valarie.android.clock.ui.theme.ClockFace
import com.valarie.android.clock.ui.theme.Numerals
import com.valarie.android.clock.ui.theme.StretchedCaps
import com.valarie.android.clock.ui.theme.inkBounds
import com.valarie.android.clock.ui.theme.rememberInkBounds
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
* The alarm grid.
*
* Proportions are measured off the research-concept renders in `clock-mockups/reference/concept/`.
* At 412 dp wide the render gives a tile of 184 × 250 dp on a 15.7 dp margin with a 12 dp gutter,
* a 23.9 dp corner radius, and an hour numeral whose cap height is 153 dp: **0.62 of the tile**.
* That figure is the design; it is what makes the grid read as a wall of numerals rather than a
* list of cards with big text on them.
*
* Armed and disarmed differ by **weight, not by fill**: `wght` 260 against `wght` 120 on the same
* ultra-condensed cut, solved from the render's measured stem-over-cap of 0.0639 and 0.0306. The
* off state is a light numeral, not an outlined one.
*
* Every element of the time (hour, minutes, meridiem) carries the *same* tracking. See
* [ClockFace.CONDENSED_TRACKING] for why that is one constant rather than solved per element.
*/
/**
 * The inset every edge of the tile shares: numeral ink, day letters, switch track alike.
 *
 * The render measured this twice and got the same answer both times: numeral ink 17.9 dp down a
 * 250 dp tile, and the switch's visible track 18.2 dp up from its bottom. It was a *fraction* of
 * the tile height while the tile had a fixed aspect; now the height is derived from the content it
 * has to be an absolute, or the two would chase each other.
 */
private const val CONTENT_INSET_DP = 14f

/**
 * From the top of the day row's box to the bottom of the switch you can *see*.
 *
 * `Switch` is 48 dp of touch target around a 32 dp track, centred, so the visible track starts 8 dp
 * down. The column's bottom padding gives the other 8 dp back, which is what lands the track on
 * [CONTENT_INSET_DP].
 */
private const val SWITCH_ROW_VISIBLE_DP = 32f
/** Measured: the minutes are three-quarters of the hour's cap height, cap-tops aligned. */
private const val MINUTE_CAP_FRACTION = 0.743f
/** Measured: the meridiem's cap is 0.145 of the hour's. */
private const val MERIDIEM_FRACTION = 0.145f
/** Derived, so the column closes on the hour's baseline: 1 − 0.743 − 0.145. */
private const val MERIDIEM_GAP_FRACTION = 1f - MINUTE_CAP_FRACTION - MERIDIEM_FRACTION
/**
* The gap between the hour's and the minutes' boxes, as a fraction of the hour's cap.
*
* A fraction rather than the 8.3 dp it was measured at, because the cap is now solved per tile: a
* fixed gap would be a different proportion of a 140 dp numeral than of a 170 dp one, and the fit
* would drift between tiles.
*/
/**
 * What one step of [ClockFace.TRACKING_DELTA] is worth, measured in hour-caps.
 *
 * Tracking is in em and this gap is in caps, so the two only trade through the digit's own
 * ink-to-em ratio: a font size of `cap / DIGIT_EM` means `delta` em is `delta / DIGIT_EM` of a cap.
 * There are exactly two internal digit gaps in a time, one inside the hour and one inside the
 * minutes, so twice this comes out of the gap between them and the block's width is unchanged.
 */
private const val TRACKING_DELTA_AS_CAP = ClockFace.TRACKING_DELTA / ClockFace.DIGIT_EM
private const val GAP_FRACTION = 8.3f / 155f - 2f * TRACKING_DELTA_AS_CAP
/**
 * `Switch` reserves a 48 dp touch target around a 32 dp track, so its visible top is 8 dp below the
 * row's. Every vertical measurement here is of the switch you can *see*, so the row is placed 8 dp
 * higher than the number says.
 */
/** A little shorter than the switch's 32 dp track, because level with it reads as shouting. */
private const val DAY_CAP_DP = 20f
/** Visual width reserved for the compact scaled Switch inside the tile bottom row. */
private const val SWITCH_VISUAL_W_DP = 44f
/** The constant slice of space between letters. The scale is derived from it, not tuned. */
private const val DAY_TRACKING_DP = 1.6f
private const val ALARM_WEIGHT_ON = 310
private const val ALARM_WEIGHT_OFF = 130
/** Vertical stretch factor for hour/minute digits to match the tall condensed reference tiles. */
private const val TIME_STRETCH_Y = 1.24f

/** Expanded/collapsed geometry shared between AlarmsScreen and MainActivity's collapsing toolbar. */
val NEXT_ALARM_EXPANDED_HEIGHT = 80.dp
val NEXT_ALARM_COLLAPSED_HEIGHT = 46.dp
val NEXT_ALARM_TOP_GAP = 2.dp
val NEXT_ALARM_BOTTOM_GAP = 14.dp
val NEXT_ALARM_HEADER_RESERVE = NEXT_ALARM_TOP_GAP + NEXT_ALARM_EXPANDED_HEIGHT + NEXT_ALARM_BOTTOM_GAP

/**
 * Pill banner matching the reference "Next alarm" header design.
 * Continuously interpolates between expanded ([collapseFraction] = 0f) and compact
 * app-bar state ([collapseFraction] = 1f) so it follows scroll gestures 1:1.
 */
@Composable
private fun CollapsingMarqueeText(
  text: String,
  prefix: String,
  collapseFraction: Float,
  style: androidx.compose.ui.text.TextStyle,
  color: Color,
  modifier: Modifier = Modifier,
) {
  val transition = rememberInfiniteTransition(label = "nextAlarmMarquee")
  val phase by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 18000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "nextAlarmMarqueePhase",
  )
  val textWidthPx = remember { androidx.compose.runtime.mutableIntStateOf(0) }
  val prefixWidthPx = remember { androidx.compose.runtime.mutableIntStateOf(0) }
  val animatedText = buildAnnotatedString {
    withStyle(SpanStyle(color = color.copy(alpha = color.alpha * collapseFraction.coerceIn(0f, 1f)))) {
      append(prefix)
    }
    append(text.removePrefix(prefix))
  }

  BoxWithConstraints(modifier = modifier.clipToBounds()) {
    val density = LocalDensity.current
    val viewportWidthPx = with(density) { maxWidth.toPx() }
    val textWidth = textWidthPx.intValue.toFloat()
    val gapPx = with(density) { 32.dp.toPx() }
    val scrollDistancePx = if (textWidth > viewportWidthPx) textWidth + gapPx else 0f
    val leadingShiftPx = prefixWidthPx.intValue * (1f - collapseFraction.coerceIn(0f, 1f))
    val lineStyle = style.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)

    Row(
      modifier = Modifier
      .wrapContentWidth(unbounded = true)
      .graphicsLayer { translationX = leadingShiftPx - phase * scrollDistancePx },
    ) {
      Text(
        text = animatedText,
        style = lineStyle,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { layout ->
          textWidthPx.intValue = layout.size.width
          prefixWidthPx.intValue = if (prefix.isEmpty()) 0 else {
            layout.getBoundingBox((prefix.length - 1).coerceAtLeast(0)).right.roundToInt()
          }
        },
        modifier = Modifier.wrapContentWidth(unbounded = true),
      )
      Spacer(Modifier.width(32.dp))
      Text(
        text = animatedText,
        style = lineStyle,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = Modifier.wrapContentWidth(unbounded = true),
      )
    }
  }
}

@Composable
fun NextAlarmPill(
  alarms: List<Alarm>,
  collapseFraction: Float,
  modifier: Modifier = Modifier,
  isLoading: Boolean = false,
) {
  val f = collapseFraction.coerceIn(0f, 1f)
  val context = LocalContext.current
  val is24Hour = rememberDeviceUses24HourFormat()
  val nowMillis by rememberWallTicker(60_000L)
  val nowZoned = remember(nowMillis) {
    Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault())
  }
  val nextEntry = remember(alarms, nowZoned) {
    alarms.mapNotNull { alarm -> alarm.nextFire(nowZoned)?.let { alarm to it } }
    .minByOrNull { it.second }
  }
  val nextLabel = nextEntry?.first?.label?.trim().orEmpty()
  val inPreview = LocalInspectionMode.current
  val categoryResolver = remember(context) { AlarmCategoryPipeline.resolver(context) }
  var resolvedCategory by remember(nextLabel, categoryResolver) {
    mutableStateOf(AlarmCategory.DEFAULT)
  }
  LaunchedEffect(nextLabel, inPreview, categoryResolver) {
    if (nextLabel.isEmpty() || inPreview) {
      resolvedCategory = AlarmCategory.DEFAULT
    } else {
      // Show DEFAULT while LiteRT scores the full label (handles multi-word context/ties),
      // then animate into the resolved category icon.
      resolvedCategory = categoryResolver.resolveModelFirst(nextLabel)
    }
  }

  val container = MaterialTheme.colorScheme.secondaryContainer
  val ink = MaterialTheme.colorScheme.onSecondaryContainer

  val pillHeight = lerp(NEXT_ALARM_EXPANDED_HEIGHT, NEXT_ALARM_COLLAPSED_HEIGHT, f)
  val padStart = lerp(22.dp, 14.dp, f)
  val padEnd = lerp(24.dp, 16.dp, f)
  val iconSize = lerp(24.dp, 20.dp, f)
  val iconGap = lerp(14.dp, 10.dp, f)
  val dividerHeight = lerp(34.dp, 20.dp, f)
  val dividerPadH = lerp(16.dp, 10.dp, f)
  val timeSize = lerpFloat(38f, 20f, f).sp
  val meridiemSize = lerpFloat(13f, 10f, f).sp
  val meridiemBottomPad = lerp(6.dp, 2.dp, f)
  val titleAlpha = (1f - f * 1.9f).coerceIn(0f, 1f)
  val subtitleAlpha = lerpFloat(0.78f, 0.96f, f)

  Surface(
    color = container,
    contentColor = ink,
    shape = CircleShape,
    modifier = modifier
    .fillMaxWidth()
    .height(pillHeight),
  ) {
    if (isLoading) {
      AlarmPillSkeletonContent(
        collapseFraction = f,
        is24Hour = is24Hour,
        padStart = padStart,
        padEnd = padEnd,
        iconSize = iconSize,
        iconGap = iconGap,
        dividerHeight = dividerHeight,
        dividerPadH = dividerPadH,
        meridiemBottomPad = meridiemBottomPad,
      )
    } else {
      Row(
        modifier = Modifier
        .fillMaxSize()
        .padding(start = padStart, end = padEnd),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AnimatedAlarmCategoryIcon(
          category = resolvedCategory,
          hasActiveAlarm = nextEntry != null,
          tint = ink,
          modifier = Modifier.size(iconSize),
        )
        Spacer(Modifier.width(iconGap))

        if (nextEntry == null) {
          Text(
            text = "All alarms are off",
            style = MaterialTheme.typography.titleMedium,
            fontSize = lerpFloat(17f, 14f, f).sp,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
        } else {
          val (alarm, fireAt) = nextEntry
          val isScheduled = alarm.isScheduledForFuture(nowZoned.toLocalDate())
          val titleText = if (isScheduled) "Scheduled alarm" else "Next alarm"
          val countdown = alarmCountdownCompact(nowZoned, fireAt)
          val cleanLabel = formatSentenceCase(alarm.label.trim())
          val subtitleText = if (cleanLabel.isEmpty()) countdown else "$countdown · $cleanLabel"
          val marqueePrefix = "$titleText · "
          val marqueeText = marqueePrefix + subtitleText

          val localTime = fireAt.toLocalTime()
          val timeText = if (is24Hour) {
            "%02d:%02d".format(localTime.hour, localTime.minute)
          } else {
            val h12 = (localTime.hour % 12).takeIf { it != 0 } ?: 12
            "%d:%02d".format(h12, localTime.minute)
          }
          val meridiem = if (is24Hour) null else if (localTime.hour < 12) "AM" else "PM"

          // Measure both lines together so expanded title/subtitle never overlap at any font scale
          // or DPI, while smoothly sliding the subtitle to vertical center as the pill collapses.
          Layout(
            modifier = Modifier.weight(1f),
            content = {
              Text(
                text = titleText,
                style = MaterialTheme.typography.titleMedium,
                fontSize = lerpFloat(17f, 13f, f).sp,
                lineHeight = lerpFloat(22f, 16f, f).sp,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              CollapsingMarqueeText(
                text = marqueeText,
                prefix = marqueePrefix,
                collapseFraction = f,
                style = MaterialTheme.typography.bodyMedium,
                color = ink.copy(alpha = subtitleAlpha),
                modifier = Modifier.fillMaxWidth(),
              )
            },
          ) { measurables, constraints ->
            val textConstraints = constraints.copy(minWidth = 0, minHeight = 0)
            val titlePlaceable = measurables[0].measure(textConstraints)
            val subtitlePlaceable = measurables[1].measure(textConstraints)
            val gapPx = 2.dp.roundToPx()
            val expandedTotalH = titlePlaceable.height + gapPx + subtitlePlaceable.height
            val layoutH = lerpFloat(
              expandedTotalH.toFloat(),
              subtitlePlaceable.height.toFloat(),
              f,
            ).roundToInt().coerceAtLeast(subtitlePlaceable.height)

            val expandedTitleY = (layoutH - expandedTotalH) / 2
            val expandedSubtitleY = expandedTitleY + titlePlaceable.height + gapPx
            val collapsedSubtitleY = (layoutH - subtitlePlaceable.height) / 2

            val currentTitleY = (expandedTitleY - f * 12.dp.toPx()).roundToInt()
            val currentSubtitleY = lerpFloat(
              expandedSubtitleY.toFloat(),
              collapsedSubtitleY.toFloat(),
              f,
            ).roundToInt()

            layout(constraints.maxWidth, layoutH) {
              if (titleAlpha > 0.01f) {
                titlePlaceable.placeRelativeWithLayer(0, currentTitleY) {
                  alpha = titleAlpha
                }
              }
              subtitlePlaceable.placeRelative(0, currentSubtitleY)
            }
          }

          Box(
            modifier = Modifier
            .padding(horizontal = dividerPadH)
            .width(1.dp)
            .height(dividerHeight)
            .background(ink.copy(alpha = 0.24f)),
          )

          Row(
            verticalAlignment = Alignment.Bottom,
          ) {
            Text(
              text = timeText,
              style = MaterialTheme.typography.headlineLarge.copy(
                fontSize = timeSize,
                lineHeight = timeSize,
                fontWeight = FontWeight.Normal,
                fontFeatureSettings = "tnum",
              ),
              color = ink,
              maxLines = 1,
            )
            if (meridiem != null) {
              Text(
                text = meridiem,
                style = MaterialTheme.typography.labelMedium.copy(
                  fontSize = meridiemSize,
                  lineHeight = meridiemSize,
                  fontWeight = FontWeight.Medium,
                ),
                color = ink.copy(alpha = 0.9f),
                maxLines = 1,
                modifier = Modifier.padding(start = 3.dp, bottom = meridiemBottomPad),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun rememberAlarmShimmerBrush(): Brush {
  val base = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
  val highlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f)
  val transition = rememberInfiniteTransition(label = "alarmShimmer")
  val shimmerOffset by transition.animateFloat(
    initialValue = -360f,
    targetValue = 540f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1250, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "alarmShimmerOffset",
  )
  return Brush.linearGradient(
    colors = listOf(base, highlight, base),
    start = Offset(shimmerOffset, 0f),
    end = Offset(shimmerOffset + 340f, 220f),
  )
}

@Composable
private fun AlarmPillSkeletonContent(
  collapseFraction: Float,
  is24Hour: Boolean,
  padStart: Dp,
  padEnd: Dp,
  iconSize: Dp,
  iconGap: Dp,
  dividerHeight: Dp,
  dividerPadH: Dp,
  meridiemBottomPad: Dp,
) {
  val f = collapseFraction.coerceIn(0f, 1f)
  val titleAlpha = (1f - f * 1.9f).coerceIn(0f, 1f)
  val timeWidth = if (is24Hour) lerp(100.dp, 52.dp, f) else lerp(72.dp, 40.dp, f)
  val shimmer = rememberAlarmShimmerBrush()

  Row(
    modifier = Modifier.fillMaxSize().padding(start = padStart, end = padEnd),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    AlarmShimmerBlock(shimmer, Modifier.size(iconSize), CircleShape)
    Spacer(Modifier.width(iconGap))
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.Center,
    ) {
      if (titleAlpha > 0.01f) {
        AlarmShimmerBlock(
          shimmer,
          Modifier
          .fillMaxWidth(0.62f)
          .height(lerp(22.dp, 16.dp, f))
          .graphicsLayer { alpha = titleAlpha },
          RoundedCornerShape(50),
        )
        Spacer(Modifier.height(2.dp))
      }
      AlarmShimmerBlock(
        shimmer,
        Modifier.fillMaxWidth(0.92f).height(24.dp),
        RoundedCornerShape(50),
      )
    }
    Box(
      modifier = Modifier
      .padding(horizontal = dividerPadH)
      .width(1.dp)
      .height(dividerHeight)
      .background(shimmer),
    )
    Row(verticalAlignment = Alignment.Bottom) {
      AlarmShimmerBlock(
        shimmer,
        Modifier
        .width(timeWidth)
        .height(lerp(38.dp, 20.dp, f)),
        RoundedCornerShape(6.dp),
      )
      if (!is24Hour) {
        AlarmShimmerBlock(
          shimmer,
          Modifier
          .padding(start = 3.dp, bottom = meridiemBottomPad)
          .width(20.dp)
          .height(lerp(13.dp, 10.dp, f)),
          RoundedCornerShape(50),
        )
      }
    }
  }
}

@Composable
fun AlarmsScreen(
  alarms: List<Alarm>,
  weekStart: WeekStart,
  onToggle: (Long) -> Unit,
  onEdit: (Alarm) -> Unit,
  contentPadding: PaddingValues,
  modifier: Modifier = Modifier,
  gridState: LazyGridState = rememberLazyGridState(),
  showInlineHeader: Boolean = true,
  isLoading: Boolean = false,
) {
  val is24Hour = rememberDeviceUses24HourFormat()
  val order = remember(weekStart) { weekStart.order(systemFirstDay()) }
  val alarmIds = alarms.map { it.id }
  var revealedCount by remember { mutableStateOf(0) }
  LaunchedEffect(isLoading, alarmIds) {
    if (isLoading) {
      revealedCount = 0
    } else {
      revealedCount = revealedCount.coerceAtMost(alarms.size)
      while (revealedCount < alarms.size) {
        delay(115L)
        revealedCount += 1
      }
    }
  }

  val gridPadding = if (showInlineHeader) {
    contentPadding
  } else {
    val ld = androidx.compose.ui.platform.LocalLayoutDirection.current
    PaddingValues(
      start = contentPadding.calculateLeftPadding(ld),
      end = contentPadding.calculateRightPadding(ld),
      top = contentPadding.calculateTopPadding() + NEXT_ALARM_HEADER_RESERVE,
      bottom = contentPadding.calculateBottomPadding(),
    )
  }

  if (isLoading || alarms.isNotEmpty()) {
    LazyVerticalGrid(
      state = gridState,
      columns = GridCells.Fixed(2),
      modifier = modifier.fillMaxSize(),
      contentPadding = gridPadding,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (showInlineHeader) {
        item(
          span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) },
          key = "alarm_status_header_skeleton",
        ) {
          NextAlarmPill(
            alarms = alarms,
            collapseFraction = 0f,
            modifier = Modifier.padding(top = NEXT_ALARM_TOP_GAP, bottom = NEXT_ALARM_BOTTOM_GAP),
            isLoading = isLoading,
          )
        }
      }
      if (isLoading) {
        items((0 until 6).toList(), key = { "alarm_skeleton_$it" }) {
          AlarmTileSkeleton(is24Hour = is24Hour)
        }
      } else {
        items(alarms.indices.toList(), key = { "alarm_slot_$it" }) { index ->
          val alarm = alarms[index]
          AnimatedContent(
            targetState = index < revealedCount,
            transitionSpec = {
              val enterFrom = if (index % 2 == 0) 1 else -1
              (
                slideInVertically(tween(220)) { height -> enterFrom * height / 10 } +
                  fadeIn(tween(220)) +
                  scaleIn(initialScale = 0.96f, animationSpec = tween(220))
              ) togetherWith (
                slideOutVertically(tween(150)) { height -> -enterFrom * height / 12 } +
                  fadeOut(tween(150)) +
                  scaleOut(targetScale = 0.98f, animationSpec = tween(150))
              )
            },
            label = "alarmSkeletonToTile_$index",
          ) { revealed ->
            if (revealed) {
              AlarmTile(
                alarm,
                order,
                onToggle = { onToggle(alarm.id) },
                onEdit = { onEdit(alarm) },
                is24Hour = is24Hour,
              )
            } else {
              AlarmTileSkeleton(showLabel = alarm.label.isNotBlank(), is24Hour = is24Hour)
            }
          }
        }
      }
    }
  } else if (alarms.isEmpty()) {
    Column(
      modifier = modifier.fillMaxSize().padding(gridPadding),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      if (showInlineHeader) {
        NextAlarmPill(
          alarms = alarms,
          collapseFraction = 0f,
          modifier = Modifier.padding(top = NEXT_ALARM_TOP_GAP, bottom = NEXT_ALARM_BOTTOM_GAP),
        )
      }
      Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          modifier = Modifier.padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(76.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Outlined.AlarmOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(34.dp),
              )
            }
          }
          Text(
            text = "No alarms yet",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
          )
          Text(
            text = "Tap + to create your first alarm.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }
      }
    }
  }
}

@Composable
private fun AlarmTileSkeleton(showLabel: Boolean = true, is24Hour: Boolean = false) {
  val shimmer = rememberAlarmShimmerBrush()
  val density = LocalDensity.current

  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val tileWidth = maxWidth
    val inset = CONTENT_INSET_DP.dp
    val fit = fittedTime(meridiem = if (is24Hour) "" else "AM", tileWidth = tileWidth, target = inset)
    val hourCap = fit.cap
    val meridiemFit = if (is24Hour) null else rememberMeridiemFit("AM", "00", hourCap, ALARM_WEIGHT_ON)
    val timeToDays = (hourCap * MERIDIEM_GAP_FRACTION + 4.dp).coerceAtLeast(8.dp)
    val dayBlockWidth =
    (tileWidth - inset * 2 - SWITCH_VISUAL_W_DP.dp - 8.dp).coerceAtLeast(60.dp)
    val stretchedHourCap = hourCap * TIME_STRETCH_Y
    val labelGap = if (showLabel) 4.dp else 0.dp
    val labelHeight = if (showLabel) 18.dp else 0.dp
    val tileHeight =
      inset * 2 + stretchedHourCap + timeToDays + SWITCH_ROW_VISIBLE_DP.dp + labelGap + labelHeight

    val hourBounds = rememberInkBounds(
      "00",
      ClockFace.numerals(
        hourCap,
        ClockFace.CONDENSED,
        ClockFace.WEIGHT_ON,
        tabular = true,
        tracking = ClockFace.CONDENSED_TRACKING,
      ),
    )
    val minuteBounds = rememberInkBounds(
      "00",
      ClockFace.numerals(
        hourCap * MINUTE_CAP_FRACTION,
        ClockFace.CONDENSED,
        ClockFace.WEIGHT_ON,
        tabular = true,
        tracking = ClockFace.CONDENSED_TRACKING,
      ),
    )
    val meridiemBounds = if (!is24Hour && meridiemFit != null) {
      rememberInkBounds(
        "AM",
        ClockFace.capitals(
          hourCap * MERIDIEM_FRACTION,
          meridiemFit.width,
          tracking = ClockFace.CONDENSED_TRACKING,
        ),
      )
    } else {
      null
    }
    val hourWidth = with(density) { hourBounds.advance.toDp() }
    val minuteWidth = with(density) { minuteBounds.advance.toDp() }
    val meridiemWidth = meridiemBounds?.let { with(density) { it.advance.toDp() } } ?: 0.dp

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainer,
      shape = RoundedCornerShape(24.dp),
      modifier = Modifier.fillMaxWidth().height(tileHeight),
    ) {
      Column(
        modifier = Modifier
        .fillMaxSize()
        .padding(top = inset, bottom = inset),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Row(
          modifier = Modifier
          .fillMaxWidth()
          .padding(start = fit.padStart, end = fit.padEnd),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.Center,
        ) {
          AlarmShimmerBlock(
            shimmer,
            Modifier.width(hourWidth).height(stretchedHourCap),
            RoundedCornerShape(8.dp),
          )
          Spacer(Modifier.width(hourCap * GAP_FRACTION))
          Column(
            modifier = Modifier.height(stretchedHourCap),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (is24Hour) Arrangement.Center else Arrangement.SpaceBetween,
          ) {
            AlarmShimmerBlock(
              shimmer,
              Modifier
              .width(minuteWidth)
              .height(hourCap * MINUTE_CAP_FRACTION * TIME_STRETCH_Y),
              RoundedCornerShape(8.dp),
            )
            if (!is24Hour) {
              AlarmShimmerBlock(
                shimmer,
                Modifier
                .width(meridiemWidth)
                .height(hourCap * MERIDIEM_FRACTION),
                CircleShape,
              )
            }
          }
        }

        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(labelGap),
        ) {
          Row(
            modifier = Modifier
            .fillMaxWidth()
            .height(SWITCH_ROW_VISIBLE_DP.dp)
            .padding(horizontal = inset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.width(dayBlockWidth),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              repeat(7) {
                AlarmShimmerBlock(
                  shimmer,
                  Modifier.width(8.dp).height(12.dp),
                  RoundedCornerShape(3.dp),
                )
              }
            }
            Box(
              modifier = Modifier
              .width(SWITCH_VISUAL_W_DP.dp)
              .height(SWITCH_ROW_VISIBLE_DP.dp),
              contentAlignment = Alignment.CenterEnd,
            ) {
              AlarmShimmerBlock(shimmer, Modifier.width(40.dp).height(26.dp), CircleShape)
            }
          }
          if (showLabel) {
            AlarmShimmerBlock(
              shimmer,
              Modifier.fillMaxWidth(0.52f).height(10.dp),
              RoundedCornerShape(50),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AlarmShimmerBlock(
  brush: Brush,
  modifier: Modifier = Modifier,
  shape: RoundedCornerShape = RoundedCornerShape(50),
) {
  Box(modifier = modifier.clip(shape).background(brush))
}

/**
 * The one cap height every tile in the grid is set at.
 *
 * Everything here is linear in the cap. The numerals are ink-tight, the gap is a fraction of the
 * cap and the meridiem is a fraction of the cap, so one measurement at a reference size gives the
 * constant of proportionality and the answer is a division.
 *
 * ## Why this takes no arguments about *this* tile
 *
 * It used to. It solved the cap per tile from that tile's own **ink**, and returned a per-tile
 * shift that centred that ink. Both were wrong, and together they were the whole bug:
 *
 *  - **Ink varies with the digits.** At `wdth` 25 a four-digit time spans 0.645 em (`11:15`) to
 *    0.820 em (`06:40`) in proportional figures. On a 174 dp tile that is a 45 dp swing in the
 *    block's width.
 *  - **The ceiling always won.** Solved over all 720 times, the width fit *never* came in under
 *    the old `0.62 * tileHeight` ceiling. The cap was therefore always the ceiling, the fit never
 *    bound, and every one of those 45 dp went into slack instead of into the numeral.
 *  - **The shift then split that slack.** `06:40` filled the tile and sat on a 12.7 dp margin;
 *    `07:15` was 35 dp narrower and sat on a 22.5 dp one. Two tiles side by side, ten dp apart,
 *    for no reason a reader could see.
 *
 * The fix is upstream of all three: with tabular figures every time is the same number of identical
 * cells, so there is exactly one answer and it is the same for every tile. This function computes
 * it from `"00"` at [ClockFace.WEIGHT_ON], never from the tile's own time or weight, precisely so
 * that it cannot come out differently anywhere.
 *
 * It still divides by [available], so a wider or narrower tile still gets a cap that fits, and
 * [ceiling] still stops a wide tile growing the numeral down into the switch.
 *
 * The meridiem stays in the max for safety, though tabular minutes are now always the wider of the
 * two: `00` at 0.743 cap is 71.5 dp against `AM`'s 28 dp at 0.145 cap.
 */
private class TimeFit(val cap: Dp, val padStart: Dp, val padEnd: Dp)

@Composable
private fun fittedTime(meridiem: String, tileWidth: Dp, target: Dp): TimeFit {
  val density = LocalDensity.current
  val ref = REFERENCE_CAP_DP.dp
  // `WEIGHT_ON` whatever this tile's weight is, and "00" whatever its time is. Both are
  // deliberate: the answer has to be the *same number on every tile in the grid*, so it may not
  // depend on either. Armed is the wider of the two weights, so solving from it is also what
  // guarantees no tile overflows.
  val hourStyle = ClockFace.numerals(
    ref, ClockFace.CONDENSED, ClockFace.WEIGHT_ON,
    tabular = true, tracking = ClockFace.CONDENSED_TRACKING,
  )
  val minuteStyle = ClockFace.numerals(
    ref * MINUTE_CAP_FRACTION, ClockFace.CONDENSED, ClockFace.WEIGHT_ON,
    tabular = true, tracking = ClockFace.CONDENSED_TRACKING,
  )
  val meridiemStyle = ClockFace.capitals(
    ref * MERIDIEM_FRACTION, ClockFace.CONDENSED, tracking = ClockFace.CONDENSED_TRACKING,
  )
  val h = rememberInkBounds("00", hourStyle)
  val m = rememberInkBounds("00", minuteStyle)
  val a = rememberInkBounds(meridiem, meridiemStyle)

  return remember(h, m, a, tileWidth, target, density) {
    with(density) {
      // **Advance, not ink.** Ink is what varies between digits even when tabular has made
      // the cells identical, so fitting to ink puts the variation straight back into the
      // margins. The advance box is the grid the digits are set on, and it is the thing that
      // has to line up from tile to tile.
      val trailing = if (m.advance >= a.advance) m else a

      // Everything as a multiple of the cap, so the whole thing solves in closed form.
      //  k  is the block's advance
      //  lf is how far the hour's ink starts inside the block's leading edge
      //  rf is how far the trailing ink stops short of its trailing edge
      val k = (h.advance + maxOf(m.advance, a.advance)).toDp() / ref + GAP_FRACTION
      val lf = h.left.toDp() / ref
      val rf = trailing.right.toDp() / ref

      // Solve the cap that puts the **ink**, not the box, exactly [target] from both edges:
      //     target + lf*cap + k*cap + rf*cap + target = tileWidth
      // The two bearings are not equal: the hour's is at full size, the trailing element's at
      // 0.743 of it less a step of negative tracking. That is precisely why padding the box
      // symmetrically cannot square the two visible margins, and why an earlier "shift by half
      // the difference" only ever closed part of the gap. Solving for the ink leaves no gap.
      val cap = (tileWidth - target * 2f) / (k - lf - rf)

      // The block fills exactly, so this is nought. It is kept because it is what makes
      // the two *ink* margins equal rather than the two box margins, if a caller ever
      // clamps the cap.
      val slack = tileWidth - cap * k
      val padStart = (slack + cap * (rf - lf)) / 2f
      TimeFit(cap = cap, padStart = padStart, padEnd = slack - padStart)
    }
  }
}

/** The `wdth` that makes the meridiem as wide as the minutes, and the shift that squares them up. */
private class MeridiemFit(val width: Float, val offsetX: Dp)

/**
 * Stretches `AM`/`PM` on the **width axis** until its ink is exactly as wide as the minutes above
 * it, then nudges it so the two are concentric.
 *
 * Only possible because the minutes are now tabular: their ink is one width for every time, so
 * there is a single target to solve against rather than sixty. Solved by bisection on `wdth`
 * because ink width is monotonic in the axis but not linear in it. Measured, `AM` runs 0.269 of
 * the hour's cap at `wdth` 100 and 0.498 at 151, so a straight interpolation between the ends
 * misses by several dp in the middle.
 *
 * `AM` and `PM` land on different axis values (about 130 and 140), and that is the point: matching
 * their *widths* is what makes them interchangeable in the tile, and no single axis value does that
 * for both. Both sit comfortably inside the font's 25–151 range, so nothing is clamped and no
 * horizontal scale is involved: these are real widths the typeface was drawn to hold.
 */
@Composable
private fun rememberMeridiemFit(
  meridiem: String,
  minutes: String,
  hourCap: Dp,
  weight: Int,
): MeridiemFit {
  val resolver = LocalFontFamilyResolver.current
  val density = LocalDensity.current
  return remember(meridiem, minutes, hourCap, weight, density) {
    // Measured at the size it will be drawn at, and **not** at some multiple of it.
    //
    // `getTextBounds` reports whole pixels, so measuring larger and scaling down is the obvious
    // way to keep rounding out of the answer. It is wrong for this face: `opsz` is an axis here
    // and [ClockFace.capitals] drives it from the size, so a 4x measurement is of a differently
    // *shaped* glyph, and the `wdth` it solves comes out 3-6 dp narrow at the real size. Tried
    // and measured; the pixel of rounding it saves is not worth the width it costs.
    val minuteInk = inkBounds(
      resolver, density, minutes,
      ClockFace.numerals(
        hourCap * MINUTE_CAP_FRACTION, ClockFace.CONDENSED, weight,
        tracking = ClockFace.CONDENSED_TRACKING,
      ),
    )
    val cap = hourCap * MERIDIEM_FRACTION
    fun measure(w: Float) = inkBounds(
      resolver, density, meridiem,
      ClockFace.capitals(cap, w, tracking = ClockFace.CONDENSED_TRACKING),
    )

    var lo = ClockFace.CONDENSED
    var hi = 151f
    repeat(16) {
      val mid = (lo + hi) / 2f
      if (measure(mid).width < minuteInk.width) lo = mid else hi = mid
    }
    val width = (lo + hi) / 2f
    val fitted = measure(width)
    // Both are centred in the same column, so their *boxes* line up; the ink inside each does
    // not, because a capital's bearings are nothing like a digit's. Concentric ink is what the
    // eye reads as aligned.
    //
    // Two terms, and the second is easy to miss. Column width is `max(Wm, Wa)` and both boxes
    // are centred in it, so their origins already differ by half the difference of their
    // *advances* before any ink is considered. Leaving that out leaves the meridiem right of
    // where it belongs by an amount that depends on the minutes' bearings: measured, 4.5 px
    // under `15` but 8.0 px under `00`, because a tabular pair of zeros carries 64 units of
    // bearing each side against `15`'s 33 and 71. It reads as "some times line up and some
    // don't", which is exactly how it was reported.
    val boxOffset = (fitted.advance - minuteInk.advance) / 2f
    val minuteMid = minuteInk.left + minuteInk.width / 2f
    val meridiemMid = fitted.left + fitted.width / 2f
    MeridiemFit(width, with(density) { (boxOffset + minuteMid - meridiemMid).toDp() })
  }
}

/** Any size would do; widths are linear in the cap, so this only sets the measurement's precision. */
private const val REFERENCE_CAP_DP = 120f

@Composable
private fun AlarmTile(
  alarm: Alarm,
  order: List<DayOfWeek>,
  onToggle: () -> Unit,
  onEdit: () -> Unit,
  is24Hour: Boolean,
) {
  val armed = alarm.enabled
  val scheduledDate = remember(alarm.scheduledDateEpochDay) {
    alarm.scheduledDate?.takeIf { it.isAfter(LocalDate.now()) }
  }
  val scheduledDateLabel = remember(scheduledDate) {
    scheduledDate?.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))?.uppercase(Locale.US)
  }
  // Match reference design: green container when armed (secondaryContainer in CONCEPT palette),
  // pale lavender/surface container when disarmed.
  val container =
  if (armed) MaterialTheme.colorScheme.secondaryContainer
  else MaterialTheme.colorScheme.surfaceContainer
  val ink =
  if (armed) MaterialTheme.colorScheme.onSecondaryContainer
  else MaterialTheme.colorScheme.onSurfaceVariant
  val weight = if (armed) ALARM_WEIGHT_ON else ALARM_WEIGHT_OFF

  val hour12 = (alarm.time.hour % 12).takeIf { it != 0 } ?: 12
  val hourText = if (is24Hour) "%02d".format(alarm.time.hour) else "%02d".format(hour12)
  val meridiem = if (is24Hour) null else if (alarm.time.hour < 12) "AM" else "PM"
  val minutesText = "%02d".format(alarm.time.minute)
  val labelText = alarm.label.trim()
  val labelHeight = if (labelText.isNotEmpty()) 18.dp else 0.dp
  val labelGap = if (labelText.isNotEmpty()) 4.dp else 0.dp

  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val tileWidth = maxWidth
    val inset = CONTENT_INSET_DP.dp
    // Sized to fill the tile's **width**, which is the only dimension the grid fixes. `06:40` and
    // `11:22` are one width now that the figures are tabular, so this is one answer for the grid.
    val fit = fittedTime(meridiem = meridiem ?: "", tileWidth = tileWidth, target = inset)
    val hourCap = fit.cap
    val meridiemFit = if (meridiem != null) rememberMeridiemFit(meridiem, minutesText, hourCap, weight) else null
    val timeToDays = (hourCap * MERIDIEM_GAP_FRACTION + 4.dp).coerceAtLeast(8.dp)
    val dayBlockWidth = (tileWidth - inset * 2 - SWITCH_VISUAL_W_DP.dp - 8.dp).coerceAtLeast(60.dp)

    // **The height follows the content**, rather than the content being fitted into a fixed 184x250.
    //
    // That aspect came off the render, and it was right for the render's numerals, which had a cap
    // 0.62 of the tile. Ours is smaller: tabular figures are wider than the proportional ones the
    // render used, and the side inset went from 5 dp to 18, so solving for the width leaves a cap
    // of about 133 where 155 was assumed. A tile still 250 dp tall then has ~34 dp of surplus
    // height, and there is nowhere good to put it. Centring pools it at both ends (35 dp top and
    // bottom against 18 at the sides), while pinning the ends pools it in the middle (a 47 dp hole
    // between the time and the day row). Deriving the height instead means there is no surplus to
    // place: the inset is the same 18 dp on all four sides and the gap is back to the ~7 dp the
    // render specifies.
    //
    // Falls out at about 184x216, and the cap lands at 0.64 of the height. That is near enough
    // the render's 0.62 that the tile still reads as the same design.
    val stretchedHourCap = hourCap * TIME_STRETCH_Y
    val tileHeight =
      inset * 2 + stretchedHourCap + timeToDays + SWITCH_ROW_VISIBLE_DP.dp + labelGap + labelHeight

    Surface(
      color = container,
      shape = RoundedCornerShape(24.dp),
      modifier = Modifier
      .fillMaxWidth()
      .height(tileHeight)
      .clickable(onClick = onEdit)
      // One announcement for the whole tile. Otherwise a screen reader finds a bare Switch
      // beside a time it reads out digit by digit, and seven unlabelled day letters.
      .clearAndSetSemantics {
        contentDescription = buildString {
          if (is24Hour) {
            append("%02d:%02d".format(alarm.time.hour, alarm.time.minute))
          } else {
            append("%d:%02d %s".format(hour12, alarm.time.minute, meridiem))
          }
          if (alarm.label.isNotBlank()) append(", ${alarm.label}")
          append(", ${alarm.repeatLabel()}")
          if (scheduledDateLabel != null) {
            append(", scheduled for $scheduledDateLabel")
          }
          append(if (armed) ", on" else ", off")
          append(", double tap to edit")
        }
      },
    ) {
      Box(Modifier.fillMaxSize()) {
        Column(
          modifier = Modifier
          .fillMaxSize()
          .padding(top = inset, bottom = inset),
          verticalArrangement = Arrangement.SpaceBetween,
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Row(
            // Centred on the **advance box**, plus one grid-wide ink trim.
            //
            // The distinction is the whole fix. A *per-tile* ink shift, which is what
            // this used to do, makes a tile's own two margins equal at the price of
            // moving the block by a different amount on every tile, which is the
            // inconsistency you see when two tiles sit side by side. These paddings
            // come out of a solve against `"00"`, not against this tile, so they are
            // the same everywhere.
            modifier = Modifier
            .fillMaxWidth()
            .padding(start = fit.padStart, end = fit.padEnd),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.Center,
          ) {
            StretchedVertical(TIME_STRETCH_Y) {
              Numerals(
                text = hourText,
                capHeight = hourCap,
                color = ink,
                width = ClockFace.CONDENSED,
                weight = weight,
                tracking = ClockFace.CONDENSED_TRACKING,
              )
            }
            Spacer(Modifier.width(hourCap * GAP_FRACTION))
            // Minutes stretched vertically to match the tall condensed hour, while
            // AM/PM stays unstretched and aligned to the hour's bottom baseline.
            Column(
              modifier = Modifier.height(stretchedHourCap),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = if (meridiem == null) Arrangement.Center else Arrangement.SpaceBetween,
            ) {
              StretchedVertical(TIME_STRETCH_Y) {
                Numerals(
                  text = minutesText,
                  capHeight = hourCap * MINUTE_CAP_FRACTION,
                  color = ink,
                  width = ClockFace.CONDENSED,
                  weight = weight,
                  tracking = ClockFace.CONDENSED_TRACKING,
                )
              }
              if (meridiem != null && meridiemFit != null) {
                CapText(
                  text = meridiem,
                  capHeight = hourCap * MERIDIEM_FRACTION,
                  color = ink,
                  width = meridiemFit.width,
                  tracking = ClockFace.CONDENSED_TRACKING,
                  modifier = Modifier.offset(x = meridiemFit.offsetX),
                )
              }
            }
          }

          Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(labelGap),
          ) {
            Row(
              modifier = Modifier
              .fillMaxWidth()
              .height(SWITCH_ROW_VISIBLE_DP.dp)
              .padding(horizontal = inset),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              if (scheduledDateLabel != null) {
                ScheduledDateText(
                  dateLabel = scheduledDateLabel,
                  ink = if (armed) ink else ink.copy(alpha = 0.65f),
                  blockWidth = dayBlockWidth,
                )
              } else {
                DayLetters(alarm, order, ink, blockWidth = dayBlockWidth)
              }
              Box(
                modifier = Modifier.width(SWITCH_VISUAL_W_DP.dp).height(SWITCH_ROW_VISIBLE_DP.dp),
                contentAlignment = Alignment.CenterEnd,
              ) {
                Switch(
                  checked = armed,
                  onCheckedChange = { onToggle() },
                  modifier = Modifier.scale(0.84f),
                  colors = SwitchDefaults.colors(
                    checkedThumbColor = container,
                    checkedTrackColor = ink,
                    checkedBorderColor = Color.Transparent,
                    uncheckedThumbColor = ink,
                    uncheckedTrackColor = Color.Transparent,
                    uncheckedBorderColor = ink,
                  ),
                )
              }
            }
            if (labelText.isNotEmpty()) {
              Text(
                text = labelText,
                modifier = Modifier
                .fillMaxWidth()
                .height(labelHeight)
                .padding(horizontal = inset),
                style = MaterialTheme.typography.labelSmall.copy(
                  color = if (armed) ink else ink.copy(alpha = 0.72f),
                  fontWeight = FontWeight.Medium,
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}

/**
 * The repeat days, on the switch's own line.
 *
 * ## One text run, so the spacing is the font's
 *
 * Two earlier attempts gave each letter its own fixed-width box: first every box the same, then
 * each box sized to its own advance. Both are the same mistake in different clothes. A box
 * boundary is a wall the shaper cannot see across, so the side bearings the type designer drew get
 * overridden by an invented cell width and no kerning pair can apply. Equal boxes put 6.9 dp beside
 * `F` and 2.3 dp beside `T`; advance-sized boxes still left slack around every inactive letter,
 * because a light glyph is narrower than the bold cell it was centred in.
 *
 * So all seven are **one** [AnnotatedString], each letter a span carrying its own weight and
 * colour. The text engine then spaces them exactly as the font says to, which is the only
 * definition of "even" that the eye agrees with.
 *
 * ## And the block still cannot change width
 *
 * The switch sits beside this and must land in the same place on every tile, so the run is squeezed
 * to [DAY_BLOCK_DP] by a scale *derived* from its own measured width rather than tuned. A tile with
 * more bold letters squeezes a fraction harder (about 1.5 % between the extremes, some 0.2 dp on
 * a letter), and the block, and so the switch, does not move at all.
 *
 * [DAY_TRACKING_DP] is inside that squeeze, so tightening it hands the space straight to the
 * letters: block width fixed, tracking down, glyphs wider.
 */
@Composable
private fun DayLetters(alarm: Alarm, order: List<DayOfWeek>, ink: Color, blockWidth: Dp) {
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val bold = ClockFace.capitals(DAY_CAP_DP.dp, ClockFace.CONDENSED, weight = DAY_WEIGHT_ON)
  val light = ClockFace.capitals(DAY_CAP_DP.dp, ClockFace.CONDENSED, weight = DAY_WEIGHT_OFF)

  val text = remember(alarm.days, alarm.isOneShot, order, ink, bold, light) {
    buildAnnotatedString {
      order.forEach { day ->
        val on = !alarm.isOneShot && day in alarm.days
        withStyle(
          SpanStyle(
            fontFamily = (if (on) bold else light).fontFamily,
            fontWeight = FontWeight(if (on) DAY_WEIGHT_ON else DAY_WEIGHT_OFF),
            color = if (on) ink else ink.copy(alpha = 0.30f),
          )
        ) {
          append(day.name.take(1))
        }
      }
    }
  }

  val style = bold.copy(
    letterSpacing = with(density) { (DAY_TRACKING_DP.dp / bold.fontSize.toDp()).em },
  )
  val measuredW = measurer.measure(text, style).size.width.coerceAtLeast(1)
  val scaleX = with(density) { (blockWidth.toPx() / measuredW).coerceAtMost(1.05f) }

  StretchedCaps(text = text, style = style, capHeight = DAY_CAP_DP.dp, scaleX = scaleX)
}

/** Weight is the state, the same way it is on the numerals above. Not a second colour ramp. */
private const val DAY_WEIGHT_ON = 700
private const val DAY_WEIGHT_OFF = 400

@Composable
private fun ScheduledDateText(dateLabel: String, ink: Color, blockWidth: Dp) {
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val style = ClockFace.capitals(15.dp, ClockFace.CONDENSED, weight = DAY_WEIGHT_ON).copy(
    color = ink,
    letterSpacing = with(density) { (0.6.dp / ClockFace.capitalSizeFor(15.dp)).em },
  )
  val measuredW = remember(dateLabel, style) {
    measurer.measure(dateLabel, style).size.width.coerceAtLeast(1)
  }
  val scaleX = with(density) { (blockWidth.toPx() / measuredW).coerceAtMost(1f) }
  StretchedCaps(
    text = dateLabel,
    capHeight = 15.dp,
    color = ink,
    scaleX = scaleX,
    width = ClockFace.CONDENSED,
    weight = DAY_WEIGHT_ON,
  )
}

/** Stretches its child vertically around its top edge and reports the stretched layout height. */
@Composable
private fun StretchedVertical(scaleY: Float, content: @Composable () -> Unit) {
  Layout(content = content) { measurables, constraints ->
    val placeable = measurables.first().measure(constraints)
    val outH = (placeable.height * scaleY).roundToInt()
    layout(placeable.width, outH) {
      placeable.placeWithLayer(0, 0) {
        this.scaleY = scaleY
        transformOrigin = TransformOrigin(0.5f, 0f)
      }
    }
  }
}
