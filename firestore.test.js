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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 10000) {
  return new Date(Date.now() - offsetMs);
}

function validTaskCreatePayload(userId, overrides = {}) {
  const nowMs = Date.now() - 5000;
  const ts = pastDate(5000);
  return {
    userId,
    title: "Review Mark 85 Flight Telemetry",
    description: "Analyze thermal dissipation on high-altitude thrusters",
    dueTime: "14:00 Today",
    completed: false,
    deleted: false,
    priority: "HIGH",
    category: "TASK",
    clientCreatedAtMillis: nowMs,
    clientUpdatedAtMillis: nowMs,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validNoteCreatePayload(userId, overrides = {}) {
  const nowMs = Date.now() - 5000;
  const ts = pastDate(5000);
  return {
    userId,
    title: "Architecture Specs",
    content: "Sync tasks, notes, memories, and macros via Firestore.",
    category: "GENERAL",
    pinned: true,
    deleted: false,
    clientCreatedAtMillis: nowMs,
    clientUpdatedAtMillis: nowMs,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validMemoryCreatePayload(userId, overrides = {}) {
  const nowMs = Date.now() - 5000;
  const ts = pastDate(5000);
  return {
    userId,
    key: "Preferred Language",
    category: "PREFERENCE",
    content: "Respond concisely in English with Hinglish support.",
    importance: 4,
    deleted: false,
    clientCreatedAtMillis: nowMs,
    clientUpdatedAtMillis: nowMs,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validMacroCreatePayload(userId, overrides = {}) {
  const nowMs = Date.now() - 5000;
  const ts = pastDate(5000);
  return {
    userId,
    name: "Focus Protocol",
    triggerKeyword: "focus mode",
    enabled: true,
    steps: [
      {
        id: "step_1",
        type: "OPEN_SCREEN",
        label: "Open Smart Home",
        target: "smart_home",
      },
      {
        id: "step_2",
        type: "SMART_HOME_SCENE",
        label: "Set Lights to Focus",
        target: "focus",
      },
    ],
    runCount: 0,
    deleted: false,
    clientCreatedAtMillis: nowMs,
    clientUpdatedAtMillis: nowMs,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validProfilePayload(userId, overrides = {}) {
  const ts = pastDate(5000);
  return {
    userId,
    displayName: "Tony Stark",
    lastSyncAt: ts,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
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

// --- UNAUTHENTICATED DENIAL ---

test("Unauthenticated user: cannot read, list, or write users, tasks, notes, memories, or macros", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDoc = unauthDb.collection("users").doc(ALICE_UID);
  await assertFails(aliceDoc.get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(aliceDoc.collection("tasks").get());
  await assertFails(aliceDoc.collection("notes").get());
  await assertFails(aliceDoc.collection("memories").get());
  await assertFails(aliceDoc.collection("macros").get());
  await assertFails(
    aliceDoc.collection("tasks").doc("task_1").set(validTaskCreatePayload(ALICE_UID))
  );
  await assertFails(
    aliceDoc.collection("notes").doc("note_1").set(validNoteCreatePayload(ALICE_UID))
  );
  await assertFails(
    aliceDoc.collection("memories").doc("mem_1").set(validMemoryCreatePayload(ALICE_UID))
  );
  await assertFails(
    aliceDoc.collection("macros").doc("macro_1").set(validMacroCreatePayload(ALICE_UID))
  );
});

// --- USER SYNC PROFILE RULES ---

test("Authenticated owner: valid user sync profile create and heartbeat update succeed; user list denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertFails(aliceDb.collection("users").get());
  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID)));
  await assertSucceeds(profileRef.get());

  await assertSucceeds(
    profileRef.update({
      displayName: "Commander Stark",
      lastSyncAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(
    profileRef.update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    profileRef.update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

// --- OWNER TASK LIFECYCLE ---

test("Authenticated owner: valid Kotlin task create, partial update, snooze, tombstone delete, and list succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const tasksCol = aliceDb.collection("users").doc(ALICE_UID).collection("tasks");

  await assertSucceeds(tasksCol.get());

  const taskRef = tasksCol.doc("task_sync_001");
  await assertSucceeds(taskRef.set(validTaskCreatePayload(ALICE_UID)));

  const reminderRef = tasksCol.doc("task_sync_002");
  await assertSucceeds(
    reminderRef.set(
      validTaskCreatePayload(ALICE_UID, {
        title: "Call Raj tomorrow at 5 pm",
        category: "REMINDER",
        triggerAtMillis: Date.now() + 3600000,
      })
    )
  );

  await assertSucceeds(
    taskRef.update({
      title: "Review Mark 85 Flight Telemetry",
      description: "Thermal sweep complete",
      dueTime: "Snoozed (15:15)",
      triggerAtMillis: Date.now() + 900000,
      completed: true,
      priority: "HIGH",
      category: "TASK",
      clientUpdatedAtMillis: Date.now() - 1000,
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    taskRef.update({
      triggerAtMillis: null,
      completed: false,
      clientUpdatedAtMillis: Date.now() - 500,
      updatedAt: pastDate(500),
    })
  );

  await assertSucceeds(tasksCol.get());
  await assertSucceeds(taskRef.get());

  await assertSucceeds(
    taskRef.update({
      deleted: true,
      clientUpdatedAtMillis: Date.now() - 250,
      updatedAt: pastDate(250),
    })
  );

  await assertFails(
    taskRef.update({
      title: "Resurrected task",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 100,
      updatedAt: pastDate(100),
    })
  );

  await assertSucceeds(taskRef.delete());
});

// --- OWNER NOTES, MEMORIES, AND MACROS LIFECYCLE ---

test("Authenticated owner: notes, memories, and macros CRUD, list, reorder update, and tombstone lock succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceDoc = aliceDb.collection("users").doc(ALICE_UID);

  // Notes
  const notesCol = aliceDoc.collection("notes");
  await assertSucceeds(notesCol.get());
  const noteRef = notesCol.doc("note_001");
  await assertSucceeds(noteRef.set(validNoteCreatePayload(ALICE_UID)));
  await assertSucceeds(
    noteRef.update({
      pinned: false,
      content: "Updated architectural brief",
      clientUpdatedAtMillis: Date.now() - 500,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    noteRef.update({
      deleted: true,
      clientUpdatedAtMillis: Date.now() - 200,
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    noteRef.update({
      title: "After delete",
      updatedAt: pastDate(100),
    })
  );

  // Memories
  const memoriesCol = aliceDoc.collection("memories");
  await assertSucceeds(memoriesCol.get());
  const memRef = memoriesCol.doc("mem_abc123");
  await assertSucceeds(memRef.set(validMemoryCreatePayload(ALICE_UID)));
  await assertSucceeds(
    memRef.update({
      importance: 5,
      content: "Respond concisely with tactical HUD details.",
      clientUpdatedAtMillis: Date.now() - 500,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    memoriesCol.doc("mem_bad_imp").set(validMemoryCreatePayload(ALICE_UID, { importance: 9 }))
  );
  await assertFails(
    memoriesCol.doc("mem_bad_cat").set(validMemoryCreatePayload(ALICE_UID, { category: "SECRET" }))
  );

  // Macros
  const macrosCol = aliceDoc.collection("macros");
  await assertSucceeds(macrosCol.get());
  const macroRef = macrosCol.doc("macro_001");
  await assertSucceeds(macroRef.set(validMacroCreatePayload(ALICE_UID)));
  await assertSucceeds(
    macroRef.update({
      enabled: false,
      runCount: 3,
      lastRunAtMillis: Date.now() - 1000,
      steps: [
        {
          id: "step_2",
          type: "SMART_HOME_SCENE",
          label: "Set Lights to Focus",
          target: "focus",
        },
        {
          id: "step_1",
          type: "OPEN_SCREEN",
          label: "Open Smart Home",
          target: "smart_home",
        },
      ],
      clientUpdatedAtMillis: Date.now() - 400,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    macrosCol.doc("macro_empty_active").set(validMacroCreatePayload(ALICE_UID, { steps: [] }))
  );
  await assertFails(
    macrosCol.doc("macro_ghost").set({
      ...validMacroCreatePayload(ALICE_UID),
      id: "macro_ghost",
    })
  );
});

// --- CROSS-USER ISOLATION ---

test("Authenticated user: cannot read, list, create, update, or delete another user's profile, tasks, notes, memories, or macros", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const bobDoc = db.collection("users").doc(BOB_UID);
    await bobDoc.set(validProfilePayload(BOB_UID));
    await bobDoc.collection("tasks").doc("bob_task_1").set(validTaskCreatePayload(BOB_UID));
    await bobDoc.collection("notes").doc("bob_note_1").set(validNoteCreatePayload(BOB_UID));
    await bobDoc.collection("memories").doc("bob_mem_1").set(validMemoryCreatePayload(BOB_UID));
    await bobDoc.collection("macros").doc("bob_macro_1").set(validMacroCreatePayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDoc = aliceDb.collection("users").doc(BOB_UID);

  await assertFails(bobDoc.get());
  for (const col of ["tasks", "notes", "memories", "macros"]) {
    await assertFails(bobDoc.collection(col).get());
  }
  await assertFails(bobDoc.collection("tasks").doc("bob_task_1").get());
  await assertFails(bobDoc.collection("notes").doc("bob_note_1").get());
  await assertFails(bobDoc.collection("memories").doc("bob_mem_1").get());
  await assertFails(bobDoc.collection("macros").doc("bob_macro_1").get());

  await assertFails(
    bobDoc.collection("notes").doc("bob_note_1").update({
      title: "Hijacked",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDoc.collection("macros").doc("injected_macro").set(validMacroCreatePayload(ALICE_UID))
  );
  await assertFails(bobDoc.collection("memories").doc("bob_mem_1").delete());
});

// --- RED TEAM: SCHEMA, SHADOW UPDATE, TIMESTAMP & POISONING GUARDS ---

test("Red team guards: reject ghost fields, @DocumentId id key, future timestamps, immutable edits, invalid enums, and oversized strings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const tasksCol = aliceDb.collection("users").doc(ALICE_UID).collection("tasks");

  await assertFails(
    tasksCol.doc("task_bad_id_key").set({
      id: "task_bad_id_key",
      ...validTaskCreatePayload(ALICE_UID),
    })
  );

  await assertFails(
    tasksCol.doc("task_ghost").set({
      ...validTaskCreatePayload(ALICE_UID),
      isAdmin: true,
    })
  );

  await assertFails(
    tasksCol.doc("task_spoof").set(validTaskCreatePayload(BOB_UID))
  );

  await assertFails(
    tasksCol.doc("task_future").set(
      validTaskCreatePayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  await assertFails(
    tasksCol.doc("task_bad_priority").set(
      validTaskCreatePayload(ALICE_UID, { priority: "high" })
    )
  );

  await assertFails(
    tasksCol.doc("task_bad_cat").set(
      validTaskCreatePayload(ALICE_UID, { category: "UNKNOWN" })
    )
  );

  await assertFails(
    tasksCol.doc("task_long_title").set(
      validTaskCreatePayload(ALICE_UID, { title: "A".repeat(201) })
    )
  );

  await assertFails(
    tasksCol.doc("bad task id!").set(validTaskCreatePayload(ALICE_UID))
  );

  const validRef = tasksCol.doc("task_update_guard");
  await assertSucceeds(validRef.set(validTaskCreatePayload(ALICE_UID)));

  await assertFails(
    validRef.update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    validRef.update({
      clientCreatedAtMillis: Date.now() - 100,
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    validRef.update({
      userId: BOB_UID,
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    validRef.update({
      title: 12345,
      updatedAt: pastDate(500),
    })
  );
});

// --- AM AI MESSAGES: SECURITY RULES & QUERY PARITY ---

const CHARLIE_UID = "charlie_uid_789";
const VALID_PHONE_HASH = "a".repeat(64);
const BOB_PHONE_HASH = "b".repeat(64);

function validMessagingUserPayload(uid, overrides = {}) {
  const ts = pastDate(5000);
  const nowMs = Date.now() - 5000;
  return {
    uid,
    displayName: uid === ALICE_UID ? "Alice Sharma" : "Bob Verma",
    avatarUrl: "",
    phoneLast4: "4321",
    phoneHash: VALID_PHONE_HASH,
    phoneVerified: true,
    bio: "Connected on AM AI",
    online: true,
    lastHeartbeatAtMillis: nowMs,
    lastSeenAtMillis: nowMs,
    showOnlineStatus: true,
    sendReadReceipts: true,
    showPreviews: true,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validConversationPayload(participantUids, createdByUid, overrides = {}) {
  const ts = pastDate(5000);
  return {
    type: "DIRECT",
    title: "",
    photoUrl: "",
    participantUids,
    adminUids: [createdByUid],
    createdByUid,
    participantProfiles: {
      [participantUids[0]]: { displayName: "Alice Sharma", avatarUrl: "" },
      [participantUids[1]]: { displayName: "Bob Verma", avatarUrl: "" },
    },
    unreadCounts: {
      [participantUids[0]]: 0,
      [participantUids[1]]: 0,
    },
    lastMessageId: "",
    lastMessageText: "",
    lastMessageType: "TEXT",
    lastMessageSenderUid: createdByUid,
    lastMessageAtMillis: Date.now() - 5000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validMessagePayload(conversationId, senderUid, recipientUid = "", overrides = {}) {
  const ts = pastDate(4000);
  const nowMs = Date.now() - 4000;
  return {
    conversationId,
    senderUid,
    senderName: "Alice Sharma",
    recipientUid,
    type: "TEXT",
    text: "Hello from AM AI Messages!",
    reactions: {},
    deliveredToUids: [senderUid],
    readByUids: [senderUid],
    deletedForUids: [],
    deletedForEveryone: false,
    clientCreatedAtMillis: nowMs,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("AM AI Messages: messagingUsers, private config, fcmTokens, blockedUsers, and phoneDirectory enforce strict auth and anti-enumeration", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const alicePhoneCtx = testEnv.authenticatedContext(ALICE_UID, { phone_number: "+919876543210" });
  const aliceDb = alicePhoneCtx.firestore();
  const aliceNoPhoneDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { phone_number: "+919876500000" }).firestore();

  // Unauthenticated reads/writes fail
  await assertFails(unauthDb.collection("messagingUsers").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("phoneDirectory").doc(VALID_PHONE_HASH).get());

  // Listing /messagingUsers or /phoneDirectory is prohibited for everyone
  await assertFails(aliceDb.collection("messagingUsers").get());
  await assertFails(aliceDb.collection("phoneDirectory").get());

  // Non-phone users CAN register messagingUsers profile with phoneVerified: false,
  // while phoneVerified: true requires phone_number claim in auth token
  await assertFails(
    aliceNoPhoneDb.collection("messagingUsers").doc(ALICE_UID).set(validMessagingUserPayload(ALICE_UID))
  );
  const charlieNoPhoneDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertSucceeds(
    charlieNoPhoneDb.collection("messagingUsers").doc(CHARLIE_UID).set(
      validMessagingUserPayload(CHARLIE_UID, { phoneVerified: false, phoneHash: "", phoneLast4: "" })
    )
  );
  await assertSucceeds(
    aliceDb.collection("messagingUsers").doc(ALICE_UID).set(validMessagingUserPayload(ALICE_UID))
  );
  await assertSucceeds(bobDb.collection("messagingUsers").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("messagingUsers").doc(ALICE_UID).update({ displayName: "Spoofed", updatedAt: pastDate(1000) })
  );

  // userDirectory permits owner writes & capped list queries, but rejects unlimited scrapes or cross-user overwrites
  await assertSucceeds(
    aliceNoPhoneDb.collection("userDirectory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice Sharma",
      displayNameLower: "alice sharma",
      emailMasked: "a***@am-ai.app",
      emailHash: VALID_PHONE_HASH,
      avatarUrl: "",
      bio: "On AM AI",
      online: true,
      lastHeartbeatAtMillis: Date.now() - 1000,
      showOnlineStatus: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("userDirectory").orderBy("displayNameLower").limit(20).get()
  );
  await assertFails(bobDb.collection("userDirectory").get());
  await assertFails(
    bobDb.collection("userDirectory").doc(ALICE_UID).set({
      uid: BOB_UID,
      displayName: "Spoof",
      displayNameLower: "spoof",
      updatedAt: pastDate(1000),
    })
  );

  // phoneDirectory allows verified phone owner to create & another signed-in user to get by hash, but not overwrite
  await assertFails(
    aliceNoPhoneDb.collection("phoneDirectory").doc(VALID_PHONE_HASH).set({
      uid: ALICE_UID,
      displayName: "Alice",
      avatarUrl: "",
      phoneLast4: "3210",
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("phoneDirectory").doc(VALID_PHONE_HASH).set({
      uid: ALICE_UID,
      displayName: "Alice Sharma",
      avatarUrl: "",
      phoneLast4: "3210",
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(bobDb.collection("phoneDirectory").doc(VALID_PHONE_HASH).get());
  await assertFails(
    bobDb.collection("phoneDirectory").doc(VALID_PHONE_HASH).set({
      uid: BOB_UID,
      displayName: "Hijacker",
      avatarUrl: "",
      phoneLast4: "0000",
      updatedAt: pastDate(1000),
    })
  );

  // Private settings, FCM tokens, blockedUsers are owner-only
  const ts = pastDate(2000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("messaging").set({
      userId: ALICE_UID,
      phoneNumberE164: "+919876543210",
      countryCode: "+91",
      phoneHash: VALID_PHONE_HASH,
      phoneVerified: true,
      showPreviews: true,
      showOnlineStatus: true,
      sendReadReceipts: true,
      themePreference: "DARK",
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").doc("messaging").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("fcmTokens").doc("web_tok_1").set({
      userId: ALICE_UID,
      token: "fcm_sample_token_1234567890",
      platform: "WEB",
      deviceLabel: "Chrome Desktop",
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("fcmTokens").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blockedUsers").doc(BOB_UID).set({
      userId: ALICE_UID,
      blockedUid: BOB_UID,
      blockedDisplayName: "Bob",
      reason: "Spam",
      createdAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("blockedUsers").get()
  );
});

test("AM AI Messages: strict 1:1 conversations, messages, typing, WebRTC calls, and abuse reports enforce participant isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const dmId = `dm_${ALICE_UID}_${BOB_UID}`;
  const dmRef = aliceDb.collection("conversations").doc(dmId);

  // Check nonexistent deterministic DM doc allowed; create 1:1 DM
  await assertSucceeds(dmRef.get());
  await assertSucceeds(dmRef.set(validConversationPayload([ALICE_UID, BOB_UID], ALICE_UID)));

  // Reject group conversations and 3-member conversations
  await assertFails(
    aliceDb.collection("conversations").doc("grp_family_001").set(
      validConversationPayload([ALICE_UID, BOB_UID], ALICE_UID, {
        type: "GROUP",
        title: "Disallowed Group",
      })
    )
  );
  await assertFails(
    aliceDb.collection("conversations").doc(`dm_${ALICE_UID}_${CHARLIE_UID}`).set(
      validConversationPayload([ALICE_UID, BOB_UID, CHARLIE_UID], ALICE_UID)
    )
  );

  // Query parity: listing via participantUids array-contains works for participants, unfiltered list denied
  await assertFails(aliceDb.collection("conversations").get());
  await assertSucceeds(
    aliceDb.collection("conversations").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("conversations").where("participantUids", "array-contains", BOB_UID).get()
  );

  // Outsider Charlie cannot read DM, messages, typing, or calls
  await assertFails(charlieDb.collection("conversations").doc(dmId).get());
  await assertFails(charlieDb.collection("conversations").doc(dmId).collection("messages").get());

  // Send message, edit own message, Bob reacts & marks read, Bob cannot edit Alice's text
  const msgRef = dmRef.collection("messages").doc("msg_001");
  await assertSucceeds(msgRef.set(validMessagePayload(dmId, ALICE_UID, BOB_UID)));
  await assertSucceeds(
    msgRef.update({
      text: "Hello Bob! (edited)",
      editedAtMillis: Date.now() - 1000,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    msgRef.update({
      deletedForEveryone: true,
      text: "This message was deleted",
      mediaUrl: "",
      mediaStoragePath: "",
      updatedAt: pastDate(800),
    })
  );
  await assertFails(
    bobDb.collection("conversations").doc(dmId).collection("messages").doc("msg_001").update({
      text: "Tampered by Bob",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(dmId).collection("messages").doc("msg_001").update({
      reactions: { "❤️": [BOB_UID] },
      deliveredToUids: [ALICE_UID, BOB_UID],
      readByUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(500),
    })
  );

  // Outsider cannot post messages or typing
  await assertFails(
    charlieDb.collection("conversations").doc(dmId).collection("messages").doc("msg_bad").set(
      validMessagePayload(dmId, CHARLIE_UID)
    )
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(dmId).collection("typing").doc(BOB_UID).set({
      uid: BOB_UID,
      displayName: "Bob Verma",
      typing: true,
      updatedAtMillis: Date.now() - 1000,
      updatedAt: pastDate(1000),
    })
  );

  // Participants cannot mutate participantUids on a 1:1 DM
  await assertFails(
    dmRef.update({
      participantUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      updatedAt: pastDate(1000),
    })
  );

  // WebRTC call signaling & ICE candidates
  const callRef = dmRef.collection("calls").doc("call_001");
  await assertSucceeds(
    callRef.set({
      conversationId: dmId,
      callerUid: ALICE_UID,
      callerName: "Alice Sharma",
      calleeUid: BOB_UID,
      calleeName: "Bob Verma",
      callType: "VIDEO",
      status: "RINGING",
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      startedAtMillis: Date.now() - 2000,
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(dmId).collection("calls").doc("call_001").update({
      status: "ACCEPTED",
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("conversations").doc(dmId).collection("calls").doc("call_001")
      .collection("offerCandidates").doc("cand_1").set({
        senderUid: ALICE_UID,
        sdpMid: "0",
        sdpMLineIndex: 0,
        candidate: "candidate:1 1 UDP 2122252543 192.168.1.1 54321 typ host",
        createdAt: pastDate(900),
      })
  );
  await assertFails(
    charlieDb.collection("conversations").doc(dmId).collection("calls").doc("call_001").get()
  );

  // Reports are create-only and unreadable by clients
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_001").set({
      reporterUid: ALICE_UID,
      reportedUid: BOB_UID,
      conversationId: dmId,
      messageId: "msg_001",
      reason: "Spam links",
      details: "Sent unsolicited messages",
      createdAt: pastDate(500),
    })
  );
  await assertFails(aliceDb.collection("reports").doc("rep_001").get());
  await assertFails(aliceDb.collection("reports").get());
});


