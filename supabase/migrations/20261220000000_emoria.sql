-- Emoria: every jar takes everything, jars open once a year, and every past opening can be listed.
-- Nothing is renamed or removed, so Preserves 1.2.0 keeps working. The kinds stay: 1.2.0 cannot read a jar with one it does not know.
update public.jar_kinds set allows_photo = true, allows_link = true, allows_place = true, max_body = 10000;

-- A place is whole (name and spot) or not there at all; no jar requires one any more.
create or replace function public.note_valid(p_jar_id uuid, p_author uuid, p_id uuid, p_body text, p_link_url text,
  p_place_name text, p_lat float8, p_lng float8, p_photo_path text, p_voice_path text) returns boolean
language plpgsql stable security definer set search_path = public as $$
declare k jar_kinds;
begin
  select jk.* into k from jars j join jar_kinds jk on jk.key = j.kind_key where j.id = p_jar_id;
  if not found then return false; end if;
  if p_body is not null and char_length(p_body) > k.max_body then return false; end if;
  if p_link_url is not null and not (k.allows_link and char_length(p_link_url) <= 2000 and p_link_url ~* '^https?://[^[:space:]]+$') then
    return false;
  end if;
  if p_place_name is not null or p_lat is not null or p_lng is not null then
    if not k.allows_place or p_place_name is null or btrim(p_place_name) = '' or char_length(p_place_name) > 200
       or p_lat is null or p_lng is null or p_lat not between -90 and 90 or p_lng not between -180 and 180 then
      return false;
    end if;
  end if;
  if p_photo_path is not null and not (k.allows_photo and p_photo_path = p_author || '/' || p_id || '/photo.jpg') then
    return false;
  end if;
  if p_voice_path is not null and p_voice_path <> p_author || '/' || p_id || '/voice.m4a' then
    return false;
  end if;
  -- an empty note is not a note
  return nullif(btrim(coalesce(p_body, '')), '') is not null or p_link_url is not null or p_place_name is not null
    or p_photo_path is not null or p_voice_path is not null;
end $$;

-- First 31 Dec 20:00 Asia/Kolkata strictly after p_at. Must match Openings.next in the app.
-- A note gets its opening when it is added, so the ones already sealed keep 31 Dec 2026.
create or replace function public.jar_next_opening(p_at timestamptz) returns timestamptz
language sql stable security definer set search_path = public as $$
  select min(t) from (
    select make_timestamp(y, 12, 31, 20, 0, 0) at time zone 'Asia/Kolkata' as t
    from generate_series(extract(year from p_at at time zone 'Asia/Kolkata')::int,
                         extract(year from p_at at time zone 'Asia/Kolkata')::int + 1) as y
  ) c where t > p_at
$$;

-- None yet. A memory added after the 2026 opening but before this ran would be waiting for a June that no longer comes.
update public.notes set opens_at = public.jar_next_opening(now()) where opens_at = '2027-06-30 20:00+05:30';

-- Every opening with notes I may read. It runs as the caller, so the notes_read policy is its whole rule.
create function public.my_openings() returns table (jar_id uuid, opened_at timestamptz, notes int)
language sql stable security invoker set search_path = public as $$
  select n.jar_id, n.opens_at, count(*)::int from notes n where n.opens_at <= now() group by n.jar_id, n.opens_at
$$;
revoke execute on function public.my_openings() from public, anon, authenticated;
grant execute on function public.my_openings() to authenticated;
