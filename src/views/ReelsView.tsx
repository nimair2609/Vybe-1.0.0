import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ChevronLeft, Search, MessageCircle, Send, MoreHorizontal,
  Volume2, VolumeX, Play, Bookmark, Flag, UserCheck, Plus, Music, X, Lock, Link2, Share2, EyeOff, Trash2
} from 'lucide-react';
import { useVybe } from '../context/VybeContext';
import { Post, VybeReaction } from '../types';
import { resolveMediaUrl } from '../services/supabaseService';
import { formatRelativeTimestamp } from '../utils/timestamp';
import { VybeAvatar } from '../components/OptimizedImage';
import { OfficialBadge } from '../components/Badges';
import { VybeConfirmDialog } from '../components/VybeDesignSystem';
import { FingerHeartReaction, FingerHeartDoubleTapOverlay } from '../components/FingerHeartReaction';

export const ReelsView: React.FC = () => {
  const {
    posts,
    currentUser,
    followingIds,
    activeReelPostId,
    setSelectedTab,
    openUserProfile,
    toggleFollowUser,
    toggleLikePost,
    ensurePostLoved,
    reactToPost,
    toggleSavePost,
    addCommentToPost,
    loadCommentsForPost,
    sharePostToConversation,
    incrementPostShareCount,
    hidePost,
    muteCreator,
    deletePost,
    openReportModal,
    openModal,
    conversations,
    themeMode,
  } = useVybe();

  const reelPosts = useMemo(() => {
    const videos = posts.filter(
      (p) =>
        p.mediaUrls?.length > 0 &&
        (p.mediaType === 'REEL' ||
          p.mediaType === 'VIDEO' ||
          p.isVybesReel ||
          /\.(mp4|webm|mov|m4v)(\?|$)/i.test(p.mediaUrls[0] || ''))
    );
    if (!activeReelPostId) return videos;
    const targetIdx = videos.findIndex((p) => p.id === activeReelPostId);
    if (targetIdx <= 0) return videos;
    const chosen = videos[targetIdx];
    return [chosen, ...videos.filter((p) => p.id !== chosen.id)];
  }, [posts, activeReelPostId]);

  const [isMuted, setIsMuted] = useState(false);
  const [commentPostId, setCommentPostId] = useState<string | null>(null);
  const [commentText, setCommentText] = useState('');
  const [sharePost, setSharePost] = useState<Post | null>(null);
  const [morePost, setMorePost] = useState<Post | null>(null);
  const [confirmReelAction, setConfirmReelAction] = useState<{
    type: 'HIDE' | 'MUTE' | 'DELETE';
    post: Post;
  } | null>(null);
  const [confirmBusy, setConfirmBusy] = useState(false);
  const [sentConvIds, setSentConvIds] = useState<Record<string, boolean>>({});
  const [shareNote, setShareNote] = useState('');
  const [expandedCaptions, setExpandedCaptions] = useState<Record<string, boolean>>({});

  const activeCommentPost = useMemo(
    () => reelPosts.find((p) => p.id === commentPostId) || null,
    [reelPosts, commentPostId]
  );

  const handleOpenComments = (post: Post) => {
    setCommentPostId(post.id);
    loadCommentsForPost(post.id);
  };

  const handleSendComment = (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeCommentPost || !commentText.trim()) return;
    addCommentToPost(activeCommentPost.id, commentText);
    setCommentText('');
  };

  const bgShell = themeMode === 'light' ? 'bg-black' : 'bg-[#000000]';

  return (
    <div className={`fixed inset-0 z-40 ${bgShell} text-white select-none overflow-hidden`}>
      {/* Floating Edge-to-Edge Top Navigation Controls */}
      <div className="absolute top-[max(1rem,env(safe-area-inset-top))] inset-x-4 z-30 flex items-center justify-between pointer-events-none">
        <button
          type="button"
          onClick={() => setSelectedTab('FEED')}
          aria-label="Back to Feed"
          className="pointer-events-auto w-12 h-12 rounded-full bg-black/50 hover:bg-black/75 border border-white/15 backdrop-blur-md flex items-center justify-center text-white keep-white transition-colors"
        >
          <ChevronLeft className="w-5 h-5" />
        </button>

        <div className="pointer-events-auto flex items-center gap-2">
          <button
            type="button"
            onClick={() => setIsMuted((m) => !m)}
            aria-label={isMuted ? 'Unmute audio' : 'Mute audio'}
            className="w-12 h-12 rounded-full bg-black/50 hover:bg-black/75 border border-white/15 backdrop-blur-md flex items-center justify-center text-white keep-white transition-colors"
          >
            {isMuted ? <VolumeX className="w-4 h-4" /> : <Volume2 className="w-4 h-4" />}
          </button>
          <button
            type="button"
            onClick={() => setSelectedTab('EXPLORE')}
            aria-label="Search Reels & Users"
            className="w-12 h-12 rounded-full bg-black/50 hover:bg-black/75 border border-white/15 backdrop-blur-md flex items-center justify-center text-white keep-white transition-colors"
          >
            <Search className="w-4 h-4" />
          </button>
        </div>
      </div>

      {reelPosts.length === 0 ? (
        <div className="h-full w-full flex flex-col items-center justify-center px-6 text-center space-y-4">
          <div className="w-16 h-16 rounded-full bg-[#171717] border border-[#242424] flex items-center justify-center">
            <Play className="w-7 h-7 text-white keep-white" />
          </div>
          <div className="space-y-1 max-w-xs">
            <h2 className="text-base font-semibold text-white keep-white">No Reels yet</h2>
            <p className="text-xs text-[#A1A1A1] leading-relaxed">
              Upload a vertical video or reel to bring the VYBE Reels stream to life.
            </p>
          </div>
          <button
            type="button"
            onClick={() => openModal('CREATE_POST')}
            className="inline-flex items-center gap-2 px-5 py-2.5 rounded-full bg-white text-black text-xs font-semibold hover:opacity-90 transition-opacity"
          >
            <Plus className="w-4 h-4" />
            <span>Create Reel</span>
          </button>
        </div>
      ) : (
        <div className="h-[100dvh] w-full overflow-y-scroll snap-y snap-mandatory no-scrollbar">
          {reelPosts.map((post) => (
            <ReelSnapItem
              key={post.id}
              post={post}
              isMuted={isMuted}
              isSelf={Boolean(currentUser && currentUser.id === post.author.id)}
              isFollowing={followingIds.includes(post.author.id)}
              isExpanded={Boolean(expandedCaptions[post.id])}
              onToggleExpand={() =>
                setExpandedCaptions((prev) => ({ ...prev, [post.id]: !prev[post.id] }))
              }
              onBackToProfile={() => openUserProfile(post.author)}
              onToggleFollow={() => toggleFollowUser(post.author.id)}
              onToggleLike={() => toggleLikePost(post.id)}
              onEnsureLoved={() => ensurePostLoved(post.id)}
              onReact={(rx) => reactToPost(post.id, rx)}
              onOpenComments={() => handleOpenComments(post)}
              onOpenShare={() => setSharePost(post)}
              onOpenMore={() => setMorePost(post)}
            />
          ))}
        </div>
      )}

      {/* Reel Comments Drawer */}
      {activeCommentPost && (
        <div
          className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-end sm:items-center justify-center"
          onClick={() => setCommentPostId(null)}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-md h-[68dvh] bg-[#101010] border-t sm:border border-[#242424] sm:rounded-3xl rounded-t-3xl flex flex-col overflow-hidden text-white keep-white"
          >
            <div className="px-4 py-3 border-b border-[#242424] flex items-center justify-between">
              <span className="text-sm font-semibold">
                Comments ({activeCommentPost.commentsCount || activeCommentPost.comments.length})
              </span>
              <button
                type="button"
                onClick={() => setCommentPostId(null)}
                aria-label="Close comments"
                className="p-1.5 rounded-full hover:bg-white/10 text-[#A1A1A1]"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="flex-1 overflow-y-auto p-4 space-y-3 no-scrollbar">
              {activeCommentPost.comments.length === 0 ? (
                <p className="text-xs text-[#707070] text-center py-8">No comments yet. Be first to reply.</p>
              ) : (
                activeCommentPost.comments.map((c) => (
                  <div key={c.id} className="flex items-start gap-2.5 text-xs">
                    <VybeAvatar
                      src={c.author.avatarUrl}
                      name={c.author.displayName || c.author.username}
                      size={30}
                      className="w-7 h-7 shrink-0"
                    />
                    <div className="flex-1 min-w-0">
                      <div className="flex items-center justify-between gap-2">
                        <div className="flex items-center gap-1.5 min-w-0">
                          <span className="font-semibold text-white keep-white truncate">@{c.author.username}</span>
                          <span className="text-[10px] text-[#707070] shrink-0">
                            {formatRelativeTimestamp(c.createdAtIso, c.timestamp)}
                          </span>
                        </div>
                        {(!currentUser || c.author.id !== currentUser.id) && (
                          <button
                            type="button"
                            onClick={() =>
                              openReportModal('COMMENT', c.id, `@${c.author.username}'s comment`)
                            }
                            aria-label="Report comment"
                            className="p-1.5 rounded-full text-[#8A8A8A] hover:text-red-400 shrink-0"
                          >
                            <Flag className="w-3.5 h-3.5" />
                          </button>
                        )}
                      </div>
                      <p className="text-[#A1A1A1] mt-0.5 break-words">{c.content}</p>
                    </div>
                  </div>
                ))
              )}
            </div>

            <form
              onSubmit={handleSendComment}
              className="p-3 border-t border-[#242424] flex items-center gap-2 bg-[#101010]"
            >
              <input
                type="text"
                value={commentText}
                onChange={(e) => setCommentText(e.target.value)}
                placeholder="Add a comment..."
                className="flex-1 px-3.5 py-2 rounded-full bg-[#171717] border border-[#242424] text-xs text-white keep-white placeholder-[#707070] focus:outline-none focus:border-white/40"
              />
              <button
                type="submit"
                disabled={!commentText.trim()}
                className="px-4 py-2 rounded-full bg-white text-black text-xs font-semibold disabled:opacity-40"
              >
                Post
              </button>
            </form>
          </div>
        </div>
      )}

      {/* Reel Share Drawer */}
      {sharePost && (
        <div
          className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-end sm:items-center justify-center"
          onClick={() => setSharePost(null)}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-md bg-[#101010] border-t sm:border border-[#242424] sm:rounded-3xl rounded-t-3xl p-4 space-y-3 text-white keep-white"
          >
            <div className="flex items-center justify-between">
              <span className="text-sm font-semibold">Share Reel</span>
              <button
                type="button"
                onClick={() => setSharePost(null)}
                aria-label="Close share"
                className="p-1.5 rounded-full hover:bg-white/10 text-[#A1A1A1]"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {sharePost.author.isPrivate && sharePost.author.id !== currentUser?.id ? (
              <div className="p-2.5 rounded-xl bg-amber-500/10 border border-amber-500/30 text-amber-400 text-xs flex items-center gap-2">
                <Lock className="w-4 h-4 shrink-0" />
                <span>Private account reels cannot be shared via external links.</span>
              </div>
            ) : (
              <div className="grid grid-cols-2 gap-2">
                <button
                  type="button"
                  onClick={async () => {
                    const url = `${window.location.origin}/post/${encodeURIComponent(sharePost.id)}`;
                    await navigator.clipboard?.writeText(url);
                    incrementPostShareCount(sharePost.id);
                    setSharePost(null);
                  }}
                  className="py-2.5 px-3 rounded-xl bg-[#171717] border border-[#242424] text-xs font-semibold flex items-center justify-center gap-1.5"
                >
                  <Link2 className="w-3.5 h-3.5" />
                  <span>Copy Link</span>
                </button>
                <button
                  type="button"
                  onClick={async () => {
                    const url = `${window.location.origin}/post/${encodeURIComponent(sharePost.id)}`;
                    if (navigator.share) {
                      try {
                        await navigator.share({ title: `@${sharePost.author.username} on VYBE`, url });
                      } catch {}
                    } else {
                      await navigator.clipboard?.writeText(url);
                    }
                    incrementPostShareCount(sharePost.id);
                    setSharePost(null);
                  }}
                  className="py-2.5 px-3 rounded-xl bg-white text-black text-xs font-semibold flex items-center justify-center gap-1.5"
                >
                  <Share2 className="w-3.5 h-3.5" />
                  <span>Share</span>
                </button>
              </div>
            )}

            <input
              type="text"
              value={shareNote}
              onChange={(e) => setShareNote(e.target.value)}
              placeholder="Send with a message..."
              className="w-full px-3 py-2 rounded-xl bg-[#171717] border border-[#242424] text-xs text-white keep-white placeholder-[#707070]"
            />

            <div className="space-y-1.5 max-h-48 overflow-y-auto no-scrollbar">
              {conversations.map((conv) => {
                const sent = Boolean(sentConvIds[conv.id]);
                return (
                  <div
                    key={conv.id}
                    className="flex items-center justify-between p-2 rounded-xl bg-[#171717] border border-[#242424]"
                  >
                    <div className="flex items-center gap-2.5 min-w-0">
                      <VybeAvatar
                        src={conv.peerUser.avatarUrl}
                        name={conv.peerUser.displayName}
                        size={30}
                        className="w-7 h-7 shrink-0"
                      />
                      <span className="text-xs font-medium truncate">@{conv.peerUser.username}</span>
                    </div>
                    <button
                      type="button"
                      disabled={sent}
                      onClick={() => {
                        sharePostToConversation(sharePost, conv.id, shareNote);
                        setSentConvIds((prev) => ({ ...prev, [conv.id]: true }));
                      }}
                      className="px-3 py-1 rounded-full bg-white text-black text-[11px] font-semibold disabled:opacity-45"
                    >
                      {sent ? 'Sent' : 'Send'}
                    </button>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {/* More Options Sheet */}
      {morePost && (
        <div
          className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-end sm:items-center justify-center"
          onClick={() => setMorePost(null)}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-sm bg-[#101010] border-t sm:border border-[#242424] sm:rounded-3xl rounded-t-3xl p-3 space-y-1 text-white keep-white"
          >
            <button
              type="button"
              onClick={() => {
                toggleSavePost(morePost.id);
                setMorePost(null);
              }}
              className="w-full flex items-center gap-3 px-4 py-3 rounded-2xl hover:bg-[#171717] text-xs font-semibold text-left min-h-[48px]"
            >
              <Bookmark className={`w-4 h-4 ${morePost.isSaved ? 'fill-white' : ''}`} />
              <span>{morePost.isSaved ? 'Remove Bookmark' : 'Save Reel'}</span>
            </button>
            <button
              type="button"
              onClick={() => {
                const author = morePost.author;
                setMorePost(null);
                openUserProfile(author);
              }}
              className="w-full flex items-center gap-3 px-4 py-3 rounded-2xl hover:bg-[#171717] text-xs font-semibold text-left min-h-[48px]"
            >
              <UserCheck className="w-4 h-4" />
              <span>View @{morePost.author.username}</span>
            </button>
            {currentUser && currentUser.id === morePost.author.id ? (
              <button
                type="button"
                onClick={() => {
                  const target = morePost;
                  setMorePost(null);
                  setConfirmReelAction({ type: 'DELETE', post: target });
                }}
                className="w-full flex items-center gap-3 px-4 py-3 rounded-2xl hover:bg-[#171717] text-xs font-semibold text-red-400 text-left min-h-[48px]"
              >
                <Trash2 className="w-4 h-4" />
                <span>Delete Reel</span>
              </button>
            ) : (
              <>
                <button
                  type="button"
                  onClick={() => {
                    const target = morePost;
                    setMorePost(null);
                    setConfirmReelAction({ type: 'HIDE', post: target });
                  }}
                  className="w-full flex items-center gap-3 px-4 py-3 rounded-2xl hover:bg-[#171717] text-xs font-semibold text-left min-h-[48px]"
                >
                  <EyeOff className="w-4 h-4" />
                  <span>Hide Reel</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    const target = morePost;
                    setMorePost(null);
                    setConfirmReelAction({ type: 'MUTE', post: target });
                  }}
                  className="w-full flex items-center gap-3 px-4 py-3 rounded-2xl hover:bg-[#171717] text-xs font-semibold text-left min-h-[48px]"
                >
                  <VolumeX className="w-4 h-4" />
                  <span>Mute @{morePost.author.username}</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    const target = morePost;
                    setMorePost(null);
                    openReportModal('REEL', target.id, `@${target.author.username}'s reel`);
                  }}
                  className="w-full flex items-center gap-3 px-4 py-3 rounded-2xl hover:bg-[#171717] text-xs font-semibold text-red-400 text-left min-h-[48px]"
                >
                  <Flag className="w-4 h-4" />
                  <span>Report Reel</span>
                </button>
              </>
            )}
          </div>
        </div>
      )}

      <VybeConfirmDialog
        open={confirmReelAction !== null}
        title={
          confirmReelAction?.type === 'HIDE'
            ? 'Hide this reel?'
            : confirmReelAction?.type === 'MUTE'
              ? `Mute @${confirmReelAction.post.author.username}?`
              : 'Delete this reel?'
        }
        description={
          confirmReelAction?.type === 'HIDE'
            ? 'This reel will disappear from your feeds immediately. You can undo right away or unhide it in Settings.'
            : confirmReelAction?.type === 'MUTE'
              ? `All content from @${confirmReelAction.post.author.username} will be hidden without notifying them.`
              : 'This reel and its comments will be permanently deleted.'
        }
        confirmLabel={
          confirmReelAction?.type === 'HIDE'
            ? 'Hide Reel'
            : confirmReelAction?.type === 'MUTE'
              ? 'Mute Creator'
              : 'Delete Reel'
        }
        tone={confirmReelAction?.type === 'HIDE' ? 'primary' : 'danger'}
        loading={confirmBusy}
        onCancel={() => !confirmBusy && setConfirmReelAction(null)}
        onConfirm={async () => {
          if (confirmBusy || !confirmReelAction) return;
          setConfirmBusy(true);
          try {
            if (confirmReelAction.type === 'HIDE') {
              await hidePost(confirmReelAction.post.id);
            } else if (confirmReelAction.type === 'MUTE') {
              await muteCreator(confirmReelAction.post.author);
            } else {
              await deletePost(confirmReelAction.post.id);
            }
            setConfirmReelAction(null);
          } finally {
            setConfirmBusy(false);
          }
        }}
      />
    </div>
  );
};

interface ReelSnapItemProps {
  post: Post;
  isMuted: boolean;
  isSelf: boolean;
  isFollowing: boolean;
  isExpanded: boolean;
  onToggleExpand: () => void;
  onBackToProfile: () => void;
  onToggleFollow: () => void;
  onToggleLike: () => void;
  onEnsureLoved: () => void;
  onReact: (rx: VybeReaction) => void;
  onOpenComments: () => void;
  onOpenShare: () => void;
  onOpenMore: () => void;
}

const ReelSnapItem: React.FC<ReelSnapItemProps> = ({
  post,
  isMuted,
  isSelf,
  isFollowing,
  isExpanded,
  onToggleExpand,
  onBackToProfile,
  onToggleFollow,
  onToggleLike,
  onEnsureLoved,
  onReact,
  onOpenComments,
  onOpenShare,
  onOpenMore,
}) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const [isPaused, setIsPaused] = useState(false);

  useEffect(() => {
    const el = videoRef.current;
    if (!el) return;
    el.muted = isMuted;
  }, [isMuted]);

  useEffect(() => {
    const el = videoRef.current;
    if (!el || typeof IntersectionObserver === 'undefined') return;
    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting && entry.intersectionRatio >= 0.65) {
            el.play().then(() => setIsPaused(false)).catch(() => {});
          } else {
            el.pause();
          }
        });
      },
      { threshold: [0.25, 0.65] }
    );
    observer.observe(el);
    return () => observer.disconnect();
  }, [post.id]);

  const handleTapVideo = () => {
    const el = videoRef.current;
    if (!el) return;
    if (el.paused) {
      el.play().then(() => setIsPaused(false)).catch(() => {});
    } else {
      el.pause();
      setIsPaused(true);
    }
  };

  const displayTimestamp = formatRelativeTimestamp(post.createdAtIso, post.timestamp);
  const audioLabel = post.musicAttachment?.title || post.audioTrackTitle || `Original Audio · @${post.author.username}`;

  return (
    <div className="snap-start h-[100dvh] w-full flex items-center justify-center bg-black relative">
      <div className="relative w-full h-full sm:max-w-[460px] sm:h-[94dvh] sm:rounded-3xl overflow-hidden bg-[#000000]">
        <FingerHeartDoubleTapOverlay onDoubleTap={onEnsureLoved} className="w-full h-full">
          <video
            ref={videoRef}
            src={resolveMediaUrl(post.mediaUrls[0])}
            loop
            playsInline
            muted={isMuted}
            onClick={handleTapVideo}
            className="w-full h-full object-contain bg-black cursor-pointer"
          />

          {isPaused && (
            <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
              <div className="w-16 h-16 rounded-full bg-black/55 border border-white/20 backdrop-blur-md flex items-center justify-center">
                <Play className="w-7 h-7 text-white fill-white ml-0.5" />
              </div>
            </div>
          )}
        </FingerHeartDoubleTapOverlay>

        {/* Bottom Scrim */}
        <div className="pointer-events-none absolute inset-x-0 bottom-0 h-56 bg-gradient-to-t from-black/95 via-black/45 to-transparent" />

        {/* Bottom-Left Creator & Caption Overlay */}
        <div className="absolute left-4 right-20 bottom-[max(1.5rem,calc(env(safe-area-inset-bottom)+1rem))] z-20 space-y-2.5 text-white keep-white">
          <div className="flex items-center gap-2.5">
            <button
              type="button"
              onClick={onBackToProfile}
              className="shrink-0"
              aria-label={`View @${post.author.username}`}
            >
              <VybeAvatar
                src={post.author.avatarUrl}
                name={post.author.displayName || post.author.username}
                size={40}
                className="w-10 h-10 border border-white/30"
              />
            </button>
            <div className="min-w-0">
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={onBackToProfile}
                  className="text-sm font-semibold text-white keep-white truncate hover:underline"
                >
                  {post.author.displayName || post.author.username}
                </button>
                {post.author.badges?.slice(0, 1).map((b) => (
                  <OfficialBadge key={b} badge={b} size="sm" />
                ))}
                {!isSelf && (
                  <button
                    type="button"
                    onClick={onToggleFollow}
                    className={`px-3 py-0.5 rounded-full text-[11px] font-semibold border transition-colors ${
                      isFollowing
                        ? 'border-white/30 bg-white/15 text-white keep-white'
                        : 'border-white/60 bg-black/30 hover:bg-white hover:text-black text-white keep-white'
                    }`}
                  >
                    {isFollowing ? 'Following' : 'Follow'}
                  </button>
                )}
              </div>
              <span className="text-[11px] text-[#A1A1A1] block">{displayTimestamp}</span>
            </div>
          </div>

          {post.caption && (
            <button
              type="button"
              onClick={onToggleExpand}
              className="text-left block w-full text-xs text-white/95 keep-white leading-relaxed"
            >
              <span className={isExpanded ? '' : 'line-clamp-2'}>{post.caption}</span>
              {post.caption.length > 75 && (
                <span className="text-[#A1A1A1] font-medium ml-1">{isExpanded ? ' less' : '...more'}</span>
              )}
            </button>
          )}

          <div className="flex items-center gap-1.5 text-[11px] text-[#A1A1A1]">
            <Music className="w-3.5 h-3.5 shrink-0" />
            <span className="truncate">{audioLabel}</span>
          </div>
        </div>

        {/* Bottom-Right Vertical Interaction Toolbar */}
        <div className="absolute right-3.5 bottom-[max(1.5rem,calc(env(safe-area-inset-bottom)+1rem))] z-20 flex flex-col items-center gap-3.5 text-white keep-white">
          <FingerHeartReaction
            isLiked={post.isLiked || Boolean(post.userReaction)}
            userReaction={post.userReaction}
            count={post.likesCount}
            showZeroCount={true}
            verticalLayout={true}
            forceDarkOverlay={true}
            size={22}
            onToggle={onToggleLike}
            onReact={onReact}
          />

          <button
            type="button"
            onClick={onOpenComments}
            aria-label="Open comments"
            className="flex flex-col items-center gap-1"
          >
            <span className="w-12 h-12 rounded-full bg-black/45 border border-white/12 backdrop-blur-md flex items-center justify-center">
              <MessageCircle className="w-5 h-5" />
            </span>
            <span className="text-xs font-medium tabular-nums text-white keep-white">
              {post.commentsCount}
            </span>
          </button>

          <button
            type="button"
            onClick={onOpenShare}
            aria-label="Share reel"
            className="flex flex-col items-center gap-1"
          >
            <span className="w-12 h-12 rounded-full bg-black/45 border border-white/12 backdrop-blur-md flex items-center justify-center">
              <Send className="w-[19px] h-[19px]" />
            </span>
            {post.sharesCount > 0 && (
              <span className="text-xs font-medium tabular-nums text-white keep-white">
                {post.sharesCount}
              </span>
            )}
          </button>

          <button
            type="button"
            onClick={onOpenMore}
            aria-label="More options"
            className="w-12 h-12 rounded-full bg-black/45 border border-white/12 backdrop-blur-md flex items-center justify-center"
          >
            <MoreHorizontal className="w-5 h-5" />
          </button>
        </div>
      </div>
    </div>
  );
};
