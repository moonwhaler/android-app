#!/usr/bin/env python3
"""Turns the cached recordings into the app's bundled sounds.

For every sound in sounds.toml it cuts, normalises and encodes the bed and
layer clips to Opus under app/src/main/assets/sounds/<id>/, and writes the
catalog entries (engine/RecordedSounds.kt) and their strings
(res/values/strings_recorded_sounds.xml). Beds are cut with an extra tail of
their crossfade length; the app crossfades it into the head at load time.
"""

import json
import re
import shutil
import subprocess
import sys
import tomllib
from pathlib import Path
from xml.sax.saxutils import escape

ROOT = Path(__file__).resolve().parent
CACHE = ROOT / "cache"
APP = ROOT.parent.parent / "app" / "src" / "main"
ASSETS = APP / "assets" / "sounds"
KOTLIN = APP / "java" / "com" / "nordinary" / "hush" / "engine" / "RecordedSounds.kt"
STRINGS = APP / "res" / "values" / "strings_recorded_sounds.xml"
RATE = 48_000
BED_LOUDNESS = -23.0
CLIP_LOUDNESS = -20.0
PEAK_LIMIT = 0.89
MAX_BYTES = 18 * 1024 * 1024
GROUPS = {"WATER", "NATURE", "PLACES", "HOME"}
ID_PATTERN = re.compile(r"^[a-z][a-z0-9_]*\.[a-z][a-z0-9_]*$")
ICON_PATTERN = re.compile(r"^[a-z][a-z0-9_]*$")
MIN_CLIP_SECONDS = 0.1


def ffmpeg(*args):
    result = subprocess.run(["ffmpeg", "-hide_banner", "-nostdin", "-y", *args], capture_output=True, text=True)
    if result.returncode != 0:
        sys.exit(result.stderr)
    return result.stderr


def loudness(path):
    """Integrated loudness in LUFS (ITU-R BS.1770 with gating)."""
    log = ffmpeg("-i", str(path), "-af", "ebur128=framelog=quiet", "-f", "null", "-")
    values = re.findall(r"I:\s+(-?[\d.]+) LUFS", log)
    if not values or float(values[-1]) <= -70:
        sys.exit(f"{path.name}: silent")
    return float(values[-1])


def render(source, start, frames, channels, target, gain_db, fades, out):
    """Cuts frames at RATE from source, sets its loudness to target + gain_db and encodes Opus."""
    raw = out.with_suffix(".wav")
    cut = f"aresample={RATE},atrim=start_sample={round(start * RATE)},asetpts=PTS-STARTPTS,"
    cut += f"atrim=end_sample={frames},apad=whole_len={frames}{fades}"
    ffmpeg("-i", str(source), "-af", cut, "-ac", str(channels), "-c:a", "pcm_s16le", str(raw))
    gain = target + gain_db - loudness(raw)
    level = f"volume={gain:.2f}dB,alimiter=limit={PEAK_LIMIT}:level=false:latency=true"
    bitrate = "80k" if channels == 2 else "48k"
    ffmpeg("-i", str(raw), "-af", level, "-c:a", "libopus", "-b:a", bitrate, "-application", "audio", str(out))
    raw.unlink()


def credit(sound_id):
    meta = json.loads((CACHE / f"{sound_id}.json").read_text())
    return meta["name"], meta["username"], meta["spdx"], meta["license"], meta["url"]


def android_text(text):
    text = escape(text.replace("\\", "\\\\")).replace("'", "\\'").replace('"', '\\"')
    return "\\" + text if text[:1] in ("@", "?") else text


def kotlin_string(text):
    return json.dumps(text).replace("$", "\\$")


def validate(sounds):
    """Exits on the first invalid entry, before anything is written."""
    ids = set()
    for sound in sounds:
        sound_id = sound.get("id", "")
        if not ID_PATTERN.match(sound_id) or sound_id in ids:
            sys.exit(f"invalid or duplicate id: {sound_id!r}")
        ids.add(sound_id)
        if sound.get("group") not in GROUPS or not ICON_PATTERN.match(sound.get("icon", "")):
            sys.exit(f"{sound_id}: invalid group or icon")
        if "bed" not in sound and not sound.get("layer"):
            sys.exit(f"{sound_id}: needs a bed or a layer")
        if "bed" in sound:
            bed = sound["bed"]
            if not 0 < bed["crossfade"] <= bed["length"]:
                sys.exit(f"{sound_id}: crossfade must be positive and at most the loop length")
        for layer in sound.get("layer", []):
            if not 0 <= layer["min_gap"] <= layer["max_gap"] or layer["max_gap"] <= 0:
                sys.exit(f"{sound_id}: invalid gap range")
            if layer.get("min_gain_db", 0.0) > layer.get("max_gain_db", 0.0) or layer.get("max_overlap", 2) < 1:
                sys.exit(f"{sound_id}: invalid layer level or overlap")
            if not 0 <= layer.get("max_pan", 0.5) <= 1:
                sys.exit(f"{sound_id}: max_pan must be within 0 and 1")
            if not layer.get("clip") or any(clip["length"] < MIN_CLIP_SECONDS for clip in layer["clip"]):
                sys.exit(f"{sound_id}: layers need clips of at least {MIN_CLIP_SECONDS} s")


def process_sound(sound):
    sound_id = sound["id"]
    folder = ASSETS / sound_id
    folder.mkdir(parents=True)
    credits = []
    bed_code = "null"
    if "bed" in sound:
        bed = sound["bed"]
        frames = round((bed["length"] + bed["crossfade"]) * RATE)
        path = folder / "bed.opus"
        render(CACHE / f"{bed['freesound']}.ogg", bed.get("start", 0.0), frames, bed.get("channels", 2),
               BED_LOUDNESS, bed.get("gain_db", 0.0), "", path)
        credits.append(credit(bed["freesound"]))
        bed_code = (f'BedSpec(ClipRef(ClipSource.Asset("sounds/{sound_id}/bed.opus"), {frames}), '
                    f'{round(bed["crossfade"] * RATE)})')
    layer_codes = []
    for layer_index, layer in enumerate(sound.get("layer", [])):
        clip_codes = []
        for clip_index, clip in enumerate(layer["clip"]):
            frames = round(clip["length"] * RATE)
            path = folder / f"layer{layer_index}-{clip_index}.opus"
            fades = f",afade=t=in:d=0.005,afade=t=out:st={clip['length'] - 0.05:.3f}:d=0.05"
            render(CACHE / f"{clip['freesound']}.ogg", clip.get("start", 0.0), frames, clip.get("channels", 1),
                   CLIP_LOUDNESS, clip.get("gain_db", 0.0), fades, path)
            credits.append(credit(clip["freesound"]))
            clip_codes.append(f'ClipRef(ClipSource.Asset("sounds/{sound_id}/{path.name}"), {frames})')
        params = (f'LayerParams({layer["min_gap"]}F, {layer["max_gap"]}F, {layer.get("min_gain_db", 0.0)}F, '
                  f'{layer.get("max_gain_db", 0.0)}F, {layer.get("max_pan", 0.5)}F, {layer.get("max_overlap", 2)})')
        layer_codes.append(f"LayerSpec(listOf({', '.join(clip_codes)}), {params})")
    unique = list(dict.fromkeys(credits))
    credit_code = ", ".join(f"Credit({', '.join(kotlin_string(part) for part in c)})" for c in unique)
    key = sound_id.replace(".", "_")
    return f"""  SoundCatalog.recorded(
    id = "{sound_id}",
    group = SoundGroup.{sound["group"]},
    nameRes = R.string.sound_{key},
    descriptionRes = R.string.sound_{key}_description,
    iconRes = R.drawable.{sound["icon"]},
    credits = listOf({credit_code}),
    spec = RecordedSpec({bed_code}, listOf({", ".join(layer_codes)})),
  ),
"""


def main():
    config = tomllib.loads((ROOT / "sounds.toml").read_text())
    sounds = config.get("sound", [])
    validate(sounds)
    if ASSETS.exists():
        shutil.rmtree(ASSETS)
    entries = "".join(process_sound(sound) for sound in sounds)
    size = sum(f.stat().st_size for f in ASSETS.rglob("*.opus"))
    if size > MAX_BYTES:
        sys.exit(f"bundled sounds take {size} bytes, more than 18 MiB")
    imports = "" if not sounds else """
import com.nordinary.hush.R
import com.nordinary.hush.engine.source.recorded.BedSpec
import com.nordinary.hush.engine.source.recorded.ClipRef
import com.nordinary.hush.engine.source.recorded.ClipSource
import com.nordinary.hush.engine.source.recorded.LayerParams
import com.nordinary.hush.engine.source.recorded.LayerSpec
import com.nordinary.hush.engine.source.recorded.RecordedSpec
import com.nordinary.hush.models.Credit
import com.nordinary.hush.models.SoundGroup
"""
    body = f"listOf(\n{entries})" if sounds else "emptyList()"
    KOTLIN.write_text(f"""// Generated by tools/sounds/process.py from tools/sounds/sounds.toml.
package com.nordinary.hush.engine
{imports}
internal val recordedSounds: List<SoundCatalog.Entry> = {body}
""")
    strings = "".join(
        f'  <string name="sound_{s["id"].replace(".", "_")}">{android_text(s["name"])}</string>\n'
        f'  <string name="sound_{s["id"].replace(".", "_")}_description">{android_text(s["description"])}</string>\n'
        for s in sounds)
    STRINGS.write_text(f'<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/sounds/process.py. -->\n'
                       f"<resources>\n{strings}</resources>\n")
    print(f"{len(sounds)} sounds, {size / 1024 / 1024:.1f} MiB")


if __name__ == "__main__":
    main()
