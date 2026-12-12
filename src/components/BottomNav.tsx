import React, { useState, useEffect, useRef, useCallback } from 'react';
import { Home, Compass, Plus, Film, MessageCircle, ArrowLeft } from 'lucide-react';
import { useVybe, MainTab } from '../context/VybeContext';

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

  // Exact 5 destinations: HOME, EXPLORE, CREATE, VYBE, INBOX
  const navItems: {
    id: string;
    label: string;
    icon: React.FC<{ className?: string }>;
    isSelected: boolean;
    badge?: number;
    onClick: () => void;
  }[] = [
    {
      id: 'home',
      label: 'Home',
      icon: Home,
      isSelected: selectedTab === 'FEED',
      onClick: () => {
        setSelectedTab('FEED');
        resetTimer();
      }
    },
    {
      id: 'explore',
      label: 'Explore',
      icon: Compass,
      isSelected: selectedTab === 'EXPLORE',
      onClick: () => {
        setSelectedTab('EXPLORE');
        resetTimer();
      }
    },
    {
      id: 'create',
      label: 'Create',
      icon: Plus,
      isSelected: false,
      onClick: () => {
        openModal('CREATE_POST');
        resetTimer();
      }
    },
    {
      id: 'vybe',
      label: 'Vybe',
      icon: Film,
      isSelected: selectedTab === 'REELS',
      onClick: () => {
        openReels();
        resetTimer();
      }
    },
    {
      id: 'inbox',
      label: 'Inbox',
      icon: MessageCircle,
      isSelected: selectedTab === 'INBOX',
      badge: totalUnread,
      onClick: () => {
        setSelectedTab('INBOX');
        resetTimer();
      }
    }
  ];

  const renderActiveIcon = () => {
    if (selectedTab === 'EXPLORE') return <Compass className="w-5 h-5 text-white" />;
    if (selectedTab === 'REELS') return <Film className="w-5 h-5 text-white" />;
    if (selectedTab === 'INBOX') return <MessageCircle className="w-5 h-5 text-white" />;
    return <Home className="w-5 h-5 text-white" />;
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
        <button
          type="button"
          onClick={handleExpand}
          data-testid="floating_nav_dot"
          aria-label="Expand navigation"
          title="Tap to expand navigation"
          className="pointer-events-auto relative w-[52px] h-[52px] rounded-full bg-[var(--vybe-surface)] border border-[var(--vybe-border)] shadow-2xl shadow-black flex items-center justify-center active:scale-90 hover:scale-105 transition-transform cursor-pointer"
        >
          {renderActiveIcon()}
          <span className="absolute bottom-1.5 w-1.5 h-1.5 rounded-full bg-[var(--vybe-text)] ring-2 ring-black" />
          {totalUnread > 0 && selectedTab !== 'INBOX' && (
            <span className="absolute -top-1 -right-1 w-3.5 h-3.5 rounded-full bg-red-600 border-2 border-black" />
          )}
        </button>
      ) : (
        <nav
          aria-label="Main Navigation"
          className="pointer-events-auto flex items-center justify-between w-[350px] max-w-[calc(100vw-2rem)] h-[56px] px-2 rounded-full bg-[var(--vybe-surface)]/95 backdrop-blur-xl border border-[var(--vybe-border)] shadow-2xl shadow-black transition-all"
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
                style={{ animationDelay: `${idx * 40}ms` }}
                className={`relative flex items-center justify-center w-11 h-11 min-w-[48px] min-h-[48px] rounded-full transition-all duration-200 active:scale-95 ${
                  item.isSelected
                    ? 'bg-[var(--vybe-elevated)] text-[var(--vybe-text)] shadow-inner font-bold'
                    : 'text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] hover:bg-[var(--vybe-elevated)]/50'
                }`}
              >
                <Icon className="w-[20px] h-[20px]" />
                {item.badge !== undefined && item.badge > 0 && (
                  <span className="absolute top-1 right-1 min-w-[15px] h-[15px] px-1 rounded-full bg-red-600 text-white text-[9px] font-bold flex items-center justify-center ring-2 ring-[var(--vybe-surface)]">
                    {item.badge > 9 ? '9+' : item.badge}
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
