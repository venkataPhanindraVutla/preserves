# Contributing

Thanks for looking. Small, focused changes are easiest to review; for anything big, open an issue first.

## Build and test

JDK 21 and the Android SDK (`sdk.dir` in `local.properties`, copied from `local.properties.example`).

```sh
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:testDebugUnitTest :shared:allTests -x :shared:iosSimulatorArm64Test :shared:compileKotlinIosSimulatorArm64 :androidApp:lintDebug
```

Shell scripts in `scripts/` should pass `shellcheck` (or at least `bash -n`). The website in `site/` is plain HTML, CSS and a little JS: no Node, no build step.

## Code style

- Kotlin official style (`kotlin.code.style=official`); match the surrounding code.
- Shared logic goes in `shared/` with tests; keep the UI thin.
- User-facing text stays plain and short.
- Never commit secrets. They live in the git-ignored `local.properties`.

## Commits and pull requests

- One logical change per commit, message in the form `type: what changed` (`feat:`, `fix:`, `docs:`, `test:`, `chore:`).
- Say what you ran to check it.
- Do not run `scripts/release.sh` unless you own the release key; releases are made by the maintainer.
