create table wallets(uid uuid primary key references profiles,balance bigint not null default 0 check(balance>=0));
create table wallet_transactions(id bigint generated always as identity primary key,uid uuid not null references wallets,
 delta bigint not null check(delta<>0),peer uuid references profiles,reason text not null,operation uuid not null,created_at timestamptz not null default now());
create index on wallet_transactions(uid,id desc);
create table private.requests(uid uuid references profiles,key uuid,op text not null,data jsonb not null,primary key(uid,key));
create table collectible_items(id uuid primary key default gen_random_uuid(),title text not null check(length(title) between 1 and 80),
 description text not null,art text not null,rarity text not null check(rarity in('Common','Uncommon','Rare','Epic','Legendary','Mythic')),
 kind text not null check(kind in('gift','avatar','background','emoji','sticker','username','number','decor','limited','season')),
 creator uuid not null references profiles,tradable boolean default true,exclusive boolean default false,external_ref text unique,created_at timestamptz default now());
create table usernames(handle text primary key check(handle ~ '^([a-z][a-z0-9_]{1,3}|[0-9]{3,15})$'),item uuid unique not null references collectible_items);
create table collectible_owners(item uuid primary key references collectible_items,uid uuid not null references profiles,displayed boolean not null default false);
create index on collectible_owners(uid);
create table collectible_transfers(id bigint generated always as identity primary key,item uuid not null references collectible_items,previous uuid references profiles,
 recipient uuid not null references profiles,price bigint,created_at timestamptz default now());
create index on collectible_transfers(item,id desc);
create table marketplace_listings(id uuid primary key default gen_random_uuid(),item uuid not null references collectible_items,seller uuid not null references profiles,
 price bigint not null check(price between 1 and 1000000000),status text not null default 'active' check(status in('active','sold','cancelled')),created_at timestamptz default now());
create unique index single_listing on marketplace_listings(item) where status='active';
create table marketplace_transactions(listing uuid primary key references marketplace_listings,buyer uuid not null references profiles,
 fee bigint not null check(fee>=0),created_at timestamptz default now());
create table gifts(item uuid primary key references collectible_items);
create table gift_transfers(transfer bigint primary key references collectible_transfers,opened boolean default false);
create table premium_subscriptions(uid uuid primary key references profiles,expires timestamptz not null);
create table user_favorites(uid uuid references profiles,item uuid references collectible_items,primary key(uid,item));
create index on user_favorites(item);
do $$ declare t text; begin
 foreach t in array array['wallets','wallet_transactions','collectible_items','usernames','collectible_owners','collectible_transfers','marketplace_listings','marketplace_transactions','gifts','gift_transfers','premium_subscriptions','user_favorites'] loop
 execute format('alter table %I enable row level security',t);
 execute format('revoke all on %I from public,anon,authenticated',t);
 end loop;
end $$;
create function private.immutable() returns trigger language plpgsql as $$begin raise exception 'immutable';end$$;
create trigger immutable before update or delete on wallet_transactions for each row execute function private.immutable();
create trigger immutable before update or delete on collectible_transfers for each row execute function private.immutable();
create trigger immutable before update or delete on marketplace_transactions for each row execute function private.immutable();
create function private.make_wallet() returns trigger language plpgsql as $$
begin insert into wallets(uid) values(new.id);return new;end $$;
create trigger make_wallet after insert on profiles for each row execute function private.make_wallet();
insert into wallets(uid) select id from profiles;
create function private.premium(u uuid) returns boolean language sql stable as $$
 select exists(select from premium_subscriptions where uid=u and expires>now()) $$;
-- Only database operators can issue units and mint originals.
create function private.issue(u uuid,n bigint,request_id uuid) returns void language plpgsql as $$
begin
 if n is null or n<=0 then raise exception 'amount'; end if;
 insert into private.requests values(u,request_id,'issue',to_jsonb(n)) on conflict do nothing;
 if not found then return;end if;
 update wallets set balance=balance+n where uid=u;
 insert into wallet_transactions(uid,delta,reason,operation) values(u,n,'issue',request_id);
end $$;
create function private.mint(artist uuid,category text,label text,details text,symbol text,grade text,premium boolean default false)
 returns uuid language plpgsql as $$
declare i uuid;
begin
 insert into collectible_items(creator,kind,title,description,art,rarity,exclusive) values(artist,category,label,details,symbol,grade,premium) returning id into i;
 if category in('username','number') then
  if (category='number')<>(label ~ '^[0-9]+$') then raise exception 'identifier'; end if;
  insert into usernames values(lower(label),i);
 elsif category='gift' then insert into gifts values(i); end if;
 insert into collectible_owners(item,uid) values(i,artist);
 insert into collectible_transfers(item,recipient) values(i,artist);
 return i;
end $$;
create function private.trade(u uuid,op text,p jsonb) returns jsonb language plpgsql as $$
#variable_conflict use_column
declare i uuid:=(p->>'item')::uuid; v uuid; owner_id uuid; n bigint:=(p->>'amount')::bigint; fee bigint:=0;
 req uuid:=(p->>'nonce')::uuid; sale marketplace_listings; transfer_id bigint;
begin
 insert into private.requests values(u,req,op,p) on conflict do nothing;
 if not found then
  if not exists(select from private.requests r where r.uid=u and r.key=req and r.data=p and r.op=$2) then raise exception 'nonce'; end if;
  return '{}';
 end if;
 if op='premium' then
  insert into premium_subscriptions values(u,now()+interval '30 days');return '{}';
 elsif op='favorite' then
  delete from user_favorites where uid=u and item=i;
  if not found then insert into user_favorites values(u,i);end if;
  return '{}';
 elsif op='open' then
  update gift_transfers set opened=true where transfer=(p->>'transfer')::bigint and exists(select from collectible_transfers where id=transfer and recipient=u);
  return '{}';
 end if;
 if op in('sendBlago','gift') then
  select id into v from profiles where username=lower(trim(p->>'user'));
  if u=v or not private.accepts(u,v) then raise exception 'unavailable'; end if;
 end if;
 if op<>'sendBlago' then
  select uid into owner_id from collectible_owners where item=i for update;
  if not found or (op<>'buy' and owner_id<>u) then raise exception 'owner'; end if;
  select * into sale from marketplace_listings where item=i and status='active' for update;
  if op='show' then
   perform 1 from profiles where id=u for update;
   if (select count(*) from collectible_owners where uid=u and displayed)>=(case when private.premium(u) then 30 else 6 end)
   and not (select displayed from collectible_owners where item=i) then raise exception 'limit';end if;
   update collectible_owners set displayed=not displayed where item=i; return '{}';
  elsif op='cancel' then
   update marketplace_listings set status='cancelled' where id=sale.id and id=(p->>'listing')::uuid;
   if not found then raise exception 'stale'; end if;return '{}';
  end if;
  if not (select tradable from collectible_items where id=i) then raise exception 'locked';end if;
  if op='buy' then
   if sale.id is null or sale.id is distinct from (p->>'listing')::uuid or sale.seller<>owner_id or owner_id=u then raise exception 'stale';end if;
   n:=sale.price; v:=owner_id; fee:=n*5/100;
  elsif sale.id is not null then raise exception 'listed';
  elsif op='sell' then
   insert into marketplace_listings(item,seller,price) values(i,u,n);return '{}';
  elsif op<>'gift' then raise exception 'operation';end if;
  if (select exclusive from collectible_items where id=i) and not private.premium(case when op='buy' then u else v end) then raise exception 'premium';end if;
 end if;
 if op in('sendBlago','buy') then
  if n is null or n not between 1 and 1000000000 then raise exception 'amount';end if;
  perform 1 from wallets where uid in(u,v) order by uid for update;
  update wallets set balance=balance-n where uid=u and balance>=n;
  if not found then raise exception 'balance';end if;
  update wallets set balance=balance+n-fee where uid=v;
  insert into wallet_transactions(uid,delta,peer,reason,operation) values(u,-n,v,op,req),(v,n-fee,u,op,req);
  if op='buy' then
   update marketplace_listings set status='sold' where id=sale.id;
   insert into marketplace_transactions(listing,buyer,fee) values(sale.id,u,fee);
  end if;
 end if;
 if op in('buy','gift') then
  update collectible_owners set uid=case when op='buy' then u else v end,displayed=false where item=i;
  insert into collectible_transfers(item,previous,recipient,price) values(i,owner_id,case when op='buy' then u else v end,case when op='buy' then n end) returning id into transfer_id;
  if op='gift' then insert into gift_transfers values(transfer_id);end if;
 end if;
 insert into notifications(uid,kind,ref) values(v,op,i);
 return '{}';
end $$;
