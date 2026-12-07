package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.model.SchoolClass
import com.example.data.model.Student
import com.example.ui.admin.ClassStudentGroupCard
import com.example.ui.admin.buildClassStudentGroups
import com.example.ui.theme.SchoolConnectTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminClassWiseStudentsTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `buildClassStudentGroups groups and sorts students by class and filters by search`() {
    val class6A = SchoolClass(id = "c6a", name = "Grade 6", section = "A", classTeacherName = "Meera Nair", roomNumber = "101")
    val class7B = SchoolClass(id = "c7b", name = "Grade 7", section = "B", classTeacherName = "Rohan Das", roomNumber = "202")
    val s1 = Student(id = "s1", admissionNumber = "ADM-10", fullName = "Zara Khan", classId = "c6a", className = "Grade 6", section = "A", rollNumber = "10")
    val s2 = Student(id = "s2", admissionNumber = "ADM-02", fullName = "Aarav Sharma", classId = "", className = "Grade 6", section = "A", rollNumber = "2")
    val s3 = Student(id = "s3", admissionNumber = "ADM-05", fullName = "Vivaan Patel", classId = "c7b", className = "Grade 7", section = "B", rollNumber = "5")
    val s4 = Student(id = "s4", admissionNumber = "ADM-99", fullName = "Kabir Verma", classId = "unassigned", className = "Grade 8", section = "C", rollNumber = "1")

    val allGroups = buildClassStudentGroups(listOf(class6A, class7B), listOf(s1, s2, s3, s4), query = "")
    assertEquals(3, allGroups.size)
    assertEquals("Grade 6 - A", allGroups[0].title)
    assertEquals(listOf("Aarav Sharma", "Zara Khan"), allGroups[0].students.map { it.fullName })
    assertEquals("Grade 7 - B", allGroups[1].title)
    assertEquals(listOf("Vivaan Patel"), allGroups[1].students.map { it.fullName })
    assertEquals("Grade 8 - C", allGroups[2].title)
    assertEquals(listOf("Kabir Verma"), allGroups[2].students.map { it.fullName })

    val searchGroups = buildClassStudentGroups(listOf(class6A, class7B), listOf(s1, s2, s3, s4), query = "Zara")
    assertEquals(1, searchGroups.size)
    assertEquals("Grade 6 - A", searchGroups[0].title)
    assertEquals(listOf("Zara Khan"), searchGroups[0].students.map { it.fullName })
  }

  @Test
  fun `tapping class card opens enrolled students list and collapses on second tap`() {
    val class6A = SchoolClass(id = "c6a", name = "Grade 6", section = "A", classTeacherName = "Meera Nair", roomNumber = "101")
    val s1 = Student(id = "s1", admissionNumber = "ADM-01", fullName = "Aarav Sharma", classId = "c6a", className = "Grade 6", section = "A", rollNumber = "1", parentName = "Rajesh Sharma", parentPhone = "+919876543210")
    val s2 = Student(id = "s2", admissionNumber = "ADM-02", fullName = "Ananya Verma", classId = "c6a", className = "Grade 6", section = "A", rollNumber = "2", parentName = "Sunita Verma", parentPhone = "+919811112222")
    val groups = buildClassStudentGroups(listOf(class6A), listOf(s1, s2), query = "")
    val group = groups.first()

    var expanded by mutableStateOf(false)
    composeTestRule.setContent {
      SchoolConnectTheme {
        ClassStudentGroupCard(
          group = group,
          isExpanded = expanded,
          onToggleExpand = { expanded = !expanded },
          onAddToClass = {},
          onEditStudent = {},
          onDeleteStudent = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Grade 6 - A").assertIsDisplayed()
    composeTestRule.onNodeWithText("2 Students").assertIsDisplayed()
    composeTestRule.onNodeWithText("Aarav Sharma").assertDoesNotExist()

    // Tap class card to open enrolled student list
    composeTestRule.onNodeWithTag("class_group_toggle_${group.key}").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Aarav Sharma").assertIsDisplayed()
    composeTestRule.onNodeWithText("Ananya Verma").assertIsDisplayed()

    // Tap again to collapse
    composeTestRule.onNodeWithTag("class_group_toggle_${group.key}").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Aarav Sharma").assertDoesNotExist()
  }
}
