# R1.1 Home, Manage and Invites Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Land on "this week's jar" instead of a circles list, let people leave, rename and re-invite, and make invites tappable https links.

**Architecture:** One new SQL migration adds a `jar_leaves` table, `jars.name`, and seven security-definer functions, `my_jars()` among them, which returns everything the home pager shows in one call. The shared module gains repository methods, a `HomeModel`, `HomeScreen` (pager), `CirclesSheet` and a jar menu, replacing `Route.Circles` as the root. Invite links move to `https://venkataphanindravutla.github.io/p/{j|c}/CODE`, verified as Android App Links; a static page plus `assetlinks.json` lives in `web/` and is published only with the owner's OK.

**Tech Stack:** Kotlin 2.5.0, Compose Multiplatform 1.13.0 (foundation `HorizontalPager`), supabase-kt, Postgres + pgTAP, Android App Links.

**Spec:** `docs/superpowers/specs/2026-12-15-home-and-manage-design.md`; mockups: canvas row "R1.1 · Home, invites, manage" (`docs/design/canvas/` gets copies of `F-Home`, `F-HomeEmpty`, `F-CirclesSheet`, `F-JarMenu`, `F-InvitePage` in Task 3).

## Global Constraints

- Everything from the R1 plan's Global Constraints still binds: no TypeScript/Dart/Edge Functions; touch targets ≥ 48 dp; theme tokens from `JarTheme` only; strings in `composeResources/values/strings.xml`; no AI attribution in commits; git author Venkat <phanivutla2004@gmail.com>; never `git add -A` after a build.
- **Jars are never deleted by a person.** `leave_jar` only; a duo jar row is deleted when its last member leaves. No function deletes another person's note.
- Circle delete: maker only, and only when no jar in the circle has a note.
- Maker = `created_by`. Rename jar, rename circle, remove member, new circle code, delete circle: maker only; others get `not_maker`.
- Jar name: optional, trimmed, 1–40 characters; empty clears it.
- Visible brand is **Preserves**; the package and scheme stay `app.jar`.
- Invite base URL, one constant: `https://venkataphanindravutla.github.io/p/`. Duo: `j/CODE`, circle: `c/CODE`; the existing `?from=&kind=` display hints carry over (circle links add `?from=&name=`). `app.jar://` links keep parsing.
- Share text (exact): duo `Fill a %1$s jar with me. It's sealed till %2$s, then we read each other's notes. %3$s`; circle `Join %1$s on Preserves. Our jars open on %2$s. %3$s`. `%2$s` is `openingDate(first opening after max(now, Openings.start))`.
- **Waiting = no note from me in the last 7 days (rolling, `created_at > now() - interval '7 days'`).** Notes are unlimited; nothing blocks a second note. `my_jars.my_dropped`, `dropped_count`, `jar_summary.dropped_this_week` and `jar_streaks.dropped_this_week` all use this rule (names kept). For private jars `member_count` = 1 and `dropped_count` counts only the caller.
- Local Supabase stack is on ports 55320–55329; never touch ride-app's stack.

## Review Focus

1. A person who left a circle jar must not see it or its notes again unless they re-create/re-join it, and `create_jar` for that kind must bring them back.
2. Home before 1 January (no drop possible) and with zero jars: no crash, empty state shown, countdown copy correct.
3. Offline launch: home shows the cached pager; actions that need the network say so instead of failing silently.
4. Leaving a duo as its last member deletes the jar (and its notes) only then; leaving as one of two leaves the other's view intact.
5. A circle link opened while signed out ends on the join card after sign-in (existing launch-link path), and an https link with junk path or code is ignored, not crashed on.

---

### Task 1: Server — leave, rename, codes, `my_jars`

**Files:**
- Create: `supabase/migrations/20261216000000_manage.sql`
- Modify: `supabase/tests/jar.test.sql` (append cases, bump `plan(...)`)
- Modify: `docs/backend.md` (function list and test count)

**Interfaces — Produces (SQL, all `security definer`, `set search_path = public`, granted to `authenticated` only, revoked from public/anon):**
- table `jar_leaves(jar_id uuid → jars on delete cascade, user_id uuid → auth.users on delete cascade, at timestamptz default now(), primary key (jar_id, user_id))`, RLS on, no policies.
- `jars.name text null check (name is null or char_length(name) between 1 and 40)`.
- `is_jar_member` redefined: as today, and false when a `jar_leaves` row exists for (jar, user).
- `my_jars() returns table(id uuid, circle_id uuid, circle_name text, kind_key text, visibility text, name text, code text, created_by uuid, member_count int, dropped_count int, my_dropped boolean, next_opening timestamptz, partner_name text, my_last_note timestamptz)`: jars where `is_jar_member(id, auth.uid())`, excluding private jars unless `created_by = auth.uid()` or the caller has a note in it. `dropped_count` = members with a note whose `created_at` week (IST, as in `jar_summary`) is this week; `my_dropped` the same for the caller; `partner_name` = the other duo member's display name, null otherwise; `next_opening = jar_next_opening(greatest(now(), jar_start()))`.
- `leave_jar(p_jar uuid) returns void`: not a member → `not_member`. Duo: delete own `jar_members` row; if none remain, delete the jar. Circle/private: insert `jar_leaves`.
- `rename_jar(p_jar uuid, p_name text) returns void` (`not_member`, `not_maker`, `invalid_name`).
- `rename_circle(p_circle uuid, p_name text) returns void` (existing 2–40 rule → `invalid_name`; `not_maker`).
- `remove_circle_member(p_circle uuid, p_user uuid) returns void` (`not_maker`; removing yourself → `use_leave`).
- `new_circle_code(p_circle uuid) returns text` (`not_maker`; uses `gen_code`).
- `delete_circle(p_circle uuid) returns void` (`not_maker`; any note in its jars → `has_notes`).
- `create_jar` redefined: same body, plus `delete from jar_leaves where jar_id = v_jar.id and user_id = auth.uid()` before returning.

- [ ] **Step 1: Write the failing pgTAP cases** in `supabase/tests/jar.test.sql`, using the file's existing helpers for acting as a user. At least: leaver no longer reads the circle jar or its notes; `my_jars` omits it; `create_jar` same kind brings it back; duo leave by one keeps the jar for the other, by the last deletes it; another member's private jar is not in my `my_jars`, mine is; each maker-only function raises `not_maker` for a non-maker and works for the maker; `delete_circle` raises `has_notes` when a note exists and deletes when none; `remove_circle_member` self → `use_leave`; `rename_jar` with 41 chars → `invalid_name`, with `''` clears to null; anon cannot execute any new function.
- [ ] **Step 2: Run** `DO_NOT_TRACK=1 supabase test db` — new cases FAIL.
- [ ] **Step 3: Write the migration.**
- [ ] **Step 4: Run** `supabase db reset && DO_NOT_TRACK=1 supabase test db` — all pass (159 + new).
- [ ] **Step 5: Commit** `feat(db): leave, rename, circle codes and my_jars`.

### Task 2: Shared data layer and HomeModel

**Files:**
- Modify: `shared/src/commonMain/kotlin/app/jar/jar/Models.kt`, `JarRepository.kt`, `circle/Models.kt`, `circle/CircleRepository.kt`, `circle/HomeCache.kt`
- Create: `shared/src/commonMain/kotlin/app/jar/home/HomeModel.kt`
- Test: `shared/src/commonTest/kotlin/app/jar/home/HomeModelTest.kt`, extend `JarRepositoryTest.kt`, `CircleRepositoryTest.kt` (MockSupabase pattern)

**Interfaces — Produces:**
- `@Serializable data class HomeJar(id, circleId: String?, circleName: String?, kind: JarKind, visibility: Visibility, name: String?, code: String?, createdBy: String?, memberCount: Int, droppedCount: Int, myDropped: Boolean, nextOpening: Instant, partnerName: String?)` with `@SerialName` matching `my_jars` columns, and `fun toJar(): Jar`.
- `Jar` gains `name: String? = null`, `@SerialName("created_by") createdBy: String? = null`. `Circle` gains `@SerialName("created_by") createdBy: String? = null`.
- `JarRepository`: `suspend fun mine(): List<HomeJar>`, `suspend fun leave(jarId: String)`, `suspend fun rename(jarId: String, name: String?)`.
- `CircleRepository`: `suspend fun rename(id: String, name: String)`, `suspend fun removeMember(id: String, userId: String)`, `suspend fun newCode(id: String): String`, `suspend fun delete(id: String)`. Errors map `has_notes` → `CircleHasNotes`, `not_maker` → `NotMaker` (exceptions in `circle/Models.kt`).
- `HomeCache` stores `homeJars: List<HomeJar>` alongside what it holds today (owner-stamped as now).
- `class HomeModel(jars: JarRepository, cache: HomeCache, scope: CoroutineScope)` with `state: StateFlow<HomeState>`; `HomeState(jars: List<HomeJar>, firstPage: Int, offline: Boolean, loading: Boolean, error: Notice?)`; `fun refresh()`, `fun leave(id)`, `fun rename(id, name)`. Order: `!myDropped` first, then by `nextOpening`, then kind order; `firstPage` = index of the first `!myDropped` jar, else 0. Cache fallback exactly like `CirclesModel.load` (catch, use cache with `offline=true`, error only when nothing cached).

- [ ] **Step 1: Failing tests**: `HomeModelTest.ordersWaitingJarsFirst`, `firstPageIsFirstWaiting`, `offlineFallsBackToCache`, `emptyWhenNoJars`, `leaveRemovesFromState`; repository tests assert the RPC names and parameter keys (`p_jar`, `p_name`, `p_circle`, `p_user`) and error mapping.
- [ ] **Step 2: Run** `./gradlew :shared:allTests -x :shared:iosSimulatorArm64Test` — FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** the same — PASS; also `:shared:compileKotlinIosSimulatorArm64`.
- [ ] **Step 5: Commit** `feat: home jars, leave and rename in the shared layer`.

### Task 3: Home pager and circles sheet

**Files:**
- Create: `shared/src/commonMain/kotlin/app/jar/home/HomeScreen.kt`, `home/CirclesSheet.kt`
- Modify: `nav/Routes.kt` (`Route.Home` replaces `Route.Circles` as root), `App.kt`, `jar/NewJarScreen.kt` (footer date: `openingDate(maxOf(now, Openings.start))`-based next opening, matching `DropNoteSheet`), `strings.xml`
- Delete: `circle/CirclesScreen.kt` once nothing references it (its join/start logic moves into the sheet; `CirclesModel` stays and backs the sheet)
- Copy mockups into `docs/design/canvas/` (from the canvas, the five F-Home… files)
- Test: `androidApp/src/test/kotlin/app/jar/home/HomeScreenTest.kt`, `CirclesSheetTest.kt` (Robolectric, existing pattern)

**Interfaces — Consumes:** Task 2's `HomeModel`, `HomeJar`, `CirclesModel`, `CircleRepository` new methods; existing `JarArt`, `GlassButton`, `PrimaryButton`, `Openings`.

Behaviour (mockups `F-Home`, `F-HomeEmpty`, `F-CirclesSheet` are the visual spec):
- Top bar: "Circles" glass pill (opens the sheet) and profile face (→ `Route.Profile`).
- Line "THIS WEEK · N JARS WAITING" (`N` = count of `!myDropped`; "ALL DROPPED THIS WEEK" when 0).
- Per page: `KIND · CONTEXT` label where context = circle name, "with {partner}" / "waiting for a friend" for duos, "just you" for private; jar `name` replaces the kind when set; the kind prompt as heading; "Shared with the circle / Just you two / Only you read yours · opens {date}"; `JarArt` (tap → `Route.JarR`); people row with `droppedCount of memberCount dropped` and an "Invite" text button (shared jars only); main button: before `Openings.start` "Opens for notes in N days" disabled, otherwise always "Drop a note" (opens the drop sheet for that jar); status line under it "Waiting for your note" (`!myDropped`) or "Your last note: {relative}" (needs `my_last_note timestamptz` from `my_jars`).
- Pager dots; last page "New jar" (→ existing `Route.NewJar`; choosing a circle happens in NewJar, add a circle picker there only if NewJar lacks one).
- Empty state per `F-HomeEmpty`: "Make your first jar" and "Have an invite code?" (opens the sheet's join field).
- CirclesSheet: list of circles from `CirclesModel`; maker rows: Invite, Rename, People (→ existing `CircleScreen`, which gains a remove button per member for the maker), New code, and Delete (only when the circle's jars hold no notes: try `delete`, on `CircleHasNotes` show "Its jars hold notes, so it can't be deleted." and offer Leave); member rows: Invite, ⋯ (People, Leave). Bottom: "Start a circle", "Join with a code". Offline: actions disabled with the existing offline notice.
- Refresh home on resume and whenever the stack returns to `Route.Home`.

- [ ] **Step 1: Failing UI tests**: home shows first waiting jar's prompt; empty state copy; before-start button disabled with countdown copy; sheet shows Delete error copy on `CircleHasNotes`; non-maker row has no Rename.
- [ ] **Step 2: Run** `./gradlew :androidApp:testDebugUnitTest` — FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** unit tests, lint, iOS compile — PASS.
- [ ] **Step 5: Commit** `feat: home is this week's jar; circles move to a sheet`.

### Task 4: Jar menu, invite links and join cards

**Files:**
- Modify: `jar/JarScreen.kt` (⋯ menu per `F-JarMenu`), `jar/Invite.kt`, `jar/Models.kt` (`inviteLink`), `jar/JoinDuoScreen.kt`, `App.kt`, `androidApp/src/main/AndroidManifest.xml`, `MainActivity.kt` (if link intake needs it), `strings.xml`
- Create: `web/p/index.html` (one static page reading the path in JS: renders `F-InvitePage` with the code and a "Get Preserves for Android" link to the APK URL constant in the page), `web/.well-known/assetlinks.json` (package `app.jar`, release cert SHA-256 from `apksigner verify --print-certs` on the release APK), `web/README.md` (how to publish: a public repo `venkataPhanindraVutla.github.io` with these files at its root; owner OK required)
- Test: extend `InviteTest.kt`, `JarScreenTest.kt`

**Interfaces — Produces:**
- `const val INVITE_BASE = "https://venkataphanindravutla.github.io/p/"`; `Jar.inviteLink` = `INVITE_BASE + "j/" + code`; `circleLink(code)` = `INVITE_BASE + "c/" + code`; `circleShareLink(circle, fromName)` adds `?from=&name=`; `parseInvite` accepts both https forms (host match case-insensitive, path `/p/j/` or `/p/c/`) and the old `app.jar://` forms; anything else → null.
- `Invite.Circle` gains `from: String? = null`, `name: String? = null` (display-only, same trimming as duo).
- Manifest: a second VIEW intent filter with `android:autoVerify="true"`, scheme `https`, host `venkataphanindravutla.github.io`, `pathPrefix="/p/"`.

Behaviour:
- Jar screen top-right ⋯ opens the sheet: "Invite again" (shared jars; share text from Global Constraints), "Rename" (maker only; a field, 40 max, empty clears), "Leave this jar" (confirmation; private jar copy: "Your notes in it become unreachable, even on opening day."; shared: "Your sealed notes stay for the others to read on {date}."). After leave → back to Home, refreshed.
- Duo with `memberCount == 1`: jar screen and home say "Waiting for your friend · Invite again".
- Circle links open a join card like `F-JoinInvite` ("{from} invited you to {name}" or generic copy), with "Join" / "Not now"; joining lands on Home.
- New duo flow: "Create jar" no longer forces the share sheet; the jar screen offers Invite.

- [ ] **Step 1: Failing tests**: `InviteTest` parses `https://venkataphanindravutla.github.io/p/j/X7K2Q9?from=Priya&kind=worries`, `/p/c/ab 12cd`, rejects `https://evil.example/p/j/X7K2Q9` and `/p/x/…`; share text equals the exact strings; jar menu hides Rename for non-maker; leave confirmation copy per visibility.
- [ ] **Step 2: Run** tests — FAIL.
- [ ] **Step 3: Implement**, including `web/`.
- [ ] **Step 4: Run** unit tests, lint, `assembleRelease`, iOS compile — PASS.
- [ ] **Step 5: Commit** `feat: jar menu, https invite links and join cards`.

### Task 5: Push the database change and check on the phone (controller, owner-gated)

- [ ] Owner OK → `supabase db push --remote` (prod is `hxtsfjreabcgqboovejd`).
- [ ] Owner OK → create the public `venkataPhanindraVutla.github.io` repo from `web/` and enable Pages; check `https://venkataphanindravutla.github.io/.well-known/assetlinks.json` serves.
- [ ] Build release, owner OK → `adb install -r` (update in place, never uninstall), walk home, sheet, menu, invite on the phone.
