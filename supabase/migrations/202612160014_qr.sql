-- Beta 5. No changes to password auth or sessions already in use.
begin;
create table if not exists private.qr_approvals(
 challenge text primary key, source_session uuid not null,
 deadline bigint not null, used boolean not null default false
);
alter table private.qr_approvals enable row level security;
revoke all on private.qr_approvals from public,anon,authenticated;

create or replace function public.blago_qr_approve(challenge_id text, valid_until bigint)
returns jsonb language plpgsql security definer set search_path=pg_catalog,public,pg_temp as $$
declare actor uuid:=private.me(); t bigint:=floor(extract(epoch from clock_timestamp()));
begin
 if actor is null then raise exception 'session'; end if;
 if not exists(select from public.profiles where id=actor and not frozen and not banned) then raise exception 'frozen'; end if;
 if not private.allow('qr/'||actor::text,10) then return '{"error":"rate"}'; end if;
 if challenge_id is null or challenge_id !~ '^[a-f0-9]{64}$' or valid_until is null or valid_until<=t or valid_until>t+120 then
  return '{"error":"expired"}';
 end if;
 delete from private.qr_approvals where deadline<=t;
 insert into private.qr_approvals(challenge,source_session,deadline)
 values(challenge_id,(auth.jwt()->>'sid')::uuid,valid_until) on conflict do nothing;
 return jsonb_build_object('ok',found);
end $$;
revoke all on function public.blago_qr_approve(text,bigint) from public,anon,authenticated;
grant execute on function public.blago_qr_approve(text,bigint) to authenticated;

-- Only the new phone knows the preimage. Never return an existing session's token.
create or replace function public.blago_qr_claim(proof text, valid_until bigint, device_name text)
returns jsonb language plpgsql security definer set search_path=pg_catalog,public,pg_temp as $$
declare t bigint:=floor(extract(epoch from clock_timestamp())); h text; src uuid; actor uuid; fresh text;
begin
 if proof is null or proof !~ '^[a-f0-9]{64}$' or valid_until is null or valid_until<=t or valid_until>t+120 then
  return '{"error":"expired"}';
 end if;
 h:=encode(sha256(convert_to('blago-qr-v1/'||valid_until::text||'/'||proof,'UTF8')),'hex');
 update private.qr_approvals set used=true where challenge=h and not used and deadline=valid_until
 returning source_session into src;
 if not found then return '{}'; end if;
 select s.uid into actor from public.user_sessions s join public.profiles p on p.id=s.uid
 where s.id=src and s.expires>now() and not p.banned and not p.frozen for update of s;
 if not found then return '{"error":"expired"}';end if;
 fresh:=translate(encode(sha256(convert_to(gen_random_uuid()::text||gen_random_uuid()::text,'UTF8')),'base64'),'+/=','-_');
 insert into public.user_sessions(uid,digest,device)
 values(actor,translate(encode(sha256(convert_to(fresh,'UTF8')),'base64'),'+/=','-_'),
 'QR · '||left(regexp_replace(coalesce(device_name,'Android'),'[[:cntrl:]]','','g'),40));
 return jsonb_build_object('token',fresh);
end $$;
revoke all on function public.blago_qr_claim(text,bigint,text) from public,anon,authenticated;
grant execute on function public.blago_qr_claim(text,bigint,text) to anon;
notify pgrst,'reload schema';
commit;
