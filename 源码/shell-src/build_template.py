#!/usr/bin/env python3
import os
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PKG = os.path.join(ROOT, "assets", "webpack", "template.apk")
DEX = os.path.join(ROOT, "shell-dex", "classes.dex")
KEEP = ["resources.arsc", "res/drawable/icon.png", "assets/www/index.html"]


def main():
    old = "/tmp/template-old.apk" if os.path.exists("/tmp/template-old.apk") else PKG
    with zipfile.ZipFile(old, "r") as zin:
        kept = {n: zin.read(n) for n in KEEP if n in zin.namelist()}
    with open(DEX, "rb") as f:
        dex = f.read()
    with zipfile.ZipFile(PKG, "w", zipfile.ZIP_DEFLATED) as z:
        for n, data in kept.items():
            z.writestr(n, data)
        z.writestr("classes.dex", dex)
    print("template.apk rebuilt:", PKG, os.path.getsize(PKG), "bytes, dex", len(dex))


if __name__ == "__main__":
    main()
