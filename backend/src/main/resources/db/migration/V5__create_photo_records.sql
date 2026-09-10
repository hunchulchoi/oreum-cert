create table photo_records (
    id uuid primary key,
    user_ref varchar(100) not null,
    verification_id uuid not null,
    object_key varchar(300) not null unique,
    content_type varchar(40) not null,
    size_bytes bigint not null check (size_bytes between 1 and 10485760),
    uploaded_at timestamptz not null,
    expires_at timestamptz not null,
    constraint ck_photo_records_expiry check (expires_at > uploaded_at)
);

create index idx_photo_records_expiry on photo_records (expires_at);
create index idx_photo_records_owner on photo_records (user_ref, verification_id);
comment on table photo_records is 'Private photo metadata only: no source filename, EXIF or raw location is retained.';
