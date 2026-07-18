begin;

create or replace function public.enforce_workshop_status_change()
returns trigger language plpgsql set search_path = '' as $$
begin
  if old.status is distinct from new.status and not public.is_admin() then
    raise exception 'workshop_status_requires_admin';
  end if;
  return new;
end;
$$;
create trigger enforce_workshop_status before update on public.workshops
for each row execute function public.enforce_workshop_status_change();

create or replace function public.create_workshop(
  p_name text, p_address text, p_lat double precision, p_lng double precision,
  p_phone text default null, p_description text default '', p_diagnostic_fee numeric default 0
)
returns public.workshops language plpgsql security definer set search_path = '' as $$
declare result public.workshops;
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  insert into public.workshops(name, address, location, phone, description, base_diagnostic_fee)
  values(trim(p_name), trim(p_address),
    extensions.st_setsrid(extensions.st_makepoint(p_lng, p_lat), 4326)::extensions.geography,
    nullif(trim(p_phone), ''), trim(p_description), p_diagnostic_fee)
  returning * into result;
  insert into public.workshop_members(workshop_id, user_id, role) values(result.id, auth.uid(), 'owner');
  return result;
end;
$$;

create or replace function public.submit_workshop(p_workshop_id uuid)
returns public.workshops language plpgsql security definer set search_path = '' as $$
declare result public.workshops;
begin
  update public.workshops w set status = 'pending', submitted_at = now(), rejection_reason = null
  where w.id = p_workshop_id and public.is_workshop_member(w.id)
    and w.status in ('draft', 'rejected')
    and exists(select 1 from public.workshop_specializations ws where ws.workshop_id = w.id)
    and exists(select 1 from public.availability_rules ar where ar.workshop_id = w.id and ar.active)
  returning * into result;
  if result.id is null then raise exception 'workshop_not_ready'; end if;
  return result;
end;
$$;

create or replace function public.admin_review_workshop(
  p_workshop_id uuid, p_status public.workshop_status, p_reason text default null
)
returns public.workshops language plpgsql security definer set search_path = '' as $$
declare result public.workshops;
begin
  if not public.is_admin() then raise exception 'admin_required'; end if;
  if p_status not in ('approved', 'rejected', 'suspended') then raise exception 'invalid_status'; end if;
  if p_status = 'approved' and not exists (
    select 1 from public.workshop_specializations ws
    where ws.workshop_id = p_workshop_id and ws.status = 'verified'
  ) then raise exception 'verified_specialty_required'; end if;
  update public.workshops set status = p_status, rejection_reason = nullif(trim(p_reason), ''),
    reviewed_at = now(), reviewed_by = auth.uid() where id = p_workshop_id returning * into result;
  if result.id is null then raise exception 'workshop_not_found'; end if;
  insert into public.admin_audit_log(admin_id, action, entity_type, entity_id, details)
  values(auth.uid(), 'workshop_' || p_status::text, 'workshop', p_workshop_id,
    jsonb_build_object('reason', p_reason));
  return result;
end;
$$;

create or replace function public.admin_review_specialization(
  p_workshop_id uuid, p_specialization_id uuid, p_status public.verification_status, p_reason text default null
)
returns public.workshop_specializations language plpgsql security definer set search_path = '' as $$
declare result public.workshop_specializations;
begin
  if not public.is_admin() then raise exception 'admin_required'; end if;
  if p_status not in ('verified', 'rejected') then raise exception 'invalid_status'; end if;
  update public.workshop_specializations set status = p_status, reviewed_by = auth.uid(),
    reviewed_at = now(), rejection_reason = nullif(trim(p_reason), '')
  where workshop_id = p_workshop_id and specialization_id = p_specialization_id returning * into result;
  if result.workshop_id is null then raise exception 'specialization_not_found'; end if;
  insert into public.admin_audit_log(admin_id, action, entity_type, entity_id, details)
  values(auth.uid(), 'specialization_' || p_status::text, 'workshop_specialization', p_workshop_id,
    jsonb_build_object('specialization_id', p_specialization_id, 'reason', p_reason));
  return result;
end;
$$;

create or replace function public.broadcast_appointment_change()
returns trigger language plpgsql security definer set search_path = '' as $$
declare participant uuid;
begin
  perform realtime.broadcast_changes(
    'appointment:' || new.id::text, tg_op, tg_op, tg_table_name, tg_table_schema, new, old
  );
  perform realtime.broadcast_changes(
    'user:' || new.owner_id::text, tg_op, tg_op, tg_table_name, tg_table_schema, new, old
  );
  for participant in select wm.user_id from public.workshop_members wm where wm.workshop_id = new.workshop_id loop
    perform realtime.broadcast_changes(
      'user:' || participant::text, tg_op, tg_op, tg_table_name, tg_table_schema, new, old
    );
  end loop;
  return null;
end;
$$;
create trigger appointments_broadcast after insert or update on public.appointments
for each row execute function public.broadcast_appointment_change();

create policy realtime_participant_read on realtime.messages for select to authenticated
using (
  realtime.topic() = 'user:' || auth.uid()::text or
  exists (
    select 1 from public.appointments a
    where realtime.topic() = 'appointment:' || a.id::text
      and (a.owner_id = auth.uid() or public.is_workshop_member(a.workshop_id) or public.is_admin())
  )
);

grant execute on function public.create_workshop(text,text,double precision,double precision,text,text,numeric) to authenticated;
grant execute on function public.submit_workshop(uuid) to authenticated;
grant execute on function public.admin_review_workshop(uuid,public.workshop_status,text) to authenticated;
grant execute on function public.admin_review_specialization(uuid,uuid,public.verification_status,text) to authenticated;

commit;
