package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class GpsSourceMode(val key: String, val label: String) {
    DRIVER_ONLY("DRIVER_ONLY", "Driver Phone Only"),
    HARDWARE_ONLY("HARDWARE_ONLY", "Hardware Tracker Only"),
    BOTH("BOTH", "Both (Auto-Failover)");

    companion object {
        fun fromKey(raw: String?): GpsSourceMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: BOTH
    }
}

@Keep
@IgnoreExtraProperties
data class RouteStop(
    val stopId: String = "",
    val name: String = "",
    val sequence: Int = 0,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val scheduledTime: String = ""
)

@Keep
@IgnoreExtraProperties
data class DriverInvite(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val email: String = "",
    val name: String = "",
    val phone: String = "",
    val driverId: String = "",
    val licenseNumber: String = "",
    val assignedBusId: String = "",
    val active: Boolean = true,
    val photoData: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Driver(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val userId: String = "",
    val email: String = "",
    val name: String = "",
    val phone: String = "",
    val licenseNumber: String = "",
    val assignedBusId: String = "",
    val active: Boolean = true,
    val photoData: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GpsDevice(
    @DocumentId val id: String = "",
    val deviceId: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val busId: String = "",
    val label: String = "",
    val adapterType: String = "generic_webhook",
    val secretLast4: String = "",
    val active: Boolean = true,
    val lastAcceptedDeviceTsMs: Long = 0L,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BusTrip(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val busId: String = "",
    val busNumber: String = "",
    val routeId: String = "",
    val routeName: String = "",
    val driverUid: String = "",
    val driverEmail: String = "",
    val driverName: String = "",
    val status: String = "active",
    val activeSource: String = "driver_phone",
    val authorizedParentUids: List<String> = emptyList(),
    @ServerTimestamp val startedAt: Timestamp? = null,
    @ServerTimestamp val endedAt: Timestamp? = null,
    val endedByUid: String = "",
    val lastLat: Double? = null,
    val lastLng: Double? = null,
    @ServerTimestamp val lastUpdatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FailoverEvent(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val busId: String = "",
    val tripId: String = "",
    val fromSource: String = "",
    val toSource: String = "",
    val reason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
data class LiveBusLocation(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val speed: Double = 0.0,
    val bearing: Double = 0.0,
    val accuracy: Double = 0.0,
    val updatedAt: Long = 0L,
    val source: String = "driver_phone",
    val tripId: String = "",
    val tripStatus: String = "idle"
)

@Keep
data class SourceCandidateHealth(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val speed: Double = 0.0,
    val bearing: Double = 0.0,
    val accuracy: Double = 0.0,
    val deviceTimestampMs: Long = 0L,
    val updatedAt: Long = 0L,
    val healthy: Boolean = false,
    val tripId: String = "",
    val lastError: String = ""
)

@Keep
data class BusSourceDiagnostics(
    val driverPhone: SourceCandidateHealth? = null,
    val hardwareTracker: SourceCandidateHealth? = null,
    val failoverActive: Boolean = false,
    val activeSource: String = "",
    val lastFailoverReason: String = "",
    val lastFailoverAt: Long = 0L
)

data class DriverTrackingUiSnapshot(
    val isTracking: Boolean = false,
    val activeBusId: String = "",
    val activeBusNumber: String = "",
    val activeRouteName: String = "",
    val activeTripId: String = "",
    val hasGpsFix: Boolean = false,
    val isNetworkOnline: Boolean = true,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val speedMps: Float = 0f,
    val accuracyMeters: Float? = null,
    val lastSentAtMs: Long? = null,
    val bufferedCount: Int = 0,
    val statusMessage: String = "Trip idle",
    val errorMessage: String? = null
)
