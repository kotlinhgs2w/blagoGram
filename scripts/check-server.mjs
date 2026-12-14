import {randomUUID} from "node:crypto"
const [url,apikey]=process.argv.slice(2)
if(!/^https:\/\/[a-z0-9]{20}\.supabase\.co$/.test(url)||!apikey?.startsWith("sb_publishable_"))throw Error("Укажите URL и публичный ключ")
const res=await fetch(url+"/functions/v1/identity",{
 method:"POST",headers:{apikey,"Content-Type":"application/json"},
 body:JSON.stringify({op:"available",checkSigning:true,username:"check"+randomUUID().replaceAll("-","").slice(0,12)})
})
if(!res.ok)throw Error("Сервер не подтвердил готовность. HTTP "+res.status)
const {available,signing}=await res.json()
if(typeof available!=="boolean" || !signing)throw Error("Обновите серверную функцию identity")
const {keys}=await (await fetch(url+"/auth/v1/.well-known/jwks.json")).json()
if(!keys.some(k=>k.alg==="ES256" && k.kid===signing.kid && k.x===signing.x && k.y===signing.y))throw Error("Проверьте публикацию ключа подписи входа")
console.log("База отвечает, сервер подписал тестовые данные, открытый ключ совпадает с ключом проекта.")
