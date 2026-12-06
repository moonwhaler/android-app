package com.nordinary.hush.useraudio

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Writes 16-bit PCM to a WAV [file]. [close] completes the file's header.
 */
class WavWriter(file: File, private val sampleRate: Int, private val channels: Int) : Closeable {

  private val output = RandomAccessFile(file, "rw").apply {
    setLength(0)
    write(ByteArray(HEADER_BYTES))
  }

  private var dataBytes = 0L
  private var bytes = ByteArray(0)

  fun write(samples: ShortArray, count: Int) {
    if (bytes.size < count * 2) bytes = ByteArray(count * 2)
    ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples, 0, count)
    output.write(bytes, 0, count * 2)
    dataBytes += count * 2
  }

  override fun close() {
    val header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply {
      put("RIFF".toByteArray())
      putInt((dataBytes + HEADER_BYTES - 8).toInt())
      put("WAVEfmt ".toByteArray())
      putInt(16)
      putShort(1)
      putShort(channels.toShort())
      putInt(sampleRate)
      putInt(sampleRate * channels * 2)
      putShort((channels * 2).toShort())
      putShort(16)
      put("data".toByteArray())
      putInt(dataBytes.toInt())
    }

    output.seek(0)
    output.write(header.array())
    output.close()
  }

  private companion object {
    const val HEADER_BYTES = 44
  }
}
