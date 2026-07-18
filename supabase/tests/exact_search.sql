begin;

insert into public.workshops(id, name, address, location, status)
values (
  '10000000-0000-0000-0000-000000000001',
  'Exact Match Test Workshop',
  'Cairo',
  extensions.st_setsrid(extensions.st_makepoint(31.2357, 30.0444), 4326)::extensions.geography,
  'approved'
);

insert into public.workshop_specializations(workshop_id, specialization_id, status)
select '10000000-0000-0000-0000-000000000001', id, 'verified'
from public.specializations where code = 'manual-transmission';

do $$
declare manual_id uuid; engine_id uuid;
begin
  select id into manual_id from public.specializations where code = 'manual-transmission';
  select id into engine_id from public.specializations where code = 'engine-overhaul';

  assert (select count(*) = 1 from public.search_workshops(30.0444, 31.2357, 1000, array[manual_id], 20, 0)
    where id = '10000000-0000-0000-0000-000000000001'), 'exact specialty should match';
  assert (select count(*) = 0 from public.search_workshops(30.0444, 31.2357, 1000, array[engine_id], 20, 0)
    where id = '10000000-0000-0000-0000-000000000001'), 'different specialty must not match';
  assert (select count(*) = 0 from public.search_workshops(30.0444, 31.2357, 1000, array[manual_id, engine_id], 20, 0)
    where id = '10000000-0000-0000-0000-000000000001'), 'all selected specialties must be present';
end
$$;

rollback;

