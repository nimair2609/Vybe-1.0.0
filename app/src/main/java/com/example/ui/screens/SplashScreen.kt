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
  val glowAlpha = (p / 0.45f).coerceIn(0f, 1f)
  val logoAlpha = (0.18f + (p / 0.45f).coerceIn(0f, 1f) * 0.82f)
  val brandAlpha = (0.10f + ((p - 0.18f) / 0.50f).coerceIn(0f, 1f) * 0.90f)
  val footerAlpha = ((p - 0.30f) / 0.50f).coerceIn(0.08f, 1f)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(SocialDarkBackground)
      .systemBarsPadding()
      .testTag("splash_screen"),
    contentAlignment = Alignment.Center
  ) {
    // Subtle neutral monochrome ambient radial vignette
    Box(
      modifier = Modifier
        .size(196.dp)
        .graphicsLayer { alpha = glowAlpha }
        .clip(RoundedCornerShape(72.dp))
        .background(
          Brush.radialGradient(
            colors = listOf(
              Color.White.copy(alpha = 0.08f),
              Color.White.copy(alpha = 0.02f),
              Color.Transparent
            )
          )
        )
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      // Compact fixed-size V emblem reveal (zero zoom/bounce/spin)
      Box(
        modifier = Modifier
          .size(88.dp)
          .graphicsLayer { alpha = logoAlpha }
          .testTag("splash_logo_container"),
        contentAlignment = Alignment.Center
      ) {
        Image(
          painter = painterResource(id = R.drawable.vybe_app_icon_clean),
          contentDescription = "VYBE Official Logo",
          modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .testTag("splash_logo_image")
        )
      }

      Spacer(modifier = Modifier.height(18.dp))

      // Refined minimal VYBE wordmark + subtle BY NR NEXT
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer { alpha = brandAlpha }
      ) {
        VybeStylizedWordmark(
          height = 17.dp,
          color = Color.White,
          letterSpacingRatio = 0.50f,
          modifier = Modifier.testTag("splash_wordmark")
        )

        Spacer(modifier = Modifier.height(7.dp))

        Text(
          text = "BY NR NEXT",
          fontFamily = PlusJakartaSansFontFamily,
          style = MaterialTheme.typography.labelSmall,
          fontSize = 10.sp,
          color = Color.White.copy(alpha = 0.68f),
          letterSpacing = 2.2.sp,
          fontWeight = FontWeight.SemiBold
        )
      }
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = 26.dp)
        .graphicsLayer { alpha = footerAlpha }
    ) {
      Row(
        modifier = Modifier
          .size(width = 40.dp, height = 2.dp)
          .clip(RoundedCornerShape(2.dp))
      ) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFF9933)))
        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFFFFFF)))
        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFF138808)))
      }

      Spacer(modifier = Modifier.height(7.dp))

      Text(
        text = "PROUDLY MADE IN INDIA",
        style = MaterialTheme.typography.labelSmall,
        fontSize = 10.sp,
        color = SocialDarkTextSecondary.copy(alpha = 0.72f),
        letterSpacing = 1.3.sp,
        fontWeight = FontWeight.Medium
      )
    }
  }
}
