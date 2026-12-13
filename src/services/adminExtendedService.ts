import {
  AdminAnalyticsPoint,
  AdminCapabilities,
  AdminDashboardMetrics,
  AdminExperiencesSnapshot,
  AdminStaffMember,
  AdminStaffRole,
  AdminUserHistory,
  AudioTrack,
  BusinessApplicationItem,
  CampaignAudienceType,
  DEFAULT_ADMIN_CAPABILITIES,
  DEFAULT_PLATFORM_CONFIG,
  ModerationAppealItem,
  NotificationCampaignItem,
  OfficialVybeBadge,
  PlatformConfigState,
  SupportTicketItem,
  SupportTicketPriority,
  SupportTicketStatus
} from '../types';
import {
  SUPABASE_URL,
  UUID_REGEX,
  getAdminAuthHeaders,
  recordAdminAuditLogToSupabase,
  resolveMediaUrl
} from './supabaseService';

function getApiBase(): string {
  if (typeof window !== 'undefined' && window.location?.origin) {
    return `${window.location.origin}/api/v1`;
  }
  return '/api/v1';
}

export function deriveCapabilitiesForRole(role?: string): AdminCapabilities {
  const r = String(role || '').toUpperCase().trim();
  if (r === 'OWNER_ADMIN' || r === 'SUPER_ADMIN') {
    return {
      viewDashboard: true,
      viewAnalytics: true,
      viewAuditLogs: true,
      exportData: true,
      moderateContent: true,
      resolveReports: true,
      moderateCircles: true,
      moderateGrow: true,
      moderateExperiences: true,
      manageAudio: true,
      suspendUsers: true,
      banUsers: true,
      grantBadges: true,
      grantWorkerBadge: true,
      manageVerifications: true,
      manageBusinesses: true,
      manageSupportTickets: true,
      reviewAppeals: true,
      manageStaff: true,
      managePlatformConfig: true,
      sendBroadcastPush: true,
      publishGrowPrograms: true
    };
  }
  if (r === 'ADMIN' || r === 'MODERATOR') {
    return {
      ...DEFAULT_ADMIN_CAPABILITIES,
      viewDashboard: true,
      viewAnalytics: true,
      viewAuditLogs: true,
      moderateContent: true,
      resolveReports: true,
      moderateCircles: true,
      moderateGrow: true,
      moderateExperiences: true,
      manageAudio: true,
      suspendUsers: true,
      grantBadges: true,
      manageVerifications: true,
      reviewAppeals: true
    };
  }
  if (r === 'SUPPORT_ADMIN') {
    return {
      ...DEFAULT_ADMIN_CAPABILITIES,
      viewDashboard: true,
      manageSupportTickets: true,
      reviewAppeals: true,
      manageBusinesses: true,
      manageVerifications: true
    };
  }
  if (r === 'ANALYST') {
    return {
      ...DEFAULT_ADMIN_CAPABILITIES,
      viewDashboard: true,
      viewAnalytics: true,
      viewAuditLogs: true,
      exportData: true
    };
  }
  return { ...DEFAULT_ADMIN_CAPABILITIES };
}

export async function fetchAdminIdentity(): Promise<{
  ok: boolean;
  userId?: string;
  email?: string;
  role?: AdminStaffRole;
  isOwner?: boolean;
  permissions: AdminCapabilities;
}> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, permissions: { ...DEFAULT_ADMIN_CAPABILITIES } };
  try {
    const apiRes = await fetch(`${getApiBase()}/admin/me`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (apiRes && apiRes.ok) {
      const json = await apiRes.json();
      const role = String(json?.role || 'MODERATOR').toUpperCase() as AdminStaffRole;
      const isOwner = Boolean(json?.isOwner || json?.isSuperAdmin || role === 'OWNER_ADMIN' || role === 'SUPER_ADMIN');
      const permissions =
        json?.permissions && typeof json.permissions === 'object'
          ? { ...deriveCapabilitiesForRole(role), ...json.permissions }
          : deriveCapabilitiesForRole(role);
      return {
        ok: true,
        userId: json?.userId || auth.adminId,
        email: json?.email || auth.adminEmail,
        role,
        isOwner,
        permissions
      };
    }
  } catch {
    // fallback to Supabase RPC / table
  }
  try {
    const res = await fetch(
      `${SUPABASE_URL}/rest/v1/admin_users?user_id=eq.${encodeURIComponent(auth.adminId)}&select=user_id,email,role,is_active&limit=1`,
      { headers: auth.headers }
    );
    if (!res.ok) return { ok: false, permissions: { ...DEFAULT_ADMIN_CAPABILITIES } };
    const rows = await res.json();
    const row = Array.isArray(rows) ? rows[0] : rows;
    if (!row || row.is_active !== true) return { ok: false, permissions: { ...DEFAULT_ADMIN_CAPABILITIES } };
    const role = String(row.role || 'MODERATOR').toUpperCase() as AdminStaffRole;
    const isOwner = role === 'OWNER_ADMIN' || role === 'SUPER_ADMIN';
    return {
      ok: true,
      userId: row.user_id,
      email: row.email || auth.adminEmail,
      role,
      isOwner,
      permissions: deriveCapabilitiesForRole(role)
    };
  } catch {
    return { ok: false, permissions: { ...DEFAULT_ADMIN_CAPABILITIES } };
  }
}

function unwrapDashboardMetrics(raw: any): AdminDashboardMetrics {
  const s = raw?.stats && typeof raw.stats === 'object' ? raw.stats : raw || {};
  const u = s.users && typeof s.users === 'object' ? s.users : {};
  const c = s.content && typeof s.content === 'object' ? s.content : {};
  const m = s.moderation && typeof s.moderation === 'object' ? s.moderation : {};
  const e = s.ecosystem && typeof s.ecosystem === 'object' ? s.ecosystem : {};
  const p = s.push && typeof s.push === 'object' ? s.push : {};
  const x = s.experiences && typeof s.experiences === 'object' ? s.experiences : {};

  const dau = Number(u.dau ?? s.dau_users ?? 0);
  const wau = Number(u.wau ?? s.wau_users ?? 0);
  const mau = Number(u.mau ?? s.mau_users ?? 0);
  const pendingReports = Number(m.pendingReports ?? s.pending_reports ?? s.pendingReportsCount ?? 0);

  return {
    totalUsers: Number(u.total ?? s.total_users ?? s.usersCount ?? 0),
    dauUsers: dau,
    wauUsers: wau,
    mauUsers: mau,
    activeDailyUsers: dau,
    activeWeeklyUsers: wau,
    activeMonthlyUsers: mau,
    newUsers24h: Number(u.newToday ?? s.new_users_24h ?? 0),
    newUsers7d: Number(u.newWeek ?? s.new_users_7d ?? 0),
    suspendedUsers: Number(u.suspended ?? s.suspended_users ?? 0),
    bannedUsers: Number(u.banned ?? s.banned_users ?? 0),
    verifiedUsers: Number(u.verified ?? 0),
    vipUsers: Number(u.vip ?? 0),
    officialUsers: Number(u.official ?? 0),
    totalPosts: Number(c.totalPosts ?? s.total_posts ?? s.postsCount ?? 0),
    unfilteredPosts: Number(c.unfiltered ?? 0),
    totalStories: Number(c.stories ?? s.total_stories ?? 0),
    totalComments: Number(c.totalComments ?? s.total_comments ?? 0),
    totalLikes: Number(c.totalLikes ?? s.total_likes ?? 0),
    totalSaves: Number(c.totalSaves ?? 0),
    totalMessages: Number(c.totalMessages ?? s.total_messages ?? 0),
    totalCircles: Number(e.circles ?? s.total_circles ?? 0),
    circlePosts: Number(e.circlePosts ?? 0),
    totalPrograms: Number(e.growthPrograms ?? s.total_programs ?? 0),
    totalProjects: Number(e.projects ?? s.total_projects ?? 0),
    totalOpportunities: Number(e.opportunities ?? s.total_opportunities ?? 0),
    totalApplications: Number(e.applications ?? 0),
    audioTracksCount: Number(e.audioTracks ?? 0),
    activeDevices: Number(p.activeDevices ?? s.active_devices ?? 0),
    totalReports: Number(m.totalReports ?? 0),
    pendingReports,
    openReports: pendingReports,
    pendingVerifications: Number(m.verificationPending ?? s.pending_verifications ?? s.pendingVerificationsCount ?? 0),
    circleReportsOpen: Number(m.circleReportsOpen ?? 0),
    opportunityReportsOpen: Number(m.opportunityReportsOpen ?? 0),
    openTickets: Number(m.openTickets ?? 0),
    pendingAppeals: Number(m.pendingAppeals ?? 0),
    businessPending: Number(m.businessPending ?? 0),
    liveRoomsCount: Number(x.liveRooms ?? 0),
    pollsCount: Number(x.polls ?? 0),
    capsulesCount: Number(x.capsules ?? 0),
    doubleTakesCount: Number(x.doubleTakes ?? 0),
    crossedPathsCount: Number(x.crossedPaths ?? 0)
  };
}

export async function fetchAdminDashboardMetrics(): Promise<AdminDashboardMetrics> {
  const empty = unwrapDashboardMetrics({});
  const auth = getAdminAuthHeaders();
  if (!auth) return empty;
  try {
    const res = await fetch(`${getApiBase()}/admin/overview-stats`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (res && res.ok) {
      const d = await res.json();
      return unwrapDashboardMetrics(d);
    }
  } catch {
    // fallback directly to RPC
  }
  try {
    const rpcRes = await fetch(`${SUPABASE_URL}/rest/v1/rpc/get_admin_dashboard_metrics`, {
      method: 'POST',
      headers: auth.headers,
      body: '{}'
    });
    if (!rpcRes.ok) return empty;
    const d = await rpcRes.json();
    return unwrapDashboardMetrics(d);
  } catch {
    return empty;
  }
}

export const fetchAdminOverviewStats = fetchAdminDashboardMetrics;

export async function fetchAdminAnalyticsTimeseries(days: number = 14): Promise<AdminAnalyticsPoint[]> {
  const auth = getAdminAuthHeaders();
  if (!auth) return [];
  const safeDays = Math.max(3, Math.min(90, days || 14));
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/analytics/timeseries?days=${safeDays}`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (gwRes && gwRes.ok) {
      const json = await gwRes.json();
      if (Array.isArray(json?.series)) return json.series;
    }
  } catch {
    // fallback to Supabase RPC
  }
  try {
    const res = await fetch(`${SUPABASE_URL}/rest/v1/rpc/get_admin_analytics_timeseries`, {
      method: 'POST',
      headers: auth.headers,
      body: JSON.stringify({ p_days: safeDays })
    });
    if (!res.ok) return [];
    const data = await res.json();
    return Array.isArray(data?.series) ? data.series : [];
  } catch {
    return [];
  }
}

export async function fetchAdminUserHistory(userId: string): Promise<AdminUserHistory> {
  const empty: AdminUserHistory = { userId, moderationActions: [], appeals: [], tickets: [], reportsAgainst: [] };
  const auth = getAdminAuthHeaders();
  if (!auth || !UUID_REGEX.test(userId)) return empty;
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/user-history?userId=${encodeURIComponent(userId)}`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (gwRes && gwRes.ok) {
      const json = await gwRes.json();
      return {
        userId,
        moderationActions: Array.isArray(json?.moderationActions) ? json.moderationActions : [],
        appeals: Array.isArray(json?.appeals) ? json.appeals.map(mapAppealRow) : [],
        tickets: Array.isArray(json?.tickets) ? json.tickets.map(mapSupportTicketAdminRow) : [],
        reportsAgainst: Array.isArray(json?.reportsAgainst) ? json.reportsAgainst : []
      };
    }
  } catch {
    // fallback directly to Supabase REST
  }
  try {
    const [modRes, appRes, tktRes, repRes] = await Promise.all([
      fetch(`${SUPABASE_URL}/rest/v1/user_moderation_actions?user_id=eq.${encodeURIComponent(userId)}&order=created_at.desc&limit=25`, { headers: auth.headers }),
      fetch(`${SUPABASE_URL}/rest/v1/moderation_appeals?user_id=eq.${encodeURIComponent(userId)}&order=created_at.desc&limit=20`, { headers: auth.headers }),
      fetch(`${SUPABASE_URL}/rest/v1/support_tickets?user_id=eq.${encodeURIComponent(userId)}&order=created_at.desc&limit=20`, { headers: auth.headers }),
      fetch(`${SUPABASE_URL}/rest/v1/reports?target_id=eq.${encodeURIComponent(userId)}&order=created_at.desc&limit=20`, { headers: auth.headers })
    ]);
    return {
      userId,
      moderationActions: modRes.ok ? await modRes.json() : [],
      appeals: appRes.ok ? (await appRes.json()).map(mapAppealRow) : [],
      tickets: tktRes.ok ? (await tktRes.json()).map(mapSupportTicketAdminRow) : [],
      reportsAgainst: repRes.ok ? await repRes.json() : []
    };
  } catch {
    return empty;
  }
}

export async function fetchAdminStaffDirectory(): Promise<AdminStaffMember[]> {
  const auth = getAdminAuthHeaders();
  if (!auth) return [];
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/staff`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (gwRes && gwRes.ok) {
      const json = await gwRes.json();
      if (Array.isArray(json?.staff)) {
        return json.staff.map((r: any) => ({
          userId: r.id || r.user_id,
          role: String(r.role || 'MODERATOR').toUpperCase() as AdminStaffRole,
          isActive: r.is_active !== false,
          email: r.email || '',
          username: r.username || undefined,
          displayName: r.display_name || r.username || 'VYBE Staff',
          avatarUrl: r.avatar_url ? resolveMediaUrl(r.avatar_url) : undefined,
          createdAtIso: r.created_at
        }));
      }
    }
  } catch {
    // fallback directly to Supabase REST
  }
  try {
    const res = await fetch(
      `${SUPABASE_URL}/rest/v1/admin_users?select=user_id,email,role,is_active,created_at,profiles:user_id(username,display_name,avatar_url)&order=created_at.asc&limit=100`,
      { headers: auth.headers }
    );
    if (!res.ok) return [];
    const rows = await res.json();
    if (!Array.isArray(rows)) return [];
    return rows.map((r: any) => ({
      userId: r.user_id,
      role: String(r.role || 'MODERATOR').toUpperCase() as AdminStaffRole,
      isActive: Boolean(r.is_active),
      email: r.email || '',
      username: r.profiles?.username || undefined,
      displayName: r.profiles?.display_name || r.profiles?.username || 'VYBE Staff',
      avatarUrl: r.profiles?.avatar_url ? resolveMediaUrl(r.profiles.avatar_url) : undefined,
      createdAtIso: r.created_at
    }));
  } catch {
    return [];
  }
}

export async function assignAdminStaffRole(params: {
  targetUserId: string;
  role: AdminStaffRole | 'USER' | 'REVOKE';
  isActive?: boolean;
  email?: string;
  username?: string;
}): Promise<{ ok: boolean; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };
  if (!UUID_REGEX.test(params.targetUserId)) return { ok: false, error: 'Valid user UUID required.' };

  const targetRole = params.isActive === false ? 'USER' : params.role;
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/set-role`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${auth.token}`,
        'Content-Type': 'application/json'
      },
      body: JSON.stringify({
        userId: params.targetUserId,
        targetUserId: params.targetUserId,
        role: targetRole,
        email: params.email,
        username: params.username
      })
    }).catch(() => null);
    if (gwRes && gwRes.ok) return { ok: true };
    if (gwRes && (gwRes.status === 401 || gwRes.status === 403 || gwRes.status === 400)) {
      const err = await gwRes.json().catch(() => ({}));
      return { ok: false, error: err?.error || 'Owner Admin permission required.' };
    }
  } catch {
    // fallback directly to RPC
  }

  try {
    const res = await fetch(`${SUPABASE_URL}/rest/v1/rpc/admin_set_staff_role`, {
      method: 'POST',
      headers: auth.headers,
      body: JSON.stringify({
        p_target_user_id: params.targetUserId,
        p_role: targetRole
      })
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      return { ok: false, error: err?.message || err?.error || 'Only Owner Admin can modify admin staff roles.' };
    }
    return { ok: true };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error assigning role.' };
  }
}

export async function assignAdminBadgeGateway(params: {
  userId: string;
  badge: OfficialVybeBadge;
  grant: boolean;
  vipExpiresAt?: string | null;
  reason?: string;
}): Promise<{ ok: boolean; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };
  if (!UUID_REGEX.test(params.userId)) return { ok: false, error: 'Valid user UUID required.' };

  try {
    const gwRes = await fetch(`${getApiBase()}/admin/assign-badge`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${auth.token}`,
        'Content-Type': 'application/json'
      },
      body: JSON.stringify({
        userId: params.userId,
        badgeType: params.badge,
        value: params.grant,
        vipExpiresAt: params.vipExpiresAt || null,
        reason: params.reason
      })
    }).catch(() => null);
    if (gwRes && gwRes.ok) return { ok: true };
    if (gwRes && (gwRes.status === 400 || gwRes.status === 401 || gwRes.status === 403)) {
      const err = await gwRes.json().catch(() => ({}));
      return { ok: false, error: err?.error || 'Badge permission denied.' };
    }
  } catch {
    // fallback directly to RPC
  }

  const catMap: Record<OfficialVybeBadge, string> = {
    VERIFIED_BLUE: 'VERIFIED',
    VIP_GOLD: 'VIP',
    SHOP_GOLD: 'SHOP',
    WORKER_GREEN: 'WORKER'
  };
  try {
    const res = await fetch(`${SUPABASE_URL}/rest/v1/rpc/admin_assign_badge`, {
      method: 'POST',
      headers: auth.headers,
      body: JSON.stringify({
        p_target_user_id: params.userId,
        p_badge_category: catMap[params.badge],
        p_is_grant: params.grant,
        p_admin_id: UUID_REGEX.test(auth.adminId) ? auth.adminId : null,
        p_vip_expires_at: params.vipExpiresAt || null,
        p_reason: params.reason || `Command Center ${params.grant ? 'grant' : 'revoke'}`,
        p_require_acceptance: false,
        p_worker_mandatory: params.badge === 'WORKER_GREEN'
      })
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      return { ok: false, error: err?.message || err?.error || `Badge assignment failed (${res.status}).` };
    }
    return { ok: true };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error assigning badge.' };
  }
}

export async function fetchAdminCirclesModeration(): Promise<{ circles: any[]; reports: any[] }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { circles: [], reports: [] };
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/circles`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (gwRes && gwRes.ok) {
      const json = await gwRes.json();
      return {
        circles: Array.isArray(json?.circles) ? json.circles : [],
        reports: Array.isArray(json?.reports) ? json.reports : []
      };
    }
  } catch {
    // fallback directly to Supabase REST
  }
  try {
    const [circlesRes, reportsRes] = await Promise.all([
      fetch(
        `${SUPABASE_URL}/rest/v1/communities?select=id,name,description,category,join_mode,members_count,is_verified,created_at,creator:creator_id(id,username,display_name)&order=created_at.desc&limit=100`,
        { headers: auth.headers }
      ),
      fetch(
        `${SUPABASE_URL}/rest/v1/community_reports?select=id,community_id,reporter_id,reason,status,created_at&order=created_at.desc&limit=60`,
        { headers: auth.headers }
      ).catch(() => null)
    ]);
    return {
      circles: circlesRes.ok ? await circlesRes.json() : [],
      reports: reportsRes && reportsRes.ok ? await reportsRes.json() : []
    };
  } catch {
    return { circles: [], reports: [] };
  }
}

export async function fetchAdminCirclesList(): Promise<any[]> {
  const { circles } = await fetchAdminCirclesModeration();
  return circles;
}

export async function moderateCircleAdmin(params: {
  circleId?: string;
  reportId?: string;
  action: 'VERIFY' | 'UNVERIFY' | 'ARCHIVE' | 'UNARCHIVE' | 'RESTORE' | 'DELETE' | 'RESOLVE_REPORT' | 'DISMISS_REPORT';
}): Promise<{ ok: boolean; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };

  try {
    const gwRes = await fetch(`${getApiBase()}/admin/circles/moderate`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${auth.token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({
        communityId: params.circleId,
        reportId: params.reportId,
        action: params.action
      })
    }).catch(() => null);
    if (gwRes && gwRes.ok) return { ok: true };
    if (gwRes && (gwRes.status === 400 || gwRes.status === 401 || gwRes.status === 403)) {
      const err = await gwRes.json().catch(() => ({}));
      return { ok: false, error: err?.error || 'Circle moderation permission denied.' };
    }
  } catch {
    // fallback directly to Supabase REST
  }

  try {
    if ((params.action === 'RESOLVE_REPORT' || params.action === 'DISMISS_REPORT') && params.reportId) {
      const nextStatus = params.action === 'DISMISS_REPORT' ? 'DISMISSED' : 'RESOLVED';
      const res = await fetch(`${SUPABASE_URL}/rest/v1/community_reports?id=eq.${encodeURIComponent(params.reportId)}`, {
        method: 'PATCH',
        headers: { ...auth.headers, Prefer: 'return=minimal' },
        body: JSON.stringify({ status: nextStatus })
      });
      if (!res.ok) return { ok: false, error: `Report update failed (${res.status}).` };
      await recordAdminAuditLogToSupabase({ action: `CIRCLE_REPORT_${nextStatus}`, targetType: 'community_reports', targetId: params.reportId });
      return { ok: true };
    }
    if (!params.circleId) return { ok: false, error: 'circleId required.' };
    const url = `${SUPABASE_URL}/rest/v1/communities?id=eq.${encodeURIComponent(params.circleId)}`;
    const isDelete = params.action === 'DELETE';
    const patch =
      params.action === 'VERIFY'
        ? { is_verified: true }
        : params.action === 'UNVERIFY'
          ? { is_verified: false }
          : params.action === 'ARCHIVE'
            ? { is_archived: true }
            : { is_archived: false };
    const res = await fetch(url, {
      method: isDelete ? 'DELETE' : 'PATCH',
      headers: { ...auth.headers, Prefer: 'return=minimal' },
      ...(isDelete ? {} : { body: JSON.stringify(patch) })
    });
    if (!res.ok) return { ok: false, error: `Circle action failed (${res.status}).` };
    await recordAdminAuditLogToSupabase({ action: `CIRCLE_${params.action}`, targetType: 'communities', targetId: params.circleId });
    return { ok: true };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error.' };
  }
}

export const moderateAdminCircle = moderateCircleAdmin;

export async function fetchAdminGrowModeration(): Promise<{
  programs: any[];
  projects: any[];
  opportunities: any[];
  opportunityReports: any[];
}> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { programs: [], projects: [], opportunities: [], opportunityReports: [] };
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/grow`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (gwRes && gwRes.ok) {
      const json = await gwRes.json();
      return {
        programs: Array.isArray(json?.programs) ? json.programs : [],
        projects: Array.isArray(json?.projects) ? json.projects : [],
        opportunities: Array.isArray(json?.opportunities) ? json.opportunities : [],
        opportunityReports: Array.isArray(json?.opportunityReports) ? json.opportunityReports : []
      };
    }
  } catch {
    // fallback directly to Supabase REST
  }
  try {
    const [progRes, projRes, oppRes, reportsRes] = await Promise.all([
      fetch(`${SUPABASE_URL}/rest/v1/growth_programs?select=id,owner_id,title,description,category,duration_days,enrollment_mode,is_published,members_count,created_at&order=created_at.desc&limit=80`, { headers: auth.headers }),
      fetch(`${SUPABASE_URL}/rest/v1/projects?select=id,owner_id,title,summary,category,stage,likes_count,created_at&order=created_at.desc&limit=80`, { headers: auth.headers }),
      fetch(`${SUPABASE_URL}/rest/v1/opportunities?select=id,posted_by,title,organization_name,category,work_mode,is_verified_org,status,created_at&order=created_at.desc&limit=80`, { headers: auth.headers }),
      fetch(`${SUPABASE_URL}/rest/v1/opportunity_reports?select=id,opportunity_id,reporter_id,reason,status,created_at&order=created_at.desc&limit=60`, { headers: auth.headers }).catch(() => null)
    ]);
    return {
      programs: progRes.ok ? await progRes.json() : [],
      projects: projRes.ok ? await projRes.json() : [],
      opportunities: oppRes.ok ? await oppRes.json() : [],
      opportunityReports: reportsRes && reportsRes.ok ? await reportsRes.json() : []
    };
  } catch {
    return { programs: [], projects: [], opportunities: [], opportunityReports: [] };
  }
}

export async function fetchAdminGrowEntities() {
  const { programs, projects, opportunities } = await fetchAdminGrowModeration();
  return { programs, projects, opportunities };
}

export async function moderateGrowEntityAdmin(params: {
  entityType: 'PROGRAM' | 'PROJECT' | 'OPPORTUNITY' | 'OPPORTUNITY_REPORT';
  entityId: string;
  action: string;
}): Promise<{ ok: boolean; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };

  const act = String(params.action || '').toUpperCase().trim();
  const normalizedAction =
    params.entityType === 'PROGRAM'
      ? act === 'ARCHIVE' || act === 'UNPUBLISH'
        ? 'UNPUBLISH'
        : act === 'PUBLISH'
          ? 'PUBLISH'
          : 'DELETE'
      : params.entityType === 'OPPORTUNITY'
        ? act === 'VERIFY_ORG' || act === 'VERIFY'
          ? 'VERIFY'
          : act === 'OPEN' || act === 'CLOSE'
            ? act
            : 'DELETE'
        : act;

  try {
    const gwRes = await fetch(`${getApiBase()}/admin/grow/moderate`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${auth.token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({
        entityType: params.entityType,
        entityId: params.entityId,
        action: normalizedAction
      })
    }).catch(() => null);
    if (gwRes && gwRes.ok) return { ok: true };
    if (gwRes && (gwRes.status === 400 || gwRes.status === 401 || gwRes.status === 403)) {
      const err = await gwRes.json().catch(() => ({}));
      return { ok: false, error: err?.error || 'GROW moderation permission denied.' };
    }
  } catch {
    // fallback directly to Supabase REST
  }

  try {
    if (params.entityType === 'OPPORTUNITY_REPORT') {
      const res = await fetch(`${SUPABASE_URL}/rest/v1/opportunity_reports?id=eq.${encodeURIComponent(params.entityId)}`, {
        method: normalizedAction === 'DELETE' ? 'DELETE' : 'PATCH',
        headers: { ...auth.headers, Prefer: 'return=minimal' },
        ...(normalizedAction === 'DELETE'
          ? {}
          : { body: JSON.stringify({ status: normalizedAction === 'DISMISS' ? 'DISMISSED' : 'RESOLVED' }) })
      });
      return res.ok ? { ok: true } : { ok: false, error: `Moderation failed (${res.status}).` };
    }
    const table =
      params.entityType === 'PROGRAM'
        ? 'growth_programs'
        : params.entityType === 'PROJECT'
          ? 'projects'
          : 'opportunities';
    const isDelete = normalizedAction === 'DELETE';
    const patch =
      params.entityType === 'PROGRAM'
        ? { is_published: normalizedAction === 'PUBLISH' }
        : params.entityType === 'OPPORTUNITY'
          ? normalizedAction === 'VERIFY'
            ? { is_verified_org: true }
            : { status: normalizedAction === 'OPEN' ? 'OPEN' : 'CLOSED' }
          : {};
    const res = await fetch(`${SUPABASE_URL}/rest/v1/${table}?id=eq.${encodeURIComponent(params.entityId)}`, {
      method: isDelete ? 'DELETE' : 'PATCH',
      headers: { ...auth.headers, Prefer: 'return=minimal' },
      ...(isDelete ? {} : { body: JSON.stringify(patch) })
    });
    if (!res.ok) return { ok: false, error: `Moderation failed (${res.status}).` };
    await recordAdminAuditLogToSupabase({ action: `GROW_${params.entityType}_${normalizedAction}`, targetType: table, targetId: params.entityId });
    return { ok: true };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error.' };
  }
}

export const moderateAdminGrowEntity = moderateGrowEntityAdmin;

export async function fetchAdminAudioTracks(): Promise<AudioTrack[]> {
  const auth = getAdminAuthHeaders();
  if (!auth) return [];
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/audio-tracks`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (gwRes && gwRes.ok) {
      const json = await gwRes.json();
      if (Array.isArray(json?.tracks)) {
        return json.tracks.map((r: any) => ({
          id: r.id,
          title: r.title,
          artist: r.artist,
          album: r.album || '',
          genre: r.genre || 'Ambient',
          durationSec: Number(r.duration_sec || 30),
          audioUrl: r.stream_url,
          streamUrl: r.stream_url,
          coverUrl: r.cover_url || undefined,
          isActive: Boolean(r.is_active)
        }));
      }
    }
  } catch {
    // fallback
  }
  try {
    const res = await fetch(
      `${SUPABASE_URL}/rest/v1/audio_tracks?select=id,title,artist,album,genre,duration_sec,stream_url,cover_url,is_active&order=created_at.desc&limit=100`,
      { headers: auth.headers }
    );
    if (!res.ok) return [];
    const rows = await res.json();
    return Array.isArray(rows)
      ? rows.map((r: any) => ({
          id: r.id,
          title: r.title,
          artist: r.artist,
          album: r.album || '',
          genre: r.genre || 'Ambient',
          durationSec: Number(r.duration_sec || 30),
          audioUrl: r.stream_url,
          streamUrl: r.stream_url,
          coverUrl: r.cover_url || undefined,
          isActive: Boolean(r.is_active)
        }))
      : [];
  } catch {
    return [];
  }
}

export async function createAdminAudioTrack(track: {
  title: string;
  artist: string;
  album?: string;
  genre: string;
  durationSec: number;
  streamUrl: string;
  coverUrl?: string;
}): Promise<{ ok: boolean; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/audio-tracks`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${auth.token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(track)
    }).catch(() => null);
    if (gwRes && gwRes.ok) return { ok: true };
    if (gwRes && (gwRes.status === 400 || gwRes.status === 401 || gwRes.status === 403)) {
      const err = await gwRes.json().catch(() => ({}));
      return { ok: false, error: err?.error || 'Audio track creation failed.' };
    }
  } catch {
    // fallback
  }
  try {
    const res = await fetch(`${SUPABASE_URL}/rest/v1/audio_tracks`, {
      method: 'POST',
      headers: { ...auth.headers, Prefer: 'return=minimal' },
      body: JSON.stringify({
        title: track.title.trim(),
        artist: track.artist.trim(),
        album: (track.album || '').trim(),
        genre: track.genre.trim() || 'Ambient',
        duration_sec: Math.max(5, Math.min(600, track.durationSec || 30)),
        stream_url: track.streamUrl.trim(),
        cover_url: track.coverUrl?.trim() || null,
        is_active: true,
        created_by: UUID_REGEX.test(auth.adminId) ? auth.adminId : null
      })
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      return { ok: false, error: err?.message || 'Failed to add audio track.' };
    }
    await recordAdminAuditLogToSupabase({ action: 'AUDIO_TRACK_CREATED', targetType: 'audio_tracks', targetId: track.title });
    return { ok: true };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error.' };
  }
}

export const upsertAdminAudioTrack = createAdminAudioTrack;

export async function deleteAdminAudioTrack(trackId: string): Promise<boolean> {
  const auth = getAdminAuthHeaders();
  if (!auth || !UUID_REGEX.test(trackId)) return false;
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/audio-tracks?id=${encodeURIComponent(trackId)}`, {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (gwRes && gwRes.ok) return true;
  } catch {
    // fallback
  }
  try {
    const res = await fetch(`${SUPABASE_URL}/rest/v1/audio_tracks?id=eq.${encodeURIComponent(trackId)}`, {
      method: 'DELETE',
      headers: auth.headers
    });
    if (res.ok) {
      await recordAdminAuditLogToSupabase({ action: 'AUDIO_TRACK_DELETED', targetType: 'audio_tracks', targetId: trackId });
    }
    return res.ok;
  } catch {
    return false;
  }
}

export async function saveAdminPlatformConfig(config: PlatformConfigState): Promise<{ ok: boolean; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };

  const featureFlags = {
    stories2: config.storiesEnabled,
    growthCircles: config.circlesEnabled,
    growEcosystem: config.growEnabled,
    opportunitiesEnabled: config.opportunitiesEnabled,
    directMessagesEnabled: config.directMessagesEnabled,
    unload: config.voiceRoomsEnabled,
    unloadRooms: config.voiceRoomsEnabled,
    crossed_paths: config.crossedPathsEnabled,
    crossedPaths: config.crossedPathsEnabled,
    time_capsule: config.timeCapsulesEnabled,
    timeCapsules: config.timeCapsulesEnabled,
    unfiltered: config.unfilteredEnabled,
    what_next: config.whatNextEnabled,
    double_take: config.doubleTakeEnabled,
    live_stream: config.liveStreamEnabled,
    voice_calls: config.voiceCallsEnabled,
    spiritualMode: config.spiritualModeEnabled
  };

  const payload = {
    featureFlags,
    maintenanceMode: config.maintenanceMode,
    maintenanceMessage: config.maintenanceMessage || config.maintenanceBanner,
    announcementBanner: config.announcementBanner,
    announcementActive: config.announcementActive,
    announcementLink: config.announcementLink,
    communityGuidelinesUrl: config.communityGuidelinesUrl,
    minAndroidVersionCode: Math.max(1, Number(config.minAndroidVersionCode) || 1),
    latestAndroidVersionCode: Math.max(1, Number(config.latestAndroidVersionCode) || 1),
    forceUpdateUrl: config.forceUpdateUrl,
    registrationMode: config.registrationMode,
    safetyLimits: config.safetyLimits
  };

  try {
    const gwRes = await fetch(`${getApiBase()}/admin/platform-config`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${auth.token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    }).catch(() => null);
    if (gwRes && gwRes.ok) return { ok: true };
    if (gwRes && (gwRes.status === 400 || gwRes.status === 401 || gwRes.status === 403)) {
      const err = await gwRes.json().catch(() => ({}));
      return { ok: false, error: err?.error || 'Owner Admin permission required to update platform configuration.' };
    }
  } catch {
    // fallback directly to Supabase real columns
  }

  try {
    const res = await fetch(`${SUPABASE_URL}/rest/v1/platform_config?on_conflict=id`, {
      method: 'POST',
      headers: { ...auth.headers, Prefer: 'resolution=merge-duplicates,return=minimal' },
      body: JSON.stringify({
        id: 1,
        feature_flags: featureFlags,
        maintenance_mode: config.maintenanceMode,
        maintenance_message: payload.maintenanceMessage,
        announcement_banner: config.announcementBanner,
        announcement_active: config.announcementActive,
        announcement_link: config.announcementLink,
        community_guidelines_url: config.communityGuidelinesUrl,
        min_android_version_code: payload.minAndroidVersionCode,
        latest_android_version_code: payload.latestAndroidVersionCode,
        force_update_url: config.forceUpdateUrl,
        registration_mode: config.registrationMode,
        safety_limits: config.safetyLimits,
        updated_by: UUID_REGEX.test(auth.adminId) ? auth.adminId : null,
        updated_at: new Date().toISOString()
      })
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      return { ok: false, error: err?.message || `Could not save config (${res.status}).` };
    }
    await recordAdminAuditLogToSupabase({
      action: 'PLATFORM_CONFIG_UPDATED',
      targetType: 'platform_config',
      targetId: '1',
      details: payload
    });
    return { ok: true };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error.' };
  }
}

// -------------------------------------------------------------
// Business / Shop Applications Queue
// -------------------------------------------------------------
function mapBusinessRow(r: any): BusinessApplicationItem {
  const owner = r?.owner || {};
  return {
    id: r.id,
    ownerId: r.owner_id,
    businessName: r.business_name || 'VYBE Business',
    category: r.category || 'Local Business',
    gstinOrRegNumber: r.gstin_or_registration_number || undefined,
    description: r.description || undefined,
    city: r.city || undefined,
    fullAddress: r.full_address || undefined,
    contactPhone: r.contact_phone || undefined,
    contactEmail: r.contact_email || undefined,
    verificationStatus: String(r.verification_status || 'PENDING').toUpperCase() as any,
    verificationNotes: r.verification_notes || undefined,
    approvedAt: r.approved_at || undefined,
    createdAt: r.created_at || new Date().toISOString(),
    ownerUsername: owner.username,
    ownerDisplayName: owner.display_name,
    ownerAvatarUrl: owner.avatar_url ? resolveMediaUrl(owner.avatar_url) : undefined
  };
}

export async function fetchAdminBusinessApplications(): Promise<BusinessApplicationItem[]> {
  const auth = getAdminAuthHeaders();
  if (!auth) return [];
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/business-applications`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (gwRes && gwRes.ok) {
      const json = await gwRes.json();
      return Array.isArray(json?.businesses) ? json.businesses.map(mapBusinessRow) : [];
    }
  } catch {
    // fallback
  }
  try {
    const select =
      'id,owner_id,business_name,category,gstin_or_registration_number,description,city,full_address,contact_phone,contact_email,verification_status,verification_notes,approved_at,created_at,owner:owner_id(id,username,display_name,avatar_url)';
    const res = await fetch(
      `${SUPABASE_URL}/rest/v1/business_profiles?select=${encodeURIComponent(select)}&order=created_at.desc&limit=100`,
      { headers: auth.headers }
    );
    if (!res.ok) return [];
    const rows = await res.json();
    return Array.isArray(rows) ? rows.map(mapBusinessRow) : [];
  } catch {
    return [];
  }
}

export async function reviewBusinessApplicationAdmin(params: {
  businessId: string;
  status: 'APPROVED' | 'REJECTED' | 'MORE_INFO_REQUIRED' | 'UNDER_REVIEW';
  notes?: string;
}): Promise<{ ok: boolean; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };
  if (!UUID_REGEX.test(params.businessId)) return { ok: false, error: 'Invalid business UUID.' };

  try {
    const gwRes = await fetch(`${getApiBase()}/admin/business-applications/review`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${auth.token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(params)
    }).catch(() => null);
    if (gwRes && gwRes.ok) return { ok: true };
    if (gwRes && (gwRes.status === 400 || gwRes.status === 401 || gwRes.status === 403)) {
      const err = await gwRes.json().catch(() => ({}));
      return { ok: false, error: err?.error || 'Business verification permission denied.' };
    }
  } catch {
    // fallback directly to RPC
  }

  try {
    const res = await fetch(`${SUPABASE_URL}/rest/v1/rpc/admin_review_business_application`, {
      method: 'POST',
      headers: auth.headers,
      body: JSON.stringify({
        p_business_id: params.businessId,
        p_status: params.status,
        p_notes: params.notes || null
      })
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      return { ok: false, error: err?.message || err?.error || 'Business review failed.' };
    }
    return { ok: true };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error reviewing business application.' };
  }
}

// -------------------------------------------------------------
// Support & Grievance Desk
// -------------------------------------------------------------
function mapSupportTicketAdminRow(r: any): SupportTicketItem {
  const msgs = Array.isArray(r?.messages)
    ? [...r.messages]
        .sort((a: any, b: any) => new Date(a.created_at).getTime() - new Date(b.created_at).getTime())
        .map((m: any) => ({
          id: m.id,
          ticketId: m.ticket_id || r.id,
          senderId: m.sender_id,
          isStaffReply: Boolean(m.is_staff_reply),
          message: m.message || '',
          createdAt: m.created_at || new Date().toISOString()
        }))
    : [];
  const u = r?.user || {};
  return {
    id: r.id,
    userId: r.user_id,
    category: (r.category || 'GENERAL') as any,
    priority: (r.priority || 'NORMAL') as SupportTicketPriority,
    subject: r.subject || '',
    description: r.description || '',
    status: (r.status || 'OPEN') as SupportTicketStatus,
    assignedTo: r.assigned_to || null,
    resolutionNotes: r.resolution_notes || null,
    createdAt: r.created_at || new Date().toISOString(),
    updatedAt: r.updated_at || r.created_at || new Date().toISOString(),
    resolvedAt: r.resolved_at || null,
    username: u.username,
    displayName: u.display_name,
    avatarUrl: u.avatar_url ? resolveMediaUrl(u.avatar_url) : undefined,
    messages: msgs
  };
}

export async function fetchAdminSupportTickets(): Promise<SupportTicketItem[]> {
  const auth = getAdminAuthHeaders();
  if (!auth) return [];
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/support-tickets`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (gwRes && gwRes.ok) {
      const json = await gwRes.json();
      return Array.isArray(json?.tickets) ? json.tickets.map(mapSupportTicketAdminRow) : [];
    }
  } catch {
    // fallback
  }
  try {
    const select =
      'id,user_id,category,priority,subject,description,status,assigned_to,resolution_notes,created_at,updated_at,resolved_at,user:user_id(id,username,display_name,avatar_url),messages:support_ticket_messages(id,ticket_id,sender_id,is_staff_reply,message,created_at)';
    const res = await fetch(
      `${SUPABASE_URL}/rest/v1/support_tickets?select=${encodeURIComponent(select)}&order=created_at.desc&limit=100`,
      { headers: auth.headers }
    );
    if (!res.ok) return [];
    const rows = await res.json();
    return Array.isArray(rows) ? rows.map(mapSupportTicketAdminRow) : [];
  } catch {
    return [];
  }
}

export async function updateSupportTicketAdmin(params: {
  ticketId: string;
  status?: SupportTicketStatus;
  priority?: SupportTicketPriority;
  assignedTo?: string | null;
  resolutionNotes?: string;
}): Promise<{ ok: boolean; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };
  if (!UUID_REGEX.test(params.ticketId)) return { ok: false, error: 'Invalid ticket UUID.' };

  try {
    const gwRes = await fetch(`${getApiBase()}/admin/support-tickets/update`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${auth.token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(params)
    }).catch(() => null);
    if (gwRes && gwRes.ok) return { ok: true };
    if (gwRes && (gwRes.status === 400 || gwRes.status === 401 || gwRes.status === 403)) {
      const err = await gwRes.json().catch(() => ({}));
      return { ok: false, error: err?.error || 'Support permission denied.' };
    }
  } catch {
    // fallback
  }

  try {
    const patch: Record<string, any> = { updated_at: new Date().toISOString() };
    if (params.status) {
      patch.status = params.status;
      if (params.status === 'RESOLVED' || params.status === 'CLOSED') {
        patch.resolved_at = new Date().toISOString();
      }
    }
    if (params.priority) patch.priority = params.priority;
    if (params.assignedTo !== undefined) patch.assigned_to = params.assignedTo;
    if (params.resolutionNotes !== undefined) patch.resolution_notes = params.resolutionNotes;
    const res = await fetch(`${SUPABASE_URL}/rest/v1/support_tickets?id=eq.${encodeURIComponent(params.ticketId)}`, {
      method: 'PATCH',
      headers: { ...auth.headers, Prefer: 'return=minimal' },
      body: JSON.stringify(patch)
    });
    if (!res.ok) return { ok: false, error: `Could not update ticket (${res.status}).` };
    await recordAdminAuditLogToSupabase({ action: `TICKET_${params.status || 'UPDATED'}`, targetType: 'support_tickets', targetId: params.ticketId });
    return { ok: true };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error updating ticket.' };
  }
}

export async function replySupportTicketAdmin(params: {
  ticketId: string;
  message: string;
  nextStatus?: SupportTicketStatus;
}): Promise<{ ok: boolean; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };
  if (!UUID_REGEX.test(params.ticketId) || !params.message.trim()) {
    return { ok: false, error: 'Ticket ID and reply message required.' };
  }

  try {
    const gwRes = await fetch(`${getApiBase()}/admin/support-tickets/reply`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${auth.token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(params)
    }).catch(() => null);
    if (gwRes && gwRes.ok) return { ok: true };
    if (gwRes && (gwRes.status === 400 || gwRes.status === 401 || gwRes.status === 403)) {
      const err = await gwRes.json().catch(() => ({}));
      return { ok: false, error: err?.error || 'Support reply permission denied.' };
    }
  } catch {
    // fallback
  }

  try {
    const res = await fetch(`${SUPABASE_URL}/rest/v1/support_ticket_messages`, {
      method: 'POST',
      headers: { ...auth.headers, Prefer: 'return=minimal' },
      body: JSON.stringify({
        ticket_id: params.ticketId,
        sender_id: auth.adminId,
        is_staff_reply: true,
        message: params.message.trim()
      })
    });
    if (!res.ok) return { ok: false, error: `Could not send reply (${res.status}).` };
    await updateSupportTicketAdmin({
      ticketId: params.ticketId,
      status: params.nextStatus || 'WAITING_USER',
      assignedTo: UUID_REGEX.test(auth.adminId) ? auth.adminId : undefined
    });
    return { ok: true };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error replying to ticket.' };
  }
}

// -------------------------------------------------------------
// Moderation Appeals Queue
// -------------------------------------------------------------
function mapAppealRow(r: any): ModerationAppealItem {
  const u = r?.user || {};
  return {
    id: r.id,
    userId: r.user_id,
    targetType: (r.target_type || 'ACCOUNT') as any,
    targetId: String(r.target_id || ''),
    reason: r.reason || '',
    evidenceUrl: r.evidence_url || null,
    status: (r.status || 'PENDING') as any,
    decisionNotes: r.decision_notes || null,
    reviewedBy: r.reviewed_by || null,
    reviewedAt: r.reviewed_at || null,
    createdAt: r.created_at || new Date().toISOString(),
    updatedAt: r.updated_at || r.created_at || new Date().toISOString(),
    username: u.username,
    displayName: u.display_name,
    avatarUrl: u.avatar_url ? resolveMediaUrl(u.avatar_url) : undefined,
    isBanned: Boolean(u.is_banned),
    isSuspended: Boolean(u.is_suspended)
  };
}

export async function fetchAdminModerationAppeals(): Promise<ModerationAppealItem[]> {
  const auth = getAdminAuthHeaders();
  if (!auth) return [];
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/appeals`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (gwRes && gwRes.ok) {
      const json = await gwRes.json();
      return Array.isArray(json?.appeals) ? json.appeals.map(mapAppealRow) : [];
    }
  } catch {
    // fallback
  }
  try {
    const select =
      'id,user_id,target_type,target_id,reason,evidence_url,status,decision_notes,reviewed_by,reviewed_at,created_at,updated_at,user:user_id(id,username,display_name,avatar_url,is_banned,is_suspended)';
    const res = await fetch(
      `${SUPABASE_URL}/rest/v1/moderation_appeals?select=${encodeURIComponent(select)}&order=created_at.desc&limit=100`,
      { headers: auth.headers }
    );
    if (!res.ok) return [];
    const rows = await res.json();
    return Array.isArray(rows) ? rows.map(mapAppealRow) : [];
  } catch {
    return [];
  }
}

export async function reviewModerationAppealAdmin(params: {
  appealId: string;
  decision: 'UNDER_REVIEW' | 'APPROVED' | 'REJECTED';
  notes?: string;
}): Promise<{ ok: boolean; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };
  if (!UUID_REGEX.test(params.appealId)) return { ok: false, error: 'Invalid appeal UUID.' };

  try {
    const gwRes = await fetch(`${getApiBase()}/admin/appeals/review`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${auth.token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(params)
    }).catch(() => null);
    if (gwRes && gwRes.ok) return { ok: true };
    if (gwRes && (gwRes.status === 400 || gwRes.status === 401 || gwRes.status === 403)) {
      const err = await gwRes.json().catch(() => ({}));
      return { ok: false, error: err?.error || 'Appeal review permission denied.' };
    }
  } catch {
    // fallback to RPC
  }

  try {
    const res = await fetch(`${SUPABASE_URL}/rest/v1/rpc/admin_review_appeal`, {
      method: 'POST',
      headers: auth.headers,
      body: JSON.stringify({
        p_appeal_id: params.appealId,
        p_decision: params.decision,
        p_notes: params.notes || null
      })
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      return { ok: false, error: err?.message || err?.error || 'Appeal review failed.' };
    }
    return { ok: true };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error reviewing appeal.' };
  }
}

// -------------------------------------------------------------
// Experiences Moderation (Unload Rooms, What Next Polls, Double Take, Stories)
// -------------------------------------------------------------
export async function fetchAdminExperiencesSnapshot(): Promise<AdminExperiencesSnapshot> {
  const empty: AdminExperiencesSnapshot = {
    featureFlags: {},
    unload: { activeRooms: [], totalActiveRooms: 0 },
    unfiltered: { snapshotsCount: 0 },
    whatNext: { polls: [], totalActivePolls: 0 },
    timeCapsule: { capsules: [], sealedCount: 0 },
    doubleTake: { prompts: [], activePromptsCount: 0, dailyPrompt: null },
    crossedPaths: { signalsCount: 0 },
    stories: { recentStories: [], totalActiveStories: 0 }
  };
  const auth = getAdminAuthHeaders();
  if (!auth) return empty;
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/experiences`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (gwRes && gwRes.ok) {
      const json = await gwRes.json();
      const exp = json?.experiences || {};
      return {
        featureFlags: json?.featureFlags || {},
        unload: exp.unload || empty.unload,
        unfiltered: exp.unfiltered || empty.unfiltered,
        whatNext: exp.whatNext || empty.whatNext,
        timeCapsule: exp.timeCapsule || empty.timeCapsule,
        doubleTake: exp.doubleTake || empty.doubleTake,
        crossedPaths: exp.crossedPaths || empty.crossedPaths,
        stories: exp.stories || empty.stories
      };
    }
  } catch {
    // fallback
  }
  try {
    const [roomsRes, pollsRes, capsRes, dtRes, stRes] = await Promise.all([
      fetch(`${SUPABASE_URL}/rest/v1/rooms?is_active=eq.true&order=created_at.desc&limit=40`, { headers: auth.headers }),
      fetch(`${SUPABASE_URL}/rest/v1/audience_pools?order=created_at.desc&limit=40`, { headers: auth.headers }),
      fetch(`${SUPABASE_URL}/rest/v1/time_capsules?order=created_at.desc&limit=40`, { headers: auth.headers }),
      fetch(`${SUPABASE_URL}/rest/v1/double_takes?order=created_at.desc&limit=40`, { headers: auth.headers }),
      fetch(`${SUPABASE_URL}/rest/v1/stories?order=created_at.desc&limit=40`, { headers: auth.headers })
    ]);
    const activeRooms = roomsRes.ok ? await roomsRes.json() : [];
    const polls = pollsRes.ok ? await pollsRes.json() : [];
    const capsules = capsRes.ok ? await capsRes.json() : [];
    const doubleTakes = dtRes.ok ? await dtRes.json() : [];
    const stories = stRes.ok ? await stRes.json() : [];
    return {
      ...empty,
      unload: { activeRooms, totalActiveRooms: activeRooms.length },
      whatNext: {
        polls,
        totalActivePolls: polls.filter((p: any) => String(p.status || 'ACTIVE').toUpperCase() === 'ACTIVE').length
      },
      timeCapsule: { capsules, sealedCount: capsules.length },
      doubleTake: {
        prompts: doubleTakes,
        activePromptsCount: doubleTakes.length,
        dailyPrompt: doubleTakes[0]?.prompt_question || null
      },
      stories: { recentStories: stories, totalActiveStories: stories.length }
    };
  } catch {
    return empty;
  }
}

export async function moderateAdminExperience(params: {
  entityType: 'ROOM' | 'POLL' | 'STORY' | 'DOUBLE_TAKE';
  entityId: string;
  action: 'CLOSE' | 'DELETE';
}): Promise<{ ok: boolean; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };
  if (!UUID_REGEX.test(params.entityId)) return { ok: false, error: 'Invalid experience entity ID.' };

  try {
    const gwRes = await fetch(`${getApiBase()}/admin/experiences/moderate`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${auth.token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(params)
    }).catch(() => null);
    if (gwRes && gwRes.ok) return { ok: true };
    if (gwRes && (gwRes.status === 400 || gwRes.status === 401 || gwRes.status === 403)) {
      const err = await gwRes.json().catch(() => ({}));
      return { ok: false, error: err?.error || 'Experience moderation permission denied.' };
    }
  } catch {
    // fallback
  }

  const table =
    params.entityType === 'ROOM'
      ? 'rooms'
      : params.entityType === 'POLL'
        ? 'audience_pools'
        : params.entityType === 'STORY'
          ? 'stories'
          : 'double_takes';
  try {
    const isDelete = params.action === 'DELETE' || params.entityType === 'STORY' || params.entityType === 'DOUBLE_TAKE';
    const patch = params.entityType === 'ROOM' ? { is_active: false } : { status: 'CLOSED' };
    const res = await fetch(`${SUPABASE_URL}/rest/v1/${table}?id=eq.${encodeURIComponent(params.entityId)}`, {
      method: isDelete ? 'DELETE' : 'PATCH',
      headers: { ...auth.headers, Prefer: 'return=minimal' },
      ...(isDelete ? {} : { body: JSON.stringify(patch) })
    });
    if (!res.ok) return { ok: false, error: `Experience action failed (${res.status}).` };
    await recordAdminAuditLogToSupabase({ action: `EXPERIENCE_${params.entityType}_${params.action}`, targetType: table, targetId: params.entityId });
    return { ok: true };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Network error.' };
  }
}

// -------------------------------------------------------------
// Broadcast Campaigns & History + CSV Exports
// -------------------------------------------------------------
function mapCampaignRow(r: any): NotificationCampaignItem {
  return {
    id: r.id,
    createdBy: r.created_by || null,
    creatorEmail: r.creator_email || 'admin',
    title: r.title || '',
    message: r.message || '',
    audienceType: (r.audience_type || 'ALL_USERS') as CampaignAudienceType,
    audienceFilter: r.audience_filter || {},
    destination: r.destination || 'NOTIFICATIONS',
    targetId: r.target_id || null,
    channel: r.channel || 'vybe_broadcast_high_v2',
    targetedCount: Number(r.targeted_count || 0),
    deliveredCount: Number(r.delivered_count || 0),
    failedCount: Number(r.failed_count || 0),
    status: r.status || 'SENT',
    createdAt: r.created_at || new Date().toISOString()
  };
}

export async function fetchAdminBroadcastHistory(): Promise<NotificationCampaignItem[]> {
  const auth = getAdminAuthHeaders();
  if (!auth) return [];
  try {
    const gwRes = await fetch(`${getApiBase()}/admin/broadcast-history`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    }).catch(() => null);
    if (gwRes && gwRes.ok) {
      const json = await gwRes.json();
      return Array.isArray(json?.campaigns) ? json.campaigns.map(mapCampaignRow) : [];
    }
  } catch {
    // fallback
  }
  try {
    const res = await fetch(
      `${SUPABASE_URL}/rest/v1/notification_campaigns?select=*&order=created_at.desc&limit=50`,
      { headers: auth.headers }
    );
    if (!res.ok) return [];
    const rows = await res.json();
    return Array.isArray(rows) ? rows.map(mapCampaignRow) : [];
  } catch {
    return [];
  }
}

export async function sendAdminBroadcastCampaign(params: {
  title: string;
  body: string;
  audienceType?: CampaignAudienceType;
  targetUserId?: string;
  destination?: string;
  targetId?: string;
}): Promise<{ ok: boolean; delivered?: number; totalDevices?: number; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };
  try {
    const res = await fetch(`${getApiBase()}/admin/broadcast-push`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${auth.token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(params)
    });
    const json = await res.json().catch(() => ({}));
    if (!res.ok) {
      return { ok: false, error: json?.error || `Broadcast failed (${res.status}).` };
    }
    return {
      ok: true,
      delivered: Number(json?.delivered ?? 0),
      totalDevices: Number(json?.totalDevices ?? 0)
    };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Gateway unreachable for push dispatch.' };
  }
}

export async function downloadAdminCsvExport(
  type: 'users' | 'reports' | 'support-tickets' | 'audit-logs'
): Promise<{ ok: boolean; error?: string }> {
  const auth = getAdminAuthHeaders();
  if (!auth) return { ok: false, error: 'Admin session required.' };
  try {
    const res = await fetch(`${getApiBase()}/admin/export/${encodeURIComponent(type)}`, {
      headers: { Authorization: `Bearer ${auth.token}` }
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      return { ok: false, error: err?.error || `Export failed (${res.status}).` };
    }
    const csvText = await res.text();
    if (typeof window !== 'undefined' && typeof document !== 'undefined') {
      const blob = new Blob([csvText], { type: 'text/csv;charset=utf-8;' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `vybe-${type}-${new Date().toISOString().slice(0, 10)}.csv`;
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
    }
    return { ok: true };
  } catch (err: any) {
    return { ok: false, error: err?.message || 'Could not export CSV.' };
  }
}

export const fetchAdminStaff = fetchAdminStaffDirectory;

export async function setUserPlatformRole(params: {
  targetUserId: string;
  role: string;
  isActive: boolean;
}): Promise<{ ok: boolean; error?: string }> {
  return assignAdminStaffRole({
    targetUserId: params.targetUserId,
    role: params.role as AdminStaffRole,
    isActive: params.isActive
  });
}

export function getDefaultPlatformConfig(): PlatformConfigState {
  return { ...DEFAULT_PLATFORM_CONFIG };
}
