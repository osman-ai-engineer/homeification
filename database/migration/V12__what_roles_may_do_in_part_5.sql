-- What each role may see or do in part 5.

-- Project Management sees every project. A project specialist runs one: takes it, asks for the
-- order, tells the customer, and keeps its risks and problems. The department has no manager, so
-- its chief can take a project over.
insert into role_access (role_id, permission)
select r.id, 'projects.see'
from roles r
join departments d on d.id = r.department_id
where d.key = 'projects';

insert into role_access (role_id, permission)
select r.id, 'projects.run'
from roles r
where r.key in ('project-specialist', 'chief-projects');

-- The project specialist chooses the team with the installation manager: both can.
insert into role_access (role_id, permission)
select r.id, 'projects.team.choose'
from roles r
where r.key in ('project-specialist', 'chief-projects', 'installation-manager');

-- Supply Chain sees the orders, places them, and ticks off what arrived. The chief reads along.
insert into role_access (role_id, permission)
select r.id, 'operations.orders.see'
from roles r
left join teams t on t.id = r.team_id
where t.key = 'supply-chain' or r.key = 'chief-operations';

insert into role_access (role_id, permission)
select r.id, 'operations.orders.work'
from roles r
join teams t on t.id = r.team_id
where t.key = 'supply-chain';

-- The installation team sees the calendar and its own jobs. The installation manager plans: when
-- nobody is free, the manager tells the customer.
insert into role_access (role_id, permission)
select r.id, p.permission
from roles r
join teams t on t.id = r.team_id
cross join (values ('operations.calendar.see'), ('operations.jobs.see')) as p (permission)
where t.key = 'installation';

insert into role_access (role_id, permission)
select r.id, 'operations.calendar.see'
from roles r
where r.key = 'chief-operations';

insert into role_access (role_id, permission)
select r.id, 'operations.installations.plan'
from roles r
where r.key in ('installation-manager', 'chief-operations');

-- Only an installation specialist marks the pieces of a job, and only on their own job.
insert into role_access (role_id, permission)
select r.id, 'operations.jobs.do'
from roles r
where r.key = 'installation-specialist';

-- Finance sees the supplier's bills beside the payments (finance.payments.see, from part 3). The
-- Accounting team pays them.
insert into role_access (role_id, permission)
select r.id, 'finance.supplier-bills.pay'
from roles r
join teams t on t.id = r.team_id
where t.key = 'accounting';

-- People keeps the days someone is away. Employee services enters them, with the chief. The
-- installation manager enters a day for someone of the installation team, who calls in sick.
insert into role_access (role_id, permission)
select r.id, 'people.days-away.see'
from roles r
join departments d on d.id = r.department_id
where d.key = 'people' or r.key in ('installation-manager', 'chief-operations');

insert into role_access (role_id, permission)
select r.id, 'people.days-away.enter'
from roles r
left join teams t on t.id = r.team_id
where t.key = 'employee-services' or r.key in ('chief-people', 'installation-manager');
