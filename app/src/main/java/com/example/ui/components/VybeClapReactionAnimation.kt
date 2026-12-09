package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Lightweight, non-blocking hand-clap animation overlay for VYBE posts and reactions.
 *
 * Characteristics:
 * - Hands smoothly enter from opposite lower corners and perform a satisfying double-clap.
 * - Golden & white celebration spark burst radiates from the clapping point.
 * - Floats gracefully upwards and fades out without disrupting post scrolling or gestures.
 */
@Composable
fun VybeClapReactionAnimation(
  visible: Boolean,
  modifier: Modifier = Modifier,
  onAnimationFinished: (() -> Unit)? = null
) {
  if (!visible) return

  val overallAlpha = remember { Animatable(0f) }
  val overallOffsetY = remember { Animatable(20f) }
  val clapContact = remember { Animatable(0f) } // 0 = apart, 1 = touching/clapping
  val burstProgress = remember { Animatable(0f) }
  val burstScale = remember { Animatable(0.4f) }

  LaunchedEffect(visible) {
    launch {
      overallAlpha.animateTo(1f, tween(120))
      delay(480)
      overallAlpha.animateTo(0f, tween(260))
      onAnimationFinished?.invoke()
    }

    launch {
      overallOffsetY.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
      overallOffsetY.animateTo(-24f, tween(560, easing = FastOutSlowInEasing))
    }

    launch {
      // First clap impact
      clapContact.animateTo(
        targetValue = 1f,
        animationSpec = spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMedium
        )
      )
      // Slight rebound
      clapContact.animateTo(0.65f, tween(70))
      // Second snappy clap
      clapContact.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessHigh))
    }

    launch {
      delay(160)
      burstScale.animateTo(1.35f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    }

    launch {
      delay(150)
      burstProgress.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
    }
  }

  val handDistanceDp = (1f - clapContact.value) * 36f

  Box(
    modifier = modifier
      .size(150.dp)
      .alpha(overallAlpha.value)
      .offset { IntOffset(0, overallOffsetY.value.roundToInt()) }
      .testTag("vybe_clap_reaction_animation"),
    contentAlignment = Alignment.Center
  ) {
    // Spark and shockwave burst behind hands
    if (burstProgress.value > 0.05f) {
      Canvas(
        modifier = Modifier
          .size(130.dp)
          .scale(burstScale.value)
      ) {
        val center = Offset(size.width / 2f, size.height / 2f - 4f)
        val p = burstProgress.value
        val ringAlpha = (1f - p).coerceIn(0f, 1f)

        // Impact ring
        drawCircle(
          color = Color(0xFFFFB703).copy(alpha = ringAlpha * 0.45f),
          radius = (size.width * 0.38f) * p,
          center = center,
          style = Stroke(width = (3.dp).toPx() * (1f - p * 0.6f))
        )

        // Radial spark bursts (8 rays)
        val rayCount = 8
        for (i in 0 until rayCount) {
          val angle = (i * (360f / rayCount) + 22.5f) * (Math.PI / 180f).toFloat()
          val startDist = (size.width * 0.18f) * (0.4f + p * 0.6f)
          val endDist = startDist + (12.dp).toPx() * (1f - p * 0.5f)

          val startX = center.x + cos(angle) * startDist
          val startY = center.y + sin(angle) * startDist
          val endX = center.x + cos(angle) * endDist
          val endY = center.y + sin(angle) * endDist

          val sparkColor = if (i % 2 == 0) Color(0xFFFFB703) else Color.White

          drawLine(
            color = sparkColor.copy(alpha = ringAlpha),
            start = Offset(startX, startY),
            end = Offset(endX, endY),
            strokeWidth = (2.2.dp).toPx() * (1f - p * 0.7f),
            cap = StrokeCap.Round
          )
        }
      }
    }

    // Left and Right Clapping Hands
    Canvas(modifier = Modifier.size(110.dp)) {
      val w = size.width
      val h = size.height

      // Left hand path (angled facing right)
      val leftOffsetPx = -handDistanceDp.dp.toPx()
      drawClapHand(
        isLeft = true,
        offsetX = leftOffsetPx,
        width = w * 0.44f,
        height = h * 0.52f,
        handColor = Color.White,
        accentColor = Color(0xFFFFB703)
      )

      // Right hand path (angled facing left)
      val rightOffsetPx = handDistanceDp.dp.toPx()
      drawClapHand(
        isLeft = false,
        offsetX = rightOffsetPx,
        width = w * 0.44f,
        height = h * 0.52f,
        handColor = Color.White,
        accentColor = Color(0xFFFFB703)
      )
    }
  }
}

/**
 * Draws a sleek, stylized hand vector for the clap animation.
 */
private fun DrawScope.drawClapHand(
  isLeft: Boolean,
  offsetX: Float,
  width: Float,
  height: Float,
  handColor: Color,
  accentColor: Color
) {
  val centerX = size.width / 2f + offsetX + if (isLeft) -width * 0.55f else width * 0.55f
  val centerY = size.height / 2f

  val flip = if (isLeft) 1f else -1f
  val tiltAngle = if (isLeft) 28f else -28f

  val palmPath = Path().apply {
    // Stylized hand silhouette with fingers and thumb
    val baseX = centerX - (width * 0.35f * flip)
    val baseY = centerY + height * 0.42f

    moveTo(baseX, baseY)
    // Wrist to lower palm
    quadraticTo(
      centerX - (width * 0.45f * flip), centerY + height * 0.15f,
      centerX - (width * 0.28f * flip), centerY - height * 0.05f
    )
    // Thumb
    quadraticTo(
      centerX - (width * 0.55f * flip), centerY - height * 0.18f,
      centerX - (width * 0.22f * flip), centerY - height * 0.25f
    )
    // Four fingers angled forward
    cubicTo(
      centerX - (width * 0.05f * flip), centerY - height * 0.52f,
      centerX + (width * 0.25f * flip), centerY - height * 0.54f,
      centerX + (width * 0.38f * flip), centerY - height * 0.32f
    )
    // Palm edge
    quadraticTo(
      centerX + (width * 0.42f * flip), centerY + height * 0.15f,
      centerX + (width * 0.18f * flip), baseY
    )
    close()
  }

  // Draw hand surface with clean high-contrast styling
  drawPath(
    path = palmPath,
    brush = Brush.verticalGradient(
      colors = listOf(handColor, handColor.copy(alpha = 0.92f))
    ),
    style = Fill
  )

  // Subtle dark outline for high contrast on light media
  drawPath(
    path = palmPath,
    color = Color(0xFF0F0F0F),
    style = Stroke(width = (1.5.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
  )

  // Energy highlight on fingers
  drawCircle(
    color = accentColor.copy(alpha = 0.85f),
    radius = (3.dp).toPx(),
    center = Offset(centerX + (width * 0.22f * flip), centerY - height * 0.32f)
  )
}
