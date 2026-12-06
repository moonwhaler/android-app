package com.nordinary.hush.engine.mixer

import com.nordinary.hush.engine.SoundPlayerManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

@RunWith(RobolectricTestRunner::class)
class AudioMixerTest {

  private val sinks = FakeAudioSink.Factory()
  private val mainQueue = LinkedBlockingQueue<Runnable>()
  private val mainExecutor = Executor { mainQueue.add(it) }
  private val mixer = AudioMixer(sinks, mainExecutor, idleTimeout = 50.milliseconds)

  @Test
  fun silentVoice_doesNotOpenOutput() {
    mixer.addVoice(ConstantSource(0.5F), 1F) {}
    Thread.sleep(200)
    assertTrue(sinks.opened.isEmpty())
  }

  @Test
  fun output_opensWhenAudibleAndClosesAfterIdle() {
    val voice = mixer.addVoice(ConstantSource(0.5F), 1F) {}
    mixer.fade(voice, 1F, Duration.ZERO, FadeEnd.NONE)
    awaitUntil { sinks.opened.size == 1 && sinks.opened[0].lastBlockPeak > 0.4F }

    mixer.fade(voice, 0F, Duration.ZERO, FadeEnd.PAUSE)
    awaitUntil { sinks.opened[0].released }

    mixer.fade(voice, 1F, Duration.ZERO, FadeEnd.NONE)
    awaitUntil { sinks.opened.size == 2 && sinks.opened[1].lastBlockPeak > 0.4F }
  }

  @Test
  fun fadeCallbacks_runOnExecutorAndSkipSupersededFades() {
    val done = mutableListOf<String>()
    val voice = mixer.addVoice(ConstantSource(0.5F), 1F) {}
    mixer.fade(voice, 1F, 10_000.milliseconds, FadeEnd.NONE) { done += "first" }
    mixer.fade(voice, 1F, 20.milliseconds, FadeEnd.NONE) { done += "second" }
    awaitUntil { done.isNotEmpty() }
    Thread.sleep(100)
    drainMain()
    assertEquals(listOf("second"), done)
  }

  @Test
  fun attributeChange_reopensOutputWithNewAttributes() {
    val voice = mixer.addVoice(ConstantSource(0.5F), 1F) {}
    mixer.fade(voice, 1F, Duration.ZERO, FadeEnd.NONE)
    awaitUntil { sinks.opened.size == 1 }

    mixer.setAudioAttributes(SoundPlayerManager.ALARM_AUDIO_ATTRIBUTES)
    awaitUntil { sinks.opened.size == 2 && sinks.opened[1].lastBlockPeak > 0.4F }
    assertTrue(sinks.opened[0].released)
    assertEquals(SoundPlayerManager.DEFAULT_AUDIO_ATTRIBUTES, sinks.opened[0].attrs)
    assertEquals(SoundPlayerManager.ALARM_AUDIO_ATTRIBUTES, sinks.opened[1].attrs)
  }

  @Test
  fun attributesSetWhileIdle_applyToNextOutput() {
    mixer.setAudioAttributes(SoundPlayerManager.ALARM_AUDIO_ATTRIBUTES)
    Thread.sleep(200)
    val voice = mixer.addVoice(ConstantSource(0.5F), 1F) {}
    mixer.fade(voice, 1F, Duration.ZERO, FadeEnd.NONE)
    awaitUntil { sinks.opened.size == 1 }
    assertEquals(SoundPlayerManager.ALARM_AUDIO_ATTRIBUTES, sinks.opened[0].attrs)
  }

  @Test
  fun fadeAfterRemoval_reportsLostVoice() {
    var failed = false
    val voice = mixer.addVoice(ConstantSource(0.5F), 1F) { failed = true }
    mixer.fade(voice, 1F, Duration.ZERO, FadeEnd.NONE)
    awaitUntil { sinks.opened.size == 1 }
    mixer.fade(voice, 0F, Duration.ZERO, FadeEnd.REMOVE)
    Thread.sleep(200)
    mixer.fade(voice, 1F, Duration.ZERO, FadeEnd.NONE)
    awaitUntil { failed }
  }

  @Test
  fun repeatedOutputFailures_dropVoices() {
    sinks.failWrites = true
    val source = ConstantSource(0.5F)
    var failed = false
    val voice = mixer.addVoice(source, 1F) { failed = true }
    mixer.fade(voice, 1F, Duration.ZERO, FadeEnd.NONE)
    awaitUntil(timeoutMs = 5000) { failed }
    assertEquals(4, sinks.opened.size)
    assertTrue(sinks.opened.all { it.released })
    assertTrue(source.released)
  }

  @Test
  fun immediatePause_flushesAndResumeStillPlays() {
    val voice = mixer.addVoice(ConstantSource(0.5F), 1F) {}
    mixer.fade(voice, 1F, Duration.ZERO, FadeEnd.NONE)
    awaitUntil { sinks.opened.size == 1 && sinks.opened[0].lastBlockPeak > 0.4F }

    mixer.fade(voice, 0F, Duration.ZERO, FadeEnd.PAUSE)
    awaitUntil { sinks.opened[0].flushes.get() == 1 }

    mixer.fade(voice, 1F, Duration.ZERO, FadeEnd.NONE)
    awaitUntil { sinks.opened.last().lastBlockPeak > 0.4F }
  }

  @Test
  fun release_stopsVoicesAndOutput() {
    val source = ConstantSource(0.5F)
    val voice = mixer.addVoice(source, 1F) {}
    mixer.fade(voice, 1F, Duration.ZERO, FadeEnd.NONE)
    awaitUntil { sinks.opened.size == 1 }

    mixer.release()
    awaitUntil { sinks.opened[0].released && source.released }
    val writes = sinks.opened[0].writes.get()
    Thread.sleep(100)
    assertEquals(writes, sinks.opened[0].writes.get())
  }

  private fun drainMain() {
    while (true) mainQueue.poll()?.run() ?: return
  }

  private fun awaitUntil(timeoutMs: Long = 2000, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (true) {
      drainMain()
      if (condition()) return
      check(System.currentTimeMillis() < deadline) { "condition not met within $timeoutMs ms" }
      mainQueue.poll(10, TimeUnit.MILLISECONDS)?.run()
    }
  }
}
