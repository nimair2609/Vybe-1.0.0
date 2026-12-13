import React from 'react';
import { PhoneOff, Mic, MicOff, Video, VideoOff } from 'lucide-react';
import { useVybe } from '../context/VybeContext';
import { VybeAvatar } from '../components/OptimizedImage';

export const CallModal: React.FC = () => {
  const { callState, endCall, toggleCallMute, toggleCallCamera } = useVybe();

  if (!callState.isActive || !callState.peerUser) return null;

  const formatDuration = (sec: number) => {
    const mins = Math.floor(sec / 60);
    const s = sec % 60;
    return `${mins.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}`;
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/90 backdrop-blur-2xl animate-fade-in">
      <div className="relative w-full max-w-sm h-[600px] flex flex-col justify-between items-center bg-[var(--vybe-surface)] border border-[var(--vybe-border)] rounded-3xl shadow-2xl p-8 text-[var(--vybe-text)] overflow-hidden">
        {/* Top Info */}
        <div className="text-center space-y-1 z-10">
          <span className="text-[11px] font-bold uppercase tracking-widest text-[var(--vybe-active-violet)]">
            {callState.isVideo ? 'VYBE Video Call' : 'VYBE Voice Call'}
          </span>
          <h2 className="text-2xl font-bold brand-font text-[var(--vybe-text)]">{callState.peerUser.displayName}</h2>
          <p className="text-xs text-[var(--vybe-text-secondary)] font-mono">@{callState.peerUser.username}</p>
          <div className="pt-2">
            <span className="px-3 py-1 rounded-full bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs font-mono font-semibold text-emerald-400">
              {formatDuration(callState.durationSeconds)}
            </span>
          </div>
        </div>

        {/* Center Pulsing Avatar */}
        <div className="relative flex items-center justify-center my-auto">
          <div className="w-40 h-40 rounded-full bg-[var(--vybe-active-violet)]/20 animate-ping absolute inset-0 opacity-40" />
          <div className="w-36 h-36 rounded-full bg-[var(--vybe-elevated)] border-2 border-[var(--vybe-active-violet)] p-1 shadow-2xl z-10 overflow-hidden">
            <VybeAvatar
              src={callState.peerUser.avatarUrl}
              name={callState.peerUser.displayName}
              username={callState.peerUser.username}
              size={136}
              className="w-full h-full"
              textClassName="text-3xl"
            />
          </div>
        </div>

        {/* Bottom Interactive Controls */}
        <div className="w-full flex items-center justify-around z-10 pt-4 border-t border-[var(--vybe-border)]">
          {/* Mute */}
          <button
            type="button"
            onClick={toggleCallMute}
            aria-label={callState.isMuted ? 'Unmute microphone' : 'Mute microphone'}
            className={`p-4 rounded-full transition-all cursor-pointer ${
              callState.isMuted
                ? 'bg-red-500/20 text-red-400 border border-red-500/40'
                : 'bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-[var(--vybe-text)] hover:border-[var(--vybe-text-secondary)]'
            }`}
          >
            {callState.isMuted ? <MicOff className="w-5 h-5" /> : <Mic className="w-5 h-5" />}
          </button>

          {/* Camera Toggle */}
          {callState.isVideo && (
            <button
              type="button"
              onClick={toggleCallCamera}
              aria-label={callState.isCameraOff ? 'Turn on camera' : 'Turn off camera'}
              className={`p-4 rounded-full transition-all cursor-pointer ${
                callState.isCameraOff
                  ? 'bg-red-500/20 text-red-400 border border-red-500/40'
                  : 'bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-[var(--vybe-text)] hover:border-[var(--vybe-text-secondary)]'
              }`}
            >
              {callState.isCameraOff ? <VideoOff className="w-5 h-5" /> : <Video className="w-5 h-5" />}
            </button>
          )}

          {/* End Call Button */}
          <button
            type="button"
            onClick={endCall}
            aria-label="End call"
            className="p-4 rounded-full bg-red-600 hover:bg-red-700 text-white keep-white shadow-xl shadow-red-600/40 transition-transform active:scale-90 cursor-pointer"
          >
            <PhoneOff className="w-6 h-6 stroke-[2.5]" />
          </button>
        </div>
      </div>
    </div>
  );
};
