create function private.person(u uuid) returns jsonb language sql stable as $$
 select jsonb_build_object('id',id,'name',name,'username',username,'avatar',avatar,'status',status,'bio',bio,'premium',private.premium(id),'accent',accent)
 from profiles where id=u and not banned $$;
create function public.blago(op text,p jsonb default '{}') returns jsonb language plpgsql security definer set search_path=public,pg_temp as $$
#variable_conflict use_column
declare u uuid:=private.me(); t uuid:=(p->>'id')::uuid; c uuid:=(p->>'chat')::uuid; v uuid; r calls; result jsonb;
 q text:=left(coalesce(p->>'q',''),100); f text:=p->>'avatar';
begin
 if u is null then raise exception 'session'; end if;
 if not private.allow('api/'||u::text,240) then raise exception 'rate';end if;
 if op='home' then
  update chat_members cm set delivered=now() from chats ch where ch.id=cm.chat and cm.uid=u and ch.updated>coalesce(cm.delivered,'-infinity');
  return jsonb_build_object(
   'me',private.person(u)||(select jsonb_build_object('visible',visible,'contacts_only',contacts_only) from profiles where id=u),
   'balance',(select balance from wallets where uid=u),
   'chats',(select jsonb_agg(x order by pinned desc,updated desc) from (
     select ch.id,kind,cm.pinned,cm.archived,ch.updated,ch.creator,
      coalesce(other.name,title) as title,other.username as peer,other.id as peer_id,other.avatar,
      (select coalesce(nullif(body,''),'Вложение') from messages where chat=ch.id and not deleted order by created_at desc limit 1) as last,
      (select count(*) from messages where chat=ch.id and sender<>u and not deleted and created_at>coalesce(cm.seen,'-infinity')) as unread
     from chats ch join chat_members cm on cm.chat=ch.id and cm.uid=u
     left join lateral(select pr.* from profiles pr join chat_members m on pr.id=m.uid where m.chat=ch.id and m.uid<>u and ch.kind='dm' limit 1) other on true
   ) x),
   'calls',(select jsonb_agg(x) from (select ca.*,pr.username,pr.name from calls ca join profiles pr on pr.id=case when caller=u then callee else caller end
     where u in(caller,callee) order by ca.created_at desc limit 50)x),
   'gifts',(select jsonb_agg(jsonb_build_object('transfer',g.transfer,'name',pr.name,'title',i.title,'art',i.art)) from gift_transfers g join collectible_transfers ct on g.transfer=ct.id
     join profiles pr on pr.id=ct.previous join collectible_items i on i.id=ct.item where ct.recipient=u and not g.opened));
 elsif op='room' then
  if not private.member(c,u) then raise exception 'denied';end if;
  if q='' and not (p ? 'before') then update chat_members set seen=now(),delivered=now() where chat=c and uid=u;end if;
  return jsonb_build_object('messages',(select jsonb_agg(x order by created_at) from (
   select m.*,pr.username,pr.name,a.path,a.filename,a.mime,case when not parent.deleted then left(parent.body,80) end as quote,
   (select string_agg(emoji,'') from message_reactions where message=m.id) as reactions,
   (select count(*) from chat_members where chat=c and uid<>u and seen>=m.created_at) as reads,
   (select count(*) from chat_members where chat=c and uid<>u and delivered>=m.created_at) as delivered
   from messages m join profiles pr on pr.id=m.sender left join messages parent on parent.id=m.reply left join attachments a on a.message=m.id
   where m.chat=c and not m.deleted and m.created_at<coalesce((p->>'before')::timestamptz,'infinity') and position(lower(q) in lower(m.body))>0
   order by m.created_at desc limit 75)x),
   'typing',(select string_agg(pr.name,', ') from chat_members cm join profiles pr on cm.uid=pr.id where chat=c and uid<>u and typed>now()-interval '5 seconds'),
   'pins',(select string_agg(left(body,60),' • ') from messages where chat=c and pinned and not deleted));
 elsif op='people' then
  return jsonb_build_object('rows',(select jsonb_agg(person) from (select private.person(pr.id)||jsonb_build_object('contact',co.uid is not null) person
    from profiles pr left join contacts co on co.uid=u and co.peer=pr.id where pr.id<>u and not pr.banned and
    ((q='' and co.uid is not null) or (q<>'' and (pr.username=lower(q) or (pr.visible and position(lower(q) in lower(pr.name||' '||pr.username))>0)
     or exists(select from usernames h join collectible_owners o on o.item=h.item where h.handle=lower(q) and o.uid=pr.id))))
    order by pr.name limit 80)x));
 elsif op='person' then
  return private.person(t)||jsonb_build_object('contact',exists(select from contacts where uid=u and peer=t));
 elsif op='contact' then
  delete from contacts where uid=u and peer=t;
  if not found then insert into contacts values(u,t);end if;
 elsif op='report' then insert into reports(uid,target,reason) values(u,t,p->>'body');
 elsif op='profile' then
  if f is not null and coalesce(private.filetype(f,u),'') not like 'image/%' then raise exception 'avatar';end if;
  update profiles set name=trim(p->>'name'),status=p->>'status',bio=p->>'bio',avatar=coalesce(f,avatar),
  visible=(p->>'visible')::boolean,contacts_only=(p->>'contacts_only')::boolean,
  accent=case when private.premium(u) and p->>'accent'='mint' then 'mint' else 'iris' end where id=u;
 elsif op='sessions' then
  return jsonb_build_object('rows',(select jsonb_agg(jsonb_build_object('id',id,'device',device,'created',created_at)) from user_sessions where uid=u and expires>now()));
 elsif op='revoke' then delete from user_sessions where uid=u and id=t;
 elsif op='push' then update user_sessions set push=left(p->>'token',4096) where uid=u and id=(auth.jwt()->>'sid')::uuid;
 elsif op='ledger' then
  return jsonb_build_object('rows',(select jsonb_agg(x) from (select wt.*,pr.username from wallet_transactions wt left join profiles pr on pr.id=wt.peer where uid=u order by wt.id desc limit 200)x));
 elsif op='market' then
  return jsonb_build_object('rows',(select jsonb_agg(x) from (
   select i.*,o.uid,o.displayed,pr.username,l.price,l.id as listing,l.created_at as listed,
   exists(select from user_favorites where uid=u and item=i.id) as favorite,(select count(*) from user_favorites where item=i.id) as likes
   from collectible_items i join collectible_owners o on i.id=o.item join profiles pr on o.uid=pr.id
   left join marketplace_listings l on l.item=i.id and l.status='active'
   where ((t is null and l.id is not null) or (o.uid=t and (t=u or o.displayed)))
   and position(lower(q) in lower(i.title||' '||i.description))>0 order by coalesce(l.created_at,i.created_at) desc limit 300)x));
 elsif op='history' then
  return jsonb_build_object('rows',(select jsonb_agg(x) from (select tr.*,pr.username,prev.username as seller from collectible_transfers tr join profiles pr on pr.id=tr.recipient left join profiles prev on prev.id=tr.previous where item=t order by tr.id desc limit 100)x));
 elsif op in ('sendBlago','sell','cancel','buy','gift','favorite','open','show','premium') then return private.trade(u,op,p);
 elsif op='dial' then
  if not private.accepts(u,t) or not private.allow('call/'||u::text,6) then raise exception 'unavailable';end if;
  insert into calls(caller,callee,video) values(u,t,(p->>'video')::boolean) returning * into r;
  insert into notifications(uid,kind,ref) values(t,'call',r.id);return to_jsonb(r);
 elsif op in('accept','hang','signal','signals') then
  select * into r from calls where id=t and u in(caller,callee) for update;
  if not found then raise exception 'denied';end if;
  if op='signals' then
   return jsonb_build_object('state',r.state,'rows',(select jsonb_agg(s order by s.id) from call_signals s where call_id=t and sender<>u and id>coalesce((p->>'after')::bigint,0)));
  elsif op='hang' then update calls set state='ended',ended_at=now() where id=t;
  elsif op='accept' and u=r.callee and r.state='ringing' and r.created_at>now()-interval '90 seconds' then update calls set state='active' where id=t;
  elsif op='signal' and r.state<>'ended' and length(p->>'data')<65536 then
   insert into call_signals(call_id,sender,payload) values(t,u,p->'data');
  else raise exception 'call';end if;
 else return private.chat_action(u,op,p);
 end if;
 return '{}';
end $$;
revoke all on function blago(text,jsonb) from public,anon;
grant execute on function blago(text,jsonb) to authenticated;
