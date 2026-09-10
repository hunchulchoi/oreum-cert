create table verifications (
    id uuid primary key,
    user_ref varchar(100) not null,
    oreum_id uuid not null references oreums(id),
    status varchar(30) not null,
    last_reason varchar(500),
    updated_at timestamptz not null,
    constraint ck_verifications_status check (status in ('UPLOADED', 'PROCESSING', 'REVIEW_PENDING', 'APPROVED', 'REJECTED'))
);

create index idx_verifications_owner on verifications (user_ref, updated_at desc);
create index idx_verifications_review on verifications (status, updated_at);
