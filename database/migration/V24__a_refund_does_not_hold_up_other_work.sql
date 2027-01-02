-- The guard of refund requests, as it was, with a lighter lock on the customer. Two people who approve
-- for the same customer still go one after the other. Work that only points to that customer, such as
-- writing a note, no longer waits for them: two such waits could stop each other.
create or replace function refund_requests_guard() returns trigger language plpgsql as $$
declare
    paid bigint;
    others bigint;
    customer bigint;
    had bigint;
begin
    if tg_op = 'DELETE' then
        raise exception 'Rows in refund_requests are never deleted. Add a new row.';
    end if;
    if tg_op = 'UPDATE' then
        if old.state <> 'Waiting' then
            raise exception 'A refund request that was decided is never changed. Add a new row.';
        end if;
        if new.request_id <> old.request_id or new.ticket_id is distinct from old.ticket_id
                or new.amount_cents is distinct from old.amount_cents or new.most_cents <> old.most_cents
                or new.why <> old.why or new.asked_by is distinct from old.asked_by or new.asked_at <> old.asked_at
                or new.within_limit <> old.within_limit then
            raise exception 'What a refund request asks for is never changed. Add a new row.';
        end if;
    end if;
    if new.ticket_id is not null and not exists (
            select 1 from tickets t where t.id = new.ticket_id and t.request_id = new.request_id) then
        raise exception 'A refund from a ticket is for that ticket''s own request.';
    end if;
    if new.approved_cents is not null then
        select coalesce(sum(p.amount_cents), 0) into paid from payments p where p.request_id = new.request_id and p.worked;
        select coalesce(sum(r.approved_cents), 0) into others from refund_requests r
        where r.request_id = new.request_id and r.id is distinct from new.id;
        if new.approved_cents + others > paid then
            raise exception 'A refund is never more than what the customer paid.';
        end if;
    end if;
    if new.within_limit then
        select r.customer_id into customer from requests r where r.id = new.request_id;
        -- Two people who approve for the same customer at the same moment go one after the other.
        perform 1 from customers c where c.id = customer for no key update;
        select coalesce(sum(f.approved_cents), 0) into had
        from refund_requests f join requests r on r.id = f.request_id
        where r.customer_id = customer and f.id is distinct from new.id;
        if had + new.approved_cents > 10000 then
            raise exception 'A customer support specialist approves at most $100 for one customer in all. Above that, the customer support manager decides.';
        end if;
    end if;
    return new;
end $$;
