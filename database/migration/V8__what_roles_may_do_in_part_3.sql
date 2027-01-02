-- What each role may see or do in part 3.

-- A sales specialist checks the customer's list and photos, and writes and sends the quote. The
-- sales manager helps when a specialist is away.
insert into role_access (role_id, permission)
select r.id, 'sales.quotes.write'
from roles r
where r.key in ('sales-specialist', 'sales-manager');

-- Nobody approves their own work: the sales manager checks every quote above $5,000 before it is
-- sent. The chief can check one the sales manager wrote.
insert into role_access (role_id, permission)
select r.id, 'sales.quotes.check'
from roles r
where r.key in ('sales-manager', 'chief-sales');

-- Product and Services keeps the home-check guide. Anyone can read it on the website; the whole
-- department sees its page in the portal, and the Services team, which designs the home check, changes it.
insert into role_access (role_id, permission)
select r.id, 'product.home-check-guide.read'
from roles r
join departments d on d.id = r.department_id
where d.key = 'product';

insert into role_access (role_id, permission)
select r.id, 'product.home-check-guide.edit'
from roles r
where r.key in ('services-manager', 'services-specialist', 'chief-product');

-- The price guide: Product and Services, and everyone who works the list of requests, read it.
-- The Tangible products team keeps it up to date, as it keeps the outlet guide.
insert into role_access (role_id, permission)
select r.id, 'product.price-guide.read'
from roles r
join departments d on d.id = r.department_id
where d.key = 'product'
   or exists (select 1 from role_access x where x.role_id = r.id and x.permission = 'sales.requests.work');

insert into role_access (role_id, permission)
select r.id, 'product.price-guide.edit'
from roles r
where r.key in ('tangible-products-manager', 'tangible-products-specialist', 'chief-product');

-- A question from Sales about something that isn't in the price guide: the department sees it,
-- and the roles that keep the price guide answer it.
insert into role_access (role_id, permission)
select r.id, 'product.questions.see'
from roles r
join departments d on d.id = r.department_id
where d.key = 'product';

insert into role_access (role_id, permission)
select r.id, 'product.questions.answer'
from roles r
where r.key in ('tangible-products-manager', 'tangible-products-specialist', 'chief-product');

-- Operations: the Installation team sees the open days and the visits, and whoever went to a home
-- enters the counts and photos. The installation manager plans: the room on each day, and who goes.
insert into role_access (role_id, permission)
select r.id, p.permission
from roles r
left join teams t on t.id = r.team_id
cross join (values ('operations.visits.see'), ('operations.visits.do')) as p (permission)
where t.key = 'installation';

insert into role_access (role_id, permission)
select r.id, 'operations.visits.see'
from roles r
where r.key = 'chief-operations';

insert into role_access (role_id, permission)
select r.id, 'operations.visits.plan'
from roles r
where r.key in ('installation-manager', 'chief-operations');

-- Finance sees every pretend payment. It changes none: a payment is never changed.
insert into role_access (role_id, permission)
select r.id, 'finance.payments.see'
from roles r
join departments d on d.id = r.department_id
where d.key = 'finance';
