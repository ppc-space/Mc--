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
kinds = (source.parent / "WarpKind.java").read_text(encoding="utf-8")
functions = {"orbit": bill}
for name in ("warehouse", "relay", "ring", "singularity"):
    row = re.search(rf'{name.upper()}\("[^"]+",([0-9, ]+)\)', kinds)
    if not row:
        raise ValueError(name)
    amounts = [int(n) for n in row[1].split(",")][4:]
    if len(amounts) > len(bill):
        raise ValueError("Extra material")
    functions[name] = [(item, n) for (item, _), n in zip(bill, amounts) if n]
functions["warp_kit"] = [
    ("void_aperture:link_station", 1),
    ("void_aperture:fold_energy_box", 1),
    ("void_aperture:fold_generator", 1),
    ("void_aperture:fold_fuel_chip", 29),
    ("void_aperture:warp_station", 1),
    ("void_aperture:field_crystal", 2),
    ("void_aperture:warp_foot", 4),
    ("void_aperture:warp_conduit", 4),
    ("void_aperture:warp_repeater", 4),
    ("void_aperture:warp_prism", 4),
    ("void_aperture:warp_focus", 4),
    ("void_aperture:warp_crown", 4),
]
out = root / "build/crystal-release/warp-test-kit-5.10.zip"
out.parent.mkdir(parents=True, exist_ok=True)
with ZipFile(out, "w", ZIP_DEFLATED) as pack:
    pack.writestr("pack.mcmeta", json.dumps({"pack": {
        "pack_format": 15, "description": "Dev.5.10 | /function va_test:warp_kit"
    }}))
    for name, items in functions.items():
        pack.writestr(f"data/va_test/functions/{name}.mcfunction",
                      "".join(f"give @s {item} {count}\n" for item, count in items))
print(out.name)
