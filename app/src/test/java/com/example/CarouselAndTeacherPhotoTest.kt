package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.model.GalleryItem
import com.example.ui.parent.buildCampusCarouselSlides
import com.example.ui.teacher.TeacherProfileHeroCard
import com.example.ui.theme.SchoolConnectTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CarouselAndTeacherPhotoTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `buildCampusCarouselSlides always returns 6 slides by default and pads custom gallery to 6`() {
    val defaults = buildCampusCarouselSlides(
      schoolName = "SchoolConnect Academy",
      welcomeMessage = "Welcome",
      gallery = emptyList()
    )
    assertEquals(6, defaults.size)
    assertEquals(6, defaults.map { it.fallbackDrawableRes }.distinct().size)

    val twoCustom = buildCampusCarouselSlides(
      schoolName = "SchoolConnect Academy",
      welcomeMessage = "Welcome",
      gallery = listOf(
        GalleryItem(id = "g1", title = "Annual Day", caption = "Stage", imageData = "https://example.com/1.jpg"),
        GalleryItem(id = "g2", title = "Science Expo", caption = "Projects", imageData = "https://example.com/2.jpg")
      )
    )
    assertEquals(6, twoCustom.size)
    assertEquals("Annual Day", twoCustom[0].title)
    assertEquals("Science Expo", twoCustom[1].title)
    assertEquals(R.drawable.img_school_campus_3, twoCustom[2].fallbackDrawableRes)
    assertEquals(R.drawable.img_school_campus_6, twoCustom[5].fallbackDrawableRes)
  }

  @Test
  fun `TeacherProfileHeroCard displays teacher profile details and hides self photo upload action`() {
    composeTestRule.setContent {
      SchoolConnectTheme {
        TeacherProfileHeroCard(
          teacherName = "Meera Nair",
          teacherEmail = "meera@schoolconnect.edu",
          photoData = "",
          classNames = "Grade 6 - A, Grade 7 - B",
          subjects = "Mathematics, Physics"
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("teacher_profile_hero_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("Meera Nair").assertIsDisplayed()
    composeTestRule.onNodeWithText("meera@schoolconnect.edu").assertIsDisplayed()
    composeTestRule.onNodeWithText("Mathematics, Physics").assertIsDisplayed()
    composeTestRule.onNodeWithText("Assigned Classes: Grade 6 - A, Grade 7 - B").assertIsDisplayed()
    composeTestRule.onNodeWithTag("teacher_change_photo_button").assertDoesNotExist()
  }
}
