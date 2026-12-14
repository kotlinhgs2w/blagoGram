#!/usr/bin/env bash
# Creates a new, disposable database and signing key. Never targets a linked project.
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
for tool in node deno initdb pg_ctl postgrest; do command -v "$tool" >/dev/null; done
node -e 'require("pg")'
unset PGDATA PGSERVICE PGPASSFILE PGOPTIONS PGPASSWORD
export PGHOST=127.0.0.1 PGPORT=5489 PGUSER=postgres PGDATABASE=postgres
export NO_PROXY=127.0.0.1,localhost no_proxy=127.0.0.1,localhost
work=$(mktemp -d)
pids=()
cleanup(){
 for pid in "${pids[@]}"; do kill "$pid" 2>/dev/null || true; done
 if test -f "$work/db/postmaster.pid";then pg_ctl -D "$work/db" stop -m fast;fi
 rm -rf -- "$work"
}
trap cleanup EXIT
initdb -D "$work/db" -U postgres --locale=C -E UTF8 >/dev/null
pg_ctl -D "$work/db" -o "-h 127.0.0.1 -k '' -p 5489" -l "$work/log" start
node supabase/tests/local/apply.cjs supabase/tests/local.sql supabase/migrations/*.sql supabase/tests/scenarios.sql
node supabase/tests/race.cjs
node supabase/tests/local/apply.cjs supabase/tests/permissions.sql supabase/tests/owner.sql
deno check supabase/functions/*/index.ts
deno test supabase/tests/media_test.ts
(cd "$work"; node "$root/scripts/new-key.mjs")
BLAGO_JWK=$(cat "$work/blago.jwk")
export BLAGO_JWK
node supabase/tests/local/sign.cjs > "$work/env"
source "$work/env"
export PGRST_DB_URI=postgresql://postgres@127.0.0.1:5489/postgres
export PGRST_SERVER_HOST=127.0.0.1 PGRST_DB_ANON_ROLE=anon PGRST_SERVER_PORT=3000
export SUPABASE_URL=http://127.0.0.1:3001
postgrest >"$work/pgrest.log" 2>&1 &
pids+=($!)
node supabase/tests/local/gateway.cjs &
pids+=($!)
deno run --allow-net --allow-env supabase/functions/identity/index.ts &
pids+=($!)
sleep 2
for pid in "${pids[@]}";do kill -0 "$pid";done
node supabase/tests/identity.cjs
