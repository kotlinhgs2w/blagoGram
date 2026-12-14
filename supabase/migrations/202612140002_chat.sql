create table chats(id uuid primary key default gen_random_uuid(),kind text not null check(kind in('dm','group','channel')),
 creator uuid not null references profiles,title text not null check(length(title) between 1 and 80),pair text unique,
 updated timestamptz not null default now());
create table chat_members(chat uuid references chats,uid uuid references profiles,role text not null default 'member' check(role in('owner','member')),
 pinned boolean default false,archived boolean default false,typed timestamptz,seen timestamptz,delivered timestamptz,primary key(chat,uid));
create index on chat_members(uid,chat);
create table channels(id uuid primary key references chats);
create table channel_members(chat uuid references channels,uid uuid references profiles,primary key(chat,uid),foreign key(chat,uid) references chat_members);
create table messages(id uuid primary key default gen_random_uuid(),chat uuid not null references chats, sender uuid not null references profiles,
 nonce uuid not null,body text not null check(length(body)<=4096),reply uuid references messages,forwarded boolean default false,
 pinned boolean default false, edited boolean default false,deleted boolean default false,created_at timestamptz not null default clock_timestamp(),unique(sender,nonce));
create index on messages(chat,created_at desc);
create table message_reactions(message uuid references messages,uid uuid references profiles,emoji text not null check(emoji in('❤️','👍','🔥','👏','😂')),primary key(message,uid));
create table attachments(message uuid primary key references messages,path text not null unique,mime text not null,filename text not null);
create table notifications(id uuid primary key default gen_random_uuid(),uid uuid not null references profiles,kind text not null,ref uuid,created_at timestamptz default now());
create index on notifications(uid,created_at desc);
create table calls(id uuid primary key default gen_random_uuid(),caller uuid not null references profiles,callee uuid not null references profiles,
 video boolean not null,state text not null default 'ringing' check(state in('ringing','active','ended')),
 created_at timestamptz default now(),ended_at timestamptz,check(caller<>callee));
create index on calls(caller,created_at desc);
create index on calls(callee,created_at desc);
create table call_signals(id bigint generated always as identity primary key,call_id uuid not null references calls,sender uuid not null references profiles,payload jsonb not null);
create index on call_signals(call_id,id);
do $$ declare t text; begin
 foreach t in array array['chats','chat_members','channels','channel_members','messages','message_reactions','attachments','notifications','calls','call_signals'] loop
 execute format('alter table %I enable row level security',t);
 execute format('revoke all on %I from public,anon,authenticated',t);
 end loop;
 if exists(select from pg_publication where pubname='supabase_realtime') then
 alter publication supabase_realtime add table notifications;
 end if;
end $$;
grant select on notifications to authenticated;
create policy inbox on notifications for select to authenticated using(uid=(select private.me()));
create function private.member(c uuid,u uuid) returns boolean language sql stable security definer set search_path=public,pg_temp as $$
 select exists(select from chat_members where chat=c and uid=u) $$;
create function private.accepts(u uuid,v uuid) returns boolean language sql stable as $$
 select exists(select from profiles where id=v and not banned and (not contacts_only or exists(select from contacts where uid=v and peer=u))) $$;
insert into storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
values('media','media',false,15728640,array['image/jpeg','image/png','image/webp','audio/mp4','audio/mpeg','audio/ogg','video/mp4','application/pdf','text/plain']);
create function private.file_read(obj text) returns boolean language sql stable security definer set search_path=public,pg_temp as $$
 select private.me() is not null and (split_part(obj,'/',1)=private.me()::text
 or exists(select from profiles where avatar=obj)
 or exists(select from attachments a join messages m on m.id=a.message where a.path=$1 and not m.deleted and private.member(m.chat,private.me()))) $$;
create policy media_read on storage.objects for select to authenticated using(bucket_id='media' and private.file_read(name));
create policy media_write on storage.objects for insert to authenticated with check(bucket_id='media' and split_part(name,'/',1)=private.me()::text and name ~ '^[0-9a-f-]{36}/[0-9a-f-]{36}$');
create function private.filetype(path text,u uuid) returns text language sql stable security definer set search_path=public,pg_temp as $$
 select metadata->>'mimetype' from storage.objects where bucket_id='media' and name=path and split_part(path,'/',1)=u::text and (metadata->>'size')::bigint between 1 and 15728640 $$;

create function private.chat_action(u uuid,op text,p jsonb) returns jsonb language plpgsql as $$
declare c uuid:=(p->>'chat')::uuid; t uuid:=(p->>'id')::uuid; v uuid; m messages; k text; pair_key text; mid uuid;
 f text:=p->>'path'; mime text; txt text:=coalesce(trim(p->>'body'),''); msg uuid; usr text;
begin
 if op in ('dm','group','channel') then
  if op='dm' then
   select id into v from profiles where username=lower(trim(p->>'user'));
   if v=u or not private.accepts(u,v) then raise exception 'unavailable'; end if;
   pair_key:=least(u,v)::text||':'||greatest(u,v)::text;
  end if;
  insert into chats(kind,title,creator,pair) values(op,case when op='dm' then 'dm' else trim(p->>'title') end,u,pair_key)
   on conflict(pair) do update set pair=excluded.pair returning id into c;
  insert into chat_members(chat,uid,role) values(c,u,case when op='dm' then 'member' else 'owner' end) on conflict do nothing;
  if op='channel' then insert into channels values(c); end if;
  foreach usr in array string_to_array(case when op='dm' then p->>'user' else coalesce(p->>'members','') end,',') loop
   select id into v from profiles where username=lower(trim(usr));
   if not private.accepts(u,v) then raise exception 'unavailable'; end if;
   insert into chat_members(chat,uid) values(c,v) on conflict do nothing;
  end loop;
  if op='channel' then insert into channel_members select chat,uid from chat_members where chat=c; end if;
  return jsonb_build_object('id',c);
 end if;
 if not private.member(c,u) then raise exception 'denied'; end if;
 select kind into k from chats where id=c;
 if op='invite' and k<>'dm' and exists(select from chats where id=c and creator=u) then
  select id into v from profiles where username=lower(trim(p->>'user'));
  if not private.accepts(u,v) then raise exception 'unavailable'; end if;
  insert into chat_members(chat,uid) values(c,v) on conflict do nothing;
  if k='channel' then insert into channel_members values(c,v) on conflict do nothing; end if;
 elsif op='archive' then update chat_members set archived=not archived where chat=c and uid=u;
 elsif op='pinChat' then update chat_members set pinned=not pinned where chat=c and uid=u;
 elsif op='typing' then update chat_members set typed=now() where chat=c and uid=u;
 elsif op='react' then
  if not exists(select from messages where id=t and chat=c and not deleted) then raise exception 'denied'; end if;
  delete from message_reactions where message=t and uid=u and emoji=p->>'emoji';
  if not found then insert into message_reactions values(t,u,p->>'emoji') on conflict(message,uid) do update set emoji=excluded.emoji; end if;
 else
  if k='channel' and not exists(select from chats where id=c and creator=u) then raise exception 'denied'; end if;
  if op='send' then
   if k='dm' and exists(select from chat_members where chat=c and uid<>u and not private.accepts(u,uid)) then raise exception 'denied'; end if;
   if p ? 'forward' then
    select body into txt from messages where id=(p->>'forward')::uuid and private.member(chat,u) and not deleted;
   end if;
   if f is not null then
    mime:=private.filetype(f,u);
    if mime is null then raise exception 'file'; end if;
   elsif coalesce(txt,'')='' then raise exception 'empty'; end if;
   msg:=(p->>'reply')::uuid;
   if msg is not null and not exists(select from messages where id=msg and chat=c and not deleted) then raise exception 'reply'; end if;
   insert into messages(chat,sender,nonce,body,reply,forwarded) values(c,u,(p->>'nonce')::uuid,txt,msg,p ? 'forward')
    on conflict(sender,nonce) do nothing returning id into mid;
   if mid is not null then
    if f is not null then insert into attachments values(mid,f,mime,left(p->>'file',120)); end if;
    update chats set updated=clock_timestamp() where id=c;
    update chat_members set typed=null where chat=c and uid=u;
    insert into notifications(uid,kind,ref) select uid,'message',c from chat_members where chat=c and uid<>u;
   end if;
  else
   select * into m from messages where id=t and chat=c and not deleted for update;
   if not found or (m.sender<>u and not exists(select from chats where id=c and creator=u and kind<>'dm' and op in('pin','delete'))) then raise exception 'denied'; end if;
   if op='delete' then update messages set body='',deleted=true,pinned=false where id=t;
   elsif op='edit' and txt<>'' then update messages set body=txt,edited=true where id=t;
   elsif op='pin' then update messages set pinned=not pinned where id=t;
   else raise exception 'invalid'; end if;
  end if;
 end if;
 return '{}';
end $$;
