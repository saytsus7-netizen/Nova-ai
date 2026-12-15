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

test("Unauthenticated user cannot read or write profiles or records", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("records").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("records").doc("rec_1").set({
      userId: ALICE_UID,
      department: "chat",
      prompt: "Hi",
      answer: "Hello",
      trace: ["A1:draft"],
      hasWarning: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can create and update their profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      autoRead: false,
      voiceLang: "en-US",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      autoRead: true,
      voiceLang: "hi-IN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field on profile
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Authenticated owner can create, list, update, and delete Nova records", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("records").doc("rec_1").set({
      userId: ALICE_UID,
      department: "app",
      prompt: "Build a tip calculator",
      answer: "Your app is ready.",
      trace: ["A1:requirements", "A4:code", "A5:ok"],
      hasWarning: false,
      artifactTitle: "Tip Calculator",
      artifactHtml: "<html><body><h1>Tip</h1></body></html>",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("records").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("records").doc("rec_1").update({
      answer: "Updated answer",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId 'id' field in payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("records").doc("rec_2").set({
      id: "rec_2",
      userId: ALICE_UID,
      department: "chat",
      prompt: "Hello",
      answer: "Hi",
      trace: ["A1:draft"],
      hasWarning: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid department
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("records").doc("rec_3").set({
      userId: ALICE_UID,
      department: "unknown",
      prompt: "Hello",
      answer: "Hi",
      trace: [],
      hasWarning: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("records").doc("rec_4").set({
      userId: ALICE_UID,
      department: "chat",
      prompt: "Hello",
      answer: "Hi",
      trace: [],
      hasWarning: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("records").doc("rec_1").delete()
  );
});

test("Cross-user access is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(BOB_UID).collection("records").doc("bob_rec").set({
      userId: BOB_UID,
      department: "chat",
      prompt: "Secret",
      answer: "Private",
      trace: ["A1:draft"],
      hasWarning: false,
      createdAt: new Date(Date.now() - 5000),
      updatedAt: new Date(Date.now() - 5000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("records").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("records").doc("bob_rec").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("records").doc("bob_rec").delete());
});
