import {randomUUID} from "node:crypto"
const [url,apikey]=process.argv.slice(2)
if(!/^https:\/\/[a-z0-9]{20}\.supabase\.co$/.test(url)||!apikey?.startsWith("sb_publishable_"))throw Error("Укажите URL и публичный ключ")
const res=await fetch(url+"/functions/v1/identity",{
 method:"POST",headers:{apikey,"Content-Type":"application/json"},
 body:JSON.stringify({op:"available",username:"check"+randomUUID().replaceAll("-","").slice(0,12)})
})
if(!res.ok||typeof (await res.json()).available!=="boolean")throw Error("Сервер не ответил на запрос проверки имени. HTTP "+res.status)
console.log("Функция identity и база данных отвечают. Для проверки входа зарегистрируйтесь в приложении.")
