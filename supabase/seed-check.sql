-- Small fixture for scripts/restore-check.sh (the pgTAP fixtures roll back, so they can't be dumped).
-- Expected counts: profiles 3, circles 1, jars 2, jar_members 2, notes 3. Re-runnable; run against the LOCAL stack only.
insert into auth.users (id, email, raw_user_meta_data) values
  ('b0000000-0000-0000-0000-000000000001', 'seed-a@test.in', '{"full_name":"SeedA"}'),
  ('b0000000-0000-0000-0000-000000000002', 'seed-b@test.in', '{"full_name":"SeedB"}'),
  ('b0000000-0000-0000-0000-000000000003', 'seed-c@test.in', '{"full_name":"SeedC"}')
on conflict do nothing;
insert into public.circles (id, name, code, created_by) values
  ('c0000000-0000-0000-0000-000000000001', 'Seed circle', 'SEED22', 'b0000000-0000-0000-0000-000000000001')
on conflict do nothing;
insert into public.circle_members (circle_id, user_id) values
  ('c0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000001'),
  ('c0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000002')
on conflict do nothing;
insert into public.jars (id, circle_id, kind_key, visibility, code, created_by) values
  ('d0000000-0000-0000-0000-000000000001', 'c0000000-0000-0000-0000-000000000001', 'beauty', 'circle', null, 'b0000000-0000-0000-0000-000000000001'),
  ('d0000000-0000-0000-0000-000000000002', null, 'letters', 'duo', 'DUSEEN', 'b0000000-0000-0000-0000-000000000001')
on conflict do nothing;
insert into public.jar_members (jar_id, user_id) values
  ('d0000000-0000-0000-0000-000000000002', 'b0000000-0000-0000-0000-000000000001'),
  ('d0000000-0000-0000-0000-000000000002', 'b0000000-0000-0000-0000-000000000002')
on conflict do nothing;
insert into public.notes (id, jar_id, author_id, created_at, opens_at, body, photo_path, voice_path) values
  ('e0000000-0000-0000-0000-000000000001', 'd0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000001',
   now(), '2027-06-30 20:00+05:30', 'a sunset', 'b0000000-0000-0000-0000-000000000001/e0000000-0000-0000-0000-000000000001/photo.jpg', null),
  ('e0000000-0000-0000-0000-000000000002', 'd0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000002',
   now(), '2027-06-30 20:00+05:30', 'a laugh', null, 'b0000000-0000-0000-0000-000000000002/e0000000-0000-0000-0000-000000000002/voice.m4a'),
  ('e0000000-0000-0000-0000-000000000003', 'd0000000-0000-0000-0000-000000000002', 'b0000000-0000-0000-0000-000000000001',
   now(), '2027-06-30 20:00+05:30', 'dear you', null, null)
on conflict do nothing;
