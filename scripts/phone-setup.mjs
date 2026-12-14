// Runs only on the owner's manual workflow. Never put a management token in the APK.
import {generateKeyPairSync,randomUUID} from 'node:crypto'
import {appendFileSync,readFileSync,readdirSync} from 'node:fs'

const ref = (process.env.PROJECT_REF||'').trim()
const token = process.env.SUPABASE_ACCESS_TOKEN
if(!/^[a-z0-9]{20}$/.test(ref))throw Error('Нужны только 20 символов Project ID из адреса проекта')
if(!token) throw Error('Добавьте SUPABASE_ACCESS_TOKEN в Secrets → Actions')
const url='https://api.supabase.com/v1/projects/'+ref
const api=async(path,body,method=body?'POST':'GET')=>{
 const headers={Authorization:'Bearer '+token}
 if(body&&!(body instanceof FormData)){headers['Content-Type']='application/json';body=JSON.stringify(body)}
 const r=await fetch(url+path,{method,headers,body,redirect:"error",signal:AbortSignal.timeout(90000)})
 if(!r.ok)throw Error(method+' '+path+' HTTP '+r.status+'. Проверьте проект, права и состояние Supabase. Значения ключей скрыты.')
 const text=await r.text()
 if(!text)return null
 try{return JSON.parse(text)}catch{throw Error('Неожиданный ответ API '+path)}
}
const sql=query=>api('/database/query',{query})
const files=readdirSync('supabase/migrations').filter(f=>/^\d+_.*\.sql$/.test(f)).sort()
const code=file=>readFileSync('supabase/migrations/'+file,'utf8')
const info=await api('')
if(info.status!=='ACTIVE_HEALTHY')throw Error('Дождитесь готовности проекта Supabase и повторите запуск')
console.log('Проверяю проект и версию базы')
const [state]=await sql(`select to_regclass('private.phone_install') is not null as ours,
 exists(select from pg_tables where schemaname in('public','private')) or
 exists(select from auth.users) or exists(select from storage.buckets) as occupied`)
if(!state.ours){
 if(state.occupied || (await api('/functions')).length)throw Error('Нужен новый пустой Supabase-проект. Существующие данные не изменены.')
 const migration=files.map(code).join('\n')
 await sql(`begin;
 ${migration}
 create table private.phone_install(singleton boolean primary key default true check(singleton), version text not null, signing_id uuid);
 revoke all on private.phone_install from public,anon,authenticated;
 insert into private.phone_install(version) values('${files.at(-1)}');
 commit;`)
}
const [install]=await sql('select version, signing_id from private.phone_install where singleton')
if(!files.includes(install.version))throw Error('Неизвестная версия развёртывания')
for(const next of files.filter(f=>f>install.version)){
 await sql("begin;\n"+code(next)+"\nupdate private.phone_install set version='"+next+"';commit;")
}
console.log('Миграции применены. Настраиваю авторизацию')
const keyPath='/config/auth/signing-keys'
let keys=(await api(keyPath)).keys
let current=keys.find(k=>k.id===install.signing_id)
if(!install.signing_id){
 if(keys.some(k=>k.status==='standby'))throw Error('В проекте уже есть резервный ключ. Проверьте Signing Keys перед продолжением.')
 const {privateKey}=generateKeyPairSync('ec',{namedCurve:'prime256v1'})
 const jwk={...privateKey.export({format:'jwk'}),kid:randomUUID(),alg:'ES256',key_ops:['sign','verify'],ext:true,use:'sig'}
 // Save the secret before publishing the verification key. The private key never leaves this process except for the target Supabase project.
 await api('/secrets',[{name:'BLAGO_JWK',value:JSON.stringify(jwk)}])
 current=await api(keyPath,{algorithm:'ES256',status:'standby',private_jwk:jwk})
 if(!/^[0-9a-f-]{36}$/.test(current.id))throw Error('Не получен идентификатор ключа')
 if(current.public_jwk?.kid && current.public_jwk.kid!==jwk.kid)throw Error('Несовпадение kid')
 await sql("update private.phone_install set signing_id='"+current.id+"' where singleton")
}
if(!current || !['standby','in_use'].includes(current.status))throw Error('Ключ проекта изменился. Автоматический перевыпуск отключён.')
if(current.status==='standby')await api(keyPath+'/'+current.id,{status:'in_use'},'PATCH')
await api('/config/auth',{external_email_enabled:false,mailer_autoconfirm:true},'PATCH')
for(const slug of ['identity','media']){
 console.log('Развёртывание '+slug)
 const form=new FormData()
 form.append('metadata',new Blob([JSON.stringify({name:slug,entrypoint_path:'index.ts',verify_jwt:false})],{type:'application/json'}),'metadata.json')
 const dir='supabase/functions/'+slug
 for(const file of readdirSync(dir).filter(f=>f.endsWith('.ts'))){
  form.append('file',new Blob([readFileSync(dir+'/'+file)],{type:'application/typescript'}),file)
 }
 const deployed=await api('/functions/deploy?slug='+slug,form)
 if(deployed?.verify_jwt===true)throw Error(slug+': Supabase не применил параметры входа. Проверьте конфигурацию Edge Functions.')
}
const keysList=await api('/api-keys?reveal=true')
let pub=keysList.find(k=>k.type==='publishable')
if(!pub)pub=await api('/api-keys?reveal=true',{name:'Blagogram Android',type:'publishable'})
const key=pub.api_key
if(!/^sb_publishable_[a-zA-Z0-9_-]{12,}$/.test(key||''))throw Error('Проверьте Publishable key в Connect')
const project='https://'+ref+'.supabase.co'
// The Management API uses a different path from the Android client.
// Check SQL separately so a gateway failure isn't mistaken for a migration error.
const [probe]=await sql("select public.identity(jsonb_build_object('op','available','username','check'||left(replace(gen_random_uuid()::text,'-',''),12))) as available")
if(typeof probe?.available!=='boolean')throw Error('Неверный ответ public.identity в базе')
console.log('Проверка имени в PostgreSQL прошла')
// Only called after a schema-cache error on an identified Blagogram database.
// Never publish private schemas, change grants, or replace a custom allowlist.
async function refreshDataApi(){
 const settings='https://supabase.com/dashboard/project/'+ref+'/integrations/data_api/settings'
 const config=await api('/postgrest')
 const exposed=String(config.db_schema??'').split(',').map(s=>s.trim()).filter(Boolean)
 const [state]=await sql("select to_regnamespace('public') is not null as app_schema, to_regnamespace('graphql_public') is not null as graphql_schema")
 if(!state.app_schema)throw Error('Не найдена схема public. Проверьте проект Supabase.')
 const disabled=['pg_pgrst_no_exposed_schemas','pgrst_no_exposed_schemas']
 if(exposed.some(s=>!['public','graphql_public',...disabled].includes(s))){
   console.log('Список схем настроен вручную. Проверьте наличие public в '+settings)
 }else{
   const wanted=['public']
   if(state.graphql_schema && exposed.includes('graphql_public'))wanted.push('graphql_public')
   if(exposed.join(',')!==wanted.join(',')){
     await api('/postgrest',{db_schema:wanted.join(', ')},'PATCH')
     console.log('Настроена схема public для Data API. Права таблиц не менялись.')
   }
 }
 await sql("NOTIFY pgrst, 'reload config'; NOTIFY pgrst, 'reload schema';")
 console.log('Запрошено обновление конфигурации и кэша PostgREST')
}
let ready=false, refreshed=false, last=''
for(let attempt=0;attempt<9&&!ready;attempt++){
 await new Promise(resolve=>setTimeout(resolve,5000))
 try {
  const r=await fetch(project+'/functions/v1/identity',{method:'POST',redirect:'error',signal:AbortSignal.timeout(15000),headers:{apikey:key,'Content-Type':'application/json'},body:JSON.stringify({op:'available',checkSigning:true,username:'check'+randomUUID().replaceAll('-','').slice(0,12)})})
  const answer=await r.json().catch(()=>null)
  ready=r.ok && typeof answer?.available==='boolean'
  if(ready){
    // Compare the public half of the working signer with the keys published
    // by this project. A SQL response alone doesn't prove sessions can be signed.
    const signing=answer.signing
    const keys=await fetch(project+'/auth/v1/.well-known/jwks.json',{redirect:'error',signal:AbortSignal.timeout(10000)})
    const published=keys.ok?(await keys.json()).keys:[]
    ready=!!signing && published.some(k=>k.alg==='ES256'&&k.kid===signing.kid&&k.x===signing.x&&k.y===signing.y)
    if(!ready)last=signing?'SIGNING_KEY_NOT_PUBLISHED':'WAITING_FOR_IDENTITY_UPDATE'
  }else if(answer?.error==='signing_unavailable'){
    last='SIGNING_UNAVAILABLE'
  }else{
    // Strict allowlist. Never emit raw headers, response bodies or credentials.
    const stage=String(answer?.stage||'')
    const label=/^(NO_SERVER_KEY|RPC_[0-9]{3}(_(PGRST002|PGRST106|PGRST202|42501|42P01))?)$/.test(stage)
      ?stage:answer?.error==='identity'?'FUNCTION':'GATEWAY'
    last='HTTP '+r.status+' '+label
  }
 } catch { last='NETWORK' }
 if(!ready)console.log('Проверка Android → identity, попытка '+(attempt+1)+': '+last)
 if(!ready && !refreshed && /_(PGRST002|PGRST106|PGRST202)$/.test(last)){
   refreshed=true
   try { await refreshDataApi() }
   catch { console.warn('Не удалось обновить Data API. Проверьте Integrations → Data API → Settings и доступ к public.') }
 }
}
if(!ready && last.includes('SIGNING'))throw Error('Сервер не подтвердил подпись входа ('+last+'). Проверьте конфигурацию identity. Существующие аккаунты сохранены.')
if(ready)console.log('Подпись ES256 проверена, открытый ключ совпадает с ключом проекта')
if(!ready)throw Error('Проверка имени не прошла ('+last+'). Проверьте Data API и Edge Functions → identity → Logs. База сохранена.')
appendFileSync(process.env.GITHUB_OUTPUT,'url='+project+'\nkey='+key+'\n')
appendFileSync(process.env.GITHUB_STEP_SUMMARY,'## Проверки имени и подписи входа прошли\nДля первого входа установите APK из Blagogram-connected. Если приложение уже установлено, используйте эти публичные настройки.\n\n- URL: `'+project+'`\n- Publishable key: `'+key+'`\n\nПосле регистрации откройте Настройки → Настройка владельца сервера.\n')
