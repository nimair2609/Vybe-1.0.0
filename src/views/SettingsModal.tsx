import React, { useState, useEffect } from 'react';
import {
  Settings, X, Moon, Sun, Bell, Shield,
  RefreshCw, CheckCircle2, RotateCcw, AlertTriangle,
  Sparkles, HardDrive, Trash2, Smartphone, ExternalLink,
  LogOut, LogIn, Loader2, LifeBuoy, Scale, Send, ChevronDown, ChevronUp
} from 'lucide-react';
import { useVybe } from '../context/VybeContext';
import { VybeAvatar } from '../components/OptimizedImage';
import {
  DEFAULT_GITHUB_REPO, INSTALLED_VERSION, INSTALLED_VERSION_CODE
} from '../services/githubUpdater';
import {
  isVerifiedAdminSession,
  fetchMySupportTickets,
  createSupportTicket,
  replyToSupportTicketUser,
  fetchMyModerationAppeals,
  submitModerationAppeal
} from '../services/supabaseService';
import {
  ModerationAppealItem,
  ModerationAppealTargetType,
  SupportTicketCategory,
  SupportTicketItem
} from '../types';
import {
  WebCacheStats,
  getWebCacheStats,
  clearWebImageCache,
  clearWebVideoCache,
  clearWebTempCache,
  clearAllWebDisposableCache,
  formatWebBytes
} from '../utils/cacheManager';

export const SettingsModal: React.FC = () => {
  const {
    closeModal, currentUser, githubRepo, setGithubRepo,
    updateInfo, isCheckingUpdates, updateError, checkForUpdates,
    resetGithubRepo, openModal, themeMode, setThemeMode,
    openAuthModal, signOut
  } = useVybe();
  const [confirmSignOut, setConfirmSignOut] = useState(false);
  const [isSigningOut, setIsSigningOut] = useState(false);

  const [inputRepo, setInputRepo] = useState(githubRepo);
  const [notificationsEnabled, setNotificationsEnabled] = useState(true);
  const [cacheStats, setCacheStats] = useState<WebCacheStats | null>(null);
  const [cacheStatusMessage, setCacheStatusMessage] = useState<string | null>(null);

  // Support Desk & Appeals state
  const [supportExpanded, setSupportExpanded] = useState(false);
  const [supportTab, setSupportTab] = useState<'TICKETS' | 'APPEALS'>('TICKETS');
  const [myTickets, setMyTickets] = useState<SupportTicketItem[]>([]);
  const [myAppeals, setMyAppeals] = useState<ModerationAppealItem[]>([]);
  const [loadingSupport, setLoadingSupport] = useState(false);
  const [ticketCategory, setTicketCategory] = useState<SupportTicketCategory>('GENERAL');
  const [ticketSubject, setTicketSubject] = useState('');
  const [ticketDescription, setTicketDescription] = useState('');
  const [ticketReplyDrafts, setTicketReplyDrafts] = useState<Record<string, string>>({});
  const [appealTargetType, setAppealTargetType] = useState<ModerationAppealTargetType>('ACCOUNT');
  const [appealTargetId, setAppealTargetId] = useState('');
  const [appealReason, setAppealReason] = useState('');
  const [appealEvidence, setAppealEvidence] = useState('');
  const [supportFeedback, setSupportFeedback] = useState<{ tone: 'ok' | 'err'; text: string } | null>(null);
  const [isSubmittingSupport, setIsSubmittingSupport] = useState(false);

  const loadSupportAndAppeals = async (uid: string) => {
    setLoadingSupport(true);
    try {
      const [tix, app] = await Promise.all([
        fetchMySupportTickets(uid),
        fetchMyModerationAppeals(uid)
      ]);
      setMyTickets(tix);
      setMyAppeals(app);
    } finally {
      setLoadingSupport(false);
    }
  };

  useEffect(() => {
    getWebCacheStats().then(setCacheStats).catch(() => {});
  }, []);

  useEffect(() => {
    if (supportExpanded && currentUser?.id) {
      loadSupportAndAppeals(currentUser.id);
    }
  }, [supportExpanded, currentUser?.id]);

  const handleUpdateCheck = () => {
    if (inputRepo.trim()) {
      setGithubRepo(inputRepo.trim());
      checkForUpdates(inputRepo.trim());
    }
  };

  const handleResetRepo = () => {
    setInputRepo(DEFAULT_GITHUB_REPO);
    resetGithubRepo();
    checkForUpdates(DEFAULT_GITHUB_REPO);
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm animate-fade-in"
      onClick={closeModal}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-label="VYBE Settings"
        onClick={(e) => e.stopPropagation()}
        className="relative w-full max-w-xl max-h-[90vh] overflow-y-auto bg-[var(--vybe-surface)] border border-[var(--vybe-border)] rounded-3xl shadow-2xl p-6 text-[var(--vybe-text)] no-scrollbar space-y-5"
      >
        {/* Header */}
        <div className="flex items-center justify-between pb-3 border-b border-[var(--vybe-border)]">
          <div className="flex items-center gap-2.5">
            <div className="p-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-[var(--vybe-text)]">
              <Settings className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-lg font-bold brand-font text-[var(--vybe-text)]">VYBE Settings</h2>
              <p className="text-xs text-[var(--vybe-text-secondary)]">
                Appearance, cache storage, updates & account verification
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={closeModal}
            aria-label="Close settings"
            className="p-2 text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] hover:bg-[var(--vybe-elevated)] rounded-lg"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Account & Session */}
        <div className="p-4 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-3">
          <div className="flex items-center justify-between gap-3">
            {currentUser ? (
              <>
                <div className="flex items-center gap-3 min-w-0">
                  <VybeAvatar
                    src={currentUser.avatarUrl}
                    name={currentUser.displayName || currentUser.username}
                    size={40}
                    className="w-10 h-10 shrink-0"
                  />
                  <div className="min-w-0">
                    <p className="text-xs font-bold text-[var(--vybe-text)] truncate">{currentUser.displayName}</p>
                    <p className="text-[11px] text-[var(--vybe-text-secondary)] truncate">@{currentUser.username}</p>
                  </div>
                </div>
                {!confirmSignOut && (
                  <button
                    type="button"
                    onClick={() => setConfirmSignOut(true)}
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-red-500/12 border border-red-500/30 text-red-500 text-xs font-bold hover:bg-red-500/20 shrink-0"
                  >
                    <LogOut className="w-3.5 h-3.5" />
                    <span>Sign Out</span>
                  </button>
                )}
              </>
            ) : (
              <>
                <div>
                  <p className="text-xs font-bold text-[var(--vybe-text)]">Not signed in</p>
                  <p className="text-[11px] text-[var(--vybe-text-secondary)]">Sign in to sync posts, stories & messages</p>
                </div>
                <button
                  type="button"
                  onClick={() => {
                    closeModal();
                    openAuthModal('Sign in to your VYBE account.', 'LOGIN');
                  }}
                  className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-xl bg-[var(--vybe-accent)] text-white keep-white text-xs font-bold shrink-0"
                >
                  <LogIn className="w-3.5 h-3.5" />
                  <span>Sign In</span>
                </button>
              </>
            )}
          </div>
          {confirmSignOut && currentUser && (
            <div className="p-3 rounded-xl bg-red-500/10 border border-red-500/30 flex items-center justify-between gap-2">
              <span className="text-xs text-red-400 font-medium">Sign out of @{currentUser.username} on this device?</span>
              <div className="flex items-center gap-2 shrink-0">
                <button
                  type="button"
                  disabled={isSigningOut}
                  onClick={() => setConfirmSignOut(false)}
                  className="px-2.5 py-1 rounded-lg bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-xs font-semibold text-[var(--vybe-text)]"
                >
                  Cancel
                </button>
                <button
                  type="button"
                  disabled={isSigningOut}
                  onClick={async () => {
                    setIsSigningOut(true);
                    await signOut();
                    setIsSigningOut(false);
                    setConfirmSignOut(false);
                  }}
                  className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-red-600 text-white keep-white text-xs font-bold disabled:opacity-50"
                >
                  {isSigningOut && <Loader2 className="w-3 h-3 animate-spin" />}
                  <span>Confirm</span>
                </button>
              </div>
            </div>
          )}
        </div>

        {/* Appearance / Theme Mode */}
        <div className="p-4 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-3">
          <h4 className="text-xs font-bold text-[var(--vybe-text-secondary)] uppercase tracking-wider">
            Appearance
          </h4>
          <div className="grid grid-cols-2 gap-2.5">
            <button
              type="button"
              onClick={() => setThemeMode('dark')}
              className={`flex items-center justify-center gap-2 py-2.5 px-3 rounded-xl border text-xs font-bold transition-all ${
                themeMode === 'dark'
                  ? 'bg-[var(--vybe-accent-soft)] border-[var(--vybe-accent)] text-[var(--vybe-accent)]'
                  : 'bg-[var(--vybe-surface)] border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)]'
              }`}
            >
              <Moon className="w-4 h-4" />
              <span>Dark Mode</span>
            </button>
            <button
              type="button"
              onClick={() => setThemeMode('light')}
              className={`flex items-center justify-center gap-2 py-2.5 px-3 rounded-xl border text-xs font-bold transition-all ${
                themeMode === 'light'
                  ? 'bg-[var(--vybe-accent-soft)] border-[var(--vybe-accent)] text-[var(--vybe-accent)]'
                  : 'bg-[var(--vybe-surface)] border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)]'
              }`}
            >
              <Sun className="w-4 h-4" />
              <span>Light Mode</span>
            </button>
          </div>
        </div>

        {/* GitHub Update Section Card */}
        <div className="p-4 sm:p-5 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-4">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-3">
              <div className="p-2.5 rounded-xl bg-[var(--vybe-accent-soft)] text-[var(--vybe-accent)]">
                <RefreshCw className={`w-5 h-5 ${isCheckingUpdates ? 'animate-spin' : ''}`} />
              </div>
              <div>
                <h3 className="font-bold text-sm text-[var(--vybe-text)]">VYBE Software Update</h3>
                <p className="text-xs text-[var(--vybe-text-secondary)]">
                  Installed: <span className="text-[var(--vybe-accent)] font-semibold">v{INSTALLED_VERSION}</span>{' '}
                  (build {INSTALLED_VERSION_CODE})
                </p>
              </div>
            </div>
            <span className="text-[10px] uppercase tracking-wider px-2.5 py-0.5 rounded-full bg-emerald-500/12 border border-emerald-500/30 text-emerald-600 dark:text-emerald-400 font-bold">
              GitHub Sync
            </span>
          </div>

          <div className="space-y-1.5">
            <label className="text-xs font-semibold text-[var(--vybe-text-secondary)]">
              GitHub Release Repository
            </label>
            <div className="flex items-center gap-2">
              <input
                type="text"
                value={inputRepo}
                onChange={(e) => setInputRepo(e.target.value)}
                placeholder={DEFAULT_GITHUB_REPO}
                className="flex-1 px-3.5 py-2 bg-[var(--vybe-surface)] border border-[var(--vybe-border)] rounded-xl text-xs text-[var(--vybe-text)] focus:outline-none focus:border-[var(--vybe-accent)]"
              />
              {inputRepo !== DEFAULT_GITHUB_REPO && (
                <button
                  type="button"
                  onClick={handleResetRepo}
                  title="Reset to official repo"
                  className="p-2 bg-[var(--vybe-surface)] border border-[var(--vybe-border)] hover:border-[var(--vybe-accent)] rounded-xl text-[var(--vybe-text-secondary)] transition-colors"
                >
                  <RotateCcw className="w-3.5 h-3.5" />
                </button>
              )}
              <button
                type="button"
                onClick={handleUpdateCheck}
                disabled={isCheckingUpdates || !inputRepo.trim()}
                className="px-4 py-2 bg-[var(--vybe-accent)] text-white keep-white text-xs font-bold rounded-xl shadow-sm disabled:opacity-50 hover:opacity-95"
              >
                {isCheckingUpdates ? 'Checking...' : 'Check Updates'}
              </button>
            </div>
          </div>

          {updateError && (
            <div className="p-3 rounded-xl bg-red-500/10 border border-red-500/30 text-red-500 text-xs flex items-center gap-2">
              <AlertTriangle className="w-4 h-4 shrink-0" />
              <span>{updateError}</span>
            </div>
          )}

          {updateInfo && !isCheckingUpdates && (
            <div className="p-3.5 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] space-y-2.5">
              <div className="flex items-center justify-between text-xs">
                <span className="font-bold text-[var(--vybe-text)]">
                  {updateInfo.isNewerThanInstalled ? 'New Version Found' : 'Latest GitHub Release'}
                </span>
                <span className="font-mono text-[var(--vybe-accent)] font-bold">{updateInfo.tagName}</span>
              </div>
              <p className="text-[11px] text-[var(--vybe-text-secondary)] line-clamp-2">{updateInfo.body}</p>

              <div className="flex items-center gap-2 pt-1">
                <a
                  href={updateInfo.htmlUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="flex-1 py-2 px-3 bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-[var(--vybe-text)] text-xs font-semibold rounded-lg text-center hover:border-[var(--vybe-accent)] transition-colors"
                >
                  Release Notes
                </a>
                {updateInfo.downloadUrl && (
                  <a
                    href={updateInfo.downloadUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="flex-1 py-2 px-3 bg-[var(--vybe-accent)] text-white keep-white text-xs font-bold rounded-lg text-center shadow-sm hover:opacity-95"
                  >
                    Download APK / Asset
                  </a>
                )}
              </div>
            </div>
          )}
        </div>

        {/* Notification Settings */}
        <div className="p-4 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-3">
          <h4 className="text-xs font-bold text-[var(--vybe-text-secondary)] uppercase tracking-wider">
            Notifications
          </h4>
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-3">
              <Bell className="w-4 h-4 text-[var(--vybe-accent)]" />
              <div>
                <p className="text-xs font-semibold text-[var(--vybe-text)]">In-App Notification Banners</p>
                <p className="text-[10px] text-[var(--vybe-text-secondary)]">
                  Direct messages, reactions & release alerts
                </p>
              </div>
            </div>
            <input
              type="checkbox"
              checked={notificationsEnabled}
              onChange={(e) => setNotificationsEnabled(e.target.checked)}
              className="w-4 h-4 accent-[var(--vybe-accent)]"
            />
          </div>
        </div>

        {/* Storage & Cache Reset Manager */}
        <div className="p-4 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-3">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2.5">
              <HardDrive className="w-4 h-4 text-[var(--vybe-accent)]" />
              <div>
                <h4 className="text-xs font-bold text-[var(--vybe-text)] uppercase tracking-wider">
                  Storage & Cache Manager
                </h4>
                <p className="text-[10px] text-[var(--vybe-text-secondary)]">
                  Disposable browser caches only — Supabase data & Auth stay safe
                </p>
              </div>
            </div>
            <span className="text-xs font-bold text-[var(--vybe-accent)]">
              {cacheStats ? formatWebBytes(cacheStats.totalDisposableBytes) : '...'}
            </span>
          </div>

          {cacheStats && (
            <div className="grid grid-cols-3 gap-2 text-center">
              <div className="p-2 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)]">
                <span className="block text-[10px] text-[var(--vybe-text-secondary)]">
                  Images ({cacheStats.imageCachedCount})
                </span>
                <span className="text-xs font-bold text-[var(--vybe-text)]">
                  {formatWebBytes(cacheStats.imageCacheBytes)}
                </span>
              </div>
              <div className="p-2 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)]">
                <span className="block text-[10px] text-[var(--vybe-text-secondary)]">
                  Videos ({cacheStats.videoCachedCount})
                </span>
                <span className="text-xs font-bold text-[var(--vybe-text)]">
                  {formatWebBytes(cacheStats.videoCacheBytes)}
                </span>
              </div>
              <div className="p-2 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)]">
                <span className="block text-[10px] text-[var(--vybe-text-secondary)]">
                  Temp / DB ({cacheStats.indexedDbKeysCount})
                </span>
                <span className="text-xs font-bold text-[var(--vybe-text)]">
                  {formatWebBytes(cacheStats.tempCacheBytes)}
                </span>
              </div>
            </div>
          )}

          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={async () => {
                const next = await clearWebImageCache();
                setCacheStats(next);
                setCacheStatusMessage('Browser image cache cleared.');
              }}
              className="py-2 px-3 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] hover:border-[var(--vybe-accent)] text-xs font-semibold text-[var(--vybe-text)] transition-colors"
            >
              Clear Image Cache
            </button>
            <button
              type="button"
              onClick={async () => {
                const next = await clearWebVideoCache();
                setCacheStats(next);
                setCacheStatusMessage('Video cache cleared.');
              }}
              className="py-2 px-3 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] hover:border-[var(--vybe-accent)] text-xs font-semibold text-[var(--vybe-text)] transition-colors"
            >
              Clear Video Cache
            </button>
            <button
              type="button"
              onClick={async () => {
                const next = await clearWebTempCache();
                setCacheStats(next);
                setCacheStatusMessage('Temporary query & preview caches reset.');
              }}
              className="py-2 px-3 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] hover:border-[var(--vybe-accent)] text-xs font-semibold text-[var(--vybe-text)] transition-colors"
            >
              Clear Temp Cache
            </button>
            <button
              type="button"
              onClick={async () => {
                const next = await clearAllWebDisposableCache();
                setCacheStats(next);
                setCacheStatusMessage('All disposable caches cleared & reinitialized.');
              }}
              className="py-2 px-3 rounded-xl bg-[var(--vybe-accent)] text-white keep-white text-xs font-bold flex items-center justify-center gap-1.5 hover:opacity-95"
            >
              <Trash2 className="w-3.5 h-3.5" />
              <span>Clear All Cache</span>
            </button>
          </div>

          {cacheStatusMessage && (
            <div className="p-2.5 rounded-xl bg-emerald-500/12 border border-emerald-500/30 text-emerald-600 dark:text-emerald-400 text-xs flex items-center gap-2">
              <CheckCircle2 className="w-4 h-4 shrink-0" />
              <span>{cacheStatusMessage}</span>
            </div>
          )}
        </div>

        {/* Verification & Badges Shortcut */}
        <div className="p-4 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] flex items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <Shield className="w-4 h-4 text-amber-500 shrink-0" />
            <div>
              <p className="text-xs font-semibold text-[var(--vybe-text)]">Official Verification Badges</p>
              <p className="text-[10px] text-[var(--vybe-text-secondary)]">
                Blue Verified, VIP Gold, Shop Gold & Worker
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => {
              closeModal();
              openModal('VERIFICATION_CENTER');
            }}
            className="px-3.5 py-1.5 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] hover:border-[var(--vybe-accent)] text-xs font-bold text-[var(--vybe-text)] transition-colors shrink-0"
          >
            Apply
          </button>
        </div>

        {/* Android App Download Link */}
        <div className="p-4 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] flex items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <Smartphone className="w-4 h-4 text-[var(--vybe-accent)] shrink-0" />
            <div>
              <p className="text-xs font-semibold text-[var(--vybe-text)]">VYBE Android App</p>
              <p className="text-[10px] text-[var(--vybe-text-secondary)]">
                Download the latest signed Android APK release
              </p>
            </div>
          </div>
          <a
            href="/download"
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] hover:border-[var(--vybe-accent)] text-xs font-bold text-[var(--vybe-text)] transition-colors shrink-0"
          >
            <span>Get APK</span>
            <ExternalLink className="w-3 h-3" />
          </a>
        </div>

        {/* Support Desk & Moderation Appeals */}
        {currentUser && (
          <div className="rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] overflow-hidden">
            <button
              type="button"
              onClick={() => setSupportExpanded(e => !e)}
              className="w-full p-4 flex items-center justify-between gap-3 text-left hover:bg-[var(--vybe-surface)]/40 transition-colors"
            >
              <div className="flex items-center gap-3">
                <LifeBuoy className="w-4 h-4 text-[var(--vybe-accent)] shrink-0" />
                <div>
                  <p className="text-xs font-semibold text-[var(--vybe-text)]">Support Desk & Moderation Appeals</p>
                  <p className="text-[10px] text-[var(--vybe-text-secondary)]">
                    Submit support tickets, chat with staff, or appeal account/content actions
                  </p>
                </div>
              </div>
              {supportExpanded ? (
                <ChevronUp className="w-4 h-4 text-[var(--vybe-text-secondary)] shrink-0" />
              ) : (
                <ChevronDown className="w-4 h-4 text-[var(--vybe-text-secondary)] shrink-0" />
              )}
            </button>

            {supportExpanded && (
              <div className="p-4 pt-0 space-y-3 border-t border-[var(--vybe-border)]">
                <div className="flex gap-2 pt-3">
                  <button
                    type="button"
                    onClick={() => {
                      setSupportTab('TICKETS');
                      setSupportFeedback(null);
                    }}
                    className={`flex-1 py-1.5 rounded-xl text-xs font-bold flex items-center justify-center gap-1.5 transition-colors ${
                      supportTab === 'TICKETS'
                        ? 'bg-[var(--vybe-accent)] text-white keep-white'
                        : 'bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text-secondary)]'
                    }`}
                  >
                    <LifeBuoy className="w-3.5 h-3.5" />
                    <span>Support Tickets ({myTickets.length})</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setSupportTab('APPEALS');
                      setSupportFeedback(null);
                    }}
                    className={`flex-1 py-1.5 rounded-xl text-xs font-bold flex items-center justify-center gap-1.5 transition-colors ${
                      supportTab === 'APPEALS'
                        ? 'bg-[var(--vybe-accent)] text-white keep-white'
                        : 'bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-[var(--vybe-text-secondary)]'
                    }`}
                  >
                    <Scale className="w-3.5 h-3.5" />
                    <span>Appeals ({myAppeals.length})</span>
                  </button>
                </div>

                {supportFeedback && (
                  <div
                    className={`p-2.5 rounded-xl text-xs border ${
                      supportFeedback.tone === 'ok'
                        ? 'bg-emerald-500/12 border-emerald-500/30 text-emerald-500'
                        : 'bg-red-500/12 border-red-500/30 text-red-500'
                    }`}
                  >
                    {supportFeedback.text}
                  </div>
                )}

                {supportTab === 'TICKETS' ? (
                  <div className="space-y-3">
                    <form
                      onSubmit={async e => {
                        e.preventDefault();
                        if (!currentUser?.id) return;
                        setIsSubmittingSupport(true);
                        setSupportFeedback(null);
                        const res = await createSupportTicket({
                          userId: currentUser.id,
                          category: ticketCategory,
                          subject: ticketSubject,
                          description: ticketDescription
                        });
                        setIsSubmittingSupport(false);
                        if (!res.ok) {
                          setSupportFeedback({ tone: 'err', text: res.error || 'Could not create ticket.' });
                          return;
                        }
                        setTicketSubject('');
                        setTicketDescription('');
                        setSupportFeedback({ tone: 'ok', text: 'Support ticket submitted to VYBE Support Desk.' });
                        loadSupportAndAppeals(currentUser.id);
                      }}
                      className="space-y-2 p-3 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)]"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-[11px] font-bold text-[var(--vybe-text)]">New Support Ticket</span>
                        <select
                          value={ticketCategory}
                          onChange={e => setTicketCategory(e.target.value as SupportTicketCategory)}
                          className="px-2 py-1 rounded-lg bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-[11px] text-[var(--vybe-text)]"
                        >
                          <option value="GENERAL">General</option>
                          <option value="ACCOUNT">Account</option>
                          <option value="BUG">Bug Report</option>
                          <option value="SAFETY">Safety</option>
                          <option value="CREATOR">Creator / Verification</option>
                          <option value="BUSINESS">Business / Shop</option>
                        </select>
                      </div>
                      <input
                        type="text"
                        value={ticketSubject}
                        onChange={e => setTicketSubject(e.target.value)}
                        placeholder="Short subject..."
                        required
                        className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)]"
                      />
                      <textarea
                        rows={2}
                        value={ticketDescription}
                        onChange={e => setTicketDescription(e.target.value)}
                        placeholder="Describe your question or issue..."
                        required
                        className="w-full p-2.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] resize-none"
                      />
                      <button
                        type="submit"
                        disabled={isSubmittingSupport || !ticketSubject.trim() || !ticketDescription.trim()}
                        className="w-full py-2 rounded-xl bg-[var(--vybe-accent)] text-white keep-white text-xs font-bold disabled:opacity-50 flex items-center justify-center gap-1.5"
                      >
                        {isSubmittingSupport ? <Loader2 className="w-3.5 h-3.5 animate-spin" /> : <Send className="w-3.5 h-3.5" />}
                        <span>Submit Support Ticket</span>
                      </button>
                    </form>

                    {loadingSupport ? (
                      <div className="py-3 text-center text-xs text-[var(--vybe-text-muted)]">Loading tickets...</div>
                    ) : myTickets.length === 0 ? (
                      <p className="text-[11px] text-[var(--vybe-text-muted)] text-center py-2">
                        You have no open or past support tickets.
                      </p>
                    ) : (
                      <div className="space-y-2 max-h-60 overflow-y-auto no-scrollbar">
                        {myTickets.map(t => (
                          <div key={t.id} className="p-3 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] space-y-2 text-xs">
                            <div className="flex items-center justify-between gap-2">
                              <span className="font-bold text-[var(--vybe-text)] truncate">{t.subject}</span>
                              <span className="px-2 py-0.5 rounded-full bg-[var(--vybe-elevated)] text-[10px] font-mono text-[var(--vybe-accent)] shrink-0">
                                {t.status}
                              </span>
                            </div>
                            <p className="text-[11px] text-[var(--vybe-text-secondary)]">{t.description}</p>
                            {t.messages && t.messages.length > 0 && (
                              <div className="space-y-1 pt-1 border-t border-[var(--vybe-border)]">
                                {t.messages.map(m => (
                                  <div
                                    key={m.id}
                                    className={`p-2 rounded-lg text-[11px] ${
                                      m.isStaffReply
                                        ? 'bg-[var(--vybe-accent-soft)] text-[var(--vybe-text)]'
                                        : 'bg-[var(--vybe-elevated)] text-[var(--vybe-text-secondary)]'
                                    }`}
                                  >
                                    <span className="font-bold mr-1">{m.isStaffReply ? 'VYBE Staff:' : 'You:'}</span>
                                    <span>{m.message}</span>
                                  </div>
                                ))}
                              </div>
                            )}
                            {t.status !== 'CLOSED' && (
                              <div className="flex gap-1.5">
                                <input
                                  type="text"
                                  value={ticketReplyDrafts[t.id] || ''}
                                  onChange={e => setTicketReplyDrafts(prev => ({ ...prev, [t.id]: e.target.value }))}
                                  placeholder="Reply to support..."
                                  className="flex-1 px-2.5 py-1.5 rounded-lg bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-[11px] text-[var(--vybe-text)]"
                                />
                                <button
                                  type="button"
                                  onClick={async () => {
                                    const msg = (ticketReplyDrafts[t.id] || '').trim();
                                    if (!msg || !currentUser?.id) return;
                                    const res = await replyToSupportTicketUser({
                                      ticketId: t.id,
                                      senderId: currentUser.id,
                                      message: msg
                                    });
                                    if (res.ok) {
                                      setTicketReplyDrafts(prev => ({ ...prev, [t.id]: '' }));
                                      loadSupportAndAppeals(currentUser.id);
                                    } else {
                                      setSupportFeedback({ tone: 'err', text: res.error || 'Could not send reply.' });
                                    }
                                  }}
                                  className="px-3 py-1.5 rounded-lg bg-[var(--vybe-accent)] text-white keep-white text-[11px] font-bold"
                                >
                                  Send
                                </button>
                              </div>
                            )}
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                ) : (
                  <div className="space-y-3">
                    <form
                      onSubmit={async e => {
                        e.preventDefault();
                        if (!currentUser?.id) return;
                        setIsSubmittingSupport(true);
                        setSupportFeedback(null);
                        const res = await submitModerationAppeal({
                          userId: currentUser.id,
                          targetType: appealTargetType,
                          targetId: appealTargetId || currentUser.id,
                          reason: appealReason,
                          evidenceUrl: appealEvidence
                        });
                        setIsSubmittingSupport(false);
                        if (!res.ok) {
                          setSupportFeedback({ tone: 'err', text: res.error || 'Could not submit appeal.' });
                          return;
                        }
                        setAppealTargetId('');
                        setAppealReason('');
                        setAppealEvidence('');
                        setSupportFeedback({ tone: 'ok', text: 'Moderation appeal submitted for Command Center review.' });
                        loadSupportAndAppeals(currentUser.id);
                      }}
                      className="space-y-2 p-3 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)]"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-[11px] font-bold text-[var(--vybe-text)]">Submit Moderation Appeal</span>
                        <select
                          value={appealTargetType}
                          onChange={e => setAppealTargetType(e.target.value as ModerationAppealTargetType)}
                          className="px-2 py-1 rounded-lg bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-[11px] text-[var(--vybe-text)]"
                        >
                          <option value="ACCOUNT">Account Restriction</option>
                          <option value="POST">Post Removal</option>
                          <option value="CIRCLE">Circle Action</option>
                        </select>
                      </div>
                      {appealTargetType !== 'ACCOUNT' && (
                        <input
                          type="text"
                          value={appealTargetId}
                          onChange={e => setAppealTargetId(e.target.value)}
                          placeholder="Post or Circle ID"
                          className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)]"
                        />
                      )}
                      <textarea
                        rows={2}
                        value={appealReason}
                        onChange={e => setAppealReason(e.target.value)}
                        placeholder="Explain why the action should be reviewed..."
                        required
                        className="w-full p-2.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] resize-none"
                      />
                      <input
                        type="url"
                        value={appealEvidence}
                        onChange={e => setAppealEvidence(e.target.value)}
                        placeholder="Optional context / evidence link (https://...)"
                        className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)]"
                      />
                      <button
                        type="submit"
                        disabled={isSubmittingSupport || appealReason.trim().length < 5}
                        className="w-full py-2 rounded-xl bg-[var(--vybe-accent)] text-white keep-white text-xs font-bold disabled:opacity-50"
                      >
                        {isSubmittingSupport ? 'Submitting...' : 'Submit Appeal'}
                      </button>
                    </form>

                    {myAppeals.length > 0 && (
                      <div className="space-y-2 max-h-52 overflow-y-auto no-scrollbar">
                        {myAppeals.map(a => (
                          <div key={a.id} className="p-2.5 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-xs space-y-1">
                            <div className="flex items-center justify-between gap-2">
                              <span className="font-bold text-[var(--vybe-text)]">{a.targetType} Appeal</span>
                              <span className="px-2 py-0.5 rounded-full bg-[var(--vybe-elevated)] text-[10px] font-mono text-[var(--vybe-accent)]">
                                {a.status}
                              </span>
                            </div>
                            <p className="text-[11px] text-[var(--vybe-text-secondary)]">{a.reason}</p>
                            {a.decisionNotes && (
                              <p className="text-[11px] text-emerald-500 font-medium">Decision: {a.decisionNotes}</p>
                            )}
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                )}
              </div>
            )}
          </div>
        )}

        {/* Admin Console Shortcut (Verified Admin Session Only) */}
        {isVerifiedAdminSession(currentUser) && (
          <div className="p-4 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] flex items-center justify-between gap-3">
            <div className="flex items-center gap-3">
              <Sparkles className="w-4 h-4 text-[var(--vybe-accent)] shrink-0" />
              <div>
                <p className="text-xs font-semibold text-[var(--vybe-text)]">Admin Command Center</p>
                <p className="text-[10px] text-[var(--vybe-text-secondary)]">
                  Review verifications, users, content & reports
                </p>
              </div>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={() => {
                  closeModal();
                  openModal('ADMIN_CONSOLE');
                }}
                className="px-3 py-1.5 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] hover:border-[var(--vybe-accent)] text-xs font-bold text-[var(--vybe-text)] transition-colors"
              >
                Quick View
              </button>
              <a
                href="/admin"
                className="px-3 py-1.5 rounded-xl bg-[var(--vybe-accent)] text-white keep-white text-xs font-bold hover:opacity-95"
              >
                Full Portal
              </a>
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
