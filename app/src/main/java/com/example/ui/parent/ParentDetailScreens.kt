package com.example.ui.parent

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceRecord
import com.example.data.model.ExamResult
import com.example.data.model.FeeInvoice
import com.example.data.model.FeePayment
import com.example.data.model.Homework
import com.example.data.model.SchoolClass
import com.example.data.model.Student
import com.example.ui.components.AttendanceDonutChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EncodedOrRemoteImage
import com.example.ui.components.SchoolSectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.SubjectBarChart
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.AbsentRedBg
import com.example.ui.theme.HolidayBlue
import com.example.ui.theme.HolidayBlueBg
import com.example.ui.theme.LateAmber
import com.example.ui.theme.LateAmberBg
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PresentGreenBg
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftOrange
import com.example.ui.viewmodel.SchoolAppState
import com.example.ui.viewmodel.SchoolViewModel
import com.example.util.MediaAndPdfUtils
import com.example.util.UpiPaymentHelper

@Composable
fun ParentAttendanceScreen(state: SchoolAppState, student: Student?) {
    val records = state.attendance.filter { student == null || it.studentId == student.id }
    val monthKey = MediaAndPdfUtils.currentMonthKey()
    val monthRecords = records.filter { it.monthKey == monthKey }
    val present = records.count { it.status == "present" }
    val absent = records.count { it.status == "absent" }
    val late = records.count { it.status == "late" }
    val holiday = records.count { it.status == "holiday" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SchoolSectionCard {
                Text("Attendance Overview", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AttendanceDonutChart(presentCount = present, absentCount = absent, lateCount = late)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Present Days: $present", style = MaterialTheme.typography.titleSmall, color = PresentGreen)
                        Text("Absent Days: $absent", style = MaterialTheme.typography.titleSmall, color = AbsentRed)
                        Text("Late Arrivals: $late", style = MaterialTheme.typography.titleSmall, color = LateAmber)
                        Text("Holidays: $holiday", style = MaterialTheme.typography.titleSmall, color = HolidayBlue)
                    }
                }
            }
        }

        item {
            SchoolSectionCard {
                Text("Monthly Calendar ($monthKey)", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                val byDay = monthRecords.associateBy { it.date.takeLast(2).toIntOrNull() ?: 0 }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..30).chunked(7).forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            week.forEach { day ->
                                val status = byDay[day]?.status
                                val (bg, fg) = when (status) {
                                    "present" -> PresentGreenBg to PresentGreen
                                    "absent" -> AbsentRedBg to AbsentRed
                                    "late" -> LateAmberBg to LateAmber
                                    "holiday" -> HolidayBlueBg to HolidayBlue
                                    else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(bg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("$day", color = fg, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            repeat(7 - week.size) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        if (records.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Attendance Recorded Yet",
                    message = "Daily attendance submitted by your class teacher will appear here."
                )
            }
        } else {
            items(records, key = { it.id }) { rec ->
                val markerName = resolveAttendanceMarkerName(
                    record = rec,
                    student = student,
                    classes = state.classes
                )
                SchoolSectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.date, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Marked by $markerName",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("attendance_marked_by_${rec.id}")
                            )
                            if (rec.remarks.isNotBlank()) {
                                Text(rec.remarks, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        StatusPill(rec.status.replaceFirstChar { it.uppercase() }, rec.status)
                    }
                }
            }
        }
    }
}

internal fun resolveAttendanceMarkerName(
    record: AttendanceRecord,
    student: Student?,
    classes: List<SchoolClass>
): String {
    val matchedClass = classes.firstOrNull {
        it.id == record.classId || (student != null && it.id == student.classId)
    }
    val classTeacher = student?.classTeacherName?.trim()?.takeIf { it.isNotBlank() }
        ?: matchedClass?.classTeacherName?.trim()?.takeIf { it.isNotBlank() }
    val markedName = record.markedByName.trim()
    return when {
        !classTeacher.isNullOrBlank() -> classTeacher
        markedName.isNotBlank() &&
            !markedName.equals("Staff", ignoreCase = true) &&
            !markedName.equals("Teacher", ignoreCase = true) -> markedName
        else -> "Class Teacher"
    }
}

@Composable
fun ParentNoticesScreen(state: SchoolAppState, student: Student?) {
    val context = LocalContext.current
    val notices = state.notices.filter {
        student == null || it.targetClassId == "ALL" || it.targetClassId == student.classId
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (notices.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No School Notices",
                    message = "Official circulars and class announcements will appear here."
                )
            }
        } else {
            items(notices, key = { it.id }) { notice ->
                SchoolSectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(notice.category.uppercase(), if (notice.category == "urgent") "absent" else "holiday")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (notice.pinned) {
                                Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = SoftOrange, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(notice.publishedDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(notice.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(notice.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (notice.attachmentType == "image" && notice.attachmentUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        EncodedOrRemoteImage(
                            imageData = notice.attachmentUrl,
                            contentDescription = notice.attachmentName,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(MaterialTheme.shapes.small)
                        )
                    } else if (notice.attachmentUrl.startsWith("http")) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(notice.attachmentUrl)))
                        }) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(notice.attachmentName.ifBlank { "Open Attachment" })
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Target: ${notice.targetClassName} • By ${notice.authorName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun ParentFeesScreen(state: SchoolAppState, student: Student?, vm: SchoolViewModel) {
    val context = LocalContext.current
    val invoices = state.feeInvoices.filter { student == null || it.studentId == student.id }
    val payments = state.feePayments.filter { student == null || it.studentId == student.id }

    var payTargetInvoice by remember { mutableStateOf<FeeInvoice?>(null) }
    var receiptToExport by remember { mutableStateOf<FeePayment?>(null) }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val payment = receiptToExport ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.use { os ->
                MediaAndPdfUtils.writeDocumentPdf(
                    outputStream = os,
                    title = "${state.settings.schoolName} — Official Fee Receipt",
                    subtitle = "Receipt #${payment.receiptNumber.ifBlank { payment.id.take(8) }}",
                    lines = listOf(
                        "Student Name" to payment.studentName,
                        "Amount Paid" to MediaAndPdfUtils.formatCurrency(payment.amount),
                        "Payment Method" to payment.paymentMethod.uppercase(),
                        "Reference ID" to payment.razorpayPaymentId.ifBlank { payment.razorpayOrderId },
                        "Verification Status" to payment.status.uppercase(),
                        "Issued By" to state.settings.schoolName
                    ),
                    footerNote = "Verified electronically by ST. John's School ERP."
                )
            }
        }
        receiptToExport = null
    }

    val totalDue = invoices.sumOf { (it.totalAmount - it.discountAmount + it.lateFeeAmount).coerceAtLeast(0L) }
    val totalPaid = invoices.sumOf { it.paidAmount }
    val totalPending = invoices.sumOf { it.pendingAmount }
    val pendingDueMonths = remember(invoices) { computePendingDueMonths(invoices) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SchoolSectionCard(containerColor = RoyalBlue) {
                Text("Fee Summary", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Total Fees", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                        Text(MediaAndPdfUtils.formatCurrency(totalDue), style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Column {
                        Text("Paid", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                        Text(MediaAndPdfUtils.formatCurrency(totalPaid), style = MaterialTheme.typography.titleMedium, color = Color(0xFF6EE7B7))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Pending", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                        Text(MediaAndPdfUtils.formatCurrency(totalPending), style = MaterialTheme.typography.titleMedium, color = Color(0xFFFDBA74))
                    }
                }
            }
        }

        if (pendingDueMonths.isNotEmpty() || totalPending > 0L) {
            item {
                SchoolSectionCard(modifier = Modifier.testTag("parent_fee_due_months_section")) {
                    Text("Fee Due Months", style = MaterialTheme.typography.titleMedium, color = RoyalBlue)
                    Spacer(modifier = Modifier.height(6.dp))
                    if (pendingDueMonths.isEmpty()) {
                        Text(
                            text = "Pending balance exists; contact school office if month breakdown is not tagged.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            pendingDueMonths.chunked(3).forEach { rowMonths ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowMonths.forEach { month ->
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = LateAmberBg
                                        ) {
                                            Text(
                                                text = month,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = LateAmber,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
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

        item { Text("Fee Invoices", style = MaterialTheme.typography.titleLarge) }

        if (invoices.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Fee Invoices Assigned",
                    message = "Fee structures and installment invoices assigned by the school will appear here."
                )
            }
        } else {
            items(invoices, key = { it.id }) { inv ->
                SchoolSectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(inv.title, style = MaterialTheme.typography.titleMedium)
                            Text("Due: ${inv.dueDate} • ${inv.studentName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(inv.status.uppercase(), inv.status)
                    }
                    if (inv.dueMonths.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val isUnpaid = inv.pendingAmount > 0L && !inv.status.equals("paid", ignoreCase = true)
                        Text(
                            text = if (isUnpaid) {
                                "Due Months: ${inv.dueMonths.joinToString(", ")}"
                            } else {
                                "Paid Months: ${inv.dueMonths.joinToString(", ")}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isUnpaid) SoftOrange else PresentGreen,
                            modifier = Modifier.testTag("invoice_due_months_${inv.id}")
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Paid: ${MediaAndPdfUtils.formatCurrency(inv.paidAmount)}  |  Pending: ${MediaAndPdfUtils.formatCurrency(inv.pendingAmount)}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (inv.discountAmount > 0 || inv.lateFeeAmount > 0) {
                        Text(
                            "Discount: ${MediaAndPdfUtils.formatCurrency(inv.discountAmount)} • Late Fee: ${MediaAndPdfUtils.formatCurrency(inv.lateFeeAmount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (inv.installments.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        inv.installments.forEach { inst ->
                            Text("• $inst", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (inv.pendingAmount > 0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { payTargetInvoice = inv },
                            modifier = Modifier.fillMaxWidth().testTag("pay_fee_button")
                        ) {
                            Icon(Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pay ${MediaAndPdfUtils.formatCurrency(inv.pendingAmount)} Online")
                        }
                    }
                }
            }
        }

        item { Text("Transaction History", style = MaterialTheme.typography.titleLarge) }

        if (payments.isEmpty()) {
            item {
                EmptyStateCard(title = "No Payments Yet", message = "Submitted and verified fee receipts will appear here.")
            }
        } else {
            items(payments, key = { it.id }) { pay ->
                SchoolSectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(MediaAndPdfUtils.formatCurrency(pay.amount), style = MaterialTheme.typography.titleMedium)
                            Text("${pay.paymentMethod.uppercase()} • ${pay.razorpayPaymentId.ifBlank { pay.razorpayOrderId }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (pay.receiptNumber.isNotBlank()) {
                                Text("Receipt: ${pay.receiptNumber}", style = MaterialTheme.typography.labelSmall, color = PresentGreen)
                            }
                        }
                        StatusPill(pay.status.replace("_", " ").uppercase(), pay.status)
                    }
                    if (pay.status == "verified") {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                receiptToExport = pay
                                pdfLauncher.launch("FeeReceipt_${pay.receiptNumber.ifBlank { pay.id }}.pdf")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Download PDF Receipt")
                        }
                    }
                }
            }
        }
    }

    payTargetInvoice?.let { invoice ->
        InitiateFeePaymentDialog(
            invoice = invoice,
            schoolName = state.settings.schoolName,
            schoolUpiId = state.settings.upiId,
            schoolPaymentQrData = state.settings.paymentQrData,
            studentClassFallback = student?.let { "${it.className} - ${it.section}".trim(' ', '-') }.orEmpty(),
            onDismiss = { payTargetInvoice = null },
            onSubmitPayment = { amt, method, ref ->
                vm.initiatePayment(invoice, amt, method, ref, "Initiated via ST. John's School Parent App")
                payTargetInvoice = null
            }
        )
    }
}

@Composable
internal fun InitiateFeePaymentDialog(
    invoice: FeeInvoice,
    schoolName: String,
    schoolUpiId: String,
    schoolPaymentQrData: String = "",
    studentClassFallback: String = "",
    onDismiss: () -> Unit,
    onSubmitPayment: (amount: Long, method: String, referenceId: String) -> Unit,
    onLaunchUpiIntentOverride: ((Intent) -> Unit)? = null,
    onSaveQrOverride: ((String) -> Result<String>)? = null
) {
    val context = LocalContext.current
    val windowInfo = LocalWindowInfo.current

    val effectiveClassName = remember(invoice.className, studentClassFallback) {
        invoice.className.ifBlank { studentClassFallback }
    }
    val upiNote = remember(invoice.studentName, effectiveClassName, invoice.dueMonths, invoice.title) {
        UpiPaymentHelper.buildUpiPaymentNote(
            studentName = invoice.studentName,
            className = effectiveClassName,
            dueMonths = invoice.dueMonths,
            invoiceTitle = invoice.title
        )
    }

    var amountInput by remember(invoice.id) { mutableStateOf(invoice.pendingAmount.toString()) }
    var method by remember(invoice.id) { mutableStateOf("razorpay") }
    var refInput by remember(invoice.id) { mutableStateOf("") }
    var awaitingUpiReturn by remember(invoice.id) { mutableStateOf(false) }
    var clipboardBeforeUpi by remember(invoice.id) { mutableStateOf<String?>(null) }
    var pendingUpiTxnRef by remember(invoice.id) { mutableStateOf("") }
    var qrDownloadedOnce by remember(invoice.id) { mutableStateOf(false) }
    var upiStatusMessage by remember(invoice.id) { mutableStateOf<String?>(null) }
    var upiErrorMessage by remember(invoice.id) { mutableStateOf<String?>(null) }

    fun applyCapturedReference(reference: String, statusPrefix: String) {
        val cleanRef = reference.trim()
        if (cleanRef.isBlank()) return
        UpiPaymentHelper.copyToClipboard(context, "UPI Transaction ID", cleanRef)
        refInput = cleanRef
        awaitingUpiReturn = false
        upiErrorMessage = null
        upiStatusMessage = "$statusPrefix: $cleanRef"
    }

    fun isDistinctFromSchoolUpi(candidate: String?): String? {
        val clean = candidate?.trim().orEmpty()
        if (clean.isBlank()) return null
        if (schoolUpiId.isNotBlank() && clean.equals(schoolUpiId.trim(), ignoreCase = true)) return null
        return clean
    }

    fun triggerQrDownload(): String? {
        if (schoolPaymentQrData.isBlank()) return null
        val saveResult = if (onSaveQrOverride != null) {
            onSaveQrOverride(schoolPaymentQrData)
        } else {
            UpiPaymentHelper.saveQrDataUrlToDevice(context, schoolPaymentQrData)
        }
        return saveResult.getOrNull()
    }

    fun handleUpiSelected() {
        val statusParts = mutableListOf<String>()
        if (schoolUpiId.isNotBlank()) {
            if (UpiPaymentHelper.copyToClipboard(context, "School UPI ID", schoolUpiId)) {
                statusParts += "UPI ID copied ($schoolUpiId)"
            }
        }
        if (schoolPaymentQrData.isNotBlank() && !qrDownloadedOnce) {
            val savedPath = triggerQrDownload()
            if (!savedPath.isNullOrBlank()) {
                qrDownloadedOnce = true
                statusParts += "QR Code downloaded"
            }
        }
        upiStatusMessage = if (statusParts.isNotEmpty()) {
            statusParts.joinToString(" • ")
        } else {
            null
        }
    }

    val upiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { activityResult ->
        val parsed = UpiPaymentHelper.parseUpiIntentResult(activityResult.data)
        if (parsed != null && parsed.isFailure) {
            awaitingUpiReturn = false
            upiStatusMessage = null
            upiErrorMessage = "UPI payment was cancelled or failed (${parsed.status.ifBlank { "FAILED" }})."
        } else if (parsed != null && parsed.bestReferenceId.isNotBlank()) {
            applyCapturedReference(parsed.bestReferenceId, "Transaction ID copied & auto-filled")
        } else {
            val clipRef = isDistinctFromSchoolUpi(
                UpiPaymentHelper.extractReferenceFromClipboard(
                    currentClipboard = UpiPaymentHelper.readClipboardText(context),
                    previousClipboard = clipboardBeforeUpi
                )
            )
            if (!clipRef.isNullOrBlank()) {
                applyCapturedReference(clipRef, "Copied Transaction ID auto-filled")
            } else if (activityResult.resultCode == Activity.RESULT_OK && pendingUpiTxnRef.isNotBlank()) {
                applyCapturedReference(pendingUpiTxnRef, "UPI Reference copied & auto-filled")
            }
        }
    }

    LaunchedEffect(windowInfo.isWindowFocused, awaitingUpiReturn) {
        if (windowInfo.isWindowFocused && awaitingUpiReturn) {
            val clipRef = isDistinctFromSchoolUpi(
                UpiPaymentHelper.extractReferenceFromClipboard(
                    currentClipboard = UpiPaymentHelper.readClipboardText(context),
                    previousClipboard = clipboardBeforeUpi
                )
            )
            if (!clipRef.isNullOrBlank()) {
                applyCapturedReference(clipRef, "Copied Transaction ID auto-filled")
            }
        }
    }

    fun launchUpiApp() {
        val amt = amountInput.toLongOrNull() ?: 0L
        if (amt <= 0L) {
            upiErrorMessage = "Enter a valid fee amount first."
            return
        }
        val generatedRef = UpiPaymentHelper.generateTransactionRef()
        pendingUpiTxnRef = generatedRef
        clipboardBeforeUpi = UpiPaymentHelper.readClipboardText(context)
        awaitingUpiReturn = true
        upiErrorMessage = null

        val upiUri = UpiPaymentHelper.buildUpiPaymentUri(
            upiId = schoolUpiId,
            payeeName = schoolName,
            amount = amt,
            transactionRef = generatedRef,
            note = upiNote
        )
        val upiIntent = UpiPaymentHelper.buildUpiIntent(upiUri)
        if (onLaunchUpiIntentOverride != null) {
            onLaunchUpiIntentOverride(upiIntent)
            upiStatusMessage = "Opening UPI app for ${MediaAndPdfUtils.formatCurrency(amt)}..."
            return
        }
        try {
            upiLauncher.launch(upiIntent)
            upiStatusMessage = if (schoolUpiId.isBlank()) {
                "Opening UPI app for ${MediaAndPdfUtils.formatCurrency(amt)}..."
            } else {
                "Opening UPI app for ${MediaAndPdfUtils.formatCurrency(amt)} ($schoolUpiId)..."
            }
        } catch (_: ActivityNotFoundException) {
            awaitingUpiReturn = false
            upiStatusMessage = null
            upiErrorMessage = "No UPI app installed on this device. Install GPay, PhonePe, or Paytm, or enter your UPI Transaction ID below."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Initiate Fee Payment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Payments are submitted for Admin confirmation before an official fee receipt is issued.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountInput = it.filter { ch -> ch.isDigit() }
                        upiErrorMessage = null
                    },
                    label = { Text("Amount (₹)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("payment_amount_input")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("razorpay", "upi", "offline_cash").forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = {
                                method = m
                                upiErrorMessage = null
                                if (m == "upi") {
                                    handleUpiSelected()
                                }
                            },
                            label = { Text(if (m == "upi") "UPI" else m.replace("_", " ")) },
                            modifier = Modifier.testTag("payment_method_chip_$m")
                        )
                    }
                }
                if (method == "upi") {
                    val currentAmt = amountInput.toLongOrNull() ?: 0L
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RoyalBlue.copy(alpha = 0.08f)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (schoolPaymentQrData.isNotBlank()) {
                                EncodedOrRemoteImage(
                                    imageData = schoolPaymentQrData,
                                    contentDescription = "School payment QR code",
                                    modifier = Modifier
                                        .size(160.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .testTag("parent_payment_qr_image")
                                )
                                OutlinedButton(
                                    onClick = {
                                        val savedPath = triggerQrDownload()
                                        if (!savedPath.isNullOrBlank()) {
                                            qrDownloadedOnce = true
                                            upiErrorMessage = null
                                            upiStatusMessage = "QR Code downloaded ($savedPath)"
                                        } else {
                                            upiErrorMessage = "Unable to save QR Code image."
                                        }
                                    },
                                    modifier = Modifier.testTag("download_payment_qr_button")
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Download QR Code")
                                }
                            }
                            if (schoolUpiId.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "UPI ID: $schoolUpiId",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RoyalBlue,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (UpiPaymentHelper.copyToClipboard(context, "School UPI ID", schoolUpiId)) {
                                                upiStatusMessage = "UPI ID copied: $schoolUpiId"
                                            }
                                        },
                                        modifier = Modifier.testTag("copy_school_upi_button")
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy school UPI ID", tint = RoyalBlue)
                                    }
                                }
                            }
                            Text(
                                text = "Message: $upiNote",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().testTag("upi_note_preview")
                            )
                            Button(
                                onClick = { launchUpiApp() },
                                modifier = Modifier.fillMaxWidth().testTag("open_upi_app_button")
                            ) {
                                Icon(Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (currentAmt > 0L) {
                                        "Pay ${MediaAndPdfUtils.formatCurrency(currentAmt)}"
                                    } else {
                                        "Pay via UPI App"
                                    }
                                )
                            }
                        }
                    }
                }
                if (!upiStatusMessage.isNullOrBlank()) {
                    Text(
                        text = upiStatusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = PresentGreen,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.testTag("upi_status_message")
                    )
                }
                if (!upiErrorMessage.isNullOrBlank()) {
                    Text(
                        text = upiErrorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = AbsentRed,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.testTag("upi_error_message")
                    )
                }
                OutlinedTextField(
                    value = refInput,
                    onValueChange = {
                        refInput = it
                        upiErrorMessage = null
                    },
                    label = { Text("Transaction / UPI / Cheque Reference") },
                    trailingIcon = {
                        Row {
                            IconButton(
                                onClick = {
                                    val clip = UpiPaymentHelper.readClipboardText(context)
                                    val extracted = UpiPaymentHelper.extractReferenceFromClipboard(clip)
                                    if (!extracted.isNullOrBlank()) {
                                        refInput = extracted
                                        upiErrorMessage = null
                                        upiStatusMessage = "Pasted Transaction ID: $extracted"
                                    } else {
                                        upiErrorMessage = "Clipboard does not contain a reference ID."
                                    }
                                },
                                modifier = Modifier.testTag("paste_reference_button")
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste reference from clipboard")
                            }
                            if (refInput.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        if (UpiPaymentHelper.copyToClipboard(context, "UPI Transaction ID", refInput)) {
                                            upiStatusMessage = "Transaction ID copied: ${refInput.trim()}"
                                        }
                                    },
                                    modifier = Modifier.testTag("copy_reference_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy transaction ID")
                                }
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("payment_reference_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountInput.toLongOrNull() ?: 0L
                    when {
                        amt <= 0L -> upiErrorMessage = "Enter a valid payment amount."
                        amt > invoice.pendingAmount -> upiErrorMessage = "Amount cannot exceed pending fee (${MediaAndPdfUtils.formatCurrency(invoice.pendingAmount)})."
                        method == "upi" && refInput.trim().isBlank() -> upiErrorMessage = "Complete UPI payment or paste the UPI Transaction ID before submitting."
                        else -> onSubmitPayment(amt, method, refInput.trim())
                    }
                },
                modifier = Modifier.testTag("submit_payment_button")
            ) {
                Text("Submit Payment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ParentOnlineClassesScreen(state: SchoolAppState, student: Student?, materialsOnly: Boolean = false) {
    val context = LocalContext.current
    val classes = state.onlineClasses.filter {
        student == null || it.classId == student.classId || it.classId == "ALL"
    }
    val homework = state.homework.filter {
        student == null || it.classId == student.classId || it.classId == "ALL"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!materialsOnly) {
            val liveClasses = classes.filter {
                it.meetingUrl.isNotBlank() || it.recordedVideoUrl.isNotBlank() || it.studyMaterialUrl.isBlank()
            }
            if (liveClasses.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No Online Classes Scheduled",
                        message = "Live meeting links and recorded lessons published by teachers will appear here."
                    )
                }
            } else {
                items(liveClasses, key = { it.id }) { session ->
                    SchoolSectionCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(session.subject, style = MaterialTheme.typography.labelLarge, color = SoftOrange)
                            StatusPill(session.status.uppercase(), session.status)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(session.title, style = MaterialTheme.typography.titleMedium)
                        Text("${session.scheduledDate} • ${session.startTime} - ${session.endTime} • ${session.teacherName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (session.meetingUrl.startsWith("http")) {
                                Button(onClick = {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(session.meetingUrl)))
                                }) {
                                    Text("Join Live Class")
                                }
                            }
                            if (session.recordedVideoUrl.startsWith("http")) {
                                OutlinedButton(onClick = {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(session.recordedVideoUrl)))
                                }) {
                                    Icon(Icons.Rounded.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Recording")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val materialSessions = classes.filter { it.studyMaterialUrl.isNotBlank() }
            val materialHomework = homework.filter { it.attachmentUrl.isNotBlank() }
            if (materialSessions.isEmpty() && materialHomework.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No Study Materials Uploaded",
                        message = "Notes, PDFs, and class resources uploaded by teachers will appear here."
                    )
                }
            } else {
                items(materialSessions, key = { "oc_${it.id}" }) { session ->
                    SchoolSectionCard {
                        Text(session.subject, style = MaterialTheme.typography.labelMedium, color = RoyalBlue)
                        Text(session.studyMaterialName.ifBlank { session.title }, style = MaterialTheme.typography.titleMedium)
                        if (session.studyMaterialUrl.startsWith("data:image")) {
                            Spacer(modifier = Modifier.height(8.dp))
                            EncodedOrRemoteImage(
                                imageData = session.studyMaterialUrl,
                                contentDescription = session.studyMaterialName.ifBlank { session.title },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 200.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            MediaAndPdfUtils.openAttachmentOrUrl(
                                context = context,
                                attachmentUrl = session.studyMaterialUrl,
                                attachmentName = session.studyMaterialName.ifBlank { session.title }
                            )
                        }) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Study Material")
                        }
                    }
                }
                items(materialHomework, key = { "hw_${it.id}" }) { hw ->
                    SchoolSectionCard {
                        Text(hw.subject, style = MaterialTheme.typography.labelMedium, color = SoftOrange)
                        Text(hw.attachmentName.ifBlank { hw.title }, style = MaterialTheme.typography.titleMedium)
                        if (hw.attachmentUrl.startsWith("data:image")) {
                            Spacer(modifier = Modifier.height(8.dp))
                            EncodedOrRemoteImage(
                                imageData = hw.attachmentUrl,
                                contentDescription = hw.attachmentName.ifBlank { hw.title },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 200.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            MediaAndPdfUtils.openAttachmentOrUrl(
                                context = context,
                                attachmentUrl = hw.attachmentUrl,
                                attachmentName = hw.attachmentName.ifBlank { hw.title }
                            )
                        }) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Resource")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ParentHomeworkScreen(state: SchoolAppState, student: Student?, vm: SchoolViewModel) {
    val context = LocalContext.current
    val homeworkList = state.homework.filter {
        student == null || it.classId == student.classId || it.classId == "ALL"
    }
    val submittedHwIds = state.submissions
        .filter { student == null || it.studentId == student.id }
        .map { it.homeworkId }
        .toSet()

    var filterPending by remember { mutableStateOf(true) }
    val filtered = homeworkList.filter { if (filterPending) it.id !in submittedHwIds else it.id in submittedHwIds }

    var submitTarget by remember { mutableStateOf<Homework?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(selected = filterPending, onClick = { filterPending = true }, label = { Text("Pending") })
                FilterChip(selected = !filterPending, onClick = { filterPending = false }, label = { Text("Completed") })
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = if (filterPending) "No Pending Homework" else "No Completed Submissions",
                    message = "Assignments from teachers will synchronize here."
                )
            }
        } else {
            items(filtered, key = { it.id }) { hw ->
                val submission = state.submissions.firstOrNull { it.homeworkId == hw.id && (student == null || it.studentId == student.id) }
                SchoolSectionCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(hw.subject, style = MaterialTheme.typography.labelLarge, color = RoyalBlue)
                        Text("Due: ${hw.dueDate}", style = MaterialTheme.typography.labelSmall, color = SoftOrange)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(hw.title, style = MaterialTheme.typography.titleMedium)
                    Text(hw.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (hw.attachmentUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        if (hw.attachmentUrl.startsWith("data:image")) {
                            EncodedOrRemoteImage(
                                imageData = hw.attachmentUrl,
                                contentDescription = hw.attachmentName.ifBlank { hw.title },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 180.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        OutlinedButton(onClick = {
                            MediaAndPdfUtils.openAttachmentOrUrl(
                                context = context,
                                attachmentUrl = hw.attachmentUrl,
                                attachmentName = hw.attachmentName.ifBlank { hw.title }
                            )
                        }) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(hw.attachmentName.ifBlank { "Open Attachment" })
                        }
                    }
                    if (submission != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        StatusPill(submission.status.uppercase(), submission.status)
                        if (submission.attachmentUrl.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(onClick = {
                                MediaAndPdfUtils.openAttachmentOrUrl(
                                    context = context,
                                    attachmentUrl = submission.attachmentUrl,
                                    attachmentName = submission.attachmentName.ifBlank { "Submitted_HW" }
                                )
                            }) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Submitted HW: ${submission.attachmentName.ifBlank { "Open File" }}")
                            }
                        }
                        if (submission.teacherFeedback.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Feedback: ${submission.teacherFeedback}", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (hw.allowSubmission && state.settings.homeworkSubmissionEnabled && student != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { submitTarget = hw },
                            modifier = Modifier.testTag("parent_hw_open_submit_${hw.id}")
                        ) {
                            Text("Submit Homework")
                        }
                    }
                }
            }
        }
    }

    submitTarget?.let { hw ->
        if (student != null) {
            ParentSubmitHomeworkDialog(
                homework = hw,
                onDismiss = { submitTarget = null },
                onSubmit = { notes, attName, attUrl ->
                    vm.submitHomework(hw, student, notes, attName, attUrl)
                    submitTarget = null
                }
            )
        }
    }
}

@Composable
internal fun ParentSubmitHomeworkDialog(
    homework: Homework,
    onDismiss: () -> Unit,
    onSubmit: (notes: String, attachmentName: String, attachmentUrl: String) -> Unit
) {
    val context = LocalContext.current
    var notes by remember(homework.id) { mutableStateOf("") }
    var attName by remember(homework.id) { mutableStateOf("") }
    var attUrl by remember(homework.id) { mutableStateOf("") }
    var uploadError by remember(homework.id) { mutableStateOf<String?>(null) }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            MediaAndPdfUtils.encodeAttachmentUriToDataUrl(context, uri)
                .onSuccess { (name, dataUrl) ->
                    attName = name
                    attUrl = dataUrl
                    uploadError = null
                }
                .onFailure { err ->
                    uploadError = err.localizedMessage ?: "Unable to upload selected file"
                }
        }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            MediaAndPdfUtils.encodeAttachmentUriToDataUrl(context, uri)
                .onSuccess { (name, dataUrl) ->
                    attName = name
                    attUrl = dataUrl
                    uploadError = null
                }
                .onFailure { err ->
                    uploadError = err.localizedMessage ?: "Unable to upload selected photo"
                }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Submit: ${homework.title}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Submission Notes / Answer Summary") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("parent_hw_notes_input")
                )
                Text(
                    "Upload HW (Photo / PDF):",
                    style = MaterialTheme.typography.labelMedium,
                    color = RoyalBlue
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { docPicker.launch(arrayOf("application/pdf", "image/*")) },
                        modifier = Modifier.weight(1f).testTag("parent_hw_upload_file_button")
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Upload HW")
                    }
                    OutlinedButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).testTag("parent_hw_upload_photo_button")
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Photo")
                    }
                }
                if (attUrl.isNotBlank()) {
                    Surface(shape = RoundedCornerShape(10.dp), color = PresentGreenBg) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "HW Ready: $attName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PresentGreen,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { attName = ""; attUrl = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove uploaded HW", tint = AbsentRed)
                                }
                            }
                            if (attUrl.startsWith("data:image")) {
                                EncodedOrRemoteImage(
                                    imageData = attUrl,
                                    contentDescription = "Uploaded homework preview",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 160.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                        }
                    }
                }
                if (!uploadError.isNullOrBlank()) {
                    Text(
                        text = uploadError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = AbsentRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = notes.isNotBlank() || attUrl.isNotBlank(),
                onClick = {
                    val finalNotes = notes.trim().ifBlank { "Uploaded homework: $attName" }
                    onSubmit(finalNotes, attName, attUrl)
                },
                modifier = Modifier.testTag("parent_hw_submit_button")
            ) { Text("Submit") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ParentTestsResultsScreen(state: SchoolAppState, student: Student?) {
    val context = LocalContext.current
    val exams = state.examinations.filter {
        student == null || it.classId == student.classId || it.classId == "ALL"
    }
    val publishedResults = state.examResults.filter {
        it.published && (student == null || it.studentId == student.id)
    }

    var reportToExport by remember { mutableStateOf<ExamResult?>(null) }
    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val res = reportToExport ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.use { os ->
                val lines = listOf(
                    "Student Name" to res.studentName,
                    "Class" to res.className,
                    "Examination" to res.examTitle,
                    "Total Marks" to "${res.totalObtained} / ${res.totalMaximum}",
                    "Percentage & Grade" to "${res.percentage}% (${res.grade})"
                ) + res.subjectMarks.entries.map { it.key to "${it.value} marks" }
                MediaAndPdfUtils.writeDocumentPdf(
                    outputStream = os,
                    title = "${state.settings.schoolName} — Report Card",
                    subtitle = res.examTitle,
                    lines = lines,
                    footerNote = "Official published academic transcript • ST. John's School"
                )
            }
        }
        reportToExport = null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Text("Examination Timetable", style = MaterialTheme.typography.titleLarge) }
        if (exams.isEmpty()) {
            item {
                EmptyStateCard(title = "No Examinations Scheduled", message = "Upcoming exam schedules will appear here.")
            }
        } else {
            items(exams, key = { it.id }) { exam ->
                SchoolSectionCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(exam.title, style = MaterialTheme.typography.titleMedium)
                        StatusPill(if (exam.published) "PUBLISHED" else "SCHEDULED", if (exam.published) "published" else "holiday")
                    }
                    Text("${exam.startDate} to ${exam.endDate.ifBlank { exam.startDate }} • Max ${exam.maxMarksPerSubject}/subject", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (exam.examSchedule.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        exam.examSchedule.forEach { slot ->
                            Text("• $slot", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        item { Text("Published Report Cards", style = MaterialTheme.typography.titleLarge) }
        if (publishedResults.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Published Results Yet",
                    message = "Results remain strictly hidden until officially published by School Administration."
                )
            }
        } else {
            items(publishedResults, key = { it.id }) { res ->
                val maxPerSub = exams.firstOrNull { it.id == res.examId }?.maxMarksPerSubject ?: 100L
                SchoolSectionCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(res.examTitle, style = MaterialTheme.typography.titleMedium)
                            Text("${res.studentName} • ${res.totalObtained}/${res.totalMaximum}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(color = PresentGreenBg, shape = CircleShape) {
                            Text(
                                "${res.percentage}% (${res.grade})",
                                color = PresentGreen,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    SubjectBarChart(subjectMarks = res.subjectMarks, maxMarksPerSubject = maxPerSub)
                    if (res.remarks.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Teacher Remarks: ${res.remarks}", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            reportToExport = res
                            pdfLauncher.launch("ReportCard_${res.studentName}_${res.examTitle}.pdf")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download PDF Report Card")
                    }
                }
            }
        }
    }
}

@Composable
fun ParentTransportScreen(state: SchoolAppState, student: Student?) {
    val context = LocalContext.current
    val assignedRoute = state.transportRoutes.firstOrNull { it.id == student?.busRouteId }
    val routesToShow = if (assignedRoute != null) listOf(assignedRoute) else emptyList()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (routesToShow.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Transport Routes Configured",
                    message = "Assigned bus routes, stops, and driver details will appear here.",
                    icon = Icons.Rounded.DirectionsBus
                )
            }
        } else {
            items(routesToShow, key = { it.id }) { route ->
                val bus = state.buses.firstOrNull { it.id == route.busId }
                SchoolSectionCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Bus ${route.busNumber} • ${route.routeName}", style = MaterialTheme.typography.titleMedium)
                            Text("Drop Timings: ${route.dropTimings}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (student?.busStopName?.isNotBlank() == true) {
                            StatusPill("Stop: ${student.busStopName}", "published")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Driver: ${route.driverName} (${route.driverPhone})", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    route.pickupPoints.forEach { stop ->
                        Text("• $stop", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${route.driverPhone}")))
                        }) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Call Driver")
                        }
                        if (bus?.gpsActive == true && bus.currentLat != null && bus.currentLng != null) {
                            Button(onClick = {
                                val geo = Uri.parse("geo:${bus.currentLat},${bus.currentLng}?q=${bus.currentLat},${bus.currentLng}(Bus+${bus.busNumber})")
                                context.startActivity(Intent(Intent.ACTION_VIEW, geo))
                            }) {
                                Icon(Icons.Rounded.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open Live GPS")
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.GpsOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Live GPS hardware not linked", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ParentTimetableAndLeaveScreen(
    state: SchoolAppState,
    student: Student?,
    vm: SchoolViewModel,
    showLeaveScreen: Boolean
) {
    val context = LocalContext.current
    if (!showLeaveScreen) {
        val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
        var selectedDay by remember { mutableStateOf("Monday") }
        val daySchedules = state.timetables.filter {
            (student == null || it.classId == student.classId) && it.dayOfWeek == selectedDay
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ParentTimetableDaysRow(
                    days = days,
                    selectedDay = selectedDay,
                    onSelectDay = { selectedDay = it }
                )
            }
            if (daySchedules.isEmpty()) {
                item {
                    EmptyStateCard(title = "No Timetable for $selectedDay", message = "Class period timings will appear once configured.")
                }
            } else {
                items(daySchedules, key = { it.id }) { tt ->
                    SchoolSectionCard {
                        Text("${tt.className} — ${tt.dayOfWeek}", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        tt.periods.forEachIndexed { idx, p ->
                            Text("${idx + 1}. $p", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp))
                        }
                    }
                }
            }
        }
    } else {
        val myLeaves = state.leaves.filter { student == null || it.studentId == student.id }
        var fromDate by remember { mutableStateOf(MediaAndPdfUtils.todayDateString()) }
        var toDate by remember { mutableStateOf(MediaAndPdfUtils.todayDateString()) }
        var reason by remember { mutableStateOf("") }
        var attName by remember { mutableStateOf("") }
        var attUrl by remember { mutableStateOf("") }
        var uploadError by remember { mutableStateOf<String?>(null) }

        val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                MediaAndPdfUtils.encodeAttachmentUriToDataUrl(context, uri)
                    .onSuccess { (name, dataUrl) ->
                        attName = name
                        attUrl = dataUrl
                        uploadError = null
                    }
                    .onFailure { err ->
                        uploadError = err.localizedMessage ?: "Unable to read selected file"
                    }
            }
        }
        val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                MediaAndPdfUtils.encodeAttachmentUriToDataUrl(context, uri)
                    .onSuccess { (name, dataUrl) ->
                        attName = name
                        attUrl = dataUrl
                        uploadError = null
                    }
                    .onFailure { err ->
                        uploadError = err.localizedMessage ?: "Unable to read selected photo"
                    }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (student != null) {
                item {
                    SchoolSectionCard {
                        Text("Apply for Leave (${student.fullName})", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = fromDate, onValueChange = { fromDate = it }, label = { Text("From (YYYY-MM-DD)") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = toDate, onValueChange = { toDate = it }, label = { Text("To (YYYY-MM-DD)") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text("Reason for Leave") },
                            modifier = Modifier.fillMaxWidth().testTag("parent_leave_reason_input"),
                            minLines = 2
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Upload Supporting PDF / Photo (Optional):",
                            style = MaterialTheme.typography.labelMedium,
                            color = RoyalBlue
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { docPicker.launch(arrayOf("application/pdf", "image/*")) },
                                modifier = Modifier.weight(1f).testTag("parent_leave_upload_file_button")
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Upload PDF")
                            }
                            OutlinedButton(
                                onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.weight(1f).testTag("parent_leave_upload_photo_button")
                            ) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Photo")
                            }
                        }
                        if (attUrl.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(shape = RoundedCornerShape(10.dp), color = PresentGreenBg) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "Ready: $attName",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PresentGreen,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = { attName = ""; attUrl = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove leave attachment", tint = AbsentRed)
                                        }
                                    }
                                    if (attUrl.startsWith("data:image")) {
                                        EncodedOrRemoteImage(
                                            imageData = attUrl,
                                            contentDescription = "Leave attachment preview",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 160.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                    }
                                }
                            }
                        }
                        if (!uploadError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = uploadError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = AbsentRed
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            enabled = reason.trim().length >= 3,
                            onClick = {
                                if (reason.trim().length >= 3) {
                                    vm.submitLeave(student, student.parentName, fromDate, toDate, reason, attName, attUrl)
                                    reason = ""
                                    attName = ""
                                    attUrl = ""
                                    uploadError = null
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("parent_leave_submit_button")
                        ) { Text("Submit Leave Application") }
                    }
                }
            }
            if (myLeaves.isEmpty()) {
                item {
                    EmptyStateCard(title = "No Leave Applications", message = "Submitted leave requests and approval status will appear here.")
                }
            } else {
                items(myLeaves, key = { it.id }) { leave ->
                    SchoolSectionCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${leave.fromDate} → ${leave.toDate}", style = MaterialTheme.typography.titleSmall)
                            StatusPill(leave.status.uppercase(), leave.status)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(leave.reason, style = MaterialTheme.typography.bodyMedium)
                        if (leave.attachmentUrl.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            if (leave.attachmentUrl.startsWith("data:image")) {
                                EncodedOrRemoteImage(
                                    imageData = leave.attachmentUrl,
                                    contentDescription = leave.attachmentName.ifBlank { "Leave attachment" },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 180.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            OutlinedButton(onClick = {
                                MediaAndPdfUtils.openAttachmentOrUrl(
                                    context = context,
                                    attachmentUrl = leave.attachmentUrl,
                                    attachmentName = leave.attachmentName.ifBlank { "leave_attachment" }
                                )
                            }) {
                                Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(leave.attachmentName.ifBlank { "Open Attachment" })
                            }
                        } else if (leave.attachmentName.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Attachment: ${leave.attachmentName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = RoyalBlue
                            )
                        }
                        if (leave.reviewerNote.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Reviewer Note: ${leave.reviewerNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ParentEventsAndContactScreen(state: SchoolAppState, showContactOnly: Boolean) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showContactOnly) {
            item {
                SchoolSectionCard {
                    Text(state.settings.schoolName, style = MaterialTheme.typography.titleLarge)
                    Text(state.settings.tagline, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(12.dp))
                    if (state.settings.address.isNotBlank()) Text("Address: ${state.settings.address}", style = MaterialTheme.typography.bodyMedium)
                    if (state.settings.contactPhone.isNotBlank()) Text("Phone: ${state.settings.contactPhone}", style = MaterialTheme.typography.bodyMedium)
                    if (state.settings.contactEmail.isNotBlank()) Text("Email: ${state.settings.contactEmail}", style = MaterialTheme.typography.bodyMedium)
                    if (state.settings.website.isNotBlank()) Text("Website: ${state.settings.website}", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(12.dp))
                    if (state.settings.contactPhone.isNotBlank()) {
                        Button(onClick = {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${state.settings.contactPhone}")))
                        }) {
                            Icon(Icons.Rounded.Call, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Call School Office")
                        }
                    }
                }
            }
        } else {
            if (state.events.isEmpty()) {
                item {
                    EmptyStateCard(title = "No Upcoming Events", message = "School calendar events and holidays will appear here.", icon = Icons.Rounded.Event)
                }
            } else {
                items(state.events, key = { it.id }) { ev ->
                    SchoolSectionCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(ev.title, style = MaterialTheme.typography.titleMedium)
                            StatusPill(ev.category.uppercase(), "holiday")
                        }
                        Text("${ev.eventDate} • ${ev.timeRange} • ${ev.location}", style = MaterialTheme.typography.bodySmall, color = SoftOrange)
                        if (ev.description.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(ev.description, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ParentTimetableDaysRow(
    days: List<String>,
    selectedDay: String,
    onSelectDay: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("timetable_days_row"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        days.forEach { day ->
            FilterChip(
                selected = selectedDay == day,
                onClick = { onSelectDay(day) },
                label = {
                    Text(
                        text = day.take(3),
                        maxLines = 1,
                        softWrap = false
                    )
                },
                modifier = Modifier.testTag("timetable_day_${day.take(3).lowercase()}")
            )
        }
    }
}

internal fun computePendingDueMonths(invoices: List<FeeInvoice>): List<String> {
    val monthOrder = MediaAndPdfUtils.ACADEMIC_FEE_MONTHS
    val distinct = invoices
        .filter { it.pendingAmount > 0L && !it.status.equals("paid", ignoreCase = true) }
        .flatMap { it.dueMonths }
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
    val standard = monthOrder.filter { m -> distinct.any { it.equals(m, ignoreCase = true) } }
    val extras = distinct.filter { d -> monthOrder.none { it.equals(d, ignoreCase = true) } }
    return standard + extras
}


