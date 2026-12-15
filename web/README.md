# Invite site (static, no build)

Public pages for Preserves invite links. Nothing here is secret: the anon key in `p/index.html` is the public Supabase anon key (it can read `app_version` only), and `assetlinks.json` holds the release certificate's SHA-256.

- `p/index.html`: the invite page. Reads `/p/j/CODE` (duo jar) or `/p/c/CODE` (circle) plus the `from`, `kind`, `name` hints, shows the code with a Copy button and a "Get Preserves for Android" link from `app_version.url`. Hints go in with `textContent` only.
- `404.html`: an identical copy of `p/index.html`. GitHub Pages has no rewrites, so it serves this for `/p/j/CODE` and `/p/c/CODE`. Keep the two files identical (`cp web/p/index.html web/404.html`).
- `.well-known/assetlinks.json`: lets Android open the links straight in the app (`android:autoVerify`). Package `app.jar`, release cert only; debug builds simply will not auto-verify.

## Publish (owner OK needed first)

1. Create the public repo `venkataPhanindraVutla.github.io` (a user site: no repo-name path prefix).
2. Copy the contents of `web/` to the repo root (`p/`, `404.html`, `.well-known/`) and add an empty `.nojekyll` file so the dot-folder is served.
3. Settings, Pages: deploy from the `main` branch root.
4. Check `https://venkataphanindravutla.github.io/.well-known/assetlinks.json` serves the JSON, and `https://venkataphanindravutla.github.io/p/j/ABC123?from=Priya&kind=worries` shows the page.
5. On the phone, after installing the release build: `adb shell pm get-app-links app.jar` should list the host as `verified`.

If the release key changes, update the fingerprint (`apksigner verify --print-certs app-release.apk`, colon-separated upper case) and republish.
