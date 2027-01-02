-- The hundred people of homeification-company.md: Executive Leadership 2, Legal and Compliance 3,
-- People 5, Finance 6, Product and Services 5, Sales and Marketing 12, Operations 47, Customer
-- Service 7, Technology 6, Project Management 5, Security 2.
-- The fourteen people of the demo accounts and the thirty-nine installers exist already. The other
-- forty-seven are made up here, with names nobody has. They have no accounts and never sign in.
-- Flyway runs this file again whenever it changes, so every statement can be repeated safely.

create temporary table made_up_people (n integer, first_name text, last_name text, role_key text) on commit drop;
insert into made_up_people values
    (1,  'Linnet',   'Ambergate',    'chief-legal'),
    (2,  'Garnet',   'Brackenridge', 'legal-specialist'),
    (3,  'Pearl',    'Copperbeech',  'compliance-specialist'),
    (4,  'Marigold', 'Dewhurst',     'chief-people'),
    (5,  'Sparrow',  'Elmstead',     'talent-acquisition-specialist'),
    (6,  'Lark',     'Fernhollow',   'learning-and-development-specialist'),
    (7,  'Finch',    'Glenhaven',    'compensation-and-benefits-specialist'),
    (8,  'Dove',     'Hawkridge',    'employee-services-specialist'),
    (9,  'Sterling', 'Inglenook',    'chief-finance'),
    (10, 'Penny',    'Jadewater',    'financial-planning-specialist'),
    (11, 'Florin',   'Kettleby',     'accounting-manager'),
    (12, 'Ducat',    'Lambsdown',    'accounting-specialist'),
    (13, 'Guilder',  'Mapleton',     'payroll-specialist'),
    (14, 'Opal',     'Nighthaven',   'chief-product'),
    (15, 'Onyx',     'Oldacre',      'tangible-products-specialist'),
    (16, 'Jade',     'Pennywhistle', 'tangible-products-analyst'),
    (17, 'Amber',    'Quarrymoor',   'intangible-products-specialist'),
    (18, 'Topaz',    'Rushbrook',    'services-specialist'),
    (19, 'Sunny',    'Saltmarsh',    'chief-sales'),
    (20, 'Sky',      'Tidewater',    'sales-specialist'),
    (21, 'Storm',    'Upland',       'sales-specialist'),
    (22, 'Rain',     'Vinehall',     'sales-analyst'),
    (23, 'Misty',    'Wheatcroft',   'sales-associate'),
    (24, 'Gale',     'Yewbank',      'sales-associate'),
    (25, 'Dawn',     'Zephyrhill',   'marketing-manager'),
    (26, 'Frost',    'Aldergrove',   'marketing-specialist'),
    (27, 'Breeze',   'Birchfield',   'marketing-associate'),
    (28, 'River',    'Cragmoor',     'chief-operations'),
    (29, 'Lake',     'Driftwood',    'supply-chain-manager'),
    (30, 'Marsh',    'Emberton',     'supply-chain-associate'),
    (31, 'Stone',    'Fallowmere',   'facilities-manager'),
    (32, 'Clay',     'Gorsefield',   'facilities-associate'),
    (33, 'Harmony',  'Hollowell',    'chief-service'),
    (34, 'Melody',   'Islewood',     'customer-support-specialist'),
    (35, 'Carol',    'Jessamy',      'customer-support-associate'),
    (36, 'Lyric',    'Kirkwell',     'customer-experience-analyst'),
    (37, 'Pixel',    'Lanternwood',  'chief-technology'),
    (38, 'Vector',   'Millrace',     'development-manager'),
    (39, 'Cipher',   'Netherby',     'development-specialist'),
    (40, 'Logic',    'Otterburn',    'testing-specialist'),
    (41, 'Binary',   'Pinfold',      'devops-specialist'),
    (42, 'Quartz',   'Quickthorn',   'it-support-specialist'),
    (43, 'Atlas',    'Ridgewell',    'chief-projects'),
    (44, 'Compass',  'Sandhollow',   'project-specialist'),
    (45, 'Chart',    'Tanglewood',   'project-analyst'),
    (46, 'Beacon',   'Umberfield',   'project-associate'),
    (47, 'Garrison', 'Vaultmoor',    'chief-security');

insert into people (first_name, last_name, work_email)
select first_name, last_name, lower(first_name || '.' || last_name) || '@homeification.example'
from made_up_people
order by n
on conflict (lower(work_email)) do nothing;

-- Everyone has a drawn picture, never a photo: three numbers for the face, the hair and the shirt.
update people
set avatar = (id * 7 % 6) || ':' || (id * 5 % 8) || ':' || (id * 3 % 6)
where avatar is null;

insert into role_assignments (person_id, role_id, starts_on)
select p.id, r.id, date '2026-01-05'
from made_up_people m
join people p on lower(p.work_email) = lower(m.first_name || '.' || m.last_name) || '@homeification.example'
join roles r on r.key = m.role_key
where not exists (select 1 from role_assignments x where x.person_id = p.id);

-- "Someone who went from associate to manager has four rows, one for each step." The sales manager of
-- the demo accounts is that someone: three earlier steps, each approved by the founder of the company.
insert into role_assignments (person_id, role_id, starts_on, ends_on, approved_by)
select p.id, r.id, s.starts_on, s.ends_on, f.id
from (values
    ('sales-associate',  date '2022-03-01', date '2023-04-03'),
    ('sales-analyst',    date '2023-04-03', date '2024-06-03'),
    ('sales-specialist', date '2024-06-03', date '2026-01-05')
) as s (role_key, starts_on, ends_on)
join people p on lower(p.work_email) = 'grace.liu@homeification.example'
join people f on lower(f.work_email) = 'nora.lindqvist@homeification.example'
join roles r on r.key = s.role_key
where not exists (select 1 from role_assignments x where x.person_id = p.id and x.role_id = r.id);

-- Private details, all made up: nobody lives at these addresses, and the phone numbers can't be called.
-- Everyone who fills a role and has none yet gets them, in the order of their work email.
with numbered as (
    select p.id, row_number() over (order by lower(p.work_email)) as n
    from people p
    where exists (select 1 from role_assignments a where a.person_id = p.id)
)
update people p
set address = (100 + numbered.n * 3) || ' Example ' || (array['Street', 'Lane', 'Road', 'Avenue'])[numbered.n % 4 + 1]
                  || ', Harrisburg, PA 17101',
    phone = '223-555-01' || lpad((numbered.n % 100)::text, 2, '0'),
    emergency_contact = 'A made-up relative, 223-555-01' || lpad(((numbered.n + 50) % 100)::text, 2, '0')
from numbered
where numbered.id = p.id and p.address is null and p.phone is null and p.emergency_contact is null;

-- Everyone's employment since the company started keeping it: full-time, 40 hours a week, paid inside
-- the range of their role. Two people show the other kinds: one works part-time, and one has a contract.
insert into employment (person_id, type, hourly_pay_cents, hours_a_week, from_day, to_day)
select p.id,
       case lower(p.work_email)
           when 'breeze.birchfield@homeification.example' then 'Part-time'
           when 'clay.gorsefield@homeification.example' then 'Contract'
           else 'Full-time' end,
       -- A made-up place inside the range, the same every time for the same person.
       r.hourly_pay_from_cents + ((p.id * 37) % 5) * ((r.hourly_pay_to_cents - r.hourly_pay_from_cents) / 5),
       case when lower(p.work_email) = 'breeze.birchfield@homeification.example' then 20 else 40 end,
       date '2026-01-05',
       case when lower(p.work_email) = 'clay.gorsefield@homeification.example' then date '2027-06-30' end
from people p
join role_assignments a on a.person_id = p.id and a.ends_on is null
join roles r on r.id = a.role_id
where not exists (select 1 from employment e where e.person_id = p.id)
  and a.id = (select min(x.id) from role_assignments x where x.person_id = p.id and x.ends_on is null);

-- What people learned. Everyone had the first day; the installers also learned to install.
insert into training (person_id, skill, learned_on)
select p.id, 'How Homeification works: the departments, the roles and the four rules', date '2026-01-05'
from people p
where exists (select 1 from role_assignments a where a.person_id = p.id)
on conflict (person_id, skill) do nothing;

insert into training (person_id, skill, learned_on)
select distinct a.person_id, 'Installing plugs, bulbs, sensors and the hub', date '2026-01-12'
from role_assignments a
join roles r on r.id = a.role_id
join teams t on t.id = r.team_id
where t.key = 'installation' and a.ends_on is null
on conflict (person_id, skill) do nothing;

-- Who confirmed the rule about the lowest pay: the compliance specialist.
update employment_rules e
set confirmed_by = p.id
from people p
where lower(p.work_email) = 'pearl.copperbeech@homeification.example' and e.confirmed_by is null;

-- Payroll has its tables, and no pages yet. One made-up pay run shows what they hold: two weeks of
-- December 2026 for three people, approved by the chief financial officer.
insert into hours_worked (person_id, day, hours)
select p.id, d.day::date, 8
from people p
cross join generate_series(date '2026-12-14', date '2026-12-25', interval '1 day') as d (day)
where lower(p.work_email) in ('priya.raman@homeification.example', 'dana.brooks@homeification.example',
                              'sam.carter@homeification.example')
  and extract(isodow from d.day) < 6
on conflict (person_id, day) do nothing;

insert into pay_runs (from_day, to_day, paid_at, approved_by)
select date '2026-12-14', date '2026-12-27', timestamptz '2026-12-31 12:00:00-05', p.id
from people p
where lower(p.work_email) = 'sterling.inglenook@homeification.example'
on conflict (from_day, to_day) do nothing;

insert into payslips (pay_run_id, person_id, hours, hourly_pay_cents, amount_cents)
select run.id, h.person_id, sum(h.hours), e.hourly_pay_cents, (sum(h.hours) * e.hourly_pay_cents)::bigint
from pay_runs run
join hours_worked h on h.day between run.from_day and run.to_day
join employment e on e.person_id = h.person_id and e.to_day is null
where run.from_day = date '2026-12-14'
group by run.id, h.person_id, e.hourly_pay_cents
on conflict (pay_run_id, person_id) do nothing;
