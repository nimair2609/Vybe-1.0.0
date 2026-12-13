package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.HeartBroken
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.data.model.MoodType
import com.example.data.model.VybeReaction
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalVybePalette
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SocialDarkBorder
import com.example.ui.theme.SocialDarkElevated
import com.example.ui.theme.SocialDarkSurface
import com.example.ui.theme.SocialDarkTextPrimary
import com.example.ui.theme.SocialDarkTextSecondary
import com.example.ui.theme.VybeActiveVioletDark
import com.example.ui.theme.VybeActiveVioletDeep
import com.example.ui.theme.VybeActiveVioletLight
import com.example.ui.theme.VybeBrandCyan
import com.example.ui.theme.VybeBrandMagenta
import com.example.ui.theme.VybeTokens
import kotlinx.coroutines.launch

fun reactionColor(reaction: VybeReaction, isLightSurface: Boolean = false): Color = when (reaction) {
  VybeReaction.VYBE -> if (isLightSurface) VybeActiveVioletLight else VybeActiveVioletDark
  VybeReaction.LOVE,
  VybeReaction.FIRE,
  VybeReaction.HAHA,
  VybeReaction.WOW,
  VybeReaction.HUNDRED -> if (isLightSurface) Color(0xFF111827) else Color(0xFFF3F4F6)
}

fun reactionGradient(reaction: VybeReaction): Brush = when (reaction) {
  VybeReaction.VYBE -> Brush.linearGradient(listOf(VybeBrandCyan, VybeActiveVioletLight, VybeBrandMagenta))
  VybeReaction.LOVE,
  VybeReaction.FIRE,
  VybeReaction.HAHA,
  VybeReaction.WOW,
  VybeReaction.HUNDRED -> Brush.linearGradient(listOf(VybeActiveVioletDeep, VybeActiveVioletDark))
}

fun moodOutlineVector(mood: MoodType): ImageVector = when (mood) {
  MoodType.GENERAL -> Icons.Outlined.Language
  MoodType.HAPPY -> Icons.Outlined.AutoAwesome
  MoodType.HEARTBREAK -> Icons.Outlined.HeartBroken
  MoodType.CHILL -> Icons.Outlined.LocalCafe
  MoodType.HEALING -> Icons.Outlined.Spa
  MoodType.FUN -> Icons.Outlined.Whatshot
}

@Composable
fun VybeMoodOutlineIcon(
  mood: MoodType,
  size: Dp = 15.dp,
  tint: Color = mood.accentColor,
  modifier: Modifier = Modifier
) {
  Icon(
    imageVector = moodOutlineVector(mood),
    contentDescription = mood.title,
    tint = tint,
    modifier = modifier.size(size)
  )
}

@Composable
fun VybeClapGlyphIcon(
  size: Dp = 20.dp,
  tint: Color = Color.White,
  filled: Boolean = false,
  modifier: Modifier = Modifier
) {
  VybeHahaReactionGlyph(
    tint = tint,
    size = size,
    contentDescriptionText = "Haha",
    modifier = modifier
  )
}

/**
 * Custom VYBE-branded reaction glyph renderer for all 6 reactions:
 * 1. VYBE (Original gradient V ribbon logo)
 * 2. Love (Minimal Heart)
 * 3. Fire (Clean Flame)
 * 4. Haha (Laughing face + subtle sparkle)
 * 5. Wow (Surprised O-face)
 * 6. 100 (Clean 100 double-underline badge)
 */
@Composable
fun VybeReactionOutlineIcon(
  reaction: VybeReaction,
  size: Dp = 20.dp,
  tint: Color = Color.Unspecified,
  cutoutColor: Color = Color.Unspecified,
  forceDarkSurface: Boolean = false,
  filled: Boolean = true,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  val isLightSurface = !forceDarkSurface && !palette.isDark &&
    MaterialTheme.colorScheme.background.luminance() > 0.5f

  val resolvedTint = if (tint != Color.Unspecified) {
    tint
  } else {
    if (isLightSurface) Color(0xFF111827) else Color(0xFFF3F4F6)
  }

  val resolvedCutout = if (cutoutColor != Color.Unspecified) {
    cutoutColor
  } else {
    if (isLightSurface) Color(0xFFF3F4F8) else Color(0xFF1E202E)
  }

  Box(
    modifier = modifier.size(size),
    contentAlignment = Alignment.Center
  ) {
    when (reaction) {
      VybeReaction.VYBE -> VybeOriginalVMark(
        size = size,
        contentDescriptionText = reaction.label
      )
      VybeReaction.LOVE -> VybeLoveReactionGlyph(
        tint = resolvedTint,
        filled = filled,
        size = size,
        contentDescriptionText = reaction.label
      )
      VybeReaction.FIRE -> VybeFireReactionGlyph(
        tint = resolvedTint,
        cutoutColor = resolvedCutout,
        size = size,
        contentDescriptionText = reaction.label
      )
      VybeReaction.HAHA -> VybeHahaReactionGlyph(
        tint = resolvedTint,
        size = size,
        contentDescriptionText = reaction.label
      )
      VybeReaction.WOW -> VybeWowReactionGlyph(
        tint = resolvedTint,
        cutoutColor = resolvedCutout,
        size = size,
        contentDescriptionText = reaction.label
      )
      VybeReaction.HUNDRED -> VybeHundredReactionGlyph(
        tint = resolvedTint,
        size = size,
        contentDescriptionText = reaction.label
      )
    }
  }
}

/**
 * Floating 6-reaction pill selector matching VYBE Pulse design:
 * - Compact floating horizontal pill with subtle top/bottom caret pointer
 * - 6 circular chips: VYBE, Love, Fire, Haha, Wow, 100
 * - Selected chip highlights with violet-blue ring border and violet-blue label
 */
@Composable
fun VybeReactionSelector(
  selectedReaction: VybeReaction?,
  onSelectReaction: (VybeReaction) -> Unit,
  onDismiss: () -> Unit,
  hoveredIndex: Int? = null,
  isLightTheme: Boolean = !LocalVybePalette.current.isDark,
  showCaretTop: Boolean = true,
  caretOffsetX: Dp = 28.dp,
  testTag: String = "vybe_reaction_selector",
  modifier: Modifier = Modifier
) {
  val bgColor = if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF14151E)
  val borderColor = if (isLightTheme) Color(0xFFE6E8F0) else Color(0xFF27293B)
  val chipBg = if (isLightTheme) Color(0xFFF3F4F8) else Color(0xFF1E202E)
  val selectedRing = if (isLightTheme) VybeActiveVioletLight else VybeActiveVioletDark
  val selectedChipBg = if (isLightTheme) Color(0xFFEEF0FF) else Color(0xFF222442)
  val labelMuted = if (isLightTheme) Color(0xFF525252) else Color(0xFFA1A1AA)
  val labelActive = if (isLightTheme) VybeActiveVioletLight else Color(0xFF818CF8)
  val glyphTint = if (isLightTheme) Color(0xFF111827) else Color(0xFFF3F4F6)

  Column(
    horizontalAlignment = Alignment.Start,
    modifier = modifier
  ) {
    if (showCaretTop) {
      SelectorCaret(
        fillColor = bgColor,
        borderColor = borderColor,
        pointingUp = true,
        modifier = Modifier.padding(start = caretOffsetX)
      )
    }

    Surface(
      color = bgColor,
      shape = RoundedCornerShape(24.dp),
      border = BorderStroke(1.dp, borderColor),
      shadowElevation = 18.dp,
      modifier = Modifier.testTag(testTag)
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        VybeReaction.values().forEachIndexed { idx, reaction ->
          val isHovered = hoveredIndex == idx
          val isSelected = selectedReaction == reaction || isHovered
          val scale by animateFloatAsState(
            targetValue = if (isHovered) 1.18f else if (isSelected) 1.06f else 1f,
            animationSpec = spring(
              dampingRatio = Spring.DampingRatioNoBouncy,
              stiffness = Spring.StiffnessMedium
            ),
            label = "rx_chip_scale_${reaction.name}"
          )
          val activeChipBg = if (isSelected) selectedChipBg else chipBg

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .scale(scale)
              .clip(RoundedCornerShape(14.dp))
              .clickable { onSelectReaction(reaction) }
              .testTag("universal_reaction_option_${reaction.name}")
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(activeChipBg)
                .then(
                  if (isSelected) {
                    Modifier.border(1.5.dp, selectedRing, CircleShape)
                  } else {
                    Modifier
                  }
                )
            ) {
              VybeReactionOutlineIcon(
                reaction = reaction,
                size = 20.dp,
                tint = glyphTint,
                cutoutColor = activeChipBg,
                forceDarkSurface = !isLightTheme
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = reaction.label,
              fontFamily = InterFontFamily,
              fontSize = 10.sp,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              color = if (isSelected) labelActive else labelMuted,
              maxLines = 1
            )
          }
        }
      }
    }

    if (!showCaretTop) {
      SelectorCaret(
        fillColor = bgColor,
        borderColor = borderColor,
        pointingUp = false,
        modifier = Modifier.padding(start = caretOffsetX)
      )
    }
  }
}

@Composable
private fun SelectorCaret(
  fillColor: Color,
  borderColor: Color,
  pointingUp: Boolean,
  modifier: Modifier = Modifier
) {
  Canvas(
    modifier = modifier
      .width(14.dp)
      .height(7.dp)
  ) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
      if (pointingUp) {
        moveTo(0f, h)
        lineTo(w * 0.5f, 0f)
        lineTo(w, h)
      } else {
        moveTo(0f, 0f)
        lineTo(w * 0.5f, h)
        lineTo(w, 0f)
      }
      close()
    }
    drawPath(path = path, color = fillColor)
    drawLine(
      color = borderColor,
      start = if (pointingUp) androidx.compose.ui.geometry.Offset(0f, h) else androidx.compose.ui.geometry.Offset(0f, 0f),
      end = if (pointingUp) androidx.compose.ui.geometry.Offset(w * 0.5f, 0f) else androidx.compose.ui.geometry.Offset(w * 0.5f, h),
      strokeWidth = 1.8f
    )
    drawLine(
      color = borderColor,
      start = if (pointingUp) androidx.compose.ui.geometry.Offset(w * 0.5f, 0f) else androidx.compose.ui.geometry.Offset(w * 0.5f, h),
      end = if (pointingUp) androidx.compose.ui.geometry.Offset(w, h) else androidx.compose.ui.geometry.Offset(w, 0f),
      strokeWidth = 1.8f
    )
  }
}

@Composable
fun ReelReactionGestureButton(
  userReaction: VybeReaction?,
  onReact: (VybeReaction) -> Unit,
  onToggleDefault: () -> Unit,
  modifier: Modifier = Modifier
) {
  VybeReactionGestureButtonInternal(
    userReaction = userReaction,
    onReact = onReact,
    onToggleDefault = onToggleDefault,
    isSideBar = true,
    testTagPrefix = "reel",
    modifier = modifier
  )
}

@Composable
fun PostReactionGestureButton(
  userReaction: VybeReaction?,
  onReact: (VybeReaction) -> Unit,
  onToggleDefault: () -> Unit,
  modifier: Modifier = Modifier
) {
  VybeReactionGestureButtonInternal(
    userReaction = userReaction,
    onReact = onReact,
    onToggleDefault = onToggleDefault,
    isSideBar = false,
    testTagPrefix = "post",
    modifier = modifier
  )
}

@Composable
private fun VybeReactionGestureButtonInternal(
  userReaction: VybeReaction?,
  onReact: (VybeReaction) -> Unit,
  onToggleDefault: () -> Unit,
  isSideBar: Boolean,
  testTagPrefix: String,
  modifier: Modifier = Modifier
) {
  val haptic = LocalHapticFeedback.current
  val densityObj = LocalDensity.current
  val scope = rememberCoroutineScope()
  val reducedMotion = rememberVybeReducedMotion()
  val currentUserReaction by rememberUpdatedState(userReaction)
  val currentOnReact by rememberUpdatedState(onReact)
  val currentOnToggleDefault by rememberUpdatedState(onToggleDefault)

  var isBarVisible by remember { mutableStateOf(false) }
  var hoveredIndex by remember { mutableStateOf<Int?>(null) }
  val reactions = remember { VybeReaction.values() }
  val buttonSize = if (isSideBar) 48.dp else 44.dp
  val tapScale = remember { Animatable(1f) }

  val triggerTapAnimation: (Boolean) -> Unit = { becomingLiked ->
    scope.launch {
      if (reducedMotion) {
        tapScale.snapTo(1f)
      } else if (becomingLiked) {
        tapScale.snapTo(0.88f)
        tapScale.animateTo(1.22f, tween(140, easing = FastOutSlowInEasing))
        tapScale.animateTo(1f, tween(160, easing = FastOutSlowInEasing))
      } else {
        tapScale.animateTo(0.88f, tween(100))
        tapScale.animateTo(1f, tween(140))
      }
    }
  }

  Box(
    modifier = modifier.size(buttonSize),
    contentAlignment = Alignment.Center
  ) {
    if (isBarVisible) {
      val popupOffset = with(densityObj) {
        if (isSideBar) {
          IntOffset(x = (-300).dp.roundToPx(), y = (-14).dp.roundToPx())
        } else {
          IntOffset(x = (-8).dp.roundToPx(), y = (-84).dp.roundToPx())
        }
      }
      Popup(
        alignment = Alignment.TopStart,
        offset = popupOffset,
        onDismissRequest = { isBarVisible = false },
        properties = PopupProperties(
          focusable = false,
          clippingEnabled = false
        )
      ) {
        VybeReactionSelector(
          selectedReaction = currentUserReaction,
          hoveredIndex = hoveredIndex,
          isLightTheme = !isSideBar && !LocalVybePalette.current.isDark,
          showCaretTop = false,
          caretOffsetX = if (isSideBar) 240.dp else 22.dp,
          onSelectReaction = { rx ->
            currentOnReact(rx)
            isBarVisible = false
            hoveredIndex = null
          },
          onDismiss = { isBarVisible = false },
          testTag = "${testTagPrefix}_reaction_gesture_bar"
        )
      }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .clip(CircleShape)
        .background(if (isSideBar) Color.Black.copy(alpha = 0.45f) else Color.Transparent)
        .pointerInput(isSideBar) {
          awaitEachGesture {
            try {
              val down = awaitFirstDown(requireUnconsumed = false)
              hoveredIndex = null

              when (awaitScrollSafeTapOrLongPress(down.position, down.id)) {
                ReactionGestureOutcome.CANCELLED_BY_SCROLL -> {
                  isBarVisible = false
                  hoveredIndex = null
                }

                ReactionGestureOutcome.TAP -> {
                  val becomingLiked = currentUserReaction == null
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  currentOnToggleDefault()
                  triggerTapAnimation(becomingLiked)
                }

                ReactionGestureOutcome.LONG_PRESS -> {
                  isBarVisible = true
                  hoveredIndex = 0
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                  while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                      ?: event.changes.firstOrNull() ?: break
                    if (!change.pressed) {
                      val selectedIndex = hoveredIndex
                      if (selectedIndex != null && selectedIndex in reactions.indices) {
                        currentOnReact(reactions[selectedIndex])
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        triggerTapAnimation(currentUserReaction != reactions[selectedIndex])
                      }
                      isBarVisible = false
                      hoveredIndex = null
                      change.consume()
                      break
                    }

                    val currentX = change.position.x
                    val currentY = change.position.y

                    if (isSideBar) {
                      val barStartX = -300f * density
                      val barEndX = -8f * density
                      val barMinY = -64f * density
                      val barMaxY = 92f * density

                      if (currentY in barMinY..barMaxY) {
                        if (currentX in barStartX..barEndX) {
                          val progress = ((currentX - barStartX) / (barEndX - barStartX)).coerceIn(0f, 0.999f)
                          val newIndex = (progress * reactions.size).toInt().coerceIn(reactions.indices)
                          if (newIndex != hoveredIndex) {
                            hoveredIndex = newIndex
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                          }
                        } else if (currentX > barEndX && currentX <= 56f * density) {
                          if (hoveredIndex != 0) hoveredIndex = 0
                        } else {
                          hoveredIndex = null
                        }
                      } else {
                        hoveredIndex = null
                      }
                    } else {
                      val barStartX = -8f * density
                      val barEndX = 286f * density
                      val barMinY = -112f * density
                      val barMaxY = 58f * density

                      if (currentX in (barStartX - 18f * density)..(barEndX + 18f * density) && currentY in barMinY..barMaxY) {
                        val progress = ((currentX - barStartX) / (barEndX - barStartX)).coerceIn(0f, 0.999f)
                        val newIndex = (progress * reactions.size).toInt().coerceIn(reactions.indices)
                        if (newIndex != hoveredIndex) {
                          hoveredIndex = newIndex
                          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                      } else {
                        hoveredIndex = null
                      }
                    }
                    change.consume()
                  }
                }
              }
            } finally {
              isBarVisible = false
              hoveredIndex = null
            }
          }
        }
        .testTag("${testTagPrefix}_like_button"),
      contentAlignment = Alignment.Center
    ) {
      val displayReaction = userReaction ?: VybeReaction.VYBE
      val isReacted = userReaction != null
      val isLightBg = !isSideBar && MaterialTheme.colorScheme.background.luminance() > 0.5f
      val inactiveOutlineTint = if (isSideBar || !isLightBg) Color.White else Color(0xFF111827)

      Box(
        modifier = Modifier.scale(tapScale.value),
        contentAlignment = Alignment.Center
      ) {
        VybeReactionOutlineIcon(
          reaction = displayReaction,
          size = if (isSideBar) 24.dp else 22.dp,
          forceDarkSurface = isSideBar,
          tint = if (isReacted) reactionColor(displayReaction, isLightSurface = isLightBg) else inactiveOutlineTint
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelReactionBreakdownSheet(
  totalCount: Int,
  breakdown: Map<VybeReaction, Int>,
  userReaction: VybeReaction?,
  onReactionClick: (VybeReaction) -> Unit,
  onDismiss: () -> Unit
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = SocialDarkSurface,
    contentColor = SocialDarkTextPrimary,
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 12.dp)
        .navigationBarsPadding()
        .testTag("reel_reaction_breakdown_sheet")
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text(
            text = "Reel Reactions",
            fontFamily = PlusJakartaSansFontFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            color = SocialDarkTextPrimary
          )
          Text(
            text = "$totalCount total reactions",
            fontSize = 12.sp,
            color = SocialDarkTextSecondary
          )
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Default.Close, contentDescription = "Close", tint = SocialDarkTextPrimary)
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(VybeTokens.Radius.lg))
          .background(SocialDarkElevated)
          .border(1.dp, SocialDarkBorder, RoundedCornerShape(VybeTokens.Radius.lg))
          .padding(8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
      ) {
        VybeReaction.values().forEach { reaction ->
          val isSelected = userReaction == reaction
          val rColor = if (isSelected) VybeActiveVioletDark else Color.White
          Surface(
            color = if (isSelected) VybeActiveVioletDark.copy(alpha = 0.2f) else Color.Transparent,
            shape = RoundedCornerShape(12.dp),
            border = if (isSelected) BorderStroke(1.dp, VybeActiveVioletDark) else null,
            modifier = Modifier
              .clip(RoundedCornerShape(12.dp))
              .clickable { onReactionClick(reaction) }
              .testTag("sheet_reaction_pill_${reaction.name}")
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              VybeReactionOutlineIcon(
                reaction = reaction,
                size = 17.dp,
                tint = rColor,
                cutoutColor = SocialDarkElevated,
                forceDarkSurface = true
              )
              Spacer(modifier = Modifier.height(3.dp))
              Text(
                reaction.label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (isSelected) Color.White else SocialDarkTextSecondary
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      val maxCount = maxOf(1, VybeReaction.values().maxOfOrNull { breakdown[it] ?: 0 } ?: 1)

      VybeReaction.values().forEach { reaction ->
        val count = breakdown[reaction] ?: 0
        val fraction = (count.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f)
        val isUserReaction = userReaction == reaction

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable { onReactionClick(reaction) }
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              VybeReactionOutlineIcon(
                reaction = reaction,
                size = 17.dp,
                tint = Color.White,
                cutoutColor = SocialDarkSurface,
                forceDarkSurface = true
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = reaction.label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (isUserReaction) VybeActiveVioletDark else Color.White
              )
              if (isUserReaction) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                  color = VybeActiveVioletDark.copy(alpha = 0.22f),
                  shape = RoundedCornerShape(4.dp)
                ) {
                  Text(
                    "You",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                  )
                }
              }
            }

            Text(
              text = "$count",
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
              color = Color.White
            )
          }

          Spacer(modifier = Modifier.height(6.dp))

          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(6.dp)
              .clip(RoundedCornerShape(3.dp))
              .background(Color.White.copy(alpha = 0.1f))
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(reactionGradient(reaction))
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}
