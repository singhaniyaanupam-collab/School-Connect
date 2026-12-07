package com.example

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `app resources, icons, fonts, and MainActivity launch without crashing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertTrue("FirebaseApp should be initialized", FirebaseApp.getApps(context).isNotEmpty())

    assertEquals("ST. John's School", context.getString(R.string.app_name))
    assertTrue(context.getString(R.string.firestore_database_id).isNotBlank())

    // Verify launcher adaptive & mipmap icons load
    assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher))
    assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round))
    assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground))
    assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_background))

    // Verify all bundled raster drawables decode properly
    val rasterDrawables = listOf(
      R.drawable.img_st_johns_logo,
      R.drawable.img_schoolconnect_logo,
      R.drawable.img_school_crest,
      R.drawable.img_school_campus_1,
      R.drawable.img_school_campus_2
    )
    for (resId in rasterDrawables) {
      val bmp = BitmapFactory.decodeResource(context.resources, resId)
      assertNotNull("Drawable $resId failed to decode", bmp)
      assertTrue("Drawable $resId has empty dimensions", bmp.width > 0 && bmp.height > 0)
    }

    // Verify all custom font resources load
    val fonts = listOf(R.font.outfit, R.font.plus_jakarta_sans, R.font.jetbrains_mono)
    for (fontId in fonts) {
      assertNotNull("Font $fontId failed to load", ResourcesCompat.getFont(context, fontId))
    }

    // Verify MainActivity renders updated ST. John's School AuthScreen without crashing
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("auth_top_logo").assertIsDisplayed()
    composeTestRule.onNodeWithText("ST. John's School").assertIsDisplayed()
    composeTestRule.onNodeWithText("Unified Online Environment for Parents, Teachers & School Administrators")
      .assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("School campus courtyard").assertDoesNotExist()
    composeTestRule.onNodeWithTag("google_sign_in_button")
      .performScrollTo()
      .assertIsDisplayed()

    // Verify footer Terms/Privacy notice and INHOUSE DEVELOPERS link text and click intent
    composeTestRule.onNodeWithTag("auth_terms_notice").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("By continuing, you agree to our Terms and have read our Privacy Policy")
      .assertIsDisplayed()
    composeTestRule.onNodeWithText("Made by ").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("INHOUSE DEVELOPERS").assertIsDisplayed()
    composeTestRule.onNodeWithTag("inhouse_developers_link")
      .performScrollTo()
      .performClick()

    val launchedIntent = shadowOf(context as android.app.Application).nextStartedActivity
    assertNotNull("Clicking INHOUSE DEVELOPERS should launch browser Intent", launchedIntent)
    assertEquals(Intent.ACTION_VIEW, launchedIntent.action)
    assertEquals("https://jadugaranupamportal.netlify.app/", launchedIntent.dataString)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w411dp-h915dp")
  fun `AuthScreen components are positioned toward bottom on tall phone screen`() {
    composeTestRule.waitForIdle()

    val logoBounds = composeTestRule.onNodeWithTag("auth_top_logo")
      .assertIsDisplayed()
      .fetchSemanticsNode()
      .boundsInRoot
    val footerBounds = composeTestRule.onNodeWithTag("inhouse_developers_link")
      .performScrollTo()
      .assertIsDisplayed()
      .fetchSemanticsNode()
      .boundsInRoot
    val termsBounds = composeTestRule.onNodeWithTag("auth_terms_notice")
      .assertIsDisplayed()
      .fetchSemanticsNode()
      .boundsInRoot

    assertTrue(
      "Expected auth_top_logo to be positioned near 48dp from top (top=${logoBounds.top}, bottom=${logoBounds.bottom}, footerBottom=${footerBounds.bottom})",
      logoBounds.top in 40f..60f
    )
    assertTrue(
      "Expected Terms/Privacy notice to sit just above Made by INHOUSE DEVELOPERS (termsBottom=${termsBounds.bottom}, footerTop=${footerBounds.top})",
      termsBounds.bottom <= footerBounds.top
    )
    assertTrue(
      "Expected footer to remain in lower region of tall phone screen (bottom=${footerBounds.bottom})",
      footerBounds.bottom > 700f
    )
  }
}
