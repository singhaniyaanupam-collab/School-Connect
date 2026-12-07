const { test } = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");

const {
  GenericWebhookAdapter,
  MockHardwareTestAdapter,
  resolveHardwareAdapter,
} = require("../lib/transport/hardwareAdapter");
const { validateAndNormalizeGpsInput } = require("../lib/transport/validation");
const { evaluateFailoverDecision } = require("../lib/transport/failover");

const NOW = 1_764_000_000_000;
const RAW_SECRET = "test_device_secret_abc123";
const SECRET_HASH = crypto.createHash("sha256").update(RAW_SECRET).digest("hex");

const SAMPLE_BINDING = {
  deviceId: "tracker_01",
  schoolId: "schoolconnect_main",
  busId: "bus_1",
  adapterType: "generic_webhook",
  secretHash: SECRET_HASH,
  active: true,
  lastAcceptedDeviceTsMs: NOW - 10_000,
};

test("resolveHardwareAdapter returns generic_webhook and mock_test only and rejects unknown types", () => {
  const generic = resolveHardwareAdapter("generic_webhook");
  const mock = resolveHardwareAdapter("mock_test");
  const unknown = resolveHardwareAdapter("proprietary_unknown_proto");

  assert.ok(generic instanceof GenericWebhookAdapter);
  assert.equal(generic.isMockAdapter, false);
  assert.ok(mock instanceof MockHardwareTestAdapter);
  assert.equal(mock.isMockAdapter, true);
  assert.equal(unknown, null);
});

test("GenericWebhookAdapter verifies X-Device-Secret and rejects bad credentials", () => {
  const adapter = new GenericWebhookAdapter();
  const payloadStr = JSON.stringify({ deviceId: "tracker_01" });

  const valid = adapter.verifyAuth({
    headers: { "x-device-secret": RAW_SECRET },
    rawBody: payloadStr,
    binding: SAMPLE_BINDING,
    nowMs: NOW,
  });
  assert.equal(valid.ok, true);
  assert.equal(valid.method, "device_secret");

  const wrong = adapter.verifyAuth({
    headers: { "x-device-secret": "wrong_secret" },
    rawBody: payloadStr,
    binding: SAMPLE_BINDING,
    nowMs: NOW,
  });
  assert.equal(wrong.ok, false);
  assert.equal(wrong.code, "invalid_device_secret");

  const missing = adapter.verifyAuth({
    headers: {},
    rawBody: payloadStr,
    binding: SAMPLE_BINDING,
    nowMs: NOW,
  });
  assert.equal(missing.ok, false);
  assert.equal(missing.code, "missing_credentials");
});

test("GenericWebhookAdapter verifies HMAC-SHA256 webhook signature and rejects replay/tampering", () => {
  const adapter = new GenericWebhookAdapter();
  const webhookSecret = "provider_hmac_secret_xyz";
  const rawBody = JSON.stringify({ deviceId: "tracker_01", lat: 28.6139, lng: 77.209 });
  const ts = String(NOW - 5_000);
  const sig = crypto
    .createHmac("sha256", webhookSecret)
    .update(`${ts}.${rawBody}`)
    .digest("hex");

  const ok = adapter.verifyAuth({
    headers: {
      "x-tracker-timestamp": ts,
      "x-tracker-signature": `sha256=${sig}`,
    },
    rawBody,
    binding: SAMPLE_BINDING,
    webhookSecret,
    nowMs: NOW,
  });
  assert.equal(ok.ok, true);
  assert.equal(ok.method, "hmac_signature");

  const tampered = adapter.verifyAuth({
    headers: {
      "x-tracker-timestamp": ts,
      "x-tracker-signature": `sha256=${sig}`,
    },
    rawBody: rawBody.replace("28.6139", "28.9999"),
    binding: SAMPLE_BINDING,
    webhookSecret,
    nowMs: NOW,
  });
  assert.equal(tampered.ok, false);
  assert.equal(tampered.code, "invalid_webhook_signature");

  const expired = adapter.verifyAuth({
    headers: {
      "x-tracker-timestamp": String(NOW - 10 * 60_000),
      "x-tracker-signature": `sha256=${sig}`,
    },
    rawBody,
    binding: SAMPLE_BINDING,
    webhookSecret,
    nowMs: NOW,
  });
  assert.equal(expired.ok, false);
  assert.equal(expired.code, "invalid_signature_timestamp");
});

test("GenericWebhookAdapter enforces school/bus binding and normalizes into canonical Driver format", () => {
  const adapter = new GenericWebhookAdapter();

  const crossSchool = adapter.parseAndNormalize(
    {
      deviceId: "tracker_01",
      schoolId: "other_school",
      lat: 28.6139,
      lng: 77.209,
      timestamp: Math.floor((NOW - 1000) / 1000),
    },
    {},
    SAMPLE_BINDING,
    "trip_99",
    NOW
  );
  assert.equal(crossSchool.ok, false);
  assert.equal(crossSchool.code, "school_mismatch");

  const parsed = adapter.parseAndNormalize(
    {
      deviceId: "tracker_01",
      lat: 28.61394,
      lon: 77.20902,
      speedMps: 11.2,
      heading: 270,
      hdopMeters: 9,
      timestamp: Math.floor((NOW - 1000) / 1000),
      tripStatus: "active",
    },
    {},
    SAMPLE_BINDING,
    "trip_99",
    NOW
  );
  assert.equal(parsed.ok, true);
  assert.equal(parsed.rawInput.source, "hardware_tracker");
  assert.equal(parsed.rawInput.schoolId, "schoolconnect_main");
  assert.equal(parsed.rawInput.busId, "bus_1");
  assert.equal(parsed.rawInput.tripId, "trip_99");

  const validated = validateAndNormalizeGpsInput(parsed.rawInput, NOW, {
    lastDeviceTimestampMs: SAMPLE_BINDING.lastAcceptedDeviceTsMs,
  });
  assert.equal(validated.ok, true);

  const failoverRes = evaluateFailoverDecision({
    incoming: validated.normalized,
    deviceTimestampMs: validated.deviceTimestampMs,
    policy: {
      mode: "HARDWARE_ONLY",
      primarySource: "hardware_tracker",
      freshnessThresholdSec: 45,
      maxAccuracyMeters: 150,
    },
    existingLive: null,
    existingDiagnostics: null,
    nowMs: NOW,
  });
  assert.equal(failoverRes.acceptedForLive, true);
  assert.equal(failoverRes.nextLiveLocation.source, "hardware_tracker");
  assert.equal(failoverRes.nextLiveLocation.tripId, "trip_99");
});

test("MockHardwareTestAdapter shares canonical parsing while flagging isMockAdapter = true", () => {
  const mock = new MockHardwareTestAdapter();
  assert.equal(mock.isMockAdapter, true);
  const res = mock.parseAndNormalize(
    {
      deviceId: "tracker_mock_1",
      latitude: 28.621,
      longitude: 77.215,
      deviceTimestampMs: NOW - 500,
    },
    {},
    { ...SAMPLE_BINDING, deviceId: "tracker_mock_1", adapterType: "mock_test" },
    "trip_100",
    NOW
  );
  assert.equal(res.ok, true);
  assert.equal(res.rawInput.source, "hardware_tracker");
});
