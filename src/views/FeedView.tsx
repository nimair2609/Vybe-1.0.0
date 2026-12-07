import React, { useMemo, useState } from 'react';
import {
  RefreshCw,
  X,
  Camera,
  Plus,
  Users,
  MapPin,
  Sparkles,
  Compass,
  LogIn,
  AlertTriangle,
  Film,
  ChevronDown,
} from 'lucide-react';
import { useVybe } from '../context/VybeContext';
import { StoryCarousel } from '../components/StoryCarousel';
import { PostCard } from '../components/PostCard';
import { FindYourVybeSection } from '../components/FindYourVybeSection';
import { VybeEmptyState } from '../components/VybeDesignSystem';
import { VybeAvatar } from '../components/OptimizedImage';
import { OfficialBadge } from '../components/Badges';
import { MOOD_DEFINITIONS, MoodType } from '../types';

type FeedChannel = 'FOR_YOU' | 'FOLLOWING' | 'TRENDING';

export const FeedView: React.FC = () => {
  const {
    currentUser,
    posts,
    followingIds,
    communities,
    selectedMoodFilter,
    setSelectedMoodFilter,
    setSelectedTab,
    openReels,
    openModal,
    openAuthModal,
    inAppNotificationBanner,
    dismissBanner,
    hasMorePosts,
    loadMorePosts,
    isLoadingMorePosts,
    isInitialLoading,
    dbError,
    refreshFromDatabase,
  } = useVybe();

  const [feedChannel, setFeedChannel] = useState<FeedChannel>('FOR_YOU');
  const [channelMenuOpen, setChannelMenuOpen] = useState(false);

  const filteredPosts = useMemo(() => {
    let base = posts.filter((post) => {
      if (selectedMoodFilter === 'ALL') return true;
      if (selectedMoodFilter === 'GENERAL') {
        return !post.moodZone || post.moodZone === 'GENERAL';
      }
      return post.moodZone === selectedMoodFilter;
    });

    if (feedChannel === 'FOLLOWING') {
      base = base.filter(
        (p) => p.author?.id === currentUser?.id || followingIds.includes(p.author?.id)
      );
    } else if (feedChannel === 'TRENDING') {
      base = [...base].sort(
        (a, b) =>
          b.likesCount + b.commentsCount * 2 - (a.likesCount + a.commentsCount * 2)
      );
    }

    return base;
  }, [posts, selectedMoodFilter, feedChannel, followingIds, currentUser?.id]);

  const channelLabel =
    feedChannel === 'FOLLOWING'
      ? 'Following'
      : feedChannel === 'TRENDING'
        ? 'Trending'
        : 'For You';

  return (
    <div className="w-full min-h-screen bg-[var(--vybe-bg)] pb-24 lg:pb-12">
      {/* Update / In-App Banner */}
      {inAppNotificationBanner && (
        <div className="bg-[#101010] border-b border-[#242424] text-white px-4 py-2 flex items-center justify-between text-xs">
          <div className="flex items-center gap-2 max-w-6xl mx-auto w-full justify-between">
            <span className="font-medium truncate text-[var(--vybe-text-secondary)]">
              {inAppNotificationBanner}
            </span>
            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={() => openModal('GITHUB_UPDATES')}
                className="px-2.5 py-1 bg-[#171717] border border-[#242424] hover:border-white/30 rounded-full text-white font-semibold text-[11px] transition-colors"
              >
                View
              </button>
              <button
                type="button"
                onClick={dismissBanner}
                aria-label="Dismiss banner"
                className="p-1 text-[var(--vybe-text-muted)] hover:text-white"
              >
                <X className="w-3.5 h-3.5" />
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Compact Sticky Feed Selector + Mood Filter Strip */}
      <div className="py-2.5 px-4 bg-[#000000]/95 backdrop-blur-md sticky top-[56px] z-30 border-b border-[#242424]">
        <div className="max-w-6xl mx-auto flex items-center gap-2 overflow-x-auto no-scrollbar">
          {/* Feed Selector Dropdown Button (Reference Match) */}
          <div className="relative shrink-0">
            <button
              type="button"
              onClick={() => setChannelMenuOpen((v) => !v)}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-[#101010] border border-[#242424] text-xs font-bold text-white hover:border-white/30 transition-colors"
            >
              <span>{channelLabel}</span>
              <ChevronDown className="w-3.5 h-3.5 text-[var(--vybe-text-secondary)]" />
            </button>

            {channelMenuOpen && (
              <div className="fixed inset-0 z-40" onClick={() => setChannelMenuOpen(false)}>
                <div
                  onClick={(e) => e.stopPropagation()}
                  className="absolute left-4 top-[104px] w-44 rounded-2xl bg-[#171717] border border-[#242424] p-1.5 shadow-2xl space-y-0.5"
                >
                  {(
                    [
                      { id: 'FOR_YOU', label: 'For You' },
                      { id: 'FOLLOWING', label: 'Following' },
                      { id: 'TRENDING', label: 'Trending' },
                    ] as { id: FeedChannel; label: string }[]
                  ).map((item) => (
                    <button
                      key={item.id}
                      type="button"
                      onClick={() => {
                        setFeedChannel(item.id);
                        setChannelMenuOpen(false);
                      }}
                      className={`w-full text-left px-3 py-2 rounded-xl text-xs font-semibold transition-colors ${
                        feedChannel === item.id
                          ? 'bg-white text-black font-bold'
                          : 'text-[var(--vybe-text-secondary)] hover:text-white hover:bg-white/5'
                      }`}
                    >
                      {item.label}
                    </button>
                  ))}
                  <div className="border-t border-[#242424] my-1" />
                  <button
                    type="button"
                    onClick={() => {
                      setChannelMenuOpen(false);
                      openReels();
                    }}
                    className="w-full flex items-center gap-2 px-3 py-2 rounded-xl text-xs font-semibold text-white hover:bg-white/5 transition-colors"
                  >
                    <Film className="w-3.5 h-3.5" />
                    <span>Open Reels</span>
                  </button>
                </div>
              </div>
            )}
          </div>

          <button
            type="button"
            onClick={() => openReels()}
            className="shrink-0 inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-[#101010] border border-[#242424] text-xs font-semibold text-white hover:border-white/30 transition-colors"
          >
            <Film className="w-3.5 h-3.5" />
            <span>Reels</span>
          </button>

          <button
            type="button"
            onClick={() => setSelectedMoodFilter('ALL')}
            className={`shrink-0 px-3 py-1.5 rounded-full text-xs font-semibold transition-colors ${
              selectedMoodFilter === 'ALL'
                ? 'bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] font-bold'
                : 'bg-[#101010] border border-[#242424] text-[var(--vybe-text-secondary)] hover:text-white'
            }`}
          >
            All Vibes
          </button>

          {(Object.keys(MOOD_DEFINITIONS) as MoodType[]).map((m) => {
            const config = MOOD_DEFINITIONS[m];
            const isSelected = selectedMoodFilter === m;
            return (
              <button
                key={m}
                type="button"
                onClick={() => setSelectedMoodFilter(m)}
                className={`shrink-0 px-3 py-1.5 rounded-full text-xs font-medium transition-colors ${
                  isSelected
                    ? 'bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] font-bold'
                    : 'bg-[#101010] border border-[#242424] text-[var(--vybe-text-secondary)] hover:text-white'
                }`}
              >
                {config.title}
              </button>
            );
          })}
        </div>
      </div>

      {/* Stories Carousel */}
      <StoryCarousel />

      {/* Main Layout */}
      <div className="max-w-6xl mx-auto lg:px-4 grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Cardless Pure-Black Feed Column */}
        <main className="lg:col-span-7 xl:col-span-7 max-w-xl w-full mx-auto lg:mx-0 lg:max-w-none">
          {/* Quick Inline Composer Hairline Strip */}
          {currentUser ? (
            <div className="px-4 py-3 border-b border-[#242424] flex items-center gap-3">
              <VybeAvatar
                src={currentUser.avatarUrl}
                name={currentUser.displayName}
                size={38}
                className="w-9 h-9 shrink-0"
              />
              <button
                type="button"
                onClick={() => openModal('CREATE_POST')}
                className="flex-1 text-left px-3.5 py-2 rounded-full bg-[#101010] border border-[#242424] hover:border-white/30 text-xs text-[var(--vybe-text-secondary)] transition-colors"
              >
                Share a moment, reel, or thought...
              </button>
              <button
                type="button"
                onClick={() => openModal('CREATE_STORY')}
                title="Add Story"
                aria-label="Add Story"
                className="w-9 h-9 rounded-full bg-[#101010] border border-[#242424] hover:border-white/30 text-white flex items-center justify-center transition-colors shrink-0"
              >
                <Camera className="w-4 h-4" />
              </button>
              <button
                type="button"
                onClick={() => openModal('CREATE_POST')}
                title="Create Post"
                aria-label="Create Post"
                className="hidden sm:inline-flex items-center gap-1 px-3.5 py-2 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-xs font-bold hover:opacity-90 transition-opacity shrink-0"
              >
                <Plus className="w-3.5 h-3.5" />
                <span>Post</span>
              </button>
            </div>
          ) : (
            <div className="px-4 py-3.5 border-b border-[#242424] flex flex-wrap items-center justify-between gap-3">
              <div className="space-y-0.5 min-w-0">
                <p className="text-xs font-bold text-white">Join VYBE</p>
                <p className="text-[11px] text-[var(--vybe-text-secondary)]">
                  Sign in with email or @username to post, react, and message friends.
                </p>
              </div>
              <button
                type="button"
                onClick={() => openAuthModal(undefined, 'LOGIN')}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-xs font-bold hover:opacity-90 shrink-0"
              >
                <LogIn className="w-3.5 h-3.5" />
                <span>Sign In</span>
              </button>
            </div>
          )}

          {dbError && (
            <div className="mx-4 mt-3 p-3 rounded-xl bg-red-500/10 border border-red-500/30 text-red-400 text-xs flex items-center justify-between gap-3">
              <span className="flex items-center gap-2">
                <AlertTriangle className="w-4 h-4 shrink-0" />
                <span>{dbError}</span>
              </span>
              <button
                type="button"
                onClick={() => refreshFromDatabase()}
                className="px-3 py-1 rounded-lg bg-red-500/20 text-red-300 font-bold hover:bg-red-500/30 shrink-0"
              >
                Retry
              </button>
            </div>
          )}

          {isInitialLoading && filteredPosts.length === 0 ? (
            <div className="divide-y divide-[#242424]">
              {[0, 1].map((idx) => (
                <div key={idx} className="px-4 py-4 space-y-3 animate-pulse">
                  <div className="flex items-center gap-3">
                    <div className="w-9 h-9 rounded-full bg-[#171717]" />
                    <div className="space-y-1.5 flex-1">
                      <div className="h-3 w-32 rounded bg-[#171717]" />
                      <div className="h-2.5 w-20 rounded bg-[#171717]" />
                    </div>
                  </div>
                  <div className="h-56 rounded-2xl bg-[#101010]" />
                </div>
              ))}
            </div>
          ) : filteredPosts.length === 0 ? (
            <div className="px-4 py-8">
              <VybeEmptyState
                icon={Sparkles}
                title={feedChannel === 'FOLLOWING' ? 'No posts from people you follow yet' : 'No posts in this vibe yet'}
                subtitle={
                  feedChannel === 'FOLLOWING'
                    ? 'Switch to For You or follow creators to populate your feed.'
                    : `Share a photo, video, or thought in the ${selectedMoodFilter} feed.`
                }
                actionLabel={
                  feedChannel === 'FOLLOWING'
                    ? 'Switch to For You'
                    : currentUser
                      ? 'Create Post'
                      : 'Sign In to Post'
                }
                onAction={() =>
                  feedChannel === 'FOLLOWING'
                    ? setFeedChannel('FOR_YOU')
                    : currentUser
                      ? openModal('CREATE_POST')
                      : openAuthModal(undefined, 'LOGIN')
                }
              />
            </div>
          ) : (
            <>
              {filteredPosts.map((post) => (
                <PostCard key={post.id} post={post} />
              ))}

              {/* Inline Find Your Vybe on Mobile/Tablet */}
              <div className="lg:hidden px-4 py-5 border-b border-[#242424]">
                <FindYourVybeSection />
              </div>

              {hasMorePosts ? (
                <div className="py-5 text-center">
                  <button
                    type="button"
                    onClick={() => loadMorePosts()}
                    disabled={isLoadingMorePosts}
                    className="px-6 py-2 rounded-full bg-[#101010] border border-[#242424] hover:border-white/30 text-xs font-semibold text-white transition-colors disabled:opacity-50 inline-flex items-center gap-2"
                  >
                    {isLoadingMorePosts ? (
                      <>
                        <RefreshCw className="w-3.5 h-3.5 animate-spin" />
                        <span>Loading...</span>
                      </>
                    ) : (
                      <span>Load More</span>
                    )}
                  </button>
                </div>
              ) : (
                <div className="py-6 text-center text-xs text-[var(--vybe-text-muted)]">
                  You're all caught up
                </div>
              )}
            </>
          )}
        </main>

        {/* Desktop Sticky Right Sidebar */}
        <aside className="hidden lg:flex lg:col-span-5 xl:col-span-5 flex-col gap-5 pt-4 sticky top-[116px]">
          {/* Current User Summary or Sign In */}
          {currentUser ? (
            <div className="p-4 rounded-2xl bg-[#101010] border border-[#242424] flex items-center justify-between gap-3">
              <div
                onClick={() => setSelectedTab('PROFILE')}
                className="flex items-center gap-3 min-w-0 cursor-pointer"
              >
                <VybeAvatar
                  src={currentUser.avatarUrl}
                  name={currentUser.displayName}
                  size={44}
                  className="w-11 h-11 shrink-0"
                />
                <div className="min-w-0">
                  <div className="flex items-center gap-1">
                    <span className="text-sm font-bold text-white truncate hover:underline">
                      {currentUser.displayName}
                    </span>
                    {currentUser.badges?.map((b) => (
                      <OfficialBadge key={b} badge={b} size="sm" />
                    ))}
                  </div>
                  <p className="text-xs text-[var(--vybe-text-secondary)] truncate">
                    @{currentUser.username} · {currentUser.followersCount.toLocaleString()} links
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setSelectedTab('PROFILE')}
                className="px-3.5 py-1.5 rounded-full bg-[#171717] border border-[#242424] hover:border-white/30 text-xs font-semibold text-white shrink-0 transition-colors"
              >
                Profile
              </button>
            </div>
          ) : (
            <div className="p-4 rounded-2xl bg-[#101010] border border-[#242424] space-y-2.5">
              <p className="text-sm font-bold text-white">Sign in to VYBE</p>
              <p className="text-xs text-[var(--vybe-text-secondary)] leading-relaxed">
                Access direct messages, notifications, stories, and synced profile updates across Web and Android.
              </p>
              <button
                type="button"
                onClick={() => openAuthModal(undefined, 'LOGIN')}
                className="w-full py-2.5 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-xs font-bold hover:opacity-90"
              >
                Sign In or Create Account
              </button>
            </div>
          )}

          {/* Find Your Vybe Discovery */}
          <FindYourVybeSection />

          {/* Spaces & Quick Shortcuts */}
          <div className="p-4 rounded-2xl bg-[#101010] border border-[#242424] space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-[11px] font-bold uppercase tracking-wider text-[var(--vybe-text-secondary)]">
                Spaces
              </h3>
              <button
                type="button"
                onClick={() => setSelectedTab('EXPLORE')}
                className="text-[11px] font-semibold text-white hover:underline"
              >
                Explore all
              </button>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={() => openReels()}
                className="flex items-center gap-2 p-2.5 rounded-xl bg-[#171717] border border-[#242424] hover:border-white/30 text-left transition-colors"
              >
                <Film className="w-4 h-4 text-white shrink-0" />
                <div className="min-w-0">
                  <p className="text-xs font-bold text-white truncate">Reels</p>
                  <p className="text-[10px] text-[var(--vybe-text-muted)]">Full-screen stream</p>
                </div>
              </button>
              <button
                type="button"
                onClick={() => setSelectedTab('COMMUNITY')}
                className="flex items-center gap-2 p-2.5 rounded-xl bg-[#171717] border border-[#242424] hover:border-white/30 text-left transition-colors"
              >
                <Users className="w-4 h-4 text-white shrink-0" />
                <div className="min-w-0">
                  <p className="text-xs font-bold text-white truncate">Circles</p>
                  <p className="text-[10px] text-[var(--vybe-text-muted)]">{communities.length} circles</p>
                </div>
              </button>
              <button
                type="button"
                onClick={() => setSelectedTab('CROSSED_PATHS')}
                className="flex items-center gap-2 p-2.5 rounded-xl bg-[#171717] border border-[#242424] hover:border-white/30 text-left transition-colors"
              >
                <MapPin className="w-4 h-4 text-white shrink-0" />
                <div className="min-w-0">
                  <p className="text-xs font-bold text-white truncate">Crossed Paths</p>
                  <p className="text-[10px] text-[var(--vybe-text-muted)]">Nearby radar</p>
                </div>
              </button>
              <button
                type="button"
                onClick={() => setSelectedTab('EXPLORE')}
                className="flex items-center gap-2 p-2.5 rounded-xl bg-[#171717] border border-[#242424] hover:border-white/30 text-left transition-colors"
              >
                <Compass className="w-4 h-4 text-white shrink-0" />
                <div className="min-w-0">
                  <p className="text-xs font-bold text-white truncate">Discover</p>
                  <p className="text-[10px] text-[var(--vybe-text-muted)]">People & moments</p>
                </div>
              </button>
            </div>
          </div>

          {/* Platform Footer */}
          <div className="px-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-[11px] text-[var(--vybe-text-muted)]">
            <button type="button" onClick={() => openModal('SETTINGS')} className="hover:text-white">
              Settings
            </button>
            <span>·</span>
            <button type="button" onClick={() => openModal('GITHUB_UPDATES')} className="hover:text-white">
              Updates
            </button>
            <span>·</span>
            <a href="/download" target="_blank" rel="noopener noreferrer" className="hover:text-white">
              Android APK
            </a>
            <span>·</span>
            <a href="/admin" className="hover:text-white">
              Admin Portal
            </a>
            <span>·</span>
            <span>NR Next</span>
          </div>
        </aside>
      </div>
    </div>
  );
};
