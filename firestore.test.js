const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const DEVICE_ID = "pixel_8_pro_abc";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

// 1. Unauthenticated denial across every collection
test("Unauthenticated user: denied read and write across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Unauthorized",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("devices").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("permissionAudits")
      .get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("securityLogs").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("telemetrySnapshots")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("aiDiagnoses")
      .get()
  );
});

// 2. UserProfile: owner create/update/read, PII isolation, shadow-update & future-timestamp denial
test("UserProfile: owner CRUD succeeds; cross-user PII, blanket list, ghost fields & future timestamps fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Dev",
      email: "alice@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update of mutable fields succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Principal",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Blanket list on /users must fail (PII protection)
  await assertFails(aliceDb.collection("users").get());

  // Cross-user read & write must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow update with ghost field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice",
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

// 3. SyncedPreferences: create + partial update + cross-user denial
test("SyncedPreferences: owner create, partial update & read succeed; cross-user & bad types fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const prefRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("preferences")
    .doc("settings");

  await assertSucceeds(
    prefRef.set({
      userId: ALICE_UID,
      darkThemeEnabled: true,
      dynamicColorEnabled: false,
      backgroundMonitorEnabled: true,
      dataSaverEnabled: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    prefRef.update({
      darkThemeEnabled: false,
      dataSaverEnabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List subcollection succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").get()
  );

  // Cross-user denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("preferences")
      .doc("settings")
      .get()
  );

  // Value poisoning (string instead of bool) denied
  await assertFails(
    prefRef.update({
      darkThemeEnabled: "yes",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

// 4. MonitoredDevices: create, update, list & bounds enforcement
test("MonitoredDevices: Kotlin-mirrored create/update/list succeed; out-of-range & @DocumentId 'id' fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const deviceRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("devices")
    .doc(DEVICE_ID);

  await assertSucceeds(
    deviceRef.set({
      userId: ALICE_UID,
      deviceName: "Google Pixel 8 Pro",
      manufacturer: "Google",
      androidVersion: "16",
      sdkInt: 36,
      totalRamMb: 12288,
      totalStorageGb: 256,
      lastHealthStatus: "OPTIMAL",
      lastCpuPercent: 24.5,
      lastRamPercent: 61.0,
      lastBatteryTempC: 33.4,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    deviceRef.update({
      lastCpuPercent: 31.2,
      lastRamPercent: 64.0,
      lastHealthStatus: "WARM",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("devices")
      .orderBy("updatedAt", "desc")
      .get()
  );

  // Reject extra @DocumentId `id` field on fresh create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("devices")
      .doc("bad_device_with_id")
      .set({
        id: "bad_device_with_id",
        userId: ALICE_UID,
        deviceName: "Bad Device",
        manufacturer: "Test",
        androidVersion: "16",
        sdkInt: 36,
        totalRamMb: 8192,
        totalStorageGb: 128,
        lastHealthStatus: "OPTIMAL",
        lastCpuPercent: 10.0,
        lastRamPercent: 40.0,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject invalid health status enum & out-of-bounds CPU
  await assertFails(
    deviceRef.update({
      lastHealthStatus: "BROKEN",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    deviceRef.update({
      lastCpuPercent: 150.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user list denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").get()
  );
});

// 5. CloudPermissionAudits: append-only create, list, bounded array <= 10, immutable update denial
test("CloudPermissionAudits: owner create & query succeed; oversized array & updates fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const auditsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("permissionAudits");

  await assertSucceeds(
    auditsCol.doc("audit_1").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      deviceName: "Google Pixel 8 Pro",
      totalInstalledApps: 142,
      appsWithDangerousCount: 28,
      totalGrantedDangerous: 44,
      criticalCount: 2,
      highCount: 6,
      moderateCount: 12,
      lowCount: 8,
      topFlaggedApps: ["Suspicious SMS (CRITICAL · 88)", "Tracker (HIGH · 54)"],
      createdAt: created,
    })
  );

  await assertSucceeds(auditsCol.orderBy("createdAt", "desc").limit(20).get());

  // Append-only: updates must be rejected
  await assertFails(
    auditsCol.doc("audit_1").update({
      criticalCount: 0,
    })
  );

  // Bounded array > 10 must be rejected
  await assertFails(
    auditsCol.doc("audit_oversized").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      deviceName: "Google Pixel 8 Pro",
      totalInstalledApps: 142,
      appsWithDangerousCount: 28,
      totalGrantedDangerous: 44,
      criticalCount: 2,
      highCount: 6,
      moderateCount: 12,
      lowCount: 8,
      topFlaggedApps: Array.from({ length: 11 }, (_, i) => `App ${i}`),
      createdAt: created,
    })
  );

  // Cross-user delete denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("permissionAudits")
      .doc("audit_1")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(auditsCol.doc("audit_1").delete());
});

// 6. CloudSecurityLogs & CloudTelemetrySnapshots: create, query, enum validation & cross-user denial
test("CloudSecurityLogs & CloudTelemetrySnapshots: owner create/query succeed; cross-user & bad enums fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  const logsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("securityLogs");

  await assertSucceeds(
    logsCol.doc("log_1").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      deviceName: "Google Pixel 8 Pro",
      title: "Full Package Security Scan",
      detail: "142 packages verified · 0 critical alerts",
      statusBadge: "CLEAN",
      packageTag: "com.example.app",
      threatsFound: 0,
      packagesScanned: 142,
      createdAt: created,
    })
  );

  await assertSucceeds(logsCol.orderBy("createdAt", "desc").limit(25).get());

  // Invalid status badge fails
  await assertFails(
    logsCol.doc("log_bad").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      deviceName: "Google Pixel 8 Pro",
      title: "Bad Status",
      detail: "Invalid enum",
      statusBadge: "UNKNOWN",
      threatsFound: 0,
      packagesScanned: 10,
      createdAt: created,
    })
  );

  const snapsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("telemetrySnapshots");

  await assertSucceeds(
    snapsCol.doc("snap_1").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      deviceName: "Google Pixel 8 Pro",
      cpuPercent: 22.0,
      ramUsedPercent: 58.5,
      storageUsedPercent: 41.2,
      batteryLevel: 84,
      batteryTempC: 31.8,
      healthStatus: "OPTIMAL",
      createdAt: created,
    })
  );

  await assertSucceeds(snapsCol.orderBy("createdAt", "desc").limit(30).get());

  // Cross-user reads denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("securityLogs").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("telemetrySnapshots")
      .get()
  );
});

// 7. CloudAiDiagnoses: owner create/query/delete succeed; bad enums, >8 recs, future ts, updates & cross-user fail
test("CloudAiDiagnoses: owner create, query & delete succeed; invalid enums, >8 recommendations, updates & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  const diagCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("aiDiagnoses");

  await assertSucceeds(
    diagCol.doc("diag_1").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      deviceName: "Google Pixel 8 Pro",
      headline: "Thermal & Memory Posture Good",
      summary: "RAM usage is balanced at 58% with mild background wakeups; sweep cache to recover headroom.",
      healthGrade: "GOOD",
      inferenceSource: "ON_DEVICE_NANO",
      modelLabel: "Gemini Nano 4 (On-Device)",
      topRecommendations: [
        "[HIGH] Clear temporary caches · Reclaim 450 MB RAM",
        "[MEDIUM] Review 2 Critical permission apps",
      ],
      cpuPercent: 24.5,
      ramUsedPercent: 58.2,
      storageUsedPercent: 43.0,
      batteryLevel: 82,
      createdAt: created,
    })
  );

  await assertSucceeds(diagCol.orderBy("createdAt", "desc").limit(20).get());

  // Append-only: updates rejected
  await assertFails(
    diagCol.doc("diag_1").update({
      healthGrade: "OPTIMAL",
    })
  );

  // Invalid healthGrade rejected
  await assertFails(
    diagCol.doc("diag_bad_grade").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      deviceName: "Google Pixel 8 Pro",
      headline: "Bad Grade",
      summary: "Invalid grade enum",
      healthGrade: "EXCELLENT",
      inferenceSource: "CLOUD_GEMINI",
      modelLabel: "Gemini 3.8 Flash",
      topRecommendations: ["Fix"],
      cpuPercent: 20.0,
      ramUsedPercent: 50.0,
      storageUsedPercent: 40.0,
      batteryLevel: 80,
      createdAt: created,
    })
  );

  // Invalid inferenceSource rejected
  await assertFails(
    diagCol.doc("diag_bad_source").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      deviceName: "Google Pixel 8 Pro",
      headline: "Bad Source",
      summary: "Invalid source enum",
      healthGrade: "GOOD",
      inferenceSource: "LOCAL_MOCK",
      modelLabel: "Mock",
      topRecommendations: [],
      cpuPercent: 20.0,
      ramUsedPercent: 50.0,
      storageUsedPercent: 40.0,
      batteryLevel: 80,
      createdAt: created,
    })
  );

  // Oversized recommendations array (> 8) rejected
  await assertFails(
    diagCol.doc("diag_oversized").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      deviceName: "Google Pixel 8 Pro",
      headline: "Too many recs",
      summary: "Exceeds bounded array limit",
      healthGrade: "ATTENTION",
      inferenceSource: "CLOUD_GEMINI",
      modelLabel: "Gemini 3.8 Flash",
      topRecommendations: Array.from({ length: 9 }, (_, i) => `Rec ${i}`),
      cpuPercent: 20.0,
      ramUsedPercent: 50.0,
      storageUsedPercent: 40.0,
      batteryLevel: 80,
      createdAt: created,
    })
  );

  // Future timestamp rejected
  await assertFails(
    diagCol.doc("diag_future").set({
      userId: ALICE_UID,
      deviceId: DEVICE_ID,
      deviceName: "Google Pixel 8 Pro",
      headline: "Future report",
      summary: "Spoofed timestamp",
      healthGrade: "GOOD",
      inferenceSource: "CLOUD_GEMINI",
      modelLabel: "Gemini 3.8 Flash",
      topRecommendations: [],
      cpuPercent: 20.0,
      ramUsedPercent: 50.0,
      storageUsedPercent: 40.0,
      batteryLevel: 80,
      createdAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user read & delete denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("aiDiagnoses").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("aiDiagnoses")
      .doc("diag_1")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(diagCol.doc("diag_1").delete());
});
