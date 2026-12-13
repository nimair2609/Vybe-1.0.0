package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode

enum class VybeExperienceMode {
  SOCIAL,
  GROW
}

object VybeTokens {
  object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
  }

  object Radius {
    val xs = 6.dp
    val sm = 10.dp
    val md = 14.dp
    val lg = 16.dp
    val xl = 20.dp
    val pill = 999.dp
  }

  object Size {
    val touchTargetMin = 48.dp
    val buttonHeight = 48.dp
    val inputHeight = 48.dp
    val topBarHeight = 56.dp
  }
}

@Immutable
data class VybePalette(
  val isDark: Boolean,
  val experienceMode: VybeExperienceMode,
  val canvas: Color,
  val card: Color,
  val elevated: Color,
  val border: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val textMuted: Color,
  val accent: Color,
  val onAccent: Color,
  val accentSecondary: Color,
  val success: Color,
  val warning: Color,
  val danger: Color,
  val activeAccent: Color = if (isDark) VybeActiveVioletDark else VybeActiveVioletLight,
  val navBg: Color = card,
  val navBorder: Color = border,
  val navDivider: Color = border,
  val reactionPillBg: Color = if (isDark) VybeReactionSoftBgDark else VybeReactionSoftBgLight,
  val reactionPillBorder: Color = if (isDark) VybeReactionSoftBorderDark else VybeReactionSoftBorderLight,
  val reactionSelectorBg: Color = if (isDark) Color(0xFF14151E) else Color(0xFFFFFFFF),
  val reactionChipBg: Color = if (isDark) Color(0xFF1E202E) else Color(0xFFF3F4F8),
  val reactionSelectedBorder: Color = if (isDark) VybeActiveVioletDark else VybeActiveVioletLight,
  val shareMedallionBg: Color = VybeShareMedallionDark
)

val SocialDarkPalette = VybePalette(
  isDark = true,
  experienceMode = VybeExperienceMode.SOCIAL,
  canvas = SocialDarkBackground,
  card = SocialDarkSurface,
  elevated = SocialDarkElevated,
  border = SocialDarkBorder,
  textPrimary = SocialDarkTextPrimary,
  textSecondary = SocialDarkTextSecondary,
  textMuted = SocialDarkTextMuted,
  accent = VybePureWhiteAccent,
  onAccent = Color.Black,
  accentSecondary = VybeNeutralSilver,
  success = VybeOnlineGreen,
  warning = VybeWarningAmber,
  danger = VybeDanger,
  activeAccent = VybeActiveVioletDark,
  navBg = Color(0xFF11121A),
  navBorder = Color(0xFF252738),
  navDivider = Color(0xFF232535),
  reactionPillBg = VybeReactionSoftBgDark,
  reactionPillBorder = VybeReactionSoftBorderDark,
  reactionSelectorBg = Color(0xFF14151E),
  reactionChipBg = Color(0xFF1E202E),
  reactionSelectedBorder = VybeActiveVioletDark,
  shareMedallionBg = VybeShareMedallionDark
)

val SocialLightPalette = VybePalette(
  isDark = false,
  experienceMode = VybeExperienceMode.SOCIAL,
  canvas = SocialLightBackground,
  card = SocialLightSurface,
  elevated = SocialLightElevated,
  border = SocialLightBorder,
  textPrimary = SocialLightTextPrimary,
  textSecondary = SocialLightTextSecondary,
  textMuted = SocialLightTextMuted,
  accent = Color(0xFF0A0A0A),
  onAccent = Color.White,
  accentSecondary = Color(0xFF525252),
  success = Color(0xFF16A34A),
  warning = Color(0xFFD97706),
  danger = Color(0xFFDC2626),
  activeAccent = VybeActiveVioletLight,
  navBg = Color(0xFFFFFFFF),
  navBorder = Color(0xFFE6E8F0),
  navDivider = Color(0xFFEAECEF),
  reactionPillBg = VybeReactionSoftBgLight,
  reactionPillBorder = VybeReactionSoftBorderLight,
  reactionSelectorBg = Color(0xFFFFFFFF),
  reactionChipBg = Color(0xFFF3F4F8),
  reactionSelectedBorder = VybeActiveVioletLight,
  shareMedallionBg = VybeShareMedallionDark
)

val GrowLightPalette = VybePalette(
  isDark = false,
  experienceMode = VybeExperienceMode.GROW,
  canvas = GrowLightBackground,
  card = GrowLightSurface,
  elevated = GrowLightElevated,
  border = GrowLightBorder,
  textPrimary = GrowLightTextPrimary,
  textSecondary = GrowLightTextSecondary,
  textMuted = GrowLightTextMuted,
  accent = Color(0xFF0A0A0A),
  onAccent = Color.White,
  accentSecondary = Color(0xFF525252),
  success = Color(0xFF16A34A),
  warning = Color(0xFFD97706),
  danger = Color(0xFFDC2626),
  activeAccent = VybeActiveVioletLight,
  navBg = Color(0xFFFFFFFF),
  navBorder = Color(0xFFE6E8F0),
  navDivider = Color(0xFFEAECEF)
)

val GrowDarkPalette = VybePalette(
  isDark = true,
  experienceMode = VybeExperienceMode.GROW,
  canvas = GrowDarkBackground,
  card = GrowDarkSurface,
  elevated = GrowDarkElevated,
  border = GrowDarkBorder,
  textPrimary = GrowDarkTextPrimary,
  textSecondary = GrowDarkTextSecondary,
  textMuted = GrowDarkTextMuted,
  accent = VybePureWhiteAccent,
  onAccent = Color.Black,
  accentSecondary = VybeNeutralSilver,
  success = VybeOnlineGreen,
  warning = VybeWarningAmber,
  danger = VybeDanger,
  activeAccent = VybeActiveVioletDark,
  navBg = Color(0xFF11121A),
  navBorder = Color(0xFF252738),
  navDivider = Color(0xFF232535)
)

val LocalIsDarkTheme = staticCompositionLocalOf { true }
val LocalVybeExperienceMode = staticCompositionLocalOf { VybeExperienceMode.SOCIAL }
val LocalVybePalette = staticCompositionLocalOf { SocialDarkPalette }

private val SocialDarkColorScheme = darkColorScheme(
  primary = Color.White,
  onPrimary = Color.Black,
  primaryContainer = Color(0xFF171717),
  onPrimaryContainer = Color.White,
  secondary = Color(0xFFA1A1A1),
  onSecondary = Color.Black,
  secondaryContainer = Color(0xFF171717),
  onSecondaryContainer = Color.White,
  tertiary = Color(0xFFA1A1A1),
  onTertiary = Color.Black,
  background = SocialDarkBackground,
  onBackground = SocialDarkTextPrimary,
  surface = SocialDarkSurface,
  onSurface = SocialDarkTextPrimary,
  surfaceVariant = SocialDarkElevated,
  onSurfaceVariant = SocialDarkTextSecondary,
  surfaceContainerLowest = Color.Black,
  surfaceContainerLow = Color(0xFF0A0A0A),
  surfaceContainer = SocialDarkSurface,
  surfaceContainerHigh = SocialDarkElevated,
  surfaceContainerHighest = Color(0xFF1F1F1F),
  outline = SocialDarkBorder,
  outlineVariant = Color(0xFF1A1A1A),
  inverseSurface = Color.White,
  inverseOnSurface = Color.Black,
  error = VybeDanger
)

private val SocialLightColorScheme = lightColorScheme(
  primary = Color(0xFF0A0A0A),
  onPrimary = Color.White,
  primaryContainer = Color(0xFFE5E5E5),
  onPrimaryContainer = Color(0xFF0A0A0A),
  secondary = Color(0xFF525252),
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFF2F2F2),
  onSecondaryContainer = Color(0xFF0A0A0A),
  tertiary = Color(0xFF525252),
  onTertiary = Color.White,
  background = SocialLightBackground,
  onBackground = SocialLightTextPrimary,
  surface = SocialLightSurface,
  onSurface = SocialLightTextPrimary,
  surfaceVariant = SocialLightElevated,
  onSurfaceVariant = SocialLightTextSecondary,
  surfaceContainerLowest = Color.White,
  surfaceContainerLow = Color(0xFFFAFAFA),
  surfaceContainer = Color(0xFFF2F2F2),
  surfaceContainerHigh = Color(0xFFE5E5E5),
  surfaceContainerHighest = Color(0xFFD4D4D4),
  outline = SocialLightBorder,
  outlineVariant = Color(0xFFE5E5E5),
  inverseSurface = Color(0xFF0A0A0A),
  inverseOnSurface = Color.White,
  error = Color(0xFFDC2626)
)

private val GrowDarkColorScheme = SocialDarkColorScheme
private val GrowLightColorScheme = SocialLightColorScheme

@Composable
fun VybeTheme(
  themeMode: AppThemeMode = AppThemeMode.DARK,
  darkTheme: Boolean = when (themeMode) {
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
  },
  experienceMode: VybeExperienceMode = VybeExperienceMode.SOCIAL,
  content: @Composable () -> Unit
) {
  val palette = when (experienceMode) {
    VybeExperienceMode.SOCIAL -> if (darkTheme) SocialDarkPalette else SocialLightPalette
    VybeExperienceMode.GROW -> if (darkTheme) GrowDarkPalette else GrowLightPalette
  }
  val colorScheme = when (experienceMode) {
    VybeExperienceMode.SOCIAL -> if (darkTheme) SocialDarkColorScheme else SocialLightColorScheme
    VybeExperienceMode.GROW -> if (darkTheme) GrowDarkColorScheme else GrowLightColorScheme
  }

  CompositionLocalProvider(
    LocalIsDarkTheme provides darkTheme,
    LocalVybeExperienceMode provides experienceMode,
    LocalVybePalette provides palette
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = content
    )
  }
}
