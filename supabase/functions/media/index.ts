import { matches } from "./types.ts";
const env = (k: string) => Deno.env.get(k)!;
Deno.serve(async (req) => {
  const deny = (status = 400) => Response.json({ error: "media" }, { status });
  try {
    const auth = req.headers.get("authorization") ?? "";
    const size = Number(req.headers.get("content-length"));
    const type = req.headers.get("content-type")?.split(";")[0] ?? "";
    if (
      req.method !== "POST" || !auth.startsWith("Bearer ") ||
      !Number.isInteger(size) || size <= 0 || size > 15728640
    ) return deny();
    const modern = JSON.parse(env("SUPABASE_SECRET_KEYS") || "{}")?.default;
    const key = modern || env("SUPABASE_SERVICE_ROLE_KEY"),
      base = env("SUPABASE_URL");
    const client =
      JSON.parse(env("SUPABASE_PUBLISHABLE_KEYS") || "{}")?.default ||
      env("SUPABASE_ANON_KEY");
    if (!key || !client) return deny(503);
    const permit = await fetch(base + "/rest/v1/rpc/upload_permit", {
      method: "POST",
      headers: {
        apikey: client,
        Authorization: auth,
        "Content-Type": "application/json",
      },
      body: "{}",
    });
    if (!permit.ok) return deny(403);
    const uid = await permit.json();
    if (!/^[a-f0-9-]{36}$/.test(uid)) return deny(403);
    const b = new Uint8Array(await req.arrayBuffer());
    if (b.length !== size || !matches(b, type)) return deny(415);
    const path = uid + "/" + crypto.randomUUID();
    const result = await fetch(base + "/storage/v1/object/media/" + path, {
      method: "POST",
      headers: {
        apikey: key,
        ...(modern ? {} : { Authorization: "Bearer " + key }),
        "Content-Type": type,
      },
      body: b,
    });
    if (!result.ok) return deny(502);
    await result.text();
    return Response.json({ path });
  } catch {
    return deny();
  }
});
