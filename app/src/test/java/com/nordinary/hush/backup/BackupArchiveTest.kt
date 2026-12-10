package com.nordinary.hush.backup

import com.nordinary.hush.backup.BackupManifestTest.Companion.SOUND_ID
import com.nordinary.hush.backup.BackupManifestTest.Companion.manifest
import com.nordinary.hush.backup.BackupManifestTest.Companion.sound
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupArchiveTest {

  @get:Rule
  val temp = TemporaryFolder()

  @Test
  fun write_thenRead_returnsManifestAndAudio() = runTest {
    val loop = temp.newFile().apply { writeBytes(byteArrayOf(1, 2, 3)) }
    val original = temp.newFile().apply { writeBytes(byteArrayOf(4, 5, 6, 7)) }
    val manifest = manifest(listOf(sound(originalSize = 4)))
    val bytes = ByteArrayOutputStream().also { output ->
      BackupArchive.write(
        output,
        manifest,
        mapOf(
          BackupArchive.soundEntry(SOUND_ID) to loop.inputStream(),
          BackupArchive.originalEntry(SOUND_ID) to original.inputStream(),
        ),
      )
    }.toByteArray()

    val zip = ZipInputStream(ByteArrayInputStream(bytes))
    assertEquals(manifest, BackupArchive.readManifest(zip))
    val files = BackupArchive.extractAudio(zip, manifest, temp.newFolder())
    assertArrayEquals(loop.readBytes(), files.getValue(BackupArchive.soundEntry(SOUND_ID)).readBytes())
    assertArrayEquals(original.readBytes(), files.getValue(BackupArchive.originalEntry(SOUND_ID)).readBytes())
  }

  @Test(expected = InvalidBackupException::class)
  fun readManifest_needsItAsFirstEntry() {
    val zip = zip(BackupArchive.soundEntry(SOUND_ID) to byteArrayOf(1, 2, 3), BackupArchive.MANIFEST to json())
    BackupArchive.readManifest(zip)
  }

  @Test(expected = InvalidBackupException::class)
  fun extractAudio_rejectsUnexpectedEntries() = runTest {
    val zip = zip(BackupArchive.MANIFEST to json(), "../escape.ogg" to byteArrayOf(1, 2, 3))
    BackupArchive.extractAudio(zip, BackupArchive.readManifest(zip), temp.newFolder())
  }

  @Test(expected = InvalidBackupException::class)
  fun extractAudio_rejectsEntriesOfAnotherSize() = runTest {
    val zip = zip(BackupArchive.MANIFEST to json(), BackupArchive.soundEntry(SOUND_ID) to byteArrayOf(1, 2, 3, 4))
    BackupArchive.extractAudio(zip, BackupArchive.readManifest(zip), temp.newFolder())
  }

  @Test(expected = InvalidBackupException::class)
  fun extractAudio_rejectsMissingEntries() = runTest {
    val zip = zip(BackupArchive.MANIFEST to json())
    BackupArchive.extractAudio(zip, BackupArchive.readManifest(zip), temp.newFolder())
  }

  private fun json() = BackupManifest.JSON.encodeToString(BackupManifest.serializer(), manifest(listOf(sound())))
    .toByteArray()

  private fun zip(vararg entries: Pair<String, ByteArray>): ZipInputStream {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
      entries.forEach { (name, data) ->
        zip.putNextEntry(ZipEntry(name))
        zip.write(data)
        zip.closeEntry()
      }
    }

    return ZipInputStream(ByteArrayInputStream(bytes.toByteArray()))
  }
}
