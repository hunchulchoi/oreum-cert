update oreums
set featured_rank = 1000 + right(slug, 3)::integer
where featured_rank is null;

alter table oreums
    alter column featured_rank set not null;
