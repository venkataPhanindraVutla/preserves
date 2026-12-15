# Backend (Supabase)

Everything server-side is SQL in `supabase/migrations/`: tables, row rules (RLS), `security definer` functions and storage policies. There are no Edge Functions. The seal (a note stays unreadable until its opening) is enforced in the database and proven by pgTAP in `supabase/tests/jar.test.sql`.

## Run it locally

Needs Docker. Ports are in the 55320-55329 range so it can run beside other Supabase projects.

```sh
supabase start        # first run pulls images
supabase db reset     # re-applies every migration to a clean database
supabase test db      # runs the pgTAP tests (223 checks)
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
- Manage (`20261216000000_manage.sql`): `my_jars()` lists the caller's jars with counts (waiting = no note from me in the last 7 days, rolling; also used by `jar_summary` and `jar_streaks`; private jars count only the caller); `leave_jar` (a duo drops your seat and the jar once empty, circle and private jars record a `jar_leaves` row that `is_jar_member` honours, and `create_jar` for the same kind clears it); `rename_jar` (jar maker, empty clears, 1-40 chars); `rename_circle`, `remove_circle_member`, `new_circle_code`, `delete_circle` (circle maker only; delete refuses while any note exists). Errors: `not_member`, `not_maker`, `invalid_name`, `use_leave`, `has_notes`.
