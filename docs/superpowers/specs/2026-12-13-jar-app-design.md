# Jar app: design

Date: 2026-12-13 · Status: awaiting owner approval (builder check done) · Working name: **Jar**

## 1. Intent

A digital version of the paper "beauty jar" ritual. Every week you drop a small note into a jar. The jar stays **sealed**, so you cannot reread anything, and it opens on a fixed day. When it opens you rediscover what you had already forgotten.

It is built for the owner and a small group of friends. The friends do the ritual **together**: everyone can see that everyone else is keeping it up. But **each person's notes are private**, and only the writer ever reads them.

The year has two openings: **30 June** (January–June notes) and **31 December** (July–December notes, followed by an optional full-year replay).

## 2. Goals, non-goals, anti-goals

**Goals**
- Ready for friends to start dropping notes on **1 January 2027** (Release 1).
- Opening-day experience ready before **30 June 2027** (Release 2).
- Several jar kinds running at once inside one friend group.
- The seal is enforced by the **database**, not just hidden by the app.

**Non-goals (for now)**
- No iPhone app. The shared Kotlin code keeps iOS possible later, but no Apple account and no iOS build for now.
- No public store launch, no strangers, no discovery.
- No end-to-end encryption. The owner, as database owner, is trusted (owner decision).
- ~~No shared reading~~. **Changed 2026-12-13:** the owner added **shared jars** (see §6a).

**Anti-goals: it has failed if…**
- Anyone, including the writer after the 24-hour edit window, can read a note before its opening. That includes reading it through the API.
- It becomes a journal you browse whenever you like.
- Friends can see each other's note content at any time.
- A note, photo or voice clip is lost.

## 3. Constraints

- **Stack (owner decision): Kotlin Multiplatform + Supabase. No TypeScript or Dart anywhere**, including server-side code. Server logic lives in Postgres: SQL, RLS policies, triggers, `security definer` functions and `pg_cron` if needed. No Edge Functions, because those are TypeScript.
- Android only for now (owner decision).
- About 2.5 weeks until Release 1.
- The owner's Mac already has a working KMP + supabase-kt toolchain, from the Tailender project: JDK 21, Android SDK, Kotlin 2.4.x, Compose Multiplatform 1.11.x, supabase-kt 3.9.0. Builder: check the versions at plan time.
- Start from the official JetBrains KMP wizard template. Keep the generated output as an untouched first commit.

## 4. Approaches considered

| Approach | Trade-off | Result |
|---|---|---|
| Expo (React Native) + Supabase | Fastest to build, but TypeScript | Rejected by owner: no TS |
| Flutter + Supabase | Smooth animation, but Dart | Rejected by owner: no Dart |
| KMP + MongoDB Atlas + own API | We would build sign-in, uploads and the seal check ourselves and host a server. About a week more | Not chosen |
| **KMP + Supabase** | Kotlin end to end, supabase-kt gives sign-in, database and storage, RLS enforces the seal | **Chosen by owner** |

**UI layer: Compose Multiplatform (builder's call, recorded here).** The UI lives in shared code even though only Android ships, because the screens are simple and it makes a later iOS build nearly free. Android-only APIs (notifications, location, audio recording, PDF) sit behind `expect/actual` or in `androidMain`.

## 5. Concepts

- **Circle:** a friend group. It has members and an invite code. A user can belong to several circles.
- **Jar:** belongs to a circle and has a **kind**. A circle can run several jars at once, e.g. Beauty + Worries + Lessons. Every circle member takes part in every jar in that circle.
- **Half:** each jar's year is split in two. H1 = notes sealed until the June opening, H2 = notes sealed until the December opening.
- **Note:** private to its writer. It is editable (and so visible) for 24 hours, then sealed until its half opens, then readable only by its writer, forever.

## 6. Jar kinds

| Kind | Prompt shown when writing | Note content | Opening-day extra |
|---|---|---|---|
| Beauty | "Something beautiful that happened" | text + optional photo | none |
| Worries | "What's weighing on you?" | text | Per note, tick *came true / partly / didn't*, then a summary ("3 of 19 came true") |
| Firsts | "A first time this week" | text + optional photo | none |
| Lessons | "One thing you learned" | text | none |
| Letters to future you | "Write to yourself in six months" | longer text | none |
| Song of the week | "The song of your week" | song link (Spotify / YouTube Music / any URL) + optional line of text | Shows as a list of songs ("your playlist"), each opening its link |
| Places | "Where were you?" | location pin (current GPS or searched place) + place name + optional text/photo | A map with all pins |
| Out of context | "Something someone said, out of context" | text | none (best as a shared jar) |

Every kind can also take an optional **voice note** (up to 30 seconds).

Each kind is a row of config (prompt, allowed content, opening extra), not separate code paths, so more kinds can be added later.

## 6a. Shared jars (owner, 2026-12-13)

- A jar is **private** (each writer reads only their own notes, as above) or **shared**.
- A shared jar is either the **whole group** or a **duo** (two people), made by inviting the other person or people.
- Notes in a shared jar stay sealed until opening day. Then everyone in that jar reads all of its notes.
- Mocked up (F · "Start a new jar"): pick the kind, then who reads it:
  - Just me
  - The whole circle
  - A duo: pick a circle friend, or send an invite link to anyone
- **Builder's calls (owner can override):**
  - Shared notes are signed with the writer's name.
  - A duo jar belongs to no circle and keeps its own two-person member list, so the partner can be anyone with the invite link. Both people see it in a "Just you two" section.
  - Picking a circle friend adds them to the duo at once; anyone else joins through the link. A third person opening a used link is told the jar is full.
  - A circle has at most one private and one shared jar of each kind; duos of the same kind can repeat with different friends.
  - Leaving a circle ends reading and writing in its shared jars; your own notes stay readable by you.
  - Opened shared notes are readable from Release 1 (the database rule ships then); the opening-day reading screens come in Release 2.
  - Duo reminders go out on Sunday at 19:00, since a duo has no circle settings.

## 7. Features

### Release 1, by 1 January 2027 (writing side)

1. **Sign in:** Google, plus an email 6-digit code. No passwords.
2. **First run:** pick a display name and an avatar (emoji or photo).
3. **Circles:** create a circle, share an invite link or 6-character code, join by code or link, see members, leave.
4. **Jars:** create a jar in a circle by picking a kind; list the circle's jars.
5. **Drop a note** for whichever kind the jar is: text, photo, voice note, song link or place.
6. **24-hour edit window:** while open you can view, edit or delete the note. After that it is sealed.
7. **Sealed jar view:** a jar that fills up as notes go in. It shows your note count, the circle's total, and how many weeks you've filled. No content is visible.
8. **Circle streaks:** for each jar, which members dropped a note this week (✓ / not yet). Counts only, never content.
9. **Weekly reminder:** a local notification on the circle's chosen day and time, and only if you haven't dropped a note in that jar this week.
10. **Countdown** to the next opening.
11. **Offline drafts:** a note written offline is queued and uploaded when back online, and never lost.

### Release 2, before 30 June 2027 (opening side)

12. **Opening:** at the opening moment the half's notes unlock. An opening notification goes out. Notes come out one at a time, like unfolding paper, with shuffle or date order.
13. **Kind-specific opening extras** (see §6): the Worries tick and summary, the Songs list, the Places map.
14. **Circle opening presence:** members see *that* others are opening, e.g. "Sam is reading 23 notes 🥹", never what's in them.
15. **Keepsake export:** the half's notes as a PDF, or as story-sized images to share.
16. **Archive:** opened halves stay readable by their writer.
17. **December:** H2 opens, then an optional **full-year replay** (H1 + H2 in date order).

## 8. Data and the seal (Supabase)

Tables (sketch, builder refines):

- `profiles(id → auth.users, display_name, avatar)`
- `circles(id, name, invite_code unique, reminder_weekday, reminder_time, created_by)`
- `circle_members(circle_id, user_id, joined_at)`
- `jar_kinds(key, prompt, allows_photo, allows_voice, allows_link, allows_place, opening_extra)`: seeded
- `jars(id, circle_id, kind_key, year, created_at)`
- `notes(id, jar_id, author_id, created_at, opens_at, body, link_url, place_name, lat, lng, photo_path, voice_path, worry_outcome)`
- `openings(jar_id, user_id, half, opened_at, notes_count)`: drives opening presence

**Seal rules (RLS):**
- `notes` SELECT: `author_id = auth.uid() AND (now() < created_at + interval '24 hours' OR now() >= opens_at)`.
- `notes` UPDATE/DELETE: author only, within 24 hours. Exception: after opening, the author may set `worry_outcome` only.
- `notes` INSERT: author must be a circle member. A trigger stamps `created_at` and `opens_at` server-side, so the client can't choose them.
- Counts and streaks come from `security definer` functions that return **only counts per member per week**, never note rows.
- Storage buckets `photos` and `voice` are private. Object policies allow reading only if the matching `notes` row passes the same seal rule for the caller.

**Opening moments:** 20:00 IST on 30 June (H1) and 20:00 IST on 31 December (H2). A note gets `opens_at` = the next opening moment after it was written. So notes written after 20:00 on 30 June fall into H2, and notes written after 20:00 on 31 December fall into next year's H1. *(Builder's call; owner may change the time.)*

## 9. Android specifics

- Notifications: local `WorkManager` / `AlarmManager` scheduling for the weekly reminder and the opening alert. **No push server (FCM) needed**, because every trigger time is known on the device.
- Location: Play Services fused location for "here". Place search and the opening map use Google Maps Compose (as Tailender does).
- Voice: `MediaRecorder` (AAC, capped at 30 s).
- PDF: Android `PdfDocument`. Story images: render a Compose view to a bitmap.
- **Distribution (owner decision): a signed release APK shared directly.**
  - Google Sign-In and Maps keys are registered against the release key's SHA-1.
  - The app reads a one-row `app_version` table (latest version code + download URL) and shows an "Update available" banner, so friends know to reinstall.
  - The keystore is backed up outside the repo: losing it means friends must uninstall, which wipes local drafts.

## 10. Visual direction (owner, 2026-12-13): minimalist retro glass

- The owner rejected four maximalist directions (Neon Night, Riso Pop, Jewel Box, Colour Block).
- The brief is now: **minimalist, retro, glassmorphism, in Art Deco and Mid-Century Modern style.**
- Candidates on the design canvas "Jar — theme and screens" (https://claude.ai/artifact/Xxwz2M7Te4A6uP7SCSwo3e):
  - **E · Deco Glass:** dark teal, gold hairlines, sunburst and arches, Poiret One + Jost.
  - **F · Mid-Century Glass (owner's current favourite):** cream, soft atomic shapes behind frosted panes, Jost + Instrument Serif.
  - **G · Pure Minimal:** off-white, Inter only, hairline rules, one terracotta accent. Added for comparison.
- **Jar art must feel real:** glass with thickness, reflections, a ribbed metal lid, twine and a tag, and folded or rolled paper notes with creases and shadows. Shared component `RealJar` on the canvas.
- The owner said F's glass looked poor. The panes were reworked: gradient frost, a bright top edge, a soft shadow, `blur(26px) saturate(170%)`, and colour shapes placed behind them.
- The owner picks one, then the full screen set is mocked up and the tokens go into `docs/design/THEME.md`.
- Motion stays purposeful: the note drop, the seal, and unfolding on opening day. Reduce-motion settings jump straight to the end state.

## 11. Builder's calls (owner can override)

- Compose Multiplatform for UI (§4).
- Circle → jars structure, with every member in every private and circle jar (§5); duos stand apart (§6a).
- More than one note per week is allowed; a streak counts weeks with at least one note.
- Weeks run Monday–Sunday IST.
- Opening time 20:00 IST (§8).
- A member who joins mid-year starts in the current half.
- Leaving a circle keeps your own notes readable by you.
- Song "playlist" is a list of links, with no Spotify account integration.
- Weekly reminder is per circle; muting per person is allowed.

- **Storage follows the note:** while a note is in its 24-hour window, its photo or voice clip is viewable, replaceable and deletable. After that, storage objects are read-only under the seal rule, and no client can delete or overwrite them.
- **Offline drafts:** the client sends the time the note was written. The server accepts it if it is in the past and no more than 7 days old; otherwise it uses upload time. The streak week and the 24-hour edit window come from that accepted time; `opens_at` comes from the upload time, so a late upload never opens instantly (it waits for the next opening).
- **`openings` rows** are written only by a `security definer` function. Clients can't insert them directly.
- Streak counts and the opening-presence note count are visible to the circle (owner accepted counts; content never).
- **Reminders and opening alerts** use inexact WorkManager scheduling: minutes late is fine, so no exact-alarm permission is needed. The schedule refreshes from the circle's settings on every app open and after reboot.
- **Testing the seal:** Release 1 ships the full seal, including the opening transition, tested with pgTAP against a local Supabase using an overridable clock. So June's unlock is proven before anyone writes a note.
- **Deleting your account** deletes all your notes and files, after a typed confirmation. **Leaving a circle** keeps them.

## 12. Open questions for the owner

(Asked after the builder check; answered 2026-12-13.)

- **Q1 Distribution:** share the signed APK; no Play Store (see §9).
- **Q2 Hosting / backups:** Supabase free tier, plus a **nightly backup**: a scheduled GitHub Actions job (shell only, no TS) runs `pg_dump` and copies the storage buckets to private storage. Weekly use keeps the project from pausing; the job also pings it. The backup should be restore-tested once before 1 January.
- **Q3 Timezone:** all friends are in India, so the one shared opening moment is 20:00 IST.

- **2026-12-13:**
  - The owner picked **F · Mid-Century Glass**.
  - E and G were deleted from the canvas.
  - The tokens are in `docs/design/THEME.md`.
