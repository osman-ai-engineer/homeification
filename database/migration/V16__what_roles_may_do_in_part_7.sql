-- What each role may see or do in part 7.

-- Customer Service sees every ticket (service.tickets.see, from part 1). The Customer support team
-- answers them: "Tickets, and refunds up to $100". The chief can, when the team needs help.
insert into role_access (role_id, permission)
select r.id, p.permission
from roles r
left join teams t on t.id = r.team_id
cross join (values ('service.tickets.work'), ('service.refunds.ask')) as p (permission)
where t.key = 'customer-support' or r.key = 'chief-service';

-- Rule 4's exception: a customer support specialist approves a small refund alone, up to $100 for one
-- customer in all. The customer support manager can do what the specialists do. Above the limit the
-- manager decides (service.refunds.decide, from part 4), and never a refund they asked for themselves.
insert into role_access (role_id, permission)
select r.id, 'service.refunds.small'
from roles r
where r.key in ('customer-support-specialist', 'customer-support-manager');

-- The Customer experience team writes the help articles, and asks customers if they are happy.
insert into role_access (role_id, permission)
select r.id, 'service.articles.edit'
from roles r
left join teams t on t.id = r.team_id
where t.key = 'customer-experience' or r.key = 'chief-service';

-- Customer Service reads what customers answered, with their record.
insert into role_access (role_id, permission)
select r.id, 'service.answers.see'
from roles r
join departments d on d.id = r.department_id
where d.key = 'service';

-- Product and Services keeps the support packages we offer. Customer Service sells them, so it reads them.
insert into role_access (role_id, permission)
select r.id, 'product.package-guide.read'
from roles r
join departments d on d.id = r.department_id
where d.key in ('product', 'service');

-- "Sam tells Operations and Product and Services what happened": both departments read the lessons,
-- and so does Customer Service, which tells them.
insert into role_access (role_id, permission)
select r.id, 'lessons.read'
from roles r
join departments d on d.id = r.department_id
where d.key in ('operations', 'product', 'service');

-- Who says "we took this up" for their department: its chief, its managers and its specialists.
insert into role_access (role_id, permission)
select r.id, 'lessons.take-up'
from roles r
join departments d on d.id = r.department_id
join generic_roles g on g.id = r.generic_role_id
where d.key in ('operations', 'product') and g.key in ('chief', 'manager', 'specialist');

-- "Every week, Nora, who started the company, reads what the customers say." The chief executive
-- officer reads the results of each week too.
insert into role_access (role_id, permission)
select r.id, 'executive.answers.read'
from roles r
where r.key in ('founder', 'ceo');
