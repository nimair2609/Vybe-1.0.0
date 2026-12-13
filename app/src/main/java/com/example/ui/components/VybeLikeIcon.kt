package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun rememberVybeReducedMotion(): Boolean {
  val context = LocalContext.current
  return remember(context) {
    try {
      Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
      ) == 0f
    } catch (_: Exception) {
      false
    }
  }
}

/**
 * Primary VYBE Pulse reaction mark rendering the original gradient ribbon V logo.
 */
@Composable
fun VybeLikeIcon(
  isLiked: Boolean,
  modifier: Modifier = Modifier,
  size: Dp = 24.dp,
  inactiveTint: Color = Color.Unspecified,
  activeTintOverride: Color? = null,
  contentDescriptionText: String? = if (isLiked) "VYBE active" else "VYBE reaction"
) {
  val reducedMotion = rememberVybeReducedMotion()
  val scale = remember { Animatable(1f) }

  LaunchedEffect(isLiked, reducedMotion) {
    if (isLiked && !reducedMotion) {
      scale.snapTo(0.88f)
      scale.animateTo(1.18f, animationSpec = tween(140, easing = FastOutSlowInEasing))
      scale.animateTo(1f, animationSpec = tween(160, easing = FastOutSlowInEasing))
    } else {
      scale.snapTo(1f)
    }
  }

  val semanticsModifier = if (contentDescriptionText != null) {
    modifier.semantics { contentDescription = contentDescriptionText }
  } else modifier

  Box(
    contentAlignment = Alignment.Center,
    modifier = semanticsModifier
      .size(size)
      .graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        alpha = if (isLiked) 1f else 0.78f
      }
  ) {
    VybeOriginalVMark(
      size = size,
      contentDescriptionText = null
    )
  }
}
