-- What each role may see or do in part 6.

-- The test list and the fixes belong to the job: the installation specialist of a job works on it
-- with operations.jobs.do, and the installation team sees it with operations.jobs.see (both from
-- part 5). A project specialist closes a project with projects.run (part 5).

-- Finance sees the last payments beside the others (finance.payments.see, from part 3). The
-- Accounting team calls about a last payment that is still open, and agrees on a way to pay in parts.
insert into role_access (role_id, permission)
select r.id, 'finance.payments.collect'
from roles r
join teams t on t.id = r.team_id
where t.key = 'accounting';

-- Operations hands a finished customer over to Customer Service: the whole department sees its customers.
insert into role_access (role_id, permission)
select r.id, 'service.customers.see'
from roles r
join departments d on d.id = r.department_id
where d.key = 'service';
