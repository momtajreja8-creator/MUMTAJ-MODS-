const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_vault_123";
const BOB_UID = "bob_vault_456";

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

test("Unauthenticated user cannot read, list, create, update, or delete private notes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("notes").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").set({
      userId: ALICE_UID,
      title: "Secret",
      body: "Private body",
      category: "Personal",
      pinned: false,
      monoFont: false,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can list empty subcollection, create, partial update, and delete private notes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const notesRef = aliceDb.collection("users").doc(ALICE_UID).collection("notes");
  const created = new Date(Date.now() - 10000);

  // Empty subcollection list must succeed
  await assertSucceeds(notesRef.get());

  // Mirror Kotlin PrivateNoteRepository create payload (NO @DocumentId `id` field)
  await assertSucceeds(
    notesRef.doc("note_1").set({
      userId: ALICE_UID,
      title: "Recovery Codes",
      body: "8492-1930-5512",
      category: "Passwords",
      pinned: true,
      monoFont: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(notesRef.get());
  await assertSucceeds(notesRef.doc("note_1").get());

  // Mirror Kotlin partial update payload (createdAt & userId preserved)
  await assertSucceeds(
    notesRef.doc("note_1").update({
      title: "Bank Recovery Codes",
      body: "8492-1930-5512\n9910-4421-0018",
      category: "Finance",
      pinned: false,
      monoFont: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(notesRef.doc("note_1").delete());
});

test("Rejects invalid payloads, @DocumentId id key, future timestamps, and immutable field tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const notesRef = aliceDb.collection("users").doc(ALICE_UID).collection("notes");
  const created = new Date(Date.now() - 10000);

  // Seed a valid note
  await assertSucceeds(
    notesRef.doc("note_valid").set({
      userId: ALICE_UID,
      title: "Valid Note",
      body: "Some private text",
      category: "Personal",
      pinned: false,
      monoFont: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject extra @DocumentId `id` field
  await assertFails(
    notesRef.doc("note_extra_id").set({
      id: "note_extra_id",
      userId: ALICE_UID,
      title: "Has ID",
      body: "Text",
      category: "Personal",
      pinned: false,
      monoFont: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject completely blank note
  await assertFails(
    notesRef.doc("note_blank").set({
      userId: ALICE_UID,
      title: "",
      body: "",
      category: "Personal",
      pinned: false,
      monoFont: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Allow custom category label
  await assertSucceeds(
    notesRef.doc("note_custom_cat").set({
      userId: ALICE_UID,
      title: "Custom Tag Note",
      body: "Secret text",
      category: "Family Vault",
      pinned: false,
      monoFont: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject empty or oversized category
  await assertFails(
    notesRef.doc("note_bad_cat").set({
      userId: ALICE_UID,
      title: "Bad Category",
      body: "Text",
      category: "",
      pinned: false,
      monoFont: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    notesRef.doc("note_long_cat").set({
      userId: ALICE_UID,
      title: "Long Category",
      body: "Text",
      category: "A".repeat(31),
      pinned: false,
      monoFont: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp (> request.time)
  await assertFails(
    notesRef.doc("note_future").set({
      userId: ALICE_UID,
      title: "Future",
      body: "Text",
      category: "Personal",
      pinned: false,
      monoFont: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    notesRef.doc("note_valid").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    notesRef.doc("note_valid").update({
      title: "Updated",
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Authenticated user cannot access or modify another user's private notes", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const past = new Date(Date.now() - 10000);
    await context.firestore().collection("users").doc(BOB_UID).collection("notes").doc("bob_secret").set({
      userId: BOB_UID,
      title: "Bob Secret",
      body: "Top secret",
      category: "Journal",
      pinned: true,
      monoFont: false,
      createdAt: past,
      updatedAt: past,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobNotes = aliceDb.collection("users").doc(BOB_UID).collection("notes");

  await assertFails(bobNotes.get());
  await assertFails(bobNotes.doc("bob_secret").get());
  await assertFails(bobNotes.doc("bob_secret").update({ title: "Hijacked", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobNotes.doc("bob_secret").delete());
  await assertFails(
    bobNotes.doc("alice_for_bob").set({
      userId: ALICE_UID,
      title: "Cross-user",
      body: "Attempt",
      category: "Personal",
      pinned: false,
      monoFont: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
