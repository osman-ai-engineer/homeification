-- Once the smart devices have arrived, the project specialist schedules the installation, and the
-- job goes to the installation manager, who chooses the team.

alter table projects
    add column team_asked_at timestamptz,
    add column team_asked_by bigint references people (id),
    add check ((team_asked_at is null) = (team_asked_by is null));
comment on column projects.team_asked_at is 'When the project specialist scheduled the installation: from then on the installation manager chooses the team.';

-- Only Operations chooses the team: the installation manager and the chief of operations, who
-- both have operations.installations.plan. Project Management sees the team, and no longer chooses it.
delete from role_access where permission = 'projects.team.choose';
