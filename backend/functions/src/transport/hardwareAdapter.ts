import * as crypto from "crypto";
import { RawGpsInput } from "./types";
import { isValidEntityId } from "./validation";

export interface HardwareDeviceBinding {
  deviceId: string;
  schoolId: string;
  busId: string;
  adapterType: string;
  secretHash: string;
  active: boolean;
  lastAcceptedDeviceTsMs?: number;
}

export interface HardwareAuthContext {
  headers: Record<string, string | undefined>;
  rawBody: string;
  binding: HardwareDeviceBinding;
  webhookSecret?: string;
  nowMs?: number;
}

export type AuthVerificationResult =
  | { ok: true; method: "device_secret" | "hmac_signature" }
  | { ok: false; code: string; message: string };

export type AdapterParseResult =
  | { ok: true; rawInput: RawGpsInput; reportedTripStatus?: string }
  | { ok: false; code: string; message: string };

/**
 * Provider-independent GPS hardware tracker adapter contract.
 * Real vendor integrations (HTTP push or polling bridges) implement this interface
 * without changing validation, failover, or Realtime Database schemas.
 */
export interface HardwareTrackerAdapter {
  readonly adapterType: string;
  readonly isMockAdapter: boolean;

  verifyAuth(ctx: HardwareAuthContext): AuthVerificationResult;

  parseAndNormalize(
    payload: unknown,
    headers: Record<string, string | undefined>,
    binding: HardwareDeviceBinding,
    activeTripId: string,
    nowMs: number
  ): AdapterParseResult;
}

function sha256Hex(value: string): string {
  return crypto.createHash("sha256").update(value, "utf8").digest("hex");
}

function safeHexEqual(aHex: string, bHex: string): boolean {
  if (!aHex || !bHex || aHex.length !== bHex.length) return false;
  if (!/^[a-f0-9]+$/i.test(aHex) || !/^[a-f0-9]+$/i.test(bHex)) return false;
  const aBuf = Buffer.from(aHex.toLowerCase(), "hex");
  const bBuf = Buffer.from(bHex.toLowerCase(), "hex");
  if (aBuf.length !== bBuf.length) return false;
  return crypto.timingSafeEqual(aBuf, bBuf);
}

function getHeaderCaseInsensitive(
  headers: Record<string, string | undefined>,
  targetName: string
): string {
  const lower = targetName.toLowerCase();
  for (const [k, v] of Object.entries(headers)) {
    if (k.toLowerCase() === lower && typeof v === "string") {
      return v.trim();
    }
  }
  return "";
}

function verifyDeviceCredentialOrHmac(ctx: HardwareAuthContext): AuthVerificationResult {
  const nowMs = ctx.nowMs ?? Date.now();

  // 1. Per-device secret header (X-Device-Secret or Authorization: Bearer <secret>)
  let providedSecret = getHeaderCaseInsensitive(ctx.headers, "x-device-secret");
  if (!providedSecret) {
    const authHeader = getHeaderCaseInsensitive(ctx.headers, "authorization");
    if (authHeader.toLowerCase().startsWith("bearer ")) {
      providedSecret = authHeader.slice(7).trim();
    }
  }
  if (providedSecret) {
    if (!ctx.binding.secretHash) {
      return {
        ok: false,
        code: "device_secret_not_configured",
        message: "Hardware device has no configured credential hash.",
      };
    }
    const providedHash = sha256Hex(providedSecret);
    if (safeHexEqual(providedHash, ctx.binding.secretHash)) {
      return { ok: true, method: "device_secret" };
    }
    return {
      ok: false,
      code: "invalid_device_secret",
      message: "Hardware device secret verification failed.",
    };
  }

  // 2. Provider HMAC-SHA256 webhook signature (X-Tracker-Signature + X-Tracker-Timestamp)
  const signatureHeader = getHeaderCaseInsensitive(ctx.headers, "x-tracker-signature");
  const timestampHeader = getHeaderCaseInsensitive(ctx.headers, "x-tracker-timestamp");
  if (signatureHeader) {
    const webhookSecret = (ctx.webhookSecret || "").trim();
    if (!webhookSecret) {
      return {
        ok: false,
        code: "webhook_secret_missing",
        message: "Server HMAC webhook secret is not configured.",
      };
    }
    const tsMs = Number(timestampHeader);
    if (!Number.isFinite(tsMs) || Math.abs(nowMs - tsMs) > 5 * 60_000) {
      return {
        ok: false,
        code: "invalid_signature_timestamp",
        message: "Webhook signature timestamp is missing or outside the 5-minute replay window.",
      };
    }
    const normalizedSig = signatureHeader.toLowerCase().startsWith("sha256=")
      ? signatureHeader.slice(7).trim()
      : signatureHeader.trim();
    const expectedHmac = crypto
      .createHmac("sha256", webhookSecret)
      .update(`${timestampHeader}.${ctx.rawBody}`)
      .digest("hex");
    if (safeHexEqual(normalizedSig, expectedHmac)) {
      return { ok: true, method: "hmac_signature" };
    }
    return {
      ok: false,
      code: "invalid_webhook_signature",
      message: "Webhook HMAC signature verification failed.",
    };
  }

  return {
    ok: false,
    code: "missing_credentials",
    message: "Provide X-Device-Secret (or Bearer token) or signed X-Tracker-Signature headers.",
  };
}

function parseTimestampMs(raw: Record<string, unknown>, nowMs: number): number | null {
  if (typeof raw.deviceTimestampMs === "number" && Number.isFinite(raw.deviceTimestampMs)) {
    return raw.deviceTimestampMs;
  }
  if (typeof raw.timestampMs === "number" && Number.isFinite(raw.timestampMs)) {
    return raw.timestampMs;
  }
  if (typeof raw.timestamp === "number" && Number.isFinite(raw.timestamp)) {
    // Support Unix seconds (10 digits) or milliseconds (13 digits)
    return raw.timestamp < 10_000_000_000 ? raw.timestamp * 1000 : raw.timestamp;
  }
  if (typeof raw.timestamp === "string" && raw.timestamp.trim()) {
    const parsed = Date.parse(raw.timestamp.trim());
    if (Number.isFinite(parsed)) return parsed;
  }
  // Never synthesize current time when payload claims a bad timestamp; require explicit timestamp
  if (raw.timestamp === undefined && raw.timestampMs === undefined && raw.deviceTimestampMs === undefined) {
    return null;
  }
  return nowMs > 0 ? NaN : null;
}

function parseOptionalNumber(value: unknown, fallback = 0): number {
  if (value === undefined || value === null || value === "") return fallback;
  const num = Number(value);
  return Number.isFinite(num) ? num : NaN;
}

/**
 * Documented provider-independent JSON webhook adapter.
 * Intended for HTTP webhooks/bridges that normalize a fleet provider's feed
 * into canonical JSON fields without hardcoding a manufacturer binary protocol.
 */
export class GenericWebhookAdapter implements HardwareTrackerAdapter {
  readonly adapterType = "generic_webhook";
  readonly isMockAdapter = false;

  verifyAuth(ctx: HardwareAuthContext): AuthVerificationResult {
    return verifyDeviceCredentialOrHmac(ctx);
  }

  parseAndNormalize(
    payload: unknown,
    _headers: Record<string, string | undefined>,
    binding: HardwareDeviceBinding,
    activeTripId: string,
    nowMs: number
  ): AdapterParseResult {
    if (!payload || typeof payload !== "object" || Array.isArray(payload)) {
      return { ok: false, code: "invalid_payload", message: "JSON object payload is required." };
    }
    const body = payload as Record<string, unknown>;

    const payloadDeviceId = typeof body.deviceId === "string" ? body.deviceId.trim() : "";
    if (!isValidEntityId(payloadDeviceId) || payloadDeviceId !== binding.deviceId) {
      return {
        ok: false,
        code: "device_mismatch",
        message: "Payload deviceId must match the authenticated hardware device binding.",
      };
    }

    if (typeof body.schoolId === "string" && body.schoolId.trim() && body.schoolId.trim() !== binding.schoolId) {
      return {
        ok: false,
        code: "school_mismatch",
        message: "Payload schoolId does not match the device's authorized school.",
      };
    }

    if (typeof body.busId === "string" && body.busId.trim() && body.busId.trim() !== binding.busId) {
      return {
        ok: false,
        code: "bus_mismatch",
        message: "Payload busId does not match the device's authorized bus.",
      };
    }

    const latRaw = body.latitude ?? body.lat;
    const lngRaw = body.longitude ?? body.lng ?? body.lon;
    const latitude = typeof latRaw === "number" ? latRaw : Number(latRaw);
    const longitude = typeof lngRaw === "number" ? lngRaw : Number(lngRaw);
    const accuracy = parseOptionalNumber(body.accuracy ?? body.hdopMeters, 15);
    const speed = parseOptionalNumber(body.speedMps ?? body.speed, 0);
    const bearing = parseOptionalNumber(body.bearing ?? body.heading ?? body.course, 0);
    const deviceTimestampMs = parseTimestampMs(body, nowMs);

    if (deviceTimestampMs === null || !Number.isFinite(deviceTimestampMs)) {
      return {
        ok: false,
        code: "missing_timestamp",
        message: "Valid deviceTimestampMs, timestampMs, or ISO/epoch timestamp is required.",
      };
    }

    const reportedTripStatus = typeof body.tripStatus === "string"
      ? body.tripStatus.trim().toLowerCase()
      : undefined;

    return {
      ok: true,
      reportedTripStatus,
      rawInput: {
        schoolId: binding.schoolId,
        busId: binding.busId,
        tripId: activeTripId,
        tripStatus: "active",
        latitude,
        longitude,
        speed,
        bearing,
        accuracy,
        deviceTimestampMs,
        source: "hardware_tracker",
      },
    };
  }
}

/**
 * Explicitly marked Mock Test Adapter for development/QA verification when
 * physical GPS vendor credentials or hardware devices are unavailable.
 */
export class MockHardwareTestAdapter implements HardwareTrackerAdapter {
  readonly adapterType = "mock_test";
  readonly isMockAdapter = true;

  private readonly delegate = new GenericWebhookAdapter();

  verifyAuth(ctx: HardwareAuthContext): AuthVerificationResult {
    return this.delegate.verifyAuth(ctx);
  }

  parseAndNormalize(
    payload: unknown,
    headers: Record<string, string | undefined>,
    binding: HardwareDeviceBinding,
    activeTripId: string,
    nowMs: number
  ): AdapterParseResult {
    return this.delegate.parseAndNormalize(payload, headers, binding, activeTripId, nowMs);
  }
}

const ADAPTER_REGISTRY: Record<string, HardwareTrackerAdapter> = {
  generic_webhook: new GenericWebhookAdapter(),
  mock_test: new MockHardwareTestAdapter(),
};

export function resolveHardwareAdapter(adapterType: string): HardwareTrackerAdapter | null {
  const key = (adapterType || "").trim().toLowerCase();
  return ADAPTER_REGISTRY[key] || null;
}

export function getSupportedAdapterTypes(): string[] {
  return Object.keys(ADAPTER_REGISTRY);
}
