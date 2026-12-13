import React, { useState, useEffect, useRef } from 'react';
import { Bell } from 'lucide-react';

interface VybeNotificationBellProps {
  unreadCount: number;
  onClick: () => void;
  className?: string;
  testId?: string;
}

/**
 * Signature VYBE Notification Bell Button matching Android VybeNotificationBellButton:
 * - 48x48dp minimum touch target
 * - 38px circular elevated backing with border
 * - Outline bell SVG
 * - 1 gentle bell swing on session restore/login with unread
 * - 2 gentle bell swings on new notification arrival
 * - Static when 0 unread
 * - High-contrast VYBE accent unread pill
 */
export const VybeNotificationBell: React.FC<VybeNotificationBellProps> = ({
  unreadCount,
  onClick,
  className = '',
  testId = 'workspace_notifications_button'
}) => {
  const [animationClass, setAnimationClass] = useState<string>('');
  const prevCountRef = useRef<number>(-1);
  const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    const prev = prevCountRef.current;
    if (prev === -1) {
      // First mount / session restore with unread notifications: 1 gentle bell swing
      if (unreadCount > 0) {
        setAnimationClass('vybe-bell-swing-1');
        timerRef.current = setTimeout(() => setAnimationClass(''), 600);
      }
    } else if (unreadCount > prev) {
      // Genuinely new notification arrival: 2 gentle bell swings
      setAnimationClass('vybe-bell-swing-2');
      if (timerRef.current) clearTimeout(timerRef.current);
      timerRef.current = setTimeout(() => setAnimationClass(''), 1000);
    } else if (unreadCount === 0) {
      setAnimationClass('');
    }
    prevCountRef.current = unreadCount;

    return () => {
      if (timerRef.current) clearTimeout(timerRef.current);
    };
  }, [unreadCount]);

  return (
    <button
      type="button"
      onClick={onClick}
      data-testid={testId}
      aria-label={`Notifications${unreadCount > 0 ? ` (${unreadCount} unread)` : ''}`}
      title="Notifications"
      className={`relative w-12 h-12 min-w-[48px] min-h-[48px] rounded-full flex items-center justify-center cursor-pointer transition-transform active:scale-95 ${className}`}
    >
      <div
        className={`w-[38px] h-[38px] rounded-full bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] flex items-center justify-center text-[var(--vybe-text)] ${animationClass}`}
      >
        <Bell className="w-[19px] h-[19px] stroke-[1.8]" />
      </div>

      {unreadCount > 0 && (
        <span
          data-testid="notification_unread_badge"
          className="absolute top-1 right-1 min-w-[16px] h-[16px] px-1 rounded-full bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-[9px] font-bold flex items-center justify-center shadow-sm"
        >
          {unreadCount > 99 ? '99+' : unreadCount}
        </span>
      )}
    </button>
  );
};
