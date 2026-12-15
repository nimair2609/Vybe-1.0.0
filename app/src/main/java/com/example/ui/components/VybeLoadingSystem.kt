package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.LocalVybePalette
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.VybeTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Unified async UI state model for VYBE screens so loading, delayed loading,
 * background refreshing, empty states, and recoverable errors behave consistently
 * and never leave an infinite spinner after failure.
 */
sealed interface VybeAsyncUiState<out T> {
  data object Idle : VybeAsyncUiState<Nothing>
  data class InitialLoading(val message: String? = null) : VybeAsyncUiState<Nothing>
  data class Delayed(val message: String, val elapsedMillis: Long) : VybeAsyncUiState<Nothing>
  data class Refreshing<T>(val data: T) : VybeAsyncUiState<T>
  data class Success<T>(val data: T) : VybeAsyncUiState<T>
  data class Empty(val title: String, val subtitle: String) : VybeAsyncUiState<Nothing>
  data class Error(val message: String, val canRetry: Boolean = true) : VybeAsyncUiState<Nothing>
}

/**
 * Deterministic state resolver for collection-backed screens (Feed, Explore, Reels, Inbox, etc.).
 */
fun <T> resolveVybeCollectionUiState(
  items: List<T>,
  isLoading: Boolean,
  errorMessage: String?,
  isDelayed: Boolean = false,
  emptyTitle: String = "",
  emptySubtitle: String = "",
  loadingMessage: String? = null,
  delayedMessage: String = "Still connecting… Taking longer than usual",
  elapsedMillis: Long = 0L
): VybeAsyncUiState<List<T>> = when {
  items.isNotEmpty() && isLoading -> VybeAsyncUiState.Refreshing(items)
  items.isNotEmpty() -> VybeAsyncUiState.Success(items)
  !errorMessage.isNullOrBlank() && !isLoading -> VybeAsyncUiState.Error(errorMessage, canRetry = true)
  isLoading && isDelayed -> VybeAsyncUiState.Delayed(delayedMessage, elapsedMillis)
  isLoading -> VybeAsyncUiState.InitialLoading(loadingMessage)
  else -> VybeAsyncUiState.Empty(emptyTitle, emptySubtitle)
}

enum class VybeLoaderSize {
  COMPACT,
  MEDIUM,
  FULLSCREEN
}

private val VybeBackdropMidnight = Color(0xFF04060E)
private val VybeElectricBlue = Color(0xFF2563EB)
private val VybeElectricSky = Color(0xFF38BDF8)
private val VybeOrbitViolet = Color(0xFF7C3AED)
private val VybeOrbitIndigo = Color(0xFF5B4BFF)
private val VybeParticleCore = Color(0xFFFFFFFF)

/**
 * Tracks whether a loading operation has exceeded [thresholdMs] while still active.
 */
@Composable
fun rememberDelayedLoadingFlag(
  isLoading: Boolean,
  thresholdMs: Long = 5_000L
): Boolean {
  var isDelayed by remember { mutableStateOf(false) }
  LaunchedEffect(isLoading, thresholdMs) {
    if (!isLoading) {
      isDelayed = false
    } else {
      isDelayed = false
      delay(thresholdMs)
      isDelayed = true
    }
  }
  return isDelayed
}

@Composable
private fun rememberLifecycleAtLeastStarted(): Boolean {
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

/**
 * Signature VYBE animated orbital loader inspired by the electric-blue & violet orbit ring
 * with a travelling glowing particle around the unmodified VYBE V emblem.
 *
 * - Runs smoothly at 60 FPS using pre-allocated brushes and GPU-friendly rotation.
 * - Pauses automatically when lifecycle drops below STARTED or [isVisible] is false.
 * - Respects system reduced-motion accessibility settings (`ANIMATOR_DURATION_SCALE == 0`).
 */
@Composable
fun VybeOrbitalLoader(
  modifier: Modifier = Modifier,
  size: VybeLoaderSize = VybeLoaderSize.MEDIUM,
  ringSizeOverride: Dp? = null,
  showLogo: Boolean = size != VybeLoaderSize.COMPACT,
  showWordmark: Boolean = size == VybeLoaderSize.FULLSCREEN,
  message: String? = null,
  isVisible: Boolean = true,
  tintOverride: Color? = null,
  darkSurfaceContext: Boolean? = null,
  testTag: String = "vybe_orbital_loader"
) {
  val palette = LocalVybePalette.current
  val isDarkVisual = darkSurfaceContext ?: palette.isDark
  val reducedMotion = rememberVybeReducedMotion()
  val isLifecycleStarted = rememberLifecycleAtLeastStarted()
  val shouldAnimate = isVisible && !reducedMotion && isLifecycleStarted

  val resolvedRingSize = ringSizeOverride ?: when (size) {
    VybeLoaderSize.COMPACT -> 20.dp
    VybeLoaderSize.MEDIUM -> 78.dp
    VybeLoaderSize.FULLSCREEN -> 108.dp
  }
  val strokeWidthDp = when (size) {
    VybeLoaderSize.COMPACT -> (resolvedRingSize.value * 0.115f).coerceIn(1.6f, 2.8f).dp
    VybeLoaderSize.MEDIUM -> 2.8.dp
    VybeLoaderSize.FULLSCREEN -> 3.2.dp
  }
  val logoSizeDp = when (size) {
    VybeLoaderSize.COMPACT -> resolvedRingSize * 0.45f
    VybeLoaderSize.MEDIUM -> resolvedRingSize * 0.48f
    VybeLoaderSize.FULLSCREEN -> resolvedRingSize * 0.48f
  }

  val orbitAngle: Float
  val glowPhase: Float
  if (shouldAnimate) {
    val transition = rememberInfiniteTransition(label = "vybe_orbital_loader_transition")
    val animatedAngle by transition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec = infiniteRepeatable(
        animation = tween(
          durationMillis = if (size == VybeLoaderSize.COMPACT) 950 else 1450,
          easing = LinearEasing
        ),
        repeatMode = RepeatMode.Restart
      ),
      label = "vybe_orbit_angle"
    )
    val animatedGlow by transition.animateFloat(
      initialValue = 0.72f,
      targetValue = 1.0f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse
      ),
      label = "vybe_breathing_glow"
    )
    orbitAngle = animatedAngle
    glowPhase = animatedGlow
  } else {
    orbitAngle = -35f
    glowPhase = 0.88f
  }

  val arcSweepColors = remember(tintOverride, isDarkVisual) {
    if (tintOverride != null) {
      listOf(
        tintOverride.copy(alpha = 0.04f),
        tintOverride.copy(alpha = 0.16f),
        tintOverride.copy(alpha = 0.55f),
        tintOverride.copy(alpha = 0.92f),
        tintOverride
      )
    } else {
      listOf(
        Color.Transparent,
        VybeOrbitViolet.copy(alpha = if (isDarkVisual) 0.18f else 0.16f),
        VybeOrbitIndigo.copy(alpha = 0.62f),
        VybeElectricBlue.copy(alpha = 0.92f),
        VybeElectricSky
      )
    }
  }

  val baseTrackColor = remember(tintOverride, isDarkVisual) {
    when {
      tintOverride != null -> tintOverride.copy(alpha = 0.16f)
      isDarkVisual -> Color(0xFF1A223A).copy(alpha = 0.72f)
      else -> Color(0xFFCBD5E1).copy(alpha = 0.75f)
    }
  }

  val particleHaloPrimary = remember(tintOverride) {
    tintOverride ?: VybeElectricSky
  }
  val particleHaloSecondary = remember(tintOverride) {
    tintOverride?.copy(alpha = 0.55f) ?: VybeOrbitViolet
  }

  Column(
    modifier = modifier.testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.size(
        if (size == VybeLoaderSize.COMPACT) resolvedRingSize else resolvedRingSize * 1.45f
      )
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val canvasCenter = Offset(this.size.width / 2f, this.size.height / 2f)
        val ringDiameter = resolvedRingSize.toPx().coerceAtMost(this.size.minDimension)
        val ringRadius = ringDiameter / 2f
        val strokePx = strokeWidthDp.toPx()

        // 1. Subtle breathing radial blue-purple aura behind logo & orbit
        if (size != VybeLoaderSize.COMPACT && tintOverride == null) {
          val auraRadius = ringRadius * (1.38f + 0.08f * glowPhase)
          drawCircle(
            brush = Brush.radialGradient(
              colors = listOf(
                VybeElectricBlue.copy(alpha = (if (isDarkVisual) 0.24f else 0.14f) * glowPhase),
                VybeOrbitViolet.copy(alpha = (if (isDarkVisual) 0.16f else 0.09f) * glowPhase),
                Color.Transparent
              ),
              center = canvasCenter,
              radius = auraRadius
            ),
            radius = auraRadius,
            center = canvasCenter
          )

          // Crisp inner dark obsidian medallion behind logo on dark/fullscreen loaders
          if (isDarkVisual) {
            drawCircle(
              brush = Brush.radialGradient(
                colors = listOf(
                  Color(0xFF0A0E1B).copy(alpha = 0.88f),
                  Color(0xFF060912).copy(alpha = 0.65f),
                  Color.Transparent
                ),
                center = canvasCenter,
                radius = ringRadius
              ),
              radius = ringRadius * 0.96f,
              center = canvasCenter
            )
          }
        }

        // 2. Thin base orbital ring track
        drawCircle(
          color = baseTrackColor,
          radius = ringRadius,
          center = canvasCenter,
          style = Stroke(width = strokePx * 0.72f)
        )

        // 3. Rotating sweep-gradient orbital arc + leading glowing particle
        rotate(degrees = orbitAngle, pivot = canvasCenter) {
          val arcTopLeft = Offset(canvasCenter.x - ringRadius, canvasCenter.y - ringRadius)
          val arcSize = Size(ringDiameter, ringDiameter)

          drawArc(
            brush = Brush.sweepGradient(
              0.0f to arcSweepColors[0],
              0.32f to arcSweepColors[1],
              0.62f to arcSweepColors[2],
              0.86f to arcSweepColors[3],
              1.0f to arcSweepColors[4],
              center = canvasCenter
            ),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
          )

          // Particle sits cleanly at angle 0 radians (3 o'clock in local rotated coordinates)
          val particleCenter = Offset(
            x = canvasCenter.x + ringRadius * cos(0.0).toFloat(),
            y = canvasCenter.y + ringRadius * sin(0.0).toFloat()
          )
          val outerGlowRadius = if (size == VybeLoaderSize.COMPACT) strokePx * 2.2f else strokePx * 4.2f
          drawCircle(
            brush = Brush.radialGradient(
              colors = listOf(
                particleHaloPrimary.copy(alpha = 0.85f * glowPhase),
                particleHaloSecondary.copy(alpha = 0.40f * glowPhase),
                Color.Transparent
              ),
              center = particleCenter,
              radius = outerGlowRadius
            ),
            radius = outerGlowRadius,
            center = particleCenter
          )

          val coreDotRadius = if (size == VybeLoaderSize.COMPACT) strokePx * 0.95f else strokePx * 1.45f
          drawCircle(
            color = if (tintOverride != null) tintOverride else VybeParticleCore,
            radius = coreDotRadius,
            center = particleCenter
          )
        }
      }

      if (showLogo) {
        Image(
          painter = painterResource(id = R.drawable.vybe_app_icon_clean),
          contentDescription = stringResource(R.string.loading_logo_cd),
          modifier = Modifier
            .size(logoSizeDp)
            .clip(RoundedCornerShape(logoSizeDp * 0.25f))
            .graphicsLayer {
              alpha = if (shouldAnimate) (0.88f + 0.12f * glowPhase) else 1f
            }
            .testTag("${testTag}_logo")
        )
      }
    }

    if (showWordmark) {
      Spacer(modifier = Modifier.height(10.dp))
      VybeStylizedWordmark(
        height = 17.dp,
        color = if (isDarkVisual) Color.White else palette.textPrimary,
        letterSpacingRatio = 0.56f,
        modifier = Modifier.testTag("${testTag}_wordmark")
      )
    }

    if (!message.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(if (showWordmark) 10.dp else 12.dp))
      Text(
        text = message,
        fontFamily = PlusJakartaSansFontFamily,
        fontSize = if (size == VybeLoaderSize.FULLSCREEN) 13.sp else 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = if (size == VybeLoaderSize.FULLSCREEN) 0.9.sp else 0.2.sp,
        color = if (isDarkVisual) Color(0xFFB4BBD1) else palette.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag("${testTag}_message")
      )
    }
  }
}

/**
 * Compact drop-in orbital spinner for buttons, inline pills, chips, and message sending status.
 */
@Composable
fun VybeInlineSpinner(
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
  color: Color? = null,
  testTag: String = "vybe_inline_spinner"
) {
  VybeOrbitalLoader(
    size = VybeLoaderSize.COMPACT,
    ringSizeOverride = size,
    showLogo = false,
    showWordmark = false,
    tintOverride = color,
    modifier = modifier,
    testTag = testTag
  )
}

/**
 * Smoothly fading full-screen VYBE orbital loading overlay for startup, auth transitions,
 * and blocking full-screen operations. Supports slow-network hint & retry when [onRetry] is provided.
 */
@Composable
fun VybeLoadingOverlay(
  visible: Boolean,
  message: String = stringResource(R.string.loading_default),
  slowDelayMs: Long = 5_000L,
  onRetry: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
  testTag: String = "vybe_loading_overlay"
) {
  val isDelayed = rememberDelayedLoadingFlag(isLoading = visible, thresholdMs = slowDelayMs)

  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)),
    exit = fadeOut(animationSpec = tween(180, easing = FastOutSlowInEasing)),
    modifier = modifier
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(VybeBackdropMidnight.copy(alpha = 0.95f))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {}
        )
        .padding(24.dp)
        .testTag(testTag),
      contentAlignment = Alignment.Center
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
      ) {
        VybeOrbitalLoader(
          size = VybeLoaderSize.FULLSCREEN,
          showLogo = true,
          showWordmark = true,
          message = message,
          isVisible = visible,
          darkSurfaceContext = true,
          testTag = "${testTag}_orbital"
        )

        AnimatedVisibility(
          visible = isDelayed,
          enter = fadeIn(tween(240)),
          exit = fadeOut(tween(160))
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 18.dp)
          ) {
            Text(
              text = stringResource(R.string.loading_slow_connection_hint),
              fontSize = 12.sp,
              color = Color(0xFF94A3B8),
              textAlign = TextAlign.Center
            )
            if (onRetry != null) {
              Spacer(modifier = Modifier.height(12.dp))
              VybeSecondaryButton(
                text = stringResource(R.string.loading_retry_cta),
                icon = Icons.Outlined.Refresh,
                onClick = onRetry,
                testTag = "${testTag}_retry_button"
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Section/screen-level animated orbital loader with automatic slow-connection feedback
 * after [slowDelayMs] and optional retry action.
 */
@Composable
fun VybeSectionLoader(
  message: String = stringResource(R.string.loading_default),
  modifier: Modifier = Modifier,
  slowDelayMs: Long = 5_000L,
  onRetry: (() -> Unit)? = null,
  darkSurfaceContext: Boolean? = null,
  testTag: String = "vybe_section_loader"
) {
  val palette = LocalVybePalette.current
  val isDelayed = rememberDelayedLoadingFlag(isLoading = true, thresholdMs = slowDelayMs)

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 24.dp, vertical = 32.dp)
      .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    VybeOrbitalLoader(
      size = VybeLoaderSize.MEDIUM,
      showLogo = true,
      showWordmark = false,
      message = message,
      darkSurfaceContext = darkSurfaceContext,
      testTag = "${testTag}_orbital"
    )

    AnimatedVisibility(
      visible = isDelayed,
      enter = fadeIn(tween(240)),
      exit = fadeOut(tween(160))
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(top = 14.dp)
      ) {
        Surface(
          color = palette.elevated,
          shape = RoundedCornerShape(VybeTokens.Radius.pill),
          border = BorderStroke(0.8.dp, palette.border)
        ) {
          androidx.compose.foundation.layout.Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Icon(
              imageVector = Icons.Outlined.HourglassTop,
              contentDescription = null,
              tint = VybeElectricSky,
              modifier = Modifier.size(14.dp)
            )
            Text(
              text = stringResource(R.string.loading_slow_connection_hint),
              fontSize = 11.sp,
              color = palette.textSecondary
            )
          }
        }
        if (onRetry != null) {
          Spacer(modifier = Modifier.height(10.dp))
          VybeSecondaryButton(
            text = stringResource(R.string.loading_retry_cta),
            icon = Icons.Outlined.Refresh,
            onClick = onRetry,
            testTag = "${testTag}_retry_button"
          )
        }
      }
    }
  }
}

/**
 * Recoverable error card shown when loading fails — ensures spinners never run indefinitely
 * on network/API failures and gives users an accessible 48dp+ Retry control.
 */
@Composable
fun VybeLoadingErrorCard(
  message: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
  title: String = stringResource(R.string.loading_error_title),
  retryLabel: String = stringResource(R.string.loading_retry_cta),
  darkSurfaceContext: Boolean? = null,
  testTag: String = "vybe_loading_error_card"
) {
  val palette = LocalVybePalette.current
  val isDark = darkSurfaceContext ?: palette.isDark
  val cardBg = if (isDark) Color(0xFF0E121E) else palette.card
  val borderCol = if (isDark) Color(0xFF23293F) else palette.border
  val titleCol = if (isDark) Color.White else palette.textPrimary
  val bodyCol = if (isDark) Color(0xFFA5B0C7) else palette.textSecondary

  Surface(
    color = cardBg,
    shape = RoundedCornerShape(VybeTokens.Radius.lg),
    border = BorderStroke(1.dp, borderCol),
    modifier = modifier
      .widthIn(max = 520.dp)
      .fillMaxWidth()
      .testTag(testTag)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(palette.danger.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Outlined.WifiOff,
          contentDescription = title,
          tint = palette.danger,
          modifier = Modifier.size(24.dp)
        )
      }
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = title,
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        color = titleCol,
        textAlign = TextAlign.Center
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = message,
        fontSize = 13.sp,
        color = bodyCol,
        textAlign = TextAlign.Center,
        lineHeight = 19.sp
      )
      Spacer(modifier = Modifier.height(18.dp))
      Button(
        onClick = onRetry,
        colors = ButtonDefaults.buttonColors(
          containerColor = VybeOrbitIndigo,
          contentColor = Color.White
        ),
        shape = RoundedCornerShape(VybeTokens.Radius.pill),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
        modifier = Modifier
          .defaultMinSize(minHeight = 48.dp)
          .heightIn(min = 48.dp)
          .testTag("${testTag}_retry_button")
      ) {
        Icon(
          imageVector = Icons.Outlined.Refresh,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
          text = retryLabel,
          fontFamily = PlusJakartaSansFontFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
          color = Color.White
        )
      }
    }
  }
}
