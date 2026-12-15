package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.VybeLoaderSize
import com.example.ui.components.VybeOrbitalLoader
import com.example.ui.components.VybeStylizedWordmark
import com.example.ui.components.rememberVybeReducedMotion
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SocialDarkBackground
import com.example.ui.theme.SocialDarkTextSecondary

/**
 * VYBE Universal Launch Animation:
 * - Deep black / midnight navy radial backdrop
 * - Unmodified VYBE V emblem inside an electric-blue & violet orbital ring with a travelling glowing particle
 * - Smooth fade-in stages for VYBE wordmark, BY NR NEXT subtitle, and subtle loading cue
 */
@Composable
fun SplashScreen() {
  val reducedMotion = rememberVybeReducedMotion()
  val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }

  LaunchedEffect(reducedMotion) {
    if (reducedMotion) {
      progress.snapTo(1f)
    } else {
      progress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing)
      )
    }
  }

  val p = progress.value
  val logoAlpha = (0.25f + (p / 0.45f).coerceIn(0f, 1f) * 0.75f)
  val brandAlpha = (0.12f + ((p - 0.16f) / 0.50f).coerceIn(0f, 1f) * 0.88f)
  val footerAlpha = ((p - 0.28f) / 0.50f).coerceIn(0.12f, 1f)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.radialGradient(
          colors = listOf(
            Color(0xFF0A1024),
            Color(0xFF050711),
            SocialDarkBackground
          )
        )
      )
      .systemBarsPadding()
      .testTag("splash_screen"),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Box(
        modifier = Modifier
          .graphicsLayer { alpha = logoAlpha }
          .testTag("splash_logo_container"),
        contentAlignment = Alignment.Center
      ) {
        VybeOrbitalLoader(
          size = VybeLoaderSize.FULLSCREEN,
          showLogo = true,
          showWordmark = false,
          darkSurfaceContext = true,
          testTag = "splash_logo_image"
        )
      }

      Spacer(modifier = Modifier.height(6.dp))

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer { alpha = brandAlpha }
      ) {
        VybeStylizedWordmark(
          height = 18.dp,
          color = Color.White,
          letterSpacingRatio = 0.56f,
          modifier = Modifier.testTag("splash_wordmark")
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text = "BY NR NEXT",
          fontFamily = PlusJakartaSansFontFamily,
          style = MaterialTheme.typography.labelSmall,
          fontSize = 10.sp,
          color = Color.White.copy(alpha = 0.68f),
          letterSpacing = 2.2.sp,
          fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
          text = stringResource(R.string.loading_default),
          fontFamily = PlusJakartaSansFontFamily,
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
          letterSpacing = 1.0.sp,
          color = Color(0xFF9FB0D6)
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
