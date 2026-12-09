import React, { useState, useEffect, useRef } from 'react';
import {
  Bell, Shield, Volume2, VolumeX, ChevronDown, Moon, Sun,
  RefreshCw, Feather, Home, Compass, Sparkles,
  MapPin, Users, MessageCircle, Plus, Settings, Film, LogIn, Search
} from 'lucide-react';
import { useVybe, MainTab } from '../context/VybeContext';
import { MOOD_DEFINITIONS, MoodType } from '../types';
import { isVerifiedAdminSession } from '../services/supabaseService';
import { VybeBrandMark, VybeModeSwitch } from './VybeDesignSystem';
import { VybeAvatar } from './OptimizedImage';

export const Navbar: React.FC = () => {
  const {
    currentUser, setCurrentUserMood, openModal, openAuthModal,
    hasAvailableUpdate, isPlayingAudio, currentAudioTrack,
    togglePlayAudio, themeMode, toggleThemeMode,
    isDbConnected, refreshFromDatabase,
    appMode, setAppMode,
    selectedTab, setSelectedTab,
    openReels,
    conversations, notifications
  } = useVybe();

  const [isRefreshing, setIsRefreshing] = useState(false);
  const [showMoodMenu, setShowMoodMenu] = useState(false);
  const moodMenuRef = useRef<HTMLDivElement | null>(null);

  const currentMoodConfig = currentUser?.currentMood ? MOOD_DEFINITIONS[currentUser.currentMood] : null;
  const isGrow = appMode === 'GROW';
  const totalUnread = conversations.reduce((acc, c) => acc + c.unreadCount, 0);
  const unreadNotifs = notifications.filter(n => !n.isRead).length + totalUnread;

  useEffect(() => {
    if (!showMoodMenu) return;
    const handleOutside = (e: MouseEvent) => {
      if (moodMenuRef.current && !moodMenuRef.current.contains(e.target as Node)) {
        setShowMoodMenu(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, [showMoodMenu]);

  // Hide global top bar in full-screen Reels experience on mobile/desktop so video fills screen cleanly
  if (appMode === 'SOCIAL' && selectedTab === 'REELS') {
    return null;
  }

  const socialNavItems: { tab: MainTab; label: string; icon: React.FC<{ className?: string }>; badge?: number; isReels?: boolean }[] = [
    { tab: 'FEED', label: 'Feed', icon: Home },
    { tab: 'REELS', label: 'Reels', icon: Film, isReels: true },
    { tab: 'EXPLORE', label: 'Explore', icon: Compass },
    { tab: 'COMMUNITY', label: 'Circles', icon: Users },
    { tab: 'INBOX', label: 'Messages', icon: MessageCircle, badge: totalUnread },
  ];

  return (
    <header className="sticky top-0 z-40 bg-[var(--vybe-nav-bg)] backdrop-blur-xl border-b border-[var(--vybe-border)] transition-colors">
      <div className="max-w-7xl mx-auto px-3 sm:px-5 h-14 flex items-center justify-between gap-2 sm:gap-3">
        {/* Left: Brand Mark & Social/Grow Switch */}
        <div className="flex items-center gap-2.5 sm:gap-3.5 shrink-0">
          <VybeBrandMark
            isGrow={isGrow}
            onClick={() => {
              if (isGrow) setAppMode('SOCIAL');
              setSelectedTab('FEED');
            }}
          />
          <VybeModeSwitch mode={appMode} onChange={setAppMode} compact />
        </div>

        {/* Center: Desktop Primary Navigation (hidden in Grow Coming Soon) */}
        {!isGrow && (
          <nav aria-label="Primary Navigation" className="hidden lg:flex items-center gap-1">
            {socialNavItems.map(item => {
              const Icon = item.icon;
              const isActive = selectedTab === item.tab;
              return (
                <button
                  key={item.tab}
                  type="button"
                  onClick={() => {
                    if (item.isReels) openReels();
                    else setSelectedTab(item.tab);
                  }}
                  className={`relative flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-semibold transition-colors ${
                    isActive
                      ? 'bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] font-bold'
                      : 'text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] hover:bg-[var(--vybe-elevated)]'
                  }`}
                >
                  <Icon className="w-4 h-4 shrink-0" />
                  <span>{item.label}</span>
                  {item.badge !== undefined && item.badge > 0 && (
                    <span className="ml-0.5 px-1.5 py-0.2 rounded-full bg-red-600 text-white keep-white text-[10px] font-bold leading-tight">
                      {item.badge > 9 ? '9+' : item.badge}
                    </span>
                  )}
                </button>
              );
            })}
          </nav>
        )}

        {/* Right: Utilities, Search, Notifications & Profile */}
        <div className="flex items-center gap-1.5 shrink-0">
          {!isGrow && (
            <button
              type="button"
              onClick={() => openModal('CREATE_POST')}
              className="hidden md:inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-xs font-bold hover:opacity-90 transition-opacity"
            >
              <Plus className="w-3.5 h-3.5 stroke-[2.5]" />
              <span>Create</span>
            </button>
          )}

          {!isGrow && (
            <button
              type="button"
              onClick={() => setSelectedTab('INBOX')}
              aria-label="Messages"
              title="Messages"
              data-testid="navbar_messages_button"
              className={`lg:hidden relative p-2 rounded-full border transition-colors ${
                selectedTab === 'INBOX'
                  ? 'bg-[var(--vybe-accent)] border-[var(--vybe-accent)] text-[var(--vybe-on-accent)]'
                  : 'bg-[var(--vybe-surface)] border-[var(--vybe-border)] text-[var(--vybe-text)] hover:bg-[var(--vybe-elevated)]'
              }`}
            >
              <MessageCircle className="w-4 h-4" />
              {totalUnread > 0 && (
                <span className="absolute -top-1 -right-1 min-w-[16px] h-[16px] px-1 rounded-full bg-red-600 text-white keep-white text-[9px] font-bold flex items-center justify-center ring-2 ring-black">
                  {totalUnread > 9 ? '9+' : totalUnread}
                </span>
              )}
            </button>
          )}

          {!isGrow && (
            <button
              type="button"
              onClick={() => setSelectedTab('EXPLORE')}
              aria-label="Search VYBE"
              title="Search"
              className="p-2 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text)] hover:bg-[var(--vybe-elevated)] transition-colors"
            >
              <Search className="w-4 h-4" />
            </button>
          )}

          {!isGrow && (
            <div ref={moodMenuRef} className="relative hidden md:block">
              <button
                type="button"
                onClick={() => setShowMoodMenu(!showMoodMenu)}
                title="Change current mood"
                className="flex items-center gap-1.5 px-2.5 py-1.5 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] transition-colors text-xs font-semibold text-[var(--vybe-text-secondary)]"
              >
                <Sparkles className="w-3.5 h-3.5 text-[var(--vybe-text)]" />
                <span className="text-[var(--vybe-text)] max-w-[84px] truncate">
                  {currentMoodConfig ? currentMoodConfig.title : 'Mood'}
                </span>
                <ChevronDown className="w-3.5 h-3.5 text-[var(--vybe-text-muted)]" />
              </button>

              {showMoodMenu && (
                <div className="absolute right-0 mt-2 w-64 bg-[var(--vybe-surface)] border border-[var(--vybe-border)] rounded-2xl p-2 z-50">
                  <div className="px-3 py-2 border-b border-[var(--vybe-border)] text-left">
                    <p className="text-xs font-bold text-[var(--vybe-text)]">How are you feeling?</p>
                    <p className="text-[11px] text-[var(--vybe-text-secondary)]">Updates your status & feed tone</p>
                  </div>
                  <div className="grid grid-cols-2 gap-1.5 p-1.5">
                    {(Object.keys(MOOD_DEFINITIONS) as MoodType[]).map(m => {
                      const item = MOOD_DEFINITIONS[m];
                      const isSelected = currentUser?.currentMood === m;
                      return (
                        <button
                          key={m}
                          type="button"
                          onClick={() => {
                            setCurrentUserMood(m);
                            setShowMoodMenu(false);
                          }}
                          className={`flex items-center gap-2 p-2 rounded-xl text-left text-xs transition-colors ${
                            isSelected
                              ? 'bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] font-bold'
                              : 'hover:bg-[var(--vybe-elevated)] text-[var(--vybe-text-secondary)]'
                          }`}
                        >
                          <span className="text-sm">{item.emoji}</span>
                          <span className="truncate">{item.title}</span>
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}
            </div>
          )}

          {/* Live Sync */}
          <button
            type="button"
            onClick={async () => {
              setIsRefreshing(true);
              await refreshFromDatabase();
              setTimeout(() => setIsRefreshing(false), 700);
            }}
            title={isDbConnected ? 'Synced with live Supabase' : 'Sync with Supabase'}
            className="hidden xl:flex items-center gap-1.5 px-2.5 py-1.5 rounded-full border border-[var(--vybe-border)] bg-[var(--vybe-surface)] text-xs font-semibold text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] transition-colors"
          >
            <span className={`w-1.5 h-1.5 rounded-full ${isDbConnected ? 'bg-emerald-500' : 'bg-amber-500'}`} />
            <span>{isRefreshing ? 'Syncing' : (isDbConnected ? 'Live' : 'Sync')}</span>
            <RefreshCw className={`w-3 h-3 ${isRefreshing ? 'animate-spin' : ''}`} />
          </button>

          {currentAudioTrack && (
            <button
              type="button"
              onClick={() => togglePlayAudio(currentAudioTrack)}
              title={isPlayingAudio ? 'Pause Sound' : 'Play Sound'}
              className="p-2 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text)] transition-colors"
            >
              {isPlayingAudio ? <Volume2 className="w-4 h-4" /> : <VolumeX className="w-4 h-4 text-[var(--vybe-text-muted)]" />}
            </button>
          )}

          {/* Notifications */}
          <button
            type="button"
            onClick={() => openModal('NOTIFICATIONS')}
            aria-label="Notifications"
            title="Notifications"
            className="relative p-2 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text)] hover:bg-[var(--vybe-elevated)] transition-colors"
          >
            <Bell className="w-4 h-4" />
            {(unreadNotifs > 0 || hasAvailableUpdate) && (
              <span className="absolute top-1.5 right-1.5 w-2 h-2 rounded-full bg-[var(--vybe-accent)]" />
            )}
          </button>

          {/* Theme Mode Toggle */}
          <button
            type="button"
            onClick={toggleThemeMode}
            aria-label={themeMode === 'dark' ? 'Switch to Light Mode' : 'Switch to Dark Mode'}
            title={themeMode === 'dark' ? 'Switch to Light Mode' : 'Switch to Dark Mode'}
            className="hidden sm:flex p-2 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] transition-colors"
          >
            {themeMode === 'dark' ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
          </button>

          {/* Spiritual Sanctuary */}
          <button
            type="button"
            onClick={() => openModal('SPIRITUAL_MODE')}
            aria-label="Spiritual Sanctuary"
            title="Spiritual Sanctuary"
            className="hidden md:flex p-2 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] transition-colors"
          >
            <Feather className="w-4 h-4" />
          </button>

          {/* Settings */}
          <button
            type="button"
            onClick={() => openModal('SETTINGS')}
            aria-label="Settings"
            title="Settings, Updates & App Links"
            className="relative p-2 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] transition-colors"
          >
            <Settings className="w-4 h-4" />
            {hasAvailableUpdate && (
              <span className="absolute top-1 right-1 w-2 h-2 rounded-full bg-[var(--vybe-accent)]" />
            )}
          </button>

          {isVerifiedAdminSession(currentUser) && (
            <button
              type="button"
              onClick={() => openModal('ADMIN_CONSOLE')}
              aria-label="Admin Console"
              title="Platform Admin Console"
              className="p-2 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-amber-500 transition-colors"
            >
              <Shield className="w-4 h-4" />
            </button>
          )}

          {/* Profile Avatar Shortcut or Sign In CTA */}
          {currentUser ? (
            <button
              type="button"
              onClick={() => {
                if (isGrow) setAppMode('SOCIAL');
                setSelectedTab('PROFILE');
              }}
              aria-label="Open profile"
              title={currentUser.displayName}
              data-testid="navbar_profile_button"
              className="inline-flex rounded-full overflow-hidden border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] transition-colors shrink-0"
            >
              <VybeAvatar
                src={currentUser.avatarUrl}
                name={currentUser.displayName}
                size={32}
                className="w-8 h-8"
              />
            </button>
          ) : (
            <button
              type="button"
              onClick={() => openAuthModal(undefined, 'LOGIN')}
              className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-xs font-bold hover:opacity-90 transition-opacity shrink-0"
            >
              <LogIn className="w-3.5 h-3.5" />
              <span>Sign In</span>
            </button>
          )}
        </div>
      </div>

      {/* Compact Secondary Mobile/Tablet Strip */}
      {!isGrow && (
        <div className="lg:hidden border-t border-[var(--vybe-border)] px-3 py-1.5 overflow-x-auto no-scrollbar">
          <div className="flex items-center gap-1.5 min-w-max">
            {[
              { tab: 'FEED' as MainTab, label: 'For You', icon: Home, isReels: false },
              { tab: 'REELS' as MainTab, label: 'Reels', icon: Film, isReels: true },
              { tab: 'MOOD_ZONES' as MainTab, label: 'Moods', icon: Sparkles, isReels: false },
              { tab: 'CROSSED_PATHS' as MainTab, label: 'Paths', icon: MapPin, isReels: false },
              { tab: 'COMMUNITY' as MainTab, label: 'Circles', icon: Users, isReels: false },
            ].map(item => {
              const Icon = item.icon;
              const isActive = selectedTab === item.tab;
              return (
                <button
                  key={item.tab}
                  type="button"
                  onClick={() => {
                    if (item.isReels) openReels();
                    else setSelectedTab(item.tab);
                  }}
                  className={`flex items-center gap-1.5 px-3 py-1 rounded-full text-[11px] font-semibold whitespace-nowrap transition-colors ${
                    isActive
                      ? 'bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] font-bold'
                      : 'bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)]'
                  }`}
                >
                  <Icon className="w-3.5 h-3.5" />
                  <span>{item.label}</span>
                </button>
              );
            })}
          </div>
        </div>
      )}
    </header>
  );
};
