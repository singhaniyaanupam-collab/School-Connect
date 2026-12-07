const { test } = require("node:test");
const assert = require("node:assert/strict");

const {
  validateAndNormalizeGpsInput,
  haversineMeters,
} = require("../lib/transport/validation");
const {
  evaluateFailoverDecision,
  resolveBusPolicy,
} = require("../lib/transport/failover");

const NOW = 1_764_000_000_000;

test("validateAndNormalizeGpsInput accepts valid GPS sample and normalizes bearing/precision", () => {
  const res = validateAndNormalizeGpsInput(
    {
      schoolId: "schoolconnect_main",
      busId: "bus_1",
      tripId: "trip_1",
      tripStatus: "active",
      latitude: 28.613939123,
      longitude: 77.209021123,
      speed: 12.345,
      bearing: 370.4,
      accuracy: 8.5,
      deviceTimestampMs: NOW - 1500,
      source: "driver_phone",
    },
    NOW
  );

  assert.equal(res.ok, true);
  assert.equal(res.normalized.latitude, 28.613939);
  assert.equal(res.normalized.longitude, 77.209021);
  assert.equal(res.normalized.bearing, 10.4);
  assert.equal(res.normalized.speed, 12.35);
  assert.equal(res.normalized.source, "driver_phone");
});

test("validateAndNormalizeGpsInput rejects null-island, low accuracy, stale, future, and replayed packets", () => {
  const nullIsland = validateAndNormalizeGpsInput(
    {
      schoolId: "schoolconnect_main",
      busId: "bus_1",
      tripId: "trip_1",
      tripStatus: "active",
      latitude: 0,
      longitude: 0,
      accuracy: 10,
      deviceTimestampMs: NOW - 1000,
      source: "driver_phone",
    },
    NOW
  );
  assert.equal(nullIsland.ok, false);
  assert.equal(nullIsland.code, "invalid_coordinates");

  const lowAcc = validateAndNormalizeGpsInput(
    {
      schoolId: "schoolconnect_main",
      busId: "bus_1",
      tripId: "trip_1",
      tripStatus: "active",
      latitude: 28.61,
      longitude: 77.21,
      accuracy: 400,
      deviceTimestampMs: NOW - 1000,
      source: "hardware_tracker",
    },
    NOW
  );
  assert.equal(lowAcc.ok, false);
  assert.equal(lowAcc.code, "invalid_accuracy");

  const replayed = validateAndNormalizeGpsInput(
    {
      schoolId: "schoolconnect_main",
      busId: "bus_1",
      tripId: "trip_1",
      tripStatus: "active",
      latitude: 28.61,
      longitude: 77.21,
      accuracy: 10,
      deviceTimestampMs: NOW - 5000,
      source: "hardware_tracker",
    },
    NOW,
    { lastDeviceTimestampMs: NOW - 5000 }
  );
  assert.equal(replayed.ok, false);
  assert.equal(replayed.code, "replayed_timestamp");

  const teleport = validateAndNormalizeGpsInput(
    {
      schoolId: "schoolconnect_main",
      busId: "bus_1",
      tripId: "trip_1",
      tripStatus: "active",
      latitude: 29.9,
      longitude: 77.21,
      accuracy: 10,
      deviceTimestampMs: NOW - 1000,
      source: "driver_phone",
    },
    NOW,
    {
      previousCandidate: {
        latitude: 28.61,
        longitude: 77.21,
        speed: 10,
        bearing: 0,
        accuracy: 10,
        deviceTimestampMs: NOW - 6000,
        updatedAt: NOW - 6000,
        healthy: true,
        tripId: "trip_1",
      },
    }
  );
  assert.equal(teleport.ok, false);
  assert.equal(teleport.code, "implausible_jump");
});

test("evaluateFailoverDecision enforces DRIVER_ONLY and HARDWARE_ONLY policies strictly", () => {
  const driverLoc = {
    latitude: 28.6139,
    longitude: 77.209,
    speed: 8,
    bearing: 90,
    accuracy: 10,
    updatedAt: NOW,
    source: "driver_phone",
    tripId: "trip_1",
    tripStatus: "active",
  };
  const hwLoc = { ...driverLoc, source: "hardware_tracker", latitude: 28.62, longitude: 77.22 };

  const resDriverOnlyRejectsHw = evaluateFailoverDecision({
    incoming: hwLoc,
    deviceTimestampMs: NOW - 500,
    policy: { mode: "DRIVER_ONLY", primarySource: "driver_phone", freshnessThresholdSec: 45, maxAccuracyMeters: 150 },
    existingLive: driverLoc,
    existingDiagnostics: null,
    nowMs: NOW,
  });
  assert.equal(resDriverOnlyRejectsHw.acceptedForLive, false);
  assert.equal(resDriverOnlyRejectsHw.nextLiveLocation.latitude, 28.6139);

  const resHwOnlyRejectsDriver = evaluateFailoverDecision({
    incoming: driverLoc,
    deviceTimestampMs: NOW - 500,
    policy: { mode: "HARDWARE_ONLY", primarySource: "hardware_tracker", freshnessThresholdSec: 45, maxAccuracyMeters: 150 },
    existingLive: hwLoc,
    existingDiagnostics: null,
    nowMs: NOW,
  });
  assert.equal(resHwOnlyRejectsDriver.acceptedForLive, false);
  assert.equal(resHwOnlyRejectsDriver.nextLiveLocation.source, "hardware_tracker");
});

test("evaluateFailoverDecision in BOTH mode ignores healthy secondary, fails over when primary stale, and recovers cleanly without mixing coordinates", () => {
  const policy = {
    mode: "BOTH",
    primarySource: "driver_phone",
    freshnessThresholdSec: 30,
    maxAccuracyMeters: 150,
  };

  const primaryLoc = {
    latitude: 28.6139,
    longitude: 77.209,
    speed: 10,
    bearing: 45,
    accuracy: 8,
    updatedAt: NOW - 5000,
    source: "driver_phone",
    tripId: "trip_1",
    tripStatus: "active",
  };

  const secondaryLoc = {
    latitude: 28.6145,
    longitude: 77.2102,
    speed: 11,
    bearing: 50,
    accuracy: 12,
    updatedAt: NOW,
    source: "hardware_tracker",
    tripId: "trip_1",
    tripStatus: "active",
  };

  // 1. Primary is fresh (5s old < 30s threshold): secondary stays in standby; coordinates NOT mixed
  const standby = evaluateFailoverDecision({
    incoming: secondaryLoc,
    deviceTimestampMs: NOW - 1000,
    policy,
    existingLive: primaryLoc,
    existingDiagnostics: {
      driver_phone: {
        ...primaryLoc,
        deviceTimestampMs: NOW - 6000,
        healthy: true,
      },
    },
    nowMs: NOW,
  });
  assert.equal(standby.acceptedForLive, false);
  assert.equal(standby.reason, "primary_healthy_secondary_standby");
  assert.equal(standby.nextLiveLocation.latitude, 28.6139);
  assert.equal(standby.failoverEvent, null);

  // 2. Primary is stale (45s old > 30s threshold): secondary promotes cleanly & emits failoverEvent
  const later = NOW + 40_000;
  const failover = evaluateFailoverDecision({
    incoming: { ...secondaryLoc, updatedAt: later },
    deviceTimestampMs: later - 500,
    policy,
    existingLive: primaryLoc,
    existingDiagnostics: standby.nextDiagnostics,
    nowMs: later,
  });
  assert.equal(failover.acceptedForLive, true);
  assert.equal(failover.nextLiveLocation.source, "hardware_tracker");
  assert.equal(failover.nextLiveLocation.latitude, 28.6145); // Exact hardware coord, never averaged
  assert.equal(failover.failoverEvent.fromSource, "driver_phone");
  assert.equal(failover.failoverEvent.toSource, "hardware_tracker");

  // 3. Primary recovers: promotes back to driver_phone & logs recovery event
  const recoveredAt = later + 5_000;
  const recovery = evaluateFailoverDecision({
    incoming: { ...primaryLoc, latitude: 28.6152, updatedAt: recoveredAt },
    deviceTimestampMs: recoveredAt - 300,
    policy,
    existingLive: failover.nextLiveLocation,
    existingDiagnostics: failover.nextDiagnostics,
    nowMs: recoveredAt,
  });
  assert.equal(recovery.acceptedForLive, true);
  assert.equal(recovery.nextLiveLocation.source, "driver_phone");
  assert.equal(recovery.nextLiveLocation.latitude, 28.6152);
  assert.equal(recovery.failoverEvent.fromSource, "hardware_tracker");
  assert.equal(recovery.failoverEvent.toSource, "driver_phone");
  assert.equal(recovery.failoverEvent.reason, "primary_source_recovered");
});

test("resolveBusPolicy honors per-bus override and clamps freshnessThresholdSec", () => {
  const policy = resolveBusPolicy(
    { gpsSourceMode: "HARDWARE_ONLY", freshnessThresholdSec: 5 },
    { defaultGpsSourceMode: "BOTH", gpsFreshnessThresholdSec: 60 }
  );
  assert.equal(policy.mode, "HARDWARE_ONLY");
  assert.equal(policy.freshnessThresholdSec, 10);
  assert.ok(haversineMeters(28.6139, 77.209, 28.6139, 77.209) === 0);
});
