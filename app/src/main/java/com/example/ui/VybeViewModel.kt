package com.example.ui

import android.net.Uri
import android.os.Bundle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.*
import com.example.data.repository.MessagingEligibility
import com.example.data.repository.PasswordRecoveryState
import com.example.data.repository.UploadStatus
import com.example.data.repository.VybeRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class MainTab {
  FEED, EXPLORE, CREATE, INBOX, VYBES, PROFILE, MOOD_ZONES, CROSSED_PATHS
}

sealed class FollowListUiState {
  data object Idle : FollowListUiState()
  data object Loading : FollowListUiState()
  data class Success(val users: List<User>) : FollowListUiState()
  data class Error(val message: String) : FollowListUiState()
}

enum class Screen {
  SPLASH,
  AUTH,
  PASSWORD_RECOVERY,
  MAIN,
  CHAT_DETAIL,
  CALL_SCREEN,
  CREATE_POST,
  CREATE_CAPSULE,
  CREATE_CROSSED_PATH,
  SHOP_DETAIL,
  USER_PROFILE,
  CREATOR_STUDIO,
  ADMIN_CONSOLE,
  SETTINGS,
  TIME_CAPSULES_VIEW,
  DOUBLE_TAKE_VIEW,
  UNLOAD_VIEW,
  UNFILTERED_VIEW,
  WHAT_NEXT_VIEW,
  SPIRITUAL_MODE,
  STORY_VIEWER,
  NOTIFICATIONS,
  LIVE_STUDIO,
  COMMUNITY_ZONE,
  MUSIC_TRACK_DETAIL,
  VERIFICATION_CENTER,
  VYBE_CIRCLE,
  VYBE_GROW,
  NOTIFICATION_DIAGNOSTICS
}

class VybeViewModel : ViewModel() {
  private val repository = VybeRepository.getInstance()

  private val _currentScreen = MutableStateFlow(Screen.SPLASH)
  val currentScreen: StateFlow<Screen> = _currentScreen.asStateFlow()

  private val _currentStoryIndex = MutableStateFlow(0)
  val currentStoryIndex: StateFlow<Int> = _currentStoryIndex.asStateFlow()

  private val _activeStorySequence = MutableStateFlow<List<Story>>(emptyList())
  val activeStorySequence: StateFlow<List<Story>> = _activeStorySequence.asStateFlow()

  private val _activeStoryAuthorId = MutableStateFlow<String?>(null)
  val activeStoryAuthorId: StateFlow<String?> = _activeStoryAuthorId.asStateFlow()

  private val _isFeedAudioEnabled = MutableStateFlow(false)
  val isFeedAudioEnabled: StateFlow<Boolean> = _isFeedAudioEnabled.asStateFlow()

  fun setFeedAudioEnabled(enabled: Boolean) {
    _isFeedAudioEnabled.value = enabled
  }

  fun toggleFeedAudio(): Boolean {
    val next = !_isFeedAudioEnabled.value
    _isFeedAudioEnabled.value = next
    return next
  }

  /**
   * Invoked when the user presses physical Volume Up while viewing Feed media.
   * Ensures muted playback unmutes naturally while Android adjusts STREAM_MUSIC volume.
   */
  fun onPhysicalVolumeUpInPlayback() {
    if (_currentScreen.value == Screen.MAIN && _selectedTab.value == MainTab.FEED) {
      if (!_isFeedAudioEnabled.value) {
        _isFeedAudioEnabled.value = true
      }
    }
  }

  private val screenBackStack = mutableListOf<Screen>()
  private var isHandlingRecoveryDeepLink = false

  private val _selectedTab = MutableStateFlow(MainTab.FEED)
  val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

  private val _selectedConversation = MutableStateFlow<Conversation?>(null)
  val selectedConversation: StateFlow<Conversation?> = _selectedConversation.asStateFlow()

  private val _selectedShop = MutableStateFlow<VybeShop?>(null)
  val selectedShop: StateFlow<VybeShop?> = _selectedShop.asStateFlow()

  private val _selectedUserProfile = MutableStateFlow<User?>(null)
  val selectedUserProfile: StateFlow<User?> = _selectedUserProfile.asStateFlow()
  private val userProfileBackStack = ArrayDeque<User>()

  private val _profileLookupError = MutableStateFlow<String?>(null)
  val profileLookupError: StateFlow<String?> = _profileLookupError.asStateFlow()

  private val _isResolvingProfile = MutableStateFlow(false)
  val isResolvingProfile: StateFlow<Boolean> = _isResolvingProfile.asStateFlow()

  private val _uiBannerMessage = MutableStateFlow<String?>(null)
  val uiBannerMessage: StateFlow<String?> = _uiBannerMessage.asStateFlow()

  private val _targetFeedPostId = MutableStateFlow<String?>(null)
  val targetFeedPostId: StateFlow<String?> = _targetFeedPostId.asStateFlow()

  private val _targetReelPostId = MutableStateFlow<String?>(null)
  val targetReelPostId: StateFlow<String?> = _targetReelPostId.asStateFlow()

  private val _followListState = MutableStateFlow<FollowListUiState>(FollowListUiState.Idle)
  val followListState: StateFlow<FollowListUiState> = _followListState.asStateFlow()
  private var followListJob: Job? = null

  val deviceNotificationDiagnostics: StateFlow<com.example.data.repository.DeviceNotificationDiagnosticState> =
    repository.deviceNotificationDiagnostics

  fun refreshDeviceNotificationDiagnostics() {
    repository.refreshDeviceNotificationDiagnostics()
  }

  fun retryDeviceTokenRegistration() {
    val session = com.example.data.session.SessionManager.get()
    val uid = session?.userId
    val token = session?.fcmToken
    if (!uid.isNullOrBlank() && !token.isNullOrBlank()) {
      repository.syncDeviceFcmToken(uid, token)
    } else {
      repository.refreshDeviceNotificationDiagnostics()
    }
  }

  private val _sharingPost = MutableStateFlow<Post?>(null)
  val sharingPost: StateFlow<Post?> = _sharingPost.asStateFlow()

  private val _openedSharedPost = MutableStateFlow<Post?>(null)
  val openedSharedPost: StateFlow<Post?> = _openedSharedPost.asStateFlow()

  private val _sharedPostLookupError = MutableStateFlow<String?>(null)
  val sharedPostLookupError: StateFlow<String?> = _sharedPostLookupError.asStateFlow()

  private val _isResolvingSharedPost = MutableStateFlow(false)
  val isResolvingSharedPost: StateFlow<Boolean> = _isResolvingSharedPost.asStateFlow()

  private val _feedRefreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  val feedRefreshTrigger = _feedRefreshTrigger

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
  private var remoteSearchJob: Job? = null

  private val _isSearchingExplore = MutableStateFlow(false)
  val isSearchingExplore: StateFlow<Boolean> = _isSearchingExplore.asStateFlow()

  private val _exploreSearchError = MutableStateFlow<String?>(null)
  val exploreSearchError: StateFlow<String?> = _exploreSearchError.asStateFlow()

  // Music Track Page & Composer Pre-Selection State
  private val _selectedMusicTrackAttachment = MutableStateFlow<MusicAttachment?>(null)
  val selectedMusicTrackAttachment: StateFlow<MusicAttachment?> = _selectedMusicTrackAttachment.asStateFlow()

  private val _trackPageReels = MutableStateFlow<List<Post>>(emptyList())
  val trackPageReels: StateFlow<List<Post>> = _trackPageReels.asStateFlow()

  private val _isLoadingTrackPage = MutableStateFlow(false)
  val isLoadingTrackPage: StateFlow<Boolean> = _isLoadingTrackPage.asStateFlow()

  private val _pendingComposerMusicTrack = MutableStateFlow<LicensedMusicTrack?>(null)
  val pendingComposerMusicTrack: StateFlow<LicensedMusicTrack?> = _pendingComposerMusicTrack.asStateFlow()

  // Exposed Repository Flows
  val currentUser = repository.currentUser
  val isLoggedIn = repository.isLoggedIn
  val isOnline = repository.isOnline
  val isSyncingFeed = repository.isSyncingFeed
  val feedSyncError = repository.feedSyncError
  val hasMoreFeedPosts = repository.hasMoreFeedPosts
  val isLoadingMorePosts = repository.isLoadingMorePosts
  val loadMoreError = repository.loadMoreError
  val uploadStatus: StateFlow<UploadStatus> = repository.uploadStatus
  val passwordRecoveryState: StateFlow<PasswordRecoveryState> = repository.passwordRecoveryState
  val lastRecoveredEmailHint = repository.lastRecoveredEmailHint
  val pendingVerificationEmail = repository.pendingVerificationEmail
  val pendingVerificationPhone = repository.pendingVerificationPhone
  val isEmailOtpVerified = repository.isEmailOtpVerified
  val isPhoneOtpVerified = repository.isPhoneOtpVerified
  val themeMode = repository.themeMode
  val isDarkMode = MutableStateFlow(true)

  val posts = repository.posts
  val unfilteredPosts = repository.unfilteredPosts
  private val _visibleStories = MutableStateFlow<List<Story>>(emptyList())
  val stories: StateFlow<List<Story>> = _visibleStories.asStateFlow()
  val unloadRooms = repository.unloadRooms
  val activeUnloadRoom = repository.activeUnloadRoom
  val crossedPaths = repository.crossedPaths
  val timeCapsules = repository.timeCapsules
  val doubleTakePrompts = repository.doubleTakePrompts
  val predictions = repository.predictions
  val shops = repository.shops
  val communities = repository.communities
  val activeCommunity = repository.activeCommunity
  val communityPosts = repository.communityPosts
  val communityMembers = repository.communityMembers
  val communityComments = repository.communityComments
  val liveStreams = repository.liveStreams
  val activeLiveStream = repository.activeLiveStream
  val liveStreamComments = repository.liveStreamComments
  val conversations = repository.conversations
  val activeCall = repository.activeCall
  val creatorStats = repository.creatorStats
  val adminReports = repository.adminReports
  val notifications = repository.notifications
  val selectedMoodFilter = repository.selectedMoodFilter
  val supportTickets = repository.supportTickets
  val timeManagementStats = repository.timeManagementStats
  val notificationPreferences = repository.notificationPreferences
  val userActivity = repository.userActivity
  val activeDeviceSessions = repository.activeDeviceSessions
  val isSpiritualMode = repository.isSpiritualMode
  val spiritualReflections = repository.spiritualReflections
  val spiritualGratitudes = repository.spiritualGratitudes
  val spiritualIntentions = repository.spiritualIntentions
  val businessApplications = repository.businessApplications
  val verificationRequests = repository.verificationRequests
  val allUsers = repository.allUsers
  val vybeMatches = repository.vybeMatches
  val followingUserIds = repository.followingUserIds
  val requestedFollowUserIds = repository.requestedFollowUserIds
  val followerUserIds = repository.followerUserIds
  val incomingFollowRequestUserIds = repository.incomingFollowRequestUserIds
  val blockedUserIds = repository.blockedUserIds
  val restrictedUserIds = repository.restrictedUserIds
  val dismissedSuggestionUserIds = repository.dismissedSuggestionUserIds
  val commentReactionsByMe = repository.commentReactionsByMe

  // --- VYBE 2.0: Feed Modes, Dual Experience (Social/Grow), Circle & Grow Flows ---
  private val _experienceMode = MutableStateFlow(
    try {
      val saved = com.example.data.session.SessionManager.get()?.getExperienceMode()
      if (saved == com.example.ui.theme.VybeExperienceMode.GROW.name) {
        com.example.ui.theme.VybeExperienceMode.GROW
      } else {
        com.example.ui.theme.VybeExperienceMode.SOCIAL
      }
    } catch (_: Throwable) {
      com.example.ui.theme.VybeExperienceMode.SOCIAL
    }
  )
  val experienceMode: StateFlow<com.example.ui.theme.VybeExperienceMode> = _experienceMode.asStateFlow()

  private val _growTab = MutableStateFlow("HOME") // HOME, CIRCLE, PROJECTS, OPPORTUNITIES, PROFILE
  val growTab: StateFlow<String> = _growTab.asStateFlow()

  fun setExperienceMode(mode: com.example.ui.theme.VybeExperienceMode) {
    if (_experienceMode.value == mode) return
    _experienceMode.value = mode
    com.example.data.session.SessionManager.get()?.saveExperienceMode(mode.name)
    if (mode == com.example.ui.theme.VybeExperienceMode.SOCIAL) {
      _selectedTab.value = MainTab.FEED
    } else {
      _growTab.value = "HOME"
    }
    _selectedUserProfile.value = null
    userProfileBackStack.clear()
    if (_currentScreen.value != Screen.MAIN) {
      screenBackStack.clear()
      _currentScreen.value = Screen.MAIN
    }
  }

  fun selectGrowTab(tab: String) {
    _growTab.value = tab
  }

  fun openCircleWorkspace() {
    _experienceMode.value = com.example.ui.theme.VybeExperienceMode.GROW
    com.example.data.session.SessionManager.get()?.saveExperienceMode(com.example.ui.theme.VybeExperienceMode.GROW.name)
    _growTab.value = "CIRCLE"
    _selectedUserProfile.value = null
    userProfileBackStack.clear()
    if (_currentScreen.value != Screen.MAIN) {
      screenBackStack.clear()
      _currentScreen.value = Screen.MAIN
    }
  }

  fun openGrowWorkspace() {
    _experienceMode.value = com.example.ui.theme.VybeExperienceMode.GROW
    com.example.data.session.SessionManager.get()?.saveExperienceMode(com.example.ui.theme.VybeExperienceMode.GROW.name)
    _growTab.value = "HOME"
    _selectedUserProfile.value = null
    userProfileBackStack.clear()
    if (_currentScreen.value != Screen.MAIN) {
      screenBackStack.clear()
      _currentScreen.value = Screen.MAIN
    }
  }

  val feedMode = repository.feedMode
  val circles = repository.circles
  val activeCircle = repository.activeCircle
  val circleMoments = repository.circleMoments
  val growJourneys = repository.growJourneys
  val activeGrowJourney = repository.activeGrowJourney
  val growReflections = repository.growReflections
  val growBadges = repository.growBadges
  val hiddenPostIds = repository.hiddenPostIds
  val mutedCreatorIds = repository.mutedCreatorIds

  fun setFeedMode(mode: String) = repository.setFeedMode(mode)
  fun hidePost(postId: String) = repository.hidePost(postId)
  fun muteCreator(creatorId: String) = repository.muteCreator(creatorId)
  fun joinCircle(circleId: String) = repository.joinCircle(circleId)
  fun leaveCircle(circleId: String) = repository.leaveCircle(circleId)
  fun createCircle(name: String, description: String, category: String, isPrivate: Boolean) =
    repository.createCircle(name, description, category, isPrivate)
  fun joinGrowJourney(journeyId: String) = repository.joinGrowJourney(journeyId)
  fun submitGrowReflection(journeyId: String, dayNumber: Int, text: String, isShared: Boolean) =
    repository.submitGrowReflection(journeyId, dayNumber, text, isShared)

  // --- Central Admin Control Center Flows ---
  val adminSubRole = repository.adminSubRole
  val adminAppSettings = repository.adminAppSettings
  val adCampaigns = repository.adCampaigns
  val adminIntegrations = repository.adminIntegrations
  val adminAuditLogs = repository.adminAuditLogs
  val adminStats = repository.adminStats
  val platformConfig = repository.platformConfig
  val adminIdentity = repository.adminIdentity
  val moderationAppeals = repository.moderationAppeals

  // --- GitHub In-App Auto-Update Flow ---
  private val _availableAppUpdate = MutableStateFlow<com.example.util.GitHubReleaseInfo?>(null)
  val availableAppUpdate: StateFlow<com.example.util.GitHubReleaseInfo?> = _availableAppUpdate.asStateFlow()

  fun dismissAppUpdateBanner() {
    _availableAppUpdate.value = null
  }

  fun checkForAppUpdateInBackground(context: android.content.Context) {
    // Do not display unsolicited "Update Available" banners in live AI Studio / debug preview builds;
    // manual "Check for Updates" in Settings remains available at all times.
    if (com.example.BuildConfig.DEBUG) return
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
      try {
        val repo = com.example.util.GitHubUpdater.getSavedRepo(context)
        val result = com.example.util.GitHubUpdater.checkForUpdates(repo)
        result.onSuccess { release ->
          if (release.isNewerThanInstalled && release.hasValidApkAsset) {
            _availableAppUpdate.value = release
          }
        }
      } catch (_: Throwable) {}
    }
  }

  val isSupabaseConfigured: Boolean
    get() = repository.isSupabaseConfigured

  init {
    viewModelScope.launch {
      repository.themeMode.collect { mode ->
        isDarkMode.value = (mode != AppThemeMode.LIGHT)
      }
    }

    viewModelScope.launch {
      repository.conversations.collect { convs ->
        val current = _selectedConversation.value
        if (current != null) {
          val updated = convs.firstOrNull {
            it.id.equals(current.id, ignoreCase = true) ||
              (!it.isGroup && !current.isGroup && it.peerUser.id.equals(current.peerUser.id, ignoreCase = true)) ||
              (it.isGroup && current.isGroup && !current.groupName.isNullOrBlank() && it.groupName == current.groupName)
          }
          if (updated != null && updated != current) {
            _selectedConversation.value = updated
          }
        }
      }
    }

    viewModelScope.launch {
      var hadActiveCall = false
      repository.activeCall.collect { call ->
        if (call != null) {
          hadActiveCall = true
        } else if (hadActiveCall) {
          hadActiveCall = false
          if (_currentScreen.value == Screen.CALL_SCREEN) {
            navigateBack()
          }
        }
      }
    }

    viewModelScope.launch {
      repository.allUsers.collect { list ->
        val selected = _selectedUserProfile.value
        if (selected != null) {
          list.firstOrNull { it.id == selected.id }?.let { fresh ->
            _selectedUserProfile.value = fresh
          }
        }
      }
    }

    viewModelScope.launch {
      repository.currentUser.collect { user ->
        val profile = _selectedUserProfile.value
        if (user != null && profile != null && profile.id == user.id) {
          _selectedUserProfile.value = user
        }
      }
    }

    viewModelScope.launch {
      repository.uiBannerMessage.collect { msg ->
        if (!msg.isNullOrBlank()) {
          _uiBannerMessage.value = msg
          repository.consumeUiBannerMessage()
        }
      }
    }

    viewModelScope.launch {
      repository.posts.collect { allPosts ->
        val currentShared = _openedSharedPost.value
        if (currentShared != null) {
          allPosts.firstOrNull { it.id == currentShared.id }?.let { updated ->
            _openedSharedPost.value = updated
          }
        }
      }
    }

    // Keep visible stories & active Story sequence strictly scoped to privacy, expiration & activeStoryAuthorId
    viewModelScope.launch {
      kotlinx.coroutines.flow.combine(
        repository.stories,
        repository.currentUser,
        repository.followingUserIds,
        repository.vybeMatches,
        repository.blockedUserIds
      ) { rawStories, _, _, _, _ ->
        rawStories.filter { isStoryVisibleToViewer(it) }
      }.collect { visible ->
        _visibleStories.value = visible
        val activeAuthor = _activeStoryAuthorId.value
        if (!activeAuthor.isNullOrBlank()) {
          val updatedSeq = visible
            .filter { it.author.id.equals(activeAuthor, ignoreCase = true) }
            .sortedBy { com.example.util.TimestampUtils.parseIsoMillis(it.createdAtIso) ?: 0L }
          if (updatedSeq.isNotEmpty()) {
            _activeStorySequence.value = updatedSeq
            if (_currentStoryIndex.value >= updatedSeq.size) {
              _currentStoryIndex.value = updatedSeq.lastIndex
            }
          } else if (_activeStorySequence.value.isEmpty() && _currentScreen.value == Screen.STORY_VIEWER) {
            _activeStoryAuthorId.value = null
            _currentStoryIndex.value = 0
            navigateBack()
          }
        }
      }
    }

    viewModelScope.launch {
      delay(1100)
      // CRITICAL: Never override PASSWORD_RECOVERY if app was launched via a reset-password deep link!
      if (isHandlingRecoveryDeepLink || _currentScreen.value == Screen.PASSWORD_RECOVERY) {
        return@launch
      }
      if (repository.isLoggedIn.value) {
        val cachedRole = repository.currentUser.value?.role ?: UserRole.USER
        if (!isHandlingRecoveryDeepLink && _currentScreen.value != Screen.PASSWORD_RECOVERY) {
          _currentScreen.value = if (cachedRole == UserRole.ADMIN) Screen.ADMIN_CONSOLE else Screen.MAIN
        }
        // Verify role asynchronously without blocking UI startup on slow/cold emulator networks
        launch {
          val verifiedRole = kotlinx.coroutines.withTimeoutOrNull(6_000L) {
            repository.refreshCurrentUserRole()
          }
          if (
            verifiedRole != null &&
            !isHandlingRecoveryDeepLink &&
            _currentScreen.value != Screen.PASSWORD_RECOVERY &&
            verifiedRole == UserRole.ADMIN &&
            _currentScreen.value == Screen.MAIN
          ) {
            _currentScreen.value = Screen.ADMIN_CONSOLE
          }
        }
      } else {
        _currentScreen.value = Screen.AUTH
      }
    }
  }

  /**
   * Handles incoming deep links (`vybe://reset-password`, `vybe://auth-callback`, HTTPS callbacks).
   * Guarantees password recovery links ALWAYS open `Screen.PASSWORD_RECOVERY`, never Home or Profile.
   */
  fun handleIncomingAuthUri(uri: Uri?) {
    if (uri == null) return
    val host = uri.host?.lowercase().orEmpty()
    val path = uri.path?.lowercase().orEmpty()
    val fragmentParams = parseUrlFragmentParams(uri.fragment)

    val typeParam = uri.getQueryParameter("type") ?: fragmentParams["type"]
    val accessToken = uri.getQueryParameter("access_token") ?: fragmentParams["access_token"]
    val tokenHash = uri.getQueryParameter("token_hash")
      ?: fragmentParams["token_hash"]
      ?: uri.getQueryParameter("token")
      ?: fragmentParams["token"]
    val errorDesc = uri.getQueryParameter("error_description")
      ?: fragmentParams["error_description"]
      ?: uri.getQueryParameter("error")
      ?: fragmentParams["error"]
    val emailHint = uri.getQueryParameter("email") ?: fragmentParams["email"]

    val isRecoveryLink = host == "reset-password" ||
      path.contains("reset-password") ||
      typeParam.equals("recovery", ignoreCase = true)

    if (isRecoveryLink) {
      isHandlingRecoveryDeepLink = true
      screenBackStack.clear()
      _currentScreen.value = Screen.PASSWORD_RECOVERY
      viewModelScope.launch {
        repository.handlePasswordRecoveryDeepLink(
          accessTokenFromLink = accessToken,
          tokenHashFromLink = tokenHash,
          errorDescription = errorDesc,
          emailHint = emailHint
        )
      }
      return
    }

    // Standard email confirmation callback (`vybe://auth-callback`)
    if (host == "auth-callback" || path.contains("/auth/callback")) {
      if (!errorDesc.isNullOrBlank()) {
        _uiBannerMessage.value = errorDesc.replace("+", " ")
        _currentScreen.value = Screen.AUTH
      } else {
        _uiBannerMessage.value = "Email confirmed! You can now sign in."
        if (!repository.isLoggedIn.value) {
          _currentScreen.value = Screen.AUTH
        }
      }
      return
    }

    // Canonical Post Share Deep Link (`vybe://post/{postId}` or `https://<canonical-host>/post/{postId}`)
    val parsedPostId = com.example.util.QrCodeGenerator.parsePostDeepLink(uri.toString())
    if (!parsedPostId.isNullOrBlank()) {
      openSharedPostById(parsedPostId)
      return
    }

    // Canonical Profile Deep Link (`vybe://profile/{userId}?u={username}` or `https://<canonical-host>/profile/{userId}?u={username}`)
    val parsedProfileLink = com.example.util.QrCodeGenerator.parseProfileDeepLink(uri.toString())
    if (parsedProfileLink != null) {
      viewModelScope.launch {
        _isResolvingProfile.value = true
        _profileLookupError.value = null
        navigateTo(Screen.USER_PROFILE)
        try {
          val matched = repository.resolveProfileFromDeepLink(
            userId = parsedProfileLink.userId,
            username = parsedProfileLink.username
          )
          if (matched != null && !matched.isDeactivated) {
            openUserProfile(matched)
          } else {
            _selectedUserProfile.value = null
            _profileLookupError.value = "This VYBE profile is unavailable or no longer exists."
          }
        } finally {
          _isResolvingProfile.value = false
        }
      }
      return
    }
  }

  fun clearProfileLookupError() {
    _profileLookupError.value = null
  }

  fun openPostShareSheet(post: Post) {
    _sharingPost.value = post
  }

  fun dismissPostShareSheet() {
    _sharingPost.value = null
  }

  fun openSharedPostById(postId: String) {
    val cleanId = postId.trim()
    if (cleanId.isBlank()) return
    viewModelScope.launch {
      _isResolvingSharedPost.value = true
      _sharedPostLookupError.value = null
      _openedSharedPost.value = null
      val res = repository.resolvePostFromDeepLink(cleanId)
      _isResolvingSharedPost.value = false
      res.onSuccess { post ->
        _openedSharedPost.value = post
      }.onFailure { err ->
        _sharedPostLookupError.value = err.message ?: "This post is unavailable or private."
      }
    }
  }

  fun dismissSharedPostModal() {
    _openedSharedPost.value = null
    _sharedPostLookupError.value = null
    _isResolvingSharedPost.value = false
  }

  fun openFullscreenPost(post: Post) {
    _openedSharedPost.value = post
    _sharedPostLookupError.value = null
    _isResolvingSharedPost.value = false
  }

  suspend fun sharePostToConversationAwait(
    post: Post,
    targetUser: User? = null,
    existingConversationId: String? = null,
    optionalNote: String = ""
  ): Result<String> = repository.sharePostToConversationAwait(
    post = post,
    targetUser = targetUser,
    existingConversationId = existingConversationId,
    optionalNote = optionalNote
  )

  fun incrementLocalPostShares(postId: String) = repository.incrementLocalPostShares(postId)

  // Verification & Official Badges
  fun refreshVerificationRequests() {
    repository.refreshVerificationRequests()
  }

  fun respondToBadgeOffer(action: String, onComplete: ((Boolean, String?) -> Unit)? = null) {
    repository.respondToBadgeOffer(action, onComplete)
  }

  fun submitVerificationRequest(
    requestType: String,
    fullName: String,
    category: String,
    identityUrl: String?,
    statement: String,
    onComplete: (Boolean, String?) -> Unit
  ) {
    repository.submitVerificationRequest(requestType, fullName, category, identityUrl, statement, onComplete)
  }

  fun updateBadgeDisplayStatus(status: String) {
    repository.updateBadgeDisplayStatus(status)
  }

  fun adminAssignBadge(
    userId: String,
    badgeCategory: String,
    isGrant: Boolean,
    vipExpiresAtIso: String? = null,
    reason: String? = null,
    requireAcceptance: Boolean = false,
    workerMandatory: Boolean = false,
    onComplete: ((Boolean, String?) -> Unit)? = null
  ) {
    repository.adminAssignBadge(
      userId = userId,
      badgeCategory = badgeCategory,
      isGrant = isGrant,
      vipExpiresAtIso = vipExpiresAtIso,
      reason = reason,
      requireAcceptance = requireAcceptance,
      workerMandatory = workerMandatory,
      onComplete = onComplete
    )
  }

  fun adminReviewVerificationRequest(
    requestId: String,
    decision: String,
    notes: String?,
    vipExpiresAtIso: String? = null,
    onComplete: ((Boolean, String?) -> Unit)? = null
  ) {
    repository.adminReviewVerificationRequest(requestId, decision, notes, vipExpiresAtIso, onComplete)
  }

  /**
   * Routes user to destination screen when tapping a push or system tray notification.
   */
  fun handleNotificationPayload(extras: Bundle?) {
    if (extras == null) return
    val destination = extras.getString("destination")
    val targetId = extras.getString("target_id")
    val conversationId = extras.getString("conversation_id")
    val notifId = extras.getString("notification_id")
    val type = extras.getString("type")

    if (!notifId.isNullOrBlank()) {
      markNotificationAsRead(notifId)
    }

    viewModelScope.launch {
      when {
        // Incoming Voice / Video Call
        destination == "CALL_SCREEN" || type.equals("INCOMING_CALL", ignoreCase = true) -> {
          if (repository.activeCall.value != null) {
            openIncomingCallScreen()
          } else {
            selectTab(MainTab.INBOX)
          }
        }
        // Direct / Group Chat
        !conversationId.isNullOrBlank() || destination == "CHAT_DETAIL" -> {
          val resolvedId = conversationId ?: targetId
          if (!resolvedId.isNullOrBlank()) {
            var conv = repository.conversations.value.firstOrNull { it.id == resolvedId }
            if (conv == null) {
              repository.syncMessagesForConversation(resolvedId)
              kotlinx.coroutines.delay(550)
              conv = repository.conversations.value.firstOrNull { it.id == resolvedId }
            }
            if (conv != null) {
              openConversation(conv)
            } else {
              selectTab(MainTab.INBOX)
              navigateTo(Screen.MAIN)
            }
          } else {
            selectTab(MainTab.INBOX)
            navigateTo(Screen.MAIN)
          }
        }
        // Feed / Video Post Detail (including legacy Reels deep links)
        (destination == "POST_DETAIL" || destination == "REELS_VIEWER") && !targetId.isNullOrBlank() -> {
          openPostFromNotification(targetId)
        }
        // Story Reaction / Mention Deep Link
        (destination == "STORY_VIEWER" || type.equals("STORY_REACTION", ignoreCase = true) || type.equals("STORY_MENTION", ignoreCase = true)) && !targetId.isNullOrBlank() -> {
          val matchedStory = repository.stories.value.firstOrNull { it.id == targetId }
          if (matchedStory != null) {
            openStory(matchedStory)
          } else {
            navigateTo(Screen.NOTIFICATIONS)
          }
        }
        // Live Stream Studio
        destination == "LIVE_STUDIO" -> {
          navigateTo(Screen.LIVE_STUDIO)
        }
        // Verification & Official Badges Center
        destination == "VERIFICATION_CENTER" || type.equals("BUSINESS_VERIFICATION_UPDATE", ignoreCase = true) || type.equals("BADGE_UPDATE", ignoreCase = true) -> {
          repository.refreshVerificationRequests()
          navigateTo(Screen.VERIFICATION_CENTER)
        }
        // In-app Notifications Screen
        destination == "NOTIFICATIONS" -> {
          navigateTo(Screen.NOTIFICATIONS)
        }
        // VYBE Circle Community Hub (Authoritative Single Circle inside Grow)
        destination == "VYBE_CIRCLE" || (type != null && type.contains("CIRCLE", ignoreCase = true)) -> {
          openCircleWorkspace()
        }
        // VYBE Grow Workspace
        destination == "VYBE_GROW" || (type != null && type.contains("GROW", ignoreCase = true)) -> {
          openGrowWorkspace()
        }
        // User Profile
        destination == "USER_PROFILE" && !targetId.isNullOrBlank() -> {
          val targetUser = repository.allUsers.value.firstOrNull { it.id == targetId }
            ?: repository.getUserProfileById(targetId)
          if (targetUser != null) {
            openUserProfile(targetUser)
          } else {
            navigateTo(Screen.NOTIFICATIONS)
          }
        }
        destination == "INBOX" -> {
          selectTab(MainTab.INBOX)
        }
        destination == "MAIN" -> {
          selectTab(MainTab.FEED)
        }
        type != null -> {
          navigateTo(Screen.NOTIFICATIONS)
        }
      }
    }
  }

  private fun parseUrlFragmentParams(fragment: String?): Map<String, String> {
    if (fragment.isNullOrBlank()) return emptyMap()
    return fragment.split("&").mapNotNull { part ->
      val idx = part.indexOf('=')
      if (idx > 0) {
        val k = Uri.decode(part.substring(0, idx))
        val v = Uri.decode(part.substring(idx + 1))
        k to v
      } else null
    }.toMap()
  }

  fun openManualPasswordRecovery(emailHint: String = "") {
    isHandlingRecoveryDeepLink = true
    repository.openManualPasswordRecovery(emailHint)
    navigateTo(Screen.PASSWORD_RECOVERY)
  }

  fun exitPasswordRecoveryToLogin() {
    isHandlingRecoveryDeepLink = false
    repository.resetPasswordRecoveryState()
    screenBackStack.clear()
    _currentScreen.value = Screen.AUTH
  }

  suspend fun verifyRecoveryTokenManually(email: String, token: String): Pair<Boolean, String> =
    repository.verifyRecoveryTokenManually(email, token)

  suspend fun submitRecoveredNewPassword(newPass: String, confirmPass: String): Pair<Boolean, String> {
    val res = repository.submitRecoveredNewPassword(newPass, confirmPass)
    if (res.first) {
      isHandlingRecoveryDeepLink = false
      _uiBannerMessage.value = res.second
      screenBackStack.clear()
      _currentScreen.value = Screen.AUTH
    }
    return res
  }

  fun consumeBannerMessage() {
    _uiBannerMessage.value = null
  }

  fun postBannerMessage(msg: String) {
    _uiBannerMessage.value = msg
  }

  // --- Cloud Refresh & Pagination ---
  fun refreshAllData() {
    com.example.data.remote.SupabaseNetworkClient.clearDnsCooldown()
    viewModelScope.launch {
      repository.syncAllFromSupabase()
    }
  }

  fun triggerFeedRefresh() {
    com.example.data.remote.SupabaseNetworkClient.clearDnsCooldown()
    _feedRefreshTrigger.tryEmit(Unit)
    refreshAllData()
  }

  suspend fun refreshFeedModule(): Result<Unit> = repository.refreshFeedModule()

  suspend fun refreshGrowModule(): Result<Unit> = repository.refreshGrowModule()

  suspend fun refreshExploreModule(): Result<Unit> = repository.refreshExploreModule()

  suspend fun refreshNotificationsModule(): Result<Unit> = repository.refreshNotificationsModule()

  suspend fun refreshInboxModule(): Result<Unit> = repository.refreshInboxModule()

  suspend fun refreshProfileModule(targetUserId: String? = null): Result<Unit> {
    val res = repository.refreshProfileModule(targetUserId)
    val resolvedId = targetUserId ?: repository.currentUser.value?.id
    if (!resolvedId.isNullOrBlank() && _selectedUserProfile.value?.id == resolvedId) {
      repository.allUsers.value.firstOrNull { it.id == resolvedId }?.let { fresh ->
        _selectedUserProfile.value = fresh
      }
    }
    return res
  }

  fun loadMoreFeedPosts() {
    viewModelScope.launch {
      repository.loadMoreFeedPosts()
    }
  }

  // --- Upload Reliability Controls ---
  fun retryLastUpload() = repository.retryLastUpload()
  fun clearUploadStatus() = repository.clearUploadStatus()

  // --- Navigation ---
  fun navigateTo(screen: Screen) {
    if (screen == Screen.VYBE_CIRCLE) {
      openCircleWorkspace()
      return
    }
    if (_currentScreen.value != screen) {
      screenBackStack.add(_currentScreen.value)
      _currentScreen.value = screen
    }
  }

  fun openPostFromNotification(postId: String) {
    if (postId.isBlank()) return
    _targetFeedPostId.value = postId
    _selectedTab.value = MainTab.FEED
    screenBackStack.clear()
    _currentScreen.value = Screen.MAIN
  }

  fun clearTargetFeedPostId() {
    _targetFeedPostId.value = null
  }

  fun openReelPost(postId: String) {
    if (postId.isBlank()) return
    _targetReelPostId.value = postId
    _selectedTab.value = MainTab.VYBES
    screenBackStack.clear()
    _currentScreen.value = Screen.MAIN
  }

  fun clearTargetReelPostId() {
    _targetReelPostId.value = null
  }

  fun navigateBack(): Boolean {
    if (_currentScreen.value == Screen.USER_PROFILE) {
      _profileLookupError.value = null
      if (userProfileBackStack.isNotEmpty()) {
        _selectedUserProfile.value = userProfileBackStack.removeLast()
        return true
      }
      _selectedUserProfile.value = null
      while (screenBackStack.isNotEmpty() && screenBackStack.last() == Screen.USER_PROFILE) {
        screenBackStack.removeAt(screenBackStack.lastIndex)
      }
    }
    if (_currentScreen.value == Screen.PASSWORD_RECOVERY) {
      exitPasswordRecoveryToLogin()
      return true
    }
    if (screenBackStack.isNotEmpty()) {
      _currentScreen.value = screenBackStack.removeAt(screenBackStack.size - 1)
      return true
    } else if (_currentScreen.value != Screen.MAIN && _currentScreen.value != Screen.AUTH) {
      _currentScreen.value = if (repository.isLoggedIn.value) Screen.MAIN else Screen.AUTH
      return true
    } else if (_currentScreen.value == Screen.MAIN && _selectedTab.value != MainTab.FEED) {
      _selectedTab.value = MainTab.FEED
      return true
    }
    return false
  }

  fun closeUserProfileOrBack(): Boolean {
    _profileLookupError.value = null
    if (_currentScreen.value == Screen.USER_PROFILE) {
      return navigateBack()
    }
    userProfileBackStack.clear()
    _selectedUserProfile.value = null
    if (_currentScreen.value == Screen.MAIN && _selectedTab.value == MainTab.PROFILE) {
      _selectedTab.value = MainTab.FEED
      return true
    }
    return navigateBack()
  }

  fun selectTab(tab: MainTab) {
    if (_selectedTab.value == tab && tab == MainTab.FEED && _currentScreen.value == Screen.MAIN) {
      triggerFeedRefresh()
    }
    if (tab == MainTab.INBOX || tab == MainTab.EXPLORE || tab == MainTab.PROFILE) {
      refreshAllData()
    }
    if (tab == MainTab.PROFILE) {
      userProfileBackStack.clear()
      _selectedUserProfile.value = null
      _profileLookupError.value = null
    }
    _selectedTab.value = tab
    if (_currentScreen.value != Screen.MAIN) {
      screenBackStack.removeAll { it == Screen.USER_PROFILE }
      _currentScreen.value = Screen.MAIN
    }
  }

  fun openConversation(conversation: Conversation) {
    _selectedConversation.value = conversation
    navigateTo(Screen.CHAT_DETAIL)
  }

  fun openShopDetail(shop: VybeShop) {
    _selectedShop.value = shop
    navigateTo(Screen.SHOP_DETAIL)
  }

  fun openUserProfile(user: User) {
    if (user.isDeactivated) {
      _selectedUserProfile.value = null
      _profileLookupError.value = "This VYBE profile is unavailable or deactivated."
      navigateTo(Screen.USER_PROFILE)
      return
    }
    _profileLookupError.value = null
    val me = repository.currentUser.value
    val resolvedTarget = if (me != null && me.id.equals(user.id, ignoreCase = true)) {
      me
    } else {
      repository.registerDiscoveredUser(user)
    }
    val currentPeer = _selectedUserProfile.value
    if (
      _currentScreen.value == Screen.USER_PROFILE &&
      currentPeer != null &&
      !currentPeer.id.equals(resolvedTarget.id, ignoreCase = true)
    ) {
      userProfileBackStack.addLast(currentPeer)
    }
    _selectedUserProfile.value = resolvedTarget
    navigateTo(Screen.USER_PROFILE)
  }

  fun setSearchQuery(query: String) {
    _searchQuery.value = query
    remoteSearchJob?.cancel()
    _exploreSearchError.value = null
    val trimmed = query.trim()
    if (trimmed.length >= 2) {
      remoteSearchJob = viewModelScope.launch {
        delay(280)
        _isSearchingExplore.value = true
        val res = repository.searchExploreRemoteWithStatus(trimmed)
        _isSearchingExplore.value = false
        if (res.isFailure) {
          _exploreSearchError.value = res.exceptionOrNull()?.message ?: "Unable to search VYBE right now."
        }
      }
    } else {
      _isSearchingExplore.value = false
    }
  }

  fun retryExploreSearch() {
    val current = _searchQuery.value.trim()
    if (current.length >= 2) {
      setSearchQuery(current)
    }
  }

  fun toggleDarkMode() {
    isDarkMode.value = !isDarkMode.value
    repository.setThemeMode(if (isDarkMode.value) AppThemeMode.DARK else AppThemeMode.LIGHT)
  }

  fun setThemeMode(mode: AppThemeMode) {
    repository.setThemeMode(mode)
    isDarkMode.value = (mode != AppThemeMode.LIGHT)
  }

  // --- Privacy & Social Graph ---
  fun canViewUserContent(user: User): Boolean = repository.canViewUserContent(user)
  fun checkMessagingEligibility(peerUser: User): MessagingEligibility = repository.checkMessagingEligibility(peerUser)
  fun setAccountPrivate(isPrivate: Boolean) = repository.setAccountPrivate(isPrivate)
  fun setMessagePrivacy(privacy: String) = repository.setMessagePrivacy(privacy)
  fun toggleFollowUser(targetUserId: String): Boolean = repository.toggleFollowUser(targetUserId)
  fun respondToFollowRequest(requesterUserId: String, approve: Boolean) = repository.respondToFollowRequest(requesterUserId, approve)
  fun removeFollowerUser(followerUserId: String): Boolean = repository.removeFollowerUser(followerUserId)
  fun dismissSuggestedUser(targetUserId: String) = repository.dismissSuggestedUser(targetUserId)
  fun restoreDismissedSuggestions() = repository.restoreDismissedSuggestions()

  fun loadFollowersList(userId: String) {
    loadFollowListInternal(userId, fetchFollowers = true)
  }

  fun loadFollowingList(userId: String) {
    loadFollowListInternal(userId, fetchFollowers = false)
  }

  fun clearFollowList() {
    followListJob?.cancel()
    _followListState.value = FollowListUiState.Idle
  }

  private fun loadFollowListInternal(userId: String, fetchFollowers: Boolean) {
    followListJob?.cancel()
    _followListState.value = FollowListUiState.Loading
    followListJob = viewModelScope.launch {
      val result = repository.fetchFollowListUsers(userId, fetchFollowers = fetchFollowers)
      _followListState.value = result.fold(
        onSuccess = { users -> FollowListUiState.Success(users) },
        onFailure = { err ->
          FollowListUiState.Error(err.message ?: "Unable to load connections.")
        }
      )
    }
  }

  // --- VYBE Matches ---
  fun addVybeMatch(user: User) = repository.addVybeMatch(user)
  fun removeVybeMatch(userId: String) = repository.removeVybeMatch(userId)
  fun isVybeMatch(userId: String): Boolean = repository.isVybeMatch(userId)

  // --- Posts, Comments & Reactions ---
  fun toggleLike(postId: String) = repository.toggleLikePost(postId)
  fun ensurePostLoved(postId: String) = repository.ensurePostReacted(postId, VybeReaction.VYBE)
  fun toggleSave(postId: String) = repository.toggleSavePost(postId)
  fun archivePost(postId: String) = repository.archivePost(postId)
  fun restoreArchivedPost(postId: String) = repository.restoreArchivedPost(postId)
  fun reactToPost(postId: String, reaction: VybeReaction) = repository.reactToPost(postId, reaction)
  fun loadCommentsForPost(postId: String) = repository.loadCommentsForPost(postId)
  fun addComment(postId: String, text: String) = repository.addComment(postId, text)
  fun toggleCommentLike(postId: String, commentId: String) = repository.toggleCommentLike(postId, commentId)
  fun reactToComment(postId: String, commentId: String, reaction: VybeReaction) = repository.reactToComment(postId, commentId, reaction)

  suspend fun publishPostAwait(
    caption: String,
    mood: MoodType?,
    mediaType: MediaType = MediaType.TEXT,
    imageUrl: String? = null,
    isVybes: Boolean = false,
    locationName: String? = null,
    latitude: Double? = null,
    longitude: Double? = null,
    audioTrackTitle: String? = null,
    preferredAspectRatio: Float? = null,
    musicAttachment: MusicAttachment? = null
  ): Result<Post> {
    val result = repository.publishPostAwait(
      caption = caption,
      mood = mood,
      mediaType = mediaType,
      imageUrl = imageUrl,
      isVybes = isVybes,
      isUnfiltered = false,
      locationName = locationName,
      latitude = latitude,
      longitude = longitude,
      audioTrackTitle = audioTrackTitle,
      preferredAspectRatio = preferredAspectRatio,
      musicAttachment = musicAttachment
    )
    if (result.isSuccess) {
      navigateBack()
    }
    return result
  }

  fun createPost(
    caption: String,
    mood: MoodType?,
    mediaType: MediaType = MediaType.TEXT,
    imageUrl: String? = null,
    isVybes: Boolean = false,
    locationName: String? = null,
    latitude: Double? = null,
    longitude: Double? = null,
    audioTrackTitle: String? = null,
    preferredAspectRatio: Float? = null,
    musicAttachment: MusicAttachment? = null
  ) {
    repository.createPost(
      caption = caption,
      mood = mood,
      mediaType = mediaType,
      imageUrl = imageUrl,
      isVybes = isVybes,
      locationName = locationName,
      latitude = latitude,
      longitude = longitude,
      audioTrackTitle = audioTrackTitle,
      preferredAspectRatio = preferredAspectRatio,
      musicAttachment = musicAttachment
    )
    navigateBack()
  }

  fun deletePost(postId: String) = repository.deletePost(postId)
  fun recordPostView(postId: String) = repository.recordPostView(postId)

  fun startConversationWithUser(user: User, onDenied: ((String) -> Unit)? = null) {
    val eligibility = repository.checkMessagingEligibility(user)
    if (eligibility is MessagingEligibility.Denied) {
      _uiBannerMessage.value = eligibility.reason
      onDenied?.invoke(eligibility.reason)
      return
    }
    // Open conversation immediately for zero-latency UX; getOrCreateConversation resolves the remote UUID
    // in the background while preserving any messages sent before resolution completes.
    val immediateConv = repository.getOrCreateConversation(user)
    openConversation(immediateConv)
  }

  fun toggleConversationUnread(conversationId: String) = repository.toggleConversationUnread(conversationId)
  fun selectMoodFilter(mood: MoodType?) = repository.selectMoodFilter(mood)
  fun updateUserMoodAndPulse(mood: MoodType?, pulse: LivePulseStatus) = repository.updateUserMoodAndPulse(mood, pulse)

  // --- Notifications ---
  fun markNotificationAsRead(id: String) = repository.markNotificationAsRead(id)
  fun markAllNotificationsAsRead() = repository.markAllNotificationsAsRead()
  fun markAllNotificationsRead() = repository.markAllNotificationsRead()
  fun addNotification(item: NotificationItem) = repository.addNotification(item)
  fun deleteNotification(notificationId: String) = repository.deleteNotification(notificationId)

  // --- Stories (Strict Author-Scoped Sequences with Privacy & Expiration) ---
  fun isStoryVisibleToViewer(s: Story, nowMillis: Long = System.currentTimeMillis()): Boolean {
    val myId = repository.currentUser.value?.id.orEmpty()
    val blocked = repository.blockedUserIds.value
    val following = repository.followingUserIds.value
    val matchIds = repository.vybeMatches.value.map { it.id }

    if (blocked.any { it.equals(s.author.id, ignoreCase = true) }) return false
    val exp = com.example.util.TimestampUtils.parseIsoMillis(s.expiresAtIso)
    val notExpired = if (exp != null) exp > nowMillis else s.expiresHoursRemaining > 0
    if (!notExpired) return false

    if (myId.isNotBlank() && s.author.id.equals(myId, ignoreCase = true)) return true
    val isFollowingAuthor = following.any { it.equals(s.author.id, ignoreCase = true) }
    if (s.author.isPrivate && !isFollowingAuthor) return false

    return when (s.audience) {
      StoryAudience.EVERYONE, StoryAudience.PUBLIC -> true
      StoryAudience.FOLLOWERS -> isFollowingAuthor
      StoryAudience.VYBE_MATCHES, StoryAudience.CLOSE_FRIENDS ->
        matchIds.any { it.equals(s.author.id, ignoreCase = true) }
      StoryAudience.ONLY_ME -> false
    }
  }

  fun getVisibleStoriesForAuthor(authorId: String): List<Story> {
    if (authorId.isBlank()) return emptyList()
    val nowMillis = System.currentTimeMillis()
    return repository.stories.value
      .filter { s -> s.author.id.equals(authorId, ignoreCase = true) && isStoryVisibleToViewer(s, nowMillis) }
      .sortedBy { com.example.util.TimestampUtils.parseIsoMillis(it.createdAtIso) ?: 0L }
  }

  fun openUserStorySequence(authorId: String, initialStoryId: String? = null) {
    val authorStories = getVisibleStoriesForAuthor(authorId)
    if (authorStories.isEmpty()) return

    _activeStoryAuthorId.value = authorId
    _activeStorySequence.value = authorStories

    val targetIdx = if (!initialStoryId.isNullOrBlank()) {
      authorStories.indexOfFirst { it.id == initialStoryId }.coerceAtLeast(0)
    } else {
      val firstUnviewed = authorStories.indexOfFirst { !it.isViewed }
      if (firstUnviewed >= 0) firstUnviewed else 0
    }

    _currentStoryIndex.value = targetIdx
    repository.markStoryViewed(authorStories[targetIdx].id)
    navigateTo(Screen.STORY_VIEWER)
  }

  fun openStory(story: Story) {
    openUserStorySequence(story.author.id, story.id)
  }

  fun openStoryAtIndex(index: Int) {
    val list = repository.stories.value
    if (index in list.indices) {
      val target = list[index]
      openUserStorySequence(target.author.id, target.id)
    }
  }

  fun closeStoryViewer() {
    _activeStoryAuthorId.value = null
    _activeStorySequence.value = emptyList()
    _currentStoryIndex.value = 0
    navigateBack()
  }

  fun nextStory(): Boolean {
    val authorId = _activeStoryAuthorId.value ?: return false
    val list = getVisibleStoriesForAuthor(authorId).also { _activeStorySequence.value = it }
    if (_currentStoryIndex.value < list.size - 1) {
      _currentStoryIndex.value += 1
      repository.markStoryViewed(list[_currentStoryIndex.value].id)
      return true
    }
    return false
  }

  fun prevStory(): Boolean {
    val authorId = _activeStoryAuthorId.value ?: return false
    val list = getVisibleStoriesForAuthor(authorId).also { _activeStorySequence.value = it }
    if (list.isEmpty()) return false
    if (_currentStoryIndex.value > 0) {
      _currentStoryIndex.value -= 1
      return true
    }
    return false
  }

  suspend fun publishStoryAwait(
    mediaUrl: String,
    caption: String,
    mediaType: StoryMediaType = StoryMediaType.PHOTO,
    audience: StoryAudience = StoryAudience.EVERYONE,
    musicTrackTitle: String? = null,
    location: String? = null,
    textBackgroundColor: String? = null,
    musicAttachment: MusicAttachment? = null
  ): Result<Story> = repository.publishStoryAwait(
    mediaUrl = mediaUrl,
    caption = caption,
    mediaType = mediaType,
    audience = audience,
    musicTrackTitle = musicTrackTitle,
    location = location,
    textBackgroundColor = textBackgroundColor,
    musicAttachment = musicAttachment
  )

  fun createStory(
    mediaUrl: String,
    caption: String,
    mediaType: StoryMediaType = StoryMediaType.PHOTO,
    audience: StoryAudience = StoryAudience.EVERYONE,
    musicTrackTitle: String? = null,
    location: String? = null,
    textBackgroundColor: String? = null,
    musicAttachment: MusicAttachment? = null
  ) = repository.createStory(
    mediaUrl = mediaUrl,
    caption = caption,
    mediaType = mediaType,
    audience = audience,
    musicTrackTitle = musicTrackTitle,
    location = location,
    textBackgroundColor = textBackgroundColor,
    musicAttachment = musicAttachment
  )

  fun markStoryViewed(storyId: String) = repository.markStoryViewed(storyId)
  fun loadStoryViewers(storyId: String) = repository.loadStoryViewers(storyId)
  fun addStoryComment(storyId: String, commentText: String) = repository.addStoryComment(storyId, commentText)
  fun toggleStoryLike(storyId: String) = repository.toggleStoryLike(storyId)
  fun reactToStory(storyId: String, reaction: VybeReaction) = repository.reactToStory(storyId, reaction)
  fun deleteStory(storyId: String) = repository.deleteStory(storyId)

  // --- Messaging & Calls ---
  fun sendDirectMessage(conversationId: String, text: String) = repository.sendDirectMessage(conversationId, text)

  fun sendExtendedDirectMessage(
    convId: String,
    text: String,
    mediaUrl: String? = null,
    mediaType: String = "TEXT",
    fileName: String? = null,
    locationCoordinates: String? = null,
    replyToId: String? = null,
    replyToText: String? = null,
    replyToSenderName: String? = null
  ) = repository.sendExtendedDirectMessage(convId, text, mediaUrl, mediaType, fileName, locationCoordinates, replyToId, replyToText, replyToSenderName)

  fun editDirectMessage(convId: String, msgId: String, text: String) = repository.editDirectMessage(convId, msgId, text)
  fun deleteMessageForMe(convId: String, msgId: String) = repository.deleteMessageForMe(convId, msgId)
  fun deleteMessageForEveryone(convId: String, msgId: String) = repository.deleteMessageForEveryone(convId, msgId)
  fun addMessageReaction(convId: String, msgId: String, emoji: String) = repository.addMessageReaction(convId, msgId, emoji)
  fun setHiddenChatPin(pin: String) = repository.setHiddenChatPin(pin)
  fun verifyHiddenChatPin(pin: String): Boolean = repository.verifyHiddenChatPin(pin)
  fun hasHiddenChatPinSet(): Boolean = repository.hasHiddenChatPinSet()
  fun toggleHideConversation(convId: String) = repository.toggleHideConversation(convId)
  fun markConversationAsRead(convId: String) = repository.markConversationAsRead(convId)
  fun sendTypingIndicator(convId: String, recipientUserId: String, isTyping: Boolean) = repository.sendTypingIndicator(convId, recipientUserId, isTyping)
  fun deleteConversation(convId: String) = repository.deleteConversation(convId)
  fun addGroupMember(convId: String, user: User) = repository.addGroupMember(convId, user)
  fun removeGroupMember(convId: String, userId: String) = repository.removeGroupMember(convId, userId)
  fun sendVoiceMessage(convId: String, duration: String = "0:08") = repository.sendVoiceMessage(convId, duration)
  fun createGroupConversation(name: String, members: List<User>) = repository.createGroupConversation(name, members)
  fun updateGroupAvatar(convId: String, avatarUrl: String) = repository.updateGroupAvatar(convId, avatarUrl)
  fun updateChatNickname(convId: String, nickname: String) = repository.updateChatNickname(convId, nickname)
  fun updateChatTheme(convId: String, theme: String) = repository.updateChatTheme(convId, theme)
  fun retrySendMessage(convId: String, messageIdOrClientId: String) = repository.retrySendMessage(convId, messageIdOrClientId)
  fun toggleMuteChat(convId: String) = repository.toggleMuteChat(convId)
  fun toggleBlockUser(userId: String) = repository.toggleBlockUser(userId)
  fun unblockUser(userId: String) = repository.unblockUser(userId)
  fun toggleRestrictUser(userId: String) = repository.toggleRestrictUser(userId)
  fun searchUserByVybeId(query: String): User? = repository.searchUserByVybeId(query)
  fun searchUsers(query: String): List<User> = repository.searchUsers(query)
  fun getOrCreateConversation(peerUser: User): Conversation = repository.getOrCreateConversation(peerUser)
  fun syncMessagesForConversation(convId: String) = repository.syncMessagesForConversation(convId)
  fun syncConversations() = repository.syncConversationsQuick()
  suspend fun submitReport(targetType: String, targetId: String, reason: String, details: String = "") =
    repository.submitReport(targetType, targetId, reason, details)

  fun initiateCall(peer: User, isVideo: Boolean): CallAvailabilityResult {
    val result = repository.initiateCall(peer, isVideo)
    if (result is CallAvailabilityResult.Available) {
      navigateTo(Screen.CALL_SCREEN)
    }
    return result
  }
  fun startVoiceCall(peer: User) { initiateCall(peer, isVideo = false) }
  fun startVideoCall(peer: User) { initiateCall(peer, isVideo = true) }
  fun openIncomingCallScreen() { navigateTo(Screen.CALL_SCREEN) }
  fun acceptCall() {
    repository.acceptCall()
    if (_currentScreen.value != Screen.CALL_SCREEN) {
      navigateTo(Screen.CALL_SCREEN)
    }
  }
  fun declineCall() {
    repository.declineCall()
    if (_currentScreen.value == Screen.CALL_SCREEN) {
      navigateBack()
    }
  }
  fun endCall() {
    repository.endCall()
    if (_currentScreen.value == Screen.CALL_SCREEN) {
      navigateBack()
    }
  }
  fun onCallAudioPermissionReady() = repository.onCallAudioPermissionReady()
  fun toggleCallMute() = repository.toggleCallMute()
  fun toggleCallSpeaker() = repository.toggleCallSpeaker()
  fun toggleCallCamera() = repository.toggleCallCamera()
  fun switchCallCamera() = repository.switchCallCamera()
  fun pushLocalVideoFrame(jpegBytes: ByteArray) = repository.pushLocalVideoFrame(jpegBytes)

  // --- Profile, Auth & Preserved Spaces ---
  fun updateProfilePhoto(avatarUrl: String) = repository.updateProfilePhoto(avatarUrl)
  fun updateProfileBanner(coverUrl: String) = repository.updateProfileBanner(coverUrl)
  fun checkUserIdAvailability(requestedId: String) = repository.checkUserIdAvailability(requestedId)
  suspend fun checkUsernameAvailabilityRemote(requestedUsername: String): Pair<Boolean, String> =
    repository.checkUsernameAvailabilityRemote(requestedUsername)

  fun updateAccountProfile(
    firstName: String,
    lastName: String,
    requestedUserId: String,
    email: String,
    phone: String,
    bio: String,
    avatarUrl: String? = null,
    profileVideoUrl: String? = null,
    coverUrl: String? = null
  ) = repository.updateAccountProfile(
    firstName = firstName,
    lastName = lastName,
    username = requestedUserId,
    email = email,
    phone = phone,
    bio = bio,
    profileVideoUrl = profileVideoUrl,
    avatarUrl = avatarUrl,
    coverUrl = coverUrl
  )

  fun refreshCurrentUserRole(onComplete: ((UserRole) -> Unit)? = null) {
    viewModelScope.launch {
      val verifiedRole = repository.refreshCurrentUserRole()
      onComplete?.invoke(verifiedRole)
    }
  }

  suspend fun verifyOtp(email: String, token: String, type: String = "signup"): Pair<Boolean, String> {
    val result = repository.verifyOtp(email, token, type)
    if (result.first && !result.second.startsWith("EMAIL_VERIFIED_NEEDS_PHONE")) {
      val verifiedRole = repository.currentUser.value?.role ?: UserRole.USER
      val isAdminPortal = repository.adminIdentity.value.isAdmin || verifiedRole.isAdminAccess
      _currentScreen.value = if (isAdminPortal) Screen.ADMIN_CONSOLE else Screen.MAIN
    }
    return result
  }

  suspend fun resendEmailVerificationCode(email: String): Pair<Boolean, String> =
    repository.resendEmailVerificationCode(email)

  suspend fun requestPhoneVerificationCode(phone: String): Pair<Boolean, String> =
    repository.requestPhoneVerificationCode(phone)

  suspend fun verifyPhoneOtpCode(phone: String, code: String): Pair<Boolean, String> {
    val result = repository.verifyPhoneOtpCode(phone, code)
    if (result.first && !result.second.startsWith("PHONE_VERIFIED_NEEDS_EMAIL") && repository.isLoggedIn.value) {
      val verifiedRole = repository.currentUser.value?.role ?: UserRole.USER
      val isAdminPortal = repository.adminIdentity.value.isAdmin || verifiedRole.isAdminAccess
      _currentScreen.value = if (isAdminPortal) Screen.ADMIN_CONSOLE else Screen.MAIN
    }
    return result
  }

  suspend fun sendPasswordReset(email: String): Pair<Boolean, String> = repository.sendPasswordReset(email)
  suspend fun resetPasswordWithOtp(email: String, otp: String, newPass: String): Pair<Boolean, String> =
    repository.resetPasswordWithOtp(email, otp, newPass)

  suspend fun loginWithSupabase(identifier: String, pass: String): Pair<Boolean, String> {
    val result = repository.loginWithSupabase(identifier, pass)
    if (result.first) {
      val verifiedRole = repository.currentUser.value?.role ?: UserRole.USER
      val isAdminPortal = repository.adminIdentity.value.isAdmin || verifiedRole.isAdminAccess
      _currentScreen.value = if (isAdminPortal) Screen.ADMIN_CONSOLE else Screen.MAIN
    }
    return result
  }

  suspend fun registerWithSupabase(
    username: String,
    email: String,
    password: String,
    firstName: String,
    lastName: String,
    phone: String,
    dob: String,
    termsAccepted: Boolean
  ): Pair<Boolean, String> {
    val result = repository.registerWithSupabase(username, email, password, firstName, lastName, phone, dob, termsAccepted)
    if (result.first && !result.second.startsWith("NEEDS_OTP")) {
      val verifiedRole = repository.currentUser.value?.role ?: UserRole.USER
      val isAdminPortal = repository.adminIdentity.value.isAdmin || verifiedRole.isAdminAccess
      _currentScreen.value = if (isAdminPortal) Screen.ADMIN_CONSOLE else Screen.MAIN
    }
    return result
  }

  fun register(username: String, email: String, dob: String, firstName: String = "", lastName: String = "", phone: String = ""): Pair<Boolean, String> {
    val result = repository.registerAccount(firstName, lastName, username, email, phone, dob)
    if (result.first) {
      _currentScreen.value = Screen.MAIN
    }
    return result
  }

  fun login(identifier: String, pass: String): Boolean {
    val success = repository.loginUser(identifier, pass)
    if (success) _currentScreen.value = Screen.MAIN
    return success
  }

  fun logout() {
    repository.logout()
    screenBackStack.clear()
    _currentScreen.value = Screen.AUTH
  }

  fun deactivateAccount() {
    repository.deactivateAccount { ok, _ ->
      if (ok) {
        screenBackStack.clear()
        _currentScreen.value = Screen.AUTH
      }
    }
  }

  // --- Remaining Preserved Delegations ---
  fun setSpiritualMode(enabled: Boolean) = repository.setSpiritualMode(enabled)
  fun toggleSpiritualMode() = repository.toggleSpiritualMode()
  fun addGratitudeEntry(entry: String) = repository.addGratitudeEntry(entry)
  fun addIntention(text: String) = repository.addIntention(text)
  fun toggleIntentionFulfilled(id: String) = repository.toggleIntentionFulfilled(id)
  fun joinUnloadRoom(room: UnloadRoom) { repository.joinUnloadRoom(room); navigateTo(Screen.UNLOAD_VIEW) }
  suspend fun joinRoomByCode(code: String): Result<UnloadRoom> {
    val res = repository.joinRoomByCode(code)
    if (res.isSuccess) {
      navigateTo(Screen.UNLOAD_VIEW)
    }
    return res
  }
  fun leaveUnloadRoom() { repository.leaveUnloadRoom(); navigateBack() }
  fun sendUnloadMessage(roomId: String, text: String, isAnonymous: Boolean) = repository.sendUnloadMessage(roomId, text, isAnonymous)
  fun createUnloadRoom(title: String, description: String, topicTag: String, mode: UnloadRoomMode, durationMinutes: Int, capacity: Int, scheduledTime: String, joinerMessage: String, termsAgreed: Boolean) =
    repository.createUnloadRoom(title, description, topicTag, mode, durationMinutes, capacity, scheduledTime, joinerMessage, termsAgreed)
  fun updateUnloadRoom(roomId: String, title: String, description: String, topicTag: String, mode: UnloadRoomMode, durationMinutes: Int, capacity: Int) =
    repository.updateUnloadRoom(roomId, title, description, topicTag, mode, durationMinutes, capacity)
  fun deleteUnloadRoom(roomId: String) = repository.deleteUnloadRoom(roomId)

  // --- Live Zone Broadcast & Viewing ---
  fun openGoLiveStudio() {
    navigateTo(Screen.LIVE_STUDIO)
  }
  fun startLiveBroadcast(title: String, category: String) {
    repository.startLiveBroadcast(title, category)
    if (_currentScreen.value != Screen.LIVE_STUDIO) {
      navigateTo(Screen.LIVE_STUDIO)
    }
  }
  fun joinLiveBroadcast(stream: LiveStreamSession) {
    repository.joinLiveBroadcast(stream)
    navigateTo(Screen.LIVE_STUDIO)
  }
  fun leaveOrEndLiveBroadcast() {
    repository.leaveOrEndLiveBroadcast()
    if (_currentScreen.value == Screen.LIVE_STUDIO) {
      navigateBack()
    }
  }
  fun sendLiveBroadcastComment(content: String) = repository.sendLiveBroadcastComment(content)
  fun pushLiveBroadcastFrame(jpegBytes: ByteArray) = repository.pushLiveBroadcastFrame(jpegBytes)

  fun createUnfilteredPost(caption: String, imageUrl: String) = repository.createUnfilteredPost(caption, imageUrl)
  suspend fun publishUnfilteredPostAwait(caption: String, rawCameraUri: String, mood: MoodType? = null): Result<Post> =
    repository.publishUnfilteredPostAwait(caption, rawCameraUri, mood)
  fun addUnfilteredComment(postId: String, text: String) = repository.addUnfilteredComment(postId, text)
  fun submitDoubleTakeAnswer(promptId: String, answer: String) = repository.submitDoubleTakeAnswer(promptId, answer)
  fun createDoubleTakePrompt(question: String, category: String, optA: String, optB: String, peer: User, isPublic: Boolean = false) =
    repository.createDoubleTakePrompt(question, category, optA, optB, peer, isPublic)
  fun submitPublicDoubleTakeAnswer(promptId: String, answer: String) = repository.submitPublicDoubleTakeAnswer(promptId, answer)
  fun connectWithPublicDoubleTakeAnswer(promptId: String, answerId: String) = repository.connectWithPublicDoubleTakeAnswer(promptId, answerId)
  fun deleteDoubleTakePrompt(promptId: String) = repository.deleteDoubleTakePrompt(promptId)
  fun acceptDoubleTakeMatch(promptId: String) = repository.acceptDoubleTakeMatch(promptId)
  fun votePrediction(predictionId: String, optionId: Int) = repository.votePrediction(predictionId, optionId)
  fun createPredictionPoll(title: String, category: String, durationHours: Int, options: List<String>) =
    repository.createPredictionPoll(title, category, durationHours, options)
  fun deletePredictionPoll(pollId: String) = repository.deletePredictionPoll(pollId)
  fun createTimeCapsule(title: String, message: String, recipient: String, unlockDate: String) {
    repository.createTimeCapsule(title, message, recipient, unlockDate)
    navigateBack()
  }
  fun unlockTimeCapsule(capsuleId: String) = repository.unlockTimeCapsule(capsuleId)
  fun respondToCapsuleInvitation(capsuleId: String, accept: Boolean) = repository.respondToCapsuleInvitation(capsuleId, accept)
  fun addShopReview(shopId: String, rating: Int, text: String) = repository.addShopReview(shopId, rating, text)
  fun submitBusinessApplication(name: String, cat: String, gst: String, email: String, phone: String, addr: String) =
    repository.submitBusinessApplication(name, cat, gst, email, phone, addr)
  fun reviewBusinessApplication(
    appId: String,
    status: BusinessVerificationStatus,
    notes: String,
    onComplete: ((Boolean, String?) -> Unit)? = null
  ) = repository.reviewBusinessApplication(appId, status, notes, onComplete)
  fun activateBusinessShop(shopId: String) = repository.activateBusinessShop(shopId)
  fun submitAdminAction(
    reportId: String,
    action: ReportStatus,
    notes: String? = null,
    onComplete: ((Boolean, String?) -> Unit)? = null
  ) = repository.submitAdminReportAction(reportId, action, notes, onComplete)
  fun sendCrossedPathRequest(encounterId: String) = repository.sendCrossedPathRequest(encounterId)
  fun createCrossedPathEncounter(
    type: CrossedPathType,
    venueOrEventName: String,
    broadLocation: String,
    description: String,
    photoUrl: String? = null
  ) = repository.createCrossedPathEncounter(type, venueOrEventName, broadLocation, description, photoUrl)
  fun submitSupportTicket(
    category: String,
    subject: String,
    message: String,
    priority: String = "NORMAL",
    onComplete: ((Boolean, String?) -> Unit)? = null
  ) = repository.submitSupportTicket(category, subject, message, priority, onComplete)
  fun replySupportTicket(
    ticketId: String,
    message: String,
    isStaffReply: Boolean,
    nextStatus: String? = null,
    onComplete: ((Boolean, String?) -> Unit)? = null
  ) = repository.replySupportTicket(ticketId, message, isStaffReply, nextStatus, onComplete)
  fun updateSupportTicketStatus(
    ticketId: String,
    status: String,
    resolutionNotes: String? = null,
    onComplete: ((Boolean, String?) -> Unit)? = null
  ) = repository.updateSupportTicketStatus(ticketId, status, resolutionNotes, onComplete)
  fun submitModerationAppeal(
    targetType: String,
    targetId: String,
    reason: String,
    evidenceUrl: String? = null,
    onComplete: ((Boolean, String?) -> Unit)? = null
  ) = repository.submitModerationAppeal(targetType, targetId, reason, evidenceUrl, onComplete)
  fun reviewModerationAppeal(
    appealId: String,
    decision: String,
    notes: String? = null,
    onComplete: ((Boolean, String?) -> Unit)? = null
  ) = repository.reviewModerationAppeal(appealId, decision, notes, onComplete)
  fun refreshPlatformConfig() = repository.refreshPlatformConfig()
  fun refreshAdminConsole() = repository.triggerAdminConsoleRefresh()
  fun savePlatformConfig(config: PlatformConfig, onComplete: ((Boolean, String?) -> Unit)? = null) =
    repository.savePlatformConfig(config, onComplete)
  fun updateTimeManagement(breakMinutes: Int, isEnabled: Boolean) = repository.updateTimeManagement(breakMinutes, isEnabled)
  fun logoutDevice(sessionId: String) = repository.logoutDevice(sessionId)
  fun updateNotificationPreferences(prefs: NotificationPreferences) = repository.updateNotificationPreferences(prefs)
  fun sendTestPhoneNotification(): Boolean = repository.sendTestPhoneNotification()
  val isRealtimeConnected = com.example.notifications.VybeRealtimePushManager.isRealtimeConnected
  val inAppRealtimeBannerEvents = com.example.notifications.VybeRealtimePushManager.inAppBannerEvents

  fun sendAdminBroadcastNotification(
    title: String,
    body: String,
    destination: String = "NOTIFICATIONS",
    mediaUrl: String? = null,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
  ) {
    repository.sendAdminBroadcastNotification(title, body, destination, mediaUrl, onResult)
  }

  // --- Central Admin Control Center Operations ---
  fun setAdminSubRole(role: AdminSubRole) = repository.setAdminSubRole(role)
  fun updateAppSettings(settings: AdminAppSettings) = repository.updateAppSettings(settings)
  fun pingIntegration(integrationId: String) = repository.pingIntegration(integrationId)
  fun toggleAdCampaignStatus(campaignId: String) = repository.toggleAdCampaignStatus(campaignId)
  fun archiveAdCampaign(campaignId: String) = repository.archiveAdCampaign(campaignId)
  fun createAdCampaign(campaign: AdCampaign) = repository.createAdCampaign(campaign)
  fun suspendUser(userId: String, hours: Int, reason: String) = repository.suspendUser(userId, hours, reason)
  fun unsuspendUser(userId: String) = repository.unsuspendUser(userId)
  fun banUser(userId: String, reason: String) = repository.banUser(userId, reason)
  fun unbanUser(userId: String) = repository.unbanUser(userId)
  fun toggleFoundingCreatorBadge(userId: String) = repository.toggleFoundingCreatorBadge(userId)
  fun toggleCreatorSpotlight(userId: String) = repository.toggleCreatorSpotlight(userId)
  fun handleAccountDeletionRequest(userId: String, approve: Boolean) = repository.handleAccountDeletionRequest(userId, approve)
  fun takeDownReportedContent(reportId: String, targetId: String, targetType: ReportTargetType) =
    repository.takeDownReportedContent(reportId, targetId, targetType)
  fun refreshAdminStats() = repository.refreshAdminStats()

  fun openRealtimeBannerEvent(event: com.example.notifications.RealtimeInAppBannerEvent) {
    val bundle = Bundle().apply {
      putString("destination", event.destination)
      putString("type", event.type)
      event.targetId?.let { putString("target_id", it) }
      event.conversationId?.let { putString("conversation_id", it) }
      event.notificationId?.let { putString("notification_id", it) }
    }
    handleNotificationPayload(bundle)
  }

  fun completeOnboarding() = repository.completeOnboarding()

  // --- Community Zone ---
  fun openCommunityZone() {
    repository.fetchCommunities()
    navigateTo(Screen.COMMUNITY_ZONE)
  }
  fun fetchCommunities() = repository.fetchCommunities()
  fun openCommunity(community: Community) = repository.openCommunity(community)
  fun closeActiveCommunity() = repository.closeActiveCommunity()
  fun createCommunity(name: String, description: String, category: String, isPrivate: Boolean) =
    repository.createCommunity(name, description, category, isPrivate)
  fun toggleJoinCommunity(communityId: String) = repository.toggleJoinCommunity(communityId)
  fun createCommunityPost(communityId: String, title: String, content: String, mediaUri: Uri? = null) =
    repository.createCommunityPost(communityId, title, content, mediaUri)
  fun editCommunityPost(postId: String, newTitle: String, newContent: String) =
    repository.editCommunityPost(postId, newTitle, newContent)
  fun deleteCommunityPost(postId: String) = repository.deleteCommunityPost(postId)
  fun toggleLikeCommunityPost(postId: String) = repository.toggleLikeCommunityPost(postId)
  fun fetchCommunityComments(postId: String) = repository.fetchCommunityComments(postId)
  fun addCommunityComment(postId: String, content: String) = repository.addCommunityComment(postId, content)
  fun fetchCommunityMembers(communityId: String) = repository.fetchCommunityMembers(communityId)
  fun updateCommunityMember(communityId: String, targetUserId: String, role: String?, status: String?) =
    repository.updateCommunityMember(communityId, targetUserId, role, status)
  fun removeCommunityMember(communityId: String, targetUserId: String) =
    repository.removeCommunityMember(communityId, targetUserId)

  // --- Music Track Page & Discovery ---
  fun openMusicTrackPage(attachment: MusicAttachment) {
    com.example.util.music.MusicPreviewController.stop()
    val sanitized = attachment.sanitized()
    _selectedMusicTrackAttachment.value = sanitized
    // Immediate local matches so UI renders responsively
    _trackPageReels.value = repository.posts.value.filter { post ->
      !post.isArchived && post.musicAttachment?.trackId == sanitized.trackId
    }
    navigateTo(Screen.MUSIC_TRACK_DETAIL)
    refreshMusicTrackReels(sanitized.trackId)
  }

  fun refreshMusicTrackReels(trackId: String = _selectedMusicTrackAttachment.value?.trackId.orEmpty()) {
    if (trackId.isBlank()) return
    viewModelScope.launch {
      _isLoadingTrackPage.value = true
      try {
        _trackPageReels.value = repository.fetchReelsForMusicTrack(trackId)
      } finally {
        _isLoadingTrackPage.value = false
      }
    }
  }

  fun useTrackInReel(track: LicensedMusicTrack) {
    com.example.util.music.MusicPreviewController.stop()
    _pendingComposerMusicTrack.value = track
    navigateTo(Screen.CREATE_POST)
  }

  fun consumePendingComposerMusicTrack(): LicensedMusicTrack? {
    val track = _pendingComposerMusicTrack.value
    _pendingComposerMusicTrack.value = null
    return track
  }

  // --- VYBE 2.1: Explore & Profile 2.1 Delegations ---
  val searchHistory = repository.searchHistory
  fun addSearchQueryToHistory(query: String) = repository.addSearchQueryToHistory(query)
  fun removeSearchQueryFromHistory(query: String) = repository.removeSearchQueryFromHistory(query)
  fun clearSearchHistory() = repository.clearSearchHistory()
  fun recordProfileView(targetUserId: String) {
    repository.recordProfileView(targetUserId)
    if (_selectedUserProfile.value?.id == targetUserId) {
      _selectedUserProfile.value = repository.allUsers.value.firstOrNull { it.id == targetUserId }
    }
  }
  fun updateExtendedProfile(
    displayName: String,
    bio: String,
    location: String,
    website: String,
    interests: List<String>,
    avatarUrl: String?,
    coverUrl: String?,
    isPrivate: Boolean,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) {
    repository.updateExtendedProfile(
      displayName = displayName,
      bio = bio,
      location = location,
      website = website,
      interests = interests,
      avatarUrl = avatarUrl,
      coverUrl = coverUrl,
      isPrivate = isPrivate,
      onComplete = { ok, err ->
        val meId = repository.currentUser.value?.id
        if (_selectedUserProfile.value?.id == meId) {
          _selectedUserProfile.value = repository.currentUser.value
        }
        onResult?.invoke(ok, err)
      }
    )
    val meId = repository.currentUser.value?.id
    if (_selectedUserProfile.value?.id == meId) {
      _selectedUserProfile.value = repository.currentUser.value
    }
  }
  fun togglePinPost(postId: String) {
    repository.togglePinPost(postId)
    val meId = repository.currentUser.value?.id
    if (_selectedUserProfile.value?.id == meId) {
      _selectedUserProfile.value = repository.currentUser.value
    }
  }

  override fun onCleared() {
    com.example.util.music.MusicPreviewController.stop()
    super.onCleared()
  }
}
