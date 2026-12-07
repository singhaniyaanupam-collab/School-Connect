const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const admin = require("firebase-admin");
const crypto = require("crypto");

admin.initializeApp();

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-schoolco-cea14945-d288-4d82-be8d-e28c9effd720";

function getDb() {
  return admin.firestore(admin.app(), DATABASE_ID);
}

/**
 * Creates a Razorpay order on the backend using secret credentials from process.env.
 */
exports.createRazorpayOrder = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Sign in required to initiate fee payment.");
  }

  const { invoiceId, amountPaise } = request.data || {};
  if (!invoiceId || typeof amountPaise !== "number" || amountPaise <= 0) {
    throw new HttpsError("invalid-argument", "Valid invoiceId and positive amountPaise are required.");
  }

  const keyId = process.env.RAZORPAY_KEY_ID;
  const keySecret = process.env.RAZORPAY_KEY_SECRET;
  if (!keyId || !keySecret) {
    throw new HttpsError("failed-precondition", "Razorpay credentials are not configured on backend.");
  }

  const db = getDb();
  const invSnap = await db.collection("feeInvoices").doc(invoiceId).get();
  if (!invSnap.exists) {
    throw new HttpsError("not-found", "Fee invoice not found.");
  }

  const response = await fetch("https://api.razorpay.com/v1/orders", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: "Basic " + Buffer.from(`${keyId}:${keySecret}`).toString("base64"),
    },
    body: JSON.stringify({
      amount: Math.round(amountPaise),
      currency: "INR",
      receipt: `sc_${invoiceId}_${Date.now()}`.slice(0, 40),
    }),
  });

  if (!response.ok) {
    throw new HttpsError("internal", "Failed to create Razorpay order.");
  }

  const order = await response.json();
  return { orderId: order.id, amount: order.amount, currency: order.currency, keyId };
});

/**
 * Verifies Razorpay HMAC-SHA256 signature server-side before marking payment verified
 * and updating the parent FeeInvoice balance atomically.
 */
exports.verifyRazorpayPayment = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Sign in required.");
  }

  const { paymentId, razorpayOrderId, razorpayPaymentId, razorpaySignature } = request.data || {};
  if (!paymentId || !razorpayOrderId || !razorpayPaymentId || !razorpaySignature) {
    throw new HttpsError("invalid-argument", "Missing Razorpay verification fields.");
  }

  const keySecret = process.env.RAZORPAY_KEY_SECRET;
  if (!keySecret) {
    throw new HttpsError("failed-precondition", "Razorpay secret is not configured.");
  }

  const expectedSignature = crypto
    .createHmac("sha256", keySecret)
    .update(`${razorpayOrderId}|${razorpayPaymentId}`)
    .digest("hex");

  const sigBuf = Buffer.from(String(razorpaySignature));
  const expBuf = Buffer.from(expectedSignature);
  if (sigBuf.length !== expBuf.length || !crypto.timingSafeEqual(sigBuf, expBuf)) {
    throw new HttpsError("permission-denied", "Invalid Razorpay payment signature.");
  }

  const db = getDb();
  const paymentRef = db.collection("feePayments").doc(paymentId);

  await db.runTransaction(async (tx) => {
    const payDoc = await tx.get(paymentRef);
    if (!payDoc.exists) throw new HttpsError("not-found", "Payment record not found.");
    const payment = payDoc.data();
    if (payment.status === "verified") return;

    const invRef = db.collection("feeInvoices").doc(payment.invoiceId);
    const invDoc = await tx.get(invRef);
    if (!invDoc.exists) throw new HttpsError("not-found", "Fee invoice not found.");
    const inv = invDoc.data();

    const netTotal = Math.max(0, (inv.totalAmount || 0) - (inv.discountAmount || 0) + (inv.lateFeeAmount || 0));
    const newPaid = Math.min(netTotal, (inv.paidAmount || 0) + (payment.amount || 0));
    const newPending = Math.max(0, netTotal - newPaid);
    const nextStatus = newPending === 0 ? "paid" : newPaid > 0 ? "partial" : "pending";

    tx.update(paymentRef, {
      status: "verified",
      razorpayOrderId,
      razorpayPaymentId,
      receiptNumber: `RCP-${Date.now().toString().slice(-6)}`,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    tx.update(invRef, {
      paidAmount: newPaid,
      pendingAmount: newPending,
      status: nextStatus,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
  });

  return { verified: true };
});

/**
 * Dispatches FCM push notifications when a new notice is published.
 */
exports.onNoticePublished = onDocumentCreated(
  { document: "notices/{noticeId}", database: DATABASE_ID },
  async (event) => {
    const notice = event.data?.data();
    if (!notice || !notice.published) return;
    const topic =
      notice.targetClassId === "ALL" ? "school_all" : `class_${notice.targetClassId}`;
    await admin.messaging().send({
      topic,
      notification: {
        title: notice.title,
        body: String(notice.body || "").slice(0, 140),
      },
      data: {
        noticeId: event.params.noticeId,
        category: notice.category || "general",
      },
    });
  }
);
