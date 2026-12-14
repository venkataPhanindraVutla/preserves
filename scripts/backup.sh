#!/usr/bin/env bash
# Backs up the database (roles, schema, data) every run, and the photos/voice buckets on Sundays (UTC), into one tarball.
# Usage: scripts/backup.sh [--local] [out-dir]
#   default: the hosted project; needs SUPABASE_DB_URL, SUPABASE_PROJECT_REF, SUPABASE_ACCESS_TOKEN in the environment.
#   --local: the local `supabase start` stack (for testing).
#   BACKUP_STORAGE=yes copies the buckets whatever the day, =no never; unset or empty means Sundays only (free-plan egress).
set -euo pipefail

mode=remote
if [ "${1:-}" = "--local" ]; then mode=local; shift; fi
out_dir=${1:-.}
cd "$(dirname "$0")/.."  # the supabase CLI reads supabase/ from the repo root
source scripts/_psql.sh

if [ "$mode" = remote ]; then
  : "${SUPABASE_DB_URL:?SUPABASE_DB_URL is not set}"
  : "${SUPABASE_PROJECT_REF:?SUPABASE_PROJECT_REF is not set}"
  : "${SUPABASE_ACCESS_TOKEN:?SUPABASE_ACCESS_TOKEN is not set}"
  db_url=$SUPABASE_DB_URL
  db_target="--remote=$SUPABASE_DB_URL"
  storage_target="--remote=$SUPABASE_PROJECT_REF"
else
  db_url=postgresql://postgres:postgres@127.0.0.1:55322/postgres
  db_target=""
  storage_target=""
fi

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
name="jar-backup-$(date -u +%F)"
mkdir -p "$work/$name/storage" "$out_dir"
out="$(cd "$out_dir" && pwd)/$name.tar.gz"

supabase db dump ${db_target:+"$db_target"} --role-only -f "$work/$name/roles.sql"
supabase db dump ${db_target:+"$db_target"} -f "$work/$name/schema.sql"
# Data covers public and auth only; storage is the files below (their rows are re-created on upload, buckets come from the migrations).
# Live sign-in tokens are left out: a restore makes everyone sign in again, and a leaked artifact holds no usable session.
supabase db dump ${db_target:+"$db_target"} --data-only --use-copy -s public,auth \
  -x auth.refresh_tokens -x auth.sessions -x auth.one_time_tokens -f "$work/$name/data.sql"

case ${BACKUP_STORAGE:-} in
  yes) copy_storage=1 ;;
  no) copy_storage=0 ;;
  "") if [ "$(date -u +%u)" = 7 ]; then copy_storage=1; else copy_storage=0; fi ;;
  *) echo "BACKUP_STORAGE must be yes, no or empty" >&2; exit 2 ;;
esac
if [ "$copy_storage" -eq 0 ]; then
  echo "storage: skipped (copied on Sundays UTC, or with BACKUP_STORAGE=yes)"
  rmdir "$work/$name/storage"
fi

[ "$copy_storage" -eq 0 ] || for bucket in photos voice; do
  # dst must not exist yet, or cp nests the bucket name inside it.
  supabase storage cp --experimental ${storage_target:+"$storage_target"} -r "ss:///$bucket" "$work/$name/storage/$bucket"
  # A partial or empty download must fail the job (before upload and before cleanup).
  mkdir -p "$work/$name/storage/$bucket"  # an empty bucket downloads nothing
  want=$(run_psql "$db_url" -At -c "select count(*) from storage.objects where bucket_id = '$bucket'")
  got=$(find "$work/$name/storage/$bucket" -type f | wc -l | tr -d ' ')
  if [ "$want" != "$got" ]; then echo "storage check failed for $bucket: $want objects in the project, $got downloaded" >&2; exit 1; fi
  echo "storage check ok: $bucket $got files"
done

tar -czf "$out" -C "$work" "$name"
echo "backup written: $out ($(du -h "$out" | cut -f1))"
