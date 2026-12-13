# Owner setup

Things only you can do, in dashboards and a terminal. Do them once, in this order. Never commit keys: they all live in `local.properties`, which git ignores.

## 1. Supabase project

1. Create a free project at supabase.com. Note the project ref (in the URL) and, under Project Settings, API: the URL and the anon key.
2. In the repo root: `supabase login`, then `supabase link --project-ref <ref>`.
3. `supabase db push` applies every migration.

## 2. Email codes (custom SMTP)

Supabase's built-in email only reaches your own team, so friends need your own sender.

1. Create a free Resend account, verify a sending domain, make an API key.
2. Supabase dashboard, Authentication, SMTP Settings: turn on custom SMTP. Host `smtp.resend.com`, port `465`, user `resend`, password = the Resend API key, sender = an address on your verified domain.
3. Authentication, Providers, Email: make sure it is enabled, and set the OTP length to 6.
4. Authentication, Email Templates, Magic Link (and Confirm signup): put `{{ .Token }}` in the body so the email carries the 6-digit code, not a link. For example: `Your jar code is {{ .Token }}`.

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
3. That key is `MAPS_API_KEY`.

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

Task 13 fills this section in.
