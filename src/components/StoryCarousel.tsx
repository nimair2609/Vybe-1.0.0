import React from 'react';
import { Plus } from 'lucide-react';
import { useVybe } from '../context/VybeContext';
import { VybeAvatar } from './OptimizedImage';

export const StoryCarousel: React.FC = () => {
  const { currentUser, storyAuthorGroups, openStoryViewer, openModal } = useVybe();

  return (
    <div className="py-3 px-4 border-b border-[var(--vybe-border)] bg-[var(--vybe-bg)] overflow-x-auto no-scrollbar transition-colors">
      <div className="max-w-xl mx-auto lg:max-w-6xl flex items-center gap-4 min-w-max">
        {/* Your Story */}
        <button
          type="button"
          onClick={() => openModal('CREATE_STORY')}
          className="flex flex-col items-center gap-1.5 cursor-pointer group shrink-0"
        >
          <div className="relative">
            <div className="w-[58px] h-[58px] rounded-full p-[2px] border border-[var(--vybe-border)] group-hover:border-[var(--vybe-text-secondary)] transition-colors flex items-center justify-center">
              <VybeAvatar
                src={currentUser?.avatarUrl}
                name={currentUser?.displayName || 'You'}
                size={52}
                className="w-[52px] h-[52px]"
              />
            </div>
            <div className="absolute -bottom-0.5 -right-0.5 w-5 h-5 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] flex items-center justify-center border-2 border-[var(--vybe-bg)]">
              <Plus className="w-3 h-3 stroke-[3]" />
            </div>
          </div>
          <span className="text-[11px] text-[var(--vybe-text-secondary)] font-medium truncate max-w-[62px]">
            You
          </span>
        </button>

        {/* Peer Stories (Grouped: strictly 1 ring per author) */}
        {storyAuthorGroups.map((group) => {
          const handleLabel = group.author.username
            ? `@${group.author.username}`
            : group.author.displayName.split(' ')[0] || 'member';
          return (
            <button
              type="button"
              key={group.authorId}
              onClick={() => openStoryViewer(group.authorId, 0)}
              data-testid={`story_ring_${group.author.username || group.authorId}`}
              className="flex flex-col items-center gap-1.5 cursor-pointer group shrink-0"
            >
              <div className="relative">
                <div
                  className={`w-[58px] h-[58px] rounded-full p-[2px] transition-transform group-hover:scale-[1.03] ${
                    group.hasUnviewed
                      ? 'bg-gradient-to-tr from-[#3B82F6] via-[#6366F1] to-[#D946EF]'
                      : 'bg-[var(--vybe-border)]'
                  }`}
                >
                  <div className="w-full h-full p-[2px] bg-[var(--vybe-bg)] rounded-full flex items-center justify-center">
                    <VybeAvatar
                      src={group.author.avatarUrl}
                      name={group.author.displayName || group.author.username}
                      size={50}
                      className="w-[50px] h-[50px]"
                    />
                  </div>
                </div>
                {group.stories.length > 1 && (
                  <span className="absolute -bottom-0.5 -right-0.5 min-w-[18px] h-[18px] px-1 rounded-full bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-[10px] font-bold text-[var(--vybe-text)] flex items-center justify-center">
                    {group.stories.length}
                  </span>
                )}
              </div>
              <span
                className={`text-[11px] font-medium truncate max-w-[64px] ${
                  group.hasUnviewed ? 'text-[var(--vybe-text)] font-semibold' : 'text-[var(--vybe-text-muted)]'
                }`}
              >
                {handleLabel}
              </span>
            </button>
          );
        })}
      </div>
    </div>
  );
};
