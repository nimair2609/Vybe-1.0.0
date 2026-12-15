import React, { useState, useEffect, useRef } from 'react';
import {
  MessageCircle, Bookmark, MapPin,
  Music, Volume2, VolumeX, Send, Link2, Share2, X, Lock,
  Eye, BarChart2, Loader2, MoreVertical, Flag, Play, EyeOff, Trash2, Clock
} from 'lucide-react';
import { Post } from '../types';
import { OfficialBadge } from './Badges';
import {
  FingerHeartReaction,
  FingerHeartDoubleTapOverlay
} from './FingerHeartReaction';
import { VybeConfirmDialog } from './VybeDesignSystem';
import { useVybe } from '../context/VybeContext';
import { formatRelativeTimestamp } from '../utils/timestamp';
import { resolveMediaUrl, fetchPostAnalytics, isVerifiedAdminSession } from '../services/supabaseService';
import { OptimizedImage, VybeAvatar } from './OptimizedImage';

interface PostCardProps {
  post: Post;
}

export const PostCard: React.FC<PostCardProps> = ({ post }) => {
  const {
    currentUser,
    followingIds,
    requestedFollowIds,
    openUserProfile,
    openReels,
    toggleFollowUser,
    toggleLikePost,
    ensurePostLoved,
    reactToPost,
    toggleCommentLike,
    reactToComment,
    toggleSavePost,
    addCommentToPost,
    loadCommentsForPost,
    sharePostToConversation,
    incrementPostShareCount,
    hidePost,
    muteCreator,
    deletePost,
    openReportModal,
    conversations,
    isPlayingAudio,
    currentAudioTrack,
    togglePlayAudio
  } = useVybe();

  const [showComments, setShowComments] = useState(false);
  const [showShareSheet, setShowShareSheet] = useState(false);
  const [showMenu, setShowMenu] = useState(false);
  const [confirmAction, setConfirmAction] = useState<'HIDE' | 'MUTE' | 'DELETE' | 'CANCEL_REQUEST' | null>(null);
  const [confirmLoading, setConfirmLoading] = useState(false);
  const [shareNote, setShareNote] = useState('');
  const [sentConvIds, setSentConvIds] = useState<Record<string, boolean>>({});
  const [commentInput, setCommentInput] = useState('');
  const [copyFeedback, setCopyFeedback] = useState(false);
  const [nowTick, setNowTick] = useState(() => Date.now());
  const [showInsights, setShowInsights] = useState(false);
  const [insightsData, setInsightsData] = useState<{
    viewsCount: number;
    likesCount: number;
    commentsCount: number;
    savesCount: number;
  } | null>(null);
  const [insightsLoading, setInsightsLoading] = useState(false);
  const videoRef = useRef<HTMLVideoElement>(null);

  const isSelf = Boolean(currentUser && currentUser.id.toLowerCase() === post.author.id.toLowerCase());
  const isFollowingAuthor = followingIds.includes(post.author.id);
  const isFollowRequested = requestedFollowIds.includes(post.author.id);

  const canViewInsights = Boolean(isSelf || isVerifiedAdminSession(currentUser));

  const handleToggleInsights = async () => {
    if (!canViewInsights) return;
    const nextOpen = !showInsights;
    setShowInsights(nextOpen);
    if (nextOpen && !insightsData && !insightsLoading) {
      setInsightsLoading(true);
      const data = await fetchPostAnalytics(post.id);
      if (data) {
        setInsightsData({
          viewsCount: data.viewsCount,
          likesCount: data.likesCount,
          commentsCount: data.commentsCount,
          savesCount: data.savesCount
        });
      }
      setInsightsLoading(false);
    }
  };

  useEffect(() => {
    const timer = setInterval(() => setNowTick(Date.now()), 30_000);
    return () => clearInterval(timer);
  }, []);

  // Auto-pause video when scrolled out of viewport or when tab is hidden
  useEffect(() => {
    const el = videoRef.current;
    if (!el) return;

    const handleVisibility = () => {
      if (document.hidden && el && !el.paused) {
        el.pause();
      }
    };
    document.addEventListener('visibilitychange', handleVisibility);

    if (typeof IntersectionObserver === 'undefined') {
      return () => document.removeEventListener('visibilitychange', handleVisibility);
    }

    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (!entry.isIntersecting && el && !el.paused) {
            el.pause();
          }
        });
      },
      { threshold: 0.25 }
    );

    observer.observe(el);
    return () => {
      observer.disconnect();
      document.removeEventListener('visibilitychange', handleVisibility);
    };
  }, [post.mediaUrls]);

  const canonicalPostUrl = `${window.location.origin}/post/${encodeURIComponent(post.id)}`;
  const isRestrictedPrivate = Boolean(post.author.isPrivate && post.author.id !== currentUser?.id);
  const displayTimestamp = formatRelativeTimestamp(post.createdAtIso, post.timestamp, nowTick);
  const isVideoMedia =
    post.mediaType === 'VIDEO' ||
    post.mediaType === 'REEL' ||
    post.isVybesReel ||
    /\.(mp4|webm|mov|m4v)(\?|$)/i.test(post.mediaUrls?.[0] || '');

  const handleCopyLink = async () => {
    if (isRestrictedPrivate) return;
    await navigator.clipboard?.writeText(canonicalPostUrl);
    incrementPostShareCount(post.id);
    setCopyFeedback(true);
    setTimeout(() => setCopyFeedback(false), 2200);
  };

  const handleExternalWebShare = async () => {
    if (isRestrictedPrivate) return;
    if (navigator.share) {
      try {
        await navigator.share({
          title: `Post by @${post.author.username} on VYBE`,
          text: post.caption || `Check out @${post.author.username}'s post on VYBE`,
          url: canonicalPostUrl
        });
        incrementPostShareCount(post.id);
        setShowShareSheet(false);
        return;
      } catch {
        // cancelled
      }
    }
    await handleCopyLink();
  };

  const handleAddComment = (e: React.FormEvent) => {
    e.preventDefault();
    if (commentInput.trim()) {
      addCommentToPost(post.id, commentInput);
      setCommentInput('');
    }
  };

  const isCurrentTrackPlaying =
    isPlayingAudio && currentAudioTrack === (post.musicAttachment?.title || post.audioTrackTitle);

  return (
    <article className="bg-transparent border-b border-[var(--vybe-border)] py-4 transition-colors">
      {/* Open Cardless Post Header */}
      <div className="flex items-center justify-between px-4 pb-3">
        <div className="flex items-center gap-3 min-w-0">
          <div
            onClick={() => openUserProfile(post.author)}
            className="relative shrink-0 cursor-pointer"
          >
            <VybeAvatar
              src={post.author.avatarUrl}
              name={post.author.displayName || post.author.username}
              size={38}
              className="w-9 h-9"
            />
            {post.author.isOnline && (
              <span className="absolute bottom-0 right-0 w-2.5 h-2.5 bg-[#22C55E] border-2 border-[var(--vybe-bg)] rounded-full" />
            )}
          </div>
          <div className="min-w-0">
            <div className="flex items-center gap-1.5">
              <span
                onClick={() => openUserProfile(post.author)}
                className="font-semibold text-[var(--vybe-text)] text-sm hover:underline cursor-pointer truncate"
              >
                {post.author.displayName || post.author.username}
              </span>
              {post.author.badges?.slice(0, 1).map(b => (
                <OfficialBadge key={b} badge={b} size="sm" />
              ))}
            </div>
            <div className="flex items-center gap-1.5 text-[11px] text-[var(--vybe-text-secondary)]">
              <span>{displayTimestamp}</span>
              {post.locationName && (
                <>
                  <span>·</span>
                  <span className="inline-flex items-center gap-0.5 truncate max-w-[140px]">
                    <MapPin className="w-3 h-3 shrink-0" />
                    <span className="truncate">{post.locationName}</span>
                  </span>
                </>
              )}
            </div>
          </div>
        </div>

        <div className="flex items-center gap-1.5 relative shrink-0">
          {!isSelf && !isFollowingAuthor && (
            <button
              type="button"
              onClick={() => {
                if (isFollowRequested) {
                  setConfirmAction('CANCEL_REQUEST');
                } else {
                  toggleFollowUser(post.author.id);
                }
              }}
              className="px-3 py-1 rounded-full border border-[var(--vybe-border)] hover:border-[var(--vybe-text)] text-[11px] font-semibold text-[var(--vybe-text)] transition-colors inline-flex items-center gap-1"
            >
              {isFollowRequested && <Clock className="w-3 h-3" />}
              <span>{isFollowRequested ? 'Requested' : 'Follow'}</span>
            </button>
          )}
          <button
            type="button"
            onClick={() => setShowMenu((v) => !v)}
            aria-label="More post options"
            className="w-8 h-8 rounded-full inline-flex items-center justify-center text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] hover:bg-[var(--vybe-elevated)] transition-colors"
          >
            <MoreVertical className="w-4 h-4" />
          </button>

          {showMenu && (
            <div className="absolute right-0 top-9 z-30 w-48 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] shadow-2xl p-1.5 text-xs">
              <button
                type="button"
                onClick={() => {
                  setShowMenu(false);
                  toggleSavePost(post.id);
                }}
                className="w-full flex items-center gap-2 px-3 py-2 rounded-xl hover:bg-[var(--vybe-surface)] text-[var(--vybe-text)] text-left"
              >
                <Bookmark className="w-3.5 h-3.5" />
                <span>{post.isSaved ? 'Remove Save' : 'Save Post'}</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  setShowMenu(false);
                  handleCopyLink();
                }}
                className="w-full flex items-center gap-2 px-3 py-2 rounded-xl hover:bg-[var(--vybe-surface)] text-[var(--vybe-text)] text-left"
              >
                <Link2 className="w-3.5 h-3.5" />
                <span>Copy Link</span>
              </button>
              {!isSelf && (
                <>
                  <button
                    type="button"
                    data-testid="post_menu_hide"
                    onClick={() => {
                      setShowMenu(false);
                      setConfirmAction('HIDE');
                    }}
                    className="w-full flex items-center gap-2 px-3 py-2 rounded-xl hover:bg-[var(--vybe-surface)] text-[var(--vybe-text)] text-left"
                  >
                    <EyeOff className="w-3.5 h-3.5" />
                    <span>Hide Post</span>
                  </button>
                  <button
                    type="button"
                    data-testid="post_menu_mute"
                    onClick={() => {
                      setShowMenu(false);
                      setConfirmAction('MUTE');
                    }}
                    className="w-full flex items-center gap-2 px-3 py-2 rounded-xl hover:bg-[var(--vybe-surface)] text-[var(--vybe-text)] text-left"
                  >
                    <VolumeX className="w-3.5 h-3.5" />
                    <span>Mute @{post.author.username}</span>
                  </button>
                  <button
                    type="button"
                    data-testid="post_menu_report"
                    onClick={() => {
                      setShowMenu(false);
                      openReportModal('POST', post.id, `@${post.author.username}'s post`);
                    }}
                    className="w-full flex items-center gap-2 px-3 py-2 rounded-xl hover:bg-[var(--vybe-surface)] text-red-400 text-left"
                  >
                    <Flag className="w-3.5 h-3.5" />
                    <span>Report</span>
                  </button>
                </>
              )}
              {isSelf && (
                <button
                  type="button"
                  data-testid="post_menu_delete"
                  onClick={() => {
                    setShowMenu(false);
                    setConfirmAction('DELETE');
                  }}
                  className="w-full flex items-center gap-2 px-3 py-2 rounded-xl hover:bg-[var(--vybe-surface)] text-red-400 text-left"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                  <span>Delete Post</span>
                </button>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Media Attachment First for Clean Reference Visual Flow (or Text Caption if Text-only) */}
      {post.mediaUrls?.length > 0 && (
        <div className="px-4 pb-2.5">
          <FingerHeartDoubleTapOverlay
            onDoubleTap={() => ensurePostLoved(post.id)}
            className="w-full max-h-[520px] bg-[var(--vybe-surface)] rounded-2xl overflow-hidden flex items-center justify-center relative"
          >
            {isVideoMedia ? (
              <div className="relative w-full h-full">
                <video
                  ref={videoRef}
                  src={resolveMediaUrl(post.mediaUrls[0])}
                  controls
                  playsInline
                  preload="none"
                  className="w-full h-full object-cover max-h-[520px]"
                />
                <button
                  type="button"
                  onClick={() => openReels(post.id)}
                  className="absolute top-3 right-3 px-2.5 py-1 rounded-full bg-black/65 border border-white/15 backdrop-blur-md text-white keep-white text-[11px] font-semibold inline-flex items-center gap-1 hover:bg-black/85 transition-colors"
                >
                  <Play className="w-3 h-3 fill-white" />
                  <span>Reels</span>
                </button>
              </div>
            ) : (
              <OptimizedImage
                src={resolveMediaUrl(post.mediaUrls[0])}
                alt="Post content"
                aspectRatio="4 / 5"
                className="w-full h-full object-cover max-h-[520px]"
              />
            )}
          </FingerHeartDoubleTapOverlay>
        </div>
      )}

      {/* Music Track Banner if attached */}
      {(post.musicAttachment || post.audioTrackTitle) && (
        <div className="mx-4 mt-1 mb-2 px-3 py-2 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] flex items-center justify-between">
          <div className="flex items-center gap-2.5 overflow-hidden">
            <Music className={`w-4 h-4 text-[var(--vybe-text-secondary)] shrink-0 ${isCurrentTrackPlaying ? 'animate-pulse' : ''}`} />
            <div className="truncate">
              <p className="text-xs font-medium text-[var(--vybe-text)] truncate">
                {post.musicAttachment ? post.musicAttachment.title : post.audioTrackTitle}
              </p>
              {post.musicAttachment?.artist && (
                <p className="text-[10px] text-[var(--vybe-text-secondary)] truncate">{post.musicAttachment.artist}</p>
              )}
            </div>
          </div>
          <button
            type="button"
            onClick={() =>
              togglePlayAudio(
                post.musicAttachment?.title || post.audioTrackTitle || 'Music Track',
                post.musicAttachment?.previewUrl
              )
            }
            aria-label={isCurrentTrackPlaying ? 'Mute track' : 'Play track'}
            className="p-1.5 rounded-full bg-[var(--vybe-elevated)] text-[var(--vybe-text)] shrink-0"
          >
            {isCurrentTrackPlaying ? <Volume2 className="w-4 h-4" /> : <VolumeX className="w-4 h-4 text-[var(--vybe-text-muted)]" />}
          </button>
        </div>
      )}

      {/* Engagement Actions Bar directly beneath media matching reference */}
      <div className="px-4 py-1.5">
        <div className="flex items-center justify-between min-h-[36px]">
          <div className="flex items-center gap-5 relative">
            {/* Reaction (Tap = VYBE, Long-press / hover = VYBE, Love, Fire, Haha, Wow, 100) */}
            <FingerHeartReaction
              isLiked={post.isLiked || Boolean(post.userReaction)}
              userReaction={post.userReaction}
              count={post.likesCount}
              onToggle={() => toggleLikePost(post.id)}
              onReact={(rx) => reactToPost(post.id, rx)}
            />

            {/* Comment */}
            <button
              type="button"
              onClick={() => {
                const nextOpen = !showComments;
                setShowComments(nextOpen);
                if (nextOpen) loadCommentsForPost(post.id);
              }}
              className="inline-flex items-center justify-center gap-1.5 h-9 px-1 text-xs font-medium text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] transition-colors"
            >
              <MessageCircle className="w-[19px] h-[19px]" />
              {post.commentsCount > 0 && <span className="tabular-nums">{post.commentsCount}</span>}
            </button>

            {/* Quick Bookmark */}
            <button
              type="button"
              onClick={() => toggleSavePost(post.id)}
              aria-label="Save post"
              className={`inline-flex items-center justify-center h-9 px-1 transition-colors ${
                post.isSaved ? 'text-[var(--vybe-text)]' : 'text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)]'
              }`}
            >
              <Bookmark className={`w-[19px] h-[19px] ${post.isSaved ? 'fill-current' : ''}`} />
            </button>
          </div>

          <div className="flex items-center gap-3 relative">
            {canViewInsights && (
              <button
                type="button"
                onClick={handleToggleInsights}
                aria-label="View post insights"
                className="inline-flex items-center gap-1 h-8 px-2 rounded-full text-[11px] font-medium text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] hover:bg-[var(--vybe-elevated)] transition-colors"
              >
                <Eye className="w-3.5 h-3.5" />
                <span>{(insightsData?.viewsCount ?? post.viewsCount ?? 0).toLocaleString()}</span>
              </button>
            )}

            <button
              type="button"
              onClick={() => setShowShareSheet(!showShareSheet)}
              aria-label="Reply or share post"
              className="inline-flex items-center gap-1.5 h-8 px-2.5 rounded-full text-xs font-medium text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] hover:bg-[var(--vybe-elevated)] transition-colors"
            >
              <Send className="w-3.5 h-3.5" />
              <span>Reply</span>
            </button>

            {copyFeedback && (
              <span className="absolute -top-7 right-0 px-2.5 py-0.5 rounded-full bg-white text-black text-[10px] font-bold shadow">
                Copied!
              </span>
            )}
          </div>
        </div>

        {/* Clean Caption Below Media & Actions */}
        {(post.caption || (post.tags && post.tags.length > 0)) && (
          <div className="pt-1.5 space-y-1">
            {post.caption && (
              <p className="text-[13px] text-[var(--vybe-text)] leading-relaxed whitespace-pre-line">
                {post.caption}
              </p>
            )}
            {post.tags?.length > 0 && (
              <div className="flex flex-wrap gap-1.5">
                {post.tags.map(tag => (
                  <span key={tag} className="text-xs font-medium text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] cursor-pointer">
                    #{tag}
                  </span>
                ))}
              </div>
            )}
          </div>
        )}

        {/* Author/Admin-Only Post Insights Breakdown */}
        {canViewInsights && showInsights && (
          <div className="mt-3 p-3 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] space-y-2">
            <div className="flex items-center justify-between">
              <span className="text-[11px] font-semibold text-[var(--vybe-text)] flex items-center gap-1.5">
                <BarChart2 className="w-3.5 h-3.5" />
                <span>Post Insights</span>
              </span>
              {insightsLoading && <Loader2 className="w-3.5 h-3.5 animate-spin" />}
            </div>
            <div className="grid grid-cols-4 gap-2 text-center">
              {[
                { label: 'Views', value: insightsData?.viewsCount ?? post.viewsCount ?? 0 },
                { label: 'Reactions', value: insightsData?.likesCount ?? post.likesCount ?? 0 },
                { label: 'Comments', value: insightsData?.commentsCount ?? post.commentsCount ?? 0 },
                { label: 'Saves', value: insightsData?.savesCount ?? 0 }
              ].map((stat) => (
                <div key={stat.label} className="p-2 rounded-lg bg-[var(--vybe-elevated)] border border-[var(--vybe-border)]">
                  <span className="block text-xs font-bold text-[var(--vybe-text)]">{stat.value.toLocaleString()}</span>
                  <span className="text-[10px] text-[var(--vybe-text-secondary)]">{stat.label}</span>
                </div>
              ))}
            </div>
          </div>
        )}
      </div>

      {/* Expandable Share Panel */}
      {showShareSheet && (
        <div className="mx-4 mt-2 p-3.5 rounded-2xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] space-y-3">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold text-[var(--vybe-text)]">Share Post</span>
            <button
              type="button"
              onClick={() => setShowShareSheet(false)}
              className="text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] p-1"
            >
              <X className="w-4 h-4" />
            </button>
          </div>

          {isRestrictedPrivate && (
            <div className="p-2.5 rounded-xl bg-amber-500/10 border border-amber-500/30 text-amber-500 text-xs flex items-center gap-2">
              <Lock className="w-4 h-4 shrink-0" />
              <span>Private account posts cannot be shared via external links.</span>
            </div>
          )}

          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              disabled={isRestrictedPrivate}
              onClick={handleCopyLink}
              className="flex items-center justify-center gap-1.5 py-2 px-3 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] disabled:opacity-40 text-xs font-semibold text-[var(--vybe-text)]"
            >
              <Link2 className="w-3.5 h-3.5" />
              <span>{copyFeedback ? 'Copied!' : 'Copy Link'}</span>
            </button>
            <button
              type="button"
              disabled={isRestrictedPrivate}
              onClick={handleExternalWebShare}
              className="flex items-center justify-center gap-1.5 py-2 px-3 rounded-xl bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] disabled:opacity-40 text-xs font-semibold"
            >
              <Share2 className="w-3.5 h-3.5" />
              <span>Share</span>
            </button>
          </div>

          <input
            type="text"
            value={shareNote}
            onChange={(e) => setShareNote(e.target.value)}
            placeholder="Write a note..."
            className="w-full px-3 py-2 bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] rounded-xl text-xs text-[var(--vybe-text)] placeholder-[var(--vybe-text-muted)] focus:outline-none"
          />

          <div className="space-y-1.5 max-h-40 overflow-y-auto no-scrollbar">
            {conversations.map(conv => {
              const sent = Boolean(sentConvIds[conv.id]);
              return (
                <div
                  key={conv.id}
                  className="flex items-center justify-between p-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)]"
                >
                  <div className="flex items-center gap-2.5 overflow-hidden">
                    <VybeAvatar
                      src={conv.peerUser.avatarUrl}
                      name={conv.peerUser.displayName || conv.peerUser.username}
                      size={28}
                      className="w-7 h-7 shrink-0"
                    />
                    <div className="truncate">
                      <p className="text-xs font-semibold text-[var(--vybe-text)] truncate">{conv.peerUser.displayName}</p>
                      <p className="text-[10px] text-[var(--vybe-text-secondary)] truncate">@{conv.peerUser.username}</p>
                    </div>
                  </div>
                  <button
                    type="button"
                    disabled={sent || (isRestrictedPrivate && conv.peerUser.id !== post.author.id)}
                    onClick={() => {
                      sharePostToConversation(post, conv.id, shareNote);
                      setSentConvIds(prev => ({ ...prev, [conv.id]: true }));
                    }}
                    className={`px-3 py-1 rounded-full text-xs font-semibold ${
                      sent
                        ? 'bg-emerald-600 text-white keep-white'
                        : 'bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] disabled:opacity-40'
                    }`}
                  >
                    {sent ? 'Sent' : 'Send'}
                  </button>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* Expandable Comments Section */}
      {showComments && (
        <div className="mx-4 mt-2 p-3.5 rounded-2xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] space-y-3">
          <div className="space-y-2.5 max-h-60 overflow-y-auto no-scrollbar">
            {post.comments?.length === 0 ? (
              <p className="text-xs text-[var(--vybe-text-secondary)] py-2 text-center">
                No comments yet. Start the conversation.
              </p>
            ) : (
              post.comments?.map(c => (
                <div key={c.id} className="flex items-start gap-2.5 text-xs">
                  <div onClick={() => openUserProfile(c.author)} className="shrink-0 mt-0.5 cursor-pointer">
                    <VybeAvatar
                      src={c.author.avatarUrl}
                      name={c.author.displayName || c.author.username}
                      size={28}
                      className="w-7 h-7"
                    />
                  </div>
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center justify-between gap-2">
                      <span
                        onClick={() => openUserProfile(c.author)}
                        className="font-semibold text-[var(--vybe-text)] cursor-pointer hover:underline"
                      >
                        {c.author.displayName}
                      </span>
                      <div className="flex items-center gap-1.5">
                        <span className="text-[10px] text-[var(--vybe-text-muted)]">
                          {formatRelativeTimestamp(c.createdAtIso, c.timestamp, nowTick)}
                        </span>
                        {(!currentUser || c.author.id !== currentUser.id) && (
                          <button
                            type="button"
                            onClick={() =>
                              openReportModal('COMMENT', c.id, `@${c.author.username}'s comment`)
                            }
                            aria-label="Report comment"
                            title="Report comment"
                            className="p-1 rounded-full text-[var(--vybe-text-muted)] hover:text-red-400 transition-colors"
                          >
                            <Flag className="w-3 h-3" />
                          </button>
                        )}
                        <FingerHeartReaction
                          isLiked={Boolean(c.isLiked || c.userReaction)}
                          userReaction={c.userReaction}
                          count={c.likesCount || 0}
                          size={14}
                          compact={true}
                          onToggle={() => toggleCommentLike(post.id, c.id)}
                          onReact={(rx) => reactToComment(post.id, c.id, rx)}
                          className="h-6"
                        />
                      </div>
                    </div>
                    <p className="text-[var(--vybe-text-secondary)] mt-0.5 leading-relaxed">{c.content}</p>
                  </div>
                </div>
              ))
            )}
          </div>

          <form onSubmit={handleAddComment} className="flex items-center gap-2 pt-2 border-t border-[var(--vybe-border)]">
            <input
              type="text"
              value={commentInput}
              onChange={(e) => setCommentInput(e.target.value)}
              placeholder="Write a comment..."
              className="flex-1 px-3 py-2 bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] rounded-full text-xs text-[var(--vybe-text)] placeholder-[var(--vybe-text-muted)] focus:outline-none"
            />
            <button
              type="submit"
              disabled={!commentInput.trim()}
              aria-label="Post comment"
              className="px-3.5 py-2 bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] disabled:opacity-40 rounded-full text-xs font-semibold"
            >
              Send
            </button>
          </form>
        </div>
      )}

      {/* Confirmation Dialog for Sensitive Post Actions */}
      <VybeConfirmDialog
        open={confirmAction !== null}
        title={
          confirmAction === 'HIDE'
            ? 'Hide this post?'
            : confirmAction === 'MUTE'
              ? `Mute @${post.author.username}?`
              : confirmAction === 'DELETE'
                ? 'Delete this post?'
                : `Cancel request to @${post.author.username}?`
        }
        description={
          confirmAction === 'HIDE'
            ? 'This post will be removed from your Feed, Explore, and Reels immediately. You can undo right away or unhide it later in Settings.'
            : confirmAction === 'MUTE'
              ? `Posts, stories, and reels from @${post.author.username} will be hidden from your feeds without notifying them. You can unmute them anytime in Settings.`
              : confirmAction === 'DELETE'
                ? 'This post and its comments will be permanently deleted across VYBE.'
                : `Withdraw your pending LINKUP request to @${post.author.username}?`
        }
        confirmLabel={
          confirmAction === 'HIDE'
            ? 'Hide Post'
            : confirmAction === 'MUTE'
              ? 'Mute Creator'
              : confirmAction === 'DELETE'
                ? 'Delete Post'
                : 'Cancel Request'
        }
        tone={confirmAction === 'DELETE' || confirmAction === 'MUTE' ? 'danger' : 'primary'}
        loading={confirmLoading}
        onCancel={() => !confirmLoading && setConfirmAction(null)}
        onConfirm={async () => {
          if (confirmLoading || !confirmAction) return;
          setConfirmLoading(true);
          try {
            if (confirmAction === 'HIDE') {
              await hidePost(post.id);
            } else if (confirmAction === 'MUTE') {
              await muteCreator(post.author);
            } else if (confirmAction === 'DELETE') {
              await deletePost(post.id);
            } else if (confirmAction === 'CANCEL_REQUEST') {
              await toggleFollowUser(post.author.id);
            }
            setConfirmAction(null);
          } finally {
            setConfirmLoading(false);
          }
        }}
      />
    </article>
  );
};
