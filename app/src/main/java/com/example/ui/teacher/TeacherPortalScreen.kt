package com.example.ui.teacher

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Class
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AttendanceRecord
import com.example.data.model.LeaveApplication
import com.example.data.model.Student
import com.example.data.model.TeacherInvite
import com.example.data.model.UserProfile
import com.example.data.repository.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EncodedOrRemoteImage
import com.example.ui.components.ErrorBanner
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.SchoolSectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.StudentAvatar
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueBright
import com.example.ui.theme.SoftOrange
import com.example.ui.viewmodel.SchoolAppState
import com.example.ui.viewmodel.SchoolViewModel
import com.example.util.MediaAndPdfUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class TeacherTab(val label: String, val icon: ImageVector) {
    OVERVIEW("Overview", Icons.Rounded.Dashboard),
    ATTENDANCE("Attendance", Icons.AutoMirrored.Rounded.FactCheck),
    ACADEMICS("Academics", Icons.AutoMirrored.Rounded.Assignment),
    MARKS("Marks", Icons.Rounded.Grade),
    LEAVES("Leaves", Icons.AutoMirrored.Rounded.EventNote)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherPortalScreen(
    userProfile: UserProfile,
    teacherInvite: TeacherInvite?,
    dataState: UiState<SchoolAppState>,
    feedbackMessage: String?,
    isAdminPreview: Boolean,
    vm: SchoolViewModel,
    onExitAdminPreview: () -> Unit,
    onSignOut: () -> Unit
) {
    var activeTab by remember { mutableStateOf(TeacherTab.OVERVIEW) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val googlePhotoUrl = remember {
        runCatching { Firebase.auth.currentUser?.photoUrl?.toString().orEmpty() }.getOrDefault("")
    }
    val appState = (dataState as? UiState.Success)?.data
    val liveInvite = appState?.liveTeacherInvite ?: teacherInvite
    val resolvedPhotoData = remember(liveInvite?.photoData, googlePhotoUrl) {
        liveInvite?.photoData?.takeIf { it.isNotBlank() } ?: googlePhotoUrl
    }
    val resolvedTeacherName = liveInvite?.name?.trim()?.ifBlank { userProfile.displayName }
        ?: userProfile.displayName.ifBlank { "Teacher" }
    val schoolDisplayName = appState?.settings?.schoolName?.trim()?.ifBlank { "ST. John's School" }
        ?: "ST. John's School"

    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            snackbarHostState.showSnackbar(feedbackMessage)
            vm.clearFeedback()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        EncodedOrRemoteImage(
                            imageData = appState?.settings?.logoData.orEmpty(),
                            contentDescription = "School logo",
                            fallbackDrawableRes = R.drawable.img_school_crest,
                            modifier = Modifier
                                .padding(start = 12.dp)
                                .size(40.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, SoftOrange.copy(alpha = 0.7f), CircleShape)
                                .testTag("teacher_header_school_logo")
                        )
                    },
                    title = {
                        TeacherDashboardHeaderTitle(
                            schoolName = schoolDisplayName,
                            teacherName = resolvedTeacherName
                        )
                    },
                    actions = {
                        if (isAdminPreview) {
                            TextButton(onClick = onExitAdminPreview, modifier = Modifier.testTag("teacher_exit_preview")) {
                                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Return to Admin", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Admin")
                            }
                        }
                        IconButton(onClick = onSignOut, modifier = Modifier.testTag("teacher_sign_out_button")) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign Out")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        TeacherTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 11.sp,
                                            lineHeight = 14.sp,
                                            letterSpacing = 0.sp
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("teacher_nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                if (useRail) {
                    NavigationRail {
                        TeacherTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (dataState) {
                        is UiState.Loading -> Box(Modifier.padding(16.dp)) { LoadingSkeletonList(4) }
                        is UiState.Error -> Box(Modifier.padding(16.dp)) { ErrorBanner(dataState.message) { vm.loadSessionAndStreams() } }
                        is UiState.Success -> {
                            val state = dataState.data
                            val activeInvite = state.liveTeacherInvite ?: teacherInvite
                            val emailLower = userProfile.email.trim().lowercase()
                            val assignedClassIds = activeInvite?.assignedClassIds?.toSet()
                                ?: userProfile.assignedClassIds.toSet()
                            val myClasses = if (isAdminPreview && assignedClassIds.isEmpty()) {
                                state.classes
                            } else {
                                state.classes.filter {
                                    it.id in assignedClassIds || emailLower in it.teacherEmails
                                }
                            }
                            val myStudents = state.students

                            when (activeTab) {
                                TeacherTab.OVERVIEW -> TeacherOverviewContent(
                                    state = state,
                                    userProfile = userProfile,
                                    teacherPhotoData = resolvedPhotoData,
                                    myClasses = myClasses,
                                    myStudents = myStudents,
                                    invite = activeInvite
                                )
                                TeacherTab.ATTENDANCE -> TeacherAttendanceContent(
                                    myClasses = myClasses,
                                    myStudents = myStudents,
                                    attendanceRecords = state.attendance,
                                    userProfile = userProfile,
                                    invite = activeInvite,
                                    onShowMessage = { msg ->
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(msg)
                                        }
                                    },
                                    onSubmitAttendance = { studentsToMark, statuses, markDate, markRemarks, actorName ->
                                        vm.markAttendance(
                                            students = studentsToMark,
                                            statusMap = statuses,
                                            date = markDate,
                                            remarks = markRemarks,
                                            actorRole = "teacher",
                                            actorName = actorName
                                        )
                                    }
                                )
                                TeacherTab.ACADEMICS -> TeacherAcademicsContent(
                                    state = state,
                                    myClasses = myClasses,
                                    userProfile = userProfile,
                                    invite = activeInvite,
                                    vm = vm,
                                    onShowMessage = { msg ->
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(msg)
                                        }
                                    }
                                )
                                TeacherTab.MARKS -> TeacherMarksContent(state, myStudents, vm)
                                TeacherTab.LEAVES -> TeacherLeavesContent(
                                    state = state,
                                    invite = activeInvite,
                                    vm = vm,
                                    onShowMessage = { msg ->
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(msg)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TeacherDashboardHeaderTitle(
    schoolName: String,
    teacherName: String
) {
    Column {
        Text(
            text = schoolName.ifBlank { "ST. John's School" },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = RoyalBlue,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("teacher_header_school_name")
        )
        Text(
            text = "${MediaAndPdfUtils.greetingForTimeOfDay()}, $teacherName",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("teacher_header_greeting")
        )
    }
}

@Composable
private fun TeacherOverviewContent(
    state: SchoolAppState,
    userProfile: UserProfile,
    teacherPhotoData: String,
    myClasses: List<com.example.data.model.SchoolClass>,
    myStudents: List<Student>,
    invite: TeacherInvite?
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TeacherProfileHeroCard(
                teacherName = invite?.name?.ifBlank { userProfile.displayName } ?: userProfile.displayName,
                teacherEmail = invite?.email?.ifBlank { userProfile.email } ?: userProfile.email,
                photoData = teacherPhotoData,
                classNames = myClasses.joinToString(", ") { it.displayName }.ifBlank { "No classes assigned yet" },
                subjects = (invite?.assignedSubjects ?: userProfile.assignedSubjects)
                    .joinToString(", ")
                    .ifBlank { "General Academics" }
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KpiMetricCard("Assigned Classes", "${myClasses.size}", "Active", Icons.Rounded.Class, RoyalBlue, Modifier.weight(1f))
                KpiMetricCard("My Students", "${myStudents.size}", "Roster", Icons.Rounded.Dashboard, PresentGreen, Modifier.weight(1f))
            }
        }
        item {
            SchoolSectionCard {
                Text("Delegated Permissions", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        if (invite?.canPublishNotices != false) "Notices: Allowed" else "Notices: Restricted",
                        if (invite?.canPublishNotices != false) "published" else "pending"
                    )
                    StatusPill(
                        if (invite?.canApproveLeaves != false) "Leaves: Allowed" else "Leaves: View Only",
                        if (invite?.canApproveLeaves != false) "published" else "pending"
                    )
                }
            }
        }
        item { Text("Assigned Student Directory", style = MaterialTheme.typography.titleLarge) }
        if (myStudents.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Assigned Students Yet",
                    message = "Students in your assigned classes will appear here automatically."
                )
            }
        } else {
            items(myStudents, key = { it.id }) { stu ->
                SchoolSectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StudentAvatar(stu.photoData, stu.fullName, size = 44.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stu.fullName, style = MaterialTheme.typography.titleSmall)
                            Text("Adm: ${stu.admissionNumber} • ${stu.className}-${stu.section} • Roll #${stu.rollNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { Text("Class Timetables", style = MaterialTheme.typography.titleLarge) }
        items(state.timetables.filter { tt -> myClasses.isEmpty() || myClasses.any { it.id == tt.classId } }, key = { it.id }) { tt ->
            SchoolSectionCard {
                Text("${tt.className} — ${tt.dayOfWeek}", style = MaterialTheme.typography.titleSmall)
                tt.periods.forEach { p -> Text("• $p", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
internal fun TeacherProfileHeroCard(
    teacherName: String,
    teacherEmail: String,
    photoData: String,
    classNames: String,
    subjects: String
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = RoyalBlue,
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("teacher_profile_hero_card")
    ) {
        Box(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(RoyalBlue, RoyalBlueBright)))
                .padding(18.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StudentAvatar(
                        photoData = photoData,
                        name = teacherName.ifBlank { "Teacher" },
                        size = 64.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = teacherName.ifBlank { "Faculty Member" },
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (teacherEmail.isNotBlank()) {
                            Text(
                                text = teacherEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.86f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = SoftOrange,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = subjects,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Assigned Classes: $classNames",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.94f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun TeacherAttendanceContent(
    myClasses: List<com.example.data.model.SchoolClass>,
    myStudents: List<Student>,
    attendanceRecords: List<AttendanceRecord>,
    userProfile: UserProfile,
    invite: TeacherInvite?,
    onShowMessage: (String) -> Unit,
    onSubmitAttendance: (
        students: List<Student>,
        statusMap: Map<String, String>,
        date: String,
        remarks: String,
        actorName: String
    ) -> Unit
) {
    var selectedClassId by remember(myClasses) { mutableStateOf(myClasses.firstOrNull()?.id ?: "") }
    var date by remember { mutableStateOf(MediaAndPdfUtils.todayDateString()) }
    var remarks by remember { mutableStateOf("") }
    val statusMap = remember { mutableStateMapOf<String, String>() }

    val classStudents = myStudents.filter { selectedClassId.isBlank() || it.classId == selectedClassId }
    val cleanDate = date.trim()
    val markedByStudentId = remember(attendanceRecords, cleanDate) {
        attendanceRecords
            .filter { it.date.trim() == cleanDate }
            .associateBy { it.studentId }
    }
    val unmarkedStudents = remember(classStudents, markedByStudentId) {
        classStudents.filter { it.id !in markedByStudentId }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SchoolSectionCard {
                Text("Mark Daily Attendance", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    myClasses.forEach { cls ->
                        FilterChip(
                            selected = selectedClassId == cls.id,
                            onClick = { selectedClassId = cls.id },
                            label = { Text(cls.displayName) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    modifier = Modifier.fillMaxWidth().testTag("teacher_attendance_date_input"),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("Session Remarks (Optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        }
        if (classStudents.isEmpty()) {
            item { EmptyStateCard("No Students in Class", "Select an assigned class with enrolled students.") }
        } else {
            items(classStudents, key = { it.id }) { stu ->
                val markedRecord = markedByStudentId[stu.id]
                val isLocked = markedRecord != null
                val current = markedRecord?.status?.lowercase() ?: (statusMap[stu.id] ?: "present")
                SchoolSectionCard(modifier = Modifier.testTag("teacher_attendance_card_${stu.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${stu.fullName} (Roll #${stu.rollNumber})",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        if (isLocked) {
                            StatusPill("MARKED: ${current.uppercase()}", current)
                        }
                    }
                    if (isLocked) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.testTag("attendance_locked_notice_${stu.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Attendance locked",
                                tint = SoftOrange,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Attendance has been marked",
                                style = MaterialTheme.typography.labelMedium,
                                color = SoftOrange
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("present", "absent", "late", "holiday").forEach { status ->
                            FilterChip(
                                selected = current == status,
                                onClick = {
                                    if (isLocked) {
                                        onShowMessage("Attendance has been marked")
                                    } else {
                                        statusMap[stu.id] = status
                                    }
                                },
                                label = { Text(status.replaceFirstChar { it.uppercase() }) },
                                modifier = Modifier.testTag("attendance_chip_${stu.id}_$status")
                            )
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        if (unmarkedStudents.isEmpty()) {
                            onShowMessage("Attendance has been marked")
                        } else {
                            val selectedClass = myClasses.firstOrNull { it.id == selectedClassId }
                            val resolvedMarker = selectedClass?.classTeacherName?.trim()?.takeIf { it.isNotBlank() }
                                ?: invite?.name?.trim()?.takeIf { it.isNotBlank() }
                                ?: userProfile.displayName
                            onSubmitAttendance(
                                unmarkedStudents,
                                unmarkedStudents.associate { it.id to (statusMap[it.id] ?: "present") },
                                cleanDate,
                                remarks,
                                resolvedMarker
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("teacher_submit_attendance_button")
                ) {
                    Text(
                        if (unmarkedStudents.isEmpty()) {
                            "Attendance has been marked"
                        } else {
                            "Submit Attendance (${unmarkedStudents.size} Students)"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TeacherMarksContent(
    state: SchoolAppState,
    myStudents: List<Student>,
    vm: SchoolViewModel
) {
    var selectedExam by remember(state.examinations) { mutableStateOf(state.examinations.firstOrNull()) }
    var targetStudent by remember { mutableStateOf<Student?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.examinations.isEmpty()) {
            item {
                EmptyStateCard("No Examinations Configured", "Examinations created by Admin will appear here for marks entry.")
            }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.examinations.forEach { exam ->
                        FilterChip(
                            selected = selectedExam?.id == exam.id,
                            onClick = { selectedExam = exam },
                            label = { Text(exam.title) }
                        )
                    }
                }
            }
            val exam = selectedExam
            if (exam != null) {
                items(myStudents.filter { exam.classId == "ALL" || it.classId == exam.classId }, key = { it.id }) { stu ->
                    val existingRes = state.examResults.firstOrNull { it.examId == exam.id && it.studentId == stu.id }
                    SchoolSectionCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stu.fullName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (existingRes != null) "Entered: ${existingRes.totalObtained}/${existingRes.totalMaximum} (${existingRes.grade})"
                                    else "Marks pending",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { targetStudent = stu },
                                enabled = !exam.published && existingRes?.published != true
                            ) {
                                Text(if (exam.published || existingRes?.published == true) "Published" else "Enter Marks")
                            }
                        }
                    }
                }
            }
        }
    }

    val examForEntry = selectedExam
    val stuForEntry = targetStudent
    if (examForEntry != null && stuForEntry != null) {
        var subjectInput by remember { mutableStateOf("Mathematics:88, Science:91, English:85") }
        var remarks by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { targetStudent = null },
            title = { Text("Marks: ${stuForEntry.fullName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Format: Subject:Score, Subject:Score (Max ${examForEntry.maxMarksPerSubject})", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = subjectInput, onValueChange = { subjectInput = it }, label = { Text("Subject Marks") }, minLines = 2)
                    OutlinedTextField(value = remarks, onValueChange = { remarks = it }, label = { Text("Remarks") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = subjectInput.split(",").mapNotNull { entry ->
                        val parts = entry.split(":")
                        val subj = parts.getOrNull(0)?.trim()
                        val score = parts.getOrNull(1)?.trim()?.toLongOrNull()
                        if (!subj.isNullOrBlank() && score != null) subj to score.coerceIn(0L, examForEntry.maxMarksPerSubject) else null
                    }.toMap()
                    if (parsed.isNotEmpty()) {
                        vm.saveExamResult(examForEntry, stuForEntry, parsed, remarks, false, "teacher")
                        targetStudent = null
                    }
                }) { Text("Save Marks") }
            },
            dismissButton = { TextButton(onClick = { targetStudent = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun TeacherLeavesContent(
    state: SchoolAppState,
    invite: TeacherInvite?,
    vm: SchoolViewModel,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val canApprove = invite?.canApproveLeaves != false
    TeacherLeavesBody(
        leaves = state.leaves,
        canApprove = canApprove,
        onApprove = { leave -> vm.reviewLeave(leave, true, "Approved by class teacher", "teacher") },
        onReject = { leave -> vm.reviewLeave(leave, false, "Declined", "teacher") },
        onOpenAttachment = { url, name ->
            MediaAndPdfUtils.openAttachmentOrUrl(
                context = context,
                attachmentUrl = url,
                attachmentName = name.ifBlank { "leave_attachment" }
            ).onFailure { err ->
                onShowMessage(err.localizedMessage ?: "Unable to open uploaded leave attachment")
            }
        }
    )
}

@Composable
internal fun TeacherLeavesBody(
    leaves: List<LeaveApplication>,
    canApprove: Boolean,
    onApprove: (LeaveApplication) -> Unit,
    onReject: (LeaveApplication) -> Unit,
    onOpenAttachment: (url: String, name: String) -> Unit
) {
    var previewLeave by remember { mutableStateOf<LeaveApplication?>(null) }
    var approvePreviewLeave by remember { mutableStateOf<LeaveApplication?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (leaves.isEmpty()) {
            item { EmptyStateCard("No Leave Requests", "Parent leave applications for your classes will appear here.") }
        } else {
            items(leaves, key = { it.id }) { leave ->
                val hasAttachmentMeta = leave.attachmentUrl.isNotBlank() || leave.attachmentName.isNotBlank()
                val isImage = MediaAndPdfUtils.isImageAttachment(leave.attachmentUrl, leave.attachmentName)
                val isPdf = MediaAndPdfUtils.isPdfAttachment(leave.attachmentUrl, leave.attachmentName)

                SchoolSectionCard(modifier = Modifier.testTag("teacher_leave_card_${leave.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${leave.studentName} (${leave.className})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        StatusPill(leave.status.uppercase(), leave.status)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("${leave.fromDate} → ${leave.toDate}", style = MaterialTheme.typography.labelSmall, color = SoftOrange)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(leave.reason, style = MaterialTheme.typography.bodyMedium)

                    if (hasAttachmentMeta) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RoyalBlue.copy(alpha = 0.08f)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.AttachFile,
                                        contentDescription = null,
                                        tint = RoyalBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = leave.attachmentName.ifBlank { "Uploaded Leave Document" },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = RoyalBlue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("teacher_leave_attachment_name_${leave.id}")
                                    )
                                }
                                if (leave.attachmentUrl.startsWith("data:image", ignoreCase = true)) {
                                    EncodedOrRemoteImage(
                                        imageData = leave.attachmentUrl,
                                        contentDescription = "Leave attachment photo for ${leave.studentName}",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 180.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { previewLeave = leave }
                                            .testTag("teacher_leave_image_preview_${leave.id}")
                                    )
                                }
                                if (leave.attachmentUrl.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = { previewLeave = leave },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("teacher_leave_preview_attachment_${leave.id}")
                                        ) {
                                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isImage) "Preview Photo" else "Preview PDF",
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onOpenAttachment(
                                                    leave.attachmentUrl,
                                                    leave.attachmentName.ifBlank { "${leave.studentName}_leave" }
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("teacher_leave_open_attachment_${leave.id}")
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isImage) "Open Photo" else "Open PDF / Document",
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "Attachment filename saved without uploaded preview data.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (leave.status == "pending" && canApprove) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (hasAttachmentMeta) {
                                        approvePreviewLeave = leave
                                    } else {
                                        onApprove(leave)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("teacher_leave_approve_${leave.id}")
                            ) {
                                Text("Approve", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = { onReject(leave) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("teacher_leave_reject_${leave.id}")
                            ) {
                                Text("Reject", color = AbsentRed, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }

    previewLeave?.let { leave ->
        LeaveAttachmentPreviewDialog(
            leave = leave,
            onDismiss = { previewLeave = null },
            onOpenExternal = {
                onOpenAttachment(
                    leave.attachmentUrl,
                    leave.attachmentName.ifBlank { "${leave.studentName}_leave" }
                )
            }
        )
    }

    approvePreviewLeave?.let { leave ->
        ApproveLeaveWithPreviewDialog(
            leave = leave,
            onDismiss = { approvePreviewLeave = null },
            onConfirmApprove = {
                approvePreviewLeave = null
                onApprove(leave)
            },
            onOpenFullPreview = {
                previewLeave = leave
            },
            onOpenExternal = {
                onOpenAttachment(
                    leave.attachmentUrl,
                    leave.attachmentName.ifBlank { "${leave.studentName}_leave" }
                )
            }
        )
    }
}

@Composable
private fun ApproveLeaveWithPreviewDialog(
    leave: LeaveApplication,
    onDismiss: () -> Unit,
    onConfirmApprove: () -> Unit,
    onOpenFullPreview: () -> Unit,
    onOpenExternal: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("teacher_approve_leave_dialog"),
        title = {
            Text(
                text = "Preview & Approve Leave",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${leave.studentName} (${leave.className})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${leave.fromDate} → ${leave.toDate}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftOrange
                        )
                        if (leave.reason.isNotBlank()) {
                            Text(
                                text = leave.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                LeaveAttachmentPreviewBody(
                    attachmentUrl = leave.attachmentUrl,
                    attachmentName = leave.attachmentName.ifBlank { "Uploaded Leave Document" },
                    maxPreviewHeight = 230.dp,
                    onOpenExternal = onOpenExternal
                )
                if (leave.attachmentUrl.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenFullPreview,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("teacher_approve_full_preview_button")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Full Preview", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onOpenExternal,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("teacher_approve_open_external_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open File", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmApprove,
                modifier = Modifier.testTag("teacher_confirm_approve_leave_button")
            ) {
                Text("Confirm Approve")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("teacher_cancel_approve_leave_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun LeaveAttachmentPreviewDialog(
    leave: LeaveApplication,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("teacher_leave_preview_dialog"),
        title = {
            Column {
                Text(
                    text = leave.attachmentName.ifBlank { "Leave Attachment Preview" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${leave.studentName} • ${leave.fromDate} → ${leave.toDate}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LeaveAttachmentPreviewBody(
                    attachmentUrl = leave.attachmentUrl,
                    attachmentName = leave.attachmentName.ifBlank { "Uploaded Leave Document" },
                    maxPreviewHeight = 360.dp,
                    onOpenExternal = onOpenExternal
                )
            }
        },
        confirmButton = {
            if (leave.attachmentUrl.isNotBlank()) {
                Button(
                    onClick = onOpenExternal,
                    modifier = Modifier.testTag("teacher_leave_preview_open_external_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Externally")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("teacher_leave_preview_close_button")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun LeaveAttachmentPreviewBody(
    attachmentUrl: String,
    attachmentName: String,
    maxPreviewHeight: Dp,
    onOpenExternal: () -> Unit
) {
    val context = LocalContext.current
    val isImage = MediaAndPdfUtils.isImageAttachment(attachmentUrl, attachmentName)
    val isPdf = MediaAndPdfUtils.isPdfAttachment(attachmentUrl, attachmentName)

    var pdfBitmaps by remember(attachmentUrl) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var pdfLoading by remember(attachmentUrl) { mutableStateOf(false) }
    var pdfError by remember(attachmentUrl) { mutableStateOf<String?>(null) }

    LaunchedEffect(attachmentUrl, isPdf) {
        if (isPdf && attachmentUrl.startsWith("data:", ignoreCase = true)) {
            pdfLoading = true
            pdfError = null
            val rendered = withContext(Dispatchers.IO) {
                MediaAndPdfUtils.renderPdfDataUrlToBitmaps(context, attachmentUrl)
            }
            rendered.onSuccess { pages ->
                pdfBitmaps = pages
            }.onFailure { err ->
                pdfBitmaps = emptyList()
                pdfError = err.localizedMessage ?: "Unable to render PDF preview"
            }
            pdfLoading = false
        } else {
            pdfLoading = false
            pdfBitmaps = emptyList()
            pdfError = null
        }
    }

    when {
        attachmentUrl.isBlank() -> {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = attachmentName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Only the attachment filename was recorded; no uploaded photo or PDF payload is available.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        isImage -> {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("teacher_leave_modal_photo_preview")
            ) {
                EncodedOrRemoteImage(
                    imageData = attachmentUrl,
                    contentDescription = "Preview of $attachmentName",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = maxPreviewHeight)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
        }
        isPdf -> {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = RoyalBlue.copy(alpha = 0.06f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("teacher_leave_modal_pdf_preview")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = RoyalBlue)
                        Text(
                            text = attachmentName,
                            style = MaterialTheme.typography.titleSmall,
                            color = RoyalBlue,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    when {
                        pdfLoading -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Rendering PDF preview…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        pdfBitmaps.isNotEmpty() -> {
                            pdfBitmaps.forEachIndexed { index, pageBitmap ->
                                if (index > 0) HorizontalDivider()
                                Text(
                                    text = "Page ${index + 1} of ${pdfBitmaps.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Image(
                                    bitmap = pageBitmap.asImageBitmap(),
                                    contentDescription = "$attachmentName page ${index + 1}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = maxPreviewHeight)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = pdfError
                                    ?: "PDF document ready ($attachmentName). Tap Open File / Open Externally to inspect in your PDF viewer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = onOpenExternal) {
                                Text("Open PDF Viewer")
                            }
                        }
                    }
                }
            }
        }
        else -> {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = RoyalBlue.copy(alpha = 0.06f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = attachmentName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = RoyalBlue
                    )
                    Text(
                        text = "Tap Open Externally to view this document.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
