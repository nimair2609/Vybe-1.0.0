import React, { useEffect, useRef, useState } from 'react';
import { useVybe } from '../context/VybeContext';
import { VYBE_REACTIONS, VybeReaction } from '../types';
import {
  VybeFireGlyph,
  VybeHahaGlyph,
  VybeHeartGlyph,
  VybeHundredGlyph,
  VybeLogoMark,
  VybeWowGlyph,
} from './VybeIcons';

export interface FingerHeartIconProps {
  isLiked: boolean;
  reaction?: VybeReaction;
  size?: number;
  forceDarkSurface?: boolean;
  forceDarkOverlay?: boolean;
  isLightMode?: boolean;
  cutoutColor?: string;
  className?: string;
}

/**
 * VYBE Pulse Universal Reaction Icon Renderer:
 * - VYBE (default): authentic VYBE gradient V logo (never recolored or distorted)
 * - LOVE, FIRE, HAHA, WOW, HUNDRED: clean monochrome custom glyphs (dark on light, soft-white on dark)
 */
export const VybeUniversalReactionIcon: React.FC<FingerHeartIconProps> = ({
  isLiked,
  reaction = 'VYBE',
  size = 20,
  forceDarkSurface = false,
  forceDarkOverlay = false,
  isLightMode,
  cutoutColor,
  className = '',
}) => {
  let contextLightMode = false;
  try {
    const ctx = useVybe();
    contextLightMode = ctx.themeMode === 'light';
  } catch {
    // Allow standalone rendering
  }

  const resolvedLightMode = isLightMode ?? contextLightMode;
  const forceDark = forceDarkSurface || forceDarkOverlay;
  const glyphTone = !forceDark && resolvedLightMode ? 'text-[#111827]' : 'text-[#F3F4F6]';
  const resolvedCutout =
    cutoutColor ?? (!forceDark && resolvedLightMode ? 'var(--vybe-reaction-chip-bg)' : '#1E202E');

  if (reaction === 'VYBE') {
    return (
      <VybeLogoMark
        size={size}
        alt="VYBE"
        className={`${isLiked ? 'opacity-100' : 'opacity-75'} ${className}`}
      />
    );
  }

  if (reaction === 'LOVE') {
    return (
      <span className={`inline-flex items-center justify-center ${glyphTone} ${className}`}>
        <VybeHeartGlyph size={size} filled={isLiked} />
      </span>
    );
  }

  if (reaction === 'FIRE') {
    return (
      <span className={`inline-flex items-center justify-center ${glyphTone} ${className}`}>
        <VybeFireGlyph size={size} cutoutColor={resolvedCutout} />
      </span>
    );
  }

  if (reaction === 'HAHA') {
    return (
      <span className={`inline-flex items-center justify-center ${glyphTone} ${className}`}>
        <VybeHahaGlyph size={size} />
      </span>
    );
  }

  if (reaction === 'WOW') {
    return (
      <span className={`inline-flex items-center justify-center ${glyphTone} ${className}`}>
        <VybeWowGlyph size={size} cutoutColor={resolvedCutout} />
      </span>
    );
  }

  return (
    <span className={`inline-flex items-center justify-center ${glyphTone} ${className}`}>
      <VybeHundredGlyph size={size} />
    </span>
  );
};

export const FingerHeartIcon = VybeUniversalReactionIcon;

export interface FingerHeartReactionProps {
  isLiked: boolean;
  userReaction?: VybeReaction;
  onReact?: (reaction: VybeReaction) => void;
  onToggle?: () => void;
  onClick?: (e: React.MouseEvent) => void;
  count?: number;
  showCount?: boolean;
  showZeroCount?: boolean;
  size?: number;
  forceDarkSurface?: boolean;
  forceDarkOverlay?: boolean;
  verticalLayout?: boolean;
  compact?: boolean;
  enableHoverSelector?: boolean;
  isLightMode?: boolean;
  className?: string;
  countClassName?: string;
  title?: string;
}

export const FingerHeartReaction: React.FC<FingerHeartReactionProps> = ({
  isLiked,
  userReaction,
  onReact,
  onToggle,
  onClick,
  count,
  showCount,
  showZeroCount = false,
  size = 20,
  forceDarkSurface = false,
  forceDarkOverlay = false,
  verticalLayout = false,
  compact = false,
  enableHoverSelector = true,
  isLightMode,
  className = '',
  countClassName = '',
  title = 'React with VYBE',
}) => {
  let contextLightMode = false;
  try {
    const ctx = useVybe();
    contextLightMode = ctx.themeMode === 'light';
  } catch {
    // Allow standalone rendering
  }

  const resolvedLightMode = isLightMode ?? contextLightMode;
  const forceDark = forceDarkSurface || forceDarkOverlay;
  const effectiveReaction: VybeReaction | undefined = userReaction || (isLiked ? 'VYBE' : undefined);
  const isActive = Boolean(effectiveReaction);

  const [animating, setAnimating] = useState(false);
  const [pulseRingActive, setPulseRingActive] = useState(false);
  const [selectorOpen, setSelectorOpen] = useState(false);
  const [hoveredIdx, setHoveredIdx] = useState<number | null>(null);

  const containerRef = useRef<HTMLDivElement | null>(null);
  const holdTimerRef = useRef<number | null>(null);
  const hoverCloseTimerRef = useRef<number | null>(null);
  const hoverOpenTimerRef = useRef<number | null>(null);
  const startPointRef = useRef<{ x: number; y: number } | null>(null);
  const scrolledRef = useRef(false);
  const longPressTriggeredRef = useRef(false);
  const barRef = useRef<HTMLDivElement | null>(null);

  const clearHoldTimer = () => {
    if (holdTimerRef.current !== null) {
      window.clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
  };

  const clearHoverTimers = () => {
    if (hoverCloseTimerRef.current !== null) {
      window.clearTimeout(hoverCloseTimerRef.current);
      hoverCloseTimerRef.current = null;
    }
    if (hoverOpenTimerRef.current !== null) {
      window.clearTimeout(hoverOpenTimerRef.current);
      hoverOpenTimerRef.current = null;
    }
  };

  useEffect(() => {
    return () => {
      clearHoldTimer();
      clearHoverTimers();
    };
  }, []);

  useEffect(() => {
    if (!selectorOpen) return;
    const handleOutside = (ev: MouseEvent | TouchEvent) => {
      if (containerRef.current && !containerRef.current.contains(ev.target as Node)) {
        setSelectorOpen(false);
        setHoveredIdx(null);
      }
    };
    const handleKey = (ev: KeyboardEvent) => {
      if (ev.key === 'Escape') {
        setSelectorOpen(false);
        setHoveredIdx(null);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    document.addEventListener('touchstart', handleOutside, { passive: true });
    document.addEventListener('keydown', handleKey);
    return () => {
      document.removeEventListener('mousedown', handleOutside);
      document.removeEventListener('touchstart', handleOutside);
      document.removeEventListener('keydown', handleKey);
    };
  }, [selectorOpen]);

  const triggerPulse = () => {
    setAnimating(true);
    setPulseRingActive(true);
    window.setTimeout(() => setAnimating(false), 320);
    window.setTimeout(() => setPulseRingActive(false), 460);
  };

  const handlePointerDown = (e: React.PointerEvent) => {
    scrolledRef.current = false;
    longPressTriggeredRef.current = false;
    startPointRef.current = { x: e.clientX, y: e.clientY };

    if (onReact) {
      clearHoldTimer();
      holdTimerRef.current = window.setTimeout(() => {
        if (!scrolledRef.current) {
          longPressTriggeredRef.current = true;
          setSelectorOpen(true);
          setHoveredIdx(0);
          if (typeof navigator !== 'undefined' && 'vibrate' in navigator) {
            try {
              navigator.vibrate(14);
            } catch {
              // ignore
            }
          }
        }
      }, 340);
    }
  };

  const handlePointerMove = (e: React.PointerEvent) => {
    const start = startPointRef.current;
    if (!start) return;

    if (!longPressTriggeredRef.current) {
      const dist = Math.hypot(e.clientX - start.x, e.clientY - start.y);
      if (dist > 10) {
        scrolledRef.current = true;
        clearHoldTimer();
      }
      return;
    }

    if (selectorOpen && barRef.current) {
      const rect = barRef.current.getBoundingClientRect();
      if (
        e.clientY >= rect.top - 48 &&
        e.clientY <= rect.bottom + 72 &&
        e.clientX >= rect.left - 16 &&
        e.clientX <= rect.right + 16
      ) {
        const ratio = Math.min(0.999, Math.max(0, (e.clientX - rect.left) / Math.max(1, rect.width)));
        const idx = Math.floor(ratio * VYBE_REACTIONS.length);
        if (idx !== hoveredIdx) {
          setHoveredIdx(idx);
          if (typeof navigator !== 'undefined' && 'vibrate' in navigator) {
            try {
              navigator.vibrate(8);
            } catch {
              // ignore
            }
          }
        }
      } else {
        setHoveredIdx(null);
      }
    }
  };

  const handlePointerUp = (e: React.PointerEvent) => {
    clearHoldTimer();
    if (longPressTriggeredRef.current) {
      e.preventDefault();
      e.stopPropagation();
      if (hoveredIdx !== null && VYBE_REACTIONS[hoveredIdx] && onReact) {
        const chosen = VYBE_REACTIONS[hoveredIdx].id;
        if (effectiveReaction !== chosen) triggerPulse();
        onReact(chosen);
      }
      setSelectorOpen(false);
      setHoveredIdx(null);
    }
  };

  const handlePointerCancel = () => {
    clearHoldTimer();
    scrolledRef.current = true;
    setSelectorOpen(false);
    setHoveredIdx(null);
  };

  const handleClick = (e: React.MouseEvent) => {
    e.stopPropagation();
    if (scrolledRef.current || longPressTriggeredRef.current) {
      longPressTriggeredRef.current = false;
      scrolledRef.current = false;
      return;
    }

    const becomingLiked = !isActive;
    if (typeof navigator !== 'undefined' && 'vibrate' in navigator) {
      try {
        navigator.vibrate(10);
      } catch {
        // ignore
      }
    }

    if (becomingLiked) {
      triggerPulse();
    }

    setSelectorOpen(false);
    if (onClick) onClick(e);
    if (onToggle) {
      onToggle();
    } else if (onReact) {
      onReact(effectiveReaction || 'VYBE');
    }
  };

  const handleMouseEnter = () => {
    if (!onReact || !enableHoverSelector || verticalLayout || compact) return;
    if (typeof window !== 'undefined' && window.matchMedia?.('(hover: none)').matches) return;
    clearHoverTimers();
    hoverOpenTimerRef.current = window.setTimeout(() => {
      setSelectorOpen(true);
    }, 160);
  };

  const handleMouseLeave = () => {
    if (!enableHoverSelector || verticalLayout || compact) return;
    clearHoverTimers();
    hoverCloseTimerRef.current = window.setTimeout(() => {
      setSelectorOpen(false);
      setHoveredIdx(null);
    }, 220);
  };

  const shouldDisplayCount =
    showCount !== undefined
      ? showCount
      : count !== undefined && (count > 0 || showZeroCount);

  const formattedCount =
    shouldDisplayCount && count !== undefined
      ? count >= 1_000_000
        ? `${(count / 1_000_000).toFixed(1).replace(/\.0$/, '')}M`
        : count >= 1_000
          ? `${(count / 1_000).toFixed(1).replace(/\.0$/, '')}K`
          : `${count}`
      : null;

  const pillClasses = verticalLayout
    ? ''
    : compact
      ? `px-1.5 py-1 rounded-full transition-colors ${
          isActive
            ? forceDark
              ? 'bg-[#171828]/85 border border-[#2D2F4A]'
              : 'bg-[var(--vybe-reaction-pill-bg)] border border-[var(--vybe-reaction-pill-border)]'
            : 'hover:bg-[var(--vybe-elevated)]'
        }`
      : forceDarkOverlay
        ? `px-2.5 py-1 rounded-full border transition-colors ${
            isActive
              ? 'bg-[#171828]/90 border-[#6E60FF]/50'
              : 'bg-black/40 border-white/15 hover:bg-black/60'
          }`
        : `px-3 py-1.5 rounded-full border transition-colors ${
            isActive
              ? 'bg-[var(--vybe-reaction-pill-bg)] border-[var(--vybe-reaction-pill-border)]'
              : 'bg-transparent border-transparent hover:bg-[var(--vybe-elevated)]'
          }`;

  const pillCutoutColor = isActive
    ? forceDark
      ? '#171828'
      : 'var(--vybe-reaction-pill-bg)'
    : forceDark
      ? '#101010'
      : 'var(--vybe-bg)';

  return (
    <div
      ref={containerRef}
      onMouseEnter={handleMouseEnter}
      onMouseLeave={handleMouseLeave}
      className="relative inline-flex items-center"
    >
      {selectorOpen && onReact && (
        <div
          ref={barRef}
          role="toolbar"
          aria-label="Choose a reaction"
          className={`vybe-motion-safe absolute ${
            verticalLayout
              ? 'right-14 bottom-0 max-w-[calc(100vw-80px)]'
              : 'bottom-[calc(100%+10px)] left-0 max-w-[calc(100vw-32px)]'
          } z-40 select-none animate-[vybeReactionPopoverIn_160ms_ease-out]`}
        >
          <div className="relative flex items-center gap-2 px-3 py-2.5 rounded-[24px] border border-[var(--vybe-nav-pill-border)] bg-[var(--vybe-reaction-selector-bg)] shadow-[0_14px_38px_rgba(0,0,0,0.32)] backdrop-blur-xl max-w-full overflow-x-auto no-scrollbar">
            {VYBE_REACTIONS.map((rx, idx) => {
              const isHovered = hoveredIdx === idx;
              const isSelected = effectiveReaction === rx.id || isHovered;
              return (
                <button
                  key={rx.id}
                  type="button"
                  onClick={(ev) => {
                    ev.stopPropagation();
                    if (effectiveReaction !== rx.id) triggerPulse();
                    onReact(rx.id);
                    setSelectorOpen(false);
                    setHoveredIdx(null);
                  }}
                  title={rx.label}
                  aria-label={rx.label}
                  className="group flex flex-col items-center gap-1 focus:outline-none"
                >
                  <span
                    className={`w-10 h-10 rounded-full flex items-center justify-center transition-all duration-150 ${
                      isSelected
                        ? 'bg-[var(--vybe-reaction-pill-bg)] ring-[1.5px] ring-[var(--vybe-reaction-selected-border)] scale-105'
                        : 'bg-[var(--vybe-reaction-chip-bg)] group-hover:scale-110'
                    }`}
                  >
                    <VybeUniversalReactionIcon
                      isLiked={true}
                      reaction={rx.id}
                      size={20}
                      cutoutColor={
                        isSelected
                          ? 'var(--vybe-reaction-pill-bg)'
                          : 'var(--vybe-reaction-chip-bg)'
                      }
                    />
                  </span>
                  <span
                    className={`text-[10px] leading-none tracking-tight ${
                      isSelected
                        ? 'font-semibold text-[var(--vybe-active-violet)]'
                        : 'font-medium text-[var(--vybe-text-secondary)]'
                    }`}
                  >
                    {rx.label}
                  </span>
                </button>
              );
            })}

            {!verticalLayout && (
              <span
                aria-hidden="true"
                className="pointer-events-none absolute -bottom-[6px] left-6 w-3 h-3 rotate-45 bg-[var(--vybe-reaction-selector-bg)] border-r border-b border-[var(--vybe-nav-pill-border)]"
              />
            )}
          </div>
        </div>
      )}

      <button
        type="button"
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerUp}
        onPointerCancel={handlePointerCancel}
        onClick={handleClick}
        title={title}
        aria-label={title}
        aria-pressed={isActive}
        data-testid="finger-heart-reaction-btn"
        className={`relative ${
          verticalLayout ? 'inline-flex flex-col items-center gap-1' : 'inline-flex items-center gap-1.5 min-h-[36px]'
        } ${pillClasses} select-none focus:outline-none ${className}`}
      >
        {pulseRingActive && (
          <span
            aria-hidden="true"
            className="vybe-motion-safe pointer-events-none absolute left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 w-9 h-9 rounded-full border-2 border-[var(--vybe-active-violet)]"
            style={{
              animation: 'vybePulseRingExpand 440ms cubic-bezier(0.22, 1, 0.36, 1) forwards',
            }}
          />
        )}

        <span
          className={`inline-flex items-center justify-center ${
            verticalLayout
              ? `w-12 h-12 rounded-full backdrop-blur-md border transition-colors ${
                  isActive
                    ? 'bg-[#171828]/90 border-[#6E60FF]/70 shadow-[0_0_16px_rgba(110,96,255,0.28)]'
                    : 'bg-black/45 border-white/15'
                }`
              : ''
          }`}
          style={{
            transition: 'transform 280ms cubic-bezier(0.34, 1.56, 0.64, 1)',
            transform: animating ? 'scale(1.22)' : 'scale(1)',
          }}
        >
          <VybeUniversalReactionIcon
            isLiked={isActive}
            reaction={effectiveReaction || 'VYBE'}
            size={size}
            forceDarkSurface={forceDark}
            isLightMode={resolvedLightMode}
            cutoutColor={pillCutoutColor}
          />
        </span>

        {formattedCount !== null && (
          <span
            className={`text-xs font-semibold tabular-nums transition-colors duration-150 ${
              verticalLayout
                ? 'text-white keep-white'
                : isActive
                  ? forceDark
                    ? 'text-white keep-white'
                    : 'text-[var(--vybe-text)]'
                  : forceDark || !resolvedLightMode
                    ? 'text-[#A1A1A1]'
                    : 'text-[#525252]'
            } ${countClassName}`}
          >
            {formattedCount}
          </span>
        )}
      </button>
    </div>
  );
};

export const FingerHeartBurstOverlay: React.FC<{ visible: boolean }> = ({ visible }) => {
  if (!visible) return null;
  return (
    <div
      className="pointer-events-none absolute inset-0 z-30 flex items-center justify-center"
      data-testid="finger-heart-double-tap-overlay"
    >
      <div className="relative flex items-center justify-center">
        <span
          aria-hidden="true"
          className="vybe-motion-safe absolute w-28 h-28 rounded-full border-[3px] border-[#6E60FF]/80 shadow-[0_0_24px_rgba(56,189,248,0.4)]"
          style={{
            animation: 'vybePulseRingExpand 540ms cubic-bezier(0.22, 1, 0.36, 1) forwards',
          }}
        />
        <div
          className="vybe-motion-safe w-24 h-24 rounded-full bg-[#0A0B14]/78 backdrop-blur-md border border-white/15 flex items-center justify-center shadow-2xl"
          style={{
            animation: 'vybePulseLogoPop 580ms cubic-bezier(0.22, 1, 0.36, 1) forwards',
          }}
        >
          <VybeLogoMark size={54} alt="VYBE Pulse" />
        </div>
      </div>
    </div>
  );
};

export interface FingerHeartDoubleTapOverlayProps {
  onDoubleTap: () => void;
  className?: string;
  children: React.ReactNode;
}

export const FingerHeartDoubleTapOverlay: React.FC<FingerHeartDoubleTapOverlayProps> = ({
  onDoubleTap,
  className = '',
  children,
}) => {
  const [burstVisible, setBurstVisible] = useState(false);
  const lastTapMsRef = useRef<number>(0);

  const triggerBurst = () => {
    if (typeof navigator !== 'undefined' && 'vibrate' in navigator) {
      try {
        navigator.vibrate([12, 20]);
      } catch {
        // ignore
      }
    }
    setBurstVisible(true);
    onDoubleTap();
    window.setTimeout(() => {
      setBurstVisible(false);
    }, 600);
  };

  const handleTouchEnd = (e: React.TouchEvent) => {
    const target = e.target as HTMLElement | null;
    if (target?.closest('button, a, input, video')) return;

    const now = Date.now();
    if (now - lastTapMsRef.current < 300) {
      e.preventDefault();
      lastTapMsRef.current = 0;
      triggerBurst();
    } else {
      lastTapMsRef.current = now;
    }
  };

  return (
    <div
      className={`relative ${className}`}
      onDoubleClick={(e) => {
        const target = e.target as HTMLElement | null;
        if (target?.closest('button, a, input')) return;
        triggerBurst();
      }}
      onTouchEnd={handleTouchEnd}
    >
      {children}
      <FingerHeartBurstOverlay visible={burstVisible} />
    </div>
  );
};
