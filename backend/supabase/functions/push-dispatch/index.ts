// Supabase Edge Function: push-dispatch
// Dispatches deduplicated high-priority data-only FCM HTTP v1 push notifications
// and persists in-app notification records in public.notifications.
// Privileged credentials (FIREBASE_SERVICE_ACCOUNT, SUPABASE_SERVICE_ROLE_KEY)
// remain strictly in Supabase Edge Function secrets — NEVER in Android client code.

import { createClient } from 'https://esm.sh/@supabase/supabase-js@2';

interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
}

const corsHeaders = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'authorization, x-client-info, apikey, content-type',
};

function pemToArrayBuffer(pem: string): ArrayBuffer {
  const b64 = pem
    .replace(/-----BEGIN PRIVATE KEY-----/g, '')
    .replace(/-----END PRIVATE KEY-----/g, '')
    .replace(/\\n/g, '')
    .replace(/\s+/g, '');
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes.buffer;
}

function base64UrlEncode(input: string | Uint8Array): string {
  const str = typeof input === 'string'
    ? btoa(input)
    : btoa(String.fromCharCode(...input));
  return str.replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

async function getFcmAccessToken(sa: ServiceAccount): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const header = base64UrlEncode(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const claim = base64UrlEncode(JSON.stringify({
    iss: sa.client_email,
    scope: 'https://www.googleapis.com/auth/firebase.messaging',
    aud: 'https://oauth2.googleapis.com/token',
    iat: now,
    exp: now + 3600,
  }));
  const signingInput = `${header}.${claim}`;
  const cryptoKey = await crypto.subtle.importKey(
    'pkcs8',
    pemToArrayBuffer(sa.private_key),
    { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
    false,
    ['sign']
  );
  const signature = await crypto.subtle.sign(
    'RSASSA-PKCS1-v1_5',
    cryptoKey,
    new TextEncoder().encode(signingInput)
  );
  const assertion = `${signingInput}.${base64UrlEncode(new Uint8Array(signature))}`;

  const tokenResp = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: `grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=${assertion}`,
  });
  const tokenJson = await tokenResp.json();
  if (!tokenJson.access_token) {
    throw new Error(`FCM OAuth2 token exchange failed: ${JSON.stringify(tokenJson)}`);
  }
  return tokenJson.access_token as string;
}

Deno.serve(async (req: Request) => {
  if (req.method === 'OPTIONS') {
    return new Response('ok', { headers: corsHeaders });
  }

  try {
    const supabaseUrl = Deno.env.get('SUPABASE_URL') ?? '';
    const serviceRoleKey = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '';
    const anonKey = Deno.env.get('SUPABASE_ANON_KEY') ?? '';
    const saRaw = Deno.env.get('FIREBASE_SERVICE_ACCOUNT') ?? '';

    if (!supabaseUrl || !serviceRoleKey || !anonKey) {
      return new Response(JSON.stringify({ error: 'Push dispatch service configuration incomplete.' }), {
        status: 503,
        headers: { ...corsHeaders, 'Content-Type': 'application/json' },
      });
    }

    const authHeader = req.headers.get('Authorization') ?? '';
    const userClient = createClient(supabaseUrl, anonKey, {
      global: { headers: { Authorization: authHeader } },
    });
    const { data: authData, error: authErr } = await userClient.auth.getUser();
    if (authErr || !authData?.user) {
      return new Response(JSON.stringify({ error: 'Authentication required' }), {
        status: 401,
        headers: { ...corsHeaders, 'Content-Type': 'application/json' },
      });
    }

    const callerId = authData.user.id;
    const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey);
    const body = await req.json();

    const isBroadcast = Boolean(body.broadcast);
    const recipientId = body.recipientId || body.recipient_id || null;
    const title = body.title;
    const message = body.message || body.body;
    const type = body.type || (isBroadcast ? 'ANNOUNCEMENT' : 'LIKE');
    const targetId = body.targetId ?? body.target_id ?? null;
    const conversationId = body.conversationId ?? body.conversation_id ?? null;
    const eventKey = body.eventKey || body.event_key;
    const channelId = body.channelId || body.channel_id || (isBroadcast ? 'vybe_broadcast_high_v2' : 'vybe_activity_high_v2');
    const data: Record<string, unknown> = body.data || {};

    if ((!recipientId && !isBroadcast) || !title || !message) {
      return new Response(JSON.stringify({ error: 'recipientId (or broadcast=true), title, and message/body are required' }), {
        status: 400,
        headers: { ...corsHeaders, 'Content-Type': 'application/json' },
      });
    }

    const { data: callerAdminRec } = await supabaseAdmin
      .from('admin_users')
      .select('role, is_active')
      .eq('user_id', callerId)
      .eq('is_active', true)
      .maybeSingle();

    const callerAdminRole = String(callerAdminRec?.role || '').toUpperCase().trim();
    const broadcastRoles = new Set(['OWNER_ADMIN', 'SUPER_ADMIN', 'ADMIN']);
    const isCallerBroadcastAdmin = Boolean(callerAdminRec?.is_active) && broadcastRoles.has(callerAdminRole);
    const isCallerAdmin = Boolean(callerAdminRec?.is_active) && new Set(['OWNER_ADMIN', 'SUPER_ADMIN', 'ADMIN', 'MODERATOR', 'SUPPORT_ADMIN']).has(callerAdminRole);

    if (isBroadcast && !isCallerBroadcastAdmin) {
      return new Response(JSON.stringify({ error: 'Forbidden: Only authorized VYBE OWNER_ADMIN administrators may send broadcast pushes.' }), {
        status: 403,
        headers: { ...corsHeaders, 'Content-Type': 'application/json' },
      });
    }

    if (!isBroadcast && recipientId === callerId && type !== 'ANNOUNCEMENT') {
      return new Response(JSON.stringify({ skipped: 'self_event' }), {
        status: 200,
        headers: { ...corsHeaders, 'Content-Type': 'application/json' },
      });
    }

    // Respect bidirectional block list for targeted notifications
    if (!isBroadcast && recipientId) {
      const { data: blocks } = await supabaseAdmin
        .from('blocks')
        .select('blocker_id')
        .or(`and(blocker_id.eq.${callerId},blocked_id.eq.${recipientId}),and(blocker_id.eq.${recipientId},blocked_id.eq.${callerId})`)
        .limit(1);

      if (blocks && blocks.length > 0) {
        return new Response(JSON.stringify({ skipped: 'blocked' }), {
          status: 200,
          headers: { ...corsHeaders, 'Content-Type': 'application/json' },
        });
      }
    }

    const canonicalEventKey = String(
      eventKey || data.event_key || `${String(type).toLowerCase()}_${callerId}_${targetId || recipientId || 'broadcast'}`
    );

    // 1. Persist deduplicated notification record in public.notifications when targeted
    let notificationId = String(data.notification_id || '');
    if (!isBroadcast && recipientId) {
      const { data: insertedNotif } = await supabaseAdmin
        .from('notifications')
        .upsert(
          {
            recipient_id: recipientId,
            actor_id: callerId,
            type,
            title,
            message,
            target_id: targetId,
            event_key: canonicalEventKey,
            is_read: false,
          },
          { onConflict: 'recipient_id,event_key', ignoreDuplicates: false }
        )
        .select('id')
        .maybeSingle();

      if (insertedNotif?.id) {
        notificationId = insertedNotif.id;
      }
    }

    // 1b. Skip DM push notifications if the recipient muted this conversation
    if (!isBroadcast && conversationId && ['DM', 'MESSAGE', 'DIRECT_MESSAGE'].includes(String(type || '').toUpperCase())) {
      const { data: memberRow } = await supabaseAdmin
        .from('conversation_members')
        .select('is_muted')
        .eq('conversation_id', conversationId)
        .eq('user_id', recipientId)
        .maybeSingle();
      if (memberRow?.is_muted === true) {
        return new Response(
          JSON.stringify({
            success: true,
            skipped: true,
            reason: 'Conversation muted by recipient',
            notificationId,
            eventKey: canonicalEventKey,
            attempted: 0,
            delivered: 0,
            failed: 0,
          }),
          { status: 200, headers: { ...corsHeaders, 'Content-Type': 'application/json' } }
        );
      }
    }

    // 2. Fetch active FCM registration tokens
    const tokenQuery = supabaseAdmin
      .from('user_device_tokens')
      .select('fcm_token')
      .eq('is_active', true);

    const { data: tokenRows } = isBroadcast
      ? await tokenQuery.limit(1000)
      : await tokenQuery.eq('user_id', recipientId);

    const tokens = Array.from(new Set((tokenRows || []).map((r: { fcm_token: string }) => r.fcm_token).filter(Boolean)));
    if (!saRaw || (tokens.length === 0 && !isBroadcast)) {
      const errReason = !saRaw
        ? 'FIREBASE_SERVICE_ACCOUNT secret not configured in Supabase Edge Functions'
        : `No active device tokens registered for recipient ${recipientId}`;
      return new Response(
        JSON.stringify({
          success: isBroadcast,
          notificationId,
          eventKey: canonicalEventKey,
          registeredTokens: tokens.length,
          attempted: 0,
          delivered: 0,
          failed: 0,
          fcmConfigured: Boolean(saRaw),
          error: errReason,
        }),
        { status: 200, headers: { ...corsHeaders, 'Content-Type': 'application/json' } }
      );
    }

    const sa: ServiceAccount = JSON.parse(saRaw);
    const accessToken = await getFcmAccessToken(sa);
    const projectId = sa.project_id || 'vybe-social-app';

    let delivered = 0;
    let failed = 0;

    const buildStringPayload = () => {
      const stringData: Record<string, string> = {};
      for (const [k, v] of Object.entries(data)) {
        if (v !== undefined && v !== null) stringData[k] = String(v);
      }
      stringData.title = String(title);
      stringData.body = String(message);
      stringData.type = String(type);
      stringData.actor_id = String(isCallerAdmin ? (body.actorId || body.actor_id || callerId) : callerId);
      if (recipientId) stringData.recipient_id = String(recipientId);
      stringData.event_key = canonicalEventKey;
      stringData.channel_id = String(channelId || 'vybe_activity_high_v2');
      if (notificationId) stringData.notification_id = notificationId;
      if (targetId) stringData.target_id = String(targetId);
      if (conversationId) stringData.conversation_id = String(conversationId);
      return stringData;
    };

    const fcmTargets = tokens.length > 0
      ? tokens.map((t) => ({ token: t }))
      : (isBroadcast ? [{ topic: 'vybe_all_users' }] : []);

    // Strict data-only high-priority Direct-Boot-enabled FCM HTTP v1 payload guarantees
    // VybeFirebaseMessagingService.onMessageReceived runs in foreground, background & killed states
    // with zero OS-level duplicate notifications.
    for (const target of fcmTargets) {
      const stringData = buildStringPayload();
      const fcmResp = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${accessToken}`,
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({
          message: {
            ...(target.token ? { token: target.token } : { topic: target.topic }),
            data: stringData,
            android: {
              priority: 'HIGH',
              ttl: '86400s',
              direct_boot_ok: true,
            },
          },
        }),
      });

      if (fcmResp.ok) {
        delivered++;
      } else {
        failed++;
        const errText = await fcmResp.text();
        if (target.token && (errText.includes('UNREGISTERED') || errText.includes('INVALID_ARGUMENT'))) {
          await supabaseAdmin
            .from('user_device_tokens')
            .update({ is_active: false, updated_at: new Date().toISOString() })
            .eq('fcm_token', target.token);
        }
      }
    }

    const overallSuccess = delivered > 0 || (isBroadcast && tokens.length === 0);
    return new Response(
      JSON.stringify({
        success: overallSuccess,
        notificationId,
        eventKey: canonicalEventKey,
        registeredTokens: tokens.length,
        attempted: fcmTargets.length,
        delivered,
        failed,
        fcmConfigured: true,
        error: overallSuccess ? undefined : 'FCM dispatch was unable to deliver message to any registered device token',
      }),
      { status: 200, headers: { ...corsHeaders, 'Content-Type': 'application/json' } }
    );
  } catch (err) {
    return new Response(JSON.stringify({ error: (err as Error).message }), {
      status: 500,
      headers: { ...corsHeaders, 'Content-Type': 'application/json' },
    });
  }
});
