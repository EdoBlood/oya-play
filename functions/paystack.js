const crypto = require("node:crypto");
const { onCall, onRequest, HttpsError } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const admin = require("firebase-admin");
const { getFirestore } = require("firebase-admin/firestore");

const DATABASE_ID = "ai-studio-android-oyaplay-2b6eadb2-7578-4f15-afa8-139827287853";
const PAYSTACK_API_BASE = "https://api.paystack.co";
const ALLOWED_CHECKOUT_HOSTS = new Set(["checkout.paystack.com", "standard.paystack.co"]);
const REF_PATTERN = /^OYA-PS-[A-F0-9]{12,24}$/;
const CHANNEL_MAP = {
  card: "card",
  bank_transfer: "bank_transfer",
  ussd: "ussd"
};

// Authoritative server-side coin pack catalog. Clients pass only packId.
const COIN_PACKS = {
  starter_100: {
    id: "starter_100",
    title: "Starter Pack",
    coins: 100,
    bonusCoins: 0,
    totalCoins: 100,
    amountKobo: 50_000,
    currencyCode: "NGN"
  },
  popular_300: {
    id: "popular_300",
    title: "Player Pack",
    coins: 250,
    bonusCoins: 50,
    totalCoins: 300,
    amountKobo: 120_000,
    currencyCode: "NGN"
  },
  pro_650: {
    id: "pro_650",
    title: "Pro Pack",
    coins: 550,
    bonusCoins: 100,
    totalCoins: 650,
    amountKobo: 250_000,
    currencyCode: "NGN"
  },
  champ_1500: {
    id: "champ_1500",
    title: "Champion Pack",
    coins: 1200,
    bonusCoins: 300,
    totalCoins: 1500,
    amountKobo: 500_000,
    currencyCode: "NGN"
  }
};

const paystackSecretKey = defineSecret("PAYSTACK_SECRET_KEY");

function getDb() {
  if (!admin.apps.length) {
    admin.initializeApp();
  }
  return getFirestore(admin.app(), DATABASE_ID);
}

function getSecretKeyValue() {
  try {
    const val = paystackSecretKey.value();
    if (val && typeof val === "string" && val.trim().length > 0) {
      return val.trim();
    }
  } catch (_) {
    // Fallback for local/emulator invocations where defineSecret isn't bound
  }
  const envVal = process.env.PAYSTACK_SECRET_KEY;
  return envVal && envVal.trim().length > 0 ? envVal.trim() : "";
}

const BOOTSTRAPPED_ADMIN_EMAIL = "davidmoses2510@gmail.com";

async function isAdminAuth(db, auth) {
  if (!auth?.uid) return false;
  const email = String(auth.token?.email || "").trim().toLowerCase();
  const emailVerified = auth.token?.email_verified === true;
  if (emailVerified && email === BOOTSTRAPPED_ADMIN_EMAIL) {
    return true;
  }
  if (emailVerified && email) {
    const emailDoc = await db.collection("adminEmails").doc(email).get();
    if (emailDoc.exists) return true;
  }
  const adminDoc = await db.collection("admins").doc(auth.uid).get();
  return adminDoc.exists;
}

function generateOrderReference() {
  return `OYA-PS-${crypto.randomBytes(8).toString("hex").toUpperCase()}`;
}

function isAllowedCheckoutUrl(rawUrl) {
  if (!rawUrl || typeof rawUrl !== "string") return false;
  try {
    const parsed = new URL(rawUrl);
    return parsed.protocol === "https:" && ALLOWED_CHECKOUT_HOSTS.has(parsed.hostname.toLowerCase());
  } catch (_) {
    return false;
  }
}

function verifyWebhookSignature(rawBody, signatureHeader, secretKey) {
  if (!rawBody || !signatureHeader || !secretKey || typeof signatureHeader !== "string") {
    return false;
  }
  const expectedHex = crypto
    .createHmac("sha512", secretKey)
    .update(rawBody)
    .digest("hex");
  const expectedBuf = Buffer.from(expectedHex, "utf8");
  const actualBuf = Buffer.from(signatureHeader.trim().toLowerCase(), "utf8");
  if (expectedBuf.length !== actualBuf.length) {
    return false;
  }
  return crypto.timingSafeEqual(expectedBuf, actualBuf);
}

/**
 * Atomically credits a verified Paystack order once. Safe to call concurrently
 * from verifyPaystackTopUp and paystackWebhook without double-crediting.
 */
async function settlePaystackOrder(db, uid, reference, paystackTx) {
  const orderRef = db.collection("users").doc(uid).collection("paymentOrders").doc(reference);
  const userRef = db.collection("users").doc(uid);
  const ledgerRef = db.collection("users").doc(uid).collection("coinTransactions").doc(`paystack_${reference}`);

  return db.runTransaction(async (tx) => {
    const orderSnap = await tx.get(orderRef);
    if (!orderSnap.exists) {
      throw new HttpsError("not-found", "Payment order not found.");
    }
    const order = orderSnap.data();
    if (order.userId !== uid) {
      throw new HttpsError("permission-denied", "Payment order ownership mismatch.");
    }

    const userSnap = await tx.get(userRef);
    if (!userSnap.exists) {
      throw new HttpsError("not-found", "User account not found.");
    }
    const currentCoins = Number(userSnap.data().coins || 0);

    if (order.status === "credited") {
      return {
        status: "credited",
        alreadyCredited: true,
        coinsCredited: Number(order.coinsToCredit || 0),
        newBalance: currentCoins,
        message: "Payment already verified and credited."
      };
    }

    const txStatus = String(paystackTx?.status || "").toLowerCase();
    const txAmount = Number(paystackTx?.amount || 0);
    const txCurrency = String(paystackTx?.currency || "").toUpperCase();
    const txRef = String(paystackTx?.reference || "");

    if (txRef !== reference) {
      throw new HttpsError("invalid-argument", "Paystack reference mismatch.");
    }
    if (txStatus !== "success") {
      const normalized = txStatus === "abandoned" ? "abandoned" : txStatus === "failed" ? "failed" : "pending";
      tx.update(orderRef, {
        status: normalized,
        paystackStatus: txStatus,
        updatedAt: admin.firestore.FieldValue.serverTimestamp()
      });
      return {
        status: normalized,
        alreadyCredited: false,
        coinsCredited: 0,
        newBalance: currentCoins,
        message: normalized === "pending"
          ? "Payment is still pending confirmation from Paystack."
          : `Payment status: ${txStatus || "unsuccessful"}.`
      };
    }

    if (txAmount !== Number(order.amountKobo) || txCurrency !== String(order.currencyCode || "NGN").toUpperCase()) {
      tx.update(orderRef, {
        status: "failed",
        paystackStatus: "amount_or_currency_mismatch",
        updatedAt: admin.firestore.FieldValue.serverTimestamp()
      });
      throw new HttpsError("failed-precondition", "Payment amount or currency mismatch.");
    }

    const coinsToCredit = Number(order.coinsToCredit || 0);
    const newBalance = currentCoins + coinsToCredit;
    const txId = String(paystackTx?.id || "").slice(0, 64);

    tx.update(userRef, {
      coins: newBalance,
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    });
    tx.set(ledgerRef, {
      userId: uid,
      amount: coinsToCredit,
      reason: `Paystack Top-Up (${order.packTitle || "OYA Pack"})`,
      createdAt: admin.firestore.FieldValue.serverTimestamp()
    });
    tx.update(orderRef, {
      status: "credited",
      paystackStatus: "success",
      paystackTransactionId: txId,
      creditedAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    });

    return {
      status: "credited",
      alreadyCredited: false,
      coinsCredited: coinsToCredit,
      newBalance,
      message: `Verified! +${coinsToCredit} OYA Coins added to your wallet.`
    };
  });
}

/**
 * 1) Initializes a Paystack transaction for an authoritative server-defined coin pack.
 * Never accepts price or coin count from the client.
 */
exports.initPaystackTopUp = onCall({ secrets: [paystackSecretKey] }, async (request) => {
  if (!request.auth?.uid) {
    throw new HttpsError("unauthenticated", "Sign in required.");
  }
  const uid = request.auth.uid;
  const packId = String(request.data?.packId || "");
  const channelKey = String(request.data?.channel || "card").toLowerCase();
  const pack = COIN_PACKS[packId];
  if (!pack) {
    throw new HttpsError("invalid-argument", "Unsupported coin pack.");
  }
  const paystackChannel = CHANNEL_MAP[channelKey];
  if (!paystackChannel) {
    throw new HttpsError("invalid-argument", "Unsupported payment channel.");
  }

  const secretKey = getSecretKeyValue();
  if (!secretKey) {
    throw new HttpsError(
      "failed-precondition",
      "PAYSTACK_SECRET_KEY is not configured on Firebase Functions yet."
    );
  }

  const db = getDb();
  let email = String(request.auth.token?.email || "").trim();
  if (!email) {
    const userSnap = await db.collection("users").doc(uid).get();
    email = String(userSnap.data()?.email || "").trim();
  }
  if (!email || !email.includes("@")) {
    throw new HttpsError("failed-precondition", "A verified email address is required for Paystack checkout.");
  }

  const reference = generateOrderReference();
  const response = await fetch(`${PAYSTACK_API_BASE}/transaction/initialize`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${secretKey}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({
      email,
      amount: pack.amountKobo,
      currency: pack.currencyCode,
      reference,
      channels: [paystackChannel],
      metadata: {
        userId: uid,
        packId: pack.id,
        packTitle: pack.title,
        coinsToCredit: pack.totalCoins
      }
    })
  });

  const payload = await response.json().catch(() => ({}));
  const authorizationUrl = String(payload?.data?.authorization_url || "");
  if (!response.ok || payload?.status !== true || !isAllowedCheckoutUrl(authorizationUrl)) {
    throw new HttpsError(
      "internal",
      String(payload?.message || "Could not initialize Paystack checkout.")
    );
  }

  const batch = db.batch();
  const orderRef = db.collection("users").doc(uid).collection("paymentOrders").doc(reference);
  const lookupRef = db.collection("paymentRefs").doc(reference);
  const now = admin.firestore.FieldValue.serverTimestamp();

  batch.set(orderRef, {
    reference,
    userId: uid,
    email,
    packId: pack.id,
    packTitle: pack.title,
    coinsToCredit: pack.totalCoins,
    amountKobo: pack.amountKobo,
    currencyCode: pack.currencyCode,
    channel: channelKey,
    status: "pending",
    paystackStatus: "initialized",
    paystackTransactionId: "",
    authorizationUrl,
    createdAt: now,
    updatedAt: now
  });
  batch.set(lookupRef, {
    reference,
    userId: uid,
    createdAt: now
  });
  await batch.commit();

  return {
    reference,
    authorizationUrl,
    amountKobo: pack.amountKobo,
    coinsToCredit: pack.totalCoins,
    currencyCode: pack.currencyCode,
    status: "pending"
  };
});

/**
 * 2) Verifies a Paystack transaction server-side by reference and atomically
 * credits OYA Coins if payment succeeded and amount/currency match.
 */
exports.verifyPaystackTopUp = onCall({ secrets: [paystackSecretKey] }, async (request) => {
  if (!request.auth?.uid) {
    throw new HttpsError("unauthenticated", "Sign in required.");
  }
  const uid = request.auth.uid;
  const reference = String(request.data?.reference || "").trim().toUpperCase();
  if (!REF_PATTERN.test(reference)) {
    throw new HttpsError("invalid-argument", "Invalid payment reference.");
  }

  const db = getDb();
  let targetUid = uid;
  let orderRef = db.collection("users").doc(targetUid).collection("paymentOrders").doc(reference);
  let orderSnap = await orderRef.get();

  if (!orderSnap.exists) {
    const isAdmin = await isAdminAuth(db, request.auth);
    if (!isAdmin) {
      throw new HttpsError("not-found", "Payment order not found.");
    }
    const lookupSnap = await db.collection("paymentRefs").doc(reference).get();
    if (!lookupSnap.exists) {
      throw new HttpsError("not-found", "Payment order reference not found.");
    }
    targetUid = String(lookupSnap.data()?.userId || "");
    if (!targetUid) {
      throw new HttpsError("not-found", "Payment order owner missing.");
    }
    orderRef = db.collection("users").doc(targetUid).collection("paymentOrders").doc(reference);
    orderSnap = await orderRef.get();
    if (!orderSnap.exists) {
      throw new HttpsError("not-found", "Payment order not found.");
    }
  }

  const existing = orderSnap.data();
  if (existing.userId !== targetUid) {
    throw new HttpsError("permission-denied", "Order ownership mismatch.");
  }
  if (existing.status === "credited") {
    const userSnap = await db.collection("users").doc(targetUid).get();
    return {
      status: "credited",
      alreadyCredited: true,
      coinsCredited: Number(existing.coinsToCredit || 0),
      newBalance: Number(userSnap.data()?.coins || 0),
      message: "Payment already verified and credited."
    };
  }

  const secretKey = getSecretKeyValue();
  if (!secretKey) {
    throw new HttpsError(
      "failed-precondition",
      "PAYSTACK_SECRET_KEY is not configured on Firebase Functions yet."
    );
  }

  const verifyResp = await fetch(
    `${PAYSTACK_API_BASE}/transaction/verify/${encodeURIComponent(reference)}`,
    {
      method: "GET",
      headers: {
        Authorization: `Bearer ${secretKey}`
      }
    }
  );
  const verifyPayload = await verifyResp.json().catch(() => ({}));
  if (!verifyResp.ok || verifyPayload?.status !== true || !verifyPayload?.data) {
    throw new HttpsError(
      "internal",
      String(verifyPayload?.message || "Paystack verification failed.")
    );
  }

  return settlePaystackOrder(db, targetUid, reference, verifyPayload.data);
});

/**
 * 3) Paystack webhook endpoint (HTTPS) signed with HMAC-SHA512 (x-paystack-signature).
 * Credits verified charge.success events even if the player closed the app.
 */
exports.paystackWebhook = onRequest({ secrets: [paystackSecretKey] }, async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).send("Method Not Allowed");
    return;
  }

  const secretKey = getSecretKeyValue();
  if (!secretKey) {
    res.status(503).send("Webhook secret not configured");
    return;
  }

  const signature = req.get("x-paystack-signature") || "";
  if (!verifyWebhookSignature(req.rawBody, signature, secretKey)) {
    res.status(401).send("Invalid signature");
    return;
  }

  const event = String(req.body?.event || "");
  if (event !== "charge.success") {
    res.status(200).json({ received: true, ignored: true });
    return;
  }

  const txData = req.body?.data || {};
  const reference = String(txData.reference || "").trim().toUpperCase();
  if (!REF_PATTERN.test(reference)) {
    res.status(200).json({ received: true, skipped: "unrecognized_reference" });
    return;
  }

  try {
    const db = getDb();
    const lookupSnap = await db.collection("paymentRefs").doc(reference).get();
    if (!lookupSnap.exists) {
      res.status(200).json({ received: true, skipped: "order_not_found" });
      return;
    }
    const uid = String(lookupSnap.data()?.userId || "");
    if (!uid) {
      res.status(200).json({ received: true, skipped: "missing_uid" });
      return;
    }

    await settlePaystackOrder(db, uid, reference, txData);
    res.status(200).json({ received: true });
  } catch (err) {
    console.error("paystackWebhook error", err);
    res.status(500).send("Internal error");
  }
});

exports.COIN_PACKS = COIN_PACKS;
