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

test("Unauthenticated users cannot read or write any SportSky collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Anon",
      themeMode: "LIGHT",
      timezoneMode: "DEVICE",
      notificationsEnabled: true,
      soundEnabled: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("favorite_leagues").get()
  );
});

test("Authenticated owner: UserProfile create, partial preference update, and immutable/ghost guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Fan",
      photoUrl: "https://example.com/alice.png",
      themeMode: "LIGHT",
      timezoneMode: "DEVICE",
      notificationsEnabled: true,
      soundEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial preference update matching SportSkyCloudRepository.syncPreferencesToCloud
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "DARK",
      timezoneMode: "ADDIS_ABABA",
      notificationsEnabled: false,
      soundEnabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject modifying immutable createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / role escalation / future timestamp / invalid enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "INVALID_THEME",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "LIGHT",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user isolation: Alice cannot read, list, or modify Bob's profile, private PII, or favorite leagues", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const past = new Date(Date.now() - 10000);
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      themeMode: "LIGHT",
      timezoneMode: "DEVICE",
      notificationsEnabled: true,
      soundEnabled: true,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("users").doc(BOB_UID).collection("private").doc("account").set({
      userId: BOB_UID,
      email: "bob@example.com",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("users").doc(BOB_UID).collection("favorite_leagues").doc("eng_1").set({
      userId: BOB_UID,
      leagueName: "Premier League",
      leagueSlug: "eng.1",
      createdAt: past,
      updatedAt: past,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).update({ displayName: "Hacked" }));
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("private").doc("account").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("favorite_leagues").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("favorite_leagues").doc("eng_1").delete());
});

test("Authenticated owner: isolated private PII doc and favorite_leagues CRUD & empty subcollection list", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Empty subcollection list must succeed without reading existing().userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorite_leagues").get()
  );

  // Private PII doc
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("account").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      createdAt: past,
      updatedAt: past,
    })
  );
  // Reject arbitrary docId in private collection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("other").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Favorite league create without @DocumentId `id` field
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorite_leagues").doc("premier_league").set({
      userId: ALICE_UID,
      leagueName: "Premier League",
      leagueSlug: "eng.1",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject `@DocumentId` `id` inside map payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorite_leagues").doc("la_liga").set({
      id: "la_liga",
      userId: ALICE_UID,
      leagueName: "La Liga",
      createdAt: past,
      updatedAt: past,
    })
  );

  // List & delete owned favorite league succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorite_leagues").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorite_leagues").doc("premier_league").delete()
  );
});
