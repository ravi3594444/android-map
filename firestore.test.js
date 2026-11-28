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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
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

test("Unauthenticated users cannot read or write any Wayline collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("beacons").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("invite_codes").doc("WL-ALICE1").get());
  await assertFails(unauthDb.collection("groups").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      inviteCode: "WL-ALICE1",
      latitude: 28.6139,
      longitude: 77.209,
      accuracyMeters: 5.0,
      speedKmh: 0.0,
      heading: 0.0,
      gpsActive: true,
      internetActive: true,
      aiEnhanced: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("User profile: owner create, partial update, cross-user denial, and shadow field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Sharma",
      inviteCode: "WL-ALICE1",
      latitude: 28.6139,
      longitude: 77.209,
      accuracyMeters: 6.5,
      speedKmh: 18.2,
      heading: 120.0,
      gpsActive: true,
      internetActive: true,
      aiEnhanced: false,
      cityLabel: "New Delhi",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update of live telemetry
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      latitude: 28.62,
      longitude: 77.215,
      speedKmh: 32.5,
      aiEnhanced: true,
      aiSummary: "Kalman + AI fused accuracy 3.2m",
      updatedAt: pastDate(1000),
    })
  );

  // Reject ghost/shadow field & immutable inviteCode change
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      inviteCode: "WL-HACKED",
      updatedAt: pastDate(500),
    })
  );
  // Reject future timestamp tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      speedKmh: 12.0,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Bob cannot read or modify Alice's private user profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastDate(500),
    })
  );
});

test("Referral invite code & friend connection grants live beacon get access without list scraping", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);

  // Bob publishes his invite code and live beacon
  await assertSucceeds(
    bobDb.collection("invite_codes").doc("WL-BOB202").set({
      ownerUid: BOB_UID,
      code: "WL-BOB202",
      displayName: "Bob Verma",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("beacons").doc(BOB_UID).set({
      ownerUid: BOB_UID,
      displayName: "Bob Verma",
      inviteCode: "WL-BOB202",
      latitude: 25.5941,
      longitude: 85.1376,
      accuracyMeters: 8.0,
      speedKmh: 0.0,
      heading: 0.0,
      gpsActive: true,
      internetActive: true,
      aiEnhanced: false,
      cityLabel: "Patna, Bihar",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Nobody can list invite_codes or scrape other users' beacons
  await assertFails(aliceDb.collection("invite_codes").get());
  await assertFails(aliceDb.collection("beacons").get());
  await assertFails(aliceDb.collection("beacons").doc(BOB_UID).get());

  // Alice looks up Bob's exact invite code
  await assertSucceeds(aliceDb.collection("invite_codes").doc("WL-BOB202").get());

  // Alice links Bob into her scalable friends subcollection
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("friends")
      .doc(BOB_UID)
      .set({
        friendUid: BOB_UID,
        displayName: "Bob Verma",
        inviteCode: "WL-BOB202",
        createdAt: ts,
      })
  );

  // Now Alice can list her own friends subcollection and read Bob's live beacon
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("friends").get()
  );
  await assertSucceeds(aliceDb.collection("beacons").doc(BOB_UID).get());

  // Charlie (unconnected) is STILL blocked from reading Bob's beacon or Alice's friends
  await assertFails(charlieDb.collection("beacons").doc(BOB_UID).get());
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("friends").get()
  );

  // Alice cannot forge a friend link with a fake invite code
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("friends")
      .doc(CHARLIE_UID)
      .set({
        friendUid: CHARLIE_UID,
        displayName: "Charlie",
        inviteCode: "WL-FAKE99",
        createdAt: ts,
      })
  );
});

test("Squad groups, join codes, and Discord-like group messages enforce membership isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);

  // Alice creates a squad group & its join code
  await assertSucceeds(
    aliceDb.collection("groups").doc("squad_goa_trip").set({
      ownerId: ALICE_UID,
      name: "India Roadtrip Squad",
      description: "Delhi + Bihar + Goa meetup",
      joinCode: "GRP-INDIA1",
      memberUids: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("group_invites").doc("GRP-INDIA1").set({
      groupId: "squad_goa_trip",
      ownerId: ALICE_UID,
      joinCode: "GRP-INDIA1",
      groupName: "India Roadtrip Squad",
      createdAt: ts,
    })
  );

  // Unfiltered groups list fails; member-scoped query succeeds
  await assertFails(aliceDb.collection("groups").get());
  await assertSucceeds(
    aliceDb
      .collection("groups")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Bob joins using the exact joinCode
  await assertSucceeds(bobDb.collection("group_invites").doc("GRP-INDIA1").get());
  await assertSucceeds(
    bobDb.collection("groups").doc("squad_goa_trip").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Bob sends a location pin message to the group
  await assertSucceeds(
    bobDb
      .collection("groups")
      .doc("squad_goa_trip")
      .collection("messages")
      .doc("msg_1")
      .set({
        groupId: "squad_goa_trip",
        senderId: BOB_UID,
        senderName: "Bob Verma",
        text: "Sharing my live pin from Patna!",
        messageType: "LOCATION_PIN",
        pinLat: 25.5941,
        pinLng: 85.1376,
        pinLabel: "Patna, Bihar",
        memberUids: [ALICE_UID, BOB_UID],
        createdAt: pastDate(800),
      })
  );

  // Alice can list group messages scoped by memberUids
  await assertSucceeds(
    aliceDb
      .collection("groups")
      .doc("squad_goa_trip")
      .collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Charlie (non-member) cannot read group or send messages
  await assertFails(charlieDb.collection("groups").doc("squad_goa_trip").get());
  await assertFails(
    charlieDb
      .collection("groups")
      .doc("squad_goa_trip")
      .collection("messages")
      .doc("msg_hack")
      .set({
        groupId: "squad_goa_trip",
        senderId: CHARLIE_UID,
        senderName: "Charlie",
        text: "Intruder",
        messageType: "TEXT",
        memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
        createdAt: pastDate(500),
      })
  );
});

test("Trips subcollection supports multi-city meetup save and locks COMPLETED terminal state", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("trips").doc("trip_1").set({
      title: "Delhi-Bihar-Goa Central Meetup",
      originSummaries: ["New Delhi", "Patna, Bihar", "Panaji, Goa"],
      meetupPlaceName: "Nagpur, Maharashtra",
      meetupLat: 21.1458,
      meetupLng: 79.0882,
      avgDistanceKm: 825.4,
      aiRationale: "Nagpur minimizes combined travel time with direct rail and air links.",
      status: "PLANNED",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("trips").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("trips").get()
  );

  // Transition to COMPLETED succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("trips").doc("trip_1").update({
      status: "COMPLETED",
      updatedAt: pastDate(1000),
    })
  );

  // Further updates after COMPLETED are rejected (Terminal State Locking)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("trips").doc("trip_1").update({
      title: "Reopened Trip",
      updatedAt: pastDate(500),
    })
  );
});

test("Devices subcollection syncs owned devices, remote ring requests, and blocks cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);
  const token = "a1b2c3d4e5f60718293a4b5c";

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("pixel_9_pro").set({
      ownerUid: ALICE_UID,
      deviceId: "pixel_9_pro",
      name: "Alice Pixel 9",
      category: "PHONE",
      deviceToken: token,
      latitude: 28.6139,
      longitude: 77.209,
      accuracyMeters: 8.5,
      batteryPercent: 72,
      locationSource: "GPS_SATELLITE",
      lostModeEnabled: false,
      lostModeMessage: null,
      ringRequestedAt: 0,
      lastDisconnectedAt: 0,
      lastSeenAt: Date.now() - 2000,
      isOfflineRelayed: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice's second signed-in phone can trigger remote Play Sound & Lost Mode
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("pixel_9_pro").update({
      ringRequestedAt: Date.now(),
      lostModeEnabled: true,
      lostModeMessage: "Call 555-0199 if found",
      updatedAt: pastDate(500),
    })
  );

  // Bob cannot read or ring Alice's devices
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("pixel_9_pro").update({
      ringRequestedAt: Date.now(),
      updatedAt: pastDate(200),
    })
  );
});

test("Anonymous BLE crowd-relay sightings allow signed-in relayer upload and token-scoped owner retrieval without root scraping", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const token = "f0e1d2c3b4a5968778695a4b";

  // Root ble_sightings collection cannot be scraped/listed
  await assertFails(bobDb.collection("ble_sightings").get());

  // Passing stranger (Bob) uploads an anonymous BLE sighting for Alice's rotating token
  await assertSucceeds(
    bobDb.collection("ble_sightings").doc(token).collection("reports").doc("sight_1").set({
      reporterUid: BOB_UID,
      deviceToken: token,
      latitude: 28.621,
      longitude: 77.214,
      accuracyMeters: 22.0,
      rssiDbm: -68,
      reportedAt: pastDate(1000),
    })
  );

  // Spoofing reporterUid fails
  await assertFails(
    bobDb.collection("ble_sightings").doc(token).collection("reports").doc("sight_spoof").set({
      reporterUid: ALICE_UID,
      deviceToken: token,
      latitude: 28.621,
      longitude: 77.214,
      accuracyMeters: 22.0,
      rssiDbm: -68,
      reportedAt: pastDate(1000),
    })
  );

  // Owner (Alice) fetches capped sighting reports for her known device token and cleans up
  await assertSucceeds(
    aliceDb.collection("ble_sightings").doc(token).collection("reports").limit(10).get()
  );
  await assertFails(
    aliceDb.collection("ble_sightings").doc(token).collection("reports").limit(50).get()
  );
  await assertSucceeds(
    aliceDb.collection("ble_sightings").doc(token).collection("reports").doc("sight_1").delete()
  );
});

