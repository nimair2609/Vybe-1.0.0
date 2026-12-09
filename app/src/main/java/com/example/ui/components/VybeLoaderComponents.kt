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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalVybePalette
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.VybeTokens

@Composable
fun rememberVybeShimmerBrush(): Brush {
  val palette = LocalVybePalette.current
  val infiniteTransition = rememberInfiniteTransition(label = "vybe_shimmer_transition")
  val shimmerTranslate = infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 1000f,
    animationSpec = infiniteRepeatable(
      animation = tween(1200, easing = LinearEasing),
      repeatMode = RepeatMode.Restart
    ),
    label = "vybe_shimmer_translate"
  )

  return Brush.linearGradient(
    colors = listOf(
      palette.elevated,
      palette.card.copy(alpha = 0.9f),
      palette.elevated
    ),
    start = Offset.Zero,
    end = Offset(x = shimmerTranslate.value, y = shimmerTranslate.value)
  )
}

/**
 * VYBE Full-Screen Loading Overlay:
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
        fontWeight = FontWeight.ExtraBold,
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
 * Reusable Shimmer Skeleton Block for edge-to-edge UIs
 */
@Composable
fun VybeSkeletonCard(
  modifier: Modifier = Modifier,
  height: Dp = 140.dp
) {
  val palette = LocalVybePalette.current
  val shimmerBrush = rememberVybeShimmerBrush()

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

/**
 * Edge-to-edge Feed Skeleton (Story row + Post placeholders separated by crisp hairlines)
 */
@Composable
fun VybeFeedSkeleton(
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  val shimmerBrush = rememberVybeShimmerBrush()
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("vybe_feed_skeleton")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      repeat(5) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            modifier = Modifier
              .size(62.dp)
              .clip(CircleShape)
              .background(shimmerBrush)
          )
          Box(
            modifier = Modifier
              .width(44.dp)
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(shimmerBrush)
          )
        }
      }
    }
    HorizontalDivider(thickness = 0.6.dp, color = palette.border)
    repeat(2) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Box(
            modifier = Modifier
              .size(40.dp)
              .clip(CircleShape)
              .background(shimmerBrush)
          )
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
              modifier = Modifier
                .width(120.dp)
                .height(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(shimmerBrush)
            )
            Box(
              modifier = Modifier
                .width(76.dp)
                .height(9.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(shimmerBrush)
            )
          }
        }
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(VybeTokens.Radius.md))
            .background(shimmerBrush)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
          repeat(3) {
            Box(
              modifier = Modifier
                .width(34.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(shimmerBrush)
            )
          }
        }
      }
      HorizontalDivider(thickness = 0.6.dp, color = palette.border)
    }
  }
}

/**
 * Profile Skeleton (Banner, Avatar, Bio, Stats Strip, and 3-column media grid)
 */
@Composable
fun VybeProfileSkeleton(
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  val shimmerBrush = rememberVybeShimmerBrush()
  Column(
    modifier = modifier
      .fillMaxSize()
      .background(palette.canvas)
      .testTag("vybe_profile_skeleton")
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(140.dp)
        .background(shimmerBrush)
    )
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
      Box(
        modifier = Modifier
          .offset(y = (-36).dp)
          .size(84.dp)
          .clip(CircleShape)
          .background(shimmerBrush)
      )
      Box(
        modifier = Modifier
          .width(150.dp)
          .height(16.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(shimmerBrush)
      )
      Spacer(modifier = Modifier.height(8.dp))
      Box(
        modifier = Modifier
          .fillMaxWidth(0.75f)
          .height(12.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(shimmerBrush)
      )
      Spacer(modifier = Modifier.height(18.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
      ) {
        repeat(4) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
              modifier = Modifier
                .width(34.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(shimmerBrush)
            )
            Box(
              modifier = Modifier
                .width(48.dp)
                .height(10.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(shimmerBrush)
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(18.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        repeat(3) {
          Box(
            modifier = Modifier
              .weight(1f)
              .aspectRatio(1f)
              .clip(RoundedCornerShape(6.dp))
              .background(shimmerBrush)
          )
        }
      }
    }
  }
}

/**
 * Explore Skeleton (Filter pills + Creator/Post shimmer rows)
 */
@Composable
fun VybeExploreSkeleton(
  modifier: Modifier = Modifier
) {
  val shimmerBrush = rememberVybeShimmerBrush()
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 12.dp)
      .testTag("vybe_explore_skeleton"),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      repeat(4) {
        Box(
          modifier = Modifier
            .width(74.dp)
            .height(32.dp)
            .clip(RoundedCornerShape(VybeTokens.Radius.pill))
            .background(shimmerBrush)
        )
      }
    }
    repeat(3) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(shimmerBrush)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            modifier = Modifier
              .width(130.dp)
              .height(12.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(shimmerBrush)
          )
          Box(
            modifier = Modifier
              .width(88.dp)
              .height(10.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(shimmerBrush)
          )
        }
        Box(
          modifier = Modifier
            .width(72.dp)
            .height(32.dp)
            .clip(RoundedCornerShape(VybeTokens.Radius.pill))
            .background(shimmerBrush)
        )
      }
    }
  }
}

/**
 * Inbox & User List Skeleton
 */
@Composable
fun VybeInboxSkeleton(
  rowCount: Int = 5,
  modifier: Modifier = Modifier
) {
  val shimmerBrush = rememberVybeShimmerBrush()
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 10.dp)
      .testTag("vybe_inbox_skeleton"),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    repeat(rowCount) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(shimmerBrush)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            modifier = Modifier
              .fillMaxWidth(0.55f)
              .height(13.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(shimmerBrush)
          )
          Box(
            modifier = Modifier
              .fillMaxWidth(0.82f)
              .height(10.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(shimmerBrush)
          )
        }
      }
    }
  }
}

/**
 * Full-Screen Reels Skeleton
 */
@Composable
fun VybeReelsSkeleton(
  modifier: Modifier = Modifier
) {
  val shimmerBrush = rememberVybeShimmerBrush()
  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color.Black)
      .testTag("vybe_reels_skeleton")
  ) {
    Column(
      modifier = Modifier
        .align(Alignment.BottomStart)
        .padding(start = 16.dp, bottom = 28.dp, end = 84.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(modifier = Modifier.size(38.dp).clip(CircleShape).background(shimmerBrush))
        Box(modifier = Modifier.width(120.dp).height(14.dp).clip(RoundedCornerShape(4.dp)).background(shimmerBrush))
      }
      Box(modifier = Modifier.fillMaxWidth(0.8f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(shimmerBrush))
      Box(modifier = Modifier.fillMaxWidth(0.55f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(shimmerBrush))
    }
    Column(
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 14.dp, bottom = 36.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      repeat(4) {
        Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(shimmerBrush))
      }
    }
  }
}

/**
 * Notifications Center Skeleton (Flat divider rows)
 */
@Composable
fun VybeNotificationSkeleton(
  rowCount: Int = 6,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  val shimmerBrush = rememberVybeShimmerBrush()
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("vybe_notification_skeleton")
  ) {
    repeat(rowCount) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(shimmerBrush)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            modifier = Modifier
              .fillMaxWidth(0.62f)
              .height(12.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(shimmerBrush)
          )
          Box(
            modifier = Modifier
              .fillMaxWidth(0.85f)
              .height(10.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(shimmerBrush)
          )
        }
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(VybeTokens.Radius.sm))
            .background(shimmerBrush)
        )
      }
      HorizontalDivider(thickness = 0.6.dp, color = palette.border)
    }
  }
}

/**
 * Chat Conversation Shimmer Skeleton
 */
@Composable
fun VybeChatSkeleton(
  modifier: Modifier = Modifier
) {
  val shimmerBrush = rememberVybeShimmerBrush()
  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp, vertical = 16.dp)
      .testTag("vybe_chat_skeleton"),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    repeat(5) { idx ->
      val isOutgoing = idx % 2 == 1
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
      ) {
        if (!isOutgoing) {
          Box(
            modifier = Modifier
              .size(26.dp)
              .clip(CircleShape)
              .background(shimmerBrush)
          )
          Spacer(modifier = Modifier.width(8.dp))
        }
        Box(
          modifier = Modifier
            .fillMaxWidth(if (idx % 3 == 0) 0.58f else 0.72f)
            .height(if (idx % 2 == 0) 44.dp else 36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(shimmerBrush)
        )
      }
    }
  }
}

/**
 * Reusable Network / Error Retry State
 */
@Composable
fun VybeErrorRetryBanner(
  message: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 24.dp, vertical = 28.dp)
      .testTag("vybe_error_retry_banner"),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Icon(
      imageVector = Icons.Outlined.WifiOff,
      contentDescription = null,
      tint = palette.danger,
      modifier = Modifier.size(30.dp)
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = message,
      fontSize = 13.sp,
      color = palette.textSecondary,
      textAlign = TextAlign.Center,
      lineHeight = 18.sp
    )
    Spacer(modifier = Modifier.height(14.dp))
    VybePrimaryButton(
      text = "Retry",
      icon = Icons.Outlined.Refresh,
      onClick = onRetry,
      testTag = "vybe_error_retry_button"
    )
  }
}
