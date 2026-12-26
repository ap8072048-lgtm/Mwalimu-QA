const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const LEARNER_UID = "learner_amina_01";
const TUTOR_UID = "tutor_juma_02";
const OUTSIDER_UID = "outsider_ali_03";
const CONV_ID = [LEARNER_UID, TUTOR_UID].sort().join("_");

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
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

async function seedConversation() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(20000);
    await db.collection("conversations").doc(CONV_ID).set({
      participantUids: [LEARNER_UID, TUTOR_UID].sort(),
      participantNames: {
        [LEARNER_UID]: "Amina Hassan",
        [TUTOR_UID]: "Mwalimu Juma",
      },
      participantRoles: {
        [LEARNER_UID]: "learner",
        [TUTOR_UID]: "tutor",
      },
      subjectTag: "Mathematics",
      status: "open",
      unreadCounts: {
        [LEARNER_UID]: 0,
        [TUTOR_UID]: 0,
      },
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: "",
      lastMessageDeleted: false,
      lastMessageAt: ts,
      createdAt: ts,
      updatedAt: ts,
    });
  });
}

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").where("role", "==", "tutor").get());
  await assertFails(unauth.collection("users").doc(LEARNER_UID).collection("bookmarks").get());
  await assertFails(unauth.collection("reports").where("reporterId", "==", LEARNER_UID).get());
  await assertFails(unauth.collection("conversations").where("participantUids", "array-contains", LEARNER_UID).get());
});

test("User profiles support officeHours & availableNow while keeping PII isolated", async () => {
  const tutorDb = testEnv.authenticatedContext(TUTOR_UID).firestore();
  const learnerDb = testEnv.authenticatedContext(LEARNER_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    tutorDb.collection("users").doc(TUTOR_UID).set({
      uid: TUTOR_UID,
      displayName: "Mwalimu Juma",
      role: "tutor",
      subject: "Mathematics",
      school: "Ben Bella Secondary",
      bio: "NECTA Form 4 prep",
      officeHours: "Mon-Fri 4:00-8:00 PM",
      availableNow: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    tutorDb.collection("users").doc(TUTOR_UID).update({
      availableNow: false,
      officeHours: "Sat 10:00 AM-2:00 PM",
      updatedAt: pastDate(1000),
    })
  );

  // Reject ghost email on public profile
  await assertFails(
    learnerDb.collection("users").doc(LEARNER_UID).set({
      uid: LEARNER_UID,
      displayName: "Amina",
      role: "learner",
      email: "amina@zanzibar.edu",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Private info strictly owner-only
  await assertSucceeds(
    learnerDb.collection("users").doc(LEARNER_UID).collection("private").doc("info").set({
      uid: LEARNER_UID,
      email: "amina@zanzibar.edu",
      updatedAt: ts,
    })
  );
  await assertFails(
    tutorDb.collection("users").doc(LEARNER_UID).collection("private").doc("info").get()
  );
});

test("Bookmarks, blocked users, and safety reports enforce strict owner isolation", async () => {
  const learnerDb = testEnv.authenticatedContext(LEARNER_UID).firestore();
  const tutorDb = testEnv.authenticatedContext(TUTOR_UID).firestore();
  const ts = pastDate(5000);

  // Bookmark create/list/delete by owner
  const bmRef = learnerDb.collection("users").doc(LEARNER_UID).collection("bookmarks").doc("bm_1");
  await assertSucceeds(
    bmRef.set({
      userId: LEARNER_UID,
      conversationId: CONV_ID,
      messageId: "msg_1",
      otherUserName: "Mwalimu Juma",
      subjectTag: "Physics",
      senderName: "Mwalimu Juma",
      messageType: "text",
      text: "F = m * a",
      createdAt: ts,
    })
  );
  await assertSucceeds(learnerDb.collection("users").doc(LEARNER_UID).collection("bookmarks").get());
  await assertFails(tutorDb.collection("users").doc(LEARNER_UID).collection("bookmarks").get());
  await assertSucceeds(bmRef.delete());

  // Block create/list/delete by owner
  const blkRef = learnerDb.collection("users").doc(LEARNER_UID).collection("blocked").doc(OUTSIDER_UID);
  await assertSucceeds(
    blkRef.set({
      userId: LEARNER_UID,
      blockedUid: OUTSIDER_UID,
      blockedName: "Spammer",
      createdAt: ts,
    })
  );
  await assertFails(tutorDb.collection("users").doc(LEARNER_UID).collection("blocked").get());
  // Cannot block self
  await assertFails(
    learnerDb.collection("users").doc(LEARNER_UID).collection("blocked").doc(LEARNER_UID).set({
      userId: LEARNER_UID,
      blockedUid: LEARNER_UID,
      createdAt: ts,
    })
  );
  await assertSucceeds(blkRef.delete());

  // Safety report create & read own report only
  const repRef = learnerDb.collection("reports").doc("rep_1");
  await assertSucceeds(
    repRef.set({
      reporterId: LEARNER_UID,
      reportedUid: OUTSIDER_UID,
      reportedName: "Spammer",
      conversationId: CONV_ID,
      reason: "Inappropriate content",
      details: "Sent unrelated messages",
      createdAt: ts,
    })
  );
  await assertSucceeds(learnerDb.collection("reports").where("reporterId", "==", LEARNER_UID).get());
  await assertFails(tutorDb.collection("reports").doc("rep_1").get());
  await assertFails(tutorDb.collection("reports").get());
});

test("Conversations support status (open/solved), pinning, unreadCounts, and lastReadAt", async () => {
  await seedConversation();
  const learnerDb = testEnv.authenticatedContext(LEARNER_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();

  await assertSucceeds(
    learnerDb.collection("conversations").doc(CONV_ID).update({
      status: "solved",
      pinnedMessageId: "msg_best",
      pinnedMessageText: "Factor as (x - 2)(x - 3) = 0",
      pinnedMessageSender: "Mwalimu Juma",
      unreadCounts: { [LEARNER_UID]: 0, [TUTOR_UID]: 1 },
      lastReadAt: { [LEARNER_UID]: pastDate(1000) },
      updatedAt: pastDate(1000),
    })
  );

  // Invalid status rejected
  await assertFails(
    learnerDb.collection("conversations").doc(CONV_ID).update({
      status: "hacked_status",
      updatedAt: pastDate(800),
    })
  );

  // Outsider denied
  await assertFails(
    outsiderDb.collection("conversations").doc(CONV_ID).update({
      status: "open",
      updatedAt: pastDate(700),
    })
  );
});

test("Messages support replies, reactions by either participant, edit, soft-delete, and hard-delete", async () => {
  await seedConversation();
  const learnerDb = testEnv.authenticatedContext(LEARNER_UID).firestore();
  const tutorDb = testEnv.authenticatedContext(TUTOR_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const participants = [LEARNER_UID, TUTOR_UID].sort();
  const ts = pastDate(8000);

  const msgRef = learnerDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      conversationId: CONV_ID,
      senderId: LEARNER_UID,
      senderName: "Amina Hassan",
      participantUids: participants,
      messageType: "text",
      text: "Can you explain question 3?",
      replyToMessageId: "msg_prev",
      replyToSenderName: "Mwalimu Juma",
      replyToPreview: "Try quadratic formula",
      replyToType: "text",
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Tutor (non-sender participant) CAN react with emoji
  await assertSucceeds(
    tutorDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_1").update({
      reactions: { [TUTOR_UID]: "👍" },
      updatedAt: pastDate(4000),
    })
  );

  // Tutor CANNOT edit learner's text
  await assertFails(
    tutorDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_1").update({
      text: "Tampered",
      edited: true,
      updatedAt: pastDate(3000),
    })
  );

  // Outsider CANNOT react
  await assertFails(
    outsiderDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_1").update({
      reactions: { [OUTSIDER_UID]: "❓" },
      updatedAt: pastDate(2500),
    })
  );

  // Sender can edit own message
  await assertSucceeds(
    msgRef.update({
      text: "Can you explain question 3b?",
      edited: true,
      updatedAt: pastDate(2000),
    })
  );

  // Sender can soft-delete & wipe media/reactions
  await assertSucceeds(
    msgRef.set({
      conversationId: CONV_ID,
      senderId: LEARNER_UID,
      senderName: "Amina Hassan",
      participantUids: participants,
      messageType: "text",
      text: "",
      edited: false,
      deleted: true,
      createdAt: ts,
      updatedAt: pastDate(1000),
    })
  );

  // Cannot react to a deleted message
  await assertFails(
    tutorDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_1").update({
      reactions: { [TUTOR_UID]: "✅" },
      updatedAt: pastDate(500),
    })
  );

  // Sender can hard-delete own message
  await assertSucceeds(msgRef.delete());
});
