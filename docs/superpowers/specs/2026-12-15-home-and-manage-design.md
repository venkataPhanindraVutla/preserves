# Home and manage: design (R1.1)

Owner feedback after the first install, 15 Dec 2026. Must ship before 1 January 2027.

## Why

Landing on a list of circles with "Join a circle / Start a duo jar / Start a circle" buttons feels like admin, not a ritual. That screen was never mocked on the design canvas; the builder invented it. The owner also found no way to manage anything: no leave, no re-invite, no rename.

## Goals

1. **Home is "this week's jar".** After sign-in you land on one jar, large, with its main action. Swipe sideways for your other jars.
2. **Manage what you own.** Leave a jar, re-share an invite, rename a jar, rename/remove people/delete a circle.

Non-goals: changing the seal, the openings, sign-in or note dropping. The data model keeps circles (a group jar still belongs to a circle); only the landing hides them.

Anti-goal: anyone destroying another person's sealed note. **Jars are never deleted, only left** (owner's choice).

## Home

- A horizontal pager of all your jars: private, circle and duo jars together. One jar per page: the RealJar art filled to its note count, the title ("Worries · The Gang", "Beauty · with Ana", "Songs · just me"), and its countdown.
- Notes are unlimited: anyone can drop any number of notes into a jar at any time. A jar is **waiting** for you when you have dropped no note into it in the **last 7 days** (rolling, owner's choice 15 Dec); reminders and the "N jars waiting" line use the same rule.
- Main button: always "Drop a note" (opens the drop sheet); before 1 January "Opens for notes in N days" (disabled). Under it, a status line: "Waiting for your note" or "Your last note: 2 days ago".
- Order: waiting jars first, then the rest; the first page is the first waiting jar. Dots below show the position.
- The last page is "New jar" (the existing new-jar flow).
- Top right: your face, opening Profile. Top left: "Circles", opening a sheet with your circles, "Join with a code" and "Start a circle". Nothing else on the landing.
- No jars yet: an empty glass jar, "Make your first jar", and a quiet "Have an invite code?" link.
- Tapping the jar art opens today's jar screen. Invite links still open the join screen directly.

## Manage

Jar screen menu (⋯):
- **Invite again**: the share sheet with the same code (duo and circle jars).
- **Rename**: an optional name shown instead of the kind ("Goa trip" · Worries). The jar's maker only.
- **Leave this jar**: confirmation, then it leaves your home. Your sealed notes stay in the jar for the others; for a private jar the confirmation says the notes become unreachable. When the last person leaves, the jar is removed.

Circle sheet, per circle:
- **Invite again** (same code) and **New code** (maker only; the old code stops working).
- **Rename** (maker only).
- **Remove a person** (maker only). They lose access to the circle and its circle jars; notes they already dropped stay.
- **Delete circle** (maker only), allowed only when no jar in it holds a note; otherwise only Leave. (Builder's call, from "never delete a jar".)

Server: new security-definer functions `leave_jar`, `rename_jar`, `rename_circle`, `remove_circle_member`, `delete_circle`, `new_circle_code`, each with pgTAP tests; `jars` gains a nullable `name` (≤ 40 characters).

## Invites

Owner: the link isn't tappable, the message looks raw, inviting is buried, and joining feels wrong.

- **A real https link.** `https://venkataphanindravutla.github.io/p/j/CODE` (duo) and `/p/c/CODE` (circle). It needs a **separate public repo** `venkataPhanindraVutla.github.io` holding only a static invite page and `.well-known/assetlinks.json` (package `app.jar` plus the release certificate's SHA-256: public by design, no secrets). Android then opens the link straight in Preserves. Without the app, the page shows the inviter's message, a "Get Preserves" button (the APK download link from `app_version`) and the code to type after installing. Creating that public repo needs the owner's OK. `app.jar://` links keep working for old shares.
- **The message**, one line plus one link, written in the inviter's voice: "Fill a Worries jar with me 🫙 it opens on 30 June. https://…/p/j/X7K2Q9". Circle: "Join The Gang on Preserves, our jars open on 30 June. https://…/p/c/Q4M8T2". No bare code; the code is part of the link and shown on the page.
- **Inviting is always at hand.** A shared jar whose people are not all there yet shows "Invite" under its title on Home and on the jar screen. A duo still waiting for its friend says "Waiting for your friend · Invite again". The circle sheet has Invite on every circle. You can create a duo without sharing at once.
- **Joining.** Tapping a link opens one card: the inviter's face and name, "wants to fill a Worries jar with you", the jar art, who is in already, when it opens, and two buttons, "Join" and "Not now". Signed-out friends sign in first and come back to the same card. After joining they land on Home with that jar on screen. Typed codes go to the same card. (Builder's proposal; the owner will react to the mockup.)

## Fix in the same round

The new-jar footer says "Sealed until 31 December" before the start; it must use the first opening after the start (30 June 2027).

## Approaches considered

- **This week's jar** (chosen by the owner): the ritual is the point; one action per screen.
- Shelf of all jars: easier browsing, but back to a list.

## Process

Mock the home pager, its empty state, the circles sheet and the jar menu on the design canvas first; build after the owner approves the mockups.
