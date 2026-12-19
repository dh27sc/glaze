#!/usr/bin/env python3
"""Pull Honor Settings' coloured homepage icons from the phone and save their glyphs as SVG.

Each coloured icon (e.g. ic_settings_modes) is a layer-list: gradient background + a white
glyph (androidhnext:iconSrc, e.g. ic_item_modes). We keep the glyph as vendor/honor-settings/<icon>.svg
so the app can render it in the theme's style (see engine/SettingsIcons.kt).

Run with the phone connected over adb: python3 tools/extract_settings.py  (needs: pip install androguard loguru)
"""
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

from loguru import logger
from androguard.core.apk import APK
from androguard.core.axml import AXMLPrinter

logger.remove()

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app" / "src" / "main" / "assets" / "settings"
APK_CACHE = ROOT / "vendor" / "SettingsOversea.apk"
A = "{http://schemas.android.com/apk/res/android}"


def pull_apk():
    if APK_CACHE.exists():
        return
    paths = subprocess.run(["adb", "shell", "pm", "path", "com.android.settings"],
                           capture_output=True, text=True, check=True).stdout.split()
    main = next(p.split(":", 1)[1] for p in paths if "Settings" in p and "Theme" not in p)
    subprocess.run(["adb", "pull", main, str(APK_CACHE)], check=True)


def num(v, default=0.0):
    if v is None:
        return default
    return float(re.match(r"-?[\d.]+", v).group())


def argb_to_css(v):
    if not v or not v.startswith("#"):
        return "#fff"
    h = v[1:]
    if len(h) == 8 and h[:2] == "00":
        return "none"
    return "#fff"  # glyphs are recoloured at build time anyway


def vector_to_svg(xml: str) -> str:
    root = ET.fromstring(xml)
    if root.tag not in ("vector", "drawable") or root.get(A + "viewportWidth") is None:
        raise ValueError(f"not a vector: <{root.tag}>")
    vw, vh = num(root.get(A + "viewportWidth")), num(root.get(A + "viewportHeight"))

    def walk(el):
        out = []
        for c in el:
            if c.tag == "group":
                px, py = num(c.get(A + "pivotX")), num(c.get(A + "pivotY"))
                tx, ty = num(c.get(A + "translateX")), num(c.get(A + "translateY"))
                sx, sy = num(c.get(A + "scaleX"), 1), num(c.get(A + "scaleY"), 1)
                rot = num(c.get(A + "rotation"))
                t = (f"translate({tx + px} {ty + py}) rotate({rot}) "
                     f"scale({sx} {sy}) translate({-px} {-py})")
                out.append(f'<g transform="{t}">{walk(c)}</g>')
            elif c.tag == "path":
                d = c.get(A + "pathData")
                fill = argb_to_css(c.get(A + "fillColor")) if c.get(A + "fillColor") else "none"
                rule = "evenodd" if c.get(A + "fillType") in ("1", "evenOdd") else "nonzero"
                stroke = c.get(A + "strokeColor")
                s = ""
                if stroke and argb_to_css(stroke) != "none":
                    s = (f' stroke="#fff" stroke-width="{num(c.get(A + "strokeWidth"), 1)}"'
                         f' stroke-linecap="round" stroke-linejoin="round"')
                alpha = num(c.get(A + "fillAlpha"), 1)
                op = f' fill-opacity="{alpha}"' if alpha < 1 else ""
                out.append(f'<path d="{d}" fill="{fill}" fill-rule="{rule}"{op}{s}/>')
        return "".join(out)

    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {vw} {vh}">{walk(root)}</svg>'


# Tiles other apps inject into the Settings homepage: (package, drawable). Their glyph is the
# last layer of the drawable; saved as vendor/honor-settings/<package>/<drawable>.svg.
INJECTED = [
    ("com.hihonor.wallpapereditor", "wallpaper_settings"),  # Home screen & style
    ("com.hihonor.controlcenter", "ic_homepage_super_device"),  # Honor Connect
]


def extract_injected():
    for pkg, name in INJECTED:
        path = adb_path(pkg)
        local = ROOT / "vendor" / "apks" / pkg / Path(path).name
        local.parent.mkdir(parents=True, exist_ok=True)
        if not local.exists():
            subprocess.run(["adb", "pull", path, str(local)], check=True, capture_output=True)
        apk = APK(str(local))
        res = apk.get_android_resources()
        p = res.get_packages_names()[0]
        res.get_resource_xml_name(0x7F080000)
        drawables = res.resource_keys[p]["drawable"]
        rid = drawables[name]
        for _ in range(4):  # follow layer-list -> last item -> ... -> vector
            f = next(str(f) for _, f in res.get_resolved_res_configs(rid) if str(f).endswith(".xml"))
            xml = AXMLPrinter(apk.get_file(f)).get_xml().decode()
            if re.match(r"\s*<(vector|drawable)\b[^>]*viewportWidth", xml):
                out = OUT / pkg / f"{name}.svg"
                out.parent.mkdir(parents=True, exist_ok=True)
                out.write_text(vector_to_svg(xml))
                print(f"extracted {pkg}:{name}")
                break
            refs = re.findall(r'iconSrc="@([0-9A-F]{8})"', xml) or re.findall(r'drawable="@([0-9A-F]{8})"', xml)
            rid = int(refs[-1], 16)


def adb_path(pkg):
    out = subprocess.run(["adb", "shell", "pm", "path", pkg], capture_output=True, text=True, check=True).stdout
    return out.split()[0].split(":", 1)[1]


def main():
    pull_apk()
    extract_injected()
    apk = APK(str(APK_CACHE))
    res = apk.get_android_resources()
    pkg = res.get_packages_names()[0]
    res.get_resource_xml_name(0x7F080000)  # populates resource_keys
    drawables = res.resource_keys[pkg]["drawable"]

    def name_of(hexid):
        try:
            return res.get_resource_xml_name(int(hexid, 16)).split("/")[-1]
        except Exception:
            return None

    def xml_of(name):
        files = [f for _, f in res.get_resolved_res_configs(drawables[name]) if str(f).endswith(".xml")]
        return AXMLPrinter(apk.get_file(files[0])).get_xml().decode() if files else None

    OUT.mkdir(parents=True, exist_ok=True)
    found = {}
    for name in drawables:
        try:
            x = xml_of(name)
        except Exception:
            continue
        if not x:
            continue
        bg = re.search(r'drawable="@([0-9A-F]{8})"', x)
        src = re.search(r'iconSrc="@([0-9A-F]{8})"', x)
        if not (bg and src and "gradient" in (name_of(bg.group(1)) or "")):
            continue
        glyph = name_of(src.group(1))
        try:
            (OUT / f"{name}.svg").write_text(vector_to_svg(xml_of(glyph)))
            found[name] = glyph
        except Exception as e:
            print(f"skip {name} ({glyph}): {e}", file=sys.stderr)

    (OUT / "index.json").write_text(json.dumps(found, indent=1, sort_keys=True))
    print(f"extracted {len(found)} Settings glyphs -> {OUT}")


if __name__ == "__main__":
    main()
