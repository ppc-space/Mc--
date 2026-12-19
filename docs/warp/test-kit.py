"""Build the optional 1.20.1 test-world supply function from the production bill."""
import json
import re
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

root = Path(__file__).resolve().parents[2]
source = root / "src/main/java/dev/voidaperture/orbitprint/WarpOrder.java"
bill = re.findall(r'new Ingredient\("([a-z0-9_:]+)","[^"]+",(\d+)\)', source.read_text(encoding="utf-8"))
if len(bill) != 16 or len(dict(bill)) != 16:
    raise ValueError("Unexpected warp bill")
items = [
    ("void_aperture:link_station", 1),
    ("void_aperture:fold_energy_box", 1),
    ("void_aperture:fold_generator", 1),
    ("void_aperture:fold_fuel_chip", 14),
    ("void_aperture:warp_station", 1),
    ("void_aperture:field_crystal", 2),
    *bill,
]
out = root / "build/warp-survival-release/warp-test-kit-5.6.zip"
out.parent.mkdir(parents=True, exist_ok=True)
with ZipFile(out, "w", ZIP_DEFLATED) as pack:
    pack.writestr("pack.mcmeta", json.dumps({"pack": {
        "pack_format": 15, "description": "Dev.5.6 | /function va_test:warp_kit"
    }}))
    pack.writestr("data/va_test/functions/warp_kit.mcfunction",
                  "".join(f"give @s {item} {count}\n" for item, count in items))
print(out.name)
