-- What each role may see or do in part 4.

-- Legal and Compliance reads the agreement's terms. The Legal team writes the customer agreement,
-- so its manager and its specialist add a new version, with the chief.
insert into role_access (role_id, permission)
select r.id, 'legal.terms.read'
from roles r
join departments d on d.id = r.department_id
where d.key = 'legal';

insert into role_access (role_id, permission)
select r.id, 'legal.terms.write'
from roles r
where r.key in ('legal-manager', 'legal-specialist', 'chief-legal');

-- Project Management sees the requests that are signed and paid: its new projects.
insert into role_access (role_id, permission)
select r.id, 'projects.new.see'
from roles r
join departments d on d.id = r.department_id
where d.key = 'projects';

-- Customer support handles refund requests: the team sees them. A refund the policy leaves open is
-- decided by the customer support manager, and the chief can decide when the manager asked for it.
insert into role_access (role_id, permission)
select r.id, 'service.refunds.see'
from roles r
left join teams t on t.id = r.team_id
where t.key = 'customer-support' or r.key = 'chief-service';

insert into role_access (role_id, permission)
select r.id, 'service.refunds.decide'
from roles r
where r.key in ('customer-support-manager', 'chief-service');

-- Finance sees the refunds beside the payments (finance.payments.see, from part 3). The Accounting
-- team pays refunds: only an accounting role presses "Pay the refund".
insert into role_access (role_id, permission)
select r.id, 'finance.refunds.pay'
from roles r
left join teams t on t.id = r.team_id
where t.key = 'accounting';
