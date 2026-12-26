#!/usr/bin/env python3
import json
import os
import re
import zipfile

ROOT = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(ROOT, "assets")


def manifest_version():
    mp = os.path.join(ROOT, "AndroidManifest.xml")
    try:
        with open(mp, "r", encoding="utf-8") as f:
            m = re.search(r'versionName="([^"]+)"', f.read())
            return m.group(1) if m else "0.0.0"
    except Exception:
        return "0.0.0"


def read(name):
    with open(os.path.join(ASSETS, name), "rb") as f:
        return f.read()


def main():
    version = manifest_version()
    out = os.path.join(ROOT, "scripts.zip")
    parts = {
        "base/agent/agent.js": read("agent.js"),
        "base/webcore/webcore.js": read("webcore.js"),
        "base/webcore/webmini.js": read("webmini.js"),
    }
    cfg = {
        "id": "base",
        "name": "基础脚本（通用兜底）",
        "desc": "随安装包下发的通用对话页与浏览页脚本，任何站点没单独绑集时就用它",
        "version": version,
        "author": "tyxy",
        "sites": [],
    }
    parts["base/config.json"] = json.dumps(cfg, ensure_ascii=False, indent=2).encode("utf-8")

    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for arc, data in parts.items():
            z.writestr(arc, data)
    print("scripts.zip written:", out, "version", version, "bytes", os.path.getsize(out))


if __name__ == "__main__":
    main()
