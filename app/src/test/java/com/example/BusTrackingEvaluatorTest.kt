package com.example

import com.example.data.model.Bus
import com.example.data.model.LiveBusLocation
import com.example.data.model.RouteStop
import com.example.data.model.Student
import com.example.data.model.TransportRoute
import com.example.util.BusTelemetryStatus
import com.example.util.BusTrackingEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BusTrackingEvaluatorTest {

    private val nowMs = 1_764_000_000_000L

    private val sampleBus = Bus(
        id = "bus_1",
        schoolId = "schoolconnect_main",
        busNumber = "SJ-01",
        activeTripId = "trip_1",
        activeTripStatus = "active",
        freshnessThresholdSec = 45L
    )

    private val sampleRoute = TransportRoute(
        id = "route_1",
        schoolId = "schoolconnect_main",
        routeName = "North Loop",
        busId = "bus_1",
        stops = listOf(
            RouteStop(stopId = "s1", name = "Sector 10 Gate", sequence = 1, latitude = 28.6150, longitude = 77.2100),
            RouteStop(stopId = "s2", name = "ST. John's Campus", sequence = 2, latitude = 28.6250, longitude = 77.2200)
        )
    )

    private val sampleStudent = Student(
        id = "stu_1",
        fullName = "Aarav",
        busRouteId = "route_1",
        assignedBusId = "bus_1",
        busStopName = "Sector 10 Gate"
    )

    @Test
    fun freshLiveLocationReportsMovingNextStopAndEta() {
        val live = LiveBusLocation(
            latitude = 28.6100,
            longitude = 77.2050,
            speed = 8.0, // ~29 km/h
            bearing = 45.0,
            accuracy = 10.0,
            updatedAt = nowMs - 8_000L,
            source = "driver_phone",
            tripId = "trip_1",
            tripStatus = "active"
        )

        val evaluated = BusTrackingEvaluator.evaluate(
            live = live,
            bus = sampleBus,
            route = sampleRoute,
            student = sampleStudent,
            freshnessThresholdSec = 45L,
            nowMs = nowMs
        )

        assertEquals(BusTelemetryStatus.LIVE, evaluated.status)
        assertTrue(evaluated.isLiveFresh)
        assertTrue(evaluated.isMoving)
        assertEquals("Driver Phone GPS", evaluated.activeSourceLabel)
        assertEquals("Sector 10 Gate", evaluated.nextStopName)
        assertNotNull(evaluated.etaMinutes)
        assertTrue(evaluated.etaMinutes!! >= 1)
    }

    @Test
    fun staleLiveLocationNeverLabeledLive() {
        val staleLive = LiveBusLocation(
            latitude = 28.6100,
            longitude = 77.2050,
            speed = 10.0,
            bearing = 45.0,
            accuracy = 10.0,
            updatedAt = nowMs - 95_000L, // > 45s threshold
            source = "hardware_tracker",
            tripId = "trip_1",
            tripStatus = "active"
        )

        val evaluated = BusTrackingEvaluator.evaluate(
            live = staleLive,
            bus = sampleBus,
            route = sampleRoute,
            student = sampleStudent,
            freshnessThresholdSec = 45L,
            nowMs = nowMs
        )

        assertEquals(BusTelemetryStatus.STALE, evaluated.status)
        assertFalse(evaluated.isLiveFresh)
        assertFalse(evaluated.isMoving)
        assertNull(evaluated.etaMinutes)
        assertTrue(evaluated.motionLabel.contains("unavailable", ignoreCase = true))
    }

    @Test
    fun missingStopCoordinatesSkipsFakeEta() {
        val routeWithoutCoords = sampleRoute.copy(
            stops = emptyList(),
            pickupPoints = listOf("Sector 10 Gate", "Main Market")
        )
        val live = LiveBusLocation(
            latitude = 28.6100,
            longitude = 77.2050,
            speed = 0.2,
            updatedAt = nowMs - 4_000L,
            source = "driver_phone",
            tripId = "trip_1",
            tripStatus = "active"
        )

        val evaluated = BusTrackingEvaluator.evaluate(
            live = live,
            bus = sampleBus,
            route = routeWithoutCoords,
            student = sampleStudent,
            freshnessThresholdSec = 45L,
            nowMs = nowMs
        )

        assertEquals(BusTelemetryStatus.LIVE, evaluated.status)
        assertFalse(evaluated.isMoving)
        assertEquals("Stopped", evaluated.motionLabel)
        assertNull(evaluated.etaMinutes)
    }

    @Test
    fun unassignedStudentReceivesNoBusOrRoute() {
        val unassignedStudent = Student(id = "stu_2", fullName = "Meera", busRouteId = "", assignedBusId = "")
        val assignment = BusTrackingEvaluator.resolveStudentBusAndRoute(
            student = unassignedStudent,
            buses = listOf(sampleBus),
            routes = listOf(sampleRoute)
        )
        assertNull(assignment.bus)
        assertNull(assignment.route)
    }
}
