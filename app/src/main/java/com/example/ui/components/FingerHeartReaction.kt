package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.data.model.VybeReaction
import com.example.ui.theme.LocalVybePalette
import com.example.ui.theme.VybeActiveVioletDark
import com.example.ui.theme.VybeActiveVioletLight
import com.example.ui.theme.VybeBrandCyan
import com.example.ui.theme.VybeBrandMagenta
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

val FingerHeartPinkStart = VybeBrandCyan
val FingerHeartMagentaMid = VybeActiveVioletLight
val FingerHeartGlowPurple = VybeBrandMagenta

internal enum class ReactionGestureOutcome {
  TAP,
  LONG_PRESS,
  CANCELLED_BY_SCROLL
}

/**
 * Scroll-safe pointer detector:
 * - Returns [ReactionGestureOutcome.CANCELLED_BY_SCROLL] without consuming events as soon as the
 *   pointer moves beyond `touchSlop` or is consumed by a parent scrollable (`LazyColumn` / `Pager`).
 * - Returns [ReactionGestureOutcome.TAP] on a clean press-and-release before `longPressTimeoutMillis`.
 * - Returns [ReactionGestureOutcome.LONG_PRESS] only when held steady for `longPressTimeoutMillis`.
 */
internal suspend fun AwaitPointerEventScope.awaitScrollSafeTapOrLongPress(
  startPosition: Offset,
  pointerId: PointerId
): ReactionGestureOutcome {
  val slop = viewConfiguration.touchSlop
  val result = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
    while (true) {
      val event = awaitPointerEvent()
      val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull()
        ?: return@withTimeoutOrNull ReactionGestureOutcome.CANCELLED_BY_SCROLL

      if (change.isConsumed || (change.position - startPosition).getDistance() > slop) {
        return@withTimeoutOrNull ReactionGestureOutcome.CANCELLED_BY_SCROLL
      }
      if (!change.pressed) {
        change.consume()
        return@withTimeoutOrNull ReactionGestureOutcome.TAP
      }
    }
    @Suppress("UNREACHABLE_CODE")
    ReactionGestureOutcome.CANCELLED_BY_SCROLL
  }
  return result ?: ReactionGestureOutcome.LONG_PRESS
}

/**
 * Signature VYBE Universal Reaction Icon:
 * Displays the authentic VYBE gradient V logo by default without redrawing or recoloring it.
 */
@Composable
fun VybeUniversalReactionIcon(
  isActive: Boolean,
  modifier: Modifier = Modifier,
  size: Dp = 24.dp,
  forceDarkSurface: Boolean = false,
  inactiveTintOverride: Color? = null,
  contentDescriptionText: String? = null
) {
  val semanticsModifier = if (contentDescriptionText != null) {
    modifier.semantics { contentDescription = contentDescriptionText }
  } else {
    modifier
  }

  Box(
    contentAlignment = Alignment.Center,
    modifier = semanticsModifier
      .size(size)
      .graphicsLayer {
        alpha = if (isActive) 1f else 0.78f
      }
  ) {
    VybeOriginalVMark(
      size = size,
      contentDescriptionText = null
    )
  }
}

@Composable
fun FingerHeartIcon(
  isLiked: Boolean,
  modifier: Modifier = Modifier,
  size: Dp = 24.dp,
  forceDarkSurface: Boolean = false,
  inactiveTintOverride: Color? = null,
  contentDescriptionText: String? = null
) {
  VybeUniversalReactionIcon(
    isActive = isLiked,
    modifier = modifier,
    size = size,
    forceDarkSurface = forceDarkSurface,
    inactiveTintOverride = inactiveTintOverride,
    contentDescriptionText = contentDescriptionText
  )
}

@Composable
fun VybeUniversalReaction(
  isLiked: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  userReaction: VybeReaction? = null,
  onReact: ((VybeReaction) -> Unit)? = null,
  count: Int? = null,
  showZeroCount: Boolean = false,
  iconSize: Dp = 23.dp,
  forceDarkSurface: Boolean = false,
  inactiveTintOverride: Color? = null,
  countColorOverride: Color? = null,
  compactPadding: Boolean = false,
  testTag: String? = null,
  contentDescriptionText: String = if (isLiked) "Remove VYBE reaction" else "Send VYBE reaction"
) {
  FingerHeartReaction(
    isLiked = isLiked,
    onClick = onClick,
    modifier = modifier,
    userReaction = userReaction,
    onReact = onReact,
    count = count,
    showZeroCount = showZeroCount,
    iconSize = iconSize,
    forceDarkSurface = forceDarkSurface,
    inactiveTintOverride = inactiveTintOverride,
    countColorOverride = countColorOverride,
    compactPadding = compactPadding,
    testTag = testTag,
    contentDescriptionText = contentDescriptionText
  )
}

/**
 * VYBE Pulse Reaction Control:
 * - Single tap toggles default VYBE reaction (original gradient V mark) or clears active reaction
 * - Long-press (press-hold-drag-release or tap-to-choose) opens the 6-reaction floating selector:
 *   VYBE, Love, Fire, Haha, Wow, 100
 * - Shared VYBE Pulse animation: V scales up -> gradient ring expands -> settles smoothly (respects reduced motion)
 * - Dual-theme native Light & Dark pill styling matching the signature mockup
 */
@Composable
fun FingerHeartReaction(
  isLiked: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  userReaction: VybeReaction? = null,
  onReact: ((VybeReaction) -> Unit)? = null,
  count: Int? = null,
  showZeroCount: Boolean = false,
  iconSize: Dp = 23.dp,
  forceDarkSurface: Boolean = false,
  inactiveTintOverride: Color? = null,
  countColorOverride: Color? = null,
  compactPadding: Boolean = false,
  testTag: String? = null,
  contentDescriptionText: String = if (isLiked) "Remove VYBE reaction" else "Send VYBE reaction"
) {
  val haptic = LocalHapticFeedback.current
  val densityObj = LocalDensity.current
  val palette = LocalVybePalette.current
  val reducedMotion = rememberVybeReducedMotion()
  val scope = rememberCoroutineScope()

  val scale = remember { Animatable(1f) }
  val pulseRing = remember { Animatable(0f) }

  var isSelectorVisible by remember { mutableStateOf(false) }
  var hoveredIndex by remember { mutableStateOf<Int?>(null) }
  val reactions = remember { VybeReaction.values() }

  val effectiveReaction = userReaction ?: if (isLiked) VybeReaction.VYBE else null
  val isActive = effectiveReaction != null

  val currentIsActive by rememberUpdatedState(isActive)
  val currentEffectiveReaction by rememberUpdatedState(effectiveReaction)
  val currentOnClick by rememberUpdatedState(onClick)
  val currentOnReact by rememberUpdatedState(onReact)

  val isLightTheme = !forceDarkSurface && !palette.isDark &&
    MaterialTheme.colorScheme.background.luminance() > 0.5f

  val pillBg = when {
    forceDarkSurface && isActive -> Color(0xFF171828)
    !compactPadding && isActive -> palette.reactionPillBg
    !compactPadding && !isActive && isLightTheme -> Color(0xFFF6F7FB)
    !compactPadding && !isActive && !isLightTheme -> Color(0xFF12131C)
    else -> Color.Transparent
  }
  val pillBorder = when {
    forceDarkSurface && isActive -> BorderStroke(1.dp, Color(0xFF2D2F4A))
    !compactPadding && isActive -> BorderStroke(1.dp, palette.reactionPillBorder)
    else -> null
  }
  val resolvedCountColor = when {
    isActive && isLightTheme -> Color(0xFF111827)
    isActive -> Color.White
    countColorOverride != null -> countColorOverride
    isLightTheme -> Color(0xFF111827)
    else -> Color(0xFFE2E8F0)
  }

  val playReactionAnimation: (Boolean) -> Unit = { becomingActive ->
    scope.launch {
      if (reducedMotion) {
        scale.snapTo(1f)
        pulseRing.snapTo(0f)
      } else if (becomingActive) {
        launch {
          pulseRing.snapTo(0.05f)
          pulseRing.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
          pulseRing.snapTo(0f)
        }
        scale.animateTo(1.22f, animationSpec = tween(150, easing = FastOutSlowInEasing))
        scale.animateTo(1.0f, animationSpec = tween(170, easing = FastOutSlowInEasing))
      } else {
        scale.animateTo(0.88f, animationSpec = tween(100, easing = FastOutSlowInEasing))
        scale.animateTo(1.0f, animationSpec = tween(140, easing = FastOutSlowInEasing))
      }
    }
  }

  val triggerSingleTap: () -> Unit = {
    val becomingActive = !currentIsActive
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    currentOnClick()
    playReactionAnimation(becomingActive)
  }

  val taggedModifier = if (testTag != null) modifier.testTag(testTag) else modifier

  Box(
    contentAlignment = Alignment.Center,
    modifier = taggedModifier
  ) {
    if (isSelectorVisible) {
      val popupOffset = with(densityObj) {
        IntOffset(x = (-10).dp.roundToPx(), y = (-92).dp.roundToPx())
      }
      Popup(
        alignment = Alignment.TopStart,
        offset = popupOffset,
        onDismissRequest = {
          isSelectorVisible = false
          hoveredIndex = null
        },
        properties = PopupProperties(
          focusable = false,
          clippingEnabled = false
        )
      ) {
        VybeReactionSelector(
          selectedReaction = effectiveReaction,
          hoveredIndex = hoveredIndex,
          isLightTheme = isLightTheme,
          showCaretTop = false,
          caretOffsetX = 24.dp,
          onSelectReaction = { rx ->
            currentOnReact?.invoke(rx)
            playReactionAnimation(currentEffectiveReaction != rx)
            isSelectorVisible = false
            hoveredIndex = null
          },
          onDismiss = {
            isSelectorVisible = false
            hoveredIndex = null
          },
          testTag = if (testTag != null) "${testTag}_selector" else "vybe_universal_reaction_selector"
        )
      }
    }

    // Expanding VYBE Pulse gradient ring on activation
    val ringVal = pulseRing.value
    if (ringVal > 0f && ringVal < 1f) {
      Canvas(modifier = Modifier.size(iconSize * 2.1f)) {
        val ringRadius = (size.minDimension * 0.24f) + (size.minDimension * 0.26f * ringVal)
        val ringAlpha = (1f - ringVal) * 0.72f
        drawCircle(
          brush = Brush.linearGradient(
            listOf(
              VybeBrandCyan.copy(alpha = ringAlpha),
              VybeActiveVioletLight.copy(alpha = ringAlpha),
              VybeBrandMagenta.copy(alpha = ringAlpha)
            )
          ),
          radius = ringRadius,
          style = Stroke(width = (2.4f * (1f - ringVal * 0.45f)).coerceAtLeast(1f))
        )
      }
    }

    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .defaultMinSize(
          minWidth = if (compactPadding) 36.dp else 48.dp,
          minHeight = if (compactPadding) 36.dp else 48.dp
        )
        .semantics {
          role = Role.Button
          contentDescription = contentDescriptionText
          onClick {
            triggerSingleTap()
            true
          }
          if (currentOnReact != null) {
            onLongClick {
              isSelectorVisible = true
              hoveredIndex = 0
              true
            }
          }
        }
        .pointerInput(compactPadding) {
          awaitEachGesture {
            try {
              val down = awaitFirstDown(requireUnconsumed = false)
              hoveredIndex = null

              when (awaitScrollSafeTapOrLongPress(down.position, down.id)) {
                ReactionGestureOutcome.CANCELLED_BY_SCROLL -> {
                  isSelectorVisible = false
                  hoveredIndex = null
                }

                ReactionGestureOutcome.TAP -> {
                  triggerSingleTap()
                }

                ReactionGestureOutcome.LONG_PRESS -> {
                  val reactCallback = currentOnReact
                  if (reactCallback == null) {
                    val slop = viewConfiguration.touchSlop
                    var scrolled = false
                    while (true) {
                      val ev = awaitPointerEvent()
                      val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull() ?: break
                      if ((ch.position - down.position).getDistance() > slop || ch.isConsumed) {
                        scrolled = true
                        break
                      }
                      if (!ch.pressed) {
                        ch.consume()
                        break
                      }
                    }
                    if (!scrolled) triggerSingleTap()
                  } else {
                    isSelectorVisible = true
                    hoveredIndex = 0
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                    val barStartX = -10f * density
                    val barEndX = 282f * density
                    val cancelMinY = -132f * density
                    val cancelMaxY = 72f * density

                    while (true) {
                      val event = awaitPointerEvent()
                      val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.firstOrNull() ?: break

                      if (!change.pressed) {
                        val chosenIdx = hoveredIndex
                        if (chosenIdx != null && chosenIdx in reactions.indices) {
                          val chosenRx = reactions[chosenIdx]
                          reactCallback(chosenRx)
                          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                          playReactionAnimation(currentEffectiveReaction != chosenRx)
                        }
                        isSelectorVisible = false
                        hoveredIndex = null
                        change.consume()
                        break
                      }

                      val cx = change.position.x
                      val cy = change.position.y
                      if (cy in cancelMinY..cancelMaxY && cx in (barStartX - 24f * density)..(barEndX + 24f * density)) {
                        val progress = ((cx - barStartX) / (barEndX - barStartX)).coerceIn(0f, 0.999f)
                        val nextIdx = (progress * reactions.size).toInt().coerceIn(reactions.indices)
                        if (nextIdx != hoveredIndex) {
                          hoveredIndex = nextIdx
                          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                      } else {
                        hoveredIndex = null
                      }
                      change.consume()
                    }
                  }
                }
              }
            } finally {
              isSelectorVisible = false
              hoveredIndex = null
            }
          }
        }
    ) {
      Surface(
        color = pillBg,
        border = pillBorder,
        shape = RoundedCornerShape(999.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(if (compactPadding) 4.dp else 6.dp),
          modifier = Modifier.padding(
            horizontal = if (compactPadding) 4.dp else 11.dp,
            vertical = if (compactPadding) 3.dp else 6.dp
          )
        ) {
          Box(
            modifier = Modifier.graphicsLayer {
              scaleX = scale.value
              scaleY = scale.value
            },
            contentAlignment = Alignment.Center
          ) {
            if (effectiveReaction != null && effectiveReaction != VybeReaction.VYBE) {
              VybeReactionOutlineIcon(
                reaction = effectiveReaction,
                size = iconSize,
                tint = reactionColor(effectiveReaction, isLightSurface = isLightTheme),
                cutoutColor = if (pillBg != Color.Transparent) pillBg else if (isLightTheme) Color.White else Color(0xFF101010),
                forceDarkSurface = forceDarkSurface,
                modifier = Modifier.semantics { contentDescription = "${effectiveReaction.label} reaction" }
              )
            } else {
              VybeUniversalReactionIcon(
                isActive = isActive,
                size = iconSize,
                forceDarkSurface = forceDarkSurface,
                inactiveTintOverride = inactiveTintOverride,
                contentDescriptionText = contentDescriptionText
              )
            }
          }

          if (count != null && (count > 0 || showZeroCount)) {
            AnimatedContent(
              targetState = count,
              transitionSpec = {
                if (targetState > initialState) {
                  (slideInVertically { height -> height / 2 } + fadeIn(tween(160)))
                    .togetherWith(slideOutVertically { height -> -height / 2 } + fadeOut(tween(120)))
                } else {
                  (slideInVertically { height -> -height / 2 } + fadeIn(tween(160)))
                    .togetherWith(slideOutVertically { height -> height / 2 } + fadeOut(tween(120)))
                }
              },
              label = "vybe_universal_reaction_count"
            ) { animatedCount ->
              Text(
                text = formatCompactReactionCount(animatedCount),
                color = resolvedCountColor,
                fontSize = if (compactPadding) 12.sp else 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Shared VYBE Pulse Double-Tap Animation Overlay for Feed posts and Reels:
 * - Scales up the original VYBE gradient V logo cleanly
 * - Expands a smooth cyan-to-violet gradient pulse ring outward
 * - Settles cleanly without cartoonish bouncy clutter and respects reduced motion
 */
@Composable
fun FingerHeartDoubleTapOverlay(
  visible: Boolean,
  modifier: Modifier = Modifier,
  burstKey: Any = visible
) {
  if (!visible) return

  val reducedMotion = rememberVybeReducedMotion()
  val mainScale = remember(burstKey) { Animatable(if (reducedMotion) 1f else 0.65f) }
  val mainAlpha = remember(burstKey) { Animatable(0f) }
  val ringProgress = remember(burstKey) { Animatable(0f) }

  LaunchedEffect(burstKey, reducedMotion) {
    if (reducedMotion) {
      mainAlpha.snapTo(1f)
      delay(360)
      mainAlpha.animateTo(0f, tween(120))
    } else {
      launch {
        mainAlpha.animateTo(1f, tween(90))
        delay(300)
        mainAlpha.animateTo(0f, tween(180))
      }
      launch {
        ringProgress.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
      }
      mainScale.animateTo(1.18f, tween(180, easing = FastOutSlowInEasing))
      mainScale.animateTo(1.0f, tween(140, easing = FastOutSlowInEasing))
    }
  }

  Box(
    modifier = modifier.testTag("finger_heart_double_tap_overlay"),
    contentAlignment = Alignment.Center
  ) {
    val p = ringProgress.value
    if (!reducedMotion && p > 0f && p < 1f) {
      Canvas(modifier = Modifier.size(164.dp)) {
        val ringAlpha = (1f - p).coerceIn(0f, 1f) * 0.78f
        val radius = size.minDimension * (0.24f + 0.25f * p)
        drawCircle(
          brush = Brush.linearGradient(
            colors = listOf(
              VybeBrandCyan.copy(alpha = ringAlpha),
              VybeActiveVioletLight.copy(alpha = ringAlpha),
              VybeBrandMagenta.copy(alpha = ringAlpha)
            )
          ),
          radius = radius,
          style = Stroke(width = (5.5f * (1f - p * 0.55f)).coerceAtLeast(1.5f))
        )
      }
    }

    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(96.dp)
        .graphicsLayer {
          scaleX = mainScale.value
          scaleY = mainScale.value
          alpha = mainAlpha.value
        }
        .clip(CircleShape)
        .background(Color(0xFF0A0B14).copy(alpha = 0.72f))
    ) {
      VybeOriginalVMark(
        size = 56.dp,
        contentDescriptionText = "VYBE Pulse confirmation"
      )
    }
  }
}

fun formatCompactReactionCount(count: Int): String {
  return when {
    count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000f).replace(".0M", "M")
    count >= 1_000 -> String.format("%.1fK", count / 1_000f).replace(".0K", "K")
    else -> count.toString()
  }
}
