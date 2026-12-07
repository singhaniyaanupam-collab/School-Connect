const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-rtdb-schoolconnect";
const SCHOOL_A = "schoolconnect_main";
const SCHOOL_B = "school_other";
const BUS_1 = "bus_1";
const BUS_2 = "bus_2";

const [dbHost, dbPortStr] = (
  process.env.FIREBASE_DATABASE_EMULATOR_HOST || "127.0.0.1:9000"
).split(":");
const dbPort = parseInt(dbPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./database.rules.json", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    database: {
      rules,
      host: dbHost,
      port: dbPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearDatabase();
});

test("RTDB blocks all client writes to liveBuses, sourceStates, and parentBusAccess", async () => {
  const adminDb = testEnv.authenticatedContext("admin_1", {
    email: "schooladmin@school.edu",
    email_verified: true,
    role: "admin",
    schoolId: SCHOOL_A,
  }).database();

  const driverDb = testEnv.authenticatedContext("driver_1", {
    email: "driver@school.edu",
    email_verified: true,
    role: "driver",
    schoolId: SCHOOL_A,
    assignedBusId: BUS_1,
  }).database();

  await assertFails(
    driverDb.ref(`schools/${SCHOOL_A}/liveBuses/${BUS_1}`).set({ latitude: 28.6, longitude: 77.2 })
  );
  await assertFails(
    adminDb.ref(`schools/${SCHOOL_A}/liveBuses/${BUS_1}`).set({ latitude: 28.6, longitude: 77.2 })
  );
  await assertFails(
    driverDb.ref(`schools/${SCHOOL_A}/parentBusAccess/parent_1/${BUS_1}`).set(true)
  );
});

test("RTDB enforces strict parent, driver, and cross-school read isolation", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.database();
    await db.ref(`schools/${SCHOOL_A}/liveBuses/${BUS_1}`).set({
      latitude: 28.6139,
      longitude: 77.209,
      source: "driver_phone",
      tripStatus: "active",
      updatedAt: Date.now(),
    });
    await db.ref(`schools/${SCHOOL_A}/liveBuses/${BUS_2}`).set({
      latitude: 28.65,
      longitude: 77.25,
      source: "hardware_tracker",
      tripStatus: "active",
      updatedAt: Date.now(),
    });
    await db.ref(`schools/${SCHOOL_B}/liveBuses/${BUS_1}`).set({
      latitude: 19.076,
      longitude: 72.8777,
      source: "driver_phone",
      tripStatus: "active",
      updatedAt: Date.now(),
    });
    await db.ref(`schools/${SCHOOL_A}/sourceStates/${BUS_1}`).set({
      failoverActive: false,
    });
    await db.ref(`schools/${SCHOOL_A}/parentBusAccess/parent_1/${BUS_1}`).set(true);
  });

  const unauthDb = testEnv.unauthenticatedContext().database();
  await assertFails(unauthDb.ref(`schools/${SCHOOL_A}/liveBuses/${BUS_1}`).get());

  // Parent 1 can read BUS_1 in SCHOOL_A, denied BUS_2 in SCHOOL_A, denied BUS_1 in SCHOOL_B, denied sourceStates
  const parent1Db = testEnv.authenticatedContext("parent_1", { role: "parent", schoolId: SCHOOL_A }).database();
  await assertSucceeds(parent1Db.ref(`schools/${SCHOOL_A}/liveBuses/${BUS_1}`).get());
  await assertFails(parent1Db.ref(`schools/${SCHOOL_A}/liveBuses/${BUS_2}`).get());
  await assertFails(parent1Db.ref(`schools/${SCHOOL_B}/liveBuses/${BUS_1}`).get());
  await assertFails(parent1Db.ref(`schools/${SCHOOL_A}/sourceStates/${BUS_1}`).get());

  // Driver 1 assigned to BUS_1 in SCHOOL_A can read BUS_1 only
  const driver1Db = testEnv.authenticatedContext("driver_1", {
    role: "driver",
    schoolId: SCHOOL_A,
    assignedBusId: BUS_1,
  }).database();
  await assertSucceeds(driver1Db.ref(`schools/${SCHOOL_A}/liveBuses/${BUS_1}`).get());
  await assertFails(driver1Db.ref(`schools/${SCHOOL_A}/liveBuses/${BUS_2}`).get());
  await assertFails(driver1Db.ref(`schools/${SCHOOL_B}/liveBuses/${BUS_1}`).get());

  // School A admin can read SCHOOL_A sourceStates & buses, denied SCHOOL_B
  const schoolAAdminDb = testEnv.authenticatedContext("admin_a", {
    role: "admin",
    schoolId: SCHOOL_A,
    superAdmin: false,
  }).database();
  await assertSucceeds(schoolAAdminDb.ref(`schools/${SCHOOL_A}/liveBuses/${BUS_2}`).get());
  await assertSucceeds(schoolAAdminDb.ref(`schools/${SCHOOL_A}/sourceStates/${BUS_1}`).get());
  await assertFails(schoolAAdminDb.ref(`schools/${SCHOOL_B}/liveBuses/${BUS_1}`).get());
});
