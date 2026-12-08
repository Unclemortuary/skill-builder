create table accounts (
    id    uuid primary key,
    email text not null unique
);
