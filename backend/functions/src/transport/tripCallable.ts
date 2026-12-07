import * as crypto from "crypto";
import { FieldValue } from "firebase-admin/firestore";
import { ServerValue } from "firebase-admin/database";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import {
  BOOTSTRAP_ADMIN_EMAIL,
  DEFAULT_SCHOOL_ID,
  getAdminAuth,
  getDb,
  getRtdb,
} from "../firebase";
import { processNormalizedLocationUpdate } from "./failover";
import { GpsSource, GpsSourceMode } from "./types";
import { isValidEntityId } from "./validation";

interface AuthContext {
  uid: string;
  token: Record<string, unknown>;
}

function getEmailLower(auth: AuthContext): string {
  const email = typeof auth.token.email === "string" ? auth.token.email.trim().toLowerCase() : "";
  const verified = auth.token.email_verified === true;
  if (!email || !verified) {
    throw new HttpsError("permission-denied", "Verified Google email is required.");
  }
  return email;
}

export async function assertVerifiedAdmin(
  auth: AuthContext | undefined,
  schoolId: string
): Promise<{ uid: string; email: string; isSuperAdmin: boolean }> {
  if (!auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const email = getEmailLower(auth);
  if (email === BOOTSTRAP_ADMIN_EMAIL) {
    return { uid: auth.uid, email, isSuperAdmin: true };
  }
  const db = getDb();
  const adminSnap = await db.collection("admins").doc(auth.uid).get();
  if (!adminSnap.exists) {
    throw new HttpsError("permission-denied", "School Administrator authorization required.");
  }
  const data = adminSnap.data() || {};
  const adminSchoolId = typeof data.schoolId === "string" ? data.schoolId.trim() : "";
  const isSuper = !adminSchoolId || adminSchoolId === "*";
  if (!isSuper && adminSchoolId !== schoolId) {
    throw new HttpsError(
      "permission-denied",
      "Cross-school administrative access is prohibited."
    );
  }
  return { uid: auth.uid, email, isSuperAdmin: isSuper };
}

export async function assertAuthorizedDriverForBus(
  auth: AuthContext | undefined,
  busId: string
): Promise<{
  uid: string;
  email: string;
  driverName: string;
  schoolId: string;
  busData: Record<string, unknown>;
}> {
  if (!auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  if (!isValidEntityId(busId)) {
    throw new HttpsError("invalid-argument", "Valid busId is required.");
  }
  const email = getEmailLower(auth);
  const db = getDb();

  const [inviteSnap, busSnap] = await Promise.all([
    db.collection("driverInvites").doc(email).get(),
    db.collection("buses").doc(busId).get(),
  ]);

  if (!inviteSnap.exists || inviteSnap.data()?.active !== true) {
    throw new HttpsError(
      "permission-denied",
      "Driver account is not active or has been revoked."
    );
  }
  if (!busSnap.exists) {
    throw new HttpsError("not-found", "Assigned bus record not found.");
  }

  const invite = inviteSnap.data()!;
  const bus = busSnap.data()!;
  const schoolId = typeof bus.schoolId === "string" && bus.schoolId ? bus.schoolId : DEFAULT_SCHOOL_ID;
  const inviteSchoolId =
    typeof invite.schoolId === "string" && invite.schoolId ? invite.schoolId : DEFAULT_SCHOOL_ID;

  if (inviteSchoolId !== schoolId) {
    throw new HttpsError(
      "permission-denied",
      "Cross-school driver assignment is prohibited."
    );
  }

  const assignedBusId = typeof invite.assignedBusId === "string" ? invite.assignedBusId.trim() : "";
  const busAssignedEmail =
    typeof bus.assignedDriverEmail === "string"
      ? bus.assignedDriverEmail.trim().toLowerCase()
      : "";
  const busAssignedUid = typeof bus.assignedDriverUid === "string" ? bus.assignedDriverUid.trim() : "";

  const matchesInvite = !assignedBusId || assignedBusId === busId;
  const matchesBusDriver = busAssignedEmail === email || busAssignedUid === auth.uid;

  if (!matchesInvite || !matchesBusDriver) {
    throw new HttpsError(
      "permission-denied",
      "You are not assigned to operate this school bus."
    );
  }

  return {
    uid: auth.uid,
    email,
    driverName: String(invite.name || bus.driverName || email),
    schoolId,
    busData: bus,
  };
}

async function resolveAuthorizedParentUidsForBus(
  schoolId: string,
  busId: string,
  routeId?: string
): Promise<string[]> {
  const db = getDb();
  const uidSet = new Set<string>();

  const routeSnap = routeId
    ? await db.collection("transportRoutes").doc(routeId).get()
    : null;
  const routeIds = new Set<string>();
  if (routeSnap?.exists && routeSnap.data()?.busId === busId) {
    routeIds.add(routeSnap.id);
  } else {
    const routesForBus = await db
      .collection("transportRoutes")
      .where("schoolId", "==", schoolId)
      .where("busId", "==", busId)
      .get();
    routesForBus.forEach((doc) => routeIds.add(doc.id));
  }

  const byBus = await db
    .collection("students")
    .where("assignedBusId", "==", busId)
    .get();
  byBus.forEach((doc) => {
    const data = doc.data();
    if (data.active !== false && Array.isArray(data.parentUids)) {
      data.parentUids.forEach((u: unknown) => {
        if (typeof u === "string" && u) uidSet.add(u);
      });
    }
  });

  for (const rId of routeIds) {
    const byRoute = await db
      .collection("students")
      .where("busRouteId", "==", rId)
      .get();
    byRoute.forEach((doc) => {
      const data = doc.data();
      if (data.active !== false && Array.isArray(data.parentUids)) {
        data.parentUids.forEach((u: unknown) => {
          if (typeof u === "string" && u) uidSet.add(u);
        });
      }
    });
  }

  return Array.from(uidSet);
}

export const startBusTrip = onCall(async (request) => {
  const { busId, routeId } = (request.data || {}) as {
    busId?: string;
    routeId?: string;
  };
  if (!busId) {
    throw new HttpsError("invalid-argument", "busId is required.");
  }
  const driver = await assertAuthorizedDriverForBus(request.auth as AuthContext | undefined, busId);
  const db = getDb();
  const rtdb = getRtdb();

  let resolvedRouteId = typeof routeId === "string" ? routeId.trim() : "";
  let resolvedRouteName = "";
  if (resolvedRouteId) {
    const rSnap = await db.collection("transportRoutes").doc(resolvedRouteId).get();
    if (!rSnap.exists || rSnap.data()?.busId !== busId || rSnap.data()?.schoolId !== driver.schoolId) {
      throw new HttpsError("permission-denied", "Route does not belong to this bus or school.");
    }
    resolvedRouteName = String(rSnap.data()?.routeName || "");
  } else {
    const routes = await db
      .collection("transportRoutes")
      .where("schoolId", "==", driver.schoolId)
      .where("busId", "==", busId)
      .limit(1)
      .get();
    if (!routes.empty) {
      resolvedRouteId = routes.docs[0].id;
      resolvedRouteName = String(routes.docs[0].data().routeName || "");
    }
  }

  const existingTripId = String(driver.busData.activeTripId || "").trim();
  if (existingTripId && driver.busData.activeTripStatus === "active") {
    const existingTripSnap = await db.collection("busTrips").doc(existingTripId).get();
    if (existingTripSnap.exists && existingTripSnap.data()?.status === "active") {
      if (existingTripSnap.data()?.driverUid === driver.uid) {
        return {
          tripId: existingTripId,
          schoolId: driver.schoolId,
          busId,
          routeId: existingTripSnap.data()?.routeId || resolvedRouteId,
          routeName: existingTripSnap.data()?.routeName || resolvedRouteName,
          status: "active",
        };
      }
      throw new HttpsError(
        "failed-precondition",
        "Another driver already has an active trip on this bus."
      );
    }
  }

  const tripRef = db.collection("busTrips").doc();
  const tripId = tripRef.id;
  const authorizedParentUids = await resolveAuthorizedParentUidsForBus(
    driver.schoolId,
    busId,
    resolvedRouteId
  );

  await Promise.all([
    tripRef.set({
      schoolId: driver.schoolId,
      busId,
      busNumber: String(driver.busData.busNumber || ""),
      routeId: resolvedRouteId,
      routeName: resolvedRouteName,
      driverUid: driver.uid,
      driverEmail: driver.email,
      driverName: driver.driverName,
      status: "active",
      activeSource: String(driver.busData.activeGpsSource || "driver_phone"),
      authorizedParentUids,
      startedAt: FieldValue.serverTimestamp(),
      lastUpdatedAt: FieldValue.serverTimestamp(),
    }),
    db.collection("buses").doc(busId).set(
      {
        assignedDriverUid: driver.uid,
        activeTripId: tripId,
        activeTripStatus: "active",
        authorizedParentUids,
        gpsActive: true,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    ),
    rtdb.ref(`schools/${driver.schoolId}/liveBuses/${busId}`).update({
      tripId,
      tripStatus: "active",
      updatedAt: ServerValue.TIMESTAMP,
    }),
  ]);

  return {
    tripId,
    schoolId: driver.schoolId,
    busId,
    routeId: resolvedRouteId,
    routeName: resolvedRouteName,
    status: "active",
  };
});

export const endBusTrip = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const { tripId } = (request.data || {}) as { tripId?: string };
  if (!isValidEntityId(tripId)) {
    throw new HttpsError("invalid-argument", "Valid tripId is required.");
  }

  const db = getDb();
  const rtdb = getRtdb();
  const tripSnap = await db.collection("busTrips").doc(tripId).get();
  if (!tripSnap.exists) {
    throw new HttpsError("not-found", "Trip not found.");
  }
  const trip = tripSnap.data()!;
  const schoolId = String(trip.schoolId || DEFAULT_SCHOOL_ID);
  const busId = String(trip.busId || "");

  const isTripDriver = trip.driverUid === request.auth.uid;
  if (!isTripDriver) {
    await assertVerifiedAdmin(request.auth as AuthContext, schoolId);
  } else {
    await assertAuthorizedDriverForBus(request.auth as AuthContext, busId);
  }

  if (trip.status !== "active") {
    return { tripId, status: trip.status };
  }

  await Promise.all([
    db.collection("busTrips").doc(tripId).set(
      {
        status: "ended",
        endedAt: FieldValue.serverTimestamp(),
        endedByUid: request.auth.uid,
        lastUpdatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    ),
    db.collection("buses").doc(busId).set(
      {
        activeTripId: "",
        activeTripStatus: "ended",
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    ),
    rtdb.ref(`schools/${schoolId}/liveBuses/${busId}`).update({
      tripId,
      tripStatus: "ended",
      updatedAt: ServerValue.TIMESTAMP,
    }),
  ]);

  return { tripId, busId, schoolId, status: "ended" };
});

export const adminForceEndTrip = onCall(async (request) => {
  const { busId, tripId, schoolId, reason } = (request.data || {}) as {
    busId?: string;
    tripId?: string;
    schoolId?: string;
    reason?: string;
  };
  if (!isValidEntityId(busId)) {
    throw new HttpsError("invalid-argument", "Valid busId is required.");
  }

  const db = getDb();
  const rtdb = getRtdb();
  const busSnap = await db.collection("buses").doc(busId).get();
  if (!busSnap.exists) {
    throw new HttpsError("not-found", "Bus not found.");
  }
  const bus = busSnap.data()!;
  const resolvedSchoolId = String(bus.schoolId || schoolId || DEFAULT_SCHOOL_ID);
  const adminUser = await assertVerifiedAdmin(request.auth as AuthContext | undefined, resolvedSchoolId);

  const targetTripId = String(tripId || bus.activeTripId || "").trim();
  const writes: Promise<unknown>[] = [
    db.collection("buses").doc(busId).set(
      {
        activeTripId: "",
        activeTripStatus: "force_ended",
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    ),
    rtdb.ref(`schools/${resolvedSchoolId}/liveBuses/${busId}`).update({
      tripStatus: "force_ended",
      updatedAt: ServerValue.TIMESTAMP,
    }),
    db.collection("auditLogs").add({
      actorUid: adminUser.uid,
      actorEmail: adminUser.email,
      actorRole: "admin",
      action: "BUS_TRIP_FORCE_ENDED",
      targetCollection: "buses",
      targetDocId: busId,
      summary: `Force-ended trip ${targetTripId || "N/A"}: ${String(reason || "Admin action").slice(0, 120)}`,
      createdAt: FieldValue.serverTimestamp(),
    }),
  ];

  if (targetTripId) {
    writes.push(
      db.collection("busTrips").doc(targetTripId).set(
        {
          status: "force_ended",
          endedAt: FieldValue.serverTimestamp(),
          endedByUid: adminUser.uid,
          lastUpdatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      )
    );
  }

  await Promise.all(writes);
  return { busId, tripId: targetTripId, status: "force_ended" };
});

export const ingestDriverLocation = onCall(async (request) => {
  const data = (request.data || {}) as {
    busId?: string;
    tripId?: string;
    latitude?: number;
    longitude?: number;
    speed?: number;
    bearing?: number;
    accuracy?: number;
    deviceTimestampMs?: number;
  };

  if (!isValidEntityId(data.busId) || !isValidEntityId(data.tripId)) {
    throw new HttpsError("invalid-argument", "Valid busId and tripId are required.");
  }

  const driver = await assertAuthorizedDriverForBus(
    request.auth as AuthContext | undefined,
    data.busId
  );

  const db = getDb();
  const tripSnap = await db.collection("busTrips").doc(data.tripId).get();
  if (!tripSnap.exists) {
    throw new HttpsError("not-found", "Active trip record does not exist.");
  }
  const trip = tripSnap.data()!;
  if (
    trip.status !== "active" ||
    trip.driverUid !== driver.uid ||
    trip.busId !== data.busId ||
    trip.schoolId !== driver.schoolId
  ) {
    throw new HttpsError(
      "permission-denied",
      "Trip is inactive or does not belong to this authorized driver."
    );
  }

  const outcome = await processNormalizedLocationUpdate(
    {
      schoolId: driver.schoolId,
      busId: data.busId,
      tripId: data.tripId,
      tripStatus: "active",
      latitude: Number(data.latitude),
      longitude: Number(data.longitude),
      speed: data.speed !== undefined ? Number(data.speed) : 0,
      bearing: data.bearing !== undefined ? Number(data.bearing) : 0,
      accuracy: Number(data.accuracy),
      deviceTimestampMs: Number(data.deviceTimestampMs),
      source: "driver_phone",
    },
    { busData: driver.busData }
  );

  if (!outcome.accepted) {
    throw new HttpsError("invalid-argument", outcome.reason);
  }

  return outcome;
});

export const registerGpsDevice = onCall(async (request) => {
  const data = (request.data || {}) as {
    deviceId?: string;
    busId?: string;
    schoolId?: string;
    label?: string;
    adapterType?: string;
    active?: boolean;
    rotateSecret?: boolean;
  };

  if (!isValidEntityId(data.deviceId) || !isValidEntityId(data.busId)) {
    throw new HttpsError("invalid-argument", "Valid deviceId and busId are required.");
  }

  const db = getDb();
  const busSnap = await db.collection("buses").doc(data.busId).get();
  if (!busSnap.exists) {
    throw new HttpsError("not-found", "Target bus does not exist.");
  }
  const schoolId = String(busSnap.data()?.schoolId || data.schoolId || DEFAULT_SCHOOL_ID);
  const adminUser = await assertVerifiedAdmin(request.auth as AuthContext | undefined, schoolId);

  const deviceId = data.deviceId.trim();
  const deviceRef = db.collection("gpsDevices").doc(deviceId);
  const existingSnap = await deviceRef.get();

  let plainSecret: string | null = null;
  let secretHash = existingSnap.exists ? String(existingSnap.data()?.secretHash || "") : "";
  let secretLast4 = existingSnap.exists ? String(existingSnap.data()?.secretLast4 || "") : "";

  if (!existingSnap.exists || data.rotateSecret === true || !secretHash) {
    plainSecret = crypto.randomBytes(24).toString("hex");
    secretHash = crypto.createHash("sha256").update(plainSecret).digest("hex");
    secretLast4 = plainSecret.slice(-4);
  }

  // Ensure no other bus claims the same deviceId or vice versa
  const existingForBus = await db
    .collection("gpsDevices")
    .where("schoolId", "==", schoolId)
    .where("busId", "==", data.busId)
    .get();
  const deactivateOps = existingForBus.docs
    .filter((doc) => doc.id !== deviceId && doc.data().active === true)
    .map((doc) =>
      doc.ref.set(
        { active: false, updatedAt: FieldValue.serverTimestamp() },
        { merge: true }
      )
    );

  await Promise.all([
    ...deactivateOps,
    deviceRef.set(
      {
        deviceId,
        schoolId,
        busId: data.busId,
        label: String(data.label || `Tracker ${deviceId}`).slice(0, 80),
        adapterType: String(data.adapterType || "generic_webhook").slice(0, 40),
        secretHash,
        secretLast4,
        active: data.active !== false,
        updatedAt: FieldValue.serverTimestamp(),
        ...(existingSnap.exists ? {} : { createdAt: FieldValue.serverTimestamp(), lastAcceptedDeviceTsMs: 0 }),
      },
      { merge: true }
    ),
    db.collection("buses").doc(data.busId).set(
      {
        gpsDeviceId: deviceId,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    ),
    db.collection("auditLogs").add({
      actorUid: adminUser.uid,
      actorEmail: adminUser.email,
      actorRole: "admin",
      action: "GPS_DEVICE_REGISTERED",
      targetCollection: "gpsDevices",
      targetDocId: deviceId,
      summary: `Bound hardware tracker ${deviceId} to bus ${data.busId}`,
      createdAt: FieldValue.serverTimestamp(),
    }),
  ]);

  return {
    deviceId,
    busId: data.busId,
    schoolId,
    secretLast4,
    generatedSecret: plainSecret, // Returned once only when created/rotated
  };
});

export const updateBusGpsConfig = onCall(async (request) => {
  const data = (request.data || {}) as {
    busId?: string;
    gpsSourceMode?: GpsSourceMode;
    primaryGpsSource?: GpsSource;
    freshnessThresholdSec?: number;
  };

  if (!isValidEntityId(data.busId)) {
    throw new HttpsError("invalid-argument", "Valid busId is required.");
  }
  const db = getDb();
  const busSnap = await db.collection("buses").doc(data.busId).get();
  if (!busSnap.exists) {
    throw new HttpsError("not-found", "Bus not found.");
  }
  const schoolId = String(busSnap.data()?.schoolId || DEFAULT_SCHOOL_ID);
  await assertVerifiedAdmin(request.auth as AuthContext | undefined, schoolId);

  const mode: GpsSourceMode =
    data.gpsSourceMode === "DRIVER_ONLY" ||
    data.gpsSourceMode === "HARDWARE_ONLY" ||
    data.gpsSourceMode === "BOTH"
      ? data.gpsSourceMode
      : "BOTH";
  const primary: GpsSource =
    data.primaryGpsSource === "hardware_tracker" ? "hardware_tracker" : "driver_phone";
  const threshold = Math.max(
    10,
    Math.min(600, Math.round(Number(data.freshnessThresholdSec || 45)))
  );

  await db.collection("buses").doc(data.busId).set(
    {
      gpsSourceMode: mode,
      primaryGpsSource: primary,
      freshnessThresholdSec: threshold,
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  return { busId: data.busId, gpsSourceMode: mode, primaryGpsSource: primary, freshnessThresholdSec: threshold };
});

export const syncMyAccessClaims = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const uid = request.auth.uid;
  const email = typeof request.auth.token.email === "string"
    ? request.auth.token.email.trim().toLowerCase()
    : "";
  const emailVerified = request.auth.token.email_verified === true;
  const db = getDb();
  const rtdb = getRtdb();

  let role = "parent";
  let schoolId = DEFAULT_SCHOOL_ID;
  let assignedBusId = "";
  let superAdmin = false;

  if (emailVerified && email === BOOTSTRAP_ADMIN_EMAIL) {
    role = "admin";
    superAdmin = true;
  } else {
    const adminSnap = await db.collection("admins").doc(uid).get();
    if (adminSnap.exists) {
      role = "admin";
      const adminSchool = String(adminSnap.data()?.schoolId || "").trim();
      superAdmin = !adminSchool || adminSchool === "*";
      if (!superAdmin) schoolId = adminSchool;
    } else if (emailVerified && email) {
      const [driverSnap, teacherSnap, accountantSnap] = await Promise.all([
        db.collection("driverInvites").doc(email).get(),
        db.collection("teacherInvites").doc(email).get(),
        db.collection("accountantInvites").doc(email).get(),
      ]);
      if (driverSnap.exists && driverSnap.data()?.active === true) {
        role = "driver";
        schoolId = String(driverSnap.data()?.schoolId || DEFAULT_SCHOOL_ID);
        assignedBusId = String(driverSnap.data()?.assignedBusId || "");
      } else if (teacherSnap.exists && teacherSnap.data()?.active === true) {
        role = "teacher";
      } else if (accountantSnap.exists && accountantSnap.data()?.active === true) {
        role = "accountant";
      }
    }
  }

  await getAdminAuth().setCustomUserClaims(uid, {
    role,
    schoolId,
    assignedBusId,
    superAdmin,
  });

  // Sync RTDB parentBusAccess for linked active children
  const byUid = await db.collection("students").where("parentUids", "array-contains", uid).get();
  const busAccessMap: Record<string, boolean> = {};
  const routeCache = new Map<string, string>();

  for (const stuDoc of byUid.docs) {
    const stu = stuDoc.data();
    if (stu.active === false) continue;
    let bId = typeof stu.assignedBusId === "string" ? stu.assignedBusId.trim() : "";
    if (!bId && typeof stu.busRouteId === "string" && stu.busRouteId.trim()) {
      const rId = stu.busRouteId.trim();
      if (!routeCache.has(rId)) {
        const rSnap = await db.collection("transportRoutes").doc(rId).get();
        routeCache.set(rId, String(rSnap.data()?.busId || ""));
      }
      bId = routeCache.get(rId) || "";
    }
    if (bId) {
      busAccessMap[bId] = true;
    }
  }

  await rtdb.ref(`schools/${schoolId}/parentBusAccess/${uid}`).set(busAccessMap);

  return { role, schoolId, assignedBusId, superAdmin, accessibleBusIds: Object.keys(busAccessMap) };
});
