package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppThemeMode
import com.example.data.model.UserRole
import com.example.ui.Screen
import com.example.ui.VybeViewModel
import com.example.ui.components.GitHubUpdateSectionCard
import com.example.ui.components.VerificationBadge
import com.example.ui.components.VybeAvatar
import com.example.ui.components.VybeEmptyState
import com.example.ui.components.VybeMatchesManagerDialog
import com.example.ui.components.VybePrimaryButton
import com.example.ui.components.VybeSecondaryButton
import com.example.ui.components.VybeSubScreenTopBar
import com.example.ui.theme.*
import com.example.util.GitHubUpdater

enum class SettingsSubpage {
  NONE,
  ACCOUNT_CENTER,
  SAVED,
  ARCHIVE,
  YOUR_ACTIVITY,
  NOTIFICATIONS,
  TIME_MANAGEMENT,
  HELP,
  SUPPORT_TICKETS,
  STORAGE_AND_CACHE,
  CHECK_FOR_UPDATES,
  ABOUT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: VybeViewModel) {
  var activeSubpage by remember { mutableStateOf(SettingsSubpage.NONE) }
  val palette = LocalVybePalette.current

  BackHandler {
    if (activeSubpage != SettingsSubpage.NONE) {
      activeSubpage = SettingsSubpage.NONE
    } else {
      viewModel.navigateBack()
    }
  }

  val currentUser by viewModel.currentUser.collectAsState()
  val adminIdentity by viewModel.adminIdentity.collectAsState()
  val currentThemeMode by viewModel.themeMode.collectAsState()
  val supportTickets by viewModel.supportTickets.collectAsState()
  val moderationAppeals by viewModel.moderationAppeals.collectAsState()
  val timeStats by viewModel.timeManagementStats.collectAsState()
  val deviceSessions by viewModel.activeDeviceSessions.collectAsState()
  val notifPrefs by viewModel.notificationPreferences.collectAsState()
  val activities by viewModel.userActivity.collectAsState()
  val posts by viewModel.posts.collectAsState()
  val vybeMatches by viewModel.vybeMatches.collectAsState()
  val allUsers by viewModel.allUsers.collectAsState()
  val isOnline by viewModel.isOnline.collectAsState()
  val diagState by viewModel.deviceNotificationDiagnostics.collectAsState()

  var showDeactivateModal by remember { mutableStateOf(false) }
  var showVybeMatchesDialog by remember { mutableStateOf(false) }
  var showTicketDialog by remember { mutableStateOf(false) }
  var showAppealDialog by remember { mutableStateOf(false) }
  var supportSubTab by remember { mutableStateOf("TICKETS") }
  var ticketCategory by remember { mutableStateOf("GENERAL") }
  var ticketPriority by remember { mutableStateOf("NORMAL") }
  var ticketSubject by remember { mutableStateOf("") }
  var ticketMessage by remember { mutableStateOf("") }
  var appealTargetType by remember { mutableStateOf("ACCOUNT") }
  var appealTargetId by remember { mutableStateOf("") }
  var appealReason by remember { mutableStateOf("") }
  var appealEvidenceUrl by remember { mutableStateOf("") }
  var supportStatusBanner by remember { mutableStateOf<String?>(null) }

  var editFirstName by remember { mutableStateOf(currentUser?.firstName.orEmpty()) }
  var editLastName by remember { mutableStateOf(currentUser?.lastName.orEmpty()) }
  var editUserId by remember { mutableStateOf(currentUser?.username.orEmpty()) }
  var userIdCheckStatus by remember { mutableStateOf<String?>(null) }
  var isUserIdAvailable by remember { mutableStateOf(true) }
  var profileSaveStatus by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(currentUser?.id) {
    editFirstName = currentUser?.firstName.orEmpty()
    editLastName = currentUser?.lastName.orEmpty()
    editUserId = currentUser?.username.orEmpty()
  }

  val fieldColors = com.example.ui.components.vybeTextFieldColors(palette = palette)

  Scaffold(
    contentWindowInsets = WindowInsets(0.dp),
    containerColor = palette.canvas,
    topBar = {
      VybeSubScreenTopBar(
        title = when (activeSubpage) {
          SettingsSubpage.NONE -> "Settings"
          SettingsSubpage.ACCOUNT_CENTER -> "Account Center"
          SettingsSubpage.SAVED -> "Saved Content"
          SettingsSubpage.ARCHIVE -> "Archived Content"
          SettingsSubpage.YOUR_ACTIVITY -> "Your Activity"
          SettingsSubpage.NOTIFICATIONS -> "Notification Preferences"
          SettingsSubpage.TIME_MANAGEMENT -> "Time Management"
          SettingsSubpage.HELP -> "Privacy, Data & Safety"
          SettingsSubpage.SUPPORT_TICKETS -> "Support Tickets"
          SettingsSubpage.STORAGE_AND_CACHE -> "Storage & Cache"
          SettingsSubpage.CHECK_FOR_UPDATES -> "Check for Updates"
          SettingsSubpage.ABOUT -> "About VYBE"
        },
        subtitle = if (activeSubpage == SettingsSubpage.NONE) "Preferences, Security & Account" else null,
        onBackClick = {
          if (activeSubpage != SettingsSubpage.NONE) {
            activeSubpage = SettingsSubpage.NONE
          } else {
            viewModel.navigateBack()
          }
        },
        backTestTag = "settings_back_button"
      )
    }
  ) { paddingValues ->
    when (activeSubpage) {
      SettingsSubpage.NONE -> {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .navigationBarsPadding()
            .testTag("settings_root_list"),
          contentPadding = PaddingValues(bottom = 48.dp)
        ) {
          if (currentUser != null) {
            item {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .defaultMinSize(minHeight = 72.dp)
                  .clickable { activeSubpage = SettingsSubpage.ACCOUNT_CENTER }
                  .padding(horizontal = 16.dp, vertical = 14.dp)
                  .testTag("settings_account_center_card"),
                verticalAlignment = Alignment.CenterVertically
              ) {
                VybeAvatar(user = currentUser!!, size = 48.dp, showPulseDot = false)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      currentUser!!.displayName,
                      fontFamily = PlusJakartaSansFontFamily,
                      fontWeight = FontWeight.Bold,
                      fontSize = 15.sp,
                      color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    VerificationBadge(user = currentUser!!)
                  }
                  Text(
                    "@${currentUser!!.username} • Account Center",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                  )
                }
                Icon(
                  imageVector = Icons.Outlined.ChevronRight,
                  contentDescription = null,
                  tint = palette.textMuted,
                  modifier = Modifier.size(20.dp)
                )
              }
              HorizontalDivider(thickness = 0.6.dp, color = palette.border.copy(alpha = 0.7f))
            }
          }

          // Section: Who can see your content
          item {
            SettingsSectionHeader("Who can see your content")
          }

          item {
            val isPrivateAccount = currentUser?.isPrivate == true
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .defaultMinSize(minHeight = 56.dp)
                  .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Row(
                  modifier = Modifier.weight(1f).padding(end = 12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Icon(
                    imageVector = if (isPrivateAccount) Icons.Outlined.Lock else Icons.Outlined.Public,
                    contentDescription = null,
                    tint = palette.textPrimary,
                    modifier = Modifier.size(22.dp)
                  )
                  Spacer(modifier = Modifier.width(16.dp))
                  Column {
                    Text("Account privacy", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = palette.textPrimary)
                    Text(
                      text = if (isPrivateAccount) "Private account" else "Public account",
                      fontSize = 12.sp,
                      color = palette.textSecondary
                    )
                  }
                }
                Switch(
                  checked = isPrivateAccount,
                  onCheckedChange = { viewModel.setAccountPrivate(it) },
                  modifier = Modifier.testTag("private_account_switch")
                )
              }

              HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.6.dp, color = palette.border.copy(alpha = 0.55f))

              val currentDmPrivacy = currentUser?.messagePrivacy ?: "EVERYONE"
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 12.dp)
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = null,
                    tint = palette.textPrimary,
                    modifier = Modifier.size(22.dp)
                  )
                  Spacer(modifier = Modifier.width(16.dp))
                  Text("Message privacy", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = palette.textPrimary)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 38.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  listOf(
                    "EVERYONE" to "Everyone",
                    "MUTUAL_FOLLOWS" to "Mutuals",
                    "NONE" to "No One"
                  ).forEach { (key, label) ->
                    val isSelected = currentDmPrivacy == key
                    Surface(
                      color = if (isSelected) palette.textPrimary.copy(alpha = 0.1f) else Color.Transparent,
                      shape = RoundedCornerShape(VybeTokens.Radius.sm),
                      border = BorderStroke(1.dp, if (isSelected) palette.textPrimary else palette.border),
                      modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(VybeTokens.Radius.sm))
                        .clickable { viewModel.setMessagePrivacy(key) }
                        .testTag("dm_privacy_${key.lowercase()}")
                    ) {
                      Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)) {
                        Text(
                          text = label,
                          fontSize = 12.sp,
                          fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                          color = if (isSelected) palette.textPrimary else palette.textSecondary
                        )
                      }
                    }
                  }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = when (currentDmPrivacy) {
                    "MUTUAL_FOLLOWS" -> "Direct messaging opens only when both accounts link up."
                    "NONE" -> "New direct message requests from other users are disabled."
                    else -> "Registered VYBE members can start a conversation with you."
                  },
                  fontSize = 11.sp,
                  color = palette.textSecondary,
                  modifier = Modifier.padding(start = 38.dp)
                )
              }

              HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.6.dp, color = palette.border.copy(alpha = 0.55f))

              SettingsListItem(
                icon = Icons.Outlined.StarOutline,
                iconTint = palette.textPrimary,
                title = "VYBE Matches",
                subtitle = "${vybeMatches.size} people selected for restricted stories",
                onClick = { showVybeMatchesDialog = true },
                testTag = "manage_vybe_matches_settings_item"
              )
            }
            HorizontalDivider(thickness = 0.6.dp, color = palette.border.copy(alpha = 0.7f))
          }

          // Section: How you use VYBE
          item {
            SettingsSectionHeader("How you use VYBE")
          }

          item {
            Column(modifier = Modifier.fillMaxWidth()) {
              SettingsListItem(
                icon = Icons.Outlined.BookmarkBorder,
                iconTint = palette.textPrimary,
                title = "Saved",
                subtitle = "View and organize saved posts and reels",
                onClick = { activeSubpage = SettingsSubpage.SAVED }
              )
              HorizontalDivider(modifier = Modifier.padding(start = 54.dp, end = 16.dp), thickness = 0.6.dp, color = palette.border.copy(alpha = 0.5f))
              SettingsListItem(
                icon = Icons.Outlined.Archive,
                iconTint = palette.textPrimary,
                title = "Archive",
                subtitle = "Revisit and restore your archived posts",
                onClick = { activeSubpage = SettingsSubpage.ARCHIVE }
              )
              HorizontalDivider(modifier = Modifier.padding(start = 54.dp, end = 16.dp), thickness = 0.6.dp, color = palette.border.copy(alpha = 0.5f))
              SettingsListItem(
                icon = Icons.Outlined.History,
                iconTint = palette.textPrimary,
                title = "Your activity",
                subtitle = "Interactions, comments, post history, and capsules",
                onClick = { activeSubpage = SettingsSubpage.YOUR_ACTIVITY }
              )
              HorizontalDivider(modifier = Modifier.padding(start = 54.dp, end = 16.dp), thickness = 0.6.dp, color = palette.border.copy(alpha = 0.5f))
              SettingsListItem(
                icon = Icons.Outlined.Notifications,
                iconTint = palette.textPrimary,
                title = "Notifications",
                subtitle = "Push alerts and notification preferences",
                onClick = { activeSubpage = SettingsSubpage.NOTIFICATIONS }
              )
              HorizontalDivider(modifier = Modifier.padding(start = 54.dp, end = 16.dp), thickness = 0.6.dp, color = palette.border.copy(alpha = 0.5f))
              SettingsListItem(
                icon = Icons.Outlined.Schedule,
                iconTint = palette.textPrimary,
                title = "Time management",
                subtitle = "Screen time insights and break reminders",
                onClick = { activeSubpage = SettingsSubpage.TIME_MANAGEMENT }
              )
              HorizontalDivider(modifier = Modifier.padding(start = 54.dp, end = 16.dp), thickness = 0.6.dp, color = palette.border.copy(alpha = 0.5f))
              SettingsListItem(
                icon = Icons.Outlined.Verified,
                iconTint = palette.textPrimary,
                title = "Badges & verification",
                subtitle = "Official badges and verification applications",
                onClick = { viewModel.navigateTo(Screen.VERIFICATION_CENTER) }
              )
              HorizontalDivider(modifier = Modifier.padding(start = 54.dp, end = 16.dp), thickness = 0.6.dp, color = palette.border.copy(alpha = 0.5f))
              SettingsListItem(
                icon = Icons.Outlined.Storage,
                iconTint = palette.textPrimary,
                title = "Storage & cache",
                subtitle = "Image cache, 500 MB video cache & temporary media",
                onClick = { activeSubpage = SettingsSubpage.STORAGE_AND_CACHE },
                testTag = "settings_storage_cache_item"
              )
            }
            HorizontalDivider(thickness = 0.6.dp, color = palette.border.copy(alpha = 0.7f))
          }

          // Section: Appearance
          item {
            SettingsSectionHeader("Appearance")
          }

          item {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                listOf(
                  Triple(AppThemeMode.DARK, "Dark", Icons.Outlined.DarkMode),
                  Triple(AppThemeMode.LIGHT, "Light", Icons.Outlined.LightMode),
                  Triple(AppThemeMode.SYSTEM, "System", Icons.Outlined.SettingsBrightness)
                ).forEach { (mode, label, icon) ->
                  val isSelected = currentThemeMode == mode
                  Surface(
                    color = if (isSelected) palette.textPrimary.copy(alpha = 0.1f) else Color.Transparent,
                    shape = RoundedCornerShape(VybeTokens.Radius.md),
                    border = BorderStroke(if (isSelected) 1.2.dp else 0.8.dp, if (isSelected) palette.textPrimary else palette.border),
                    modifier = Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                      .clip(RoundedCornerShape(VybeTokens.Radius.md))
                      .clickable { viewModel.setThemeMode(mode) }
                      .testTag("theme_mode_${mode.name.lowercase()}")
                  ) {
                    Row(
                      modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                      horizontalArrangement = Arrangement.Center,
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isSelected) palette.textPrimary else palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) palette.textPrimary else palette.textSecondary
                      )
                    }
                  }
                }
              }
            }
            HorizontalDivider(thickness = 0.6.dp, color = palette.border.copy(alpha = 0.7f))
          }

          // Section: More info and support
          item {
            SettingsSectionHeader("More info and support")
          }

          item {
            Column(modifier = Modifier.fillMaxWidth()) {
              SettingsListItem(
                icon = Icons.Outlined.SystemUpdate,
                iconTint = palette.textPrimary,
                title = "Check for updates",
                subtitle = "Installed v${GitHubUpdater.INSTALLED_VERSION} • Official releases",
                onClick = { activeSubpage = SettingsSubpage.CHECK_FOR_UPDATES },
                testTag = "settings_check_updates_item"
              )
              HorizontalDivider(modifier = Modifier.padding(start = 54.dp, end = 16.dp), thickness = 0.6.dp, color = palette.border.copy(alpha = 0.5f))
              SettingsListItem(
                icon = Icons.Outlined.HelpOutline,
                iconTint = palette.textPrimary,
                title = "Privacy, data & safety",
                subtitle = "Storage policies, RLS protection, and retention",
                onClick = { activeSubpage = SettingsSubpage.HELP }
              )
              HorizontalDivider(modifier = Modifier.padding(start = 54.dp, end = 16.dp), thickness = 0.6.dp, color = palette.border.copy(alpha = 0.5f))
              SettingsListItem(
                icon = Icons.Outlined.SupportAgent,
                iconTint = palette.textPrimary,
                title = "Help & support tickets",
                subtitle = "Direct help desk with NR Next team",
                onClick = { activeSubpage = SettingsSubpage.SUPPORT_TICKETS }
              )
              HorizontalDivider(modifier = Modifier.padding(start = 54.dp, end = 16.dp), thickness = 0.6.dp, color = palette.border.copy(alpha = 0.5f))
              SettingsListItem(
                icon = Icons.Outlined.Info,
                iconTint = palette.textPrimary,
                title = "About VYBE",
                subtitle = "Version ${GitHubUpdater.INSTALLED_VERSION} • Product of NR Next",
                onClick = { activeSubpage = SettingsSubpage.ABOUT },
                testTag = "settings_about_vybe_item"
              )
            }
            HorizontalDivider(thickness = 0.6.dp, color = palette.border.copy(alpha = 0.7f))
          }

          if (adminIdentity.isAdmin || currentUser?.isAdmin == true) {
            item {
              SettingsSectionHeader("Administration")
            }
            item {
              SettingsListItem(
                icon = Icons.Outlined.AdminPanelSettings,
                iconTint = palette.textPrimary,
                title = "VYBE Command Center",
                subtitle = "Moderation queues, badges, support desk & platform controls",
                onClick = { viewModel.navigateTo(Screen.ADMIN_CONSOLE) },
                testTag = "settings_admin_console_item"
              )
              HorizontalDivider(thickness = 0.6.dp, color = palette.border.copy(alpha = 0.7f))
            }
          }

          // Section: Login / Account Actions
          item {
            SettingsSectionHeader("Login")
          }

          item {
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 52.dp)
                  .clickable { viewModel.logout() }
                  .padding(horizontal = 16.dp, vertical = 12.dp)
                  .testTag("logout_button"),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(16.dp))
                Text("Log out", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = palette.textPrimary)
              }

              HorizontalDivider(modifier = Modifier.padding(start = 54.dp, end = 16.dp), thickness = 0.6.dp, color = palette.border.copy(alpha = 0.5f))

              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 52.dp)
                  .clickable { showDeactivateModal = true }
                  .padding(horizontal = 16.dp, vertical = 12.dp)
                  .testTag("deactivate_button"),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = palette.danger, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(16.dp))
                Text("Deactivate or delete account", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = palette.danger)
              }
            }
          }
        }
      }

      // SUBPAGE: ACCOUNT CENTER
      SettingsSubpage.ACCOUNT_CENTER -> {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .navigationBarsPadding()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          item {
            Text(
              text = "Manage your identity, personal details, unique User ID, and active sessions.",
              fontSize = 13.sp,
              color = palette.textSecondary
            )
          }

          item {
            HorizontalDivider(thickness = 0.6.dp, color = palette.border)
            Spacer(modifier = Modifier.height(14.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
              Text(
                "Personal & Identity Information",
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = palette.textPrimary
              )
              Spacer(modifier = Modifier.height(12.dp))

              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                  value = editFirstName,
                  onValueChange = { editFirstName = it },
                  label = { Text("First Name") },
                  singleLine = true,
                  shape = RoundedCornerShape(VybeTokens.Radius.md),
                  colors = fieldColors,
                  modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                  value = editLastName,
                  onValueChange = { editLastName = it },
                  label = { Text("Last Name") },
                  singleLine = true,
                  shape = RoundedCornerShape(VybeTokens.Radius.md),
                  colors = fieldColors,
                  modifier = Modifier.weight(1f)
                )
              }

              Spacer(modifier = Modifier.height(12.dp))

              OutlinedTextField(
                value = editUserId,
                onValueChange = {
                  editUserId = it
                  val (available, msg) = viewModel.checkUserIdAvailability(it)
                  isUserIdAvailable = available
                  userIdCheckStatus = msg
                },
                label = { Text("Unique User ID (@username)") },
                leadingIcon = { Text("@", fontWeight = FontWeight.Bold, color = palette.accent) },
                supportingText = {
                  if (userIdCheckStatus != null) {
                    Text(
                      text = userIdCheckStatus ?: "",
                      color = if (isUserIdAvailable) palette.success else palette.danger,
                      fontWeight = FontWeight.SemiBold
                    )
                  }
                },
                singleLine = true,
                shape = RoundedCornerShape(VybeTokens.Radius.md),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
              )

              Spacer(modifier = Modifier.height(12.dp))

              VybePrimaryButton(
                text = "Save Identity Changes",
                onClick = {
                  if (isUserIdAvailable && editUserId.isNotBlank()) {
                    viewModel.updateAccountProfile(
                      firstName = editFirstName,
                      lastName = editLastName,
                      requestedUserId = editUserId,
                      email = currentUser?.email.orEmpty(),
                      phone = currentUser?.phone.orEmpty(),
                      bio = currentUser?.bio.orEmpty(),
                      avatarUrl = currentUser?.avatarUrl,
                      profileVideoUrl = currentUser?.profileVideoUrl,
                      coverUrl = currentUser?.coverUrl
                    )
                    profileSaveStatus = "Account identity updated across devices."
                  }
                },
                modifier = Modifier.fillMaxWidth()
              )

              if (profileSaveStatus != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = profileSaveStatus ?: "",
                  color = palette.success,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold
                )
              }
            }
          }

          item {
            HorizontalDivider(thickness = 0.6.dp, color = palette.border)
            Spacer(modifier = Modifier.height(14.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
              Text(
                "Active Logged-in Sessions",
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = palette.textPrimary
              )
              Spacer(modifier = Modifier.height(8.dp))
              deviceSessions.forEach { session ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(session.deviceModel, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = palette.textPrimary)
                    Text(
                      "${session.platform} • ${session.locationApprox} • ${session.lastActiveTimestamp}",
                      fontSize = 11.sp,
                      color = palette.textSecondary
                    )
                  }
                  if (session.isCurrent) {
                    Surface(
                      color = palette.success.copy(alpha = 0.16f),
                      shape = RoundedCornerShape(VybeTokens.Radius.xs)
                    ) {
                      Text(
                        "This Device",
                        color = palette.success,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  } else {
                    TextButton(onClick = { viewModel.logoutDevice(session.id) }) {
                      Text("Log Out", color = palette.danger, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                  }
                }
              }
            }
          }
        }
      }

      // SUBPAGE: SAVED
      SettingsSubpage.SAVED -> {
        val savedPosts = posts.filter { it.isSaved }
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .navigationBarsPadding()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          if (savedPosts.isEmpty()) {
            item {
              VybeEmptyState(
                icon = Icons.Outlined.BookmarkBorder,
                title = "No saved items yet",
                subtitle = "Tap the bookmark icon on any post or reel to organize it here."
              )
            }
          } else {
            items(savedPosts, key = { it.id }) { post ->
              Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  VybeAvatar(user = post.author, size = 40.dp)
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(post.author.displayName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = palette.textPrimary)
                    Text(
                      post.caption.ifBlank { post.mediaType.name },
                      maxLines = 1,
                      fontSize = 12.sp,
                      color = palette.textSecondary
                    )
                  }
                  IconButton(
                    onClick = { viewModel.toggleSave(post.id) },
                    modifier = Modifier.size(48.dp)
                  ) {
                    Icon(Icons.Default.BookmarkRemove, contentDescription = "Remove", tint = palette.danger)
                  }
                }
                HorizontalDivider(thickness = 0.6.dp, color = palette.border)
              }
            }
          }
        }
      }

      // SUBPAGE: ARCHIVE
      SettingsSubpage.ARCHIVE -> {
        val archivedPosts = posts.filter { it.isArchived && it.author.id == currentUser?.id }
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .navigationBarsPadding()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          item {
            Text(
              "Archived posts are hidden from your profile and feed. You can restore them anytime.",
              fontSize = 12.sp,
              color = palette.textSecondary
            )
          }
          if (archivedPosts.isEmpty()) {
            item {
              VybeEmptyState(
                icon = Icons.Outlined.Inventory2,
                title = "Archive is empty",
                subtitle = "Posts you archive from your profile will appear here."
              )
            }
          } else {
            items(archivedPosts, key = { it.id }) { post ->
              Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(post.caption.ifBlank { "Media Post" }, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = palette.textPrimary)
                    Text("Archived • ${post.timestamp}", fontSize = 11.sp, color = palette.textSecondary)
                  }
                  VybePrimaryButton(
                    text = "Restore",
                    onClick = { viewModel.restoreArchivedPost(post.id) }
                  )
                }
                HorizontalDivider(thickness = 0.6.dp, color = palette.border)
              }
            }
          }
        }
      }

      // SUBPAGE: YOUR ACTIVITY
      SettingsSubpage.YOUR_ACTIVITY -> {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .navigationBarsPadding()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          item {
            Text(
              "Audit trail of your posts, reactions, comments, and time capsules.",
              fontSize = 12.sp,
              color = palette.textSecondary
            )
          }
          if (activities.isEmpty()) {
            item {
              VybeEmptyState(
                icon = Icons.Outlined.History,
                title = "No recent activity yet",
                subtitle = "Your posts, reactions, and milestones will appear here."
              )
            }
          } else {
            items(activities) { act ->
              Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Icon(
                    imageVector = when (act.type) {
                      "POST_CREATED" -> Icons.Default.PostAdd
                      "REACTION_GIVEN" -> Icons.Default.Favorite
                      "CAPSULE_SEALED" -> Icons.Default.LockClock
                      else -> Icons.Default.ChatBubbleOutline
                    },
                    contentDescription = null,
                    tint = palette.accent
                  )
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(act.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = palette.textPrimary)
                    Text(act.details, fontSize = 11.sp, color = palette.textSecondary)
                  }
                  Text(act.timestamp, fontSize = 10.sp, color = palette.textMuted)
                }
                HorizontalDivider(thickness = 0.6.dp, color = palette.border)
              }
            }
          }
        }
      }

      // SUBPAGE: NOTIFICATIONS
      SettingsSubpage.NOTIFICATIONS -> {
        var pDm by remember(notifPrefs) { mutableStateOf(notifPrefs.pushDirectMessages) }
        var pReact by remember(notifPrefs) { mutableStateOf(notifPrefs.pushPostReactions) }
        var pCapsule by remember(notifPrefs) { mutableStateOf(notifPrefs.pushTimeCapsuleUnlocks) }
        var pCrossed by remember(notifPrefs) { mutableStateOf(notifPrefs.pushCrossedPathsRequests) }
        val localCtx = LocalContext.current
        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        var osNotifEnabled by remember {
          mutableStateOf(com.example.notifications.VybeNotificationHelper.arePhoneNotificationsEnabled(localCtx))
        }
        val settingsPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
          androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
        ) { granted ->
          osNotifEnabled = com.example.notifications.VybeNotificationHelper.arePhoneNotificationsEnabled(localCtx)
          if (!granted) {
            com.example.notifications.VybeNotificationHelper.openSystemNotificationSettings(localCtx)
          }
        }
        DisposableEffect(lifecycleOwner) {
          val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
              osNotifEnabled = com.example.notifications.VybeNotificationHelper.arePhoneNotificationsEnabled(localCtx)
            }
          }
          lifecycleOwner.lifecycle.addObserver(obs)
          onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
        }

        fun persistPrefs(
          dm: Boolean = pDm,
          react: Boolean = pReact,
          capsule: Boolean = pCapsule,
          crossed: Boolean = pCrossed
        ) {
          viewModel.updateNotificationPreferences(
            notifPrefs.copy(
              pushDirectMessages = dm,
              pushPostReactions = react,
              pushComments = react,
              pushTimeCapsuleUnlocks = capsule,
              pushCrossedPathsRequests = crossed
            )
          )
        }

        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .navigationBarsPadding()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Phone System Notifications", fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = palette.textPrimary)
                Text(
                  text = if (osNotifEnabled) "Active — Heads-up banners, sound & lockscreen enabled" else "Blocked — Enable in Android settings to receive phone alerts",
                  fontSize = 12.sp,
                  color = if (osNotifEnabled) palette.success else palette.danger
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  VybeSecondaryButton(
                    text = if (osNotifEnabled) "Phone Settings" else "Enable Alerts",
                    testTag = "open_system_notif_settings_button",
                    onClick = {
                      if (
                        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                        androidx.core.content.ContextCompat.checkSelfPermission(
                          localCtx,
                          android.Manifest.permission.POST_NOTIFICATIONS
                        ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                      ) {
                        settingsPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                      } else {
                        com.example.notifications.VybeNotificationHelper.openSystemNotificationSettings(localCtx)
                      }
                    },
                    modifier = Modifier.weight(1f)
                  )
                  VybePrimaryButton(
                    text = "Test Alert",
                    testTag = "send_test_phone_notif_button",
                    onClick = {
                      val ok = viewModel.sendTestPhoneNotification()
                      if (ok) {
                        viewModel.postBannerMessage("Test notification sent to your phone's notification shade!")
                      } else {
                        com.example.notifications.VybeNotificationHelper.openSystemNotificationSettings(localCtx)
                      }
                    },
                    modifier = Modifier.weight(1f)
                  )
                }
            }
          }
          item {
            HorizontalDivider(thickness = 0.6.dp, color = palette.border)
            Spacer(modifier = Modifier.height(14.dp))
            val isReg = diagState.registrationStatus.equals("REGISTERED", ignoreCase = true)
            val isFail = diagState.registrationStatus.equals("FAILED", ignoreCase = true)
            val isPend = diagState.registrationStatus.equals("PENDING", ignoreCase = true) || diagState.isSyncing
            val badgeColor = when {
              isReg -> palette.success
              isPend -> palette.warning
              isFail -> palette.danger
              else -> palette.textSecondary
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(imageVector = Icons.Default.CloudQueue, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                    Text("Device FCM Registration", fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = palette.textPrimary)
                  }
                  Surface(
                    shape = RoundedCornerShape(VybeTokens.Radius.pill),
                    color = badgeColor.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f))
                  ) {
                    Text(
                      text = diagState.registrationStatus,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      color = badgeColor,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                  }
                }

                Text(
                  text = "FCM Token: ${diagState.fcmTokenMasked} • Supabase: ${if (diagState.supabaseAuthenticated) "Authenticated" else "Pending"}",
                  fontSize = 12.sp,
                  color = palette.textSecondary
                )

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  VybeSecondaryButton(
                    text = "Sync Token",
                    enabled = !diagState.isSyncing,
                    testTag = "settings_sync_fcm_token_button",
                    onClick = { viewModel.retryDeviceTokenRegistration() },
                    modifier = Modifier.weight(1f)
                  )
                  VybePrimaryButton(
                    text = "Diagnostics",
                    testTag = "settings_open_fcm_diag_button",
                    onClick = { viewModel.navigateTo(Screen.NOTIFICATION_DIAGNOSTICS) },
                    modifier = Modifier.weight(1f)
                  )
                }
            }
          }
          item {
            HorizontalDivider(thickness = 0.6.dp, color = palette.border)
            Spacer(modifier = Modifier.height(10.dp))
            Text("Configure in-app and push notification alerts:", fontSize = 13.sp, color = palette.textSecondary)
          }
          item {
            Column(modifier = Modifier.fillMaxWidth()) {
              NotificationSwitchRow("Direct Messages & Calls", pDm) {
                pDm = it; persistPrefs(dm = it)
              }
              HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = palette.border)
              NotificationSwitchRow("Likes, Reactions & Comments", pReact) {
                pReact = it; persistPrefs(react = it)
              }
              HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = palette.border)
              NotificationSwitchRow("Time Capsule Unlock Alerts", pCapsule) {
                pCapsule = it; persistPrefs(capsule = it)
              }
              HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = palette.border)
              NotificationSwitchRow("Crossed Paths Handshakes", pCrossed) {
                pCrossed = it; persistPrefs(crossed = it)
              }
            }
          }
        }
      }

      // SUBPAGE: TIME MANAGEMENT
      SettingsSubpage.TIME_MANAGEMENT -> {
        var breakEnabled by remember { mutableStateOf(timeStats.isBreakReminderEnabled) }
        var breakMinutes by remember { mutableIntStateOf(timeStats.breakReminderMinutes) }

        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .navigationBarsPadding()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          item {
            Column(modifier = Modifier.fillMaxWidth()) {
              Text("Your Screen Time", fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.textPrimary)
              Spacer(modifier = Modifier.height(12.dp))
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                  Text("${timeStats.todayUsageMinutes}m", fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = palette.accent)
                  Text("Today's Usage", fontSize = 11.sp, color = palette.textSecondary)
                }
                Column {
                  Text("${timeStats.dailyAverageMinutes}m", fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = palette.accentSecondary)
                  Text("Daily Average", fontSize = 11.sp, color = palette.textSecondary)
                }
                Column {
                  Text("${timeStats.weeklyTotalHours}h", fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = VybeBrandMagenta)
                  Text("This Week", fontSize = 11.sp, color = palette.textSecondary)
                }
              }
            }
          }

          item {
            HorizontalDivider(thickness = 0.6.dp, color = palette.border)
            Spacer(modifier = Modifier.height(14.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
              Text("Break Reminders", fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = palette.textPrimary)
              Spacer(modifier = Modifier.height(6.dp))
              Text("Schedule a gentle reminder to step away from the screen.", fontSize = 12.sp, color = palette.textSecondary)
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text("Remind me after $breakMinutes minutes", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = palette.textPrimary)
                Switch(
                  checked = breakEnabled,
                  onCheckedChange = {
                    breakEnabled = it
                    viewModel.updateTimeManagement(breakMinutes, it)
                  }
                )
              }
            }
          }
        }
      }

      // SUBPAGE: PRIVACY, DATA & SAFETY
      SettingsSubpage.HELP -> {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .navigationBarsPadding()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          item {
            Column(modifier = Modifier.fillMaxWidth()) {
              Text("VYBE Community Standards & Safety", fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.textPrimary)
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = "1. 16+ Community Gate:\nVYBE requires all members to be aged 16 or older.\n\n2. Real-World Crossed Paths Consent:\nCrossed Paths never exposes continuous GPS tracks. Both parties must mutually accept before messaging.\n\n3. Live UNLOAD Rooms:\nLive listening spaces stream in real time without server-side audio recording.\n\n4. UNFILTERED Authenticity:\nBeauty filters and vanity counters are omitted in UNFILTERED spaces.",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = palette.textSecondary
              )
            }
          }

          item {
            HorizontalDivider(thickness = 0.6.dp, color = palette.border)
            Spacer(modifier = Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Data Storage, Access Security & Deletion Policy", fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.textPrimary)
              Text(
                text = "• Cloud Storage Architecture: Profile records, posts, comments, stories, story views, VYBE Matches, social graph edges, notifications, and messages are stored in Supabase PostgreSQL with Row Level Security (RLS) enforced per authenticated user JWT. Uploaded media files are stored in dedicated Supabase Storage buckets ('avatars', 'posts', 'stories', and 'chat-media').\n\n" +
                  "• Private Content & Signed URLs: Private account posts/stories, VYBE Matches stories, and chat attachments use restricted Storage buckets and time-limited signed URLs so unauthorized users cannot bypass privacy rules via direct API requests.\n\n" +
                  "• Media & Record Deletion: Deleting a post or story removes the database row (cascading associated likes, comments, and view records) and requests deletion of the corresponding Supabase Storage object.\n\n" +
                  "• Retention, CDN & Backup Transparency: While deleted content is immediately removed from active VYBE feeds and primary Storage buckets, copies may temporarily persist in edge CDN caches until cache TTL expiration, in recipient device memory/image caches if already viewed, or in encrypted Supabase point-in-time recovery database backups until standard cloud backup rotation completes.",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = palette.textSecondary
              )
            }
          }
        }
      }

      // SUBPAGE: SUPPORT TICKETS & MODERATION APPEALS
      SettingsSubpage.SUPPORT_TICKETS -> {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .navigationBarsPadding()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              FilterChip(
                selected = supportSubTab == "TICKETS",
                onClick = { supportSubTab = "TICKETS" },
                label = { Text("Tickets (${supportTickets.size})") },
                modifier = Modifier.testTag("support_subtab_tickets")
              )
              FilterChip(
                selected = supportSubTab == "APPEALS",
                onClick = { supportSubTab = "APPEALS" },
                label = { Text("Appeals (${moderationAppeals.size})") },
                modifier = Modifier.testTag("support_subtab_appeals")
              )
              Spacer(modifier = Modifier.weight(1f))
              VybePrimaryButton(
                text = if (supportSubTab == "APPEALS") "+ Appeal" else "+ New Ticket",
                onClick = {
                  if (supportSubTab == "APPEALS") showAppealDialog = true else showTicketDialog = true
                },
                modifier = Modifier.testTag("support_new_action_btn")
              )
            }
          }

          if (!supportStatusBanner.isNullOrBlank()) {
            item {
              Surface(
                color = palette.accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(VybeTokens.Radius.sm),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(supportStatusBanner!!, fontSize = 12.sp, color = palette.textPrimary, modifier = Modifier.weight(1f))
                  TextButton(onClick = { supportStatusBanner = null }) {
                    Text("OK", color = palette.accent, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }

          if (supportSubTab == "TICKETS") {
            if (supportTickets.isEmpty()) {
              item {
                VybeEmptyState(
                  icon = Icons.Outlined.SupportAgent,
                  title = "No support tickets",
                  subtitle = "Need assistance? Open a direct ticket with the NR Next support team.",
                  actionLabel = "Open Ticket",
                  onAction = { showTicketDialog = true }
                )
              }
            } else {
              items(supportTickets, key = { it.id }) { ticket ->
                var replyDraft by remember(ticket.id) { mutableStateOf("") }
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(ticket.subject, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = palette.textPrimary)
                      Text("${ticket.category} • ${ticket.priority} • ${ticket.createdAt}", fontSize = 10.sp, color = palette.textMuted)
                    }
                    val statusTint = when (ticket.status.uppercase()) {
                      "RESOLVED", "CLOSED" -> palette.success
                      "IN_PROGRESS", "WAITING_USER" -> palette.warning
                      else -> palette.accent
                    }
                    Surface(
                      color = statusTint.copy(alpha = 0.16f),
                      shape = RoundedCornerShape(VybeTokens.Radius.xs)
                    ) {
                      Text(
                        text = ticket.status,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusTint,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(ticket.message, fontSize = 12.sp, color = palette.textSecondary)

                  if (ticket.messages.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                      ticket.messages.forEach { msg ->
                        Surface(
                          color = if (msg.isStaffReply) palette.accent.copy(alpha = 0.12f) else palette.elevated,
                          shape = RoundedCornerShape(VybeTokens.Radius.sm),
                          modifier = Modifier.fillMaxWidth()
                        ) {
                          Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                              text = if (msg.isStaffReply) "NR Next Safety Support" else "You",
                              fontWeight = FontWeight.Bold,
                              fontSize = 11.sp,
                              color = if (msg.isStaffReply) palette.accentSecondary else palette.textPrimary
                            )
                            Text(msg.message, fontSize = 11.sp, color = palette.textPrimary)
                          }
                        }
                      }
                    }
                  } else if (!ticket.agentResponse.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                      color = palette.elevated,
                      shape = RoundedCornerShape(VybeTokens.Radius.sm),
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      Column(modifier = Modifier.padding(10.dp)) {
                        Text("NR Next Safety Support:", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = palette.accentSecondary)
                        Text(ticket.agentResponse, fontSize = 11.sp, color = palette.textPrimary)
                      }
                    }
                  }

                  if (!ticket.status.equals("CLOSED", ignoreCase = true) && !ticket.status.equals("RESOLVED", ignoreCase = true)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      OutlinedTextField(
                        value = replyDraft,
                        onValueChange = { replyDraft = it },
                        placeholder = { Text("Add a follow-up message...", fontSize = 12.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        shape = RoundedCornerShape(VybeTokens.Radius.sm),
                        modifier = Modifier
                          .weight(1f)
                          .testTag("ticket_reply_input_${ticket.id}")
                      )
                      Button(
                        onClick = {
                          val text = replyDraft.trim()
                          if (text.isNotBlank()) {
                            viewModel.replySupportTicket(ticket.id, text, isStaffReply = false) { _, msg ->
                              supportStatusBanner = msg
                            }
                            replyDraft = ""
                          }
                        },
                        enabled = replyDraft.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                          containerColor = palette.accent,
                          contentColor = com.example.ui.components.contrastingContentColor(palette.accent)
                        ),
                        modifier = Modifier
                          .defaultMinSize(minHeight = 48.dp)
                          .testTag("ticket_reply_send_${ticket.id}")
                      ) {
                        Text("Reply", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                      }
                    }
                  }

                  Spacer(modifier = Modifier.height(10.dp))
                  HorizontalDivider(thickness = 0.6.dp, color = palette.border)
                }
              }
            }
          } else {
            if (moderationAppeals.isEmpty()) {
              item {
                VybeEmptyState(
                  icon = Icons.Outlined.Gavel,
                  title = "No moderation appeals",
                  subtitle = "Believe an action was taken in error? Submit an appeal for Trust & Safety review.",
                  actionLabel = "Submit Appeal",
                  onAction = { showAppealDialog = true }
                )
              }
            } else {
              items(moderationAppeals, key = { it.id }) { appeal ->
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text("${appeal.targetType} Appeal", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = palette.textPrimary)
                    val tint = when (appeal.status.uppercase()) {
                      "APPROVED" -> palette.success
                      "REJECTED" -> palette.danger
                      else -> palette.warning
                    }
                    Surface(color = tint.copy(alpha = 0.16f), shape = RoundedCornerShape(VybeTokens.Radius.xs)) {
                      Text(
                        text = appeal.status,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = tint,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(appeal.reason, fontSize = 12.sp, color = palette.textSecondary)
                  if (!appeal.decisionNotes.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Reviewer decision: ${appeal.decisionNotes}", fontSize = 11.sp, color = palette.accentSecondary)
                  }
                  Spacer(modifier = Modifier.height(10.dp))
                  HorizontalDivider(thickness = 0.6.dp, color = palette.border)
                }
              }
            }
          }
        }
      }

      // SUBPAGE: DESIGNATED SINGLE CHECK FOR UPDATES SCREEN
      SettingsSubpage.CHECK_FOR_UPDATES -> {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .navigationBarsPadding()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
          item {
            GitHubUpdateSectionCard(isOnline = isOnline)
          }
        }
      }

      // SUBPAGE: ABOUT VYBE
      SettingsSubpage.ABOUT -> {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
          item {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
              modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(VybeTokens.Radius.xl))
            ) {
              Image(
                painter = painterResource(id = R.drawable.vybe_app_icon_clean),
                contentDescription = "VYBE Logo",
                modifier = Modifier.fillMaxSize()
              )
            }

            Spacer(modifier = Modifier.height(14.dp))
            com.example.ui.components.VybeStylizedWordmark(
              height = 22.dp,
              color = palette.textPrimary,
              letterSpacingRatio = 0.54f
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              "Version ${GitHubUpdater.INSTALLED_VERSION}",
              fontSize = 12.sp,
              color = palette.textSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "VYBE BY NR NEXT",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = palette.accentSecondary,
              letterSpacing = 1.4.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier
                .size(width = 54.dp, height = 3.dp)
                .clip(RoundedCornerShape(2.dp))
            ) {
              Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFF9933)))
              Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFFFFFF)))
              Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(0xFF138808)))
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "PROUDLY MADE IN INDIA",
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              color = palette.textSecondary,
              letterSpacing = 1.sp
            )
          }

          item {
            HorizontalDivider(thickness = 0.6.dp, color = palette.border)
            Spacer(modifier = Modifier.height(14.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
              Text(
                text = "BORN IN INDIA. BUILT FOR THE WORLD.",
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = palette.accent
              )
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = "VYBE is an original next-generation social networking ecosystem combining expressive feeds, mood-aligned spaces, authentic circles, personal and professional growth journeys, and privacy-first connections built by NR NEXT.",
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = palette.textSecondary
              )
            }
          }

          item {
            Text(
              text = "CONNECT. EXPRESS. GROW.",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
              color = palette.accentSecondary,
              letterSpacing = 1.5.sp
            )
            Spacer(modifier = Modifier.height(20.dp))
          }
        }
      }

      // SUBPAGE: STORAGE & CACHE RESET MANAGER
      SettingsSubpage.STORAGE_AND_CACHE -> {
        val localCtx = LocalContext.current
        var stats by remember {
          mutableStateOf(com.example.util.VybeCacheManager.getCacheStats(localCtx))
        }
        var cacheActionStatus by remember { mutableStateOf<String?>(null) }

        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .navigationBarsPadding()
            .padding(16.dp)
            .testTag("settings_cache_list"),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column {
                    Text(
                      "Disposable Cache Usage",
                      fontFamily = PlusJakartaSansFontFamily,
                      fontWeight = FontWeight.Bold,
                      fontSize = 15.sp,
                      color = palette.textPrimary
                    )
                    Text(
                      "Media3 Video Cap: ${formatCacheBytes(stats.videoCacheLimitBytes)}",
                      fontSize = 11.sp,
                      color = palette.textSecondary
                    )
                  }
                  Text(
                    text = formatCacheBytes(stats.totalDisposableBytes),
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    color = palette.accent
                  )
                }

                HorizontalDivider(color = palette.border)

                CacheStatRow("Image Cache (Coil Disk)", formatCacheBytes(stats.imageCacheBytes), palette.accent)
                CacheStatRow("Video Cache (Media3 LRU)", formatCacheBytes(stats.videoCacheBytes), palette.accentSecondary)
                CacheStatRow("Temporary Camera & Audio Files", formatCacheBytes(stats.tempCacheBytes), palette.warning)

                Spacer(modifier = Modifier.height(4.dp))
                Text("Video Disk Cache Cap", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  listOf(
                    250L * 1024L * 1024L to "250 MB",
                    500L * 1024L * 1024L to "500 MB",
                    1024L * 1024L * 1024L to "1 GB"
                  ).forEach { (limitBytes, label) ->
                    val selected = stats.videoCacheLimitBytes == limitBytes
                    Surface(
                      color = if (selected) palette.accent.copy(alpha = 0.18f) else palette.elevated,
                      shape = RoundedCornerShape(VybeTokens.Radius.sm),
                      border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                      modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(VybeTokens.Radius.sm))
                        .clickable {
                          com.example.util.VybeCacheManager.setVideoCacheLimitBytes(localCtx, limitBytes)
                          stats = com.example.util.VybeCacheManager.getCacheStats(localCtx)
                          cacheActionStatus = "Video cache limit set to $label."
                        }
                    ) {
                      Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(6.dp)) {
                        Text(
                          text = label,
                          fontSize = 12.sp,
                          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                          color = if (selected) palette.accent else palette.textPrimary
                        )
                      }
                    }
                  }
                }
              }
          }

          item {
            HorizontalDivider(thickness = 0.6.dp, color = palette.border)
            Spacer(modifier = Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                  "Cache Reset Controls",
                  fontFamily = PlusJakartaSansFontFamily,
                  fontWeight = FontWeight.Bold,
                  fontSize = 15.sp,
                  color = palette.textPrimary
                )
                Text(
                  "Clears only on-device disposable media caches and reinitializes caches safely. Your Supabase account, posts, messages, and cloud files are never modified.",
                  fontSize = 11.sp,
                  color = palette.textSecondary
                )

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  VybeSecondaryButton(
                    text = "Clear Images",
                    testTag = "clear_image_cache_button",
                    onClick = {
                      stats = com.example.util.VybeCacheManager.clearImageCache(localCtx)
                      cacheActionStatus = "Image disk & memory cache cleared."
                    },
                    modifier = Modifier.weight(1f)
                  )
                  VybeSecondaryButton(
                    text = "Clear Videos",
                    testTag = "clear_video_cache_button",
                    onClick = {
                      stats = com.example.util.VybeCacheManager.clearVideoCache(localCtx)
                      cacheActionStatus = "Media3 video cache cleared and reinitialized."
                    },
                    modifier = Modifier.weight(1f)
                  )
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  VybeSecondaryButton(
                    text = "Clear Temp Files",
                    testTag = "clear_temp_cache_button",
                    onClick = {
                      stats = com.example.util.VybeCacheManager.clearTempCache(localCtx)
                      cacheActionStatus = "Temporary camera & render cache cleared."
                    },
                    modifier = Modifier.weight(1f)
                  )
                  VybePrimaryButton(
                    text = "Clear All Cache",
                    testTag = "clear_all_cache_button",
                    onClick = {
                      stats = com.example.util.VybeCacheManager.clearAllDisposableCache(localCtx)
                      cacheActionStatus = "All disposable image, video & temp caches cleared."
                    },
                    modifier = Modifier.weight(1f)
                  )
                }

                if (cacheActionStatus != null) {
                  Surface(
                    color = palette.success.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(VybeTokens.Radius.sm),
                    border = BorderStroke(1.dp, palette.success.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Text(
                      text = cacheActionStatus ?: "",
                      fontSize = 12.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = palette.success,
                      modifier = Modifier.padding(10.dp)
                    )
                  }
                }
              }
          }
        }
      }
    }
  }

  if (showVybeMatchesDialog) {
    VybeMatchesManagerDialog(
      currentUserId = currentUser?.id.orEmpty(),
      allUsers = allUsers,
      selectedMatches = vybeMatches,
      onAddMatch = { viewModel.addVybeMatch(it) },
      onRemoveMatch = { viewModel.removeVybeMatch(it) },
      onDismiss = { showVybeMatchesDialog = false }
    )
  }

  if (showTicketDialog) {
    AlertDialog(
      onDismissRequest = { showTicketDialog = false },
      containerColor = palette.card,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textSecondary,
      shape = RoundedCornerShape(VybeTokens.Radius.xl),
      title = { Text("Open Support Ticket", fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Category", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("GENERAL", "ACCOUNT", "SAFETY", "BUG").forEach { cat ->
              FilterChip(
                selected = ticketCategory == cat,
                onClick = { ticketCategory = cat },
                label = { Text(cat, fontSize = 10.sp) }
              )
            }
          }
          Text("Priority", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("LOW", "NORMAL", "HIGH", "URGENT").forEach { prio ->
              FilterChip(
                selected = ticketPriority == prio,
                onClick = { ticketPriority = prio },
                label = { Text(prio, fontSize = 10.sp) }
              )
            }
          }
          OutlinedTextField(
            value = ticketSubject,
            onValueChange = { ticketSubject = it },
            label = { Text("Subject") },
            singleLine = true,
            shape = RoundedCornerShape(VybeTokens.Radius.md),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = ticketMessage,
            onValueChange = { ticketMessage = it },
            label = { Text("Description of your issue") },
            minLines = 3,
            shape = RoundedCornerShape(VybeTokens.Radius.md),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        VybePrimaryButton(
          text = "Submit Ticket",
          enabled = ticketSubject.isNotBlank() && ticketMessage.isNotBlank(),
          onClick = {
            if (ticketSubject.isNotBlank() && ticketMessage.isNotBlank()) {
              viewModel.submitSupportTicket(ticketCategory, ticketSubject, ticketMessage, ticketPriority) { _, msg ->
                supportStatusBanner = msg
              }
              ticketSubject = ""
              ticketMessage = ""
              showTicketDialog = false
            }
          }
        )
      },
      dismissButton = {
        TextButton(onClick = { showTicketDialog = false }) {
          Text("Cancel", color = palette.textSecondary)
        }
      }
    )
  }

  if (showAppealDialog) {
    AlertDialog(
      onDismissRequest = { showAppealDialog = false },
      containerColor = palette.card,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textSecondary,
      shape = RoundedCornerShape(VybeTokens.Radius.xl),
      title = { Text("Submit Moderation Appeal", fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Target Type", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("ACCOUNT", "POST", "CIRCLE", "COMMENT").forEach { tType ->
              FilterChip(
                selected = appealTargetType == tType,
                onClick = { appealTargetType = tType },
                label = { Text(tType, fontSize = 10.sp) }
              )
            }
          }
          if (appealTargetType != "ACCOUNT") {
            OutlinedTextField(
              value = appealTargetId,
              onValueChange = { appealTargetId = it },
              label = { Text("Post / Circle / Comment ID (optional)") },
              singleLine = true,
              shape = RoundedCornerShape(VybeTokens.Radius.md),
              colors = fieldColors,
              modifier = Modifier.fillMaxWidth()
            )
          }
          OutlinedTextField(
            value = appealReason,
            onValueChange = { appealReason = it },
            label = { Text("Why should this action be reviewed?") },
            minLines = 3,
            shape = RoundedCornerShape(VybeTokens.Radius.md),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = appealEvidenceUrl,
            onValueChange = { appealEvidenceUrl = it },
            label = { Text("Evidence URL (optional)") },
            singleLine = true,
            shape = RoundedCornerShape(VybeTokens.Radius.md),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        VybePrimaryButton(
          text = "Submit Appeal",
          enabled = appealReason.trim().length >= 8,
          onClick = {
            viewModel.submitModerationAppeal(
              targetType = appealTargetType,
              targetId = appealTargetId.ifBlank { currentUser?.id.orEmpty() },
              reason = appealReason,
              evidenceUrl = appealEvidenceUrl.ifBlank { null }
            ) { _, msg ->
              supportStatusBanner = msg
            }
            appealReason = ""
            appealTargetId = ""
            appealEvidenceUrl = ""
            showAppealDialog = false
          }
        )
      },
      dismissButton = {
        TextButton(onClick = { showAppealDialog = false }) {
          Text("Cancel", color = palette.textSecondary)
        }
      }
    )
  }

  if (showDeactivateModal) {
    AlertDialog(
      onDismissRequest = { showDeactivateModal = false },
      containerColor = palette.card,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textSecondary,
      shape = RoundedCornerShape(VybeTokens.Radius.xl),
      title = { Text("Deactivate VYBE Account?", fontFamily = PlusJakartaSansFontFamily, fontWeight = FontWeight.Bold) },
      text = {
        Text("Your profile, posts, and mood history will be hidden from other members. You can sign back in to restore access.")
      },
      confirmButton = {
        VybePrimaryButton(
          text = "Confirm Deactivation",
          containerColor = palette.danger,
          onClick = {
            viewModel.deactivateAccount()
            showDeactivateModal = false
          }
        )
      },
      dismissButton = {
        TextButton(onClick = { showDeactivateModal = false }) {
          Text("Cancel", color = palette.textSecondary)
        }
      }
    )
  }
}

@Composable
private fun SettingsSectionHeader(title: String) {
  val palette = LocalVybePalette.current
  Text(
    text = title,
    fontFamily = InterFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 12.sp,
    color = palette.textMuted,
    letterSpacing = 0.3.sp,
    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
  )
}

@Composable
private fun NotificationSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit
) {
  val palette = LocalVybePalette.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = palette.textPrimary)
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
fun SettingsListItem(
  icon: ImageVector,
  iconTint: Color,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  testTag: String? = null
) {
  val palette = LocalVybePalette.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 52.dp)
      .clickable { onClick() }
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
    Spacer(modifier = Modifier.width(16.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = palette.textPrimary)
      if (subtitle.isNotBlank()) {
        Text(subtitle, fontSize = 12.sp, color = palette.textSecondary)
      }
    }
    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(20.dp))
  }
}

@Composable
private fun CacheStatRow(label: String, value: String, accentColor: Color) {
  val palette = LocalVybePalette.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(label, fontSize = 12.sp, color = palette.textSecondary)
    Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accentColor)
  }
}

private fun formatCacheBytes(bytes: Long): String {
  val safe = bytes.coerceAtLeast(0L)
  return when {
    safe >= 1024L * 1024L * 1024L -> String.format("%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
    safe >= 1024L * 1024L -> String.format("%.1f MB", safe / (1024.0 * 1024.0))
    safe >= 1024L -> "${safe / 1024L} KB"
    else -> "$safe B"
  }
}
