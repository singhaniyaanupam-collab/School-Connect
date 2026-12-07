const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_1";
const ADMIN_EMAIL = "singhaniyaanupam@gmail.com";
const TEACHER_UID = "teacher_uid_1";
const TEACHER_EMAIL = "teacher@schoolconnect.edu";
const ACCOUNTANT_UID = "accountant_uid_1";
const ACCOUNTANT_EMAIL = "accounts@schoolconnect.edu";
const PARENT_UID = "parent_uid_1";
const PARENT_EMAIL = "parent@example.com";
const OTHER_PARENT_UID = "other_parent_uid_2";
const OTHER_PARENT_EMAIL = "other@example.com";
const SCHOOL_ID = "schoolconnect_main";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

function adminCtx() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function unverifiedAdminSpoofCtx() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

function teacherCtx() {
  return testEnv.authenticatedContext(TEACHER_UID, {
    email: TEACHER_EMAIL,
    email_verified: true,
  });
}

function accountantCtx() {
  return testEnv.authenticatedContext(ACCOUNTANT_UID, {
    email: ACCOUNTANT_EMAIL,
    email_verified: true,
  });
}

function parentCtx() {
  return testEnv.authenticatedContext(PARENT_UID, {
    email: PARENT_EMAIL,
    email_verified: true,
  });
}

function otherParentCtx() {
  return testEnv.authenticatedContext(OTHER_PARENT_UID, {
    email: OTHER_PARENT_EMAIL,
    email_verified: true,
  });
}

test("Unauthenticated users are denied across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("students").get());
  await assertFails(db.collection("notices").where("published", "==", true).get());
  await assertFails(db.collection("users").doc(PARENT_UID).get());
  await assertFails(db.collection("feeInvoices").get());
});

test("Email spoofing with email_verified=false cannot gain Admin access", async () => {
  const spoofDb = unverifiedAdminSpoofCtx().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    spoofDb.collection("admins").doc("spoof_uid").set({
      uid: "spoof_uid",
      email: ADMIN_EMAIL,
      displayName: "Spoof",
      createdAt: now,
    })
  );
  await assertFails(
    spoofDb.collection("schoolSettings").doc("profile").set({
      schoolId: SCHOOL_ID,
      schoolName: "Spoofed School",
      currentSession: "2026-2027",
      academicSessions: ["2026-2027"],
      homeworkSubmissionEnabled: true,
      gpsTrackingConfigured: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Parents cannot self-escalate role to admin or teacher on /users", async () => {
  const pDb = parentCtx().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    pDb.collection("users").doc(PARENT_UID).set({
      userId: PARENT_UID,
      email: PARENT_EMAIL,
      displayName: "Parent User",
      phoneNumber: "9999999999",
      role: "admin",
      assignedClassIds: [],
      assignedSubjects: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    pDb.collection("users").doc(PARENT_UID).set({
      userId: PARENT_UID,
      email: PARENT_EMAIL,
      displayName: "Parent User",
      phoneNumber: "9999999999",
      role: "parent",
      assignedClassIds: [],
      assignedSubjects: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    pDb.collection("users").doc(PARENT_UID).update({
      role: "teacher",
      updatedAt: now,
    })
  );
});

test("Multi-tenant parent isolation on students, feeInvoices, and parentLinkRequests", async () => {
  const now = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("students").doc("stu_1").set({
      admissionNumber: "ADM-101",
      admissionDate: "2024-04-02",
      aadharNumber: "123456789012",
      fullName: "Aarav Sharma",
      classId: "cls_6a",
      className: "Grade 6",
      section: "A",
      rollNumber: "12",
      academicSession: "2026-2027",
      classTeacherName: "Ms. Rao",
      parentName: "Rohan Sharma",
      parentPhone: "9876543210",
      parentEmail: PARENT_EMAIL,
      parentUids: [PARENT_UID],
      teacherEmails: [TEACHER_EMAIL],
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("feeInvoices").doc("inv_1").set({
      studentId: "stu_1",
      studentName: "Aarav Sharma",
      classId: "cls_6a",
      className: "Grade 6 - A",
      academicSession: "2026-2027",
      title: "Term 1 Tuition",
      totalAmount: 15000,
      discountAmount: 0,
      lateFeeAmount: 0,
      paidAmount: 0,
      pendingAmount: 15000,
      dueDate: "2026-12-15",
      dueMonths: ["April", "May", "June"],
      status: "pending",
      installments: ["Installment 1 of 1: ₹15000"],
      parentUids: [PARENT_UID],
      parentEmail: PARENT_EMAIL,
      createdAt: now,
      updatedAt: now,
    });
  });

  const pDb = parentCtx().firestore();
  const otherDb = otherParentCtx().firestore();

  await assertSucceeds(pDb.collection("students").where("parentUids", "array-contains", PARENT_UID).get());
  await assertSucceeds(pDb.collection("feeInvoices").where("parentEmail", "==", PARENT_EMAIL).get());

  await assertFails(otherDb.collection("students").doc("stu_1").get());
  await assertFails(otherDb.collection("feeInvoices").doc("inv_1").get());
  await assertFails(otherDb.collection("students").get());
});

test("Parents can submit pending_verification payments & link requests, but cannot self-verify", async () => {
  const now = new Date(Date.now() - 1000);
  const pDb = parentCtx().firestore();

  await assertSucceeds(
    pDb.collection("parentLinkRequests").doc("req_1").set({
      parentUid: PARENT_UID,
      parentName: "Rohan Sharma",
      parentEmail: PARENT_EMAIL,
      parentPhone: "9876543210",
      admissionNumber: "ADM-101",
      status: "pending",
      resolvedStudentId: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    pDb.collection("feePayments").doc("pay_forged").set({
      invoiceId: "inv_1",
      studentId: "stu_1",
      studentName: "Aarav Sharma",
      parentUid: PARENT_UID,
      parentUids: [PARENT_UID],
      parentEmail: PARENT_EMAIL,
      amount: 15000,
      paymentMethod: "razorpay",
      status: "verified",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    pDb.collection("feePayments").doc("pay_valid").set({
      invoiceId: "inv_1",
      studentId: "stu_1",
      studentName: "Aarav Sharma",
      parentUid: PARENT_UID,
      parentUids: [PARENT_UID],
      parentEmail: PARENT_EMAIL,
      amount: 15000,
      paymentMethod: "razorpay",
      razorpayOrderId: "order_123",
      razorpayPaymentId: "pay_123",
      receiptNumber: "",
      status: "pending_verification",
      remarks: "",
      verifiedByUid: "",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Unpublished exam results are hidden from parents; teachers can write unpublished marks & attendance", async () => {
  const now = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("teacherInvites").doc(TEACHER_EMAIL).set({
      email: TEACHER_EMAIL,
      name: "Ms. Rao",
      teacherId: "tch_1",
      assignedClassIds: ["cls_6a"],
      assignedSubjects: ["Math"],
      canPublishNotices: true,
      canManageExams: true,
      canApproveLeaves: true,
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("examResults").doc("res_draft").set({
      examId: "ex_1",
      examTitle: "Midterm",
      studentId: "stu_1",
      studentName: "Aarav Sharma",
      classId: "cls_6a",
      className: "Grade 6 - A",
      published: false,
      subjectMarks: { Math: 92 },
      totalObtained: 92,
      totalMaximum: 100,
      percentage: 92.0,
      grade: "A+",
      remarks: "Great",
      parentUids: [PARENT_UID],
      parentEmail: PARENT_EMAIL,
      teacherEmails: [TEACHER_EMAIL],
      enteredByUid: TEACHER_UID,
      createdAt: now,
      updatedAt: now,
    });
  });

  const pDb = parentCtx().firestore();
  const tDb = teacherCtx().firestore();
  const aDb = adminCtx().firestore();

  await assertFails(pDb.collection("examResults").doc("res_draft").get());
  await assertSucceeds(tDb.collection("examResults").doc("res_draft").get());
  await assertSucceeds(
    tDb.collection("attendance").doc("stu_1_2026-11-20").set({
      studentId: "stu_1",
      studentName: "Aarav Sharma",
      admissionNumber: "ADM-101",
      classId: "cls_6a",
      className: "Grade 6 - A",
      date: "2026-11-20",
      monthKey: "2026-11",
      status: "present",
      remarks: "",
      markedByUid: TEACHER_UID,
      markedByName: "Ms. Rao",
      parentUids: [PARENT_UID],
      parentEmail: PARENT_EMAIL,
      teacherEmails: [TEACHER_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Teacher cannot publish results; only admin can
  await assertFails(tDb.collection("examResults").doc("res_draft").update({ published: true, updatedAt: now }));
  await assertSucceeds(aDb.collection("examResults").doc("res_draft").update({ published: true, updatedAt: now }));
  await assertSucceeds(pDb.collection("examResults").where("published", "==", true).where("parentUids", "array-contains", PARENT_UID).get());
});

test("Audit logs are append-only for admins/teachers and immutable once written", async () => {
  const now = new Date(Date.now() - 1000);
  const aDb = adminCtx().firestore();
  await assertSucceeds(
    aDb.collection("auditLogs").doc("log_1").set({
      actorUid: ADMIN_UID,
      actorEmail: ADMIN_EMAIL,
      actorRole: "admin",
      action: "TEST_AUDIT",
      targetCollection: "students",
      targetDocId: "stu_1",
      summary: "Verified audit",
      createdAt: now,
    })
  );
  await assertFails(aDb.collection("auditLogs").doc("log_1").update({ summary: "Tampered" }));
  await assertFails(aDb.collection("auditLogs").doc("log_1").delete());
});

test("Teachers can read students via classId assignment or teacherEmails, and Admins can delete students & teachers", async () => {
  const now = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("teacherInvites").doc(TEACHER_EMAIL).set({
      email: TEACHER_EMAIL,
      name: "Ms. Rao",
      teacherId: "tch_1",
      assignedClassIds: ["cls_6a"],
      assignedSubjects: ["Math"],
      canPublishNotices: true,
      canManageExams: true,
      canApproveLeaves: true,
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("teachers").doc("tch_1").set({
      userId: TEACHER_UID,
      email: TEACHER_EMAIL,
      name: "Ms. Rao",
      phone: "9988776655",
      assignedClassIds: ["cls_6a"],
      assignedSubjects: ["Math"],
      canPublishNotices: true,
      canManageExams: true,
      canApproveLeaves: true,
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("students").doc("stu_cls_only").set({
      admissionNumber: "ADM-202",
      fullName: "Diya Verma",
      classId: "cls_6a",
      className: "Grade 6",
      section: "A",
      rollNumber: "14",
      academicSession: "2026-2027",
      classTeacherName: "Ms. Rao",
      parentName: "Anita Verma",
      parentPhone: "9876501234",
      parentEmail: PARENT_EMAIL,
      parentUids: [PARENT_UID],
      teacherEmails: [],
      active: true,
      createdAt: now,
      updatedAt: now,
    });
  });

  const tDb = teacherCtx().firestore();
  const aDb = adminCtx().firestore();

  // Teacher can query by classId matching assignedClassIds even before teacherEmails sync
  await assertSucceeds(tDb.collection("students").where("classId", "in", ["cls_6a"]).get());
  await assertSucceeds(tDb.collection("students").where("teacherEmails", "array-contains", TEACHER_EMAIL).get());

  // Non-admin cannot delete students or teachers
  await assertFails(tDb.collection("students").doc("stu_cls_only").delete());
  await assertFails(tDb.collection("teachers").doc("tch_1").delete());

  // Admin can delete students, teachers, and teacherInvites
  await assertSucceeds(aDb.collection("students").doc("stu_cls_only").delete());
  await assertSucceeds(aDb.collection("teachers").doc("tch_1").delete());
  await assertSucceeds(aDb.collection("teacherInvites").doc(TEACHER_EMAIL).delete());
});

test("Teachers can check non-existent attendance/exam docs, mark attendance once, cannot overwrite attendance once marked, and update own profile photo", async () => {
  const now = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("teacherInvites").doc(TEACHER_EMAIL).set({
      email: TEACHER_EMAIL,
      name: "Ms. Rao",
      teacherId: "tch_1",
      assignedClassIds: ["cls_6a"],
      assignedSubjects: ["Math"],
      canPublishNotices: true,
      canManageExams: true,
      canApproveLeaves: true,
      active: true,
      photoData: "",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("teachers").doc("tch_1").set({
      userId: TEACHER_UID,
      email: TEACHER_EMAIL,
      name: "Ms. Rao",
      phone: "9988776655",
      assignedClassIds: ["cls_6a"],
      assignedSubjects: ["Math"],
      canPublishNotices: true,
      canManageExams: true,
      canApproveLeaves: true,
      active: true,
      photoData: "",
      createdAt: now,
      updatedAt: now,
    });
  });

  const tDb = teacherCtx().firestore();
  const aDb = adminCtx().firestore();
  const pDb = parentCtx().firestore();

  // Exact SchoolWriteRepository.markAttendanceBatch flow: get() on non-existent doc first
  const attRef = tDb.collection("attendance").doc("stu_1_2026-11-21");
  await assertSucceeds(attRef.get());
  await assertFails(pDb.collection("attendance").doc("stu_1_2026-11-21").get());

  // Initial attendance create succeeds
  await assertSucceeds(
    attRef.set({
      studentId: "stu_1",
      studentName: "Aarav Sharma",
      admissionNumber: "ADM-101",
      classId: "cls_6a",
      className: "Grade 6 - A",
      date: "2026-11-21",
      monthKey: "2026-11",
      status: "present",
      remarks: "",
      markedByUid: TEACHER_UID,
      markedByName: "Ms. Rao",
      parentUids: [PARENT_UID],
      parentEmail: PARENT_EMAIL,
      teacherEmails: [TEACHER_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Teacher CANNOT update/change attendance once marked on that date
  await assertFails(
    attRef.update({
      status: "absent",
      remarks: "Medical leave",
      markedByUid: TEACHER_UID,
      markedByName: "Ms. Rao",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin can still correct attendance if needed
  await assertSucceeds(
    aDb.collection("attendance").doc("stu_1_2026-11-21").update({
      status: "absent",
      remarks: "Admin correction",
      markedByUid: ADMIN_UID,
      markedByName: "School Admin",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Non-existent exam result get() before saveExamResult()
  await assertSucceeds(tDb.collection("examResults").doc("ex_1_stu_99").get());

  // Teacher can update ONLY their own photoData & updatedAt
  await assertSucceeds(
    tDb.collection("teacherInvites").doc(TEACHER_EMAIL).update({
      photoData: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    tDb.collection("teachers").doc("tch_1").update({
      photoData: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Teacher cannot escalate own permissions or assign classes while updating photo
  await assertFails(
    tDb.collection("teacherInvites").doc(TEACHER_EMAIL).update({
      photoData: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      assignedClassIds: ["cls_6a", "cls_10b"],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    pDb.collection("teacherInvites").doc(TEACHER_EMAIL).update({
      photoData: "tamper",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Admin can save schoolSettings with schoolName and logoData; non-admins and oversized logos fail", async () => {
  const now = new Date(Date.now() - 1000);
  const aDb = adminCtx().firestore();
  const pDb = parentCtx().firestore();

  const validPayload = {
    schoolId: SCHOOL_ID,
    schoolName: "Sunrise International School",
    tagline: "Excellence in Learning",
    welcomeMessage: "Welcome parents!",
    logoData: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
    address: "123 Campus Road",
    contactPhone: "9876543210",
    contactEmail: "office@sunrise.edu",
    website: "https://sunrise.edu",
    currentSession: "2026-2027",
    academicSessions: ["2026-2027"],
    homeworkSubmissionEnabled: true,
    razorpayKeyId: "",
    gpsTrackingConfigured: false,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(aDb.collection("schoolSettings").doc("profile").set(validPayload));

  await assertFails(pDb.collection("schoolSettings").doc("profile").set(validPayload));

  await assertFails(
    aDb.collection("schoolSettings").doc("profile").update({
      logoData: "x".repeat(300055),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Teachers and Admins can send notifications (ALL & targetEmail) and parents only read their own or broadcast notifications", async () => {
  const now = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("teacherInvites").doc(TEACHER_EMAIL).set({
      email: TEACHER_EMAIL,
      name: "Ms. Rao",
      teacherId: "tch_1",
      assignedClassIds: ["cls_6a"],
      assignedSubjects: ["Math"],
      canPublishNotices: true,
      canManageExams: true,
      canApproveLeaves: true,
      active: true,
      photoData: "",
      createdAt: now,
      updatedAt: now,
    });
  });

  const tDb = teacherCtx().firestore();
  const aDb = adminCtx().firestore();
  const pDb = parentCtx().firestore();
  const otherDb = otherParentCtx().firestore();

  // Teacher schedules online class / HW broadcast notification
  await assertSucceeds(
    tDb.collection("notifications").doc("notif_hw_1").set({
      title: "Online Class Scheduled: Math",
      body: "Algebra session at 10:00 AM",
      type: "online_class",
      targetUid: "ALL",
      targetEmail: "",
      targetRole: "parent",
      targetClassId: "cls_6a",
      createdAt: now,
    })
  );

  // Admin sends email-targeted fee notification before parent UID is linked
  await assertSucceeds(
    aDb.collection("notifications").doc("notif_fee_email").set({
      title: "Fee Invoice Assigned: Term 1",
      body: "Net fee ₹15000 due",
      type: "fee",
      targetUid: "EMAIL_TARGET",
      targetEmail: PARENT_EMAIL,
      targetRole: "parent",
      targetClassId: "cls_6a",
      createdAt: now,
    })
  );

  // Target parent can query by targetEmail and ALL; other parent cannot read targetEmail doc
  await assertSucceeds(pDb.collection("notifications").where("targetEmail", "==", PARENT_EMAIL).get());
  await assertSucceeds(pDb.collection("notifications").where("targetUid", "==", "ALL").get());
  await assertFails(otherDb.collection("notifications").doc("notif_fee_email").get());

  // Parents cannot forge notifications
  await assertFails(
    pDb.collection("notifications").doc("notif_forged").set({
      title: "Forged",
      body: "Spoof",
      type: "notice",
      targetUid: "ALL",
      targetEmail: "",
      targetRole: "parent",
      targetClassId: "ALL",
      createdAt: now,
    })
  );
});

test("Admin manages accountant profiles; authorized accountants can assign fees and verify payments but cannot modify school settings or escalate role", async () => {
  const now = new Date(Date.now() - 1000);
  const aDb = adminCtx().firestore();
  const accDb = accountantCtx().firestore();
  const pDb = parentCtx().firestore();

  // Admin creates accountant profile & invite
  await assertSucceeds(
    aDb.collection("accountants").doc("acc_1").set({
      userId: "",
      email: ACCOUNTANT_EMAIL,
      name: "Suresh Verma",
      phone: "9876543211",
      qualification: "B.Com, CA Inter",
      active: true,
      photoData: "",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aDb.collection("accountantInvites").doc(ACCOUNTANT_EMAIL).set({
      email: ACCOUNTANT_EMAIL,
      name: "Suresh Verma",
      accountantId: "acc_1",
      active: true,
      photoData: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-admin cannot create accountants
  await assertFails(
    pDb.collection("accountants").doc("acc_spoof").set({
      userId: "",
      email: OTHER_PARENT_EMAIL,
      name: "Spoof",
      phone: "9999999999",
      qualification: "",
      active: true,
      photoData: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Accountant user profile syncs role = 'accountant', cannot escalate to 'admin'
  await assertFails(
    accDb.collection("users").doc(ACCOUNTANT_UID).set({
      userId: ACCOUNTANT_UID,
      email: ACCOUNTANT_EMAIL,
      displayName: "Suresh Verma",
      phoneNumber: "9876543211",
      role: "admin",
      assignedClassIds: [],
      assignedSubjects: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    accDb.collection("users").doc(ACCOUNTANT_UID).set({
      userId: ACCOUNTANT_UID,
      email: ACCOUNTANT_EMAIL,
      displayName: "Suresh Verma",
      phoneNumber: "9876543211",
      role: "accountant",
      assignedClassIds: [],
      assignedSubjects: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("students").doc("stu_acc_1").set({
      admissionNumber: "ADM-501",
      fullName: "Riya Singh",
      classId: "cls_6a",
      className: "Grade 6",
      section: "A",
      rollNumber: "5",
      academicSession: "2026-2027",
      classTeacherName: "Ms. Rao",
      parentName: "Vikram Singh",
      parentPhone: "9876543210",
      parentEmail: PARENT_EMAIL,
      parentUids: [PARENT_UID],
      teacherEmails: [TEACHER_EMAIL],
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("feePayments").doc("pay_acc_1").set({
      invoiceId: "inv_acc_1",
      studentId: "stu_acc_1",
      studentName: "Riya Singh",
      parentUid: PARENT_UID,
      parentUids: [PARENT_UID],
      parentEmail: PARENT_EMAIL,
      amount: 4000,
      paymentMethod: "upi",
      razorpayOrderId: "UPI112233",
      razorpayPaymentId: "UPI112233",
      receiptNumber: "",
      status: "pending_verification",
      remarks: "",
      verifiedByUid: "",
      createdAt: now,
      updatedAt: now,
    });
  });

  // Accountant can read students, create feeInvoices, update feePayments & feeInvoices, send notification, append auditLog
  await assertSucceeds(accDb.collection("students").get());
  await assertSucceeds(
    accDb.collection("feeInvoices").doc("inv_acc_1").set({
      studentId: "stu_acc_1",
      studentName: "Riya Singh",
      classId: "cls_6a",
      className: "Grade 6 - A",
      academicSession: "2026-2027",
      title: "Jan-Feb Tuition Fee",
      totalAmount: 4000,
      discountAmount: 0,
      lateFeeAmount: 0,
      paidAmount: 0,
      pendingAmount: 4000,
      dueDate: "2026-11-30",
      dueMonths: ["January", "February"],
      status: "pending",
      installments: ["Installment 1 of 1: ₹4000"],
      parentUids: [PARENT_UID],
      parentEmail: PARENT_EMAIL,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    accDb.collection("feePayments").doc("pay_acc_1").update({
      status: "verified",
      receiptNumber: "RCP-112233",
      verifiedByUid: ACCOUNTANT_UID,
      remarks: "Verified via bank UPI credit",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    accDb.collection("feeInvoices").doc("inv_acc_1").update({
      paidAmount: 4000,
      pendingAmount: 0,
      status: "paid",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    accDb.collection("notifications").doc("notif_acc_1").set({
      title: "Fee Payment Confirmed",
      body: "Payment of ₹4000 verified for Riya Singh.",
      type: "fee",
      targetUid: PARENT_UID,
      targetEmail: PARENT_EMAIL,
      targetRole: "parent",
      targetClassId: "cls_6a",
      createdAt: now,
    })
  );
  await assertSucceeds(
    accDb.collection("auditLogs").doc("log_acc_1").set({
      actorUid: ACCOUNTANT_UID,
      actorEmail: ACCOUNTANT_EMAIL,
      actorRole: "accountant",
      action: "PAYMENT_VERIFIED",
      targetCollection: "feePayments",
      targetDocId: "pay_acc_1",
      summary: "Verified ₹4000 via Accounts Dashboard",
      createdAt: now,
    })
  );

  // Accountant CANNOT delete feeInvoices, create feeStructures, edit schoolSettings, or create notices/teachers
  await assertFails(accDb.collection("feeInvoices").doc("inv_acc_1").delete());
  await assertFails(
    accDb.collection("schoolSettings").doc("profile").set({
      schoolId: SCHOOL_ID,
      schoolName: "Tampered",
      currentSession: "2026-2027",
      academicSessions: ["2026-2027"],
      homeworkSubmissionEnabled: true,
      gpsTrackingConfigured: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    accDb.collection("notices").doc("notice_acc").set({
      title: "Unauthorized",
      body: "Body",
      category: "general",
      pinned: false,
      published: true,
      targetClassId: "ALL",
      authorUid: ACCOUNTANT_UID,
      authorName: "Suresh",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Once deactivated by admin, accountant can no longer read students or verify payments
  await assertSucceeds(
    aDb.collection("accountantInvites").doc(ACCOUNTANT_EMAIL).update({
      active: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(accDb.collection("students").get());
  await assertFails(accDb.collection("feeInvoices").get());
});

test("Driver invites, driver role resolution, busTrips/gpsDevices/failoverEvents protection, and cross-school isolation", async () => {
  const now = new Date(Date.now() - 1000);
  const DRIVER_UID = "driver_uid_1";
  const DRIVER_EMAIL = "driver@schoolconnect.edu";
  const OTHER_SCHOOL_ADMIN_UID = "admin_school_b";
  const OTHER_SCHOOL_ADMIN_EMAIL = "admin@schoolb.edu";

  const aDb = adminCtx().firestore();
  const driverDb = testEnv
    .authenticatedContext(DRIVER_UID, { email: DRIVER_EMAIL, email_verified: true })
    .firestore();
  const pDb = parentCtx().firestore();
  const otherDb = otherParentCtx().firestore();
  const schoolBAdminDb = testEnv
    .authenticatedContext(OTHER_SCHOOL_ADMIN_UID, {
      email: OTHER_SCHOOL_ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  // Super Admin creates bus, driverInvite, and scoped School B admin
  await assertSucceeds(
    aDb.collection("buses").doc("bus_1").set({
      schoolId: SCHOOL_ID,
      busNumber: "SC-01",
      vehicleRegNumber: "DL-01-AB-1234",
      capacity: 40,
      driverName: "Ramesh Kumar",
      driverPhone: "9811112222",
      assignedDriverEmail: DRIVER_EMAIL,
      gpsSourceMode: "BOTH",
      primaryGpsSource: "driver_phone",
      freshnessThresholdSec: 45,
      gpsActive: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aDb.collection("driverInvites").doc(DRIVER_EMAIL).set({
      schoolId: SCHOOL_ID,
      email: DRIVER_EMAIL,
      name: "Ramesh Kumar",
      phone: "9811112222",
      driverId: "drv_1",
      licenseNumber: "DL-2026-009",
      assignedBusId: "bus_1",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aDb.collection("admins").doc(OTHER_SCHOOL_ADMIN_UID).set({
      uid: OTHER_SCHOOL_ADMIN_UID,
      email: OTHER_SCHOOL_ADMIN_EMAIL,
      displayName: "School B Admin",
      schoolId: "school_b",
      createdAt: now,
    })
  );

  // Driver can read own invite & register own /users profile with role='driver', cannot escalate to admin
  await assertSucceeds(driverDb.collection("driverInvites").doc(DRIVER_EMAIL).get());
  await assertFails(
    driverDb.collection("users").doc(DRIVER_UID).set({
      userId: DRIVER_UID,
      email: DRIVER_EMAIL,
      displayName: "Ramesh Kumar",
      schoolId: SCHOOL_ID,
      role: "admin",
      assignedClassIds: [],
      assignedSubjects: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    driverDb.collection("users").doc(DRIVER_UID).set({
      userId: DRIVER_UID,
      email: DRIVER_EMAIL,
      displayName: "Ramesh Kumar",
      schoolId: SCHOOL_ID,
      assignedBusId: "bus_1",
      role: "driver",
      assignedClassIds: [],
      assignedSubjects: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Clients cannot write directly to gpsDevices, busTrips, or failoverEvents
  await assertFails(
    aDb.collection("gpsDevices").doc("dev_1").set({
      deviceId: "dev_1",
      schoolId: SCHOOL_ID,
      busId: "bus_1",
      adapterType: "generic_webhook",
      secretHash: "abc",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    driverDb.collection("busTrips").doc("trip_1").set({
      schoolId: SCHOOL_ID,
      busId: "bus_1",
      driverUid: DRIVER_UID,
      status: "active",
      startedAt: now,
    })
  );
  await assertFails(
    driverDb.collection("failoverEvents").doc("fe_1").set({
      schoolId: SCHOOL_ID,
      busId: "bus_1",
      fromSource: "driver_phone",
      toSource: "hardware_tracker",
      reason: "test",
      createdAt: now,
    })
  );

  // Seed backend-managed docs and test read isolation
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("gpsDevices").doc("dev_1").set({
      deviceId: "dev_1",
      schoolId: SCHOOL_ID,
      busId: "bus_1",
      adapterType: "generic_webhook",
      secretHash: "hashed",
      secretLast4: "1234",
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("busTrips").doc("trip_1").set({
      schoolId: SCHOOL_ID,
      busId: "bus_1",
      driverUid: DRIVER_UID,
      status: "active",
      authorizedParentUids: [PARENT_UID],
      startedAt: now,
    });
    await db.collection("failoverEvents").doc("fe_1").set({
      schoolId: SCHOOL_ID,
      busId: "bus_1",
      tripId: "trip_1",
      fromSource: "driver_phone",
      toSource: "hardware_tracker",
      reason: "primary_stale_or_unavailable",
      createdAt: now,
    });
  });

  // Admin reads all; Driver & authorized Parent read trip_1; unauthorized parent & School B admin denied
  await assertSucceeds(aDb.collection("gpsDevices").doc("dev_1").get());
  await assertSucceeds(aDb.collection("failoverEvents").doc("fe_1").get());
  await assertSucceeds(driverDb.collection("busTrips").doc("trip_1").get());
  await assertSucceeds(pDb.collection("busTrips").doc("trip_1").get());

  await assertFails(driverDb.collection("gpsDevices").doc("dev_1").get());
  await assertFails(pDb.collection("gpsDevices").doc("dev_1").get());
  await assertFails(pDb.collection("failoverEvents").doc("fe_1").get());
  await assertFails(otherDb.collection("busTrips").doc("trip_1").get());

  // Cross-school School B admin CANNOT read/write School A transport resources
  await assertFails(schoolBAdminDb.collection("buses").doc("bus_1").get());
  await assertFails(schoolBAdminDb.collection("gpsDevices").doc("dev_1").get());
  await assertFails(schoolBAdminDb.collection("busTrips").doc("trip_1").get());
  await assertFails(schoolBAdminDb.collection("failoverEvents").doc("fe_1").get());
});






