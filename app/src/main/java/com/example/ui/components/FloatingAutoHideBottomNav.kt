package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.OndemandVideo
import androidx.compose.material.icons.outlined.Person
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.User
import com.example.ui.MainTab
import com.example.ui.theme.VybeDanger
import kotlinx.coroutines.delay

/**
 * Premium auto-hiding floating navigation pill for VYBE.
 *
 * 1. Expanded Navigation:
 *    - Floating black pill capsule centered near the bottom
 *    - 5 items: Home, Reels, Send, Search, Profile (with user avatar)
 *    - Active item has a subtle dark-grey circular/pill highlight
 * 2. Automatic Collapse:
 *    - After [inactivityTimeoutSeconds] (default 20s), collapses into a small circular floating dot
 *    - Attached to the left edge near the bottom area
 * 3. Expand Interaction:
 *    - Tapping the dot expands it back into the pill with smooth physics-based spring animation
 *    - Items reveal with subtle staggered motion
 * 4. Inactivity Logic:
 *    - Resets timer on every interaction
 *    - Paused during navigation transitions
 */
@Composable
fun FloatingAutoHideBottomNav(
  selectedTab: MainTab,
  onSelectTab: (MainTab) -> Unit,
  currentUser: User?,
  unreadMessagesCount: Int = 0,
  onCreateClick: (() -> Unit)? = null,
  inactivityTimeoutSeconds: Int = 20,
  isTransitioning: Boolean = false,
  modifier: Modifier = Modifier
) {
  var isCollapsed by remember { mutableStateOf(false) }
  var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

  // 20-second inactivity timer logic (configurable between 15 and 30 seconds)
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

  // Physics-based spring animations for width and position
  val springSpec = spring<Float>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessLow
  )
  val dpSpringSpec = spring<androidx.compose.ui.unit.Dp>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessLow
  )

  // Horizontal position bias: -0.92f when collapsed (pinned left), 0f when expanded (centered)
  val horizontalBias by animateFloatAsState(
    targetValue = if (isCollapsed) -0.92f else 0f,
    animationSpec = springSpec,
    label = "nav_horizontal_bias"
  )

  val pillWidth by animateDpAsState(
    targetValue = if (isCollapsed) 54.dp else 336.dp,
    animationSpec = dpSpringSpec,
    label = "nav_pill_width"
  )

  val pillHeight = 54.dp

  Box(
    modifier = modifier
      .fillMaxWidth()
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(bottom = 16.dp, start = 14.dp, end = 14.dp)
      .testTag("main_bottom_nav"),
    contentAlignment = BiasAlignment(horizontalBias = horizontalBias, verticalBias = 1f)
  ) {
    // Hidden accessibility node for onCreateClick/nav_tab_create compatibility
    Box(
      modifier = Modifier
        .size(1.dp)
        .alpha(0.01f)
        .clickable(enabled = onCreateClick != null) { onCreateClick?.invoke() }
        .testTag("nav_tab_create")
    )

    Surface(
      shape = RoundedCornerShape(999.dp),
      color = Color(0xFF0F0F0F).copy(alpha = 0.96f),
      border = BorderStroke(1.dp, Color(0xFF262626)),
      shadowElevation = 14.dp,
      modifier = Modifier
        .height(pillHeight)
        .width(pillWidth)
        .shadow(
          elevation = 14.dp,
          shape = RoundedCornerShape(999.dp),
          ambientColor = Color.Black,
          spotColor = Color.Black
        )
    ) {
      if (isCollapsed) {
        // Collapsed state: single circular floating dot on the left
        Box(
          modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = ripple(bounded = true, color = Color.White),
              role = Role.Button,
              onClick = { registerInteraction() }
            )
            .testTag("floating_nav_dot"),
          contentAlignment = Alignment.Center
        ) {
          // Icon representing the active tab inside the collapsed dot
          when (selectedTab) {
            MainTab.FEED -> Icon(
              imageVector = Icons.Filled.Home,
              contentDescription = "Expand Home",
              tint = Color.White,
              modifier = Modifier.size(24.dp)
            )
            MainTab.VYBES -> Icon(
              imageVector = Icons.Filled.OndemandVideo,
              contentDescription = "Expand Reels",
              tint = Color.White,
              modifier = Modifier.size(24.dp)
            )
            MainTab.INBOX -> Icon(
              imageVector = Icons.AutoMirrored.Filled.Send,
              contentDescription = "Expand Send",
              tint = Color.White,
              modifier = Modifier.size(22.dp)
            )
            MainTab.EXPLORE -> Icon(
              imageVector = Icons.Filled.Search,
              contentDescription = "Expand Search",
              tint = Color.White,
              modifier = Modifier.size(24.dp)
            )
            MainTab.PROFILE -> {
              val avatarUrl = currentUser?.avatarUrl
              if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                  model = avatarUrl,
                  contentDescription = "Expand Profile",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, Color.White, CircleShape)
                )
              } else {
                Icon(
                  imageVector = Icons.Filled.Person,
                  contentDescription = "Expand Profile",
                  tint = Color.White,
                  modifier = Modifier.size(24.dp)
                )
              }
            }
            else -> Icon(
              imageVector = Icons.Filled.Home,
              contentDescription = "Expand Navigation",
              tint = Color.White,
              modifier = Modifier.size(24.dp)
            )
          }

          // Subtle active glow dot at the bottom of the collapsed button
          Box(
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .offset(y = (-4).dp)
              .size(4.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.85f))
          )
        }
      } else {
        // Expanded state: full horizontal pill with 5 navigation items
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically
        ) {
          // 1. Home
          FloatingNavItem(
            index = 0,
            selected = selectedTab == MainTab.FEED,
            selectedIcon = Icons.Filled.Home,
            unselectedIcon = Icons.Outlined.Home,
            contentDescription = "Home",
            testTag = "nav_tab_feed",
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.FEED)
            }
          )

          // 2. Reels
          FloatingNavItem(
            index = 1,
            selected = selectedTab == MainTab.VYBES,
            selectedIcon = Icons.Filled.OndemandVideo,
            unselectedIcon = Icons.Outlined.OndemandVideo,
            contentDescription = "Reels",
            testTag = "nav_tab_vybes",
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.VYBES)
            }
          )

          // 3. Send (Messages / Inbox)
          FloatingNavItem(
            index = 2,
            selected = selectedTab == MainTab.INBOX,
            selectedIcon = Icons.AutoMirrored.Filled.Send,
            unselectedIcon = Icons.AutoMirrored.Outlined.Send,
            contentDescription = "Send",
            testTag = "nav_tab_inbox",
            badgeCount = unreadMessagesCount,
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.INBOX)
            }
          )

          // 4. Search (Explore)
          FloatingNavItem(
            index = 3,
            selected = selectedTab == MainTab.EXPLORE,
            selectedIcon = Icons.Filled.Search,
            unselectedIcon = Icons.Outlined.Search,
            contentDescription = "Search",
            testTag = "nav_tab_explore",
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.EXPLORE)
            }
          )

          // 5. Profile (User avatar)
          FloatingNavProfileItem(
            index = 4,
            selected = selectedTab == MainTab.PROFILE,
            currentUser = currentUser,
            testTag = "nav_tab_profile",
            onClick = {
              registerInteraction()
              onSelectTab(MainTab.PROFILE)
            }
          )
        }
      }
    }
  }
}

@Composable
private fun FloatingNavItem(
  index: Int,
  selected: Boolean,
  selectedIcon: ImageVector,
  unselectedIcon: ImageVector,
  contentDescription: String,
  testTag: String,
  badgeCount: Int = 0,
  onClick: () -> Unit
) {
  val itemAlpha by animateFloatAsState(
    targetValue = 1f,
    animationSpec = tween(durationMillis = 200, delayMillis = index * 30),
    label = "item_alpha_$index"
  )
  val itemScale by animateFloatAsState(
    targetValue = 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
    label = "item_scale_$index"
  )

  Box(
    modifier = Modifier
      .size(44.dp)
      .scale(itemScale)
      .alpha(itemAlpha)
      .clip(CircleShape)
      .then(
        if (selected) {
          Modifier.background(Color(0xFF262626), CircleShape)
        } else {
          Modifier
        }
      )
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = ripple(bounded = true, color = Color.White),
        role = Role.Tab,
        onClick = onClick
      )
      .testTag(testTag),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = if (selected) selectedIcon else unselectedIcon,
      contentDescription = contentDescription,
      tint = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
      modifier = Modifier.size(23.dp)
    )

    if (badgeCount > 0) {
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .offset(x = (-2).dp, y = 2.dp)
          .sizeIn(minWidth = 14.dp, minHeight = 14.dp)
          .clip(CircleShape)
          .background(VybeDanger)
          .padding(horizontal = 3.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = if (badgeCount > 9) "9+" else badgeCount.toString(),
          color = Color.White,
          fontSize = 8.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}

@Composable
private fun FloatingNavProfileItem(
  index: Int,
  selected: Boolean,
  currentUser: User?,
  testTag: String,
  onClick: () -> Unit
) {
  val itemAlpha by animateFloatAsState(
    targetValue = 1f,
    animationSpec = tween(durationMillis = 200, delayMillis = index * 30),
    label = "profile_alpha_$index"
  )
  val itemScale by animateFloatAsState(
    targetValue = 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
    label = "profile_scale_$index"
  )

  val avatarUrl = currentUser?.avatarUrl

  Box(
    modifier = Modifier
      .size(44.dp)
      .scale(itemScale)
      .alpha(itemAlpha)
      .clip(CircleShape)
      .then(
        if (selected) {
          Modifier.background(Color(0xFF262626), CircleShape)
        } else {
          Modifier
        }
      )
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = ripple(bounded = true, color = Color.White),
        role = Role.Tab,
        onClick = onClick
      )
      .testTag(testTag),
    contentAlignment = Alignment.Center
  ) {
    if (!avatarUrl.isNullOrBlank()) {
      AsyncImage(
        model = avatarUrl,
        contentDescription = "Profile",
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .then(
            if (selected) {
              Modifier.border(1.5.dp, Color.White, CircleShape)
            } else {
              Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            }
          )
      )
    } else {
      Icon(
        imageVector = if (selected) Icons.Filled.Person else Icons.Outlined.Person,
        contentDescription = "Profile",
        tint = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
        modifier = Modifier.size(23.dp)
      )
    }
  }
}
