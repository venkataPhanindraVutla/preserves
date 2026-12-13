-- WARNING: only run this on a brand-new project (or the local stack), never the live one; it deletes every row.
-- Empties the app's tables so a data.sql restore can't clash with rows the migrations seeded (jar_kinds, app_version).
-- Run it on a freshly migrated database (`supabase db push` / `supabase start`) before loading data.sql. Destructive.
set client_min_messages = warning;
do $$ declare t text; begin
  for t in select format('%I.%I', schemaname, tablename) from pg_tables where schemaname = 'public' loop
    execute 'truncate ' || t || ' cascade';
  end loop;
end $$;
truncate auth.users cascade;
