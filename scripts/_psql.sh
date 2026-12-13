# Sourced helper: run psql against $1 (a database URL), the rest are psql args.
# Falls back to the local stack's db container when psql isn't installed (local stack only).
run_psql() {
  local url=$1; shift
  if command -v psql >/dev/null 2>&1; then
    psql "$url" -v ON_ERROR_STOP=1 "$@"
  else
    case $url in
      *@127.0.0.1:55322/*|*@localhost:55322/*) docker exec -i supabase_db_jar-app psql -U postgres -v ON_ERROR_STOP=1 "$@" ;;
      *) echo "psql is not installed" >&2; return 1 ;;
    esac
  fi
}
