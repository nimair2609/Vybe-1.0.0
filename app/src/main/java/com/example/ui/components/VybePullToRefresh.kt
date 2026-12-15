package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalVybePalette
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.VybeBrandBlue
import com.example.ui.theme.VybeBrandCyan
import com.example.ui.theme.VybeBrandMagenta
import com.example.ui.theme.VybeBrandViolet
import com.example.ui.theme.VybePulseIndigoMid
import com.example.ui.theme.VybeTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Explicit 5-stage lifecycle for VYBE's custom branded pull-to-refresh experience.
 */
enum class VybePullRefreshStage {
  IDLE,
  PULLING,
  THRESHOLD_READY,
  REFRESHING,
  SUCCESS,
  FAILURE
}

private val VybePtrCyan = VybeBrandCyan
private val VybePtrBlue = VybeBrandBlue
private val VybePtrIndigo = VybePulseIndigoMid
private val VybePtrViolet = VybeBrandViolet
private val VybePtrMagenta = VybeBrandMagenta
private val VybePtrParticleCore = Color(0xFFFFFFFF)

@Stable
class VybePullToRefreshState(
  internal val scope: CoroutineScope,
  internal val thresholdPx: Float,
  internal val restingOffsetPx: Float,
  internal val maxPullPx: Float,
  private val reducedMotion: Boolean,
  private val defaultErrorMessage: String,
  private val onRefreshProvider: () -> (suspend () -> Result<Unit>),
  private val onThresholdCrossed: () -> Unit
) {
  var stage by mutableStateOf(VybePullRefreshStage.IDLE)
    internal set

  var errorMessage by mutableStateOf<String?>(null)
    internal set

  internal val offsetAnimatable = Animatable(0f)

  internal var enabled: Boolean = true
  private var activeRefreshJob: Job? = null
  private var settleJob: Job? = null
  private var didHapticForCurrentPull = false
  private var dragOffsetPx: Float = 0f

  val currentOffsetPx: Float
    get() = offsetAnimatable.value

  val pullProgress: Float
    get() = if (thresholdPx <= 0f) 0f else (offsetAnimatable.value / thresholdPx).coerceIn(0f, 1f)

  val isRefreshing: Boolean
    get() = stage == VybePullRefreshStage.REFRESHING

  val isBusy: Boolean
    get() = stage == VybePullRefreshStage.REFRESHING || stage == VybePullRefreshStage.SUCCESS

  internal fun onPullDelta(rawDeltaY: Float): Float {
    if (!enabled || isBusy) return 0f

    settleJob?.cancel()
    if (stage == VybePullRefreshStage.FAILURE) {
      errorMessage = null
    }

    val current = maxOf(offsetAnimatable.value, dragOffsetPx)
    val next = if (rawDeltaY > 0f) {
      val progressRatio = (current / maxPullPx).coerceIn(0f, 1f)
      val damping = (0.72f - progressRatio * 0.48f).coerceIn(0.22f, 0.72f)
      (current + rawDeltaY * damping).coerceIn(0f, maxPullPx)
    } else {
      (current + rawDeltaY * 0.78f).coerceIn(0f, maxPullPx)
    }
    dragOffsetPx = next

    scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
      offsetAnimatable.snapTo(next)
    }

    val reachedThreshold = next >= thresholdPx
    if (reachedThreshold && !didHapticForCurrentPull) {
      didHapticForCurrentPull = true
      onThresholdCrossed()
    } else if (!reachedThreshold) {
      didHapticForCurrentPull = false
    }

    stage = when {
      next <= 0.5f -> VybePullRefreshStage.IDLE
      reachedThreshold -> VybePullRefreshStage.THRESHOLD_READY
      else -> VybePullRefreshStage.PULLING
    }

    return rawDeltaY
  }

  internal fun onRelease() {
    if (isBusy) return

    didHapticForCurrentPull = false
    val releaseOffset = maxOf(offsetAnimatable.value, dragOffsetPx)
    dragOffsetPx = 0f
    if (releaseOffset >= thresholdPx) {
      triggerRefreshInternal()
    } else if (releaseOffset > 0f) {
      collapseToIdle()
    } else {
      stage = VybePullRefreshStage.IDLE
    }
  }

  /**
   * Programmatically starts a refresh (e.g., from a toolbar refresh icon or retry button).
   * Prevents duplicate concurrent executions if a refresh is already active.
   */
  fun triggerRefresh() {
    if (!enabled || isBusy || activeRefreshJob?.isActive == true) return
    triggerRefreshInternal()
  }

  /**
   * Retries a failed refresh cleanly.
   */
  fun retry() {
    triggerRefresh()
  }

  fun dismissError() {
    if (stage == VybePullRefreshStage.FAILURE) {
      errorMessage = null
      stage = VybePullRefreshStage.IDLE
    }
  }

  private fun collapseToIdle() {
    settleJob?.cancel()
    settleJob = scope.launch {
      try {
        offsetAnimatable.animateTo(
          targetValue = 0f,
          animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
          )
        )
      } finally {
        if (!isBusy) {
          stage = if (errorMessage != null) VybePullRefreshStage.FAILURE else VybePullRefreshStage.IDLE
        }
      }
    }
  }

  private fun triggerRefreshInternal() {
    if (activeRefreshJob?.isActive == true) return

    settleJob?.cancel()
    errorMessage = null
    stage = VybePullRefreshStage.REFRESHING

    activeRefreshJob = scope.launch {
      try {
        launch {
          offsetAnimatable.animateTo(
            targetValue = restingOffsetPx,
            animationSpec = spring(
              dampingRatio = Spring.DampingRatioNoBouncy,
              stiffness = Spring.StiffnessMediumLow
            )
          )
        }

        val result = try {
          onRefreshProvider().invoke()
        } catch (ce: CancellationException) {
          throw ce
        } catch (t: Throwable) {
          Result.failure(t)
        }

        if (result.isSuccess) {
          // Stage 4: Subtle success confirmation & immediate smooth return
          stage = VybePullRefreshStage.SUCCESS
          delay(if (reducedMotion) 60L else 220L)
          offsetAnimatable.animateTo(
            targetValue = 0f,
            animationSpec = tween(
              durationMillis = if (reducedMotion) 90 else 220,
              easing = FastOutSlowInEasing
            )
          )
          stage = VybePullRefreshStage.IDLE
        } else {
          // Stage 5: Stop animation, restore feed position, surface retry
          val msg = result.exceptionOrNull()?.message
            ?.takeIf { it.isNotBlank() }
            ?: defaultErrorMessage
          errorMessage = msg
          stage = VybePullRefreshStage.FAILURE
          offsetAnimatable.animateTo(
            targetValue = 0f,
            animationSpec = tween(
              durationMillis = if (reducedMotion) 90 else 200,
              easing = FastOutSlowInEasing
            )
          )
        }
      } catch (ce: CancellationException) {
        stage = VybePullRefreshStage.IDLE
        throw ce
      } finally {
        activeRefreshJob = null
      }
    }
  }
}

@Composable
fun rememberVybePullToRefreshState(
  onRefresh: suspend () -> Result<Unit>,
  refreshThreshold: Dp = 84.dp,
  restingIndicatorHeight: Dp = 72.dp,
  maxPullDistance: Dp = 152.dp
): VybePullToRefreshState {
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current
  val hapticFeedback = LocalHapticFeedback.current
  val reducedMotion = rememberVybeReducedMotion()
  val defaultErrorMsg = stringResource(R.string.ptr_error_default)
  val latestOnRefresh by rememberUpdatedState(onRefresh)

  val thresholdPx = with(density) { refreshThreshold.toPx() }
  val restingPx = with(density) { restingIndicatorHeight.toPx() }
  val maxPullPx = with(density) { maxPullDistance.toPx() }

  return remember(scope, thresholdPx, restingPx, maxPullPx, reducedMotion, defaultErrorMsg) {
    VybePullToRefreshState(
      scope = scope,
      thresholdPx = thresholdPx,
      restingOffsetPx = restingPx,
      maxPullPx = maxPullPx,
      reducedMotion = reducedMotion,
      defaultErrorMessage = defaultErrorMsg,
      onRefreshProvider = { latestOnRefresh },
      onThresholdCrossed = {
        try {
          hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } catch (_: Exception) {
          // Safely ignore devices without haptic hardware
        }
      }
    )
  }
}

/**
 * Branded VYBE Pull-to-Refresh container that replaces stock Material spinners with
 * the VYBE logo + orbiting electric blue-to-violet glowing particle system.
 *
 * Preserves child scroll positions, ignores horizontal drags (carousels/chips/pagers),
 * prevents duplicate concurrent refreshes, and provides accessible Stage 5 retry recovery.
 */
@Composable
fun VybePullToRefreshBox(
  onRefresh: suspend () -> Result<Unit>,
  modifier: Modifier = Modifier,
  state: VybePullToRefreshState = rememberVybePullToRefreshState(onRefresh = onRefresh),
  enabled: Boolean = true,
  testTagPrefix: String = "vybe_ptr",
  content: @Composable BoxScope.() -> Unit
) {
  state.enabled = enabled
  val palette = LocalVybePalette.current
  val density = LocalDensity.current
  val reducedMotion = rememberVybeReducedMotion()

  val nestedScrollConnection = remember(state) {
    object : NestedScrollConnection {
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!state.enabled || state.isBusy) return Offset.Zero
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (state.currentOffsetPx > 0f && available.y < 0f && abs(available.y) > abs(available.x)) {
          val prevOffset = state.currentOffsetPx
          state.onPullDelta(available.y)
          val closedFraction = (prevOffset / 0.78f).coerceAtMost(-available.y)
          return Offset(0f, -closedFraction)
        }
        return Offset.Zero
      }

      override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
      ): Offset {
        if (!state.enabled || state.isBusy) return Offset.Zero
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (available.y <= 0.5f) return Offset.Zero
        if (abs(available.y) <= abs(available.x)) return Offset.Zero

        state.onPullDelta(available.y)
        return Offset(0f, available.y)
      }

      override suspend fun onPreFling(available: Velocity): Velocity {
        if (state.currentOffsetPx > 0f && !state.isBusy) {
          state.onRelease()
          return Velocity(0f, available.y.coerceAtLeast(0f))
        }
        return Velocity.Zero
      }

      override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        if (state.currentOffsetPx > 0f && !state.isBusy) {
          state.onRelease()
        }
        return Velocity.Zero
      }
    }
  }

  val visualOffsetPx = state.currentOffsetPx
  val showIndicator = visualOffsetPx > 1f ||
    state.stage == VybePullRefreshStage.REFRESHING ||
    state.stage == VybePullRefreshStage.SUCCESS

  val statusAnnouncement = when (state.stage) {
    VybePullRefreshStage.PULLING -> stringResource(R.string.ptr_pull_to_refresh_cd)
    VybePullRefreshStage.THRESHOLD_READY -> stringResource(R.string.ptr_release_to_refresh_cd)
    VybePullRefreshStage.REFRESHING -> stringResource(R.string.ptr_refreshing_cd)
    VybePullRefreshStage.SUCCESS -> stringResource(R.string.ptr_success_cd)
    VybePullRefreshStage.FAILURE -> state.errorMessage.orEmpty()
    VybePullRefreshStage.IDLE -> ""
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .clipToBounds()
      .nestedScroll(nestedScrollConnection)
      .testTag("${testTagPrefix}_container")
  ) {
    // Underlying scrollable content shifts smoothly downward with pull offset while keeping scroll state intact
    Box(
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
          translationY = visualOffsetPx
        }
    ) {
      content()
    }

    // Stage 1 – 4: VYBE Orbital Pull-to-Refresh Indicator Slot
    if (showIndicator) {
      val slotHeightDp = with(density) { visualOffsetPx.coerceAtLeast(0f).toDp() }
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxWidth()
          .height(slotHeightDp.coerceAtLeast(0.dp))
          .align(Alignment.TopCenter)
          .clipToBounds()
          .semantics {
            if (statusAnnouncement.isNotBlank()) {
              contentDescription = statusAnnouncement
              liveRegion = LiveRegionMode.Polite
            }
          }
          .testTag("${testTagPrefix}_indicator")
      ) {
        VybePullRefreshOrbitalMedallion(
          stage = state.stage,
          pullProgress = state.pullProgress,
          isDark = palette.isDark,
          reducedMotion = reducedMotion,
          testTagPrefix = testTagPrefix
        )
      }
    }

    // Stage 5: Clean Error Recovery Banner + 48dp Accessible Retry Action
    AnimatedVisibility(
      visible = state.stage == VybePullRefreshStage.FAILURE && !state.errorMessage.isNullOrBlank(),
      enter = fadeIn(tween(180)) + expandVertically(tween(200)),
      exit = fadeOut(tween(140)) + shrinkVertically(tween(160)),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
      VybePullRefreshErrorPill(
        message = state.errorMessage.orEmpty(),
        onRetry = { state.retry() },
        onDismiss = { state.dismissError() },
        testTagPrefix = testTagPrefix
      )
    }
  }
}

@Composable
private fun rememberPtrLifecycleStarted(): Boolean {
  val lifecycleOwner = LocalLifecycleOwner.current
  var isStarted by remember(lifecycleOwner) {
    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
  }
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, _ ->
      isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }
  return isStarted
}

@Composable
private fun VybePullRefreshOrbitalMedallion(
  stage: VybePullRefreshStage,
  pullProgress: Float,
  isDark: Boolean,
  reducedMotion: Boolean,
  testTagPrefix: String
) {
  val isLifecycleStarted = rememberPtrLifecycleStarted()
  val isRefreshing = stage == VybePullRefreshStage.REFRESHING
  val isSuccess = stage == VybePullRefreshStage.SUCCESS
  val isThreshold = stage == VybePullRefreshStage.THRESHOLD_READY
  val shouldSpin = isRefreshing && !reducedMotion && isLifecycleStarted

  // Stage 2 threshold confirmation pulse & subtle settle rotation
  val thresholdPulseScale = remember { Animatable(1f) }
  val thresholdLogoRotation = remember { Animatable(0f) }
  LaunchedEffect(isThreshold, isSuccess, reducedMotion) {
    if (reducedMotion) {
      thresholdPulseScale.snapTo(1f)
      thresholdLogoRotation.snapTo(0f)
      return@LaunchedEffect
    }
    when {
      isThreshold -> {
        launch {
          thresholdPulseScale.snapTo(0.95f)
          thresholdPulseScale.animateTo(1.13f, tween(130, easing = FastOutSlowInEasing))
          thresholdPulseScale.animateTo(1.0f, tween(140, easing = FastOutSlowInEasing))
        }
        launch {
          thresholdLogoRotation.snapTo(-10f)
          thresholdLogoRotation.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
        }
      }
      isSuccess -> {
        thresholdLogoRotation.snapTo(0f)
        thresholdPulseScale.animateTo(1.09f, tween(110, easing = FastOutSlowInEasing))
        thresholdPulseScale.animateTo(1.0f, tween(120, easing = FastOutSlowInEasing))
      }
      else -> {
        thresholdPulseScale.snapTo(1f)
        thresholdLogoRotation.snapTo(0f)
      }
    }
  }

  // Stage 3 continuous 60 FPS orbit rotation & glowing particle travel
  val orbitAngle: Float
  val glowBreath: Float
  if (shouldSpin) {
    val transition = rememberInfiniteTransition(label = "vybe_ptr_orbit_transition")
    val animatedAngle by transition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1220, easing = LinearEasing),
        repeatMode = RepeatMode.Restart
      ),
      label = "vybe_ptr_orbit_angle"
    )
    val animatedGlow by transition.animateFloat(
      initialValue = 0.76f,
      targetValue = 1.0f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse
      ),
      label = "vybe_ptr_glow_breath"
    )
    orbitAngle = animatedAngle
    glowBreath = animatedGlow
  } else {
    orbitAngle = -45f
    glowBreath = if (isSuccess) 1f else 0.88f
  }

  val revealProgress = when (stage) {
    VybePullRefreshStage.REFRESHING,
    VybePullRefreshStage.SUCCESS,
    VybePullRefreshStage.THRESHOLD_READY -> 1f
    VybePullRefreshStage.PULLING -> pullProgress.coerceIn(0f, 1f)
    VybePullRefreshStage.IDLE,
    VybePullRefreshStage.FAILURE -> 0f
  }

  val containerAlpha = when (stage) {
    VybePullRefreshStage.REFRESHING,
    VybePullRefreshStage.SUCCESS,
    VybePullRefreshStage.THRESHOLD_READY -> 1f
    VybePullRefreshStage.PULLING -> (revealProgress * 1.45f).coerceIn(0f, 1f)
    VybePullRefreshStage.IDLE,
    VybePullRefreshStage.FAILURE -> 0f
  }

  val logoScale = when (stage) {
    VybePullRefreshStage.PULLING -> 0.45f + 0.55f * revealProgress
    VybePullRefreshStage.THRESHOLD_READY,
    VybePullRefreshStage.SUCCESS -> thresholdPulseScale.value
    VybePullRefreshStage.REFRESHING -> 1.0f
    VybePullRefreshStage.IDLE,
    VybePullRefreshStage.FAILURE -> 0.45f
  }

  val logoRotation = if (stage == VybePullRefreshStage.THRESHOLD_READY) {
    thresholdLogoRotation.value
  } else {
    0f
  }

  val trackColor = remember(isDark) {
    if (isDark) Color(0xFF1A233B).copy(alpha = 0.78f) else Color(0xFFDCE2F2).copy(alpha = 0.85f)
  }
  val medallionFill = remember(isDark) {
    if (isDark) Color(0xFF0A0D18) else Color(0xFFFFFFFF)
  }
  val medallionBorder = remember(isDark) {
    if (isDark) Color(0xFF232B47) else Color(0xFFE2E8F5)
  }

  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(64.dp)
      .graphicsLayer { alpha = containerAlpha }
      .testTag("${testTagPrefix}_medallion")
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val center = Offset(size.width / 2f, size.height / 2f)
      val orbitDiameter = 46.dp.toPx().coerceAtMost(size.minDimension * 0.84f)
      val orbitRadius = orbitDiameter / 2f
      val strokePx = 2.6.dp.toPx()

      // Subtle blue-purple radial aura behind the medallion & orbit
      val auraAlphaBase = when {
        isSuccess -> 0.34f
        isRefreshing || isThreshold -> 0.28f * glowBreath
        else -> 0.22f * revealProgress
      }
      val auraRadius = orbitRadius * (1.35f + 0.08f * glowBreath)
      if (auraAlphaBase > 0.01f) {
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(
              VybePtrBlue.copy(alpha = auraAlphaBase * (if (isDark) 1f else 0.72f)),
              VybePtrViolet.copy(alpha = auraAlphaBase * (if (isDark) 0.72f else 0.52f)),
              Color.Transparent
            ),
            center = center,
            radius = auraRadius
          ),
          radius = auraRadius,
          center = center
        )
      }

      // Clean circular medallion backdrop behind the VYBE logo
      drawCircle(
        color = medallionFill,
        radius = orbitRadius * 0.84f,
        center = center
      )
      drawCircle(
        color = medallionBorder,
        radius = orbitRadius * 0.84f,
        center = center,
        style = Stroke(width = 0.9.dp.toPx())
      )

      // Subtle base orbit track
      drawCircle(
        color = trackColor,
        radius = orbitRadius,
        center = center,
        style = Stroke(width = strokePx * 0.72f)
      )

      val arcTopLeft = Offset(center.x - orbitRadius, center.y - orbitRadius)
      val arcSize = Size(orbitDiameter, orbitDiameter)

      when {
        isRefreshing -> {
          // Stage 3: Continuously rotating blue-electric-blue-violet orbit + traveling glowing particle
          rotate(degrees = orbitAngle, pivot = center) {
            drawArc(
              brush = Brush.sweepGradient(
                0.0f to Color.Transparent,
                0.22f to VybePtrViolet.copy(alpha = 0.28f),
                0.55f to VybePtrIndigo.copy(alpha = 0.75f),
                0.82f to VybePtrBlue.copy(alpha = 0.96f),
                1.0f to VybePtrCyan,
                center = center
              ),
              startAngle = 0f,
              sweepAngle = 360f,
              useCenter = false,
              topLeft = arcTopLeft,
              size = arcSize,
              style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Luminous particle at leading edge (angle = 0 rad in rotated coordinates)
            val particlePos = Offset(
              x = center.x + orbitRadius * cos(0.0).toFloat(),
              y = center.y + orbitRadius * sin(0.0).toFloat()
            )
            val haloRadius = strokePx * 3.6f
            drawCircle(
              brush = Brush.radialGradient(
                colors = listOf(
                  VybePtrCyan.copy(alpha = 0.90f * glowBreath),
                  VybePtrViolet.copy(alpha = 0.45f * glowBreath),
                  Color.Transparent
                ),
                center = particlePos,
                radius = haloRadius
              ),
              radius = haloRadius,
              center = particlePos
            )
            drawCircle(
              color = VybePtrParticleCore,
              radius = strokePx * 1.25f,
              center = particlePos
            )
          }
        }

        isSuccess -> {
          // Stage 4: Crisp completed full ring glow
          drawArc(
            brush = Brush.sweepGradient(
              0.0f to VybePtrCyan,
              0.35f to VybePtrBlue,
              0.70f to VybePtrIndigo,
              1.0f to VybePtrCyan,
              center = center
            ),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = strokePx * 1.15f, cap = StrokeCap.Round)
          )
        }

        else -> {
          // Stage 1 & 2: Progressive orbit formation following pull distance (0° -> 360°)
          val sweep = 360f * revealProgress
          if (sweep > 1f) {
            drawArc(
              brush = Brush.sweepGradient(
                0.0f to VybePtrViolet,
                0.35f to VybePtrIndigo,
                0.70f to VybePtrBlue,
                1.0f to VybePtrCyan,
                center = center
              ),
              startAngle = -90f,
              sweepAngle = sweep,
              useCenter = false,
              topLeft = arcTopLeft,
              size = arcSize,
              style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Leading tip spark along the forming arc
            val tipRad = (-90.0 + sweep) * PI / 180.0
            val tipCenter = Offset(
              x = center.x + orbitRadius * cos(tipRad).toFloat(),
              y = center.y + orbitRadius * sin(tipRad).toFloat()
            )
            val tipHalo = strokePx * (2.2f + 0.8f * revealProgress)
            drawCircle(
              brush = Brush.radialGradient(
                colors = listOf(
                  VybePtrCyan.copy(alpha = 0.85f * revealProgress),
                  VybePtrViolet.copy(alpha = 0.35f * revealProgress),
                  Color.Transparent
                ),
                center = tipCenter,
                radius = tipHalo
              ),
              radius = tipHalo,
              center = tipCenter
            )
            drawCircle(
              color = VybePtrParticleCore.copy(alpha = revealProgress),
              radius = strokePx * 1.05f,
              center = tipCenter
            )
          }
        }
      }
    }

    // Center original VYBE logo mark — scales with pull in Stage 1, pulses on threshold/success, stays steady in Stage 3
    Image(
      painter = painterResource(id = R.drawable.vybe_ribbon_v_transparent),
      contentDescription = null,
      contentScale = ContentScale.Fit,
      modifier = Modifier
        .size(22.dp)
        .graphicsLayer {
          scaleX = logoScale
          scaleY = logoScale
          rotationZ = logoRotation
        }
        .testTag("${testTagPrefix}_logo")
    )
  }
}

@Composable
private fun VybePullRefreshErrorPill(
  message: String,
  onRetry: () -> Unit,
  onDismiss: () -> Unit,
  testTagPrefix: String
) {
  val palette = LocalVybePalette.current
  Surface(
    color = if (palette.isDark) Color(0xFF0E1220) else palette.card,
    shape = RoundedCornerShape(VybeTokens.Radius.lg),
    border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.45f)),
    shadowElevation = 6.dp,
    modifier = Modifier
      .widthIn(max = 560.dp)
      .fillMaxWidth()
      .testTag("${testTagPrefix}_error_banner")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(34.dp)
          .clip(CircleShape)
          .background(palette.danger.copy(alpha = 0.14f))
      ) {
        Icon(
          imageVector = Icons.Outlined.WifiOff,
          contentDescription = null,
          tint = palette.danger,
          modifier = Modifier.size(18.dp)
        )
      }
      Spacer(modifier = Modifier.width(10.dp))
      Text(
        text = message,
        fontFamily = InterFontFamily,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = palette.textPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
          .weight(1f)
          .testTag("${testTagPrefix}_error_message")
      )
      Spacer(modifier = Modifier.width(8.dp))
      Button(
        onClick = onRetry,
        colors = ButtonDefaults.buttonColors(
          containerColor = VybePtrIndigo,
          contentColor = Color.White
        ),
        shape = RoundedCornerShape(VybeTokens.Radius.pill),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        modifier = Modifier
          .defaultMinSize(minHeight = 48.dp)
          .heightIn(min = 48.dp)
          .testTag("${testTagPrefix}_retry_button")
      ) {
        Icon(
          imageVector = Icons.Outlined.Refresh,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
          text = stringResource(R.string.ptr_retry_cta),
          fontFamily = PlusJakartaSansFontFamily,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          color = Color.White
        )
      }
      IconButton(
        onClick = onDismiss,
        modifier = Modifier
          .size(48.dp)
          .testTag("${testTagPrefix}_dismiss_button")
      ) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(R.string.ptr_dismiss_error_cd),
          tint = palette.textMuted,
          modifier = Modifier.size(16.dp)
        )
      }
    }
  }
}
