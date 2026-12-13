# Release 1 phone check

Do every row on the **release APK** (R8 build), not a debug build. Fill the Result column with PASS, FAIL or a short note.

## Prerequisites

- OWNER-SETUP.md is done: hosted Supabase project, SMTP (6-digit code email), Google clients, Maps key, `local.properties`.
- Build: `./gradlew :androidApp:assembleRelease`. The APK must be signed (see RELEASE.md). Owner installs the APK.
- Two accounts. **A** = the owner's Google account. **B** = a second email account that can receive the 6-digit code. Use one or two phones. Below, "phone A" and "phone B" mean the phone signed in as that account.

## Known limit: dropping notes

Before 1 January 2027 the drop button is disabled and the jar says "Jar opens for notes in ...". Rows marked **(drop)** can only be run from 1 January 2027, or on a test build. The owner decides which. Nothing in the app is changed for this check.

## Checks

| # | Check | Steps | Expected | Result |
|---|-------|-------|----------|--------|
| 1 | Release build | Install the signed release APK. Open it. | App opens to the sign-in screen: "One small note a week..." | |
| 2 | Sign in with Google | Phone A: tap "Continue with Google". Pick account A. | First-run screen "What should we call you?". Enter a name, tap "Start my jar". Lands on "Your circles". | |
| 3 | Sign in with email code | Phone B: tap "Email me a 6-digit code", enter B's email, tap "Send the code". Type the 6 digits, tap "Sign in". Enter a name, "Start my jar". | The email arrives with a 6-digit code. Signed in, lands on "Your circles". | |
| 4 | Wrong code | Phone B (sign out first, or use a fresh email): enter a wrong code. | "That code didn't work. Check it or send a new one." | |
| 5 | Create a circle | Phone A: under "Start a circle", type a name, tap "Start circle". | Circle opens. Shows "1 in this circle" and a code. | |
| 6 | Join by link | Phone A: in the circle tap "Invite", send the link to B (text or mail). On B tap the link. | App opens on "Your circles" with the code filled in. Nothing is joined yet. Tap "Join circle": B is in. | |
| 7 | Join by code with a space | Sign B out of the circle ("Leave circle", then "Leave"). Type the code with a space in the middle (e.g. `AB CD`) under "Join a circle". Tap "Join circle". | B joins. Circle shows "2 in this circle". | |
| 8 | Wrong or taken code | Enter `ZZZZZZ` under "Join a circle". | "No circle with that code". | |
| 9 | Create 3 kinds | Phone A: "Start a new jar". Make three jars of different kinds (for example Beauty, Songs, Places). | Three jars show under "Jars". | |
| 10 | Private jar | Make one of them "Just me". | Button reads "Create my <year> jar". Jar says "Only you read yours". | |
| 11 | Shared jar | Make one "The whole circle". | Button reads "Create jar for the circle". Jar says "The whole circle reads every note on ...". B sees it under the circle's jars. | |
| 12 | Duo by invite link | Phone A: "Start a new jar", choose "A duo", tap "Create jar and send invite". Send the link to B. | A's jar shows "Waiting for your friend" and "Share invite". | |
| 13 | Join the duo | Phone B: tap the duo link. | Screen shows "<A's name> wants to fill a jar with you". Tap "Join the jar". B sees the duo jar; A's jar stops waiting. | |
| 14 | Duo link on a bad code | Open `app.jar://duo/ZZZZZZ` on B. | "No jar with that code". | |
| 15 | Drop text **(drop)** | Phone A, shared jar: tap "Drop this week's note". Type text. Tap "Fold it and drop it in". | Seal animation plays. Note shows under "Still yours to change" with "Sealing in ... h". | |
| 16 | Drop photo **(drop)** | Phone A: drop a note with a photo (no text). | Note is saved. Photo shows in your editable note. | |
| 17 | Drop voice **(drop)** | Phone A: drop a voice note. | Note is saved and plays back. | |
| 18 | Drop song **(drop)** | Phone A, Songs jar: paste a Spotify link, add a "Why this one?" line. Drop. | Note is saved with the link. | |
| 19 | Drop place **(drop)** | Phone A, Places jar: drag the map pin, "Name this place", tap "Pin it and drop it in". | Note is saved with the place name. Without a name: "Pin a spot on the map and give it a name." | |
| 20 | Offline drop **(drop)** | Phone A: airplane mode on. Drop a text note. Then airplane mode off. | While offline: chip "1 waiting to upload" and the note says "Waiting to upload". After reconnect: it uploads once. Check there is exactly one copy (also on the Supabase dashboard). | |
| 21 | Edit queued draft **(drop)** | Airplane mode on. Drop a note. Tap the "Waiting to upload" note ("Tap to edit"), change the text, save. Airplane mode off. | The edited text uploads, once. | |
| 22 | Edit within 24 h **(drop)** | Tap an uploaded note under "Still yours to change". Change it. Tap "Save changes". | The change shows. Offline, the button reads "Connect to edit". | |
| 23 | Streak only, shared jar **(drop)** | Phone B, circle's shared jar, after A dropped. | B sees "<A> has dropped this week" and "1 of 2 this week" only. No note text, photo or place. | |
| 24 | Streak only, private jar **(drop)** | Phone B: look for A's private jar anywhere. | B cannot see it or any note in it. | |
| 25 | Duo is private to the two **(drop)** | Phone A drops in the duo. Phone B looks at the duo jar. | B sees only the streak tick, no text. | |
| 26 | Countdown before opening | Open any jar before 1 January 2027. | Shows "Jar opens for notes in N days". The drop button is disabled. After 1 January it shows "opens in ..." for 30 June or 31 December. | |
| 27 | Rotation keeps the screen | On a jar screen, the new-jar screen and the drop sheet (type some text): rotate the phone. | Same screen, same typed text. No jump back to "Your circles". | |
| 28 | Swipe-delete then Undo **(drop)** | Swipe a note under "Still yours to change" to delete it. Tap "Undo" on "Note deleted". | The note comes back. | |
| 29 | Delete stays deleted **(drop)** | Swipe-delete a note. Do not Undo. Immediately leave the jar (back out). Reopen the jar. | The note is still gone. | |
| 30 | Back during the seal **(drop)** | Drop a note. While the seal animation plays, press Back. | The note is kept (it shows under "Still yours to change"). | |
| 31 | Reminder fires | Phone A: Profile, "Weekly reminder", or the circle's "Reminder: ..." row. Set the day to today and the time 2 minutes ahead. Save. Lock the phone. | A notification arrives at that time. Tapping it opens the app. Allow the notification permission when asked. | |
| 32 | Change reminder | In the circle, tap the "Reminder: <day> at <time>" row. Use "Earlier" and "Later". Tap "Save reminder". | The row shows the new day and time. A reminder fires at the new time, not the old one. | |
| 33 | Mute a circle's reminder | Profile, "Weekly reminder": switch off "Remind me about <circle>". Wait past the set time. | No notification for that circle. Other circles still notify. | |
| 34 | Sign out stops reminders | Profile, "Sign out". Wait past a set reminder time. | No notification. Sign-in screen shows. | |
| 35 | Update banner | In the Supabase SQL editor: `update app_version set version_code = 99, url = '<apk link>' where id = 1;` Relaunch the app. | Banner: "A newer jar is ready. Tap to get it." Tap opens the link. Set `version_code` back afterwards. | |
| 36 | Update banner, signed out | Sign out. With `version_code` still higher than the build, relaunch. | The banner also shows on the sign-in screen. | |
| 37 | Leave a circle | Phone B: circle, "Leave circle", "Leave". | Confirm text "You'll stop seeing its jars." B is out. "Stay" keeps B in. | |
| 38 | Nightly backup | Follow OWNER-SETUP.md, "Nightly backup" steps 1 to 5: run the workflow by hand, wait for green, download the artifact, then run `scripts/restore-check.sh` on it. | Green run. Restore prints row counts for notes, circles, jars, jar_members, profiles, and objects per bucket. They match the dashboard. | |
| 39 | Delete the test account | Phone B: Profile, "Delete account", type `DELETE`, tap "Delete forever". Do the same for A if A is also a test account. | Returns to sign-in. B's notes are gone from the dashboard. The next backup run removes B's storage folders. | |

## Notes

Date run: 
Phones and Android versions: 
Build (versionCode): 
Other findings: 
