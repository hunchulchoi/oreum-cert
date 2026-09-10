create table badge_reconciliation_locks (
    user_ref varchar(100) primary key
);

create table user_badges (
    user_ref varchar(100) not null,
    threshold integer not null check (threshold in (1, 10, 30, 100)),
    granted_at timestamptz not null,
    primary key (user_ref, threshold)
);

comment on table badge_reconciliation_locks is 'One row per user serializes badge reconciliation during concurrent verification transitions.';
comment on table user_badges is 'Current earned milestone badges, reconciled from distinct approved oreums.';
