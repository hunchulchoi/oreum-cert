create table oreums (
    id uuid primary key,
    slug varchar(80) not null unique,
    name varchar(120) not null,
    region varchar(40) not null,
    difficulty varchar(20) not null,
    theme varchar(40) not null,
    summary varchar(500) not null,
    altitude_meters integer not null check (altitude_meters >= 0),
    featured_rank integer,
    synthetic boolean not null default true,
    created_at timestamptz not null default now()
);

create index idx_oreums_filters on oreums (region, difficulty, theme);
create index idx_oreums_featured on oreums (featured_rank nulls last, name);

create table verification_points (
    id uuid primary key,
    oreum_id uuid not null references oreums(id),
    label varchar(120) not null,
    latitude numeric(9, 6) not null check (latitude between -90 and 90),
    longitude numeric(9, 6) not null check (longitude between -180 and 180),
    radius_meters integer not null check (radius_meters between 10 and 1000),
    policy_version integer not null check (policy_version > 0),
    active boolean not null default true,
    created_at timestamptz not null default now()
);

create unique index uq_verification_points_active_oreum
    on verification_points (oreum_id) where active;

create table location_challenges (
    id uuid primary key,
    user_ref varchar(100) not null,
    oreum_id uuid not null references oreums(id),
    verification_point_id uuid not null references verification_points(id),
    nonce_hash char(64) not null unique,
    expires_at timestamptz not null,
    consumed_at timestamptz,
    idempotency_key varchar(120),
    verdict varchar(30),
    reason_code varchar(40),
    distance_bucket_meters integer,
    accuracy_bucket_meters integer,
    measured_age_seconds bigint,
    policy_version integer,
    version bigint not null default 0,
    created_at timestamptz not null default now(),
    constraint ck_location_challenge_result check (
        (consumed_at is null and verdict is null and idempotency_key is null)
        or
        (consumed_at is not null and verdict is not null and idempotency_key is not null)
    )
);

create index idx_location_challenges_user_oreum on location_challenges (user_ref, oreum_id);
create unique index uq_location_challenges_idempotency
    on location_challenges (user_ref, idempotency_key) where idempotency_key is not null;

comment on table oreums is 'Synthetic demo oreums until customer-owned source data is approved';
comment on column verification_points.latitude is 'Server-owned verification point; never return from the public API';
comment on column verification_points.longitude is 'Server-owned verification point; never return from the public API';
comment on table location_challenges is 'Privacy-minimized location result; raw device coordinates are never persisted';
