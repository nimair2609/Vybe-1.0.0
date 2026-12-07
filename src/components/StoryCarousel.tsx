import React from 'react';
import { Plus } from 'lucide-react';
import { useVybe } from '../context/VybeContext';
import { VybeAvatar } from './OptimizedImage';

export const StoryCarousel: React.FC = () => {
  const { currentUser, stories, openStoryViewer, openModal } = useVybe();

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

        {/* Peer Stories */}
        {stories.map((story, idx) => {
          const handleLabel = story.author.username
            ? `@${story.author.username}`
            : story.author.displayName.split(' ')[0] || 'member';
          return (
            <button
              type="button"
              key={story.id}
              onClick={() => openStoryViewer(story.author.id, idx)}
              className="flex flex-col items-center gap-1.5 cursor-pointer group shrink-0"
            >
              <div
                className={`w-[58px] h-[58px] rounded-full p-[2px] transition-transform group-hover:scale-[1.03] ${
                  story.isViewed
                    ? 'bg-[var(--vybe-border)]'
                    : 'bg-[var(--vybe-text)]'
                }`}
              >
                <div className="w-full h-full p-[2px] bg-[var(--vybe-bg)] rounded-full flex items-center justify-center">
                  <VybeAvatar
                    src={story.author.avatarUrl}
                    name={story.author.displayName || story.author.username}
                    size={50}
                    className="w-[50px] h-[50px]"
                  />
                </div>
              </div>
              <span
                className={`text-[11px] font-medium truncate max-w-[64px] ${
                  story.isViewed ? 'text-[var(--vybe-text-muted)]' : 'text-[var(--vybe-text-secondary)]'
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
