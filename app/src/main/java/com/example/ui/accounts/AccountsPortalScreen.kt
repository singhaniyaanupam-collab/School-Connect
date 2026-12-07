package com.example.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AccountantInvite
import com.example.data.model.FeeInvoice
import com.example.data.model.FeePayment
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.repository.UiState
import com.example.ui.admin.AssignFeeInvoiceDialog
import com.example.ui.admin.VerifyPaymentDialog
import com.example.ui.admin.filterFeePaymentsByStudent
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EncodedOrRemoteImage
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LoadingSkeletonList
import com.example.ui.components.SchoolSectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.StudentAvatar
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueBright
import com.example.ui.theme.SoftOrange
import com.example.ui.viewmodel.SchoolAppState
import com.example.ui.viewmodel.SchoolViewModel
import com.example.util.MediaAndPdfUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

internal enum class AccountsTab(val label: String, val icon: ImageVector) {
    ASSIGN("Assign Fee", Icons.AutoMirrored.Rounded.ReceiptLong),
    VERIFY("Verify Fees", Icons.Rounded.VerifiedUser)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsPortalScreen(
    userProfile: UserProfile,
    accountantInvite: AccountantInvite?,
    dataState: UiState<SchoolAppState>,
    feedbackMessage: String?,
    isAdminPreview: Boolean,
    vm: SchoolViewModel,
    onExitAdminPreview: () -> Unit,
    onSignOut: () -> Unit
) {
    var activeTab by remember { mutableStateOf(AccountsTab.ASSIGN) }
    val snackbarHostState = remember { SnackbarHostState() }
    val googlePhotoUrl = remember {
        runCatching { Firebase.auth.currentUser?.photoUrl?.toString().orEmpty() }.getOrDefault("")
    }
    val appState = (dataState as? UiState.Success)?.data
    val liveInvite = appState?.liveAccountantInvite ?: accountantInvite
    val matchedAccountant = remember(appState?.accountants, userProfile.email, liveInvite?.email) {
        val lookupEmail = (liveInvite?.email?.ifBlank { userProfile.email } ?: userProfile.email).trim()
        appState?.accountants?.firstOrNull { it.email.equals(lookupEmail, ignoreCase = true) }
            ?: if (isAdminPreview) appState?.accountants?.firstOrNull() else null
    }
    val resolvedName = liveInvite?.name?.trim()?.ifBlank {
        matchedAccountant?.name?.trim()?.ifBlank { userProfile.displayName } ?: userProfile.displayName
    } ?: matchedAccountant?.name?.trim()?.ifBlank { userProfile.displayName }
        ?: userProfile.displayName.ifBlank { "Accountant" }
    val resolvedEmail = liveInvite?.email?.trim()?.ifBlank {
        matchedAccountant?.email?.trim()?.ifBlank { userProfile.email } ?: userProfile.email
    } ?: matchedAccountant?.email?.trim()?.ifBlank { userProfile.email } ?: userProfile.email
    val resolvedPhotoData = remember(liveInvite?.photoData, matchedAccountant?.photoData, googlePhotoUrl) {
        liveInvite?.photoData?.takeIf { it.isNotBlank() }
            ?: matchedAccountant?.photoData?.takeIf { it.isNotBlank() }
            ?: googlePhotoUrl
    }
    val resolvedPhone = liveInvite?.phone?.trim()?.ifBlank { matchedAccountant?.phone.orEmpty() }
        ?: matchedAccountant?.phone.orEmpty()
    val resolvedQualification = liveInvite?.qualification?.trim()?.ifBlank { matchedAccountant?.qualification.orEmpty() }
        ?: matchedAccountant?.qualification.orEmpty()
    val schoolName = appState?.settings?.schoolName?.trim()?.ifBlank { "ST. John's School" }
        ?: "ST. John's School"
    val actorRole = if (isAdminPreview) "admin" else "accountant"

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
                                .testTag("accounts_header_school_logo")
                        )
                    },
                    title = {
                        AccountsDashboardHeaderTitle(
                            schoolName = schoolName,
                            accountantName = resolvedName
                        )
                    },
                    actions = {
                        if (isAdminPreview) {
                            TextButton(
                                onClick = onExitAdminPreview,
                                modifier = Modifier.testTag("accounts_exit_preview")
                            ) {
                                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Return to Admin", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Admin")
                            }
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("accounts_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign Out")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AccountsTab.entries.forEach { tab ->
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
                                modifier = Modifier.testTag("accounts_nav_${tab.name.lowercase()}")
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
                        AccountsTab.entries.forEach { tab ->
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
                        is UiState.Error -> Box(Modifier.padding(16.dp)) {
                            ErrorBanner(dataState.message) { vm.loadSessionAndStreams() }
                        }
                        is UiState.Success -> {
                            val state = dataState.data
                            if (!isAdminPreview && liveInvite != null && !liveInvite.active) {
                                Box(Modifier.padding(16.dp)) {
                                    EmptyStateCard(
                                        "Account Deactivated",
                                        "Your Accountant access has been paused by the School Admin. Please contact the school office."
                                    )
                                }
                            } else {
                                AccountsPortalBody(
                                    activeTab = activeTab,
                                    state = state,
                                    accountantName = resolvedName,
                                    accountantEmail = resolvedEmail,
                                    accountantPhotoData = resolvedPhotoData,
                                    accountantPhone = resolvedPhone,
                                    accountantQualification = resolvedQualification,
                                    onAssignFeeInvoices = { selectedStudents, title, total, discount, lateFee, dueDate, installments, dueMonths ->
                                        vm.assignFeeInvoices(
                                            students = selectedStudents,
                                            title = title,
                                            totalAmount = total,
                                            discountAmount = discount,
                                            lateFeeAmount = lateFee,
                                            dueDate = dueDate,
                                            installmentsCount = installments,
                                            dueMonths = dueMonths,
                                            actorRole = actorRole
                                        )
                                    },
                                    onVerifyPayment = { pay, matchingInvoice, status, remarks ->
                                        vm.verifyPayment(
                                            payment = pay,
                                            invoice = matchingInvoice,
                                            status = status,
                                            remarks = remarks,
                                            actorRole = actorRole
                                        )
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
internal fun AccountsDashboardHeaderTitle(
    schoolName: String,
    accountantName: String
) {
    Column {
        Text(
            text = schoolName.ifBlank { "ST. John's School" },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = RoyalBlue,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("accounts_header_school_name")
        )
        Text(
            text = "${MediaAndPdfUtils.greetingForTimeOfDay()}, $accountantName",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("accounts_header_greeting")
        )
    }
}

@Composable
internal fun AccountantProfileHeroCard(
    accountantName: String,
    accountantEmail: String,
    photoData: String,
    phone: String,
    qualification: String
) {
    val badgeText = qualification.trim().ifBlank { "Accounts & Fee Desk" }
    val detailText = if (phone.isNotBlank()) {
        "Phone: ${phone.trim()} • Accountant: Assign Fee & Verify"
    } else {
        "Accountant: Assign Fee & Verify"
    }
    androidx.compose.material3.Surface(
        shape = MaterialTheme.shapes.large,
        color = RoyalBlue,
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("accountant_profile_hero_card")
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
                        name = accountantName.ifBlank { "Accountant" },
                        size = 64.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = accountantName.ifBlank { "Accountant" },
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (accountantEmail.isNotBlank()) {
                            Text(
                                text = accountantEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.86f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        androidx.compose.material3.Surface(
                            color = SoftOrange,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = badgeText,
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
                    text = detailText,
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
internal fun AccountsPortalBody(
    activeTab: AccountsTab,
    state: SchoolAppState,
    accountantName: String = "Accountant",
    accountantEmail: String = "",
    accountantPhotoData: String = "",
    accountantPhone: String = "",
    accountantQualification: String = "",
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
    var paymentSearchQuery by remember { mutableStateOf("") }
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
        when (activeTab) {
            AccountsTab.ASSIGN -> {
                item {
                    AccountantProfileHeroCard(
                        accountantName = accountantName,
                        accountantEmail = accountantEmail,
                        photoData = accountantPhotoData,
                        phone = accountantPhone,
                        qualification = accountantQualification
                    )
                }
                item {
                    Button(
                        onClick = { showAssignDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("accounts_assign_fee_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Assign Fee")
                    }
                }
                if (state.feeInvoices.isEmpty()) {
                    item {
                        EmptyStateCard(
                            "No Fee Invoices Yet",
                            "Tap Assign Fee above to assign class or student fee invoices."
                        )
                    }
                } else {
                    items(state.feeInvoices, key = { it.id }) { inv ->
                        SchoolSectionCard(modifier = Modifier.testTag("accounts_invoice_card_${inv.id}")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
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

            AccountsTab.VERIFY -> {
                item {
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
                                    modifier = Modifier.testTag("accounts_payments_search_clear")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear payment search")
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("accounts_payments_search_input")
                    )
                }

                if (state.feePayments.isEmpty()) {
                    item {
                        EmptyStateCard(
                            "No Payments Submitted",
                            "Parent UPI, Razorpay, and offline fee payments will appear here for verification."
                        )
                    }
                } else if (filteredPayments.isEmpty()) {
                    item {
                        EmptyStateCard(
                            "No Matching Payments",
                            "No fee payments found for \"$paymentSearchQuery\"."
                        )
                    }
                } else {
                    items(filteredPayments, key = { it.id }) { pay ->
                        SchoolSectionCard(modifier = Modifier.testTag("accounts_payment_card_${pay.id}")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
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
                                    modifier = Modifier.testTag("accounts_review_payment_${pay.id}")
                                ) {
                                    Text("Verify / Reject Payment")
                                }
                            }
                        }
                    }
                }
            }
        }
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
