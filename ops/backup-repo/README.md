# Backup repo (private)

The nightly backup artifact holds every friend's notes and media **unencrypted**. It must only ever run in a **private** repository. This folder is the content of that repo; it is kept here so the setup is reproducible. The workflow refuses to run if its repo is public.

The workflow checks out the public `venkataPhanindraVutla/preserves` repo (`main`) at run time to get `scripts/backup.sh` and `scripts/cleanup-orphans.sh`.

## Setup (once, by the owner)

Order matters: this repo's `GITHUB_TOKEN` cannot check out `venkataPhanindraVutla/preserves` while that repo is private. So: (1) create this private repo and add its secrets (steps 1 to 3 below); (2) make `preserves` public, after its pre-public checklist in `docs/RELEASE.md`; (3) only then run the backup once by hand (step 4).

Merging this change removes the backup from the app repo, so keep the gap between merge and go-live short. The nightly run is also what keeps the free Supabase project awake: it pauses after about 7 idle days.

1. Create a **private** repository `venkataPhanindraVutla/preserves-backup`.
2. Put `.github/workflows/backup.yml` from this folder at the same path in that repo and push it to its default branch.
3. In that repo, Settings, Secrets and variables, Actions, add three secrets (names only here):
   - `SUPABASE_DB_URL`: Supabase dashboard, Connect, Session pooler connection string, with the database password filled in.
   - `SUPABASE_ACCESS_TOKEN`: supabase.com, Account, Access Tokens.
   - `SUPABASE_PROJECT_REF`: Project Settings, General.
4. Once `preserves` is public: Actions tab, "Nightly backup", Run workflow, tick "Also copy the photo and voice buckets". Wait for a green run, then check the artifact `jar-backup-<date>` is there.
5. Restore check: see "Nightly backup" in `docs/OWNER-SETUP.md`.

If the secrets also exist on the public repo, delete them there.

## Before the app repo goes public

Delete every "Nightly backup" run and artifact in the public repo and confirm its backup secrets are gone. Backups used to run here, and their artifacts hold friends' notes unencrypted:
   ```sh
   gh run list -R venkataPhanindraVutla/preserves --workflow backup.yml --limit 200 --json databaseId --jq '.[].databaseId' | xargs -I{} gh run delete {} -R venkataPhanindraVutla/preserves
   gh api repos/venkataPhanindraVutla/preserves/actions/artifacts --paginate --jq '.artifacts[].id' | xargs -I{} gh api -X DELETE repos/venkataPhanindraVutla/preserves/actions/artifacts/{}
   gh api repos/venkataPhanindraVutla/preserves/actions/artifacts --jq .total_count   # must print 0
   gh secret list -R venkataPhanindraVutla/preserves   # SUPABASE_DB_URL, SUPABASE_ACCESS_TOKEN, SUPABASE_PROJECT_REF must NOT be listed; delete any with gh secret delete
   ```
