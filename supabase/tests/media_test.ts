import { matches } from "../functions/media/types.ts";
Deno.test("media admission", () => {
  const bytes = (s: string) => new TextEncoder().encode(s);
  if (!matches(bytes("Привет"), "text/plain")) throw Error();
  if (matches(bytes("hello"), "image/jpeg")) throw Error();
  if (!matches(bytes("%PDF-1.6"), "application/pdf")) throw Error();
  if (matches(bytes("hello"), "text/html")) throw Error();
  if (matches(new Uint8Array(15728641), "text/plain")) throw Error();
  if (!matches(bytes("0000ftypisom"), "video/mp4")) throw Error();
});
