-- Run once in Supabase SQL Editor after owner panel migration 007.
-- A profile card is hidden until the profile owner explicitly publishes it.
create table if not exists private.blago_cards(
 uid uuid primary key references public.profiles(id) on delete cascade,
 serial_no bigint generated always as identity (start with 100001) unique,
 style text not null check (style in ('gold','sky','violet','onyx','gem')),
 published boolean not null default false
);
alter table private.blago_cards enable row level security;
revoke all on private.blago_cards from public,anon,authenticated;

create or replace function public.blago_card(target_id uuid, new_style text default null,
 show_card boolean default null) returns jsonb
language plpgsql security definer set search_path=public,pg_temp as $$
declare actor uuid:=private.me(); locked boolean; result jsonb;
begin
 if actor is null then raise exception 'session'; end if;
 if not private.allow('card/'||actor::text,90) then raise exception 'rate';end if;
 select frozen into locked from profiles where id=actor and not banned for share;
 if not found then raise exception 'session';end if;
 if locked then raise exception 'frozen';end if;
 if new_style is not null or show_card is not null then
  if actor is distinct from target_id or show_card is null or new_style is null then raise exception 'denied';end if;
  insert into private.blago_cards(uid,style,published) values(actor,new_style,show_card)
   on conflict(uid) do update set style=excluded.style,published=excluded.published;
 end if;
 select jsonb_build_object('number',c.serial_no,'style',c.style,'published',c.published,
   'balance',w.balance,'username',pr.username)
 into result from private.blago_cards c join wallets w on w.uid=c.uid join profiles pr on pr.id=c.uid
 where c.uid=target_id and not pr.banned and (actor=c.uid or c.published);
 return coalesce(result,'{}'::jsonb);
end $$;
revoke all on function public.blago_card(uuid,text,boolean) from public,anon;
grant execute on function public.blago_card(uuid,text,boolean) to authenticated;
notify pgrst,'reload schema';
