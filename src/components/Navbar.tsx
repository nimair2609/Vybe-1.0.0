import React, { useState, useEffect, useRef } from 'react';
import {
  Shield, Volume2, VolumeX, Moon, Sun,
  Feather, Settings, LogIn, Search, Sparkles, ChevronDown
} from 'lucide-react';
import { useVybe } from '../context/VybeContext';
import { MOOD_DEFINITIONS, MoodType } from '../types';
import { isVerifiedAdminSession } from '../services/supabaseService';
import { VybeBrandMark, VybeModeSwitch } from './VybeDesignSystem';
import { VybeAvatar } from './OptimizedImage';
import { VybeNotificationBell } from './VybeNotificationBell';

export const Navbar: React.FC = () => {
  const {
    currentUser, setCurrentUserMood, openModal, openAuthModal,
    hasAvailableUpdate, isPlayingAudio, currentAudioTrack,
    togglePlayAudio, themeMode, toggleThemeMode,
    appMode, setAppMode,
    selectedTab, setSelectedTab,
    conversations, notifications,
    platformConfig
  } = useVybe();

  React.useEffect(() => {
    if (!platformConfig.growEnabled && appMode === 'GROW') {
      setAppMode('SOCIAL');
    }
  }, [platformConfig.growEnabled, appMode, setAppMode]);

  const [showMoodMenu, setShowMoodMenu] = useState(false);
  const moodMenuRef = useRef<HTMLDivElement | null>(null);

  const currentMoodConfig = currentUser?.currentMood ? MOOD_DEFINITIONS[currentUser.currentMood] : null;
  const isGrow = appMode === 'GROW';
  const totalUnread = conversations.reduce((acc, c) => acc + (c.unreadCount || 0), 0);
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

  return (
    <header className="sticky top-0 z-40 bg-[var(--vybe-nav-bg)] backdrop-blur-xl border-b border-[var(--vybe-border)] transition-colors">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 h-14 flex items-center justify-between gap-2 sm:gap-4">
        {/* Left: Brand Mark */}
        <div className="flex items-center shrink-0">
          <VybeBrandMark
            isGrow={isGrow}
            onClick={() => {
              if (isGrow) setAppMode('SOCIAL');
              setSelectedTab('FEED');
            }}
          />
        </div>

        {/* Center: Mode Switch (Social / Grow) matching Android VybeModeSwitch */}
        {platformConfig.growEnabled && (
          <div className="flex items-center justify-center">
            <VybeModeSwitch mode={appMode} onChange={setAppMode} compact />
          </div>
        )}

        {/* Right: Search, Notifications Bell & Profile Avatar (+ subtle desktop utilities) */}
        <div className="flex items-center gap-1.5 sm:gap-2 shrink-0">
          {/* Mood status pill (desktop only) */}
          {!isGrow && (
            <div ref={moodMenuRef} className="relative hidden xl:block">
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
                <div className="absolute right-0 mt-2 w-64 bg-[var(--vybe-surface)] border border-[var(--vybe-border)] rounded-2xl p-2 z-50 shadow-xl">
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

          {/* Audio track control if active */}
          {currentAudioTrack && (
            <button
              type="button"
              onClick={() => togglePlayAudio(currentAudioTrack)}
              title={isPlayingAudio ? 'Pause Sound' : 'Play Sound'}
              className="w-9 h-9 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text)] flex items-center justify-center transition-colors"
            >
              {isPlayingAudio ? <Volume2 className="w-4 h-4" /> : <VolumeX className="w-4 h-4 text-[var(--vybe-text-muted)]" />}
            </button>
          )}

          {/* Spiritual Sanctuary (desktop only) */}
          {platformConfig.spiritualModeEnabled && (
            <button
              type="button"
              onClick={() => openModal('SPIRITUAL_MODE')}
              aria-label="Spiritual Sanctuary"
              title="Spiritual Sanctuary"
              className="hidden md:flex w-9 h-9 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] items-center justify-center transition-colors"
            >
              <Feather className="w-4 h-4" />
            </button>
          )}

          {/* Theme Mode Toggle (desktop only) */}
          <button
            type="button"
            onClick={toggleThemeMode}
            aria-label={themeMode === 'dark' ? 'Switch to Light Mode' : 'Switch to Dark Mode'}
            title={themeMode === 'dark' ? 'Switch to Light Mode' : 'Switch to Dark Mode'}
            className="hidden sm:flex w-9 h-9 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] items-center justify-center transition-colors"
          >
            {themeMode === 'dark' ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
          </button>

          {/* Settings */}
          <button
            type="button"
            onClick={() => openModal('SETTINGS')}
            aria-label="Settings"
            title="Settings"
            className="relative hidden sm:flex w-9 h-9 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] items-center justify-center transition-colors"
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
              className="w-9 h-9 rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-amber-500 flex items-center justify-center transition-colors"
            >
              <Shield className="w-4 h-4" />
            </button>
          )}

          {/* Search Button (Android Parity: 36px circular button) */}
          {!isGrow && (
            <button
              type="button"
              onClick={() => setSelectedTab('EXPLORE')}
              aria-label="Search VYBE"
              title="Search"
              data-testid="workspace_search_button"
              className="w-9 h-9 min-w-[36px] min-h-[36px] rounded-full bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-[var(--vybe-text)] hover:border-[var(--vybe-text-secondary)] flex items-center justify-center transition-colors"
            >
              <Search className="w-4 h-4 stroke-[2]" />
            </button>
          )}

          {/* Notification Bell Button (Android Parity: 38px circular elevated with animation & badge) */}
          <VybeNotificationBell
            unreadCount={unreadNotifs}
            onClick={() => openModal('NOTIFICATIONS')}
            testId="workspace_notifications_button"
          />

          {/* Profile Avatar / Sign In CTA */}
          {currentUser ? (
            <button
              type="button"
              onClick={() => {
                if (isGrow) setAppMode('SOCIAL');
                setSelectedTab('PROFILE');
              }}
              aria-label="Open profile"
              title={currentUser.displayName}
              data-testid="workspace_profile_button navbar_profile_button"
              className="w-11 h-11 min-w-[44px] min-h-[44px] rounded-full flex items-center justify-center cursor-pointer transition-transform active:scale-95 shrink-0"
            >
              <div className="w-[34px] h-[34px] rounded-full overflow-hidden border border-[var(--vybe-border)] hover:border-[var(--vybe-text-secondary)] transition-colors">
                <VybeAvatar
                  src={currentUser.avatarUrl}
                  name={currentUser.displayName}
                  size={34}
                  className="w-full h-full object-cover"
                />
              </div>
            </button>
          ) : (
            <button
              type="button"
              onClick={() => openAuthModal(undefined, 'LOGIN')}
              data-testid="workspace_profile_button navbar_profile_button"
              className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-xs font-bold hover:opacity-90 transition-opacity shrink-0"
            >
              <LogIn className="w-3.5 h-3.5" />
              <span>Sign In</span>
            </button>
          )}
        </div>
      </div>
    </header>
  );
};
