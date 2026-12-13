import React, { useState } from 'react';
import { Shield, Users, Mic, MicOff, Send, X, Sparkles } from 'lucide-react';
import { useVybe } from '../context/VybeContext';

export const UnloadModal: React.FC = () => {
  const { selectedUnloadRoom, sendUnloadMessage, closeModal, unloadRooms, joinUnloadRoom } = useVybe();

  const [messageText, setMessageText] = useState('');
  const [isAnonymous, setIsAnonymous] = useState(true);
  const [isMicMuted, setIsMicMuted] = useState(true);

  const room = selectedUnloadRoom || unloadRooms[0];

  if (!room) {
    return (
      <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-md animate-fade-in">
        <div className="relative w-full max-w-md bg-[var(--vybe-surface)] border border-[var(--vybe-border)] rounded-3xl shadow-2xl p-6 text-[var(--vybe-text)] text-center space-y-4">
          <div className="w-12 h-12 rounded-2xl bg-[var(--vybe-elevated)] text-[var(--vybe-text)] border border-[var(--vybe-border)] flex items-center justify-center mx-auto">
            <Users className="w-6 h-6" />
          </div>
          <div className="space-y-1">
            <h3 className="font-bold text-base text-[var(--vybe-text)]">No Active Unload Rooms</h3>
            <p className="text-xs text-[var(--vybe-text-secondary)]">
              There are no live Unload rooms available right now. Check back soon.
            </p>
          </div>
          <button
            type="button"
            onClick={closeModal}
            className="w-full py-2.5 rounded-xl bg-[var(--vybe-elevated)] hover:bg-[var(--vybe-border)] text-[var(--vybe-text)] text-xs font-bold transition-colors cursor-pointer"
          >
            Close
          </button>
        </div>
      </div>
    );
  }

  const handleSend = (e: React.FormEvent) => {
    e.preventDefault();
    if (messageText.trim() && room) {
      sendUnloadMessage(room.id, messageText, isAnonymous);
      setMessageText('');
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-md animate-fade-in" onClick={closeModal}>
      <div
        role="dialog"
        aria-modal="true"
        aria-label="Unload Voice Room"
        onClick={(e) => e.stopPropagation()}
        className="relative w-full max-w-xl h-[85vh] flex flex-col bg-[var(--vybe-surface)] border border-[var(--vybe-border)] rounded-3xl shadow-2xl overflow-hidden text-[var(--vybe-text)]"
      >
        {/* Header */}
        <div className="p-4 bg-[var(--vybe-surface)] border-b border-[var(--vybe-border)] flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="p-2 rounded-xl bg-[var(--vybe-elevated)] text-[var(--vybe-text)] border border-[var(--vybe-border)]">
              <Users className="w-5 h-5" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h3 className="font-bold text-sm text-[var(--vybe-text)]">{room.title}</h3>
                <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-[var(--vybe-text-secondary)]">
                  {room.roomCode}
                </span>
              </div>
              <p className="text-[11px] text-[var(--vybe-text-secondary)]">
                {room.activeListenersCount} active listeners • {room.mode}
              </p>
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

        {/* Zero-Recording Safety Banner */}
        <div className="p-2.5 px-4 bg-emerald-500/10 border-b border-emerald-500/20 text-emerald-400 text-[11px] flex items-center gap-2">
          <Shield className="w-4 h-4 shrink-0 text-emerald-400" />
          <span>{room.safetyNotice}</span>
        </div>

        {/* Room Switcher Pills */}
        <div className="p-2 px-4 bg-[var(--vybe-surface)] flex items-center gap-2 overflow-x-auto no-scrollbar border-b border-[var(--vybe-border)]">
          {unloadRooms.map(r => (
            <button
              key={r.id}
              type="button"
              onClick={() => joinUnloadRoom(r)}
              className={`px-3 py-1 rounded-full text-[11px] font-semibold whitespace-nowrap transition-colors cursor-pointer ${
                r.id === room.id 
                  ? 'bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] font-bold' 
                  : 'bg-[var(--vybe-elevated)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] border border-[var(--vybe-border)]'
              }`}
            >
              #{r.topicTag}
            </button>
          ))}
        </div>

        {/* Message Stream */}
        <div className="flex-1 overflow-y-auto p-4 space-y-3 bg-[var(--vybe-bg)]/40 no-scrollbar">
          {room.recentMessages.length === 0 ? (
            <div className="text-center py-12 text-[var(--vybe-text-secondary)] text-xs space-y-2">
              <Sparkles className="w-6 h-6 mx-auto text-[var(--vybe-active-violet)] opacity-80" />
              <p>The space is quiet. Speak your truth or listen in silence.</p>
            </div>
          ) : (
            room.recentMessages.map(msg => (
              <div key={msg.id} className={`flex flex-col ${msg.isMe ? 'items-end' : 'items-start'}`}>
                <div className={`max-w-[85%] p-3 rounded-2xl text-xs ${
                  msg.isMe 
                    ? 'bg-[var(--vybe-elevated)] border border-[var(--vybe-accent)]/40 text-[var(--vybe-text)] rounded-br-xs' 
                    : 'bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text)] rounded-bl-xs'
                }`}>
                  <div className="flex items-center justify-between gap-4 mb-1 text-[10px] text-[var(--vybe-text-secondary)]">
                    <span className="font-bold">{msg.senderName}</span>
                    <span>{msg.timestamp}</span>
                  </div>
                  <p className="leading-relaxed">{msg.text}</p>
                </div>
              </div>
            ))
          )}
        </div>

        {/* Bottom Voice & Text Bar */}
        <div className="p-3 bg-[var(--vybe-surface)] border-t border-[var(--vybe-border)] space-y-2">
          <div className="flex items-center justify-between text-xs px-1">
            <label className="flex items-center gap-2 cursor-pointer text-[var(--vybe-text-secondary)]">
              <input 
                type="checkbox" 
                checked={isAnonymous} 
                onChange={(e) => setIsAnonymous(e.target.checked)}
                className="rounded accent-[var(--vybe-accent)]" 
              />
              <span className="text-[11px]">Send anonymously</span>
            </label>
            <button
              type="button"
              onClick={() => setIsMicMuted(!isMicMuted)}
              className={`flex items-center gap-1.5 px-3 py-1 rounded-full text-[11px] font-semibold border transition-all cursor-pointer ${
                isMicMuted 
                  ? 'bg-red-500/10 border-red-500/30 text-red-400' 
                  : 'bg-emerald-500/20 border-emerald-500/50 text-emerald-400 animate-pulse'
              }`}
            >
              {isMicMuted ? <MicOff className="w-3.5 h-3.5" /> : <Mic className="w-3.5 h-3.5" />}
              <span>{isMicMuted ? 'Mic Muted' : 'Speaking Live'}</span>
            </button>
          </div>

          <form onSubmit={handleSend} className="flex items-center gap-2">
            <input 
              type="text"
              value={messageText}
              onChange={(e) => setMessageText(e.target.value)}
              placeholder="Unload whatever is on your chest safely..."
              className="flex-1 px-4 py-2.5 bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] rounded-xl text-xs text-[var(--vybe-text)] focus:outline-none focus:border-[var(--vybe-accent)] placeholder:text-[var(--vybe-text-muted)]"
            />
            <button
              type="submit"
              disabled={!messageText.trim()}
              className="p-2.5 bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] disabled:opacity-40 rounded-xl shadow cursor-pointer transition-opacity"
            >
              <Send className="w-4 h-4" />
            </button>
          </form>
        </div>

      </div>
    </div>
  );
};
