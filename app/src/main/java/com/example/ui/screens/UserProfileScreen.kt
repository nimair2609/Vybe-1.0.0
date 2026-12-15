package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.MediaType
import com.example.data.model.User
import com.example.ui.FollowListUiState
import com.example.ui.MainTab
import com.example.ui.Screen
import com.example.ui.VybeViewModel
import com.example.ui.components.ProfileQrCodeDialog
import com.example.ui.components.VerificationBadge
import com.example.ui.components.VybeAvatar
import com.example.ui.components.VybeEmptyState
import com.example.ui.components.VybeErrorRetryBanner
import com.example.ui.components.VybeFollowButton
import com.example.ui.components.VybeInboxSkeleton
import com.example.ui.components.VybeModeSwitch
import com.example.ui.components.VybePrimaryButton
import com.example.ui.components.VybeProfileSkeleton
import com.example.ui.components.VybeSecondaryButton
import com.example.ui.components.VybeSurfaceCard
import com.example.ui.components.VybeUnderlineTabs
import com.example.ui.components.contrastingContentColor
import com.example.ui.theme.*
import com.example.util.MediaUtils
import com.example.util.ProfileInputValidator
import com.example.util.QrCodeGenerator
import com.example.util.TimestampUtils
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileScreen(
  viewModel: VybeViewModel,
  forceOwnProfile: Boolean = false,
  showTopOverlay: Boolean = true
) {
  BackHandler {
    viewModel.closeUserProfileOrBack()
  }

  val palette = LocalVybePalette.current
  val experienceMode by viewModel.experienceMode.collectAsState()
  val currentScreen by viewModel.currentScreen.collectAsState()
  val selectedNavTab by viewModel.selectedTab.collectAsState()
  val profileUser by viewModel.selectedUserProfile.collectAsState()
  val isResolvingProfile by viewModel.isResolvingProfile.collectAsState()
  val profileLookupError by viewModel.profileLookupError.collectAsState()
  val currentUser by viewModel.currentUser.collectAsState()
  val posts by viewModel.posts.collectAsState()
  val followingUserIds by viewModel.followingUserIds.collectAsState()
  val requestedFollowUserIds by viewModel.requestedFollowUserIds.collectAsState()
  val followerUserIds by viewModel.followerUserIds.collectAsState()
  val blockedUserIds by viewModel.blockedUserIds.collectAsState()
  val allUsers by viewModel.allUsers.collectAsState()

  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  val isOwnProfileContext = forceOwnProfile || (currentScreen == Screen.MAIN && selectedNavTab == MainTab.PROFILE)

  val resolvedUser: User? = remember(profileUser, currentUser, allUsers, isOwnProfileContext) {
    ProfileInputValidator.resolveTargetProfileOrNull(
      isOwnProfileContext = isOwnProfileContext,
      currentUser = currentUser,
      profileUser = profileUser,
      allUsers = allUsers
    )
  }

  if (resolvedUser == null) {
    Scaffold(
      snackbarHost = { SnackbarHost(snackbarHostState) },
      containerColor = palette.canvas,
      contentWindowInsets = WindowInsets(0.dp),
      topBar = {
        if (!isOwnProfileContext && showTopOverlay) {
          com.example.ui.components.VybeSubScreenTopBar(
            title = "Profile",
            onBackClick = { viewModel.closeUserProfileOrBack() }
          )
        }
      }
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .padding(24.dp),
        contentAlignment = Alignment.Center
      ) {
        when {
          isResolvingProfile -> {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .testTag("profile_loading_state")
            ) {
              VybeProfileSkeleton()
            }
          }
          isOwnProfileContext -> {
            VybeEmptyState(
              icon = Icons.Default.AccountCircle,
              title = "Sign in to view your profile",
              subtitle = "Sign in or create a VYBE account to customize your profile, highlights, and connections.",
              actionLabel = "Sign In",
              onAction = { viewModel.navigateTo(Screen.AUTH) },
              modifier = Modifier.testTag("profile_signin_required_state")
            )
          }
          else -> {
            VybeEmptyState(
              icon = Icons.Default.PersonOff,
              title = "Profile unavailable",
              subtitle = profileLookupError ?: "This VYBE profile could not be loaded or is no longer available.",
              actionLabel = "Go Back",
              onAction = { viewModel.closeUserProfileOrBack() },
              modifier = Modifier.testTag("profile_unavailable_state")
            )
          }
        }
      }
    }
    return
  }

  val user: User = resolvedUser
  val isMe = isOwnProfileContext || (currentUser != null && currentUser!!.id.equals(user.id, ignoreCase = true))
  var previewAsVisitor by remember { mutableStateOf(false) }
  val effectiveIsMe = isMe && !previewAsVisitor

  LaunchedEffect(user.id, isMe) {
    if (!isMe) {
      viewModel.recordProfileView(user.id)
    }
  }

  val profileTabs = listOf("Posts", "Unfiltered", "Tagged", "Highlights")
  var selectedTabIndex by remember { mutableIntStateOf(0) }
  val selectedTab = profileTabs.getOrElse(selectedTabIndex) { "Posts" }

  var showEditProfileModal by remember { mutableStateOf(false) }
  var editValidationError by remember { mutableStateOf<String?>(null) }
  var isSavingProfile by remember { mutableStateOf(false) }
  var showQrDialog by remember { mutableStateOf(false) }
  var showMoreMenu by remember { mutableStateOf(false) }
  var showPhotoActionSheet by remember { mutableStateOf(false) }
  var photoActionTarget by remember { mutableStateOf<String?>(null) }
  var showReportDialog by remember { mutableStateOf(false) }
  var fullScreenImageUrl by remember { mutableStateOf<String?>(null) }
  var fullScreenImageTitle by remember { mutableStateOf("") }
  var showFollowListSheet by remember { mutableStateOf(false) }
  var followSheetTitle by remember { mutableStateOf("Followers") }
  var followSheetFetchFollowers by remember { mutableStateOf(true) }
  val followListState by viewModel.followListState.collectAsState()

  var editDisplayName by remember(user) { mutableStateOf(user.displayName) }
  var editBio by remember(user) { mutableStateOf(user.bio) }
  var editLocation by remember(user) { mutableStateOf(user.location) }
  var editWebsite by remember(user) { mutableStateOf(user.website) }
  var editInterestsText by remember(user) { mutableStateOf(user.interestTags.joinToString(", ")) }
  var editIsPrivate by remember(user) { mutableStateOf(user.isPrivate) }

  val galleryPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri: Uri? ->
    if (uri != null && isMe) {
      val mimeType = MediaUtils.detectMimeType(context, uri)
      val rawSize = try {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
      } catch (_: Exception) {
        0L
      }
      val uriStr = MediaUtils.copyUriToLocalCache(
        context,
        uri,
        prefix = if (photoActionTarget == "AVATAR") "avatar" else "banner"
      )
      val effectiveSize = if (rawSize > 0L) rawSize else {
        try {
          Uri.parse(uriStr).path?.let { java.io.File(it).length() } ?: 0L
        } catch (_: Exception) {
          0L
        }
      }
      val mediaCheck = ProfileInputValidator.validateProfileMediaUpload(mimeType, effectiveSize)
      if (!mediaCheck.isValid) {
        coroutineScope.launch {
          snackbarHostState.showSnackbar(mediaCheck.errorMessage ?: "Invalid profile image.")
        }
      } else {
        if (photoActionTarget == "AVATAR") {
          viewModel.updateProfilePhoto(uriStr)
        } else {
          viewModel.updateProfileBanner(uriStr)
        }
      }
      showPhotoActionSheet = false
      photoActionTarget = null
    }
  }

  val cameraCaptureLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.TakePicturePreview()
  ) { bitmap: android.graphics.Bitmap? ->
    if (bitmap != null && isMe) {
      val uri = MediaUtils.saveBitmapToCache(
        context,
        bitmap,
        prefix = if (photoActionTarget == "AVATAR") "avatar" else "banner"
      )
      if (photoActionTarget == "AVATAR") {
        viewModel.updateProfilePhoto(uri.toString())
      } else {
        viewModel.updateProfileBanner(uri.toString())
      }
      showPhotoActionSheet = false
      photoActionTarget = null
    }
  }

  val cameraPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      cameraCaptureLauncher.launch(null)
    } else {
      coroutineScope.launch {
        snackbarHostState.showSnackbar("Camera permission is required to capture photos directly.")
      }
    }
  }

  val canViewContent = effectiveIsMe || viewModel.canViewUserContent(user)
  val isBlocked = blockedUserIds.contains(user.id)
  val isFollowed = followingUserIds.contains(user.id)
  val isFollowRequested = requestedFollowUserIds.contains(user.id) || user.isFollowRequestedByMe

  val nonArchivedUserPosts = remember(posts, user.id) {
    posts.filter { it.author.id == user.id && !it.isArchived }
  }

  val savedPosts = remember(posts) {
    posts.filter { !it.isArchived && it.isSaved }
  }

  val displayedTabPosts = remember(nonArchivedUserPosts, savedPosts, posts, selectedTab, canViewContent, user.pinnedPostIds, user.username, user.id) {
    if (!canViewContent) {
      emptyList()
    } else {
      ProfileInputValidator.filterProfileTabPosts(
        tab = selectedTab,
        userPosts = nonArchivedUserPosts,
        savedPosts = savedPosts,
        allPosts = posts,
        pinnedPostIds = user.pinnedPostIds,
        username = user.username,
        userId = user.id
      )
    }
  }

  val safeUsername = remember(user.username, user.id) {
    user.username.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
      ?: "vybe_${user.id.filter { it.isLetterOrDigit() }.take(6).lowercase()}"
  }
  val safeDisplayName = remember(user.displayName, safeUsername) {
    user.displayName.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
      ?: safeUsername
  }
  val formattedJoinedText = remember(user.createdAtIso, user.joinedDate) {
    val fromIso = TimestampUtils.formatJoinedMonthYear(user.createdAtIso)
    when {
      !user.createdAtIso.isNullOrBlank() && fromIso != "Joined recently" -> fromIso
      user.joinedDate.isNotBlank() && user.joinedDate != "VYBE Member" ->
        if (user.joinedDate.startsWith("Joined", ignoreCase = true)) user.joinedDate else "Joined ${user.joinedDate}"
      else -> "VYBE Member"
    }
  }

  val statsPosts = nonArchivedUserPosts.size
  val statsFollowers = if (isMe) maxOf(user.followersCount, followerUserIds.size) else user.followersCount
  val statsFollowing = if (isMe) maxOf(user.followingCount, followingUserIds.size) else user.followingCount
  val statsViews = user.profileViewsCount

  fun formatCount(count: Long): String {
    return when {
      count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000.0).replace(".0M", "M")
      count >= 1_000 -> String.format("%.1fK", count / 1_000.0).replace(".0K", "K")
      else -> count.toString()
    }
  }

  val isSyncingFeed by viewModel.isSyncingFeed.collectAsState()
  val feedSyncError by viewModel.feedSyncError.collectAsState()

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    containerColor = palette.canvas,
    contentWindowInsets = WindowInsets(0.dp)
  ) { paddingValues ->
    com.example.ui.components.VybePullToRefreshBox(
      onRefresh = { viewModel.refreshProfileModule(user.id) },
      testTagPrefix = "profile_ptr",
      modifier = Modifier
        .fillMaxSize()
        .padding(paddingValues)
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxSize()
      ) {

      // ==========================================
      // SECTION 1: COVER BANNER, TOP NAV & AVATAR HERO
      // ==========================================
      item(key = "profile_cover_and_nav") {
        Box(
          modifier = Modifier.fillMaxWidth()
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(204.dp)
          ) {
            if (user.coverUrl.isNotBlank()) {
              AsyncImage(
                model = user.coverUrl,
                contentDescription = "Cover Banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxSize()
                  .clickable {
                    if (effectiveIsMe) {
                      photoActionTarget = "BANNER"
                      showPhotoActionSheet = true
                    } else {
                      fullScreenImageUrl = user.coverUrl
                      fullScreenImageTitle = "$safeDisplayName · Cover Photo"
                    }
                  }
                  .testTag("profile_cover_image")
              )
            } else {
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .background(
                    Brush.verticalGradient(
                      listOf(
                        palette.elevated,
                        palette.card,
                        palette.canvas
                      )
                    )
                  )
                  .then(
                    if (effectiveIsMe) Modifier.clickable {
                      photoActionTarget = "BANNER"
                      showPhotoActionSheet = true
                    } else Modifier
                  )
              )
            }

            // Top Bar Overlay: Back + ModeSwitch (standalone only) + Share/More
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .let { if (showTopOverlay) it.statusBarsPadding() else it }
                .padding(horizontal = 12.dp, vertical = 6.dp),
              horizontalArrangement = if (showTopOverlay) Arrangement.SpaceBetween else Arrangement.End,
              verticalAlignment = Alignment.CenterVertically
            ) {
              if (showTopOverlay) {
                IconButton(
                  onClick = { viewModel.closeUserProfileOrBack() },
                  modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .testTag("profile_back_button")
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                  )
                }

                if (effectiveIsMe) {
                  VybeModeSwitch(
                    currentMode = experienceMode,
                    onModeChange = { viewModel.setExperienceMode(it) }
                  )
                }
              }

              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                IconButton(
                  onClick = {
                    val canonicalUrl = QrCodeGenerator.buildCanonicalProfileUrl(user.id, user.username)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                      type = "text/plain"
                      putExtra(Intent.EXTRA_SUBJECT, "VYBE - @${user.username}")
                      putExtra(Intent.EXTRA_TEXT, "Connect with ${user.displayName} (@${user.username}) on VYBE:\n$canonicalUrl")
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Profile"))
                  },
                  modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                ) {
                  Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Share Profile",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                  )
                }

                Box {
                  IconButton(
                    onClick = { showMoreMenu = true },
                    modifier = Modifier
                      .size(48.dp)
                      .clip(CircleShape)
                      .background(Color.Black.copy(alpha = 0.45f))
                  ) {
                    Icon(
                      imageVector = Icons.Default.MoreVert,
                      contentDescription = "More Options",
                      tint = Color.White
                    )
                  }

                  DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    containerColor = palette.card,
                    border = BorderStroke(1.dp, palette.border)
                  ) {
                    DropdownMenuItem(
                      text = { Text("Copy Profile Link", color = palette.textPrimary) },
                      leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, tint = palette.textSecondary) },
                      onClick = {
                        showMoreMenu = false
                        val canonicalUrl = QrCodeGenerator.buildCanonicalProfileUrl(user.id, user.username)
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("VYBE Profile", canonicalUrl))
                        Toast.makeText(context, "Copied profile link!", Toast.LENGTH_SHORT).show()
                      }
                    )
                    if (effectiveIsMe) {
                      DropdownMenuItem(
                        text = { Text("Account Settings", color = palette.textPrimary) },
                        leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null, tint = palette.textSecondary) },
                        onClick = {
                          showMoreMenu = false
                          viewModel.navigateTo(Screen.SETTINGS)
                        }
                      )
                      DropdownMenuItem(
                        text = { Text(if (previewAsVisitor) "Exit Visitor Preview" else "Preview as Visitor", color = palette.textPrimary) },
                        leadingIcon = { Icon(Icons.Default.Visibility, contentDescription = null, tint = palette.textSecondary) },
                        onClick = {
                          showMoreMenu = false
                          previewAsVisitor = !previewAsVisitor
                        }
                      )
                    } else {
                      HorizontalDivider(color = palette.border)
                      DropdownMenuItem(
                        text = { Text(if (isBlocked) "Unblock User" else "Block User", color = palette.danger) },
                        leadingIcon = { Icon(Icons.Default.Block, contentDescription = null, tint = palette.danger) },
                        onClick = {
                          showMoreMenu = false
                          viewModel.toggleBlockUser(user.id)
                        }
                      )
                      DropdownMenuItem(
                        text = { Text("Report User", color = palette.danger) },
                        leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = palette.danger) },
                        onClick = {
                          showMoreMenu = false
                          showReportDialog = true
                        }
                      )
                    }
                  }
                }
              }
            }

            if (effectiveIsMe) {
              IconButton(
                onClick = {
                  photoActionTarget = "BANNER"
                  showPhotoActionSheet = true
                },
                modifier = Modifier
                  .align(Alignment.BottomEnd)
                  .padding(8.dp)
                  .size(48.dp)
              ) {
                Surface(
                  color = Color.Black.copy(alpha = 0.55f),
                  shape = CircleShape
                ) {
                  Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = "Edit Banner",
                    tint = Color.White,
                    modifier = Modifier
                      .padding(7.dp)
                      .size(16.dp)
                  )
                }
              }
            }
          }

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 158.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
          ) {
            Box {
              Box(
                modifier = Modifier
                  .size(88.dp)
                  .clip(CircleShape)
                  .background(palette.canvas)
                  .border(3.dp, palette.canvas, CircleShape)
                  .then(
                    if (effectiveIsMe || user.avatarUrl.isNotBlank()) {
                      Modifier.clickable {
                        if (effectiveIsMe) {
                          photoActionTarget = "AVATAR"
                          showPhotoActionSheet = true
                        } else if (user.avatarUrl.isNotBlank()) {
                          fullScreenImageUrl = user.avatarUrl
                          fullScreenImageTitle = "$safeDisplayName · Profile Photo"
                        }
                      }
                    } else {
                      Modifier
                    }
                  )
                  .testTag("profile_avatar_hero")
              ) {
                if (user.avatarUrl.isNotBlank()) {
                  AsyncImage(
                    model = user.avatarUrl,
                    contentDescription = safeDisplayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                  )
                } else {
                  VybeAvatar(user = user, size = 88.dp, showPulseDot = false)
                }
              }

              if (user.isVerified) {
                Box(
                  modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(VybeVerifiedBlue)
                    .border(2.dp, palette.canvas, CircleShape),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Verified",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                  )
                }
              }

              if (effectiveIsMe) {
                IconButton(
                  onClick = {
                    photoActionTarget = "AVATAR"
                    showPhotoActionSheet = true
                  },
                  modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 6.dp, y = 6.dp)
                    .size(48.dp)
                    .testTag("profile_edit_avatar_btn")
                ) {
                  Box(
                    modifier = Modifier
                      .size(28.dp)
                      .clip(CircleShape)
                      .background(palette.accent)
                      .border(2.dp, palette.canvas, CircleShape),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(
                      imageVector = Icons.Default.CameraAlt,
                      contentDescription = "Change Avatar",
                      tint = contrastingContentColor(palette.accent),
                      modifier = Modifier.size(14.dp)
                    )
                  }
                }
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(bottom = 2.dp)
            ) {
              if (effectiveIsMe) {
                Surface(
                  color = palette.elevated,
                  shape = RoundedCornerShape(VybeTokens.Radius.pill),
                  border = BorderStroke(1.dp, palette.border),
                  modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(VybeTokens.Radius.pill))
                    .clickable { showEditProfileModal = true }
                    .testTag("edit_profile_btn")
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = "Edit Profile",
                      fontFamily = PlusJakartaSansFontFamily,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold,
                      color = palette.textPrimary,
                      modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                  }
                }

                Surface(
                  color = palette.elevated,
                  shape = CircleShape,
                  border = BorderStroke(1.dp, palette.border),
                  modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                      val canonicalUrl = QrCodeGenerator.buildCanonicalProfileUrl(user.id, user.username)
                      val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "VYBE - @${user.username}")
                        putExtra(Intent.EXTRA_TEXT, "Connect with ${user.displayName} on VYBE:\n$canonicalUrl")
                      }
                      context.startActivity(Intent.createChooser(shareIntent, "Share Profile"))
                    }
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Default.Share,
                      contentDescription = "Share",
                      tint = palette.textPrimary,
                      modifier = Modifier.size(16.dp)
                    )
                  }
                }
              } else {
                val followContainer = if (isFollowed || isFollowRequested) palette.elevated else palette.accent
                val followTextColor = if (isFollowed) palette.textSecondary else if (isFollowRequested) palette.warning else contrastingContentColor(followContainer)
                Button(
                  onClick = { viewModel.toggleFollowUser(user.id) },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = followContainer,
                    contentColor = followTextColor
                  ),
                  border = if (isFollowed || isFollowRequested) BorderStroke(1.dp, palette.border) else null,
                  shape = RoundedCornerShape(VybeTokens.Radius.pill),
                  contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                  modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("profile_follow_btn")
                ) {
                  Text(
                    text = if (isFollowed) "LINKED" else if (isFollowRequested) "Requested" else "Follow",
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = followTextColor
                  )
                }

                OutlinedButton(
                  onClick = {
                    viewModel.startConversationWithUser(user) { deniedReason ->
                      coroutineScope.launch {
                        snackbarHostState.showSnackbar(deniedReason)
                      }
                    }
                  },
                  border = BorderStroke(1.dp, palette.border),
                  shape = RoundedCornerShape(VybeTokens.Radius.pill),
                  contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                  modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                  Text(
                    text = "Message",
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                  )
                }
              }
            }
          }
        }
      }

      // ==========================================
      // SECTION 2: IDENTITY DETAILS & STATS
      // ==========================================
      item(key = "profile_avatar_and_actions") {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 10.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = safeDisplayName,
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                color = palette.textPrimary
              )
              Spacer(modifier = Modifier.width(6.dp))
              VerificationBadge(user = user, iconSize = 18.dp)
            }

            Text(
              text = "@$safeUsername",
              fontSize = 13.sp,
              fontWeight = FontWeight.Medium,
              color = palette.textSecondary
            )
          }

          if (user.bio.isNotBlank()) {
            Text(
              text = user.bio,
              fontSize = 13.sp,
              color = palette.textPrimary,
              lineHeight = 19.sp,
              modifier = Modifier.fillMaxWidth()
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
          ) {
            if (user.location.isNotBlank()) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Default.LocationOn,
                  contentDescription = "Location",
                  tint = palette.textSecondary,
                  modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = user.location,
                  fontSize = 12.sp,
                  color = palette.textSecondary
                )
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = "Joined Date",
                tint = palette.textSecondary,
                modifier = Modifier.size(13.dp)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = formattedJoinedText,
                fontSize = 12.sp,
                color = palette.textSecondary
              )
            }

            val safeWebsiteUrl = remember(user.website) {
              ProfileInputValidator.safeExternalUrl(user.website)
            }
            if (!safeWebsiteUrl.isNullOrBlank()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .defaultMinSize(minHeight = 40.dp)
                  .clip(RoundedCornerShape(VybeTokens.Radius.sm))
                  .clickable {
                    try {
                      val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeWebsiteUrl))
                      context.startActivity(intent)
                    } catch (_: Exception) {
                      coroutineScope.launch {
                        snackbarHostState.showSnackbar("Unable to open website link.")
                      }
                    }
                  }
                  .padding(horizontal = 4.dp)
                  .testTag("profile_website_link")
              ) {
                Icon(
                  imageVector = Icons.Default.Link,
                  contentDescription = "Website",
                  tint = palette.accentSecondary,
                  modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = safeWebsiteUrl.removePrefix("https://").removePrefix("http://"),
                  fontSize = 12.sp,
                  color = palette.accentSecondary,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          }

          // 4-Column Edge-to-Edge Statistics Bar (Interactive Followers & Following)
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 4.dp)
          ) {
            HorizontalDivider(thickness = 0.6.dp, color = palette.border)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceAround,
              verticalAlignment = Alignment.CenterVertically
            ) {
              ProfileStatCol(
                value = "$statsPosts",
                label = "Posts",
                valueColor = palette.textPrimary,
                labelColor = palette.textSecondary,
                modifier = Modifier.weight(1f)
              )
              ProfileStatCol(
                value = formatCount(statsFollowers.toLong()),
                label = "Followers",
                valueColor = palette.textPrimary,
                labelColor = palette.textSecondary,
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(VybeTokens.Radius.sm))
                  .clickable {
                    if (!canViewContent) {
                      coroutineScope.launch {
                        snackbarHostState.showSnackbar("Follow @$safeUsername to view their followers.")
                      }
                    } else {
                      followSheetTitle = "Followers"
                      followSheetFetchFollowers = true
                      viewModel.loadFollowersList(user.id)
                      showFollowListSheet = true
                    }
                  }
                  .testTag("profile_followers_stat")
              )
              ProfileStatCol(
                value = formatCount(statsFollowing.toLong()),
                label = "Following",
                valueColor = palette.textPrimary,
                labelColor = palette.textSecondary,
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(VybeTokens.Radius.sm))
                  .clickable {
                    if (!canViewContent) {
                      coroutineScope.launch {
                        snackbarHostState.showSnackbar("Follow @$safeUsername to view who they follow.")
                      }
                    } else {
                      followSheetTitle = "Following"
                      followSheetFetchFollowers = false
                      viewModel.loadFollowingList(user.id)
                      showFollowListSheet = true
                    }
                  }
                  .testTag("profile_following_stat")
              )
              if (effectiveIsMe) {
                ProfileStatCol(
                  value = if (statsViews > 0) formatCount(statsViews) else "0",
                  label = "Views",
                  valueColor = palette.accent,
                  labelColor = palette.textSecondary,
                  modifier = Modifier.weight(1f)
                )
              }
            }
            HorizontalDivider(thickness = 0.6.dp, color = palette.border)
          }

          Spacer(modifier = Modifier.height(4.dp))

          // Interest Tags (only shown when user has saved interests, or owner prompt to add them)
          if (user.interestTags.isNotEmpty()) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              user.interestTags.forEach { tag ->
                Surface(
                  color = palette.elevated,
                  shape = RoundedCornerShape(VybeTokens.Radius.pill),
                  border = BorderStroke(1.dp, palette.border)
                ) {
                  Text(
                    text = tag,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                  )
                }
              }
            }
          } else if (effectiveIsMe) {
            Surface(
              color = palette.elevated,
              shape = RoundedCornerShape(VybeTokens.Radius.pill),
              border = BorderStroke(1.dp, palette.border),
              modifier = Modifier
                .clip(RoundedCornerShape(VybeTokens.Radius.pill))
                .clickable { showEditProfileModal = true }
            ) {
              Text(
                text = "+ Add Interests",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = palette.accent,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          // Primary Action Bar: Share Profile, QR Code, More
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            VybeSecondaryButton(
              text = "Share Profile",
              icon = Icons.Default.Share,
              onClick = {
                val canonicalUrl = QrCodeGenerator.buildCanonicalProfileUrl(user.id, user.username)
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_SUBJECT, "VYBE - @${user.username}")
                  putExtra(Intent.EXTRA_TEXT, "Connect with ${user.displayName} (@${user.username}) on VYBE:\n$canonicalUrl")
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share Profile"))
              },
              modifier = Modifier.weight(1f)
            )

            Surface(
              color = palette.elevated,
              shape = RoundedCornerShape(VybeTokens.Radius.md),
              border = BorderStroke(1.dp, palette.border),
              modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(VybeTokens.Radius.md))
                .clickable { showQrDialog = true }
                .testTag("profile_qr_code_btn")
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Default.QrCode,
                  contentDescription = "Profile QR Code",
                  tint = palette.textPrimary,
                  modifier = Modifier.size(20.dp)
                )
              }
            }

            Surface(
              color = palette.elevated,
              shape = RoundedCornerShape(VybeTokens.Radius.md),
              border = BorderStroke(1.dp, palette.border),
              modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(VybeTokens.Radius.md))
                .clickable { showMoreMenu = true }
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Default.MoreHoriz,
                  contentDescription = "Options",
                  tint = palette.textPrimary,
                  modifier = Modifier.size(20.dp)
                )
              }
            }
          }
        }
      }

      // ==========================================
      // SECTION 3: 5 CONTENT TABS
      // ==========================================
      item(key = "profile_content_tabs") {
        Spacer(modifier = Modifier.height(10.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
          ) {
            profileTabs.forEachIndexed { index, tab ->
              val isSelected = selectedTabIndex == index
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                  .clickable { selectedTabIndex = index }
                  .padding(top = 10.dp)
                  .testTag("profile_tab_$tab")
              ) {
                Text(
                  text = tab,
                  fontFamily = PlusJakartaSansFontFamily,
                  fontSize = 14.sp,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                  color = if (isSelected) palette.textPrimary else palette.textMuted
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                  modifier = Modifier
                    .height(2.5.dp)
                    .width(36.dp)
                    .clip(RoundedCornerShape(VybeTokens.Radius.pill))
                    .background(if (isSelected) palette.accent else Color.Transparent)
                )
              }
            }
          }
          HorizontalDivider(thickness = 0.8.dp, color = palette.border)
        }
      }

      // ==========================================
      // SECTION 4: 3-COLUMN CONTENT GRID
      // ==========================================
      if (!canViewContent) {
        item(key = "private_profile_barrier") {
          Box(modifier = Modifier.padding(20.dp)) {
            VybeEmptyState(
              icon = Icons.Default.Lock,
              title = "This Account is Private",
              subtitle = "Send a LINKUP request to @${user.username} to view their moments."
            )
          }
        }
      } else if (displayedTabPosts.isEmpty() && isSyncingFeed) {
        item(key = "tab_loading_state") {
          com.example.ui.components.VybeSectionLoader(
            message = androidx.compose.ui.res.stringResource(com.example.R.string.loading_profile),
            onRetry = { viewModel.refreshAllData() },
            testTag = "profile_posts_orbital_loader"
          )
        }
      } else if (displayedTabPosts.isEmpty() && !feedSyncError.isNullOrBlank() && posts.isEmpty()) {
        item(key = "tab_error_state") {
          Box(modifier = Modifier.padding(20.dp)) {
            com.example.ui.components.VybeLoadingErrorCard(
              message = feedSyncError.orEmpty(),
              onRetry = { viewModel.refreshAllData() },
              testTag = "profile_posts_error_card"
            )
          }
        }
      } else if (displayedTabPosts.isEmpty()) {
        item(key = "tab_empty_state") {
          Box(modifier = Modifier.padding(20.dp)) {
            VybeEmptyState(
              icon = when (selectedTab) {
                "Unfiltered" -> Icons.Default.CameraAlt
                "Tagged" -> Icons.Default.Tag
                "Highlights" -> Icons.Default.Star
                else -> Icons.Default.PhotoLibrary
              },
              title = when (selectedTab) {
                "Unfiltered" -> "No unfiltered moments captured"
                "Tagged" -> "No tagged posts"
                "Highlights" -> "No highlighted posts pinned"
                else -> "No posts shared yet"
              },
              subtitle = if (effectiveIsMe) {
                "Publish your first moment to inspire the community."
              } else {
                "@${user.username} hasn't shared anything in $selectedTab yet."
              },
              actionLabel = if (effectiveIsMe) "Create Moment" else null,
              onAction = if (effectiveIsMe) { { viewModel.navigateTo(Screen.CREATE_POST) } } else null
            )
          }
        }
      } else {
        items(displayedTabPosts.chunked(3), key = { chunk -> "row_${chunk.first().id}" }) { rowPosts ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            rowPosts.forEach { post ->
              val isVideo = post.mediaType == MediaType.REEL || post.mediaType == MediaType.VIDEO || post.isVybesReel
              Surface(
                color = palette.elevated,
                modifier = Modifier
                  .weight(1f)
                  .aspectRatio(1f)
                  .clickable {
                    if (isVideo) {
                      viewModel.openReelPost(post.id)
                    } else {
                      viewModel.openFullscreenPost(post)
                    }
                  }
              ) {
                Box(modifier = Modifier.fillMaxSize()) {
                  val mediaUrl = post.mediaUrls.firstOrNull().orEmpty()
                  if (mediaUrl.isNotBlank()) {
                    AsyncImage(
                      model = mediaUrl,
                      contentDescription = post.caption,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize()
                    )
                  } else {
                    Box(
                      modifier = Modifier
                        .fillMaxSize()
                        .background(palette.elevated)
                    )
                  }

                  if (isVideo) {
                    Box(
                      modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                    ) {
                      Icon(
                        imageVector = Icons.Default.SmartDisplay,
                        contentDescription = "Video",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                      )
                    }
                  }

                  val isPinned = user.pinnedPostIds.contains(post.id)
                  if (effectiveIsMe && post.author.id == user.id) {
                    Box(
                      modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(if (isPinned) palette.accent.copy(alpha = 0.9f) else Color.Black.copy(alpha = 0.45f))
                        .clickable { viewModel.togglePinPost(post.id) }
                        .padding(4.dp)
                        .testTag("pin_post_${post.id}")
                    ) {
                      Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = if (isPinned) "Unpin highlight" else "Pin to Highlights",
                        tint = if (isPinned) contrastingContentColor(palette.accent) else Color.White,
                        modifier = Modifier.size(12.dp)
                      )
                    }
                  } else if (isPinned) {
                    Box(
                      modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(palette.accent.copy(alpha = 0.85f))
                        .padding(4.dp)
                    ) {
                      Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = "Pinned Highlight",
                        tint = contrastingContentColor(palette.accent),
                        modifier = Modifier.size(11.dp)
                      )
                    }
                  }

                  Row(
                    modifier = Modifier
                      .align(Alignment.BottomStart)
                      .background(Color.Black.copy(alpha = 0.45f))
                      .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Icon(
                      imageVector = Icons.Default.Favorite,
                      contentDescription = "Likes",
                      tint = Color.White,
                      modifier = Modifier.size(10.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                      text = formatCount(post.likesCount.toLong()),
                      color = Color.White,
                      fontSize = 9.sp,
                      fontWeight = FontWeight.Bold
                    )
                  }
                }
              }
            }
            repeat(3 - rowPosts.size) {
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }
      }

      item {
        Spacer(modifier = Modifier.height(92.dp))
      }
      }
    }
  }

  // MODAL 1: EDIT PROFILE FULL DIALOG
  if (effectiveIsMe && showEditProfileModal) {
    BackHandler {
      if (!isSavingProfile) {
        editValidationError = null
        showEditProfileModal = false
      }
    }
    Scaffold(
      containerColor = palette.canvas,
      contentWindowInsets = WindowInsets(0.dp),
      topBar = {
        com.example.ui.components.VybeSubScreenTopBar(
          title = "Edit Profile",
          onBackClick = {
            if (!isSavingProfile) {
              editValidationError = null
              showEditProfileModal = false
            }
          },
          actions = {
            val saveContentColor = contrastingContentColor(palette.accent)
            Button(
              enabled = !isSavingProfile,
              onClick = {
                val parsedInterests = editInterestsText
                  .split(",")
                  .map { it.trim() }
                  .filter { it.isNotBlank() }
                val validation = ProfileInputValidator.validateProfileEdit(
                  displayName = editDisplayName,
                  bio = editBio,
                  location = editLocation,
                  website = editWebsite,
                  interestsRaw = parsedInterests
                )
                if (!validation.isValid) {
                  editValidationError = validation.errorMessage
                } else {
                  editValidationError = null
                  isSavingProfile = true
                  viewModel.updateExtendedProfile(
                    displayName = validation.displayName,
                    bio = validation.bio,
                    location = validation.location,
                    website = validation.website,
                    interests = validation.interests,
                    avatarUrl = user.avatarUrl,
                    coverUrl = user.coverUrl,
                    isPrivate = editIsPrivate,
                    onResult = { ok, err ->
                      isSavingProfile = false
                      if (ok) {
                        showEditProfileModal = false
                        coroutineScope.launch {
                          snackbarHostState.showSnackbar("Profile updated.")
                        }
                      } else {
                        editValidationError = err ?: "Unable to save profile changes."
                      }
                    }
                  )
                }
              },
              colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = saveContentColor
              ),
              shape = RoundedCornerShape(VybeTokens.Radius.md),
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .padding(end = 8.dp)
                .testTag("edit_profile_save_btn")
            ) {
              if (isSavingProfile) {
                com.example.ui.components.VybeInlineSpinner(
                  size = 16.dp,
                  color = saveContentColor
                )
              } else {
                Text("Save", fontWeight = FontWeight.Bold, color = saveContentColor)
              }
            }
          }
        )
      }
    ) { innerPadding ->
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .navigationBarsPadding()
          .imePadding()
          .padding(horizontal = 16.dp, vertical = 14.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        if (!editValidationError.isNullOrBlank()) {
          Surface(
            color = palette.danger.copy(alpha = 0.12f),
            shape = RoundedCornerShape(VybeTokens.Radius.md),
            border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.4f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("edit_profile_validation_error")
          ) {
            Text(
              text = editValidationError.orEmpty(),
              color = palette.danger,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(12.dp)
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          VybeSecondaryButton(
            text = "Change Photo",
            icon = Icons.Default.CameraAlt,
            onClick = {
              photoActionTarget = "AVATAR"
              showPhotoActionSheet = true
            },
            modifier = Modifier.weight(1f)
          )
          VybeSecondaryButton(
            text = "Change Cover",
            icon = Icons.Default.Image,
            onClick = {
              photoActionTarget = "BANNER"
              showPhotoActionSheet = true
            },
            modifier = Modifier.weight(1f)
          )
        }

        val editFieldColors = com.example.ui.components.vybeTextFieldColors(palette = palette)

        OutlinedTextField(
          value = editDisplayName,
          onValueChange = { editDisplayName = it },
          label = { Text("Display Name") },
          singleLine = true,
          colors = editFieldColors,
          shape = RoundedCornerShape(VybeTokens.Radius.md),
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = editBio,
          onValueChange = { editBio = it },
          label = { Text("Bio") },
          colors = editFieldColors,
          shape = RoundedCornerShape(VybeTokens.Radius.md),
          modifier = Modifier.fillMaxWidth(),
          minLines = 3,
          maxLines = 5
        )

        OutlinedTextField(
          value = editLocation,
          onValueChange = { editLocation = it },
          label = { Text("Location (e.g. Mumbai, India)") },
          singleLine = true,
          colors = editFieldColors,
          shape = RoundedCornerShape(VybeTokens.Radius.md),
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = editWebsite,
          onValueChange = { editWebsite = it },
          label = { Text("Website / Portfolio Link") },
          singleLine = true,
          colors = editFieldColors,
          shape = RoundedCornerShape(VybeTokens.Radius.md),
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = editInterestsText,
          onValueChange = { editInterestsText = it },
          label = { Text("Interest Tags (comma separated)") },
          placeholder = { Text("Travel, Tech, Music, Fitness") },
          colors = editFieldColors,
          shape = RoundedCornerShape(VybeTokens.Radius.md),
          modifier = Modifier.fillMaxWidth()
        )

        HorizontalDivider(thickness = 0.6.dp, color = palette.border)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Private Account", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = palette.textPrimary)
            Text(
              "Only approved followers can view your moments and reels.",
              fontSize = 12.sp,
              color = palette.textSecondary
            )
          }
          Switch(
            checked = editIsPrivate,
            onCheckedChange = { editIsPrivate = it }
          )
        }
        HorizontalDivider(thickness = 0.6.dp, color = palette.border)

        Spacer(modifier = Modifier.height(20.dp))
      }
    }
  }

  if (showQrDialog) {
    ProfileQrCodeDialog(
      user = user,
      onDismiss = { showQrDialog = false }
    )
  }

  if (showPhotoActionSheet) {
    val existingTargetUrl = if (photoActionTarget == "AVATAR") user.avatarUrl else user.coverUrl
    AlertDialog(
      onDismissRequest = {
        showPhotoActionSheet = false
        photoActionTarget = null
      },
      containerColor = palette.card,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textSecondary,
      title = {
        Text(
          text = if (photoActionTarget == "AVATAR") "Profile Photo" else "Cover Banner",
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("View full-screen or update your image:", color = palette.textSecondary)
          if (existingTargetUrl.isNotBlank()) {
            val capturedTitle = if (photoActionTarget == "AVATAR") "$safeDisplayName · Profile Photo" else "$safeDisplayName · Cover Photo"
            VybeSecondaryButton(
              text = "View Full Photo",
              icon = Icons.Default.ZoomIn,
              onClick = {
                showPhotoActionSheet = false
                photoActionTarget = null
                fullScreenImageUrl = existingTargetUrl
                fullScreenImageTitle = capturedTitle
              },
              testTag = "view_full_photo_btn",
              modifier = Modifier.fillMaxWidth()
            )
          }
          VybePrimaryButton(
            text = "Select from Gallery",
            icon = Icons.Default.PhotoLibrary,
            onClick = {
              galleryPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            modifier = Modifier.fillMaxWidth()
          )
          VybeSecondaryButton(
            text = "Take Photo with Camera",
            icon = Icons.Default.CameraAlt,
            onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = {
          showPhotoActionSheet = false
          photoActionTarget = null
        }) {
          Text("Cancel", color = palette.textSecondary)
        }
      }
    )
  }

  // Real Database Followers / Following Sheet
  if (showFollowListSheet) {
    ModalBottomSheet(
      onDismissRequest = {
        showFollowListSheet = false
        viewModel.clearFollowList()
      },
      containerColor = palette.canvas,
      contentColor = palette.textPrimary,
      modifier = Modifier.testTag("follow_list_modal")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .heightIn(min = 240.dp, max = 520.dp)
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text(
              text = "$followSheetTitle · @$safeUsername",
              fontFamily = PlusJakartaSansFontFamily,
              fontSize = 17.sp,
              fontWeight = FontWeight.ExtraBold,
              color = palette.textPrimary
            )
            Text(
              text = if (followSheetFetchFollowers) "Accounts following this profile" else "Accounts followed by this profile",
              fontSize = 11.sp,
              color = palette.textSecondary
            )
          }
          IconButton(
            onClick = {
              showFollowListSheet = false
              viewModel.clearFollowList()
            },
            modifier = Modifier.size(48.dp)
          ) {
            Icon(Icons.Default.Close, contentDescription = "Close $followSheetTitle", tint = palette.textSecondary)
          }
        }
        HorizontalDivider(thickness = 0.6.dp, color = palette.border)

        when (val state = followListState) {
          is FollowListUiState.Idle,
          is FollowListUiState.Loading -> {
            VybeInboxSkeleton(rowCount = 4)
          }
          is FollowListUiState.Error -> {
            VybeErrorRetryBanner(
              message = state.message,
              onRetry = {
                if (followSheetFetchFollowers) viewModel.loadFollowersList(user.id)
                else viewModel.loadFollowingList(user.id)
              }
            )
          }
          is FollowListUiState.Success -> {
            if (state.users.isEmpty()) {
              Box(modifier = Modifier.padding(20.dp)) {
                VybeEmptyState(
                  icon = Icons.Default.Group,
                  title = if (followSheetFetchFollowers) "No followers yet" else "Not following anyone yet",
                  subtitle = if (followSheetFetchFollowers) "People who follow @$safeUsername will appear here." else "Accounts @$safeUsername follows will appear here."
                )
              }
            } else {
              LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(state.users, key = { it.id }) { peer ->
                  val isSelf = currentUser?.id?.equals(peer.id, ignoreCase = true) == true
                  val peerFollowed = followingUserIds.contains(peer.id) || peer.isFollowedByMe
                  val peerRequested = requestedFollowUserIds.contains(peer.id) || peer.isFollowRequestedByMe
                  Column(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable {
                        showFollowListSheet = false
                        viewModel.clearFollowList()
                        viewModel.openUserProfile(peer)
                      }
                      .testTag("follow_list_user_${peer.id}")
                  ) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      VybeAvatar(user = peer, size = 44.dp, showPulseDot = false)
                      Spacer(modifier = Modifier.width(12.dp))
                      Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                          Text(
                            text = peer.displayName.ifBlank { peer.username },
                            fontFamily = PlusJakartaSansFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                          )
                          Spacer(modifier = Modifier.width(4.dp))
                          VerificationBadge(user = peer)
                        }
                        Text(
                          text = "@${peer.username}",
                          fontSize = 12.sp,
                          color = palette.textSecondary,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis
                        )
                      }
                      if (!isSelf) {
                        Spacer(modifier = Modifier.width(8.dp))
                        VybeFollowButton(
                          isFollowing = peerFollowed,
                          isFollowRequested = peerRequested,
                          followsMe = peer.followsMe,
                          targetUsername = peer.username,
                          compact = true,
                          onClick = { viewModel.toggleFollowUser(peer.id) }
                        )
                      }
                    }
                    HorizontalDivider(thickness = 0.6.dp, color = palette.border)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  // Fullscreen Zoomable Photo Viewer (DP & Cover)
  if (!fullScreenImageUrl.isNullOrBlank()) {
    val activeImageUrl = fullScreenImageUrl.orEmpty()
    Dialog(
      onDismissRequest = { fullScreenImageUrl = null },
      properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
      var zoomScale by remember(activeImageUrl) { mutableFloatStateOf(1f) }
      var offsetX by remember(activeImageUrl) { mutableFloatStateOf(0f) }
      var offsetY by remember(activeImageUrl) { mutableFloatStateOf(0f) }

      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black)
          .testTag("fullscreen_photo_viewer")
      ) {
        AsyncImage(
          model = activeImageUrl,
          contentDescription = fullScreenImageTitle.ifBlank { "Full Profile Photo" },
          contentScale = ContentScale.Fit,
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(activeImageUrl) {
              detectTransformGestures { _, pan, zoom, _ ->
                val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                zoomScale = nextScale
                if (nextScale > 1f) {
                  offsetX += pan.x
                  offsetY += pan.y
                } else {
                  offsetX = 0f
                  offsetY = 0f
                }
              }
            }
            .pointerInput(activeImageUrl) {
              detectTapGestures(
                onDoubleTap = {
                  if (zoomScale > 1.05f) {
                    zoomScale = 1f
                    offsetX = 0f
                    offsetY = 0f
                  } else {
                    zoomScale = 2.2f
                  }
                }
              )
            }
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .graphicsLayer {
              scaleX = zoomScale
              scaleY = zoomScale
            }
        )

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .align(Alignment.TopCenter),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = fullScreenImageTitle.ifBlank { "@$safeUsername" },
            fontFamily = PlusJakartaSansFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
              .weight(1f)
              .padding(horizontal = 8.dp)
          )
          IconButton(
            onClick = { fullScreenImageUrl = null },
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.65f))
              .testTag("close_photo_viewer")
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Close photo viewer",
              tint = Color.White
            )
          }
        }
      }
    }
  }

  if (showReportDialog) {
    var reportReason by remember { mutableStateOf("Spam or Scam") }
    val reasons = listOf("Spam or Scam", "Inappropriate Content", "Harassment", "Impersonation")
    AlertDialog(
      onDismissRequest = { showReportDialog = false },
      containerColor = palette.card,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textSecondary,
      title = { Text("Report @${user.username}", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          reasons.forEach { r ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .clickable { reportReason = r }
                .padding(vertical = 4.dp)
            ) {
              RadioButton(selected = reportReason == r, onClick = { reportReason = r })
              Spacer(modifier = Modifier.width(8.dp))
              Text(r, fontSize = 13.sp, color = palette.textPrimary)
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            coroutineScope.launch {
              viewModel.submitReport("USER", user.id, reportReason)
              showReportDialog = false
              snackbarHostState.showSnackbar("Report submitted for moderation review.")
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = palette.danger)
        ) {
          Text("Submit Report", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showReportDialog = false }) {
          Text("Cancel", color = palette.textSecondary)
        }
      }
    )
  }
}

@Composable
private fun ProfileStatCol(
  value: String,
  label: String,
  valueColor: Color,
  labelColor: Color,
  modifier: Modifier = Modifier
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier = modifier
      .defaultMinSize(minHeight = 48.dp)
      .padding(vertical = 4.dp)
  ) {
    Text(
      text = value,
      fontFamily = PlusJakartaSansFontFamily,
      fontWeight = FontWeight.ExtraBold,
      fontSize = 16.sp,
      color = valueColor
    )
    Text(label, fontSize = 11.sp, color = labelColor)
  }
}
