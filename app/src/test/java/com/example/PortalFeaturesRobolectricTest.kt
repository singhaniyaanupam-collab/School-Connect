package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEditable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.data.model.Accountant
import com.example.data.model.AttendanceRecord
import com.example.data.model.FeeInvoice
import com.example.data.model.FeePayment
import com.example.data.model.FeeStructure
import com.example.data.model.Homework
import com.example.data.model.HomeworkSubmission
import com.example.data.model.LeaveApplication
import com.example.data.model.OnlineClass
import com.example.data.model.ParentLinkRequest
import com.example.data.model.SchoolClass
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.ui.accounts.AccountantProfileHeroCard
import com.example.ui.accounts.AccountsDashboardHeaderTitle
import com.example.ui.accounts.AccountsPortalBody
import com.example.ui.accounts.AccountsTab
import com.example.ui.admin.AdminAccountantsBody
import com.example.ui.admin.AdminFinanceContentBody
import com.example.ui.admin.AssignFeeInvoiceDialog
import com.example.ui.admin.DueMonthsSelector
import com.example.ui.admin.ParentLinkRequestCard
import com.example.ui.admin.findMatchingFeeStructureForClass
import com.example.ui.admin.mergeDueMonths
import com.example.ui.admin.studentsForSelectedClass
import android.content.Intent
import com.example.ui.parent.InitiateFeePaymentDialog
import com.example.ui.parent.ParentProfileTab
import com.example.ui.parent.ParentSubmitHomeworkDialog
import com.example.ui.parent.StudentProfileHeroCard
import com.example.ui.parent.computePendingDueMonths
import com.example.ui.teacher.TeacherAcademicsBody
import com.example.ui.teacher.TeacherAssignHomeworkDialog
import com.example.ui.teacher.TeacherAttendanceContent
import com.example.ui.teacher.TeacherLeavesBody
import com.example.ui.teacher.TeacherSubmissionDetailDialog
import com.example.ui.teacher.TeacherUploadStudyMaterialDialog
import com.example.ui.theme.SchoolConnectTheme
import com.example.ui.viewmodel.SchoolAppState
import com.example.util.MediaAndPdfUtils
import com.example.util.UpiPaymentHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PortalFeaturesRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `computePendingDueMonths returns only unpaid invoice months and Admin DueMonthsSelector works`() {
        val invoices = listOf(
            FeeInvoice(
                id = "inv_paid",
                title = "April Fee",
                totalAmount = 3000L,
                paidAmount = 3000L,
                pendingAmount = 0L,
                status = "paid",
                dueMonths = listOf("April")
            ),
            FeeInvoice(
                id = "inv_partial",
                title = "Q2 Fee",
                totalAmount = 6000L,
                paidAmount = 2000L,
                pendingAmount = 4000L,
                status = "partial",
                dueMonths = listOf("May", "June")
            ),
            FeeInvoice(
                id = "inv_pending",
                title = "July Fee",
                totalAmount = 3000L,
                paidAmount = 0L,
                pendingAmount = 3000L,
                status = "pending",
                dueMonths = listOf("June", "July")
            )
        )

        assertEquals(listOf("May", "June", "July"), computePendingDueMonths(invoices))
        assertEquals(
            listOf("April", "May", "Exam Fee May"),
            mergeDueMonths(setOf("May", "April"), "Exam Fee May, May")
        )

        var selected by mutableStateOf(setOf<String>())
        var custom by mutableStateOf("")
        composeTestRule.setContent {
            SchoolConnectTheme {
                DueMonthsSelector(
                    selectedMonths = selected,
                    onToggleMonth = { m ->
                        selected = if (m in selected) selected - m else selected + m
                    },
                    customMonthsInput = custom,
                    onCustomMonthsChange = { custom = it },
                    testTagPrefix = "test_month"
                )
            }
        }
        composeTestRule.onNodeWithTag("test_month_april").performClick()
        composeTestRule.onNodeWithTag("test_month_may").performClick()
        composeTestRule.onNodeWithTag("test_month_custom_input").performTextInput("Aug 2026")
        composeTestRule.waitForIdle()
        assertEquals(listOf("April", "May", "Aug 2026"), mergeDueMonths(selected, custom))
    }

    @Test
    fun `StudentProfileHeroCard displays admissionDate and aadharNumber`() {
        val student = Student(
            id = "stu_1",
            admissionNumber = "ADM-101",
            admissionDate = "2024-04-02",
            aadharNumber = "1234 5678 9012",
            fullName = "Aarav Sharma",
            className = "Grade 6",
            section = "A",
            rollNumber = "12",
            parentName = "Rajesh Sharma",
            parentPhone = "+919876543210"
        )

        composeTestRule.setContent {
            SchoolConnectTheme {
                StudentProfileHeroCard(student = student)
            }
        }
        composeTestRule.onNodeWithTag("student_hero_admission_date").assertIsDisplayed()
        composeTestRule.onNodeWithText("2024-04-02").assertIsDisplayed()
        composeTestRule.onNodeWithTag("student_hero_aadhar_number").assertIsDisplayed()
        composeTestRule.onNodeWithText("1234 5678 9012").assertIsDisplayed()
    }

    @Test
    fun `ParentProfileTab disables parent name and mobile editing and displays student admissionDate and aadharNumber`() {
        val student = Student(
            id = "stu_1",
            admissionNumber = "ADM-101",
            admissionDate = "2024-04-02",
            aadharNumber = "1234 5678 9012",
            fullName = "Aarav Sharma",
            className = "Grade 6",
            section = "A",
            rollNumber = "12",
            parentName = "Rajesh Sharma",
            parentPhone = "+919876543210"
        )
        val profile = UserProfile(
            userId = "p_uid_1",
            email = "parent@example.com",
            displayName = "Rajesh Sharma",
            phoneNumber = "+919876543210",
            role = "parent"
        )

        composeTestRule.setContent {
            SchoolConnectTheme {
                ParentProfileTab(
                    userProfile = profile,
                    resolvedParentName = "Rajesh Sharma",
                    selectedStudent = student,
                    state = SchoolAppState(students = listOf(student)),
                    onRequestLinkChild = {},
                    onSignOut = {}
                )
            }
        }

        // Verify ParentProfileTab contains ZERO editable fields and NO Save Profile button
        composeTestRule.onAllNodes(isEditable()).assertCountEquals(0)
        composeTestRule.onNodeWithText("Save Profile").assertDoesNotExist()
        composeTestRule.onNodeWithTag("parent_profile_readonly_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("+919876543210").assertIsDisplayed()
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("linked_student_details_stu_1"))
        composeTestRule.onNodeWithTag("linked_student_details_stu_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("  Admission Date: 2024-04-02 • Aadhar No.: 1234 5678 9012")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `TeacherAttendanceContent locks already marked student on that day and emits Attendance has been marked`() {
        val today = MediaAndPdfUtils.todayDateString()
        val cls = SchoolClass(id = "cls_6a", name = "Grade 6", section = "A", classTeacherName = "Ms. Rao")
        val markedStudent = Student(id = "stu_marked", fullName = "Aarav Sharma", classId = "cls_6a", rollNumber = "1")
        val unmarkedStudent = Student(id = "stu_open", fullName = "Diya Verma", classId = "cls_6a", rollNumber = "2")
        val existingAttendance = AttendanceRecord(
            id = "stu_marked_$today",
            studentId = "stu_marked",
            studentName = "Aarav Sharma",
            classId = "cls_6a",
            date = today,
            status = "present"
        )

        val shownMessages = mutableListOf<String>()
        var submittedStudentIds: List<String> = emptyList()

        composeTestRule.setContent {
            SchoolConnectTheme {
                TeacherAttendanceContent(
                    myClasses = listOf(cls),
                    myStudents = listOf(markedStudent, unmarkedStudent),
                    attendanceRecords = listOf(existingAttendance),
                    userProfile = UserProfile(userId = "t_1", displayName = "Ms. Rao", role = "teacher"),
                    invite = null,
                    onShowMessage = { shownMessages.add(it) },
                    onSubmitAttendance = { students, _, _, _, _ ->
                        submittedStudentIds = students.map { it.id }
                    }
                )
            }
        }

        // Marked student shows lock message and cannot be switched from present to absent
        composeTestRule.onNodeWithTag("attendance_locked_notice_stu_marked").assertIsDisplayed()
        composeTestRule.onNodeWithTag("attendance_chip_stu_marked_present").assertIsSelected()
        composeTestRule.onNodeWithTag("attendance_chip_stu_marked_absent")
            .assertIsNotSelected()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("attendance_chip_stu_marked_present").assertIsSelected()
        composeTestRule.onNodeWithTag("attendance_chip_stu_marked_absent").assertIsNotSelected()
        assertTrue(
            "Expected 'Attendance has been marked' message when tapping locked student chip",
            shownMessages.lastOrNull() == "Attendance has been marked"
        )

        // Unmarked student can be toggled and submitted alone
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("teacher_attendance_card_stu_open"))
        composeTestRule.onNodeWithTag("attendance_chip_stu_open_absent")
            .performScrollTo()
            .performClick()
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("teacher_submit_attendance_button"))
        composeTestRule.onNodeWithTag("teacher_submit_attendance_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("stu_open"), submittedStudentIds)
    }

    @Test
    fun `TeacherAttendanceContent blocks submit when all students already have attendance marked`() {
        val today = MediaAndPdfUtils.todayDateString()
        val cls = SchoolClass(id = "cls_6a", name = "Grade 6", section = "A")
        val stu = Student(id = "stu_1", fullName = "Aarav Sharma", classId = "cls_6a", rollNumber = "1")
        val existingAttendance = AttendanceRecord(
            id = "stu_1_$today",
            studentId = "stu_1",
            studentName = "Aarav Sharma",
            classId = "cls_6a",
            date = today,
            status = "absent"
        )
        val shownMessages = mutableListOf<String>()
        var submitted = false

        composeTestRule.setContent {
            SchoolConnectTheme {
                TeacherAttendanceContent(
                    myClasses = listOf(cls),
                    myStudents = listOf(stu),
                    attendanceRecords = listOf(existingAttendance),
                    userProfile = UserProfile(userId = "t_1", displayName = "Ms. Rao", role = "teacher"),
                    invite = null,
                    onShowMessage = { shownMessages.add(it) },
                    onSubmitAttendance = { _, _, _, _, _ -> submitted = true }
                )
            }
        }

        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("teacher_submit_attendance_button"))
        composeTestRule.onNodeWithTag("teacher_submit_attendance_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(false, submitted)
        assertEquals("Attendance has been marked", shownMessages.lastOrNull())
    }

    @Test
    fun `AssignFeeInvoiceDialog selects class students, updates matching class FeeStructure, and supports manual deselect`() {
        val cls6 = SchoolClass(id = "cls_6a", name = "Grade 6", section = "A")
        val cls7 = SchoolClass(id = "cls_7a", name = "Grade 7", section = "A")
        val stu6a = Student(id = "stu_6a_1", admissionNumber = "A1", fullName = "Aarav", classId = "cls_6a", className = "Grade 6", section = "A", rollNumber = "1")
        val stu6b = Student(id = "stu_6a_2", admissionNumber = "A2", fullName = "Ananya", classId = "cls_6a", className = "Grade 6", section = "A", rollNumber = "2")
        val stu7a = Student(id = "stu_7a_1", admissionNumber = "B1", fullName = "Kabir", classId = "cls_7a", className = "Grade 7", section = "A", rollNumber = "1")
        val stu7b = Student(id = "stu_7a_2", admissionNumber = "B2", fullName = "Meera", classId = "cls_7a", className = "Grade 7", section = "A", rollNumber = "2")

        val fs6 = FeeStructure(id = "fs_6", title = "Grade 6 Quarterly", classId = "cls_6a", className = "Grade 6 - A", totalAmount = 12000L, dueDate = "2026-07-10", installmentsCount = 2L)
        val fs7 = FeeStructure(id = "fs_7", title = "Grade 7 Quarterly", classId = "cls_7a", className = "Grade 7 - A", totalAmount = 18500L, dueDate = "2026-08-15", installmentsCount = 3L)

        assertEquals(listOf(stu7a, stu7b), studentsForSelectedClass(listOf(stu6a, stu6b, stu7a, stu7b), listOf(cls6, cls7), "cls_7a"))
        assertEquals(fs7, findMatchingFeeStructureForClass(listOf(fs6, fs7), listOf(cls6, cls7), "cls_7a"))

        var assignedIds: List<String> = emptyList()
        var assignedTitle = ""
        var assignedTotal = 0L
        var assignedMonths: List<String> = emptyList()

        composeTestRule.setContent {
            SchoolConnectTheme {
                AssignFeeInvoiceDialog(
                    students = listOf(stu6a, stu6b, stu7a, stu7b),
                    classes = listOf(cls6, cls7),
                    feeStructures = listOf(fs6, fs7),
                    onDismiss = {},
                    onConfirm = { selectedStudents, title, total, _, _, _, _, dueMonths ->
                        assignedIds = selectedStudents.map { it.id }
                        assignedTitle = title
                        assignedTotal = total
                        assignedMonths = dueMonths
                    }
                )
            }
        }

        // Default class (Grade 6 - A) auto-selects its 2 students and fs_6
        composeTestRule.onNodeWithText("2. Students (2/2 selected):").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Fee Structure Applied: Grade 6 Quarterly (Grade 6 - A)")
            .performScrollTo()
            .assertIsDisplayed()

        // Switching to Grade 7 - A auto-selects Grade 7 students and auto-updates FeeStructure to fs_7
        composeTestRule.onNodeWithTag("assign_class_chip_cls_7a").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Fee Structure Applied: Grade 7 Quarterly (Grade 7 - A)")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("2. Students (2/2 selected):").performScrollTo().assertIsDisplayed()

        // Manually deselect stu_7a_1 (Kabir) so only Meera remains selected
        composeTestRule.onNodeWithTag("assign_student_toggle_stu_7a_1").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2. Students (1/2 selected):").assertIsDisplayed()

        // Select July month only in Assign Fee Invoice dialog
        composeTestRule.onNodeWithTag("admin_assign_month_custom_input").performScrollTo()
        composeTestRule.onNodeWithTag("admin_assign_month_july").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_assign_month_july").assertIsSelected()
        composeTestRule.onNodeWithTag("admin_assign_fee_confirm_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("stu_7a_2"), assignedIds)
        assertEquals("Grade 7 Quarterly", assignedTitle)
        assertEquals(18500L, assignedTotal)
        assertEquals(listOf("July"), assignedMonths)
    }

    @Test
    fun `AdminFinanceContentBody isolates Assign Fee and New Structure per tab and searches Verify Payments by student name`() {
        val payAarav = FeePayment(
            id = "pay_1",
            invoiceId = "inv_1",
            studentId = "stu_1",
            studentName = "Aarav Sharma",
            amount = 12000L,
            paymentMethod = "upi",
            status = "pending_verification"
        )
        val payMeera = FeePayment(
            id = "pay_2",
            invoiceId = "inv_2",
            studentId = "stu_2",
            studentName = "Meera Nair",
            amount = 15000L,
            paymentMethod = "razorpay",
            status = "pending_verification"
        )
        val state = SchoolAppState(feePayments = listOf(payAarav, payMeera))

        composeTestRule.setContent {
            SchoolConnectTheme {
                AdminFinanceContentBody(
                    state = state,
                    onExportCsv = {},
                    onSaveFeeStructure = {},
                    onDeleteFeeStructure = {},
                    onAssignFeeInvoices = { _, _, _, _, _, _, _, _ -> },
                    onVerifyPayment = { _, _, _, _ -> }
                )
            }
        }

        // 1. Invoices & Assign shows ONLY Assign Fee (not New Structure)
        composeTestRule.onNodeWithTag("admin_assign_fee_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_add_fee_structure_button").assertDoesNotExist()

        // 2. Verify Payments shows NEITHER Assign Fee NOR New Structure, and filters by student name
        composeTestRule.onNodeWithTag("admin_fin_payments").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_assign_fee_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("admin_add_fee_structure_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("admin_payments_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_payment_card_pay_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_payment_card_pay_2").assertIsDisplayed()

        composeTestRule.onNodeWithTag("admin_payments_search_input").performTextInput("Meera")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_payment_card_pay_1").assertDoesNotExist()
        composeTestRule.onNodeWithTag("admin_payment_card_pay_2").assertIsDisplayed()

        // 3. Fee Structures shows ONLY New Structure (not Assign Fee)
        composeTestRule.onNodeWithTag("admin_fin_structures").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_add_fee_structure_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_assign_fee_button").assertDoesNotExist()
    }

    @Test
    fun `ParentLinkRequestCard shows Approve & Link and cross Decline button side by side`() {
        val req = ParentLinkRequest(
            id = "req_1",
            parentUid = "p_1",
            parentName = "Rajesh Sharma",
            parentEmail = "rajesh@example.com",
            parentPhone = "9876543210",
            admissionNumber = "ADM-101",
            status = "pending"
        )
        val stu = Student(id = "stu_1", admissionNumber = "ADM-101", fullName = "Aarav")
        var declined = false
        var approved = false

        composeTestRule.setContent {
            SchoolConnectTheme {
                ParentLinkRequestCard(
                    req = req,
                    exactMatch = stu,
                    onApproveExact = { approved = true },
                    onManualSelect = {},
                    onDecline = { declined = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("approve_link_req_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Approve & Link to Aarav").assertIsDisplayed()
        composeTestRule.onNodeWithTag("decline_link_req_1")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(false, approved)
        assertEquals(true, declined)
    }

    @Test
    fun `months are ordered January to December and selecting 2 months doubles fee total in AssignFeeInvoiceDialog`() {
        assertEquals(
            listOf(
                "January", "February", "March", "April", "May", "June",
                "July", "August", "September", "October", "November", "December"
            ),
            MediaAndPdfUtils.ACADEMIC_FEE_MONTHS
        )
        assertEquals(
            listOf("January", "February", "December", "Exam Special"),
            computePendingDueMonths(
                listOf(
                    FeeInvoice(id = "i1", pendingAmount = 4000L, status = "pending", dueMonths = listOf("December", "February")),
                    FeeInvoice(id = "i2", pendingAmount = 2000L, status = "pending", dueMonths = listOf("Exam Special", "January"))
                )
            )
        )

        val cls = SchoolClass(id = "cls_5a", name = "Grade 5", section = "A")
        val stu = Student(id = "stu_5a_1", admissionNumber = "A1", fullName = "Rohan", classId = "cls_5a", className = "Grade 5", section = "A", rollNumber = "1")
        val fs = FeeStructure(id = "fs_5", title = "Grade 5 Monthly", classId = "cls_5a", className = "Grade 5 - A", totalAmount = 2000L, dueDate = "2026-02-10", installmentsCount = 1L)

        var assignedTotal = 0L
        var assignedMonths: List<String> = emptyList()

        composeTestRule.setContent {
            SchoolConnectTheme {
                AssignFeeInvoiceDialog(
                    students = listOf(stu),
                    classes = listOf(cls),
                    feeStructures = listOf(fs),
                    onDismiss = {},
                    onConfirm = { _, _, total, _, _, _, _, dueMonths ->
                        assignedTotal = total
                        assignedMonths = dueMonths
                    }
                )
            }
        }

        // Scroll to month selector and pick January + February (2 months)
        composeTestRule.onNodeWithTag("admin_assign_month_custom_input").performScrollTo()
        composeTestRule.onNodeWithTag("admin_assign_month_january").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_assign_month_february").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Total Amount should automatically double from 2000 to 4000
        composeTestRule.onNodeWithTag("assign_total_input").performScrollTo()
        composeTestRule.onNodeWithText("4000").assertIsDisplayed()

        // Selecting March makes it 3 months -> 6000, then deselecting March returns to 4000
        composeTestRule.onNodeWithTag("admin_assign_month_custom_input").performScrollTo()
        composeTestRule.onNodeWithTag("admin_assign_month_march").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_assign_month_march").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("admin_assign_fee_confirm_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(4000L, assignedTotal)
        assertEquals(listOf("January", "February"), assignedMonths)
    }

    @Test
    fun `UpiPaymentHelper builds prefilled UPI URI, parses intent results, and extracts clipboard reference`() {
        val uri = UpiPaymentHelper.buildUpiPaymentUri(
            upiId = "school@okaxis",
            payeeName = "SchoolConnect Academy",
            amount = 4000L,
            transactionRef = "SC123456",
            note = "Fee: Q1 Tuition"
        )
        assertEquals("upi", uri.scheme)
        assertEquals("pay", uri.host)
        assertEquals("school@okaxis", uri.getQueryParameter("pa"))
        assertEquals("4000.00", uri.getQueryParameter("am"))
        assertEquals("INR", uri.getQueryParameter("cu"))
        assertEquals("SC123456", uri.getQueryParameter("tr"))

        val successIntent = Intent().putExtra(
            "response",
            "txnId=UPI99887766&responseCode=00&Status=SUCCESS&txnRef=SC123456"
        )
        val parsed = UpiPaymentHelper.parseUpiIntentResult(successIntent)
        assertEquals("UPI99887766", parsed?.bestReferenceId)
        assertEquals(false, parsed?.isFailure)

        val failedIntent = Intent().putExtra("response", "Status=FAILURE&responseCode=ZM")
        assertEquals(true, UpiPaymentHelper.parseUpiIntentResult(failedIntent)?.isFailure)

        assertEquals(
            "432198765432",
            UpiPaymentHelper.extractReferenceFromClipboard("UPI transaction ID\n432198765432", "oldClip")
        )
        assertEquals(
            "T241123009988",
            UpiPaymentHelper.extractReferenceFromClipboard("Transaction ID: T241123009988", null)
        )
        assertNull(UpiPaymentHelper.extractReferenceFromClipboard("sameText", "sameText"))
        assertEquals(
            "Aarav Sharma (Grade 6 - A) - 2 Months Fee (Jan, Feb)",
            UpiPaymentHelper.buildUpiPaymentNote(
                studentName = "Aarav Sharma",
                className = "Grade 6 - A",
                dueMonths = listOf("January", "February"),
                invoiceTitle = "Tuition Fee"
            )
        )
    }

    @Test
    fun `InitiateFeePaymentDialog copies UPI ID and downloads QR on UPI select, then Pay launches prefilled UPI intent with student class and months message`() {
        val invoice = FeeInvoice(
            id = "inv_upi_1",
            studentId = "stu_1",
            studentName = "Aarav Sharma",
            className = "Grade 6 - A",
            title = "Jan-Feb Tuition",
            totalAmount = 4000L,
            pendingAmount = 4000L,
            dueMonths = listOf("January", "February")
        )
        var launchedUri: android.net.Uri? = null
        var qrSavedData: String? = null
        var submittedAmt = 0L
        var submittedMethod = ""
        var submittedRef = ""

        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val sampleQrData = "data:image/jpeg;base64,/9j/4AAQSkZJRg=="

        composeTestRule.setContent {
            SchoolConnectTheme {
                InitiateFeePaymentDialog(
                    invoice = invoice,
                    schoolName = "SchoolConnect Academy",
                    schoolUpiId = "school@okaxis",
                    schoolPaymentQrData = sampleQrData,
                    onDismiss = {},
                    onSubmitPayment = { amt, method, ref ->
                        submittedAmt = amt
                        submittedMethod = method
                        submittedRef = ref
                    },
                    onLaunchUpiIntentOverride = { intent ->
                        launchedUri = intent.data
                    },
                    onSaveQrOverride = { data ->
                        qrSavedData = data
                        Result.success("Pictures/SchoolConnect/QR.jpg")
                    }
                )
            }
        }

        // 1. Selecting UPI copies School UPI ID, auto-downloads QR, and displays QR + message preview
        composeTestRule.onNodeWithTag("payment_method_chip_upi").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("school@okaxis", UpiPaymentHelper.readClipboardText(context))
        assertEquals(sampleQrData, qrSavedData)
        composeTestRule.onNodeWithTag("parent_payment_qr_image").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("upi_note_preview").performScrollTo().assertIsDisplayed()

        // 2. Clicking Pay opens UPI app with prefilled amount (4000.00), UPI ID, and student+class+months note
        composeTestRule.onNodeWithTag("open_upi_app_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("upi", launchedUri?.scheme)
        assertEquals("4000.00", launchedUri?.getQueryParameter("am"))
        assertEquals("school@okaxis", launchedUri?.getQueryParameter("pa"))
        assertEquals("Aarav Sharma (Grade 6 - A) - 2 Months Fee (Jan, Feb)", launchedUri?.getQueryParameter("tn"))

        // 3. After copying Transaction ID in UPI app, pasting/auto-filling populates reference and submits for verification
        UpiPaymentHelper.copyToClipboard(context, "UTR", "UPI7766554433")
        composeTestRule.onNodeWithTag("paste_reference_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("UPI7766554433").assertIsDisplayed()

        composeTestRule.onNodeWithTag("submit_payment_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(4000L, submittedAmt)
        assertEquals("upi", submittedMethod)
        assertEquals("UPI7766554433", submittedRef)
    }

    @Test
    fun `TeacherAcademicsBody shows Upload Material, expands HW submitted students dropdown, and opens selected student submission`() {
        val hw = Homework(
            id = "hw_1",
            title = "Fraction Worksheet",
            description = "Solve Exercise 4.2",
            subject = "Mathematics",
            classId = "cls_6a",
            className = "Grade 6 - A",
            dueDate = "2026-11-30"
        )
        val sub1 = HomeworkSubmission(
            id = "sub_1",
            homeworkId = "hw_1",
            homeworkTitle = "Fraction Worksheet",
            studentId = "stu_1",
            studentName = "Aarav Sharma",
            notes = "Completed all 10 sums",
            attachmentName = "aarav_hw.jpg",
            attachmentUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
            status = "submitted"
        )
        val sub2 = HomeworkSubmission(
            id = "sub_2",
            homeworkId = "hw_1",
            homeworkTitle = "Fraction Worksheet",
            studentId = "stu_2",
            studentName = "Diya Verma",
            notes = "Attached PDF",
            attachmentName = "diya_hw.pdf",
            attachmentUrl = "data:application/pdf;base64,JVBERi0=",
            status = "submitted"
        )
        val studyMaterial = OnlineClass(
            id = "mat_1",
            title = "Chapter 4 Notes",
            subject = "Mathematics",
            classId = "cls_6a",
            className = "Grade 6 - A",
            studyMaterialName = "fractions_notes.pdf",
            studyMaterialUrl = "data:application/pdf;base64,JVBERi0=",
            status = "recorded"
        )

        var selectedSubmission: HomeworkSubmission? = null

        composeTestRule.setContent {
            SchoolConnectTheme {
                TeacherAcademicsBody(
                    homeworkList = listOf(hw),
                    submissions = listOf(sub1, sub2),
                    studyMaterials = listOf(studyMaterial),
                    canPublishNotices = true,
                    onOpenAssignHomework = {},
                    onOpenUploadStudyMaterial = {},
                    onOpenOnlineClass = {},
                    onOpenPublishNotice = {},
                    onSelectSubmission = { selectedSubmission = it },
                    onOpenResource = { _, _ -> }
                )
            }
        }

        composeTestRule.onNodeWithTag("teacher_assign_hw_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_upload_study_material_button").assertIsDisplayed()

        // Submitted students hidden until dropdown is tapped
        composeTestRule.onNodeWithTag("teacher_hw_submission_item_sub_1").assertDoesNotExist()
        composeTestRule.onNodeWithTag("teacher_hw_dropdown_hw_1").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("teacher_hw_submission_item_sub_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_hw_submission_item_sub_2").performScrollTo().assertIsDisplayed()

        // Tapping student row opens that student's submission
        composeTestRule.onNodeWithTag("teacher_hw_submission_item_sub_1").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("sub_1", selectedSubmission?.id)

        // Study material card is also listed in Academics
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("teacher_material_card_mat_1"))
        composeTestRule.onNodeWithTag("teacher_material_card_mat_1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `TeacherSubmissionDetailDialog displays uploaded HW preview, Open Uploaded HW button, and Mark Reviewed`() {
        val sub = HomeworkSubmission(
            id = "sub_1",
            homeworkId = "hw_1",
            homeworkTitle = "Fraction Worksheet",
            studentId = "stu_1",
            studentName = "Aarav Sharma",
            notes = "Done cleanly",
            attachmentName = "aarav_hw.jpg",
            attachmentUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
            status = "submitted"
        )
        var openedHw = false
        var savedFeedback: String? = null

        composeTestRule.setContent {
            SchoolConnectTheme {
                TeacherSubmissionDetailDialog(
                    submission = sub,
                    onDismiss = {},
                    onOpenUploadedHw = { openedHw = true },
                    onSaveReview = { fb -> savedFeedback = fb }
                )
            }
        }

        composeTestRule.onNodeWithTag("teacher_submission_attachment_name").assertIsDisplayed()
        composeTestRule.onNodeWithText("aarav_hw.jpg").assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_submission_image_preview").assertIsDisplayed()

        composeTestRule.onNodeWithTag("teacher_open_submitted_hw_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(true, openedHw)

        composeTestRule.onNodeWithTag("teacher_submission_feedback_input").performScrollTo().performTextInput("Well done")
        composeTestRule.onNodeWithTag("teacher_mark_reviewed_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Well done", savedFeedback)
    }

    @Test
    fun `TeacherAssignHomeworkDialog keeps resource link alongside upload options and TeacherUploadStudyMaterialDialog publishes link or upload`() {
        val cls = SchoolClass(id = "cls_6a", name = "Grade 6", section = "A", subjects = listOf("Science"))
        var assignedHw: Homework? = null

        composeTestRule.setContent {
            SchoolConnectTheme {
                TeacherAssignHomeworkDialog(
                    myClasses = listOf(cls),
                    teacherAuthor = "Ms. Rao",
                    onDismiss = {},
                    onShowMessage = {},
                    onAssign = { assignedHw = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("teacher_hw_upload_file_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_hw_upload_photo_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_hw_resource_url_input").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("teacher_hw_title_input").performScrollTo().performTextInput("Plant Cell Diagram")
        composeTestRule.onNodeWithTag("teacher_hw_desc_input").performScrollTo().performTextInput("Draw and label")
        composeTestRule.onNodeWithTag("teacher_hw_resource_url_input").performScrollTo().performTextInput("https://example.com/cell.pdf")
        composeTestRule.onNodeWithTag("teacher_hw_confirm_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Plant Cell Diagram", assignedHw?.title)
        assertEquals("https://example.com/cell.pdf", assignedHw?.attachmentUrl)
        assertEquals("link", assignedHw?.attachmentType)
    }

    @Test
    fun `TeacherUploadStudyMaterialDialog shows file, photo, and link options and publishes material`() {
        val cls = SchoolClass(id = "cls_6a", name = "Grade 6", section = "A", subjects = listOf("History"))
        var published: OnlineClass? = null

        composeTestRule.setContent {
            SchoolConnectTheme {
                TeacherUploadStudyMaterialDialog(
                    myClasses = listOf(cls),
                    teacherAuthor = "Mr. Sen",
                    onDismiss = {},
                    onShowMessage = {},
                    onPublishMaterial = { published = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("teacher_material_upload_file_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_material_upload_photo_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_material_title_input").performScrollTo().performTextInput("Indus Valley Notes")
        composeTestRule.onNodeWithTag("teacher_material_link_input").performScrollTo().performTextInput("https://example.com/indus.pdf")
        composeTestRule.onNodeWithTag("teacher_material_publish_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Indus Valley Notes", published?.title)
        assertEquals("https://example.com/indus.pdf", published?.studyMaterialUrl)
        assertEquals("recorded", published?.status)
    }

    @Test
    fun `ParentSubmitHomeworkDialog exposes Upload HW and Photo buttons and submits notes`() {
        val hw = Homework(id = "hw_1", title = "Poem Recitation", subject = "English")
        var submittedNotes = ""

        composeTestRule.setContent {
            SchoolConnectTheme {
                ParentSubmitHomeworkDialog(
                    homework = hw,
                    onDismiss = {},
                    onSubmit = { notes, _, _ -> submittedNotes = notes }
                )
            }
        }

        composeTestRule.onNodeWithTag("parent_hw_upload_file_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("parent_hw_upload_photo_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("parent_hw_notes_input").performScrollTo().performTextInput("Submitted notebook answer")
        composeTestRule.onNodeWithTag("parent_hw_submit_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Submitted notebook answer", submittedNotes)
    }

    @Test
    fun `TeacherLeavesBody displays student uploaded photo and PDF leave attachments and opens them`() {
        val photoLeave = LeaveApplication(
            id = "lv_photo",
            studentId = "stu_1",
            studentName = "Aarav Sharma",
            className = "Grade 6 - A",
            fromDate = "2026-11-24",
            toDate = "2026-11-25",
            reason = "High fever, medical prescription photo attached",
            attachmentName = "medical_rx.jpg",
            attachmentUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
            status = "pending"
        )
        val pdfLeave = LeaveApplication(
            id = "lv_pdf",
            studentId = "stu_2",
            studentName = "Diya Verma",
            className = "Grade 6 - A",
            fromDate = "2026-11-26",
            toDate = "2026-11-26",
            reason = "Family function certificate attached",
            attachmentName = "leave_letter.pdf",
            attachmentUrl = "data:application/pdf;base64,JVBERi0=",
            status = "pending"
        )
        val openedUrls = mutableListOf<Pair<String, String>>()

        composeTestRule.setContent {
            SchoolConnectTheme {
                TeacherLeavesBody(
                    leaves = listOf(photoLeave, pdfLeave),
                    canApprove = true,
                    onApprove = {},
                    onReject = {},
                    onOpenAttachment = { url, name -> openedUrls.add(url to name) }
                )
            }
        }

        // Photo leave displays filename, inline image preview, and Open Photo button
        composeTestRule.onNodeWithTag("teacher_leave_attachment_name_lv_photo").assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_leave_image_preview_lv_photo").assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_leave_open_attachment_lv_photo").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // PDF leave displays filename and Open PDF / Document button
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("teacher_leave_card_lv_pdf"))
        composeTestRule.onNodeWithTag("teacher_leave_attachment_name_lv_pdf").assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_leave_open_attachment_lv_pdf").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(
                "data:image/jpeg;base64,/9j/4AAQSkZJRg==" to "medical_rx.jpg",
                "data:application/pdf;base64,JVBERi0=" to "leave_letter.pdf"
            ),
            openedUrls
        )
    }

    @Test
    fun `AccountsPortalBody supports only Assign Fee and Verify Fees tabs with payment search and receipt confirmation`() {
        val cls = SchoolClass(id = "cls_6a", name = "Grade 6", section = "A")
        val stu = Student(
            id = "stu_1",
            admissionNumber = "ADM-101",
            fullName = "Aarav Sharma",
            classId = "cls_6a",
            className = "Grade 6",
            section = "A",
            rollNumber = "1"
        )
        val fs = FeeStructure(
            id = "fs_1",
            title = "Grade 6 Monthly Fee",
            classId = "cls_6a",
            className = "Grade 6 - A",
            totalAmount = 2500L,
            dueDate = "2026-11-30",
            installmentsCount = 1L
        )
        val inv = FeeInvoice(
            id = "inv_1",
            studentId = "stu_1",
            studentName = "Aarav Sharma",
            classId = "cls_6a",
            className = "Grade 6 - A",
            title = "Grade 6 Monthly Fee",
            totalAmount = 2500L,
            pendingAmount = 2500L,
            dueDate = "2026-11-30",
            dueMonths = listOf("January"),
            status = "pending"
        )
        val payAarav = FeePayment(
            id = "pay_1",
            invoiceId = "inv_1",
            studentId = "stu_1",
            studentName = "Aarav Sharma",
            amount = 2500L,
            paymentMethod = "upi",
            razorpayPaymentId = "UPI998811",
            status = "pending_verification"
        )
        val payMeera = FeePayment(
            id = "pay_2",
            invoiceId = "inv_2",
            studentId = "stu_2",
            studentName = "Meera Nair",
            amount = 3000L,
            paymentMethod = "upi",
            razorpayPaymentId = "UPI998822",
            status = "pending_verification"
        )
        val state = SchoolAppState(
            classes = listOf(cls),
            students = listOf(stu),
            feeStructures = listOf(fs),
            feeInvoices = listOf(inv),
            feePayments = listOf(payAarav, payMeera)
        )

        var activeTab by mutableStateOf(AccountsTab.ASSIGN)
        var verifiedId = ""
        var verifiedStatus = ""
        var assignedStudentCount = 0

        composeTestRule.setContent {
            SchoolConnectTheme {
                AccountsPortalBody(
                    activeTab = activeTab,
                    state = state,
                    onAssignFeeInvoices = { students, _, _, _, _, _, _, _ ->
                        assignedStudentCount = students.size
                    },
                    onVerifyPayment = { pay, _, status, _ ->
                        verifiedId = pay.id
                        verifiedStatus = status
                    }
                )
            }
        }

        // Assign Fee tab shows Accountant Hero Card, Assign Fee button and invoice, NEVER New Structure
        composeTestRule.onNodeWithTag("accountant_profile_hero_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("accounts_assign_fee_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_add_fee_structure_button").assertDoesNotExist()
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("accounts_invoice_card_inv_1"))
        composeTestRule.onNodeWithTag("accounts_invoice_card_inv_1").assertIsDisplayed()

        // Open Assign Fee dialog and confirm assignment
        composeTestRule.onNodeWithTag("accounts_assign_fee_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_assign_fee_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, assignedStudentCount)

        // Switch to Verify Fees tab, filter by student name, and verify payment
        activeTab = AccountsTab.VERIFY
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("accounts_payments_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("accounts_payment_card_pay_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("accounts_payment_card_pay_2").assertIsDisplayed()

        composeTestRule.onNodeWithTag("accounts_payments_search_input").performTextInput("Aarav")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("accounts_payment_card_pay_2").assertDoesNotExist()
        composeTestRule.onNodeWithTag("accounts_review_payment_pay_1").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("verify_payment_confirm_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("pay_1", verifiedId)
        assertEquals("verified", verifiedStatus)
    }

    @Test
    fun `AdminAccountantsBody renders accountant list and triggers Add, Edit, and Delete callbacks`() {
        val acc = Accountant(
            id = "acc_1",
            email = "accounts@schoolconnect.edu",
            name = "Suresh Verma",
            phone = "9876543211",
            qualification = "B.Com, Tally",
            active = true
        )
        var added = false
        var editedId = ""
        var deletedId = ""

        composeTestRule.setContent {
            SchoolConnectTheme {
                AdminAccountantsBody(
                    accountants = listOf(acc),
                    onAddClick = { added = true },
                    onEditClick = { editedId = it.id },
                    onDeleteClick = { deletedId = it.id }
                )
            }
        }

        composeTestRule.onNodeWithTag("admin_add_accountant_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("accountant_card_acc_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("edit_accountant_acc_1").performClick()
        composeTestRule.onNodeWithTag("delete_accountant_acc_1").performClick()
        composeTestRule.waitForIdle()

        assertTrue(added)
        assertEquals("acc_1", editedId)
        assertEquals("acc_1", deletedId)
    }

    @Test
    fun `TeacherLeavesBody previews photo and PDF attachments in-app and shows preview before approving`() {
        val photoLeave = LeaveApplication(
            id = "lv_photo",
            studentId = "stu_1",
            studentName = "Aarav Sharma",
            className = "Grade 6 - A",
            fromDate = "2026-11-24",
            toDate = "2026-11-25",
            reason = "Medical certificate attached",
            attachmentName = "medical_note.jpg",
            attachmentUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
            status = "pending"
        )
        val pdfLeave = LeaveApplication(
            id = "lv_pdf",
            studentId = "stu_2",
            studentName = "Diya Verma",
            className = "Grade 6 - A",
            fromDate = "2026-11-26",
            toDate = "2026-11-26",
            reason = "Travel letter PDF",
            attachmentName = "travel_letter.pdf",
            attachmentUrl = "data:application/pdf;base64,JVBERi0=",
            status = "pending"
        )
        val plainLeave = LeaveApplication(
            id = "lv_plain",
            studentId = "stu_3",
            studentName = "Kabir Patel",
            className = "Grade 6 - A",
            fromDate = "2026-11-27",
            toDate = "2026-11-27",
            reason = "Personal emergency",
            status = "pending"
        )
        val approvedIds = mutableListOf<String>()

        composeTestRule.setContent {
            SchoolConnectTheme {
                TeacherLeavesBody(
                    leaves = listOf(photoLeave, pdfLeave, plainLeave),
                    canApprove = true,
                    onApprove = { approvedIds.add(it.id) },
                    onReject = {},
                    onOpenAttachment = { _, _ -> }
                )
            }
        }

        // Standalone Preview Photo button opens in-app preview dialog
        composeTestRule.onNodeWithTag("teacher_leave_preview_attachment_lv_photo")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("teacher_leave_preview_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_leave_modal_photo_preview").assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_leave_preview_close_button").performClick()
        composeTestRule.waitForIdle()

        // Approve on leave with attachment opens Preview & Approve dialog first
        composeTestRule.onNodeWithTag("teacher_leave_approve_lv_photo")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("teacher_approve_leave_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_leave_modal_photo_preview").assertIsDisplayed()
        assertTrue(approvedIds.isEmpty())

        composeTestRule.onNodeWithTag("teacher_confirm_approve_leave_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("lv_photo"), approvedIds)

        // PDF leave also previews in-app during approval
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("teacher_leave_card_lv_pdf"))
        composeTestRule.onNodeWithTag("teacher_leave_approve_lv_pdf")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("teacher_approve_leave_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_leave_modal_pdf_preview").assertIsDisplayed()
        composeTestRule.onNodeWithTag("teacher_confirm_approve_leave_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("lv_photo", "lv_pdf"), approvedIds)

        // Plain leave without attachment approves directly without extra dialog
        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("teacher_leave_card_lv_plain"))
        composeTestRule.onNodeWithTag("teacher_leave_approve_lv_plain")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("lv_photo", "lv_pdf", "lv_plain"), approvedIds)
    }

    @Test
    fun `AccountsDashboardHeaderTitle and AccountantProfileHeroCard show school name, time greeting, and accountant details`() {
        val expectedGreeting = "${MediaAndPdfUtils.greetingForTimeOfDay()}, Suresh Verma"
        composeTestRule.setContent {
            SchoolConnectTheme {
                androidx.compose.foundation.layout.Column {
                    AccountsDashboardHeaderTitle(
                        schoolName = "Sunrise Public School",
                        accountantName = "Suresh Verma"
                    )
                    AccountantProfileHeroCard(
                        accountantName = "Suresh Verma",
                        accountantEmail = "suresh@sunriseschool.edu",
                        photoData = "",
                        phone = "9876543211",
                        qualification = "B.Com, Tally"
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("accounts_header_school_name").assertIsDisplayed()
        composeTestRule.onNodeWithTag("accounts_header_greeting").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sunrise Public School").assertIsDisplayed()
        composeTestRule.onNodeWithText(expectedGreeting).assertIsDisplayed()
        composeTestRule.onNodeWithTag("accountant_profile_hero_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Suresh Verma").assertIsDisplayed()
        composeTestRule.onNodeWithText("suresh@sunriseschool.edu").assertIsDisplayed()
        composeTestRule.onNodeWithText("B.Com, Tally").assertIsDisplayed()
        composeTestRule.onNodeWithText("Phone: 9876543211 • Accountant: Assign Fee & Verify").assertIsDisplayed()
    }
}

