import express, { Request, Response, NextFunction } from 'express';
import cors from 'cors';
import helmet from 'helmet';
import rateLimit from 'express-rate-limit';
import dotenv from 'dotenv';
import path from 'path';
import fs from 'fs';
import crypto from 'crypto';
import { createClient } from '@supabase/supabase-js';

dotenv.config();

const app = express();
// Default to port 3000 to match AI Studio / Cloud Run nginx proxy mapping
const PORT = process.env.PORT || 3000;

// Security & Middleware
app.use(helmet({
  contentSecurityPolicy: {
    directives: {
      defaultSrc: ["'self'"],
      scriptSrc: ["'self'", "'unsafe-inline'", "https://cdn.jsdelivr.net", "https://unpkg.com"],
      styleSrc: ["'self'", "'unsafe-inline'", "https://fonts.googleapis.com"],
      fontSrc: ["'self'", "https://fonts.gstatic.com"],
      imgSrc: ["'self'", "data:", "blob:", "https:"],
      connectSrc: ["'self'", "https://*.supabase.co", "wss://*.supabase.co", "https://cppwadedazpbevkfrchg.supabase.co", "wss://cppwadedazpbevkfrchg.supabase.co"],
      objectSrc: ["'none'"],
      baseUri: ["'self'"],
      formAction: ["'self'"],
      frameAncestors: ["'self'"]
    }
  },
  crossOriginEmbedderPolicy: false
}));

const allowedOrigins = process.env.ALLOWED_ORIGINS
  ? process.env.ALLOWED_ORIGINS.split(',').map(s => s.trim()).filter(Boolean)
  : [];

app.use(cors({
  origin: (origin, callback) => {
    // Mobile apps and non-browser clients send no Origin header
    if (!origin) return callback(null, true);
    if (allowedOrigins.includes('*') || allowedOrigins.includes(origin)) {
      return callback(null, true);
    }
    if (process.env.NODE_ENV !== 'production') {
      if (/^https?:\/\/(localhost|127\.0\.0\.1)(:\d+)?$/.test(origin)) {
        return callback(null, true);
      }
    }
    // Reject unknown origin in production
    return callback(null, false);
  },
  credentials: true
}));
app.use(express.json({ limit: '10mb' }));

// Static Web Admin Portal
const webDirectory = path.resolve(__dirname, '../../web');
app.use(express.static(webDirectory));

// Rate Limiting (Abuse Prevention)
const generalLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  max: 200,
  message: { error: 'Too many requests from this IP, please try again later.' }
});
app.use('/api/', generalLimiter);

// Supabase Service Client (Using SERVICE_ROLE_KEY securely on the server only)
const supabaseUrl = process.env.SUPABASE_URL || 'https://cppwadedazpbevkfrchg.supabase.co';
const supabaseAnonKey = process.env.SUPABASE_ANON_KEY || 'sb_publishable_MI-UdOqfccHVZIHjQq9vrw_IjEzeR7H';
const supabaseServiceKey = process.env.SUPABASE_SERVICE_ROLE_KEY || '';
const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const ADMIN_ROLES = new Set(['ADMIN', 'SUPER_ADMIN', 'OWNER_ADMIN', 'MODERATOR', 'SUPPORT_ADMIN', 'ANALYST']);
const SUPER_ADMIN_ROLES = new Set(['SUPER_ADMIN', 'OWNER_ADMIN']);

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

function requirePermission(perm: string) {
  return (req: Request, res: Response, next: NextFunction): void => {
    const adminRole = String((req as any).adminRole || '').toUpperCase();
    if (!hasPermission(adminRole, perm)) {
      res.status(403).json({ error: `Forbidden: Missing required Command Center permission (${perm}).` });
      return;
    }
    next();
  };
}

async function recordServerAuditLog(params: {
  adminId: string;
  adminEmail?: string;
  action: string;
  targetType: string;
  targetId: string;
  details?: Record<string, any>;
}): Promise<void> {
  if (!supabaseAdmin) return;
  try {
    await supabaseAdmin.from('admin_audit_logs').insert({
      admin_id: UUID_RE.test(params.adminId) ? params.adminId : null,
      admin_email: params.adminEmail || 'admin',
      action: params.action.slice(0, 100),
      target_type: params.targetType.slice(0, 50),
      target_id: params.targetId.slice(0, 100),
      details: params.details || {}
    });
  } catch (err: any) {
    console.warn('[AuditLog] Failed persisting audit record:', err?.message);
  }
}

const supabaseAdmin = (supabaseUrl && supabaseServiceKey) 
  ? createClient(supabaseUrl, supabaseServiceKey)
  : null;

// 1. Health-Check Endpoint
app.get('/health', (req: Request, res: Response) => {
  res.status(200).json({
    status: 'healthy',
    product: 'VYBE 3.0 API & Admin Console',
    brand: 'NR Next | NR Group',
    timestamp: new Date().toISOString(),
    supabaseConnected: Boolean(supabaseAdmin),
    fcmConfigured: Boolean(getFirebaseServiceAccount())
  });
});

// 2. Auth Verification Middlewares
const requireAuth = async (req: Request, res: Response, next: NextFunction): Promise<void> => {
  const authHeader = (req.headers.authorization || '').trim();
  const token = authHeader.startsWith('Bearer ') ? authHeader.slice(7).trim() : '';
  if (!token) {
    res.status(401).json({ error: 'Unauthorized: Missing bearer token.' });
    return;
  }

  let verifiedUser: any = null;
  if (supabaseAdmin) {
    const { data, error } = await supabaseAdmin.auth.getUser(token);
    if (!error && data?.user) verifiedUser = data.user;
  } else {
    try {
      const resp = await fetch(`${supabaseUrl.replace(/\/$/, '')}/auth/v1/user`, {
        headers: { apikey: supabaseAnonKey, Authorization: `Bearer ${token}` }
      });
      if (resp.ok) verifiedUser = await resp.json();
    } catch {}
  }

  if (!verifiedUser || !verifiedUser.id) {
    res.status(401).json({ error: 'Invalid or expired authentication session.' });
    return;
  }

  (req as any).user = verifiedUser;
  (req as any).accessToken = token;
  next();
};

const requireAdmin = async (req: Request, res: Response, next: NextFunction): Promise<void> => {
  const authHeader = req.headers.authorization;
  const token = authHeader && authHeader.startsWith('Bearer ') ? authHeader.split(' ')[1].trim() : '';

  if (!token) {
    res.status(401).json({ error: 'Unauthorized: Missing bearer token.' });
    return;
  }
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Service Unavailable: Supabase admin client not initialized.' });
    return;
  }

  let verifiedUser: any = null;
  try {
    const { data, error } = await supabaseAdmin.auth.getUser(token);
    if (error || !data?.user) {
      res.status(401).json({ error: 'Invalid authentication session.' });
      return;
    }
    verifiedUser = data.user;
  } catch {
    res.status(503).json({ error: 'Service Unavailable: Unable to verify authentication session.' });
    return;
  }

  try {
    const { data: adminRec, error: adminErr } = await supabaseAdmin
      .from('admin_users')
      .select('user_id, role, is_active')
      .eq('user_id', verifiedUser.id)
      .maybeSingle();

    if (adminErr) {
      res.status(503).json({ error: 'Service Unavailable: Unable to verify administrator status from Supabase.' });
      return;
    }

    const adminRole = String(adminRec?.role || '').toUpperCase().trim();
    const userMatches = !adminRec?.user_id || String(adminRec.user_id).toLowerCase() === String(verifiedUser.id).toLowerCase();
    if (!adminRec || adminRec.is_active !== true || !userMatches || !ADMIN_ROLES.has(adminRole)) {
      res.status(403).json({ error: 'Forbidden: Active administrator record required.' });
      return;
    }

    (req as any).user = verifiedUser;
    (req as any).adminRole = adminRole;
    (req as any).isSuperAdmin = SUPER_ADMIN_ROLES.has(adminRole);
    (req as any).adminPermissions = getCapabilitiesForRole(adminRole);
    next();
  } catch {
    res.status(503).json({ error: 'Service Unavailable: Unable to verify administrator status from Supabase.' });
  }
};

// 3. Privileged Admin Route: Business Verification Decision
app.post('/api/v1/business/verify', requireAdmin, requirePermission('MANAGE_BUSINESSES'), async (req: Request, res: Response): Promise<void> => {
  const adminUser = (req as any).user;
  const { businessId, status, notes } = req.body || {};
  if (!businessId || !UUID_RE.test(String(businessId)) || !['APPROVED', 'REJECTED', 'MORE_INFO_REQUIRED'].includes(status)) {
    res.status(400).json({ error: 'Valid UUID businessId and status (APPROVED, REJECTED, MORE_INFO_REQUIRED) required.' });
    return;
  }

  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }

  const { data: existingBiz, error: fetchBizErr } = await supabaseAdmin
    .from('business_profiles')
    .select('id, owner_id, business_name')
    .eq('id', businessId)
    .maybeSingle();

  if (fetchBizErr || !existingBiz) {
    res.status(404).json({ error: 'Business profile not found.' });
    return;
  }

  if (String(existingBiz.owner_id || '').toLowerCase() === String(adminUser?.id || '').toLowerCase()) {
    res.status(403).json({ error: 'Forbidden: Administrators cannot approve or verify their own business profile.' });
    return;
  }

  const { data: business, error } = await supabaseAdmin
    .from('business_profiles')
    .update({
      verification_status: status,
      verification_notes: notes || '',
      approved_at: status === 'APPROVED' ? new Date().toISOString() : null
    })
    .eq('id', businessId)
    .select('owner_id, business_name')
    .single();

  if (error || !business) {
    res.status(500).json({ error: 'Failed to update business verification.' });
    return;
  }

  // Update profile badge if approved
  if (status === 'APPROVED') {
    await supabaseAdmin
      .from('profiles')
      .update({ is_verified_business: true })
      .eq('id', business.owner_id);

    // Notify business owner
    await supabaseAdmin.from('notifications').insert({
      recipient_id: business.owner_id,
      actor_id: adminUser.id,
      type: 'BUSINESS_VERIFIED',
      title: 'Shop Verified! 🏪',
      message: `Congratulations! Your business shop "${business.business_name}" has been officially verified by NR Next.`
    });
  }

  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: `BUSINESS_VERIFY_${status}`,
    targetType: 'business_profiles',
    targetId: String(businessId),
    details: { ownerId: business.owner_id, notes: notes || null }
  });

  res.status(200).json({ success: true, status, businessId });
});

// 4. Time Capsule Expiry & Release Service (Scheduled Runner)
app.post('/api/v1/capsules/expire', async (req: Request, res: Response): Promise<void> => {
  const apiKey = String(req.headers['x-cron-key'] || '');
  const expectedKey = String(process.env.CRON_SECRET_KEY || '');
  if (!expectedKey || !apiKey || Buffer.byteLength(apiKey) !== Buffer.byteLength(expectedKey)) {
    res.status(401).json({ error: 'Unauthorized cron key.' });
    return;
  }
  if (!crypto.timingSafeEqual(Buffer.from(apiKey), Buffer.from(expectedKey))) {
    res.status(401).json({ error: 'Unauthorized cron key.' });
    return;
  }

  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }

  const today = new Date().toISOString().split('T')[0];

  // 1. Unlock capsules whose scheduled date has arrived
  const { data: toUnlock } = await supabaseAdmin
    .from('time_capsules')
    .update({ is_unlocked: true, expires_at: new Date(Date.now() + 24 * 3600 * 1000).toISOString() })
    .lte('unlock_date', today)
    .eq('is_unlocked', false)
    .select('id, title, creator_id');

  // 2. Remove capsules that have exceeded the 24-hour expiration window
  const nowIso = new Date().toISOString();
  const { data: toDelete } = await supabaseAdmin
    .from('time_capsules')
    .delete()
    .lte('expires_at', nowIso)
    .eq('is_unlocked', true);

  res.status(200).json({
    success: true,
    unlockedCount: (toUnlock as any)?.length || 0,
    deletedExpiredCount: (toDelete as any)?.length || 0
  });
});

// =========================================================================
// 5. FIREBASE CLOUD MESSAGING (FCM) PUSH NOTIFICATION DISPATCH
// =========================================================================

interface PushDispatchPayload {
  tokens: string[];
  topic?: string;
  title: string;
  body: string;
  data?: Record<string, string>;
  channelId?: string;
}



async function relayRealtimeBroadcast(topic: string, payload: Record<string, any>): Promise<boolean> {
  try {
    const resp = await fetch(`${supabaseUrl.replace(/\/$/, '')}/realtime/v1/api/broadcast`, {
      method: 'POST',
      headers: {
        'apikey': supabaseAnonKey,
        'Content-Type': 'application/json'
      },
      body: JSON.stringify({
        messages: [{ topic, event: 'push', payload }]
      })
    });
    return resp.ok;
  } catch {
    return false;
  }
}

const recentPushLogs: Array<{
  timestamp: string;
  title: string;
  recipientCount: number;
  status: string;
  channel: string;
}> = [];

function getFirebaseServiceAccount(): any | null {
  try {
    if (process.env.FIREBASE_SERVICE_ACCOUNT) {
      return JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
    }
    const localSaPath = path.resolve(__dirname, '../firebase-service-account.json');
    if (fs.existsSync(localSaPath)) {
      return JSON.parse(fs.readFileSync(localSaPath, 'utf8'));
    }
  } catch (err: any) {
    console.warn('[FCM] Notice loading service account:', err.message);
  }
  return null;
}

let cachedAccessToken: { token: string; expiresAt: number } | null = null;

async function getGoogleAccessToken(sa: any): Promise<string | null> {
  if (!sa || !sa.client_email || !sa.private_key) return null;
  if (cachedAccessToken && Date.now() < cachedAccessToken.expiresAt - 60000) {
    return cachedAccessToken.token;
  }
  try {
    const now = Math.floor(Date.now() / 1000);
    const header = Buffer.from(JSON.stringify({ alg: 'RS256', typ: 'JWT' })).toString('base64url');
    const claimSet = Buffer.from(JSON.stringify({
      iss: sa.client_email,
      scope: 'https://www.googleapis.com/auth/firebase.messaging',
      aud: 'https://oauth2.googleapis.com/token',
      exp: now + 3600,
      iat: now
    })).toString('base64url');

    const sign = crypto.createSign('RSA-SHA256');
    sign.update(`${header}.${claimSet}`);
    const signature = sign.sign(sa.private_key, 'base64url');
    const jwt = `${header}.${claimSet}.${signature}`;

    const res = await fetch('https://oauth2.googleapis.com/token', {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: `grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=${jwt}`
    });
    const data = await res.json();
    if (data.access_token) {
      cachedAccessToken = {
        token: data.access_token,
        expiresAt: Date.now() + (data.expires_in * 1000)
      };
      return data.access_token;
    }
  } catch (err: any) {
    console.error('[FCM] Failed to generate OAuth2 access token:', err.message);
  }
  return null;
}

async function dispatchFcmPush(payload: PushDispatchPayload & { recipientId?: string }): Promise<{ successCount: number; failureCount: number }> {
  const { tokens, topic, title, body, data = {}, channelId = 'vybe_activity_high_v2', recipientId } = payload;
  if ((!tokens || tokens.length === 0) && !topic) {
    return { successCount: 0, failureCount: 0 };
  }

  const sa = getFirebaseServiceAccount();
  const isConfigured = Boolean(sa);
  const recipientHash = recipientId 
    ? crypto.createHash('sha256').update(String(recipientId)).digest('hex')
    : (data.recipient_id ? crypto.createHash('sha256').update(String(data.recipient_id)).digest('hex') : 'unknown');

  console.log(`[FCM v1 Push] Dispatching to ${tokens.length} devices (recipientHash=${recipientHash}): "${title}"`);

  recentPushLogs.unshift({
    timestamp: new Date().toISOString(),
    title,
    recipientCount: tokens.length,
    status: isConfigured ? 'Dispatched (FCM v1 HTTP)' : 'Not Configured (Missing Service Account)',
    channel: channelId
  });
  if (recentPushLogs.length > 50) recentPushLogs.pop();

  if (!sa) {
    if (process.env.NODE_ENV === 'production') {
      console.error('[FCM v1] CRITICAL: FIREBASE_SERVICE_ACCOUNT is missing in production!');
    }
    return { successCount: 0, failureCount: tokens.length };
  }

  try {
    const accessToken = await getGoogleAccessToken(sa);
    if (!accessToken) {
      console.error('[FCM v1] Failed to obtain Google OAuth2 access token.');
      return { successCount: 0, failureCount: tokens.length };
    }

    const projectId = sa.project_id || 'vybe-social-app';
    let success = 0;
    let fail = 0;

    const targets: Array<{ token?: string; topic?: string }> = tokens.map(t => ({ token: t }));
    if (topic && tokens.length === 0) {
      targets.push({ topic });
    }

    for (const target of targets) {
      try {
        const resolvedEventKey = String(data.event_key || data.notification_id || `evt_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`);
        const resp = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'Authorization': `Bearer ${accessToken}`
          },
          body: JSON.stringify({
            message: {
              ...(target.token ? { token: target.token } : { topic: target.topic }),
              data: {
                ...Object.fromEntries(Object.entries(data).map(([k, v]) => [k, String(v ?? '')])),
                title: String(title),
                body: String(body),
                event_key: resolvedEventKey,
                channel_id: String(channelId || 'vybe_activity_high_v2')
              },
              android: {
                priority: 'HIGH',
                ttl: '86400s',
                direct_boot_ok: true
              }
            }
          })
        });

        const respText = await resp.text();
        if (resp.ok) {
          success++;
          console.log(`[FCM v1] Push attempt success: recipientHash=${recipientHash}, googleStatus=${resp.status}`);
        } else {
          fail++;
          console.warn(`[FCM v1] Push attempt fail: recipientHash=${recipientHash}, googleStatus=${resp.status}, googleCode=${respText}`);
          if (target.token && (respText.includes('UNREGISTERED') || respText.includes('INVALID_ARGUMENT'))) {
            await supabaseAdmin?.from('user_device_tokens').update({ is_active: false, updated_at: new Date().toISOString() }).eq('fcm_token', target.token);
          }
        }
      } catch (err: any) {
        fail++;
        console.error(`[FCM v1] Push attempt exception: recipientHash=${recipientHash}, error=${err.message}`);
      }
    }
    return { successCount: success, failureCount: fail };
  } catch (e: any) {
    console.error('[FCM v1] Dispatch error:', e.message);
    return { successCount: 0, failureCount: tokens.length };
  }
}

// Device FCM Token Registration Route (Authenticated & Database Verified)
app.post('/api/v1/push/register-token', async (req: Request, res: Response): Promise<void> => {
  const authHeader = (req.headers.authorization || '').trim();
  if (!authHeader.startsWith('Bearer ')) {
    res.status(401).json({ error: 'Authentication required. Missing Bearer JWT in Authorization header.' });
    return;
  }

  const token = authHeader.slice(7).trim();
  let verifiedUserId: string | null = null;

  if (supabaseAdmin) {
    const { data: userData, error: userError } = await supabaseAdmin.auth.getUser(token);
    if (!userError && userData?.user?.id) {
      verifiedUserId = userData.user.id;
    }
  }

  if (!verifiedUserId) {
    try {
      const authResp = await fetch(`${supabaseUrl}/auth/v1/user`, {
        headers: {
          apikey: supabaseAnonKey,
          Authorization: authHeader
        }
      });
      if (authResp.ok) {
        const u = await authResp.json();
        verifiedUserId = u && u.id;
      }
    } catch {}
  }

  if (!verifiedUserId) {
    res.status(401).json({ error: 'Invalid or expired Supabase authentication token.' });
    return;
  }

  const rawBody = req.body || {};
  const fcmToken = (rawBody.fcmToken || rawBody.fcm_token || '').toString().trim();
  const declaredUserId = (rawBody.userId || rawBody.user_id || '').toString().trim();
  const cleanModel = (rawBody.deviceModel || rawBody.device_model || 'Android Phone').toString().trim().slice(0, 110);
  const cleanPlatform = (rawBody.platform || 'android').toString().trim().toLowerCase();

  if (!fcmToken) {
    res.status(400).json({ error: 'fcmToken (or fcm_token) is required.' });
    return;
  }

  if (declaredUserId && declaredUserId.toLowerCase() !== verifiedUserId.toLowerCase()) {
    res.status(403).json({ error: 'Registration rejected: authenticated user ID does not match request user ID.' });
    return;
  }

  const nowIso = new Date().toISOString();

  let dbSuccess = false;
  let dbErrorMsg = '';

  if (supabaseAdmin) {
    try {
      const { error: upsertErr } = await supabaseAdmin.from('user_device_tokens').upsert({
        user_id: verifiedUserId,
        fcm_token: fcmToken,
        device_model: cleanModel,
        platform: cleanPlatform,
        is_active: true,
        last_seen_at: nowIso,
        updated_at: nowIso
      }, { onConflict: 'user_id,fcm_token' });

      if (!upsertErr) {
        dbSuccess = true;
      } else {
        dbErrorMsg = upsertErr.message;
      }
    } catch (e: any) {
      dbErrorMsg = e.message;
    }
  } else {
    try {
      const restResp = await fetch(`${supabaseUrl}/rest/v1/user_device_tokens?on_conflict=user_id,fcm_token`, {
        method: 'POST',
        headers: {
          apikey: supabaseAnonKey,
          Authorization: authHeader,
          'Content-Type': 'application/json',
          Prefer: 'resolution=merge-duplicates,return=representation'
        },
        body: JSON.stringify({
          user_id: verifiedUserId,
          fcm_token: fcmToken,
          device_model: cleanModel,
          platform: cleanPlatform,
          is_active: true,
          last_seen_at: nowIso,
          updated_at: nowIso
        })
      });
      if (restResp.ok) {
        dbSuccess = true;
      } else {
        dbErrorMsg = await restResp.text();
      }
    } catch (e: any) {
      dbErrorMsg = e.message;
    }
  }

  if (!dbSuccess) {
    console.error(`[PushRegister] DB write failed for user=${verifiedUserId}:`, dbErrorMsg);
    res.status(500).json({ error: `Database write failed: ${dbErrorMsg}` });
    return;
  }

  res.status(200).json({ success: true, registered: true, user_id: verifiedUserId });
});

// Push Dispatch Route (Authenticated; locks actor_id and enforces blocks)
app.post('/api/v1/push/send', requireAuth, async (req: Request, res: Response): Promise<void> => {
  const callerId = String((req as any).user?.id || '');
  const { recipientId, title, body, message, data } = req.body || {};
  const resolvedBody = String(body || message || '').trim();
  if (!recipientId || !UUID_RE.test(String(recipientId)) || !title || !resolvedBody) {
    res.status(400).json({ error: 'Valid UUID recipientId, title, and body are required.' });
    return;
  }

  try {
    if (supabaseAdmin && String(recipientId).toLowerCase() !== callerId.toLowerCase()) {
      const { data: blockRows } = await supabaseAdmin
        .from('blocks')
        .select('blocker_id')
        .or(`and(blocker_id.eq.${callerId},blocked_id.eq.${recipientId}),and(blocker_id.eq.${recipientId},blocked_id.eq.${callerId})`)
        .limit(1);
      if (blockRows && blockRows.length > 0) {
        res.status(200).json({ success: true, skipped: 'blocked', delivered: 0, failed: 0, recipientId });
        return;
      }
    }

    const tokenSet = new Set<string>();
    if (supabaseAdmin) {
      const { data: tokenRecords } = await supabaseAdmin
        .from('user_device_tokens')
        .select('fcm_token')
        .eq('user_id', recipientId)
        .eq('is_active', true);
      (tokenRecords || []).forEach((r: any) => {
        if (r.fcm_token) tokenSet.add(r.fcm_token);
      });
    }

    const safeData = { ...(data || {}), actor_id: callerId, recipient_id: recipientId };

    await relayRealtimeBroadcast(`vybe_user_push:${recipientId}`, {
      ...safeData,
      title,
      body: resolvedBody
    });

    const sanitizedUserTopic = `vybe_user_${String(recipientId).replace(/[^a-zA-Z0-9-_.~%]/g, '_')}`;
    const tokens = Array.from(tokenSet);
    const result = await dispatchFcmPush({
      tokens,
      topic: sanitizedUserTopic,
      title,
      body: resolvedBody,
      data: safeData,
      recipientId
    });

    res.status(200).json({
      success: true,
      delivered: result.successCount,
      failed: result.failureCount,
      recipientId
    });
  } catch (err: any) {
    res.status(500).json({ error: err.message });
  }
});

// Admin Broadcast Push Route (+ /api/v1/push/broadcast alias, strictly requireAdmin)
const handleAdminBroadcastPush = async (req: Request, res: Response): Promise<void> => {
  const adminUser = (req as any).user;
  const { title, body, message, destination, targetId } = req.body || {};
  const resolvedBody = String(body || message || '').trim();
  if (!title || !resolvedBody) {
    res.status(400).json({ error: 'Title and body are required.' });
    return;
  }

  try {
    const tokenSet = new Set<string>();
    if (supabaseAdmin) {
      const { data: tokenRecords } = await supabaseAdmin
        .from('user_device_tokens')
        .select('fcm_token, user_id')
        .eq('is_active', true);
      (tokenRecords || []).forEach((r: any) => {
        if (r.fcm_token) tokenSet.add(r.fcm_token);
      });
    }

    const eventKey = `bcast_${Date.now()}`;
    const audienceType = String(req.body?.audienceType || 'ALL_USERS').toUpperCase().trim();
    const targetUserId = req.body?.targetUserId || req.body?.target_user_id;
    const isTargeted = audienceType === 'TARGET_USER' && targetUserId && UUID_RE.test(String(targetUserId));
    const pushData: Record<string, string> = {
      type: 'ANNOUNCEMENT',
      channel: isTargeted ? 'targeted' : 'broadcast',
      destination: destination || 'NOTIFICATIONS',
      event_key: eventKey
    };
    if (targetId) pushData.target_id = targetId;

    // 1. Relay immediately over Supabase Realtime broadcast topic to all connected phones
    await relayRealtimeBroadcast(isTargeted ? `vybe_user_push:${targetUserId}` : 'vybe_global_broadcast', {
      ...pushData,
      ...(isTargeted ? { recipient_id: targetUserId } : {}),
      title,
      body: resolvedBody
    });

    // 2. Dispatch over FCM HTTP v1 (registered device tokens + topic)
    let tokens = Array.from(tokenSet);
    if (isTargeted && supabaseAdmin) {
      const { data: targetRows } = await supabaseAdmin
        .from('user_device_tokens')
        .select('fcm_token')
        .eq('user_id', targetUserId)
        .eq('is_active', true);
      tokens = (targetRows || []).map((r: any) => r.fcm_token).filter(Boolean);
    }
    const result = await dispatchFcmPush({
      tokens,
      topic: isTargeted ? `vybe_user_${String(targetUserId).replace(/[^a-zA-Z0-9-_.~%]/g, '_')}` : 'vybe_all_users',
      title,
      body: resolvedBody,
      data: pushData,
      channelId: isTargeted ? 'vybe_activity_high_v2' : 'vybe_broadcast_high_v2'
    });

    let campaign: any = null;
    if (supabaseAdmin) {
      try {
        const { data: campRow } = await supabaseAdmin.from('notification_campaigns').insert({
          created_by: adminUser?.id || null,
          creator_email: adminUser?.email || 'admin',
          title: String(title).slice(0, 200),
          message: resolvedBody,
          audience_type: ['ALL_USERS', 'TARGET_USER', 'ROLE_SEGMENT', 'VERIFIED_CREATORS', 'VIP_MEMBERS', 'BUSINESS_SHOPS'].includes(audienceType) ? audienceType : 'ALL_USERS',
          audience_filter: targetUserId ? { targetUserId } : {},
          destination: String(destination || 'NOTIFICATIONS'),
          target_id: targetId ? String(targetId) : null,
          targeted_count: tokens.length,
          delivered_count: result.successCount,
          failed_count: result.failureCount,
          status: 'SENT'
        }).select().single();
        campaign = campRow;
      } catch {}
    }

    await recordServerAuditLog({
      adminId: String(adminUser?.id || ''),
      adminEmail: String(adminUser?.email || 'admin'),
      action: isTargeted ? 'TARGETED_PUSH' : 'SYSTEM_BROADCAST',
      targetType: 'PLATFORM',
      targetId: isTargeted ? String(targetUserId) : 'ALL_USERS',
      details: { title, destination: destination || 'NOTIFICATIONS', eventKey, audienceType }
    });

    res.status(200).json({
      success: true,
      totalDevices: tokens.length,
      delivered: result.successCount,
      failed: result.failureCount,
      campaign
    });
  } catch (err: any) {
    res.status(500).json({ error: err.message });
  }
};

app.post('/api/v1/admin/broadcast-push', requireAdmin, requirePermission('SEND_BROADCAST_PUSH'), handleAdminBroadcastPush);
app.post('/api/v1/push/broadcast', requireAdmin, requirePermission('SEND_BROADCAST_PUSH'), handleAdminBroadcastPush);

app.get('/api/v1/admin/broadcast-history', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, campaigns: [] });
    return;
  }
  const { data } = await supabaseAdmin.from('notification_campaigns').select('*').order('created_at', { ascending: false }).limit(50);
  res.status(200).json({ success: true, campaigns: data || [] });
});

// Admin Push Stats & Device Health Route
app.get('/api/v1/admin/push-stats', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (req: Request, res: Response): Promise<void> => {
  try {
    let dbCount = 0;
    let dbDevices: any[] = [];
    if (supabaseAdmin) {
      const { count } = await supabaseAdmin
        .from('user_device_tokens')
        .select('*', { count: 'exact', head: true })
        .eq('is_active', true);
      dbCount = count || 0;

      const { data: recentDevices } = await supabaseAdmin
        .from('user_device_tokens')
        .select('device_model, platform, last_seen_at, is_active')
        .order('last_seen_at', { ascending: false })
        .limit(10);
      dbDevices = recentDevices || [];
    }

    const activeTokensCount = dbCount;
    const recentDevices = dbDevices;

    res.status(200).json({
      activeTokensCount,
      fcmConfigured: Boolean(getFirebaseServiceAccount()),
      realtimeConfigured: true,
      recentDevices,
      recentLogs: recentPushLogs
    });
  } catch (err: any) {
    res.status(500).json({ error: err.message });
  }
});

// Admin Official Badge Assignment & Revocation
app.post('/api/v1/admin/badges/assign', requireAdmin, requirePermission('GRANT_BADGES'), async (req: Request, res: Response): Promise<void> => {
  const adminUser = (req as any).user;
  const adminRole = String((req as any).adminRole || '');
  const { userId, badgeCategory, isGrant, vipExpiresAt, reason, requireAcceptance } = req.body || {};
  if (!userId || !UUID_RE.test(String(userId)) || !badgeCategory) {
    res.status(400).json({ error: 'Valid UUID userId and badgeCategory are required.' });
    return;
  }

  if (String(adminUser?.id || '').toLowerCase() === String(userId).toLowerCase()) {
    res.status(403).json({ error: 'Forbidden: Self-assignment or self-revocation of verification badges is strictly prohibited.' });
    return;
  }

  const categoryUpper = String(badgeCategory).toUpperCase();
  if (categoryUpper === 'WORKER' && !hasPermission(adminRole, 'GRANT_WORKER_BADGE')) {
    res.status(403).json({ error: 'Forbidden: Only Owner / Super Admin can assign or revoke WORKER badges.' });
    return;
  }

  const grantBool = isGrant !== false;
  const needsAccept = Boolean(requireAcceptance) && grantBool;

  const updates: Record<string, any> = {
    updated_at: new Date().toISOString()
  };

  let badgeLabel = 'VYBE Verified';
  if (categoryUpper === 'VERIFIED') {
    updates.is_verified = grantBool;
    updates.is_verified_public_figure = grantBool;
    updates.badge_type = grantBool ? 'VERIFIED' : null;
    badgeLabel = 'VYBE Verified (Blue Tick)';
  } else if (categoryUpper === 'VIP') {
    updates.is_vip = grantBool;
    updates.vip_expires_at = grantBool && vipExpiresAt ? vipExpiresAt : null;
    updates.badge_type = grantBool ? 'VIP' : null;
    badgeLabel = 'VYBE VIP (Gold Badge)';
  } else if (categoryUpper === 'WORKER') {
    updates.is_worker = grantBool;
    updates.badge_type = grantBool ? 'WORKER' : null;
    badgeLabel = 'VYBE Worker (Green Tick)';
  } else if (categoryUpper === 'SHOP') {
    updates.is_verified_business = grantBool;
    updates.badge_type = grantBool ? 'SHOP' : null;
    badgeLabel = 'VYBE Verified Shop (Gold Badge)';
  } else {
    res.status(400).json({ error: 'Invalid badgeCategory. Must be VERIFIED, VIP, WORKER, or SHOP.' });
    return;
  }

  updates.badge_approval_status = !grantBool ? 'NONE' : (needsAccept ? 'PENDING_ACCEPTANCE' : 'ACCEPTED');
  updates.badge_display_status = !grantBool ? 'ACCEPTED' : (needsAccept ? 'HIDDEN' : 'ACCEPTED');

  try {
    if (supabaseAdmin) {
      const { error } = await supabaseAdmin.from('profiles').update(updates).eq('id', userId);
      if (error) throw error;

      const eventKey = `badge_${categoryUpper}_${grantBool ? 'grant' : 'revoke'}_${Date.now()}`;
      await supabaseAdmin.from('notifications').insert({
        recipient_id: userId,
        actor_id: adminUser.id,
        type: 'BUSINESS_VERIFICATION_UPDATE',
        title: grantBool ? 'Official Badge Approved' : 'Official Badge Updated',
        message: grantBool
          ? (needsAccept
              ? `Your ${badgeLabel} has been approved! Open Badges & Verification in Settings to accept and display it.`
              : `You have been granted the official ${badgeLabel}. Manage visibility in Settings.`)
          : `Your ${badgeLabel} status was revoked.${reason ? ` Reason: ${reason}` : ''}`,
        target_id: userId,
        event_key: eventKey
      });

      await supabaseAdmin.from('admin_audit_logs').insert({
        admin_id: adminUser.id,
        admin_email: adminUser.email || 'admin',
        action: grantBool ? 'ASSIGN_BADGE' : 'REVOKE_BADGE',
        target_type: 'profiles',
        target_id: userId,
        details: { badgeCategory: categoryUpper, isGrant: grantBool, vipExpiresAt: vipExpiresAt || null, reason: reason || null }
      });
    }

    res.status(200).json({
      success: true,
      userId,
      badgeCategory: categoryUpper,
      isGrant: grantBool,
      badgeLabel
    });
  } catch (err: any) {
    res.status(500).json({ error: err.message });
  }
});

// Admin Verification Applications Queue
app.get('/api/v1/admin/verification-requests', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (req: Request, res: Response): Promise<void> => {
  try {
    if (!supabaseAdmin) {
      res.status(200).json({ requests: [] });
      return;
    }
    const { data: requests, error } = await supabaseAdmin
      .from('verification_requests')
      .select('*, profiles:user_id(id, username, display_name, avatar_url)')
      .order('created_at', { ascending: false })
      .limit(100);

    if (error) throw error;
    res.status(200).json({ requests: requests || [] });
  } catch (err: any) {
    res.status(500).json({ error: err.message });
  }
});

// Admin Review Verification Application
app.post('/api/v1/admin/verification-requests/:id/review', requireAdmin, requirePermission('MANAGE_VERIFICATIONS'), async (req: Request, res: Response): Promise<void> => {
  const adminUser = (req as any).user;
  const isSuper = Boolean((req as any).isSuperAdmin);
  const { id } = req.params;
  const { decision, notes } = req.body || {};

  if (!id || !UUID_RE.test(String(id))) {
    res.status(400).json({ error: 'Valid UUID verification request id is required.' });
    return;
  }

  const decisionUpper = String(decision || '').toUpperCase();
  if (!['APPROVED', 'REJECTED', 'MORE_INFO_REQUIRED'].includes(decisionUpper)) {
    res.status(400).json({ error: 'decision must be APPROVED, REJECTED, or MORE_INFO_REQUIRED.' });
    return;
  }

  try {
    if (!supabaseAdmin) {
      res.status(503).json({ error: 'Database service unavailable.' });
      return;
    }

    const { data: request, error: reqErr } = await supabaseAdmin
      .from('verification_requests')
      .select('*')
      .eq('id', id)
      .single();

    if (reqErr || !request) {
      res.status(404).json({ error: 'Verification request not found.' });
      return;
    }

    if (String(request.user_id).toLowerCase() === String(adminUser?.id || '').toLowerCase()) {
      res.status(403).json({ error: 'Forbidden: Self-review of verification applications is prohibited.' });
      return;
    }

    const reqType = String(request.request_type).toUpperCase();
    if (decisionUpper === 'APPROVED' && reqType.includes('WORKER') && !isSuper) {
      res.status(403).json({ error: 'Forbidden: Only Owner / Super Admin can approve WORKER verification requests.' });
      return;
    }

    const updatePayload: Record<string, any> = {
      status: decisionUpper,
      admin_notes: notes || null,
      reviewed_by: adminUser.id,
      reviewed_at: new Date().toISOString()
    };
    if (decisionUpper === 'REJECTED') {
      updatePayload.rejection_reason = notes || 'Application requirements not met.';
    }

    await supabaseAdmin.from('verification_requests').update(updatePayload).eq('id', id);

    if (decisionUpper === 'APPROVED') {
      const profileUpdates: Record<string, any> = {
        badge_display_status: 'ACCEPTED',
        badge_approval_status: 'ACCEPTED',
        updated_at: new Date().toISOString()
      };
      if (reqType.includes('WORKER')) {
        profileUpdates.is_worker = true;
        profileUpdates.badge_type = 'WORKER';
      } else if (reqType.includes('VIP')) {
        profileUpdates.is_vip = true;
        profileUpdates.badge_type = 'VIP';
      } else if (reqType.includes('SHOP') || reqType.includes('BUSINESS')) {
        profileUpdates.is_verified_business = true;
        profileUpdates.badge_type = 'SHOP';
      } else {
        profileUpdates.is_verified = true;
        profileUpdates.is_verified_public_figure = true;
        profileUpdates.badge_type = 'VERIFIED';
      }

      await supabaseAdmin.from('profiles').update(profileUpdates).eq('id', request.user_id);

      await supabaseAdmin.from('notifications').insert({
        recipient_id: request.user_id,
        actor_id: adminUser.id,
        type: 'BADGE_APPROVAL',
        title: '🎉 Verification Approved!',
        message: 'Your application for VYBE verification has been approved! Manage badge display in Settings.',
        target_id: request.user_id
      });
    } else {
      await supabaseAdmin.from('notifications').insert({
        recipient_id: request.user_id,
        actor_id: adminUser.id,
        type: 'VERIFICATION_UPDATE',
        title: 'Verification Update',
        message: decisionUpper === 'REJECTED'
          ? `Your verification application was not approved: ${notes || 'Requirements not met.'}`
          : `Additional information needed for verification: ${notes || 'Please update your details.'}`,
        target_id: id
      });
    }

    await supabaseAdmin.from('admin_audit_logs').insert({
      admin_id: adminUser.id,
      admin_email: adminUser.email || 'admin',
      action: `VERIFICATION_${decisionUpper}`,
      target_type: 'verification_requests',
      target_id: String(id),
      details: { userId: request.user_id, requestType: reqType, notes: notes || null }
    });

    res.status(200).json({ success: true, id, status: decisionUpper });
  } catch (err: any) {
    res.status(500).json({ error: err.message });
  }
});

// User Verification Application Submission (Authenticated caller only)
app.post('/api/v1/user/verification/apply', requireAuth, async (req: Request, res: Response): Promise<void> => {
  const callerId = String((req as any).user?.id || '');
  const { userId, requestType, fullName, category, identityUrl, supportingLinks } = req.body || {};
  if (!fullName || !category) {
    res.status(400).json({ error: 'fullName and category are required.' });
    return;
  }
  if (userId && String(userId).toLowerCase() !== callerId.toLowerCase()) {
    res.status(403).json({ error: 'Forbidden: Cannot submit verification application for another user.' });
    return;
  }

  try {
    if (!supabaseAdmin) {
      res.status(503).json({ error: 'Database service unavailable.' });
      return;
    }
    const { data, error } = await supabaseAdmin.from('verification_requests').insert({
      user_id: callerId,
      request_type: requestType || 'VERIFIED',
      full_name: fullName,
      category,
      identity_document_url: identityUrl || null,
      supporting_links: supportingLinks || [],
      status: 'PENDING'
    }).select().single();

    if (error) throw error;
    res.status(200).json({ success: true, request: data });
  } catch (err: any) {
    res.status(500).json({ error: err.message });
  }
});

// User Badge Display Status Toggle (Accept, Decline, Hide — caller own profile only)
app.post('/api/v1/user/verification/badge-display', requireAuth, async (req: Request, res: Response): Promise<void> => {
  const callerId = String((req as any).user?.id || '');
  const { userId, displayStatus } = req.body || {};
  const statusUpper = String(displayStatus || '').toUpperCase();
  if (!['ACCEPTED', 'DECLINED', 'HIDDEN'].includes(statusUpper)) {
    res.status(400).json({ error: 'displayStatus must be ACCEPTED, DECLINED, or HIDDEN.' });
    return;
  }
  if (userId && String(userId).toLowerCase() !== callerId.toLowerCase()) {
    res.status(403).json({ error: 'Forbidden: Cannot modify badge display preferences for another user.' });
    return;
  }

  try {
    if (!supabaseAdmin) {
      res.status(503).json({ error: 'Database service unavailable.' });
      return;
    }
    const { error } = await supabaseAdmin
      .from('profiles')
      .update({ badge_display_status: statusUpper, updated_at: new Date().toISOString() })
      .eq('id', callerId);
    if (error) throw error;
    res.status(200).json({ success: true, userId: callerId, displayStatus: statusUpper });
  } catch (err: any) {
    res.status(500).json({ error: err.message });
  }
});

// Live Platform Config (Stateless Supabase public.platform_config with defaults fallback)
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

async function getPlatformConfigState() {
  if (supabaseAdmin) {
    try {
      const { data } = await supabaseAdmin.from('platform_config').select('*').eq('id', 1).maybeSingle();
      if (data) {
        return {
          featureFlags: { ...DEFAULT_FEATURE_FLAGS, ...(data.feature_flags || {}) },
          config: {
            maintenanceMode: Boolean(data.maintenance_mode),
            maintenanceMessage: data.maintenance_message || DEFAULT_PLATFORM_CONFIG.maintenanceMessage,
            announcementBanner: data.announcement_banner || DEFAULT_PLATFORM_CONFIG.announcementBanner,
            announcementActive: Boolean(data.announcement_active),
            announcementLink: data.announcement_link || '',
            communityGuidelinesUrl: data.community_guidelines_url || DEFAULT_PLATFORM_CONFIG.communityGuidelinesUrl,
            minAndroidVersionCode: Number(data.min_android_version_code || 1),
            latestAndroidVersionCode: Number(data.latest_android_version_code || 1),
            forceUpdateUrl: data.force_update_url || '',
            registrationMode: String(data.registration_mode || 'OPEN').toUpperCase(),
            safetyLimits: { ...DEFAULT_SAFETY_LIMITS, ...(data.safety_limits || {}) }
          }
        };
      }
    } catch {}
  }
  return {
    featureFlags: { ...DEFAULT_FEATURE_FLAGS },
    config: { ...DEFAULT_PLATFORM_CONFIG, safetyLimits: { ...DEFAULT_SAFETY_LIMITS } }
  };
}

// Public Platform Config & Active Music Catalog (Live Supabase public.audio_tracks)
app.get('/api/v1/platform-config', async (_req: Request, res: Response): Promise<void> => {
  const state = await getPlatformConfigState();
  res.status(200).json({ success: true, config: state.config, featureFlags: state.featureFlags });
});

app.get('/api/v1/music/catalog', async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, tracks: [] });
    return;
  }
  try {
    const { data, error } = await supabaseAdmin
      .from('audio_tracks')
      .select('id,title,artist,album,genre,duration_sec,stream_url,cover_url,is_active,created_at')
      .eq('is_active', true)
      .order('created_at', { ascending: false })
      .limit(200);
    if (error) {
      res.status(200).json({ success: true, tracks: [] });
      return;
    }
    res.status(200).json({ success: true, tracks: data || [] });
  } catch {
    res.status(200).json({ success: true, tracks: [] });
  }
});

app.get('/api/v1/music/tracks/:trackId', async (req: Request, res: Response): Promise<void> => {
  const trackId = String(req.params.trackId || '').trim();
  if (!supabaseAdmin || !UUID_RE.test(trackId)) {
    res.status(404).json({ error: 'Track not found.' });
    return;
  }
  const { data } = await supabaseAdmin
    .from('audio_tracks')
    .select('id,title,artist,album,genre,duration_sec,stream_url,cover_url,is_active,created_at')
    .eq('id', trackId)
    .maybeSingle();
  if (!data) {
    res.status(404).json({ error: 'Track not found.' });
    return;
  }
  res.status(200).json({ success: true, track: data });
});

// Live ICE (STUN/TURN) Configuration Route for WebRTC & Android Call Engine
app.get('/api/v1/calls/ice-servers', requireAuth, (_req: Request, res: Response): void => {
  const stunUrl = (process.env.STUN_SERVER_URL || 'stun:stun.l.google.com:19302').trim();
  const iceServers: Array<{ urls: string | string[]; username?: string; credential?: string }> = [
    { urls: [stunUrl, 'stun:stun1.l.google.com:19302'] }
  ];
  const turnUrl = (process.env.TURN_SERVER_URL || '').trim();
  const turnUser = (process.env.TURN_USERNAME || '').trim();
  const turnCred = (process.env.TURN_CREDENTIAL || '').trim();
  if (
    turnUrl &&
    !turnUrl.includes('turn.example.com') &&
    turnUser &&
    !turnUser.startsWith('placeholder_') &&
    turnCred &&
    !turnCred.startsWith('placeholder_')
  ) {
    iceServers.push({ urls: turnUrl, username: turnUser, credential: turnCred });
  }
  res.status(200).json({
    success: true,
    iceServers,
    turnConfigured: iceServers.length > 1
  });
});

// VYBE 2.0 Admin Identity & Session Validation Routes
app.get('/api/v1/admin/session', requireAdmin, (req: Request, res: Response): void => {
  const user = (req as any).user;
  const adminRole = String((req as any).adminRole || 'MODERATOR').toUpperCase();
  const isSuperAdmin = Boolean((req as any).isSuperAdmin);
  res.status(200).json({
    valid: true,
    userId: user?.id,
    email: user?.email || 'admin',
    role: adminRole,
    isOwner: isSuperAdmin,
    isSuperAdmin,
    permissions: (req as any).adminPermissions || getCapabilitiesForRole(adminRole)
  });
});

app.get('/api/v1/admin/me', requireAdmin, (req: Request, res: Response): void => {
  const user = (req as any).user;
  const adminRole = String((req as any).adminRole || 'MODERATOR').toUpperCase();
  const isSuperAdmin = Boolean((req as any).isSuperAdmin);
  res.status(200).json({
    success: true,
    userId: user?.id,
    email: user?.email || 'admin',
    role: adminRole,
    isOwner: isSuperAdmin,
    isSuperAdmin,
    permissions: (req as any).adminPermissions || getCapabilitiesForRole(adminRole)
  });
});

app.get('/api/v1/admin/overview-stats', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (req: Request, res: Response): Promise<void> => {
  const adminRole = String((req as any).adminRole || 'MODERATOR').toUpperCase();
  const isSuperAdmin = Boolean((req as any).isSuperAdmin);
  const permissions = (req as any).adminPermissions || getCapabilitiesForRole(adminRole);
  if (supabaseAdmin) {
    try {
      const { data: metrics, error } = await supabaseAdmin.rpc('get_admin_dashboard_metrics');
      if (!error && metrics && typeof metrics === 'object') {
        res.status(200).json({
          success: true,
          adminRole,
          isOwner: isSuperAdmin,
          isSuperAdmin,
          permissions,
          stats: {
            ...metrics,
            push: { activeDevices: (metrics as any).push?.activeDevices || 0, recentPushes: recentPushLogs.length },
            systemHealth: {
              supabase: { status: 'HEALTHY', url: supabaseUrl },
              fcm: { status: getFirebaseServiceAccount() ? 'CONFIGURED' : 'STANDBY', registeredDevices: (metrics as any).push?.activeDevices || 0 },
              realtime: { status: 'LIVE', channel: 'vybe_broadcast_high_v2' }
            }
          }
        });
        return;
      }
    } catch {}
  }
  res.status(200).json({
    success: true,
    adminRole,
    isOwner: isSuperAdmin,
    isSuperAdmin,
    permissions,
    stats: {
      users: { total: 0, dau: 0, wau: 0, mau: 0, newToday: 0, newWeek: 0, banned: 0, suspended: 0, verified: 0, vip: 0, official: 0 },
      content: { totalPosts: 0, unfiltered: 0, standardPosts: 0, stories: 0, totalLikes: 0, totalComments: 0, totalSaves: 0, totalShares: 0 },
      moderation: { totalReports: 0, pendingReports: 0, verificationPending: 0, circleReportsOpen: 0, opportunityReportsOpen: 0, openTickets: 0, pendingAppeals: 0, businessPending: 0 },
      ecosystem: { circles: 0, circlePosts: 0, growthPrograms: 0, projects: 0, opportunities: 0, applications: 0, audioTracks: 0 },
      push: { activeDevices: 0, recentPushes: recentPushLogs.length }
    }
  });
});

app.get('/api/v1/admin/analytics/timeseries', requireAdmin, requirePermission('VIEW_ANALYTICS'), async (req: Request, res: Response): Promise<void> => {
  const days = Math.max(3, Math.min(90, Number(req.query.days) || 14));
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, days, series: [] });
    return;
  }
  const { data } = await supabaseAdmin.rpc('get_admin_analytics_timeseries', { p_days: days });
  res.status(200).json({ success: true, days: (data as any)?.days || days, series: Array.isArray((data as any)?.series) ? (data as any).series : [] });
});

app.get('/api/v1/admin/users', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, users: [], total: 0 });
    return;
  }
  const { data, error } = await supabaseAdmin
    .from('profiles')
    .select('id,username,display_name,avatar_url,role,is_verified,is_vip,vip_expires_at,is_worker,is_verified_business,is_banned,is_suspended,suspended_until,followers_count,posts_count,last_seen_at,created_at')
    .order('created_at', { ascending: false })
    .limit(200);
  if (error) {
    res.status(500).json({ error: error.message });
    return;
  }
  const users = (data || []).map((u: any) => ({
    ...u,
    badge_type: u.is_worker ? 'OFFICIAL' : u.is_vip ? 'VIP' : u.is_verified ? 'VERIFIED' : u.is_verified_business ? 'SHOP' : null
  }));
  res.status(200).json({ success: true, users, total: users.length });
});

app.get('/api/v1/admin/user-history', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (req: Request, res: Response): Promise<void> => {
  const userId = String(req.query.userId || '').trim();
  if (!UUID_RE.test(userId)) {
    res.status(400).json({ error: 'Valid UUID userId query param required.' });
    return;
  }
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, userId, moderationActions: [], appeals: [], tickets: [], reportsAgainst: [] });
    return;
  }
  const [mod, appRes, tkt, rep] = await Promise.all([
    supabaseAdmin.from('user_moderation_actions').select('*').eq('user_id', userId).order('created_at', { ascending: false }).limit(30),
    supabaseAdmin.from('moderation_appeals').select('*').eq('user_id', userId).order('created_at', { ascending: false }).limit(20),
    supabaseAdmin.from('support_tickets').select('*').eq('user_id', userId).order('created_at', { ascending: false }).limit(20),
    supabaseAdmin.from('reports').select('*').eq('target_id', userId).order('created_at', { ascending: false }).limit(20)
  ]);
  res.status(200).json({
    success: true,
    userId,
    moderationActions: mod.data || [],
    appeals: appRes.data || [],
    tickets: tkt.data || [],
    reportsAgainst: rep.data || []
  });
});

app.post('/api/v1/admin/user-status', requireAdmin, async (req: Request, res: Response): Promise<void> => {
  const adminUser = (req as any).user;
  const adminRole = String((req as any).adminRole || '');
  const { userId, action, reason, durationHours = 24 } = req.body || {};
  const act = String(action || '').toUpperCase().trim();
  if (!userId || !UUID_RE.test(String(userId)) || !['SUSPEND', 'BAN', 'UNBAN', 'WARN', 'RESTRICT', 'RESTORE'].includes(act)) {
    res.status(400).json({ error: 'Valid UUID userId and action required.' });
    return;
  }
  if (String(adminUser?.id || '').toLowerCase() === String(userId).toLowerCase()) {
    res.status(403).json({ error: 'Security Policy: Administrators cannot moderate their own account.' });
    return;
  }
  const requiredPerm = (act === 'BAN' || act === 'UNBAN') ? 'BAN_USERS' : 'SUSPEND_USERS';
  if (!hasPermission(adminRole, requiredPerm)) {
    res.status(403).json({ error: `Forbidden: Missing ${requiredPerm} permission.` });
    return;
  }
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const safeHours = Math.max(1, Math.min(8760, Number(durationHours) || 24));
  const safeReason = String(reason || '').trim();
  const patch: Record<string, any> = {};
  let expiresAtIso: string | null = null;
  if (act === 'SUSPEND') {
    expiresAtIso = new Date(Date.now() + safeHours * 3600 * 1000).toISOString();
    patch.is_suspended = true;
    patch.suspension_reason = safeReason || `${safeHours}h enforcement`;
    patch.suspended_until = expiresAtIso;
  } else if (act === 'BAN') {
    patch.is_banned = true;
    patch.ban_reason = safeReason || 'Admin account termination';
  } else if (act === 'RESTORE' || act === 'UNBAN') {
    patch.is_banned = false;
    patch.is_suspended = false;
    patch.ban_reason = null;
    patch.suspension_reason = null;
    patch.suspended_until = null;
  }
  if (Object.keys(patch).length > 0) {
    const { error } = await supabaseAdmin.from('profiles').update(patch).eq('id', userId);
    if (error) {
      res.status(500).json({ error: error.message });
      return;
    }
  }
  await supabaseAdmin.from('user_moderation_actions').insert({
    user_id: userId,
    action_type: (act === 'RESTORE' || act === 'UNBAN') ? 'UNBAN' : act,
    reason: safeReason || `Admin action: ${act}`,
    duration_hours: (act === 'SUSPEND' || act === 'RESTRICT') ? safeHours : null,
    expires_at: expiresAtIso,
    is_active: act !== 'RESTORE' && act !== 'UNBAN',
    created_by: adminUser.id
  });
  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: `USER_${act}`,
    targetType: 'profiles',
    targetId: String(userId),
    details: { reason: safeReason || null, durationHours: safeHours }
  });
  res.status(200).json({ success: true, userId, action: act });
});

app.post('/api/v1/admin/assign-badge', requireAdmin, requirePermission('GRANT_BADGES'), async (req: Request, res: Response): Promise<void> => {
  const adminUser = (req as any).user;
  const adminRole = String((req as any).adminRole || '');
  const { userId, badgeType, badge, value, enabled, vipExpiresAt, reason } = req.body || {};
  const rawBadge = badgeType || badge;
  const isGrant = value !== undefined ? Boolean(value) : Boolean(enabled);
  if (!userId || !UUID_RE.test(String(userId)) || !rawBadge) {
    res.status(400).json({ error: 'Valid UUID userId and badgeType required.' });
    return;
  }
  if (String(adminUser?.id || '').toLowerCase() === String(userId).toLowerCase()) {
    res.status(403).json({ error: 'Forbidden: Self-assignment or self-revocation of badges is prohibited.' });
    return;
  }
  const map: Record<string, string> = {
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
  const cat = map[String(rawBadge).toUpperCase().trim()];
  if (!cat) {
    res.status(400).json({ error: 'Unsupported badge value.' });
    return;
  }
  if (cat === 'WORKER' && !hasPermission(adminRole, 'GRANT_WORKER_BADGE')) {
    res.status(403).json({ error: 'Forbidden: Missing GRANT_WORKER_BADGE permission.' });
    return;
  }
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const { error } = await supabaseAdmin.rpc('admin_assign_badge', {
    p_target_user_id: userId,
    p_badge_category: cat,
    p_is_grant: isGrant,
    p_admin_id: adminUser.id,
    p_vip_expires_at: typeof vipExpiresAt === 'string' && vipExpiresAt ? vipExpiresAt : null,
    p_reason: reason ? String(reason) : `Command Center ${isGrant ? 'grant' : 'revoke'}`,
    p_require_acceptance: false,
    p_worker_mandatory: cat === 'WORKER'
  });
  if (error) {
    res.status(400).json({ error: error.message });
    return;
  }
  res.status(200).json({ success: true, userId, badgeType: rawBadge, value: isGrant });
});

app.get('/api/v1/admin/staff', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, staff: [], total: 0 });
    return;
  }
  const { data } = await supabaseAdmin
    .from('admin_users')
    .select('user_id,email,role,is_active,created_at,profiles:user_id(id,username,display_name,avatar_url)')
    .eq('is_active', true)
    .order('created_at', { ascending: false })
    .limit(200);
  const staff = (data || []).map((r: any) => {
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
  res.status(200).json({ success: true, staff, total: staff.length });
});

app.post('/api/v1/admin/set-role', requireAdmin, requirePermission('MANAGE_STAFF'), async (req: Request, res: Response): Promise<void> => {
  const adminUser = (req as any).user;
  const userId = req.body?.userId || req.body?.targetUserId;
  const { role, email, username } = req.body || {};
  if (!userId || !UUID_RE.test(String(userId)) || !role) {
    res.status(400).json({ error: 'Valid UUID userId and role are required.' });
    return;
  }
  if (String(adminUser?.id || '').toLowerCase() === String(userId).toLowerCase()) {
    res.status(403).json({ error: 'Security Policy: Administrators cannot modify their own platform role.' });
    return;
  }
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }

  const reqRole = String(role).toUpperCase().trim();
  const ROLE_MAP: Record<string, { profileRole: string; subRole: string | null }> = {
    OWNER_ADMIN: { profileRole: 'ADMIN', subRole: 'OWNER_ADMIN' },
    SUPER_ADMIN: { profileRole: 'ADMIN', subRole: 'OWNER_ADMIN' },
    ADMIN: { profileRole: 'ADMIN', subRole: 'MODERATOR' },
    MODERATOR: { profileRole: 'MODERATOR', subRole: 'MODERATOR' },
    SUPPORT_ADMIN: { profileRole: 'MODERATOR', subRole: 'SUPPORT_ADMIN' },
    ANALYST: { profileRole: 'MODERATOR', subRole: 'ANALYST' },
    USER: { profileRole: 'USER', subRole: null }
  };
  const mapped = ROLE_MAP[reqRole] || { profileRole: 'USER', subRole: null };

  const { error: pErr } = await supabaseAdmin.from('profiles').update({ role: mapped.profileRole }).eq('id', userId);
  if (pErr) {
    res.status(500).json({ error: 'Failed updating user role in Supabase.' });
    return;
  }

  const resolvedEmail = String(email || `${String(username || userId).replace(/[^a-zA-Z0-9._-]/g, '_')}@vybe.local`).toLowerCase();
  if (mapped.subRole) {
    await supabaseAdmin.from('admin_users').upsert({
      user_id: userId,
      email: resolvedEmail,
      role: mapped.subRole,
      is_active: true,
      assigned_by: adminUser.id,
      updated_at: new Date().toISOString()
    }, { onConflict: 'user_id' });
  } else {
    await supabaseAdmin.from('admin_users').update({ is_active: false, updated_at: new Date().toISOString() }).eq('user_id', userId);
  }

  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: 'UPDATE_ROLE',
    targetType: 'profiles',
    targetId: String(userId),
    details: { requestedRole: reqRole, profileRole: mapped.profileRole, adminSubRole: mapped.subRole }
  });

  res.status(200).json({ success: true, userId, role: mapped.subRole || mapped.profileRole });
});

app.get('/api/v1/admin/content', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, posts: [], total: 0 });
    return;
  }
  const { data, error } = await supabaseAdmin
    .from('posts')
    .select('id,author_id,caption,media_type,is_vybes_reel,is_unfiltered,is_archived,likes_count,comments_count,created_at,profiles:author_id(username,display_name,avatar_url),post_media(id,media_url,media_type,display_order)')
    .order('created_at', { ascending: false })
    .limit(80);
  if (error) {
    res.status(500).json({ error: error.message });
    return;
  }
  const posts = (data || []).map((p: any) => {
    const authorObj = p.profiles || {};
    const isHidden = Boolean(p.is_archived);
    const mediaRows = Array.isArray(p.post_media)
      ? [...p.post_media].sort((a: any, b: any) => Number(a?.display_order || 0) - Number(b?.display_order || 0))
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
  res.status(200).json({ success: true, posts, total: posts.length });
});

app.post('/api/v1/admin/content-action', requireAdmin, requirePermission('MODERATE_CONTENT'), async (req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const adminUser = (req as any).user;
  const targetId = req.body?.postId || req.body?.contentId;
  const action = String(req.body?.action || '').toUpperCase().trim();
  if (!targetId || !UUID_RE.test(String(targetId))) {
    res.status(400).json({ error: 'Valid UUID postId required.' });
    return;
  }
  if (action === 'DELETE' || action === 'REMOVE') {
    await supabaseAdmin.from('posts').delete().eq('id', targetId);
  } else if (action === 'ARCHIVE' || action === 'HIDE') {
    await supabaseAdmin.from('posts').update({ is_archived: true }).eq('id', targetId);
  } else if (action === 'RESTORE' || action === 'SHOW') {
    await supabaseAdmin.from('posts').update({ is_archived: false }).eq('id', targetId);
  } else {
    res.status(400).json({ error: 'Unsupported content moderation action.' });
    return;
  }
  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: `POST_${action}`,
    targetType: 'posts',
    targetId: String(targetId)
  });
  res.status(200).json({ success: true, postId: targetId, action });
});

app.get('/api/v1/admin/reports', requireAdmin, requirePermission('VIEW_REPORTS'), async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, reports: [] });
    return;
  }
  const { data } = await supabaseAdmin
    .from('reports')
    .select('id,reporter_id,target_type,target_id,category,reason,details,evidence_urls,status,admin_notes,resolution_action,reviewed_by,reviewed_at,created_at,reporter:reporter_id(id,username,display_name)')
    .order('created_at', { ascending: false })
    .limit(120);
  res.status(200).json({ success: true, reports: data || [] });
});

app.post('/api/v1/admin/report-action', requireAdmin, requirePermission('RESOLVE_REPORTS'), async (req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const adminUser = (req as any).user;
  const { reportId, action, notes, resolutionAction } = req.body || {};
  if (!reportId || !UUID_RE.test(String(reportId))) {
    res.status(400).json({ error: 'Valid UUID reportId is required.' });
    return;
  }
  const STATUS_MAP: Record<string, string> = {
    OPEN: 'SUBMITTED',
    SUBMITTED: 'SUBMITTED',
    UNDER_REVIEW: 'UNDER_REVIEW',
    INVESTIGATE: 'UNDER_REVIEW',
    INVESTIGATING: 'UNDER_REVIEW',
    ACTION_TAKEN: 'ACTION_TAKEN',
    TAKE_ACTION: 'ACTION_TAKEN',
    RESOLVE: 'RESOLVED',
    RESOLVED: 'RESOLVED',
    APPROVE: 'RESOLVED',
    DISMISS: 'REJECTED',
    DISMISSED: 'REJECTED',
    REJECT: 'REJECTED',
    REJECTED: 'REJECTED'
  };
  const mapped = STATUS_MAP[String(action || '').toUpperCase().trim()];
  if (!mapped) {
    res.status(400).json({ error: 'Unsupported report status/action.' });
    return;
  }
  const { error } = await supabaseAdmin.from('reports').update({
    status: mapped,
    admin_notes: notes ? String(notes).slice(0, 1000) : null,
    resolution_action: resolutionAction ? String(resolutionAction).slice(0, 64) : null,
    reviewed_by: adminUser?.id || null,
    reviewed_at: new Date().toISOString()
  }).eq('id', reportId);
  if (error) {
    res.status(500).json({ error: error.message });
    return;
  }
  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: `REPORT_${mapped}`,
    targetType: 'reports',
    targetId: String(reportId),
    details: { status: mapped, notes: notes || null, resolutionAction: resolutionAction || null }
  });
  res.status(200).json({ success: true, reportId, status: mapped });
});

app.post('/api/v1/admin/verification-requests/review', requireAdmin, requirePermission('MANAGE_VERIFICATIONS'), async (req: Request, res: Response): Promise<void> => {
  const adminUser = (req as any).user;
  const requestId = req.body?.requestId || req.body?.id;
  const decision = String(req.body?.decision || '').toUpperCase().trim();
  if (!requestId || !UUID_RE.test(String(requestId)) || !['APPROVED', 'REJECTED', 'MORE_INFO_REQUIRED'].includes(decision)) {
    res.status(400).json({ error: 'Valid UUID requestId and decision required.' });
    return;
  }
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const { data, error } = await supabaseAdmin.rpc('admin_review_verification_request', {
    p_request_id: requestId,
    p_decision: decision,
    p_notes: req.body?.notes ? String(req.body.notes) : null,
    p_admin_id: adminUser.id,
    p_vip_expires_at: req.body?.vipExpiresAt || null
  });
  if (error) {
    res.status(400).json({ error: error.message });
    return;
  }
  res.status(200).json({ success: true, requestId, decision, result: data });
});

app.get('/api/v1/admin/business-applications', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, businesses: [] });
    return;
  }
  const { data } = await supabaseAdmin
    .from('business_profiles')
    .select('id,owner_id,business_name,category,gstin_or_registration_number,description,city,full_address,contact_phone,contact_email,verification_status,verification_notes,approved_at,created_at,owner:owner_id(id,username,display_name,avatar_url)')
    .order('created_at', { ascending: false })
    .limit(100);
  res.status(200).json({ success: true, businesses: data || [] });
});

app.post('/api/v1/admin/business-applications/review', requireAdmin, requirePermission('MANAGE_BUSINESSES'), async (req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const businessId = req.body?.businessId || req.body?.id;
  const status = String(req.body?.status || req.body?.decision || '').toUpperCase().trim();
  if (!businessId || !UUID_RE.test(String(businessId)) || !['APPROVED', 'REJECTED', 'MORE_INFO_REQUIRED', 'UNDER_REVIEW'].includes(status)) {
    res.status(400).json({ error: 'Valid UUID businessId and status required.' });
    return;
  }
  const { data, error } = await supabaseAdmin.rpc('admin_review_business_application', {
    p_business_id: businessId,
    p_status: status,
    p_notes: req.body?.notes ? String(req.body.notes) : null
  });
  if (error) {
    res.status(400).json({ error: error.message });
    return;
  }
  res.status(200).json({ success: true, businessId, status, result: data });
});

app.get('/api/v1/admin/support-tickets', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, tickets: [] });
    return;
  }
  const { data } = await supabaseAdmin
    .from('support_tickets')
    .select('id,user_id,category,priority,subject,description,status,assigned_to,resolution_notes,created_at,updated_at,resolved_at,user:user_id(id,username,display_name,avatar_url),messages:support_ticket_messages(id,sender_id,is_staff_reply,message,created_at)')
    .order('created_at', { ascending: false })
    .limit(100);
  res.status(200).json({ success: true, tickets: data || [] });
});

app.post('/api/v1/admin/support-tickets/update', requireAdmin, requirePermission('MANAGE_SUPPORT_TICKETS'), async (req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const adminUser = (req as any).user;
  const { ticketId, status, priority, assignedTo, resolutionNotes } = req.body || {};
  if (!ticketId || !UUID_RE.test(String(ticketId))) {
    res.status(400).json({ error: 'Valid UUID ticketId required.' });
    return;
  }
  const patch: Record<string, any> = { updated_at: new Date().toISOString() };
  if (status) {
    const st = String(status).toUpperCase().trim();
    patch.status = st;
    if (st === 'RESOLVED' || st === 'CLOSED') patch.resolved_at = new Date().toISOString();
  }
  if (priority) patch.priority = String(priority).toUpperCase().trim();
  if (assignedTo !== undefined) patch.assigned_to = assignedTo && UUID_RE.test(String(assignedTo)) ? assignedTo : null;
  if (resolutionNotes !== undefined) patch.resolution_notes = String(resolutionNotes || '');
  const { error } = await supabaseAdmin.from('support_tickets').update(patch).eq('id', ticketId);
  if (error) {
    res.status(500).json({ error: error.message });
    return;
  }
  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: `TICKET_UPDATE_${patch.status || 'UPDATED'}`,
    targetType: 'support_tickets',
    targetId: String(ticketId),
    details: patch
  });
  res.status(200).json({ success: true, ticketId, patch });
});

app.post('/api/v1/admin/support-tickets/reply', requireAdmin, requirePermission('MANAGE_SUPPORT_TICKETS'), async (req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const adminUser = (req as any).user;
  const { ticketId, message, nextStatus } = req.body || {};
  if (!ticketId || !UUID_RE.test(String(ticketId)) || !String(message || '').trim()) {
    res.status(400).json({ error: 'Valid UUID ticketId and non-empty message required.' });
    return;
  }
  const { data: reply, error } = await supabaseAdmin.from('support_ticket_messages').insert({
    ticket_id: ticketId,
    sender_id: adminUser.id,
    is_staff_reply: true,
    message: String(message).trim()
  }).select().single();
  if (error) {
    res.status(500).json({ error: error.message });
    return;
  }
  await supabaseAdmin.from('support_tickets').update({
    status: nextStatus ? String(nextStatus).toUpperCase().trim() : 'WAITING_USER',
    assigned_to: adminUser.id,
    updated_at: new Date().toISOString()
  }).eq('id', ticketId);
  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: 'TICKET_STAFF_REPLY',
    targetType: 'support_tickets',
    targetId: String(ticketId)
  });
  res.status(200).json({ success: true, reply });
});

app.get('/api/v1/admin/appeals', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, appeals: [] });
    return;
  }
  const { data } = await supabaseAdmin
    .from('moderation_appeals')
    .select('id,user_id,target_type,target_id,reason,evidence_url,status,decision_notes,reviewed_by,reviewed_at,created_at,updated_at,user:user_id(id,username,display_name,avatar_url,is_banned,is_suspended)')
    .order('created_at', { ascending: false })
    .limit(100);
  res.status(200).json({ success: true, appeals: data || [] });
});

app.post('/api/v1/admin/appeals/review', requireAdmin, requirePermission('REVIEW_APPEALS'), async (req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const appealId = req.body?.appealId || req.body?.id;
  const decision = String(req.body?.decision || '').toUpperCase().trim();
  if (!appealId || !UUID_RE.test(String(appealId)) || !['UNDER_REVIEW', 'APPROVED', 'REJECTED'].includes(decision)) {
    res.status(400).json({ error: 'Valid UUID appealId and decision required.' });
    return;
  }
  const { data, error } = await supabaseAdmin.rpc('admin_review_appeal', {
    p_appeal_id: appealId,
    p_decision: decision,
    p_notes: req.body?.notes ? String(req.body.notes) : null
  });
  if (error) {
    res.status(400).json({ error: error.message });
    return;
  }
  res.status(200).json({ success: true, appealId, decision, result: data });
});

app.get('/api/v1/admin/circles', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, circles: [], reports: [] });
    return;
  }
  const [{ data: circles }, { data: reports }] = await Promise.all([
    supabaseAdmin
      .from('communities')
      .select('id,name,description,category,join_mode,members_count,is_verified,created_at,creator:creator_id(id,username,display_name)')
      .order('created_at', { ascending: false })
      .limit(100),
    supabaseAdmin
      .from('community_reports')
      .select('id,community_id,reporter_id,reason,status,created_at')
      .order('created_at', { ascending: false })
      .limit(50)
  ]);
  res.status(200).json({ success: true, circles: circles || [], reports: reports || [] });
});

app.post('/api/v1/admin/circles/moderate', requireAdmin, requirePermission('MODERATE_CIRCLES'), async (req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const adminUser = (req as any).user;
  const { communityId, reportId, action } = req.body || {};
  const act = String(action || '').toUpperCase();
  if ((act === 'RESOLVE_REPORT' || act === 'DISMISS_REPORT') && reportId && UUID_RE.test(String(reportId))) {
    const nextSt = act === 'DISMISS_REPORT' ? 'DISMISSED' : 'RESOLVED';
    await supabaseAdmin.from('community_reports').update({ status: nextSt }).eq('id', reportId);
    await recordServerAuditLog({
      adminId: String(adminUser?.id || ''),
      adminEmail: String(adminUser?.email || 'admin'),
      action: `CIRCLE_REPORT_${nextSt}`,
      targetType: 'community_reports',
      targetId: String(reportId)
    });
    res.status(200).json({ success: true });
    return;
  }
  if (!communityId || !UUID_RE.test(String(communityId))) {
    res.status(400).json({ error: 'Valid UUID communityId is required.' });
    return;
  }
  if (act === 'DELETE') {
    await supabaseAdmin.from('communities').delete().eq('id', communityId);
  } else if (act === 'VERIFY' || act === 'UNVERIFY') {
    await supabaseAdmin.from('communities').update({ is_verified: act === 'VERIFY' }).eq('id', communityId);
  } else {
    res.status(400).json({ error: 'Unsupported action.' });
    return;
  }
  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: `CIRCLE_${act}`,
    targetType: 'communities',
    targetId: String(communityId)
  });
  res.status(200).json({ success: true });
});

app.get('/api/v1/admin/grow', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, programs: [], projects: [], opportunities: [], opportunityReports: [] });
    return;
  }
  const [prog, proj, opp, oppRep] = await Promise.all([
    supabaseAdmin.from('growth_programs').select('id,owner_id,title,description,category,duration_days,enrollment_mode,is_published,members_count,created_at').order('created_at', { ascending: false }).limit(80),
    supabaseAdmin.from('projects').select('id,owner_id,title,summary,category,stage,likes_count,created_at').order('created_at', { ascending: false }).limit(80),
    supabaseAdmin.from('opportunities').select('id,posted_by,title,organization_name,category,work_mode,is_verified_org,status,created_at').order('created_at', { ascending: false }).limit(80),
    supabaseAdmin.from('opportunity_reports').select('id,opportunity_id,reporter_id,reason,status,created_at').order('created_at', { ascending: false }).limit(50)
  ]);
  res.status(200).json({
    success: true,
    programs: prog.data || [],
    projects: proj.data || [],
    opportunities: opp.data || [],
    opportunityReports: oppRep.data || []
  });
});

app.post('/api/v1/admin/grow/moderate', requireAdmin, async (req: Request, res: Response): Promise<void> => {
  const adminUser = (req as any).user;
  const adminRole = String((req as any).adminRole || '');
  if (!hasPermission(adminRole, 'MODERATE_GROW') && !hasPermission(adminRole, 'PUBLISH_GROW_PROGRAMS')) {
    res.status(403).json({ error: 'Forbidden: Missing MODERATE_GROW or PUBLISH_GROW_PROGRAMS permission.' });
    return;
  }
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const { entityType, entityId, action } = req.body || {};
  if (!entityId || !UUID_RE.test(String(entityId))) {
    res.status(400).json({ error: 'Valid UUID entityId is required.' });
    return;
  }
  const kind = String(entityType || '').toUpperCase();
  const act = String(action || '').toUpperCase();
  if (kind === 'PROGRAM' && (act === 'PUBLISH' || act === 'UNPUBLISH')) {
    if (!hasPermission(adminRole, 'PUBLISH_GROW_PROGRAMS')) {
      res.status(403).json({ error: 'Forbidden: Missing PUBLISH_GROW_PROGRAMS permission.' });
      return;
    }
  } else if (!hasPermission(adminRole, 'MODERATE_GROW')) {
    res.status(403).json({ error: 'Forbidden: Missing MODERATE_GROW permission.' });
    return;
  }
  if (kind === 'PROGRAM') {
    if (act === 'DELETE') await supabaseAdmin.from('growth_programs').delete().eq('id', entityId);
    else await supabaseAdmin.from('growth_programs').update({ is_published: act === 'PUBLISH' }).eq('id', entityId);
  } else if (kind === 'PROJECT' && act === 'DELETE') {
    await supabaseAdmin.from('projects').delete().eq('id', entityId);
  } else if (kind === 'OPPORTUNITY') {
    if (act === 'DELETE') await supabaseAdmin.from('opportunities').delete().eq('id', entityId);
    else if (act === 'VERIFY') await supabaseAdmin.from('opportunities').update({ is_verified_org: true }).eq('id', entityId);
    else await supabaseAdmin.from('opportunities').update({ status: act === 'OPEN' ? 'OPEN' : 'CLOSED' }).eq('id', entityId);
  } else if (kind === 'OPPORTUNITY_REPORT') {
    await supabaseAdmin.from('opportunity_reports').update({ status: act === 'DISMISS' ? 'DISMISSED' : 'RESOLVED' }).eq('id', entityId);
  } else {
    res.status(400).json({ error: 'Unsupported GROW moderation action.' });
    return;
  }
  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: `GROW_${kind}_${act}`,
    targetType: kind,
    targetId: String(entityId)
  });
  res.status(200).json({ success: true });
});

app.get('/api/v1/admin/experiences', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (_req: Request, res: Response): Promise<void> => {
  const state = await getPlatformConfigState();
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, featureFlags: state.featureFlags, experiences: {} });
    return;
  }
  const [roomsRes, unfRes, pollsRes, capsRes, dtRes, cpRes, stRes] = await Promise.all([
    supabaseAdmin.from('rooms').select('id,title,topic_tag,host_id,mode,is_private,created_at,profiles:host_id(username,display_name)').eq('is_active', true).order('created_at', { ascending: false }).limit(50),
    supabaseAdmin.from('posts').select('id').eq('is_unfiltered', true).limit(1000),
    supabaseAdmin.from('audience_pools').select('id,title,category,closes_at,total_votes,status,created_at').order('created_at', { ascending: false }).limit(50),
    supabaseAdmin.from('time_capsules').select('id,title,creator_id,unlock_date,is_unlocked,created_at').order('created_at', { ascending: false }).limit(50),
    supabaseAdmin.from('double_takes').select('id,prompt_question,created_at').order('created_at', { ascending: false }).limit(50),
    supabaseAdmin.from('crossed_paths').select('id').limit(1000),
    supabaseAdmin.from('stories').select('id,author_id,media_type,caption,audience,views_count,expires_at,created_at,author:author_id(username,display_name)').order('created_at', { ascending: false }).limit(50)
  ]);
  const activeRooms = roomsRes.data || [];
  const polls = pollsRes.data || [];
  const capsules = capsRes.data || [];
  const doubleTakes = dtRes.data || [];
  const stories = stRes.data || [];
  res.status(200).json({
    success: true,
    featureFlags: state.featureFlags,
    experiences: {
      unload: { activeRooms, totalActiveRooms: activeRooms.length },
      unfiltered: { snapshotsCount: (unfRes.data || []).length },
      whatNext: { polls, totalActivePolls: polls.filter((p: any) => String(p.status || 'ACTIVE').toUpperCase() === 'ACTIVE').length },
      timeCapsule: { capsules, sealedCount: capsules.length },
      doubleTake: { prompts: doubleTakes, activePromptsCount: doubleTakes.length, dailyPrompt: doubleTakes[0]?.prompt_question || null },
      crossedPaths: { signalsCount: (cpRes.data || []).length },
      stories: { recentStories: stories, totalActiveStories: stories.length }
    }
  });
});

app.post('/api/v1/admin/experiences/moderate', requireAdmin, requirePermission('MODERATE_EXPERIENCES'), async (req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const adminUser = (req as any).user;
  const kind = String(req.body?.entityType || '').toUpperCase();
  const entityId = String(req.body?.entityId || '').trim();
  const act = String(req.body?.action || '').toUpperCase();
  if (!UUID_RE.test(entityId)) {
    res.status(400).json({ error: 'Valid UUID entityId required.' });
    return;
  }
  if (kind === 'ROOM') {
    if (act === 'DELETE') await supabaseAdmin.from('rooms').delete().eq('id', entityId);
    else await supabaseAdmin.from('rooms').update({ is_active: false }).eq('id', entityId);
  } else if (kind === 'POLL') {
    if (act === 'DELETE') await supabaseAdmin.from('audience_pools').delete().eq('id', entityId);
    else await supabaseAdmin.from('audience_pools').update({ status: 'CLOSED' }).eq('id', entityId);
  } else if (kind === 'STORY') {
    await supabaseAdmin.from('stories').delete().eq('id', entityId);
  } else if (kind === 'DOUBLE_TAKE') {
    await supabaseAdmin.from('double_takes').delete().eq('id', entityId);
  } else {
    res.status(400).json({ error: 'Unsupported experience entityType.' });
    return;
  }
  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: `EXPERIENCE_${kind}_${act}`,
    targetType: kind,
    targetId: entityId
  });
  res.status(200).json({ success: true });
});

app.get('/api/v1/admin/audio-tracks', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, tracks: [] });
    return;
  }
  const { data } = await supabaseAdmin
    .from('audio_tracks')
    .select('id,title,artist,album,genre,duration_sec,stream_url,cover_url,is_active,created_at')
    .order('created_at', { ascending: false })
    .limit(200);
  res.status(200).json({ success: true, tracks: data || [] });
});

app.post('/api/v1/admin/audio-tracks', requireAdmin, requirePermission('MANAGE_AUDIO'), async (req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const adminUser = (req as any).user;
  const { title, artist, album, genre, durationSec, streamUrl, coverUrl } = req.body || {};
  if (!title || !artist || !streamUrl) {
    res.status(400).json({ error: 'title, artist, and streamUrl are required.' });
    return;
  }
  const { data, error } = await supabaseAdmin
    .from('audio_tracks')
    .insert({
      title: String(title).trim(),
      artist: String(artist).trim(),
      album: String(album || '').trim(),
      genre: String(genre || 'Ambient').trim(),
      duration_sec: Math.max(5, Math.min(600, Number(durationSec) || 30)),
      stream_url: String(streamUrl).trim(),
      cover_url: coverUrl ? String(coverUrl).trim() : null,
      is_active: true,
      created_by: adminUser.id
    })
    .select()
    .single();
  if (error) {
    res.status(500).json({ error: error.message });
    return;
  }
  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: 'AUDIO_TRACK_CREATE',
    targetType: 'audio_tracks',
    targetId: String((data as any)?.id || title),
    details: { title, artist }
  });
  res.status(200).json({ success: true, track: data });
});

app.delete('/api/v1/admin/audio-tracks', requireAdmin, requirePermission('MANAGE_AUDIO'), async (req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const adminUser = (req as any).user;
  const id = String(req.query.id || req.body?.trackId || '').trim();
  if (!UUID_RE.test(id)) {
    res.status(400).json({ error: 'Valid UUID trackId is required.' });
    return;
  }
  await supabaseAdmin.from('audio_tracks').delete().eq('id', id);
  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: 'AUDIO_TRACK_DELETE',
    targetType: 'audio_tracks',
    targetId: id
  });
  res.status(200).json({ success: true });
});

app.get('/api/v1/admin/audit-logs', requireAdmin, requirePermission('VIEW_AUDIT_LOGS'), async (_req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(200).json({ success: true, logs: [] });
    return;
  }
  const { data } = await supabaseAdmin
    .from('admin_audit_logs')
    .select('id,admin_id,admin_email,action,target_type,target_id,details,created_at')
    .order('created_at', { ascending: false })
    .limit(150);
  const logs = (data || []).map((r: any) => ({
    id: r.id,
    timestamp: r.created_at,
    adminId: r.admin_id || '',
    adminEmail: r.admin_email || 'admin',
    action: r.action || 'ACTION',
    targetType: r.target_type || 'SYSTEM',
    targetId: r.target_id || '',
    details: r.details || {}
  }));
  res.status(200).json({ success: true, logs });
});

app.get('/api/v1/admin/export/:type', requireAdmin, requirePermission('EXPORT_DATA'), async (req: Request, res: Response): Promise<void> => {
  const type = String(req.params.type || '').toLowerCase().trim();
  const csvCell = (v: any) => `"${String(v ?? '').replace(/"/g, '""')}"`;
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  if (type === 'audit-logs' || type === 'audit') {
    const { data } = await supabaseAdmin.from('admin_audit_logs').select('created_at,action,admin_email,target_type,target_id,details').order('created_at', { ascending: false }).limit(500);
    let csv = 'Timestamp,Action,Admin,Target_Type,Target_ID,Details\n';
    (data || []).forEach((l: any) => {
      csv += [csvCell(l.created_at), csvCell(l.action), csvCell(l.admin_email), csvCell(l.target_type), csvCell(l.target_id), csvCell(JSON.stringify(l.details || {}))].join(',') + '\n';
    });
    res.setHeader('Content-Type', 'text/csv; charset=utf-8');
    res.setHeader('Content-Disposition', 'attachment; filename="vybe-audit-trail.csv"');
    res.status(200).send(csv);
    return;
  }
  if (type === 'users') {
    const { data } = await supabaseAdmin.from('profiles').select('id,username,display_name,role,is_verified,is_vip,is_worker,is_suspended,is_banned,created_at').limit(500);
    let csv = 'ID,Username,Display_Name,Role,Verified,VIP,Official,Suspended,Banned,Joined\n';
    (data || []).forEach((u: any) => {
      csv += [csvCell(u.id), csvCell(u.username), csvCell(u.display_name), csvCell(u.role), csvCell(Boolean(u.is_verified)), csvCell(Boolean(u.is_vip)), csvCell(Boolean(u.is_worker)), csvCell(Boolean(u.is_suspended)), csvCell(Boolean(u.is_banned)), csvCell(u.created_at)].join(',') + '\n';
    });
    res.setHeader('Content-Type', 'text/csv; charset=utf-8');
    res.setHeader('Content-Disposition', 'attachment; filename="vybe-users-directory.csv"');
    res.status(200).send(csv);
    return;
  }
  if (type === 'reports') {
    const { data } = await supabaseAdmin.from('reports').select('id,target_type,target_id,reason,status,admin_notes,created_at').order('created_at', { ascending: false }).limit(500);
    let csv = 'ID,Target_Type,Target_ID,Reason,Status,Notes,Created\n';
    (data || []).forEach((r: any) => {
      csv += [csvCell(r.id), csvCell(r.target_type), csvCell(r.target_id), csvCell(r.reason), csvCell(r.status), csvCell(r.admin_notes), csvCell(r.created_at)].join(',') + '\n';
    });
    res.setHeader('Content-Type', 'text/csv; charset=utf-8');
    res.setHeader('Content-Disposition', 'attachment; filename="vybe-reports.csv"');
    res.status(200).send(csv);
    return;
  }
  if (type === 'support-tickets') {
    const { data } = await supabaseAdmin.from('support_tickets').select('id,user_id,category,priority,subject,status,created_at,resolved_at').order('created_at', { ascending: false }).limit(500);
    let csv = 'ID,User_ID,Category,Priority,Subject,Status,Created,Resolved\n';
    (data || []).forEach((t: any) => {
      csv += [csvCell(t.id), csvCell(t.user_id), csvCell(t.category), csvCell(t.priority), csvCell(t.subject), csvCell(t.status), csvCell(t.created_at), csvCell(t.resolved_at)].join(',') + '\n';
    });
    res.setHeader('Content-Type', 'text/csv; charset=utf-8');
    res.setHeader('Content-Disposition', 'attachment; filename="vybe-support-tickets.csv"');
    res.status(200).send(csv);
    return;
  }
  res.status(400).json({ error: 'Unsupported export type.' });
});

app.get('/api/v1/admin/platform-config', requireAdmin, requirePermission('VIEW_DASHBOARD'), async (_req: Request, res: Response): Promise<void> => {
  const state = await getPlatformConfigState();
  res.status(200).json({ success: true, config: state.config, featureFlags: state.featureFlags });
});

app.post('/api/v1/admin/platform-config', requireAdmin, requirePermission('MANAGE_PLATFORM_CONFIG'), async (req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const adminUser = (req as any).user;
  const current = await getPlatformConfigState();
  const body = req.body || {};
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
  await supabaseAdmin.from('platform_config').upsert({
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
    updated_by: adminUser.id,
    updated_at: new Date().toISOString()
  });
  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: 'UPDATE_PLATFORM_CONFIG',
    targetType: 'platform_config',
    targetId: 'GLOBAL',
    details: nextConfig
  });
  res.status(200).json({ success: true, config: nextConfig, featureFlags: nextFlags });
});

app.post('/api/v1/admin/experiences/toggle', requireAdmin, requirePermission('MANAGE_PLATFORM_CONFIG'), async (req: Request, res: Response): Promise<void> => {
  if (!supabaseAdmin) {
    res.status(503).json({ error: 'Database service unavailable.' });
    return;
  }
  const adminUser = (req as any).user;
  const { experienceKey, enabled } = req.body || {};
  const key = String(experienceKey || '').trim();
  if (!key) {
    res.status(400).json({ error: 'experienceKey required' });
    return;
  }
  const current = await getPlatformConfigState();
  const nextFlags = { ...current.featureFlags, [key]: Boolean(enabled) };
  await supabaseAdmin.from('platform_config').upsert({
    id: 1,
    feature_flags: nextFlags,
    updated_by: adminUser.id,
    updated_at: new Date().toISOString()
  });
  await recordServerAuditLog({
    adminId: String(adminUser?.id || ''),
    adminEmail: String(adminUser?.email || 'admin'),
    action: `EXPERIENCE_TOGGLE_${key.toUpperCase()}`,
    targetType: 'platform_config',
    targetId: key,
    details: { enabled: Boolean(enabled) }
  });
  res.status(200).json({ success: true, experienceKey: key, enabled: Boolean(enabled), featureFlags: nextFlags });
});

// Canonical Public Profile Landing Page for VYBE QR Codes & Share Links
app.get(['/profile/:identifier', '/u/:identifier'], async (req: Request, res: Response): Promise<void> => {
  const rawIdentifier = String(req.params.identifier || '').trim();
  const uHint = String(req.query.u || req.query.username || '').replace(/^@/, '').trim();
  const esc = (s: any) => String(s || '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c] || c));

  let profileRow: any = null;
  if (supabaseAdmin && rawIdentifier) {
    const isUuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(rawIdentifier);
    const q = supabaseAdmin
      .from('profiles')
      .select('id,username,display_name,bio,is_private_account,followers_count,posts_count');
    const { data } = isUuid
      ? await q.eq('id', rawIdentifier).maybeSingle()
      : await q.ilike('username', rawIdentifier.replace(/^@/, '')).maybeSingle();
    profileRow = data;
  }

  if (!profileRow) {
    res.status(404).type('html').send(`<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Profile Unavailable • VYBE</title>
    <style>body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;background:#070913;color:#fff;font-family:system-ui,sans-serif;padding:24px}.card{max-width:400px;width:100%;background:#111729;border:1px solid #263252;border-radius:24px;padding:32px;text-align:center}</style></head>
    <body><div class="card"><div style="font-size:38px;margin-bottom:12px">⚠️</div><h1 style="font-size:20px;margin:0 0 8px">Profile Unavailable</h1><p style="color:#94a3b8;font-size:14px">This VYBE profile (${esc(uHint ? '@' + uHint : rawIdentifier)}) could not be found or is no longer active.</p></div></body></html>`);
    return;
  }

  const appDeepLink = `vybe://profile/${encodeURIComponent(profileRow.id)}?u=${encodeURIComponent(profileRow.username || '')}`;
  const isPrivate = Boolean(profileRow.is_private_account);
  const bioText = isPrivate ? 'This account is private. LINK UP in the VYBE app to see their posts and moments.' : (profileRow.bio || 'Official member on VYBE.');
  res.status(200).type('html').send(`<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${esc(profileRow.display_name || profileRow.username)} (@${esc(profileRow.username)}) • VYBE</title>
  <style>body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;background:#070913;color:#fff;font-family:system-ui,sans-serif;padding:24px}.card{max-width:420px;width:100%;background:#111729;border:1px solid #263252;border-radius:24px;padding:32px;text-align:center}.btn{display:inline-block;margin-top:20px;padding:13px 24px;border-radius:14px;background:linear-gradient(90deg,#2563eb,#7c3aed);color:#fff;text-decoration:none;font-weight:700;font-size:15px}</style></head>
  <body><div class="card"><div style="font-size:12px;letter-spacing:2px;color:#38bdf8;font-weight:800;margin-bottom:14px">VYBE PROFILE</div>
  <h1 style="font-size:22px;margin:0">${esc(profileRow.display_name || profileRow.username)}</h1>
  <div style="color:#94a3b8;font-size:14px;margin-top:4px">@${esc(profileRow.username)}${isPrivate ? ' 🔒 Private' : ''}</div>
  <p style="color:#cbd5e1;font-size:14px;line-height:1.5;margin:16px 0">${esc(bioText)}</p>
  <div style="color:#94a3b8;font-size:12px">${Number(profileRow.followers_count || 0)} LINKUPS • ${Number(profileRow.posts_count || 0)} Posts</div>
  <a class="btn" href="${esc(appDeepLink)}">Open Profile in VYBE App</a></div></body></html>`);
});

// Fallback Route: Serve Web Admin index.html
app.get('*', (req: Request, res: Response) => {
  res.sendFile(path.join(webDirectory, 'index.html'));
});

// 5. Global Error Handler
app.use((err: Error, req: Request, res: Response, next: NextFunction) => {
  console.error('[VYBE Server Error]:', err.message);
  res.status(500).json({ error: 'Internal server error occurred.' });
});

if (require.main === module) {
  app.listen(PORT, () => {
    console.log(`[VYBE 3.0 API & Admin Console] Listening on port ${PORT}`);
  });
}

export { app, requireAdmin, requireAuth, requirePermission, hasPermission, getCapabilitiesForRole };
