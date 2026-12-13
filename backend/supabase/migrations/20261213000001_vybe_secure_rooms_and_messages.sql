-- Migration: 20261213000001_vybe_secure_rooms_and_messages.sql
-- Description: Restricts SELECT access on private rooms, room_messages, and room_members to prevent anonymous and unauthorized reads.

BEGIN;

-- 1. Secure rooms select policy
DROP POLICY IF EXISTS "rooms_select_all" ON public.rooms;
DROP POLICY IF EXISTS "rooms_select_policy" ON public.rooms;

CREATE POLICY "rooms_select_policy"
  ON public.rooms
  FOR SELECT
  TO anon, authenticated
  USING (
    is_private = false
    OR host_id = auth.uid()
    OR EXISTS (
      SELECT 1 FROM public.room_members rm
      WHERE rm.room_id = rooms.id AND rm.user_id = auth.uid()
    )
    OR (auth.uid() IS NOT NULL AND public.is_admin(auth.uid()))
  );

-- 2. Secure room_messages select policy
DROP POLICY IF EXISTS "room_messages_select_all" ON public.room_messages;
DROP POLICY IF EXISTS "room_messages_select_policy" ON public.room_messages;

CREATE POLICY "room_messages_select_policy"
  ON public.room_messages
  FOR SELECT
  TO anon, authenticated
  USING (
    EXISTS (
      SELECT 1 FROM public.rooms r
      WHERE r.id = room_messages.room_id
        AND (
          r.is_private = false
          OR r.host_id = auth.uid()
          OR EXISTS (
            SELECT 1 FROM public.room_members rm
            WHERE rm.room_id = r.id AND rm.user_id = auth.uid()
          )
          OR (auth.uid() IS NOT NULL AND public.is_admin(auth.uid()))
        )
    )
  );

-- 3. Secure room_members select policy
DROP POLICY IF EXISTS "room_members_select_all" ON public.room_members;
DROP POLICY IF EXISTS "room_members_select_policy" ON public.room_members;

CREATE POLICY "room_members_select_policy"
  ON public.room_members
  FOR SELECT
  TO anon, authenticated
  USING (
    user_id = auth.uid()
    OR EXISTS (
      SELECT 1 FROM public.rooms r
      WHERE r.id = room_members.room_id
        AND (
          r.is_private = false
          OR r.host_id = auth.uid()
          OR EXISTS (
            SELECT 1 FROM public.room_members rm2
            WHERE rm2.room_id = r.id AND rm2.user_id = auth.uid()
          )
          OR (auth.uid() IS NOT NULL AND public.is_admin(auth.uid()))
        )
    )
  );

COMMIT;
