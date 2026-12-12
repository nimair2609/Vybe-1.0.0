package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.VybeStylizedWordmark
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SocialDarkBackground
import com.example.ui.theme.SocialDarkTextSecondary

/**
 * VYBE Universal Single Launch Animation:
 * Stage 1: Pure black background with subtle blue-violet ambient lighting.
 * Stage 2: Refined V symbol reveals smoothly without layout scaling/bouncing.
 * Stage 3: Upgraded VYBE wordmark (3-bar E) & "BY NR NEXT" fade in cleanly.
 * Stage 4: MainActivity crossfades directly into Auth or Main.
 */
@Composable
fun SplashScreen() {
  val progress = remember { Animatable(0f) }

  LaunchedEffect(Unit) {
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing)
    )
  }

  val p = progress.value
  val glowAlpha = (p / 0.50f).coerceIn(0f, 1f)
  val logoAlpha = (0.12f + (p / 0.45f).coerceIn(0f, 1f) * 0.88f)
  val brandAlpha = (0.08f + ((p - 0.22f) / 0.55f).coerceIn(0f, 1f) * 0.92f)
  val footerAlpha = ((p - 0.35f) / 0.55f).coerceIn(0.05f, 1f)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(SocialDarkBackground)
      .systemBarsPadding()
      .testTag("splash_screen"),
    contentAlignment = Alignment.Center
  ) {
    // Stage 1: Subtle ambient blue & purple lighting on pure black
    Box(
      modifier = Modifier
        .size(280.dp)
        .graphicsLayer { alpha = glowAlpha }
        .clip(RoundedCornerShape(90.dp))
        .background(
          Brush.radialGradient(
            colors = listOf(
              Color(0xFF3B82F6).copy(alpha = 0.24f),
              Color(0xFF8B5CF6).copy(alpha = 0.16f),
              Color.Transparent
            )
          )
        )
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      // Stage 2: V emblem reveal — fixed 130.dp bounds preserved (zero scale/bounce)
      Box(
        modifier = Modifier
          .size(130.dp)
          .graphicsLayer { alpha = logoAlpha }
          .testTag("splash_logo_container"),
        contentAlignment = Alignment.Center
      ) {
        Image(
          painter = painterResource(id = R.drawable.vybe_app_icon_clean),
          contentDescription = "VYBE Official Logo",
          modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(32.dp))
            .testTag("splash_logo_image")
        )
      }

      Spacer(modifier = Modifier.height(26.dp))

      // Stage 3: Upgraded VYBE wordmark with 3-bar E + BY NR NEXT
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer { alpha = brandAlpha }
      ) {
        VybeStylizedWordmark(
          height = 24.dp,
          color = Color.White,
          letterSpacingRatio = 0.56f,
          modifier = Modifier.testTag("splash_wordmark")
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
          text = "BY NR NEXT",
          fontFamily = PlusJakartaSansFontFamily,
          style = MaterialTheme.typography.labelMedium,
          color = Color.White.copy(alpha = 0.78f),
          letterSpacing = 2.6.sp,
          fontWeight = FontWeight.SemiBold
        )
      }
    }

    // Subtle unified footer inside the single launch screen (no second splash screen)
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = 28.dp)
        .graphicsLayer { alpha = footerAlpha }
    ) {
      Row(
        modifier = Modifier
          .size(width = 48.dp, height = 2.5.dp)
          .clip(RoundedCornerShape(2.dp))
      ) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFF9933)))
        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFFFFFF)))
        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFF138808)))
      }

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = "PROUDLY MADE IN INDIA",
        style = MaterialTheme.typography.labelSmall,
        color = SocialDarkTextSecondary.copy(alpha = 0.8f),
        letterSpacing = 1.4.sp,
        fontWeight = FontWeight.Medium
      )
    }
  }
}
