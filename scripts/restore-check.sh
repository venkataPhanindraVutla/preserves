#!/usr/bin/env bash
# Restores a backup tarball (from scripts/backup.sh) into the LOCAL supabase stack and prints row/object counts.
# Usage: scripts/restore-check.sh <tarball> [--yes]
# Restore path: migrated database -> wipe -> data.sql with triggers off -> files. (roles.sql and schema.sql in the tarball are reference only.)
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

# Wipe: bucket files (folder by folder: removing a bucket itself would lose its settings), then the tables.
for bucket in photos voice; do
  for owner in $(run_psql "$db_url" -At -c "select distinct split_part(name, '/', 1) from storage.objects where bucket_id = '$bucket'"); do
    supabase storage rm --experimental --yes -r "ss:///$bucket/$owner" >/dev/null
  done
done
run_psql "$db_url" -q < supabase/restore-wipe.sql

# Load with triggers off (the on_auth_user_created trigger would otherwise insert profiles that data.sql also has).
{ echo "set session_replication_role = replica;"; cat "$dir/data.sql"; echo "reset session_replication_role;"; } | run_psql "$db_url" -q >/dev/null
# Weekday backups hold no storage/ (buckets are copied on Sundays): restore the files from the latest Sunday backup.
if [ -d "$dir/storage" ]; then
  for bucket in photos voice; do
    [ -z "$(ls -A "$dir/storage/$bucket")" ] || supabase storage cp --experimental -r "$dir/storage/$bucket/." "ss:///$bucket" >/dev/null
  done
else
  echo "no storage/ in this backup (database only); media counts below will be 0"
fi

echo "restored from $(basename "$tarball"); counts:"
run_psql "$db_url" -At -F ' = ' <<'SQL'
select 'notes', count(*) from public.notes
union all select 'circles', count(*) from public.circles
union all select 'jars', count(*) from public.jars
union all select 'jar_members', count(*) from public.jar_members
union all select 'profiles', count(*) from public.profiles
union all select 'objects in ' || bucket_id, count(*) from storage.objects group by bucket_id
union all select 'notes whose media file is missing', count(*) from public.notes n
  where (n.photo_path is not null and not exists (select 1 from storage.objects o where o.bucket_id = 'photos' and o.name = n.photo_path))
     or (n.voice_path is not null and not exists (select 1 from storage.objects o where o.bucket_id = 'voice' and o.name = n.voice_path))
SQL
