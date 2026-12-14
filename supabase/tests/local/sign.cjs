const crypto=require('crypto')
const jwk=JSON.parse(process.env.BLAGO_JWK)
const encode=o=>Buffer.from(JSON.stringify(o)).toString('base64url')
const payload=encode({alg:'ES256',kid:jwk.kid,typ:'JWT'})+'.'+encode({role:'service_role',exp:Math.floor(Date.now()/1000)+3600})
const privateKey=crypto.createPrivateKey({key:jwk,format:'jwk'})
const token=payload+'.'+crypto.sign("sha256",Buffer.from(payload),{key:privateKey,dsaEncoding:'ieee-p1363'}).toString('base64url')
console.log('export SUPABASE_SERVICE_ROLE_KEY='+token)
delete jwk.d; jwk.key_ops=['verify']
console.log("export PGRST_JWT_SECRET='"+JSON.stringify(jwk)+"'")
