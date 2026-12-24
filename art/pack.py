"""Turns the filmed frames into the app's pictures: python3 art/pack.py FRAMES_FOLDER (needs Pillow and cwebp).
Every frame is saved at 760 px for movement. The ones the lock rests on are also saved at 1400 px."""
import glob, os, subprocess, sys, tempfile
from PIL import Image, ImageChops, ImageDraw, ImageFilter

OUT = os.path.join(os.path.dirname(__file__), "../shared/src/commonMain/composeResources/files/lock")
RESTS = {"open_00", "open_17", "open_18", "open_19", "open_20", "open_24", "open_40"}

def bloom(i):
    """The glow around the light."""
    r, _, b = i.split()
    m = ImageChops.subtract(r, b).point(lambda v: max(0, min(255, (v - 70) * 2)))
    w, h = i.size
    q = Image.composite(i, Image.new("RGB", i.size), m).resize((w // 4, h // 4))
    for radius, k in ((w / 140, .35), (w / 38, .45), (w / 16, .35)):
        i = ImageChops.screen(i, q.filter(ImageFilter.GaussianBlur(radius)).resize((w, h)).point(lambda v: int(v * k)))
    return i

def edge(s):
    """A soft edge, so the wall melts into the app's background."""
    m = Image.new("L", (s, s), 0)
    d = ImageDraw.Draw(m)
    d.ellipse([s * .045, s * .045, s * .955, s * .955], fill=255)
    d.rounded_rectangle([s * .05, s * .17, s * .95, s * .83], s * .3, fill=255)
    return m.filter(ImageFilter.GaussianBlur(s * .018))

os.makedirs(OUT, exist_ok=True)
for f in sorted(glob.glob(sys.argv[1] + "/*.png")):
    name = os.path.basename(f)[:-4]
    a = Image.open(f).convert("RGB")
    if name.startswith("open") and int(name[5:]) > 13: a = bloom(a)
    a.putalpha(edge(a.width))
    for size, end in ((760, ""), (1400, "_big")):
        if end and name not in RESTS: continue
        with tempfile.NamedTemporaryFile(suffix=".png") as t:
            a.resize((size, size), Image.LANCZOS).save(t.name)
            subprocess.run(["cwebp", "-quiet", "-q", "84", "-m", "6", t.name, "-o", f"{OUT}/{name}{end}.webp"], check=True)
