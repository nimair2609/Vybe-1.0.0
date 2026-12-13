-- ============================================================================
-- VYBE COMMAND CENTER — ENTERPRISE RBAC, SECURITY HARDENING & OPERATIONS SCHEMA
-- Migration: 20261213000002_vybe_command_center_master.sql
-- Product: VYBE by NR Next | NR Group
-- ============================================================================
-- STRICT PRODUCTION SAFETY:
--   - 100% additive, idempotent, and non-destructive.
--   - Preserves ALL existing users, profiles, posts, communities, GROW 2.0
--     records, verification requests, audio tracks, and admin_users rows.
--   - Compatible with deployed Android APKs and Web clients.
--   - All SECURITY DEFINER routines use SET search_path = '' and explicit schemas.
-- ============================================================================

BEGIN;

-- ============================================================================
-- 1. GRANULAR SERVER-SIDE RBAC HELPERS (OWNER_ADMIN, MODERATOR, SUPPORT_ADMIN, ANALYST)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.get_admin_role(p_user_id UUID DEFAULT auth.uid())
RETURNS TEXT
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT CASE
        WHEN p_user_id IS NULL THEN NULL
        ELSE (
            SELECT UPPER(BTRIM(au.role::text))
            FROM public.admin_users au
            WHERE au.user_id = p_user_id
              AND au.is_active = TRUE
            LIMIT 1
        )
    END;
$$;

REVOKE ALL ON FUNCTION public.get_admin_role(UUID) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_admin_role(UUID) TO authenticated, service_role;

CREATE OR REPLACE FUNCTION public.is_owner_admin(p_user_id UUID DEFAULT auth.uid())
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT COALESCE(public.get_admin_role(p_user_id), '') IN ('OWNER_ADMIN', 'SUPER_ADMIN');
$$;

REVOKE ALL ON FUNCTION public.is_owner_admin(UUID) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.is_owner_admin(UUID) TO authenticated, service_role;

CREATE OR REPLACE FUNCTION public.is_admin(p_user_id UUID DEFAULT auth.uid())
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT COALESCE(public.get_admin_role(p_user_id), '') IN (
        'OWNER_ADMIN', 'SUPER_ADMIN', 'ADMIN', 'MODERATOR', 'SUPPORT_ADMIN', 'ANALYST'
    );
$$;

REVOKE ALL ON FUNCTION public.is_admin(UUID) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.is_admin(UUID) TO authenticated, service_role;

CREATE OR REPLACE FUNCTION public.has_admin_permission(
    p_user_id UUID DEFAULT auth.uid(),
    p_permission TEXT DEFAULT 'VIEW_DASHBOARD'
)
RETURNS BOOLEAN
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_role TEXT := public.get_admin_role(p_user_id);
    v_perm TEXT := UPPER(BTRIM(COALESCE(p_permission, '')));
BEGIN
    IF v_role IS NULL THEN
        RETURN FALSE;
    END IF;

    -- OWNER_ADMIN / SUPER_ADMIN holds full operational authority
    IF v_role IN ('OWNER_ADMIN', 'SUPER_ADMIN') THEN
        RETURN TRUE;
    END IF;

    -- Owner-exclusive actions strictly blocked for all subordinate roles
    IF v_perm IN (
        'MANAGE_STAFF',
        'BAN_USERS',
        'UNBAN_USERS',
        'MANAGE_PLATFORM_CONFIG',
        'SEND_BROADCAST_PUSH',
        'GRANT_WORKER_BADGE',
        'PUBLISH_GROW_PROGRAMS'
    ) THEN
        RETURN FALSE;
    END IF;

    -- Read-only analytics, overview, queues & audit views allowed to active admins
    IF v_perm IN ('VIEW_DASHBOARD', 'VIEW_ANALYTICS', 'VIEW_AUDIT_LOGS', 'EXPORT_DATA', 'VIEW_REPORTS') THEN
        RETURN v_role IN ('ADMIN', 'MODERATOR', 'SUPPORT_ADMIN', 'ANALYST');
    END IF;

    -- Content, Circles, Experiences, Audio, and Report moderation
    IF v_perm IN (
        'MODERATE_CONTENT',
        'RESOLVE_REPORTS',
        'MODERATE_CIRCLES',
        'MODERATE_GROW',
        'MODERATE_EXPERIENCES',
        'MANAGE_AUDIO'
    ) THEN
        RETURN v_role IN ('ADMIN', 'MODERATOR');
    END IF;

    -- User temporary suspensions / warnings / restrictions
    IF v_perm IN ('SUSPEND_USERS', 'REVIEW_APPEALS', 'MANAGE_VERIFICATIONS', 'MANAGE_BUSINESSES', 'GRANT_BADGES') THEN
        RETURN v_role IN ('ADMIN', 'MODERATOR', 'SUPPORT_ADMIN');
    END IF;

    -- Support desk triage & user replies
    IF v_perm IN ('MANAGE_SUPPORT_TICKETS') THEN
        RETURN v_role IN ('ADMIN', 'SUPPORT_ADMIN');
    END IF;

    RETURN FALSE;
END;
$$;

REVOKE ALL ON FUNCTION public.has_admin_permission(UUID, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.has_admin_permission(UUID, TEXT) TO authenticated, service_role;

CREATE OR REPLACE FUNCTION public.get_my_admin_role()
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_rec RECORD;
    v_role TEXT;
    v_is_owner BOOLEAN := FALSE;
    v_caps JSONB;
BEGIN
    IF v_uid IS NULL THEN
        RETURN pg_catalog.jsonb_build_object('is_admin', false, 'role', 'NONE', 'permissions', '{}'::jsonb);
    END IF;

    SELECT user_id, email, role, permissions, is_active
    INTO v_rec
    FROM public.admin_users
    WHERE user_id = v_uid AND is_active = TRUE
    LIMIT 1;

    IF v_rec.user_id IS NULL THEN
        RETURN pg_catalog.jsonb_build_object('is_admin', false, 'role', 'USER', 'permissions', '{}'::jsonb);
    END IF;

    v_role := UPPER(BTRIM(COALESCE(v_rec.role::text, 'ANALYST')));
    v_is_owner := v_role IN ('OWNER_ADMIN', 'SUPER_ADMIN');
    v_caps := pg_catalog.jsonb_build_object(
        'viewDashboard', public.has_admin_permission(v_uid, 'VIEW_DASHBOARD'),
        'viewAnalytics', public.has_admin_permission(v_uid, 'VIEW_ANALYTICS'),
        'viewAuditLogs', public.has_admin_permission(v_uid, 'VIEW_AUDIT_LOGS'),
        'exportData', public.has_admin_permission(v_uid, 'EXPORT_DATA'),
        'moderateContent', public.has_admin_permission(v_uid, 'MODERATE_CONTENT'),
        'resolveReports', public.has_admin_permission(v_uid, 'RESOLVE_REPORTS'),
        'moderateCircles', public.has_admin_permission(v_uid, 'MODERATE_CIRCLES'),
        'moderateGrow', public.has_admin_permission(v_uid, 'MODERATE_GROW'),
        'moderateExperiences', public.has_admin_permission(v_uid, 'MODERATE_EXPERIENCES'),
        'manageAudio', public.has_admin_permission(v_uid, 'MANAGE_AUDIO'),
        'suspendUsers', public.has_admin_permission(v_uid, 'SUSPEND_USERS'),
        'banUsers', public.has_admin_permission(v_uid, 'BAN_USERS'),
        'grantBadges', public.has_admin_permission(v_uid, 'GRANT_BADGES'),
        'grantWorkerBadge', public.has_admin_permission(v_uid, 'GRANT_WORKER_BADGE'),
        'manageVerifications', public.has_admin_permission(v_uid, 'MANAGE_VERIFICATIONS'),
        'manageBusinesses', public.has_admin_permission(v_uid, 'MANAGE_BUSINESSES'),
        'manageSupportTickets', public.has_admin_permission(v_uid, 'MANAGE_SUPPORT_TICKETS'),
        'reviewAppeals', public.has_admin_permission(v_uid, 'REVIEW_APPEALS'),
        'manageStaff', public.has_admin_permission(v_uid, 'MANAGE_STAFF'),
        'managePlatformConfig', public.has_admin_permission(v_uid, 'MANAGE_PLATFORM_CONFIG'),
        'sendBroadcastPush', public.has_admin_permission(v_uid, 'SEND_BROADCAST_PUSH'),
        'publishGrowPrograms', public.has_admin_permission(v_uid, 'PUBLISH_GROW_PROGRAMS')
    );

    RETURN pg_catalog.jsonb_build_object(
        'is_admin', true,
        'is_owner', v_is_owner,
        'role', v_role,
        'email', COALESCE(v_rec.email, ''),
        'permissions', v_caps,
        'legacy_permissions', COALESCE(v_rec.permissions, '{}'::jsonb)
    );
END;
$$;

REVOKE ALL ON FUNCTION public.get_my_admin_role() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_my_admin_role() TO authenticated, service_role;

-- ============================================================================
-- 2. TRIGGER & IMMUTABLE AUDIT LOG SECURITY HARDENING
-- ============================================================================
-- Replace profile security trigger so ANALYST / MODERATOR / SUPPORT_ADMIN
-- cannot escalate their own role/badges or suspend/ban an OWNER_ADMIN via REST.
CREATE OR REPLACE FUNCTION public.enforce_profile_badge_and_role_security()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_is_trusted_rpc BOOLEAN := (
        pg_catalog.current_setting('vybe.trusted_badge_rpc', true) = 'true'
        OR pg_catalog.current_setting('vybe.trusted_admin_rpc', true) = 'true'
    );
    v_caller_owner BOOLEAN := FALSE;
    v_target_owner BOOLEAN := FALSE;
BEGIN
    IF v_jwt_role = 'service_role'
       OR (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin'))
       OR v_is_trusted_rpc THEN
        RETURN NEW;
    END IF;

    v_caller_owner := (v_caller IS NOT NULL AND public.is_owner_admin(v_caller));
    v_target_owner := public.is_owner_admin(OLD.id);

    -- Protect OWNER_ADMIN profiles from any subordinate admin modification
    IF v_target_owner AND NOT v_caller_owner AND v_caller IS DISTINCT FROM OLD.id THEN
        RAISE EXCEPTION 'Forbidden: Subordinate roles cannot alter an OWNER_ADMIN profile.';
    END IF;

    -- Self-moderation / self-escalation strictly blocked even for OWNER_ADMIN via direct REST
    IF (NEW.role IS DISTINCT FROM OLD.role
        OR NEW.is_worker IS DISTINCT FROM OLD.is_worker
        OR NEW.worker_badge_mandatory IS DISTINCT FROM OLD.worker_badge_mandatory) THEN
        IF v_caller IS NULL OR v_caller = OLD.id OR NOT v_caller_owner THEN
            RAISE EXCEPTION 'Forbidden: Only an authorized OWNER_ADMIN may modify platform roles or WORKER badges on another user.';
        END IF;
    END IF;

    IF (NEW.is_verified IS DISTINCT FROM OLD.is_verified
        OR NEW.is_verified_public_figure IS DISTINCT FROM OLD.is_verified_public_figure
        OR NEW.is_vip IS DISTINCT FROM OLD.is_vip
        OR NEW.vip_expires_at IS DISTINCT FROM OLD.vip_expires_at
        OR NEW.is_verified_business IS DISTINCT FROM OLD.is_verified_business
        OR NEW.badge_type IS DISTINCT FROM OLD.badge_type
        OR NEW.badge_approval_status IS DISTINCT FROM OLD.badge_approval_status) THEN
        IF v_caller IS NULL OR v_caller = OLD.id OR NOT public.has_admin_permission(v_caller, 'GRANT_BADGES') THEN
            RAISE EXCEPTION 'Forbidden: Badge grants or revocations require GRANT_BADGES authority and cannot target self.';
        END IF;
    END IF;

    IF (NEW.is_banned IS DISTINCT FROM OLD.is_banned OR NEW.ban_reason IS DISTINCT FROM OLD.ban_reason) THEN
        IF v_caller IS NULL OR v_caller = OLD.id OR v_target_owner OR NOT public.has_admin_permission(v_caller, 'BAN_USERS') THEN
            RAISE EXCEPTION 'Forbidden: Permanent ban changes require OWNER_ADMIN authority and cannot target self or an owner.';
        END IF;
    END IF;

    IF (NEW.is_suspended IS DISTINCT FROM OLD.is_suspended
        OR NEW.suspended_until IS DISTINCT FROM OLD.suspended_until
        OR NEW.suspension_reason IS DISTINCT FROM OLD.suspension_reason
        OR NEW.admin_internal_notes IS DISTINCT FROM OLD.admin_internal_notes) THEN
        IF v_caller IS NULL OR v_caller = OLD.id OR v_target_owner OR NOT public.has_admin_permission(v_caller, 'SUSPEND_USERS') THEN
            RAISE EXCEPTION 'Forbidden: Account suspension or moderation notes require SUSPEND_USERS authority.';
        END IF;
    END IF;

    IF OLD.is_worker IS TRUE AND OLD.worker_badge_mandatory IS TRUE
       AND NEW.badge_display_status IN ('HIDDEN', 'DECLINED') THEN
        RAISE EXCEPTION 'Organizational policy requires authorized VYBE Worker badges marked mandatory to remain displayed.';
    END IF;

    RETURN NEW;
END;
$$;

-- Tighten profile_private_details trigger so ANALYST cannot alter moderation fields
CREATE OR REPLACE FUNCTION public.guard_profile_private_details_moderation()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_caller UUID := auth.uid();
BEGIN
    IF v_jwt_role = 'service_role'
       OR (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin'))
       OR pg_trigger_depth() > 1
       OR (v_caller IS NOT NULL AND public.has_admin_permission(v_caller, 'SUSPEND_USERS') AND v_caller <> COALESCE(NEW.id, OLD.id)) THEN
        RETURN NEW;
    END IF;

    IF TG_OP = 'INSERT' THEN
        NEW.ban_reason := NULL;
        NEW.suspension_reason := NULL;
        NEW.admin_internal_notes := NULL;
    ELSIF TG_OP = 'UPDATE' THEN
        IF NEW.ban_reason IS DISTINCT FROM OLD.ban_reason
           OR NEW.suspension_reason IS DISTINCT FROM OLD.suspension_reason
           OR NEW.admin_internal_notes IS DISTINCT FROM OLD.admin_internal_notes THEN
            RAISE EXCEPTION 'Forbidden: Only authorized VYBE administrators may modify moderation reasons or notes.';
        END IF;
    END IF;

    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$;

-- Make admin_audit_logs append-only and non-spoofable from client JWTs
DROP POLICY IF EXISTS "Admins can view audit logs" ON public.admin_audit_logs;
CREATE POLICY "Admins can view audit logs"
    ON public.admin_audit_logs FOR SELECT
    TO authenticated
    USING (public.has_admin_permission(auth.uid(), 'VIEW_AUDIT_LOGS'));

DROP POLICY IF EXISTS "Admins can insert audit logs" ON public.admin_audit_logs;
CREATE POLICY "Admins insert audit logs blocked from direct client"
    ON public.admin_audit_logs FOR INSERT
    TO authenticated
    WITH CHECK (FALSE);

CREATE OR REPLACE FUNCTION public.prevent_audit_log_tampering()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
BEGIN
    RAISE EXCEPTION 'Security Policy: Audit logs are immutable and cannot be modified or deleted.';
END;
$$;

DROP TRIGGER IF EXISTS trg_prevent_admin_audit_log_tampering ON public.admin_audit_logs;
CREATE TRIGGER trg_prevent_admin_audit_log_tampering
    BEFORE UPDATE OR DELETE ON public.admin_audit_logs
    FOR EACH ROW
    EXECUTE FUNCTION public.prevent_audit_log_tampering();

-- Trusted server-bound audit log RPC (ignores spoofed client identity, binds to auth.uid())
CREATE OR REPLACE FUNCTION public.write_admin_audit_log(
    p_action TEXT,
    p_target_type TEXT,
    p_target_id TEXT,
    p_details JSONB DEFAULT '{}'::jsonb
)
RETURNS UUID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_email TEXT;
    v_log_id UUID;
BEGIN
    IF v_jwt_role <> 'service_role'
       AND NOT (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        IF v_caller IS NULL OR NOT public.is_admin(v_caller) THEN
            RAISE EXCEPTION 'Forbidden: Active administrator verification required.';
        END IF;
    END IF;

    IF v_caller IS NOT NULL THEN
        SELECT COALESCE(au.email, p.email, 'admin')
        INTO v_email
        FROM public.profiles p
        LEFT JOIN public.admin_users au ON au.user_id = p.id
        WHERE p.id = v_caller
        LIMIT 1;
    END IF;

    INSERT INTO public.admin_audit_logs (
        admin_id, admin_email, action, target_type, target_id, details
    ) VALUES (
        v_caller,
        COALESCE(v_email, 'system'),
        LEFT(UPPER(BTRIM(COALESCE(p_action, 'ADMIN_ACTION'))), 100),
        LEFT(UPPER(BTRIM(COALESCE(p_target_type, 'SYSTEM'))), 50),
        LEFT(BTRIM(COALESCE(p_target_id, 'GLOBAL')), 100),
        COALESCE(p_details, '{}'::jsonb)
    )
    RETURNING id INTO v_log_id;

    RETURN v_log_id;
END;
$$;

REVOKE ALL ON FUNCTION public.write_admin_audit_log(TEXT, TEXT, TEXT, JSONB) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.write_admin_audit_log(TEXT, TEXT, TEXT, JSONB) TO authenticated, service_role;

-- Tighten legacy table policies to exact RBAC permissions
DROP POLICY IF EXISTS "Admins can view and update all reports" ON public.reports;
DROP POLICY IF EXISTS "reports_select_policy" ON public.reports;
DROP POLICY IF EXISTS "reports_update_policy" ON public.reports;
CREATE POLICY "reports_select_policy"
    ON public.reports FOR SELECT
    TO authenticated
    USING (auth.uid() = reporter_id OR public.has_admin_permission(auth.uid(), 'VIEW_REPORTS'));

CREATE POLICY "reports_update_policy"
    ON public.reports FOR UPDATE
    TO authenticated
    USING (public.has_admin_permission(auth.uid(), 'RESOLVE_REPORTS'))
    WITH CHECK (public.has_admin_permission(auth.uid(), 'RESOLVE_REPORTS'));

DROP POLICY IF EXISTS "Admins can manage verification requests" ON public.verification_requests;
DROP POLICY IF EXISTS "Admins can update verification requests" ON public.verification_requests;
CREATE POLICY "Admins can update verification requests"
    ON public.verification_requests FOR UPDATE
    TO authenticated
    USING (public.has_admin_permission(auth.uid(), 'MANAGE_VERIFICATIONS'))
    WITH CHECK (public.has_admin_permission(auth.uid(), 'MANAGE_VERIFICATIONS'));

DROP POLICY IF EXISTS "Admins can insert moderation actions" ON public.user_moderation_actions;
CREATE POLICY "Admins can insert moderation actions"
    ON public.user_moderation_actions FOR INSERT
    TO authenticated
    WITH CHECK (public.has_admin_permission(auth.uid(), 'SUSPEND_USERS'));

DROP POLICY IF EXISTS "audio_tracks_admin_manage" ON public.audio_tracks;
CREATE POLICY "audio_tracks_admin_manage"
    ON public.audio_tracks FOR ALL
    TO authenticated
    USING (public.has_admin_permission(auth.uid(), 'MANAGE_AUDIO'))
    WITH CHECK (public.has_admin_permission(auth.uid(), 'MANAGE_AUDIO'));

-- ============================================================================
-- 3. PLATFORM CONFIGURATION EXTENSIONS & STRICT OWNER_ADMIN WRITE RLS
-- ============================================================================
ALTER TABLE public.platform_config
    ADD COLUMN IF NOT EXISTS min_android_version_code INT NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS latest_android_version_code INT NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS force_update_url TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS registration_mode VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    ADD COLUMN IF NOT EXISTS safety_limits JSONB NOT NULL DEFAULT '{"maxPostLength": 2000, "maxMediaPerPost": 10, "maxReportsBeforeAutoHide": 5, "newAccountCooldownMinutes": 0}'::jsonb;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'platform_config_registration_mode_check'
    ) THEN
        ALTER TABLE public.platform_config
            ADD CONSTRAINT platform_config_registration_mode_check
            CHECK (registration_mode IN ('OPEN', 'INVITE_ONLY', 'CLOSED'));
    END IF;
END $$;

DROP POLICY IF EXISTS "platform_config_owner_write" ON public.platform_config;
CREATE POLICY "platform_config_owner_write"
    ON public.platform_config FOR ALL
    TO authenticated
    USING (public.is_owner_admin(auth.uid()))
    WITH CHECK (public.is_owner_admin(auth.uid()));

-- ============================================================================
-- 4. SUPPORT & GRIEVANCE TICKETING TABLES + RLS
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.support_tickets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    category VARCHAR(40) NOT NULL DEFAULT 'GENERAL'
        CHECK (category IN ('GENERAL', 'ACCOUNT', 'BUG', 'SAFETY', 'APPEAL', 'BILLING', 'CREATOR', 'BUSINESS')),
    priority VARCHAR(20) NOT NULL DEFAULT 'NORMAL'
        CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    subject VARCHAR(200) NOT NULL CHECK (char_length(trim(subject)) >= 2),
    description TEXT NOT NULL CHECK (char_length(trim(description)) >= 5),
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'IN_PROGRESS', 'WAITING_USER', 'RESOLVED', 'CLOSED')),
    assigned_to UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    resolution_notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_support_tickets_user_status
    ON public.support_tickets (user_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_support_tickets_status_priority
    ON public.support_tickets (status, priority, created_at DESC);

ALTER TABLE public.support_tickets ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "support_tickets_select" ON public.support_tickets;
CREATE POLICY "support_tickets_select"
    ON public.support_tickets FOR SELECT
    TO authenticated
    USING (auth.uid() = user_id OR public.is_admin(auth.uid()));

DROP POLICY IF EXISTS "support_tickets_insert_own" ON public.support_tickets;
CREATE POLICY "support_tickets_insert_own"
    ON public.support_tickets FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid() = user_id AND status = 'OPEN');

DROP POLICY IF EXISTS "support_tickets_staff_update" ON public.support_tickets;
CREATE POLICY "support_tickets_staff_update"
    ON public.support_tickets FOR UPDATE
    TO authenticated
    USING (public.has_admin_permission(auth.uid(), 'MANAGE_SUPPORT_TICKETS'))
    WITH CHECK (public.has_admin_permission(auth.uid(), 'MANAGE_SUPPORT_TICKETS'));

CREATE TABLE IF NOT EXISTS public.support_ticket_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id UUID NOT NULL REFERENCES public.support_tickets(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    is_staff_reply BOOLEAN NOT NULL DEFAULT FALSE,
    message TEXT NOT NULL CHECK (char_length(trim(message)) >= 1 AND char_length(message) <= 4000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_support_ticket_messages_ticket
    ON public.support_ticket_messages (ticket_id, created_at ASC);

ALTER TABLE public.support_ticket_messages ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "support_ticket_messages_select" ON public.support_ticket_messages;
CREATE POLICY "support_ticket_messages_select"
    ON public.support_ticket_messages FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.support_tickets st
            WHERE st.id = support_ticket_messages.ticket_id
              AND (st.user_id = auth.uid() OR public.is_admin(auth.uid()))
        )
    );

DROP POLICY IF EXISTS "support_ticket_messages_insert" ON public.support_ticket_messages;
CREATE POLICY "support_ticket_messages_insert"
    ON public.support_ticket_messages FOR INSERT
    TO authenticated
    WITH CHECK (
        auth.uid() = sender_id
        AND (
            (is_staff_reply = FALSE AND EXISTS (
                SELECT 1 FROM public.support_tickets st
                WHERE st.id = support_ticket_messages.ticket_id AND st.user_id = auth.uid()
            ))
            OR (is_staff_reply = TRUE AND public.has_admin_permission(auth.uid(), 'MANAGE_SUPPORT_TICKETS'))
        )
    );

-- ============================================================================
-- 5. MODERATION APPEALS TABLE + RLS
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.moderation_appeals (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    target_type VARCHAR(30) NOT NULL DEFAULT 'ACCOUNT'
        CHECK (target_type IN ('ACCOUNT', 'POST', 'CIRCLE', 'COMMENT')),
    target_id VARCHAR(100) NOT NULL,
    reason TEXT NOT NULL CHECK (char_length(trim(reason)) >= 5),
    evidence_url TEXT,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'UNDER_REVIEW', 'APPROVED', 'REJECTED')),
    decision_notes TEXT,
    reviewed_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_moderation_appeals_user_status
    ON public.moderation_appeals (user_id, status, created_at DESC);

ALTER TABLE public.moderation_appeals ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "moderation_appeals_select" ON public.moderation_appeals;
CREATE POLICY "moderation_appeals_select"
    ON public.moderation_appeals FOR SELECT
    TO authenticated
    USING (auth.uid() = user_id OR public.is_admin(auth.uid()));

DROP POLICY IF EXISTS "moderation_appeals_insert_own" ON public.moderation_appeals;
CREATE POLICY "moderation_appeals_insert_own"
    ON public.moderation_appeals FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid() = user_id AND status = 'PENDING');

DROP POLICY IF EXISTS "moderation_appeals_staff_update" ON public.moderation_appeals;
CREATE POLICY "moderation_appeals_staff_update"
    ON public.moderation_appeals FOR UPDATE
    TO authenticated
    USING (public.has_admin_permission(auth.uid(), 'REVIEW_APPEALS') AND auth.uid() <> user_id)
    WITH CHECK (public.has_admin_permission(auth.uid(), 'REVIEW_APPEALS') AND auth.uid() <> user_id);

-- ============================================================================
-- 6. PERSISTENT NOTIFICATION CAMPAIGNS TABLE + RLS
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.notification_campaigns (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    created_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    creator_email VARCHAR(255),
    title VARCHAR(200) NOT NULL,
    message TEXT NOT NULL,
    audience_type VARCHAR(30) NOT NULL DEFAULT 'ALL_USERS'
        CHECK (audience_type IN ('ALL_USERS', 'TARGET_USER', 'ROLE_SEGMENT', 'VERIFIED_CREATORS', 'VIP_MEMBERS', 'BUSINESS_SHOPS')),
    audience_filter JSONB NOT NULL DEFAULT '{}'::jsonb,
    destination VARCHAR(60) NOT NULL DEFAULT 'NOTIFICATIONS',
    target_id VARCHAR(120),
    channel VARCHAR(60) NOT NULL DEFAULT 'vybe_broadcast_high_v2',
    targeted_count INT NOT NULL DEFAULT 0,
    delivered_count INT NOT NULL DEFAULT 0,
    failed_count INT NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'SENT',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_notification_campaigns_created
    ON public.notification_campaigns (created_at DESC);

ALTER TABLE public.notification_campaigns ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "notification_campaigns_select_admin" ON public.notification_campaigns;
CREATE POLICY "notification_campaigns_select_admin"
    ON public.notification_campaigns FOR SELECT
    TO authenticated
    USING (public.has_admin_permission(auth.uid(), 'VIEW_DASHBOARD'));

DROP POLICY IF EXISTS "notification_campaigns_owner_insert" ON public.notification_campaigns;
CREATE POLICY "notification_campaigns_owner_insert"
    ON public.notification_campaigns FOR INSERT
    TO authenticated
    WITH CHECK (public.has_admin_permission(auth.uid(), 'SEND_BROADCAST_PUSH'));

-- ============================================================================
-- 7. HARDEN EXISTING BADGE / VERIFICATION RPCS WITH GRANULAR RBAC
-- ============================================================================
CREATE OR REPLACE FUNCTION public.admin_assign_badge(
    p_target_user_id UUID,
    p_badge_category TEXT,
    p_is_grant BOOLEAN,
    p_admin_id UUID DEFAULT NULL,
    p_vip_expires_at TIMESTAMPTZ DEFAULT NULL,
    p_reason TEXT DEFAULT NULL,
    p_require_acceptance BOOLEAN DEFAULT FALSE,
    p_worker_mandatory BOOLEAN DEFAULT FALSE
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_admin UUID;
    v_cat TEXT := UPPER(BTRIM(COALESCE(p_badge_category, '')));
    v_badge_name TEXT;
    v_approval_state TEXT;
    v_display_state TEXT;
    v_event_key TEXT;
BEGIN
    IF v_jwt_role = 'service_role' OR (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        v_admin := COALESCE(auth.uid(), p_admin_id);
    ELSE
        v_admin := auth.uid();
        IF v_admin IS NULL OR NOT public.has_admin_permission(v_admin, 'GRANT_BADGES') THEN
            RAISE EXCEPTION 'Unauthorized: GRANT_BADGES permission is required.';
        END IF;
        IF v_admin = p_target_user_id THEN
            RAISE EXCEPTION 'Forbidden: Self-assignment or self-revocation of official badges is prohibited.';
        END IF;
        IF v_cat = 'WORKER' AND NOT public.has_admin_permission(v_admin, 'GRANT_WORKER_BADGE') THEN
            RAISE EXCEPTION 'Forbidden: Assigning or revoking WORKER badges requires OWNER_ADMIN privileges.';
        END IF;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM public.profiles WHERE id = p_target_user_id) THEN
        RAISE EXCEPTION 'Target user not found.';
    END IF;

    PERFORM pg_catalog.set_config('vybe.trusted_badge_rpc', 'true', true);

    v_approval_state := CASE
        WHEN NOT p_is_grant THEN 'NONE'
        WHEN p_require_acceptance AND NOT (v_cat = 'WORKER' AND p_worker_mandatory) THEN 'PENDING_ACCEPTANCE'
        ELSE 'ACCEPTED'
    END;

    v_display_state := CASE
        WHEN NOT p_is_grant THEN 'ACCEPTED'
        WHEN p_require_acceptance AND NOT (v_cat = 'WORKER' AND p_worker_mandatory) THEN 'HIDDEN'
        ELSE 'ACCEPTED'
    END;

    IF v_cat = 'VERIFIED' THEN
        UPDATE public.profiles
        SET is_verified = p_is_grant,
            is_verified_public_figure = p_is_grant,
            badge_type = CASE WHEN p_is_grant THEN 'VERIFIED' ELSE NULL END,
            badge_approval_status = v_approval_state,
            badge_display_status = v_display_state
        WHERE id = p_target_user_id;
        v_badge_name := 'VYBE Verified (Blue Tick)';
    ELSIF v_cat = 'VIP' THEN
        UPDATE public.profiles
        SET is_vip = p_is_grant,
            vip_expires_at = CASE WHEN p_is_grant THEN p_vip_expires_at ELSE NULL END,
            badge_type = CASE WHEN p_is_grant THEN 'VIP' ELSE NULL END,
            badge_approval_status = v_approval_state,
            badge_display_status = v_display_state
        WHERE id = p_target_user_id;
        v_badge_name := 'VYBE VIP (Gold Badge)';
    ELSIF v_cat = 'SHOP' THEN
        UPDATE public.profiles
        SET is_verified_business = p_is_grant,
            badge_type = CASE WHEN p_is_grant THEN 'SHOP' ELSE NULL END,
            badge_approval_status = v_approval_state,
            badge_display_status = v_display_state
        WHERE id = p_target_user_id;
        v_badge_name := 'VYBE Verified Shop (Gold Badge)';
    ELSIF v_cat = 'WORKER' THEN
        UPDATE public.profiles
        SET is_worker = p_is_grant,
            worker_badge_mandatory = CASE WHEN p_is_grant THEN COALESCE(p_worker_mandatory, FALSE) ELSE FALSE END,
            badge_type = CASE WHEN p_is_grant THEN 'WORKER' ELSE NULL END,
            badge_approval_status = v_approval_state,
            badge_display_status = v_display_state
        WHERE id = p_target_user_id;
        v_badge_name := 'VYBE Worker (Green Tick)';
    ELSE
        PERFORM pg_catalog.set_config('vybe.trusted_badge_rpc', 'false', true);
        RAISE EXCEPTION 'Invalid badge category: %', p_badge_category;
    END IF;

    PERFORM pg_catalog.set_config('vybe.trusted_badge_rpc', 'false', true);

    INSERT INTO public.admin_audit_logs (admin_id, action, target_type, target_id, details)
    VALUES (
        v_admin,
        CASE WHEN p_is_grant THEN 'GRANT_BADGE' ELSE 'REVOKE_BADGE' END,
        'USER',
        p_target_user_id::text,
        pg_catalog.jsonb_build_object(
            'badge_category', v_cat,
            'badge_name', v_badge_name,
            'vip_expires_at', p_vip_expires_at,
            'reason', COALESCE(p_reason, 'Admin badge update')
        )
    );

    v_event_key := 'badge_' || v_cat || '_' || CASE WHEN p_is_grant THEN 'grant_' ELSE 'revoke_' END || EXTRACT(EPOCH FROM NOW())::bigint::text;

    INSERT INTO public.notifications (
        recipient_id, actor_id, type, title, message, target_id, event_key
    ) VALUES (
        p_target_user_id,
        v_admin,
        'BUSINESS_VERIFICATION_UPDATE',
        CASE WHEN p_is_grant THEN 'Official Badge Approved' ELSE 'Official Badge Updated' END,
        CASE
            WHEN p_is_grant AND p_require_acceptance THEN
                'Your ' || v_badge_name || ' has been approved! Open Badges & Verification in Settings to accept and display it.'
            WHEN p_is_grant THEN
                'You have been granted the official ' || v_badge_name || '. You can manage its visibility in Settings.'
            ELSE
                'Your ' || v_badge_name || ' status was revoked by VYBE Trust & Safety.' ||
                CASE WHEN p_reason IS NOT NULL AND LENGTH(BTRIM(p_reason)) > 0 THEN ' Reason: ' || p_reason ELSE '' END
        END,
        p_target_user_id::text,
        v_event_key
    )
    ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;

    RETURN pg_catalog.jsonb_build_object(
        'success', TRUE,
        'user_id', p_target_user_id,
        'badge', v_cat,
        'granted', p_is_grant,
        'approval_status', v_approval_state,
        'vip_expires_at', p_vip_expires_at
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.admin_review_verification_request(
    p_request_id UUID,
    p_decision TEXT,
    p_notes TEXT DEFAULT NULL,
    p_admin_id UUID DEFAULT NULL,
    p_vip_expires_at TIMESTAMPTZ DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_admin UUID;
    v_req RECORD;
    v_decision TEXT := UPPER(BTRIM(COALESCE(p_decision, '')));
    v_badge_type TEXT;
    v_notif_title TEXT;
    v_notif_body TEXT;
    v_event_key TEXT;
BEGIN
    IF v_decision NOT IN ('APPROVED', 'REJECTED', 'MORE_INFO_REQUIRED') THEN
        RAISE EXCEPTION 'Invalid verification decision: %', p_decision;
    END IF;

    IF v_jwt_role = 'service_role' OR (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        v_admin := COALESCE(auth.uid(), p_admin_id);
    ELSE
        v_admin := auth.uid();
        IF v_admin IS NULL OR NOT public.has_admin_permission(v_admin, 'MANAGE_VERIFICATIONS') THEN
            RAISE EXCEPTION 'Unauthorized: MANAGE_VERIFICATIONS permission is required.';
        END IF;
    END IF;

    SELECT * INTO v_req FROM public.verification_requests WHERE id = p_request_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Verification request not found.';
    END IF;

    IF v_admin IS NOT NULL AND v_req.user_id = v_admin THEN
        RAISE EXCEPTION 'Conflict of interest: users cannot approve or review their own badge applications.';
    END IF;

    v_badge_type := CASE
        WHEN v_req.request_type ILIKE '%WORKER%' THEN 'WORKER'
        WHEN v_req.request_type ILIKE '%VIP%' THEN 'VIP'
        WHEN v_req.request_type ILIKE '%SHOP%' OR v_req.request_type ILIKE '%BUSINESS%' THEN 'SHOP'
        ELSE 'VERIFIED'
    END;

    IF v_badge_type = 'WORKER' AND v_admin IS NOT NULL AND v_jwt_role <> 'service_role'
       AND NOT public.has_admin_permission(v_admin, 'GRANT_WORKER_BADGE') THEN
        RAISE EXCEPTION 'Forbidden: Reviewing WORKER badge applications requires OWNER_ADMIN privileges.';
    END IF;

    UPDATE public.verification_requests
    SET status = v_decision,
        rejection_reason = CASE WHEN v_decision = 'REJECTED' THEN p_notes ELSE rejection_reason END,
        admin_notes = COALESCE(p_notes, admin_notes),
        vip_expires_at = CASE WHEN v_decision = 'APPROVED' AND v_badge_type = 'VIP' THEN p_vip_expires_at ELSE vip_expires_at END,
        user_response_status = CASE WHEN v_decision = 'APPROVED' THEN 'PENDING_ACCEPTANCE' ELSE v_decision END,
        reviewed_by = v_admin,
        reviewed_at = NOW(),
        updated_at = NOW()
    WHERE id = p_request_id;

    IF v_decision = 'APPROVED' THEN
        PERFORM public.admin_assign_badge(
            v_req.user_id,
            v_badge_type,
            TRUE,
            v_admin,
            p_vip_expires_at,
            COALESCE(p_notes, 'Approved via verification application review'),
            TRUE
        );
    ELSE
        INSERT INTO public.admin_audit_logs (admin_id, action, target_type, target_id, details)
        VALUES (
            v_admin,
            'REVIEW_BADGE_APPLICATION_' || v_decision,
            'VERIFICATION_REQUEST',
            p_request_id::text,
            pg_catalog.jsonb_build_object('applicant_id', v_req.user_id, 'badge_type', v_badge_type, 'notes', p_notes)
        );

        v_notif_title := CASE
            WHEN v_decision = 'REJECTED' THEN 'Badge Application Update'
            ELSE 'Badge Application: More Info Needed'
        END;
        v_notif_body := CASE
            WHEN v_decision = 'REJECTED' THEN 'Your ' || v_badge_type || ' badge application was not approved: ' || COALESCE(p_notes, 'Criteria not met.')
            ELSE 'Additional information is required for your ' || v_badge_type || ' badge application: ' || COALESCE(p_notes, 'Please review and update your submission.')
        END;
        v_event_key := 'verif_req_' || p_request_id::text || '_' || v_decision;

        INSERT INTO public.notifications (
            recipient_id, actor_id, type, title, message, target_id, event_key
        ) VALUES (
            v_req.user_id,
            v_admin,
            'BUSINESS_VERIFICATION_UPDATE',
            v_notif_title,
            v_notif_body,
            p_request_id::text,
            v_event_key
        )
        ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
    END IF;

    RETURN pg_catalog.jsonb_build_object(
        'success', TRUE,
        'request_id', p_request_id,
        'status', v_decision,
        'badge_type', v_badge_type
    );
END;
$$;

-- ============================================================================
-- 8. NEW AUDITED COMMAND CENTER ACTION RPCS
-- ============================================================================

-- 8A. User Moderation (SUSPEND, BAN, WARN, RESTRICT, RESTORE)
CREATE OR REPLACE FUNCTION public.admin_set_user_status(
    p_target_user_id UUID,
    p_action TEXT,
    p_reason TEXT DEFAULT NULL,
    p_duration_hours INT DEFAULT 24
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_admin UUID := auth.uid();
    v_act TEXT := UPPER(BTRIM(COALESCE(p_action, '')));
    v_hours INT := GREATEST(1, LEAST(8760, COALESCE(p_duration_hours, 24)));
    v_reason TEXT := COALESCE(NULLIF(BTRIM(COALESCE(p_reason, '')), ''), 'Administrative enforcement');
    v_target RECORD;
    v_admin_email TEXT := 'admin';
    v_expires_at TIMESTAMPTZ := NULL;
BEGIN
    IF v_act NOT IN ('SUSPEND', 'BAN', 'UNBAN', 'WARN', 'RESTRICT', 'RESTORE') THEN
        RAISE EXCEPTION 'Unsupported user status action: %', p_action;
    END IF;

    SELECT id, is_banned, is_suspended INTO v_target
    FROM public.profiles
    WHERE id = p_target_user_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Target user not found.';
    END IF;

    IF v_jwt_role <> 'service_role' AND NOT (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        IF v_admin IS NULL OR NOT public.is_admin(v_admin) THEN
            RAISE EXCEPTION 'Forbidden: Active administrator verification required.';
        END IF;
        IF v_admin = p_target_user_id THEN
            RAISE EXCEPTION 'Security Policy: Administrators cannot moderate their own account.';
        END IF;
        IF public.is_owner_admin(p_target_user_id) AND NOT public.is_owner_admin(v_admin) THEN
            RAISE EXCEPTION 'Forbidden: Subordinate roles cannot moderate an OWNER_ADMIN account.';
        END IF;
        IF v_act IN ('BAN', 'UNBAN') OR (v_act = 'RESTORE' AND COALESCE(v_target.is_banned, FALSE)) THEN
            IF NOT public.has_admin_permission(v_admin, 'BAN_USERS') THEN
                RAISE EXCEPTION 'Forbidden: Permanent bans and unbans require OWNER_ADMIN authority.';
            END IF;
        ELSE
            IF NOT public.has_admin_permission(v_admin, 'SUSPEND_USERS') THEN
                RAISE EXCEPTION 'Forbidden: SUSPEND_USERS permission is required.';
            END IF;
        END IF;
    END IF;

    IF v_admin IS NOT NULL THEN
        SELECT COALESCE(au.email, p.email, 'admin') INTO v_admin_email
        FROM public.profiles p
        LEFT JOIN public.admin_users au ON au.user_id = p.id
        WHERE p.id = v_admin
        LIMIT 1;
    END IF;

    PERFORM pg_catalog.set_config('vybe.trusted_admin_rpc', 'true', true);

    IF v_act = 'SUSPEND' THEN
        v_expires_at := NOW() + (v_hours || ' hours')::INTERVAL;
        UPDATE public.profiles
        SET is_suspended = TRUE,
            suspension_reason = v_reason,
            suspended_until = v_expires_at,
            updated_at = NOW()
        WHERE id = p_target_user_id;
    ELSIF v_act = 'BAN' THEN
        UPDATE public.profiles
        SET is_banned = TRUE,
            ban_reason = v_reason,
            updated_at = NOW()
        WHERE id = p_target_user_id;
    ELSIF v_act IN ('UNBAN', 'RESTORE') THEN
        UPDATE public.profiles
        SET is_banned = FALSE,
            is_suspended = FALSE,
            ban_reason = NULL,
            suspension_reason = NULL,
            suspended_until = NULL,
            updated_at = NOW()
        WHERE id = p_target_user_id;
    END IF;

    PERFORM pg_catalog.set_config('vybe.trusted_admin_rpc', 'false', true);

    INSERT INTO public.user_moderation_actions (
        user_id, action_type, reason, duration_hours, expires_at, is_active, created_by
    ) VALUES (
        p_target_user_id,
        CASE WHEN v_act = 'RESTORE' THEN 'UNBAN' ELSE v_act END,
        v_reason,
        CASE WHEN v_act IN ('SUSPEND', 'RESTRICT') THEN v_hours ELSE NULL END,
        v_expires_at,
        v_act NOT IN ('RESTORE', 'UNBAN'),
        v_admin
    );

    INSERT INTO public.admin_audit_logs (
        admin_id, admin_email, action, target_type, target_id, details
    ) VALUES (
        v_admin,
        v_admin_email,
        'USER_' || v_act,
        'PROFILES',
        p_target_user_id::text,
        pg_catalog.jsonb_build_object('reason', v_reason, 'durationHours', v_hours, 'expiresAt', v_expires_at)
    );

    INSERT INTO public.notifications (
        recipient_id, actor_id, type, title, message, target_id
    ) VALUES (
        p_target_user_id,
        v_admin,
        'SYSTEM',
        CASE
            WHEN v_act = 'BAN' THEN 'Account Suspended'
            WHEN v_act = 'SUSPEND' THEN 'Temporary Account Suspension'
            WHEN v_act IN ('RESTORE', 'UNBAN') THEN 'Account Restored'
            WHEN v_act = 'WARN' THEN 'Community Guidelines Warning'
            ELSE 'Account Interaction Notice'
        END,
        CASE
            WHEN v_act IN ('RESTORE', 'UNBAN') THEN 'Your VYBE account has been restored by Platform Administration.'
            ELSE v_reason
        END,
        p_target_user_id::text
    );

    RETURN pg_catalog.jsonb_build_object(
        'success', TRUE,
        'user_id', p_target_user_id,
        'action', v_act,
        'expires_at', v_expires_at
    );
END;
$$;

REVOKE ALL ON FUNCTION public.admin_set_user_status(UUID, TEXT, TEXT, INT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_set_user_status(UUID, TEXT, TEXT, INT) TO authenticated, service_role;

-- 8B. Content Moderation (DELETE, ARCHIVE/HIDE, RESTORE/SHOW)
CREATE OR REPLACE FUNCTION public.admin_moderate_content(
    p_post_id UUID,
    p_action TEXT,
    p_reason TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_admin UUID := auth.uid();
    v_act TEXT := UPPER(BTRIM(COALESCE(p_action, '')));
    v_admin_email TEXT := 'admin';
    v_author_id UUID;
BEGIN
    IF v_act NOT IN ('DELETE', 'REMOVE', 'ARCHIVE', 'HIDE', 'RESTORE', 'SHOW') THEN
        RAISE EXCEPTION 'Unsupported content action: %', p_action;
    END IF;

    IF v_jwt_role <> 'service_role' AND NOT (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        IF v_admin IS NULL OR NOT public.has_admin_permission(v_admin, 'MODERATE_CONTENT') THEN
            RAISE EXCEPTION 'Forbidden: MODERATE_CONTENT permission is required.';
        END IF;
    END IF;

    SELECT author_id INTO v_author_id FROM public.posts WHERE id = p_post_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Post not found.';
    END IF;

    IF v_admin IS NOT NULL THEN
        SELECT COALESCE(au.email, p.email, 'admin') INTO v_admin_email
        FROM public.profiles p
        LEFT JOIN public.admin_users au ON au.user_id = p.id
        WHERE p.id = v_admin
        LIMIT 1;
    END IF;

    IF v_act IN ('DELETE', 'REMOVE') THEN
        DELETE FROM public.posts WHERE id = p_post_id;
    ELSIF v_act IN ('ARCHIVE', 'HIDE') THEN
        UPDATE public.posts SET is_archived = TRUE WHERE id = p_post_id;
    ELSE
        UPDATE public.posts SET is_archived = FALSE WHERE id = p_post_id;
    END IF;

    INSERT INTO public.admin_audit_logs (
        admin_id, admin_email, action, target_type, target_id, details
    ) VALUES (
        v_admin,
        v_admin_email,
        'POST_' || v_act,
        'POSTS',
        p_post_id::text,
        pg_catalog.jsonb_build_object('authorId', v_author_id, 'reason', p_reason)
    );

    RETURN pg_catalog.jsonb_build_object('success', TRUE, 'post_id', p_post_id, 'action', v_act);
END;
$$;

REVOKE ALL ON FUNCTION public.admin_moderate_content(UUID, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_moderate_content(UUID, TEXT, TEXT) TO authenticated, service_role;

-- 8C. Report Resolution (OPEN, INVESTIGATING, RESOLVED, DISMISSED)
CREATE OR REPLACE FUNCTION public.admin_resolve_report(
    p_report_id UUID,
    p_status TEXT,
    p_notes TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_admin UUID := auth.uid();
    v_raw TEXT := UPPER(BTRIM(COALESCE(p_status, '')));
    v_status TEXT;
    v_admin_email TEXT := 'admin';
BEGIN
    v_status := CASE
        WHEN v_raw IN ('RESOLVE', 'RESOLVED', 'APPROVE') THEN 'RESOLVED'
        WHEN v_raw IN ('DISMISS', 'DISMISSED', 'REJECT') THEN 'DISMISSED'
        WHEN v_raw IN ('INVESTIGATE', 'INVESTIGATING') THEN 'INVESTIGATING'
        WHEN v_raw = 'OPEN' THEN 'OPEN'
        ELSE NULL
    END;

    IF v_status IS NULL THEN
        RAISE EXCEPTION 'Invalid report status: %', p_status;
    END IF;

    IF v_jwt_role <> 'service_role' AND NOT (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        IF v_admin IS NULL OR NOT public.has_admin_permission(v_admin, 'RESOLVE_REPORTS') THEN
            RAISE EXCEPTION 'Forbidden: RESOLVE_REPORTS permission is required.';
        END IF;
    END IF;

    UPDATE public.reports
    SET status = v_status::public.report_status_enum,
        admin_notes = COALESCE(LEFT(BTRIM(p_notes), 1000), admin_notes)
    WHERE id = p_report_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Report not found.';
    END IF;

    IF v_admin IS NOT NULL THEN
        SELECT COALESCE(au.email, p.email, 'admin') INTO v_admin_email
        FROM public.profiles p
        LEFT JOIN public.admin_users au ON au.user_id = p.id
        WHERE p.id = v_admin
        LIMIT 1;
    END IF;

    INSERT INTO public.admin_audit_logs (
        admin_id, admin_email, action, target_type, target_id, details
    ) VALUES (
        v_admin,
        v_admin_email,
        'REPORT_' || v_status,
        'REPORTS',
        p_report_id::text,
        pg_catalog.jsonb_build_object('status', v_status, 'notes', p_notes)
    );

    RETURN pg_catalog.jsonb_build_object('success', TRUE, 'report_id', p_report_id, 'status', v_status);
END;
$$;

REVOKE ALL ON FUNCTION public.admin_resolve_report(UUID, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_resolve_report(UUID, TEXT, TEXT) TO authenticated, service_role;

-- 8D. Moderation Appeal Review
CREATE OR REPLACE FUNCTION public.admin_review_appeal(
    p_appeal_id UUID,
    p_decision TEXT,
    p_notes TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_admin UUID := auth.uid();
    v_decision TEXT := UPPER(BTRIM(COALESCE(p_decision, '')));
    v_appeal RECORD;
    v_target_prof RECORD;
    v_admin_email TEXT := 'admin';
BEGIN
    IF v_decision NOT IN ('UNDER_REVIEW', 'APPROVED', 'REJECTED') THEN
        RAISE EXCEPTION 'Invalid appeal decision: %', p_decision;
    END IF;

    IF v_jwt_role <> 'service_role' AND NOT (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        IF v_admin IS NULL OR NOT public.has_admin_permission(v_admin, 'REVIEW_APPEALS') THEN
            RAISE EXCEPTION 'Forbidden: REVIEW_APPEALS permission is required.';
        END IF;
    END IF;

    SELECT * INTO v_appeal FROM public.moderation_appeals WHERE id = p_appeal_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Moderation appeal not found.';
    END IF;

    IF v_admin IS NOT NULL AND v_appeal.user_id = v_admin THEN
        RAISE EXCEPTION 'Conflict of interest: administrators cannot review their own appeal.';
    END IF;

    IF v_decision = 'APPROVED' AND v_appeal.target_type = 'ACCOUNT' THEN
        SELECT is_banned INTO v_target_prof FROM public.profiles WHERE id = v_appeal.user_id;
        IF COALESCE(v_target_prof.is_banned, FALSE)
           AND v_jwt_role <> 'service_role'
           AND NOT public.has_admin_permission(v_admin, 'UNBAN_USERS') THEN
            RAISE EXCEPTION 'Forbidden: Approving a permanent ban appeal requires OWNER_ADMIN privileges.';
        END IF;

        PERFORM pg_catalog.set_config('vybe.trusted_admin_rpc', 'true', true);
        UPDATE public.profiles
        SET is_suspended = FALSE,
            suspension_reason = NULL,
            suspended_until = NULL,
            is_banned = CASE WHEN COALESCE(v_target_prof.is_banned, FALSE) THEN FALSE ELSE is_banned END,
            ban_reason = CASE WHEN COALESCE(v_target_prof.is_banned, FALSE) THEN NULL ELSE ban_reason END,
            updated_at = NOW()
        WHERE id = v_appeal.user_id;
        PERFORM pg_catalog.set_config('vybe.trusted_admin_rpc', 'false', true);
    ELSIF v_decision = 'APPROVED' AND v_appeal.target_type = 'POST' THEN
        BEGIN
            UPDATE public.posts SET is_archived = FALSE WHERE id = v_appeal.target_id::uuid;
        EXCEPTION WHEN invalid_text_representation THEN
            NULL;
        END;
    END IF;

    UPDATE public.moderation_appeals
    SET status = v_decision,
        decision_notes = COALESCE(p_notes, decision_notes),
        reviewed_by = v_admin,
        reviewed_at = NOW(),
        updated_at = NOW()
    WHERE id = p_appeal_id;

    IF v_admin IS NOT NULL THEN
        SELECT COALESCE(au.email, p.email, 'admin') INTO v_admin_email
        FROM public.profiles p
        LEFT JOIN public.admin_users au ON au.user_id = p.id
        WHERE p.id = v_admin
        LIMIT 1;
    END IF;

    INSERT INTO public.admin_audit_logs (
        admin_id, admin_email, action, target_type, target_id, details
    ) VALUES (
        v_admin,
        v_admin_email,
        'APPEAL_' || v_decision,
        'MODERATION_APPEALS',
        p_appeal_id::text,
        pg_catalog.jsonb_build_object('userId', v_appeal.user_id, 'targetType', v_appeal.target_type, 'notes', p_notes)
    );

    INSERT INTO public.notifications (
        recipient_id, actor_id, type, title, message, target_id
    ) VALUES (
        v_appeal.user_id,
        v_admin,
        'SYSTEM',
        CASE
            WHEN v_decision = 'APPROVED' THEN 'Moderation Appeal Approved'
            WHEN v_decision = 'REJECTED' THEN 'Moderation Appeal Update'
            ELSE 'Moderation Appeal Under Review'
        END,
        COALESCE(NULLIF(BTRIM(COALESCE(p_notes, '')), ''), 'Your moderation appeal status is now: ' || v_decision),
        p_appeal_id::text
    );

    RETURN pg_catalog.jsonb_build_object('success', TRUE, 'appeal_id', p_appeal_id, 'status', v_decision);
END;
$$;

REVOKE ALL ON FUNCTION public.admin_review_appeal(UUID, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_review_appeal(UUID, TEXT, TEXT) TO authenticated, service_role;

-- 8E. Business / Commercial Shop Verification RPC
CREATE OR REPLACE FUNCTION public.admin_review_business_application(
    p_business_id UUID,
    p_status TEXT,
    p_notes TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_admin UUID := auth.uid();
    v_status TEXT := UPPER(BTRIM(COALESCE(p_status, '')));
    v_biz RECORD;
    v_admin_email TEXT := 'admin';
BEGIN
    IF v_status NOT IN ('PENDING', 'UNDER_REVIEW', 'APPROVED', 'REJECTED', 'MORE_INFO_REQUIRED') THEN
        RAISE EXCEPTION 'Invalid business verification status: %', p_status;
    END IF;

    IF v_jwt_role <> 'service_role' AND NOT (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        IF v_admin IS NULL OR NOT public.has_admin_permission(v_admin, 'MANAGE_BUSINESSES') THEN
            RAISE EXCEPTION 'Forbidden: MANAGE_BUSINESSES permission is required.';
        END IF;
    END IF;

    SELECT id, owner_id, business_name INTO v_biz
    FROM public.business_profiles
    WHERE id = p_business_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Business profile not found.';
    END IF;

    IF v_admin IS NOT NULL AND v_biz.owner_id = v_admin THEN
        RAISE EXCEPTION 'Conflict of interest: administrators cannot verify their own business shop.';
    END IF;

    UPDATE public.business_profiles
    SET verification_status = v_status::public.business_verification_status_enum,
        verification_notes = COALESCE(p_notes, verification_notes),
        approved_at = CASE WHEN v_status = 'APPROVED' THEN NOW() ELSE approved_at END
    WHERE id = p_business_id;

    IF v_status = 'APPROVED' THEN
        PERFORM pg_catalog.set_config('vybe.trusted_badge_rpc', 'true', true);
        UPDATE public.profiles
        SET is_verified_business = TRUE,
            badge_type = COALESCE(badge_type, 'SHOP'),
            badge_approval_status = COALESCE(NULLIF(badge_approval_status, 'NONE'), 'ACCEPTED'),
            badge_display_status = COALESCE(badge_display_status, 'ACCEPTED'),
            updated_at = NOW()
        WHERE id = v_biz.owner_id;
        PERFORM pg_catalog.set_config('vybe.trusted_badge_rpc', 'false', true);
    ELSIF v_status = 'REJECTED' THEN
        PERFORM pg_catalog.set_config('vybe.trusted_badge_rpc', 'true', true);
        UPDATE public.profiles
        SET is_verified_business = FALSE,
            updated_at = NOW()
        WHERE id = v_biz.owner_id;
        PERFORM pg_catalog.set_config('vybe.trusted_badge_rpc', 'false', true);
    END IF;

    IF v_admin IS NOT NULL THEN
        SELECT COALESCE(au.email, p.email, 'admin') INTO v_admin_email
        FROM public.profiles p
        LEFT JOIN public.admin_users au ON au.user_id = p.id
        WHERE p.id = v_admin
        LIMIT 1;
    END IF;

    INSERT INTO public.admin_audit_logs (
        admin_id, admin_email, action, target_type, target_id, details
    ) VALUES (
        v_admin,
        v_admin_email,
        'BUSINESS_VERIFY_' || v_status,
        'BUSINESS_PROFILES',
        p_business_id::text,
        pg_catalog.jsonb_build_object('ownerId', v_biz.owner_id, 'businessName', v_biz.business_name, 'notes', p_notes)
    );

    INSERT INTO public.notifications (
        recipient_id, actor_id, type, title, message, target_id
    ) VALUES (
        v_biz.owner_id,
        v_admin,
        'BUSINESS_VERIFICATION_UPDATE',
        CASE WHEN v_status = 'APPROVED' THEN 'Shop Verified!' ELSE 'Shop Verification Update' END,
        CASE
            WHEN v_status = 'APPROVED' THEN 'Your business shop "' || v_biz.business_name || '" has been verified by VYBE Command Center.'
            ELSE 'Your shop "' || v_biz.business_name || '" status is now ' || v_status || COALESCE(': ' || NULLIF(BTRIM(COALESCE(p_notes, '')), ''), '.')
        END,
        p_business_id::text
    );

    RETURN pg_catalog.jsonb_build_object(
        'success', TRUE,
        'business_id', p_business_id,
        'status', v_status
    );
END;
$$;

REVOKE ALL ON FUNCTION public.admin_review_business_application(UUID, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_review_business_application(UUID, TEXT, TEXT) TO authenticated, service_role;

-- 8F. Owner-Only Staff Role Assignment RPC (resolves email automatically, enforces valid enum)
CREATE OR REPLACE FUNCTION public.admin_set_staff_role(
    p_target_user_id UUID,
    p_role TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_admin UUID := auth.uid();
    v_req_role TEXT := UPPER(BTRIM(COALESCE(p_role, '')));
    v_profile_role TEXT;
    v_sub_role TEXT;
    v_target_email TEXT;
    v_admin_email TEXT := 'owner';
BEGIN
    IF v_jwt_role <> 'service_role' AND NOT (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        IF v_admin IS NULL OR NOT public.has_admin_permission(v_admin, 'MANAGE_STAFF') THEN
            RAISE EXCEPTION 'Forbidden: Only OWNER_ADMIN may assign or revoke staff roles.';
        END IF;
        IF v_admin = p_target_user_id THEN
            RAISE EXCEPTION 'Security Policy: Administrators cannot modify their own staff role.';
        END IF;
    END IF;

    SELECT COALESCE(p.email, u.email, COALESCE(p.username, 'member') || '@vybe.local')
    INTO v_target_email
    FROM public.profiles p
    LEFT JOIN auth.users u ON u.id = p.id
    WHERE p.id = p_target_user_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Target user profile not found.';
    END IF;

    IF v_req_role IN ('OWNER_ADMIN', 'SUPER_ADMIN') THEN
        v_profile_role := 'ADMIN';
        v_sub_role := 'OWNER_ADMIN';
    ELSIF v_req_role IN ('ADMIN', 'MODERATOR') THEN
        v_profile_role := CASE WHEN v_req_role = 'ADMIN' THEN 'ADMIN' ELSE 'MODERATOR' END;
        v_sub_role := 'MODERATOR';
    ELSIF v_req_role = 'SUPPORT_ADMIN' THEN
        v_profile_role := 'MODERATOR';
        v_sub_role := 'SUPPORT_ADMIN';
    ELSIF v_req_role = 'ANALYST' THEN
        v_profile_role := 'MODERATOR';
        v_sub_role := 'ANALYST';
    ELSIF v_req_role IN ('USER', 'CREATOR', 'BUSINESS_OWNER', 'VERIFIED_PUBLIC_FIGURE', 'REVOKE') THEN
        v_profile_role := CASE WHEN v_req_role = 'REVOKE' THEN 'USER' ELSE v_req_role END;
        v_sub_role := NULL;
    ELSE
        RAISE EXCEPTION 'Unsupported role: %', p_role;
    END IF;

    PERFORM pg_catalog.set_config('vybe.trusted_admin_rpc', 'true', true);
    UPDATE public.profiles
    SET role = v_profile_role::public.user_role_enum,
        updated_at = NOW()
    WHERE id = p_target_user_id;
    PERFORM pg_catalog.set_config('vybe.trusted_admin_rpc', 'false', true);

    IF v_sub_role IS NOT NULL THEN
        INSERT INTO public.admin_users (
            user_id, email, role, is_active, assigned_by, updated_at
        ) VALUES (
            p_target_user_id,
            LOWER(v_target_email),
            v_sub_role::public.admin_sub_role_enum,
            TRUE,
            v_admin,
            NOW()
        )
        ON CONFLICT (user_id) DO UPDATE SET
            email = COALESCE(NULLIF(EXCLUDED.email, ''), public.admin_users.email),
            role = EXCLUDED.role,
            is_active = TRUE,
            assigned_by = EXCLUDED.assigned_by,
            updated_at = NOW();
    ELSE
        UPDATE public.admin_users
        SET is_active = FALSE,
            updated_at = NOW()
        WHERE user_id = p_target_user_id;
    END IF;

    IF v_admin IS NOT NULL THEN
        SELECT COALESCE(au.email, p.email, 'owner') INTO v_admin_email
        FROM public.profiles p
        LEFT JOIN public.admin_users au ON au.user_id = p.id
        WHERE p.id = v_admin
        LIMIT 1;
    END IF;

    INSERT INTO public.admin_audit_logs (
        admin_id, admin_email, action, target_type, target_id, details
    ) VALUES (
        v_admin,
        v_admin_email,
        'UPDATE_ROLE',
        'ADMIN_USERS',
        p_target_user_id::text,
        pg_catalog.jsonb_build_object('requestedRole', v_req_role, 'profileRole', v_profile_role, 'adminSubRole', v_sub_role)
    );

    RETURN pg_catalog.jsonb_build_object(
        'success', TRUE,
        'user_id', p_target_user_id,
        'role', COALESCE(v_sub_role, v_profile_role),
        'profile_role', v_profile_role
    );
END;
$$;

REVOKE ALL ON FUNCTION public.admin_set_staff_role(UUID, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_set_staff_role(UUID, TEXT) TO authenticated, service_role;

-- ============================================================================
-- 9. ENHANCED DASHBOARD METRICS & REAL TIME-SERIES ANALYTICS RPC
-- ============================================================================
CREATE OR REPLACE FUNCTION public.get_admin_dashboard_metrics()
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_total_users BIGINT := 0;
    v_dau BIGINT := 0;
    v_wau BIGINT := 0;
    v_mau BIGINT := 0;
    v_new_today BIGINT := 0;
    v_new_week BIGINT := 0;
    v_suspended BIGINT := 0;
    v_banned BIGINT := 0;
    v_verified BIGINT := 0;
    v_vip BIGINT := 0;
    v_official BIGINT := 0;
    v_total_posts BIGINT := 0;
    v_unfiltered BIGINT := 0;
    v_total_likes BIGINT := 0;
    v_total_comments BIGINT := 0;
    v_total_saves BIGINT := 0;
    v_total_stories BIGINT := 0;
    v_total_reports BIGINT := 0;
    v_pending_reports BIGINT := 0;
    v_verification_pending BIGINT := 0;
    v_circle_reports_open BIGINT := 0;
    v_opp_reports_open BIGINT := 0;
    v_open_tickets BIGINT := 0;
    v_pending_appeals BIGINT := 0;
    v_business_pending BIGINT := 0;
    v_circles BIGINT := 0;
    v_circle_posts BIGINT := 0;
    v_growth_programs BIGINT := 0;
    v_projects BIGINT := 0;
    v_opportunities BIGINT := 0;
    v_applications BIGINT := 0;
    v_audio_tracks BIGINT := 0;
    v_active_devices BIGINT := 0;
    v_live_rooms BIGINT := 0;
    v_polls BIGINT := 0;
    v_capsules BIGINT := 0;
    v_double_takes BIGINT := 0;
    v_crossed_paths BIGINT := 0;
BEGIN
    IF v_jwt_role <> 'service_role'
       AND NOT (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        IF v_caller IS NULL OR NOT public.has_admin_permission(v_caller, 'VIEW_DASHBOARD') THEN
            RAISE EXCEPTION 'Forbidden: Active administrator verification required.';
        END IF;
    END IF;

    SELECT
        COUNT(*)::BIGINT,
        COUNT(*) FILTER (WHERE last_seen_at >= NOW() - INTERVAL '1 day')::BIGINT,
        COUNT(*) FILTER (WHERE last_seen_at >= NOW() - INTERVAL '7 days')::BIGINT,
        COUNT(*) FILTER (WHERE last_seen_at >= NOW() - INTERVAL '30 days')::BIGINT,
        COUNT(*) FILTER (WHERE created_at >= NOW() - INTERVAL '1 day')::BIGINT,
        COUNT(*) FILTER (WHERE created_at >= NOW() - INTERVAL '7 days')::BIGINT,
        COUNT(*) FILTER (WHERE COALESCE(is_suspended, FALSE) = TRUE)::BIGINT,
        COUNT(*) FILTER (WHERE COALESCE(is_banned, FALSE) = TRUE)::BIGINT,
        COUNT(*) FILTER (WHERE COALESCE(is_verified, FALSE) = TRUE)::BIGINT,
        COUNT(*) FILTER (WHERE COALESCE(is_vip, FALSE) = TRUE)::BIGINT,
        COUNT(*) FILTER (WHERE COALESCE(is_worker, FALSE) = TRUE)::BIGINT
    INTO
        v_total_users, v_dau, v_wau, v_mau, v_new_today, v_new_week,
        v_suspended, v_banned, v_verified, v_vip, v_official
    FROM public.profiles;

    SELECT
        COUNT(*)::BIGINT,
        COUNT(*) FILTER (WHERE COALESCE(is_unfiltered, FALSE) = TRUE)::BIGINT,
        COALESCE(SUM(COALESCE(likes_count, 0)), 0)::BIGINT,
        COALESCE(SUM(COALESCE(comments_count, 0)), 0)::BIGINT,
        COALESCE(SUM(COALESCE(saves_count, 0)), 0)::BIGINT
    INTO v_total_posts, v_unfiltered, v_total_likes, v_total_comments, v_total_saves
    FROM public.posts;

    SELECT COUNT(*)::BIGINT INTO v_total_stories FROM public.stories;
    SELECT COUNT(*)::BIGINT INTO v_total_reports FROM public.reports;
    SELECT COUNT(*)::BIGINT INTO v_pending_reports
    FROM public.reports WHERE UPPER(COALESCE(status::text, 'OPEN')) IN ('OPEN', 'PENDING', 'INVESTIGATING');
    SELECT COUNT(*)::BIGINT INTO v_verification_pending
    FROM public.verification_requests WHERE UPPER(COALESCE(status, 'PENDING')) = 'PENDING';
    SELECT COUNT(*)::BIGINT INTO v_circle_reports_open
    FROM public.community_reports WHERE UPPER(COALESCE(status, 'OPEN')) = 'OPEN';
    SELECT COUNT(*)::BIGINT INTO v_opp_reports_open
    FROM public.opportunity_reports WHERE UPPER(COALESCE(status, 'OPEN')) = 'OPEN';
    SELECT COUNT(*)::BIGINT INTO v_open_tickets
    FROM public.support_tickets WHERE status IN ('OPEN', 'IN_PROGRESS', 'WAITING_USER');
    SELECT COUNT(*)::BIGINT INTO v_pending_appeals
    FROM public.moderation_appeals WHERE status IN ('PENDING', 'UNDER_REVIEW');
    SELECT COUNT(*)::BIGINT INTO v_business_pending
    FROM public.business_profiles WHERE UPPER(COALESCE(verification_status::text, 'PENDING')) IN ('PENDING', 'UNDER_REVIEW');

    SELECT COUNT(*)::BIGINT INTO v_circles FROM public.communities;
    SELECT COUNT(*)::BIGINT INTO v_circle_posts FROM public.community_posts;
    SELECT COUNT(*)::BIGINT INTO v_growth_programs FROM public.growth_programs;
    SELECT COUNT(*)::BIGINT INTO v_projects FROM public.projects;
    SELECT COUNT(*)::BIGINT INTO v_opportunities FROM public.opportunities;
    SELECT COUNT(*)::BIGINT INTO v_applications FROM public.opportunity_applications;
    SELECT COUNT(*)::BIGINT INTO v_audio_tracks FROM public.audio_tracks WHERE is_active = TRUE;
    SELECT COUNT(*)::BIGINT INTO v_active_devices FROM public.user_device_tokens WHERE is_active = TRUE;
    SELECT COUNT(*)::BIGINT INTO v_live_rooms FROM public.rooms WHERE is_active = TRUE;
    SELECT COUNT(*)::BIGINT INTO v_polls FROM public.audience_pools;
    SELECT COUNT(*)::BIGINT INTO v_capsules FROM public.time_capsules;
    SELECT COUNT(*)::BIGINT INTO v_double_takes FROM public.double_takes;
    SELECT COUNT(*)::BIGINT INTO v_crossed_paths FROM public.crossed_paths;

    RETURN pg_catalog.jsonb_build_object(
        'users', pg_catalog.jsonb_build_object(
            'total', v_total_users,
            'dau', v_dau,
            'wau', v_wau,
            'mau', v_mau,
            'newToday', v_new_today,
            'newWeek', v_new_week,
            'suspended', v_suspended,
            'banned', v_banned,
            'verified', v_verified,
            'vip', v_vip,
            'official', v_official
        ),
        'content', pg_catalog.jsonb_build_object(
            'totalPosts', v_total_posts,
            'unfiltered', v_unfiltered,
            'standardPosts', GREATEST(0, v_total_posts - v_unfiltered),
            'stories', v_total_stories,
            'totalLikes', v_total_likes,
            'totalComments', v_total_comments,
            'totalSaves', v_total_saves,
            'totalShares', 0
        ),
        'moderation', pg_catalog.jsonb_build_object(
            'totalReports', v_total_reports,
            'pendingReports', v_pending_reports,
            'verificationPending', v_verification_pending,
            'circleReportsOpen', v_circle_reports_open,
            'opportunityReportsOpen', v_opp_reports_open,
            'openTickets', v_open_tickets,
            'pendingAppeals', v_pending_appeals,
            'businessPending', v_business_pending
        ),
        'ecosystem', pg_catalog.jsonb_build_object(
            'circles', v_circles,
            'circlePosts', v_circle_posts,
            'growthPrograms', v_growth_programs,
            'projects', v_projects,
            'opportunities', v_opportunities,
            'applications', v_applications,
            'audioTracks', v_audio_tracks
        ),
        'push', pg_catalog.jsonb_build_object(
            'activeDevices', v_active_devices
        ),
        'experiences', pg_catalog.jsonb_build_object(
            'liveRooms', v_live_rooms,
            'polls', v_polls,
            'capsules', v_capsules,
            'doubleTakes', v_double_takes,
            'crossedPaths', v_crossed_paths
        )
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.get_admin_analytics_timeseries(p_days INT DEFAULT 14)
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
    v_days INT := GREATEST(3, LEAST(90, COALESCE(p_days, 14)));
    v_series JSONB := '[]'::jsonb;
BEGIN
    IF v_jwt_role <> 'service_role'
       AND NOT (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        IF v_caller IS NULL OR NOT public.has_admin_permission(v_caller, 'VIEW_ANALYTICS') THEN
            RAISE EXCEPTION 'Forbidden: VIEW_ANALYTICS permission is required.';
        END IF;
    END IF;

    SELECT COALESCE(
        pg_catalog.jsonb_agg(
            pg_catalog.jsonb_build_object(
                'date', to_char(d.day, 'YYYY-MM-DD'),
                'signups', COALESCE((SELECT COUNT(*)::INT FROM public.profiles p WHERE p.created_at::date = d.day::date), 0),
                'activeUsers', COALESCE((SELECT COUNT(*)::INT FROM public.profiles p WHERE p.last_seen_at::date = d.day::date), 0),
                'posts', COALESCE((SELECT COUNT(*)::INT FROM public.posts po WHERE po.created_at::date = d.day::date), 0),
                'reports', COALESCE((SELECT COUNT(*)::INT FROM public.reports r WHERE r.created_at::date = d.day::date), 0),
                'tickets', COALESCE((SELECT COUNT(*)::INT FROM public.support_tickets st WHERE st.created_at::date = d.day::date), 0),
                'applications', COALESCE((SELECT COUNT(*)::INT FROM public.opportunity_applications oa WHERE oa.created_at::date = d.day::date), 0)
            )
            ORDER BY d.day ASC
        ),
        '[]'::jsonb
    )
    INTO v_series
    FROM pg_catalog.generate_series(
        (CURRENT_DATE - (v_days - 1) * INTERVAL '1 day')::date,
        CURRENT_DATE::date,
        INTERVAL '1 day'
    ) AS d(day);

    RETURN pg_catalog.jsonb_build_object(
        'days', v_days,
        'series', v_series
    );
END;
$$;

REVOKE ALL ON FUNCTION public.get_admin_analytics_timeseries(INT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_admin_analytics_timeseries(INT) TO authenticated, service_role;

-- ============================================================================
-- 10. REALTIME PUBLICATION REGISTRATION FOR NEW COMMAND CENTER QUEUES
-- ============================================================================
DO $$
DECLARE
    t TEXT;
BEGIN
    FOREACH t IN ARRAY ARRAY['support_tickets', 'support_ticket_messages', 'moderation_appeals', 'notification_campaigns']
    LOOP
        BEGIN
            IF NOT EXISTS (
                SELECT 1 FROM pg_publication_tables
                WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = t
            ) THEN
                EXECUTE format('ALTER PUBLICATION supabase_realtime ADD TABLE public.%I', t);
            END IF;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END LOOP;
END $$;

COMMIT;
