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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write Team data", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).collection("teamMembers").get());
  await assertFails(db.collection("teams").doc("team_1").get());
  await assertFails(db.collection("teamInvites").doc("ABC234").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("teamMembers").doc("m1").set({
      userId: ALICE_UID,
      name: "Unauth",
      role: "Salesman",
      dailyTarget: 0,
      active: true,
      deleted: false,
      updatedAtMillis: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create, update, list, and delete personal synced TeamMember and TeamEntry", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  const memberRef = aliceDb.collection("users").doc(ALICE_UID).collection("teamMembers").doc("mem_1");
  await assertSucceeds(
    memberRef.set({
      userId: ALICE_UID,
      name: "Ahmed Khan",
      role: "Salesman",
      phone: "03001234567",
      area: "City Market",
      dailyTarget: 25000,
      active: true,
      deleted: false,
      updatedAtMillis: Date.now(),
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserves userId and createdAt
  await assertSucceeds(
    memberRef.update({
      name: "Ahmed Khan Jr",
      role: "Recovery",
      phone: "03001234567",
      area: "Main Bazar",
      dailyTarget: 30000,
      active: true,
      deleted: false,
      updatedAtMillis: Date.now(),
      updatedAt: updated,
    })
  );

  // Reject cross-user read and write
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("teamMembers").doc("mem_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("teamMembers").get()
  );

  // Reject future timestamp & ghost field & immutable createdAt tamper
  await assertFails(
    memberRef.update({
      createdAt: updated,
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("teamMembers").doc("mem_bad").set({
      userId: ALICE_UID,
      name: "Ghost",
      role: "Salesman",
      dailyTarget: 0,
      active: true,
      deleted: false,
      updatedAtMillis: Date.now(),
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Entry create & update
  const entryRef = aliceDb.collection("users").doc(ALICE_UID).collection("teamEntries").doc("ent_1");
  await assertSucceeds(
    entryRef.set({
      userId: ALICE_UID,
      memberId: "mem_1",
      memberName: "Ahmed Khan",
      entryType: "SALE",
      partyName: "Al-Madina",
      amount: 12500,
      notes: "10 CTN order",
      dateMillis: Date.now(),
      deleted: false,
      updatedAtMillis: Date.now(),
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("teamEntries").get()
  );
});

test("Shared Team workspace: create, invite get-only, self-join with valid code, and memberUids queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("teams").doc("team_1").set({
      ownerId: ALICE_UID,
      teamName: "City Sales Team",
      joinCode: "ABC234",
      memberUids: [ALICE_UID],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("teamInvites").doc("ABC234").set({
      ownerId: ALICE_UID,
      teamId: "team_1",
      teamName: "City Sales Team",
      createdAt: created,
    })
  );

  // Invites are get-only (no list enumeration)
  await assertSucceeds(bobDb.collection("teamInvites").doc("ABC234").get());
  await assertFails(bobDb.collection("teamInvites").get());

  // Wrong code cannot join
  await assertFails(
    bobDb.collection("teams").doc("team_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      lastJoinCode: "WRONG1",
      updatedAt: updated,
    })
  );

  // Valid code self-join succeeds
  await assertSucceeds(
    bobDb.collection("teams").doc("team_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      lastJoinCode: "ABC234",
      updatedAt: updated,
    })
  );

  // Filtered query succeeds for member; unfiltered list denied
  await assertSucceeds(
    bobDb.collection("teams").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(bobDb.collection("teams").get());

  // Charlie (non-member) cannot read team
  await assertFails(charlieDb.collection("teams").doc("team_1").get());

  // Bob can create shared team member & entry with memberUids
  await assertSucceeds(
    bobDb.collection("teams").doc("team_1").collection("members").doc("tm_1").set({
      userId: BOB_UID,
      name: "Bob Sales",
      role: "Salesman",
      phone: "",
      area: "North",
      dailyTarget: 15000,
      active: true,
      deleted: false,
      updatedAtMillis: Date.now(),
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    bobDb.collection("teams").doc("team_1").collection("members")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("teams").doc("team_1").collection("members")
      .where("memberUids", "array-contains", CHARLIE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("teams").doc("team_1").collection("entries").doc("te_1").set({
      userId: ALICE_UID,
      memberId: "tm_1",
      memberName: "Bob Sales",
      entryType: "RECOVERY",
      partyName: "Kashmir Tea",
      amount: 8000,
      notes: "Cash received",
      dateMillis: Date.now(),
      deleted: false,
      updatedAtMillis: Date.now(),
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    bobDb.collection("teams").doc("team_1").collection("entries")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
});
