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
