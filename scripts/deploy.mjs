import { spawnSync } from 'node:child_process'
import { readFileSync } from 'node:fs'

const ref=process.argv[2]
if(!/^[a-z0-9]{20}$/.test(ref??""))throw Error("Укажите идентификатор нового проекта из 20 символов")
const key=JSON.parse(readFileSync("blago.jwk","utf8"))
if(!key.d||!key.kid||!readFileSync(".env.identity","utf8").includes(key.kid))throw Error("Ключи не совпадают")
function cli(...args){
 const command=process.platform==="win32"?"npx.cmd":"npx"
 const r=spawnSync(command,["--yes","supabase@2",...args],{stdio:"inherit",shell:process.platform==="win32"})
 if(r.status!==0)process.exit(r.status||1)
}
cli("link","--project-ref",ref)
cli("db","push")
cli("secrets","set","--env-file",".env.identity","--project-ref",ref)
for(const fn of ["identity","media"])cli("functions","deploy",fn,"--no-verify-jwt","--use-api","--project-ref",ref)
console.log("Сервер для приложения — https://"+ref+".supabase.co")
