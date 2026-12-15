#!/usr/bin/env bash
# Scans the working tree and the full git history for secrets. Prints kind, file and commit, never the value.
# Exits 1 on any hit. Placeholders are allowlisted below by kind + path.
set -uo pipefail
cd "$(git rev-parse --show-toplevel)"

AUTHOR_EMAIL="phanivutla2004@gmail.com"
# kind|regex (ERE)
PATTERNS=(
  "private key|-----BEGIN [A-Z ]*PRIVATE KEY-----"
  "service_role|service_role"
  "sb_secret_ key|sb_secret_[A-Za-z0-9_-]{8,}"
  "sbp_ access token|sbp_[A-Za-z0-9]{20,}"
  "GitHub token|(ghp_|gho_|ghs_|github_pat_)[A-Za-z0-9_]{20,}"
  "postgres URL with password|postgres(ql)?://[^:/@ ]+:[^@ ]+@"
  "password in URL|[a-z][a-z0-9+.-]*://[^/:@ ]+:[^/@ ]{3,}@[^/ ]+"
)
# kind|path (exact) of reviewed placeholders. Add entries only after checking them by hand.
ALLOW=(
  # the words "service_role" in prose / a comment, no key
  "service_role|docs/superpowers/plans/2026-12-15-r12-site-updates-open-source.md"
  "service_role|supabase/config.jsonc"
  # the local Supabase stack's default password ("postgres") on 127.0.0.1, and plan text describing the pattern
  "postgres URL with password|scripts/backup.sh"
  "postgres URL with password|scripts/cleanup-orphans.sh"
  "postgres URL with password|scripts/restore-check.sh"
  "postgres URL with password|docs/superpowers/plans/2026-12-15-r12-site-updates-open-source.md"
  "password in URL|scripts/backup.sh"
  "password in URL|scripts/cleanup-orphans.sh"
  "password in URL|scripts/restore-check.sh"
  "password in URL|docs/superpowers/plans/2026-12-15-r12-site-updates-open-source.md"
)
# Fake addresses from test fixtures, seeds and the Supabase config comment (reviewed by hand).
EMAIL_ALLOW='^(admin@email\.com|(alice|bob|cara|dan|eve|gus|seed-[abc])@test\.in|asha@gmail\.com|user@evil\.test|venkataphanindravutla\.github\.io@evil\.example)$'
# The scanner itself names the patterns.
SELF=':!scripts/scan-secrets.sh'

hits=0
allowed() { local k; for k in "${ALLOW[@]+"${ALLOW[@]}"}"; do [ "$k" = "$1|$2" ] && return 0; done; return 1; }
report() { echo "HIT  [$1] $2 ${3:+(commit $3)}"; hits=$((hits+1)); }

for p in "${PATTERNS[@]}"; do
  kind=${p%%|*}; re=${p#*|}
  while IFS= read -r f; do
    [ -z "$f" ] && continue
    if allowed "$kind" "$f"; then echo "ok   [$kind] $f (allowlisted)"; else report "$kind" "$f" "tree"; fi
  done < <(git grep -I -l -E -e "$re" -- . "$SELF" 2>/dev/null)
  commit=""
  while IFS= read -r line; do
    if [[ $line == commit\ * ]]; then commit=${line#commit }
    elif [ -n "$line" ]; then
      if allowed "$kind" "$line"; then echo "ok   [$kind] $line (allowlisted, history $commit)"; else report "$kind" "$line" "$commit"; fi
    fi
  done < <(git log --all -G"$re" --format='commit %h' --name-only -- . "$SELF" 2>/dev/null)
done

# keystores and local.properties ever committed (any commit, any branch)
while read -r c f; do
  [ -z "$f" ] && continue
  case "$f" in
    *.jks|*.keystore|*.p12|*.pfx) report "keystore file" "$f" "$c" ;;
    local.properties|*/local.properties) report "local.properties committed" "$f" "$c" ;;
  esac
done < <(git log --all --format='%h' --name-only --diff-filter=AM | awk 'NF==1 && length($1)>=7 && $1 ~ /^[0-9a-f]+$/ {c=$1; next} NF {print c, $0}')

# real-looking emails other than the author's (reported, but only counted as a hit if not allowed)
emails=$( { git log --all --format='%ae%n%ce'; git log --all -p --no-color | grep -aoE '[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}'; } \
  | tr 'A-Z' 'a-z' | sort -u | grep -v -E "^${AUTHOR_EMAIL}\$|noreply|@example\.(com|org)\$|@localhost" | grep -v -E "$EMAIL_ALLOW" || true)
if [ -n "$emails" ]; then echo "EMAIL (review) other addresses in history:"; echo "$emails" | sed 's/^/       /'; hits=$((hits+1)); fi

if [ "$hits" -gt 0 ]; then echo "scan-secrets: $hits finding(s). Do not publish."; exit 1; fi
echo "scan-secrets: clean"
