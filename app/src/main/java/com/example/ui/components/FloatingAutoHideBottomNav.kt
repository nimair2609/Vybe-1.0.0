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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.OndemandVideo
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.User
import com.example.ui.MainTab
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalVybePalette
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlinx.coroutines.delay

/**
 * Floating auto-hiding bottom navigation bar for VYBE:
 * - Adapts seamlessly to both Light and Dark VYBE design tokens
 * - Active destination rises into a crisp circular elevated orb above the pill bar with label centered below
 * - Inactive destinations remain cleanly aligned inline with subtle icon + compact label
 * - All 5 destinations satisfy >= 48dp touch targets and preserve inactivity auto-collapse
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
  val dpSpringSpec = spring<androidx.compose.ui.unit.Dp>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow
  )

  val horizontalBias by animateFloatAsState(
    targetValue = if (isCollapsed) -0.92f else 0f,
    animationSpec = springSpec,
    label = "nav_horizontal_bias"
  )

  val barHeight = 60.dp

  Box(
    modifier = modifier
      .fillMaxWidth()
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(bottom = 14.dp, start = 14.dp, end = 14.dp)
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
        color = palette.card.copy(alpha = 0.98f),
        border = BorderStroke(1.dp, palette.border),
        shadowElevation = 12.dp,
        modifier = Modifier
          .size(dotSize)
          .shadow(
            elevation = 12.dp,
            shape = CircleShape,
            ambientColor = Color.Black.copy(alpha = 0.35f),
            spotColor = Color.Black.copy(alpha = 0.35f)
          )
      ) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = ripple(bounded = true, color = palette.accent),
              role = Role.Button,
              onClick = { registerInteraction() }
            )
            .testTag("floating_nav_dot"),
          contentAlignment = Alignment.Center
        ) {
          val activeIcon = when (selectedTab) {
            MainTab.FEED -> Icons.Filled.Home
            MainTab.EXPLORE -> Icons.Filled.Search
            MainTab.CREATE -> Icons.Filled.Add
            MainTab.VYBES -> Icons.Filled.OndemandVideo
            MainTab.INBOX -> Icons.Filled.ChatBubble
            else -> Icons.Filled.Home
          }
          Icon(
            imageVector = activeIcon,
            contentDescription = "Expand Navigation",
            tint = palette.textPrimary,
            modifier = Modifier.size(23.dp)
          )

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
              .size(4.dp)
              .clip(CircleShape)
              .background(palette.accent)
          )
        }
      }
    } else {
      // Expanded floating pill with smooth sliding concave notch cradle matching user mockup reference
      val activeIndex = when (selectedTab) {
        MainTab.FEED -> 0
        MainTab.EXPLORE -> 1
        MainTab.CREATE -> 2
        MainTab.VYBES -> 3
        MainTab.INBOX -> 4
        else -> 0
      }
      val targetFraction = 0.1f + activeIndex * 0.2f
      val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = springSpec,
        label = "nav_notch_fraction"
      )

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(74.dp),
        contentAlignment = Alignment.BottomCenter
      ) {
        Surface(
          shape = remember(animatedFraction) { ConcaveNotchedShape(animatedFraction) },
          color = palette.card.copy(alpha = 0.98f),
          border = BorderStroke(1.dp, palette.border),
          shadowElevation = 12.dp,
          modifier = Modifier
            .fillMaxWidth()
            .height(barHeight)
            .shadow(
              elevation = 12.dp,
              shape = RoundedCornerShape(28.dp),
              ambientColor = Color.Black.copy(alpha = if (palette.isDark) 0.7f else 0.16f),
              spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.7f else 0.16f)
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
          FloatingNavItem(
            label = "Home",
            selected = selectedTab == MainTab.FEED,
            selectedIcon = Icons.Filled.Home,
            unselectedIcon = Icons.Outlined.Home,
            contentDescription = "Home",
            testTag = "nav_tab_feed",
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.FEED)
            },
            modifier = Modifier.weight(1f)
          )

          FloatingNavItem(
            label = "Explore",
            selected = selectedTab == MainTab.EXPLORE,
            selectedIcon = Icons.Filled.Search,
            unselectedIcon = Icons.Outlined.Search,
            contentDescription = "Explore",
            testTag = "nav_tab_explore",
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.EXPLORE)
            },
            modifier = Modifier.weight(1f)
          )

          FloatingNavItem(
            label = "Create",
            selected = selectedTab == MainTab.CREATE,
            selectedIcon = Icons.Filled.Add,
            unselectedIcon = Icons.Outlined.Add,
            contentDescription = "Create Post",
            testTag = "nav_tab_create",
            onClick = {
              registerInteraction()
              if (onCreateClick != null) onCreateClick() else onSelectTab(MainTab.CREATE)
            },
            modifier = Modifier.weight(1f)
          )

          FloatingNavItem(
            label = "Vybes",
            selected = selectedTab == MainTab.VYBES,
            selectedIcon = Icons.Filled.OndemandVideo,
            unselectedIcon = Icons.Outlined.OndemandVideo,
            contentDescription = "Vybes",
            testTag = "nav_tab_vybes",
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.VYBES)
            },
            modifier = Modifier.weight(1f)
          )

          FloatingNavItem(
            label = "Inbox",
            selected = selectedTab == MainTab.INBOX,
            selectedIcon = Icons.Filled.ChatBubble,
            unselectedIcon = Icons.Outlined.ChatBubbleOutline,
            contentDescription = "Inbox",
            testTag = "nav_tab_inbox",
            badgeCount = unreadMessagesCount,
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.INBOX)
            },
            modifier = Modifier.weight(1f)
          )
        }
      }
    }
  }
}

@Composable
private fun FloatingNavItem(
  label: String,
  selected: Boolean,
  selectedIcon: ImageVector,
  unselectedIcon: ImageVector,
  contentDescription: String,
  testTag: String,
  badgeCount: Int = 0,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  val orbLift by animateDpAsState(
    targetValue = if (selected) (-16).dp else 0.dp,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioNoBouncy,
      stiffness = Spring.StiffnessMedium
    ),
    label = "nav_orb_lift_$testTag"
  )
  val labelColor by animateColorAsState(
    targetValue = if (selected) palette.textPrimary else palette.textMuted,
    animationSpec = tween(180),
    label = "nav_label_color_$testTag"
  )

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Bottom,
    modifier = modifier
      .defaultMinSize(minWidth = 48.dp, minHeight = 58.dp)
      .fillMaxHeight()
      .clip(RoundedCornerShape(16.dp))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = ripple(bounded = false, color = palette.accent),
        role = Role.Tab,
        onClick = onClick
      )
      .padding(bottom = 8.dp)
      .testTag(testTag)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.offset(y = orbLift)
    ) {
      if (selected) {
        // Elevated circular cutout halo matching card/border + active accent orb
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(palette.card)
            .border(1.dp, palette.border, CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(palette.accent)
        ) {
          Icon(
            imageVector = selectedIcon,
            contentDescription = contentDescription,
            tint = palette.onAccent,
            modifier = Modifier.size(20.dp)
          )
        }
      } else {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.size(28.dp)
        ) {
          Icon(
            imageVector = unselectedIcon,
            contentDescription = contentDescription,
            tint = palette.textSecondary,
            modifier = Modifier.size(21.dp)
          )
        }
      }

      if (badgeCount > 0) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = if (selected) 2.dp else 4.dp, y = if (selected) (-1).dp else (-2).dp)
            .sizeIn(minWidth = 16.dp, minHeight = 16.dp)
            .clip(CircleShape)
            .background(palette.danger)
            .padding(horizontal = 4.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
            color = Color.White,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 9.sp
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(if (selected) 0.dp else 2.dp))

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
  }
}

class ConcaveNotchedShape(
  private val notchCenterFraction: Float,
  private val cornerRadiusDp: androidx.compose.ui.unit.Dp = 28.dp,
  private val notchRadiusDp: androidx.compose.ui.unit.Dp = 26.dp
) : androidx.compose.ui.graphics.Shape {
  override fun createOutline(
    size: androidx.compose.ui.geometry.Size,
    layoutDirection: androidx.compose.ui.unit.LayoutDirection,
    density: androidx.compose.ui.unit.Density
  ): androidx.compose.ui.graphics.Outline {
    val cornerPx = with(density) { cornerRadiusDp.toPx() }
    val notchPx = with(density) { notchRadiusDp.toPx() }
    val centerX = size.width * notchCenterFraction

    val path = androidx.compose.ui.graphics.Path().apply {
      moveTo(0f, cornerPx)
      quadraticBezierTo(0f, 0f, cornerPx, 0f)

      val notchLeft = (centerX - notchPx * 1.25f).coerceAtLeast(cornerPx)
      val notchRight = (centerX + notchPx * 1.25f).coerceAtMost(size.width - cornerPx)

      lineTo(notchLeft, 0f)
      cubicTo(
        centerX - notchPx * 0.55f, 0f,
        centerX - notchPx * 0.45f, notchPx * 0.92f,
        centerX, notchPx * 0.92f
      )
      cubicTo(
        centerX + notchPx * 0.45f, notchPx * 0.92f,
        centerX + notchPx * 0.55f, 0f,
        notchRight, 0f
      )

      lineTo(size.width - cornerPx, 0f)
      quadraticBezierTo(size.width, 0f, size.width, cornerPx)
      lineTo(size.width, size.height - cornerPx)
      quadraticBezierTo(size.width, size.height, size.width - cornerPx, size.height)
      lineTo(cornerPx, size.height)
      quadraticBezierTo(0f, size.height, 0f, size.height - cornerPx)
      close()
    }
    return androidx.compose.ui.graphics.Outline.Generic(path)
  }
}
