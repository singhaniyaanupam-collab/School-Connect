package com.example.ui.teacher

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Homework
import com.example.data.model.HomeworkSubmission
import com.example.data.model.Notice
import com.example.data.model.OnlineClass
import com.example.data.model.SchoolClass
import com.example.data.model.TeacherInvite
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EncodedOrRemoteImage
import com.example.ui.components.SchoolSectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftOrange
import com.example.ui.viewmodel.SchoolAppState
import com.example.ui.viewmodel.SchoolViewModel
import com.example.util.MediaAndPdfUtils

@Composable
internal fun TeacherAcademicsContent(
    state: SchoolAppState,
    myClasses: List<SchoolClass>,
    userProfile: UserProfile,
    invite: TeacherInvite?,
    vm: SchoolViewModel,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var showHomeworkDialog by remember { mutableStateOf(false) }
    var showStudyMaterialDialog by remember { mutableStateOf(false) }
    var showOnlineDialog by remember { mutableStateOf(false) }
    var showNoticeDialog by remember { mutableStateOf(false) }
    var selectedSubmission by remember { mutableStateOf<HomeworkSubmission?>(null) }

    val teacherAuthor = invite?.name?.trim()?.ifBlank { userProfile.displayName }
        ?: userProfile.displayName.ifBlank { "Teacher" }

    TeacherAcademicsBody(
        homeworkList = state.homework,
        submissions = state.submissions,
        studyMaterials = state.onlineClasses.filter { it.studyMaterialUrl.isNotBlank() },
        canPublishNotices = invite?.canPublishNotices != false,
        onOpenAssignHomework = { showHomeworkDialog = true },
        onOpenUploadStudyMaterial = { showStudyMaterialDialog = true },
        onOpenOnlineClass = { showOnlineDialog = true },
        onOpenPublishNotice = { showNoticeDialog = true },
        onSelectSubmission = { sub -> selectedSubmission = sub },
        onOpenResource = { url, name ->
            MediaAndPdfUtils.openAttachmentOrUrl(context, url, name).onFailure { err ->
                onShowMessage(err.localizedMessage ?: "Unable to open resource")
            }
        }
    )

    if (showHomeworkDialog) {
        TeacherAssignHomeworkDialog(
            myClasses = myClasses,
            teacherAuthor = teacherAuthor,
            onDismiss = { showHomeworkDialog = false },
            onShowMessage = onShowMessage,
            onAssign = { hw ->
                vm.saveHomework(hw)
                showHomeworkDialog = false
            }
        )
    }

    if (showStudyMaterialDialog) {
        TeacherUploadStudyMaterialDialog(
            myClasses = myClasses,
            teacherAuthor = teacherAuthor,
            onDismiss = { showStudyMaterialDialog = false },
            onShowMessage = onShowMessage,
            onPublishMaterial = { materialSession ->
                vm.saveOnlineClass(materialSession)
                showStudyMaterialDialog = false
            }
        )
    }

    selectedSubmission?.let { sub ->
        TeacherSubmissionDetailDialog(
            submission = sub,
            onDismiss = { selectedSubmission = null },
            onOpenUploadedHw = {
                MediaAndPdfUtils.openAttachmentOrUrl(
                    context = context,
                    attachmentUrl = sub.attachmentUrl,
                    attachmentName = sub.attachmentName
                ).onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "No uploaded file found or no viewer app installed")
                }
            },
            onSaveReview = { feedback ->
                vm.reviewHomeworkSubmission(sub.id, feedback)
                selectedSubmission = null
            }
        )
    }

    if (showOnlineDialog) {
        val defaultCls = myClasses.firstOrNull()
        var selectedClassId by remember(myClasses) { mutableStateOf(defaultCls?.id ?: "ALL") }
        var title by remember { mutableStateOf("") }
        var subject by remember { mutableStateOf(defaultCls?.subjects?.firstOrNull() ?: "Mathematics") }
        var meetUrl by remember { mutableStateOf("") }
        var date by remember { mutableStateOf(MediaAndPdfUtils.todayDateString()) }
        var time by remember { mutableStateOf("10:00 AM") }
        AlertDialog(
            onDismissRequest = { showOnlineDialog = false },
            title = { Text("Schedule Online Class") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (myClasses.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            myClasses.forEach { cls ->
                                FilterChip(
                                    selected = selectedClassId == cls.id,
                                    onClick = { selectedClassId = cls.id },
                                    label = { Text(cls.displayName) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Topic Title") }, singleLine = true)
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true)
                    OutlinedTextField(value = meetUrl, onValueChange = { meetUrl = it }, label = { Text("Google Meet / Meeting URL") }, singleLine = true)
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                    OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Start Time") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val chosenCls = myClasses.firstOrNull { it.id == selectedClassId } ?: defaultCls
                    if (title.isNotBlank()) {
                        vm.saveOnlineClass(
                            OnlineClass(
                                title = title,
                                subject = subject,
                                classId = chosenCls?.id ?: "ALL",
                                className = chosenCls?.displayName ?: "All Classes",
                                teacherName = teacherAuthor,
                                meetingUrl = meetUrl,
                                scheduledDate = date,
                                startTime = time,
                                status = "upcoming"
                            )
                        )
                        showOnlineDialog = false
                    }
                }) { Text("Schedule") }
            },
            dismissButton = { TextButton(onClick = { showOnlineDialog = false }) { Text("Cancel") } }
        )
    }

    if (showNoticeDialog) {
        val defaultCls = myClasses.firstOrNull()
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNoticeDialog = false },
            title = { Text("Publish Class Notice") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Announcement") }, minLines = 3)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank() && body.isNotBlank()) {
                        vm.saveNotice(
                            Notice(
                                title = title,
                                body = body,
                                category = "academic",
                                published = true,
                                targetClassId = defaultCls?.id ?: "ALL",
                                targetClassName = defaultCls?.displayName ?: "All Classes",
                                publishedDate = MediaAndPdfUtils.todayDateString(),
                                authorName = teacherAuthor
                            ),
                            actorRole = "teacher"
                        )
                        showNoticeDialog = false
                    }
                }) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { showNoticeDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
internal fun TeacherAcademicsBody(
    homeworkList: List<Homework>,
    submissions: List<HomeworkSubmission>,
    studyMaterials: List<OnlineClass>,
    canPublishNotices: Boolean,
    onOpenAssignHomework: () -> Unit,
    onOpenUploadStudyMaterial: () -> Unit,
    onOpenOnlineClass: () -> Unit,
    onOpenPublishNotice: () -> Unit,
    onSelectSubmission: (HomeworkSubmission) -> Unit,
    onOpenResource: (url: String, name: String) -> Unit
) {
    val expandedHomeworkIds = remember { mutableStateMapOf<String, Boolean>() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenAssignHomework,
                        modifier = Modifier.weight(1f).testTag("teacher_assign_hw_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Assignment, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Assign HW")
                    }
                    OutlinedButton(
                        onClick = onOpenOnlineClass,
                        modifier = Modifier.weight(1f).testTag("teacher_online_class_button")
                    ) {
                        Icon(Icons.Rounded.VideoCall, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Online Class")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenUploadStudyMaterial,
                        modifier = Modifier.weight(1f).testTag("teacher_upload_study_material_button")
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Upload Material")
                    }
                    if (canPublishNotices) {
                        OutlinedButton(
                            onClick = onOpenPublishNotice,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Campaign, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Class Notice")
                        }
                    }
                }
            }
        }

        item {
            Text("Assigned Homework (${homeworkList.size})", style = MaterialTheme.typography.titleLarge)
        }
        if (homeworkList.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Homework Assigned",
                    message = "Tap Assign HW above to publish homework with a link or uploaded resource."
                )
            }
        } else {
            items(homeworkList, key = { it.id }) { hw ->
                val hwSubmissions = submissions.filter { it.homeworkId == hw.id }
                val isExpanded = expandedHomeworkIds[hw.id] == true
                SchoolSectionCard(modifier = Modifier.testTag("teacher_hw_card_${hw.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${hw.subject} • ${hw.className}",
                            style = MaterialTheme.typography.labelMedium,
                            color = SoftOrange
                        )
                        Text(
                            "Due: ${hw.dueDate}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(hw.title, style = MaterialTheme.typography.titleMedium)
                    if (hw.description.isNotBlank()) {
                        Text(
                            hw.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hw.attachmentUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onOpenResource(hw.attachmentUrl, hw.attachmentName.ifBlank { hw.title }) },
                            modifier = Modifier.testTag("teacher_hw_open_resource_${hw.id}")
                        ) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(hw.attachmentName.ifBlank { "Open Attached Resource" })
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RoyalBlue.copy(alpha = 0.08f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { expandedHomeworkIds[hw.id] = !isExpanded }
                            .testTag("teacher_hw_dropdown_${hw.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Submitted Students (${hwSubmissions.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = RoyalBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = if (isExpanded) "Collapse submitted students" else "Expand submitted students",
                                tint = RoyalBlue
                            )
                        }
                    }
                    if (isExpanded) {
                        Spacer(modifier = Modifier.height(8.dp))
                        if (hwSubmissions.isEmpty()) {
                            Text(
                                text = "No students have submitted this homework yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                hwSubmissions.forEach { sub ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onSelectSubmission(sub) }
                                            .testTag("teacher_hw_submission_item_${sub.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    sub.studentName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                if (sub.attachmentName.isNotBlank() || sub.attachmentUrl.isNotBlank()) {
                                                    Text(
                                                        text = "Uploaded HW: ${sub.attachmentName.ifBlank { "Attached File" }}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = RoyalBlue
                                                    )
                                                } else if (sub.notes.isNotBlank()) {
                                                    Text(
                                                        text = sub.notes,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            StatusPill(sub.status.uppercase(), sub.status)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = "Open student submission",
                                                tint = RoyalBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text("Uploaded Study Materials (${studyMaterials.size})", style = MaterialTheme.typography.titleLarge)
        }
        if (studyMaterials.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Study Materials Yet",
                    message = "Upload notes, PDFs, photos, or links via Upload Material above for students."
                )
            }
        } else {
            items(studyMaterials, key = { "mat_${it.id}" }) { mat ->
                SchoolSectionCard(modifier = Modifier.testTag("teacher_material_card_${mat.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${mat.subject} • ${mat.className}", style = MaterialTheme.typography.labelMedium, color = RoyalBlue)
                            Text(mat.studyMaterialName.ifBlank { mat.title }, style = MaterialTheme.typography.titleMedium)
                        }
                        Icon(Icons.Rounded.FolderCopy, contentDescription = null, tint = RoyalBlue)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onOpenResource(mat.studyMaterialUrl, mat.studyMaterialName.ifBlank { mat.title }) },
                        modifier = Modifier.testTag("teacher_open_material_${mat.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Material")
                    }
                }
            }
        }
    }
}

@Composable
internal fun TeacherAssignHomeworkDialog(
    myClasses: List<SchoolClass>,
    teacherAuthor: String,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
    onAssign: (Homework) -> Unit
) {
    val context = LocalContext.current
    val defaultCls = myClasses.firstOrNull()
    var selectedClassId by remember(myClasses) { mutableStateOf(defaultCls?.id ?: "ALL") }
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf(defaultCls?.subjects?.firstOrNull() ?: "Mathematics") }
    var desc by remember { mutableStateOf("") }
    var due by remember { mutableStateOf(MediaAndPdfUtils.todayDateString()) }
    var attachUrl by remember { mutableStateOf("") }
    var uploadedName by remember { mutableStateOf("") }
    var uploadedDataUrl by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            MediaAndPdfUtils.encodeAttachmentUriToDataUrl(context, uri)
                .onSuccess { (name, dataUrl) ->
                    uploadedName = name
                    uploadedDataUrl = dataUrl
                }
                .onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "Unable to read selected file")
                }
        }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            MediaAndPdfUtils.encodeAttachmentUriToDataUrl(context, uri)
                .onSuccess { (name, dataUrl) ->
                    uploadedName = name
                    uploadedDataUrl = dataUrl
                }
                .onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "Unable to read selected photo")
                }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign Homework") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (myClasses.isNotEmpty()) {
                    Text("Class:", style = MaterialTheme.typography.labelMedium, color = RoyalBlue)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        myClasses.forEach { cls ->
                            FilterChip(
                                selected = selectedClassId == cls.id,
                                onClick = { selectedClassId = cls.id },
                                label = { Text(cls.displayName) }
                            )
                        }
                        FilterChip(
                            selected = selectedClassId == "ALL",
                            onClick = { selectedClassId = "ALL" },
                            label = { Text("All Classes") }
                        )
                    }
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("teacher_hw_title_input"))
                OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Instructions") }, minLines = 2, modifier = Modifier.fillMaxWidth().testTag("teacher_hw_desc_input"))
                OutlinedTextField(value = due, onValueChange = { due = it }, label = { Text("Due Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Upload Resource (Optional PDF / Photo):", style = MaterialTheme.typography.labelMedium, color = RoyalBlue)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { filePicker.launch(arrayOf("application/pdf", "image/*")) },
                        modifier = Modifier.weight(1f).testTag("teacher_hw_upload_file_button")
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Upload File")
                    }
                    OutlinedButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).testTag("teacher_hw_upload_photo_button")
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Photo")
                    }
                }
                if (uploadedDataUrl.isNotBlank()) {
                    Surface(shape = RoundedCornerShape(10.dp), color = PresentGreen.copy(alpha = 0.10f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Uploaded: $uploadedName",
                                style = MaterialTheme.typography.bodySmall,
                                color = PresentGreen,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { uploadedName = ""; uploadedDataUrl = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove uploaded resource", tint = AbsentRed)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = attachUrl,
                    onValueChange = { attachUrl = it },
                    label = { Text("Resource URL / Link (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("teacher_hw_resource_url_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() && desc.isNotBlank(),
                onClick = {
                    val chosenCls = myClasses.firstOrNull { it.id == selectedClassId }
                    val useUploaded = uploadedDataUrl.isNotBlank()
                    val finalUrl = if (useUploaded) uploadedDataUrl else attachUrl.trim()
                    val finalName = when {
                        useUploaded -> uploadedName.ifBlank { "Uploaded Resource" }
                        attachUrl.isNotBlank() -> "Resource Link"
                        else -> ""
                    }
                    val finalType = when {
                        useUploaded && uploadedDataUrl.startsWith("data:image") -> "image"
                        useUploaded -> "file"
                        attachUrl.isNotBlank() -> "link"
                        else -> "none"
                    }
                    onAssign(
                        Homework(
                            title = title,
                            description = desc,
                            subject = subject,
                            classId = chosenCls?.id ?: "ALL",
                            className = chosenCls?.displayName ?: "All Classes",
                            dueDate = due,
                            attachmentUrl = finalUrl,
                            attachmentName = finalName,
                            attachmentType = finalType,
                            teacherName = teacherAuthor
                        )
                    )
                },
                modifier = Modifier.testTag("teacher_hw_confirm_button")
            ) { Text("Assign") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun TeacherUploadStudyMaterialDialog(
    myClasses: List<SchoolClass>,
    teacherAuthor: String,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
    onPublishMaterial: (OnlineClass) -> Unit
) {
    val context = LocalContext.current
    val defaultCls = myClasses.firstOrNull()
    var selectedClassId by remember(myClasses) { mutableStateOf(defaultCls?.id ?: "ALL") }
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf(defaultCls?.subjects?.firstOrNull() ?: "Mathematics") }
    var materialLink by remember { mutableStateOf("") }
    var uploadedName by remember { mutableStateOf("") }
    var uploadedDataUrl by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            MediaAndPdfUtils.encodeAttachmentUriToDataUrl(context, uri)
                .onSuccess { (name, dataUrl) ->
                    uploadedName = name
                    uploadedDataUrl = dataUrl
                    if (title.isBlank()) title = name.substringBeforeLast('.')
                }
                .onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "Unable to read selected study material")
                }
        }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            MediaAndPdfUtils.encodeAttachmentUriToDataUrl(context, uri)
                .onSuccess { (name, dataUrl) ->
                    uploadedName = name
                    uploadedDataUrl = dataUrl
                    if (title.isBlank()) title = name.substringBeforeLast('.')
                }
                .onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "Unable to read selected photo")
                }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Upload Study Material") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (myClasses.isNotEmpty()) {
                    Text("Class:", style = MaterialTheme.typography.labelMedium, color = RoyalBlue)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        myClasses.forEach { cls ->
                            FilterChip(
                                selected = selectedClassId == cls.id,
                                onClick = { selectedClassId = cls.id },
                                label = { Text(cls.displayName) }
                            )
                        }
                        FilterChip(
                            selected = selectedClassId == "ALL",
                            onClick = { selectedClassId = "ALL" },
                            label = { Text("All Classes") }
                        )
                    }
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Material Title") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("teacher_material_title_input"))
                OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Upload Notes / PDF / Photo:", style = MaterialTheme.typography.labelMedium, color = RoyalBlue)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { filePicker.launch(arrayOf("application/pdf", "image/*")) },
                        modifier = Modifier.weight(1f).testTag("teacher_material_upload_file_button")
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Upload File")
                    }
                    OutlinedButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).testTag("teacher_material_upload_photo_button")
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Photo")
                    }
                }
                if (uploadedDataUrl.isNotBlank()) {
                    Surface(shape = RoundedCornerShape(10.dp), color = PresentGreen.copy(alpha = 0.10f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ready: $uploadedName",
                                style = MaterialTheme.typography.bodySmall,
                                color = PresentGreen,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { uploadedName = ""; uploadedDataUrl = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove material file", tint = AbsentRed)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = materialLink,
                    onValueChange = { materialLink = it },
                    label = { Text("Or Paste Material URL / Drive Link") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("teacher_material_link_input")
                )
            }
        },
        confirmButton = {
            val finalUrl = uploadedDataUrl.ifBlank { materialLink.trim() }
            Button(
                enabled = title.isNotBlank() && subject.isNotBlank() && finalUrl.isNotBlank(),
                onClick = {
                    val chosenCls = myClasses.firstOrNull { it.id == selectedClassId }
                    onPublishMaterial(
                        OnlineClass(
                            title = title.trim(),
                            subject = subject.trim(),
                            classId = chosenCls?.id ?: "ALL",
                            className = chosenCls?.displayName ?: "All Classes",
                            teacherName = teacherAuthor,
                            studyMaterialName = uploadedName.ifBlank { title.trim() },
                            studyMaterialUrl = finalUrl,
                            scheduledDate = MediaAndPdfUtils.todayDateString(),
                            status = "recorded"
                        )
                    )
                },
                modifier = Modifier.testTag("teacher_material_publish_button")
            ) { Text("Upload Material") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun TeacherSubmissionDetailDialog(
    submission: HomeworkSubmission,
    onDismiss: () -> Unit,
    onOpenUploadedHw: () -> Unit,
    onSaveReview: (feedback: String) -> Unit
) {
    var feedbackInput by remember(submission.id) { mutableStateOf(submission.teacherFeedback) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(submission.studentName) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        submission.homeworkTitle,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill(submission.status.uppercase(), submission.status)
                }
                HorizontalDivider()
                Text("Student Answer / Notes:", style = MaterialTheme.typography.labelMedium, color = RoyalBlue)
                Text(
                    submission.notes.ifBlank { "No text notes provided." },
                    style = MaterialTheme.typography.bodyMedium
                )

                if (submission.attachmentUrl.isNotBlank() || submission.attachmentName.isNotBlank()) {
                    Text("Uploaded Homework:", style = MaterialTheme.typography.labelMedium, color = RoyalBlue)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RoyalBlue.copy(alpha = 0.08f)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = submission.attachmentName.ifBlank { "Uploaded HW Attachment" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("teacher_submission_attachment_name")
                            )
                            if (submission.attachmentUrl.startsWith("data:image")) {
                                EncodedOrRemoteImage(
                                    imageData = submission.attachmentUrl,
                                    contentDescription = "Submitted homework preview",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .testTag("teacher_submission_image_preview")
                                )
                            }
                            if (submission.attachmentUrl.isNotBlank()) {
                                Button(
                                    onClick = onOpenUploadedHw,
                                    modifier = Modifier.fillMaxWidth().testTag("teacher_open_submitted_hw_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Uploaded HW")
                                }
                            } else {
                                Text(
                                    text = "Attachment file name recorded without uploaded preview data.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        "No file uploaded by student.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = feedbackInput,
                    onValueChange = { feedbackInput = it },
                    label = { Text("Teacher Feedback (Optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("teacher_submission_feedback_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveReview(feedbackInput) },
                modifier = Modifier.testTag("teacher_mark_reviewed_button")
            ) {
                Text("Mark Reviewed")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
