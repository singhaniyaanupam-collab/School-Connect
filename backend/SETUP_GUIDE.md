# SchoolConnect Backend, Razorpay & Deployment Guide

## 1. Provisioned Firebase Environment
- **Firebase Project ID**: `gen-lang-client-0817858928`
- **Named Firestore Database ID**: `ai-studio-android-schoolco-cea14945-d288-4d82-be8d-e28c9effd720`
- **Bootstrap Super Admin Email**: `singhaniyaanupam@gmail.com` (verified Google Sign-In auto-provisions `/admins/{uid}` and Super Admin dashboard access).
- **Zero-Trust Security Rules**: Implemented in `/firestore.rules` and verified against the local Firestore Emulator in `/firestore.test.js`.

## 2. Authentication Architecture (Android Credential Manager)
This Android application uses **Jetpack Credential Manager Google Sign-In** (`GetSignInWithGoogleOption` / `GetGoogleIdOption`) wired to Firebase Authentication, with zero anonymous sign-in or email/password flows:
- **Bootstrap Admin**: `singhaniyaanupam@gmail.com` (`email_verified == true`).
- **Teachers**: Admin adds a teacher in the Super Admin Dashboard -> Teachers tab -> automatically writes `/teachers/{id}` and `/teacherInvites/{emailLower}` with assigned classes and delegated permissions (`canPublishNotices`, `canManageExams`, `canApproveLeaves`).
- **Parents**: Parent signs in with Google, can update their mobile number in Profile, and submit a **Link Child** request with their admission number & registered mobile number (or Admin pre-assigns `parentEmail`/`parentUids` on the Student profile).

> **Manual Console Step for Phone OTP Authentication (Optional)**: If you also want SMS Phone OTP login on top of Google Sign-In, enable **Phone** in Firebase Console -> Authentication -> Sign-in method, add your release SHA-1/SHA-256 fingerprints, and attach the resulting Phone provider UI.

## 3. Razorpay Cloud Functions Setup
The reference Cloud Functions source in `/backend/functions/src/index.ts` handles:
1. `createRazorpayOrder`: Validates parent ownership and pending balance, then creates a Razorpay order using server-side secret keys.
2. `verifyRazorpayPayment`: Verifies the HMAC-SHA256 signature (`razorpay_order_id|razorpay_payment_id`) using `RAZORPAY_KEY_SECRET`, marks `feePayments` as `verified`, generates a receipt number, and atomically updates `feeInvoices` `paidAmount`/`pendingAmount`/`status`.
3. `dispatchNotificationPush`: Sends FCM push notifications whenever documents are added to `/notifications/{notifId}`.

### Deploying Cloud Functions & Secrets
1. Upgrade your Firebase project to the **Blaze** plan (required for outbound Razorpay API calls from Cloud Functions).
2. Store your Razorpay keys securely using Firebase Secrets (never put `RAZORPAY_KEY_SECRET` in Android `.env` or client Kotlin code):
   ```bash
   cd backend/functions
   npm install
   firebase functions:secrets:set RAZORPAY_KEY_ID
   firebase functions:secrets:set RAZORPAY_KEY_SECRET
   npm run deploy
   ```
3. In the Android app **Super Admin Dashboard -> Operations -> School Settings**, enter only the **public** `Razorpay Key ID`.

## 4. Firebase Cloud Storage & FCM (Manual Console Steps)
- **Images/Photos in Android**: The Android app uses the zero-permission Android Photo Picker (`PickVisualMedia`) and stores compressed Base64 campus gallery / student photos directly inside Firestore (`< 180 KB` JPEG) so Campus Carousel & Student Avatars work immediately with zero Storage bucket setup.
- **Large File Storage Rules**: If you enable Firebase Cloud Storage in the Firebase Console, deploy `/storage.rules`:
  ```bash
  firebase deploy --only storage
  ```
- **FCM Push Delivery**: In-app real-time Firestore notification listeners and Notification Bell badges are live out of the box. To deliver background OS push trays via `dispatchNotificationPush`, register `FirebaseMessagingService` and subscribe to topics `school_all` / `user_<uid>`.

## 5. Testing Firestore Rules Locally
```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```
