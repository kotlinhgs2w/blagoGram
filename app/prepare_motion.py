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

import hashlib
checks = json.loads((root / "motion-index.json").read_text())
documents = {'BGDogDominant': '5354986295762395425', 'BGDogYinYang': '5355146274704240046', 'BGDogDesignerDog': '5355145986941431593', 'BGDogSatoshi': '5354824946725992400', 'BGDogGuardDog': '5355143113608307989', 'BGDogAura': '5386618463609465755', 'BGDogIceWalker': '5355176601468313787', 'BGDogElectricPurple': '5355262337605478884', 'BGDogChrome': '5366474955322074354', 'BGDogGrimReaper': '5357131163775314933', 'BGDogShortCircuit': '5357147295672477943', 'BGDogGraffiti': '5354859461083180748', 'BGDogAnubis': '5357515709377193172', 'BGDogBlackDiamond': '5354825161474354460', 'BGDogVelour': '5354808114749156664', 'BGDogJustice': '5384460654860082877', 'BGDogInferno': '5355012649681725675', 'BGDogAmethyst': '5355116935782641033', 'BGDogAngelic': '5357566179537888870', 'BGDogMonument': '5355339904714844352', 'BGDogTheKing': '5357386499581061292', 'BGDogVolcano': '5357076909748431343', 'BGDogRebel': '5357542849275539413', 'BGDogRuby': '5357080358607170901', 'BGDogShadowStep': '5386365322532006835', 'BGDogPinkCloud': '5355278521042252542', 'BGDogOutline': '5355335055696769653', 'BGDogViolentPink': '5355132148556802634', 'BGDogEmerald': '5357292177804277462', 'BGDogTitanium': '5366502009321073055', 'BGDogCrystal': '5357424574466142830', 'BGDogResisted': '5355308688892542226', 'BGDogImposter': '5354859048766318860', 'BGDogChosenOne': '5357314773627219765', 'BGDogMastermind': '5355073711231771902', 'BGDogLoki': '5355267255343032869', 'BGDogCosaNostra': '5355030417961431450', 'BGDogChineseDragon': '5355169660801165400', 'BGDogEncrypted': '5357379176661825142', 'BGDogSalvador': '5354844445877512790', 'BGDogKamina': '5355088979840510638', 'BGDogAdamant': '5355101899102135586'}
archive = "https://raw.githubusercontent.com/ssamy2/TelegramGiftsAssests/af66c9bed144e581241bc95635b42eb86f108fd2/models/"

def fetch(key):
    path = out / (key+".tgs")
    group, model = catalog[key].split(" · ")
    if key == "RideDeLorean":
        model = "DeLorean"
    if key in checks:
        if path.exists() and hashlib.sha256(path.read_bytes()).hexdigest() == checks[key]:
            return True
        folder = re.sub("[^a-z0-9 ]", "", group.lower()).replace(" ", "_")
        filename = model.lower().replace(" ", "_")
        urls = [archive + folder + "/" + quote(filename, safe="") + ".tgs"] * 2
    else:
        base = quote(group,safe="") + "/" + quote(model,safe="")
        urls = ["https://api.changes.tg/model/" + base + ".tgs",
                "https://api.changes.tg/model/" + base + ".json",
                "https://cdn.changes.tg/gifts/models/" + base + ".tgs"]
        if key in documents:
            urls.insert(0,"https://api.changes.tg/document/" + documents[key] + ".tgs")
    errors = []
    for url in urls:
        try:
            with urlopen(url, timeout=10) as response:
                data = validate(response.read(limit+1))
            if key in checks and hashlib.sha256(data).hexdigest() != checks[key]:
                raise ValueError("unexpected file digest")
            path.write_bytes(data)
            return True
        except Exception as error:
            errors.append(str(error)[:65])
            time.sleep(.4)
    print("Unavailable", key, errors, flush=True)
    return False

for old in out.glob("*.tgs"):
    if old.stem not in catalog:
        old.unlink()
with ThreadPoolExecutor(max_workers=8) as workers:
    count = sum(workers.map(fetch, catalog))
print("Bundled motions:", count, flush=True)
if count < 450:
    raise RuntimeError("Incomplete motion assets")
