alter table photo_records add column content_hash varchar(64);

create index idx_photo_records_content_hash on photo_records (content_hash);

comment on column photo_records.content_hash is 'SHA-256 of original upload bytes; duplicate signal only, not proof of visit.';
