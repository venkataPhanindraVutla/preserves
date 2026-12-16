# Backend (Supabase)

Everything server-side is SQL in `supabase/migrations/`: tables, row rules (RLS), `security definer` functions and storage policies. There are no Edge Functions. The seal (a note stays unreadable until its opening) is enforced in the database and proven by pgTAP in `supabase/tests/jar.test.sql`.

## Run it locally

Needs Docker. Ports are in the 55320-55329 range so it can run beside other Supabase projects.

```sh
supabase start        # first run pulls images
supabase db reset     # re-applies every migration to a clean database
supabase test db      # runs the pgTAP tests (229 checks)
supabase stop
```

Local API: `http://127.0.0.1:55321`, Studio: `http://127.0.0.1:55323`. `supabase status` prints the local keys for `local.properties`.

## Link and push (owner's call)

Pushing changes the hosted project, so it is done by the owner, not by agents or CI.

```sh
supabase login
supabase link --project-ref <project-ref>
supabase db push --remote   # applies new migrations to the hosted database
```

## Rules worth knowing

- Notes are written only with `rpc('drop_note', ...)`; there is no INSERT policy. The client makes the note id, so a retry returns `already_dropped`.
- Media paths are `{user_id}/{note_id}/photo.jpg` and `.../voice.m4a` in the private `photos` and `voice` buckets. Reading follows the note's seal.
- A note and its files can be changed for 24 hours or until the note opens, whichever comes first. Deleting is allowed for the full 24 hours, so a delete the person has already confirmed still goes through at an opening.
- Account deletion: `delete_account()` removes the user's rows (notes, memberships, profile) but leaves their storage files as orphans; a later nightly job removes top-level folders whose user id has no `profiles` row. Orphans stay unreadable meanwhile.
- Manage (`20261216000000_manage.sql`, changed by `20261219000000_names.sql`): `my_jars()` lists the caller's jars with counts (waiting = no note from me in the last 7 days, rolling; also used by `jar_summary` and `jar_streaks`). `jar_summary.my_notes` and `total_notes`, and `jar_streaks.notes`, count only notes still sealed (`now() < opens_at`), so they drop to 0 at an opening; `my_weeks` counts every note ever added. `my_jars.sealed_count` is the same number as `jar_summary.total_notes`, for the jar pictures on Home. `total_notes` includes a leaver's sealed notes, though `jar_streaks` no longer lists them. A private jar is personal: no circle, one `jar_members` row (its maker), and nobody else can learn it exists. `create_jar` and `create_duo` take an optional name (40 characters at most, else `invalid_name`) and make a new jar each time, so a circle can hold many of one kind. Both also take an optional `p_id`, made by the client, so a lost reply is safe to retry: the same id again returns the jar already made, unchanged, as long as the caller made it and is still in it. Any other id that is taken gets `invalid_id`. The usual checks (`not_member` and the rest) run first on a repeat too. `leave_jar` (locks the jar row first): a circle jar records a `jar_leaves` row that `is_jar_member` honours; a personal jar is deleted with its notes; a duo drops your `jar_members` seat and deletes the jar only when nobody is left, otherwise it also records a `jar_leaves` row, so the seat stays taken (`jars.seats_taken` counts every seat a duo has handed out: `create_duo` sets 1, or 2 with a friend; `join_jar` increments it under the jar lock and answers `full` at 2; it never decreases, so a deleted account's cascaded `jar_members` row does not free the seat; `my_jars.member_count` for a duo is `seats_taken` and may name a leaver as `partner_name`) and the leaver cannot read their own notes (`has_left_jar`). `my_jars.leave_deletes` is true for a personal jar, and for a duo where the caller is the only `jar_members` row: leaving deletes the jar and its notes. `rename_jar` (jar maker, empty clears, 1-40 chars); `rename_circle`, `remove_circle_member` (also rotates the circle code), `new_circle_code`, `delete_circle` (circle maker who is still a member; delete refuses while any note exists). Errors: `not_member`, `not_maker`, `invalid_name`, `invalid_id`, `use_leave`, `has_notes`.
