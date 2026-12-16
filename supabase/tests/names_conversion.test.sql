-- pgTAP: 20261219000000_names.sql turns shared private rows into one personal jar each.
-- It rebuilds the old schema from the migrations this database recorded, seeds it, then runs that migration's own
-- recorded statements: the real ones, not a copy. Everything rolls back.
begin;
create extension if not exists pgtap with schema extensions;
set local client_min_messages = warning;
select plan(32);

create schema tt;
grant usage on schema tt to authenticated;
create function tt.login(uid uuid) returns void language plpgsql as $$
begin
  perform set_config('request.jwt.claims', json_build_object('sub', uid, 'role', 'authenticated')::text, true);
  perform set_config('role', 'authenticated', true);
end $$;
-- Runs the recorded statements of every migration in [p_from, p_to].
create function tt.migrate(p_from text, p_to text) returns void language plpgsql as $$
declare s text;
begin
  for s in select o.s from supabase_migrations.schema_migrations m, unnest(m.statements) with ordinality o(s, i)
           where m.version between p_from and p_to order by m.version, o.i loop
    execute s;
  end loop;
end $$;

select is((select count(*) from supabase_migrations.schema_migrations where version = '20261219000000'), 1::bigint, 'the names migration is applied here');

-- the old shape
drop schema public cascade;
create schema public;
grant usage on schema public to anon, authenticated, service_role;
select tt.migrate('0', '20261218999999');
select has_table('public', 'jar_starts', 'old shape: private rows are shared');

-- a: maker. b: started and wrote. c: wrote, then left the jar. d: started only. e: in the group, no part in it but a stray leave.
-- f: wrote, then left the group.
insert into auth.users (id, email, raw_user_meta_data)
  select ('a1000000-0000-0000-0000-00000000000' || n)::uuid, 'conv' || n || '@test.in', '{}' from generate_series(1, 6) n;
insert into public.circles (id, name, code) values ('c1000000-0000-0000-0000-000000000001', 'Group', 'CDNV22');
insert into public.circle_members (circle_id, user_id)
  select 'c1000000-0000-0000-0000-000000000001', ('a1000000-0000-0000-0000-00000000000' || n)::uuid from generate_series(1, 5) n;
insert into public.jars (id, circle_id, kind_key, visibility, code, created_by) values
  ('d1000000-0000-0000-0000-000000000001', 'c1000000-0000-0000-0000-000000000001', 'beauty',  'private', null, 'a1000000-0000-0000-0000-000000000001'),
  ('d1000000-0000-0000-0000-000000000002', 'c1000000-0000-0000-0000-000000000001', 'songs',   'private', null, 'a1000000-0000-0000-0000-000000000001'),
  ('d1000000-0000-0000-0000-000000000003', 'c1000000-0000-0000-0000-000000000001', 'letters', 'private', null, null),
  ('d1000000-0000-0000-0000-000000000004', 'c1000000-0000-0000-0000-000000000001', 'places',  'private', null, null),
  ('d1000000-0000-0000-0000-000000000005', 'c1000000-0000-0000-0000-000000000001', 'beauty',  'circle',  null, 'a1000000-0000-0000-0000-000000000001'),
  ('d1000000-0000-0000-0000-000000000006', null, 'beauty', 'duo', 'CDNV33', 'a1000000-0000-0000-0000-000000000001'),
  ('d1000000-0000-0000-0000-000000000007', 'c1000000-0000-0000-0000-000000000001', 'worries', 'private', null, 'a1000000-0000-0000-0000-000000000004'); -- its maker is not the lowest user id in it
insert into public.jar_members (jar_id, user_id) values ('d1000000-0000-0000-0000-000000000006', 'a1000000-0000-0000-0000-000000000001');
insert into public.jar_starts (jar_id, user_id) values
  ('d1000000-0000-0000-0000-000000000001', 'a1000000-0000-0000-0000-000000000001'),
  ('d1000000-0000-0000-0000-000000000001', 'a1000000-0000-0000-0000-000000000002'),
  ('d1000000-0000-0000-0000-000000000001', 'a1000000-0000-0000-0000-000000000004'),
  ('d1000000-0000-0000-0000-000000000002', 'a1000000-0000-0000-0000-000000000001'),
  ('d1000000-0000-0000-0000-000000000003', 'a1000000-0000-0000-0000-000000000002'),
  ('d1000000-0000-0000-0000-000000000003', 'a1000000-0000-0000-0000-000000000004'),
  ('d1000000-0000-0000-0000-000000000007', 'a1000000-0000-0000-0000-000000000002'),
  ('d1000000-0000-0000-0000-000000000007', 'a1000000-0000-0000-0000-000000000004');
insert into public.jar_leaves (jar_id, user_id, at) values
  ('d1000000-0000-0000-0000-000000000001', 'a1000000-0000-0000-0000-000000000003', '2026-12-16 10:00+00'),
  ('d1000000-0000-0000-0000-000000000001', 'a1000000-0000-0000-0000-000000000005', '2026-12-16 10:00+00'),
  ('d1000000-0000-0000-0000-000000000002', 'a1000000-0000-0000-0000-000000000001', '2026-12-16 10:00+00'), -- the live case: the maker left, their note remains
  ('d1000000-0000-0000-0000-000000000005', 'a1000000-0000-0000-0000-000000000002', '2026-12-16 10:00+00');
insert into public.notes (id, jar_id, author_id, created_at, opens_at, body, photo_path) values
  ('e1000000-0000-0000-0000-000000000001', 'd1000000-0000-0000-0000-000000000001', 'a1000000-0000-0000-0000-000000000001', now() - interval '2 days', now() + interval '9 days', 'a sealed', null),
  ('e1000000-0000-0000-0000-000000000002', 'd1000000-0000-0000-0000-000000000001', 'a1000000-0000-0000-0000-000000000002', now() - interval '90 days', now() - interval '1 day', 'b opened', 'a1000000-0000-0000-0000-000000000002/e1000000-0000-0000-0000-000000000002/photo.jpg'),
  ('e1000000-0000-0000-0000-000000000003', 'd1000000-0000-0000-0000-000000000001', 'a1000000-0000-0000-0000-000000000002', now() - interval '2 days', now() + interval '9 days', 'b sealed', null),
  ('e1000000-0000-0000-0000-000000000004', 'd1000000-0000-0000-0000-000000000001', 'a1000000-0000-0000-0000-000000000003', now() - interval '90 days', now() - interval '1 day', 'c opened', null),
  ('e1000000-0000-0000-0000-000000000005', 'd1000000-0000-0000-0000-000000000001', 'a1000000-0000-0000-0000-000000000006', now() - interval '90 days', now() - interval '1 day', 'f opened', null),
  ('e1000000-0000-0000-0000-000000000006', 'd1000000-0000-0000-0000-000000000002', 'a1000000-0000-0000-0000-000000000001', now() - interval '2 days', now() + interval '9 days', 'a left', null),
  ('e1000000-0000-0000-0000-000000000007', 'd1000000-0000-0000-0000-000000000003', 'a1000000-0000-0000-0000-000000000004', now() - interval '2 days', now() + interval '9 days', 'd letter', null),
  -- today's rules would refuse this one (no photos in letters); the move must carry it anyway
  ('e1000000-0000-0000-0000-000000000008', 'd1000000-0000-0000-0000-000000000003', 'a1000000-0000-0000-0000-000000000004', now() - interval '2 days', now() + interval '9 days', 'd odd', 'old/path.jpg'),
  ('e1000000-0000-0000-0000-000000000009', 'd1000000-0000-0000-0000-000000000005', 'a1000000-0000-0000-0000-000000000002', now() - interval '2 days', now() + interval '9 days', 'shared', null),
  ('e1000000-0000-0000-0000-00000000000a', 'd1000000-0000-0000-0000-000000000006', 'a1000000-0000-0000-0000-000000000001', now() - interval '2 days', now() + interval '9 days', 'duo', null);
create table tt.old_notes as select * from public.notes;
create table tt.old_jars as select * from public.jars;
create table tt.old_leaves as select * from public.jar_leaves;

select tt.migrate('20261219000000', '20261219000000');

-- nothing lost, nothing altered
select is((select count(*) from public.notes), 10::bigint, 'conversion: every note is still there');
select is_empty($$ (select to_jsonb(n) - 'jar_id' from public.notes n) except (select to_jsonb(o) - 'jar_id' from tt.old_notes o) $$, 'conversion: notes differ only in their jar (author, times, opens_at, words, media paths)');
select is_empty($$ select 1 from public.notes n join tt.old_notes o using (id) join public.jars j on j.id = n.jar_id join tt.old_jars oj on oj.id = o.jar_id
  where (j.kind_key, j.visibility) is distinct from (oj.kind_key, oj.visibility) $$, 'conversion: each note is in a jar of the same kind and visibility');
select is_empty($$ select 1 from public.notes n join tt.old_notes o using (id) join public.jars j on j.id = n.jar_id
  where j.visibility <> 'private' and n.jar_id <> o.jar_id $$, 'conversion: notes in shared jars did not move');

-- one personal jar per person
select is_empty($$ select 1 from public.notes n join public.jars j on j.id = n.jar_id where j.visibility = 'private' and j.created_by is distinct from n.author_id $$, 'conversion: a personal jar holds only its maker''s notes');
select is_empty($$ select 1 from public.jars j where j.visibility = 'private' and (j.circle_id is not null
  or (select array_agg(m.user_id) from public.jar_members m where m.jar_id = j.id) is distinct from array[j.created_by]) $$, 'conversion: a personal jar has no group and exactly its maker as member');
select results_eq($$ select kind_key, right(created_by::text, 1) from public.jars where visibility = 'private' order by 1, 2 $$,
  $$ values ('beauty', '1'), ('beauty', '2'), ('beauty', '3'), ('beauty', '4'), ('beauty', '6'), ('letters', '2'), ('letters', '4'), ('songs', '1'), ('worries', '2'), ('worries', '4') $$,
  'conversion: one jar per old jar and person with a start, a note or authorship, and an unused row goes');
select results_eq($$ select right(id::text, 1), right(created_by::text, 1) from public.jars where id in ('d1000000-0000-0000-0000-000000000001', 'd1000000-0000-0000-0000-000000000002', 'd1000000-0000-0000-0000-000000000007') order by 1 $$,
  $$ values ('1', '1'), ('2', '1'), ('7', '4') $$, 'conversion: the maker keeps the original row, whoever else started it');
select is((select count(*) from public.jars where id = 'd1000000-0000-0000-0000-000000000003' and created_by is not null), 1::bigint, 'conversion: with the maker''s account gone, someone in it keeps the row');
select is_empty($$ (select * from tt.old_jars where visibility <> 'private') except (select * from public.jars) $$, 'conversion: shared jars are untouched');

-- leaves
select is((select count(*) from public.jar_leaves), 3::bigint, 'conversion: leaves are kept, except one by someone with no part in the jar');
select is((select l.at from public.jar_leaves l join public.jars j on j.id = l.jar_id where j.visibility = 'private' and l.user_id = 'a1000000-0000-0000-0000-000000000003' and j.created_by = l.user_id), '2026-12-16 10:00+00'::timestamptz, 'conversion: a leave follows the person to their own jar, time unchanged');

-- as each person sees it
select tt.login('a1000000-0000-0000-0000-000000000001');
select results_eq($$ select right(id::text, 1) from public.my_jars() order by 1 $$, $$ values ('1'), ('5'), ('6') $$, 'maker: sees the jar, the group jar and the duo, not the jar they left');
select is((select my_notes from public.jar_summary('d1000000-0000-0000-0000-000000000001')), 1, 'maker: one note of their own in it');
select is((select count(*) from public.notes where jar_id = 'd1000000-0000-0000-0000-000000000002'), 0::bigint, 'maker: the note in the jar they left stays out of reach');
select tt.login('a1000000-0000-0000-0000-000000000002');
select is((select count(*) from public.my_jars() where visibility = 'private'), 3::bigint, 'starter: all three of their jars are listed');
select is((select count(*) from public.jars where visibility = 'private' and created_by <> auth.uid()), 0::bigint, 'starter: sees no one else''s personal jar');
select is((select count(*) from public.jars where id = 'd1000000-0000-0000-0000-000000000001'), 0::bigint, 'starter: the maker''s row is gone for them');
select is((select array_agg(body) from public.notes), array['b opened'], 'starter: reads their own opened note and nothing else');
select is((select opened_count from public.my_jars() where kind_key = 'beauty'), 1, 'starter: the opened note still counts as opened');
select tt.login('a1000000-0000-0000-0000-000000000003');
select is((select count(*) from public.my_jars() where visibility = 'private'), 0::bigint, 'leaver: no personal jar is shown');
select is((select count(*) from public.jars where visibility = 'private'), 0::bigint, 'leaver: nor in the table');
select is((select count(*) from public.notes), 0::bigint, 'leaver: and the notes stay out of reach');
select tt.login('a1000000-0000-0000-0000-000000000005');
select is((select count(*) from public.jars where visibility = 'private'), 0::bigint, 'group mate with no part in it: gets no jar');
select tt.login('a1000000-0000-0000-0000-000000000006');
select is((select array_agg(body) from public.notes), array['f opened'], 'left the group: still reads their own opened note');
select is((select count(*) from public.my_jars()), 1::bigint, 'left the group: their personal jar is theirs');

-- the new shape
reset role;
select hasnt_table('public', 'jar_starts', 'new shape: jar_starts is gone');
select is((select tgenabled from pg_trigger where tgname = 'notes_update_guard'), 'O', 'new shape: the note guard is on again');
select throws_ok($$ insert into public.jars (circle_id, kind_key, visibility) values ('c1000000-0000-0000-0000-000000000001', 'beauty', 'private') $$, '23514', null, 'new shape: a personal jar cannot have a group');
select throws_ok($$ insert into public.jar_members (jar_id, user_id) values ('d1000000-0000-0000-0000-000000000001', 'a1000000-0000-0000-0000-000000000002') $$, '23514', null, 'new shape: a personal jar takes no second member');

select * from finish();
rollback;
