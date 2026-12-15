# R1.2 Website, In-App Updates and Open Source Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Friends get Preserves from one website, it updates itself with one tap from GitHub Releases, and the repo goes public as MIT open source.

**Architecture:**
- **Releases:** GitHub Releases are the single source of new versions. The app reads `releases/latest` over HTTPS and installs the APK through Android's PackageInstaller.
- **Website:** a static site in `site/`, hand-written HTML/CSS in the app's Mid-Century Glass look, deployed to GitHub Pages at `/preserves/`.
- **Invite links:** they move under that path.
- **Owner-gated steps:** going public, the backup move, the database push and the releases come last.

**Tech Stack:** Kotlin 2.5 / Compose Multiplatform 1.13, Ktor 3.5.1 (already a dependency), Android PackageInstaller, plain HTML/CSS with a few lines of inline JS on the invite page, GitHub Actions Pages, bash + `gh`.

**Spec:** `docs/superpowers/specs/2026-12-15-site-updates-open-source-design.md`. The mockups are on the design canvas https://claude.ai/artifact/Xxwz2M7Te4A6uP7SCSwo3e as `W-Landing`, `W-LandingPhone` and `W-Invite`. Task 4 copies them into `docs/design/canvas/`.

## Global Constraints

- **Repo:** `venkataPhanindraVutla/preserves`.
- **Site:** `https://venkataphanindravutla.github.io/preserves/`.
- **Latest APK:** `https://github.com/venkataPhanindraVutla/preserves/releases/latest/download/preserves.apk`.
- **Releases API:** `https://api.github.com/repos/venkataPhanindraVutla/preserves/releases/latest`.
- **Version:** `versionName` is `MAJOR.MINOR.PATCH`; `versionCode = MAJOR*10000 + MINOR*100 + PATCH`; tag `v<versionName>`; the asset is named exactly `preserves.apk`. The first public release is `1.1.0` (10100).
- **Release cert SHA-256:** `1F:9E:B0:6D:7F:D6:66:53:9D:E4:34:1E:2B:F3:DF:5C:C2:6B:28:37:AD:38:A5:47:CC:B4:72:19:D2:3E:BF:A9`.
- **Invite links:**
  - Duo: `https://venkataphanindravutla.github.io/preserves/p/?j=CODE&from=…&kind=…`.
  - Circle: `https://venkataphanindravutla.github.io/preserves/p/?c=CODE&from=…&name=…`.
  - `app.jar://duo/CODE` and `app.jar://join/CODE` keep parsing.
  - The R1.1 `/p/j/CODE` form was never released, so it is dropped.
- **Update check:**
  - It runs at launch and on resume, at most once every 6 hours.
  - It is never an error: any failure means no banner.
  - The banner copy is "Preserves {versionName} is ready" with an "Update" action.
- **Update install:**
  - The APK is downloaded into app cache, then handed to PackageInstaller; Android asks the person to confirm.
  - Before sending someone to "Install unknown apps" for the first time, the app explains it in one sentence: "To update itself, Preserves needs your OK to install apps. Android will ask once."
  - On failure: "Couldn't update. Download it from the website instead." with a link to `…/preserves/install.html`.
- **Website look:** exactly the app's: cream `#F1E8D6`, ink `#2B2420`, muted `#5E5249`, teal `#2F7F7A`, mustard `#E3A83B`, terracotta `#D9643A`, label red `#B5492A`; sun / boomerang / arch shapes behind frosted glass panes using the app's glass recipe; Jost plus one Instrument Serif italic word per heading; 12 px caps labels with +0.22em tracking; ink pill buttons 58 px tall; the jar art as static SVG. No photos, no app screenshots, no analytics, no cookies, no external JS.
- **Fonts:** Jost and Instrument Serif load from Google Fonts with system fallbacks, the same as the app canvas. They are the only third-party request on the site.
- **Code values:** any value read from a URL reaches the page only through `textContent`. An invite code must match `^[A-Z0-9]{4,12}$` after `cleanCode` rules, otherwise the page shows "This invite link looks broken. Ask your friend to send it again."
- **Process:**
  - No TypeScript, Dart, Node or a build step.
  - No AI attribution in commits.
  - Stage files by name, never `git add -A` or `.`.
  - Secrets live only in git-ignored `local.properties`; the keystore never leaves the Mac.
- **JDK and checks:**
  - JDK: `export JAVA_HOME=$(ls -d ~/Library/Java/jdk-21*/Contents/Home)`.
  - App check: `./gradlew :androidApp:testDebugUnitTest :shared:allTests -x :shared:iosSimulatorArm64Test :shared:compileKotlinIosSimulatorArm64 :androidApp:lintDebug :androidApp:assembleRelease`.
- **Never, from any implementer:** adb, connected tests, the hosted Supabase project, pushing, changing repo visibility, enabling Pages, publishing releases. Those are Task 6 and owner-gated.

## Review Focus

1. **The releases API is unreachable or rate-limited** (offline, HTTP 403/429, bad JSON). Expected: no banner, no crash, the next check after 6 hours. Pinned by Task 1 `UpdateCheckTest.failuresGiveNoRelease`.
2. **A release with no `preserves.apk` asset, a draft or prerelease, or a tag like `v1.2` or `latest`.** Expected: ignored, no banner. Pinned by Task 1 `UpdateCheckTest.ignoresBadReleases`.
3. **The person declines "Install unknown apps", or the install fails** (different signature, low storage, cancelled). Expected: the banner returns to "ready", with a one-line failure and the website link; never a loop of prompts. Pinned by Task 2 `UpdateFlowTest`.
4. **An invite page opened with hostile or garbage query values** (`?j=<script>`, overlong `from`, both `j` and `c`, neither). Expected: no markup injected, and the broken-link message. Pinned by Task 4's browser check list.
5. **An `app.jar://` link sent before this release, and a new https link tapped on a phone with the app installed.** Expected: the old link opens the join flow; the new one opens the invite page, whose Open in Preserves button opens the same join flow. Pinned by Task 3 `InviteTest`.

---

### Task 1: Versions and the GitHub release check (shared)

**Files:**
- Modify: `androidApp/build.gradle.kts` (versionName from `gradle.properties`, versionCode computed).
- Modify: `gradle.properties` (add `appVersion=1.1.0`).
- Rewrite: `shared/src/commonMain/kotlin/app/jar/app/UpdateCheck.kt`.
- Modify: `shared/src/commonMain/kotlin/app/jar/backend/Supabase.kt` (Backend wiring).
- Test: `shared/src/commonTest/kotlin/app/jar/app/UpdateCheckTest.kt` (uses `ktor-client-mock`, `MapStore`, `FakeClock`).

**Interfaces:**
- Produces:
  - `fun versionCodeOf(name: String): Int?`: `"1.1.0"` → 10100, `"v1.2.3"` → 10203; null for anything else, and for any part above 99.
  - `data class Release(val versionName: String, val versionCode: Int, val apkUrl: String)`.
  - `class UpdateCheck(http: HttpClient, store: KeyValueStore, clock: Clock)` with:
    - `suspend fun latest(force: Boolean = false): Release?`;
    - it caches the last answer, and the last check time in `store` under `update.checkedAt`;
    - it returns the cached answer if checked within 6 hours.
  - `Backend.updates: UpdateCheck`.
  - `BuildConfig.VERSION_CODE` follows the formula.
- The Supabase `app_version` read is removed from the app; the table stays.

- [ ] **Step 1: Write the failing tests** in `UpdateCheckTest`:
  - `versionCodes`: `versionCodeOf("1.1.0") == 10100`, `("v1.2.3") == 10203`, `("1.2") == null`, `("latest") == null`, `("1.100.0") == null`.
  - `readsLatestRelease`: given the mock answer for `GET …/releases/latest` with `{"tag_name":"v1.2.0","draft":false,"prerelease":false,"assets":[{"name":"preserves.apk","browser_download_url":"https://github.com/…/preserves.apk"}]}`, `latest()` returns `Release("1.2.0", 10200, "https://github.com/…/preserves.apk")`. The request carries `Accept: application/vnd.github+json` and a `User-Agent` starting `Preserves/`.
  - `ignoresBadReleases`: a missing asset, `draft:true`, `prerelease:true` and tag `"v1.2"` each give null.
  - `failuresGiveNoRelease`: a 403, a 500, a body that isn't JSON and a thrown IOException each give null, with no exception.
  - `checksAtMostEvery6Hours`: two calls 1 hour apart make one request; at 6 h + 1 s, a second request; `force = true` always requests.
- [ ] **Step 2: Run** `./gradlew :shared:allTests -x :shared:iosSimulatorArm64Test --tests '*UpdateCheckTest*'`. Expected: FAIL (unresolved `versionCodeOf`, `Release`).
- [ ] **Step 3: Implement.**
  - Use the HttpClient the backend already builds, or a plain `HttpClient()` with the platform engine.
  - Decode with kotlinx.serialization, `ignoreUnknownKeys`.
  - Gradle reads `appVersion`, fails the build if it doesn't match `^\d{1,2}\.\d{1,2}\.\d{1,2}$`, and sets `versionCode` by the formula.
- [ ] **Step 4: Run** the focused tests, then the full app check. Expected: PASS.
- [ ] **Step 5: Commit** `feat: versions from appVersion; update check reads GitHub releases`.

### Task 2: One-tap in-app update (Android)

**Files:**
- Create: `androidApp/src/main/kotlin/app/jar/update/ApkInstaller.kt`:
  - download with progress into `cacheDir/updates/`;
  - a PackageInstaller session;
  - a `BroadcastReceiver` for the result.
- Create: `androidApp/src/main/kotlin/app/jar/update/UpdateFlow.kt`: the state machine, so it can be tested without Android install APIs.
- Modify: `androidApp/src/main/kotlin/app/jar/ui/UpdateBanner.kt` to show these states.
- Modify: `androidApp/src/main/kotlin/app/jar/MainActivity.kt`:
  - check at launch and on `ON_RESUME`;
  - drop `openLink(latest.url)`.
- Modify: `androidApp/src/main/AndroidManifest.xml`: `REQUEST_INSTALL_PACKAGES`, plus the receiver (not exported).
- Modify: `androidApp/src/main/res/values/strings.xml` with the Global Constraints copy.
- Test: `androidApp/src/test/kotlin/app/jar/update/UpdateFlowTest.kt` and `androidApp/src/test/kotlin/app/jar/ui/UpdateBannerTest.kt` (Robolectric).

**Interfaces:**
- Consumes: `UpdateCheck.latest()`, `Release`, `BuildConfig.VERSION_CODE`.
- Produces:
  - `sealed interface UpdateState { Idle; Ready(release); NeedsPermission(release); Downloading(release, percent: Int); Installing(release); Failed(release) }`.
  - `class UpdateFlow(check, installer: Installer, current: Int)` with `state: StateFlow<UpdateState>`, `refresh()`, `update()`, `permissionResult(granted)`, `installResult(ok)`.
  - `interface Installer { fun canInstall(): Boolean; suspend fun download(url, onProgress): File; fun install(file) }`. `ApkInstaller` implements it.

- [ ] **Step 1: Write the failing tests.**
  - `UpdateFlowTest` with a fake `Installer`:
    - `refresh` with a newer release → `Ready`; same or older → `Idle`.
    - `update` when `canInstall()` is false → `NeedsPermission`.
    - `permissionResult(false)` → `Ready`, and `update()` asks again only on a new tap: no prompt loop.
    - `permissionResult(true)` → `Downloading` → `Installing`.
    - A download that throws → `Failed`.
    - `installResult(false)` → `Failed`.
    - `installResult(true)` keeps `Installing`, because Android restarts the app.
  - `UpdateBannerTest`:
    - `Ready` shows "Preserves 1.2.0 is ready" and an "Update" button.
    - `NeedsPermission` shows the explanation and "Continue".
    - `Downloading` shows the percent.
    - `Failed` shows the failure line with the website link.
    - Dismiss hides it until the next launch.
- [ ] **Step 2: Run** `./gradlew :androidApp:testDebugUnitTest --tests '*Update*'`. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - `ApkInstaller`:
    - `canRequestPackageInstalls()`;
    - "Continue" opens `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` with `package:app.jar`, and the flow re-checks on resume;
    - Ktor GET streamed to a file, deleting the old files in `cacheDir/updates/` first;
    - `PackageInstaller.SessionParams(MODE_FULL_INSTALL)`;
    - the commit uses a `PendingIntent` to the receiver;
    - on `STATUS_PENDING_USER_ACTION`, start the confirmation intent;
    - other statuses become `installResult(false)`.
  - Don't weaken signature checks: Android refuses a mismatch, and the flow shows `Failed`.
- [ ] **Step 4: Run** the focused tests, then the full app check. Expected: PASS. Lint must have no new errors. A `RequestInstallPackages` lint warning is expected; suppress it with a one-line why if lint flags it.
- [ ] **Step 5: Commit** `feat: one-tap in-app update from GitHub releases`.

### Task 3: Invite links under /preserves/p/

**Files:**
- Modify: `shared/src/commonMain/kotlin/app/jar/jar/Invite.kt`: `INVITE_BASE`, link builders and `parseInvite`.
- Modify: `shared/src/commonMain/kotlin/app/jar/jar/Models.kt` (`Jar.inviteLink`).
- Modify: `androidApp/src/main/AndroidManifest.xml`: remove the `autoVerify` https filter and keep the `app.jar` filter.
- Delete: `web/` (its replacement is Task 4).
- Test: `shared/src/commonTest/kotlin/app/jar/jar/InviteTest.kt`; update any test that asserts old links (`JarScreenTest` share text).

**Interfaces:**
- Produces:
  - `INVITE_BASE = "https://venkataphanindravutla.github.io/preserves/p/"`.
  - `duoLink(code) = "${INVITE_BASE}?j=$code"` and `circleLink(code) = "${INVITE_BASE}?c=$code"`.
  - The share links append `&from=…&kind=…` or `&from=…&name=…`.
  - `parseInvite` accepts `https://<HOST>/preserves/p/?j=…|c=…` (also with `index.html`) and the `app.jar://` forms.

- [ ] **Step 1: Write the failing tests** in `InviteTest`:
  - Round trips of `duoShareLink` and `circleShareLink` through `parseInvite`, keeping the hints.
  - `parseInvite("…/preserves/p/index.html?c=ab 12cd")` → `Circle("AB12CD")`.
  - Both `j` and `c` → null. Neither → null.
  - `/p/?j=X` without `/preserves` → null.
  - Other hosts, `http://`, userinfo and a host suffix (`…github.io.evil.com`) → null.
  - `app.jar://duo/X7K2Q9` and `app.jar://join/X7K2Q9` still parse.
  - The exact share texts from R1.1 render with the new link.
- [ ] **Step 2: Run** `./gradlew :shared:allTests -x :shared:iosSimulatorArm64Test --tests '*InviteTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement**, and update the manifest comment.
- [ ] **Step 4: Run** the full app check. Expected: PASS.
- [ ] **Step 5: Commit** `feat: invite links live under the website's /preserves/p/`.

### Task 4: The website

**Files:**
- Create the pages:
  - `site/index.html`: home, following the W-Landing and W-LandingPhone mockups.
  - `site/install.html`: numbered steps for install and update, including "allow installs from your browser" and, on the first update, "allow installs from Preserves"; it also says iPhone isn't supported.
  - `site/how-it-works.html`: circles, duos, the jar kinds, notes, the 24-hour edit window, the opening nights, invites and leaving.
  - `site/privacy.html`: what's stored (profile name and avatar, circles, notes and their media in Supabase in Mumbai); who can read what and when; deleting your account; no tracking; open source.
  - `site/p/index.html`: the invite page, following W-Invite.
  - `site/404.html`.
- Create the assets:
  - `site/assets/site.css`: one stylesheet holding the glass recipe and shapes.
  - `site/assets/jar.svg`: a static drawing of the app's jar art.
- Create: `.github/workflows/pages.yml`. On push to `main` touching `site/**`, and on `workflow_dispatch`, it runs `actions/configure-pages`, `upload-pages-artifact` with path `site` and `deploy-pages`. Permissions: `pages: write`, `id-token: write`.
- Copy: the canvas files `project/W-Landing.dc.html`, `W-LandingPhone.dc.html` and `W-Invite.dc.html` into `docs/design/canvas/`, and add a README line.
- Create: `.claude/launch.json` entry `site` running `python3 -m http.server 8790 --directory site` (local preview only).

**Interfaces:**
- Consumes: Task 3's link shapes, which the invite page parses.
- Every page shares one header (wordmark plus How it works / Install / Privacy / Code) and one footer ("Preserves is open source under the MIT license · View the code").
- Every page has `<meta name="viewport" content="width=device-width, initial-scale=1">`, a title, a description, OpenGraph `og:title`, `og:description`, `og:url` and `og:type`, and `<html lang="en">`.

- [ ] **Step 1: Copy the three mockups** into `docs/design/canvas/` and read them. They are the visual spec. Build the CSS so the desktop layout matches W-Landing at 1280 px and the phone layout matches W-LandingPhone at 390 px, using `@media (max-width: 720px)`.
- [ ] **Step 2: Build `site.css` and `jar.svg`.**
  - The glass panes only frost over the shapes, as in the app.
  - When `prefers-reduced-transparency` or no `backdrop-filter` support is detected, the panes are solid `#FFF8EC`.
  - Under `prefers-color-scheme: dark`, use the app's dark roles from `Foundations.dc.html`.
- [ ] **Step 3: Build the pages.** The copy comes from the mockups; the facts come from the spec and `how-it-works.html`.
- [ ] **Step 4: Build `p/index.html`.** It has one inline script, no libraries. It:
  - reads `location.search` with `URLSearchParams`;
  - applies the code rule from Global Constraints, otherwise shows the broken-link message;
  - truncates the hints to 40 characters, sets them via `textContent`, and maps `kind` through a whitelist of the 7 kind keys;
  - sets the Open in Preserves `href` to `app.jar://duo/CODE` or `app.jar://join/CODE`;
  - sets Download to the latest-APK URL;
  - fills the "Sealed till" line with the next opening after now: 30 June or 31 December, 20:00 IST.
- [ ] **Step 5: Check in the built-in browser.**
  - Start the `site` preview and open `/`, `/install.html`, `/how-it-works.html`, `/privacy.html` and `/404.html` at 390 and 1280 px.
  - Each must show no console errors, no horizontal scroll and the mockup layout.
  - Open `/p/` with each of these, and record the outcome in the report:
    1. `?j=X7K2Q9&from=Priya&kind=worries`;
    2. `?c=ab12cd&name=Sunday%20Gang`;
    3. `?j=<script>alert(1)</script>`;
    4. `?j=X7K2Q9&c=AB12CD`;
    5. no query;
    6. `?j=X7K2Q9&from=` followed by 500 characters.
- [ ] **Step 6: Commit** `feat: Preserves website in the app's look, deployed by GitHub Pages`.

### Task 5: Open-source docs, release script and secret scan

**Files:**
- Create: `LICENSE` (MIT, "Copyright (c) 2026 Venkat").
- Rewrite: `README.md`:
  - what Preserves is and why (the site's words);
  - the download link;
  - how to build;
  - how to run your own, pointing at `docs/OWNER-SETUP.md`;
  - the license.
- Create: `CONTRIBUTING.md` (build, test commands, code style, commit style) and `SECURITY.md` (report via a GitHub private security advisory; what's in scope).
- Modify: `docs/OWNER-SETUP.md`: title "Run your own Preserves". It no longer mentions the `app_version` update flow except for the one-time R1 step.
- Rewrite: `docs/RELEASE.md` around `scripts/release.sh`.
- Create: `scripts/release.sh VERSION [--dry-run]`, which:
  - checks it is on `main` with a clean tree, that `VERSION` matches the formula and is above the latest `v*` tag, and that `local.properties` has no `JAR_START` and has all `RELEASE_*` keys;
  - checks `supabase migration list --remote` shows nothing pending;
  - sets `appVersion` and runs the app check;
  - verifies the APK certificate SHA-256 with apksigner against the Global Constraints value;
  - copies the APK to `build/release/preserves.apk`;
  - with `--dry-run`, stops here and prints what it would do;
  - otherwise commits `release: VERSION`, tags `vVERSION`, pushes `main` and the tag, and runs `gh release create vVERSION build/release/preserves.apk --title "Preserves VERSION" --notes-file <prompted file>`.
- Create: `scripts/scan-secrets.sh`, which:
  - greps the full history (`git log -p --all`) and the tree for private keys, `service_role`, `sb_secret_`, `sbp_`, `ghp_`/`github_pat_`, `postgres://…:…@`, `.jks`/`.keystore` blobs, `local.properties` ever committed, and passwords in URLs;
  - lists real-looking emails other than the author's;
  - exits non-zero on any hit and prints file and commit.
- Move: `.github/workflows/backup.yml` → `ops/backup-repo/.github/workflows/backup.yml`, changed to check out `venkataPhanindraVutla/preserves` for its scripts. Add `ops/backup-repo/README.md` with setup steps for the private `preserves-backup` repo (its three secrets, a manual first run).
- Test: `bash -n` on both scripts; `shellcheck` if installed; `scripts/release.sh 1.1.0 --dry-run`, which must pass up to the dry-run stop on this machine. It is allowed to stop at the "migration pending" check, which is expected until Task 6, but must say so clearly. Also run `scripts/scan-secrets.sh` and attach its output to the report.

- [ ] **Step 1: Write `scan-secrets.sh`** and run it. If it reports anything, STOP and report it. Nothing goes further until the controller rules.
- [ ] **Step 2: Write `release.sh`** and run it with `--dry-run`.
- [ ] **Step 3: Write the LICENSE, README, CONTRIBUTING, SECURITY and doc changes, and move the backup workflow.**
- [ ] **Step 4: Run** the full app check (unchanged code, as a sanity check).
- [ ] **Step 5: Commit** `docs: open source under MIT; release script; backups move to a private repo`.

### Task 6: Go live (owner-gated, each step asked one at a time)

There is no subagent for this task. The controller does each step only after the owner says yes to that exact step.

- [ ] **Step 1:** Show the owner the scan report and the final README. **Ask:** make the repo public?
- [ ] **Step 2:** Read-only check on prod: duos with notes but fewer than two members (the Minor backfill gap). Then **ask:** push the R1.1 database change (`supabase db push --remote`)? Then confirm with `migration list --remote`.
- [ ] **Step 3:**
  - **Ask:** create the private `preserves-backup` repo and push `ops/backup-repo` to it?
  - The owner adds the three secrets there. Do not run the backup yet: its token cannot check out `preserves` while that is private.
- [ ] **Step 4:** **Ask:** make `preserves` public (`gh repo edit --visibility public --accept-visibility-change-consequences`) and enable Pages from Actions (`gh api -X POST repos/…/pages -f build_type=workflow`)?
  - First turn on private vulnerability reporting (Settings, Code security, Private vulnerability reporting); `SECURITY.md` depends on it.
  - Run the Pages workflow and open the site.
  - Then the owner runs the backup once by hand.
  - Then remove `SUPABASE_PROJECT_REF` from the public repo's secrets (owner OK).
  - Keep the gap between merge and this step short: the nightly run keeps the free Supabase project awake.
- [ ] **Step 5:** **Ask:** publish 1.1.0 with `scripts/release.sh 1.1.0`? Then **ask:** install it on your phone with `adb install -r`, never uninstalling? Then walk through it on the phone.
- [ ] **Step 6:** **Ask:** set `app_version` on prod (`url` = `…/preserves/install.html`, `version_code` = 10100) so any R1 build points to the site?
- [ ] **Step 7:** **Ask:** publish 1.1.1 (a tiny change: the release notes or a copy fix) to test the in-app update for real on your phone? Then confirm the banner, the one-time permission, the install and that the app restarts on 1.1.1.
