package com.example.util

import com.example.data.model.Bus
import com.example.data.model.LiveBusLocation
import com.example.data.model.RouteStop
import com.example.data.model.Student
import com.example.data.model.TransportRoute
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class BusTelemetryStatus(val label: String) {
    LIVE("LIVE"),
    STALE("GPS UNAVAILABLE"),
    TRIP_ENDED("TRIP ENDED"),
    WAITING_FOR_GPS("WAITING FOR GPS"),
    IDLE("IDLE")
}

data class EvaluatedBusTelemetry(
    val status: BusTelemetryStatus,
    val isLiveFresh: Boolean,
    val isMoving: Boolean,
    val motionLabel: String,
    val ageSeconds: Long?,
    val lastUpdatedRelative: String,
    val activeSourceLabel: String,
    val nextStopName: String?,
    val etaMinutes: Int?,
    val etaDetail: String
)

data class StudentBusAssignment(
    val bus: Bus?,
    val route: TransportRoute?
)

object BusTrackingEvaluator {

    fun haversineMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2.0)
        val c = 2.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return r * c
    }

    /**
     * Resolves ONLY the bus and route assigned to the linked student.
     * Never falls back to unrelated buses or routes.
     */
    fun resolveStudentBusAndRoute(
        student: Student?,
        buses: List<Bus>,
        routes: List<TransportRoute>
    ): StudentBusAssignment {
        if (student == null) return StudentBusAssignment(bus = null, route = null)
        val route = if (student.busRouteId.isNotBlank()) {
            routes.firstOrNull { it.id == student.busRouteId }
        } else {
            null
        }
        val busId = student.assignedBusId.ifBlank { route?.busId.orEmpty() }
        val bus = if (busId.isNotBlank()) {
            buses.firstOrNull { it.id == busId }
        } else {
            null
        }
        val resolvedRoute = route ?: bus?.let { b ->
            routes.firstOrNull { it.busId == b.id }
        }
        return StudentBusAssignment(bus = bus, route = resolvedRoute)
    }

    fun formatRelativeAge(ageSeconds: Long?): String {
        if (ageSeconds == null) return "No GPS updates yet"
        return when {
            ageSeconds < 5L -> "Just now"
            ageSeconds < 60L -> "${ageSeconds}s ago"
            ageSeconds < 3600L -> "${ageSeconds / 60L}m ${ageSeconds % 60L}s ago"
            else -> "${ageSeconds / 3600L}h ago"
        }
    }

    fun formatSourceLabel(source: String?): String = when (source) {
        "driver_phone" -> "Driver Phone GPS"
        "hardware_tracker" -> "Hardware GPS Tracker"
        else -> "Not Reporting"
    }

    fun evaluate(
        live: LiveBusLocation?,
        bus: Bus?,
        route: TransportRoute?,
        student: Student?,
        freshnessThresholdSec: Long,
        nowMs: Long = System.currentTimeMillis()
    ): EvaluatedBusTelemetry {
        val threshold = freshnessThresholdSec.coerceIn(10L, 600L)
        val busTripActive = bus?.activeTripStatus == "active"

        if (live == null) {
            val status = if (busTripActive) BusTelemetryStatus.WAITING_FOR_GPS else BusTelemetryStatus.IDLE
            val fallbackNext = student?.busStopName?.takeIf { it.isNotBlank() }
                ?: route?.stops?.sortedBy { it.sequence }?.firstOrNull()?.name
                ?: route?.pickupPoints?.firstOrNull()
            return EvaluatedBusTelemetry(
                status = status,
                isLiveFresh = false,
                isMoving = false,
                motionLabel = if (busTripActive) "Waiting for first GPS lock" else "Trip not active",
                ageSeconds = null,
                lastUpdatedRelative = "No GPS updates yet",
                activeSourceLabel = formatSourceLabel(bus?.activeGpsSource),
                nextStopName = fallbackNext,
                etaMinutes = null,
                etaDetail = "ETA unavailable until live trip GPS is active"
            )
        }

        val ageSeconds = if (live.updatedAt > 0L) max(0L, (nowMs - live.updatedAt) / 1000L) else null
        val isFresh = ageSeconds != null && ageSeconds <= threshold

        val status = when {
            live.tripStatus == "ended" || live.tripStatus == "force_ended" -> BusTelemetryStatus.TRIP_ENDED
            live.tripStatus != "active" && !busTripActive -> BusTelemetryStatus.IDLE
            !isFresh -> BusTelemetryStatus.STALE
            else -> BusTelemetryStatus.LIVE
        }

        val isLiveFresh = status == BusTelemetryStatus.LIVE
        val isMoving = isLiveFresh && live.speed >= 1.0
        val speedKmh = (live.speed * 3.6).roundToInt()

        val motionLabel = when (status) {
            BusTelemetryStatus.LIVE -> if (isMoving) "Moving ($speedKmh km/h)" else "Stopped"
            BusTelemetryStatus.STALE -> "GPS unavailable (stale signal)"
            BusTelemetryStatus.TRIP_ENDED -> "Trip ended"
            BusTelemetryStatus.WAITING_FOR_GPS -> "Waiting for GPS fix"
            BusTelemetryStatus.IDLE -> "Idle"
        }

        val (nextStopName, etaMinutes, etaDetail) = computeNextStopAndEta(
            live = live,
            isLiveFresh = isLiveFresh,
            route = route,
            student = student
        )

        return EvaluatedBusTelemetry(
            status = status,
            isLiveFresh = isLiveFresh,
            isMoving = isMoving,
            motionLabel = motionLabel,
            ageSeconds = ageSeconds,
            lastUpdatedRelative = formatRelativeAge(ageSeconds),
            activeSourceLabel = formatSourceLabel(live.source),
            nextStopName = nextStopName,
            etaMinutes = etaMinutes,
            etaDetail = etaDetail
        )
    }

    private fun computeNextStopAndEta(
        live: LiveBusLocation,
        isLiveFresh: Boolean,
        route: TransportRoute?,
        student: Student?
    ): Triple<String?, Int?, String> {
        val orderedStops: List<RouteStop> = route?.stops
            ?.sortedBy { it.sequence }
            ?: emptyList()
        val geocodedStops = orderedStops.filter { it.latitude != null && it.longitude != null }

        if (geocodedStops.isEmpty()) {
            val stopLabel = student?.busStopName?.takeIf { it.isNotBlank() }
                ?: orderedStops.firstOrNull()?.name
                ?: route?.pickupPoints?.firstOrNull()
            return Triple(
                stopLabel,
                null,
                "ETA unavailable (route stop GPS coordinates not configured)"
            )
        }

        if (!isLiveFresh) {
            val fallbackStop = student?.busStopName?.takeIf { it.isNotBlank() }
                ?: geocodedStops.first().name
            return Triple(
                fallbackStop,
                null,
                "ETA paused while GPS signal is unavailable"
            )
        }

        // Find nearest geocoded stop; if already within 80m of it and another stop follows, advance to the next stop
        var closestIndex = 0
        var closestDist = Double.MAX_VALUE
        geocodedStops.forEachIndexed { idx, stop ->
            val d = haversineMeters(live.latitude, live.longitude, stop.latitude!!, stop.longitude!!)
            if (d < closestDist) {
                closestDist = d
                closestIndex = idx
            }
        }

        val nextStop = if (closestDist <= 80.0 && closestIndex + 1 < geocodedStops.size) {
            geocodedStops[closestIndex + 1]
        } else {
            geocodedStops[closestIndex]
        }

        // Prefer student's assigned stop for ETA if geocoded; also display upcoming route stop
        val studentGeocodedStop = student?.busStopName?.takeIf { it.isNotBlank() }?.let { target ->
            geocodedStops.firstOrNull { it.name.equals(target.trim(), ignoreCase = true) }
        }
        val etaTarget = studentGeocodedStop ?: nextStop
        val distToTarget = haversineMeters(
            live.latitude,
            live.longitude,
            etaTarget.latitude!!,
            etaTarget.longitude!!
        )

        if (distToTarget <= 60.0) {
            return Triple(
                nextStop.name,
                0,
                "Arriving now at ${etaTarget.name}"
            )
        }

        val effectiveSpeedMps = if (live.speed >= 2.0) {
            live.speed.coerceIn(2.0, 22.0)
        } else {
            6.5 // Conservative ~23 km/h urban bus average when briefly stopped at a junction
        }
        val mins = max(1, ((distToTarget / effectiveSpeedMps) / 60.0).roundToInt())
        val km = String.format(java.util.Locale.US, "%.1f km", distToTarget / 1000.0)
        return Triple(
            nextStop.name,
            mins,
            "~$mins min to ${etaTarget.name} ($km away)"
        )
    }
}
