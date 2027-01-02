-- What each role may see or do in part 1.

-- The Sales team sees and works the list of requests.
insert into role_access (role_id, permission)
select r.id, 'sales.requests.work'
from roles r
left join teams t on t.id = r.team_id
where t.key = 'sales' or r.key = 'chief-sales';

-- A customer's record is read by the departments that work for customers.
insert into role_access (role_id, permission)
select r.id, 'customers.record.read'
from roles r
join departments d on d.id = r.department_id
where d.key in ('sales', 'operations', 'service', 'projects', 'finance');

-- Customer Service sees the questions from the contact form, and the chatbot's counts.
insert into role_access (role_id, permission)
select r.id, p.permission
from roles r
join departments d on d.id = r.department_id
cross join (values ('service.tickets.see'), ('service.chats.see')) as p (permission)
where d.key = 'service';

-- Technology, and the roles that manage the accounts, move the company's clock and start the demo over.
insert into role_access (role_id, permission)
select r.id, 'technology.demo.run'
from roles r
join departments d on d.id = r.department_id
where d.key = 'technology'
   or exists (select 1 from role_access x where x.role_id = r.id and x.permission = 'security.accounts.manage');
