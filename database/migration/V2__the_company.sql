-- The company as homeification-company.md describes it:
-- Executive Leadership and ten departments, 26 teams, seven generic roles, 115 roles.

insert into departments (id, key, name, position) values
    (0,  'executive',  'Executive Leadership',  0),
    (1,  'legal',      'Legal and Compliance',  1),
    (2,  'people',     'People',                2),
    (3,  'finance',    'Finance',               3),
    (4,  'product',    'Product and Services',  4),
    (5,  'sales',      'Sales and Marketing',   5),
    (6,  'operations', 'Operations',            6),
    (7,  'service',    'Customer Service',      7),
    (8,  'technology', 'Technology',            8),
    (9,  'projects',   'Project Management',    9),
    (10, 'security',   'Security',              10);

insert into teams (department_id, key, name) values
    (1,  'legal',                     'Legal'),
    (1,  'compliance',                'Compliance'),
    (2,  'talent-acquisition',        'Talent acquisition'),
    (2,  'learning-and-development',  'Learning and development'),
    (2,  'compensation-and-benefits', 'Compensation and benefits'),
    (2,  'employee-services',         'Employee services'),
    (3,  'financial-planning',        'Financial planning'),
    (3,  'accounting',                'Accounting'),
    (3,  'payroll',                   'Payroll'),
    (4,  'tangible-products',         'Tangible products'),
    (4,  'intangible-products',       'Intangible products'),
    (4,  'services',                  'Services'),
    (5,  'marketing',                 'Marketing'),
    (5,  'sales',                     'Sales'),
    (6,  'installation',              'Installation'),
    (6,  'supply-chain',              'Supply chain'),
    (6,  'facilities',                'Facilities'),
    (7,  'customer-support',          'Customer support'),
    (7,  'customer-experience',       'Customer experience'),
    (8,  'development',               'Development'),
    (8,  'testing',                   'Testing'),
    (8,  'devops',                    'DevOps'),
    (8,  'it-support',                'IT support'),
    (9,  'project',                   'Project'),
    (10, 'physical-security',         'Physical security'),
    (10, 'cyber-security',            'Cyber security');

insert into generic_roles (id, key, name, level, promoted_to, what_it_does) values
    (1, 'founder',    'Founder',                 1, null, 'Sets the company''s direction, and approves its plans and budgets'),
    (2, 'ceo',        'Chief executive officer', 2, null, 'Leads the whole company, makes the daily decisions, and leads the chiefs'),
    (3, 'chief',      'Chief',                   3, null, 'Leads one department: sets its goals, divides its budget, and answers for everything it does'),
    (4, 'manager',    'Manager',                 4, 3,    'Leads one team: plans the work, assigns it, checks it, trains the people, and handles the hardest cases'),
    (5, 'specialist', 'Specialist',              5, 4,    'Does the work that needs deep knowledge, makes the expert decisions, and guides the analysts and associates'),
    (6, 'analyst',    'Analyst',                 6, 5,    'Gathers and studies information, reports what it means, and watches for problems'),
    (7, 'associate',  'Associate',               7, 6,    'Does the routine work, prepares documents, keeps the records, and learns the team''s work');

-- The founder and the chief executive officer.
insert into roles (department_id, team_id, generic_role_id, key, title) values
    (0, null, 1, 'founder', 'Founder'),
    (0, null, 2, 'ceo',     'Chief executive officer');

-- One chief for each department.
insert into roles (department_id, team_id, generic_role_id, key, title) values
    (1,  null, 3, 'chief-legal',      'Chief legal and compliance officer'),
    (2,  null, 3, 'chief-people',     'Chief people officer'),
    (3,  null, 3, 'chief-finance',    'Chief financial officer'),
    (4,  null, 3, 'chief-product',    'Chief product officer'),
    (5,  null, 3, 'chief-sales',      'Chief sales and marketing officer'),
    (6,  null, 3, 'chief-operations', 'Chief operating officer'),
    (7,  null, 3, 'chief-service',    'Chief customer officer'),
    (8,  null, 3, 'chief-technology', 'Chief technology officer'),
    (9,  null, 3, 'chief-projects',   'Chief project officer'),
    (10, null, 3, 'chief-security',   'Chief security officer');

-- Every team has a manager, a specialist, an analyst and an associate.
-- A title is the team and the role. Project Management's one team has no manager: its chief leads it.
insert into roles (department_id, team_id, generic_role_id, key, title)
select t.department_id, t.id, g.id, t.key || '-' || g.key, t.name || ' ' || lower(g.name)
from teams t
cross join generic_roles g
where g.level between 4 and 7
  and not (t.key = 'project' and g.key = 'manager')
order by t.id, g.level;

-- Every role may open its own department's part of the admin portal.
insert into role_access (role_id, permission)
select r.id, 'portal.' || d.key
from roles r
join departments d on d.id = r.department_id;

-- Cyber security gives each role the access it needs, so it manages the accounts.
insert into role_access (role_id, permission)
select r.id, 'security.accounts.manage'
from roles r
left join teams t on t.id = r.team_id
where t.key = 'cyber-security' or r.key = 'chief-security';
