-- Cuppa account sync. Apply once in the Supabase dashboard SQL editor.
-- The publishable key in the apps can only reach the caller's own row.

create table if not exists public.cuppa_library (
  user_id    uuid primary key default auth.uid() references auth.users (id) on delete cascade,
  library    jsonb not null default '{"recipes":[],"favoriteIds":[]}'::jsonb,
  revision   bigint not null default 0,
  updated_at timestamptz not null default now()
);

-- `create table if not exists` does nothing when the table already exists, so a table
-- created earlier without the default keeps refusing every insert with
-- "new row violates row-level security policy". This repairs it on a re-run.
alter table public.cuppa_library alter column user_id set default auth.uid();

alter table public.cuppa_library enable row level security;

-- Signed-out callers get nothing; signed-in callers are filtered by the policies
-- below. Without these grants even a signed-in user is refused.
grant usage on schema public to anon, authenticated;
grant select, insert, update, delete on public.cuppa_library to authenticated;

drop policy if exists "own library read" on public.cuppa_library;
create policy "own library read"
  on public.cuppa_library for select
  using (auth.uid() = user_id);

drop policy if exists "own library insert" on public.cuppa_library;
create policy "own library insert"
  on public.cuppa_library for insert
  with check (auth.uid() = user_id);

drop policy if exists "own library update" on public.cuppa_library;
create policy "own library update"
  on public.cuppa_library for update
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

drop policy if exists "own library delete" on public.cuppa_library;
create policy "own library delete"
  on public.cuppa_library for delete
  using (auth.uid() = user_id);

-- Greeting the app uses to confirm the table and policies exist.
create or replace function public.cuppa_ping()
returns bigint
language sql
security invoker
stable
as $$ select count(*) from public.cuppa_library where user_id = auth.uid() $$;

grant execute on function public.cuppa_ping() to authenticated;
