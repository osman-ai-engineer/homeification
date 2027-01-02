-- Part 0: the foundation.
-- People's tables say who works here and which roles they fill.
-- Security's tables say who can sign in and what each role may do.
-- One table from Sales and Marketing (customers) and one from Technology (history) are needed already.

-- ---------------------------------------------------------------- People

create table departments (
    id       smallint primary key,
    key      text     not null unique,
    name     text     not null unique,
    position smallint not null unique
);
comment on table departments is 'People: a department. Position 0 is Executive Leadership; 1 to 10 are the ten departments in order.';

create table teams (
    id            integer generated always as identity primary key,
    department_id smallint not null references departments (id),
    key           text     not null unique,
    name          text     not null,
    unique (department_id, name)
);
comment on table teams is 'People: a team, one part of a department''s work.';

create table generic_roles (
    id           smallint primary key,
    key          text     not null unique,
    name         text     not null unique,
    level        smallint not null unique,
    promoted_to  smallint references generic_roles (id),
    what_it_does text     not null
);
comment on table generic_roles is 'People: one of the seven generic roles. Level 1 is the founder, level 7 the associate.';

create table roles (
    id                   integer generated always as identity primary key,
    department_id        smallint not null references departments (id),
    team_id              integer  references teams (id),
    generic_role_id      smallint not null references generic_roles (id),
    key                  text     not null unique,
    title                text     not null unique,
    hourly_pay_from_cents integer check (hourly_pay_from_cents > 0),
    hourly_pay_to_cents   integer check (hourly_pay_to_cents >= hourly_pay_from_cents)
);
comment on table roles is 'People: a generic role in a team. A title is the team and the role. Chiefs, the CEO and the founder have no team.';

create table people (
    id                bigint generated always as identity primary key,
    first_name        text not null,
    last_name         text not null,
    address           text,
    phone             text,
    work_email        text not null,
    emergency_contact text
);
create unique index people_work_email_key on people (lower(work_email));
comment on table people is 'People: a person who works for us. Private: address, phone and emergency contact.';

create table role_assignments (
    id          bigint generated always as identity primary key,
    person_id   bigint  not null references people (id),
    role_id     integer not null references roles (id),
    starts_on   date    not null,
    ends_on     date    check (ends_on >= starts_on),
    approved_by bigint  references people (id),
    check (approved_by is null or approved_by <> person_id)
);
create index role_assignments_person on role_assignments (person_id);
comment on table role_assignments is 'People: a person filling a role. The only place where people and roles meet. A promotion is a new row. Nobody approves their own.';

-- ---------------------------------------------------------------- Sales and Marketing

create table customers (
    id         bigint generated always as identity primary key,
    first_name text not null,
    last_name  text not null,
    phone      text not null,
    email      text not null
);
create unique index customers_email_key on customers (lower(email));
comment on table customers is 'Sales and Marketing: a customer. One customer for each email address.';

-- ---------------------------------------------------------------- Security

create table accounts (
    id            bigint generated always as identity primary key,
    person_id     bigint unique references people (id),
    customer_id   bigint unique references customers (id),
    email         text    not null,
    password_hash text    not null,
    open          boolean not null default true,
    created_at    timestamptz not null default now(),
    check ((person_id is null) <> (customer_id is null))
);
create unique index accounts_email_key on accounts (lower(email));
comment on table accounts is 'Security: a person or a customer who can sign in. The password is kept scrambled, never as text.';

create table demo_accounts (
    account_id    bigint   primary key references accounts (id),
    key           text     not null unique,
    label         text     not null,
    what_it_opens text     not null,
    position      smallint not null unique
);
comment on table demo_accounts is 'Security: an account the sign-in page shows as a "Try as" button. The admin account is never here.';

create table sessions (
    id         bigint generated always as identity primary key,
    account_id bigint      not null references accounts (id),
    token_hash text        not null unique,
    created_at timestamptz not null default now(),
    expires_at timestamptz not null,
    ended_at   timestamptz
);
create index sessions_account on sessions (account_id);
comment on table sessions is 'Security: someone who is signed in. Only a fingerprint of the session token is kept.';

create table role_access (
    role_id    integer not null references roles (id),
    permission text    not null,
    primary key (role_id, permission)
);
comment on table role_access is 'Security: one thing a role may see or do.';

-- ---------------------------------------------------------------- Technology

create table history (
    id          bigint generated always as identity primary key,
    account_id  bigint references accounts (id),
    who         text        not null,
    role_title  text,
    what        text        not null,
    record      text,
    happened_at timestamptz not null default now()
);
create index history_happened_at on history (happened_at desc);
comment on table history is 'Technology: one thing someone did. Never changed or deleted.';

create function refuse_change() returns trigger language plpgsql as $$
begin
    raise exception 'Rows in % are never changed or deleted. Add a new row.', tg_table_name;
end $$;

create trigger history_never_changes
    before update or delete on history
    for each row execute function refuse_change();
