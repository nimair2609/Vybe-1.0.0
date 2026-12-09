import React, { useState, useEffect, useRef, useCallback } from 'react';
import { Home, Search, Plus, Film, ArrowLeft } from 'lucide-react';
import { useVybe } from '../context/VybeContext';

export const BottomNav: React.FC = () => {
  const {
    appMode,
    setAppMode,
    selectedTab,
    setSelectedTab,
    openModal,
    openReels,
  } = useVybe();

  // Inactivity timeout: 20 seconds (configurable between 15 and 30 seconds)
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

  // Monitor user activity to reset 20s auto-hide timer when expanded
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
        <div className="pointer-events-auto bg-[#0F0F0F]/95 backdrop-blur-xl border border-[#262626] rounded-full px-5 py-2.5 shadow-2xl flex items-center gap-4">
          <span className="text-[11px] font-bold tracking-wider uppercase text-white/70">
            VYBE Grow · Coming Soon
          </span>
          <button
            type="button"
            onClick={() => {
              setAppMode('SOCIAL');
              setSelectedTab('FEED');
              resetTimer();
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

  // Exact 4 Social navigation items: Home, Explore, Create Post, Vybes
  // Profile lives in the top bar; Messages/Inbox is 1-tap from Feed & Top Bar.
  const navItems: {
    id: string;
    label: string;
    icon: React.FC<{ className?: string }>;
    isSelected: boolean;
    onClick: () => void;
  }[] = [
    {
      id: 'feed',
      label: 'Home',
      icon: Home,
      isSelected: selectedTab === 'FEED',
      onClick: () => {
        setSelectedTab('FEED');
        resetTimer();
      },
    },
    {
      id: 'explore',
      label: 'Explore',
      icon: Search,
      isSelected: selectedTab === 'EXPLORE',
      onClick: () => {
        setSelectedTab('EXPLORE');
        resetTimer();
      },
    },
    {
      id: 'create',
      label: 'Create Post',
      icon: Plus,
      isSelected: false,
      onClick: () => {
        openModal('CREATE_POST');
        resetTimer();
      },
    },
    {
      id: 'vybes',
      label: 'Vybes',
      icon: Film,
      isSelected: selectedTab === 'REELS',
      onClick: () => {
        openReels();
        resetTimer();
      },
    },
  ];

  const renderActiveIcon = () => {
    if (selectedTab === 'EXPLORE') return <Search className="w-6 h-6 text-white" />;
    if (selectedTab === 'REELS') return <Film className="w-6 h-6 text-white" />;
    return <Home className="w-6 h-6 text-white" />;
  };

  return (
    <div
      data-testid="main_bottom_nav"
      className="fixed z-50 pointer-events-none transition-all duration-500 ease-[cubic-bezier(0.34,1.56,0.64,1)]"
      style={{
        bottom: 'calc(1.25rem + env(safe-area-inset-bottom, 0px))',
        left: isCollapsed ? '1.25rem' : '50%',
        transform: isCollapsed ? 'translateX(0)' : 'translateX(-50%)',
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
          className="pointer-events-auto relative w-[56px] h-[56px] rounded-full bg-[#121212] border border-[#262626] shadow-2xl shadow-black flex items-center justify-center active:scale-90 hover:scale-105 transition-transform cursor-pointer"
        >
          {renderActiveIcon()}
          <span className="absolute bottom-1.5 w-1.5 h-1.5 rounded-full bg-white/80 ring-2 ring-black" />
        </button>
      ) : (
        /* Expanded state: Floating dark capsule pill with 4 navigation items */
        <nav
          aria-label="Main Navigation"
          className="pointer-events-auto flex items-center justify-between w-[296px] max-w-[calc(100vw-2rem)] h-[56px] px-2.5 rounded-full bg-[#121212]/95 backdrop-blur-xl border border-[#262626] shadow-2xl shadow-black transition-all"
        >
          {navItems.map((item, idx) => {
            const Icon = item.icon;
            return (
              <button
                key={item.id}
                type="button"
                onClick={item.onClick}
                data-testid={`nav_tab_${item.id}`}
                aria-label={item.label}
                title={item.label}
                style={{
                  animationDelay: `${idx * 40}ms`,
                }}
                className={`relative flex items-center justify-center w-12 h-12 min-w-[48px] min-h-[48px] rounded-full transition-all duration-200 active:scale-95 ${
                  item.isSelected
                    ? 'bg-[#262626] text-white shadow-inner'
                    : 'text-white/70 hover:text-white hover:bg-white/5'
                }`}
              >
                <Icon className="w-[22px] h-[22px]" />
              </button>
            );
          })}
        </nav>
      )}
    </div>
  );
};
