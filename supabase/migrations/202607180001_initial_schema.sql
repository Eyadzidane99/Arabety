begin;

create extension if not exists pgcrypto with schema extensions;
create extension if not exists postgis with schema extensions;

create type public.workshop_status as enum ('draft', 'pending', 'approved', 'rejected', 'suspended');
create type public.member_role as enum ('owner', 'manager', 'technician');
create type public.verification_status as enum ('pending', 'verified', 'rejected');
create type public.appointment_status as enum ('confirmed', 'completed', 'cancelled', 'no_show');

create table public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  display_name text not null default '',
  phone text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table public.workshops (
  id uuid primary key default gen_random_uuid(),
  name text not null check (length(trim(name)) between 2 and 120),
  description text not null default '',
  phone text,
  address text not null,
  location extensions.geography(point, 4326) not null,
  timezone text not null default 'Africa/Cairo',
  base_diagnostic_fee numeric(10,2) not null default 0 check (base_diagnostic_fee >= 0),
  status public.workshop_status not null default 'draft',
  rejection_reason text,
  submitted_at timestamptz,
  reviewed_at timestamptz,
  reviewed_by uuid references auth.users(id),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index workshops_location_gist on public.workshops using gist(location);
create index workshops_status_idx on public.workshops(status);

create table public.workshop_members (
  workshop_id uuid not null references public.workshops(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  role public.member_role not null,
  created_at timestamptz not null default now(),
  primary key (workshop_id, user_id)
);
create index workshop_members_user_idx on public.workshop_members(user_id);

create table public.specializations (
  id uuid primary key default gen_random_uuid(),
  category_code text not null,
  category_name text not null,
  code text not null unique,
  name text not null,
  sort_order integer not null default 0,
  active boolean not null default true,
  created_at timestamptz not null default now(),
  unique(category_code, code)
);

create table public.workshop_specializations (
  workshop_id uuid not null references public.workshops(id) on delete cascade,
  specialization_id uuid not null references public.specializations(id),
  status public.verification_status not null default 'pending',
  reviewed_by uuid references auth.users(id),
  reviewed_at timestamptz,
  rejection_reason text,
  created_at timestamptz not null default now(),
  primary key (workshop_id, specialization_id)
);
create index workshop_specializations_search_idx
  on public.workshop_specializations(specialization_id, workshop_id)
  where status = 'verified';

create table public.availability_rules (
  id uuid primary key default gen_random_uuid(),
  workshop_id uuid not null references public.workshops(id) on delete cascade,
  weekday smallint not null check (weekday between 0 and 6),
  start_local time not null,
  end_local time not null,
  slot_minutes integer not null check (slot_minutes between 15 and 480),
  capacity integer not null default 1 check (capacity between 1 and 50),
  active boolean not null default true,
  created_at timestamptz not null default now(),
  check (start_local < end_local),
  unique(workshop_id, weekday, start_local, end_local)
);
create index availability_rules_workshop_idx on public.availability_rules(workshop_id, weekday) where active;

create table public.availability_exceptions (
  id uuid primary key default gen_random_uuid(),
  workshop_id uuid not null references public.workshops(id) on delete cascade,
  local_date date not null,
  is_closed boolean not null default true,
  start_local time,
  end_local time,
  slot_minutes integer check (slot_minutes between 15 and 480),
  capacity integer check (capacity between 1 and 50),
  reason text,
  created_at timestamptz not null default now(),
  check (
    is_closed or
    (start_local is not null and end_local is not null and start_local < end_local and slot_minutes is not null and capacity is not null)
  ),
  unique(workshop_id, local_date)
);

create table public.appointments (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references auth.users(id),
  workshop_id uuid not null references public.workshops(id),
  starts_at timestamptz not null,
  ends_at timestamptz not null,
  status public.appointment_status not null default 'confirmed',
  diagnostic_fee numeric(10,2) not null check (diagnostic_fee >= 0),
  cancellation_reason text,
  cancelled_by uuid references auth.users(id),
  cancelled_at timestamptz,
  completed_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  check (starts_at < ends_at)
);
create index appointments_owner_idx on public.appointments(owner_id, starts_at desc);
create index appointments_workshop_idx on public.appointments(workshop_id, starts_at);
create index appointments_capacity_idx on public.appointments(workshop_id, starts_at, status);

create table public.reviews (
  id uuid primary key default gen_random_uuid(),
  appointment_id uuid not null unique references public.appointments(id),
  workshop_id uuid not null references public.workshops(id),
  author_id uuid not null references auth.users(id),
  rating smallint not null check (rating between 1 and 5),
  body text not null default '' check (length(body) <= 2000),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index reviews_workshop_idx on public.reviews(workshop_id, created_at desc);

create table public.device_tokens (
  token text primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  platform text not null default 'android' check (platform = 'android'),
  updated_at timestamptz not null default now()
);
create index device_tokens_user_idx on public.device_tokens(user_id);

create table public.admin_audit_log (
  id bigint generated always as identity primary key,
  admin_id uuid not null references auth.users(id),
  action text not null,
  entity_type text not null,
  entity_id uuid not null,
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

create or replace function public.is_admin()
returns boolean language sql stable security invoker set search_path = '' as $$
  select coalesce((auth.jwt() -> 'app_metadata' ->> 'is_admin')::boolean, false)
$$;

create or replace function public.is_workshop_member(target_workshop uuid)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.workshop_members wm
    where wm.workshop_id = target_workshop and wm.user_id = auth.uid()
  )
$$;

create or replace function public.touch_updated_at()
returns trigger language plpgsql set search_path = '' as $$
begin new.updated_at = now(); return new; end;
$$;

create trigger profiles_touch before update on public.profiles
for each row execute function public.touch_updated_at();
create trigger workshops_touch before update on public.workshops
for each row execute function public.touch_updated_at();
create trigger appointments_touch before update on public.appointments
for each row execute function public.touch_updated_at();
create trigger reviews_touch before update on public.reviews
for each row execute function public.touch_updated_at();

create or replace function public.handle_new_user()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  insert into public.profiles(id, phone) values (new.id, new.phone)
  on conflict (id) do nothing;
  return new;
end;
$$;
create trigger on_auth_user_created after insert on auth.users
for each row execute function public.handle_new_user();

create or replace function public.search_workshops(
  p_lat double precision,
  p_lng double precision,
  p_radius_m integer default 25000,
  p_specialty_ids uuid[] default '{}'::uuid[],
  p_limit integer default 20,
  p_offset integer default 0
)
returns table(
  id uuid, name text, address text, base_diagnostic_fee numeric,
  latitude double precision, longitude double precision, distance_m double precision,
  average_rating numeric, review_count bigint
)
language sql stable security invoker set search_path = '' as $$
  with origin as (
    select extensions.st_setsrid(extensions.st_makepoint(p_lng, p_lat), 4326)::extensions.geography as point
  )
  select w.id, w.name, w.address, w.base_diagnostic_fee,
    extensions.st_y(w.location::extensions.geometry) as latitude,
    extensions.st_x(w.location::extensions.geometry) as longitude,
    extensions.st_distance(w.location, o.point) as distance_m,
    coalesce(round(avg(r.rating)::numeric, 2), 0) as average_rating,
    count(distinct r.id) as review_count
  from public.workshops w
  cross join origin o
  left join public.reviews r on r.workshop_id = w.id
  where w.status = 'approved'
    and p_radius_m between 100 and 200000
    and extensions.st_dwithin(w.location, o.point, p_radius_m)
    and (
      cardinality(p_specialty_ids) = 0 or
      (select count(distinct ws.specialization_id)
       from public.workshop_specializations ws
       where ws.workshop_id = w.id and ws.status = 'verified'
         and ws.specialization_id = any(p_specialty_ids)) = cardinality(p_specialty_ids)
    )
  group by w.id, o.point
  order by w.location operator(extensions.<->) o.point, w.id
  limit least(greatest(p_limit, 1), 50) offset greatest(p_offset, 0)
$$;

create or replace function public.get_available_slots(
  p_workshop_id uuid,
  p_from_date date,
  p_to_date date
)
returns table(starts_at timestamptz, ends_at timestamptz, available_capacity integer)
language sql stable security invoker set search_path = '' as $$
  with workshop as (
    select timezone from public.workshops where id = p_workshop_id and status = 'approved'
  ), days as (
    select generate_series(p_from_date, least(p_to_date, p_from_date + 31), interval '1 day')::date as day
  ), effective as (
    select d.day, w.timezone,
      coalesce(e.start_local, ar.start_local) as start_local,
      coalesce(e.end_local, ar.end_local) as end_local,
      coalesce(e.slot_minutes, ar.slot_minutes) as slot_minutes,
      coalesce(e.capacity, ar.capacity) as capacity
    from days d cross join workshop w
    left join public.availability_exceptions e
      on e.workshop_id = p_workshop_id and e.local_date = d.day
    left join public.availability_rules ar
      on ar.workshop_id = p_workshop_id and ar.active
      and ar.weekday = extract(dow from d.day)::smallint
      and e.id is null
    where coalesce(e.is_closed, false) = false
      and coalesce(e.start_local, ar.start_local) is not null
  ), slots as (
    select e.capacity, e.slot_minutes,
      (s.local_start at time zone e.timezone) as utc_start
    from effective e
    cross join lateral generate_series(
      e.day + e.start_local,
      e.day + e.end_local - make_interval(mins => e.slot_minutes),
      make_interval(mins => e.slot_minutes)
    ) s(local_start)
  )
  select s.utc_start, s.utc_start + make_interval(mins => s.slot_minutes),
    s.capacity - count(a.id)::integer
  from slots s
  left join public.appointments a on a.workshop_id = p_workshop_id
    and a.starts_at = s.utc_start and a.status in ('confirmed', 'completed')
  where s.utc_start > now()
  group by s.utc_start, s.slot_minutes, s.capacity
  having count(a.id) < s.capacity
  order by s.utc_start
$$;

create or replace function public.book_appointment(p_workshop_id uuid, p_starts_at timestamptz)
returns public.appointments
language plpgsql security definer set search_path = '' as $$
declare selected record; result public.appointments; workshop_timezone text;
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  select w.timezone into workshop_timezone from public.workshops w
  where w.id = p_workshop_id and w.status = 'approved';
  if workshop_timezone is null then raise exception 'workshop_unavailable'; end if;
  perform pg_advisory_xact_lock(hashtextextended(p_workshop_id::text || p_starts_at::text, 0));
  select * into selected from public.get_available_slots(
    p_workshop_id,
    (p_starts_at at time zone workshop_timezone)::date,
    (p_starts_at at time zone workshop_timezone)::date
  ) s where s.starts_at = p_starts_at and s.available_capacity > 0;
  if not found then raise exception 'slot_unavailable'; end if;
  insert into public.appointments(owner_id, workshop_id, starts_at, ends_at, diagnostic_fee)
  select auth.uid(), w.id, selected.starts_at, selected.ends_at, w.base_diagnostic_fee
  from public.workshops w where w.id = p_workshop_id and w.status = 'approved'
  returning * into result;
  if result.id is null then raise exception 'workshop_unavailable'; end if;
  return result;
end;
$$;

create or replace function public.cancel_appointment(p_appointment_id uuid, p_reason text)
returns public.appointments language plpgsql security definer set search_path = '' as $$
declare result public.appointments;
begin
  update public.appointments a set status = 'cancelled', cancellation_reason = nullif(trim(p_reason), ''),
    cancelled_by = auth.uid(), cancelled_at = now()
  where a.id = p_appointment_id and a.status = 'confirmed' and a.starts_at > now()
    and (a.owner_id = auth.uid() or public.is_workshop_member(a.workshop_id) or public.is_admin())
  returning * into result;
  if result.id is null then raise exception 'appointment_not_cancellable'; end if;
  return result;
end;
$$;

create or replace function public.set_appointment_outcome(p_appointment_id uuid, p_outcome public.appointment_status)
returns public.appointments language plpgsql security definer set search_path = '' as $$
declare result public.appointments;
begin
  if p_outcome not in ('completed', 'no_show') then raise exception 'invalid_outcome'; end if;
  update public.appointments a set status = p_outcome,
    completed_at = case when p_outcome = 'completed' then now() else null end
  where a.id = p_appointment_id and a.status = 'confirmed' and a.starts_at <= now()
    and (public.is_workshop_member(a.workshop_id) or public.is_admin())
  returning * into result;
  if result.id is null then raise exception 'appointment_not_updatable'; end if;
  return result;
end;
$$;

create or replace function public.validate_review()
returns trigger language plpgsql security definer set search_path = '' as $$
declare a public.appointments;
begin
  select * into a from public.appointments where id = new.appointment_id;
  if a.status <> 'completed' or a.owner_id <> auth.uid() then raise exception 'review_not_allowed'; end if;
  new.author_id := a.owner_id; new.workshop_id := a.workshop_id;
  return new;
end;
$$;
create trigger validate_review_before_write before insert or update on public.reviews
for each row execute function public.validate_review();

alter table public.profiles enable row level security;
alter table public.workshops enable row level security;
alter table public.workshop_members enable row level security;
alter table public.specializations enable row level security;
alter table public.workshop_specializations enable row level security;
alter table public.availability_rules enable row level security;
alter table public.availability_exceptions enable row level security;
alter table public.appointments enable row level security;
alter table public.reviews enable row level security;
alter table public.device_tokens enable row level security;
alter table public.admin_audit_log enable row level security;

create policy profiles_self_select on public.profiles for select to authenticated using (id = auth.uid() or public.is_admin());
create policy profiles_self_update on public.profiles for update to authenticated using (id = auth.uid()) with check (id = auth.uid());
create policy approved_workshops_public on public.workshops for select to anon, authenticated
  using (status = 'approved' or public.is_workshop_member(id) or public.is_admin());
create policy workshop_member_insert on public.workshops for insert to authenticated with check (status = 'draft');
create policy workshop_member_update on public.workshops for update to authenticated
  using (public.is_workshop_member(id) or public.is_admin())
  with check (public.is_workshop_member(id) or public.is_admin());
create policy memberships_visible on public.workshop_members for select to authenticated
  using (user_id = auth.uid() or public.is_workshop_member(workshop_id) or public.is_admin());
create policy memberships_admin_write on public.workshop_members for all to authenticated using (public.is_admin()) with check (public.is_admin());
create policy specialties_public on public.specializations for select to anon, authenticated using (active or public.is_admin());
create policy workshop_specialties_public on public.workshop_specializations for select to anon, authenticated
  using (status = 'verified' or public.is_workshop_member(workshop_id) or public.is_admin());
create policy workshop_specialties_member_insert on public.workshop_specializations for insert to authenticated
  with check (public.is_workshop_member(workshop_id) and status = 'pending');
create policy workshop_specialties_member_delete on public.workshop_specializations for delete to authenticated
  using (public.is_workshop_member(workshop_id) and status <> 'verified');
create policy availability_public_read on public.availability_rules for select to anon, authenticated using (true);
create policy availability_member_write on public.availability_rules for all to authenticated
  using (public.is_workshop_member(workshop_id) or public.is_admin()) with check (public.is_workshop_member(workshop_id) or public.is_admin());
create policy exceptions_public_read on public.availability_exceptions for select to anon, authenticated using (true);
create policy exceptions_member_write on public.availability_exceptions for all to authenticated
  using (public.is_workshop_member(workshop_id) or public.is_admin()) with check (public.is_workshop_member(workshop_id) or public.is_admin());
create policy appointments_participant_read on public.appointments for select to authenticated
  using (owner_id = auth.uid() or public.is_workshop_member(workshop_id) or public.is_admin());
create policy reviews_public_read on public.reviews for select to anon, authenticated using (true);
create policy reviews_owner_insert on public.reviews for insert to authenticated with check (author_id = auth.uid());
create policy reviews_owner_update on public.reviews for update to authenticated using (author_id = auth.uid()) with check (author_id = auth.uid());
create policy device_tokens_owner_all on public.device_tokens for all to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
create policy audit_admin_read on public.admin_audit_log for select to authenticated using (public.is_admin());

grant usage on schema public to anon, authenticated;
grant select on public.workshops, public.specializations, public.workshop_specializations, public.availability_rules, public.availability_exceptions, public.reviews to anon, authenticated;
grant select, update on public.profiles to authenticated;
grant insert, update on public.workshops to authenticated;
grant select on public.workshop_members, public.appointments, public.admin_audit_log to authenticated;
grant insert, delete on public.workshop_specializations to authenticated;
grant all on public.availability_rules, public.availability_exceptions, public.reviews, public.device_tokens to authenticated;
grant execute on function public.search_workshops(double precision,double precision,integer,uuid[],integer,integer) to anon, authenticated;
grant execute on function public.get_available_slots(uuid,date,date) to anon, authenticated;
grant execute on function public.book_appointment(uuid,timestamptz) to authenticated;
grant execute on function public.cancel_appointment(uuid,text) to authenticated;
grant execute on function public.set_appointment_outcome(uuid,public.appointment_status) to authenticated;

commit;
