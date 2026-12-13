import React, { useState, useEffect } from 'react';
import { Feather, X, Check } from 'lucide-react';
import { useVybe } from '../context/VybeContext';

export const SpiritualModal: React.FC = () => {
  const { closeModal, reflections, intentions, addIntention, toggleIntention } = useVybe();

  const [phase, setPhase] = useState<'Inhale Peace' | 'Hold Stillness' | 'Release Tension' | 'Rest in Calm'>('Inhale Peace');
  const [secondsLeft, setSecondsLeft] = useState(4);
  const [newIntentionInput, setNewIntentionInput] = useState('');

  // 4-4-4-4 Box Breathing cycle
  useEffect(() => {
    const timer = setInterval(() => {
      setSecondsLeft(prev => {
        if (prev > 1) return prev - 1;
        setPhase(current => {
          if (current === 'Inhale Peace') return 'Hold Stillness';
          if (current === 'Hold Stillness') return 'Release Tension';
          if (current === 'Release Tension') return 'Rest in Calm';
          return 'Inhale Peace';
        });
        return 4;
      });
    }, 1000);
    return () => clearInterval(timer);
  }, []);

  const handleAdd = (e: React.FormEvent) => {
    e.preventDefault();
    if (newIntentionInput.trim()) {
      addIntention(newIntentionInput.trim());
      setNewIntentionInput('');
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-md animate-fade-in"
      onClick={closeModal}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-label="Spiritual Sanctuary and Breath"
        onClick={(e) => e.stopPropagation()}
        className="relative w-full max-w-xl max-h-[90vh] overflow-y-auto bg-[var(--vybe-surface)] border border-[var(--vybe-border)] rounded-3xl shadow-2xl p-6 text-[var(--vybe-text)] no-scrollbar space-y-6"
      >
        {/* Header */}
        <div className="flex items-center justify-between pb-3 border-b border-[var(--vybe-border)]">
          <div className="flex items-center gap-2.5">
            <div className="p-2 rounded-xl bg-teal-500/10 text-teal-400 border border-teal-500/30">
              <Feather className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-base font-bold brand-font text-[var(--vybe-text)]">Spiritual Sanctuary & Breath</h2>
              <p className="text-xs text-[var(--vybe-text-secondary)]">Box breathing, mindful reflections & intentions</p>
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

        {/* 4-4-4-4 Box Breathing Orb Visualizer */}
        <div className="p-6 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-center space-y-4 relative overflow-hidden">
          <div className="flex items-center justify-center py-6">
            <div className="relative flex items-center justify-center">
              <div
                className={`w-36 h-36 rounded-full transition-all duration-1000 flex items-center justify-center ${
                  phase === 'Inhale Peace'
                    ? 'scale-125 bg-teal-500/20 ring-8 ring-teal-500/25'
                    : phase === 'Hold Stillness'
                      ? 'scale-125 bg-[var(--vybe-active-violet)]/20 ring-8 ring-[var(--vybe-active-violet)]/25'
                      : phase === 'Release Tension'
                        ? 'scale-90 bg-teal-500/10 ring-4 ring-teal-500/15'
                        : 'scale-90 bg-[var(--vybe-surface)] ring-2 ring-[var(--vybe-border)]'
                }`}
              >
                <div className="flex flex-col items-center">
                  <span className="text-3xl font-black font-mono text-[var(--vybe-text)]">{secondsLeft}</span>
                  <span className="text-[10px] tracking-wider text-[var(--vybe-text-secondary)] uppercase font-semibold">Seconds</span>
                </div>
              </div>
            </div>
          </div>

          <div>
            <h3 className="text-base font-bold text-teal-400 tracking-wide">{phase}</h3>
            <p className="text-xs text-[var(--vybe-text-secondary)] mt-0.5">
              Follow the rhythmic 4-4-4-4 breath to reset your nervous system
            </p>
          </div>
        </div>

        {/* Daily Reflection Quote */}
        {reflections[0] && (
          <div className="p-5 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-2">
            <span className="text-[10px] font-bold uppercase tracking-wider text-amber-400">
              Daily Reflection · {reflections[0].theme}
            </span>
            <p className="text-xs text-[var(--vybe-text)] italic leading-relaxed">
              "{reflections[0].quote}"
            </p>
            <p className="text-[11px] text-[var(--vybe-text-secondary)] font-semibold text-right">
              — {reflections[0].traditionOrAuthor}
            </p>
          </div>
        )}

        {/* Intentions & Gratitude Tracker */}
        <div className="space-y-3">
          <h4 className="text-xs font-bold text-[var(--vybe-text-secondary)] uppercase tracking-wider">
            Daily Intentions & Gratitude
          </h4>

          <form onSubmit={handleAdd} className="flex gap-2">
            <input
              type="text"
              value={newIntentionInput}
              onChange={(e) => setNewIntentionInput(e.target.value)}
              placeholder="Set a mindful intention for today..."
              className="flex-1 px-3.5 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] focus:outline-none focus:border-teal-400 placeholder:text-[var(--vybe-text-muted)]"
            />
            <button
              type="submit"
              className="px-4 py-2 rounded-xl bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] font-bold text-xs cursor-pointer"
            >
              Add
            </button>
          </form>

          <div className="space-y-2">
            {intentions.map(item => (
              <div
                key={item.id}
                onClick={() => toggleIntention(item.id)}
                className="flex items-center gap-3 p-3 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] cursor-pointer hover:border-[var(--vybe-text-secondary)] transition-colors"
              >
                <div
                  className={`w-5 h-5 rounded-lg flex items-center justify-center border transition-all ${
                    item.isFulfilled
                      ? 'bg-teal-400 border-teal-400 text-black'
                      : 'border-[var(--vybe-border)] bg-[var(--vybe-surface)]'
                  }`}
                >
                  {item.isFulfilled && <Check className="w-3.5 h-3.5 stroke-[3]" />}
                </div>
                <span className={`text-xs flex-1 ${item.isFulfilled ? 'line-through text-[var(--vybe-text-muted)]' : 'text-[var(--vybe-text)] font-medium'}`}>
                  {item.text}
                </span>
                <span className="text-[10px] text-[var(--vybe-text-muted)]">{item.timestamp}</span>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
};
