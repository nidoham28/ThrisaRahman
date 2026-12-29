-- App user row for one Supabase Auth user: account state, moderation flag, premium offer window
-- and wallet/points values. Profiles and assistants tables are intentionally not created; settings
-- and memories live in public.settings_backups and locally on the device.

create table if not exists public.users (
  uid uuid primary key references auth.users(id) on delete cascade,
  email text not null default '',
  premium boolean not null default false,
  offer_start bigint not null default 0,
  offer_end bigint not null default 0,
  banned boolean not null default false,
  banned_at bigint not null default 0,
  banned_reason text not null default '',
  banned_until bigint not null default 0,
  balance numeric(14, 2) not null default 0 check (balance >= 0),
  discount numeric(6, 2) not null default 0 check (discount >= 0 and discount <= 100),
  points bigint not null default 0 check (points >= 0),
  created_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

-- Safe upgrades for an existing table created before these columns existed.
alter table public.users add column if not exists banned boolean not null default false;
alter table public.users add column if not exists banned_at bigint not null default 0;
alter table public.users add column if not exists banned_reason text not null default '';
alter table public.users add column if not exists banned_until bigint not null default 0;
alter table public.users add column if not exists balance numeric(14, 2) not null default 0;
alter table public.users add column if not exists discount numeric(6, 2) not null default 0;
alter table public.users add column if not exists points bigint not null default 0;

-- Earlier revision used user_id as the primary key; fold it into uid when present.
do $$
begin
  if exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'users' and column_name = 'user_id'
  ) then
    update public.users set uid = user_id where uid is distinct from user_id;
    alter table public.users drop constraint if exists users_pkey;
    alter table public.users add primary key (uid);
    alter table public.users drop column if exists user_id;
  end if;
end;
$$;

create index if not exists users_premium_offer_idx
  on public.users (premium, offer_end);
create index if not exists users_banned_idx
  on public.users (banned);

-- Keep updated_at current on every write.
create or replace function public.set_users_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.updated_at := (extract(epoch from now()) * 1000)::bigint;
  return new;
end;
$$;

drop trigger if exists trg_users_updated_at on public.users;
create trigger trg_users_updated_at
  before update on public.users
  for each row execute function public.set_users_updated_at();

-- Account fields (premium, ban, balance, points) are server-managed: clients may read only
-- their own row. The signup trigger and service_role perform writes.
alter table public.users enable row level security;

revoke all on table public.users from anon;
revoke all on table public.users from authenticated;
grant select on table public.users to authenticated;
grant select, insert, update, delete on table public.users to service_role;

drop policy if exists "Users manage own row" on public.users;
drop policy if exists "Users read own row" on public.users;
create policy "Users read own row" on public.users
  for select to authenticated
  using (auth.uid() = uid);

-- New Auth users get an app user row automatically with safe defaults.
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.users (uid, email)
  values (new.id, coalesce(new.email, ''))
  on conflict (uid) do nothing;
  return new;
end;
$$;

revoke all on function public.handle_new_user()
  from public, anon, authenticated;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- Backfill any existing Auth users that do not have a row yet.
insert into public.users (uid, email)
select id, coalesce(email, '')
from auth.users
on conflict (uid) do nothing;
