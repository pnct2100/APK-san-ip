const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_tech_123";
const BOB_UID = "bob_tech_456";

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

test("Unauthenticated user cannot read or write siteRecords", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("siteRecords").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("siteRecords")
      .doc("rec_1")
      .set({
        userId: ALICE_UID,
        customerName: "Anh Minh",
        completedChecklistCount: 5,
        totalChecklistCount: 7,
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Authenticated owner can list empty siteRecords, create, and partially update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Empty subcollection list must succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("siteRecords").get()
  );

  // Create valid site record (mirrors Kotlin toCreateMap without @DocumentId id)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("siteRecords")
      .doc("rec_1")
      .set({
        userId: ALICE_UID,
        customerName: "Nhà anh Hùng - Q7",
        customerPhone: "0909123456",
        wifiSsid: "Hung_Home_5G",
        gatewayIp: "192.168.1.1",
        deviceSummary: "2 Camera Hikvision, 1 Đầu ghi NVR",
        handoverNote: "Đã đổi mật khẩu admin",
        completedChecklistCount: 6,
        totalChecklistCount: 7,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Partial update preserving createdAt & userId
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("siteRecords")
      .doc("rec_1")
      .update({
        handoverNote: "Đã bàn giao xong 7/7",
        completedChecklistCount: 7,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("siteRecords")
      .doc("rec_1")
      .update({
        createdAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject unexpected extra field (e.g. @DocumentId id leaked into map)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("siteRecords")
      .doc("rec_2")
      .set({
        id: "rec_2",
        userId: ALICE_UID,
        customerName: "Test",
        completedChecklistCount: 1,
        totalChecklistCount: 7,
        createdAt: created,
        updatedAt: created,
      })
  );
});

test("Reject invalid bounds, tampered future timestamps, and cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Create Alice's record
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("siteRecords")
      .doc("rec_alice")
      .set({
        userId: ALICE_UID,
        customerName: "Khách A",
        completedChecklistCount: 3,
        totalChecklistCount: 7,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Bob cannot read, update, or delete Alice's record
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("siteRecords")
      .doc("rec_alice")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("siteRecords")
      .doc("rec_alice")
      .update({ customerName: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("siteRecords")
      .doc("rec_alice")
      .delete()
  );

  // Tampered future timestamp must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("siteRecords")
      .doc("rec_future")
      .set({
        userId: ALICE_UID,
        customerName: "Future",
        completedChecklistCount: 1,
        totalChecklistCount: 7,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Invalid checklist count (> totalChecklistCount) must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("siteRecords")
      .doc("rec_bad_count")
      .set({
        userId: ALICE_UID,
        customerName: "Bad Count",
        completedChecklistCount: 9,
        totalChecklistCount: 7,
        createdAt: now,
        updatedAt: now,
      })
  );
});
