-- Run before docs/chat_history.sql in the Supabase SQL Editor.
-- One row represents one chat session; chat_history stores its messages.

create table if not exists public.conversations (
  user_id uuid not null references auth.users(id) on delete cascade,
  conversation_id uuid not null,
  created_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
  updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
  primary key (user_id, conversation_id)
);

create index if not exists conversations_user_updated_at_idx
  on public.conversations (user_id, updated_at desc);

alter table public.conversations enable row level security;

revoke all on table public.conversations from anon;
grant select, insert, update, delete on table public.conversations to authenticated;

drop policy if exists "Users manage own conversations" on public.conversations;
create policy "Users manage own conversations" on public.conversations
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);
