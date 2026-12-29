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
const ADMIN_UID = "admin_uid_789";
const ADMIN_EMAIL = "davidmoses2510@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

function validUserPayload(uid, oyaId, email = `${uid}@example.com`) {
  const now = pastDate(5000);
  return {
    userId: uid,
    email,
    oyaId,
    oyaIdLower: oyaId.toLowerCase(),
    displayName: oyaId,
    avatarId: "avatar_lion",
    role: "player",
    coins: 0,
    xp: 0,
    level: 1,
    wins: 0,
    gamesPlayed: 0,
    suspended: false,
    soundEnabled: true,
    hapticsEnabled: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validPlayerPayload(uid, oyaId) {
  const now = pastDate(5000);
  return {
    userId: uid,
    visibility: "public",
    oyaId,
    oyaIdLower: oyaId.toLowerCase(),
    displayName: oyaId,
    avatarId: "avatar_lion",
    level: 1,
    xp: 0,
    wins: 0,
    gamesPlayed: 0,
    suspended: false,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("players").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("tournaments").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("usernames").doc("alice_1").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, "Alice_01"))
  );
});

test("User registration succeeds with default role/coins/xp, rejects privilege or coin/XP escalation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  // Valid creation
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, "Alice_01", "alice@example.com"))
  );

  // Reject creating self with admin role
  await assertFails(
    aliceDb.collection("users").doc("evil_uid").set({
      ...validUserPayload(ALICE_UID, "Alice_02"),
      role: "admin",
    })
  );

  // Reject creating self with fake coins or XP
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...validUserPayload(BOB_UID, "Bob_01"),
      coins: 5000,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...validUserPayload(BOB_UID, "Bob_01"),
      xp: 999,
    })
  );

  // Owner can update profile settings, NOT role, coins, xp, or suspended
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Queen Alice",
      avatarId: "avatar_crown",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: 100,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      xp: 250,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      ghostField: true,
      updatedAt: pastDate(1000),
    })
  );
});

test("Cross-user PII isolation on /users and public query alignment on /players", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(validUserPayload(BOB_UID, "Bob_99", "bob@private.com"));
    await db.collection("players").doc(BOB_UID).set(validPlayerPayload(BOB_UID, "Bob_99"));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").get());

  // Public players query works with visibility filter, fails without it
  await assertSucceeds(aliceDb.collection("players").where("visibility", "==", "public").get());
  await assertFails(aliceDb.collection("players").get());
});

test("OYA ID reservation enforces format and uniqueness", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("usernames").doc("lagos_king").set({
      userId: ALICE_UID,
      oyaId: "Lagos_King",
      createdAt: pastDate(1000),
    })
  );

  // Invalid format (too short, special char)
  await assertFails(
    bobDb.collection("usernames").doc("ab").set({
      userId: BOB_UID,
      oyaId: "ab",
      createdAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("usernames").doc("bad-name").set({
      userId: BOB_UID,
      oyaId: "bad-name",
      createdAt: pastDate(1000),
    })
  );

  // Duplicate claim fails (update is false)
  await assertFails(
    bobDb.collection("usernames").doc("lagos_king").set({
      userId: BOB_UID,
      oyaId: "lagos_king",
      createdAt: pastDate(1000),
    })
  );
});

test("Email spoofing test and Admin capabilities", async () => {
  // Spoofed email (email_verified: false) MUST be rejected
  const spoofedDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(
    spoofedDb.collection("appConfig").doc("global").set({
      matchDurationSec: 180,
      enabledGameIds: ["pop_the_balloon"],
      featuredGameId: "pop_the_balloon",
      updatedBy: "spoof_uid",
      updatedAt: pastDate(1000),
    })
  );

  // Verified admin succeeds
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  await assertSucceeds(
    adminDb.collection("appConfig").doc("global").set({
      matchDurationSec: 180,
      enabledGameIds: ["pop_the_balloon"],
      featuredGameId: "pop_the_balloon",
      updatedBy: ADMIN_UID,
      updatedAt: pastDate(1000),
    })
  );

  const now = pastDate(5000);
  await assertSucceeds(
    adminDb.collection("tournaments").doc("tourney_1").set({
      visibility: "public",
      name: "Afro Arcade Cup",
      gameId: "pop_the_balloon",
      gameName: "Pop the Balloon",
      prizeDescription: "Champion Crown + Bragging Rights",
      maxPlayers: 32,
      playerCount: 0,
      status: "active",
      startTime: now,
      endTime: new Date(Date.now() + 86400000),
      createdBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular user cannot create tournament
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("tournaments").doc("tourney_hack").set({
      visibility: "public",
      name: "Fake Cup",
      gameId: "pop_the_balloon",
      gameName: "Pop the Balloon",
      prizeDescription: "None",
      maxPlayers: 10,
      playerCount: 0,
      status: "active",
      startTime: now,
      endTime: new Date(Date.now() + 86400000),
      createdBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Match lifecycle: create, join, ready, submit result, and terminal state lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").set({
      gameId: "arena_sync",
      gameName: "Arena Sync",
      seed: 424242,
      timeLimitSec: 180,
      status: "waiting",
      participantUids: [ALICE_UID],
      player1Uid: ALICE_UID,
      player1OyaId: "Alice_01",
      player1AvatarId: "avatar_lion",
      player1Level: 1,
      player1Ready: false,
      player1Score: 0,
      player1TimePlayedSec: 0,
      player1TapCount: 0,
      player1Uploaded: false,
      player2Uid: "",
      player2OyaId: "",
      player2AvatarId: "",
      player2Level: 1,
      player2Ready: false,
      player2Score: 0,
      player2TimePlayedSec: 0,
      player2TapCount: 0,
      player2Uploaded: false,
      winnerUid: "",
      uploadDeadlineMillis: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob joins waiting match
  await assertSucceeds(
    bobDb.collection("matches").doc("match_1").update({
      player2Uid: BOB_UID,
      player2OyaId: "Bob_01",
      player2AvatarId: "avatar_falcon",
      player2Level: 1,
      participantUids: [ALICE_UID, BOB_UID],
      status: "ready_check",
      updatedAt: pastDate(1000),
    })
  );

  // Alice toggles ready
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").update({
      player1Ready: true,
      updatedAt: pastDate(900),
    })
  );

  // Alice submits result & completes match
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").update({
      player1Score: 150,
      player1TimePlayedSec: 180,
      player1TapCount: 45,
      player1Uploaded: true,
      status: "completed",
      winnerUid: ALICE_UID,
      updatedAt: pastDate(500),
    })
  );

  // Terminal state locking: Bob cannot modify completed match
  await assertFails(
    bobDb.collection("matches").doc("match_1").update({
      player2Score: 999,
      winnerUid: BOB_UID,
      updatedAt: pastDate(200),
    })
  );

  // Query alignment checks
  await assertSucceeds(
    aliceDb.collection("matches").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("matches").get());
});

test("gameRuns enforces ownership, fixed 180s timer, and immutable seed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(3000);
  const runRef = aliceDb.collection("users").doc(ALICE_UID).collection("gameRuns").doc("run_1");

  await assertSucceeds(
    runRef.set({
      userId: ALICE_UID,
      gameId: "runner_shooter",
      seed: 123456,
      timeLimitSec: 180,
      status: "active",
      seedSource: "firestore_online",
      finalScore: 0,
      kills: 0,
      cashCollected: 0,
      longestCombo: 0,
      endReason: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user cannot read or update Alice's run
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("gameRuns").doc("run_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("gameRuns").doc("run_1").update({
      status: "completed",
      finalScore: 500,
      updatedAt: pastDate(1000),
    })
  );

  // Alice cannot change seed or non-180s duration
  await assertFails(
    runRef.update({
      seed: 999999,
      status: "completed",
      finalScore: 200,
      updatedAt: pastDate(1000),
    })
  );

  // Valid completion transition
  await assertSucceeds(
    runRef.update({
      status: "completed",
      finalScore: 450,
      kills: 12,
      cashCollected: 120,
      longestCombo: 6,
      endReason: "time_up",
      updatedAt: pastDate(1000),
    })
  );

  // Completed run cannot be reopened
  await assertFails(
    runRef.update({
      status: "active",
      updatedAt: pastDate(500),
    })
  );
});

test("gameStats enforces ownership and monotonic runsPlayed and bestScore", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const statsRef = aliceDb.collection("users").doc(ALICE_UID).collection("gameStats").doc("runner_shooter");

  await assertSucceeds(
    statsRef.set({
      userId: ALICE_UID,
      gameId: "runner_shooter",
      bestScore: 300,
      lastScore: 300,
      runsPlayed: 1,
      totalKills: 8,
      totalCash: 75,
      longestCombo: 4,
      updatedAt: pastDate(3000),
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("gameStats").doc("runner_shooter").get());

  // Cannot decrease bestScore or skip runsPlayed increment
  await assertFails(
    statsRef.update({
      bestScore: 200,
      lastScore: 200,
      runsPlayed: 2,
      totalKills: 10,
      totalCash: 100,
      longestCombo: 4,
      updatedAt: pastDate(1000),
    })
  );

  // Valid monotonic update
  await assertSucceeds(
    statsRef.update({
      bestScore: 520,
      lastScore: 520,
      runsPlayed: 2,
      totalKills: 18,
      totalCash: 195,
      longestCombo: 7,
      updatedAt: pastDate(1000),
    })
  );
});

test("paymentOrders are owner-read-only and paymentRefs are strictly server-only", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("paymentOrders")
      .doc("OYA-PS-AABBCCDDEEFF0011")
      .set({
        reference: "OYA-PS-AABBCCDDEEFF0011",
        userId: ALICE_UID,
        packId: "popular_300",
        packTitle: "Player Pack",
        coinsToCredit: 300,
        amountKobo: 120000,
        currencyCode: "NGN",
        channel: "card",
        status: "pending",
        createdAt: pastDate(2000),
        updatedAt: pastDate(2000),
      });
    await db.collection("paymentRefs").doc("OYA-PS-AABBCCDDEEFF0011").set({
      reference: "OYA-PS-AABBCCDDEEFF0011",
      userId: ALICE_UID,
      createdAt: pastDate(2000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Owner can read own payment order; cross-user cannot
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("paymentOrders").doc("OYA-PS-AABBCCDDEEFF0011").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("paymentOrders").doc("OYA-PS-AABBCCDDEEFF0011").get()
  );

  // Neither owner nor other users can forge or mutate paymentOrders
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("paymentOrders").doc("OYA-PS-FAKE000000000001").set({
      reference: "OYA-PS-FAKE000000000001",
      userId: ALICE_UID,
      coinsToCredit: 99999,
      status: "credited",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("paymentOrders").doc("OYA-PS-AABBCCDDEEFF0011").update({
      status: "credited",
    })
  );

  // paymentRefs webhook lookup index is completely closed to clients
  await assertFails(aliceDb.collection("paymentRefs").doc("OYA-PS-AABBCCDDEEFF0011").get());
  await assertFails(aliceDb.collection("paymentRefs").doc("OYA-PS-FAKE").set({ userId: ALICE_UID }));
});

test("tournament entry fee debit, score update, and upcoming refund are enforced atomically", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      oyaId: "AliceOya",
      oyaIdLower: "aliceoya",
      displayName: "Alice",
      avatarId: "avatar_lion",
      role: "player",
      coins: 500,
      xp: 100,
      level: 1,
      wins: 1,
      gamesPlayed: 2,
      suspended: false,
      soundEnabled: true,
      hapticsEnabled: true,
      createdAt: pastDate(10_000),
      updatedAt: pastDate(10_000),
    });
    await db.collection("tournaments").doc("tour-paid-1").set({
      visibility: "public",
      name: "Runner Cup",
      gameId: "runner_shooter",
      gameName: "Runner Shooter",
      prizeDescription: "OYA Coin Pot",
      entryFee: 100,
      bonusPoolCoins: 200,
      platformFeePercent: 10,
      payoutSplit: [50, 30, 20],
      payoutDone: false,
      maxPlayers: 20,
      playerCount: 0,
      status: "upcoming",
      startTime: new Date(Date.now() + 3600_000),
      endTime: new Date(Date.now() + 7200_000),
      createdBy: ADMIN_UID,
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    });
    await db.collection("tournaments").doc("tour-live-1").set({
      visibility: "public",
      name: "Block Blitz",
      gameId: "block_puzzle",
      gameName: "Block Puzzle",
      prizeDescription: "OYA Coin Pot",
      entryFee: 0,
      maxPlayers: 20,
      playerCount: 1,
      status: "active",
      startTime: pastDate(3600_000),
      endTime: new Date(Date.now() + 3600_000),
      createdBy: ADMIN_UID,
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    });
    await db
      .collection("tournaments")
      .doc("tour-live-1")
      .collection("entries")
      .doc(ALICE_UID)
      .set({
        tournamentId: "tour-live-1",
        userId: ALICE_UID,
        oyaId: "AliceOya",
        avatarId: "avatar_lion",
        level: 1,
        score: 200,
        playsCount: 1,
        visibility: "public",
        joinedAt: pastDate(2000),
        updatedAt: pastDate(2000),
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const joinTxId = "tjoin__tour-paid-1__1700000001";
  const joinBatch = aliceDb.batch();
  joinBatch.set(
    aliceDb.collection("tournaments").doc("tour-paid-1").collection("entries").doc(ALICE_UID),
    {
      tournamentId: "tour-paid-1",
      userId: ALICE_UID,
      oyaId: "AliceOya",
      avatarId: "avatar_lion",
      level: 1,
      score: 0,
      playsCount: 0,
      visibility: "public",
      joinedAt: pastDate(500),
      updatedAt: pastDate(500),
    }
  );
  joinBatch.update(aliceDb.collection("tournaments").doc("tour-paid-1"), {
    playerCount: 1,
    updatedAt: pastDate(500),
  });
  joinBatch.set(
    aliceDb.collection("users").doc(ALICE_UID).collection("coinTransactions").doc(joinTxId),
    {
      userId: ALICE_UID,
      amount: -100,
      reason: "Tournament entry: Runner Cup",
      createdAt: pastDate(500),
    }
  );
  joinBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    coins: 400,
    lastMatchTxId: joinTxId,
    updatedAt: pastDate(500),
  });
  await assertSucceeds(joinBatch.commit());

  // Participant cannot lower score on active tournament
  await assertFails(
    aliceDb.collection("tournaments").doc("tour-live-1").collection("entries").doc(ALICE_UID).update({
      score: 100,
      playsCount: 2,
      updatedAt: pastDate(500),
    })
  );

  // Participant can raise high score on active tournament
  await assertSucceeds(
    aliceDb.collection("tournaments").doc("tour-live-1").collection("entries").doc(ALICE_UID).update({
      score: 540,
      playsCount: 2,
      updatedAt: pastDate(500),
    })
  );

  // Upcoming paid tournament leave refunds atomically
  const refundTxId = "trefund__tour-paid-1__1700000002";
  const refundBatch = aliceDb.batch();
  refundBatch.delete(
    aliceDb.collection("tournaments").doc("tour-paid-1").collection("entries").doc(ALICE_UID)
  );
  refundBatch.update(aliceDb.collection("tournaments").doc("tour-paid-1"), {
    playerCount: 0,
    updatedAt: pastDate(500),
  });
  refundBatch.set(
    aliceDb.collection("users").doc(ALICE_UID).collection("coinTransactions").doc(refundTxId),
    {
      userId: ALICE_UID,
      amount: 100,
      reason: "Tournament refund: Runner Cup",
      createdAt: pastDate(500),
    }
  );
  refundBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    coins: 500,
    lastMatchTxId: refundTxId,
    updatedAt: pastDate(500),
  });
  await assertSucceeds(refundBatch.commit());
});

test("App update config allows admin writes with https URLs and rejects players or http links", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  const validUpdate = {
    matchDurationSec: 180,
    enabledGameIds: ["block_puzzle"],
    featuredGameId: "block_puzzle",
    latestVersionCode: 5,
    latestVersionName: "5.0",
    updateTitle: "New Arena Update!",
    updateNotes: "Fresh events and speed tweaks.",
    updateRequired: false,
    updateUrl: "https://example.com/oya-play",
    contentRevision: 1,
    updatedBy: ADMIN_UID,
    updatedAt: pastDate(500),
  };

  // Player cannot publish an update
  await assertFails(aliceDb.collection("appConfig").doc("global").set({ ...validUpdate, updatedBy: ALICE_UID }));

  // Admin cannot publish an insecure http:// update URL
  await assertFails(
    adminDb.collection("appConfig").doc("global").set({
      ...validUpdate,
      updateUrl: "http://example.com/insecure.apk",
    })
  );

  // Admin can publish a valid live update with https:// link
  await assertSucceeds(adminDb.collection("appConfig").doc("global").set(validUpdate));

  // Admin can also publish a live content refresh with empty updateUrl
  await assertSucceeds(
    adminDb.collection("appConfig").doc("global").set({
      ...validUpdate,
      updateUrl: "",
      contentRevision: 2,
      updatedAt: pastDate(200),
    })
  );

  // Signed-in players can read the published update
  await assertSucceeds(aliceDb.collection("appConfig").doc("global").get());
});



