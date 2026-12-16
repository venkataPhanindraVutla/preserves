#!/usr/bin/env bash
# Scans the working tree and the full git history (every branch, merge diffs included) for secrets.
# Usage: scripts/scan-secrets.sh [REPO_DIR]   (default: current repo)
# Prints kind, file and commit, never the value. Exit 0 clean, 1 findings, 2 the scan itself failed (fails closed).
set -uo pipefail
cd "${1:-.}" 2>/dev/null && ROOT=$(git rev-parse --show-toplevel 2>/dev/null) && cd "$ROOT" || { echo "scan error: not a git repository: ${1:-.}" >&2; exit 2; }

AUTHOR_EMAIL="phanivutla2004@gmail.com"
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT

# kind|regex (ERE). Every match is a hit unless its exact value is in ALLOW_VALUE.
PATTERNS=(
  "private key|-----BEGIN [A-Z ]*PRIVATE KEY-----"
  "JWT (anon/service_role key)|eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}"
  "service_role|service_role"
  "sb_secret_ key|sb_secret_[A-Za-z0-9_-]{8,}"
  "sbp_ access token|sbp_[A-Za-z0-9]{20,}"
  "GitHub token|(ghp_|gho_|ghs_|github_pat_)[A-Za-z0-9_]{20,}"
  "Google OAuth client secret|GOCSPX-[A-Za-z0-9_-]{20,}"
  "Google API key|AIza[0-9A-Za-z_-]{35}"
  "postgres URL with password|postgres(ql)?://[^:/@ ]+:[^@ ]+@[A-Za-z0-9._-]+(:[0-9]+)?"
  "password in URL|[a-z][a-z0-9+.-]*://[^/:@ ]+:[^/@ ]{3,}@[A-Za-z0-9._-]+(:[0-9]+)?"
)
# kind|exact matched value that is known harmless: the local Supabase stack default, and the plan's pattern text.
ALLOW_VALUE=(
  "postgres URL with password|postgresql://postgres:postgres@127.0.0.1:55322"
  "password in URL|postgresql://postgres:postgres@127.0.0.1:55322"
  "postgres URL with password|postgres://…:…@"
  "password in URL|postgres://…:…@"
)
# sha256 of values reviewed as public by design: the Supabase anon key (JWT role "anon", also inside the APK), once in web/ history.
ALLOW_SHA256=(
  "2ff5ae7b289dd9deaf992ffff31779884d6f04fc8e8fa3f37dbb5d6d868f4bf2"
)
# kind|path, only for the bare word "service_role" (no value to compare): docs, a config comment, this file's own pattern.
ALLOW_WORD=(
  "service_role|docs/superpowers/plans/2026-12-15-r12-site-updates-open-source.md"
  "service_role|supabase/config.jsonc"
  "service_role|supabase/tests/names_conversion.test.sql"
  "service_role|scripts/scan-secrets.sh"
)
# asha@gmail.com stays allowed: older commits in history still contain it (tests use asha@example.com now).
EMAIL_ALLOW='^(admin@email\.com|(alice|bob|cara|dan|eve|gus|seed-[abc]|op[123])@test\.in|asha@gmail\.com|user@evil\.test|venkataphanindravutla\.github\.io@evil\.example)$'

fail() { echo "scan error: $*" >&2; exit 2; }
# cap OUTFILE MAXRC cmd...: run, keep stdout, abort the scan if the command fails (rc above MAXRC).
cap() { local o=$1 m=$2; shift 2; "$@" >"$o" 2>"$TMP/err"; local rc=$?; [ $rc -le "$m" ] || fail "'$1 $2' failed (rc $rc): $(head -c 200 "$TMP/err")"; }
in_list() { local x; for x in "$@"; do [ "$x" = "$KEY" ] && return 0; done; return 1; }

cap "$TMP/hist" 0 git log --all -m -p --no-color --format='@@commit %h'
cap "$TMP/names" 0 git log --all -m --no-color --format='@@commit %h' --name-only --diff-filter=AM
cap "$TMP/emails" 0 git log --all --format='%ae%n%ce'

: >"$TMP/hits"; : >"$TMP/dropped"
# handle KIND VALUE FILE COMMIT
handle() {
  KEY="$1|$2"
  if in_list "${ALLOW_VALUE[@]}"; then echo "$1 $2" >>"$TMP/dropped"; return; fi
  h=$(printf %s "$2" | shasum -a 256 | cut -c1-64); KEY=$h
  if in_list "${ALLOW_SHA256[@]}"; then echo "$1 sha256:${h:0:12}… (anon key)" >>"$TMP/dropped"; return; fi
  KEY="$1|$3"
  if [ "$1" = service_role ] && in_list "${ALLOW_WORD[@]}"; then return; fi
  echo "HIT  [$1] $3 (${4})" >>"$TMP/hits"
}

for p in "${PATTERNS[@]}"; do
  kind=${p%%|*}; re=${p#*|}
  # tree
  cap "$TMP/tree" 1 git grep -I -n -E -e "$re"
  while IFS= read -r line; do
    [ -z "$line" ] && continue
    f=${line%%:*}; rest=${line#*:}; text=${rest#*:}
    while IFS= read -r v; do [ -n "$v" ] && handle "$kind" "$v" "$f" tree; done < <(grep -aoE -e "$re" <<<"$text")
  done <"$TMP/tree"
  # history (added and removed lines of every commit)
  cap "$TMP/hl" 1 grep -aE -e "^(@@commit |diff --git )|^[+-].*($re)" "$TMP/hist"
  commit=""; file=""
  while IFS= read -r line; do
    case $line in
      "@@commit "*) commit=${line#@@commit } ;;
      "diff --git "*) file=${line##* b/} ;;
      "+++"*|"---"*) ;;
      [+-]*) while IFS= read -r v; do [ -n "$v" ] && handle "$kind" "$v" "$file" "$commit"; done < <(grep -aoE -e "$re" <<<"${line:1}") ;;
    esac
  done <"$TMP/hl"
done

# files that must never have been committed (any commit, any branch)
commit=""
while IFS= read -r line; do
  case $line in
    "@@commit "*) commit=${line#@@commit } ;;
    "") ;;
    *) b=${line##*/}
       case $b in
         *.jks|*.keystore|*.p12|*.pfx|*.pem) echo "HIT  [key/keystore file] $line ($commit)" >>"$TMP/hits" ;;
         .env|.env.*) echo "HIT  [.env file] $line ($commit)" >>"$TMP/hits" ;;
         *.apk|*.aab) echo "HIT  [built app file] $line ($commit)" >>"$TMP/hits" ;;
         local.properties) echo "HIT  [local.properties committed] $line ($commit)" >>"$TMP/hits" ;;
       esac ;;
  esac
done <"$TMP/names"

# real-looking emails other than the author's
{ cat "$TMP/emails"; grep -aoE '[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}' "$TMP/hist"; } | tr 'A-Z' 'a-z' | sort -u \
  | grep -v -E "^${AUTHOR_EMAIL}\$|noreply|@example\.(com|org)\$|@localhost" | grep -v -E "$EMAIL_ALLOW" >"$TMP/em"
[ $? -le 1 ] || fail "email filter"

if [ -s "$TMP/dropped" ]; then
  echo "allowlisted by exact value (dropped):"; sort "$TMP/dropped" | uniq -c | sed 's/^/  /'
fi
n=0
if [ -s "$TMP/hits" ]; then sort -u "$TMP/hits"; n=$(sort -u "$TMP/hits" | wc -l | tr -d ' '); fi
if [ -s "$TMP/em" ]; then echo "EMAIL (review) other addresses in history:"; sed 's/^/       /' "$TMP/em"; n=$((n+1)); fi
if [ "$n" -gt 0 ]; then echo "scan-secrets: $n finding(s). Do not publish."; exit 1; fi
echo "scan-secrets: clean"
