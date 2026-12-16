-- pgTAP: circles, jars, the seal, media. Run: supabase test db
begin;
create extension if not exists pgtap with schema extensions;
select plan(363);

-- jar_start() is redefined so every case works on any date; the transaction rolls it back.
create or replace function public.jar_start() returns timestamptz language sql as $$ select '2000-01-01'::timestamptz $$;

-- Helpers: act as a signed-in user, or go back to the test superuser (reset role).
create schema tt;
grant usage on schema tt to authenticated, anon;
create function tt.login(uid uuid) returns void language plpgsql as $$
begin
  perform set_config('request.jwt.claims', json_build_object('sub', uid, 'role', 'authenticated')::text, true);
  perform set_config('role', 'authenticated', true);
end $$;
-- Runs a write as the current user and returns how many rows it changed.
create function tt.changed(q text) returns bigint language plpgsql as $$
declare n bigint; begin perform set_config('storage.allow_delete_query', 'true', true); execute q; get diagnostics n = row_count; return n; end $$;
create function tt.d(p_id uuid, p_jar uuid, p_body text default null, p_at timestamptz default null,
  p_link text default null, p_place text default null, p_lat float8 default null, p_lng float8 default null,
  p_photo text default null, p_voice text default null) returns text language sql as $$
  select public.drop_note(p_id, p_jar, p_at, p_body, p_link, p_place, p_lat, p_lng, p_photo, p_voice) $$;
grant execute on all functions in schema tt to authenticated, anon;

insert into auth.users (id, email, raw_user_meta_data) values
  ('a0000000-0000-0000-0000-000000000001', 'alice@test.in', '{"full_name":"Alice"}'),
  ('a0000000-0000-0000-0000-000000000002', 'bob@test.in',   '{"name":"Bob"}'),
  ('a0000000-0000-0000-0000-000000000003', 'cara@test.in',  '{"full_name":"Cara"}'),
  ('a0000000-0000-0000-0000-000000000004', 'dan@test.in',   '{}'),
  ('a0000000-0000-0000-0000-000000000005', 'eve@test.in',   '{"full_name":"Eve"}'),
  ('a0000000-0000-0000-0000-000000000006', 'gus@test.in',   '{"full_name":"Gus"}');

-- profiles ---------------------------------------------------------------
select is((select display_name from public.profiles where id = 'a0000000-0000-0000-0000-000000000001'), 'Alice', 'profile: name from Google full_name');
select is((select display_name from public.profiles where id = 'a0000000-0000-0000-0000-000000000002'), 'Bob', 'profile: or from name');
select is((select display_name from public.profiles where id = 'a0000000-0000-0000-0000-000000000004'), '', 'profile: empty when Google gave none');
select is((select avatar from public.profiles where id = 'a0000000-0000-0000-0000-000000000004'), '🫙', 'profile: default avatar');

-- kinds seed -------------------------------------------------------------
select is((select count(*) from public.jar_kinds), 8::bigint, 'kinds: eight seeded');
select is((select count(*) from public.jar_kinds where allows_photo and allows_link and allows_place and max_body = 10000), 8::bigint, 'kinds: every jar takes a photo, a link, a place and long words');

-- next opening -----------------------------------------------------------
select is(public.jar_next_opening('2026-12-31 19:59+05:30'), '2026-12-31 20:00+05:30'::timestamptz, 'next opening: a minute before');
select is(public.jar_next_opening('2026-12-31 20:00+05:30'), '2027-12-31 20:00+05:30'::timestamptz, 'next opening: exactly December is strictly after -> next December');
select is(public.jar_next_opening('2027-01-01 00:00+05:30'), '2027-12-31 20:00+05:30'::timestamptz, 'next opening: new year -> December, not June');
select is(public.jar_next_opening('2027-12-31 22:00+05:30'), '2028-12-31 20:00+05:30'::timestamptz, 'next opening: late on the last evening -> next year');

-- circles ------------------------------------------------------------------
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table circ as select * from public.create_circle('Friends');
select ok((select code ~ '^[A-HJ-KMNP-Z2-9]{6}$' from circ), 'circle: code is 6 unambiguous characters');
select throws_ok($$ insert into public.circles (name, code) values ('Sneaky', 'AAAAAA') $$, '42501', null, 'circle: no direct insert');
select throws_ok($$ select public.create_circle('x') $$, '23514', null, 'circle: name must be 2..40 characters');
select tt.login('a0000000-0000-0000-0000-000000000002');
select is(public.join_circle(' ' || lower((select code from circ)) || ' '), 'joined', 'join_circle: trims and ignores case');
select is(public.join_circle((select code from circ)), 'already_member', 'join_circle: second call is already_member');
select is(public.join_circle('ZZZZZZ'), 'not_found', 'join_circle: unknown code');
select tt.login('a0000000-0000-0000-0000-000000000003');
select is(public.join_circle((select code from circ)), 'joined', 'cara joins');
select tt.login('a0000000-0000-0000-0000-000000000004');
select is((select count(*) from public.circles), 0::bigint, 'circle: outsider sees no circles');
select is((select count(*) from public.circle_members), 0::bigint, 'circle: outsider sees no members');
select is((select count(*) from public.profiles where id = 'a0000000-0000-0000-0000-000000000001'), 0::bigint, 'profile: outsider cannot read a circle-mate');
select throws_ok(format('select public.set_reminder(%L, 3::smallint, %L)', (select id from circ), '08:00'), 'P0001', 'not_member', 'reminder: non-member refused');
select tt.login('a0000000-0000-0000-0000-000000000002');
select is((select display_name from public.profiles where id = 'a0000000-0000-0000-0000-000000000001'), 'Alice', 'profile: circle-mate reads a fellow member');
select is(tt.changed($$ update public.profiles set display_name = 'Hacked' where id = 'a0000000-0000-0000-0000-000000000001' $$), 0::bigint, 'profile: cannot update someone else');
select lives_ok(format('select public.set_reminder(%L, 3::smallint, %L)', (select id from circ), '08:00'), 'reminder: member can set it');
select is((select reminder_weekday from public.circles where id = (select id from circ)), 3::smallint, 'reminder: stored');

-- jars -----------------------------------------------------------------------
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table jc as select * from public.create_jar((select id from circ), 'beauty', 'circle');
create temp table jp as select * from public.create_jar((select id from circ), 'beauty', 'private');
create temp table jc2 as select * from public.create_jar((select id from circ), 'beauty', 'circle', '  Sunset club ');
select isnt((select id from jc2), (select id from jc), 'create_jar: a second jar of the same kind is a new jar');
select is((select array_agg(name order by name) from public.jars where circle_id = (select id from circ) and kind_key = 'beauty' and visibility = 'circle'), array['Sunset club', null], 'create_jar: two same-kind jars in one group, told apart by name (trimmed)');
select is((select name from public.create_jar((select id from circ), 'beauty', 'circle', '   ')), null, 'create_jar: a blank name is no name');
select is((select name from public.create_jar((select id from circ), 'beauty', 'circle', repeat('x', 40))), repeat('x', 40), 'create_jar: 40 characters fit');
select throws_ok($$ select public.create_jar((select id from circ), 'beauty', 'circle', repeat('x', 41)) $$, 'P0001', 'invalid_name', 'create_jar: 41 characters refused');
select throws_ok($$ select public.create_jar(null, 'beauty', 'private', repeat('x', 41)) $$, 'P0001', 'invalid_name', 'create_jar: 41 characters refused for a personal jar too');
select is((select circle_id from jp), null, 'create_jar: three arguments still work, and a personal jar ignores the group sent with it');
select throws_ok($$ select public.create_jar(null, 'beauty', 'circle') $$, 'P0001', 'not_member', 'create_jar: a group jar needs a group');
select isnt((select id from jp), (select id from jc), 'create_jar: private and circle Beauty coexist');
select throws_ok($$ select public.create_jar((select id from circ), 'beauty', 'duo') $$, 'P0001', 'invalid_visibility', 'create_jar: duo is not allowed here');
select tt.login('a0000000-0000-0000-0000-000000000004');
select throws_ok($$ select public.create_jar((select id from circ), 'lessons', 'circle') $$, 'P0001', 'not_member', 'create_jar: members only');
select is((select count(*) from public.jars), 0::bigint, 'jars: outsider sees none');
-- a personal jar, started with no group at all
create temp table jdan as select * from public.create_jar(p_circle_id => null, p_kind => 'beauty', p_visibility => 'private', p_name => ' Dan''s own ');
select is((select name from public.jars where id = (select id from jdan)), 'Dan''s own', 'personal: needs no group, takes a name, and its maker reads it');
select is((select count(*) from public.jar_members where jar_id = (select id from jdan) and user_id = 'a0000000-0000-0000-0000-000000000004'), 1::bigint, 'personal: the maker is its one member');
select public.leave_jar((select id from jdan));

-- duo: circle friend -----------------------------------------------------------
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table df as select * from public.create_duo('firsts', 'a0000000-0000-0000-0000-000000000002');
reset role;
select is((select count(*) from public.jar_members where jar_id = (select id from df)), 2::bigint, 'create_duo with circle friend: friend is a member at once');
select tt.login('a0000000-0000-0000-0000-000000000001');
select throws_ok($$ select public.create_duo('firsts', 'a0000000-0000-0000-0000-000000000004') $$, 'P0001', 'not_a_circle_mate', 'create_duo: friend sharing no circle is refused');
select throws_ok($$ select public.create_duo('firsts', 'a0000000-0000-0000-0000-000000000001') $$, 'P0001', 'not_a_circle_mate', 'create_duo: not with yourself');
select is((select name from public.create_duo('firsts', 'a0000000-0000-0000-0000-000000000002', ' Us two ')), 'Us two', 'create_duo: with a friend and a name');
select is((select name from public.create_duo(p_kind => 'firsts', p_name => 'Someday')), 'Someday', 'create_duo: a name without a friend');
select throws_ok($$ select public.create_duo('firsts', null, repeat('x', 41)) $$, 'P0001', 'invalid_name', 'create_duo: 41 characters refused');

-- duo: invite code ---------------------------------------------------------------
create temp table jd as select * from public.create_duo('lessons');
select ok((select code ~ '^[A-HJ-KMNP-Z2-9]{6}$' from jd), 'duo: code is 6 unambiguous characters');
select tt.login('a0000000-0000-0000-0000-000000000002');
select is(public.join_jar(' ' || lower((select code from jd)) || ' '), 'joined', 'join_jar: trims and ignores case');
select is(public.join_jar((select code from jd)), 'already_member', 'join_jar: second call is already_member');
select tt.login('a0000000-0000-0000-0000-000000000003');
select is(public.join_jar((select code from jd)), 'full', 'join_jar caps duo at two');
select is(public.join_jar('ZZZZZZ'), 'not_found', 'join_jar: unknown code');
reset role;
select is((select count(*) from public.jar_members where jar_id = (select id from jd)), 2::bigint, 'join_jar: still two members');
select throws_ok($$ insert into public.jar_members (jar_id, user_id) values ((select id from jd), 'a0000000-0000-0000-0000-000000000003') $$, '23514', null, 'jar_members: a third row is refused even for the superuser');

-- drop_note: idempotent, written-time, limits ------------------------------------
select tt.login('a0000000-0000-0000-0000-000000000001');
select is(tt.d('f0000000-0000-0000-0000-000000000001', (select id from jc), 'fresh'), 'dropped', 'drop_note: first call');
create temp table stamp as select created_at, opens_at from public.notes where id = 'f0000000-0000-0000-0000-000000000001';
select is(tt.d('f0000000-0000-0000-0000-000000000001', (select id from jc), 'changed'), 'already_dropped', 'drop_note is idempotent');
select is((select created_at from public.notes where id = 'f0000000-0000-0000-0000-000000000001'), (select created_at from stamp), 'drop_note: created_at unchanged on retry');
select is((select body from public.notes where id = 'f0000000-0000-0000-0000-000000000001'), 'fresh', 'drop_note: body unchanged on retry');
select is((select opens_at from stamp), public.jar_next_opening(now()), 'drop_note: opens_at is the next opening after the upload time');
select tt.login('a0000000-0000-0000-0000-000000000002');
select is(tt.d('f0000000-0000-0000-0000-000000000001', (select id from jc), 'steal'), 'invalid', 'drop_note: someone else''s id is invalid');
select tt.login('a0000000-0000-0000-0000-000000000001');
select is(tt.d('f0000000-0000-0000-0000-000000000011', (select id from jc), 'two days', now() - interval '2 days'), 'dropped', 'written_at: 2 days ago accepted');
select is((select count(*) from public.notes where id = 'f0000000-0000-0000-0000-000000000011'), 0::bigint, 'written_at: and a note written 2 days ago is already sealed to its author');
reset role;
select is((select created_at from public.notes where id = 'f0000000-0000-0000-0000-000000000011'), now() - interval '2 days', 'written_at: 2 days ago is kept');
select tt.login('a0000000-0000-0000-0000-000000000001');
select tt.d('f0000000-0000-0000-0000-000000000012', (select id from jc), 'ten days', now() - interval '10 days');
select ok((select abs(extract(epoch from created_at - now())) < 5 from public.notes where id = 'f0000000-0000-0000-0000-000000000012'), 'written_at: 10 days ago becomes now()');
select tt.d('f0000000-0000-0000-0000-000000000013', (select id from jc), 'future', now() + interval '1 hour');
select ok((select abs(extract(epoch from created_at - now())) < 5 from public.notes where id = 'f0000000-0000-0000-0000-000000000013'), 'written_at: 1 hour ahead becomes now()');
select tt.d('f0000000-0000-0000-0000-000000000014', (select id from jc), 'null');
select ok((select abs(extract(epoch from created_at - now())) < 5 from public.notes where id = 'f0000000-0000-0000-0000-000000000014'), 'written_at: null becomes now()');
reset role;
create or replace function public.jar_start() returns timestamptz language sql as $$ select now() + interval '1 day' $$;
select tt.login('a0000000-0000-0000-0000-000000000001');
select is(tt.d('f0000000-0000-0000-0000-000000000015', (select id from jc), 'too early'), 'not_started', 'not started: before jar_start()');
reset role;
create or replace function public.jar_start() returns timestamptz language sql as $$ select '2000-01-01'::timestamptz $$;
select tt.login('a0000000-0000-0000-0000-000000000001');

-- kind rules
create temp table jsong as select * from public.create_jar((select id from circ), 'songs', 'circle');
create temp table jplace as select * from public.create_jar((select id from circ), 'places', 'circle');
create temp table jless as select * from public.create_jar((select id from circ), 'lessons', 'circle');
create temp table jlet as select * from public.create_jar((select id from circ), 'letters', 'private');
select is(tt.d('f0000000-0000-0000-0000-000000000021', (select id from jless), 'x', p_link => 'https://x.in'), 'dropped', 'kind rules: link in lessons');
select is(tt.d('f0000000-0000-0000-0000-000000000022', (select id from jsong), 'x', p_link => 'ftp://x'), 'invalid', 'kind rules: ftp link in songs');
select is(tt.d('f0000000-0000-0000-0000-000000000023', (select id from jsong), null, p_link => 'https://x.in/s'), 'dropped', 'kind rules: https link in songs');
select is(tt.d('f0000000-0000-0000-0000-000000000024', (select id from jplace), 'x', p_place => 'Cafe'), 'invalid', 'kind rules: place without lat/lng');
select is(tt.d('f0000000-0000-0000-0000-000000000025', (select id from jplace), 'x', p_lat => 17.4, p_lng => 78.4), 'invalid', 'kind rules: place without a name');
select is(tt.d('f0000000-0000-0000-0000-000000000026', (select id from jplace), null, p_place => 'Cafe', p_lat => 17.4, p_lng => 78.4), 'dropped', 'kind rules: full place');
select is(tt.d('f0000000-0000-0000-0000-0000000000a1', (select id from jplace), 'only words'), 'dropped', 'kind rules: a places jar takes words alone');
select is(tt.d('f0000000-0000-0000-0000-0000000000a2', (select id from jless), 'x', p_place => 'Cafe', p_lat => 17.4, p_lng => 78.4, p_link => 'https://x.in'), 'dropped', 'kind rules: words, place and link together in lessons');
select is(tt.d('f0000000-0000-0000-0000-0000000000a3', (select id from jc), 'x', p_place => 'Cafe'), 'invalid', 'kind rules: half a place in beauty');
select is(tt.d('f0000000-0000-0000-0000-0000000000a4', (select id from jc), 'x', p_place => '  ', p_lat => 17.4, p_lng => 78.4), 'invalid', 'kind rules: a blank place name');
select is(tt.d('f0000000-0000-0000-0000-000000000027', (select id from jc), null), 'invalid', 'kind rules: empty note');
select is(tt.d('f0000000-0000-0000-0000-000000000028', (select id from jc), '   '), 'invalid', 'kind rules: blank note');
select is(tt.d('f0000000-0000-0000-0000-000000000029', (select id from jless), repeat('x', 10001)), 'invalid', 'kind rules: 10001 characters in lessons');
select is(tt.d('f0000000-0000-0000-0000-00000000002a', (select id from jless), repeat('x', 10000)), 'dropped', 'kind rules: 10000 characters in lessons');
select is(tt.d('f0000000-0000-0000-0000-00000000002b', (select id from jlet), repeat('x', 10000)), 'dropped', 'kind rules: 10000 characters in letters');
select is(tt.d('f0000000-0000-0000-0000-00000000002c', (select id from jlet), repeat('x', 10001)), 'invalid', 'kind rules: 10001 characters in letters');
select is(tt.d('f0000000-0000-0000-0000-00000000002d', (select id from jless), 'x', p_photo => 'a0000000-0000-0000-0000-000000000001/f0000000-0000-0000-0000-00000000002d/photo.jpg'), 'dropped', 'kind rules: photo in lessons');
select is(tt.d('f0000000-0000-0000-0000-00000000002e', (select id from jc), 'x', p_photo => 'a0000000-0000-0000-0000-000000000002/f0000000-0000-0000-0000-00000000002e/photo.jpg'), 'invalid', 'kind rules: photo path in someone else''s folder');
select is(tt.d('f0000000-0000-0000-0000-00000000002f', (select id from jc), 'x', p_photo => 'a0000000-0000-0000-0000-000000000001/f0000000-0000-0000-0000-00000000002f/photo.jpg', p_voice => 'a0000000-0000-0000-0000-000000000001/f0000000-0000-0000-0000-00000000002f/voice.m4a'), 'dropped', 'kind rules: photo and voice at the standard paths');

-- the seal --------------------------------------------------------------------------
-- A: fresh 'f..01' in jc (circle). Backdated and sealed rows are inserted as the superuser.
reset role;
insert into public.notes (id, jar_id, author_id, created_at, opens_at, body) values
  ('f0000000-0000-0000-0000-000000000002', (select id from jc), 'a0000000-0000-0000-0000-000000000001', now() - interval '25 hours', now() + interval '30 days', 'sealed'),
  ('f0000000-0000-0000-0000-000000000003', (select id from jc), 'a0000000-0000-0000-0000-000000000001', '2026-03-01', '2026-06-30 20:00+05:30', 'opened'),
  ('f0000000-0000-0000-0000-000000000005', (select id from jp), 'a0000000-0000-0000-0000-000000000001', now() - interval '25 hours', now() + interval '30 days', 'p sealed'),
  ('f0000000-0000-0000-0000-000000000006', (select id from jp), 'a0000000-0000-0000-0000-000000000001', '2026-03-01', '2026-06-30 20:00+05:30', 'p opened'),
  ('f0000000-0000-0000-0000-000000000031', (select id from jd), 'a0000000-0000-0000-0000-000000000001', now() - interval '25 hours', now() + interval '30 days', 'd sealed'),
  ('f0000000-0000-0000-0000-000000000032', (select id from jd), 'a0000000-0000-0000-0000-000000000001', '2026-03-01', '2026-06-30 20:00+05:30', 'd opened'),
  ('f0000000-0000-0000-0000-000000000041', (select id from jc), 'a0000000-0000-0000-0000-000000000003', '2026-03-01', '2026-06-30 20:00+05:30', 'cara opened');
select tt.login('a0000000-0000-0000-0000-000000000001');
select tt.d('f0000000-0000-0000-0000-000000000004', (select id from jp), 'p fresh');
select tt.d('f0000000-0000-0000-0000-000000000030', (select id from jd), 'd fresh');

select is((select count(*) from public.notes where id = 'f0000000-0000-0000-0000-000000000001'), 1::bigint, 'author sees within 24h: select');
select is(tt.changed($$ update public.notes set body = 'edited' where id = 'f0000000-0000-0000-0000-000000000001' $$), 1::bigint, 'author sees within 24h: update');
select throws_ok($$ update public.notes set body = repeat('x', 10001) where id = 'f0000000-0000-0000-0000-000000000001' $$, 'P0001', 'invalid_note', 'author sees within 24h: update still obeys the kind limits');
select throws_ok($$ update public.notes set link_url = 'ftp://x.in' where id = 'f0000000-0000-0000-0000-000000000001' $$, 'P0001', 'invalid_note', 'author sees within 24h: update cannot add a link that is not a web link');
select is((select count(*) from public.notes where id = 'f0000000-0000-0000-0000-000000000002'), 0::bigint, 'sealed after 24h: author gets 0 rows');
select is(tt.changed($$ update public.notes set body = 'peek' where id = 'f0000000-0000-0000-0000-000000000002' $$), 0::bigint, 'sealed after 24h: update changes 0 rows');
select is(tt.changed($$ delete from public.notes where id = 'f0000000-0000-0000-0000-000000000002' $$), 0::bigint, 'sealed after 24h: delete changes 0 rows');
select is((select count(*) from public.notes where id = 'f0000000-0000-0000-0000-000000000003'), 1::bigint, 'opened is readable by its author');
select is((select count(*) from public.notes where id in ('f0000000-0000-0000-0000-000000000004','f0000000-0000-0000-0000-000000000006')), 2::bigint, 'private: the author reads their own fresh and opened notes');
select is((select count(*) from public.notes where id = 'f0000000-0000-0000-0000-000000000005'), 0::bigint, 'private: the author cannot read their own sealed note either');
select throws_ok($$ update public.notes set created_at = created_at + interval '1 day' where id = 'f0000000-0000-0000-0000-000000000001' $$, '42501', null, 'cannot touch stamps: created_at');
select throws_ok($$ update public.notes set opens_at = opens_at - interval '1 year' where id = 'f0000000-0000-0000-0000-000000000001' $$, '42501', null, 'cannot touch stamps: opens_at');
select throws_ok($$ update public.notes set author_id = 'a0000000-0000-0000-0000-000000000002' where id = 'f0000000-0000-0000-0000-000000000001' $$, '42501', null, 'cannot touch stamps: author_id');
select throws_ok($$ insert into public.notes (id, jar_id, author_id, created_at, opens_at, body) values (gen_random_uuid(), (select id from jc), 'a0000000-0000-0000-0000-000000000001', now(), now(), 'x') $$, '42501', null, 'notes: no direct insert');

-- private stays private: a circle-mate gets nothing from a private jar
select tt.login('a0000000-0000-0000-0000-000000000002');
select is((select count(*) from public.notes where jar_id = (select id from jp)), 0::bigint, 'private stays private: mate gets 0 rows (fresh, sealed and opened)');
select is((select count(*) from public.jars where id = (select id from jp) or visibility = 'private'), 0::bigint, 'personal: a mate gets no row from jars');
select is((select count(*) from public.jar_members where jar_id = (select id from jp)), 0::bigint, 'personal: nor from jar_members');
select is((select count(*) from public.my_jars() where id = (select id from jp) or visibility = 'private'), 0::bigint, 'personal: nor from my_jars');
select throws_ok($$ select * from public.jar_summary((select id from jp)) $$, 'P0001', 'not_member', 'personal: jar_summary is not_member');
select throws_ok($$ select * from public.jar_streaks((select id from jp)) $$, 'P0001', 'not_member', 'personal: jar_streaks is not_member');
select throws_ok($$ select public.leave_jar((select id from jp)) $$, 'P0001', 'not_member', 'personal: leave_jar is not_member');
select throws_ok($$ select public.rename_jar((select id from jp), 'Peek') $$, 'P0001', 'not_member', 'personal: rename_jar is not_member');
select is(tt.d('f0000000-0000-0000-0000-000000000053', (select id from jp), 'peek'), 'not_member', 'personal: drop_note is not_member');
select ok(not public.is_jar_member((select id from jp), 'a0000000-0000-0000-0000-000000000001'), 'personal: is_jar_member does not tell a mate whose it is');
-- shared sealed until opening
select is((select count(*) from public.notes where id in ('f0000000-0000-0000-0000-000000000001','f0000000-0000-0000-0000-000000000002')), 0::bigint, 'shared sealed until opening: circle-mate gets 0 for fresh and 25h-old');
select is((select count(*) from public.notes where id in ('f0000000-0000-0000-0000-000000000003','f0000000-0000-0000-0000-000000000041')), 2::bigint, 'shared sealed until opening: circle-mate reads opened notes');
select is((select count(*) from public.notes where id in ('f0000000-0000-0000-0000-000000000030','f0000000-0000-0000-0000-000000000031')), 0::bigint, 'shared sealed until opening: duo partner gets 0 for fresh and 25h-old');
select is((select count(*) from public.notes where id = 'f0000000-0000-0000-0000-000000000032'), 1::bigint, 'shared sealed until opening: duo partner reads the opened one');
select is((select count(*) from public.jar_members where jar_id = (select id from jd)), 2::bigint, 'jar_members: a duo member sees both rows');
select is((select display_name from public.profiles where id = 'a0000000-0000-0000-0000-000000000001'), 'Alice', 'profile: readable for mates');

-- outsider
select tt.login('a0000000-0000-0000-0000-000000000004');
select is((select count(*) from public.notes), 0::bigint, 'outsider never reads: 0 rows of any note');
select is(tt.d('f0000000-0000-0000-0000-000000000051', (select id from jc), 'hi'), 'not_member', 'outsider never reads: drop_note is not_member');
select throws_ok($$ select public.jar_summary((select id from jc)) $$, 'P0001', 'not_member', 'summary: non-member gets an exception');
select throws_ok($$ select * from public.jar_streaks((select id from jc)) $$, 'P0001', 'not_member', 'streaks: non-member gets an exception');
select throws_ok($$ select * from public.jar_streaks((select id from jd)) $$, 'P0001', 'not_member', 'streaks: non-member of a duo gets an exception');

-- streaks and summaries
select tt.login('a0000000-0000-0000-0000-000000000002');
select tt.d('f0000000-0000-0000-0000-000000000033', (select id from jd), 'bob d');
select is((select count(*) from public.jar_streaks((select id from jd)) where dropped_this_week), 2::bigint, 'streaks show counts only: both people in a duo');
select is((select count(*) from public.jar_streaks((select id from jc))), 3::bigint, 'streaks show counts only: one row per circle member');
select results_eq($$ select display_name, notes from public.jar_streaks((select id from jc)) order by 1 $$, $$ values ('Alice', 7), ('Bob', 0), ('Cara', 0) $$, 'streaks: notes counts each person''s notes still sealed in the jar');
select results_eq($$ select display_name, notes from public.jar_streaks((select id from jd)) order by 1 $$, $$ values ('Alice', 2), ('Bob', 1) $$, 'streaks: and in a duo');
select is((select dropped_this_week from public.jar_streaks((select id from jc)) where display_name = 'Alice'), true, 'streaks: Alice dropped this week');
select is((select dropped_this_week from public.jar_streaks((select id from jc)) where display_name = 'Bob'), false, 'streaks: Bob did not');

select tt.login('a0000000-0000-0000-0000-000000000001');
select is((select my_notes from public.jar_summary((select id from jp))), 2::int, 'summary: my_notes');
select results_eq($$ select display_name, notes from public.jar_streaks((select id from jp)) $$, $$ values ('Alice', 2) $$, 'streaks: a personal jar lists only its maker');
select ok((select my_weeks between 2 and 3 from public.jar_summary((select id from jp))), 'summary: my_weeks counts distinct weeks');
select ok((select dropped_this_week from public.jar_summary((select id from jc))), 'summary: dropped_this_week');
select is((select next_opening from public.jar_summary((select id from jc))), public.jar_next_opening(now()), 'summary: next_opening');

-- media ----------------------------------------------------------------------------------
reset role;
insert into storage.objects (bucket_id, name) values
  ('photos', 'a0000000-0000-0000-0000-000000000001/f0000000-0000-0000-0000-000000000001/photo.jpg'),
  ('photos', 'a0000000-0000-0000-0000-000000000001/f0000000-0000-0000-0000-000000000002/photo.jpg'),
  ('photos', 'a0000000-0000-0000-0000-000000000001/f0000000-0000-0000-0000-000000000003/photo.jpg'),
  ('photos', 'a0000000-0000-0000-0000-000000000001/f0000000-0000-0000-0000-000000000006/photo.jpg'),
  ('voice',  'a0000000-0000-0000-0000-000000000001/f0000000-0000-0000-0000-000000000003/voice.m4a');
select tt.login('a0000000-0000-0000-0000-000000000001');
select is((select count(*) from storage.objects where name like '%/f0000000-0000-0000-0000-000000000001/%'), 1::bigint, 'sealed media unreadable: author reads it within 24h');
select is((select count(*) from storage.objects where name like '%/f0000000-0000-0000-0000-000000000002/%'), 0::bigint, 'sealed media unreadable: author gets 0 after 24h');
select is((select count(*) from storage.objects where name like '%/f0000000-0000-0000-0000-000000000003/%'), 2::bigint, 'sealed media unreadable: author reads opened photo and voice');
select is((select count(*) from storage.objects where name like '%/f0000000-0000-0000-0000-000000000006/%'), 1::bigint, 'private media: author reads their own opened media');
select tt.login('a0000000-0000-0000-0000-000000000002');
select is((select count(*) from storage.objects where name like '%/f0000000-0000-0000-0000-000000000001/%' or name like '%/f0000000-0000-0000-0000-000000000002/%'), 0::bigint, 'shared media follows the note: mate gets 0 before opening');
select is((select count(*) from storage.objects where name like '%/f0000000-0000-0000-0000-000000000003/%'), 2::bigint, 'shared media follows the note: mate gets both files after opening');
select is((select count(*) from storage.objects where name like '%/f0000000-0000-0000-0000-000000000006/%'), 0::bigint, 'private media: a circle-mate never reads it');
select tt.login('a0000000-0000-0000-0000-000000000004');
select is((select count(*) from storage.objects), 0::bigint, 'outsider never reads: no media either');
select tt.login('a0000000-0000-0000-0000-000000000001');
select lives_ok($$ insert into storage.objects (bucket_id, name) values ('photos', 'a0000000-0000-0000-0000-000000000001/f0000000-0000-0000-0000-0000000000a1/photo.jpg') $$, 'upload: own folder, no note yet');
select is((select count(*) from storage.objects where name like '%/f0000000-0000-0000-0000-0000000000a1/%'), 1::bigint, 'upload: the author reads their draft upload');
select lives_ok($$ insert into storage.objects (bucket_id, name) values ('voice', 'a0000000-0000-0000-0000-000000000001/f0000000-0000-0000-0000-000000000001/voice.m4a') $$, 'upload: own note within 24h');
select throws_ok($$ insert into storage.objects (bucket_id, name) values ('photos', 'a0000000-0000-0000-0000-000000000001/f0000000-0000-0000-0000-000000000002/other.jpg') $$, '42501', null, 'upload: sealed note refuses new files');
select throws_ok($$ insert into storage.objects (bucket_id, name) values ('photos', 'a0000000-0000-0000-0000-000000000002/f0000000-0000-0000-0000-0000000000a2/photo.jpg') $$, '42501', null, 'upload: not into someone else''s folder');
select throws_ok($$ insert into storage.objects (bucket_id, name) values ('other', 'a0000000-0000-0000-0000-000000000001/f0000000-0000-0000-0000-0000000000a3/photo.jpg') $$, '42501', null, 'upload: only the photos and voice buckets');
select tt.login('a0000000-0000-0000-0000-000000000002');
select throws_ok($$ insert into storage.objects (bucket_id, name) values ('photos', 'a0000000-0000-0000-0000-000000000002/f0000000-0000-0000-0000-000000000001/photo.jpg') $$, '42501', null, 'upload: not into someone else''s note');
select is(tt.changed($$ delete from storage.objects where name like '%/f0000000-0000-0000-0000-000000000003/%' $$), 0::bigint, 'delete: a mate cannot delete the author''s media');
select tt.login('a0000000-0000-0000-0000-000000000001');
select is(tt.changed($$ delete from storage.objects where name like '%/f0000000-0000-0000-0000-000000000003/%' $$), 0::bigint, 'delete: opened (past 24h) media cannot be deleted by the author');

-- anon -----------------------------------------------------------------------------------
reset role;
set local role anon;
select throws_ok($$ select * from public.notes $$, '42501', null, 'anon: no table access');
select throws_ok($$ select public.join_circle('AAAAAA') $$, '42501', null, 'anon: no function access');
reset role;

-- leaving a circle --------------------------------------------------------------------------
select tt.login('a0000000-0000-0000-0000-000000000003');
select is((select count(*) from public.notes where id in ('f0000000-0000-0000-0000-000000000003','f0000000-0000-0000-0000-000000000041')), 2::bigint, 'before leaving: cara reads both opened notes');
select public.leave_circle((select id from circ));
select is((select count(*) from public.notes where id = 'f0000000-0000-0000-0000-000000000003'), 0::bigint, 'left circle loses shared jar: others'' opened notes are gone');
select is((select count(*) from public.notes where id = 'f0000000-0000-0000-0000-000000000041'), 1::bigint, 'left circle loses shared jar: her own opened note stays readable');
select is(tt.d('f0000000-0000-0000-0000-000000000052', (select id from jc), 'late'), 'not_member', 'left circle: drop_note is not_member');
select throws_ok($$ select * from public.jar_streaks((select id from jc)) $$, 'P0001', 'not_member', 'left circle: streaks refused');
select is((select count(*) from storage.objects where name like '%/f0000000-0000-0000-0000-000000000003/%'), 0::bigint, 'left circle: and their media too');

-- joining a circle by code, and the duo-only mate -----------------------------------------------
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table circ2 as select * from public.create_circle('Second');
reset role;
update public.circles set code = 'AB2C3D' where id = (select id from circ2);
select tt.login('a0000000-0000-0000-0000-000000000005');
select is(public.join_circle(' ab2c3d '), 'joined', 'join_circle normalises: lower case with spaces');
select is(public.join_circle(' ab2c3d '), 'already_member', 'join_circle normalises: idempotent');
select is(public.join_circle('ZZZZZZ'), 'not_found', 'join_circle normalises: unknown');
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table circ3 as select * from public.create_circle('Third');
create temp table jd3 as select * from public.create_duo('beauty');
reset role;
update public.circles set code = 'CD4E5F' where id = (select id from circ3);
update public.jars set code = 'GH6J7K' where id = (select id from jd3);
select tt.login('a0000000-0000-0000-0000-000000000005');
select is(public.join_circle(E'cd 4e\t5f'), 'joined', 'code with inner space joins');
select is(public.join_jar('GH6 J7K'), 'joined', 'duo code with inner space joins');
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table jd2 as select * from public.create_duo('songs');
select tt.login('a0000000-0000-0000-0000-000000000006');
select is(public.join_jar((select code from jd2)), 'joined', 'duo-only mate joins by code');
select is((select display_name from public.profiles where id = 'a0000000-0000-0000-0000-000000000001'), 'Alice', 'profile: duo-mates read each other even with no circle');
select is((select count(*) from public.profiles where id = 'a0000000-0000-0000-0000-000000000002'), 0::bigint, 'profile: and nobody else');

-- account deletion ---------------------------------------------------------------------------------
select tt.login('a0000000-0000-0000-0000-000000000005');
create temp table je as select * from public.create_jar((select id from circ2), 'beauty', 'private');
select is(tt.d('f0000000-0000-0000-0000-000000000061', (select id from je), 'eve'), 'dropped', 'eve drops a note');
reset role;
update public.notes set created_at = now() - interval '25 hours' where id = 'f0000000-0000-0000-0000-000000000061';
insert into storage.objects (bucket_id, name) values ('photos', 'a0000000-0000-0000-0000-000000000005/f0000000-0000-0000-0000-000000000061/photo.jpg');
select tt.login('a0000000-0000-0000-0000-000000000005');
select public.delete_account();
reset role;
select is((select count(*) from public.notes where author_id = 'a0000000-0000-0000-0000-000000000005'), 0::bigint, 'delete_account cascades: notes');
select is((select count(*) from public.circle_members where user_id = 'a0000000-0000-0000-0000-000000000005'), 0::bigint, 'delete_account cascades: memberships');
select is((select count(*) from public.profiles where id = 'a0000000-0000-0000-0000-000000000005'), 0::bigint, 'delete_account cascades: profile');
select is((select count(*) from public.jars where id = (select id from je)), 0::bigint, 'delete_account: their personal jar goes too, its name included');
select is((select count(*) from public.circles where id = (select id from circ2)), 1::bigint, 'delete_account: the circle survives its creator');
select is((select count(*) from storage.objects where name like 'a0000000-0000-0000-0000-000000000005/%'), 1::bigint, 'delete_account: the orphaned file is still there');
select tt.login('a0000000-0000-0000-0000-000000000001');
select is((select count(*) from storage.objects where name like 'a0000000-0000-0000-0000-000000000005/%'), 0::bigint, 'deleted account''s sealed media stays unreadable: a former jar-mate gets 0 rows');
reset role;

-- late notes: written before an opening, dropped after it, wait for the next one ----------------
-- jar_next_opening is stubbed (p_at + 1 day) so the case does not depend on today's date.
reset role;
create or replace function public.jar_next_opening(p_at timestamptz) returns timestamptz language sql as $$ select p_at + interval '1 day' $$;
select tt.login('a0000000-0000-0000-0000-000000000001');
select is(tt.d('f0000000-0000-0000-0000-000000000071', (select id from jc), 'late', now() - interval '6 days'), 'dropped', 'late note: dropped');
reset role;
select ok((select opens_at = now() + interval '1 day' and created_at = now() - interval '6 days' from public.notes where id = 'f0000000-0000-0000-0000-000000000071'), 'late note after an opening waits for the next one: opens_at from upload time, created_at as written');
select tt.login('a0000000-0000-0000-0000-000000000002');
select is((select count(*) from public.notes where id = 'f0000000-0000-0000-0000-000000000071'), 0::bigint, 'late note after an opening waits for the next one: a circle jar-mate gets 0 rows');
reset role;
create or replace function public.jar_next_opening(p_at timestamptz) returns timestamptz
language sql stable security definer set search_path = public as $$
  select min(t) from (
    select make_timestamp(y, m, d, 20, 0, 0) at time zone 'Asia/Kolkata' as t
    from generate_series(extract(year from p_at at time zone 'Asia/Kolkata')::int - 1,
                         extract(year from p_at at time zone 'Asia/Kolkata')::int + 1) as y,
         (values (6, 30), (12, 31)) as v(m, d)
  ) c where t > p_at
$$;

-- throttling ------------------------------------------------------------------------------------
select tt.login('a0000000-0000-0000-0000-000000000004');
select is((select count(*) from generate_series(1, 20) g where public.join_circle('ZZZZZZ') = 'not_found'), 20::bigint, 'join attempts are throttled: 20 wrong codes are all not_found');
select is(public.join_circle((select code from circ)), 'too_many_tries', 'join attempts are throttled: then even a correct circle code is refused');
select is(public.join_jar((select code from jd2)), 'too_many_tries', 'join attempts are throttled: and a correct duo code');
select tt.login('a0000000-0000-0000-0000-000000000006');
select is(public.join_circle((select code from circ)), 'joined', 'join attempts are throttled: a different user is unaffected');
select throws_ok($$ select * from public.join_attempts $$, '42501', null, 'join attempts: no client can read the table');
select tt.login('a0000000-0000-0000-0000-000000000002');

-- manage: leave, rename, codes, my_jars -----------------------------------------------------------
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table cm as select * from public.create_circle('Manage');
create temp table mj as select * from public.create_jar((select id from cm), 'lessons', 'circle');
create temp table mpa as select * from public.create_jar((select id from cm), 'songs', 'private');
select tt.login('a0000000-0000-0000-0000-000000000002');
select public.join_circle((select code from cm));
select tt.login('a0000000-0000-0000-0000-000000000003');
select public.join_circle((select code from cm));
select tt.login('a0000000-0000-0000-0000-000000000001');
select is(tt.d('c1000000-0000-0000-0000-000000000001', (select id from mj), 'hello'), 'dropped', 'manage: alice drops in the circle jar');

-- my_jars
select is((select count(*) from public.my_jars() where id = (select id from mj)), 1::bigint, 'my_jars: lists a circle jar');
select is((select member_count from public.my_jars() where id = (select id from mj)), 3, 'my_jars: member_count');
select is((select dropped_count from public.my_jars() where id = (select id from mj)), 1, 'my_jars: dropped_count counts this week');
select ok((select my_dropped from public.my_jars() where id = (select id from mj)), 'my_jars: my_dropped for the author');
select is((select circle_name from public.my_jars() where id = (select id from mj)), 'Manage', 'my_jars: circle_name');
select is((select next_opening from public.my_jars() where id = (select id from mj)), public.jar_next_opening(greatest(now(), public.jar_start())), 'my_jars: next_opening');
select tt.login('a0000000-0000-0000-0000-000000000002');
select ok(not (select my_dropped from public.my_jars() where id = (select id from mj)), 'my_jars: my_dropped false for a non-author');
create temp table mpb as select * from public.create_jar((select id from cm), 'songs', 'circle');
create temp table mpb2 as select * from public.create_jar((select id from cm), 'beauty', 'private');
select is((select count(*) from public.my_jars() where id = (select id from mpa)), 0::bigint, 'my_jars: another member''s private jar is hidden');
select is((select count(*) from public.my_jars() where id = (select id from mpb2)), 1::bigint, 'my_jars: my own private jar is listed');
select tt.login('a0000000-0000-0000-0000-000000000003');
select is(tt.d('c1000000-0000-0000-0000-000000000002', (select id from mpa), 'mine here'), 'not_member', 'personal: cara cannot drop in alice''s');
create temp table mpc as select * from public.create_jar((select id from cm), 'songs', 'private', 'Cara songs');
select isnt((select id from mpc), (select id from mpa), 'personal: cara''s songs is a jar of her own');
select is(tt.d('c1000000-0000-0000-0000-000000000002', (select id from mpc), 'mine here'), 'dropped', 'personal: cara drops in hers');
select results_eq($$ select name, circle_id, circle_name, member_count, dropped_count, leave_deletes from public.my_jars() where visibility = 'private' $$,
  $$ values ('Cara songs', null::uuid, null::text, 1, 1, true) $$, 'my_jars: a personal jar has its name, no group, one member, and leaving deletes it');

-- starting a jar is safe to retry: the app makes the id and sends the same one again
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table rc as select * from public.create_circle('Retry');
select tt.login('a0000000-0000-0000-0000-000000000002');
select public.join_circle((select code from rc));
select tt.login('a0000000-0000-0000-0000-000000000003');
select public.join_circle((select code from rc));
create temp table r1 as select * from public.create_jar((select id from rc), 'beauty', 'circle', 'First', 'd2000000-0000-0000-0000-000000000001');
select is((select id from r1), 'd2000000-0000-0000-0000-000000000001'::uuid, 'retry: the new jar gets the id the app sent');
select results_eq($$ select * from public.create_jar((select id from rc), 'beauty', 'circle', 'First', 'd2000000-0000-0000-0000-000000000001') $$, $$ select * from r1 $$, 'retry: a group jar asked for again is the same row');
select results_eq($$ select * from public.create_jar((select id from rc), 'beauty', 'circle', 'Other', 'd2000000-0000-0000-0000-000000000001') $$, $$ select * from r1 $$, 'retry: and a different name does not change it');
create temp table r2 as select * from public.create_jar(null, 'songs', 'private', 'Mine', 'd2000000-0000-0000-0000-000000000002');
select results_eq($$ select * from public.create_jar(null, 'songs', 'private', 'Mine', 'd2000000-0000-0000-0000-000000000002') $$, $$ select * from r2 $$, 'retry: a personal jar');
create temp table r3 as select * from public.create_duo('songs', null, 'Ours', 'd2000000-0000-0000-0000-000000000003');
select is((select id from r3), 'd2000000-0000-0000-0000-000000000003'::uuid, 'retry: a duo gets the id too');
select results_eq($$ select * from public.create_duo('songs', null, 'Ours', 'd2000000-0000-0000-0000-000000000003') $$, $$ select * from r3 $$, 'retry: a duo with no friend keeps its code and one seat');
create temp table r4 as select * from public.create_duo('songs', 'a0000000-0000-0000-0000-000000000002', 'Us', 'd2000000-0000-0000-0000-000000000004');
select results_eq($$ select * from public.create_duo('songs', 'a0000000-0000-0000-0000-000000000002', 'Us', 'd2000000-0000-0000-0000-000000000004') $$, $$ select * from r4 $$, 'retry: a duo with a friend keeps its code and two seats');
select is((select count(*) from public.my_jars() where id in ('d2000000-0000-0000-0000-000000000001', 'd2000000-0000-0000-0000-000000000002', 'd2000000-0000-0000-0000-000000000003', 'd2000000-0000-0000-0000-000000000004')), 4::bigint, 'retry: one jar each');
select tt.login('a0000000-0000-0000-0000-000000000002');
select is((select count(*) from public.my_jars() where name = 'Us'), 1::bigint, 'retry: the picked friend gets one duo');
select is(public.join_jar((select code from r3)), 'joined', 'retry: bob joins the open duo');
select tt.login('a0000000-0000-0000-0000-000000000003');
select is((select seats_taken from public.create_duo('songs', null, 'Ours', 'd2000000-0000-0000-0000-000000000003')), 2, 'retry: a late repeat after the friend joined gives the jar as it is now');
reset role;
select results_eq($$ select right(jar_id::text, 1), count(*) from public.jar_members where jar_id in ('d2000000-0000-0000-0000-000000000001', 'd2000000-0000-0000-0000-000000000002', 'd2000000-0000-0000-0000-000000000003', 'd2000000-0000-0000-0000-000000000004') group by 1 order by 1 $$,
  $$ values ('2', 1::bigint), ('3', 2::bigint), ('4', 2::bigint) $$, 'retry: no second member rows');
-- someone else's id: refused in the same words whether it is a group jar, a personal jar or a duo, and whether or not they are in it
select tt.login('a0000000-0000-0000-0000-000000000002');
select throws_ok($$ select public.create_jar((select id from rc), 'beauty', 'circle', null, 'd2000000-0000-0000-0000-000000000001') $$, 'P0001', 'invalid_id', 'retry: a group mate''s jar is refused');
select throws_ok($$ select public.create_jar(null, 'songs', 'private', null, 'd2000000-0000-0000-0000-000000000002') $$, 'P0001', 'invalid_id', 'retry: a personal jar of someone else is refused');
select throws_ok($$ select public.create_duo('songs', null, null, 'd2000000-0000-0000-0000-000000000002') $$, 'P0001', 'invalid_id', 'retry: and through create_duo');
select throws_ok($$ select public.create_duo('songs', null, null, 'd2000000-0000-0000-0000-000000000004') $$, 'P0001', 'invalid_id', 'retry: a duo they are in but did not make is refused');
-- left it
select tt.login('a0000000-0000-0000-0000-000000000003');
select public.leave_jar('d2000000-0000-0000-0000-000000000001');
select throws_ok($$ select public.create_jar((select id from rc), 'beauty', 'circle', 'First', 'd2000000-0000-0000-0000-000000000001') $$, 'P0001', 'invalid_id', 'retry: a jar the caller left is not handed back');
select public.leave_jar('d2000000-0000-0000-0000-000000000004');
select throws_ok($$ select public.create_duo('songs', 'a0000000-0000-0000-0000-000000000002', 'Us', 'd2000000-0000-0000-0000-000000000004') $$, 'P0001', 'invalid_id', 'retry: nor a duo they left');
-- removed from the group
create temp table r5 as select * from public.create_jar((select id from rc), 'beauty', 'circle', 'Last', 'd2000000-0000-0000-0000-000000000005');
select tt.login('a0000000-0000-0000-0000-000000000001');
select public.remove_circle_member((select id from rc), 'a0000000-0000-0000-0000-000000000003');
select tt.login('a0000000-0000-0000-0000-000000000003');
select throws_ok($$ select public.create_jar((select id from rc), 'beauty', 'circle', 'Last', 'd2000000-0000-0000-0000-000000000005') $$, 'P0001', 'not_member', 'retry: someone removed from the group is not_member');
select throws_ok($$ select public.create_jar(null, 'beauty', 'private', 'Last', 'd2000000-0000-0000-0000-000000000005') $$, 'P0001', 'invalid_id', 'retry: and cannot reach it by asking for a personal jar');
select throws_ok($$ select public.create_jar(null, 'beauty', 'private', repeat('x', 41), 'd2000000-0000-0000-0000-000000000002') $$, 'P0001', 'invalid_name', 'retry: the name is still checked');

-- counts mean the notes still sealed in the jar
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table kc as select * from public.create_circle('Counts');
create temp table kg as select * from public.create_jar((select id from kc), 'lessons', 'circle', 'Counted');
create temp table kp as select * from public.create_jar(null, 'lessons', 'private', 'Counted mine');
create temp table kd as select * from public.create_duo('lessons', null, 'Counted two');
select tt.login('a0000000-0000-0000-0000-000000000002');
select public.join_circle((select code from kc));
select public.join_jar((select code from kd));
select tt.login('a0000000-0000-0000-0000-000000000003');
select public.join_circle((select code from kc));
select set_config('role', 'postgres', true);
insert into public.notes (id, jar_id, author_id, created_at, opens_at, body) values
  ('c3000000-0000-0000-0000-000000000001', (select id from kg), 'a0000000-0000-0000-0000-000000000001', now() - interval '60 days', now() - interval '1 day', 'x'),
  ('c3000000-0000-0000-0000-000000000002', (select id from kg), 'a0000000-0000-0000-0000-000000000001', now() - interval '40 days', now() - interval '1 day', 'x'),
  ('c3000000-0000-0000-0000-000000000003', (select id from kg), 'a0000000-0000-0000-0000-000000000001', now() - interval '2 days', now() + interval '6 days', 'x'),
  ('c3000000-0000-0000-0000-000000000004', (select id from kg), 'a0000000-0000-0000-0000-000000000002', now() - interval '40 days', now() - interval '1 day', 'x'),
  ('c3000000-0000-0000-0000-000000000005', (select id from kg), 'a0000000-0000-0000-0000-000000000002', now() - interval '2 days', now() + interval '6 days', 'x'),
  ('c3000000-0000-0000-0000-000000000006', (select id from kg), 'a0000000-0000-0000-0000-000000000002', now() - interval '2 days', now() + interval '6 days', 'x'),
  ('c3000000-0000-0000-0000-000000000011', (select id from kd), 'a0000000-0000-0000-0000-000000000001', now() - interval '40 days', now() - interval '1 day', 'x'),
  ('c3000000-0000-0000-0000-000000000012', (select id from kd), 'a0000000-0000-0000-0000-000000000002', now() - interval '40 days', now() - interval '1 day', 'x'),
  ('c3000000-0000-0000-0000-000000000013', (select id from kd), 'a0000000-0000-0000-0000-000000000002', now() - interval '2 days', now() + interval '6 days', 'x'),
  ('c3000000-0000-0000-0000-000000000021', (select id from kp), 'a0000000-0000-0000-0000-000000000001', now() - interval '40 days', now() - interval '1 day', 'x'),
  ('c3000000-0000-0000-0000-000000000022', (select id from kp), 'a0000000-0000-0000-0000-000000000001', now() - interval '2 days', now() + interval '6 days', 'x');
select tt.login('a0000000-0000-0000-0000-000000000001');
select results_eq($$ select my_notes, total_notes, my_weeks, dropped_this_week from public.jar_summary((select id from kg)) $$, $$ values (1, 3, 3, true) $$, 'counts: a group jar counts only sealed notes; my_weeks still counts every week');
select results_eq($$ select display_name, notes from public.jar_streaks((select id from kg)) order by 1 $$, $$ values ('Alice', 1), ('Bob', 2), ('Cara', 0) $$, 'counts: and so does each person''s row');
select results_eq($$ select my_notes, total_notes from public.jar_summary((select id from kd)) $$, $$ values (0, 1) $$, 'counts: a duo');
select results_eq($$ select display_name, notes from public.jar_streaks((select id from kd)) order by 1 $$, $$ values ('Alice', 0), ('Bob', 1) $$, 'counts: each person in a duo');
select results_eq($$ select my_notes, total_notes from public.jar_summary((select id from kp)) $$, $$ values (1, 1) $$, 'counts: a personal jar');
select results_eq($$ select name, sealed_count from public.my_jars() where name like 'Counted%' order by name $$, $$ values ('Counted', 3), ('Counted mine', 1), ('Counted two', 1) $$, 'sealed_count: everyone''s in a group jar and a duo, mine in a personal one');
select is_empty($$ select m.id from public.my_jars() m, lateral public.jar_summary(m.id) s where m.sealed_count is distinct from s.total_notes $$, 'sealed_count: the same number as jar_summary in every jar, for the maker');
select tt.login('a0000000-0000-0000-0000-000000000002');
select is_empty($$ select m.id from public.my_jars() m, lateral public.jar_summary(m.id) s where m.sealed_count is distinct from s.total_notes $$, 'sealed_count: the same number as jar_summary in every jar, for another member');
-- someone leaves: their sealed notes are still inside for the others
select tt.login('a0000000-0000-0000-0000-000000000002');
select public.leave_jar((select id from kg));
select tt.login('a0000000-0000-0000-0000-000000000001');
select results_eq($$ select my_notes, total_notes from public.jar_summary((select id from kg)) $$, $$ values (1, 3) $$, 'counts: a leaver''s sealed notes are still inside');
select results_eq($$ select display_name, notes from public.jar_streaks((select id from kg)) order by 1 $$, $$ values ('Alice', 1), ('Cara', 0) $$, 'counts: but the leaver has no row');
select is((select sealed_count from public.my_jars() where id = (select id from kg)), 3, 'sealed_count: includes a leaver''s sealed notes');
-- the opening
select set_config('role', 'postgres', true);
update public.notes set opens_at = now() where jar_id in (select id from kg union select id from kd union select id from kp) and opens_at > now();
select tt.login('a0000000-0000-0000-0000-000000000001');
select results_eq($$ select my_notes, total_notes, my_weeks, dropped_this_week from public.jar_summary((select id from kg)) $$, $$ values (0, 0, 3, true) $$, 'counts: at the opening nothing is sealed inside, the leaver''s notes included');
select is((select sum(notes) from public.jar_streaks((select id from kg))), 0::bigint, 'counts: at the opening every person''s row is 0');
select is((select total_notes from public.jar_summary((select id from kd))), 0, 'counts: at the opening a duo is 0');
select is((select total_notes from public.jar_summary((select id from kp))), 0, 'counts: at the opening a personal jar is 0');
select is((select opened_count from public.my_jars() where id = (select id from kg)), 3, 'counts: Home''s opened count is unchanged by this');
select results_eq($$ select name, sealed_count from public.my_jars() where name like 'Counted%' order by name $$, $$ values ('Counted', 0), ('Counted mine', 0), ('Counted two', 0) $$, 'sealed_count: 0 everywhere at the opening');
select is_empty($$ select m.id from public.my_jars() m, lateral public.jar_summary(m.id) s where m.sealed_count is distinct from s.total_notes $$, 'sealed_count: the same number as jar_summary in every jar, at the opening');
select is(tt.d('c3000000-0000-0000-0000-000000000031', (select id from kg), 'for next time'), 'dropped', 'counts: a note added after the opening');
select results_eq($$ select my_notes, total_notes from public.jar_summary((select id from kg)) $$, $$ values (1, 1) $$, 'counts: is inside');
select results_eq($$ select display_name, notes from public.jar_streaks((select id from kg)) order by 1 $$, $$ values ('Alice', 1), ('Cara', 0) $$, 'counts: and on its writer''s row');
select results_eq($$ select name, sealed_count from public.my_jars() where name like 'Counted%' order by name $$, $$ values ('Counted', 1), ('Counted mine', 0), ('Counted two', 0) $$, 'sealed_count: a note added after the opening counts');
select is_empty($$ select m.id from public.my_jars() m, lateral public.jar_summary(m.id) s where m.sealed_count is distinct from s.total_notes $$, 'sealed_count: the same number as jar_summary in every jar, after the opening');

-- editing stops at 24 hours or at the opening, whichever comes first. 41 and 43 have opened, 42 has not; all are an hour old.
select set_config('role', 'postgres', true);
insert into public.notes (id, jar_id, author_id, created_at, opens_at, body) values
  ('c3000000-0000-0000-0000-000000000041', (select id from kg), 'a0000000-0000-0000-0000-000000000001', now() - interval '1 hour', now(), 'read by all'),
  ('c3000000-0000-0000-0000-000000000042', (select id from kg), 'a0000000-0000-0000-0000-000000000001', now() - interval '1 hour', now() + interval '1 day', 'still mine'),
  ('c3000000-0000-0000-0000-000000000043', (select id from kg), 'a0000000-0000-0000-0000-000000000002', now() - interval '1 hour', now(), 'by a leaver');
insert into storage.objects (bucket_id, name) values
  ('voice', 'a0000000-0000-0000-0000-000000000001/c3000000-0000-0000-0000-000000000041/voice.m4a'), ('voice', 'a0000000-0000-0000-0000-000000000001/c3000000-0000-0000-0000-000000000042/voice.m4a');
select tt.login('a0000000-0000-0000-0000-000000000001');
select is((select count(*) from public.notes where id = 'c3000000-0000-0000-0000-000000000041'), 1::bigint, 'edit: the author reads the note that has opened');
select is(tt.changed($$ update public.notes set body = 'rewritten' where id = 'c3000000-0000-0000-0000-000000000041' $$), 0::bigint, 'edit: but cannot change it, an hour old or not');
select is(tt.changed($$ update public.notes set body = 'better' where id = 'c3000000-0000-0000-0000-000000000042' $$), 1::bigint, 'edit: an hour old and not opened can be changed');
select is(tt.changed($$ update storage.objects set metadata = '{}' where name like '%/c3000000-0000-0000-0000-000000000041/%' $$), 0::bigint, 'edit: the opened note''s recording cannot be overwritten');
select throws_ok($$ insert into storage.objects (bucket_id, name) values ('photos', 'a0000000-0000-0000-0000-000000000001/c3000000-0000-0000-0000-000000000041/photo.jpg') $$, '42501', null, 'edit: nor a file added to it');
select throws_ok($$ update storage.objects set name = 'a0000000-0000-0000-0000-000000000001/c3000000-0000-0000-0000-000000000041/photo.jpg' where name like '%/c3000000-0000-0000-0000-000000000042/%' $$, '42501', null, 'edit: nor another file moved onto it');
select is(tt.changed($$ update storage.objects set metadata = '{}' where name like '%/c3000000-0000-0000-0000-000000000042/%' $$), 1::bigint, 'edit: the unopened note''s recording can be overwritten');
select lives_ok($$ insert into storage.objects (bucket_id, name) values ('photos', 'a0000000-0000-0000-0000-000000000001/c3000000-0000-0000-0000-000000000042/photo.jpg') $$, 'edit: and a file added');
select tt.login('a0000000-0000-0000-0000-000000000002');
select throws_ok($$ insert into storage.objects (bucket_id, name) values ('voice', 'a0000000-0000-0000-0000-000000000002/c3000000-0000-0000-0000-000000000043/voice.m4a') $$, '42501', null, 'edit: someone who left the jar cannot change their opened note''s files either');
-- deleting is as before: a delete waiting in the undo window at the opening still goes through
select tt.login('a0000000-0000-0000-0000-000000000001');
select is(tt.changed($$ delete from storage.objects where name like '%/c3000000-0000-0000-0000-000000000041/%' $$), 1::bigint, 'delete: an opened note''s file, within 24 hours');
select is(tt.changed($$ delete from public.notes where id = 'c3000000-0000-0000-0000-000000000041' $$), 1::bigint, 'delete: and the note');

-- rolling 7-day waiting rule
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table mb as select * from public.create_jar((select id from cm), 'beauty', 'circle');
select set_config('role', 'postgres', true);
insert into public.notes (id, jar_id, author_id, created_at, opens_at, body) values
  ('c1000000-0000-0000-0000-000000000010', (select id from mb), 'a0000000-0000-0000-0000-000000000002', now() - interval '6 days', now() + interval '1 day', 'six'),
  ('c1000000-0000-0000-0000-000000000011', (select id from mb), 'a0000000-0000-0000-0000-000000000003', now() - interval '8 days', now() + interval '1 day', 'eight'),
  ('c1000000-0000-0000-0000-000000000012', (select id from mpb2), 'a0000000-0000-0000-0000-000000000002', now() - interval '1 day', now() + interval '1 day', 'private');
select tt.login('a0000000-0000-0000-0000-000000000002');
select ok((select my_dropped from public.my_jars() where id = (select id from mb)), 'waiting: a note 6 days ago counts as dropped');
select is((select my_last_note from public.my_jars() where id = (select id from mb)), now() - interval '6 days', 'my_jars: my_last_note is my newest note');
select ok((select dropped_this_week from public.jar_summary((select id from mb))), 'waiting: jar_summary agrees');
select is(tt.d('c1000000-0000-0000-0000-000000000013', (select id from mb), 'second'), 'dropped', 'waiting: a second note is not blocked');
select is((select member_count from public.my_jars() where id = (select id from mpb2)), 1, 'my_jars: a private jar has one member');
select is((select dropped_count from public.my_jars() where id = (select id from mpb2)), 1, 'my_jars: private dropped_count is mine');
select tt.login('a0000000-0000-0000-0000-000000000003');
select ok(not (select my_dropped from public.my_jars() where id = (select id from mb)), 'waiting: a note 8 days ago does not count');
select is((select my_last_note from public.my_jars() where id = (select id from mb)), now() - interval '8 days', 'my_jars: my_last_note can be old');
select ok(not (select dropped_this_week from public.jar_summary((select id from mb))), 'waiting: jar_summary 8 days is waiting');
select is((select dropped_this_week from public.jar_streaks((select id from mb)) where display_name = 'Bob'), true, 'streaks: 6 days ago counts');
select is((select dropped_this_week from public.jar_streaks((select id from mb)) where display_name = 'Cara'), false, 'streaks: 8 days ago does not');
select tt.login('a0000000-0000-0000-0000-000000000001');
select is((select my_last_note from public.my_jars() where id = (select id from mb)), null, 'my_jars: no note means null my_last_note');
select is((select dropped_count from public.my_jars() where id = (select id from mb)), 1, 'my_jars: dropped_count counts members with a recent note');
select is((select dropped_count from public.my_jars() where id = (select id from mpa)), 0, 'my_jars: an empty personal jar has dropped_count 0');

-- my_jars: opened_at / opened_count (own jars, so later cases are untouched)
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table oj as select * from public.create_jar((select id from cm), 'worries', 'circle');
create temp table op as select * from public.create_jar((select id from cm), 'places', 'private');
create temp table os as select * from public.create_jar((select id from cm), 'firsts', 'circle');
select set_config('role', 'postgres', true);
insert into public.notes (id, jar_id, author_id, created_at, opens_at, body) values
  ('c1000000-0000-0000-0000-0000000000b0', (select id from oj), 'a0000000-0000-0000-0000-000000000002', now() - interval '10 days', now() - interval '3 days', 'old'),
  ('c1000000-0000-0000-0000-0000000000b1', (select id from oj), 'a0000000-0000-0000-0000-000000000002', now() - interval '9 days', now() - interval '2 days', 'new a'),
  ('c1000000-0000-0000-0000-0000000000b2', (select id from oj), 'a0000000-0000-0000-0000-000000000003', now() - interval '9 days', now() - interval '2 days', 'new b'),
  ('c1000000-0000-0000-0000-0000000000b3', (select id from op), 'a0000000-0000-0000-0000-000000000001', now() - interval '9 days', now() - interval '2 days', 'mine'),
  ('c1000000-0000-0000-0000-0000000000b5', (select id from os), 'a0000000-0000-0000-0000-000000000002', now() - interval '1 day', now() + interval '6 days', 'sealed');
select tt.login('a0000000-0000-0000-0000-000000000001');
select is((select opened_count from public.my_jars() where id = (select id from oj)), 2, 'opened: counts the latest opening, for the author');
select is((select opened_at from public.my_jars() where id = (select id from oj)), now() - interval '2 days', 'opened: opened_at is the latest past opens_at');
select tt.login('a0000000-0000-0000-0000-000000000002');
select is((select opened_count from public.my_jars() where id = (select id from oj)), 2, 'opened: a circle-mate sees the same count');
select tt.login('a0000000-0000-0000-0000-000000000001');
select is((select opened_count from public.my_jars() where id = (select id from op)), 1, 'opened: a personal jar counts its notes');
select is((select opened_count from public.my_jars() where id = (select id from os)), 0, 'opened: only sealed notes means 0');
select is((select opened_at from public.my_jars() where id = (select id from os)), null, 'opened: only sealed notes means null opened_at');
select set_config('role', 'postgres', true);
select ok(not has_function_privilege('anon', 'public.my_jars()', 'execute') and has_function_privilege('authenticated', 'public.my_jars()', 'execute'), 'opened: my_jars grants kept');
select is((select count(*) from pg_proc where pronamespace = 'public'::regnamespace and proname = 'my_jars'), 1::bigint, 'my_jars: one signature');
select is((select proargnames from pg_proc where oid = 'public.my_jars()'::regprocedure), array['id', 'circle_id', 'circle_name', 'kind_key', 'visibility', 'name', 'code', 'created_by', 'member_count', 'dropped_count',
  'my_dropped', 'next_opening', 'partner_name', 'my_last_note', 'leave_deletes', 'opened_at', 'opened_count', 'sealed_count'], 'my_jars: the columns in their order, sealed_count last');

-- a leaver who wrote notes
select tt.login('a0000000-0000-0000-0000-000000000002');
select ok((select count(*) from public.notes where id = 'c1000000-0000-0000-0000-000000000013') = 1, 'leaver-author: reads own fresh note before leaving');
select public.leave_jar((select id from mb));
select is((select count(*) from public.notes where jar_id = (select id from mb)), 0::bigint, 'leaver-author: cannot read own note after leaving');
select set_config('role', 'postgres', true);
update public.notes set opens_at = now() - interval '1 second' where jar_id = (select id from mb);
select tt.login('a0000000-0000-0000-0000-000000000002');
select is((select count(*) from public.notes where jar_id = (select id from mb)), 0::bigint, 'leaver-author: still cannot after the opening');
select tt.login('a0000000-0000-0000-0000-000000000001');
select ok((select count(*) from public.notes where jar_id = (select id from mb)) >= 1, 'leaver-author: the others still read it after the opening');
select is((select count(*) from public.jar_streaks((select id from mb)) where display_name = 'Bob'), 0::bigint, 'streaks: a leaver is not listed');
select is((select count(*) from public.jar_streaks((select id from mb)) where display_name = 'Alice'), 1::bigint, 'streaks: the others still are');

-- leave and return
select tt.login('a0000000-0000-0000-0000-000000000002');
select lives_ok(format('select public.leave_jar(%L)', (select id from mj)), 'leave_jar: member leaves a circle jar');
select ok(not public.is_jar_member((select id from mj), 'a0000000-0000-0000-0000-000000000002'), 'leave_jar: no longer a member');
select is((select count(*) from public.jars where id = (select id from mj)), 0::bigint, 'leave_jar: the jar disappears for the leaver');
select is((select count(*) from public.my_jars() where id = (select id from mj)), 0::bigint, 'leave_jar: my_jars omits it');
select is((select count(*) from public.notes where jar_id = (select id from mj)), 0::bigint, 'leave_jar: its notes are unreadable');
select throws_ok(format('select public.leave_jar(%L)', (select id from mj)), 'P0001', 'not_member', 'leave_jar: leaving twice is not_member');
select throws_ok($$ select * from public.jar_leaves $$, '42501', null, 'jar_leaves: no client access');
select isnt((select id from public.create_jar((select id from cm), 'lessons', 'circle')), (select id from mj), 'create_jar: the same kind again is a new jar');
select ok(not public.is_jar_member((select id from mj), 'a0000000-0000-0000-0000-000000000002'), 'create_jar: and the one left stays left');

-- leaving a personal jar deletes it
create temp table mpl as select * from public.create_jar(null, 'letters', 'private', 'Short');
select is(tt.d('c1000000-0000-0000-0000-000000000041', (select id from mpl), 'gone soon'), 'dropped', 'personal leave: bob drops a note');
select lives_ok(format('select public.leave_jar(%L)', (select id from mpl)), 'personal leave: bob leaves');
select set_config('role', 'postgres', true);
select is((select count(*) from public.jars where id = (select id from mpl)), 0::bigint, 'personal leave: the jar is deleted');
select is((select count(*) from public.notes where id = 'c1000000-0000-0000-0000-000000000041'), 0::bigint, 'personal leave: with its notes');

-- duo leave
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table md as select * from public.create_duo('lessons', 'a0000000-0000-0000-0000-000000000002');
select is((select partner_name from public.my_jars() where id = (select id from md)), 'Bob', 'my_jars: duo partner_name');
select is((select circle_name from public.my_jars() where id = (select id from md)), null, 'my_jars: duo has no circle_name');
select is((select leave_deletes from public.my_jars() where id = (select id from md)), false, 'leave_deletes: false once the friend is in');
select is(tt.d('c1000000-0000-0000-0000-000000000021', (select id from md), 'mine'), 'dropped', 'duo: alice drops a note');
select public.leave_jar((select id from md));
select is((select count(*) from public.jars where id = (select id from md)), 0::bigint, 'leave_jar: the duo is gone for the leaver');
select is((select count(*) from public.notes where id = 'c1000000-0000-0000-0000-000000000021'), 0::bigint, 'leave_jar: a duo leaver cannot read her own notes');
select ok(public.has_left_jar((select id from md), 'a0000000-0000-0000-0000-000000000001'), 'leave_jar: duo leave is recorded');
select tt.login('a0000000-0000-0000-0000-000000000006');
select ok(not public.has_left_jar((select id from md), 'a0000000-0000-0000-0000-000000000001'), 'has_left_jar: answers only about yourself');
select tt.login('a0000000-0000-0000-0000-000000000006');
select is(public.join_jar((select code from md)), 'full', 'join_jar: a leaver''s seat is not given to a stranger');
select tt.login('a0000000-0000-0000-0000-000000000002');
select is((select count(*) from public.my_jars() where id = (select id from md)), 1::bigint, 'leave_jar: the duo stays for the other');
select is((select member_count from public.my_jars() where id = (select id from md)), 2, 'my_jars: a duo counts its leaver, so it stays full');
select is((select partner_name from public.my_jars() where id = (select id from md)), 'Alice', 'my_jars: partner_name still names the leaver');
select is((select leave_deletes from public.my_jars() where id = (select id from md)), true, 'leave_deletes: true when the friend already left');
select public.leave_jar((select id from md));
select is((select count(*) from public.jars where id = (select id from md)), 0::bigint, 'leave_jar: the last one out deletes the duo');
-- a lone duo (friend never joined)
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table ml as select * from public.create_duo('lessons');
select is((select leave_deletes from public.my_jars() where id = (select id from ml)), true, 'leave_deletes: true for a lone duo');
select tt.login('a0000000-0000-0000-0000-000000000002');
select is(public.join_jar((select code from ml)), 'joined', 'join_jar: a friend joins');
select tt.login('a0000000-0000-0000-0000-000000000001');
select is((select leave_deletes from public.my_jars() where id = (select id from ml)), false, 'leave_deletes: false after the friend joins');
select public.leave_jar((select id from ml));
select tt.login('a0000000-0000-0000-0000-000000000002');
select is((select leave_deletes from public.my_jars() where id = (select id from ml)), true, 'leave_deletes: true again after the friend left');
select public.leave_jar((select id from ml));
select is((select count(*) from public.jars where id = (select id from ml)), 0::bigint, 'leave_jar: both gone, the duo goes');

-- a partner who deletes their account keeps the seat taken
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table ms as select * from public.create_duo('lessons', 'a0000000-0000-0000-0000-000000000002');
select is((select seats_taken from public.jars where id = (select id from ms)), 2, 'seats_taken: a duo created with a friend has both seats');
select is(tt.d('c1000000-0000-0000-0000-000000000031', (select id from ms), 'for bob'), 'dropped', 'seats: alice drops a note');
select tt.login('a0000000-0000-0000-0000-000000000002');
select public.delete_account();
select tt.login('a0000000-0000-0000-0000-000000000006');
select is(public.join_jar((select code from ms)), 'full', 'seats: a deleted partner''s seat is not given to a stranger');
select ok(not public.is_jar_member((select id from ms), 'a0000000-0000-0000-0000-000000000006'), 'seats: the stranger is not a member');
select is((select count(*) from public.notes where jar_id = (select id from ms)), 0::bigint, 'seats: the stranger reads nothing');
select tt.login('a0000000-0000-0000-0000-000000000001');
select is((select member_count from public.my_jars() where id = (select id from ms)), 2, 'seats: member_count stays 2 after the partner deleted their account');
select is((select seats_taken from public.jars where id = (select id from ms)), 2, 'seats: seats_taken never goes down');
-- a lone duo: one seat, then two after a join
select tt.login('a0000000-0000-0000-0000-000000000001');
create temp table ms1 as select * from public.create_duo('lessons');
select is((select seats_taken from public.jars where id = (select id from ms1)), 1, 'seats_taken: a lone duo has one seat');
select tt.login('a0000000-0000-0000-0000-000000000003');
select is(public.join_jar((select code from ms1)), 'joined', 'seats: a friend joins a lone duo');
select is((select seats_taken from public.jars where id = (select id from ms1)), 2, 'seats_taken: joining takes the second seat');

-- maker-only
select tt.login('a0000000-0000-0000-0000-000000000003');
select throws_ok(format('select public.rename_circle(%L, %L)', (select id from cm), 'Nope'), 'P0001', 'not_maker', 'rename_circle: non-maker refused');
select throws_ok(format('select public.remove_circle_member(%L, %L)', (select id from cm), 'a0000000-0000-0000-0000-000000000002'), 'P0001', 'not_maker', 'remove_circle_member: non-maker refused');
select throws_ok(format('select public.new_circle_code(%L)', (select id from cm)), 'P0001', 'not_maker', 'new_circle_code: non-maker refused');
select throws_ok(format('select public.delete_circle(%L)', (select id from cm)), 'P0001', 'not_maker', 'delete_circle: non-maker refused');
select throws_ok(format('select public.rename_jar(%L, %L)', (select id from mj), 'Nope'), 'P0001', 'not_maker', 'rename_jar: non-maker refused');
select tt.login('a0000000-0000-0000-0000-000000000004');
select throws_ok(format('select public.rename_jar(%L, %L)', (select id from mj), 'Nope'), 'P0001', 'not_member', 'rename_jar: outsider is not_member');
select tt.login('a0000000-0000-0000-0000-000000000001');
select lives_ok(format('select public.rename_circle(%L, %L)', (select id from cm), 'Renamed'), 'rename_circle: maker renames');
select is((select name from public.circles where id = (select id from cm)), 'Renamed', 'rename_circle: name changed');
select throws_ok(format('select public.rename_circle(%L, %L)', (select id from cm), 'x'), 'P0001', 'invalid_name', 'rename_circle: 1 character refused');
select lives_ok(format('select public.rename_jar(%L, %L)', (select id from mj), '  Hearts '), 'rename_jar: maker renames');
select is((select name from public.jars where id = (select id from mj)), 'Hearts', 'rename_jar: trimmed name stored');
select throws_ok(format('select public.rename_jar(%L, %L)', (select id from mj), repeat('x', 41)), 'P0001', 'invalid_name', 'rename_jar: 41 characters refused');
select public.rename_jar((select id from mj), '');
select is((select name from public.jars where id = (select id from mj)), null, 'rename_jar: empty clears the name');
create temp table oldcode as select code from public.circles where id = (select id from cm);
select ok((select public.new_circle_code((select id from cm)) ~ '^[A-HJ-KMNP-Z2-9]{6}$'), 'new_circle_code: returns a fresh code');
select isnt((select code from public.circles where id = (select id from cm)), (select code from oldcode), 'new_circle_code: the stored code changed');
select throws_ok(format('select public.remove_circle_member(%L, %L)', (select id from cm), 'a0000000-0000-0000-0000-000000000001'), 'P0001', 'use_leave', 'remove_circle_member: yourself is use_leave');
select throws_ok(format('select public.delete_circle(%L)', (select id from cm)), 'P0001', 'has_notes', 'delete_circle: refused while a note exists');
create temp table oldcode2 as select code from public.circles where id = (select id from cm);
select lives_ok(format('select public.remove_circle_member(%L, %L)', (select id from cm), 'a0000000-0000-0000-0000-000000000003'), 'remove_circle_member: maker removes cara');
select isnt((select code from public.circles where id = (select id from cm)), (select code from oldcode2), 'remove_circle_member: rotates the code');
select tt.login('a0000000-0000-0000-0000-000000000006');
select is(public.join_circle((select code from oldcode2)), 'not_found', 'remove_circle_member: the old code no longer joins');
select tt.login('a0000000-0000-0000-0000-000000000001');
select ok(not public.is_circle_member((select id from cm), 'a0000000-0000-0000-0000-000000000003'), 'remove_circle_member: cara is out');
select tt.login('a0000000-0000-0000-0000-000000000003');
select is((select count(*) from public.my_jars() where id = (select id from mpc)), 1::bigint, 'remove_circle_member: cara keeps her personal jar');
select set_config('role', 'postgres', true);
select is((select count(*) from public.notes where jar_id = (select id from mb) and author_id = 'a0000000-0000-0000-0000-000000000003'), 1::bigint, 'remove_circle_member: a removed member''s notes stay');
select tt.login('a0000000-0000-0000-0000-000000000001');
select lives_ok(format('select public.rename_jar(%L, %L)', (select id from mpa), 'Mine'), 'rename_jar: the maker renames a personal jar');
select is((select name from public.my_jars() where id = (select id from mpa)), 'Mine', 'rename_jar: and sees the new name');
create temp table cgone as select * from public.create_circle('Gone maker');
select public.leave_circle((select id from cgone));
select throws_ok(format('select public.rename_circle(%L, %L)', (select id from cgone), 'Back'), 'P0001', 'not_member', 'maker-only: a maker who left the circle is not_member');
create temp table cempty as select * from public.create_circle('Empty one');
select public.create_jar((select id from cempty), 'beauty', 'circle');
create temp table mpe as select * from public.create_jar((select id from cempty), 'beauty', 'private');
select is(tt.d('c1000000-0000-0000-0000-000000000042', (select id from mpe), 'mine'), 'dropped', 'delete_circle: a personal note does not count as the group''s');
select lives_ok(format('select public.delete_circle(%L)', (select id from cempty)), 'delete_circle: an empty circle is deleted');
select is((select count(*) from public.circles where id = (select id from cempty)), 0::bigint, 'delete_circle: gone');
select is((select count(*) from public.my_jars() where id = (select id from mpe)), 1::bigint, 'delete_circle: a personal jar outlives the group');

-- my_openings: every opening I can read, one row each -------------------------------
reset role;
insert into auth.users (id, email) values ('a0000000-0000-0000-0000-0000000000e1', 'op1@test.in'), ('a0000000-0000-0000-0000-0000000000e2', 'op2@test.in'), ('a0000000-0000-0000-0000-0000000000e3', 'op3@test.in');
select tt.login('a0000000-0000-0000-0000-0000000000e1');
create temp table oduo as select * from public.create_duo('beauty', null, 'Us');
create temp table omine as select * from public.create_jar(null, 'beauty', 'private', 'Mine');
select is((select count(*) from public.my_openings()), 0::bigint, 'my_openings: nothing before anything has opened');
select tt.login('a0000000-0000-0000-0000-0000000000e2');
select public.join_jar((select code from oduo));
reset role;
insert into public.notes (id, jar_id, author_id, created_at, opens_at, body) values
  ('0e000000-0000-0000-0000-000000000001', (select id from oduo), 'a0000000-0000-0000-0000-0000000000e1', '2024-05-01', '2024-12-31 20:00+05:30', 'a'),
  ('0e000000-0000-0000-0000-000000000002', (select id from oduo), 'a0000000-0000-0000-0000-0000000000e2', '2024-05-01', '2024-12-31 20:00+05:30', 'b'),
  ('0e000000-0000-0000-0000-000000000003', (select id from oduo), 'a0000000-0000-0000-0000-0000000000e2', '2025-05-01', '2025-12-31 20:00+05:30', 'c'),
  ('0e000000-0000-0000-0000-000000000004', (select id from omine), 'a0000000-0000-0000-0000-0000000000e1', '2025-05-01', '2025-12-31 20:00+05:30', 'd'),
  ('0e000000-0000-0000-0000-000000000005', (select id from omine), 'a0000000-0000-0000-0000-0000000000e1', now() - interval '3 days', now() + interval '9 days', 'sealed');
select tt.login('a0000000-0000-0000-0000-0000000000e1');
select results_eq($$ select jar_id = (select id from oduo), opened_at, notes from public.my_openings() order by opened_at, notes desc, 1 $$,
  $$ values (true, '2024-12-31 20:00+05:30'::timestamptz, 2), (false, '2025-12-31 20:00+05:30', 1), (true, '2025-12-31 20:00+05:30', 1) $$, 'my_openings: each year of each jar, sealed ones left out');
select tt.login('a0000000-0000-0000-0000-0000000000e2');
select is((select array_agg(notes order by opened_at) from public.my_openings()), array[2, 1], 'my_openings: a friend sees the shared jar, not my own one');
select tt.login('a0000000-0000-0000-0000-0000000000e3');
select is((select count(*) from public.my_openings()), 0::bigint, 'my_openings: nothing for someone in neither');
select set_config('role', 'postgres', true);
select ok(has_function_privilege('authenticated', 'public.my_openings()', 'execute') and not has_function_privilege('anon', 'public.my_openings()', 'execute'), 'my_openings: signed-in users only');

-- no anon access
select set_config('role', 'postgres', true);
select is((select count(*) from unnest(array['public.my_jars()', 'public.leave_jar(uuid)', 'public.rename_jar(uuid,text)', 'public.rename_circle(uuid,text)',
  'public.remove_circle_member(uuid,uuid)', 'public.new_circle_code(uuid)', 'public.delete_circle(uuid)']) f where has_function_privilege('anon', f, 'execute')), 0::bigint, 'manage: anon cannot execute any new function');
select is((select count(*) from unnest(array['public.my_jars()', 'public.leave_jar(uuid)', 'public.rename_jar(uuid,text)', 'public.rename_circle(uuid,text)',
  'public.remove_circle_member(uuid,uuid)', 'public.new_circle_code(uuid)', 'public.delete_circle(uuid)']) f where has_function_privilege('authenticated', f, 'execute')), 7::bigint, 'manage: authenticated can execute them all');
select is((select array_agg(p.oid::regprocedure::text order by p.proname) from pg_proc p where p.pronamespace = 'public'::regnamespace and p.proname in ('create_jar', 'create_duo', 'jar_streaks')
  and has_function_privilege('authenticated', p.oid, 'execute') and not has_function_privilege('anon', p.oid, 'execute')),
  array['create_duo(text,uuid,text,uuid)', 'create_jar(uuid,text,text,text,uuid)', 'jar_streaks(uuid)'], 'names: one signature each, for signed-in users only');
select is((select count(*) from pg_proc where pronamespace = 'public'::regnamespace and proname in ('create_jar', 'create_duo', 'jar_streaks')), 3::bigint, 'names: no old signature is left for PostgREST to see');
select ok(not has_function_privilege('authenticated', 'public.clean_jar_name(text)', 'execute') and not has_function_privilege('anon', 'public.clean_jar_name(text)', 'execute'), 'names: the name helper is internal');

-- misc -----------------------------------------------------------------------------------------------
select tt.login('a0000000-0000-0000-0000-000000000002');
select ok((select version_code is not null from public.app_version), 'app_version: readable by signed-in users');
select set_config('role', 'anon', true);
select ok((select version_code is not null from public.app_version), 'anon reads app_version');
select throws_ok($$ insert into public.app_version values (2, 9, 'x') $$, '42501', null, 'anon cannot insert app_version');
select throws_ok($$ update public.app_version set version_code = 99 $$, '42501', null, 'anon cannot update app_version');
select set_config('role', 'postgres', true);

select * from finish();
rollback;
