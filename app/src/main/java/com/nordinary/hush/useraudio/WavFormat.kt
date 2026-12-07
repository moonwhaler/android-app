package com.nordinary.hush.useraudio

import com.nordinary.hush.engine.source.recorded.CLIP_SAMPLE_RATE
import java.io.EOFException
import java.io.File
import java.io.RandomAccessFile

/**
 * The format and data position of a PCM WAV [file]: [channels] of [bitsPerSample]-bit samples at [sampleRate], in
 * [dataBytes] from byte [dataOffset] on.
 */
data class WavFormat(
  val file: File,
  val channels: Int,
  val sampleRate: Int,
  val bitsPerSample: Int,
  val dataOffset: Long,
  val dataBytes: Long,
) {

  val frames: Int get() = (dataBytes / (channels * bitsPerSample / 8)).toInt()

  /**
   * Whether the data is one or two channels of 16-bit samples at [CLIP_SAMPLE_RATE].
   */
  val isClipPcm: Boolean get() = channels in 1..2 && bitsPerSample == 16 && sampleRate == CLIP_SAMPLE_RATE

  companion object {

    /**
     * Reads the format of [file], or returns null if it is not a PCM WAV file.
     */
    fun read(file: File): WavFormat? = try {
      RandomAccessFile(file, "r").use { readChunks(it, file) }
    } catch (_: EOFException) {
      null
    }

    private fun readChunks(input: RandomAccessFile, file: File): WavFormat? {
      if (input.tag() != "RIFF") return null
      input.intLe()
      if (input.tag() != "WAVE") return null
      var format: PcmFormat? = null
      while (true) {
        val tag = input.tag()
        val size = input.intLe().toLong() and 0xFFFFFFFFL
        val next = input.filePointer + size + size % 2
        when (tag) {
          "data" -> {
            val (channels, sampleRate, bits) = format ?: return null
            val offset = input.filePointer
            return WavFormat(file, channels, sampleRate, bits, offset, minOf(size, input.length() - offset))
          }

          "fmt " -> {
            val encoding = input.shortLe()
            val channels = input.shortLe()
            val sampleRate = input.intLe()
            input.seek(input.filePointer + BYTE_RATE_AND_ALIGN_BYTES)
            val bits = input.shortLe()
            if (encoding != PCM_ENCODING || channels < 1) return null
            format = PcmFormat(channels, sampleRate, bits)
          }
        }

        input.seek(next)
      }
    }

    private data class PcmFormat(val channels: Int, val sampleRate: Int, val bitsPerSample: Int)

    private fun RandomAccessFile.tag() = String(ByteArray(4).also { readFully(it) }, Charsets.US_ASCII)

    private fun RandomAccessFile.intLe() = Integer.reverseBytes(readInt())

    private fun RandomAccessFile.shortLe() = java.lang.Short.reverseBytes(readShort()).toInt() and 0xFFFF

    private const val PCM_ENCODING = 1
    private const val BYTE_RATE_AND_ALIGN_BYTES = 6
  }
}
