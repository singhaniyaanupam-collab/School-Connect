package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Accountant
import com.example.data.model.AccountantInvite
import com.example.data.model.AttendanceRecord
import com.example.data.model.AuditLog
import com.example.data.model.Bus
import com.example.data.model.BusTrip
import com.example.data.model.DriverInvite
import com.example.data.model.ExamResult
import com.example.data.model.Examination
import com.example.data.model.FeeInvoice
import com.example.data.model.FeePayment
import com.example.data.model.FeeStructure
import com.example.data.model.GalleryItem
import com.example.data.model.Homework
import com.example.data.model.HomeworkSubmission
import com.example.data.model.LeaveApplication
import com.example.data.model.LiveBusLocation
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
import com.example.data.model.TeacherInvite
import com.example.data.model.Timetable
import com.example.data.model.TransportRoute
import com.example.data.model.UserRole
import com.example.data.repository.AuthRepository
import com.example.data.repository.ResolvedSession
import com.example.data.repository.SchoolReadRepository
import com.example.data.repository.SchoolWriteRepository
import com.example.data.repository.StartedTripResponse
import com.example.data.repository.TransportTrackingRepository
import com.example.data.repository.UiState
import com.example.data.repository.unwrapFirestoreError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SchoolAppState(
    val settings: SchoolSettings = SchoolSettings(),
    val gallery: List<GalleryItem> = emptyList(),
    val classes: List<SchoolClass> = emptyList(),
    val students: List<Student> = emptyList(),
    val teachers: List<Teacher> = emptyList(),
    val accountants: List<Accountant> = emptyList(),
    val attendance: List<AttendanceRecord> = emptyList(),
    val notices: List<Notice> = emptyList(),
    val feeStructures: List<FeeStructure> = emptyList(),
    val feeInvoices: List<FeeInvoice> = emptyList(),
    val feePayments: List<FeePayment> = emptyList(),
    val onlineClasses: List<OnlineClass> = emptyList(),
    val homework: List<Homework> = emptyList(),
    val submissions: List<HomeworkSubmission> = emptyList(),
    val examinations: List<Examination> = emptyList(),
    val examResults: List<ExamResult> = emptyList(),
    val buses: List<Bus> = emptyList(),
    val transportRoutes: List<TransportRoute> = emptyList(),
    val timetables: List<Timetable> = emptyList(),
    val leaves: List<LeaveApplication> = emptyList(),
    val events: List<SchoolEvent> = emptyList(),
    val notifications: List<NotificationItem> = emptyList(),
    val readNotificationIds: Set<String> = emptySet(),
    val linkRequests: List<ParentLinkRequest> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val liveTeacherInvite: TeacherInvite? = null,
    val liveAccountantInvite: AccountantInvite? = null,
    val liveDriverInvite: DriverInvite? = null,
    val driverTrips: List<BusTrip> = emptyList()
)

class SchoolViewModel(
    private val authRepo: AuthRepository,
    private val readRepo: SchoolReadRepository,
    private val writeRepo: SchoolWriteRepository,
    val currentUserId: String,
    private val transportRepo: TransportTrackingRepository? = null
) : ViewModel() {

    private val _sessionState = MutableStateFlow<UiState<ResolvedSession>>(UiState.Loading)
    val sessionState: StateFlow<UiState<ResolvedSession>> = _sessionState.asStateFlow()

    private val _selectedStudentId = MutableStateFlow<String?>(null)
    val selectedStudentId: StateFlow<String?> = _selectedStudentId.asStateFlow()

    private val _adminPreviewRole = MutableStateFlow<UserRole?>(null)
    val adminPreviewRole: StateFlow<UserRole?> = _adminPreviewRole.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _dataState = MutableStateFlow<UiState<SchoolAppState>>(UiState.Loading)
    val dataState: StateFlow<UiState<SchoolAppState>> = _dataState.asStateFlow()

    init {
        loadSessionAndStreams()
    }

    fun loadSessionAndStreams() {
        viewModelScope.launch {
            _sessionState.value = UiState.Loading
            val sessionResult = authRepo.resolveAndSyncSession()
            sessionResult.fold(
                onSuccess = { session ->
                    _sessionState.value = UiState.Success(session)
                    observeRoleScopedStreams(session)
                },
                onFailure = { error ->
                    _sessionState.value = UiState.Error(error.localizedMessage ?: "Failed to resolve user role")
                }
            )
        }
    }

    private fun <T> Flow<T>.safe(defaultValue: T): Flow<T> =
        this.catch { error ->
            unwrapFirestoreError(error)
            emit(defaultValue)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeRoleScopedStreams(session: ResolvedSession) {
        val role = UserRole.fromKey(session.profile.role)
        val uid = session.profile.userId
        val email = session.profile.email
        val schoolId = session.profile.schoolId.ifBlank { SCHOOL_ID_MAIN }

        viewModelScope.launch {
            transportRepo?.syncMyAccessClaims()
        }

        val inviteFlow: Flow<TeacherInvite?> = if (role == UserRole.TEACHER) {
            authRepo.observeTeacherInvite(email)
                .onStart { emit(session.teacherInvite) }
                .safe(session.teacherInvite)
        } else {
            flowOf(session.teacherInvite)
        }

        val accountantInviteFlow: Flow<AccountantInvite?> = if (role == UserRole.ACCOUNTANT) {
            authRepo.observeAccountantInvite(email)
                .onStart { emit(session.accountantInvite) }
                .safe(session.accountantInvite)
        } else {
            flowOf(session.accountantInvite)
        }

        val driverInviteFlow: Flow<DriverInvite?> = if (role == UserRole.DRIVER) {
            authRepo.observeDriverInvite(email)
                .onStart { emit(session.driverInvite) }
                .safe(session.driverInvite)
        } else {
            flowOf(session.driverInvite)
        }

        val driverTripsFlow: Flow<List<BusTrip>> = if (role == UserRole.DRIVER && transportRepo != null) {
            transportRepo.observeDriverTrips(schoolId, uid).safe(emptyList())
        } else {
            flowOf(emptyList())
        }

        val studentsFlow = when (role) {
            UserRole.ADMIN, UserRole.ACCOUNTANT -> readRepo.observeAllStudentsAdmin()
            UserRole.TEACHER -> inviteFlow.flatMapLatest { invite ->
                val classIds = invite?.assignedClassIds ?: session.profile.assignedClassIds
                readRepo.observeStudentsForTeacher(email, classIds)
            }
            UserRole.PARENT -> readRepo.observeStudentsForParent(uid, email)
            UserRole.DRIVER -> flowOf(emptyList())
        }.safe(emptyList())

        val attendanceFlow = when (role) {
            UserRole.ADMIN -> readRepo.observeAttendanceAdmin()
            UserRole.TEACHER -> inviteFlow.flatMapLatest { invite ->
                val classIds = invite?.assignedClassIds ?: session.profile.assignedClassIds
                readRepo.observeAttendanceForTeacher(email, classIds)
            }
            UserRole.PARENT -> readRepo.observeAttendanceForParent(uid, email)
            UserRole.ACCOUNTANT, UserRole.DRIVER -> flowOf(emptyList())
        }.safe(emptyList())

        val noticesFlow = when (role) {
            UserRole.ADMIN -> readRepo.observeAllNoticesAdmin()
            UserRole.ACCOUNTANT -> flowOf(emptyList())
            else -> readRepo.observePublishedNotices()
        }.safe(emptyList())

        val invoicesFlow = when (role) {
            UserRole.ADMIN, UserRole.ACCOUNTANT -> readRepo.observeFeeInvoicesAdmin()
            UserRole.PARENT -> readRepo.observeFeeInvoicesForParent(uid, email)
            UserRole.TEACHER, UserRole.DRIVER -> flowOf(emptyList())
        }.safe(emptyList())

        val paymentsFlow = when (role) {
            UserRole.ADMIN, UserRole.ACCOUNTANT -> readRepo.observeFeePaymentsAdmin()
            UserRole.PARENT -> readRepo.observeFeePaymentsForParent(uid, email)
            UserRole.TEACHER, UserRole.DRIVER -> flowOf(emptyList())
        }.safe(emptyList())

        val submissionsFlow = when (role) {
            UserRole.ADMIN -> readRepo.observeSubmissionsAdmin()
            UserRole.TEACHER -> inviteFlow.flatMapLatest { invite ->
                val classIds = invite?.assignedClassIds ?: session.profile.assignedClassIds
                readRepo.observeSubmissionsForTeacher(email, classIds)
            }
            UserRole.PARENT -> readRepo.observeSubmissionsForParent(uid)
            UserRole.ACCOUNTANT, UserRole.DRIVER -> flowOf(emptyList())
        }.safe(emptyList())

        val resultsFlow = when (role) {
            UserRole.ADMIN -> readRepo.observeResultsAdmin()
            UserRole.TEACHER -> inviteFlow.flatMapLatest { invite ->
                val classIds = invite?.assignedClassIds ?: session.profile.assignedClassIds
                readRepo.observeResultsForTeacher(email, classIds)
            }
            UserRole.PARENT -> readRepo.observePublishedResultsForParent(uid, email)
            UserRole.ACCOUNTANT, UserRole.DRIVER -> flowOf(emptyList())
        }.safe(emptyList())

        val leavesFlow = when (role) {
            UserRole.ADMIN -> readRepo.observeLeavesAdmin()
            UserRole.TEACHER -> inviteFlow.flatMapLatest { invite ->
                val classIds = invite?.assignedClassIds ?: session.profile.assignedClassIds
                readRepo.observeLeavesForTeacher(email, classIds)
            }
            UserRole.PARENT -> readRepo.observeLeavesForParent(uid)
            UserRole.ACCOUNTANT, UserRole.DRIVER -> flowOf(emptyList())
        }.safe(emptyList())

        val teachersFlow = if (role == UserRole.ADMIN) readRepo.observeTeachersAdmin().safe(emptyList())
        else flowOf(emptyList())

        val accountantsFlow = if (role == UserRole.ADMIN) readRepo.observeAccountantsAdmin().safe(emptyList())
        else flowOf(emptyList())

        val staffFlow = combine(teachersFlow, accountantsFlow) { teachers, accountants ->
            teachers to accountants
        }

        val linkReqFlow = when (role) {
            UserRole.ADMIN -> readRepo.observeParentLinkRequestsAdmin()
            UserRole.ACCOUNTANT, UserRole.DRIVER -> flowOf(emptyList())
            else -> authRepo.observeMyParentLinkRequests(uid)
        }.safe(emptyList())

        val auditFlow = if (role == UserRole.ADMIN) readRepo.observeAuditLogsAdmin().safe(emptyList())
        else flowOf(emptyList())

        val invitesBundleFlow = combine(
            inviteFlow,
            accountantInviteFlow,
            driverInviteFlow,
            driverTripsFlow
        ) { teacherInv, accountantInv, driverInv, driverTrips ->
            InviteBundle(teacherInv, accountantInv, driverInv, driverTrips)
        }

        val coreFlow = combine(
            readRepo.observeSchoolSettings().safe(SchoolSettings()),
            readRepo.observeGallery().safe(emptyList()),
            readRepo.observeClasses().safe(emptyList()),
            studentsFlow,
            staffFlow
        ) { settings, gallery, classes, students, staff ->
            CoreSlice(settings, gallery, classes, students, staff.first, staff.second)
        }

        val academicFlow = combine(
            attendanceFlow,
            noticesFlow,
            readRepo.observeOnlineClasses().safe(emptyList()),
            readRepo.observeHomework().safe(emptyList()),
            submissionsFlow
        ) { attendance, notices, onlineClasses, homework, submissions ->
            AcademicSlice(attendance, notices, onlineClasses, homework, submissions)
        }

        val financeExamFlow = combine(
            readRepo.observeFeeStructures().safe(emptyList()),
            invoicesFlow,
            paymentsFlow,
            readRepo.observeExaminations().safe(emptyList()),
            resultsFlow
        ) { feeStructures, invoices, payments, exams, results ->
            FinanceExamSlice(feeStructures, invoices, payments, exams, results)
        }

        val opsFlow = combine(
            readRepo.observeBuses().safe(emptyList()),
            readRepo.observeTransportRoutes().safe(emptyList()),
            readRepo.observeTimetables().safe(emptyList()),
            leavesFlow,
            readRepo.observeEvents().safe(emptyList())
        ) { buses, routes, timetables, leaves, events ->
            OpsSlice(buses, routes, timetables, leaves, events)
        }

        val commsFlow = combine(
            readRepo.observeNotificationsForUser(uid, email).safe(emptyList()),
            authRepo.observeReadNotificationIds(uid).safe(emptySet()),
            linkReqFlow,
            auditFlow,
            invitesBundleFlow
        ) { notifications, readIds, linkReqs, auditLogs, invitesBundle ->
            CommsSlice(
                notifications = notifications,
                readIds = readIds,
                linkRequests = linkReqs,
                auditLogs = auditLogs,
                liveInvite = invitesBundle.teacherInvite,
                liveAccountantInvite = invitesBundle.accountantInvite,
                liveDriverInvite = invitesBundle.driverInvite,
                driverTrips = invitesBundle.driverTrips
            )
        }

        viewModelScope.launch {
            combine(coreFlow, academicFlow, financeExamFlow, opsFlow, commsFlow) { core, acad, fin, ops, comms ->
                SchoolAppState(
                    settings = core.settings,
                    gallery = core.gallery,
                    classes = core.classes,
                    students = core.students,
                    teachers = core.teachers,
                    accountants = core.accountants,
                    attendance = acad.attendance,
                    notices = acad.notices,
                    feeStructures = fin.feeStructures,
                    feeInvoices = fin.invoices,
                    feePayments = fin.payments,
                    onlineClasses = acad.onlineClasses,
                    homework = acad.homework,
                    submissions = acad.submissions,
                    examinations = fin.exams,
                    examResults = fin.results,
                    buses = ops.buses,
                    transportRoutes = ops.routes,
                    timetables = ops.timetables,
                    leaves = ops.leaves,
                    events = ops.events,
                    notifications = comms.notifications,
                    readNotificationIds = comms.readIds,
                    linkRequests = comms.linkRequests,
                    auditLogs = comms.auditLogs,
                    liveTeacherInvite = comms.liveInvite,
                    liveAccountantInvite = comms.liveAccountantInvite,
                    liveDriverInvite = comms.liveDriverInvite,
                    driverTrips = comms.driverTrips
                )
            }
                .map<SchoolAppState, UiState<SchoolAppState>> { state ->
                    if (_selectedStudentId.value == null && state.students.isNotEmpty()) {
                        _selectedStudentId.value = state.students.first().id
                    }
                    UiState.Success(state)
                }
                .catch { error ->
                    val unwrapped = unwrapFirestoreError(error)
                    emit(UiState.Error(unwrapped.localizedMessage ?: "Failed to sync school data"))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000L),
                    initialValue = UiState.Loading
                )
                .collect { _dataState.value = it }
        }
    }

    fun selectStudent(studentId: String) {
        _selectedStudentId.value = studentId
    }

    fun setAdminPreviewRole(role: UserRole?) {
        val currentSession = (_sessionState.value as? UiState.Success)?.data ?: return
        if (UserRole.fromKey(currentSession.profile.role) == UserRole.ADMIN) {
            _adminPreviewRole.value = role
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun showFeedback(message: String) {
        _feedbackMessage.value = message
    }

    fun runAction(successMessage: String, block: suspend () -> Result<*>) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                block().fold(
                    onSuccess = { _feedbackMessage.value = successMessage },
                    onFailure = { e -> _feedbackMessage.value = e.localizedMessage ?: "Operation failed" }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updatePhone(phone: String) = runAction("Mobile number updated") {
        authRepo.updatePhoneNumber(phone).also {
            if (it.isSuccess) loadSessionAndStreams()
        }
    }

    fun updateParentProfile(displayName: String, phone: String) = runAction("Parent profile updated") {
        authRepo.updateParentProfile(displayName, phone).also {
            if (it.isSuccess) loadSessionAndStreams()
        }
    }

    fun submitParentLinkRequest(parentName: String, phone: String, admissionNumber: String) =
        runAction("Link request sent to School Admin") {
            authRepo.submitParentLinkRequest(parentName, phone, admissionNumber)
        }

    fun markNotificationRead(notifId: String) {
        viewModelScope.launch {
            authRepo.markNotificationRead(currentUserId, notifId)
        }
    }

    fun saveSettings(settings: SchoolSettings, actorRole: String) =
        runAction("School profile & settings saved") { writeRepo.saveSchoolSettings(settings, actorRole) }

    fun addGalleryItem(item: GalleryItem) =
        runAction("Campus photo added to carousel") { writeRepo.addGalleryItem(item) }

    fun deleteGalleryItem(itemId: String) =
        runAction("Photo removed from carousel") { writeRepo.deleteGalleryItem(itemId) }

    fun saveClass(schoolClass: SchoolClass) =
        runAction("Class saved") { writeRepo.saveClass(schoolClass) }

    fun saveTeacher(teacher: Teacher) =
        runAction("Teacher account & permissions saved") { writeRepo.saveTeacher(teacher) }

    fun deleteTeacher(teacher: Teacher) =
        runAction("Teacher ${teacher.name} deleted") { writeRepo.deleteTeacher(teacher) }

    fun updateMyTeacherPhoto(teacherEmail: String, teacherId: String, photoData: String) =
        runAction("Profile photo updated") {
            writeRepo.updateMyTeacherPhoto(teacherEmail, teacherId, photoData)
        }

    fun saveAccountant(accountant: Accountant) =
        runAction("Accountant profile saved") { writeRepo.saveAccountant(accountant) }

    fun deleteAccountant(accountant: Accountant) =
        runAction("Accountant ${accountant.name} deleted") { writeRepo.deleteAccountant(accountant) }

    fun saveStudent(student: Student) =
        runAction("Student profile saved") { writeRepo.saveStudent(student) }

    fun deleteStudent(student: Student) =
        runAction("Student ${student.fullName} deleted") { writeRepo.deleteStudent(student) }

    fun importStudentsBatch(students: List<Student>) = runAction("Imported ${students.size} students") {
        var lastError: Throwable? = null
        for (stu in students) {
            val res = writeRepo.saveStudent(stu)
            if (res.isFailure) lastError = res.exceptionOrNull()
        }
        if (lastError != null) Result.failure<Unit>(lastError) else Result.success(Unit)
    }

    fun approveLinkRequest(req: ParentLinkRequest, student: Student) =
        runAction("Parent linked to ${student.fullName}") { writeRepo.approveParentLinkRequest(req, student) }

    fun rejectLinkRequest(req: ParentLinkRequest) =
        runAction("Parent link request declined") { writeRepo.rejectParentLinkRequest(req) }

    fun markAttendance(
        students: List<Student>,
        statusMap: Map<String, String>,
        date: String,
        remarks: String,
        actorRole: String,
        actorName: String
    ) = runAction("Attendance saved for $date") {
        writeRepo.markAttendanceBatch(students, statusMap, date, remarks, actorRole, actorName)
    }

    fun saveNotice(notice: Notice, actorRole: String) =
        runAction("Notice published") { writeRepo.saveNotice(notice, actorRole) }

    fun deleteNotice(noticeId: String) =
        runAction("Notice deleted") { writeRepo.deleteNotice(noticeId) }

    fun saveFeeStructure(structure: FeeStructure) =
        runAction("Fee structure saved") { writeRepo.saveFeeStructure(structure) }

    fun deleteFeeStructure(structureId: String) =
        runAction("Fee structure deleted") { writeRepo.deleteFeeStructure(structureId) }

    fun assignFeeInvoice(
        student: Student,
        title: String,
        totalAmount: Long,
        discountAmount: Long,
        lateFeeAmount: Long,
        dueDate: String,
        installmentsCount: Int,
        dueMonths: List<String> = emptyList(),
        actorRole: String = "admin"
    ) = runAction("Fee invoice assigned to ${student.fullName}") {
        writeRepo.assignFeeInvoiceToStudent(
            student = student,
            title = title,
            totalAmount = totalAmount,
            discountAmount = discountAmount,
            lateFeeAmount = lateFeeAmount,
            dueDate = dueDate,
            installmentsCount = installmentsCount,
            dueMonths = dueMonths,
            actorRole = actorRole
        )
    }

    fun assignFeeInvoices(
        students: List<Student>,
        title: String,
        totalAmount: Long,
        discountAmount: Long,
        lateFeeAmount: Long,
        dueDate: String,
        installmentsCount: Int,
        dueMonths: List<String> = emptyList(),
        actorRole: String = "admin"
    ) = runAction(
        if (students.size == 1) "Fee invoice assigned to ${students.first().fullName}"
        else "Fee invoice assigned to ${students.size} students"
    ) {
        writeRepo.assignFeeInvoicesToStudents(
            students = students,
            title = title,
            totalAmount = totalAmount,
            discountAmount = discountAmount,
            lateFeeAmount = lateFeeAmount,
            dueDate = dueDate,
            installmentsCount = installmentsCount,
            dueMonths = dueMonths,
            actorRole = actorRole
        )
    }

    fun initiatePayment(invoice: FeeInvoice, amount: Long, method: String, ref: String, remarks: String) =
        runAction("Payment submitted for backend verification") {
            writeRepo.initiateFeePayment(invoice, amount, method, ref, remarks)
        }

    fun verifyPayment(
        payment: FeePayment,
        invoice: FeeInvoice?,
        status: String,
        remarks: String,
        actorRole: String = "admin"
    ) = runAction("Payment marked $status") {
        writeRepo.verifyOrRejectPaymentAdmin(payment, invoice, status, remarks, actorRole)
    }

    fun saveOnlineClass(session: OnlineClass) =
        runAction("Online class saved") { writeRepo.saveOnlineClass(session) }

    fun saveHomework(hw: Homework) =
        runAction("Homework saved") { writeRepo.saveHomework(hw) }

    fun submitHomework(hw: Homework, student: Student, notes: String, attachmentName: String, attachmentUrl: String) =
        runAction("Homework submitted") {
            writeRepo.submitHomework(hw, student, notes, attachmentName, attachmentUrl)
        }

    fun reviewHomeworkSubmission(submissionId: String, teacherFeedback: String) =
        runAction("Homework submission reviewed") {
            writeRepo.reviewHomeworkSubmission(submissionId, teacherFeedback)
        }

    fun saveExamination(exam: Examination) =
        runAction("Examination saved") { writeRepo.saveExamination(exam) }

    fun saveExamResult(
        exam: Examination,
        student: Student,
        marks: Map<String, Long>,
        remarks: String,
        published: Boolean,
        actorRole: String
    ) = runAction("Marks saved for ${student.fullName}") {
        writeRepo.saveExamResult(exam, student, marks, remarks, published, actorRole)
    }

    fun setExamPublished(exam: Examination, results: List<ExamResult>, publish: Boolean) =
        runAction(if (publish) "Results published to parents" else "Results hidden from parents") {
            writeRepo.setExamResultsPublished(exam, results, publish)
        }

    fun saveBus(bus: Bus) =
        runAction("Bus saved") { writeRepo.saveBus(bus) }

    fun saveTransportRoute(route: TransportRoute) =
        runAction("Transport route saved") { writeRepo.saveTransportRoute(route) }

    fun observeLiveBusLocation(schoolId: String, busId: String): Flow<LiveBusLocation?> =
        transportRepo?.observeLiveBusLocation(schoolId, busId) ?: flowOf(null)

    fun saveTimetable(timetable: Timetable) =
        runAction("Timetable updated") { writeRepo.saveTimetable(timetable) }

    fun submitLeave(student: Student, parentName: String, from: String, to: String, reason: String, attName: String, attUrl: String) =
        runAction("Leave application submitted") {
            writeRepo.submitLeaveApplication(student, parentName, from, to, reason, attName, attUrl)
        }

    fun reviewLeave(leave: LeaveApplication, approved: Boolean, note: String, actorRole: String) =
        runAction(if (approved) "Leave approved" else "Leave rejected") {
            writeRepo.reviewLeaveApplication(leave.id, leave.parentUid, leave.studentName, leave.classId, approved, note, actorRole)
        }

    fun saveEvent(event: SchoolEvent) =
        runAction("Event saved") { writeRepo.saveEvent(event) }

    fun broadcastNotification(title: String, body: String, type: String) =
        runAction("Notification broadcast sent") {
            writeRepo.sendNotification(title, body, type, "ALL", "all", "ALL")
        }

    fun startDriverTrip(
        busId: String,
        routeId: String,
        onStarted: (StartedTripResponse) -> Unit
    ) {
        val repo = transportRepo ?: return
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repo.startBusTrip(busId, routeId).fold(
                    onSuccess = { started ->
                        _feedbackMessage.value = "Live bus trip started"
                        onStarted(started)
                    },
                    onFailure = { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Unable to start bus trip"
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun endDriverTrip(tripId: String) {
        val repo = transportRepo ?: return
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repo.endBusTrip(tripId).fold(
                    onSuccess = { _feedbackMessage.value = "Bus trip ended" },
                    onFailure = { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Failed to close trip on server; local GPS stopped"
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    private data class CoreSlice(
        val settings: SchoolSettings,
        val gallery: List<GalleryItem>,
        val classes: List<SchoolClass>,
        val students: List<Student>,
        val teachers: List<Teacher>,
        val accountants: List<Accountant>
    )

    private data class AcademicSlice(
        val attendance: List<AttendanceRecord>,
        val notices: List<Notice>,
        val onlineClasses: List<OnlineClass>,
        val homework: List<Homework>,
        val submissions: List<HomeworkSubmission>
    )

    private data class FinanceExamSlice(
        val feeStructures: List<FeeStructure>,
        val invoices: List<FeeInvoice>,
        val payments: List<FeePayment>,
        val exams: List<Examination>,
        val results: List<ExamResult>
    )

    private data class OpsSlice(
        val buses: List<Bus>,
        val routes: List<TransportRoute>,
        val timetables: List<Timetable>,
        val leaves: List<LeaveApplication>,
        val events: List<SchoolEvent>
    )

    private data class InviteBundle(
        val teacherInvite: TeacherInvite?,
        val accountantInvite: AccountantInvite?,
        val driverInvite: DriverInvite?,
        val driverTrips: List<BusTrip>
    )

    private data class CommsSlice(
        val notifications: List<NotificationItem>,
        val readIds: Set<String>,
        val linkRequests: List<ParentLinkRequest>,
        val auditLogs: List<AuditLog>,
        val liveInvite: TeacherInvite?,
        val liveAccountantInvite: AccountantInvite?,
        val liveDriverInvite: DriverInvite?,
        val driverTrips: List<BusTrip>
    )
}
