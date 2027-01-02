-- Part 4: signing, paying and picking a day (step 5 of the customer's journey).
-- Legal and Compliance gets the agreement's terms. Operations gets the installations: the day a
-- customer picked. Sales and Marketing gets the signed agreements. Customer Service gets the refund
-- requests, and Finance the refunds it paid.

-- ---------------------------------------------------------------- Shared by every department

-- From "Signed and paid" on, a request can be with a department before one person takes it:
-- "Until now, Priya had Maya's request. Now Project Management has it."
alter table statuses
    add column department text check (btrim(department) <> '');
comment on column statuses.department is 'The department that has the request while no single person has it yet.';

-- ---------------------------------------------------------------- Legal and Compliance

create table agreement_terms (
    id         integer generated always as identity primary key,
    version    integer     not null unique check (version >= 1),
    text       text        not null check (btrim(text) <> ''),
    valid_from date        not null unique,
    -- Empty for the terms the company started with.
    written_by bigint      references people (id),
    written_at timestamptz not null
);
comment on table agreement_terms is 'Legal and Compliance: a version of the agreement''s terms, and the day from which it is valid. Never changed or deleted: a new version is added. A signed agreement keeps the text it was signed with.';

create trigger agreement_terms_never_change
    before update or delete on agreement_terms
    for each row execute function refuse_change();

-- The terms the company starts with are in database/seed/agreement-terms.txt. The backend loads them
-- into an empty table, and again when the demo starts over.

-- ---------------------------------------------------------------- Operations

create table installations (
    id         bigint generated always as identity primary key,
    request_id bigint      not null references requests (id),
    day        date        not null references open_days (day),
    -- Which of the day's places this installation has, from 1.
    slot       integer     not null check (slot >= 1),
    -- True when the customer may pick a new day for free, for example because we couldn't come.
    may_move   boolean     not null default false,
    taken_at   timestamptz not null,
    -- While the first payment hasn't worked, the day is only kept, until this moment. Empty once
    -- the customer has paid: then the day is theirs.
    held_until timestamptz,
    -- When the day was given back: the hold ran out, the customer picked another day, or cancelled.
    freed_at   timestamptz
);
-- Two installations can never have the same place, and a request has one day at a time, whatever the code does.
create unique index installations_one_place on installations (day, slot) where freed_at is null;
create unique index installations_one_day on installations (request_id) where freed_at is null;
create index installations_request on installations (request_id, id);
comment on table installations is 'Operations: the day we install. The request, the day, whether it may move, and until when the day is kept if the payment fails.';

-- ---------------------------------------------------------------- Sales and Marketing

create table agreements (
    id              bigint generated always as identity primary key,
    request_id      bigint      not null unique references requests (id),
    quote_id        bigint      not null references quotes (id),
    terms_id        integer     not null references agreement_terms (id),
    -- The whole agreement, word for word as the customer signed it.
    text            text        not null check (btrim(text) <> ''),
    -- The signature: a name the customer typed, a small picture they drew, or both.
    -- Never anything from a real identity document.
    signed_name     text        check (btrim(signed_name) <> ''),
    signature_image bytea       check (octet_length(signature_image) between 1 and 204800),
    signed_at       timestamptz not null,
    -- The three things: a signature, the first payment and the day. None can be missing.
    payment_id      bigint      not null unique references payments (id),
    installation_id bigint      not null unique references installations (id),
    constraint agreements_are_signed check (signed_name is not null or signature_image is not null)
);
comment on table agreements is 'Sales and Marketing: a signed agreement. The request, the quote, the full text as signed, the signature and when. Never changed or deleted.';

create trigger agreements_never_change
    before update or delete on agreements
    for each row execute function refuse_change();

-- An agreement is saved only with a first payment that worked, for the same request, and with that
-- request's own day. This holds even if the code has a mistake.
create function agreements_guard() returns trigger language plpgsql as $$
begin
    if not exists (select 1 from payments p where p.id = new.payment_id and p.request_id = new.request_id and p.worked) then
        raise exception 'An agreement needs a payment of its own request that worked.';
    end if;
    if not exists (select 1 from installations i where i.id = new.installation_id and i.request_id = new.request_id
                   and i.freed_at is null) then
        raise exception 'An agreement needs the day of its own request.';
    end if;
    if not exists (select 1 from quotes q where q.id = new.quote_id and q.request_id = new.request_id and q.sent_at is not null) then
        raise exception 'An agreement needs a quote of its own request that was sent.';
    end if;
    return new;
end $$;

create trigger agreements_have_three_things
    before insert on agreements
    for each row execute function agreements_guard();

-- ---------------------------------------------------------------- Customer Service

create table refund_requests (
    id             bigint generated always as identity primary key,
    request_id     bigint      not null references requests (id),
    -- A refund asked for in a ticket points to it. A cancellation has no ticket.
    ticket_id      bigint      references tickets (id),
    -- The amount asked for. Empty when the policy leaves it open, and someone has to decide.
    amount_cents   bigint      check (amount_cents > 0),
    -- Never more than this: what the customer paid and has not got back.
    most_cents     bigint      not null check (most_cents > 0),
    why            text        not null check (btrim(why) <> ''),
    -- Who of ours asked for it. Empty when the customer asked themselves.
    asked_by       bigint      references people (id),
    asked_at       timestamptz not null,
    state          text        not null check (state in ('Waiting', 'Approved', 'Refused')),
    -- True when our refund policy approved it by itself, and no person had to decide.
    by_policy      boolean     not null default false,
    decided_by     bigint      references people (id),
    decided_at     timestamptz,
    decided_why    text        check (btrim(decided_why) <> ''),
    approved_cents bigint      check (approved_cents > 0),
    check (amount_cents is null or amount_cents <= most_cents),
    check (approved_cents is null or approved_cents <= most_cents),
    check ((state = 'Approved') = (approved_cents is not null)),
    check ((state = 'Waiting') = (decided_at is null)),
    check (state = 'Waiting' or by_policy or decided_by is not null),
    check (not (by_policy and decided_by is not null)),
    -- Nobody approves their own work: never the person who asked.
    constraint refund_requests_decided_by_someone_else check (decided_by is null or asked_by is null or decided_by <> asked_by)
);
create index refund_requests_request on refund_requests (request_id, id);
comment on table refund_requests is 'Customer Service: a refund someone asked for. The request, the amount, why, approved or not, and by whom. Once decided it is never changed or deleted.';

-- A refund request is decided once, and then never changed. What was asked never changes at all.
-- All the approved refunds of a request together are never more than what its customer paid.
create function refund_requests_guard() returns trigger language plpgsql as $$
declare
    paid bigint;
    others bigint;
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
                or new.why <> old.why or new.asked_by is distinct from old.asked_by or new.asked_at <> old.asked_at then
            raise exception 'What a refund request asks for is never changed. Add a new row.';
        end if;
    end if;
    if new.approved_cents is not null then
        select coalesce(sum(p.amount_cents), 0) into paid from payments p where p.request_id = new.request_id and p.worked;
        select coalesce(sum(r.approved_cents), 0) into others from refund_requests r
        where r.request_id = new.request_id and r.id is distinct from new.id;
        if new.approved_cents + others > paid then
            raise exception 'A refund is never more than what the customer paid.';
        end if;
    end if;
    return new;
end $$;

create trigger refund_requests_are_kept
    before insert or update or delete on refund_requests
    for each row execute function refund_requests_guard();

-- ---------------------------------------------------------------- Finance

create table refunds_paid (
    id                bigint generated always as identity primary key,
    -- A refund is paid once.
    refund_request_id bigint      not null unique references refund_requests (id),
    amount_cents      bigint      not null check (amount_cents > 0),
    paid_by           bigint      not null references people (id),
    paid_at           timestamptz not null
);
comment on table refunds_paid is 'Finance: a refund we paid. The refund request, the amount, who paid it, and when. Never changed or deleted.';

create trigger refunds_paid_never_change
    before update or delete on refunds_paid
    for each row execute function refuse_change();

-- Finance pays only what was approved, and exactly that amount.
create function refunds_paid_guard() returns trigger language plpgsql as $$
begin
    if not exists (select 1 from refund_requests r where r.id = new.refund_request_id and r.state = 'Approved'
                   and r.approved_cents = new.amount_cents) then
        raise exception 'Only an approved refund is paid, and exactly the amount that was approved.';
    end if;
    return new;
end $$;

create trigger refunds_paid_were_approved
    before insert on refunds_paid
    for each row execute function refunds_paid_guard();
