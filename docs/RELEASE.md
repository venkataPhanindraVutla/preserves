# Releasing an update

**Never ship a build with `JAR_START` set.** That is a check build (see R1-CHECK.md): it opens notes early and is meant for the staging project only. Before building for friends, make sure `local.properties` has no `JAR_START` (or an empty one) and the real project's `SUPABASE_URL` and `SUPABASE_ANON_KEY`. After installing, open the app: if any screen shows a "Check build" label at the top, do not share that APK.

1. Bump `versionCode` (and `versionName` if you like) in `androidApp/build.gradle.kts`. It must be higher than the last release.
2. Build: `./gradlew :androidApp:assembleRelease`. The signed APK is `androidApp/build/outputs/apk/release/androidApp-release.apk` (an `androidApp-release-unsigned.apk` there means the keys were missing) (it needs the `RELEASE_*` keys in `local.properties`; see OWNER-SETUP.md).
3. Upload the APK somewhere friends can open by link (a GitHub release asset, Drive, anywhere with a direct download). Copy the link.
4. Tell the app a new version exists, in the Supabase SQL editor:

```sql
update app_version set version_code = 2, url = 'https://example.com/jar-2.apk' where id = 1;
```

Use your new `versionCode` and the real link. Before uploading, install the APK once and check there is no "Check build" label. Friends see "A newer jar is ready" on their next launch and tap to download.
