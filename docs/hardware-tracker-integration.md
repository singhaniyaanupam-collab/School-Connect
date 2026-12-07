# Dedicated Hardware GPS Tracker Integration

This repository implements a **provider-independent Hardware GPS Adapter Layer** in `backend/functions/src/transport/hardwareAdapter.ts` and an authenticated HTTPS ingestion endpoint (`ingestHardwareLocation`) in `backend/functions/src/transport/hardwareWebhook.ts`.

## Current Scope & Honesty Note

- **Implemented**:
  - `HardwareTrackerAdapter` TypeScript interface (`verifyAuth`, `parseAndNormalize`).
  - `GenericWebhookAdapter` (`adapterType: "generic_webhook"`) for normalized JSON webhook pushes from any vendor gateway or fleet bridge.
  - `MockHardwareTestAdapter` (`adapterType: "mock_test"`) plus Admin-only `simulateHardwareTrackerPing` callable for development/QA verification when no physical hardware unit is connected.
  - Strict 1-to-1 `gpsDevices/{deviceId}` -> `buses/{busId}` -> `schoolId` binding check, active-trip verification, monotonic timestamp anti-replay check (`lastAcceptedDeviceTsMs`), kinematic jump checks, and dual-source failover integration.
- **Not Assumed / Pending Real Vendor Selection**:
  - No manufacturer-specific binary TCP/UDP packet decoder (such as Teltonika, Concox, Queclink, or GT06) has been invented or assumed. If your physical trackers push raw TCP/binary frames instead of HTTPS webhooks, deploy a lightweight vendor gateway/bridge that translates vendor frames into the HTTPS JSON contract below, or implement a new `HardwareTrackerAdapter` subclass for that vendor's documented webhook payload.

## Authentication Options

Every `POST` request to `ingestHardwareLocation` must pass one of:

1. **Per-Device Credential (Recommended for individual trackers / bridges)**
   - Register the device via Admin Dashboard / `registerGpsDevice` callable to receive its generated secret once (only its SHA-256 `secretHash` is stored in Firestore).
   - Send header:
     - `X-Device-Secret: <generated_device_secret>` (or `Authorization: Bearer <generated_device_secret>`)

2. **Provider HMAC-SHA256 Webhook Signature (For fleet provider webhooks)**
   - Configure `HARDWARE_WEBHOOK_SECRET` in Cloud Functions environment/secrets.
   - Send headers:
     - `X-Tracker-Timestamp: <unix_epoch_ms>` (must be within ±5 minutes of server time)
     - `X-Tracker-Signature: sha256=<hex_hmac_of("${timestamp}.${rawBody}")>`

## Normalized JSON Payload (`generic_webhook`)

```json
{
  "deviceId": "tracker_bus_01",
  "schoolId": "schoolconnect_main",
  "busId": "bus_1",
  "latitude": 28.613939,
  "longitude": 77.209021,
  "speed": 9.5,
  "bearing": 180.0,
  "accuracy": 10.0,
  "deviceTimestampMs": 1764000000000,
  "tripStatus": "active"
}
```

### Accepted Alias Fields
- `lat` / `latitude`, `lng` / `lon` / `longitude`
- `speedMps` / `speed`
- `heading` / `course` / `bearing`
- `hdopMeters` / `accuracy`
- `timestampMs` / `timestamp` (Unix seconds, Unix ms, or ISO-8601 string)

## Rejection Rules
- Missing or invalid credentials / HMAC signature -> `401 Unauthorized`
- Unregistered, inactive, or cross-school / wrong-bus device -> `403 Forbidden`
- No active authorized trip (`activeTripStatus !== "active"`) -> `409 Conflict`
- Out-of-bounds, null-island `(0,0)`, poor accuracy (`> 150m`), stale (`> 15m`), future (`> 60s`), non-monotonic/replayed `deviceTimestampMs`, or implausible teleport jump (`> 48 m/s`) -> `400 Bad Request`
