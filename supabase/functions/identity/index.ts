const env = (k: string) => Deno.env.get(k)!;
const bytes = (s: string) => new TextEncoder().encode(s);
const b64 = (a: ArrayBuffer | Uint8Array) =>
  btoa(String.fromCharCode(...new Uint8Array(a))).replaceAll("+", "-")
    .replaceAll("/", "_").replaceAll("=", "");
const random = () => b64(crypto.getRandomValues(new Uint8Array(32)));
const digest = async (s: string) =>
  b64(await crypto.subtle.digest("SHA-256", bytes(s)));
async function derive(password: string, salt: string) {
  const key = await crypto.subtle.importKey(
    "raw",
    bytes(password),
    "PBKDF2",
    false,
    ["deriveBits"],
  );
  return b64(
    await crypto.subtle.deriveBits(
      {
        name: "PBKDF2",
        hash: "SHA-256",
        iterations: 600000,
        salt: bytes(salt),
      },
      key,
      256,
    ),
  );
}
class BackendError extends Error {}
async function rpc(p: Record<string, string>) {
  const modern = JSON.parse(env("SUPABASE_SECRET_KEYS") || "{}")?.default;
  const key = modern || env("SUPABASE_SERVICE_ROLE_KEY");
  if (!key) throw new BackendError("NO_SERVER_KEY");
  const res = await fetch(env("SUPABASE_URL") + "/rest/v1/rpc/identity", {
    method: "POST",
    headers: {
      apikey: key,
      ...(modern ? {} : { Authorization: "Bearer " + key }),
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ p }),
  });
  if (!res.ok) {
    // Never log a PostgREST error body. It may contain account data.
    const code = (await res.json().catch(() => null))?.code;
    const tag =
      ["PGRST002", "PGRST106", "PGRST202", "42501", "42P01"].includes(code)
        ? "_" + code
        : "";
    throw new BackendError("RPC_" + res.status + tag);
  }
  return res.json();
}
async function sign(uid: string, sid: string) {
  const jwk = JSON.parse(env("BLAGO_JWK"));
  const key = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "ECDSA", namedCurve: "P-256" },
    false,
    ["sign"],
  );
  const now = Math.floor(Date.now() / 1000);
  const data = [{ alg: "ES256", typ: "JWT", kid: jwk.kid }, {
    sub: uid,
    sid,
    iss: env("SUPABASE_URL") + "/auth/v1",
    aud: "authenticated",
    role: "authenticated",
    iat: now,
    exp: now + 900,
  }].map((o) => b64(bytes(JSON.stringify(o)))).join(".");
  return data + "." +
    b64(
      await crypto.subtle.sign(
        { name: "ECDSA", hash: "SHA-256" },
        key,
        bytes(data),
      ),
    );
}
Deno.serve(async (req) => {
  const fail = (status = 400) =>
    Response.json({ error: "identity" }, { status });
  let checking = false;
  try {
    if (
      req.method !== "POST" || Number(req.headers.get("content-length")) > 4096
    ) return fail();
    const b = await req.json();
    const op = String(b.op),
      username = String(b.username ?? "").toLowerCase().trim();
    if (
      !["login", "register", "recover", "refresh", "available"].includes(op)
    ) return fail();
    if (op !== "refresh" && !/^[a-z][a-z0-9_]{4,23}$/.test(username)) {
      return fail();
    }
    checking = op === "available";
    const ip = await digest(
      req.headers.get("x-forwarded-for")?.split(",")[0] ?? "unknown",
    );
    const token = op === "refresh" ? String(b.token) : random();
    if (!/^[A-Za-z0-9_-]{43}$/.test(token)) return fail();
    if (
      !await rpc({
        op: "limit",
        ip,
        username: op === "refresh" ? await digest(token) : username,
      })
    ) return fail(429);
    if (op === "available") {
      return Response.json({ available: await rpc({ op, username }) });
    }
    const p: Record<string, string> = {
      op,
      username,
      token: await digest(token),
      device: String(b.device ?? "Android"),
    };
    const code = random();
    if (op !== "refresh") {
      const pass = b.password;
      if (
        typeof pass !== "string" || pass.length < 12 || pass.length > 128 ||
        !/[\p{L}]/u.test(pass) || !/[0-9]/.test(pass) || new Set(pass).size < 6
      ) return fail();
      p.salt = op === "login"
        ? (await rpc({ op: "salt", username })).salt ?? random()
        : random();
      p.verifier = await derive(pass, p.salt);
      p.recovery = await digest(code);
      p.code = await digest(String(b.code ?? "").trim());
      p.name = String(b.name ?? "").trim();
    }
    const { uid, sid } = await rpc(p);
    if (!uid) return fail(401);
    return Response.json({
      uid,
      sid,
      token,
      access: await sign(uid, sid),
      code: ["register", "recover"].includes(op) ? code : "",
    }, { headers: { "Cache-Control": "no-store" } });
  } catch (error) {
    // Only relay health information for the public username check.
    if (checking && error instanceof BackendError) {
      return Response.json({ error: "identity", stage: error.message }, {
        status: 502,
      });
    }
    return fail();
  }
});
