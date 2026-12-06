# Bundled sounds

Recorded sounds are built from Freesound recordings licensed under CC0 1.0, CC BY 3.0 or CC BY 4.0. `sounds.toml`
lists them; two scripts turn the list into Opus files in `app/src/main/assets/sounds` and the matching catalog
entries.

## Regenerating

Requires Python 3.11 or later and ffmpeg with libopus.

```sh
export FREESOUND_API_KEY=...   # https://freesound.org/apiv2/apply
python3 tools/sounds/fetch.py
python3 tools/sounds/process.py
./gradlew spotlessApply
```

- `fetch.py` downloads the metadata and the high-quality Ogg preview of every referenced recording into
  `tools/sounds/cache/` and rejects recordings under other licenses.
- `process.py` writes the Opus files, `app/src/main/java/com/nordinary/hush/engine/RecordedSounds.kt` and
  `app/src/main/res/values/strings_recorded_sounds.xml`. It validates `sounds.toml` before writing anything and
  fails when the bundled sounds exceed 18 MiB.

Different ffmpeg or libopus versions encode slightly different files.

## Format

```toml
[[sound]]
id = "water.rain_light"        # family.name in lowercase; stored in presets, never change it
name = "Light rain"
description = "Soft, steady rain on leaves."
group = "WATER"                # WATER, NATURE, PLACES or HOME
icon = "ic_sound_rain"         # drawable name
                               # a sound needs a bed, at least one layer, or both

[sound.bed]                    # optional looping bed
freesound = 123456
start = 2.0                    # seconds into the recording, default 0
length = 60.0                  # loop length in seconds
crossfade = 4.0                # seconds of extra tail, crossfaded into the head by the app; at most length
channels = 2                   # default 2
gain_db = 0.0                  # level relative to -23 LUFS, default 0

[[sound.layer]]                # optional, repeatable: one-shots at random times
min_gap = 8.0                  # seconds between event starts
max_gap = 25.0
min_gain_db = -6.0             # random level per event, both default 0
max_gain_db = 0.0
max_pan = 0.6                  # random stereo position in [-max_pan, max_pan], 0 to 1, default 0.5
max_overlap = 2                # events that may sound at once, default 2

[[sound.layer.clip]]           # repeatable
freesound = 234567
start = 12.5                   # default 0
length = 3.0                   # at least 0.1
channels = 1                   # default 1
gain_db = 0.0                  # level relative to -20 LUFS, default 0
```

Beds are normalised to an integrated loudness of -23 LUFS and layer clips to -20 LUFS; both are limited to a sample
peak of -1 dBFS before encoding. Stereo files are encoded at 80 kbit/s, mono files at 48 kbit/s.
