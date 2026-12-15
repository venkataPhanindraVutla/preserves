# Preserves

**Write it now. Read it together later.**

Drop a note into a jar you share with a few friends whenever something is worth keeping: a worry, a song, a place, a thing you didn't say out loud. Nobody can read it yet. On 30 June and 31 December at 8 pm, the jar opens and you all read it together.

Most of what we tell friends scrolls away in a chat. A jar slows that down: you write when it happens, then you wait. No feed, no likes, no strangers, only the people you invited.

## Get it

- **Android 8 or later:** [download the latest APK](https://github.com/venkataPhanindraVutla/preserves/releases/latest/download/preserves.apk). Android will ask you to allow installing from your browser once. After that the app updates itself.
- **The website:** [venkataphanindravutla.github.io/preserves](https://venkataphanindravutla.github.io/preserves/) explains how it works and how to install.
- iPhone isn't supported yet.

## Build it

Kotlin Multiplatform (Compose) app, Android first, with a Supabase backend. You need JDK 21 and the Android SDK.

```sh
cp local.properties.example local.properties   # git-ignored; fill it in
./gradlew :androidApp:assembleDebug
```

`local.properties` holds `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `GOOGLE_WEB_CLIENT_ID`, `MAPS_API_KEY` and `sdk.dir`. Run the checks with:

```sh
./gradlew :androidApp:testDebugUnitTest :shared:allTests -x :shared:iosSimulatorArm64Test :shared:compileKotlinIosSimulatorArm64 :androidApp:lintDebug
```

## Run your own

Preserves needs a backend. [`docs/OWNER-SETUP.md`](docs/OWNER-SETUP.md) walks through your own Supabase project, email codes, Google sign-in and a signing key. Migrations are in [`supabase/`](supabase), the website in [`site/`](site), and releases are described in [`docs/RELEASE.md`](docs/RELEASE.md).

## Contributing and security

See [`CONTRIBUTING.md`](CONTRIBUTING.md). To report a vulnerability, read [`SECURITY.md`](SECURITY.md).

## License

[MIT](LICENSE) © 2026 Venkat
