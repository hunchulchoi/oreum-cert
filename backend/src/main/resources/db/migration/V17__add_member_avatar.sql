alter table members add column avatar_object_key varchar(255);
alter table members add column avatar_content_type varchar(50);

comment on column members.avatar_object_key is 'Private storage object key for the member profile photo.';
comment on column members.avatar_content_type is 'Sanitized content type of the stored profile photo.';
