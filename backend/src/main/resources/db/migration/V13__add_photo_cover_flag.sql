alter table photo_records add column is_cover boolean not null default false;

with ranked_photos as (
    select id, row_number() over (partition by verification_id order by uploaded_at asc, id asc) as row_number
    from photo_records
)
update photo_records photo
set is_cover = true
from ranked_photos ranked
where photo.id = ranked.id and ranked.row_number = 1;

create unique index uq_photo_records_one_cover_per_verification
    on photo_records (verification_id) where is_cover;

comment on column photo_records.is_cover is 'Exactly one user-selected representative photo per verification upload batch.';
