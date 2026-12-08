-- Where a skill of the profile came from. The default only fills the rows that are already there,
-- which were all entered on the profile. From now on every insert has to say.
alter table user_skills
    add column source text not null default 'PROFILE' check (source in ('PROFILE', 'LEARNING'));

alter table user_skills
    alter column source drop default;
