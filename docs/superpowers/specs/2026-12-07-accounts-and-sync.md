# Cuppa accounts and sync

**Status:** design approved by the user on 2026-12-07. Not yet implemented.
**Project:** Supabase `https://lxjpmaymlugefhiakbwj.supabase.co`

## What this adds

Your own recipes and their favorites follow you to another device. You sign in once with
an email address and a password. Your recipes then appear on the new device, and after
that first arrival they stay in step quietly.

Theme, sound, haptics, the brew session and anything else on the device stay local.

## Decisions the user made

| Question | Answer |
| --- | --- |
| Sign-in method | Email + password |
| What syncs | Custom recipes and their favorites |
| Two devices edit the same recipe | The later edit wins |
| First sign-in on a new device | Merge quietly, with no arrival summary screen |

## Non-goals

- No password reset, no account deletion, no email change in this version.
- No sharing recipes between people.
- No syncing of settings, brew sessions or the curated catalog. The catalog ships with the app.
- No web app support yet. The web app's shipped contract forbids runtime network and
  environment variables, so adding an account there is a separate, explicit decision.

## Platforms

Web, Android and iOS all sync. **The web app gains a runtime dependency on Supabase and
two `NEXT_PUBLIC_*` values; this deliberately reverses doc 03's "no runtime network, no
environment variables" contract for that app.** Doc 00's "no accounts or sync" line is
also superseded. Both documents must say so, and doc 06's release checklist must note
that the web build now needs a network at run time.

## The flow

1. **Signed out.** Library, editor and brew keep working exactly as they do now. A
   Settings row offers **Sign in**.
2. **Sign in.** The app authenticates, pulls the account library, merges it with the
   device copy using the rules below, and writes the result. There is no summary screen
   and no accept step. A one-line, non-blocking status in Settings says whether the last
   sync succeeded.
3. **After that.** Each save, delete and favorite change is pushed in the background. A
   pull happens when the app starts and when Settings is opened.
4. **Sign out.** The device keeps its recipes; they simply stop syncing. A second device
   that signs in later still has the account copy.

## Merge rules

- A custom recipe is identified by its `id`. Same id on both sides → the record with the
  later `updatedAt` wins; a tie keeps the device copy and changes nothing.
- A recipe present on only one side is added, never removed, on the first merge.
- Favorites are the union of both sides. Removing a favorite is only pushed for recipes
  that exist in the account copy, so a device that has never seen a recipe cannot delete
  its favorite.
- Deletions made on the account side are honoured on pull for recipes the device has
  already seen; that requires remembering the last synced ids on the device.

## Data on the server

One row per account in `public.cuppa_library`:

| Column | Type | Notes |
| --- | --- | --- |
| `user_id` | `uuid` primary key | `auth.uid()` |
| `library` | `jsonb` | `{ recipes: CustomRecipe[], favoriteIds: string[] }` |
| `revision` | `bigint` | increments on each accepted write |
| `updated_at` | `timestamptz` | server clock |

Row level security is enabled with `auth.uid() = user_id` for select, insert, update and
delete. The publishable key can only reach the caller's own row. No service_role key is
ever placed in an app.

## Failure and edge cases

- **Offline or server error during sign-in:** a plain message, no partial pull, device
  library unchanged.
- **Push fails:** the local write stands, the screen says the change is not yet on the
  account, and the next successful sync pushes it.
- **Stale pull:** a write built on an older `revision` is refused by the server and the
  app re-pulls before retrying once.
- **Sign-out or session expiry:** sync stops, local data remains, the app explains why.
- **Wrong password, unconfirmed email, duplicate sign-up:** each gets its own sentence;
  no generic "something went wrong".
