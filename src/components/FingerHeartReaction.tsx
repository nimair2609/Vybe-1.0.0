import React, { useState, useRef } from 'react';
import { Flame, Sparkles } from 'lucide-react';
import { useVybe } from '../context/VybeContext';
import { VYBE_REACTIONS, VybeReaction } from '../types';

export interface FingerHeartIconProps {
  isLiked: boolean;
  reaction?: VybeReaction;
  size?: number;
  forceDarkSurface?: boolean;
  forceDarkOverlay?: boolean;
  isLightMode?: boolean;
  className?: string;
}

/**
 * Minimal Clean Vector Icon for VYBE Reactions (Love, Clap, Fire, Respect).
 * Monochrome-first for pure black aesthetic, zero cartoon emoji clutter.
 */
export const VybeUniversalReactionIcon: React.FC<FingerHeartIconProps> = ({
  isLiked,
  reaction = 'LOVE',
  size = 21,
  forceDarkSurface = false,
  forceDarkOverlay = false,
  isLightMode,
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
  const inactiveStroke = !forceDark && resolvedLightMode ? '#101010' : '#FFFFFF';

  if (reaction === 'CLAP') {
    const stroke = isLiked ? '#FFFFFF' : inactiveStroke;
    return (
      <svg
        width={size}
        height={size}
        viewBox="0 0 24 24"
        fill="none"
        xmlns="http://www.w3.org/2000/svg"
        className={className}
        aria-hidden="true"
      >
        <path
          d="M7.5 19.5L4.8 14.3C4.2 13.1 4.7 11.7 5.8 11.2C6.8 10.7 7.9 11.2 8.5 12.2L9.8 14.4L8.3 8.1C8 7 8.8 6 9.9 6C10.8 6 11.6 6.6 11.8 7.5L12.7 11.5L13.5 5.6C13.7 4.6 14.6 3.9 15.6 4.1C16.5 4.3 17.2 5.2 17 6.2L15.8 12.4L17.9 8.8C18.4 7.9 19.6 7.7 20.4 8.3C21.1 8.9 21.2 9.9 20.7 10.7L16.4 17.9C15.5 19.3 13.9 20.2 12.2 20.2H9.3C8.5 20.2 7.8 19.9 7.5 19.5Z"
          fill={isLiked ? '#FFFFFF' : 'none'}
          stroke={isLiked ? '#FFFFFF' : stroke}
          strokeWidth="1.7"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
        <path
          d="M5 5L6.5 6.8M9 3.5V5.5M3.5 8.5H5.5"
          stroke={isLiked ? '#FFFFFF' : inactiveStroke}
          strokeWidth="1.6"
          strokeLinecap="round"
        />
      </svg>
    );
  }

  if (reaction === 'FLAME') {
    return (
      <Flame
        size={size}
        className={className}
        strokeWidth={1.85}
        color={isLiked ? '#FB923C' : inactiveStroke}
        fill={isLiked ? '#FB923C' : 'none'}
      />
    );
  }

  if (reaction === 'RESPECT') {
    return (
      <Sparkles
        size={size}
        className={className}
        strokeWidth={1.85}
        color={isLiked ? '#FFFFFF' : inactiveStroke}
        fill={isLiked ? '#FFFFFF' : 'none'}
      />
    );
  }

  // Default LOVE: Crisp Heart Silhouette (outline-to-filled monochrome/rose)
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      className={className}
      aria-hidden="true"
    >
      <path
        d="M12 20.6C11.6 20.6 11.2 20.45 10.9 20.2C5.2 15.3 2.5 11.9 2.5 8.3C2.5 5.2 4.9 3 7.8 3C9.6 3 11.1 3.9 12 5.2C12.9 3.9 14.4 3 16.2 3C19.1 3 21.5 5.2 21.5 8.3C21.5 11.9 18.8 15.3 13.1 20.2C12.8 20.45 12.4 20.6 12 20.6Z"
        fill={isLiked ? '#FF3B5C' : 'none'}
        stroke={isLiked ? '#FF3B5C' : inactiveStroke}
        strokeWidth="1.8"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
};

export const FingerHeartIcon = VybeUniversalReactionIcon;

interface Particle {
  id: number;
  dx: number;
  dy: number;
  size: number;
}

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
  size = 21,
  forceDarkSurface = false,
  forceDarkOverlay = false,
  verticalLayout = false,
  isLightMode,
  className = '',
  countClassName = '',
  title = 'React',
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
  const effectiveReaction: VybeReaction | undefined = userReaction || (isLiked ? 'LOVE' : undefined);
  const isActive = Boolean(effectiveReaction);

  const [animating, setAnimating] = useState(false);
  const [particles, setParticles] = useState<Particle[]>([]);
  const [selectorOpen, setSelectorOpen] = useState(false);
  const [hoveredIdx, setHoveredIdx] = useState<number | null>(null);

  const holdTimerRef = useRef<number | null>(null);
  const startPointRef = useRef<{ x: number; y: number } | null>(null);
  const scrolledRef = useRef(false);
  const longPressTriggeredRef = useRef(false);
  const barRef = useRef<HTMLDivElement | null>(null);

  const triggerBurst = () => {
    setAnimating(true);
    const now = Date.now();
    const burst: Particle[] = [
      { id: now + 1, dx: -12, dy: -26, size: 10 },
      { id: now + 2, dx: 12, dy: -30, size: 11 },
      { id: now + 3, dx: 0, dy: -34, size: 9 },
    ];
    setParticles((prev) => [...prev, ...burst]);
    window.setTimeout(() => setAnimating(false), 360);
    window.setTimeout(() => {
      setParticles((prev) => prev.filter((p) => !burst.some((b) => b.id === p.id)));
    }, 420);
  };

  const clearHoldTimer = () => {
    if (holdTimerRef.current !== null) {
      window.clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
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
            try { navigator.vibrate(14); } catch {}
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
        e.clientY <= rect.bottom + 68 &&
        e.clientX >= rect.left - 16 &&
        e.clientX <= rect.right + 16
      ) {
        const ratio = Math.min(0.999, Math.max(0, (e.clientX - rect.left) / Math.max(1, rect.width)));
        const idx = Math.floor(ratio * VYBE_REACTIONS.length);
        if (idx !== hoveredIdx) {
          setHoveredIdx(idx);
          if (typeof navigator !== 'undefined' && 'vibrate' in navigator) {
            try { navigator.vibrate(8); } catch {}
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
        if (effectiveReaction !== chosen && chosen !== 'CLAP') triggerBurst();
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
      try { navigator.vibrate(10); } catch {}
    }

    if (becomingLiked) {
      triggerBurst();
    }

    if (onClick) onClick(e);
    if (onToggle) onToggle();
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

  return (
    <div className="relative inline-flex items-center">
      {selectorOpen && onReact && (
        <div
          ref={barRef}
          className={`absolute ${
            verticalLayout ? 'right-14 top-0' : 'bottom-11 left-0'
          } flex items-center gap-1 px-2 py-1.5 rounded-full border border-[#242424] bg-[#101010]/95 backdrop-blur-xl shadow-2xl z-40 select-none`}
        >
          {VYBE_REACTIONS.map((rx, idx) => {
            const isHovered = hoveredIdx === idx;
            const isSelected = effectiveReaction === rx.id;
            return (
              <button
                key={rx.id}
                type="button"
                onClick={(ev) => {
                  ev.stopPropagation();
                  if (effectiveReaction !== rx.id && rx.id !== 'CLAP') triggerBurst();
                  onReact(rx.id);
                  setSelectorOpen(false);
                  setHoveredIdx(null);
                }}
                title={rx.label}
                aria-label={rx.label}
                className={`h-9 px-2.5 rounded-full flex items-center justify-center gap-1.5 transition-transform duration-150 ${
                  isHovered
                    ? 'scale-110 bg-white/15'
                    : isSelected
                      ? 'bg-white/12'
                      : 'hover:bg-white/10'
                }`}
              >
                <VybeUniversalReactionIcon isLiked={true} reaction={rx.id} size={18} forceDarkOverlay={true} />
                <span className="text-[11px] font-medium text-white keep-white">{rx.label}</span>
              </button>
            );
          })}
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
        data-testid="finger-heart-reaction-btn"
        className={`relative ${
          verticalLayout ? 'inline-flex flex-col items-center gap-1' : 'inline-flex items-center gap-1.5'
        } select-none transition-colors focus:outline-none ${className}`}
      >
        {particles.map((p) => (
          <span
            key={p.id}
            className="pointer-events-none absolute left-2 top-1 z-20"
            style={{
              animation: 'vybeFingerHeartFloat 400ms cubic-bezier(0.22, 1, 0.36, 1) forwards',
              ['--fh-dx' as string]: `${p.dx}px`,
              ['--fh-dy' as string]: `${p.dy}px`,
            }}
          >
            <VybeUniversalReactionIcon
              isLiked={true}
              reaction={effectiveReaction || 'LOVE'}
              size={p.size}
              forceDarkSurface={true}
            />
          </span>
        ))}

        <span
          className={`inline-flex items-center justify-center ${
            verticalLayout ? 'w-11 h-11 rounded-full bg-black/45 border border-white/12 backdrop-blur-md' : ''
          }`}
          style={{
            transition: 'transform 340ms cubic-bezier(0.34, 1.56, 0.64, 1)',
            transform: animating ? 'scale(1.28)' : 'scale(1)',
          }}
        >
          <VybeUniversalReactionIcon
            isLiked={isActive}
            reaction={effectiveReaction || 'LOVE'}
            size={size}
            forceDarkSurface={forceDark}
            isLightMode={resolvedLightMode}
          />
        </span>

        {formattedCount !== null && (
          <span
            className={`text-xs font-medium tabular-nums transition-all duration-200 ${
              isActive
                ? 'text-white keep-white'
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
      <div
        style={{
          animation: 'vybeFingerHeartCenterBurst 580ms cubic-bezier(0.34, 1.56, 0.64, 1) forwards',
        }}
      >
        <VybeUniversalReactionIcon isLiked={true} reaction="LOVE" size={84} forceDarkSurface={true} />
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
