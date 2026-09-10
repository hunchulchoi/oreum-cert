create table verification_audit_records (
    id uuid primary key,
    verification_id uuid not null references verifications(id),
    from_status varchar(30) not null,
    to_status varchar(30) not null,
    actor_ref varchar(100) not null,
    reason varchar(500),
    created_at timestamptz not null
);
create index idx_verification_audit_records_verification on verification_audit_records (verification_id, created_at);
