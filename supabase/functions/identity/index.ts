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
async function rpc(p: Record<string, string>) {
  const key = env("SUPABASE_SERVICE_ROLE_KEY");
  const res = await fetch(env("SUPABASE_URL") + "/rest/v1/rpc/identity", {
    method: "POST",
    headers: {
      apikey: key,
      Authorization: "Bearer " + key,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ p }),
  });
  if (!res.ok) throw new Error("identity");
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
  } catch {
    return fail();
  }
});
