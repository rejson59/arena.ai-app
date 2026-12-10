-- Arena Pilot · opt-in diagnostics
-- Apply with the Supabase connector (create_migration) or the SQL editor.
-- Insert-only from the app's publishable key; reading is reserved for the owner.

create table if not exists public.arena_pilot_diagnostics (
    id          bigint generated always as identity primary key,
    ts          timestamptz not null default now(),
    app         text        not null,
    android     integer     not null,
    device      uuid        not null,
    category    text        not null,
    level       text        not null check (level in ('INFO', 'WARN', 'ERROR')),
    message     text        not null,
    counters    jsonb       not null default '{}'::jsonb,
    created_at  timestamptz not null default now()
);

create index if not exists arena_pilot_diagnostics_ts_idx
    on public.arena_pilot_diagnostics (ts desc);
create index if not exists arena_pilot_diagnostics_category_idx
    on public.arena_pilot_diagnostics (category);

alter table public.arena_pilot_diagnostics enable row level security;

-- The app may only append. It can never read, update or delete reports.
drop policy if exists "anon insert diagnostics" on public.arena_pilot_diagnostics;
create policy "anon insert diagnostics"
    on public.arena_pilot_diagnostics
    for insert
    to anon
    with check (
        length(message) <= 300
        and app <> ''
        and category <> ''
    );

-- Owner / service_role reads via the dashboard or connector.
drop policy if exists "owner read diagnostics" on public.arena_pilot_diagnostics;
create policy "owner read diagnostics"
    on public.arena_pilot_diagnostics
    for select
    to authenticated, service_role
    using (true);

-- Keep the table small: retention is handled by a periodic cleanup if desired.
-- delete from public.arena_pilot_diagnostics where created_at < now() - interval '30 days';

-- Defence in depth: Supabase grants broad default privileges on public tables.
-- Even if a policy is changed later, the publishable key must never read reports.
revoke select, update, delete, truncate, references, trigger
    on public.arena_pilot_diagnostics from anon;
grant insert on public.arena_pilot_diagnostics to anon;

revoke select, update, delete, truncate, references, trigger
    on public.arena_pilot_diagnostics from authenticated;
grant select on public.arena_pilot_diagnostics to authenticated;

comment on table public.arena_pilot_diagnostics is
    'Arena Pilot opt-in, redacted technical diagnostics. No prompts, page content or tokens.';
