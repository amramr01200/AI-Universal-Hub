-- Additive AI Universal Hub cloud-sync schema.
-- Apply only after reviewing in the Supabase SQL editor.
-- Uses the signed-in user's Auth identity and RLS; never store API/provider secrets here.

-- The REST adapter's knowledge table is included here so a fresh project can sync.
create table if not exists public.hub_knowledge (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  category text not null,
  title text not null,
  body text not null,
  source text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists hub_knowledge_user_updated_idx
  on public.hub_knowledge(user_id, updated_at desc);
alter table public.hub_knowledge enable row level security;
drop policy if exists "user owns rows" on public.hub_knowledge;
create policy "user owns rows" on public.hub_knowledge
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);


create table if not exists public.hub_conversations (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  title text not null default 'محادثة جديدة',
  selected_provider_id text,
  selected_model text,
  archived boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.hub_messages (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  conversation_id uuid not null references public.hub_conversations(id) on delete cascade,
  role text not null check (role in ('system','user','assistant','tool')),
  content text not null,
  model text,
  provider_id text,
  usage jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

create table if not exists public.hub_termux_profiles (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  name text not null,
  conversation_id uuid references public.hub_conversations(id) on delete set null,
  runtime_id text not null,
  working_directory text not null default '$HOME',
  connection_mode text not null default 'run_command'
    check (connection_mode in ('run_command','localhost_http','manual')),
  endpoint_host text,
  endpoint_port integer check (endpoint_port between 1 and 65535),
  enabled boolean not null default true,
  last_status text not null default 'unknown',
  updated_at timestamptz not null default now()
);

create table if not exists public.hub_tool_registry (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  name text not null,
  source_url text not null,
  version text,
  compatibility jsonb not null default '{}'::jsonb,
  permissions jsonb not null default '[]'::jsonb,
  install_state text not null default 'discovered'
    check (install_state in ('discovered','reviewed','installed','disabled','failed','removed')),
  metadata jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now()
);

create table if not exists public.hub_audit_events (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  actor text not null,
  action text not null,
  target text,
  outcome text not null,
  detail jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

create index if not exists hub_conversations_user_updated_idx
  on public.hub_conversations(user_id, updated_at desc);
create index if not exists hub_messages_conversation_created_idx
  on public.hub_messages(user_id, conversation_id, created_at);
create index if not exists hub_termux_profiles_user_idx
  on public.hub_termux_profiles(user_id, updated_at desc);
create index if not exists hub_tool_registry_user_idx
  on public.hub_tool_registry(user_id, updated_at desc);
create index if not exists hub_audit_events_user_idx
  on public.hub_audit_events(user_id, created_at desc);

alter table public.hub_conversations enable row level security;
alter table public.hub_messages enable row level security;
alter table public.hub_termux_profiles enable row level security;
alter table public.hub_tool_registry enable row level security;
alter table public.hub_audit_events enable row level security;

drop policy if exists "user owns rows" on public.hub_conversations;
create policy "user owns rows" on public.hub_conversations
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "user owns rows" on public.hub_messages;
create policy "user owns rows" on public.hub_messages
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "user owns rows" on public.hub_termux_profiles;
create policy "user owns rows" on public.hub_termux_profiles
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "user owns rows" on public.hub_tool_registry;
create policy "user owns rows" on public.hub_tool_registry
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "user owns rows" on public.hub_audit_events;
create policy "user owns rows" on public.hub_audit_events
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

-- Secrets, OAuth refresh tokens, shell command secrets and provider API keys
-- must remain in Android Keystore-backed storage or a dedicated server-side vault.
-- Do not put a Supabase service_role key in the Android app.
