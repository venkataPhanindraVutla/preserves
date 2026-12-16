# Release 1 phone check

> Written for Preserves, up to version 1.2.0. Emoria has other screens and words, and opens only on 31 December.

Do every row on the **release APK** (R8 build), not a debug build. Fill the Result column with PASS, FAIL or a short note.

## Prerequisites

- OWNER-SETUP.md is done: hosted Supabase project, SMTP (8-digit code email), Google clients, Maps key, `local.properties`.
- Build: `./gradlew :androidApp:assembleRelease`. The APK must be signed (see RELEASE.md). Owner installs the APK. Notes open from 15 December 2026 (the test run), so the friends build can run the **(drop)** rows directly.
- Two accounts. **A** = the owner's Google account. **B** = a second email account that can receive the 8-digit code. Use one or two phones. Below, "phone A" and "phone B" mean the phone signed in as that account.

## The check build (a moved start)

Notes open from 15 December 2026, the test run that opens on 31 December 2026; 2027 then opens on 30 June and 31 December. To try a different start, use a **check build** against a **staging** Supabase project. Never point a check build at the real project, and never give one to friends.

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
| 2 | Sign in with Google | Phone A: tap "Continue with Google". Pick account A. | First-run screen "What should we call you?". Enter a name, tap "Start my jar". Lands on Home, "Your jars". | |
| 3 | Sign in with email code | Phone B: tap "Email me an 8-digit code", enter B's email, tap "Send the code". Type the 8 digits, tap "Sign in". Enter a name, "Start my jar". | The email arrives with an 8-digit code. Signed in, lands on Home, "Your jars". | |
| 4 | Wrong code | Phone B (sign out first, or use a fresh email): enter a wrong code. | "That code didn't work. Check it or send a new one." | |
| 5 | Create a circle | Phone A: Home, "Circles & invites", tap "Start a circle", type a name, tap "Start circle". On its card tap "People". Tap "Copy code". | The card shows "you made it" and the six-character code. The People screen shows "1 in this circle" and "Code ABC123". The code is on the clipboard. | |
| 6 | Join by code from an invite | Phone A: "Circles & invites", tap "Invite" on the circle's card, send the message to B. On B, open the link in the message to read the code, then in the app: Home, "Circles & invites", "Join with a code", type it and tap "Join circle". (The web page's "Open in Preserves" button opens an invite card instead: "<A's name> invited you to <circle>". Nothing is joined until "Join the circle".) | B is in the circle: its card shows under "Your circles". | |
| 7 | Join by code with a space | Take B out of the circle ("Circles & invites", the circle's "⋯", "Leave", then "Leave"). Tap "Join with a code" and type the code with a space in the middle (for a code `AB12CD`, type `AB 12CD`). Tap "Join circle". | B joins. "⋯", then "People" shows "2 in this circle". | |
| 8 | Wrong code for a circle | "Circles & invites", "Join with a code", enter `ZZZZZZ`, tap "Join circle". | "No circle with that code". | |
| 9 | Create 3 kinds | Phone A: "Circles & invites", "People" on the circle, then "Start a new jar". Make three jars of different kinds (for example Beauty, Songs, Places), coming back here for each. | Three jars show under "Jars", and each has its own row on Home. | |
| 10 | Private jar | Make one of them "Just me". | Button reads "Create my <kind> jar", for example "Create my Beauty jar". Under the jar's title: "Only you · opens 31 Dec, 8 pm" (the next opening). | |
| 11 | Shared jar | Make one "The whole circle". | Button reads "Create jar for the circle". Under the jar's title: "<circle> · 2 people · opens 31 Dec, 8 pm" (the next opening). B sees it on Home and under the circle's jars. | |
| 12 | Duo by invite link | Phone A: Home, "New jar", choose "A duo" with "Invite link" picked, tap "Create jar". On the jar tap "Invite again" and send the message to B. | A's jar shows "Waiting for your friend", "Code ..." and "Invite again". | |
| 13 | Join the duo | Phone B: open the link in A's message to read the code. In the app: Home, "Circles & invites", "Join with a code", type it, tap "Join circle", then "Try it as a duo code". (The web page's "Open in Preserves" button opens the same card and also shows A's name.) | Screen shows "You've been invited to a duo jar" (or "<A's name> wants to fill a jar with you" when opened from the link). Tap "Join the jar". B lands on Home with the duo jar in the list; A's jar stops waiting. | |
| 14 | Bad duo code | On B: "Circles & invites", "Join with a code", type `ZZZZZZ`, tap "Join circle", then "Try it as a duo code", then "Join the jar". | "No jar with that code". | |
| 15 | Drop text **(drop)** | Phone A, shared jar: tap "Add a note". Type text. Tap "Fold it and drop it in". | Seal animation plays. Its first words show under "Still yours to change" with "Sealing in ... h". | |
| 16 | Drop photo **(drop)** | Phone A: drop a note with a photo (no text). After it uploads, tap it under "Still yours to change". | Note is saved. The edit sheet shows "Change photo" (there is no thumbnail). | |
| 17 | Drop voice **(drop)** | Phone A: airplane mode on, record a voice note, drop it. Tap the "Waiting to upload" note. Then airplane mode off; once it uploads, tap it under "Still yours to change". | While waiting, the draft plays back ("Play voice note"). After upload the edit sheet shows "Voice note added" (no playback until opening day). | |
| 18 | Drop song **(drop)** | Phone A, Songs jar: paste a Spotify link, add a "Why this one?" line. Drop. | Note is saved with the link. | |
| 19 | Drop place **(drop)** | Phone A, Places jar: drag the map pin, "Name this place", tap "Pin it and drop it in". | Note is saved with the place name. Without a name: "Pin a spot on the map and give it a name." | |
| 20 | Offline drop **(drop)** | Phone A: airplane mode on. Drop a text note. Then airplane mode off. | While offline: chip "1 waiting to upload" and the note's row says "Waiting to upload". After reconnect: it uploads once. Check there is exactly one copy (also on the Supabase dashboard). | |
| 21 | Edit queued draft **(drop)** | Airplane mode on. Drop a note. Tap the "Waiting to upload" note ("Tap to edit"), change the text, save. Airplane mode off. | The edited text uploads, once. | |
| 22 | Edit within 24 h **(drop)** | Tap an uploaded note under "Still yours to change". Change it. Tap "Save changes". | The change shows. Offline, "Connect to edit" shows above the button and "Save changes" is off. | |
| 23 | Streak only, shared jar **(drop)** | Phone B, circle's shared jar, after A dropped. | B sees "1 of 2 added this week", A's avatar ticked and B's own dashed (a screen reader says "<A> has dropped this week") only. No note text, photo or place. | |
| 24 | Streak only, private jar **(drop)** | Phone B: look for A's private jar anywhere. | B cannot see it or any note in it. | |
| 25 | Duo is private to the two **(drop)** | Phone A drops in the duo. Phone B looks at the duo jar. | B sees only A's ticked avatar and the counts, no note text. | |
| 26 | Opening date on Home | On the friends build (no `JAR_START`, no "Check build" label), open Home. | The card shows "ALL JARS OPEN", the next opening (31 December, 8 pm during the test run, then 30 June or 31 December) and the days left. No countdown on the jar screen. "Add a note" works. | |
| 27 | Rotation keeps the screen | On a jar screen, the new-jar screen and the drop sheet (type some text): rotate the phone. | Same screen, same typed text. No jump back to Home. | |
| 28 | Swipe-delete then Undo **(drop)** | Swipe a note under "Still yours to change" to delete it. Tap "Undo" on "Note deleted". | The note comes back. | |
| 29 | Delete stays deleted **(drop)** | Swipe-delete a note. Do not Undo. Immediately leave the jar (back out). Reopen the jar. Delete another with airplane mode on, close the app, open it, then turn the signal on and wait a minute. | Both notes are still gone, and the jar's count on the other phone has fallen by two. | |
| 30 | Back during the seal **(drop)** | Drop a note. While the seal animation plays, press Back. | The note is kept (it shows under "Still yours to change"). | |
| 31 | Reminder fires | Check build (reminders stay quiet before the start). Drop one note first, so the notification permission is asked; allow it. Phone A: "Circles & invites", "People" on the circle, then tap the "Reminder: ..." row. Pick today and the next half-hour slot ("Earlier"/"Later" move 30 minutes). Tap "Save reminder". Leave at least one jar in that circle without a note this week. Lock the phone. | A notification for the empty jar arrives at that time. Tapping it opens that jar. (Profile only has the per-circle mute switches, row 33.) | |
| 32 | Change reminder | In the circle (opened as in row 31), tap the "Reminder: <day> at <time>" row. Use "Earlier" and "Later". Tap "Save reminder". | The row shows the new day and time. A reminder fires at the new time, not the old one. | |
| 33 | Mute a circle's reminder | Profile, "Weekly reminder": switch off "Remind me about <circle>". Wait past the set time. | No notification for that circle. Other circles still notify. | |
| 34 | Sign out stops reminders | Profile, "Sign out". Wait past a set reminder time. | No notification. Sign-in screen shows. | |
| 35 | Update banner | Install a build older than the newest GitHub release (published by `scripts/release.sh`). Relaunch the app. | Banner: "Preserves X is ready" with an Update button. Update downloads and installs it after the one-time "Install unknown apps" permission. | |
| 36 | Update banner, signed out | Sign out. With the older build still installed, relaunch. | The banner also shows on the sign-in screen. | |
| 37 | Leave a circle | Phone B: "Circles & invites", the circle's "⋯", "People", then "Leave circle", "Leave". | Confirm text "You'll stop seeing its jars." B is out. "Stay" keeps B in. | |
| 38 | Nightly backup | Follow OWNER-SETUP.md, "Nightly backup" in the private backup repo (see `ops/backup-repo/README.md`): run the workflow by hand with "Also copy the photo and voice buckets" ticked, wait for green, download the artifact, then run `scripts/restore-check.sh` on it. | Green run. Restore prints row counts for notes, circles, jars, jar_members, profiles, and objects per bucket. They match the dashboard. | |
| 39 | Delete the test account | Phone B: Profile, "Delete account", type `DELETE`, tap "Delete forever". Do the same for A if A is also a test account. | Returns to sign-in. B's notes are gone from the dashboard, and so are B's unsent drafts on the phone. The next backup runs remove B's storage folders, up to 3 folders a night. | |
| 40 | Every jar on Home | Phone A, with jars in more than one circle plus a private one and a duo. Open Home. | Every jar is its own row: kind or name, who it is with, and its own "+ Note" button. The line above the list says how many jars wait for your note. Jars with no note from you this week come first and read "Waiting for your note". After a drop the row reads "Your last note: today". | |
| 41 | + Note from Home | Tap "+ Note" on a row. | The note sheet opens for that jar, no matter how many jars there are. Drop it; Home shows "Your last note: today". | |
| 42 | Bottom of Home | Scroll to the end of a long list. | "New jar" and "Circles & invites" sit at the bottom and stay on screen. "New jar" opens "Start a new jar". "Circles & invites" opens "Your circles". | |
| 43 | Home with no jars | Fresh account C (or leave every jar). Open Home. | "Your first jar" with the picture and "Make your first jar". At the bottom: "Have an invite code?" and "Circles & invites". No "+ Note". | |
| 44 | Jar screen buttons | Phone A, then B: open a circle jar, a duo jar and a private jar. | Circle jar: Invite (A and B), Rename (only the one who made the jar), Leave. Duo jar: Rename (only the maker), Leave, no Invite. Private jar: Leave only. "Invite" opens the share sheet with the circle link. | |
| 45 | Rename and Leave panels | On a jar you made, tap Rename. Press the system Back button. Tap Leave, press Back again. | Each Back closes only the panel; you stay on the jar. Rename: type a new name, "Save"; the title changes (an empty name clears it). "Cancel" and "Stay" also close the panel. | |
| 46 | Leave a jar | Phone B: jar, Leave, then "Leave". | The text says what happens to your notes (stay for the others / unreachable / the jar goes if you are the only one). B is back on Home without it. | |
| 47 | Jar screen counts and avatars | Open a shared jar after A and B have dropped. | The jar shows the kind on its paper tag (no year), your notes, notes in the jar and "2 of 2 added this week" (less if someone's last note is over 7 days old). The week's avatars (ticked or dashed) sit under the counts. No note text. A private jar shows your notes and weeks filled. | |
| 48 | Waiting duo code card | Phone A: create a duo jar and open it before B has joined. | The top of the screen has a card: "Waiting for your friend", "Code ...", "Invite again". Cancel the share sheet and the code is still there. After B joins the card goes. | |
| 49 | Read on Home **(after the first opening)** | After the opening, open Home. | Every jar with notes now reads "Opened · N notes to read" and its button says "Read". A jar with none stays as before. Within about a minute the card above counts down to 30 June, 8 pm (it reads "TODAY" only before 8 pm on the day). After 7 days the row goes back to "+ Note". | |
| 50 | The opened jar **(after the first opening)** | Tap "Read" on a shared jar. | "OPENED 31 DECEMBER, 8 PM", the jar's name, notes and people, then "Who wrote" with each person's initial and count (yourself as "You"). "Start reading" and "Read in shuffled order" are on. "Go to the jar" (top right) opens the normal jar screen. Back there returns to the opened jar. Back on the opened jar returns to Home. A private jar has no "Who wrote". | |
| 51 | Reading in order and shuffled **(after the first opening)** | "Start reading". Tap "Unfold the next one" through to the end, then "Previous note". Close, then "Read in shuffled order". Tap the shuffle icon. | "Note 1 of N" counts up; "Previous note" is off on the first note; the last note's button reads "Back to the jar". Shuffled shows the same notes in another order, and shuffle again changes the order. Every note shows "From ..." and its date. | |
| 52 | Photo note **(after the first opening)** | Read a note with a photo. | The photo shows whole at the paper's width. | |
| 53 | Voice note **(after the first opening)** | Read a voice note: tap "Play". Tap "Stop". Play again, then tap "Unfold the next one". Play again, then lock the phone. Play again, then switch to another app. | "Loading" then "Stop" while it plays. Stop, moving to another note, closing the reader, locking the phone and leaving the app all stop the sound. Back in the app the button reads "Play" again. | |
| 54 | Place and link **(after the first opening)** | Read a note with a place and one with a link (Places and Songs jars). | The place name shows under the words. A link shows underlined; tapping it opens the browser or the app. | |
| 55 | A friend who left **(after the first opening)** | After an opening, have B leave the circle (A and B must share no other circle or duo, or B's name still shows). Then read A's jar. | B's notes still show, from "A friend", and "Who wrote" lists "A friend". (Deleting an account is different: it deletes that person's notes, row 39.) | |
| 56 | Failed photo or voice **(after the first opening)** | In the reader, turn airplane mode on, then open a note with a photo or a voice note and tap "Play". | "Couldn't load the photo" or "Couldn't load the voice note" with "Try again". Airplane mode off, tap "Try again": it loads. | |
| 57 | No signal on the opened jar **(after the first opening)** | Airplane mode on. Open Home, then a "Read" jar. | Home says "No signal. Showing what you last saw.". If the notes cannot load: "Couldn't load the notes." with "Try again"; with signal back it loads. | |
| 58 | The moment itself **(31 December 2026, 8 pm IST)** | Before 8 pm, put a note in two jars. Stay in the app on Home and on a jar screen (a second phone on Home) through 8 pm. Touch nothing. | Within about a minute the Home rows flip to "Opened · N notes to read" with "Read", and the jar screen turns into the opened jar, without any pull or restart. | |
| 59 | Writing at the moment itself **(31 December 2026, 8 pm IST)** | On phone B, open "Add a note" before 8 pm and type some words. Keep the sheet open through 8 pm. | The words are still there. Dropping it still works (it goes toward the next opening). | |

## Notes

Date run: 
Phones and Android versions: 
Build (versionCode, check build or friends build): 
Other findings: 
