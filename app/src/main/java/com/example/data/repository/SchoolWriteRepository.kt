package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.Accountant
import com.example.data.model.Bus
import com.example.data.model.ExamResult
import com.example.data.model.Examination
import com.example.data.model.FeeInvoice
import com.example.data.model.FeePayment
import com.example.data.model.FeeStructure
import com.example.data.model.GalleryItem
import com.example.data.model.Homework
import com.example.data.model.Notice
import com.example.data.model.OnlineClass
import com.example.data.model.ParentLinkRequest
import com.example.data.model.SCHOOL_ID_MAIN
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolEvent
import com.example.data.model.SchoolSettings
import com.example.data.model.Student
import com.example.data.model.Teacher
import com.example.data.model.Timetable
import com.example.data.model.TransportRoute
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.Locale

class SchoolWriteRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw IllegalStateException("User must be signed in with Google.")

    private suspend fun writeAuditLog(
        user: FirebaseUser,
        actorRole: String,
        action: String,
        collection: String,
        docId: String,
        summary: String
    ) {
        try {
            val logRef = db.collection("auditLogs").document()
            logRef.set(
                mapOf(
                    "actorUid" to user.uid,
                    "actorEmail" to (user.email ?: "").lowercase(),
                    "actorRole" to actorRole,
                    "action" to action.take(60),
                    "targetCollection" to collection.take(60),
                    "targetDocId" to docId.take(128),
                    "summary" to summary.take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
            // Best-effort audit recording should not crash primary flow if already succeeded
        }
    }

    suspend fun saveSchoolSettings(settings: SchoolSettings, actorRole: String): Result<Unit> {
        val docRef = db.collection("schoolSettings").document("profile")
        return try {
            val user = requireUser()
            val name = settings.schoolName.trim()
            require(name.length in 2..120) { "School name must be 2–120 characters." }
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "schoolId" to SCHOOL_ID_MAIN,
                        "schoolName" to name,
                        "tagline" to settings.tagline.trim().take(160),
                        "welcomeMessage" to settings.welcomeMessage.trim().take(500),
                        "address" to settings.address.trim().take(240),
                        "contactPhone" to settings.contactPhone.trim().take(30),
                        "contactEmail" to settings.contactEmail.trim().take(120),
                        "website" to settings.website.trim().take(160),
                        "currentSession" to settings.currentSession.trim().ifBlank { "2026-2027" }.take(20),
                        "academicSessions" to settings.academicSessions.take(15),
                        "homeworkSubmissionEnabled" to settings.homeworkSubmissionEnabled,
                        "razorpayKeyId" to settings.razorpayKeyId.trim().take(80),
                        "upiId" to settings.upiId.trim().take(120),
                        "paymentQrData" to settings.paymentQrData.take(300_000),
                        "gpsTrackingConfigured" to settings.gpsTrackingConfigured,
                        "logoData" to settings.logoData.take(300_000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "schoolId" to SCHOOL_ID_MAIN,
                        "schoolName" to name,
                        "tagline" to settings.tagline.trim().take(160),
                        "welcomeMessage" to settings.welcomeMessage.trim().take(500),
                        "address" to settings.address.trim().take(240),
                        "contactPhone" to settings.contactPhone.trim().take(30),
                        "contactEmail" to settings.contactEmail.trim().take(120),
                        "website" to settings.website.trim().take(160),
                        "currentSession" to settings.currentSession.trim().ifBlank { "2026-2027" }.take(20),
                        "academicSessions" to settings.academicSessions.take(15),
                        "homeworkSubmissionEnabled" to settings.homeworkSubmissionEnabled,
                        "razorpayKeyId" to settings.razorpayKeyId.trim().take(80),
                        "upiId" to settings.upiId.trim().take(120),
                        "paymentQrData" to settings.paymentQrData.take(300_000),
                        "gpsTrackingConfigured" to settings.gpsTrackingConfigured,
                        "logoData" to settings.logoData.take(300_000),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            writeAuditLog(user, actorRole, "SCHOOL_SETTINGS_SAVED", "schoolSettings", "profile", "Updated school profile: $name")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun addGalleryItem(item: GalleryItem): Result<Unit> {
        val docRef = db.collection("gallery").document()
        return try {
            val user = requireUser()
            require(item.title.trim().isNotEmpty()) { "Image title is required." }
            require(item.imageData.length in 5..300_000) { "Image size exceeds Firestore limit." }
            docRef.set(
                mapOf(
                    "schoolId" to SCHOOL_ID_MAIN,
                    "title" to item.title.trim().take(100),
                    "caption" to item.caption.trim().take(240),
                    "imageData" to item.imageData,
                    "displayOrder" to item.displayOrder.coerceIn(0L, 1000L),
                    "active" to true,
                    "createdByUid" to user.uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteGalleryItem(itemId: String): Result<Unit> {
        val docRef = db.collection("gallery").document(itemId)
        return try {
            requireUser()
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveClass(schoolClass: SchoolClass): Result<Unit> {
        val docRef = if (schoolClass.id.isNotBlank()) db.collection("classes").document(schoolClass.id)
        else db.collection("classes").document()
        return try {
            val user = requireUser()
            require(schoolClass.name.trim().isNotEmpty() && schoolClass.section.trim().isNotEmpty()) {
                "Class name and section are required."
            }
            val classTeacherEmails = schoolClass.teacherEmails
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(20)
            val payload = mutableMapOf<String, Any>(
                "schoolId" to SCHOOL_ID_MAIN,
                "name" to schoolClass.name.trim().take(40),
                "section" to schoolClass.section.trim().take(20),
                "classTeacherId" to schoolClass.classTeacherId.trim().take(128),
                "classTeacherName" to schoolClass.classTeacherName.trim().take(80),
                "teacherEmails" to classTeacherEmails,
                "subjects" to schoolClass.subjects.map { it.trim() }.filter { it.isNotBlank() }.take(30),
                "academicSession" to schoolClass.academicSession.trim().ifBlank { "2026-2027" }.take(20),
                "roomNumber" to schoolClass.roomNumber.trim().take(20),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (schoolClass.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }

            // Bidirectional sync: keep teachers/teacherInvites and students in this class aligned
            val classId = docRef.id
            val allTeachers = db.collection("teachers").get().await()
            val activeEmailsInClass = classTeacherEmails.toMutableSet()
            for (tDoc in allTeachers.documents) {
                val tEmail = (tDoc.getString("email") ?: "").trim().lowercase()
                if (tEmail.isBlank()) continue
                val tActive = tDoc.getBoolean("active") != false
                val currentAssigned = (tDoc.get("assignedClassIds") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?: emptyList()
                val shouldBeAssigned = tEmail in classTeacherEmails
                val updatedAssigned = if (shouldBeAssigned) {
                    (currentAssigned + classId).distinct().take(30)
                } else {
                    (currentAssigned - classId).distinct().take(30)
                }
                if (updatedAssigned != currentAssigned) {
                    tDoc.reference.update(
                        mapOf("assignedClassIds" to updatedAssigned, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                    val inviteRef = db.collection("teacherInvites").document(tEmail)
                    if (inviteRef.get().await().exists()) {
                        inviteRef.update(
                            mapOf("assignedClassIds" to updatedAssigned, "updatedAt" to FieldValue.serverTimestamp())
                        ).await()
                    }
                }
                if (tActive && classId in updatedAssigned) {
                    activeEmailsInClass.add(tEmail)
                }
            }

            val finalEmails = activeEmailsInClass.toList().take(20)
            val classStudents = db.collection("students").whereEqualTo("classId", classId).get().await()
            for (sDoc in classStudents.documents) {
                sDoc.reference.update(
                    mapOf("teacherEmails" to finalEmails, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }

            writeAuditLog(user, "admin", "CLASS_SAVED", "classes", docRef.id, "Saved class ${schoolClass.displayName}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveTeacher(teacher: Teacher): Result<Unit> {
        val teacherRef = if (teacher.id.isNotBlank()) db.collection("teachers").document(teacher.id)
        else db.collection("teachers").document()
        val emailLower = teacher.email.trim().lowercase()
        val assignedClasses = teacher.assignedClassIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(30)
        return try {
            val user = requireUser()
            require(emailLower.contains("@") && teacher.name.trim().isNotEmpty()) {
                "Valid teacher email and name are required."
            }
            require(teacher.phone.trim().length in 5..20) {
                "Valid phone number (5–20 characters) is required."
            }
            var previousEmailLower = ""
            if (teacher.id.isNotBlank()) {
                val existingSnap = teacherRef.get().await()
                previousEmailLower = (existingSnap.getString("email") ?: "").trim().lowercase()
            }

            val cleanPhotoData = teacher.photoData.take(300_000)
            val payload = mutableMapOf<String, Any>(
                "userId" to teacher.userId.trim(),
                "email" to emailLower,
                "name" to teacher.name.trim().take(80),
                "phone" to teacher.phone.trim().take(20),
                "qualification" to teacher.qualification.trim().take(80),
                "assignedClassIds" to assignedClasses,
                "assignedSubjects" to teacher.assignedSubjects.map { it.trim() }.filter { it.isNotBlank() }.take(30),
                "canPublishNotices" to teacher.canPublishNotices,
                "canManageExams" to teacher.canManageExams,
                "canApproveLeaves" to teacher.canApproveLeaves,
                "active" to teacher.active,
                "photoData" to cleanPhotoData,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (teacher.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                teacherRef.set(payload).await()
            } else {
                teacherRef.update(payload).await()
            }

            // If email changed during edit, remove stale invite
            if (previousEmailLower.isNotBlank() && previousEmailLower != emailLower) {
                runCatching { db.collection("teacherInvites").document(previousEmailLower).delete().await() }
            }

            // Keep /teacherInvites/{emailLower} synchronized for zero-trust role verification
            val inviteRef = db.collection("teacherInvites").document(emailLower)
            val inviteExisting = inviteRef.get().await()
            val invitePayload = mutableMapOf<String, Any>(
                "email" to emailLower,
                "name" to teacher.name.trim().take(80),
                "teacherId" to teacherRef.id,
                "assignedClassIds" to assignedClasses,
                "assignedSubjects" to teacher.assignedSubjects.map { it.trim() }.filter { it.isNotBlank() }.take(30),
                "canPublishNotices" to teacher.canPublishNotices,
                "canManageExams" to teacher.canManageExams,
                "canApproveLeaves" to teacher.canApproveLeaves,
                "active" to teacher.active,
                "photoData" to cleanPhotoData,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (inviteExisting.exists()) {
                inviteRef.update(invitePayload).await()
            } else {
                invitePayload["createdAt"] = FieldValue.serverTimestamp()
                inviteRef.set(invitePayload).await()
            }

            // Propagate teacher email into assigned classes' teacherEmails and remove from unassigned classes
            val allClasses = db.collection("classes").whereEqualTo("schoolId", SCHOOL_ID_MAIN).get().await()
            for (cDoc in allClasses.documents) {
                val existingEmails = (cDoc.get("teacherEmails") as? List<*>)
                    ?.mapNotNull { it as? String }?.map { it.trim().lowercase() } ?: emptyList()
                val shouldHave = teacher.active && (cDoc.id in assignedClasses)
                val cleaned = existingEmails.filter { it != previousEmailLower && it != emailLower }
                val updatedEmails = (if (shouldHave) cleaned + emailLower else cleaned).distinct().take(20)
                if (updatedEmails != existingEmails) {
                    cDoc.reference.update(
                        mapOf("teacherEmails" to updatedEmails, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }

            // Propagate teacher email onto all existing students in assigned classes (and remove from unassigned)
            val allStudents = db.collection("students").get().await()
            for (sDoc in allStudents.documents) {
                val stuClassId = (sDoc.getString("classId") ?: "").trim()
                val existingEmails = (sDoc.get("teacherEmails") as? List<*>)
                    ?.mapNotNull { it as? String }?.map { it.trim().lowercase() } ?: emptyList()
                val shouldHave = teacher.active && (stuClassId in assignedClasses)
                val cleaned = existingEmails.filter { it != previousEmailLower && it != emailLower }
                val updatedEmails = (if (shouldHave) cleaned + emailLower else cleaned).distinct().take(20)
                if (updatedEmails != existingEmails) {
                    sDoc.reference.update(
                        mapOf("teacherEmails" to updatedEmails, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }

            writeAuditLog(user, "admin", "TEACHER_SAVED", "teachers", teacherRef.id, "Saved teacher ${teacher.name} ($emailLower)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, teacherRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteTeacher(teacher: Teacher): Result<Unit> {
        val teacherRef = db.collection("teachers").document(teacher.id)
        val emailLower = teacher.email.trim().lowercase()
        return try {
            val user = requireUser()
            require(teacher.id.isNotBlank()) { "Teacher ID is required." }

            teacherRef.delete().await()
            if (emailLower.isNotBlank()) {
                runCatching { db.collection("teacherInvites").document(emailLower).delete().await() }

                val allClasses = db.collection("classes").whereEqualTo("schoolId", SCHOOL_ID_MAIN).get().await()
                for (cDoc in allClasses.documents) {
                    val existingEmails = (cDoc.get("teacherEmails") as? List<*>)
                        ?.mapNotNull { it as? String }?.map { it.trim().lowercase() } ?: emptyList()
                    if (emailLower in existingEmails) {
                        cDoc.reference.update(
                            mapOf(
                                "teacherEmails" to (existingEmails - emailLower).distinct(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }

                val linkedStudents = db.collection("students")
                    .whereArrayContains("teacherEmails", emailLower)
                    .get().await()
                for (sDoc in linkedStudents.documents) {
                    val existingEmails = (sDoc.get("teacherEmails") as? List<*>)
                        ?.mapNotNull { it as? String }?.map { it.trim().lowercase() } ?: emptyList()
                    sDoc.reference.update(
                        mapOf(
                            "teacherEmails" to (existingEmails - emailLower).distinct(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            writeAuditLog(user, "admin", "TEACHER_DELETED", "teachers", teacher.id, "Deleted teacher ${teacher.name} ($emailLower)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, teacherRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateMyTeacherPhoto(
        teacherEmail: String,
        teacherId: String,
        photoData: String
    ): Result<Unit> {
        val emailLower = teacherEmail.trim().lowercase()
        val inviteRef = db.collection("teacherInvites").document(emailLower)
        return try {
            val user = requireUser()
            val authEmailLower = (user.email ?: "").trim().lowercase()
            val targetEmail = emailLower.ifBlank { authEmailLower }
            require(targetEmail.contains("@")) { "Verified teacher email is required." }
            require(photoData.length in 5..300_000) { "Image size exceeds Firestore limit." }

            val targetInviteRef = db.collection("teacherInvites").document(targetEmail)
            targetInviteRef.update(
                mapOf(
                    "photoData" to photoData,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val cleanTeacherId = teacherId.trim()
            if (cleanTeacherId.isNotBlank()) {
                runCatching {
                    db.collection("teachers").document(cleanTeacherId).update(
                        mapOf(
                            "photoData" to photoData,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, inviteRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveAccountant(accountant: Accountant): Result<Unit> {
        val accRef = if (accountant.id.isNotBlank()) db.collection("accountants").document(accountant.id)
        else db.collection("accountants").document()
        val emailLower = accountant.email.trim().lowercase()
        return try {
            val user = requireUser()
            require(emailLower.contains("@") && accountant.name.trim().isNotEmpty()) {
                "Valid accountant email and name are required."
            }
            require(accountant.phone.trim().length in 5..20) {
                "Valid phone number (5–20 characters) is required."
            }
            var previousEmailLower = ""
            if (accountant.id.isNotBlank()) {
                val existingSnap = accRef.get().await()
                previousEmailLower = (existingSnap.getString("email") ?: "").trim().lowercase()
            }

            val cleanPhotoData = accountant.photoData.take(300_000)
            val payload = mutableMapOf<String, Any>(
                "userId" to accountant.userId.trim(),
                "email" to emailLower,
                "name" to accountant.name.trim().take(80),
                "phone" to accountant.phone.trim().take(20),
                "qualification" to accountant.qualification.trim().take(80),
                "active" to accountant.active,
                "photoData" to cleanPhotoData,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (accountant.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                accRef.set(payload).await()
            } else {
                accRef.update(payload).await()
            }

            if (previousEmailLower.isNotBlank() && previousEmailLower != emailLower) {
                runCatching { db.collection("accountantInvites").document(previousEmailLower).delete().await() }
            }

            val inviteRef = db.collection("accountantInvites").document(emailLower)
            val inviteExisting = inviteRef.get().await()
            val invitePayload = mutableMapOf<String, Any>(
                "email" to emailLower,
                "name" to accountant.name.trim().take(80),
                "phone" to accountant.phone.trim().take(20),
                "qualification" to accountant.qualification.trim().take(80),
                "accountantId" to accRef.id,
                "active" to accountant.active,
                "photoData" to cleanPhotoData,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (inviteExisting.exists()) {
                inviteRef.update(invitePayload).await()
            } else {
                invitePayload["createdAt"] = FieldValue.serverTimestamp()
                inviteRef.set(invitePayload).await()
            }

            writeAuditLog(user, "admin", "ACCOUNTANT_SAVED", "accountants", accRef.id, "Saved accountant ${accountant.name} ($emailLower)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, accRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteAccountant(accountant: Accountant): Result<Unit> {
        val accRef = db.collection("accountants").document(accountant.id)
        val emailLower = accountant.email.trim().lowercase()
        return try {
            val user = requireUser()
            require(accountant.id.isNotBlank()) { "Accountant ID is required." }

            accRef.delete().await()
            if (emailLower.isNotBlank()) {
                runCatching { db.collection("accountantInvites").document(emailLower).delete().await() }
            }

            writeAuditLog(user, "admin", "ACCOUNTANT_DELETED", "accountants", accountant.id, "Deleted accountant ${accountant.name} ($emailLower)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, accRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveStudent(student: Student): Result<Unit> {
        val docRef = if (student.id.isNotBlank()) db.collection("students").document(student.id)
        else db.collection("students").document()
        return try {
            val user = requireUser()
            require(student.admissionNumber.trim().length in 2..30) { "Admission number must be 2–30 characters." }
            require(student.fullName.trim().length in 2..80) { "Student name must be 2–80 characters." }
            require(student.parentPhone.trim().length in 5..20) { "Parent mobile must be 5–20 characters." }

            // Always resolve teachers for student.classId directly from Firestore so newly assigned teachers see the student immediately
            val cleanClassId = student.classId.trim()
            val resolvedTeacherEmails = student.teacherEmails
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .toMutableSet()
            if (cleanClassId.isNotBlank() && cleanClassId != "unassigned") {
                val clsSnap = db.collection("classes").document(cleanClassId).get().await()
                if (clsSnap.exists()) {
                    (clsSnap.get("teacherEmails") as? List<*>)
                        ?.mapNotNull { it as? String }
                        ?.map { it.trim().lowercase() }
                        ?.filter { it.isNotBlank() }
                        ?.let { resolvedTeacherEmails.addAll(it) }
                }
                val classTeachers = db.collection("teachers")
                    .whereArrayContains("assignedClassIds", cleanClassId)
                    .get().await()
                for (tDoc in classTeachers.documents) {
                    if (tDoc.getBoolean("active") != false) {
                        tDoc.getString("email")?.trim()?.lowercase()
                            ?.takeIf { it.isNotBlank() }
                            ?.let { resolvedTeacherEmails.add(it) }
                    }
                }
            }

            val payload = mutableMapOf<String, Any>(
                "admissionNumber" to student.admissionNumber.trim().take(30),
                "admissionDate" to student.admissionDate.trim().take(30),
                "aadharNumber" to student.aadharNumber.trim().take(20),
                "fullName" to student.fullName.trim().take(80),
                "classId" to cleanClassId.take(128),
                "className" to student.className.trim().take(40),
                "section" to student.section.trim().take(20),
                "rollNumber" to student.rollNumber.trim().ifBlank { "1" }.take(20),
                "academicSession" to student.academicSession.trim().ifBlank { "2026-2027" }.take(20),
                "classTeacherName" to student.classTeacherName.trim().take(80),
                "parentName" to student.parentName.trim().ifBlank { "Parent" }.take(80),
                "parentPhone" to student.parentPhone.trim().take(20),
                "parentEmail" to student.parentEmail.trim().lowercase().take(120),
                "parentUids" to student.parentUids.distinct().take(5),
                "teacherEmails" to resolvedTeacherEmails.toList().take(20),
                "photoData" to student.photoData.take(300_000),
                "busRouteId" to student.busRouteId.trim().take(128),
                "busStopName" to student.busStopName.trim().take(80),
                "active" to student.active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (student.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            writeAuditLog(user, "admin", "STUDENT_SAVED", "students", docRef.id, "Saved student ${student.fullName} (${student.admissionNumber})")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteStudent(student: Student): Result<Unit> {
        val docRef = db.collection("students").document(student.id)
        return try {
            val user = requireUser()
            require(student.id.isNotBlank()) { "Student ID is required." }
            docRef.delete().await()
            writeAuditLog(user, "admin", "STUDENT_DELETED", "students", student.id, "Deleted student ${student.fullName} (${student.admissionNumber})")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun approveParentLinkRequest(request: ParentLinkRequest, student: Student): Result<Unit> {
        val reqRef = db.collection("parentLinkRequests").document(request.id)
        val stuRef = db.collection("students").document(student.id)
        return try {
            val user = requireUser()
            val updatedParentUids = (student.parentUids + request.parentUid).distinct().take(5)
            stuRef.update(
                mapOf(
                    "parentUids" to updatedParentUids,
                    "parentEmail" to (student.parentEmail.ifBlank { request.parentEmail.lowercase() }),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            reqRef.update(
                mapOf(
                    "status" to "approved",
                    "resolvedStudentId" to student.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(user, "admin", "PARENT_LINK_APPROVED", "students", student.id, "Linked parent ${request.parentEmail} to ${student.fullName}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, reqRef.path)
            Result.failure(e)
        }
    }

    suspend fun rejectParentLinkRequest(request: ParentLinkRequest): Result<Unit> {
        val reqRef = db.collection("parentLinkRequests").document(request.id)
        return try {
            val user = requireUser()
            require(request.id.isNotBlank()) { "Request ID is required." }
            reqRef.update(
                mapOf(
                    "status" to "rejected",
                    "resolvedStudentId" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (request.parentUid.isNotBlank()) {
                sendNotification(
                    title = "Child Link Request Declined",
                    body = "Your link request for admission #${request.admissionNumber} was declined by the school office.",
                    type = "notice",
                    targetUid = request.parentUid,
                    targetRole = "parent",
                    targetClassId = "ALL",
                    targetEmail = request.parentEmail.trim().lowercase()
                )
            }
            writeAuditLog(
                user = user,
                actorRole = "admin",
                action = "PARENT_LINK_REJECTED",
                collection = "parentLinkRequests",
                docId = request.id,
                summary = "Declined link request from ${request.parentEmail.ifBlank { request.parentPhone }} (Adm #${request.admissionNumber})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, reqRef.path)
            Result.failure(e)
        }
    }

    suspend fun markAttendanceBatch(
        students: List<Student>,
        statusByStudentId: Map<String, String>,
        date: String,
        remarks: String,
        actorRole: String,
        actorName: String
    ): Result<Unit> {
        return try {
            val user = requireUser()
            val cleanDate = date.trim().take(20)
            require(cleanDate.length in 8..20) { "Valid date required (YYYY-MM-DD)." }
            val monthKey = cleanDate.take(7)
            val resolvedActorName = actorName.trim()
                .ifBlank { user.displayName?.trim() ?: "" }
                .ifBlank { "Staff" }
                .take(80)
            val cleanRemarks = remarks.trim().take(240)
            val userEmailLower = (user.email ?: "").trim().lowercase()

            var markedCount = 0
            var alreadyMarkedCount = 0
            for (student in students) {
                val rawStatus = (statusByStudentId[student.id] ?: "present").trim().lowercase()
                val status = if (rawStatus in setOf("present", "absent", "late", "holiday")) rawStatus else "present"
                val docId = "${student.id}_$cleanDate"
                val docRef = db.collection("attendance").document(docId)
                val existing = docRef.get().await()

                if (existing.exists()) {
                    if (!actorRole.equals("admin", ignoreCase = true)) {
                        alreadyMarkedCount++
                        continue
                    }
                    docRef.update(
                        mapOf(
                            "status" to status,
                            "remarks" to cleanRemarks,
                            "markedByUid" to user.uid,
                            "markedByName" to resolvedActorName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    markedCount++
                } else {
                    val teacherEmailSet = buildList {
                        addAll(student.teacherEmails)
                        if (actorRole.equals("teacher", ignoreCase = true) && userEmailLower.isNotBlank()) {
                            add(userEmailLower)
                        }
                    }.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)

                    val classDisplay = listOf(student.className.trim(), student.section.trim())
                        .filter { it.isNotBlank() }
                        .joinToString(" - ")
                        .take(60)

                    val payload = mapOf<String, Any>(
                        "studentId" to student.id.trim().take(128),
                        "studentName" to student.fullName.trim().ifBlank { "Student" }.take(80),
                        "admissionNumber" to student.admissionNumber.trim().take(30),
                        "classId" to student.classId.trim().take(128),
                        "className" to classDisplay,
                        "date" to cleanDate,
                        "monthKey" to monthKey,
                        "status" to status,
                        "remarks" to cleanRemarks,
                        "markedByUid" to user.uid,
                        "markedByName" to resolvedActorName,
                        "parentUids" to student.parentUids.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(5),
                        "parentEmail" to student.parentEmail.trim().lowercase().take(120),
                        "teacherEmails" to teacherEmailSet,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.set(payload).await()
                    markedCount++
                }
                if (status == "absent") {
                    for (parentUid in student.parentUids.filter { it.isNotBlank() }) {
                        sendNotification(
                            title = "Attendance Alert: ${student.fullName.trim().take(80)}",
                            body = "${student.fullName.trim().take(80)} was marked ABSENT on $cleanDate.",
                            type = "attendance",
                            targetUid = parentUid,
                            targetRole = "parent",
                            targetClassId = student.classId.trim().ifBlank { "ALL" }.take(128)
                        )
                    }
                }
            }
            if (markedCount == 0 && alreadyMarkedCount > 0) {
                return Result.failure(IllegalStateException("Attendance has been marked"))
            }
            writeAuditLog(
                user, actorRole, "ATTENDANCE_SUBMITTED", "attendance", cleanDate,
                "Marked attendance for $markedCount students on $cleanDate"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "attendance")
            Result.failure(e)
        }
    }

    suspend fun saveNotice(notice: Notice, actorRole: String): Result<Unit> {
        val docRef = if (notice.id.isNotBlank()) db.collection("notices").document(notice.id)
        else db.collection("notices").document()
        return try {
            val user = requireUser()
            require(notice.title.trim().length >= 2 && notice.body.trim().length >= 2) {
                "Notice title and details are required."
            }
            val payload = mutableMapOf<String, Any>(
                "title" to notice.title.trim().take(140),
                "body" to notice.body.trim().take(4000),
                "category" to notice.category,
                "pinned" to notice.pinned,
                "published" to notice.published,
                "targetClassId" to notice.targetClassId.ifBlank { "ALL" },
                "targetClassName" to notice.targetClassName.ifBlank { "All Classes" }.take(60),
                "attachmentName" to notice.attachmentName.take(120),
                "attachmentUrl" to notice.attachmentUrl.take(300_000),
                "attachmentType" to notice.attachmentType.ifBlank { "none" },
                "publishedDate" to notice.publishedDate,
                "scheduledFor" to notice.scheduledFor.take(30),
                "authorUid" to user.uid,
                "authorName" to notice.authorName.ifBlank { user.displayName ?: "School Admin" }.take(80),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (notice.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            if (notice.published) {
                sendNotification(
                    title = "New Notice: ${notice.title.trim().take(80)}",
                    body = notice.body.trim().take(180),
                    type = "notice",
                    targetUid = "ALL",
                    targetRole = "all",
                    targetClassId = notice.targetClassId.ifBlank { "ALL" }
                )
            }
            writeAuditLog(user, actorRole, "NOTICE_SAVED", "notices", docRef.id, "Notice: ${notice.title}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteNotice(noticeId: String): Result<Unit> {
        val docRef = db.collection("notices").document(noticeId)
        return try {
            requireUser()
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveFeeStructure(structure: FeeStructure): Result<Unit> {
        val docRef = if (structure.id.isNotBlank()) db.collection("feeStructures").document(structure.id)
        else db.collection("feeStructures").document()
        return try {
            requireUser()
            val total = structure.tuitionFee + structure.transportFee + structure.labFee + structure.examFee
            require(structure.title.trim().length >= 2 && total >= 0) { "Valid fee structure details required." }
            val payload = mutableMapOf<String, Any>(
                "schoolId" to SCHOOL_ID_MAIN,
                "title" to structure.title.trim().take(100),
                "academicSession" to structure.academicSession.ifBlank { "2026-2027" },
                "classId" to structure.classId,
                "className" to structure.className.take(40),
                "tuitionFee" to structure.tuitionFee,
                "transportFee" to structure.transportFee,
                "labFee" to structure.labFee,
                "examFee" to structure.examFee,
                "totalAmount" to total,
                "dueDate" to structure.dueDate,
                "dueMonths" to structure.dueMonths.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(15),
                "installmentsCount" to structure.installmentsCount.coerceIn(1L, 12L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (structure.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteFeeStructure(structureId: String): Result<Unit> {
        val cleanId = structureId.trim()
        val docRef = db.collection("feeStructures").document(cleanId)
        return try {
            val user = requireUser()
            require(cleanId.isNotBlank()) { "Fee structure ID is required." }
            docRef.delete().await()
            writeAuditLog(
                user = user,
                actorRole = "admin",
                action = "FEE_STRUCTURE_DELETED",
                collection = "feeStructures",
                docId = cleanId,
                summary = "Deleted fee structure $cleanId"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun assignFeeInvoiceToStudent(
        student: Student,
        title: String,
        totalAmount: Long,
        discountAmount: Long,
        lateFeeAmount: Long,
        dueDate: String,
        installmentsCount: Int,
        dueMonths: List<String> = emptyList(),
        actorRole: String = "admin"
    ): Result<Unit> {
        val docRef = db.collection("feeInvoices").document()
        return try {
            val user = requireUser()
            val net = (totalAmount - discountAmount + lateFeeAmount).coerceAtLeast(0L)
            val instCount = installmentsCount.coerceIn(1, 12)
            val perInst = if (instCount > 0) net / instCount else net
            val installments = (1..instCount).map { idx ->
                "Installment $idx of $instCount: ₹$perInst"
            }
            val cleanDueMonths = dueMonths.map { it.trim().take(40) }.filter { it.isNotBlank() }.distinct().take(15)
            docRef.set(
                mapOf(
                    "studentId" to student.id,
                    "studentName" to student.fullName,
                    "classId" to student.classId,
                    "className" to "${student.className} - ${student.section}",
                    "academicSession" to student.academicSession,
                    "title" to title.trim().take(120),
                    "totalAmount" to totalAmount.coerceAtLeast(0L),
                    "discountAmount" to discountAmount.coerceAtLeast(0L),
                    "lateFeeAmount" to lateFeeAmount.coerceAtLeast(0L),
                    "paidAmount" to 0L,
                    "pendingAmount" to net,
                    "dueDate" to dueDate,
                    "dueMonths" to cleanDueMonths,
                    "status" to "pending",
                    "installments" to installments,
                    "parentUids" to student.parentUids.take(5),
                    "parentEmail" to student.parentEmail.lowercase(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val parentUidTargets = student.parentUids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            val parentEmailTarget = student.parentEmail.trim().lowercase()
            val feeNotifTitle = "Fee Invoice Assigned: ${title.trim().take(80)}"
            val monthsSuffix = if (cleanDueMonths.isNotEmpty()) " (${cleanDueMonths.joinToString(", ")})" else ""
            val feeNotifBody = "Net fee ₹$net$monthsSuffix due on $dueDate for ${student.fullName}.".take(500)
            val feeClassId = student.classId.ifBlank { "ALL" }
            if (parentUidTargets.isNotEmpty()) {
                for (parentUid in parentUidTargets) {
                    sendNotification(
                        title = feeNotifTitle,
                        body = feeNotifBody,
                        type = "fee",
                        targetUid = parentUid,
                        targetRole = "parent",
                        targetClassId = feeClassId,
                        targetEmail = parentEmailTarget
                    )
                }
            } else if (parentEmailTarget.isNotBlank()) {
                sendNotification(
                    title = feeNotifTitle,
                    body = feeNotifBody,
                    type = "fee",
                    targetUid = "EMAIL_TARGET",
                    targetRole = "parent",
                    targetClassId = feeClassId,
                    targetEmail = parentEmailTarget
                )
            }
            writeAuditLog(user, actorRole.ifBlank { "admin" }, "FEE_INVOICE_ASSIGNED", "feeInvoices", docRef.id, "Assigned $title (₹$net) to ${student.fullName}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun assignFeeInvoicesToStudents(
        students: List<Student>,
        title: String,
        totalAmount: Long,
        discountAmount: Long,
        lateFeeAmount: Long,
        dueDate: String,
        installmentsCount: Int,
        dueMonths: List<String> = emptyList(),
        actorRole: String = "admin"
    ): Result<Unit> {
        require(students.isNotEmpty()) { "Select at least one student." }
        var lastError: Throwable? = null
        var assignedCount = 0
        for (stu in students) {
            val res = assignFeeInvoiceToStudent(
                student = stu,
                title = title,
                totalAmount = totalAmount,
                discountAmount = discountAmount,
                lateFeeAmount = lateFeeAmount,
                dueDate = dueDate,
                installmentsCount = installmentsCount,
                dueMonths = dueMonths,
                actorRole = actorRole
            )
            if (res.isSuccess) {
                assignedCount++
            } else {
                lastError = res.exceptionOrNull()
            }
        }
        return if (assignedCount == 0 && lastError != null) {
            Result.failure(lastError)
        } else if (lastError != null) {
            Result.failure(IllegalStateException("Assigned $assignedCount of ${students.size} invoices; error: ${lastError.localizedMessage}"))
        } else {
            Result.success(Unit)
        }
    }

    suspend fun initiateFeePayment(
        invoice: FeeInvoice,
        amount: Long,
        paymentMethod: String,
        referenceId: String,
        remarks: String
    ): Result<String> {
        val docRef = db.collection("feePayments").document()
        return try {
            val user = requireUser()
            require(amount in 1..invoice.pendingAmount) { "Amount must be between ₹1 and ₹${invoice.pendingAmount}." }
            val orderId = "order_${System.currentTimeMillis()}"
            docRef.set(
                mapOf(
                    "invoiceId" to invoice.id,
                    "studentId" to invoice.studentId,
                    "studentName" to invoice.studentName,
                    "parentUid" to user.uid,
                    "parentUids" to (invoice.parentUids + user.uid).distinct().take(5),
                    "parentEmail" to (user.email ?: invoice.parentEmail).lowercase(),
                    "amount" to amount,
                    "paymentMethod" to paymentMethod,
                    "razorpayOrderId" to if (paymentMethod == "razorpay") orderId else referenceId.trim().take(120),
                    "razorpayPaymentId" to referenceId.trim().take(120),
                    "receiptNumber" to "",
                    "status" to "pending_verification",
                    "remarks" to remarks.trim().take(240),
                    "verifiedByUid" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun verifyOrRejectPaymentAdmin(
        payment: FeePayment,
        invoice: FeeInvoice?,
        newStatus: String,
        remarks: String,
        actorRole: String = "admin"
    ): Result<Unit> {
        val payRef = db.collection("feePayments").document(payment.id)
        return try {
            val user = requireUser()
            require(newStatus in listOf("verified", "failed", "refunded")) { "Invalid verification status." }
            val receipt = if (newStatus == "verified") {
                "RCP-${System.currentTimeMillis().toString().takeLast(6)}"
            } else {
                payment.receiptNumber
            }
            payRef.update(
                mapOf(
                    "status" to newStatus,
                    "receiptNumber" to receipt,
                    "verifiedByUid" to user.uid,
                    "remarks" to remarks.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (invoice != null && newStatus == "verified" && payment.status != "verified") {
                val netTotal = (invoice.totalAmount - invoice.discountAmount + invoice.lateFeeAmount).coerceAtLeast(0L)
                val newPaid = (invoice.paidAmount + payment.amount).coerceAtMost(netTotal)
                val newPending = (netTotal - newPaid).coerceAtLeast(0L)
                val invStatus = when {
                    newPending == 0L -> "paid"
                    newPaid > 0L -> "partial"
                    else -> "pending"
                }
                db.collection("feeInvoices").document(invoice.id).update(
                    mapOf(
                        "paidAmount" to newPaid,
                        "pendingAmount" to newPending,
                        "status" to invStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            if (newStatus == "verified" && payment.status != "verified") {
                val uidTargets = (payment.parentUids + payment.parentUid)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                val emailTarget = payment.parentEmail.trim().lowercase()
                val payClassId = invoice?.classId?.ifBlank { "ALL" } ?: "ALL"
                val payNotifBody = "Payment of ₹${payment.amount} verified for ${payment.studentName}. Receipt: $receipt"
                if (uidTargets.isNotEmpty()) {
                    for (uidTarget in uidTargets) {
                        sendNotification(
                            title = "Fee Payment Confirmed",
                            body = payNotifBody,
                            type = "fee",
                            targetUid = uidTarget,
                            targetRole = "parent",
                            targetClassId = payClassId,
                            targetEmail = emailTarget
                        )
                    }
                } else if (emailTarget.isNotBlank()) {
                    sendNotification(
                        title = "Fee Payment Confirmed",
                        body = payNotifBody,
                        type = "fee",
                        targetUid = "EMAIL_TARGET",
                        targetRole = "parent",
                        targetClassId = payClassId,
                        targetEmail = emailTarget
                    )
                }
            }
            writeAuditLog(user, actorRole.ifBlank { "admin" }, "FEE_PAYMENT_$newStatus", "feePayments", payment.id, "Marked payment ${payment.id} as $newStatus (₹${payment.amount})")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, payRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveOnlineClass(session: OnlineClass): Result<Unit> {
        val docRef = if (session.id.isNotBlank()) db.collection("onlineClasses").document(session.id)
        else db.collection("onlineClasses").document()
        return try {
            val user = requireUser()
            require(session.title.trim().length >= 2 && session.subject.trim().isNotEmpty()) {
                "Class title and subject are required."
            }
            val payload = mutableMapOf<String, Any>(
                "schoolId" to SCHOOL_ID_MAIN,
                "title" to session.title.trim().take(120),
                "subject" to session.subject.trim().take(60),
                "classId" to session.classId,
                "className" to session.className.take(40),
                "teacherUid" to user.uid,
                "teacherName" to session.teacherName.ifBlank { user.displayName ?: "Teacher" }.take(80),
                "meetingUrl" to session.meetingUrl.trim().take(500),
                "recordedVideoUrl" to session.recordedVideoUrl.trim().take(500),
                "studyMaterialName" to session.studyMaterialName.trim().take(120),
                "studyMaterialUrl" to session.studyMaterialUrl.trim().take(300_000),
                "scheduledDate" to session.scheduledDate,
                "startTime" to session.startTime,
                "endTime" to session.endTime,
                "status" to session.status.ifBlank { "upcoming" },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (session.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
                val isStudyMaterialOnly = session.meetingUrl.isBlank() && session.studyMaterialUrl.isNotBlank()
                sendNotification(
                    title = if (isStudyMaterialOnly) {
                        "New Study Material: ${session.subject.trim().take(70)}"
                    } else {
                        "Online Class Scheduled: ${session.subject.trim().take(70)}"
                    },
                    body = if (isStudyMaterialOnly) {
                        "${session.studyMaterialName.ifBlank { session.title.trim() }} (${session.className.ifBlank { "Class" }})"
                    } else {
                        "${session.title.trim()} (${session.className.ifBlank { "Class" }}) on ${session.scheduledDate} at ${session.startTime}"
                    },
                    type = "online_class",
                    targetUid = "ALL",
                    targetRole = "parent",
                    targetClassId = session.classId.ifBlank { "ALL" }
                )
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveHomework(hw: Homework): Result<Unit> {
        val docRef = if (hw.id.isNotBlank()) db.collection("homework").document(hw.id)
        else db.collection("homework").document()
        return try {
            val user = requireUser()
            require(hw.title.trim().length >= 2 && hw.description.trim().length >= 2) {
                "Homework title and instructions are required."
            }
            val payload = mutableMapOf<String, Any>(
                "schoolId" to SCHOOL_ID_MAIN,
                "title" to hw.title.trim().take(140),
                "description" to hw.description.trim().take(2000),
                "subject" to hw.subject.trim().take(60),
                "classId" to hw.classId,
                "className" to hw.className.take(40),
                "dueDate" to hw.dueDate,
                "attachmentName" to hw.attachmentName.take(120),
                "attachmentUrl" to hw.attachmentUrl.take(300_000),
                "attachmentType" to hw.attachmentType.ifBlank { "none" },
                "teacherUid" to user.uid,
                "teacherName" to hw.teacherName.ifBlank { user.displayName ?: "Teacher" }.take(80),
                "allowSubmission" to hw.allowSubmission,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (hw.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
                sendNotification(
                    title = "New Homework (${hw.subject.trim().take(60)})",
                    body = "${hw.title.trim()} (${hw.className.ifBlank { "Class" }}) — Due ${hw.dueDate.ifBlank { "Soon" }}",
                    type = "homework",
                    targetUid = "ALL",
                    targetRole = "parent",
                    targetClassId = hw.classId.ifBlank { "ALL" }
                )
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun submitHomework(
        hw: Homework,
        student: Student,
        notes: String,
        attachmentName: String,
        attachmentUrl: String
    ): Result<Unit> {
        val docRef = db.collection("homeworkSubmissions").document()
        return try {
            val user = requireUser()
            require(notes.trim().isNotEmpty()) { "Please enter submission notes." }
            docRef.set(
                mapOf(
                    "homeworkId" to hw.id,
                    "homeworkTitle" to hw.title,
                    "studentId" to student.id,
                    "studentName" to student.fullName,
                    "classId" to student.classId,
                    "parentUid" to user.uid,
                    "parentUids" to (student.parentUids + user.uid).distinct().take(5),
                    "teacherEmails" to student.teacherEmails.take(20),
                    "notes" to notes.trim().take(1000),
                    "attachmentName" to attachmentName.take(120),
                    "attachmentUrl" to attachmentUrl.take(300_000),
                    "status" to "submitted",
                    "teacherFeedback" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun reviewHomeworkSubmission(
        submissionId: String,
        teacherFeedback: String
    ): Result<Unit> {
        val docRef = db.collection("homeworkSubmissions").document(submissionId)
        return try {
            requireUser()
            docRef.update(
                mapOf(
                    "status" to "reviewed",
                    "teacherFeedback" to teacherFeedback.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveExamination(exam: Examination): Result<Unit> {
        val docRef = if (exam.id.isNotBlank()) db.collection("examinations").document(exam.id)
        else db.collection("examinations").document()
        return try {
            val user = requireUser()
            require(exam.title.trim().length >= 2) { "Examination title is required." }
            val payload = mutableMapOf<String, Any>(
                "schoolId" to SCHOOL_ID_MAIN,
                "title" to exam.title.trim().take(120),
                "academicSession" to exam.academicSession.ifBlank { "2026-2027" },
                "classId" to exam.classId,
                "className" to exam.className.take(40),
                "startDate" to exam.startDate,
                "endDate" to exam.endDate,
                "maxMarksPerSubject" to exam.maxMarksPerSubject.coerceIn(1L, 1000L),
                "gradingScale" to exam.gradingScale.take(120),
                "published" to exam.published,
                "examSchedule" to exam.examSchedule.take(20),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exam.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
                sendNotification(
                    title = "New Exam Scheduled: ${exam.title.trim().take(80)}",
                    body = "${exam.className.ifBlank { "All Classes" }} • ${exam.startDate} to ${exam.endDate}",
                    type = "exam",
                    targetUid = "ALL",
                    targetRole = "parent",
                    targetClassId = exam.classId.ifBlank { "ALL" }
                )
            } else {
                docRef.update(payload).await()
            }
            writeAuditLog(user, "admin", "EXAM_SAVED", "examinations", docRef.id, "Exam ${exam.title} (published=${exam.published})")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveExamResult(
        exam: Examination,
        student: Student,
        subjectMarks: Map<String, Long>,
        remarks: String,
        published: Boolean,
        actorRole: String
    ): Result<Unit> {
        val docId = "${exam.id}_${student.id}"
        val docRef = db.collection("examResults").document(docId)
        return try {
            val user = requireUser()
            require(subjectMarks.isNotEmpty()) { "Enter at least one subject mark." }
            val obtained = subjectMarks.values.sum()
            val maximum = (subjectMarks.size * exam.maxMarksPerSubject).coerceAtLeast(1L)
            val pct = String.format(Locale.US, "%.1f", (obtained.toDouble() * 100.0) / maximum).toDouble()
            val grade = when {
                pct >= 90 -> "A+"
                pct >= 80 -> "A"
                pct >= 70 -> "B+"
                pct >= 60 -> "B"
                pct >= 50 -> "C"
                pct >= 40 -> "D"
                else -> "F"
            }
            val existing = docRef.get().await()
            val payload = mutableMapOf<String, Any>(
                "examId" to exam.id,
                "examTitle" to exam.title,
                "studentId" to student.id,
                "studentName" to student.fullName,
                "classId" to student.classId,
                "className" to "${student.className} - ${student.section}",
                "published" to published,
                "subjectMarks" to subjectMarks,
                "totalObtained" to obtained,
                "totalMaximum" to maximum,
                "percentage" to pct,
                "grade" to grade,
                "remarks" to remarks.trim().take(300),
                "parentUids" to student.parentUids.take(5),
                "parentEmail" to student.parentEmail.lowercase(),
                "teacherEmails" to student.teacherEmails.take(20),
                "enteredByUid" to user.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                docRef.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            }
            writeAuditLog(user, actorRole, "RESULT_SAVED", "examResults", docId, "Saved marks for ${student.fullName} ($pct%, $grade)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun setExamResultsPublished(exam: Examination, results: List<ExamResult>, publish: Boolean): Result<Unit> {
        return try {
            val user = requireUser()
            db.collection("examinations").document(exam.id).update(
                mapOf("published" to publish, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            for (res in results.filter { it.examId == exam.id }) {
                db.collection("examResults").document(res.id).update(
                    mapOf("published" to publish, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            writeAuditLog(user, "admin", "RESULTS_PUBLISH_TOGGLE", "examinations", exam.id, "Set published=$publish for ${exam.title}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "examinations/${exam.id}")
            Result.failure(e)
        }
    }

    suspend fun saveBus(bus: Bus): Result<Unit> {
        val docRef = if (bus.id.isNotBlank()) db.collection("buses").document(bus.id)
        else db.collection("buses").document()
        return try {
            requireUser()
            require(bus.busNumber.isNotBlank() && bus.driverName.isNotBlank() && bus.driverPhone.length >= 5) {
                "Bus number, driver name, and phone are required."
            }
            val payload = mutableMapOf<String, Any?>(
                "schoolId" to SCHOOL_ID_MAIN,
                "busNumber" to bus.busNumber.trim().take(30),
                "vehicleRegNumber" to bus.vehicleRegNumber.trim().take(40),
                "capacity" to bus.capacity.coerceIn(1L, 120L),
                "driverName" to bus.driverName.trim().take(80),
                "driverPhone" to bus.driverPhone.trim().take(20),
                "attendantName" to bus.attendantName.trim().take(80),
                "gpsDeviceId" to bus.gpsDeviceId.trim().take(80),
                "gpsActive" to bus.gpsActive,
                "currentLat" to bus.currentLat,
                "currentLng" to bus.currentLng,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (bus.id.isBlank()) payload["createdAt"] = FieldValue.serverTimestamp()
            val clean = payload.filterValues { it != null } as Map<String, Any>
            if (bus.id.isBlank()) docRef.set(clean).await() else docRef.update(clean).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveTransportRoute(route: TransportRoute): Result<Unit> {
        val docRef = if (route.id.isNotBlank()) db.collection("transportRoutes").document(route.id)
        else db.collection("transportRoutes").document()
        return try {
            requireUser()
            require(route.routeName.trim().length >= 2 && route.busId.isNotBlank()) {
                "Route name and bus selection are required."
            }
            val payload = mutableMapOf<String, Any>(
                "schoolId" to SCHOOL_ID_MAIN,
                "routeName" to route.routeName.trim().take(100),
                "busId" to route.busId,
                "busNumber" to route.busNumber,
                "driverName" to route.driverName,
                "driverPhone" to route.driverPhone,
                "pickupPoints" to route.pickupPoints.map { it.trim() }.filter { it.isNotBlank() }.take(30),
                "dropTimings" to route.dropTimings.trim().take(80),
                "monthlyFee" to route.monthlyFee.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (route.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveTimetable(timetable: Timetable): Result<Unit> {
        val docId = timetable.id.ifBlank { "${timetable.classId}_${timetable.dayOfWeek}" }
        val docRef = db.collection("timetables").document(docId)
        return try {
            requireUser()
            val existing = docRef.get().await()
            val payload = mutableMapOf<String, Any>(
                "schoolId" to SCHOOL_ID_MAIN,
                "classId" to timetable.classId,
                "className" to timetable.className,
                "dayOfWeek" to timetable.dayOfWeek,
                "periods" to timetable.periods.map { it.trim() }.filter { it.isNotBlank() }.take(12),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                docRef.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            }
            sendNotification(
                title = "Timetable Updated: ${timetable.className.ifBlank { "Class" }}",
                body = "${timetable.dayOfWeek} class timetable updated (${timetable.periods.count { it.isNotBlank() }} periods).",
                type = "timetable",
                targetUid = "ALL",
                targetRole = "parent",
                targetClassId = timetable.classId.ifBlank { "ALL" }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun submitLeaveApplication(
        student: Student,
        parentName: String,
        fromDate: String,
        toDate: String,
        reason: String,
        attachmentName: String,
        attachmentUrl: String
    ): Result<Unit> {
        val docRef = db.collection("leaveApplications").document()
        return try {
            val user = requireUser()
            require(reason.trim().length in 3..500) { "Please enter a reason (3–500 characters)." }
            docRef.set(
                mapOf(
                    "studentId" to student.id,
                    "studentName" to student.fullName,
                    "classId" to student.classId,
                    "className" to "${student.className} - ${student.section}",
                    "parentUid" to user.uid,
                    "parentName" to parentName.ifBlank { user.displayName ?: "Parent" }.take(80),
                    "parentUids" to (student.parentUids + user.uid).distinct().take(5),
                    "teacherEmails" to student.teacherEmails.take(20),
                    "fromDate" to fromDate,
                    "toDate" to toDate,
                    "reason" to reason.trim().take(500),
                    "attachmentName" to attachmentName.take(120),
                    "attachmentUrl" to attachmentUrl.take(300_000),
                    "status" to "pending",
                    "reviewedByUid" to "",
                    "reviewerNote" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun reviewLeaveApplication(
        leaveId: String,
        studentParentUid: String,
        studentName: String,
        classId: String,
        approved: Boolean,
        note: String,
        actorRole: String
    ): Result<Unit> {
        val docRef = db.collection("leaveApplications").document(leaveId)
        val status = if (approved) "approved" else "rejected"
        return try {
            val user = requireUser()
            docRef.update(
                mapOf(
                    "status" to status,
                    "reviewedByUid" to user.uid,
                    "reviewerNote" to note.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendNotification(
                title = "Leave Request ${status.replaceFirstChar { it.uppercase() }}",
                body = "Leave application for $studentName was $status. ${note.take(80)}",
                type = "leave",
                targetUid = studentParentUid,
                targetRole = "parent",
                targetClassId = classId
            )
            writeAuditLog(user, actorRole, "LEAVE_$status", "leaveApplications", leaveId, "Marked leave $leaveId as $status")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveEvent(event: SchoolEvent): Result<Unit> {
        val docRef = if (event.id.isNotBlank()) db.collection("events").document(event.id)
        else db.collection("events").document()
        return try {
            requireUser()
            require(event.title.trim().length >= 2 && event.eventDate.isNotBlank()) {
                "Event title and date are required."
            }
            val payload = mutableMapOf<String, Any>(
                "schoolId" to SCHOOL_ID_MAIN,
                "title" to event.title.trim().take(120),
                "description" to event.description.trim().take(1000),
                "eventDate" to event.eventDate,
                "timeRange" to event.timeRange.trim().take(40),
                "location" to event.location.trim().take(120),
                "category" to event.category.ifBlank { "academic" },
                "targetClassId" to event.targetClassId.ifBlank { "ALL" },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (event.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
                val eventSummary = listOf(event.eventDate, event.timeRange, event.location)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                    .ifBlank { event.title.trim() }
                sendNotification(
                    title = "New School Event: ${event.title.trim().take(80)}",
                    body = eventSummary,
                    type = "event",
                    targetUid = "ALL",
                    targetRole = "parent",
                    targetClassId = event.targetClassId.ifBlank { "ALL" }
                )
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendNotification(
        title: String,
        body: String,
        type: String,
        targetUid: String = "ALL",
        targetRole: String = "all",
        targetClassId: String = "ALL",
        targetEmail: String = ""
    ): Result<Unit> {
        val docRef = db.collection("notifications").document()
        return try {
            requireUser()
            val cleanTitle = title.trim().ifBlank { "ST. John's School Update" }.take(120)
            val cleanBody = body.trim().ifBlank { cleanTitle }.take(500)
            docRef.set(
                mapOf(
                    "title" to cleanTitle,
                    "body" to cleanBody,
                    "type" to type.trim().ifBlank { "notice" }.take(40),
                    "targetUid" to targetUid.trim().ifBlank { "ALL" }.take(128),
                    "targetEmail" to targetEmail.trim().lowercase().take(120),
                    "targetRole" to targetRole.trim().ifBlank { "all" }.take(40),
                    "targetClassId" to targetClassId.trim().ifBlank { "ALL" }.take(128),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }
}
