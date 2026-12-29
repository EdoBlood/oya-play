const crypto = require("node:crypto");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const admin = require("firebase-admin");
const { getFirestore } = require("firebase-admin/firestore");

if (!admin.apps.length) {
  admin.initializeApp();
}

const DATABASE_ID = "ai-studio-android-oyaplay-2b6eadb2-7578-4f15-afa8-139827287853";
const FIXED_TIME_LIMIT_MS = 180_000;
const FIXED_TIME_LIMIT_SEC = 180;
const CLOCK_GRACE_MS = 2_000;
const MIN_MOVE_INTERVAL_MS = 35;
const GRID_SIZE = 8;

const ALLOWED_GAME_IDS = new Set([
  "pop_the_balloon",
  "block_puzzle",
  "sky_climber",
  "type_rush",
  "runner_shooter"
]);

function getDb() {
  return getFirestore(admin.app(), DATABASE_ID);
}

function generateServerSeed() {
  return crypto.randomInt(100_000, 999_999_999);
}

function parseMoveLog(encoded) {
  if (!encoded || typeof encoded !== "string") return [];
  return encoded
    .split(";")
    .map((tok) => tok.split(":").map(Number))
    .filter((parts) => parts.length === 4 && parts.every(Number.isFinite))
    .map(([slotIndex, row, col, timestampOffsetMs]) => ({
      slotIndex,
      row,
      col,
      timestampOffsetMs
    }));
}

function parseRunnerInputLog(encoded) {
  if (!encoded || typeof encoded !== "string") return [];
  return encoded
    .split(";")
    .map((tok) => tok.split(":").map(Number))
    .filter((parts) => parts.length === 2 && parts.every(Number.isFinite))
    .map(([tick, xPermille]) => ({ tick, xPermille }));
}

function basePointsForLines(linesCleared) {
  if (linesCleared <= 0) return 0;
  if (linesCleared === 1) return 500;
  if (linesCleared === 2) return 1500;
  if (linesCleared === 3) return 3000;
  if (linesCleared === 4) return 5000;
  return 5000 + (linesCleared - 4) * 2000;
}

function isFiniteNonNegInt(n) {
  return Number.isFinite(n) && Math.floor(n) === n && n >= 0;
}

function verifyBlockMovesBasic(moves, claimedScore, timeLimitMs) {
  if (!isFiniteNonNegInt(claimedScore)) return { verified: false, reason: "Invalid score value." };
  if (moves.length === 0 && claimedScore > 0) {
    return { verified: false, reason: "Missing move log for non-zero score." };
  }
  let lastTs = -1;
  for (let i = 0; i < moves.length; i += 1) {
    const m = moves[i];
    if (!Number.isInteger(m.slotIndex) || m.slotIndex < 0 || m.slotIndex > 2) {
      return { verified: false, reason: `Move #${i} invalid tray slot.` };
    }
    if (!Number.isInteger(m.row) || !Number.isInteger(m.col) || m.row < 0 || m.row >= GRID_SIZE || m.col < 0 || m.col >= GRID_SIZE) {
      return { verified: false, reason: `Move #${i} out of 8x8 bounds.` };
    }
    if (m.timestampOffsetMs < 0 || m.timestampOffsetMs > timeLimitMs + CLOCK_GRACE_MS) {
      return { verified: false, reason: `Move #${i} outside 3-minute limit.` };
    }
    if (lastTs >= 0 && m.timestampOffsetMs < lastTs) {
      return { verified: false, reason: `Move #${i} timestamp went backwards.` };
    }
    if (i > 0 && lastTs > 0 && m.timestampOffsetMs - lastTs < MIN_MOVE_INTERVAL_MS) {
      return { verified: false, reason: `Move #${i} interval below human limit.` };
    }
    lastTs = m.timestampOffsetMs;
  }
  const maxPossiblePerMove = 45 + basePointsForLines(4) + 250 * Math.max(1, moves.length);
  const theoreticalCeiling = moves.length * maxPossiblePerMove;
  if (claimedScore > theoreticalCeiling) {
    return { verified: false, reason: `Claimed score ${claimedScore} exceeds ceiling ${theoreticalCeiling}.` };
  }
  return { verified: true, reason: `Validated ${moves.length} Block Puzzle moves.` };
}

function verifyRunnerPayload(claimedScore, extra, elapsedMs, timeLimitMs) {
  if (!isFiniteNonNegInt(claimedScore)) return { verified: false, reason: "Invalid score value." };
  if (extra.discarded === true || extra.discarded === "true") {
    return { verified: false, reason: "Disconnected run discarded." };
  }
  const hasExplicitTicks = extra.totalTicks !== undefined && extra.totalTicks !== null && extra.totalTicks !== "";
  const totalTicks = Number(hasExplicitTicks ? extra.totalTicks : Math.floor(elapsedMs / 16));
  const maxTicks = Math.ceil((timeLimitMs + CLOCK_GRACE_MS) / 16) + 4;
  if (!Number.isFinite(totalTicks) || totalTicks < 0 || totalTicks > maxTicks) {
    return { verified: false, reason: "Runner Shooter tick count exceeds 3-minute limit." };
  }
  if (claimedScore > 0 && totalTicks <= 0) {
    return { verified: false, reason: "Non-zero score with zero simulation ticks." };
  }
  if (hasExplicitTicks && elapsedMs > 0 && Math.abs(elapsedMs - totalTicks * 16) > 2_500) {
    return { verified: false, reason: "Elapsed time does not match simulation tick count." };
  }

  const inputs = parseRunnerInputLog(extra.inputLog || "");
  let lastTick = -1;
  for (let i = 0; i < inputs.length; i += 1) {
    const s = inputs[i];
    if (s.tick < 0 || s.tick > totalTicks) {
      return { verified: false, reason: `Runner input #${i} tick out of bounds.` };
    }
    if (lastTick >= 0 && s.tick < lastTick) {
      return { verified: false, reason: `Runner input #${i} tick went backwards.` };
    }
    if (s.xPermille < -1000 || s.xPermille > 1000) {
      return { verified: false, reason: `Runner input #${i} steering out of road bounds.` };
    }
    lastTick = s.tick;
  }

  // Exact scoring-equation cross-check when run breakdown stats are provided
  const hasStats =
    extra.kills !== undefined &&
    extra.barrelsDestroyed !== undefined &&
    extra.cashCollected !== undefined &&
    extra.survivalBonus !== undefined;
  if (hasStats) {
    const kills = Number(extra.kills);
    const barrels = Number(extra.barrelsDestroyed);
    const cash = Number(extra.cashCollected);
    const survivalBonus = Number(extra.survivalBonus);
    const longestCombo = Number(extra.longestCombo ?? 0);

    if (
      !isFiniteNonNegInt(kills) ||
      !isFiniteNonNegInt(barrels) ||
      !isFiniteNonNegInt(cash) ||
      !isFiniteNonNegInt(survivalBonus) ||
      !isFiniteNonNegInt(longestCombo)
    ) {
      return { verified: false, reason: "Invalid Runner Shooter breakdown stats." };
    }
    if (longestCombo > kills) {
      return { verified: false, reason: "Longest combo exceeds total kills." };
    }
    if (![0, 100, 200, 300].includes(survivalBonus)) {
      return { verified: false, reason: "Invalid survival bonus value." };
    }
    if (survivalBonus > 0 && elapsedMs < timeLimitMs - 3_000) {
      return { verified: false, reason: "Survival bonus claimed before 3-minute finish." };
    }
    const maxComboSum = (kills * (kills + 1)) / 2;
    const minScore = kills * 10 + kills * 5 + barrels * 5 + cash + survivalBonus;
    const maxScore = kills * 10 + maxComboSum * 5 + barrels * 5 + cash + survivalBonus;
    if (claimedScore < minScore || claimedScore > maxScore) {
      return {
        verified: false,
        reason: `Score ${claimedScore} violates Runner Shooter scoring bounds [${minScore}, ${maxScore}].`
      };
    }
  }

  if (claimedScore > 80_000) {
    return { verified: false, reason: `Claimed score ${claimedScore} exceeds Runner Shooter ceiling.` };
  }
  return { verified: true, reason: `Validated Runner Shooter run (${inputs.length} inputs, ${totalTicks} ticks).` };
}

function verifyRunVerdict(gameId, claimedScore, elapsedMs, taps, extra, timeLimitMs) {
  if (!isFiniteNonNegInt(claimedScore)) {
    return { verified: false, reason: "Invalid score value." };
  }
  if (!Number.isFinite(taps) || taps < 0) {
    return { verified: false, reason: "Invalid action count." };
  }
  if (!Number.isFinite(elapsedMs) || elapsedMs < 0 || elapsedMs > timeLimitMs + CLOCK_GRACE_MS) {
    return { verified: false, reason: `Duration ${elapsedMs}ms exceeds ${timeLimitMs}ms limit.` };
  }
  if (gameId === "block_puzzle") {
    return verifyBlockMovesBasic(parseMoveLog(extra.moveLog || ""), claimedScore, timeLimitMs);
  }
  if (gameId === "runner_shooter") {
    return verifyRunnerPayload(claimedScore, extra, elapsedMs, timeLimitMs);
  }
  if (claimedScore > 0 && taps <= 0) {
    return { verified: false, reason: "Non-zero score with zero actions." };
  }
  const ceiling = gameId === "pop_the_balloon" ? 25_000 : gameId === "sky_climber" ? 50_000 : 30_000;
  if (claimedScore > ceiling) {
    return { verified: false, reason: `Claimed score ${claimedScore} exceeds ceiling ${ceiling}.` };
  }
  if (elapsedMs > 0 && taps / Math.max(1, elapsedMs / 1000) > 25) {
    return { verified: false, reason: "Action rate exceeds human limit." };
  }
  return { verified: true, reason: "Timing and sanity checks passed." };
}

async function flagAccountForReview(db, uid, targetLabel, reason) {
  const safeReason = String(reason).slice(0, 240);
  const batch = db.batch();
  batch.update(db.collection("users").doc(uid), {
    flaggedForReview: true,
    flagReason: safeReason,
    updatedAt: admin.firestore.FieldValue.serverTimestamp()
  });
  batch.update(db.collection("players").doc(uid), {
    flaggedForReview: true,
    flagReason: safeReason,
    updatedAt: admin.firestore.FieldValue.serverTimestamp()
  });
  batch.set(db.collection("adminLogs").doc(), {
    actorUid: "system_anticheat",
    actorOyaId: "ANTICHEAT",
    action: "Flagged suspicious score",
    targetType: "user",
    targetId: uid,
    details: `${targetLabel}: ${safeReason}`.slice(0, 300),
    createdAt: admin.firestore.FieldValue.serverTimestamp()
  });
  await batch.commit();
}

/**
 * 1) Issues an authoritative server-side seed for Practice runs or 1v1 matches.
 * - mode: "practice" -> persists users/{uid}/gameRuns/{runId} with seedSource="server"
 * - mode: "match_seed" -> returns a fresh cryptographic server seed for creating a match
 */
exports.createGameRun = onCall(async (request) => {
  if (!request.auth?.uid) {
    throw new HttpsError("unauthenticated", "Sign in required.");
  }
  const uid = request.auth.uid;
  const gameId = String(request.data?.gameId || "");
  const mode = String(request.data?.mode || "practice");

  if (!ALLOWED_GAME_IDS.has(gameId)) {
    throw new HttpsError("invalid-argument", "Unsupported gameId.");
  }
  if (mode !== "practice" && mode !== "match_seed") {
    throw new HttpsError("invalid-argument", "Invalid mode.");
  }

  const seed = generateServerSeed();
  if (mode === "match_seed") {
    return {
      runId: "",
      seed,
      timeLimitSec: FIXED_TIME_LIMIT_SEC,
      seedSource: "server"
    };
  }

  const db = getDb();
  const runRef = db.collection("users").doc(uid).collection("gameRuns").doc();
  await runRef.set({
    userId: uid,
    gameId,
    seed,
    timeLimitSec: FIXED_TIME_LIMIT_SEC,
    status: "active",
    seedSource: "server",
    finalScore: 0,
    kills: 0,
    cashCollected: 0,
    longestCombo: 0,
    endReason: "",
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp()
  });

  return {
    runId: runRef.id,
    seed,
    timeLimitSec: FIXED_TIME_LIMIT_SEC,
    seedSource: "server"
  };
});

/**
 * 2) Verifies and records a completed Practice run on the server under
 * users/{uid}/gameStats/{gameId} and marks users/{uid}/gameRuns/{runId} completed.
 */
exports.recordPracticeRun = onCall(async (request) => {
  if (!request.auth?.uid) {
    throw new HttpsError("unauthenticated", "Sign in required.");
  }
  const uid = request.auth.uid;
  const data = request.data || {};
  const runId = String(data.runId || "");
  const gameId = String(data.gameId || "");
  const claimedScore = Number(data.claimedScore || 0);
  const elapsedMs = Number(data.timePlayedMs || 0);
  const taps = Number(data.tapCount || 0);
  const extra = data.extra && typeof data.extra === "object" ? data.extra : {};

  if (!runId || !ALLOWED_GAME_IDS.has(gameId)) {
    throw new HttpsError("invalid-argument", "runId and valid gameId required.");
  }

  const db = getDb();
  const runRef = db.collection("users").doc(uid).collection("gameRuns").doc(runId);
  const statsRef = db.collection("users").doc(uid).collection("gameStats").doc(gameId);

  const runSnap = await runRef.get();
  if (!runSnap.exists) {
    throw new HttpsError("not-found", "Game run not found.");
  }
  const runData = runSnap.data();
  if (runData.userId !== uid || runData.gameId !== gameId) {
    throw new HttpsError("permission-denied", "Run ownership mismatch.");
  }
  if (runData.status !== "active") {
    throw new HttpsError("failed-precondition", "Game run already finalized.");
  }

  // Server wall-clock anti-spoof: client cannot submit a 3-minute run seconds after seed issuance
  const createdMs = typeof runData.createdAt?.toMillis === "function" ? runData.createdAt.toMillis() : null;
  if (createdMs !== null) {
    const wallElapsedMs = Date.now() - createdMs;
    if (elapsedMs > wallElapsedMs + 6_000) {
      const reason = `Client duration (${elapsedMs}ms) exceeds server wall-clock (${wallElapsedMs}ms).`;
      await runRef.update({
        status: "flagged",
        endReason: reason.slice(0, 120),
        updatedAt: admin.firestore.FieldValue.serverTimestamp()
      });
      await flagAccountForReview(db, uid, `Practice ${gameId} (${runId})`, reason);
      return { verified: false, flagged: true, reason, bestScore: 0, isNewBest: false };
    }
  }

  const verdict = verifyRunVerdict(gameId, claimedScore, elapsedMs, taps, extra, FIXED_TIME_LIMIT_MS);
  if (!verdict.verified) {
    await runRef.update({
      status: "flagged",
      endReason: String(verdict.reason).slice(0, 120),
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    });
    await flagAccountForReview(db, uid, `Practice ${gameId} (${runId})`, verdict.reason);
    return { verified: false, flagged: true, reason: verdict.reason, bestScore: 0, isNewBest: false };
  }

  const kills = Math.max(0, Math.floor(Number(extra.kills || 0)));
  const cashCollected = Math.max(0, Math.floor(Number(extra.cashCollected || 0)));
  const longestCombo = Math.max(0, Math.floor(Number(extra.longestCombo || 0)));
  const endReason = String(extra.endReason || "").slice(0, 40);

  let bestScore = claimedScore;
  let isNewBest = true;

  await db.runTransaction(async (tx) => {
    const statsSnap = await tx.get(statsRef);
    if (statsSnap.exists) {
      const prev = statsSnap.data();
      const prevBest = Number(prev.bestScore || 0);
      isNewBest = claimedScore > prevBest;
      bestScore = Math.max(prevBest, claimedScore);
      tx.update(statsRef, {
        bestScore,
        lastScore: claimedScore,
        runsPlayed: Number(prev.runsPlayed || 0) + 1,
        totalKills: Number(prev.totalKills || 0) + kills,
        totalCash: Number(prev.totalCash || 0) + cashCollected,
        longestCombo: Math.max(Number(prev.longestCombo || 0), longestCombo),
        updatedAt: admin.firestore.FieldValue.serverTimestamp()
      });
    } else {
      tx.set(statsRef, {
        userId: uid,
        gameId,
        bestScore: claimedScore,
        lastScore: claimedScore,
        runsPlayed: 1,
        totalKills: kills,
        totalCash: cashCollected,
        longestCombo,
        updatedAt: admin.firestore.FieldValue.serverTimestamp()
      });
    }
    tx.update(runRef, {
      status: "completed",
      finalScore: claimedScore,
      kills,
      cashCollected,
      longestCombo,
      endReason,
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    });
  });

  return {
    verified: true,
    flagged: false,
    reason: verdict.reason,
    bestScore,
    isNewBest
  };
});

/**
 * 3) Verifies a completed 1v1 match score against the match record and flags suspect runs.
 */
exports.verifyMatchScore = onCall(async (request) => {
  if (!request.auth?.uid) {
    throw new HttpsError("unauthenticated", "Sign in required.");
  }
  const uid = request.auth.uid;
  const data = request.data || {};
  const matchId = String(data.matchId || "");
  const gameId = String(data.gameId || "");
  const score = Number(data.claimedScore || 0);
  const elapsedMs = Number(data.timePlayedMs || 0);
  const taps = Number(data.tapCount || 0);
  const extra = {
    moveLog: data.moveLog || "",
    inputLog: data.inputLog || "",
    totalTicks: data.totalTicks || 0,
    discarded: data.discarded || false,
    kills: data.kills,
    barrelsDestroyed: data.barrelsDestroyed,
    cashCollected: data.cashCollected,
    longestCombo: data.longestCombo,
    survivalBonus: data.survivalBonus
  };

  if (!matchId) {
    throw new HttpsError("invalid-argument", "matchId required.");
  }

  const db = getDb();
  const matchRef = db.collection("matches").doc(matchId);
  const matchSnap = await matchRef.get();
  if (!matchSnap.exists) {
    throw new HttpsError("not-found", "Match not found.");
  }
  const match = matchSnap.data();
  if (!Array.isArray(match.participantUids) || !match.participantUids.includes(uid)) {
    throw new HttpsError("permission-denied", "Not a match participant.");
  }
  if (match.status === "cancelled" || match.status === "disputed") {
    throw new HttpsError("failed-precondition", "Match is no longer accepting score submissions.");
  }
  if (gameId && match.gameId && gameId !== match.gameId) {
    throw new HttpsError("invalid-argument", "gameId does not match match record.");
  }

  const timeLimitMs = Math.min(Number(match.timeLimitSec || FIXED_TIME_LIMIT_SEC) * 1000, FIXED_TIME_LIMIT_MS);
  const verdict = verifyRunVerdict(match.gameId || gameId, score, elapsedMs, taps, extra, timeLimitMs);

  if (!verdict.verified) {
    await matchRef.update({
      replayStatus: "flagged",
      flagReason: String(verdict.reason).slice(0, 240),
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    });
    await flagAccountForReview(db, uid, `Match ${matchId}`, verdict.reason);
    return { verified: false, flagged: true, reason: verdict.reason };
  }

  await matchRef.update({
    replayStatus: "verified",
    updatedAt: admin.firestore.FieldValue.serverTimestamp()
  });

  return { verified: true, flagged: false, reason: verdict.reason };
});

// Paystack payment gateway functions (secret stays strictly server-side)
const paystack = require("./paystack");
exports.initPaystackTopUp = paystack.initPaystackTopUp;
exports.verifyPaystackTopUp = paystack.verifyPaystackTopUp;
exports.paystackWebhook = paystack.paystackWebhook;

// Pure verification helpers exposed for local unit testing
exports._internal = {
  verifyRunVerdict,
  verifyRunnerPayload,
  verifyBlockMovesBasic
};
