create table if not exists public.storage_spaces (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null,
  space_id text not null,
  name text not null,
  provider_type text not null default 'cloud-space',
  endpoint_url text not null default '',
  enabled boolean not null default true,
  priority integer not null default 1,
  linked_spaces text not null default '',
  updated_at timestamptz not null default now(),
  unique(user_id, space_id)
);

create table if not exists public.email_accounts (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null,
  account_id text not null,
  label text not null,
  email_address text not null,
  imap_host text not null default 'imap.gmail.com',
  imap_port integer not null default 993,
  smtp_host text not null default 'smtp.gmail.com',
  smtp_port integer not null default 465,
  enabled boolean not null default true,
  linked_space_id text not null default 'supabase-primary',
  updated_at timestamptz not null default now(),
  unique(user_id, account_id)
);

alter table public.storage_spaces enable row level security;
alter table public.email_accounts enable row level security;

drop policy if exists "users_manage_own_storage_spaces" on public.storage_spaces;
create policy "users_manage_own_storage_spaces"
on public.storage_spaces for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "users_manage_own_email_accounts" on public.email_accounts;
create policy "users_manage_own_email_accounts"
on public.email_accounts for all using (auth.uid() = user_id) with check (auth.uid() = user_id);
