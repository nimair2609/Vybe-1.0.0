import React from 'react';
import { Home, Search, MessageCircle, User, Plus, ArrowLeft, Film } from 'lucide-react';
import { useVybe, MainTab } from '../context/VybeContext';

export const BottomNav: React.FC = () => {
  const {
    appMode,
    setAppMode,
    selectedTab,
    setSelectedTab,
    openModal,
    conversations
  } = useVybe();

  const totalUnread = conversations.reduce((acc, c) => acc + c.unreadCount, 0);

  // When Reels full-screen player is active on Web, hide bottom bar to preserve edge-to-edge video
  if (appMode === 'SOCIAL' && selectedTab === 'REELS') {
    return null;
  }

  if (appMode === 'GROW') {
    return (
      <nav
        aria-label="Mobile Grow Navigation"
        className="lg:hidden fixed bottom-0 inset-x-0 z-40 bg-[var(--vybe-nav-bg)] backdrop-blur-xl border-t border-[var(--vybe-border)] py-2 px-4 pb-[calc(0.5rem+env(safe-area-inset-bottom))]"
      >
        <div className="max-w-xl mx-auto flex items-center justify-between">
          <span className="text-[11px] font-semibold tracking-wider uppercase text-[var(--vybe-text-secondary)]">
            VYBE Grow · Coming Soon
          </span>
          <button
            type="button"
            onClick={() => {
              setAppMode('SOCIAL');
              setSelectedTab('FEED');
            }}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-full bg-[var(--vybe-accent)] text-white keep-white text-xs font-bold"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            <span>Back to Social</span>
          </button>
        </div>
      </nav>
    );
  }

  const socialLeft: { tab: MainTab; label: string; icon: React.FC<{ className?: string }> }[] = [
    { tab: 'FEED', label: 'Home', icon: Home },
    { tab: 'EXPLORE', label: 'Search', icon: Search },
    { tab: 'REELS', label: 'Reels', icon: Film },
  ];

  const socialRight: { tab: MainTab; label: string; icon: React.FC<{ className?: string }> }[] = [
    { tab: 'INBOX', label: 'Message', icon: MessageCircle },
    { tab: 'PROFILE', label: 'Profile', icon: User },
  ];

  const renderSocialBtn = (item: { tab: MainTab; label: string; icon: React.FC<{ className?: string }> }) => {
    const Icon = item.icon;
    const isSelected = selectedTab === item.tab;
    return (
      <button
        key={item.tab}
        type="button"
        onClick={() => setSelectedTab(item.tab)}
        className={`flex flex-col items-center justify-center min-w-[56px] min-h-[48px] py-1 px-2 transition-colors ${
          isSelected
            ? 'text-[var(--vybe-text)]'
            : 'text-[var(--vybe-text-muted)] hover:text-[var(--vybe-text-secondary)]'
        }`}
      >
        <div className="relative">
          <Icon className="w-[21px] h-[21px]" />
          {item.tab === 'INBOX' && totalUnread > 0 && (
            <span className="absolute -top-1.5 -right-2 px-1.5 py-0.2 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-[9px] font-bold leading-tight">
              {totalUnread > 9 ? '9+' : totalUnread}
            </span>
          )}
        </div>
        <span className={`text-[10px] mt-1 ${isSelected ? 'font-bold text-[var(--vybe-text)]' : 'font-medium'}`}>
          {item.label}
        </span>
      </button>
    );
  };

  return (
    <nav
      aria-label="Mobile Navigation"
      className="lg:hidden fixed bottom-0 inset-x-0 z-40 bg-[var(--vybe-nav-bg)] backdrop-blur-xl border-t border-[var(--vybe-border)] py-1.5 px-3 pb-[calc(0.375rem+env(safe-area-inset-bottom))] transition-colors"
    >
      <div className="max-w-xl mx-auto flex items-center justify-around">
        {socialLeft.map(renderSocialBtn)}

        <button
          type="button"
          onClick={() => openModal('CREATE_POST')}
          aria-label="Create Post"
          title="Create Post"
          className="w-11 h-11 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] active:scale-95 transition-transform flex items-center justify-center"
        >
          <Plus className="w-5 h-5 stroke-[2.5]" />
        </button>

        {socialRight.map(renderSocialBtn)}
      </div>
    </nav>
  );
};
