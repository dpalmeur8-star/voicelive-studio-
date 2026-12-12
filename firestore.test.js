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

test("Unauthenticated user cannot read or write translations or docAnalyses", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/translations`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/translations`).doc("tr_1").set({
      userId: ALICE_UID,
      sourceText: "Bonjour",
      translatedText: "Hello",
      sourceLangCode: "fr",
      targetLangCode: "en",
      mode: "LIVE",
      favorite: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/docAnalyses`).get());
});

test("Authenticated owner can create, list, toggle favorite, and delete translation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("translations").doc("tr_1").set({
      userId: ALICE_UID,
      sourceText: "Où est la gare ?",
      translatedText: "Where is the train station?",
      sourceLangCode: "fr",
      targetLangCode: "en",
      mode: "LIVE",
      favorite: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List matches FirestoreRepository.observeTranslations(uid)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("translations").get()
  );

  // Partial update on favorite + updatedAt succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("translations").doc("tr_1").update({
      favorite: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable field mutation (sourceText or createdAt or ghost field)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("translations").doc("tr_1").update({
      sourceText: "Tampered",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId 'id' inside payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("translations").doc("tr_2").set({
      id: "tr_2",
      userId: ALICE_UID,
      sourceText: "Salut",
      translatedText: "Hi",
      sourceLangCode: "fr",
      targetLangCode: "en",
      mode: "LIVE",
      favorite: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("translations").doc("tr_3").set({
      userId: ALICE_UID,
      sourceText: "Salut",
      translatedText: "Hi",
      sourceLangCode: "fr",
      targetLangCode: "en",
      mode: "LIVE",
      favorite: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("translations").doc("tr_1").delete()
  );
});

test("Cross-user access is strictly denied", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection(`users/${BOB_UID}/translations`).doc("bob_tr").set({
      userId: BOB_UID,
      sourceText: "Privé",
      translatedText: "Private",
      sourceLangCode: "fr",
      targetLangCode: "en",
      mode: "LIVE",
      favorite: false,
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/translations`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/translations`).doc("bob_tr").get());
  await assertFails(
    aliceDb.collection(`users/${BOB_UID}/translations`).doc("bob_tr").update({
      favorite: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can create and delete docAnalyses", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("docAnalyses").doc("doc_1").set({
      userId: ALICE_UID,
      fileName: "contrat.pdf",
      mimeType: "application/pdf",
      targetLangCode: "en",
      summary: "Résumé clé.",
      translatedSummary: "Key summary.",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("docAnalyses").get()
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("docAnalyses").doc("doc_1").update({
      summary: "Changed",
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("docAnalyses").doc("doc_1").delete()
  );
});
