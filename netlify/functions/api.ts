/**
 * VYBE Netlify Serverless Function: Command Center API Gateway
 * Route & RBAC parity with backend/src/server.ts & backend/serve_web.js using stateless Supabase storage.
 */

interface NetlifyEvent {
  httpMethod: string;
  path: string;
  headers: Record<string, string>;
  body: string | null;
  queryStringParameters?: Record<string, string>;
}

interface NetlifyResponse {
  statusCode: number;
  headers?: Record<string, string>;
  body: string;
}

const SUPABASE_URL = (process.env.VITE_SUPABASE_URL || process.env.SUPABASE_URL || 'https://cppwadedazpbevkfrchg.supabase.co').replace(/\/$/, '');
const SUPABASE_ANON_KEY = process.env.VITE_SUPABASE_ANON_KEY || process.env.SUPABASE_ANON_KEY || 'sb_publishable_MI-UdOqfccHVZIHjQq9vrw_IjEzeR7H';
const SUPABASE_SERVICE_ROLE_KEY = process.env.SUPABASE_SERVICE_ROLE_KEY || '';

const CORS_HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'Content-Type, Authorization, apikey, x-admin-email, X-Vybe-Owner-Console',
  'Access-Control-Allow-Methods': 'GET, POST, PATCH, DELETE, OPTIONS',
  'Content-Type': 'application/json',
  'X-Content-Type-Options': 'nosniff',
  'X-Frame-Options': 'DENY',
  'Referrer-Policy': 'no-referrer'
};

const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const ADMIN_ROLES = new Set(['ADMIN', 'SUPER_ADMIN', 'OWNER_ADMIN', 'MODERATOR', 'SUPPORT_ADMIN', 'ANALYST']);
const SUPER_ADMIN_ROLES = new Set(['SUPER_ADMIN', 'OWNER_ADMIN']);

const DEFAULT_FEATURE_FLAGS: Record<string, boolean> = {
  unload: true,
  unfiltered: true,
  what_next: true,
  time_capsule: true,
  double_take: true,
  crossed_paths: true,
  live_stream: true,
  voice_calls: true,
  growEcosystem: true,
  growthCircles: true,
  stories2: true,
  unloadRooms: true,
  crossedPaths: true,
  timeCapsules: true,
  spiritualMode: true
};

const DEFAULT_SAFETY_LIMITS = {
  maxPostLength: 2000,
  maxMediaPerPost: 10,
  maxReportsBeforeAutoHide: 5,
  newAccountCooldownMinutes: 0
};

const DEFAULT_PLATFORM_CONFIG = {
  maintenanceMode: false,
  maintenanceMessage: "VYBE is undergoing scheduled performance upgrades. We'll be back shortly!",
  announcementBanner: 'Welcome to VYBE 2.0 — Meaningful connections, Circles & GROW.',
  announcementActive: false,
  announcementLink: '',
  communityGuidelinesUrl: 'https://vybeonline.netlify.app/community-guidelines',
  minAndroidVersionCode: 1,
  latestAndroidVersionCode: 1,
  forceUpdateUrl: '',
  registrationMode: 'OPEN',
  safetyLimits: { ...DEFAULT_SAFETY_LIMITS }
};

function hasPermission(role: string | undefined, perm: string): boolean {
  const r = String(role || '').toUpperCase().trim();
  const p = String(perm || '').toUpperCase().trim();
  if (!r || !ADMIN_ROLES.has(r)) return false;
  if (SUPER_ADMIN_ROLES.has(r)) return true;

  if (['MANAGE_STAFF', 'BAN_USERS', 'UNBAN_USERS', 'MANAGE_PLATFORM_CONFIG', 'GRANT_WORKER_BADGE', 'PUBLISH_GROW_PROGRAMS'].includes(p)) {
    return false;
  }
  if (p === 'SEND_BROADCAST_PUSH') {
    return r === 'ADMIN';
  }
  if (['VIEW_DASHBOARD', 'VIEW_ANALYTICS', 'VIEW_AUDIT_LOGS', 'EXPORT_DATA', 'VIEW_REPORTS'].includes(p)) {
    return ['ADMIN', 'MODERATOR', 'SUPPORT_ADMIN', 'ANALYST'].includes(r);
  }
  if (['MODERATE_CONTENT', 'RESOLVE_REPORTS', 'MODERATE_CIRCLES', 'MODERATE_GROW', 'MODERATE_EXPERIENCES', 'MANAGE_AUDIO'].includes(p)) {
    return ['ADMIN', 'MODERATOR'].includes(r);
  }
  if (['SUSPEND_USERS', 'REVIEW_APPEALS', 'MANAGE_VERIFICATIONS', 'MANAGE_BUSINESSES', 'GRANT_BADGES'].includes(p)) {
    return ['ADMIN', 'MODERATOR', 'SUPPORT_ADMIN'].includes(r);
  }
  if (p === 'MANAGE_SUPPORT_TICKETS') {
    return ['ADMIN', 'SUPPORT_ADMIN'].includes(r);
  }
  return false;
}

function getCapabilitiesForRole(role: string | undefined) {
  return {
    viewDashboard: hasPermission(role, 'VIEW_DASHBOARD'),
    viewAnalytics: hasPermission(role, 'VIEW_ANALYTICS'),
    viewAuditLogs: hasPermission(role, 'VIEW_AUDIT_LOGS'),
    exportData: hasPermission(role, 'EXPORT_DATA'),
    moderateContent: hasPermission(role, 'MODERATE_CONTENT'),
    resolveReports: hasPermission(role, 'RESOLVE_REPORTS'),
    moderateCircles: hasPermission(role, 'MODERATE_CIRCLES'),
    moderateGrow: hasPermission(role, 'MODERATE_GROW'),
    moderateExperiences: hasPermission(role, 'MODERATE_EXPERIENCES'),
    manageAudio: hasPermission(role, 'MANAGE_AUDIO'),
    suspendUsers: hasPermission(role, 'SUSPEND_USERS'),
    banUsers: hasPermission(role, 'BAN_USERS'),
    grantBadges: hasPermission(role, 'GRANT_BADGES'),
    grantWorkerBadge: hasPermission(role, 'GRANT_WORKER_BADGE'),
    manageVerifications: hasPermission(role, 'MANAGE_VERIFICATIONS'),
    manageBusinesses: hasPermission(role, 'MANAGE_BUSINESSES'),
    manageSupportTickets: hasPermission(role, 'MANAGE_SUPPORT_TICKETS'),
    reviewAppeals: hasPermission(role, 'REVIEW_APPEALS'),
    manageStaff: hasPermission(role, 'MANAGE_STAFF'),
    managePlatformConfig: hasPermission(role, 'MANAGE_PLATFORM_CONFIG'),
    sendBroadcastPush: hasPermission(role, 'SEND_BROADCAST_PUSH'),
    publishGrowPrograms: hasPermission(role, 'PUBLISH_GROW_PROGRAMS')
  };
}

function getServiceOrAnonHeaders(bearerJwt?: string): Record<string, string> {
  if (SUPABASE_SERVICE_ROLE_KEY) {
    return {
      apikey: SUPABASE_SERVICE_ROLE_KEY,
      Authorization: `Bearer ${SUPABASE_SERVICE_ROLE_KEY}`,
      'Content-Type': 'application/json',
      Prefer: 'return=representation'
    };
  }
  if (bearerJwt && bearerJwt.startsWith('eyJ')) {
    return {
      apikey: SUPABASE_ANON_KEY,
      Authorization: `Bearer ${bearerJwt}`,
      'Content-Type': 'application/json',
      Prefer: 'return=representation'
    };
  }
  return {
    apikey: SUPABASE_ANON_KEY,
    ...(SUPABASE_ANON_KEY.startsWith('eyJ') ? { Authorization: `Bearer ${SUPABASE_ANON_KEY}` } : {}),
    'Content-Type': 'application/json'
  };
}

async function verifyCallerAdmin(authHeader: string | undefined): Promise<{
  authorized: boolean;
  userId?: string;
  email?: string;
  token?: string;
  role?: string;
  isSuperAdmin?: boolean;
  isOwner?: boolean;
  permissions?: Record<string, boolean>;
  statusCode?: number;
  error?: string;
}> {
  if (!authHeader || !authHeader.startsWith('Bearer ')) {
    return { authorized: false, statusCode: 401, error: 'Missing Bearer authentication token.' };
  }

  const token = authHeader.replace(/^Bearer\s+/i, '').trim();
  if (!token || !token.startsWith('eyJ')) {
    return { authorized: false, statusCode: 401, error: 'Invalid Bearer JWT token format.' };
  }

  try {
    const userRes = await fetch(`${SUPABASE_URL}/auth/v1/user`, {
      headers: {
        apikey: SUPABASE_ANON_KEY,
        Authorization: `Bearer ${token}`
      }
    });

    if (!userRes.ok) {
      return { authorized: false, statusCode: 401, error: 'Supabase authentication failed or token expired.' };
    }

    const userData = await userRes.json();
    const userId = userData?.id;
    if (!userId) {
      return { authorized: false, statusCode: 401, error: 'User identity could not be verified.' };
    }

    const roleHeaders = getServiceOrAnonHeaders(token);
    const adminUserRes = await fetch(
      `${SUPABASE_URL}/rest/v1/admin_users?user_id=eq.${encodeURIComponent(userId)}&select=user_id,role,is_active&limit=1`,
      { headers: roleHeaders }
    );

    if (!adminUserRes.ok) {
      return { authorized: false, statusCode: 503, error: 'Unable to verify administrator role against Supabase.' };
    }

    const aRows = await adminUserRes.json();
    const adminRec = Array.isArray(aRows) ? aRows[0] : aRows;
    const adminRole = String(adminRec?.role || '').toUpperCase().trim();
    const matchesUser = !adminRec?.user_id || String(adminRec.user_id).toLowerCase() === String(userId).toLowerCase();

    if (!adminRec || adminRec.is_active !== true || !matchesUser || !ADMIN_ROLES.has(adminRole)) {
      return { authorized: false, statusCode: 403, error: 'Forbidden: Active administrator record required.' };
    }

    const isSuper = SUPER_ADMIN_ROLES.has(adminRole);
    return {
      authorized: true,
      userId,
      email: typeof userData?.email === 'string' ? userData.email.toLowerCase() : 'admin',
      token,
      role: adminRole,
      isSuperAdmin: isSuper,
      isOwner: isSuper,
      permissions: getCapabilitiesForRole(adminRole)
    };
  } catch (err: any) {
    return { authorized: false, statusCode: 503, error: err.message || 'Unable to verify administrator authorization.' };
  }
}

async function recordNetlifyAuditLog(params: {
  dbHeaders: Record<string, string>;
  adminId: string;
  adminEmail?: string;
  action: string;
  targetType: string;
  targetId: string;
  details?: Record<string, any>;
}): Promise<void> {
  try {
    const rpcRes = await fetch(`${SUPABASE_URL}/rest/v1/rpc/write_admin_audit_log`, {
      method: 'POST',
      headers: params.dbHeaders,
      body: JSON.stringify({
        p_action: params.action.slice(0, 100),
        p_target_type: params.targetType.slice(0, 50),
        p_target_id: params.targetId.slice(0, 100),
        p_details: params.details || {}
      })
    });
    if (rpcRes.ok) return;
  } catch {}

  if (!SUPABASE_SERVICE_ROLE_KEY) return;
  try {
    await fetch(`${SUPABASE_URL}/rest/v1/admin_audit_logs`, {
      method: 'POST',
      headers: { ...params.dbHeaders, Prefer: 'return=minimal' },
      body: JSON.stringify({
        admin_id: UUID_RE.test(params.adminId) ? params.adminId : null,
        admin_email: params.adminEmail || 'admin',
        action: params.action.slice(0, 100),
        target_type: params.targetType.slice(0, 50),
        target_id: params.targetId.slice(0, 100),
        details: params.details || {}
      })
    });
  } catch {}
}

async function loadPlatformConfigFromSupabase(dbHeaders: Record<string, string>) {
  try {
    const res = await fetch(`${SUPABASE_URL}/rest/v1/platform_config?id=eq.1&select=*&limit=1`, {
      headers: dbHeaders
    });
    if (res.ok) {
      const rows = await res.json();
      const row = Array.isArray(rows) ? rows[0] : rows;
      if (row) {
        return {
          featureFlags: { ...DEFAULT_FEATURE_FLAGS, ...(row.feature_flags || {}) },
          config: {
            maintenanceMode: Boolean(row.maintenance_mode),
            maintenanceMessage: row.maintenance_message || DEFAULT_PLATFORM_CONFIG.maintenanceMessage,
            announcementBanner: row.announcement_banner || DEFAULT_PLATFORM_CONFIG.announcementBanner,
            announcementActive: Boolean(row.announcement_active),
            announcementLink: row.announcement_link || '',
            communityGuidelinesUrl: row.community_guidelines_url || DEFAULT_PLATFORM_CONFIG.communityGuidelinesUrl,
            minAndroidVersionCode: Number(row.min_android_version_code || 1),
            latestAndroidVersionCode: Number(row.latest_android_version_code || 1),
            forceUpdateUrl: row.force_update_url || '',
            registrationMode: String(row.registration_mode || 'OPEN').toUpperCase(),
            safetyLimits: { ...DEFAULT_SAFETY_LIMITS, ...(row.safety_limits || {}) }
          }
        };
      }
    }
  } catch {}
  return {
    featureFlags: { ...DEFAULT_FEATURE_FLAGS },
    config: { ...DEFAULT_PLATFORM_CONFIG, safetyLimits: { ...DEFAULT_SAFETY_LIMITS } }
  };
}

function jsonResp(statusCode: number, payload: any, extraHeaders?: Record<string, string>): NetlifyResponse {
  return {
    statusCode,
    headers: { ...CORS_HEADERS, ...(extraHeaders || {}) },
    body: typeof payload === 'string' ? payload : JSON.stringify(payload)
  };
}

function safeJsonParse(raw: string | null): any {
  try {
    return raw ? JSON.parse(raw) : {};
  } catch {
    return {};
  }
}

export async function handler(event: NetlifyEvent): Promise<NetlifyResponse> {
  if (event.httpMethod === 'OPTIONS') {
    return { statusCode: 204, headers: CORS_HEADERS, body: '' };
  }

  const urlPath = event.path.replace(/^\/\.netlify\/functions\/api/, '').replace(/^\/api/, '');
  const authHeader = event.headers.authorization || event.headers.Authorization;

  if (urlPath === '/v1/health' || urlPath === '/health') {
    return jsonResp(200, {
      status: 'healthy',
      service: 'VYBE Command Center Serverless API Gateway',
      environment: 'Netlify Serverless',
      timestamp: new Date().toISOString()
    });
  }

  // Public platform configuration endpoint
  if (urlPath === '/v1/platform-config' && event.httpMethod === 'GET') {
    const state = await loadPlatformConfigFromSupabase(getServiceOrAnonHeaders());
    return jsonResp(200, { success: true, config: state.config, featureFlags: state.featureFlags });
  }

  // Public active music catalog endpoint (backed by public.audio_tracks)
  if (urlPath === '/v1/music/catalog' && event.httpMethod === 'GET') {
    try {
      const res = await fetch(
        `${SUPABASE_URL}/rest/v1/audio_tracks?is_active=eq.true&select=id,title,artist,album,genre,duration_sec,stream_url,cover_url,is_active,created_at&order=created_at.desc&limit=200`,
        { headers: getServiceOrAnonHeaders() }
      );
      if (res.status === 404) {
        return jsonResp(200, { success: true, tracks: [] });
      }
      if (!res.ok) {
        return jsonResp(res.status, { error: 'Failed loading audio tracks catalog.' });
      }
      const tracks = await res.json().catch(() => []);
      return jsonResp(200, { success: true, tracks: Array.isArray(tracks) ? tracks : [] });
    } catch (err: any) {
      return jsonResp(500, { error: err.message });
    }
  }

  // All /v1/admin/* operations require verified admin JWT
  if (urlPath.startsWith('/v1/admin/') || urlPath === '/v1/push/broadcast') {
    const authCheck = await verifyCallerAdmin(authHeader);
    if (!authCheck.authorized || !authCheck.userId || !authCheck.token) {
      return jsonResp(authCheck.statusCode || 401, { error: authCheck.error || 'Unauthorized' });
    }

    const dbHeaders = getServiceOrAnonHeaders(authCheck.token);
    const forbid = (perm: string) => jsonResp(403, { error: `Forbidden: Missing required Command Center permission (${perm}).` });

    // Identity & capabilities
    if (urlPath === '/v1/admin/me' && event.httpMethod === 'GET') {
      return jsonResp(200, {
        success: true,
        userId: authCheck.userId,
        email: authCheck.email,
        role: authCheck.role,
        isOwner: Boolean(authCheck.isOwner),
        isSuperAdmin: Boolean(authCheck.isSuperAdmin),
        permissions: authCheck.permissions
      });
    }

    // Overview stats via get_admin_dashboard_metrics RPC
    if (urlPath === '/v1/admin/overview-stats' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      try {
        const rpcRes = await fetch(`${SUPABASE_URL}/rest/v1/rpc/get_admin_dashboard_metrics`, {
          method: 'POST',
          headers: dbHeaders,
          body: '{}'
        });
        if (rpcRes.ok) {
          const stats = await rpcRes.json();
          if (stats && typeof stats === 'object') {
            return jsonResp(200, {
              success: true,
              adminRole: authCheck.role,
              isSuperAdmin: Boolean(authCheck.isSuperAdmin),
              isOwner: Boolean(authCheck.isOwner),
              permissions: authCheck.permissions,
              stats: {
                ...stats,
                push: { activeDevices: stats.push?.activeDevices || 0, recentPushes: 0 },
                systemHealth: {
                  supabase: { status: 'HEALTHY', url: SUPABASE_URL },
                  fcm: { status: process.env.FIREBASE_SERVICE_ACCOUNT ? 'CONFIGURED' : 'STANDBY', registeredDevices: stats.push?.activeDevices || 0 },
                  realtime: { status: 'LIVE', channel: 'vybe_broadcast_high_v2' }
                }
              }
            });
          }
        }
      } catch {}
      return jsonResp(200, {
        success: true,
        adminRole: authCheck.role,
        isSuperAdmin: Boolean(authCheck.isSuperAdmin),
        isOwner: Boolean(authCheck.isOwner),
        permissions: authCheck.permissions,
        stats: {
          users: { total: 0, dau: 0, wau: 0, mau: 0, newToday: 0, newWeek: 0, banned: 0, suspended: 0, verified: 0, vip: 0, official: 0 },
          content: { totalPosts: 0, unfiltered: 0, standardPosts: 0, stories: 0, totalLikes: 0, totalComments: 0, totalSaves: 0, totalShares: 0 },
          moderation: { totalReports: 0, pendingReports: 0, verificationPending: 0, circleReportsOpen: 0, opportunityReportsOpen: 0, openTickets: 0, pendingAppeals: 0, businessPending: 0 },
          ecosystem: { circles: 0, circlePosts: 0, growthPrograms: 0, projects: 0, opportunities: 0, applications: 0, audioTracks: 0 },
          push: { activeDevices: 0, recentPushes: 0 }
        }
      });
    }

    // Time-series analytics
    if (urlPath === '/v1/admin/analytics/timeseries' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_ANALYTICS')) return forbid('VIEW_ANALYTICS');
      const days = Math.max(3, Math.min(90, Number(event.queryStringParameters?.days) || 14));
      const rpcRes = await fetch(`${SUPABASE_URL}/rest/v1/rpc/get_admin_analytics_timeseries`, {
        method: 'POST',
        headers: dbHeaders,
        body: JSON.stringify({ p_days: days })
      });
      if (!rpcRes.ok) {
        return jsonResp(200, { success: true, days, series: [] });
      }
      const data = await rpcRes.json().catch(() => ({ days, series: [] }));
      return jsonResp(200, { success: true, days: data?.days || days, series: Array.isArray(data?.series) ? data.series : [] });
    }

    // Users list
    if (urlPath === '/v1/admin/users' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const resp = await fetch(
        `${SUPABASE_URL}/rest/v1/profiles?select=id,username,display_name,avatar_url,role,is_verified,is_vip,is_worker,is_verified_business,is_banned,is_suspended,suspended_until,followers_count,posts_count,last_seen_at,created_at&order=created_at.desc&limit=200`,
        { headers: dbHeaders }
      );
      if (!resp.ok) return jsonResp(resp.status, { error: 'Failed loading users' });
      const rawUsers = await resp.json();
      const users = (Array.isArray(rawUsers) ? rawUsers : []).map((u: any) => ({
        ...u,
        badge_type: u.is_worker ? 'OFFICIAL' : u.is_vip ? 'VIP' : u.is_verified ? 'VERIFIED' : u.is_verified_business ? 'SHOP' : null
      }));
      return jsonResp(200, { success: true, users, total: users.length });
    }

    // User moderation & activity timeline
    if (urlPath === '/v1/admin/user-history' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const userId = String(event.queryStringParameters?.userId || '').trim();
      if (!UUID_RE.test(userId)) return jsonResp(400, { error: 'Valid UUID userId query param required.' });
      const [modRes, appRes, tktRes, repRes] = await Promise.all([
        fetch(`${SUPABASE_URL}/rest/v1/user_moderation_actions?user_id=eq.${encodeURIComponent(userId)}&order=created_at.desc&limit=30`, { headers: dbHeaders }).catch(() => null),
        fetch(`${SUPABASE_URL}/rest/v1/moderation_appeals?user_id=eq.${encodeURIComponent(userId)}&order=created_at.desc&limit=20`, { headers: dbHeaders }).catch(() => null),
        fetch(`${SUPABASE_URL}/rest/v1/support_tickets?user_id=eq.${encodeURIComponent(userId)}&order=created_at.desc&limit=20`, { headers: dbHeaders }).catch(() => null),
        fetch(`${SUPABASE_URL}/rest/v1/reports?target_id=eq.${encodeURIComponent(userId)}&order=created_at.desc&limit=20`, { headers: dbHeaders }).catch(() => null)
      ]);
      return jsonResp(200, {
        success: true,
        userId,
        moderationActions: modRes?.ok ? await modRes.json().catch(() => []) : [],
        appeals: appRes?.ok ? await appRes.json().catch(() => []) : [],
        tickets: tktRes?.ok ? await tktRes.json().catch(() => []) : [],
        reportsAgainst: repRes?.ok ? await repRes.json().catch(() => []) : []
      });
    }

    // User status moderation (SUSPEND, BAN, UNBAN, WARN, RESTRICT, RESTORE)
    if (urlPath === '/v1/admin/user-status' && event.httpMethod === 'POST') {
      const body = safeJsonParse(event.body);
      const { userId, action, reason, durationHours = 24 } = body;
      const act = String(action || '').toUpperCase().trim();
      if (!userId || !UUID_RE.test(String(userId)) || !['SUSPEND', 'BAN', 'UNBAN', 'WARN', 'RESTRICT', 'RESTORE'].includes(act)) {
        return jsonResp(400, { error: 'Valid UUID userId and action required.' });
      }
      if (String(authCheck.userId).toLowerCase() === String(userId).toLowerCase()) {
        return jsonResp(403, { error: 'Security Policy: Administrators cannot moderate their own account.' });
      }
      const requiredPerm = (act === 'BAN' || act === 'UNBAN') ? 'BAN_USERS' : 'SUSPEND_USERS';
      if (!hasPermission(authCheck.role, requiredPerm)) return forbid(requiredPerm);

      const rpcRes = await fetch(`${SUPABASE_URL}/rest/v1/rpc/admin_set_user_status`, {
        method: 'POST',
        headers: dbHeaders,
        body: JSON.stringify({
          p_target_user_id: userId,
          p_action: act,
          p_reason: reason ? String(reason) : null,
          p_duration_hours: Math.max(1, Math.min(8760, Number(durationHours) || 24))
        })
      });
      if (!rpcRes.ok) {
        const errPayload = await rpcRes.json().catch(() => ({}));
        return jsonResp(rpcRes.status === 403 ? 403 : rpcRes.status, { error: errPayload?.message || 'Failed updating user status.' });
      }
      const resJson = await rpcRes.json().catch(() => ({ success: true }));
      return jsonResp(200, { success: true, userId, action: act, result: resJson });
    }

    // Staff directory
    if (urlPath === '/v1/admin/staff' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const resp = await fetch(
        `${SUPABASE_URL}/rest/v1/admin_users?is_active=eq.true&select=user_id,email,role,is_active,created_at,profiles:user_id(id,username,display_name,avatar_url)&order=created_at.desc&limit=200`,
        { headers: dbHeaders }
      );
      if (!resp.ok) return jsonResp(resp.status, { error: 'Failed loading admin staff' });
      const rows = await resp.json();
      const staff = (Array.isArray(rows) ? rows : []).map((r: any) => {
        const p = r.profiles || {};
        const role = String(r.role || 'MODERATOR').toUpperCase();
        return {
          id: r.user_id || p.id,
          username: p.username || r.email || 'admin',
          display_name: p.display_name || p.username || r.email || 'Administrator',
          email: r.email || '',
          role,
          is_owner: SUPER_ADMIN_ROLES.has(role),
          avatar_url: p.avatar_url || null,
          created_at: r.created_at
        };
      });
      return jsonResp(200, { success: true, staff, total: staff.length });
    }

    // Owner-only staff role assignment
    if (urlPath === '/v1/admin/set-role' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'MANAGE_STAFF')) return forbid('MANAGE_STAFF');
      const body = safeJsonParse(event.body);
      const userId = body.userId || body.targetUserId;
      const role = body.role;
      if (!userId || !UUID_RE.test(String(userId)) || !role) {
        return jsonResp(400, { error: 'Valid UUID userId and role are required.' });
      }
      if (String(authCheck.userId).toLowerCase() === String(userId).toLowerCase()) {
        return jsonResp(403, { error: 'Security Policy: Administrators cannot modify their own role.' });
      }

      const rpcRes = await fetch(`${SUPABASE_URL}/rest/v1/rpc/admin_set_staff_role`, {
        method: 'POST',
        headers: dbHeaders,
        body: JSON.stringify({ p_target_user_id: userId, p_role: String(role).toUpperCase().trim() })
      });
      if (!rpcRes.ok) {
        const errText = await rpcRes.text().catch(() => '');
        return jsonResp(rpcRes.status, { error: errText || 'Failed updating staff role.' });
      }
      const data = await rpcRes.json().catch(() => ({}));
      return jsonResp(200, { success: true, userId, role: data?.role || String(role).toUpperCase() });
    }

    // Content queue & moderation
    if (urlPath === '/v1/admin/content' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const resp = await fetch(
        `${SUPABASE_URL}/rest/v1/posts?select=id,author_id,caption,media_type,is_vybes_reel,is_unfiltered,is_archived,likes_count,comments_count,created_at,profiles:author_id(username,display_name,avatar_url),post_media(id,media_url,media_type,display_order)&order=created_at.desc&limit=80`,
        { headers: dbHeaders }
      );
      if (!resp.ok) return jsonResp(resp.status, { error: 'Failed loading posts.' });
      const rawPosts = await resp.json();
      const posts = (Array.isArray(rawPosts) ? rawPosts : []).map((p: any) => {
        const authorObj = p.profiles || {};
        const isHidden = Boolean(p.is_archived);
        const mediaRows = Array.isArray(p.post_media)
          ? [...p.post_media].sort((a, b) => Number(a?.display_order || 0) - Number(b?.display_order || 0))
          : [];
        return {
          id: p.id,
          author_id: p.author_id,
          author_name: authorObj.display_name || authorObj.username || 'VYBE Member',
          author_username: authorObj.username || 'unknown',
          author_avatar: authorObj.avatar_url || null,
          caption: p.caption || '',
          media_urls: mediaRows.map((m: any) => m?.media_url).filter(Boolean),
          media_type: p.media_type || (p.is_vybes_reel ? 'VIDEO' : 'PHOTO'),
          is_vybes_reel: Boolean(p.is_vybes_reel),
          is_unfiltered: Boolean(p.is_unfiltered),
          likes_count: Number(p.likes_count || 0),
          comments_count: Number(p.comments_count || 0),
          shares_count: 0,
          created_at: p.created_at,
          is_hidden: isHidden,
          moderation_status: isHidden ? 'HIDDEN' : 'APPROVED'
        };
      });
      return jsonResp(200, { success: true, posts, total: posts.length });
    }

    if (urlPath === '/v1/admin/content-action' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'MODERATE_CONTENT')) return forbid('MODERATE_CONTENT');
      const body = safeJsonParse(event.body);
      const targetPostId = body.postId || body.contentId;
      const action = String(body.action || '').toUpperCase();
      if (!targetPostId || !UUID_RE.test(String(targetPostId))) {
        return jsonResp(400, { error: 'Valid UUID postId required' });
      }

      const rpcRes = await fetch(`${SUPABASE_URL}/rest/v1/rpc/admin_moderate_content`, {
        method: 'POST',
        headers: dbHeaders,
        body: JSON.stringify({
          p_post_id: targetPostId,
          p_action: action,
          p_reason: body.reason ? String(body.reason) : null
        })
      });
      if (!rpcRes.ok) {
        const err = await rpcRes.json().catch(() => ({}));
        return jsonResp(rpcRes.status, { error: err?.message || 'Content moderation failed.' });
      }
      return jsonResp(200, { success: true, postId: targetPostId, action });
    }

    // Reports queue & resolution
    if (urlPath === '/v1/admin/reports' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_REPORTS')) return forbid('VIEW_REPORTS');
      const resp = await fetch(
        `${SUPABASE_URL}/rest/v1/reports?select=id,reporter_id,target_type,target_id,reason,status,admin_notes,created_at,reporter:reporter_id(id,username,display_name)&order=created_at.desc&limit=100`,
        { headers: dbHeaders }
      );
      if (!resp.ok) return jsonResp(resp.status, { error: 'Failed loading reports.' });
      const reports = await resp.json().catch(() => []);
      return jsonResp(200, { success: true, reports: Array.isArray(reports) ? reports : [] });
    }

    if (urlPath === '/v1/admin/report-action' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'RESOLVE_REPORTS')) return forbid('RESOLVE_REPORTS');
      const body = safeJsonParse(event.body);
      const { reportId, action, notes } = body;
      if (!reportId || !UUID_RE.test(String(reportId))) {
        return jsonResp(400, { error: 'Valid UUID reportId is required.' });
      }
      const rpcRes = await fetch(`${SUPABASE_URL}/rest/v1/rpc/admin_resolve_report`, {
        method: 'POST',
        headers: dbHeaders,
        body: JSON.stringify({
          p_report_id: reportId,
          p_status: String(action || 'RESOLVED'),
          p_notes: notes ? String(notes) : null
        })
      });
      if (!rpcRes.ok) {
        const err = await rpcRes.json().catch(() => ({}));
        return jsonResp(rpcRes.status, { error: err?.message || 'Failed resolving report.' });
      }
      const result = await rpcRes.json().catch(() => ({}));
      return jsonResp(200, { success: true, reportId, status: result?.status || String(action).toUpperCase() });
    }

    // Verification requests queue & review
    if (urlPath === '/v1/admin/verification-requests' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const resp = await fetch(
        `${SUPABASE_URL}/rest/v1/verification_requests?select=id,user_id,request_type,full_name,category,identity_document_url,supporting_links,status,rejection_reason,admin_notes,vip_expires_at,reviewed_by,reviewed_at,created_at,updated_at,profiles:user_id(id,username,display_name,avatar_url)&order=created_at.desc&limit=100`,
        { headers: dbHeaders }
      );
      if (!resp.ok) return jsonResp(resp.status, { error: 'Failed loading verification requests.' });
      const requests = await resp.json().catch(() => []);
      return jsonResp(200, { success: true, requests: Array.isArray(requests) ? requests : [] });
    }

    if (urlPath === '/v1/admin/verification-requests/review' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'MANAGE_VERIFICATIONS')) return forbid('MANAGE_VERIFICATIONS');
      const body = safeJsonParse(event.body);
      const requestId = body.requestId || body.id;
      const decision = String(body.decision || '').toUpperCase().trim();
      if (!requestId || !UUID_RE.test(String(requestId)) || !['APPROVED', 'REJECTED', 'MORE_INFO_REQUIRED'].includes(decision)) {
        return jsonResp(400, { error: 'Valid UUID requestId and decision required.' });
      }
      const rpcRes = await fetch(`${SUPABASE_URL}/rest/v1/rpc/admin_review_verification_request`, {
        method: 'POST',
        headers: dbHeaders,
        body: JSON.stringify({
          p_request_id: requestId,
          p_decision: decision,
          p_notes: body.notes ? String(body.notes) : null,
          p_admin_id: authCheck.userId,
          p_vip_expires_at: body.vipExpiresAt || null
        })
      });
      if (!rpcRes.ok) {
        const err = await rpcRes.json().catch(() => ({}));
        return jsonResp(rpcRes.status === 403 ? 403 : rpcRes.status, { error: err?.message || 'Verification review failed.' });
      }
      const result = await rpcRes.json().catch(() => ({}));
      return jsonResp(200, { success: true, requestId, decision, result });
    }

    // Commercial Shops / Business Verification queue & review
    if (urlPath === '/v1/admin/business-applications' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const resp = await fetch(
        `${SUPABASE_URL}/rest/v1/business_profiles?select=id,owner_id,business_name,category,gstin_or_registration_number,description,city,full_address,contact_phone,contact_email,verification_status,verification_notes,approved_at,created_at,owner:owner_id(id,username,display_name,avatar_url)&order=created_at.desc&limit=100`,
        { headers: dbHeaders }
      );
      if (!resp.ok) return jsonResp(resp.status, { error: 'Failed loading business applications.' });
      const businesses = await resp.json().catch(() => []);
      return jsonResp(200, { success: true, businesses: Array.isArray(businesses) ? businesses : [] });
    }

    if (urlPath === '/v1/admin/business-applications/review' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'MANAGE_BUSINESSES')) return forbid('MANAGE_BUSINESSES');
      const body = safeJsonParse(event.body);
      const businessId = body.businessId || body.id;
      const status = String(body.status || body.decision || '').toUpperCase().trim();
      if (!businessId || !UUID_RE.test(String(businessId)) || !['APPROVED', 'REJECTED', 'MORE_INFO_REQUIRED', 'UNDER_REVIEW'].includes(status)) {
        return jsonResp(400, { error: 'Valid UUID businessId and status required.' });
      }
      const rpcRes = await fetch(`${SUPABASE_URL}/rest/v1/rpc/admin_review_business_application`, {
        method: 'POST',
        headers: dbHeaders,
        body: JSON.stringify({
          p_business_id: businessId,
          p_status: status,
          p_notes: body.notes ? String(body.notes) : null
        })
      });
      if (!rpcRes.ok) {
        const err = await rpcRes.json().catch(() => ({}));
        return jsonResp(rpcRes.status === 403 ? 403 : rpcRes.status, { error: err?.message || 'Business verification review failed.' });
      }
      const result = await rpcRes.json().catch(() => ({}));
      return jsonResp(200, { success: true, businessId, status, result });
    }

    // Support & Grievance Ticketing
    if (urlPath === '/v1/admin/support-tickets' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const resp = await fetch(
        `${SUPABASE_URL}/rest/v1/support_tickets?select=id,user_id,category,priority,subject,description,status,assigned_to,resolution_notes,created_at,updated_at,resolved_at,user:user_id(id,username,display_name,avatar_url),messages:support_ticket_messages(id,sender_id,is_staff_reply,message,created_at)&order=created_at.desc&limit=100`,
        { headers: dbHeaders }
      );
      if (resp.status === 404) return jsonResp(200, { success: true, tickets: [] });
      if (!resp.ok) return jsonResp(resp.status, { error: 'Failed loading support tickets.' });
      const tickets = await resp.json().catch(() => []);
      return jsonResp(200, { success: true, tickets: Array.isArray(tickets) ? tickets : [] });
    }

    if (urlPath === '/v1/admin/support-tickets/update' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'MANAGE_SUPPORT_TICKETS')) return forbid('MANAGE_SUPPORT_TICKETS');
      const body = safeJsonParse(event.body);
      const { ticketId, status, priority, assignedTo, resolutionNotes } = body;
      if (!ticketId || !UUID_RE.test(String(ticketId))) return jsonResp(400, { error: 'Valid UUID ticketId required.' });
      const patch: Record<string, any> = { updated_at: new Date().toISOString() };
      if (status) {
        const st = String(status).toUpperCase().trim();
        patch.status = st;
        if (st === 'RESOLVED' || st === 'CLOSED') patch.resolved_at = new Date().toISOString();
      }
      if (priority) patch.priority = String(priority).toUpperCase().trim();
      if (assignedTo !== undefined) patch.assigned_to = assignedTo && UUID_RE.test(String(assignedTo)) ? assignedTo : null;
      if (resolutionNotes !== undefined) patch.resolution_notes = String(resolutionNotes || '');
      const res = await fetch(`${SUPABASE_URL}/rest/v1/support_tickets?id=eq.${encodeURIComponent(ticketId)}`, {
        method: 'PATCH',
        headers: dbHeaders,
        body: JSON.stringify(patch)
      });
      if (!res.ok) return jsonResp(res.status, { error: 'Failed updating support ticket.' });
      await recordNetlifyAuditLog({
        dbHeaders,
        adminId: authCheck.userId,
        adminEmail: authCheck.email,
        action: `TICKET_UPDATE_${patch.status || 'UPDATED'}`,
        targetType: 'support_tickets',
        targetId: String(ticketId),
        details: patch
      });
      return jsonResp(200, { success: true, ticketId, patch });
    }

    if (urlPath === '/v1/admin/support-tickets/reply' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'MANAGE_SUPPORT_TICKETS')) return forbid('MANAGE_SUPPORT_TICKETS');
      const body = safeJsonParse(event.body);
      const { ticketId, message, nextStatus } = body;
      if (!ticketId || !UUID_RE.test(String(ticketId)) || !String(message || '').trim()) {
        return jsonResp(400, { error: 'Valid UUID ticketId and non-empty message required.' });
      }
      const insRes = await fetch(`${SUPABASE_URL}/rest/v1/support_ticket_messages`, {
        method: 'POST',
        headers: dbHeaders,
        body: JSON.stringify({
          ticket_id: ticketId,
          sender_id: authCheck.userId,
          is_staff_reply: true,
          message: String(message).trim()
        })
      });
      if (!insRes.ok) return jsonResp(insRes.status, { error: 'Failed posting ticket reply.' });
      await fetch(`${SUPABASE_URL}/rest/v1/support_tickets?id=eq.${encodeURIComponent(ticketId)}`, {
        method: 'PATCH',
        headers: dbHeaders,
        body: JSON.stringify({
          status: nextStatus ? String(nextStatus).toUpperCase().trim() : 'WAITING_USER',
          assigned_to: authCheck.userId,
          updated_at: new Date().toISOString()
        })
      });
      await recordNetlifyAuditLog({
        dbHeaders,
        adminId: authCheck.userId,
        adminEmail: authCheck.email,
        action: 'TICKET_STAFF_REPLY',
        targetType: 'support_tickets',
        targetId: String(ticketId)
      });
      const created = await insRes.json().catch(() => []);
      return jsonResp(200, { success: true, reply: Array.isArray(created) ? created[0] : created });
    }

    // Moderation Appeals queue & review
    if (urlPath === '/v1/admin/appeals' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const resp = await fetch(
        `${SUPABASE_URL}/rest/v1/moderation_appeals?select=id,user_id,target_type,target_id,reason,evidence_url,status,decision_notes,reviewed_by,reviewed_at,created_at,updated_at,user:user_id(id,username,display_name,avatar_url,is_banned,is_suspended)&order=created_at.desc&limit=100`,
        { headers: dbHeaders }
      );
      if (resp.status === 404) return jsonResp(200, { success: true, appeals: [] });
      if (!resp.ok) return jsonResp(resp.status, { error: 'Failed loading moderation appeals.' });
      const appeals = await resp.json().catch(() => []);
      return jsonResp(200, { success: true, appeals: Array.isArray(appeals) ? appeals : [] });
    }

    if (urlPath === '/v1/admin/appeals/review' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'REVIEW_APPEALS')) return forbid('REVIEW_APPEALS');
      const body = safeJsonParse(event.body);
      const appealId = body.appealId || body.id;
      const decision = String(body.decision || '').toUpperCase().trim();
      if (!appealId || !UUID_RE.test(String(appealId)) || !['UNDER_REVIEW', 'APPROVED', 'REJECTED'].includes(decision)) {
        return jsonResp(400, { error: 'Valid UUID appealId and decision required.' });
      }
      const rpcRes = await fetch(`${SUPABASE_URL}/rest/v1/rpc/admin_review_appeal`, {
        method: 'POST',
        headers: dbHeaders,
        body: JSON.stringify({
          p_appeal_id: appealId,
          p_decision: decision,
          p_notes: body.notes ? String(body.notes) : null
        })
      });
      if (!rpcRes.ok) {
        const err = await rpcRes.json().catch(() => ({}));
        return jsonResp(rpcRes.status === 403 ? 403 : rpcRes.status, { error: err?.message || 'Appeal review failed.' });
      }
      const result = await rpcRes.json().catch(() => ({}));
      return jsonResp(200, { success: true, appealId, decision, result });
    }

    // Circles governance
    if (urlPath === '/v1/admin/circles' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const [cRes, rRes] = await Promise.all([
        fetch(
          `${SUPABASE_URL}/rest/v1/communities?select=id,name,description,category,join_mode,members_count,is_verified,created_at,creator:creator_id(id,username,display_name)&order=created_at.desc&limit=100`,
          { headers: dbHeaders }
        ).catch(() => null),
        fetch(
          `${SUPABASE_URL}/rest/v1/community_reports?select=id,community_id,reporter_id,reason,status,created_at&order=created_at.desc&limit=50`,
          { headers: dbHeaders }
        ).catch(() => null)
      ]);
      const circles = cRes && cRes.ok ? await cRes.json().catch(() => []) : [];
      const circleReports = rRes && rRes.ok ? await rRes.json().catch(() => []) : [];
      return jsonResp(200, {
        success: true,
        circles: Array.isArray(circles) ? circles : [],
        reports: Array.isArray(circleReports) ? circleReports : []
      });
    }

    if (urlPath === '/v1/admin/circles/moderate' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'MODERATE_CIRCLES')) return forbid('MODERATE_CIRCLES');
      const body = safeJsonParse(event.body);
      const { communityId, reportId, action } = body;
      const act = String(action || '').toUpperCase();

      if ((act === 'RESOLVE_REPORT' || act === 'DISMISS_REPORT') && reportId && UUID_RE.test(String(reportId))) {
        const nextSt = act === 'DISMISS_REPORT' ? 'DISMISSED' : 'RESOLVED';
        const res = await fetch(`${SUPABASE_URL}/rest/v1/community_reports?id=eq.${encodeURIComponent(reportId)}`, {
          method: 'PATCH',
          headers: dbHeaders,
          body: JSON.stringify({ status: nextSt })
        });
        await recordNetlifyAuditLog({
          dbHeaders,
          adminId: authCheck.userId,
          adminEmail: authCheck.email,
          action: `CIRCLE_REPORT_${nextSt}`,
          targetType: 'community_reports',
          targetId: String(reportId)
        });
        return jsonResp(res.ok ? 200 : res.status, { success: res.ok });
      }

      if (!communityId || !UUID_RE.test(String(communityId))) {
        return jsonResp(400, { error: 'Valid UUID communityId required.' });
      }

      if (act === 'DELETE') {
        const res = await fetch(`${SUPABASE_URL}/rest/v1/communities?id=eq.${encodeURIComponent(communityId)}`, {
          method: 'DELETE',
          headers: dbHeaders
        });
        await recordNetlifyAuditLog({
          dbHeaders,
          adminId: authCheck.userId,
          adminEmail: authCheck.email,
          action: 'CIRCLE_DELETE',
          targetType: 'communities',
          targetId: String(communityId)
        });
        return jsonResp(res.ok ? 200 : res.status, { success: res.ok });
      }

      if (act === 'VERIFY' || act === 'UNVERIFY') {
        const res = await fetch(`${SUPABASE_URL}/rest/v1/communities?id=eq.${encodeURIComponent(communityId)}`, {
          method: 'PATCH',
          headers: dbHeaders,
          body: JSON.stringify({ is_verified: act === 'VERIFY' })
        });
        await recordNetlifyAuditLog({
          dbHeaders,
          adminId: authCheck.userId,
          adminEmail: authCheck.email,
          action: `CIRCLE_${act}`,
          targetType: 'communities',
          targetId: String(communityId)
        });
        return jsonResp(res.ok ? 200 : res.status, { success: res.ok });
      }

      return jsonResp(400, { error: 'Unsupported Circle moderation action.' });
    }

    // GROW 2.0 moderation
    if (urlPath === '/v1/admin/grow' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const [progRes, projRes, oppRes, oppRepRes] = await Promise.all([
        fetch(
          `${SUPABASE_URL}/rest/v1/growth_programs?select=id,owner_id,title,description,category,duration_days,enrollment_mode,is_published,members_count,created_at&order=created_at.desc&limit=80`,
          { headers: dbHeaders }
        ).catch(() => null),
        fetch(
          `${SUPABASE_URL}/rest/v1/projects?select=id,owner_id,title,summary,category,stage,likes_count,created_at&order=created_at.desc&limit=80`,
          { headers: dbHeaders }
        ).catch(() => null),
        fetch(
          `${SUPABASE_URL}/rest/v1/opportunities?select=id,posted_by,title,organization_name,category,work_mode,is_verified_org,status,created_at&order=created_at.desc&limit=80`,
          { headers: dbHeaders }
        ).catch(() => null),
        fetch(
          `${SUPABASE_URL}/rest/v1/opportunity_reports?select=id,opportunity_id,reporter_id,reason,status,created_at&order=created_at.desc&limit=50`,
          { headers: dbHeaders }
        ).catch(() => null)
      ]);
      return jsonResp(200, {
        success: true,
        programs: progRes && progRes.ok ? await progRes.json().catch(() => []) : [],
        projects: projRes && projRes.ok ? await projRes.json().catch(() => []) : [],
        opportunities: oppRes && oppRes.ok ? await oppRes.json().catch(() => []) : [],
        opportunityReports: oppRepRes && oppRepRes.ok ? await oppRepRes.json().catch(() => []) : []
      });
    }

    if (urlPath === '/v1/admin/grow/moderate' && event.httpMethod === 'POST') {
      const body = safeJsonParse(event.body);
      const { entityType, entityId, action } = body;
      if (!entityId || !UUID_RE.test(String(entityId))) {
        return jsonResp(400, { error: 'Valid UUID entityId is required.' });
      }
      const kind = String(entityType || '').toUpperCase();
      const act = String(action || '').toUpperCase();

      if (kind === 'PROGRAM' && (act === 'PUBLISH' || act === 'UNPUBLISH')) {
        if (!hasPermission(authCheck.role, 'PUBLISH_GROW_PROGRAMS')) return forbid('PUBLISH_GROW_PROGRAMS');
      } else {
        if (!hasPermission(authCheck.role, 'MODERATE_GROW')) return forbid('MODERATE_GROW');
      }

      if (kind === 'PROGRAM') {
        const res =
          act === 'DELETE'
            ? await fetch(`${SUPABASE_URL}/rest/v1/growth_programs?id=eq.${encodeURIComponent(entityId)}`, { method: 'DELETE', headers: dbHeaders })
            : await fetch(`${SUPABASE_URL}/rest/v1/growth_programs?id=eq.${encodeURIComponent(entityId)}`, {
                method: 'PATCH',
                headers: dbHeaders,
                body: JSON.stringify({ is_published: act === 'PUBLISH' })
              });
        await recordNetlifyAuditLog({
          dbHeaders,
          adminId: authCheck.userId,
          adminEmail: authCheck.email,
          action: `GROW_PROGRAM_${act}`,
          targetType: 'growth_programs',
          targetId: String(entityId)
        });
        return jsonResp(res.ok ? 200 : res.status, { success: res.ok });
      }

      if (kind === 'PROJECT' && act === 'DELETE') {
        const res = await fetch(`${SUPABASE_URL}/rest/v1/projects?id=eq.${encodeURIComponent(entityId)}`, {
          method: 'DELETE',
          headers: dbHeaders
        });
        await recordNetlifyAuditLog({
          dbHeaders,
          adminId: authCheck.userId,
          adminEmail: authCheck.email,
          action: 'GROW_PROJECT_DELETE',
          targetType: 'projects',
          targetId: String(entityId)
        });
        return jsonResp(res.ok ? 200 : res.status, { success: res.ok });
      }

      if (kind === 'OPPORTUNITY') {
        const res =
          act === 'DELETE'
            ? await fetch(`${SUPABASE_URL}/rest/v1/opportunities?id=eq.${encodeURIComponent(entityId)}`, { method: 'DELETE', headers: dbHeaders })
            : await fetch(`${SUPABASE_URL}/rest/v1/opportunities?id=eq.${encodeURIComponent(entityId)}`, {
                method: 'PATCH',
                headers: dbHeaders,
                body: JSON.stringify(act === 'VERIFY' ? { is_verified_org: true } : { status: act === 'OPEN' ? 'OPEN' : 'CLOSED' })
              });
        await recordNetlifyAuditLog({
          dbHeaders,
          adminId: authCheck.userId,
          adminEmail: authCheck.email,
          action: `GROW_OPP_${act}`,
          targetType: 'opportunities',
          targetId: String(entityId)
        });
        return jsonResp(res.ok ? 200 : res.status, { success: res.ok });
      }

      if (kind === 'OPPORTUNITY_REPORT') {
        const nextStatus = act === 'DISMISS' ? 'DISMISSED' : 'RESOLVED';
        const res = await fetch(`${SUPABASE_URL}/rest/v1/opportunity_reports?id=eq.${encodeURIComponent(entityId)}`, {
          method: 'PATCH',
          headers: dbHeaders,
          body: JSON.stringify({ status: nextStatus })
        });
        await recordNetlifyAuditLog({
          dbHeaders,
          adminId: authCheck.userId,
          adminEmail: authCheck.email,
          action: `GROW_OPP_REPORT_${nextStatus}`,
          targetType: 'opportunity_reports',
          targetId: String(entityId)
        });
        return jsonResp(res.ok ? 200 : res.status, { success: res.ok });
      }

      return jsonResp(400, { error: 'Unsupported GROW moderation target/action.' });
    }

    // Audio tracks management
    if (urlPath === '/v1/admin/audio-tracks' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const res = await fetch(
        `${SUPABASE_URL}/rest/v1/audio_tracks?select=id,title,artist,album,genre,duration_sec,stream_url,cover_url,is_active,created_at&order=created_at.desc&limit=200`,
        { headers: dbHeaders }
      );
      if (res.status === 404) return jsonResp(200, { success: true, tracks: [] });
      if (!res.ok) return jsonResp(res.status, { error: 'Failed loading audio tracks.' });
      const tracks = await res.json().catch(() => []);
      return jsonResp(200, { success: true, tracks: Array.isArray(tracks) ? tracks : [] });
    }

    if (urlPath === '/v1/admin/audio-tracks' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'MANAGE_AUDIO')) return forbid('MANAGE_AUDIO');
      const body = safeJsonParse(event.body);
      const { title, artist, album, genre, durationSec, streamUrl, coverUrl } = body;
      if (!title || !artist || !streamUrl) {
        return jsonResp(400, { error: 'title, artist, and streamUrl are required.' });
      }
      const res = await fetch(`${SUPABASE_URL}/rest/v1/audio_tracks`, {
        method: 'POST',
        headers: dbHeaders,
        body: JSON.stringify({
          title: String(title).trim(),
          artist: String(artist).trim(),
          album: String(album || '').trim(),
          genre: String(genre || 'Ambient').trim(),
          duration_sec: Math.max(5, Math.min(600, Number(durationSec) || 30)),
          stream_url: String(streamUrl).trim(),
          cover_url: coverUrl ? String(coverUrl).trim() : null,
          is_active: true,
          created_by: authCheck.userId
        })
      });
      if (!res.ok) return jsonResp(res.status, { error: 'Failed creating audio track.' });
      const created = await res.json();
      const track = Array.isArray(created) ? created[0] : created;
      await recordNetlifyAuditLog({
        dbHeaders,
        adminId: authCheck.userId,
        adminEmail: authCheck.email,
        action: 'AUDIO_TRACK_CREATE',
        targetType: 'audio_tracks',
        targetId: String(track?.id || title),
        details: { title, artist }
      });
      return jsonResp(200, { success: true, track });
    }

    if (urlPath === '/v1/admin/audio-tracks' && event.httpMethod === 'DELETE') {
      if (!hasPermission(authCheck.role, 'MANAGE_AUDIO')) return forbid('MANAGE_AUDIO');
      const id = event.queryStringParameters?.id || safeJsonParse(event.body)?.trackId;
      if (!id || !UUID_RE.test(String(id))) {
        return jsonResp(400, { error: 'Valid UUID trackId is required.' });
      }
      const res = await fetch(`${SUPABASE_URL}/rest/v1/audio_tracks?id=eq.${encodeURIComponent(id)}`, {
        method: 'DELETE',
        headers: dbHeaders
      });
      await recordNetlifyAuditLog({
        dbHeaders,
        adminId: authCheck.userId,
        adminEmail: authCheck.email,
        action: 'AUDIO_TRACK_DELETE',
        targetType: 'audio_tracks',
        targetId: String(id)
      });
      return jsonResp(res.ok ? 200 : res.status, { success: res.ok });
    }

    // Live Experiences queue & moderation (Unload Rooms, Polls, Double Takes, Time Capsules, Crossed Paths, Stories)
    if (urlPath === '/v1/admin/experiences' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const configState = await loadPlatformConfigFromSupabase(dbHeaders);
      const [rRes, uRes, pollRes, capRes, dtRes, cpRes, stRes] = await Promise.all([
        fetch(`${SUPABASE_URL}/rest/v1/rooms?is_active=eq.true&select=id,title,topic_tag,host_id,mode,is_private,created_at,profiles:host_id(username,display_name)&order=created_at.desc&limit=50`, { headers: dbHeaders }).catch(() => null),
        fetch(`${SUPABASE_URL}/rest/v1/posts?is_unfiltered=eq.true&select=id&limit=1000`, { headers: dbHeaders }).catch(() => null),
        fetch(`${SUPABASE_URL}/rest/v1/audience_pools?select=id,title,category,closes_at,total_votes,status,created_at&order=created_at.desc&limit=50`, { headers: dbHeaders }).catch(() => null),
        fetch(`${SUPABASE_URL}/rest/v1/time_capsules?select=id,title,creator_id,unlock_date,is_unlocked,created_at&order=created_at.desc&limit=50`, { headers: dbHeaders }).catch(() => null),
        fetch(`${SUPABASE_URL}/rest/v1/double_takes?select=id,prompt_question,created_at&order=created_at.desc&limit=50`, { headers: dbHeaders }).catch(() => null),
        fetch(`${SUPABASE_URL}/rest/v1/crossed_paths?select=id&limit=1000`, { headers: dbHeaders }).catch(() => null),
        fetch(`${SUPABASE_URL}/rest/v1/stories?select=id,author_id,media_type,caption,audience,views_count,expires_at,created_at,author:author_id(username,display_name)&order=created_at.desc&limit=50`, { headers: dbHeaders }).catch(() => null)
      ]);
      const activeRooms = rRes?.ok ? await rRes.json().catch(() => []) : [];
      const unfilteredPosts = uRes?.ok ? await uRes.json().catch(() => []) : [];
      const polls = pollRes?.ok ? await pollRes.json().catch(() => []) : [];
      const capsules = capRes?.ok ? await capRes.json().catch(() => []) : [];
      const doubleTakes = dtRes?.ok ? await dtRes.json().catch(() => []) : [];
      const crossed = cpRes?.ok ? await cpRes.json().catch(() => []) : [];
      const stories = stRes?.ok ? await stRes.json().catch(() => []) : [];

      return jsonResp(200, {
        success: true,
        featureFlags: configState.featureFlags,
        experiences: {
          unload: { activeRooms, totalActiveRooms: Array.isArray(activeRooms) ? activeRooms.length : 0 },
          unfiltered: { snapshotsCount: Array.isArray(unfilteredPosts) ? unfilteredPosts.length : 0 },
          whatNext: { polls, totalActivePolls: Array.isArray(polls) ? polls.filter((p: any) => String(p.status || 'ACTIVE').toUpperCase() === 'ACTIVE').length : 0 },
          timeCapsule: { capsules, sealedCount: Array.isArray(capsules) ? capsules.length : 0 },
          doubleTake: { prompts: doubleTakes, activePromptsCount: Array.isArray(doubleTakes) ? doubleTakes.length : 0, dailyPrompt: doubleTakes[0]?.prompt_question || null },
          crossedPaths: { signalsCount: Array.isArray(crossed) ? crossed.length : 0 },
          stories: { recentStories: stories, totalActiveStories: Array.isArray(stories) ? stories.length : 0 }
        }
      });
    }

    if (urlPath === '/v1/admin/experiences/moderate' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'MODERATE_EXPERIENCES')) return forbid('MODERATE_EXPERIENCES');
      const body = safeJsonParse(event.body);
      const kind = String(body.entityType || '').toUpperCase();
      const entityId = String(body.entityId || '').trim();
      const act = String(body.action || '').toUpperCase();
      if (!UUID_RE.test(entityId)) return jsonResp(400, { error: 'Valid UUID entityId required.' });

      let ok = false;
      if (kind === 'ROOM') {
        const res = act === 'DELETE'
          ? await fetch(`${SUPABASE_URL}/rest/v1/rooms?id=eq.${encodeURIComponent(entityId)}`, { method: 'DELETE', headers: dbHeaders })
          : await fetch(`${SUPABASE_URL}/rest/v1/rooms?id=eq.${encodeURIComponent(entityId)}`, { method: 'PATCH', headers: dbHeaders, body: JSON.stringify({ is_active: false }) });
        ok = res.ok;
      } else if (kind === 'POLL') {
        const res = act === 'DELETE'
          ? await fetch(`${SUPABASE_URL}/rest/v1/audience_pools?id=eq.${encodeURIComponent(entityId)}`, { method: 'DELETE', headers: dbHeaders })
          : await fetch(`${SUPABASE_URL}/rest/v1/audience_pools?id=eq.${encodeURIComponent(entityId)}`, { method: 'PATCH', headers: dbHeaders, body: JSON.stringify({ status: 'CLOSED' }) });
        ok = res.ok;
      } else if (kind === 'STORY') {
        const res = await fetch(`${SUPABASE_URL}/rest/v1/stories?id=eq.${encodeURIComponent(entityId)}`, { method: 'DELETE', headers: dbHeaders });
        ok = res.ok;
      } else if (kind === 'DOUBLE_TAKE') {
        const res = await fetch(`${SUPABASE_URL}/rest/v1/double_takes?id=eq.${encodeURIComponent(entityId)}`, { method: 'DELETE', headers: dbHeaders });
        ok = res.ok;
      } else {
        return jsonResp(400, { error: 'Unsupported experience entityType.' });
      }

      if (ok) {
        await recordNetlifyAuditLog({
          dbHeaders,
          adminId: authCheck.userId,
          adminEmail: authCheck.email,
          action: `EXPERIENCE_${kind}_${act}`,
          targetType: kind,
          targetId: entityId
        });
      }
      return jsonResp(ok ? 200 : 502, { success: ok });
    }

    // Platform config & experience toggles (OWNER_ADMIN only for mutations)
    if (urlPath === '/v1/admin/platform-config' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const state = await loadPlatformConfigFromSupabase(dbHeaders);
      return jsonResp(200, { success: true, config: state.config, featureFlags: state.featureFlags });
    }

    if (urlPath === '/v1/admin/platform-config' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'MANAGE_PLATFORM_CONFIG')) return forbid('MANAGE_PLATFORM_CONFIG');
      const body = safeJsonParse(event.body);
      const current = await loadPlatformConfigFromSupabase(dbHeaders);
      const nextConfig = {
        maintenanceMode: body.maintenanceMode !== undefined ? Boolean(body.maintenanceMode) : current.config.maintenanceMode,
        maintenanceMessage: body.maintenanceMessage !== undefined ? String(body.maintenanceMessage) : current.config.maintenanceMessage,
        announcementBanner: body.announcementBanner !== undefined ? String(body.announcementBanner) : current.config.announcementBanner,
        announcementActive: body.announcementActive !== undefined ? Boolean(body.announcementActive) : current.config.announcementActive,
        announcementLink: body.announcementLink !== undefined ? String(body.announcementLink) : current.config.announcementLink,
        communityGuidelinesUrl: body.communityGuidelinesUrl !== undefined ? String(body.communityGuidelinesUrl) : current.config.communityGuidelinesUrl,
        minAndroidVersionCode: body.minAndroidVersionCode !== undefined ? Math.max(1, Number(body.minAndroidVersionCode) || 1) : current.config.minAndroidVersionCode,
        latestAndroidVersionCode: body.latestAndroidVersionCode !== undefined ? Math.max(1, Number(body.latestAndroidVersionCode) || 1) : current.config.latestAndroidVersionCode,
        forceUpdateUrl: body.forceUpdateUrl !== undefined ? String(body.forceUpdateUrl) : current.config.forceUpdateUrl,
        registrationMode: ['OPEN', 'INVITE_ONLY', 'CLOSED'].includes(String(body.registrationMode || '').toUpperCase())
          ? String(body.registrationMode).toUpperCase()
          : current.config.registrationMode,
        safetyLimits: body.safetyLimits && typeof body.safetyLimits === 'object'
          ? { ...current.config.safetyLimits, ...body.safetyLimits }
          : current.config.safetyLimits
      };
      const nextFlags = body.featureFlags && typeof body.featureFlags === 'object'
        ? { ...current.featureFlags, ...body.featureFlags }
        : current.featureFlags;

      const saveRes = await fetch(`${SUPABASE_URL}/rest/v1/platform_config?on_conflict=id`, {
        method: 'POST',
        headers: { ...dbHeaders, Prefer: 'resolution=merge-duplicates,return=minimal' },
        body: JSON.stringify({
          id: 1,
          feature_flags: nextFlags,
          maintenance_mode: nextConfig.maintenanceMode,
          maintenance_message: nextConfig.maintenanceMessage,
          announcement_banner: nextConfig.announcementBanner,
          announcement_active: nextConfig.announcementActive,
          announcement_link: nextConfig.announcementLink,
          community_guidelines_url: nextConfig.communityGuidelinesUrl,
          min_android_version_code: nextConfig.minAndroidVersionCode,
          latest_android_version_code: nextConfig.latestAndroidVersionCode,
          force_update_url: nextConfig.forceUpdateUrl,
          registration_mode: nextConfig.registrationMode,
          safety_limits: nextConfig.safetyLimits,
          updated_by: authCheck.userId,
          updated_at: new Date().toISOString()
        })
      });
      if (!saveRes.ok) return jsonResp(saveRes.status, { error: 'Failed updating platform configuration.' });

      await recordNetlifyAuditLog({
        dbHeaders,
        adminId: authCheck.userId,
        adminEmail: authCheck.email,
        action: 'UPDATE_PLATFORM_CONFIG',
        targetType: 'platform_config',
        targetId: 'GLOBAL',
        details: nextConfig
      });
      return jsonResp(200, { success: true, config: nextConfig, featureFlags: nextFlags });
    }

    if (urlPath === '/v1/admin/experiences/toggle' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'MANAGE_PLATFORM_CONFIG')) return forbid('MANAGE_PLATFORM_CONFIG');
      const body = safeJsonParse(event.body);
      const key = String(body.experienceKey || '').trim();
      if (!key) return jsonResp(400, { error: 'experienceKey required' });
      const current = await loadPlatformConfigFromSupabase(dbHeaders);
      const nextFlags = { ...current.featureFlags, [key]: Boolean(body.enabled) };

      const saveRes = await fetch(`${SUPABASE_URL}/rest/v1/platform_config?on_conflict=id`, {
        method: 'POST',
        headers: { ...dbHeaders, Prefer: 'resolution=merge-duplicates,return=minimal' },
        body: JSON.stringify({
          id: 1,
          feature_flags: nextFlags,
          updated_by: authCheck.userId,
          updated_at: new Date().toISOString()
        })
      });
      if (!saveRes.ok) return jsonResp(saveRes.status, { error: 'Failed updating feature flag.' });

      await recordNetlifyAuditLog({
        dbHeaders,
        adminId: authCheck.userId,
        adminEmail: authCheck.email,
        action: `EXPERIENCE_TOGGLE_${key.toUpperCase()}`,
        targetType: 'platform_config',
        targetId: key,
        details: { enabled: Boolean(body.enabled) }
      });

      return jsonResp(200, { success: true, experienceKey: key, enabled: Boolean(body.enabled), featureFlags: nextFlags });
    }

    // Admin badge assignment via audited RPC
    if (urlPath === '/v1/admin/assign-badge' && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'GRANT_BADGES')) return forbid('GRANT_BADGES');
      const body = safeJsonParse(event.body);
      const userId = body.userId;
      const badge = body.badge || body.badgeType;
      const enabled = body.enabled !== undefined ? body.enabled : body.value;
      if (!userId || !UUID_RE.test(String(userId)) || !badge) {
        return jsonResp(400, { error: 'Valid UUID userId and badge required' });
      }
      if (String(authCheck.userId).toLowerCase() === String(userId).toLowerCase()) {
        return jsonResp(403, { error: 'Forbidden: Self-assignment or self-revocation of badges is prohibited.' });
      }

      const badgeMap: Record<string, string> = {
        VERIFIED_BLUE: 'VERIFIED',
        VERIFIED: 'VERIFIED',
        VIP_GOLD: 'VIP',
        VIP: 'VIP',
        WORKER_GREEN: 'WORKER',
        WORKER: 'WORKER',
        OFFICIAL: 'WORKER',
        SHOP_GOLD: 'SHOP',
        SHOP: 'SHOP',
        BUSINESS: 'SHOP'
      };
      const rpcCategory = badgeMap[String(badge).toUpperCase()];
      if (!rpcCategory) return jsonResp(400, { error: 'Unsupported badge value.' });
      if (rpcCategory === 'WORKER' && !hasPermission(authCheck.role, 'GRANT_WORKER_BADGE')) {
        return forbid('GRANT_WORKER_BADGE');
      }

      const rpcRes = await fetch(`${SUPABASE_URL}/rest/v1/rpc/admin_assign_badge`, {
        method: 'POST',
        headers: dbHeaders,
        body: JSON.stringify({
          p_target_user_id: userId,
          p_badge_category: rpcCategory,
          p_is_grant: Boolean(enabled),
          p_admin_id: authCheck.userId,
          p_vip_expires_at: typeof body.vipExpiresAt === 'string' && body.vipExpiresAt ? body.vipExpiresAt : null,
          p_reason: body.reason ? String(body.reason) : `Command Center ${Boolean(enabled) ? 'grant' : 'revoke'}`,
          p_require_acceptance: false,
          p_worker_mandatory: rpcCategory === 'WORKER'
        })
      });

      if (!rpcRes.ok) {
        const errText = await rpcRes.text().catch(() => '');
        return jsonResp(rpcRes.status, { error: 'Failed to update badge via audited RPC', details: errText.slice(0, 200) });
      }
      return jsonResp(200, { success: true, userId, badge, enabled: Boolean(enabled) });
    }

    // Broadcast Push (Global or Targeted/Segmented) + Persistent Campaign History
    if ((urlPath === '/v1/admin/broadcast-push' || urlPath === '/v1/push/broadcast') && event.httpMethod === 'POST') {
      if (!hasPermission(authCheck.role, 'SEND_BROADCAST_PUSH')) return forbid('SEND_BROADCAST_PUSH');
      const body = safeJsonParse(event.body);
      const { title, message, body: msgBody, destination, targetId, audienceType = 'ALL_USERS', targetUserId } = body;
      const resolvedMessage = message || msgBody;
      if (!title || !resolvedMessage) {
        return jsonResp(400, { error: 'title and message are required.' });
      }

      const aud = String(audienceType || 'ALL_USERS').toUpperCase();
      let dispatchedPayload: any = {};

      if (aud === 'TARGET_USER' && targetUserId && UUID_RE.test(String(targetUserId))) {
        const edgeRes = await fetch(`${SUPABASE_URL}/functions/v1/push-dispatch`, {
          method: 'POST',
          headers: {
            apikey: SUPABASE_ANON_KEY,
            Authorization: `Bearer ${authCheck.token}`,
            'Content-Type': 'application/json'
          },
          body: JSON.stringify({
            broadcast: false,
            recipientId: targetUserId,
            type: 'ANNOUNCEMENT',
            title,
            message: resolvedMessage,
            targetId: targetId || targetUserId
          })
        });
        dispatchedPayload = await edgeRes.json().catch(() => ({}));
        if (!edgeRes.ok) return jsonResp(edgeRes.status, { error: dispatchedPayload?.error || 'Targeted push failed.' });
      } else {
        const edgeRes = await fetch(`${SUPABASE_URL}/functions/v1/push-dispatch`, {
          method: 'POST',
          headers: {
            apikey: SUPABASE_ANON_KEY,
            Authorization: `Bearer ${authCheck.token}`,
            'Content-Type': 'application/json'
          },
          body: JSON.stringify({
            broadcast: true,
            title,
            message: resolvedMessage,
            destination: destination || 'NOTIFICATIONS',
            targetId
          })
        });
        dispatchedPayload = await edgeRes.json().catch(() => ({}));
        if (!edgeRes.ok) return jsonResp(edgeRes.status, { error: dispatchedPayload?.error || 'Broadcast dispatch failed.' });
      }

      let campaign: any = null;
      try {
        const campRes = await fetch(`${SUPABASE_URL}/rest/v1/notification_campaigns`, {
          method: 'POST',
          headers: dbHeaders,
          body: JSON.stringify({
            created_by: authCheck.userId,
            creator_email: authCheck.email,
            title: String(title).slice(0, 200),
            message: String(resolvedMessage),
            audience_type: ['ALL_USERS', 'TARGET_USER', 'ROLE_SEGMENT', 'VERIFIED_CREATORS', 'VIP_MEMBERS', 'BUSINESS_SHOPS'].includes(aud) ? aud : 'ALL_USERS',
            audience_filter: targetUserId ? { targetUserId } : {},
            destination: String(destination || 'NOTIFICATIONS'),
            target_id: targetId ? String(targetId) : null,
            targeted_count: Number(dispatchedPayload?.registeredTokens || dispatchedPayload?.attempted || 0),
            delivered_count: Number(dispatchedPayload?.delivered || 0),
            failed_count: Number(dispatchedPayload?.failed || 0),
            status: 'SENT'
          })
        });
        if (campRes.ok) {
          const rows = await campRes.json().catch(() => []);
          campaign = Array.isArray(rows) ? rows[0] : rows;
        }
      } catch {}

      await recordNetlifyAuditLog({
        dbHeaders,
        adminId: authCheck.userId,
        adminEmail: authCheck.email,
        action: aud === 'TARGET_USER' ? 'TARGETED_PUSH' : 'SYSTEM_BROADCAST',
        targetType: 'PLATFORM',
        targetId: String(targetUserId || aud),
        details: { title, destination: destination || 'NOTIFICATIONS', audienceType: aud }
      });

      return jsonResp(200, {
        success: true,
        ...dispatchedPayload,
        campaign,
        deliveredAt: new Date().toISOString()
      });
    }

    if (urlPath === '/v1/admin/broadcast-history' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const res = await fetch(
        `${SUPABASE_URL}/rest/v1/notification_campaigns?select=*&order=created_at.desc&limit=50`,
        { headers: dbHeaders }
      );
      if (res.status === 404) return jsonResp(200, { success: true, campaigns: [] });
      if (!res.ok) return jsonResp(res.status, { error: 'Failed loading campaign history.' });
      const campaigns = await res.json().catch(() => []);
      return jsonResp(200, { success: true, campaigns: Array.isArray(campaigns) ? campaigns : [] });
    }

    // Push telemetry stats
    if (urlPath === '/v1/admin/push-stats' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const [tokRes, campRes] = await Promise.all([
        fetch(`${SUPABASE_URL}/rest/v1/user_device_tokens?is_active=eq.true&select=id,device_model,platform,last_seen_at&order=last_seen_at.desc&limit=1000`, { headers: dbHeaders }).catch(() => null),
        fetch(`${SUPABASE_URL}/rest/v1/notification_campaigns?select=id,title,audience_type,delivered_count,created_at&order=created_at.desc&limit=20`, { headers: dbHeaders }).catch(() => null)
      ]);
      const rows = tokRes && tokRes.ok ? await tokRes.json().catch(() => []) : [];
      const camps = campRes && campRes.ok ? await campRes.json().catch(() => []) : [];
      return jsonResp(200, {
        success: true,
        activeTokensCount: Array.isArray(rows) ? rows.length : 0,
        fcmConfigured: Boolean(process.env.FIREBASE_SERVICE_ACCOUNT || process.env.FCM_SERVER_KEY),
        realtimeConfigured: true,
        recentDevices: Array.isArray(rows) ? rows.slice(0, 10) : [],
        recentLogs: Array.isArray(camps) ? camps.map((c: any) => ({
          timestamp: c.created_at,
          title: c.title,
          recipientCount: Number(c.delivered_count || 0),
          status: c.audience_type,
          channel: 'vybe_broadcast_high_v2'
        })) : []
      });
    }

    // Audit logs
    if (urlPath === '/v1/admin/audit-logs' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_AUDIT_LOGS')) return forbid('VIEW_AUDIT_LOGS');
      const resp = await fetch(
        `${SUPABASE_URL}/rest/v1/admin_audit_logs?select=id,admin_id,admin_email,action,target_type,target_id,details,created_at&order=created_at.desc&limit=150`,
        { headers: dbHeaders }
      );
      if (!resp.ok) return jsonResp(resp.status, { error: 'Failed loading audit logs.' });
      const rows = await resp.json().catch(() => []);
      const logs = (Array.isArray(rows) ? rows : []).map((r: any) => ({
        id: r.id,
        timestamp: r.created_at,
        adminId: r.admin_id || '',
        adminEmail: r.admin_email || 'admin',
        action: r.action || 'ACTION',
        targetType: r.target_type || 'SYSTEM',
        targetId: r.target_id || '',
        details: r.details || {}
      }));
      return jsonResp(200, { success: true, logs });
    }

    // Ads fallback parity
    if (urlPath === '/v1/admin/ads' && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'VIEW_DASHBOARD')) return forbid('VIEW_DASHBOARD');
      const resp = await fetch(
        `${SUPABASE_URL}/rest/v1/sponsored_campaigns?select=id,name,brand,placement,headline,media_url,cta_text,cta_url,impressions,target_impressions,budget,status,created_at&order=created_at.desc&limit=100`,
        { headers: dbHeaders }
      );
      if (resp.status === 404) return jsonResp(200, { success: true, ads: [], supported: false });
      if (!resp.ok) return jsonResp(resp.status, { error: 'Failed fetching campaigns.' });
      const ads = await resp.json().catch(() => []);
      return jsonResp(200, { success: true, ads: Array.isArray(ads) ? ads : [], supported: true });
    }

    // CSV Export for compliance & operations
    if (urlPath.startsWith('/v1/admin/export/') && event.httpMethod === 'GET') {
      if (!hasPermission(authCheck.role, 'EXPORT_DATA')) return forbid('EXPORT_DATA');
      const exportType = urlPath.replace('/v1/admin/export/', '').toLowerCase().trim();
      const csvCell = (v: any) => `"${String(v ?? '').replace(/"/g, '""')}"`;

      if (exportType === 'audit-logs' || exportType === 'audit') {
        const resp = await fetch(`${SUPABASE_URL}/rest/v1/admin_audit_logs?select=created_at,action,admin_email,target_type,target_id,details&order=created_at.desc&limit=500`, { headers: dbHeaders });
        const rows = resp.ok ? await resp.json().catch(() => []) : [];
        let csv = 'Timestamp,Action,Admin,Target_Type,Target_ID,Details\n';
        for (const l of (Array.isArray(rows) ? rows : [])) {
          csv += [csvCell(l.created_at), csvCell(l.action), csvCell(l.admin_email), csvCell(l.target_type), csvCell(l.target_id), csvCell(JSON.stringify(l.details || {}))].join(',') + '\n';
        }
        return jsonResp(200, csv, { 'Content-Type': 'text/csv; charset=utf-8', 'Content-Disposition': 'attachment; filename="vybe-audit-trail.csv"' });
      }

      if (exportType === 'users') {
        const resp = await fetch(`${SUPABASE_URL}/rest/v1/profiles?select=id,username,display_name,role,is_verified,is_vip,is_worker,is_suspended,is_banned,created_at&limit=500`, { headers: dbHeaders });
        const rows = resp.ok ? await resp.json().catch(() => []) : [];
        let csv = 'ID,Username,Display_Name,Role,Verified,VIP,Official,Suspended,Banned,Joined\n';
        for (const u of (Array.isArray(rows) ? rows : [])) {
          csv += [csvCell(u.id), csvCell(u.username), csvCell(u.display_name), csvCell(u.role), csvCell(Boolean(u.is_verified)), csvCell(Boolean(u.is_vip)), csvCell(Boolean(u.is_worker)), csvCell(Boolean(u.is_suspended)), csvCell(Boolean(u.is_banned)), csvCell(u.created_at)].join(',') + '\n';
        }
        return jsonResp(200, csv, { 'Content-Type': 'text/csv; charset=utf-8', 'Content-Disposition': 'attachment; filename="vybe-users-directory.csv"' });
      }

      if (exportType === 'reports') {
        const resp = await fetch(`${SUPABASE_URL}/rest/v1/reports?select=id,target_type,target_id,reason,status,admin_notes,created_at&order=created_at.desc&limit=500`, { headers: dbHeaders });
        const rows = resp.ok ? await resp.json().catch(() => []) : [];
        let csv = 'ID,Target_Type,Target_ID,Reason,Status,Notes,Created\n';
        for (const r of (Array.isArray(rows) ? rows : [])) {
          csv += [csvCell(r.id), csvCell(r.target_type), csvCell(r.target_id), csvCell(r.reason), csvCell(r.status), csvCell(r.admin_notes), csvCell(r.created_at)].join(',') + '\n';
        }
        return jsonResp(200, csv, { 'Content-Type': 'text/csv; charset=utf-8', 'Content-Disposition': 'attachment; filename="vybe-reports.csv"' });
      }

      if (exportType === 'support-tickets') {
        const resp = await fetch(`${SUPABASE_URL}/rest/v1/support_tickets?select=id,user_id,category,priority,subject,status,created_at,resolved_at&order=created_at.desc&limit=500`, { headers: dbHeaders });
        const rows = resp.ok ? await resp.json().catch(() => []) : [];
        let csv = 'ID,User_ID,Category,Priority,Subject,Status,Created,Resolved\n';
        for (const t of (Array.isArray(rows) ? rows : [])) {
          csv += [csvCell(t.id), csvCell(t.user_id), csvCell(t.category), csvCell(t.priority), csvCell(t.subject), csvCell(t.status), csvCell(t.created_at), csvCell(t.resolved_at)].join(',') + '\n';
        }
        return jsonResp(200, csv, { 'Content-Type': 'text/csv; charset=utf-8', 'Content-Disposition': 'attachment; filename="vybe-support-tickets.csv"' });
      }
    }
  }

  return jsonResp(404, { error: `Not found: ${event.path}` });
}
