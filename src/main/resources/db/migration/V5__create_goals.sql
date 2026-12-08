-- One goal per account. Only ids are stored: the names come from the catalog when a goal is read.
create table goals (
    account_id uuid        primary key references accounts (id) on delete cascade,
    summary    text        check (char_length(summary) <= 2000),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table goal_roles (
    account_id uuid not null references goals (account_id) on delete cascade,
    role_id    text not null references roles (id),
    primary key (account_id, role_id)
);

create table goal_stacks (
    account_id uuid not null references goals (account_id) on delete cascade,
    stack_id   text not null references stacks (id),
    primary key (account_id, stack_id)
);

-- The final skill list, with the parents of every skill
create table goal_skills (
    account_id uuid    not null references goals (account_id) on delete cascade,
    skill_id   integer not null references skills (id),
    primary key (account_id, skill_id)
);
