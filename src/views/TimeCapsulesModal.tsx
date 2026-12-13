import React, { useState } from 'react';
import { Clock, Lock, Unlock, X } from 'lucide-react';
import { useVybe } from '../context/VybeContext';

export const TimeCapsulesModal: React.FC = () => {
  const { timeCapsules, createTimeCapsule, closeModal } = useVybe();

  const [isCreating, setIsCreating] = useState(false);
  const [title, setTitle] = useState('');
  const [sealedMessage, setSealedMessage] = useState('');
  const [recipient, setRecipient] = useState('To Myself (1 Year From Now)');
  const [theme, setTheme] = useState('Career Milestone & Dreams');

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim() || !sealedMessage.trim()) return;

    createTimeCapsule({
      title: title.trim(),
      sealedMessage: sealedMessage.trim(),
      recipientSummary: recipient,
      categoryTheme: theme,
      unlockDateFormatted: 'Dec 31, 2027',
      unlockTimestampMs: Date.now() + 1000 * 60 * 60 * 24 * 365,
    });
    setIsCreating(false);
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-md animate-fade-in"
      onClick={closeModal}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-label="Digital Time Capsules"
        onClick={(e) => e.stopPropagation()}
        className="relative w-full max-w-xl max-h-[90vh] overflow-y-auto bg-[var(--vybe-surface)] border border-[var(--vybe-border)] rounded-3xl shadow-2xl p-6 text-[var(--vybe-text)] no-scrollbar space-y-6"
      >
        {/* Header */}
        <div className="flex items-center justify-between pb-3 border-b border-[var(--vybe-border)]">
          <div className="flex items-center gap-2.5">
            <div className="p-2 rounded-xl bg-[var(--vybe-elevated)] text-[var(--vybe-text)] border border-[var(--vybe-border)]">
              <Clock className="w-5 h-5 text-amber-400" />
            </div>
            <div>
              <h2 className="text-base font-bold brand-font text-[var(--vybe-text)]">Digital Time Capsules</h2>
              <p className="text-xs text-[var(--vybe-text-secondary)]">Lock messages to future dates for yourself or friend crews</p>
            </div>
          </div>
          <button
            type="button"
            onClick={closeModal}
            aria-label="Close"
            className="p-2 text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] hover:bg-[var(--vybe-elevated)] rounded-full transition-colors cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Action Toggle */}
        <div className="flex items-center justify-between">
          <span className="text-xs font-bold text-[var(--vybe-text-secondary)] uppercase tracking-wider">
            {isCreating ? 'Seal a New Capsule' : 'Your Sealed Memories'}
          </span>
          <button
            type="button"
            onClick={() => setIsCreating(!isCreating)}
            className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-xs font-bold shadow hover:opacity-95 transition-opacity cursor-pointer"
          >
            {isCreating ? 'View Capsules' : '+ Seal New Capsule'}
          </button>
        </div>

        {isCreating ? (
          <form onSubmit={handleCreate} className="space-y-4 p-5 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)]">
            <div>
              <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1">Capsule Title</label>
              <input 
                type="text"
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder="e.g. Letter to 25yo Me: Keep Chasing Music"
                className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] focus:outline-none focus:border-[var(--vybe-accent)] placeholder:text-[var(--vybe-text-muted)]"
              />
            </div>

            <div>
              <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1">Recipient</label>
              <input 
                type="text"
                value={recipient}
                onChange={(e) => setRecipient(e.target.value)}
                placeholder="e.g. To Myself, or @priya_k, or College Gang"
                className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] focus:outline-none focus:border-[var(--vybe-accent)] placeholder:text-[var(--vybe-text-muted)]"
              />
            </div>

            <div>
              <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1">Category & Theme</label>
              <input 
                type="text"
                value={theme}
                onChange={(e) => setTheme(e.target.value)}
                placeholder="e.g. Career Milestone & Dreams"
                className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] focus:outline-none focus:border-[var(--vybe-accent)] placeholder:text-[var(--vybe-text-muted)]"
              />
            </div>

            <div>
              <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1">Sealed Message (Hidden until unlocked)</label>
              <textarea
                rows={4}
                value={sealedMessage}
                onChange={(e) => setSealedMessage(e.target.value)}
                placeholder="Write your secret hopes, memories, or promises..."
                className="w-full p-3.5 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] focus:outline-none focus:border-[var(--vybe-accent)] placeholder:text-[var(--vybe-text-muted)] resize-none"
              />
            </div>

            <button
              type="submit"
              disabled={!title.trim() || !sealedMessage.trim()}
              className="w-full py-2.5 bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] font-bold text-xs rounded-xl shadow-lg flex items-center justify-center gap-2 disabled:opacity-40 cursor-pointer"
            >
              <Lock className="w-4 h-4" />
              <span>Seal Digital Time Capsule</span>
            </button>
          </form>
        ) : (
          <div className="space-y-3">
            {timeCapsules.length === 0 ? (
              <div className="p-8 text-center text-[var(--vybe-text-secondary)] text-xs rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-2">
                <Clock className="w-8 h-8 mx-auto text-amber-400 opacity-80" />
                <p className="font-bold text-sm text-[var(--vybe-text)]">No Capsules Sealed Yet</p>
                <p>Create your first digital time capsule to lock memories for the future.</p>
              </div>
            ) : (
              timeCapsules.map(cap => (
                <div 
                  key={cap.id}
                  className="p-4 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-2.5 hover:border-[var(--vybe-text-secondary)] transition-all"
                >
                  <div className="flex items-center justify-between">
                    <div className="flex items-center gap-2">
                      {cap.isUnlocked ? (
                        <Unlock className="w-4 h-4 text-emerald-400" />
                      ) : (
                        <Lock className="w-4 h-4 text-amber-400" />
                      )}
                      <h3 className="font-bold text-sm text-[var(--vybe-text)]">{cap.title}</h3>
                    </div>
                    <span className={`text-[10px] font-bold px-2.5 py-0.5 rounded-full ${
                      cap.isUnlocked ? 'bg-emerald-500/20 text-emerald-300' : 'bg-amber-500/20 text-amber-300'
                    }`}>
                      {cap.isUnlocked ? 'Unlocked!' : cap.unlockDateFormatted}
                    </span>
                  </div>

                  <div className="text-[11px] text-[var(--vybe-text-secondary)] flex items-center gap-2">
                    <span>Recipient: <strong className="text-[var(--vybe-text)]">{cap.recipientSummary}</strong></span>
                    <span>•</span>
                    <span>{cap.categoryTheme}</span>
                  </div>

                  <div className="p-3 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-xs leading-relaxed text-[var(--vybe-text)]">
                    {cap.isUnlocked ? (
                      <p className="italic">"{cap.sealedMessage}"</p>
                    ) : (
                      <div className="flex items-center justify-center py-3 gap-2 text-[var(--vybe-text-muted)] text-xs">
                        <Lock className="w-4 h-4 text-[var(--vybe-text-muted)]" />
                        <span>This message is encrypted & sealed until {cap.unlockDateFormatted}</span>
                      </div>
                    )}
                  </div>
                </div>
              ))
            )}
          </div>
        )}

      </div>
    </div>
  );
};
