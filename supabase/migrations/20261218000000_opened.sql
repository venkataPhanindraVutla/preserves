-- my_jars also says which notes have opened: the latest opening I can read, and how many opened with it.
drop function public.my_jars();

create function public.my_jars() returns table (id uuid, circle_id uuid, circle_name text, kind_key text, visibility text,
  name text, code text, created_by uuid, member_count int, dropped_count int, my_dropped boolean,
  next_opening timestamptz, partner_name text, my_last_note timestamptz, leave_deletes boolean,
  opened_at timestamptz, opened_count int)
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
    j.visibility = 'duo' and (select count(*) from jar_members m where m.jar_id = j.id) = 1,
    o.opened_at, coalesce(o.opened_count, 0)::int
  from jars j left join circles c on c.id = j.circle_id
  -- same rule as notes_read: opened notes, and in a private jar only mine (the caller is a member here)
  left join lateral (
    select max(n.opens_at) as opened_at,
      count(*) filter (where n.opens_at = (select max(n2.opens_at) from notes n2 where n2.jar_id = j.id
        and n2.opens_at <= now() and (j.visibility <> 'private' or n2.author_id = auth.uid()))) as opened_count
    from notes n where n.jar_id = j.id and n.opens_at <= now()
      and (j.visibility <> 'private' or n.author_id = auth.uid())
  ) o on true
  where is_jar_member(j.id, auth.uid())
    and (j.visibility <> 'private' or j.created_by = auth.uid()
         or exists (select 1 from jar_starts st where st.jar_id = j.id and st.user_id = auth.uid())
         or exists (select 1 from notes n where n.jar_id = j.id and n.author_id = auth.uid()))
$$;

revoke execute on function public.my_jars() from public, anon, authenticated;
grant execute on function public.my_jars() to authenticated;
