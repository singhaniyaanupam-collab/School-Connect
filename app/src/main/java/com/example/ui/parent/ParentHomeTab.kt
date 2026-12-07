package com.example.ui.parent

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GalleryItem
import com.example.data.model.Student
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EncodedOrRemoteImage
import com.example.ui.components.SchoolSectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.StudentAvatar
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.HolidayBlue
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueBright
import com.example.ui.theme.SoftOrange
import com.example.ui.viewmodel.SchoolAppState
import com.example.util.MediaAndPdfUtils
import kotlinx.coroutines.delay

enum class ParentModuleRoute(val label: String) {
    ATTENDANCE("Attendance"),
    NOTICES("Notices"),
    FEES("Fee Details"),
    ONLINE_CLASSES("Online Classes"),
    HOMEWORK("Homework"),
    TESTS_RESULTS("Tests & Results"),
    TIMETABLE("Timetable"),
    TRANSPORT("Transport"),
    STUDY_MATERIALS("Study Materials"),
    LEAVE("Leave Application"),
    EVENTS("Events"),
    CONTACT("Contact School")
}

private data class QuickActionSpec(
    val route: ParentModuleRoute,
    val icon: ImageVector,
    val tint: Color
)

@Composable
fun ParentHomeTab(
    state: SchoolAppState,
    selectedStudent: Student?,
    onOpenModule: (ParentModuleRoute) -> Unit,
    onRequestLinkChild: () -> Unit
) {
    val today = MediaAndPdfUtils.todayDateString()
    val childAttendanceToday = selectedStudent?.let { stu ->
        state.attendance.firstOrNull { it.studentId == stu.id && it.date == today }
    }
    val childPendingFees = if (selectedStudent != null) {
        state.feeInvoices.filter { it.studentId == selectedStudent.id }.sumOf { it.pendingAmount }
    } else {
        state.feeInvoices.sumOf { it.pendingAmount }
    }
    val upcomingExams = state.examinations.filter {
        (selectedStudent == null || it.classId == selectedStudent.classId || it.classId == "ALL") &&
            it.startDate >= today
    }
    val childNotices = state.notices.filter {
        selectedStudent == null || it.targetClassId == "ALL" || it.targetClassId == selectedStudent.classId
    }
    val upcomingOnline = state.onlineClasses.filter {
        (selectedStudent == null || it.classId == selectedStudent.classId || it.classId == "ALL") &&
            it.status != "completed"
    }

    val quickActions = listOf(
        QuickActionSpec(ParentModuleRoute.ATTENDANCE, Icons.Rounded.FactCheck, PresentGreen),
        QuickActionSpec(ParentModuleRoute.NOTICES, Icons.Rounded.Campaign, RoyalBlue),
        QuickActionSpec(ParentModuleRoute.FEES, Icons.Rounded.Payments, SoftOrange),
        QuickActionSpec(ParentModuleRoute.ONLINE_CLASSES, Icons.Rounded.VideoCall, HolidayBlue),
        QuickActionSpec(ParentModuleRoute.HOMEWORK, Icons.Rounded.Assignment, RoyalBlueBright),
        QuickActionSpec(ParentModuleRoute.TESTS_RESULTS, Icons.Rounded.Grade, SoftOrange),
        QuickActionSpec(ParentModuleRoute.TIMETABLE, Icons.Rounded.CalendarMonth, RoyalBlue),
        QuickActionSpec(ParentModuleRoute.TRANSPORT, Icons.Rounded.DirectionsBus, PresentGreen),
        QuickActionSpec(ParentModuleRoute.STUDY_MATERIALS, Icons.Rounded.FolderCopy, HolidayBlue),
        QuickActionSpec(ParentModuleRoute.LEAVE, Icons.Rounded.EventNote, AbsentRed),
        QuickActionSpec(ParentModuleRoute.EVENTS, Icons.Rounded.Event, RoyalBlueBright),
        QuickActionSpec(ParentModuleRoute.CONTACT, Icons.Rounded.PhoneInTalk, SoftOrange)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SchoolCampusCarousel(
                schoolName = state.settings.schoolName,
                welcomeMessage = state.settings.welcomeMessage,
                gallery = state.gallery
            )
        }

        item {
            if (selectedStudent != null) {
                StudentProfileHeroCard(student = selectedStudent)
            } else {
                EmptyStateCard(
                    title = "No Linked Student Found",
                    message = "Link your child's admission number and registered mobile number to view attendance, fees, and academics.",
                    icon = Icons.Rounded.Badge,
                    actionLabel = "Link Child Profile",
                    onAction = onRequestLinkChild
                )
            }
        }

        item {
            Text("Quick Actions", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                quickActions.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { spec ->
                            QuickActionTile(
                                spec = spec,
                                onClick = { onOpenModule(spec.route) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item {
            Text("Live Snapshot", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SchoolSectionCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenModule(ParentModuleRoute.ATTENDANCE) }
                ) {
                    Text("Today's Attendance", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    StatusPill(
                        label = (childAttendanceToday?.status ?: "Not Marked").replaceFirstChar { it.uppercase() },
                        status = childAttendanceToday?.status ?: "holiday"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(today, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                SchoolSectionCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenModule(ParentModuleRoute.FEES) }
                ) {
                    Text("Pending Fees", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = MediaAndPdfUtils.formatCurrency(childPendingFees),
                        style = MaterialTheme.typography.titleLarge,
                        color = if (childPendingFees > 0) SoftOrange else PresentGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Tap to view ledger", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        item {
            SchoolSectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Upcoming Examinations", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "View All",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { onOpenModule(ParentModuleRoute.TESTS_RESULTS) }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (upcomingExams.isEmpty()) {
                    Text(
                        "No upcoming examinations scheduled yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    upcomingExams.take(2).forEach { exam ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(exam.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(exam.startDate, style = MaterialTheme.typography.labelSmall, color = SoftOrange)
                        }
                    }
                }
            }
        }

        item {
            SchoolSectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Latest Notices", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "All (${childNotices.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { onOpenModule(ParentModuleRoute.NOTICES) }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (childNotices.isEmpty()) {
                    Text(
                        "No published notices at the moment.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    childNotices.take(3).forEach { notice ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Campaign,
                                contentDescription = null,
                                tint = if (notice.pinned) SoftOrange else RoyalBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(notice.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(notice.publishedDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        item {
            SchoolSectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Upcoming Online Classes", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Schedule",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { onOpenModule(ParentModuleRoute.ONLINE_CLASSES) }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (upcomingOnline.isEmpty()) {
                    Text(
                        "No upcoming live sessions scheduled.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    upcomingOnline.take(2).forEach { session ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${session.subject}: ${session.title}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${session.scheduledDate} • ${session.startTime}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(label = session.status.uppercase(), status = session.status)
                        }
                    }
                }
            }
        }

        item {
            SchoolSectionCard {
                Text("Recent Activity", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                val recentAlerts = state.notifications.take(3)
                if (recentAlerts.isEmpty()) {
                    Text(
                        "Activity updates from teachers and administration will appear here in real time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    recentAlerts.forEach { item ->
                        Row(
                            modifier = Modifier.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = PresentGreen, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(item.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

internal data class CampusSlide(
    val imageData: String,
    val title: String,
    val caption: String,
    val fallbackDrawableRes: Int
)

internal fun buildCampusCarouselSlides(
    schoolName: String,
    welcomeMessage: String,
    gallery: List<GalleryItem>
): List<CampusSlide> {
    val defaultSlides = listOf(
        CampusSlide("", schoolName.ifBlank { "ST. John's School" }, welcomeMessage, R.drawable.img_school_campus_1),
        CampusSlide("", "Smart Learning & STEM Labs", "Empowering curious minds with hands-on discovery.", R.drawable.img_school_campus_2),
        CampusSlide("", "Modern Science & Robotics Lab", "Exploring experiments, coding, and innovation every day.", R.drawable.img_school_campus_3),
        CampusSlide("", "Interactive Digital Classrooms", "Collaborative smart learning spaces for deeper clarity.", R.drawable.img_school_campus_4),
        CampusSlide("", "Sports Complex & Athletics", "Building teamwork, fitness, and sportsmanship on campus.", R.drawable.img_school_campus_5),
        CampusSlide("", "Auditorium & Creative Arts", "Celebrating culture, music, debate, and student talent.", R.drawable.img_school_campus_6)
    )
    if (gallery.isEmpty()) return defaultSlides

    val customSlides = gallery.mapIndexed { index, item ->
        CampusSlide(
            imageData = item.imageData,
            title = item.title,
            caption = item.caption,
            fallbackDrawableRes = defaultSlides[index % defaultSlides.size].fallbackDrawableRes
        )
    }
    return if (customSlides.size >= 6) {
        customSlides
    } else {
        customSlides + defaultSlides.drop(customSlides.size)
    }
}

@Composable
private fun SchoolCampusCarousel(
    schoolName: String,
    welcomeMessage: String,
    gallery: List<GalleryItem>
) {
    val slides = buildCampusCarouselSlides(
        schoolName = schoolName,
        welcomeMessage = welcomeMessage,
        gallery = gallery
    )

    val pagerState = rememberPagerState(pageCount = { slides.size })
    LaunchedEffect(pagerState.settledPage, slides.size) {
        if (slides.size > 1) {
            delay(3500L)
            val next = (pagerState.settledPage + 1) % slides.size
            pagerState.animateScrollToPage(
                page = next,
                animationSpec = tween(durationMillis = 600)
            )
        }
    }

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(MaterialTheme.shapes.large)
                .testTag("campus_carousel")
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val slide = slides[page]
                Box(modifier = Modifier.fillMaxSize()) {
                    EncodedOrRemoteImage(
                        imageData = slide.imageData,
                        contentDescription = slide.title,
                        fallbackDrawableRes = slide.fallbackDrawableRes,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color(0xCC0F172A))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                    ) {
                        Text(
                            text = slide.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (slide.caption.isNotBlank()) {
                            Text(
                                text = slide.caption,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (slides.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.4f))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    repeat(slides.size) { index ->
                        Box(
                            modifier = Modifier
                                .size(if (pagerState.currentPage == index) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (pagerState.currentPage == index) SoftOrange
                                    else Color.White.copy(alpha = 0.6f)
                                )
                        )
                    }
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "${pagerState.currentPage + 1}/${slides.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
internal fun StudentProfileHeroCard(student: Student) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = RoyalBlue,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(RoyalBlue, RoyalBlueBright)))
                .padding(18.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StudentAvatar(photoData = student.photoData, name = student.fullName, size = 60.dp)
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = student.fullName,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${student.className} • Section ${student.section}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            color = SoftOrange,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "Adm: ${student.admissionNumber}  |  Roll #${student.rollNumber}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Session", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
                        Text(student.academicSession, style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Class Teacher", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
                        Text(
                            student.classTeacherName.ifBlank { "Assigned via Class" },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Admission Date", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
                        Text(
                            text = student.admissionDate.ifBlank { "Not set" },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.testTag("student_hero_admission_date")
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Aadhar Card No.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
                        Text(
                            text = student.aadharNumber.ifBlank { "Not set" },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.testTag("student_hero_aadhar_number")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    spec: QuickActionSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = modifier
            .height(98.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("quick_action_${spec.route.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = spec.tint.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(spec.icon, contentDescription = spec.route.label, tint = spec.tint, modifier = Modifier.size(21.dp))
                }
            }
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = spec.route.label,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
