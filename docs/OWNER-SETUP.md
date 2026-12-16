# Run your own Preserves

Everything you need to run Preserves with your own accounts: a Supabase project, email codes, Google sign-in and a signing key. Do these once, in this order. Never commit keys: they all live in `local.properties`, which git ignores.

## 1. Supabase project

1. Create a free project at supabase.com. Note the project ref (in the URL) and, under Project Settings, API: the URL and the anon key.
2. In the repo root: `supabase login`, then `supabase link --project-ref <ref>`.
3. `supabase db push --remote` applies every migration to the linked project (without `--remote` this CLI targets the local stack).

## 2. Email codes (custom SMTP)

Supabase's built-in email only reaches your own team, so friends need your own sender.

1. Create a free Resend account, verify a sending domain, make an API key.
2. Supabase dashboard, Authentication, SMTP Settings: turn on custom SMTP. Host `smtp.resend.com`, port `465`, user `resend`, password = the Resend API key, sender = an address on your verified domain.
3. Authentication, Providers, Email: make sure it is enabled, and set the OTP length to 8 (the app has 8 code boxes; change `CODE_LENGTH` in SignInModel.kt if you pick another length).
4. Authentication, Email Templates, Magic Link (and Confirm signup): put `{{ .Token }}` in the body so the email carries the 8-digit code, not a link. For example: `Your Preserves code is {{ .Token }}`. Sender name: `Preserves`.

## 3. Release keystore

Use an absolute path everywhere (Gradle does not expand `~`, and a relative path resolves against `androidApp/`). Below, `/Users/<you>/keys/jar-release.jks`.

1. Make it (pick your own passwords, keep them out of the repo):
   `mkdir -p /Users/<you>/keys && keytool -genkeypair -v -keystore /Users/<you>/keys/jar-release.jks -alias jar -keyalg RSA -keysize 2048 -validity 10000`
2. **Back the `.jks` file and its passwords up outside the repo** (password manager plus an offline copy). If you lose it, friends cannot update the app; they would have to uninstall and lose local data.
3. Print the release SHA-1: `keytool -list -v -keystore /Users/<you>/keys/jar-release.jks -alias jar` (the `SHA1:` line).
4. Print the debug SHA-1: `./gradlew :androidApp:signingReport` (the `debug` variant's `SHA1:` line).

## 4. Google sign-in

1. You need both SHA-1s from step 3.
2. Google Cloud Console, APIs and Services, OAuth consent screen: create it, add friends as test users (or publish).
3. Credentials, Create OAuth client ID, type Web application. Copy its client ID: this is `GOOGLE_WEB_CLIENT_ID`.
4. Create two more clients, type Android, package `app.jar`: one with the debug SHA-1, one with the release SHA-1.
5. Supabase, Authentication, Providers, Google: turn on, paste the web client ID and secret.

## 5. Maps key

1. Google Cloud Console, enable "Maps SDK for Android".
2. Credentials, Create API key. Restrict it: Application restriction = Android apps; add package `app.jar` with the debug SHA-1, and again with the release SHA-1. API restriction = Maps SDK for Android.
3. That key is `MAPS_API_KEY`. Optional: without it the app still works, but the Places map shows no streets (the pin and "Use my location" still set the spot).

## 6. local.properties

Add these keys to `local.properties` in the repo root (names only here; you fill in the values):

- `SUPABASE_URL`
- `SUPABASE_ANON_KEY`
- `GOOGLE_WEB_CLIENT_ID`
- `MAPS_API_KEY`
- `RELEASE_STORE_FILE` (absolute path to the `.jks`, e.g. `/Users/<you>/keys/jar-release.jks`; not `~`, not relative)
- `RELEASE_STORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

Without all four `RELEASE_*` keys, the release build still works but the APK is unsigned and cannot be installed.

## Nightly backup

A GitHub Actions job (in the private backup repo) runs every day at 21:00 UTC. It dumps the database every night, and copies the `photos` and `voice` buckets only on Sundays (UTC). Each artifact is kept for 7 days. Running it also keeps the free Supabase project awake. Live sign-in tokens (`auth.refresh_tokens`, `auth.sessions`, `auth.one_time_tokens`) are left out of the dump, so after a restore everyone signs in again.

After uploading, it removes storage folders that belong to deleted accounts: at most 3 folders a run (the rest wait for the next night, and the log lists them). It refuses to delete anything, and the run fails, if `profiles` is empty or if orphans are over half of all owner folders. Either of those means the database read went wrong, not that half your friends deleted their accounts.

To copy the buckets on another day, run the workflow by hand and tick "Also copy the photo and voice buckets".

### Why weekly media: the free-plan arithmetic

Check the current plan limits on github.com and supabase.com; the numbers below are the ones at the time of writing.

- GitHub Free, private repository: about 500 MB of Actions artifact storage. With 7-day retention, at most 7 artifacts exist at once: 6 database-only ones (small, well under 1 MB each at first) and 1 with the buckets. So the bucket copy must stay under roughly 450 MB.
- Supabase Free: about 5 GB of egress a month. A bucket copy downloads every file. Weekly means about 4 to 5 copies a month, so the buckets must stay under roughly 1 GB to leave room for the app itself. Daily copies would allow only about 150 MB.
- Rough size: a photo is at most 5 MB (usually much less after the app scales it), a voice note at most 3 MB. Ten friends dropping one photo a week at 1 MB each add about 40 MB a month.
- When the bucket copy nears either limit (the run log prints the backup size), move to a paid plan or copy media less often.

Restoring needs two artifacts: the newest one for the database, and the newest Sunday one for the files.

The backup artifact is **not encrypted**: it holds every friend's notes and media, readable by anyone with access to the repository. So the backup runs in a separate **private** repository, never in this public one, and its workflow refuses to run if that repository is public. The workflow file and the setup steps are in `ops/backup-repo/` (see its README): create a private repo `preserves-backup` and add the three secrets there (`SUPABASE_DB_URL`, `SUPABASE_ACCESS_TOKEN`, `SUPABASE_PROJECT_REF`). Order: create the private repo and its secrets first, then make `preserves` public (after the pre-public checklist in `docs/RELEASE.md`), then run the backup once by hand. The backup repo's token cannot check out `preserves` while it is private. Merging removes the backup from the app repo, so keep the gap between merge and go-live short: the nightly run is also what keeps the free Supabase project awake, and it pauses after about 7 idle days.

After a green first run:

1. Download the `jar-backup-<date>` artifact from that run and unzip it to get the `.tar.gz`.
2. Start the local stack (`supabase start`) and run `scripts/restore-check.sh path/to/jar-backup-<date>.tar.gz`. It wipes the local stack's data, restores the backup into it and prints row counts (notes, circles, jars, jar_members, profiles) and the object count per bucket. Compare them with the dashboard. A backup made before the names migration (`20261219000000`) needs the steps in "Restoring an older backup" below.

To try the scripts without the hosted project: `supabase start`, load `supabase/seed-check.sql`, run `BACKUP_STORAGE=yes scripts/backup.sh --local`, then `scripts/restore-check.sh` on the result. Without `BACKUP_STORAGE=yes` a weekday run holds the database only, and restore-check reports the media as missing.

### Restoring into a new hosted project

The tarball holds `data.sql` (public and auth data), the `storage/` files, and `roles.sql` and `schema.sql` for reference only (they will not load into a project that already has Supabase's managed schemas). The restore path is:

1. Create a new Supabase project and note its database URL and project ref.
2. `supabase link --project-ref <ref>` then `supabase db push --remote` to apply the migrations.
3. Empty the seeded rows: `psql "<db url>" -f supabase/restore-wipe.sql`.
   **Only on the brand-new project you created in step 1, never the live one; this deletes every row.**
4. Load the data with triggers off (the signup trigger would otherwise insert profiles that `data.sql` already contains):
   `{ echo "set session_replication_role = replica;"; cat data.sql; echo "reset session_replication_role;"; } | psql "<db url>"`
5. Upload the files from the newest Sunday backup with `supabase storage cp --experimental --remote=<ref> -r storage/photos/. ss:///photos`, and the same for `voice`. Notes written after that Sunday keep their text but lose their media.

`scripts/restore-check.sh` does exactly this against the local stack.

### Restoring an older backup

A backup made before `20261219000000_names.sql` was applied to the live project does not load into today's tables. Its "just me" jars still belong to a group, so the load stops with an error. Build the tables as they were, load the backup, then apply the rest: the last step turns the old jars into today's.

On the local stack:

1. `supabase db reset --local --version 20261218000000`
2. `scripts/restore-check.sh path/to/jar-backup-<date>.tar.gz`
3. `supabase migration up --local`

Into a new hosted project, follow the steps above with two changes:

- Step 2: after linking, do not push from this folder yet. Copy `supabase/` to an empty folder outside the repo, delete every file in the copy's `migrations/` whose number is higher than `20261218000000`, and push the copy: `supabase --workdir <that folder> db push --remote=<ref>`.
- After step 5: run `supabase db push --remote=<ref>` from this repo. It applies the newer migrations to the loaded data. Then delete the copy.

Both were tried on the local stack on 16 December 2026 with a small test backup; the hosted one has not been run against a real hosted project.

## Forking: owner-specific constants

A fork must change these (find them with `grep -rn venkataphanindravutla -i .`):

- `RELEASES` in `shared/src/commonMain/kotlin/app/jar/app/UpdateCheck.kt`: the GitHub releases API URL.
- `INVITE_BASE` and `HOST` in `shared/src/commonMain/kotlin/app/jar/jar/Invite.kt`: the invite page URL and the host the app accepts links from.
- `INSTALL_PAGE` in `androidApp/src/main/kotlin/app/jar/MainActivity.kt`: the website's install page.
- `REPO` and `RELEASE_CERT_SHA256` in `scripts/release.sh`: your repo and your own release certificate.
- The site's URLs in `site/`: `og:url` in each page, the download and Code links, and the `/preserves/` paths in `404.html`.
- The backup workflow's `repository:` checkout in `ops/backup-repo/.github/workflows/backup.yml`.
