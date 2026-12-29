-- Explicit backup table. A row holds every saved setting and memory file for one user.
-- Apply this before 20261229000100_drop_legacy_tables.sql; public.users is created in
-- 20261229000200_users.sql.

create table if not exists public.settings_backups (
  user_id uuid primary key references auth.users(id) on delete cascade,
  payload jsonb not null default '{}'::jsonb,
  updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

alter table public.settings_backups enable row level security;

revoke all on table public.settings_backups from anon;
grant select, insert, update, delete on table public.settings_backups to authenticated;

drop policy if exists "Users manage own settings backups" on public.settings_backups;
create policy "Users manage own settings backups" on public.settings_backups
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);
