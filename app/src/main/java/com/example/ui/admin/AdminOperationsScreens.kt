package com.example.ui.admin

import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.R
import com.example.data.model.Bus
import com.example.data.model.Examination
import com.example.data.model.FeeInvoice
import com.example.data.model.FeePayment
import com.example.data.model.FeeStructure
import com.example.data.model.GalleryItem
import com.example.data.model.Notice
import com.example.data.model.OnlineClass
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolEvent
import com.example.data.model.SchoolSettings
import com.example.data.model.Student
import com.example.data.model.TransportRoute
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

internal enum class AdminFinanceSection(val label: String) {
    INVOICES("Invoices & Assign"),
    PAYMENTS("Verify Payments"),
    STRUCTURES("Fee Structures")
}

private enum class AdminOpsSection(val label: String) {
    NOTICES("Notices"),
    EXAMS("Exams & Events"),
    TRANSPORT("Transport"),
    GALLERY_SETTINGS("Gallery & School")
}

internal fun filterFeePaymentsByStudent(
    payments: List<FeePayment>,
    query: String
): List<FeePayment> {
    val cleanQuery = query.trim()
    if (cleanQuery.isBlank()) return payments
    return payments.filter { it.studentName.contains(cleanQuery, ignoreCase = true) }
}

@Composable
fun AdminFinanceContent(
    state: SchoolAppState,
    vm: SchoolViewModel
) {
    val context = LocalContext.current
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { out ->
                    out.write("InvoiceId,Student,Class,Title,Total,Discount,LateFee,Paid,Pending,Status,DueDate,DueMonths\n")
                    state.feeInvoices.forEach { inv ->
                        out.write(
                            "\"${inv.id}\",\"${inv.studentName}\",\"${inv.className}\",\"${inv.title}\"," +
                                "${inv.totalAmount},${inv.discountAmount},${inv.lateFeeAmount}," +
                                "${inv.paidAmount},${inv.pendingAmount},${inv.status},\"${inv.dueDate}\",\"${inv.dueMonths.joinToString(" | ")}\"\n"
                        )
                    }
                }
            }
        }
    }

    AdminFinanceContentBody(
        state = state,
        onExportCsv = {
            exportCsvLauncher.launch("schoolconnect_fees_${MediaAndPdfUtils.todayDateString()}.csv")
        },
        onSaveFeeStructure = { vm.saveFeeStructure(it) },
        onDeleteFeeStructure = { vm.deleteFeeStructure(it) },
        onAssignFeeInvoices = { selectedStudents, title, total, discount, lateFee, dueDate, installments, dueMonths ->
            vm.assignFeeInvoices(
                students = selectedStudents,
                title = title,
                totalAmount = total,
                discountAmount = discount,
                lateFeeAmount = lateFee,
                dueDate = dueDate,
                installmentsCount = installments,
                dueMonths = dueMonths
            )
        },
        onVerifyPayment = { pay, matchingInvoice, status, remarks ->
            vm.verifyPayment(pay, matchingInvoice, status, remarks)
        }
    )
}

@Composable
internal fun AdminFinanceContentBody(
    state: SchoolAppState,
    onExportCsv: () -> Unit,
    onSaveFeeStructure: (FeeStructure) -> Unit,
    onDeleteFeeStructure: (String) -> Unit,
    onAssignFeeInvoices: (
        selectedStudents: List<Student>,
        title: String,
        total: Long,
        discount: Long,
        lateFee: Long,
        dueDate: String,
        installments: Int,
        dueMonths: List<String>
    ) -> Unit,
    onVerifyPayment: (FeePayment, FeeInvoice?, String, String) -> Unit
) {
    var section by remember { mutableStateOf(AdminFinanceSection.INVOICES) }
    var paymentSearchQuery by remember { mutableStateOf("") }
    var showStructureDialog by remember { mutableStateOf(false) }
    var editingStructure by remember { mutableStateOf<FeeStructure?>(null) }
    var structureToDelete by remember { mutableStateOf<FeeStructure?>(null) }
    var showAssignDialog by remember { mutableStateOf(false) }
    var paymentForReview by remember { mutableStateOf<FeePayment?>(null) }

    val filteredPayments = remember(state.feePayments, paymentSearchQuery) {
        filterFeePaymentsByStudent(state.feePayments, paymentSearchQuery)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminFinanceSection.entries.forEach { s ->
                        FilterChip(
                            selected = section == s,
                            onClick = { section = s },
                            label = { Text(s.label) },
                            modifier = Modifier.testTag("admin_fin_${s.name.lowercase()}")
                        )
                    }
                }
                if (section == AdminFinanceSection.PAYMENTS) {
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = paymentSearchQuery,
                        onValueChange = { paymentSearchQuery = it },
                        label = { Text("Search by student name") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = "Search payments by student name")
                        },
                        trailingIcon = {
                            if (paymentSearchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { paymentSearchQuery = "" },
                                    modifier = Modifier.testTag("admin_payments_search_clear")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear payment search")
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_payments_search_input")
                    )
                }
            }
        }

        when (section) {
            AdminFinanceSection.INVOICES -> {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showAssignDialog = true },
                            modifier = Modifier.weight(1f).testTag("admin_assign_fee_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Assign Fee")
                        }
                        IconButton(onClick = onExportCsv) {
                            Icon(Icons.Rounded.Download, contentDescription = "Export Fee Report CSV")
                        }
                    }
                }
                if (state.feeInvoices.isEmpty()) {
                    item { EmptyStateCard("No Fee Invoices Yet", "Assign a fee structure or custom invoice to students.") }
                } else {
                    items(state.feeInvoices, key = { it.id }) { inv ->
                        SchoolSectionCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${inv.studentName} • ${inv.className}", style = MaterialTheme.typography.titleSmall)
                                    Text(inv.title, style = MaterialTheme.typography.bodyMedium)
                                }
                                StatusPill(inv.status.uppercase(), inv.status)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Total: ${MediaAndPdfUtils.formatCurrency(inv.totalAmount)}  |  Paid: ${MediaAndPdfUtils.formatCurrency(inv.paidAmount)}  |  Pending: ${MediaAndPdfUtils.formatCurrency(inv.pendingAmount)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (inv.discountAmount > 0 || inv.lateFeeAmount > 0) {
                                Text(
                                    "Discount: ${MediaAndPdfUtils.formatCurrency(inv.discountAmount)} • Late Fee: ${MediaAndPdfUtils.formatCurrency(inv.lateFeeAmount)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("Due: ${inv.dueDate}", style = MaterialTheme.typography.labelSmall, color = SoftOrange)
                            if (inv.dueMonths.isNotEmpty()) {
                                Text(
                                    text = "Due Months: ${inv.dueMonths.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RoyalBlue,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            AdminFinanceSection.PAYMENTS -> {
                if (state.feePayments.isEmpty()) {
                    item { EmptyStateCard("No Payments Submitted", "Online Razorpay/UPI and offline fee payments appear here for verification.") }
                } else if (filteredPayments.isEmpty()) {
                    item { EmptyStateCard("No Matching Payments", "No fee payments found for \"$paymentSearchQuery\".") }
                } else {
                    items(filteredPayments, key = { it.id }) { pay ->
                        SchoolSectionCard(modifier = Modifier.testTag("admin_payment_card_${pay.id}")) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pay.studentName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${MediaAndPdfUtils.formatCurrency(pay.amount)} via ${pay.paymentMethod.uppercase()}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = RoyalBlue
                                    )
                                }
                                StatusPill(pay.status.uppercase(), pay.status)
                            }
                            if (pay.razorpayPaymentId.isNotBlank()) {
                                Text("Ref / Payment ID: ${pay.razorpayPaymentId}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (pay.receiptNumber.isNotBlank()) {
                                Text("Receipt: ${pay.receiptNumber}", style = MaterialTheme.typography.labelSmall, color = PresentGreen)
                            }
                            if (pay.status == "pending_verification" || pay.status == "initiated") {
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { paymentForReview = pay },
                                    modifier = Modifier.testTag("review_payment_${pay.id}")
                                ) {
                                    Text("Verify / Reject Payment")
                                }
                            }
                        }
                    }
                }
            }

            AdminFinanceSection.STRUCTURES -> {
                item {
                    Button(
                        onClick = {
                            editingStructure = null
                            showStructureDialog = true
                        },
                        modifier = Modifier.fillMaxWidth().testTag("admin_add_fee_structure_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Structure")
                    }
                }
                if (state.feeStructures.isEmpty()) {
                    item { EmptyStateCard("No Fee Structures", "Create class-level fee templates to quickly assign invoices.") }
                } else {
                    items(state.feeStructures, key = { it.id }) { fs ->
                        SchoolSectionCard(modifier = Modifier.testTag("fee_structure_card_${fs.id}")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(fs.title, style = MaterialTheme.typography.titleMedium)
                                    Text("Class: ${fs.className} • Session ${fs.academicSession}", style = MaterialTheme.typography.bodySmall, color = RoyalBlue)
                                }
                                Row {
                                    IconButton(
                                        onClick = {
                                            editingStructure = fs
                                            showStructureDialog = true
                                        },
                                        modifier = Modifier.testTag("edit_fee_structure_${fs.id}")
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit fee structure", tint = RoyalBlue)
                                    }
                                    IconButton(
                                        onClick = { structureToDelete = fs },
                                        modifier = Modifier.testTag("delete_fee_structure_${fs.id}")
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete fee structure", tint = AbsentRed)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Tuition ${MediaAndPdfUtils.formatCurrency(fs.tuitionFee)} + Transport ${MediaAndPdfUtils.formatCurrency(fs.transportFee)} + Lab ${MediaAndPdfUtils.formatCurrency(fs.labFee)} + Exam ${MediaAndPdfUtils.formatCurrency(fs.examFee)} = ${MediaAndPdfUtils.formatCurrency(fs.totalAmount)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text("Due: ${fs.dueDate} • ${fs.installmentsCount} Installment(s)", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }

    structureToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { structureToDelete = null },
            title = { Text("Delete Fee Structure?") },
            text = {
                Text("Remove \"${target.title}\" (${target.className})? Existing assigned student invoices will remain unchanged.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteFeeStructure(target.id)
                        structureToDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_fee_structure")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { structureToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showStructureDialog) {
        val editing = editingStructure
        val defaultClass = state.classes.firstOrNull()
        var selectedClassId by remember(editing) {
            mutableStateOf(editing?.classId?.ifBlank { "ALL" } ?: (defaultClass?.id ?: "ALL"))
        }
        var title by remember(editing) { mutableStateOf(editing?.title ?: "Annual Tuition Fee") }
        var tuition by remember(editing) { mutableStateOf((editing?.tuitionFee ?: 24000L).toString()) }
        var transport by remember(editing) { mutableStateOf((editing?.transportFee ?: 6000L).toString()) }
        var lab by remember(editing) { mutableStateOf((editing?.labFee ?: 2500L).toString()) }
        var exam by remember(editing) { mutableStateOf((editing?.examFee ?: 1500L).toString()) }
        var dueDate by remember(editing) {
            mutableStateOf(editing?.dueDate?.ifBlank { MediaAndPdfUtils.todayDateString() } ?: MediaAndPdfUtils.todayDateString())
        }
        var installments by remember(editing) { mutableStateOf((editing?.installmentsCount ?: 4L).toString()) }
        AlertDialog(
            onDismissRequest = {
                showStructureDialog = false
                editingStructure = null
            },
            title = { Text(if (editing == null) "Create Fee Structure" else "Edit Fee Structure") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Select Class:", style = MaterialTheme.typography.labelMedium, color = RoyalBlue)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedClassId == "ALL",
                            onClick = { selectedClassId = "ALL" },
                            label = { Text("All Classes") },
                            modifier = Modifier.testTag("structure_class_chip_ALL")
                        )
                        state.classes.forEach { cls ->
                            FilterChip(
                                selected = selectedClassId == cls.id,
                                onClick = { selectedClassId = cls.id },
                                label = { Text(cls.displayName) },
                                modifier = Modifier.testTag("structure_class_chip_${cls.id}")
                            )
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Structure Title") }, singleLine = true)
                    OutlinedTextField(value = tuition, onValueChange = { tuition = it }, label = { Text("Tuition Fee") }, singleLine = true)
                    OutlinedTextField(value = transport, onValueChange = { transport = it }, label = { Text("Transport Fee") }, singleLine = true)
                    OutlinedTextField(value = lab, onValueChange = { lab = it }, label = { Text("Lab Fee") }, singleLine = true)
                    OutlinedTextField(value = exam, onValueChange = { exam = it }, label = { Text("Exam Fee") }, singleLine = true)
                    OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Due Date (YYYY-MM-DD)") }, singleLine = true)
                    OutlinedTextField(value = installments, onValueChange = { installments = it }, label = { Text("Installments") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cls = state.classes.firstOrNull { it.id == selectedClassId }
                        onSaveFeeStructure(
                            FeeStructure(
                                id = editing?.id ?: "",
                                title = title,
                                academicSession = editing?.academicSession?.ifBlank { state.settings.currentSession } ?: state.settings.currentSession,
                                classId = cls?.id ?: "ALL",
                                className = cls?.displayName ?: "All Classes",
                                tuitionFee = tuition.toLongOrNull() ?: 0L,
                                transportFee = transport.toLongOrNull() ?: 0L,
                                labFee = lab.toLongOrNull() ?: 0L,
                                examFee = exam.toLongOrNull() ?: 0L,
                                dueDate = dueDate,
                                dueMonths = emptyList(),
                                installmentsCount = installments.toLongOrNull() ?: 1L
                            )
                        )
                        showStructureDialog = false
                        editingStructure = null
                    },
                    modifier = Modifier.testTag("admin_save_fee_structure_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showStructureDialog = false
                    editingStructure = null
                }) { Text("Cancel") }
            }
        )
    }

    if (showAssignDialog) {
        AssignFeeInvoiceDialog(
            students = state.students,
            classes = state.classes,
            feeStructures = state.feeStructures,
            onDismiss = { showAssignDialog = false },
            onConfirm = { selectedStudents, title, total, discount, lateFee, dueDate, installments, dueMonths ->
                onAssignFeeInvoices(
                    selectedStudents,
                    title,
                    total,
                    discount,
                    lateFee,
                    dueDate,
                    installments,
                    dueMonths
                )
                showAssignDialog = false
            }
        )
    }

    val revPay = paymentForReview
    if (revPay != null) {
        val matchingInvoice = state.feeInvoices.firstOrNull { it.id == revPay.invoiceId }
        VerifyPaymentDialog(
            payment = revPay,
            matchingInvoice = matchingInvoice,
            onDismiss = { paymentForReview = null },
            onVerify = { status, remarks ->
                onVerifyPayment(revPay, matchingInvoice, status, remarks)
                paymentForReview = null
            }
        )
    }
}

@Composable
internal fun VerifyPaymentDialog(
    payment: FeePayment,
    matchingInvoice: FeeInvoice?,
    onDismiss: () -> Unit,
    onVerify: (status: String, remarks: String) -> Unit
) {
    var remarks by remember(payment.id) {
        mutableStateOf("Verified against payment gateway / bank statement")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Verify Fee Payment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${payment.studentName} • ${MediaAndPdfUtils.formatCurrency(payment.amount)}",
                    style = MaterialTheme.typography.titleSmall
                )
                if (matchingInvoice != null) {
                    Text(
                        "Invoice: ${matchingInvoice.title} (Pending: ${MediaAndPdfUtils.formatCurrency(matchingInvoice.pendingAmount)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = RoyalBlue
                    )
                }
                Text(
                    "Method: ${payment.paymentMethod} • Ref: ${payment.razorpayPaymentId.ifBlank { payment.razorpayOrderId }}",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("Verification Remarks") },
                    singleLine = true,
                    modifier = Modifier.testTag("verify_payment_remarks_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onVerify("verified", remarks) },
                modifier = Modifier.testTag("verify_payment_confirm_button")
            ) { Text("Confirm & Issue Receipt") }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = { onVerify("failed", remarks) },
                    modifier = Modifier.testTag("verify_payment_reject_button")
                ) { Text("Reject", color = AbsentRed) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun AdminOperationsContent(
    state: SchoolAppState,
    vm: SchoolViewModel
) {
    var section by remember { mutableStateOf(AdminOpsSection.NOTICES) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdminOpsSection.entries.forEach { s ->
                FilterChip(
                    selected = section == s,
                    onClick = { section = s },
                    label = { Text(s.label) },
                    modifier = Modifier.testTag("admin_ops_${s.name.lowercase()}")
                )
            }
        }
        when (section) {
            AdminOpsSection.NOTICES -> AdminNoticesSection(state, vm)
            AdminOpsSection.EXAMS -> AdminExamsAndEventsSection(state, vm)
            AdminOpsSection.TRANSPORT -> AdminTransportAndOnlineSection(state, vm)
            AdminOpsSection.GALLERY_SETTINGS -> AdminGalleryAndSettingsSection(state, vm)
        }
    }
}

@Composable
private fun AdminNoticesSection(state: SchoolAppState, vm: SchoolViewModel) {
    val context = LocalContext.current
    var showNoticeDialog by remember { mutableStateOf(false) }
    var showBroadcastDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { showNoticeDialog = true },
                    modifier = Modifier.weight(1f).testTag("admin_publish_notice_button")
                ) {
                    Icon(Icons.Rounded.Campaign, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Publish Notice")
                }
                OutlinedButton(
                    onClick = { showBroadcastDialog = true },
                    modifier = Modifier.weight(1f).testTag("admin_broadcast_button")
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Broadcast Alert")
                }
            }
        }
        if (state.notices.isEmpty()) {
            item { EmptyStateCard("No Notices Published", "Publish announcements or scheduled circulars for classes or the entire school.") }
        } else {
            items(state.notices, key = { it.id }) { notice ->
                SchoolSectionCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(notice.title, style = MaterialTheme.typography.titleMedium)
                            Text("${notice.category.uppercase()} • ${notice.targetClassName} • ${notice.publishedDate}", style = MaterialTheme.typography.labelSmall, color = SoftOrange)
                        }
                        IconButton(onClick = { vm.deleteNotice(notice.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete notice", tint = AbsentRed)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(notice.body, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    if (showNoticeDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("general") }
        var targetClassId by remember { mutableStateOf("ALL") }
        var pinned by remember { mutableStateOf(false) }
        var scheduledFor by remember { mutableStateOf("") }
        var attachmentName by remember { mutableStateOf("") }
        var attachmentUrl by remember { mutableStateOf("") }
        var attachmentType by remember { mutableStateOf("none") }

        val pickNoticePhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                MediaAndPdfUtils.encodeImageUriToDataUrl(context, uri, 800).onSuccess { encoded ->
                    attachmentName = MediaAndPdfUtils.readFileName(context, uri)
                    attachmentUrl = encoded
                    attachmentType = "image"
                }
            }
        }

        AlertDialog(
            onDismissRequest = { showNoticeDialog = false },
            title = { Text("Publish Notice") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Notice Title") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Details") }, minLines = 3)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("general", "academic", "exam", "event", "urgent").forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.uppercase()) })
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = targetClassId == "ALL", onClick = { targetClassId = "ALL" }, label = { Text("All School") })
                        state.classes.forEach { cls ->
                            FilterChip(selected = targetClassId == cls.id, onClick = { targetClassId = cls.id }, label = { Text(cls.displayName) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Pin to Top", modifier = Modifier.weight(1f))
                        Switch(checked = pinned, onCheckedChange = { pinned = it })
                    }
                    OutlinedTextField(value = scheduledFor, onValueChange = { scheduledFor = it }, label = { Text("Schedule Date (Optional YYYY-MM-DD)") }, singleLine = true)
                    OutlinedButton(onClick = { pickNoticePhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (attachmentName.isBlank()) "Attach Photo (Photo Picker)" else attachmentName)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val clsName = state.classes.firstOrNull { it.id == targetClassId }?.displayName ?: "All Classes"
                    vm.saveNotice(
                        Notice(
                            title = title,
                            body = body,
                            category = category,
                            pinned = pinned,
                            published = true,
                            targetClassId = targetClassId,
                            targetClassName = clsName,
                            attachmentName = attachmentName,
                            attachmentUrl = attachmentUrl,
                            attachmentType = attachmentType,
                            publishedDate = MediaAndPdfUtils.todayDateString(),
                            scheduledFor = scheduledFor,
                            authorName = "School Admin"
                        ),
                        actorRole = "admin"
                    )
                    showNoticeDialog = false
                }) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { showNoticeDialog = false }) { Text("Cancel") } }
        )
    }

    if (showBroadcastDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBroadcastDialog = false },
            title = { Text("Broadcast Notification") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Alert Title") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Message") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank() && body.isNotBlank()) {
                        vm.broadcastNotification(title, body, "notice")
                        showBroadcastDialog = false
                    }
                }) { Text("Send Broadcast") }
            },
            dismissButton = { TextButton(onClick = { showBroadcastDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminExamsAndEventsSection(state: SchoolAppState, vm: SchoolViewModel) {
    var showExamDialog by remember { mutableStateOf(false) }
    var showEventDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showExamDialog = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Exam")
                }
                OutlinedButton(onClick = { showEventDialog = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Event")
                }
            }
        }

        item { Text("Examinations & Result Publishing Gate", style = MaterialTheme.typography.titleLarge) }
        if (state.examinations.isEmpty()) {
            item { EmptyStateCard("No Examinations", "Create an examination so teachers can enter marks and you can publish results.") }
        } else {
            items(state.examinations, key = { it.id }) { exam ->
                val examResultsCount = state.examResults.count { it.examId == exam.id }
                SchoolSectionCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exam.title, style = MaterialTheme.typography.titleMedium)
                            Text("${exam.className} • ${exam.startDate} → ${exam.endDate}", style = MaterialTheme.typography.bodySmall)
                            Text("$examResultsCount mark sheets entered", style = MaterialTheme.typography.labelSmall, color = RoyalBlue)
                        }
                        StatusPill(if (exam.published) "PUBLISHED" else "DRAFT", if (exam.published) "published" else "pending")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { vm.setExamPublished(exam, state.examResults, !exam.published) },
                        modifier = Modifier.fillMaxWidth().testTag("toggle_publish_exam_${exam.id}")
                    ) {
                        Icon(Icons.Rounded.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (exam.published) "Unpublish Results" else "Publish Results to Parents")
                    }
                }
            }
        }

        item { Text("School Events", style = MaterialTheme.typography.titleLarge) }
        items(state.events, key = { it.id }) { ev ->
            SchoolSectionCard {
                Text(ev.title, style = MaterialTheme.typography.titleMedium)
                Text("${ev.eventDate} • ${ev.location}", style = MaterialTheme.typography.labelSmall, color = SoftOrange)
                if (ev.description.isNotBlank()) Text(ev.description, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (showExamDialog) {
        var title by remember { mutableStateOf("") }
        var classId by remember { mutableStateOf(state.classes.firstOrNull()?.id ?: "ALL") }
        var start by remember { mutableStateOf(MediaAndPdfUtils.todayDateString()) }
        var end by remember { mutableStateOf(MediaAndPdfUtils.todayDateString()) }
        var maxMarks by remember { mutableStateOf("100") }
        var schedule by remember { mutableStateOf("Math: Mon 09:00, Science: Tue 09:00, English: Wed 09:00") }
        AlertDialog(
            onDismissRequest = { showExamDialog = false },
            title = { Text("Create Examination") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Exam Title (e.g. Mid-Term 2026)") }, singleLine = true)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = classId == "ALL", onClick = { classId = "ALL" }, label = { Text("All") })
                        state.classes.forEach { cls ->
                            FilterChip(selected = classId == cls.id, onClick = { classId = cls.id }, label = { Text(cls.displayName) })
                        }
                    }
                    OutlinedTextField(value = start, onValueChange = { start = it }, label = { Text("Start Date") }, singleLine = true)
                    OutlinedTextField(value = end, onValueChange = { end = it }, label = { Text("End Date") }, singleLine = true)
                    OutlinedTextField(value = maxMarks, onValueChange = { maxMarks = it }, label = { Text("Max Marks / Subject") }, singleLine = true)
                    OutlinedTextField(value = schedule, onValueChange = { schedule = it }, label = { Text("Schedule (comma separated)") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val clsName = state.classes.firstOrNull { it.id == classId }?.displayName ?: "All Classes"
                    vm.saveExamination(
                        Examination(
                            title = title,
                            academicSession = state.settings.currentSession,
                            classId = classId,
                            className = clsName,
                            startDate = start,
                            endDate = end,
                            maxMarksPerSubject = maxMarks.toLongOrNull() ?: 100L,
                            published = false,
                            examSchedule = schedule.split(",").map { it.trim() }.filter { it.isNotBlank() }
                        )
                    )
                    showExamDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showExamDialog = false }) { Text("Cancel") } }
        )
    }

    if (showEventDialog) {
        var title by remember { mutableStateOf("") }
        var date by remember { mutableStateOf(MediaAndPdfUtils.todayDateString()) }
        var timeRange by remember { mutableStateOf("09:00 AM - 01:00 PM") }
        var location by remember { mutableStateOf("Main Auditorium") }
        var description by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showEventDialog = false },
            title = { Text("Add School Event") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Event Title") }, singleLine = true)
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                    OutlinedTextField(value = timeRange, onValueChange = { timeRange = it }, label = { Text("Time Range") }, singleLine = true)
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location") }, singleLine = true)
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.saveEvent(
                        SchoolEvent(
                            title = title,
                            description = description,
                            eventDate = date,
                            timeRange = timeRange,
                            location = location,
                            category = "academic"
                        )
                    )
                    showEventDialog = false
                }) { Text("Save Event") }
            },
            dismissButton = { TextButton(onClick = { showEventDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminTransportAndOnlineSection(state: SchoolAppState, vm: SchoolViewModel) {
    var showBusDialog by remember { mutableStateOf(false) }
    var showRouteDialog by remember { mutableStateOf(false) }
    var showOnlineDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showBusDialog = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.DirectionsBus, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Bus")
                }
                OutlinedButton(onClick = { showRouteDialog = true }, modifier = Modifier.weight(1f)) {
                    Text("Add Route")
                }
                OutlinedButton(onClick = { showOnlineDialog = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.VideoCall, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }

        item { Text("School Buses (${state.buses.size})", style = MaterialTheme.typography.titleLarge) }
        if (state.buses.isEmpty()) {
            item { EmptyStateCard("No Buses Registered", "Add school buses, driver numbers, and GPS device IDs.") }
        } else {
            items(state.buses, key = { it.id }) { bus ->
                SchoolSectionCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bus ${bus.busNumber} (${bus.vehicleRegNumber})", style = MaterialTheme.typography.titleMedium)
                            Text("Driver: ${bus.driverName} • ${bus.driverPhone}", style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(
                            imageVector = if (bus.gpsActive) Icons.Rounded.GpsFixed else Icons.Rounded.GpsOff,
                            contentDescription = "GPS status",
                            tint = if (bus.gpsActive) PresentGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        if (bus.gpsActive && bus.gpsDeviceId.isNotBlank()) "GPS Active: ${bus.gpsDeviceId}" else "GPS Telemetry Not Connected",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (bus.gpsActive) PresentGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { Text("Transport Routes (${state.transportRoutes.size})", style = MaterialTheme.typography.titleLarge) }
        items(state.transportRoutes, key = { it.id }) { route ->
            SchoolSectionCard {
                Text(route.routeName, style = MaterialTheme.typography.titleMedium)
                Text("Bus ${route.busNumber} • ${route.dropTimings}", style = MaterialTheme.typography.bodySmall, color = RoyalBlue)
                Text("Stops: ${route.pickupPoints.joinToString(" → ")}", style = MaterialTheme.typography.bodySmall)
            }
        }

        item { Text("Online Classes (${state.onlineClasses.size})", style = MaterialTheme.typography.titleLarge) }
        items(state.onlineClasses, key = { it.id }) { oc ->
            SchoolSectionCard {
                Text("${oc.subject} — ${oc.title}", style = MaterialTheme.typography.titleSmall)
                Text("${oc.className} • ${oc.scheduledDate} ${oc.startTime}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (showBusDialog) {
        var busNo by remember { mutableStateOf("") }
        var regNo by remember { mutableStateOf("") }
        var driver by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var gpsDeviceId by remember { mutableStateOf("") }
        var gpsActive by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showBusDialog = false },
            title = { Text("Add School Bus") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = busNo, onValueChange = { busNo = it }, label = { Text("Bus Number (e.g. SC-01)") }, singleLine = true)
                    OutlinedTextField(value = regNo, onValueChange = { regNo = it }, label = { Text("Registration Plate") }, singleLine = true)
                    OutlinedTextField(value = driver, onValueChange = { driver = it }, label = { Text("Driver Name") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Driver Phone") }, singleLine = true)
                    OutlinedTextField(value = gpsDeviceId, onValueChange = { gpsDeviceId = it }, label = { Text("GPS Device ID (Optional)") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("GPS Hardware Connected", modifier = Modifier.weight(1f))
                        Switch(checked = gpsActive, onCheckedChange = { gpsActive = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.saveBus(
                        Bus(
                            busNumber = busNo,
                            vehicleRegNumber = regNo,
                            driverName = driver,
                            driverPhone = phone,
                            gpsDeviceId = gpsDeviceId,
                            gpsActive = gpsActive
                        )
                    )
                    showBusDialog = false
                }) { Text("Save Bus") }
            },
            dismissButton = { TextButton(onClick = { showBusDialog = false }) { Text("Cancel") } }
        )
    }

    if (showRouteDialog) {
        var routeName by remember { mutableStateOf("") }
        var selectedBus by remember { mutableStateOf(state.buses.firstOrNull()) }
        var stops by remember { mutableStateOf("07:30 AM Main Gate, 07:45 AM Central Park, 08:10 AM School Campus") }
        var drop by remember { mutableStateOf("02:45 PM Drop") }
        AlertDialog(
            onDismissRequest = { showRouteDialog = false },
            title = { Text("Add Transport Route") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.buses.isEmpty()) {
                        Text("Please add a bus first.")
                    } else {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.buses.forEach { b ->
                                FilterChip(selected = selectedBus?.id == b.id, onClick = { selectedBus = b }, label = { Text(b.busNumber) })
                            }
                        }
                        OutlinedTextField(value = routeName, onValueChange = { routeName = it }, label = { Text("Route Name") }, singleLine = true)
                        OutlinedTextField(value = stops, onValueChange = { stops = it }, label = { Text("Pickup Points (comma separated)") }, minLines = 2)
                        OutlinedTextField(value = drop, onValueChange = { drop = it }, label = { Text("Drop Timings") }, singleLine = true)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedBus != null && routeName.isNotBlank(),
                    onClick = {
                        selectedBus?.let { bus ->
                            vm.saveTransportRoute(
                                TransportRoute(
                                    routeName = routeName,
                                    busId = bus.id,
                                    busNumber = bus.busNumber,
                                    driverName = bus.driverName,
                                    driverPhone = bus.driverPhone,
                                    pickupPoints = stops.split(",").map { it.trim() }.filter { it.isNotBlank() },
                                    dropTimings = drop
                                )
                            )
                            showRouteDialog = false
                        }
                    }
                ) { Text("Save Route") }
            },
            dismissButton = { TextButton(onClick = { showRouteDialog = false }) { Text("Cancel") } }
        )
    }

    if (showOnlineDialog) {
        val defaultCls = state.classes.firstOrNull()
        var title by remember { mutableStateOf("") }
        var subject by remember { mutableStateOf("") }
        var classId by remember { mutableStateOf(defaultCls?.id ?: "ALL") }
        var meetUrl by remember { mutableStateOf("") }
        var materialUrl by remember { mutableStateOf("") }
        var date by remember { mutableStateOf(MediaAndPdfUtils.todayDateString()) }
        var time by remember { mutableStateOf("10:00 AM") }
        AlertDialog(
            onDismissRequest = { showOnlineDialog = false },
            title = { Text("Schedule Online Class") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Session Title") }, singleLine = true)
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true)
                    OutlinedTextField(value = meetUrl, onValueChange = { meetUrl = it }, label = { Text("Meeting URL") }, singleLine = true)
                    OutlinedTextField(value = materialUrl, onValueChange = { materialUrl = it }, label = { Text("Study Material URL (Optional)") }, singleLine = true)
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, singleLine = true)
                    OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Start Time") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val clsName = state.classes.firstOrNull { it.id == classId }?.displayName ?: "All Classes"
                    vm.saveOnlineClass(
                        OnlineClass(
                            title = title,
                            subject = subject,
                            classId = classId,
                            className = clsName,
                            meetingUrl = meetUrl,
                            studyMaterialName = if (materialUrl.isNotBlank()) "$subject Notes" else "",
                            studyMaterialUrl = materialUrl,
                            scheduledDate = date,
                            startTime = time,
                            status = "upcoming"
                        )
                    )
                    showOnlineDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showOnlineDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminGalleryAndSettingsSection(state: SchoolAppState, vm: SchoolViewModel) {
    val context = LocalContext.current
    val s = state.settings
    var schoolName by remember(s) { mutableStateOf(s.schoolName) }
    var tagline by remember(s) { mutableStateOf(s.tagline) }
    var welcomeMsg by remember(s) { mutableStateOf(s.welcomeMessage) }
    var address by remember(s) { mutableStateOf(s.address) }
    var contactPhone by remember(s) { mutableStateOf(s.contactPhone) }
    var contactEmail by remember(s) { mutableStateOf(s.contactEmail) }
    var website by remember(s) { mutableStateOf(s.website) }
    var currentSession by remember(s) { mutableStateOf(s.currentSession) }
    var razorpayKey by remember(s) { mutableStateOf(s.razorpayKeyId) }
    var upiId by remember(s) { mutableStateOf(s.upiId) }
    var paymentQrData by remember(s) { mutableStateOf(s.paymentQrData) }
    var homeworkEnabled by remember(s) { mutableStateOf(s.homeworkSubmissionEnabled) }
    var logoData by remember(s) { mutableStateOf(s.logoData) }

    var showGalleryAddDialog by remember { mutableStateOf(false) }
    var newPhotoTitle by remember { mutableStateOf("Campus Courtyard") }
    var newPhotoCaption by remember { mutableStateOf("Welcome to our vibrant campus") }
    var newPhotoData by remember { mutableStateOf("") }

    val pickSchoolLogo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            MediaAndPdfUtils.encodeImageUriToDataUrl(context, uri, 512).onSuccess { encoded ->
                logoData = encoded
            }
        }
    }

    val pickPaymentQr = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            MediaAndPdfUtils.encodeImageUriToDataUrl(context, uri, 600).onSuccess { encoded ->
                paymentQrData = encoded
            }
        }
    }

    val pickGalleryPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            MediaAndPdfUtils.encodeImageUriToDataUrl(context, uri, 960).onSuccess { encoded ->
                newPhotoData = encoded
                showGalleryAddDialog = true
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SchoolSectionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Campus Carousel Gallery (${state.gallery.size})", style = MaterialTheme.typography.titleMedium)
                    Button(
                        onClick = { pickGalleryPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.testTag("admin_upload_campus_photo_button")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Photo")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (state.gallery.isEmpty()) {
                    Text("Upload campus photos using Photo Picker to customize the Parent Home carousel.", style = MaterialTheme.typography.bodySmall)
                } else {
                    state.gallery.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EncodedOrRemoteImage(
                                imageData = item.imageData,
                                contentDescription = item.title,
                                modifier = Modifier.size(56.dp).clip(MaterialTheme.shapes.small)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall)
                                Text(item.caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { vm.deleteGalleryItem(item.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove photo", tint = AbsentRed)
                            }
                        }
                    }
                }
            }
        }

        item {
            SchoolSectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = RoyalBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("School Profile & Configuration", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        EncodedOrRemoteImage(
                            imageData = logoData,
                            contentDescription = "School logo preview",
                            fallbackDrawableRes = R.drawable.img_school_crest,
                            modifier = Modifier.size(56.dp).clip(CircleShape)
                        )
                        OutlinedButton(
                            onClick = { pickSchoolLogo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.testTag("admin_select_school_logo_button")
                        ) {
                            Text(if (logoData.isBlank()) "Select School Logo" else "Change School Logo ✓")
                        }
                        if (logoData.isNotBlank()) {
                            TextButton(onClick = { logoData = "" }) { Text("Reset") }
                        }
                    }
                    OutlinedTextField(value = schoolName, onValueChange = { schoolName = it }, label = { Text("School Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = tagline, onValueChange = { tagline = it }, label = { Text("Tagline") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = welcomeMsg, onValueChange = { welcomeMsg = it }, label = { Text("Parent Home Welcome Message") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    OutlinedTextField(value = currentSession, onValueChange = { currentSession = it }, label = { Text("Active Academic Session") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Campus Address") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = contactPhone, onValueChange = { contactPhone = it }, label = { Text("Office Phone") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = contactEmail, onValueChange = { contactEmail = it }, label = { Text("Office Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = website, onValueChange = { website = it }, label = { Text("Website") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = razorpayKey, onValueChange = { razorpayKey = it }, label = { Text("Razorpay Key ID (Public)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(
                        value = upiId,
                        onValueChange = { upiId = it },
                        label = { Text("School UPI ID (VPA for Fee Payments)") },
                        placeholder = { Text("e.g. schoolname@okaxis") },
                        modifier = Modifier.fillMaxWidth().testTag("admin_settings_upi_id_input"),
                        singleLine = true
                    )
                    Text(
                        "Payment QR Code (shown to Parents on UPI selection):",
                        style = MaterialTheme.typography.labelMedium,
                        color = RoyalBlue
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (paymentQrData.isNotBlank()) {
                            EncodedOrRemoteImage(
                                imageData = paymentQrData,
                                contentDescription = "School payment QR preview",
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .testTag("admin_payment_qr_preview")
                            )
                        }
                        OutlinedButton(
                            onClick = { pickPaymentQr.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.testTag("admin_select_payment_qr_button")
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (paymentQrData.isBlank()) "Add QR Code" else "Change QR Code ✓")
                        }
                        if (paymentQrData.isNotBlank()) {
                            TextButton(
                                onClick = { paymentQrData = "" },
                                modifier = Modifier.testTag("admin_remove_payment_qr_button")
                            ) {
                                Text("Remove", color = AbsentRed)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Allow Parent Homework Submissions", modifier = Modifier.weight(1f))
                        Switch(checked = homeworkEnabled, onCheckedChange = { homeworkEnabled = it })
                    }
                    Button(
                        onClick = {
                            vm.saveSettings(
                                SchoolSettings(
                                    schoolName = schoolName,
                                    tagline = tagline,
                                    welcomeMessage = welcomeMsg,
                                    address = address,
                                    contactPhone = contactPhone,
                                    contactEmail = contactEmail,
                                    website = website,
                                    currentSession = currentSession,
                                    academicSessions = (s.academicSessions + currentSession).distinct(),
                                    homeworkSubmissionEnabled = homeworkEnabled,
                                    razorpayKeyId = razorpayKey,
                                    upiId = upiId,
                                    paymentQrData = paymentQrData,
                                    gpsTrackingConfigured = state.buses.any { it.gpsActive },
                                    logoData = logoData
                                ),
                                actorRole = "admin"
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("admin_save_settings_button")
                    ) {
                        Text("Save School Settings")
                    }
                }
            }
        }
    }

    if (showGalleryAddDialog && newPhotoData.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { showGalleryAddDialog = false },
            title = { Text("Add Photo to Carousel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EncodedOrRemoteImage(
                        imageData = newPhotoData,
                        contentDescription = "Selected photo preview",
                        modifier = Modifier.fillMaxWidth().height(140.dp).clip(MaterialTheme.shapes.small)
                    )
                    OutlinedTextField(value = newPhotoTitle, onValueChange = { newPhotoTitle = it }, label = { Text("Photo Title") }, singleLine = true)
                    OutlinedTextField(value = newPhotoCaption, onValueChange = { newPhotoCaption = it }, label = { Text("Caption") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.addGalleryItem(
                        GalleryItem(
                            title = newPhotoTitle,
                            caption = newPhotoCaption,
                            imageData = newPhotoData,
                            displayOrder = state.gallery.size.toLong()
                        )
                    )
                    showGalleryAddDialog = false
                }) { Text("Upload to Carousel") }
            },
            dismissButton = { TextButton(onClick = { showGalleryAddDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
internal fun DueMonthsSelector(
    selectedMonths: Set<String>,
    onToggleMonth: (String) -> Unit,
    customMonthsInput: String,
    onCustomMonthsChange: (String) -> Unit,
    testTagPrefix: String
) {
    val orderedPreview = MediaAndPdfUtils.ACADEMIC_FEE_MONTHS.filter { it in selectedMonths } +
        selectedMonths.filterNot { it in MediaAndPdfUtils.ACADEMIC_FEE_MONTHS }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = if (orderedPreview.isEmpty()) "Select Due Months:" else "Due Months (${orderedPreview.size}): ${orderedPreview.joinToString(", ")}",
            style = MaterialTheme.typography.labelMedium,
            color = RoyalBlue
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MediaAndPdfUtils.ACADEMIC_FEE_MONTHS.forEach { month ->
                FilterChip(
                    selected = month in selectedMonths,
                    onClick = { onToggleMonth(month) },
                    label = { Text(month.take(3)) },
                    modifier = Modifier.testTag("${testTagPrefix}_${month.lowercase()}")
                )
            }
        }
        OutlinedTextField(
            value = customMonthsInput,
            onValueChange = onCustomMonthsChange,
            label = { Text("Extra / Custom Months (comma separated, Optional)") },
            modifier = Modifier.testTag("${testTagPrefix}_custom_input"),
            singleLine = true
        )
    }
}

internal fun mergeDueMonths(
    selectedMonths: Set<String>,
    customMonthsInput: String
): List<String> {
    val orderedSelected = MediaAndPdfUtils.ACADEMIC_FEE_MONTHS.filter { it in selectedMonths }
    val customExtras = customMonthsInput.split(",")
        .map { it.trim() }
        .filter { it.isNotBlank() }
    return (orderedSelected + selectedMonths.filterNot { it in MediaAndPdfUtils.ACADEMIC_FEE_MONTHS } + customExtras)
        .distinct()
        .take(15)
}

internal fun computeTotalForDueMonths(
    baseMonthlyAmount: Long,
    dueMonths: List<String>
): Long {
    val cleanBase = baseMonthlyAmount.coerceAtLeast(0L)
    val multiplier = dueMonths.size.coerceAtLeast(1)
    return cleanBase * multiplier
}

internal fun studentsForSelectedClass(
    students: List<Student>,
    classes: List<SchoolClass>,
    selectedClassId: String
): List<Student> {
    val filtered = if (selectedClassId == "ALL" || selectedClassId.isBlank()) {
        students
    } else {
        val cls = classes.firstOrNull { it.id == selectedClassId }
        students.filter { stu ->
            val matchesId = stu.classId.isNotBlank() && stu.classId == selectedClassId
            val matchesNameSection = cls != null &&
                stu.className.equals(cls.name, ignoreCase = true) &&
                stu.section.equals(cls.section, ignoreCase = true)
            matchesId || matchesNameSection
        }
    }
    return filtered.sortedWith(
        compareBy<Student>(
            { it.rollNumber.trim().toIntOrNull() ?: Int.MAX_VALUE },
            { it.fullName.lowercase() }
        )
    )
}

internal fun findMatchingFeeStructureForClass(
    feeStructures: List<FeeStructure>,
    classes: List<SchoolClass>,
    selectedClassId: String
): FeeStructure? {
    if (feeStructures.isEmpty()) return null
    if (selectedClassId == "ALL" || selectedClassId.isBlank()) {
        return feeStructures.firstOrNull { it.classId == "ALL" || it.classId.isBlank() }
            ?: feeStructures.firstOrNull()
    }
    val cls = classes.firstOrNull { it.id == selectedClassId }
    return feeStructures.firstOrNull { it.classId == selectedClassId }
        ?: cls?.let { targetClass ->
            feeStructures.firstOrNull { fs ->
                fs.className.equals(targetClass.displayName, ignoreCase = true) ||
                    fs.className.equals(targetClass.name, ignoreCase = true)
            }
        }
        ?: feeStructures.firstOrNull { it.classId == "ALL" || it.classId.isBlank() }
}

@Composable
internal fun AssignFeeInvoiceDialog(
    students: List<Student>,
    classes: List<SchoolClass>,
    feeStructures: List<FeeStructure>,
    onDismiss: () -> Unit,
    onConfirm: (
        selectedStudents: List<Student>,
        title: String,
        total: Long,
        discount: Long,
        lateFee: Long,
        dueDate: String,
        installments: Int,
        dueMonths: List<String>
    ) -> Unit
) {
    val initialClassId = classes.firstOrNull()?.id ?: "ALL"
    val initialClassStudents = remember(students, classes, initialClassId) {
        studentsForSelectedClass(students, classes, initialClassId)
    }
    val initialStructure = remember(feeStructures, classes, initialClassId) {
        findMatchingFeeStructureForClass(feeStructures, classes, initialClassId)
    }

    var selectedClassId by remember { mutableStateOf(initialClassId) }
    var selectedStudentIds by remember { mutableStateOf(initialClassStudents.map { it.id }.toSet()) }
    var selectedStructureId by remember { mutableStateOf(initialStructure?.id ?: "") }
    var title by remember { mutableStateOf(initialStructure?.title ?: "Monthly Tuition Fee") }
    var baseMonthlyAmount by remember { mutableStateOf(initialStructure?.totalAmount ?: 15000L) }
    var total by remember { mutableStateOf(baseMonthlyAmount.toString()) }
    var discount by remember { mutableStateOf("0") }
    var lateFee by remember { mutableStateOf("0") }
    var dueDate by remember {
        mutableStateOf(
            initialStructure?.dueDate?.ifBlank { MediaAndPdfUtils.todayDateString() }
                ?: MediaAndPdfUtils.todayDateString()
        )
    }
    var selectedMonths by remember { mutableStateOf(setOf<String>()) }
    var customMonthsInput by remember { mutableStateOf("") }
    var installments by remember { mutableStateOf((initialStructure?.installmentsCount ?: 1L).toString()) }

    val studentsInClass = remember(students, classes, selectedClassId) {
        studentsForSelectedClass(students, classes, selectedClassId)
    }
    val selectedStudentsList = remember(studentsInClass, selectedStudentIds) {
        studentsInClass.filter { it.id in selectedStudentIds }
    }
    val orderedStructures = remember(feeStructures, selectedClassId) {
        val exact = feeStructures.filter { it.classId == selectedClassId }
        val others = feeStructures.filter { it.classId != selectedClassId }
        exact + others
    }
    val activeStructure = feeStructures.firstOrNull { it.id == selectedStructureId }
    val activeDueMonths = remember(selectedMonths, customMonthsInput) {
        mergeDueMonths(selectedMonths, customMonthsInput)
    }

    fun recalculateTotal(
        monthlyBase: Long = baseMonthlyAmount,
        months: Set<String> = selectedMonths,
        customInput: String = customMonthsInput
    ) {
        val merged = mergeDueMonths(months, customInput)
        total = computeTotalForDueMonths(monthlyBase, merged).toString()
    }

    fun selectClass(classId: String) {
        selectedClassId = classId
        selectedStudentIds = studentsForSelectedClass(students, classes, classId).map { it.id }.toSet()
        val matched = findMatchingFeeStructureForClass(feeStructures, classes, classId)
        if (matched != null) {
            selectedStructureId = matched.id
            title = matched.title
            baseMonthlyAmount = matched.totalAmount
            recalculateTotal(monthlyBase = matched.totalAmount)
            if (matched.dueDate.isNotBlank()) dueDate = matched.dueDate
            installments = matched.installmentsCount.toString()
        } else {
            selectedStructureId = ""
            title = "Monthly Tuition Fee"
            val fallbackBase = if (feeStructures.isEmpty()) 15000L else 0L
            baseMonthlyAmount = fallbackBase
            recalculateTotal(monthlyBase = fallbackBase)
            installments = "1"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign Fee Invoice") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (students.isEmpty()) {
                    Text("Add at least one student first.")
                } else {
                    Text(
                        "1. Select Class (auto-selects students & fee):",
                        style = MaterialTheme.typography.labelMedium,
                        color = RoyalBlue
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedClassId == "ALL",
                            onClick = { selectClass("ALL") },
                            label = { Text("All Classes") },
                            modifier = Modifier.testTag("assign_class_chip_ALL")
                        )
                        classes.forEach { cls ->
                            FilterChip(
                                selected = selectedClassId == cls.id,
                                onClick = { selectClass(cls.id) },
                                label = { Text(cls.displayName) },
                                modifier = Modifier.testTag("assign_class_chip_${cls.id}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "2. Students (${selectedStudentsList.size}/${studentsInClass.size} selected):",
                            style = MaterialTheme.typography.labelMedium,
                            color = RoyalBlue,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("assign_students_count_label")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { selectedStudentIds = studentsInClass.map { it.id }.toSet() },
                                modifier = Modifier.testTag("assign_select_all_students")
                            ) { Text("All") }
                            TextButton(
                                onClick = { selectedStudentIds = emptySet() },
                                modifier = Modifier.testTag("assign_clear_students")
                            ) { Text("Clear") }
                        }
                    }

                    if (studentsInClass.isEmpty()) {
                        Text(
                            "No students found in this class.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 170.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            studentsInClass.forEach { stu ->
                                val isChecked = stu.id in selectedStudentIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedStudentIds = if (isChecked) {
                                                selectedStudentIds - stu.id
                                            } else {
                                                selectedStudentIds + stu.id
                                            }
                                        }
                                        .padding(vertical = 2.dp)
                                        .testTag("assign_student_toggle_${stu.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = null
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stu.fullName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Roll #${stu.rollNumber} • Adm ${stu.admissionNumber} • ${stu.className}-${stu.section}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }
                        }
                    }

                    if (feeStructures.isNotEmpty()) {
                        Text(
                            text = if (activeStructure != null) {
                                "Fee Structure Applied: ${activeStructure.title} (${activeStructure.className})"
                            } else {
                                "No class fee structure matched — enter custom or pick template:"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (activeStructure != null) PresentGreen else SoftOrange,
                            modifier = Modifier.testTag("assign_matched_structure_label")
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            orderedStructures.forEach { fs ->
                                FilterChip(
                                    selected = selectedStructureId == fs.id,
                                    onClick = {
                                        selectedStructureId = fs.id
                                        title = fs.title
                                        baseMonthlyAmount = fs.totalAmount
                                        recalculateTotal(monthlyBase = fs.totalAmount)
                                        if (fs.dueDate.isNotBlank()) dueDate = fs.dueDate
                                        installments = fs.installmentsCount.toString()
                                    },
                                    label = { Text("${fs.title} (${fs.className})") },
                                    modifier = Modifier.testTag("assign_structure_chip_${fs.id}")
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Invoice Title") },
                        singleLine = true,
                        modifier = Modifier.testTag("assign_title_input")
                    )
                    OutlinedTextField(
                        value = total,
                        onValueChange = { newValue ->
                            total = newValue
                            val parsed = newValue.toLongOrNull()
                            if (parsed != null && parsed >= 0L) {
                                val multiplier = activeDueMonths.size.coerceAtLeast(1)
                                baseMonthlyAmount = parsed / multiplier
                            }
                        },
                        label = { Text("Total Amount") },
                        supportingText = {
                            val msg = when (val count = activeDueMonths.size) {
                                0 -> "Base / 1-month fee (multiplies when 2+ months are selected)"
                                1 -> "Fee for 1 month (${activeDueMonths.first()})"
                                else -> "${MediaAndPdfUtils.formatCurrency(baseMonthlyAmount)} × $count months = ${MediaAndPdfUtils.formatCurrency(baseMonthlyAmount * count)}"
                            }
                            Text(msg)
                        },
                        singleLine = true,
                        modifier = Modifier.testTag("assign_total_input")
                    )
                    OutlinedTextField(value = discount, onValueChange = { discount = it }, label = { Text("Discount") }, singleLine = true)
                    OutlinedTextField(value = lateFee, onValueChange = { lateFee = it }, label = { Text("Late Fee") }, singleLine = true)
                    OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Due Date (YYYY-MM-DD)") }, singleLine = true)
                    DueMonthsSelector(
                        selectedMonths = selectedMonths,
                        onToggleMonth = { month ->
                            val nextMonths = if (month in selectedMonths) selectedMonths - month else selectedMonths + month
                            selectedMonths = nextMonths
                            recalculateTotal(months = nextMonths)
                        },
                        customMonthsInput = customMonthsInput,
                        onCustomMonthsChange = { nextCustom ->
                            customMonthsInput = nextCustom
                            recalculateTotal(customInput = nextCustom)
                        },
                        testTagPrefix = "admin_assign_month"
                    )
                    OutlinedTextField(value = installments, onValueChange = { installments = it }, label = { Text("Installments Count") }, singleLine = true)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedStudentsList.isNotEmpty() && title.isNotBlank(),
                onClick = {
                    val mergedMonths = mergeDueMonths(selectedMonths, customMonthsInput)
                    onConfirm(
                        selectedStudentsList,
                        title,
                        total.toLongOrNull() ?: 0L,
                        discount.toLongOrNull() ?: 0L,
                        lateFee.toLongOrNull() ?: 0L,
                        dueDate,
                        installments.toIntOrNull() ?: 1,
                        mergedMonths
                    )
                },
                modifier = Modifier.testTag("admin_assign_fee_confirm_button")
            ) {
                Text(if (selectedStudentsList.size > 1) "Assign (${selectedStudentsList.size})" else "Assign")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}


