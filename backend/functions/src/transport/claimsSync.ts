import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { DATABASE_ID, DEFAULT_SCHOOL_ID, getDb, getRtdb } from "../firebase";

/**
 * Rebuilds RTDB schools/{schoolId}/parentBusAccess/{uid} for a list of parent UIDs
 * whenever a Student's bus assignment or active status changes.
 */
async function syncParentAccessForUids(schoolId: string, parentUids: string[]) {
  if (parentUids.length === 0) return;
  const db = getDb();
  const rtdb = getRtdb();
  const routeBusCache = new Map<string, string>();

  for (const uid of parentUids) {
    if (!uid) continue;
    const studentsSnap = await db
      .collection("students")
      .where("parentUids", "array-contains", uid)
      .get();

    const accessMap: Record<string, boolean> = {};
    for (const doc of studentsSnap.docs) {
      const stu = doc.data();
      if (stu.active === false) continue;
      const stuSchoolId = typeof stu.schoolId === "string" && stu.schoolId ? stu.schoolId : DEFAULT_SCHOOL_ID;
      if (stuSchoolId !== schoolId) continue;

      let busId = typeof stu.assignedBusId === "string" ? stu.assignedBusId.trim() : "";
      if (!busId && typeof stu.busRouteId === "string" && stu.busRouteId.trim()) {
        const routeId = stu.busRouteId.trim();
        if (!routeBusCache.has(routeId)) {
          const rSnap = await db.collection("transportRoutes").doc(routeId).get();
          routeBusCache.set(routeId, String(rSnap.data()?.busId || ""));
        }
        busId = routeBusCache.get(routeId) || "";
      }
      if (busId) {
        accessMap[busId] = true;
      }
    }
    await rtdb.ref(`schools/${schoolId}/parentBusAccess/${uid}`).set(accessMap);
  }
}

export const onStudentTransportChanged = onDocumentWritten(
  { document: "students/{studentId}", database: DATABASE_ID },
  async (event) => {
    const beforeData = event.data?.before?.data() || {};
    const afterData = event.data?.after?.data() || {};

    const schoolId = String(
      afterData.schoolId || beforeData.schoolId || DEFAULT_SCHOOL_ID
    );
    const parentUidSet = new Set<string>();
    if (Array.isArray(beforeData.parentUids)) {
      beforeData.parentUids.forEach((u: unknown) => typeof u === "string" && parentUidSet.add(u));
    }
    if (Array.isArray(afterData.parentUids)) {
      afterData.parentUids.forEach((u: unknown) => typeof u === "string" && parentUidSet.add(u));
    }

    await syncParentAccessForUids(schoolId, Array.from(parentUidSet));
  }
);

export const onTransportRouteChanged = onDocumentWritten(
  { document: "transportRoutes/{routeId}", database: DATABASE_ID },
  async (event) => {
    const afterData = event.data?.after?.data();
    const beforeData = event.data?.before?.data();
    const routeId = event.params.routeId;
    const schoolId = String(afterData?.schoolId || beforeData?.schoolId || DEFAULT_SCHOOL_ID);

    const db = getDb();
    const studentsSnap = await db
      .collection("students")
      .where("busRouteId", "==", routeId)
      .get();

    const parentUidSet = new Set<string>();
    studentsSnap.forEach((doc) => {
      const stu = doc.data();
      if (Array.isArray(stu.parentUids)) {
        stu.parentUids.forEach((u: unknown) => typeof u === "string" && parentUidSet.add(u));
      }
    });

    await syncParentAccessForUids(schoolId, Array.from(parentUidSet));
  }
);
