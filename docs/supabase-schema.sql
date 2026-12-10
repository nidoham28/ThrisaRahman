-- Run this script in the Supabase SQL Editor.
-- Safe to rerun: tables and indexes are preserved, and policies are replaced.

create table if not exists public.profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  username text not null default '',
  email text not null default '',
  phone text not null default '',
  gender text not null default 'unspecified',
  updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

create table if not exists public.assistants (
  user_id uuid primary key references auth.users(id) on delete cascade,
  name text not null default 'Assistant',
  language text not null default 'bn',
  relationship text not null default 'default',
  thinking_mode text not null default 'AUTO',
  updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

create table if not exists public.user_settings (
  user_id uuid primary key references auth.users(id) on delete cascade,
  speech_engine text not null default 'system',
  active_provider text not null default 'gemini',
  theme text not null default 'system',
  font_size text not null default 'medium',
  stored_history boolean not null default true,
  stored_memories boolean not null default true,
  voice_output_enabled boolean not null default true,
  open_router_model_id text not null default '',
  asr_provider text not null default 'SYSTEM',
  updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

create table if not exists public.memories (
  user_id uuid not null references auth.users(id) on delete cascade,
  uuid text not null,
  compatibility_id bigint not null,
  content text not null,
  category text not null default 'general',
  importance integer not null default 3 check (importance between 1 and 5),
  tags jsonb not null default '[]'::jsonb,
  created_at bigint not null,
  updated_at bigint not null,
  source text not null default 'ai_tool',
  primary key (user_id, uuid)
);

create table if not exists public.reminders (
  user_id uuid not null references auth.users(id) on delete cascade,
  uuid text not null,
  compatibility_id bigint not null,
  title text not null,
  description text not null default '',
  trigger_at_ms bigint not null,
  recurrence text not null default 'none',
  recurrence_interval integer not null default 0 check (recurrence_interval >= 0),
  status text not null default 'active',
  priority text not null default 'normal',
  tags jsonb not null default '[]'::jsonb,
  snoozed_until_ms bigint not null default 0,
  next_trigger_ms bigint not null,
  created_at bigint not null,
  updated_at bigint not null,
  source text not null default 'ai_tool',
  primary key (user_id, uuid)
);

create table if not exists public.provider_keys (
  user_id uuid not null references auth.users(id) on delete cascade,
  provider text not null,
  api_key text not null,
  updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
  primary key (user_id, provider)
);

create index if not exists memories_user_updated_at_idx
  on public.memories (user_id, updated_at desc);
create index if not exists reminders_user_next_trigger_idx
  on public.reminders (user_id, next_trigger_ms);
create index if not exists reminders_user_status_next_trigger_idx
  on public.reminders (user_id, status, next_trigger_ms);

alter table public.profiles enable row level security;
alter table public.assistants enable row level security;
alter table public.user_settings enable row level security;
alter table public.memories enable row level security;
alter table public.reminders enable row level security;
alter table public.provider_keys enable row level security;

revoke all on table
  public.profiles,
  public.assistants,
  public.user_settings,
  public.memories,
  public.reminders,
  public.provider_keys
from anon;

grant select, insert, update, delete on table
  public.profiles,
  public.assistants,
  public.user_settings,
  public.memories,
  public.reminders,
  public.provider_keys
to authenticated;

drop policy if exists "Users manage own profiles" on public.profiles;
create policy "Users manage own profiles" on public.profiles
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

drop policy if exists "Users manage own assistants" on public.assistants;
create policy "Users manage own assistants" on public.assistants
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

drop policy if exists "Users manage own settings" on public.user_settings;
create policy "Users manage own settings" on public.user_settings
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

drop policy if exists "Users manage own memories" on public.memories;
create policy "Users manage own memories" on public.memories
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

drop policy if exists "Users manage own reminders" on public.reminders;
create policy "Users manage own reminders" on public.reminders
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

drop policy if exists "Users manage own provider keys" on public.provider_keys;
create policy "Users manage own provider keys" on public.provider_keys
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);
