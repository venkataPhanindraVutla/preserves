# Preserves

Friends drop sealed weekly notes into shared jars that open twice a year. Kotlin Multiplatform (Compose) app, Android first, Supabase backend.

## Build

```sh
./gradlew :androidApp:assembleDebug
```

Copy `local.properties.example` into `local.properties` (gitignored) and fill in `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `GOOGLE_WEB_CLIENT_ID` and `MAPS_API_KEY`; add `sdk.dir` for your Android SDK. They are read into `BuildConfig` at build time.

Design spec and release plan live in [`docs/`](./docs). Supabase config and migrations live in [`supabase/`](./supabase).
