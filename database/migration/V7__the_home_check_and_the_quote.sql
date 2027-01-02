-- Part 3: the home check, the photos and the quote (the rest of step 3, and step 4 of the customer's journey).
-- Product and Services gets the home-check guide, the price guide and the questions Sales asks about prices.
-- Sales and Marketing gets the photos, the quotes and their lines. Operations gets the open days and
-- the visits. Finance gets the payments.

-- ---------------------------------------------------------------- Product and Services

create table home_check_guide (
    id                 integer generated always as identity primary key,
    position           smallint not null,
    what_to_do         text     not null check (btrim(what_to_do) <> ''),
    what_to_photograph text
);
comment on table home_check_guide is 'Product and Services: a step of "Check your home yourself". Its place in the order, what the customer does, and what to photograph. Anyone can read it.';

create table price_guide (
    id          integer generated always as identity primary key,
    key         text     not null unique check (key ~ '^[a-z0-9-]+$'),
    name        text     not null check (btrim(name) <> ''),
    unit        text     not null check (btrim(unit) <> ''),
    price_cents bigint   not null check (price_cents > 0),
    sold        boolean  not null default true,
    position    smallint not null
);
create unique index price_guide_name_key on price_guide (lower(name));
comment on table price_guide is 'Product and Services: a piece we sell, its unit and its price in cents. A quote may only contain these pieces at these prices. A piece we stop selling stays, because old quotes point to it.';

create table price_questions (
    id          bigint generated always as identity primary key,
    request_id  bigint      not null references requests (id),
    question    text        not null check (btrim(question) <> ''),
    asked_by    bigint      not null references people (id),
    asked_at    timestamptz not null,
    answer      text        check (btrim(answer) <> ''),
    answered_by bigint      references people (id),
    answered_at timestamptz,
    check ((answer is null) = (answered_by is null) and (answer is null) = (answered_at is null))
);
create index price_questions_request on price_questions (request_id);
comment on table price_questions is 'Product and Services: a sales specialist''s question about something that isn''t in the price guide, and the answer. Sales and Marketing asks and never guesses.';

-- ---------------------------------------------------------------- Sales and Marketing

-- The customer's list: a room they add themselves, what we asked for again, and the outlets that
-- need a licensed electrician before our plugs can go in.
alter table rooms
    add column added                 boolean not null default false,
    add column asked_again           text,
    add column for_electrician       integer not null default 0 check (for_electrician >= 0),
    add column for_electrician_why   text,
    add constraint rooms_electrician_outlets check (for_electrician <= coalesce(outlets, 0)),
    add constraint rooms_electrician_why check (for_electrician = 0 or btrim(coalesce(for_electrician_why, '')) <> '');

-- When a sales specialist said that the list and photos are complete, and who.
alter table requests
    add column list_checked_at timestamptz,
    add column list_checked_by bigint references people (id);

create table photos (
    id           bigint generated always as identity primary key,
    request_id   bigint      not null references requests (id),
    room_id      bigint      references rooms (id) on delete set null,
    kind         text        not null check (kind in ('Outlet', 'Light socket', 'Document')),
    file_name    text        not null check (btrim(file_name) <> ''),
    content_type text        not null check (content_type in ('image/jpeg', 'image/png', 'image/webp', 'application/pdf')),
    content      bytea       not null,
    sent_at      timestamptz not null,
    -- Empty when the customer sent it. On a visit, the person of ours who took it.
    sent_by      bigint      references people (id),
    asked_again  text,
    unsafe       boolean     not null default false,
    -- At most 5 MB each, and never empty.
    check (octet_length(content) between 1 and 5242880),
    -- Only a document, such as a lease, may be a PDF.
    check (content_type <> 'application/pdf' or kind = 'Document')
);
create index photos_request on photos (request_id, id);
comment on table photos is 'Sales and Marketing: a photo of an outlet or a light socket, or a document such as a lease. The file itself is kept here, at most 5 MB.';

create table quotes (
    id                 bigint generated always as identity primary key,
    request_id         bigint      not null references requests (id),
    total_cents        bigint      not null check (total_cents > 0),
    -- The $199 of a visit we made. It is taken off what the customer pays when they sign.
    visit_credit_cents bigint      not null default 0 check (visit_credit_cents >= 0),
    electrician        text,
    written_by         bigint      not null references people (id),
    written_at         timestamptz not null,
    -- The three questions of the check. A quote is saved only when all three are yes.
    asked_for          boolean     not null check (asked_for),
    numbers_match      boolean     not null check (numbers_match),
    fits_photos        boolean     not null check (fits_photos),
    checked_by         bigint      references people (id),
    checked_at         timestamptz,
    sent_at            timestamptz,
    valid_until        date,
    -- A quote that was never sent: the sales manager sent it back, or its writer took it back.
    sent_back_at       timestamptz,
    sent_back_by       bigint      references people (id),
    sent_back_why      text,
    check ((checked_by is null) = (checked_at is null)),
    check ((sent_at is null) = (valid_until is null)),
    check (sent_at is null or sent_back_at is null),
    check ((sent_back_at is null) = (sent_back_by is null)),
    -- Nobody approves their own work.
    constraint quotes_checked_by_someone_else check (checked_by is null or checked_by <> written_by),
    -- A quote above $5,000 can't be sent until someone else has checked it.
    constraint quotes_above_5000_are_checked check (sent_at is null or total_cents <= 500000 or checked_by is not null)
);
create index quotes_request on quotes (request_id, id);
comment on table quotes is 'Sales and Marketing: a price we wrote. Its total, until when it is valid, what an electrician must do first, who wrote it, and who checked it if it is above $5,000. Once sent it is never changed or deleted: a new quote replaces it.';

create table quote_lines (
    id          bigint generated always as identity primary key,
    quote_id    bigint   not null references quotes (id),
    position    smallint not null,
    piece_id    integer  not null references price_guide (id),
    -- The name, the unit and the price are copied, so the quote stays as it was sent when the price guide changes.
    piece       text     not null,
    unit        text     not null,
    price_cents bigint   not null check (price_cents > 0),
    how_many    integer  not null check (how_many > 0),
    unique (quote_id, position),
    unique (quote_id, piece_id)
);
comment on table quote_lines is 'Sales and Marketing: one kind of piece in a quote, with the price it had when the quote was written, and how many.';

-- A quote is written first, with its lines, and sent afterwards. Once it is sent, or sent back, it is
-- never changed or deleted. Until then only its check, its sending and its sending back are filled in.
-- At the moment it is sent, its total must be the sum of its lines.
create function quotes_guard() returns trigger language plpgsql as $$
begin
    if tg_op = 'DELETE' then
        raise exception 'Rows in quotes are never deleted. Add a new row.';
    end if;
    if tg_op = 'INSERT' then
        if new.sent_at is not null or new.checked_by is not null or new.sent_back_at is not null then
            raise exception 'A quote is written first, with its lines. It is checked and sent afterwards.';
        end if;
        return new;
    end if;
    if old.sent_at is not null or old.sent_back_at is not null then
        raise exception 'A quote that was sent, or sent back, is never changed. Add a new row.';
    end if;
    if new.request_id <> old.request_id or new.total_cents <> old.total_cents
            or new.visit_credit_cents <> old.visit_credit_cents
            or new.electrician is distinct from old.electrician
            or new.written_by <> old.written_by or new.written_at <> old.written_at then
        raise exception 'What a quote says is never changed. Add a new row.';
    end if;
    if new.sent_at is not null and new.total_cents <>
            (select coalesce(sum(l.price_cents * l.how_many), 0) from quote_lines l where l.quote_id = new.id) then
        raise exception 'The total of a quote must be the sum of its lines.';
    end if;
    return new;
end $$;

create trigger quotes_are_kept
    before insert or update or delete on quotes
    for each row execute function quotes_guard();

-- Lines are added while the quote is being written, and never changed afterwards.
create function quote_lines_guard() returns trigger language plpgsql as $$
begin
    if tg_op <> 'INSERT' then
        raise exception 'Rows in quote_lines are never changed or deleted. Add a new quote.';
    end if;
    if exists (select 1 from quotes q where q.id = new.quote_id
               and (q.sent_at is not null or q.sent_back_at is not null or q.checked_by is not null)) then
        raise exception 'A quote that was checked, sent, or sent back gets no more lines. Add a new quote.';
    end if;
    return new;
end $$;

create trigger quote_lines_are_kept
    before insert or update or delete on quote_lines
    for each row execute function quote_lines_guard();

-- ---------------------------------------------------------------- Finance

create table payments (
    id           bigint generated always as identity primary key,
    request_id   bigint      not null references requests (id),
    what_for     text        not null check (btrim(what_for) <> ''),
    amount_cents bigint      not null check (amount_cents > 0),
    worked       boolean     not null,
    paid_at      timestamptz not null
);
create index payments_request on payments (request_id, id);
comment on table payments is 'Finance: a pretend payment. The request, what it was for, the amount in cents, whether it worked, and when. Never a card number. Never changed or deleted.';

create trigger payments_never_change
    before update or delete on payments
    for each row execute function refuse_change();

-- ---------------------------------------------------------------- Operations

create table open_days (
    day           date    primary key,
    installations integer not null check (installations >= 0),
    -- The room for visits in each half of the day: the morning, and the afternoon.
    visits        integer not null check (visits >= 0 and visits <= 20)
);
comment on table open_days is 'Operations: a working day, and how many installations and visits we have room for. The room for visits is for each half of the day.';

create table visits (
    id         bigint generated always as identity primary key,
    request_id bigint      not null references requests (id),
    day        date        not null references open_days (day),
    part       text        not null check (part in ('Morning', 'Afternoon')),
    -- Which of the day's places this visit has in its half of the day, from 1.
    slot       integer     not null check (slot >= 1),
    who_goes   bigint      references people (id),
    state      text        not null check (state in ('Booked', 'Done')),
    payment_id bigint      not null unique references payments (id),
    booked_at  timestamptz not null,
    done_at    timestamptz,
    check ((state = 'Done') = (done_at is not null)),
    -- Two bookings can never have the same place, whatever the code does.
    unique (day, part, slot)
);
-- A request has one visit at a time, and one person is in one home at a time.
create unique index visits_one_booked on visits (request_id) where state = 'Booked';
create unique index visits_one_home_at_a_time on visits (who_goes, day, part) where state = 'Booked';
comment on table visits is 'Operations: a paid home check. The request, the day, morning or afternoon, who goes, and whether it is booked or done.';
