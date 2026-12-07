import * as crypto from "crypto";
import * as admin from "firebase-admin";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { defineSecret } from "firebase-functions/params";
import Razorpay from "razorpay";
import { DATABASE_ID, getAdminMessaging, getDb } from "./firebase";

export {
  startBusTrip,
  endBusTrip,
  adminForceEndTrip,
  ingestDriverLocation,
  registerGpsDevice,
  updateBusGpsConfig,
  syncMyAccessClaims,
} from "./transport/tripCallable";

export {
  ingestHardwareLocation,
  simulateHardwareTrackerPing,
} from "./transport/hardwareWebhook";

export {
  onStudentTransportChanged,
  onTransportRouteChanged,
} from "./transport/claimsSync";

const RAZORPAY_KEY_ID = defineSecret("RAZORPAY_KEY_ID");
const RAZORPAY_KEY_SECRET = defineSecret("RAZORPAY_KEY_SECRET");

/**
 * Creates a server-side Razorpay Order for an authentic parent invoice.
 */
export const createRazorpayOrder = onCall(
  { secrets: [RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET] },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Authentication required.");
    }
    const { invoiceId, amount } = request.data as { invoiceId: string; amount: number };
    if (!invoiceId || !Number.isInteger(amount) || amount <= 0) {
      throw new HttpsError("invalid-argument", "Valid invoiceId and positive integer amount required.");
    }

    const db = getDb();
    const invoiceSnap = await db.collection("feeInvoices").doc(invoiceId).get();
    if (!invoiceSnap.exists) {
      throw new HttpsError("not-found", "Invoice not found.");
    }
    const invoice = invoiceSnap.data()!;
    const parentUids: string[] = invoice.parentUids || [];
    const email = (request.auth.token.email || "").toLowerCase();
    if (!parentUids.includes(request.auth.uid) && invoice.parentEmail !== email) {
      throw new HttpsError("permission-denied", "You are not authorized for this invoice.");
    }
    if (amount > (invoice.pendingAmount || 0)) {
      throw new HttpsError("failed-precondition", "Amount exceeds pending invoice balance.");
    }

    const razorpay = new Razorpay({
      key_id: RAZORPAY_KEY_ID.value(),
      key_secret: RAZORPAY_KEY_SECRET.value(),
    });

    const order = await razorpay.orders.create({
      amount: amount * 100, // INR paise
      currency: "INR",
      receipt: `sc_${invoiceId}_${Date.now()}`,
      notes: { invoiceId, studentId: invoice.studentId, parentUid: request.auth.uid },
    });

    return { orderId: order.id, amount: order.amount, currency: order.currency };
  }
);

/**
 * Verifies Razorpay HMAC-SHA256 payment signature before marking payment verified,
 * issuing receipt number, and updating invoice paid/pending balance atomically.
 */
export const verifyRazorpayPayment = onCall(
  { secrets: [RAZORPAY_KEY_SECRET] },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Authentication required.");
    }
    const { paymentDocId, razorpayOrderId, razorpayPaymentId, razorpaySignature } = request.data as {
      paymentDocId: string;
      razorpayOrderId: string;
      razorpayPaymentId: string;
      razorpaySignature: string;
    };

    if (!paymentDocId || !razorpayOrderId || !razorpayPaymentId || !razorpaySignature) {
      throw new HttpsError("invalid-argument", "All Razorpay signature fields are required.");
    }

    const expectedSignature = crypto
      .createHmac("sha256", RAZORPAY_KEY_SECRET.value())
      .update(`${razorpayOrderId}|${razorpayPaymentId}`)
      .digest("hex");

    const db = getDb();
    if (expectedSignature !== razorpaySignature) {
      await db.collection("feePayments").doc(paymentDocId).update({
        status: "failed",
        remarks: "Signature mismatch rejected by server",
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
      throw new HttpsError("permission-denied", "Payment signature verification failed.");
    }

    const receiptNumber = `RCP-${Date.now().toString().slice(-6)}`;

    await db.runTransaction(async (tx) => {
      const payRef = db.collection("feePayments").doc(paymentDocId);
      const paySnap = await tx.get(payRef);
      if (!paySnap.exists) throw new HttpsError("not-found", "Payment record not found.");
      const payData = paySnap.data()!;
      if (payData.status === "verified") return;

      const invRef = db.collection("feeInvoices").doc(payData.invoiceId);
      const invSnap = await tx.get(invRef);
      if (!invSnap.exists) throw new HttpsError("not-found", "Invoice not found.");
      const inv = invSnap.data()!;

      const net = Math.max(0, (inv.totalAmount || 0) - (inv.discountAmount || 0) + (inv.lateFeeAmount || 0));
      const newPaid = Math.min(net, (inv.paidAmount || 0) + (payData.amount || 0));
      const newPending = Math.max(0, net - newPaid);
      const invStatus = newPending === 0 ? "paid" : newPaid > 0 ? "partial" : "pending";

      tx.update(payRef, {
        status: "verified",
        razorpayOrderId,
        razorpayPaymentId,
        receiptNumber,
        verifiedByUid: "cloud_function_razorpay",
        remarks: "Verified via Razorpay HMAC-SHA256",
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });

      tx.update(invRef, {
        paidAmount: newPaid,
        pendingAmount: newPending,
        status: invStatus,
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    });

    return { verified: true, receiptNumber };
  }
);

/**
 * Broadcasts FCM push notification whenever a notification document is created.
 */
export const dispatchNotificationPush = onDocumentCreated(
  { document: "notifications/{notifId}", database: DATABASE_ID },
  async (event) => {
    const data = event.data?.data();
    if (!data) return;

    const topic = data.targetUid === "ALL" ? "school_all" : `user_${data.targetUid}`;
    await getAdminMessaging().send({
      topic,
      notification: {
        title: data.title || "ST. John's School Update",
        body: data.body || "",
      },
      data: {
        type: String(data.type || "notice"),
        targetClassId: String(data.targetClassId || "ALL"),
      },
    });
  }
);
