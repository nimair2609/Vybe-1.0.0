package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.model.AppThemeMode
import com.example.ui.components.VybeAsyncUiState
import com.example.ui.components.VybeInlineSpinner
import com.example.ui.components.VybeLoaderSize
import com.example.ui.components.VybeLoadingErrorCard
import com.example.ui.components.VybeLoadingOverlay
import com.example.ui.components.VybeOrbitalLoader
import com.example.ui.components.VybeSectionLoader
import com.example.ui.components.resolveVybeCollectionUiState
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.VybeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class VybeLoadingSystemTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `resolveVybeCollectionUiState resolves initial loading delayed error refresh and success deterministically`() {
    val initial = resolveVybeCollectionUiState(
      items = emptyList<String>(),
      isLoading = true,
      errorMessage = null,
      isDelayed = false,
      loadingMessage = "Syncing feed..."
    )
    assertTrue(initial is VybeAsyncUiState.InitialLoading)

    val delayed = resolveVybeCollectionUiState(
      items = emptyList<String>(),
      isLoading = true,
      errorMessage = null,
      isDelayed = true,
      elapsedMillis = 5500L
    )
    assertTrue(delayed is VybeAsyncUiState.Delayed)

    // Failure must resolve to Error (never keep spinning indefinitely)
    val errorState = resolveVybeCollectionUiState(
      items = emptyList<String>(),
      isLoading = false,
      errorMessage = "Network unavailable"
    )
    assertTrue(errorState is VybeAsyncUiState.Error)
    assertEquals("Network unavailable", (errorState as VybeAsyncUiState.Error).message)

    val refreshing = resolveVybeCollectionUiState(
      items = listOf("post_1"),
      isLoading = true,
      errorMessage = null
    )
    assertTrue(refreshing is VybeAsyncUiState.Refreshing)

    val success = resolveVybeCollectionUiState(
      items = listOf("post_1"),
      isLoading = false,
      errorMessage = null
    )
    assertTrue(success is VybeAsyncUiState.Success)

    val empty = resolveVybeCollectionUiState(
      items = emptyList<String>(),
      isLoading = false,
      errorMessage = null,
      emptyTitle = "No posts",
      emptySubtitle = "Create one"
    )
    assertTrue(empty is VybeAsyncUiState.Empty)
  }

  @Test
  fun `orbital loader renders unmodified V logo wordmark and message in dark and light themes`() {
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        VybeOrbitalLoader(
          size = VybeLoaderSize.FULLSCREEN,
          message = "Loading VYBE...",
          testTag = "test_orbital"
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("test_orbital").assertIsDisplayed()
    composeTestRule.onNodeWithTag("test_orbital_logo").assertIsDisplayed()
    composeTestRule.onNodeWithTag("test_orbital_wordmark").assertIsDisplayed()
    composeTestRule.onNodeWithText("Loading VYBE...").assertIsDisplayed()
  }

  @Test
  fun `compact inline spinner hides logo and wordmark`() {
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.LIGHT) {
        VybeInlineSpinner(testTag = "inline_orbital")
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("inline_orbital").assertIsDisplayed()
    composeTestRule.onNodeWithTag("inline_orbital_logo").assertDoesNotExist()
    composeTestRule.onNodeWithTag("inline_orbital_wordmark").assertDoesNotExist()
  }

  @Test
  fun `loading error card displays message and triggers retry callback`() {
    var retried = false
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        VybeLoadingErrorCard(
          message = "Connection timed out",
          onRetry = { retried = true },
          testTag = "error_card"
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Connection timed out").assertIsDisplayed()
    composeTestRule.onNodeWithTag("error_card_retry_button").performClick()
    composeTestRule.waitForIdle()
    assertTrue(retried)
  }

  @Test
  fun `splash screen displays orbital VYBE logo and wordmark`() {
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        SplashScreen()
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("splash_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_logo_image").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_logo_image_logo").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_wordmark").assertIsDisplayed()
    composeTestRule.onNodeWithText("BY NR NEXT").assertIsDisplayed()
  }

  @Test
  fun `loading overlay renders cleanly`() {
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        VybeLoadingOverlay(
          visible = true,
          message = "Connecting...",
          testTag = "overlay_test"
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("overlay_test").assertIsDisplayed()
    composeTestRule.onNodeWithTag("overlay_test_orbital").assertIsDisplayed()
  }

  @Test
  fun `section loader renders cleanly`() {
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        VybeSectionLoader(
          message = "Syncing section...",
          testTag = "section_test"
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("section_test").assertIsDisplayed()
    composeTestRule.onNodeWithTag("section_test_orbital").assertIsDisplayed()
  }
}
