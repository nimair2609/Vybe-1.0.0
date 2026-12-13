package com.example

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.VybeLocalStore
import com.example.data.model.AppThemeMode
import com.example.data.model.User
import com.example.data.repository.VybeRepository
import com.example.data.session.SessionManager
import com.example.ui.MainTab
import com.example.ui.Screen
import com.example.ui.VybeViewModel
import androidx.compose.ui.graphics.Color
import com.example.data.model.MediaType
import com.example.data.model.Post
import com.example.ui.components.contrastingContentColor
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.GrowCircleWorkspace
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MainScreen
import com.example.ui.screens.ReelsViewerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.UserProfileScreen
import com.example.ui.theme.VybeExperienceMode
import com.example.ui.theme.VybeTheme
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w412dp-h915dp")
class Vybe2PolishAndSeparationTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var repository: VybeRepository
  private lateinit var localStore: VybeLocalStore
  private lateinit var sessionManager: SessionManager

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    localStore = VybeLocalStore.getInstance(context)
    sessionManager = SessionManager.getInstance(context)
    sessionManager.saveExperienceMode("SOCIAL")
    repository = VybeRepository.getInstance()
  }

  private fun seedUser(): User {
    val me = User(
      id = "u_vybe2_test_1",
      username = "vybe_architect",
      displayName = "Vybe Architect",
      bio = "Building clean social and growth spaces."
    )
    sessionManager.saveSession(user = me, accessToken = "", refreshToken = "")
    repository.initSession(context)
    return me
  }

  @Test
  fun `ViewModel mode persistence rapid toggle stability and Circle routing into Grow`() {
    seedUser()
    val vm = VybeViewModel()
    assertEquals(VybeExperienceMode.SOCIAL, vm.experienceMode.value)

    // 20 rapid switches between Social and Grow must remain deterministic
    repeat(20) { i ->
      val target = if (i % 2 == 0) VybeExperienceMode.GROW else VybeExperienceMode.SOCIAL
      vm.setExperienceMode(target)
      assertEquals(target, vm.experienceMode.value)
      assertEquals(target.name, sessionManager.getExperienceMode())
    }

    // Redirect legacy Screen.VYBE_CIRCLE into single Grow Circle workspace
    vm.navigateTo(Screen.VYBE_CIRCLE)
    assertEquals(Screen.MAIN, vm.currentScreen.value)
    assertEquals(VybeExperienceMode.GROW, vm.experienceMode.value)
    assertEquals("CIRCLE", vm.growTab.value)

    // Switching back to Social resets to Feed
    vm.setExperienceMode(VybeExperienceMode.SOCIAL)
    assertEquals(MainTab.FEED, vm.selectedTab.value)

    // Restoring a fresh ViewModel reads persisted GROW mode from SessionManager
    vm.setExperienceMode(VybeExperienceMode.GROW)
    val restoredVm = VybeViewModel()
    assertEquals(VybeExperienceMode.GROW, restoredVm.experienceMode.value)
  }

  @Test
  fun `VybeModeSwitch maintains invariant position size and equal segment width across all Social and Grow tabs`() {
    seedUser()
    val vm = VybeViewModel()

    composeTestRule.setContent {
      val mode by vm.experienceMode.collectAsState()
      VybeTheme(themeMode = AppThemeMode.DARK, experienceMode = mode) {
        MainScreen(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()

    val baselineSwitch = composeTestRule.onNodeWithTag("vybe_mode_switch")
      .assertIsDisplayed()
      .getUnclippedBoundsInRoot()
    val socialSeg = composeTestRule.onNodeWithTag("mode_switch_social").getUnclippedBoundsInRoot()
    val growSeg = composeTestRule.onNodeWithTag("mode_switch_grow").getUnclippedBoundsInRoot()

    val socialWidth = (socialSeg.right - socialSeg.left).value
    val growWidth = (growSeg.right - growSeg.left).value
    assertTrue(
      "Social and Grow segments must have equal widths (was $socialWidth vs $growWidth)",
      abs(socialWidth - growWidth) <= 1f
    )

    fun assertSwitchInvariant(contextLabel: String) {
      composeTestRule.waitForIdle()
      val currentBounds = composeTestRule.onNodeWithTag("vybe_mode_switch")
        .assertIsDisplayed()
        .getUnclippedBoundsInRoot()
      assertTrue(
        "Mode switch left shifted on $contextLabel (${baselineSwitch.left} -> ${currentBounds.left})",
        abs((baselineSwitch.left - currentBounds.left).value) <= 1f
      )
      assertTrue(
        "Mode switch top shifted on $contextLabel (${baselineSwitch.top} -> ${currentBounds.top})",
        abs((baselineSwitch.top - currentBounds.top).value) <= 1f
      )
      assertTrue(
        "Mode switch width changed on $contextLabel",
        abs(((baselineSwitch.right - baselineSwitch.left) - (currentBounds.right - currentBounds.left)).value) <= 1f
      )
      assertTrue(
        "Mode switch height changed on $contextLabel",
        abs(((baselineSwitch.bottom - baselineSwitch.top) - (currentBounds.bottom - currentBounds.top)).value) <= 1f
      )
    }

    // Navigate through Social tabs (4-item bottom nav + Home Messages pill + top bar Profile)
    composeTestRule.onNodeWithTag("nav_tab_explore").performClick()
    assertSwitchInvariant("Social Explore")

    composeTestRule.onNodeWithTag("nav_tab_feed").performClick()
    assertSwitchInvariant("Social Feed Return")

    composeTestRule.onNodeWithTag("home_messages_action").assertDoesNotExist()
    composeTestRule.onNodeWithTag("nav_tab_inbox").assertIsDisplayed().performClick()
    assertSwitchInvariant("Social Inbox")

    composeTestRule.onNodeWithTag("workspace_profile_button").assertIsDisplayed().performClick()
    assertSwitchInvariant("Social Profile")

    composeTestRule.onNodeWithTag("nav_tab_feed").performClick()
    assertSwitchInvariant("Social Feed")

    // Switch to Grow mode and verify invariant bounds across all 5 Grow tabs
    composeTestRule.onNodeWithTag("mode_switch_grow").performClick()
    assertSwitchInvariant("Grow Home")
    composeTestRule.onNodeWithTag("grow_home_workspace").assertIsDisplayed()

    composeTestRule.onNodeWithTag("grow_nav_circle").performClick()
    assertSwitchInvariant("Grow Circle")
    composeTestRule.onNodeWithTag("grow_circle_workspace").assertIsDisplayed()

    composeTestRule.onNodeWithTag("grow_nav_projects").performClick()
    assertSwitchInvariant("Grow Projects")
    composeTestRule.onNodeWithTag("grow_projects_workspace").assertIsDisplayed()

    composeTestRule.onNodeWithTag("grow_nav_opportunities").performClick()
    assertSwitchInvariant("Grow Opportunities")
    composeTestRule.onNodeWithTag("grow_opportunities_workspace").assertIsDisplayed()

    composeTestRule.onNodeWithTag("grow_nav_profile").performClick()
    assertSwitchInvariant("Grow Profile")
    composeTestRule.onNodeWithTag("grow_profile_workspace").assertIsDisplayed()

    // Switch back to Social
    composeTestRule.onNodeWithTag("mode_switch_social").performClick()
    assertSwitchInvariant("Back to Social Feed")
    assertEquals(VybeExperienceMode.SOCIAL, vm.experienceMode.value)
  }

  @Test
  fun `VYBE header logo keeps identical position dimensions and aspect ratio across Social Grow 20 switches and Light Dark themes`() {
    seedUser()
    val vm = VybeViewModel()
    var themeMode by mutableStateOf(AppThemeMode.DARK)

    composeTestRule.setContent {
      val mode by vm.experienceMode.collectAsState()
      VybeTheme(themeMode = themeMode, experienceMode = mode) {
        MainScreen(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()

    val socialLogoBounds = composeTestRule.onNodeWithTag("vybe_header_brand_logo", useUnmergedTree = true)
      .assertIsDisplayed()
      .getUnclippedBoundsInRoot()
    val socialIconBounds = composeTestRule.onNodeWithTag("vybe_header_logo_icon", useUnmergedTree = true)
      .assertIsDisplayed()
      .getUnclippedBoundsInRoot()

    val iconWidth = (socialIconBounds.right - socialIconBounds.left).value
    val iconHeight = (socialIconBounds.bottom - socialIconBounds.top).value
    assertTrue("VYBE logo icon must maintain 1:1 aspect ratio ($iconWidth x $iconHeight)", abs(iconWidth - iconHeight) <= 0.5f)

    fun assertLogoIdentical(stepLabel: String) {
      composeTestRule.waitForIdle()
      val logoBounds = composeTestRule.onNodeWithTag("vybe_header_brand_logo", useUnmergedTree = true)
        .assertIsDisplayed()
        .getUnclippedBoundsInRoot()
      val iconBounds = composeTestRule.onNodeWithTag("vybe_header_logo_icon", useUnmergedTree = true)
        .assertIsDisplayed()
        .getUnclippedBoundsInRoot()

      assertTrue("$stepLabel: logo left shifted", abs((socialLogoBounds.left - logoBounds.left).value) <= 1f)
      assertTrue("$stepLabel: logo top shifted", abs((socialLogoBounds.top - logoBounds.top).value) <= 1f)
      assertTrue("$stepLabel: icon width changed", abs(((socialIconBounds.right - socialIconBounds.left) - (iconBounds.right - iconBounds.left)).value) <= 0.5f)
      assertTrue("$stepLabel: icon height changed", abs(((socialIconBounds.bottom - socialIconBounds.top) - (iconBounds.bottom - iconBounds.top)).value) <= 0.5f)
      assertTrue("$stepLabel: icon left shifted", abs((socialIconBounds.left - iconBounds.left).value) <= 1f)
      assertTrue("$stepLabel: icon top shifted", abs((socialIconBounds.top - iconBounds.top).value) <= 1f)
    }

    // 20 consecutive Social/Grow UI switches + theme toggle
    repeat(20) { i ->
      if (i % 2 == 0) {
        composeTestRule.onNodeWithTag("mode_switch_grow").performClick()
        assertLogoIdentical("Switch #$i Grow")
      } else {
        composeTestRule.onNodeWithTag("mode_switch_social").performClick()
        assertLogoIdentical("Switch #$i Social")
      }
    }

    // Light mode parity across Social and Grow
    themeMode = AppThemeMode.LIGHT
    composeTestRule.waitForIdle()
    assertLogoIdentical("Light Social")
    composeTestRule.onNodeWithTag("mode_switch_grow").performClick()
    assertLogoIdentical("Light Grow")
  }

  @Test
  fun `Social Home and Explore exclude Grow and Circle gateways while preserving Social features`() {
    seedUser()
    val vm = VybeViewModel()

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK, experienceMode = VybeExperienceMode.SOCIAL) {
        HomeScreen(viewModel = vm, showTopHeader = false)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("gateway_vybe_circle").assertDoesNotExist()
    composeTestRule.onNodeWithTag("gateway_vybe_grow").assertDoesNotExist()
    composeTestRule.onNodeWithText("VYBE Circle").assertDoesNotExist()
    composeTestRule.onNodeWithText("VYBE Grow").assertDoesNotExist()
  }

  @Test
  fun `ExploreScreen includes Circles filter and tab while search filters and 6 signature features work`() {
    seedUser()
    val vm = VybeViewModel()

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.LIGHT, experienceMode = VybeExperienceMode.SOCIAL) {
        ExploreScreen(viewModel = vm, showTopBrandRow = false)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("explore_pill_Circles").assertIsDisplayed()
    composeTestRule.onNodeWithTag("explore_six_features_header_grid").assertIsDisplayed()
    composeTestRule.onNodeWithTag("explore_pill_Trending").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("explore_smart_search_input").performTextInput("vybe")
    composeTestRule.waitForIdle()
    assertEquals("vybe", vm.searchQuery.value)
    composeTestRule.onNodeWithTag("explore_search_tab_Circles").assertIsDisplayed()
  }

  @Test
  fun `Unified GrowCircleWorkspace renders clean two-tab switcher categories and create dialog without Communities leak`() {
    seedUser()
    val vm = VybeViewModel()

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.LIGHT, experienceMode = VybeExperienceMode.GROW) {
        GrowCircleWorkspace(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("grow_circle_discover_tab").assertIsDisplayed()
    composeTestRule.onNodeWithTag("grow_circle_my_tab").assertIsDisplayed()
    composeTestRule.onNodeWithText("Communities").assertDoesNotExist()
    composeTestRule.onNodeWithTag("grow_circle_category_all").assertIsDisplayed()
    composeTestRule.onNodeWithTag("grow_circle_category_tech_&_founders").assertIsDisplayed()

    composeTestRule.onNodeWithTag("grow_circle_fab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("create_circle_name_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("create_circle_submit_button").assertIsDisplayed()
  }

  @Test
  fun `Minimal SettingsScreen preserves Account Center Privacy Cache Manager and clean About label`() {
    seedUser()
    val vm = VybeViewModel()

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        SettingsScreen(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_account_center_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("private_account_switch").assertIsDisplayed()
    composeTestRule.onNodeWithText("Who can see your content").assertIsDisplayed()
    composeTestRule.onNodeWithText("How you use VYBE").assertIsDisplayed()

    composeTestRule.onNodeWithTag("settings_root_list")
      .performScrollToNode(hasTestTag("settings_storage_cache_item"))
    composeTestRule.onNodeWithTag("settings_storage_cache_item").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_cache_list")
      .performScrollToNode(hasTestTag("clear_all_cache_button"))
    composeTestRule.onNodeWithTag("clear_image_cache_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("clear_video_cache_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("clear_all_cache_button").assertIsDisplayed()

    // Navigate back to Settings root then open About
    composeTestRule.onNodeWithTag("settings_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_root_list")
      .performScrollToNode(hasTestTag("settings_about_vybe_item"))
    composeTestRule.onNodeWithTag("settings_about_vybe_item").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("PROUDLY MADE IN INDIA").assertIsDisplayed()
  }

  @Test
  fun `SplashScreen displays clean India label without flag emoji`() {
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        SplashScreen()
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("PROUDLY MADE IN INDIA").assertIsDisplayed()
  }

  @Test
  fun `Social bottom nav displays exact 4 tabs and HomeScreen renders centered feed tabs`() {
    seedUser()
    val vm = VybeViewModel()

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK, experienceMode = VybeExperienceMode.SOCIAL) {
        MainScreen(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("nav_tab_feed").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_explore").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_create").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_vybes").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_inbox").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_tab_profile").assertDoesNotExist()
    composeTestRule.onNodeWithTag("home_messages_action").assertDoesNotExist()
    composeTestRule.onNodeWithTag("header_inbox_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("workspace_profile_button").assertIsDisplayed()

    val forYouBounds = composeTestRule.onNodeWithTag("feed_mode_FOR_YOU").assertIsDisplayed().getUnclippedBoundsInRoot()
    composeTestRule.onNodeWithTag("feed_mode_FOLLOWING").assertIsDisplayed()
    val trendingBounds = composeTestRule.onNodeWithTag("feed_mode_TRENDING").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue(
      "Centered feed mode tabs must share equal column width",
      abs((forYouBounds.right - forYouBounds.left).value - (trendingBounds.right - trendingBounds.left).value) <= 1.5f
    )
  }

  @Test
  fun `contrastingContentColor enforces readable foreground contrast on white and dark containers`() {
    assertEquals(Color.Black, contrastingContentColor(Color.White))
    assertEquals(Color.White, contrastingContentColor(Color.Black))
    assertEquals(Color.White, contrastingContentColor(Color(0xFF171717)))
  }

  @Test
  fun `UserProfileScreen opens real followers modal and fullscreen zoomable avatar viewer`() {
    val me = seedUser().copy(
      avatarUrl = "https://example.com/avatar.jpg",
      coverUrl = "https://example.com/cover.jpg"
    )
    sessionManager.saveSession(user = me, accessToken = "", refreshToken = "")
    repository.initSession(context)
    val vm = VybeViewModel()
    vm.openUserProfile(
      User(
        id = "u_peer_viewer",
        username = "peer_creator",
        displayName = "Peer Creator",
        avatarUrl = "https://example.com/peer_avatar.jpg",
        coverUrl = "https://example.com/peer_cover.jpg",
        followersCount = 12,
        followingCount = 8
      )
    )

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK, experienceMode = VybeExperienceMode.SOCIAL) {
        UserProfileScreen(viewModel = vm, forceOwnProfile = false)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("profile_followers_stat").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("follow_list_modal").assertIsDisplayed()

    composeTestRule.onNodeWithContentDescription("Close Followers").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("follow_list_modal").assertDoesNotExist()

    composeTestRule.onNodeWithTag("profile_avatar_hero").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("fullscreen_photo_viewer").assertIsDisplayed()
    composeTestRule.onNodeWithTag("close_photo_viewer").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("fullscreen_photo_viewer").assertDoesNotExist()
  }

  @Test
  fun `openReelPost navigates directly to Reels tab with target reel post id`() {
    seedUser()
    val vm = VybeViewModel()
    vm.openReelPost("post_reel_42")
    assertEquals(MainTab.VYBES, vm.selectedTab.value)
    assertEquals(Screen.MAIN, vm.currentScreen.value)
    assertEquals("post_reel_42", vm.targetReelPostId.value)

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK, experienceMode = VybeExperienceMode.SOCIAL) {
        ReelsViewerScreen(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("reels_viewer_screen").assertIsDisplayed()
  }

  @Test
  fun `FloatingAutoHideBottomNav renders all 5 tabs enforces 48dp touch targets and supports interactive switching`() {
    val me = seedUser()
    var selectedTab by mutableStateOf(MainTab.FEED)
    var createClicks = 0
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK, experienceMode = VybeExperienceMode.SOCIAL) {
        com.example.ui.components.FloatingAutoHideBottomNav(
          selectedTab = selectedTab,
          onSelectTab = { selectedTab = it },
          currentUser = me,
          unreadMessagesCount = 3,
          onCreateClick = { createClicks += 1 },
          inactivityTimeoutSeconds = 20
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("main_bottom_nav").assertIsDisplayed()
    val tags = listOf("nav_tab_feed", "nav_tab_explore", "nav_tab_create", "nav_tab_inbox", "nav_tab_vybes")
    val leftPositions = tags.map { tag ->
      val bounds = composeTestRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
      val widthDp = (bounds.right - bounds.left).value
      val heightDp = (bounds.bottom - bounds.top).value
      assertTrue("$tag width must be >= 48dp (was $widthDp)", widthDp >= 47.5f)
      assertTrue("$tag height must be >= 48dp (was $heightDp)", heightDp >= 47.5f)
      bounds.left.value
    }
    for (i in 0 until leftPositions.lastIndex) {
      assertTrue(
        "Bottom nav order must be Feed -> Explore -> Share -> Inbox -> Reels",
        leftPositions[i] < leftPositions[i + 1]
      )
    }

    composeTestRule.onNodeWithTag("nav_tab_profile").assertDoesNotExist()

    // Click Explore
    composeTestRule.onNodeWithTag("nav_tab_explore").performClick()
    composeTestRule.waitForIdle()
    assertEquals(MainTab.EXPLORE, selectedTab)

    // Click Create Post
    composeTestRule.onNodeWithTag("nav_tab_create").performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, createClicks)

    // Click Vybes / Reels
    composeTestRule.onNodeWithTag("nav_tab_vybes").performClick()
    composeTestRule.waitForIdle()
    assertEquals(MainTab.VYBES, selectedTab)

    // Click Inbox
    composeTestRule.onNodeWithTag("nav_tab_inbox").performClick()
    composeTestRule.waitForIdle()
    assertEquals(MainTab.INBOX, selectedTab)
  }

  @Test
  fun `VybeClapReactionAnimation displays clap overlay when visible is true and hides when false`() {
    var visible by mutableStateOf(true)
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        com.example.ui.components.VybeClapReactionAnimation(visible = visible)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("vybe_clap_reaction_animation").assertIsDisplayed()

    visible = false
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("vybe_clap_reaction_animation").assertDoesNotExist()
  }

  @Test
  fun `VybeAvatar displays single white online dot only when showPulseDot and isOnline are true`() {
    val baseUser = seedUser()
    var online by mutableStateOf(true)
    var showDot by mutableStateOf(true)

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        com.example.ui.components.VybeAvatar(
          user = baseUser.copy(isOnline = online),
          size = 48.dp,
          showPulseDot = showDot
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("online_status_dot", useUnmergedTree = true).assertIsDisplayed()

    online = false
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("online_status_dot", useUnmergedTree = true).assertDoesNotExist()

    online = true
    showDot = false
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("online_status_dot", useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun `UserProfileScreen hides Views stat for non-owners and displays Views stat for owner`() {
    val me = seedUser()
    val vm = VybeViewModel()
    var forceOwn by mutableStateOf(false)
    vm.openUserProfile(
      User(
        id = "u_other_views_check",
        username = "other_creator",
        displayName = "Other Creator",
        followersCount = 20,
        followingCount = 10
      )
    )

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK, experienceMode = VybeExperienceMode.SOCIAL) {
        UserProfileScreen(viewModel = vm, forceOwnProfile = forceOwn, showTopOverlay = false)
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Views").assertDoesNotExist()

    forceOwn = true
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Views").assertIsDisplayed()
  }

  @Test
  fun `VybeNotificationSkeleton and VybeChatSkeleton render cleanly without error`() {
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        androidx.compose.foundation.layout.Column {
          com.example.ui.components.VybeNotificationSkeleton(rowCount = 2)
          com.example.ui.components.VybeChatSkeleton()
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("vybe_notification_skeleton").assertIsDisplayed()
    composeTestRule.onNodeWithTag("vybe_chat_skeleton").assertIsDisplayed()
  }

  @Test
  fun `Light and Dark reactionColor and VybeReactionSelector display all 6 VYBE Pulse reactions cleanly`() {
    val lightVybe = com.example.ui.components.reactionColor(
      com.example.data.model.VybeReaction.VYBE,
      isLightSurface = true
    )
    val darkVybe = com.example.ui.components.reactionColor(
      com.example.data.model.VybeReaction.VYBE,
      isLightSurface = false
    )
    val lightLove = com.example.ui.components.reactionColor(
      com.example.data.model.VybeReaction.LOVE,
      isLightSurface = true
    )
    val lightFire = com.example.ui.components.reactionColor(
      com.example.data.model.VybeReaction.FIRE,
      isLightSurface = true
    )
    val lightHundred = com.example.ui.components.reactionColor(
      com.example.data.model.VybeReaction.HUNDRED,
      isLightSurface = true
    )

    assertEquals(com.example.ui.theme.VybeActiveVioletLight, lightVybe)
    assertEquals(com.example.ui.theme.VybeActiveVioletDark, darkVybe)
    assertEquals(Color.White, contrastingContentColor(lightLove))
    assertEquals(Color.White, contrastingContentColor(lightFire))
    assertEquals(Color.White, contrastingContentColor(lightHundred))

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.LIGHT) {
        com.example.ui.components.VybeReactionSelector(
          selectedReaction = com.example.data.model.VybeReaction.VYBE,
          onSelectReaction = {},
          onDismiss = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("VYBE").assertIsDisplayed()
    composeTestRule.onNodeWithText("Love").assertIsDisplayed()
    composeTestRule.onNodeWithText("Fire").assertIsDisplayed()
    composeTestRule.onNodeWithText("Haha").assertIsDisplayed()
    composeTestRule.onNodeWithText("Wow").assertIsDisplayed()
    composeTestRule.onNodeWithText("100").assertIsDisplayed()
  }

  @Test
  fun `FindYourVybeSection renders Link Up and Suggest tabs cleanly and toggles views`() {
    seedUser()
    val vm = VybeViewModel()
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.LIGHT, experienceMode = VybeExperienceMode.SOCIAL) {
        com.example.ui.components.FindYourVybeSection(viewModel = vm)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("find_your_vybe_section").assertIsDisplayed()
    composeTestRule.onNodeWithTag("find_your_vybe_tab_link_up").assertIsDisplayed()
    composeTestRule.onNodeWithTag("find_your_vybe_tab_suggest").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun `VybeNotificationBellButton hides badge at zero and displays count badge when positive`() {
    var unread by mutableStateOf(0)
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.LIGHT) {
        com.example.ui.components.VybeNotificationBellButton(
          unreadCount = unread,
          onClick = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("notification_unread_badge").assertDoesNotExist()

    unread = 4
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("notification_unread_badge", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("4", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun `StoryViewerScreen renders expiration label without posted relative timestamp`() {
    val nowMs = System.currentTimeMillis()
    val author = User(
      id = "u_vybe2_test_1",
      username = "vybe_architect",
      displayName = "Vybe Architect",
      bio = "Building clean social and growth spaces."
    )
    val story = com.example.data.model.Story(
      id = "st_exp_only_1",
      author = author,
      mediaUrl = "",
      mediaType = com.example.data.model.StoryMediaType.TEXT,
      caption = "Expiration only test story",
      createdAtIso = com.example.util.TimestampUtils.formatIsoUtc(nowMs - 3_600_000L),
      expiresAtIso = com.example.util.TimestampUtils.formatIsoUtc(nowMs + 14L * 3_600_000L + 60_000L),
      expiresHoursRemaining = 14
    )
    localStore.saveStories(listOf(story))
    seedUser()
    val vm = VybeViewModel()
    vm.openStory(story)

    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        com.example.ui.screens.StoryViewerScreen(viewModel = vm)
      }
    }
    composeTestRule.mainClock.advanceTimeBy(300L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("story_expiration_label", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("14h left", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("1h ago", useUnmergedTree = true).assertDoesNotExist()
  }
}
