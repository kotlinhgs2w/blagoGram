const env = (k: string) => Deno.env.get(k)!;
const bytes = (s: string) => new TextEncoder().encode(s);
const encode = (b: Uint8Array) =>
  btoa(String.fromCharCode(...b)).replaceAll("+", "-").replaceAll("/", "_")
    .replaceAll("=", "");
async function bearer(account: { client_email: string; private_key: string }) {
  const pem = account.private_key.replace(/-----[^-]+-----|\s/g, "");
  const pk = Uint8Array.from(atob(pem), (s) => s.charCodeAt(0));
  const alg = "RSASSA-PKCS1-v1_5";
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pk,
    { name: alg, hash: "SHA-256" },
    false,
    ["sign"],
  );
  const now = Math.floor(Date.now() / 1000);
  const aud = "https://oauth2.googleapis.com/token";
  const data = [{ alg: "RS256", typ: "JWT" }, {
    iss: account.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud,
    iat: now,
    exp: now + 600,
  }].map((o) => encode(bytes(JSON.stringify(o)))).join(".");
  const assertion = data + "." +
    encode(new Uint8Array(await crypto.subtle.sign(alg, key, bytes(data))));
  const r = await fetch(aud, {
    method: "POST",
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  if (!r.ok) throw Error();
  return (await r.json()).access_token;
}
Deno.serve(async (req) => {
  if (
    !env("WEBHOOK_SECRET") ||
    req.headers.get("x-hook") !== env("WEBHOOK_SECRET") || req.method !== "POST"
  ) return new Response(null, { status: 403 });
  try {
    const { record } = await req.json();
    const key = env("SUPABASE_SERVICE_ROLE_KEY");
    const r = await fetch(env("SUPABASE_URL") + "/rest/v1/rpc/push_targets", {
      method: "POST",
      headers: {
        apikey: key,
        Authorization: "Bearer " + key,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ event_id: record.id }),
    });
    if (!r.ok) throw Error();
    const events = await r.json();
    if (!events?.tokens?.length) return new Response(null, { status: 204 });
    const account = JSON.parse(env("FCM_ACCOUNT"));
    const jwt = await bearer(account);
    for (const token of events.tokens) {
      const push = await fetch(
        "https://fcm.googleapis.com/v1/projects/" + account.project_id +
          "/messages:send",
        {
          method: "POST",
          headers: {
            Authorization: "Bearer " + jwt,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            message: {
              token,
              data: { kind: events.kind },
              android: { priority: "high", ttl: "60s" },
            },
          }),
        },
      );
      await push.text();
      if (!push.ok && push.status !== 404) throw Error();
    }
    return new Response(null, { status: 204 });
  } catch {
    return new Response(null, { status: 502 });
  }
});
