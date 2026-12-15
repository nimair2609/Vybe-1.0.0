package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.MediaType
import com.example.data.model.Post
import com.example.data.model.VybeReaction
import com.example.ui.Screen
import com.example.ui.VybeViewModel
import com.example.ui.components.FingerHeartReaction
import com.example.ui.components.SmartReelVideoPlayer
import com.example.ui.components.VerificationBadge
import com.example.ui.components.VybeAvatar
import com.example.ui.components.VybeEmptyState
import com.example.ui.components.VybeFollowButton
import com.example.ui.components.VybeReelsSkeleton
import com.example.ui.components.contrastingContentColor
import com.example.ui.theme.*
import com.example.util.rememberRelativeTimestamp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsViewerScreen(viewModel: VybeViewModel) {
  val palette = LocalVybePalette.current
  val posts by viewModel.posts.collectAsState()
  val isSyncingFeed by viewModel.isSyncingFeed.collectAsState()
  val feedSyncError by viewModel.feedSyncError.collectAsState()
  val hasMoreFeedPosts by viewModel.hasMoreFeedPosts.collectAsState()
  val hiddenPostIds by viewModel.hiddenPostIds.collectAsState()
  val mutedCreatorIds by viewModel.mutedCreatorIds.collectAsState()
  val followingUserIds by viewModel.followingUserIds.collectAsState()
  val requestedFollowUserIds by viewModel.requestedFollowUserIds.collectAsState()
  val currentUser by viewModel.currentUser.collectAsState()
  val isAudioEnabled by viewModel.isFeedAudioEnabled.collectAsState()
  val targetReelPostId by viewModel.targetReelPostId.collectAsState()

  val lifecycleOwner = LocalLifecycleOwner.current
  var isLifecycleResumed by remember {
    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
  }
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, _ ->
      isLifecycleResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val reelPosts = remember(posts, hiddenPostIds, mutedCreatorIds) {
    posts.filter { post ->
      if (post.isArchived || hiddenPostIds.contains(post.id) || mutedCreatorIds.contains(post.author.id)) {
        return@filter false
      }
      val firstMedia = post.mediaUrls.firstOrNull().orEmpty()
      if (firstMedia.isBlank()) return@filter false
      post.isVybesReel ||
        post.mediaType == MediaType.REEL ||
        post.mediaType == MediaType.VIDEO ||
        firstMedia.contains(".mp4", ignoreCase = true) ||
        firstMedia.contains(".mov", ignoreCase = true) ||
        firstMedia.contains(".webm", ignoreCase = true)
    }
  }

  var activeCommentPostId by remember { mutableStateOf<String?>(null) }
  val activeCommentPost = remember(reelPosts, activeCommentPostId) {
    activeCommentPostId?.let { id -> reelPosts.firstOrNull { it.id == id } }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .testTag("reels_viewer_screen")
  ) {
    when {
      reelPosts.isEmpty() && isSyncingFeed -> {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center
        ) {
          com.example.ui.components.VybeSectionLoader(
            message = androidx.compose.ui.res.stringResource(com.example.R.string.loading_reels),
            darkSurfaceContext = true,
            onRetry = { viewModel.triggerFeedRefresh() },
            testTag = "vybe_reels_skeleton"
          )
        }
      }
      reelPosts.isEmpty() && !feedSyncError.isNullOrBlank() -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center
        ) {
          com.example.ui.components.VybeLoadingErrorCard(
            message = feedSyncError.orEmpty(),
            onRetry = { viewModel.triggerFeedRefresh() },
            darkSurfaceContext = true,
            testTag = "reels_error_card"
          )
        }
      }
      reelPosts.isEmpty() -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center
        ) {
          VybeEmptyState(
            icon = Icons.Outlined.OndemandVideo,
            title = "No Reels Yet",
            subtitle = "Short vertical videos and VYBE Reels from creators you follow will appear here.",
            actionLabel = "Create Reel",
            onAction = { viewModel.navigateTo(Screen.CREATE_POST) },
            modifier = Modifier.testTag("reels_empty_state")
          )
        }
      }
      else -> {
        val pagerState = rememberPagerState(pageCount = { reelPosts.size })

        LaunchedEffect(targetReelPostId, reelPosts) {
          val targetId = targetReelPostId
          if (!targetId.isNullOrBlank() && reelPosts.isNotEmpty()) {
            val idx = reelPosts.indexOfFirst { it.id == targetId }
            if (idx >= 0) {
              pagerState.scrollToPage(idx)
            }
            viewModel.clearTargetReelPostId()
          }
        }

        val currentReel = reelPosts.getOrNull(pagerState.currentPage)
        LaunchedEffect(currentReel?.id) {
          val active = currentReel ?: return@LaunchedEffect
          viewModel.recordPostView(active.id)
          if (pagerState.currentPage >= reelPosts.lastIndex - 1 && hasMoreFeedPosts) {
            viewModel.loadMoreFeedPosts()
          }
        }

        VerticalPager(
          state = pagerState,
          key = { index -> reelPosts[index].id },
          beyondViewportPageCount = 1,
          modifier = Modifier
            .fillMaxSize()
            .testTag("reels_vertical_pager")
        ) { page ->
          val post = reelPosts[page]
          val videoUrl = post.mediaUrls.firstOrNull().orEmpty()
          val isPageActive = page == pagerState.currentPage && isLifecycleResumed && activeCommentPost == null

          ReelItemPage(
            post = post,
            videoUrl = videoUrl,
            isPageActive = isPageActive,
            isMuted = !isAudioEnabled,
            isOwnPost = currentUser?.id?.equals(post.author.id, ignoreCase = true) == true,
            isFollowed = followingUserIds.contains(post.author.id) || post.author.isFollowedByMe,
            isFollowRequested = requestedFollowUserIds.contains(post.author.id) || post.author.isFollowRequestedByMe,
            onToggleMute = { viewModel.toggleFeedAudio() },
            onDoubleTapLike = { viewModel.ensurePostLoved(post.id) },
            onLikeClick = { viewModel.toggleLike(post.id) },
            onReact = { rx -> viewModel.reactToPost(post.id, rx) },
            onCommentClick = {
              activeCommentPostId = post.id
              viewModel.loadCommentsForPost(post.id)
            },
            onShareClick = { viewModel.openPostShareSheet(post) },
            onSaveClick = { viewModel.toggleSave(post.id) },
            onFollowClick = { viewModel.toggleFollowUser(post.author.id) },
            onAuthorClick = { viewModel.openUserProfile(post.author) },
            onMusicClick = {
              post.musicAttachment?.let { viewModel.openMusicTrackPage(it) }
            }
          )
        }

        // Top subtle header bar inside Reels
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter)
            .padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = "Reels",
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 19.sp,
            color = Color.White
          )
          IconButton(
            onClick = { viewModel.navigateTo(Screen.CREATE_POST) },
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.45f))
              .testTag("reels_create_button")
          ) {
            Icon(
              imageVector = Icons.Default.PhotoCamera,
              contentDescription = "Create Reel",
              tint = Color.White,
              modifier = Modifier.size(20.dp)
            )
          }
        }
      }
    }
  }

  // Real Comments Bottom Sheet for active Reel
  if (activeCommentPost != null) {
    var commentInput by remember(activeCommentPost.id) { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val commentCount = if (activeCommentPost.comments.isNotEmpty()) {
      activeCommentPost.comments.size
    } else {
      activeCommentPost.commentsCount.coerceAtLeast(0)
    }

    ModalBottomSheet(
      onDismissRequest = { activeCommentPostId = null },
      sheetState = sheetState,
      dragHandle = { BottomSheetDefaults.DragHandle(color = palette.border) },
      containerColor = palette.card,
      contentColor = palette.textPrimary,
      modifier = Modifier.testTag("reels_comments_sheet")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .navigationBarsPadding()
          .imePadding()
      ) {
        Text(
          text = "Comments ($commentCount)",
          fontFamily = PlusJakartaSansFontFamily,
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary,
          modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .padding(bottom = 12.dp)
        )
        HorizontalDivider(color = palette.border)

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp, max = 300.dp)
        ) {
          if (activeCommentPost.comments.isEmpty()) {
            Box(
              modifier = Modifier.fillMaxSize().padding(24.dp),
              contentAlignment = Alignment.Center
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                  Icons.Outlined.ChatBubbleOutline,
                  contentDescription = null,
                  tint = palette.textMuted,
                  modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("No comments yet", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = palette.textPrimary)
                Text("Be the first to react to this reel.", fontSize = 12.sp, color = palette.textSecondary)
              }
            }
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
              items(activeCommentPost.comments, key = { it.id }) { comment ->
                val relTime = rememberRelativeTimestamp(comment.createdAtIso, comment.timestamp)
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.Top
                ) {
                  VybeAvatar(
                    user = comment.author,
                    size = 34.dp,
                    showPulseDot = false,
                    onClick = {
                      activeCommentPostId = null
                      viewModel.openUserProfile(comment.author)
                    }
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        text = comment.author.displayName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = palette.textPrimary
                      )
                      VerificationBadge(user = comment.author, iconSize = 14.dp)
                      if (relTime.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(relTime, fontSize = 11.sp, color = palette.textMuted)
                      }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                      text = comment.content,
                      fontSize = 13.sp,
                      color = palette.textPrimary,
                      lineHeight = 18.sp
                    )
                  }
                  val isCommentLiked = comment.userReaction != null || comment.isLiked
                  FingerHeartReaction(
                    isLiked = isCommentLiked,
                    userReaction = comment.userReaction,
                    count = maxOf(comment.likesCount, if (isCommentLiked) 1 else 0),
                    iconSize = 16.dp,
                    compactPadding = true,
                    onReact = { rx -> viewModel.reactToComment(activeCommentPost.id, comment.id, rx) },
                    onClick = {
                      val targetRx = comment.userReaction ?: VybeReaction.VYBE
                      viewModel.reactToComment(activeCommentPost.id, comment.id, targetRx)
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
            value = commentInput,
            onValueChange = { commentInput = it },
            placeholder = { Text("Add a comment for @${activeCommentPost.author.username}...") },
            maxLines = 3,
            shape = RoundedCornerShape(VybeTokens.Radius.pill),
            modifier = Modifier
              .weight(1f)
              .testTag("reel_comment_input")
          )
          Spacer(modifier = Modifier.width(8.dp))
          val sendTint = contrastingContentColor(palette.accent)
          IconButton(
            onClick = {
              val clean = commentInput.trim()
              if (clean.isNotEmpty()) {
                viewModel.addComment(activeCommentPost.id, clean)
                commentInput = ""
              }
            },
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(palette.accent)
              .testTag("reel_send_comment_btn")
          ) {
            Icon(
              Icons.AutoMirrored.Filled.Send,
              contentDescription = "Send Comment",
              tint = sendTint,
              modifier = Modifier.size(18.dp)
            )
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
      }
    }
  }
}

@Composable
private fun ReelItemPage(
  post: Post,
  videoUrl: String,
  isPageActive: Boolean,
  isMuted: Boolean,
  isOwnPost: Boolean,
  isFollowed: Boolean,
  isFollowRequested: Boolean,
  onToggleMute: () -> Unit,
  onDoubleTapLike: () -> Unit,
  onLikeClick: () -> Unit,
  onReact: (VybeReaction) -> Unit,
  onCommentClick: () -> Unit,
  onShareClick: () -> Unit,
  onSaveClick: () -> Unit,
  onFollowClick: () -> Unit,
  onAuthorClick: () -> Unit,
  onMusicClick: () -> Unit
) {
  var isCaptionExpanded by remember(post.id) { mutableStateOf(false) }
  val isLiked = post.isLiked || post.userReaction != null
  val commentsTotal = if (post.comments.isNotEmpty()) post.comments.size else post.commentsCount.coerceAtLeast(0)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .testTag("reel_page_${post.id}")
  ) {
    SmartReelVideoPlayer(
      videoUrl = videoUrl,
      isActive = isPageActive,
      isMuted = isMuted,
      onMuteToggle = onToggleMute,
      onDoubleTap = onDoubleTapLike,
      modifier = Modifier.fillMaxSize()
    )

    // Bottom contrast scrim so author metadata and caption remain crisp on bright footage
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(240.dp)
        .align(Alignment.BottomCenter)
        .background(
          Brush.verticalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
          )
        )
    )

    // Right Vertical Action Rail (48dp touch targets)
    Column(
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 10.dp, bottom = 26.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FingerHeartReaction(
          isLiked = isLiked,
          userReaction = post.userReaction,
          count = null,
          iconSize = 28.dp,
          forceDarkSurface = true,
          inactiveTintOverride = Color.White,
          onReact = onReact,
          onClick = onLikeClick,
          testTag = "reel_like_${post.id}"
        )
        Text(
          text = formatReelCount(post.likesCount),
          color = Color.White,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold
        )
      }

      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
          onClick = onCommentClick,
          modifier = Modifier
            .size(48.dp)
            .testTag("reel_comment_${post.id}")
        ) {
          Icon(
            imageVector = Icons.Outlined.ChatBubbleOutline,
            contentDescription = "Comments",
            tint = Color.White,
            modifier = Modifier.size(26.dp)
          )
        }
        Text(
          text = formatReelCount(commentsTotal),
          color = Color.White,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold
        )
      }

      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
          onClick = onShareClick,
          modifier = Modifier
            .size(48.dp)
            .testTag("reel_share_${post.id}")
        ) {
          Icon(
            imageVector = Icons.Outlined.Send,
            contentDescription = "Share Reel",
            tint = Color.White,
            modifier = Modifier.size(25.dp)
          )
        }
        Text(
          text = formatReelCount(post.sharesCount),
          color = Color.White,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold
        )
      }

      IconButton(
        onClick = onSaveClick,
        modifier = Modifier
          .size(48.dp)
          .testTag("reel_save_${post.id}")
      ) {
        Icon(
          imageVector = if (post.isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
          contentDescription = if (post.isSaved) "Remove bookmark" else "Save Reel",
          tint = Color.White,
          modifier = Modifier.size(26.dp)
        )
      }
    }

    // Bottom-Left Author, Follow & Caption Overlay
    Column(
      modifier = Modifier
        .align(Alignment.BottomStart)
        .padding(start = 16.dp, end = 78.dp, bottom = 22.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        VybeAvatar(
          user = post.author,
          size = 40.dp,
          showPulseDot = false,
          onClick = onAuthorClick
        )
        Column(
          modifier = Modifier
            .weight(1f, fill = false)
            .clickable { onAuthorClick() }
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = post.author.displayName.ifBlank { "@${post.author.username}" },
              fontFamily = PlusJakartaSansFontFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(4.dp))
            VerificationBadge(user = post.author, iconSize = 15.dp)
          }
          Text(
            text = "@${post.author.username}",
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        if (!isOwnPost) {
          VybeFollowButton(
            isFollowing = isFollowed,
            isFollowRequested = isFollowRequested,
            followsMe = post.author.followsMe,
            targetUsername = post.author.username,
            compact = true,
            onClick = onFollowClick
          )
        }
      }

      if (post.caption.isNotBlank()) {
        Text(
          text = post.caption,
          fontSize = 13.sp,
          color = Color.White,
          lineHeight = 18.sp,
          maxLines = if (isCaptionExpanded) 6 else 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.clickable { isCaptionExpanded = !isCaptionExpanded }
        )
      }

      val trackLabel = post.musicAttachment?.title
        ?: post.audioTrackTitle?.takeIf { it.isNotBlank() }
      if (!trackLabel.isNullOrBlank()) {
        Surface(
          color = Color.White.copy(alpha = 0.14f),
          border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.25f)),
          shape = RoundedCornerShape(VybeTokens.Radius.pill),
          modifier = Modifier
            .clip(RoundedCornerShape(VybeTokens.Radius.pill))
            .then(
              if (post.musicAttachment != null) Modifier.clickable { onMusicClick() } else Modifier
            )
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            Icon(
              imageVector = Icons.Default.MusicNote,
              contentDescription = "Audio Track",
              tint = Color.White,
              modifier = Modifier.size(13.dp)
            )
            Text(
              text = trackLabel,
              color = Color.White,
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
    }
  }
}

private fun formatReelCount(count: Int): String {
  val safe = count.coerceAtLeast(0)
  return when {
    safe >= 1_000_000 -> String.format("%.1fM", safe / 1_000_000.0).replace(".0M", "M")
    safe >= 1_000 -> String.format("%.1fK", safe / 1_000.0).replace(".0K", "K")
    else -> safe.toString()
  }
}
