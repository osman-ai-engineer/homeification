-- Part 8: the simple pages for People and Security, and the weekly results.
-- People gets employment, training and the changes that wait for a second person. Security gets the
-- pause after wrong passwords, and incidents. Executive Leadership gets its goals.
-- Payroll, budgets, hiring, licenses and insurance get their tables, and no pages yet.

-- ---------------------------------------------------------------- 1. Legal and Compliance

create table policies (
    id         integer generated always as identity primary key,
    name       text not null check (btrim(name) <> ''),
    text       text not null check (btrim(text) <> ''),
    valid_from date not null,
    unique (name, valid_from)
);
comment on table policies is 'Legal and Compliance: a version of a policy. A new version is a new row.';

create table employment_rules (
    id           integer generated always as identity primary key,
    key          text    not null check (btrim(key) <> ''),
    what         text    not null check (btrim(what) <> ''),
    -- The amount the rule names, when it names one: the lowest hourly pay, in cents.
    amount_cents integer check (amount_cents > 0),
    valid_from   date    not null,
    confirmed_by bigint  references people (id),
    unique (key, valid_from)
);
comment on table employment_rules is 'Legal and Compliance: a rule from the law, such as the lowest hourly pay. A new version is a new row.';

-- The amount is made up for the demo, like everything else here.
insert into employment_rules (key, what, amount_cents, valid_from) values
    ('lowest-hourly-pay', 'Nobody is paid less than $15.00 an hour.', 1500, date '2026-01-01');

create table licenses (
    id       integer generated always as identity primary key,
    name     text not null check (btrim(name) <> ''),
    given_by text not null check (btrim(given_by) <> ''),
    from_day date not null,
    to_day   date not null check (to_day >= from_day)
);
comment on table licenses is 'Legal and Compliance: a license the company needs.';

create table insurance (
    id             integer generated always as identity primary key,
    what_it_covers text not null check (btrim(what_it_covers) <> ''),
    from_day       date not null,
    to_day         date not null check (to_day >= from_day)
);
comment on table insurance is 'Legal and Compliance: an insurance policy.';

insert into policies (name, text, valid_from) values
    ('Customers'' data', 'We keep only what we need to make a home smart. We never save card numbers, app passwords, social security numbers, or what happens inside a home.', date '2026-01-01'),
    ('Refunds', 'A customer support specialist approves up to $100 for one customer alone. Above that, the customer support manager decides.', date '2026-01-01');

insert into licenses (name, given_by, from_day, to_day) values
    ('Home improvement contractor (made up)', 'A made-up state office', date '2026-01-01', date '2027-12-31'),
    ('Business license (made up)', 'A made-up county office', date '2026-01-01', date '2027-12-31');

insert into insurance (what_it_covers, from_day, to_day) values
    ('Damage we cause in a customer''s home (made up)', date '2026-01-01', date '2027-12-31'),
    ('The vans and the tools (made up)', date '2026-01-01', date '2027-12-31');

-- ---------------------------------------------------------------- 2. People

-- What each generic role is paid an hour, from and to. Made up, around the company's average of
-- $50,000 a year. Compensation and benefits sets the pay for each role, with Finance.
update roles r
set hourly_pay_from_cents = p.pay_from, hourly_pay_to_cents = p.pay_to
from generic_roles g
join (values
    ('founder',    8000, 9500),
    ('ceo',        8000, 9500),
    ('chief',      5500, 7500),
    ('manager',    3400, 4800),
    ('specialist', 2600, 3800),
    ('analyst',    2200, 3000),
    ('associate',  1800, 2400)
) as p (generic_key, pay_from, pay_to) on p.generic_key = g.key
where g.id = r.generic_role_id;

create table responsibilities (
    id      integer generated always as identity primary key,
    role_id integer not null references roles (id),
    what    text    not null check (btrim(what) <> ''),
    unique (role_id, what)
);
comment on table responsibilities is 'People: one thing a role answers for.';

create table role_skills (
    id      integer generated always as identity primary key,
    role_id integer not null references roles (id),
    skill   text    not null check (btrim(skill) <> ''),
    unique (role_id, skill)
);
comment on table role_skills is 'People: a skill a role needs.';

-- The roles of a customer's request, from the company's own table "from role to role".
insert into responsibilities (role_id, what)
select r.id, w.what
from (values
    ('sales-specialist',               'Calls the customer, and writes down their wishes'),
    ('sales-specialist',               'Works out the price, and sends it'),
    ('sales-manager',                  'Checks every price above $5,000 before it is sent'),
    ('installation-specialist',        'Checks the home, when the customer chose the $199 home check'),
    ('installation-specialist',        'Installs everything, and fixes it if needed'),
    ('accounting-associate',           'Receives the first half and the last half'),
    ('project-specialist',             'Plans the installation as a project, and closes it once the customer signs the test list'),
    ('supply-chain-specialist',        'Orders the pieces, and checks them when they arrive'),
    ('customer-support-specialist',    'Answers questions'),
    ('customer-experience-specialist', 'Asks the customer if they are happy')
) as w (role_key, what)
join roles r on r.key = w.role_key;

insert into role_skills (role_id, skill)
select r.id, w.skill
from (values
    ('sales-specialist',            'Listening, and writing down what a customer says in their own words'),
    ('sales-specialist',            'Reading a list of rooms and photos of outlets'),
    ('installation-specialist',     'Installing plugs, bulbs, sensors and the hub'),
    ('installation-specialist',     'Knowing an outlet that is not safe to use'),
    ('supply-chain-specialist',     'Checking a box against its order'),
    ('customer-support-specialist', 'Explaining one thing in plain words')
) as w (role_key, skill)
join roles r on r.key = w.role_key;

-- Rule 4 needs "one row at a time for a person": equality on the person, overlap on the days.
create extension if not exists btree_gist;

create table employment (
    id               bigint generated always as identity primary key,
    person_id        bigint   not null references people (id),
    type             text     not null check (type in ('Full-time', 'Part-time', 'Contract')),
    hourly_pay_cents integer  not null check (hourly_pay_cents > 0),
    hours_a_week     smallint not null check (hours_a_week between 1 and 60),
    from_day         date     not null,
    -- The day this period ended, which is the day the next one starts. Empty while it goes on.
    to_day           date     check (to_day >= from_day),
    -- A raise is approved by someone else. The rows the company started with have nobody.
    approved_by      bigint   references people (id),
    check (approved_by is null or approved_by <> person_id),
    -- Rule 4: a contract always has an end date.
    constraint employment_contract_has_an_end check (type <> 'Contract' or to_day is not null),
    -- Rule 4: a person has only one row at a time.
    constraint employment_one_at_a_time exclude using gist (person_id with =, daterange(from_day, to_day, '[)') with &&)
);
create index employment_person on employment (person_id);
comment on table employment is 'People: one period of a person''s work here. A raise is a new row, so the old pay is never lost. Private: pay.';

-- Rule 6: nobody is paid less an hour than the lowest pay in employment_rules.
create function employment_pays_enough() returns trigger language plpgsql as $$
declare
    lowest integer;
begin
    select amount_cents into lowest
    from employment_rules
    where key = 'lowest-hourly-pay' and valid_from <= new.from_day
    order by valid_from desc
    limit 1;
    if lowest is not null and new.hourly_pay_cents < lowest then
        raise exception 'Nobody is paid less than % cents an hour: the lowest pay in employment_rules.', lowest
            using errcode = 'check_violation';
    end if;
    return new;
end $$;

create trigger employment_pays_enough
    before insert or update on employment
    for each row execute function employment_pays_enough();

-- The old pay is never lost: a period that was saved changes only by getting its end.
create function employment_keeps_its_pay() returns trigger language plpgsql as $$
begin
    if new.person_id <> old.person_id or new.type <> old.type or new.hourly_pay_cents <> old.hourly_pay_cents
            or new.hours_a_week <> old.hours_a_week or new.from_day <> old.from_day
            or new.approved_by is distinct from old.approved_by then
        raise exception 'A period of employment is never changed. A raise is a new row.';
    end if;
    return new;
end $$;

create trigger employment_keeps_its_pay
    before update on employment
    for each row execute function employment_keeps_its_pay();

create table training (
    id         bigint generated always as identity primary key,
    person_id  bigint not null references people (id),
    skill      text   not null check (btrim(skill) <> ''),
    learned_on date   not null,
    unique (person_id, skill)
);
comment on table training is 'People: something a person has learned.';

create table hours_worked (
    id        bigint generated always as identity primary key,
    person_id bigint       not null references people (id),
    day       date         not null,
    hours     numeric(4,2) not null check (hours > 0 and hours <= 24),
    unique (person_id, day)
);
comment on table hours_worked is 'People: one day of a person''s work. Employee services gives the hours to Finance.';

-- Giving a role, ending one, a promotion and a raise are proposed by one person and decided by another.
create table people_changes (
    id               bigint generated always as identity primary key,
    kind             text        not null check (kind in ('Role', 'Promotion', 'End of a role', 'Raise')),
    person_id        bigint      not null references people (id),
    -- The role given, the role promoted to, or the role that ends.
    role_id          integer     references roles (id),
    -- A promotion: the step before it. The end of a role: the row that ends.
    assignment_id    bigint      references role_assignments (id),
    -- A raise: the new period of employment.
    employment_type  text        check (employment_type in ('Full-time', 'Part-time', 'Contract')),
    hourly_pay_cents integer     check (hourly_pay_cents > 0),
    hours_a_week     smallint    check (hours_a_week between 1 and 60),
    to_day           date,
    why              text        not null check (btrim(why) <> ''),
    proposed_by      bigint      not null references people (id),
    proposed_at      timestamptz not null,
    state            text        not null check (state in ('Waiting', 'Approved', 'Refused')),
    decided_by       bigint      references people (id),
    decided_at       timestamptz,
    check ((kind = 'Raise') = (role_id is null)),
    check ((kind = 'Raise') = (hourly_pay_cents is not null and hours_a_week is not null and employment_type is not null)),
    check ((kind in ('Promotion', 'End of a role')) = (assignment_id is not null)),
    check ((state = 'Waiting') = (decided_at is null)),
    check ((decided_by is null) = (decided_at is null)),
    -- Nobody approves their own work: never the person it is about, and never the person who proposed it.
    constraint people_changes_not_about_yourself check (proposed_by <> person_id),
    constraint people_changes_decided_by_someone_else
        check (decided_by is null or (decided_by <> proposed_by and decided_by <> person_id))
);
create index people_changes_person on people_changes (person_id);
-- One change of a kind waits for a person at a time, so a double click proposes one.
create unique index people_changes_one_waiting on people_changes (person_id, kind, coalesce(role_id, 0)) where state = 'Waiting';
comment on table people_changes is 'People: a role, a promotion, the end of a role or a raise that one person proposed and another decides.';

-- A decision is never changed.
create function people_changes_stay_decided() returns trigger language plpgsql as $$
begin
    if old.state <> 'Waiting' then
        raise exception 'A decision about a role or a raise is never changed. Propose a new change.';
    end if;
    return new;
end $$;

create trigger people_changes_stay_decided
    before update on people_changes
    for each row execute function people_changes_stay_decided();

-- ---------------------------------------------------------------- 3. Finance

create table pay_runs (
    id          integer generated always as identity primary key,
    from_day    date not null,
    to_day      date not null check (to_day >= from_day),
    paid_at     timestamptz,
    approved_by bigint references people (id),
    unique (from_day, to_day)
);
comment on table pay_runs is 'Finance: a time we pay everyone.';

create table payslips (
    id               bigint generated always as identity primary key,
    pay_run_id       integer      not null references pay_runs (id),
    person_id        bigint       not null references people (id),
    hours            numeric(6,2) not null check (hours > 0),
    hourly_pay_cents integer      not null check (hourly_pay_cents > 0),
    amount_cents     bigint       not null check (amount_cents > 0),
    unique (pay_run_id, person_id)
);
comment on table payslips is 'Finance: what one person was paid in a pay run. Private: pay.';

create table budgets (
    id            integer generated always as identity primary key,
    department_id smallint not null references departments (id),
    amount_cents  bigint   not null check (amount_cents > 0),
    from_day      date     not null,
    to_day        date     not null check (to_day >= from_day),
    unique (department_id, from_day)
);
comment on table budgets is 'Finance: what a department may spend.';

-- 2027, made up: the company's salaries of $5 million and its other costs of $6.4 million, by department.
insert into budgets (department_id, amount_cents, from_day, to_day)
select d.id, b.dollars * 100, date '2027-01-01', date '2027-12-31'
from (values
    ('executive', 400000), ('legal', 250000), ('people', 300000), ('finance', 350000), ('product', 300000),
    ('sales', 1400000), ('operations', 7200000), ('service', 400000), ('technology', 500000),
    ('projects', 200000), ('security', 100000)
) as b (department_key, dollars)
join departments d on d.key = b.department_key;

-- ---------------------------------------------------------------- 10. Security

-- Five wrong passwords in a row pause sign-in for that account for 15 minutes.
alter table accounts
    add column wrong_passwords smallint not null default 0 check (wrong_passwords >= 0),
    add column paused_until timestamptz;

create table incidents (
    id            bigint generated always as identity primary key,
    what_happened text        not null check (btrim(what_happened) <> ''),
    happened_at   timestamptz not null,
    what_we_did   text        check (btrim(what_we_did) <> ''),
    -- Who entered and closed it: the person, and their name as it was. The admin is an account without a person.
    entered_by    bigint      references people (id),
    entered_by_name text      not null check (btrim(entered_by_name) <> ''),
    entered_at    timestamptz not null,
    closed_by     bigint      references people (id),
    closed_by_name text       check (btrim(closed_by_name) <> ''),
    closed_at     timestamptz,
    check ((closed_at is null) = (closed_by_name is null)),
    -- An incident is closed only once we wrote what we did.
    constraint incidents_closed_say_what_we_did check (closed_at is null or what_we_did is not null)
);
comment on table incidents is 'Security: something that went wrong with security: what happened, when, and what we did.';

-- ---------------------------------------------------------------- Executive Leadership

create table goals (
    id            integer generated always as identity primary key,
    -- What is counted: the results count it from the other departments'' data.
    measure       text    not null check (measure in ('asked', 'got-a-price', 'signed', 'finished')),
    what          text    not null check (btrim(what) <> ''),
    -- Where the company stood when the goal was set, and where it wants to be, each week.
    today         integer not null check (today >= 0),
    how_much      integer not null check (how_much > 0),
    by_when       date    not null,
    set_by        bigint  references people (id),
    set_at        timestamptz not null default now()
);
comment on table goals is 'Executive Leadership: a goal: what, how much, by when. A new goal for the same measure is a new row.';

-- The business plan: "100 homes a week, up from 80."
insert into goals (measure, what, today, how_much, by_when) values
    ('finished', 'Homes made smart each week', 80, 100, date '2027-12-31');
