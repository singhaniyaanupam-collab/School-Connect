package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.model.AttendanceRecord
import com.example.data.model.SchoolClass
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.ui.parent.ParentDashboardHeaderTitle
import com.example.ui.parent.ParentTimetableDaysRow
import com.example.ui.parent.resolveAttendanceMarkerName
import com.example.ui.parent.resolveParentDisplayName
import com.example.ui.theme.SchoolConnectTheme
import com.example.util.MediaAndPdfUtils
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ParentDashboardAndTimetableTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `resolveParentDisplayName prefers school parentName over gmail userProfile displayName`() {
    val student = Student(
      id = "stu_1",
      fullName = "Aarav Sharma",
      parentName = "Rajesh Sharma"
    )
    val gmailProfile = UserProfile(
      userId = "parent_1",
      email = "rajesh.gmail@gmail.com",
      displayName = "Rajesh Gmail Account",
      role = "parent"
    )

    val resolved = resolveParentDisplayName(
      selectedStudent = student,
      students = listOf(student),
      userProfile = gmailProfile
    )
    assertEquals("Rajesh Sharma", resolved)

    val fallbackResolved = resolveParentDisplayName(
      selectedStudent = Student(id = "stu_2", fullName = "Neha", parentName = ""),
      students = emptyList(),
      userProfile = gmailProfile.copy(displayName = "Sunita Verma")
    )
    assertEquals("Sunita Verma", fallbackResolved)
  }

  @Test
  fun `ParentDashboardHeaderTitle renders school name directly above parent greeting`() {
    val schoolName = "Sunrise Public Academy"
    val parentName = "Rajesh Sharma"
    val expectedGreeting = "${MediaAndPdfUtils.greetingForTimeOfDay()}, $parentName"

    composeTestRule.setContent {
      SchoolConnectTheme {
        ParentDashboardHeaderTitle(
          schoolName = schoolName,
          parentName = parentName
        )
      }
    }

    composeTestRule.waitForIdle()
    val schoolNode = composeTestRule.onNodeWithTag("parent_header_school_name")
    val greetingNode = composeTestRule.onNodeWithTag("parent_header_greeting")
    schoolNode.assertIsDisplayed()
    greetingNode.assertIsDisplayed()
    composeTestRule.onNodeWithText(schoolName).assertIsDisplayed()
    composeTestRule.onNodeWithText(expectedGreeting).assertIsDisplayed()

    val schoolBounds = schoolNode.getUnclippedBoundsInRoot()
    val greetingBounds = greetingNode.getUnclippedBoundsInRoot()
    assertTrue(
      "School name bottom (${schoolBounds.bottom}) should be at or above greeting top (${greetingBounds.top})",
      schoolBounds.bottom <= greetingBounds.top
    )
  }

  @Test
  fun `resolveAttendanceMarkerName prefers student or class teacher name`() {
    val student = Student(
      id = "stu_1",
      classId = "cls_6a",
      classTeacherName = "Mrs. Kavita Nair"
    )
    val schoolClass = SchoolClass(
      id = "cls_6a",
      name = "Grade 6",
      section = "A",
      classTeacherName = "Mr. Vivek Verma"
    )
    val record = AttendanceRecord(
      id = "stu_1_2026-11-21",
      studentId = "stu_1",
      classId = "cls_6a",
      markedByName = "Gmail Staff Name"
    )

    assertEquals(
      "Mrs. Kavita Nair",
      resolveAttendanceMarkerName(record = record, student = student, classes = listOf(schoolClass))
    )
    assertEquals(
      "Mr. Vivek Verma",
      resolveAttendanceMarkerName(
        record = record,
        student = student.copy(classTeacherName = ""),
        classes = listOf(schoolClass)
      )
    )
    assertEquals(
      "Gmail Staff Name",
      resolveAttendanceMarkerName(record = record, student = null, classes = emptyList())
    )
    assertEquals(
      "Class Teacher",
      resolveAttendanceMarkerName(
        record = record.copy(markedByName = "Staff"),
        student = null,
        classes = emptyList()
      )
    )
  }

  @Test
  fun `ParentTimetableDaysRow renders all six days on a single horizontal row`() {
    val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

    composeTestRule.setContent {
      SchoolConnectTheme {
        ParentTimetableDaysRow(
          days = days,
          selectedDay = "Monday",
          onSelectDay = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("timetable_days_row").assertIsDisplayed()

    val tags = listOf(
      "timetable_day_mon",
      "timetable_day_tue",
      "timetable_day_wed",
      "timetable_day_thu",
      "timetable_day_fri",
      "timetable_day_sat"
    )
    val tops = tags.map { tag ->
      val node = composeTestRule.onNodeWithTag(tag)
      node.assertExists()
      node.getUnclippedBoundsInRoot().top.value
    }

    val baselineTop = tops.first()
    tops.forEachIndexed { idx, top ->
      assertTrue(
        "Day chip ${tags[idx]} top ($top) should match baseline row top ($baselineTop)",
        abs(top - baselineTop) < 2f
      )
    }
  }
}
