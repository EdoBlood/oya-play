# OYA PLAY Server-Side Cloud Functions

This folder lives **outside** `app/src/` so secrets and server logic never ship inside the Android APK.

## Deploying to Firebase
Requires the Firebase Blaze plan and the Firebase CLI:

```bash
cd functions
npm install
firebase functions:secrets:set PAYSTACK_SECRET_KEY
firebase deploy --only functions
```

## Paystack Webhook Setup
After deploying, copy the HTTPS URL printed for **`paystackWebhook`** and paste it into your **Paystack Dashboard → Settings → API Keys & Webhooks → Webhook URL** (same Test or Live mode as `PAYSTACK_SECRET_KEY`).

## Exported Functions
1. **`createGameRun`**: Issues a cryptographic server-side seed (`crypto.randomInt`) for Practice runs (`users/{uid}/gameRuns/{runId}`) and 1v1 matches (`mode: "match_seed"`).
2. **`recordPracticeRun`**: Validates completed Practice runs (`block_puzzle` move logs, `runner_shooter` input logs/ticks/ceilings) and updates `users/{uid}/gameStats/{gameId}`.
3. **`verifyMatchScore`**: Validates completed 1v1 match scores and flags suspicious runs into `adminLogs`.
4. **`initPaystackTopUp`**: Authenticated callable that initializes a Paystack checkout session using server-side pack pricing and returns a validated `https://checkout.paystack.com` URL.
5. **`verifyPaystackTopUp`**: Authenticated callable that verifies a payment reference with Paystack and atomically credits `users/{uid}.coins` + `users/{uid}/coinTransactions/paystack_{reference}` once.
6. **`paystackWebhook`**: HTTPS endpoint verifying `x-paystack-signature` (HMAC-SHA512) to idempotently credit completed `charge.success` payments even if the player closes the app.
