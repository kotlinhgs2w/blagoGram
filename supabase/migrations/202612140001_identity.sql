create schema private;
revoke all on schema private from public,anon,authenticated;
create table profiles(
 id uuid primary key default gen_random_uuid(), username text unique not null check(username ~ '^[a-z][a-z0-9_]{4,23}$'),
 name text not null check(length(trim(name)) between 1 and 60), bio text not null default '' check(length(bio)<=300),
 status text not null default '' check(length(status)<=60), avatar text,
 visible boolean not null default true, contacts_only boolean not null default false,
 banned boolean not null default false, accent text default 'iris', created_at timestamptz default now());
create table private.credentials(
 uid uuid primary key references profiles, salt text not null, verifier text not null, recovery text not null);
create table user_sessions(
 id uuid primary key default gen_random_uuid(), uid uuid not null references profiles, digest text unique not null,
 device text not null, push text, expires timestamptz not null default now()+interval '30 days', created_at timestamptz default now());
create index on user_sessions(uid);
create table private.limits(bucket text primary key, n int not null, until_at timestamptz not null);
create function private.allow(k text,maximum int) returns boolean language plpgsql as $$
declare hits int;
begin
 insert into private.limits values(k,1,now()+interval '1 minute')
 on conflict(bucket) do update set n=case when limits.until_at<=now() then 1 else limits.n+1 end,
 until_at=case when limits.until_at<=now() then excluded.until_at else limits.until_at end returning n into hits;
 return hits<=maximum;
end $$;
create function public.identity(p jsonb) returns jsonb language plpgsql security definer set search_path=public,pg_temp as $$
declare op text:=p->>'op'; h text:=p->>'username'; u uuid; s uuid; c private.credentials;
begin
 if op='limit' then
   return to_jsonb(private.allow('ip/'||(p->>'ip'),30) and private.allow('login/'||h,12));
 elsif op='refresh' then
   select uid,id into u,s from user_sessions where digest=p->>'token' and expires>now();
 elsif op='register' then
   insert into profiles(username,name) values(h,trim(p->>'name')) returning id into u;
   insert into private.credentials values(u,p->>'salt',p->>'verifier',p->>'recovery');
 else
   select id into u from profiles where username=h;
   if op='available' then return to_jsonb(u is null); end if;
   select * into c from private.credentials where uid=u for update;
   if op='salt' then return jsonb_build_object('salt',c.salt); end if;
   if op='recover' and c.recovery=p->>'code' then
     update private.credentials set salt=p->>'salt',verifier=p->>'verifier',recovery=p->>'recovery' where uid=u;
     delete from user_sessions where uid=u;
   elsif op is distinct from 'login' or c.verifier is distinct from p->>'verifier' then return '{}'::jsonb;
   end if;
 end if;
 if u is null or (select banned from profiles where id=u) then return '{}'::jsonb; end if;
 if s is null then
   insert into user_sessions(uid,digest,device) values(u,p->>'token',left(p->>'device',50)) returning id into s;
 end if;
 return jsonb_build_object('uid',u,'sid',s);
end $$;
revoke all on function identity(jsonb) from public,anon,authenticated;
grant execute on function identity(jsonb) to service_role;
create function private.me() returns uuid language sql stable security definer set search_path=public,pg_temp as $$
 select uid from user_sessions s join profiles p on p.id=s.uid
 where s.uid=auth.uid() and s.id=(auth.jwt()->>'sid')::uuid and s.expires>now() and not p.banned $$;
create table contacts(uid uuid references profiles, peer uuid references profiles,primary key(uid,peer),check(uid<>peer));
create table reports(id uuid primary key default gen_random_uuid(),uid uuid not null references profiles,target uuid not null references profiles,
 reason text not null check(length(trim(reason)) between 1 and 500),created_at timestamptz default now());
create table moderation_actions(id uuid primary key default gen_random_uuid(),report uuid not null references reports,action text not null check(action in('ban','restore')),created_at timestamptz default now());
create function private.moderate() returns trigger language plpgsql security definer set search_path=public,pg_temp as $$
begin
 update profiles set banned=(new.action='ban') where id=(select target from reports where id=new.report);
 if new.action='ban' then delete from user_sessions where uid=(select target from reports where id=new.report); end if;
 return new;
end $$;
create trigger moderate after insert on moderation_actions for each row execute function private.moderate();
do $$ declare t text; begin
 foreach t in array array['profiles','contacts','user_sessions','reports','moderation_actions'] loop
 execute format('alter table %I enable row level security',t);
 execute format('revoke all on %I from public,anon,authenticated',t);
 end loop;
end $$;
