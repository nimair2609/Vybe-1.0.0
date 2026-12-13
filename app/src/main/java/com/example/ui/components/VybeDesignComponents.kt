package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

/**
 * Custom architectural VYBE wordmark matching the official emblem typography:
 * Wide-tracked geometric V, Y, B followed by the signature 3-bar horizontal E.
 */
@Composable
fun VybeStylizedWordmark(
  modifier: Modifier = Modifier,
  height: Dp = 20.dp,
  color: Color = LocalVybePalette.current.textPrimary,
  letterSpacingRatio: Float = 0.54f
) {
  val gap = 100f * letterSpacingRatio
  val wV = 98f
  val wY = 98f
  val wB = 92f
  val wE = 88f
  val totalUnitsWidth = wV + gap + wY + gap + wB + gap + wE
  val aspectRatio = totalUnitsWidth / 100f
  val targetWidth = height * aspectRatio

  Canvas(
    modifier = modifier
      .size(width = targetWidth, height = height)
      .semantics(mergeDescendants = true) {
        contentDescription = "VYBE"
        text = AnnotatedString("VYBE")
      }
  ) {
    val unitScale = size.height / 100f
    scale(scaleX = unitScale, scaleY = unitScale, pivot = Offset.Zero) {
      // 1. Letter V
      val pathV = Path().apply {
        moveTo(0f, 0f)
        lineTo(15.5f, 0f)
        lineTo(49f, 77f)
        lineTo(82.5f, 0f)
        lineTo(98f, 0f)
        lineTo(56f, 100f)
        lineTo(42f, 100f)
        close()
      }
      drawPath(path = pathV, color = color)

      // 2. Letter Y
      val offsetY = wV + gap
      translate(left = offsetY) {
        val pathY = Path().apply {
          moveTo(0f, 0f)
          lineTo(17f, 0f)
          lineTo(49f, 41.5f)
          lineTo(81f, 0f)
          lineTo(98f, 0f)
          lineTo(56f, 54f)
          lineTo(56f, 100f)
          lineTo(42f, 100f)
          lineTo(42f, 54f)
          close()
        }
        drawPath(path = pathY, color = color)
      }

      // 3. Letter B (EvenOdd outer contour + 2 crisp inner cutouts)
      val offsetB = offsetY + wY + gap
      translate(left = offsetB) {
        val pathB = Path().apply {
          fillType = PathFillType.EvenOdd
          // Outer silhouette
          moveTo(0f, 0f)
          lineTo(60f, 0f)
          cubicTo(81f, 0f, 89f, 10.5f, 89f, 24.5f)
          cubicTo(89f, 37.5f, 81f, 46.5f, 67f, 48.5f)
          lineTo(69f, 49.5f)
          cubicTo(84f, 52f, 92f, 61.5f, 92f, 75f)
          cubicTo(92f, 90f, 82f, 100f, 60f, 100f)
          lineTo(0f, 100f)
          close()

          // Upper inner cutout
          moveTo(14f, 13.5f)
          lineTo(58f, 13.5f)
          cubicTo(70f, 13.5f, 74.5f, 18.5f, 74.5f, 28f)
          cubicTo(74.5f, 37.5f, 70f, 43f, 58f, 43f)
          lineTo(14f, 43f)
          close()

          // Lower inner cutout
          moveTo(14f, 56.5f)
          lineTo(60f, 56.5f)
          cubicTo(73.5f, 56.5f, 77.5f, 62.5f, 77.5f, 71.5f)
          cubicTo(77.5f, 80.5f, 73.5f, 86.5f, 60f, 86.5f)
          lineTo(14f, 86.5f)
          close()
        }
        drawPath(path = pathB, color = color)
      }

      // 4. Signature Stylized E (3 parallel horizontal bars, no vertical stem)
      val offsetE = offsetB + wB + gap
      translate(left = offsetE) {
        val barCorner = CornerRadius(2f, 2f)
        val barHeight = 13.5f
        drawRoundRect(
          color = color,
          topLeft = Offset(0f, 0f),
          size = Size(wE, barHeight),
          cornerRadius = barCorner
        )
        drawRoundRect(
          color = color,
          topLeft = Offset(0f, 43.25f),
          size = Size(wE, barHeight),
          cornerRadius = barCorner
        )
        drawRoundRect(
          color = color,
          topLeft = Offset(0f, 100f - barHeight),
          size = Size(wE, barHeight),
          cornerRadius = barCorner
        )
      }
    }
  }
}

@Composable
fun VybeBrandWordmark(
  isGrowMode: Boolean = false,
  showSubLabel: Boolean = false,
  compact: Boolean = false,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  Column(modifier = modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      VybeStylizedWordmark(
        height = if (compact) 11.5.dp else 15.dp,
        color = palette.textPrimary,
        letterSpacingRatio = if (compact) 0.36f else 0.48f
      )
      if (isGrowMode) {
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "GROW",
          fontFamily = InterFontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 10.sp,
          color = palette.textSecondary,
          letterSpacing = 1.sp
        )
      }
    }
    if (showSubLabel) {
      Text(
        text = "BY NR NEXT",
        fontFamily = InterFontFamily,
        fontSize = 9.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textMuted,
        letterSpacing = 1.4.sp
      )
    }
  }
}

@Composable
fun VybeBrandHeaderLogo(
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
  testTag: String = "vybe_header_brand_logo"
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .defaultMinSize(minHeight = 48.dp)
      .clip(RoundedCornerShape(VybeTokens.Radius.sm))
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
      .padding(end = 4.dp)
      .testTag(testTag)
  ) {
    androidx.compose.foundation.Image(
      painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.vybe_app_icon_clean),
      contentDescription = "VYBE",
      contentScale = androidx.compose.ui.layout.ContentScale.Fit,
      modifier = Modifier
        .size(26.dp)
        .aspectRatio(1f)
        .clip(RoundedCornerShape(7.dp))
        .testTag("vybe_header_logo_icon")
    )
    VybeBrandWordmark(compact = true)
  }
}

@Composable
fun VybeModeSwitch(
  currentMode: VybeExperienceMode,
  onModeChange: (VybeExperienceMode) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  val indicatorOffset by androidx.compose.animation.core.animateDpAsState(
    targetValue = if (currentMode == VybeExperienceMode.GROW) 55.dp else 0.dp,
    animationSpec = tween(220),
    label = "vybe_mode_pill_offset"
  )

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .defaultMinSize(minHeight = 48.dp)
      .testTag("vybe_mode_switch")
  ) {
    Surface(
      color = palette.card,
      shape = RoundedCornerShape(VybeTokens.Radius.pill),
      border = BorderStroke(1.dp, palette.border),
      modifier = Modifier
        .width(116.dp)
        .height(34.dp)
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(3.dp)
      ) {
        Box(
          modifier = Modifier
            .offset(x = indicatorOffset)
            .width(55.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(VybeTokens.Radius.pill))
            .background(palette.accent)
        )

        Row(
          modifier = Modifier.fillMaxSize(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          listOf(
            VybeExperienceMode.SOCIAL to "Social",
            VybeExperienceMode.GROW to "Grow"
          ).forEach { (mode, label) ->
            val selected = currentMode == mode
            val textColor by animateColorAsState(
              targetValue = if (selected) palette.onAccent else palette.textSecondary,
              animationSpec = tween(220),
              label = "modeText_${mode.name}"
            )
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(VybeTokens.Radius.pill))
                .clickable(onClick = { onModeChange(mode) })
                .testTag("mode_switch_${mode.name.lowercase()}")
            ) {
              Text(
                text = label,
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
                softWrap = false
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun VybeWorkspaceTopBar(
  experienceMode: VybeExperienceMode,
  currentUser: com.example.data.model.User?,
  unreadNotificationsCount: Int,
  onBrandClick: () -> Unit,
  onModeChange: (VybeExperienceMode) -> Unit,
  onNotificationsClick: () -> Unit,
  onProfileClick: () -> Unit,
  onSearchClick: (() -> Unit)? = null,
  growEnabled: Boolean = true,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  Surface(
    color = palette.canvas,
    modifier = modifier
      .fillMaxWidth()
      .testTag("vybe_workspace_top_bar")
  ) {
    Column(modifier = Modifier.statusBarsPadding()) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(VybeTokens.Size.topBarHeight)
          .padding(horizontal = 16.dp)
      ) {
        VybeBrandHeaderLogo(
          onClick = onBrandClick,
          modifier = Modifier.align(Alignment.CenterStart),
          testTag = "vybe_header_brand_logo"
        )

        if (growEnabled) {
          VybeModeSwitch(
            currentMode = experienceMode,
            onModeChange = onModeChange,
            modifier = Modifier.align(Alignment.Center)
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.align(Alignment.CenterEnd)
        ) {
          if (onSearchClick != null) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(palette.elevated)
                .border(0.8.dp, palette.border, CircleShape)
                .clickable(onClick = onSearchClick)
                .testTag("workspace_search_button")
            ) {
              Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search",
                tint = palette.textPrimary,
                modifier = Modifier.size(18.dp)
              )
            }
          }
          VybeNotificationBellButton(
            unreadCount = unreadNotificationsCount,
            onClick = onNotificationsClick,
            testTag = "workspace_notifications_button"
          )
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(44.dp)
              .clip(CircleShape)
              .clickable(onClick = onProfileClick)
              .testTag("workspace_profile_button")
          ) {
            if (currentUser != null) {
              VybeAvatar(
                user = currentUser,
                size = 34.dp,
                showPulseDot = false
              )
            } else {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(34.dp)
                  .clip(CircleShape)
                  .background(palette.elevated)
                  .border(0.8.dp, palette.border, CircleShape)
              ) {
                Icon(
                  imageVector = Icons.Outlined.Person,
                  contentDescription = "Profile",
                  tint = palette.textPrimary,
                  modifier = Modifier.size(18.dp)
                )
              }
            }
          }
        }
      }
      HorizontalDivider(thickness = 0.6.dp, color = palette.border)
    }
  }
}

@Composable
fun VybeSubScreenTopBar(
  title: String,
  subtitle: String? = null,
  onBackClick: () -> Unit,
  actions: @Composable RowScope.() -> Unit = {},
  backTestTag: String = "subscreen_back_button"
) {
  val palette = LocalVybePalette.current
  Surface(
    color = palette.canvas,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.statusBarsPadding()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = VybeTokens.Size.topBarHeight)
          .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconButton(
          onClick = onBackClick,
          modifier = Modifier
            .size(48.dp)
            .testTag(backTestTag)
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = palette.textPrimary
          )
        }
        Column(
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 4.dp)
        ) {
          Text(
            text = title,
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (!subtitle.isNullOrBlank()) {
            Text(
              text = subtitle,
              fontFamily = InterFontFamily,
              fontSize = 12.sp,
              color = palette.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          content = actions
        )
      }
      HorizontalDivider(thickness = 0.6.dp, color = palette.border)
    }
  }
}

@Composable
fun VybeNotificationBellButton(
  unreadCount: Int,
  onClick: () -> Unit,
  testTag: String = "home_notifications_button"
) {
  val palette = LocalVybePalette.current
  val reducedMotion = rememberVybeReducedMotion()
  val rotation = remember { Animatable(0f) }
  val scale = remember { Animatable(1f) }
  var prevCount by remember { mutableIntStateOf(-1) }

  LaunchedEffect(unreadCount) {
    if (reducedMotion) {
      prevCount = unreadCount
      return@LaunchedEffect
    }
    if (prevCount == -1) {
      if (unreadCount > 0) {
        coroutineScope {
          launch {
            scale.animateTo(1.12f, tween(150))
            scale.animateTo(1.0f, tween(180))
          }
          // 1 gentle bell swing on session restore/login with unread
          rotation.animateTo(12f, tween(90))
          rotation.animateTo(-12f, tween(110))
          rotation.animateTo(6f, tween(90))
          rotation.animateTo(-4f, tween(80))
          rotation.animateTo(0f, tween(70))
        }
      }
    } else if (unreadCount > prevCount) {
      coroutineScope {
        launch {
          scale.animateTo(1.16f, tween(150))
          scale.animateTo(1.0f, tween(180))
        }
        // 2 gentle bell swings on genuinely new notification arrival
        repeat(2) {
          rotation.animateTo(14f, tween(90))
          rotation.animateTo(-14f, tween(110))
          rotation.animateTo(7f, tween(90))
          rotation.animateTo(-5f, tween(80))
          rotation.animateTo(0f, tween(70))
        }
      }
    } else if (unreadCount == 0) {
      rotation.snapTo(0f)
      scale.snapTo(1f)
    }
    prevCount = unreadCount
  }

  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(48.dp)
      .clip(CircleShape)
      .clickable(onClick = onClick)
      .testTag(testTag)
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(38.dp)
        .graphicsLayer {
          rotationZ = rotation.value
          scaleX = scale.value
          scaleY = scale.value
          transformOrigin = TransformOrigin(0.5f, 0.15f)
        }
        .clip(CircleShape)
        .background(palette.elevated)
        .border(0.8.dp, palette.border, CircleShape)
    ) {
      Icon(
        imageVector = Icons.Outlined.Notifications,
        contentDescription = "Notifications",
        tint = palette.textPrimary,
        modifier = Modifier.size(19.dp)
      )
    }
    if (unreadCount > 0) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .offset(x = (-2).dp, y = 2.dp)
          .sizeIn(minWidth = 16.dp, minHeight = 16.dp)
          .clip(CircleShape)
          .background(palette.accent)
          .padding(horizontal = 4.dp)
          .testTag("notification_unread_badge")
      ) {
        Text(
          text = if (unreadCount > 99) "99+" else unreadCount.toString(),
          color = palette.onAccent,
          fontSize = 9.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}

@Composable
fun VybeSurfaceCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  cornerRadius: Dp = VybeTokens.Radius.md,
  borderColor: Color? = null,
  containerColor: Color? = null,
  elevated: Boolean = false,
  contentPadding: PaddingValues = PaddingValues(16.dp),
  content: @Composable ColumnScope.() -> Unit
) {
  val palette = LocalVybePalette.current
  val shape = RoundedCornerShape(cornerRadius)
  val cardModifier = modifier
    .clip(shape)
    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

  Surface(
    color = containerColor ?: if (elevated) palette.elevated else palette.card,
    contentColor = palette.textPrimary,
    shape = shape,
    border = BorderStroke(0.8.dp, borderColor ?: palette.border),
    tonalElevation = 0.dp,
    modifier = cardModifier
  ) {
    Column(
      modifier = Modifier.padding(contentPadding),
      content = content
    )
  }
}

@Composable
fun VybeSearchBar(
  query: String,
  onQueryChange: (String) -> Unit,
  placeholder: String,
  onClear: () -> Unit = { onQueryChange("") },
  onSearch: ((String) -> Unit)? = null,
  modifier: Modifier = Modifier,
  testTag: String = "vybe_search_bar"
) {
  val palette = LocalVybePalette.current
  Surface(
    color = palette.elevated,
    shape = RoundedCornerShape(VybeTokens.Radius.pill),
    border = BorderStroke(0.8.dp, palette.border),
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = VybeTokens.Size.inputHeight)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(
        imageVector = Icons.Default.Search,
        contentDescription = null,
        tint = palette.textMuted,
        modifier = Modifier.size(18.dp)
      )
      Spacer(modifier = Modifier.width(10.dp))
      Box(modifier = Modifier.weight(1f)) {
        if (query.isEmpty()) {
          Text(
            text = placeholder,
            fontSize = 14.sp,
            color = palette.textMuted
          )
        }
        BasicTextField(
          value = query,
          onValueChange = onQueryChange,
          singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke(query) }),
          textStyle = TextStyle(
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontFamily = InterFontFamily
          ),
          cursorBrush = SolidColor(palette.accent),
          modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
        )
      }
      if (query.isNotEmpty()) {
        IconButton(
          onClick = onClear,
          modifier = Modifier.size(32.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Clear search",
            tint = palette.textSecondary,
            modifier = Modifier.size(16.dp)
          )
        }
      }
    }
  }
}

@Composable
fun VybeUnderlineTabs(
  tabs: List<String>,
  selectedIndex: Int,
  onTabSelected: (Int) -> Unit,
  modifier: Modifier = Modifier,
  testTagPrefix: String = "vybe_tab"
) {
  val palette = LocalVybePalette.current
  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(22.dp)
    ) {
      tabs.forEachIndexed { index, label ->
        val selected = index == selectedIndex
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .clickable { onTabSelected(index) }
            .padding(top = 10.dp)
            .testTag("${testTagPrefix}_${label.lowercase().replace(" ", "_")}")
        ) {
          Text(
            text = label,
            fontFamily = PlusJakartaSansFontFamily,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) palette.textPrimary else palette.textMuted
          )
          Spacer(modifier = Modifier.height(8.dp))
          Box(
            modifier = Modifier
              .width(36.dp)
              .height(2.dp)
              .clip(RoundedCornerShape(VybeTokens.Radius.pill))
              .background(if (selected) palette.textPrimary else Color.Transparent)
          )
        }
      }
    }
    HorizontalDivider(thickness = 0.6.dp, color = palette.border)
  }
}

@Composable
fun vybeTextFieldColors(
  palette: VybePalette = LocalVybePalette.current,
  focusedBorderColor: Color = palette.accent,
  containerColor: Color = palette.elevated
): TextFieldColors = OutlinedTextFieldDefaults.colors(
  focusedTextColor = palette.textPrimary,
  unfocusedTextColor = palette.textPrimary,
  disabledTextColor = palette.textSecondary,
  errorTextColor = palette.textPrimary,
  focusedContainerColor = containerColor,
  unfocusedContainerColor = containerColor,
  disabledContainerColor = containerColor.copy(alpha = 0.6f),
  errorContainerColor = containerColor,
  cursorColor = focusedBorderColor,
  errorCursorColor = palette.danger,
  focusedBorderColor = focusedBorderColor,
  unfocusedBorderColor = palette.border,
  disabledBorderColor = palette.border.copy(alpha = 0.5f),
  errorBorderColor = palette.danger,
  focusedLabelColor = focusedBorderColor,
  unfocusedLabelColor = palette.textSecondary,
  disabledLabelColor = palette.textMuted,
  errorLabelColor = palette.danger,
  focusedPlaceholderColor = palette.textMuted,
  unfocusedPlaceholderColor = palette.textMuted,
  disabledPlaceholderColor = palette.textMuted,
  errorPlaceholderColor = palette.textMuted,
  focusedLeadingIconColor = palette.textSecondary,
  unfocusedLeadingIconColor = palette.textSecondary,
  focusedTrailingIconColor = palette.textSecondary,
  unfocusedTrailingIconColor = palette.textSecondary,
  focusedSupportingTextColor = palette.textSecondary,
  unfocusedSupportingTextColor = palette.textSecondary,
  errorSupportingTextColor = palette.danger
)

fun contrastingContentColor(containerColor: Color): Color =
  if (containerColor == Color.White || containerColor.luminance() > 0.52f) Color.Black else Color.White

@Composable
fun VybePrimaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isLoading: Boolean = false,
  icon: ImageVector? = null,
  containerColor: Color? = null,
  testTag: String? = null
) {
  val palette = LocalVybePalette.current
  val resolvedContainer = containerColor ?: palette.accent
  val resolvedContent = contrastingContentColor(resolvedContainer)

  Button(
    onClick = onClick,
    enabled = enabled && !isLoading,
    colors = ButtonDefaults.buttonColors(
      containerColor = resolvedContainer,
      contentColor = resolvedContent,
      disabledContainerColor = palette.elevated,
      disabledContentColor = palette.textMuted
    ),
    shape = RoundedCornerShape(VybeTokens.Radius.pill),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    modifier = modifier
      .heightIn(min = VybeTokens.Size.buttonHeight)
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
  ) {
    if (isLoading) {
      CircularProgressIndicator(
        color = resolvedContent,
        strokeWidth = 2.dp,
        modifier = Modifier.size(18.dp)
      )
      Spacer(modifier = Modifier.width(8.dp))
    } else if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = resolvedContent,
        modifier = Modifier.size(18.dp)
      )
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = text,
      fontFamily = PlusJakartaSansFontFamily,
      fontWeight = FontWeight.Bold,
      fontSize = 14.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
fun VybeSecondaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  icon: ImageVector? = null,
  testTag: String? = null
) {
  val palette = LocalVybePalette.current
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    border = BorderStroke(0.8.dp, palette.border),
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = palette.elevated,
      contentColor = palette.textPrimary
    ),
    shape = RoundedCornerShape(VybeTokens.Radius.pill),
    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    modifier = modifier
      .heightIn(min = VybeTokens.Size.buttonHeight)
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = palette.textPrimary,
        modifier = Modifier.size(18.dp)
      )
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = text,
      fontFamily = PlusJakartaSansFontFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = 14.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
fun VybeEmptyState(
  icon: ImageVector,
  title: String,
  subtitle: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 24.dp, vertical = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Box(
      modifier = Modifier
        .size(52.dp)
        .clip(CircleShape)
        .background(palette.elevated)
        .border(0.8.dp, palette.border, CircleShape),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = palette.textPrimary,
        modifier = Modifier.size(24.dp)
      )
    }
    Spacer(modifier = Modifier.height(14.dp))
    Text(
      text = title,
      fontFamily = PlusJakartaSansFontFamily,
      fontWeight = FontWeight.Bold,
      fontSize = 16.sp,
      color = palette.textPrimary,
      textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = subtitle,
      fontSize = 13.sp,
      color = palette.textSecondary,
      textAlign = TextAlign.Center,
      lineHeight = 18.sp
    )
    if (!actionLabel.isNullOrBlank() && onAction != null) {
      Spacer(modifier = Modifier.height(16.dp))
      VybePrimaryButton(
        text = actionLabel,
        onClick = onAction
      )
    }
  }
}

@Composable
fun VybeProgressRing(
  progress: Float,
  label: String,
  modifier: Modifier = Modifier,
  size: Dp = 76.dp,
  strokeWidth: Dp = 6.dp
) {
  val palette = LocalVybePalette.current
  val clamped = progress.coerceIn(0f, 1f)
  Box(
    modifier = modifier.size(size),
    contentAlignment = Alignment.Center
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
      drawArc(
        color = palette.border,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        style = stroke
      )
      drawArc(
        color = palette.accent,
        startAngle = -90f,
        sweepAngle = 360f * clamped,
        useCenter = false,
        style = stroke
      )
    }
    Text(
      text = label,
      fontFamily = PlusJakartaSansFontFamily,
      fontWeight = FontWeight.ExtraBold,
      fontSize = 16.sp,
      color = palette.textPrimary
    )
  }
}

@Composable
fun VybeActivityMiniBars(
  values: List<Float>,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  Row(
    modifier = modifier.height(34.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.Bottom
  ) {
    values.forEachIndexed { idx, value ->
      val ratio = value.coerceIn(0.12f, 1f)
      val barColor = if (idx == values.lastIndex) palette.textPrimary else palette.textMuted.copy(alpha = 0.45f)
      Box(
        modifier = Modifier
          .width(7.dp)
          .fillMaxHeight(ratio)
          .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
          .background(barColor)
      )
    }
  }
}
