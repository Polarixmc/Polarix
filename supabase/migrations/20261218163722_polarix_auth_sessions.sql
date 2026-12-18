-- POLARIX Social: one-time Minecraft identity challenges and POLARIX sessions.
-- Tables are protected by RLS and are only accessed by the trusted Edge Function.

create table if not exists public.polarix_auth_challenges (
  challenge_id uuid primary key default gen_random_uuid(),
  expected_uuid uuid not null,
  expected_name text not null check (char_length(expected_name) between 1 and 16),
  server_id_hash text not null,
  expires_at timestamptz not null,
  consumed_at timestamptz,
  created_at timestamptz not null default now()
);

create index if not exists polarix_auth_challenges_expiry_idx
  on public.polarix_auth_challenges(expires_at);

create table if not exists public.polarix_sessions (
  token_hash text primary key,
  minecraft_uuid uuid not null references public.polarix_profiles(minecraft_uuid) on delete cascade,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null,
  revoked_at timestamptz
);

create index if not exists polarix_sessions_expiry_idx
  on public.polarix_sessions(expires_at);

alter table public.polarix_auth_challenges enable row level security;
alter table public.polarix_sessions enable row level security;

revoke all on public.polarix_auth_challenges, public.polarix_sessions
  from anon, authenticated;
grant all on public.polarix_auth_challenges, public.polarix_sessions
  to service_role;
