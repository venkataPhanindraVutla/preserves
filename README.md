# Emoria

**Every feeling deserves to be cherished.**

A little home for everything this year meant. Put a memory in a jar whenever something is worth keeping: a few words, a photo, a voice, a song, a place. A jar can be just for you, for two, or for a group of friends. After a day a memory is sealed, even from you. On 31 December at 8 pm, Indian time, the jars open and you read them together.

No feed, no likes, no streaks, only the people you invited. What you've opened stays yours to read, year by year.

Emoria was called Preserves until version 1.2.0, so the repository, the links and the app's file still carry that name.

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

Emoria needs a backend. [`docs/OWNER-SETUP.md`](docs/OWNER-SETUP.md) walks through your own Supabase project, email codes, Google sign-in and a signing key. Migrations are in [`supabase/`](supabase), the website in [`site/`](site), and releases are described in [`docs/RELEASE.md`](docs/RELEASE.md).

## Contributing and security

See [`CONTRIBUTING.md`](CONTRIBUTING.md). To report a vulnerability, read [`SECURITY.md`](SECURITY.md).

## License

[MIT](LICENSE) © 2026 Venkat
