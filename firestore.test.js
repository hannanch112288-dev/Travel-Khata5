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

test("Unauthenticated users cannot read or write Team, Party, or Transaction data", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).collection("teamMembers").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("parties").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(db.collection("teams").doc("team_1").get());
  await assertFails(db.collection("teamInvites").doc("ABC234").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("parties").doc("p1").set({
      userId: ALICE_UID,
      name: "Unauth Shop",
      partyType: "Retailer",
      openingBalance: 0,
      currentBalance: 0,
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

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("teamMembers").doc("mem_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("teamMembers").get());
  await assertFails(memberRef.update({ createdAt: updated, updatedAt: updated }));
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
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("teamEntries").get());
});

test("Shared Team workspace: real-time Party and Transaction sync with memberUids isolation", async () => {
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

  // Invites are get-only
  await assertSucceeds(bobDb.collection("teamInvites").doc("ABC234").get());
  await assertFails(bobDb.collection("teamInvites").get());

  // Valid code self-join succeeds
  await assertSucceeds(
    bobDb.collection("teams").doc("team_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      lastJoinCode: "ABC234",
      updatedAt: updated,
    })
  );

  // Shared Party (customer account) create, read, update, and cross-team denial
  const partyRef = aliceDb.collection("teams").doc("team_1").collection("parties").doc("party_1");
  await assertSucceeds(
    partyRef.set({
      userId: ALICE_UID,
      name: "Rahim Tea Trader",
      phone: "+92 300 1122334",
      address: "Main Tea Market",
      town: "Lahore",
      partyType: "Distributor",
      openingBalance: 10000,
      currentBalance: 15400,
      deleted: false,
      updatedAtMillis: Date.now(),
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    bobDb.collection("teams").doc("team_1").collection("parties")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(bobDb.collection("teams").doc("team_1").collection("parties").get());
  await assertFails(
    charlieDb.collection("teams").doc("team_1").collection("parties")
      .where("memberUids", "array-contains", CHARLIE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("teams").doc("team_1").collection("parties").doc("party_1").update({
      currentBalance: 12000,
      updatedAtMillis: Date.now(),
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: updated,
    })
  );
  await assertFails(
    bobDb.collection("teams").doc("team_1").collection("parties").doc("party_1").update({
      userId: BOB_UID,
      updatedAt: updated,
    })
  );

  // Shared Transaction (invoice + ledger entry) with native items list
  const txRef = bobDb.collection("teams").doc("team_1").collection("transactions").doc("tx_1");
  await assertSucceeds(
    txRef.set({
      userId: BOB_UID,
      partyId: "party_1",
      partyName: "Rahim Tea Trader",
      type: "SALE",
      invoiceNo: "INV-101",
      items: [
        {
          itemId: "item_1",
          itemName: "Travel Chai 950g",
          ctns: 5,
          pkts: 0,
          bdls: 0,
          kgs: 95,
          unit: "Ctn",
          quantity: 5,
          unitPrice: 6800,
          amount: 34000,
        },
      ],
      subtotal: 34000,
      discountAmount: 0,
      taxAmount: 0,
      totalAmount: 34000,
      paidAmount: 20000,
      previousBalance: 15400,
      currentBalance: 29400,
      notes: "Delivered via van",
      dateMillis: Date.now(),
      deleted: false,
      updatedAtMillis: Date.now(),
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("teams").doc("team_1").collection("transactions")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    charlieDb.collection("teams").doc("team_1").collection("transactions")
      .where("memberUids", "array-contains", CHARLIE_UID).get()
  );
  // Reject invalid transaction type
  await assertFails(
    bobDb.collection("teams").doc("team_1").collection("transactions").doc("tx_bad").set({
      userId: BOB_UID,
      type: "HACKED",
      totalAmount: 100,
      paidAmount: 0,
      dateMillis: Date.now(),
      deleted: false,
      updatedAtMillis: Date.now(),
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    })
  );
  // Reject ghost field
  await assertFails(
    bobDb.collection("teams").doc("team_1").collection("transactions").doc("tx_ghost").set({
      userId: BOB_UID,
      type: "SALE",
      totalAmount: 100,
      paidAmount: 0,
      dateMillis: Date.now(),
      deleted: false,
      updatedAtMillis: Date.now(),
      memberUids: [ALICE_UID, BOB_UID],
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  // Reject future timestamp
  await assertFails(
    bobDb.collection("teams").doc("team_1").collection("transactions").doc("tx_future").set({
      userId: BOB_UID,
      type: "SALE",
      totalAmount: 100,
      paidAmount: 0,
      dateMillis: Date.now(),
      deleted: false,
      updatedAtMillis: Date.now(),
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Shared Team workspace: real-time multi-warehouse TeaItem sync with strict validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("teams").doc("team_w1").set({
      ownerId: ALICE_UID,
      teamName: "Warehouse Team",
      joinCode: "WH9901",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  const itemRef = aliceDb.collection("teams").doc("team_w1").collection("teaItems").doc("tea_1");
  await assertSucceeds(
    itemRef.set({
      userId: ALICE_UID,
      serialNo: 1,
      name: "Travel Chai 950g",
      category: "CTN",
      warehouseName: "Main Warehouse",
      ctnWeightKg: 19,
      pktWeightKg: 0.95,
      bdlWeightKg: 4.75,
      pktsPerCtn: 20,
      bdlsPerCtn: 4,
      stockCtns: 40,
      stockPkts: 10,
      stockBdls: 2,
      ctnStockKgs: 760,
      pktStockKgs: 9.5,
      bdlStockKgs: 9.5,
      stockKgs: 779,
      minStockAlert: 10,
      purchasePktRate: 300,
      purchaseCtnRate: 6000,
      salePktRate: 340,
      saleCtnRate: 6800,
      pricePerKg: 357.89,
      deleted: false,
      updatedAtMillis: Date.now(),
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    bobDb.collection("teams").doc("team_w1").collection("teaItems")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(bobDb.collection("teams").doc("team_w1").collection("teaItems").get());
  await assertFails(
    charlieDb.collection("teams").doc("team_w1").collection("teaItems")
      .where("memberUids", "array-contains", CHARLIE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("teams").doc("team_w1").collection("teaItems").doc("tea_1").update({
      stockCtns: 35,
      stockKgs: 684,
      warehouseName: "City Godown",
      updatedAtMillis: Date.now(),
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: updated,
    })
  );
  await assertFails(
    bobDb.collection("teams").doc("team_w1").collection("teaItems").doc("tea_1").update({
      stockCtns: -5,
      updatedAt: updated,
    })
  );
});

