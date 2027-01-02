-- Part 6: the test list, the fixes and the last payment (step 7 of the customer's journey).
-- Operations gets the customer's answers to the test list, the signed list and the fixes. Finance
-- gets the way to pay a last payment in parts.

-- ---------------------------------------------------------------- Operations

-- The customer tries each thing they asked for, and answers Yes or No. Each time they send the list
-- is a round, and every round is kept.
create table test_answers (
    id          bigint generated always as identity primary key,
    want_id     bigint      not null references wants (id),
    round       smallint    not null check (round >= 1),
    works       boolean     not null,
    -- The customer's own words. A No always has them.
    comment     text        check (btrim(comment) <> ''),
    answered_at timestamptz not null,
    -- Filled when the installation specialist typed the answers, with the customer on the phone.
    entered_by  bigint      references people (id),
    unique (want_id, round),
    constraint test_answers_no_has_words check (works or comment is not null)
);
comment on table test_answers is 'Operations: the customer''s answer to one thing on the test list. The want, the round, Yes or No, and their comment. Never changed or deleted.';

create trigger test_answers_never_change
    before update or delete on test_answers
    for each row execute function refuse_change();

-- A fix: something on the test list did not work, and we go back for free.
create table fixes (
    id          bigint generated always as identity primary key,
    request_id  bigint      not null references requests (id),
    -- A fix can also come from a ticket, after the installation is finished.
    ticket_id   bigint      references tickets (id),
    -- The No it comes from.
    answer_id   bigint      references test_answers (id),
    why         text        not null check (btrim(why) <> ''),
    created_at  timestamptz not null,
    -- The plan: the day and the time we go back, and who goes.
    day         date,
    at_time     time,
    who_goes    bigint      references people (id),
    planned_by  bigint      references people (id),
    planned_at  timestamptz,
    -- What we did, once it is done.
    what_we_did text        check (btrim(what_we_did) <> ''),
    outcome     text        check (outcome in ('Fixed', 'Replaced a piece', 'Took it out')),
    -- For "Took it out": the thing the customer asked for that we could not make work. It is not
    -- charged, and it no longer has to be Yes.
    want_id     bigint      references wants (id),
    done_by     bigint      references people (id),
    done_at     timestamptz,
    check ((day is null) = (at_time is null) and (day is null) = (who_goes is null)
        and (day is null) = (planned_by is null) and (day is null) = (planned_at is null)),
    check ((done_at is null) = (what_we_did is null) and (done_at is null) = (outcome is null)
        and (done_at is null) = (done_by is null)),
    check ((want_id is not null) = coalesce(outcome = 'Took it out', false)),
    -- Nothing is done before it is planned.
    check (done_at is null or day is not null)
);
create index fixes_request on fixes (request_id, id);
comment on table fixes is 'Operations: a fix. The request, why, the day and time we go back, who goes, and what we did. A fix costs the customer nothing.';

-- A fix that is done is never changed, and no fix is ever deleted.
create function fixes_guard() returns trigger language plpgsql as $$
begin
    if tg_op = 'DELETE' then
        raise exception 'Rows in fixes are never deleted.';
    end if;
    if old.done_at is not null then
        raise exception 'A fix that is done is never changed.';
    end if;
    if new.request_id <> old.request_id or new.why <> old.why or new.created_at <> old.created_at then
        raise exception 'Why a fix is needed is never changed.';
    end if;
    return new;
end $$;

create trigger fixes_are_kept
    before update or delete on fixes
    for each row execute function fixes_guard();

-- The signed test list. The customer signs it once, when every answer of the newest round is Yes.
-- Their 30 days of free help and their 12-month warranty both start at that moment.
create table test_lists (
    id                 bigint generated always as identity primary key,
    request_id         bigint      not null unique references requests (id),
    -- The round of answers the customer signed.
    round              smallint    not null check (round >= 1),
    signed_name        text        check (btrim(signed_name) <> ''),
    signature_image    bytea       check (octet_length(signature_image) between 1 and 204800),
    signed_at          timestamptz not null,
    -- What the customer owes as the last payment, in all, at the moment they signed.
    last_payment_cents bigint      not null check (last_payment_cents >= 0),
    free_help_until    date        not null,
    warranty_until     date        not null,
    constraint test_lists_are_signed check (signed_name is not null or signature_image is not null)
);
comment on table test_lists is 'Operations: a signed test list. The request, the signature and when, the last payment, and the last days of free help and of the warranty. Never changed or deleted.';

-- "The page lets Maya sign and pay only when every answer is Yes." This holds even if the code has
-- a mistake: the newest round must have a Yes for everything that was not taken out.
create function test_lists_guard() returns trigger language plpgsql as $$
declare
    newest smallint;
begin
    select max(a.round) into newest
    from test_answers a join wants w on w.id = a.want_id
    where w.request_id = new.request_id;
    if newest is null or new.round <> newest then
        raise exception 'Only the newest round of answers can be signed.';
    end if;
    if exists (select 1 from wants w
               where w.request_id = new.request_id
                 and not exists (select 1 from fixes f where f.want_id = w.id and f.outcome = 'Took it out')
                 and not exists (select 1 from test_answers a
                                 where a.want_id = w.id and a.round = new.round and a.works)) then
        raise exception 'A test list is signed only when every answer is Yes.';
    end if;
    return new;
end $$;

create trigger test_lists_only_when_all_yes
    before insert on test_lists
    for each row execute function test_lists_guard();

create trigger test_lists_never_change
    before update or delete on test_lists
    for each row execute function refuse_change();

-- ---------------------------------------------------------------- Finance

-- Nobody pays the last payment before the test list is signed, and nobody ever pays more than they
-- owe, whatever the code does.
create function last_payment_guard() returns trigger language plpgsql as $$
declare
    owed bigint;
    paid bigint;
begin
    if new.what_for <> 'Last payment' then
        return new;
    end if;
    select l.last_payment_cents into owed from test_lists l where l.request_id = new.request_id;
    if owed is null then
        raise exception 'The last payment is paid only once the test list is signed.';
    end if;
    select coalesce(sum(m.amount_cents), 0) into paid
    from payments m
    where m.request_id = new.request_id and m.what_for = 'Last payment' and m.worked;
    if new.amount_cents > owed - paid then
        raise exception 'This is more than the customer still owes.';
    end if;
    return new;
end $$;

create trigger payments_last_payment
    before insert on payments
    for each row execute function last_payment_guard();

-- When a last payment stays open for 30 days, Finance agrees on a way to pay it in parts.
create table payment_plans (
    id          bigint generated always as identity primary key,
    request_id  bigint      not null unique references requests (id),
    -- What was still open when we agreed.
    whole_cents bigint      not null check (whole_cents > 0),
    parts       smallint    not null check (parts between 2 and 12),
    agreed_by   bigint      not null references people (id),
    agreed_at   timestamptz not null
);
comment on table payment_plans is 'Finance: a way to pay a last payment in parts. The request, the amount, how many parts, and who agreed it. Never changed or deleted.';

create trigger payment_plans_never_change
    before update or delete on payment_plans
    for each row execute function refuse_change();

create table payment_parts (
    id           bigint generated always as identity primary key,
    plan_id      bigint   not null references payment_plans (id),
    position     smallint not null check (position >= 1),
    due_day      date     not null,
    amount_cents bigint   not null check (amount_cents > 0),
    -- The payment that paid this part.
    payment_id   bigint   unique references payments (id),
    unique (plan_id, position)
);
comment on table payment_parts is 'Finance: one part of a way to pay in parts. The day it is due, the amount, and the payment that paid it.';

-- A part is paid once, with a payment that worked for exactly its amount. Nothing else about it changes.
create function payment_parts_guard() returns trigger language plpgsql as $$
begin
    if tg_op = 'DELETE' then
        raise exception 'Rows in payment_parts are never deleted.';
    end if;
    if old.payment_id is not null then
        raise exception 'This part is paid already.';
    end if;
    if new.plan_id <> old.plan_id or new.position <> old.position or new.due_day <> old.due_day
            or new.amount_cents <> old.amount_cents then
        raise exception 'A part of a way to pay is never changed.';
    end if;
    if new.payment_id is not null and not exists (
            select 1 from payments m join payment_plans p on p.id = new.plan_id
            where m.id = new.payment_id and m.worked and m.amount_cents = new.amount_cents
              and m.request_id = p.request_id and m.what_for = 'Last payment') then
        raise exception 'A part is paid by a payment that worked, for exactly its amount.';
    end if;
    return new;
end $$;

create trigger payment_parts_are_kept
    before update or delete on payment_parts
    for each row execute function payment_parts_guard();

-- ---------------------------------------------------------------- Project Management

-- "Elena closes the project": who closed it. A project that closed because its request was closed has nobody here.
alter table projects
    add column closed_by bigint references people (id);
