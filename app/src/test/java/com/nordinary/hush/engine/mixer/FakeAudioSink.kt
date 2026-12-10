package com.nordinary.hush.engine.mixer

import androidx.media3.common.AudioAttributes
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class FakeAudioSink(val attrs: AudioAttributes, private val failWrites: Boolean) : AudioSink {

  override val bufferFrames = 2048
  override val underrunCount = 0

  @Volatile var released = false

  @Volatile var lastBlockPeak = 0F
  val flushes = AtomicInteger()
  val writes = AtomicInteger()

  override fun write(buffer: FloatArray, frames: Int): Boolean {
    check(!released) { "write after release" }
    Thread.sleep(1)
    writes.incrementAndGet()
    var peak = 0F
    for (i in 0 until frames * 2) peak = maxOf(peak, kotlin.math.abs(buffer[i]))
    lastBlockPeak = peak
    return !failWrites
  }

  override fun pendingFrames() = 0

  override fun flush() {
    flushes.incrementAndGet()
  }

  override fun release() {
    released = true
  }

  class Factory : AudioSink.Factory {
    override val sampleRate = 48_000

    val opened = CopyOnWriteArrayList<FakeAudioSink>()

    @Volatile var failWrites = false

    override fun open(attrs: AudioAttributes): AudioSink = FakeAudioSink(attrs, failWrites).also { opened += it }
  }
}
