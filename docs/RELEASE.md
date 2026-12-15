# Releasing an update

Friends get updates from GitHub Releases: the app checks the latest release, and the website's Download button points at `https://github.com/venkataPhanindraVutla/preserves/releases/latest/download/preserves.apk`. A release is a tag `vX.Y.Z` with one asset named exactly `preserves.apk`.

The version lives in `gradle.properties` as `appVersion=MAJOR.MINOR.PATCH` (each 0 to 99). The version code is `MAJOR*10000 + MINOR*100 + PATCH`, so 1.1.0 is 10100. Releases must be signed with the same key every time, or phones can't update in place.

## Release

On your Mac, with the keys in `local.properties` (`RELEASE_*`, see [OWNER-SETUP.md](OWNER-SETUP.md)), the Supabase CLI logged in and linked, and `gh` logged in:

```sh
scripts/release.sh 1.2.0 --dry-run   # try it first: builds and verifies, publishes nothing
scripts/release.sh 1.2.0
```

It checks that you are on `main` with a clean tree, that the version is above the latest tag, that `local.properties` has no `JAR_START` (a check build must never ship) and has all `RELEASE_*` keys, and that `supabase migration list --remote` shows nothing pending (push migrations first). Then it sets `appVersion`, runs the tests, lint and release build, checks with `apksigner` that the APK's certificate SHA-256 is the release key, and copies the APK to `build/release/preserves.apk`.

A real run then opens your editor for the release notes, commits `release: X.Y.Z`, tags `vX.Y.Z`, pushes `main` and the tag, and runs `gh release create`. Afterwards, install the APK once and check no screen shows a "Check build" label.

## The release key

Release certificate SHA-256 (public by nature):

`1F:9E:B0:6D:7F:D6:66:53:9D:E4:34:1E:2B:F3:DF:5C:C2:6B:28:37:AD:38:A5:47:CC:B4:72:19:D2:3E:BF:A9`

If the script reports a different certificate, stop: do not publish.

## Before making the repository public

Run `scripts/scan-secrets.sh`. It scans the tree and the full git history and must say "clean" (exit 0).

Then:

1. Delete old backups from the public repo. Backups used to run here, and their artifacts hold friends' notes unencrypted:
   ```sh
   gh run list -R venkataPhanindraVutla/preserves --workflow backup.yml --limit 200 --json databaseId --jq '.[].databaseId' | xargs -I{} gh run delete {} -R venkataPhanindraVutla/preserves
   gh api repos/venkataPhanindraVutla/preserves/actions/artifacts --paginate --jq '.artifacts[].id' | xargs -I{} gh api -X DELETE repos/venkataPhanindraVutla/preserves/actions/artifacts/{}
   gh api repos/venkataPhanindraVutla/preserves/actions/artifacts --jq .total_count   # must print 0
   gh secret list -R venkataPhanindraVutla/preserves   # SUPABASE_DB_URL, SUPABASE_ACCESS_TOKEN, SUPABASE_PROJECT_REF must NOT be listed; delete any with gh secret delete
   ```
2. Right after the repo goes public (GitHub offers it only on public repos), turn on private vulnerability reporting: `gh api -X PUT repos/venkataPhanindraVutla/preserves/private-vulnerability-reporting`. `SECURITY.md` tells people to use it.

## One-time R1 step at go-live

Phones on the R1 build still read the old `app_version` row. Once, at go-live, the owner sets it on prod: `url` = `https://venkataphanindravutla.github.io/preserves/install.html` and `version_code` = 10100, so those phones are pointed at the site.
