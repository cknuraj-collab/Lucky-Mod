const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";
const CHARLIE_UID = "charlie_uid_303";
const ROOM_CODE = "482910";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("pairing_rooms").doc(ROOM_CODE).get());
  await assertFails(unauth.collection("pairing_rooms").get());
  await assertFails(unauth.collection("pairing_rooms").doc(ROOM_CODE).collection("peers").get());
});

test("UserProfile: owner create/read/update succeeds; cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      deviceName: "Pixel 9 Pro",
      lastActiveMode: "NORMAL_MODE",
      shareGameProgress: true,
      shareDiceTelemetry: true,
      shareActiveMode: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hijacked" }));

  // Partial update preserving createdAt succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lastActiveMode: "GOD_MODE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / immutable createdAt tamper
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("PairingRoom: 6-digit code join, scoped list, and host-only controls", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  // Create valid 6-digit room
  await assertSucceeds(
    aliceDb.collection("pairing_rooms").doc(ROOM_CODE).set({
      roomCode: ROOM_CODE,
      hostUid: ALICE_UID,
      hostName: "Alice-Host",
      wsHostIp: "192.168.43.1",
      wsPort: 8945,
      roomStatus: "active",
      memberUids: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Invalid non-6-digit roomCode rejected
  await assertFails(
    aliceDb.collection("pairing_rooms").doc("abc").set({
      roomCode: "abc",
      hostUid: ALICE_UID,
      hostName: "Alice-Host",
      wsHostIp: "192.168.43.1",
      wsPort: 8945,
      roomStatus: "active",
      memberUids: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unfiltered list fails; filtered memberUids list succeeds for Alice and fails for Charlie
  await assertFails(aliceDb.collection("pairing_rooms").get());
  await assertSucceeds(
    aliceDb.collection("pairing_rooms").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Bob joins with exact 6-digit roomCode
  await assertSucceeds(
    bobDb.collection("pairing_rooms").doc(ROOM_CODE).update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot hijack hostUid or close room
  await assertFails(
    bobDb.collection("pairing_rooms").doc(ROOM_CODE).update({
      roomStatus: "closed",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Charlie cannot forge membership query for Bob
  await assertFails(
    charlieDb.collection("pairing_rooms").where("memberUids", "array-contains", BOB_UID).get()
  );
});

test("PeerTelemetry: paired peer telemetry sync & privacy enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("pairing_rooms").doc(ROOM_CODE).set({
      roomCode: ROOM_CODE,
      hostUid: ALICE_UID,
      hostName: "Alice-Host",
      wsHostIp: "192.168.1.10",
      wsPort: 8945,
      roomStatus: "active",
      memberUids: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bobDb.collection("pairing_rooms").doc(ROOM_CODE).update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Bob publishes his own peer telemetry
  await assertSucceeds(
    bobDb.collection("pairing_rooms").doc(ROOM_CODE).collection("peers").doc(BOB_UID).set({
      peerUid: BOB_UID,
      deviceName: "Bob-Phone",
      ipAddress: "192.168.1.22",
      wsPort: 8945,
      connectionState: "CONNECTED",
      activeMode: "MODE_75",
      currentTurn: "RED",
      lastDiceRoll: 6,
      tokensFinished: 1,
      tokensActive: 2,
      tokensHome: 1,
      progressPercent: 42,
      turnCount: 8,
      shareGameProgress: true,
      shareDiceTelemetry: true,
      shareActiveMode: true,
      memberUids: [ALICE_UID, BOB_UID],
      recentEvents: ["Bob rolled 6 [75%]"],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice can observe peers using memberUids filter
  await assertSucceeds(
    aliceDb.collection("pairing_rooms").doc(ROOM_CODE).collection("peers")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Alice cannot overwrite Bob's peer telemetry; Charlie cannot read or write
  await assertFails(
    aliceDb.collection("pairing_rooms").doc(ROOM_CODE).collection("peers").doc(BOB_UID).update({
      lastDiceRoll: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    charlieDb.collection("pairing_rooms").doc(ROOM_CODE).collection("peers").doc(BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("pairing_rooms").doc(ROOM_CODE).collection("peers").doc(CHARLIE_UID).set({
      peerUid: CHARLIE_UID,
      deviceName: "Intruder",
      ipAddress: "10.0.0.1",
      wsPort: 8945,
      connectionState: "CONNECTED",
      activeMode: "NORMAL_MODE",
      currentTurn: "RED",
      lastDiceRoll: 3,
      tokensFinished: 0,
      tokensActive: 0,
      tokensHome: 4,
      progressPercent: 0,
      turnCount: 1,
      shareGameProgress: true,
      shareDiceTelemetry: true,
      shareActiveMode: true,
      memberUids: [CHARLIE_UID],
      recentEvents: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
