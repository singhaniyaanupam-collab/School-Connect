import { FieldValue } from "firebase-admin/firestore";
import { HttpsError, onCall, onRequest } from "firebase-functions/v2/https";
import { DEFAULT_SCHOOL_ID, getDb } from "../firebase";
import { processNormalizedLocationUpdate } from "./failover";
import {
  HardwareDeviceBinding,
  resolveHardwareAdapter,
} from "./hardwareAdapter";
import { assertVerifiedAdmin } from "./tripCallable";
import { isValidEntityId } from "./validation";

function normalizeHeaders(
  rawHeaders: Record<string, string | string[] | undefined>
): Record<string, string | undefined> {
  const out: Record<string, string | undefined> = {};
  for (const [k, v] of Object.entries(rawHeaders)) {
    if (Array.isArray(v)) {
      out[k.toLowerCase()] = v[0];
    } else if (typeof v === "string") {
      out[k.toLowerCase()] = v;
    }
  }
  return out;
}

async function resolveVerifiedDeviceAndBus(deviceId: string): Promise<
  | {
      ok: true;
      binding: HardwareDeviceBinding;
      busData: Record<string, unknown>;
      activeTripId: string;
    }
  | { ok: false; status: number; code: string; message: string }
> {
  const db = getDb();
  const deviceSnap = await db.collection("gpsDevices").doc(deviceId).get();
  if (!deviceSnap.exists) {
    return {
      ok: false,
      status: 401,
      code: "unknown_device",
      message: "Hardware GPS device is not registered.",
    };
  }
  const d = deviceSnap.data()!;
  if (d.active !== true) {
    return {
      ok: false,
      status: 403,
      code: "device_inactive",
      message: "Hardware GPS device is deactivated.",
    };
  }

  const schoolId = String(d.schoolId || DEFAULT_SCHOOL_ID);
  const busId = String(d.busId || "").trim();
  const adapterType = String(d.adapterType || "generic_webhook").trim();
  const secretHash = String(d.secretHash || "").trim();
  const lastAcceptedDeviceTsMs =
    typeof d.lastAcceptedDeviceTsMs === "number" ? d.lastAcceptedDeviceTsMs : 0;

  if (!isValidEntityId(busId)) {
    return {
      ok: false,
      status: 403,
      code: "device_unmapped",
      message: "Hardware device is not bound to a valid bus.",
    };
  }

  const busSnap = await db.collection("buses").doc(busId).get();
  if (!busSnap.exists) {
    return {
      ok: false,
      status: 403,
      code: "bus_not_found",
      message: "Bound bus record does not exist.",
    };
  }
  const busData = busSnap.data()!;
  const busSchoolId = String(busData.schoolId || DEFAULT_SCHOOL_ID);

  // Enforce strict 1-to-1 device <-> bus <-> school isolation
  if (busSchoolId !== schoolId || String(busData.gpsDeviceId || "").trim() !== deviceId) {
    return {
      ok: false,
      status: 403,
      code: "device_bus_binding_mismatch",
      message: "Hardware device does not match the bus's authorized tracker binding or school.",
    };
  }

  const activeTripId = String(busData.activeTripId || "").trim();
  const activeTripStatus = String(busData.activeTripStatus || "idle").trim();
  if (activeTripStatus !== "active" || !isValidEntityId(activeTripId)) {
    return {
      ok: false,
      status: 409,
      code: "trip_inactive",
      message: "No active authorized trip on this bus; hardware GPS updates are ignored outside active trips.",
    };
  }

  // Verify trip document matches bus & school and is still active
  const tripSnap = await db.collection("busTrips").doc(activeTripId).get();
  if (
    !tripSnap.exists ||
    tripSnap.data()?.status !== "active" ||
    tripSnap.data()?.busId !== busId ||
    tripSnap.data()?.schoolId !== schoolId
  ) {
    return {
      ok: false,
      status: 409,
      code: "trip_inactive",
      message: "Active trip record is closed or mismatched.",
    };
  }

  return {
    ok: true,
    binding: {
      deviceId,
      schoolId,
      busId,
      adapterType,
      secretHash,
      active: true,
      lastAcceptedDeviceTsMs,
    },
    busData,
    activeTripId,
  };
}

/**
 * Authenticated HTTPS webhook endpoint for dedicated hardware GPS tracker providers.
 * Accepts JSON payloads normalized through the registered HardwareTrackerAdapter.
 */
export const ingestHardwareLocation = onRequest(async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ accepted: false, code: "method_not_allowed", message: "Use POST." });
    return;
  }

  const headers = normalizeHeaders(req.headers as Record<string, string | string[] | undefined>);
  const payload = typeof req.body === "string"
    ? (() => {
        try {
          return JSON.parse(req.body);
        } catch {
          return null;
        }
      })()
    : req.body;

  const deviceId =
    typeof payload?.deviceId === "string"
      ? payload.deviceId.trim()
      : (headers["x-device-id"] || "").trim();

  if (!isValidEntityId(deviceId)) {
    res.status(400).json({
      accepted: false,
      code: "invalid_device_id",
      message: "Valid deviceId is required in payload or X-Device-Id header.",
    });
    return;
  }

  const resolved = await resolveVerifiedDeviceAndBus(deviceId);
  if (!resolved.ok) {
    res.status(resolved.status).json({
      accepted: false,
      code: resolved.code,
      message: resolved.message,
    });
    return;
  }

  const adapter = resolveHardwareAdapter(resolved.binding.adapterType);
  if (!adapter) {
    res.status(403).json({
      accepted: false,
      code: "unsupported_adapter",
      message: `Adapter type '${resolved.binding.adapterType}' is not supported.`,
    });
    return;
  }

  const nowMs = Date.now();
  const rawBody = req.rawBody ? req.rawBody.toString("utf8") : JSON.stringify(payload || {});
  const authResult = adapter.verifyAuth({
    headers,
    rawBody,
    binding: resolved.binding,
    webhookSecret: process.env.HARDWARE_WEBHOOK_SECRET,
    nowMs,
  });

  if (!authResult.ok) {
    res.status(401).json({
      accepted: false,
      code: authResult.code,
      message: authResult.message,
    });
    return;
  }

  const parsed = adapter.parseAndNormalize(
    payload,
    headers,
    resolved.binding,
    resolved.activeTripId,
    nowMs
  );

  if (!parsed.ok) {
    res.status(400).json({
      accepted: false,
      code: parsed.code,
      message: parsed.message,
    });
    return;
  }

  if (
    parsed.reportedTripStatus &&
    parsed.reportedTripStatus !== "active" &&
    parsed.reportedTripStatus !== "moving" &&
    parsed.reportedTripStatus !== "stopped"
  ) {
    res.status(409).json({
      accepted: false,
      code: "trip_status_inactive",
      message: `Hardware reported non-active tripStatus '${parsed.reportedTripStatus}'.`,
    });
    return;
  }

  const outcome = await processNormalizedLocationUpdate(parsed.rawInput, {
    busData: resolved.busData,
    lastDeviceTimestampMs: resolved.binding.lastAcceptedDeviceTsMs ?? null,
  });

  if (!outcome.accepted) {
    res.status(400).json(outcome);
    return;
  }

  await getDb()
    .collection("gpsDevices")
    .doc(deviceId)
    .set(
      {
        lastAcceptedDeviceTsMs: Math.round(parsed.rawInput.deviceTimestampMs),
        lastSeenAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

  res.status(200).json({
    ...outcome,
    deviceId,
    busId: resolved.binding.busId,
    schoolId: resolved.binding.schoolId,
    adapterType: adapter.adapterType,
    isMockAdapter: adapter.isMockAdapter,
  });
});

/**
 * Admin-only callable for testing hardware failover and UI synchronization using
 * devices configured with the explicit 'mock_test' adapter.
 */
export const simulateHardwareTrackerPing = onCall(async (request) => {
  const data = (request.data || {}) as {
    deviceId?: string;
    latitude?: number;
    longitude?: number;
    speed?: number;
    bearing?: number;
    accuracy?: number;
    deviceTimestampMs?: number;
  };

  if (!isValidEntityId(data.deviceId)) {
    throw new HttpsError("invalid-argument", "Valid deviceId is required.");
  }

  const resolved = await resolveVerifiedDeviceAndBus(data.deviceId.trim());
  if (!resolved.ok) {
    throw new HttpsError(
      resolved.status === 409 ? "failed-precondition" : "permission-denied",
      resolved.message
    );
  }

  await assertVerifiedAdmin(
    request.auth as { uid: string; token: Record<string, unknown> } | undefined,
    resolved.binding.schoolId
  );

  const adapter = resolveHardwareAdapter(resolved.binding.adapterType);
  if (!adapter || !adapter.isMockAdapter) {
    throw new HttpsError(
      "failed-precondition",
      "Simulation is permitted only for hardware devices configured with adapterType 'mock_test'."
    );
  }

  const nowMs = Date.now();
  const parsed = adapter.parseAndNormalize(
    {
      deviceId: resolved.binding.deviceId,
      schoolId: resolved.binding.schoolId,
      busId: resolved.binding.busId,
      latitude: data.latitude,
      longitude: data.longitude,
      speed: data.speed ?? 0,
      bearing: data.bearing ?? 0,
      accuracy: data.accuracy ?? 10,
      deviceTimestampMs: data.deviceTimestampMs ?? nowMs,
      tripStatus: "active",
    },
    {},
    resolved.binding,
    resolved.activeTripId,
    nowMs
  );

  if (!parsed.ok) {
    throw new HttpsError("invalid-argument", parsed.message);
  }

  const outcome = await processNormalizedLocationUpdate(parsed.rawInput, {
    busData: resolved.busData,
    lastDeviceTimestampMs: resolved.binding.lastAcceptedDeviceTsMs ?? null,
  });

  if (!outcome.accepted) {
    throw new HttpsError("invalid-argument", outcome.reason);
  }

  await getDb()
    .collection("gpsDevices")
    .doc(resolved.binding.deviceId)
    .set(
      {
        lastAcceptedDeviceTsMs: Math.round(parsed.rawInput.deviceTimestampMs),
        lastSeenAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

  return {
    ...outcome,
    deviceId: resolved.binding.deviceId,
    busId: resolved.binding.busId,
    adapterType: adapter.adapterType,
    isMockAdapter: true,
  };
});
