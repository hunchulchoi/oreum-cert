alter table oreums add column status varchar(20) not null default 'ACTIVE';
create index idx_oreums_status on oreums (status);

comment on column oreums.status is 'Lifecycle status: ACTIVE, HIDDEN, RETIRED';
