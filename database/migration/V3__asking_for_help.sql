-- Part 1: the public pages and the chatbot (steps 1 and 2 of the customer's journey).
-- Sales and Marketing gets the home, the request and the notes. Customer Service gets the chatbot's
-- counts, the help articles and the questions from the contact form. Technology gets the company's
-- clock and the test inbox. The statuses of a request are shared by every department.

-- ---------------------------------------------------------------- Sales and Marketing

-- A phone number is always saved the same way, so the same number can be found again.
alter table customers
    add constraint customers_phone_shape check (phone ~ '^[0-9]{3}-[0-9]{3}-[0-9]{4}$');
create unique index customers_phone_key on customers (phone);
comment on table customers is 'Sales and Marketing: a customer. One customer for each email address, and for each phone number.';

create table homes (
    id            bigint generated always as identity primary key,
    customer_id   bigint not null references customers (id),
    address       text,
    zip_code      text   not null check (zip_code ~ '^[0-9]{5}$'),
    owns_or_rents text   check (owns_or_rents in ('Owns', 'Rents')),
    kind          text
);
create index homes_customer on homes (customer_id);
comment on table homes is 'Sales and Marketing: a home. The chatbot asks only for the zip code. The address can stay empty until the customer signs.';

create table requests (
    id          bigint generated always as identity primary key,
    customer_id bigint      not null references customers (id),
    home_id     bigint      not null references homes (id),
    picked      text        not null,
    asked_at    timestamptz not null,
    heard_from  text,
    owner_id    bigint      references people (id),
    call_at     timestamptz
);
create index requests_customer on requests (customer_id);
comment on table requests is 'Sales and Marketing: a project in one home. What they picked in the chatbot, when, how they heard about us, who has it now, and the agreed time for a call.';

create table notes (
    id          bigint generated always as identity primary key,
    customer_id bigint      not null references customers (id),
    note        text        not null,
    written_by  bigint      references people (id),
    written_at  timestamptz not null
);
create index notes_customer on notes (customer_id);
comment on table notes is 'Sales and Marketing: something worth remembering about a customer. When nobody wrote it, the website did.';

-- ---------------------------------------------------------------- Shared by every department

create table statuses (
    id          bigint generated always as identity primary key,
    request_id  bigint      not null references requests (id),
    status      text        not null check (btrim(status) <> ''),
    since       timestamptz not null,
    who_has_it  bigint      references people (id),
    waiting_for text,
    reason      text,
    -- "Closed" always has a reason, and only "Closed" has one.
    check ((status = 'Closed') = (reason is not null and btrim(reason) <> ''))
);
create index statuses_request on statuses (request_id, id);
comment on table statuses is 'Shared: one moment of a request. Its status, since when, who has it, who we wait for, and the reason if it is closed. Never changed or deleted.';

create trigger statuses_never_change
    before update or delete on statuses
    for each row execute function refuse_change();

-- ---------------------------------------------------------------- Customer Service

create table service_area (
    zip_code text primary key check (zip_code ~ '^[0-9]{5}$')
);
comment on table service_area is 'Customer Service: a zip code we serve.';

create table chats (
    id           bigint generated always as identity primary key,
    opened_at    timestamptz not null,
    left_details boolean     not null default false
);
comment on table chats is 'Customer Service: someone who opened the chatbot. If they leave no details, this count is all we keep.';

create table outside_area (
    id       bigint generated always as identity primary key,
    zip_code text        not null check (zip_code ~ '^[0-9]{5}$'),
    asked_at timestamptz not null
);
comment on table outside_area is 'Customer Service: someone we don''t serve yet. Only the zip code is saved.';

create table help_articles (
    id         integer generated always as identity primary key,
    slug       text     not null unique check (slug ~ '^[a-z0-9-]+$'),
    title      text     not null,
    category   text     not null,
    summary    text     not null,
    body       text     not null,
    keywords   text     not null default '',
    position   smallint not null,
    updated_on date     not null
);
comment on table help_articles is 'Customer Service: an article in the help center. Paragraphs of the text are separated by an empty line.';

create table tickets (
    id            bigint generated always as identity primary key,
    customer_id   bigint      references customers (id),
    request_id    bigint      references requests (id),
    name          text        not null,
    email         text        not null,
    department_id smallint    not null references departments (id),
    link          text        not null unique,
    opened_at     timestamptz not null
);
comment on table tickets is 'Customer Service: a question or a problem. From the contact form we don''t know who is asking, so the customer stays empty. The link is the secret part of the address of its page.';

create table ticket_statuses (
    id          bigint generated always as identity primary key,
    ticket_id   bigint      not null references tickets (id),
    status      text        not null check (status in ('New', 'Answered', 'Solved', 'Closed')),
    since       timestamptz not null,
    who_has_it  bigint      references people (id),
    waiting_for text,
    reason      text,
    check ((status = 'Closed') = (reason is not null and btrim(reason) <> ''))
);
create index ticket_statuses_ticket on ticket_statuses (ticket_id, id);
comment on table ticket_statuses is 'Customer Service: one moment of a ticket. Never changed or deleted.';

create trigger ticket_statuses_never_change
    before update or delete on ticket_statuses
    for each row execute function refuse_change();

create table messages (
    id         bigint generated always as identity primary key,
    ticket_id  bigint      not null references tickets (id),
    written_by bigint      references people (id),
    text       text        not null check (btrim(text) <> ''),
    written_at timestamptz not null
);
create index messages_ticket on messages (ticket_id, id);
comment on table messages is 'Customer Service: one message in a ticket. When nobody of ours wrote it, the customer did.';

-- ---------------------------------------------------------------- Technology

create table company_day (
    id            smallint primary key check (id = 1),
    ahead_seconds bigint   not null default 0,
    started_as    text
);
insert into company_day (id) values (1);
comment on table company_day is 'Technology: the company''s date. Only for teaching: the company''s time is this computer''s time plus ahead_seconds, so a class can move to the next day. started_as is the demo state it last started in.';

create table emails (
    id          bigint generated always as identity primary key,
    customer_id bigint      references customers (id),
    request_id  bigint      references requests (id),
    kind        text        not null,
    about       text,
    address     text        not null,
    subject     text        not null,
    body        text        not null,
    link        text,
    sent_at     timestamptz not null,
    -- A follow-up about the same thing is sent only once.
    unique (kind, about)
);
create index emails_customer on emails (customer_id);
comment on table emails is 'Technology: an email we sent. A test inbox: nothing ever leaves the computer.';

-- Starting the demo over (DemoStateService in the backend) empties what customers created.
-- Rows in statuses and ticket_statuses refuse UPDATE and DELETE, so it uses TRUNCATE, which row
-- triggers do not stop. That is the one deliberate way through, and only the demo uses it.
-- The history is never emptied.
