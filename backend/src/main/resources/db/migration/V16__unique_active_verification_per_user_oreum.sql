create unique index uq_verifications_active_per_user_oreum
    on verifications (user_ref, oreum_id)
    where status in ('UPLOADED', 'PROCESSING', 'REVIEW_PENDING');
