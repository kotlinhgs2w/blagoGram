-- Run after scenarios and permissions. Uses only throwaway accounts.
do $$
declare a uuid; b uuid; z uuid; c uuid; req jsonb; i uuid; number_id uuid; before_balance bigint; activity jsonb; op text;
begin
 z:=(select id from profiles where username='carol');
 b:=private.as_user('bobby'); a:=private.as_user('alice');
 perform private.bind_owner(a);
 begin perform private.bind_owner(b); raise exception 'second owner';exception when unique_violation then null;end;
 assert blago('home')#>>'{me,owner}'='true';
 req:=jsonb_build_object('user','@bobby','recipient',b,'nonce',gen_random_uuid(),'amount',250);
 select balance into before_balance from wallets where uid=b;
 perform blago('grantBlago',req);
 perform blago('grantBlago',req);
 assert (select balance from wallets where uid=b)=before_balance+250;
 begin perform blago('grantBlago',req||'{"amount":1}');raise exception 'silent change';exception when raise_exception then assert sqlerrm='nonce';end;
 begin perform blago('freeze',jsonb_build_object('user','alice','recipient',a,'nonce',gen_random_uuid()));raise exception 'self freeze';exception when raise_exception then assert sqlerrm='self';end;
 req:=req||jsonb_build_object('backdrop','Onyx_Black','pattern','Crown','model','EmeraldPlush','nonce',gen_random_uuid());
 i:=(blago('grantItem',req)->>'item')::uuid;
 assert (blago('grantItem',req)->>'item')::uuid=i;
 assert (select uid from collectible_owners where item=i)=b;
 assert (select creator from collectible_items where id=i)=a;
 perform blago('grantName',req||jsonb_build_object('value','@ruby','nonce',gen_random_uuid()));
 number_id:=(blago('grantNumber',req||jsonb_build_object('value','+888 777 00','nonce',gen_random_uuid()))->>'item')::uuid;
 begin perform blago('grantNumber',req||jsonb_build_object('value','88877700','nonce',gen_random_uuid()));raise exception 'duplicate';exception when raise_exception then assert sqlerrm='taken';end;
 assert blago('people','{"q":"+88877700"}')#>>'{rows,0,username}'='bobby';
 assert jsonb_array_length(blago('ownerLog')->'rows')=4;
 c:=(blago('dm','{"user":"bobby"}')->>'id')::uuid;
 perform private.as_user('bobby');
 assert blago('home')#>>'{me,owner}'='false';
 assert jsonb_array_length(blago('home')->'gifts')=3;
 -- A private profile collection is visible to its owner. Guests only see displayed items.
 activity:=blago('market',jsonb_build_object('id',b));
 assert activity->'rows' @> jsonb_build_array(jsonb_build_object('id',number_id,'displayed',false));
 perform private.as_user('alice');
 assert not coalesce((blago('market',jsonb_build_object('id',b))->'rows') @> jsonb_build_array(jsonb_build_object('id',number_id)),false);
 perform private.as_user('bobby');
 perform blago('show',jsonb_build_object('item',number_id,'nonce',gen_random_uuid()));
 perform blago('show',jsonb_build_object('item',i,'nonce',gen_random_uuid()));
 perform private.as_user('alice');
 activity:=blago('market',jsonb_build_object('id',b));
 assert activity->'rows' @> jsonb_build_array(jsonb_build_object('id',number_id,'displayed',true,'art','+88877700'),jsonb_build_object('id',i,'displayed',true));
 begin perform blago('show',jsonb_build_object('item',number_id,'nonce',gen_random_uuid()));raise exception 'foreign toggle';exception when raise_exception then assert sqlerrm='owner';end;
 perform private.as_user('bobby');
 perform blago('show',jsonb_build_object('item',number_id,'nonce',gen_random_uuid()));
 perform private.as_user('alice');
 activity:=blago('market',jsonb_build_object('id',b));
 assert not (activity->'rows' @> jsonb_build_array(jsonb_build_object('id',number_id)));
 assert activity->'rows' @> jsonb_build_array(jsonb_build_object('id',i));
 perform private.as_user('bobby');
 foreach op in array array['ownerLookup','ownerLog','freeze','unfreeze','grantItem','grantBlago','grantNumber','grantName'] loop
  begin perform blago(op,req);raise exception 'foreign admin';exception when raise_exception then assert sqlerrm='denied';end;
 end loop;
 perform blago('sell',jsonb_build_object('item',i,'amount',20,'nonce',gen_random_uuid()));
 perform private.as_user('alice');
 perform blago('freeze',req||jsonb_build_object('nonce',gen_random_uuid()));
 assert (select status from marketplace_listings where item=i)='cancelled';
 perform blago('send',jsonb_build_object('chat',c,'body','after freeze','nonce',gen_random_uuid()));
 perform private.as_user('bobby');
 assert blago('home')#>>'{me,frozen}'='true';
 assert not (blago('home') ? 'balance');
 assert blago('room',jsonb_build_object('chat',c))#>>'{messages,-1,body}'='after freeze';
 foreach op in array array['unfreeze','profile','send','buy','sell','gift','sendBlago','premium','edit','pin','react','typing','archive','contact','report','dial','accept','push','group','invite','show','favorite','ledger','market','people','newAction'] loop
  begin perform blago(op,req);raise exception 'write permitted';exception when raise_exception then assert sqlerrm='frozen';end;
 end loop;
 begin perform upload_permit();raise exception 'upload permitted';exception when raise_exception then assert sqlerrm='frozen';end;
 begin perform identity('{"op":"recover","username":"bobby","salt":"a","verifier":"b","code":"r","recovery":"c","device":"test","token":"later"}');raise exception 'recovery permitted';exception when raise_exception then assert sqlerrm='frozen';end;
 perform private.as_user('alice');
 assert blago('ownerLookup',req)->>'frozen'='true';
 perform blago('unfreeze',req||jsonb_build_object('nonce',gen_random_uuid()));
 perform private.as_user('bobby');
 assert blago('home')#>>'{me,frozen}'='false';
 perform blago('send',jsonb_build_object('chat',c,'body','after thaw','nonce',gen_random_uuid()));
end $$;
-- Check every new collection through the same grant and read APIs as the Android client.
do $$
declare b uuid; issued uuid; code text; payload jsonb;
begin
 b:=private.as_user('bobby');
 perform private.as_user('alice');
 assert (select count(*) from private.designs)=455;
 assert (select count(*) from private.designs where collection in ('Факелы','Рожки','Маски','Рюкзаки','Скакуны'))=0;
 assert (select count(*) from private.designs where collection='Stellar Rocket')=50;
 foreach code in array array['Milano','FiftyShades','EmoCurse','Bleached','BlackDiamond','Watermelon','BGDogDominant','BGMoodJetpack','BGSnakeBlackMamba','BGCigarMushizzle','BGTopMegawatt','BGPopPumpkinLatte','RktBitcoin','BearMatrix','HatMerlin','RideSilverAngel'] loop
  payload:=jsonb_build_object('user','bobby','recipient',b,'nonce',gen_random_uuid(),'model',code,'backdrop','Onyx_Black','pattern','Crown');
  issued:=(blago('grantItem',payload)->>'item')::uuid;
  assert (blago('grantItem',payload)->>'item')::uuid=issued;
  perform private.as_user('bobby');
  assert (blago('market',jsonb_build_object('id',b))->'rows') @> jsonb_build_array(jsonb_build_object('id',issued,'art',code,'kind','gift'));
  perform private.as_user('alice');
 end loop;
end $$;
set role authenticated;
do $$ begin
 begin perform private.dispatch('home','{}');raise exception 'direct call';exception when insufficient_privilege then null;end;
 begin perform private.bind_owner(gen_random_uuid());raise exception 'claim';exception when insufficient_privilege then null;end;
end $$;
reset role;

do $$
declare a uuid; b uuid; req jsonb; x jsonb; c uuid;
begin
 b:=private.as_user('bobby');
 req:=jsonb_build_object('user','@Bobby','recipient',b,'nonce',gen_random_uuid(),'mode','verified');
 begin perform blago('badge',req); raise exception 'non-owner'; exception when raise_exception then assert sqlerrm='denied';end;
 a:=private.as_user('alice');
 x:=blago('badge',req);
 assert x=blago('badge',req);
 begin perform blago('badge',req||'{"mode":"scam"}');raise exception 'replay';exception when raise_exception then assert sqlerrm='nonce';end;
 assert blago('ownerLookup',req)->>'badge_status'='verified';
 req:=req||jsonb_build_object('nonce',gen_random_uuid(),'mode','custom','value','lox');
 begin perform blago('badge',req||'{"value":"SCAM"}');raise exception 'reserved';exception when raise_exception then assert sqlerrm='badge';end;
 perform blago('badge',req);
 assert blago('person',jsonb_build_object('id',b))->>'custom_badge'='lox';
 assert blago('home')->'chats' @> '[{"peer":"bobby","badge_status":"verified","custom_badge":"lox"}]'::jsonb;
 c:=(blago('dm','{"user":"bobby"}')->>'id')::uuid;
 assert blago('room',jsonb_build_object('chat',c))->'messages' @> '[{"username":"bobby","badge_status":"verified"}]'::jsonb;
 perform blago('badge',req||jsonb_build_object('nonce',gen_random_uuid(),'mode','scam'));
 perform private.as_user('bobby');
 perform blago('profile','{"name":"Bobby","status":"","bio":"","visible":true,"contacts_only":false,"badge_status":"verified","custom_badge":""}');
 assert blago('home')#>>'{me,badge_status}'='scam';
 assert blago('home')#>>'{me,custom_badge}'='lox';
 perform private.as_user('alice');
 perform blago('badge',req||jsonb_build_object('nonce',gen_random_uuid(),'mode','clear'));
 perform blago('badge',req||jsonb_build_object('nonce',gen_random_uuid(),'mode','remove'));
 assert blago('ownerLookup',req) @> '{"custom_badge":"","badge_status":""}'::jsonb;
 assert (select count(*) from private.owner_log where action='badge')=5;
end $$;

do $$
declare a uuid; b uuid; card jsonb; num text;
begin
 b:=private.as_user('bobby'); a:=private.as_user('alice');
 assert blago_card(b)='{}'::jsonb;
 card:=blago_card(a,'gold',true);
 num:=card->>'number';
 assert num is not null and card->>'username'='alice';
 perform private.as_user('bobby');
 assert blago_card(a)=card;
 assert blago_card(b,'sky',false)->>'number'<>num;
 begin perform blago_card(a,'sky',false);raise exception 'foreign';exception when raise_exception then assert sqlerrm='denied';end;
 perform private.as_user('alice');
 assert blago_card(b)='{}'::jsonb;
 perform blago('grantBlago',jsonb_build_object('user','alice','recipient',a,'nonce',gen_random_uuid(),'amount',12));
 assert (blago_card(a)->>'balance')::bigint=(card->>'balance')::bigint+12;
 assert blago_card(a,'gem',false)->>'number'=num;
 perform private.as_user('bobby');
 assert blago_card(a)='{}'::jsonb;
end $$;

do $$
declare a uuid; b uuid; i uuid; x jsonb; num text;
begin
 b:=private.as_user('bobby'); a:=private.as_user('alice');
 i:=private.mint(a,'gift','Pepe','Test','Milano','Rare');
 x:=jsonb_build_object('id',i,'x',777,'y',320,'angle',-12,'scale',26,'art','fake');
 num:=blago_card(a)->>'number';
 perform blago_save_stickers('onyx',true,jsonb_build_array(x));
 assert blago_card(a)->>'number'=num;
 assert blago_card(a)#>>'{stickers,0,id}'=i::text;
 begin perform blago_save_stickers('sky',true,jsonb_build_array(x,x));raise exception 'duplicate';exception when unique_violation then null;end;
 begin perform blago_save_stickers('sky',true,jsonb_build_array(x||'{"x":2000}'));raise exception 'coords';exception when check_violation then null;end;
 assert blago_card(a)->>'style'='onyx';
 perform private.as_user('bobby');
 assert blago_card(a)#>>'{stickers,0,art}'='Milano';
 assert blago_card(a)#>>'{stickers,0,id}' is null;
 begin perform blago_save_stickers('sky',true,jsonb_build_array(x));raise exception 'foreign';exception when raise_exception then assert sqlerrm='sticker';end;
 perform private.as_user('alice');
 perform blago('gift',jsonb_build_object('item',i,'user','bobby','nonce',gen_random_uuid()));
 assert blago_card(a)->'stickers'='[]'::jsonb;
 perform private.as_user('bobby');
 perform blago_save_stickers('gold',false,jsonb_build_array(x));
 perform private.as_user('alice');
 assert blago_card(b)='{}'::jsonb;
 perform blago('freeze',jsonb_build_object('user','bobby','recipient',b,'nonce',gen_random_uuid()));
 perform private.as_user('bobby');
 begin perform blago_save_stickers('sky',true,'[]');raise exception 'frozen edit';exception when raise_exception then assert sqlerrm='frozen';end;
 perform private.as_user('alice');
 perform blago('unfreeze',jsonb_build_object('user','bobby','recipient',b,'nonce',gen_random_uuid()));
end $$;

do $$
declare a uuid; t bigint:=floor(extract(epoch from clock_timestamp()))+100;
 proof text:=repeat('a',64); h text; fresh text; result jsonb;
begin
 a:=private.as_user('alice');
 h:=encode(sha256(convert_to('blago-qr-v1/'||t::text||'/'||proof,'UTF8')),'hex');
 assert not has_function_privilege('anon','blago_qr_approve(text,bigint)','execute');
 assert has_function_privilege('anon','blago_qr_claim(text,bigint,text)','execute');
 assert blago_qr_claim(proof,t,'test')='{}'::jsonb;
 assert blago_qr_approve(h,t-121)->>'error'='expired';
 assert blago_qr_approve(h,t)->>'ok'='true';
 assert blago_qr_claim(h,t,'test')='{}'::jsonb;
 assert blago_qr_claim(proof,t+1,'test')='{}'::jsonb;
 fresh:=blago_qr_claim(proof,t,'test')->>'token';
 assert length(fresh)=43;
 assert blago_qr_claim(proof,t,'test')='{}'::jsonb;
 assert blago_qr_approve(h,t)->>'ok'='false';
 result:=identity(jsonb_build_object('op','refresh','token',translate(encode(sha256(convert_to(fresh,'UTF8')),'base64'),'+/=','-_')));
 assert (result->>'uid')::uuid=a and result->>'sid'<>auth.jwt()->>'sid';
 delete from user_sessions where id=(result->>'sid')::uuid;
end $$;

-- Registration credit, self purchase, delivery, replay protection and ledger.
do $$
declare a uuid; b uuid; k uuid:=gen_random_uuid(); i uuid;
begin
 perform identity('{"op":"register","username":"gifttest","name":"Gift","device":"test","token":"gifttest","salt":"s","verifier":"v","recovery":"r"}');
 b:=private.as_user('bobby'); a:=private.as_user('gifttest');
 assert (blago('home')->>'balance')::bigint=600;
 assert (select count(*) from wallet_transactions where uid=a and reason='welcome' and delta=600)=1;
 assert not has_function_privilege('anon','blago_regular(text,uuid,uuid,integer)','execute');
 perform blago_regular('RegularBear',a,k,15);
 perform blago_regular('RegularBear',a,k,15);
 assert (select balance from wallets where uid=a)=585;
 assert (blago('market',jsonb_build_object('id',a))->'rows') @> '[{"art":"RegularBear","tradable":false}]'::jsonb;
 begin perform blago_regular('RegularBear',b,k,15);raise exception 'replay';exception when raise_exception then assert sqlerrm='nonce';end;
 begin perform blago_regular('RegularCup',a,gen_random_uuid(),1);raise exception 'price';exception when raise_exception then assert sqlerrm='stale';end;
 perform blago_regular('RegularCake',b,gen_random_uuid(),50);
 perform private.as_user('bobby');
 assert (blago('home')->'gifts') @> '[{"art":"RegularCake"}]'::jsonb;
 perform private.as_user('gifttest');
 for j in 1..5 loop perform blago_regular('RegularCup',a,gen_random_uuid(),100);end loop;
 begin perform blago_regular('RegularCake',a,gen_random_uuid(),50);raise exception 'overspend';exception when raise_exception then assert sqlerrm='balance';end;
 assert (select balance from wallets where uid=a)=35;
 assert (select sum(delta) from wallet_transactions where uid=a)=35;
 update profiles set frozen=true where id=a;
 begin perform blago_regular('RegularHeart',a,gen_random_uuid(),15);raise exception 'locked';exception when raise_exception then assert sqlerrm='frozen';end;
end $$;

do $$
declare a uuid; b uuid; x uuid; y uuid; k uuid; s uuid; req jsonb; bal bigint;
begin
 b:=private.as_user('bobby'); a:=private.as_user('alice');
 assert not has_function_privilege('anon','blago_plus(text,jsonb)','execute');
 assert (blago_plus('stats')->>'bonus')::int=600;
 perform blago_plus('admin',jsonb_build_object('nonce',gen_random_uuid(),'mode','Создать код','value','Trial','amount',75));
 perform blago_plus('admin',jsonb_build_object('nonce',gen_random_uuid(),'mode','Цена','value','RegularCup','amount',30));
 assert (blago_plus('prices')->>'RegularCup')::int=30;
 perform private.issue(a,1000,gen_random_uuid());
 perform blago_regular('RegularCup',a,gen_random_uuid(),30);
 select item into strict x from collectible_owners join collectible_items on id=item where uid=a and art='RegularCup';
 select balance into bal from wallets where uid=a;
 req:=jsonb_build_object('id',x,'nonce',gen_random_uuid());
 perform blago_plus('upgrade',req);perform blago_plus('upgrade',req);
 assert (select balance from wallets where uid=a)=bal-50;
 begin perform blago_plus('upgrade',req||jsonb_build_object('nonce',gen_random_uuid()));raise exception 'double';exception when raise_exception then assert sqlerrm='stale';end;
 req:=jsonb_build_object('user','bobby','months',1,'nonce',gen_random_uuid());
 perform blago_plus('subscribe',req);perform blago_plus('subscribe',req);
 assert (select balance from wallets where uid=a)=bal-550;
 assert private.premium(b);
 perform blago_plus('profile','{"birth":"13 мая","channel":"news"}');
 assert blago_plus('info',jsonb_build_object('id',a))->>'channel'='news';
 k:=(blago('dm','{"user":"bobby"}')->>'id')::uuid;
 perform blago_plus('schedule',jsonb_build_object('id',k,'body','timer_test','minutes',1,'nonce',gen_random_uuid()));
 update private.timers set run_at=now();perform blago('home');
 assert exists(select from messages where chat=k and body='timer_test');
 perform blago_plus('save','{"body":"note"}');
 assert blago_plus('saved')#>>'{rows,0,body}'='note';
 perform blago_plus('story','{"body":"test","restricted":false}');
 s:=(blago_plus('feed')#>>'{rows,0,id}')::uuid;
 y:=private.mint(b,'gift','Test','details','Pumpkin','Rare');
 perform blago_plus('offer',jsonb_build_object('id',y,'give',x));
 k:=(blago_plus('offers')#>>'{rows,0,id}')::uuid;
 perform private.as_user('bobby');
 perform blago_plus('accept',jsonb_build_object('id',k));
 assert (select uid from collectible_owners where item=x)=b;
 assert (select uid from collectible_owners where item=y)=a;
 perform blago_plus('view',jsonb_build_object('id',s));
 perform blago_plus('like',jsonb_build_object('id',s));
 assert blago_plus('feed')#>>'{rows,0,likes}'='1';
 update private.stories set created_at=now()-interval '25 hours' where id=s;
 assert blago_plus('feed')#>>'{rows,0}' is null;
 perform blago_plus('block',jsonb_build_object('id',a));
 assert not private.accepts(a,b);
 assert blago_plus('settings')#>>'{rows,0,username}'='alice';
 perform blago_plus('unblock',jsonb_build_object('id',a));
 perform blago_plus('redeem','{"code":"trial"}');
 begin perform blago_plus('redeem','{"code":"trial"}');raise exception 'double';exception when raise_exception then assert sqlerrm='unavailable';end;
 begin perform blago_plus('admin','{}');raise exception 'admin';exception when raise_exception then assert sqlerrm='denied';end;
end $$;
