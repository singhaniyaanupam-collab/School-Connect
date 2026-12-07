package com.example.ui.parent

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.model.Bus
import com.example.data.model.LiveBusLocation
import com.example.data.model.Student
import com.example.data.model.TransportRoute
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SchoolSectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.AbsentRedBg
import com.example.ui.theme.HolidayBlue
import com.example.ui.theme.HolidayBlueBg
import com.example.ui.theme.LateAmber
import com.example.ui.theme.LateAmberBg
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PresentGreenBg
import com.example.ui.viewmodel.SchoolAppState
import com.example.ui.viewmodel.SchoolViewModel
import com.example.util.BusTelemetryStatus
import com.example.util.BusTrackingEvaluator
import com.example.util.EvaluatedBusTelemetry
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DEFAULT_MAP_CENTER = LatLng(28.6139, 77.2090)

@Composable
fun ParentLiveBusScreen(
    state: SchoolAppState,
    selectedStudent: Student?,
    vm: SchoolViewModel
) {
    val context = LocalContext.current
    val assignment = remember(selectedStudent, state.buses, state.transportRoutes) {
        BusTrackingEvaluator.resolveStudentBusAndRoute(
            student = selectedStudent,
            buses = state.buses,
            routes = state.transportRoutes
        )
    }

    val bus = assignment.bus
    val route = assignment.route
    val liveFlow = remember(bus?.schoolId, bus?.id) {
        if (bus != null) vm.observeLiveBusLocation(bus.schoolId, bus.id)
        else kotlinx.coroutines.flow.flowOf(null)
    }
    val liveLocation by liveFlow.collectAsStateWithLifecycle(initialValue = null)

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(bus?.id) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(5_000L)
        }
    }

    val freshnessThreshold = bus?.freshnessThresholdSec?.takeIf { it > 0L }
        ?: state.settings.gpsFreshnessThresholdSec.takeIf { it > 0L }
        ?: 45L

    val evaluated = remember(liveLocation, bus, route, selectedStudent, freshnessThreshold, nowMs) {
        BusTrackingEvaluator.evaluate(
            live = liveLocation,
            bus = bus,
            route = route,
            student = selectedStudent,
            freshnessThresholdSec = freshnessThreshold,
            nowMs = nowMs
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("parent_live_bus_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.students.size > 1) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.students.forEach { child ->
                        FilterChip(
                            selected = child.id == selectedStudent?.id,
                            onClick = { vm.selectStudent(child.id) },
                            label = { Text(child.fullName) },
                            modifier = Modifier.testTag("parent_bus_child_${child.id}")
                        )
                    }
                }
            }
        }

        if (selectedStudent == null || bus == null) {
            item {
                EmptyStateCard(
                    title = "No Bus Assigned",
                    message = if (selectedStudent != null) {
                        "${selectedStudent.fullName} is not currently assigned to any school bus route."
                    } else {
                        "Link a student profile with your school to view their assigned school bus."
                    },
                    icon = Icons.Rounded.DirectionsBus
                )
            }
        } else {
            item {
                ParentLiveBusHeaderCard(
                    bus = bus,
                    route = route,
                    student = selectedStudent,
                    evaluated = evaluated,
                    live = liveLocation
                )
            }

            if (evaluated.status == BusTelemetryStatus.STALE ||
                evaluated.status == BusTelemetryStatus.WAITING_FOR_GPS
            ) {
                item {
                    GpsUnavailableWarningCard(evaluated = evaluated, live = liveLocation)
                }
            }

            item {
                ParentLiveBusMapCard(
                    bus = bus,
                    route = route,
                    live = liveLocation,
                    evaluated = evaluated,
                    onOpenExternalMaps = { lat, lng ->
                        val geo = Uri.parse("geo:$lat,$lng?q=$lat,$lng(Bus+${Uri.encode(bus.busNumber)})")
                        context.startActivity(Intent(Intent.ACTION_VIEW, geo))
                    }
                )
            }

            item {
                ParentBusDetailsCard(
                    bus = bus,
                    route = route,
                    student = selectedStudent,
                    evaluated = evaluated,
                    live = liveLocation,
                    onCallDriver = { phone ->
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                    }
                )
            }

            if (route != null && (route.stops.isNotEmpty() || route.pickupPoints.isNotEmpty())) {
                item {
                    ParentRouteStopsCard(route = route, student = selectedStudent, evaluated = evaluated)
                }
            }
        }
    }
}

@Composable
private fun ParentLiveBusHeaderCard(
    bus: Bus,
    route: TransportRoute?,
    student: Student,
    evaluated: EvaluatedBusTelemetry,
    live: LiveBusLocation?
) {
    val pillStatus = when (evaluated.status) {
        BusTelemetryStatus.LIVE -> "live"
        BusTelemetryStatus.STALE -> "absent"
        BusTelemetryStatus.TRIP_ENDED, BusTelemetryStatus.IDLE -> "pending"
        BusTelemetryStatus.WAITING_FOR_GPS -> "pending"
    }
    SchoolSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Bus ${bus.busNumber.ifBlank { bus.id }}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = route?.routeName?.ifBlank { "Assigned Route" } ?: "Route pending assignment",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusPill(label = evaluated.status.label, status = pillStatus)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InfoBadge(
                icon = if (evaluated.isLiveFresh) Icons.Rounded.GpsFixed else Icons.Rounded.GpsOff,
                text = evaluated.motionLabel,
                bg = if (evaluated.isLiveFresh) PresentGreenBg else LateAmberBg,
                fg = if (evaluated.isLiveFresh) PresentGreen else LateAmber
            )
            if (live != null && evaluated.isLiveFresh) {
                InfoBadge(
                    icon = Icons.Rounded.Navigation,
                    text = evaluated.activeSourceLabel,
                    bg = HolidayBlueBg,
                    fg = HolidayBlue
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Next Stop: ${evaluated.nextStopName ?: student.busStopName.ifBlank { "Not specified" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = evaluated.etaDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (evaluated.etaMinutes != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = if (evaluated.etaMinutes == 0) "NOW" else "${evaluated.etaMinutes} min",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GpsUnavailableWarningCard(
    evaluated: EvaluatedBusTelemetry,
    live: LiveBusLocation?
) {
    val lastClock = live?.updatedAt?.takeIf { it > 0L }?.let {
        SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(Date(it))
    }
    Surface(
        color = AbsentRedBg,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = "GPS warning", tint = AbsentRed)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (evaluated.status == BusTelemetryStatus.STALE) {
                        "GPS Unavailable — Signal Stale"
                    } else {
                        "Waiting for Live GPS Fix"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = AbsentRed
                )
                val desc = if (evaluated.status == BusTelemetryStatus.STALE && lastClock != null) {
                    "Last position was received ${evaluated.lastUpdatedRelative} ($lastClock). Marker may not reflect current location."
                } else {
                    "The trip has started and is waiting for the bus GPS tracker or driver device to report coordinates."
                }
                Text(text = desc, style = MaterialTheme.typography.bodySmall, color = AbsentRed)
            }
        }
    }
}

@Composable
private fun ParentLiveBusMapCard(
    bus: Bus,
    route: TransportRoute?,
    live: LiveBusLocation?,
    evaluated: EvaluatedBusTelemetry,
    onOpenExternalMaps: (Double, Double) -> Unit
) {
    val hasValidMapsKey = remember {
        BuildConfig.MAPS_API_KEY.isNotBlank() &&
            !BuildConfig.MAPS_API_KEY.startsWith("MY_") &&
            !BuildConfig.MAPS_API_KEY.startsWith("YOUR_")
    }
    val stopLatLngs = remember(route?.stops) {
        route?.stops
            ?.sortedBy { it.sequence }
            ?.mapNotNull { stop ->
                if (stop.latitude != null && stop.longitude != null) {
                    stop to LatLng(stop.latitude, stop.longitude)
                } else null
            }
            ?: emptyList()
    }
    val busLatLng = remember(live?.latitude, live?.longitude) {
        if (live != null && (live.latitude != 0.0 || live.longitude != 0.0)) {
            LatLng(live.latitude, live.longitude)
        } else null
    }
    val focusLatLng = busLatLng ?: stopLatLngs.firstOrNull()?.second ?: DEFAULT_MAP_CENTER

    SchoolSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Live Route Map",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (busLatLng != null && evaluated.isLiveFresh) {
                OutlinedButton(
                    onClick = { onOpenExternalMaps(busLatLng.latitude, busLatLng.longitude) },
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Maps")
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (!hasValidMapsKey) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Map,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Google Maps API Key Required",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Configure MAPS_API_KEY in AI Studio Secrets to display interactive Google Map tiles here. Live GPS telemetry continues below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (busLatLng != null) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "Current Coordinates: %.5f, %.5f",
                                busLatLng.latitude,
                                busLatLng.longitude
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else {
            val scope = rememberCoroutineScope()
            val cameraPositionState = rememberCameraPositionState {
                position = CameraPosition.fromLatLngZoom(focusLatLng, if (busLatLng != null) 15f else 12f)
            }

            LaunchedEffect(busLatLng) {
                if (busLatLng != null) {
                    cameraPositionState.animate(
                        CameraUpdateFactory.newLatLngZoom(busLatLng, 15.5f)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .clip(MaterialTheme.shapes.medium)
            ) {
                GoogleMap(
                    modifier = Modifier.fillMaxSize(),
                    cameraPositionState = cameraPositionState,
                    uiSettings = MapUiSettings(
                        zoomControlsEnabled = false,
                        mapToolbarEnabled = false,
                        compassEnabled = true
                    )
                ) {
                    if (stopLatLngs.size >= 2) {
                        Polyline(
                            points = stopLatLngs.map { it.second },
                            color = Color(0xFF1D4ED8),
                            width = 8f
                        )
                    }
                    stopLatLngs.forEach { (stop, latLng) ->
                        Marker(
                            state = MarkerState(position = latLng),
                            title = stop.name,
                            snippet = stop.scheduledTime.ifBlank { "Bus Stop #${stop.sequence}" },
                            icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                        )
                    }
                    if (busLatLng != null && live != null) {
                        Marker(
                            state = MarkerState(position = busLatLng),
                            title = "Bus ${bus.busNumber}",
                            snippet = "${evaluated.motionLabel} • ${evaluated.lastUpdatedRelative}",
                            rotation = live.bearing.toFloat(),
                            icon = BitmapDescriptorFactory.defaultMarker(
                                if (evaluated.isLiveFresh) BitmapDescriptorFactory.HUE_GREEN
                                else BitmapDescriptorFactory.HUE_ORANGE
                            )
                        )
                    }
                }

                if (busLatLng != null) {
                    FilledTonalIconButton(
                        onClick = {
                            scope.launch {
                                cameraPositionState.animate(
                                    CameraUpdateFactory.newLatLngZoom(busLatLng, 15.5f)
                                )
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .testTag("parent_recenter_bus_button")
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = "Center on bus")
                    }
                }
            }
        }
    }
}

@Composable
private fun ParentBusDetailsCard(
    bus: Bus,
    route: TransportRoute?,
    student: Student,
    evaluated: EvaluatedBusTelemetry,
    live: LiveBusLocation?,
    onCallDriver: (String) -> Unit
) {
    val driverName = bus.driverName.ifBlank { route?.driverName.orEmpty() }.ifBlank { "Assigned Driver" }
    val driverPhone = bus.driverPhone.ifBlank { route?.driverPhone.orEmpty() }
    val updatedClock = live?.updatedAt?.takeIf { it > 0L }?.let {
        SimpleDateFormat("dd MMM, hh:mm:ss a", Locale.getDefault()).format(Date(it))
    }

    SchoolSectionCard {
        Text(
            text = "Bus & Driver Details",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))

        DetailLine(icon = Icons.Rounded.Person, label = "Driver", value = driverName)
        if (bus.vehicleRegNumber.isNotBlank()) {
            DetailLine(icon = Icons.Rounded.DirectionsBus, label = "Vehicle No.", value = bus.vehicleRegNumber)
        }
        DetailLine(
            icon = Icons.Rounded.AccessTime,
            label = "Last Updated",
            value = if (updatedClock != null) "${evaluated.lastUpdatedRelative} ($updatedClock)" else evaluated.lastUpdatedRelative
        )
        DetailLine(
            icon = Icons.Rounded.Speed,
            label = "Status",
            value = evaluated.motionLabel
        )
        if (student.busStopName.isNotBlank()) {
            DetailLine(
                icon = Icons.Rounded.Route,
                label = "Student Stop",
                value = student.busStopName
            )
        }

        if (driverPhone.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = { onCallDriver(driverPhone) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("parent_call_driver_button")
            ) {
                Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Call Driver ($driverPhone)")
            }
        }
    }
}

@Composable
private fun ParentRouteStopsCard(
    route: TransportRoute,
    student: Student,
    evaluated: EvaluatedBusTelemetry
) {
    SchoolSectionCard {
        Text(
            text = "Route Stops — ${route.routeName}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))

        val stopNames = if (route.stops.isNotEmpty()) {
            route.stops.sortedBy { it.sequence }.map { stop ->
                val timePart = if (stop.scheduledTime.isNotBlank()) " (${stop.scheduledTime})" else ""
                stop.name to "${stop.name}$timePart"
            }
        } else {
            route.pickupPoints.map { it to it }
        }

        stopNames.forEachIndexed { index, (rawName, display) ->
            val isNext = evaluated.nextStopName?.equals(rawName, ignoreCase = true) == true
            val isStudentsStop = student.busStopName.isNotBlank() &&
                student.busStopName.equals(rawName, ignoreCase = true)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${index + 1}. $display",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isNext || isStudentsStop) FontWeight.Bold else FontWeight.Normal,
                    color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                if (isStudentsStop) {
                    StatusPill("Your Stop", "published")
                } else if (isNext) {
                    StatusPill("Next", "live")
                }
            }
        }
        if (route.dropTimings.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Timings: ${route.dropTimings}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DetailLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun InfoBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    bg: Color,
    fg: Color
) {
    Surface(color = bg, shape = MaterialTheme.shapes.small) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            Text(text, color = fg, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}
