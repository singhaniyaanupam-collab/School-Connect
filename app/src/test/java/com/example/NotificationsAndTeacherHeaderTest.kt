package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.NotificationItem
import com.example.data.model.Student
import com.example.ui.teacher.TeacherDashboardHeaderTitle
import com.example.ui.theme.SchoolConnectTheme
import com.example.util.AppNotificationHelper
import com.example.util.MediaAndPdfUtils
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NotificationsAndTeacherHeaderTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `TeacherDashboardHeaderTitle displays school name above time-of-day teacher greeting`() {
    val schoolName = "Sunrise Public Academy"
    val teacherName = "Meera Nair"
    val expectedGreeting = "${MediaAndPdfUtils.greetingForTimeOfDay()}, $teacherName"

    composeTestRule.setContent {
      SchoolConnectTheme {
        TeacherDashboardHeaderTitle(
          schoolName = schoolName,
          teacherName = teacherName
        )
      }
    }

    composeTestRule.waitForIdle()
    val schoolNode = composeTestRule.onNodeWithTag("teacher_header_school_name")
    val greetingNode = composeTestRule.onNodeWithTag("teacher_header_greeting")
    schoolNode.assertIsDisplayed()
    greetingNode.assertIsDisplayed()
    composeTestRule.onNodeWithText(schoolName).assertIsDisplayed()
    composeTestRule.onNodeWithText(expectedGreeting).assertIsDisplayed()
    composeTestRule.onNodeWithText("Teacher Portal").assertDoesNotExist()

    val schoolBounds = schoolNode.getUnclippedBoundsInRoot()
    val greetingBounds = greetingNode.getUnclippedBoundsInRoot()
    assertTrue(
      "School name bottom (${schoolBounds.bottom}) should be at or above greeting top (${greetingBounds.top})",
      schoolBounds.bottom <= greetingBounds.top
    )
  }

  @Test
  fun `filterNotificationsForParent matches class, school-wide, UID, and email notifications without cross-class leaks`() {
    val student = Student(id = "stu_1", classId = "cls_6a")
    val notifications = listOf(
      NotificationItem(id = "hw_6a", title = "HW", targetUid = "ALL", targetRole = "parent", targetClassId = "cls_6a"),
      NotificationItem(id = "hw_7b", title = "Other Class HW", targetUid = "ALL", targetRole = "parent", targetClassId = "cls_7b"),
      NotificationItem(id = "event_all", title = "Annual Day", targetUid = "ALL", targetRole = "all", targetClassId = "ALL"),
      NotificationItem(id = "fee_uid", title = "Fee UID", targetUid = "parent_1", targetRole = "parent", targetClassId = "cls_6a"),
      NotificationItem(id = "fee_email", title = "Fee Email", targetUid = "EMAIL_TARGET", targetEmail = "parent@example.com", targetRole = "parent", targetClassId = "cls_6a"),
      NotificationItem(id = "fee_other", title = "Other Parent Fee", targetUid = "parent_2", targetEmail = "other@example.com", targetRole = "parent", targetClassId = "cls_6a")
    )

    val filtered = AppNotificationHelper.filterNotificationsForParent(
      notifications = notifications,
      parentUid = "parent_1",
      parentEmail = "parent@example.com",
      students = listOf(student)
    )
    val ids = filtered.map { it.id }.toSet()

    assertTrue("hw_6a" in ids)
    assertTrue("event_all" in ids)
    assertTrue("fee_uid" in ids)
    assertTrue("fee_email" in ids)
    assertFalse("hw_7b" in ids)
    assertFalse("fee_other" in ids)
  }

  @Test
  fun `dispatchUnreadDeviceNotifications posts new unread notifications once and skips read or already shown ones`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val nowSec = System.currentTimeMillis() / 1000L
    val app = shadowOf(context as android.app.Application)
    app.grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

    val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    notifManager.cancelAll()
    val shadowNotifManager = shadowOf(notifManager)

    val list = listOf(
      NotificationItem(
        id = "n_online",
        title = "Online Class Scheduled: Math",
        body = "Algebra Live at 10:00 AM",
        createdAt = Timestamp(nowSec, 0)
      ),
      NotificationItem(
        id = "n_read",
        title = "Already Read Notice",
        body = "Old update",
        createdAt = Timestamp(nowSec, 0)
      )
    )

    val firstCount = AppNotificationHelper.dispatchUnreadDeviceNotifications(
      context = context,
      uid = "parent_test_uid",
      notifications = list,
      readIds = setOf("n_read"),
      nowMillis = nowSec * 1000L + 1000L
    )
    assertEquals(1, firstCount)
    assertEquals(1, shadowNotifManager.allNotifications.size)

    // Subsequent call with same unread item should not re-post duplicate system notification
    val secondCount = AppNotificationHelper.dispatchUnreadDeviceNotifications(
      context = context,
      uid = "parent_test_uid",
      notifications = list,
      readIds = setOf("n_read"),
      nowMillis = nowSec * 1000L + 2000L
    )
    assertEquals(0, secondCount)
    assertEquals(1, shadowNotifManager.allNotifications.size)
  }
}
