-- Part 9: backups, watching and safety.
-- Technology keeps the result of each run of the tests. The sessions table gets an index, so the
-- nightly clean-up and "Who is signed in" stay fast when many sessions have ended.

create table test_results (
    id      bigint generated always as identity primary key,
    -- Which tests ran: the backend's, the pages', or the whole thing in a browser.
    suite   text        not null check (suite in ('Backend', 'Pages', 'Browser')),
    version text        not null check (btrim(version) <> '' and length(version) <= 100),
    ran_at  timestamptz not null default now(),
    passed  integer     not null check (passed >= 0),
    failed  integer     not null check (failed >= 0),
    -- A run with no tests is not a result.
    constraint test_results_ran_something check (passed + failed > 0)
);
create index test_results_ran_at on test_results (ran_at desc);
comment on table test_results is 'Technology: one run of the website''s tests. Never changed or deleted.';

create trigger test_results_never_change
    before update or delete on test_results
    for each row execute function refuse_change();

-- Technology, and the roles that run the demo, read the results and add one after a run.
insert into role_access (role_id, permission)
select x.role_id, p.permission
from role_access x
cross join (values ('technology.test-results.read'), ('technology.test-results.add')) as p (permission)
where x.permission = 'technology.demo.run';

create index sessions_expires_at on sessions (expires_at);
