#!/usr/bin/env bash
# Restores a backup tarball (from scripts/backup.sh) into the LOCAL supabase stack and prints row/object counts.
# Usage: scripts/restore-check.sh <tarball> [--yes]
# It WIPES the local stack's data first (jar-app local stack, db port 55322 only).
set -euo pipefail

tarball=${1:?usage: restore-check.sh <tarball> [--yes]}
[ -f "$tarball" ] || { echo "no such file: $tarball" >&2; exit 1; }
tarball=$(cd "$(dirname "$tarball")" && pwd)/$(basename "$tarball")

db_url=${RESTORE_DB_URL:-postgresql://postgres:postgres@127.0.0.1:55322/postgres}  # override exists only so the guard below can be tested
# Only ever restore into the local jar stack.
if ! [[ $db_url =~ ^postgresql://[^@]*@(127\.0\.0\.1|localhost):55322/ ]]; then
  echo "refusing: restore target is not the local jar stack (port 55322)" >&2; exit 1
fi
if [ "${2:-}" != "--yes" ]; then
  read -r -p "This wipes the local jar stack's data and restores $tarball. Continue? [y/N] " ans
  [ "$ans" = y ] || exit 1
fi

cd "$(dirname "$0")/.."
source scripts/_psql.sh
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
tar -xzf "$tarball" -C "$work"
dir=$(echo "$work"/jar-backup-*)
[ -f "$dir/data.sql" ] || { echo "not a jar backup: data.sql missing" >&2; exit 1; }

# Wipe: bucket files, then every public table, auth users (cascades) (buckets come from the migrations).
for bucket in photos voice; do
  supabase storage rm --experimental --yes -r "ss:///$bucket" >/dev/null 2>&1 || true  # an empty bucket makes rm complain
done
run_psql "$db_url" -q <<'SQL'
set client_min_messages = warning;
do $$ declare t text; begin
  for t in select format('%I.%I', schemaname, tablename) from pg_tables where schemaname = 'public' loop
    execute 'truncate ' || t || ' cascade';
  end loop;
end $$;
truncate auth.users cascade;
SQL

run_psql "$db_url" -q < "$dir/data.sql" >/dev/null
for bucket in photos voice; do
  [ -z "$(ls -A "$dir/storage/$bucket")" ] || supabase storage cp --experimental -r "$dir/storage/$bucket/." "ss:///$bucket" >/dev/null
done

echo "restored from $(basename "$tarball"); counts:"
run_psql "$db_url" -At -F ' = ' <<'SQL'
select 'notes', count(*) from public.notes
union all select 'circles', count(*) from public.circles
union all select 'jars', count(*) from public.jars
union all select 'jar_members', count(*) from public.jar_members
union all select 'profiles', count(*) from public.profiles
union all select 'objects in ' || bucket_id, count(*) from storage.objects group by bucket_id
SQL
