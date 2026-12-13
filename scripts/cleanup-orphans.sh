#!/usr/bin/env bash
# Removes storage folders (photos/voice) whose owner has no profiles row (deleted accounts).
# Usage: scripts/cleanup-orphans.sh [--local] [--dry-run]
#   default: the hosted project; needs SUPABASE_DB_URL, SUPABASE_PROJECT_REF, SUPABASE_ACCESS_TOKEN.
#   --local: the local `supabase start` stack (for testing).
# Guard: aborts (exit 1, deletes nothing) if profiles is empty, or orphans exceed 3 folders or 20% of owner folders.
# Deletes through the storage API only, never by deleting storage.objects rows (that would leave the blobs behind).
set -euo pipefail

mode=remote dry=0
for a in "$@"; do
  case $a in
    --local) mode=local ;;
    --dry-run) dry=1 ;;
    *) echo "unknown argument: $a" >&2; exit 2 ;;
  esac
done
cd "$(dirname "$0")/.."
source scripts/_psql.sh

if [ "$mode" = remote ]; then
  : "${SUPABASE_DB_URL:?SUPABASE_DB_URL is not set}"
  : "${SUPABASE_PROJECT_REF:?SUPABASE_PROJECT_REF is not set}"
  : "${SUPABASE_ACCESS_TOKEN:?SUPABASE_ACCESS_TOKEN is not set}"
  db_url=$SUPABASE_DB_URL
  storage_target="--remote=$SUPABASE_PROJECT_REF"
else
  db_url=postgresql://postgres:postgres@127.0.0.1:55322/postgres
  storage_target=""
fi

uuid='^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
profiles=$(run_psql "$db_url" -At -c "select count(*) from public.profiles")
total=$(run_psql "$db_url" -At -c "select count(distinct (bucket_id, split_part(name, '/', 1))) from storage.objects where bucket_id in ('photos','voice') and split_part(name, '/', 1) ~ '$uuid'")
orphans=$(run_psql "$db_url" -At -F ' ' -c "select distinct bucket_id, split_part(name, '/', 1) from storage.objects o
  where bucket_id in ('photos','voice') and split_part(name, '/', 1) ~ '$uuid'
    and not exists (select 1 from public.profiles p where p.id::text = split_part(o.name, '/', 1))
  order by 1, 2")
n=$(printf '%s' "$orphans" | grep -c . || true)
echo "profiles: $profiles, owner folders: $total, orphan folders: $n"
[ -z "$orphans" ] || printf '%s\n' "$orphans" | sed 's/^/  orphan: /'

if [ "$profiles" -eq 0 ]; then echo "GUARD: profiles is empty, refusing to delete anything" >&2; exit 1; fi
if [ "$n" -gt 3 ]; then echo "GUARD: more than 3 orphan folders ($n), refusing to delete anything" >&2; exit 1; fi
if [ $((n * 100)) -gt $((total * 20)) ]; then echo "GUARD: orphans are over 20% of $total owner folders, refusing to delete anything" >&2; exit 1; fi
if [ "$n" -eq 0 ]; then echo "nothing to clean"; exit 0; fi
if [ "$dry" -eq 1 ]; then echo "dry run: nothing deleted"; exit 0; fi

printf '%s\n' "$orphans" | while read -r bucket owner; do
  supabase storage rm --experimental --yes ${storage_target:+"$storage_target"} -r "ss:///$bucket/$owner"
done
echo "removed $n orphan folder(s)"
