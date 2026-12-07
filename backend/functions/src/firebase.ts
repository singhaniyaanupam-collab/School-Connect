import * as admin from "firebase-admin";
import { getAuth } from "firebase-admin/auth";
import { getDatabase } from "firebase-admin/database";
import { getFirestore } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";

export const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-schoolco-cea14945-d288-4d82-be8d-e28c9effd720";

export const DEFAULT_SCHOOL_ID = "schoolconnect_main";
export const BOOTSTRAP_ADMIN_EMAIL = "singhaniyaanupam@gmail.com";

export function ensureAdminApp(): admin.app.App {
  if (admin.apps.length > 0 && admin.apps[0]) {
    return admin.apps[0];
  }
  const databaseURL = process.env.FIREBASE_DATABASE_URL || undefined;
  return admin.initializeApp(databaseURL ? { databaseURL } : undefined);
}

export function getDb() {
  return getFirestore(ensureAdminApp(), DATABASE_ID);
}

export function getRtdb() {
  return getDatabase(ensureAdminApp());
}

export function getAdminAuth() {
  return getAuth(ensureAdminApp());
}

export function getAdminMessaging() {
  return getMessaging(ensureAdminApp());
}
