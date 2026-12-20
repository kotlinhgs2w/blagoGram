"""Bundle existing sticker files for offline playback. No artwork is synthesized."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.parse import quote
from urllib.request import urlopen
import gzip, io, json, re, time

root = Path(__file__).parent
out = root / "build/generated/giftAssets/motions"
out.mkdir(parents=True, exist_ok=True)
source = (root / "src/main/java/dev/blagogram/Gallery.kt").read_text()
catalog = dict(re.findall(r'"([a-zA-Z0-9_]+)" to "([^"]+ · [^"]+)"', source))
assert len(catalog) == 520, len(catalog)
limit = 4194304

def validate(data):
    compressed = data.startswith(bytes.fromhex("1f8b"))
    if compressed:
        with gzip.GzipFile(fileobj=io.BytesIO(data)) as stream:
            raw = stream.read(limit+1)
    else:
        raw = data
    assert len(raw) <= limit
    obj = json.loads(raw)
    assert obj["w"] > 0 and obj["h"] > 0 and 0 < len(obj["layers"]) <= 512
    assert .05 <= (obj["op"] - obj["ip"]) / obj["fr"] <= 15
    return data if compressed else gzip.compress(raw, mtime=0)

def fetch(key):
    path = out / (key+".tgs")
    group, model = catalog[key].replace("’", "'").split(" · ")
    if key == "RideDeLorean":
        model = "DeLorean"
    base = "https://cdn.changes.tg/gifts/models/" + quote(group, safe="") + "/"
    name = quote(model, safe="")
    for suffix in (name+".tgs", "lottie/"+name+".json", name+".tgs"):
        try:
            with urlopen(base+suffix, timeout=9) as response:
                data = validate(response.read(limit+1))
            path.write_bytes(data)
            return True
        except Exception as error:
            reason = str(error)[:100]
            time.sleep(.4)
    print("Unavailable", key, reason, flush=True)
    return False

for old in out.glob("*.tgs"):
    if old.stem not in catalog:
        old.unlink()
with ThreadPoolExecutor(max_workers=8) as workers:
    count = sum(workers.map(fetch, catalog))
print("Bundled motions:", count, flush=True)
