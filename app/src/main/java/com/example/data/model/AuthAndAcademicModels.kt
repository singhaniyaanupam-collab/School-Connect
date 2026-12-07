package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val SCHOOL_ID_MAIN = "schoolconnect_main"
const val BOOTSTRAP_ADMIN_EMAIL = "singhaniyaanupam@gmail.com"

enum class UserRole(val key: String, val label: String) {
    PARENT("parent", "Parent"),
    TEACHER("teacher", "Teacher"),
    ACCOUNTANT("accountant", "Accountant"),
    DRIVER("driver", "Bus Driver"),
    ADMIN("admin", "Super Admin");

    companion object {
        fun fromKey(raw: String?): UserRole =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: PARENT
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val phoneNumber: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val assignedBusId: String = "",
    val role: String = UserRole.PARENT.key,
    val assignedClassIds: List<String> = emptyList(),
    val assignedSubjects: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeacherInvite(
    @DocumentId val id: String = "",
    val email: String = "",
    val name: String = "",
    val teacherId: String = "",
    val assignedClassIds: List<String> = emptyList(),
    val assignedSubjects: List<String> = emptyList(),
    val canPublishNotices: Boolean = true,
    val canManageExams: Boolean = true,
    val canApproveLeaves: Boolean = true,
    val active: Boolean = true,
    val photoData: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Teacher(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val name: String = "",
    val phone: String = "",
    val qualification: String = "",
    val assignedClassIds: List<String> = emptyList(),
    val assignedSubjects: List<String> = emptyList(),
    val canPublishNotices: Boolean = true,
    val canManageExams: Boolean = true,
    val canApproveLeaves: Boolean = true,
    val active: Boolean = true,
    val photoData: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AccountantInvite(
    @DocumentId val id: String = "",
    val email: String = "",
    val name: String = "",
    val phone: String = "",
    val qualification: String = "",
    val accountantId: String = "",
    val active: Boolean = true,
    val photoData: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Accountant(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val name: String = "",
    val phone: String = "",
    val qualification: String = "",
    val active: Boolean = true,
    val photoData: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SchoolSettings(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val schoolName: String = "ST. John's School",
    val tagline: String = "Empowering Students, Connecting Families",
    val welcomeMessage: String = "Welcome to your real-time campus companion.",
    val address: String = "",
    val contactPhone: String = "",
    val contactEmail: String = "",
    val website: String = "",
    val currentSession: String = "2026-2027",
    val academicSessions: List<String> = listOf("2025-2026", "2026-2027"),
    val homeworkSubmissionEnabled: Boolean = true,
    val razorpayKeyId: String = "",
    val upiId: String = "",
    val paymentQrData: String = "",
    val gpsTrackingConfigured: Boolean = false,
    val defaultGpsSourceMode: String = "BOTH",
    val defaultPrimaryGpsSource: String = "driver_phone",
    val gpsFreshnessThresholdSec: Long = 45L,
    val mapsConfigured: Boolean = false,
    val logoData: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GalleryItem(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val title: String = "",
    val caption: String = "",
    val imageData: String = "",
    val displayOrder: Long = 0L,
    val active: Boolean = true,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SchoolClass(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val name: String = "",
    val section: String = "",
    val classTeacherId: String = "",
    val classTeacherName: String = "",
    val teacherEmails: List<String> = emptyList(),
    val subjects: List<String> = emptyList(),
    val academicSession: String = "2026-2027",
    val roomNumber: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val displayName: String get() = if (section.isNotBlank()) "$name - $section" else name
}

@Keep
@IgnoreExtraProperties
data class Student(
    @DocumentId val id: String = "",
    val admissionNumber: String = "",
    val admissionDate: String = "",
    val aadharNumber: String = "",
    val fullName: String = "",
    val classId: String = "",
    val className: String = "",
    val section: String = "",
    val rollNumber: String = "",
    val academicSession: String = "2026-2027",
    val classTeacherName: String = "",
    val parentName: String = "",
    val parentPhone: String = "",
    val parentEmail: String = "",
    val parentUids: List<String> = emptyList(),
    val teacherEmails: List<String> = emptyList(),
    val photoData: String = "",
    val busRouteId: String = "",
    val assignedBusId: String = "",
    val busStopName: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val admissionNumber: String = "",
    val classId: String = "",
    val className: String = "",
    val date: String = "",
    val monthKey: String = "",
    val status: String = "present",
    val remarks: String = "",
    val markedByUid: String = "",
    val markedByName: String = "",
    val parentUids: List<String> = emptyList(),
    val parentEmail: String = "",
    val teacherEmails: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ParentLinkRequest(
    @DocumentId val id: String = "",
    val parentUid: String = "",
    val parentName: String = "",
    val parentEmail: String = "",
    val parentPhone: String = "",
    val admissionNumber: String = "",
    val status: String = "pending",
    val resolvedStudentId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun serverTimeNow(): FieldValue = FieldValue.serverTimestamp()
