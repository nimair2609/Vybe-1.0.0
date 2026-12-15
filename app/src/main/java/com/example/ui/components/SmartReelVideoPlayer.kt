package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/**
 * High-performance, single-instance video player for vertical Reels ViewPager backed by Media3 [VybeVideoPlayer]
 * and the shared application-level [com.example.util.VybeCacheManager] (`SimpleCache`).
 *
 * When [isActive] is false, the active player instance is completely released from memory and replaced with a
 * lightweight cached poster preview image so only one decoder is alive at any time.
 */
@Composable
fun SmartReelVideoPlayer(
  videoUrl: String,
  isActive: Boolean,
  isMuted: Boolean,
  onMuteToggle: () -> Unit,
  onDoubleTap: () -> Unit,
  modifier: Modifier = Modifier
) {
  var isPausedByUser by remember(videoUrl, isActive) { mutableStateOf(false) }
  var isReady by remember(videoUrl, isActive) { mutableStateOf(false) }
  var playbackProgress by remember(videoUrl, isActive) { mutableFloatStateOf(0f) }

  // Double tap VYBE Pulse confirmation state
  var showPulseOverlay by remember { mutableStateOf(false) }
  var pulseBurstNonce by remember { mutableIntStateOf(0) }

  LaunchedEffect(showPulseOverlay, pulseBurstNonce) {
    if (showPulseOverlay) {
      kotlinx.coroutines.delay(580L)
      showPulseOverlay = false
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color.Black),
    contentAlignment = Alignment.Center
  ) {
    if (isActive) {
      VybeVideoPlayer(
        videoUrl = videoUrl,
        autoPlay = true,
        isLooping = true,
        initialMuted = isMuted,
        isPausedExternal = isPausedByUser,
        fitMode = VideoFitMode.COVER_PROPORTIONAL,
        showControls = false,
        onReadyChanged = { ready -> isReady = ready },
        onProgressChanged = { posMs, durMs ->
          if (durMs > 0) {
            playbackProgress = (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
          }
        },
        onTapOverlay = { isPausedByUser = !isPausedByUser },
        onDoubleTapOverlay = {
          onDoubleTap()
          pulseBurstNonce += 1
          showPulseOverlay = true
        },
        modifier = Modifier.fillMaxSize()
      )

      // Loading / Buffering spinner
      if (!isReady) {
        VybeOrbitalLoader(
          size = VybeLoaderSize.MEDIUM,
          ringSizeOverride = 56.dp,
          showLogo = false,
          showWordmark = false,
          darkSurfaceContext = true,
          testTag = "reel_buffering_orbital"
        )
      }

      // Play / Pause central visual feedback
      if (isPausedByUser && isReady) {
        Box(
          modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = "Play",
            tint = Color.White,
            modifier = Modifier.size(40.dp)
          )
        }
      }

      // Mute indicator badge in top-right
      Surface(
        color = Color.Black.copy(alpha = 0.5f),
        shape = CircleShape,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(top = 56.dp, end = 16.dp)
          .clip(CircleShape)
          .pointerInput(Unit) {
            detectTapGestures { onMuteToggle() }
          }
          .testTag("reel_mute_indicator")
      ) {
        Box(modifier = Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
          Icon(
            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = if (isMuted) "Muted" else "Sound on",
            tint = Color.White,
            modifier = Modifier.size(18.dp)
          )
        }
      }

      // Bottom playback progress line (Instagram / Reels style)
      LinearProgressIndicator(
        progress = { playbackProgress },
        modifier = Modifier
          .fillMaxWidth()
          .height(2.dp)
          .align(Alignment.BottomCenter),
        color = Color.White.copy(alpha = 0.85f),
        trackColor = Color.White.copy(alpha = 0.2f),
      )
    } else {
      // INACTIVE PAGE: ZERO DECODER OVERHEAD
      AsyncImage(
        model = videoUrl,
        contentDescription = "Reel preview",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
    }

    // Double-tap shared VYBE Pulse burst in center
    FingerHeartDoubleTapOverlay(
      visible = showPulseOverlay,
      burstKey = pulseBurstNonce,
      modifier = Modifier.align(Alignment.Center)
    )
  }
}
