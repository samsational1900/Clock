package com.valarie.android.clock.ui

import android.Manifest
import android.content.Intent
import android.graphics.Matrix
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm as AlarmIcon
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Alarm as AlarmIconFilled
import androidx.compose.material.icons.rounded.HourglassFull
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public as PublicFilled
import androidx.compose.material.icons.rounded.Timer as TimerFilled
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.valarie.android.clock.alarm.Notifications
import com.valarie.android.clock.core.Alarm
import com.valarie.android.clock.core.WorldCity
import com.valarie.android.clock.data.ClockSettings
import com.valarie.android.clock.ui.screens.AlarmsScreen
import com.valarie.android.clock.ui.screens.NEXT_ALARM_COLLAPSED_HEIGHT
import com.valarie.android.clock.ui.screens.NEXT_ALARM_TOP_GAP
import com.valarie.android.clock.ui.screens.NextAlarmPill
import com.valarie.android.clock.ui.screens.StopwatchScreen
import com.valarie.android.clock.ui.screens.TimersScreen
import com.valarie.android.clock.ui.screens.WorldClockScreen
import com.valarie.android.clock.ui.sheets.*
import com.valarie.android.clock.ui.theme.ClockTheme
import kotlinx.coroutines.launch

private val DOCK_CLEARANCE = 20.dp
private val DOCK_RESERVE = DOCK_HEIGHT + DOCK_CLEARANCE + 12.dp

/** Eight-sided Material cookie shape for the top app bar settings avatar button. */
private val Cookie8SidedShape: Shape = object : Shape {
  private val polygon = RoundedPolygon.star(
    numVerticesPerRadius = 8,
    innerRadius = 0.80f,
    rounding = CornerRounding(radius = 0.28f),
  ).normalized()

  override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
    val path = polygon.toPath()
    val matrix = Matrix().apply { setScale(size.width, size.height) }
    path.transform(matrix)
    return Outline.Generic(path.asComposePath())
  }
}

class MainActivity : ComponentActivity() {

  /**
     * Which tab to open on.
     *
     * Tapping a timer or stopwatch notification should land on that tab, not on Alarms. The
     * activity is `singleTask`, so a second tap while it is already open arrives at [onNewIntent]
     * rather than through `onCreate`. Writing to state that the composition reads covers both.
     */
  private var startTab by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    installSplashScreen()
    super.onCreate(savedInstanceState)
    startTab = intent?.getStringExtra(Notifications.EXTRA_TAB)
    // Edge-to-edge is enabled inside ClockTheme, where the effective dark/light state is known
    // and the system-bar icon contrast can be set to match it.
    setContent { MainPage(startTab = startTab) }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    startTab = intent.getStringExtra(Notifications.EXTRA_TAB)
  }
}

enum class Tab(
  val label: String,
  val icon: ImageVector,
  val selectedIcon: ImageVector,
  val key: String,
) {
  ALARMS("Alarms", Icons.Outlined.AlarmIcon, Icons.Rounded.AlarmIconFilled, Notifications.TAB_ALARMS),
  WORLD("World Clock", Icons.Outlined.Public, Icons.Rounded.PublicFilled, "world"),
  TIMERS("Timers", Icons.Outlined.HourglassEmpty, Icons.Rounded.HourglassFull, Notifications.TAB_TIMERS),
  STOPWATCH("Stopwatch", Icons.Outlined.Timer, Icons.Rounded.TimerFilled, Notifications.TAB_STOPWATCH),
}

@Composable
fun MainPage(startTab: String? = null, vm: ClockViewModel = viewModel()) {
  val settings by vm.settings.collectAsStateWithLifecycle()
  val configuration = LocalConfiguration.current
  val isTablet = configuration.screenWidthDp >= 600

  ClockTheme(settings.theme) {
    val initialTab = remember(startTab) {
      startTab?.let { k -> Tab.entries.firstOrNull { it.key == k } } ?: Tab.ALARMS
    }
    val pagerState = rememberPagerState(
      initialPage = initialTab.ordinal,
      pageCount = { Tab.entries.size },
    )
    val tab = Tab.entries[pagerState.currentPage]
    var editing by remember { mutableStateOf<Alarm?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showMainSettings by remember { mutableStateOf(false) }
    var addingCity by remember { mutableStateOf(false) }
    var dockVisible by remember { mutableStateOf(true) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val alarmList by vm.alarmList.collectAsStateWithLifecycle()
    val alarms = alarmList.alarms
    val alarmGridState = rememberLazyGridState()
    val density = LocalDensity.current
    val collapseRangePx = remember(density) { with(density) { 80.dp.toPx() } }
    val alarmCollapseFraction by remember(alarmGridState, collapseRangePx) {
      derivedStateOf {
        if (alarmGridState.firstVisibleItemIndex > 0) 1f
        else (alarmGridState.firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
      }
    }
    val alarmsPageVisibility by remember(pagerState) {
      derivedStateOf {
        val pageOffset = (pagerState.currentPage + pagerState.currentPageOffsetFraction) - Tab.ALARMS.ordinal
        (1f - abs(pageOffset)).coerceIn(0f, 1f)
      }
    }
    val snackbarBottomOffset by animateDpAsState(
      targetValue = if (!isTablet && dockVisible) DOCK_HEIGHT + DOCK_CLEARANCE else 0.dp,
      animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
      label = "snackbarBottomOffset",
    )

    LaunchedEffect(startTab) {
      startTab?.let { k ->
        val target = Tab.entries.indexOfFirst { it.key == k }
        if (target >= 0 && target != pagerState.currentPage) {
          pagerState.animateScrollToPage(
            target,
            animationSpec = spring(
              dampingRatio = Spring.DampingRatioNoBouncy,
              stiffness = Spring.StiffnessMediumLow,
            ),
          )
        }
      }
    }
    LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress) {
      if (pagerState.isScrollInProgress) dockVisible = true
      else dockVisible = true
    }

    val selectTab: (Tab) -> Unit = { target ->
      scope.launch {
        pagerState.animateScrollToPage(
          target.ordinal,
          animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
          ),
        )
      }
    }

    // Only hide/show the floating dock after sustained vertical scroll consumed by a child.
    // Accumulating deltas per direction prevents micro-jitter, short lists, and overscroll bounces
    // from flickering the dock.
    val dockScrollConnection = remember {
      object : NestedScrollConnection {
        private var accumulatedY = 0f

        override fun onPostScroll(
          consumed: Offset,
          available: Offset,
          source: NestedScrollSource,
        ): Offset {
          if (source != NestedScrollSource.UserInput) return Offset.Zero
          if (consumed.y == 0f) return Offset.Zero
          // Reset accumulator when scroll direction flips.
          if ((accumulatedY > 0f && consumed.y < 0f) || (accumulatedY < 0f && consumed.y > 0f)) {
            accumulatedY = 0f
          }
          accumulatedY += consumed.y
          if (accumulatedY <= -56f && dockVisible) {
            dockVisible = false
            accumulatedY = 0f
          } else if (accumulatedY >= 28f && !dockVisible) {
            dockVisible = true
            accumulatedY = 0f
          }
          return Offset.Zero
        }
      }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
      LaunchedEffect(Unit) { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = {
          SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.padding(bottom = snackbarBottomOffset.coerceAtLeast(0.dp)),
          )
        },
        topBar = {
          val topBarBgAlpha = if (tab == Tab.ALARMS) alarmCollapseFraction else 0f
          TopAppBar(
            title = {
              val isAlarms = tab == Tab.ALARMS
              val f = if (isAlarms) alarmCollapseFraction else 0f
              // Fade the title as the pill begins moving into the app bar so the two never
              // compete for the same vertical space during the collapse gesture.
              val titleCollapse = if (isAlarms) (f / 0.36f).coerceIn(0f, 1f) else 0f
              val titleAlpha = 1f - titleCollapse
              val interaction = remember { MutableInteractionSource() }
              Text(
                tab.label,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier
                .graphicsLayer {
                  alpha = titleAlpha
                  if (isAlarms) {
                    translationY = -titleCollapse * 16.dp.toPx()
                    val s = lerp(1f, 0.94f, titleCollapse)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                  }
                }
                .clickable(
                  enabled = titleAlpha > 0.25f,
                  interactionSource = interaction,
                  indication = null,
                  onClickLabel = "Open ${tab.label.lowercase()} settings",
                ) { showSettings = true },
              )
            },
            actions = {
              Surface(
                onClick = { showMainSettings = true },
                shape = Cookie8SidedShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(end = 8.dp).size(44.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = "Settings",
                    modifier = Modifier.size(22.dp),
                  )
                }
              }
            },
            colors = TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.surface.copy(alpha = topBarBgAlpha),
              titleContentColor = MaterialTheme.colorScheme.onSurface,
            ),
          )
        },
      ) { padding ->
        if (isTablet) {
          // TABLET / LARGE DISPLAY: Vertical Dock on the Left
          // Scaffold's insets are already applied by the parent Row below.
          val body = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            bottom = 16.dp,
          )
          val edgeToEdge = PaddingValues(bottom = 16.dp)

          Row(
            modifier = Modifier
            .fillMaxSize()
            .padding(padding),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ClockDock(
              destinations = Tab.entries,
              selected = tab,
              onSelect = selectTab,
              showAdd = tab == Tab.ALARMS || tab == Tab.WORLD,
              addLabel = if (tab == Tab.WORLD) "Add city" else "Add alarm",
              onAdd = { if (tab == Tab.WORLD) addingCity = true else editing = vm.blankAlarm() },
              isVertical = true,
              modifier = Modifier.padding(start = 12.dp, end = 4.dp),
            )

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
              TabContent(pagerState, vm, settings, body, edgeToEdge, alarmGridState, onEdit = { editing = it }, onRemoveCity = { city ->
                  vm.removeCity(city.zone)
                  scope.launch {
                    val r = snackbar.showSnackbar(
                      message = "Removed ${city.city}",
                      actionLabel = "Undo",
                      duration = SnackbarDuration.Short,
                    )
                    if (r == SnackbarResult.ActionPerformed) vm.addCity(city)
                  }
              })
            }
          }
        } else {
          // MOBILE / PHONE DISPLAY: Floating horizontal dock over edge-to-edge scrolling content.
          val ld = LocalLayoutDirection.current
          val navBarBottom = padding.calculateBottomPadding()
          val underDock = DOCK_RESERVE + navBarBottom
          val body = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            bottom = underDock,
          )
          val edgeToEdge = PaddingValues(bottom = underDock)

          Box(
            modifier = Modifier
            .fillMaxSize()
            .padding(
              start = padding.calculateStartPadding(ld),
              end = padding.calculateEndPadding(ld),
              top = padding.calculateTopPadding(),
            )
            .nestedScroll(dockScrollConnection)
          ) {
            TabContent(pagerState, vm, settings, body, edgeToEdge, alarmGridState, onEdit = { editing = it }, onRemoveCity = { city ->
                vm.removeCity(city.zone)
                scope.launch {
                  val r = snackbar.showSnackbar(
                    message = "Removed ${city.city}",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short,
                  )
                  if (r == SnackbarResult.ActionPerformed) vm.addCity(city)
                }
            })

            AnimatedVisibility(
              visible = dockVisible,
              enter = slideInVertically(
                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                initialOffsetY = { it + (it / 2) },
              ) + scaleIn(
                 initialScale = 0.92f,
                 animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
               ) + fadeIn(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()),
              exit = slideOutVertically(
                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                targetOffsetY = { it + (it / 2) },
              ) + scaleOut(
                 targetScale = 0.92f,
                 animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
               ) + fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()),
              modifier = Modifier
              .align(Alignment.BottomCenter)
              .padding(bottom = DOCK_CLEARANCE + navBarBottom),
            ) {
              ClockDock(
                destinations = Tab.entries,
                selected = tab,
                onSelect = selectTab,
                showAdd = tab == Tab.ALARMS || tab == Tab.WORLD,
                addLabel = if (tab == Tab.WORLD) "Add city" else "Add alarm",
                onAdd = { if (tab == Tab.WORLD) addingCity = true else editing = vm.blankAlarm() },
                isVertical = false,
              )
            }
          }
        }
      }

      // Gesture-driven collapsing Next Alarm pill that glides smoothly from below TopAppBar
      // directly into the TopAppBar slot alongside the Cookie settings button.
      if (alarmsPageVisibility > 0.001f) {
        val f = alarmCollapseFraction
        val topBarH = 60.dp
        val expandedY = topBarH + NEXT_ALARM_TOP_GAP
        val collapsedY = (topBarH - NEXT_ALARM_COLLAPSED_HEIGHT) / 2
        val currentY = lerpDp(expandedY, collapsedY, f)
        val startPad = 16.dp
        val endPad = lerpDp(16.dp, 68.dp, f)
        val pageOffsetX = (pagerState.currentPage + pagerState.currentPageOffsetFraction) - Tab.ALARMS.ordinal

        Box(
          modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(top = currentY, start = startPad, end = endPad)
          .graphicsLayer {
            alpha = alarmsPageVisibility
            translationX = -pageOffsetX * size.width * 0.25f
          },
        ) {
          NextAlarmPill(
            alarms = alarms,
            collapseFraction = f,
            isLoading = !alarmList.loaded,
          )
        }
      }
    }

    editing?.let { draft ->
      AlarmEditSheet(
        initial = draft,
        weekStart = settings.alarms.weekStart,
        onDismiss = { editing = null },
        onSave = { vm.saveAlarm(it) },
        onDelete = if (draft.id == 0L) null else ({ id -> vm.deleteAlarm(id) }),
      )
    }

    if (addingCity) {
      val cities by vm.cities.collectAsStateWithLifecycle()
      val now by rememberWallTicker(60_000L)
      AddCitySheet(
        existing = cities,
        home = vm.homeZone,
        nowUtcMillis = now,
        onAdd = vm::addCity,
        onDismiss = { addingCity = false },
      )
    }

    if (showMainSettings) {
      AppSettingsSheet(settings, vm::updateSettings) { showMainSettings = false }
    }

    if (showSettings) {
      when (tab) {
        Tab.ALARMS -> AlarmSettingsSheet(settings, vm::updateSettings) { showSettings = false }
        Tab.WORLD -> WorldSettingsSheet(settings, vm::updateSettings) { showSettings = false }
        Tab.TIMERS -> TimerSettingsSheet(settings, vm::updateSettings) { showSettings = false }
        Tab.STOPWATCH -> StopwatchSettingsSheet(settings, vm::updateSettings) { showSettings = false }
      }
    }
  }
}

@Composable
private fun TabContent(
  pagerState: PagerState,
  vm: ClockViewModel,
  settings: ClockSettings,
  body: PaddingValues,
  edgeToEdge: PaddingValues,
  alarmGridState: LazyGridState,
  onEdit: (Alarm) -> Unit,
  onRemoveCity: (WorldCity) -> Unit,
) {
  HorizontalPager(
    state = pagerState,
    beyondViewportPageCount = 1,
    modifier = Modifier.fillMaxSize().clipToBounds(),
  ) { page ->
    val current = Tab.entries[page]
    val surfaceColor = MaterialTheme.colorScheme.surface
    // Clip each page strictly to its own bounds and fade completely to 0 at distance 1
    // so content from adjacent pages never bleeds into the active page.
    Box(
      modifier = Modifier
      .fillMaxSize()
      .clipToBounds()
      .background(surfaceColor)
      .graphicsLayer {
        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
        .coerceIn(-1f, 1f)
        val distance = abs(pageOffset)
        val visibility = (1f - distance).coerceIn(0f, 1f)
        alpha = visibility
        val scale = lerp(0.95f, 1f, visibility)
        scaleX = scale
        scaleY = scale
        clip = true
      },
    ) {
      when (current) {
        Tab.ALARMS -> {
          val pageAlarmList by vm.alarmList.collectAsStateWithLifecycle()
          AlarmsScreen(
            alarms = pageAlarmList.alarms,
            isLoading = !pageAlarmList.loaded,
            weekStart = settings.alarms.weekStart,
            onToggle = vm::toggleAlarm,
            onEdit = onEdit,
            contentPadding = body,
            gridState = alarmGridState,
            showInlineHeader = false,
          )
        }

        Tab.WORLD -> {
          val cityList by vm.worldCityList.collectAsStateWithLifecycle()
          val now by rememberWallTicker()
          WorldClockScreen(
            cities = cityList.cities,
            home = vm.homeZone,
            nowUtcMillis = now,
            settings = settings.world,
            onRemove = onRemoveCity,
            contentPadding = edgeToEdge,
            isLoading = !cityList.loaded,
            isActive = pagerState.currentPage == page,
          )
        }

        Tab.TIMERS -> {
          val timer by vm.timer.collectAsStateWithLifecycle()
          val now by rememberElapsedTicker(active = timer != null)
          TimersScreen(
            timer = timer,
            draft = vm.draftDuration,
            nowElapsedMillis = now,
            onDigit = vm::pressDigit,
            onBackspace = vm::backspace,
            onWind = vm::windToMinutes,
            onStart = { vm.startTimer() },
            onPauseResume = { vm.pauseOrResumeTimer() },
            onAddTen = { vm.addTenSeconds() },
            onCancel = { vm.cancelTimer() },
            contentPadding = edgeToEdge,
          )
        }

        Tab.STOPWATCH -> {
          val sw by vm.stopwatch.collectAsStateWithLifecycle()
          val now by rememberElapsedTicker(active = sw.running)
          StopwatchScreen(
            stopwatch = sw,
            nowElapsedMillis = now,
            onToggle = { vm.toggleStopwatch() },
            onLap = { vm.lap() },
            onReset = { vm.resetStopwatch() },
            contentPadding = edgeToEdge,
          )
        }
      }
    }
  }
}
