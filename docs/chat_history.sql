-- Run this script in the Supabase SQL Editor.
-- Run docs/conversation.sql first. Each row is one message, and each
-- conversation_id references the owning user's conversation.

create table if not exists public.chat_history (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  conversation_id uuid not null,
  message_id uuid not null,
  author text not null check (author in ('USER', 'ASSISTANT')),
  text text not null default '',
  created_at bigint not null,
  constraint chat_history_user_message_unique unique (user_id, message_id),
  constraint chat_history_conversation_fk
    foreign key (user_id, conversation_id)
    references public.conversations(user_id, conversation_id)
    on delete cascade
);

create index if not exists chat_history_conversation_order_idx
  on public.chat_history (user_id, conversation_id, created_at, id);

alter table public.chat_history enable row level security;

revoke all on table public.chat_history from anon;
grant select, insert, update, delete on table public.chat_history to authenticated;
grant usage, select on sequence public.chat_history_id_seq to authenticated;

insert into public.conversations (user_id, conversation_id, created_at, updated_at)
select
  user_id,
  conversation_id,
  min(created_at),
  max(created_at)
from public.chat_history
group by user_id, conversation_id
on conflict (user_id, conversation_id) do nothing;

do $$
begin
  if not exists (
    select 1
    from pg_constraint
    where conname = 'chat_history_conversation_fk'
      and conrelid = 'public.chat_history'::regclass
  ) then
    alter table public.chat_history
      add constraint chat_history_conversation_fk
      foreign key (user_id, conversation_id)
      references public.conversations(user_id, conversation_id)
      on delete cascade;
  end if;
end;
$$;

drop policy if exists "Users manage own chat history" on public.chat_history;
create policy "Users manage own chat history" on public.chat_history
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);
