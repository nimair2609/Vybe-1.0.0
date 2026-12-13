package com.example

import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import com.example.notifications.VybeFirebaseMessagingService
import com.example.notifications.VybeNotificationHelper
import com.example.data.session.SessionManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AppThemeMode
import com.example.data.repository.VybeRepository
import com.example.notifications.RealtimeInAppBannerEvent
import com.example.ui.MainTab
import com.example.ui.Screen
import com.example.ui.VybeViewModel
import com.example.ui.components.IncomingCallBanner
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.PostShareBottomSheet
import com.example.ui.components.RealtimeNotificationBanner
import com.example.ui.components.SharedPostDetailDialog
import com.example.ui.components.UploadStatusBanner
import com.example.ui.screens.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.example.ui.components.contrastingContentColor
import com.example.ui.theme.VybeTheme
import com.example.util.FeedAudioController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

  private val pendingDeepLinkUri = MutableStateFlow<Uri?>(null)
  private val pendingNotificationPayload = MutableStateFlow<Bundle?>(null)
  private var activeViewModel: VybeViewModel? = null

  private fun checkAndRegisterDeviceToken() {
    try {
      val session = SessionManager.getInstance(applicationContext)
      val userId = session.userId
      VybeFirebaseMessagingService.subscribeStandardTopics(userId)

      com.google.firebase.messaging.FirebaseMessaging.getInstance().token
        .addOnCompleteListener { task ->
          if (task.isSuccessful) {
            val token = task.result
            if (!token.isNullOrBlank()) {
              session.saveFcmToken(token)
              val cleanUserId = session.userId
              if (session.isLoggedIn && !cleanUserId.isNullOrBlank()) {
                val needed = session.isRegistrationNeeded(cleanUserId, token)
                if (needed) {
                  Log.i("MainActivity", "[FCM] Registration required on startup/resume: user=$cleanUserId, token=${com.example.data.remote.maskToken(token)}")
                  VybeRepository.get().syncDeviceFcmToken(cleanUserId, token)
                } else {
                  Log.d("MainActivity", "[FCM] Device token is fresh and already registered: user=$cleanUserId")
                }
              }
            }
          } else {
            Log.w("MainActivity", "[FCM] Token fetch error: ${task.exception?.message}")
          }
          try {
            VybeRepository.get().refreshDeviceNotificationDiagnostics()
          } catch (_: Exception) {}
        }
    } catch (e: Exception) {
      Log.w("MainActivity", "[FCM] checkAndRegisterDeviceToken notice: ${e.message}")
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      splashScreen.setOnExitAnimationListener { splashScreenView ->
        splashScreenView.remove()
      }
    }
    try {
      coil.Coil.setImageLoader(com.example.util.VybeCacheManager.getImageLoader(applicationContext))
    } catch (e: Throwable) {
      Log.w("MainActivity", "Coil initialization notice: ${e.message}")
    }
    try {
      VybeRepository.getInstance().initSession(applicationContext)
    } catch (e: Throwable) {
      Log.e("MainActivity", "Session initialization recovery: ${e.message}", e)
    }
    try {
      VybeNotificationHelper.initNotificationChannels(this)
    } catch (e: Throwable) {
      Log.w("MainActivity", "Notification channel initialization notice: ${e.message}")
    }

    intent?.data?.let { uri ->
      Log.i("MainActivity", "Initial deep link URI: $uri")
      pendingDeepLinkUri.value = uri
    }
    intent?.extras?.let { extras ->
      if (
        extras.containsKey("destination") ||
        extras.containsKey("target_id") ||
        extras.containsKey("conversation_id") ||
        extras.containsKey("notification_id") ||
        extras.containsKey("type") ||
        extras.containsKey("event_key") ||
        extras.containsKey("google.message_id")
      ) {
        pendingNotificationPayload.value = extras
      }
    }

    checkAndRegisterDeviceToken()

    enableEdgeToEdge()
    setContent {
      val viewModel: VybeViewModel = viewModel()
      activeViewModel = viewModel
      val incomingUri by pendingDeepLinkUri.collectAsState()
      val incomingNotification by pendingNotificationPayload.collectAsState()
      val currentScreenForPerm by viewModel.currentScreen.collectAsState()
      val selectedConversation by viewModel.selectedConversation.collectAsState()

      LaunchedEffect(currentScreenForPerm, selectedConversation?.id) {
        val openConvId = if (currentScreenForPerm == Screen.CHAT_DETAIL) selectedConversation?.id else null
        VybeNotificationHelper.activeOpenConversationId = openConvId
        if (!openConvId.isNullOrBlank()) {
          VybeNotificationHelper.clearConversationNotifications(this@MainActivity, openConvId)
        }
      }

      // Prompt for Android 13+ runtime notification permission once splash completes
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
          androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
        ) { isGranted ->
          Log.d("MainActivity", "POST_NOTIFICATIONS granted: $isGranted")
          try {
            VybeRepository.get().refreshDeviceNotificationDiagnostics()
          } catch (_: Exception) {}
        }
        LaunchedEffect(currentScreenForPerm != Screen.SPLASH) {
          if (
            currentScreenForPerm != Screen.SPLASH &&
            androidx.core.content.ContextCompat.checkSelfPermission(
              this@MainActivity,
              android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
          ) {
            permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
          }
        }
      }

      LaunchedEffect(incomingUri) {
        val uri = incomingUri ?: return@LaunchedEffect
        viewModel.handleIncomingAuthUri(uri)
        pendingDeepLinkUri.value = null
      }

      LaunchedEffect(incomingNotification) {
        val extras = incomingNotification ?: return@LaunchedEffect
        viewModel.handleNotificationPayload(extras)
        pendingNotificationPayload.value = null
      }

      val themeMode by viewModel.themeMode.collectAsState()
      val experienceMode by viewModel.experienceMode.collectAsState()
      val systemInDark = isSystemInDarkTheme()
      val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemInDark
      }

      val currentScreen by viewModel.currentScreen.collectAsState()
      val selectedTab by viewModel.selectedTab.collectAsState()
      val isOnline by viewModel.isOnline.collectAsState()
      val uploadStatus by viewModel.uploadStatus.collectAsState()
      val activeCall by viewModel.activeCall.collectAsState()
      val bannerMsg by viewModel.uiBannerMessage.collectAsState()
      val availableUpdate by viewModel.availableAppUpdate.collectAsState()
      val sharingPost by viewModel.sharingPost.collectAsState()
      val platformConfig by viewModel.platformConfig.collectAsState()
      val currentUser by viewModel.currentUser.collectAsState()
      val adminIdentity by viewModel.adminIdentity.collectAsState()
      val uriHandler = LocalUriHandler.current
      var activeRealtimeBanner by remember { mutableStateOf<RealtimeInAppBannerEvent?>(null) }

      LaunchedEffect(Unit) {
        viewModel.checkForAppUpdateInBackground(applicationContext)
      }

      LaunchedEffect(Unit) {
        viewModel.inAppRealtimeBannerEvents.collect { incomingEvent ->
          activeRealtimeBanner = incomingEvent
        }
      }

      LaunchedEffect(activeRealtimeBanner?.eventKey) {
        if (activeRealtimeBanner != null) {
          delay(4500)
          activeRealtimeBanner = null
        }
      }

      LaunchedEffect(bannerMsg) {
        if (!bannerMsg.isNullOrBlank()) {
          delay(4500)
          viewModel.consumeBannerMessage()
        }
      }

      LaunchedEffect(currentScreen, selectedTab) {
        val isFeedMain = currentScreen == Screen.MAIN && selectedTab == MainTab.FEED
        val isMediaPlaybackScreen = isFeedMain ||
          currentScreen == Screen.STORY_VIEWER ||
          currentScreen == Screen.MUSIC_TRACK_DETAIL ||
          currentScreen == Screen.LIVE_STUDIO

        volumeControlStream = when {
          isMediaPlaybackScreen -> AudioManager.STREAM_MUSIC
          currentScreen == Screen.CALL_SCREEN || currentScreen == Screen.UNLOAD_VIEW -> AudioManager.STREAM_VOICE_CALL
          else -> AudioManager.USE_DEFAULT_STREAM_TYPE
        }

        // Prevent Feed music/video audio from overlapping into other tabs or screens
        if (currentScreen != Screen.MAIN || selectedTab != MainTab.FEED) {
          FeedAudioController.stopAllFeedAudio()
        }
      }

      VybeTheme(themeMode = themeMode, darkTheme = isDark, experienceMode = experienceMode) {
        Surface(
          color = com.example.ui.theme.LocalVybePalette.current.canvas,
          modifier = Modifier.fillMaxSize()
        ) {
          Column(modifier = Modifier.fillMaxSize()) {
            OfflineStatusBanner(isOnline = isOnline)

            if (
              platformConfig.announcementActive &&
              platformConfig.announcementBanner.isNotBlank() &&
              currentScreen != Screen.SPLASH
            ) {
              val palette = com.example.ui.theme.LocalVybePalette.current
              Surface(
                color = palette.accent.copy(alpha = 0.16f),
                contentColor = palette.textPrimary,
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable(enabled = platformConfig.announcementLink.isNotBlank()) {
                    runCatching { uriHandler.openUri(platformConfig.announcementLink) }
                  }
                  .testTag("platform_announcement_banner")
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Icon(
                    imageVector = Icons.Default.Campaign,
                    contentDescription = "Announcement",
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = platformConfig.announcementBanner,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                  )
                }
              }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
              AnimatedContent(
                targetState = currentScreen,
                transitionSpec = {
                  if (initialState == Screen.SPLASH || targetState == Screen.SPLASH) {
                    fadeIn(animationSpec = tween(380)) togetherWith fadeOut(animationSpec = tween(320))
                  } else {
                    fadeIn(animationSpec = tween(160)) togetherWith fadeOut(animationSpec = tween(120))
                  }
                },
                label = "vybe_root_screen_transition"
              ) { targetScreen ->
                when (targetScreen) {
                  Screen.SPLASH -> SplashScreen()
                  Screen.AUTH -> AuthScreen(viewModel)
                  Screen.PASSWORD_RECOVERY -> PasswordRecoveryScreen(viewModel)
                  Screen.MAIN -> MainScreen(viewModel)
                  Screen.CHAT_DETAIL -> ChatDetailScreen(viewModel)
                  Screen.CALL_SCREEN -> CallScreen(viewModel)
                  Screen.CREATE_POST -> CreatePostScreen(viewModel)
                  Screen.CREATE_CAPSULE -> TimeCapsulesScreen(viewModel)
                  Screen.CREATE_CROSSED_PATH -> CrossedPathsScreen(viewModel)
                  Screen.SHOP_DETAIL -> ShopDetailScreen(viewModel)
                  Screen.USER_PROFILE -> UserProfileScreen(viewModel)
                  Screen.CREATOR_STUDIO -> CreatorStudioScreen(viewModel)
                  Screen.ADMIN_CONSOLE -> AdminConsoleScreen(viewModel)
                  Screen.SETTINGS -> SettingsScreen(viewModel)
                  Screen.TIME_CAPSULES_VIEW -> TimeCapsulesScreen(viewModel)
                  Screen.DOUBLE_TAKE_VIEW -> DoubleTakeScreen(viewModel)
                  Screen.UNLOAD_VIEW -> UnloadScreen(viewModel)
                  Screen.UNFILTERED_VIEW -> UnfilteredScreen(viewModel)
                  Screen.WHAT_NEXT_VIEW -> WhatNextScreen(viewModel)
                  Screen.SPIRITUAL_MODE -> SpiritualModeScreen(viewModel)
                  Screen.STORY_VIEWER -> StoryViewerScreen(viewModel)
                  Screen.NOTIFICATIONS -> NotificationCenterScreen(viewModel)
                  Screen.LIVE_STUDIO -> LiveStudioScreen(viewModel)
                  Screen.COMMUNITY_ZONE -> CommunityZoneScreen(viewModel)
                  Screen.MUSIC_TRACK_DETAIL -> MusicTrackScreen(viewModel)
                  Screen.VERIFICATION_CENTER -> VerificationCenterScreen(viewModel)
                  Screen.VYBE_CIRCLE -> {
                    LaunchedEffect(Unit) { viewModel.openCircleWorkspace() }
                    MainScreen(viewModel)
                  }
                  Screen.VYBE_GROW -> GrowScreen(viewModel)
                  Screen.NOTIFICATION_DIAGNOSTICS -> NotificationDiagnosticScreen(viewModel)
                }
              }

              // Floating Upload Status Banner positioned cleanly below the top header
              if (currentScreen != Screen.SPLASH && currentScreen != Screen.AUTH && currentScreen != Screen.PASSWORD_RECOVERY) {
                UploadStatusBanner(
                  uploadStatus = uploadStatus,
                  onRetry = { viewModel.retryLastUpload() },
                  onDismiss = { viewModel.clearUploadStatus() },
                  modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 56.dp)
                )
              }

              // In-App Update Notification Banner (only on Main Feed so sub-screen Back buttons stay unobstructed)
              if (
                availableUpdate != null &&
                activeCall == null &&
                currentScreen == Screen.MAIN &&
                selectedTab == MainTab.FEED
              ) {
                com.example.ui.components.InAppUpdateBanner(
                  release = availableUpdate!!,
                  onUpdateClick = { viewModel.navigateTo(Screen.SETTINGS) },
                  onDismiss = { viewModel.dismissAppUpdateBanner() },
                  modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 56.dp)
                )
              }

              // Real-time Incoming Voice / Video Call Banner
              if (currentScreen != Screen.CALL_SCREEN && currentScreen != Screen.SPLASH && currentScreen != Screen.AUTH) {
                IncomingCallBanner(
                  callSession = activeCall,
                  onAccept = { viewModel.acceptCall() },
                  onDecline = { viewModel.declineCall() },
                  onOpenCallScreen = { viewModel.openIncomingCallScreen() },
                  modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp)
                )
              }

              // Instagram-Style Real-Time Notification Pill Banner (DMs, Likes, Comments, Follows, Broadcasts)
              if (
                activeCall == null &&
                currentScreen != Screen.SPLASH &&
                currentScreen != Screen.AUTH &&
                currentScreen != Screen.PASSWORD_RECOVERY
              ) {
                RealtimeNotificationBanner(
                  event = activeRealtimeBanner,
                  onOpen = { evt -> viewModel.openRealtimeBannerEvent(evt) },
                  onDismiss = { activeRealtimeBanner = null },
                  modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp)
                )
              }

              if (!bannerMsg.isNullOrBlank()) {
                Surface(
                  color = MaterialTheme.colorScheme.inverseSurface,
                  contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                  shape = RoundedCornerShape(14.dp),
                  tonalElevation = 6.dp,
                  modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 84.dp)
                ) {
                  androidx.compose.foundation.layout.Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(
                      text = bannerMsg!!,
                      style = MaterialTheme.typography.bodyMedium,
                      modifier = Modifier.weight(1f, fill = false)
                    )
                    TextButton(onClick = { viewModel.consumeBannerMessage() }) {
                      Text("OK")
                    }
                  }
                }
              }

              // Global Shared Post Deep-Link / DM Preview Modal
              SharedPostDetailDialog(viewModel = viewModel)

              // Global Post Share Bottom Sheet (DM + Copy Link + External Chooser)
              if (sharingPost != null) {
                PostShareBottomSheet(
                  post = sharingPost!!,
                  viewModel = viewModel,
                  onDismiss = { viewModel.dismissPostShareSheet() }
                )
              }

              // Force Update Gate enforced by Owner Admin via platform_config.min_android_version_code
              val requiresForceUpdate = platformConfig.minAndroidVersionCode > BuildConfig.VERSION_CODE &&
                currentScreen != Screen.SPLASH
              val isPrivilegedStaff = adminIdentity.isAdmin || currentUser?.isAdmin == true
              val showMaintenanceOverlay = platformConfig.maintenanceMode &&
                !isPrivilegedStaff &&
                currentScreen != Screen.SPLASH &&
                currentScreen != Screen.AUTH &&
                currentScreen != Screen.ADMIN_CONSOLE

              if (requiresForceUpdate) {
                val palette = com.example.ui.theme.LocalVybePalette.current
                Box(
                  modifier = Modifier
                    .fillMaxSize()
                    .background(palette.canvas)
                    .padding(28.dp)
                    .testTag("force_update_gate"),
                  contentAlignment = Alignment.Center
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                      imageVector = Icons.Default.SystemUpdate,
                      contentDescription = "Update required",
                      tint = palette.accent,
                      modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                      text = androidx.compose.ui.res.stringResource(R.string.force_update_title),
                      style = MaterialTheme.typography.headlineSmall,
                      fontWeight = FontWeight.Bold,
                      color = palette.textPrimary,
                      textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                      text = androidx.compose.ui.res.stringResource(R.string.force_update_body),
                      style = MaterialTheme.typography.bodyMedium,
                      color = palette.textSecondary,
                      textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    val targetUrl = platformConfig.forceUpdateUrl.ifBlank { "https://vybeonline.netlify.app" }
                    Button(
                      onClick = { runCatching { uriHandler.openUri(targetUrl) } },
                      colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = contrastingContentColor(palette.accent)
                      ),
                      modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("force_update_cta")
                    ) {
                      Text(
                        text = androidx.compose.ui.res.stringResource(R.string.force_update_cta),
                        fontWeight = FontWeight.Bold
                      )
                    }
                  }
                }
              } else if (showMaintenanceOverlay) {
                val palette = com.example.ui.theme.LocalVybePalette.current
                Box(
                  modifier = Modifier
                    .fillMaxSize()
                    .background(palette.canvas)
                    .padding(28.dp)
                    .testTag("maintenance_mode_gate"),
                  contentAlignment = Alignment.Center
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                      imageVector = Icons.Default.Engineering,
                      contentDescription = "Scheduled maintenance",
                      tint = com.example.ui.theme.VybeVerifiedGold,
                      modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                      text = androidx.compose.ui.res.stringResource(R.string.maintenance_title),
                      style = MaterialTheme.typography.headlineSmall,
                      fontWeight = FontWeight.Bold,
                      color = palette.textPrimary,
                      textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                      text = platformConfig.maintenanceMessage,
                      style = MaterialTheme.typography.bodyMedium,
                      color = palette.textSecondary,
                      textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                      onClick = { viewModel.refreshPlatformConfig() },
                      colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = contrastingContentColor(palette.accent)
                      ),
                      modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("maintenance_refresh_button")
                    ) {
                      Text(
                        text = androidx.compose.ui.res.stringResource(R.string.maintenance_refresh_cta),
                        fontWeight = FontWeight.Bold
                      )
                    }
                    if (currentUser != null) {
                      Spacer(modifier = Modifier.height(10.dp))
                      OutlinedButton(
                        onClick = { viewModel.logout() },
                        modifier = Modifier
                          .defaultMinSize(minHeight = 48.dp)
                          .testTag("maintenance_logout_button")
                      ) {
                        Text(
                          text = androidx.compose.ui.res.stringResource(R.string.maintenance_sign_out_cta),
                          color = palette.textPrimary
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
      val vm = activeViewModel
      if (vm != null) {
        val screen = vm.currentScreen.value
        val tab = vm.selectedTab.value
        val inFeedPlayback = screen == Screen.MAIN && tab == MainTab.FEED
        if (inFeedPlayback) {
          volumeControlStream = AudioManager.STREAM_MUSIC
          if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            vm.onPhysicalVolumeUpInPlayback()
          }
        }
      }
    }
    return super.onKeyDown(keyCode, event)
  }

  override fun onResume() {
    super.onResume()
    VybeNotificationHelper.isAppInForeground = true
    com.example.notifications.VybeRealtimePushManager.ensureConnected(applicationContext)
    checkAndRegisterDeviceToken()
  }

  override fun onPause() {
    super.onPause()
    VybeNotificationHelper.isAppInForeground = false
    FeedAudioController.stopAllFeedAudio()
    com.example.util.music.MusicPreviewController.stop()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    intent.data?.let { uri ->
      Log.i("MainActivity", "NewIntent deep link URI: $uri")
      pendingDeepLinkUri.value = uri
    }
    intent.extras?.let { extras ->
      if (
        extras.containsKey("destination") ||
        extras.containsKey("target_id") ||
        extras.containsKey("conversation_id") ||
        extras.containsKey("notification_id") ||
        extras.containsKey("type") ||
        extras.containsKey("event_key") ||
        extras.containsKey("google.message_id")
      ) {
        pendingNotificationPayload.value = extras
      }
    }
  }
}
