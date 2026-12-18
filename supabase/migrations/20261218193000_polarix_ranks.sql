-- POLARIX custom staff ranks and one-time Owner account claim.
create table if not exists public.polarix_ranks (
 id uuid primary key default gen_random_uuid(),
 name text not null unique check (char_length(name) between 1 and 32),
 prefix text not null default '',
 color_hex text not null default '#8EDBFF' check (color_hex ~ '^#[0-9A-Fa-f]{6}$'),
 permissions jsonb not null default '[]'::jsonb,
 priority integer not null default 0,
 is_system boolean not null default false,
 created_at timestamptz not null default now()
);
create table if not exists public.polarix_rank_assignments (
 player_uuid uuid primary key references public.polarix_profiles(minecraft_uuid) on delete cascade,
 rank_id uuid not null references public.polarix_ranks(id) on delete restrict,
 assigned_by uuid references public.polarix_profiles(minecraft_uuid) on delete set null,
 assigned_at timestamptz not null default now()
);
create table if not exists public.polarix_rank_bootstrap (
 singleton boolean primary key default true check (singleton),
 owner_username text not null,
 owner_uuid uuid unique references public.polarix_profiles(minecraft_uuid) on delete restrict,
 claimed_at timestamptz
);
insert into public.polarix_rank_bootstrap(singleton, owner_username) values (true, 'ArkoVrGtag')
on conflict (singleton) do update set owner_username = excluded.owner_username
where public.polarix_rank_bootstrap.owner_uuid is null;
insert into public.polarix_ranks(name,prefix,color_hex,permissions,priority,is_system) values
 ('Owner','[OWNER]','#FFCF5A','["*"]'::jsonb,1000,true),
 ('Co-Owner','[CO-OWNER]','#FF8BCB','["manage_ranks","assign_ranks","manage_staff","moderate_chat"]'::jsonb,900,true),
 ('Admin','[ADMIN]','#FF6B6B','["manage_players","moderate_chat","manage_reports"]'::jsonb,800,true),
 ('Moderator','[MOD]','#67D7FF','["moderate_chat","manage_reports"]'::jsonb,700,true),
 ('Contributor','[CONTRIBUTOR]','#B69CFF','["view_staff_tools"]'::jsonb,500,true)
on conflict (name) do nothing;
alter table public.polarix_ranks enable row level security;
alter table public.polarix_rank_assignments enable row level security;
alter table public.polarix_rank_bootstrap enable row level security;
revoke all on public.polarix_ranks, public.polarix_rank_assignments, public.polarix_rank_bootstrap from anon, authenticated;
grant select, insert, update, delete on public.polarix_ranks, public.polarix_rank_assignments, public.polarix_rank_bootstrap to service_role;
