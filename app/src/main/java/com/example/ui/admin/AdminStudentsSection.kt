package com.example.ui.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Class
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.SchoolClass
import com.example.data.model.Student
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SchoolSectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.StudentAvatar
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PresentGreenBg
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueBright
import com.example.ui.viewmodel.SchoolAppState
import com.example.ui.viewmodel.SchoolViewModel
import com.example.util.MediaAndPdfUtils

internal data class ClassStudentGroup(
    val key: String,
    val title: String,
    val subtitle: String,
    val schoolClass: SchoolClass?,
    val students: List<Student>
)

internal fun buildClassStudentGroups(
    classes: List<SchoolClass>,
    students: List<Student>,
    query: String
): List<ClassStudentGroup> {
    val cleanQuery = query.trim()
    val assignedStudentIds = mutableSetOf<String>()

    fun studentMatches(s: Student): Boolean {
        if (cleanQuery.isBlank()) return true
        return s.fullName.contains(cleanQuery, ignoreCase = true) ||
            s.admissionNumber.contains(cleanQuery, ignoreCase = true) ||
            s.admissionDate.contains(cleanQuery, ignoreCase = true) ||
            s.aadharNumber.contains(cleanQuery, ignoreCase = true) ||
            s.parentPhone.contains(cleanQuery, ignoreCase = true) ||
            s.parentName.contains(cleanQuery, ignoreCase = true) ||
            s.className.contains(cleanQuery, ignoreCase = true) ||
            s.section.contains(cleanQuery, ignoreCase = true)
    }

    fun sortStudents(list: List<Student>): List<Student> =
        list.sortedWith(
            compareBy<Student>(
                { it.rollNumber.trim().toIntOrNull() ?: Int.MAX_VALUE },
                { it.fullName.lowercase() }
            )
        )

    val configuredGroups = classes.mapNotNull { cls ->
        val classStudents = students.filter { stu ->
            val matchesId = stu.classId.isNotBlank() && stu.classId == cls.id
            val matchesNameSection = stu.className.equals(cls.name, ignoreCase = true) &&
                stu.section.equals(cls.section, ignoreCase = true)
            matchesId || matchesNameSection
        }
        classStudents.forEach { assignedStudentIds.add(it.id.ifBlank { "${it.admissionNumber}_${it.fullName}" }) }

        val classMatchesQuery = cleanQuery.isBlank() || cls.displayName.contains(cleanQuery, ignoreCase = true)
        val filteredStudents = if (cleanQuery.isBlank() || cls.displayName.contains(cleanQuery, ignoreCase = true)) {
            classStudents
        } else {
            classStudents.filter(::studentMatches)
        }

        if (!classMatchesQuery && filteredStudents.isEmpty()) {
            null
        } else {
            val teacherLabel = cls.classTeacherName.ifBlank { "Unassigned" }
            val roomLabel = if (cls.roomNumber.isNotBlank()) " • Room ${cls.roomNumber}" else ""
            ClassStudentGroup(
                key = cls.id.ifBlank { "${cls.name}_${cls.section}" },
                title = cls.displayName,
                subtitle = "Teacher: $teacherLabel$roomLabel",
                schoolClass = cls,
                students = sortStudents(filteredStudents)
            )
        }
    }

    val remainingStudents = students.filter { stu ->
        val token = stu.id.ifBlank { "${stu.admissionNumber}_${stu.fullName}" }
        token !in assignedStudentIds && studentMatches(stu)
    }

    val fallbackGroups = remainingStudents
        .groupBy { stu ->
            val baseName = stu.className.trim().ifBlank { "Unassigned" }
            val sec = stu.section.trim()
            if (sec.isNotBlank() && !baseName.equals("Unassigned", ignoreCase = true)) {
                "$baseName - $sec"
            } else {
                baseName
            }
        }
        .entries
        .sortedBy { it.key.lowercase() }
        .map { (label, groupStudents) ->
            ClassStudentGroup(
                key = "fallback_${label.lowercase().replace(" ", "_")}",
                title = label,
                subtitle = "Unlinked class group",
                schoolClass = null,
                students = sortStudents(groupStudents)
            )
        }

    return configuredGroups + fallbackGroups
}

@Composable
internal fun AdminStudentsSection(state: SchoolAppState, vm: SchoolViewModel) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var editingStudent by remember { mutableStateOf<Student?>(null) }
    var preselectedClass by remember { mutableStateOf<SchoolClass?>(null) }
    var studentToDelete by remember { mutableStateOf<Student?>(null) }
    var showStudentDialog by remember { mutableStateOf(false) }
    var showCsvImportDialog by remember { mutableStateOf(false) }
    var expandedClassKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { out ->
                    out.write("AdmissionNo,FullName,Class,Section,RollNo,ParentName,ParentPhone,ParentEmail,AdmissionDate,AadharNo,Active\n")
                    state.students.forEach { s ->
                        out.write("\"${s.admissionNumber}\",\"${s.fullName}\",\"${s.className}\",\"${s.section}\",\"${s.rollNumber}\",\"${s.parentName}\",\"${s.parentPhone}\",\"${s.parentEmail}\",\"${s.admissionDate}\",\"${s.aadharNumber}\",${s.active}\n")
                    }
                }
            }
        }
    }

    val classGroups = remember(state.classes, state.students, search) {
        buildClassStudentGroups(state.classes, state.students, search)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                label = { Text("Search student, admission #, class, or mobile") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_student_search"),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        editingStudent = null
                        preselectedClass = null
                        showStudentDialog = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_add_student_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Student")
                }
                OutlinedButton(
                    onClick = { showCsvImportDialog = true },
                    modifier = Modifier.testTag("admin_csv_import_button")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("CSV")
                }
                IconButton(onClick = { exportCsvLauncher.launch("students_${MediaAndPdfUtils.todayDateString()}.csv") }) {
                    Icon(Icons.Rounded.Download, contentDescription = "Export Students CSV")
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Class, contentDescription = null, tint = RoyalBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Class-wise Enrolled Students", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Tap any class below to view enrolled students",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = RoyalBlueBright.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "${state.students.size} Total",
                        style = MaterialTheme.typography.labelMedium,
                        color = RoyalBlue,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (classGroups.isEmpty()) {
            item {
                EmptyStateCard(
                    title = if (search.isBlank()) "No Classes or Students Yet" else "No Matching Students or Classes",
                    message = if (search.isBlank()) {
                        "Create classes in the Classes tab or add students above to view class-wise enrollment."
                    } else {
                        "Try searching with a different student name, admission number, or class."
                    }
                )
            }
        } else {
            items(classGroups, key = { it.key }) { group ->
                val isExpanded = if (search.isNotBlank()) {
                    group.students.isNotEmpty() || group.key in expandedClassKeys
                } else {
                    group.key in expandedClassKeys
                }

                ClassStudentGroupCard(
                    group = group,
                    isExpanded = isExpanded,
                    onToggleExpand = {
                        expandedClassKeys = if (group.key in expandedClassKeys) {
                            expandedClassKeys - group.key
                        } else {
                            expandedClassKeys + group.key
                        }
                    },
                    onAddToClass = { cls ->
                        editingStudent = null
                        preselectedClass = cls
                        showStudentDialog = true
                    },
                    onEditStudent = { stu ->
                        editingStudent = stu
                        preselectedClass = null
                        showStudentDialog = true
                    },
                    onDeleteStudent = { stu -> studentToDelete = stu }
                )
            }
        }
    }

    studentToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { studentToDelete = null },
            title = { Text("Delete Student?") },
            text = {
                Text("Are you sure you want to remove ${target.fullName} (Adm: ${target.admissionNumber})? This will permanently delete the student profile.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteStudent(target)
                        studentToDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_student")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { studentToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showStudentDialog) {
        val base = editingStudent
        val defaultClass = preselectedClass
            ?: state.classes.firstOrNull { it.id == base?.classId }
            ?: state.classes.firstOrNull()
        var admNo by remember { mutableStateOf(base?.admissionNumber ?: "") }
        var admissionDate by remember { mutableStateOf(base?.admissionDate ?: MediaAndPdfUtils.todayDateString()) }
        var aadharNumber by remember { mutableStateOf(base?.aadharNumber ?: "") }
        var fullName by remember { mutableStateOf(base?.fullName ?: "") }
        var selectedClass by remember { mutableStateOf(defaultClass) }
        var rollNo by remember { mutableStateOf(base?.rollNumber ?: "1") }
        var parentName by remember { mutableStateOf(base?.parentName ?: "") }
        var parentPhone by remember { mutableStateOf(base?.parentPhone ?: "") }
        var parentEmail by remember { mutableStateOf(base?.parentEmail ?: "") }
        var photoData by remember { mutableStateOf(base?.photoData ?: "") }
        var busRouteId by remember { mutableStateOf(base?.busRouteId ?: "") }
        var busStop by remember { mutableStateOf(base?.busStopName ?: "") }
        var active by remember { mutableStateOf(base?.active ?: true) }

        val pickStudentPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                MediaAndPdfUtils.encodeImageUriToDataUrl(context, uri, 512).onSuccess { photoData = it }
            }
        }

        AlertDialog(
            onDismissRequest = { showStudentDialog = false },
            title = { Text(if (base == null) "Add Student" else "Edit Student") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickStudentPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (photoData.isBlank()) "Select Student Photo (Photo Picker)" else "Photo Ready ✓")
                    }
                    OutlinedTextField(value = admNo, onValueChange = { admNo = it }, label = { Text("Admission Number") }, singleLine = true)
                    OutlinedTextField(
                        value = admissionDate,
                        onValueChange = { admissionDate = it.take(30) },
                        label = { Text("Admission Date (YYYY-MM-DD)") },
                        modifier = Modifier.testTag("admin_student_admission_date_input"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = aadharNumber,
                        onValueChange = { input -> aadharNumber = input.filter { ch -> ch.isDigit() || ch == ' ' || ch == '-' }.take(20) },
                        label = { Text("Aadhar Card Number") },
                        modifier = Modifier.testTag("admin_student_aadhar_input"),
                        singleLine = true
                    )
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Student Full Name") }, singleLine = true)
                    if (state.classes.isNotEmpty()) {
                        Text("Class & Section:", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.classes.forEach { cls ->
                                FilterChip(selected = selectedClass?.id == cls.id, onClick = { selectedClass = cls }, label = { Text(cls.displayName) })
                            }
                        }
                    }
                    OutlinedTextField(value = rollNo, onValueChange = { rollNo = it }, label = { Text("Roll Number") }, singleLine = true)
                    OutlinedTextField(value = parentName, onValueChange = { parentName = it }, label = { Text("Parent Name") }, singleLine = true)
                    OutlinedTextField(value = parentPhone, onValueChange = { parentPhone = it }, label = { Text("Parent Mobile Number") }, singleLine = true)
                    OutlinedTextField(value = parentEmail, onValueChange = { parentEmail = it }, label = { Text("Parent Google Email (Auto-Link)") }, singleLine = true)
                    if (state.transportRoutes.isNotEmpty()) {
                        Text("Transport Route (Optional):", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = busRouteId.isBlank(), onClick = { busRouteId = "" }, label = { Text("None") })
                            state.transportRoutes.forEach { r ->
                                FilterChip(selected = busRouteId == r.id, onClick = { busRouteId = r.id }, label = { Text(r.routeName) })
                            }
                        }
                        if (busRouteId.isNotBlank()) {
                            OutlinedTextField(value = busStop, onValueChange = { busStop = it }, label = { Text("Pickup / Drop Stop") }, singleLine = true)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Active Enrollment", modifier = Modifier.weight(1f))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cls = selectedClass
                    val clsTeacherEmails = buildList {
                        if (cls != null) addAll(cls.teacherEmails)
                        state.teachers.filter { cls != null && cls.id in it.assignedClassIds }.forEach { add(it.email) }
                    }.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
                    vm.saveStudent(
                        Student(
                            id = base?.id ?: "",
                            admissionNumber = admNo,
                            admissionDate = admissionDate,
                            aadharNumber = aadharNumber,
                            fullName = fullName,
                            classId = cls?.id ?: base?.classId ?: "unassigned",
                            className = cls?.name ?: base?.className ?: "Grade 1",
                            section = cls?.section ?: base?.section ?: "A",
                            rollNumber = rollNo,
                            academicSession = state.settings.currentSession,
                            classTeacherName = cls?.classTeacherName ?: base?.classTeacherName ?: "",
                            parentName = parentName,
                            parentPhone = parentPhone,
                            parentEmail = parentEmail,
                            parentUids = base?.parentUids ?: emptyList(),
                            teacherEmails = clsTeacherEmails,
                            photoData = photoData,
                            busRouteId = busRouteId,
                            busStopName = busStop,
                            active = active
                        )
                    )
                    showStudentDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showStudentDialog = false }) { Text("Cancel") } }
        )
    }

    if (showCsvImportDialog) {
        var csvText by remember { mutableStateOf("admissionNo,fullName,className,section,rollNo,parentName,parentPhone,parentEmail,admissionDate,aadharNo\nADM-2026-01,Aarav Sharma,Grade 6,A,12,Rajesh Sharma,+919876543210,parent@example.com,2024-04-02,123456789012") }
        AlertDialog(
            onDismissRequest = { showCsvImportDialog = false },
            title = { Text("Bulk Import Students (CSV)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Columns: admissionNo, fullName, className, section, rollNo, parentName, parentPhone, parentEmail, admissionDate, aadharNo", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = csvText, onValueChange = { csvText = it }, minLines = 5)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val rows = MediaAndPdfUtils.parseStudentsCsv(csvText)
                    if (rows.isNotEmpty()) {
                        val mapped = rows.map { r ->
                            val matchedCls = state.classes.firstOrNull {
                                it.name.equals(r.className, ignoreCase = true) && it.section.equals(r.section, ignoreCase = true)
                            }
                            val teacherEmails = matchedCls?.let { cls ->
                                (cls.teacherEmails + state.teachers.filter { cls.id in it.assignedClassIds }.map { it.email })
                                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
                            } ?: emptyList()
                            Student(
                                admissionNumber = r.admissionNumber,
                                admissionDate = r.admissionDate,
                                aadharNumber = r.aadharNumber,
                                fullName = r.fullName,
                                classId = matchedCls?.id ?: "${r.className}_${r.section}",
                                className = r.className,
                                section = r.section,
                                rollNumber = r.rollNumber,
                                academicSession = state.settings.currentSession,
                                classTeacherName = matchedCls?.classTeacherName ?: "",
                                parentName = r.parentName,
                                parentPhone = r.parentPhone,
                                parentEmail = r.parentEmail,
                                teacherEmails = teacherEmails,
                                active = true
                            )
                        }
                        vm.importStudentsBatch(mapped)
                        showCsvImportDialog = false
                    }
                }) { Text("Import Students") }
            },
            dismissButton = { TextButton(onClick = { showCsvImportDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
internal fun ClassStudentGroupCard(
    group: ClassStudentGroup,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onAddToClass: (SchoolClass) -> Unit,
    onEditStudent: (Student) -> Unit,
    onDeleteStudent: (Student) -> Unit
) {
    SchoolSectionCard(
        modifier = Modifier.testTag("class_group_card_${group.key}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggleExpand)
                .minimumInteractiveComponentSize()
                .padding(vertical = 4.dp)
                .testTag("class_group_toggle_${group.key}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(RoyalBlueBright.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.School,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = group.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (group.students.isNotEmpty()) PresentGreenBg else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = "${group.students.size} ${if (group.students.size == 1) "Student" else "Students"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (group.students.isNotEmpty()) PresentGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (isExpanded) "Collapse ${group.title}" else "Expand ${group.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HorizontalDivider()
                if (group.students.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No students enrolled in ${group.title} yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (group.schoolClass != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            TextButton(onClick = { onAddToClass(group.schoolClass) }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Student to ${group.title}")
                            }
                        }
                    }
                } else {
                    group.students.forEach { stu ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("class_student_row_${stu.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StudentAvatar(stu.photoData, stu.fullName, size = 44.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = stu.fullName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (!stu.active) {
                                            StatusPill("INACTIVE", "rejected")
                                        }
                                    }
                                    Text(
                                        text = "Adm: ${stu.admissionNumber} • Roll #${stu.rollNumber.ifBlank { "--" }}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = "Admitted: ${stu.admissionDate.ifBlank { "--" }} • Aadhar: ${stu.aadharNumber.ifBlank { "--" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Parent: ${stu.parentName.ifBlank { "--" }} (${stu.parentPhone.ifBlank { "--" }})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RoyalBlue
                                    )
                                }
                                IconButton(onClick = { onEditStudent(stu) }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit student")
                                }
                                IconButton(
                                    onClick = { onDeleteStudent(stu) },
                                    modifier = Modifier.testTag("delete_student_${stu.id}")
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete student", tint = AbsentRed)
                                }
                            }
                        }
                    }
                    if (group.schoolClass != null) {
                        TextButton(
                            onClick = { onAddToClass(group.schoolClass) },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add to ${group.title}")
                        }
                    }
                }
            }
        }
    }
}

