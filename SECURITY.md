# Security

## Reporting a vulnerability

Please report privately through GitHub: open the repository's **Security** tab and choose **Report a vulnerability** (private vulnerability reporting). Please don't open a public issue or pull request for it.

I'll reply as soon as I can, and fix confirmed problems before talking about them in public.

## In scope

- The Android app and the code in `shared/`.
- The database schema, row-level security and storage rules in `supabase/`.
- The website in `site/`.
- The scripts in `scripts/`.

Examples: reading a note before its jar opens, reading another circle's notes or media, changing someone else's data, leaking tokens or keys.

## Out of scope

- Problems in your own self-hosted Supabase project's configuration.
- Reports that need a rooted phone or physical access to an unlocked device.
- Denial of service by sheer volume.

The Supabase URL and anon key in a release APK are public by design; access is enforced by row-level security.
