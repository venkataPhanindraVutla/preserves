# Preserves R1.2 — website, in-app updates, open source

Date: 2026-12-15 · Status: approved by the owner 2026-12-15

## Intent

The owner wants to hand friends one link: a website that says what Preserves is, gets the app onto their Android phone, and keeps it current without the owner sending APK files around. The project becomes open source so anyone can read and build it.

## Goals

- A website on GitHub Pages at `https://venkataphanindravutla.github.io/preserves/`, every page a real web page in one style (not GitHub docs or a wiki):
  - **Home** (landing): the idea and why it exists, then Download, drawn in the app's own visual language (see Website). No photos, no app screens (owner, 2026-12-15).
  - **Install & update**: Android steps, including "allow installs from your browser" and, for updates, "allow installs from Preserves". iPhone isn't supported yet.
  - **How it works**: jars, circles, duos, the two opening days (30 June and 31 December, 8 pm IST), notes, invites, leaving.
  - **Privacy**: what's stored, who can read what and when, deleting your account, that the code is open.
  - **Invite pages** at `/preserves/p/j/CODE` and `/preserves/p/c/CODE`.
- One-tap in-app update from GitHub Releases.
- A public `venkataPhanindraVutla/preserves` repo under the MIT license, with a README for people reading or building the code, CONTRIBUTING and SECURITY notes.
- One command on the owner's Mac that builds, signs and publishes a release.

## Non-goals

Play Store, iPhone app, silent background installs (Android forbids them for sideloaded apps), a custom domain, a site generator or build step, analytics or cookies on the site.

## Anti-goals (a failure even if it works)

- The signing key, database password or access token ever reaching GitHub, or a backup of friends' notes becoming downloadable from a public repo.
- A landing page that looks like a template or a marketing site. It is typography and the app's colours only, honest and plain-spoken.
- Breaking invites already sent with `app.jar://` links.
- An update that installs something not signed by the owner's key. Android already refuses an update signed by a different key; the app does not weaken that.

## Approaches considered

**Site location**
1. **Project site `…github.io/preserves/` (owner's pick).** One public repo holds app and site. Because App Links need a file at the domain root, invite links open the invite page first, which has an "Open in Preserves" button.
2. User site `venkataphanindravutla.github.io`: invite links open the app directly, but needs a second repo. Not picked.

**Site build**: plain HTML and CSS, hand-written, deployed by a GitHub Pages Actions workflow from `site/`. The owner chose real web pages over GitHub docs. A generator was not picked.

**Update source**: GitHub Releases (APK attached), replacing the Supabase `app_version` row as the source of truth. One place to publish, and a stable download URL for the website. Releases need the public repo, which the owner approved.

## Decided by the owner

- The site lives at `…github.io/preserves/`.
- Make the repo public.
- Real web pages, no GitHub docs.
- The site looks like the app: same palette, shapes, frosted glass panes, type and buttons as the app screens; no photos, no app screens (owner, 2026-12-15).
- MIT license.
- The project is presented as open source.

## Design

### Releases and versions

- The first release is **1.1.0** (code 10100), and it includes R1.1. The R1.1 database migration (`20261216000000_manage.sql`) must be pushed to production before the release is published; the release script checks `supabase migration list --remote` shows no pending migration.
- `versionName` is `MAJOR.MINOR.PATCH`. `versionCode` is computed from it as `MAJOR*10000 + MINOR*100 + PATCH`, so 1.2.0 = 10200. The current 1.0 (code 1) stays below every new code.
- Tag `v1.2.0`. The asset is always named `preserves.apk`.
- The website's Download button points to `https://github.com/venkataPhanindraVutla/preserves/releases/latest/download/preserves.apk`.
- `scripts/release.sh 1.2.0` runs on the owner's Mac:
  - checks the tree is clean and on main, and that the version is newer than the latest tag;
  - sets the version, runs the tests, and builds the signed release with the local keystore;
  - verifies the certificate SHA-256 equals the release cert, `1F:9E:B0:6D:7F:D6:66:53:9D:E4:34:1E:2B:F3:DF:5C:C2:6B:28:37:AD:38:A5:47:CC:B4:72:19:D2:3E:BF:A9`, which is a constant in the script (it is public by nature). The app on the owner's phone is already signed with this key (checked with apksigner in R1), so updates install in place;
  - commits and tags, then pushes main and the tag;
  - runs `gh release create v1.2.0 preserves.apk --notes-file …` with notes the owner writes.
- The keystore never leaves the Mac.

### In-app update

- `UpdateCheck` reads `https://api.github.com/repos/venkataPhanindraVutla/preserves/releases/latest` without authentication. It parses `tag_name` into a versionCode and finds the `preserves.apk` asset URL. It is never an error: if anything fails, there is simply no update.
- It checks when the app starts and on resume, at most once every 6 hours, keeping the last check in local storage.
- When newer, Home shows a quiet banner: "Preserves 1.2 is ready · Update".
- **Update** does the following:
  - downloads the APK into app storage, showing progress;
  - hands it to Android's PackageInstaller, and Android asks the person to confirm;
  - the first time, Android sends them to "Allow from this source" for Preserves, and the app explains this before sending them there;
  - adds `REQUEST_INSTALL_PACKAGES` to the manifest.
- If the download fails or is cancelled, the app says so and the banner stays.
- If the install fails, for example because the signature doesn't match, the app shows "Couldn't update. Download it from the website instead." and links to the Install page.
- The Supabase `app_version` table stays, so the R1 build on the owner's phone still sees its banner; the owner sets its `url` to the Install page once. New builds don't read it.

### Invite links

- `INVITE_BASE` becomes `https://venkataphanindravutla.github.io/preserves/p/`, and the code moves into the query string: duo `…/preserves/p/?j=CODE&from=…&kind=…`, circle `…/preserves/p/?c=CODE&from=…&name=…`. This is a real page (`site/p/index.html`), so it answers HTTP 200 and chat apps can show a link preview with OpenGraph tags. Serving invites from the 404 page would answer 404 and lose previews.
- `parseInvite` accepts the new `/preserves/p/` path and still accepts `app.jar://` links. R1.1 links were never released, so dropping the old `/p/` path costs nothing. The circle and duo invite flows are unchanged.
- The manifest drops the `autoVerify` https filter, and `assetlinks.json` is removed.
- The invite page keeps today's design:
  - Its main button **Open in Preserves** uses `app.jar://duo/CODE` or `app.jar://join/CODE`, keeping the existing hints.
  - Under it: "Don't have it yet? Download Preserves", which points to the latest release.
  - It no longer fetches from Supabase, so the anon key leaves the site.
  - Its date line is computed the same way as today.
  - It keeps the `decodeURIComponent` guard, which fixes the deferred minor.
- `site/404.html` is a plain "Page not found" with a Home link.

### Website

- Files live in `site/`:
  - `index.html`, `install.html`, `how-it-works.html`, `privacy.html`, `p/index.html` (invite), `404.html`; the old `web/` folder is removed (it was never published).
  - `assets/` for the stylesheet and the jar art.
- There is one shared stylesheet built on the app's palette and type: the cream theme and jar colours from `JarTheme`, adapted for the web, with no web fonts loaded from third parties.
- **Look:** exactly the app's "Mid-Century Glass" language from `docs/design/canvas/Foundations.dc.html`: cream #F1E8D6 ground; sun, boomerang and arch shapes (mustard #E3A83B, teal #2F7F7A, terracotta #D9643A) behind frosted glass panes (the app's glass recipe); Jost with one Instrument Serif italic word per heading; 12 px caps labels; ink #2B2420 pill buttons 58 px tall; the app's jar art (RealJar) drawn in SVG/CSS. Mockups: W-Landing, W-LandingPhone, W-Invite on the design canvas.
- **Landing structure:** label + headline + the idea + Download beside a jar with a "Sealed till" glass pane; a Why glass pane; four How-it-works glass cards; an ink "Next opening" panel with Download; footer "open source · MIT · View the code".
  1. The idea, in one line and a short paragraph.
  2. Why it exists, in a few short paragraphs.
  3. How it works in plain sentences: jars, circles, duos, the two opening days.
  4. Download, with the Install link right under it.
  5. A footer: "Open source · MIT · View the code".
- The other pages are plain text as well; Install uses numbered steps, not screenshots.
- **Accessibility:** semantic HTML, contrast AA, a keyboard focus style, and `prefers-reduced-motion` respected.
- The layout is responsive and phone-first, since friends open it from chat.
- A Pages workflow `.github/workflows/pages.yml` deploys `site/` on every push to main that touches `site/**`.
- The landing and invite page designs are mocked on the existing design canvas for owner approval before building.

### Open source

- **Before the repo goes public:**
  - Rescan the full git history for secrets (keystore, `local.properties`, service-role keys, tokens, database URLs with passwords) and for real people's names or notes in fixtures. If anything is found, stop and ask the owner; nothing goes public until they decide.
  - Confirm `.gitignore` covers them.
  - Remove the anon key from `site/` (see Invite links).
  - The Supabase URL and anon key remain in the docs and plan only where needed; both are public by design and already in the APK.
- **Backups:** the nightly backup workflow already refuses to run on a public repo, because its artifact holds friends' notes unencrypted. Backups move to a new private repo `venkataPhanindraVutla/preserves-backup`:
  - its workflow checks out the public repo for the scripts;
  - the three backup secrets live there;
  - `backup.yml` leaves the public repo.
  - Creating that repo and moving the secrets is an owner-approved step.
- **Docs:**
  - `LICENSE`: MIT, copyright 2026 Venkat.
  - `README.md` is rewritten: what it is and why, the download link, and how to build and run your own (your own Supabase project, via `docs/OWNER-SETUP.md` renamed "Run your own").
  - `CONTRIBUTING.md`: how to build and test, and the code style.
  - `SECURITY.md`: report privately by GitHub security advisory.
- **Going public** is a single `gh repo edit --visibility public`, run only after the scan is clean and the owner says go.

## Order of work

1. R1.1 fixes merged.
2. Version scheme, release script, in-app updater.
3. Invite base move.
4. Site with the approved mockups.
5. Open-source docs and the backup move.
6. **Owner-gated:**
   - the history scan report;
   - making the repo public;
   - creating the backup repo and moving its secrets;
   - pushing the database migration;
   - enabling Pages and publishing the first release (1.1.0), installed on the owner's phone with `adb install -r`;
   - a small 1.1.1 release to test the in-app updater for real on the owner's phone (release assets of a private repo need sign-in, so this can only be tested after going public).

## Left to the builder

The exact copy within the stated facts, CSS details within the approved mockup, how updater progress is drawn, and test structure.
