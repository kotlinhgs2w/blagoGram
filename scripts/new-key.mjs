import { generateKeyPairSync, randomUUID } from "node:crypto"
import { writeFileSync } from "node:fs"
const {privateKey} = generateKeyPairSync("ec",{namedCurve:"prime256v1"})
const jwk={...privateKey.export({format:"jwk"}),alg:"ES256",kid:randomUUID(),use:"sig",key_ops:["sign","verify"],ext:true}
writeFileSync("blago.jwk",JSON.stringify(jwk),{mode:0o600,flag:"wx"})
writeFileSync(".env.identity","BLAGO_JWK='"+JSON.stringify(jwk)+"'\n",{mode:0o600,flag:"wx"})
