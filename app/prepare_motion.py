"""Verify and unpack the pinned Telegram model animations without network access."""
import gzip
import hashlib
import io
import json
from pathlib import Path
import re
from zipfile import ZipFile

root = Path(__file__).parent
out = root / "build/generated/giftAssets/motions"
out.mkdir(parents=True, exist_ok=True)
source = (root / "src/main/java/dev/blagogram/Gallery.kt").read_text()
catalog = dict(re.findall(r'"([a-zA-Z0-9_]+)" to "([^"]+ · [^"]+)"', source))
checks = json.loads((root / "motion-index.json").read_text())
if len(catalog) != 520 or set(catalog) != set(checks) or len(set(checks.values())) != 520:
    raise ValueError("Expected 520 distinct models with matching checksums")

seen = set()
limit = 4194304
for archive in sorted((root / "motions").glob("*.zip")):
    with ZipFile(archive) as pack:
        for entry in pack.infolist():
            key = entry.filename.removesuffix(".tgs")
            if entry.filename != key + ".tgs" or key not in checks or key in seen or entry.file_size > limit:
                raise ValueError(entry.filename)
            data = pack.read(entry)
            if hashlib.sha256(data).hexdigest() != checks[key]:
                raise ValueError(f"Unexpected motion digest for {key}")
            with gzip.GzipFile(fileobj=io.BytesIO(data)) as stream:
                raw = stream.read(limit + 1)
            if len(raw) > limit:
                raise ValueError(key)
            obj = json.loads(raw)
            if not (obj["w"] > 0 and obj["h"] > 0 and 0 < len(obj["layers"]) <= 512
                    and .05 <= (obj["op"] - obj["ip"]) / obj["fr"] <= 15
                    and not any("p" in a for a in obj.get("assets", []))):
                raise ValueError(f"Invalid motion for {key}")
            (out / entry.filename).write_bytes(data)
            seen.add(key)
if seen != set(catalog):
    raise ValueError(f"Missing motions: {set(catalog) - seen}")
for old in out.glob("*.tgs"):
    if old.stem not in catalog:
        old.unlink()
print("Bundled motions:", len(seen))
