import { FieldValue } from "firebase-admin/firestore";
import { ServerValue } from "firebase-admin/database";
import { getDb, getRtdb } from "../firebase";
import {
  BusGpsPolicy,
  BusSourceDiagnostics,
  CanonicalLocation,
  DEFAULT_BUS_GPS_POLICY,
  FailoverEventPayload,
  GpsSource,
  GpsSourceMode,
  RawGpsInput,
  SourceCandidateState,
} from "./types";
import { validateAndNormalizeGpsInput, ValidationFailure } from "./validation";

export interface FailoverDecisionInput {
  incoming: CanonicalLocation;
  deviceTimestampMs: number;
  policy: BusGpsPolicy;
  existingLive: CanonicalLocation | null;
  existingDiagnostics: BusSourceDiagnostics | null;
  nowMs: number;
}

export interface FailoverDecisionOutput {
  acceptedForLive: boolean;
  reason: string;
  nextLiveLocation: CanonicalLocation | null;
  nextDiagnostics: BusSourceDiagnostics;
  failoverEvent: Omit<FailoverEventPayload, "schoolId" | "busId"> | null;
}

export function isSourceFresh(
  candidate: Pick<SourceCandidateState, "healthy" | "updatedAt"> | undefined | null,
  freshnessThresholdSec: number,
  nowMs: number
): boolean {
  if (!candidate || !candidate.healthy) return false;
  return nowMs - candidate.updatedAt <= freshnessThresholdSec * 1000;
}

/**
 * Pure dual-source selection & failover engine.
 * Guarantees we never mix or average coordinates across GPS sources.
 */
export function evaluateFailoverDecision(
  input: FailoverDecisionInput
): FailoverDecisionOutput {
  const { incoming, deviceTimestampMs, policy, existingLive, existingDiagnostics, nowMs } = input;

  const nextCandidate: SourceCandidateState = {
    latitude: incoming.latitude,
    longitude: incoming.longitude,
    speed: incoming.speed,
    bearing: incoming.bearing,
    accuracy: incoming.accuracy,
    deviceTimestampMs,
    updatedAt: nowMs,
    healthy: true,
    tripId: incoming.tripId,
  };

  const nextDiagnostics: BusSourceDiagnostics = {
    ...(existingDiagnostics || {}),
    [incoming.source]: nextCandidate,
  };

  // Mode 1: DRIVER_ONLY
  if (policy.mode === "DRIVER_ONLY") {
    if (incoming.source !== "driver_phone") {
      return {
        acceptedForLive: false,
        reason: "policy_driver_only",
        nextLiveLocation: existingLive,
        nextDiagnostics,
        failoverEvent: null,
      };
    }
    nextDiagnostics.failoverActive = false;
    nextDiagnostics.activeSource = "driver_phone";
    return {
      acceptedForLive: true,
      reason: "driver_only_active",
      nextLiveLocation: incoming,
      nextDiagnostics,
      failoverEvent: null,
    };
  }

  // Mode 2: HARDWARE_ONLY
  if (policy.mode === "HARDWARE_ONLY") {
    if (incoming.source !== "hardware_tracker") {
      return {
        acceptedForLive: false,
        reason: "policy_hardware_only",
        nextLiveLocation: existingLive,
        nextDiagnostics,
        failoverEvent: null,
      };
    }
    nextDiagnostics.failoverActive = false;
    nextDiagnostics.activeSource = "hardware_tracker";
    return {
      acceptedForLive: true,
      reason: "hardware_only_active",
      nextLiveLocation: incoming,
      nextDiagnostics,
      failoverEvent: null,
    };
  }

  // Mode 3: BOTH (primary + automatic failover to secondary if primary is stale/unhealthy)
  const primary = policy.primarySource;
  const secondary: GpsSource = primary === "driver_phone" ? "hardware_tracker" : "driver_phone";

  if (incoming.source === primary) {
    const recoveredFromSecondary =
      existingLive != null && existingLive.source === secondary;
    nextDiagnostics.failoverActive = false;
    nextDiagnostics.activeSource = primary;
    if (recoveredFromSecondary) {
      nextDiagnostics.lastFailoverReason = "primary_source_recovered";
      nextDiagnostics.lastFailoverAt = nowMs;
    }
    return {
      acceptedForLive: true,
      reason: recoveredFromSecondary ? "primary_recovered" : "primary_active",
      nextLiveLocation: incoming,
      nextDiagnostics,
      failoverEvent: recoveredFromSecondary
        ? {
            tripId: incoming.tripId,
            fromSource: secondary,
            toSource: primary,
            reason: "primary_source_recovered",
          }
        : null,
    };
  }

  // Incoming packet is from secondary source
  const primaryCandidate = nextDiagnostics[primary];
  const primaryCandidateFresh = isSourceFresh(
    primaryCandidate,
    policy.freshnessThresholdSec,
    nowMs
  );
  const existingLivePrimaryFresh =
    existingLive != null &&
    existingLive.source === primary &&
    nowMs - existingLive.updatedAt <= policy.freshnessThresholdSec * 1000;

  if (primaryCandidateFresh || existingLivePrimaryFresh) {
    return {
      acceptedForLive: false,
      reason: "primary_healthy_secondary_standby",
      nextLiveLocation: existingLive,
      nextDiagnostics,
      failoverEvent: null,
    };
  }

  const triggeredFailover =
    !existingLive ||
    existingLive.source !== secondary ||
    !existingDiagnostics?.failoverActive;

  nextDiagnostics.failoverActive = true;
  nextDiagnostics.activeSource = secondary;
  if (triggeredFailover) {
    nextDiagnostics.lastFailoverReason = "primary_stale_or_unavailable";
    nextDiagnostics.lastFailoverAt = nowMs;
  }

  return {
    acceptedForLive: true,
    reason: triggeredFailover ? "failover_to_secondary" : "secondary_failover_active",
    nextLiveLocation: incoming,
    nextDiagnostics,
    failoverEvent: triggeredFailover
      ? {
          tripId: incoming.tripId,
          fromSource: primary,
          toSource: secondary,
          reason: "primary_stale_or_unavailable",
        }
      : null,
  };
}

export function resolveBusPolicy(
  busData: Record<string, unknown> | undefined,
  schoolSettingsData: Record<string, unknown> | undefined
): BusGpsPolicy {
  const rawMode =
    (busData?.gpsSourceMode as string | undefined) ||
    (schoolSettingsData?.defaultGpsSourceMode as string | undefined) ||
    DEFAULT_BUS_GPS_POLICY.mode;
  const mode: GpsSourceMode =
    rawMode === "DRIVER_ONLY" || rawMode === "HARDWARE_ONLY" || rawMode === "BOTH"
      ? rawMode
      : DEFAULT_BUS_GPS_POLICY.mode;

  const rawPrimary =
    (busData?.primaryGpsSource as string | undefined) ||
    (schoolSettingsData?.defaultPrimaryGpsSource as string | undefined) ||
    DEFAULT_BUS_GPS_POLICY.primarySource;
  const primarySource: GpsSource =
    rawPrimary === "driver_phone" || rawPrimary === "hardware_tracker"
      ? rawPrimary
      : DEFAULT_BUS_GPS_POLICY.primarySource;

  const rawFreshness =
    typeof busData?.freshnessThresholdSec === "number"
      ? busData.freshnessThresholdSec
      : typeof schoolSettingsData?.gpsFreshnessThresholdSec === "number"
      ? schoolSettingsData.gpsFreshnessThresholdSec
      : DEFAULT_BUS_GPS_POLICY.freshnessThresholdSec;
  const freshnessThresholdSec = Math.max(10, Math.min(600, Math.round(rawFreshness)));

  return {
    mode,
    primarySource,
    freshnessThresholdSec,
    maxAccuracyMeters: DEFAULT_BUS_GPS_POLICY.maxAccuracyMeters,
  };
}

export type IngestLocationOutcome =
  | {
      accepted: true;
      promotedToLive: boolean;
      reason: string;
      activeSource: GpsSource | null;
      failoverTriggered: boolean;
    }
  | {
      accepted: false;
      code: ValidationFailure["code"];
      reason: string;
    };

/**
 * Validates, normalizes, runs dual-source failover, updates RTDB, and logs failover/trip state.
 */
export async function processNormalizedLocationUpdate(
  raw: RawGpsInput,
  options?: {
    busData?: Record<string, unknown>;
    lastDeviceTimestampMs?: number | null;
  }
): Promise<IngestLocationOutcome> {
  const db = getDb();
  const rtdb = getRtdb();
  const nowMs = Date.now();

  const [busSnap, settingsSnap, liveSnap, diagSnap] = await Promise.all([
    options?.busData
      ? Promise.resolve(null)
      : db.collection("buses").doc(raw.busId).get(),
    db.collection("schoolSettings").doc("profile").get(),
    rtdb.ref(`schools/${raw.schoolId}/liveBuses/${raw.busId}`).get(),
    rtdb.ref(`schools/${raw.schoolId}/sourceStates/${raw.busId}`).get(),
  ]);

  const busData =
    options?.busData || (busSnap?.exists ? (busSnap.data() as Record<string, unknown>) : undefined);
  const settingsData = settingsSnap.exists
    ? (settingsSnap.data() as Record<string, unknown>)
    : undefined;
  const policy = resolveBusPolicy(busData, settingsData);

  const existingDiagnostics = diagSnap.exists()
    ? (diagSnap.val() as BusSourceDiagnostics)
    : null;
  const existingLive = liveSnap.exists() ? (liveSnap.val() as CanonicalLocation) : null;
  const previousCandidate = existingDiagnostics?.[raw.source] || null;

  const validation = validateAndNormalizeGpsInput(raw, nowMs, {
    maxAccuracyMeters: policy.maxAccuracyMeters,
    previousCandidate,
    lastDeviceTimestampMs: options?.lastDeviceTimestampMs ?? null,
  });

  if (!validation.ok) {
    // Record error on diagnostic state without altering live location
    await rtdb
      .ref(`schools/${raw.schoolId}/sourceStates/${raw.busId}/${raw.source}/lastError`)
      .set(`${validation.code}: ${validation.message}`);
    return {
      accepted: false,
      code: validation.code,
      reason: validation.message,
    };
  }

  const decision = evaluateFailoverDecision({
    incoming: validation.normalized,
    deviceTimestampMs: validation.deviceTimestampMs,
    policy,
    existingLive,
    existingDiagnostics,
    nowMs,
  });

  const rtdbUpdates: Record<string, unknown> = {};
  rtdbUpdates[`schools/${raw.schoolId}/sourceStates/${raw.busId}`] = decision.nextDiagnostics;

  if (decision.acceptedForLive && decision.nextLiveLocation) {
    rtdbUpdates[`schools/${raw.schoolId}/liveBuses/${raw.busId}`] = {
      ...decision.nextLiveLocation,
      updatedAt: ServerValue.TIMESTAMP,
    };
  }

  await rtdb.ref().update(rtdbUpdates);

  const writes: Promise<unknown>[] = [];

  if (decision.acceptedForLive && decision.nextLiveLocation) {
    writes.push(
      db.collection("buses").doc(raw.busId).set(
        {
          gpsActive: true,
          currentLat: decision.nextLiveLocation.latitude,
          currentLng: decision.nextLiveLocation.longitude,
          activeGpsSource: decision.nextLiveLocation.source,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      )
    );
    if (raw.tripId) {
      writes.push(
        db.collection("busTrips").doc(raw.tripId).set(
          {
            activeSource: decision.nextLiveLocation.source,
            lastLat: decision.nextLiveLocation.latitude,
            lastLng: decision.nextLiveLocation.longitude,
            lastUpdatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        )
      );
    }
  }

  if (decision.failoverEvent) {
    writes.push(
      db.collection("failoverEvents").add({
        schoolId: raw.schoolId,
        busId: raw.busId,
        tripId: decision.failoverEvent.tripId,
        fromSource: decision.failoverEvent.fromSource,
        toSource: decision.failoverEvent.toSource,
        reason: decision.failoverEvent.reason,
        createdAt: FieldValue.serverTimestamp(),
      })
    );
  }

  if (writes.length > 0) {
    await Promise.all(writes);
  }

  return {
    accepted: true,
    promotedToLive: decision.acceptedForLive,
    reason: decision.reason,
    activeSource: decision.nextLiveLocation?.source ?? existingLive?.source ?? null,
    failoverTriggered: Boolean(decision.failoverEvent),
  };
}
