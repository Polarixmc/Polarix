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


-- POLARIX party tables (also deployed in the polarix_parties migration).
-- POLARIX Social party system. Access remains restricted to the trusted Edge Function.
create table if not exists public.polarix_parties (
  id uuid primary key default gen_random_uuid(),
  leader_uuid uuid not null references public.polarix_profiles(minecraft_uuid) on delete cascade,
  name text not null check (char_length(name) between 1 and 32),
  created_at timestamptz not null default now()
);
create table if not exists public.polarix_party_members (
  party_id uuid not null references public.polarix_parties(id) on delete cascade,
  player_uuid uuid not null unique references public.polarix_profiles(minecraft_uuid) on delete cascade,
  joined_at timestamptz not null default now(),
  primary key (party_id, player_uuid)
);
create table if not exists public.polarix_party_invites (
  id uuid primary key default gen_random_uuid(),
  party_id uuid not null references public.polarix_parties(id) on delete cascade,
  sender_uuid uuid not null references public.polarix_profiles(minecraft_uuid) on delete cascade,
  receiver_uuid uuid not null references public.polarix_profiles(minecraft_uuid) on delete cascade,
  status text not null default 'pending' check (status in ('pending', 'accepted', 'declined')),
  created_at timestamptz not null default now(),
  check (sender_uuid <> receiver_uuid)
);
create unique index if not exists polarix_party_invites_pending_unique
  on public.polarix_party_invites(party_id, receiver_uuid) where status = 'pending';
create index if not exists polarix_party_members_party_idx
  on public.polarix_party_members(party_id, joined_at);
create index if not exists polarix_party_invites_receiver_idx
  on public.polarix_party_invites(receiver_uuid, status, created_at desc);
alter table public.polarix_parties enable row level security;
alter table public.polarix_party_members enable row level security;
alter table public.polarix_party_invites enable row level security;
revoke all on public.polarix_parties, public.polarix_party_members, public.polarix_party_invites from anon, authenticated;
grant all on public.polarix_parties, public.polarix_party_members, public.polarix_party_invites to service_role;
alter table public.polarix_notifications drop constraint if exists polarix_notifications_kind_check;
alter table public.polarix_notifications add constraint polarix_notifications_kind_check
  check (kind in ('friend_request','friend_accepted','message','game_invite','party_invite','party_joined'));
