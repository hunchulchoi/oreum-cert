create table members (
    user_ref varchar(100) primary key,
    status varchar(30) not null default 'ACTIVE',
    suspension_reason text,
    suspended_at timestamptz,
    created_at timestamptz not null default clock_timestamp(),
    updated_at timestamptz not null default clock_timestamp()
);

create index idx_members_status on members (status);

comment on table members is 'Member profile and account access status.';
comment on column members.status is 'Account status: ACTIVE or SUSPENDED.';

-- Seed demo accounts
insert into members (user_ref, status, created_at, updated_at)
values
    ('starter', 'ACTIVE', clock_timestamp(), clock_timestamp()),
    ('suspended-user', 'SUSPENDED', clock_timestamp(), clock_timestamp()),
    ('admin', 'ACTIVE', clock_timestamp(), clock_timestamp())
on conflict (user_ref) do nothing;

-- Backfill any existing user_ref from verifications or location_challenges
insert into members (user_ref, status, created_at, updated_at)
select distinct user_ref, 'ACTIVE', clock_timestamp(), clock_timestamp()
from verifications
on conflict (user_ref) do nothing;
