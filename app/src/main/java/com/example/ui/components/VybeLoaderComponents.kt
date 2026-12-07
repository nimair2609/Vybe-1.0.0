package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalVybePalette
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.VybeTokens

/**
 * VYBE Full-Screen Loading Overlay (YouTube / Instagram Style):
 * Minimal circular loading animation with pure black background and VYBE branding.
 */
@Composable
fun VybeFullScreenLoader(
  message: String = "Loading VYBE...",
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color.Black)
      .testTag("vybe_full_screen_loader"),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Box(
        modifier = Modifier
          .size(56.dp)
          .clip(CircleShape)
          .background(palette.elevated),
        contentAlignment = Alignment.Center
      ) {
        CircularProgressIndicator(
          color = palette.textPrimary,
          strokeWidth = 2.5.dp,
          modifier = Modifier.size(28.dp)
        )
      }
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = "VYBE",
        fontFamily = PlusJakartaSansFontFamily,
        fontSize = 18.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
        letterSpacing = 1.2.sp,
        color = palette.textPrimary
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = message,
        fontSize = 13.sp,
        color = palette.textSecondary
      )
    }
  }
}

/**
 * YouTube-Style Skeleton Shimmer Item for Content Loading
 */
@Composable
fun VybeSkeletonCard(
  modifier: Modifier = Modifier,
  height: Dp = 140.dp
) {
  val palette = LocalVybePalette.current
  val infiniteTransition = rememberInfiniteTransition(label = "shimmer_transition")
  val shimmerTranslate = infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 1000f,
    animationSpec = infiniteRepeatable(
      animation = tween(1200, easing = LinearEasing),
      repeatMode = RepeatMode.Restart
    ),
    label = "shimmer_translate"
  )

  val shimmerBrush = Brush.linearGradient(
    colors = listOf(
      palette.elevated,
      palette.card,
      palette.elevated
    ),
    start = Offset.Zero,
    end = Offset(x = shimmerTranslate.value, y = shimmerTranslate.value)
  )

  Surface(
    color = palette.elevated,
    shape = RoundedCornerShape(VybeTokens.Radius.md),
    modifier = modifier
      .fillMaxWidth()
      .height(height)
      .testTag("vybe_skeleton_card")
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(shimmerBrush)
        .padding(16.dp)
    ) {
      Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Box(
            modifier = Modifier
              .size(36.dp)
              .clip(CircleShape)
              .background(palette.card)
          )
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
              modifier = Modifier
                .width(110.dp)
                .height(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(palette.card)
            )
            Box(
              modifier = Modifier
                .width(70.dp)
                .height(9.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(palette.card)
            )
          }
        }
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.card)
        )
      }
    }
  }
}
