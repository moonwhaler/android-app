package com.nordinary.hush.packs

import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

/**
 * Extracts sound pack archives: zip files that hold [PackManifest.FILE_NAME] and Opus clips at
 * their top level.
 */
object PackArchive {

  /**
   * Extracts [archive] into the empty directory [target], writing at most [maxBytes].
   *
   * @return the names of the extracted files.
   * @throws InvalidPackException if the archive holds other entries, repeats an entry or exceeds
   * [maxBytes].
   */
  suspend fun extract(archive: File, target: File, maxBytes: Long): Set<String> {
    val names = mutableSetOf<String>()
    var written = 0L
    ZipInputStream(archive.inputStream().buffered()).use { zip ->
      val buffer = ByteArray(BUFFER_SIZE)
      while (true) {
        val entry = zip.nextEntry ?: break
        val name = entry.name
        if (entry.isDirectory || !(name == PackManifest.FILE_NAME || PackManifest.CLIP_FILE_PATTERN.matches(name))) {
          throw InvalidPackException("unexpected entry $name")
        }

        if (!names.add(name)) throw InvalidPackException("duplicate entry $name")
        File(target, name).outputStream().use { output ->
          while (true) {
            coroutineContext.ensureActive()
            val count = zip.read(buffer)
            if (count < 0) break
            written += count
            if (written > maxBytes) throw InvalidPackException("pack exceeds $maxBytes bytes")
            output.write(buffer, 0, count)
          }
        }
      }
    }

    if (PackManifest.FILE_NAME !in names) throw InvalidPackException("${PackManifest.FILE_NAME} missing")
    return names
  }

  private const val BUFFER_SIZE = 64 * 1024
}
