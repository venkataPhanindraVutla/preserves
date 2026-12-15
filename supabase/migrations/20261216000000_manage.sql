-- Waiting means no note from me in the last 7 days (rolling), here and in jar_summary / jar_streaks.
-- Manage: leave a jar, rename jars and circles, rotate a circle's code, remove members, delete circles, list my jars.

create table public.jar_leaves (
  jar_id uuid not null references public.jars (id) on delete cascade,
  user_id uuid not null references auth.users (id) on delete cascade,
  at timestamptz not null default now(),
  primary key (jar_id, user_id)
);
alter table public.jar_leaves enable row level security; -- no policies: only the functions below touch it
revoke all on public.jar_leaves from anon, authenticated;

-- Who has started a private jar. The private row is shared per (circle, kind); each member sees it only once they start it.
create table public.jar_starts (
  jar_id uuid not null references public.jars (id) on delete cascade,
  user_id uuid not null references auth.users (id) on delete cascade,
  primary key (jar_id, user_id)
);
alter table public.jar_starts enable row level security; -- no policies: only the functions below touch it
revoke all on public.jar_starts from anon, authenticated;
insert into public.jar_starts (jar_id, user_id) select id, created_by from public.jars where visibility = 'private' and created_by is not null;

alter table public.jars add column name text check (name is null or char_length(name) between 1 and 40);

-- Seats a duo has ever handed out (members plus leavers plus accounts since deleted). Never goes down, so a freed seat cannot be re-sold.
alter table public.jars add column seats_taken int not null default 0;
update public.jars j set seats_taken = (select count(*) from jar_members m where m.jar_id = j.id) + (select count(*) from jar_leaves l where l.jar_id = j.id)
  where j.visibility = 'duo';

create or replace function public.create_duo(p_kind text, p_friend uuid default null) returns jars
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
  insert into jars (kind_key, visibility, code, created_by, seats_taken)
  values (p_kind, 'duo', v_code, v_me, case when p_friend is null then 1 else 2 end) returning * into v_jar;
  insert into jar_members (jar_id, user_id) values (v_jar.id, v_me);
  if p_friend is not null then
    insert into jar_members (jar_id, user_id) values (v_jar.id, p_friend);
  end if;
  return v_jar;
end $$;

create or replace function public.is_jar_member(p_jar_id uuid, p_user uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select coalesce((
    select case when j.visibility = 'duo'
      then exists (select 1 from jar_members m where m.jar_id = j.id and m.user_id = p_user)
      else exists (select 1 from circle_members m where m.circle_id = j.circle_id and m.user_id = p_user)
    end from jars j where j.id = p_jar_id), false)
    and not exists (select 1 from jar_leaves l where l.jar_id = p_jar_id and l.user_id = p_user)
$$;

create or replace function public.create_jar(p_circle_id uuid, p_kind text, p_visibility text) returns jars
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
  delete from jar_leaves where jar_id = v_jar.id and user_id = auth.uid(); -- starting it again is coming back
  if p_visibility = 'private' then
    insert into jar_starts (jar_id, user_id) values (v_jar.id, auth.uid()) on conflict do nothing;
  end if;
  return v_jar;
end $$;

create function public.my_jars() returns table (id uuid, circle_id uuid, circle_name text, kind_key text, visibility text,
  name text, code text, created_by uuid, member_count int, dropped_count int, my_dropped boolean,
  next_opening timestamptz, partner_name text, my_last_note timestamptz, leave_deletes boolean)
language sql stable security definer set search_path = public as $$
  select j.id, j.circle_id, c.name, j.kind_key, j.visibility, j.name, j.code, j.created_by,
    (case when j.visibility = 'private' then 1
      when j.visibility = 'duo'
      then j.seats_taken
      else (select count(*) from circle_members m where m.circle_id = j.circle_id
            and not exists (select 1 from jar_leaves l where l.jar_id = j.id and l.user_id = m.user_id)) end)::int,
    (select count(distinct n.author_id) from notes n where n.jar_id = j.id and is_jar_member(j.id, n.author_id)
       and (j.visibility <> 'private' or n.author_id = auth.uid())
       and n.created_at > now() - interval '7 days')::int,
    exists (select 1 from notes n where n.jar_id = j.id and n.author_id = auth.uid()
       and n.created_at > now() - interval '7 days'),
    jar_next_opening(greatest(now(), jar_start())),
    (select p.display_name from profiles p
       where j.visibility = 'duo' and p.id <> auth.uid()
         and (exists (select 1 from jar_members m where m.jar_id = j.id and m.user_id = p.id)
              or exists (select 1 from jar_leaves l where l.jar_id = j.id and l.user_id = p.id)) limit 1),
    (select max(n.created_at) from notes n where n.jar_id = j.id and n.author_id = auth.uid()),
    j.visibility = 'duo' and (select count(*) from jar_members m where m.jar_id = j.id) = 1
  from jars j left join circles c on c.id = j.circle_id
  where is_jar_member(j.id, auth.uid())
    and (j.visibility <> 'private' or j.created_by = auth.uid()
         or exists (select 1 from jar_starts st where st.jar_id = j.id and st.user_id = auth.uid())
         or exists (select 1 from notes n where n.jar_id = j.id and n.author_id = auth.uid()))
$$;

create function public.leave_jar(p_jar uuid) returns void
language plpgsql security definer set search_path = public as $$
declare v_me uuid := auth.uid();
begin
  perform 1 from jars where id = p_jar for update; -- two duo members leaving at once must not orphan the row
  if v_me is null or not is_jar_member(p_jar, v_me) then raise exception 'not_member'; end if;
  if (select visibility from jars where id = p_jar) = 'duo' then
    delete from jar_members where jar_id = p_jar and user_id = v_me;
    if not exists (select 1 from jar_members where jar_id = p_jar) then delete from jars where id = p_jar;
    else insert into jar_leaves (jar_id, user_id) values (p_jar, v_me) on conflict do nothing; end if; -- the seat stays taken
  else
    insert into jar_leaves (jar_id, user_id) values (p_jar, v_me) on conflict do nothing;
  end if;
end $$;

create function public.rename_jar(p_jar uuid, p_name text) returns void
language plpgsql security definer set search_path = public as $$
declare v_me uuid := auth.uid(); v_name text := nullif(btrim(coalesce(p_name, '')), '');
begin
  if v_me is null or not is_jar_member(p_jar, v_me) then raise exception 'not_member'; end if;
  if (select visibility from jars where id = p_jar) = 'private' then raise exception 'private_jar'; end if;
  if not exists (select 1 from jars where id = p_jar and created_by = v_me) then raise exception 'not_maker'; end if;
  if char_length(v_name) > 40 then raise exception 'invalid_name'; end if;
  update jars set name = v_name where id = p_jar;
end $$;

create function public.rename_circle(p_circle uuid, p_name text) returns void
language plpgsql security definer set search_path = public as $$
declare v_name text := btrim(coalesce(p_name, ''));
begin
  if not exists (select 1 from circles where id = p_circle and created_by = auth.uid()) then raise exception 'not_maker'; end if;
  if not is_circle_member(p_circle, auth.uid()) then raise exception 'not_member'; end if;
  if char_length(v_name) not between 2 and 40 then raise exception 'invalid_name'; end if;
  update circles set name = v_name where id = p_circle;
end $$;

create function public.remove_circle_member(p_circle uuid, p_user uuid) returns void
language plpgsql security definer set search_path = public as $$
declare v_code text;
begin
  if not exists (select 1 from circles where id = p_circle and created_by = auth.uid()) then raise exception 'not_maker'; end if;
  if not is_circle_member(p_circle, auth.uid()) then raise exception 'not_member'; end if;
  if p_user = auth.uid() then raise exception 'use_leave'; end if;
  delete from circle_members where circle_id = p_circle and user_id = p_user;
  loop -- the removed member still has the old code, so it changes
    v_code := gen_code();
    exit when not exists (select 1 from circles where code = v_code);
  end loop;
  update circles set code = v_code where id = p_circle;
end $$;

create function public.new_circle_code(p_circle uuid) returns text
language plpgsql security definer set search_path = public as $$
declare v_code text;
begin
  if not exists (select 1 from circles where id = p_circle and created_by = auth.uid()) then raise exception 'not_maker'; end if;
  if not is_circle_member(p_circle, auth.uid()) then raise exception 'not_member'; end if;
  loop
    v_code := gen_code();
    exit when not exists (select 1 from circles where code = v_code);
  end loop;
  update circles set code = v_code where id = p_circle;
  return v_code;
end $$;

create function public.delete_circle(p_circle uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not exists (select 1 from circles where id = p_circle and created_by = auth.uid()) then raise exception 'not_maker'; end if;
  if not is_circle_member(p_circle, auth.uid()) then raise exception 'not_member'; end if;
  if exists (select 1 from notes n join jars j on j.id = n.jar_id where j.circle_id = p_circle) then raise exception 'has_notes'; end if;
  delete from circles where id = p_circle;
end $$;

-- A duo seat, once taken, stays taken (leaving or deleting an account does not free it), so a stranger cannot be handed it.
create or replace function public.join_jar(p_code text) returns text
language plpgsql security definer set search_path = public as $$
declare v_id uuid; v_me uuid := auth.uid();
begin
  if (select count(*) from join_attempts where user_id = v_me and at > now() - interval '1 hour') >= 20 then
    return 'too_many_tries';
  end if;
  select id into v_id from jars where code = upper(regexp_replace(p_code, '\s', '', 'g')) and visibility = 'duo' for update;
  if not found then
    insert into join_attempts (user_id) values (v_me);
    return 'not_found';
  end if;
  if exists (select 1 from jar_members where jar_id = v_id and user_id = v_me) then return 'already_member'; end if;
  if (select seats_taken from jars where id = v_id) >= 2 then return 'full'; end if;
  insert into jar_members (jar_id, user_id) values (v_id, v_me);
  update jars set seats_taken = seats_taken + 1 where id = v_id;
  return 'joined';
end $$;

create or replace function public.jar_summary(p_jar_id uuid)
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
       and n.created_at > now() - interval '7 days'),
    jar_next_opening(now());
end $$;

create or replace function public.jar_streaks(p_jar_id uuid)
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
        and n.created_at > now() - interval '7 days')
    from profiles p
    where p.id in (select m.user_id from jar_members m where m.jar_id = p_jar_id
                   union select c.user_id from circle_members c where c.circle_id = v_circle
                   and not exists (select 1 from jar_leaves l where l.jar_id = p_jar_id and l.user_id = c.user_id));
end $$;

-- Someone who left a jar loses their own notes in it too. (Leaving the whole circle keeps the old rule: own opened notes stay readable.)
create or replace function public.note_readable(n notes, p_user uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select (n.author_id = p_user and not exists (select 1 from jar_leaves l where l.jar_id = n.jar_id and l.user_id = p_user) and (now() < n.created_at + interval '24 hours' or now() >= n.opens_at))
      or (now() >= n.opens_at and is_jar_member(n.jar_id, p_user)
          and exists (select 1 from jars j where j.id = n.jar_id and j.visibility <> 'private'))
$$;

create function public.has_left_jar(p_jar uuid, p_user uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from jar_leaves where jar_id = p_jar and user_id = p_user)
$$;

drop policy notes_read on public.notes;
create policy notes_read on public.notes for select to authenticated using (
  (author_id = auth.uid() and not public.has_left_jar(jar_id, auth.uid()) and (now() < created_at + interval '24 hours' or now() >= opens_at))
  or (now() >= opens_at and public.is_jar_member(jar_id, auth.uid())
      and exists (select 1 from public.jars j where j.id = notes.jar_id and j.visibility <> 'private')));

revoke execute on function public.is_jar_member(uuid, uuid), public.create_jar(uuid, text, text) from public, anon, authenticated;
grant execute on function public.is_jar_member(uuid, uuid), public.create_jar(uuid, text, text) to authenticated;
revoke execute on function public.has_left_jar(uuid, uuid), public.my_jars(), public.leave_jar(uuid), public.rename_jar(uuid, text), public.rename_circle(uuid, text),
  public.remove_circle_member(uuid, uuid), public.new_circle_code(uuid), public.delete_circle(uuid) from public, anon, authenticated;
grant execute on function public.has_left_jar(uuid, uuid), public.my_jars(), public.leave_jar(uuid), public.rename_jar(uuid, text), public.rename_circle(uuid, text),
  public.remove_circle_member(uuid, uuid), public.new_circle_code(uuid), public.delete_circle(uuid) to authenticated;
