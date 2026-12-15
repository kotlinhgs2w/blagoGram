-- Requires the three accounts from scenarios.sql in a disposable local database.
do $$
declare a uuid; b uuid; z uuid; c uuid; m uuid; f text; x jsonb; rid uuid;
begin
 z:=private.as_user('carol'); b:=private.as_user('bobby'); a:=private.as_user('alice');
 assert upload_permit()=a;
 f:=a::text||'/'||gen_random_uuid();
 insert into storage.objects(bucket_id,name,metadata) values('media',f,'{"size":2000,"mimetype":"image/jpeg"}');
 x:=jsonb_build_object('name','Alice','status','','bio','','avatar',f,'visible',true,'contacts_only',false);
 perform blago('profile',x);
 assert blago('home')#>>'{me,avatar}'=f;
 perform blago('profile',x-'avatar');
 assert blago('home')#>>'{me,avatar}'=f;
 perform private.as_user('bobby');
 assert private.file_read(f);
 assert blago('person',jsonb_build_object('id',a))->>'avatar'=f;
 begin
  perform blago('profile',x);
  raise exception 'foreign avatar accepted';
 exception when raise_exception then assert sqlerrm='avatar'; end;
 perform private.as_user('alice');
 c:=(blago('dm','{"user":"bobby"}')->>'id')::uuid;
 f:=a::text||'/'||gen_random_uuid();
 insert into storage.objects(bucket_id,name,metadata) values('media',f,'{"size":2000,"mimetype":"image/png"}');
 x:=jsonb_build_object('path',f,'file','photo.png','nonce',gen_random_uuid(),'chat',c);
 perform blago('send',x);
 select message into strict m from attachments where path=f;
 assert private.file_read(f);
 perform private.as_user('bobby');
 assert private.file_read(f);
 begin perform blago('send',x||jsonb_build_object('nonce',gen_random_uuid()));raise exception 'invalid attachment';exception when raise_exception then assert sqlerrm='file';end;
 perform blago('send',jsonb_build_object('reply',m,'nonce',gen_random_uuid(),'body','nice','chat',c));
 perform private.as_user('carol');
 assert not private.file_read(f);
 perform private.as_user('alice');
 perform blago('delete',jsonb_build_object('id',m,'chat',c));
 perform private.as_user('bobby');
 assert not private.file_read(f);
 assert blago('room',x)#>>'{messages,1,quote}' is null;
 perform blago('report',jsonb_build_object('id',z,'body','spam'));
 select id into strict rid from reports where target=z;
 insert into moderation_actions(report,action) values(rid,'ban');
 assert (select banned from profiles where id=z);
 assert not exists(select from user_sessions where uid=z);
 assert not private.accepts(a,z);
 insert into moderation_actions(report,action) values(rid,'restore');
 assert not (select banned from profiles where id=z);
end $$;

-- Forwarding media uses a new, sender-owned path. Destination receives the same body.
do $$
declare a uuid; b uuid; c uuid; f text; x jsonb; m uuid;
begin
 a:=private.as_user('alice');
 c:=(blago('dm','{"user":"bobby"}')->>'id')::uuid;
 f:=a::text||'/'||gen_random_uuid();
 insert into storage.objects(bucket_id,name,metadata) values('media',f,'{"size":2000,"mimetype":"audio/mp4"}');
 x:=jsonb_build_object('path',f,'file','voice.m4a','nonce',gen_random_uuid(),'chat',c);
 perform blago('send',x);
 select message into strict m from attachments where path=f;
 b:=private.as_user('bobby');
 assert blago('room',x)->'messages' @> jsonb_build_array(jsonb_build_object('mime','audio/mp4','path',f));
 f:=b::text||'/'||gen_random_uuid();
 insert into storage.objects(bucket_id,name,metadata) values('media',f,'{"size":2000,"mimetype":"audio/mp4"}');
 x:=x||jsonb_build_object('forward',m,'path',f,'nonce',gen_random_uuid());
 perform blago('send',x);
 perform blago('send',x);
 assert (select count(*) from attachments where path=f)=1;
 perform private.as_user('alice');
 assert private.file_read(f);
 assert blago('room',x)->'messages' @> jsonb_build_array(jsonb_build_object('forwarded',true,'path',f));
end $$;
