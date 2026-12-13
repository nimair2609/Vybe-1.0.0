package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.MediaType
import com.example.data.model.MusicAttachment
import com.example.data.model.Post
import com.example.data.model.User
import com.example.data.model.VybeReaction
import com.example.ui.theme.*
import com.example.util.FeedAudioController
import com.example.util.music.MusicPreviewController
import com.example.util.rememberRelativeTimestamp
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostCard(
  post: Post,
  onLikeClick: () -> Unit,
  onSaveClick: () -> Unit,
  onCommentClick: () -> Unit,
  onShareClick: () -> Unit,
  onUserClick: (User) -> Unit,
  onReact: ((VybeReaction) -> Unit)? = null,
  onRemixClick: (() -> Unit)? = null,
  onAddComment: ((String) -> Unit)? = null,
  onLoadComments: (() -> Unit)? = null,
  onDeleteClick: (() -> Unit)? = null,
  onReportPost: ((String) -> Unit)? = null,
  onPostViewed: ((String) -> Unit)? = null,
  currentUserId: String? = null,
  shouldAutoPlay: Boolean = false,
  isAudioEnabled: Boolean = false,
  shouldPlayAudio: Boolean = shouldAutoPlay && isAudioEnabled,
  isHighlighted: Boolean = false,
  isFollowing: Boolean = false,
  isFollowRequested: Boolean = false,
  followsMe: Boolean = post.author.followsMe,
  onFollowClick: (() -> Unit)? = null,
  onToggleAudio: ((Boolean) -> Unit)? = null,
  onOpenMusicTrack: ((MusicAttachment) -> Unit)? = null,
  onDoubleTapLike: (() -> Unit)? = null,
  onReactComment: ((String, VybeReaction) -> Unit)? = null,
  onHidePost: (() -> Unit)? = null,
  onMuteCreator: (() -> Unit)? = null,
  onOpenReel: (() -> Unit)? = null,
  onOpenPost: (() -> Unit)? = null,
  isFullscreen: Boolean = false,
  modifier: Modifier = Modifier
) {
  val palette = LocalVybePalette.current
  var showCommentDialog by remember { mutableStateOf(false) }
  var showOptionsMenu by remember { mutableStateOf(false) }
  var showAnalyticsSheet by remember { mutableStateOf(false) }
  var showDeleteConfirm by remember { mutableStateOf(false) }
  var showReportDialog by remember { mutableStateOf(false) }
  var selectedReportReason by remember { mutableStateOf("Spam or Misleading") }
  var commentText by remember { mutableStateOf("") }
  var detectedMediaRatio by remember(post.id, post.mediaAspectRatio) { mutableStateOf(post.mediaAspectRatio) }
  var showDoubleTapResonance by remember { mutableStateOf(false) }
  var doubleTapBurstNonce by remember { mutableIntStateOf(0) }
  var showClapResonance by remember { mutableStateOf(false) }
  val localCommentReactions = remember(post.id) { mutableStateMapOf<String, VybeReaction>() }

  val isCurrentlyLiked = post.isLiked || post.userReaction != null
  val handleDoubleTapLike = {
    doubleTapBurstNonce += 1
    showDoubleTapResonance = true
    if (onDoubleTapLike != null) {
      onDoubleTapLike()
    } else if (!isCurrentlyLiked) {
      if (onReact != null) onReact(VybeReaction.LOVE) else onLikeClick()
    }
  }

  LaunchedEffect(post.userReaction) {
    if (post.userReaction == VybeReaction.CLAP) {
      showClapResonance = true
    }
  }

  LaunchedEffect(showDoubleTapResonance, doubleTapBurstNonce) {
    if (showDoubleTapResonance) {
      delay(720L)
      showDoubleTapResonance = false
    }
  }

  val isAuthor = currentUserId != null && currentUserId == post.author.id
  val relativeTimestamp = rememberRelativeTimestamp(post.createdAtIso, post.timestamp)

  LaunchedEffect(post.id) {
    onPostViewed?.invoke(post.id)
  }

  LaunchedEffect(showCommentDialog) {
    if (showCommentDialog) {
      onLoadComments?.invoke()
    }
  }

  val firstMediaUrl = post.mediaUrls.firstOrNull().orEmpty()
  val isVideoPost = post.mediaUrls.isNotEmpty() && (
    post.mediaType == MediaType.VIDEO ||
      post.mediaType == MediaType.REEL ||
      post.isVybesReel ||
      firstMediaUrl.contains(".mp4", ignoreCase = true) ||
      firstMediaUrl.contains(".mov", ignoreCase = true) ||
      firstMediaUrl.contains(".webm", ignoreCase = true)
    )
  val anySheetOpen = showCommentDialog || showAnalyticsSheet || showDeleteConfirm || showReportDialog

  LaunchedEffect(post.id, post.musicAttachment, post.audioTrackTitle, isVideoPost, shouldPlayAudio, anySheetOpen) {
    val activePlay = shouldPlayAudio && !anySheetOpen
    val attached = post.musicAttachment
    if (!isVideoPost && attached != null && !attached.streamUrl.isNullOrBlank()) {
      if (activePlay) {
        MusicPreviewController.playAttachment(attached, muted = false)
      } else if (MusicPreviewController.isPlayingTrack(attached.trackId)) {
        MusicPreviewController.stop()
      }
    } else if (!isVideoPost && !post.audioTrackTitle.isNullOrBlank()) {
      FeedAudioController.syncPostMusicTrack(
        postId = post.id,
        audioTrackTitle = post.audioTrackTitle,
        shouldPlayAudio = activePlay
      )
    }
  }

  DisposableEffect(post.id) {
    onDispose {
      val attached = post.musicAttachment
      if (!isVideoPost && attached != null && MusicPreviewController.isPlayingTrack(attached.trackId)) {
        MusicPreviewController.stop()
      }
      if (!isVideoPost && !post.audioTrackTitle.isNullOrBlank()) {
        FeedAudioController.syncPostMusicTrack(post.id, post.audioTrackTitle, shouldPlayAudio = false)
      }
    }
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(if (isHighlighted) palette.accent.copy(alpha = 0.06f) else palette.canvas)
      .testTag("post_card_${post.id}")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 12.dp, bottom = 10.dp)
    ) {
      // Header: Author Avatar + Verified + Timestamp • Privacy + Link Up + Overflow Menu
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        VybeAvatar(
          user = post.author,
          size = 42.dp,
          showPulseDot = false,
          onClick = { onUserClick(post.author) }
        )

        Spacer(modifier = Modifier.width(10.dp))

        Column(
          modifier = Modifier
            .weight(1f)
            .clickable { onUserClick(post.author) }
        ) {
          val safeDisplayName = remember(post.author.displayName, post.author.firstName, post.author.lastName, post.author.username) {
            val combinedName = "${post.author.firstName} ${post.author.lastName}".trim()
            when {
              combinedName.isNotBlank() && !combinedName.equals("null", ignoreCase = true) -> combinedName
              post.author.displayName.isNotBlank() && !post.author.displayName.equals("null", ignoreCase = true) ->
                post.author.displayName.removePrefix("@").trim()
              post.author.username.isNotBlank() && !post.author.username.equals("null", ignoreCase = true) ->
                post.author.username.removePrefix("@").replaceFirstChar { it.uppercase() }
              else -> "VYBE Member"
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = safeDisplayName,
              fontFamily = PlusJakartaSansFontFamily,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
              color = palette.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(4.dp))
            VerificationBadge(user = post.author)
          }
          Spacer(modifier = Modifier.height(2.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = if (relativeTimestamp.isNotBlank()) "$relativeTimestamp • " else "",
              fontSize = 12.sp,
              color = palette.textMuted,
              maxLines = 1,
              modifier = Modifier.testTag("post_timestamp_${post.id}")
            )
            Text(
              text = if (post.author.isPrivate) "Private" else "Public",
              fontSize = 12.sp,
              color = if (post.author.isPrivate) palette.accent else palette.textMuted,
              maxLines = 1
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
              imageVector = if (post.author.isPrivate) Icons.Outlined.Lock else Icons.Outlined.Public,
              contentDescription = if (post.author.isPrivate) "Private" else "Public",
              tint = palette.textMuted,
              modifier = Modifier.size(12.dp)
            )
            if (!post.locationName.isNullOrBlank()) {
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "• ${post.locationName}",
                fontSize = 11.sp,
                color = palette.accentSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }

        // Sleek Pill Follow Button
        if (!isAuthor && onFollowClick != null) {
          Surface(
            color = if (isFollowing) palette.elevated else Color.Transparent,
            shape = RoundedCornerShape(VybeTokens.Radius.pill),
            border = BorderStroke(1.dp, if (isFollowing) palette.border else palette.accent.copy(alpha = 0.65f)),
            modifier = Modifier
              .clip(RoundedCornerShape(VybeTokens.Radius.pill))
              .clickable { onFollowClick.invoke() }
              .testTag("follow_button_${post.id}")
          ) {
            Text(
              text = if (isFollowing) "LINKED" else if (isFollowRequested) "Requested" else "LINK UP",
              fontFamily = PlusJakartaSansFontFamily,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = if (isFollowing) palette.textSecondary else palette.accent,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
        }

        // 3-dot overflow menu
        Box {
          IconButton(
            onClick = { showOptionsMenu = true },
            modifier = Modifier
              .size(48.dp)
              .testTag("post_options_${post.id}")
          ) {
            Icon(
              imageVector = Icons.Default.MoreVert,
              contentDescription = "Post options",
              tint = palette.textMuted,
              modifier = Modifier.size(20.dp)
            )
          }

          DropdownMenu(
            expanded = showOptionsMenu,
            onDismissRequest = { showOptionsMenu = false },
            containerColor = palette.card,
            border = BorderStroke(1.dp, palette.border)
          ) {
            DropdownMenuItem(
              text = { Text("Share Post", color = palette.textPrimary) },
              onClick = {
                showOptionsMenu = false
                onShareClick()
              },
              leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = palette.textSecondary) }
            )
            if (isAuthor) {
              DropdownMenuItem(
                text = { Text("Post Insights", color = palette.textPrimary) },
                onClick = {
                  showOptionsMenu = false
                  showAnalyticsSheet = true
                },
                leadingIcon = { Icon(Icons.Default.Insights, contentDescription = null, tint = palette.accent) }
              )
              HorizontalDivider(color = palette.border, thickness = 0.6.dp)
              DropdownMenuItem(
                text = { Text("Delete Post", color = palette.danger) },
                onClick = {
                  showOptionsMenu = false
                  showDeleteConfirm = true
                },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = palette.danger) }
              )
            } else {
              if (onHidePost != null) {
                DropdownMenuItem(
                  text = { Text("Hide Post", color = palette.textPrimary) },
                  onClick = {
                    showOptionsMenu = false
                    onHidePost()
                  },
                  leadingIcon = { Icon(Icons.Default.VisibilityOff, contentDescription = null, tint = palette.textSecondary) }
                )
              }
              if (onMuteCreator != null) {
                DropdownMenuItem(
                  text = { Text("Mute @${post.author.username}", color = palette.textPrimary) },
                  onClick = {
                    showOptionsMenu = false
                    onMuteCreator()
                  },
                  leadingIcon = { Icon(Icons.Default.VolumeOff, contentDescription = null, tint = palette.textSecondary) }
                )
              }
              if (onReportPost != null) {
                HorizontalDivider(color = palette.border, thickness = 0.6.dp)
                DropdownMenuItem(
                  text = { Text("Report Post", color = palette.danger) },
                  onClick = {
                    showOptionsMenu = false
                    showReportDialog = true
                  },
                  leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = palette.danger) }
                )
              }
            }
          }
        }
      }

      // Caption
      if (post.caption.isNotBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = post.caption,
          fontFamily = InterFontFamily,
          fontSize = 14.sp,
          color = palette.textPrimary,
          lineHeight = 20.sp,
          modifier = Modifier.padding(horizontal = 16.dp)
        )
      }

      // Interactive Feed Music Pill
      val effectiveTrackLabel = post.musicAttachment?.displayLabel ?: post.audioTrackTitle
      if (!effectiveTrackLabel.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Surface(
            color = if (shouldPlayAudio) palette.accent.copy(alpha = 0.14f) else palette.elevated,
            shape = RoundedCornerShape(VybeTokens.Radius.sm),
            border = BorderStroke(1.dp, if (shouldPlayAudio) palette.accent.copy(alpha = 0.5f) else palette.border),
            modifier = Modifier
              .weight(1f, fill = false)
              .clip(RoundedCornerShape(VybeTokens.Radius.sm))
              .clickable { onToggleAudio?.invoke(!isAudioEnabled) }
              .testTag("post_music_toggle_${post.id}")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = Icons.Outlined.MusicNote,
                contentDescription = "Audio track",
                tint = palette.accent,
                modifier = Modifier.size(14.dp)
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                text = effectiveTrackLabel,
                fontSize = 11.sp,
                fontWeight = if (shouldPlayAudio) FontWeight.SemiBold else FontWeight.Normal,
                color = if (shouldPlayAudio) palette.textPrimary else palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Icon(
                imageVector = if (isAudioEnabled) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                contentDescription = if (isAudioEnabled) "Mute feed music" else "Enable feed music",
                tint = if (isAudioEnabled) palette.accent else palette.textMuted,
                modifier = Modifier.size(15.dp)
              )
            }
          }

          if (post.musicAttachment != null && onOpenMusicTrack != null) {
            TextButton(
              onClick = { onOpenMusicTrack(post.musicAttachment) },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
              modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("post_open_track_${post.id}")
            ) {
              Text(
                text = "Track",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = palette.accentSecondary
              )
              Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Open music track page",
                tint = palette.accentSecondary,
                modifier = Modifier.size(14.dp)
              )
            }
          }
        }
      }

      // Media Container — full-width unboxed layout preserving natural aspect ratio
      if (post.mediaUrls.isNotEmpty()) {
        val containerRatio = resolveFeedContainerAspectRatio(
          rawRatio = detectedMediaRatio ?: post.mediaAspectRatio,
          isReel = false
        )
        val openMediaTarget: (() -> Unit)? = when {
          isVideoPost && onOpenReel != null -> onOpenReel
          onOpenPost != null -> onOpenPost
          else -> null
        }

        Spacer(modifier = Modifier.height(10.dp))
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(containerRatio)
            .pointerInput(post.id, isCurrentlyLiked, openMediaTarget) {
              detectTapGestures(
                onTap = { openMediaTarget?.invoke() },
                onDoubleTap = { handleDoubleTapLike() }
              )
            }
            .testTag("post_media_container_${post.id}")
        ) {
          if (post.mediaUrls.size > 1) {
            val pagerState = rememberPagerState(pageCount = { post.mediaUrls.size })
            HorizontalPager(
              state = pagerState,
              modifier = Modifier.fillMaxSize()
            ) { pageIndex ->
              val mediaUrl = post.mediaUrls[pageIndex]
              val isVideo = mediaUrl.contains(".mp4", ignoreCase = true) ||
                mediaUrl.contains(".mov", ignoreCase = true) ||
                mediaUrl.contains(".webm", ignoreCase = true)

              if (isVideo) {
                VybeVideoPlayer(
                  videoUrl = mediaUrl,
                  autoPlay = shouldAutoPlay && (pagerState.currentPage == pageIndex),
                  isLooping = true,
                  initialMuted = !shouldPlayAudio,
                  isPausedExternal = !shouldAutoPlay || anySheetOpen || (pagerState.currentPage != pageIndex),
                  respectReducedMotion = true,
                  fitMode = VideoFitMode.FIT_CONTAIN,
                  feedAudioOwnerId = post.id,
                  onAspectRatioDetected = { ratio -> detectedMediaRatio = ratio },
                  onTapOverlay = if (!isFullscreen) openMediaTarget else null,
                  onDoubleTapOverlay = { handleDoubleTapLike() },
                  onMuteToggled = { muted -> onToggleAudio?.invoke(!muted) },
                  modifier = Modifier.fillMaxSize()
                )
              } else {
                Box(
                  modifier = Modifier.fillMaxSize(),
                  contentAlignment = Alignment.Center
                ) {
                  AsyncImage(
                    model = mediaUrl,
                    contentDescription = "Post media ${pageIndex + 1} by ${post.author.displayName}",
                    contentScale = ContentScale.Fit,
                    onSuccess = { state ->
                      if (post.mediaAspectRatio == null && pageIndex == 0) {
                        val d = state.result.drawable
                        if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                          detectedMediaRatio = d.intrinsicWidth.toFloat() / d.intrinsicHeight.toFloat()
                        }
                      }
                    },
                    modifier = Modifier.fillMaxSize()
                  )
                }
              }
            }

            Box(
              modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp)
                .clip(RoundedCornerShape(VybeTokens.Radius.sm))
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
              Text(
                text = "${pagerState.currentPage + 1}/${post.mediaUrls.size}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
              )
            }
          } else {
            val mediaUrl = post.mediaUrls.first()
            val isVideo = post.mediaType == MediaType.VIDEO ||
              post.mediaType == MediaType.REEL ||
              post.isVybesReel ||
              mediaUrl.contains(".mp4", ignoreCase = true) ||
              mediaUrl.contains(".mov", ignoreCase = true) ||
              mediaUrl.contains(".webm", ignoreCase = true)

            if (isVideo) {
              VybeVideoPlayer(
                videoUrl = mediaUrl,
                autoPlay = shouldAutoPlay,
                isLooping = true,
                initialMuted = !shouldPlayAudio,
                isPausedExternal = !shouldAutoPlay || anySheetOpen,
                respectReducedMotion = true,
                fitMode = VideoFitMode.FIT_CONTAIN,
                feedAudioOwnerId = post.id,
                onAspectRatioDetected = { ratio -> detectedMediaRatio = ratio },
                onTapOverlay = if (!isFullscreen) openMediaTarget else null,
                onDoubleTapOverlay = { handleDoubleTapLike() },
                onMuteToggled = { muted -> onToggleAudio?.invoke(!muted) },
                modifier = Modifier.fillMaxSize()
              )
            } else {
              Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
              ) {
                AsyncImage(
                  model = mediaUrl,
                  contentDescription = "Post media by ${post.author.displayName}",
                  contentScale = ContentScale.Fit,
                  onSuccess = { state ->
                    if (post.mediaAspectRatio == null) {
                      val d = state.result.drawable
                      if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                        detectedMediaRatio = d.intrinsicWidth.toFloat() / d.intrinsicHeight.toFloat()
                      }
                    }
                  },
                  modifier = Modifier.fillMaxSize()
                )
                if (!post.audioTrackTitle.isNullOrBlank() && onToggleAudio != null) {
                  IconButton(
                    onClick = { onToggleAudio(!isAudioEnabled) },
                    modifier = Modifier
                      .align(Alignment.BottomStart)
                      .padding(8.dp)
                      .size(48.dp)
                      .testTag("photo_music_mute_toggle_${post.id}")
                  ) {
                    Box(
                      modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                      contentAlignment = Alignment.Center
                    ) {
                      Icon(
                        imageVector = if (isAudioEnabled) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                        contentDescription = if (isAudioEnabled) "Mute feed music" else "Enable feed music",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                      )
                    }
                  }
                }
              }
            }
          }

          if (isVideoPost && onOpenReel != null && !isFullscreen) {
            Surface(
              color = Color.Black.copy(alpha = 0.65f),
              shape = RoundedCornerShape(VybeTokens.Radius.pill),
              modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .clip(RoundedCornerShape(VybeTokens.Radius.pill))
                .clickable { onOpenReel() }
                .testTag("post_open_reel_${post.id}")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                Icon(
                  imageVector = Icons.Outlined.Fullscreen,
                  contentDescription = "Open in Reels",
                  tint = Color.White,
                  modifier = Modifier.size(16.dp)
                )
                Text(
                  text = "Reels",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = Color.White
                )
              }
            }
          }

          FingerHeartDoubleTapOverlay(
            visible = showDoubleTapResonance,
            burstKey = doubleTapBurstNonce,
            modifier = Modifier.align(Alignment.Center)
          )

          VybeClapReactionAnimation(
            visible = showClapResonance,
            modifier = Modifier.align(Alignment.Center),
            onAnimationFinished = { showClapResonance = false }
          )
        }
      }

      if (showClapResonance && post.mediaUrls.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(110.dp),
          contentAlignment = Alignment.Center
        ) {
          VybeClapReactionAnimation(
            visible = showClapResonance,
            onAnimationFinished = { showClapResonance = false }
          )
        }
      }

      // Action Bar
      Spacer(modifier = Modifier.height(6.dp))
      val displayedCommentsCount = if (post.comments.isNotEmpty()) post.comments.size else post.commentsCount.coerceAtLeast(0)
      val isLiked = post.isLiked || post.userReaction != null

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          FingerHeartReaction(
            isLiked = isLiked,
            userReaction = post.userReaction,
            count = if (isAuthor && post.likesCount > 0) post.likesCount else null,
            iconSize = 23.dp,
            countColorOverride = palette.textPrimary,
            testTag = "like_button_${post.id}",
            onReact = { rx ->
              if (rx == VybeReaction.CLAP) {
                showClapResonance = true
              }
              if (onReact != null) onReact(rx) else onLikeClick()
            },
            onClick = {
              if (isLiked) {
                if (post.userReaction != null && onReact != null) {
                  onReact(post.userReaction!!)
                } else {
                  onLikeClick()
                }
              } else {
                if (onReact != null) onReact(VybeReaction.LOVE) else onLikeClick()
              }
            }
          )

          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
              .clip(RoundedCornerShape(VybeTokens.Radius.sm))
              .clickable { showCommentDialog = true }
              .padding(horizontal = 4.dp, vertical = 6.dp)
              .testTag("comment_button_${post.id}")
          ) {
            Box(
              modifier = Modifier.size(24.dp),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Outlined.ChatBubbleOutline,
                contentDescription = "Comments",
                tint = palette.textPrimary,
                modifier = Modifier.size(22.dp)
              )
            }
            if (displayedCommentsCount > 0) {
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "$displayedCommentsCount",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
              .clip(RoundedCornerShape(VybeTokens.Radius.sm))
              .clickable { onShareClick() }
              .padding(horizontal = 4.dp, vertical = 6.dp)
              .testTag("share_button_${post.id}")
          ) {
            Box(
              modifier = Modifier.size(24.dp),
              contentAlignment = Alignment.Center
            ) {
              VybeCenteredShareIcon(
                tint = palette.textPrimary,
                size = 22.dp,
                contentDescriptionText = "Share"
              )
            }
            if (post.sharesCount > 0) {
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "${post.sharesCount}",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
              )
            }
          }
        }

        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable { onSaveClick() }
            .testTag("save_button_${post.id}"),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = if (post.isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
            contentDescription = if (post.isSaved) "Remove from saved" else "Save post",
            tint = if (post.isSaved) palette.accent else palette.textPrimary,
            modifier = Modifier.size(23.dp)
          )
        }
      }

      // Comments Preview Section
      Spacer(modifier = Modifier.height(6.dp))
      val topComment = post.comments.firstOrNull()

      if (topComment != null) {
        val previewAuthor = topComment.author.displayName.ifBlank { topComment.author.username }
        val previewContent = topComment.content
        val previewAvatar = topComment.author.avatarUrl
        val previewTime = rememberRelativeTimestamp(topComment.createdAtIso, topComment.timestamp)

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Box(
              modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(palette.elevated),
              contentAlignment = Alignment.Center
            ) {
              if (previewAvatar.isNotBlank()) {
                AsyncImage(
                  model = previewAvatar,
                  contentDescription = null,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
              } else {
                Text(
                  text = previewAuthor.take(1).uppercase(),
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  color = palette.textPrimary
                )
              }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = previewAuthor,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  color = palette.textPrimary
                )
                VerificationBadge(user = topComment.author, iconSize = 14.dp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = previewContent,
                  fontSize = 12.sp,
                  color = palette.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.weight(1f))
                val previewRx = topComment.userReaction ?: localCommentReactions[topComment.id]
                val isPreviewCommentLiked = previewRx != null || topComment.isLiked
                FingerHeartReaction(
                  isLiked = isPreviewCommentLiked,
                  userReaction = previewRx,
                  count = maxOf(topComment.likesCount, if (isPreviewCommentLiked) 1 else 0).takeIf { it > 0 },
                  iconSize = 15.dp,
                  compactPadding = true,
                  testTag = "comment_preview_like_${topComment.id}",
                  onReact = { rx ->
                    if (onReactComment != null) {
                      onReactComment(topComment.id, rx)
                    } else {
                      if (localCommentReactions[topComment.id] == rx) localCommentReactions.remove(topComment.id)
                      else localCommentReactions[topComment.id] = rx
                    }
                  },
                  onClick = {
                    val targetRx = previewRx ?: VybeReaction.LOVE
                    if (onReactComment != null) {
                      onReactComment(topComment.id, targetRx)
                    } else {
                      if (localCommentReactions.containsKey(topComment.id)) localCommentReactions.remove(topComment.id)
                      else localCommentReactions[topComment.id] = VybeReaction.LOVE
                    }
                  }
                )
              }
              Spacer(modifier = Modifier.height(2.dp))
              Row(verticalAlignment = Alignment.CenterVertically) {
                if (previewTime.isNotBlank()) {
                  Text(
                    text = previewTime,
                    fontSize = 10.sp,
                    color = palette.textMuted
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                }
                Text(
                  text = "Reply",
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Medium,
                  color = palette.textSecondary,
                  modifier = Modifier.clickable { showCommentDialog = true }
                )
              }
            }
          }

          if (displayedCommentsCount > 1) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "View all $displayedCommentsCount comments >",
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              color = palette.accent,
              modifier = Modifier
                .clickable { showCommentDialog = true }
                .testTag("view_all_comments_${post.id}")
            )
          }
        }
      } else {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable { showCommentDialog = true }
            .padding(vertical = 4.dp)
            .testTag("view_all_comments_${post.id}"),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = if (displayedCommentsCount > 0) "View all $displayedCommentsCount comments >" else "Add a comment...",
            fontSize = 12.sp,
            color = if (displayedCommentsCount > 0) palette.accent else palette.textMuted,
            fontWeight = if (displayedCommentsCount > 0) FontWeight.Medium else FontWeight.Normal
          )
        }
      }
    }
    HorizontalDivider(thickness = 0.6.dp, color = palette.border)
  }

  // VYBE Comments Bottom Sheet
  if (showCommentDialog) {
    val displayedCount = if (post.comments.isNotEmpty()) post.comments.size else post.commentsCount.coerceAtLeast(0)
    val commentSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { showCommentDialog = false },
      sheetState = commentSheetState,
      contentWindowInsets = { WindowInsets(0.dp) },
      dragHandle = { BottomSheetDefaults.DragHandle(color = palette.border) },
      containerColor = palette.card,
      contentColor = palette.textPrimary
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .navigationBarsPadding()
          .imePadding()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = "Comments ($displayedCount)",
            fontFamily = PlusJakartaSansFontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
        }

        HorizontalDivider(color = palette.border)

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .heightIn(min = 100.dp, max = 260.dp)
        ) {
          if (post.comments.isEmpty()) {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
              contentAlignment = Alignment.Center
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                  Icons.Outlined.ChatBubbleOutline,
                  contentDescription = null,
                  tint = palette.textMuted,
                  modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("No comments yet", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = palette.textPrimary)
                Text(
                  "Start a thoughtful conversation below.",
                  fontSize = 12.sp,
                  color = palette.textSecondary
                )
              }
            }
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
              items(post.comments, key = { it.id }) { comment ->
                val commentRelativeTime = rememberRelativeTimestamp(comment.createdAtIso, comment.timestamp)
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.Top
                ) {
                  VybeAvatar(user = comment.author, size = 36.dp, onClick = { onUserClick(comment.author) })
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text(comment.author.displayName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = palette.textPrimary)
                      VerificationBadge(user = comment.author, iconSize = 15.dp)
                      if (commentRelativeTime.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(commentRelativeTime, fontSize = 11.sp, color = palette.textMuted)
                      }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                      text = comment.content,
                      fontSize = 13.sp,
                      color = palette.textPrimary,
                      lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = "Reply",
                      fontSize = 11.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = palette.textSecondary,
                      modifier = Modifier.clickable { commentText = "@${comment.author.username} " }
                    )
                  }
                  val commentRx = comment.userReaction ?: localCommentReactions[comment.id]
                  val isCommentLiked = commentRx != null || comment.isLiked
                  FingerHeartReaction(
                    isLiked = isCommentLiked,
                    userReaction = commentRx,
                    count = maxOf(comment.likesCount, if (isCommentLiked) 1 else 0),
                    iconSize = 17.dp,
                    compactPadding = true,
                    testTag = "comment_like_button_${comment.id}",
                    onReact = { rx ->
                      if (onReactComment != null) {
                        onReactComment(comment.id, rx)
                      } else {
                        if (localCommentReactions[comment.id] == rx) localCommentReactions.remove(comment.id)
                        else localCommentReactions[comment.id] = rx
                      }
                    },
                    onClick = {
                      val targetRx = commentRx ?: VybeReaction.LOVE
                      if (onReactComment != null) {
                        onReactComment(comment.id, targetRx)
                      } else {
                        if (localCommentReactions.containsKey(comment.id)) localCommentReactions.remove(comment.id)
                        else localCommentReactions[comment.id] = VybeReaction.LOVE
                      }
                    }
                  )
                }
              }
            }
          }
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          OutlinedTextField(
            value = commentText,
            onValueChange = { commentText = it },
            placeholder = { Text("Add a comment for ${post.author.displayName}...") },
            maxLines = 4,
            shape = RoundedCornerShape(VybeTokens.Radius.pill),
            colors = vybeTextFieldColors(palette = palette),
            modifier = Modifier
              .weight(1f)
              .testTag("comment_input_${post.id}")
          )
          Spacer(modifier = Modifier.width(8.dp))
          IconButton(
            onClick = {
              val clean = commentText.trim()
              if (clean.isNotEmpty()) {
                if (onAddComment != null) onAddComment(clean) else onCommentClick()
                commentText = ""
              }
            },
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(palette.accent)
          ) {
            Icon(
              Icons.AutoMirrored.Filled.Send,
              contentDescription = "Send Comment",
              tint = contrastingContentColor(palette.accent),
              modifier = Modifier.size(18.dp)
            )
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
      }
    }
  }

  // Personal Post Analytics Bottom Sheet
  if (showAnalyticsSheet) {
    ModalBottomSheet(
      onDismissRequest = { showAnalyticsSheet = false },
      dragHandle = { BottomSheetDefaults.DragHandle(color = palette.border) },
      containerColor = palette.card,
      contentColor = palette.textPrimary
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 12.dp)
          .navigationBarsPadding()
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text(
              text = "Post Insights",
              fontFamily = PlusJakartaSansFontFamily,
              fontSize = 18.sp,
              fontWeight = FontWeight.Bold,
              color = palette.textPrimary
            )
            Text(
              text = "Live backend metrics for your post",
              fontSize = 12.sp,
              color = palette.textSecondary
            )
          }
          Surface(
            color = palette.accent.copy(alpha = 0.16f),
            shape = RoundedCornerShape(VybeTokens.Radius.sm)
          ) {
            Text(
              text = "Author View",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = palette.accent,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        val effectiveCommentTotal = if (post.comments.isNotEmpty()) post.comments.size else post.commentsCount.coerceAtLeast(0)

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          AnalyticsMetricCard("Views", "${post.viewsCount}", Icons.Default.Visibility, palette.accentSecondary, palette, Modifier.weight(1f))
          Surface(
            color = palette.elevated,
            shape = RoundedCornerShape(VybeTokens.Radius.md),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.weight(1f)
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              VybeLikeIcon(isLiked = true, size = 18.dp, contentDescriptionText = null)
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "${post.likesCount}",
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary
              )
              Text("Likes", fontSize = 11.sp, color = palette.textSecondary)
            }
          }
          AnalyticsMetricCard("Comments", "$effectiveCommentTotal", Icons.Default.ChatBubble, palette.accent, palette, Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          AnalyticsMetricCard("Saves", "${post.savesCount}", Icons.Default.Bookmark, palette.accent, palette, Modifier.weight(1f))
          AnalyticsMetricCard("Shares", "${post.sharesCount}", Icons.Default.Share, palette.accentSecondary, palette, Modifier.weight(1f))
          val totalInteractions = post.likesCount + effectiveCommentTotal + post.savesCount
          val rate = ((totalInteractions.toFloat() / post.viewsCount.coerceAtLeast(1).toFloat()) * 100).let { "%.1f".format(it) }
          AnalyticsMetricCard("Engagement", "$rate%", Icons.Default.TrendingUp, palette.success, palette, Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(20.dp))
        VybeSecondaryButton(
          text = "Done",
          onClick = { showAnalyticsSheet = false },
          modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }

  // Delete Post Confirmation Dialog
  if (showDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      containerColor = palette.card,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textSecondary,
      title = { Text("Delete Post?", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
      text = {
        Text("This permanently deletes the post record and removes the associated media object from Supabase Storage.", color = palette.textSecondary)
      },
      confirmButton = {
        Button(
          onClick = {
            showDeleteConfirm = false
            onDeleteClick?.invoke()
          },
          colors = ButtonDefaults.buttonColors(containerColor = palette.danger)
        ) {
          Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteConfirm = false }) {
          Text("Cancel", color = palette.textSecondary)
        }
      }
    )
  }

  // Report Post Dialog
  if (showReportDialog && onReportPost != null) {
    val reasons = listOf(
      "Spam or Misleading",
      "Harassment or Bullying",
      "Copyright Infringement",
      "Inappropriate Content",
      "Impersonation"
    )
    AlertDialog(
      onDismissRequest = { showReportDialog = false },
      containerColor = palette.card,
      titleContentColor = palette.textPrimary,
      textContentColor = palette.textSecondary,
      title = { Text("Report Post", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Select a reason for reporting this post:", fontSize = 12.sp, color = palette.textSecondary)
          reasons.forEach { reason ->
            Surface(
              shape = RoundedCornerShape(VybeTokens.Radius.sm),
              color = if (selectedReportReason == reason) palette.danger.copy(alpha = 0.14f) else palette.elevated,
              border = BorderStroke(1.dp, if (selectedReportReason == reason) palette.danger.copy(alpha = 0.4f) else palette.border),
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(VybeTokens.Radius.sm))
                .clickable { selectedReportReason = reason }
            ) {
              Text(
                text = reason,
                fontSize = 13.sp,
                fontWeight = if (selectedReportReason == reason) FontWeight.Bold else FontWeight.Normal,
                color = palette.textPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            showReportDialog = false
            onReportPost(selectedReportReason)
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
private fun AnalyticsMetricCard(
  title: String,
  value: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  iconTint: Color,
  palette: VybePalette,
  modifier: Modifier = Modifier
) {
  Surface(
    color = palette.elevated,
    shape = RoundedCornerShape(VybeTokens.Radius.md),
    border = BorderStroke(1.dp, palette.border),
    modifier = modifier
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = value,
        fontFamily = PlusJakartaSansFontFamily,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary
      )
      Text(
        text = title,
        fontSize = 11.sp,
        color = palette.textSecondary
      )
    }
  }
}

@Composable
fun VybeCenteredShareIcon(
  tint: Color,
  size: Dp = 22.dp,
  contentDescriptionText: String? = "Share"
) {
  Canvas(
    modifier = Modifier
      .size(size)
      .then(
        if (contentDescriptionText != null) {
          Modifier.semantics { contentDescription = contentDescriptionText }
        } else {
          Modifier
        }
      )
  ) {
    val w = this.size.width
    val h = this.size.height
    val strokePx = (w * 0.085f).coerceAtLeast(1.8f)

    val outer = Path().apply {
      moveTo(w * 0.875f, h * 0.145f)
      lineTo(w * 0.125f, h * 0.455f)
      lineTo(w * 0.435f, h * 0.565f)
      lineTo(w * 0.545f, h * 0.875f)
      close()
    }
    drawPath(
      path = outer,
      color = tint,
      style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawLine(
      color = tint,
      start = androidx.compose.ui.geometry.Offset(w * 0.875f, h * 0.145f),
      end = androidx.compose.ui.geometry.Offset(w * 0.435f, h * 0.565f),
      strokeWidth = strokePx,
      cap = StrokeCap.Round
    )
  }
}
