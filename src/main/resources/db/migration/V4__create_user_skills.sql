create table user_skills (
    account_id uuid        not null references accounts (id) on delete cascade,
    skill_id   integer     not null references skills (id),
    level      text        not null check (level in ('BASIC', 'INTERMEDIATE', 'ADVANCED', 'EXPERT')),
    years      integer     not null check (years between 0 and 50),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    primary key (account_id, skill_id)
);
