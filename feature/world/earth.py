"""Rasterize public-domain Natural Earth 1:50m admin 0 map units."""
import gzip, hashlib, json, sys
from pathlib import Path
from PIL import Image, ImageDraw

source = Path(sys.argv[1]).read_bytes()
if hashlib.sha256(source).hexdigest() != "b8d421aca6e9e08e8cdf09cc26af111cc3e0deba4fe915611d58ade71e8a4db0":
    sys.exit("Unexpected Natural Earth input. See GLOBE.md")
features = json.loads(source)["features"]
out = Path(__file__).resolve().parent / "src/androidMain/assets"
out.mkdir(parents=True, exist_ok=True)
w, h = 4096, 2048
land = Image.new("L", (w, h))
codes = ["--"]
for feature in features:
    p, g = feature["properties"], feature["geometry"]
    code = {"Somaliland":"SO", "N. Cyprus":"CY", "Siachen Glacier":"??"}.get(p["NAME"], p["ISO_A2_EH"])
    if code not in codes:
        codes.append(code)
    for polygon in g["coordinates"] if g["type"] == "MultiPolygon" else [g["coordinates"]]:
        rings = [[((lon+180)*w/360, (90-lat)*h/180) for lon,lat in ring] for ring in polygon]
        if len(rings)==1:
            ImageDraw.Draw(land).polygon(rings[0], codes.index(code))
        else:
            mask = Image.new("1", land.size)
            for i, ring in enumerate(rings):
                ImageDraw.Draw(mask).polygon(ring, int(i==0))
            land.paste(codes.index(code), (0,0,w,h), mask)
assert len(codes)<=256 and all(len(code)==2 for code in codes)
print("Absent codes:",[c for i,c in enumerate(codes) if i not in land.tobytes()])
for lon,lat,code in [(9.5,56,"DK"),(10,51,"DE"),(-105,40,"US"),(-50,-10,"BR"),(135,-25,"AU"),(-30,30,"--")]:
    assert codes[land.getpixel((int((lon+180)*w/360),int((90-lat)*h/180)))] == code
(out/"earth.bin.gz").write_bytes(gzip.compress(("".join(codes).ljust(512)).encode()+land.tobytes(), mtime=0))
