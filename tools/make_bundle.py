#!/usr/bin/env python3
"""Pack the glyph libraries from vendor/ (see fetch_glyphs.sh) into the app's assets.

  assets/si/<slug>.svg      Simple Icons (CC0), white fill
  assets/si_index.tsv       normalised brand title/alias -> slug
  assets/arc/<name>.svg     Arcticons white (CC BY-SA 4.0), stroke thickened to sit with filled glyphs
  assets/arc_index.tsv      package or package/activity -> icon name

Run after tools/fetch_glyphs.sh; then build the app.
"""
import json
import re
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
SI = ROOT / "vendor" / "simple-icons"
ARC = ROOT / "vendor" / "arcticons"
ARC_STROKE = 2.4  # px on Arcticons' 48-unit grid (default 1); matches our filled glyph weight


def norm(s: str) -> str:
    return re.sub(r"[^a-z0-9]", "", s.lower())


def simple_icons():
    out = ASSETS / "si"
    out.mkdir(parents=True)
    index = {}
    for icon in json.loads((SI / "data" / "simple-icons.json").read_text()):
        slug = icon.get("slug") or norm(icon["title"])
        src = SI / "icons" / f"{slug}.svg"
        if not src.exists():
            continue
        svg = re.sub(r"<svg\b", '<svg fill="#ffffff"', src.read_text(), count=1)
        svg = re.sub(r"<title>.*?</title>", "", svg)
        (out / f"{slug}.svg").write_text(svg)
        for name in [icon["title"], *icon.get("aliases", {}).get("aka", [])]:
            index.setdefault(norm(name), slug)
    (ASSETS / "si_index.tsv").write_text("".join(f"{k}\t{v}\n" for k, v in sorted(index.items()) if k))
    return len(list(out.iterdir())), len(index)


def arcticons():
    out = ASSETS / "arc"
    out.mkdir(parents=True)
    for src in (ARC / "icons" / "white").glob("*.svg"):
        svg = src.read_text()
        svg = svg.replace("stroke:#fff;", f"stroke:#fff;stroke-width:{ARC_STROKE}px;")
        svg = re.sub(r'stroke-width="1(\.0)?"', f'stroke-width="{ARC_STROKE}"', svg)
        (out / src.name).write_text(svg)
    have = {p.stem for p in out.iterdir()}
    index = {}
    xml = (ARC / "app" / "src" / "main" / "res" / "xml" / "appfilter.xml").read_text()
    for comp, drawable in re.findall(r'component="ComponentInfo\{([^}]+)\}"\s+drawable="([^"]+)"', xml):
        if drawable not in have:
            continue
        pkg, _, act = comp.partition("/")
        if act.startswith("."):
            act = pkg + act
        index.setdefault(f"{pkg}/{act}", drawable)
        index.setdefault(pkg, drawable)  # first mapping for a package doubles as its fallback
    (ASSETS / "arc_index.tsv").write_text("".join(f"{k}\t{v}\n" for k, v in sorted(index.items())))
    return len(have), len(index)


def main():
    if ASSETS.exists():
        shutil.rmtree(ASSETS)
    ASSETS.mkdir(parents=True)
    si = simple_icons()
    arc = arcticons()
    (ASSETS / "CREDITS.txt").write_text(
        "Simple Icons (CC0 1.0) - https://simpleicons.org\n"
        "Arcticons by the Arcticons Team (CC BY-SA 4.0) - https://github.com/Arcticons-Team/Arcticons\n"
        "  Modified: stroke width increased.\n"
        "")
    print(f"Simple Icons: {si[0]} svgs, {si[1]} names   Arcticons: {arc[0]} svgs, {arc[1]} mappings")


if __name__ == "__main__":
    main()
