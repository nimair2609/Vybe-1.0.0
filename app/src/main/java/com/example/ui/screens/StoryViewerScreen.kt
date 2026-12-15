package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.Story
import com.example.data.model.StoryAudience
import com.example.data.model.StoryMediaType
import com.example.data.model.VybeReaction
import com.example.data.repository.MessagingEligibility
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import android.os.SystemClock
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.VybeViewModel
import com.example.ui.components.FingerHeartReaction
import com.example.ui.components.StoryGradients
import com.example.ui.components.VerificationBadge
import com.example.ui.components.VideoFitMode
import com.example.ui.components.VybeAvatar
import com.example.ui.components.VybeEmptyState
import com.example.ui.components.VybeLikeIcon
import com.example.ui.components.VybeVideoPlayer
import com.example.ui.theme.*
import com.example.util.rememberRelativeTimestamp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * VYBE Full-Screen Story Viewer:
 * - Plays real uploaded video stories with `VybeVideoPlayer` (`VideoFitMode.FIT_CONTAIN`),
 *   supporting both portrait (9:16) and landscape (16:9) dimensions cleanly without stretching or cropping.
 * - Marks stories viewed in Supabase immediately as they are watched.
 * - Sends real direct replies when messaging rules allow, and supports reporting (including Copyright Infringement) or deleting own stories.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryViewerScreen(viewModel: VybeViewModel) {
  BackHandler {
    viewModel.closeStoryViewer()
  }

  val sequenceStories by viewModel.activeStorySequence.collectAsState()
  val allStories by viewModel.stories.collectAsState()
  val currentIndex by viewModel.currentStoryIndex.collectAsState()
  val currentUser by viewModel.currentUser.collectAsState()
  val allUsers by viewModel.allUsers.collectAsState()
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()

  // Guard initial touch-up bleed from tapping a Story ring in StoryCarousel
  val viewerMountedAtMs = remember { SystemClock.elapsedRealtime() }
  var isLifecyclePaused by remember { mutableStateOf(false) }

  DisposableEffect(lifecycleOwner) {
    com.example.util.FeedAudioController.stopAll()
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecyclePaused = true
        Lifecycle.Event.ON_RESUME -> isLifecyclePaused = false
        else -> {}
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      com.example.util.FeedAudioController.stopMusicTrack("story_music")
    }
  }

  val stories = remember(sequenceStories, allStories) {
    sequenceStories.map { seqItem ->
      allStories.firstOrNull { it.id == seqItem.id } ?: seqItem
    }
  }

  if (stories.isEmpty()) {
    LaunchedEffect(Unit) {
      delay(120L)
      if (viewModel.activeStorySequence.value.isEmpty()) {
        viewModel.closeStoryViewer()
      }
    }
    return
  }

  val safeIndex = currentIndex.coerceIn(0, stories.size - 1)
  val currentStory = stories[safeIndex]
  val isMe = currentUser != null && currentStory.author.id.equals(currentUser?.id, ignoreCase = true)
  val relativeTimestamp = rememberRelativeTimestamp(currentStory.createdAtIso, currentStory.timestamp)

  var isPaused by remember { mutableStateOf(false) }
  var isMuted by remember { mutableStateOf(false) }
  var replyMessage by remember { mutableStateOf("") }
  var reactionToast by remember { mutableStateOf<String?>(null) }
  var showMenuDropdown by remember { mutableStateOf(false) }
  var showViewersSheet by remember { mutableStateOf(false) }
  var showCommentsSheet by remember { mutableStateOf(false) }
  var videoDurationMs by remember(currentStory.id) { mutableIntStateOf(15000) }
  var mediaRetryNonce by remember(currentStory.id) { mutableIntStateOf(0) }

  val requiresRemoteMediaLoad = remember(currentStory.id, currentStory.mediaType, currentStory.mediaUrl) {
    (currentStory.mediaType == StoryMediaType.PHOTO || currentStory.mediaType == StoryMediaType.VIDEO) &&
      currentStory.mediaUrl.isNotBlank()
  }
  var isMediaReady by remember(currentStory.id, mediaRetryNonce) {
    mutableStateOf(!requiresRemoteMediaLoad)
  }
  var mediaLoadError by remember(currentStory.id, mediaRetryNonce) {
    mutableStateOf<String?>(null)
  }

  val effectivelyPaused = isPaused ||
    isLifecyclePaused ||
    showViewersSheet ||
    showCommentsSheet ||
    showMenuDropdown ||
    replyMessage.isNotEmpty()

  // Mark story viewed in backend whenever active story changes, and load genuine viewers if own story
  LaunchedEffect(currentStory.id, isMe) {
    viewModel.markStoryViewed(currentStory.id)
    if (isMe) {
      viewModel.loadStoryViewers(currentStory.id)
    }
  }

  val progress = remember(currentStory.id) { Animatable(0f) }

  // Countdown starts ONLY after media is decoded/prepared and never runs during buffering or error states
  LaunchedEffect(currentStory.id, effectivelyPaused, isMediaReady, mediaLoadError, videoDurationMs) {
    if (!effectivelyPaused && isMediaReady && mediaLoadError == null) {
      val targetDuration = if (currentStory.mediaType == StoryMediaType.VIDEO) {
        videoDurationMs.coerceIn(4000, 60000)
      } else {
        5500
      }
      val remainingFraction = (1f - progress.value).coerceIn(0.05f, 1f)
      progress.animateTo(
        targetValue = 1f,
        animationSpec = tween(
          durationMillis = (targetDuration * remainingFraction).toInt().coerceAtLeast(350),
          easing = LinearEasing
        )
      )
      if (progress.value >= 0.995f) {
        val hasNext = viewModel.nextStory()
        if (!hasNext) {
          viewModel.closeStoryViewer()
        }
      }
    }
  }

  LaunchedEffect(currentStory.id, currentStory.mediaType, isMuted, effectivelyPaused) {
    if (currentStory.mediaType == StoryMediaType.MUSIC && !isMuted && !effectivelyPaused) {
      com.example.util.FeedAudioController.syncPostMusicTrack(
        postId = "story_music",
        audioTrackTitle = currentStory.musicTrackTitle ?: "Original Sound",
        shouldPlayAudio = true
      )
    } else {
      com.example.util.FeedAudioController.stopMusicTrack("story_music")
    }
  }

  LaunchedEffect(reactionToast) {
    if (reactionToast != null) {
      delay(1600)
      reactionToast = null
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .imePadding()
      .testTag("story_viewer_screen")
  ) {
    // 1. Story Visual Content Canvas with Hold-to-Pause, Left/Right Tap Navigation, and Swipe-Down to Close
    Box(
      modifier = Modifier
        .fillMaxSize()
        .pointerInput(currentStory.id) {
          var dragTotalY = 0f
          detectVerticalDragGestures(
            onDragStart = {
              dragTotalY = 0f
              isPaused = true
            },
            onDragEnd = {
              isPaused = false
              if (dragTotalY > 110f) {
                viewModel.closeStoryViewer()
              }
              dragTotalY = 0f
            },
            onDragCancel = {
              isPaused = false
              dragTotalY = 0f
            },
            onVerticalDrag = { _, dragAmount ->
              dragTotalY += dragAmount
            }
          )
        }
        .pointerInput(currentStory.id) {
          detectTapGestures(
            onPress = {
              val pressStart = SystemClock.elapsedRealtime()
              isPaused = true
              tryAwaitRelease()
              isPaused = false
              // Ignore accidental release from opening tap
              if (SystemClock.elapsedRealtime() - viewerMountedAtMs < 260L) {
                return@detectTapGestures
              }
              // Only treat short taps (< 240ms) in onTap; long press just resumes smoothly!
              val heldMs = SystemClock.elapsedRealtime() - pressStart
              if (heldMs >= 240L) {
                return@detectTapGestures
              }
            },
            onTap = { offset ->
              if (SystemClock.elapsedRealtime() - viewerMountedAtMs < 260L) {
                return@detectTapGestures
              }
              val screenWidth = size.width
              if (offset.x < screenWidth * 0.34f) {
                val movedPrev = viewModel.prevStory()
                if (!movedPrev) {
                  scope.launch { progress.snapTo(0f) }
                }
              } else {
                val hasNext = viewModel.nextStory()
                if (!hasNext) {
                  viewModel.closeStoryViewer()
                }
              }
            }
          )
        },
      contentAlignment = Alignment.Center
    ) {
      StoryCanvas(
        story = currentStory,
        retryKey = mediaRetryNonce,
        isPaused = effectivelyPaused,
        isMuted = isMuted,
        isMediaReady = isMediaReady,
        mediaLoadError = mediaLoadError,
        onMediaReady = {
          mediaLoadError = null
          isMediaReady = true
        },
        onMediaError = { errMsg ->
          isMediaReady = false
          mediaLoadError = errMsg
        },
        onRetryMedia = {
          mediaRetryNonce += 1
        },
        onVideoDurationDetected = { dur -> videoDurationMs = dur },
        onVideoCompleted = {
          val hasNext = viewModel.nextStory()
          if (!hasNext) {
            viewModel.closeStoryViewer()
          }
        }
      )
    }

    // 2. Reaction / Status Toast
    AnimatedVisibility(
      visible = reactionToast != null,
      enter = fadeIn() + scaleIn(),
      exit = fadeOut() + scaleOut(),
      modifier = Modifier.align(Alignment.Center)
    ) {
      Surface(
        color = Color.Black.copy(alpha = 0.78f),
        shape = RoundedCornerShape(24.dp)
      ) {
        Text(
          text = reactionToast ?: "",
          color = Color.White,
          fontSize = if ((reactionToast?.length ?: 0) <= 4) 36.sp else 14.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
        )
      }
    }

    // 3. Top Overlay: Segmented Bars & Author Header
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        stories.forEachIndexed { index, _ ->
          val segmentProgress = when {
            index < safeIndex -> 1f
            index == safeIndex -> progress.value
            else -> 0f
          }
          Box(
            modifier = Modifier
              .weight(1f)
              .height(2.5.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(Color.White.copy(alpha = 0.35f))
          ) {
            Box(
              modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(segmentProgress)
                .background(Color.White)
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .border(
              width = 1.dp,
              color = if (currentStory.audience == StoryAudience.VYBE_MATCHES || currentStory.audience == StoryAudience.CLOSE_FRIENDS) Color(0xFF10B981) else Color.White.copy(alpha = 0.6f),
              shape = CircleShape
            )
            .clickable { viewModel.openUserProfile(currentStory.author) },
          contentAlignment = Alignment.Center
        ) {
          if (!currentStory.author.avatarUrl.isNullOrBlank()) {
            AsyncImage(
              model = currentStory.author.avatarUrl,
              contentDescription = currentStory.author.displayName,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(ObsidianElevated),
              contentAlignment = Alignment.Center
            ) {
              Text(
                currentStory.author.displayName.take(1).uppercase(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 13.sp
              )
            }
          }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(
          modifier = Modifier
            .weight(1f)
            .clickable { viewModel.openUserProfile(currentStory.author) }
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = currentStory.author.displayName,
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false)
            )
            if (currentStory.author.isVerified) {
              Spacer(modifier = Modifier.width(4.dp))
              VerificationBadge(user = currentStory.author)
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = "@${currentStory.author.username}",
              color = Color.White.copy(alpha = 0.78f),
              fontWeight = FontWeight.Normal,
              fontSize = 11.sp,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = "•",
              color = Color.White.copy(alpha = 0.5f),
              fontSize = 10.sp
            )
            Spacer(modifier = Modifier.width(5.dp))
            if (currentStory.audience == StoryAudience.VYBE_MATCHES || currentStory.audience == StoryAudience.CLOSE_FRIENDS) {
              Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(11.dp))
              Spacer(modifier = Modifier.width(3.dp))
              Text("VYBE Matches • ", color = Color(0xFF10B981), fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1, softWrap = false)
            }
            Text(
              text = "${currentStory.expiresHoursRemaining.coerceAtLeast(1)}h left",
              color = Color.White.copy(alpha = 0.62f),
              fontSize = 10.sp,
              maxLines = 1,
              softWrap = false,
              modifier = Modifier.testTag("story_expiration_label")
            )
          }
        }

        if (currentStory.mediaType == StoryMediaType.VIDEO || currentStory.mediaType == StoryMediaType.MUSIC) {
          IconButton(
            onClick = { isMuted = !isMuted },
            modifier = Modifier.size(48.dp).testTag("story_mute_toggle")
          ) {
            Icon(
              imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
              contentDescription = if (isMuted) "Unmute story" else "Mute story",
              tint = Color.White,
              modifier = Modifier.size(20.dp)
            )
          }
        }

        Box {
          IconButton(
            onClick = { showMenuDropdown = true },
            modifier = Modifier.size(48.dp)
          ) {
            Icon(Icons.Default.MoreVert, contentDescription = "Story options", tint = Color.White)
          }

          DropdownMenu(
            expanded = showMenuDropdown,
            onDismissRequest = { showMenuDropdown = false },
            containerColor = ObsidianCard,
            border = BorderStroke(1.dp, ObsidianBorder)
          ) {
            if (isMe) {
              DropdownMenuItem(
                text = { Text("Delete Story", color = VybeDanger) },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = VybeDanger) },
                onClick = {
                  showMenuDropdown = false
                  viewModel.deleteStory(currentStory.id)
                }
              )
            } else {
              DropdownMenuItem(
                text = { Text("Report Inappropriate Content", color = SocialDarkTextPrimary) },
                leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = SocialDarkTextSecondary) },
                onClick = {
                  showMenuDropdown = false
                  scope.launch {
                    viewModel.submitReport("STORY", currentStory.id, "Inappropriate Story")
                    reactionToast = "Report submitted"
                  }
                }
              )
              DropdownMenuItem(
                text = { Text("Report Copyright Infringement", color = SocialDarkTextPrimary) },
                leadingIcon = { Icon(Icons.Default.Gavel, contentDescription = null, tint = SocialDarkTextSecondary) },
                onClick = {
                  showMenuDropdown = false
                  scope.launch {
                    viewModel.submitReport("STORY", currentStory.id, "Copyright Infringement")
                    reactionToast = "Copyright report submitted"
                  }
                }
              )
            }
          }
        }

        IconButton(
          onClick = { viewModel.closeStoryViewer() },
          modifier = Modifier.size(48.dp).testTag("story_viewer_close_button")
        ) {
          Icon(Icons.Default.Close, contentDescription = "Close Story", tint = Color.White)
        }
      }
    }

    // 4. Bottom Overlay: Reply & Like Controls (Hidden on own story to prevent self-DM noise)
    if (!isMe) {
      Column(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 12.dp, vertical = 10.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          OutlinedTextField(
            value = replyMessage,
            onValueChange = {
              replyMessage = it
              if (it.isNotEmpty()) isPaused = true
            },
            placeholder = {
              Text(
                "Reply to @${currentStory.author.username}...",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            },
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = Color.White.copy(alpha = 0.85f),
              unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
              focusedContainerColor = Color.Black.copy(alpha = 0.55f),
              unfocusedContainerColor = Color.Black.copy(alpha = 0.45f)
            ),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 52.dp)
              .testTag("story_reply_input"),
            singleLine = true,
            trailingIcon = {
              if (replyMessage.isNotBlank()) {
                IconButton(
                  onClick = {
                    val msgText = replyMessage.trim()
                    val eligibility = viewModel.checkMessagingEligibility(currentStory.author)
                    if (eligibility is MessagingEligibility.Denied) {
                      reactionToast = eligibility.reason
                    } else {
                      val conv = viewModel.getOrCreateConversation(currentStory.author)
                      viewModel.sendDirectMessage(conv.id, "Replied to story: $msgText")
                      reactionToast = "Reply sent"
                      replyMessage = ""
                    }
                    isPaused = false
                  }
                ) {
                  Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send reply", tint = Color.White)
                }
              }
            }
          )

          Box(
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.5f))
              .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape),
            contentAlignment = Alignment.Center
          ) {
            FingerHeartReaction(
              isLiked = currentStory.isLikedByMe || currentStory.myReaction != null,
              userReaction = currentStory.myReaction,
              iconSize = 23.dp,
              forceDarkSurface = true,
              compactPadding = true,
              testTag = "story_like_button",
              onReact = { rx ->
                val wasSame = currentStory.myReaction == rx || (currentStory.myReaction == null && currentStory.isLikedByMe && rx == VybeReaction.VYBE)
                viewModel.reactToStory(currentStory.id, rx)
                reactionToast = if (!wasSame) "${rx.label} sent!" else null
              },
              onClick = {
                val wasLiked = currentStory.isLikedByMe || currentStory.myReaction != null
                viewModel.toggleStoryLike(currentStory.id)
                reactionToast = if (!wasLiked) "VYBE Pulse sent!" else null
              }
            )
          }
        }
      }
    } else {
      // Creator controls on own story: Viewers ("Who saw"), Reactions count, and Comment Center
      Column(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 14.dp, vertical = 12.dp)
      ) {
        val genuineViewers = remember(currentStory.id, currentStory.viewers) {
          currentStory.viewers.filterNot { it.id.equals(currentStory.author.id, ignoreCase = true) }
        }
        val totalViewersCount = maxOf(currentStory.viewsCount, genuineViewers.size)

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          // "Who Saw" button
          Button(
            onClick = { showViewersSheet = true },
            colors = ButtonDefaults.buttonColors(
              containerColor = ObsidianCard.copy(alpha = 0.85f),
              contentColor = Color.White
            ),
            shape = RoundedCornerShape(VybeTokens.Radius.pill),
            border = BorderStroke(1.dp, ObsidianBorder),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("story_viewers_button")
          ) {
            Icon(
              imageVector = Icons.Default.Visibility,
              contentDescription = "Who saw",
              tint = Color.White,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "$totalViewersCount saw",
              fontSize = 12.sp,
              fontFamily = PlusJakartaSansFontFamily,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1
            )
          }

          // Reactions count pill
          Surface(
            color = ObsidianCard.copy(alpha = 0.85f),
            shape = RoundedCornerShape(VybeTokens.Radius.pill),
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier.height(48.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 12.dp)
            ) {
              VybeLikeIcon(
                isLiked = currentStory.reactionsCount > 0 || currentStory.isLikedByMe,
                size = 18.dp,
                inactiveTint = Color.White
              )
              Spacer(modifier = Modifier.width(6.dp))
              val rxCount = currentStory.reactionsCount
              Text(
                text = if (rxCount == 1) "1 reaction" else "$rxCount reactions",
                color = Color.White,
                fontSize = 12.sp,
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.SemiBold
              )
            }
          }

          // Comment Center button
          Button(
            onClick = { showCommentsSheet = true },
            colors = ButtonDefaults.buttonColors(
              containerColor = ObsidianCard.copy(alpha = 0.85f),
              contentColor = Color.White
            ),
            shape = RoundedCornerShape(VybeTokens.Radius.pill),
            border = BorderStroke(1.dp, ObsidianBorder),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("story_comments_button")
          ) {
            Icon(
              imageVector = Icons.Default.ChatBubbleOutline,
              contentDescription = "Comment Center",
              tint = Color.White,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Comments",
              fontSize = 12.sp,
              fontFamily = PlusJakartaSansFontFamily,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1
            )
          }
        }
      }
    }

    // Viewers Bottom Sheet ("Who saw")
    if (showViewersSheet) {
      val viewersSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
      val genuineViewers = remember(currentStory.id, currentStory.viewers) {
        currentStory.viewers.filterNot { it.id.equals(currentStory.author.id, ignoreCase = true) }
      }
      val viewerCount = maxOf(currentStory.viewsCount, genuineViewers.size)
      val rxCount = currentStory.reactionsCount
      ModalBottomSheet(
        onDismissRequest = { showViewersSheet = false },
        sheetState = viewersSheetState,
        dragHandle = { BottomSheetDefaults.DragHandle(color = ObsidianBorder) },
        containerColor = ObsidianCard,
        contentColor = SocialDarkTextPrimary
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column {
              Text(
                text = "Story Activity & Viewers",
                fontFamily = PlusJakartaSansFontFamily,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = SocialDarkTextPrimary
              )
              Text(
                text = "Seen by $viewerCount ${if (viewerCount == 1) "person" else "people"} • $rxCount ${if (rxCount == 1) "reaction" else "reactions"}",
                fontSize = 12.sp,
                color = SocialDarkTextSecondary
              )
            }
            IconButton(onClick = { showViewersSheet = false }) {
              Icon(Icons.Default.Close, contentDescription = "Close", tint = SocialDarkTextPrimary)
            }
          }

          HorizontalDivider(color = ObsidianBorder)

          if (genuineViewers.isEmpty()) {
            VybeEmptyState(
              icon = Icons.Default.Visibility,
              title = if (viewerCount > 0) "$viewerCount view${if (viewerCount == 1) "" else "s"}" else "No viewers yet",
              subtitle = if (viewerCount > 0) {
                "Viewer details are syncing."
              } else {
                "People who view your story within 24h will appear here."
              },
              modifier = Modifier.padding(vertical = 28.dp)
            )
          } else {
            LazyColumn(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .padding(vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              items(genuineViewers, key = { it.id }) { viewer ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  VybeAvatar(user = viewer, size = 42.dp)
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        text = viewer.displayName.ifBlank { viewer.username },
                        fontWeight = FontWeight.Bold,
                        fontFamily = PlusJakartaSansFontFamily,
                        color = SocialDarkTextPrimary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      if (viewer.isVerified) {
                        Spacer(modifier = Modifier.width(4.dp))
                        VerificationBadge(user = viewer)
                      }
                    }
                    Text(
                      text = "@${viewer.username} • Viewed story",
                      fontSize = 11.sp,
                      color = SocialDarkTextSecondary
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    // Story Comment Center Sheet
    if (showCommentsSheet) {
      val commentsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
      var newStoryComment by remember { mutableStateOf("") }
      val storyCommentsList = currentStory.comments

      ModalBottomSheet(
        onDismissRequest = { showCommentsSheet = false },
        sheetState = commentsSheetState,
        dragHandle = { BottomSheetDefaults.DragHandle(color = ObsidianBorder) },
        containerColor = ObsidianCard,
        contentColor = SocialDarkTextPrimary
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .imePadding()
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column {
              Text(
                text = "Story Comment Center",
                fontFamily = PlusJakartaSansFontFamily,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = SocialDarkTextPrimary
              )
              Text(
                text = "Replies and notes on your story",
                fontSize = 12.sp,
                color = SocialDarkTextSecondary
              )
            }
            IconButton(onClick = { showCommentsSheet = false }) {
              Icon(Icons.Default.Close, contentDescription = "Close", tint = SocialDarkTextPrimary)
            }
          }

          HorizontalDivider(color = ObsidianBorder)

          if (storyCommentsList.isEmpty()) {
            VybeEmptyState(
              icon = Icons.Default.ChatBubbleOutline,
              title = "No comments yet",
              subtitle = "Genuine replies and notes on this story will appear here.",
              modifier = Modifier.padding(vertical = 24.dp)
            )
          } else {
            LazyColumn(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp)
                .padding(vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              items(storyCommentsList) { commentText ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                  verticalAlignment = Alignment.Top
                ) {
                  VybeAvatar(user = currentUser ?: currentStory.author, size = 36.dp)
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = currentUser?.displayName?.ifBlank { currentUser?.username } ?: "Note",
                      fontWeight = FontWeight.SemiBold,
                      fontFamily = PlusJakartaSansFontFamily,
                      color = Color.White,
                      fontSize = 12.sp
                    )
                    Text(
                      text = commentText,
                      color = SocialDarkTextPrimary,
                      fontSize = 13.sp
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedTextField(
              value = newStoryComment,
              onValueChange = { newStoryComment = it },
              placeholder = { Text("Add comment or note...", color = SocialDarkTextMuted, fontSize = 13.sp) },
              colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = SocialDarkTextPrimary,
                unfocusedTextColor = SocialDarkTextPrimary,
                focusedBorderColor = Color.White,
                unfocusedBorderColor = ObsidianBorder,
                focusedContainerColor = ObsidianElevated,
                unfocusedContainerColor = ObsidianElevated
              ),
              shape = RoundedCornerShape(VybeTokens.Radius.pill),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              singleLine = true
            )
            IconButton(
              onClick = {
                if (newStoryComment.isNotBlank()) {
                  viewModel.addStoryComment(currentStory.id, newStoryComment.trim())
                  newStoryComment = ""
                }
              },
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.White)
            ) {
              Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.Black, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StoryCanvas(
  story: Story,
  retryKey: Int,
  isPaused: Boolean,
  isMuted: Boolean,
  isMediaReady: Boolean,
  mediaLoadError: String?,
  onMediaReady: () -> Unit,
  onMediaError: (String) -> Unit,
  onRetryMedia: () -> Unit,
  onVideoDurationDetected: (Int) -> Unit,
  onVideoCompleted: () -> Unit
) {
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    when (story.mediaType) {
      StoryMediaType.PHOTO -> {
        if (story.mediaUrl.isNotBlank()) {
          key(story.id, retryKey) {
            AsyncImage(
              model = story.mediaUrl,
              contentDescription = "Story photo",
              contentScale = ContentScale.Fit,
              onSuccess = { onMediaReady() },
              onError = { onMediaError("Unable to load story image. Check your connection.") },
              modifier = Modifier.fillMaxSize()
            )
          }
        } else {
          LaunchedEffect(story.id) { onMediaReady() }
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(Brush.verticalGradient(listOf(ObsidianElevated, ObsidianCanvas)))
          )
        }
      }

      StoryMediaType.TEXT -> {
        LaunchedEffect(story.id) { onMediaReady() }
        val gradient = StoryGradients.firstOrNull { it.first == story.textBackgroundColor }?.second
          ?: StoryGradients.first().second

        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(gradient))
            .padding(32.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = story.caption,
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = 32.sp
          )
        }
      }

      StoryMediaType.MUSIC -> {
        LaunchedEffect(story.id) { onMediaReady() }
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ObsidianElevated, ObsidianCanvas)))
        ) {
          if (story.mediaUrl.isNotBlank()) {
            AsyncImage(
              model = story.mediaUrl,
              contentDescription = null,
              contentScale = ContentScale.Fit,
              modifier = Modifier
                .fillMaxSize()
                .alpha(0.35f)
            )
          }

          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
          ) {
            Box(
              modifier = Modifier
                .size(104.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
              contentAlignment = Alignment.Center
            ) {
              Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(50.dp))
            }

            Spacer(modifier = Modifier.height(20.dp))

            Surface(
              color = ObsidianCard.copy(alpha = 0.8f),
              shape = RoundedCornerShape(VybeTokens.Radius.lg),
              border = BorderStroke(1.dp, ObsidianBorder)
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = story.musicTrackTitle ?: "Audio Track",
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                  fontFamily = PlusJakartaSansFontFamily,
                  fontSize = 14.sp
                )
              }
            }
          }
        }
      }

      StoryMediaType.VIDEO -> {
        key(story.id, retryKey) {
          VybeVideoPlayer(
            videoUrl = story.mediaUrl,
            autoPlay = true,
            isLooping = false,
            initialMuted = isMuted,
            isPausedExternal = isPaused,
            fitMode = VideoFitMode.FIT_CONTAIN,
            showControls = false,
            onReadyChanged = { ready ->
              if (ready) onMediaReady()
            },
            onErrorChanged = { err ->
              if (err != null) onMediaError(err)
            },
            onDurationDetected = onVideoDurationDetected,
            onVideoCompleted = onVideoCompleted,
            modifier = Modifier.fillMaxSize()
          )
        }
      }
    }

    if (!isMediaReady && mediaLoadError == null) {
      com.example.ui.components.VybeOrbitalLoader(
        size = com.example.ui.components.VybeLoaderSize.MEDIUM,
        showLogo = true,
        showWordmark = false,
        darkSurfaceContext = true,
        testTag = "story_loading_spinner"
      )
    }

    if (mediaLoadError != null) {
      Surface(
        color = ObsidianCard.copy(alpha = 0.94f),
        shape = RoundedCornerShape(VybeTokens.Radius.lg),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier
          .padding(24.dp)
          .testTag("story_error_retry_card")
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Icon(Icons.Default.CloudOff, contentDescription = "Story load error", tint = VybeDanger, modifier = Modifier.size(28.dp))
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = mediaLoadError,
            color = SocialDarkTextPrimary,
            fontSize = 13.sp,
            fontFamily = PlusJakartaSansFontFamily,
            textAlign = TextAlign.Center
          )
          Spacer(modifier = Modifier.height(12.dp))
          Button(
            onClick = onRetryMedia,
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            shape = RoundedCornerShape(VybeTokens.Radius.pill),
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Icon(Icons.Default.Refresh, contentDescription = "Retry story", tint = Color.Black, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Retry Story", color = Color.Black, fontWeight = FontWeight.Bold, fontFamily = PlusJakartaSansFontFamily, fontSize = 12.sp)
          }
        }
      }
    }

    // Story Caption & Location overlay pill
    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(bottom = 84.dp)
        .padding(horizontal = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      if (!story.location.isNullOrBlank()) {
        Surface(
          color = ObsidianCard.copy(alpha = 0.8f),
          border = BorderStroke(1.dp, ObsidianBorder),
          shape = RoundedCornerShape(VybeTokens.Radius.md),
          modifier = Modifier.padding(bottom = 8.dp)
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = story.location ?: "",
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontFamily = PlusJakartaSansFontFamily,
              fontSize = 11.sp
            )
          }
        }
      }

      if (story.caption.isNotBlank() && story.mediaType != StoryMediaType.TEXT) {
        Surface(
          color = Color.Black.copy(alpha = 0.68f),
          shape = RoundedCornerShape(14.dp)
        ) {
          Text(
            text = story.caption,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
          )
        }
      }
    }
  }
}
