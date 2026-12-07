package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.Accountant
import com.example.data.model.AttendanceRecord
import com.example.data.model.AuditLog
import com.example.data.model.Bus
import com.example.data.model.ExamResult
import com.example.data.model.Examination
import com.example.data.model.FeeInvoice
import com.example.data.model.FeePayment
import com.example.data.model.FeeStructure
import com.example.data.model.GalleryItem
import com.example.data.model.Homework
import com.example.data.model.HomeworkSubmission
import com.example.data.model.LeaveApplication
import com.example.data.model.Notice
import com.example.data.model.NotificationItem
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
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class SchoolReadRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private inline fun <reified T> Query.observeTypedList(pathLabel: String): Flow<List<T>> =
        snapshots()
            .map { snap ->
                snap.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                if (auth.currentUser != null) {
                    handleFirestoreError(root, OperationType.LIST, pathLabel)
                }
                throw root
            }

    private inline fun <reified T> observeByClassIds(
        collection: String,
        classIds: List<String>
    ): Flow<List<T>> {
        val cleanIds = classIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return flowOf(emptyList())
        val chunkFlows = cleanIds.chunked(10).map { chunk ->
            db.collection(collection)
                .whereIn("classId", chunk)
                .observeTypedList<T>(collection)
        }
        return if (chunkFlows.size == 1) {
            chunkFlows.first()
        } else {
            combine(chunkFlows) { arrays -> arrays.flatMap { it } }
        }
    }

    fun observeSchoolSettings(): Flow<SchoolSettings> =
        db.collection("schoolSettings").document("profile")
            .snapshots()
            .map { snap ->
                snap.toObject(SchoolSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: SchoolSettings()
            }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                if (auth.currentUser != null) {
                    handleFirestoreError(root, OperationType.GET, "schoolSettings/profile")
                }
                throw root
            }

    fun observeGallery(): Flow<List<GalleryItem>> =
        db.collection("gallery")
            .whereEqualTo("schoolId", SCHOOL_ID_MAIN)
            .observeTypedList<GalleryItem>("gallery")
            .map { list -> list.filter { it.active }.sortedBy { it.displayOrder } }

    fun observeClasses(): Flow<List<SchoolClass>> =
        db.collection("classes")
            .whereEqualTo("schoolId", SCHOOL_ID_MAIN)
            .observeTypedList<SchoolClass>("classes")
            .map { list -> list.sortedBy { it.displayName } }

    fun observeStudentsForParent(uid: String, email: String): Flow<List<Student>> {
        val byUid = db.collection("students")
            .whereArrayContains("parentUids", uid)
            .observeTypedList<Student>("students")
        val cleanEmail = email.trim().lowercase()
        return if (cleanEmail.isNotBlank()) {
            val byEmail = db.collection("students")
                .whereEqualTo("parentEmail", cleanEmail)
                .observeTypedList<Student>("students")
            combine(byUid, byEmail) { a, b ->
                (a + b).distinctBy { it.id }.filter { it.active }.sortedBy { it.fullName }
            }
        } else {
            byUid.map { list -> list.filter { it.active }.sortedBy { it.fullName } }
        }
    }

    fun observeStudentsForTeacher(
        teacherEmail: String,
        assignedClassIds: List<String> = emptyList()
    ): Flow<List<Student>> {
        val emailLower = teacherEmail.trim().lowercase()
        val byEmail = db.collection("students")
            .whereArrayContains("teacherEmails", emailLower)
            .observeTypedList<Student>("students")
        val byClass = observeByClassIds<Student>("students", assignedClassIds)
        return combine(byEmail, byClass) { a, b ->
            (a + b).distinctBy { it.id }.filter { it.active }.sortedBy { it.fullName }
        }
    }

    fun observeAllStudentsAdmin(): Flow<List<Student>> =
        db.collection("students")
            .observeTypedList<Student>("students")
            .map { list -> list.sortedBy { it.fullName } }

    fun observeTeachersAdmin(): Flow<List<Teacher>> =
        db.collection("teachers")
            .observeTypedList<Teacher>("teachers")
            .map { list -> list.sortedBy { it.name } }

    fun observeAccountantsAdmin(): Flow<List<Accountant>> =
        db.collection("accountants")
            .observeTypedList<Accountant>("accountants")
            .map { list -> list.sortedBy { it.name } }

    fun observeAttendanceForParent(uid: String, email: String): Flow<List<AttendanceRecord>> {
        val byUid = db.collection("attendance")
            .whereArrayContains("parentUids", uid)
            .observeTypedList<AttendanceRecord>("attendance")
        val cleanEmail = email.trim().lowercase()
        return if (cleanEmail.isNotBlank()) {
            val byEmail = db.collection("attendance")
                .whereEqualTo("parentEmail", cleanEmail)
                .observeTypedList<AttendanceRecord>("attendance")
            combine(byUid, byEmail) { a, b ->
                (a + b).distinctBy { it.id }.sortedByDescending { it.date }
            }
        } else {
            byUid.map { it.sortedByDescending { r -> r.date } }
        }
    }

    fun observeAttendanceForTeacher(
        teacherEmail: String,
        assignedClassIds: List<String> = emptyList()
    ): Flow<List<AttendanceRecord>> {
        val emailLower = teacherEmail.trim().lowercase()
        val byEmail = db.collection("attendance")
            .whereArrayContains("teacherEmails", emailLower)
            .observeTypedList<AttendanceRecord>("attendance")
        val byClass = observeByClassIds<AttendanceRecord>("attendance", assignedClassIds)
        return combine(byEmail, byClass) { a, b ->
            (a + b).distinctBy { it.id }.sortedByDescending { it.date }
        }
    }

    fun observeAttendanceAdmin(): Flow<List<AttendanceRecord>> =
        db.collection("attendance")
            .observeTypedList<AttendanceRecord>("attendance")
            .map { it.sortedByDescending { r -> r.date } }

    fun observePublishedNotices(): Flow<List<Notice>> =
        db.collection("notices")
            .whereEqualTo("published", true)
            .observeTypedList<Notice>("notices")
            .map { list -> list.sortedWith(compareByDescending<Notice> { it.pinned }.thenByDescending { it.publishedDate }) }

    fun observeAllNoticesAdmin(): Flow<List<Notice>> =
        db.collection("notices")
            .observeTypedList<Notice>("notices")
            .map { list -> list.sortedWith(compareByDescending<Notice> { it.pinned }.thenByDescending { it.publishedDate }) }

    fun observeFeeStructures(): Flow<List<FeeStructure>> =
        db.collection("feeStructures")
            .whereEqualTo("schoolId", SCHOOL_ID_MAIN)
            .observeTypedList<FeeStructure>("feeStructures")

    fun observeFeeInvoicesForParent(uid: String, email: String): Flow<List<FeeInvoice>> {
        val byUid = db.collection("feeInvoices")
            .whereArrayContains("parentUids", uid)
            .observeTypedList<FeeInvoice>("feeInvoices")
        val cleanEmail = email.trim().lowercase()
        return if (cleanEmail.isNotBlank()) {
            val byEmail = db.collection("feeInvoices")
                .whereEqualTo("parentEmail", cleanEmail)
                .observeTypedList<FeeInvoice>("feeInvoices")
            combine(byUid, byEmail) { a, b ->
                (a + b).distinctBy { it.id }.sortedByDescending { it.dueDate }
            }
        } else {
            byUid.map { it.sortedByDescending { inv -> inv.dueDate } }
        }
    }

    fun observeFeeInvoicesAdmin(): Flow<List<FeeInvoice>> =
        db.collection("feeInvoices")
            .observeTypedList<FeeInvoice>("feeInvoices")
            .map { it.sortedByDescending { inv -> inv.dueDate } }

    fun observeFeePaymentsForParent(uid: String, email: String): Flow<List<FeePayment>> {
        val byUid = db.collection("feePayments")
            .whereArrayContains("parentUids", uid)
            .observeTypedList<FeePayment>("feePayments")
        val cleanEmail = email.trim().lowercase()
        return if (cleanEmail.isNotBlank()) {
            val byEmail = db.collection("feePayments")
                .whereEqualTo("parentEmail", cleanEmail)
                .observeTypedList<FeePayment>("feePayments")
            combine(byUid, byEmail) { a, b ->
                (a + b).distinctBy { it.id }.sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
        } else {
            byUid.map { it.sortedByDescending { p -> p.createdAt?.seconds ?: 0L } }
        }
    }

    fun observeFeePaymentsAdmin(): Flow<List<FeePayment>> =
        db.collection("feePayments")
            .observeTypedList<FeePayment>("feePayments")
            .map { it.sortedByDescending { p -> p.createdAt?.seconds ?: 0L } }

    fun observeOnlineClasses(): Flow<List<OnlineClass>> =
        db.collection("onlineClasses")
            .whereEqualTo("schoolId", SCHOOL_ID_MAIN)
            .observeTypedList<OnlineClass>("onlineClasses")
            .map { it.sortedByDescending { c -> c.scheduledDate } }

    fun observeHomework(): Flow<List<Homework>> =
        db.collection("homework")
            .whereEqualTo("schoolId", SCHOOL_ID_MAIN)
            .observeTypedList<Homework>("homework")
            .map { it.sortedByDescending { h -> h.dueDate } }

    fun observeSubmissionsForParent(uid: String): Flow<List<HomeworkSubmission>> =
        db.collection("homeworkSubmissions")
            .whereArrayContains("parentUids", uid)
            .observeTypedList<HomeworkSubmission>("homeworkSubmissions")

    fun observeSubmissionsForTeacher(
        teacherEmail: String,
        assignedClassIds: List<String> = emptyList()
    ): Flow<List<HomeworkSubmission>> {
        val emailLower = teacherEmail.trim().lowercase()
        val byEmail = db.collection("homeworkSubmissions")
            .whereArrayContains("teacherEmails", emailLower)
            .observeTypedList<HomeworkSubmission>("homeworkSubmissions")
        val byClass = observeByClassIds<HomeworkSubmission>("homeworkSubmissions", assignedClassIds)
        return combine(byEmail, byClass) { a, b ->
            (a + b).distinctBy { it.id }
        }
    }

    fun observeSubmissionsAdmin(): Flow<List<HomeworkSubmission>> =
        db.collection("homeworkSubmissions")
            .observeTypedList<HomeworkSubmission>("homeworkSubmissions")

    fun observeExaminations(): Flow<List<Examination>> =
        db.collection("examinations")
            .whereEqualTo("schoolId", SCHOOL_ID_MAIN)
            .observeTypedList<Examination>("examinations")
            .map { it.sortedByDescending { e -> e.startDate } }

    fun observePublishedResultsForParent(uid: String, email: String): Flow<List<ExamResult>> {
        val byUid = db.collection("examResults")
            .whereEqualTo("published", true)
            .whereArrayContains("parentUids", uid)
            .observeTypedList<ExamResult>("examResults")
        val cleanEmail = email.trim().lowercase()
        return if (cleanEmail.isNotBlank()) {
            val byEmail = db.collection("examResults")
                .whereEqualTo("published", true)
                .whereEqualTo("parentEmail", cleanEmail)
                .observeTypedList<ExamResult>("examResults")
            combine(byUid, byEmail) { a, b ->
                (a + b).distinctBy { it.id }
            }
        } else {
            byUid
        }
    }

    fun observeResultsForTeacher(
        teacherEmail: String,
        assignedClassIds: List<String> = emptyList()
    ): Flow<List<ExamResult>> {
        val emailLower = teacherEmail.trim().lowercase()
        val byEmail = db.collection("examResults")
            .whereArrayContains("teacherEmails", emailLower)
            .observeTypedList<ExamResult>("examResults")
        val byClass = observeByClassIds<ExamResult>("examResults", assignedClassIds)
        return combine(byEmail, byClass) { a, b ->
            (a + b).distinctBy { it.id }
        }
    }

    fun observeResultsAdmin(): Flow<List<ExamResult>> =
        db.collection("examResults")
            .observeTypedList<ExamResult>("examResults")

    fun observeBuses(): Flow<List<Bus>> =
        db.collection("buses")
            .whereEqualTo("schoolId", SCHOOL_ID_MAIN)
            .observeTypedList<Bus>("buses")

    fun observeTransportRoutes(): Flow<List<TransportRoute>> =
        db.collection("transportRoutes")
            .whereEqualTo("schoolId", SCHOOL_ID_MAIN)
            .observeTypedList<TransportRoute>("transportRoutes")

    fun observeTimetables(): Flow<List<Timetable>> =
        db.collection("timetables")
            .whereEqualTo("schoolId", SCHOOL_ID_MAIN)
            .observeTypedList<Timetable>("timetables")

    fun observeLeavesForParent(uid: String): Flow<List<LeaveApplication>> =
        db.collection("leaveApplications")
            .whereArrayContains("parentUids", uid)
            .observeTypedList<LeaveApplication>("leaveApplications")
            .map { it.sortedByDescending { l -> l.createdAt?.seconds ?: 0L } }

    fun observeLeavesForTeacher(
        teacherEmail: String,
        assignedClassIds: List<String> = emptyList()
    ): Flow<List<LeaveApplication>> {
        val emailLower = teacherEmail.trim().lowercase()
        val byEmail = db.collection("leaveApplications")
            .whereArrayContains("teacherEmails", emailLower)
            .observeTypedList<LeaveApplication>("leaveApplications")
        val byClass = observeByClassIds<LeaveApplication>("leaveApplications", assignedClassIds)
        return combine(byEmail, byClass) { a, b ->
            (a + b).distinctBy { it.id }.sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
    }

    fun observeLeavesAdmin(): Flow<List<LeaveApplication>> =
        db.collection("leaveApplications")
            .observeTypedList<LeaveApplication>("leaveApplications")
            .map { it.sortedByDescending { l -> l.createdAt?.seconds ?: 0L } }

    fun observeEvents(): Flow<List<SchoolEvent>> =
        db.collection("events")
            .whereEqualTo("schoolId", SCHOOL_ID_MAIN)
            .observeTypedList<SchoolEvent>("events")
            .map { it.sortedBy { e -> e.eventDate } }

    fun observeNotificationsForUser(uid: String, email: String = ""): Flow<List<NotificationItem>> {
        val personal = db.collection("notifications")
            .whereEqualTo("targetUid", uid)
            .observeTypedList<NotificationItem>("notifications")
        val broadcast = db.collection("notifications")
            .whereEqualTo("targetUid", "ALL")
            .observeTypedList<NotificationItem>("notifications")
        val emailLower = email.trim().lowercase()
        return if (emailLower.isNotBlank()) {
            val byEmail = db.collection("notifications")
                .whereEqualTo("targetEmail", emailLower)
                .observeTypedList<NotificationItem>("notifications")
            combine(personal, broadcast, byEmail) { a, b, c ->
                (a + b + c).distinctBy { it.id }.sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
        } else {
            combine(personal, broadcast) { a, b ->
                (a + b).distinctBy { it.id }.sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
        }
    }

    fun observeParentLinkRequestsAdmin(): Flow<List<ParentLinkRequest>> =
        db.collection("parentLinkRequests")
            .observeTypedList<ParentLinkRequest>("parentLinkRequests")
            .map { it.sortedByDescending { r -> r.createdAt?.seconds ?: 0L } }

    fun observeAuditLogsAdmin(): Flow<List<AuditLog>> =
        db.collection("auditLogs")
            .observeTypedList<AuditLog>("auditLogs")
            .map { it.sortedByDescending { log -> log.createdAt?.seconds ?: 0L } }
}
