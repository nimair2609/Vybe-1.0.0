import React from 'react';
import { ArrowLeft, Compass, Layers, Sparkles } from 'lucide-react';
import { useVybe } from '../context/VybeContext';

export const GrowWorkspaceView: React.FC = () => {
  const { setAppMode, setSelectedTab } = useVybe();

  return (
    <div className="min-h-[calc(100vh-8rem)] w-full flex flex-col items-center justify-center px-6 py-16 text-center bg-[var(--vybe-bg)] text-[var(--vybe-text)]">
      <div className="max-w-md w-full space-y-6">
        <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full border border-[var(--vybe-border)] bg-[var(--vybe-surface)] text-[11px] font-semibold tracking-widest uppercase text-[var(--vybe-text-secondary)]">
          <span>NR Next</span>
          <span className="text-[var(--vybe-text-muted)]">·</span>
          <span>Secondary Product</span>
        </div>

        <div className="space-y-3">
          <h1 className="text-3xl sm:text-4xl font-extrabold tracking-tight brand-font text-[var(--vybe-text)]">
            VYBE Grow
          </h1>
          <p className="text-xs font-bold tracking-[0.24em] uppercase text-[var(--vybe-text-secondary)]">
            COMING SOON
          </p>
          <p className="text-sm text-[var(--vybe-text-secondary)] leading-relaxed">
            Focused habits, circles, mentorship, and career building are currently in quiet development. VYBE Social is live now.
          </p>
        </div>

        <div className="border-y border-[var(--vybe-border)] divide-y divide-[var(--vybe-border)] text-left">
          <div className="py-3.5 flex items-center gap-3">
            <Compass className="w-4 h-4 text-[var(--vybe-text-secondary)] shrink-0" />
            <div>
              <p className="text-xs font-semibold text-[var(--vybe-text)]">Structured Growth Tracks</p>
              <p className="text-[11px] text-[var(--vybe-text-muted)]">Daily streaks, guided milestones, and private check-ins</p>
            </div>
          </div>
          <div className="py-3.5 flex items-center gap-3">
            <Layers className="w-4 h-4 text-[var(--vybe-text-secondary)] shrink-0" />
            <div>
              <p className="text-xs font-semibold text-[var(--vybe-text)]">Builder Circles & Collaborations</p>
              <p className="text-[11px] text-[var(--vybe-text-muted)]">Connect around craft, projects, and shared goals</p>
            </div>
          </div>
          <div className="py-3.5 flex items-center gap-3">
            <Sparkles className="w-4 h-4 text-[var(--vybe-text-secondary)] shrink-0" />
            <div>
              <p className="text-xs font-semibold text-[var(--vybe-text)]">Verified Opportunities</p>
              <p className="text-[11px] text-[var(--vybe-text-muted)]">Early access launching soon under NR Next</p>
            </div>
          </div>
        </div>

        <div className="pt-2">
          <button
            type="button"
            onClick={() => {
              setAppMode('SOCIAL');
              setSelectedTab('FEED');
            }}
            className="inline-flex items-center justify-center gap-2 px-6 py-3 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-xs font-bold hover:opacity-90 transition-opacity"
          >
            <ArrowLeft className="w-4 h-4" />
            <span>Back to VYBE Social</span>
          </button>
        </div>
      </div>
    </div>
  );
};
