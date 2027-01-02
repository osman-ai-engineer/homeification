-- What we sell and install is called a "smart device" everywhere people read it. Three of those
-- words are in the database itself. The tables and the columns keep their names.

-- What we did in a fix. A done fix never changes, so its guard steps aside while the word does.
alter table fixes drop constraint fixes_outcome_check;
alter table fixes disable trigger fixes_are_kept;
update fixes set outcome = 'Replaced a smart device' where outcome = 'Replaced a piece';
alter table fixes enable trigger fixes_are_kept;
alter table fixes add constraint fixes_outcome_check
    check (outcome in ('Fixed', 'Replaced a smart device', 'Took it out'));

-- What the supply chain specialist answers for, on the page of a role.
update responsibilities set what = 'Orders the smart devices, and checks them when they arrive'
where what = 'Orders the pieces, and checks them when they arrive';

-- The same rule as before, with the new word in its message.
create or replace function orders_guard() returns trigger language plpgsql as $$
begin
    if new.arrived_at is not null and exists (select 1 from order_lines l where l.order_id = new.id and l.arrived < l.how_many) then
        raise exception 'An order has arrived only when every smart device has arrived.';
    end if;
    return new;
end $$;
