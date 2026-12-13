import React, { useEffect, useMemo, useState } from 'react';
import {
  Users, FileText, Zap, Database, AlertTriangle, HelpCircle, Send,
  Radio, ScrollText, Download, ShieldCheck, Activity, RotateCcw, Sparkles,
  Lock, TrendingUp, Save, Globe, Smartphone, Shield
} from 'lucide-react';
import {
  AdminAnalyticsPoint,
  AdminCapabilities,
  AdminDashboardMetrics,
  CampaignAudienceType,
  NotificationCampaignItem,
  PlatformConfigState,
  Post,
  RegistrationMode,
  User
} from '../types';
import { DiagnosticsSummary } from '../utils/performanceDiagnostics';
import { LiveReportItem } from '../services/supabaseService';
import {
  VybeButton, VybeCard, VybeEmptyState, VybeSelect, VybeStatusChip
} from '../components/VybeDesignSystem';
import { AdminConfirmRequest, AdminSectionId, AuditRecord, VerificationApp } from './types';

interface AdminSystemViewsProps {
  section: Extract<AdminSectionId, 'overview' | 'broadcast' | 'diagnostics' | 'audit' | 'settings'>;
  searchQuery: string;
  permissions: AdminCapabilities;
  users: User[];
  posts: Post[];
  verificationQueue: VerificationApp[];
  reports: LiveReportItem[];
  auditLogs: AuditRecord[];
  diagnostics: DiagnosticsSummary;
  apiHealthOk: boolean | null;
  configApiAvailable: boolean;
  platformConfig: PlatformConfigState;
  analyticsSeries: AdminAnalyticsPoint[];
  broadcastCampaigns: NotificationCampaignItem[];
  overviewStats: AdminDashboardMetrics | null;
  isOwnerAdmin: boolean;
  adminRole: string;
  adminEmail: string;
  onNavigate: (section: AdminSectionId) => void;
  onResetDiagnostics: () => void;
  onSendCampaign: (payload: {
    title: string;
    body: string;
    audienceType: CampaignAudienceType;
    targetUserId?: string;
    destination?: string;
  }) => Promise<boolean>;
  onSavePlatformConfig: (config: PlatformConfigState) => Promise<boolean>;
  onExportCsv: (type: 'users' | 'reports' | 'support-tickets' | 'audit-logs') => Promise<void>;
  requestConfirm: (req: AdminConfirmRequest) => void;
}

const EXPERIENCE_FLAGS: Array<{
  key: keyof Pick<
    PlatformConfigState,
    | 'storiesEnabled'
    | 'circlesEnabled'
    | 'growEnabled'
    | 'opportunitiesEnabled'
    | 'directMessagesEnabled'
    | 'voiceRoomsEnabled'
    | 'crossedPathsEnabled'
    | 'timeCapsulesEnabled'
    | 'unfilteredEnabled'
    | 'whatNextEnabled'
    | 'doubleTakeEnabled'
    | 'liveStreamEnabled'
    | 'voiceCallsEnabled'
    | 'spiritualModeEnabled'
  >;
  label: string;
  desc: string;
}> = [
  { key: 'storiesEnabled', label: 'Stories 2.0 Studio & Audio', desc: 'Crop/rotate/trim editor, text overlays, live audio catalog & owner viewers.' },
  { key: 'circlesEnabled', label: 'Growth Circles 2.0', desc: 'Approval-gated Circles, Polls, Events, Resources & Group Chats.' },
  { key: 'growEnabled', label: 'VYBE GROW 2.0 Ecosystem', desc: 'Habits, Goals, Growth Programs, Builder Projects & GROW workspace.' },
  { key: 'opportunitiesEnabled', label: 'Opportunities & Hiring Board', desc: 'Creator gigs, internships, builder roles & direct applications.' },
  { key: 'directMessagesEnabled', label: 'Direct Messaging & Chat', desc: '1-on-1 conversations, encrypted attachments & reactions.' },
  { key: 'voiceRoomsEnabled', label: 'UNLOAD Voice & Listening Lounges', desc: 'Zero-record voice vent lounges in Explore.' },
  { key: 'crossedPathsEnabled', label: 'Crossed Paths Discovery', desc: 'Mutual nearby encounter cards and connection requests.' },
  { key: 'timeCapsulesEnabled', label: 'Time Capsules', desc: 'Date-locked future memory publishing.' },
  { key: 'unfilteredEnabled', label: 'Unfiltered Moments', desc: 'Raw dual-lens & unfiltered camera feed filtering.' },
  { key: 'whatNextEnabled', label: 'What Next Polls & Zones', desc: 'Community mood polls and interactive audience choices.' },
  { key: 'doubleTakeEnabled', label: 'Double Take Daily Prompts', desc: 'Daily creative photo/reflection prompts across feed.' },
  { key: 'liveStreamEnabled', label: 'Live Audio & Video Streams', desc: 'Interactive creator live broadcast rooms.' },
  { key: 'voiceCallsEnabled', label: 'Real-Time Voice & Video Calls', desc: 'WebRTC direct calling inside Inbox conversations.' },
  { key: 'spiritualModeEnabled', label: 'Spiritual Sanctuary & Intentions', desc: 'Mindfulness intentions, breathing & daily calm reflections.' }
];

type ChartMetricKey = 'signups' | 'activeUsers' | 'posts' | 'reports' | 'tickets' | 'applications';

const CHART_METRICS: Array<{ key: ChartMetricKey; label: string; color: string }> = [
  { key: 'signups', label: 'Signups', color: '#10b981' },
  { key: 'activeUsers', label: 'Active Users', color: '#3b82f6' },
  { key: 'posts', label: 'Posts', color: '#a855f7' },
  { key: 'reports', label: 'Reports', color: '#f59e0b' },
  { key: 'tickets', label: 'Tickets', color: '#ec4899' },
  { key: 'applications', label: 'Applications', color: '#06b6d4' }
];

export const AdminSystemViews: React.FC<AdminSystemViewsProps> = ({
  section,
  searchQuery,
  permissions,
  users,
  posts,
  verificationQueue,
  reports,
  auditLogs,
  diagnostics,
  apiHealthOk,
  configApiAvailable,
  platformConfig,
  analyticsSeries,
  broadcastCampaigns,
  overviewStats,
  isOwnerAdmin,
  adminRole,
  adminEmail,
  onNavigate,
  onResetDiagnostics,
  onSendCampaign,
  onSavePlatformConfig,
  onExportCsv,
  requestConfirm
}) => {
  // Broadcast composer state
  const [broadcastTitle, setBroadcastTitle] = useState('');
  const [broadcastBody, setBroadcastBody] = useState('');
  const [audienceType, setAudienceType] = useState<CampaignAudienceType>('ALL_USERS');
  const [targetUserId, setTargetUserId] = useState('');
  const [destination, setDestination] = useState('NOTIFICATIONS');
  const [isSendingBroadcast, setIsSendingBroadcast] = useState(false);

  // Diagnostics & Audit filters
  const [streamFilter, setStreamFilter] = useState<'ALL' | 'CACHE' | 'DEDUP' | 'REST'>('ALL');
  const [auditActionFilter, setAuditActionFilter] = useState('ALL');
  const [exportingType, setExportingType] = useState<string | null>(null);

  // Analytics chart metric selection
  const [activeChartMetrics, setActiveChartMetrics] = useState<ChartMetricKey[]>([
    'signups',
    'activeUsers',
    'posts',
    'reports'
  ]);

  // Controlled Platform Config state
  const [draftConfig, setDraftConfig] = useState<PlatformConfigState>(platformConfig);
  const [isSavingConfig, setIsSavingConfig] = useState(false);

  useEffect(() => {
    setDraftConfig(platformConfig);
  }, [platformConfig]);

  const verifiedOrVipCount = useMemo(
    () => users.filter(u => u.isVerified || u.isVip || u.badges.length > 0).length,
    [users]
  );

  const filteredRequests = useMemo(() => {
    return diagnostics.recentRequests.filter(r => {
      if (streamFilter === 'CACHE') return r.fromCache;
      if (streamFilter === 'DEDUP') return r.deduplicated;
      if (streamFilter === 'REST') return !r.fromCache && !r.deduplicated;
      return true;
    });
  }, [diagnostics.recentRequests, streamFilter]);

  const auditActions = useMemo(() => {
    return Array.from(new Set(auditLogs.map(l => l.action))).slice(0, 12);
  }, [auditLogs]);

  const filteredAuditLogs = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return auditLogs.filter(log => {
      if (auditActionFilter !== 'ALL' && log.action !== auditActionFilter) return false;
      if (!q) return true;
      return (
        log.action.toLowerCase().includes(q) ||
        log.target.toLowerCase().includes(q) ||
        log.details.toLowerCase().includes(q) ||
        log.admin.toLowerCase().includes(q)
      );
    });
  }, [auditLogs, auditActionFilter, searchQuery]);

  const triggerExport = async (type: 'users' | 'reports' | 'support-tickets' | 'audit-logs') => {
    if (!permissions.exportData) return;
    setExportingType(type);
    try {
      await onExportCsv(type);
    } finally {
      setExportingType(null);
    }
  };

  const toggleChartMetric = (key: ChartMetricKey) => {
    setActiveChartMetrics(prev =>
      prev.includes(key) ? (prev.length > 1 ? prev.filter(k => k !== key) : prev) : [...prev, key]
    );
  };

  if (section === 'overview') {
    const pendingTotal =
      (overviewStats
        ? overviewStats.pendingVerifications +
          overviewStats.openReports +
          (overviewStats.businessPending || 0) +
          (overviewStats.openTickets || 0) +
          (overviewStats.pendingAppeals || 0)
        : null) ??
      verificationQueue.length + reports.length;

    const seriesMax = Math.max(
      1,
      ...analyticsSeries.flatMap(pt => activeChartMetrics.map(k => Number(pt[k] || 0)))
    );

    const svgWidth = 680;
    const svgHeight = 190;
    const padX = 28;
    const padY = 16;
    const plotW = svgWidth - padX * 2;
    const plotH = svgHeight - padY * 2;

    return (
      <div className="space-y-6 animate-fade-in">
        {/* Live Super Admin KPI Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <VybeCard padding="md" className="space-y-1.5">
            <div className="flex items-center justify-between text-[var(--vybe-text-secondary)]">
              <span className="text-[11px] font-bold uppercase tracking-wider">Registered Users</span>
              <Users className="w-4 h-4 text-[var(--vybe-accent)]" />
            </div>
            <div className="text-2xl font-extrabold brand-font text-[var(--vybe-text)]">
              {(overviewStats?.totalUsers ?? users.length).toLocaleString()}
            </div>
            <div className="text-[11px] text-emerald-500 font-medium">
              {overviewStats
                ? `+${overviewStats.newUsers24h} today · +${overviewStats.newUsers7d} 7d · ${overviewStats.suspendedUsers} susp / ${overviewStats.bannedUsers} banned`
                : `${verifiedOrVipCount} with official badges`}
            </div>
          </VybeCard>

          <VybeCard padding="md" className="space-y-1.5">
            <div className="flex items-center justify-between text-[var(--vybe-text-secondary)]">
              <span className="text-[11px] font-bold uppercase tracking-wider">Active & Content</span>
              <FileText className="w-4 h-4 text-[var(--vybe-accent-secondary)]" />
            </div>
            <div className="text-2xl font-extrabold brand-font text-[var(--vybe-text)]">
              {(overviewStats?.totalPosts ?? posts.length).toLocaleString()}
            </div>
            <div className="text-[11px] text-[var(--vybe-text-secondary)]">
              {overviewStats
                ? `DAU ${overviewStats.activeDailyUsers} · WAU ${overviewStats.activeWeeklyUsers} · MAU ${overviewStats.activeMonthlyUsers} · ${overviewStats.totalStories} stories`
                : 'Recent Supabase batch'}
            </div>
          </VybeCard>

          <VybeCard padding="md" className="space-y-1.5">
            <div className="flex items-center justify-between text-[var(--vybe-text-secondary)]">
              <span className="text-[11px] font-bold uppercase tracking-wider">All Action Queues</span>
              <AlertTriangle className="w-4 h-4 text-amber-500" />
            </div>
            <div className="text-2xl font-extrabold brand-font text-[var(--vybe-text)]">{pendingTotal}</div>
            <div className="text-[11px] text-[var(--vybe-text-secondary)]">
              {(overviewStats?.pendingVerifications ?? verificationQueue.length)} verif ·{' '}
              {(overviewStats?.openReports ?? reports.length)} rep ·{' '}
              {overviewStats?.openTickets ?? 0} tickets · {overviewStats?.pendingAppeals ?? 0} appeals
            </div>
          </VybeCard>

          <VybeCard padding="md" className="space-y-1.5">
            <div className="flex items-center justify-between text-[var(--vybe-text-secondary)]">
              <span className="text-[11px] font-bold uppercase tracking-wider">
                {overviewStats ? 'Ecosystem & Push' : 'Cache Hit Ratio'}
              </span>
              {overviewStats ? <Sparkles className="w-4 h-4 text-emerald-500" /> : <Zap className="w-4 h-4 text-emerald-500" />}
            </div>
            <div className="text-2xl font-extrabold brand-font text-emerald-500">
              {overviewStats ? `${overviewStats.totalCircles + overviewStats.totalPrograms}` : `${diagnostics.cacheHitRatio}%`}
            </div>
            <div className="text-[11px] text-[var(--vybe-text-secondary)]">
              {overviewStats
                ? `${overviewStats.totalCircles} circles · ${overviewStats.totalPrograms} programs · ${overviewStats.activeDevices} push devices`
                : `${(diagnostics.estimatedBytesSaved / 1024).toFixed(1)} KB saved (${diagnostics.cacheHits} hits)`}
            </div>
          </VybeCard>
        </div>

        {/* Operations & Experience Queues */}
        {overviewStats && (
          <div className="grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-8 gap-3 text-xs">
            <VybeCard padding="sm">
              <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">Reactions</span>
              <span className="text-base font-extrabold text-[var(--vybe-text)]">{overviewStats.totalLikes.toLocaleString()}</span>
            </VybeCard>
            <VybeCard padding="sm">
              <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">GROW Projects</span>
              <span className="text-base font-extrabold text-[var(--vybe-text)]">{overviewStats.totalProjects.toLocaleString()}</span>
            </VybeCard>
            <VybeCard padding="sm">
              <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">Opportunities</span>
              <span className="text-base font-extrabold text-[var(--vybe-text)]">{overviewStats.totalOpportunities.toLocaleString()}</span>
            </VybeCard>
            <VybeCard padding="sm">
              <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">Biz Apps</span>
              <span className="text-base font-extrabold text-amber-500">{overviewStats.businessPending ?? 0}</span>
            </VybeCard>
            <VybeCard padding="sm">
              <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">Open Tickets</span>
              <span className="text-base font-extrabold text-amber-500">{overviewStats.openTickets ?? 0}</span>
            </VybeCard>
            <VybeCard padding="sm">
              <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">Appeals</span>
              <span className="text-base font-extrabold text-amber-500">{overviewStats.pendingAppeals ?? 0}</span>
            </VybeCard>
            <VybeCard padding="sm">
              <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">Live Rooms</span>
              <span className="text-base font-extrabold text-emerald-500">{overviewStats.liveRoomsCount ?? 0}</span>
            </VybeCard>
            <VybeCard padding="sm">
              <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">Polls / Capsules</span>
              <span className="text-base font-extrabold text-[var(--vybe-text)]">
                {(overviewStats.pollsCount ?? 0)}/{(overviewStats.capsulesCount ?? 0)}
              </span>
            </VybeCard>
          </div>
        )}

        {/* Live Analytics Timeseries Chart + CSV Exports */}
        <VybeCard padding="md" className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="text-sm font-bold text-[var(--vybe-text)] flex items-center gap-2">
                <TrendingUp className="w-4 h-4 text-[var(--vybe-accent)]" />
                <span>14-Day Platform Growth & Safety Analytics</span>
              </h2>
              <p className="text-[11px] text-[var(--vybe-text-secondary)]">
                Live aggregated daily telemetry from Supabase RPCs
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-1.5">
              {CHART_METRICS.map(m => {
                const active = activeChartMetrics.includes(m.key);
                return (
                  <button
                    key={m.key}
                    type="button"
                    onClick={() => toggleChartMetric(m.key)}
                    className={`px-2.5 py-1 rounded-lg text-[11px] font-bold border flex items-center gap-1.5 transition-colors ${
                      active
                        ? 'bg-[var(--vybe-elevated)] border-[var(--vybe-accent)] text-[var(--vybe-text)]'
                        : 'bg-[var(--vybe-surface)] border-[var(--vybe-border)] text-[var(--vybe-text-muted)] opacity-60'
                    }`}
                  >
                    <span className="w-2 h-2 rounded-full" style={{ backgroundColor: m.color }} />
                    <span>{m.label}</span>
                  </button>
                );
              })}
            </div>
          </div>

          {analyticsSeries.length === 0 ? (
            <div className="p-6 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-center text-xs text-[var(--vybe-text-secondary)]">
              No analytics series returned yet for the current window.
            </div>
          ) : (
            <div className="w-full overflow-x-auto no-scrollbar">
              <svg
                viewBox={`0 0 ${svgWidth} ${svgHeight}`}
                className="w-full min-w-[500px] h-48 overflow-visible"
                role="img"
                aria-label="14-day platform growth and safety analytics chart"
              >
                {[0, 0.25, 0.5, 0.75, 1].map(ratio => {
                  const y = padY + plotH * (1 - ratio);
                  const val = Math.round(seriesMax * ratio);
                  return (
                    <g key={ratio}>
                      <line
                        x1={padX}
                        y1={y}
                        x2={svgWidth - padX}
                        y2={y}
                        stroke="currentColor"
                        strokeOpacity={0.1}
                        strokeDasharray="3 3"
                      />
                      <text
                        x={padX - 6}
                        y={y + 3}
                        textAnchor="end"
                        fontSize="9"
                        fill="currentColor"
                        opacity={0.55}
                      >
                        {val}
                      </text>
                    </g>
                  );
                })}

                {CHART_METRICS.filter(m => activeChartMetrics.includes(m.key)).map(m => {
                  const step = analyticsSeries.length > 1 ? plotW / (analyticsSeries.length - 1) : plotW;
                  const pts = analyticsSeries.map((pt, idx) => {
                    const x = padX + idx * step;
                    const y = padY + plotH * (1 - Number(pt[m.key] || 0) / seriesMax);
                    return `${x},${y}`;
                  });
                  return (
                    <g key={m.key}>
                      <polyline
                        fill="none"
                        stroke={m.color}
                        strokeWidth="2.2"
                        strokeLinejoin="round"
                        strokeLinecap="round"
                        points={pts.join(' ')}
                      />
                      {analyticsSeries.map((pt, idx) => {
                        const x = padX + idx * step;
                        const val = Number(pt[m.key] || 0);
                        const y = padY + plotH * (1 - val / seriesMax);
                        return (
                          <circle key={`${m.key}_${idx}`} cx={x} cy={y} r="2.8" fill={m.color}>
                            <title>{`${pt.date} · ${m.label}: ${val}`}</title>
                          </circle>
                        );
                      })}
                    </g>
                  );
                })}

                {analyticsSeries.map((pt, idx) => {
                  const showLabel = idx === 0 || idx === analyticsSeries.length - 1 || idx % 3 === 0;
                  if (!showLabel) return null;
                  const step = analyticsSeries.length > 1 ? plotW / (analyticsSeries.length - 1) : plotW;
                  const x = padX + idx * step;
                  return (
                    <text
                      key={`lbl_${idx}`}
                      x={x}
                      y={svgHeight - 2}
                      textAnchor="middle"
                      fontSize="9"
                      fill="currentColor"
                      opacity={0.55}
                    >
                      {String(pt.date).slice(5)}
                    </text>
                  );
                })}
              </svg>
            </div>
          )}

          {permissions.exportData && (
            <div className="pt-3 border-t border-[var(--vybe-border)] flex flex-wrap items-center justify-between gap-2">
              <span className="text-[11px] font-semibold text-[var(--vybe-text-secondary)]">
                Export Server CSV Snapshots:
              </span>
              <div className="flex flex-wrap gap-2">
                {([
                  { id: 'users', label: 'Users CSV' },
                  { id: 'reports', label: 'Reports CSV' },
                  { id: 'support-tickets', label: 'Support Tickets CSV' },
                  { id: 'audit-logs', label: 'Audit Logs CSV' }
                ] as const).map(item => (
                  <VybeButton
                    key={item.id}
                    variant="secondary"
                    size="sm"
                    icon={Download}
                    loading={exportingType === item.id}
                    onClick={() => triggerExport(item.id)}
                  >
                    {item.label}
                  </VybeButton>
                ))}
              </div>
            </div>
          )}
        </VybeCard>

        {/* System Architecture Status */}
        <VybeCard padding="md" className="space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-bold text-[var(--vybe-text)] flex items-center gap-2">
              <Database className="w-4 h-4 text-[var(--vybe-accent)]" />
              <span>Infrastructure & Service Status</span>
            </h2>
            <VybeButton variant="ghost" size="sm" onClick={() => onNavigate('diagnostics')}>
              View Telemetry
            </VybeButton>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-3 text-xs">
            <div className="p-3.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-1">
              <div className="text-[var(--vybe-text-secondary)]">Database & Auth</div>
              <div className="font-bold text-[var(--vybe-text)]">Supabase Cloud + RLS</div>
              <VybeStatusChip tone="success">Session Verified</VybeStatusChip>
            </div>
            <div className="p-3.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-1">
              <div className="text-[var(--vybe-text-secondary)]">Client Storage</div>
              <div className="font-bold text-[var(--vybe-text)]">IndexedDB SWR Cache</div>
              <VybeStatusChip tone="success">Active</VybeStatusChip>
            </div>
            <div className="p-3.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-1">
              <div className="text-[var(--vybe-text-secondary)]">Functions Health (/api/v1/health)</div>
              <div className="font-bold text-[var(--vybe-text)]">Admin API Gateway</div>
              <VybeStatusChip tone={apiHealthOk === true ? 'success' : apiHealthOk === false ? 'warning' : 'neutral'}>
                {apiHealthOk === true ? 'Healthy' : apiHealthOk === false ? 'Fallback Active' : 'Checking...'}
              </VybeStatusChip>
            </div>
          </div>
        </VybeCard>

        {/* Queues & Recent Activity */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
          <VybeCard padding="md" className="space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-xs font-bold uppercase tracking-wider text-[var(--vybe-text-secondary)]">
                Pending Verifications
              </h3>
              <button
                type="button"
                onClick={() => onNavigate('verifications')}
                className="text-xs font-semibold text-[var(--vybe-accent)] hover:underline"
              >
                Open Queue ({verificationQueue.length})
              </button>
            </div>
            {verificationQueue.length === 0 ? (
              <div className="p-4 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text-secondary)] text-center">
                No pending verification applications in database.
              </div>
            ) : (
              <div className="space-y-2">
                {verificationQueue.slice(0, 4).map(app => (
                  <div
                    key={app.id}
                    className="p-3 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] flex items-center justify-between gap-2 text-xs"
                  >
                    <div className="min-w-0">
                      <div className="font-bold text-[var(--vybe-text)] truncate">@{app.username}</div>
                      <div className="text-[11px] text-[var(--vybe-text-secondary)] truncate">
                        {app.badge} · {app.category}
                      </div>
                    </div>
                    <VybeButton variant="secondary" size="sm" onClick={() => onNavigate('verifications')}>
                      Review
                    </VybeButton>
                  </div>
                ))}
              </div>
            )}
          </VybeCard>

          <VybeCard padding="md" className="space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-xs font-bold uppercase tracking-wider text-[var(--vybe-text-secondary)]">
                Recent Admin Activity
              </h3>
              <button
                type="button"
                onClick={() => onNavigate('audit')}
                className="text-xs font-semibold text-[var(--vybe-accent)] hover:underline"
              >
                Full Trail ({auditLogs.length})
              </button>
            </div>
            {auditLogs.length === 0 ? (
              <div className="p-4 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text-secondary)] text-center">
                No admin audit logs recorded yet.
              </div>
            ) : (
              <div className="space-y-2">
                {auditLogs.slice(0, 4).map(log => (
                  <div
                    key={log.id}
                    className="p-3 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs"
                  >
                    <div className="flex items-center justify-between gap-2 mb-0.5">
                      <span className="font-bold text-[var(--vybe-accent)] font-mono truncate">{log.action}</span>
                      <span className="text-[10px] text-[var(--vybe-text-muted)] shrink-0">{log.time}</span>
                    </div>
                    <p className="text-[var(--vybe-text-secondary)] text-[11px] line-clamp-1">{log.details}</p>
                  </div>
                ))}
              </div>
            )}
          </VybeCard>
        </div>
      </div>
    );
  }

  if (section === 'broadcast') {
    if (!permissions.sendBroadcastPush) {
      return (
        <VybeEmptyState
          icon={Lock}
          title="Broadcast Campaigns Restricted"
          subtitle="Only Owner Admin can dispatch targeted or platform-wide push campaigns."
        />
      );
    }

    const handleSubmit = (e: React.FormEvent) => {
      e.preventDefault();
      if (!broadcastTitle.trim() || !broadcastBody.trim()) return;
      if (audienceType === 'TARGET_USER' && !targetUserId.trim()) return;
      requestConfirm({
        title: 'Dispatch Push Campaign',
        description: `Send push campaign "${broadcastTitle.trim()}" to ${audienceType.replace('_', ' ')} (destination: ${destination})?`,
        confirmLabel: 'Dispatch Campaign',
        tone: 'primary',
        onConfirm: async () => {
          setIsSendingBroadcast(true);
          try {
            const ok = await onSendCampaign({
              title: broadcastTitle.trim(),
              body: broadcastBody.trim(),
              audienceType,
              targetUserId: audienceType === 'TARGET_USER' ? targetUserId.trim() : undefined,
              destination
            });
            if (ok) {
              setBroadcastTitle('');
              setBroadcastBody('');
              setTargetUserId('');
            }
          } finally {
            setIsSendingBroadcast(false);
          }
        }
      });
    };

    return (
      <div className="space-y-6 animate-fade-in">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
          <VybeCard padding="lg" className="lg:col-span-7 space-y-4">
            <div className="flex items-center gap-2.5">
              <Radio className="w-5 h-5 text-[var(--vybe-accent)]" />
              <div>
                <h2 className="text-sm font-bold text-[var(--vybe-text)]">Targeted & Platform Push Composer</h2>
                <p className="text-xs text-[var(--vybe-text-secondary)]">
                  Dispatches signed FCM campaigns and records delivery metrics in notification_campaigns.
                </p>
              </div>
            </div>

            <form onSubmit={handleSubmit} className="space-y-4">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <div>
                  <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1.5">
                    Target Audience
                  </label>
                  <VybeSelect
                    aria-label="Target Audience"
                    value={audienceType}
                    onChange={e => setAudienceType(e.target.value as CampaignAudienceType)}
                  >
                    <option value="ALL_USERS">All Active Users</option>
                    <option value="VERIFIED_CREATORS">Verified Creators (Blue)</option>
                    <option value="VIP_MEMBERS">VIP Gold Members</option>
                    <option value="BUSINESS_SHOPS">Verified Business Shops</option>
                    <option value="TARGET_USER">Specific User UUID</option>
                  </VybeSelect>
                </div>

                <div>
                  <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1.5">
                    Deep-Link Destination
                  </label>
                  <VybeSelect
                    aria-label="Deep-Link Destination"
                    value={destination}
                    onChange={e => setDestination(e.target.value)}
                  >
                    <option value="NOTIFICATIONS">Notifications Inbox</option>
                    <option value="FEED">Home Feed</option>
                    <option value="EXPLORE">Explore Hub</option>
                    <option value="GROW">VYBE GROW Workspace</option>
                    <option value="SETTINGS">Settings &amp; Support</option>
                  </VybeSelect>
                </div>
              </div>

              {audienceType === 'TARGET_USER' && (
                <div>
                  <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1.5">
                    Target User UUID
                  </label>
                  <input
                    type="text"
                    value={targetUserId}
                    onChange={e => setTargetUserId(e.target.value)}
                    placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx"
                    required
                    className="w-full px-3.5 py-2.5 bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] rounded-xl text-xs font-mono text-[var(--vybe-text)] focus:outline-none focus:border-[var(--vybe-accent)]"
                  />
                </div>
              )}

              <div>
                <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1.5">
                  Announcement Title
                </label>
                <input
                  type="text"
                  value={broadcastTitle}
                  onChange={e => setBroadcastTitle(e.target.value)}
                  placeholder="e.g. VYBE 2.0 Release & Safety Update"
                  required
                  className="w-full px-3.5 py-2.5 bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] rounded-xl text-xs text-[var(--vybe-text)] placeholder-[var(--vybe-text-muted)] focus:outline-none focus:border-[var(--vybe-accent)]"
                />
              </div>

              <div>
                <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1.5">
                  Message Content
                </label>
                <textarea
                  rows={4}
                  value={broadcastBody}
                  onChange={e => setBroadcastBody(e.target.value)}
                  placeholder="Write a concise push notification for Web & Android users..."
                  required
                  className="w-full p-3.5 bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] rounded-xl text-xs text-[var(--vybe-text)] placeholder-[var(--vybe-text-muted)] focus:outline-none focus:border-[var(--vybe-accent)] resize-none leading-relaxed"
                />
              </div>

              <VybeButton
                type="submit"
                variant="primary"
                size="lg"
                loading={isSendingBroadcast}
                disabled={
                  !broadcastTitle.trim() ||
                  !broadcastBody.trim() ||
                  (audienceType === 'TARGET_USER' && !targetUserId.trim())
                }
                icon={Send}
              >
                Dispatch Push Campaign
              </VybeButton>
            </form>
          </VybeCard>

          <VybeCard padding="md" className="lg:col-span-5 space-y-3 h-fit">
            <h3 className="text-xs font-bold uppercase tracking-wider text-[var(--vybe-text-secondary)]">
              Banner Preview
            </h3>
            <div className="p-4 rounded-2xl bg-[var(--vybe-accent)] text-white keep-white space-y-1 shadow-md">
              <div className="flex items-center justify-between text-[10px] opacity-80">
                <span>{audienceType}</span>
                <span>→ {destination}</span>
              </div>
              <div className="text-xs font-extrabold">
                {broadcastTitle.trim() || 'Announcement Title'}
              </div>
              <p className="text-[11px] opacity-90 leading-relaxed">
                {broadcastBody.trim() || 'Your announcement message preview appears here before dispatch.'}
              </p>
            </div>
            <p className="text-[11px] text-[var(--vybe-text-muted)]">
              Campaigns log to <code className="font-mono">notification_campaigns</code> and{' '}
              <code className="font-mono">admin_audit_logs</code> as{' '}
              <code className="font-mono">{adminEmail}</code>.
            </p>
          </VybeCard>
        </div>

        <VybeCard padding="md" className="space-y-3">
          <h3 className="text-xs font-bold uppercase tracking-wider text-[var(--vybe-text-secondary)]">
            Campaign Dispatch History ({broadcastCampaigns.length})
          </h3>
          {broadcastCampaigns.length === 0 ? (
            <p className="text-xs text-[var(--vybe-text-muted)] py-4 text-center">
              No broadcast campaigns dispatched yet.
            </p>
          ) : (
            <div className="divide-y divide-[var(--vybe-border)]">
              {broadcastCampaigns.map(c => (
                <div key={c.id} className="py-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2 text-xs">
                  <div className="space-y-1 min-w-0">
                    <div className="flex items-center gap-2 flex-wrap">
                      <span className="font-bold text-[var(--vybe-text)]">{c.title}</span>
                      <VybeStatusChip tone={c.status === 'SENT' ? 'success' : 'warning'}>{c.status}</VybeStatusChip>
                      <span className="text-[10px] font-mono text-[var(--vybe-text-muted)]">
                        {c.audienceType} → {c.destination}
                      </span>
                    </div>
                    <p className="text-[11px] text-[var(--vybe-text-secondary)]">{c.message}</p>
                  </div>
                  <div className="text-right text-[11px] font-mono text-[var(--vybe-text-muted)] shrink-0">
                    <div>{c.deliveredCount}/{c.targetedCount} delivered</div>
                    <div>{new Date(c.createdAt).toLocaleString()}</div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </VybeCard>
      </div>
    );
  }

  if (section === 'diagnostics') {
    return (
      <div className="space-y-6 animate-fade-in">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-sm font-bold text-[var(--vybe-text)]">
              Supabase Egress & Client Caching Engine
            </h2>
            <p className="text-xs text-[var(--vybe-text-secondary)]">
              Session telemetry tracking cache hits, request deduplication, and egress savings.
            </p>
          </div>
          <VybeButton
            variant="secondary"
            size="sm"
            icon={RotateCcw}
            onClick={() =>
              requestConfirm({
                title: 'Reset Diagnostics Counters',
                description: 'Reset client-side egress and cache hit telemetry counters for this browser session?',
                confirmLabel: 'Reset Counters',
                tone: 'primary',
                onConfirm: onResetDiagnostics
              })
            }
          >
            Reset Counters
          </VybeButton>
        </div>

        {diagnostics.quotaRestricted && (
          <div className="p-4 rounded-2xl bg-amber-500/12 border border-amber-500/35 text-amber-500 text-xs flex items-start gap-3">
            <AlertTriangle className="w-5 h-5 shrink-0 mt-0.5" />
            <div>
              <h4 className="font-bold">Supabase Quota Notice</h4>
              <p className="mt-1 leading-relaxed opacity-90">
                {diagnostics.quotaRestrictionMessage ||
                  'Quota protection engaged. Client caching and compressed media paths remain active.'}
              </p>
            </div>
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <VybeCard padding="sm">
            <div className="text-[11px] font-semibold text-emerald-500 uppercase tracking-wider">
              1. Cached Storage Egress
            </div>
            <div className="text-xl font-black font-mono text-[var(--vybe-text)] mt-1">
              {(diagnostics.cachedStorageEgressBytes / 1024).toFixed(1)} KB
            </div>
            <div className="text-[10px] text-[var(--vybe-text-muted)] mt-1">Served from client cache</div>
          </VybeCard>

          <VybeCard padding="sm">
            <div className="text-[11px] font-semibold text-amber-500 uppercase tracking-wider">
              2. Uncached Storage Egress
            </div>
            <div className="text-xl font-black font-mono text-[var(--vybe-text)] mt-1">
              {(diagnostics.uncachedStorageEgressBytes / 1024).toFixed(1)} KB
            </div>
            <div className="text-[10px] text-[var(--vybe-text-muted)] mt-1">Fetched from media buckets</div>
          </VybeCard>

          <VybeCard padding="sm">
            <div className="text-[11px] font-semibold text-[var(--vybe-accent-secondary)] uppercase tracking-wider">
              3. Database Egress
            </div>
            <div className="text-xl font-black font-mono text-[var(--vybe-text)] mt-1">
              {(diagnostics.databaseEgressBytes / 1024).toFixed(1)} KB
            </div>
            <div className="text-[10px] text-[var(--vybe-text-muted)] mt-1">Scoped REST column payloads</div>
          </VybeCard>

          <VybeCard padding="sm">
            <div className="text-[11px] font-semibold text-[var(--vybe-accent)] uppercase tracking-wider">
              4. Estimated Client Traffic
            </div>
            <div className="text-xl font-black font-mono text-[var(--vybe-text)] mt-1">
              {(diagnostics.estimatedClientTrafficBytes / 1024).toFixed(1)} KB
            </div>
            <div className="text-[10px] text-[var(--vybe-text-muted)] mt-1">Browser session total</div>
          </VybeCard>
        </div>

        <div className="p-3.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-[11px] text-[var(--vybe-text-secondary)] flex items-center gap-2">
          <HelpCircle className="w-4 h-4 text-[var(--vybe-accent)] shrink-0" />
          <span>
            <strong className="text-[var(--vybe-text)]">Measurement Note:</strong> {diagnostics.disclaimer}
          </span>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <VybeCard padding="sm">
            <div className="text-xs text-[var(--vybe-text-secondary)]">Total Network Dispatches</div>
            <div className="text-xl font-black font-mono text-[var(--vybe-text)] mt-1">
              {diagnostics.totalRequests}
            </div>
          </VybeCard>
          <VybeCard padding="sm">
            <div className="text-xs text-[var(--vybe-text-secondary)]">Cache Hits (Requests Saved)</div>
            <div className="text-xl font-black font-mono text-emerald-500 mt-1">{diagnostics.cacheHits}</div>
          </VybeCard>
          <VybeCard padding="sm">
            <div className="text-xs text-[var(--vybe-text-secondary)]">Deduplicated In-Flight Calls</div>
            <div className="text-xl font-black font-mono text-[var(--vybe-accent)] mt-1">
              {diagnostics.deduplicatedRequests}
            </div>
          </VybeCard>
        </div>

        <VybeCard padding="md" className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="text-xs font-bold uppercase tracking-wider text-[var(--vybe-text-secondary)]">
              Live Request Stream ({filteredRequests.length})
            </h3>
            <div className="flex items-center gap-1.5">
              {(['ALL', 'CACHE', 'DEDUP', 'REST'] as const).map(f => (
                <button
                  key={f}
                  type="button"
                  onClick={() => setStreamFilter(f)}
                  className={`px-2.5 py-1 rounded-lg text-[11px] font-bold border ${
                    streamFilter === f
                      ? 'bg-[var(--vybe-accent)] text-white keep-white border-transparent'
                      : 'bg-[var(--vybe-elevated)] border-[var(--vybe-border)] text-[var(--vybe-text-secondary)]'
                  }`}
                >
                  {f}
                </button>
              ))}
            </div>
          </div>

          {filteredRequests.length === 0 ? (
            <p className="text-xs text-[var(--vybe-text-muted)] font-mono py-4 text-center">
              No requests recorded for this filter.
            </p>
          ) : (
            <div className="space-y-1.5 max-h-80 overflow-y-auto no-scrollbar">
              {filteredRequests.map((r, i) => (
                <div
                  key={i}
                  className="p-2.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] flex items-center justify-between gap-3 text-xs font-mono"
                >
                  <div className="flex items-center gap-2 min-w-0">
                    <VybeStatusChip tone={r.fromCache ? 'success' : r.deduplicated ? 'accent' : 'info'}>
                      {r.fromCache ? 'CACHE' : r.deduplicated ? 'DEDUP' : 'REST'}
                    </VybeStatusChip>
                    <span className="truncate text-[var(--vybe-text)]">{r.endpoint}</span>
                  </div>
                  <span className="text-[11px] text-[var(--vybe-text-muted)] shrink-0">{r.durationMs}ms</span>
                </div>
              ))}
            </div>
          )}
        </VybeCard>
      </div>
    );
  }

  if (section === 'audit') {
    if (!permissions.viewAuditLogs) {
      return (
        <VybeEmptyState
          icon={Lock}
          title="Audit Logs Restricted"
          subtitle="Your staff role does not include security audit log inspection."
        />
      );
    }

    return (
      <div className="space-y-4 animate-fade-in">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-1.5">
            <button
              type="button"
              onClick={() => setAuditActionFilter('ALL')}
              className={`px-3 py-1.5 rounded-xl text-xs font-semibold border ${
                auditActionFilter === 'ALL'
                  ? 'bg-[var(--vybe-accent)] text-white keep-white border-transparent'
                  : 'bg-[var(--vybe-surface)] border-[var(--vybe-border)] text-[var(--vybe-text-secondary)]'
              }`}
            >
              All Events
            </button>
            {auditActions.map(act => (
              <button
                key={act}
                type="button"
                onClick={() => setAuditActionFilter(act)}
                className={`px-3 py-1.5 rounded-xl text-xs font-mono border ${
                  auditActionFilter === act
                    ? 'bg-[var(--vybe-accent)] text-white keep-white border-transparent'
                    : 'bg-[var(--vybe-surface)] border-[var(--vybe-border)] text-[var(--vybe-text-secondary)]'
                }`}
              >
                {act}
              </button>
            ))}
          </div>

          {permissions.exportData && (
            <VybeButton
              variant="secondary"
              size="sm"
              icon={Download}
              loading={exportingType === 'audit-logs'}
              onClick={() => triggerExport('audit-logs')}
            >
              Export Server CSV
            </VybeButton>
          )}
        </div>

        {filteredAuditLogs.length === 0 ? (
          <VybeEmptyState
            icon={ScrollText}
            title="No Audit Events Found"
            subtitle="Administrator actions recorded in admin_audit_logs will appear here."
          />
        ) : (
          <VybeCard padding="none" className="divide-y divide-[var(--vybe-border)] overflow-hidden">
            {filteredAuditLogs.map(log => (
              <div key={log.id} className="p-4 flex flex-col sm:flex-row sm:items-start justify-between gap-2 text-xs">
                <div className="space-y-1 min-w-0">
                  <div className="flex items-center gap-2 flex-wrap">
                    <VybeStatusChip tone="info">{log.action}</VybeStatusChip>
                    <span className="text-[var(--vybe-text-secondary)] font-mono break-all">
                      Target: {log.target}
                    </span>
                  </div>
                  <p className="text-[var(--vybe-text)] break-words">{log.details}</p>
                  <span className="text-[10px] text-[var(--vybe-text-muted)] block">Actor: {log.admin}</span>
                </div>
                <span className="text-[10px] text-[var(--vybe-text-muted)] font-mono shrink-0">{log.time}</span>
              </div>
            ))}
          </VybeCard>
        )}
      </div>
    );
  }

  // section === 'settings' (Platform Controls)
  const canEditConfig = permissions.managePlatformConfig;

  const handleSaveSettings = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!canEditConfig) return;
    setIsSavingConfig(true);
    try {
      await onSavePlatformConfig(draftConfig);
    } finally {
      setIsSavingConfig(false);
    }
  };

  return (
    <form onSubmit={handleSaveSettings} className="max-w-4xl space-y-6 animate-fade-in">
      {!canEditConfig && (
        <div className="p-4 rounded-2xl bg-amber-500/12 border border-amber-500/35 text-amber-500 text-xs flex items-start gap-3">
          <Lock className="w-4 h-4 shrink-0 mt-0.5" />
          <div>
            <strong className="block">Read-Only Platform Configuration</strong>
            <span>Only OWNER_ADMIN can persist global feature flags, maintenance mode, or safety limits.</span>
          </div>
        </div>
      )}

      {/* Maintenance & Announcement Controls */}
      <VybeCard padding="md" className="space-y-4">
        <div className="flex items-center justify-between gap-2 pb-2 border-b border-[var(--vybe-border)]">
          <div className="flex items-center gap-2">
            <Globe className="w-4 h-4 text-[var(--vybe-accent)]" />
            <div>
              <h2 className="text-sm font-bold text-[var(--vybe-text)]">Maintenance, Banners & Registration</h2>
              <p className="text-xs text-[var(--vybe-text-secondary)]">
                Synced immediately across VYBE Web and VYBE Android clients
              </p>
            </div>
          </div>
          <VybeStatusChip tone={configApiAvailable ? 'success' : 'info'}>
            {configApiAvailable ? 'Gateway Synced' : 'Supabase Live'}
          </VybeStatusChip>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div className="p-3.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-3">
            <div className="flex items-center justify-between">
              <div>
                <div className="text-xs font-bold text-[var(--vybe-text)]">Platform Maintenance Mode</div>
                <div className="text-[11px] text-[var(--vybe-text-secondary)]">Locks non-admin sessions with maintenance notice</div>
              </div>
              <button
                type="button"
                role="switch"
                disabled={!canEditConfig}
                aria-checked={draftConfig.maintenanceMode}
                aria-label="Platform Maintenance Mode"
                onClick={() => setDraftConfig(prev => ({ ...prev, maintenanceMode: !prev.maintenanceMode }))}
                className={`w-11 h-6 rounded-full transition-colors p-1 shrink-0 disabled:opacity-50 ${
                  draftConfig.maintenanceMode ? 'bg-red-500' : 'bg-[var(--vybe-surface)] border border-[var(--vybe-border)]'
                }`}
              >
                <div
                  className={`w-4 h-4 rounded-full bg-white transition-transform shadow-sm ${
                    draftConfig.maintenanceMode ? 'translate-x-5' : 'translate-x-0'
                  }`}
                />
              </button>
            </div>
            <input
              type="text"
              disabled={!canEditConfig}
              value={draftConfig.maintenanceMessage}
              onChange={e => setDraftConfig(prev => ({ ...prev, maintenanceMessage: e.target.value }))}
              placeholder="Maintenance notice shown to users..."
              className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)]"
            />
          </div>

          <div className="p-3.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-3">
            <div className="flex items-center justify-between">
              <div>
                <div className="text-xs font-bold text-[var(--vybe-text)]">Global Announcement Banner</div>
                <div className="text-[11px] text-[var(--vybe-text-secondary)]">Displays top notice bar on Web & Android</div>
              </div>
              <button
                type="button"
                role="switch"
                disabled={!canEditConfig}
                aria-checked={draftConfig.announcementActive}
                aria-label="Global Announcement Banner"
                onClick={() => setDraftConfig(prev => ({ ...prev, announcementActive: !prev.announcementActive }))}
                className={`w-11 h-6 rounded-full transition-colors p-1 shrink-0 disabled:opacity-50 ${
                  draftConfig.announcementActive ? 'bg-[var(--vybe-accent)]' : 'bg-[var(--vybe-surface)] border border-[var(--vybe-border)]'
                }`}
              >
                <div
                  className={`w-4 h-4 rounded-full bg-white transition-transform shadow-sm ${
                    draftConfig.announcementActive ? 'translate-x-5' : 'translate-x-0'
                  }`}
                />
              </button>
            </div>
            <input
              type="text"
              disabled={!canEditConfig}
              value={draftConfig.announcementBanner}
              onChange={e => setDraftConfig(prev => ({ ...prev, announcementBanner: e.target.value }))}
              placeholder="Announcement text..."
              className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)]"
            />
            <input
              type="url"
              disabled={!canEditConfig}
              value={draftConfig.announcementLink}
              onChange={e => setDraftConfig(prev => ({ ...prev, announcementLink: e.target.value }))}
              placeholder="Optional action link (https://...)"
              className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)]"
            />
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div>
            <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1.5">
              Account Registration Mode
            </label>
            <VybeSelect
              aria-label="Account Registration Mode"
              disabled={!canEditConfig}
              value={draftConfig.registrationMode}
              onChange={e => canEditConfig && setDraftConfig(prev => ({ ...prev, registrationMode: e.target.value as RegistrationMode }))}
            >
              <option value="OPEN">OPEN (Public Signup Enabled)</option>
              <option value="INVITE_ONLY">INVITE_ONLY (Restricted Onboarding)</option>
              <option value="CLOSED">CLOSED (New Signups Paused)</option>
            </VybeSelect>
          </div>

          <div>
            <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1.5">
              Community Guidelines URL
            </label>
            <input
              type="url"
              disabled={!canEditConfig}
              value={draftConfig.communityGuidelinesUrl}
              onChange={e => setDraftConfig(prev => ({ ...prev, communityGuidelinesUrl: e.target.value }))}
              className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)]"
            />
          </div>
        </div>
      </VybeCard>

      {/* Experience Feature Flags (All 14 Flags) */}
      <VybeCard padding="md" className="space-y-4">
        <div className="flex items-center justify-between gap-2 pb-2 border-b border-[var(--vybe-border)]">
          <div>
            <h2 className="text-sm font-bold text-[var(--vybe-text)]">Experience Feature Flags (14 Modules)</h2>
            <p className="text-xs text-[var(--vybe-text-secondary)]">
              Toggle platform modules across Social, GROW, Audio, Circles & Discovery
            </p>
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-x-6 divide-y md:divide-y-0 md:gap-y-3 divide-[var(--vybe-border)]">
          {EXPERIENCE_FLAGS.map(item => {
            const isEnabled = Boolean(draftConfig[item.key]);
            return (
              <div
                key={item.key}
                className="flex items-center justify-between gap-4 py-2.5 px-3 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)]"
              >
                <div className="min-w-0">
                  <div className="text-xs font-bold text-[var(--vybe-text)] truncate">{item.label}</div>
                  <div className="text-[11px] text-[var(--vybe-text-secondary)] line-clamp-2">{item.desc}</div>
                </div>
                <button
                  type="button"
                  role="switch"
                  disabled={!canEditConfig}
                  aria-checked={isEnabled}
                  aria-label={item.label}
                  onClick={() =>
                    setDraftConfig(prev => ({
                      ...prev,
                      [item.key]: !prev[item.key]
                    }))
                  }
                  className={`w-11 h-6 rounded-full transition-colors p-1 shrink-0 disabled:opacity-50 ${
                    isEnabled ? 'bg-[var(--vybe-accent)]' : 'bg-[var(--vybe-surface)] border border-[var(--vybe-border)]'
                  }`}
                >
                  <div
                    className={`w-4 h-4 rounded-full bg-white transition-transform shadow-sm ${
                      isEnabled ? 'translate-x-5' : 'translate-x-0'
                    }`}
                  />
                </button>
              </div>
            );
          })}
        </div>
      </VybeCard>

      {/* Android Release Gate & Safety Thresholds */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
        <VybeCard padding="md" className="space-y-3">
          <div className="flex items-center gap-2 font-bold text-xs text-[var(--vybe-text)]">
            <Smartphone className="w-4 h-4 text-[var(--vybe-accent)]" />
            <span>Android Versioning & Force Update</span>
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="text-[11px] text-[var(--vybe-text-secondary)] block mb-1">Min Version Code</label>
              <input
                type="number"
                min={1}
                disabled={!canEditConfig}
                value={draftConfig.minAndroidVersionCode}
                onChange={e =>
                  setDraftConfig(prev => ({
                    ...prev,
                    minAndroidVersionCode: Math.max(1, Number(e.target.value) || 1)
                  }))
                }
                className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs font-mono text-[var(--vybe-text)]"
              />
            </div>
            <div>
              <label className="text-[11px] text-[var(--vybe-text-secondary)] block mb-1">Latest Version Code</label>
              <input
                type="number"
                min={1}
                disabled={!canEditConfig}
                value={draftConfig.latestAndroidVersionCode}
                onChange={e =>
                  setDraftConfig(prev => ({
                    ...prev,
                    latestAndroidVersionCode: Math.max(1, Number(e.target.value) || 1)
                  }))
                }
                className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs font-mono text-[var(--vybe-text)]"
              />
            </div>
          </div>
          <div>
            <label className="text-[11px] text-[var(--vybe-text-secondary)] block mb-1">Force Update / APK Download URL</label>
            <input
              type="url"
              disabled={!canEditConfig}
              value={draftConfig.forceUpdateUrl}
              onChange={e => setDraftConfig(prev => ({ ...prev, forceUpdateUrl: e.target.value }))}
              placeholder="https://github.com/..."
              className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)]"
            />
          </div>
        </VybeCard>

        <VybeCard padding="md" className="space-y-3">
          <div className="flex items-center gap-2 font-bold text-xs text-[var(--vybe-text)]">
            <Shield className="w-4 h-4 text-[var(--vybe-accent)]" />
            <span>Trust & Safety Guardrails</span>
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="text-[11px] text-[var(--vybe-text-secondary)] block mb-1">Max Post Length</label>
              <input
                type="number"
                min={100}
                max={10000}
                disabled={!canEditConfig}
                value={draftConfig.safetyLimits.maxPostLength}
                onChange={e =>
                  setDraftConfig(prev => ({
                    ...prev,
                    safetyLimits: { ...prev.safetyLimits, maxPostLength: Number(e.target.value) || 2000 }
                  }))
                }
                className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs font-mono text-[var(--vybe-text)]"
              />
            </div>
            <div>
              <label className="text-[11px] text-[var(--vybe-text-secondary)] block mb-1">Max Media / Post</label>
              <input
                type="number"
                min={1}
                max={20}
                disabled={!canEditConfig}
                value={draftConfig.safetyLimits.maxMediaPerPost}
                onChange={e =>
                  setDraftConfig(prev => ({
                    ...prev,
                    safetyLimits: { ...prev.safetyLimits, maxMediaPerPost: Number(e.target.value) || 10 }
                  }))
                }
                className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs font-mono text-[var(--vybe-text)]"
              />
            </div>
            <div>
              <label className="text-[11px] text-[var(--vybe-text-secondary)] block mb-1">Auto-Hide Reports Threshold</label>
              <input
                type="number"
                min={1}
                max={100}
                disabled={!canEditConfig}
                value={draftConfig.safetyLimits.maxReportsBeforeAutoHide}
                onChange={e =>
                  setDraftConfig(prev => ({
                    ...prev,
                    safetyLimits: { ...prev.safetyLimits, maxReportsBeforeAutoHide: Number(e.target.value) || 5 }
                  }))
                }
                className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs font-mono text-[var(--vybe-text)]"
              />
            </div>
            <div>
              <label className="text-[11px] text-[var(--vybe-text-secondary)] block mb-1">New Account Cooldown (min)</label>
              <input
                type="number"
                min={0}
                max={10080}
                disabled={!canEditConfig}
                value={draftConfig.safetyLimits.newAccountCooldownMinutes}
                onChange={e =>
                  setDraftConfig(prev => ({
                    ...prev,
                    safetyLimits: { ...prev.safetyLimits, newAccountCooldownMinutes: Number(e.target.value) || 0 }
                  }))
                }
                className="w-full px-3 py-2 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs font-mono text-[var(--vybe-text)]"
              />
            </div>
          </div>
        </VybeCard>
      </div>

      {canEditConfig && (
        <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
          <VybeButton
            type="button"
            variant="secondary"
            size="md"
            icon={RotateCcw}
            onClick={() => setDraftConfig(platformConfig)}
          >
            Discard Unsaved Changes
          </VybeButton>
          <VybeButton
            type="submit"
            variant="primary"
            size="lg"
            icon={Save}
            loading={isSavingConfig}
          >
            Save Platform Controls
          </VybeButton>
        </div>
      )}

      <VybeCard padding="md" className="space-y-2 text-xs">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 font-bold text-[var(--vybe-text)]">
            <ShieldCheck className="w-4 h-4 text-emerald-500" />
            <span>Active Administrator Session</span>
          </div>
          <VybeStatusChip tone={isOwnerAdmin ? 'accent' : 'info'}>{adminRole}</VybeStatusChip>
        </div>
        <p className="text-[var(--vybe-text-secondary)]">
          Authenticated via Supabase Auth JWT & <code className="font-mono">admin_users</code> RLS as{' '}
          <strong className="text-[var(--vybe-text)]">{adminEmail}</strong>.
        </p>
      </VybeCard>
    </form>
  );
};
