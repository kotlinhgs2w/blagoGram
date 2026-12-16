-- Only new accounts receive the welcome credit. Existing wallets are untouched.
begin;
create or replace function private.make_wallet() returns trigger language plpgsql
set search_path=pg_catalog,public,pg_temp as $$
begin
 insert into public.wallets(uid,balance) values(new.id,600);
 insert into public.wallet_transactions(uid,delta,reason,operation)
 values(new.id,600,'welcome',gen_random_uuid());
 return new;
end $$;

create or replace function public.blago_regular(model_key text, recipient_id uuid, request_id uuid, quoted_price integer)
returns jsonb language plpgsql security definer set search_path=pg_catalog,public,pg_temp as $$
declare u uuid:=private.me(); cost integer; label text; payload jsonb; gift_id uuid; moved bigint;
begin
 if u is null then raise exception 'session'; end if;
 if not exists(select from public.profiles where id=u and not frozen and not banned for share) then raise exception 'frozen'; end if;
 if request_id is null or recipient_id is null then raise exception 'unavailable'; end if;
 if not private.allow('regular/'||u::text,40) then raise exception 'rate';end if;
 select title,price into label,cost from (values
  ('RegularHeart','Сердце',15),
  ('RegularBear','Мишка',15),
  ('RegularBox','Подарок',25),
  ('RegularRose','Роза',25),
  ('RegularCake','Торт',50),
  ('RegularFlowers','Букет',50),
  ('RegularRocket','Ракета',50),
  ('RegularCup','Кубок',100),
  ('RegularRing','Кольцо',100),
  ('RegularGem','Бриллиант',100),
  ('RegularBottle','Шампанское',50)
 ) as catalog(code,title,price) where code=model_key;
 if not found or cost is distinct from quoted_price then raise exception 'stale'; end if;
 payload:=jsonb_build_object('target',recipient_id,'model',model_key,'price',cost);
 insert into private.requests values(u,request_id,'regular',payload) on conflict do nothing;
 if not found then
  if not exists(select from private.requests where uid=u and key=request_id and op='regular' and data=payload)
    then raise exception 'nonce';end if;
  return '{"ok":true}';
 end if;
 if recipient_id<>u and not private.accepts(u,recipient_id) then raise exception 'unavailable'; end if;
 update public.wallets set balance=balance-cost where uid=u and balance>=cost;
 if not found then raise exception 'balance'; end if;
 insert into public.wallet_transactions(uid,delta,peer,reason,operation)
 values(u,-cost,recipient_id,'regular',request_id);
 gift_id:=private.mint(u,'gift',label,'Обычный подарок',model_key,'Common');
 update public.collectible_items set tradable=false where id=gift_id;
 if recipient_id<>u then
  update public.collectible_owners set uid=recipient_id where item=gift_id;
  insert into public.collectible_transfers(item,previous,recipient) values(gift_id,u,recipient_id) returning id into moved;
  insert into public.gift_transfers(transfer) values(moved);
  insert into public.notifications(uid,kind,ref) values(recipient_id,'gift',gift_id);
 end if;
 return '{"ok":true}';
end $$;
revoke all on function public.blago_regular(text,uuid,uuid,integer) from public,anon,authenticated;
grant execute on function public.blago_regular(text,uuid,uuid,integer) to authenticated;
notify pgrst,'reload schema';
commit;
