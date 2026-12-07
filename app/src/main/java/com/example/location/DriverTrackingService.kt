package com.example.location

import android.Manifest
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.model.DriverTrackingUiSnapshot
import com.example.data.repository.TransportTrackingRepository
import com.example.util.AppNotificationHelper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DriverTrackingService : Service() {

    private data class QueuedGpsSample(
        val busId: String,
        val tripId: String,
        val latitude: Double,
        val longitude: Double,
        val speedMps: Float,
        val bearingDeg: Float,
        val accuracyMeters: Float,
        val deviceTimestampMs: Long
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bufferMutex = Mutex()
    private val sampleBuffer = ArrayDeque<QueuedGpsSample>()

    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var transportRepo: TransportTrackingRepository
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var tripMonitorJob: Job? = null

    private var activeSchoolId: String = ""
    private var activeBusId: String = ""
    private var activeBusNumber: String = ""
    private var activeRouteName: String = ""
    private var activeTripId: String = ""
    private var locationUpdatesStarted: Boolean = false
    private var sawServerActiveTrip: Boolean = false

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            handleLocationFix(location)
        }

        override fun onLocationAvailability(availability: LocationAvailability) {
            if (!availability.isLocationAvailable) {
                _telemetryState.update {
                    it.copy(
                        hasGpsFix = false,
                        statusMessage = "Waiting for GPS signal...",
                        errorMessage = "GPS unavailable or device location disabled."
                    )
                }
                refreshOngoingNotification("GPS unavailable — waiting for fix")
            } else {
                _telemetryState.update {
                    it.copy(
                        errorMessage = if (it.isNetworkOnline) null else it.errorMessage
                    )
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        transportRepo = TransportTrackingRepository(applicationContext)
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        registerNetworkMonitor()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_TRACKING) {
            stopTrackingAndSelf("Trip ended")
            return START_NOT_STICKY
        }

        val tripId = intent?.getStringExtra(EXTRA_TRIP_ID).orEmpty()
        val busId = intent?.getStringExtra(EXTRA_BUS_ID).orEmpty()
        val schoolId = intent?.getStringExtra(EXTRA_SCHOOL_ID).orEmpty()
        val busNumber = intent?.getStringExtra(EXTRA_BUS_NUMBER).orEmpty()
        val routeName = intent?.getStringExtra(EXTRA_ROUTE_NAME).orEmpty()

        if (tripId.isBlank() || busId.isBlank()) {
            stopTrackingAndSelf("Missing trip or bus identifier")
            return START_NOT_STICKY
        }

        val tripChanged = activeTripId != tripId || activeBusId != busId
        activeSchoolId = schoolId
        activeBusId = busId
        activeBusNumber = busNumber
        activeRouteName = routeName
        activeTripId = tripId

        val initialOnline = isCurrentlyOnline()
        _telemetryState.update {
            DriverTrackingUiSnapshot(
                isTracking = true,
                activeBusId = busId,
                activeBusNumber = busNumber,
                activeRouteName = routeName,
                activeTripId = tripId,
                hasGpsFix = if (tripChanged) false else it.hasGpsFix,
                isNetworkOnline = initialOnline,
                latitude = if (tripChanged) null else it.latitude,
                longitude = if (tripChanged) null else it.longitude,
                speedMps = if (tripChanged) 0f else it.speedMps,
                accuracyMeters = if (tripChanged) null else it.accuracyMeters,
                lastSentAtMs = if (tripChanged) null else it.lastSentAtMs,
                bufferedCount = if (tripChanged) 0 else it.bufferedCount,
                statusMessage = "Acquiring GPS fix...",
                errorMessage = if (initialOnline) null else "Offline — buffering GPS updates"
            )
        }

        val notif = AppNotificationHelper.buildDriverTrackingNotification(
            context = this,
            busNumber = busNumber,
            routeName = routeName,
            statusLine = if (initialOnline) "Live GPS tracking active" else "Offline — buffering GPS"
        )
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notif, fgType)

        if (!hasLocationPermission()) {
            _telemetryState.update {
                it.copy(
                    isTracking = false,
                    hasGpsFix = false,
                    statusMessage = "Location permission missing",
                    errorMessage = "Location permission was revoked. Grant location access to share bus GPS."
                )
            }
            stopTrackingAndSelf("Location permission missing")
            return START_NOT_STICKY
        }

        if (tripChanged || !locationUpdatesStarted) {
            startLocationUpdates()
            startServerTripMonitor(busId)
        }

        return START_REDELIVER_INTENT
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @Suppress("MissingPermission")
    private fun startLocationUpdates() {
        if (!hasLocationPermission()) return
        try {
            fusedClient.removeLocationUpdates(locationCallback)
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 6_000L)
                .setMinUpdateIntervalMillis(5_000L)
                .setMaxUpdateDelayMillis(10_000L)
                .build()
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
            locationUpdatesStarted = true
        } catch (se: SecurityException) {
            Log.e(TAG, "Location permission denied when starting updates", se)
            _telemetryState.update {
                it.copy(
                    isTracking = false,
                    errorMessage = "Location permission required to start GPS tracking."
                )
            }
            stopTrackingAndSelf("Location permission error")
        }
    }

    private fun startServerTripMonitor(busId: String) {
        tripMonitorJob?.cancel()
        sawServerActiveTrip = false
        tripMonitorJob = serviceScope.launch {
            transportRepo.observeBusTripState(busId).collect { status ->
                if (status == "active") {
                    sawServerActiveTrip = true
                } else if (sawServerActiveTrip && status != "active") {
                    Log.i(TAG, "Trip $activeTripId ended remotely (status=$status). Stopping service.")
                    stopTrackingAndSelf("Trip ended by school admin")
                }
            }
        }
    }

    private fun handleLocationFix(location: Location) {
        val tripId = activeTripId
        val busId = activeBusId
        if (tripId.isBlank() || busId.isBlank()) return

        val sampleTimeMs = if (location.time > 0L) location.time else System.currentTimeMillis()
        val accuracy = if (location.hasAccuracy()) location.accuracy else 25f
        val speed = if (location.hasSpeed()) location.speed else 0f
        val bearing = if (location.hasBearing()) location.bearing else 0f

        _telemetryState.update {
            it.copy(
                isTracking = true,
                hasGpsFix = true,
                latitude = location.latitude,
                longitude = location.longitude,
                speedMps = speed,
                accuracyMeters = accuracy,
                statusMessage = if (it.isNetworkOnline) "Sending live GPS..." else "Offline — GPS queued"
            )
        }

        val sample = QueuedGpsSample(
            busId = busId,
            tripId = tripId,
            latitude = location.latitude,
            longitude = location.longitude,
            speedMps = speed,
            bearingDeg = bearing,
            accuracyMeters = accuracy,
            deviceTimestampMs = sampleTimeMs
        )

        serviceScope.launch {
            enqueueAndFlush(sample)
        }
    }

    private suspend fun enqueueAndFlush(newSample: QueuedGpsSample?) {
        bufferMutex.withLock {
            val nowMs = System.currentTimeMillis()
            // Discard aged samples so stale coordinates are never uploaded on delayed reconnect
            while (sampleBuffer.isNotEmpty() && nowMs - sampleBuffer.first().deviceTimestampMs > MAX_BUFFER_AGE_MS) {
                sampleBuffer.removeFirst()
            }
            if (newSample != null) {
                if (sampleBuffer.size >= MAX_BUFFER_SIZE) {
                    sampleBuffer.removeFirst()
                }
                sampleBuffer.addLast(newSample)
            }
            _telemetryState.update { it.copy(bufferedCount = sampleBuffer.size) }

            if (!isCurrentlyOnline()) {
                _telemetryState.update {
                    it.copy(
                        isNetworkOnline = false,
                        statusMessage = "No network — ${sampleBuffer.size} GPS point(s) queued",
                        errorMessage = "Network offline. Will resume upload automatically."
                    )
                }
                refreshOngoingNotification("Offline (${sampleBuffer.size} queued)")
                return
            }

            while (sampleBuffer.isNotEmpty()) {
                val head = sampleBuffer.first()
                if (System.currentTimeMillis() - head.deviceTimestampMs > MAX_BUFFER_AGE_MS) {
                    sampleBuffer.removeFirst()
                    continue
                }
                val result = transportRepo.ingestDriverLocation(
                    busId = head.busId,
                    tripId = head.tripId,
                    latitude = head.latitude,
                    longitude = head.longitude,
                    speedMps = head.speedMps,
                    bearingDeg = head.bearingDeg,
                    accuracyMeters = head.accuracyMeters,
                    deviceTimestampMs = head.deviceTimestampMs
                )
                if (result.isSuccess) {
                    sampleBuffer.removeFirst()
                    val resp = result.getOrNull()
                    val statusLine = when {
                        resp?.promotedToLive == true -> "Live GPS synced"
                        resp?.reason?.isNotBlank() == true -> resp.reason
                        else -> "GPS uploaded (${resp?.activeSource ?: "standby"})"
                    }
                    _telemetryState.update {
                        it.copy(
                            isNetworkOnline = true,
                            lastSentAtMs = System.currentTimeMillis(),
                            bufferedCount = sampleBuffer.size,
                            statusMessage = statusLine,
                            errorMessage = null
                        )
                    }
                    refreshOngoingNotification(statusLine)
                } else {
                    val error = result.exceptionOrNull()
                    val ffe = error as? FirebaseFunctionsException
                    if (ffe?.code == FirebaseFunctionsException.Code.FAILED_PRECONDITION ||
                        ffe?.code == FirebaseFunctionsException.Code.PERMISSION_DENIED
                    ) {
                        Log.w(TAG, "Backend rejected GPS update (${ffe.code}): ${ffe.message}")
                        sampleBuffer.clear()
                        _telemetryState.update {
                            it.copy(
                                bufferedCount = 0,
                                statusMessage = "Trip closed or unauthorized",
                                errorMessage = ffe.message ?: "Trip is no longer active on server."
                            )
                        }
                        stopTrackingAndSelf(ffe.message ?: "Trip ended")
                        return
                    }
                    _telemetryState.update {
                        it.copy(
                            bufferedCount = sampleBuffer.size,
                            statusMessage = "Retrying upload (${sampleBuffer.size} queued)...",
                            errorMessage = error?.localizedMessage ?: "Network delay uploading GPS."
                        )
                    }
                    refreshOngoingNotification("Network delay (${sampleBuffer.size} queued)")
                    break
                }
            }
        }
    }

    private fun registerNetworkMonitor() {
        val cm = connectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _telemetryState.update {
                    it.copy(
                        isNetworkOnline = true,
                        errorMessage = if (it.hasGpsFix) null else it.errorMessage
                    )
                }
                if (activeTripId.isNotBlank()) {
                    serviceScope.launch { enqueueAndFlush(null) }
                }
            }

            override fun onLost(network: Network) {
                val stillOnline = isCurrentlyOnline()
                _telemetryState.update {
                    it.copy(
                        isNetworkOnline = stillOnline,
                        errorMessage = if (!stillOnline) "Network connection lost. Queuing GPS fixes." else it.errorMessage
                    )
                }
            }
        }
        networkCallback = callback
        runCatching { cm.registerDefaultNetworkCallback(callback) }
    }

    private fun isCurrentlyOnline(): Boolean {
        val cm = connectivityManager ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun refreshOngoingNotification(statusLine: String) {
        if (activeTripId.isBlank()) return
        val notif = AppNotificationHelper.buildDriverTrackingNotification(
            context = this,
            busNumber = activeBusNumber,
            routeName = activeRouteName,
            statusLine = statusLine
        )
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        runCatching { manager?.notify(NOTIFICATION_ID, notif) }
    }

    private fun stopTrackingAndSelf(reason: String) {
        locationUpdatesStarted = false
        runCatching { fusedClient.removeLocationUpdates(locationCallback) }
        tripMonitorJob?.cancel()
        tripMonitorJob = null
        activeTripId = ""
        _telemetryState.value = DriverTrackingUiSnapshot(
            isTracking = false,
            statusMessage = reason
        )
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        locationUpdatesStarted = false
        runCatching { fusedClient.removeLocationUpdates(locationCallback) }
        networkCallback?.let { cb -> runCatching { connectivityManager?.unregisterNetworkCallback(cb) } }
        networkCallback = null
        tripMonitorJob?.cancel()
        serviceScope.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        _telemetryState.value = DriverTrackingUiSnapshot(isTracking = false, statusMessage = "Trip idle")
        super.onDestroy()
    }

    companion object {
        private const val TAG = "DriverTrackingService"
        private const val NOTIFICATION_ID = 4102
        private const val MAX_BUFFER_SIZE = 12
        private const val MAX_BUFFER_AGE_MS = 120_000L

        const val ACTION_START_TRACKING = "com.example.location.ACTION_START_TRACKING"
        const val ACTION_STOP_TRACKING = "com.example.location.ACTION_STOP_TRACKING"
        const val EXTRA_SCHOOL_ID = "extra_school_id"
        const val EXTRA_BUS_ID = "extra_bus_id"
        const val EXTRA_BUS_NUMBER = "extra_bus_number"
        const val EXTRA_ROUTE_NAME = "extra_route_name"
        const val EXTRA_TRIP_ID = "extra_trip_id"

        private val _telemetryState = MutableStateFlow(DriverTrackingUiSnapshot())
        val telemetryState: StateFlow<DriverTrackingUiSnapshot> = _telemetryState.asStateFlow()

        fun startTracking(
            context: Context,
            schoolId: String,
            busId: String,
            busNumber: String,
            routeName: String,
            tripId: String
        ) {
            val intent = Intent(context, DriverTrackingService::class.java).apply {
                action = ACTION_START_TRACKING
                putExtra(EXTRA_SCHOOL_ID, schoolId)
                putExtra(EXTRA_BUS_ID, busId)
                putExtra(EXTRA_BUS_NUMBER, busNumber)
                putExtra(EXTRA_ROUTE_NAME, routeName)
                putExtra(EXTRA_TRIP_ID, tripId)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopTracking(context: Context) {
            val intent = Intent(context, DriverTrackingService::class.java)
            runCatching { context.stopService(intent) }
            _telemetryState.value = DriverTrackingUiSnapshot(isTracking = false, statusMessage = "Trip idle")
        }
    }
}
