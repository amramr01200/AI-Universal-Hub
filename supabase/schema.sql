-- Optional cloud knowledge schema. Run only in a Supabase project owned by you.
-- Row Level Security is enabled; clients must use the user's Supabase Auth identity.
create extension if not exists pgcrypto;
create extension if not exists vector;

create table if not exists public.hub_knowledge (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  category text not null,
  title text not null,
  body text not null,
  source text,
  embedding vector(1536),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists hub_knowledge_user_category_idx on public.hub_knowledge(user_id, category);
create index if not exists hub_knowledge_embedding_idx on public.hub_knowledge using hnsw (embedding vector_cosine_ops);

create table if not exists public.hub_projects (
  id uuid primary key default gen_random_uuid(), user_id uuid not null references auth.users(id) on delete cascade,
  repository_url text not null, name text, summary text, technologies jsonb not null default '[]'::jsonb,
  compatibility jsonb not null default '{}'::jsonb, analyzed_at timestamptz not null default now()
);
create table if not exists public.hub_lessons (
  id uuid primary key default gen_random_uuid(), user_id uuid not null references auth.users(id) on delete cascade,
  task text not null, outcome text not null, lesson text not null, created_at timestamptz not null default now()
);
create table if not exists public.hub_execution_runs (
  id uuid primary key default gen_random_uuid(), user_id uuid not null references auth.users(id) on delete cascade,
  task text not null, status text not null, plan jsonb not null default '[]'::jsonb,
  result text, created_at timestamptz not null default now()
);

alter table public.hub_knowledge enable row level security;
alter table public.hub_projects enable row level security;
alter table public.hub_lessons enable row level security;
alter table public.hub_execution_runs enable row level security;

do $$ declare t text; begin
  foreach t in array array['hub_knowledge','hub_projects','hub_lessons','hub_execution_runs'] loop
    execute format('drop policy if exists "user owns rows" on public.%I', t);
    execute format('create policy "user owns rows" on public.%I for all using (auth.uid() = user_id) with check (auth.uid() = user_id)', t);
  end loop;
end $$;

-- Never store provider API keys, OAuth refresh tokens, or email passwords in these tables.
-- Store secrets in Android Keystore-backed storage or Supabase Vault/Edge Function secrets.
