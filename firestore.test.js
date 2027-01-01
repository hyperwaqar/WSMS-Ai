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

test("Unauthenticated user cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("conversations").doc("c1").set({
      title: "Hello",
      languageCode: "en",
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can manage profile, conversations, messages, and image prompts", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const nowish = new Date(Date.now() - 1000);

  // User profile create & partial update
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Waqar User",
      preferredLanguage: "ur",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "pa-PK",
      updatedAt: nowish,
    })
  );

  // Conversation create, list, update
  const convRef = db
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv_1");
  await assertSucceeds(
    convRef.set({
      title: "Urdu Poetry Chat",
      languageCode: "ur",
      lastMessagePreview: "Assalam-o-Alaikum",
      messageCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertSucceeds(
    convRef.update({
      lastMessagePreview: "Walaikum Assalam!",
      messageCount: 2,
      updatedAt: nowish,
    })
  );

  // Message create, list, update
  const msgRef = convRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      role: "user",
      text: "آپ کیسے ہیں؟",
      languageCode: "ur",
      hasAttachment: false,
      source: "chat",
      createdAt: past,
    })
  );
  await assertSucceeds(convRef.collection("messages").get());
  await assertSucceeds(
    msgRef.update({
      text: "آپ کیسے ہیں؟ شکریہ",
    })
  );

  // Image prompt create, list, delete
  const imgRef = db
    .collection("users")
    .doc(ALICE_UID)
    .collection("image_prompts")
    .doc("img_1");
  await assertSucceeds(
    imgRef.set({
      prompt: "Futuristic Lahore at night with emerald neon glow",
      style: "Cinematic",
      aspectRatio: "1:1",
      createdAt: past,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).collection("image_prompts").get()
  );
  await assertFails(imgRef.update({ prompt: "Tampered" }));
  await assertSucceeds(imgRef.delete());
});

test("Cross-user access, ghost fields, future timestamps, and invalid schemas fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const future = new Date(Date.now() + 60000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("alice_conv")
      .set({
        title: "Private",
        languageCode: "en",
        lastMessagePreview: "Secret",
        messageCount: 1,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Bob cannot read or mutate Alice's conversation
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("alice_conv")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("alice_conv")
      .update({ title: "Hijacked", updatedAt: past })
  );

  // Reject ghost field `id` or `isAdmin`
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("bad_conv")
      .set({
        id: "bad_conv",
        title: "Bad",
        languageCode: "en",
        lastMessagePreview: "",
        messageCount: 0,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("image_prompts")
      .doc("bad_ts")
      .set({
        prompt: "Future prompt",
        style: "Realistic",
        aspectRatio: "16:9",
        createdAt: future,
      })
  );

  // Reject immutable createdAt edit
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("alice_conv")
      .update({
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject invalid role on message
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("alice_conv")
      .collection("messages")
      .doc("bad_msg")
      .set({
        role: "admin",
        text: "Spoof",
        languageCode: "en",
        hasAttachment: false,
        source: "chat",
        createdAt: past,
      })
  );
});
