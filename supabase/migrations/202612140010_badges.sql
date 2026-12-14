-- Requires owner panel (007). Additive and repeatable on phone installs.
alter table public.profiles
 add column if not exists badge_status text not null default '' check (badge_status in ('','verified','scam')),
 add column if not exists custom_badge text not null default '' check (
   custom_badge ~ '^[A-Za-zА-Яа-яЁё0-9_-]{0,12}$'
   and lower(custom_badge) not in ('scam','verified','скам'));

create or replace function private.person(u uuid) returns jsonb language sql stable as $$
 select jsonb_build_object('id',id,'name',name,'username',username,'avatar',avatar,'status',status,'bio',bio,
  'premium',private.premium(id),'accent',accent,'badge_status',badge_status,'custom_badge',custom_badge)
 from profiles where id=u and not banned $$;

create or replace function private.change_badge(actor_id uuid, p jsonb) returns jsonb
language plpgsql set search_path=public,pg_temp as $$
declare
 target profiles; req uuid; old private.owner_log; result jsonb; label text;
 mode text:=p->>'mode'; tag text:=trim(p->>'value');
begin
 if not exists(select from private.owner_account where uid=actor_id) then raise exception 'denied';end if;
 if not private.allow('admin/'||actor_id,60) then raise exception 'rate';end if;
 select * into target from profiles where username=lower(trim(leading '@' from trim(p->>'user'))) for update;
 if not found or target.banned then raise exception 'unavailable';end if;
 if target.id is distinct from (p->>'recipient')::uuid then raise exception 'stale';end if;
 req:=(p->>'nonce')::uuid;
 if req is null then raise exception 'nonce';end if;
 select * into old from private.owner_log where request=req;
 if found then
  if old.recipient<>target.id or old.actor<>actor_id or old.action<>'badge' or old.details->'input'<>p then raise exception 'nonce';end if;
  return old.details-'input'-'previousStatus'-'previousCustom';
 end if;
 if mode in ('verified','scam','clear') then
  label:=case mode when 'verified' then 'Галочка выдана' when 'scam' then 'Метка SCAM установлена' else 'Статус снят' end;
  update profiles set badge_status=case when mode='clear' then '' else mode end where id=target.id;
 elsif mode in ('custom','remove') then
  if mode='remove' then tag:='';
  elsif tag is null or tag !~ '^[A-Za-zА-Яа-яЁё0-9_-]{1,12}$' or lower(tag) in ('scam','verified','скам') then raise exception 'badge';end if;
  label:=case when tag='' then 'Бейдж снят' else 'Бейдж · '||tag end;
  update profiles set custom_badge=tag where id=target.id;
 else raise exception 'badge';end if;
 result:=jsonb_build_object('label',label,'request',req);
 insert into private.owner_log(request,actor,recipient,action,details)
 values(req,actor_id,target.id,'badge',result||jsonb_build_object('input',p,'previousStatus',target.badge_status,'previousCustom',target.custom_badge));
 return result;
end $$;
revoke all on function private.change_badge(uuid,jsonb) from public,anon,authenticated,service_role;

-- Enrich only the rows already selected by the permission-checked dispatcher.
create or replace function private.badge_rows(items jsonb, field_name text) returns jsonb
language sql stable set search_path=public,pg_temp as $$
 select coalesce(jsonb_agg(entry || jsonb_build_object('badge_status',pr.badge_status,'custom_badge',pr.custom_badge)
  order by pos),'[]'::jsonb)
 from jsonb_array_elements(nullif(items,'null'::jsonb)) with ordinality as x(entry,pos)
 left join profiles pr on pr.id=(case when field_name='calls' then case when entry->>'caller'=private.me()::text then entry->>'callee' else entry->>'caller' end else entry->>field_name end)::uuid and not pr.banned
$$;
revoke all on function private.badge_rows(jsonb,text) from public,anon,authenticated,service_role;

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
 result:=private.dispatch(op,p);
 if op='home' then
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
