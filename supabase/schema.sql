-- Let's Drive - Schema Geoespacial (PostGIS + Supabase Realtime + RLS Seguro)
-- Alinhado com as sugestões do professor e com a Fase 1 (Segurança e Múltiplos Dispositivos):
-- 1. Consultas espaciais nativas (PostGIS geography(Point, 4326) + ST_DWithin / ST_Distance)
-- 2. Limite máximo de separação configurável pelo usuário (max_separation_meters)
-- 3. Suporte a participantes em movimento (MOVING_VEHICLE / WALKING_TRANSIT) ou parados esperando (STATIONARY_HOST)
-- 4. Identidade vinculada a auth.uid() e políticas Row Level Security (RLS) restritas aos membros da viagem

-- Habilitar extensão geoespacial PostGIS
create extension if not exists postgis;

-- 1. Tabela de Viagens / Sessões de Acompanhamento (Trips)
create table if not exists public.trips (
    id uuid primary key default gen_random_uuid(),
    invite_code text unique not null,
    name text not null,
    origin_address text not null,
    destination_name text not null,
    destination_point geography(Point, 4326) not null,
    max_separation_meters double precision not null default 2000.0, -- Limite configurável p/ alerta (ex: 2000m = 2km)
    creator_id uuid not null default auth.uid(),
    status text not null default 'ACTIVE' check (status in ('ACTIVE', 'COMPLETED', 'CANCELLED')),
    selected_meeting_point_id uuid,
    created_at timestamptz not null default now()
);

alter table public.trips
    alter column creator_id set default auth.uid();

-- 2. Tabela de Participantes (Em movimento ou aguardando no destino)
create table if not exists public.participants (
    id uuid primary key default gen_random_uuid(),
    trip_id uuid not null references public.trips(id) on delete cascade,
    user_id uuid not null default auth.uid(),
    display_name text not null,
    vehicle_or_status_label text not null,
    role text not null default 'MOVING_VEHICLE' check (role in ('MOVING_VEHICLE', 'STATIONARY_HOST', 'WALKING_TRANSIT')),
    color_hex text not null default '#38F0FC',
    is_sharing_location boolean not null default true,
    joined_at timestamptz not null default now(),
    unique (trip_id, user_id)
);

alter table public.participants
    alter column user_id set default auth.uid();

-- 3. Tabela Geoespacial de Posições em Tempo Real
create table if not exists public.participant_locations (
    participant_id uuid primary key references public.participants(id) on delete cascade,
    trip_id uuid not null references public.trips(id) on delete cascade,
    coords geography(Point, 4326) not null,
    speed_kmh integer not null default 0,
    is_separated boolean not null default false,
    updated_at timestamptz not null default now()
);

-- Índice espacial GIST para consultas rápidas de distância e raio (equivalente ao 2dsphere do MongoDB)
create index if not exists idx_participant_locations_coords
    on public.participant_locations using gist (coords);

-- 4. Perfil persistente do usuário para nome, veículo e papel padrão
create table if not exists public.user_profiles (
    user_id uuid primary key default auth.uid(),
    display_name text not null,
    vehicle_label text not null,
    default_role text not null default 'MOVING_VEHICLE' check (default_role in ('MOVING_VEHICLE', 'STATIONARY_HOST', 'WALKING_TRANSIT')),
    updated_at timestamptz not null default now()
);

alter table public.user_profiles
    alter column user_id set default auth.uid();

-- 4b. Tabela de Pontos de Reencontro confirmados pelo grupo
create table if not exists public.meeting_points (
    id uuid primary key default gen_random_uuid(),
    trip_id uuid not null references public.trips(id) on delete cascade,
    name text not null,
    address text not null default '',
    point geography(Point, 4326) not null,
    proposed_by uuid not null default auth.uid(),
    created_at timestamptz not null default now()
);

do $$
begin
    if not exists (
        select 1
        from pg_constraint
        where conname = 'fk_trips_selected_meeting_point'
          and conrelid = 'public.trips'::regclass
    ) then
        alter table public.trips
            add constraint fk_trips_selected_meeting_point
            foreign key (selected_meeting_point_id)
            references public.meeting_points(id)
            on delete set null;
    end if;
end $$;

-- Triggers de auditoria temporal (atualiza updated_at em todo INSERT ou UPDATE/UPSERT)
create or replace function public.touch_updated_at()
returns trigger
language plpgsql
as $$
begin
    new.updated_at = now();
    return new;
end;
$$;

drop trigger if exists trg_locations_touch on public.participant_locations;
create trigger trg_locations_touch
    before insert or update on public.participant_locations
    for each row
    execute function public.touch_updated_at();

drop trigger if exists trg_profiles_touch on public.user_profiles;
create trigger trg_profiles_touch
    before insert or update on public.user_profiles
    for each row
    execute function public.touch_updated_at();

-- Retenção de dados (Seção 5.3): remove coordenadas em tempo real ao concluir ou cancelar a viagem
create or replace function public.cleanup_finished_trip_locations()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    if new.status in ('COMPLETED', 'CANCELLED') and old.status is distinct from new.status then
        delete from public.participant_locations where trip_id = new.id;
    end if;
    return new;
end;
$$;

drop trigger if exists trg_cleanup_finished_trip_locations on public.trips;
create trigger trg_cleanup_finished_trip_locations
    after update of status on public.trips
    for each row
    execute function public.cleanup_finished_trip_locations();

-- 5. Função auxiliar de pertencimento à viagem (SECURITY DEFINER evita recursão nas políticas RLS)
create or replace function public.is_trip_member(p_trip_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select auth.uid() is not null and (
        exists (
            select 1
            from public.participants p
            where p.trip_id = p_trip_id
              and p.user_id = auth.uid()
        )
        or exists (
            select 1
            from public.trips t
            where t.id = p_trip_id
              and t.creator_id = auth.uid()
        )
    );
$$;

-- 6. RPC segura para entrar numa viagem ativa pelo código de convite sem expor a tabela trips inteira
create or replace function public.join_trip_by_code(
    p_code text,
    p_name text,
    p_label text,
    p_role text default 'MOVING_VEHICLE'
)
returns public.participants
language plpgsql
security definer
set search_path = public
as $$
declare
    v_uid uuid := auth.uid();
    v_norm_code text;
    v_norm_role text;
    v_trip public.trips;
    v_participant public.participants;
begin
    if v_uid is null then
        raise exception 'AUTH_REQUIRED';
    end if;

    v_norm_code := upper(trim(coalesce(p_code, '')));
    if v_norm_code = '' then
        raise exception 'TRIP_NOT_FOUND';
    end if;
    if left(v_norm_code, 1) <> '#' then
        v_norm_code := '#' || v_norm_code;
    end if;

    v_norm_role := case
        when p_role in ('MOVING_VEHICLE', 'STATIONARY_HOST', 'WALKING_TRANSIT') then p_role
        else 'MOVING_VEHICLE'
    end;

    select *
      into v_trip
      from public.trips
     where upper(invite_code) = v_norm_code
       and status = 'ACTIVE'
     limit 1;

    if not found then
        raise exception 'TRIP_NOT_FOUND';
    end if;

    insert into public.participants (
        trip_id,
        user_id,
        display_name,
        vehicle_or_status_label,
        role,
        is_sharing_location
    )
    values (
        v_trip.id,
        v_uid,
        coalesce(nullif(trim(p_name), ''), 'Participante'),
        coalesce(nullif(trim(p_label), ''), 'Veículo'),
        v_norm_role,
        true
    )
    on conflict (trip_id, user_id) do update
        set display_name = excluded.display_name,
            vehicle_or_status_label = excluded.vehicle_or_status_label,
            role = excluded.role,
            is_sharing_location = true
    returning * into v_participant;

    return v_participant;
end;
$$;

-- 6b. RPC segura para qualquer membro da sala confirmar um Ponto de Reencontro para o grupo
create or replace function public.confirm_trip_meeting_point(
    p_trip_id uuid,
    p_name text,
    p_address text default '',
    p_point text default 'SRID=4326;POINT(0 0)'
)
returns public.meeting_points
language plpgsql
security definer
set search_path = public
as $$
declare
    v_uid uuid := auth.uid();
    v_mp public.meeting_points;
begin
    if v_uid is null then
        raise exception 'AUTH_REQUIRED';
    end if;

    if not public.is_trip_member(p_trip_id) then
        raise exception 'FORBIDDEN';
    end if;

    insert into public.meeting_points (
        trip_id,
        name,
        address,
        point,
        proposed_by
    )
    values (
        p_trip_id,
        coalesce(nullif(trim(p_name), ''), 'Ponto de Convergência'),
        coalesce(trim(p_address), ''),
        p_point::geography,
        v_uid
    )
    returning * into v_mp;

    update public.trips
       set selected_meeting_point_id = v_mp.id
     where id = p_trip_id;

    return v_mp;
end;
$$;

-- 6c. RPC segura para limpar o Ponto de Reencontro selecionado na viagem
create or replace function public.clear_trip_meeting_point(p_trip_id uuid)
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
    if auth.uid() is null then
        raise exception 'AUTH_REQUIRED';
    end if;

    if not public.is_trip_member(p_trip_id) then
        raise exception 'FORBIDDEN';
    end if;

    update public.trips
       set selected_meeting_point_id = null
     where id = p_trip_id;
end;
$$;

-- 7. Função Geoespacial: Verifica quais participantes em movimento ultrapassaram o max_separation_meters
create or replace function public.check_trip_separation(p_trip_id uuid, p_leader_participant_id uuid)
returns table (
    participant_id uuid,
    display_name text,
    distance_meters double precision,
    exceeded_threshold boolean
)
language sql
security definer
set search_path = public
as $$
    with leader as (
        select l.coords, t.max_separation_meters
        from public.participant_locations l
        join public.trips t on t.id = l.trip_id
        where l.trip_id = p_trip_id
          and l.participant_id = p_leader_participant_id
          and public.is_trip_member(p_trip_id)
    )
    select
        p.id as participant_id,
        p.display_name,
        ST_Distance(pl.coords, leader.coords) as distance_meters,
        not ST_DWithin(pl.coords, leader.coords, leader.max_separation_meters) as exceeded_threshold
    from public.participant_locations pl
    join public.participants p on p.id = pl.participant_id
    cross join leader
    where pl.trip_id = p_trip_id
      and public.is_trip_member(p_trip_id)
      and p.is_sharing_location = true
      and p.role != 'STATIONARY_HOST'
      and p.id != p_leader_participant_id;
$$;

-- 8. Habilitar Supabase Realtime para propagação de posições, participantes e pontos de encontro ao vivo
alter table public.trips replica identity full;
alter table public.participants replica identity full;
alter table public.participant_locations replica identity full;
alter table public.meeting_points replica identity full;

-- 4c. Tabela opcional de histórico de avisos rápidos do comboio (abastecimento, trânsito, paradas e chegadas)
create table if not exists public.trip_quick_signals (
    id uuid primary key default gen_random_uuid(),
    trip_id uuid not null references public.trips(id) on delete cascade,
    participant_id uuid not null references public.participants(id) on delete cascade,
    sender_name text not null,
    signal_type text not null,
    created_at timestamptz not null default now()
);

alter table public.trip_quick_signals replica identity full;

do $$
begin
    if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'trip_quick_signals'
    ) then
        alter publication supabase_realtime add table public.trip_quick_signals;
    end if;
end $$;

do $$
begin
    if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'trips'
    ) then
        alter publication supabase_realtime add table public.trips;
    end if;
    if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'participants'
    ) then
        alter publication supabase_realtime add table public.participants;
    end if;
    if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'participant_locations'
    ) then
        alter publication supabase_realtime add table public.participant_locations;
    end if;
    if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'meeting_points'
    ) then
        alter publication supabase_realtime add table public.meeting_points;
    end if;
end $$;

-- 9. Políticas de Acesso RLS (Row Level Security) restritas a auth.uid() e membros da sala
alter table public.trips enable row level security;
alter table public.participants enable row level security;
alter table public.participant_locations enable row level security;
alter table public.user_profiles enable row level security;
alter table public.meeting_points enable row level security;

-- Remover políticas permissivas antigas (caso existam) e versões anteriores
drop policy if exists "Permitir leitura pública ou autenticada de viagens" on public.trips;
drop policy if exists "Permitir criação de viagens" on public.trips;
drop policy if exists "Permitir atualização de viagens" on public.trips;
drop policy if exists "trips_select" on public.trips;
drop policy if exists "trips_insert" on public.trips;
drop policy if exists "trips_update" on public.trips;

create policy "trips_select"
    on public.trips for select
    using (creator_id = auth.uid() or public.is_trip_member(id));

create policy "trips_insert"
    on public.trips for insert
    with check (auth.uid() is not null and creator_id = auth.uid());

create policy "trips_update"
    on public.trips for update
    using (creator_id = auth.uid())
    with check (creator_id = auth.uid());

create policy "trips_delete"
    on public.trips for delete
    using (creator_id = auth.uid());

drop policy if exists "Permitir leitura pública ou autenticada de participantes" on public.participants;
drop policy if exists "Permitir inserção de participantes" on public.participants;
drop policy if exists "Permitir atualização de participantes" on public.participants;
drop policy if exists "Permitir saída de participantes" on public.participants;
drop policy if exists "participants_select" on public.participants;
drop policy if exists "participants_insert" on public.participants;
drop policy if exists "participants_update" on public.participants;
drop policy if exists "participants_delete" on public.participants;

create policy "participants_select"
    on public.participants for select
    using (public.is_trip_member(trip_id));

create policy "participants_insert"
    on public.participants for insert
    with check (
        auth.uid() is not null
        and user_id = auth.uid()
        and (
            exists (select 1 from public.trips t where t.id = trip_id and t.creator_id = auth.uid())
            or public.is_trip_member(trip_id)
        )
    );

create policy "participants_update"
    on public.participants for update
    using (user_id = auth.uid())
    with check (user_id = auth.uid());

create policy "participants_delete"
    on public.participants for delete
    using (
        user_id = auth.uid()
        or exists (select 1 from public.trips t where t.id = trip_id and t.creator_id = auth.uid())
    );

drop policy if exists "Permitir leitura pública ou autenticada de localizações" on public.participant_locations;
drop policy if exists "Permitir inserção e atualização de localizações" on public.participant_locations;
drop policy if exists "locations_select" on public.participant_locations;
drop policy if exists "locations_write" on public.participant_locations;

create policy "locations_select"
    on public.participant_locations for select
    using (
        public.is_trip_member(trip_id)
        and exists (
            select 1
            from public.participants p
            where p.id = participant_id
              and p.is_sharing_location = true
        )
    );

create policy "locations_write"
    on public.participant_locations for all
    using (
        participant_id in (
            select p.id from public.participants p where p.user_id = auth.uid()
        )
    )
    with check (
        participant_id in (
            select p.id from public.participants p where p.user_id = auth.uid()
        )
    );

drop policy if exists "meeting_points_select" on public.meeting_points;
drop policy if exists "meeting_points_insert" on public.meeting_points;

create policy "meeting_points_select"
    on public.meeting_points for select
    using (public.is_trip_member(trip_id));

create policy "meeting_points_insert"
    on public.meeting_points for insert
    with check (public.is_trip_member(trip_id) and proposed_by = auth.uid());

drop policy if exists "Permitir leitura pública ou autenticada de perfis" on public.user_profiles;
drop policy if exists "Permitir inserção de perfis" on public.user_profiles;
drop policy if exists "Permitir atualização de perfis" on public.user_profiles;
drop policy if exists "profiles_rw" on public.user_profiles;

create policy "profiles_rw"
    on public.user_profiles for all
    using (user_id = auth.uid())
    with check (user_id = auth.uid());

alter table public.trip_quick_signals enable row level security;

drop policy if exists "trip_quick_signals_select" on public.trip_quick_signals;
drop policy if exists "trip_quick_signals_insert" on public.trip_quick_signals;

create policy "trip_quick_signals_select"
    on public.trip_quick_signals for select
    using (public.is_trip_member(trip_id));

create policy "trip_quick_signals_insert"
    on public.trip_quick_signals for insert
    with check (
        public.is_trip_member(trip_id)
        and participant_id in (
            select p.id from public.participants p where p.user_id = auth.uid()
        )
    );
