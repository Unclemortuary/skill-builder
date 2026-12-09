-- The onboarding chat with the profile agent: one per account, kept after onboarding
create table onboarding_chats (
    account_id   uuid        primary key references accounts (id) on delete cascade,
    status       text        not null check (status in ('OPEN', 'DONE', 'FAILED')),
    -- The one attachment. All three are empty when there is none.
    file_name    text,
    file_content bytea,
    file_pages   integer,
    created_at   timestamptz not null default now(),
    check ((file_name is null) = (file_content is null) and (file_name is null) = (file_pages is null))
);

create table onboarding_messages (
    id         bigint      generated always as identity primary key,
    account_id uuid        not null references onboarding_chats (account_id) on delete cascade,
    created_at timestamptz not null default now(),
    role       text        not null check (role in ('USER', 'AGENT')),
    text       text        not null check (role = 'AGENT' or char_length(text) <= 10000),
    -- The draft the agent sent with its closing message, so that a reload can show it again
    skills     jsonb       check (skills is null or role = 'AGENT')
);

create index onboarding_messages_account on onboarding_messages (account_id, id);
-- The daily limit counts the user messages of the day
create index onboarding_messages_user_created on onboarding_messages (created_at) where role = 'USER';
