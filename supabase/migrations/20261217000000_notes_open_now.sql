-- Test run (owner, 15 Dec 2026): notes are accepted from today, so the first opening is 31 Dec 2026 20:00; 2027 then runs as normal.
-- Must match Openings.release in the app.
create or replace function public.jar_start() returns timestamptz
language sql stable security definer set search_path = public as $$
  select '2026-12-15 00:00+05:30'::timestamptz
$$;
