package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.User
import com.example.ui.MainTab
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalVybePalette
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.VybeActiveVioletDeep
import com.example.ui.theme.VybeBrandCyan
import com.example.ui.theme.VybeBrandMagenta
import kotlinx.coroutines.delay

/**
 * VYBE Signature Floating Bottom Navigation Bar:
 * - Exact 5 destinations in canonical order: Feed | Explore | Share (V medallion) | Inbox | Reels
 * - No Profile tab in bottom navigation
 * - Dual-theme native support (Light & Dark Mode) matching the minimalist pill + elevated center V medallion
 * - Subtle vertical dividers between destinations, violet-blue active indicator bar, >= 48dp touch targets
 * - Preserves 20s inactivity auto-collapse dot & WindowInsets.navigationBars edge-to-edge spacing
 */
@Composable
fun FloatingAutoHideBottomNav(
  selectedTab: MainTab,
  onSelectTab: (MainTab) -> Unit,
  currentUser: User? = null,
  unreadMessagesCount: Int = 0,
  onCreateClick: (() -> Unit)? = null,
  inactivityTimeoutSeconds: Int = 20,
  isTransitioning: Boolean = false,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  var isCollapsed by remember { mutableStateOf(false) }
  var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

  LaunchedEffect(isCollapsed, lastInteractionMs, isTransitioning, inactivityTimeoutSeconds) {
    if (!isCollapsed && !isTransitioning) {
      val timeoutMs = inactivityTimeoutSeconds.coerceIn(15, 30) * 1000L
      delay(timeoutMs)
      isCollapsed = true
    }
  }

  val registerInteraction = {
    lastInteractionMs = System.currentTimeMillis()
    if (isCollapsed) {
      isCollapsed = false
    }
  }

  val springSpec = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow
  )
  val dpSpringSpec = spring<Dp>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow
  )

  val horizontalBias by animateFloatAsState(
    targetValue = if (isCollapsed) -0.92f else 0f,
    animationSpec = springSpec,
    label = "nav_horizontal_bias"
  )

  val barHeight = 64.dp

  Box(
    modifier = modifier
      .fillMaxWidth()
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(bottom = 12.dp, start = 14.dp, end = 14.dp)
      .testTag("main_bottom_nav"),
    contentAlignment = BiasAlignment(horizontalBias = horizontalBias, verticalBias = 1f)
  ) {
    if (isCollapsed) {
      val dotSize by animateDpAsState(
        targetValue = 54.dp,
        animationSpec = dpSpringSpec,
        label = "nav_dot_size"
      )
      Surface(
        shape = CircleShape,
        color = palette.navBg.copy(alpha = 0.98f),
        border = BorderStroke(1.dp, palette.navBorder),
        shadowElevation = 14.dp,
        modifier = Modifier
          .size(dotSize)
          .shadow(
            elevation = 14.dp,
            shape = CircleShape,
            ambientColor = if (palette.isDark) Color.Black.copy(alpha = 0.65f) else Color(0xFF1E1B4B).copy(alpha = 0.14f),
            spotColor = if (palette.isDark) Color.Black.copy(alpha = 0.65f) else Color(0xFF1E1B4B).copy(alpha = 0.14f)
          )
      ) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = ripple(bounded = true, color = palette.activeAccent),
              role = Role.Button,
              onClick = { registerInteraction() }
            )
            .semantics { contentDescription = "Expand navigation" }
            .testTag("floating_nav_dot"),
          contentAlignment = Alignment.Center
        ) {
          when (selectedTab) {
            MainTab.EXPLORE -> VybeNavExploreIcon(selected = true, tint = palette.activeAccent, size = 22.dp, contentDescriptionText = null)
            MainTab.INBOX -> VybeNavInboxIcon(selected = true, tint = palette.activeAccent, size = 22.dp, contentDescriptionText = null)
            MainTab.VYBES -> VybeNavReelsIcon(selected = true, tint = palette.activeAccent, size = 22.dp, contentDescriptionText = null)
            MainTab.CREATE -> VybeOriginalVMark(size = 24.dp, contentDescriptionText = null)
            else -> VybeNavFeedIcon(selected = true, tint = palette.activeAccent, size = 22.dp, contentDescriptionText = null)
          }

          if (unreadMessagesCount > 0) {
            Box(
              modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-8).dp, y = 8.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(palette.danger)
            )
          }

          Box(
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .offset(y = (-5).dp)
              .width(14.dp)
              .height(2.5.dp)
              .clip(CircleShape)
              .background(palette.activeAccent)
          )
        }
      }
    } else {
      val pillShape = remember { CenterCrestPillShape() }

      Box(
        modifier = Modifier
          .widthIn(max = 520.dp)
          .fillMaxWidth()
          .height(74.dp),
        contentAlignment = Alignment.BottomCenter
      ) {
        // Floating pill background with gentle top crest cradling the central Share medallion
        Surface(
          shape = pillShape,
          color = palette.navBg.copy(alpha = 0.98f),
          border = BorderStroke(1.dp, palette.navBorder),
          shadowElevation = if (palette.isDark) 18.dp else 12.dp,
          modifier = Modifier
            .fillMaxWidth()
            .height(barHeight)
            .shadow(
              elevation = if (palette.isDark) 18.dp else 12.dp,
              shape = RoundedCornerShape(32.dp),
              ambientColor = if (palette.isDark) Color.Black.copy(alpha = 0.72f) else Color(0xFF1E1B4B).copy(alpha = 0.12f),
              spotColor = if (palette.isDark) Color.Black.copy(alpha = 0.72f) else Color(0xFF1E1B4B).copy(alpha = 0.12f)
            )
        ) {}

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .padding(horizontal = 8.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.Bottom
        ) {
          // 1. Feed
          SignatureNavTabItem(
            label = "Feed",
            selected = selectedTab == MainTab.FEED,
            testTag = "nav_tab_feed",
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.FEED)
            },
            modifier = Modifier.weight(1f)
          ) { isSelected, tint ->
            VybeNavFeedIcon(
              selected = isSelected,
              tint = tint,
              size = 21.dp,
              contentDescriptionText = "Feed"
            )
          }

          NavVerticalDivider(color = palette.navDivider)

          // 2. Explore
          SignatureNavTabItem(
            label = "Explore",
            selected = selectedTab == MainTab.EXPLORE,
            testTag = "nav_tab_explore",
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.EXPLORE)
            },
            modifier = Modifier.weight(1f)
          ) { isSelected, tint ->
            VybeNavExploreIcon(
              selected = isSelected,
              tint = tint,
              size = 21.dp,
              contentDescriptionText = "Explore"
            )
          }

          NavVerticalDivider(color = palette.navDivider)

          // 3. Share (Central elevated dark medallion with original VYBE gradient V logo)
          Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
              .weight(1.06f)
              .fillMaxHeight()
          ) {
            ShareCenterMedallion(
              selected = selectedTab == MainTab.CREATE,
              onClick = {
                registerInteraction()
                if (onCreateClick != null) onCreateClick() else onSelectTab(MainTab.CREATE)
              },
              modifier = Modifier.padding(top = 4.dp)
            )
          }

          NavVerticalDivider(color = palette.navDivider)

          // 4. Inbox (with red unread dot)
          SignatureNavTabItem(
            label = "Inbox",
            selected = selectedTab == MainTab.INBOX,
            badgeCount = unreadMessagesCount,
            testTag = "nav_tab_inbox",
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.INBOX)
            },
            modifier = Modifier.weight(1f)
          ) { isSelected, tint ->
            VybeNavInboxIcon(
              selected = isSelected,
              tint = tint,
              size = 21.dp,
              contentDescriptionText = "Inbox"
            )
          }

          NavVerticalDivider(color = palette.navDivider)

          // 5. Reels
          SignatureNavTabItem(
            label = "Reels",
            selected = selectedTab == MainTab.VYBES,
            testTag = "nav_tab_vybes",
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.VYBES)
            },
            modifier = Modifier.weight(1f)
          ) { isSelected, tint ->
            VybeNavReelsIcon(
              selected = isSelected,
              tint = tint,
              size = 21.dp,
              contentDescriptionText = "Reels"
            )
          }
        }
      }
    }
  }
}

@Composable
private fun NavVerticalDivider(color: Color) {
  Box(
    modifier = Modifier
      .padding(bottom = 17.dp)
      .width(1.dp)
      .height(28.dp)
      .background(color.copy(alpha = 0.8f))
  )
}

@Composable
private fun ShareCenterMedallion(
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  val haloBrush = Brush.linearGradient(
    colors = listOf(
      VybeBrandCyan.copy(alpha = if (palette.isDark) 0.55f else 0.42f),
      palette.activeAccent.copy(alpha = if (palette.isDark) 0.85f else 0.65f),
      VybeBrandMagenta.copy(alpha = if (palette.isDark) 0.55f else 0.42f)
    )
  )

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .defaultMinSize(minWidth = 54.dp, minHeight = 54.dp)
      .size(54.dp)
      .shadow(
        elevation = if (palette.isDark) 16.dp else 10.dp,
        shape = CircleShape,
        ambientColor = palette.activeAccent.copy(alpha = 0.55f),
        spotColor = palette.activeAccent.copy(alpha = 0.55f)
      )
      .clip(CircleShape)
      .background(
        color = if (palette.isDark) Color(0xFF1F2138) else Color(0xFFFFFFFF)
      )
      .border(
        width = if (selected) 2.dp else 1.5.dp,
        brush = haloBrush,
        shape = CircleShape
      )
      .padding(2.5.dp)
      .clip(CircleShape)
      .background(palette.shareMedallionBg)
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = ripple(bounded = true, color = palette.activeAccent),
        role = Role.Button,
        onClick = onClick
      )
      .semantics { contentDescription = "Share" }
      .testTag("nav_tab_create")
  ) {
    VybeOriginalVMark(
      size = 26.dp,
      contentDescriptionText = null
    )
  }
}

@Composable
private fun SignatureNavTabItem(
  label: String,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
  badgeCount: Int = 0,
  modifier: Modifier = Modifier,
  iconContent: @Composable (isSelected: Boolean, tint: Color) -> Unit
) {
  val palette = LocalVybePalette.current
  val iconTint by animateColorAsState(
    targetValue = if (selected) palette.activeAccent else palette.textPrimary.copy(alpha = 0.84f),
    animationSpec = tween(180),
    label = "nav_icon_tint_$testTag"
  )
  val labelColor by animateColorAsState(
    targetValue = when {
      selected && palette.isDark -> Color.White
      selected && !palette.isDark -> palette.activeAccent
      else -> palette.textSecondary
    },
    animationSpec = tween(180),
    label = "nav_label_color_$testTag"
  )
  val indicatorWidth by animateDpAsState(
    targetValue = if (selected) 26.dp else 0.dp,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioNoBouncy,
      stiffness = Spring.StiffnessMedium
    ),
    label = "nav_indicator_w_$testTag"
  )

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Bottom,
    modifier = modifier
      .defaultMinSize(minWidth = 48.dp, minHeight = 56.dp)
      .fillMaxHeight()
      .clip(RoundedCornerShape(18.dp))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = ripple(bounded = false, color = palette.activeAccent),
        role = Role.Tab,
        onClick = onClick
      )
      .padding(top = 12.dp, bottom = 5.dp)
      .testTag(testTag)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.size(26.dp)
    ) {
      iconContent(selected, iconTint)

      if (badgeCount > 0) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = 3.dp, y = (-2).dp)
            .size(8.dp)
            .clip(CircleShape)
            .background(Color(0xFFEF4444))
            .border(1.2.dp, palette.navBg, CircleShape)
        )
      }
    }

    Spacer(modifier = Modifier.height(3.dp))

    Text(
      text = label,
      fontFamily = if (selected) PlusJakartaSansFontFamily else InterFontFamily,
      fontSize = 10.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color = labelColor,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis
    )

    Spacer(modifier = Modifier.height(3.dp))

    // Signature horizontal violet-blue bottom active indicator pill
    Box(
      modifier = Modifier
        .width(indicatorWidth)
        .height(3.dp)
        .clip(RoundedCornerShape(999.dp))
        .background(
          Brush.horizontalGradient(
            listOf(VybeActiveVioletDeep, palette.activeAccent)
          )
        )
    )
  }
}

/**
 * Rounded floating pill outline with a subtle, symmetrical top center crest
 * cradling the central Share medallion cleanly without sharp seams.
 */
class CenterCrestPillShape(
  private val cornerRadiusDp: Dp = 32.dp,
  private val crestHeightDp: Dp = 8.dp,
  private val crestHalfWidthDp: Dp = 38.dp
) : Shape {
  override fun createOutline(
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density
  ): Outline {
    val r = with(density) { cornerRadiusDp.toPx() }.coerceAtMost(size.height * 0.5f)
    val crestH = with(density) { crestHeightDp.toPx() }
    val crestHalfW = with(density) { crestHalfWidthDp.toPx() }
    val cx = size.width * 0.5f
    val topY = crestH
    val startX = (cx - crestHalfW).coerceAtLeast(r)
    val endX = (cx + crestHalfW).coerceAtMost(size.width - r)

    val path = Path().apply {
      moveTo(0f, topY + r)
      quadraticBezierTo(0f, topY, r, topY)
      lineTo(startX, topY)
      cubicTo(
        cx - crestHalfW * 0.45f, topY,
        cx - crestHalfW * 0.35f, 0f,
        cx, 0f
      )
      cubicTo(
        cx + crestHalfW * 0.35f, 0f,
        cx + crestHalfW * 0.45f, topY,
        endX, topY
      )
      lineTo(size.width - r, topY)
      quadraticBezierTo(size.width, topY, size.width, topY + r)
      lineTo(size.width, size.height - r)
      quadraticBezierTo(size.width, size.height, size.width - r, size.height)
      lineTo(r, size.height)
      quadraticBezierTo(0f, size.height, 0f, size.height - r)
      close()
    }
    return Outline.Generic(path)
  }
}
