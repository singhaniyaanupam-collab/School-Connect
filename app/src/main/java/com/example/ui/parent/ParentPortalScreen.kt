package com.example.ui.parent

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.repository.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EncodedOrRemoteImage
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.SchoolSectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftOrange
import com.example.ui.viewmodel.SchoolAppState
import com.example.ui.viewmodel.SchoolViewModel
import com.example.util.AppNotificationHelper
import com.example.util.MediaAndPdfUtils

private enum class ParentBottomTab(val label: String) {
    HOME("Home"),
    ACADEMICS("Academics"),
    FEES("Fees"),
    NOTICES("Notices"),
    PROFILE("Profile")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentPortalScreen(
    userProfile: UserProfile,
    dataState: UiState<SchoolAppState>,
    selectedStudentId: String?,
    feedbackMessage: String?,
    isAdminPreview: Boolean,
    vm: SchoolViewModel,
    onExitAdminPreview: () -> Unit,
    onSignOut: () -> Unit
) {
    var activeTab by remember { mutableStateOf(ParentBottomTab.HOME) }
    var activeSubModule by remember { mutableStateOf<ParentModuleRoute?>(null) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showLinkChildDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    var askedNotifPermission by rememberSaveable { mutableStateOf(false) }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled gracefully; in-app bell remains active either way */ }

    LaunchedEffect(isAdminPreview) {
        if (!isAdminPreview && !askedNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askedNotifPermission = true
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            snackbarHostState.showSnackbar(feedbackMessage)
            vm.clearFeedback()
        }
    }

    if (activeSubModule != null) {
        BackHandler { activeSubModule = null }
    }

    val appState = (dataState as? UiState.Success)?.data
    val selectedStudent = appState?.students?.firstOrNull { it.id == selectedStudentId }
        ?: appState?.students?.firstOrNull()
    val resolvedParentName = resolveParentDisplayName(
        selectedStudent = selectedStudent,
        students = appState?.students.orEmpty(),
        userProfile = userProfile
    )
    val schoolDisplayName = appState?.settings?.schoolName?.trim()?.ifBlank { "ST. John's School" }
        ?: "ST. John's School"
    val visibleNotifications = remember(
        appState?.notifications,
        appState?.students,
        userProfile.userId,
        userProfile.email
    ) {
        AppNotificationHelper.filterNotificationsForParent(
            notifications = appState?.notifications.orEmpty(),
            parentUid = userProfile.userId,
            parentEmail = userProfile.email,
            students = appState?.students.orEmpty()
        )
    }
    val readIds = appState?.readNotificationIds.orEmpty()
    val unreadCount = visibleNotifications.count { it.id !in readIds }

    LaunchedEffect(visibleNotifications, readIds, isAdminPreview) {
        if (!isAdminPreview && visibleNotifications.isNotEmpty()) {
            AppNotificationHelper.dispatchUnreadDeviceNotifications(
                context = context,
                uid = userProfile.userId,
                notifications = visibleNotifications,
                readIds = readIds
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                navigationIcon = {
                    if (activeSubModule != null) {
                        IconButton(onClick = { activeSubModule = null }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    } else {
                        EncodedOrRemoteImage(
                            imageData = appState?.settings?.logoData.orEmpty(),
                            contentDescription = "School logo",
                            fallbackDrawableRes = R.drawable.img_school_crest,
                            modifier = Modifier
                                .padding(start = 12.dp)
                                .size(40.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, SoftOrange.copy(alpha = 0.7f), CircleShape)
                                .testTag("parent_header_school_logo")
                        )
                    }
                },
                title = {
                    if (activeSubModule != null) {
                        Text(activeSubModule!!.label, style = MaterialTheme.typography.titleLarge)
                    } else {
                        ParentDashboardHeaderTitle(
                            schoolName = schoolDisplayName,
                            parentName = resolvedParentName
                        )
                    }
                },
                actions = {
                    if (isAdminPreview) {
                        TextButton(onClick = onExitAdminPreview) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Return to Admin", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Admin")
                        }
                    }
                    IconButton(
                        onClick = { showNotificationsDialog = true },
                        modifier = Modifier.testTag("notifications_bell_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge(containerColor = SoftOrange) { Text("$unreadCount") }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                        }
                    }
                    IconButton(onClick = { activeSubModule = null; activeTab = ParentBottomTab.PROFILE }) {
                        Surface(shape = CircleShape, color = RoyalBlue, modifier = Modifier.size(32.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    resolvedParentName.take(1).uppercase(),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (activeSubModule == null) {
                NavigationBar {
                    ParentBottomTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        val icon = when (tab) {
                            ParentBottomTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
                            ParentBottomTab.ACADEMICS -> if (selected) Icons.Rounded.School else Icons.Outlined.School
                            ParentBottomTab.FEES -> if (selected) Icons.Rounded.Payments else Icons.Outlined.Payments
                            ParentBottomTab.NOTICES -> if (selected) Icons.Rounded.Campaign else Icons.Outlined.Campaign
                            ParentBottomTab.PROFILE -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { activeTab = tab },
                            icon = { Icon(icon, contentDescription = tab.label) },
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
                            modifier = Modifier.testTag("parent_nav_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Child Switcher Bar when multiple children or linking needed
            if (appState != null && activeSubModule == null && activeTab != ParentBottomTab.PROFILE) {
                if (appState.students.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        appState.students.forEach { child ->
                            FilterChip(
                                selected = selectedStudent?.id == child.id,
                                onClick = { vm.selectStudent(child.id) },
                                label = { Text("${child.fullName} (${child.className}-${child.section})") }
                            )
                        }
                    }
                }
            }

            when (dataState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.padding(16.dp)) { LoadingSkeletonList(4) }
                }
                is UiState.Error -> {
                    Box(modifier = Modifier.padding(16.dp)) {
                        ErrorBanner(message = dataState.message, onRetry = { vm.loadSessionAndStreams() })
                    }
                }
                is UiState.Success -> {
                    val st = dataState.data
                    val sub = activeSubModule
                    if (sub != null) {
                        when (sub) {
                            ParentModuleRoute.ATTENDANCE -> ParentAttendanceScreen(st, selectedStudent)
                            ParentModuleRoute.NOTICES -> ParentNoticesScreen(st, selectedStudent)
                            ParentModuleRoute.FEES -> ParentFeesScreen(st, selectedStudent, vm)
                            ParentModuleRoute.ONLINE_CLASSES -> ParentOnlineClassesScreen(st, selectedStudent, materialsOnly = false)
                            ParentModuleRoute.STUDY_MATERIALS -> ParentOnlineClassesScreen(st, selectedStudent, materialsOnly = true)
                            ParentModuleRoute.HOMEWORK -> ParentHomeworkScreen(st, selectedStudent, vm)
                            ParentModuleRoute.TESTS_RESULTS -> ParentTestsResultsScreen(st, selectedStudent)
                            ParentModuleRoute.TIMETABLE -> ParentTimetableAndLeaveScreen(st, selectedStudent, vm, showLeaveScreen = false)
                            ParentModuleRoute.LEAVE -> ParentTimetableAndLeaveScreen(st, selectedStudent, vm, showLeaveScreen = true)
                            ParentModuleRoute.TRANSPORT -> ParentLiveBusScreen(st, selectedStudent, vm)
                            ParentModuleRoute.EVENTS -> ParentEventsAndContactScreen(st, showContactOnly = false)
                            ParentModuleRoute.CONTACT -> ParentEventsAndContactScreen(st, showContactOnly = true)
                        }
                    } else {
                        when (activeTab) {
                            ParentBottomTab.HOME -> ParentHomeTab(
                                state = st,
                                selectedStudent = selectedStudent,
                                onOpenModule = { activeSubModule = it },
                                onRequestLinkChild = { showLinkChildDialog = true }
                            )
                            ParentBottomTab.ACADEMICS -> ParentAcademicsHubTab(
                                onOpenModule = { activeSubModule = it }
                            )
                            ParentBottomTab.FEES -> ParentFeesScreen(st, selectedStudent, vm)
                            ParentBottomTab.NOTICES -> ParentNoticesScreen(st, selectedStudent)
                            ParentBottomTab.PROFILE -> ParentProfileTab(
                                userProfile = userProfile,
                                resolvedParentName = resolvedParentName,
                                selectedStudent = selectedStudent,
                                state = st,
                                onRequestLinkChild = { showLinkChildDialog = true },
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNotificationsDialog && appState != null) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text("Notifications") },
            text = {
                if (visibleNotifications.isEmpty()) {
                    Text("No notifications yet.")
                } else {
                    LazyColumn(
                        modifier = Modifier.height(320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(visibleNotifications, key = { it.id }) { notif ->
                            val isRead = notif.id in readIds
                            SchoolSectionCard(
                                containerColor = if (isRead) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier.clickable { vm.markNotificationRead(notif.id) }
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(notif.title, style = MaterialTheme.typography.titleSmall)
                                    if (!isRead) StatusPill("NEW", "late")
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(notif.body, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationsDialog = false }) { Text("Close") }
            }
        )
    }

    if (showLinkChildDialog) {
        var phoneInput by remember { mutableStateOf(userProfile.phoneNumber) }
        var admissionInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showLinkChildDialog = false },
            title = { Text("Link Child Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter the mobile number registered with the school office and your child's admission number.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Registered Mobile Number") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = admissionInput,
                        onValueChange = { admissionInput = it },
                        label = { Text("Admission Number") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (phoneInput.isNotBlank() && admissionInput.isNotBlank()) {
                        vm.submitParentLinkRequest(resolvedParentName, phoneInput, admissionInput)
                        showLinkChildDialog = false
                    }
                }) { Text("Request Link") }
            },
            dismissButton = {
                TextButton(onClick = { showLinkChildDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ParentAcademicsHubTab(onOpenModule: (ParentModuleRoute) -> Unit) {
    val modules = listOf(
        ParentModuleRoute.ATTENDANCE to "Daily attendance, monthly calendar & percentage",
        ParentModuleRoute.HOMEWORK to "Pending & completed assignments with attachments",
        ParentModuleRoute.ONLINE_CLASSES to "Join live sessions & watch recorded lectures",
        ParentModuleRoute.TESTS_RESULTS to "Exam timetable, subject marks & PDF report cards",
        ParentModuleRoute.TIMETABLE to "Weekly period timings & subject teachers",
        ParentModuleRoute.STUDY_MATERIALS to "Notes, PDFs & classroom downloads",
        ParentModuleRoute.LEAVE to "Submit leave requests & track approvals",
        ParentModuleRoute.TRANSPORT to "Bus number, stops, driver contact & GPS status",
        ParentModuleRoute.EVENTS to "Upcoming school events & holiday calendar"
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(modules) { (route, desc) ->
            SchoolSectionCard(modifier = Modifier.clickable { onOpenModule(route) }) {
                Text(route.label, style = MaterialTheme.typography.titleMedium, color = RoyalBlue)
                Spacer(modifier = Modifier.height(2.dp))
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

internal fun resolveParentDisplayName(
    selectedStudent: Student?,
    students: List<Student>,
    userProfile: UserProfile
): String {
    val fromSelected = selectedStudent?.parentName?.trim()
        ?.takeIf { it.isNotBlank() && !it.equals("Parent", ignoreCase = true) }
    if (fromSelected != null) return fromSelected

    val fromAnyStudent = students.firstOrNull {
        it.parentName.isNotBlank() && !it.parentName.equals("Parent", ignoreCase = true)
    }?.parentName?.trim()
    if (fromAnyStudent != null) return fromAnyStudent

    val fromProfile = userProfile.displayName.trim()
        .takeIf { it.isNotBlank() && !it.contains("@") }
    if (fromProfile != null) return fromProfile

    return "Parent"
}

@Composable
internal fun ParentDashboardHeaderTitle(
    schoolName: String,
    parentName: String
) {
    Column {
        Text(
            text = schoolName.ifBlank { "ST. John's School" },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = RoyalBlue,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("parent_header_school_name")
        )
        Text(
            text = "${MediaAndPdfUtils.greetingForTimeOfDay()}, $parentName",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("parent_header_greeting")
        )
    }
}

@Composable
internal fun ParentProfileTab(
    userProfile: UserProfile,
    resolvedParentName: String,
    selectedStudent: Student?,
    state: SchoolAppState,
    onRequestLinkChild: () -> Unit,
    onSignOut: () -> Unit
) {
    val resolvedParentPhone = selectedStudent?.parentPhone?.trim()?.takeIf { it.isNotBlank() }
        ?: state.students.firstOrNull { it.parentPhone.isNotBlank() }?.parentPhone?.trim()
        ?: userProfile.phoneNumber.trim().ifBlank { "Not registered" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SchoolSectionCard(modifier = Modifier.testTag("parent_profile_readonly_card")) {
                Text(resolvedParentName, style = MaterialTheme.typography.titleLarge)
                Text(userProfile.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                StatusPill("Role: ${userProfile.role.uppercase()}", "published")
                Spacer(modifier = Modifier.height(12.dp))
                Text("Parent Name", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(resolvedParentName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Registered Mobile Number", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(resolvedParentPhone, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Parent name and mobile number are managed by the school office.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SchoolSectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Linked Students (${state.students.size})", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = onRequestLinkChild) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Link Child")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (state.students.isEmpty()) {
                    Text("No students linked yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.students.forEach { stu ->
                            Column(modifier = Modifier.fillMaxWidth().testTag("linked_student_details_${stu.id}")) {
                                Text("• ${stu.fullName} (${stu.admissionNumber}) — ${stu.className}-${stu.section}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "  Admission Date: ${stu.admissionDate.ifBlank { "Not set" }} • Aadhar No.: ${stu.aadharNumber.ifBlank { "Not set" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (state.linkRequests.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Link Requests", style = MaterialTheme.typography.labelLarge)
                    state.linkRequests.forEach { req ->
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Adm ${req.admissionNumber} (${req.parentPhone})", style = MaterialTheme.typography.bodySmall)
                            StatusPill(req.status.uppercase(), req.status)
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }
}
