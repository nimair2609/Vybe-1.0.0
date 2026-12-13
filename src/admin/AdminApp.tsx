import React, { useState, useEffect, useCallback } from 'react';
import {
  fetchLiveProfiles,
  fetchLivePosts,
  adminSignInWithPassword,
  getStoredAdminSession,
  adminSignOut,
  fetchLiveVerificationRequests,
  reviewVerificationRequestInSupabase,
  fetchLiveReports,
  updateReportStatusInSupabase,
  moderatePostInSupabase,
  suspendUserInSupabase,
  recordAdminAuditLogToSupabase,
  fetchLiveAuditLogs,
  fetchPlatformConfigPublic,
  LiveReportItem
} from '../services/supabaseService';
import {
  assignAdminBadgeGateway,
  downloadAdminCsvExport,
  fetchAdminAnalyticsTimeseries,
  fetchAdminBroadcastHistory,
  fetchAdminBusinessApplications,
  fetchAdminIdentity,
  fetchAdminModerationAppeals,
  fetchAdminOverviewStats,
  fetchAdminSupportTickets,
  saveAdminPlatformConfig,
  sendAdminBroadcastCampaign
} from '../services/adminExtendedService';
import { vybeDiagnostics, DiagnosticsSummary } from '../utils/performanceDiagnostics';
import {
  AdminAnalyticsPoint,
  AdminCapabilities,
  AdminDashboardMetrics,
  CampaignAudienceType,
  DEFAULT_ADMIN_CAPABILITIES,
  DEFAULT_PLATFORM_CONFIG,
  NotificationCampaignItem,
  OfficialVybeBadge,
  PlatformConfigState,
  Post,
  User
} from '../types';
import { VybeConfirmDialog, VybeToast } from '../components/VybeDesignSystem';
import { AdminLoginScreen } from './AdminLoginScreen';
import { AdminSidebar } from './AdminSidebar';
import { AdminTopBar } from './AdminTopBar';
import { AdminManagementViews } from './AdminManagementViews';
import { AdminSystemViews } from './AdminSystemViews';
import { AdminCommandSections } from './AdminCommandSections';
import { AdminOperationsViews } from './AdminOperationsViews';
import {
  AdminConfirmRequest,
  AdminSectionId,
  AdminThemeMode,
  AdminToastState,
  AuditRecord,
  VerificationApp
} from './types';

export const AdminApp: React.FC = () => {
  // Authentication State
  const [isAuthenticated, setIsAuthenticated] = useState<boolean>(() =>
    Boolean(getStoredAdminSession().token)
  );
  const [adminEmail, setAdminEmail] = useState<string>(
    () => getStoredAdminSession().email || ''
  );

  // Theme State (synced to <html data-mode="admin" data-theme="...">)
  const [themeMode, setThemeMode] = useState<AdminThemeMode>(() => {
    try {
      const saved = localStorage.getItem('vybe_admin_theme_mode');
      return saved === 'light' ? 'light' : 'dark';
    } catch {
      return 'dark';
    }
  });

  useEffect(() => {
    document.documentElement.setAttribute('data-mode', 'admin');
    document.documentElement.setAttribute('data-theme', themeMode);
    document.documentElement.classList.toggle('dark', themeMode === 'dark');
    try {
      localStorage.setItem('vybe_admin_theme_mode', themeMode);
    } catch {}
  }, [themeMode]);

  const toggleTheme = () => setThemeMode(prev => (prev === 'dark' ? 'light' : 'dark'));

  // Navigation & UI Chrome State
  const [activeSection, setActiveSection] = useState<AdminSectionId>('overview');
  const [sidebarCollapsed, setSidebarCollapsed] = useState(false);
  const [mobileDrawerOpen, setMobileDrawerOpen] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');

  // Live Platform State
  const [users, setUsers] = useState<User[]>([]);
  const [posts, setPosts] = useState<Post[]>([]);
  const [verificationQueue, setVerificationQueue] = useState<VerificationApp[]>([]);
  const [reports, setReports] = useState<LiveReportItem[]>([]);
  const [auditLogs, setAuditLogs] = useState<AuditRecord[]>([]);
  const [isLoadingData, setIsLoadingData] = useState(false);
  const [diagnostics, setDiagnostics] = useState<DiagnosticsSummary>(vybeDiagnostics.getSummary());
  const [apiHealthOk, setApiHealthOk] = useState<boolean | null>(null);
  const [configApiAvailable, setConfigApiAvailable] = useState<boolean>(false);
  const [adminRole, setAdminRole] = useState<string>('ADMIN');
  const [isOwnerAdmin, setIsOwnerAdmin] = useState<boolean>(false);
  const [permissions, setPermissions] = useState<AdminCapabilities>({ ...DEFAULT_ADMIN_CAPABILITIES });
  const [overviewStats, setOverviewStats] = useState<AdminDashboardMetrics | null>(null);
  const [analyticsSeries, setAnalyticsSeries] = useState<AdminAnalyticsPoint[]>([]);
  const [broadcastCampaigns, setBroadcastCampaigns] = useState<NotificationCampaignItem[]>([]);
  const [platformConfig, setPlatformConfig] = useState<PlatformConfigState>({ ...DEFAULT_PLATFORM_CONFIG });
  const [queueCounts, setQueueCounts] = useState({ businesses: 0, support: 0, appeals: 0 });

  // Feedback Toast & Confirm Dialog State
  const [toast, setToast] = useState<AdminToastState | null>(null);
  const [confirmState, setConfirmState] = useState<AdminConfirmRequest | null>(null);
  const [confirmLoading, setConfirmLoading] = useState(false);

  const showToast = useCallback((message: string, tone: AdminToastState['tone'] = 'info') => {
    setToast({ message, tone });
  }, []);

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(null), 4000);
    return () => clearTimeout(t);
  }, [toast]);

  // Diagnostics polling
  useEffect(() => {
    const timer = setInterval(() => {
      setDiagnostics(vybeDiagnostics.getSummary());
    }, 3000);
    return () => clearInterval(timer);
  }, []);

  const recordAudit = useCallback(
    (action: string, target: string, details: string) => {
      const activeEmail = localStorage.getItem('vybe_admin_email') || adminEmail || 'admin';
      const newLog: AuditRecord = {
        id: `log_${Date.now()}`,
        action,
        admin: activeEmail,
        target,
        details,
        time: 'Just now',
      };
      setAuditLogs(prev => [newLog, ...prev]);
      recordAdminAuditLogToSupabase({
        action,
        targetType: 'ADMIN_PORTAL',
        targetId: target,
        details: { summary: details },
      }).catch(() => {});
    },
    [adminEmail]
  );

  const refreshQueueCounts = useCallback(async () => {
    try {
      const [bizApps, tix, app] = await Promise.all([
        fetchAdminBusinessApplications(),
        fetchAdminSupportTickets(),
        fetchAdminModerationAppeals(),
      ]);
      setQueueCounts({
        businesses: bizApps.filter(b => b.verificationStatus === 'PENDING' || b.verificationStatus === 'MORE_INFO_REQUIRED').length,
        support: tix.filter(t => t.status === 'OPEN' || t.status === 'IN_PROGRESS' || t.status === 'WAITING_USER').length,
        appeals: app.filter(a => a.status === 'PENDING' || a.status === 'UNDER_REVIEW').length,
      });
    } catch {
      // ignore background queue refresh errors
    }
  }, []);

  const loadPlatformData = useCallback(async (forceRefresh: boolean = false) => {
    setIsLoadingData(true);
    try {
      const [
        liveUsers,
        livePosts,
        liveVerifs,
        liveReports,
        liveAudits,
        healthOk,
        liveConfig,
        identity,
        metrics,
        series,
        campaigns,
        bizApps,
        ticketsList,
        appealsList,
      ] = await Promise.all([
        fetchLiveProfiles({ forceRefresh }),
        fetchLivePosts(undefined, { limit: 50, forceRefresh }),
        fetchLiveVerificationRequests(),
        fetchLiveReports(),
        fetchLiveAuditLogs(),
        fetch('/api/v1/health').then(r => r.ok).catch(() => false),
        fetchPlatformConfigPublic(),
        fetchAdminIdentity(),
        fetchAdminOverviewStats(),
        fetchAdminAnalyticsTimeseries(14),
        fetchAdminBroadcastHistory(),
        fetchAdminBusinessApplications(),
        fetchAdminSupportTickets(),
        fetchAdminModerationAppeals(),
      ]);

      setUsers(liveUsers || []);
      setPosts(livePosts || []);
      setVerificationQueue(
        (liveVerifs || [])
          .filter(v => v.status === 'PENDING' || v.status === 'MORE_INFO_REQUIRED')
          .map(v => ({
            id: v.id,
            userId: v.userId,
            username: v.username,
            displayName: v.displayName,
            avatarUrl: v.avatarUrl,
            badge: v.badge,
            category: v.category,
            proof: v.proof,
            submittedAt: v.submittedAt,
          }))
      );
      setReports((liveReports || []).filter(r => r.status === 'OPEN' || r.status === 'INVESTIGATING'));
      setAuditLogs(
        (liveAudits || []).map(a => ({
          id: a.id,
          action: a.action,
          admin: a.adminEmail,
          target: `${a.targetType}:${a.targetId}`,
          details: a.details,
          time: a.createdAt,
        }))
      );
      setApiHealthOk(Boolean(healthOk));
      setConfigApiAvailable(Boolean(healthOk));
      if (liveConfig) {
        setPlatformConfig(liveConfig);
      }
      if (identity && identity.ok) {
        setAdminRole(identity.role || 'ADMIN');
        setIsOwnerAdmin(Boolean(identity.isOwner));
        setPermissions(identity.permissions);
      }
      setOverviewStats(metrics);
      setAnalyticsSeries(series || []);
      setBroadcastCampaigns(campaigns || []);
      setQueueCounts({
        businesses: (bizApps || []).filter(b => b.verificationStatus === 'PENDING' || b.verificationStatus === 'MORE_INFO_REQUIRED').length,
        support: (ticketsList || []).filter(t => t.status === 'OPEN' || t.status === 'IN_PROGRESS' || t.status === 'WAITING_USER').length,
        appeals: (appealsList || []).filter(a => a.status === 'PENDING' || a.status === 'UNDER_REVIEW').length,
      });
      setDiagnostics(vybeDiagnostics.getSummary());
    } catch (err) {
      console.warn('Admin data load notice:', err);
      showToast('Some data streams failed to refresh.', 'error');
    } finally {
      setIsLoadingData(false);
    }
  }, [showToast]);

  useEffect(() => {
    if (!isAuthenticated) return;
    loadPlatformData();
  }, [isAuthenticated, loadPlatformData]);

  const handleSignIn = async (email: string, password: string) => {
    const res = await adminSignInWithPassword(email, password);
    if (res.success) {
      setAdminEmail(email);
      setIsAuthenticated(true);
      recordAudit('ADMIN_LOGIN', email, 'Supabase administrator session authorized');
      showToast('Signed in to VYBE Command Center', 'success');
    }
    return res;
  };

  const handleLogout = () => {
    adminSignOut();
    setIsAuthenticated(false);
    showToast('Signed out of Admin Command Center', 'info');
  };

  const executeConfirm = async () => {
    if (!confirmState) return;
    setConfirmLoading(true);
    try {
      await confirmState.onConfirm();
      setConfirmState(null);
    } finally {
      setConfirmLoading(false);
    }
  };

  const handleToggleBadge = async (userId: string, badge: OfficialVybeBadge, vipExpiresAt?: string | null) => {
    const adminUserId = localStorage.getItem('vybe_admin_user_id') || '';
    if (adminUserId && adminUserId.toLowerCase() === userId.toLowerCase()) {
      showToast('Self-assignment or revocation of badges is prohibited.', 'error');
      return;
    }

    const targetUser = users.find(u => u.id === userId);
    if (!targetUser) return;
    const hasBadge = targetUser.badges.includes(badge);
    const nextGrant = !hasBadge;

    const res = await assignAdminBadgeGateway({
      userId,
      badge,
      grant: nextGrant,
      vipExpiresAt: badge === 'VIP_GOLD' && nextGrant ? vipExpiresAt || null : null,
      reason: 'Command Center badge update',
    });

    if (!res.ok) {
      showToast(res.error || 'Badge update rejected.', 'error');
      return;
    }

    setUsers(prev =>
      prev.map(u => {
        if (u.id !== userId) return u;
        const nextBadges = nextGrant
          ? Array.from(new Set([...u.badges, badge]))
          : u.badges.filter(b => b !== badge);
        return {
          ...u,
          badges: nextBadges,
          isVerified: badge === 'VERIFIED_BLUE' ? nextGrant : u.isVerified,
          isVip: badge === 'VIP_GOLD' ? nextGrant : u.isVip,
          isWorker: badge === 'WORKER_GREEN' ? nextGrant : u.isWorker,
          isVerifiedBusiness: badge === 'SHOP_GOLD' ? nextGrant : u.isVerifiedBusiness,
        };
      })
    );

    recordAudit(
      'BADGE_TOGGLE',
      userId,
      `${nextGrant ? 'Granted' : 'Revoked'} badge ${badge}${vipExpiresAt ? ` (expires ${vipExpiresAt})` : ''}`
    );
    showToast(`${nextGrant ? 'Granted' : 'Revoked'} ${badge} for @${targetUser.username}.`, 'success');
  };

  const handleModerateUser = async (user: User, action: 'SUSPEND' | 'BAN' | 'RESTORE') => {
    const res = await suspendUserInSupabase({
      userId: user.id,
      action,
      reason: `Moderation action (${action}) via Command Center`,
      durationHours: action === 'SUSPEND' ? 72 : undefined,
    });
    if (!res.ok) {
      showToast(res.error || 'User moderation failed.', 'error');
      return;
    }
    showToast(`Executed ${action} on @${user.username}.`, 'success');
    loadPlatformData(true);
  };

  const handleApproveVerification = async (app: VerificationApp) => {
    const res = await reviewVerificationRequestInSupabase({
      requestId: app.id,
      decision: 'APPROVED',
      notes: `Approved ${app.badge} via VYBE Command Center`,
    });
    if (!res.ok) {
      showToast(res.error || 'Failed approving verification request.', 'error');
      return;
    }
    setVerificationQueue(prev => prev.filter(a => a.id !== app.id));
    showToast(`Approved ${app.badge} for @${app.username}.`, 'success');
    loadPlatformData(true);
  };

  const handleRejectVerification = async (app: VerificationApp) => {
    const res = await reviewVerificationRequestInSupabase({
      requestId: app.id,
      decision: 'REJECTED',
      notes: 'Verification criteria not met',
    });
    if (!res.ok) {
      showToast(res.error || 'Failed declining verification request.', 'error');
      return;
    }
    setVerificationQueue(prev => prev.filter(a => a.id !== app.id));
    showToast(`Declined verification for @${app.username}.`, 'info');
    loadPlatformData(true);
  };

  const handleModeratePost = async (postId: string, action: 'ARCHIVE' | 'DELETE') => {
    const res = await moderatePostInSupabase({ postId, action });
    if (!res.ok) {
      showToast(res.error || `Failed to ${action.toLowerCase()} post.`, 'error');
      return;
    }
    setPosts(prev => prev.filter(p => p.id !== postId));
    showToast(action === 'ARCHIVE' ? 'Post archived.' : 'Post permanently deleted.', 'success');
  };

  const handleDismissReport = async (rep: LiveReportItem) => {
    const res = await updateReportStatusInSupabase({
      reportId: rep.id,
      status: 'DISMISSED',
      adminNotes: 'Dismissed via Command Center',
    });
    if (!res.ok) {
      showToast(res.error || 'Failed dismissing report.', 'error');
      return;
    }
    setReports(prev => prev.filter(r => r.id !== rep.id));
    showToast('Report dismissed.', 'success');
  };

  const handleResolveReportRemovePost = async (rep: LiveReportItem) => {
    const modRes = await moderatePostInSupabase({ postId: rep.targetId, action: 'DELETE' });
    if (!modRes.ok) {
      showToast(modRes.error || 'Failed removing reported post.', 'error');
      return;
    }
    const repRes = await updateReportStatusInSupabase({
      reportId: rep.id,
      status: 'RESOLVED',
      adminNotes: 'Post removed via moderation',
    });
    if (repRes.ok) {
      setReports(prev => prev.filter(r => r.id !== rep.id));
    }
    setPosts(prev => prev.filter(p => p.id !== rep.targetId));
    showToast('Reported post removed and report resolved.', 'success');
  };

  const handleResolveReportSuspendUser = async (rep: LiveReportItem) => {
    const susRes = await suspendUserInSupabase({
      userId: rep.targetId,
      action: 'SUSPEND',
      reason: rep.reason,
      durationHours: 72,
    });
    if (!susRes.ok) {
      showToast(susRes.error || 'Failed suspending account.', 'error');
      return;
    }
    const repRes = await updateReportStatusInSupabase({
      reportId: rep.id,
      status: 'RESOLVED',
      adminNotes: 'Account suspended 72h',
    });
    if (repRes.ok) {
      setReports(prev => prev.filter(r => r.id !== rep.id));
    }
    showToast(`Account ${rep.targetId} suspended for 72h.`, 'success');
  };

  const handleSendCampaign = async (payload: {
    title: string;
    body: string;
    audienceType: CampaignAudienceType;
    targetUserId?: string;
    destination?: string;
  }): Promise<boolean> => {
    const res = await sendAdminBroadcastCampaign(payload);
    if (!res.ok) {
      showToast(res.error || 'Push campaign failed.', 'error');
      return false;
    }
    recordAudit('BROADCAST_SENT', payload.audienceType, `Title: "${payload.title}" → ${res.delivered ?? 0}/${res.totalDevices ?? 0} devices`);
    showToast(`Campaign sent (${res.delivered ?? 0}/${res.totalDevices ?? 0} devices).`, 'success');
    const history = await fetchAdminBroadcastHistory();
    setBroadcastCampaigns(history);
    return true;
  };

  const handleSavePlatformConfig = async (nextConfig: PlatformConfigState): Promise<boolean> => {
    const res = await saveAdminPlatformConfig(nextConfig);
    if (!res.ok) {
      showToast(res.error || 'Could not save platform controls.', 'error');
      return false;
    }
    setPlatformConfig(nextConfig);
    recordAudit(
      'PLATFORM_CONFIG_UPDATED',
      'platform_config',
      `Updated controls (maintenance=${nextConfig.maintenanceMode}, reg=${nextConfig.registrationMode})`
    );
    showToast('Platform controls saved & synced.', 'success');
    return true;
  };

  const handleExportCsv = async (type: 'users' | 'reports' | 'support-tickets' | 'audit-logs') => {
    const res = await downloadAdminCsvExport(type);
    if (!res.ok) {
      showToast(res.error || `Failed exporting ${type} CSV.`, 'error');
      return;
    }
    recordAudit('DATA_EXPORT_CSV', type, `Exported ${type} CSV snapshot`);
    showToast(`Downloaded ${type} CSV.`, 'success');
  };

  if (!isAuthenticated) {
    return (
      <AdminLoginScreen
        initialEmail={adminEmail}
        themeMode={themeMode}
        onToggleTheme={toggleTheme}
        onSignIn={handleSignIn}
      />
    );
  }

  const pendingQueueCount =
    verificationQueue.length + reports.length + queueCounts.businesses + queueCounts.support + queueCounts.appeals;
  const isManagementSection =
    activeSection === 'users' ||
    activeSection === 'verifications' ||
    activeSection === 'content' ||
    activeSection === 'reports';
  const isCommandSection =
    activeSection === 'staff' ||
    activeSection === 'circles' ||
    activeSection === 'grow' ||
    activeSection === 'audio';
  const isOperationsSection =
    activeSection === 'businesses' ||
    activeSection === 'support' ||
    activeSection === 'appeals' ||
    activeSection === 'experiences';

  return (
    <div className="vybe-app-shell min-h-screen flex">
      <AdminSidebar
        activeSection={activeSection}
        onSelectSection={setActiveSection}
        collapsed={sidebarCollapsed}
        mobileOpen={mobileDrawerOpen}
        onCloseMobile={() => setMobileDrawerOpen(false)}
        counts={{
          users: users.length,
          verifications: verificationQueue.length,
          businesses: queueCounts.businesses,
          posts: posts.length,
          reports: reports.length,
          support: queueCounts.support,
          appeals: queueCounts.appeals,
        }}
        permissions={permissions}
        adminEmail={adminEmail}
        adminRole={adminRole}
        isOwnerAdmin={isOwnerAdmin}
        onLogout={handleLogout}
      />

      <div className="flex-1 flex flex-col min-w-0">
        <AdminTopBar
          activeSection={activeSection}
          sidebarCollapsed={sidebarCollapsed}
          onToggleCollapse={() => setSidebarCollapsed(c => !c)}
          onOpenMobileDrawer={() => setMobileDrawerOpen(true)}
          searchQuery={searchQuery}
          onSearchChange={setSearchQuery}
          isLoading={isLoadingData}
          onSync={() => loadPlatformData(true)}
          themeMode={themeMode}
          onToggleTheme={toggleTheme}
          pendingCount={pendingQueueCount}
          onJumpToPending={() =>
            setActiveSection(
              verificationQueue.length > 0
                ? 'verifications'
                : queueCounts.businesses > 0
                  ? 'businesses'
                  : reports.length > 0
                    ? 'reports'
                    : queueCounts.support > 0
                      ? 'support'
                      : 'appeals'
            )
          }
        />

        <main className="flex-1 p-4 sm:p-6 max-w-7xl w-full mx-auto">
          {isManagementSection ? (
            <AdminManagementViews
              section={activeSection}
              searchQuery={searchQuery}
              onSearchChange={setSearchQuery}
              permissions={permissions}
              users={users}
              posts={posts}
              verificationQueue={verificationQueue}
              reports={reports}
              onToggleBadge={handleToggleBadge}
              onModerateUser={handleModerateUser}
              onInspectUser={(u) =>
                recordAudit('USER_INSPECT', u.username, 'Inspected profile & safety history')
              }
              onApproveVerification={handleApproveVerification}
              onRejectVerification={handleRejectVerification}
              onModeratePost={handleModeratePost}
              onDismissReport={handleDismissReport}
              onResolveReportRemovePost={handleResolveReportRemovePost}
              onResolveReportSuspendUser={handleResolveReportSuspendUser}
              requestConfirm={setConfirmState}
            />
          ) : isCommandSection ? (
            <AdminCommandSections
              section={activeSection}
              searchQuery={searchQuery}
              users={users}
              permissions={permissions}
              isOwnerAdmin={isOwnerAdmin}
              adminRole={adminRole}
              onShowToast={showToast}
              onRecordAudit={recordAudit}
              requestConfirm={setConfirmState}
            />
          ) : isOperationsSection ? (
            <AdminOperationsViews
              section={activeSection}
              searchQuery={searchQuery}
              permissions={permissions}
              onShowToast={showToast}
              onRecordAudit={recordAudit}
              requestConfirm={setConfirmState}
              onQueueCountsChanged={refreshQueueCounts}
            />
          ) : (
            <AdminSystemViews
              section={activeSection as Extract<AdminSectionId, 'overview' | 'broadcast' | 'diagnostics' | 'audit' | 'settings'>}
              searchQuery={searchQuery}
              permissions={permissions}
              users={users}
              posts={posts}
              verificationQueue={verificationQueue}
              reports={reports}
              auditLogs={auditLogs}
              diagnostics={diagnostics}
              apiHealthOk={apiHealthOk}
              configApiAvailable={configApiAvailable}
              platformConfig={platformConfig}
              analyticsSeries={analyticsSeries}
              broadcastCampaigns={broadcastCampaigns}
              overviewStats={overviewStats}
              isOwnerAdmin={isOwnerAdmin}
              adminRole={adminRole}
              adminEmail={adminEmail}
              onNavigate={setActiveSection}
              onResetDiagnostics={() => {
                vybeDiagnostics.reset();
                setDiagnostics(vybeDiagnostics.getSummary());
                showToast('Diagnostics counters reset.', 'info');
              }}
              onSendCampaign={handleSendCampaign}
              onSavePlatformConfig={handleSavePlatformConfig}
              onExportCsv={handleExportCsv}
              requestConfirm={setConfirmState}
            />
          )}
        </main>
      </div>

      <VybeConfirmDialog
        open={Boolean(confirmState)}
        title={confirmState?.title || ''}
        description={confirmState?.description || ''}
        confirmLabel={confirmState?.confirmLabel || 'Confirm'}
        tone={confirmState?.tone || 'danger'}
        loading={confirmLoading}
        onConfirm={executeConfirm}
        onCancel={() => !confirmLoading && setConfirmState(null)}
      />

      <VybeToast
        message={toast?.message || null}
        tone={toast?.tone || 'info'}
        onDismiss={() => setToast(null)}
      />
    </div>
  );
};
