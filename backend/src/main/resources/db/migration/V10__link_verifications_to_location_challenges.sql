alter table verifications add column location_challenge_id uuid references location_challenges(id);

create unique index uq_verifications_location_challenge
    on verifications (location_challenge_id)
    where location_challenge_id is not null;
