-- Part 8: what each role may do on People's and Security's pages, and who reads the weekly results.
-- "Who can see private data" in homeification-database.md decides the first four.

-- A person's name, roles, department and work email: everyone in the company. Each person also
-- opens "My page", which shows only their own record.
insert into role_access (role_id, permission)
select r.id, 'people.directory.read'
from roles r;

-- People keeps who fills each role, and each person's record.
insert into role_access (role_id, permission)
select r.id, p.permission
from roles r
join departments d on d.id = r.department_id
cross join (values ('people.company.read'), ('people.changes.read')) as p (permission)
where d.key = 'people';

-- A person's address, phone and emergency contact: People, and that person.
insert into role_access (role_id, permission)
select r.id, 'people.private.read'
from roles r
join departments d on d.id = r.department_id
where d.key = 'people';

-- Pay: People, Finance and that person.
insert into role_access (role_id, permission)
select r.id, 'people.pay.read'
from roles r
join departments d on d.id = r.department_id
where d.key in ('people', 'finance');

-- Employee services keeps each person's record: it proposes a role, a promotion and the end of a role.
insert into role_access (role_id, permission)
select r.id, 'people.roles.change'
from roles r
where r.key in ('employee-services-manager', 'employee-services-specialist', 'chief-people');

-- Compensation and benefits sets the pay: it proposes a raise.
insert into role_access (role_id, permission)
select r.id, 'people.pay.change'
from roles r
where r.key in ('compensation-and-benefits-manager', 'compensation-and-benefits-specialist', 'chief-people');

-- "The manager proposes a promotion, and the chief approves it." A chief decides for their own
-- department, and the chief executive officer or the founder for a chief. Which of them decides
-- one change is a rule in the backend; nobody decides a change they proposed, or one about themselves.
insert into role_access (role_id, permission)
select r.id, 'people.changes.approve'
from roles r
join generic_roles g on g.id = r.generic_role_id
where g.key in ('founder', 'ceo', 'chief');

-- Security: what each role may do, the history and the incidents, for the whole department.
insert into role_access (role_id, permission)
select r.id, p.permission
from roles r
join departments d on d.id = r.department_id
cross join (values ('security.access.read'), ('security.history.read'), ('security.incidents.manage')) as p (permission)
where d.key = 'security';

-- Cyber security manages the accounts (from part 0), so it also signs someone out.
insert into role_access (role_id, permission)
select r.id, 'security.sessions.manage'
from roles r
left join teams t on t.id = r.team_id
where t.key = 'cyber-security' or r.key = 'chief-security';

-- The results of each week, and the goals: the founder and the chief executive officer.
insert into role_access (role_id, permission)
select r.id, p.permission
from roles r
cross join (values ('executive.results.read'), ('executive.goals.set')) as p (permission)
where r.key in ('founder', 'ceo');
