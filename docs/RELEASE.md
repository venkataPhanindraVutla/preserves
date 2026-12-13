# Releasing an update

1. Bump `versionCode` (and `versionName` if you like) in `androidApp/build.gradle.kts`. It must be higher than the last release.
2. Build: `./gradlew :androidApp:assembleRelease`. The signed APK is `androidApp/build/outputs/apk/release/androidApp-release.apk` (an `androidApp-release-unsigned.apk` there means the keys were missing) (it needs the `RELEASE_*` keys in `local.properties`; see OWNER-SETUP.md).
3. Upload the APK somewhere friends can open by link (a GitHub release asset, Drive, anywhere with a direct download). Copy the link.
4. Tell the app a new version exists, in the Supabase SQL editor:

```sql
update app_version set version_code = 2, url = 'https://example.com/jar-2.apk' where id = 1;
```

Use your new `versionCode` and the real link. Friends see "A newer jar is ready" on their next launch and tap to download.
