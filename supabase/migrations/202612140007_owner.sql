-- Owner assignment is a one-time operator action in SQL Editor. No public claim endpoint.
alter table public.profiles add column frozen boolean not null default false;
create table private.owner_account(
 singleton boolean primary key default true check(singleton),
 uid uuid not null unique references public.profiles, assigned_at timestamptz not null default now());
create table private.owner_log(
 request uuid primary key, actor uuid not null references public.profiles,
 recipient uuid not null references public.profiles, action text not null,
 details jsonb not null, created_at timestamptz not null default clock_timestamp());
create index on private.owner_log(recipient,created_at desc);
create trigger immutable before update or delete on private.owner_log for each row execute function private.immutable();
alter table private.owner_account enable row level security;
alter table private.owner_log enable row level security;
revoke all on private.owner_account,private.owner_log from public,anon,authenticated;

create function private.bind_owner(account uuid) returns void language plpgsql
set search_path=public,pg_temp as $$
begin
 if not exists(select from profiles where id=account and not banned and not frozen) then raise exception 'account';end if;
 insert into private.owner_account(uid) values(account);
end $$;
revoke all on function private.bind_owner(uuid) from public,anon,authenticated,service_role;

create table private.designs(
 model text primary key, collection text not null, title text not null, rarity text not null);
insert into private.designs values
 ('EmeraldPlush','Plush Pepe','Emerald Plush','Legendary'),
 ('Pumpkin','Plush Pepe','Pumpkin','Mythic'),
 ('AquaPlush','Plush Pepe','Aqua Plush','Epic'),
 ('MidasPepe','Plush Pepe','Midas Pepe','Mythic'),
 ('Classic','Durov''s Cap','Classic','Legendary'),
 ('Aurora','Durov''s Cap','Aurora','Epic'),
 ('Neon','Durov''s Cap','Neon','Rare'),
 ('Shadow','Durov''s Cap','Shadow','Legendary'),
 ('AzureGem','Heart Locket','Azure Gem','Legendary'),
 ('999Karat','Precious Peach','999 Karat','Mythic'),
 ('BlueLagoon','Magic Potion','Blue Lagoon','Rare'),
 ('AquaAtoll','Loot Bag','Aqua Atoll','Epic');
revoke all on private.designs from public,anon,authenticated;
alter table collectible_items add column backdrop text not null default 'Onyx_Black',
 add column pattern text not null default 'Star',
 add column edition bigint generated always as identity;
create unique index collectible_number on collectible_items(edition);

-- Move the old dispatcher behind the permission check. Clients cannot call it directly.
alter function public.blago(text,jsonb) set schema private;
alter function private.blago(text,jsonb) rename to dispatch;
revoke all on function private.dispatch(text,jsonb) from public,anon,authenticated,service_role;

create function private.owner_action(actor_id uuid,action_name text,p jsonb) returns jsonb
language plpgsql set search_path=public,pg_temp as $$
declare
 target profiles; design private.designs; item_id uuid; req uuid; old private.owner_log;
 amount bigint; value text; label text; class text; symbol text; info text; grade text;
 bg text:=p->>'backdrop'; mark text:=p->>'pattern'; activity jsonb; result jsonb;
begin
 if not exists(select from private.owner_account where uid=actor_id) then raise exception 'denied';end if;
 if not private.allow('admin/'||actor_id,60) then raise exception 'rate';end if;
 if action_name='ownerLog' then
  select jsonb_agg(x) into activity from (
    select l.action,l.details,l.created_at,pr.username from private.owner_log l join profiles pr on l.recipient=pr.id
    order by l.created_at desc limit 60)x;
  return jsonb_build_object('rows',activity);
 end if;
 select * into target from profiles where username=lower(trim(leading '@' from trim(p->>'user'))) for update;
 if not found or target.banned then raise exception 'unavailable';end if;
 if action_name='ownerLookup' then
  return private.person(target.id)||jsonb_build_object('frozen',target.frozen,'balance',(select balance from wallets where uid=target.id));
 end if;
 if target.id is distinct from (p->>'recipient')::uuid then raise exception 'stale';end if;
 req:=(p->>'nonce')::uuid;
 if req is null then raise exception 'nonce';end if;
 select * into old from private.owner_log where request=req;
 if found then
  if old.recipient<>target.id or old.actor<>actor_id or old.action<>action_name or old.details->'input'<>p then raise exception 'nonce';end if;
  return old.details-'input';
 end if;
 if action_name in ('freeze','unfreeze') then
  if actor_id=target.id then raise exception 'self';end if;
  if target.frozen=(action_name='freeze') then raise exception 'stale'; end if;
  update profiles set frozen=(action_name='freeze') where id=target.id;
  if action_name='freeze' then
   -- End pending calls, remove sale offers and expire typing indicators immediately.
   update marketplace_listings set status='cancelled' where seller=target.id and status='active';
   update calls set state='ended',ended_at=now() where target.id in(caller,callee) and state<>'ended';
   update chat_members set typed=null where uid=target.id and typed is not null;
  end if;
  label:=case when action_name='freeze' then 'Заморозка' else 'Разморозка' end;
 elsif action_name='grantBlago' then
  if coalesce(p->>'amount','') !~ '^[1-9][0-9]{0,9}$' then raise exception 'amount';end if;
  amount:=(p->>'amount')::bigint;
  if amount>1000000000 then raise exception 'amount';end if;
  perform private.issue(target.id,amount,req);
  if not exists(select from wallet_transactions where uid=target.id and operation=req and reason='issue' and delta=amount) then raise exception 'nonce';end if;
  label:=amount||' Blago';
 elsif action_name in ('grantItem','grantName','grantNumber') then
  if bg is null or bg not in ('Black','Onyx_Black','Midnight_Blue','Dark_Lilac','Gunmetal','Emerald','Sapphire','Burgundy','Cyberpunk','Pure_Gold')
    or mark is null or mark not in ('Crown','Diamond','Planet','Star','Sparks','Heart','Cap','All-Seeing_Eye') then raise exception 'design';end if;
  if action_name='grantItem' then
   select * into design from private.designs where model=p->>'model';
   if not found then raise exception 'design';end if;
   class:='gift'; label:=design.collection; symbol:=design.model; grade:=design.rarity; info:=design.title;
  else
   value:=lower(trim(p->>'value'));
   if action_name='grantName' then
    value:=regexp_replace(value,'^@','');
    if value is null or value !~ '^[a-z][a-z0-9_]{1,3}$' then raise exception 'identifier';end if;
    class:='username';symbol:='@'||value;info:='Коллекционное имя';
   else
    value:=regexp_replace(regexp_replace(value,'[ ()-]','','g'),'^\+','');
    if value is null or value !~ '^888[0-9]{0,12}$' then raise exception 'identifier';end if;
    class:='number';symbol:='+'||value;info:='Коллекционный номер Blagogram';
   end if;
   label:=value; grade:='Legendary';
  end if;
  begin
   item_id:=private.mint(actor_id,class,label,info,symbol,grade);
  exception when unique_violation then raise exception 'taken';end;
  update collectible_items set backdrop=bg,pattern=mark where id=item_id;
  update collectible_owners set uid=target.id where item=item_id;
  if target.id<>actor_id then
   with moved as (
    insert into collectible_transfers(item,previous,recipient) values(item_id,actor_id,target.id) returning id
   ) insert into gift_transfers(transfer) select id from moved;
  end if;
  if class<>'gift' then label:=symbol;end if;
 else raise exception 'denied';end if;
 result:=jsonb_build_object('label',label,'item',item_id,'request',req);
 insert into private.owner_log(request,actor,recipient,action,details)
 values(req,actor_id,target.id,action_name,result||jsonb_build_object('input',p));
 insert into notifications(uid,kind,ref) values(target.id,case when item_id is not null then 'gift' else action_name end,item_id);
 return result;
end $$;
revoke all on function private.owner_action(uuid,text,jsonb) from public,anon,authenticated,service_role;

create function public.blago(op text,p jsonb default '{}') returns jsonb
language plpgsql security definer set search_path=public,pg_temp as $$
declare u uuid:=private.me(); locked boolean; owner_flag boolean; result jsonb; pending jsonb;
begin
 if u is null then raise exception 'session';end if;
 -- A freeze and a concurrent user command must serialize on the same row.
 select frozen into locked from profiles where id=u and not banned for share;
 if not found then raise exception 'session';end if;
 if locked and op not in ('home','room') then
   if op='revoke' and (p->>'id')::uuid=(auth.jwt()->>'sid')::uuid then
    delete from user_sessions where uid=u and id=(auth.jwt()->>'sid')::uuid;return '{}';
   end if;
   raise exception 'frozen';
 end if;
 if op in('ownerLookup','ownerLog','freeze','unfreeze','grantBlago','grantItem','grantNumber','grantName') then
  return private.owner_action(u,op,p);
 end if;
 if op='dial' and exists(select from profiles where id=(p->>'id')::uuid and frozen) then raise exception 'unavailable';end if;
 if op='people' and p->>'q' like '+888%' then p:=jsonb_set(p,'{q}',to_jsonb(regexp_replace(p->>'q','[ +()-]','','g')));end if;
 result:=private.dispatch(op,p);
 if op='home' then
   owner_flag:=exists(select from private.owner_account where uid=u);
   result:=jsonb_set(result,'{me}',(result->'me')||jsonb_build_object('frozen',locked,'owner',owner_flag,'ownerAssigned',exists(select from private.owner_account)));
   if locked then return jsonb_build_object('me',result->'me','chats',result->'chats');end if;
   if jsonb_typeof(result->'gifts')='array' then
    select jsonb_agg(g||jsonb_build_object('backdrop',i.backdrop,'pattern',i.pattern,'edition',i.edition,'kind',i.kind))
      into pending from jsonb_array_elements(result->'gifts') g join collectible_transfers ct on ct.id=(g->>'transfer')::bigint
      join collectible_items i on i.id=ct.item;
    result:=jsonb_set(result,'{gifts}',pending);
   end if;
 end if;
 return result;
end $$;
revoke all on function blago(text,jsonb) from public,anon;
grant execute on function blago(text,jsonb) to authenticated;

create or replace function public.upload_permit() returns uuid language plpgsql security definer set search_path=public,pg_temp as $$
declare u uuid:=private.me();
begin
 if u is null or not private.allow('upload/'||u::text,10) then raise exception 'denied';end if;
 perform 1 from profiles where id=u and not frozen and not banned for share;
 if not found then raise exception 'frozen';end if;
 return u;
end $$;

-- Authentication and token refresh remain available to readers. Account mutations do not.
create function private.check_recovery() returns trigger language plpgsql security definer set search_path=public,pg_temp as $$
begin
 perform 1 from profiles where id=old.uid and not frozen and not banned for share;
 if not found then raise exception 'frozen';end if;
 return new;
end $$;
create trigger check_recovery before update on private.credentials for each row execute function private.check_recovery();
