begin;

do $$
begin
  assert to_regprocedure('public.search_workshops(double precision,double precision,integer,uuid[],integer,integer)') is not null,
    'search_workshops RPC must exist';
  assert to_regprocedure('public.book_appointment(uuid,timestamp with time zone)') is not null,
    'book_appointment RPC must exist';
  assert (select relrowsecurity from pg_class where oid = 'public.appointments'::regclass),
    'appointments must have RLS enabled';
  assert (select relrowsecurity from pg_class where oid = 'public.reviews'::regclass),
    'reviews must have RLS enabled';
  assert (select count(*) >= 9 from public.specializations),
    'specialization seed must be loaded';
end
$$;

rollback;

