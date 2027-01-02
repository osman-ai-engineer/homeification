-- Part 7: tickets, refunds and "Are you happy with your home?" (steps 8 and 9 of the customer's journey).
-- Customer Service gets the tickets of its customers, the support packages they have, their answers
-- and the lessons it tells the other departments. Product and Services gets the packages we offer.

-- ---------------------------------------------------------------- Customer Service: tickets

-- "Maya's message becomes a ticket. It's on her record." A ticket from the customer's own page knows
-- its customer and its request. One from the contact form knows neither.
alter table tickets
    add column owner_id bigint references people (id),
    add column kind     text not null default 'Question'
        check (kind in ('Question', 'Something we installed', 'Not happy'));
comment on column tickets.owner_id is 'Who has the ticket now. A status row keeps who had it then.';
comment on column tickets.kind is 'What it is about. "Something we installed" is a warranty problem: a customer can always reach a person about one.';

alter table tickets
    add constraint tickets_customer_and_request check ((customer_id is null) = (request_id is null));
create index tickets_customer on tickets (customer_id, id);

-- A ticket is never about someone else's home: its request is its customer's own.
create function tickets_guard() returns trigger language plpgsql as $$
begin
    if tg_op = 'DELETE' then
        raise exception 'Rows in tickets are never deleted.';
    end if;
    if tg_op = 'UPDATE' and (new.customer_id is distinct from old.customer_id or new.request_id is distinct from old.request_id
            or new.name <> old.name or new.email <> old.email or new.link <> old.link or new.opened_at <> old.opened_at
            or new.kind <> old.kind) then
        raise exception 'Who asked, and about which home, is never changed. Only who has the ticket changes.';
    end if;
    if new.request_id is not null and not exists (
            select 1 from requests r where r.id = new.request_id and r.customer_id = new.customer_id) then
        raise exception 'A ticket is about its own customer''s request.';
    end if;
    return new;
end $$;

create trigger tickets_are_kept
    before insert or update or delete on tickets
    for each row execute function tickets_guard();

-- A message is never changed or deleted: the whole conversation stays in the ticket.
create trigger messages_never_change
    before update or delete on messages
    for each row execute function refuse_change();

-- "I'll call you": a call about a ticket is a call like every other, and it says which ticket.
alter table calls
    add column ticket_id bigint references tickets (id);
comment on column calls.ticket_id is 'The ticket this call was about, when Customer Service made it.';

create function calls_guard() returns trigger language plpgsql as $$
begin
    if new.ticket_id is not null and not exists (
            select 1 from tickets t where t.id = new.ticket_id and t.request_id = new.request_id) then
        raise exception 'A call about a ticket is saved on that ticket''s own request.';
    end if;
    return new;
end $$;

create trigger calls_about_their_own_ticket
    before insert on calls
    for each row execute function calls_guard();

-- A fix that comes from a ticket belongs to that ticket's request.
create function fixes_ticket_guard() returns trigger language plpgsql as $$
begin
    if new.ticket_id is not null and not exists (
            select 1 from tickets t where t.id = new.ticket_id and t.request_id = new.request_id) then
        raise exception 'A fix from a ticket is for that ticket''s own request.';
    end if;
    return new;
end $$;

create trigger fixes_of_their_own_ticket
    before insert on fixes
    for each row execute function fixes_ticket_guard();

-- "One ticket helps the next customer. Sam tells Operations and Product and Services what happened."
create table lessons (
    id            bigint generated always as identity primary key,
    -- One lesson for a ticket.
    ticket_id     bigint      not null unique references tickets (id),
    what_happened text        not null check (btrim(what_happened) <> ''),
    what_we_do    text        not null check (btrim(what_we_do) <> ''),
    told_by       bigint      not null references people (id),
    told_at       timestamptz not null
);
comment on table lessons is 'Customer Service: what a ticket taught us, told to Operations and to Product and Services. Never changed or deleted.';

create trigger lessons_never_change
    before update or delete on lessons
    for each row execute function refuse_change();

create table lesson_taken_up (
    id            bigint generated always as identity primary key,
    lesson_id     bigint      not null references lessons (id),
    department_id smallint    not null references departments (id),
    taken_by      bigint      not null references people (id),
    taken_at      timestamptz not null,
    -- A department takes a lesson up once.
    unique (lesson_id, department_id)
);
comment on table lesson_taken_up is 'Customer Service: a department that took a lesson up, who said so, and when. Never changed or deleted.';

create trigger lesson_taken_up_never_change
    before update or delete on lesson_taken_up
    for each row execute function refuse_change();

-- ---------------------------------------------------------------- Product and Services: the packages we offer

create table package_guide (
    id             smallint generated always as identity primary key,
    key            text     not null unique check (key ~ '^[a-z-]+$'),
    name           text     not null unique check (btrim(name) <> ''),
    -- What it costs a month.
    price_cents    bigint   not null check (price_cents > 0),
    what_is_in_it  text     not null check (btrim(what_is_in_it) <> ''),
    -- "Care is answered first", and has a review call once a year.
    answered_first boolean  not null default false,
    yearly_review  boolean  not null default false,
    position       smallint not null unique
);
comment on table package_guide is 'Product and Services: a support package we offer. Its name, what is in it, and its price a month. Without a package a customer still has the help articles and the 12-month warranty.';

insert into package_guide (key, name, price_cents, what_is_in_it, answered_first, yearly_review, position) values
    ('plus', 'Plus', 1200, 'Personal help from a Customer Service team member, and help changing a routine, on the ticket''s page or by phone', false, false, 1),
    ('care', 'Care', 2500, 'The same as Plus, answered first, and a yearly review call', true, true, 2);

-- ---------------------------------------------------------------- Customer Service: the packages customers have

create table packages (
    id             bigint generated always as identity primary key,
    customer_id    bigint      not null references customers (id),
    package_id     smallint    not null references package_guide (id),
    -- The name and the price as they were when the customer took it.
    name           text        not null check (btrim(name) <> ''),
    price_cents    bigint      not null check (price_cents > 0),
    started_at     timestamptz not null,
    -- The last day the months paid so far cover.
    paid_until     date        not null,
    -- Care: when the next yearly review call is due.
    next_review_on date,
    ended_at       timestamptz
);
-- A customer has one package at a time, whatever the code does.
create unique index packages_one_at_a_time on packages (customer_id) where ended_at is null;
create index packages_customer on packages (customer_id, id);
comment on table packages is 'Customer Service: a support package a customer has. Which one, its price a month, from when, until when it is paid, and when it was stopped.';

-- A package keeps what the customer took. Only how far it is paid, the next review and its end change,
-- and a package that was stopped never changes again.
create function packages_guard() returns trigger language plpgsql as $$
begin
    if tg_op = 'DELETE' then
        raise exception 'Rows in packages are never deleted.';
    end if;
    if old.ended_at is not null then
        raise exception 'A package that was stopped is never changed. The customer takes a new one.';
    end if;
    if new.customer_id <> old.customer_id or new.package_id <> old.package_id or new.name <> old.name
            or new.price_cents <> old.price_cents or new.started_at <> old.started_at then
        raise exception 'What a customer took is never changed. Stop the package, and add a new one.';
    end if;
    if new.paid_until < old.paid_until then
        raise exception 'A month that is paid stays paid.';
    end if;
    return new;
end $$;

create trigger packages_are_kept
    before update or delete on packages
    for each row execute function packages_guard();

-- "A simple record of months paid": one row for each month a customer paid for.
create table package_payments (
    id         bigint generated always as identity primary key,
    package_id bigint not null references packages (id),
    -- The pretend payment that paid this month. A payment pays one month.
    payment_id bigint not null unique references payments (id),
    from_day   date   not null,
    until_day  date   not null,
    check (until_day >= from_day)
);
create index package_payments_package on package_payments (package_id, id);
comment on table package_payments is 'Customer Service: a month of a support package that a customer paid, and the payment that paid it. Never changed or deleted.';

create trigger package_payments_never_change
    before update or delete on package_payments
    for each row execute function refuse_change();

-- A month counts only with a payment that worked, for exactly the package's price.
create function package_payments_guard() returns trigger language plpgsql as $$
begin
    if not exists (
            select 1 from payments m
            join packages p on p.id = new.package_id
            join requests r on r.id = m.request_id
            where m.id = new.payment_id and m.worked and m.amount_cents = p.price_cents
              and m.what_for = 'Support package' and r.customer_id = p.customer_id) then
        raise exception 'A month of a package is paid by its own customer''s payment that worked, for exactly its price.';
    end if;
    return new;
end $$;

create trigger package_payments_were_paid
    before insert on package_payments
    for each row execute function package_payments_guard();

-- ---------------------------------------------------------------- Customer Service: "Are you happy with your home?"

create table happy_answers (
    id          bigint generated always as identity primary key,
    -- One answer for a request.
    request_id  bigint      not null unique references requests (id),
    happy       boolean     not null,
    -- The customer's own words. They may answer with only Yes or No.
    words       text        check (btrim(words) <> ''),
    answered_at timestamptz not null
);
comment on table happy_answers is 'Customer Service: the answer to "Are you happy with your home?". The request, yes or no, and the customer''s own words. Never changed or deleted.';

create trigger happy_answers_never_change
    before update or delete on happy_answers
    for each row execute function refuse_change();

-- We ask only a customer whose home is finished: the test list is signed.
create function happy_answers_guard() returns trigger language plpgsql as $$
begin
    if not exists (select 1 from test_lists l where l.request_id = new.request_id) then
        raise exception 'Only a customer whose home is finished is asked if they are happy.';
    end if;
    return new;
end $$;

create trigger happy_answers_of_finished_homes
    before insert on happy_answers
    for each row execute function happy_answers_guard();

-- ---------------------------------------------------------------- Customer Service: refunds from tickets

-- "A customer support specialist can approve a small refund alone, up to $100 for one customer."
-- The limit counts every refund that customer has had, on all their requests: not each request, and
-- not each ticket. Above it, someone else decides.
alter table refund_requests
    add column within_limit boolean not null default false;
comment on column refund_requests.within_limit is 'True when a customer support role approved it alone: at most $100 for one customer in all.';

-- Until now a refund that was decided had the policy or another person behind it. Now there is a third way.
do $$
declare
    old_check text;
begin
    select conname into strict old_check
    from pg_constraint
    where conrelid = 'refund_requests'::regclass and contype = 'c'
      and pg_get_constraintdef(oid) like '%OR by_policy OR%';
    execute format('alter table refund_requests drop constraint %I', old_check);
end $$;

alter table refund_requests
    add constraint refund_requests_someone_decided
        check (state = 'Waiting' or by_policy or within_limit or decided_by is not null),
    add constraint refund_requests_alone_is_alone
        check (not (within_limit and (by_policy or decided_by is not null))),
    -- Alone means: approved at once, by someone of ours, for a ticket, and never above $100.
    add constraint refund_requests_alone_is_small
        check (not within_limit or (state = 'Approved' and asked_by is not null and ticket_id is not null
            and approved_cents <= 10000));

-- The guard from part 4, with the limit for one customer added. Everything it refused, it still refuses.
create or replace function refund_requests_guard() returns trigger language plpgsql as $$
declare
    paid bigint;
    others bigint;
    customer bigint;
    had bigint;
begin
    if tg_op = 'DELETE' then
        raise exception 'Rows in refund_requests are never deleted. Add a new row.';
    end if;
    if tg_op = 'UPDATE' then
        if old.state <> 'Waiting' then
            raise exception 'A refund request that was decided is never changed. Add a new row.';
        end if;
        if new.request_id <> old.request_id or new.ticket_id is distinct from old.ticket_id
                or new.amount_cents is distinct from old.amount_cents or new.most_cents <> old.most_cents
                or new.why <> old.why or new.asked_by is distinct from old.asked_by or new.asked_at <> old.asked_at
                or new.within_limit <> old.within_limit then
            raise exception 'What a refund request asks for is never changed. Add a new row.';
        end if;
    end if;
    if new.ticket_id is not null and not exists (
            select 1 from tickets t where t.id = new.ticket_id and t.request_id = new.request_id) then
        raise exception 'A refund from a ticket is for that ticket''s own request.';
    end if;
    if new.approved_cents is not null then
        select coalesce(sum(p.amount_cents), 0) into paid from payments p where p.request_id = new.request_id and p.worked;
        select coalesce(sum(r.approved_cents), 0) into others from refund_requests r
        where r.request_id = new.request_id and r.id is distinct from new.id;
        if new.approved_cents + others > paid then
            raise exception 'A refund is never more than what the customer paid.';
        end if;
    end if;
    if new.within_limit then
        select r.customer_id into customer from requests r where r.id = new.request_id;
        -- Two people who approve for the same customer at the same moment go one after the other.
        perform 1 from customers c where c.id = customer for update;
        select coalesce(sum(f.approved_cents), 0) into had
        from refund_requests f join requests r on r.id = f.request_id
        where r.customer_id = customer and f.id is distinct from new.id;
        if had + new.approved_cents > 10000 then
            raise exception 'A customer support specialist approves at most $100 for one customer in all. Above that, the customer support manager decides.';
        end if;
    end if;
    return new;
end $$;
