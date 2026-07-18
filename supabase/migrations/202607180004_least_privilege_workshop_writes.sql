begin;

drop trigger if exists enforce_workshop_status on public.workshops;
drop function if exists public.enforce_workshop_status_change();

revoke insert, update on public.workshops from authenticated;
grant update(name, description, phone, address, location, timezone, base_diagnostic_fee)
  on public.workshops to authenticated;

drop policy if exists workshop_member_insert on public.workshops;

commit;

