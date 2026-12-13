-- Join codes ignore every whitespace character, not only the ends: "AB 12CD" joins AB12CD.
create or replace function public.join_circle(p_code text) returns text
language plpgsql security definer set search_path = public as $$
declare v_id uuid;
begin
  if (select count(*) from join_attempts where user_id = auth.uid() and at > now() - interval '1 hour') >= 20 then
    return 'too_many_tries';
  end if;
  select id into v_id from circles where code = upper(regexp_replace(p_code, '\s', '', 'g'));
  if not found then
    insert into join_attempts (user_id) values (auth.uid());
    return 'not_found';
  end if;
  insert into circle_members (circle_id, user_id) values (v_id, auth.uid()) on conflict do nothing;
  if not found then return 'already_member'; end if;
  return 'joined';
end $$;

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
  if (select count(*) from jar_members where jar_id = v_id) >= 2 then return 'full'; end if;
  insert into jar_members (jar_id, user_id) values (v_id, v_me);
  return 'joined';
end $$;

revoke execute on function public.join_circle(text), public.join_jar(text) from public, anon, authenticated;
grant execute on function public.join_circle(text), public.join_jar(text) to authenticated;
