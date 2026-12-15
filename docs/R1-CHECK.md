# Release 1 phone check

Do every row on the **release APK** (R8 build), not a debug build. Fill the Result column with PASS, FAIL or a short note.

## Prerequisites

- OWNER-SETUP.md is done: hosted Supabase project, SMTP (8-digit code email), Google clients, Maps key, `local.properties`.
- Build: `./gradlew :androidApp:assembleRelease`. The APK must be signed (see RELEASE.md). Owner installs the APK. For the **(drop)** rows before 1 January, this is the check build described below.
- Two accounts. **A** = the owner's Google account. **B** = a second email account that can receive the 8-digit code. Use one or two phones. Below, "phone A" and "phone B" mean the phone signed in as that account.

## Dropping notes before 1 January: the check build

Before 1 January 2027 the drop button is disabled, reminders stay quiet, and the server refuses notes (`not_started`). To run the rows marked **(drop)** before then, use a **check build** against a **staging** Supabase project. Never point a check build at the real project, and never give one to friends.

1. Create a second free project at supabase.com (for example `jar-staging`). Note its ref, URL and anon key.
2. In the repo root: `supabase link --project-ref <staging-ref>`, then `supabase db push --remote`.
3. In the staging project's SQL editor, open notes from the same moment as the check build (here 14 December 2026, 00:00 India time; use your own `JAR_START` value):

   ```sql
   create or replace function public.jar_start() returns timestamptz
   language sql stable security definer set search_path = public as $$
     select '2026-12-14 00:00+05:30'::timestamptz
   $$;
   ```

   Use a fixed time in the past, not `now()`: a note's written time is always a little before `now()` when it reaches the server, so `now()` would refuse every drop as `not_started`.
4. Set up email codes (OWNER-SETUP.md step 2) and the Google provider (step 4) on the staging project too, or use email codes only.
5. In `local.properties`, point the build at staging and set the start:
   - `SUPABASE_URL` and `SUPABASE_ANON_KEY`: the staging project's.
   - `JAR_START=2026-12-14T00:00:00+05:30` (the same moment as step 3; an ISO-8601 instant, a typo fails the build).
6. Build a signed release APK (`./gradlew :androidApp:assembleRelease`, keys as in RELEASE.md) and install it. Every screen shows a small "Check build" label at the top. The drop button, reminders and the notification permission all use `JAR_START`.
7. Run the whole checklist below on this build.
8. Afterwards: remove `JAR_START` from `local.properties` (or leave it blank), put the real project's `SUPABASE_URL` and `SUPABASE_ANON_KEY` back, run `supabase link --project-ref <real-ref>` again, and rebuild. Check there is no "Check build" label before sharing the APK (see RELEASE.md).

## Checks

| # | Check | Steps | Expected | Result |
|---|-------|-------|----------|--------|
| 1 | Release build | Install the signed release APK. Open it. | App opens to the sign-in screen: "One small note a week..." | |
| 2 | Sign in with Google | Phone A: tap "Continue with Google". Pick account A. | First-run screen "What should we call you?". Enter a name, tap "Start my jar". Lands on "Your circles". | |
| 3 | Sign in with email code | Phone B: tap "Email me an 8-digit code", enter B's email, tap "Send the code". Type the 8 digits, tap "Sign in". Enter a name, "Start my jar". | The email arrives with an 8-digit code. Signed in, lands on "Your circles". | |
| 4 | Wrong code | Phone B (sign out first, or use a fresh email): enter a wrong code. | "That code didn't work. Check it or send a new one." | |
| 5 | Create a circle | Phone A: under "Start a circle", type a name, tap "Start circle". Open the circle. Tap "Copy code". | The circle shows "1 in this circle" and "Code ABC123" (six characters). The code is on the clipboard. | |
| 6 | Join by code from an invite | Phone A: in the circle tap "Invite", send the message to B. On B, type the code from the message under "Join a circle" and tap "Join circle". (The message also has an `app.jar://join/...` link, but most messengers do not make custom-scheme links tappable; if B's messenger does, tapping it opens "Your circles" with the code filled in, and nothing is joined until "Join circle".) | B is in the circle. | |
| 7 | Join by code with a space | Sign B out of the circle ("Leave circle", then "Leave"). Type the code with a space in the middle (for a code `AB12CD`, type `AB 12CD`) under "Join a circle". Tap "Join circle". | B joins. Circle shows "2 in this circle". | |
| 8 | Wrong or taken code | Enter `ZZZZZZ` under "Join a circle". | "No circle with that code". | |
| 9 | Create 3 kinds | Phone A: "Start a new jar". Make three jars of different kinds (for example Beauty, Songs, Places). | Three jars show under "Jars". | |
| 10 | Private jar | Make one of them "Just me". | Button reads "Create my <year> jar". Jar says "Only you read yours". | |
| 11 | Shared jar | Make one "The whole circle". | Button reads "Create jar for the circle". Jar says "The whole circle reads every note on ...". B sees it under the circle's jars. | |
| 12 | Duo by invite link | Phone A: "Start a new jar", choose "A duo", tap "Create jar and send invite". Send the link to B. | A's jar shows "Waiting for your friend" and "Share invite". | |
| 13 | Join the duo | Phone B: type the duo code from A's message under "Join a circle", tap "Join circle", then "Try it as a duo code". (Tapping the `app.jar://duo/...` link works only where the messenger makes it tappable, and then also shows A's name.) | Screen shows "You've been invited to a duo jar" (or "<A's name> wants to fill a jar with you" when opened from the link). Tap "Join the jar". B sees the duo jar; A's jar stops waiting. | |
| 14 | Bad duo code | On B, type `ZZZZZZ` under "Join a circle", tap "Join circle", then "Try it as a duo code", then "Join the jar". | "No jar with that code". | |
| 15 | Drop text **(drop)** | Phone A, shared jar: tap "Drop this week's note". Type text. Tap "Fold it and drop it in". | Seal animation plays. Note shows under "Still yours to change" with "Sealing in ... h". | |
| 16 | Drop photo **(drop)** | Phone A: drop a note with a photo (no text). After it uploads, tap it under "Still yours to change". | Note is saved. The edit sheet shows "Change photo" (there is no thumbnail). | |
| 17 | Drop voice **(drop)** | Phone A: airplane mode on, record a voice note, drop it. Tap the "Waiting to upload" note. Then airplane mode off; once it uploads, tap it under "Still yours to change". | While waiting, the draft plays back ("Play voice note"). After upload the edit sheet shows "Voice note added" (no playback until opening day). | |
| 18 | Drop song **(drop)** | Phone A, Songs jar: paste a Spotify link, add a "Why this one?" line. Drop. | Note is saved with the link. | |
| 19 | Drop place **(drop)** | Phone A, Places jar: drag the map pin, "Name this place", tap "Pin it and drop it in". | Note is saved with the place name. Without a name: "Pin a spot on the map and give it a name." | |
| 20 | Offline drop **(drop)** | Phone A: airplane mode on. Drop a text note. Then airplane mode off. | While offline: chip "1 waiting to upload" and the note says "Waiting to upload". After reconnect: it uploads once. Check there is exactly one copy (also on the Supabase dashboard). | |
| 21 | Edit queued draft **(drop)** | Airplane mode on. Drop a note. Tap the "Waiting to upload" note ("Tap to edit"), change the text, save. Airplane mode off. | The edited text uploads, once. | |
| 22 | Edit within 24 h **(drop)** | Tap an uploaded note under "Still yours to change". Change it. Tap "Save changes". | The change shows. Offline, the button reads "Connect to edit". | |
| 23 | Streak only, shared jar **(drop)** | Phone B, circle's shared jar, after A dropped. | B sees "<A> has dropped this week" and "1 of 2 this week" only. No note text, photo or place. | |
| 24 | Streak only, private jar **(drop)** | Phone B: look for A's private jar anywhere. | B cannot see it or any note in it. | |
| 25 | Duo is private to the two **(drop)** | Phone A drops in the duo. Phone B looks at the duo jar. | B sees only the streak tick, no text. | |
| 26 | Countdown before opening | On the friends build (no `JAR_START`, no "Check build" label), open any jar before 1 January 2027. | Shows "Preserves opens for notes in N days". The drop button is disabled. On the check build, and after 1 January, it shows "opens in ..." for 30 June or 31 December. | |
| 27 | Rotation keeps the screen | On a jar screen, the new-jar screen and the drop sheet (type some text): rotate the phone. | Same screen, same typed text. No jump back to "Your circles". | |
| 28 | Swipe-delete then Undo **(drop)** | Swipe a note under "Still yours to change" to delete it. Tap "Undo" on "Note deleted". | The note comes back. | |
| 29 | Delete stays deleted **(drop)** | Swipe-delete a note. Do not Undo. Immediately leave the jar (back out). Reopen the jar. | The note is still gone. | |
| 30 | Back during the seal **(drop)** | Drop a note. While the seal animation plays, press Back. | The note is kept (it shows under "Still yours to change"). | |
| 31 | Reminder fires | Check build (reminders stay quiet before the start). Drop one note first, so the notification permission is asked; allow it. Phone A: in the circle, tap the "Reminder: ..." row. Pick today and the next half-hour slot ("Earlier"/"Later" move 30 minutes). Tap "Save reminder". Leave at least one jar in that circle without a note this week. Lock the phone. | A notification for the empty jar arrives at that time. Tapping it opens that jar. (Profile only has the per-circle mute switches, row 33.) | |
| 32 | Change reminder | In the circle, tap the "Reminder: <day> at <time>" row. Use "Earlier" and "Later". Tap "Save reminder". | The row shows the new day and time. A reminder fires at the new time, not the old one. | |
| 33 | Mute a circle's reminder | Profile, "Weekly reminder": switch off "Remind me about <circle>". Wait past the set time. | No notification for that circle. Other circles still notify. | |
| 34 | Sign out stops reminders | Profile, "Sign out". Wait past a set reminder time. | No notification. Sign-in screen shows. | |
| 35 | Update banner | Install a build older than the newest GitHub release (published by `scripts/release.sh`). Relaunch the app. | Banner: "Preserves X is ready" with an Update button. Update downloads and installs it after the one-time "Install unknown apps" permission. | |
| 36 | Update banner, signed out | Sign out. With the older build still installed, relaunch. | The banner also shows on the sign-in screen. | |
| 37 | Leave a circle | Phone B: circle, "Leave circle", "Leave". | Confirm text "You'll stop seeing its jars." B is out. "Stay" keeps B in. | |
| 38 | Nightly backup | Follow OWNER-SETUP.md, "Nightly backup" in the private backup repo (see `ops/backup-repo/README.md`): run the workflow by hand with "Also copy the photo and voice buckets" ticked, wait for green, download the artifact, then run `scripts/restore-check.sh` on it. | Green run. Restore prints row counts for notes, circles, jars, jar_members, profiles, and objects per bucket. They match the dashboard. | |
| 39 | Delete the test account | Phone B: Profile, "Delete account", type `DELETE`, tap "Delete forever". Do the same for A if A is also a test account. | Returns to sign-in. B's notes are gone from the dashboard, and so are B's unsent drafts on the phone. The next backup runs remove B's storage folders, up to 3 folders a night. | |

## Notes

Date run: 
Phones and Android versions: 
Build (versionCode, check build or friends build): 
Other findings: 
