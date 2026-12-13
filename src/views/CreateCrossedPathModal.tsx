import React, { useState } from 'react';
import { Compass, X, MapPin, Send, Shield } from 'lucide-react';
import { useVybe } from '../context/VybeContext';

export const CreateCrossedPathModal: React.FC = () => {
  const { closeModal, createCrossedPath } = useVybe();

  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [broadLocation, setBroadLocation] = useState('Bandra West, Mumbai');
  const [venue, setVenue] = useState('');
  const [type, setType] = useState<'MISSED_CONNECTION' | 'VENUE_EVENT' | 'BROAD_NEARBY'>('MISSED_CONNECTION');
  const [isAnonymous, setIsAnonymous] = useState(true);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim() || !description.trim()) return;

    createCrossedPath({
      title: title.trim(),
      description: description.trim(),
      broadLocation: broadLocation.trim(),
      venueOrEventName: venue.trim() || undefined,
      type,
      isAnonymous,
      tags: ['missedconnection', 'mumbai']
    });
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/85 backdrop-blur-xl animate-fade-in">
      <div className="relative w-full max-w-lg max-h-[90vh] overflow-y-auto bg-[var(--vybe-surface)] border border-[var(--vybe-border)] rounded-3xl shadow-2xl p-6 text-[var(--vybe-text)] no-scrollbar space-y-5">
        
        {/* Header */}
        <div className="flex items-center justify-between pb-3 border-b border-[var(--vybe-border)]">
          <div className="flex items-center gap-2.5">
            <div className="p-2 rounded-xl bg-[var(--vybe-elevated)] text-[var(--vybe-text)] border border-[var(--vybe-border)]">
              <Compass className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-lg font-bold brand-font text-[var(--vybe-text)]">Post Crossed Path Encounter</h2>
              <p className="text-xs text-[var(--vybe-text-secondary)]">Describe a moment or missed connection safely</p>
            </div>
          </div>
          <button onClick={closeModal} aria-label="Close modal" className="p-2 text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] rounded-lg">
            <X className="w-5 h-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          
          <div>
            <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1">Encounter Type</label>
            <div className="grid grid-cols-3 gap-2">
              {[
                { id: 'MISSED_CONNECTION', label: 'Missed Connection' },
                { id: 'VENUE_EVENT', label: 'Venue / Gig' },
                { id: 'BROAD_NEARBY', label: 'Broad Nearby' }
              ].map(t => (
                <button
                  key={t.id}
                  type="button"
                  onClick={() => setType(t.id as any)}
                  className={`p-2 rounded-xl text-xs font-semibold transition-all border ${
                    type === t.id 
                      ? 'bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] border-transparent font-bold' 
                      : 'bg-[var(--vybe-elevated)] border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)]'
                  }`}
                >
                  {t.label}
                </button>
              ))}
            </div>
          </div>

          <div>
            <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1">Catchy Title</label>
            <input 
              type="text"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="e.g. Green jacket reading at Blue Tokai"
              className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] placeholder-[var(--vybe-text-muted)] focus:outline-none focus:border-[var(--vybe-accent)]"
            />
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1">Broad Neighborhood</label>
              <input 
                type="text"
                value={broadLocation}
                onChange={(e) => setBroadLocation(e.target.value)}
                placeholder="e.g. Indiranagar, Bengaluru"
                className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] placeholder-[var(--vybe-text-muted)] focus:outline-none focus:border-[var(--vybe-accent)]"
              />
            </div>
            <div>
              <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1">Venue / Cafe Name (Optional)</label>
              <input 
                type="text"
                value={venue}
                onChange={(e) => setVenue(e.target.value)}
                placeholder="e.g. Third Wave Coffee"
                className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] placeholder-[var(--vybe-text-muted)] focus:outline-none focus:border-[var(--vybe-accent)]"
              />
            </div>
          </div>

          <div>
            <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1">Description of the Encounter</label>
            <textarea 
              rows={4}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Describe the context, what you noticed, or shared a smile about..."
              className="w-full p-3.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] placeholder-[var(--vybe-text-muted)] focus:outline-none focus:border-[var(--vybe-accent)] resize-none"
            />
          </div>

          <div className="flex items-center justify-between p-3 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)]">
            <span className="text-xs text-[var(--vybe-text-secondary)]">Post anonymously (hides your handle)</span>
            <input 
              type="checkbox"
              checked={isAnonymous}
              onChange={(e) => setIsAnonymous(e.target.checked)}
              className="w-4 h-4 accent-[var(--vybe-accent)]"
            />
          </div>

          <button
            type="submit"
            disabled={!title.trim() || !description.trim()}
            className="w-full py-3 bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] disabled:opacity-50 font-bold text-xs rounded-full shadow-lg flex items-center justify-center gap-2 hover:opacity-90 transition-opacity"
          >
            <Send className="w-4 h-4" />
            <span>Publish Crossed Path (Expires in 72h)</span>
          </button>

        </form>

      </div>
    </div>
  );
};
