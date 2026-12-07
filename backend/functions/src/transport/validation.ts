import { CanonicalLocation, RawGpsInput, SourceCandidateState } from "./types";

const ID_PATTERN = /^[a-zA-Z0-9_\-@.]{1,128}$/;

export interface ValidationFailure {
  ok: false;
  code:
    | "invalid_id"
    | "invalid_coordinates"
    | "invalid_accuracy"
    | "invalid_kinematics"
    | "invalid_timestamp"
    | "replayed_timestamp"
    | "stale_packet"
    | "implausible_jump";
  message: string;
}

export interface ValidationSuccess {
  ok: true;
  normalized: CanonicalLocation;
  deviceTimestampMs: number;
}

export type ValidationResult = ValidationSuccess | ValidationFailure;

export function isValidEntityId(value: unknown): value is string {
  return typeof value === "string" && ID_PATTERN.test(value);
}

export function haversineMeters(
  lat1: number,
  lng1: number,
  lat2: number,
  lng2: number
): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const r = 6371000;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) *
      Math.cos(toRad(lat2)) *
      Math.sin(dLng / 2) *
      Math.sin(dLng / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return r * c;
}

export function validateAndNormalizeGpsInput(
  raw: RawGpsInput,
  nowMs: number,
  options?: {
    maxAccuracyMeters?: number;
    maxFutureSkewMs?: number;
    maxIngestAgeMs?: number;
    maxSpeedMps?: number;
    previousCandidate?: SourceCandidateState | null;
    lastDeviceTimestampMs?: number | null;
  }
): ValidationResult {
  const maxAccuracyMeters = options?.maxAccuracyMeters ?? 150;
  const maxFutureSkewMs = options?.maxFutureSkewMs ?? 60_000;
  const maxIngestAgeMs = options?.maxIngestAgeMs ?? 15 * 60_000;
  const maxSpeedMps = options?.maxSpeedMps ?? 55; // ~198 km/h cap

  if (!isValidEntityId(raw.schoolId) || !isValidEntityId(raw.busId)) {
    return {
      ok: false,
      code: "invalid_id",
      message: "Invalid schoolId or busId format.",
    };
  }

  if (
    typeof raw.latitude !== "number" ||
    typeof raw.longitude !== "number" ||
    !Number.isFinite(raw.latitude) ||
    !Number.isFinite(raw.longitude) ||
    raw.latitude < -90 ||
    raw.latitude > 90 ||
    raw.longitude < -180 ||
    raw.longitude > 180 ||
    (Math.abs(raw.latitude) < 0.0001 && Math.abs(raw.longitude) < 0.0001)
  ) {
    return {
      ok: false,
      code: "invalid_coordinates",
      message: "Latitude or longitude is out of bounds or null-island (0,0).",
    };
  }

  if (
    typeof raw.accuracy !== "number" ||
    !Number.isFinite(raw.accuracy) ||
    raw.accuracy < 0 ||
    raw.accuracy > maxAccuracyMeters
  ) {
    return {
      ok: false,
      code: "invalid_accuracy",
      message: `GPS accuracy (${raw.accuracy}m) exceeds maximum threshold (${maxAccuracyMeters}m).`,
    };
  }

  const speed = raw.speed ?? 0;
  if (typeof speed !== "number" || !Number.isFinite(speed) || speed < -0.5 || speed > maxSpeedMps) {
    return {
      ok: false,
      code: "invalid_kinematics",
      message: `Speed (${speed} m/s) is invalid or exceeds physical threshold.`,
    };
  }

  const rawBearing = raw.bearing ?? 0;
  if (typeof rawBearing !== "number" || !Number.isFinite(rawBearing)) {
    return {
      ok: false,
      code: "invalid_kinematics",
      message: "Bearing must be a finite number.",
    };
  }
  const normalizedBearing = ((rawBearing % 360) + 360) % 360;

  if (
    typeof raw.deviceTimestampMs !== "number" ||
    !Number.isFinite(raw.deviceTimestampMs) ||
    raw.deviceTimestampMs <= 0
  ) {
    return {
      ok: false,
      code: "invalid_timestamp",
      message: "Device timestamp must be a positive epoch millisecond value.",
    };
  }

  if (raw.deviceTimestampMs > nowMs + maxFutureSkewMs) {
    return {
      ok: false,
      code: "invalid_timestamp",
      message: "Device timestamp is too far in the future.",
    };
  }

  if (nowMs - raw.deviceTimestampMs > maxIngestAgeMs) {
    return {
      ok: false,
      code: "stale_packet",
      message: "GPS packet timestamp is older than the allowed ingestion window.",
    };
  }

  const prevTs =
    options?.lastDeviceTimestampMs ??
    options?.previousCandidate?.deviceTimestampMs ??
    null;
  if (prevTs !== null && raw.deviceTimestampMs <= prevTs) {
    return {
      ok: false,
      code: "replayed_timestamp",
      message: "Rejected stale or replayed GPS packet (non-monotonic timestamp).",
    };
  }

  const prev = options?.previousCandidate;
  if (prev && prev.healthy && prev.tripId === raw.tripId) {
    const dtSeconds = (raw.deviceTimestampMs - prev.deviceTimestampMs) / 1000;
    if (dtSeconds >= 2) {
      const distMeters = haversineMeters(
        prev.latitude,
        prev.longitude,
        raw.latitude,
        raw.longitude
      );
      const impliedSpeed = distMeters / dtSeconds;
      if (impliedSpeed > 48) {
        return {
          ok: false,
          code: "implausible_jump",
          message: `Rejected implausible location jump (${Math.round(impliedSpeed)} m/s).`,
        };
      }
    }
  }

  return {
    ok: true,
    deviceTimestampMs: Math.round(raw.deviceTimestampMs),
    normalized: {
      latitude: Number(raw.latitude.toFixed(6)),
      longitude: Number(raw.longitude.toFixed(6)),
      speed: Number(Math.max(0, speed).toFixed(2)),
      bearing: Number(normalizedBearing.toFixed(1)),
      accuracy: Number(raw.accuracy.toFixed(1)),
      updatedAt: nowMs,
      source: raw.source,
      tripId: raw.tripId,
      tripStatus: raw.tripStatus,
    },
  };
}
