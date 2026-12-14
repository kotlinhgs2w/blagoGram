import { p256 } from "npm:@noble/curves@1.9.7/p256";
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
    if (p.op === "register" && code === "23505") {
      throw new BackendError("TAKEN");
    }
    const tag =
      ["PGRST002", "PGRST106", "PGRST202", "42501", "42P01"].includes(code)
        ? "_" + code
        : "";
    throw new BackendError("RPC_" + res.status + tag);
  }
  return res.json();
}
// Read the existing project key, never create or rotate a key during sign-in.
// Use the same portable ES256 implementation on hosted Edge and local Deno.
// A cold worker must be able to sign before writing a profile or session.
function loadSigner() {
  const jwk = JSON.parse(env("BLAGO_JWK"));
  if (
    jwk.kty !== "EC" || jwk.crv !== "P-256" || jwk.alg !== "ES256" ||
    !jwk.kid || !/^[a-zA-Z0-9_-]{43}$/.test(jwk.d)
  ) throw Error("key");
  const secret = Uint8Array.from(
    atob(jwk.d.replaceAll("-", "+").replaceAll("_", "/") + "="),
    (c) => c.charCodeAt(0),
  );
  const pub = p256.getPublicKey(secret, false);
  if (b64(pub.slice(1, 33)) !== jwk.x || b64(pub.slice(33)) !== jwk.y) {
    throw Error("key");
  }
  const signature = (input: string) =>
    p256.sign(bytes(input), secret, { prehash: true, lowS: true })
      .toCompactRawBytes();
  const test = "Blagogram ES256 startup";
  if (!p256.verify(signature(test), bytes(test), pub, { prehash: true })) {
    throw Error("signature");
  }
  return {
    kid: jwk.kid as string,
    x: jwk.x as string,
    y: jwk.y as string,
    signature,
  };
}
let cached: ReturnType<typeof loadSigner> | undefined;
function signer() {
  try {
    return cached ??= loadSigner();
  } catch {
    throw new BackendError("SIGNING_UNAVAILABLE");
  }
}
function sign(uid: string, sid: string) {
  const jwk = signer();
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
  return data + "." + b64(jwk.signature(data));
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
      const available = await rpc({ op, username });
      if (b.checkSigning === true) {
        const { kid, x, y } = signer();
        return Response.json({ available, signing: { kid, x, y } });
      }
      return Response.json({ available });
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
      ) return Response.json({ error: "password_policy" }, { status: 400 });
      if (
        op === "register" &&
        (typeof b.name !== "string" || !b.name.trim() ||
          Array.from(b.name.trim()).length > 60)
      ) return fail();
      p.salt = op === "login"
        ? (await rpc({ op: "salt", username })).salt ?? random()
        : random();
      p.verifier = await derive(pass, p.salt);
      p.recovery = await digest(code);
      p.code = await digest(String(b.code ?? "").trim());
      p.name = String(b.name ?? "").trim();
    }
    signer();
    const { uid, sid } = await rpc(p);
    if (!uid) return fail(401);
    return Response.json({
      uid,
      sid,
      token,
      access: sign(uid, sid),
      code: ["register", "recover"].includes(op) ? code : "",
    }, { headers: { "Cache-Control": "no-store" } });
  } catch (error) {
    if (error instanceof BackendError && error.message === "TAKEN") {
      return Response.json({ error: "username_taken" }, { status: 409 });
    }
    if (
      error instanceof BackendError && error.message === "SIGNING_UNAVAILABLE"
    ) return Response.json({ error: "signing_unavailable" }, { status: 503 });
    // Only relay health information for the public username check.
    if (checking && error instanceof BackendError) {
      return Response.json({ error: "identity", stage: error.message }, {
        status: 502,
      });
    }
    if (error instanceof BackendError) {
      return Response.json({ error: "backend_unavailable" }, { status: 503 });
    }
    return fail();
  }
});
