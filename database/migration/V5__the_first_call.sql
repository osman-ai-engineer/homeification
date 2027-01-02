-- Part 2: the first call and the requirements (step 3 of the customer's journey).
-- Sales and Marketing gets the calls, the requirements, what the customer asks for, and the rooms.
-- Product and Services gets the outlet guide. Security gets the links with which a customer chooses a password.

-- ---------------------------------------------------------------- Sales and Marketing

-- The agreed time for a call is kept twice: as a time (call_at, from part 1), and in the customer's
-- own words, such as "Thursday, lunchtime".
alter table requests
    add column call_words text;

create table calls (
    id         bigint generated always as identity primary key,
    request_id bigint      not null references requests (id),
    called_by  bigint      not null references people (id),
    called_at  timestamptz not null,
    answered   boolean     not null,
    about      text        not null check (btrim(about) <> '')
);
create index calls_request on calls (request_id, id);
comment on table calls is 'Sales and Marketing: a phone call. Who called, when, whether the customer answered, and what it was about.';

create table requirements (
    id             bigint generated always as identity primary key,
    request_id     bigint      not null unique references requests (id),
    own_words      text        not null check (btrim(own_words) <> ''),
    what_else      text,
    plugs_off      text,
    never_off      text,
    counts         text        not null,
    first_check    text        not null check (first_check in ('Customer', 'Visit')),
    -- The requirements are saved only when the customer said "Yes" to the read-back.
    said_yes       boolean     not null check (said_yes),
    confirmed_by   bigint      not null references people (id),
    confirmed_at   timestamptz not null
);
comment on table requirements is 'Sales and Marketing: what was confirmed on the first call. Their own words, which plugs go off by themselves, what must never go off, and who does the first check. Saved only after the customer said yes.';

create table wants (
    id         bigint generated always as identity primary key,
    request_id bigint   not null references requests (id),
    position   smallint not null,
    what       text     not null check (btrim(what) <> ''),
    how_to_try text     not null check (btrim(how_to_try) <> ''),
    unique (request_id, position)
);
comment on table wants is 'Sales and Marketing: one thing the customer asked for, and how they try it at the end. The test list is made from these.';

create table rooms (
    id         bigint generated always as identity primary key,
    home_id    bigint   not null references homes (id),
    position   smallint not null,
    name       text     not null check (btrim(name) <> ''),
    outside    boolean  not null default false,
    outlets    integer  check (outlets >= 0),
    lights     integer  check (lights >= 0),
    plugged_in text,
    to_control text,
    unique (home_id, position)
);
create unique index rooms_name_key on rooms (home_id, lower(name));
comment on table rooms is 'Sales and Marketing: a room, or a yard. The outlets, the lights and what is plugged in stay empty until the customer has counted them.';

-- A note can come from the customer, such as the answer to "When is a good time?".
alter table notes
    add column from_customer boolean not null default false,
    add constraint notes_one_writer check (not (from_customer and written_by is not null));

-- ---------------------------------------------------------------- Product and Services

create table outlet_guide (
    id        integer generated always as identity primary key,
    name      text     not null check (btrim(name) <> ''),
    behaviour text     not null check (behaviour in ('Always on', 'Switches itself off', 'Can go off by itself')),
    position  smallint not null
);
create unique index outlet_guide_name_key on outlet_guide (lower(name));
comment on table outlet_guide is 'Product and Services: a kind of machine, and whether it stays on, switches itself off, or can go off by itself. Every sales specialist gives the same advice from it.';

-- ---------------------------------------------------------------- Security

-- An account made for a customer has no password yet: the customer chooses one with a link.
alter table accounts
    add column password_chosen boolean not null default true;

create table account_links (
    id         bigint generated always as identity primary key,
    account_id bigint      not null references accounts (id),
    token_hash text        not null unique,
    created_at timestamptz not null,
    expires_at timestamptz not null,
    used_at    timestamptz
);
create index account_links_account on account_links (account_id);
comment on table account_links is 'Security: a link to choose a password. It works once, and only for a limited time. Only a fingerprint of the link is kept.';

-- ---------------------------------------------------------------- Technology

-- The history outlives the accounts it mentions. A customer's account made during the demo is
-- removed when the demo starts over, and the lines about what that customer did stay, with their name.
alter table history
    drop constraint history_account_id_fkey;
