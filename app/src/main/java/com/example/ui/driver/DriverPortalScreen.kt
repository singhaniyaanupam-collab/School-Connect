package com.example.ui.driver

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.Bus
import com.example.data.model.BusTrip
import com.example.data.model.DriverInvite
import com.example.data.model.DriverTrackingUiSnapshot
import com.example.data.model.GpsSourceMode
import com.example.data.model.TransportRoute
import com.example.data.model.UserProfile
import com.example.data.repository.UiState
import com.example.location.DriverTrackingService
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EncodedOrRemoteImage
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.SchoolSectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.AbsentRedBg
import com.example.ui.theme.LateAmber
import com.example.ui.theme.LateAmberBg
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PresentGreenBg
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueBright
import com.example.ui.theme.SoftOrange
import com.example.ui.viewmodel.SchoolAppState
import com.example.ui.viewmodel.SchoolViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriverPortalScreen(
    userProfile: UserProfile,
    driverInvite: DriverInvite?,
    dataState: UiState<SchoolAppState>,
    feedbackMessage: String?,
    isAdminPreview: Boolean,
    vm: SchoolViewModel,
    onExitAdminPreview: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val trackingState by DriverTrackingService.telemetryState.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()

    var showPermissionRationale by remember { mutableStateOf(false) }
    var permissionDeniedPermanently by remember { mutableStateOf(false) }
    var pendingBusToStart by remember { mutableStateOf<Pair<Bus, TransportRoute?>?>(null) }

    val appState = (dataState as? UiState.Success)?.data
    val activeInvite = appState?.liveDriverInvite ?: driverInvite
    val schoolName = appState?.settings?.schoolName?.trim()?.ifBlank { "ST. John's School" }
        ?: "ST. John's School"
    val driverDisplayName = activeInvite?.name?.trim()?.ifBlank { userProfile.displayName }
        ?: userProfile.displayName.ifBlank { "Bus Driver" }

    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            snackbarHostState.showSnackbar(feedbackMessage)
            vm.clearFeedback()
        }
    }

    val beginTripOnBackendAndService: (Bus, TransportRoute?) -> Unit = { bus, route ->
        vm.startDriverTrip(
            busId = bus.id,
            routeId = route?.id.orEmpty()
        ) { started ->
            DriverTrackingService.startTracking(
                context = context,
                schoolId = started.schoolId,
                busId = started.busId,
                busNumber = bus.busNumber,
                routeName = started.routeName.ifBlank { route?.routeName.orEmpty() },
                tripId = started.tripId
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val fineGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val granted = fineGranted || coarseGranted
        val target = pendingBusToStart
        pendingBusToStart = null
        if (granted && target != null) {
            permissionDeniedPermanently = false
            beginTripOnBackendAndService(target.first, target.second)
        } else if (!granted) {
            permissionDeniedPermanently = true
            vm.showFeedback("Location permission is needed while an active bus trip is running.")
        }
    }

    val requestAndStartTrip: (Bus, TransportRoute?) -> Unit = { bus, route ->
        if (isAdminPreview) {
            vm.showFeedback("Exit Admin Preview and sign in with a Driver account to broadcast live trip GPS.")
        } else if (hasRequiredLocationPermission(context)) {
            permissionDeniedPermanently = false
            beginTripOnBackendAndService(bus, route)
        } else {
            pendingBusToStart = bus to route
            showPermissionRationale = true
        }
    }

    if (showPermissionRationale) {
        AlertDialog(
            onDismissRequest = {
                showPermissionRationale = false
                pendingBusToStart = null
            },
            title = { Text("Active Trip Location Access") },
            text = { Text(stringResource(R.string.driver_location_rationale)) },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionRationale = false
                        val perms = buildList {
                            add(Manifest.permission.ACCESS_FINE_LOCATION)
                            add(Manifest.permission.ACCESS_COARSE_LOCATION)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }.toTypedArray()
                        permissionLauncher.launch(perms)
                    }
                ) { Text("Allow & Start") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPermissionRationale = false
                        pendingBusToStart = null
                    }
                ) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    EncodedOrRemoteImage(
                        imageData = appState?.settings?.logoData.orEmpty(),
                        contentDescription = "School logo",
                        fallbackDrawableRes = R.drawable.img_school_crest,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, SoftOrange.copy(alpha = 0.7f), CircleShape)
                    )
                },
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.driver_mode_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$driverDisplayName • $schoolName",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (isAdminPreview) {
                        TextButton(
                            onClick = onExitAdminPreview,
                            modifier = Modifier.testTag("driver_exit_preview")
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Return to Admin", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Admin")
                        }
                    }
                    IconButton(
                        onClick = {
                            DriverTrackingService.stopTracking(context)
                            onSignOut()
                        },
                        modifier = Modifier.testTag("driver_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign Out")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            when (dataState) {
                is UiState.Loading -> Box(Modifier.padding(16.dp).widthIn(max = 640.dp)) {
                    LoadingSkeletonList(3)
                }
                is UiState.Error -> Box(Modifier.padding(16.dp).widthIn(max = 640.dp)) {
                    ErrorBanner(dataState.message) { vm.loadSessionAndStreams() }
                }
                is UiState.Success -> {
                    val state = dataState.data
                    val assignedBus = resolveAssignedBus(
                        buses = state.buses,
                        profile = userProfile,
                        invite = activeInvite,
                        isAdminPreview = isAdminPreview
                    )
                    val assignedRoute = assignedBus?.let { bus ->
                        state.transportRoutes.firstOrNull { it.busId == bus.id }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 640.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (assignedBus == null) {
                            item {
                                EmptyStateCard(
                                    title = "No Bus Assigned Yet",
                                    message = "Your account is active in Driver Mode, but no school bus has been linked to ${userProfile.email}. Ask your School Admin to assign your bus.",
                                    icon = Icons.Rounded.DirectionsBus
                                )
                            }
                        } else {
                            item {
                                AssignedBusBannerCard(
                                    bus = assignedBus,
                                    route = assignedRoute,
                                    isAdminPreview = isAdminPreview
                                )
                            }

                            item {
                                DriverTripControlCard(
                                    bus = assignedBus,
                                    route = assignedRoute,
                                    tracking = trackingState,
                                    isBusy = isBusy,
                                    isAdminPreview = isAdminPreview,
                                    permissionDenied = permissionDeniedPermanently,
                                    onOpenSettings = {
                                        context.startActivity(
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", context.packageName, null)
                                            }
                                        )
                                    },
                                    onStartTrip = { requestAndStartTrip(assignedBus, assignedRoute) },
                                    onResumeGps = {
                                        val tripId = assignedBus.activeTripId
                                        if (tripId.isNotBlank()) {
                                            if (hasRequiredLocationPermission(context)) {
                                                DriverTrackingService.startTracking(
                                                    context = context,
                                                    schoolId = assignedBus.schoolId,
                                                    busId = assignedBus.id,
                                                    busNumber = assignedBus.busNumber,
                                                    routeName = assignedRoute?.routeName.orEmpty(),
                                                    tripId = tripId
                                                )
                                            } else {
                                                requestAndStartTrip(assignedBus, assignedRoute)
                                            }
                                        }
                                    },
                                    onEndTrip = {
                                        val activeTripId = trackingState.activeTripId
                                            .ifBlank { assignedBus.activeTripId }
                                        DriverTrackingService.stopTracking(context)
                                        if (activeTripId.isNotBlank()) {
                                            vm.endDriverTrip(activeTripId)
                                        }
                                    }
                                )
                            }

                            if (assignedRoute != null && (assignedRoute.stops.isNotEmpty() || assignedRoute.pickupPoints.isNotEmpty())) {
                                item {
                                    RouteStopsSummaryCard(route = assignedRoute)
                                }
                            }
                        }

                        if (state.driverTrips.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Recent Trips",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(state.driverTrips.take(8), key = { it.id }) { trip ->
                                DriverTripHistoryRow(trip = trip)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun hasRequiredLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

private fun resolveAssignedBus(
    buses: List<Bus>,
    profile: UserProfile,
    invite: DriverInvite?,
    isAdminPreview: Boolean
): Bus? {
    val cleanEmail = profile.email.trim().lowercase()
    val preferredBusId = invite?.assignedBusId?.ifBlank { profile.assignedBusId } ?: profile.assignedBusId
    return buses.firstOrNull { bus ->
        (preferredBusId.isNotBlank() && bus.id == preferredBusId) ||
            (profile.userId.isNotBlank() && bus.assignedDriverUid == profile.userId) ||
            (cleanEmail.isNotBlank() && bus.assignedDriverEmail.trim().lowercase() == cleanEmail)
    } ?: if (isAdminPreview) buses.firstOrNull() else null
}

@Composable
private fun AssignedBusBannerCard(
    bus: Bus,
    route: TransportRoute?,
    isAdminPreview: Boolean
) {
    val sourceMode = GpsSourceMode.fromKey(bus.gpsSourceMode)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(listOf(RoyalBlue, RoyalBlueBright)))
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.DirectionsBus,
                                contentDescription = "Assigned bus",
                                tint = Color.White
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Bus ${bus.busNumber.ifBlank { bus.id }}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = bus.vehicleRegNumber.ifBlank { "School Transport" },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
                StatusPill(
                    label = if (bus.activeTripStatus == "active") "TRIP LIVE" else "IDLE",
                    status = if (bus.activeTripStatus == "active") "live" else "pending"
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.2f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Route,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = route?.routeName?.ifBlank { "Assigned route pending" }
                        ?: "No route assigned to this bus yet",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }

            Text(
                text = "GPS Policy: ${sourceMode.label}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.9f)
            )

            if (isAdminPreview) {
                Text(
                    text = "Admin Preview Mode — GPS broadcasting is disabled during preview.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFFE082)
                )
            }
        }
    }
}

@Composable
private fun DriverTripControlCard(
    bus: Bus,
    route: TransportRoute?,
    tracking: DriverTrackingUiSnapshot,
    isBusy: Boolean,
    isAdminPreview: Boolean,
    permissionDenied: Boolean,
    onOpenSettings: () -> Unit,
    onStartTrip: () -> Unit,
    onResumeGps: () -> Unit,
    onEndTrip: () -> Unit
) {
    val serverTripActive = bus.activeTripStatus == "active" && bus.activeTripId.isNotBlank()
    val tripActive = tracking.isTracking || serverTripActive
    val sourceMode = GpsSourceMode.fromKey(bus.gpsSourceMode)

    SchoolSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Live GPS Status",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TelemetryChip(
                    icon = if (tracking.hasGpsFix) Icons.Rounded.GpsFixed else Icons.Rounded.GpsOff,
                    label = if (tracking.hasGpsFix) "GPS Fix" else "No Fix",
                    bg = if (tracking.hasGpsFix) PresentGreenBg else LateAmberBg,
                    fg = if (tracking.hasGpsFix) PresentGreen else LateAmber
                )
                TelemetryChip(
                    icon = if (tracking.isNetworkOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                    label = if (tracking.isNetworkOnline) "Online" else "Offline",
                    bg = if (tracking.isNetworkOnline) PresentGreenBg else AbsentRedBg,
                    fg = if (tracking.isNetworkOnline) PresentGreen else AbsentRed
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = tracking.statusMessage,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )

        if (tracking.isTracking && tracking.latitude != null && tracking.longitude != null) {
            Spacer(modifier = Modifier.height(8.dp))
            val speedKmh = (tracking.speedMps * 3.6f).toInt()
            val accuracyTxt = tracking.accuracyMeters?.let { "±${it.toInt()}m" } ?: "—"
            val lastSyncTxt = tracking.lastSentAtMs?.let {
                SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it))
            } ?: "Pending"
            Text(
                text = String.format(
                    Locale.US,
                    "Lat %.5f, Lng %.5f • Speed %d km/h • Accuracy %s",
                    tracking.latitude,
                    tracking.longitude,
                    speedKmh,
                    accuracyTxt
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Last synced: $lastSyncTxt" +
                    if (tracking.bufferedCount > 0) " • Buffered: ${tracking.bufferedCount}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (sourceMode == GpsSourceMode.HARDWARE_ONLY) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = LateAmberBg,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = LateAmber)
                    Text(
                        text = "Bus is currently set to Hardware Tracker Only. Phone GPS is kept on standby unless Admin selects Driver Phone or Both.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LateAmber
                    )
                }
            }
        }

        if (!tracking.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = AbsentRedBg,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AbsentRed)
                    Text(
                        text = tracking.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = AbsentRed
                    )
                }
            }
        }

        if (permissionDenied) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Open App Location Settings")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (!tripActive) {
            Button(
                onClick = onStartTrip,
                enabled = !isBusy && !isAdminPreview,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("driver_start_trip_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(stringResource(R.string.driver_start_trip))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (serverTripActive && !tracking.isTracking && !isAdminPreview) {
                    FilledTonalButton(
                        onClick = onResumeGps,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("driver_resume_gps_button")
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Resume Live Phone GPS")
                    }
                }

                Button(
                    onClick = onEndTrip,
                    enabled = !isBusy && !isAdminPreview,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AbsentRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("driver_end_trip_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Rounded.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(stringResource(R.string.driver_end_trip))
                }
            }
        }
    }
}

@Composable
private fun TelemetryChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bg: Color,
    fg: Color
) {
    Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            Text(label, color = fg, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun RouteStopsSummaryCard(route: TransportRoute) {
    SchoolSectionCard {
        Text(
            text = "Route Stops (${route.routeName})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        val labels = if (route.stops.isNotEmpty()) {
            route.stops.sortedBy { it.sequence }.map { stop ->
                if (stop.scheduledTime.isNotBlank()) "${stop.name} (${stop.scheduledTime})" else stop.name
            }
        } else {
            route.pickupPoints
        }
        labels.forEachIndexed { index, label ->
            Text(
                text = "${index + 1}. $label",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (index < labels.lastIndex) {
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
        if (route.dropTimings.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Schedule: ${route.dropTimings}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DriverTripHistoryRow(trip: BusTrip) {
    val startedText = trip.startedAt?.toDate()?.let {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(it)
    } ?: "Just now"
    SchoolSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Bus ${trip.busNumber.ifBlank { trip.busId }} • ${trip.routeName.ifBlank { "Route" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Started $startedText • Source: ${trip.activeSource}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(
                label = trip.status.uppercase(Locale.getDefault()),
                status = when (trip.status.lowercase(Locale.getDefault())) {
                    "active" -> "live"
                    "ended" -> "verified"
                    "force_ended" -> "rejected"
                    else -> "pending"
                }
            )
        }
    }
}
