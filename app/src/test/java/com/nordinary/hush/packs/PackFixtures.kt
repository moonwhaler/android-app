package com.nordinary.hush.packs

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object PackFixtures {

  fun manifest(id: String = "test", version: Int = 1, keys: List<String> = listOf("tone", "drops")): String {
    val sounds = keys.joinToString(",") { key ->
      """
      {
        "key": "$key", "name": "Sound $key", "description": "A test sound.", "group": "NATURE", "icon": "wind",
        "credits": [{"title": "T", "author": "A", "license": "CC0 1.0",
          "licenseUrl": "https://creativecommons.org/publicdomain/zero/1.0/", "url": "https://example.com/$key"}],
        "bed": {"file": "$key-bed.opus", "frames": 96000, "crossfadeFrames": 4800},
        "layers": [{"minGap": 2, "maxGap": 5, "clips": [{"file": "$key-layer.opus", "frames": 4800}]}]
      }
      """
    }

    return """{"format": 1, "id": "$id", "version": $version, "name": "Test pack $id", "description": "Tones.",
      "author": "Hush", "sounds": [$sounds]}"""
  }

  fun clipFiles(keys: List<String> = listOf("tone", "drops")) = keys.flatMap {
    listOf("$it-bed.opus", "$it-layer.opus")
  }

  fun zip(target: File, manifest: String, files: List<String>, extra: Map<String, ByteArray> = emptyMap()): File {
    ZipOutputStream(target.outputStream()).use { zip ->
      zip.putNextEntry(ZipEntry(PackManifest.FILE_NAME))
      zip.write(manifest.toByteArray())
      files.forEach {
        zip.putNextEntry(ZipEntry(it))
        zip.write(ByteArray(64))
      }

      extra.forEach { (name, bytes) ->
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
      }
    }

    return target
  }
}
