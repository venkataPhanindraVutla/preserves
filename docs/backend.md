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
- Account deletion: `delete_account()` removes the user's rows (notes, memberships, profile) but leaves their storage files as orphans; a later nightly job removes top-level folders whose user id has no `profiles` row. Orphans stay unreadable meanwhile.
- Manage (`20261216000000_manage.sql`): `my_jars()` lists the caller's jars with counts (waiting = no note from me in the last 7 days, rolling; also used by `jar_summary` and `jar_streaks`; private jars count only the caller). A private jar is one shared row per (circle, kind), so `jar_starts` records who started it: `create_jar` adds the caller, and `my_jars` lists a private jar only for its maker, someone in `jar_starts`, or someone with a note in it. `leave_jar` (locks the jar row first): circle and private jars record a `jar_leaves` row that `is_jar_member` honours (`create_jar` for the same kind clears it); a duo drops your `jar_members` seat and deletes the jar only when nobody is left, otherwise it also records a `jar_leaves` row, so the seat stays taken (`join_jar` counts members plus leavers toward the 2 cap, answering `full`; `my_jars` counts leavers in `member_count` and may name one as `partner_name`) and the leaver cannot read their own notes (`has_left_jar`). `my_jars.leave_deletes` is true for a duo where the caller is the only `jar_members` row: leaving deletes the jar and its notes. `rename_jar` (jar maker, empty clears, 1-40 chars; private jars refuse with `private_jar`); `rename_circle`, `remove_circle_member` (also rotates the circle code), `new_circle_code`, `delete_circle` (circle maker who is still a member; delete refuses while any note exists). Errors: `not_member`, `not_maker`, `invalid_name`, `private_jar`, `use_leave`, `has_notes`.
