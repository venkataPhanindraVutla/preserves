-- The update banner also reaches signed-out users: app_version holds only a version number and the APK link.
drop policy app_version_read on public.app_version;
create policy app_version_read on public.app_version for select to anon, authenticated using (true);
revoke all on public.app_version from anon, authenticated;
grant select on public.app_version to anon, authenticated;
