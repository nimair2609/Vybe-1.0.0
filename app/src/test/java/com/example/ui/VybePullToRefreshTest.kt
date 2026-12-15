package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode
import com.example.data.repository.VybeRepository
import com.example.ui.components.VybePullRefreshStage
import com.example.ui.components.VybePullToRefreshBox
import com.example.ui.components.VybePullToRefreshState
import com.example.ui.components.rememberVybePullToRefreshState
import com.example.ui.theme.VybeTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class VybePullToRefreshTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var repository: VybeRepository

  @Before
  fun setUp() {
    repository = VybeRepository.getInstance()
    repository.setOnlineForTest(true)
  }

  @After
  fun tearDown() {
    repository.setOnlineForTest(true)
  }

  @Test
  fun `normal pull past threshold triggers refreshing with VYBE logo then settles cleanly to idle on success`() {
    var refreshCalls = 0
    val gate = CompletableDeferred<Result<Unit>>()
    lateinit var ptrState: VybePullToRefreshState

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        ptrState = rememberVybePullToRefreshState(
          onRefresh = {
            refreshCalls++
            gate.await()
          }
        )
        VybePullToRefreshBox(
          onRefresh = {
            refreshCalls++
            gate.await()
          },
          state = ptrState,
          testTagPrefix = "feed_ptr"
        ) {
          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .testTag("test_feed_list")
          ) {
            items(20) { idx ->
              Text(
                text = "Feed item $idx",
                modifier = Modifier
                  .fillMaxWidth()
                  .height(64.dp)
                  .padding(16.dp)
              )
            }
          }
        }
      }
    }

    composeTestRule.waitForIdle()
    assertEquals(VybePullRefreshStage.IDLE, ptrState.stage)

    // Pull smoothly downward past threshold
    composeTestRule.onNodeWithTag("test_feed_list").performTouchInput {
      down(Offset(centerX, 120f))
      repeat(10) {
        moveBy(Offset(0f, 32f))
        advanceEventTime(16L)
      }
      up()
    }
    composeTestRule.waitForIdle()

    assertEquals(1, refreshCalls)
    assertEquals(VybePullRefreshStage.REFRESHING, ptrState.stage)
    composeTestRule.onNodeWithTag("feed_ptr_indicator").assertIsDisplayed()
    composeTestRule.onNodeWithTag("feed_ptr_medallion").assertIsDisplayed()
    composeTestRule.onNodeWithTag("feed_ptr_logo").assertIsDisplayed()

    // Complete network refresh
    gate.complete(Result.success(Unit))
    composeTestRule.mainClock.advanceTimeBy(1200L)
    composeTestRule.waitForIdle()

    assertEquals(VybePullRefreshStage.IDLE, ptrState.stage)
    assertEquals(0f, ptrState.currentOffsetPx, 0.5f)
    composeTestRule.onNodeWithTag("feed_ptr_indicator").assertDoesNotExist()
  }

  @Test
  fun `short pull below threshold collapses without triggering refresh`() {
    var refreshCalls = 0
    lateinit var ptrState: VybePullToRefreshState

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.LIGHT) {
        ptrState = rememberVybePullToRefreshState(
          onRefresh = {
            refreshCalls++
            Result.success(Unit)
          }
        )
        VybePullToRefreshBox(
          onRefresh = { Result.success(Unit) },
          state = ptrState,
          testTagPrefix = "short_ptr"
        ) {
          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .testTag("short_list")
          ) {
            items(12) { idx ->
              Text(
                text = "Post $idx",
                modifier = Modifier.fillMaxWidth().height(56.dp)
              )
            }
          }
        }
      }
    }

    composeTestRule.onNodeWithTag("short_list").performTouchInput {
      down(Offset(centerX, 100f))
      moveBy(Offset(0f, 40f))
      advanceEventTime(16L)
      moveBy(Offset(0f, 30f))
      advanceEventTime(16L)
    }
    composeTestRule.waitForIdle()
    assertEquals(VybePullRefreshStage.PULLING, ptrState.stage)
    assertTrue(ptrState.pullProgress in 0.05f..0.95f)

    composeTestRule.onNodeWithTag("short_list").performTouchInput {
      up()
    }

    composeTestRule.mainClock.advanceTimeBy(800L)
    composeTestRule.waitForIdle()

    assertEquals(0, refreshCalls)
    assertEquals(VybePullRefreshStage.IDLE, ptrState.stage)
    assertEquals(0f, ptrState.currentOffsetPx, 0.5f)
  }

  @Test
  fun `long exaggerated pull clamps safely at maxPullPx and triggers single refresh`() {
    var refreshCalls = 0
    lateinit var ptrState: VybePullToRefreshState

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        ptrState = rememberVybePullToRefreshState(
          onRefresh = {
            refreshCalls++
            Result.success(Unit)
          }
        )
        VybePullToRefreshBox(
          onRefresh = { Result.success(Unit) },
          state = ptrState,
          testTagPrefix = "long_ptr"
        ) {
          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .testTag("long_list")
          ) {
            items(10) { idx ->
              Text("Row $idx", modifier = Modifier.fillMaxWidth().height(60.dp))
            }
          }
        }
      }
    }

    composeTestRule.onNodeWithTag("long_list").performTouchInput {
      down(Offset(centerX, 80f))
      repeat(14) {
        moveBy(Offset(0f, 55f))
        advanceEventTime(16L)
      }
    }
    composeTestRule.waitForIdle()
    assertTrue(ptrState.currentOffsetPx <= ptrState.maxPullPx + 0.5f)
    assertEquals(VybePullRefreshStage.THRESHOLD_READY, ptrState.stage)

    composeTestRule.onNodeWithTag("long_list").performTouchInput {
      up()
    }

    composeTestRule.mainClock.advanceTimeBy(1200L)
    composeTestRule.waitForIdle()

    assertEquals(1, refreshCalls)
    assertEquals(VybePullRefreshStage.IDLE, ptrState.stage)
  }

  @Test
  fun `rapid repeated pulls and concurrent triggers prevent duplicate active requests`() {
    var refreshCalls = 0
    val firstGate = CompletableDeferred<Result<Unit>>()
    val secondGate = CompletableDeferred<Result<Unit>>()
    lateinit var ptrState: VybePullToRefreshState

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        ptrState = rememberVybePullToRefreshState(
          onRefresh = {
            val callIndex = ++refreshCalls
            if (callIndex == 1) firstGate.await() else secondGate.await()
          }
        )
        VybePullToRefreshBox(
          onRefresh = { Result.success(Unit) },
          state = ptrState,
          testTagPrefix = "rapid_ptr"
        ) {
          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .testTag("rapid_list")
          ) {
            items(10) { idx ->
              Text("Item $idx", modifier = Modifier.fillMaxWidth().height(56.dp))
            }
          }
        }
      }
    }

    // Trigger initial pull-to-refresh
    composeTestRule.onNodeWithTag("rapid_list").performTouchInput {
      down(Offset(centerX, 80f))
      repeat(10) {
        moveBy(Offset(0f, 34f))
        advanceEventTime(16L)
      }
      up()
    }
    composeTestRule.waitForIdle()
    assertEquals(1, refreshCalls)
    assertEquals(VybePullRefreshStage.REFRESHING, ptrState.stage)

    // Rapid duplicate triggers while active MUST NOT fire extra refreshes
    ptrState.triggerRefresh()
    ptrState.triggerRefresh()
    composeTestRule.onNodeWithTag("rapid_list").performTouchInput {
      down(Offset(centerX, 80f))
      repeat(8) {
        moveBy(Offset(0f, 40f))
        advanceEventTime(16L)
      }
      up()
    }
    composeTestRule.waitForIdle()
    assertEquals("Concurrent pull attempts must be ignored while refreshing", 1, refreshCalls)

    // Complete first refresh -> only after returning to IDLE can a new refresh run
    firstGate.complete(Result.success(Unit))
    composeTestRule.mainClock.advanceTimeBy(1200L)
    composeTestRule.waitForIdle()
    assertEquals(VybePullRefreshStage.IDLE, ptrState.stage)

    ptrState.triggerRefresh()
    composeTestRule.waitForIdle()
    assertEquals(2, refreshCalls)
    secondGate.complete(Result.success(Unit))
    composeTestRule.mainClock.advanceTimeBy(1200L)
    composeTestRule.waitForIdle()
  }

  @Test
  fun `slow network stays cleanly in refreshing state and settles cleanly if disposed mid-flight`() {
    val slowGate = CompletableDeferred<Result<Unit>>()
    var showContent by mutableStateOf(true)
    lateinit var ptrState: VybePullToRefreshState

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        if (showContent) {
          ptrState = rememberVybePullToRefreshState(
            onRefresh = { slowGate.await() }
          )
          VybePullToRefreshBox(
            onRefresh = { slowGate.await() },
            state = ptrState,
            testTagPrefix = "slow_ptr"
          ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
              items(5) { idx ->
                Text("Slow item $idx", modifier = Modifier.fillMaxWidth().height(56.dp))
              }
            }
          }
        }
      }
    }

    ptrState.triggerRefresh()
    composeTestRule.mainClock.advanceTimeBy(4500L)
    composeTestRule.waitForIdle()

    // Still smoothly in REFRESHING while network response is slow
    assertEquals(VybePullRefreshStage.REFRESHING, ptrState.stage)
    composeTestRule.onNodeWithTag("slow_ptr_indicator").assertIsDisplayed()

    // Navigate away / dispose mid-refresh must cancel cleanly without crashing
    showContent = false
    composeTestRule.waitForIdle()
    slowGate.complete(Result.success(Unit))
    composeTestRule.waitForIdle()
  }

  @Test
  fun `offline refresh returns failure immediately across all scoped repository modules and recovers via UI retry`() = runBlocking {
    repository.setOnlineForTest(false)

    val moduleResults = listOf(
      repository.refreshFeedModule(),
      repository.refreshGrowModule(),
      repository.refreshExploreModule(),
      repository.refreshNotificationsModule(),
      repository.refreshInboxModule(),
      repository.refreshProfileModule()
    )
    assertTrue("All offline module refreshes must fail immediately", moduleResults.all { it.isFailure })

    // Now verify end-to-end UI offline failure -> online retry recovery
    repository.setOnlineForTest(false)
    var simulateRestoredOnline by mutableStateOf(false)
    lateinit var ptrState: VybePullToRefreshState
    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        ptrState = rememberVybePullToRefreshState(
          onRefresh = {
            if (!simulateRestoredOnline) {
              repository.refreshFeedModule()
            } else {
              Result.success(Unit)
            }
          }
        )
        VybePullToRefreshBox(
          onRefresh = { Result.success(Unit) },
          state = ptrState,
          testTagPrefix = "offline_ptr"
        ) {
          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .testTag("offline_list")
          ) {
            items(4) { idx ->
              Text("Cached post $idx", modifier = Modifier.fillMaxWidth().height(56.dp))
            }
          }
        }
      }
    }

    ptrState.triggerRefresh()
    composeTestRule.mainClock.advanceTimeBy(900L)
    composeTestRule.waitForIdle()

    assertEquals(VybePullRefreshStage.FAILURE, ptrState.stage)
    assertEquals(0f, ptrState.currentOffsetPx, 0.5f)
    composeTestRule.onNodeWithTag("offline_ptr_error_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("offline_ptr_retry_button")
      .assertIsDisplayed()
      .assertHeightIsAtLeast(48.dp)

    // Restore connectivity & tap Retry
    repository.setOnlineForTest(true)
    simulateRestoredOnline = true
    composeTestRule.onNodeWithTag("offline_ptr_retry_button").performClick()
    composeTestRule.mainClock.advanceTimeBy(1200L)
    composeTestRule.waitForIdle()

    assertEquals(VybePullRefreshStage.IDLE, ptrState.stage)
    composeTestRule.onNodeWithTag("offline_ptr_error_banner").assertDoesNotExist()
  }

  @Test
  fun `API failure stops animation restores position shows error and allows retry or dismiss`() {
    var shouldFail = true
    var attempts = 0
    lateinit var ptrState: VybePullToRefreshState

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.LIGHT) {
        ptrState = rememberVybePullToRefreshState(
          onRefresh = {
            attempts++
            if (shouldFail) {
              Result.failure(IllegalStateException("Unable to sync feed (503)"))
            } else {
              Result.success(Unit)
            }
          }
        )
        VybePullToRefreshBox(
          onRefresh = { Result.success(Unit) },
          state = ptrState,
          testTagPrefix = "api_err_ptr"
        ) {
          LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(6) { idx ->
              Text("Post $idx", modifier = Modifier.fillMaxWidth().height(52.dp))
            }
          }
        }
      }
    }

    ptrState.triggerRefresh()
    composeTestRule.mainClock.advanceTimeBy(900L)
    composeTestRule.waitForIdle()

    assertEquals(1, attempts)
    assertEquals(VybePullRefreshStage.FAILURE, ptrState.stage)
    assertEquals(0f, ptrState.currentOffsetPx, 0.5f)
    composeTestRule.onNodeWithTag("api_err_ptr_indicator").assertDoesNotExist()
    composeTestRule.onNodeWithTag("api_err_ptr_error_banner").assertIsDisplayed()
    composeTestRule.onNodeWithText("Unable to sync feed (503)").assertIsDisplayed()
    composeTestRule.onNodeWithTag("api_err_ptr_dismiss_button")
      .assertIsDisplayed()
      .assertWidthIsAtLeast(48.dp)
      .assertHeightIsAtLeast(48.dp)

    // Dismiss then re-trigger and recover
    composeTestRule.onNodeWithTag("api_err_ptr_dismiss_button").performClick()
    composeTestRule.mainClock.advanceTimeBy(400L)
    composeTestRule.waitForIdle()
    assertEquals(VybePullRefreshStage.IDLE, ptrState.stage)
    composeTestRule.onNodeWithTag("api_err_ptr_error_banner").assertDoesNotExist()

    // Trigger failure once more then tap Retry after fixing server
    ptrState.triggerRefresh()
    composeTestRule.mainClock.advanceTimeBy(800L)
    composeTestRule.waitForIdle()
    assertEquals(VybePullRefreshStage.FAILURE, ptrState.stage)

    shouldFail = false
    composeTestRule.onNodeWithTag("api_err_ptr_retry_button").performClick()
    composeTestRule.mainClock.advanceTimeBy(1200L)
    composeTestRule.waitForIdle()

    assertEquals(3, attempts)
    assertEquals(VybePullRefreshStage.IDLE, ptrState.stage)
    composeTestRule.onNodeWithTag("api_err_ptr_error_banner").assertDoesNotExist()
  }

  @Test
  fun `empty feed lazy list supports pull to refresh cleanly`() {
    var refreshCalls = 0
    lateinit var ptrState: VybePullToRefreshState

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        ptrState = rememberVybePullToRefreshState(
          onRefresh = {
            refreshCalls++
            Result.success(Unit)
          }
        )
        VybePullToRefreshBox(
          onRefresh = { Result.success(Unit) },
          state = ptrState,
          testTagPrefix = "empty_ptr"
        ) {
          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .testTag("empty_feed_list")
          ) {
            item {
              Box(
                modifier = Modifier
                  .fillParentMaxHeight()
                  .fillMaxWidth()
              ) {
                Text("No notifications yet", modifier = Modifier.padding(24.dp))
              }
            }
          }
        }
      }
    }

    composeTestRule.onNodeWithTag("empty_feed_list").performTouchInput {
      down(Offset(centerX, 120f))
      repeat(10) {
        moveBy(Offset(0f, 34f))
        advanceEventTime(16L)
      }
      up()
    }
    composeTestRule.mainClock.advanceTimeBy(1200L)
    composeTestRule.waitForIdle()

    assertEquals(1, refreshCalls)
    assertEquals(VybePullRefreshStage.IDLE, ptrState.stage)
  }

  @Test
  fun `pull to refresh adapts across narrow compact and wide tablet viewports in both themes`() {
    var compactDarkRefreshed = 0
    var tabletLightRefreshed = 0
    var useWideLight by mutableStateOf(false)

    composeTestRule.setContent {
      VybeTheme(themeMode = if (useWideLight) AppThemeMode.LIGHT else AppThemeMode.DARK) {
        Box(
          modifier = Modifier
            .width(if (useWideLight) 840.dp else 320.dp)
            .height(640.dp)
        ) {
          VybePullToRefreshBox(
            onRefresh = {
              if (useWideLight) tabletLightRefreshed++ else compactDarkRefreshed++
              Result.success(Unit)
            },
            testTagPrefix = "responsive_ptr"
          ) {
            LazyColumn(
              modifier = Modifier
                .fillMaxSize()
                .testTag("responsive_list")
            ) {
              items(10) { idx ->
                Text("Card $idx", modifier = Modifier.fillMaxWidth().height(56.dp))
              }
            }
          }
        }
      }
    }

    composeTestRule.onNodeWithTag("responsive_list").performTouchInput {
      down(Offset(centerX, 100f))
      repeat(10) {
        moveBy(Offset(0f, 34f))
        advanceEventTime(16L)
      }
      up()
    }
    composeTestRule.mainClock.advanceTimeBy(1200L)
    composeTestRule.waitForIdle()
    assertEquals(1, compactDarkRefreshed)

    useWideLight = true
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("responsive_list").performTouchInput {
      down(Offset(centerX, 100f))
      repeat(10) {
        moveBy(Offset(0f, 34f))
        advanceEventTime(16L)
      }
      up()
    }
    composeTestRule.mainClock.advanceTimeBy(1200L)
    composeTestRule.waitForIdle()
    assertEquals(1, tabletLightRefreshed)
  }

  @Test
  fun `nested horizontal carousel swipes never falsely trigger pull to refresh`() {
    var refreshCalls = 0
    lateinit var ptrState: VybePullToRefreshState

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        ptrState = rememberVybePullToRefreshState(
          onRefresh = {
            refreshCalls++
            Result.success(Unit)
          }
        )
        VybePullToRefreshBox(
          onRefresh = { Result.success(Unit) },
          state = ptrState,
          testTagPrefix = "nested_ptr"
        ) {
          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .testTag("nested_feed_list")
          ) {
            item {
              LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(92.dp)
                  .testTag("nested_story_tray")
              ) {
                items(12) { idx ->
                  Text(
                    text = "Story $idx",
                    modifier = Modifier
                      .width(90.dp)
                      .height(76.dp)
                      .padding(8.dp)
                  )
                }
              }
            }
            items(20) { idx ->
              Text(
                text = "Feed row $idx",
                modifier = Modifier
                  .fillMaxWidth()
                  .height(72.dp)
                  .padding(16.dp)
              )
            }
          }
        }
      }
    }

    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("nested_story_tray").performTouchInput {
      swipeLeft()
      swipeRight()
    }
    composeTestRule.waitForIdle()
    assertEquals(0, refreshCalls)
    assertEquals(VybePullRefreshStage.IDLE, ptrState.stage)
  }

  @Test
  fun `scrolled down feed scrolls list upward first without falsely triggering refresh`() {
    var refreshCalls = 0
    lateinit var listState: LazyListState
    lateinit var ptrState: VybePullToRefreshState

    composeTestRule.setContent {
      VybeTheme(themeMode = AppThemeMode.DARK) {
        listState = rememberLazyListState()
        LaunchedEffect(Unit) {
          listState.scrollToItem(18)
        }
        ptrState = rememberVybePullToRefreshState(
          onRefresh = {
            refreshCalls++
            Result.success(Unit)
          }
        )
        VybePullToRefreshBox(
          onRefresh = { Result.success(Unit) },
          state = ptrState,
          testTagPrefix = "nested_ptr_scrolled"
        ) {
          LazyColumn(
            state = listState,
            modifier = Modifier
              .fillMaxSize()
              .testTag("scrolled_feed_list")
          ) {
            items(30) { idx ->
              Text(
                text = "Feed row $idx",
                modifier = Modifier
                  .fillMaxWidth()
                  .height(80.dp)
                  .padding(16.dp)
              )
            }
          }
        }
      }
    }

    composeTestRule.waitForIdle()
    val indexBefore = listState.firstVisibleItemIndex
    assertTrue("List should start scrolled down", indexBefore >= 10)

    composeTestRule.onNodeWithTag("scrolled_feed_list").performTouchInput {
      down(Offset(centerX, 150f))
      repeat(5) {
        moveBy(Offset(0f, 45f))
        advanceEventTime(16L)
      }
      up()
    }
    composeTestRule.waitForIdle()

    assertTrue("Downward drag mid-feed must scroll toward top", listState.firstVisibleItemIndex < indexBefore)
    assertEquals(0, refreshCalls)
    assertFalse(ptrState.isRefreshing)
  }
}
