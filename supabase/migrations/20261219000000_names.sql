-- Names: jars take a name when started, a group can hold many jars of a kind, and "just me" jars are personal.
-- visibility 'private' now means: no group, one jar_members row (the maker). Before, one row per (group, kind) was shared
-- by everyone who started it, so each person gets a jar of their own here. supabase/tests/names_conversion.test.sql runs this file.

drop index public.jars_one_per_kind;
alter table public.jars drop constraint jars_check; -- (visibility = 'duo') = (circle_id is null)

-- A duo has two seats, a personal jar one.
create or replace function public.jar_members_guard() returns trigger
language plpgsql security definer set search_path = public as $$
declare v_seats int;
begin
  select case visibility when 'duo' then 2 when 'private' then 1 end into v_seats from jars where id = new.jar_id;
  if v_seats is null then
    raise exception 'jar_members only for duo and personal jars' using errcode = '23514';
  end if;
  if (select count(*) from jar_members where jar_id = new.jar_id) >= v_seats then
    raise exception 'jar is full' using errcode = '23514';
  end if;
  return new;
end $$;

-- Conversion -----------------------------------------------------------------

-- Everyone with a part in a shared private row, and the jar that becomes theirs. The maker keeps the row
-- (or the first person in it, when the maker's account is gone).
create temp table personal as
  select p.jar_id, p.user_id,
    case when row_number() over (partition by p.jar_id order by (p.user_id = j.created_by) desc nulls last, p.user_id) = 1
      then p.jar_id else gen_random_uuid() end as own_id
  from (select jar_id, user_id from public.jar_starts
        union select jar_id, author_id from public.notes
        union select id, created_by from public.jars where created_by is not null) p
  join public.jars j on j.id = p.jar_id and j.visibility = 'private';

insert into public.jars (id, kind_key, visibility, created_by)
  select p.own_id, j.kind_key, 'private', p.user_id from personal p join public.jars j on j.id = p.jar_id where p.own_id <> p.jar_id;

-- Only the jar changes; the guard is off so a note today's rules would refuse still moves.
alter table public.notes disable trigger notes_update_guard;
update public.notes n set jar_id = p.own_id from personal p
  where n.jar_id = p.jar_id and n.author_id = p.user_id and p.own_id <> p.jar_id;
alter table public.notes enable trigger notes_update_guard;

-- Someone who left has left their own jar: it stays hidden from them and its notes stay. A leave with no part in the jar goes.
update public.jar_leaves l set jar_id = p.own_id from personal p
  where l.jar_id = p.jar_id and l.user_id = p.user_id and p.own_id <> p.jar_id;
delete from public.jar_leaves l using public.jars j
  where j.id = l.jar_id and j.visibility = 'private'
    and not exists (select 1 from personal p where p.own_id = l.jar_id and p.user_id = l.user_id);

update public.jars j set circle_id = null, created_by = p.user_id from personal p where p.own_id = j.id;
-- Nobody started, wrote in or made these, so they hold no notes.
delete from public.jars where visibility = 'private' and circle_id is not null;
insert into public.jar_members (jar_id, user_id) select own_id, user_id from personal;

drop table personal;

alter table public.jars add constraint jars_group_check check ((visibility = 'circle') = (circle_id is not null));

-- Functions -------------------------------------------------------------------

-- For a personal jar this answers only about the caller: a mate who knows its id learns nothing.
create or replace function public.is_jar_member(p_jar_id uuid, p_user uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select coalesce((
    select case when j.circle_id is null
      then exists (select 1 from jar_members m where m.jar_id = j.id and m.user_id = p_user)
        and (j.visibility <> 'private' or p_user = auth.uid())
      else exists (select 1 from circle_members m where m.circle_id = j.circle_id and m.user_id = p_user)
    end from jars j where j.id = p_jar_id), false)
    and not exists (select 1 from jar_leaves l where l.jar_id = p_jar_id and l.user_id = p_user)
$$;

-- Only ever asked about the caller (the notes_read policy), so it answers about nobody else.
create or replace function public.has_left_jar(p_jar uuid, p_user uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select p_user = auth.uid() and exists (select 1 from jar_leaves where jar_id = p_jar and user_id = p_user)
$$;

-- Trimmed; blank is no name.
create function public.clean_jar_name(p_name text) returns text
language plpgsql immutable set search_path = public as $$
declare v_name text := nullif(btrim(p_name, E' \t\r\n'), '');
begin
  if char_length(v_name) > 40 then raise exception 'invalid_name'; end if;
  return v_name;
end $$;

drop function public.create_jar(uuid, text, text);
-- Always a new jar, unless p_id is one the caller already made (see below). A personal jar ignores the group: app 1.1.0 still sends one.
create function public.create_jar(p_circle_id uuid, p_kind text, p_visibility text, p_name text default null, p_id uuid default null) returns jars
language plpgsql security definer set search_path = public as $$
declare v_jar jars; v_me uuid := auth.uid();
begin
  if p_visibility not in ('private', 'circle') then raise exception 'invalid_visibility'; end if;
  if p_visibility = 'circle' and not is_circle_member(p_circle_id, v_me) then raise exception 'not_member'; end if;
  if not exists (select 1 from jar_kinds where key = p_kind) then raise exception 'unknown_kind'; end if;
  insert into jars (id, circle_id, kind_key, visibility, name, created_by)
  values (coalesce(p_id, gen_random_uuid()), case when p_visibility = 'circle' then p_circle_id end, p_kind, p_visibility, clean_jar_name(p_name), v_me)
  on conflict (id) do nothing returning * into v_jar;
  if not found then
    -- A repeat whose first reply was lost gets its jar, even when both run at once: the insert waits for the other to finish.
    -- Any other taken id gets one answer, whoever's it is.
    select * into v_jar from jars where id = p_id and created_by = v_me and is_jar_member(id, v_me);
    if not found then raise exception 'invalid_id'; end if;
    return v_jar;
  end if;
  if p_visibility = 'private' then
    insert into jar_members (jar_id, user_id) values (v_jar.id, v_me);
  end if;
  return v_jar;
end $$;

drop function public.create_duo(text, uuid);
create function public.create_duo(p_kind text, p_friend uuid default null, p_name text default null, p_id uuid default null) returns jars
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
  insert into jars (id, kind_key, visibility, name, code, created_by, seats_taken)
  values (coalesce(p_id, gen_random_uuid()), p_kind, 'duo', clean_jar_name(p_name), v_code, v_me, case when p_friend is null then 1 else 2 end)
  on conflict (id) do nothing returning * into v_jar;
  if not found then
    -- a repeat, as in create_jar
    select * into v_jar from jars where id = p_id and created_by = v_me and is_jar_member(id, v_me);
    if not found then raise exception 'invalid_id'; end if;
    return v_jar;
  end if;
  insert into jar_members (jar_id, user_id) values (v_jar.id, v_me);
  if p_friend is not null then
    insert into jar_members (jar_id, user_id) values (v_jar.id, p_friend);
  end if;
  return v_jar;
end $$;

create or replace function public.rename_jar(p_jar uuid, p_name text) returns void
language plpgsql security definer set search_path = public as $$
declare v_me uuid := auth.uid();
begin
  if v_me is null or not is_jar_member(p_jar, v_me) then raise exception 'not_member'; end if;
  if not exists (select 1 from jars where id = p_jar and created_by = v_me) then raise exception 'not_maker'; end if;
  update jars set name = clean_jar_name(p_name) where id = p_jar;
end $$;

create or replace function public.leave_jar(p_jar uuid) returns void
language plpgsql security definer set search_path = public as $$
declare v_me uuid := auth.uid();
begin
  perform 1 from jars where id = p_jar for update; -- two duo members leaving at once must not orphan the row
  if v_me is null or not is_jar_member(p_jar, v_me) then raise exception 'not_member'; end if;
  if (select circle_id from jars where id = p_jar) is null then
    delete from jar_members where jar_id = p_jar and user_id = v_me;
    if not exists (select 1 from jar_members where jar_id = p_jar) then delete from jars where id = p_jar; -- always so for a personal jar
    else insert into jar_leaves (jar_id, user_id) values (p_jar, v_me) on conflict do nothing; end if; -- the seat stays taken
  else
    insert into jar_leaves (jar_id, user_id) values (p_jar, v_me) on conflict do nothing;
  end if;
end $$;

drop function public.my_jars();
-- One column more, last: sealed_count, the notes still sealed in the jar, as in jar_summary.
-- A personal jar's only member is the caller, so membership is its whole rule.
create function public.my_jars() returns table (id uuid, circle_id uuid, circle_name text, kind_key text, visibility text,
  name text, code text, created_by uuid, member_count int, dropped_count int, my_dropped boolean,
  next_opening timestamptz, partner_name text, my_last_note timestamptz, leave_deletes boolean,
  opened_at timestamptz, opened_count int, sealed_count int)
language sql stable security definer set search_path = public as $$
  select j.id, j.circle_id, c.name, j.kind_key, j.visibility, j.name, j.code, j.created_by,
    (case j.visibility when 'private' then 1
      when 'duo' then j.seats_taken
      else (select count(*) from circle_members m where m.circle_id = j.circle_id
            and not exists (select 1 from jar_leaves l where l.jar_id = j.id and l.user_id = m.user_id)) end)::int,
    (select count(distinct n.author_id) from notes n where n.jar_id = j.id and is_jar_member(j.id, n.author_id)
       and n.created_at > now() - interval '7 days')::int,
    exists (select 1 from notes n where n.jar_id = j.id and n.author_id = auth.uid()
       and n.created_at > now() - interval '7 days'),
    jar_next_opening(greatest(now(), jar_start())),
    (select p.display_name from profiles p
       where j.visibility = 'duo' and p.id <> auth.uid()
         and (exists (select 1 from jar_members m where m.jar_id = j.id and m.user_id = p.id)
              or exists (select 1 from jar_leaves l where l.jar_id = j.id and l.user_id = p.id)) limit 1),
    (select max(n.created_at) from notes n where n.jar_id = j.id and n.author_id = auth.uid()),
    j.circle_id is null and (select count(*) from jar_members m where m.jar_id = j.id) = 1,
    o.opened_at, o.opened_count::int, o.sealed_count::int
  from jars j left join circles c on c.id = j.circle_id
  left join lateral (
    select max(n.opens_at) filter (where n.opens_at <= now()) as opened_at,
      count(*) filter (where n.opens_at = (select max(n2.opens_at) from notes n2 where n2.jar_id = j.id and n2.opens_at <= now())) as opened_count,
      count(*) filter (where now() < n.opens_at) as sealed_count
    from notes n where n.jar_id = j.id
  ) o on true
  where is_jar_member(j.id, auth.uid())
$$;

-- my_notes and total_notes are what is sealed inside right now: a note that has opened is no longer in the jar.
-- The rest is about every note I ever added. A leaver's sealed notes still count, as the others will read them.
create or replace function public.jar_summary(p_jar_id uuid)
returns table (my_notes int, total_notes int, my_weeks int, dropped_this_week boolean, next_opening timestamptz)
language plpgsql stable security definer set search_path = public as $$
#variable_conflict use_column
declare v_me uuid := auth.uid();
begin
  if v_me is null or not is_jar_member(p_jar_id, v_me) then raise exception 'not_member'; end if;
  return query select
    (select count(*)::int from notes n where n.jar_id = p_jar_id and n.author_id = v_me and now() < n.opens_at),
    (select count(*)::int from notes n where n.jar_id = p_jar_id and now() < n.opens_at),
    (select count(distinct date_trunc('week', n.created_at at time zone 'Asia/Kolkata'))::int
       from notes n where n.jar_id = p_jar_id and n.author_id = v_me),
    exists (select 1 from notes n where n.jar_id = p_jar_id and n.author_id = v_me
       and n.created_at > now() - interval '7 days'),
    jar_next_opening(now());
end $$;

drop function public.jar_streaks(uuid);
-- Counts and who wrote, never words: notes is how many of that person's are still sealed in the jar.
create function public.jar_streaks(p_jar_id uuid)
returns table (user_id uuid, display_name text, avatar text, dropped_this_week boolean, notes int)
language plpgsql stable security definer set search_path = public as $$
#variable_conflict use_column
declare v_circle uuid;
begin
  if auth.uid() is null or not is_jar_member(p_jar_id, auth.uid()) then raise exception 'not_member'; end if;
  select circle_id into v_circle from jars where id = p_jar_id;
  return query
    select p.id, p.display_name, p.avatar,
      exists (select 1 from notes n where n.jar_id = p_jar_id and n.author_id = p.id
        and n.created_at > now() - interval '7 days'),
      (select count(*)::int from notes n where n.jar_id = p_jar_id and n.author_id = p.id and now() < n.opens_at)
    from profiles p
    where p.id in (select m.user_id from jar_members m where m.jar_id = p_jar_id
                   union select c.user_id from circle_members c where c.circle_id = v_circle
                   and not exists (select 1 from jar_leaves l where l.jar_id = p_jar_id and l.user_id = c.user_id));
end $$;

-- A personal jar belongs to no group that would outlive it, so it goes with the account.
create or replace function public.delete_account() returns void
language sql security definer set search_path = public as $$
  delete from jars j using jar_members m where m.jar_id = j.id and m.user_id = auth.uid() and j.visibility = 'private';
  delete from auth.users where id = auth.uid()
$$;

drop table public.jar_starts;

-- Editing a note ----------------------------------------------------------------

-- Editing stops at 24 hours or at the opening, whichever comes first: what others have read cannot change.
-- Deleting keeps its plain 24 hours (notes_delete, jar_media_delete), so a delete waiting in the app's undo window still goes through.
alter policy notes_update on public.notes
  using (author_id = auth.uid() and now() < created_at + interval '24 hours' and now() < opens_at)
  with check (author_id = auth.uid() and now() < created_at + interval '24 hours' and now() < opens_at);

-- The same for its photo and voice files, which could otherwise be overwritten in place.
create function public.note_media_editable(p_object_name text) returns boolean
language sql stable security definer set search_path = public as $$
  select case when note_media_ok(p_object_name, true) -- also checks the name, so the cast below is safe
    then not exists (select 1 from notes where id = split_part(p_object_name, '/', 2)::uuid and now() >= opens_at)
    else false end
$$;
alter policy jar_media_insert on storage.objects
  with check (bucket_id in ('photos', 'voice') and public.note_media_editable(name));
alter policy jar_media_update on storage.objects
  using (bucket_id in ('photos', 'voice') and public.note_media_editable(name))
  with check (bucket_id in ('photos', 'voice') and public.note_media_editable(name));

revoke execute on function public.clean_jar_name(text), public.create_jar(uuid, text, text, text, uuid), public.create_duo(text, uuid, text, uuid),
  public.my_jars(), public.jar_streaks(uuid), public.note_media_editable(text) from public, anon, authenticated;
grant execute on function public.create_jar(uuid, text, text, text, uuid), public.create_duo(text, uuid, text, uuid), public.my_jars(), public.jar_streaks(uuid), public.note_media_editable(text) to authenticated;
