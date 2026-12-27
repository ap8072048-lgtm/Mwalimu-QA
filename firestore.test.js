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
const NEW_LEARNER_UID = "learner_sara_04";
const CONV_ID = [LEARNER_UID, TUTOR_UID].sort().join("_");
const GROUP_ID = "grp_form4_maths";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedConversation() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(20000);
    await db.collection("conversations").doc(CONV_ID).set({
      participantUids: [LEARNER_UID, TUTOR_UID].sort(),
      participantNames: { [LEARNER_UID]: "Amina Hassan", [TUTOR_UID]: "Mwalimu Juma" },
      participantRoles: { [LEARNER_UID]: "learner", [TUTOR_UID]: "tutor" },
      subjectTag: "Mathematics",
      status: "open",
      unreadCounts: { [LEARNER_UID]: 0, [TUTOR_UID]: 0 },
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
  await assertFails(unauth.collection("groupInvites").doc("MTH482").get());
  await assertFails(unauth.collection("conversations").where("participantUids", "array-contains", LEARNER_UID).get());
});

test("User profiles support lastSeenAt, officeHours & availableNow while isolating PII", async () => {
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
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    tutorDb.collection("users").doc(TUTOR_UID).update({
      availableNow: false,
      lastSeenAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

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
  await assertFails(tutorDb.collection("users").doc(LEARNER_UID).collection("bookmarks").get());
  await assertSucceeds(bmRef.delete());

  const blkRef = learnerDb.collection("users").doc(LEARNER_UID).collection("blocked").doc(OUTSIDER_UID);
  await assertSucceeds(
    blkRef.set({ userId: LEARNER_UID, blockedUid: OUTSIDER_UID, blockedName: "Spammer", createdAt: ts })
  );
  await assertFails(tutorDb.collection("users").doc(LEARNER_UID).collection("blocked").get());
  await assertSucceeds(blkRef.delete());

  await assertSucceeds(
    learnerDb.collection("reports").doc("rep_1").set({
      reporterId: LEARNER_UID,
      reportedUid: OUTSIDER_UID,
      reason: "Spam or advertising",
      createdAt: ts,
    })
  );
  await assertFails(tutorDb.collection("reports").doc("rep_1").get());
});

test("Conversations support typing, pin/mute/archive/clear maps, status, and pinned answers", async () => {
  await seedConversation();
  const learnerDb = testEnv.authenticatedContext(LEARNER_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();

  await assertSucceeds(
    learnerDb.collection("conversations").doc(CONV_ID).update({
      status: "solved",
      pinnedBy: { [LEARNER_UID]: true },
      mutedBy: { [LEARNER_UID]: true },
      archivedBy: { [LEARNER_UID]: true },
      typing: { [LEARNER_UID]: pastDate(500) },
      clearedAt: { [LEARNER_UID]: pastDate(500) },
      pinnedMessageId: "msg_best",
      pinnedMessageText: "Factor as (x - 2)(x - 3) = 0",
      pinnedMessageSender: "Mwalimu Juma",
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    outsiderDb.collection("conversations").doc(CONV_ID).update({
      status: "open",
      updatedAt: pastDate(400),
    })
  );
});

test("Study groups support creation, invite code lookup (no list scraping), and self-join", async () => {
  const tutorDb = testEnv.authenticatedContext(TUTOR_UID).firestore();
  const newLearnerDb = testEnv.authenticatedContext(NEW_LEARNER_UID).firestore();
  const ts = pastDate(10000);

  // Tutor creates group with 2 initial members + invite code
  await assertSucceeds(
    tutorDb.collection("conversations").doc(GROUP_ID).set({
      participantUids: [TUTOR_UID, LEARNER_UID],
      participantNames: { [TUTOR_UID]: "Mwalimu Juma", [LEARNER_UID]: "Amina" },
      participantRoles: { [TUTOR_UID]: "tutor", [LEARNER_UID]: "learner" },
      isGroup: true,
      groupName: "Form 4 Maths",
      groupDescription: "Evening revision room",
      adminUids: [TUTOR_UID],
      inviteCode: "MTH482",
      subjectTag: "Mathematics",
      status: "open",
      unreadCounts: { [TUTOR_UID]: 0, [LEARNER_UID]: 0 },
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: "",
      lastMessageDeleted: false,
      lastMessageAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Publish invite code lookup
  await assertSucceeds(
    tutorDb.collection("groupInvites").doc("MTH482").set({
      conversationId: GROUP_ID,
      groupName: "Form 4 Maths",
      subjectTag: "Mathematics",
      adminUid: TUTOR_UID,
      createdAt: ts,
    })
  );

  // Exact lookup succeeds; list scraping fails
  await assertSucceeds(newLearnerDb.collection("groupInvites").doc("MTH482").get());
  await assertFails(newLearnerDb.collection("groupInvites").get());

  // Tutor posts a message before Sara joins
  await assertSucceeds(
    tutorDb.collection("conversations").doc(GROUP_ID).collection("messages").doc("msg_0").set({
      conversationId: GROUP_ID,
      senderId: TUTOR_UID,
      senderName: "Mwalimu Juma",
      participantUids: [TUTOR_UID, LEARNER_UID],
      messageType: "text",
      text: "Welcome to Form 4 Maths!",
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Sara joins the group by appending her own UID
  await assertSucceeds(
    newLearnerDb.collection("conversations").doc(GROUP_ID).update({
      participantUids: [TUTOR_UID, LEARNER_UID, NEW_LEARNER_UID],
      participantNames: {
        [TUTOR_UID]: "Mwalimu Juma",
        [LEARNER_UID]: "Amina",
        [NEW_LEARNER_UID]: "Sara",
      },
      participantRoles: {
        [TUTOR_UID]: "tutor",
        [LEARNER_UID]: "learner",
        [NEW_LEARNER_UID]: "learner",
      },
      unreadCounts: { [TUTOR_UID]: 0, [LEARNER_UID]: 0, [NEW_LEARNER_UID]: 0 },
      lastReadAt: { [NEW_LEARNER_UID]: pastDate(1000) },
      updatedAt: pastDate(1000),
    })
  );

  // Sara can now read earlier group messages via parent membership check
  await assertSucceeds(
    newLearnerDb.collection("conversations").doc(GROUP_ID).collection("messages").get()
  );
  // Sara can react to earlier message
  await assertSucceeds(
    newLearnerDb.collection("conversations").doc(GROUP_ID).collection("messages").doc("msg_0").update({
      reactions: { [NEW_LEARNER_UID]: "👍" },
      updatedAt: pastDate(500),
    })
  );
});

test("Messages support forwarded flag, replies, reactions, edit, soft-delete, and hard-delete", async () => {
  await seedConversation();
  const learnerDb = testEnv.authenticatedContext(LEARNER_UID).firestore();
  const tutorDb = testEnv.authenticatedContext(TUTOR_UID).firestore();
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
      text: "Check https://necta.go.tz for past papers",
      forwarded: true,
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

  await assertSucceeds(
    tutorDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_1").update({
      reactions: { [TUTOR_UID]: "✅" },
      updatedAt: pastDate(4000),
    })
  );

  await assertSucceeds(
    msgRef.update({ text: "Updated text", edited: true, updatedAt: pastDate(2000) })
  );

  await assertSucceeds(
    msgRef.set({
      conversationId: CONV_ID,
      senderId: LEARNER_UID,
      senderName: "Amina Hassan",
      participantUids: participants,
      messageType: "text",
      text: "",
      forwarded: true,
      edited: false,
      deleted: true,
      createdAt: ts,
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(msgRef.delete());
});

test("Messages support file/PDF attachments and polls/quizzes with participant voting", async () => {
  await seedConversation();
  const learnerDb = testEnv.authenticatedContext(LEARNER_UID).firestore();
  const tutorDb = testEnv.authenticatedContext(TUTOR_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const participants = [LEARNER_UID, TUTOR_UID].sort();
  const ts = pastDate(8000);

  // Send PDF file message
  const fileRef = tutorDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_pdf");
  await assertSucceeds(
    fileRef.set({
      conversationId: CONV_ID,
      senderId: TUTOR_UID,
      senderName: "Mwalimu Juma",
      participantUids: participants,
      messageType: "file",
      text: "NECTA 2025 Mock Paper",
      fileData: "JVBERi0xLjQK",
      fileName: "necta_maths_2025.pdf",
      fileMimeType: "application/pdf",
      fileSizeBytes: 12450,
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Soft-deleting file message removes fileData
  await assertSucceeds(
    fileRef.set({
      conversationId: CONV_ID,
      senderId: TUTOR_UID,
      senderName: "Mwalimu Juma",
      participantUids: participants,
      messageType: "file",
      text: "",
      edited: false,
      deleted: true,
      createdAt: ts,
      updatedAt: pastDate(1000),
    })
  );

  // Reject poll with fewer than 2 options
  await assertFails(
    tutorDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_bad_poll").set({
      conversationId: CONV_ID,
      senderId: TUTOR_UID,
      senderName: "Mwalimu Juma",
      participantUids: participants,
      messageType: "poll",
      text: "Bad poll?",
      pollOptions: ["Only one"],
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Create valid quiz poll
  const pollRef = tutorDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_poll");
  await assertSucceeds(
    pollRef.set({
      conversationId: CONV_ID,
      senderId: TUTOR_UID,
      senderName: "Mwalimu Juma",
      participantUids: participants,
      messageType: "poll",
      text: "What is the derivative of x²?",
      pollOptions: ["x", "2x", "x²"],
      pollVotes: {},
      pollCorrectIndex: 1,
      pollExplanation: "Power rule: d/dx(x^n) = n*x^(n-1)",
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Learner can vote once on quiz poll
  await assertSucceeds(
    learnerDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_poll").update({
      pollVotes: { [LEARNER_UID]: 1 },
      updatedAt: pastDate(2000),
    })
  );

  // Learner cannot change their poll answer once they have picked
  await assertFails(
    learnerDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_poll").update({
      pollVotes: { [LEARNER_UID]: 0 },
      updatedAt: pastDate(1500),
    })
  );

  // Outsider cannot vote
  await assertFails(
    outsiderDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_poll").update({
      pollVotes: { [OUTSIDER_UID]: 0 },
      updatedAt: pastDate(1000),
    })
  );
});

test("Chunked documents up to 5 MB support fileChunks subcollection and enforce limits", async () => {
  await seedConversation();
  const learnerDb = testEnv.authenticatedContext(LEARNER_UID).firestore();
  const tutorDb = testEnv.authenticatedContext(TUTOR_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const participants = [LEARNER_UID, TUTOR_UID].sort();
  const ts = pastDate(8000);

  const msgRef = tutorDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_docx");

  // Upload chunks before creating the message doc
  await assertSucceeds(
    msgRef.collection("fileChunks").doc("0").set({
      chunkIndex: 0,
      data: "UEsDBBQAAAAI",
      senderId: TUTOR_UID,
      participantUids: participants,
    })
  );
  await assertSucceeds(
    msgRef.collection("fileChunks").doc("1").set({
      chunkIndex: 1,
      data: "AAAAABJRU5ErkJggg==",
      senderId: TUTOR_UID,
      participantUids: participants,
    })
  );

  // Outsider cannot create or read chunks
  await assertFails(
    outsiderDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_docx").collection("fileChunks").doc("0").get()
  );
  await assertFails(
    outsiderDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_docx").collection("fileChunks").get()
  );
  await assertFails(
    outsiderDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_docx").collection("fileChunks").doc("2").set({
      chunkIndex: 2,
      data: "AAAA",
      senderId: OUTSIDER_UID,
      participantUids: participants,
    })
  );

  // Create chunked .docx message (no inline fileData)
  await assertSucceeds(
    msgRef.set({
      conversationId: CONV_ID,
      senderId: TUTOR_UID,
      senderName: "Mwalimu Juma",
      participantUids: participants,
      messageType: "file",
      text: "Chemistry syllabus notes",
      fileChunkCount: 2,
      fileName: "chemistry_syllabus.docx",
      fileMimeType: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
      fileSizeBytes: 512000,
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Participant can read chunks
  await assertSucceeds(
    learnerDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_docx").collection("fileChunks").get()
  );

  // Reject oversized file (> 5 MB)
  await assertFails(
    tutorDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_too_big").set({
      conversationId: CONV_ID,
      senderId: TUTOR_UID,
      senderName: "Mwalimu Juma",
      participantUids: participants,
      messageType: "file",
      text: "",
      fileChunkCount: 20,
      fileName: "huge_archive.zip",
      fileMimeType: "application/zip",
      fileSizeBytes: 5242881,
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject file message missing both fileData and fileChunkCount
  await assertFails(
    tutorDb.collection("conversations").doc(CONV_ID).collection("messages").doc("msg_empty_file").set({
      conversationId: CONV_ID,
      senderId: TUTOR_UID,
      senderName: "Mwalimu Juma",
      participantUids: participants,
      messageType: "file",
      text: "",
      fileName: "missing_payload.xlsx",
      fileMimeType: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
      fileSizeBytes: 1000,
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Soft-deleting chunked file strips fileChunkCount and sender can delete chunks
  await assertSucceeds(
    msgRef.set({
      conversationId: CONV_ID,
      senderId: TUTOR_UID,
      senderName: "Mwalimu Juma",
      participantUids: participants,
      messageType: "file",
      text: "",
      edited: false,
      deleted: true,
      createdAt: ts,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(msgRef.collection("fileChunks").doc("0").delete());
  await assertSucceeds(msgRef.collection("fileChunks").doc("1").delete());
});

test("Multi-user concurrent dot-notation reactions and pollVotes preserve everyone's updates", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(15000);
    await db.collection("conversations").doc(GROUP_ID).set({
      participantUids: [TUTOR_UID, LEARNER_UID, NEW_LEARNER_UID],
      participantNames: {
        [TUTOR_UID]: "Mwalimu Juma",
        [LEARNER_UID]: "Amina",
        [NEW_LEARNER_UID]: "Sara",
      },
      participantRoles: {
        [TUTOR_UID]: "tutor",
        [LEARNER_UID]: "learner",
        [NEW_LEARNER_UID]: "learner",
      },
      isGroup: true,
      groupName: "Form 4 Chemistry",
      adminUids: [TUTOR_UID],
      inviteCode: "CHM101",
      subjectTag: "Chemistry",
      status: "open",
      unreadCounts: { [TUTOR_UID]: 0, [LEARNER_UID]: 0, [NEW_LEARNER_UID]: 0 },
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: "",
      lastMessageDeleted: false,
      lastMessageAt: ts,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("conversations").doc(GROUP_ID).collection("messages").doc("poll_multi").set({
      conversationId: GROUP_ID,
      senderId: TUTOR_UID,
      senderName: "Mwalimu Juma",
      participantUids: [TUTOR_UID, LEARNER_UID, NEW_LEARNER_UID],
      messageType: "poll",
      text: "What is the symbol for Sodium?",
      pollOptions: ["So", "Na", "Sd"],
      pollVotes: {},
      reactions: {},
      edited: false,
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const learnerDb = testEnv.authenticatedContext(LEARNER_UID).firestore();
  const saraDb = testEnv.authenticatedContext(NEW_LEARNER_UID).firestore();

  // Dot-notation reactions from two different members
  await assertSucceeds(
    learnerDb.collection("conversations").doc(GROUP_ID).collection("messages").doc("poll_multi").update({
      [`reactions.${LEARNER_UID}`]: "🔥",
      updatedAt: pastDate(3000),
    })
  );
  await assertSucceeds(
    saraDb.collection("conversations").doc(GROUP_ID).collection("messages").doc("poll_multi").update({
      [`reactions.${NEW_LEARNER_UID}`]: "👍",
      updatedAt: pastDate(2000),
    })
  );

  // Dot-notation poll votes from two different members
  await assertSucceeds(
    learnerDb.collection("conversations").doc(GROUP_ID).collection("messages").doc("poll_multi").update({
      [`pollVotes.${LEARNER_UID}`]: 1,
      updatedAt: pastDate(1500),
    })
  );
  await assertSucceeds(
    saraDb.collection("conversations").doc(GROUP_ID).collection("messages").doc("poll_multi").update({
      [`pollVotes.${NEW_LEARNER_UID}`]: 1,
      updatedAt: pastDate(1000),
    })
  );

  const snap = await learnerDb.collection("conversations").doc(GROUP_ID).collection("messages").doc("poll_multi").get();
  const data = snap.data();
  if (data.reactions[LEARNER_UID] !== "🔥" || data.reactions[NEW_LEARNER_UID] !== "👍") {
    throw new Error(`Expected both reactions preserved, got: ${JSON.stringify(data.reactions)}`);
  }
  if (data.pollVotes[LEARNER_UID] !== 1 || data.pollVotes[NEW_LEARNER_UID] !== 1) {
    throw new Error(`Expected both poll votes preserved, got: ${JSON.stringify(data.pollVotes)}`);
  }
});

test("Private user doc stores FCM tokens strictly for owner", async () => {
  const learnerDb = testEnv.authenticatedContext(LEARNER_UID).firestore();
  const tutorDb = testEnv.authenticatedContext(TUTOR_UID).firestore();
  const ts = pastDate(3000);

  const privateRef = learnerDb.collection("users").doc(LEARNER_UID).collection("private").doc("info");
  await assertSucceeds(
    privateRef.set({
      uid: LEARNER_UID,
      email: "amina@zanzibar.edu",
      fcmTokens: ["tok_device_1"],
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    privateRef.update({
      fcmTokens: ["tok_device_1", "tok_device_2"],
      updatedAt: pastDate(1000),
    })
  );
  // Another user cannot read or overwrite FCM tokens
  await assertFails(tutorDb.collection("users").doc(LEARNER_UID).collection("private").doc("info").get());
  await assertFails(
    tutorDb.collection("users").doc(LEARNER_UID).collection("private").doc("info").update({
      fcmTokens: ["tok_evil"],
      updatedAt: pastDate(500),
    })
  );
});

test("Group admin tools (edit, co-admin, invite regen/revoke) and voluntary leave group work securely", async () => {
  const ts = pastDate(15000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("conversations").doc(GROUP_ID).set({
      participantUids: [TUTOR_UID, LEARNER_UID, NEW_LEARNER_UID],
      participantNames: {
        [TUTOR_UID]: "Mwalimu Juma",
        [LEARNER_UID]: "Amina",
        [NEW_LEARNER_UID]: "Sara",
      },
      participantRoles: {
        [TUTOR_UID]: "tutor",
        [LEARNER_UID]: "learner",
        [NEW_LEARNER_UID]: "learner",
      },
      isGroup: true,
      groupName: "Form 4 Physics",
      groupDescription: "Wave motion revision",
      adminUids: [TUTOR_UID],
      inviteCode: "PHY111",
      subjectTag: "Physics",
      status: "open",
      unreadCounts: { [TUTOR_UID]: 0, [LEARNER_UID]: 0, [NEW_LEARNER_UID]: 0 },
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: "",
      lastMessageDeleted: false,
      lastMessageAt: ts,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("groupInvites").doc("PHY111").set({
      conversationId: GROUP_ID,
      groupName: "Form 4 Physics",
      subjectTag: "Physics",
      adminUid: TUTOR_UID,
      createdAt: ts,
    });
  });

  const tutorDb = testEnv.authenticatedContext(TUTOR_UID).firestore();
  const learnerDb = testEnv.authenticatedContext(LEARNER_UID).firestore();
  const saraDb = testEnv.authenticatedContext(NEW_LEARNER_UID).firestore();

  // Admin promotes Amina to co-admin and updates group details
  await assertSucceeds(
    tutorDb.collection("conversations").doc(GROUP_ID).update({
      adminUids: [TUTOR_UID, LEARNER_UID],
      groupName: "Form 4 Physics Pro",
      groupDescription: "Waves & Optics",
      updatedAt: pastDate(4000),
    })
  );

  // Co-admin Amina can revoke old invite code and publish a new one
  await assertSucceeds(learnerDb.collection("groupInvites").doc("PHY111").delete());
  await assertSucceeds(
    learnerDb.collection("groupInvites").doc("PHY222").set({
      conversationId: GROUP_ID,
      groupName: "Form 4 Physics Pro",
      subjectTag: "Physics",
      adminUid: LEARNER_UID,
      createdAt: pastDate(3500),
    })
  );
  await assertSucceeds(
    learnerDb.collection("conversations").doc(GROUP_ID).update({
      inviteCode: "PHY222",
      updatedAt: pastDate(3500),
    })
  );

  // Non-admin Sara cannot promote herself or revoke invite
  await assertFails(
    saraDb.collection("conversations").doc(GROUP_ID).update({
      adminUids: [TUTOR_UID, LEARNER_UID, NEW_LEARNER_UID],
      updatedAt: pastDate(3000),
    })
  );
  await assertFails(saraDb.collection("groupInvites").doc("PHY222").delete());

  // Non-admin Sara CAN voluntarily leave the group
  await assertSucceeds(
    saraDb.collection("conversations").doc(GROUP_ID).update({
      participantUids: [TUTOR_UID, LEARNER_UID],
      participantNames: { [TUTOR_UID]: "Mwalimu Juma", [LEARNER_UID]: "Amina" },
      participantRoles: { [TUTOR_UID]: "tutor", [LEARNER_UID]: "learner" },
      unreadCounts: { [TUTOR_UID]: 0, [LEARNER_UID]: 0 },
      updatedAt: pastDate(2500),
    })
  );

  // Sole remaining admin after co-admin leaves transfers admin and reduces group to 1 member
  await assertSucceeds(
    learnerDb.collection("conversations").doc(GROUP_ID).update({
      participantUids: [TUTOR_UID],
      participantNames: { [TUTOR_UID]: "Mwalimu Juma" },
      participantRoles: { [TUTOR_UID]: "tutor" },
      adminUids: [TUTOR_UID],
      unreadCounts: { [TUTOR_UID]: 0 },
      updatedAt: pastDate(2000),
    })
  );

  // Last remaining member can delete the group conversation
  await assertSucceeds(tutorDb.collection("conversations").doc(GROUP_ID).delete());
});

test("First-time contact tap (getDoc before create) works for student-teacher and student-student chats", async () => {
  const learnerDb = testEnv.authenticatedContext(LEARNER_UID).firestore();
  const peerDb = testEnv.authenticatedContext(NEW_LEARNER_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const ts = pastDate(5000);

  // Student -> Teacher DM: deterministic ID check with getDoc BEFORE doc exists must succeed
  const dmTeacherId = [LEARNER_UID, TUTOR_UID].sort().join("_");
  const dmTeacherRef = learnerDb.collection("conversations").doc(dmTeacherId);
  const preSnap = await assertSucceeds(dmTeacherRef.get());
  if (preSnap.exists) {
    throw new Error("Expected DM doc not to exist yet");
  }
  await assertSucceeds(
    dmTeacherRef.set({
      participantUids: [LEARNER_UID, TUTOR_UID].sort(),
      participantNames: { [LEARNER_UID]: "Amina", [TUTOR_UID]: "Mwalimu Juma" },
      participantRoles: { [LEARNER_UID]: "learner", [TUTOR_UID]: "tutor" },
      isGroup: false,
      subjectTag: "Chemistry",
      status: "open",
      unreadCounts: { [LEARNER_UID]: 0, [TUTOR_UID]: 0 },
      lastReadAt: { [LEARNER_UID]: ts },
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: "",
      lastMessageDeleted: false,
      lastMessageAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Outsider still cannot read an existing DM they are not part of
  await assertFails(outsiderDb.collection("conversations").doc(dmTeacherId).get());

  // Student -> Student DM: learner can initiate chat with another learner
  const dmPeerId = [LEARNER_UID, NEW_LEARNER_UID].sort().join("_");
  const dmPeerRef = learnerDb.collection("conversations").doc(dmPeerId);
  await assertSucceeds(dmPeerRef.get());
  await assertSucceeds(
    dmPeerRef.set({
      participantUids: [LEARNER_UID, NEW_LEARNER_UID].sort(),
      participantNames: { [LEARNER_UID]: "Amina", [NEW_LEARNER_UID]: "Sara" },
      participantRoles: { [LEARNER_UID]: "learner", [NEW_LEARNER_UID]: "learner" },
      isGroup: false,
      subjectTag: "General Q&A",
      status: "open",
      unreadCounts: { [LEARNER_UID]: 0, [NEW_LEARNER_UID]: 0 },
      lastReadAt: { [LEARNER_UID]: ts },
      lastMessageText: "",
      lastMessageType: "text",
      lastMessageSenderId: "",
      lastMessageDeleted: false,
      lastMessageAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    peerDb.collection("conversations").doc(dmPeerId).collection("messages").doc("peer_msg_1").set({
      conversationId: dmPeerId,
      senderId: NEW_LEARNER_UID,
      senderName: "Sara",
      participantUids: [LEARNER_UID, NEW_LEARNER_UID].sort(),
      messageType: "text",
      text: "Tunaweza kujadili swali la 3?",
      edited: false,
      deleted: false,
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
});


