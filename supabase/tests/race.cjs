const { Client } = require("pg")
const assert = require("node:assert/strict")
async function race() {
 const clients = [new Client(),new Client()]
 await Promise.all(clients.map(c=>c.connect()))
 try {
  const [a,b]=clients
  const listing=(await a.query("select id as listing,item from marketplace_listings where status='active'")).rows[0]
  await Promise.all(clients.map((c,i)=>c.query("select private.as_user($1)",[i?"alice":"carol"])))
  const buy=c=>c.query("select blago('buy',$1::jsonb||jsonb_build_object('nonce',gen_random_uuid()))",[listing])
  await a.query("begin")
  await buy(a)
  const other=buy(b).then(()=>"duplicate",e=>e.message)
  await a.query("select pg_sleep(0.1)")
  await a.query("commit")
  assert.equal(await other,"stale")
  assert.equal((await a.query("select count(*)::int as n from marketplace_transactions where listing=$1",[listing.listing])).rows[0].n,1)
  assert.equal((await a.query("select count(*)::int as n from wallets w where balance<>(select sum(delta) from wallet_transactions where uid=w.uid)")).rows[0].n,0)
  console.log("Concurrent purchase and ledger reconciliation passed")
 } finally {await Promise.all(clients.map(c=>c.end()))}
}
race().catch(e=>{console.error(e);process.exitCode=1})
