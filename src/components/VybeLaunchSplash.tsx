import React, { useState, useEffect } from 'react';

export const VybeLaunchSplash: React.FC<{ onComplete: () => void }> = ({ onComplete }) => {
  const [isVisible, setIsVisible] = useState(true);
  const [isFading, setIsFading] = useState(false);

  useEffect(() => {
    // 1.2 seconds display duration for optimal launch experience
    const timer = setTimeout(() => {
      setIsFading(true);
      const fadeTimer = setTimeout(() => {
        setIsVisible(false);
        onComplete();
      }, 350);
      return () => clearTimeout(fadeTimer);
    }, 1200);

    return () => clearTimeout(timer);
  }, [onComplete]);

  if (!isVisible) return null;

  return (
    <div
      aria-label="VYBE by NR NEXT Launch Splash"
      className={`fixed inset-0 z-50 bg-black flex flex-col items-center justify-center transition-opacity duration-350 ${
        isFading ? 'opacity-0' : 'opacity-100'
      }`}
    >
      {/* Subtle ambient gradient lighting */}
      <div className="absolute inset-0 pointer-events-none overflow-hidden">
        <div className="absolute -top-32 -left-32 w-96 h-96 bg-blue-600/15 rounded-full blur-3xl" />
        <div className="absolute -bottom-32 -right-32 w-96 h-96 bg-purple-600/15 rounded-full blur-3xl" />
      </div>

      <div className="relative z-10 flex flex-col items-center animate-fade-in space-y-6">
        {/* Refined V Symbol */}
        <div className="w-20 h-20 rounded-2xl bg-gradient-to-br from-cyan-500 via-blue-600 to-purple-600 p-[2px] shadow-2xl shadow-blue-500/20 flex items-center justify-center">
          <div className="w-full h-full rounded-[14px] bg-black flex items-center justify-center">
            <svg
              className="w-10 h-10 text-transparent bg-clip-text bg-gradient-to-r from-cyan-400 via-blue-500 to-purple-500"
              viewBox="0 0 24 24"
              fill="none"
              stroke="url(#vybeLaunchGrad)"
              strokeWidth="2.5"
              strokeLinecap="round"
              strokeLinejoin="round"
            >
              <defs>
                <linearGradient id="vybeLaunchGrad" x1="0%" y1="0%" x2="100%" y2="100%">
                  <stop offset="0%" stopColor="#00F0FF" />
                  <stop offset="50%" stopColor="#2563EB" />
                  <stop offset="100%" stopColor="#9333EA" />
                </linearGradient>
              </defs>
              <path d="M4 6l8 12 8-12" />
            </svg>
          </div>
        </div>

        {/* Wordmark & Official Branding */}
        <div className="text-center space-y-1.5">
          <h1 className="text-3xl font-extrabold tracking-tight brand-font text-white">
            VYBE
          </h1>
          <p className="text-[11px] font-bold tracking-[0.25em] uppercase text-white/50">
            BY NR NEXT
          </p>
        </div>
      </div>
    </div>
  );
};
