const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPlayerPayload(uid, ts) {
  return {
    userId: uid,
    callsign: "Striker",
    operatorId: "vanguard",
    primaryWeaponId: "m4a1",
    secondaryWeaponId: "mp40",
    kills: 0,
    wins: 0,
    matchesPlayed: 0,
    totalDamage: 0,
    rankPoints: 100,
    coins: 500,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validRoomPlayerState(callsign, ready = false) {
  return {
    callsign,
    operatorId: "vanguard",
    weaponId: "m4a1",
    ready,
    alive: true,
    hp: 200,
    armor: 50,
    kills: 0,
    x: 900,
    y: 900,
    aimAngle: 0,
    team: 0,
  };
}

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

test("Unauthenticated access is denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("players").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("players").doc(ALICE_UID).set(validPlayerPayload(ALICE_UID, ts))
  );
  await assertFails(
    unauthDb.collection("leaderboard").where("visibility", "==", "PUBLIC").get()
  );
  await assertFails(
    unauthDb.collection("match_rooms").where("status", "==", "WAITING").get()
  );
});

test("Player profile: owner CRUD succeeds; cross-user and tampered payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("players").doc(ALICE_UID).set(validPlayerPayload(ALICE_UID, created))
  );

  // Partial update of loadout succeeds
  await assertSucceeds(
    aliceDb.collection("players").doc(ALICE_UID).update({
      callsign: "ApexKael",
      operatorId: "aegis",
      primaryWeaponId: "awm",
      secondaryWeaponId: "m1887",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field (shadow update)
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).update({
      callsign: "FutureHacker",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject cross-user read or write
  await assertFails(bobDb.collection("players").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("players").doc(ALICE_UID).update({
      callsign: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Match history: owner subcollection write & list succeed; update & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("players").doc(ALICE_UID).collection("match_history").doc("match_1").set({
      mode: "BATTLE_ROYALE",
      placement: 1,
      kills: 7,
      damage: 1420,
      booyah: true,
      weaponUsed: "m4a1",
      rankPointsEarned: 121,
      createdAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("players").doc(ALICE_UID).collection("match_history").get()
  );

  // Match history is immutable
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).collection("match_history").doc("match_1").update({
      kills: 99,
    })
  );

  // Cross-user access fails
  await assertFails(
    bobDb.collection("players").doc(ALICE_UID).collection("match_history").get()
  );
});

test("Leaderboard: filtered public query succeeds; unfiltered query & cross-user write fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("leaderboard").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "Alice",
      operatorId: "vanguard",
      rankPoints: 350,
      wins: 3,
      kills: 21,
      matchesPlayed: 8,
      visibility: "PUBLIC",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered query matching Kotlin repository succeeds
  await assertSucceeds(
    bobDb.collection("leaderboard").where("visibility", "==", "PUBLIC").get()
  );

  // Unfiltered query rejected
  await assertFails(bobDb.collection("leaderboard").get());

  // Bob cannot overwrite Alice's leaderboard entry
  await assertFails(
    bobDb.collection("leaderboard").doc(ALICE_UID).update({
      rankPoints: 99999,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Multiplayer match_rooms: create, join, per-player live state sync, events, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 10000);

  // 1. Alice creates a room
  await assertSucceeds(
    aliceDb.collection("match_rooms").doc("room_1").set({
      roomCode: "BF8842",
      hostId: ALICE_UID,
      hostName: "Alice",
      mode: "BATTLE_ROYALE",
      status: "WAITING",
      maxPlayers: 4,
      playerCount: 1,
      memberUids: [ALICE_UID],
      players: {
        [ALICE_UID]: validRoomPlayerState("Alice", true),
      },
      zoneRadius: 900,
      zonePhase: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Bob browses open rooms (filtered query)
  await assertSucceeds(
    bobDb.collection("match_rooms").where("status", "==", "WAITING").get()
  );
  // Unfiltered list fails
  await assertFails(bobDb.collection("match_rooms").get());

  // 3. Bob joins room_1
  await assertSucceeds(
    bobDb.collection("match_rooms").doc("room_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      playerCount: 2,
      [`players.${BOB_UID}`]: validRoomPlayerState("Bob", false),
      updatedAt: new Date(Date.now() - 4000),
    })
  );

  // 4. Bob updates ONLY his own state inside players map
  await assertSucceeds(
    bobDb.collection("match_rooms").doc("room_1").update({
      [`players.${BOB_UID}`]: validRoomPlayerState("Bob", true),
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // 5. Bob CANNOT spoof Alice's state inside players map
  await assertFails(
    bobDb.collection("match_rooms").doc("room_1").update({
      [`players.${ALICE_UID}`]: validRoomPlayerState("Alice", false),
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  // 6. Non-host Bob cannot start match
  await assertFails(
    bobDb.collection("match_rooms").doc("room_1").update({
      status: "PLAYING",
      zoneRadius: 900,
      zonePhase: 1,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // 7. Host Alice starts match
  await assertSucceeds(
    aliceDb.collection("match_rooms").doc("room_1").update({
      status: "PLAYING",
      zoneRadius: 900,
      zonePhase: 1,
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // 8. Non-member Charlie cannot read or join PLAYING room
  await assertFails(charlieDb.collection("match_rooms").doc("room_1").get());

  // 9. Member Bob posts an elimination event
  await assertSucceeds(
    bobDb.collection("match_rooms").doc("room_1").collection("events").doc("ev_1").set({
      userId: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      eventType: "ELIMINATION",
      actorName: "Bob",
      targetName: "Vortex",
      x: 880,
      y: 910,
      damage: 0,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Member Alice lists room events with memberUids filter
  await assertSucceeds(
    aliceDb
      .collection("match_rooms")
      .doc("room_1")
      .collection("events")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Non-member Charlie cannot read ev_1 or list events unfiltered
  await assertFails(
    charlieDb.collection("match_rooms").doc("room_1").collection("events").doc("ev_1").get()
  );
  await assertFails(
    charlieDb.collection("match_rooms").doc("room_1").collection("events").get()
  );
});
