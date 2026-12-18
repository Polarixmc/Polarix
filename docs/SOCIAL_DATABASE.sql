-- POLARIX Social database foundation
-- Run this in the Supabase SQL Editor.
-- All access is intended to go through trusted Edge Functions using the service role.
-- Never expose the service-role key in the Minecraft mod.

create extension if not exists pgcrypto;

create table if not exists public.polarix_profiles (
  minecraft_uuid uuid primary key,
  minecraft_name text not null check (char_length(minecraft_name) between 1 and 16),
  created_at timestamptz not null default now(),
  last_seen_at timestamptz
);

create table if not exists public.polarix_friend_requests (
  id uuid primary key default gen_random_uuid(),
  sender_uuid uuid not null references public.polarix_profiles(minecraft_uuid) on delete cascade,
  receiver_uuid uuid not null references public.polarix_profiles(minecraft_uuid) on delete cascade,
  created_at timestamptz not null default now(),
  unique (sender_uuid, receiver_uuid),
  check (sender_uuid <> receiver_uuid)
);

create table if not exists public.polarix_friendships (
  player_low uuid not null references public.polarix_profiles(minecraft_uuid) on delete cascade,
  player_high uuid not null references public.polarix_profiles(minecraft_uuid) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (player_low, player_high),
  check (player_low < player_high)
);

create table if not exists public.polarix_messages (
  id uuid primary key default gen_random_uuid(),
  sender_uuid uuid not null references public.polarix_profiles(minecraft_uuid) on delete cascade,
  receiver_uuid uuid not null references public.polarix_profiles(minecraft_uuid) on delete cascade,
  body text not null check (char_length(body) between 1 and 2000),
  created_at timestamptz not null default now(),
  read_at timestamptz,
  check (sender_uuid <> receiver_uuid)
);

create table if not exists public.polarix_presence (
  minecraft_uuid uuid primary key references public.polarix_profiles(minecraft_uuid) on delete cascade,
  status text not null default 'offline' check (status in ('online', 'away', 'offline')),
  server_name text,
  updated_at timestamptz not null default now()
);

create table if not exists public.polarix_notifications (
  id uuid primary key default gen_random_uuid(),
  receiver_uuid uuid not null references public.polarix_profiles(minecraft_uuid) on delete cascade,
  kind text not null check (kind in ('friend_request', 'friend_accepted', 'message', 'game_invite')),
  actor_uuid uuid references public.polarix_profiles(minecraft_uuid) on delete set null,
  payload jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  read_at timestamptz
);

create index if not exists polarix_requests_receiver_idx on public.polarix_friend_requests(receiver_uuid, created_at desc);
create index if not exists polarix_messages_pair_idx on public.polarix_messages(sender_uuid, receiver_uuid, created_at desc);
create index if not exists polarix_messages_receiver_idx on public.polarix_messages(receiver_uuid, created_at desc);
create index if not exists polarix_notifications_receiver_idx on public.polarix_notifications(receiver_uuid, created_at desc);

-- Direct client access stays disabled. Trusted Edge Functions enforce authorization.
alter table public.polarix_profiles enable row level security;
alter table public.polarix_friend_requests enable row level security;
alter table public.polarix_friendships enable row level security;
alter table public.polarix_messages enable row level security;
alter table public.polarix_presence enable row level security;
alter table public.polarix_notifications enable row level security;
-- No anon/authenticated policies are intentionally created.


-- Keep all POLARIX data private to the Edge Function service role.
-- RLS remains enabled; these grants do not expose tables to anon/authenticated clients.
GRANT USAGE ON SCHEMA public TO service_role;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO service_role;
GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA public TO service_role;
