const assert=require("node:assert/strict")
const uuid=require("node:crypto").randomUUID
async function post(data,access,expected=200){
 let r=await fetch(access?"http://127.0.0.1:3000/rpc/blago":"http://127.0.0.1:8000",{method:"POST",headers:{"Content-Type":"application/json",...(access?{Authorization:"Bearer "+access}:{})},body:JSON.stringify(data)})
 let j=await r.json()
 if(r.status!==expected){console.log(data.op,r.status,j.error||j.message);throw Error("unexpected status")}
 return j
}
;(async()=>{
 const p={username:'u'+uuid().replaceAll('-','').slice(0,12),name:'Новый',password:'Test-1-'+uuid()}
 assert((await post({op:"available",username:p.username})).available)
 const check=await post({op:"available",username:p.username,checkSigning:true})
 assert(check.signing.kid && check.signing.x && check.signing.y && !check.signing.d)
 assert.equal((await post({...p,op:"register",password:"aaaaaaaaaaaaaa1"},null,400)).error,"password_policy")
 const a=await post({...p,op:"register"});assert(a.access && a.code)
 assert.equal((await post({op:"available",username:p.username})).available,false)
 assert.equal((await post({...p,op:"register"},null,409)).error,"username_taken")
 assert.equal((await post({op:"home"},a.access)).me.name,p.name)
 assert.equal((await post({...p,op:"login"})).uid,a.uid)
 await post({...p,op:"login",password:uuid()},null,401)
 const refresh=await post({op:"refresh",token:a.token});assert.equal(refresh.sid,a.sid)
 const b=await post({...p,op:"recover",code:a.code,password:"New-1-"+uuid()});assert.equal(b.uid,a.uid)
 await post({op:"refresh",token:a.token},null,401)
 await post({...p,op:"recover",code:a.code},null,401)
 assert.equal((await post({op:"sessions"},b.access)).rows.length,1)
 await post({op:"revoke",p:{id:b.sid}},b.access)
 await post({op:"refresh",token:b.token},null,401)
 console.log("HTTP identity, login, signed RPC, refresh, recovery and logout passed")
})().catch(e=>{console.error(e);process.exitCode=1})
