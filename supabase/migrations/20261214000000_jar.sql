-- Jar: circles, private and shared jars, sealed notes and media.
-- The seal lives here: RLS plus security-definer functions. The app never writes notes directly.

-- Tables -------------------------------------------------------------------

create table public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  display_name text not null default '',
  avatar text not null default '🫙',
  created_at timestamptz not null default now()
);

create table public.circles (
  id uuid primary key default gen_random_uuid(),
  name text not null check (char_length(name) between 2 and 40),
  code text not null unique check (code ~ '^[A-HJ-KMNP-Z2-9]{6}$'),
  reminder_weekday smallint not null default 7 check (reminder_weekday between 1 and 7),
  reminder_time time not null default '19:00',
  created_by uuid references auth.users (id) on delete set null,
  created_at timestamptz not null default now()
);

create table public.circle_members (
  circle_id uuid not null references public.circles (id) on delete cascade,
  user_id uuid not null references auth.users (id) on delete cascade,
  joined_at timestamptz not null default now(),
  primary key (circle_id, user_id)
);
create index on public.circle_members (user_id);

create table public.jar_kinds (
  key text primary key,
  allows_photo boolean not null default false,
  allows_link boolean not null default false,
  allows_place boolean not null default false,
  max_body int not null default 2000,
  opening_extra text not null default 'none' check (opening_extra in ('none', 'worry_tick', 'song_list', 'place_map'))
);
insert into public.jar_kinds (key, allows_photo, allows_link, allows_place, max_body, opening_extra) values
  ('beauty',         true,  false, false, 2000,  'none'),
  ('worries',        false, false, false, 2000,  'worry_tick'),
  ('firsts',         true,  false, false, 2000,  'none'),
  ('lessons',        false, false, false, 2000,  'none'),
  ('letters',        false, false, false, 10000, 'none'),
  ('songs',          false, true,  false, 2000,  'song_list'),
  ('places',         true,  false, true,  2000,  'place_map'),
  ('out_of_context', false, false, false, 2000,  'none');

create table public.jars (
  id uuid primary key default gen_random_uuid(),
  circle_id uuid references public.circles (id) on delete cascade,
  kind_key text not null references public.jar_kinds (key),
  visibility text not null check (visibility in ('private', 'circle', 'duo')),
  code text unique check (code ~ '^[A-HJ-KMNP-Z2-9]{6}$'),
  created_by uuid references auth.users (id) on delete set null,
  created_at timestamptz not null default now(),
  check ((visibility = 'duo') = (circle_id is null)),
  check ((visibility = 'duo') = (code is not null))
);
-- One private and one shared jar of each kind per circle; duos may repeat.
create unique index jars_one_per_kind on public.jars (circle_id, kind_key, visibility) where visibility <> 'duo';

create table public.jar_members (
  jar_id uuid not null references public.jars (id) on delete cascade,
  user_id uuid not null references auth.users (id) on delete cascade,
  joined_at timestamptz not null default now(),
  primary key (jar_id, user_id)
);
create index on public.jar_members (user_id);

create table public.notes (
  id uuid primary key, -- made by the client, so a retried upload is idempotent
  jar_id uuid not null references public.jars (id) on delete cascade,
  author_id uuid not null references auth.users (id) on delete cascade,
  created_at timestamptz not null,
  opens_at timestamptz not null,
  body text,
  link_url text,
  place_name text,
  lat float8,
  lng float8,
  photo_path text,
  voice_path text,
  worry_outcome text check (worry_outcome in ('came_true', 'partly', 'didnt'))
);
create index on public.notes (jar_id);
create index on public.notes (author_id);

-- Wrong join codes, so code guessing can be throttled (no client access).
create table public.join_attempts (
  user_id uuid not null references auth.users (id) on delete cascade,
  at timestamptz not null default now()
);
create index on public.join_attempts (user_id, at);
alter table public.join_attempts enable row level security;

create table public.app_version (
  id int primary key check (id = 1),
  version_code int not null,
  url text not null default ''
);
insert into public.app_version values (1, 1, '');

-- Helpers --------------------------------------------------------------------

-- Notes are accepted from this moment (1 Jan 2027, Asia/Kolkata).
create function public.jar_start() returns timestamptz
language sql stable security definer set search_path = public as $$
  select '2027-01-01 00:00+05:30'::timestamptz
$$;

-- First of 30 Jun 20:00 / 31 Dec 20:00 Asia/Kolkata strictly after p_at.
create function public.jar_next_opening(p_at timestamptz) returns timestamptz
language sql stable security definer set search_path = public as $$
  select min(t) from (
    select make_timestamp(y, m, d, 20, 0, 0) at time zone 'Asia/Kolkata' as t
    from generate_series(extract(year from p_at at time zone 'Asia/Kolkata')::int - 1,
                         extract(year from p_at at time zone 'Asia/Kolkata')::int + 1) as y,
         (values (6, 30), (12, 31)) as v(m, d)
  ) c where t > p_at
$$;

create function public.is_circle_member(p_circle_id uuid, p_user uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from circle_members where circle_id = p_circle_id and user_id = p_user)
$$;

create function public.is_jar_member(p_jar_id uuid, p_user uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select coalesce((
    select case when j.visibility = 'duo'
      then exists (select 1 from jar_members m where m.jar_id = j.id and m.user_id = p_user)
      else exists (select 1 from circle_members m where m.circle_id = j.circle_id and m.user_id = p_user)
    end from jars j where j.id = p_jar_id), false)
$$;

-- 6 characters, no 0/O/1/I/L, from the strong random source behind gen_random_uuid().
create function public.gen_code() returns text
language plpgsql volatile security definer set search_path = public as $$
declare
  alphabet constant text := 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';
  v_bytes bytea := uuid_send(gen_random_uuid());
  v_code text := '';
begin
  for i in 0..5 loop
    v_code := v_code || substr(alphabet, get_byte(v_bytes, i) % 31 + 1, 1);
  end loop;
  return v_code;
end $$;

-- Does a note's content fit its jar's kind? Shared by drop_note and the update trigger.
create function public.note_valid(p_jar_id uuid, p_author uuid, p_id uuid, p_body text, p_link_url text,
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
  if k.allows_place then
    if p_place_name is null or btrim(p_place_name) = '' or char_length(p_place_name) > 200
       or p_lat is null or p_lng is null or p_lat not between -90 and 90 or p_lng not between -180 and 180 then
      return false;
    end if;
  elsif p_place_name is not null or p_lat is not null or p_lng is not null then
    return false;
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

-- The seal rule for one note and one reader. Also used by the storage policies.
create function public.note_readable(n notes, p_user uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select (n.author_id = p_user and (now() < n.created_at + interval '24 hours' or now() >= n.opens_at))
      or (now() >= n.opens_at and is_jar_member(n.jar_id, p_user)
          and exists (select 1 from jars j where j.id = n.jar_id and j.visibility <> 'private'))
$$;

-- Triggers --------------------------------------------------------------------

create function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  insert into profiles (id, display_name)
  values (new.id, coalesce(nullif(btrim(new.raw_user_meta_data ->> 'full_name'), ''), nullif(btrim(new.raw_user_meta_data ->> 'name'), ''), ''));
  return new;
end $$;
create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();
insert into public.profiles (id) select id from auth.users on conflict (id) do nothing;

create function public.jar_members_guard() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if not exists (select 1 from jars where id = new.jar_id and visibility = 'duo') then
    raise exception 'jar_members only for duo jars' using errcode = '23514';
  end if;
  if (select count(*) from jar_members where jar_id = new.jar_id) >= 2 then
    raise exception 'duo is full' using errcode = '23514';
  end if;
  return new;
end $$;
create trigger jar_members_guard before insert on public.jar_members
  for each row execute function public.jar_members_guard();

-- An edit must still fit the kind (drop_note's checks, applied to updates too).
create function public.notes_update_guard() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if not note_valid(new.jar_id, new.author_id, new.id, new.body, new.link_url, new.place_name,
                    new.lat, new.lng, new.photo_path, new.voice_path) then
    raise exception 'invalid_note';
  end if;
  return new;
end $$;
create trigger notes_update_guard before update on public.notes
  for each row execute function public.notes_update_guard();

-- Circles and jars --------------------------------------------------------------

create function public.create_circle(p_name text) returns circles
language plpgsql security definer set search_path = public as $$
declare v_circle circles; v_code text;
begin
  loop
    v_code := gen_code();
    exit when not exists (select 1 from circles where code = v_code);
  end loop;
  insert into circles (name, code, created_by) values (btrim(p_name), v_code, auth.uid()) returning * into v_circle;
  insert into circle_members (circle_id, user_id) values (v_circle.id, auth.uid());
  return v_circle;
end $$;

create function public.join_circle(p_code text) returns text
language plpgsql security definer set search_path = public as $$
declare v_id uuid;
begin
  if (select count(*) from join_attempts where user_id = auth.uid() and at > now() - interval '1 hour') >= 20 then
    return 'too_many_tries';
  end if;
  select id into v_id from circles where code = upper(btrim(p_code));
  if not found then
    insert into join_attempts (user_id) values (auth.uid());
    return 'not_found';
  end if;
  insert into circle_members (circle_id, user_id) values (v_id, auth.uid()) on conflict do nothing;
  if not found then return 'already_member'; end if;
  return 'joined';
end $$;

create function public.leave_circle(p_circle_id uuid) returns void
language sql security definer set search_path = public as $$
  delete from circle_members where circle_id = p_circle_id and user_id = auth.uid()
$$;

create function public.set_reminder(p_circle_id uuid, p_weekday smallint, p_time time) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not is_circle_member(p_circle_id, auth.uid()) then raise exception 'not_member'; end if;
  update circles set reminder_weekday = p_weekday, reminder_time = p_time where id = p_circle_id;
end $$;

create function public.create_jar(p_circle_id uuid, p_kind text, p_visibility text) returns jars
language plpgsql security definer set search_path = public as $$
declare v_jar jars;
begin
  if p_visibility not in ('private', 'circle') then raise exception 'invalid_visibility'; end if;
  if not is_circle_member(p_circle_id, auth.uid()) then raise exception 'not_member'; end if;
  if not exists (select 1 from jar_kinds where key = p_kind) then raise exception 'unknown_kind'; end if;
  insert into jars (circle_id, kind_key, visibility, created_by)
  values (p_circle_id, p_kind, p_visibility, auth.uid())
  on conflict (circle_id, kind_key, visibility) where visibility <> 'duo' do nothing;
  select * into v_jar from jars where circle_id = p_circle_id and kind_key = p_kind and visibility = p_visibility;
  return v_jar;
end $$;

create function public.create_duo(p_kind text, p_friend uuid default null) returns jars
language plpgsql security definer set search_path = public as $$
declare v_jar jars; v_code text; v_me uuid := auth.uid();
begin
  if not exists (select 1 from jar_kinds where key = p_kind) then raise exception 'unknown_kind'; end if;
  if p_friend is not null and (p_friend = v_me or not exists (
       select 1 from circle_members a join circle_members b on a.circle_id = b.circle_id
       where a.user_id = v_me and b.user_id = p_friend)) then
    raise exception 'not_a_circle_mate';
  end if;
  loop
    v_code := gen_code();
    exit when not exists (select 1 from jars where code = v_code);
  end loop;
  insert into jars (kind_key, visibility, code, created_by) values (p_kind, 'duo', v_code, v_me) returning * into v_jar;
  insert into jar_members (jar_id, user_id) values (v_jar.id, v_me);
  if p_friend is not null then
    insert into jar_members (jar_id, user_id) values (v_jar.id, p_friend);
  end if;
  return v_jar;
end $$;

create function public.join_jar(p_code text) returns text
language plpgsql security definer set search_path = public as $$
declare v_id uuid; v_me uuid := auth.uid();
begin
  if (select count(*) from join_attempts where user_id = v_me and at > now() - interval '1 hour') >= 20 then
    return 'too_many_tries';
  end if;
  select id into v_id from jars where code = upper(btrim(p_code)) and visibility = 'duo' for update;
  if not found then
    insert into join_attempts (user_id) values (v_me);
    return 'not_found';
  end if;
  if exists (select 1 from jar_members where jar_id = v_id and user_id = v_me) then return 'already_member'; end if;
  if (select count(*) from jar_members where jar_id = v_id) >= 2 then return 'full'; end if;
  insert into jar_members (jar_id, user_id) values (v_id, v_me);
  return 'joined';
end $$;

-- Notes ---------------------------------------------------------------------------

create function public.drop_note(p_id uuid, p_jar_id uuid, p_written_at timestamptz, p_body text, p_link_url text,
  p_place_name text, p_lat float8, p_lng float8, p_photo_path text, p_voice_path text) returns text
language plpgsql security definer set search_path = public as $$
declare v_me uuid := auth.uid(); v_author uuid; v_created timestamptz;
begin
  if p_id is null or p_jar_id is null then return 'invalid'; end if;
  select author_id into v_author from notes where id = p_id;
  if found then
    return case when v_author = v_me then 'already_dropped' else 'invalid' end;
  end if;
  if v_me is null or not is_jar_member(p_jar_id, v_me) then return 'not_member'; end if;
  -- opens_at uses the upload time, so a note written before an opening but dropped after it waits for the next one
  -- the client's written time counts if it is in the past and at most 7 days old
  v_created := case when p_written_at <= now() and p_written_at >= now() - interval '7 days' then p_written_at else now() end;
  if v_created < jar_start() then return 'not_started'; end if;
  if not note_valid(p_jar_id, v_me, p_id, p_body, p_link_url, p_place_name, p_lat, p_lng, p_photo_path, p_voice_path) then
    return 'invalid';
  end if;
  insert into notes (id, jar_id, author_id, created_at, opens_at, body, link_url, place_name, lat, lng, photo_path, voice_path)
  values (p_id, p_jar_id, v_me, v_created, jar_next_opening(now()), p_body, p_link_url, p_place_name, p_lat, p_lng, p_photo_path, p_voice_path)
  on conflict (id) do nothing;
  if not found then return 'already_dropped'; end if;
  return 'dropped';
end $$;

-- Counts only, never content. In a private jar the total is just your own.
create function public.jar_summary(p_jar_id uuid)
returns table (my_notes int, total_notes int, my_weeks int, dropped_this_week boolean, next_opening timestamptz)
language plpgsql stable security definer set search_path = public as $$
#variable_conflict use_column
declare v_me uuid := auth.uid(); v_private boolean;
begin
  if v_me is null or not is_jar_member(p_jar_id, v_me) then raise exception 'not_member'; end if;
  select visibility = 'private' into v_private from jars where id = p_jar_id;
  return query select
    (select count(*)::int from notes n where n.jar_id = p_jar_id and n.author_id = v_me),
    (select count(*)::int from notes n where n.jar_id = p_jar_id and (not v_private or n.author_id = v_me)),
    (select count(distinct date_trunc('week', n.created_at at time zone 'Asia/Kolkata'))::int
       from notes n where n.jar_id = p_jar_id and n.author_id = v_me),
    exists (select 1 from notes n where n.jar_id = p_jar_id and n.author_id = v_me
       and date_trunc('week', n.created_at at time zone 'Asia/Kolkata') = date_trunc('week', now() at time zone 'Asia/Kolkata')),
    jar_next_opening(now());
end $$;

create function public.jar_streaks(p_jar_id uuid)
returns table (user_id uuid, display_name text, avatar text, dropped_this_week boolean)
language plpgsql stable security definer set search_path = public as $$
#variable_conflict use_column
declare v_circle uuid;
begin
  if auth.uid() is null or not is_jar_member(p_jar_id, auth.uid()) then raise exception 'not_member'; end if;
  select circle_id into v_circle from jars where id = p_jar_id;
  return query
    select p.id, p.display_name, p.avatar,
      exists (select 1 from notes n where n.jar_id = p_jar_id and n.author_id = p.id
        and date_trunc('week', n.created_at at time zone 'Asia/Kolkata') = date_trunc('week', now() at time zone 'Asia/Kolkata'))
    from profiles p
    where p.id in (select m.user_id from jar_members m where m.jar_id = p_jar_id
                   union select c.user_id from circle_members c where c.circle_id = v_circle);
end $$;

-- Accounts ------------------------------------------------------------------------

-- Storage files of a deleted account stay behind as orphans (a nightly job removes them); they stay unreadable.
create function public.delete_account() returns void
language sql security definer set search_path = public as $$
  delete from auth.users where id = auth.uid()
$$;

-- Storage ---------------------------------------------------------------------------

insert into storage.buckets (id, name, public, file_size_limit) values
  ('photos', 'photos', false, 5242880),
  ('voice', 'voice', false, 3145728)
on conflict (id) do nothing;

-- Object name is {user_id}/{note_id}/{file}. Reading follows the note's seal; writing follows its 24-hour window.
create function public.note_media_ok(p_object_name text, p_for_write boolean) returns boolean
language plpgsql stable security definer set search_path = public as $$
declare
  f text[] := string_to_array(p_object_name, '/');
  v_me uuid := auth.uid();
  re constant text := '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$';
  n notes;
begin
  if v_me is null or array_length(f, 1) <> 3 or f[1] !~ re or f[2] !~ re then return false; end if;
  select * into n from notes where id = f[2]::uuid;
  if not found then return f[1] = v_me::text; end if; -- no note yet: a draft upload in your own folder
  if n.author_id::text <> f[1] then return false; end if;
  if p_for_write then
    return n.author_id = v_me and now() < n.created_at + interval '24 hours';
  end if;
  return note_readable(n, v_me);
end $$;

create policy jar_media_read on storage.objects for select to authenticated
  using (bucket_id in ('photos', 'voice') and public.note_media_ok(name, false));
create policy jar_media_insert on storage.objects for insert to authenticated
  with check (bucket_id in ('photos', 'voice') and public.note_media_ok(name, true));
create policy jar_media_update on storage.objects for update to authenticated
  using (bucket_id in ('photos', 'voice') and public.note_media_ok(name, true))
  with check (bucket_id in ('photos', 'voice') and public.note_media_ok(name, true));
create policy jar_media_delete on storage.objects for delete to authenticated
  using (bucket_id in ('photos', 'voice') and public.note_media_ok(name, true));

-- Row rules -----------------------------------------------------------------------------

alter table public.profiles enable row level security;
alter table public.circles enable row level security;
alter table public.circle_members enable row level security;
alter table public.jar_kinds enable row level security;
alter table public.jars enable row level security;
alter table public.jar_members enable row level security;
alter table public.notes enable row level security;
alter table public.app_version enable row level security;

create policy profiles_read on public.profiles for select to authenticated using (
  id = auth.uid()
  or exists (select 1 from circle_members m where m.user_id = profiles.id and public.is_circle_member(m.circle_id, auth.uid()))
  or exists (select 1 from jar_members m where m.user_id = profiles.id and public.is_jar_member(m.jar_id, auth.uid())));
create policy profiles_update on public.profiles for update to authenticated
  using (id = auth.uid()) with check (id = auth.uid());

create policy circles_read on public.circles for select to authenticated using (public.is_circle_member(id, auth.uid()));
create policy circle_members_read on public.circle_members for select to authenticated using (public.is_circle_member(circle_id, auth.uid()));
create policy jar_kinds_read on public.jar_kinds for select to authenticated using (true);
create policy jars_read on public.jars for select to authenticated using (public.is_jar_member(id, auth.uid()));
create policy jar_members_read on public.jar_members for select to authenticated using (public.is_jar_member(jar_id, auth.uid()));
create policy app_version_read on public.app_version for select to authenticated using (true);

-- The seal. No INSERT policy: notes are written only through drop_note.
create policy notes_read on public.notes for select to authenticated using (
  (author_id = auth.uid() and (now() < created_at + interval '24 hours' or now() >= opens_at))
  or (now() >= opens_at and public.is_jar_member(jar_id, auth.uid())
      and exists (select 1 from public.jars j where j.id = notes.jar_id and j.visibility <> 'private')));
create policy notes_update on public.notes for update to authenticated
  using (author_id = auth.uid() and now() < created_at + interval '24 hours')
  with check (author_id = auth.uid() and now() < created_at + interval '24 hours');
create policy notes_delete on public.notes for delete to authenticated
  using (author_id = auth.uid() and now() < created_at + interval '24 hours');

-- Privileges: read through RLS, write only where listed; everything else goes through functions.
revoke all on all tables in schema public from anon, authenticated;
grant select on public.profiles, public.circles, public.circle_members, public.jar_kinds, public.jars,
  public.jar_members, public.notes, public.app_version to authenticated;
grant update (display_name, avatar) on public.profiles to authenticated;
grant update (body, link_url, place_name, lat, lng, photo_path, voice_path) on public.notes to authenticated;
grant delete on public.notes to authenticated;

revoke execute on all functions in schema public from public, anon, authenticated;
grant execute on function
  public.jar_start(), public.jar_next_opening(timestamptz), public.create_circle(text), public.join_circle(text),
  public.leave_circle(uuid), public.set_reminder(uuid, smallint, time), public.is_jar_member(uuid, uuid),
  public.is_circle_member(uuid, uuid), public.create_jar(uuid, text, text), public.create_duo(text, uuid),
  public.join_jar(text), public.drop_note(uuid, uuid, timestamptz, text, text, text, float8, float8, text, text),
  public.jar_summary(uuid), public.jar_streaks(uuid), public.delete_account(),
  public.note_media_ok(text, boolean)
  to authenticated;
