package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Signature 3D VYBE CLAP Full-Screen Overlay:
 * - Two sculpted, studio-lit monochrome human hands enter cleanly from upper-left & bottom-right
 * - Kinetic collision at screen center with subtle screen flash + concentric shockwave rings
 * - Subtle "VYBE CLAP" monochrome pill badge, haptic impact pulse, ~920ms auto-dismiss
 * - Completely non-blocking (no touch consumption) and respects reduced-motion system setting
 */
@Composable
fun VybeClapOverlay(
  eventToken: Long?,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier
) {
  if (eventToken == null) return

  val context = LocalContext.current
  val haptic = LocalHapticFeedback.current
  val reducedMotion = remember(context) {
    try {
      Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
      ) == 0f
    } catch (_: Throwable) {
      false
    }
  }

  val approachProgress = remember(eventToken) { Animatable(0f) }
  val impactProgress = remember(eventToken) { Animatable(0f) }
  val overlayAlpha = remember(eventToken) { Animatable(1f) }

  LaunchedEffect(eventToken) {
    if (reducedMotion) {
      approachProgress.snapTo(1f)
      impactProgress.snapTo(0.4f)
      overlayAlpha.snapTo(1f)
      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
      delay(450)
      overlayAlpha.animateTo(0f, tween(180))
      onDismiss()
      return@LaunchedEffect
    }

    approachProgress.snapTo(0f)
    impactProgress.snapTo(0f)
    overlayAlpha.snapTo(1f)

    // Phase 1: Kinetic entry to impact
    approachProgress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
    )
    haptic.performHapticFeedback(HapticFeedbackType.LongPress)

    // Phase 2: Impact shockwave + flash
    launch {
      impactProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 520, easing = LinearOutSlowInEasing)
      )
    }

    delay(460)
    // Phase 3: Clean fade-out
    overlayAlpha.animateTo(
      targetValue = 0f,
      animationSpec = tween(durationMillis = 220, easing = FastOutLinearInEasing)
    )
    onDismiss()
  }

  val ap = approachProgress.value
  val ip = impactProgress.value
  val alpha = overlayAlpha.value
  val hasImpacted = ap >= 0.96f

  Box(
    modifier = modifier
      .fillMaxSize()
      .zIndex(99f)
      .alpha(alpha)
      .testTag("vybe_clap_overlay"),
    contentAlignment = Alignment.Center
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = size.width * 0.5f
      val cy = size.height * 0.46f
      val baseHandSize = size.minDimension * 0.31f

      // Subtle collision flash across the canvas
      if (ip > 0f && ip < 0.7f) {
        val flashAlpha = (1f - ip / 0.7f) * 0.16f
        drawRect(
          brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = flashAlpha), Color.Transparent),
            center = Offset(cx, cy),
            radius = size.minDimension * 0.85f
          )
        )
      }

      // Concentric crisp white shockwave rings at collision point
      if (ip > 0f) {
        val primaryRadius = baseHandSize * (0.35f + ip * 1.45f)
        val primaryAlpha = (1f - ip).coerceIn(0f, 1f) * 0.85f
        drawCircle(
          color = Color.White.copy(alpha = primaryAlpha),
          radius = primaryRadius,
          center = Offset(cx, cy),
          style = Stroke(width = (1f - ip * 0.6f) * 4.dp.toPx())
        )
        if (ip > 0.12f) {
          val secProgress = ((ip - 0.12f) / 0.88f).coerceIn(0f, 1f)
          drawCircle(
            color = Color.White.copy(alpha = (1f - secProgress) * 0.45f),
            radius = baseHandSize * (0.28f + secProgress * 2.0f),
            center = Offset(cx, cy),
            style = Stroke(width = 1.8.dp.toPx())
          )
        }

        // Sharp minimal kinetic burst lines around impact
        val rayAlpha = (1f - ip * 1.35f).coerceIn(0f, 1f)
        if (rayAlpha > 0f) {
          val angles = listOf(-145f, -110f, -35f, 15f, 55f, 130f)
          angles.forEach { deg ->
            val rad = Math.toRadians(deg.toDouble())
            val innerR = baseHandSize * (0.42f + ip * 0.35f)
            val outerR = baseHandSize * (0.68f + ip * 0.75f)
            drawLine(
              color = Color.White.copy(alpha = rayAlpha * 0.9f),
              start = Offset(
                cx + (kotlin.math.cos(rad) * innerR).toFloat(),
                cy + (kotlin.math.sin(rad) * innerR).toFloat()
              ),
              end = Offset(
                cx + (kotlin.math.cos(rad) * outerR).toFloat(),
                cy + (kotlin.math.sin(rad) * outerR).toFloat()
              ),
              strokeWidth = 2.4.dp.toPx(),
              cap = StrokeCap.Round
            )
          }
        }
      }

      // Compute rebound curve once hands collide
      val recoil = if (ip in 0.05f..0.6f) kotlin.math.sin(((ip - 0.05f) / 0.55f) * Math.PI).toFloat() * 0.12f else 0f
      val travel = (1f - ap) + recoil

      // Left sculpted hand entering from upper-left
      val leftOffsetX = -baseHandSize * (0.14f + travel * 1.35f)
      val leftOffsetY = -baseHandSize * (0.04f + travel * 0.65f)
      val leftTilt = -20f - travel * 18f

      withTransform({
        translate(left = cx + leftOffsetX, top = cy + leftOffsetY)
        rotate(degrees = leftTilt, pivot = Offset.Zero)
        scale(scaleX = 1f, scaleY = 1f, pivot = Offset.Zero)
      }) {
        drawSculptedClapHand(handSize = baseHandSize, isRightHand = false)
      }

      // Right sculpted hand entering from bottom-right (mirrored)
      val rightOffsetX = baseHandSize * (0.14f + travel * 1.35f)
      val rightOffsetY = baseHandSize * (0.05f + travel * 0.65f)
      val rightTilt = 20f + travel * 18f

      withTransform({
        translate(left = cx + rightOffsetX, top = cy + rightOffsetY)
        rotate(degrees = rightTilt, pivot = Offset.Zero)
        scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
      }) {
        drawSculptedClapHand(handSize = baseHandSize, isRightHand = true)
      }
    }

    // Minimalist "VYBE CLAP" monochrome pill badge appearing on impact
    val badgeScale = if (hasImpacted) (1f + (1f - ip).coerceIn(0f, 1f) * 0.1f) else 0.7f
    AnimatedVisibility(
      visible = hasImpacted,
      enter = fadeIn(tween(100)),
      exit = fadeOut(tween(150)),
      modifier = Modifier
        .align(Alignment.Center)
        .offset(y = 118.dp)
        .scale(badgeScale)
    ) {
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(100.dp))
          .background(Color(0xFF101010).copy(alpha = 0.94f))
          .border(1.dp, Color(0xFF242424), RoundedCornerShape(100.dp))
          .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        VybeClapGlyphIcon(size = 16.dp, tint = Color.White, filled = true)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "VYBE CLAP",
          fontFamily = PlusJakartaSansFontFamily,
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 1.4.sp,
          color = Color.White
        )
      }
    }
  }
}

/**
 * Draws a sculpted 3D-lit dark-obsidian/metallic human palm & fingers centered around Offset.Zero.
 */
private fun DrawScope.drawSculptedClapHand(handSize: Float, isRightHand: Boolean) {
  val s = handSize
  val handPath = Path().apply {
    // Wrist base -> thumb -> index -> middle -> ring -> pinky -> palm heel
    moveTo(-s * 0.24f, s * 0.42f)
    cubicTo(-s * 0.34f, s * 0.18f, -s * 0.32f, -s * 0.02f, -s * 0.22f, -s * 0.14f)
    // Thumb curve
    cubicTo(-s * 0.36f, -s * 0.24f, -s * 0.44f, -s * 0.42f, -s * 0.33f, -s * 0.48f)
    cubicTo(-s * 0.22f, -s * 0.52f, -s * 0.12f, -s * 0.32f, -s * 0.08f, -s * 0.22f)
    // Index finger
    lineTo(-s * 0.02f, -s * 0.62f)
    cubicTo(0f, -s * 0.72f, s * 0.10f, -s * 0.71f, s * 0.10f, -s * 0.60f)
    lineTo(s * 0.08f, -s * 0.26f)
    // Middle finger
    lineTo(s * 0.14f, -s * 0.68f)
    cubicTo(s * 0.16f, -s * 0.77f, s * 0.26f, -s * 0.75f, s * 0.25f, -s * 0.65f)
    lineTo(s * 0.20f, -s * 0.23f)
    // Ring finger
    lineTo(s * 0.28f, -s * 0.58f)
    cubicTo(s * 0.30f, -s * 0.67f, s * 0.38f, -s * 0.64f, s * 0.37f, -s * 0.55f)
    lineTo(s * 0.28f, -s * 0.16f)
    // Pinky finger
    lineTo(s * 0.38f, -s * 0.42f)
    cubicTo(s * 0.40f, -s * 0.50f, s * 0.46f, -s * 0.47f, s * 0.45f, -s * 0.38f)
    lineTo(s * 0.30f, s * 0.06f)
    // Palm outer curve back to wrist
    cubicTo(s * 0.28f, s * 0.28f, s * 0.14f, s * 0.44f, -s * 0.06f, s * 0.45f)
    close()
  }

  val specularBrush = Brush.linearGradient(
    colors = if (isRightHand) {
      listOf(Color(0xFFFFFFFF), Color(0xFF8C8C8C), Color(0xFF1F1F1F))
    } else {
      listOf(Color(0xFFF5F5F5), Color(0xFF7A7A7A), Color(0xFF1A1A1A))
    },
    start = Offset(-s * 0.4f, -s * 0.7f),
    end = Offset(s * 0.45f, s * 0.45f)
  )

  drawPath(path = handPath, brush = specularBrush, style = Fill)
  drawPath(
    path = handPath,
    color = Color.White.copy(alpha = 0.85f),
    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
  )

  // Sculpted palm crease highlight for 3D depth
  val creasePath = Path().apply {
    moveTo(-s * 0.08f, s * 0.08f)
    cubicTo(s * 0.04f, -s * 0.04f, s * 0.16f, 0f, s * 0.21f, s * 0.10f)
  }
  drawPath(
    path = creasePath,
    color = Color.White.copy(alpha = 0.32f),
    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
  )
}
