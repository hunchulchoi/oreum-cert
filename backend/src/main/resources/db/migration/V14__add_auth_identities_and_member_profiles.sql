alter table members add column role varchar(30) not null default 'MEMBER';
alter table members add column display_name varchar(100);
alter table members add column withdrawn_at timestamptz;

update members set role = 'ADMIN' where user_ref = 'admin';

create table external_identities (
    id uuid primary key,
    provider varchar(20) not null,
    provider_subject varchar(255) not null,
    user_ref varchar(100) not null references members(user_ref),
    created_at timestamptz not null default clock_timestamp(),
    constraint uq_external_identity_provider_subject unique (provider, provider_subject)
);

insert into external_identities (id, provider, provider_subject, user_ref, created_at)
values
    ('00000000-0000-0000-0000-000000000014', 'DEMO', 'starter', 'starter', clock_timestamp()),
    ('00000000-0000-0000-0000-000000000015', 'DEMO', 'admin', 'admin', clock_timestamp())
on conflict (provider, provider_subject) do nothing;

comment on table external_identities is 'Provider subject to internal member mapping. DEMO is explicit mock login; KAKAO/NAVER require real OAuth adapters.';
