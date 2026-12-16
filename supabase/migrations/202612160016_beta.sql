begin;
create table private.beta_config(singleton boolean primary key default true check(singleton),bonus int not null default 600,prices jsonb not null default '{}',news text default '');
insert into private.beta_config default values;
create table private.coupons(code text primary key,amount int not null,used_by uuid references profiles);
create table private.blocks(uid uuid references profiles,peer uuid references profiles,primary key(uid,peer),check(uid<>peer));
create table private.details(uid uuid primary key references profiles,birth text,channel text,path text);
create table private.featured(uid uuid primary key references profiles,item uuid references collectible_items);
revoke all on private.featured from public,anon,authenticated;
alter table profiles add column blocked_until timestamptz;
create or replace function private.me() returns uuid language sql stable security definer set search_path=public,pg_temp as $$
 select uid from user_sessions s join profiles p on p.id=s.uid
 where s.uid=auth.uid() and s.id=(auth.jwt()->>'sid')::uuid and s.expires>now() and not p.banned and (blocked_until is null or blocked_until<=now()) $$;
create table private.notes(id uuid primary key default gen_random_uuid(),uid uuid references profiles,message uuid references messages,body text,created_at timestamptz default now());
create table private.stories(id uuid primary key default gen_random_uuid(),uid uuid references profiles,body text,path text,mime text,restricted boolean not null,pinned boolean not null default false,created_at timestamptz default now());
create index on private.stories(created_at desc);
create table private.views(story uuid references private.stories on delete cascade,uid uuid references profiles,liked boolean default false,primary key(story,uid));
create table private.offers(id uuid primary key default gen_random_uuid(),sender uuid references profiles,recipient uuid references profiles,give uuid references collectible_items,want uuid references collectible_items,expires timestamptz default now()+interval '1 day');
revoke all on private.beta_config,private.coupons,private.blocks,private.details,private.notes,private.stories,private.views,private.offers from public,anon,authenticated;

create or replace function private.accepts(u uuid,v uuid) returns boolean language sql stable as $$
 select exists(select from profiles where id=v and not banned and (not contacts_only or exists(select from contacts where uid=v and peer=u)))
 and not exists(select from private.blocks where (uid,peer) in ((u,v),(v,u))) $$;
create function private.visible_story(s private.stories,viewer uuid) returns boolean language sql stable security definer set search_path=public,pg_temp as $$
 select s.uid=viewer or (viewer is not null and (s.pinned or s.created_at>now()-interval '24 hours')
 and (not s.restricted or exists(select from contacts where uid=s.uid and peer=viewer))
 and not exists(select from private.blocks where (uid,peer) in ((s.uid,viewer),(viewer,s.uid)))) $$;
create function private.beta_media(f text) returns boolean language sql stable security definer set search_path=public,pg_temp as $$
 select private.me() is not null and (exists(select from private.stories s where s.path=f and private.visible_story(s,private.me()))
 or exists(select from private.details where path=f)) $$;
revoke all on function private.visible_story(private.stories,uuid),private.beta_media(text) from public,anon,authenticated;
grant execute on function private.beta_media(text) to authenticated;
create policy beta_media on storage.objects for select to authenticated using(bucket_id='media' and private.beta_media(name));

create or replace function private.make_wallet() returns trigger language plpgsql set search_path=pg_catalog,public,pg_temp as $$
declare n int:=(select bonus from private.beta_config);
begin
 insert into wallets(uid,balance) values(new.id,n);
 if n>0 then insert into wallet_transactions(uid,delta,reason,operation) values(new.id,n,'welcome',gen_random_uuid());end if;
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
 select title,coalesce((select (prices->>model_key)::int from private.beta_config),price) into label,cost from (values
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

create table private.timers(id uuid primary key default gen_random_uuid(),uid uuid references profiles,chat uuid references chats,body text,run_at timestamptz not null,message uuid references messages);
create index timer_due on private.timers(run_at);
revoke all on private.timers from public,anon,authenticated;
create function private.flush_timers(viewer uuid) returns void language plpgsql set search_path=public,pg_temp as $$
declare job private.timers;
begin
 for job in select * from private.timers where run_at<=now() and private.member(chat,viewer) order by run_at limit 100 for update skip locked loop
  if job.message is not null then
   update messages set body='',deleted=true,pinned=false where id=job.message and sender=job.uid;
  elsif exists(select from profiles where id=job.uid and not frozen and not banned for share) and private.member(job.chat,job.uid) then
   begin
    perform private.chat_action(job.uid,'send',jsonb_build_object('chat',job.chat,'body',job.body,'nonce',job.id));
   exception when raise_exception then null;
   end;
  end if;
  delete from private.timers where id=job.id;
 end loop;
end $$;
revoke all on function private.flush_timers(uuid) from public,anon,authenticated;
create or replace function public.blago(op text,p jsonb default '{}') returns jsonb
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
 if op='badge' then return private.change_badge(u,p);end if;
 if op in('ownerLookup','ownerLog','freeze','unfreeze','grantBlago','grantItem','grantNumber','grantName') then
  return private.owner_action(u,op,p);
 end if;
 if op='dial' and exists(select from profiles where id=(p->>'id')::uuid and frozen) then raise exception 'unavailable';end if;
 if op='people' and p->>'q' like '+888%' then p:=jsonb_set(p,'{q}',to_jsonb(regexp_replace(p->>'q','[ +()-]','','g')));end if;
 if op in ('home','room') then perform private.flush_timers(u);end if;
 result:=private.dispatch(op,p);
 if op='home' then
   result:=result||jsonb_build_object('new_login',(select max(created_at) from user_sessions where uid=u and created_at>(select created_at from user_sessions where id=(auth.jwt()->>'sid')::uuid)));
   result:=jsonb_set(result,'{chats}',private.badge_rows(result->'chats','peer_id'));
   result:=jsonb_set(result,'{calls}',private.badge_rows(result->'calls','calls'));
   owner_flag:=exists(select from private.owner_account where uid=u);
   result:=jsonb_set(result,'{me}',(result->'me')||jsonb_build_object('frozen',locked,'owner',owner_flag,'ownerAssigned',exists(select from private.owner_account)));
   if locked then return jsonb_build_object('me',result->'me','chats',result->'chats');end if;
   if jsonb_typeof(result->'gifts')='array' then
    select jsonb_agg(g||jsonb_build_object('backdrop',i.backdrop,'pattern',i.pattern,'edition',i.edition,'kind',i.kind))
      into pending from jsonb_array_elements(result->'gifts') g join collectible_transfers ct on ct.id=(g->>'transfer')::bigint
      join collectible_items i on i.id=ct.item;
    result:=jsonb_set(result,'{gifts}',pending);
   end if;
 elsif op='room' then
   result:=jsonb_set(result,'{messages}',private.badge_rows(result->'messages','sender'));
 end if;
 return result;
end $$;
revoke all on function blago(text,jsonb) from public,anon;
grant execute on function blago(text,jsonb) to authenticated;

create function public.blago_plus(op text,p jsonb default '{}') returns jsonb language plpgsql security definer set search_path=pg_catalog,public,pg_temp as $$
declare
 u uuid:=private.me(); v uuid; i uuid:=(p->>'id')::uuid; j uuid; k uuid:=(p->>'nonce')::uuid;
 cfg private.beta_config; admin boolean; val text:=trim(p->>'value'); mode_name text:=p->>'mode';
 n int; months int; cost int; f text:=nullif(p->>'path',''); mt text; model_row private.designs;
 deal private.offers; result jsonb; caption text:=left(trim(p->>'body'),4096);
begin
 if u is null then raise exception 'session';end if;
 if not exists(select from profiles where id=u and not frozen and not banned for share) then raise exception 'frozen';end if;
 if not private.allow('plus/'||u::text,180) then raise exception 'rate';end if;
 select * into cfg from private.beta_config;
 admin:=exists(select from private.owner_account where uid=u);
 if op='admin' and not admin then raise exception 'denied';end if;
 if op='prices' then return cfg.prices;
 elsif op='news' then return jsonb_build_object('body',cfg.news);
 elsif op in ('schedule','expire') then
 n:=(p->>'minutes')::int;
 if n is null or n not between 1 and 43200 then raise exception 'amount';end if;
 if op='schedule' then
 if not private.member(i,u) or coalesce(caption,'')='' or exists(select from chats where id=i and kind='channel' and creator<>u) then raise exception 'denied';end if;
 insert into private.timers(id,uid,chat,body,run_at) values(k,u,i,caption,now()+make_interval(mins=>n));
 else
 insert into private.timers(id,uid,chat,message,run_at) select k,u,chat,i,now()+make_interval(mins=>n) from messages where id=i and sender=u and not deleted;
 if not found then raise exception 'denied';end if;
 end if;
 elsif op='queue' then return jsonb_build_object('rows',(select jsonb_agg(jsonb_build_object('id',id,'body',body,'date',run_at)) from private.timers where uid=u and chat=i));
 elsif op='untimer' then delete from private.timers where id=i and uid=u;
 elsif op='settings' then return jsonb_build_object('rows',(select jsonb_agg(jsonb_build_object('id',peer,'username',username)) from private.blocks join profiles on peer=id where uid=u));
 elsif op='feature' then
 if i is null then delete from private.featured where uid=u;
 elsif exists(select from collectible_owners ow join gifts g on ow.item=g.item where ow.uid=u and ow.item=i and displayed) then
 insert into private.featured values(u,i) on conflict(uid) do update set item=excluded.item;
 else raise exception 'denied';end if;
 elsif op='info' then
 return coalesce((select jsonb_build_object('since',pr.created_at::date,'birth',birth,'channel',channel,'path',path,
 'star',(select jsonb_build_object('art',ci.art,'title',ci.title,'backdrop',ci.backdrop,'pattern',ci.pattern,'edition',ci.edition,'kind',ci.kind)
 from private.featured ft join collectible_owners ow using(item,uid) join collectible_items ci on ci.id=ft.item where ft.uid=i and ow.displayed),
 'xp',(select count(*) from messages where sender=i and not deleted)+10*(select count(*) from collectible_owners where uid=i))
 from profiles pr left join private.details d on d.uid=pr.id where pr.id=i and not pr.banned),'{}');
 elsif op='saved' then
 return jsonb_build_object('rows',(select jsonb_agg(t) from (select s.id,coalesce(s.body,m.body,'Сообщение удалено') body,a.path,a.mime,a.filename
 from private.notes s left join messages m on m.id=s.message and not m.deleted and private.member(m.chat,u)
 left join attachments a on a.message=m.id where s.uid=u order by s.created_at desc limit 200)t));
 elsif op='feed' then
 return jsonb_build_object('rows',(select jsonb_agg(t) from (select s.id,pr.username,s.created_at,s.uid=u mine,s.pinned,s.created_at<=now()-interval '24 hours' archived,s.body,s.path,s.mime,
 (select count(*) from private.views where story=s.id) views,(select count(*) from private.views where story=s.id and liked) likes
 from private.stories s join profiles pr on pr.id=s.uid where not pr.banned and private.visible_story(s,u) order by s.created_at desc limit 60)t));
 elsif op='offers' then
 return jsonb_build_object('rows',(select jsonb_agg(jsonb_build_object('id',o.id,'incoming',o.recipient=u,'username',pr.username,
 'a',a.title||' #'||a.edition,'b',b.title||' #'||b.edition))
 from private.offers o join profiles pr on pr.id=o.sender join collectible_items a on a.id=o.give join collectible_items b on b.id=o.want
 where u in (o.sender,o.recipient) and o.expires>now()),
 'mine',(select jsonb_agg(jsonb_build_object('item',ow.item,'title',ci.title,'edition',ci.edition)) from collectible_owners ow join collectible_items ci on ci.id=ow.item
 where ow.uid=u and ci.tradable and ci.kind='gift' and not ci.exclusive and not exists(select from marketplace_listings l where l.item=ow.item and l.status='active')),
 'top',(select jsonb_agg(t) from (select username,count(*) n from collectible_owners ow join profiles pr on pr.id=ow.uid join gifts g on g.item=ow.item where displayed and visible and not banned group by username order by n desc limit 10)t));
 elsif op='stats' and admin then
 return jsonb_build_object('users',(select count(*) from profiles),'messages',(select count(*) from messages),'bonus',cfg.bonus,
 'rows',(select jsonb_agg(t) from (select username,reason from reports r join profiles pr on pr.id=r.target order by r.created_at desc limit 30)t));
 elsif op='block' then insert into private.blocks values(u,i) on conflict do nothing;
 elsif op='unblock' then delete from private.blocks where uid=u and peer=i;
 elsif op='profile' then
 if f is not null and coalesce(private.filetype(f,u),'') not like 'audio/%' then raise exception 'file';end if;
 insert into private.details values(u,left(p->>'birth',30),left(p->>'channel',60),f)
 on conflict(uid) do update set birth=excluded.birth,channel=excluded.channel,path=excluded.path;
 elsif op='save' then
 if i is not null and not exists(select from messages where id=i and not deleted and private.member(chat,u)) then raise exception 'denied';end if;
 if i is null and coalesce(caption,'')='' then raise exception 'empty';end if;
 insert into private.notes(uid,message,body) values(u,i,caption);
 elsif op='forget' then delete from private.notes where uid=u and id=i;
 elsif op='story' then
 mt:=private.filetype(f,u);
 if (f is not null and coalesce(mt,'') not in ('image/jpeg','image/webp','image/png','video/mp4')) or (f is null and coalesce(caption,'')='') then raise exception 'file';end if;
 insert into private.stories(uid,body,path,mime,restricted) values(u,left(caption,500),f,mt,(p->>'restricted')::boolean);
 elsif op='pinStory' then update private.stories set pinned=not pinned where id=i and uid=u;
 elsif op='removeStory' then delete from private.stories where uid=u and id=i;
 elsif op in ('view','like') then
 if not exists(select from private.stories s where s.id=i and s.uid<>u and private.visible_story(s,u)) then raise exception 'denied';end if;
 insert into private.views values(i,u,op='like') on conflict(story,uid) do update set liked=not private.views.liked where op='like';
 elsif op='redeem' then
 if not private.allow('promo/'||u,8) then raise exception 'rate';end if;
 update private.coupons set used_by=u where code=upper(trim(p->>'code')) and used_by is null returning amount into n;
 if not found then raise exception 'unavailable';end if;
 perform private.issue(u,n,gen_random_uuid());return jsonb_build_object('note','+'||n||' Blago');
 elsif op='offer' then
 j:=(p->>'give')::uuid;
 select uid into v from collectible_owners where item=i;
 if v=u or not private.accepts(u,v) or not exists(select from collectible_owners where item=j and uid=u)
 or (select count(*) from collectible_items where id in (i,j) and kind='gift' and tradable and not exclusive)<>2 then raise exception 'denied';end if;
 insert into private.offers(sender,recipient,give,want) values(u,v,j,i);
 elsif op='cancel' then delete from private.offers where id=i and u in (sender,recipient);
 elsif op='accept' then
 select * into deal from private.offers where id=i and recipient=u and expires>now() for update;
 if not found then raise exception 'stale';end if;
 v:=deal.sender;
 if not private.accepts(u,v) or not exists(select from profiles where id=v and not frozen and not banned for share) then raise exception 'denied';end if;
 perform item from collectible_owners where item in (deal.give,deal.want) order by item for update;
 if (select count(*) from collectible_owners ow join collectible_items ci on ci.id=ow.item
 where (ow.item,ow.uid) in ((deal.give,v),(deal.want,u)) and ci.tradable and not ci.exclusive and ci.kind='gift')<>2
 or exists(select from marketplace_listings where item in (deal.give,deal.want) and status='active') then raise exception 'stale';end if;
 update collectible_owners set uid=case when uid=u then v else u end,displayed=false where item in (deal.give,deal.want);
 insert into collectible_transfers(item,previous,recipient) values(deal.give,v,u),(deal.want,u,v);
 delete from private.offers where give in (deal.give,deal.want) or want in (deal.give,deal.want);
 elsif op in ('subscribe','upgrade','admin') then
 insert into private.requests values(u,k,op,p) on conflict do nothing;
 if not found then
 if not exists(select from private.requests r where r.uid=u and r.key=k and r.data=p and r.op=$1) then raise exception 'nonce';end if;
 return '{}';end if;
 if op='admin' then
 if not admin then raise exception 'denied';end if;
 n:=nullif(p->>'amount','')::int;
 if mode_name='Объявление' then update private.beta_config set news=left(val,500);
 elsif n is null or n not between 0 and 1000000 then raise exception 'amount';
 elsif mode_name='Бан' and n between 0 and 8760 then
 update profiles set blocked_until=now()+make_interval(hours=>n) where username=lower(ltrim(val,'@')) and id<>u;
 if not found then raise exception 'denied';end if;
 elsif mode_name='Бонус' then update private.beta_config set bonus=n;
 elsif mode_name='Цена' and n>0 and val ~ '^Regular(Heart|Bear|Box|Rose|Cake|Flowers|Rocket|Cup|Ring|Gem|Bottle)$' then update private.beta_config set prices=prices||jsonb_build_object(val,n);
 elsif mode_name='Создать код' and n>0 and length(val) between 4 and 80 then insert into private.coupons(code,amount) values(upper(val),n);
 elsif mode_name='Premium' and n between 1 and 12 then months:=n;
 else raise exception 'amount';end if;
 if months is null then return '{}';end if;
 elsif op='subscribe' then
 months:=(p->>'months')::int;
 cost:=case months when 1 then 500 when 3 then 1200 when 6 then 2000 when 12 then 3500 end;
 if cost is null then raise exception 'amount';end if;
 else cost:=50;end if;
 if months is not null then
 select id into v from profiles where username=lower(ltrim(coalesce(val,p->>'user'),'@')) and not banned;
 if v is null or (v<>u and not admin and not private.accepts(u,v)) then raise exception 'unavailable';end if;
 end if;
 if cost is not null then
 update wallets set balance=balance-cost where uid=u and balance>=cost;
 if not found then raise exception 'balance';end if;
 insert into wallet_transactions(uid,delta,reason,operation,peer) values(u,-cost,op,k,v);
 end if;
 if months is not null then
 insert into premium_subscriptions values(v,now()+make_interval(months=>months))
 on conflict(uid) do update set expires=greatest(now(),premium_subscriptions.expires)+make_interval(months=>months);
 else
 perform item from collectible_owners where uid=u and item=i for update;
 if not found then raise exception 'denied';end if;
 select * into strict model_row from private.designs order by random() limit 1;
 update collectible_items set art=model_row.model,title=model_row.collection||' · '||model_row.title,description='Коллекционный подарок',rarity=model_row.rarity,
 backdrop=(array['Black','Onyx_Black','Midnight_Blue','Dark_Lilac','Gunmetal','Emerald','Sapphire','Burgundy','Cyberpunk','Pure_Gold'])[1+floor(random()*10)::int],
 pattern=(array['Crown','Diamond','Planet','Star','Sparks','Heart'])[1+floor(random()*6)::int],tradable=true
 where id=i and kind='gift' and not tradable and art like 'Regular%';
 if not found then raise exception 'stale';end if;
 return jsonb_build_object('note',model_row.title||' · '||model_row.rarity);
 end if;
 else raise exception 'denied';end if;
 return '{}';
end $$;
revoke all on function public.blago_plus(text,jsonb) from public,anon;
grant execute on function public.blago_plus(text,jsonb) to authenticated;
notify pgrst,'reload schema';
commit;
