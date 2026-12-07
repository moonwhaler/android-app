package com.nordinary.hush.useraudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavFormatTest {

  @get:Rule
  val folder = TemporaryFolder()

  @Test
  fun readsTheWriterOutput() {
    val file = folder.newFile("a.wav")
    WavWriter(file, 48_000, 1).use { it.write(ShortArray(4_800), 4_800) }

    val wav = requireNotNull(WavFormat.read(file))
    assertEquals(1, wav.channels)
    assertEquals(48_000, wav.sampleRate)
    assertEquals(16, wav.bitsPerSample)
    assertEquals(44L, wav.dataOffset)
    assertEquals(4_800, wav.frames)
    assertTrue(wav.isClipPcm)
  }

  @Test
  fun skipsChunksBeforeTheData() {
    val file = folder.newFile("b.wav")
    val list = "LIST".toByteArray() + intLe(3) + byteArrayOf(1, 2, 3, 0)
    val fmt = "fmt ".toByteArray() + intLe(16) + shortLe(1) + shortLe(2) + intLe(44_100) + intLe(176_400) +
      shortLe(4) + shortLe(16)
    val data = "data".toByteArray() + intLe(8) + ByteArray(8)
    val body = "WAVE".toByteArray() + fmt + list + data
    file.writeBytes("RIFF".toByteArray() + intLe(body.size) + body)

    val wav = requireNotNull(WavFormat.read(file))
    assertEquals(2, wav.channels)
    assertEquals(44_100, wav.sampleRate)
    assertEquals(2, wav.frames)
    assertEquals(file.length() - 8, wav.dataOffset)
    assertFalse(wav.isClipPcm)
  }

  @Test
  fun rejectsOtherFiles() {
    val ogg = folder.newFile("c.ogg").apply { writeBytes("OggS".toByteArray() + ByteArray(40)) }
    val short = folder.newFile("d.wav").apply { writeBytes("RIFF".toByteArray()) }
    assertNull(WavFormat.read(ogg))
    assertNull(WavFormat.read(short))
  }

  private fun intLe(value: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

  private fun shortLe(value: Int) =
    ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array()
}
