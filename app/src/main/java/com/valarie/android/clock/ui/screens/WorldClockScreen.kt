package com.valarie.android.clock.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.valarie.android.clock.core.WorldCity
import com.valarie.android.clock.data.CityWeather
import com.valarie.android.clock.data.HomeLocationCache
import com.valarie.android.clock.data.HomeLocationPlace
import com.valarie.android.clock.data.WeatherRepository
import com.valarie.android.clock.data.WorldClockSettings
import com.valarie.android.clock.ui.rememberDeviceUses24HourFormat
import com.valarie.android.clock.ui.theme.ClockFace
import com.valarie.android.clock.ui.theme.Numerals
import com.valarie.android.clock.ui.theme.clockFaceFamily
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The world clock.
 *
 * Its hero is the concept's own idea and, as far as I can find, unique to it: **one dial with a
 * hand per city**, each hand tipped with a capsule carrying that city's name. Where every other
 * world clock makes you read six rows to answer "who is awake", this answers it as a shape. The
 * cities clustered near the bottom of the dial are the ones in the small hours.
 *
 * Its honest failure mode is on screen too: two cities on the same offset put their capsules in
 * exactly the same place. London and Algiers do it for most of the year. The dial draws them in
 * order and the list underneath is the fallback, which is why the list is not optional.
 */
private const val ROW_HEIGHT_DP = 112

@SuppressLint("MissingPermission")
@Composable
private fun rememberHomeLocationPlace(active: Boolean): HomeLocationPlace? {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val locationManager = remember(context) {
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }
    var locationEnabled by remember(locationManager) {
        mutableStateOf(isDeviceLocationEnabled(locationManager))
    }
    var hasLocationPermission by remember(context) {
        mutableStateOf(hasWorldClockLocationPermission(context))
    }
    var permissionRequested by rememberSaveable { mutableStateOf(false) }
    var currentLocation by remember(context) { mutableStateOf<Location?>(null) }
    var providerRevision by remember(locationManager) { mutableIntStateOf(0) }
    var gpsPlace by remember(context) { mutableStateOf(HomeLocationCache.read(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        // Precise access is required. If the user grants approximate-only access, keep the
        // timezone-based home place instead of treating it as a GPS-quality location.
        hasLocationPermission = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
    }

    LaunchedEffect(active, locationEnabled, hasLocationPermission, permissionRequested) {
        if (active && locationEnabled && !hasLocationPermission && !permissionRequested) {
            permissionRequested = true
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    DisposableEffect(lifecycleOwner, locationManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                locationEnabled = isDeviceLocationEnabled(locationManager)
                hasLocationPermission = hasWorldClockLocationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(active, locationManager, locationEnabled, hasLocationPermission, providerRevision) {
        if (!active || !locationEnabled || !hasLocationPermission) {
            currentLocation = null
            onDispose {}
        } else {
            val gpsProviderEnabled = runCatching {
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            }.getOrDefault(false)
            val networkProviderEnabled = runCatching {
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(false)
            val provider = when {
                hasFineWorldClockLocationPermission(context) && gpsProviderEnabled ->
                    LocationManager.GPS_PROVIDER
                networkProviderEnabled -> LocationManager.NETWORK_PROVIDER
                gpsProviderEnabled -> LocationManager.GPS_PROVIDER
                else -> null
            }
            if (provider == null) {
                currentLocation = null
                onDispose {}
            } else {
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        currentLocation = location
                    }

                    override fun onProviderDisabled(providerName: String) {
                        currentLocation = null
                        locationEnabled = isDeviceLocationEnabled(locationManager)
                        providerRevision += 1
                    }

                    override fun onProviderEnabled(providerName: String) {
                        locationEnabled = isDeviceLocationEnabled(locationManager)
                        providerRevision += 1
                    }
                }

                runCatching { locationManager.getLastKnownLocation(provider) }
                .onSuccess { currentLocation = it }
                runCatching {
                    locationManager.requestLocationUpdates(
                        provider,
                        60_000L,
                        250f,
                        listener,
                        Looper.getMainLooper(),
                    )
                }
                onDispose { runCatching { locationManager.removeUpdates(listener) } }
            }
        }
    }

    val location = currentLocation
    LaunchedEffect(location?.latitude, location?.longitude) {
        if (location != null) {
            val resolved = withContext(Dispatchers.IO) {
                reverseGeocodeWorldClockPlace(context, location)
            }
            if (resolved != null) {
                gpsPlace = resolved
                HomeLocationCache.write(context, resolved)
            }
        }
    }
    return gpsPlace
}

private fun isDeviceLocationEnabled(locationManager: LocationManager): Boolean =
runCatching { LocationManagerCompat.isLocationEnabled(locationManager) }.getOrDefault(false)

private fun hasWorldClockLocationPermission(context: Context): Boolean =
hasFineWorldClockLocationPermission(context)

private fun hasFineWorldClockLocationPermission(context: Context): Boolean =
ContextCompat.checkSelfPermission(
    context,
    Manifest.permission.ACCESS_FINE_LOCATION,
) == PackageManager.PERMISSION_GRANTED

@Suppress("DEPRECATION")
private fun reverseGeocodeWorldClockPlace(context: Context, location: Location): HomeLocationPlace? {
    if (!Geocoder.isPresent()) return null
    val address = runCatching {
        Geocoder(context, Locale.getDefault())
        .getFromLocation(location.latitude, location.longitude, 1)
        ?.firstOrNull()
    }.getOrNull() ?: return null
    val city = address.locality
    ?: address.subAdminArea
    ?: address.adminArea
    ?: return null
    val region = address.countryName ?: address.adminArea.orEmpty()
    return HomeLocationPlace(city = city, region = region)
}

@Composable
fun WorldClockScreen(
    cities: List<WorldCity>,
    home: ZoneId,
    nowUtcMillis: Long,
    settings: WorldClockSettings,
    onRemove: (WorldCity) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isActive: Boolean = true,
) {
    val use24h = rememberDeviceUses24HourFormat()
    val measurer = rememberTextMeasurer()
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val collapseState = remember { mutableFloatStateOf(0f) }
    val gpsPlace = rememberHomeLocationPlace(isActive)
    val homeCity = remember(home, gpsPlace) {
        val fallback = HomeLocationCache.fromTimeZone(home)
        WorldCity(
            zone = home,
            // Keep a cached reverse-geocoded place offline. If no location has ever resolved,
            // use the device timezone's city instead of the unhelpful "Current location" label.
            city = gpsPlace?.city ?: fallback.city,
            region = gpsPlace?.region?.takeIf(String::isNotBlank) ?: fallback.region,
        )
    }
    val displayCities = remember(cities, home, homeCity) {
        buildList {
            add(homeCity)
            addAll(cities.filterNot { it.zone == home })
        }
    }
    var weatherByZone by remember { mutableStateOf<Map<String, CityWeather?>>(emptyMap()) }
    var loadedWeatherZones by remember { mutableStateOf<Set<String>>(emptySet()) }
    displayCities.forEach { city ->
        key(city.zone.id) {
            LaunchedEffect(isLoading, isActive, city.city) {
                if (isLoading || !isActive) return@LaunchedEffect
                loadedWeatherZones = loadedWeatherZones - city.zone.id
                weatherByZone = weatherByZone - city.zone.id
                val result = runCatching { WeatherRepository.fetch(city.city) }.getOrNull()
                weatherByZone = weatherByZone + (city.zone.id to result)
                loadedWeatherZones = loadedWeatherZones + city.zone.id
            }
        }
    }
    val shimmer = rememberWorldClockShimmerBrush()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val collapsedHeaderHeight = 68.dp
        val dialSize = (maxWidth - 108.dp).coerceAtLeast(0.dp)
        val expandedHeaderHeight = (dialSize + 16.dp).coerceAtLeast(collapsedHeaderHeight)
        val collapseDistance = (expandedHeaderHeight - collapsedHeaderHeight).coerceAtLeast(0.dp)
        val collapseRangePx = with(density) { collapseDistance.toPx() }.coerceAtLeast(1f)
        val scrollConnection = remember(listState, collapseRangePx) {
            object : NestedScrollConnection {
                private fun consume(deltaY: Float): Offset {
                    val oldCollapse = collapseState.floatValue
                    val nextCollapse = (oldCollapse - deltaY / collapseRangePx).coerceIn(0f, 1f)
                    collapseState.floatValue = nextCollapse
                    return Offset(0f, (oldCollapse - nextCollapse) * collapseRangePx)
                }

                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset = when {
                    available.y < 0f -> consume(available.y)
                    available.y > 0f && !listState.canScrollBackward -> consume(available.y)
                    else -> Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset = if (available.y > 0f) consume(available.y) else Offset.Zero

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    val current = collapseState.floatValue
                    if (current > 0f && current < 1f) {
                        val target = when {
                            available.y < -300f -> 1f
                            available.y > 300f -> 0f
                            current >= 0.5f -> 1f
                            else -> 0f
                        }
                        animate(
                            initialValue = current,
                            targetValue = target,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ) { value, _ ->
                            collapseState.floatValue = value
                        }
                    }
                    return Velocity.Zero
                }
            }
        }
        val collapse = collapseState.floatValue.coerceIn(0f, 1f)
        val headerHeight = expandedHeaderHeight - collapseDistance * collapse

        Column(
            modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollConnection)
            .padding(top = contentPadding.calculateTopPadding()),
        ) {
            // This header is in the same layout flow as the city list. Nested scroll consumes
            // movement to collapse it before the list scrolls, then expands it after the list
            // returns to its top edge, like an exit-until-collapsed app bar.
            Box(
                modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight)
                .clipToBounds()
                .padding(8.dp),
            ) {
                // Keep the dial at its natural drawing size and scale the whole layer from the top
                // center, so hands, labels, and strokes shrink together instead of being redrawn smaller.
                val analogueScale = 1f - collapse
                // Finish the analog fade before beginning the digital readout fade.
                val digitalFadeStart = 0.55f
                val analogueFadeProgress = (collapse / digitalFadeStart).coerceIn(0f, 1f)
                val analogueAlpha = 1f - analogueFadeProgress.pow(1.12f)
                val digitalAlpha =
                ((collapse - digitalFadeStart) / (1f - digitalFadeStart)).coerceIn(0f, 1f)
                CityDial(
                    cities = displayCities,
                    loadedZones = loadedWeatherZones,
                    isLoading = isLoading,
                    shimmer = shimmer,
                    nowUtcMillis = nowUtcMillis,
                    measurer = measurer,
                    modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(dialSize)
                    .graphicsLayer {
                        scaleX = analogueScale
                        scaleY = analogueScale
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                        alpha = analogueAlpha
                    },
                )
                val digitalModifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = dialSize * 0.5f * (1f - collapse))
                .graphicsLayer { alpha = digitalAlpha }
                if (isLoading || home.id !in loadedWeatherZones) {
                    CompactWorldClockTimeSkeleton(
                        is24Hour = use24h,
                        shimmer = shimmer,
                        modifier = digitalModifier,
                    )
                } else {
                    CompactWorldClockTime(
                        zone = home,
                        nowUtcMillis = nowUtcMillis,
                        is24Hour = use24h,
                        modifier = digitalModifier,
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isLoading) {
                    itemsIndexed((0 until 4).toList(), key = { _, index -> "world_city_loading_$index" }) { index, _ ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = cityRowShape(index, 4),
                            modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(ROW_HEIGHT_DP.dp)
                            .animateItem(),
                        ) {
                            CityRowSkeletonContent()
                        }
                    }
                } else {
                    itemsIndexed(displayCities, key = { _, city -> city.zone.id }) { index, city ->
                        CityRow(
                            city = city,
                            isHome = index == 0,
                            weather = weatherByZone[city.zone.id],
                            home = home,
                            nowUtcMillis = nowUtcMillis,
                            use24h = use24h,
                            showSeconds = settings.showSeconds,
                            onRemove = { onRemove(city) },
                            cornerShape = cityRowShape(index, displayCities.size),
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberWorldClockShimmerBrush(): Brush {
    val base = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val highlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f)
    val transition = rememberInfiniteTransition(label = "worldClockShimmer")
    val offset by transition.animateFloat(
        initialValue = -420f,
        targetValue = 620f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "worldClockShimmerOffset",
    )
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(offset, 0f),
        end = Offset(offset + 360f, 220f),
    )
}

@Composable
private fun CompactWorldClockTimeSkeleton(
    is24Hour: Boolean,
    shimmer: Brush,
    modifier: Modifier = Modifier,
) {
    val use24h = is24Hour

    BoxWithConstraints(modifier = modifier) {
        val capHeight = (maxWidth / 6f).coerceIn(22.dp, 44.dp)
        Box(
            modifier = Modifier.fillMaxWidth().height(capHeight + 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(8) { index ->
                    if (index == 2 || index == 5) {
                        ShimmerBlock(
                            shimmer,
                            Modifier.width(5.dp).height(capHeight * 0.32f),
                        )
                    } else {
                        ShimmerBlock(
                            shimmer,
                            Modifier.width(capHeight * 0.40f).height(capHeight * 0.66f),
                        )
                    }
                }
            }
            if (!use24h) {
                ShimmerBlock(
                    shimmer,
                    Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp, top = 5.dp)
                    .width(20.dp)
                    .height(12.dp),
                )
            }
        }
    }
}

@Composable
private fun CityDial(
    cities: List<WorldCity>,
    loadedZones: Set<String>,
    isLoading: Boolean,
    shimmer: Brush,
    nowUtcMillis: Long,
    measurer: TextMeasurer,
    modifier: Modifier = Modifier,
) {
    val face = MaterialTheme.colorScheme.surfaceContainerHighest
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val ghost = MaterialTheme.colorScheme.onSurfaceVariant

    val hourStyle = MaterialTheme.typography.headlineMedium.copy(color = ghost.copy(alpha = .45f))
    val pillStyle = MaterialTheme.typography.labelSmall.copy(
        color = onAccent,
        fontWeight = FontWeight.SemiBold,
    )

    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        val noCitiesReady = loadedZones.isEmpty()
        if (isLoading || noCitiesReady) {
            drawCircle(brush = shimmer, radius = r, center = c)
        } else {
            drawCircle(color = face, radius = r, center = c)
        }

        if (isLoading) {
            val placeholderAngles = listOf(-90f, -18f, 54f, 126f, 198f)
            placeholderAngles.forEach { angle ->
                val rad = angle * PI.toFloat() / 180f
                val tip = Offset(
                    c.x + cos(rad) * (r - 62.dp.toPx()),
                    c.y + sin(rad) * (r - 62.dp.toPx()),
                )
                drawLine(shimmer, start = c, end = tip, strokeWidth = 2.dp.toPx())
                rotate(degrees = angle, pivot = tip) {
                    drawRoundRect(
                        shimmer,
                        topLeft = Offset(tip.x - 24.dp.toPx(), tip.y - 8.dp.toPx()),
                        size = Size(48.dp.toPx(), 16.dp.toPx()),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                    )
                }
            }
            drawCircle(shimmer, radius = 7.dp.toPx(), center = c)
            return@Canvas
        }

        // 12 / 3 / 6 / 9 set large and ghosted; the rest are dots. Straight from the render.
        for (i in 0 until 12) {
            val a = (i / 12f) * 2f * PI.toFloat() - PI.toFloat() / 2f
            val p = Offset(c.x + cos(a) * (r - 44.dp.toPx()), c.y + sin(a) * (r - 44.dp.toPx()))
            if (i % 3 == 0) {
                val label = if (i == 0) "12" else i.toString()
                val m = measurer.measure(label, hourStyle)
                drawText(m, topLeft = Offset(p.x - m.size.width / 2f, p.y - m.size.height / 2f))
            } else {
                if (noCitiesReady) drawCircle(shimmer, radius = 3.5.dp.toPx(), center = p)
                else drawCircle(accent.copy(alpha = .45f), radius = 3.5.dp.toPx(), center = p)
            }
        }

        cities.forEach { city ->
            val ready = city.zone.id in loadedZones
            val local = city.timeAt(nowUtcMillis)
            val hours12 = (local.hour % 12) + local.minute / 60f
            val angle = hours12 / 12f * 360f - 90f
            val rad = angle * PI.toFloat() / 180f
            val len = r - 62.dp.toPx()
            val tip = Offset(c.x + cos(rad) * len, c.y + sin(rad) * len)

            if (ready) drawLine(accent, start = c, end = tip, strokeWidth = 2.dp.toPx())
            else drawLine(shimmer, start = c, end = tip, strokeWidth = 2.dp.toPx())

            val padH = 7.dp.toPx()
            val h = 18.dp.toPx()
            val m = if (ready) measurer.measure(city.city, pillStyle) else null
            val w = if (m != null) m.size.width + padH * 2 else 48.dp.toPx()
            val flip = if (angle.mod(360f) in 90f..270f) 180f else 0f
            rotate(degrees = angle + flip, pivot = tip) {
                if (ready) {
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(tip.x - w / 2f, tip.y - h / 2f),
                        size = Size(w, h),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f),
                    )
                    drawText(
                        m!!,
                        topLeft = Offset(tip.x - m.size.width / 2f, tip.y - m.size.height / 2f),
                    )
                } else {
                    drawRoundRect(
                        shimmer,
                        topLeft = Offset(tip.x - w / 2f, tip.y - h / 2f),
                        size = Size(w, h),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f),
                    )
                }
            }
        }
        if (noCitiesReady) {
            drawCircle(brush = shimmer, radius = 7.dp.toPx(), center = c)
        } else {
            drawCircle(color = accent, radius = 7.dp.toPx(), center = c)
        }
    }
}

@Composable
private fun CompactWorldClockTime(
    zone: ZoneId,
    nowUtcMillis: Long,
    is24Hour: Boolean,
    modifier: Modifier = Modifier,
) {
    val use24h = is24Hour
    val local = java.time.Instant.ofEpochMilli(nowUtcMillis).atZone(zone)
    val hour = if (use24h) local.hour else (local.hour % 12).takeIf { it != 0 } ?: 12
    val time = buildString {
        append("%02d:%02d:%02d".format(hour, local.minute, local.second))
    }
    val foreground = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val subdued = MaterialTheme.colorScheme.onSurfaceVariant

    BoxWithConstraints(modifier = modifier) {
        // Keep the readout large like the reference, while fitting narrower phone screens.
        val capHeight = (maxWidth / 6f).coerceIn(22.dp, 44.dp)
        val colonStyle = androidx.compose.ui.text.TextStyle(
            fontFamily = clockFaceFamily(
                opticalSize = capHeight.value,
                width = 100f,
                weight = 550,
            ),
            fontSize = (capHeight.value * 0.65f).sp,
            color = accent,
        )
        Box(
            modifier = Modifier.fillMaxWidth().height(capHeight + 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                time.forEachIndexed { index, character ->
                    AnimatedContent(
                        targetState = character,
                        transitionSpec = { floatingVerticalSpec() },
                        label = "worldClockReadoutChar$index",
                        modifier = Modifier.height(capHeight + 6.dp).clipToBounds(),
                        contentAlignment = Alignment.Center,
                    ) { digit ->
                        if (digit.isDigit()) {
                            Numerals(
                                text = digit.toString(),
                                capHeight = capHeight,
                                color = if (index < 2) foreground else accent,
                                width = 82f,
                                weight = 600,
                                tabular = true,
                                tracking = 0.008f,
                            )
                        } else {
                            Text(text = digit.toString(), style = colonStyle)
                        }
                    }
                }
            }
            if (!use24h) {
                Text(
                    text = if (local.hour < 12) "AM" else "PM",
                    style = ClockFace.capitals(
                        capHeight = capHeight * 0.34f,
                        width = 75f,
                        weight = 550,
                        tracking = 0.01f,
                    ).copy(color = subdued),
                    modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp, top = 5.dp),
                )
            }
        }
    }
}

private fun cityRowShape(index: Int, count: Int): RoundedCornerShape {
    if (count <= 1) return RoundedCornerShape(20.dp)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = 20.dp,
            topEnd = 20.dp,
            bottomEnd = 10.dp,
            bottomStart = 10.dp,
        )
        count - 1 -> RoundedCornerShape(
            topStart = 10.dp,
            topEnd = 10.dp,
            bottomEnd = 20.dp,
            bottomStart = 20.dp,
        )
        else -> RoundedCornerShape(10.dp)
    }
}

/**
* A city row.
*
* Measured, and much larger than a list item: **128 dp tall on a 2 dp gap**, so the pitch is 130.
* The right end is a true semicircle (the corner radius is exactly half the row height), not a
* 24-28 dp rounded corner. Two earlier passes had these at 56 and then 88 dp, and both read as an
* ordinary list; at 128 the time can be set at display size, which is the point. The time is the
* content and the city is its label, not the other way round.
*/
/**
 * A city, removable by swiping it away to the left.
 *
 * `SwipeToDismissBox` is the component for this, and the spec's rule for a swipeable container is
 * "one swipe action", which is why only end-to-start is enabled and start-to-end is off, rather
 * than offering two directions that do the same thing. The revealed layer is the error container
 * with a trailing bin, which is the standard destructive treatment and reads before the row has
 * travelled far enough to commit.
 *
 * It replaces a long-press and a confirmation dialog. The dialog was defensible while the gesture
 * was invisible; with a swipe, the gesture is deliberate enough to stand on its own, and the safety
 * net moves to an Undo snackbar. That is both the documented mitigation and less work to use than a
 * dialog you have to answer every time.
 */
@OptIn(ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CityRow(
    city: WorldCity,
    isHome: Boolean,
    weather: CityWeather?,
    home: ZoneId,
    nowUtcMillis: Long,
    use24h: Boolean,
    showSeconds: Boolean,
    onRemove: () -> Unit,
    cornerShape: RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    val local = city.timeAt(nowUtcMillis)
    val night = city.isNight(nowUtcMillis)

    val clock = buildString {
        if (use24h) {
            append("%02d:%02d".format(local.hour, local.minute))
        } else {
            append("%02d:%02d".format((local.hour % 12).takeIf { it != 0 } ?: 12, local.minute))
        }
        if (showSeconds) append(":%02d".format(local.second))
    }
    val meridiem = if (use24h) null else if (local.hour < 12) "AM" else "PM"
    val offsetCompact = remember(home, city.zone, nowUtcMillis / 60_000L) {
        val instant = java.time.Instant.ofEpochMilli(nowUtcMillis)
        val deltaSec = city.zone.rules.getOffset(instant).totalSeconds -
        home.rules.getOffset(instant).totalSeconds
        if (deltaSec == 0) {
            if (isHome) "+0h" else "Same time"
        } else {
            val sign = if (deltaSec > 0) "+" else "-"
            val absSec = kotlin.math.abs(deltaSec)
            val hrs = absSec / 3600
            val mins = (absSec % 3600) / 60
            if (mins == 0) "$sign${hrs}h" else "$sign${hrs}h ${mins}m"
        }
    }

    // A plain `remember`, not `rememberSwipeToDismissBoxState`.
    //
    // That helper is *saveable* and LazyColumn restores saved state per item key, so a city that
    // is swiped away and then comes back, whether by Undo or by adding it again, lands on its old
    // saved `EndToStart` value. `SwipeToDismissBox` then sees a box that is already dismissed and
    // fires `onDismiss` on its first composition, deleting the row the instant it returns. The
    // symptom is baffling from the outside: the store logs the city restored and the screen stays
    // empty. Swipe offset is transient gesture state and has no business outliving the row.
    val state = remember(city.zone.id) {
        SwipeToDismissBoxState(
            initialValue = SwipeToDismissBoxValue.Settled,
            positionalThreshold = { distance: Float -> distance * 0.5f },
        )
    }
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        // One swipe action per container, per the spec. Two directions doing the same thing is not
        // twice the affordance, it is a coin flip about whether the row came back.
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = !isHome,
        onDismiss = { if (!isHome) onRemove() },
        backgroundContent = {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = cornerShape,
                modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(ROW_HEIGHT_DP.dp),
            ) {
                Box(Modifier.fillMaxSize().padding(end = 28.dp), Alignment.CenterEnd) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = cornerShape,
            modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(ROW_HEIGHT_DP.dp)
            .semantics {
                customActions = if (isHome) {
                    emptyList()
                } else {
                    listOf(CustomAccessibilityAction("Remove ${city.city}") { onRemove(); true })
                }
            },
        ) {
            AnimatedContent(
                targetState = weather != null,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { -it / 8 }) togetherWith
                        (fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { it / 8 })
                },
                label = "cityWeatherAvailability",
                modifier = Modifier.fillMaxSize(),
            ) { hasWeather ->
                if (hasWeather && weather != null) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FloatingText(
                                text = city.city,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AnimatedContent(
                                    targetState = Pair(weather.weatherCode, weather.isDay),
                                    transitionSpec = { floatingVerticalSpec() },
                                    label = "weatherGlyph",
                                    modifier = Modifier.clipToBounds(),
                                ) {
                                    WeatherGlyph(weather = weather, isNight = night)
                                }
                                FloatingText(
                                    text = "${weather.tempC}°C",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                )
                            }
                            FloatingText(
                                text = "H: ${weather.highC}°C • L: ${weather.lowC}°C",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                RollingClockText(
                                    text = clock,
                                    style = (if (showSeconds) {
                                            MaterialTheme.typography.headlineMedium
                                        } else {
                                            MaterialTheme.typography.displaySmall
                                    }).copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                )
                                if (meridiem != null) {
                                    Spacer(Modifier.width(4.dp))
                                    FloatingText(
                                        text = meridiem,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }
                            }
                            FloatingText(
                                text = offsetCompact,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // While weather is loading or unavailable, show a useful location name
                        // centered in its side of the row. The weather values stay absent until a
                        // successful response animates the normal weather layout into place.
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight().padding(end = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            FloatingText(
                                text = city.city,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                            )
                            if (city.region.isNotBlank()) {
                                FloatingText(
                                    text = city.region,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                RollingClockText(
                                    text = clock,
                                    style = (if (showSeconds) {
                                            MaterialTheme.typography.headlineMedium
                                        } else {
                                            MaterialTheme.typography.displaySmall
                                    }).copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                )
                                if (meridiem != null) {
                                    Spacer(Modifier.width(4.dp))
                                    FloatingText(
                                        text = meridiem,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }
                            }
                            FloatingText(
                                text = offsetCompact,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CityRowSkeletonContent() {
    val base = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val highlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f)
    val transition = rememberInfiniteTransition(label = "cityRowShimmer")
    val shimmerOffset by transition.animateFloat(
        initialValue = -420f,
        targetValue = 560f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "cityRowShimmerOffset",
    )
    val shimmer = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(shimmerOffset, 0f),
        end = Offset(shimmerOffset + 360f, 180f),
    )

    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ShimmerBlock(shimmer, Modifier.width(132.dp).height(22.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ShimmerBlock(shimmer, Modifier.size(18.dp))
                ShimmerBlock(shimmer, Modifier.width(54.dp).height(16.dp))
            }
            ShimmerBlock(shimmer, Modifier.width(144.dp).height(13.dp))
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            ShimmerBlock(shimmer, Modifier.width(118.dp).height(34.dp))
            ShimmerBlock(shimmer, Modifier.width(62.dp).height(15.dp))
        }
    }
}

@Composable
private fun ShimmerBlock(
    brush: Brush,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
        .clip(CircleShape)
        .background(brush),
    )
}

private fun floatingVerticalSpec() = ContentTransform(
    targetContentEnter = slideInVertically(animationSpec = tween(durationMillis = 320)) { height -> height } +
    fadeIn(animationSpec = tween(durationMillis = 220)),
    initialContentExit = slideOutVertically(animationSpec = tween(durationMillis = 320)) { height -> -height } +
    fadeOut(animationSpec = tween(durationMillis = 180)),
    sizeTransform = SizeTransform(clip = true),
)

/** Slides changing text smoothly up from the bottom to replace the previous text. */
@Composable
private fun FloatingText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = { floatingVerticalSpec() },
        label = "floatingText",
        modifier = modifier.clipToBounds(),
    ) { value ->
        Text(
            text = value,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Per-character rolling clock digits so each changed digit floats up from the bottom independently. */
@Composable
private fun RollingClockText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { index, ch ->
            AnimatedContent(
                targetState = ch,
                transitionSpec = { floatingVerticalSpec() },
                label = "digit_$index",
                modifier = Modifier.clipToBounds(),
            ) { targetChar ->
                Text(
                    text = targetChar.toString(),
                    style = style,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun WeatherGlyph(weather: CityWeather?, isNight: Boolean) {
    val code = weather?.weatherCode
    val day = weather?.isDay ?: !isNight
    val sunColor = Color(0xFFFFCA28)
    val cloudColor = Color(0xFFE0E6ED)
    val rainColor = Color(0xFF64B5F6)
    val nightColor = Color(0xFFB0BEC5)

    when {
        code == null -> Icon(
            imageVector = if (isNight) Icons.Outlined.Bedtime else Icons.Outlined.LightMode,
            contentDescription = if (isNight) "Night" else "Day",
            tint = if (isNight) nightColor else sunColor,
            modifier = Modifier.size(18.dp),
        )
        code == 0 -> Icon(
            imageVector = if (day) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay,
            contentDescription = "Clear",
            tint = if (day) sunColor else nightColor,
            modifier = Modifier.size(18.dp),
        )
        code in 1..2 -> Box(modifier = Modifier.size(20.dp)) {
            Icon(
                imageVector = if (day) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay,
                contentDescription = null,
                tint = if (day) sunColor else nightColor,
                modifier = Modifier.size(13.dp).align(Alignment.TopStart),
            )
            Icon(
                imageVector = Icons.Rounded.Cloud,
                contentDescription = "Partly cloudy",
                tint = cloudColor,
                modifier = Modifier.size(15.dp).align(Alignment.BottomEnd),
            )
        }
        code == 3 || code in 45..48 -> Icon(
            imageVector = Icons.Rounded.Cloud,
            contentDescription = "Cloudy",
            tint = cloudColor,
            modifier = Modifier.size(18.dp),
        )
        code in 51..57 -> Icon(
            imageVector = Icons.Rounded.Grain,
            contentDescription = "Drizzle",
            tint = rainColor,
            modifier = Modifier.size(18.dp),
        )
        code in 61..67 || code in 80..82 -> Icon(
            imageVector = Icons.Rounded.WaterDrop,
            contentDescription = "Rain",
            tint = rainColor,
            modifier = Modifier.size(18.dp),
        )
        code in 71..77 || code in 85..86 -> Icon(
            imageVector = Icons.Rounded.AcUnit,
            contentDescription = "Snow",
            tint = Color(0xFFE1F5FE),
            modifier = Modifier.size(18.dp),
        )
        code >= 95 -> Icon(
            imageVector = Icons.Rounded.Thunderstorm,
            contentDescription = "Thunderstorm",
            tint = sunColor,
            modifier = Modifier.size(18.dp),
        )
        else -> Icon(
            imageVector = Icons.Rounded.Cloud,
            contentDescription = "Weather",
            tint = cloudColor,
            modifier = Modifier.size(18.dp),
        )
    }
}
