import React, { useState, useEffect, useRef, useCallback } from 'react';
import { ArrowLeft } from 'lucide-react';
import { useVybe } from '../context/VybeContext';
import {
  VybeFeedIcon,
  VybeExploreIcon,
  VybeInboxIcon,
  VybeReelsIcon,
  VybeLogoMark
} from './VybeIcons';

export const BottomNav: React.FC = () => {
  const {
    appMode,
    setAppMode,
    selectedTab,
    setSelectedTab,
    openModal,
    openReels,
    conversations
  } = useVybe();

  const totalUnread = conversations.reduce((acc, c) => acc + (c.unreadCount || 0), 0);

  // Inactivity timeout: 20 seconds
  const INACTIVITY_TIMEOUT_MS = 20000;
  const [isCollapsed, setIsCollapsed] = useState(false);
  const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const resetTimer = useCallback(() => {
    if (timerRef.current) {
      clearTimeout(timerRef.current);
    }
    timerRef.current = setTimeout(() => {
      setIsCollapsed(true);
    }, INACTIVITY_TIMEOUT_MS);
  }, []);

  useEffect(() => {
    resetTimer();
    const handleActivity = () => {
      if (!isCollapsed) {
        resetTimer();
      }
    };
    window.addEventListener('pointerdown', handleActivity, { passive: true });
    window.addEventListener('touchstart', handleActivity, { passive: true });
    window.addEventListener('keydown', handleActivity, { passive: true });

    return () => {
      if (timerRef.current) {
        clearTimeout(timerRef.current);
      }
      window.removeEventListener('pointerdown', handleActivity);
      window.removeEventListener('touchstart', handleActivity);
      window.removeEventListener('keydown', handleActivity);
    };
  }, [isCollapsed, resetTimer]);

  const handleExpand = () => {
    setIsCollapsed(false);
    resetTimer();
  };

  if (appMode === 'GROW') {
    return (
      <nav
        aria-label="Mobile Grow Navigation"
        className="fixed bottom-6 inset-x-0 z-40 flex justify-center px-4 pointer-events-none"
      >
        <div className="pointer-events-auto bg-[var(--vybe-surface)] backdrop-blur-xl border border-[var(--vybe-border)] rounded-full px-5 py-2.5 shadow-2xl flex items-center gap-4">
          <span className="text-[11px] font-bold tracking-wider uppercase text-[var(--vybe-text-secondary)]">
            VYBE Grow by NR NEXT
          </span>
          <button
            type="button"
            onClick={() => {
              setAppMode('SOCIAL');
              setSelectedTab('FEED');
              resetTimer();
            }}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] font-bold text-xs shadow hover:opacity-90 transition-opacity"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            <span>Social</span>
          </button>
        </div>
      </nav>
    );
  }

  // Canonical 5 destinations: 1. Feed, 2. Explore, 3. Share (center V medallion), 4. Inbox, 5. Reels
  const renderActiveCollapsedIcon = () => {
    if (selectedTab === 'EXPLORE') return <VybeExploreIcon size={21} active className="text-[var(--vybe-active-violet)]" />;
    if (selectedTab === 'INBOX') return <VybeInboxIcon size={21} active className="text-[var(--vybe-active-violet)]" />;
    if (selectedTab === 'REELS') return <VybeReelsIcon size={21} active className="text-[var(--vybe-active-violet)]" />;
    return <VybeFeedIcon size={21} active className="text-[var(--vybe-active-violet)]" />;
  };

  return (
    <div
      data-testid="main_bottom_nav"
      className="fixed z-50 pointer-events-none transition-all duration-500 ease-[cubic-bezier(0.34,1.56,0.64,1)]"
      style={{
        bottom: 'calc(1rem + env(safe-area-inset-bottom, 0px))',
        left: isCollapsed ? '1.1rem' : '50%',
        transform: isCollapsed ? 'translateX(0)' : 'translateX(-50%)'
      }}
    >
      {isCollapsed ? (
        <button
          type="button"
          onClick={handleExpand}
          data-testid="floating_nav_dot"
          aria-label="Expand navigation"
          title="Tap to expand navigation"
          className="pointer-events-auto relative w-[54px] h-[54px] rounded-full bg-[var(--vybe-nav-pill-bg)] border border-[var(--vybe-nav-pill-border)] shadow-xl flex items-center justify-center active:scale-90 hover:scale-105 transition-transform cursor-pointer"
        >
          {renderActiveCollapsedIcon()}
          <span className="absolute bottom-1.5 w-3.5 h-[2.5px] rounded-full bg-[var(--vybe-active-violet)]" />
          {totalUnread > 0 && selectedTab !== 'INBOX' && (
            <span className="absolute top-1.5 right-1.5 w-2.5 h-2.5 rounded-full bg-red-500 ring-2 ring-[var(--vybe-nav-pill-bg)]" />
          )}
        </button>
      ) : (
        <nav
          aria-label="Main Navigation"
          className="pointer-events-auto relative flex items-center justify-between w-[388px] max-w-[calc(100vw-1.5rem)] h-[64px] px-2 rounded-full bg-[var(--vybe-nav-pill-bg)]/98 backdrop-blur-xl border border-[var(--vybe-nav-pill-border)] shadow-[0_12px_34px_rgba(15,23,42,0.16)] transition-all"
        >
          {/* 1. Feed */}
          <button
            type="button"
            onClick={() => {
              setSelectedTab('FEED');
              resetTimer();
            }}
            data-testid="nav_tab_home"
            aria-label="Feed"
            aria-current={selectedTab === 'FEED' ? 'page' : undefined}
            className="relative flex-1 flex flex-col items-center justify-center min-w-[48px] min-h-[48px] h-full rounded-2xl transition-all duration-150 active:scale-95 cursor-pointer"
          >
            <VybeFeedIcon
              size={20}
              active={selectedTab === 'FEED'}
              className={selectedTab === 'FEED' ? 'text-[var(--vybe-active-violet)]' : 'text-[var(--vybe-text)]'}
            />
            <span
              className={`mt-1 text-[10px] leading-none tracking-tight ${
                selectedTab === 'FEED'
                  ? 'font-bold text-[var(--vybe-active-violet)] dark:text-white'
                  : 'font-medium text-[var(--vybe-text-secondary)]'
              }`}
            >
              Feed
            </span>
            {selectedTab === 'FEED' && (
              <span className="mt-1 w-6 h-[2.5px] rounded-full bg-gradient-to-r from-[var(--vybe-active-violet-deep)] to-[var(--vybe-active-violet)]" />
            )}
          </button>

          <span aria-hidden="true" className="w-px h-7 bg-[var(--vybe-nav-divider)] shrink-0" />

          {/* 2. Explore */}
          <button
            type="button"
            onClick={() => {
              setSelectedTab('EXPLORE');
              resetTimer();
            }}
            data-testid="nav_tab_explore"
            aria-label="Explore"
            aria-current={selectedTab === 'EXPLORE' ? 'page' : undefined}
            className="relative flex-1 flex flex-col items-center justify-center min-w-[48px] min-h-[48px] h-full rounded-2xl transition-all duration-150 active:scale-95 cursor-pointer"
          >
            <VybeExploreIcon
              size={20}
              active={selectedTab === 'EXPLORE'}
              className={selectedTab === 'EXPLORE' ? 'text-[var(--vybe-active-violet)]' : 'text-[var(--vybe-text)]'}
            />
            <span
              className={`mt-1 text-[10px] leading-none tracking-tight ${
                selectedTab === 'EXPLORE'
                  ? 'font-bold text-[var(--vybe-active-violet)] dark:text-white'
                  : 'font-medium text-[var(--vybe-text-secondary)]'
              }`}
            >
              Explore
            </span>
            {selectedTab === 'EXPLORE' && (
              <span className="mt-1 w-6 h-[2.5px] rounded-full bg-gradient-to-r from-[var(--vybe-active-violet-deep)] to-[var(--vybe-active-violet)]" />
            )}
          </button>

          <span aria-hidden="true" className="w-px h-7 bg-[var(--vybe-nav-divider)] shrink-0" />

          {/* 3. Share (Central elevated dark medallion housing original VYBE gradient V logo) */}
          <div className="flex-1 flex items-center justify-center min-w-[54px]">
            <button
              type="button"
              onClick={() => {
                openModal('CREATE_POST');
                resetTimer();
              }}
              data-testid="nav_tab_create"
              aria-label="Share"
              title="Share"
              className="relative -translate-y-2 w-[54px] h-[54px] rounded-full p-[2px] bg-gradient-to-tr from-[#00D4FF]/60 via-[#5B4BFF]/85 to-[#D946EF]/60 shadow-[0_8px_22px_rgba(91,75,255,0.35)] hover:scale-105 active:scale-95 transition-transform cursor-pointer"
            >
              <span className="w-full h-full rounded-full bg-[#0A0B14] border border-white/15 flex items-center justify-center">
                <VybeLogoMark size={26} alt="Share" />
              </span>
            </button>
          </div>

          <span aria-hidden="true" className="w-px h-7 bg-[var(--vybe-nav-divider)] shrink-0" />

          {/* 4. Inbox */}
          <button
            type="button"
            onClick={() => {
              setSelectedTab('INBOX');
              resetTimer();
            }}
            data-testid="nav_tab_inbox"
            aria-label="Inbox"
            aria-current={selectedTab === 'INBOX' ? 'page' : undefined}
            className="relative flex-1 flex flex-col items-center justify-center min-w-[48px] min-h-[48px] h-full rounded-2xl transition-all duration-150 active:scale-95 cursor-pointer"
          >
            <div className="relative flex items-center justify-center">
              <VybeInboxIcon
                size={20}
                active={selectedTab === 'INBOX'}
                className={selectedTab === 'INBOX' ? 'text-[var(--vybe-active-violet)]' : 'text-[var(--vybe-text)]'}
              />
              {totalUnread > 0 && (
                <span className="absolute -top-0.5 -right-1 w-2 h-2 rounded-full bg-[#EF4444] ring-2 ring-[var(--vybe-nav-pill-bg)]" />
              )}
            </div>
            <span
              className={`mt-1 text-[10px] leading-none tracking-tight ${
                selectedTab === 'INBOX'
                  ? 'font-bold text-[var(--vybe-active-violet)] dark:text-white'
                  : 'font-medium text-[var(--vybe-text-secondary)]'
              }`}
            >
              Inbox
            </span>
            {selectedTab === 'INBOX' && (
              <span className="mt-1 w-6 h-[2.5px] rounded-full bg-gradient-to-r from-[var(--vybe-active-violet-deep)] to-[var(--vybe-active-violet)]" />
            )}
          </button>

          <span aria-hidden="true" className="w-px h-7 bg-[var(--vybe-nav-divider)] shrink-0" />

          {/* 5. Reels */}
          <button
            type="button"
            onClick={() => {
              openReels();
              resetTimer();
            }}
            data-testid="nav_tab_vybe"
            aria-label="Reels"
            aria-current={selectedTab === 'REELS' ? 'page' : undefined}
            className="relative flex-1 flex flex-col items-center justify-center min-w-[48px] min-h-[48px] h-full rounded-2xl transition-all duration-150 active:scale-95 cursor-pointer"
          >
            <VybeReelsIcon
              size={20}
              active={selectedTab === 'REELS'}
              className={selectedTab === 'REELS' ? 'text-[var(--vybe-active-violet)]' : 'text-[var(--vybe-text)]'}
            />
            <span
              className={`mt-1 text-[10px] leading-none tracking-tight ${
                selectedTab === 'REELS'
                  ? 'font-bold text-[var(--vybe-active-violet)] dark:text-white'
                  : 'font-medium text-[var(--vybe-text-secondary)]'
              }`}
            >
              Reels
            </span>
            {selectedTab === 'REELS' && (
              <span className="mt-1 w-6 h-[2.5px] rounded-full bg-gradient-to-r from-[var(--vybe-active-violet-deep)] to-[var(--vybe-active-violet)]" />
            )}
          </button>
        </nav>
      )}
    </div>
  );
};
