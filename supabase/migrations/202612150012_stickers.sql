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

-- Coordinates are fractions of the card. Only the server resolves collectible artwork.
create table if not exists private.card_stickers(
 uid uuid references private.blago_cards(uid) on delete cascade,
 slot smallint check(slot between 1 and 8),
 item uuid not null references public.collectible_owners(item) on delete cascade,
 x integer not null check(x between 0 and 1000),
 y integer not null check(y between 0 and 1000),
 scale integer not null check(scale between 14 and 36),
 angle integer not null check(angle between -45 and 45),
 primary key(uid,slot), unique(uid,item)
);
alter table private.card_stickers enable row level security;
revoke all on private.card_stickers from public,anon,authenticated;

create or replace function private.remove_transferred_sticker() returns trigger
language plpgsql security definer set search_path=pg_catalog,pg_temp as $$
begin
 delete from private.card_stickers where uid=old.uid and item=old.item;
 return new;
end $$;
revoke all on function private.remove_transferred_sticker() from public,anon,authenticated;
drop trigger if exists detach_card_sticker on public.collectible_owners;
create trigger detach_card_sticker after update of uid on public.collectible_owners
 for each row when (old.uid is distinct from new.uid) execute function private.remove_transferred_sticker();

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
 if result is null and target_id<>actor then return '{}'::jsonb;end if;
 return coalesce(result,'{}'::jsonb) || jsonb_build_object('stickers',coalesce((
   select jsonb_agg(jsonb_build_object('art',i.art,'x',s.x,'y',s.y,'scale',s.scale,'angle',s.angle)
     || case when actor=target_id then jsonb_build_object('id',s.item) else '{}'::jsonb end order by s.slot)
   from private.card_stickers s join collectible_owners o on o.item=s.item and o.uid=s.uid
   join collectible_items i on i.id=s.item where s.uid=target_id
 ),'[]'::jsonb));
end $$;
revoke all on function public.blago_card(uuid,text,boolean) from public,anon;
grant execute on function public.blago_card(uuid,text,boolean) to authenticated;

create or replace function public.blago_save_stickers(new_style text, show_card boolean, stickers jsonb)
returns jsonb language plpgsql security definer set search_path=public,pg_temp as $$
declare actor uuid:=private.me(); row_data jsonb; position_no smallint:=0; wanted uuid;
begin
 if actor is null then raise exception 'session'; end if;
 if new_style is null or show_card is null or jsonb_typeof(stickers) is distinct from 'array'
    or jsonb_array_length(stickers)>8 then raise exception 'sticker';end if;
 -- The existing card operation checks the session, freeze state, style and rate limit.
 perform public.blago_card(actor,new_style,show_card);
 delete from private.card_stickers where uid=actor;
 for row_data in select value from jsonb_array_elements(stickers) loop
   wanted:=(row_data->>'id')::uuid;
   perform 1 from collectible_owners o join collectible_items i on i.id=o.item
    where o.item=wanted and o.uid=actor and i.kind='gift' for update of o;
   if not found then raise exception 'sticker';end if;
   position_no:=position_no+1;
   insert into private.card_stickers(uid,slot,item,x,y,scale,angle)
   values(actor,position_no,wanted,(row_data->>'x')::integer,(row_data->>'y')::integer,
      (row_data->>'scale')::integer,(row_data->>'angle')::integer);
 end loop;
 return jsonb_build_object('saved',position_no);
end $$;
revoke all on function public.blago_save_stickers(text,boolean,jsonb) from public,anon;
grant execute on function public.blago_save_stickers(text,boolean,jsonb) to authenticated;
notify pgrst,'reload schema';
