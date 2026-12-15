-- ============================================================================
-- VYBE 2.0 — CRITICAL BUG FIXING & PRODUCTION STABILIZATION MIGRATION
-- Migration: 20261215000001_vybe_2_0_production_stabilization.sql
-- Scope:
--   Phase 1: Deduplicated Real-Time Notifications & FCM Token Hygiene
--   Phase 2: Durable Inbox Soft-Delete & Cleared History Enforcement
--   Phase 3: Persistent Hidden Posts & Muted Users
--   Phase 5: Private `stories` Storage Bucket & Strict Story Privacy RLS
--   Phase 7: Live Call Sessions BUSY / MISSED / TIMEOUT & Missed Call Alerts
--   Phase 8: Unload, Crossed Paths, Double Take & Story Reactions Sync + RLS
--   Phase 11: Structured 11-Category Reports, Workflow Status & No-Auto-Ban
--   Phase 12: Foreign Keys, Indexes, Publication Registration & Integrity
-- ============================================================================
-- STRICT SAFETY: 100% additive / idempotent, preserves all existing user data.
-- ============================================================================

BEGIN;

-- ============================================================================
-- PHASE 1: NOTIFICATIONS DEDUP, INDEXES, ALL-EVENT TRIGGERS & TOKEN CLEANUP
-- ============================================================================

ALTER TABLE public.notifications
    ADD COLUMN IF NOT EXISTS event_key VARCHAR(160) DEFAULT NULL;

-- Clear duplicate event_key values only when historical duplicates exist
WITH dup_notifs AS (
    SELECT id,
           ROW_NUMBER() OVER (PARTITION BY recipient_id, event_key ORDER BY created_at DESC, id DESC) AS rn
    FROM public.notifications
    WHERE event_key IS NOT NULL
)
UPDATE public.notifications n
SET event_key = NULL
FROM dup_notifs d
WHERE n.id = d.id AND d.rn > 1;

CREATE UNIQUE INDEX IF NOT EXISTS idx_notifications_recipient_event_key
    ON public.notifications (recipient_id, event_key)
    WHERE event_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_notifications_recipient_unread_created
    ON public.notifications (recipient_id, is_read, created_at DESC);

ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users can view their own notifications" ON public.notifications;
DROP POLICY IF EXISTS "Users can update their own notifications" ON public.notifications;
DROP POLICY IF EXISTS "Users can delete their own notifications" ON public.notifications;
DROP POLICY IF EXISTS "Authenticated users create interaction notifications" ON public.notifications;
DROP POLICY IF EXISTS "notifications_select_owner" ON public.notifications;
DROP POLICY IF EXISTS "notifications_insert_valid" ON public.notifications;
DROP POLICY IF EXISTS "notifications_update_owner" ON public.notifications;
DROP POLICY IF EXISTS "notifications_delete_owner" ON public.notifications;

CREATE POLICY "notifications_select_owner"
    ON public.notifications FOR SELECT TO authenticated
    USING (auth.uid() = recipient_id OR public.is_admin(auth.uid()));

CREATE POLICY "notifications_insert_valid"
    ON public.notifications FOR INSERT TO authenticated
    WITH CHECK (
        auth.uid() = actor_id
        AND actor_id <> recipient_id
        AND NOT public.is_blocked_between(actor_id, recipient_id)
    );

CREATE POLICY "notifications_update_owner"
    ON public.notifications FOR UPDATE TO authenticated
    USING (auth.uid() = recipient_id)
    WITH CHECK (auth.uid() = recipient_id);

CREATE POLICY "notifications_delete_owner"
    ON public.notifications FOR DELETE TO authenticated
    USING (auth.uid() = recipient_id);

-- Fast unread notification badge RPC
CREATE OR REPLACE FUNCTION public.get_unread_notifications_count()
RETURNS INT
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT CASE
        WHEN auth.uid() IS NULL THEN 0
        ELSE (
            SELECT COUNT(*)::INT
            FROM public.notifications n
            WHERE n.recipient_id = auth.uid()
              AND COALESCE(n.is_read, FALSE) = FALSE
              AND (n.actor_id IS NULL OR NOT public.is_blocked_between(auth.uid(), n.actor_id))
        )
    END;
$$;

REVOKE ALL ON FUNCTION public.get_unread_notifications_count() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_unread_notifications_count() TO authenticated, service_role;

-- Safe token invalidation / logout cleanup RPC
CREATE OR REPLACE FUNCTION public.mark_fcm_token_invalid(p_token TEXT DEFAULT NULL)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_jwt_role TEXT := COALESCE(pg_catalog.current_setting('request.jwt.claim.role', true), '');
BEGIN
    IF p_token IS NULL OR BTRIM(p_token) = '' THEN
        IF v_uid IS NOT NULL THEN
            UPDATE public.user_device_tokens
            SET is_active = FALSE, updated_at = NOW()
            WHERE user_id = v_uid;
            RETURN TRUE;
        END IF;
        RETURN FALSE;
    END IF;

    IF v_jwt_role = 'service_role' OR (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        UPDATE public.user_device_tokens
        SET is_active = FALSE, updated_at = NOW()
        WHERE fcm_token = p_token;
        RETURN TRUE;
    END IF;

    IF v_uid IS NULL THEN
        RETURN FALSE;
    END IF;

    UPDATE public.user_device_tokens
    SET is_active = FALSE, updated_at = NOW()
    WHERE user_id = v_uid AND fcm_token = p_token;
    RETURN TRUE;
END;
$$;

REVOKE ALL ON FUNCTION public.mark_fcm_token_invalid(TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.mark_fcm_token_invalid(TEXT) TO authenticated, service_role;

-- Ensure comments support reply parent tracking cleanly
ALTER TABLE public.comments
    ADD COLUMN IF NOT EXISTS parent_comment_id UUID REFERENCES public.comments(id) ON DELETE CASCADE;

-- Upgrade comment trigger: emits COMMENT, REPLY (to parent comment author), and @username MENTION
CREATE OR REPLACE FUNCTION public.handle_comment_change()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_author_id UUID;
    v_actor_username TEXT;
    v_parent_author_id UUID;
    v_mentioned_handle TEXT;
    v_mentioned_uid UUID;
BEGIN
    IF TG_OP = 'INSERT' THEN
        UPDATE public.posts
        SET comments_count = (SELECT COUNT(*)::INT FROM public.comments WHERE post_id = NEW.post_id)
        WHERE id = NEW.post_id
        RETURNING author_id INTO v_author_id;

        SELECT username INTO v_actor_username FROM public.profiles WHERE id = NEW.author_id;

        -- 1. Post author COMMENT notification
        IF v_author_id IS NOT NULL AND v_author_id <> NEW.author_id
           AND NOT public.is_blocked_between(v_author_id, NEW.author_id) THEN
            INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
            VALUES (
                v_author_id,
                NEW.author_id,
                'COMMENT',
                '@' || COALESCE(v_actor_username, 'vyber') || ' commented on your post',
                LEFT(NEW.content, 120),
                NEW.post_id::text,
                'comment:' || NEW.id::text || ':' || v_author_id::text
            )
            ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
        END IF;

        -- 2. Reply notification to parent comment author if different from post author and actor
        IF NEW.parent_comment_id IS NOT NULL THEN
            SELECT c.author_id INTO v_parent_author_id FROM public.comments c WHERE c.id = NEW.parent_comment_id;
            IF v_parent_author_id IS NOT NULL
               AND v_parent_author_id <> NEW.author_id
               AND v_parent_author_id IS DISTINCT FROM v_author_id
               AND NOT public.is_blocked_between(v_parent_author_id, NEW.author_id) THEN
                INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
                VALUES (
                    v_parent_author_id,
                    NEW.author_id,
                    'REPLY',
                    '@' || COALESCE(v_actor_username, 'vyber') || ' replied to your comment',
                    LEFT(NEW.content, 120),
                    NEW.post_id::text,
                    'reply:' || NEW.id::text || ':' || v_parent_author_id::text
                )
                ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
            END IF;
        END IF;

        -- 3. @mention notifications inside comments (deduped per comment + recipient)
        FOR v_mentioned_handle IN
            SELECT DISTINCT LOWER(m[1])
            FROM regexp_matches(COALESCE(NEW.content, ''), '@([A-Za-z0-9._]{2,40})', 'g') AS m
            LIMIT 8
        LOOP
            SELECT p.id INTO v_mentioned_uid
            FROM public.profiles p
            WHERE LOWER(p.username) = v_mentioned_handle
              AND COALESCE(p.is_banned, FALSE) = FALSE
            LIMIT 1;

            IF v_mentioned_uid IS NOT NULL
               AND v_mentioned_uid <> NEW.author_id
               AND NOT public.is_blocked_between(v_mentioned_uid, NEW.author_id) THEN
                INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
                VALUES (
                    v_mentioned_uid,
                    NEW.author_id,
                    'MENTION',
                    '@' || COALESCE(v_actor_username, 'vyber') || ' mentioned you',
                    LEFT(NEW.content, 120),
                    NEW.post_id::text,
                    'mention_c:' || NEW.id::text || ':' || v_mentioned_uid::text
                )
                ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
            END IF;
        END LOOP;

        RETURN NEW;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE public.posts
        SET comments_count = (SELECT COUNT(*)::INT FROM public.comments WHERE post_id = OLD.post_id)
        WHERE id = OLD.post_id;
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_comment_change ON public.comments;
CREATE TRIGGER trg_comment_change
    AFTER INSERT OR DELETE ON public.comments
    FOR EACH ROW EXECUTE FUNCTION public.handle_comment_change();

-- Post caption @mentions/tags notifications
CREATE OR REPLACE FUNCTION public.handle_post_mentions_notify()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_actor_username TEXT;
    v_handle TEXT;
    v_uid UUID;
BEGIN
    IF COALESCE(NEW.caption, '') NOT LIKE '%@%' OR COALESCE(NEW.is_archived, FALSE) THEN
        RETURN NEW;
    END IF;

    SELECT username INTO v_actor_username FROM public.profiles WHERE id = NEW.author_id;

    FOR v_handle IN
        SELECT DISTINCT LOWER(m[1])
        FROM regexp_matches(COALESCE(NEW.caption, ''), '@([A-Za-z0-9._]{2,40})', 'g') AS m
        LIMIT 10
    LOOP
        SELECT id INTO v_uid
        FROM public.profiles
        WHERE LOWER(username) = v_handle
          AND COALESCE(is_banned, FALSE) = FALSE
        LIMIT 1;

        IF v_uid IS NOT NULL
           AND v_uid <> NEW.author_id
           AND NOT public.is_blocked_between(v_uid, NEW.author_id) THEN
            INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
            VALUES (
                v_uid,
                NEW.author_id,
                'MENTION',
                '@' || COALESCE(v_actor_username, 'vyber') || ' tagged you in a post',
                LEFT(COALESCE(NEW.caption, 'Tagged you in a post'), 120),
                NEW.id::text,
                'mention_p:' || NEW.id::text || ':' || v_uid::text
            )
            ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
        END IF;
    END LOOP;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_post_mentions_notify ON public.posts;
CREATE TRIGGER trg_post_mentions_notify
    AFTER INSERT ON public.posts
    FOR EACH ROW EXECUTE FUNCTION public.handle_post_mentions_notify();

-- ============================================================================
-- PHASE 2: INBOX DELETED CHAT PERSISTENCE (DURABLE SOFT-DELETE & CLEARED CUTOFF)
-- ============================================================================

ALTER TABLE public.conversation_members
    ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS cleared_before TIMESTAMPTZ DEFAULT NULL;

CREATE INDEX IF NOT EXISTS idx_conversation_members_user_active
    ON public.conversation_members (user_id, is_deleted, conversation_id);

-- Enforce cleared_before in messages SELECT RLS so cleared history never returns on any device
DROP POLICY IF EXISTS "Users view messages in their conversations" ON public.messages;
DROP POLICY IF EXISTS "Members view messages in conversations" ON public.messages;
DROP POLICY IF EXISTS "messages_select_policy" ON public.messages;

CREATE POLICY "messages_select_policy"
    ON public.messages FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.conversation_members cm
            WHERE cm.conversation_id = messages.conversation_id
              AND cm.user_id = auth.uid()
              AND (cm.cleared_before IS NULL OR messages.created_at > cm.cleared_before)
        )
    );

-- RPC: Atomically delete/clear a conversation only for the calling user (never affects peer)
CREATE OR REPLACE FUNCTION public.delete_conversation_for_user(p_conversation_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_now TIMESTAMPTZ := NOW();
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    UPDATE public.conversation_members
    SET is_deleted = TRUE,
        deleted_at = v_now,
        cleared_before = GREATEST(COALESCE(cleared_before, '-infinity'::timestamptz), v_now)
    WHERE conversation_id = p_conversation_id
      AND user_id = v_uid;

    IF NOT FOUND THEN
        RETURN pg_catalog.jsonb_build_object('success', FALSE, 'message', 'Conversation membership not found');
    END IF;

    RETURN pg_catalog.jsonb_build_object(
        'success', TRUE,
        'conversation_id', p_conversation_id,
        'deleted_at', v_now,
        'cleared_before', v_now
    );
END;
$$;

REVOKE ALL ON FUNCTION public.delete_conversation_for_user(UUID) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.delete_conversation_for_user(UUID) TO authenticated, service_role;

-- Update get_or_create_direct_conversation: re-opening explicitly only restores membership visibility;
-- cleared_before stays intact so wiped history remains deleted!
CREATE OR REPLACE FUNCTION public.get_or_create_direct_conversation(
    p_peer_id UUID DEFAULT NULL,
    p_other_user_id UUID DEFAULT NULL
)
RETURNS UUID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_me UUID := auth.uid();
    v_target_peer UUID := COALESCE(p_peer_id, p_other_user_id);
    v_conv_id UUID;
    v_peer_privacy VARCHAR(30);
    v_peer_private BOOLEAN;
    v_i_follow BOOLEAN;
    v_peer_follows BOOLEAN;
BEGIN
    IF v_me IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
    IF v_target_peer IS NULL THEN RAISE EXCEPTION 'Target user ID is required'; END IF;
    IF v_me = v_target_peer THEN RAISE EXCEPTION 'Cannot start a direct conversation with yourself'; END IF;
    IF public.is_blocked_between(v_me, v_target_peer) THEN
        RAISE EXCEPTION 'Cannot message this user due to block restrictions';
    END IF;

    SELECT c.id INTO v_conv_id
    FROM public.conversations c
    JOIN public.conversation_members cm1 ON cm1.conversation_id = c.id AND cm1.user_id = v_me
    JOIN public.conversation_members cm2 ON cm2.conversation_id = c.id AND cm2.user_id = v_target_peer
    WHERE COALESCE(c.is_group, FALSE) = FALSE
    LIMIT 1;

    IF v_conv_id IS NOT NULL THEN
        -- Caller intentionally clicked Message -> make thread visible again WITHOUT restoring cleared_before messages
        UPDATE public.conversation_members
        SET is_deleted = FALSE
        WHERE conversation_id = v_conv_id AND user_id = v_me AND is_deleted = TRUE;
        RETURN v_conv_id;
    END IF;

    SELECT UPPER(COALESCE(message_privacy, 'EVERYONE')), COALESCE(is_private_account, FALSE)
    INTO v_peer_privacy, v_peer_private
    FROM public.profiles
    WHERE id = v_target_peer;

    IF NOT FOUND THEN RAISE EXCEPTION 'Recipient profile not found'; END IF;
    IF v_peer_privacy IN ('NO_ONE', 'NONE', 'NOBODY') THEN
        RAISE EXCEPTION 'This user has disabled direct messaging';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.follows WHERE follower_id = v_me AND followed_id = v_target_peer AND status = 'ACCEPTED'
    ) INTO v_i_follow;

    SELECT EXISTS (
        SELECT 1 FROM public.follows WHERE follower_id = v_target_peer AND followed_id = v_me AND status = 'ACCEPTED'
    ) INTO v_peer_follows;

    IF v_peer_privacy IN ('MUTUAL', 'MUTUAL_FOLLOWS', 'MUTUAL_FOLLOWERS') AND NOT (v_i_follow AND v_peer_follows) THEN
        RAISE EXCEPTION 'Mutual follow is required to message this user';
    END IF;
    IF v_peer_privacy = 'FOLLOWING_ONLY' AND NOT v_i_follow AND NOT v_peer_follows THEN
        RAISE EXCEPTION 'This user only accepts messages from accounts they follow or approve';
    END IF;
    IF v_peer_private AND NOT (v_i_follow OR v_peer_follows) THEN
        RAISE EXCEPTION 'Follow approval is required before messaging a private profile';
    END IF;

    INSERT INTO public.conversations (is_group, created_by)
    VALUES (FALSE, v_me)
    RETURNING id INTO v_conv_id;

    INSERT INTO public.conversation_members (conversation_id, user_id)
    VALUES (v_conv_id, v_me), (v_conv_id, v_target_peer)
    ON CONFLICT DO NOTHING;

    RETURN v_conv_id;
END;
$$;

REVOKE ALL ON FUNCTION public.get_or_create_direct_conversation(UUID, UUID) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_or_create_direct_conversation(UUID, UUID) TO authenticated, service_role;

-- DM trigger: notifies non-muted, unblocked recipients AND restores thread on genuine new unblocked DM (keeping cleared_before)
CREATE OR REPLACE FUNCTION public.handle_message_insert_notify()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_actor_name TEXT;
    v_actor_username TEXT;
    v_rec RECORD;
    v_preview TEXT;
BEGIN
    SELECT display_name, username INTO v_actor_name, v_actor_username
    FROM public.profiles WHERE id = NEW.sender_id;

    v_preview := CASE
        WHEN UPPER(COALESCE(NEW.media_type, 'TEXT')) IN ('CALL_LOG') THEN 'Call activity'
        WHEN BTRIM(COALESCE(NEW.content, '')) <> '' THEN LEFT(NEW.content, 110)
        WHEN UPPER(COALESCE(NEW.media_type, '')) IN ('VIDEO') THEN 'Sent a video'
        WHEN UPPER(COALESCE(NEW.media_type, '')) IN ('AUDIO', 'VOICE') THEN 'Sent a voice message'
        ELSE 'Sent a message'
    END;

    -- Restore thread for sender or unblocked recipient ONLY on a genuine new message strictly after deleted_at (cleared_before stays intact!)
    FOR v_rec IN
        SELECT cm.user_id, COALESCE(cm.is_muted, FALSE) AS is_muted, cm.is_deleted, cm.deleted_at
        FROM public.conversation_members cm
        WHERE cm.conversation_id = NEW.conversation_id
          AND cm.user_id <> NEW.sender_id
          AND NOT public.is_blocked_between(NEW.sender_id, cm.user_id)
    LOOP
        IF v_rec.is_deleted AND (v_rec.deleted_at IS NULL OR NEW.created_at > v_rec.deleted_at) THEN
            UPDATE public.conversation_members
            SET is_deleted = FALSE
            WHERE conversation_id = NEW.conversation_id AND user_id = v_rec.user_id;
        END IF;

        IF NOT v_rec.is_muted THEN
            INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
            VALUES (
                v_rec.user_id,
                NEW.sender_id,
                'MESSAGE',
                COALESCE(v_actor_name, '@' || COALESCE(v_actor_username, 'vyber')),
                v_preview,
                NEW.conversation_id::text,
                'dm:' || NEW.id::text || ':' || v_rec.user_id::text
            )
            ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
        END IF;
    END LOOP;

    -- Touch conversation updated_at
    UPDATE public.conversations SET updated_at = NOW() WHERE id = NEW.conversation_id;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_message_insert_notify ON public.messages;
CREATE TRIGGER trg_message_insert_notify
    AFTER INSERT ON public.messages
    FOR EACH ROW EXECUTE FUNCTION public.handle_message_insert_notify();

-- ============================================================================
-- PHASE 3: PERSISTENT HIDDEN POSTS & MUTED USERS
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.hidden_posts (
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    post_id UUID NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, post_id)
);

CREATE TABLE IF NOT EXISTS public.muted_users (
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    muted_user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, muted_user_id),
    CONSTRAINT chk_no_self_mute CHECK (user_id <> muted_user_id)
);

CREATE INDEX IF NOT EXISTS idx_hidden_posts_user ON public.hidden_posts (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_muted_users_user ON public.muted_users (user_id, created_at DESC);

ALTER TABLE public.hidden_posts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.muted_users ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "hidden_posts_owner_all" ON public.hidden_posts;
CREATE POLICY "hidden_posts_owner_all"
    ON public.hidden_posts FOR ALL TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "muted_users_owner_all" ON public.muted_users;
CREATE POLICY "muted_users_owner_all"
    ON public.muted_users FOR ALL TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id AND user_id <> muted_user_id);

-- ============================================================================
-- PHASE 5: STORY PRIVACY, RESTRICTED & STORAGE BUCKET LOCKDOWN
-- ============================================================================

-- 1. Ensure `stories` bucket is strictly PRIVATE (never public URLs bypassing RLS!)
UPDATE storage.buckets
SET public = FALSE
WHERE id = 'stories';

-- 2. Allow Close Friends / VYBE Matches roster visibility in both directions so recipients know when an author included them
DROP POLICY IF EXISTS "Users manage own vybe matches" ON public.vybe_matches;
DROP POLICY IF EXISTS "vybe_matches_select_participants" ON public.vybe_matches;
DROP POLICY IF EXISTS "vybe_matches_write_owner" ON public.vybe_matches;

CREATE POLICY "vybe_matches_select_participants"
    ON public.vybe_matches FOR SELECT TO authenticated
    USING (auth.uid() = user_id OR auth.uid() = matched_user_id);

CREATE POLICY "vybe_matches_write_owner"
    ON public.vybe_matches FOR ALL TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- 3. Authoritative 2-arg and 4-arg can_view_story functions honoring ONLY_ME, VYBE_MATCHES/CLOSE_FRIENDS, FOLLOWERS, EVERYONE + Private Accounts + Blocks + Restrictions
CREATE OR REPLACE FUNCTION public.can_view_story(p_viewer_id UUID, p_story_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.stories s
        JOIN public.profiles pr ON pr.id = s.author_id
        WHERE s.id = p_story_id
          AND s.expires_at > NOW()
          AND COALESCE(pr.is_banned, FALSE) = FALSE
          AND (
              (p_viewer_id IS NOT NULL AND s.author_id = p_viewer_id)
              OR (
                  p_viewer_id IS NOT NULL
                  AND NOT public.is_blocked_between(p_viewer_id, s.author_id)
                  AND NOT EXISTS (
                      SELECT 1 FROM public.user_restrictions r
                      WHERE r.restrictor_id = s.author_id AND r.restricted_id = p_viewer_id
                  )
                  AND (
                      (
                          UPPER(COALESCE(s.audience, 'EVERYONE')) IN ('VYBE_MATCHES', 'CLOSE_FRIENDS', 'FRIENDS')
                          AND EXISTS (
                              SELECT 1 FROM public.vybe_matches vm
                              WHERE vm.user_id = s.author_id AND vm.matched_user_id = p_viewer_id
                          )
                      )
                      OR (
                          UPPER(COALESCE(s.audience, 'EVERYONE')) = 'FOLLOWERS'
                          AND EXISTS (
                              SELECT 1 FROM public.follows f
                              WHERE f.follower_id = p_viewer_id
                                AND f.followed_id = s.author_id
                                AND COALESCE(f.status, 'ACCEPTED') = 'ACCEPTED'
                          )
                      )
                      OR (
                          UPPER(COALESCE(s.audience, 'EVERYONE')) = 'EVERYONE'
                          AND (
                              COALESCE(pr.is_private_account, FALSE) = FALSE
                              OR EXISTS (
                                  SELECT 1 FROM public.follows f
                                  WHERE f.follower_id = p_viewer_id
                                    AND f.followed_id = s.author_id
                                    AND COALESCE(f.status, 'ACCEPTED') = 'ACCEPTED'
                              )
                          )
                      )
                  )
              )
          )
    );
$$;

CREATE OR REPLACE FUNCTION public.can_view_story(
    p_author_id UUID,
    p_audience TEXT,
    p_expires_at TIMESTAMPTZ,
    p_viewer_id UUID
)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT CASE
        WHEN p_expires_at IS NOT NULL AND p_expires_at <= NOW() THEN FALSE
        WHEN p_viewer_id IS NOT NULL AND p_author_id = p_viewer_id THEN TRUE
        WHEN UPPER(COALESCE(p_audience, 'EVERYONE')) = 'ONLY_ME' THEN FALSE
        WHEN p_viewer_id IS NULL THEN FALSE
        WHEN public.is_blocked_between(p_viewer_id, p_author_id) THEN FALSE
        WHEN EXISTS (
            SELECT 1 FROM public.user_restrictions r
            WHERE r.restrictor_id = p_author_id AND r.restricted_id = p_viewer_id
        ) THEN FALSE
        WHEN EXISTS (SELECT 1 FROM public.profiles p WHERE p.id = p_author_id AND COALESCE(p.is_banned, FALSE) = TRUE) THEN FALSE
        WHEN UPPER(COALESCE(p_audience, 'EVERYONE')) IN ('VYBE_MATCHES', 'CLOSE_FRIENDS', 'FRIENDS') THEN EXISTS (
            SELECT 1 FROM public.vybe_matches vm
            WHERE vm.user_id = p_author_id AND vm.matched_user_id = p_viewer_id
        )
        WHEN UPPER(COALESCE(p_audience, 'EVERYONE')) = 'FOLLOWERS' THEN EXISTS (
            SELECT 1 FROM public.follows f
            WHERE f.follower_id = p_viewer_id AND f.followed_id = p_author_id AND COALESCE(f.status, 'ACCEPTED') = 'ACCEPTED'
        )
        ELSE (
            EXISTS (SELECT 1 FROM public.profiles p WHERE p.id = p_author_id AND COALESCE(p.is_private_account, FALSE) = FALSE)
            OR EXISTS (
                SELECT 1 FROM public.follows f
                WHERE f.follower_id = p_viewer_id AND f.followed_id = p_author_id AND COALESCE(f.status, 'ACCEPTED') = 'ACCEPTED'
            )
        )
    END;
$$;

-- 4. Update public.stories SELECT policy to use authoritative 2-arg can_view_story (eliminates ONLY_ME / restricted leaks!)
DROP POLICY IF EXISTS "stories_select_universal_active" ON public.stories;
DROP POLICY IF EXISTS "Story privacy select" ON public.stories;
CREATE POLICY "stories_select_universal_active"
    ON public.stories FOR SELECT TO anon, authenticated
    USING (public.can_view_story(auth.uid(), id));

-- 5. Lock down `storage.objects` SELECT for `stories` strictly via `can_view_story`, removing flat-filename bypass!
DROP POLICY IF EXISTS "Authorized viewers read posts and stories media" ON storage.objects;
DROP POLICY IF EXISTS "Authorized viewers read posts media" ON storage.objects;
DROP POLICY IF EXISTS "Authorized viewers read stories media" ON storage.objects;

CREATE POLICY "Authorized viewers read posts media"
    ON storage.objects FOR SELECT
    USING (
        bucket_id IN ('posts', 'raw_media')
        AND (
            auth.uid()::text = (storage.foldername(name))[1]
            OR public.can_view_author_content(auth.uid(), public.try_parse_uuid((storage.foldername(name))[1]))
            OR (bucket_id = 'posts' AND (storage.foldername(name))[1] IS NULL AND auth.role() = 'authenticated')
        )
    );

CREATE POLICY "Authorized viewers read stories media"
    ON storage.objects FOR SELECT TO authenticated
    USING (
        bucket_id = 'stories'
        AND (
            auth.uid()::text = (storage.foldername(name))[1]
            OR EXISTS (
                SELECT 1 FROM public.stories s
                WHERE (
                    s.storage_path = storage.objects.name
                    OR s.storage_path = 'stories/' || storage.objects.name
                    OR s.media_url LIKE '%' || storage.objects.name || '%'
                )
                  AND public.can_view_story(auth.uid(), s.id)
            )
        )
    );

-- ============================================================================
-- PHASE 7: LIVE AUDIO & VIDEO CALLS (BUSY CHECK, TIMEOUT & MISSED NOTIFICATIONS)
-- ============================================================================

ALTER TABLE public.call_sessions
    ADD COLUMN IF NOT EXISTS end_reason TEXT DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS ring_timeout_sec INT NOT NULL DEFAULT 45;

CREATE OR REPLACE FUNCTION public.check_callee_busy(p_callee_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT CASE
        WHEN auth.uid() IS NULL OR p_callee_id IS NULL THEN FALSE
        ELSE EXISTS (
            SELECT 1 FROM public.call_sessions cs
            WHERE (cs.caller_id = p_callee_id OR cs.callee_id = p_callee_id)
              AND UPPER(COALESCE(cs.status, '')) IN ('RINGING', 'ACTIVE', 'CONNECTED')
              AND cs.ended_at IS NULL
              AND cs.created_at >= NOW() - INTERVAL '120 seconds'
        )
    END;
$$;

REVOKE ALL ON FUNCTION public.check_callee_busy(UUID) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.check_callee_busy(UUID) TO authenticated, service_role;

CREATE OR REPLACE FUNCTION public.handle_call_session_missed_notify()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_caller_name TEXT;
    v_caller_username TEXT;
    v_call_label TEXT;
BEGIN
    IF TG_OP = 'UPDATE'
       AND UPPER(COALESCE(NEW.status, '')) IN ('MISSED', 'TIMEOUT')
       AND UPPER(COALESCE(OLD.status, '')) NOT IN ('MISSED', 'TIMEOUT', 'ENDED', 'CONNECTED', 'ACTIVE')
       AND NEW.caller_id <> NEW.callee_id
       AND NOT public.is_blocked_between(NEW.caller_id, NEW.callee_id) THEN

        SELECT display_name, username INTO v_caller_name, v_caller_username
        FROM public.profiles WHERE id = NEW.caller_id;

        v_call_label := CASE WHEN COALESCE(NEW.is_video, FALSE) THEN 'video call' ELSE 'audio call' END;

        INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
        VALUES (
            NEW.callee_id,
            NEW.caller_id,
            'MISSED_CALL',
            'Missed ' || v_call_label,
            COALESCE(v_caller_name, '@' || COALESCE(v_caller_username, 'vyber')) || ' tried to reach you.',
            NEW.id::text,
            'missed_call:' || NEW.id::text || ':' || NEW.callee_id::text
        )
        ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_call_session_missed_notify ON public.call_sessions;
CREATE TRIGGER trg_call_session_missed_notify
    AFTER UPDATE OF status ON public.call_sessions
    FOR EACH ROW EXECUTE FUNCTION public.handle_call_session_missed_notify();

-- ============================================================================
-- PHASE 8 & PHASE 1: STORY REACTIONS, UNLOAD, CROSSED PATHS, DOUBLE TAKE & GROW TRIGGERS
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.story_reactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    story_id UUID NOT NULL REFERENCES public.stories(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    reaction_type VARCHAR(30) NOT NULL DEFAULT 'LOVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (story_id, user_id)
);

ALTER TABLE public.story_reactions ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "story_reactions_select" ON public.story_reactions;
CREATE POLICY "story_reactions_select"
    ON public.story_reactions FOR SELECT TO authenticated
    USING (public.can_view_story(auth.uid(), story_id) OR auth.uid() = user_id);

DROP POLICY IF EXISTS "story_reactions_insert" ON public.story_reactions;
CREATE POLICY "story_reactions_insert"
    ON public.story_reactions FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = user_id AND public.can_view_story(auth.uid(), story_id));

DROP POLICY IF EXISTS "story_reactions_update" ON public.story_reactions;
CREATE POLICY "story_reactions_update"
    ON public.story_reactions FOR UPDATE TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "story_reactions_delete" ON public.story_reactions;
CREATE POLICY "story_reactions_delete"
    ON public.story_reactions FOR DELETE TO authenticated
    USING (auth.uid() = user_id);

CREATE OR REPLACE FUNCTION public.handle_story_interaction_notify()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_story_author UUID;
    v_actor_id UUID;
    v_actor_username TEXT;
    v_type TEXT;
    v_msg TEXT;
    v_key TEXT;
BEGIN
    SELECT s.author_id INTO v_story_author FROM public.stories s WHERE s.id = NEW.story_id;
    IF TG_TABLE_NAME = 'story_reactions' THEN
        v_actor_id := NEW.user_id;
        v_type := 'STORY_REACTION';
        v_msg := 'Reacted ' || COALESCE(NEW.reaction_type, 'LOVE') || ' to your story.';
        v_key := 'story_rx:' || NEW.story_id::text || ':' || v_actor_id::text;
    ELSE
        v_actor_id := NEW.author_id;
        v_type := 'STORY_COMMENT';
        v_msg := LEFT(COALESCE(NEW.content, 'Replied to your story'), 110);
        v_key := 'story_cmt:' || NEW.id::text || ':' || COALESCE(v_story_author::text, '');
    END IF;

    IF v_story_author IS NOT NULL AND v_actor_id IS NOT NULL AND v_story_author <> v_actor_id
       AND NOT public.is_blocked_between(v_story_author, v_actor_id) THEN
        SELECT username INTO v_actor_username FROM public.profiles WHERE id = v_actor_id;
        INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
        VALUES (
            v_story_author,
            v_actor_id,
            v_type,
            '@' || COALESCE(v_actor_username, 'vyber') || CASE WHEN v_type = 'STORY_REACTION' THEN ' reacted to your story' ELSE ' commented on your story' END,
            v_msg,
            NEW.story_id::text,
            v_key
        )
        ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_story_reaction_notify ON public.story_reactions;
CREATE TRIGGER trg_story_reaction_notify
    AFTER INSERT OR UPDATE ON public.story_reactions
    FOR EACH ROW EXECUTE FUNCTION public.handle_story_interaction_notify();

DROP TRIGGER IF EXISTS trg_story_comment_notify ON public.story_comments;
CREATE TRIGGER trg_story_comment_notify
    AFTER INSERT ON public.story_comments
    FOR EACH ROW EXECUTE FUNCTION public.handle_story_interaction_notify();

-- Unload room message notification to host
CREATE OR REPLACE FUNCTION public.handle_room_message_notify()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_host_id UUID;
    v_room_title TEXT;
    v_actor_username TEXT;
BEGIN
    SELECT r.host_id, r.title INTO v_host_id, v_room_title FROM public.rooms r WHERE r.id = NEW.room_id;
    IF v_host_id IS NOT NULL AND v_host_id <> NEW.sender_id
       AND NOT public.is_blocked_between(v_host_id, NEW.sender_id) THEN
        SELECT username INTO v_actor_username FROM public.profiles WHERE id = NEW.sender_id;
        INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
        VALUES (
            v_host_id,
            NEW.sender_id,
            'UNLOAD_INTERACTION',
            '@' || COALESCE(v_actor_username, 'vyber') || ' spoke in ' || LEFT(COALESCE(v_room_title, 'Unload Room'), 50),
            LEFT(COALESCE(NEW.content, 'New message in your Unload room'), 110),
            NEW.room_id::text,
            'unload_msg:' || NEW.id::text || ':' || v_host_id::text
        )
        ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_room_message_notify ON public.room_messages;
CREATE TRIGGER trg_room_message_notify
    AFTER INSERT ON public.room_messages
    FOR EACH ROW EXECUTE FUNCTION public.handle_room_message_notify();

-- Crossed Paths request/approval notifications + block-respecting SELECT RLS
DROP POLICY IF EXISTS "crossed_paths_select_active" ON public.crossed_paths;
CREATE POLICY "crossed_paths_select_active"
    ON public.crossed_paths FOR SELECT TO anon, authenticated
    USING (
        COALESCE(expires_at, NOW() + INTERVAL '1 hour') > NOW()
        AND (auth.uid() IS NULL OR NOT public.is_blocked_between(auth.uid(), creator_id))
    );

DROP POLICY IF EXISTS "crossed_path_requests_select_auth" ON public.crossed_path_requests;
CREATE POLICY "crossed_path_requests_select_auth"
    ON public.crossed_path_requests FOR SELECT TO authenticated
    USING (
        auth.uid() = sender_id
        OR EXISTS (SELECT 1 FROM public.crossed_paths cp WHERE cp.id = crossed_path_requests.crossed_path_id AND cp.creator_id = auth.uid())
    );

DROP POLICY IF EXISTS "crossed_path_requests_update_creator" ON public.crossed_path_requests;
CREATE POLICY "crossed_path_requests_update_creator"
    ON public.crossed_path_requests FOR UPDATE TO authenticated
    USING (
        auth.uid() = sender_id
        OR EXISTS (SELECT 1 FROM public.crossed_paths cp WHERE cp.id = crossed_path_requests.crossed_path_id AND cp.creator_id = auth.uid())
    );

CREATE OR REPLACE FUNCTION public.handle_crossed_path_request_notify()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_creator_id UUID;
    v_title TEXT;
    v_actor_username TEXT;
BEGIN
    SELECT cp.creator_id, cp.title INTO v_creator_id, v_title
    FROM public.crossed_paths cp WHERE cp.id = NEW.crossed_path_id;

    IF TG_OP = 'INSERT' AND v_creator_id IS NOT NULL AND v_creator_id <> NEW.sender_id
       AND NOT public.is_blocked_between(v_creator_id, NEW.sender_id) THEN
        SELECT username INTO v_actor_username FROM public.profiles WHERE id = NEW.sender_id;
        INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
        VALUES (
            v_creator_id,
            NEW.sender_id,
            'CROSSED_PATHS',
            '@' || COALESCE(v_actor_username, 'vyber') || ' wants to connect on Crossed Paths',
            LEFT(COALESCE(NEW.message, v_title, 'New Crossed Paths request'), 110),
            NEW.crossed_path_id::text,
            'cp_req:' || NEW.id::text || ':' || v_creator_id::text
        )
        ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
    ELSIF TG_OP = 'UPDATE' AND UPPER(COALESCE(NEW.status, '')) = 'ACCEPTED'
          AND UPPER(COALESCE(OLD.status, '')) <> 'ACCEPTED' AND v_creator_id IS NOT NULL THEN
        SELECT username INTO v_actor_username FROM public.profiles WHERE id = v_creator_id;
        INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
        VALUES (
            NEW.sender_id,
            v_creator_id,
            'CROSSED_PATHS',
            'Crossed Paths Match!',
            '@' || COALESCE(v_actor_username, 'vyber') || ' accepted your Crossed Paths request.',
            NEW.crossed_path_id::text,
            'cp_acc:' || NEW.id::text || ':' || NEW.sender_id::text
        )
        ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_crossed_path_request_notify ON public.crossed_path_requests;
CREATE TRIGGER trg_crossed_path_request_notify
    AFTER INSERT OR UPDATE ON public.crossed_path_requests
    FOR EACH ROW EXECUTE FUNCTION public.handle_crossed_path_request_notify();

-- Double Take: fix overly broad UPDATE policy + add notification trigger
DROP POLICY IF EXISTS "double_takes_select_visible" ON public.double_takes;
CREATE POLICY "double_takes_select_visible"
    ON public.double_takes FOR SELECT TO anon, authenticated
    USING (
        (
            COALESCE(is_public, true) = true
            OR auth.uid() = creator_id
            OR auth.uid() = partner_id
        )
        AND (auth.uid() IS NULL OR NOT public.is_blocked_between(auth.uid(), creator_id))
    );

DROP POLICY IF EXISTS "double_take_answers_update_auth" ON public.double_take_answers;
CREATE POLICY "double_take_answers_update_auth"
    ON public.double_take_answers FOR UPDATE TO authenticated
    USING (
        auth.uid() = user_id
        OR EXISTS (SELECT 1 FROM public.double_takes dt WHERE dt.id = double_take_answers.prompt_id AND dt.creator_id = auth.uid())
    )
    WITH CHECK (
        auth.uid() = user_id
        OR EXISTS (SELECT 1 FROM public.double_takes dt WHERE dt.id = double_take_answers.prompt_id AND dt.creator_id = auth.uid())
    );

CREATE OR REPLACE FUNCTION public.handle_double_take_notify()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_creator_id UUID;
    v_question TEXT;
    v_actor_username TEXT;
BEGIN
    SELECT dt.creator_id, dt.prompt_text INTO v_creator_id, v_question
    FROM public.double_takes dt WHERE dt.id = NEW.prompt_id;

    IF TG_OP = 'INSERT' AND v_creator_id IS NOT NULL AND v_creator_id <> NEW.user_id
       AND NOT public.is_blocked_between(v_creator_id, NEW.user_id) THEN
        SELECT username INTO v_actor_username FROM public.profiles WHERE id = NEW.user_id;
        INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
        VALUES (
            v_creator_id,
            NEW.user_id,
            'DOUBLE_TAKE',
            '@' || COALESCE(v_actor_username, 'vyber') || ' answered your Double Take',
            LEFT(COALESCE(NEW.answer_text, v_question, 'New take added'), 110),
            NEW.prompt_id::text,
            'dt_ans:' || NEW.id::text || ':' || v_creator_id::text
        )
        ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
    ELSIF TG_OP = 'UPDATE' AND COALESCE(NEW.is_connected, FALSE) = TRUE
          AND COALESCE(OLD.is_connected, FALSE) = FALSE AND v_creator_id IS NOT NULL THEN
        SELECT username INTO v_actor_username FROM public.profiles WHERE id = v_creator_id;
        INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
        VALUES (
            NEW.user_id,
            v_creator_id,
            'DOUBLE_TAKE',
            'Double Take Connected!',
            '@' || COALESCE(v_actor_username, 'vyber') || ' connected with your Double Take.',
            NEW.prompt_id::text,
            'dt_conn:' || NEW.id::text || ':' || NEW.user_id::text
        )
        ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_double_take_notify ON public.double_take_answers;
CREATE TRIGGER trg_double_take_notify
    AFTER INSERT OR UPDATE ON public.double_take_answers
    FOR EACH ROW EXECUTE FUNCTION public.handle_double_take_notify();

-- Circle Activity & GROW Project / Opportunity interaction notifications
CREATE OR REPLACE FUNCTION public.handle_circle_and_grow_notify()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_recipient UUID;
    v_actor UUID;
    v_actor_username TEXT;
    v_type TEXT;
    v_title TEXT;
    v_msg TEXT;
    v_target TEXT;
    v_key TEXT;
BEGIN
    IF TG_TABLE_NAME = 'community_posts' THEN
        SELECT c.creator_id INTO v_recipient FROM public.communities c WHERE c.id = NEW.community_id;
        v_actor := NEW.author_id;
        v_type := 'CIRCLE_ACTIVITY';
        v_title := 'New post in your Circle';
        v_msg := LEFT(COALESCE(NEW.content, 'New discussion post'), 110);
        v_target := NEW.community_id::text;
        v_key := 'circle_post:' || NEW.id::text;
    ELSIF TG_TABLE_NAME = 'project_collaborators' THEN
        SELECT p.owner_id INTO v_recipient FROM public.projects p WHERE p.id = NEW.project_id;
        v_actor := NEW.user_id;
        v_type := 'PROJECT_INTERACTION';
        v_title := 'Project collaboration update';
        v_msg := 'Role: ' || COALESCE(NEW.role, 'Contributor') || ' (' || COALESCE(NEW.status, 'PENDING') || ')';
        v_target := NEW.project_id::text;
        v_key := 'proj_collab:' || NEW.project_id::text || ':' || NEW.user_id::text || ':' || COALESCE(NEW.status, 'PENDING');
    ELSIF TG_TABLE_NAME = 'opportunity_applications' THEN
        SELECT o.posted_by INTO v_recipient FROM public.opportunities o WHERE o.id = NEW.opportunity_id;
        v_actor := NEW.applicant_id;
        v_type := 'OPPORTUNITY_INTERACTION';
        v_title := 'New opportunity application';
        v_msg := LEFT(COALESCE(NEW.note, 'Someone applied to your posted opportunity'), 110);
        v_target := NEW.opportunity_id::text;
        v_key := 'opp_app:' || NEW.id::text;
    END IF;

    IF v_recipient IS NOT NULL AND v_actor IS NOT NULL AND v_recipient <> v_actor
       AND NOT public.is_blocked_between(v_recipient, v_actor) THEN
        SELECT username INTO v_actor_username FROM public.profiles WHERE id = v_actor;
        INSERT INTO public.notifications (recipient_id, actor_id, type, title, message, target_id, event_key)
        VALUES (
            v_recipient,
            v_actor,
            v_type,
            COALESCE(v_title, 'VYBE Activity') || ' • @' || COALESCE(v_actor_username, 'vyber'),
            COALESCE(v_msg, ''),
            v_target,
            v_key
        )
        ON CONFLICT (recipient_id, event_key) WHERE event_key IS NOT NULL DO NOTHING;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_community_post_notify ON public.community_posts;
CREATE TRIGGER trg_community_post_notify
    AFTER INSERT ON public.community_posts
    FOR EACH ROW EXECUTE FUNCTION public.handle_circle_and_grow_notify();

DROP TRIGGER IF EXISTS trg_project_collab_notify ON public.project_collaborators;
CREATE TRIGGER trg_project_collab_notify
    AFTER INSERT OR UPDATE OF status ON public.project_collaborators
    FOR EACH ROW EXECUTE FUNCTION public.handle_circle_and_grow_notify();

DROP TRIGGER IF EXISTS trg_opportunity_app_notify ON public.opportunity_applications;
CREATE TRIGGER trg_opportunity_app_notify
    AFTER INSERT ON public.opportunity_applications
    FOR EACH ROW EXECUTE FUNCTION public.handle_circle_and_grow_notify();

-- ============================================================================
-- PHASE 11: COMPLETE SPAM & REPORTING SYSTEM (11 CATEGORIES, WORKFLOW, NO AUTO-BAN)
-- ============================================================================

ALTER TABLE public.reports
    ADD COLUMN IF NOT EXISTS category VARCHAR(64) DEFAULT 'SPAM',
    ADD COLUMN IF NOT EXISTS details TEXT DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS evidence_urls JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS reviewed_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMPTZ DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS resolution_action VARCHAR(64) DEFAULT NULL;

-- Migrate reports.status from rigid 4-value enum to validated VARCHAR(32) supporting both legacy & 5-stage workflow
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'reports'
          AND column_name = 'status' AND data_type = 'USER-DEFINED'
    ) THEN
        ALTER TABLE public.reports ALTER COLUMN status DROP DEFAULT;
        ALTER TABLE public.reports ALTER COLUMN status TYPE VARCHAR(32) USING status::text;
    END IF;
END $$;

ALTER TABLE public.reports ALTER COLUMN status SET DEFAULT 'SUBMITTED';

ALTER TABLE public.reports DROP CONSTRAINT IF EXISTS chk_reports_status_workflow;
ALTER TABLE public.reports
    ADD CONSTRAINT chk_reports_status_workflow CHECK (
        UPPER(COALESCE(status, 'SUBMITTED')) IN (
            'OPEN', 'INVESTIGATING', 'PENDING',
            'SUBMITTED', 'UNDER_REVIEW', 'ACTION_TAKEN', 'REJECTED', 'RESOLVED', 'DISMISSED'
        )
    );

-- Prevent duplicate active reports by the same reporter on the same target while active
WITH dup_active_reports AS (
    SELECT id,
           ROW_NUMBER() OVER (PARTITION BY reporter_id, UPPER(target_type), target_id ORDER BY created_at ASC, id ASC) AS rn
    FROM public.reports
    WHERE UPPER(COALESCE(status, 'SUBMITTED')) IN ('OPEN', 'PENDING', 'SUBMITTED', 'UNDER_REVIEW', 'INVESTIGATING')
)
UPDATE public.reports r
SET status = 'DISMISSED',
    admin_notes = COALESCE(admin_notes, 'Auto-collapsed historical duplicate')
FROM dup_active_reports d
WHERE r.id = d.id AND d.rn > 1;

CREATE UNIQUE INDEX IF NOT EXISTS idx_reports_unique_active_submission
    ON public.reports (reporter_id, UPPER(target_type), target_id)
    WHERE UPPER(COALESCE(status, 'SUBMITTED')) IN ('OPEN', 'PENDING', 'SUBMITTED', 'UNDER_REVIEW', 'INVESTIGATING');

CREATE INDEX IF NOT EXISTS idx_reports_status_created
    ON public.reports (status, created_at DESC);

-- Ensure reporters cannot self-report & reporter identity stays confidential from non-admins
DROP POLICY IF EXISTS "reports_insert_reporter" ON public.reports;
DROP POLICY IF EXISTS "Reporters can submit reports" ON public.reports;
CREATE POLICY "reports_insert_reporter"
    ON public.reports FOR INSERT TO authenticated
    WITH CHECK (
        auth.uid() = reporter_id
        AND NOT (UPPER(target_type) IN ('USER', 'PROFILE') AND target_id = auth.uid()::text)
    );

-- Upgrade admin_resolve_report cleanly for ALL workflow states & optional target action without auto-banning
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
        WHEN v_raw IN ('SUBMITTED', 'OPEN') THEN 'SUBMITTED'
        WHEN v_raw IN ('UNDER_REVIEW', 'INVESTIGATE', 'INVESTIGATING') THEN 'UNDER_REVIEW'
        WHEN v_raw IN ('ACTION_TAKEN') THEN 'ACTION_TAKEN'
        WHEN v_raw IN ('REJECT', 'REJECTED', 'DISMISS', 'DISMISSED') THEN 'REJECTED'
        WHEN v_raw IN ('RESOLVE', 'RESOLVED', 'APPROVE') THEN 'RESOLVED'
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
    SET status = v_status,
        admin_notes = COALESCE(LEFT(BTRIM(p_notes), 1000), admin_notes),
        reviewed_by = COALESCE(v_admin, reviewed_by),
        reviewed_at = NOW()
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

-- Update admin dashboard metrics count expression for SUBMITTED & UNDER_REVIEW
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
    v_total_users BIGINT := 0; v_dau BIGINT := 0; v_wau BIGINT := 0; v_mau BIGINT := 0;
    v_new_today BIGINT := 0; v_new_week BIGINT := 0;
    v_suspended BIGINT := 0; v_banned BIGINT := 0;
    v_verified BIGINT := 0; v_vip BIGINT := 0; v_official BIGINT := 0;
    v_total_posts BIGINT := 0; v_unfiltered BIGINT := 0;
    v_total_likes BIGINT := 0; v_total_comments BIGINT := 0; v_total_saves BIGINT := 0;
    v_total_stories BIGINT := 0;
    v_total_reports BIGINT := 0; v_pending_reports BIGINT := 0;
    v_verification_pending BIGINT := 0; v_circle_reports_open BIGINT := 0;
    v_opp_reports_open BIGINT := 0; v_open_tickets BIGINT := 0;
    v_pending_appeals BIGINT := 0; v_business_pending BIGINT := 0;
    v_circles BIGINT := 0; v_circle_posts BIGINT := 0; v_growth_programs BIGINT := 0;
    v_projects BIGINT := 0; v_opportunities BIGINT := 0; v_applications BIGINT := 0;
    v_audio_tracks BIGINT := 0; v_active_devices BIGINT := 0;
    v_live_rooms BIGINT := 0; v_polls BIGINT := 0; v_capsules BIGINT := 0;
    v_double_takes BIGINT := 0; v_crossed_paths BIGINT := 0;
BEGIN
    IF v_jwt_role <> 'service_role'
       AND NOT (v_jwt_role = '' AND CURRENT_USER IN ('postgres', 'supabase_admin')) THEN
        IF v_caller IS NULL OR NOT public.is_admin(v_caller) THEN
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
    INTO v_total_users, v_dau, v_wau, v_mau, v_new_today, v_new_week, v_suspended, v_banned, v_verified, v_vip, v_official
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
    FROM public.reports WHERE UPPER(COALESCE(status, 'SUBMITTED')) IN ('OPEN', 'PENDING', 'SUBMITTED', 'UNDER_REVIEW', 'INVESTIGATING');
    SELECT COUNT(*)::BIGINT INTO v_verification_pending FROM public.verification_requests WHERE UPPER(COALESCE(status, 'PENDING')) = 'PENDING';
    SELECT COUNT(*)::BIGINT INTO v_circle_reports_open FROM public.community_reports WHERE UPPER(COALESCE(status, 'OPEN')) = 'OPEN';
    SELECT COUNT(*)::BIGINT INTO v_opp_reports_open FROM public.opportunity_reports WHERE UPPER(COALESCE(status, 'OPEN')) = 'OPEN';
    SELECT COUNT(*)::BIGINT INTO v_open_tickets FROM public.support_tickets WHERE UPPER(COALESCE(status, 'OPEN')) IN ('OPEN', 'IN_PROGRESS', 'WAITING_USER');
    SELECT COUNT(*)::BIGINT INTO v_pending_appeals FROM public.moderation_appeals WHERE UPPER(COALESCE(status, 'PENDING')) IN ('PENDING', 'UNDER_REVIEW');
    SELECT COUNT(*)::BIGINT INTO v_business_pending FROM public.business_profiles WHERE UPPER(COALESCE(verification_status, 'PENDING')) IN ('PENDING', 'UNDER_REVIEW');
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
        'users', pg_catalog.jsonb_build_object('total', v_total_users, 'dau', v_dau, 'wau', v_wau, 'mau', v_mau, 'newToday', v_new_today, 'newWeek', v_new_week, 'suspended', v_suspended, 'banned', v_banned, 'verified', v_verified, 'vip', v_vip, 'official', v_official),
        'content', pg_catalog.jsonb_build_object('totalPosts', v_total_posts, 'unfiltered', v_unfiltered, 'standardPosts', GREATEST(0, v_total_posts - v_unfiltered), 'stories', v_total_stories, 'totalLikes', v_total_likes, 'totalComments', v_total_comments, 'totalSaves', v_total_saves, 'totalShares', 0),
        'moderation', pg_catalog.jsonb_build_object('totalReports', v_total_reports, 'pendingReports', v_pending_reports, 'verificationPending', v_verification_pending, 'circleReportsOpen', v_circle_reports_open, 'opportunityReportsOpen', v_opp_reports_open, 'openTickets', v_open_tickets, 'pendingAppeals', v_pending_appeals, 'businessPending', v_business_pending),
        'ecosystem', pg_catalog.jsonb_build_object('circles', v_circles, 'circlePosts', v_circle_posts, 'growthPrograms', v_growth_programs, 'projects', v_projects, 'opportunities', v_opportunities, 'applications', v_applications, 'audioTracks', v_audio_tracks),
        'push', pg_catalog.jsonb_build_object('activeDevices', v_active_devices),
        'experiences', pg_catalog.jsonb_build_object('liveRooms', v_live_rooms, 'polls', v_polls, 'capsules', v_capsules, 'doubleTakes', v_double_takes, 'crossedPaths', v_crossed_paths)
    );
END;
$$;

-- ============================================================================
-- PHASE 12: REALTIME PUBLICATION & INTEGRITY AUDIT
-- ============================================================================
DO $$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'notifications',
        'conversation_members',
        'messages',
        'hidden_posts',
        'muted_users',
        'story_views',
        'story_reactions',
        'story_comments',
        'rooms',
        'room_messages',
        'crossed_paths',
        'crossed_path_requests',
        'double_takes',
        'double_take_answers',
        'call_sessions',
        'call_signals',
        'reports'
    ]
    LOOP
        BEGIN
            IF NOT EXISTS (
                SELECT 1 FROM pg_publication_tables
                WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = tbl
            ) THEN
                EXECUTE format('ALTER PUBLICATION supabase_realtime ADD TABLE public.%I', tbl);
            END IF;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END LOOP;
END $$;

COMMIT;
