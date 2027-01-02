-- Part 5: the project, the order and the installation (step 6 of the customer's journey).
-- Project Management gets the projects, their people, and their risks and problems. Operations gets
-- the crews, the orders, the pieces we installed and the extras. Finance gets the supplier's bills,
-- and People the days someone is away.

-- ---------------------------------------------------------------- Shared by every department

-- A picture of each person, for the email that says who is coming. It is always a drawing: the
-- numbers choose a face, hair and a shirt colour. A real photo is never kept.
alter table people
    add column avatar text check (avatar ~ '^[0-9]+:[0-9]+:[0-9]+$');
comment on column people.avatar is 'A drawn picture of the person, as three numbers: face, hair and shirt. Never a real photo.';

-- The email "Dana and one more team member will be with you tomorrow" shows that person's drawn picture.
alter table emails
    add column photo_of bigint references people (id);
comment on column emails.photo_of is 'The person whose drawn picture the email shows, if it shows one.';

-- ---------------------------------------------------------------- Project Management

create table projects (
    id             bigint generated always as identity primary key,
    request_id     bigint      not null unique references requests (id),
    -- The project specialist who runs it now.
    run_by         bigint      not null references people (id),
    started_at     timestamptz not null,
    closed_at      timestamptz,
    -- When the project specialist asked Supply Chain for the order.
    order_asked_at timestamptz,
    order_asked_by bigint      references people (id),
    check ((order_asked_at is null) = (order_asked_by is null))
);
comment on table projects is 'Project Management: a project. The request, who runs it, when it started and when it closed.';

create table project_team (
    id         bigint generated always as identity primary key,
    project_id bigint      not null references projects (id),
    person_id  bigint      not null references people (id),
    role       text        not null check (role in ('Project specialist', 'Installation specialist', 'Installer')),
    -- The day this person installs. Empty for the project specialist, who goes to no home.
    day        date,
    added_by   bigint      references people (id),
    added_at   timestamptz not null,
    -- Filled when this person left the project: someone took over, was away, or the day moved.
    removed_at timestamptz,
    check ((role = 'Project specialist') = (day is null))
);
-- Nobody installs in two homes on one day, whatever the code does.
create unique index project_team_one_home_a_day on project_team (person_id, day) where removed_at is null and day is not null;
create index project_team_project on project_team (project_id, id);
comment on table project_team is 'Project Management: who works on a project. The project, the person, their role, and the day they install.';

create table project_issues (
    id         bigint generated always as identity primary key,
    project_id bigint      not null references projects (id),
    kind       text        not null check (kind in ('Risk', 'Problem')),
    what       text        not null check (btrim(what) <> ''),
    what_we_do text        not null check (btrim(what_we_do) <> ''),
    state      text        not null default 'Open' check (state in ('Open', 'Solved')),
    -- Empty when the company wrote it by itself, such as when someone on the team is away.
    added_by   bigint      references people (id),
    added_at   timestamptz not null,
    solved_by  bigint      references people (id),
    solved_at  timestamptz,
    check ((state = 'Solved') = (solved_at is not null))
);
create index project_issues_project on project_issues (project_id, id);
comment on table project_issues is 'Project Management: a risk or a problem of a project. What it is, what we do, and whether it is open or solved.';

-- ---------------------------------------------------------------- People

create table days_away (
    id         bigint generated always as identity primary key,
    person_id  bigint      not null references people (id),
    day        date        not null,
    reason     text        not null check (btrim(reason) <> ''),
    entered_by bigint      references people (id),
    entered_at timestamptz not null,
    unique (person_id, day)
);
comment on table days_away is 'People: a day someone is away. The person, the day and the reason.';

-- Nobody is put on an installation on a day they are away, whatever the code does.
create function project_team_guard() returns trigger language plpgsql as $$
begin
    if new.day is not null and exists (select 1 from days_away a where a.person_id = new.person_id and a.day = new.day) then
        raise exception 'This person is away on that day.';
    end if;
    return new;
end $$;

create trigger project_team_not_away
    before insert on project_team
    for each row execute function project_team_guard();

-- ---------------------------------------------------------------- Operations

create table crews (
    id     integer generated always as identity primary key,
    name   text   not null unique check (btrim(name) <> ''),
    -- The installation specialist who leads the crew.
    led_by bigint not null references people (id)
);
comment on table crews is 'Operations: an installation crew, and the installation specialist who leads it.';

create table crew_members (
    id        bigint generated always as identity primary key,
    crew_id   integer not null references crews (id),
    person_id bigint  not null references people (id),
    from_day  date    not null,
    to_day    date,
    check (to_day is null or to_day >= from_day)
);
-- A person is in one crew at a time.
create unique index crew_members_one_crew on crew_members (person_id) where to_day is null;
comment on table crew_members is 'Operations: who is in which crew, from which day to which day.';

-- A day can move for free when we are the reason: the order is late, nobody of ours is free, or
-- nobody was home. `move_why` says which. `money_back` is true when the customer may also cancel and
-- get everything back, because we could not come.
alter table installations
    add column move_why   text check (btrim(move_why) <> ''),
    add column money_back boolean not null default false;

create table orders (
    id         bigint generated always as identity primary key,
    -- A request is ordered once.
    request_id bigint      not null unique references requests (id),
    placed_by  bigint      not null references people (id),
    ordered_at timestamptz not null,
    -- Filled only when every piece has arrived.
    arrived_at timestamptz
);
comment on table orders is 'Operations: an order to our supplier. The request, when it was ordered, and when everything arrived.';

create table order_lines (
    id        bigint generated always as identity primary key,
    order_id  bigint   not null references orders (id),
    position  smallint not null,
    -- The piece in the price guide. Empty for what the price of the installation includes, such as
    -- the switch covers with a button.
    piece_id  integer  references price_guide (id),
    piece_key text     not null check (piece_key ~ '^[a-z0-9-]+$'),
    piece     text     not null check (btrim(piece) <> ''),
    how_many  integer  not null check (how_many > 0),
    arrived   integer  not null default 0,
    unique (order_id, position),
    unique (order_id, piece_key),
    check (arrived between 0 and how_many)
);
comment on table order_lines is 'Operations: one kind of piece in an order. The order, the piece, how many, and how many arrived.';

-- An order has arrived only when every one of its pieces has. This holds even if the code has a mistake.
create function orders_guard() returns trigger language plpgsql as $$
begin
    if new.arrived_at is not null and exists (select 1 from order_lines l where l.order_id = new.id and l.arrived < l.how_many) then
        raise exception 'An order has arrived only when every piece has arrived.';
    end if;
    return new;
end $$;

create trigger orders_arrive_complete
    before update on orders
    for each row execute function orders_guard();

create function order_lines_guard() returns trigger language plpgsql as $$
begin
    if new.arrived < new.how_many and exists (select 1 from orders o where o.id = new.order_id and o.arrived_at is not null) then
        raise exception 'This order has arrived. What arrived is not taken back.';
    end if;
    return new;
end $$;

create trigger order_lines_stay_arrived
    before update on order_lines
    for each row execute function order_lines_guard();

create table pieces (
    id           bigint generated always as identity primary key,
    home_id      bigint      not null references homes (id),
    request_id   bigint      not null references requests (id),
    room_id      bigint      not null references rooms (id),
    piece_key    text        not null check (piece_key ~ '^[a-z0-9-]+$'),
    piece        text        not null check (btrim(piece) <> ''),
    how_many     integer     not null check (how_many > 0),
    -- What it controls, such as "TV" or "The lights".
    controls     text        not null check (btrim(controls) <> ''),
    installed_by bigint      not null references people (id),
    installed_at timestamptz not null,
    -- Filled when the piece was taken out again, or was marked by mistake.
    removed_at   timestamptz,
    removed_why  text        check (btrim(removed_why) <> ''),
    check ((removed_at is null) = (removed_why is null))
);
create index pieces_request on pieces (request_id, id);
comment on table pieces is 'Operations: a piece we installed. The home, the request, the room, what it controls, and when it was installed or removed.';

create table extras (
    id              bigint generated always as identity primary key,
    request_id      bigint      not null references requests (id),
    piece_id        integer     not null references price_guide (id),
    piece           text        not null check (btrim(piece) <> ''),
    -- The price of one, from the price guide on that day, or from the quote for a piece taken out.
    price_cents     bigint      not null check (price_cents > 0),
    how_many        integer     not null check (how_many > 0),
    -- "Added": the customer forgot something, and it is added only if they say yes in writing.
    -- "Taken out": a piece we could not install, such as a plug for an outlet that is loose or hot.
    kind            text        not null check (kind in ('Added', 'Taken out')),
    why             text        check (btrim(why) <> ''),
    -- For a plug taken out: the room of the outlet we did not use, and what the plug was for.
    room_id         bigint      references rooms (id),
    controls        text        check (btrim(controls) <> ''),
    offered_by      bigint      not null references people (id),
    offered_at      timestamptz not null,
    answer          text        check (answer in ('Yes', 'No')),
    signed_name     text        check (btrim(signed_name) <> ''),
    signature_image bytea       check (octet_length(signature_image) between 1 and 204800),
    answered_at     timestamptz,
    check ((answer is null) = (answered_at is null)),
    -- A yes is always in writing: a typed name, a drawn signature, or both.
    constraint extras_yes_is_signed check (answer is distinct from 'Yes' or signed_name is not null or signature_image is not null),
    -- Only the customer answers, and only what was added.
    check (kind = 'Added' or answer is null)
);
create index extras_request on extras (request_id, id);
comment on table extras is 'Operations: an extra offered during the installation, or a piece taken out. The request, the piece, the price, how many, and the customer''s answer and signature.';

-- An extra is answered once, and then never changed. What was offered never changes at all.
create function extras_guard() returns trigger language plpgsql as $$
begin
    if tg_op = 'DELETE' then
        raise exception 'Rows in extras are never deleted. Add a new row.';
    end if;
    if old.answer is not null or old.kind = 'Taken out' then
        raise exception 'An extra that was answered is never changed. Add a new row.';
    end if;
    if new.request_id <> old.request_id or new.piece_id <> old.piece_id or new.price_cents <> old.price_cents
            or new.how_many <> old.how_many or new.kind <> old.kind or new.offered_at <> old.offered_at then
        raise exception 'What an extra offers is never changed. Add a new row.';
    end if;
    return new;
end $$;

create trigger extras_are_kept
    before update or delete on extras
    for each row execute function extras_guard();

-- ---------------------------------------------------------------- Finance

create table supplier_bills (
    id           bigint generated always as identity primary key,
    -- An order has one bill.
    order_id     bigint      not null unique references orders (id),
    amount_cents bigint      not null check (amount_cents > 0),
    created_at   timestamptz not null,
    paid_at      timestamptz,
    paid_by      bigint      references people (id),
    check ((paid_at is null) = (paid_by is null))
);
comment on table supplier_bills is 'Finance: the supplier''s bill for an order. The order, the amount, and when we paid it.';

-- A bill is paid once, and its amount never changes.
create function supplier_bills_guard() returns trigger language plpgsql as $$
begin
    if tg_op = 'DELETE' then
        raise exception 'Rows in supplier_bills are never deleted.';
    end if;
    if old.paid_at is not null then
        raise exception 'This bill is paid already. A paid bill is never changed.';
    end if;
    if new.amount_cents <> old.amount_cents or new.order_id <> old.order_id then
        raise exception 'The amount of a bill is never changed.';
    end if;
    return new;
end $$;

create trigger supplier_bills_are_kept
    before update or delete on supplier_bills
    for each row execute function supplier_bills_guard();
