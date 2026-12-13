-- Reevz Actz: the cloud copy of the activities (Neon project silent-queen-33954804, database
-- neondb). Applied to the production branch on 2026-12-13; safe to re-run.
--
-- Devices talk to it only through the Neon Data API, signed in with Neon Auth: each request runs
-- as the `authenticated` role, and row-level security limits it to the signed-in account's rows.
--
-- One row per activity, with the same id as on every device. The cloud keeps every day (devices
-- keep only the past week). A removed activity — carried over, cleared on Plan — stays here with
-- deleted = true, so the other devices hear about it.

CREATE TABLE IF NOT EXISTS public.acts (
  id         uuid        PRIMARY KEY,
  user_id    text        NOT NULL DEFAULT (auth.user_id()),
  day        date        NOT NULL,
  position   integer     NOT NULL,
  text       text        NOT NULL,
  done       boolean     NOT NULL DEFAULT false,
  deleted    boolean     NOT NULL DEFAULT false,
  updated_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

-- A device asks for "this account's rows changed since <updated_at>".
CREATE INDEX IF NOT EXISTS acts_user_updated ON public.acts (user_id, updated_at);

-- The server stamps every write, so "changed since" never depends on a device's clock. Kept out
-- of `public`, which the Data API exposes.
CREATE SCHEMA IF NOT EXISTS private;
REVOKE ALL ON SCHEMA private FROM PUBLIC;

CREATE OR REPLACE FUNCTION private.acts_touch() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  NEW.updated_at := clock_timestamp();
  RETURN NEW;
END
$$;

DROP TRIGGER IF EXISTS acts_touch ON public.acts;
CREATE TRIGGER acts_touch BEFORE INSERT OR UPDATE ON public.acts
  FOR EACH ROW EXECUTE FUNCTION private.acts_touch();

-- Each account sees and writes only its own rows. A request without a user (no `sub`) matches
-- nothing: NULL = user_id is never true.
ALTER TABLE public.acts ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS acts_own ON public.acts;
CREATE POLICY acts_own ON public.acts FOR ALL TO authenticated
  USING ((SELECT auth.user_id()) = user_id)
  WITH CHECK ((SELECT auth.user_id()) = user_id);

-- Read, add and change; never DELETE — removals are tombstones and the cloud keeps everything.
-- Nothing for `anonymous`.
GRANT USAGE ON SCHEMA public TO authenticated;
REVOKE ALL ON public.acts FROM PUBLIC, anonymous;
GRANT SELECT, INSERT, UPDATE ON public.acts TO authenticated;
REVOKE DELETE, TRUNCATE ON public.acts FROM authenticated;
