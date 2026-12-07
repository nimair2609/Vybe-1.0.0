import React, { useEffect, useState } from 'react';

interface VybeClapOverlayProps {
  event: { id: number; postId?: string } | null;
  onDismiss: () => void;
}

/**
 * Signature VYBE CLAP full-screen kinetic overlay:
 * Two realistically sculpted metallic/obsidian 3D-lit hands collide in center screen
 * with a monochrome shockwave ripple, subtle screen flash, and automatic exit.
 */
export const VybeClapOverlay: React.FC<VybeClapOverlayProps> = ({ event, onDismiss }) => {
  const [reducedMotion, setReducedMotion] = useState(false);

  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return;
    const mq = window.matchMedia('(prefers-reduced-motion: reduce)');
    setReducedMotion(mq.matches);
    const handler = (e: MediaQueryListEvent) => setReducedMotion(e.matches);
    mq.addEventListener?.('change', handler);
    return () => mq.removeEventListener?.('change', handler);
  }, []);

  useEffect(() => {
    if (!event) return;
    const duration = reducedMotion ? 360 : 920;
    const timer = window.setTimeout(() => {
      onDismiss();
    }, duration);
    return () => window.clearTimeout(timer);
  }, [event, reducedMotion, onDismiss]);

  if (!event) return null;

  if (reducedMotion) {
    return (
      <div
        key={event.id}
        data-testid="vybe-clap-overlay"
        aria-hidden="true"
        className="pointer-events-none fixed inset-0 z-[120] flex items-center justify-center"
      >
        <div className="px-4 py-2 rounded-full bg-[#171717]/95 border border-white/25 text-white keep-white text-xs font-semibold tracking-wide shadow-2xl animate-pulse">
          VYBE CLAP
        </div>
      </div>
    );
  }

  return (
    <div
      key={event.id}
      data-testid="vybe-clap-overlay"
      aria-hidden="true"
      className="pointer-events-none fixed inset-0 z-[120] flex items-center justify-center overflow-hidden"
    >
      {/* Subtle monochrome screen flash on collision */}
      <div
        className="absolute inset-0 bg-white"
        style={{ animation: 'vybeClapScreenFlash 900ms cubic-bezier(0.22, 1, 0.36, 1) forwards' }}
      />

      {/* Concentric kinetic shockwave ripples */}
      <div
        className="absolute w-32 h-32 rounded-full border-2 border-white/80"
        style={{ animation: 'vybeClapShockwave 900ms cubic-bezier(0.16, 1, 0.3, 1) forwards' }}
      />
      <div
        className="absolute w-24 h-24 rounded-full border border-white/45"
        style={{ animation: 'vybeClapShockwaveSecondary 900ms cubic-bezier(0.16, 1, 0.3, 1) forwards' }}
      />

      {/* 3D Sculpted Dual Hands Collision Stage */}
      <div className="relative w-72 h-72 flex items-center justify-center">
        {/* Opposite / Top-Left Descending Palm */}
        <svg
          viewBox="0 0 140 160"
          className="w-40 h-44 drop-shadow-[0_14px_28px_rgba(0,0,0,0.85)]"
          style={{ animation: 'vybeClapHandLeft 900ms cubic-bezier(0.22, 1, 0.36, 1) forwards' }}
        >
          <defs>
            <linearGradient id="vybeClapMetalA" x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stopColor="#F5F5F5" />
              <stop offset="32%" stopColor="#A3A3A3" />
              <stop offset="68%" stopColor="#262626" />
              <stop offset="100%" stopColor="#09090B" />
            </linearGradient>
            <linearGradient id="vybeClapRimA" x1="15%" y1="0%" x2="90%" y2="100%">
              <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.95" />
              <stop offset="60%" stopColor="#FFFFFF" stopOpacity="0.25" />
              <stop offset="100%" stopColor="#FFFFFF" stopOpacity="0.06" />
            </linearGradient>
          </defs>
          {/* Wrist + Sculpted Palm + Articulated Fingers */}
          <path
            d="M42 150 L46 106 L30 78 C27 72 32 65 38 69 L50 80 L44 36 C43 29 51 27 54 34 L63 72 L64 24 C64 17 73 17 74 24 L76 70 L84 29 C86 22 95 24 93 31 L88 73 L100 44 C103 38 111 41 108 48 L96 90 C94 99 88 108 82 114 L78 150 Z"
            fill="url(#vybeClapMetalA)"
            stroke="url(#vybeClapRimA)"
            strokeWidth="2"
            strokeLinejoin="round"
          />
          {/* Sculpted specular knuckle crease */}
          <path
            d="M54 90 Q70 84 85 92"
            fill="none"
            stroke="rgba(255,255,255,0.45)"
            strokeWidth="1.6"
            strokeLinecap="round"
          />
        </svg>

        {/* Bottom-Right Rising Palm */}
        <svg
          viewBox="0 0 140 160"
          className="w-40 h-44 drop-shadow-[0_14px_28px_rgba(0,0,0,0.85)]"
          style={{ animation: 'vybeClapHandRight 900ms cubic-bezier(0.22, 1, 0.36, 1) forwards' }}
        >
          <defs>
            <linearGradient id="vybeClapMetalB" x1="100%" y1="0%" x2="0%" y2="100%">
              <stop offset="0%" stopColor="#FFFFFF" />
              <stop offset="35%" stopColor="#D4D4D8" />
              <stop offset="72%" stopColor="#27272A" />
              <stop offset="100%" stopColor="#09090B" />
            </linearGradient>
            <linearGradient id="vybeClapRimB" x1="85%" y1="0%" x2="10%" y2="100%">
              <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.98" />
              <stop offset="55%" stopColor="#E4E4E7" stopOpacity="0.32" />
              <stop offset="100%" stopColor="#FFFFFF" stopOpacity="0.08" />
            </linearGradient>
          </defs>
          <g transform="scale(-1, 1) translate(-140, 0)">
            <path
              d="M42 150 L46 106 L30 78 C27 72 32 65 38 69 L50 80 L44 36 C43 29 51 27 54 34 L63 72 L64 24 C64 17 73 17 74 24 L76 70 L84 29 C86 22 95 24 93 31 L88 73 L100 44 C103 38 111 41 108 48 L96 90 C94 99 88 108 82 114 L78 150 Z"
              fill="url(#vybeClapMetalB)"
              stroke="url(#vybeClapRimB)"
              strokeWidth="2"
              strokeLinejoin="round"
            />
            <path
              d="M54 90 Q70 84 85 92"
              fill="none"
              stroke="rgba(255,255,255,0.5)"
              strokeWidth="1.6"
              strokeLinecap="round"
            />
          </g>
        </svg>

        {/* Center Impact Flash Core & Sparks */}
        <div
          className="absolute w-16 h-16 rounded-full bg-white/90 blur-md"
          style={{ animation: 'vybeClapCoreFlash 900ms ease-out forwards' }}
        />

        {/* Crisp minimal pill caption on collision */}
        <div
          className="absolute -bottom-2 px-3.5 py-1 rounded-full bg-[#171717]/95 border border-white/25 text-white keep-white text-[11px] font-bold tracking-[0.14em] uppercase shadow-xl"
          style={{ animation: 'vybeClapLabelPop 900ms cubic-bezier(0.22, 1, 0.36, 1) forwards' }}
        >
          VYBE CLAP
        </div>
      </div>
    </div>
  );
};
