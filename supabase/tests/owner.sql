-- Run after scenarios and permissions. Uses only throwaway accounts.
do $$
declare a uuid; b uuid; z uuid; c uuid; req jsonb; i uuid; before_balance bigint; activity jsonb; op text;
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
 perform blago('grantNumber',req||jsonb_build_object('value','+888 777 00','nonce',gen_random_uuid()));
 begin perform blago('grantNumber',req||jsonb_build_object('value','88877700','nonce',gen_random_uuid()));raise exception 'duplicate';exception when raise_exception then assert sqlerrm='taken';end;
 assert blago('people','{"q":"+88877700"}')#>>'{rows,0,username}'='bobby';
 assert jsonb_array_length(blago('ownerLog')->'rows')=4;
 c:=(blago('dm','{"user":"bobby"}')->>'id')::uuid;
 perform private.as_user('bobby');
 assert blago('home')#>>'{me,owner}'='false';
 assert jsonb_array_length(blago('home')->'gifts')=3;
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
set role authenticated;
do $$ begin
 begin perform private.dispatch('home','{}');raise exception 'direct call';exception when insufficient_privilege then null;end;
 begin perform private.bind_owner(gen_random_uuid());raise exception 'claim';exception when insufficient_privilege then null;end;
end $$;
reset role;
