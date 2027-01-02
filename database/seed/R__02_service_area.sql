-- The zip codes we serve: central Pennsylvania, by the first three numbers of the zip code.
-- Flyway runs this file again whenever it changes, so it can be repeated safely.

insert into service_area (zip_code)
select prefix || lpad(n::text, 2, '0')
from unnest(array['168', '170', '171', '172', '173', '174', '175', '176']) as prefix
cross join generate_series(0, 99) as n
on conflict (zip_code) do nothing;
