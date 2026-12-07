package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class Notice(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "general",
    val pinned: Boolean = false,
    val published: Boolean = true,
    val targetClassId: String = "ALL",
    val targetClassName: String = "All Classes",
    val attachmentName: String = "",
    val attachmentUrl: String = "",
    val attachmentType: String = "none",
    val publishedDate: String = "",
    val scheduledFor: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FeeStructure(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val title: String = "",
    val academicSession: String = "2026-2027",
    val classId: String = "",
    val className: String = "",
    val tuitionFee: Long = 0L,
    val transportFee: Long = 0L,
    val labFee: Long = 0L,
    val examFee: Long = 0L,
    val totalAmount: Long = 0L,
    val dueDate: String = "",
    val dueMonths: List<String> = emptyList(),
    val installmentsCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FeeInvoice(
    @DocumentId val id: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val classId: String = "",
    val className: String = "",
    val academicSession: String = "2026-2027",
    val title: String = "",
    val totalAmount: Long = 0L,
    val discountAmount: Long = 0L,
    val lateFeeAmount: Long = 0L,
    val paidAmount: Long = 0L,
    val pendingAmount: Long = 0L,
    val dueDate: String = "",
    val dueMonths: List<String> = emptyList(),
    val status: String = "pending",
    val installments: List<String> = emptyList(),
    val parentUids: List<String> = emptyList(),
    val parentEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FeePayment(
    @DocumentId val id: String = "",
    val invoiceId: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val parentUid: String = "",
    val parentUids: List<String> = emptyList(),
    val parentEmail: String = "",
    val amount: Long = 0L,
    val paymentMethod: String = "razorpay",
    val razorpayOrderId: String = "",
    val razorpayPaymentId: String = "",
    val receiptNumber: String = "",
    val status: String = "pending_verification",
    val remarks: String = "",
    val verifiedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OnlineClass(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val title: String = "",
    val subject: String = "",
    val classId: String = "",
    val className: String = "",
    val teacherUid: String = "",
    val teacherName: String = "",
    val meetingUrl: String = "",
    val recordedVideoUrl: String = "",
    val studyMaterialName: String = "",
    val studyMaterialUrl: String = "",
    val scheduledDate: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val status: String = "upcoming",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Homework(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val title: String = "",
    val description: String = "",
    val subject: String = "",
    val classId: String = "",
    val className: String = "",
    val dueDate: String = "",
    val attachmentName: String = "",
    val attachmentUrl: String = "",
    val attachmentType: String = "none",
    val teacherUid: String = "",
    val teacherName: String = "",
    val allowSubmission: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HomeworkSubmission(
    @DocumentId val id: String = "",
    val homeworkId: String = "",
    val homeworkTitle: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val classId: String = "",
    val parentUid: String = "",
    val parentUids: List<String> = emptyList(),
    val teacherEmails: List<String> = emptyList(),
    val notes: String = "",
    val attachmentName: String = "",
    val attachmentUrl: String = "",
    val status: String = "submitted",
    val teacherFeedback: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Examination(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val title: String = "",
    val academicSession: String = "2026-2027",
    val classId: String = "",
    val className: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val maxMarksPerSubject: Long = 100L,
    val gradingScale: String = "A+ (90+), A (80+), B (70+), C (60+), D (50+), F (<50)",
    val published: Boolean = false,
    val examSchedule: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExamResult(
    @DocumentId val id: String = "",
    val examId: String = "",
    val examTitle: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val classId: String = "",
    val className: String = "",
    val published: Boolean = false,
    val subjectMarks: Map<String, Long> = emptyMap(),
    val totalObtained: Long = 0L,
    val totalMaximum: Long = 100L,
    val percentage: Double = 0.0,
    val grade: String = "",
    val remarks: String = "",
    val parentUids: List<String> = emptyList(),
    val parentEmail: String = "",
    val teacherEmails: List<String> = emptyList(),
    val enteredByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Bus(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val busNumber: String = "",
    val vehicleRegNumber: String = "",
    val capacity: Long = 40L,
    val driverName: String = "",
    val driverPhone: String = "",
    val attendantName: String = "",
    val gpsDeviceId: String = "",
    val assignedDriverId: String = "",
    val assignedDriverUid: String = "",
    val assignedDriverEmail: String = "",
    val gpsSourceMode: String = "BOTH",
    val primaryGpsSource: String = "driver_phone",
    val freshnessThresholdSec: Long = 45L,
    val activeTripId: String = "",
    val activeTripStatus: String = "idle",
    val activeGpsSource: String = "",
    val authorizedParentUids: List<String> = emptyList(),
    val gpsActive: Boolean = false,
    val currentLat: Double? = null,
    val currentLng: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TransportRoute(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val routeName: String = "",
    val busId: String = "",
    val busNumber: String = "",
    val driverName: String = "",
    val driverPhone: String = "",
    val pickupPoints: List<String> = emptyList(),
    val stops: List<RouteStop> = emptyList(),
    val dropTimings: String = "",
    val monthlyFee: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Timetable(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val classId: String = "",
    val className: String = "",
    val dayOfWeek: String = "Monday",
    val periods: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaveApplication(
    @DocumentId val id: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val classId: String = "",
    val className: String = "",
    val parentUid: String = "",
    val parentName: String = "",
    val parentUids: List<String> = emptyList(),
    val teacherEmails: List<String> = emptyList(),
    val fromDate: String = "",
    val toDate: String = "",
    val reason: String = "",
    val attachmentName: String = "",
    val attachmentUrl: String = "",
    val status: String = "pending",
    val reviewedByUid: String = "",
    val reviewerNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SchoolEvent(
    @DocumentId val id: String = "",
    val schoolId: String = SCHOOL_ID_MAIN,
    val title: String = "",
    val description: String = "",
    val eventDate: String = "",
    val timeRange: String = "",
    val location: String = "",
    val category: String = "academic",
    val targetClassId: String = "ALL",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val type: String = "notice",
    val targetUid: String = "ALL",
    val targetEmail: String = "",
    val targetRole: String = "all",
    val targetClassId: String = "ALL",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val actorRole: String = "",
    val action: String = "",
    val targetCollection: String = "",
    val targetDocId: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
