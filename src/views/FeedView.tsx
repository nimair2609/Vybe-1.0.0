import React, { useMemo, useState, useRef, useEffect } from 'react';
import {
  RefreshCw,
  X,
  Camera,
  Plus,
  Sparkles,
  LogIn,
  AlertTriangle,
  Film,
  Radio,
  Clock,
  Feather,
  Check
} from 'lucide-react';
import { useVybe } from '../context/VybeContext';
import { StoryCarousel } from '../components/StoryCarousel';
import { PostCard } from '../components/PostCard';
import { FindYourVybeSection } from '../components/FindYourVybeSection';
import { VybeEmptyState } from '../components/VybeDesignSystem';
import { VybeAvatar } from '../components/OptimizedImage';
import { OfficialBadge } from '../components/Badges';
import { MOOD_DEFINITIONS, MoodType, LivePulseStatus } from '../types';

type FeedChannel = 'FOR_YOU' | 'FOLLOWING' | 'TRENDING';

interface QuickGatewayPillProps {
  icon: React.FC<{ className?: string }>;
  title: string;
  subtitle: string;
  testTag: string;
  onClick: () => void;
  accentColorClass?: string;
}

const QuickGatewayPill: React.FC<QuickGatewayPillProps> = ({
  icon: Icon,
  title,
  subtitle,
  testTag,
  onClick,
  accentColorClass = 'text-[var(--vybe-text)]'
}) => (
  <button
    type="button"
    onClick={onClick}
    data-testid={testTag}
    className="flex items-center gap-2.5 px-3.5 py-2 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] transition-all shrink-0 active:scale-95 text-left cursor-pointer"
  >
    <div className={`p-1.5 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] ${accentColorClass}`}>
      <Icon className="w-4 h-4" />
    </div>
    <div className="min-w-0 pr-1">
      <p className="text-xs font-bold text-[var(--vybe-text)] leading-tight truncate">{title}</p>
      <p className="text-[10px] text-[var(--vybe-text-secondary)] leading-tight truncate">{subtitle}</p>
    </div>
  </button>
);

export const FeedView: React.FC = () => {
  const {
    currentUser,
    setCurrentUserPulse,
    posts,
    followingIds,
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
  const [pulseMenuOpen, setPulseMenuOpen] = useState(false);
  const pulseMenuRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!pulseMenuOpen) return;
    const handleOutside = (e: MouseEvent) => {
      if (pulseMenuRef.current && !pulseMenuRef.current.contains(e.target as Node)) {
        setPulseMenuOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, [pulseMenuOpen]);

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

  return (
    <div className="w-full min-h-screen bg-[var(--vybe-bg)] pb-24 lg:pb-12 text-[var(--vybe-text)]">
      {/* Update / In-App Banner */}
      {inAppNotificationBanner && (
        <div className="bg-[var(--vybe-surface)] border-b border-[var(--vybe-border)] text-[var(--vybe-text)] px-4 py-2 flex items-center justify-between text-xs">
          <div className="flex items-center gap-2 max-w-6xl mx-auto w-full justify-between">
            <span className="font-medium truncate text-[var(--vybe-text-secondary)]">
              {inAppNotificationBanner}
            </span>
            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={() => openModal('GITHUB_UPDATES')}
                className="px-2.5 py-1 bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] rounded-full text-[var(--vybe-text)] font-semibold text-[11px] transition-colors"
              >
                View
              </button>
              <button
                type="button"
                onClick={dismissBanner}
                aria-label="Dismiss banner"
                className="p-1 text-[var(--vybe-text-muted)] hover:text-[var(--vybe-text)]"
              >
                <X className="w-3.5 h-3.5" />
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Top Status & New Post Strip (Android Parity: home_live_pulse_badge + home_create_action) */}
      <div className="border-b border-[var(--vybe-border)] bg-[var(--vybe-bg)]">
        <div className="px-4 py-2.5 max-w-xl mx-auto flex items-center justify-between gap-3">
          {/* Live Pulse Badge */}
          <div ref={pulseMenuRef} className="relative">
            <button
              type="button"
              onClick={() => setPulseMenuOpen(!pulseMenuOpen)}
              data-testid="home_live_pulse_badge"
              className="flex items-center gap-2 px-3 py-1.5 rounded-full bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] transition-colors cursor-pointer text-left"
            >
              <span
                className={`w-2 h-2 rounded-full ${
                  currentUser?.livePulse && currentUser.livePulse !== 'None' && currentUser.livePulse !== 'Taking quiet time'
                    ? 'bg-emerald-500 shadow-[0_0_8px_rgba(16,185,129,0.5)]'
                    : 'bg-zinc-500'
                }`}
              />
              <span className="text-[11px] font-semibold text-[var(--vybe-text-secondary)] max-w-[140px] sm:max-w-[180px] truncate">
                {currentUser?.livePulse && currentUser.livePulse !== 'None' ? currentUser.livePulse : 'Open to chatting'}
              </span>
            </button>

            {pulseMenuOpen && (
              <div className="absolute left-0 mt-2 w-56 rounded-2xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] p-1.5 shadow-2xl z-40">
                <p className="px-3 py-1.5 text-[10px] font-bold uppercase tracking-wider text-[var(--vybe-text-secondary)]">
                  Live Pulse Status
                </p>
                {(
                  [
                    'Open to chatting',
                    'Feeling creative',
                    'Listening to music',
                    'Looking for gaming partner',
                    'Taking quiet time',
                    'None'
                  ] as LivePulseStatus[]
                ).map((pulse) => (
                  <button
                    key={pulse}
                    type="button"
                    onClick={() => {
                      setCurrentUserPulse(pulse);
                      setPulseMenuOpen(false);
                    }}
                    className={`w-full text-left px-3 py-2 rounded-xl text-xs font-semibold flex items-center justify-between transition-colors ${
                      currentUser?.livePulse === pulse
                        ? 'bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] font-bold'
                        : 'text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] hover:bg-[var(--vybe-elevated)]'
                    }`}
                  >
                    <span>{pulse}</span>
                    {currentUser?.livePulse === pulse && <Check className="w-3.5 h-3.5" />}
                  </button>
                ))}
              </div>
            )}
          </div>

          {/* New Post Button */}
          <button
            type="button"
            onClick={() => openModal('CREATE_POST')}
            data-testid="home_create_action"
            className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-full bg-[var(--vybe-accent)]/15 border border-[var(--vybe-accent)]/30 text-[var(--vybe-accent)] hover:bg-[var(--vybe-accent)]/25 text-xs font-bold transition-all cursor-pointer"
          >
            <Plus className="w-3.5 h-3.5 stroke-[2.5]" />
            <span>New Post</span>
          </button>
        </div>
      </div>

      {/* 3 Centered Full-Width Tabs (Android Parity: home_feed_mode_selector) */}
      <div
        data-testid="home_feed_mode_selector"
        className="w-full border-b border-[var(--vybe-border)] bg-[var(--vybe-bg)]"
      >
        <div className="max-w-xl mx-auto flex items-center">
          {[
            { id: 'FOR_YOU' as FeedChannel, label: 'For You', testTag: 'feed_mode_FOR_YOU' },
            { id: 'FOLLOWING' as FeedChannel, label: 'Following', testTag: 'feed_mode_FOLLOWING' },
            { id: 'TRENDING' as FeedChannel, label: 'Trending', testTag: 'feed_mode_TRENDING' },
          ].map((tab) => {
            const isSelected = feedChannel === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => setFeedChannel(tab.id)}
                data-testid={tab.testTag}
                className="flex-1 py-3 flex flex-col items-center justify-center relative cursor-pointer group"
              >
                <span
                  className={`text-xs sm:text-sm transition-colors ${
                    isSelected
                      ? 'font-bold text-[var(--vybe-text)]'
                      : 'font-medium text-[var(--vybe-text-secondary)] group-hover:text-[var(--vybe-text)]'
                  }`}
                >
                  {tab.label}
                </span>
                <div
                  className={`mt-1.5 h-[2px] w-12 rounded-full transition-colors ${
                    isSelected ? 'bg-[var(--vybe-text)]' : 'bg-transparent'
                  }`}
                />
              </button>
            );
          })}
        </div>
      </div>

      {/* Stories Carousel */}
      <div data-testid="home_story_carousel">
        <StoryCarousel />
      </div>

      {/* Social Discovery Quick Gateways (Android Parity: home_quick_gateways) */}
      <div
        data-testid="home_quick_gateways"
        className="py-2.5 px-4 overflow-x-auto no-scrollbar border-b border-[var(--vybe-border)]"
      >
        <div className="max-w-xl mx-auto flex items-center gap-2.5 min-w-max">
          <QuickGatewayPill
            icon={Feather}
            title="Spiritual Mode"
            subtitle="Mindful Space"
            testTag="gateway_spiritual_mode"
            onClick={() => openModal('SPIRITUAL_MODE')}
            accentColorClass="text-emerald-400"
          />
          <QuickGatewayPill
            icon={Radio}
            title="Live Audio"
            subtitle="Unload Rooms"
            testTag="gateway_vybe_unload"
            onClick={() => openModal('UNLOAD_ROOM')}
            accentColorClass="text-rose-400"
          />
          <QuickGatewayPill
            icon={Sparkles}
            title="Mood Zones"
            subtitle="Expressive Feeds"
            testTag="gateway_mood_zones"
            onClick={() => setSelectedTab('MOOD_ZONES')}
            accentColorClass="text-[var(--vybe-active-violet)]"
          />
          <QuickGatewayPill
            icon={Clock}
            title="Time Capsules"
            subtitle="Sealed Moments"
            testTag="gateway_time_capsules"
            onClick={() => openModal('CREATE_CAPSULE')}
            accentColorClass="text-amber-400"
          />
        </div>
      </div>

      {/* Vibe Filter Pills Strip */}
      <div className="py-2 px-4 bg-[var(--vybe-bg)] border-b border-[var(--vybe-border)]">
        <div className="max-w-6xl mx-auto flex items-center gap-2 overflow-x-auto no-scrollbar">
          <button
            type="button"
            onClick={() => openReels()}
            className="shrink-0 inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-xs font-semibold text-[var(--vybe-text)] hover:border-[var(--vybe-text-secondary)] transition-colors"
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
                : 'bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)]'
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
                    : 'bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)]'
                }`}
              >
                {config.title}
              </button>
            );
          })}
        </div>
      </div>

      {/* Main Layout */}
      <div className="max-w-6xl mx-auto lg:px-4 grid grid-cols-1 lg:grid-cols-12 gap-8 items-start pt-3">
        {/* Cardless Feed Column */}
        <main className="lg:col-span-7 xl:col-span-7 max-w-xl w-full mx-auto lg:mx-0 lg:max-w-none">
          {/* Quick Inline Composer Hairline Strip */}
          {currentUser ? (
            <div className="px-4 py-3 border-b border-[var(--vybe-border)] flex items-center gap-3">
              <VybeAvatar
                src={currentUser.avatarUrl}
                name={currentUser.displayName}
                size={38}
                className="w-9 h-9 shrink-0"
              />
              <button
                type="button"
                onClick={() => openModal('CREATE_POST')}
                className="flex-1 text-left px-3.5 py-2 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] text-xs text-[var(--vybe-text-secondary)] transition-colors cursor-pointer"
              >
                Share a moment, reel, or thought...
              </button>
              <button
                type="button"
                onClick={() => openModal('CREATE_STORY')}
                title="Add Story"
                aria-label="Add Story"
                className="w-9 h-9 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] text-[var(--vybe-text)] flex items-center justify-center transition-colors shrink-0 cursor-pointer"
              >
                <Camera className="w-4 h-4" />
              </button>
              <button
                type="button"
                onClick={() => openModal('CREATE_POST')}
                title="Create Post"
                aria-label="Create Post"
                className="hidden sm:inline-flex items-center gap-1 px-3.5 py-2 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-xs font-bold hover:opacity-90 transition-opacity shrink-0 cursor-pointer"
              >
                <Plus className="w-3.5 h-3.5" />
                <span>Post</span>
              </button>
            </div>
          ) : (
            <div className="px-4 py-3.5 border-b border-[var(--vybe-border)] flex flex-wrap items-center justify-between gap-3">
              <div className="space-y-0.5 min-w-0">
                <p className="text-xs font-bold text-[var(--vybe-text)]">Join VYBE</p>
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
            <div className="divide-y divide-[var(--vybe-border)]">
              {[0, 1].map((idx) => (
                <div key={idx} className="px-4 py-4 space-y-3 animate-pulse">
                  <div className="flex items-center gap-3">
                    <div className="w-9 h-9 rounded-full bg-[var(--vybe-elevated)]" />
                    <div className="space-y-1.5 flex-1">
                      <div className="h-3 w-32 rounded bg-[var(--vybe-elevated)]" />
                      <div className="h-2.5 w-20 rounded bg-[var(--vybe-elevated)]" />
                    </div>
                  </div>
                  <div className="h-56 rounded-2xl bg-[var(--vybe-surface)]" />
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
              <div className="lg:hidden px-4 py-5 border-b border-[var(--vybe-border)]">
                <FindYourVybeSection />
              </div>

              {hasMorePosts ? (
                <div className="py-5 text-center">
                  <button
                    type="button"
                    onClick={() => loadMorePosts()}
                    disabled={isLoadingMorePosts}
                    className="px-6 py-2 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] text-xs font-semibold text-[var(--vybe-text)] transition-colors disabled:opacity-50 inline-flex items-center gap-2 cursor-pointer"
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
        <aside className="hidden lg:flex lg:col-span-5 xl:col-span-5 flex-col gap-5 pt-1 sticky top-[72px]">
          {/* Current User Summary or Sign In */}
          {currentUser ? (
            <div className="p-4 rounded-2xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] flex items-center justify-between gap-3">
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
                    <span className="text-sm font-bold text-[var(--vybe-text)] truncate hover:underline">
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
                className="px-3.5 py-1.5 rounded-full bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] text-xs font-semibold text-[var(--vybe-text)] shrink-0 transition-colors cursor-pointer"
              >
                Profile
              </button>
            </div>
          ) : (
            <div className="p-4 rounded-2xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] space-y-2.5">
              <p className="text-sm font-bold text-[var(--vybe-text)]">Sign in to VYBE</p>
              <p className="text-xs text-[var(--vybe-text-secondary)] leading-relaxed">
                Access direct messages, notifications, stories, and synced profile updates across Web and Android.
              </p>
              <button
                type="button"
                onClick={() => openAuthModal(undefined, 'LOGIN')}
                className="w-full py-2.5 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-xs font-bold hover:opacity-90 cursor-pointer"
              >
                Sign In or Create Account
              </button>
            </div>
          )}

          {/* Find Your Vybe Discovery */}
          <FindYourVybeSection />

          {/* Spaces & Quick Shortcuts */}
          <div className="p-4 rounded-2xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-[11px] font-bold uppercase tracking-wider text-[var(--vybe-text-secondary)]">
                Spaces
              </h3>
              <button
                type="button"
                onClick={() => setSelectedTab('EXPLORE')}
                className="text-[11px] font-semibold text-[var(--vybe-text)] hover:underline cursor-pointer"
              >
                Explore all
              </button>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={() => openReels()}
                className="flex items-center gap-2 p-2.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] text-left transition-colors cursor-pointer"
              >
                <Film className="w-4 h-4 text-[var(--vybe-text)] shrink-0" />
                <div className="min-w-0">
                  <p className="text-xs font-bold text-[var(--vybe-text)] truncate">Reels</p>
                  <p className="text-[10px] text-[var(--vybe-text-muted)]">Full-screen stream</p>
                </div>
              </button>
              <button
                type="button"
                onClick={() => openModal('UNLOAD_ROOM')}
                className="flex items-center gap-2 p-2.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] text-left transition-colors cursor-pointer"
              >
                <Radio className="w-4 h-4 text-rose-400 shrink-0" />
                <div className="min-w-0">
                  <p className="text-xs font-bold text-[var(--vybe-text)] truncate">Live Audio</p>
                  <p className="text-[10px] text-[var(--vybe-text-muted)]">Unload voice rooms</p>
                </div>
              </button>
              <button
                type="button"
                onClick={() => setSelectedTab('MOOD_ZONES')}
                className="flex items-center gap-2 p-2.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] text-left transition-colors cursor-pointer"
              >
                <Sparkles className="w-4 h-4 text-[var(--vybe-active-violet)] shrink-0" />
                <div className="min-w-0">
                  <p className="text-xs font-bold text-[var(--vybe-text)] truncate">Mood Zones</p>
                  <p className="text-[10px] text-[var(--vybe-text-muted)]">Expressive feeds</p>
                </div>
              </button>
              <button
                type="button"
                onClick={() => openModal('CREATE_CAPSULE')}
                className="flex items-center gap-2 p-2.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] text-left transition-colors cursor-pointer"
              >
                <Clock className="w-4 h-4 text-amber-400 shrink-0" />
                <div className="min-w-0">
                  <p className="text-xs font-bold text-[var(--vybe-text)] truncate">Time Capsules</p>
                  <p className="text-[10px] text-[var(--vybe-text-muted)]">Sealed memories</p>
                </div>
              </button>
            </div>
          </div>
        </aside>
      </div>
    </div>
  );
};
