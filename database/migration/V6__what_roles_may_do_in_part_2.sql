-- What each role may see or do in part 2.

-- A sales specialist calls the customer and writes down what they want. The sales manager helps
-- when a specialist is away, and handles the hardest cases. Analysts and associates see the list.
insert into role_access (role_id, permission)
select r.id, 'sales.calls.make'
from roles r
where r.key in ('sales-specialist', 'sales-manager');

-- The sales manager is told when a customer waits too long. The sales analyst watches for problems,
-- and the chief answers for the department.
insert into role_access (role_id, permission)
select r.id, 'sales.requests.oversee'
from roles r
where r.key in ('sales-manager', 'sales-analyst', 'chief-sales');

-- Product and Services keeps the outlet guide. Everyone who works the list of requests reads it.
insert into role_access (role_id, permission)
select r.id, 'product.outlet-guide.read'
from roles r
join departments d on d.id = r.department_id
where d.key = 'product'
   or exists (select 1 from role_access x where x.role_id = r.id and x.permission = 'sales.requests.work');

-- The Tangible products team keeps the guide up to date: its manager and its specialist decide, with the chief.
insert into role_access (role_id, permission)
select r.id, 'product.outlet-guide.edit'
from roles r
where r.key in ('tangible-products-manager', 'tangible-products-specialist', 'chief-product');

-- Technology keeps the test inbox, and the roles that manage the accounts read it too.
insert into role_access (role_id, permission)
select r.id, 'technology.emails.read'
from roles r
join departments d on d.id = r.department_id
where d.key = 'technology'
   or exists (select 1 from role_access x where x.role_id = r.id and x.permission = 'security.accounts.manage');
