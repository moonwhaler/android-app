#!/usr/bin/env python3
"""Builds a sound pack from <pack dir>/pack.toml.

Usage: pack.py <pack dir> [output dir]

Renders every sound with the same cutting and loudness rules as the bundled
sounds, writes <id>-<version>.hushpack (a zip with manifest.json and the Opus
clips) to the output directory (default: <pack dir>/build) and prints the
pack's entry for the pack index, including its SHA-256.
"""

import hashlib
import json
import re
import sys
import tempfile
import tomllib
import zipfile
from pathlib import Path

from common import render_sound, validate_sound

FORMAT = 1
GROUPS = {"NOISE", "WATER", "NATURE", "PLACES", "HOME"}
ICONS = {"noise", "rain", "rumble", "surf", "wind"}
ID_PATTERN = re.compile(r"^[a-z][a-z0-9_]{0,39}$")
MAX_BYTES = 300 * 1024 * 1024
MAX_SOUNDS = 200


def validate(config):
    pack = config.get("pack", {})
    if not ID_PATTERN.match(pack.get("id", "")):
        sys.exit(f"invalid pack id: {pack.get('id')!r}")
    if not isinstance(pack.get("version"), int) or pack["version"] < 1:
        sys.exit("version must be a positive integer")
    for field in ("name", "description", "author"):
        if not pack.get(field):
            sys.exit(f"pack {field} missing")
    keys = set()
    for sound in config.get("sound", []):
        key = sound.get("key", "")
        if not ID_PATTERN.match(key) or key in keys:
            sys.exit(f"invalid or duplicate key: {key!r}")
        keys.add(key)
        if sound.get("icon") is not None and sound["icon"] not in ICONS:
            sys.exit(f"{key}: icon must be one of {', '.join(sorted(ICONS))}")
        if not sound.get("name") or not sound.get("description"):
            sys.exit(f"{key}: name or description missing")
        validate_sound(key, sound, GROUPS)
    if not 0 < len(keys) <= MAX_SOUNDS:
        sys.exit(f"a pack needs 1 to {MAX_SOUNDS} sounds")


def manifest_sound(sound, bed, layers, credits):
    entry = {
        "key": sound["key"],
        "name": sound["name"],
        "description": sound["description"],
        "group": sound["group"],
        "credits": [dict(zip(("title", "author", "license", "licenseUrl", "url"), c)) for c in credits],
    }
    if sound.get("icon"):
        entry["icon"] = sound["icon"]
    if bed is not None:
        entry["bed"] = {"file": bed[0], "frames": bed[1], "crossfadeFrames": bed[2]}
    if layers:
        entry["layers"] = [{
            "minGap": params["min_gap"],
            "maxGap": params["max_gap"],
            "minGainDb": params["min_gain_db"],
            "maxGainDb": params["max_gain_db"],
            "maxPan": params["max_pan"],
            "maxOverlap": params["max_overlap"],
            "clips": [{"file": file, "frames": frames} for file, frames in clips],
        } for params, clips in layers]
    return entry


def main():
    if len(sys.argv) not in (2, 3):
        sys.exit(__doc__)
    base = Path(sys.argv[1]).resolve()
    out_dir = Path(sys.argv[2]).resolve() if len(sys.argv) == 3 else base / "build"
    config = tomllib.loads((base / "pack.toml").read_text())
    validate(config)
    pack = config["pack"]
    with tempfile.TemporaryDirectory() as temp:
        folder = Path(temp)
        sounds = []
        licenses = []
        for sound in config["sound"]:
            def names(kind, layer, clip, key=sound["key"]):
                return f"{key}-bed.opus" if kind == "bed" else f"{key}-layer{layer}-{clip}.opus"

            bed, layers, credits = render_sound(sound, base, folder, names)
            sounds.append(manifest_sound(sound, bed, layers, credits))
            licenses.extend(c[2] for c in credits)
        manifest = {
            "format": FORMAT,
            "id": pack["id"],
            "version": pack["version"],
            "name": pack["name"],
            "description": pack["description"],
            "author": pack["author"],
            "sounds": sounds,
        }
        if pack.get("homepage"):
            manifest["homepage"] = pack["homepage"]
        (folder / "manifest.json").write_text(json.dumps(manifest, indent=2, ensure_ascii=False))
        out_dir.mkdir(parents=True, exist_ok=True)
        target = out_dir / f"{pack['id']}-{pack['version']}.hushpack"
        with zipfile.ZipFile(target, "w") as archive:
            archive.write(folder / "manifest.json", "manifest.json", zipfile.ZIP_DEFLATED)
            for clip in sorted(folder.glob("*.opus")):
                archive.write(clip, clip.name, zipfile.ZIP_STORED)
    size = target.stat().st_size
    if size > MAX_BYTES:
        target.unlink()
        sys.exit(f"the pack takes {size} bytes, more than 300 MiB")
    entry = {
        "id": pack["id"],
        "version": pack["version"],
        "name": pack["name"],
        "description": pack["description"],
        "author": pack["author"],
        "url": f"<download URL of {target.name}>",
        "sha256": hashlib.sha256(target.read_bytes()).hexdigest(),
        "size": size,
        "sounds": len(sounds),
        "licenses": list(dict.fromkeys(licenses)),
        "minFormat": FORMAT,
    }
    print(f"{target} ({size} bytes)")
    print(json.dumps(entry, indent=2, ensure_ascii=False))


if __name__ == "__main__":
    main()
