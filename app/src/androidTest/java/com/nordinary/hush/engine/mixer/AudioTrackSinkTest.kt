package com.nordinary.hush.engine.mixer

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nordinary.hush.engine.SoundPlayerManager
import com.nordinary.hush.engine.source.PinkNoise
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AudioTrackSinkTest {

  private val factory = AudioTrackSink.Factory(ApplicationProvider.getApplicationContext())

  @Test
  fun playsOnMediaAndAlarmStreams() {
    assertTrue(factory.sampleRate > 0)
    for (attrs in listOf(SoundPlayerManager.DEFAULT_AUDIO_ATTRIBUTES, SoundPlayerManager.ALARM_AUDIO_ATTRIBUTES)) {
      val sink = factory.open(attrs)
      val source = PinkNoise(factory.sampleRate, 1L)
      val buffer = FloatArray(1024 * 2)
      repeat(factory.sampleRate / 1024 / 2) {
        source.render(buffer, 1024)
        for (i in buffer.indices) buffer[i] *= 0.1F
        assertTrue(sink.write(buffer, 1024))
      }

      sink.flush()
      assertTrue(sink.write(buffer, 1024))
      assertTrue(sink.bufferFrames > 0)
      assertTrue(sink.underrunCount >= 0)
      sink.release()
    }
  }
}
