import React from 'react';

interface IconProps {
  className?: string;
  size?: number;
  active?: boolean;
}

/**
 * Original VYBE Gradient Ribbon V Logo rendered directly from authentic brand image.
 * Never recolored or distorted.
 */
export const VybeLogoMark: React.FC<{ size?: number; className?: string; alt?: string }> = ({
  size = 20,
  className = '',
  alt = 'VYBE'
}) => (
  <img
    src="/brand/vybe_ribbon_v_transparent.png"
    alt={alt}
    width={size}
    height={size}
    draggable={false}
    className={`object-contain select-none pointer-events-none ${className}`}
    style={{ width: size, height: size }}
  />
);

/** 1. Feed ("The Flow"): 3 stacked horizontal rounded pill bars */
export const VybeFeedIcon: React.FC<IconProps> = ({ size = 21, active = false, className = '' }) => {
  const gradId = React.useId();
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" className={className} aria-hidden="true">
      {active ? (
        <>
          <defs>
            <linearGradient id={gradId} x1="3" y1="4" x2="21" y2="20" gradientUnits="userSpaceOnUse">
              <stop offset="0%" stopColor="#4338CA" />
              <stop offset="55%" stopColor="#5B4BFF" />
              <stop offset="100%" stopColor="#818CF8" />
            </linearGradient>
          </defs>
          <rect x="3.5" y="3.5" width="17" height="4.4" rx="2.2" fill={`url(#${gradId})`} />
          <rect x="3.5" y="9.8" width="17" height="4.4" rx="2.2" fill={`url(#${gradId})`} />
          <rect x="3.5" y="16.1" width="17" height="4.4" rx="2.2" fill={`url(#${gradId})`} />
        </>
      ) : (
        <>
          <rect x="3.5" y="3.5" width="17" height="4.4" rx="2.2" stroke="currentColor" strokeWidth="1.75" />
          <rect x="3.5" y="9.8" width="17" height="4.4" rx="2.2" stroke="currentColor" strokeWidth="1.75" />
          <rect x="3.5" y="16.1" width="17" height="4.4" rx="2.2" stroke="currentColor" strokeWidth="1.75" />
        </>
      )}
    </svg>
  );
};

/** 2. Explore ("The Discovery"): Geometric compass circle & diagonal needle */
export const VybeExploreIcon: React.FC<IconProps> = ({ size = 21, active = false, className = '' }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" className={className} aria-hidden="true">
    <circle cx="12" cy="12" r="9" stroke="currentColor" strokeWidth="1.85" />
    <path
      d="M15.9 8.1L13.1 13.1L8.1 15.9L10.9 10.9L15.9 8.1Z"
      fill={active ? 'currentColor' : 'none'}
      stroke="currentColor"
      strokeWidth="1.65"
      strokeLinejoin="round"
    />
    <circle cx="12" cy="12" r="1.1" fill={active ? '#FFFFFF' : 'currentColor'} />
  </svg>
);

/** 4. Inbox ("The Connection"): Speech bubble with 3 dots */
export const VybeInboxIcon: React.FC<IconProps> = ({ size = 21, active = false, className = '' }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" className={className} aria-hidden="true">
    <path
      d="M6 4H18C19.6569 4 21 5.34315 21 7V15C21 16.6569 19.6569 18 18 18H9.5L5.2 20.8L5.7 18H6C4.34315 18 3 16.6569 3 15V7C3 5.34315 4.34315 4 6 4Z"
      fill={active ? 'currentColor' : 'none'}
      stroke="currentColor"
      strokeWidth="1.85"
      strokeLinejoin="round"
    />
    <circle cx="8.5" cy="11" r="1.15" fill={active ? '#FFFFFF' : 'currentColor'} />
    <circle cx="12" cy="11" r="1.15" fill={active ? '#FFFFFF' : 'currentColor'} />
    <circle cx="15.5" cy="11" r="1.15" fill={active ? '#FFFFFF' : 'currentColor'} />
  </svg>
);

/** 5. Reels ("The Motion"): Clapperboard video frame with play triangle */
export const VybeReelsIcon: React.FC<IconProps> = ({ size = 21, active = false, className = '' }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" className={className} aria-hidden="true">
    <rect
      x="3.2"
      y="3.8"
      width="17.6"
      height="16.4"
      rx="3.2"
      fill={active ? 'currentColor' : 'none'}
      stroke="currentColor"
      strokeWidth="1.85"
    />
    <path
      d="M3.6 8.8H20.4M8.8 3.9L10.7 8.8M13.9 3.9L15.8 8.8"
      stroke={active ? '#FFFFFF' : 'currentColor'}
      strokeWidth="1.65"
      strokeLinecap="round"
    />
    <path
      d="M10.4 11.4L15.2 14.3L10.4 17.2V11.4Z"
      fill={active ? '#FFFFFF' : 'currentColor'}
    />
  </svg>
);

/** Reaction 2 — LOVE: Clean geometric heart */
export const VybeHeartGlyph: React.FC<{ size?: number; filled?: boolean; className?: string }> = ({
  size = 20,
  filled = true,
  className = ''
}) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" className={className} aria-hidden="true">
    <path
      d="M12 20.4C6.5 16.3 3.2 12.6 3.2 8.4C3.2 5.4 5.5 3.4 8.2 3.4C10.1 3.4 11.3 4.4 12 5.8C12.7 4.4 13.9 3.4 15.8 3.4C18.5 3.4 20.8 5.4 20.8 8.4C20.8 12.6 17.5 16.3 12 20.4Z"
      fill={filled ? 'currentColor' : 'none'}
      stroke="currentColor"
      strokeWidth="1.85"
      strokeLinejoin="round"
    />
  </svg>
);

/** Reaction 3 — FIRE: Clean flame silhouette with inner cutout */
export const VybeFireGlyph: React.FC<{ size?: number; cutoutColor?: string; className?: string }> = ({
  size = 20,
  cutoutColor = 'var(--vybe-reaction-chip-bg)',
  className = ''
}) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" className={className} aria-hidden="true">
    <path
      d="M12.5 2.4C14.8 5.8 19.4 8.6 19.4 14.3C19.4 18.8 16.1 21.6 12 21.6C7.6 21.6 4.6 18.6 4.6 14.1C4.6 10.8 6.2 8.4 7.8 6.8C7.8 9.4 9 10.3 9.9 10.1C9.5 7 10.6 4.3 12.5 2.4Z"
      fill="currentColor"
    />
    <path
      d="M12 12.7C13.9 14.4 14.8 16 14.8 17.7C14.8 19.6 13.5 20.6 12 20.6C10.5 20.6 9.2 19.6 9.2 17.7C9.2 16 10.2 14.4 12 12.7Z"
      fill={cutoutColor}
    />
  </svg>
);

/** Reaction 4 — HAHA: Laughing face + subtle 4-point sparkle */
export const VybeHahaGlyph: React.FC<{ size?: number; className?: string }> = ({
  size = 20,
  className = ''
}) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" className={className} aria-hidden="true">
    <path
      d="M19.4 11.4C19.8 15.8 16.5 19.7 12.1 20.1C7.6 20.5 3.6 17.2 3.2 12.7C2.8 8.2 6.1 4.2 10.6 3.8C12 3.7 13.3 3.9 14.4 4.4"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
    />
    <path
      d="M7.2 10.5C7.8 9.6 9.2 9.6 9.8 10.5M12.9 10.5C13.5 9.6 14.9 9.6 15.5 10.5"
      stroke="currentColor"
      strokeWidth="1.65"
      strokeLinecap="round"
    />
    <path
      d="M7.5 13.6H15.2C14.9 17.3 7.8 17.3 7.5 13.6Z"
      fill="currentColor"
    />
    <path
      d="M19.2 2.4L19.9 4.3L21.8 5L19.9 5.7L19.2 7.6L18.5 5.7L16.6 5L18.5 4.3L19.2 2.4Z"
      fill="currentColor"
    />
  </svg>
);

/** Reaction 5 — WOW: Surprised solid circle face with eyes and O-mouth */
export const VybeWowGlyph: React.FC<{ size?: number; cutoutColor?: string; className?: string }> = ({
  size = 20,
  cutoutColor = 'var(--vybe-reaction-chip-bg)',
  className = ''
}) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" className={className} aria-hidden="true">
    <circle cx="12" cy="12" r="9.2" fill="currentColor" />
    <circle cx="8.7" cy="9.6" r="1.55" fill={cutoutColor} />
    <circle cx="15.3" cy="9.6" r="1.55" fill={cutoutColor} />
    <ellipse cx="12" cy="15.6" rx="2" ry="2.75" fill={cutoutColor} />
  </svg>
);

/** Reaction 6 — 100: Clean tilted "100" badge with double underline */
export const VybeHundredGlyph: React.FC<{ size?: number; className?: string }> = ({
  size = 20,
  className = ''
}) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" className={className} aria-hidden="true">
    <g transform="rotate(-7 12 12)">
      <path
        d="M3.8 7.3L5.6 5.4V14.1"
        stroke="currentColor"
        strokeWidth="2.05"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <ellipse cx="10.6" cy="9.8" rx="2.4" ry="4.3" stroke="currentColor" strokeWidth="2.05" />
      <ellipse cx="17.6" cy="9.8" rx="2.4" ry="4.3" stroke="currentColor" strokeWidth="2.05" />
      <path
        d="M3.8 17.2L20.2 16.7M4.6 19.9L19.1 19.4"
        stroke="currentColor"
        strokeWidth="1.9"
        strokeLinecap="round"
      />
    </g>
  </svg>
);
