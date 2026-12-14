export function matches(b: Uint8Array, type: string) {
  const at = (s: string, n = 0) =>
    Array.from(s).every((c, i) => b[i + n] === c.charCodeAt(0));
  if (b.length < 1 || b.length > 15728640) return false;
  switch (type) {
    case "image/jpeg":
      return b[0] === 255 && b[1] === 216 && b[2] === 255;
    case "image/png":
      return at("\x89PNG\r\n\x1a\n") && at("IHDR", 12);
    case "image/webp":
      return at("RIFF") && at("WEBP", 8);
    case "video/mp4":
    case "audio/mp4":
      return at("ftyp", 4);
    case "audio/mpeg":
      return at("ID3") || (b[0] === 255 && (b[1] & 224) === 224);
    case "audio/ogg":
      return at("OggS");
    case "application/pdf":
      return at("%PDF-");
    case "text/plain":
      if (b.includes(0)) return false;
      try {
        new TextDecoder("utf-8", { fatal: true }).decode(b);
        return true;
      } catch {
        return false;
      }
    default:
      return false;
  }
}
