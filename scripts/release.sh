#!/usr/bin/env bash
# Build, verify and publish a release: scripts/release.sh VERSION [--dry-run]
# --dry-run does everything up to the signed, verified APK, then stops and prints what it would do.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

REPO="venkataPhanindraVutla/preserves"
# Public by nature. The app on the owner's phone is signed with this key, so updates install in place.
RELEASE_CERT_SHA256="1F:9E:B0:6D:7F:D6:66:53:9D:E4:34:1E:2B:F3:DF:5C:C2:6B:28:37:AD:38:A5:47:CC:B4:72:19:D2:3E:BF:A9"

VERSION="${1:-}"; DRY=0
[ "${2:-}" = "--dry-run" ] && DRY=1
[ -n "$VERSION" ] && { [ $# -eq 1 ] || [ $# -eq 2 -a $DRY -eq 1 ]; } || { echo "usage: scripts/release.sh VERSION [--dry-run]" >&2; exit 2; }

die() { echo "STOP: $*" >&2; exit 1; }
# In a dry run, "where you are" problems are warnings so the rest can still be exercised; a real run stops.
soft() { if [ $DRY -eq 1 ]; then echo "WARN (a real release would stop here): $*"; else die "$*"; fi; }
step() { echo; echo "== $*"; }
# Reads a key like Java Properties.load does: leading spaces, "=" or ":" or space as separator, last duplicate wins.
prop() { sed -nE "s/^[[:space:]]*$1([[:space:]]*[=:][[:space:]]*|[[:space:]]+)//p" local.properties 2>/dev/null | tail -1; }

step "Preflight (before any side effect)"
command -v gh >/dev/null || soft "gh CLI is not installed"
gh auth status >/dev/null 2>&1 || soft "gh is not logged in (run 'gh auth login')"
if git fetch origin main --tags --quiet 2>/dev/null; then
  # Rule: origin/main must be an ancestor of HEAD (HEAD equals it or is a fast-forward of it), so the push cannot be rejected or lose commits.
  git merge-base --is-ancestor origin/main HEAD || soft "HEAD is not origin/main or a fast-forward of it; pull or rebase first"
  [ -z "$(git ls-remote --tags origin "refs/tags/v$VERSION" 2>/dev/null)" ] || soft "tag v$VERSION already exists on origin"
else
  soft "could not fetch origin (network or auth)"
fi

step "Version"
[[ $VERSION =~ ^([0-9]{1,2})\.([0-9]{1,2})\.([0-9]{1,2})$ ]] || die "VERSION must be MAJOR.MINOR.PATCH, each 0-99 (got '$VERSION')"
CODE=$(( 10#${BASH_REMATCH[1]} * 10000 + 10#${BASH_REMATCH[2]} * 100 + 10#${BASH_REMATCH[3]} ))
LAST=$(git tag --list 'v*' | sed 's/^v//' | sort -t. -k1,1n -k2,2n -k3,3n | tail -1)
if [ -n "$LAST" ]; then
  [ "$(printf '%s\n%s\n' "$LAST" "$VERSION" | sort -t. -k1,1n -k2,2n -k3,3n | tail -1)" = "$VERSION" ] && [ "$LAST" != "$VERSION" ] \
    || die "$VERSION is not above the latest tag v$LAST"
fi
echo "version $VERSION, versionCode $CODE, latest tag: ${LAST:+v$LAST}${LAST:-none}"

step "Repository state"
[ "$(git branch --show-current)" = main ] || soft "not on main (on '$(git branch --show-current)')"
[ -z "$(git status --porcelain)" ] || soft "working tree is not clean"

step "local.properties"
[ -f local.properties ] || die "local.properties is missing"
[ -z "$(prop JAR_START)" ] || die "local.properties has JAR_START set: that is a check build, never ship it"
for k in RELEASE_STORE_FILE RELEASE_STORE_PASSWORD RELEASE_KEY_ALIAS RELEASE_KEY_PASSWORD SUPABASE_URL SUPABASE_ANON_KEY; do
  [ -n "$(prop $k)" ] || die "local.properties is missing $k"
done
echo "no JAR_START; release signing and Supabase keys present"

step "Database migrations"
command -v supabase >/dev/null || die "supabase CLI not installed"
MIG=$(supabase migration list --remote 2>&1) || die "supabase CLI is not linked or not logged in (run 'supabase login' and 'supabase link'):
$MIG"
grep -q '"local":"' <<<"$MIG" || die "unexpected migration list output (first lines):
$(printf '%s\n' "$MIG" | head -5 | cut -c1-200)"
# The CLI prints JSON when piped: a migration with a local version and an empty remote is pending.
PENDING=$(printf '%s\n' "$MIG" | grep -oE '"local":"[0-9]+","remote":""' | grep -oE '[0-9]{6,}' || true)
[ -z "$PENDING" ] || die "migration pending on the hosted project, push it first (supabase db push --remote): $(echo $PENDING)"
echo "no pending migrations"

step "Build"
[ -n "${JAVA_HOME:-}" ] || export JAVA_HOME=$(ls -d ~/Library/Java/jdk-21*/Contents/Home 2>/dev/null | head -1)
OLD=$(grep -E '^appVersion=' gradle.properties | cut -d= -f2)
restore() { [ $DRY -eq 1 ] && sed -i.bak "s/^appVersion=.*/appVersion=$OLD/" gradle.properties && rm -f gradle.properties.bak; true; }
trap restore EXIT
sed -i.bak "s/^appVersion=.*/appVersion=$VERSION/" gradle.properties && rm -f gradle.properties.bak
rm -f androidApp/build/outputs/apk/release/androidApp-release.apk # a stale APK must never ship
./gradlew :androidApp:testDebugUnitTest :shared:allTests -x :shared:iosSimulatorArm64Test :shared:compileKotlinIosSimulatorArm64 :androidApp:lintDebug :androidApp:assembleRelease
BC=$(find androidApp/build/generated/source/buildConfig/release -name BuildConfig.java 2>/dev/null | head -1)
[ -n "$BC" ] || die "generated release BuildConfig not found"
grep -qE 'JAR_START = ""' "$BC" || die "the release build has a JAR_START baked in (check build): refusing"
echo "release BuildConfig has JAR_START empty"
APK=androidApp/build/outputs/apk/release/androidApp-release.apk
[ -f "$APK" ] || die "no signed APK at $APK (unsigned build? check RELEASE_* keys)"

step "Certificate"
SDK=$(prop sdk.dir); SDK=${SDK:-${ANDROID_HOME:-}}
APKSIGNER=$(ls -d "$SDK"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1 || true)
[ -n "$APKSIGNER" ] || die "apksigner not found (set sdk.dir in local.properties or ANDROID_HOME)"
GOT=$("$APKSIGNER" verify --print-certs "$APK" | awk -F': ' '/certificate SHA-256 digest/ {print $NF; exit}' | tr 'a-f' 'A-F' | sed 's/../&:/g; s/:$//')
[ "$GOT" = "$RELEASE_CERT_SHA256" ] || die "APK certificate is not the release key (got ${GOT:-nothing})"
echo "APK is signed with the release certificate"

mkdir -p build/release && cp "$APK" build/release/preserves.apk
echo "copied to build/release/preserves.apk ($(du -h build/release/preserves.apk | cut -f1))"

if [ $DRY -eq 1 ]; then
  step "Dry run: stopping here"
  echo "gradle.properties restored to appVersion=$OLD. A real run would:"
  echo "  1. ask you to write release notes, then commit 'release: $VERSION'"
  echo "  2. git tag v$VERSION; git push origin main v$VERSION"
  echo "  3. gh release create v$VERSION build/release/preserves.apk --title 'Preserves $VERSION' --notes-file <notes>"
  exit 0
fi

step "Release notes"
NOTES=$(mktemp -t preserves-notes); : > "$NOTES"
${EDITOR:-vi} "$NOTES"
[ -s "$NOTES" ] || die "release notes are empty"
git add gradle.properties
# The version may already be $VERSION in gradle.properties (e.g. the first release): commit only if something changed.
git diff --cached --quiet || git commit -m "release: $VERSION"
git tag "v$VERSION"
git push origin main "v$VERSION"
gh release create "v$VERSION" build/release/preserves.apk --repo "$REPO" --title "Preserves $VERSION" --notes-file "$NOTES" || {
  echo "The tag is pushed but the release was not created. Re-run:" >&2
  echo "  gh release create v$VERSION build/release/preserves.apk --repo $REPO --title 'Preserves $VERSION' --notes-file $NOTES" >&2
  exit 1; }
echo "Released v$VERSION: https://github.com/$REPO/releases/tag/v$VERSION"
