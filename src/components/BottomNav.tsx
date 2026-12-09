import React, { useState, useEffect, useRef, useCallback } from 'react';
import { Home, Film, Send, Search, User as UserIcon, ArrowLeft } from 'lucide-react';
import { useVybe, MainTab } from '../context/VybeContext';

export const BottomNav: React.FC = () => {
  const {
    appMode,
    setAppMode,
    selectedTab,
    setSelectedTab,
    conversations,
    currentUser
  } = useVybe();

  const totalUnread = conversations.reduce((acc, c) => acc + c.unreadCount, 0);

  // Inactivity timeout: 20 seconds (configurable between 15 and 30 seconds)
  const INACTIVITY_TIMEOUT_MS = 20000;
  const [isCollapsed, setIsCollapsed] = useState(false);
  const timerRef = useRef<NodeJS.Timeout | null>(null);

  const resetTimer = useCallback(() => {
    if (timerRef.current) {
      clearTimeout(timerRef.current);
    }
    timerRef.current = setTimeout(() => {
      setIsCollapsed(true);
    }, INACTIVITY_TIMEOUT_MS);
  }, []);

  // Monitor user activity to reset 20s auto-hide timer when expanded
  useEffect(() => {
    resetTimer();

    const handleActivity = () => {
      // Only keep timer fresh while expanded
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

  const handleSelectTab = (tab: MainTab) => {
    setSelectedTab(tab);
    resetTimer();
  };

  if (appMode === 'GROW') {
    return (
      <nav
        aria-label="Mobile Grow Navigation"
        className="fixed bottom-6 inset-x-0 z-40 flex justify-center px-4 pointer-events-none"
      >
        <div className="pointer-events-auto bg-[#0F0F0F]/95 backdrop-blur-xl border border-[#262626] rounded-full px-5 py-2.5 shadow-2xl flex items-center gap-4">
          <span className="text-[11px] font-bold tracking-wider uppercase text-white/70">
            VYBE Grow · Coming Soon
          </span>
          <button
            type="button"
            onClick={() => {
              setAppMode('SOCIAL');
              handleSelectTab('FEED');
            }}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-white text-black font-bold text-xs shadow hover:opacity-90 transition-opacity"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            <span>Social</span>
          </button>
        </div>
      </nav>
    );
  }

  // 5 navigation tabs: Home, Reels, Send, Search, Profile
  const navTabs: { tab: MainTab; label: string; icon: React.FC<{ className?: string }> }[] = [
    { tab: 'FEED', label: 'Home', icon: Home },
    { tab: 'REELS', label: 'Reels', icon: Film },
    { tab: 'INBOX', label: 'Send', icon: Send },
    { tab: 'EXPLORE', label: 'Search', icon: Search },
    { tab: 'PROFILE', label: 'Profile', icon: UserIcon }
  ];

  // Helper to render active icon in collapsed dot
  const renderActiveIcon = () => {
    if (selectedTab === 'PROFILE') {
      if (currentUser?.avatarUrl) {
        return (
          <img
            src={currentUser.avatarUrl}
            alt="Profile"
            className="w-7 h-7 rounded-full object-cover border border-white/60"
          />
        );
      }
      return <UserIcon className="w-6 h-6 text-white" />;
    }
    if (selectedTab === 'FEED') return <Home className="w-6 h-6 text-white" />;
    if (selectedTab === 'REELS') return <Film className="w-6 h-6 text-white" />;
    if (selectedTab === 'INBOX') return <Send className="w-5 h-5 text-white" />;
    if (selectedTab === 'EXPLORE') return <Search className="w-6 h-6 text-white" />;
    return <Home className="w-6 h-6 text-white" />;
  };

  return (
    <div
      data-testid="main_bottom_nav"
      className="fixed z-50 pointer-events-none transition-all duration-500 ease-[cubic-bezier(0.34,1.56,0.64,1)]"
      style={{
        bottom: 'calc(1.25rem + env(safe-area-inset-bottom, 0px))',
        left: isCollapsed ? '1.25rem' : '50%',
        transform: isCollapsed ? 'translateX(0)' : 'translateX(-50%)'
      }}
    >
      {isCollapsed ? (
        /* Collapsed state: Small circular floating dot attached to left edge */
        <button
          type="button"
          onClick={handleExpand}
          data-testid="floating_nav_dot"
          aria-label="Expand navigation"
          title="Tap to expand navigation"
          className="pointer-events-auto relative w-[52px] h-[52px] rounded-full bg-[#0F0F0F] border border-[#262626] shadow-2xl shadow-black flex items-center justify-center active:scale-90 hover:scale-105 transition-transform group cursor-pointer"
        >
          {renderActiveIcon()}
          {/* Subtle active glow dot at the bottom of the collapsed button */}
          <span className="absolute bottom-1.5 w-1.5 h-1.5 rounded-full bg-white/80 ring-2 ring-black" />
          {/* Unread badge if messages exist */}
          {totalUnread > 0 && selectedTab !== 'INBOX' && (
            <span className="absolute -top-1 -right-1 w-3.5 h-3.5 rounded-full bg-[#E50914] border-2 border-black" />
          )}
        </button>
      ) : (
        /* Expanded state: Floating dark capsule pill with 5 navigation items */
        <nav
          aria-label="Main Navigation"
          className="pointer-events-auto flex items-center justify-between w-[336px] max-w-[calc(100vw-2rem)] h-[54px] px-2 rounded-full bg-[#0F0F0F]/95 backdrop-blur-xl border border-[#262626] shadow-2xl shadow-black transition-all"
        >
          {navTabs.map((item, idx) => {
            const Icon = item.icon;
            const isSelected = selectedTab === item.tab;
            const isProfile = item.tab === 'PROFILE';

            return (
              <button
                key={item.tab}
                type="button"
                onClick={() => handleSelectTab(item.tab)}
                data-testid={`nav_tab_${item.tab.toLowerCase()}`}
                aria-label={item.label}
                title={item.label}
                style={{
                  animationDelay: `${idx * 40}ms`
                }}
                className={`relative flex items-center justify-center w-11 h-11 rounded-full transition-all duration-200 active:scale-95 ${
                  isSelected
                    ? 'bg-[#262626] text-white shadow-inner'
                    : 'text-white/60 hover:text-white hover:bg-white/5'
                }`}
              >
                {isProfile ? (
                  currentUser?.avatarUrl ? (
                    <img
                      src={currentUser.avatarUrl}
                      alt={item.label}
                      className={`w-7 h-7 rounded-full object-cover transition-all ${
                        isSelected
                          ? 'border-[1.5px] border-white'
                          : 'border border-white/25 opacity-70'
                      }`}
                    />
                  ) : (
                    <Icon className="w-[22px] h-[22px]" />
                  )
                ) : (
                  <Icon className="w-[22px] h-[22px]" />
                )}

                {/* Send unread badge */}
                {item.tab === 'INBOX' && totalUnread > 0 && (
                  <span className="absolute top-1 right-1 min-w-[15px] h-[15px] px-1 rounded-full bg-[#E50914] text-white text-[9px] font-bold flex items-center justify-center ring-2 ring-[#0F0F0F]">
                    {totalUnread > 9 ? '9+' : totalUnread}
                  </span>
                )}
              </button>
            );
          })}
        </nav>
      )}
    </div>
  );
};
