-- The installation team: forty installers in four crews of ten, under one installation manager.
-- Dana Brooks, from the demo accounts, leads the first crew. The other thirty-nine are made up here,
-- with names nobody has. They have no accounts: they are chosen for installations, and never sign in.
-- Flyway runs this file again whenever it changes, so every statement can be repeated safely.

create temporary table made_up_installers (n integer, first_name text, last_name text) on commit drop;
insert into made_up_installers values
    (1, 'Alder', 'Ashdown'),       (2, 'Aspen', 'Brightwater'),   (3, 'Basil', 'Coldbrook'),
    (4, 'Birch', 'Dunmore'),       (5, 'Briar', 'Eastfield'),     (6, 'Cedar', 'Fairweather'),
    (7, 'Clove', 'Greenhollow'),   (8, 'Cypress', 'Highmoor'),    (9, 'Dale', 'Ironwood'),
    (10, 'Elm', 'Juniperhill'),    (11, 'Fennel', 'Kingsmead'),   (12, 'Fern', 'Larkspur'),
    (13, 'Flint', 'Meadowbank'),   (14, 'Hazel', 'Northgate'),    (15, 'Heath', 'Oakhaven'),
    (16, 'Indigo', 'Pinecrest'),   (17, 'Ivy', 'Quillfeather'),   (18, 'Jasper', 'Ravenscar'),
    (19, 'Juniper', 'Silverlake'), (20, 'Larch', 'Thistledown'),  (21, 'Laurel', 'Underhill'),
    (22, 'Linden', 'Valewood'),    (23, 'Maple', 'Westbrook'),    (24, 'Moss', 'Yarrowfield'),
    (25, 'Myrtle', 'Amberley'),    (26, 'Oakley', 'Bramblewood'), (27, 'Olive', 'Cloverdale'),
    (28, 'Peregrine', 'Dovecote'), (29, 'Poppy', 'Elderwood'),    (30, 'Quill', 'Foxglove'),
    (31, 'Reed', 'Goldcrest'),     (32, 'Robin', 'Harrowgate'),   (33, 'Rowan', 'Ivybridge'),
    (34, 'Sage', 'Kestrel'),       (35, 'Sorrel', 'Lindenfield'), (36, 'Tansy', 'Mossgrove'),
    (37, 'Thorn', 'Nettlebed'),    (38, 'Willow', 'Orchardson'),  (39, 'Wren', 'Pebbleford');

insert into people (first_name, last_name, work_email)
select first_name, last_name, lower(first_name || '.' || last_name) || '@homeification.example'
from made_up_installers
order by n
on conflict (lower(work_email)) do nothing;

-- In each crew of ten, the first four are installation specialists and the other six are
-- installation associates. Dana is the first of the first crew.
insert into role_assignments (person_id, role_id, starts_on)
select p.id, r.id, date '2026-01-05'
from made_up_installers m
join people p on lower(p.work_email) = lower(m.first_name || '.' || m.last_name) || '@homeification.example'
join roles r on r.key = case when m.n % 10 <= 3 then 'installation-specialist' else 'installation-associate' end
where not exists (select 1 from role_assignments x where x.person_id = p.id);

insert into crews (name, led_by)
select c.name, p.id
from (values
    (1, 'North crew', 'dana.brooks@homeification.example'),
    (2, 'East crew',  'elm.juniperhill@homeification.example'),
    (3, 'South crew', 'larch.thistledown@homeification.example'),
    (4, 'West crew',  'quill.foxglove@homeification.example')
) as c (position, name, leader)
join people p on lower(p.work_email) = c.leader
order by c.position
on conflict (name) do nothing;

insert into crew_members (crew_id, person_id, from_day)
select c.id, p.id, date '2026-01-05'
from (
    select 0 as n, 'dana.brooks@homeification.example' as work_email
    union all
    select n, lower(first_name || '.' || last_name) || '@homeification.example' from made_up_installers
) m
join people p on lower(p.work_email) = m.work_email
join crews c on c.name = (array['North crew', 'East crew', 'South crew', 'West crew'])[m.n / 10 + 1]
where not exists (select 1 from crew_members x where x.person_id = p.id and x.to_day is null)
order by m.n;

-- Everyone gets a drawn picture: a face, hair and a shirt colour, chosen from their number.
update people
set avatar = (id * 7 % 6) || ':' || (id * 5 % 8) || ':' || (id * 3 % 6)
where avatar is null;
