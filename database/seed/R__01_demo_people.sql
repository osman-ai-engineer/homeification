-- The made-up people behind the demo accounts, and Maya.
-- Flyway runs this file again whenever it changes, so every statement can be repeated safely.
-- Their accounts are created by the backend from demo-accounts.json, because passwords must be scrambled.

insert into people (first_name, last_name, work_email) values
    ('Nora',   'Lindqvist', 'nora.lindqvist@homeification.example'),
    ('Victor', 'Adeyemi',   'victor.adeyemi@homeification.example'),
    ('Grace',  'Liu',       'grace.liu@homeification.example'),
    ('Priya',  'Raman',     'priya.raman@homeification.example'),
    ('Marcus', 'Bell',      'marcus.bell@homeification.example'),
    ('Elena',  'Petrova',   'elena.petrova@homeification.example'),
    ('Omar',   'Haddad',    'omar.haddad@homeification.example'),
    ('Luis',   'Ortega',    'luis.ortega@homeification.example'),
    ('Dana',   'Brooks',    'dana.brooks@homeification.example'),
    ('Amara',  'Nwosu',     'amara.nwosu@homeification.example'),
    ('Ruth',   'Cohen',     'ruth.cohen@homeification.example'),
    ('Sam',    'Carter',    'sam.carter@homeification.example'),
    ('Kenji',  'Tanaka',    'kenji.tanaka@homeification.example'),
    ('Ines',   'Moreau',    'ines.moreau@homeification.example')
on conflict (lower(work_email)) do nothing;

insert into role_assignments (person_id, role_id, starts_on)
select p.id, r.id, date '2026-01-05'
from (values
    ('nora.lindqvist@homeification.example', 'founder'),
    ('victor.adeyemi@homeification.example', 'ceo'),
    ('grace.liu@homeification.example',      'sales-manager'),
    ('priya.raman@homeification.example',    'sales-specialist'),
    ('marcus.bell@homeification.example',    'sales-specialist'),
    ('elena.petrova@homeification.example',  'project-specialist'),
    ('omar.haddad@homeification.example',    'supply-chain-specialist'),
    ('luis.ortega@homeification.example',    'installation-manager'),
    ('dana.brooks@homeification.example',    'installation-specialist'),
    ('amara.nwosu@homeification.example',    'accounting-associate'),
    ('ruth.cohen@homeification.example',     'customer-support-manager'),
    ('sam.carter@homeification.example',     'customer-support-specialist'),
    ('kenji.tanaka@homeification.example',   'customer-experience-specialist'),
    ('ines.moreau@homeification.example',    'cyber-security-specialist')
) as a (work_email, role_key)
join people p on lower(p.work_email) = a.work_email
join roles r on r.key = a.role_key
where not exists (
    select 1 from role_assignments x where x.person_id = p.id and x.role_id = r.id
);

insert into customers (first_name, last_name, phone, email) values
    ('Maya', 'Okafor', '717-555-0101', 'maya.okafor@example.com')
on conflict (lower(email)) do nothing;
