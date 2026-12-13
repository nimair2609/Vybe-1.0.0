package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.VybeActiveVioletDeep
import com.example.ui.theme.VybeActiveVioletLight

/**
 * Original VYBE Gradient Ribbon V Mark rendered directly from the authentic brand asset
 * without redrawing, recoloring, or distorting its proportions.
 */
@Composable
fun VybeOriginalVMark(
  size: Dp = 22.dp,
  contentDescriptionText: String? = "VYBE",
  modifier: Modifier = Modifier
) {
  Image(
    painter = painterResource(id = R.drawable.vybe_ribbon_v_transparent),
    contentDescription = contentDescriptionText,
    contentScale = ContentScale.Fit,
    modifier = modifier.size(size)
  )
}

/**
 * Custom Navigation Icon 1 — Feed ("The Flow"):
 * 3 stacked rounded horizontal stream bars.
 * Active state renders in signature VYBE violet-indigo; inactive renders clean monochrome.
 */
@Composable
fun VybeNavFeedIcon(
  selected: Boolean,
  tint: Color,
  size: Dp = 22.dp,
  contentDescriptionText: String? = "Feed",
  modifier: Modifier = Modifier
) {
  val semanticsMod = if (contentDescriptionText != null) {
    modifier.semantics { contentDescription = contentDescriptionText }
  } else modifier

  Canvas(modifier = semanticsMod.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val barWidth = w * 0.72f
    val barHeight = h * 0.19f
    val left = (w - barWidth) * 0.5f
    val radius = CornerRadius(barHeight * 0.5f, barHeight * 0.5f)
    val ys = listOf(h * 0.14f, h * 0.405f, h * 0.67f)

    if (selected) {
      val topBrush = Brush.horizontalGradient(
        listOf(VybeActiveVioletDeep, tint)
      )
      val midBrush = Brush.horizontalGradient(
        listOf(tint, Color(0xFF7B6BFF))
      )
      val botBrush = Brush.horizontalGradient(
        listOf(Color(0xFF7B6BFF), VybeActiveVioletLight.copy(alpha = 0.88f))
      )
      drawRoundRect(brush = topBrush, topLeft = Offset(left, ys[0]), size = Size(barWidth, barHeight), cornerRadius = radius)
      drawRoundRect(brush = midBrush, topLeft = Offset(left, ys[1]), size = Size(barWidth, barHeight), cornerRadius = radius)
      drawRoundRect(brush = botBrush, topLeft = Offset(left, ys[2]), size = Size(barWidth, barHeight), cornerRadius = radius)
    } else {
      val strokePx = (w * 0.08f).coerceAtLeast(1.6f)
      ys.forEach { y ->
        drawRoundRect(
          color = tint,
          topLeft = Offset(left, y),
          size = Size(barWidth, barHeight),
          cornerRadius = radius,
          style = Stroke(width = strokePx)
        )
      }
    }
  }
}

/**
 * Custom Navigation Icon 2 — Explore ("The Discovery"):
 * Geometric compass ring with centered dual-triangle compass needle.
 */
@Composable
fun VybeNavExploreIcon(
  selected: Boolean,
  tint: Color,
  size: Dp = 22.dp,
  contentDescriptionText: String? = "Explore",
  modifier: Modifier = Modifier
) {
  val semanticsMod = if (contentDescriptionText != null) {
    modifier.semantics { contentDescription = contentDescriptionText }
  } else modifier

  Canvas(modifier = semanticsMod.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val cx = w * 0.5f
    val cy = h * 0.5f
    val strokePx = (w * 0.082f).coerceAtLeast(1.7f)
    val radius = w * 0.40f

    drawCircle(
      color = tint,
      radius = radius,
      center = Offset(cx, cy),
      style = Stroke(width = strokePx)
    )

    // Diagonal diamond needle pointing NE / SW
    val needlePath = Path().apply {
      moveTo(w * 0.67f, h * 0.33f)
      lineTo(w * 0.54f, h * 0.54f)
      lineTo(w * 0.33f, h * 0.67f)
      lineTo(w * 0.46f, h * 0.46f)
      close()
    }
    if (selected) {
      drawPath(path = needlePath, color = tint, style = Fill)
      drawCircle(color = Color.White, radius = w * 0.045f, center = Offset(cx, cy))
    } else {
      drawPath(
        path = needlePath,
        color = tint,
        style = Stroke(width = strokePx * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
      )
      drawCircle(color = tint, radius = w * 0.04f, center = Offset(cx, cy))
    }
  }
}

/**
 * Custom Navigation Icon 4 — Inbox ("The Connection"):
 * Rounded chat speech bubble with lower-left tail and 3 centered dots.
 */
@Composable
fun VybeNavInboxIcon(
  selected: Boolean,
  tint: Color,
  size: Dp = 22.dp,
  contentDescriptionText: String? = "Inbox",
  modifier: Modifier = Modifier
) {
  val semanticsMod = if (contentDescriptionText != null) {
    modifier.semantics { contentDescription = contentDescriptionText }
  } else modifier

  Canvas(modifier = semanticsMod.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val strokePx = (w * 0.082f).coerceAtLeast(1.7f)

    val bubblePath = Path().apply {
      moveTo(w * 0.24f, h * 0.16f)
      lineTo(w * 0.76f, h * 0.16f)
      quadraticBezierTo(w * 0.88f, h * 0.16f, w * 0.88f, h * 0.28f)
      lineTo(w * 0.88f, h * 0.62f)
      quadraticBezierTo(w * 0.88f, h * 0.74f, w * 0.76f, h * 0.74f)
      lineTo(w * 0.40f, h * 0.74f)
      lineTo(w * 0.22f, h * 0.86f)
      lineTo(w * 0.24f, h * 0.74f)
      quadraticBezierTo(w * 0.12f, h * 0.74f, w * 0.12f, h * 0.62f)
      lineTo(w * 0.12f, h * 0.28f)
      quadraticBezierTo(w * 0.12f, h * 0.16f, w * 0.24f, h * 0.16f)
      close()
    }

    if (selected) {
      drawPath(path = bubblePath, color = tint, style = Fill)
    } else {
      drawPath(
        path = bubblePath,
        color = tint,
        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
      )
    }

    val dotColor = if (selected) Color.White else tint
    val dotR = w * 0.052f
    val dotY = h * 0.45f
    drawCircle(color = dotColor, radius = dotR, center = Offset(w * 0.34f, dotY))
    drawCircle(color = dotColor, radius = dotR, center = Offset(w * 0.50f, dotY))
    drawCircle(color = dotColor, radius = dotR, center = Offset(w * 0.66f, dotY))
  }
}

/**
 * Custom Navigation Icon 5 — Reels ("The Motion"):
 * Geometric rounded clapperboard video frame with top diagonal slate stripes and centered play triangle.
 */
@Composable
fun VybeNavReelsIcon(
  selected: Boolean,
  tint: Color,
  size: Dp = 22.dp,
  contentDescriptionText: String? = "Reels",
  modifier: Modifier = Modifier
) {
  val semanticsMod = if (contentDescriptionText != null) {
    modifier.semantics { contentDescription = contentDescriptionText }
  } else modifier

  Canvas(modifier = semanticsMod.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val strokePx = (w * 0.082f).coerceAtLeast(1.7f)
    val left = w * 0.13f
    val top = h * 0.16f
    val boxW = w * 0.74f
    val boxH = h * 0.68f
    val corner = CornerRadius(w * 0.14f, w * 0.14f)

    if (selected) {
      drawRoundRect(
        color = tint,
        topLeft = Offset(left, top),
        size = Size(boxW, boxH),
        cornerRadius = corner,
        style = Fill
      )
      drawLine(
        color = Color.White,
        start = Offset(left + strokePx * 0.4f, h * 0.36f),
        end = Offset(left + boxW - strokePx * 0.4f, h * 0.36f),
        strokeWidth = strokePx * 0.85f
      )
      drawLine(
        color = Color.White,
        start = Offset(w * 0.37f, top + strokePx * 0.3f),
        end = Offset(w * 0.45f, h * 0.36f),
        strokeWidth = strokePx * 0.85f
      )
      drawLine(
        color = Color.White,
        start = Offset(w * 0.58f, top + strokePx * 0.3f),
        end = Offset(w * 0.66f, h * 0.36f),
        strokeWidth = strokePx * 0.85f
      )
    } else {
      drawRoundRect(
        color = tint,
        topLeft = Offset(left, top),
        size = Size(boxW, boxH),
        cornerRadius = corner,
        style = Stroke(width = strokePx)
      )
      drawLine(
        color = tint,
        start = Offset(left, h * 0.36f),
        end = Offset(left + boxW, h * 0.36f),
        strokeWidth = strokePx * 0.9f
      )
      drawLine(
        color = tint,
        start = Offset(w * 0.37f, top),
        end = Offset(w * 0.45f, h * 0.36f),
        strokeWidth = strokePx * 0.9f
      )
      drawLine(
        color = tint,
        start = Offset(w * 0.58f, top),
        end = Offset(w * 0.66f, h * 0.36f),
        strokeWidth = strokePx * 0.9f
      )
    }

    // Play triangle in lower frame
    val playColor = if (selected) Color.White else tint
    val playPath = Path().apply {
      moveTo(w * 0.43f, h * 0.48f)
      lineTo(w * 0.63f, h * 0.60f)
      lineTo(w * 0.43f, h * 0.72f)
      close()
    }
    drawPath(path = playPath, color = playColor, style = Fill)
  }
}

/**
 * Reaction Icon 2 — LOVE: Clean geometric heart silhouette.
 */
@Composable
fun VybeLoveReactionGlyph(
  tint: Color,
  filled: Boolean = true,
  size: Dp = 20.dp,
  contentDescriptionText: String? = "Love",
  modifier: Modifier = Modifier
) {
  val semanticsMod = if (contentDescriptionText != null) {
    modifier.semantics { contentDescription = contentDescriptionText }
  } else modifier

  Canvas(modifier = semanticsMod.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val strokePx = (w * 0.085f).coerceAtLeast(1.6f)
    val heartPath = Path().apply {
      moveTo(w * 0.50f, h * 0.86f)
      cubicTo(w * 0.24f, h * 0.67f, w * 0.11f, h * 0.51f, w * 0.11f, h * 0.34f)
      cubicTo(w * 0.11f, h * 0.21f, w * 0.21f, h * 0.13f, w * 0.33f, h * 0.13f)
      cubicTo(w * 0.42f, h * 0.13f, w * 0.47f, h * 0.18f, w * 0.50f, h * 0.25f)
      cubicTo(w * 0.53f, h * 0.18f, w * 0.58f, h * 0.13f, w * 0.67f, h * 0.13f)
      cubicTo(w * 0.79f, h * 0.13f, w * 0.89f, h * 0.21f, w * 0.89f, h * 0.34f)
      cubicTo(w * 0.89f, h * 0.51f, w * 0.76f, h * 0.67f, w * 0.50f, h * 0.86f)
      close()
    }
    if (filled) {
      drawPath(path = heartPath, color = tint, style = Fill)
    } else {
      drawPath(
        path = heartPath,
        color = tint,
        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
      )
    }
  }
}

/**
 * Reaction Icon 3 — FIRE: Clean silhouette flame with crisp inner teardrop flame core.
 */
@Composable
fun VybeFireReactionGlyph(
  tint: Color,
  cutoutColor: Color,
  size: Dp = 20.dp,
  contentDescriptionText: String? = "Fire",
  modifier: Modifier = Modifier
) {
  val semanticsMod = if (contentDescriptionText != null) {
    modifier.semantics { contentDescription = contentDescriptionText }
  } else modifier

  Canvas(modifier = semanticsMod.size(size)) {
    val w = this.size.width
    val h = this.size.height

    val outerFlame = Path().apply {
      moveTo(w * 0.52f, h * 0.10f)
      cubicTo(w * 0.62f, h * 0.24f, w * 0.82f, h * 0.36f, w * 0.82f, h * 0.60f)
      cubicTo(w * 0.82f, h * 0.79f, w * 0.68f, h * 0.90f, w * 0.50f, h * 0.90f)
      cubicTo(w * 0.31f, h * 0.90f, w * 0.18f, h * 0.78f, w * 0.18f, h * 0.59f)
      cubicTo(w * 0.18f, h * 0.45f, w * 0.25f, h * 0.35f, w * 0.32f, h * 0.28f)
      cubicTo(w * 0.32f, h * 0.39f, w * 0.37f, h * 0.43f, w * 0.41f, h * 0.42f)
      cubicTo(w * 0.39f, h * 0.29f, w * 0.44f, h * 0.18f, w * 0.52f, h * 0.10f)
      close()
    }
    val innerCore = Path().apply {
      moveTo(w * 0.50f, h * 0.53f)
      cubicTo(w * 0.58f, h * 0.60f, w * 0.62f, h * 0.67f, w * 0.62f, h * 0.74f)
      cubicTo(w * 0.62f, h * 0.82f, w * 0.56f, h * 0.86f, w * 0.50f, h * 0.86f)
      cubicTo(w * 0.44f, h * 0.86f, w * 0.38f, h * 0.82f, w * 0.38f, h * 0.74f)
      cubicTo(w * 0.38f, h * 0.67f, w * 0.43f, h * 0.60f, w * 0.50f, h * 0.53f)
      close()
    }
    drawPath(path = outerFlame, color = tint, style = Fill)
    drawPath(path = innerCore, color = cutoutColor, style = Fill)
  }
}

/**
 * Reaction Icon 4 — HAHA: Minimalist laughing face with happy arc eyes, open smile, and top-right sparkle.
 */
@Composable
fun VybeHahaReactionGlyph(
  tint: Color,
  size: Dp = 20.dp,
  contentDescriptionText: String? = "Haha",
  modifier: Modifier = Modifier
) {
  val semanticsMod = if (contentDescriptionText != null) {
    modifier.semantics { contentDescription = contentDescriptionText }
  } else modifier

  Canvas(modifier = semanticsMod.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val strokePx = (w * 0.078f).coerceAtLeast(1.5f)
    val cx = w * 0.47f
    val cy = h * 0.53f
    val r = w * 0.35f

    // Open-top face ring leaving room for sparkle
    drawArc(
      color = tint,
      startAngle = -5f,
      sweepAngle = 312f,
      useCenter = false,
      topLeft = Offset(cx - r, cy - r),
      size = Size(r * 2f, r * 2f),
      style = Stroke(width = strokePx, cap = StrokeCap.Round)
    )

    // Happy curved eyes
    drawArc(
      color = tint,
      startAngle = 195f,
      sweepAngle = 150f,
      useCenter = false,
      topLeft = Offset(w * 0.27f, h * 0.39f),
      size = Size(w * 0.14f, h * 0.12f),
      style = Stroke(width = strokePx * 0.9f, cap = StrokeCap.Round)
    )
    drawArc(
      color = tint,
      startAngle = 195f,
      sweepAngle = 150f,
      useCenter = false,
      topLeft = Offset(w * 0.52f, h * 0.39f),
      size = Size(w * 0.14f, h * 0.12f),
      style = Stroke(width = strokePx * 0.9f, cap = StrokeCap.Round)
    )

    // Open D-shaped laugh mouth
    val mouth = Path().apply {
      moveTo(w * 0.30f, h * 0.57f)
      lineTo(w * 0.64f, h * 0.57f)
      cubicTo(w * 0.63f, h * 0.74f, w * 0.31f, h * 0.74f, w * 0.30f, h * 0.57f)
      close()
    }
    drawPath(path = mouth, color = tint, style = Fill)

    // Small 4-point sparkle at top-right
    val sx = w * 0.81f
    val sy = h * 0.22f
    val sr = w * 0.12f
    val ir = sr * 0.32f
    val spark = Path().apply {
      moveTo(sx, sy - sr)
      lineTo(sx + ir, sy - ir)
      lineTo(sx + sr, sy)
      lineTo(sx + ir, sy + ir)
      lineTo(sx, sy + sr)
      lineTo(sx - ir, sy + ir)
      lineTo(sx - sr, sy)
      lineTo(sx - ir, sy - ir)
      close()
    }
    drawPath(path = spark, color = tint, style = Fill)
  }
}

/**
 * Reaction Icon 5 — WOW: Solid circular surprised face with clean eyes and vertical O-mouth.
 */
@Composable
fun VybeWowReactionGlyph(
  tint: Color,
  cutoutColor: Color,
  size: Dp = 20.dp,
  contentDescriptionText: String? = "Wow",
  modifier: Modifier = Modifier
) {
  val semanticsMod = if (contentDescriptionText != null) {
    modifier.semantics { contentDescription = contentDescriptionText }
  } else modifier

  Canvas(modifier = semanticsMod.size(size)) {
    val w = this.size.width
    val h = this.size.height
    drawCircle(color = tint, radius = w * 0.39f, center = Offset(w * 0.50f, h * 0.50f))
    // Eyes
    val eyeR = w * 0.068f
    drawCircle(color = cutoutColor, radius = eyeR, center = Offset(w * 0.36f, h * 0.40f))
    drawCircle(color = cutoutColor, radius = eyeR, center = Offset(w * 0.64f, h * 0.40f))
    // Surprised O mouth
    drawOval(
      color = cutoutColor,
      topLeft = Offset(w * 0.415f, h * 0.54f),
      size = Size(w * 0.17f, h * 0.23f)
    )
  }
}

/**
 * Reaction Icon 6 — 100 (HUNDRED): Clean geometric "100" badge with signature double underline.
 */
@Composable
fun VybeHundredReactionGlyph(
  tint: Color,
  size: Dp = 20.dp,
  contentDescriptionText: String? = "100",
  modifier: Modifier = Modifier
) {
  val semanticsMod = if (contentDescriptionText != null) {
    modifier.semantics { contentDescription = contentDescriptionText }
  } else modifier

  Canvas(modifier = semanticsMod.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val strokePx = (w * 0.088f).coerceAtLeast(1.6f)

    rotate(degrees = -7f, pivot = Offset(w * 0.50f, h * 0.50f)) {
      // Digit '1'
      val onePath = Path().apply {
        moveTo(w * 0.16f, h * 0.30f)
        lineTo(w * 0.23f, h * 0.22f)
        lineTo(w * 0.23f, h * 0.58f)
      }
      drawPath(
        path = onePath,
        color = tint,
        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
      )

      // First '0'
      drawOval(
        color = tint,
        topLeft = Offset(w * 0.33f, h * 0.22f),
        size = Size(w * 0.21f, h * 0.36f),
        style = Stroke(width = strokePx)
      )

      // Second '0'
      drawOval(
        color = tint,
        topLeft = Offset(w * 0.62f, h * 0.22f),
        size = Size(w * 0.21f, h * 0.36f),
        style = Stroke(width = strokePx)
      )

      // Double underline
      drawLine(
        color = tint,
        start = Offset(w * 0.15f, h * 0.72f),
        end = Offset(w * 0.85f, h * 0.70f),
        strokeWidth = strokePx * 0.9f,
        cap = StrokeCap.Round
      )
      drawLine(
        color = tint,
        start = Offset(w * 0.18f, h * 0.83f),
        end = Offset(w * 0.80f, h * 0.81f),
        strokeWidth = strokePx * 0.9f,
        cap = StrokeCap.Round
      )
    }
  }
}
