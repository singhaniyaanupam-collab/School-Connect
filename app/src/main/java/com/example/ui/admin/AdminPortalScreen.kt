package com.example.ui.admin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Class
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ParentLinkRequest
import com.example.data.model.SchoolClass
import com.example.data.model.Student
import com.example.data.model.Teacher
import com.example.data.model.Timetable
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.SchoolSectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.StudentAvatar
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.AbsentRedBg
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftOrange
import com.example.ui.viewmodel.SchoolAppState
import com.example.ui.viewmodel.SchoolViewModel
import com.example.util.MediaAndPdfUtils

private enum class AdminTab(val label: String, val icon: ImageVector) {
    OVERVIEW("Overview", Icons.Rounded.Dashboard),
    ACADEMICS("Academics", Icons.Rounded.School),
    FINANCE("Finance", Icons.Rounded.AccountBalanceWallet),
    OPERATIONS("Operations", Icons.Rounded.SettingsApplications)
}

private enum class AdminAcademicSection(val label: String) {
    STUDENTS("Students"),
    TEACHERS("Teachers"),
    ACCOUNTANTS("Accountants"),
    CLASSES("Classes"),
    TIMETABLE("Timetable")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPortalScreen(
    userProfile: UserProfile,
    dataState: UiState<SchoolAppState>,
    feedbackMessage: String?,
    vm: SchoolViewModel,
    onSignOut: () -> Unit
) {
    var activeTab by remember { mutableStateOf(AdminTab.OVERVIEW) }
    var showPreviewMenu by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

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
                    title = {
                        Column {
                            Text("Super Admin Dashboard", style = MaterialTheme.typography.titleLarge)
                            Text(userProfile.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    actions = {
                        Box {
                            TextButton(
                                onClick = { showPreviewMenu = true },
                                modifier = Modifier.testTag("admin_preview_role_button")
                            ) {
                                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Switch View", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Preview")
                            }
                            DropdownMenu(
                                expanded = showPreviewMenu,
                                onDismissRequest = { showPreviewMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Teacher Portal View") },
                                    onClick = {
                                        showPreviewMenu = false
                                        vm.setAdminPreviewRole(UserRole.TEACHER)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Accounts Dashboard View") },
                                    onClick = {
                                        showPreviewMenu = false
                                        vm.setAdminPreviewRole(UserRole.ACCOUNTANT)
                                    },
                                    modifier = Modifier.testTag("admin_preview_accounts")
                                )
                                DropdownMenuItem(
                                    text = { Text("Parent App View") },
                                    onClick = {
                                        showPreviewMenu = false
                                        vm.setAdminPreviewRole(UserRole.PARENT)
                                    }
                                )
                            }
                        }
                        IconButton(onClick = onSignOut, modifier = Modifier.testTag("admin_sign_out_button")) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign Out")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AdminTab.entries.forEach { tab ->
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
                                modifier = Modifier.testTag("admin_nav_${tab.name.lowercase()}")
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
                        AdminTab.entries.forEach { tab ->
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
                            when (activeTab) {
                                AdminTab.OVERVIEW -> AdminOverviewContent(state, vm) { activeTab = it }
                                AdminTab.ACADEMICS -> AdminAcademicsContent(state, vm)
                                AdminTab.FINANCE -> AdminFinanceContent(state, vm)
                                AdminTab.OPERATIONS -> AdminOperationsContent(state, vm)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminOverviewContent(
    state: SchoolAppState,
    vm: SchoolViewModel,
    onJumpTab: (AdminTab) -> Unit
) {
    val today = MediaAndPdfUtils.todayDateString()
    val todayAtt = state.attendance.filter { it.date == today }
    val presentPct = if (todayAtt.isEmpty()) "--" else "${(todayAtt.count { it.status == "present" || it.status == "late" } * 100 / todayAtt.size)}%"
    val collected = state.feeInvoices.sumOf { it.paidAmount }
    val pending = state.feeInvoices.sumOf { it.pendingAmount }
    val pendingLinkReqs = state.linkRequests.filter { it.status == "pending" }
    var manualApproveReq by remember { mutableStateOf<ParentLinkRequest?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.settings.address.isBlank() || state.classes.isEmpty()) {
            item {
                SchoolSectionCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
                    Text("Complete School Setup", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Configure school contact details, academic sessions, classes, teachers, and students to activate all portals.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onJumpTab(AdminTab.ACADEMICS) }) { Text("Setup Classes & Staff") }
                        OutlinedButton(onClick = { onJumpTab(AdminTab.OPERATIONS) }) { Text("School Settings") }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiMetricCard("Students", "${state.students.size}", "${state.students.count { it.active }} active", Icons.Rounded.Group, RoyalBlue, Modifier.weight(1f))
                KpiMetricCard("Teachers", "${state.teachers.size}", "${state.classes.size} classes", Icons.Rounded.School, SoftOrange, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiMetricCard("Today Att.", presentPct, "${todayAtt.size} marked", Icons.Rounded.FactCheck, PresentGreen, Modifier.weight(1f))
                KpiMetricCard("Collected", MediaAndPdfUtils.formatCurrency(collected), "Pending ${MediaAndPdfUtils.formatCurrency(pending)}", Icons.Rounded.Payments, RoyalBlue, Modifier.weight(1f))
            }
        }

        if (pendingLinkReqs.isNotEmpty()) {
            item { Text("Parent Link Requests (${pendingLinkReqs.size})", style = MaterialTheme.typography.titleLarge) }
            items(pendingLinkReqs, key = { it.id }) { req ->
                val exactMatch = state.students.firstOrNull {
                    it.admissionNumber.equals(req.admissionNumber, ignoreCase = true)
                }
                ParentLinkRequestCard(
                    req = req,
                    exactMatch = exactMatch,
                    onApproveExact = { stu -> vm.approveLinkRequest(req, stu) },
                    onManualSelect = { manualApproveReq = req },
                    onDecline = { vm.rejectLinkRequest(req) }
                )
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = RoyalBlue)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Immutable Audit Log (${state.auditLogs.size})", style = MaterialTheme.typography.titleLarge)
            }
        }
        if (state.auditLogs.isEmpty()) {
            item { EmptyStateCard("No Audit Events Yet", "Administrative, attendance, fee, and result actions are logged automatically.") }
        } else {
            items(state.auditLogs.take(25), key = { it.id }) { log ->
                SchoolSectionCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(log.action, style = MaterialTheme.typography.labelLarge, color = RoyalBlue)
                        Text(log.actorRole.uppercase(), style = MaterialTheme.typography.labelSmall, color = SoftOrange)
                    }
                    Text(log.summary, style = MaterialTheme.typography.bodyMedium)
                    Text("By ${log.actorEmail}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    val linkTarget = manualApproveReq
    if (linkTarget != null) {
        var selectedStu by remember { mutableStateOf(state.students.firstOrNull()) }
        AlertDialog(
            onDismissRequest = { manualApproveReq = null },
            title = { Text("Link Parent to Student") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Parent: ${linkTarget.parentName} (Requested Adm: ${linkTarget.admissionNumber})")
                    if (state.students.isEmpty()) {
                        Text("No students available. Add the student first.")
                    } else {
                        state.students.forEach { stu ->
                            FilterChip(
                                selected = selectedStu?.id == stu.id,
                                onClick = { selectedStu = stu },
                                label = { Text("${stu.fullName} (${stu.admissionNumber})") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedStu != null,
                    onClick = {
                        selectedStu?.let { vm.approveLinkRequest(linkTarget, it) }
                        manualApproveReq = null
                    }
                ) { Text("Link Student") }
            },
            dismissButton = { TextButton(onClick = { manualApproveReq = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminAcademicsContent(state: SchoolAppState, vm: SchoolViewModel) {
    var section by remember { mutableStateOf(AdminAcademicSection.STUDENTS) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdminAcademicSection.entries.forEach { s ->
                FilterChip(
                    selected = section == s,
                    onClick = { section = s },
                    label = { Text(s.label) },
                    modifier = Modifier.testTag("admin_acad_${s.name.lowercase()}")
                )
            }
        }
        when (section) {
            AdminAcademicSection.STUDENTS -> AdminStudentsSection(state, vm)
            AdminAcademicSection.TEACHERS -> AdminTeachersSection(state, vm)
            AdminAcademicSection.ACCOUNTANTS -> AdminAccountantsSection(state, vm)
            AdminAcademicSection.CLASSES -> AdminClassesSection(state, vm)
            AdminAcademicSection.TIMETABLE -> AdminTimetableSection(state, vm)
        }
    }
}

@Composable
private fun AdminTeachersSection(state: SchoolAppState, vm: SchoolViewModel) {
    val context = LocalContext.current
    var editingTeacher by remember { mutableStateOf<Teacher?>(null) }
    var teacherToDelete by remember { mutableStateOf<Teacher?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = { editingTeacher = null; showDialog = true },
                modifier = Modifier.fillMaxWidth().testTag("admin_add_teacher_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Teacher & Assign Permissions")
            }
        }
        if (state.teachers.isEmpty()) {
            item { EmptyStateCard("No Teachers Added", "Add teacher Google emails here to grant role-verified Teacher Portal access.") }
        } else {
            items(state.teachers, key = { it.id }) { t ->
                val classNames = state.classes
                    .filter { it.id in t.assignedClassIds }
                    .joinToString(", ") { it.displayName }
                    .ifBlank { "No classes assigned" }
                SchoolSectionCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        StudentAvatar(photoData = t.photoData, name = t.name, size = 48.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t.name, style = MaterialTheme.typography.titleMedium)
                            Text("${t.email} • ${t.phone}", style = MaterialTheme.typography.bodySmall)
                            Text("Classes: $classNames", style = MaterialTheme.typography.bodySmall, color = SoftOrange)
                            Text("Subjects: ${t.assignedSubjects.joinToString(", ").ifBlank { "General" }}", style = MaterialTheme.typography.bodySmall, color = RoyalBlue)
                        }
                        IconButton(onClick = { editingTeacher = t; showDialog = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit teacher")
                        }
                        IconButton(
                            onClick = { teacherToDelete = t },
                            modifier = Modifier.testTag("delete_teacher_${t.id}")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete teacher", tint = AbsentRed)
                        }
                    }
                }
            }
        }
    }

    teacherToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { teacherToDelete = null },
            title = { Text("Delete Teacher?") },
            text = {
                Text("Are you sure you want to remove ${target.name} (${target.email})? This will also revoke their Teacher Portal access.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteTeacher(target)
                        teacherToDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_teacher")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { teacherToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showDialog) {
        val base = editingTeacher
        var name by remember { mutableStateOf(base?.name ?: "") }
        var email by remember { mutableStateOf(base?.email ?: "") }
        var phone by remember { mutableStateOf(base?.phone ?: "") }
        var qual by remember { mutableStateOf(base?.qualification ?: "M.Sc, B.Ed") }
        var subjectsText by remember { mutableStateOf(base?.assignedSubjects?.joinToString(", ") ?: "Mathematics, Science") }
        var photoData by remember { mutableStateOf(base?.photoData ?: "") }
        var selectedClassIds by remember { mutableStateOf(base?.assignedClassIds?.toSet() ?: emptySet()) }
        var canNotice by remember { mutableStateOf(base?.canPublishNotices ?: true) }
        var canExam by remember { mutableStateOf(base?.canManageExams ?: true) }
        var canLeave by remember { mutableStateOf(base?.canApproveLeaves ?: true) }
        var active by remember { mutableStateOf(base?.active ?: true) }

        val pickTeacherPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                MediaAndPdfUtils.encodeImageUriToDataUrl(context, uri, 512).onSuccess { photoData = it }
            }
        }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (base == null) "Add Teacher" else "Edit Teacher") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StudentAvatar(photoData = photoData, name = name.ifBlank { "Teacher" }, size = 52.dp)
                        OutlinedButton(
                            onClick = {
                                pickTeacherPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (photoData.isBlank()) "Select Teacher Photo" else "Photo Ready ✓")
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Teacher Full Name") }, singleLine = true)
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Google Email (Role Invite)") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, singleLine = true)
                    OutlinedTextField(value = qual, onValueChange = { qual = it }, label = { Text("Qualification") }, singleLine = true)
                    OutlinedTextField(value = subjectsText, onValueChange = { subjectsText = it }, label = { Text("Subjects (comma separated)") }, singleLine = true)
                    if (state.classes.isNotEmpty()) {
                        Text("Assigned Classes:", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.classes.forEach { cls ->
                                val selected = cls.id in selectedClassIds
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        selectedClassIds = if (selected) selectedClassIds - cls.id else selectedClassIds + cls.id
                                    },
                                    label = { Text(cls.displayName) }
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Can Publish Notices", modifier = Modifier.weight(1f))
                        Switch(checked = canNotice, onCheckedChange = { canNotice = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Can Manage Exam Marks", modifier = Modifier.weight(1f))
                        Switch(checked = canExam, onCheckedChange = { canExam = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Can Approve Leaves", modifier = Modifier.weight(1f))
                        Switch(checked = canLeave, onCheckedChange = { canLeave = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Active Staff Account", modifier = Modifier.weight(1f))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.saveTeacher(
                        Teacher(
                            id = base?.id ?: "",
                            userId = base?.userId ?: "",
                            email = email,
                            name = name,
                            phone = phone,
                            qualification = qual,
                            assignedClassIds = selectedClassIds.toList(),
                            assignedSubjects = subjectsText.split(",").map { it.trim() }.filter { it.isNotBlank() },
                            canPublishNotices = canNotice,
                            canManageExams = canExam,
                            canApproveLeaves = canLeave,
                            active = active,
                            photoData = photoData
                        )
                    )
                    showDialog = false
                }) { Text("Save Teacher") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminClassesSection(state: SchoolAppState, vm: SchoolViewModel) {
    var editingClass by remember { mutableStateOf<SchoolClass?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = { editingClass = null; showDialog = true },
                modifier = Modifier.fillMaxWidth().testTag("admin_add_class_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Class / Section")
            }
        }
        if (state.classes.isEmpty()) {
            item { EmptyStateCard("No Classes Configured", "Create classes and sections (e.g. Grade 6 - A) with subjects and assigned teachers.") }
        } else {
            items(state.classes, key = { it.id }) { cls ->
                SchoolSectionCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cls.displayName, style = MaterialTheme.typography.titleMedium)
                            Text("Class Teacher: ${cls.classTeacherName.ifBlank { "Unassigned" }} • Room ${cls.roomNumber}", style = MaterialTheme.typography.bodySmall)
                            Text("Subjects: ${cls.subjects.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = RoyalBlue)
                        }
                        IconButton(onClick = { editingClass = cls; showDialog = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit class")
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        val base = editingClass
        var name by remember { mutableStateOf(base?.name ?: "Grade 6") }
        var section by remember { mutableStateOf(base?.section ?: "A") }
        var room by remember { mutableStateOf(base?.roomNumber ?: "101") }
        var classTeacherName by remember { mutableStateOf(base?.classTeacherName ?: state.teachers.firstOrNull()?.name ?: "") }
        var teacherEmailsText by remember { mutableStateOf(base?.teacherEmails?.joinToString(", ") ?: state.teachers.firstOrNull()?.email ?: "") }
        var subjectsText by remember { mutableStateOf(base?.subjects?.joinToString(", ") ?: "Mathematics, Science, English, Social Studies") }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (base == null) "Create Class" else "Edit Class") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Class Name (e.g. Grade 6)") }, singleLine = true)
                    OutlinedTextField(value = section, onValueChange = { section = it }, label = { Text("Section (e.g. A)") }, singleLine = true)
                    OutlinedTextField(value = room, onValueChange = { room = it }, label = { Text("Room Number") }, singleLine = true)
                    OutlinedTextField(value = classTeacherName, onValueChange = { classTeacherName = it }, label = { Text("Class Teacher Name") }, singleLine = true)
                    OutlinedTextField(value = teacherEmailsText, onValueChange = { teacherEmailsText = it }, label = { Text("Teacher Emails (comma separated)") }, singleLine = true)
                    OutlinedTextField(value = subjectsText, onValueChange = { subjectsText = it }, label = { Text("Subjects (comma separated)") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.saveClass(
                        SchoolClass(
                            id = base?.id ?: "",
                            name = name,
                            section = section,
                            classTeacherName = classTeacherName,
                            teacherEmails = teacherEmailsText.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() },
                            subjects = subjectsText.split(",").map { it.trim() }.filter { it.isNotBlank() },
                            academicSession = state.settings.currentSession,
                            roomNumber = room
                        )
                    )
                    showDialog = false
                }) { Text("Save Class") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminTimetableSection(state: SchoolAppState, vm: SchoolViewModel) {
    var selectedClass by remember(state.classes) { mutableStateOf(state.classes.firstOrNull()) }
    var selectedDay by remember { mutableStateOf("Monday") }
    val existing = state.timetables.firstOrNull { it.classId == selectedClass?.id && it.dayOfWeek == selectedDay }
    var periodsText by remember(existing, selectedClass, selectedDay) {
        mutableStateOf(
            existing?.periods?.joinToString("\n")
                ?: "09:00-09:45 | Mathematics | Room 101\n09:45-10:30 | Science | Room 101\n10:45-11:30 | English | Room 101"
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SchoolSectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Class, contentDescription = null, tint = RoyalBlue)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Class Weekly Timetable Editor", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (state.classes.isEmpty()) {
                    Text("Create a class first to manage its timetable.")
                } else {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.classes.forEach { cls ->
                            FilterChip(selected = selectedClass?.id == cls.id, onClick = { selectedClass = cls }, label = { Text(cls.displayName) })
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday").forEach { d ->
                            FilterChip(selected = selectedDay == d, onClick = { selectedDay = d }, label = { Text(d.take(3)) })
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = periodsText,
                        onValueChange = { periodsText = it },
                        label = { Text("Periods (one per line)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 5
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            selectedClass?.let { cls ->
                                vm.saveTimetable(
                                    Timetable(
                                        id = existing?.id ?: "${cls.id}_$selectedDay",
                                        classId = cls.id,
                                        className = cls.displayName,
                                        dayOfWeek = selectedDay,
                                        periods = periodsText.lines().map { it.trim() }.filter { it.isNotBlank() }
                                    )
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("admin_save_timetable_button")
                    ) {
                        Text("Save $selectedDay Timetable")
                    }
                }
            }
        }
    }
}

@Composable
internal fun ParentLinkRequestCard(
    req: ParentLinkRequest,
    exactMatch: Student?,
    onApproveExact: (Student) -> Unit,
    onManualSelect: () -> Unit,
    onDecline: () -> Unit
) {
    SchoolSectionCard(modifier = Modifier.testTag("parent_link_card_${req.id}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Link, contentDescription = null, tint = SoftOrange)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("${req.parentName} (${req.parentPhone})", style = MaterialTheme.typography.titleSmall)
                Text("${req.parentEmail} • Admission #${req.admissionNumber}", style = MaterialTheme.typography.bodySmall)
            }
            StatusPill("PENDING", "pending")
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (exactMatch != null) {
                Button(
                    onClick = { onApproveExact(exactMatch) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("approve_link_${req.id}")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Approve & Link to ${exactMatch.fullName}")
                }
            } else {
                OutlinedButton(
                    onClick = onManualSelect,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("select_student_link_${req.id}")
                ) {
                    Text("Select Student to Link")
                }
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onDecline)
                    .testTag("decline_link_${req.id}"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = AbsentRedBg,
                    border = BorderStroke(1.dp, AbsentRed.copy(alpha = 0.45f)),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Decline parent link request",
                            tint = AbsentRed,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

